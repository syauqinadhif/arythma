package com.arythma.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arythma.mobile.R
import com.arythma.mobile.settings.AppSettings
import com.arythma.mobile.settings.Contact
import com.arythma.mobile.ui.components.ScreenTitle
import com.arythma.mobile.ui.components.SectionCard
import com.arythma.mobile.ui.theme.ArythmaTheme
import com.arythma.shared.protocol.MonitoringScheme

@Composable
fun SettingsScreen(
    settings: AppSettings?,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRereadIntro: () -> Unit,
    onOpenDebug: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (settings == null) return
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.settings_title)) }
        item { MonitoringCard(settings, onUpdate) }
        item { ContactsCard(settings, onUpdate) }
        item {
            SectionCard(title = stringResource(R.string.settings_data)) {
                Stepper(
                    label = stringResource(R.string.settings_retention, settings.retentionDays),
                    value = settings.retentionDays,
                    range = AppSettings.RETENTION_RANGE,
                    onChange = { v -> onUpdate { it.copy(retentionDays = v) } }
                )
                Note(stringResource(R.string.settings_retention_note))
            }
        }
        item { ResearcherCard(settings, onUpdate, onOpenDebug) }
        item {
            SectionCard(title = stringResource(R.string.settings_about)) {
                OutlinedButton(onClick = onRereadIntro, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.settings_reread_disclaimer))
                }
            }
        }
    }
}

@Composable
private fun MonitoringCard(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard(title = stringResource(R.string.settings_monitoring)) {
        Column(Modifier.selectableGroup()) {
            SchemeOption(R.string.settings_scheme_continuous, settings.scheme == MonitoringScheme.CONTINUOUS) {
                onUpdate { it.copy(scheme = MonitoringScheme.CONTINUOUS) }
            }
            SchemeOption(R.string.settings_scheme_interval, settings.scheme == MonitoringScheme.INTERVAL) {
                onUpdate { it.copy(scheme = MonitoringScheme.INTERVAL) }
            }
        }
        if (settings.scheme == MonitoringScheme.INTERVAL) {
            Stepper(
                label = stringResource(R.string.settings_interval_on, settings.intervalOnMin),
                value = settings.intervalOnMin,
                range = AppSettings.INTERVAL_ON_RANGE,
                onChange = { v -> onUpdate { it.copy(intervalOnMin = v) } }
            )
            Stepper(
                label = stringResource(R.string.settings_interval_off, settings.intervalOffMin),
                value = settings.intervalOffMin,
                range = AppSettings.INTERVAL_OFF_RANGE,
                onChange = { v -> onUpdate { it.copy(intervalOffMin = v) } }
            )
        }
        Note(stringResource(R.string.settings_scheme_note))
    }
}

@Composable
private fun SchemeOption(label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ContactsCard(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    var doctorName by rememberSaveable(settings.doctor) { mutableStateOf(settings.doctor.name) }
    var doctorPhone by rememberSaveable(settings.doctor) { mutableStateOf(settings.doctor.phone) }
    var familyName by rememberSaveable(settings.family) { mutableStateOf(settings.family.name) }
    var familyPhone by rememberSaveable(settings.family) { mutableStateOf(settings.family.phone) }
    val doctor = Contact(doctorName.trim(), doctorPhone.trim())
    val family = Contact(familyName.trim(), familyPhone.trim())
    val dirty = doctor != settings.doctor || family != settings.family
    SectionCard(title = stringResource(R.string.settings_contacts)) {
        Note(stringResource(R.string.settings_contacts_note))
        ContactFields(stringResource(R.string.settings_doctor), doctorName, { doctorName = it }, doctorPhone, {
            doctorPhone =
                it
        })
        ContactFields(stringResource(R.string.settings_family), familyName, { familyName = it }, familyPhone, {
            familyPhone =
                it
        })
        Button(
            onClick = { onUpdate { it.copy(doctor = doctor, family = family) } },
            enabled = dirty,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(stringResource(if (dirty) R.string.settings_save else R.string.settings_saved))
        }
    }
}

@Composable
private fun ContactFields(
    title: String,
    name: String,
    onName: (String) -> Unit,
    phone: String,
    onPhone: (String) -> Unit
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text(stringResource(R.string.settings_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = phone,
        onValueChange = { v -> onPhone(v.filter { it.isDigit() || it in "+ -" }) },
        label = { Text(stringResource(R.string.settings_phone)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ResearcherCard(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDebug: () -> Unit
) {
    SectionCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(
                value = settings.researcherMode,
                role = Role.Switch,
                onValueChange = { on -> onUpdate { it.copy(researcherMode = on) } }
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_researcher), style = MaterialTheme.typography.titleMedium)
                Note(stringResource(R.string.settings_researcher_note))
            }
            Switch(checked = settings.researcherMode, onCheckedChange = null)
        }
        if (settings.researcherMode) {
            Text(stringResource(R.string.settings_rule), style = MaterialTheme.typography.titleSmall)
            Note(stringResource(R.string.settings_k_of_n, settings.episodeK, settings.episodeN))
            Stepper(
                label = stringResource(R.string.settings_k, settings.episodeK),
                value = settings.episodeK,
                range = 1..settings.episodeN,
                onChange = { v -> onUpdate { it.copy(episodeK = v) } }
            )
            Stepper(
                label = stringResource(R.string.settings_n, settings.episodeN),
                value = settings.episodeN,
                range = AppSettings.N_RANGE,
                onChange = { v -> onUpdate { it.copy(episodeN = v, episodeK = minOf(it.episodeK, v)) } }
            )
            Stepper(
                label = stringResource(R.string.settings_cooldown, settings.cooldownMin),
                value = settings.cooldownMin,
                range = AppSettings.COOLDOWN_RANGE,
                step = 5,
                onChange = { v -> onUpdate { it.copy(cooldownMin = v) } }
            )
            OutlinedButton(onClick = onOpenDebug, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.settings_debug))
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, step: Int = 1) {
    val less = stringResource(R.string.stepper_less)
    val more = stringResource(R.string.stepper_more)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalIconButton(
            onClick = { onChange((value - step).coerceIn(range)) },
            enabled = value > range.first,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "$less: $label" }
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        FilledTonalIconButton(
            onClick = { onChange((value + step).coerceIn(range)) },
            enabled = value < range.last,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "$more: $label" }
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun SettingsPreview() {
    ArythmaTheme {
        SettingsScreen(
            settings = AppSettings(scheme = MonitoringScheme.INTERVAL, researcherMode = true),
            onUpdate = {},
            onRereadIntro = {},
            onOpenDebug = {}
        )
    }
}
