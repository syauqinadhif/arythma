package com.arythma.mobile.inference

import android.content.Context
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.data.db.EpisodeEntity
import com.arythma.mobile.data.db.WindowResultEntity
import com.arythma.mobile.transport.IncomingListener
import com.arythma.mobile.transport.WatchCommander
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.SensorBatch
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Runs every stored batch through [BatchAnalyzer] and [EpisodeEngine], persisting results and episodes. */
@Singleton
class AnalysisPipeline @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: ArythmaDatabase,
    private val commander: WatchCommander
) : IncomingListener {
    private val mutex = Mutex()
    private var analyzer: BatchAnalyzer? = null
    private var engine: EpisodeEngine? = null
    private var ecgClassifierLoaded = false
    private var ecgClassifier: EcgClassifier? = null

    override suspend fun onBatchStored(batch: SensorBatch) = mutex.withLock {
        val analysis = analyzer().analyze(batch) ?: return@withLock
        db.windowResults().insert(analysis.toEntity())
        val rhythm = analysis.rhythm ?: return@withLock
        if (rhythm == RhythmCall.INSUFFICIENT) return@withLock
        val window = WindowObservation(analysis.startEpochMs, clean = true, afPositive = rhythm == RhythmCall.IRREGULAR)
        apply(engine().onWindow(window), analysis.sessionId)
    }

    override suspend fun onEcgStored(recording: EcgRecording) = mutex.withLock {
        val classifier = ecgClassifier()
        if (classifier == null) {
            apply(engine().onTick(recording.startEpochMs), null)
            return@withLock
        }
        val prediction = withContext(Dispatchers.Default) { classifier.classify(recording) }
        ArLog.i(
            SCOPE,
            "ecg ${recording.id}: ${prediction.ecgClass} ${prediction.probabilities} in ${prediction.inferenceMs} ms"
        )
        apply(engine().onEcg(recording.id, recording.startEpochMs, prediction.ecgClass, prediction.probability), null)
    }

    private suspend fun apply(actions: List<EpisodeAction>, sessionId: String?) {
        for (action in actions) {
            when (action) {
                is EpisodeAction.Opened -> db.episodes().upsert(action.episode.toEntity(sessionId))
                is EpisodeAction.Updated -> {
                    val existing = db.episodes().get(action.episode.id)
                    db.episodes().upsert(action.episode.toEntity(existing?.sessionId ?: sessionId))
                }
                is EpisodeAction.RequestEcg -> {
                    val result = commander.requestEcg()
                    ArLog.i(SCOPE, "episode ${action.episodeId}: ECG requested ($result)")
                }
            }
        }
    }

    private fun ecgClassifier(): EcgClassifier? {
        if (!ecgClassifierLoaded) {
            ecgClassifier = EcgClassifier.load(context)
            ecgClassifierLoaded = true
        }
        return ecgClassifier
    }

    private fun analyzer(): BatchAnalyzer = analyzer ?: run {
        val thresholds = loadThresholds()
        BatchAnalyzer(thresholds?.motionGate(), thresholds?.afRule()).also { analyzer = it }
    }

    private suspend fun engine(): EpisodeEngine = engine ?: EpisodeEngine(
        EpisodeConfig(windowMs = BatchAnalyzer.BATCH_MS),
        nextId = (db.episodes().maxId() ?: 0L) + 1
    ).also { engine = it }

    private fun loadThresholds(): BaselineThresholds? = try {
        context.assets.open(BaselineThresholds.ASSET_PATH).bufferedReader().use {
            BaselineThresholds.parse(it.readText())
        }
            .also { ArLog.i(SCOPE, "thresholds from ${it.source}") }
    } catch (e: FileNotFoundException) {
        ArLog.i(SCOPE, "no ${BaselineThresholds.ASSET_PATH}; storing features only")
        null
    }

    private fun WindowAnalysis.toEntity() = WindowResultEntity(
        sessionId = sessionId,
        startEpochMs = startEpochMs,
        durationMs = durationMs,
        clean = clean,
        method = BatchAnalyzer.METHOD,
        rhythm = rhythm?.name,
        afProbability = null,
        quality = null,
        activityContext = null,
        featuresJson = featuresJson(motion + rr)
    )

    private fun EpisodeState.toEntity(sessionId: String?) = EpisodeEntity(
        id = id,
        sessionId = sessionId,
        startEpochMs = startEpochMs,
        endEpochMs = endEpochMs,
        status = status,
        ecgRecordingId = ecgRecordingId,
        ecgLabel = ecgClass?.name,
        ecgProbability = ecgProbability
    )

    private companion object {
        const val SCOPE = "analysis"

        fun featuresJson(values: Map<String, Double>): String = Json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            buildJsonObject {
                values.forEach { (k, v) -> put(k, if (v.isNaN()) JsonPrimitive(null as String?) else JsonPrimitive(v)) }
            }
        )
    }
}
