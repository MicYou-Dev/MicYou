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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class OpenSourceLibrary(
    val name: String,
    val license: String,
)

val OpenSourceLibraries = listOf(
    OpenSourceLibrary("Jetpack Compose & Material 3", "Apache License 2.0"),
    OpenSourceLibrary("Kotlin Coroutines", "Apache License 2.0"),
    OpenSourceLibrary("kotlinx.serialization", "Apache License 2.0"),
    OpenSourceLibrary("Ktor & OkHttp", "Apache License 2.0"),
    OpenSourceLibrary("Concentus (Opus)", "BSD 3-Clause License"),
    OpenSourceLibrary("Haze", "Apache License 2.0"),
    OpenSourceLibrary("RevoUI", "GPL-3.0-or-later"),
    OpenSourceLibrary("MaterialKolor", "MIT License"),
)

@Composable
fun OpenSourceLibrariesList(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(OpenSourceLibraries, key = { it.name }) { library ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(library.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    library.license,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
