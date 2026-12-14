package com.arythma.wear.sensor

// Rate from sample timestamps, not arrival time: the platform batches data while the screen is off.
class SampleRateEstimator(private val windowMs: Long = 5_000) {
    private val timestamps = ArrayDeque<Long>()

    fun add(timestampMs: Long) {
        timestamps.addLast(timestampMs)
        val cutoff = timestamps.last() - windowMs
        while (timestamps.first() <= cutoff) timestamps.removeFirst()
    }

    fun ratePerSecond(): Double {
        if (timestamps.size < 2) return 0.0
        val spanMs = timestamps.last() - timestamps.first()
        if (spanMs <= 0) return 0.0
        return (timestamps.size - 1) * 1000.0 / spanMs
    }

    fun clear() = timestamps.clear()
}
