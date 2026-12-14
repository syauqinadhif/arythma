package com.arythma.mobile.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelMetadataTest {
    private val model = "fake tflite bytes".encodeToByteArray()

    private fun json(sha: String = ModelMetadata.sha256Hex(model), hz: Int = 300) = """
        {"name":"ecg_cnn_int8","file":"ecg_cnn_int8.tflite","sha256":"$sha","sample_hz":$hz,
         "window_samples":9000,"input_shape":[1,9000,1],
         "normalization":{"type":"zscore","scope":"per_window","ddof":0},
         "classes":["N","A","O","~"],"dataset_version":"cinc2017-REFERENCE-v3","quantization":"int8",
         "exported_at":"2026-12-14T00:00:00+00:00","keras_parity":{"max_abs_prob_diff":0.01}}
    """.trimIndent()

    private val classes = listOf("N", "A", "O", "~")

    @Test
    fun parsesPythonMetadataAndAcceptsMatchingModel() {
        val meta = ModelMetadata.parse(json())
        assertEquals(9000, meta.windowSamples)
        assertEquals(emptyList<String>(), meta.problems(model, 300, 9000, classes))
    }

    @Test
    fun rejectsHashAndRateMismatch() {
        val problems = ModelMetadata.parse(json(sha = "00", hz = 500)).problems(model, 300, 9000, classes)
        assertTrue(problems.any { it.startsWith("sha256") })
        assertTrue(problems.any { it.startsWith("sample_hz") })
    }

    @Test
    fun rejectsClassOrderChange() {
        val problems = ModelMetadata.parse(json()).problems(model, 300, 9000, listOf("A", "N", "O", "~"))
        assertTrue(problems.single().startsWith("classes"))
    }

    @Test
    fun sha256MatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ModelMetadata.sha256Hex("abc".encodeToByteArray())
        )
    }
}
