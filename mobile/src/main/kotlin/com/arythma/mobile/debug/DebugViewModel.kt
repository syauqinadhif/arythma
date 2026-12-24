package com.arythma.mobile.debug

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.mobile.R
import com.arythma.mobile.data.RecordingRepository
import com.arythma.mobile.data.db.EcgSummary
import com.arythma.mobile.data.db.SessionSummary
import com.arythma.mobile.export.SessionExporter
import com.arythma.mobile.replay.ReplayEntry
import com.arythma.mobile.replay.ReplayProgress
import com.arythma.mobile.replay.Replayer
import com.arythma.mobile.transport.CommandResult
import com.arythma.mobile.transport.ReceivedStatus
import com.arythma.mobile.transport.WatchCommander
import com.arythma.mobile.transport.WatchStatusRepository
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.MonitoringScheme
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DebugUiState(
    val status: ReceivedStatus? = null,
    val sessions: List<SessionSummary> = emptyList(),
    val ecgs: List<EcgSummary> = emptyList(),
    @StringRes val message: Int? = null,
    val busy: Boolean = false
)

data class ReplayUiState(val entries: List<ReplayEntry> = emptyList(), val progress: ReplayProgress? = null)

@HiltViewModel
class DebugViewModel @Inject constructor(
    private val repository: RecordingRepository,
    private val commander: WatchCommander,
    private val exporter: SessionExporter,
    private val replayer: Replayer,
    statusRepository: WatchStatusRepository
) : ViewModel() {
    private val message = MutableStateFlow<Int?>(null)
    private val busy = MutableStateFlow(false)
    private val shares = Channel<File>(Channel.BUFFERED)
    val shareRequests: Flow<File> = shares.receiveAsFlow()

    val state: StateFlow<DebugUiState> = combine(
        statusRepository.latest,
        repository.sessionSummaries(),
        repository.ecgSummaries(),
        message,
        busy
    ) { status, sessions, ecgs, msg, isBusy -> DebugUiState(status, sessions, ecgs, msg, isBusy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebugUiState())

    private val replayEntries = MutableStateFlow<List<ReplayEntry>>(emptyList())

    val replay: StateFlow<ReplayUiState> = combine(replayEntries, replayer.progress, ::ReplayUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReplayUiState())

    init {
        refreshReplay()
    }

    fun refreshReplay() {
        viewModelScope.launch { replayEntries.value = replayer.entries() }
    }

    fun playReplay(name: String) {
        replayEntries.value.firstOrNull { it.name == name }?.let(replayer::play)
    }

    fun clearReplay() = work {
        replayer.clear()
        message.value = R.string.replay_cleared
    }

    fun startContinuous() = command { commander.start(MonitoringScheme.CONTINUOUS) }

    fun startInterval() = command { commander.start(MonitoringScheme.INTERVAL) }

    fun stop() = command { commander.stop() }

    fun requestEcg() = command { commander.requestEcg() }

    fun setResearch(sessionId: String, research: Boolean) {
        viewModelScope.launch { repository.setResearch(sessionId, research) }
    }

    fun export(sessionId: String) = work {
        try {
            shares.send(exporter.export(sessionId))
            message.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ArLog.e(SCOPE, "export failed", e)
            message.value = R.string.export_failed
        }
    }

    private fun command(block: suspend () -> CommandResult) = work {
        message.value = when (block()) {
            CommandResult.SENT -> R.string.command_sent
            CommandResult.NO_WATCH -> R.string.command_no_watch
            CommandResult.FAILED -> R.string.command_failed
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy.value = false
            }
        }
    }

    private companion object {
        const val SCOPE = "debug"
    }
}
