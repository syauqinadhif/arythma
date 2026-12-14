package com.arythma.wear.sensor

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow

/** The three continuous trackers for one on-period. */
interface ContinuousSession {
    val ppg: Flow<List<PpgSample>>
    val acc: Flow<List<AccSample>>
    val hr: Flow<List<HeartRateSample>>

    suspend fun flush()

    fun stop()
}

fun interface ContinuousSessionFactory {
    /** @throws SensorException if a tracker cannot be obtained. */
    fun open(): ContinuousSession
}

class SdkContinuousSession(connector: HealthServiceConnector) : ContinuousSession {
    private val ppgStream = connector.ppgGreenStream()
    private val accStream = connector.accelerometerStream()
    private val hrStream = connector.heartRateIbiStream()

    override val ppg = ppgStream.data
    override val acc = accStream.data
    override val hr = hrStream.data

    override suspend fun flush() {
        coroutineScope {
            listOf(ppgStream, accStream, hrStream).map { async { it.flush() } }.awaitAll()
        }
    }

    override fun stop() {
        ppgStream.stop()
        accStream.stop()
        hrStream.stop()
    }
}
