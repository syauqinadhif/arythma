package com.arythma.mobile.inference

import com.arythma.mobile.settings.AppSettings
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class BundledThresholdsTest {
    @Test
    fun bundledThresholdsMatchMlConfigAndParse() {
        val asset = File("src/main/assets/${BaselineThresholds.ASSET_PATH}")
        assumeTrue("no bundled thresholds", asset.exists())
        assertEquals(File("../ml/config/thresholds.json").readText(), asset.readText())
        val t = BaselineThresholds.parse(asset.readText())
        assertEquals(setOf("pnn50", "nrmssd"), t.afRule!!.thresholds.keys)
        assertNotNull(t.motionGate())
        assertTrue(t.afRule!!.minSqi > 0)
        val episode = Json.parseToJsonElement(asset.readText()).jsonObject.getValue("episode").jsonObject
        val defaults = AppSettings()
        assertEquals(episode.getValue("k").jsonPrimitive.int, defaults.episodeK)
        assertEquals(episode.getValue("n").jsonPrimitive.int, defaults.episodeN)
        assertEquals(episode.getValue("cooldownMin").jsonPrimitive.int, defaults.cooldownMin)
    }
}
