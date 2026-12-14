package com.arythma.shared.protocol

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Wire format inside a Data Layer channel: sender writes `[int32 length][payload]`,
 * receiver answers with one byte, [ACK] once the payload is stored, [NACK] otherwise.
 */
object ChannelFraming {
    const val ACK: Int = 0x06
    const val NACK: Int = 0x15
    const val MAX_FRAME_BYTES: Int = 4 * 1024 * 1024

    fun writeFrame(out: OutputStream, payload: ByteArray) {
        require(payload.size <= MAX_FRAME_BYTES) { "frame too large: ${payload.size}" }
        val data = DataOutputStream(out)
        data.writeInt(payload.size)
        data.write(payload)
        data.flush()
    }

    fun readFrame(input: InputStream): ByteArray {
        val data = DataInputStream(input)
        val size = data.readInt()
        if (size < 0 || size > MAX_FRAME_BYTES) throw IOException("invalid frame size $size")
        return ByteArray(size).also { data.readFully(it) }
    }

    fun writeReply(out: OutputStream, ok: Boolean) {
        out.write(if (ok) ACK else NACK)
        out.flush()
    }

    /** True only for an explicit [ACK]. */
    fun readReply(input: InputStream): Boolean {
        val b = input.read()
        if (b == -1) throw EOFException("channel closed before reply")
        return b == ACK
    }
}
