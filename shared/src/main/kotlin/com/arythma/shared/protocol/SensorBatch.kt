package com.arythma.shared.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import kotlinx.serialization.protobuf.ProtoPacked

@OptIn(ExperimentalSerializationApi::class)
@Serializable
class SensorBatch(
    @ProtoNumber(1) val seq: Long,
    @ProtoNumber(2) val sessionId: String,
    @ProtoNumber(3) val startEpochMs: Long,
    @ProtoNumber(4) @ProtoPacked val ppgGreen: IntArray = IntArray(0),
    @ProtoNumber(5) @ProtoPacked val accX: IntArray = IntArray(0),
    @ProtoNumber(6) @ProtoPacked val accY: IntArray = IntArray(0),
    @ProtoNumber(7) @ProtoPacked val accZ: IntArray = IntArray(0),
    @ProtoNumber(8) @ProtoPacked val ibiMs: IntArray = IntArray(0),
    @ProtoNumber(9) val flags: Int = 0,
    @ProtoNumber(10) @ProtoPacked val ibiStatus: IntArray = IntArray(0),
    /** Indices i where samples are missing between ppgGreen[i-1] and ppgGreen[i]; valid when FLAG_GAPS_INDEXED. */
    @ProtoNumber(11) @ProtoPacked val ppgGapIndex: IntArray = IntArray(0)
) {
    companion object {
        const val FLAG_PPG_GAP = 1 shl 0
        const val FLAG_ACC_GAP = 1 shl 1
        const val FLAG_IBI_GAP = 1 shl 2
        const val FLAG_PAUSED_FOR_ECG = 1 shl 3
        const val FLAG_GAPS_INDEXED = 1 shl 4
    }
}
