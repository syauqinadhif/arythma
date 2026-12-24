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
        val indexed = batch.flags and SensorBatch.FLAG_GAPS_INDEXED != 0
        val gaps = if (indexed) batch.ppgGapIndex else IntArray(0)
        val pulses = PpgPeaks.ppiAndSqi(ppg, SignalConfig.PPG_HZ, WATCH_PPG_INVERTED, gaps)
        val rr = Features.rrIrregularity(pulses.ppiMs) + ("sqi" to pulses.sqi)
        val accOk = batch.flags and SensorBatch.FLAG_ACC_GAP == 0 || n >= MIN_COVERAGE * SAMPLES_PER_BATCH
        val ppgOk = batch.flags and SensorBatch.FLAG_PPG_GAP == 0 ||
            (indexed && ppg.size >= MIN_COVERAGE * SAMPLES_PER_BATCH)
        val clean = gate?.let { accOk && it.isClean(motion) }
        val rhythm = when {
            clean != true -> null
            !ppgOk -> RhythmCall.INSUFFICIENT
            else -> rule?.classify(rr)
        }
        return WindowAnalysis(batch.sessionId, batch.startEpochMs, BATCH_MS, motion, rr, clean, rhythm)
    }

    companion object {
        const val BATCH_MS = 30_000L
        const val METHOD = "ppi_rule_v1"
        const val MIN_COVERAGE = 0.95
        private const val SAMPLES_PER_BATCH = BATCH_MS / 1000 * SignalConfig.PPG_HZ

        // Watch green PPG is reflected light, which dips at each pulse (ADR-022).
        const val WATCH_PPG_INVERTED = true
    }
}
