package com.arythma.wear.debug

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.shared.log.ArLog
import com.arythma.wear.sensor.AccSample
import com.arythma.wear.sensor.ConnectionState
import com.arythma.wear.sensor.HealthServiceConnector
import com.arythma.wear.sensor.HeartRateSample
import com.arythma.wear.sensor.PpgSample
import com.arythma.wear.sensor.SampleRateEstimator
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.sensor.SensorException
import com.arythma.wear.sensor.accelerometerFlow
import com.arythma.wear.sensor.heartRateIbiFlow
import com.arythma.wear.sensor.ppgGreenFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SensorDebugUiState(
    val running: Boolean = false,
    val ppg: PpgSample? = null,
    val acc: AccSample? = null,
    val hr: HeartRateSample? = null,
    val ppgHz: Double = 0.0,
    val accHz: Double = 0.0,
    val hrHz: Double = 0.0,
    val error: SensorError? = null
)

class SensorDebugViewModel(application: Application) : AndroidViewModel(application) {
    private val connector = HealthServiceConnector(application)
    val connection: StateFlow<ConnectionState> = connector.state

    private val _ui = MutableStateFlow(SensorDebugUiState())
    val ui: StateFlow<SensorDebugUiState> = _ui.asStateFlow()

    private val ppgRate = SampleRateEstimator()
    private val accRate = SampleRateEstimator()
    private val hrRate = SampleRateEstimator()
    private var session: Job? = null

    fun connect() = connector.connect()

    fun resolve(activity: Activity) = connector.resolve(activity)

    fun toggle() = if (session?.isActive == true) stop() else start()

    private fun start() {
        listOf(ppgRate, accRate, hrRate).forEach { it.clear() }
        _ui.value = SensorDebugUiState(running = true)
        session = viewModelScope.launch {
            track {
                connector.ppgGreenFlow().collectBatches(ppgRate, { it.timestampMs }) { batch ->
                    _ui.update { it.copy(ppg = batch.last(), ppgHz = ppgRate.ratePerSecond()) }
                }
            }
            track {
                connector.accelerometerFlow().collectBatches(accRate, { it.timestampMs }) { batch ->
                    _ui.update { it.copy(acc = batch.last(), accHz = accRate.ratePerSecond()) }
                }
            }
            track {
                connector.heartRateIbiFlow().collectBatches(hrRate, { it.timestampMs }) { batch ->
                    _ui.update { it.copy(hr = batch.last(), hrHz = hrRate.ratePerSecond()) }
                }
            }
            launch { logRates() }
        }.also { job -> job.invokeOnCompletion { _ui.update { it.copy(running = false) } } }
    }

    // A failing tracker stops the whole session instead of escaping to viewModelScope and crashing.
    private fun CoroutineScope.track(block: suspend () -> Unit) {
        val session = this
        launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SensorException) {
                onSensorError(e)
                session.cancel()
            } catch (e: Exception) {
                onSensorError(SensorException(SensorError.TRACKER_UNAVAILABLE, e.message.orEmpty(), e))
                session.cancel()
            }
        }
    }

    private fun stop() {
        session?.cancel()
        session = null
    }

    private fun onSensorError(e: SensorException) {
        ArLog.e(SCOPE, "sensor session stopped: ${e.message}", e)
        _ui.update { it.copy(running = false, error = e.error) }
    }

    private suspend fun <T> Flow<List<T>>.collectBatches(
        rate: SampleRateEstimator,
        timestamp: (T) -> Long,
        onBatch: (List<T>) -> Unit
    ) = collect { batch ->
        if (batch.isEmpty()) return@collect
        batch.forEach { rate.add(timestamp(it)) }
        onBatch(batch)
    }

    private suspend fun logRates() {
        while (true) {
            delay(1_000)
            val s = _ui.value
            ArLog.d(SCOPE) {
                "rate ppg=%.1f acc=%.1f hr=%.1f | ppg=%s acc=%s hr=%s ibi=%s".format(
                    s.ppgHz,
                    s.accHz,
                    s.hrHz,
                    s.ppg?.let { "${it.green}/${it.status}" },
                    s.acc?.let { "${it.x},${it.y},${it.z}" },
                    s.hr?.let { "${it.bpm}/${it.status}" },
                    s.hr?.ibiMs
                )
            }
        }
    }

    override fun onCleared() {
        stop()
        connector.disconnect()
    }

    private companion object {
        const val SCOPE = "debug"
    }
}
