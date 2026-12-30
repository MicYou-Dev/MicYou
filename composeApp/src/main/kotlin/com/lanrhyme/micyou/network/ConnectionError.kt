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

package com.lanrhyme.micyou.network

import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.util.Constants
import com.lanrhyme.micyou.util.getString
import com.lanrhyme.micyou.viewmodel.ConnectionMode

enum class ConnectionErrorType {
    NetworkTimeout,
    NetworkUnreachable,
    ConnectionRefused,
    PermissionDenied,
    HandshakeFailed,
    UdpPortBlocked,
    AudioDeviceError,
    UnknownError,
}

data class ConnectionErrorDetails(
    val type: ConnectionErrorType,
    val originalMessage: String,
    val localizedTitle: String,
    val localizedMessage: String,
    val recoverySuggestions: List<String> = emptyList(),
)

object ConnectionErrorHelper {

    fun analyzeError(exception: Exception, @Suppress("UNUSED_PARAMETER") mode: ConnectionMode): ConnectionErrorType {
        val message = exception.message ?: ""
        return when {
            message.contains("timeout", ignoreCase = true) -> ConnectionErrorType.NetworkTimeout
            message.contains("refused", ignoreCase = true) -> ConnectionErrorType.ConnectionRefused
            message.contains("unreachable", ignoreCase = true) ||
                message.contains("no route to host", ignoreCase = true) -> ConnectionErrorType.NetworkUnreachable
            message.contains("permission", ignoreCase = true) ||
                message.contains("access denied", ignoreCase = true) ||
                message.contains("privilege", ignoreCase = true) -> ConnectionErrorType.PermissionDenied
            message.contains("handshake", ignoreCase = true) -> ConnectionErrorType.HandshakeFailed
            message.contains("audio", ignoreCase = true) -> ConnectionErrorType.AudioDeviceError
            message.contains("udp", ignoreCase = true) -> ConnectionErrorType.UdpPortBlocked
            else -> ConnectionErrorType.UnknownError
        }
    }

    fun generateErrorDetails(
        type: ConnectionErrorType,
        originalMessage: String,
        mode: ConnectionMode,
        port: Int? = null,
        ip: String? = null,
    ): ConnectionErrorDetails {
        return when (type) {
            ConnectionErrorType.NetworkTimeout -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorNetworkTimeoutTitle),
                localizedMessage = getString(R.string.errorNetworkTimeoutMessage),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionCheckNetwork),
                    getString(R.string.errorSuggestionCheckTargetRunning),
                    getString(R.string.errorSuggestionTryDifferentPort),
                ),
            )

            ConnectionErrorType.ConnectionRefused -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorConnectionRefusedTitle),
                localizedMessage = if (mode == ConnectionMode.Wifi) {
                    String.format(getString(R.string.errorConnectionRefusedWifiMessage), ip ?: "")
                } else {
                    getString(R.string.errorConnectionRefusedMessage)
                },
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionCheckServerRunning),
                    getString(R.string.errorSuggestionCheckServerConfig),
                ),
            )

            ConnectionErrorType.NetworkUnreachable -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorNetworkUnreachableTitle),
                localizedMessage = String.format(getString(R.string.errorNetworkUnreachableMessage), ip ?: ""),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionCheckNetworkConnection),
                    getString(R.string.errorSuggestionVerifyIpAddress),
                    getString(R.string.errorSuggestionCheckWifiConnected),
                ),
            )

            ConnectionErrorType.PermissionDenied -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorPermissionDeniedTitle),
                localizedMessage = getString(R.string.errorPermissionDeniedMessage),
                recoverySuggestions = listOf(getString(R.string.errorSuggestionCheckSettings)),
            )

            ConnectionErrorType.HandshakeFailed -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorHandshakeFailedTitle),
                localizedMessage = getString(R.string.errorHandshakeFailedMessage),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionVersionMatch),
                    getString(R.string.errorSuggestionRestartApp),
                ),
            )

            ConnectionErrorType.AudioDeviceError -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorAudioDeviceTitle),
                localizedMessage = getString(R.string.errorAudioDeviceMessage),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionCheckAudioDevice),
                    getString(R.string.errorSuggestionRestartApp),
                ),
            )

            ConnectionErrorType.UdpPortBlocked -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorUdpPortBlockedTitle),
                localizedMessage = getString(
                    R.string.errorUdpPortBlockedMessage,
                    port?.let { calculateUdpPort(it) } ?: Constants.DEFAULT_UDP_PORT,
                ),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionCheckNetwork),
                    getString(R.string.errorSuggestionRestartApp),
                ),
            )

            ConnectionErrorType.UnknownError -> ConnectionErrorDetails(
                type = type,
                originalMessage = originalMessage,
                localizedTitle = getString(R.string.errorUnknownTitle),
                localizedMessage = String.format(getString(R.string.errorUnknownMessage), originalMessage),
                recoverySuggestions = listOf(
                    getString(R.string.errorSuggestionRestartApp),
                    getString(R.string.errorSuggestionCheckLogs),
                ),
            )
        }
    }
}
