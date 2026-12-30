// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioCapturePolicyTest {

    @Test
    fun aecNotRequestedReturnsInactiveWithoutCreatingEffect() {
        var created = false
        val result = initializeAecEffect(
            requested = false,
            isAvailable = { true },
            create = {
                created = true
                Any()
            },
            enable = { 0 },
            isEnabled = { true },
            release = {},
        )
        assertNull(result.effect)
        assertEquals(HardwareAecSessionStatus.Inactive, result.status)
        assertFalse(created)
    }

    @Test
    fun aecInitFailuresReturnFailedAndReleaseCreatedEffect() {
        // Unavailable
        assertEquals(
            HardwareAecSessionStatus.Failed,
            initializeAecEffect(
                requested = true,
                isAvailable = { false },
                create = { Any() },
                enable = { 0 },
                isEnabled = { true },
                release = {},
            ).status,
        )

        // create() returns null
        assertEquals(
            HardwareAecSessionStatus.Failed,
            initializeAecEffect<Any>(
                requested = true,
                isAvailable = { true },
                create = { null },
                enable = { 0 },
                isEnabled = { true },
                release = {},
            ).status,
        )

        // setEnabled returns error code
        var releasedOnError = false
        val errorResult = initializeAecEffect(
            requested = true,
            isAvailable = { true },
            create = { Any() },
            enable = { -1 },
            isEnabled = { true },
            release = { releasedOnError = true },
        )
        assertNull(errorResult.effect)
        assertEquals(HardwareAecSessionStatus.Failed, errorResult.status)
        assertTrue(releasedOnError)

        // enabled stays false
        var releasedOnFalse = false
        val disabledResult = initializeAecEffect(
            requested = true,
            isAvailable = { true },
            create = { Any() },
            enable = { 0 },
            isEnabled = { false },
            release = { releasedOnFalse = true },
        )
        assertNull(disabledResult.effect)
        assertEquals(HardwareAecSessionStatus.Failed, disabledResult.status)
        assertTrue(releasedOnFalse)

        // Exception during enable()
        var releasedOnThrow = false
        val throwResult = initializeAecEffect(
            requested = true,
            isAvailable = { true },
            create = { Any() },
            enable = { throw IllegalStateException("boom") },
            isEnabled = { true },
            release = { releasedOnThrow = true },
        )
        assertNull(throwResult.effect)
        assertEquals(HardwareAecSessionStatus.Failed, throwResult.status)
        assertTrue(releasedOnThrow)
    }

    @Test
    fun aecInitSuccessReturnsActiveEffect() {
        val fakeEffect = Any()
        var released = false
        val result = initializeAecEffect(
            requested = true,
            isAvailable = { true },
            create = { fakeEffect },
            enable = { 0 },
            isEnabled = { true },
            release = { released = true },
        )
        assertSame(fakeEffect, result.effect)
        assertEquals(HardwareAecSessionStatus.Active, result.status)
        assertFalse(released)
    }

    @Test
    fun captureRestartDetectsChangesWhileConnecting() {
        val aecOn = CaptureConfig(AndroidAudioSource.Unprocessed, enableAec = true)
        val aecOff = CaptureConfig(AndroidAudioSource.Unprocessed, enableAec = false)
        assertTrue(needsCaptureRestart(aecOn, aecOff))
        assertTrue(needsCaptureRestart(aecOff, aecOn))
        assertFalse(needsCaptureRestart(aecOn, CaptureConfig(AndroidAudioSource.Unprocessed, enableAec = true)))
        // Changing preferred source while AEC overrides it to VoiceCommunication needs no restart
        assertFalse(needsCaptureRestart(aecOn, CaptureConfig(AndroidAudioSource.Camcorder, enableAec = true)))
        // Changing preferred source when AEC is off requires a restart
        assertTrue(needsCaptureRestart(aecOff, CaptureConfig(AndroidAudioSource.Camcorder, enableAec = false)))
    }

    @Test
    fun recorderFallbackHandlesExceptionAndUninitializedAndRethrowsSecurity() {
        // Exception fallback
        val fallbackOnError = createRecorderWithFallback(
            requestedSource = AndroidAudioSource.VoiceCommunication,
            create = { src -> if (src != AndroidAudioSource.Mic) throw IllegalArgumentException("bad") else "mic" },
            isInitialized = { true },
            release = {},
        )
        assertEquals("mic", fallbackOnError.recorder)
        assertEquals(AndroidAudioSource.Mic, fallbackOnError.actualSource)

        // STATE_UNINITIALIZED fallback releases failed recorder
        val released = mutableListOf<String>()
        val fallbackOnUninit = createRecorderWithFallback(
            requestedSource = AndroidAudioSource.VoiceCommunication,
            create = { src -> if (src != AndroidAudioSource.Mic) "bad_rec" else "mic_rec" },
            isInitialized = { it == "mic_rec" },
            release = { released.add(it) },
        )
        assertEquals("mic_rec", fallbackOnUninit.recorder)
        assertEquals(AndroidAudioSource.Mic, fallbackOnUninit.actualSource)
        assertEquals(listOf("bad_rec"), released)

        // SecurityException propagates immediately
        var threwSecurity = false
        try {
            createRecorderWithFallback(
                requestedSource = AndroidAudioSource.VoiceCommunication,
                create = { throw SecurityException("denied") },
                isInitialized = { true },
                release = {},
            )
        } catch (_: SecurityException) {
            threwSecurity = true
        }
        assertTrue(threwSecurity)
    }

    @Test
    fun displayedAudioSourceReflectsFallbackAndRestoresSavedPreference() {
        // Before streaming: AEC on shows VoiceCommunication
        assertEquals(
            AndroidAudioSource.VoiceCommunication.name,
            displayedAudioSourceName("Unprocessed", enableAec = true, activeAudioSource = null),
        )
        // While streaming with fallback to Mic: show Mic even though AEC is on
        assertEquals(
            AndroidAudioSource.Mic.name,
            displayedAudioSourceName("Unprocessed", enableAec = true, activeAudioSource = AndroidAudioSource.Mic),
        )
        // After AEC turned off and session stopped: restore saved preference
        assertEquals(
            "Unprocessed",
            displayedAudioSourceName("Unprocessed", enableAec = false, activeAudioSource = null),
        )
    }
}
