package com.arythma.mobile.transport

import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.EcgRecording
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.shared.protocol.SensorBatch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** Decodes one channel payload and stores it; the result is the ACK sent back to the watch. */
class IncomingHandler(
    private val store: IncomingStore,
    private val listener: IncomingListener?,
    private val clock: () -> Long
) {
    @Inject
    constructor(store: IncomingStore, listener: IncomingListener) : this(store, listener, System::currentTimeMillis)

    suspend fun handle(path: String, raw: ByteArray): Boolean = when (path) {
        DataLayerPaths.BATCH -> handleBatch(raw)
        DataLayerPaths.ECG -> handleEcg(raw)
        else -> {
            ArLog.w(SCOPE, "unexpected path $path")
            false
        }
    }

    private suspend fun handleBatch(raw: ByteArray): Boolean {
        val batch = decodeOrQuarantine<SensorBatch>(DataLayerPaths.BATCH, raw) ?: return true
        var stored = false
        val ok = persist {
            when (val outcome = store.storeBatch(batch, raw, clock())) {
                StoreOutcome.Duplicate -> ArLog.i(SCOPE, "duplicate batch ${batch.sessionId}#${batch.seq}")
                is StoreOutcome.Stored -> {
                    stored = true
                    outcome.newGap?.let { ArLog.w(SCOPE, "batch gap ${batch.sessionId} seq ${it.first}..${it.last}") }
                }
            }
        }
        if (stored) notify { listener?.onBatchStored(batch) }
        return ok
    }

    private suspend fun handleEcg(raw: ByteArray): Boolean {
        val recording = decodeOrQuarantine<EcgRecording>(DataLayerPaths.ECG, raw) ?: return true
        var stored = false
        val ok = persist {
            val outcome = store.storeEcg(recording, raw, clock())
            stored = outcome is StoreOutcome.Stored
            ArLog.i(SCOPE, "ecg ${recording.id} ${recording.samples.size} samples: $outcome")
        }
        if (stored) notify { listener?.onEcgStored(recording) }
        return ok
    }

    private suspend inline fun <reified T> decodeOrQuarantine(path: String, raw: ByteArray): T? = try {
        ProtocolCodec.decode<T>(raw)
    } catch (e: IllegalArgumentException) {
        ArLog.e(SCOPE, "undecodable payload on $path (${raw.size} B)", e)
        store.quarantine(path, raw, e.message ?: e.javaClass.simpleName)
        null
    }

    private suspend inline fun persist(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ArLog.e(SCOPE, "store failed, NACK", e)
        false
    }

    private suspend inline fun notify(block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ArLog.e(SCOPE, "post-store processing failed", e)
        }
    }

    private companion object {
        const val SCOPE = "rx"
    }
}
