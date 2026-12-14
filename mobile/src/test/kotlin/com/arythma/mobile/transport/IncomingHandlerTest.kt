package com.arythma.mobile.transport

import com.arythma.shared.DataLayerPaths
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingHandlerTest {
    private class FakeStore : IncomingStore {
        val batches = LinkedHashMap<Pair<String, Long>, SensorBatch>()
        val ecgs = LinkedHashMap<String, EcgRecording>()
        val quarantined = ArrayList<String>()
        var failWith: Exception? = null

        override suspend fun storeBatch(batch: SensorBatch, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome {
            failWith?.let { throw it }
            val key = batch.sessionId to batch.seq
            if (key in batches) return StoreOutcome.Duplicate
            val previousMax = batches.keys.filter { it.first == batch.sessionId }.maxOfOrNull { it.second }
            batches[key] = batch
            return StoreOutcome.Stored(SeqGaps.newGap(previousMax, batch.seq))
        }

        override suspend fun storeEcg(recording: EcgRecording, raw: ByteArray, receivedAtEpochMs: Long): StoreOutcome {
            failWith?.let { throw it }
            return if (ecgs.putIfAbsent(recording.id, recording) ==
                null
            ) {
                StoreOutcome.Stored()
            } else {
                StoreOutcome.Duplicate
            }
        }

        override suspend fun quarantine(path: String, raw: ByteArray, reason: String) {
            quarantined += path
        }
    }

    private class RecordingListener : IncomingListener {
        val batches = ArrayList<Long>()
        val ecgs = ArrayList<String>()
        var failWith: Exception? = null

        override suspend fun onBatchStored(batch: SensorBatch) {
            failWith?.let { throw it }
            batches += batch.seq
        }

        override suspend fun onEcgStored(recording: EcgRecording) {
            ecgs += recording.id
        }
    }

    private val store = FakeStore()
    private val listener = RecordingListener()
    private val handler = IncomingHandler(store, listener) { 1_000L }

    private fun batch(seq: Long) = ProtocolCodec.encode(
        SensorBatch(
            seq = seq,
            sessionId = "s1",
            startEpochMs =
            seq * 30_000
        )
    )

    @Test
    fun storesBatchAndAcks() = runTest {
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertEquals(setOf("s1" to 0L), store.batches.keys)
    }

    @Test
    fun duplicateIsAckedButStoredOnce() = runTest {
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertEquals(1, store.batches.size)
    }

    @Test
    fun gapIsStillAcked() = runTest {
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(3)))
        assertEquals(listOf(1L..2L), SeqGaps.missing(store.batches.keys.map { it.second }.sorted()))
    }

    @Test
    fun storesEcg() = runTest {
        val ecg = EcgRecording("e1", 5L, 500, FloatArray(3) { it.toFloat() }, IntArray(3))
        assertTrue(handler.handle(DataLayerPaths.ECG, ProtocolCodec.encode(ecg)))
        assertEquals(listOf(0f, 1f, 2f), store.ecgs.getValue("e1").samples.toList())
    }

    @Test
    fun storageFailureNacks() = runTest {
        store.failWith = IOException("disk full")
        assertFalse(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertFalse(handler.handle(DataLayerPaths.ECG, ProtocolCodec.encode(EcgRecording("e1", 5L, 500))))
    }

    @Test
    fun undecodablePayloadIsQuarantinedAndAcked() = runTest {
        val garbage = byteArrayOf(0x0A, 0x7F, 0x01)
        assertTrue(handler.handle(DataLayerPaths.BATCH, garbage))
        assertEquals(listOf(DataLayerPaths.BATCH), store.quarantined)
        assertTrue(store.batches.isEmpty())
    }

    @Test
    fun listenerSeesNewDataOnlyOnce() = runTest {
        handler.handle(DataLayerPaths.BATCH, batch(0))
        handler.handle(DataLayerPaths.BATCH, batch(0))
        handler.handle(DataLayerPaths.ECG, ProtocolCodec.encode(EcgRecording("e1", 5L, 500)))
        assertEquals(listOf(0L), listener.batches)
        assertEquals(listOf("e1"), listener.ecgs)
    }

    @Test
    fun listenerFailureStillAcks() = runTest {
        listener.failWith = IllegalStateException("analysis broke")
        assertTrue(handler.handle(DataLayerPaths.BATCH, batch(0)))
        assertEquals(1, store.batches.size)
    }

    @Test
    fun unknownPathNacks() = runTest {
        assertFalse(handler.handle("/arythma/v1/other", batch(0)))
    }
}
