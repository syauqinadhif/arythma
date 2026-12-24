package com.arythma.mobile.inference

import com.arythma.mobile.signal.AccUnits
import com.arythma.shared.protocol.SensorBatch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchAnalyzerTest {
    private val gravityRaw = (9.81 / AccUnits.RAW_TO_MS2).roundToInt()

    private fun beatTimes(irregular: Boolean): List<Double> {
        val rng = Random(7)
        val out = ArrayList<Double>()
        var t = 0.2
        while (t < 29.5) {
            out += t
            t += if (irregular) 0.45 + 0.6 * rng.nextDouble() else 0.8
        }
        return out
    }

    private fun watchPpg(beats: List<Double>): IntArray = IntArray(750) { i ->
        val t = i / 25.0
        val pulse = beats.sumOf { b ->
            exp(-((t - b - 0.15) / 0.08).pow(2)) + 0.35 * exp(-((t - b - 0.42) / 0.1).pow(2))
        }
        (2_000_000 - 4_000 * pulse).roundToInt()
    }

    private fun batch(
        moving: Boolean,
        irregular: Boolean,
        flags: Int = 0,
        ibiMs: IntArray = IntArray(0),
        noise: Double = 0.0,
        missing: IntRange = IntRange.EMPTY,
        gapIndex: IntArray = IntArray(0),
        accN: Int = 750
    ): SensorBatch {
        val n = 750
        val amplitudeRaw = 3.0 / AccUnits.RAW_TO_MS2
        val swing = IntArray(n) { if (moving) (amplitudeRaw * sin(2 * PI * 1.8 * it / 25)).roundToInt() else 0 }
        return SensorBatch(
            seq = 0,
            sessionId = "s",
            startEpochMs = 1_000L,
            ppgGreen = watchPpg(beatTimes(irregular)).let { p ->
                val rng = Random(3)
                IntArray(n) { p[it] + (noise * rng.nextDouble(-1.0, 1.0)).roundToInt() }
                    .filterIndexed { i, _ -> i !in missing }.toIntArray()
            },
            accX = IntArray(accN),
            accY = IntArray(accN),
            accZ = IntArray(accN) { gravityRaw + swing[it] },
            ibiMs = ibiMs,
            ibiStatus = IntArray(ibiMs.size),
            flags = flags,
            ppgGapIndex = gapIndex
        )
    }

    private val gate = MotionGate(mapOf("mag_std" to 0.5))
    private val rule = AfRule(mapOf("pnn50" to 0.55, "nrmssd" to 0.1), minBeats = 15)

    @Test
    fun stillIrregularIsCleanAndIrregular() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(moving = false, irregular = true))!!
        assertEquals(true, a.clean)
        assertEquals(RhythmCall.IRREGULAR, a.rhythm)
        assertEquals(9.81, a.motion.getValue("mag_mean"), 0.01)
    }

    @Test
    fun stillRegularIsRegularAtItsRate() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(false, irregular = false))!!
        assertEquals(RhythmCall.REGULAR, a.rhythm)
        assertEquals(800.0, a.rr.getValue("mean_rr"), 5.0)
        assertTrue(a.rr.getValue("n") >= 33)
    }

    @Test
    fun malformedPulsesAreNotScored() {
        val strict = AfRule(mapOf("pnn50" to 0.55, "nrmssd" to 0.1), minBeats = 15, minSqi = 0.87)
        assertEquals(RhythmCall.IRREGULAR, BatchAnalyzer(gate, strict).analyze(batch(false, irregular = true))!!.rhythm)
        val a = BatchAnalyzer(gate, strict).analyze(batch(false, irregular = true, noise = 3_000.0))!!
        assertTrue(a.rr.getValue("sqi") < 0.87)
        assertEquals(RhythmCall.INSUFFICIENT, a.rhythm)
    }

    @Test
    fun samsungIbiIsIgnored() {
        val noisy = intArrayOf(350, 360, 1200, 340, 370, 355, 900, 345)
        val a = BatchAnalyzer(gate, rule).analyze(batch(false, irregular = false, ibiMs = noisy))!!
        assertEquals(RhythmCall.REGULAR, a.rhythm)
    }

    @Test
    fun movingIsGatedOut() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(moving = true, irregular = true))!!
        assertFalse(a.clean!!)
        assertNull(a.rhythm)
    }

    @Test
    fun accGapIsNotCleanWhenMuchIsMissing() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(false, true, flags = SensorBatch.FLAG_ACC_GAP, accN = 600))!!
        assertEquals(false, a.clean)
        val short = BatchAnalyzer(
            gate,
            rule
        ).analyze(batch(false, true, flags = SensorBatch.FLAG_ACC_GAP, accN = 725))!!
        assertEquals(true, short.clean)
    }

    @Test
    fun ppgGapFromAnOlderWatchAppIsInsufficient() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(false, true, flags = SensorBatch.FLAG_PPG_GAP))!!
        assertEquals(RhythmCall.INSUFFICIENT, a.rhythm)
    }

    @Test
    fun oneMissingSecondIsScoredWithoutAnIntervalAcrossIt() {
        val gapFlags = SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_ACC_GAP or SensorBatch.FLAG_GAPS_INDEXED
        val a = BatchAnalyzer(gate, rule).analyze(
            batch(false, irregular = false, gapFlags, missing = 400 until 425, gapIndex = intArrayOf(400), accN = 725)
        )!!
        assertEquals(true, a.clean)
        assertEquals(RhythmCall.REGULAR, a.rhythm)
        assertEquals(800.0, a.rr.getValue("mean_rr"), 5.0)
        assertTrue(a.rr.getValue("rmssd") < 20.0)
    }

    @Test
    fun gapsCoveringOverFivePercentAreInsufficient() {
        val gapFlags = SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_GAPS_INDEXED
        val a = BatchAnalyzer(gate, rule).analyze(
            batch(false, irregular = false, gapFlags, missing = 400 until 450, gapIndex = intArrayOf(400))
        )!!
        assertEquals(RhythmCall.INSUFFICIENT, a.rhythm)
    }

    @Test
    fun pausedForEcgIsSkipped() {
        assertNull(BatchAnalyzer(gate, rule).analyze(batch(false, true, flags = SensorBatch.FLAG_PAUSED_FOR_ECG)))
    }

    @Test
    fun withoutThresholdsOnlyFeatures() {
        val a = BatchAnalyzer(null, null).analyze(batch(false, true))!!
        assertNull(a.clean)
        assertNull(a.rhythm)
        assertTrue(a.rr.getValue("nrmssd") > 0.1)
    }

    @Test
    fun parsesThresholdFile() {
        val t = BaselineThresholds.parse(
            """{"source":"x","afRule":{"thresholds":{"nrmssd":0.08},"minBeats":8},"motionGate":{"thresholds":{"mag_std":0.4}}}"""
        )
        assertEquals(RhythmCall.IRREGULAR, t.afRule()!!.classify(mapOf("n" to 10.0, "nrmssd" to 0.09)))
        assertTrue(t.motionGate()!!.isClean(mapOf("mag_std" to 0.3)))
    }
}
