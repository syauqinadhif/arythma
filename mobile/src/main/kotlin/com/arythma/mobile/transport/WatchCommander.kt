package com.arythma.mobile.transport

import android.content.Context
import com.arythma.shared.AppIds
import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.Command
import com.arythma.shared.protocol.MonitoringScheme
import com.arythma.shared.protocol.ProtocolCodec
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await

enum class CommandResult { SENT, NO_WATCH, FAILED }

@Singleton
class WatchCommander @Inject constructor(@ApplicationContext context: Context) {
    private val capabilities = Wearable.getCapabilityClient(context)
    private val messages = Wearable.getMessageClient(context)

    suspend fun start(scheme: MonitoringScheme, intervalOnMin: Int = 2, intervalOffMin: Int = 8): CommandResult =
        send(DataLayerPaths.CMD_START, Command(System.currentTimeMillis(), scheme, intervalOnMin, intervalOffMin))

    suspend fun stop(): CommandResult = send(DataLayerPaths.CMD_STOP, Command(System.currentTimeMillis()))

    suspend fun requestEcg(): CommandResult = send(DataLayerPaths.CMD_REQUEST_ECG, Command(System.currentTimeMillis()))

    private suspend fun send(path: String, command: Command): CommandResult = try {
        val nodes = capabilities.getCapability(AppIds.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).await().nodes
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        if (node == null) {
            CommandResult.NO_WATCH
        } else {
            messages.sendMessage(node.id, path, ProtocolCodec.encode(command)).await()
            ArLog.i(SCOPE, "sent $path to ${node.displayName}")
            CommandResult.SENT
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ArLog.w(SCOPE, "send $path failed: ${e.message}")
        CommandResult.FAILED
    }

    private companion object {
        const val SCOPE = "cmd"
    }
}
