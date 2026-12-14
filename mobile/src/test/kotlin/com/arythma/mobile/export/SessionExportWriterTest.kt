package com.arythma.mobile.export

import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.SensorBatch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixture is also read by ml/tests/test_watch_export.py; regenerate with ARYTHMA_UPDATE_FIXTURES=1. */
class SessionExportWriterTest {
    private val start = 1_765_700_000_000L

    private val batches = listOf(
        SensorBatch(
            seq = 0,
            sessionId = "sess-1",
            startEpochMs = start,
            ppgGreen = intArrayOf(101, 102, 103),
            accX = intArrayOf(1, 2, 3),
            accY = intArrayOf(-1, -2, -3),
            accZ = intArrayOf(4096, 4095, 4094),
            ibiMs = intArrayOf(812, 790),
            ibiStatus = intArrayOf(0, -1)
        ),
        SensorBatch(
            seq = 2,
            sessionId = "sess-1",
            startEpochMs = start + 60_000,
            ppgGreen = intArrayOf(201, 202),
            accX = intArrayOf(5, 6),
            accY = intArrayOf(7, 8),
            accZ = intArrayOf(9, 10),
            ibiMs = intArrayOf(1001),
            flags = SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_PAUSED_FOR_ECG
        )
    )

    private val ecg = EcgRecording(
        id = "ecg-1",
        startEpochMs = start + 65_000,
        sampleHz = 500,
        samples = floatArrayOf(0.0f, 0.25f, -0.5f),
        leadOffFlags = intArrayOf(0, 0, 5)
    )

    private val export = SessionExport(
        meta = ExportMeta(
            sessionId = "sess-1",
            exportedAtEpochMs = start + 120_000,
            appVersion = "0.1.0",
            phoneModel = "test phone",
            research = true,
            batchCount = 2,
            missingSeqRanges = listOf(listOf(1L, 1L)),
            ecgIds = listOf("ecg-1")
        ),
        batches = { batches.asSequence() },
        ecgs = listOf(ecg)
    )

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val files = LinkedHashMap<String, String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { files[it.name] = zip.readBytes().decodeToString() }
        }
        return files
    }

    private fun written(): Map<String, String> {
        val out = ByteArrayOutputStream()
        SessionExportWriter.writeZip(export, out)
        return unzip(out.toByteArray())
    }

    @Test
    fun containsExpectedFiles() {
        assertEquals(
            listOf("meta.json", "batches.csv", "ppg.csv", "acc.csv", "ibi.csv", "ecg_ecg-1.csv"),
            written().keys.toList()
        )
    }

    @Test
    fun usesNominalTimestampsAndPadsMissingStatus() {
        val files = written()
        assertTrue(files.getValue("ppg.csv").lines().contains("0,1,${start + 40},102"))
        assertTrue(files.getValue("ecg_ecg-1.csv").lines().contains("2,${start + 65_004},-0.5,5"))
        assertTrue(files.getValue("ibi.csv").lines().contains("2,0,${start + 60_000},1001,-1"))
    }

    @Test
    fun matchesSharedFixture() {
        val dir = File(System.getProperty("arythma.exportFixtureDir") ?: error("fixture dir not set"))
        val files = written()
        if (System.getenv("ARYTHMA_UPDATE_FIXTURES") == "1") {
            dir.mkdirs()
            files.forEach { (name, body) -> File(dir, name).writeText(body) }
        }
        files.forEach { (name, body) -> assertEquals(name, File(dir, name).readText(), body) }
        assertEquals(files.keys, dir.list()!!.toSet())
    }
}
