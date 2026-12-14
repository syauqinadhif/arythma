package com.arythma.shared.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class MonitoringScheme {
    @ProtoNumber(0)
    CONTINUOUS,

    @ProtoNumber(1)
    INTERVAL
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Command(
    @ProtoNumber(1) val issuedAtEpochMs: Long,
    @ProtoNumber(2) val scheme: MonitoringScheme = MonitoringScheme.CONTINUOUS,
    @ProtoNumber(3) val intervalOnMin: Int = 2,
    @ProtoNumber(4) val intervalOffMin: Int = 8
)
