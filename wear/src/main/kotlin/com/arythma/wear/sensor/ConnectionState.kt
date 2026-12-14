package com.arythma.wear.sensor

import com.samsung.android.service.health.tracking.data.HealthTrackerType

sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data object Connecting : ConnectionState

    data class Connected(val capabilityVersion: String?, val supportedTrackers: Set<HealthTrackerType>) :
        ConnectionState {
        val ppgSource: PpgSource? = when {
            HealthTrackerType.PPG_CONTINUOUS in supportedTrackers -> PpgSource.CONTINUOUS
            @Suppress("DEPRECATION")
            HealthTrackerType.PPG_GREEN
                in supportedTrackers -> PpgSource.LEGACY_GREEN
            else -> null
        }
    }

    data class Failed(val reason: FailureReason, val message: String, val canResolve: Boolean) : ConnectionState
}

// Watches on old firmware only expose the deprecated PPG_GREEN tracker (25 Hz green, same permissions).
enum class PpgSource {
    CONTINUOUS,
    LEGACY_GREEN
}

enum class FailureReason {
    PLATFORM_NOT_INSTALLED,
    PLATFORM_OUTDATED,
    UNKNOWN
}

enum class SensorError {
    PERMISSION,

    // Health Sensor Service developer mode is off, or the SDK policy has not been downloaded yet.
    SDK_POLICY,
    TRACKER_UNSUPPORTED,
    TRACKER_UNAVAILABLE
}

class SensorException(val error: SensorError, message: String, cause: Throwable? = null) : Exception(message, cause)
