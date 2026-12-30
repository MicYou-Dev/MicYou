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

import kotlin.math.log10

/**
 * 音频电平数据
 * 包含 RMS、峰值和分贝值
 */
data class AudioLevelData(
    /** RMS 电平 (0-1) */
    val rms: Float,
    /** 峰值电平 (0-1) */
    val peak: Float,
    /** RMS 分贝值 (-∞ to 0 dBFS) */
    val rmsDb: Float,
    /** 峰值分贝值 (-∞ to 0 dBFS) */
    val peakDb: Float
) {
    companion object {
        /** 最小可检测 RMS 值，避免 log10(0) */
        private const val MIN_RMS = 0.0001f

        /** 默认静音状态 */
        val SILENT = AudioLevelData(
            rms = 0f,
            peak = 0f,
            rmsDb = NEGATIVE_INFINITY_DB,
            peakDb = NEGATIVE_INFINITY_DB
        )

        /** 表示负无穷分贝的常量（用于静音状态） */
        const val NEGATIVE_INFINITY_DB = -100f

        /**
         * 从 RMS 和峰值创建 AudioLevelData
         * @param rms RMS 电平 (0-1)
         * @param peak 峰值电平 (0-1)
         */
        fun fromRmsAndPeak(rms: Float, peak: Float): AudioLevelData {
            val safeRms = rms.coerceIn(MIN_RMS, 1f)
    val safePeak = peak.coerceIn(MIN_RMS, 1f)
    val rmsDb = 20f * log10(safeRms)
    val peakDb = 20f * log10(safePeak)

            return AudioLevelData(
                rms = rms.coerceIn(0f, 1f),
                peak = peak.coerceIn(0f, 1f),
                rmsDb = rmsDb.coerceIn(NEGATIVE_INFINITY_DB, 0f),
                peakDb = peakDb.coerceIn(NEGATIVE_INFINITY_DB, 0f)
            )
        }
    }
}