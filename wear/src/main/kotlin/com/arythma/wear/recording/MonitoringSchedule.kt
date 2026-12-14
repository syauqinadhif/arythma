package com.arythma.wear.recording

import com.arythma.shared.protocol.Command
import com.arythma.shared.protocol.MonitoringScheme

sealed interface MonitoringSchedule {
    fun isOn(originMs: Long, nowMs: Long): Boolean

    /** Next time the on/off state changes, or null if it never does. */
    fun nextTransitionMs(originMs: Long, nowMs: Long): Long?

    data object Continuous : MonitoringSchedule {
        override fun isOn(originMs: Long, nowMs: Long) = nowMs >= originMs

        override fun nextTransitionMs(originMs: Long, nowMs: Long): Long? = if (nowMs < originMs) originMs else null
    }

    data class Interval(val onMs: Long, val offMs: Long) : MonitoringSchedule {
        init {
            require(onMs > 0) { "on period must be positive" }
            require(offMs > 0) { "off period must be positive; use Continuous instead" }
        }

        private val cycleMs = onMs + offMs

        override fun isOn(originMs: Long, nowMs: Long): Boolean {
            if (nowMs < originMs) return false
            return Math.floorMod(nowMs - originMs, cycleMs) < onMs
        }

        override fun nextTransitionMs(originMs: Long, nowMs: Long): Long {
            if (nowMs < originMs) return originMs
            val cycleStart = nowMs - Math.floorMod(nowMs - originMs, cycleMs)
            return if (nowMs - cycleStart < onMs) cycleStart + onMs else cycleStart + cycleMs
        }
    }

    companion object {
        const val DEFAULT_ON_MIN = 2
        const val DEFAULT_OFF_MIN = 8

        fun from(command: Command): MonitoringSchedule = when (command.scheme) {
            MonitoringScheme.CONTINUOUS -> Continuous
            MonitoringScheme.INTERVAL -> fromMinutes(command.intervalOnMin, command.intervalOffMin)
        }

        fun fromMinutes(onMin: Int, offMin: Int): MonitoringSchedule {
            require(onMin > 0) { "intervalOnMin must be positive, was $onMin" }
            require(offMin >= 0) { "intervalOffMin must not be negative, was $offMin" }
            return if (offMin == 0) Continuous else Interval(onMin * 60_000L, offMin * 60_000L)
        }
    }
}
