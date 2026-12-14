package com.arythma.mobile.signal

import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesGoldenTest {
    private val golden: JsonObject by lazy {
        val path = System.getProperty("arythma.goldenDir") ?: error("arythma.goldenDir not set")
        Json.parseToJsonElement(File(path, "features.json").readText()).jsonObject
    }

    private fun JsonObject.num(key: String) = getValue(key).jsonPrimitive.double

    private fun compute(fn: String, args: JsonObject, input: DoubleArray, keys: List<String>?): List<Double> =
        when (fn) {
            "rr_irregularity_features" -> Features.rrIrregularity(input).let { out -> keys!!.map { out.getValue(it) } }
            "sample_entropy" -> listOf(
                Features.sampleEntropy(input, args.getValue("m").jsonPrimitive.int, args.num("r"))
            )
            "band_energy" -> listOf(Features.bandEnergy(input, args.num("fs"), args.num("low_hz"), args.num("high_hz")))
            "motion_features" -> {
                val n = input.size / 3
                val out = Features.motion(
                    DoubleArray(n) { input[3 * it] },
                    DoubleArray(n) { input[3 * it + 1] },
                    DoubleArray(n) { input[3 * it + 2] },
                    args.num("fs")
                )
                keys!!.map { out.getValue(it) }
            }
            else -> error("no Kotlin twin for $fn")
        }

    @Test
    fun everyGoldenCaseMatches() {
        val tol = golden.getValue("tolerance").jsonObject.num("max_abs_relative")
        val cases = golden.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val fn = case.getValue("fn").jsonPrimitive.content
            val label = "$fn/${case.getValue("name").jsonPrimitive.content}"
            val input = case.getValue("input").jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()
            val keys = case["keys"]?.jsonArray?.map { it.jsonPrimitive.content }
            val expected = case.getValue("output").jsonArray.map {
                if (it is JsonNull) Double.NaN else it.jsonPrimitive.double
            }
            val actual = compute(fn, case.getValue("args").jsonObject, input, keys)
            assertEquals(label, expected.size, actual.size)
            expected.zip(actual).forEachIndexed { i, (e, a) ->
                val what = "$label[${keys?.get(i) ?: i}] expected $e got $a"
                if (e.isNaN()) {
                    assertTrue(what, a.isNaN())
                } else {
                    assertTrue(what, abs(e - a) <= tol * max(1.0, abs(e)))
                }
            }
        }
    }

    @Test
    fun constantsMatchPython() {
        val sampen = golden.getValue("sampen").jsonObject
        assertEquals(Features.SAMPEN_M, sampen.getValue("m").jsonPrimitive.int)
        assertEquals(Features.SAMPEN_R_FACTOR, sampen.num("r_factor"), 0.0)
        val band = golden.getValue("motion_band_hz").jsonArray.map { it.jsonPrimitive.double }
        assertEquals(listOf(Features.MOTION_BAND_LOW_HZ, Features.MOTION_BAND_HIGH_HZ), band)
    }
}
