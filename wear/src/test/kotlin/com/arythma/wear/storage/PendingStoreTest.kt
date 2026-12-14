package com.arythma.wear.storage

import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PendingStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun batch(seq: Long, start: Long = 1_765_700_000_000L + seq * 30_000, session: String = "s1") =
        SensorBatch(seq = seq, sessionId = session, startEpochMs = start, ppgGreen = IntArray(750) { it })

    @Test
    fun batchesComeBackInDeliveryOrderAndSurviveReopen() {
        val root = tmp.newFolder()
        val store = PendingStore(root)
        listOf(2L, 0L, 10L, 1L).forEach { store.putBatch(batch(it)) }

        val reopened = PendingStore(root)
        val keys = reopened.batchKeys()

        assertEquals(4, keys.size)
        val seqs = keys.map { ProtocolCodec.decode<SensorBatch>(reopened.readBatch(it)!!).seq }
        assertEquals(listOf(0L, 1L, 2L, 10L), seqs)
    }

    @Test
    fun ackRemovesOnlyThatBatch() {
        val store = PendingStore(tmp.newFolder())
        store.putBatch(batch(0))
        store.putBatch(batch(1))

        val first = store.batchKeys().first()
        assertTrue(store.ackBatch(first))
        assertFalse(store.ackBatch(first))
        assertNull(store.readBatch(first))
        assertEquals(1, store.batchKeys().size)
    }

    @Test
    fun ecgRoundTrip() {
        val store = PendingStore(tmp.newFolder())
        val ecg = EcgRecording("ecg/1", 1_765_700_000_000L, 500, FloatArray(15_000) { it / 1000f }, IntArray(15_000))

        store.putEcg(ecg)
        val key = store.ecgKeys().single()
        val decoded = ProtocolCodec.decode<EcgRecording>(store.readEcg(key)!!)

        assertEquals("ecg/1", decoded.id)
        assertArrayEquals(ecg.samples, decoded.samples, 0f)
        assertEquals(1, store.pendingCount())
    }

    @Test
    fun sizeCapEvictsOldestButNeverTheNewEntry() {
        val dir = tmp.newFolder()
        val queue = FileQueue(dir, maxBytes = 250)

        assertTrue(queue.put("a", ByteArray(100)).isEmpty())
        assertTrue(queue.put("b", ByteArray(100)).isEmpty())
        val evicted = queue.put("c", ByteArray(100))

        assertEquals(listOf("a"), evicted)
        assertEquals(listOf("b", "c"), queue.keys())
        val oversized = queue.put("d", ByteArray(300))
        assertEquals(listOf("b", "c"), oversized)
        assertEquals(listOf("d"), queue.keys())
    }

    @Test
    fun leftoverTempFilesAreRemovedOnOpen() {
        val dir = tmp.newFolder()
        File(dir, "half-written.tmp").writeBytes(ByteArray(10))

        val queue = FileQueue(dir)

        assertTrue(queue.keys().isEmpty())
        assertFalse(File(dir, "half-written.tmp").exists())
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsafeKeyIsRejected() {
        FileQueue(tmp.newFolder()).put("../escape", ByteArray(1))
    }

    @Test
    fun keysAreSortableAcrossSessions() {
        val early = PendingStore.batchKey(batch(seq = 5, start = 1_000, session = "z"))
        val late = PendingStore.batchKey(batch(seq = 0, start = 2_000, session = "a"))
        assertTrue(early < late)
    }
}
