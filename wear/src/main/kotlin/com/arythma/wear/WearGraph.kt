package com.arythma.wear

import android.content.Context
import com.arythma.wear.recording.RecordingEngine
import com.arythma.wear.sensor.HealthServiceConnector
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.storage.PendingStore
import com.arythma.wear.transport.BatchSender
import com.arythma.wear.transport.DataLayerPhoneLink
import com.arythma.wear.transport.StatusReporter
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** Process-wide singletons shared by activities and services. */
class WearGraph(context: Context) {
    // Owned by the Application for the process lifetime; never cancelled by design.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val connector = HealthServiceConnector(context)
    val store = PendingStore(File(context.filesDir, "pending"))
    val activeEngine = MutableStateFlow<RecordingEngine?>(null)
    val lastRecordingError = MutableStateFlow<SensorError?>(null)
    private val _pendingCount = MutableStateFlow(store.pendingCount())
    val pendingCount: StateFlow<Int> = _pendingCount

    private val sendTrigger = trigger()
    private val statusTrigger = trigger()
    private val sender = BatchSender(store, DataLayerPhoneLink(context), onProgress = ::refreshPendingCount)
    private val statusReporter = StatusReporter(context)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val engineState = activeEngine.flatMapLatest { it?.state ?: flowOf(null) }

    fun start() {
        appScope.launch { sender.run(merge(sendTrigger, ticker(SEND_INTERVAL_MS)).onStart { emit(Unit) }) }
        appScope.launch { reportStatus() }
    }

    fun onPendingChanged() {
        refreshPendingCount()
        sendTrigger.tryEmit(Unit)
    }

    fun requestSend() {
        sendTrigger.tryEmit(Unit)
    }

    fun requestStatusUpdate() {
        statusTrigger.tryEmit(Unit)
    }

    private fun refreshPendingCount() {
        _pendingCount.value = store.pendingCount()
    }

    @OptIn(FlowPreview::class)
    private suspend fun reportStatus() {
        val ticks = merge(statusTrigger, ticker(STATUS_INTERVAL_MS)).onStart { emit(Unit) }
        combine(engineState, pendingCount, lastRecordingError, ticks) { s, p, e, _ -> Triple(s, p, e) }
            .debounce(STATUS_DEBOUNCE_MS)
            .collect { (s, p, e) -> statusReporter.send(s, p, e) }
    }

    private fun ticker(periodMs: Long) = flow {
        while (true) {
            delay(periodMs)
            emit(Unit)
        }
    }

    private companion object {
        const val SEND_INTERVAL_MS = 5 * 60_000L
        const val STATUS_INTERVAL_MS = 5 * 60_000L
        const val STATUS_DEBOUNCE_MS = 1_000L

        fun trigger() = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }
}

val Context.graph: WearGraph
    get() = (applicationContext as ArythmaWearApp).graph
