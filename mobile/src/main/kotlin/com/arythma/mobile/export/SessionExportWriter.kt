package com.arythma.mobile.export

import com.arythma.shared.SignalConfig
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.SensorBatch
import java.io.OutputStream
import java.io.Writer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ExportMeta(
    val formatVersion: Int = FORMAT_VERSION,
    val sessionId: String,
    val exportedAtEpochMs: Long,
    val appVersion: String,
    val phoneModel: String,
    val research: Boolean,
    val ppgHz: Int = SignalConfig.PPG_HZ,
    val accHz: Int = SignalConfig.ACC_HZ,
    val batchWindowMs: Long = BATCH_WINDOW_MS,
    val batchCount: Int,
    val missingSeqRanges: List<List<Long>>,
    val ecgIds: List<String>,
    val flagBits: Map<String, Int> = FLAG_BITS,
    val notes: List<String> = NOTES
) {
    companion object {
        const val FORMAT_VERSION = 1
        const val BATCH_WINDOW_MS = 30_000L

        val FLAG_BITS = mapOf(
            "PPG_GAP" to SensorBatch.FLAG_PPG_GAP,
            "ACC_GAP" to SensorBatch.FLAG_ACC_GAP,
            "IBI_GAP" to SensorBatch.FLAG_IBI_GAP,
            "PAUSED_FOR_ECG" to SensorBatch.FLAG_PAUSED_FOR_ECG
        )

        val NOTES = listOf(
            "t_ms in ppg.csv/acc.csv is nominal: batch start + sample * 1000 / rate; per-sample timestamps are not sent.",
            "ppg_green and acc_x/y/z are raw integers from Samsung Health Sensor SDK (see docs/DECISIONS.md ADR-009).",
            "ibi_status: 0 normal, -1 error or unknown.",
            "lead_off in ecg_<id>.csv: 0 electrode contact, otherwise no contact."
        )
    }
}

class SessionExport(val meta: ExportMeta, val batches: () -> Sequence<SensorBatch>, val ecgs: List<EcgRecording>)

/** Writes the CSV/JSON export format read by `ml/src/arythma_ml/watch_export.py`. */
object SessionExportWriter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun writeZip(export: SessionExport, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            val writer = zip.bufferedWriter()
            fun entry(name: String, body: (Writer) -> Unit) {
                zip.putNextEntry(ZipEntry(name))
                body(writer)
                writer.flush()
                zip.closeEntry()
            }
            entry("meta.json") { it.write(json.encodeToString(ExportMeta.serializer(), export.meta) + "\n") }
            entry("batches.csv") { writeBatches(export.batches(), it) }
            entry("ppg.csv") { writePpg(export.batches(), it) }
            entry("acc.csv") { writeAcc(export.batches(), it) }
            entry("ibi.csv") { writeIbi(export.batches(), it) }
            export.ecgs.forEach { ecg -> entry("ecg_${ecg.id}.csv") { writeEcg(ecg, it) } }
        }
    }

    fun writeBatches(batches: Sequence<SensorBatch>, out: Writer) {
        out.write("seq,start_ms,flags,ppg_n,acc_n,ibi_n\n")
        batches.forEach {
            out.write("${it.seq},${it.startEpochMs},${it.flags},${it.ppgGreen.size},${it.accX.size},${it.ibiMs.size}\n")
        }
    }

    fun writePpg(batches: Sequence<SensorBatch>, out: Writer) {
        out.write("seq,sample,t_ms,ppg_green\n")
        batches.forEach { b ->
            b.ppgGreen.forEachIndexed { i, v ->
                out.write("${b.seq},$i,${nominalMs(b.startEpochMs, i, SignalConfig.PPG_HZ)},$v\n")
            }
        }
    }

    fun writeAcc(batches: Sequence<SensorBatch>, out: Writer) {
        out.write("seq,sample,t_ms,acc_x,acc_y,acc_z\n")
        batches.forEach { b ->
            val n = minOf(b.accX.size, b.accY.size, b.accZ.size)
            for (i in 0 until n) {
                out.write("${b.seq},$i,${nominalMs(b.startEpochMs, i, SignalConfig.ACC_HZ)},")
                out.write("${b.accX[i]},${b.accY[i]},${b.accZ[i]}\n")
            }
        }
    }

    fun writeIbi(batches: Sequence<SensorBatch>, out: Writer) {
        out.write("seq,index,batch_start_ms,ibi_ms,ibi_status\n")
        batches.forEach { b ->
            b.ibiMs.forEachIndexed { i, v ->
                out.write("${b.seq},$i,${b.startEpochMs},$v,${b.ibiStatus.getOrElse(i) { -1 }}\n")
            }
        }
    }

    fun writeEcg(ecg: EcgRecording, out: Writer) {
        out.write("sample,t_ms,ecg_mv,lead_off\n")
        ecg.samples.forEachIndexed { i, v ->
            out.write("$i,${nominalMs(ecg.startEpochMs, i, ecg.sampleHz)},$v,${ecg.leadOffFlags.getOrElse(i) { 1 }}\n")
        }
    }

    fun nominalMs(startEpochMs: Long, index: Int, hz: Int): Long = startEpochMs + index * 1000L / hz
}
