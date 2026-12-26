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

import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.StringRes
import com.lanrhyme.micyou.R

enum class AndroidAudioSource(
    @StringRes val labelRes: Int,
    val sourceId: Int,
    val minApi: Int = Build.VERSION_CODES.LOLLIPOP,
) {
    Mic(R.string.audioSourceMic, MediaRecorder.AudioSource.MIC),
    VoiceCommunication(R.string.audioSourceVoiceCommunication, MediaRecorder.AudioSource.VOICE_COMMUNICATION),
    VoiceRecognition(R.string.audioSourceVoiceRecognition, MediaRecorder.AudioSource.VOICE_RECOGNITION),
    VoicePerformance(
        R.string.audioSourceVoicePerformance,
        MediaRecorder.AudioSource.VOICE_PERFORMANCE,
        Build.VERSION_CODES.Q,
    ),
    Camcorder(R.string.audioSourceCamcorder, MediaRecorder.AudioSource.CAMCORDER),
    Unprocessed(R.string.audioSourceUnprocessed, MediaRecorder.AudioSource.UNPROCESSED, Build.VERSION_CODES.N);

    companion object {
        fun resolve(name: String, api: Int = Build.VERSION.SDK_INT): AndroidAudioSource =
            entries.firstOrNull { it.name == name && it.minApi <= api } ?: Mic
    }
}

data class AudioSourceOption(
    val name: String,
    @StringRes val labelRes: Int? = null,
    val label: String? = null
)

fun getAudioSourceOptions(api: Int = Build.VERSION.SDK_INT): List<AudioSourceOption> {
    return AndroidAudioSource.entries
        .filter { it.minApi <= api }
        .map { AudioSourceOption(it.name, it.labelRes) }
}
