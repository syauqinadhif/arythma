package com.arythma.wear.recording

import com.arythma.shared.protocol.SensorBatch
import com.arythma.wear.sensor.AccSample
import com.arythma.wear.sensor.HeartRateSample
import com.arythma.wear.sensor.PpgSample
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchAssemblerTest {
    private val origin = 1_765_700_000_000L

    private fun ppg(fromMs: Long, toMs: Long, skip: LongRange? = null) = (fromMs until toMs step 40)
        .filter { skip == null || it !in skip }
        .map { PpgSample(origin + it, green = (it / 40).toInt(), status = 0) }

    private fun acc(fromMs: Long, toMs: Long) =
        (fromMs until toMs step 40).map { AccSample(origin + it, x = (it / 40).toInt(), y = 1, z = -1) }

    private fun hr(fromMs: Long, toMs: Long) = (fromMs until toMs step 1_000).map {
        HeartRateSample(origin + it, bpm = 70, status = 1, ibiMs = listOf(850), ibiStatus = listOf(0))
    }

    private fun assembler(vararg streams: Stream = Stream.entries.toTypedArray()) =
        BatchAssembler(sessionId = "s1", originMs = origin, expectedStreams = streams.toSet())

    private fun BatchAssembler.feed(fromMs: Long, toMs: Long): List<SensorBatch> = (fromMs until toMs step 1_000)
        .flatMap { t ->
            val e = minOf(t + 1_000, toMs)
            addPpg(ppg(t, e)) + addAcc(acc(t, e)) + addHeartRate(hr(t, e))
        }

    @Test
    fun steadyStreamsProduceFullWindowsAndAPartialOnFlush() {
        val a = assembler()

        val closed = a.feed(0, 65_000)
        val flushed = a.flush()

        assertEquals(2, closed.size)
        assertEquals(1, flushed.size)
        val all = closed + flushed
        assertEquals(listOf(0L, 1L, 2L), all.map { it.seq })
        assertEquals(listOf(origin, origin + 30_000, origin + 60_000), all.map { it.startEpochMs })
        closed.forEach { b ->
            assertEquals(750, b.ppgGreen.size)
            assertEquals(750, b.accX.size)
            assertEquals(30, b.ibiMs.size)
            assertEquals(30, b.ibiStatus.size)
            assertEquals(SensorBatch.FLAG_GAPS_INDEXED, b.flags)
            assertEquals(0, b.ppgGapIndex.size)
            assertEquals("s1", b.sessionId)
        }
        assertEquals(125, flushed.single().ppgGreen.size)
        assertEquals(0, flushed.single().flags and (SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_ACC_GAP))
    }

    @Test
    fun samplesKeepTimeOrderWithinWindow() {
        val a = assembler(Stream.PPG)
        a.addPpg(ppg(0, 30_000).reversed())

        val batch = a.addPpg(ppg(30_000, 30_040)).single()

        assertArrayEquals(IntArray(750) { it }, batch.ppgGreen)
    }

    @Test
    fun sampleAtWindowEndBelongsToNextWindow() {
        val a = assembler(Stream.PPG)
        a.addPpg(listOf(PpgSample(origin + 29_999, 1, 0)))

        val closed = a.addPpg(listOf(PpgSample(origin + 30_000, 2, 0)))
        val next = a.flush().single()

        assertArrayEquals(intArrayOf(1), closed.single().ppgGreen)
        assertArrayEquals(intArrayOf(2), next.ppgGreen)
        assertEquals(origin + 30_000, next.startEpochMs)
    }

    @Test
    fun missingSecondOfPpgSetsOnlyPpgGapFlag() {
        val a = assembler()
        a.addPpg(ppg(0, 31_000, skip = 10_000L until 11_000L))
        a.addAcc(acc(0, 31_000))

        val batch = a.addHeartRate(hr(0, 31_000)).single()

        assertEquals(SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_GAPS_INDEXED, batch.flags)
        assertEquals(725, batch.ppgGreen.size)
        assertArrayEquals(intArrayOf(250), batch.ppgGapIndex)
    }

    @Test
    fun windowWaitsForTheSlowestStream() {
        val a = assembler()

        val beforePpg = a.addAcc(acc(0, 61_000)) + a.addHeartRate(hr(0, 61_000))
        val afterPpg = a.addPpg(ppg(0, 61_000))

        assertTrue(beforePpg.isEmpty())
        assertEquals(2, afterPpg.size)
        assertTrue(afterPpg.all { it.ppgGreen.size == 750 })
    }

    @Test
    fun lateHeartRateDoesNotHoldWindowsBack() {
        val a = assembler()

        val closed = (0L until 66_000L step 1_000).flatMap { t ->
            a.addPpg(ppg(t, t + 1_000)) + a.addAcc(acc(t, t + 1_000))
        }
        val late = a.addHeartRate(hr(0, 60_000))

        assertEquals(2, closed.size)
        assertTrue(closed.all { it.ppgGreen.size == 750 && it.flags and SensorBatch.FLAG_IBI_GAP != 0 })
        assertTrue(late.isEmpty())
        assertEquals(60L, a.droppedSamples)
    }

    @Test
    fun streamThatNeverArrivesIsForcedOutAfterMaxLag() {
        val a = BatchAssembler("s1", origin, maxLagMs = 60_000)
        a.addPpg(ppg(0, 30_000))

        val closed = a.addAcc(acc(0, 91_000))

        assertEquals(1, closed.size)
        val batch = closed.single()
        assertEquals(SensorBatch.FLAG_IBI_GAP or SensorBatch.FLAG_GAPS_INDEXED, batch.flags)
        assertEquals(0, batch.ibiMs.size)
    }

    @Test
    fun emptyWindowsAreSkippedWithoutConsumingSeq() {
        val a = assembler()
        val first = a.feed(0, 30_000)
        val gapEnds = a.feed(300_000, 331_000)

        val all = first + gapEnds + a.flush()

        assertEquals(listOf(0L, 1L, 2L), all.map { it.seq })
        assertEquals(origin, all[0].startEpochMs)
        assertEquals(origin + 300_000, all[1].startEpochMs)
    }

    @Test
    fun lateSampleForClosedWindowIsDroppedAndCounted() {
        val a = assembler(Stream.PPG)
        a.addPpg(ppg(0, 31_000))

        val result = a.addPpg(listOf(PpgSample(origin + 5_000, 9, 0)))

        assertTrue(result.isEmpty())
        assertEquals(1L, a.droppedSamples)
    }

    @Test
    fun samplesBeforeOriginAreDropped() {
        val a = assembler(Stream.PPG)
        a.addPpg(listOf(PpgSample(origin - 40, 1, 0)))

        assertEquals(1L, a.droppedSamples)
        assertTrue(a.flush().isEmpty())
    }

    @Test
    fun ibiStatusIsPaddedWithErrorWhenShorterThanIbiList() {
        val a = assembler(Stream.HR)
        a.addHeartRate(listOf(HeartRateSample(origin, 70, 1, ibiMs = listOf(800, 810), ibiStatus = listOf(0))))

        val batch = a.flush().single()

        assertArrayEquals(intArrayOf(800, 810), batch.ibiMs)
        assertArrayEquals(intArrayOf(0, BatchAssembler.IBI_STATUS_ERROR), batch.ibiStatus)
    }

    @Test
    fun gapIndicesMarkTheSampleAfterEachInteriorGap() {
        assertArrayEquals(intArrayOf(2, 3), BatchAssembler.gapIndices(listOf(0L, 40L, 200L, 400L, 440L), 40))
        assertEquals(0, BatchAssembler.gapIndices(listOf(100L, 140L, 180L), 40).size)
    }

    @Test
    fun hasGapChecksEdgesAndInteriorSpacing() {
        assertTrue(BatchAssembler.hasGap(emptyList(), 0, 1_000, 40))
        assertTrue(BatchAssembler.hasGap(listOf(100L, 140L), 0, 200, 40))
        assertTrue(BatchAssembler.hasGap(listOf(0L, 40L), 0, 200, 40))
        assertTrue(BatchAssembler.hasGap(listOf(0L, 40L, 200L), 0, 240, 40))
        assertEquals(false, BatchAssembler.hasGap(listOf(0L, 40L, 80L, 120L), 0, 160, 40))
    }

    @Test
    fun flushOnEmptyAssemblerReturnsNothing() {
        assertTrue(assembler().flush().isEmpty())
    }

    @Test
    fun windowOverlappingPauseIsFlaggedAndOthersAreNot() {
        val a = assembler(Stream.PPG)
        val all = a.addPpg(ppg(0, 10_000)).toMutableList()
        a.notePause(origin + 10_000, origin + 40_000)
        all += a.addPpg(ppg(40_000, 61_000))
        all += a.flush()

        assertEquals(3, all.size)
        assertEquals(
            listOf(true, true, false),
            all.map { it.flags and SensorBatch.FLAG_PAUSED_FOR_ECG != 0 }
        )
    }
}
