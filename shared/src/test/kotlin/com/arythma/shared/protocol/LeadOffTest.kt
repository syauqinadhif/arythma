package com.arythma.shared.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LeadOffTest {
    @Test
    fun unreportedPointsInheritTheLastReport() {
        val raw = intArrayOf(0, -1, -1, 5, -1, -1, 0, -1)
        assertArrayEquals(intArrayOf(0, 0, 0, 5, 5, 5, 0, 0), LeadOff.effective(raw))
        assertEquals(3f / 8, LeadOff.fraction(raw), 1e-6f)
    }

    @Test
    fun watch6PatternOfOneReportPerTenPointsIsFullContact() {
        val raw = IntArray(1500) { if (it % 10 == 0) 0 else -1 }
        assertEquals(0f, LeadOff.fraction(raw), 0f)
    }

    @Test
    fun nothingReportedYetCountsAsNoContact() {
        assertEquals(1f, LeadOff.fraction(intArrayOf(-1, -1)), 0f)
        assertEquals(0f, LeadOff.fraction(IntArray(0)), 0f)
    }
}
