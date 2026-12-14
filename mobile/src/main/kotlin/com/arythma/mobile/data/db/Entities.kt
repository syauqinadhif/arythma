package com.arythma.mobile.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "session")
data class SessionEntity(
    @PrimaryKey val id: String,
    val firstReceivedEpochMs: Long,
    @ColumnInfo(defaultValue = "0") val research: Boolean = false,
    val note: String? = null
)

/** One 30 s [com.arythma.shared.protocol.SensorBatch]; [payload] is the gzip of its ProtoBuf encoding. */
@Entity(
    tableName = "sensor_batch",
    indices = [Index(value = ["sessionId", "seq"], unique = true), Index("startEpochMs")]
)
data class SensorBatchEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val sessionId: String,
    val seq: Long,
    val startEpochMs: Long,
    val flags: Int,
    val ppgCount: Int,
    val accCount: Int,
    val ibiCount: Int,
    val receivedAtEpochMs: Long,
    val payload: ByteArray
)

/** [payload] is the gzip of the ProtoBuf-encoded [com.arythma.shared.protocol.EcgRecording]. */
@Entity(tableName = "ecg_recording", indices = [Index("startEpochMs")])
data class EcgRecordingEntity(
    @PrimaryKey val id: String,
    val startEpochMs: Long,
    val sampleHz: Int,
    val sampleCount: Int,
    val leadOffFraction: Float,
    val receivedAtEpochMs: Long,
    val payload: ByteArray
)

enum class EpisodeStatus { SUSPECTED, CONFIRMED_AF, NOT_AF, INCONCLUSIVE }

@Entity(tableName = "episode", indices = [Index("startEpochMs")])
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String?,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val status: EpisodeStatus,
    val ecgRecordingId: String? = null,
    val ecgLabel: String? = null,
    val ecgProbability: Float? = null,
    val activityContext: String? = null,
    val note: String? = null
)

/**
 * Result of one analysis window. [clean] / [rhythm] stay null while no thresholds or model are configured;
 * [featuresJson] keeps the computed features so windows can be re-scored later.
 */
@Entity(
    tableName = "window_result",
    indices = [Index(value = ["sessionId", "startEpochMs"]), Index("episodeId")]
)
data class WindowResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val startEpochMs: Long,
    val durationMs: Long,
    val clean: Boolean?,
    val method: String,
    val rhythm: String?,
    val afProbability: Float?,
    val quality: Float?,
    val activityContext: String?,
    val featuresJson: String?,
    val episodeId: Long? = null
)
