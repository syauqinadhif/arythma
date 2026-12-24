package com.arythma.wear.debug

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.arythma.wear.R
import com.arythma.wear.recording.EngineState
import com.arythma.wear.sensor.ConnectionState
import com.arythma.wear.sensor.FailureReason
import com.arythma.wear.sensor.SensorError

@Composable
fun SensorDebugScreen(
    connection: ConnectionState,
    ui: SensorDebugUiState,
    recording: EngineState?,
    pendingCount: Int,
    recordingError: SensorError?,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    onResolve: () -> Unit,
    onToggle: () -> Unit,
    onToggleRecording: () -> Unit,
    onRecordEcg: () -> Unit,
    onAllowEcgPopup: (() -> Unit)? = null
) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxWidth(),
        state = rememberScalingLazyListState(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item { Centered(text = connectionLabel(connection), style = MaterialTheme.typography.title3) }

        if (connection is ConnectionState.Failed && connection.canResolve) {
            item { ActionChip(R.string.action_update_platform, onResolve) }
        }
        if (!permissionsGranted) {
            item { ActionChip(R.string.action_grant_permission, onRequestPermissions) }
        }
        if (connection is ConnectionState.Connected && permissionsGranted) {
            item {
                ActionChip(
                    if (recording != null) R.string.action_record_stop else R.string.action_record_start,
                    onToggleRecording
                )
            }
            item { ActionChip(R.string.action_record_ecg, onRecordEcg) }
            if (onAllowEcgPopup != null) {
                item { ActionChip(R.string.action_allow_ecg_popup, onAllowEcgPopup) }
            }
            if (recording == null) {
                item { ActionChip(if (ui.running) R.string.action_stop else R.string.action_start, onToggle) }
            }
        }
        item {
            Centered(text = stringResource(R.string.recording_state, recording?.name ?: "-", pendingCount))
        }
        (ui.error ?: recordingError)?.let { error ->
            item { Centered(text = stringResource(errorLabel(error)), color = true) }
        }

        item {
            Centered(
                text = stringResource(
                    R.string.row_ppg,
                    ui.ppg?.green?.toString() ?: "-",
                    ui.ppg?.status?.toString() ?: "-",
                    ui.ppgHz
                )
            )
        }
        item {
            Centered(
                text = stringResource(
                    R.string.row_acc,
                    ui.acc?.let { "${it.x}, ${it.y}, ${it.z}" } ?: "-",
                    ui.accHz
                )
            )
        }
        item {
            Centered(
                text = stringResource(
                    R.string.row_hr,
                    ui.hr?.bpm?.toString() ?: "-",
                    ui.hr?.status?.toString() ?: "-",
                    ui.hr?.ibiMs?.joinToString(",") ?: "-",
                    ui.hrHz
                )
            )
        }
    }
}

@Composable
private fun connectionLabel(connection: ConnectionState): String = when (connection) {
    ConnectionState.Disconnected -> stringResource(R.string.conn_disconnected)
    ConnectionState.Connecting -> stringResource(R.string.conn_connecting)
    is ConnectionState.Connected -> stringResource(
        R.string.conn_connected,
        connection.ppgSource?.name ?: "-"
    )
    is ConnectionState.Failed -> when (connection.reason) {
        FailureReason.PLATFORM_NOT_INSTALLED -> stringResource(R.string.conn_platform_missing)
        FailureReason.PLATFORM_OUTDATED -> stringResource(R.string.conn_platform_outdated)
        FailureReason.UNKNOWN -> stringResource(R.string.conn_failed)
    }
}

@StringRes
private fun errorLabel(error: SensorError): Int = when (error) {
    SensorError.PERMISSION -> R.string.err_permission
    SensorError.SDK_POLICY -> R.string.err_sdk_policy
    SensorError.TRACKER_UNSUPPORTED -> R.string.err_unsupported
    SensorError.TRACKER_UNAVAILABLE -> R.string.err_unavailable
}

@Composable
private fun ActionChip(@StringRes label: Int, onClick: () -> Unit) {
    Chip(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        label = { Text(stringResource(label)) },
        colors = ChipDefaults.primaryChipColors()
    )
}

@Composable
private fun Centered(
    text: String,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.body2,
    color: Boolean = false
) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = style,
        color = if (color) MaterialTheme.colors.error else MaterialTheme.colors.onBackground
    )
}
