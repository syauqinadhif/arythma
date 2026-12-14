package com.arythma.wear.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

class SampleRateEstimatorTest {
    @Test
    fun emptyOrSingleSampleIsZero() {
        val rate = SampleRateEstimator()
        assertEquals(0.0, rate.ratePerSecond(), 0.0)
        rate.add(1_000)
        assertEquals(0.0, rate.ratePerSecond(), 0.0)
    }

    @Test
    fun steady25HzStream() {
        val rate = SampleRateEstimator(windowMs = 5_000)
        repeat(500) { rate.add(it * 40L) }
        assertEquals(25.0, rate.ratePerSecond(), 0.01)
    }

    @Test
    fun batchedDeliveryUsesTimestampsNotArrival() {
        val rate = SampleRateEstimator(windowMs = 5_000)
        val batch = (0 until 250).map { 100_000L + it * 40L }
        batch.forEach(rate::add)
        assertEquals(25.0, rate.ratePerSecond(), 0.01)
    }

    @Test
    fun oldSamplesLeaveTheWindow() {
        val rate = SampleRateEstimator(windowMs = 5_000)
        repeat(250) { rate.add(it * 40L) }
        repeat(5) { rate.add(60_000L + it * 1_000L) }
        assertEquals(1.0, rate.ratePerSecond(), 0.01)
    }

    @Test
    fun clearResets() {
        val rate = SampleRateEstimator()
        repeat(10) { rate.add(it * 40L) }
        rate.clear()
        assertEquals(0.0, rate.ratePerSecond(), 0.0)
    }
}
