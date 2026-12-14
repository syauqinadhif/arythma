package com.arythma.wear.sensor

import com.arythma.shared.log.ArLog
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.data.DataPoint
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.PpgType
import com.samsung.android.service.health.tracking.data.ValueKey
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val SCOPE = "sensor"
private const val BUFFERED_CALLBACKS = 256

/** One SDK tracker as a cold flow; [flush] then [stop] ends it without losing buffered data. */
class TrackerStream<T : Any>(
    private val tracker: HealthTracker,
    private val name: String,
    private val map: (DataPoint) -> T?
) {
    private val flushed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var producer: SendChannel<List<T>>? = null

    // Both SDK samples register and unregister listeners on the main looper.
    val data: Flow<List<T>> = callbackFlow {
        producer = this
        val listener = object : HealthTracker.TrackerEventListener {
            override fun onDataReceived(list: List<DataPoint>) {
                val mapped = list.mapNotNull(map)
                if (mapped.isNotEmpty() && trySend(mapped).isFailure) {
                    ArLog.w(SCOPE, "$name: dropped ${mapped.size} samples, collector too slow")
                }
            }

            override fun onFlushCompleted() {
                flushed.tryEmit(Unit)
            }

            override fun onError(error: HealthTracker.TrackerError) {
                val mapped = when (error) {
                    HealthTracker.TrackerError.PERMISSION_ERROR -> SensorError.PERMISSION
                    HealthTracker.TrackerError.SDK_POLICY_ERROR -> SensorError.SDK_POLICY
                }
                ArLog.e(SCOPE, "$name: tracker error $error")
                close(SensorException(mapped, "$name: $error"))
            }
        }
        ArLog.i(SCOPE, "$name: start")
        tracker.setEventListener(listener)
        awaitClose {
            tracker.unsetEventListener()
            producer = null
            ArLog.i(SCOPE, "$name: stop")
        }
    }.buffer(BUFFERED_CALLBACKS).flowOn(Dispatchers.Main)

    /** Asks the platform to deliver samples it is batching (screen off); true if it confirmed in time. */
    suspend fun flush(timeoutMs: Long = FLUSH_TIMEOUT_MS): Boolean = withContext(Dispatchers.Main) {
        if (producer == null) return@withContext false
        coroutineScope {
            val done = async(start = CoroutineStart.UNDISPATCHED) { flushed.first() }
            if (!tracker.flush()) {
                done.cancel()
                ArLog.w(SCOPE, "$name: flush not accepted")
                return@coroutineScope false
            }
            val ok = withTimeoutOrNull(timeoutMs) { done.await() } != null
            if (!ok) {
                done.cancel()
                ArLog.w(SCOPE, "$name: flush timed out")
            }
            ok
        }
    }

    /** Closes the flow; samples already received are still delivered to the collector. */
    fun stop() {
        producer?.close()
    }

    companion object {
        const val FLUSH_TIMEOUT_MS = 3_000L
    }
}

fun HealthServiceConnector.accelerometerStream(): TrackerStream<AccSample> =
    TrackerStream(tracker(HealthTrackerType.ACCELEROMETER_CONTINUOUS), "acc") { p ->
        AccSample(
            timestampMs = p.timestamp,
            x = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_X) ?: return@TrackerStream null,
            y = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_Y) ?: return@TrackerStream null,
            z = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_Z) ?: return@TrackerStream null
        )
    }

fun HealthServiceConnector.ppgGreenStream(): TrackerStream<PpgSample> = when (ppgSource) {
    PpgSource.CONTINUOUS -> TrackerStream(ppgTracker(setOf(PpgType.GREEN)), "ppg") { p ->
        PpgSample(
            timestampMs = p.timestamp,
            green = p.getValue(ValueKey.PpgSet.PPG_GREEN) ?: return@TrackerStream null,
            status = p.getValue(ValueKey.PpgSet.GREEN_STATUS) ?: PPG_STATUS_UNKNOWN
        )
    }
    PpgSource.LEGACY_GREEN -> legacyPpgGreenStream()
    null -> throw SensorException(SensorError.TRACKER_UNSUPPORTED, "no PPG green tracker on this watch")
}

@Suppress("DEPRECATION")
private fun HealthServiceConnector.legacyPpgGreenStream(): TrackerStream<PpgSample> =
    TrackerStream(tracker(HealthTrackerType.PPG_GREEN), "ppg-legacy") { p ->
        PpgSample(
            timestampMs = p.timestamp,
            green = p.getValue(ValueKey.PpgGreenSet.PPG_GREEN) ?: return@TrackerStream null,
            status = p.getValue(ValueKey.PpgGreenSet.STATUS) ?: PPG_STATUS_UNKNOWN
        )
    }

fun HealthServiceConnector.heartRateIbiStream(): TrackerStream<HeartRateSample> =
    TrackerStream(tracker(HealthTrackerType.HEART_RATE_CONTINUOUS), "hr") { p ->
        HeartRateSample(
            timestampMs = p.timestamp,
            bpm = p.getValue(ValueKey.HeartRateSet.HEART_RATE) ?: return@TrackerStream null,
            status = p.getValue(ValueKey.HeartRateSet.HEART_RATE_STATUS) ?: HR_STATUS_UNKNOWN,
            ibiMs = p.getValue(ValueKey.HeartRateSet.IBI_LIST).orEmpty(),
            ibiStatus = p.getValue(ValueKey.HeartRateSet.IBI_STATUS_LIST).orEmpty()
        )
    }

fun HealthServiceConnector.accelerometerFlow(): Flow<List<AccSample>> = accelerometerStream().data

fun HealthServiceConnector.ppgGreenFlow(): Flow<List<PpgSample>> = ppgGreenStream().data

fun HealthServiceConnector.heartRateIbiFlow(): Flow<List<HeartRateSample>> = heartRateIbiStream().data

const val PPG_STATUS_UNKNOWN = Int.MIN_VALUE
const val HR_STATUS_UNKNOWN = Int.MIN_VALUE
