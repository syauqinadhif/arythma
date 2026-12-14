package com.arythma.mobile.inference

import java.security.MessageDigest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** `<model>.json` written by `ml/src/arythma_ml/export.py::write_model` (AGENTS.md §6.3). */
@Serializable
data class ModelMetadata(
    val name: String,
    val file: String,
    val sha256: String,
    @SerialName("sample_hz") val sampleHz: Int,
    @SerialName("window_samples") val windowSamples: Int,
    @SerialName("input_shape") val inputShape: List<Int>,
    val normalization: JsonObject,
    val classes: List<String>,
    @SerialName("dataset_version") val datasetVersion: String,
    val quantization: String,
    @SerialName("exported_at") val exportedAt: String
) {
    /** Problems that make the model unsafe to use with this app build; empty when it matches. */
    fun problems(
        modelBytes: ByteArray,
        expectedHz: Int,
        expectedWindow: Int,
        expectedClasses: List<String>
    ): List<String> = buildList {
        val actual = sha256Hex(modelBytes)
        if (!actual.equals(sha256, ignoreCase = true)) add("sha256 mismatch: file $actual, metadata $sha256")
        if (sampleHz != expectedHz) add("sample_hz $sampleHz, app expects $expectedHz")
        if (windowSamples != expectedWindow) add("window_samples $windowSamples, app expects $expectedWindow")
        if (classes != expectedClasses) add("classes $classes, app expects $expectedClasses")
        if (inputShape != listOf(1, expectedWindow, 1)) add("input_shape $inputShape")
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): ModelMetadata = json.decodeFromString(serializer(), text)

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
