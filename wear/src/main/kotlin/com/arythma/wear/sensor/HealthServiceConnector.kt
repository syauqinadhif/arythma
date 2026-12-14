package com.arythma.wear.sensor

import android.app.Activity
import android.content.Context
import com.arythma.shared.log.ArLog
import com.samsung.android.service.health.tracking.ConnectionListener
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.HealthTrackerException
import com.samsung.android.service.health.tracking.HealthTrackingService
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.PpgType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HealthServiceConnector(context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var service: HealthTrackingService? = null
    private var pendingResolution: HealthTrackerException? = null

    private val listener = object : ConnectionListener {
        override fun onConnectionSuccess() {
            val connected = service ?: return
            val capability = runCatching { connected.trackingCapability }.getOrNull()
            val supported = capability?.supportHealthTrackerTypes.orEmpty().toSet()
            val version = capability?.version
            ArLog.i(SCOPE, "connected, capability=$version, trackers=${supported.sortedBy { it.name }}")
            REQUIRED_TRACKERS.filterNot { it in supported }.forEach {
                ArLog.w(SCOPE, "tracker not supported on this watch: $it")
            }
            val connectedState = ConnectionState.Connected(version, supported)
            ArLog.i(SCOPE, "ppg source: ${connectedState.ppgSource}")
            pendingResolution = null
            _state.value = connectedState
        }

        override fun onConnectionEnded() {
            ArLog.i(SCOPE, "connection ended")
            _state.value = ConnectionState.Disconnected
        }

        override fun onConnectionFailed(e: HealthTrackerException) {
            val reason = when (e.errorCode) {
                HealthTrackerException.PACKAGE_NOT_INSTALLED -> FailureReason.PLATFORM_NOT_INSTALLED
                HealthTrackerException.OLD_PLATFORM_VERSION -> FailureReason.PLATFORM_OUTDATED
                else -> FailureReason.UNKNOWN
            }
            val canResolve = e.hasResolution()
            pendingResolution = e.takeIf { canResolve }
            ArLog.e(
                SCOPE,
                "connection failed: $reason (code=${e.errorCode}, resolvable=$canResolve) ${e.message.orEmpty()}"
            )
            _state.value = ConnectionState.Failed(reason, e.message.orEmpty(), canResolve)
        }
    }

    @Synchronized
    fun connect() {
        if (_state.value is ConnectionState.Connecting || _state.value is ConnectionState.Connected) return
        _state.value = ConnectionState.Connecting
        try {
            service = HealthTrackingService(listener, appContext).also { it.connectService() }
        } catch (t: Throwable) {
            ArLog.e(SCOPE, "could not create HealthTrackingService", t)
            _state.value = ConnectionState.Failed(FailureReason.UNKNOWN, t.message.orEmpty(), canResolve = false)
        }
    }

    fun disconnect() {
        service?.disconnectService()
        service = null
        _state.value = ConnectionState.Disconnected
    }

    // Opens the Galaxy Store / Health Platform update flow offered by the SDK.
    fun resolve(activity: Activity) {
        val error = pendingResolution ?: return
        pendingResolution = null
        error.resolve(activity)
    }

    fun tracker(type: HealthTrackerType): HealthTracker = obtain(type) { it.getHealthTracker(type) }

    fun ppgTracker(types: Set<PpgType>): HealthTracker =
        obtain(HealthTrackerType.PPG_CONTINUOUS) { it.getHealthTracker(HealthTrackerType.PPG_CONTINUOUS, types) }

    val ppgSource: PpgSource?
        get() = (_state.value as? ConnectionState.Connected)?.ppgSource

    private inline fun obtain(type: HealthTrackerType, block: (HealthTrackingService) -> HealthTracker): HealthTracker {
        val connected = service
        if (connected == null || _state.value !is ConnectionState.Connected) {
            throw SensorException(SensorError.TRACKER_UNAVAILABLE, "not connected to Health Tracking Service")
        }
        return try {
            block(connected)
        } catch (e: UnsupportedOperationException) {
            throw SensorException(SensorError.TRACKER_UNSUPPORTED, "$type not supported on this watch", e)
        } catch (e: IllegalStateException) {
            throw SensorException(SensorError.TRACKER_UNAVAILABLE, "service connection not available for $type", e)
        } catch (e: IllegalArgumentException) {
            throw SensorException(SensorError.TRACKER_UNAVAILABLE, "invalid tracker request for $type", e)
        }
    }

    companion object {
        private const val SCOPE = "sensor"

        val REQUIRED_TRACKERS = listOf(
            HealthTrackerType.PPG_CONTINUOUS,
            HealthTrackerType.ACCELEROMETER_CONTINUOUS,
            HealthTrackerType.HEART_RATE_CONTINUOUS,
            HealthTrackerType.ECG_ON_DEMAND
        )
    }
}
