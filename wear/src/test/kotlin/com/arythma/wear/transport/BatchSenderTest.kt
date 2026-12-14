package com.arythma.wear.transport

import com.arythma.shared.DataLayerPaths
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import com.arythma.shared.protocol.ServiceState
import com.arythma.wear.recording.EngineState
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.storage.PendingStore
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class BatchSenderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeLink(var node: String? = "phone") : PhoneLink {
        val sent = ArrayList<Pair<String, ByteArray>>()
        var failAfter = Int.MAX_VALUE
        var throwInstead = false

        override suspend fun phoneNodeId() = node

        override suspend fun send(nodeId: String, path: String, payload: ByteArray): Boolean {
            if (sent.size >= failAfter) {
                if (throwInstead) throw IOException("channel broke")
                return false
            }
            sent += path to payload
            return true
        }
    }

    private fun store() = PendingStore(tmp.newFolder()).apply {
        (0L until 3L).forEach { putBatch(SensorBatch(seq = it, sessionId = "s", startEpochMs = 1_000L + it * 30_000)) }
        putEcg(EcgRecording("e1", 50_000L, 500))
    }

    @Test
    fun sendsEcgFirstThenBatchesInOrderAndClearsStore() = runTest {
        val store = store()
        val link = FakeLink()

        val result = BatchSender(store, link).drain()

        assertEquals(DrainResult.Done(4), result)
        assertEquals(DataLayerPaths.ECG, link.sent[0].first)
        val seqs = link.sent.drop(1).map { ProtocolCodec.decode<SensorBatch>(it.second).seq }
        assertEquals(listOf(0L, 1L, 2L), seqs)
        assertEquals(0, store.pendingCount())
    }

    @Test
    fun stopsAtFirstFailureAndKeepsUnsentItems() = runTest {
        val store = store()
        val link = FakeLink().apply { failAfter = 2 }

        val result = BatchSender(store, link).drain()

        assertEquals(DrainResult.Failed(2), result)
        assertEquals(2, store.pendingCount())
        val remaining = store.batchKeys().map { ProtocolCodec.decode<SensorBatch>(store.readBatch(it)!!).seq }
        assertEquals(listOf(1L, 2L), remaining)
    }

    @Test
    fun exceptionCountsAsFailure() = runTest {
        val store = store()
        val link = FakeLink().apply {
            failAfter = 0
            throwInstead = true
        }
        assertEquals(DrainResult.Failed(0), BatchSender(store, link).drain())
        assertEquals(4, store.pendingCount())
    }

    @Test
    fun noPhoneLeavesEverything() = runTest {
        val store = store()
        assertEquals(DrainResult.NoPhone, BatchSender(store, FakeLink(node = null)).drain())
        assertEquals(4, store.pendingCount())
    }

    @Test
    fun runRetriesWithBackoffUntilPhoneAccepts() = runTest {
        val store = store()
        val link = FakeLink().apply { failAfter = 0 }
        val triggers = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val job = launch { BatchSender(store, link).run(triggers) }
        runCurrent()
        triggers.tryEmit(Unit)
        runCurrent()
        assertEquals(4, store.pendingCount())

        link.failAfter = Int.MAX_VALUE
        advanceTimeBy(BatchSender.BASE_BACKOFF_MS + 1)
        runCurrent()

        assertEquals(0, store.pendingCount())
        job.cancel()
    }

    @Test
    fun backoffDoublesAndCaps() {
        assertEquals(2_000L, BatchSender.backoffMs(0))
        assertEquals(4_000L, BatchSender.backoffMs(1))
        assertEquals(64_000L, BatchSender.backoffMs(5))
        assertEquals(BatchSender.MAX_BACKOFF_MS, BatchSender.backoffMs(10))
        assertEquals(BatchSender.MAX_BACKOFF_MS, BatchSender.backoffMs(100))
    }

    @Test
    fun serviceStateMapping() {
        assertEquals(ServiceState.IDLE, StatusReporter.toServiceState(null, null))
        assertEquals(ServiceState.ERROR, StatusReporter.toServiceState(null, SensorError.SDK_POLICY))
        assertEquals(ServiceState.MONITORING, StatusReporter.toServiceState(EngineState.RECORDING, null))
        assertEquals(ServiceState.MONITORING, StatusReporter.toServiceState(EngineState.OFF_PERIOD, null))
        assertEquals(ServiceState.RECORDING_ECG, StatusReporter.toServiceState(EngineState.PAUSED, null))
        assertEquals(ServiceState.ERROR, StatusReporter.toServiceState(EngineState.STOPPED, SensorError.PERMISSION))
    }
}
