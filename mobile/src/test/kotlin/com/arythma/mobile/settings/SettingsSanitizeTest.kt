package com.arythma.mobile.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSanitizeTest {
    @Test
    fun clampsRangesAndKeepsKWithinN() {
        val s = SettingsRepository.sanitize(
            AppSettings(episodeK = 9, episodeN = 4, cooldownMin = 0, retentionDays = 500, intervalOnMin = 0)
        )
        assertEquals(4, s.episodeN)
        assertEquals(4, s.episodeK)
        assertEquals(5, s.cooldownMin)
        assertEquals(90, s.retentionDays)
        assertEquals(1, s.intervalOnMin)
    }

    @Test
    fun episodeConfigCarriesUserValues() {
        val c = AppSettings(episodeK = 2, episodeN = 4, cooldownMin = 45).episodeConfig(30_000L)
        assertEquals(2, c.k)
        assertEquals(4, c.n)
        assertEquals(45 * 60_000L, c.cooldownMs)
        assertEquals(30_000L, c.windowMs)
    }

    @Test
    fun trimsContacts() {
        val s = SettingsRepository.sanitize(AppSettings(doctor = Contact(" dr. A ", " 0812 ")))
        assertEquals(Contact("dr. A", "0812"), s.doctor)
    }
}
