package com.arythma.shared.protocol

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ProtocolRoundTripTest {
    @Test
    fun sensorBatch() {
        val original = SensorBatch(
            seq = 42L,
            sessionId = "session-1",
            startEpochMs = 1_765_700_000_000L,
            ppgGreen = IntArray(750) { it * 3 - 100 },
            accX = IntArray(750) { -it },
            accY = IntArray(750) { it },
            accZ = IntArray(750) { 4096 - it },
            ibiMs = intArrayOf(812, 790, 1020),
            flags = SensorBatch.FLAG_ACC_GAP or SensorBatch.FLAG_PAUSED_FOR_ECG,
            ibiStatus = intArrayOf(0, -1, 0),
            ppgGapIndex = intArrayOf(400)
        )

        val decoded = ProtocolCodec.decode<SensorBatch>(ProtocolCodec.encode(original))

        assertEquals(original.seq, decoded.seq)
        assertEquals(original.sessionId, decoded.sessionId)
        assertEquals(original.startEpochMs, decoded.startEpochMs)
        assertContentEquals(original.ppgGreen, decoded.ppgGreen)
        assertContentEquals(original.accX, decoded.accX)
        assertContentEquals(original.accY, decoded.accY)
        assertContentEquals(original.accZ, decoded.accZ)
        assertContentEquals(original.ibiMs, decoded.ibiMs)
        assertEquals(original.flags, decoded.flags)
        assertContentEquals(original.ibiStatus, decoded.ibiStatus)
        assertContentEquals(original.ppgGapIndex, decoded.ppgGapIndex)
    }

    @Test
    fun sensorBatchWithEmptyArrays() {
        val original = SensorBatch(seq = 0L, sessionId = "s", startEpochMs = 0L)

        val decoded = ProtocolCodec.decode<SensorBatch>(ProtocolCodec.encode(original))

        assertEquals(0, decoded.ppgGreen.size)
        assertEquals(0, decoded.ibiMs.size)
        assertEquals(0, decoded.flags)
        assertEquals(0, decoded.ppgGapIndex.size)
    }

    @Test
    fun ecgRecording() {
        val original = EcgRecording(
            id = "ecg-1",
            startEpochMs = 1_765_700_000_000L,
            sampleHz = 500,
            samples = FloatArray(15_000) { (it % 500) / 250f - 1f },
            leadOffFlags = IntArray(15_000) { if (it < 10) 1 else 0 }
        )

        val decoded = ProtocolCodec.decode<EcgRecording>(ProtocolCodec.encode(original))

        assertEquals(original.id, decoded.id)
        assertEquals(original.startEpochMs, decoded.startEpochMs)
        assertEquals(original.sampleHz, decoded.sampleHz)
        assertContentEquals(original.samples, decoded.samples)
        assertContentEquals(original.leadOffFlags, decoded.leadOffFlags)
    }

    @Test
    fun command() {
        listOf(
            Command(issuedAtEpochMs = 1L),
            Command(issuedAtEpochMs = 2L, scheme = MonitoringScheme.INTERVAL, intervalOnMin = 1, intervalOffMin = 4)
        ).forEach { original ->
            assertEquals(original, ProtocolCodec.decode<Command>(ProtocolCodec.encode(original)))
        }
    }

    @Test
    fun watchStatus() {
        listOf(
            WatchStatus(timestampEpochMs = 1L, batteryPercent = 80, serviceState = ServiceState.MONITORING),
            WatchStatus(
                timestampEpochMs = 2L,
                batteryPercent = 15,
                serviceState = ServiceState.ERROR,
                pendingBatches = 7,
                sdkError = "SDK_POLICY_ERROR"
            )
        ).forEach { original ->
            assertEquals(original, ProtocolCodec.decode<WatchStatus>(ProtocolCodec.encode(original)))
        }
    }
}
