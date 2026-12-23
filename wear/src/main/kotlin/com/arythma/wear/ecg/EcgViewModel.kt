package com.arythma.wear.ecg

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.shared.log.ArLog
import com.arythma.wear.graph
import com.arythma.wear.sensor.SensorException
import com.arythma.wear.sensor.awaitConnected
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EcgUiState {
    data object Ready : EcgUiState

    data object Preparing : EcgUiState

    data class Measuring(
        val progress: Float,
        val inContact: Boolean,
        val started: Boolean,
        val restarted: Boolean = false
    ) : EcgUiState

    data object Saved : EcgUiState

    data class Failed(val reason: Reason) : EcgUiState

    enum class Reason { NO_CONTACT, INTERRUPTED, SENSOR }
}

class EcgViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    private val recorder = EcgRecorder(graph.connector)
    private val _state = MutableStateFlow<EcgUiState>(EcgUiState.Ready)
    val state: StateFlow<EcgUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        _state.value = EcgUiState.Preparing
        job = viewModelScope.launch {
            _state.value = try {
                if (!graph.connector.awaitConnected()) {
                    EcgUiState.Failed(EcgUiState.Reason.SENSOR)
                } else {
                    val record: suspend () -> EcgRecordingResult = {
                        recorder.record { c ->
                            _state.value =
                                EcgUiState.Measuring(c.progress, c.inContact, c.startMs != null, c.restarts > 0)
                        }
                    }
                    when (val result = graph.activeEngine.value?.pauseFor(record) ?: record()) {
                        is EcgRecordingResult.Complete -> {
                            withContext(Dispatchers.IO) { graph.store.putEcg(result.recording) }
                            graph.onPendingChanged()
                            EcgUiState.Saved
                        }
                        is EcgRecordingResult.Incomplete -> EcgUiState.Failed(
                            if (result.hadContact) EcgUiState.Reason.INTERRUPTED else EcgUiState.Reason.NO_CONTACT
                        )
                    }
                }
            } catch (e: SensorException) {
                ArLog.e("ecg", "ecg failed: ${e.message}", e)
                EcgUiState.Failed(EcgUiState.Reason.SENSOR)
            }
        }
    }

    fun reset() {
        if (job?.isActive != true) _state.value = EcgUiState.Ready
    }
}
