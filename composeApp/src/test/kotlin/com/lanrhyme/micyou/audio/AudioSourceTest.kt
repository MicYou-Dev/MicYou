// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioSourceTest {
    @Test
    fun performanceAndRawUseDistinctRecorderSources() {
        assertEquals(10, AndroidAudioSource.VoicePerformance.sourceId)
        assertEquals(9, AndroidAudioSource.Unprocessed.sourceId)
    }

    @Test
    fun savedSourceAndPickerRespectTheSameApiLevels() {
        for (api in listOf(21, 23, 24, 28, 29, 37)) {
            val expected = AndroidAudioSource.entries.filter {
                when (it) {
                    AndroidAudioSource.Unprocessed -> api >= 24
                    AndroidAudioSource.VoicePerformance -> api >= 29
                    else -> true
                }
            }
            assertEquals(expected.map { it.name }, getAudioSourceOptions(api).map { it.name })
            for (source in AndroidAudioSource.entries) {
                val actual = AndroidAudioSource.resolve(source.name, api)
                assertEquals(if (source in expected) source else AndroidAudioSource.Mic, actual)
            }
            assertEquals(AndroidAudioSource.Mic, AndroidAudioSource.resolve("unknown", api))
        }
    }
}
