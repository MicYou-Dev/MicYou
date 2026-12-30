/*
 * MicYou — Turns your Android device into a high-quality PC microphone.
 * Copyright (C) 2026 LanRhyme <https://github.com/MicYou-Dev/MicYou>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version, with the MicYou Plugin Exception.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */

package com.lanrhyme.micyou.audio

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Allocation-free PCM conversion, buffer sizing, RMS metering, and FEC XOR
 * helpers extracted from [AudioEngine] for direct unit testing and zero-GC
 * hot-path execution.
 */
internal object AudioPcmProcessor {

    /**
     * Exact sample capacity needed for converting [readBufSize] bytes of
     * [format] into 16-bit shorts (e.g. PCM_8BIT has 1 byte per sample, so
     * [readBufSize] samples, not `readBufSize / 2`).
     */
    fun requiredShortBufferSize(readBufSize: Int, format: AudioFormat): Int {
        val bytesPerSample = (format.bitsPerSample / Byte.SIZE_BITS).coerceAtLeast(1)
        return (readBufSize / bytesPerSample).coerceAtLeast(1) + 8
    }

    /**
     * Ensures the Opus PCM accumulator can hold an existing partial frame
     * (`frameSamples - 1`) plus a full incoming read (`shortBufSize`) without
     * silently dropping samples (critical at 16 kHz mono where 20ms = 320 samples
     * is smaller than a 660-sample read chunk).
     */
    fun requiredOpusAccumulatorSize(
        opusFrameSamples: Int,
        opusChannels: Int,
        shortBufSize: Int,
    ): Int {
        val frameSize = opusFrameSamples * opusChannels
        return maxOf(frameSize * 2, frameSize + shortBufSize)
    }

    /** Convert float samples directly into [out] without intermediate ByteArray copies. */
    fun convertFloatToShort(src: FloatArray, count: Int, out: ShortArray): Int {
        val n = minOf(count, src.size, out.size)
        for (i in 0 until n) {
            val sample = src[i]
            val safe = if (sample.isFinite()) sample else 0f
            out[i] = (safe * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return n
    }

    /** Convert raw byte PCM (`src[0 until byteCount]`) into [out] without copying `src`. */
    fun convertBytesToShort(
        src: ByteArray,
        byteCount: Int,
        format: AudioFormat,
        out: ShortArray,
    ): Int {
        val safeLen = minOf(byteCount, src.size).coerceAtLeast(0)
        return when (format) {
            AudioFormat.PCM_8BIT -> {
                val n = minOf(safeLen, out.size)
                for (i in 0 until n) {
                    val v = (src[i].toInt() and 0xff) - 128
                    out[i] = (v * 256).toShort()
                }
                n
            }
            AudioFormat.PCM_16BIT -> {
                val n = minOf(safeLen / 2, out.size)
                for (i in 0 until n) {
                    out[i] = ((src[i * 2 + 1].toInt() shl 8) or (src[i * 2].toInt() and 0xff)).toShort()
                }
                n
            }
            AudioFormat.PCM_FLOAT -> {
                val n = minOf(safeLen / 4, out.size)
                for (i in 0 until n) {
                    val base = i * 4
                    val bits = (src[base].toInt() and 0xFF) or
                        ((src[base + 1].toInt() and 0xFF) shl 8) or
                        ((src[base + 2].toInt() and 0xFF) shl 16) or
                        ((src[base + 3].toInt() and 0xFF) shl 24)
                    val sample = Float.fromBits(bits)
                    val safe = if (sample.isFinite()) sample else 0f
                    out[i] = (safe * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
                }
                n
            }
            AudioFormat.PCM_24BIT -> 0
        }
    }

    /** Compute normalized RMS level [0..1] directly from [FloatArray], ignoring non-finite values. */
    fun calculateRmsFromFloat(src: FloatArray, count: Int): Float {
        val n = minOf(count, src.size)
        if (n <= 0) return 0f
        var sum = 0.0
        for (i in 0 until n) {
            val s = src[i]
            if (s.isFinite()) {
                val d = s.toDouble()
                sum += d * d
            }
        }
        return sqrt(sum / n).toFloat().coerceIn(0f, 1f)
    }

    /** Compute normalized RMS level [0..1] directly from [ByteArray] without copying. */
    fun calculateRmsFromBytes(src: ByteArray, byteCount: Int, format: AudioFormat): Float {
        val safeLen = minOf(byteCount, src.size)
        if (safeLen <= 0) return 0f
        var sum = 0.0
        val sampleCount: Int
        when (format) {
            AudioFormat.PCM_FLOAT -> {
                sampleCount = safeLen / 4
                for (i in 0 until sampleCount) {
                    val b = i * 4
                    val bits = (src[b].toInt() and 0xFF) or
                        ((src[b + 1].toInt() and 0xFF) shl 8) or
                        ((src[b + 2].toInt() and 0xFF) shl 16) or
                        ((src[b + 3].toInt() and 0xFF) shl 24)
                    val sample = Float.fromBits(bits)
                    if (sample.isFinite()) {
                        val d = sample.toDouble()
                        sum += d * d
                    }
                }
            }
            AudioFormat.PCM_8BIT -> {
                sampleCount = safeLen
                for (i in 0 until sampleCount) {
                    val normalized = ((src[i].toInt() and 0xFF) - 128) / 128.0
                    sum += normalized * normalized
                }
            }
            else -> {
                sampleCount = safeLen / 2
                for (i in 0 until sampleCount) {
                    val b = i * 2
                    val sample = (src[b].toInt() and 0xFF) or (src[b + 1].toInt() shl 8)
                    val normalized = sample / 32768.0
                    sum += normalized * normalized
                }
            }
        }
        if (sampleCount == 0) return 0f
        return sqrt(sum / sampleCount).toFloat().coerceIn(0f, 1f)
    }

    /** XOR-combine variable-length Opus packets into a parity payload. */
    fun xorBuffers(buffers: List<ByteArray>): ByteArray {
        val maxLen = buffers.maxOfOrNull { it.size } ?: return ByteArray(0)
        val result = ByteArray(maxLen)
        for (buf in buffers) {
            for (i in buf.indices) {
                result[i] = (result[i].toInt() xor buf[i].toInt()).toByte()
            }
        }
        return result
    }
}
