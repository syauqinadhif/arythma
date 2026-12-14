package com.arythma.mobile.ui.ecg

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.mobile.R
import com.arythma.mobile.data.RecordingRepository
import com.arythma.mobile.data.db.EcgSummary
import com.arythma.mobile.inference.EcgClass
import com.arythma.mobile.inference.EcgClassifierProvider
import com.arythma.mobile.inference.EcgPrediction
import com.arythma.mobile.signal.Preprocess
import com.arythma.shared.protocol.EcgRecording
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@StringRes
fun EcgClass.labelRes(): Int = when (this) {
    EcgClass.NORMAL -> R.string.ecg_class_N
    EcgClass.AF -> R.string.ecg_class_A
    EcgClass.OTHER -> R.string.ecg_class_O
    EcgClass.NOISY -> R.string.ecg_class_noise
}

@HiltViewModel
class EcgListViewModel @Inject constructor(repository: RecordingRepository) : ViewModel() {
    val recordings: StateFlow<List<EcgSummary>?> = repository.ecgSummaries()
        .map<List<EcgSummary>, List<EcgSummary>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** [displayMv] is band-passed for reading; the classifier always gets the raw samples. */
data class EcgView(
    val recording: EcgRecording,
    val displayMv: FloatArray,
    val leadOffPercent: Int,
    val prediction: EcgPrediction?,
    val predictionDone: Boolean
)

sealed interface EcgViewerState {
    data object Loading : EcgViewerState

    data object NotFound : EcgViewerState

    data class Ready(val view: EcgView) : EcgViewerState
}

@HiltViewModel
class EcgViewerViewModel @Inject constructor(
    private val repository: RecordingRepository,
    private val classifier: EcgClassifierProvider,
    handle: SavedStateHandle
) : ViewModel() {
    private val _state = MutableStateFlow<EcgViewerState>(EcgViewerState.Loading)
    val state: StateFlow<EcgViewerState> = _state

    private val _secondsPerRow = MutableStateFlow(DEFAULT_SECONDS)
    val secondsPerRow: StateFlow<Float> = _secondsPerRow

    init {
        val id = handle.get<String>(ARG_ID)
        viewModelScope.launch {
            val rec = id?.let { repository.ecg(it) }
            if (rec == null) {
                _state.value = EcgViewerState.NotFound
                return@launch
            }
            val display = withContext(Dispatchers.Default) { displaySignal(rec) }
            val leadOff = if (rec.leadOffFlags.isEmpty()) {
                0
            } else {
                100 * rec.leadOffFlags.count { it != 0 } /
                    rec.leadOffFlags.size
            }
            val view = EcgView(rec, display, leadOff, prediction = null, predictionDone = false)
            _state.value = EcgViewerState.Ready(view)
            val prediction = runCatching { classifier.classify(rec) }.getOrNull()
            _state.value = EcgViewerState.Ready(view.copy(prediction = prediction, predictionDone = true))
        }
    }

    fun zoomIn() {
        _secondsPerRow.value = ZOOM_STEPS.lastOrNull { it < _secondsPerRow.value } ?: _secondsPerRow.value
    }

    fun zoomOut() {
        _secondsPerRow.value = ZOOM_STEPS.firstOrNull { it > _secondsPerRow.value } ?: _secondsPerRow.value
    }

    companion object {
        const val ARG_ID = "id"
        const val DEFAULT_SECONDS = 5f
        val ZOOM_STEPS = listOf(2.5f, 5f, 10f)

        fun displaySignal(rec: EcgRecording): FloatArray {
            val raw = DoubleArray(rec.samples.size) { rec.samples[it].toDouble() }
            val filtered = if (rec.sampleHz == 300 ||
                rec.sampleHz == 500
            ) {
                Preprocess.bandpassEcg(raw, rec.sampleHz)
            } else {
                raw
            }
            return FloatArray(filtered.size) { filtered[it].toFloat() }
        }
    }
}
