package com.arythma.mobile.notify

import com.arythma.mobile.R
import com.arythma.mobile.inference.EcgClass
import com.arythma.mobile.transport.CommandResult
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertTest {
    @Test
    fun requestOpensTheEpisodeAndSaysWhenTheWatchWasNotReached() {
        val sent = Alert.ecgRequested(7, CommandResult.SENT)
        assertEquals("episode/7", sent.route)
        assertEquals(R.string.alert_request_body, sent.body)
        assertEquals(R.string.alert_request_body_no_watch, Alert.ecgRequested(7, CommandResult.NO_WATCH).body)
        assertEquals(R.string.alert_request_body_no_watch, Alert.ecgRequested(7, CommandResult.FAILED).body)
    }

    @Test
    fun missingEcgReplacesTheRequestForTheSameEpisode() {
        assertEquals(Alert.ecgRequested(7, CommandResult.SENT).tag, Alert.ecgMissing(7).tag)
    }

    @Test
    fun everyEcgClassHasItsOwnTitleAndOpensTheRecording() {
        val alerts = EcgClass.entries.map { Alert.ecgResult("r1", it) }
        assertEquals(EcgClass.entries.size, alerts.map { it.title }.toSet().size)
        alerts.forEach { assertEquals("ecg/r1", it.route) }
        assertEquals(R.string.alert_result_doctor_body, Alert.ecgResult("r1", EcgClass.AF).body)
    }
}
