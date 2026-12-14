package com.arythma.mobile.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.data.db.EpisodeEntity
import com.arythma.mobile.data.db.EpisodeStatus
import com.arythma.mobile.inference.EcgClass
import com.arythma.mobile.ui.components.Format
import com.arythma.mobile.ui.components.ScreenTitle
import com.arythma.mobile.ui.components.ScreeningNote
import com.arythma.mobile.ui.components.SectionCard
import com.arythma.mobile.ui.components.StatusChip
import com.arythma.mobile.ui.components.explanationRes
import com.arythma.mobile.ui.ecg.labelRes
import com.arythma.mobile.ui.theme.ArythmaTheme
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(episodes: List<EpisodeEntity>?, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.history_title)) }
        when {
            episodes == null -> Unit
            episodes.isEmpty() -> item {
                Text(stringResource(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> items(episodes, key = { it.id }) { e ->
                SectionCard(modifier = Modifier.clickable { onOpen(e.id) }) {
                    StatusChip(e.status)
                    Text(Format.dateTime(e.startEpochMs), style = MaterialTheme.typography.titleSmall)
                    Text(
                        Format.duration(e.endEpochMs - e.startEpochMs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { ScreeningNote() }
    }
}

@Composable
fun EpisodeDetailScreen(state: EpisodeDetailState, onOpenEcg: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.episode_title)) }
        when (state) {
            EpisodeDetailState.Loading -> Unit
            EpisodeDetailState.NotFound -> item { Text(stringResource(R.string.ecg_not_found)) }
            is EpisodeDetailState.Ready -> {
                val e = state.episode
                item {
                    SectionCard {
                        StatusChip(e.status)
                        Text(stringResource(e.status.explanationRes()), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item {
                    SectionCard {
                        Field(stringResource(R.string.episode_time), Format.dateTime(e.startEpochMs))
                        Field(stringResource(R.string.episode_duration), Format.duration(e.endEpochMs - e.startEpochMs))
                        Field(
                            stringResource(R.string.episode_activity),
                            e.activityContext ?: stringResource(R.string.episode_activity_unknown)
                        )
                    }
                }
                item {
                    SectionCard(title = stringResource(R.string.episode_ecg)) {
                        val ecgId = e.ecgRecordingId
                        if (ecgId == null) {
                            Text(
                                stringResource(R.string.episode_ecg_none),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            e.ecgLabel?.let { label ->
                                runCatching { EcgClass.valueOf(label) }.getOrNull()?.let {
                                    Text(stringResource(it.labelRes()), style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            e.ecgProbability?.let {
                                Text(stringResource(R.string.episode_ecg_confidence, (it * 100).roundToInt()))
                            }
                            Button(onClick = {
                                onOpenEcg(ecgId)
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                Text(stringResource(R.string.episode_open_ecg))
                            }
                        }
                    }
                }
            }
        }
        item { ScreeningNote() }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun HistoryPreview() {
    ArythmaTheme {
        HistoryScreen(
            episodes = listOf(
                EpisodeEntity(2, "s", 7_200_000L, 7_500_000L, EpisodeStatus.CONFIRMED_AF, "e1", "AF", 0.93f),
                EpisodeEntity(1, "s", 0L, 150_000L, EpisodeStatus.INCONCLUSIVE)
            ),
            onOpen = {}
        )
    }
}
