package com.arythma.wear.storage

import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import java.io.File

/** Batches and ECG recordings kept on the watch until the phone acknowledges them. */
class PendingStore(root: File, maxBytes: Long = FileQueue.DEFAULT_MAX_BYTES) {
    private val batches = FileQueue(File(root, "batches"), maxBytes)
    private val ecgs = FileQueue(File(root, "ecg"), maxBytes)

    fun putBatch(batch: SensorBatch): List<String> = batches.put(batchKey(batch), ProtocolCodec.encode(batch))

    fun batchKeys(): List<String> = batches.keys()

    fun readBatch(key: String): ByteArray? = batches.read(key)

    fun ackBatch(key: String): Boolean = batches.remove(key)

    fun putEcg(recording: EcgRecording): List<String> = ecgs.put(ecgKey(recording), ProtocolCodec.encode(recording))

    fun ecgKeys(): List<String> = ecgs.keys()

    fun readEcg(key: String): ByteArray? = ecgs.read(key)

    fun ackEcg(key: String): Boolean = ecgs.remove(key)

    fun pendingCount(): Int = batches.keys().size + ecgs.keys().size

    companion object {
        // Zero-padded start time and seq keep lexicographic order equal to delivery order.
        fun batchKey(batch: SensorBatch): String =
            "%013d-%s-%010d".format(batch.startEpochMs, safe(batch.sessionId), batch.seq)

        fun ecgKey(recording: EcgRecording): String = "%013d-%s".format(recording.startEpochMs, safe(recording.id))

        private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")
    }
}
