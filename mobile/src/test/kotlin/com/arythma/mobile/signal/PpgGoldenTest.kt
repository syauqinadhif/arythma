package com.arythma.mobile.signal

import java.io.File
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PpgGoldenTest {
    private val golden: JsonObject by lazy {
        val path = System.getProperty("arythma.goldenDir") ?: error("arythma.goldenDir not set")
        Json.parseToJsonElement(File(path, "ppg.json").readText()).jsonObject
    }

    private fun JsonObject.doubles(key: String) =
        getValue(key).jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()

    @Test
    fun filterMatchesScipy() {
        val sos = golden.getValue("filters").jsonObject.getValue("ppg_bandpass_25").jsonObject.getValue("sos").jsonArray
        assertEquals(PpgFilters.SOS_25.size, sos.size)
        sos.forEachIndexed { i, row ->
            assertArrayEquals(row.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray(), PpgFilters.SOS_25[i], 0.0)
        }
    }

    @Test
    fun parametersMatchPython() {
        val p = golden.getValue("params").jsonObject
        fun num(k: String) = p.getValue(k).jsonPrimitive.double
        assertEquals(num("min_peak_distance_s"), PpgPeaks.MIN_PEAK_DISTANCE_S, 0.0)
        assertEquals(num("min_peak_height_frac"), PpgPeaks.MIN_PEAK_HEIGHT_FRAC, 0.0)
        assertEquals(num("artifact_height_factor"), PpgPeaks.ARTIFACT_HEIGHT_FACTOR, 0.0)
        assertEquals(num("upstroke_search_s"), PpgPeaks.UPSTROKE_SEARCH_S, 0.0)
        assertEquals(num("missed_beat_factor"), PpgPeaks.MISSED_BEAT_FACTOR, 0.0)
        assertEquals(p.getValue("missed_beat_min_intervals").jsonPrimitive.int, PpgPeaks.MISSED_BEAT_MIN_INTERVALS)
        assertEquals(num("sqi_pre_s"), PpgPeaks.SQI_PRE_S, 0.0)
        assertEquals(num("sqi_post_s"), PpgPeaks.SQI_POST_S, 0.0)
        assertEquals(p.getValue("sqi_min_beats").jsonPrimitive.int, PpgPeaks.SQI_MIN_BEATS)
        assertEquals(num("min_segment_s"), PpgPeaks.MIN_SEGMENT_S, 0.0)
        val range = p.doubles("ppi_range_ms")
        assertEquals(range[0], PpgPeaks.PPI_MIN_MS, 0.0)
        assertEquals(range[1], PpgPeaks.PPI_MAX_MS, 0.0)
    }

    @Test
    fun everyGoldenCaseMatches() {
        val tol = golden.getValue("tolerance").jsonObject
        val tTol = tol.getValue("beat_time_abs_s").jsonPrimitive.double
        val dTol = tol.getValue("ppi_abs_ms").jsonPrimitive.double
        val qTol = tol.getValue("sqi_abs").jsonPrimitive.double
        val cases = golden.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val name = case.getValue("name").jsonPrimitive.content
            val args = case.getValue("args").jsonObject
            val fs = args.getValue("fs").jsonPrimitive.int
            val invert = args.getValue("invert").jsonPrimitive.boolean
            val x = case.doubles("input")
            val f = PpgPeaks.bandpass(x, fs)
            val y = if (invert) DoubleArray(f.size) { -f[it] } else f
            val expectedPeaks = case.getValue("peak_indices").jsonArray.map { it.jsonPrimitive.int }.toIntArray()
            assertArrayEquals(name, expectedPeaks, PpgPeaks.peakIndices(y, fs.toDouble()))
            val b = PpgPeaks.beats(x, fs, invert)
            val expTimes = case.doubles("beat_times_s")
            assertEquals(name, expTimes.size, b.timesS.size)
            expTimes.forEachIndexed { i, t -> assertTrue("$name t[$i]", abs(t - b.timesS[i]) <= tTol) }
            val expArtifact = case.getValue("artifact").jsonArray.map { it.jsonPrimitive.boolean }
            assertEquals(name, expArtifact, b.artifact.toList())
            val expPpi = case.doubles("ppi_ms")
            val ppi = PpgPeaks.ppiMs(b)
            assertEquals(name, expPpi.size, ppi.size)
            expPpi.forEachIndexed { i, d -> assertTrue("$name ppi[$i]", abs(d - ppi[i]) <= dTol) }
            val expSqi = case.getValue("sqi").jsonPrimitive.doubleOrNull
            if (expSqi == null) {
                assertTrue("$name sqi", b.sqi.isNaN())
            } else {
                assertTrue("$name sqi ${b.sqi} vs $expSqi", abs(expSqi - b.sqi) <= qTol)
            }
        }
    }

    @Test
    fun gapCasesMatch() {
        val tol = golden.getValue("tolerance").jsonObject
        val dTol = tol.getValue("ppi_abs_ms").jsonPrimitive.double
        val qTol = tol.getValue("sqi_abs").jsonPrimitive.double
        val cases = golden.getValue("gap_cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val name = case.getValue("name").jsonPrimitive.content
            val args = case.getValue("args").jsonObject
            val fs = args.getValue("fs").jsonPrimitive.int
            val invert = args.getValue("invert").jsonPrimitive.boolean
            val gaps = args.getValue("gaps").jsonArray.map { it.jsonPrimitive.int }.toIntArray()
            val x = case.doubles("input")
            val expSeg = case.getValue("segments").jsonArray.map { s ->
                s.jsonArray.let { it[0].jsonPrimitive.int until it[1].jsonPrimitive.int }
            }
            assertEquals(name, expSeg, PpgPeaks.segments(x.size, gaps, fs))
            val got = PpgPeaks.ppiAndSqi(x, fs, invert, gaps)
            val expPpi = case.doubles("ppi_ms")
            assertEquals(name, expPpi.size, got.ppiMs.size)
            expPpi.forEachIndexed { i, d -> assertTrue("$name ppi[$i]", abs(d - got.ppiMs[i]) <= dTol) }
            val expSqi = case.getValue("sqi").jsonPrimitive.doubleOrNull
            if (expSqi == null) assertTrue(name, got.sqi.isNaN()) else assertEquals(name, expSqi, got.sqi, qTol)
        }
    }
}
