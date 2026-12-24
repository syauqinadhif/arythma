package com.arythma.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class SessionSummary(
    val id: String,
    val firstReceivedEpochMs: Long,
    val research: Boolean,
    val batchCount: Int,
    val firstBatchEpochMs: Long?,
    val lastBatchEpochMs: Long?,
    val minSeq: Long?,
    val maxSeq: Long?
)

data class WindowStats(val total: Int, val clean: Int, val irregular: Int)

data class BatchSummary(val count: Int, val firstStartMs: Long?, val lastStartMs: Long?)

data class EcgSummary(
    val id: String,
    val startEpochMs: Long,
    val sampleHz: Int,
    val sampleCount: Int,
    val leadOffFraction: Float
)

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(session: SessionEntity): Long

    @Query("UPDATE session SET research = :research WHERE id = :id")
    suspend fun setResearch(id: String, research: Boolean)

    @Query("UPDATE session SET note = :note WHERE id = :id")
    suspend fun setNote(id: String, note: String)

    @Query("DELETE FROM session WHERE id LIKE :pattern")
    suspend fun deleteMatching(pattern: String): Int

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun get(id: String): SessionEntity?

    @Query(
        """
        SELECT s.id, s.firstReceivedEpochMs, s.research,
               COUNT(b.rowId) AS batchCount,
               MIN(b.startEpochMs) AS firstBatchEpochMs, MAX(b.startEpochMs) AS lastBatchEpochMs,
               MIN(b.seq) AS minSeq, MAX(b.seq) AS maxSeq
        FROM session s LEFT JOIN sensor_batch b ON b.sessionId = s.id
        GROUP BY s.id ORDER BY s.firstReceivedEpochMs DESC
        """
    )
    fun observeSummaries(): Flow<List<SessionSummary>>
}

@Dao
interface SensorBatchDao {
    /** Returns -1 when (sessionId, seq) already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(batch: SensorBatchEntity): Long

    @Query("SELECT MAX(seq) FROM sensor_batch WHERE sessionId = :sessionId")
    suspend fun maxSeq(sessionId: String): Long?

    @Query("DELETE FROM sensor_batch WHERE sessionId LIKE :pattern")
    suspend fun deleteForSessions(pattern: String): Int

    @Query("SELECT seq FROM sensor_batch WHERE sessionId = :sessionId ORDER BY seq")
    suspend fun seqs(sessionId: String): List<Long>

    @Query("SELECT payload FROM sensor_batch WHERE sessionId = :sessionId ORDER BY seq")
    suspend fun payloads(sessionId: String): List<ByteArray>

    @Query(
        """
        SELECT COUNT(*) AS count, MIN(startEpochMs) AS firstStartMs, MAX(startEpochMs) AS lastStartMs
        FROM sensor_batch WHERE sessionId = :sessionId
        """
    )
    suspend fun summary(sessionId: String): BatchSummary

    @Query(
        """
        DELETE FROM sensor_batch WHERE startEpochMs < :cutoffEpochMs
        AND sessionId NOT IN (SELECT id FROM session WHERE research = 1)
        """
    )
    suspend fun deleteUnflaggedBefore(cutoffEpochMs: Long): Int
}

@Dao
interface EcgRecordingDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(recording: EcgRecordingEntity): Long

    @Query("SELECT * FROM ecg_recording WHERE id = :id")
    suspend fun get(id: String): EcgRecordingEntity?

    @Query("DELETE FROM ecg_recording WHERE id LIKE :pattern")
    suspend fun deleteMatching(pattern: String): Int

    @Query(
        """
        SELECT * FROM ecg_recording
        WHERE startEpochMs BETWEEN :fromEpochMs AND :toEpochMs ORDER BY startEpochMs
        """
    )
    suspend fun between(fromEpochMs: Long, toEpochMs: Long): List<EcgRecordingEntity>

    @Query(
        "SELECT id, startEpochMs, sampleHz, sampleCount, leadOffFraction FROM ecg_recording ORDER BY startEpochMs DESC"
    )
    fun observeSummaries(): Flow<List<EcgSummary>>
}

@Dao
interface EpisodeDao {
    @Insert
    suspend fun insert(episode: EpisodeEntity): Long

    @Upsert
    suspend fun upsert(episode: EpisodeEntity)

    @Query("SELECT * FROM episode WHERE id = :id")
    suspend fun get(id: Long): EpisodeEntity?

    @Query("SELECT MAX(id) FROM episode")
    suspend fun maxId(): Long?

    @Query("DELETE FROM episode WHERE sessionId LIKE :pattern OR ecgRecordingId LIKE :pattern")
    suspend fun deleteReplay(pattern: String): Int

    @Query("SELECT * FROM episode ORDER BY startEpochMs DESC")
    fun observeAll(): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episode ORDER BY startEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episode WHERE id = :id")
    fun observe(id: Long): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episode WHERE startEpochMs BETWEEN :fromEpochMs AND :toEpochMs ORDER BY startEpochMs")
    suspend fun between(fromEpochMs: Long, toEpochMs: Long): List<EpisodeEntity>
}

@Dao
interface WindowResultDao {
    @Insert
    suspend fun insert(result: WindowResultEntity): Long

    @Query("SELECT * FROM window_result WHERE sessionId = :sessionId ORDER BY startEpochMs")
    suspend fun forSession(sessionId: String): List<WindowResultEntity>

    @Query("DELETE FROM window_result WHERE sessionId LIKE :pattern")
    suspend fun deleteForSessions(pattern: String): Int

    @Query(
        """
        SELECT COUNT(*) AS total,
               COALESCE(SUM(CASE WHEN clean = 1 THEN 1 ELSE 0 END), 0) AS clean,
               COALESCE(SUM(CASE WHEN rhythm = 'IRREGULAR' THEN 1 ELSE 0 END), 0) AS irregular
        FROM window_result WHERE startEpochMs >= :fromEpochMs
        """
    )
    fun observeStatsSince(fromEpochMs: Long): Flow<WindowStats>
}
