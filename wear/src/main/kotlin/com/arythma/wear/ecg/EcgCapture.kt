package com.arythma.wear.ecg

import com.arythma.shared.SignalConfig
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.LeadOff

data class EcgPoint(val timestampMs: Long, val mv: Float, val leadOff: Int)

/** Collects [targetSamples] ECG samples of unbroken electrode contact; losing contact restarts the count. */
class EcgCapture(private val targetSamples: Int = SignalConfig.ECG_HZ * SignalConfig.ECG_WINDOW_S) {
    private val samples = FloatArray(targetSamples)
    private val leadOff = IntArray(targetSamples)

    var count = 0
        private set
    var startMs: Long? = null
        private set
    var lastLeadOff: Int = LEAD_OFF_UNKNOWN
        private set
    var restarts = 0
        private set

    val isComplete: Boolean get() = count >= targetSamples
    val progress: Float get() = count.toFloat() / targetSamples
    val inContact: Boolean get() = lastLeadOff == LEAD_CONTACT
    val leadOffFraction: Float get() = LeadOff.fraction(leadOff.copyOf(count))
    val hadContact: Boolean get() = startMs != null || restarts > 0

    fun add(points: List<EcgPoint>) {
        for (p in points) {
            if (LeadOff.isReported(p.leadOff)) lastLeadOff = p.leadOff
            val flag = if (lastLeadOff == LEAD_OFF_UNKNOWN) NO_CONTACT else lastLeadOff
            if (isComplete) return
            if (flag != LEAD_CONTACT) {
                // A lifted finger leaves a large step that the ECG model reads as noise (Watch6 test, 24 Dec).
                if (startMs != null) restarts++
                startMs = null
                count = 0
                continue
            }
            if (startMs == null) startMs = p.timestampMs
            samples[count] = p.mv
            leadOff[count] = flag
            count++
        }
    }

    fun toRecording(id: String): EcgRecording {
        val start = checkNotNull(startMs) { "no electrode contact yet" }
        return EcgRecording(
            id = id,
            startEpochMs = start,
            sampleHz = SignalConfig.ECG_HZ,
            samples = samples.copyOf(count),
            leadOffFlags = leadOff.copyOf(count)
        )
    }

    companion object {
        const val LEAD_CONTACT = LeadOff.CONTACT
        const val NO_CONTACT = 5
        const val LEAD_OFF_UNKNOWN = Int.MIN_VALUE
    }
}
