// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.audio

enum class HardwareAecSessionStatus {
    Inactive,
    Active,
    Failed,
}

internal data class CaptureConfig(
    val preferredSource: AndroidAudioSource,
    val enableAec: Boolean,
) {
    val requestedSource: AndroidAudioSource
        get() = if (enableAec) AndroidAudioSource.VoiceCommunication else preferredSource
}

internal fun needsCaptureRestart(active: CaptureConfig, latest: CaptureConfig): Boolean =
    active.enableAec != latest.enableAec || active.requestedSource != latest.requestedSource

internal data class SessionCaptureResult<R>(
    val recorder: R,
    val actualSource: AndroidAudioSource,
)

internal fun <R> createRecorderWithFallback(
    requestedSource: AndroidAudioSource,
    create: (AndroidAudioSource) -> R,
    isInitialized: (R) -> Boolean,
    release: (R) -> Unit,
    onFallback: (AndroidAudioSource, String) -> Unit = { _, _ -> },
): SessionCaptureResult<R> {
    val candidate = try {
        create(requestedSource)
    } catch (e: SecurityException) {
        throw e
    } catch (e: Exception) {
        if (requestedSource == AndroidAudioSource.Mic) throw e
        onFallback(requestedSource, e.message ?: e::class.java.simpleName)
        null
    }

    if (candidate != null && (isInitialized(candidate) || requestedSource == AndroidAudioSource.Mic)) {
        return SessionCaptureResult(candidate, requestedSource)
    }

    if (candidate != null) {
        onFallback(requestedSource, "STATE_UNINITIALIZED")
        try {
            release(candidate)
        } catch (_: Exception) {
        }
    }

    return SessionCaptureResult(create(AndroidAudioSource.Mic), AndroidAudioSource.Mic)
}

internal data class AecInitResult<T>(
    val effect: T?,
    val status: HardwareAecSessionStatus,
)

internal fun <T> initializeAecEffect(
    requested: Boolean,
    isAvailable: () -> Boolean,
    create: () -> T?,
    enable: (T) -> Int,
    isEnabled: (T) -> Boolean,
    release: (T) -> Unit,
    onFailure: (String) -> Unit = {},
): AecInitResult<T> {
    if (!requested) {
        return AecInitResult(null, HardwareAecSessionStatus.Inactive)
    }
    var effect: T? = null
    return try {
        if (!isAvailable()) {
            onFailure("AcousticEchoCanceler not available")
            return AecInitResult(null, HardwareAecSessionStatus.Failed)
        }
        effect = create()
        if (effect == null) {
            onFailure("AcousticEchoCanceler.create returned null")
            return AecInitResult(null, HardwareAecSessionStatus.Failed)
        }
        val status = enable(effect)
        if (status != 0 || !isEnabled(effect)) {
            onFailure("setEnabled returned status=$status, enabled=${isEnabled(effect)}")
            try {
                release(effect)
            } catch (_: Exception) {
            }
            return AecInitResult(null, HardwareAecSessionStatus.Failed)
        }
        AecInitResult(effect, HardwareAecSessionStatus.Active)
    } catch (t: Throwable) {
        effect?.let {
            try {
                release(it)
            } catch (_: Exception) {
            }
        }
        onFailure(t.message ?: t::class.java.simpleName)
        AecInitResult(null, HardwareAecSessionStatus.Failed)
    }
}

internal fun displayedAudioSourceName(
    savedSourceName: String,
    enableAec: Boolean,
    activeAudioSource: AndroidAudioSource?,
): String = when {
    activeAudioSource != null -> activeAudioSource.name
    enableAec -> AndroidAudioSource.VoiceCommunication.name
    else -> savedSourceName
}
