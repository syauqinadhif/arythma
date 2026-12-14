package com.arythma.wear.ecg

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EcgCaptureTest {
    private fun points(from: Int, until: Int, leadOff: Int = 0) =
        (from until until).map { EcgPoint(timestampMs = 1_000L + it * 2, mv = it / 100f, leadOff = leadOff) }

    @Test
    fun samplesBeforeFirstContactAreIgnored() {
        val c = EcgCapture(targetSamples = 10)
        c.add(points(0, 5, leadOff = 5))

        assertNull(c.startMs)
        assertEquals(0, c.count)
        assertFalse(c.inContact)

        c.add(points(5, 8))
        assertEquals(1_010L, c.startMs)
        assertEquals(3, c.count)
        assertTrue(c.inContact)
    }

    @Test
    fun stopsAtTargetAndBuildsRecording() {
        val c = EcgCapture(targetSamples = 10)
        c.add(points(0, 25))

        assertTrue(c.isComplete)
        assertEquals(1f, c.progress, 0f)
        val rec = c.toRecording("e1")
        assertEquals(10, rec.samples.size)
        assertEquals(500, rec.sampleHz)
        assertEquals(1_000L, rec.startEpochMs)
        assertArrayEquals(FloatArray(10) { it / 100f }, rec.samples, 0f)
    }

    @Test
    fun leadOffAfterStartIsKeptPerSampleAndCounted() {
        val c = EcgCapture(targetSamples = 10)
        c.add(points(0, 5))
        c.add(points(5, 7, leadOff = 3))
        c.add(points(7, 10))

        val rec = c.toRecording("e1")
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 0, 3, 3, 0, 0, 0), rec.leadOffFlags)
        assertEquals(0.2f, c.leadOffFraction, 1e-6f)
    }

    @Test
    fun defaultTargetIsThirtySecondsAt500Hz() {
        val c = EcgCapture()
        c.add(points(0, 15_000))
        assertTrue(c.isComplete)
        assertEquals(15_000, c.toRecording("e").samples.size)
    }

    @Test(expected = IllegalStateException::class)
    fun recordingWithoutContactThrows() {
        EcgCapture(targetSamples = 10).toRecording("e")
    }
}
