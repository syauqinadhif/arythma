package com.arythma.shared

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class SignalConfigTest {
    @Test
    fun valuesMatchAgentsSpec() {
        assertEquals(25, SignalConfig.PPG_HZ)
        assertEquals(25, SignalConfig.ACC_HZ)
        assertEquals(500, SignalConfig.ECG_HZ)
        assertEquals(32, SignalConfig.DEEPBEAT_HZ)
        assertEquals(25, SignalConfig.DEEPBEAT_WINDOW_S)
        assertEquals(800, SignalConfig.DEEPBEAT_WINDOW_SAMPLES)
        assertEquals(300, SignalConfig.CINC_ECG_HZ)
        assertEquals(30, SignalConfig.ECG_WINDOW_S)
    }

    @Test
    fun matchesPythonSignalConfigJson() {
        val file = File(requireNotNull(System.getProperty("arythma.signalConfigJson")))
        val json = Json.parseToJsonElement(file.readText()).jsonObject
        val fromJson = json.mapValues { it.value.jsonPrimitive.int }
        assertEquals(SignalConfig.asMap(), fromJson)
    }
}
