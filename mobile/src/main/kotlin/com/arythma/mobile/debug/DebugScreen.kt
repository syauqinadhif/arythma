package com.arythma.mobile.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.data.db.EcgSummary
import com.arythma.mobile.data.db.SessionSummary
import com.arythma.mobile.transport.ReceivedStatus
import com.arythma.mobile.ui.theme.ArythmaTheme
import com.arythma.shared.protocol.ServiceState
import com.arythma.shared.protocol.WatchStatus
import java.text.DateFormat
import java.util.Date

@Composable
fun DebugScreen(
    state: DebugUiState,
    onStartContinuous: () -> Unit,
    onStartInterval: () -> Unit,
    onStop: () -> Unit,
    onRequestEcg: () -> Unit,
    onExport: (String) -> Unit,
    onResearchChange: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    replay: ReplayUiState = ReplayUiState(),
    onPlayReplay: (String) -> Unit = {},
    onRefreshReplay: () -> Unit = {},
    onClearReplay: () -> Unit = {}
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
    ) {
        item {
            Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodySmall)
        }
        item { WatchStatusCard(state.status) }
        item {
            Controls(state.busy, onStartContinuous, onStartInterval, onStop, onRequestEcg)
        }
        state.message?.let { item { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) } }
        item { ReplayCard(replay, state.busy, onPlayReplay, onRefreshReplay, onClearReplay) }
        item { Text(stringResource(R.string.sessions_title), style = MaterialTheme.typography.titleMedium) }
        if (state.sessions.isEmpty()) item { Text(stringResource(R.string.empty)) }
        items(state.sessions, key = { it.id }) { session ->
            SessionCard(session, state.busy, onExport, onResearchChange)
        }
        item { Text(stringResource(R.string.ecg_title), style = MaterialTheme.typography.titleMedium) }
        if (state.ecgs.isEmpty()) item { Text(stringResource(R.string.empty)) }
        items(state.ecgs, key = { it.id }) { EcgRow(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplayCard(
    replay: ReplayUiState,
    busy: Boolean,
    onPlay: (String) -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit
) {
    val running = replay.progress?.let { it.done < it.total && !it.failed } == true
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.replay_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.replay_note), style = MaterialTheme.typography.bodySmall)
            if (replay.entries.isEmpty()) Text(stringResource(R.string.replay_empty))
            replay.entries.forEach { entry ->
                Button(onClick = { onPlay(entry.name) }, enabled = !running && !busy) {
                    Text(stringResource(R.string.replay_play, entry.name))
                }
                Text(entry.file.source, style = MaterialTheme.typography.bodySmall)
            }
            replay.progress?.let { p ->
                val text = if (p.failed) {
                    stringResource(R.string.replay_failed, p.name)
                } else {
                    stringResource(R.string.replay_progress, p.name, p.done, p.total)
                }
                Text(text, color = if (p.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !running) {
                    Text(stringResource(R.string.replay_refresh))
                }
                OutlinedButton(onClick = onClear, enabled = !running && !busy) {
                    Text(stringResource(R.string.replay_clear))
                }
            }
        }
    }
}

@Composable
private fun WatchStatusCard(received: ReceivedStatus?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.watch_title), style = MaterialTheme.typography.titleMedium)
            if (received == null) {
                Text(stringResource(R.string.watch_no_status))
            } else {
                val s = received.status
                Text(stringResource(R.string.watch_state, s.serviceState.name, s.batteryPercent))
                Text(stringResource(R.string.watch_pending, s.pendingBatches))
                s.sdkError?.let {
                    Text(stringResource(R.string.watch_error, it), color = MaterialTheme.colorScheme.error)
                }
                Text(stringResource(R.string.watch_updated, formatTime(received.receivedAtEpochMs)))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Controls(
    busy: Boolean,
    onStartContinuous: () -> Unit,
    onStartInterval: () -> Unit,
    onStop: () -> Unit,
    onRequestEcg: () -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStartContinuous, enabled = !busy) { Text(stringResource(R.string.start_continuous)) }
        Button(onClick = onStartInterval, enabled = !busy) { Text(stringResource(R.string.start_interval)) }
        OutlinedButton(onClick = onStop, enabled = !busy) { Text(stringResource(R.string.stop)) }
        OutlinedButton(onClick = onRequestEcg, enabled = !busy) { Text(stringResource(R.string.request_ecg)) }
    }
}

@Composable
private fun SessionCard(
    session: SessionSummary,
    busy: Boolean,
    onExport: (String) -> Unit,
    onResearchChange: (String, Boolean) -> Unit
) {
    val missing = session.maxSeq?.let { it + 1 - session.batchCount } ?: 0L
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(session.id.take(8), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(
                    R.string.session_range,
                    formatTime(session.firstBatchEpochMs),
                    formatTime(session.lastBatchEpochMs)
                )
            )
            Text(stringResource(R.string.session_batches, session.batchCount, missing))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = session.research, onCheckedChange = { onResearchChange(session.id, it) })
                Text(stringResource(R.string.session_research), modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { onExport(session.id) }, enabled = !busy && session.batchCount > 0) {
                    Text(stringResource(R.string.export))
                }
            }
        }
    }
}

@Composable
private fun EcgRow(ecg: EcgSummary) {
    Text(
        stringResource(
            R.string.ecg_row,
            formatTime(ecg.startEpochMs),
            ecg.sampleCount,
            ecg.sampleHz,
            (ecg.leadOffFraction * 100).toInt()
        )
    )
}

private fun formatTime(epochMs: Long?): String =
    epochMs?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(it)) } ?: "-"

@Preview(showBackground = true)
@Composable
private fun DebugScreenPreview() {
    ArythmaTheme {
        DebugScreen(
            state = DebugUiState(
                status = ReceivedStatus(WatchStatus(0L, 80, ServiceState.MONITORING, 3), 0L),
                sessions = listOf(SessionSummary("a1b2c3d4e5", 0L, false, 118, 0L, 3_540_000L, 0L, 119L)),
                ecgs = listOf(EcgSummary("e1", 0L, 500, 15_000, 0.02f))
            ),
            onStartContinuous = {},
            onStartInterval = {},
            onStop = {},
            onRequestEcg = {},
            onExport = {},
            onResearchChange = { _, _ -> }
        )
    }
}
