package com.arythma.mobile.inference

enum class RhythmCall { IRREGULAR, REGULAR, INSUFFICIENT }

/** Twin of `arythma_ml.rules.AfRule`: irregular when every listed feature is strictly above its threshold. */
class AfRule(private val thresholds: Map<String, Double>, private val minBeats: Int, private val minSqi: Double = 0.0) {
    fun classify(features: Map<String, Double>): RhythmCall {
        if ((features["n"] ?: 0.0) < minBeats) return RhythmCall.INSUFFICIENT
        if (minSqi > 0 && !((features["sqi"] ?: Double.NaN) >= minSqi)) return RhythmCall.INSUFFICIENT
        val pairs = thresholds.map { (key, t) -> (features[key] ?: Double.NaN) to t }
        if (pairs.any { it.first.isNaN() }) return RhythmCall.INSUFFICIENT
        return if (pairs.all { (v, t) -> v > t }) RhythmCall.IRREGULAR else RhythmCall.REGULAR
    }
}

/** Twin of `arythma_ml.rules.MotionGate`: clean when every listed feature is at or below its threshold. */
class MotionGate(private val thresholds: Map<String, Double>) {
    fun isClean(features: Map<String, Double>): Boolean {
        val pairs = thresholds.map { (key, t) -> (features[key] ?: Double.NaN) to t }
        if (pairs.any { it.first.isNaN() }) return false
        return pairs.all { (v, t) -> v <= t }
    }
}
