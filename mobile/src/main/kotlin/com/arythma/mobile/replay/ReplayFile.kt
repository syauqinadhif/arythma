package com.arythma.mobile.replay

import com.arythma.mobile.signal.AccUnits
import com.arythma.shared.SignalConfig
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.SensorBatch
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A dataset recording written by `ml/scripts/make_replay.py`; [kind] is `ppg` or `ecg`. */
@Serializable
data class ReplayFile(
    val version: Int,
    val kind: String,
    val label: String,
    val source: String,
    val license: String = "",
    val ppgHz: Int? = null,
    val ppg: IntArray? = null,
    val sampleHz: Int? = null,
    val samples: FloatArray? = null
) {
    val isPpg: Boolean get() = kind == KIND_PPG

    /** Full 30 s batches ending at [endEpochMs], with a still wrist, so the motion gate passes. */
    fun toBatches(sessionId: String, endEpochMs: Long): List<SensorBatch> {
        val p = requireNotNull(ppg) { "not a PPG replay" }
        require(ppgHz == SignalConfig.PPG_HZ) { "replay PPG must be ${SignalConfig.PPG_HZ} Hz, got $ppgHz" }
        val perBatch = (BATCH_MS / 1000 * SignalConfig.PPG_HZ).toInt()
        val n = p.size / perBatch
        val gravity = (9.81 / AccUnits.RAW_TO_MS2).roundToInt()
        return List(n) { i ->
            SensorBatch(
                seq = i.toLong(),
                sessionId = sessionId,
                startEpochMs = endEpochMs - (n - i) * BATCH_MS,
                ppgGreen = p.copyOfRange(i * perBatch, (i + 1) * perBatch),
                accX = IntArray(perBatch),
                accY = IntArray(perBatch),
                accZ = IntArray(perBatch) { gravity + it % 3 - 1 },
                flags = SensorBatch.FLAG_GAPS_INDEXED
            )
        }
    }

    fun toEcg(id: String, startEpochMs: Long): EcgRecording {
        val s = requireNotNull(samples) { "not an ECG replay" }
        return EcgRecording(
            id = id,
            startEpochMs = startEpochMs,
            sampleHz = requireNotNull(sampleHz),
            samples = s,
            leadOffFlags = IntArray(s.size)
        )
    }

    companion object {
        const val SUPPORTED_VERSION = 1
        const val KIND_PPG = "ppg"
        const val KIND_ECG = "ecg"
        const val ID_PREFIX = "replay-"
        private const val BATCH_MS = 30_000L
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): ReplayFile = json.decodeFromString(serializer(), text).also {
            require(it.version == SUPPORTED_VERSION) { "replay version ${it.version} not supported" }
            require(it.kind == KIND_PPG || it.kind == KIND_ECG) { "unknown replay kind ${it.kind}" }
        }
    }
}
