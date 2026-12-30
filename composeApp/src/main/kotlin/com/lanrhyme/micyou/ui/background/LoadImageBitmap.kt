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

package com.lanrhyme.micyou.ui.background

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.lanrhyme.micyou.util.ContextHelper
import com.lanrhyme.micyou.util.Logger
import java.io.File
import java.io.InputStream

private fun openImageStream(path: String): InputStream? {
    val context = ContextHelper.getContext() ?: return null
    return when {
        path.startsWith("/") -> File(path).inputStream()
        path.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(path))
        path.startsWith("file://") -> File(Uri.parse(path).path ?: return null).inputStream()
        else -> File(path).inputStream()
    }
}

/**
 * Decodes an image downsampled to fit [maxDimensionPx] so full-resolution gallery
 * photos never exhaust heap or block the main thread.
 */
fun loadImageBitmap(path: String, maxDimensionPx: Int = 2048): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openImageStream(path)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null

        var sampleSize = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide > maxDimensionPx && maxDimensionPx > 0) {
            while ((maxSide / (sampleSize * 2)) >= maxDimensionPx) {
                sampleSize *= 2
            }
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = openImageStream(path)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        bitmap?.asImageBitmap()
    } catch (e: Exception) {
        Logger.e("BackgroundImage", "Failed to load image: $path", e)
        null
    }
}
