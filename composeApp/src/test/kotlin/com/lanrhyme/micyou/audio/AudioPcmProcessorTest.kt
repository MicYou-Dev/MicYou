// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioPcmProcessorTest {
    @Test
    fun pcm8BitShortBufferCapacityAvoidsTruncation() {
        // 1024 bytes of 8-bit PCM contains 1024 samples, not 512.
        val capacity = AudioPcmProcessor.requiredShortBufferSize(1024, AudioFormat.PCM_8BIT)
        assertTrue(capacity >= 1024)

        val src = ByteArray(1024) { (it and 0xFF).toByte() }
        val out = ShortArray(capacity)
        val count = AudioPcmProcessor.convertBytesToShort(src, src.size, AudioFormat.PCM_8BIT, out)
        assertEquals(1024, count)
        assertEquals((-128 * 256).toShort(), out[0])
        assertEquals(0.toShort(), out[128])
        assertEquals((127 * 256).toShort(), out[255])
    }

    @Test
    fun opusAccumulatorFitsPartialFramePlusFullReadAt16kMono() {
        // 16 kHz mono 20 ms = 320 samples; a 660-sample read plus 319 pending samples = 979 > 640.
        val size = AudioPcmProcessor.requiredOpusAccumulatorSize(
            opusFrameSamples = 320,
            opusChannels = 1,
            shortBufSize = 668,
        )
        assertTrue(size >= 319 + 668)
    }

    @Test
    fun floatConversionAndRmsZeroOutNonFiniteSamples() {
        val floats = floatArrayOf(0.5f, Float.NaN, Float.POSITIVE_INFINITY, -0.5f)
        val out = ShortArray(4)
        val written = AudioPcmProcessor.convertFloatToShort(floats, floats.size, out)
        assertEquals(4, written)
        assertEquals(16384.toShort(), out[0])
        assertEquals(0.toShort(), out[1])
        assertEquals(0.toShort(), out[2])
        assertEquals((-16383).toShort(), out[3])

        val rms = AudioPcmProcessor.calculateRmsFromFloat(floats, floats.size)
        assertTrue(rms.isFinite())
        assertEquals(0.35355f, rms, 0.001f)

        val bytes = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .apply { floats.forEach { putFloat(it) } }.array()
        val byteRms = AudioPcmProcessor.calculateRmsFromBytes(bytes, bytes.size, AudioFormat.PCM_FLOAT)
        assertEquals(rms, byteRms, 0.001f)
    }

    @Test
    fun xorBuffersRecoversVariableLengthPacket() {
        val p1 = byteArrayOf(0x11, 0x22, 0x33)
        val p2 = byteArrayOf(0x44, 0x55, 0x66, 0x77, 0x08)
        val parity = AudioPcmProcessor.xorBuffers(listOf(p1, p2))
        val recoveredP2 = AudioPcmProcessor.xorBuffers(listOf(parity, p1))
        assertArrayEquals(p2, recoveredP2)
    }
}
