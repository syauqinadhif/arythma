package com.arythma.mobile.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.ui.components.ScreenTitle
import com.arythma.mobile.ui.components.SectionCard
import com.arythma.mobile.ui.theme.ArythmaTheme

/** First-run flow; with [readOnly] it is the "read again" page from Settings and needs no consent tick. */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var agreed by rememberSaveable { mutableStateOf(readOnly) }
    val last = 2
    Column(
        modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LinearProgressIndicator(progress = { (step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (step) {
                0 -> Welcome()
                1 -> HowItWorks()
                else -> Disclaimer(agreed, readOnly) { agreed = it }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { if (step < last) step++ else onDone() },
                enabled = step < last || agreed,
                modifier = Modifier.heightIn(min = 56.dp)
            ) {
                Text(stringResource(if (step < last) R.string.onb_next else R.string.onb_start))
            }
        }
    }
}

@Composable
private fun Welcome() {
    Icon(
        Icons.Filled.Favorite,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp).heightIn(min = 64.dp)
    )
    ScreenTitle(stringResource(R.string.onb_welcome_title))
    Text(stringResource(R.string.onb_welcome_body), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun HowItWorks() {
    ScreenTitle(stringResource(R.string.onb_how_title))
    listOf(R.string.onb_how_1, R.string.onb_how_2, R.string.onb_how_3, R.string.onb_how_4).forEachIndexed { i, res ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(res), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Disclaimer(agreed: Boolean, readOnly: Boolean, onAgree: (Boolean) -> Unit) {
    ScreenTitle(stringResource(R.string.onb_disclaimer_title))
    Text(stringResource(R.string.onb_disclaimer_body), style = MaterialTheme.typography.bodyLarge)
    SectionCard(container = MaterialTheme.colorScheme.errorContainer) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                stringResource(R.string.onb_emergency),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
    if (!readOnly) {
        Row(
            Modifier.fillMaxWidth().toggleable(value = agreed, role = Role.Checkbox, onValueChange = onAgree)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = agreed, onCheckedChange = null)
            Text(
                stringResource(R.string.onb_agree),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun OnboardingPreview() {
    ArythmaTheme { OnboardingScreen(onDone = {}) }
}
