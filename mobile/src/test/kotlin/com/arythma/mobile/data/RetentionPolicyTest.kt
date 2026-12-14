package com.arythma.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RetentionPolicyTest {
    @Test
    fun cutoffIsDaysBeforeNow() {
        val now = 100L * 86_400_000L
        assertEquals(now - 14L * 86_400_000L, RetentionPolicy().cutoffEpochMs(now))
        assertEquals(now - 86_400_000L, RetentionPolicy(1).cutoffEpochMs(now))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroDays() {
        RetentionPolicy(0)
    }
}
