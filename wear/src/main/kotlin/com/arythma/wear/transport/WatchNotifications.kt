package com.arythma.wear.transport

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.Command
import com.arythma.wear.R
import com.arythma.wear.ecg.EcgActivity
import com.arythma.wear.recording.RecordingService

object WatchNotifications {
    private const val CHANNEL_REQUESTS = "requests"
    private const val ID_ECG_REQUEST = 2001
    private const val ID_START_REQUEST = 2002
    private val VIBRATION = longArrayOf(0, 400, 200, 400)

    fun showEcgRequest(context: Context) {
        ArLog.i("notify", "ecg request, full-screen allowed=${FullScreenAccess.isAllowed(context)}")
        val open = PendingIntent.getActivity(
            context,
            ID_ECG_REQUEST,
            Intent(context, EcgActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        notify(
            context,
            ID_ECG_REQUEST,
            NotificationCompat.Builder(context, CHANNEL_REQUESTS)
                .setSmallIcon(R.drawable.ic_stat_recording)
                .setContentTitle(context.getString(R.string.ecg_request_title))
                .setContentText(context.getString(R.string.ecg_request_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVibrate(VIBRATION)
                .setAutoCancel(true)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
        )
    }

    fun showStartRequest(context: Context, command: Command) {
        val start = PendingIntent.getForegroundService(
            context,
            ID_START_REQUEST,
            RecordingService.startIntent(context, command.scheme, command.intervalOnMin, command.intervalOffMin),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        notify(
            context,
            ID_START_REQUEST,
            NotificationCompat.Builder(context, CHANNEL_REQUESTS)
                .setSmallIcon(R.drawable.ic_stat_recording)
                .setContentTitle(context.getString(R.string.start_request_title))
                .setContentText(context.getString(R.string.start_request_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVibrate(VIBRATION)
                .setAutoCancel(true)
                .setContentIntent(start)
        )
    }

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REQUESTS,
                context.getString(R.string.requests_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { vibrationPattern = VIBRATION }
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ArLog.w("notify", "POST_NOTIFICATIONS not granted, request $id not shown")
            return
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }
}
