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
    fun losingContactRestartsTheCount() {
        val c = EcgCapture(targetSamples = 10)
        c.add(points(0, 5))
        c.add(points(5, 7, leadOff = 5))
        assertEquals(0, c.count)
        assertNull(c.startMs)
        assertEquals(1, c.restarts)
        assertTrue(c.hadContact)

        c.add(points(7, 20))
        val rec = c.toRecording("e1")
        assertEquals(1_014L, rec.startEpochMs)
        assertArrayEquals(FloatArray(10) { (it + 7) / 100f }, rec.samples, 0f)
        assertArrayEquals(IntArray(10), rec.leadOffFlags)
        assertEquals(0f, c.leadOffFraction, 0f)
    }

    @Test
    fun watch6ReportsLeadOffOncePerTenPoints() {
        val c = EcgCapture(targetSamples = 30)
        val raw = IntArray(40) { if (it % 10 == 0) 0 else -1 }.also { it[10] = 5 }
        c.add(raw.mapIndexed { i, f -> EcgPoint(1_000L + i * 2, i / 100f, f) })

        assertEquals(1, c.restarts)
        assertEquals(20, c.count)
        assertEquals(1_040L, c.startMs)
        assertTrue(c.inContact)
    }

    @Test
    fun unreportedPointsBeforeAnyReportDoNotStartTheCapture() {
        val c = EcgCapture(targetSamples = 10)
        c.add(points(0, 3, leadOff = -1))
        assertNull(c.startMs)
        c.add(listOf(EcgPoint(2_000L, 0f, 0)) + points(4, 6, leadOff = -1))
        assertEquals(2_000L, c.startMs)
        assertEquals(3, c.count)
        assertTrue(c.inContact)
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
