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

package com.lanrhyme.micyou.util

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import java.util.Locale as JavaLocale

enum class AppLanguage(val label: String, val code: String) {
    System("跟随系统", "system"),
    Chinese("简体中文", "zh"),
    ChineseTraditional("繁體中文", "zh-TW"),
    Cantonese("粤语", "zh-HK"),
    English("English", "en"),
    ChineseCat("中文（猫猫语）", "ca"),
    ChineseHard("中文（坚硬）", "zh-rHD"),
}

data class PermissionState(
    val type: PermissionType,
    val manifestPermission: String,
    val isGranted: Boolean,
)

enum class PermissionType(val isRequired: Boolean) {
    RECORD_AUDIO(isRequired = true),
    POST_NOTIFICATIONS(isRequired = false),
}

/** Captured at app startup, never modified by [setAppLocale]. */
private val originalSystemLocale: JavaLocale = JavaLocale.getDefault()

/** Locale for an [AppLanguage.code]; "system" is the locale the app started with. */
fun appLocale(languageCode: String): JavaLocale {
    if (languageCode == "system") return originalSystemLocale
    return try {
        val parts = when {
            languageCode.contains("-r") -> languageCode.split("-r", limit = 2)
            languageCode.contains("-") -> languageCode.split("-", limit = 2)
            else -> null
        }
        if (parts != null && parts.size == 2) {
            JavaLocale.Builder().setLanguage(parts[0]).setRegion(parts[1]).build()
        } else {
            JavaLocale.Builder().setLanguage(languageCode).build()
        }
    } catch (e: Exception) {
        Logger.e("Localization", "Failed to parse locale: $languageCode", e)
        originalSystemLocale
    }
}

fun resolveSavedLanguageCode(context: Context): String = try {
    val raw = context.getSharedPreferences("android_mic_prefs", Context.MODE_PRIVATE)
        .getString("language", null)
    if (raw != null) {
        AppLanguage.entries.firstOrNull { it.name == raw || it.code == raw }?.code ?: raw
    } else {
        AppLanguage.System.code
    }
} catch (_: Exception) {
    AppLanguage.System.code
}

fun wrapContextWithLocale(context: Context, languageCode: String): Context {
    if (languageCode == AppLanguage.System.code) return context
    val config = Configuration(context.resources.configuration).apply {
        setLocale(appLocale(languageCode))
    }
    return context.createConfigurationContext(config)
}

fun wrapContextWithSavedLocale(context: Context): Context =
    wrapContextWithLocale(context, resolveSavedLanguageCode(context))

fun setAppLocale(languageCode: String) {
    val locale = appLocale(languageCode)
    JavaLocale.setDefault(locale)
    ContextHelper.setLocale(locale)
}

/** Whether the user disabled or zeroed system animations (reduced-motion preference). */
fun isReducedMotionEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
} catch (_: Exception) {
    false
}
