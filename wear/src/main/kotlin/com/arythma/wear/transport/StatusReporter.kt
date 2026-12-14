package com.arythma.wear.transport

import android.content.Context
import android.os.BatteryManager
import com.arythma.shared.AppIds
import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.ServiceState
import com.arythma.shared.protocol.WatchStatus
import com.arythma.wear.recording.EngineState
import com.arythma.wear.sensor.SensorError
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class StatusReporter(context: Context) {
    private val appContext = context.applicationContext
    private val capabilities = Wearable.getCapabilityClient(appContext)
    private val messages = Wearable.getMessageClient(appContext)

    suspend fun send(engineState: EngineState?, pending: Int, error: SensorError?) {
        val status = WatchStatus(
            timestampEpochMs = System.currentTimeMillis(),
            batteryPercent = batteryPercent(),
            serviceState = toServiceState(engineState, error),
            pendingBatches = pending,
            sdkError = error?.name
        )
        try {
            val nodes = capabilities.getCapability(
                AppIds.CAPABILITY_PHONE,
                CapabilityClient.FILTER_REACHABLE
            ).await().nodes
            nodes.forEach { messages.sendMessage(it.id, DataLayerPaths.STATUS, ProtocolCodec.encode(status)).await() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ArLog.w("status", "status not sent: ${e.message}")
        }
    }

    private fun batteryPercent(): Int =
        appContext.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    companion object {
        fun toServiceState(engineState: EngineState?, error: SensorError?): ServiceState = when {
            engineState == EngineState.PAUSED -> ServiceState.RECORDING_ECG
            engineState != null && engineState != EngineState.STOPPED -> ServiceState.MONITORING
            error != null -> ServiceState.ERROR
            else -> ServiceState.IDLE
        }
    }
}
