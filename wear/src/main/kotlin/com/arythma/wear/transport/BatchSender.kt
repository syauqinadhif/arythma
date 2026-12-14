package com.arythma.wear.transport

import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.wear.storage.PendingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface PhoneLink {
    suspend fun phoneNodeId(): String?

    /** Sends one framed payload on a new channel; true only when the phone acknowledged it. */
    suspend fun send(nodeId: String, path: String, payload: ByteArray): Boolean
}

sealed interface DrainResult {
    data class Done(val sent: Int) : DrainResult

    data class Failed(val sent: Int) : DrainResult

    data object NoPhone : DrainResult
}

/** Sends pending ECG recordings, then batches, oldest first; deletes each only after the phone's ACK. */
class BatchSender(
    private val store: PendingStore,
    private val link: PhoneLink,
    private val onProgress: () -> Unit = {}
) {
    private val mutex = Mutex()

    suspend fun drain(): DrainResult = mutex.withLock {
        val node = link.phoneNodeId() ?: return DrainResult.NoPhone
        var sent = 0
        // ECG first: it confirms or rejects a suspected episode on the phone.
        for (key in store.ecgKeys()) {
            val bytes = store.readEcg(key) ?: continue
            if (!trySend(node, DataLayerPaths.ECG, bytes)) return DrainResult.Failed(sent)
            store.ackEcg(key)
            sent++
            onProgress()
        }
        for (key in store.batchKeys()) {
            val bytes = store.readBatch(key) ?: continue
            if (!trySend(node, DataLayerPaths.BATCH, bytes)) return DrainResult.Failed(sent)
            store.ackBatch(key)
            sent++
            onProgress()
        }
        DrainResult.Done(sent)
    }

    /** Drains on every trigger; on failure retries with exponential backoff until success or no phone. */
    suspend fun run(triggers: Flow<Unit>) {
        triggers.conflate().collect {
            var attempt = 0
            while (true) {
                when (val result = drain()) {
                    is DrainResult.Done -> {
                        if (result.sent > 0) ArLog.i(SCOPE, "sent ${result.sent} item(s)")
                        break
                    }
                    DrainResult.NoPhone -> {
                        ArLog.d(SCOPE) { "phone not reachable, waiting for next trigger" }
                        break
                    }
                    is DrainResult.Failed -> {
                        val wait = backoffMs(attempt++)
                        ArLog.w(SCOPE, "send failed after ${result.sent} item(s), retry in ${wait / 1000}s")
                        delay(wait)
                    }
                }
            }
        }
    }

    private suspend fun trySend(node: String, path: String, bytes: ByteArray): Boolean = try {
        link.send(node, path, bytes)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ArLog.w(SCOPE, "send to $path failed: ${e.message}")
        false
    }

    companion object {
        private const val SCOPE = "sender"
        const val BASE_BACKOFF_MS = 2_000L
        const val MAX_BACKOFF_MS = 5 * 60_000L

        fun backoffMs(attempt: Int): Long =
            if (attempt >= 20) MAX_BACKOFF_MS else minOf(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl attempt)
    }
}
