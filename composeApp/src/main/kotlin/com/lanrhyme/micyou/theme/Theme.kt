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

// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2025-2026 InstallerX Revived contributors
// Adapted for MicYou
package com.lanrhyme.micyou.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import com.lanrhyme.micyou.ui.kit.MicTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lanrhyme.micyou.ui.compose.material3.*

internal const val DefaultSeedArgb = 0xFF879ED1L

// 导出类型供外部使用
typealias AppPaletteStyle = PaletteStyle

/**
 * 预设种子颜色 - 参考 InstallerX-Revived PresetColors
 */
object PresetColors {
    val Default = Color(DefaultSeedArgb)
    val Pink = Color(0xFFB94073)
    val Red = Color(0xFFBA1A1A)
    val Orange = Color(0xFF944A00)
    val Amber = Color(0xFF8C5300)
    val Yellow = Color(0xFF795900)
    val Lime = Color(0xFF5E6400)
    val Green = Color(0xFF006D39)
    val Cyan = Color(0xFF006A64)
    val Teal = Color(0xFF006874)
    val LightBlue = Color(0xFF00639B)
    val Blue = Color(0xFF335BBC)
    val Indigo = Color(0xFF5355A9)
    val Purple = Color(0xFF6750A4)
    val DeepPurple = Color(0xFF7E42A4)
    val BlueGrey = Color(0xFF575D7E)
    val Brown = Color(0xFF7D524A)
    val Grey = Color(0xFF5F6162)
    val allColors = listOf(Default, Pink, Red, Orange, Amber, Yellow, Lime, Green, Cyan, Teal, LightBlue, Blue, Indigo, Purple, DeepPurple, BlueGrey, Brown, Grey)
}

// 兼容旧名称
val MD3SeedColors = PresetColors

/**
 * OLED 纯黑背景调整 - 仅用于 OLED 模式
 */
private fun ColorScheme.withOledDarkBackground(): ColorScheme {
    val pureBlack = Color(0xFF000000)
    val lowSurface = Color(0xFF121212)
    val mediumSurface = Color(0xFF1E1E1E)
    val highSurface = Color(0xFF2A2A2A)
    val topSurface = Color(0xFF363636)
    return copy(
        background = pureBlack,
        surface = pureBlack,
        surfaceDim = pureBlack,
        surfaceBright = mediumSurface,
        surfaceContainerLowest = pureBlack,
        surfaceContainerLow = lowSurface,
        surfaceContainer = mediumSurface,
        surfaceContainerHigh = highSurface,
        surfaceContainerHighest = topSurface,
        surfaceVariant = highSurface,
        inverseSurface = Color(0xFFE6E6E6),
        scrim = pureBlack
    )
}

enum class ThemeMode { System, Light, Dark }

@Composable
fun isDarkThemeActive(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

// 默认值
val DefaultSeedColor = PresetColors.Default
val DefaultPaletteStyle = PaletteStyle.TonalSpot

/**
 * Resolve wallpaper and palette preferences once for the app and its controls.
 */
@Composable
fun AppTheme(
    themeMode: ThemeMode = ThemeMode.System,
    seedColor: Color = DefaultSeedColor,
    useDynamicColor: Boolean = false,
    oledPureBlack: Boolean = false,
    paletteStyle: PaletteStyle = DefaultPaletteStyle,
    useExpressiveShapes: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = isDarkThemeActive(themeMode)

    // 动态颜色（如果启用）- 使用用户选择的 paletteStyle
    val dynamicScheme = if (useDynamicColor) getDynamicColorScheme(isDark, paletteStyle) else null

    // 使用 materialkolor 生成配色方案 - 不做任何手动调整
    val baseColorScheme = dynamicScheme ?: remember(seedColor, isDark, paletteStyle) {
        dynamicColorScheme(
            keyColor = seedColor,
            isDark = isDark,
            style = paletteStyle
        )
    }

    // 应用颜色动画
    val animatedColorScheme = baseColorScheme.animateAsState()

    // OLED 纯黑处理
    val finalColorScheme = if (isDark && oledPureBlack) animatedColorScheme.withOledDarkBackground() else animatedColorScheme

    MaterialTheme(
        colorScheme = finalColorScheme,
        shapes = if (useExpressiveShapes) ExpressiveShapes else MaterialTheme.shapes,
    ) {
        MicTheme(isDark, isDark && oledPureBlack, useExpressiveShapes, content)
    }
}

@Composable
fun getDynamicColorScheme(isDark: Boolean, paletteStyle: PaletteStyle): ColorScheme? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        val nativeScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        return remember(nativeScheme, isDark, paletteStyle) {
            val seedColor = nativeScheme.primary
            dynamicColorScheme(seedColor, isDark, paletteStyle)
        }
    }
    return null
}

fun isDynamicColorSupported(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}