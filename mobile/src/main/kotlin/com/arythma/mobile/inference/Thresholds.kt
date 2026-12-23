package com.arythma.mobile.inference

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RuleThresholds(val thresholds: Map<String, Double>, val minBeats: Int = 0, val minSqi: Double = 0.0)

/** Agreed baseline thresholds (DEVELOPMENT-GUIDES 7.6), shipped as `assets/models/thresholds.json`. */
@Serializable
data class BaselineThresholds(
    val source: String,
    val afRule: RuleThresholds? = null,
    val motionGate: RuleThresholds? = null
) {
    fun afRule(): AfRule? = afRule?.let { AfRule(it.thresholds, it.minBeats, it.minSqi) }

    fun motionGate(): MotionGate? = motionGate?.let { MotionGate(it.thresholds) }

    companion object {
        const val ASSET_PATH = "models/thresholds.json"

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): BaselineThresholds = json.decodeFromString(serializer(), text)
    }
}
