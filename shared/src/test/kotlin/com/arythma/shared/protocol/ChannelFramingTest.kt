package com.arythma.shared.protocol

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChannelFramingTest {
    @Test
    fun frameRoundTripWithTrailingBytesUntouched() {
        val out = ByteArrayOutputStream()
        val batch = ProtocolCodec.encode(
            SensorBatch(seq = 3, sessionId = "s", startEpochMs = 1, ppgGreen = IntArray(750))
        )
        ChannelFraming.writeFrame(out, batch)
        out.write(0x42)

        val input = ByteArrayInputStream(out.toByteArray())
        val read = ChannelFraming.readFrame(input)

        assertContentEquals(batch, read)
        assertEquals(3L, ProtocolCodec.decode<SensorBatch>(read).seq)
        assertEquals(0x42, input.read())
    }

    @Test
    fun emptyFrameIsAllowed() {
        val out = ByteArrayOutputStream()
        ChannelFraming.writeFrame(out, ByteArray(0))
        assertEquals(0, ChannelFraming.readFrame(ByteArrayInputStream(out.toByteArray())).size)
    }

    @Test
    fun truncatedFrameFails() {
        val out = ByteArrayOutputStream()
        ChannelFraming.writeFrame(out, ByteArray(100))
        val truncated = out.toByteArray().copyOf(50)
        assertFailsWith<EOFException> { ChannelFraming.readFrame(ByteArrayInputStream(truncated)) }
    }

    @Test
    fun negativeOrHugeSizeIsRejected() {
        val bad = byteArrayOf(0x7f, 0x7f, 0x7f, 0x7f)
        assertFailsWith<IOException> { ChannelFraming.readFrame(ByteArrayInputStream(bad)) }
    }

    @Test
    fun replies() {
        val out = ByteArrayOutputStream()
        ChannelFraming.writeReply(out, ok = true)
        ChannelFraming.writeReply(out, ok = false)
        val input = ByteArrayInputStream(out.toByteArray())
        assertTrue(ChannelFraming.readReply(input))
        assertFalse(ChannelFraming.readReply(input))
        assertFailsWith<EOFException> { ChannelFraming.readReply(input) }
    }
}
