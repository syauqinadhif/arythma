package com.arythma.wear.sensor

data class AccSample(val timestampMs: Long, val x: Int, val y: Int, val z: Int)

data class PpgSample(val timestampMs: Long, val green: Int, val status: Int)

data class HeartRateSample(
    val timestampMs: Long,
    val bpm: Int,
    val status: Int,
    val ibiMs: List<Int>,
    val ibiStatus: List<Int>
)
