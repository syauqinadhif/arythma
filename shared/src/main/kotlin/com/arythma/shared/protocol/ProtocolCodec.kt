package com.arythma.shared.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf

@OptIn(ExperimentalSerializationApi::class)
object ProtocolCodec {
    val protoBuf: ProtoBuf = ProtoBuf

    inline fun <reified T> encode(value: T): ByteArray = protoBuf.encodeToByteArray(value)

    inline fun <reified T> decode(bytes: ByteArray): T = protoBuf.decodeFromByteArray(bytes)
}
