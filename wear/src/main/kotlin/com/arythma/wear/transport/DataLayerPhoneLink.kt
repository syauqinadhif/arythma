package com.arythma.wear.transport

import android.content.Context
import com.arythma.shared.AppIds
import com.arythma.shared.protocol.ChannelFraming
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class DataLayerPhoneLink(context: Context) : PhoneLink {
    private val capabilities = Wearable.getCapabilityClient(context)
    private val channels = Wearable.getChannelClient(context)

    override suspend fun phoneNodeId(): String? {
        val nodes = capabilities.getCapability(AppIds.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE).await().nodes
        return (nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull())?.id
    }

    override suspend fun send(nodeId: String, path: String, payload: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val channel = channels.openChannel(nodeId, path).await()
        try {
            val out = channels.getOutputStream(channel).await()
            val input = channels.getInputStream(channel).await()
            withTimeout(SEND_TIMEOUT_MS) {
                runInterruptible {
                    ChannelFraming.writeFrame(out, payload)
                    ChannelFraming.readReply(input)
                }
            }
        } finally {
            channels.close(channel)
        }
    }

    private companion object {
        const val SEND_TIMEOUT_MS = 30_000L
    }
}
