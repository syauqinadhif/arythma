package com.arythma.mobile.inference

import com.arythma.mobile.signal.AccUnits
import com.arythma.shared.protocol.SensorBatch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchAnalyzerTest {
    private val gravityRaw = (9.81 / AccUnits.RAW_TO_MS2).roundToInt()

    private fun batch(moving: Boolean, irregular: Boolean, flags: Int = 0): SensorBatch {
        val n = 750
        val amplitudeRaw = 3.0 / AccUnits.RAW_TO_MS2
        val swing = IntArray(n) { if (moving) (amplitudeRaw * sin(2 * PI * 1.8 * it / 25)).roundToInt() else 0 }
        val ibi = if (irregular) {
            intArrayOf(520, 1010, 640, 930, 480, 1100, 700, 560, 990, 610) +
                intArrayOf(870, 450, 1050, 720, 580, 940, 500, 820, 660, 1000)
        } else {
            IntArray(36) { 820 + (it % 3) * 5 }
        }
        return SensorBatch(
            seq = 0,
            sessionId = "s",
            startEpochMs = 1_000L,
            accX = IntArray(n),
            accY = IntArray(n),
            accZ = IntArray(n) { gravityRaw + swing[it] },
            ibiMs = ibi,
            ibiStatus = IntArray(ibi.size),
            flags = flags
        )
    }

    private val gate = MotionGate(mapOf("mag_std" to 0.5))
    private val rule = AfRule(mapOf("nrmssd" to 0.1), minBeats = 8)

    @Test
    fun stillIrregularIsCleanAndIrregular() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(moving = false, irregular = true))!!
        assertEquals(true, a.clean)
        assertEquals(RhythmCall.IRREGULAR, a.rhythm)
        assertEquals(9.81, a.motion.getValue("mag_mean"), 0.01)
    }

    @Test
    fun stillRegularIsRegular() {
        assertEquals(RhythmCall.REGULAR, BatchAnalyzer(gate, rule).analyze(batch(false, irregular = false))!!.rhythm)
    }

    @Test
    fun movingIsGatedOut() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(moving = true, irregular = true))!!
        assertFalse(a.clean!!)
        assertNull(a.rhythm)
    }

    @Test
    fun accGapIsNotClean() {
        val a = BatchAnalyzer(gate, rule).analyze(batch(false, true, flags = SensorBatch.FLAG_ACC_GAP))!!
        assertEquals(false, a.clean)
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
    fun invalidIbisAreDropped() {
        val b = batch(false, irregular = false)
        val withErrors = SensorBatch(
            seq = 0,
            sessionId = "s",
            startEpochMs = 0,
            accX = b.accX,
            accY = b.accY,
            accZ = b.accZ,
            ibiMs = b.ibiMs,
            ibiStatus = IntArray(b.ibiMs.size) { if (it % 2 == 0) 0 else -1 }
        )
        assertEquals(18.0, BatchAnalyzer(null, null).analyze(withErrors)!!.rr.getValue("n"), 0.0)
    }

    @Test
    fun parsesThresholdFile() {
        val t = BaselineThresholds.parse(
            """{"source":"cinc2017 train v3","afRule":{"thresholds":{"nrmssd":0.08},"minBeats":8},"motionGate":{"thresholds":{"mag_std":0.4}}}"""
        )
        assertEquals(RhythmCall.IRREGULAR, t.afRule()!!.classify(mapOf("n" to 10.0, "nrmssd" to 0.09)))
        assertTrue(t.motionGate()!!.isClean(mapOf("mag_std" to 0.3)))
    }
}
