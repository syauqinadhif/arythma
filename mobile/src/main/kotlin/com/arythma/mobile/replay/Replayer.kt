package com.arythma.mobile.replay

import android.content.Context
import androidx.room.withTransaction
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.transport.IncomingHandler
import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.ProtocolCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReplayEntry(val name: String, val file: ReplayFile)

data class ReplayProgress(val name: String, val done: Int, val total: Int, val failed: Boolean = false)

/** Debug replay: dataset recordings enter through [IncomingHandler], the same path as watch data. */
@Singleton
class Replayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val handler: IncomingHandler,
    private val db: ArythmaDatabase
) {
    // App-lifetime singleton, so a replay keeps going when the debug screen closes.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _progress = MutableStateFlow<ReplayProgress?>(null)
    val progress: StateFlow<ReplayProgress?> = _progress

    fun folders(): List<File> = listOfNotNull(File(context.filesDir, DIR), context.getExternalFilesDir(DIR))

    suspend fun entries(): List<ReplayEntry> = withContext(Dispatchers.IO) {
        folders().flatMap { it.listFiles { f -> f.extension == "json" }?.toList().orEmpty() }
            .distinctBy { it.name }
            .sortedBy { it.name }
            .mapNotNull { f ->
                try {
                    ReplayEntry(f.name, ReplayFile.parse(f.readText()))
                } catch (e: IllegalArgumentException) {
                    ArLog.w(SCOPE, "skip ${f.name}: ${e.message}")
                    null
                }
            }
    }

    fun play(entry: ReplayEntry) {
        if (_progress.value?.let { it.done < it.total && !it.failed } == true) return
        scope.launch {
            try {
                if (entry.file.isPpg) playPpg(entry) else injectEcg(entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ArLog.e(SCOPE, "replay ${entry.name} failed", e)
                _progress.value = _progress.value?.copy(failed = true) ?: ReplayProgress(entry.name, 0, 0, true)
            }
        }
    }

    private suspend fun playPpg(entry: ReplayEntry) {
        val sessionId = ReplayFile.ID_PREFIX + UUID.randomUUID()
        val batches = entry.file.toBatches(sessionId, System.currentTimeMillis())
        ArLog.i(SCOPE, "replay ${entry.name}: ${batches.size} batches as $sessionId (${entry.file.source})")
        _progress.value = ReplayProgress(entry.name, 0, batches.size)
        batches.forEachIndexed { i, batch ->
            check(handler.handle(DataLayerPaths.BATCH, ProtocolCodec.encode(batch))) { "batch ${batch.seq} not stored" }
            if (i == 0) db.sessions().setNote(sessionId, "replay: ${entry.file.source}")
            _progress.value = ReplayProgress(entry.name, i + 1, batches.size)
            delay(PACE_MS)
        }
    }

    private suspend fun injectEcg(entry: ReplayEntry) {
        val recording = entry.file.toEcg(ReplayFile.ID_PREFIX + "ecg-" + UUID.randomUUID(), System.currentTimeMillis())
        ArLog.i(SCOPE, "replay ${entry.name}: ECG ${recording.id} (${entry.file.source})")
        _progress.value = ReplayProgress(entry.name, 0, 1)
        check(handler.handle(DataLayerPaths.ECG, ProtocolCodec.encode(recording))) { "ECG not stored" }
        _progress.value = ReplayProgress(entry.name, 1, 1)
    }

    /** Removes every replayed session, batch, window, episode and ECG; real watch data is untouched. */
    suspend fun clear(): Int = db.withTransaction {
        val pattern = ReplayFile.ID_PREFIX + "%"
        val episodes = db.episodes().deleteReplay(pattern)
        db.windowResults().deleteForSessions(pattern)
        db.batches().deleteForSessions(pattern)
        db.sessions().deleteMatching(pattern)
        db.ecg().deleteMatching(pattern)
        _progress.value = null
        episodes
    }

    companion object {
        const val DIR = "replay"
        const val PACE_MS = 1_000L
        private const val SCOPE = "replay"
    }
}
