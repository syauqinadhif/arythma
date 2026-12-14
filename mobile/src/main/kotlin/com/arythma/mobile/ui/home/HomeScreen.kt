package com.arythma.mobile.ui.home

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.arythma.mobile.R
import com.arythma.mobile.data.db.EpisodeEntity
import com.arythma.mobile.data.db.EpisodeStatus
import com.arythma.mobile.data.db.WindowStats
import com.arythma.mobile.settings.AppSettings
import com.arythma.mobile.settings.Contact
import com.arythma.mobile.transport.ReceivedStatus
import com.arythma.mobile.ui.components.Dot
import com.arythma.mobile.ui.components.Format
import com.arythma.mobile.ui.components.ScreenTitle
import com.arythma.mobile.ui.components.ScreeningNote
import com.arythma.mobile.ui.components.SectionCard
import com.arythma.mobile.ui.components.StatusChip
import com.arythma.mobile.ui.components.explanationRes
import com.arythma.mobile.ui.theme.ArythmaTheme
import com.arythma.mobile.ui.theme.LocalStatusColors
import com.arythma.shared.protocol.MonitoringScheme
import com.arythma.shared.protocol.ServiceState
import com.arythma.shared.protocol.WatchStatus
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: HomeState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestEcg: () -> Unit,
    onOpenEpisode: (Long) -> Unit,
    modifier: Modifier = Modifier,
    nowEpochMs: Long = System.currentTimeMillis()
) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                ScreenTitle(stringResource(R.string.home_greeting))
                Text(Format.date(nowEpochMs), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { WatchCard(state.status, nowEpochMs) }
        item { Controls(state, onStart, onStop, onRequestEcg) }
        state.message?.let { msg ->
            item {
                Text(stringResource(msg), color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { })
            }
        }
        item { TodayCard(state.today) }
        item { LatestEpisodeCard(state.latest, onOpenEpisode) }
        if (state.settings.doctor.isSet || state.settings.family.isSet) {
            item { ContactsCard(state.settings.doctor, state.settings.family) }
        }
        item { ScreeningNote(Modifier.padding(vertical = 8.dp)) }
    }
}

@Composable
private fun WatchCard(received: ReceivedStatus?, nowEpochMs: Long) {
    val status = LocalStatusColors.current
    SectionCard(title = stringResource(R.string.watch_title)) {
        if (received == null) {
            Text(stringResource(R.string.watch_no_status), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        val s = received.status
        val (label, dot) = when (s.serviceState) {
            ServiceState.MONITORING -> R.string.watch_state_monitoring to status.onNoAf
            ServiceState.RECORDING_ECG -> R.string.watch_state_ecg to MaterialTheme.colorScheme.primary
            ServiceState.ERROR -> R.string.watch_state_error to MaterialTheme.colorScheme.error
            ServiceState.IDLE -> R.string.watch_state_idle to MaterialTheme.colorScheme.outline
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dot(dot)
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        }
        Text(stringResource(R.string.watch_battery, s.batteryPercent))
        if (s.pendingBatches > 0) Text(stringResource(R.string.watch_pending, s.pendingBatches))
        s.sdkError?.let { Text(stringResource(R.string.watch_error, it), color = MaterialTheme.colorScheme.error) }
        Text(
            stringResource(R.string.watch_updated, Format.time(received.receivedAtEpochMs)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (nowEpochMs - received.receivedAtEpochMs > STALE_MS) {
            Text(
                stringResource(R.string.watch_stale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun Controls(state: HomeState, onStart: () -> Unit, onStop: () -> Unit, onRequestEcg: () -> Unit) {
    val monitoring = state.status?.status?.serviceState == ServiceState.MONITORING
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (monitoring) {
            OutlinedButton(
                onClick = onStop,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.stop_monitoring))
            }
        } else {
            Button(onClick = onStart, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(stringResource(R.string.start_monitoring), modifier = Modifier.padding(start = 8.dp))
            }
        }
        FilledTonalButton(
            onClick = onRequestEcg,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Icon(Icons.Filled.Favorite, contentDescription = null)
            Text(stringResource(R.string.request_ecg), modifier = Modifier.padding(start = 8.dp))
        }
        val s = state.settings
        Text(
            if (s.scheme == MonitoringScheme.CONTINUOUS) {
                stringResource(R.string.scheme_continuous_label)
            } else {
                stringResource(R.string.scheme_interval_label, s.intervalOnMin, s.intervalOffMin)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TodayCard(today: WindowStats) {
    val status = LocalStatusColors.current
    SectionCard(title = stringResource(R.string.today_title)) {
        if (today.total == 0) {
            Text(stringResource(R.string.today_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                today.total.toString(),
                stringResource(R.string.today_windows),
                MaterialTheme.colorScheme.surfaceContainerHigh,
                Modifier.weight(1f)
            )
            StatTile(today.clean.toString(), stringResource(R.string.today_clean), status.noAf, Modifier.weight(1f))
            StatTile(
                today.irregular.toString(),
                stringResource(R.string.today_irregular),
                status.suspected,
                Modifier.weight(1f)
            )
        }
        if (today.clean > 0) {
            Text(stringResource(R.string.today_share, (100f * today.irregular / today.clean).roundToInt()))
        } else {
            Text(
                stringResource(R.string.today_not_scored),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, container: Color, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier, container = container) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LatestEpisodeCard(episode: EpisodeEntity?, onOpen: (Long) -> Unit) {
    SectionCard(
        title = stringResource(R.string.latest_episode),
        modifier = if (episode != null) Modifier.clickable { onOpen(episode.id) } else Modifier
    ) {
        if (episode == null) {
            Text(stringResource(R.string.no_episode), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        StatusChip(episode.status)
        Text(Format.dateTime(episode.startEpochMs), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(episode.status.explanationRes()))
    }
}

@Composable
private fun ContactsCard(doctor: Contact, family: Contact) {
    val context = LocalContext.current
    SectionCard {
        listOf(doctor to R.string.doctor_default, family to R.string.settings_family).filter {
            it.first.isSet
        }.forEach { (c, fallback) ->
            OutlinedButton(
                onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:${c.phone}".toUri())) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Filled.Call, contentDescription = null)
                Text(
                    stringResource(R.string.call_doctor, c.name.ifBlank { stringResource(fallback) }),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

private const val STALE_MS = 15 * 60_000L

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun HomePreview() {
    ArythmaTheme {
        HomeScreen(
            state = HomeState(
                status = ReceivedStatus(WatchStatus(0L, 76, ServiceState.MONITORING, 2), 0L),
                today = WindowStats(240, 180, 9),
                latest = EpisodeEntity(1, "s", 0L, 300_000L, EpisodeStatus.SUSPECTED),
                settings = AppSettings(doctor = Contact("dr. Sari", "0812"))
            ),
            onStart = {},
            onStop = {},
            onRequestEcg = {},
            onOpenEpisode = {},
            nowEpochMs = 60_000L
        )
    }
}
