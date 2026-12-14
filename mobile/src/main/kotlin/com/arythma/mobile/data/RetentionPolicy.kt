package com.arythma.mobile.data

import java.util.concurrent.TimeUnit

/** Raw sensor batches older than [rawDays] are deleted unless their session is flagged for research. */
data class RetentionPolicy(val rawDays: Int = DEFAULT_RAW_DAYS) {
    init {
        require(rawDays >= 1) { "rawDays must be >= 1" }
    }

    fun cutoffEpochMs(nowEpochMs: Long): Long = nowEpochMs - TimeUnit.DAYS.toMillis(rawDays.toLong())

    companion object {
        const val DEFAULT_RAW_DAYS = 14
    }
}
