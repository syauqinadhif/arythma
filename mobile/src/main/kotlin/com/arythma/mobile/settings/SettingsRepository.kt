package com.arythma.mobile.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.arythma.shared.protocol.MonitoringScheme
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.settingsStore

    val settings: Flow<AppSettings> = store.data.map(::read)

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs -> write(prefs, sanitize(transform(read(prefs)))) }
    }

    private fun read(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            onboardingDone = p[ONBOARDED] ?: d.onboardingDone,
            scheme = p[SCHEME]?.let { runCatching { MonitoringScheme.valueOf(it) }.getOrNull() } ?: d.scheme,
            intervalOnMin = p[INTERVAL_ON] ?: d.intervalOnMin,
            intervalOffMin = p[INTERVAL_OFF] ?: d.intervalOffMin,
            episodeK = p[EPISODE_K] ?: d.episodeK,
            episodeN = p[EPISODE_N] ?: d.episodeN,
            cooldownMin = p[COOLDOWN] ?: d.cooldownMin,
            retentionDays = p[RETENTION] ?: d.retentionDays,
            researcherMode = p[RESEARCHER] ?: d.researcherMode,
            doctor = Contact(p[DOCTOR_NAME] ?: "", p[DOCTOR_PHONE] ?: ""),
            family = Contact(p[FAMILY_NAME] ?: "", p[FAMILY_PHONE] ?: "")
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: AppSettings) {
        p[ONBOARDED] = s.onboardingDone
        p[SCHEME] = s.scheme.name
        p[INTERVAL_ON] = s.intervalOnMin
        p[INTERVAL_OFF] = s.intervalOffMin
        p[EPISODE_K] = s.episodeK
        p[EPISODE_N] = s.episodeN
        p[COOLDOWN] = s.cooldownMin
        p[RETENTION] = s.retentionDays
        p[RESEARCHER] = s.researcherMode
        p[DOCTOR_NAME] = s.doctor.name
        p[DOCTOR_PHONE] = s.doctor.phone
        p[FAMILY_NAME] = s.family.name
        p[FAMILY_PHONE] = s.family.phone
    }

    companion object {
        private val ONBOARDED = booleanPreferencesKey("onboarding_done")
        private val SCHEME = stringPreferencesKey("scheme")
        private val INTERVAL_ON = intPreferencesKey("interval_on_min")
        private val INTERVAL_OFF = intPreferencesKey("interval_off_min")
        private val EPISODE_K = intPreferencesKey("episode_k")
        private val EPISODE_N = intPreferencesKey("episode_n")
        private val COOLDOWN = intPreferencesKey("cooldown_min")
        private val RETENTION = intPreferencesKey("retention_days")
        private val RESEARCHER = booleanPreferencesKey("researcher_mode")
        private val DOCTOR_NAME = stringPreferencesKey("doctor_name")
        private val DOCTOR_PHONE = stringPreferencesKey("doctor_phone")
        private val FAMILY_NAME = stringPreferencesKey("family_name")
        private val FAMILY_PHONE = stringPreferencesKey("family_phone")

        /** Clamps every number into its allowed range and keeps k ≤ n. */
        fun sanitize(s: AppSettings): AppSettings {
            val n = s.episodeN.coerceIn(AppSettings.N_RANGE)
            return s.copy(
                intervalOnMin = s.intervalOnMin.coerceIn(AppSettings.INTERVAL_ON_RANGE),
                intervalOffMin = s.intervalOffMin.coerceIn(AppSettings.INTERVAL_OFF_RANGE),
                episodeN = n,
                episodeK = s.episodeK.coerceIn(1, n),
                cooldownMin = s.cooldownMin.coerceIn(AppSettings.COOLDOWN_RANGE),
                retentionDays = s.retentionDays.coerceIn(AppSettings.RETENTION_RANGE),
                doctor = s.doctor.copy(name = s.doctor.name.trim(), phone = s.doctor.phone.trim()),
                family = s.family.copy(name = s.family.name.trim(), phone = s.family.phone.trim())
            )
        }
    }
}
