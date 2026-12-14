package com.arythma.mobile.transport

/** Batches skip no `seq` on the watch (ADR-010), so any hole here is a lost batch. */
object SeqGaps {
    /** Range newly missing after receiving [seq] when the highest stored seq was [previousMax]. */
    fun newGap(previousMax: Long?, seq: Long): LongRange? {
        val expected = (previousMax ?: -1L) + 1
        return if (seq > expected) expected until seq else null
    }

    /** Missing ranges in ascending [sortedSeqs], counted from seq 0. */
    fun missing(sortedSeqs: List<Long>): List<LongRange> {
        val gaps = ArrayList<LongRange>()
        var expected = 0L
        for (seq in sortedSeqs) {
            if (seq > expected) gaps += expected until seq
            if (seq >= expected) expected = seq + 1
        }
        return gaps
    }

    fun count(ranges: List<LongRange>): Long = ranges.sumOf { it.last - it.first + 1 }
}
