package com.arythma.mobile.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.data.db.EcgSummary
import com.arythma.mobile.inference.EcgPrediction
import com.arythma.mobile.ui.components.Format
import com.arythma.mobile.ui.components.ScreenTitle
import com.arythma.mobile.ui.components.ScreeningNote
import com.arythma.mobile.ui.components.SectionCard
import com.arythma.shared.protocol.LeadOff
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun EcgListScreen(recordings: List<EcgSummary>?, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.ecg_list_title)) }
        when {
            recordings == null -> Unit
            recordings.isEmpty() -> item {
                Text(stringResource(R.string.ecg_list_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> items(recordings, key = { it.id }) { r ->
                SectionCard(modifier = Modifier.clickable { onOpen(r.id) }) {
                    Text(Format.dateTime(r.startEpochMs), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(
                            R.string.ecg_row_detail,
                            r.sampleCount / maxOf(1, r.sampleHz),
                            (
                                r.leadOffFraction *
                                    100
                                ).roundToInt()
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun EcgViewerScreen(
    state: EcgViewerState,
    secondsPerRow: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        EcgViewerState.Loading -> Centered(modifier) {
            CircularProgressIndicator()
            Text(stringResource(R.string.ecg_loading), modifier = Modifier.padding(top = 12.dp))
        }
        EcgViewerState.NotFound -> Centered(modifier) { Text(stringResource(R.string.ecg_not_found)) }
        is EcgViewerState.Ready -> Viewer(state.view, secondsPerRow, onZoomIn, onZoomOut, modifier)
    }
}

@Composable
private fun Viewer(
    view: EcgView,
    secondsPerRow: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier
) {
    val rec = view.recording
    val perRow = (secondsPerRow * rec.sampleHz).roundToInt()
    val rows = ceil(view.displayMv.size / perRow.toFloat()).toInt()
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.ecg_viewer_title, Format.dateTime(rec.startEpochMs))) }
        item { PredictionCard(view) }
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onZoomIn, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.ecg_zoom_in))
                }
                OutlinedButton(onClick = onZoomOut, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.ecg_zoom_out))
                }
            }
        }
        item {
            Text(
                stringResource(R.string.ecg_paper_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(rows, key = { "${secondsPerRow}_$it" }) { row ->
            val startSec = row * secondsPerRow
            Column {
                Text(
                    stringResource(R.string.ecg_time_s, startSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EcgRow(
                    samplesMv = view.displayMv,
                    leadOff = LeadOff.effective(rec.leadOffFlags),
                    sampleHz = rec.sampleHz,
                    start = row * perRow,
                    count = perRow,
                    secondsPerRow = secondsPerRow,
                    description = stringResource(R.string.ecg_row_description, startSec, startSec + secondsPerRow)
                )
            }
        }
        item { ScreeningNote(Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun PredictionCard(view: EcgView) {
    SectionCard(title = stringResource(R.string.ecg_result)) {
        val p: EcgPrediction? = view.prediction
        when {
            !view.predictionDone -> CircularProgressIndicator()
            p == null -> Text(
                stringResource(R.string.ecg_result_unavailable),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> {
                Text(stringResource(p.ecgClass.labelRes()), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.episode_ecg_confidence, (p.probability * 100).roundToInt()))
            }
        }
        if (view.leadOffPercent >= LEAD_OFF_WARN_PERCENT) {
            Text(
                stringResource(R.string.ecg_lead_off_warning, view.leadOffPercent),
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun Centered(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

private const val LEAD_OFF_WARN_PERCENT = 5
