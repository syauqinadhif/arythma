package com.arythma.mobile.replay

import com.arythma.mobile.inference.AfRule
import com.arythma.mobile.inference.BatchAnalyzer
import com.arythma.mobile.inference.MotionGate
import com.arythma.mobile.inference.RhythmCall
import com.arythma.shared.protocol.SensorBatch
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayFileTest {
    private fun watchPpg(seconds: Int, irregular: Boolean): IntArray {
        val rng = Random(11)
        val beats = generateSequence(0.2) { it + if (irregular) 0.45 + 0.6 * rng.nextDouble() else 0.8 }
            .takeWhile { it < seconds - 0.5 }.toList()
        return IntArray(seconds * 25) { i ->
            val t = i / 25.0
            val pulse = beats.sumOf { b ->
                exp(-((t - b - 0.15) / 0.08).pow(2)) + 0.35 * exp(-((t - b - 0.42) / 0.1).pow(2))
            }
            (2_000_000 - 4_000 * pulse).roundToInt()
        }
    }

    private fun ppgJson(ppg: IntArray, hz: Int = 25) =
        """{"version":1,"kind":"ppg","label":"AF","source":"test","expected":{"irregular":3},""" +
            """"ppgHz":$hz,"ppg":[${ppg.joinToString(",")}]}"""

    @Test
    fun ppgBecomesWholeBatchesEndingAtTheGivenTime() {
        val file = ReplayFile.parse(ppgJson(watchPpg(95, irregular = false)))
        val batches = file.toBatches("replay-s", endEpochMs = 1_000_000L)
        assertEquals(3, batches.size)
        assertEquals(listOf(0L, 1L, 2L), batches.map { it.seq })
        assertEquals(1_000_000L - 90_000L, batches.first().startEpochMs)
        assertEquals(1_000_000L - 30_000L, batches.last().startEpochMs)
        assertTrue(batches.all { it.ppgGreen.size == 750 && it.accZ.size == 750 })
        assertTrue(batches.all { it.flags == SensorBatch.FLAG_GAPS_INDEXED })
    }

    @Test
    fun replayedAfIsScoredLikeWatchData() {
        val analyzer = BatchAnalyzer(
            MotionGate(mapOf("mag_std" to 0.75)),
            AfRule(mapOf("pnn50" to 0.55, "nrmssd" to 0.134), minBeats = 15, minSqi = 0.87)
        )
        val af = ReplayFile.parse(ppgJson(watchPpg(60, irregular = true))).toBatches("replay-a", 0L)
        val sinus = ReplayFile.parse(ppgJson(watchPpg(60, irregular = false))).toBatches("replay-b", 0L)
        assertTrue(af.map { analyzer.analyze(it)!! }.all { it.clean == true && it.rhythm == RhythmCall.IRREGULAR })
        assertTrue(sinus.map { analyzer.analyze(it)!! }.all { it.rhythm == RhythmCall.REGULAR })
    }

    @Test
    fun ecgKeepsItsRateAndHasFullContact() {
        val file = ReplayFile.parse(
            """{"version":1,"kind":"ecg","label":"A","source":"t","sampleHz":300,"samples":[0.1,-0.2,0.3]}"""
        )
        val ecg = file.toEcg("replay-ecg-1", 5L)
        assertEquals(300, ecg.sampleHz)
        assertEquals(3, ecg.samples.size)
        assertTrue(ecg.leadOffFlags.all { it == 0 })
    }

    @Test
    fun unsupportedFilesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ReplayFile.parse("""{"version":2,"kind":"ppg","label":"AF","source":"t"}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReplayFile.parse(ppgJson(IntArray(750), hz = 125)).toBatches("replay-x", 0L)
        }
    }
}
