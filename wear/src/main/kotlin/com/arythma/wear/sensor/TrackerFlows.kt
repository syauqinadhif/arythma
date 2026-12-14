package com.arythma.wear.sensor

import com.arythma.shared.log.ArLog
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.data.DataPoint
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.PpgType
import com.samsung.android.service.health.tracking.data.ValueKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private const val SCOPE = "sensor"
private const val BUFFERED_CALLBACKS = 256

// Both samples register and unregister listeners on the main looper.
fun HealthTracker.dataPoints(name: String): Flow<List<DataPoint>> = callbackFlow {
    val listener = object : HealthTracker.TrackerEventListener {
        override fun onDataReceived(list: List<DataPoint>) {
            if (trySend(list).isFailure) ArLog.w(SCOPE, "$name: dropped ${list.size} data points, collector too slow")
        }

        override fun onFlushCompleted() {
            ArLog.d(SCOPE) { "$name: flush completed" }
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
    setEventListener(listener)
    awaitClose {
        unsetEventListener()
        ArLog.i(SCOPE, "$name: stop")
    }
}.buffer(BUFFERED_CALLBACKS).flowOn(Dispatchers.Main)

fun HealthServiceConnector.accelerometerFlow(): Flow<List<AccSample>> =
    tracker(HealthTrackerType.ACCELEROMETER_CONTINUOUS).dataPoints("acc").map { points ->
        points.mapNotNull { p ->
            AccSample(
                timestampMs = p.timestamp,
                x = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_X) ?: return@mapNotNull null,
                y = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_Y) ?: return@mapNotNull null,
                z = p.getValue(ValueKey.AccelerometerSet.ACCELEROMETER_Z) ?: return@mapNotNull null
            )
        }
    }

fun HealthServiceConnector.ppgGreenFlow(): Flow<List<PpgSample>> =
    ppgTracker(setOf(PpgType.GREEN)).dataPoints("ppg").map { points ->
        points.mapNotNull { p ->
            PpgSample(
                timestampMs = p.timestamp,
                green = p.getValue(ValueKey.PpgSet.PPG_GREEN) ?: return@mapNotNull null,
                status = p.getValue(ValueKey.PpgSet.GREEN_STATUS) ?: PPG_STATUS_UNKNOWN
            )
        }
    }

fun HealthServiceConnector.heartRateIbiFlow(): Flow<List<HeartRateSample>> =
    tracker(HealthTrackerType.HEART_RATE_CONTINUOUS).dataPoints("hr").map { points ->
        points.mapNotNull { p ->
            HeartRateSample(
                timestampMs = p.timestamp,
                bpm = p.getValue(ValueKey.HeartRateSet.HEART_RATE) ?: return@mapNotNull null,
                status = p.getValue(ValueKey.HeartRateSet.HEART_RATE_STATUS) ?: HR_STATUS_UNKNOWN,
                ibiMs = p.getValue(ValueKey.HeartRateSet.IBI_LIST).orEmpty(),
                ibiStatus = p.getValue(ValueKey.HeartRateSet.IBI_STATUS_LIST).orEmpty()
            )
        }
    }

const val PPG_STATUS_UNKNOWN = Int.MIN_VALUE
const val HR_STATUS_UNKNOWN = Int.MIN_VALUE
