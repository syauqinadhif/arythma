package com.arythma.mobile.data

import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class GzipTest {
    @Test
    fun roundTripsBatchPayload() {
        val batch = SensorBatch(
            seq = 7,
            sessionId = "s",
            startEpochMs = 1L,
            ppgGreen = IntArray(750) { 100_000 + it % 50 },
            accX = IntArray(750) { it % 7 }
        )
        val raw = ProtocolCodec.encode(batch)
        val restored = RecordingRepository.decodeBatch(Gzip.compress(raw))
        assertArrayEquals(batch.ppgGreen, restored.ppgGreen)
        assertEquals(7L, restored.seq)
    }
}
