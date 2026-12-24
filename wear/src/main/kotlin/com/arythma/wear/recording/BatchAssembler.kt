package com.arythma.wear.recording

import com.arythma.shared.protocol.SensorBatch
import com.arythma.wear.sensor.AccSample
import com.arythma.wear.sensor.HeartRateSample
import com.arythma.wear.sensor.PpgSample
import java.util.TreeMap

enum class Stream(val nominalPeriodMs: Long, val gapFlag: Int) {
    PPG(40, SensorBatch.FLAG_PPG_GAP),
    ACC(40, SensorBatch.FLAG_ACC_GAP),
    HR(1_000, SensorBatch.FLAG_IBI_GAP)
}

/**
 * Groups sensor samples into fixed windows aligned to [originMs] by sample timestamp.
 * Not thread-safe: feed it from a single coroutine.
 */
class BatchAssembler(
    private val sessionId: String,
    private val originMs: Long,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxLagMs: Long = DEFAULT_MAX_LAG_MS,
    private val hrWaitMs: Long = DEFAULT_HR_WAIT_MS,
    private val expectedStreams: Set<Stream> = Stream.entries.toSet()
) {
    private val pending = TreeMap<Long, WindowBuffer>()
    private val pauses = ArrayList<LongRange>()
    private val latest = HashMap<Stream, Long>()
    private var nextSeq = 0L
    private var nextWindow = 0L

    var droppedSamples = 0L
        private set

    fun addPpg(samples: List<PpgSample>): List<SensorBatch> {
        samples.forEach { s -> put(Stream.PPG, s.timestampMs) { it.ppg += s } }
        return closeReady()
    }

    fun addAcc(samples: List<AccSample>): List<SensorBatch> {
        samples.forEach { s -> put(Stream.ACC, s.timestampMs) { it.acc += s } }
        return closeReady()
    }

    fun addHeartRate(samples: List<HeartRateSample>): List<SensorBatch> {
        samples.forEach { s -> put(Stream.HR, s.timestampMs) { it.hr += s } }
        return closeReady()
    }

    /** Marks [fromMs, toMs) as a deliberate pause (e.g. continuous trackers stopped for an ECG). */
    fun notePause(fromMs: Long, toMs: Long) {
        if (toMs > fromMs) pauses += fromMs until toMs
    }

    fun flush(): List<SensorBatch> {
        val newest = latest.values.maxOrNull() ?: return emptyList()
        val out = ArrayList<SensorBatch>(pending.size)
        while (pending.isNotEmpty()) {
            val index = pending.firstKey()
            out += emit(index, minOf(windowEnd(index), newest + 1))
        }
        return out
    }

    private inline fun put(stream: Stream, timestampMs: Long, add: (WindowBuffer) -> Unit) {
        val index = Math.floorDiv(timestampMs - originMs, windowMs)
        if (index < nextWindow) {
            droppedSamples++
            return
        }
        add(pending.getOrPut(index) { WindowBuffer() })
        latest[stream] = maxOf(latest[stream] ?: Long.MIN_VALUE, timestampMs)
    }

    private fun closeReady(): List<SensorBatch> {
        val out = ArrayList<SensorBatch>()
        while (pending.isNotEmpty()) {
            val index = pending.firstKey()
            val end = windowEnd(index)
            val newest = latest.values.max()
            val ready = expectedStreams.all { s ->
                (latest[s] ?: Long.MIN_VALUE) >= end || newest - end >= if (s == Stream.HR) hrWaitMs else maxLagMs
            }
            if (!ready) break
            out += emit(index, end)
        }
        return out
    }

    private fun emit(index: Long, effectiveEnd: Long): SensorBatch {
        val buffer = pending.remove(index)!!
        nextWindow = index + 1
        val start = windowStart(index)
        val ppg = buffer.ppg.sortedBy { it.timestampMs }
        val acc = buffer.acc.sortedBy { it.timestampMs }
        val hr = buffer.hr.sortedBy { it.timestampMs }

        var flags = SensorBatch.FLAG_GAPS_INDEXED
        val timestamps = mapOf(
            Stream.PPG to ppg.map { it.timestampMs },
            Stream.ACC to acc.map { it.timestampMs },
            Stream.HR to hr.map { it.timestampMs }
        )
        for (stream in expectedStreams) {
            if (hasGap(timestamps.getValue(stream), start, effectiveEnd, stream.nominalPeriodMs)) {
                flags = flags or stream.gapFlag
            }
        }
        val windowEnd = windowEnd(index)
        if (pauses.any { it.first < windowEnd && it.last >= start }) flags = flags or SensorBatch.FLAG_PAUSED_FOR_ECG
        pauses.removeAll { it.last < windowEnd }

        val ibiMs = ArrayList<Int>()
        val ibiStatus = ArrayList<Int>()
        for (sample in hr) {
            sample.ibiMs.forEachIndexed { i, ibi ->
                ibiMs += ibi
                // A missing status is treated like the SDK's -1 (error) so the IBI is never used as valid.
                ibiStatus += sample.ibiStatus.getOrElse(i) { IBI_STATUS_ERROR }
            }
        }

        return SensorBatch(
            seq = nextSeq++,
            sessionId = sessionId,
            startEpochMs = start,
            ppgGreen = IntArray(ppg.size) { ppg[it].green },
            accX = IntArray(acc.size) { acc[it].x },
            accY = IntArray(acc.size) { acc[it].y },
            accZ = IntArray(acc.size) { acc[it].z },
            ibiMs = ibiMs.toIntArray(),
            flags = flags,
            ibiStatus = ibiStatus.toIntArray(),
            ppgGapIndex = gapIndices(timestamps.getValue(Stream.PPG), Stream.PPG.nominalPeriodMs)
        )
    }

    private fun windowStart(index: Long) = originMs + index * windowMs

    private fun windowEnd(index: Long) = windowStart(index + 1)

    private class WindowBuffer {
        val ppg = ArrayList<PpgSample>()
        val acc = ArrayList<AccSample>()
        val hr = ArrayList<HeartRateSample>()
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 30_000L

        // Screen-off delivery is batched by the platform (HR: "600 samples every 10 minutes").
        const val DEFAULT_MAX_LAG_MS = 12 * 60_000L

        // Screen-off HR arrives in ~10 min bursts and its IBI is unused (ADR-021), so it must not hold windows back.
        const val DEFAULT_HR_WAIT_MS = 5_000L

        const val IBI_STATUS_ERROR = -1

        internal fun gapIndices(timestamps: List<Long>, periodMs: Long): IntArray =
            (1 until timestamps.size).filter { timestamps[it] - timestamps[it - 1] > 2 * periodMs }.toIntArray()

        internal fun hasGap(timestamps: List<Long>, start: Long, end: Long, periodMs: Long): Boolean {
            if (timestamps.isEmpty()) return true
            val limit = 2 * periodMs
            if (timestamps.first() - start > limit || end - timestamps.last() > limit) return true
            return timestamps.zipWithNext().any { (a, b) -> b - a > limit }
        }
    }
}
