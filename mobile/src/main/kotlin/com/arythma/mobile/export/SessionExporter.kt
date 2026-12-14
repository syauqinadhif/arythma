package com.arythma.mobile.export

import android.content.Context
import android.os.Build
import com.arythma.mobile.BuildConfig
import com.arythma.mobile.data.RecordingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Builds the export zip of one session in the app cache, ready for the share sheet. */
class SessionExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: RecordingRepository
) {
    suspend fun export(sessionId: String): File = withContext(Dispatchers.IO) {
        val summary = repository.batchSummary(sessionId)
        val payloads = repository.batchPayloads(sessionId)
        val ecgs = if (summary.firstStartMs == null) {
            emptyList()
        } else {
            repository.ecgBetween(summary.firstStartMs, summary.lastStartMs!! + ExportMeta.BATCH_WINDOW_MS)
        }
        val meta = ExportMeta(
            sessionId = sessionId,
            exportedAtEpochMs = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            phoneModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            research = repository.isResearch(sessionId),
            batchCount = summary.count,
            missingSeqRanges = repository.missingSeqs(sessionId).map { listOf(it.first, it.last) },
            ecgIds = ecgs.map { it.id }
        )
        val export = SessionExport(
            meta = meta,
            batches = { payloads.asSequence().map(RecordingRepository::decodeBatch) },
            ecgs = ecgs
        )
        val dir = File(context.cacheDir, EXPORT_DIR).apply {
            deleteRecursively()
            mkdirs()
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(meta.exportedAtEpochMs))
        File(dir, "arythma-$sessionId-$stamp.zip").also { file ->
            file.outputStream().buffered().use { SessionExportWriter.writeZip(export, it) }
        }
    }

    companion object {
        const val EXPORT_DIR = "exports"
    }
}
