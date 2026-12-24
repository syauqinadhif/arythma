package com.arythma.mobile.inference

import com.arythma.mobile.data.db.EpisodeStatus

data class EpisodeConfig(
    val k: Int = 3,
    val n: Int = 5,
    val cooldownMs: Long = 30 * 60_000L,
    val ecgWaitMs: Long = 10 * 60_000L,
    val windowMs: Long = 25_000L,
    val maxSpanMs: Long = 15 * 60_000L
) {
    init {
        require(n >= 1 && k in 1..n) { "need 1 <= k <= n" }
        require(cooldownMs >= 0 && ecgWaitMs > 0 && windowMs > 0 && maxSpanMs >= windowMs)
    }
}

/** One analysis window after the motion gate; [afPositive] is ignored when not [clean]. */
data class WindowObservation(val startEpochMs: Long, val clean: Boolean, val afPositive: Boolean)

enum class EcgClass { NORMAL, AF, OTHER, NOISY }

data class EpisodeState(
    val id: Long,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val status: EpisodeStatus,
    val ecgRecordingId: String? = null,
    val ecgClass: EcgClass? = null,
    val ecgProbability: Float? = null
)

sealed interface EpisodeAction {
    data class Opened(val episode: EpisodeState) : EpisodeAction

    data class Updated(val episode: EpisodeState) : EpisodeAction

    data class RequestEcg(val episodeId: Long) : EpisodeAction
}

/**
 * Two-stage logic: k of the last n clean PPG windows AF → open a SUSPECTED episode and ask the watch
 * for an ECG (at most once per cooldown); the ECG result or its absence settles the status.
 * Pure and clock-free: callers pass event times and persist the emitted actions.
 */
class EpisodeEngine(private val config: EpisodeConfig = EpisodeConfig(), private var nextId: Long = 1) {
    private val recent = ArrayDeque<WindowObservation>()
    private var lastRequestEpochMs: Long? = null
    private var requestedAtEpochMs: Long? = null

    var pending: EpisodeState? = null
        private set

    /** [nowEpochMs] is when the window reached the phone; the ECG wait runs from there, not from window time. */
    fun onWindow(window: WindowObservation, nowEpochMs: Long = window.startEpochMs): List<EpisodeAction> {
        val actions = ArrayList<EpisodeAction>()
        actions += expire(nowEpochMs)
        if (!window.clean) return actions
        recent.addLast(window)
        while (recent.size > config.n) recent.removeFirst()
        while (recent.isNotEmpty() && window.startEpochMs - recent.first().startEpochMs > config.maxSpanMs) {
            recent.removeFirst()
        }

        val open = pending
        if (open != null) {
            if (window.afPositive) {
                pending =
                    open.copy(endEpochMs = window.startEpochMs + config.windowMs).also {
                        actions +=
                            EpisodeAction.Updated(it)
                    }
            }
            return actions
        }

        val positives = recent.filter { it.afPositive }
        if (positives.size < config.k || inCooldown(window.startEpochMs)) return actions
        val episode = EpisodeState(
            id = nextId++,
            startEpochMs = positives.first().startEpochMs,
            endEpochMs = window.startEpochMs + config.windowMs,
            status = EpisodeStatus.SUSPECTED
        )
        pending = episode
        lastRequestEpochMs = window.startEpochMs
        requestedAtEpochMs = nowEpochMs
        recent.clear()
        actions += EpisodeAction.Opened(episode)
        actions += EpisodeAction.RequestEcg(episode.id)
        return actions
    }

    /** ECG recorded after the request; a NOISY one is attached but leaves the episode open for a retry. */
    fun onEcg(
        recordingId: String,
        recordedAtEpochMs: Long,
        ecgClass: EcgClass,
        probability: Float
    ): List<EpisodeAction> {
        expire(recordedAtEpochMs).let { if (it.isNotEmpty()) return it }
        val open = pending ?: return emptyList()
        if (recordedAtEpochMs < (requestedAtEpochMs ?: Long.MIN_VALUE)) return emptyList()
        val withEcg = open.copy(ecgRecordingId = recordingId, ecgClass = ecgClass, ecgProbability = probability)
        if (ecgClass == EcgClass.NOISY) {
            pending = withEcg
            return listOf(EpisodeAction.Updated(withEcg))
        }
        val status = if (ecgClass == EcgClass.AF) EpisodeStatus.CONFIRMED_AF else EpisodeStatus.NOT_AF
        pending = null
        return listOf(EpisodeAction.Updated(withEcg.copy(status = status)))
    }

    /** Settles a pending episode as INCONCLUSIVE once no readable ECG arrived within [EpisodeConfig.ecgWaitMs]. */
    fun onTick(nowEpochMs: Long): List<EpisodeAction> = expire(nowEpochMs)

    private fun expire(nowEpochMs: Long): List<EpisodeAction> {
        val open = pending ?: return emptyList()
        val requestedAt = requestedAtEpochMs ?: return emptyList()
        if (nowEpochMs - requestedAt < config.ecgWaitMs) return emptyList()
        pending = null
        return listOf(EpisodeAction.Updated(open.copy(status = EpisodeStatus.INCONCLUSIVE)))
    }

    private fun inCooldown(nowEpochMs: Long): Boolean =
        lastRequestEpochMs?.let { nowEpochMs - it < config.cooldownMs } ?: false
}
