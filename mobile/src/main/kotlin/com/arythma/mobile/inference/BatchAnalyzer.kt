package com.arythma.mobile.inference

import com.arythma.mobile.signal.AccUnits
import com.arythma.mobile.signal.Features
import com.arythma.mobile.signal.PpgPeaks
import com.arythma.shared.SignalConfig
import com.arythma.shared.protocol.SensorBatch

data class WindowAnalysis(
    val sessionId: String,
    val startEpochMs: Long,
    val durationMs: Long,
    val motion: Map<String, Double>,
    val rr: Map<String, Double>,
    val clean: Boolean?,
    val rhythm: RhythmCall?
)

/** Training-free stage per 30 s batch: ACC motion gate, then the irregularity rule on PPG pulse intervals. */
class BatchAnalyzer(private val gate: MotionGate?, private val rule: AfRule?) {
    /** Null for batches cut short by an ECG recording (continuous data is invalid then). */
    fun analyze(batch: SensorBatch): WindowAnalysis? {
        if (batch.flags and SensorBatch.FLAG_PAUSED_FOR_ECG != 0) return null
        val n = minOf(batch.accX.size, batch.accY.size, batch.accZ.size)
        val motion = Features.motion(
            DoubleArray(n) { batch.accX[it] * AccUnits.RAW_TO_MS2 },
            DoubleArray(n) { batch.accY[it] * AccUnits.RAW_TO_MS2 },
            DoubleArray(n) { batch.accZ[it] * AccUnits.RAW_TO_MS2 },
            SignalConfig.ACC_HZ.toDouble()
        )
        val ppg = DoubleArray(batch.ppgGreen.size) { batch.ppgGreen[it].toDouble() }
        val beats = PpgPeaks.beats(ppg, SignalConfig.PPG_HZ, invert = WATCH_PPG_INVERTED)
        val rr = Features.rrIrregularity(PpgPeaks.ppiMs(beats)) + ("sqi" to beats.sqi)
        val clean = gate?.let { batch.flags and SensorBatch.FLAG_ACC_GAP == 0 && it.isClean(motion) }
        val rhythm = when {
            clean != true -> null
            batch.flags and SensorBatch.FLAG_PPG_GAP != 0 -> RhythmCall.INSUFFICIENT
            else -> rule?.classify(rr)
        }
        return WindowAnalysis(batch.sessionId, batch.startEpochMs, BATCH_MS, motion, rr, clean, rhythm)
    }

    companion object {
        const val BATCH_MS = 30_000L
        const val METHOD = "ppi_rule_v1"

        // Watch green PPG is reflected light, which dips at each pulse (ADR-022).
        const val WATCH_PPG_INVERTED = true
    }
}
