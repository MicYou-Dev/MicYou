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
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object Logger {
    private const val MAX_LOG_BYTES = 2L * 1024L * 1024L // 2 MiB cap

    @Volatile
    private var appContext: Context? = null

    private val writerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "micyou-logger").apply { isDaemon = true }
    }

    private val dateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    private val logFile: File by lazy {
        val ctx = appContext ?: throw IllegalStateException("Logger.init(context) must be called first")
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        File(dir, "micyou.log")
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun d(tag: String, message: String) = log(Log.DEBUG, tag, message, null)
    fun i(tag: String, message: String) = log(Log.INFO, tag, message, null)
    fun w(tag: String, message: String) = log(Log.WARN, tag, message, null)
    fun e(tag: String, message: String, throwable: Throwable? = null) =
        log(Log.ERROR, tag, message, throwable)

    private fun log(priority: Int, tag: String, message: String, throwable: Throwable?) {
        when (priority) {
            Log.DEBUG -> Log.d(tag, message, throwable)
            Log.INFO -> Log.i(tag, message, throwable)
            Log.WARN -> Log.w(tag, message, throwable)
            Log.ERROR -> Log.e(tag, message, throwable)
        }

        if (appContext == null) return
        val now = Date()
        val stack = throwable?.let { "\n${Log.getStackTraceString(it)}" } ?: ""
        writerExecutor.execute {
            try {
                val file = logFile
                if (file.exists() && file.length() > MAX_LOG_BYTES) {
                    val rotated = File(file.parentFile, "micyou.log.old")
                    rotated.delete()
                    file.renameTo(rotated)
                }
                val timestamp = dateFormat.get()?.format(now) ?: ""
                val entry = "$timestamp [${priorityToTag(priority)}][$tag] $message$stack\n"
                FileOutputStream(file, true).use { it.write(entry.toByteArray()) }
            } catch (_: Exception) {
                // Logging must never crash caller or background thread.
            }
        }
    }

    fun getLogFilePath(): String? = try {
        logFile.absolutePath
    } catch (_: Exception) {
        null
    }

    private fun priorityToTag(priority: Int): String = when (priority) {
        Log.DEBUG -> "DEBUG"
        Log.INFO -> "INFO"
        Log.WARN -> "WARN"
        Log.ERROR -> "ERROR"
        else -> "UNKNOWN"
    }
}
