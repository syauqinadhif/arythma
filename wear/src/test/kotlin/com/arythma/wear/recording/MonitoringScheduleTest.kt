package com.arythma.wear.recording

import com.arythma.shared.protocol.Command
import com.arythma.shared.protocol.MonitoringScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringScheduleTest {
    private val t0 = 1_765_700_000_000L
    private val min = 60_000L

    @Test
    fun continuousIsAlwaysOnAfterOrigin() {
        val s = MonitoringSchedule.Continuous
        assertFalse(s.isOn(t0, t0 - 1))
        assertTrue(s.isOn(t0, t0))
        assertTrue(s.isOn(t0, t0 + 1_000 * min))
        assertEquals(t0, s.nextTransitionMs(t0, t0 - 1))
        assertNull(s.nextTransitionMs(t0, t0 + 5 * min))
    }

    @Test
    fun defaultIntervalIsTwoOnEightOff() {
        val s = MonitoringSchedule.fromMinutes(MonitoringSchedule.DEFAULT_ON_MIN, MonitoringSchedule.DEFAULT_OFF_MIN)
        assertEquals(MonitoringSchedule.Interval(2 * min, 8 * min), s)
        assertTrue(s.isOn(t0, t0))
        assertTrue(s.isOn(t0, t0 + 2 * min - 1))
        assertFalse(s.isOn(t0, t0 + 2 * min))
        assertFalse(s.isOn(t0, t0 + 10 * min - 1))
        assertTrue(s.isOn(t0, t0 + 10 * min))
        assertTrue(s.isOn(t0, t0 + 31 * min))
    }

    @Test
    fun nextTransitionAlternatesBetweenOnAndOffEdges() {
        val s = MonitoringSchedule.Interval(2 * min, 8 * min)
        assertEquals(t0 + 2 * min, s.nextTransitionMs(t0, t0))
        assertEquals(t0 + 2 * min, s.nextTransitionMs(t0, t0 + min))
        assertEquals(t0 + 10 * min, s.nextTransitionMs(t0, t0 + 2 * min))
        assertEquals(t0 + 10 * min, s.nextTransitionMs(t0, t0 + 9 * min))
        assertEquals(t0 + 12 * min, s.nextTransitionMs(t0, t0 + 10 * min))
        assertEquals(t0, s.nextTransitionMs(t0, t0 - 5))
    }

    @Test
    fun walkingTransitionsFlipsStateEachTime() {
        val s = MonitoringSchedule.Interval(1 * min, 4 * min)
        var now = t0
        var on = s.isOn(t0, now)
        repeat(20) {
            now = s.nextTransitionMs(t0, now)
            val next = s.isOn(t0, now)
            assertEquals(!on, next)
            on = next
        }
        assertEquals(t0 + 50 * min, now)
    }

    @Test
    fun onPeriodsAlignWithThirtySecondBatchWindows() {
        val s = MonitoringSchedule.Interval(2 * min, 8 * min)
        var now = t0
        repeat(10) {
            now = s.nextTransitionMs(t0, now)
            assertEquals(0L, (now - t0) % BatchAssembler.DEFAULT_WINDOW_MS)
        }
    }

    @Test
    fun fromCommandMapsSchemes() {
        assertEquals(MonitoringSchedule.Continuous, MonitoringSchedule.from(Command(issuedAtEpochMs = 0)))
        assertEquals(
            MonitoringSchedule.Interval(1 * min, 4 * min),
            MonitoringSchedule.from(
                Command(issuedAtEpochMs = 0, scheme = MonitoringScheme.INTERVAL, intervalOnMin = 1, intervalOffMin = 4)
            )
        )
        assertEquals(MonitoringSchedule.Continuous, MonitoringSchedule.fromMinutes(5, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroOnPeriodIsRejected() {
        MonitoringSchedule.fromMinutes(0, 8)
    }
}
