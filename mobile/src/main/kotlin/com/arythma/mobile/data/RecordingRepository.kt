package com.arythma.mobile.data

import android.content.Context
import androidx.room.withTransaction
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.data.db.BatchSummary
import com.arythma.mobile.data.db.EcgRecordingEntity
import com.arythma.mobile.data.db.SensorBatchEntity
import com.arythma.mobile.data.db.SessionEntity
import com.arythma.mobile.transport.IncomingStore
import com.arythma.mobile.transport.SeqGaps
import com.arythma.mobile.transport.StoreOutcome
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class RecordingRepository @Inject constructor(
    private val db: ArythmaDatabase,
    @ApplicationContext private val context: Context
) : IncomingStore {

    override suspend fun storeBatch(batch: SensorBatch, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome {
        val payload = Gzip.compress(raw)
        return db.withTransaction {
            db.sessions().insertIgnore(SessionEntity(batch.sessionId, receivedAtEpochMs))
            val previousMax = db.batches().maxSeq(batch.sessionId)
            val rowId = db.batches().insertIgnore(
                SensorBatchEntity(
                    sessionId = batch.sessionId,
                    seq = batch.seq,
                    startEpochMs = batch.startEpochMs,
                    flags = batch.flags,
                    ppgCount = batch.ppgGreen.size,
                    accCount = batch.accX.size,
                    ibiCount = batch.ibiMs.size,
                    receivedAtEpochMs = receivedAtEpochMs,
                    payload = payload
                )
            )
            if (rowId == -1L) StoreOutcome.Duplicate else StoreOutcome.Stored(SeqGaps.newGap(previousMax, batch.seq))
        }
    }

    override suspend fun storeEcg(recording: EcgRecording, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome {
        val leadOff = recording.leadOffFlags.count { it != 0 }
        val entity = EcgRecordingEntity(
            id = recording.id,
            startEpochMs = recording.startEpochMs,
            sampleHz = recording.sampleHz,
            sampleCount = recording.samples.size,
            leadOffFraction = if (recording.leadOffFlags.isEmpty()) {
                0f
            } else {
                leadOff.toFloat() /
                    recording.leadOffFlags.size
            },
            receivedAtEpochMs = receivedAtEpochMs,
            payload = Gzip.compress(raw)
        )
        return if (db.ecg().insertIgnore(entity) == -1L) StoreOutcome.Duplicate else StoreOutcome.Stored()
    }

    override suspend fun quarantine(path: String, raw: ByteArray, reason: String) = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, QUARANTINE_DIR).apply { mkdirs() }
        val name = "${System.currentTimeMillis()}-${path.substringAfterLast('/')}"
        File(dir, "$name.bin").writeBytes(raw)
        File(dir, "$name.txt").writeText("$path\n$reason\n")
    }

    suspend fun batchesFor(sessionId: String): List<SensorBatch> = batchPayloads(sessionId).map(::decodeBatch)

    suspend fun batchPayloads(sessionId: String): List<ByteArray> = db.batches().payloads(sessionId)

    suspend fun batchSummary(sessionId: String): BatchSummary = db.batches().summary(sessionId)

    suspend fun isResearch(sessionId: String): Boolean = db.sessions().get(sessionId)?.research ?: false

    suspend fun applyRetention(nowEpochMs: Long, policy: RetentionPolicy = RetentionPolicy()): Int =
        db.batches().deleteUnflaggedBefore(policy.cutoffEpochMs(nowEpochMs))

    suspend fun missingSeqs(sessionId: String): List<LongRange> = SeqGaps.missing(db.batches().seqs(sessionId))

    suspend fun ecgBetween(fromEpochMs: Long, toEpochMs: Long): List<EcgRecording> =
        db.ecg().between(fromEpochMs, toEpochMs).map { decodeEcg(it.payload) }

    suspend fun ecg(id: String): EcgRecording? = db.ecg().get(id)?.let { decodeEcg(it.payload) }

    suspend fun setResearch(sessionId: String, research: Boolean) = db.sessions().setResearch(sessionId, research)

    fun sessionSummaries() = db.sessions().observeSummaries()

    fun ecgSummaries() = db.ecg().observeSummaries()

    companion object {
        const val QUARANTINE_DIR = "quarantine"

        fun decodeBatch(payload: ByteArray): SensorBatch = ProtocolCodec.decode(Gzip.decompress(payload))

        fun decodeEcg(payload: ByteArray): EcgRecording = ProtocolCodec.decode(Gzip.decompress(payload))
    }
}
