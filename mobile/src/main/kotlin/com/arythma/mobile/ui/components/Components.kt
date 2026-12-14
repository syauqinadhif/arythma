package com.arythma.mobile.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.data.db.EpisodeStatus
import com.arythma.mobile.ui.theme.LocalStatusColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            content()
        }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() }
    )
}

@StringRes
fun EpisodeStatus.labelRes(): Int = when (this) {
    EpisodeStatus.SUSPECTED -> R.string.status_suspected
    EpisodeStatus.CONFIRMED_AF -> R.string.status_af_pattern
    EpisodeStatus.NOT_AF -> R.string.status_no_af
    EpisodeStatus.INCONCLUSIVE -> R.string.status_inconclusive
}

@StringRes
fun EpisodeStatus.explanationRes(): Int = when (this) {
    EpisodeStatus.SUSPECTED -> R.string.status_suspected_explain
    EpisodeStatus.CONFIRMED_AF -> R.string.status_af_pattern_explain
    EpisodeStatus.NOT_AF -> R.string.status_no_af_explain
    EpisodeStatus.INCONCLUSIVE -> R.string.status_inconclusive_explain
}

@Composable
fun StatusChip(status: EpisodeStatus, modifier: Modifier = Modifier) {
    val c = LocalStatusColors.current
    val (bg, fg) = when (status) {
        EpisodeStatus.SUSPECTED -> c.suspected to c.onSuspected
        EpisodeStatus.CONFIRMED_AF -> c.afPattern to c.onAfPattern
        EpisodeStatus.NOT_AF -> c.noAf to c.onNoAf
        EpisodeStatus.INCONCLUSIVE -> c.neutral to c.onNeutral
    }
    Row(
        modifier = modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Dot(fg)
        Text(stringResource(status.labelRes()), color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(modifier.size(10.dp).background(color, CircleShape))
}

@Composable
fun ScreeningNote(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(R.string.screening_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

object Format {
    fun dateTime(epochMs: Long?): String =
        epochMs?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: "–"

    fun time(epochMs: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(epochMs))

    fun date(epochMs: Long): String = DateFormat.getDateInstance(DateFormat.FULL).format(Date(epochMs))

    fun duration(ms: Long): String {
        val totalMin = ms / 60_000
        val sec = (ms / 1000) % 60
        return when {
            totalMin >= 60 -> String.format(Locale.getDefault(), "%d j %d mnt", totalMin / 60, totalMin % 60)
            totalMin >= 1 -> String.format(Locale.getDefault(), "%d mnt %d dtk", totalMin, sec)
            else -> String.format(Locale.getDefault(), "%d dtk", sec)
        }
    }
}
