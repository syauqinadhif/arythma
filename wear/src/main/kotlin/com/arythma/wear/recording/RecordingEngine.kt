package com.arythma.wear.recording

import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.SensorBatch
import com.arythma.wear.sensor.ContinuousSessionFactory
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.sensor.SensorException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class EngineState { STARTING, RECORDING, OFF_PERIOD, PAUSED, STOPPED }

/** Runs the monitoring schedule: continuous trackers → [BatchAssembler] → [sink]. */
class RecordingEngine(
    val sessionId: String,
    private val originMs: Long,
    private val schedule: MonitoringSchedule,
    private val sensors: ContinuousSessionFactory,
    private val sink: suspend (SensorBatch) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val assembler = BatchAssembler(sessionId, originMs)
    private val lock = Mutex()
    private val control = Channel<Control>()
    private val _state = MutableStateFlow(EngineState.STARTING)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private sealed interface Control {
        class Pause : Control {
            val paused = CompletableDeferred<Unit>()
            val resume = CompletableDeferred<Unit>()
        }

        data object Stop : Control
    }

    private sealed interface Outcome {
        data object PeriodEnded : Outcome

        data class Received(val control: Control) : Outcome

        data object SensorsEnded : Outcome
    }

    /** Returns after [stop]; throws [SensorException] if a tracker fails. */
    suspend fun run() {
        try {
            while (true) {
                val now = clock()
                val next = schedule.nextTransitionMs(originMs, now)
                val control = if (schedule.isOn(originMs, now)) {
                    _state.value = EngineState.RECORDING
                    when (val outcome = recordUntil(next)) {
                        Outcome.PeriodEnded -> {
                            emitFlushed()
                            null
                        }
                        is Outcome.Received -> outcome.control
                        Outcome.SensorsEnded ->
                            throw SensorException(SensorError.TRACKER_UNAVAILABLE, "sensor streams ended unexpectedly")
                    }
                } else {
                    _state.value = EngineState.OFF_PERIOD
                    if (next == null) control.receive() else withTimeoutOrNull(next - now) { control.receive() }
                }
                when (control) {
                    is Control.Pause -> pause(control)
                    Control.Stop -> return
                    null -> Unit
                }
            }
        } finally {
            withContext(NonCancellable) {
                emitFlushed()
                _state.value = EngineState.STOPPED
            }
        }
    }

    /** Graceful stop: sensors are flushed and every pending window is emitted. */
    suspend fun stop() {
        withTimeoutOrNull(HANDSHAKE_TIMEOUT_MS) { control.send(Control.Stop) }
    }

    /** Stops continuous trackers, runs [block] (e.g. an ECG), then resumes. */
    suspend fun <T> pauseFor(block: suspend () -> T): T {
        val request = Control.Pause()
        val delivered = withTimeoutOrNull(HANDSHAKE_TIMEOUT_MS) { control.send(request) } != null
        if (!delivered) return block()
        try {
            if (withTimeoutOrNull(HANDSHAKE_TIMEOUT_MS) { request.paused.await() } == null) {
                ArLog.w(SCOPE, "engine did not confirm pause in time")
            }
            return block()
        } finally {
            request.resume.complete(Unit)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun recordUntil(untilMs: Long?): Outcome = coroutineScope {
        val session = sensors.open()
        val collectors = launch {
            launch { session.ppg.collect { batch -> feed { assembler.addPpg(batch) } } }
            launch { session.acc.collect { batch -> feed { assembler.addAcc(batch) } } }
            launch { session.hr.collect { batch -> feed { assembler.addHeartRate(batch) } } }
        }
        try {
            select {
                control.onReceive { Outcome.Received(it) }
                collectors.onJoin { Outcome.SensorsEnded }
                if (untilMs != null) onTimeout((untilMs - clock()).coerceAtLeast(0)) { Outcome.PeriodEnded }
            }
        } finally {
            withContext(NonCancellable) {
                session.flush()
                session.stop()
                collectors.join()
            }
        }
    }

    private suspend fun pause(request: Control.Pause) {
        val from = clock()
        _state.value = EngineState.PAUSED
        request.paused.complete(Unit)
        if (withTimeoutOrNull(MAX_PAUSE_MS) { request.resume.await() } == null) {
            ArLog.w(SCOPE, "pause exceeded ${MAX_PAUSE_MS / 1000}s, resuming")
        }
        lock.withLock { assembler.notePause(from, clock()) }
    }

    private suspend fun feed(block: () -> List<SensorBatch>) = lock.withLock { block().forEach { sink(it) } }

    private suspend fun emitFlushed() = lock.withLock { assembler.flush().forEach { sink(it) } }

    companion object {
        private const val SCOPE = "engine"
        const val HANDSHAKE_TIMEOUT_MS = 10_000L
        const val MAX_PAUSE_MS = 3 * 60_000L
    }
}
