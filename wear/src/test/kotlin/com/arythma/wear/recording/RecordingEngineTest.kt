package com.arythma.wear.recording

import com.arythma.shared.protocol.SensorBatch
import com.arythma.wear.sensor.AccSample
import com.arythma.wear.sensor.ContinuousSession
import com.arythma.wear.sensor.ContinuousSessionFactory
import com.arythma.wear.sensor.HeartRateSample
import com.arythma.wear.sensor.PpgSample
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.sensor.SensorException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingEngineTest {
    private val origin = 1_765_700_000_000L

    private class FakeSession : ContinuousSession {
        val ppgCh = Channel<List<PpgSample>>(Channel.UNLIMITED)
        val accCh = Channel<List<AccSample>>(Channel.UNLIMITED)
        val hrCh = Channel<List<HeartRateSample>>(Channel.UNLIMITED)
        override val ppg = ppgCh.receiveAsFlow()
        override val acc = accCh.receiveAsFlow()
        override val hr = hrCh.receiveAsFlow()
        var flushes = 0
        var stopped = false

        override suspend fun flush() {
            flushes++
        }

        override fun stop() {
            stopped = true
            ppgCh.close()
            accCh.close()
            hrCh.close()
        }
    }

    private class FakeSensors : ContinuousSessionFactory {
        val sessions = ArrayList<FakeSession>()

        override fun open() = FakeSession().also { sessions += it }
    }

    private fun FakeSession.push(fromMs: Long, toMs: Long, origin: Long) {
        for (t in fromMs until toMs step 1_000) {
            val e = minOf(t + 1_000, toMs)
            ppgCh.trySend((t until e step 40).map { PpgSample(origin + it, 1, 0) })
            accCh.trySend((t until e step 40).map { AccSample(origin + it, 1, 2, 3) })
            hrCh.trySend((t until e step 1_000).map { HeartRateSample(origin + it, 70, 1, listOf(850), listOf(0)) })
        }
    }

    private fun TestScope.engine(schedule: MonitoringSchedule, sensors: FakeSensors, sink: MutableList<SensorBatch>) =
        RecordingEngine(
            sessionId = "s1",
            originMs = origin,
            schedule = schedule,
            sensors = sensors,
            sink = { sink += it },
            clock = { origin + testScheduler.currentTime }
        )

    @Test
    fun continuousRecordingEmitsClosedWindowsAndFlushesOnStop() = runTest {
        val sensors = FakeSensors()
        val out = ArrayList<SensorBatch>()
        val engine = engine(MonitoringSchedule.Continuous, sensors, out)
        val job = launch { engine.run() }
        runCurrent()

        sensors.sessions.single().push(0, 31_000, origin)
        runCurrent()
        assertEquals(1, out.size)

        engine.stop()
        job.join()

        assertEquals(listOf(0L, 1L), out.map { it.seq })
        assertEquals(750, out[0].ppgGreen.size)
        assertEquals(25, out[1].ppgGreen.size)
        val session = sensors.sessions.single()
        assertTrue(session.stopped)
        assertEquals(1, session.flushes)
        assertEquals(EngineState.STOPPED, engine.state.value)
    }

    @Test
    fun intervalScheduleStopsSensorsDuringOffPeriodAndReopensAfter() = runTest {
        val sensors = FakeSensors()
        val out = ArrayList<SensorBatch>()
        val engine = engine(MonitoringSchedule.Interval(60_000, 60_000), sensors, out)
        val job = launch { engine.run() }
        runCurrent()
        assertEquals(EngineState.RECORDING, engine.state.value)

        sensors.sessions[0].push(0, 60_000, origin)
        advanceTimeBy(60_001)
        runCurrent()

        assertTrue(sensors.sessions[0].stopped)
        assertEquals(EngineState.OFF_PERIOD, engine.state.value)
        assertEquals(2, out.size)
        assertEquals(0, out.sumOf { it.flags and (SensorBatch.FLAG_PPG_GAP or SensorBatch.FLAG_ACC_GAP) })

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(2, sensors.sessions.size)
        assertEquals(EngineState.RECORDING, engine.state.value)

        engine.stop()
        job.join()
    }

    @Test
    fun pauseForEcgStopsSensorsRunsBlockAndFlagsAffectedWindows() = runTest {
        val sensors = FakeSensors()
        val out = ArrayList<SensorBatch>()
        val engine = engine(MonitoringSchedule.Continuous, sensors, out)
        val job = launch { engine.run() }
        runCurrent()
        sensors.sessions[0].push(0, 10_000, origin)
        advanceTimeBy(10_000)
        runCurrent()

        var sensorsStoppedDuringBlock = false
        val ecg = async {
            engine.pauseFor {
                sensorsStoppedDuringBlock = sensors.sessions[0].stopped
                delay(30_000)
                "ecg"
            }
        }
        runCurrent()
        assertEquals(EngineState.PAUSED, engine.state.value)

        advanceTimeBy(30_001)
        runCurrent()
        assertEquals("ecg", ecg.await())
        assertTrue(sensorsStoppedDuringBlock)
        assertEquals(2, sensors.sessions.size)

        sensors.sessions[1].push(40_000, 61_000, origin)
        runCurrent()
        engine.stop()
        job.join()

        val paused = out.map { it.flags and SensorBatch.FLAG_PAUSED_FOR_ECG != 0 }
        assertEquals(listOf(true, true, false), paused)
    }

    @Test
    fun trackerErrorStopsTheEngineWithSensorException() = runTest {
        val sensors = FakeSensors()
        val engine = engine(MonitoringSchedule.Continuous, sensors, ArrayList())
        val result = async { runCatching { engine.run() } }
        runCurrent()

        sensors.sessions.single().ppgCh.close(SensorException(SensorError.SDK_POLICY, "policy"))
        runCurrent()

        val error = result.await().exceptionOrNull()
        assertTrue(error is SensorException && error.error == SensorError.SDK_POLICY)
        assertTrue(sensors.sessions.single().stopped)
        assertEquals(EngineState.STOPPED, engine.state.value)
    }

    @Test
    fun pauseForWithoutRunningEngineJustRunsTheBlock() = runTest {
        val engine = engine(MonitoringSchedule.Continuous, FakeSensors(), ArrayList())
        val result = async { engine.pauseFor { "direct" } }
        advanceTimeBy(RecordingEngine.HANDSHAKE_TIMEOUT_MS + 1)
        assertEquals("direct", result.await())
    }
}
