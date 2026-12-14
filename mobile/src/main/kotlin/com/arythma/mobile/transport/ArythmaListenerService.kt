package com.arythma.mobile.transport

import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.ChannelFraming
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.WatchStatus
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

@AndroidEntryPoint
class ArythmaListenerService : WearableListenerService() {
    @Inject
    lateinit var handler: IncomingHandler

    @Inject
    lateinit var statusRepository: WatchStatusRepository

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        val path = channel.path
        if (path != DataLayerPaths.BATCH && path != DataLayerPaths.ECG) return
        val client = Wearable.getChannelClient(this)
        // Callbacks arrive on a worker thread and the service may unbind once this returns, so serve the channel here.
        runBlocking {
            try {
                withTimeout(RECEIVE_TIMEOUT_MS) { receive(client, channel, path) }
            } catch (e: Exception) {
                ArLog.w(SCOPE, "channel $path failed: ${e.message}")
            } finally {
                client.close(channel)
            }
        }
    }

    private suspend fun receive(client: ChannelClient, channel: ChannelClient.Channel, path: String) {
        val input = client.getInputStream(channel).await()
        val output = client.getOutputStream(channel).await()
        val payload = runInterruptible(Dispatchers.IO) { ChannelFraming.readFrame(input) }
        val ok = handler.handle(path, payload)
        runInterruptible(Dispatchers.IO) { ChannelFraming.writeReply(output, ok) }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != DataLayerPaths.STATUS) return
        runCatching { ProtocolCodec.decode<WatchStatus>(event.data) }
            .onSuccess { statusRepository.update(it) }
            .onFailure { ArLog.w(SCOPE, "bad status payload: ${it.message}") }
    }

    private companion object {
        const val SCOPE = "rx"
        const val RECEIVE_TIMEOUT_MS = 30_000L
    }
}
