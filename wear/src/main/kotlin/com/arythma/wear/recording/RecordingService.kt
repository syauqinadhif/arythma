package com.arythma.wear.recording

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.MonitoringScheme
import com.arythma.wear.MainActivity
import com.arythma.wear.R
import com.arythma.wear.graph
import com.arythma.wear.sensor.SdkContinuousSession
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.sensor.SensorException
import com.arythma.wear.sensor.awaitConnected
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var engineJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(scheduleFrom(intent))
            ACTION_STOP -> stopRecording()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(schedule: MonitoringSchedule) {
        startInForeground()
        if (engineJob?.isActive == true) return
        val graph = graph
        graph.lastRecordingError.value = null
        engineJob = scope.launch {
            try {
                if (!graph.connector.awaitConnected()) {
                    throw SensorException(SensorError.TRACKER_UNAVAILABLE, "Health Tracking Service not connected")
                }
                val engine = RecordingEngine(
                    sessionId = UUID.randomUUID().toString(),
                    originMs = System.currentTimeMillis(),
                    schedule = schedule,
                    sensors = { SdkContinuousSession(graph.connector) },
                    sink = { batch ->
                        withContext(Dispatchers.IO) { graph.store.putBatch(batch) }
                            .forEach { ArLog.w(SCOPE, "storage full, evicted $it") }
                        graph.onPendingChanged()
                        ArLog.d(SCOPE) { "batch seq=${batch.seq} flags=${batch.flags} ppg=${batch.ppgGreen.size}" }
                    }
                )
                graph.activeEngine.value = engine
                ArLog.i(SCOPE, "recording ${engine.sessionId} with $schedule")
                engine.run()
            } catch (e: SensorException) {
                ArLog.e(SCOPE, "recording stopped: ${e.message}", e)
                graph.lastRecordingError.value = e.error
            } finally {
                graph.activeEngine.value = null
                ServiceCompat.stopForeground(this@RecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun stopRecording() {
        val engine = graph.activeEngine.value
        if (engine == null) {
            stopSelf()
            return
        }
        scope.launch { engine.stop() }
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.recording_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_recording)
            .setContentTitle(getString(R.string.recording_title))
            .setContentText(getString(R.string.recording_text))
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setContentIntent(openApp)
        OngoingActivity.Builder(this, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_stat_recording)
            .setTouchIntent(openApp)
            .setStatus(Status.Builder().addTemplate(getString(R.string.recording_title)).build())
            .build()
            .apply(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, builder.build(), type)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SCOPE = "recording"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.arythma.wear.action.START_RECORDING"
        const val ACTION_STOP = "com.arythma.wear.action.STOP_RECORDING"
        private const val EXTRA_SCHEME = "scheme"
        private const val EXTRA_ON_MIN = "on_min"
        private const val EXTRA_OFF_MIN = "off_min"

        fun startIntent(context: Context, scheme: MonitoringScheme, onMin: Int, offMin: Int): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_SCHEME, scheme.name)
                .putExtra(EXTRA_ON_MIN, onMin)
                .putExtra(EXTRA_OFF_MIN, offMin)

        fun start(
            context: Context,
            scheme: MonitoringScheme,
            onMin: Int = MonitoringSchedule.DEFAULT_ON_MIN,
            offMin: Int = MonitoringSchedule.DEFAULT_OFF_MIN
        ) {
            context.startForegroundService(startIntent(context, scheme, onMin, offMin))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }

        private fun scheduleFrom(intent: Intent): MonitoringSchedule {
            val scheme = intent.getStringExtra(EXTRA_SCHEME)?.let {
                runCatching { MonitoringScheme.valueOf(it) }.getOrNull()
            }
            return when (scheme) {
                MonitoringScheme.INTERVAL -> MonitoringSchedule.fromMinutes(
                    intent.getIntExtra(EXTRA_ON_MIN, MonitoringSchedule.DEFAULT_ON_MIN),
                    intent.getIntExtra(EXTRA_OFF_MIN, MonitoringSchedule.DEFAULT_OFF_MIN)
                )
                else -> MonitoringSchedule.Continuous
            }
        }
    }
}
