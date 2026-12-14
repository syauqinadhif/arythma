package com.arythma.mobile.settings

import com.arythma.mobile.data.RetentionPolicy
import com.arythma.mobile.inference.EpisodeConfig
import com.arythma.shared.protocol.MonitoringScheme

data class Contact(val name: String = "", val phone: String = "") {
    val isSet: Boolean get() = phone.isNotBlank()
}

data class AppSettings(
    val onboardingDone: Boolean = false,
    val scheme: MonitoringScheme = MonitoringScheme.CONTINUOUS,
    val intervalOnMin: Int = 2,
    val intervalOffMin: Int = 8,
    val episodeK: Int = 3,
    val episodeN: Int = 5,
    val cooldownMin: Int = 30,
    val retentionDays: Int = RetentionPolicy.DEFAULT_RAW_DAYS,
    val researcherMode: Boolean = false,
    val doctor: Contact = Contact(),
    val family: Contact = Contact()
) {
    fun episodeConfig(windowMs: Long): EpisodeConfig =
        EpisodeConfig(k = episodeK, n = episodeN, cooldownMs = cooldownMin * 60_000L, windowMs = windowMs)

    companion object {
        val INTERVAL_ON_RANGE = 1..30
        val INTERVAL_OFF_RANGE = 1..120
        val N_RANGE = 1..10
        val COOLDOWN_RANGE = 5..240
        val RETENTION_RANGE = 1..90
    }
}
