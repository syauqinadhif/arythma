package com.arythma.shared.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class ServiceState {
    @ProtoNumber(0)
    IDLE,

    @ProtoNumber(1)
    MONITORING,

    @ProtoNumber(2)
    RECORDING_ECG,

    @ProtoNumber(3)
    ERROR
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WatchStatus(
    @ProtoNumber(1) val timestampEpochMs: Long,
    @ProtoNumber(2) val batteryPercent: Int,
    @ProtoNumber(3) val serviceState: ServiceState,
    @ProtoNumber(4) val pendingBatches: Int = 0,
    @ProtoNumber(5) val sdkError: String? = null
)
