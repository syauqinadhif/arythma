package com.arythma.mobile.signal

import java.io.File
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AGENTS.md §6.3: max |Kotlin − Python| ≤ 1e-4 × range of the expected output. */
class PreprocessGoldenTest {
    private val golden: JsonObject by lazy {
        val path = System.getProperty("arythma.goldenDir") ?: error("arythma.goldenDir not set")
        Json.parseToJsonElement(File(path, "preprocess.json").readText()).jsonObject
    }

    private val tolerance get() =
        golden.getValue("tolerance").jsonObject.getValue("max_abs_relative_to_range").jsonPrimitive.double

    private fun JsonElement.doubles() = jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()

    private fun JsonObject.num(key: String) = getValue(key).jsonPrimitive.double

    private fun run(fn: String, args: JsonObject, input: DoubleArray): List<DoubleArray> = when (fn) {
        "resample_linear" -> listOf(Preprocess.resampleLinear(input, args.num("fs_in"), args.num("fs_out")))
        "bandpass_ecg" -> listOf(Preprocess.bandpassEcg(input, args.getValue("fs").jsonPrimitive.int))
        "zscore" -> listOf(Preprocess.zscore(input))
        "minmax01" -> listOf(Preprocess.minmax01(input))
        "window" -> Preprocess.window(input, args.num("fs"), args.num("seconds"), args.num("step_seconds"))
        "crop_or_pad" -> listOf(Preprocess.cropOrPad(input, args.getValue("n").jsonPrimitive.int))
        "preprocess_ecg" -> listOf(Preprocess.preprocessEcg(input, args.getValue("fs").jsonPrimitive.int))
        else -> error("no Kotlin twin for $fn")
    }

    @Test
    fun everyGoldenCaseMatches() {
        val cases = golden.getValue("cases").jsonArray
        assertTrue(cases.isNotEmpty())
        for (case in cases.map { it.jsonObject }) {
            val fn = case.getValue("fn").jsonPrimitive.content
            val output = case.getValue("output").jsonArray
            val expected = if (output.firstOrNull() is JsonArray) {
                output.map {
                    it.doubles()
                }
            } else {
                listOf(output.doubles())
            }
            val actual = run(fn, case.getValue("args").jsonObject, case.getValue("input").doubles())
            assertEquals("$fn rows", expected.size, actual.size)
            val all = expected.flatMap { it.toList() }
            val range = if (all.isEmpty()) 0.0 else all.max() - all.min()
            val limit = tolerance * if (range > 0) range else 1.0
            expected.zip(actual).forEach { (e, a) ->
                assertEquals("$fn length", e.size, a.size)
                val worst = e.indices.maxOfOrNull { abs(e[it] - a[it]) } ?: 0.0
                assertTrue("$fn ${case.getValue("args")} max diff $worst > $limit", worst <= limit)
            }
        }
    }

    @Test
    fun filterCoefficientsMatchDesign() {
        val filters = golden.getValue("filters").jsonObject
        for ((fs, sos) in listOf(300 to EcgFilters.SOS_300, 500 to EcgFilters.SOS_500)) {
            val rows = filters.getValue("ecg_bandpass_$fs").jsonObject.getValue("sos").jsonArray
            rows.forEachIndexed { i, row ->
                row.doubles().forEachIndexed { j, v -> assertEquals(v, sos[i][j], 1e-15) }
            }
        }
    }
}
