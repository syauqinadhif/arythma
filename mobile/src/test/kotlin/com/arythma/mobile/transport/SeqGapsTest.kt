package com.arythma.mobile.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeqGapsTest {
    @Test
    fun newGapOnlyWhenSeqJumps() {
        assertNull(SeqGaps.newGap(null, 0))
        assertNull(SeqGaps.newGap(4, 5))
        assertNull(SeqGaps.newGap(9, 3))
        assertEquals(5L..7L, SeqGaps.newGap(4, 8))
        assertEquals(0L..2L, SeqGaps.newGap(null, 3))
    }

    @Test
    fun missingRangesIncludingLeadingGap() {
        assertEquals(emptyList<LongRange>(), SeqGaps.missing(emptyList()))
        assertEquals(emptyList<LongRange>(), SeqGaps.missing(listOf(0, 1, 2)))
        assertEquals(listOf(0L..1L, 3L..3L, 6L..9L), SeqGaps.missing(listOf(2, 4, 5, 10)))
    }

    @Test
    fun countsMissingSeqs() {
        assertEquals(7L, SeqGaps.count(listOf(0L..1L, 3L..3L, 6L..9L)))
    }
}
