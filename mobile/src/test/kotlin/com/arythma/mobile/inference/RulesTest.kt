package com.arythma.mobile.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test
    fun afRuleMirrorsPython() {
        val rule = AfRule(mapOf("nrmssd" to 0.1, "sampen" to 0.5), minBeats = 10)
        assertEquals(RhythmCall.INSUFFICIENT, rule.classify(mapOf("n" to 5.0, "nrmssd" to 1.0, "sampen" to 1.0)))
        assertEquals(RhythmCall.IRREGULAR, rule.classify(mapOf("n" to 20.0, "nrmssd" to 0.2, "sampen" to 0.6)))
        assertEquals(RhythmCall.REGULAR, rule.classify(mapOf("n" to 20.0, "nrmssd" to 0.2, "sampen" to 0.4)))
        assertEquals(
            RhythmCall.INSUFFICIENT,
            rule.classify(mapOf("n" to 20.0, "nrmssd" to 0.2, "sampen" to Double.NaN))
        )
    }

    @Test
    fun motionGateMirrorsPython() {
        val gate = MotionGate(mapOf("mag_std" to 0.5, "band_energy" to 0.1))
        assertTrue(gate.isClean(mapOf("mag_std" to 0.5, "band_energy" to 0.0)))
        assertFalse(gate.isClean(mapOf("mag_std" to 0.6, "band_energy" to 0.0)))
        assertFalse(gate.isClean(mapOf("mag_std" to Double.NaN, "band_energy" to 0.0)))
    }
}
