package com.arythma.wear.ecg

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.arythma.wear.R

class EcgActivity : ComponentActivity() {
    private val viewModel: EcgViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state) {
                val busy = state is EcgUiState.Preparing || state is EcgUiState.Measuring
                if (busy) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            MaterialTheme {
                EcgScreen(state = state, onStart = viewModel::start, onDone = { finish() }, onRetry = viewModel::reset)
            }
        }
    }
}

@Composable
fun EcgScreen(state: EcgUiState, onStart: () -> Unit, onDone: () -> Unit, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (state is EcgUiState.Measuring) {
            CircularProgressIndicator(progress = state.progress, modifier = Modifier.fillMaxSize().padding(4.dp))
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                EcgUiState.Ready -> {
                    Message(R.string.ecg_instruction)
                    Action(R.string.ecg_start, onStart)
                }
                EcgUiState.Preparing -> Message(R.string.ecg_preparing)
                is EcgUiState.Measuring -> {
                    Message(
                        when {
                            state.inContact -> R.string.ecg_hold_still
                            state.restarted -> R.string.ecg_contact_lost
                            else -> R.string.ecg_touch_button
                        }
                    )
                    if (state.started) {
                        Text(
                            text = stringResource(R.string.ecg_seconds_left, ((1f - state.progress) * 30).toInt()),
                            style = MaterialTheme.typography.title2
                        )
                    }
                }
                EcgUiState.Saved -> {
                    Message(R.string.ecg_saved)
                    Action(R.string.ecg_done, onDone)
                }
                is EcgUiState.Failed -> {
                    Message(
                        when (state.reason) {
                            EcgUiState.Reason.NO_CONTACT -> R.string.ecg_failed_no_contact
                            EcgUiState.Reason.INTERRUPTED -> R.string.ecg_failed_interrupted
                            EcgUiState.Reason.SENSOR -> R.string.ecg_failed_sensor
                        }
                    )
                    Action(R.string.ecg_retry, onRetry)
                }
            }
        }
    }
}

@Composable
private fun Message(text: Int) {
    Text(text = stringResource(text), textAlign = TextAlign.Center, style = MaterialTheme.typography.body1)
}

@Composable
private fun Action(label: Int, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(stringResource(label)) },
        colors = ChipDefaults.primaryChipColors()
    )
}
