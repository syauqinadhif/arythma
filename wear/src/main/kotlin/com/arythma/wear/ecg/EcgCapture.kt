package com.arythma.wear.ecg

import com.arythma.shared.SignalConfig
import com.arythma.shared.protocol.EcgRecording

data class EcgPoint(val timestampMs: Long, val mv: Float, val leadOff: Int)

/** Collects [targetSamples] ECG samples, starting at the first electrode contact. */
class EcgCapture(private val targetSamples: Int = SignalConfig.ECG_HZ * SignalConfig.ECG_WINDOW_S) {
    private val samples = FloatArray(targetSamples)
    private val leadOff = IntArray(targetSamples)
    private var leadOffCount = 0

    var count = 0
        private set
    var startMs: Long? = null
        private set
    var lastLeadOff: Int = LEAD_OFF_UNKNOWN
        private set

    val isComplete: Boolean get() = count >= targetSamples
    val progress: Float get() = count.toFloat() / targetSamples
    val inContact: Boolean get() = lastLeadOff == LEAD_CONTACT
    val leadOffFraction: Float get() = if (count == 0) 0f else leadOffCount.toFloat() / count

    fun add(points: List<EcgPoint>) {
        for (p in points) {
            lastLeadOff = p.leadOff
            if (startMs == null) {
                if (p.leadOff != LEAD_CONTACT) continue
                startMs = p.timestampMs
            }
            if (isComplete) return
            samples[count] = p.mv
            leadOff[count] = p.leadOff
            if (p.leadOff != LEAD_CONTACT) leadOffCount++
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
        // ValueKey.EcgSet.LEAD_OFF: 0 = electrode in contact, any other value = no contact.
        const val LEAD_CONTACT = 0
        const val LEAD_OFF_UNKNOWN = Int.MIN_VALUE
    }
}
