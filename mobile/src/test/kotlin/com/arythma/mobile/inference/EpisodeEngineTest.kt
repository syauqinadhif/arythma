package com.arythma.mobile.inference

import com.arythma.mobile.data.db.EpisodeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeEngineTest {
    private val windowMs = 25_000L
    private val minute = 60_000L

    private fun EpisodeEngine.feed(startMs: Long, pattern: String): List<EpisodeAction> =
        pattern.flatMapIndexed { i, c ->
            val t = startMs + i * windowMs
            when (c) {
                'A' -> onWindow(WindowObservation(t, clean = true, afPositive = true))
                'n' -> onWindow(WindowObservation(t, clean = true, afPositive = false))
                'x' -> onWindow(WindowObservation(t, clean = false, afPositive = true))
                else -> error("bad pattern $c")
            }
        }

    private fun List<EpisodeAction>.requests() = filterIsInstance<EpisodeAction.RequestEcg>()

    @Test
    fun recurrentAfTriggersOneRequest() {
        val engine = EpisodeEngine()
        val actions = engine.feed(0, "nAnAA")
        assertEquals(1, actions.requests().size)
        val opened = actions.filterIsInstance<EpisodeAction.Opened>().single().episode
        assertEquals(EpisodeStatus.SUSPECTED, opened.status)
        assertEquals(windowMs, opened.startEpochMs)
        assertEquals(5 * windowMs, opened.endEpochMs)
    }

    @Test
    fun twoOfFiveDoesNotTrigger() {
        assertTrue(EpisodeEngine().feed(0, "AnnAnnAnn").requests().isEmpty())
    }

    @Test
    fun noisyWindowsAreIgnored() {
        val engine = EpisodeEngine()
        assertTrue(engine.feed(0, "AxxxxxA").requests().isEmpty())
        assertEquals(1, engine.feed(7 * windowMs, "A").requests().size)
    }

    @Test
    fun staleWindowsDoNotCount() {
        val engine = EpisodeEngine()
        engine.feed(0, "AA")
        assertTrue(engine.feed(20 * minute, "A").requests().isEmpty())
        assertEquals(1, engine.feed(21 * minute, "AA").requests().size)
    }

    @Test
    fun ecgResultSettlesEpisode() {
        for ((cls, status) in listOf(
            EcgClass.AF to EpisodeStatus.CONFIRMED_AF,
            EcgClass.NORMAL to EpisodeStatus.NOT_AF,
            EcgClass.OTHER to EpisodeStatus.NOT_AF
        )) {
            val engine = EpisodeEngine()
            engine.feed(0, "AAA")
            val settled = engine.onEcg("e1", 3 * minute, cls, 0.9f).single() as EpisodeAction.Updated
            assertEquals(status, settled.episode.status)
            assertEquals("e1", settled.episode.ecgRecordingId)
            assertNull(engine.pending)
        }
    }

    @Test
    fun noisyEcgKeepsTheEpisodeOpenForARetry() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        val noisy = engine.onEcg("e1", 2 * minute, EcgClass.NOISY, 0.98f).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.SUSPECTED, noisy.episode.status)
        assertEquals("e1", noisy.episode.ecgRecordingId)
        val retry = engine.onEcg("e2", 4 * minute, EcgClass.AF, 0.99f).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.CONFIRMED_AF, retry.episode.status)
        assertEquals("e2", retry.episode.ecgRecordingId)
        assertNull(engine.pending)
    }

    @Test
    fun noisyOnlyTimesOutAsInconclusiveWithItsEcg() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        engine.onEcg("e1", 2 * minute, EcgClass.NOISY, 0.98f)
        val update = engine.onTick(11 * minute).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.INCONCLUSIVE, update.episode.status)
        assertEquals("e1", update.episode.ecgRecordingId)
    }

    @Test
    fun ecgWaitRunsFromWhenTheRequestWasSentNotFromWindowTime() {
        val engine = EpisodeEngine()
        val sentAt = 20 * minute
        val windows = (0 until 3).flatMap { i ->
            engine.onWindow(WindowObservation(i * windowMs, clean = true, afPositive = true), nowEpochMs = sentAt)
        }
        assertEquals(1, windows.requests().size)
        assertTrue(engine.onEcg("before", sentAt - minute, EcgClass.AF, 1f).isEmpty())
        val settled = engine.onEcg("e1", sentAt + 5 * minute, EcgClass.AF, 1f).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.CONFIRMED_AF, settled.episode.status)
    }

    @Test
    fun ecgAfterTheWaitSettlesAsInconclusive() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        val late = engine.onEcg("late", 11 * minute, EcgClass.AF, 1f).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.INCONCLUSIVE, late.episode.status)
        assertNull(late.episode.ecgRecordingId)
    }

    @Test
    fun ecgRecordedBeforeRequestIsIgnored() {
        val engine = EpisodeEngine()
        engine.feed(10 * minute, "AAA")
        assertTrue(engine.onEcg("old", 5 * minute, EcgClass.AF, 1f).isEmpty())
    }

    @Test
    fun missingEcgTimesOutAsInconclusive() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        assertTrue(engine.onTick(9 * minute).isEmpty())
        val update = engine.onTick(11 * minute).single() as EpisodeAction.Updated
        assertEquals(EpisodeStatus.INCONCLUSIVE, update.episode.status)
        assertTrue(engine.onEcg("late", 12 * minute, EcgClass.AF, 1f).isEmpty())
    }

    @Test
    fun moreAfWhilePendingExtendsWithoutNewRequest() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        val actions = engine.feed(3 * windowMs, "AAAA")
        assertTrue(actions.requests().isEmpty())
        val last = actions.filterIsInstance<EpisodeAction.Updated>().last().episode
        assertEquals(7 * windowMs, last.endEpochMs)
        assertEquals(EpisodeStatus.SUSPECTED, last.status)
    }

    @Test
    fun cooldownLimitsRequests() {
        val engine = EpisodeEngine()
        engine.feed(0, "AAA")
        engine.onEcg("e1", 2 * minute, EcgClass.NORMAL, 0.8f)
        assertTrue(engine.feed(10 * minute, "AAAAA").requests().isEmpty())
        val later = engine.feed(31 * minute, "AAA")
        assertEquals(1, later.requests().size)
        assertEquals(2L, later.filterIsInstance<EpisodeAction.Opened>().single().episode.id)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsKGreaterThanN() {
        EpisodeConfig(k = 6, n = 5)
    }
}
