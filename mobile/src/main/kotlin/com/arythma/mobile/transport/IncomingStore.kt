package com.arythma.mobile.transport

import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.SensorBatch

sealed interface StoreOutcome {
    data class Stored(val newGap: LongRange? = null) : StoreOutcome

    data object Duplicate : StoreOutcome
}

/** Durable storage for data arriving from the watch; a return means the data is committed. */
interface IncomingStore {
    suspend fun storeBatch(batch: SensorBatch, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome

    suspend fun storeEcg(recording: EcgRecording, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome

    /** Keeps a payload that could not be decoded so it is not lost and does not block the watch queue. */
    suspend fun quarantine(path: String, raw: ByteArray, reason: String)
}

/** Notified after data is committed; failures here never turn into a NACK. */
interface IncomingListener {
    suspend fun onBatchStored(batch: SensorBatch)

    suspend fun onEcgStored(recording: EcgRecording)
}
