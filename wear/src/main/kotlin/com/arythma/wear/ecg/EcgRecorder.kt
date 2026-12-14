package com.arythma.wear.ecg

import com.arythma.shared.log.ArLog
import com.arythma.wear.sensor.HealthServiceConnector
import com.arythma.wear.sensor.TrackerStream
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.ValueKey
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class EcgRecorder(private val connector: HealthServiceConnector) {
    /**
     * Must run while an activity is in the foreground (on-demand tracker rule).
     * Returns null when no complete 30 s recording was captured within [maxWaitMs].
     */
    suspend fun record(maxWaitMs: Long = MAX_WAIT_MS, onProgress: (EcgCapture) -> Unit): EcgRecordingResult {
        val stream = TrackerStream(connector.tracker(HealthTrackerType.ECG_ON_DEMAND), "ecg") { p ->
            EcgPoint(
                timestampMs = p.timestamp,
                mv = p.getValue(ValueKey.EcgSet.ECG_MV) ?: return@TrackerStream null,
                leadOff = p.getValue(ValueKey.EcgSet.LEAD_OFF) ?: EcgCapture.LEAD_OFF_UNKNOWN
            )
        }
        val capture = EcgCapture()
        withTimeoutOrNull(maxWaitMs) {
            stream.data.first { points ->
                capture.add(points)
                onProgress(capture)
                capture.isComplete
            }
        }
        if (!capture.isComplete) {
            ArLog.w(SCOPE, "ecg incomplete: ${capture.count} samples, contact=${capture.startMs != null}")
            return EcgRecordingResult.Incomplete(capture.count, hadContact = capture.startMs != null)
        }
        val recording = capture.toRecording(UUID.randomUUID().toString())
        ArLog.i(
            SCOPE,
            "ecg captured ${recording.samples.size} samples, lead-off ${"%.1f".format(
                capture.leadOffFraction * 100
            )}%"
        )
        return EcgRecordingResult.Complete(recording, capture.leadOffFraction)
    }

    companion object {
        private const val SCOPE = "ecg"
        const val MAX_WAIT_MS = 90_000L
    }
}

sealed interface EcgRecordingResult {
    data class Complete(val recording: com.arythma.shared.protocol.EcgRecording, val leadOffFraction: Float) :
        EcgRecordingResult

    data class Incomplete(val samples: Int, val hadContact: Boolean) : EcgRecordingResult
}
