package com.arythma.shared.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import kotlinx.serialization.protobuf.ProtoPacked

@OptIn(ExperimentalSerializationApi::class)
@Serializable
class EcgRecording(
    @ProtoNumber(1) val id: String,
    @ProtoNumber(2) val startEpochMs: Long,
    @ProtoNumber(3) val sampleHz: Int,
    @ProtoNumber(4) @ProtoPacked val samples: FloatArray = FloatArray(0),
    @ProtoNumber(5) @ProtoPacked val leadOffFlags: IntArray = IntArray(0)
)
