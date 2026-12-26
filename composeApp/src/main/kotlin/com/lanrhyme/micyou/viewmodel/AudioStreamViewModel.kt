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

package com.lanrhyme.micyou.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.lanrhyme.micyou.audio.AndroidAudioSource
import com.lanrhyme.micyou.audio.AudioEngine
import com.lanrhyme.micyou.audio.AudioFormat
import com.lanrhyme.micyou.audio.ChannelCount
import com.lanrhyme.micyou.audio.HardwareAecSessionStatus
import com.lanrhyme.micyou.audio.SampleRate
import com.lanrhyme.micyou.audio.availableAudioFormats
import com.lanrhyme.micyou.audio.defaultAudioFormat
import com.lanrhyme.micyou.network.UDP_PORT_OFFSET
import com.lanrhyme.micyou.network.ConnectionErrorDetails
import com.lanrhyme.micyou.network.ConnectionErrorHelper
import com.lanrhyme.micyou.network.DeviceDiscoveryManager
import com.lanrhyme.micyou.network.DiscoveredDevice
import com.lanrhyme.micyou.settings.Settings
import com.lanrhyme.micyou.settings.SettingsFactory
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.util.getString
import com.lanrhyme.micyou.util.Constants
import com.lanrhyme.micyou.util.Logger
import com.lanrhyme.micyou.viewmodel.AudioStreamUiState
import java.util.concurrent.atomic.AtomicBoolean

data class AudioStreamUiState(
    val mode: ConnectionMode = ConnectionMode.Wifi,
    val transportProtocol: TransportProtocol = TransportProtocol.Both,
    val streamState: StreamState = StreamState.Idle,
    val ipAddress: String = "192.168.1.5",
    val port: String = Constants.DEFAULT_TCP_PORT.toString(),
    val errorMessage: String? = null,
    val sampleRate: SampleRate = SampleRate.Rate48000,
    val channelCount: ChannelCount = ChannelCount.Stereo,
    val audioFormat: AudioFormat = defaultAudioFormat(),
    val isMuted: Boolean = false,
    val isAutoConfig: Boolean = true,
    // Error Dialog State
    val showErrorDialog: Boolean = false,
    val errorDetails: ConnectionErrorDetails? = null,

    // UDP Warning Dialog State
    val showUdpWarningDialog: Boolean = false,

    val androidAudioSourceName: String = "Mic",
    val enableHardwareAec: Boolean = false,
    val isHardwareAecAvailable: Boolean = false,
    val aecSessionStatus: HardwareAecSessionStatus = HardwareAecSessionStatus.Inactive,
    val activeAudioSource: AndroidAudioSource? = null
)

private val AudioStreamUiState.tcpPort: Int
    get() = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: Constants.DEFAULT_TCP_PORT

// USB always connects to loopback. Wi-Fi with UDP also needs the next port after TCP.
private fun AudioStreamUiState.targetError(): Int? = when {
    mode == ConnectionMode.Usb -> null
    ipAddress.isBlank() -> R.string.errorIpAddressEmpty
    transportProtocol == TransportProtocol.Both &&
        tcpPort + UDP_PORT_OFFSET > 65535 -> R.string.errorUdpPortRange
    else -> null
}

class AudioStreamViewModel : ViewModel() {
    private val _audioEngine = AudioEngine()
    val audioEngine: AudioEngine get() = _audioEngine
    private val viewModelCoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Logger.e("AudioStreamViewModel", "Unhandled coroutine error (${throwable.javaClass.simpleName}): ${throwable.message}", throwable)
        if (throwable !is kotlinx.coroutines.CancellationException) {
            _uiState.update {
                it.copy(
                    streamState = StreamState.Error,
                    errorMessage = "${throwable.javaClass.simpleName}: ${throwable.message}",
                    showErrorDialog = true,
                    errorDetails = null
                )
            }
        }
    }
    private val auxiliaryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + viewModelCoroutineExceptionHandler)
    private val closed = AtomicBoolean(false)
    private val closeLock = Any()
    private var closeJob: Job? = null
    private val _uiState = MutableStateFlow(AudioStreamUiState())
    val uiState: StateFlow<AudioStreamUiState> = _uiState.asStateFlow()

    // 音频电平相关
    val audioLevels = _audioEngine.audioLevels

    // 设备发现
    private val discoveryManager = DeviceDiscoveryManager()
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = discoveryManager.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = discoveryManager.isDiscovering

    private val settings = SettingsFactory.getSettings()
    private var isStartStreamRequestPending = false
    private var isStopStreamRequestPending = false

    /** One-shot guard for the "connect on launch" option. */
    private var startupAutoConnectConsumed = false
    /** Incremented whenever pending auto-reconnect attempts must be abandoned. */
    private var reconnectGeneration = 0L
    private var reconnectJob: Job? = null

    init {
        loadSettings()
        setupAudioEngineObservers()
        if (_uiState.value.mode == ConnectionMode.Wifi) {
            discoveryManager.startDiscovery()
        }
    }

    private fun loadSettings() {
        val savedModeName = settings.getString("connection_mode", ConnectionMode.Wifi.name)
    val savedMode = when (savedModeName) {
            "WifiUdp" -> ConnectionMode.Wifi
            else -> try { ConnectionMode.valueOf(savedModeName) } catch(e: Exception) { ConnectionMode.Wifi }
        }
        val effectiveMode = savedMode
        val savedProtocolName = settings.getString("transport_protocol", TransportProtocol.Both.name)
        val savedProtocol = try { TransportProtocol.valueOf(savedProtocolName) } catch(e: Exception) { TransportProtocol.Both }
    val savedIp = settings.getString("ip_address", "192.168.1.5")
    val savedPort = settings.getString("port", Constants.DEFAULT_TCP_PORT.toString())
    val savedSampleRateName = settings.getString("sample_rate", SampleRate.Rate48000.name)
    val savedSampleRate = try { SampleRate.valueOf(savedSampleRateName) } catch(e: Exception) { SampleRate.Rate48000 }
    val savedChannelCountName = settings.getString("channel_count", ChannelCount.Stereo.name)
    val savedChannelCount = try { ChannelCount.valueOf(savedChannelCountName) } catch(e: Exception) { ChannelCount.Stereo }
    val savedAudioFormatName = settings.getString("audio_format", defaultAudioFormat().name)
    val savedAudioFormat = try { AudioFormat.valueOf(savedAudioFormatName) } catch(e: Exception) { defaultAudioFormat() }
    // 校验已保存的格式在当前设备是否可用，不可用则回退到安全默认值
    val effectiveAudioFormat = if (availableAudioFormats().contains(savedAudioFormat)) savedAudioFormat else defaultAudioFormat()

        val savedSource = AndroidAudioSource.resolve(settings.getString("android_audio_source", "Mic"))
        val savedIsAutoConfig = settings.getBoolean("is_auto_config", true)
        val aecAvailable = AudioEngine.isHardwareAecAvailable()
        val savedEnableHardwareAec = settings.getBoolean("enable_hardware_aec", false) && aecAvailable

        _uiState.update {
            it.copy(
                mode = effectiveMode,
                transportProtocol = savedProtocol,
                ipAddress = savedIp,
                port = savedPort,
                sampleRate = savedSampleRate,
                channelCount = savedChannelCount,
                audioFormat = effectiveAudioFormat,
                androidAudioSourceName = savedSource.name,
                isAutoConfig = savedIsAutoConfig,
                enableHardwareAec = savedEnableHardwareAec,
                isHardwareAecAvailable = aecAvailable
            )
        }

        _audioEngine.setAudioSource(savedSource)
        _audioEngine.setEnableAec(savedEnableHardwareAec)

        // Apply auto config on startup if enabled
        if (savedIsAutoConfig) {
            applyAutoConfig()
        }
    }

    private fun setupAudioEngineObservers() {
        auxiliaryScope.launch {
            _audioEngine.streamState.collect { state ->
                val previous = _uiState.value.streamState
                _uiState.update { it.copy(streamState = state) }
                // An unexpected disconnect (or a failed attempt) surfaces as Error; a
                // user stop ends in Idle, which must disarm the retry loop instead.
                when (state) {
                    StreamState.Error -> if (previous != StreamState.Error) scheduleAutoReconnect()
                    StreamState.Idle -> if (previous != StreamState.Idle) cancelAutoReconnect()
                    StreamState.Connecting, StreamState.Streaming -> Unit
                }
            }
        }

        auxiliaryScope.launch {
            _audioEngine.lastError.collect { error ->
                if (error == "UDP_AUDIO_WARNING") {
                    _uiState.update { it.copy(showUdpWarningDialog = true) }
                } else {
                    _uiState.update { it.copy(errorMessage = error) }
                }
            }
        }

        auxiliaryScope.launch {
            _audioEngine.isMuted.collect { muted ->
                _uiState.update { it.copy(isMuted = muted) }
            }
        }

        auxiliaryScope.launch {
            _audioEngine.aecSessionStatus.collect { status ->
                _uiState.update { it.copy(aecSessionStatus = status) }
            }
        }

        auxiliaryScope.launch {
            _audioEngine.activeAudioSource.collect { source ->
                _uiState.update { it.copy(activeAudioSource = source) }
            }
        }

        // Auto-start handled via MainViewModel
    }

    private fun applyAutoConfig() {
        setSampleRate(SampleRate.Rate48000)
        setChannelCount(ChannelCount.Stereo)
        setAudioFormat(AudioFormat.PCM_16BIT)
    }

    fun toggleStream() {
        if (_uiState.value.streamState == StreamState.Streaming || _uiState.value.streamState == StreamState.Connecting) {
            stopStream()
        } else {
            startStream()
        }
    }

    fun toggleMute() {
        // Flip on the engine, the single source of truth, so the floating
        // overlay and the in-app button cannot overwrite each other with a
        // stale snapshot of the UI state.
        _audioEngine.toggleMute()
    }

    fun startStream() {
        if (isStartStreamRequestPending ||
            isStopStreamRequestPending ||
            _uiState.value.streamState == StreamState.Streaming ||
            _uiState.value.streamState == StreamState.Connecting
        ) {
            Logger.d("AudioStreamViewModel", "Start stream request ignored: already starting or running")
            return
        }

        isStartStreamRequestPending = true
        // A manual start supersedes any armed auto-reconnect loop.
        cancelAutoReconnect()
        auxiliaryScope.launch {
            try {
                startStreamInternal()
            } finally {
                isStartStreamRequestPending = false
            }
        }
    }

    private suspend fun startStreamInternal(autoReconnectAttempt: Boolean = false) {
        Logger.i("AudioStreamViewModel", "Starting stream")
        val target = _uiState.value
        val mode = target.mode
        val ip = target.ipAddress.trim()
        val port = target.tcpPort
        target.targetError()?.let { error ->
            val message = getString(error)
            _uiState.update {
                it.copy(
                    streamState = StreamState.Error,
                    errorMessage = message,
                    errorDetails = null,
                    showErrorDialog = !autoReconnectAttempt
                )
            }
            return
        }

        val sampleRate = target.sampleRate
        val channelCount = target.channelCount
        val audioFormat = target.audioFormat

        _uiState.update { it.copy(streamState = StreamState.Connecting, errorMessage = null, showErrorDialog = false, errorDetails = null) }

        try {
            Logger.d("AudioStreamViewModel", "Calling _audioEngine.start()")
            _audioEngine.start(ip, port, mode, true, sampleRate, channelCount, audioFormat, target.transportProtocol)
            Logger.i("AudioStreamViewModel", "Stream started successfully")
        } catch (e: kotlinx.coroutines.CancellationException) {
            Logger.i("AudioStreamViewModel", "Stream start cancelled by user")
            return
        } catch (t: Throwable) {
            // ⚠️ 捕获 Throwable（包含 NoSuchMethodError/NoClassDefFoundError 等 Error）
            Logger.e("AudioStreamViewModel", "Failed to start stream (catch Throwable): ${t.javaClass.name}", t)

            val cause = if (t is Exception) t else Exception("${t.javaClass.simpleName}: ${t.message}", t)
            val errorType = ConnectionErrorHelper.analyzeError(cause, mode)
            val rawMessage = when (t) {
                is NoSuchMethodError -> "Incompatible system API (NoSuchMethodError): ${t.message}"
                is NoClassDefFoundError -> "Missing runtime class (NoClassDefFoundError): ${t.message}"
                else -> t.message ?: "Unknown error"
            }
            val errorDetails = ConnectionErrorHelper.generateErrorDetails(
                type = errorType,
                originalMessage = rawMessage,
                mode = mode,
                port = port,
                ip = ip
            )

            _uiState.update {
                it.copy(
                    streamState = StreamState.Error,
                    errorMessage = errorDetails.localizedMessage,
                    showErrorDialog = !autoReconnectAttempt,
                    errorDetails = errorDetails
                )
            }
            return
        }
    }

    fun stopStream() {
        Logger.i("AudioStreamViewModel", "Stopping stream")
        // An explicit stop must win over any pending retry.
        cancelAutoReconnect()
        if (isStopStreamRequestPending) {
            Logger.d("AudioStreamViewModel", "Stop stream request ignored: stop already pending")
            return
        }
        isStopStreamRequestPending = true
        auxiliaryScope.launch {
            try {
                _audioEngine.stopAndWait()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("AudioStreamViewModel", "Failed to stop stream", e)
            } finally {
                isStopStreamRequestPending = false
            }
        }
    }

    fun setMode(mode: ConnectionMode) {
        Logger.i("AudioStreamViewModel", "Setting connection mode to $mode")

        val current = _uiState.value

        val updatedPort = when (mode) {
            ConnectionMode.Usb -> {
                val parsed = current.port.toIntOrNull()
                if (parsed == null || parsed <= 0) Constants.DEFAULT_TCP_PORT.toString() else current.port
            }
            else -> current.port
        }

        // Auto-configure if enabled
        if (current.isAutoConfig) {
            applyAutoConfig()
        }

        _uiState.update { it.copy(mode = mode, port = updatedPort) }
        settings.putString("connection_mode", mode.name)

        // Manage discovery lifecycle based on mode
        if (mode == ConnectionMode.Wifi) {
            discoveryManager.startDiscovery()
        } else {
            discoveryManager.stopDiscovery()
        }
        if (updatedPort != current.port) {
            settings.putString("port", updatedPort)
        }
    }

    private fun restartStreamIfRunning(reason: String) {
        val wasRunning = _uiState.value.streamState == StreamState.Streaming || _uiState.value.streamState == StreamState.Connecting
        if (wasRunning && !isStartStreamRequestPending) {
            isStartStreamRequestPending = true
            auxiliaryScope.launch {
                try {
                    _audioEngine.stopAndWait()
                    startStreamInternal()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.e("AudioStreamViewModel", "Failed to restart stream after $reason", e)
                } finally {
                    isStartStreamRequestPending = false
                }
            }
        }
    }

    fun setTransportProtocol(protocol: TransportProtocol) {
        if (_uiState.value.transportProtocol == protocol) return
        Logger.i("AudioStreamViewModel", "Setting transport protocol to $protocol")
        _uiState.update { it.copy(transportProtocol = protocol) }
        settings.putString("transport_protocol", protocol.name)
        restartStreamIfRunning("transport protocol change")
    }

    fun setIp(ip: String, restartStream: Boolean = false) {
        Logger.d("AudioStreamViewModel", "Setting IP to $ip, restartStream=$restartStream")
        val wasRunning = _uiState.value.streamState == StreamState.Streaming || _uiState.value.streamState == StreamState.Connecting

        _uiState.update {
            it.copy(
                ipAddress = ip
            )
        }
        if (ip.isNotBlank()) {
            settings.putString("ip_address", ip.trim())
        }

        // 如果要求重启流（IP 切换时），先停止再启动
        if (restartStream && wasRunning && ip.isNotBlank()) {
            restartStreamIfRunning("IP change")
        }
    }

    fun setPort(port: String) {
        // 允许空字符串，以便用户重新输入
        if (port.isBlank()) {
            _uiState.update { it.copy(port = "") }
            return
        }

        // 验证端口输入是否为数字且在有效范围内
        val portInt = port.toIntOrNull()
        if (portInt != null && portInt in 1..65535) {
            Logger.d("AudioStreamViewModel", "Setting port to $port")
            _uiState.update { it.copy(port = port) }
            settings.putString("port", port)
        } else {
            Logger.d("AudioStreamViewModel", "Invalid port input ignored: $port")
            // 如果是非数字字符，我们不更新状态，保持原样
        }
    }

    fun setSampleRate(rate: SampleRate) {
        if (_uiState.value.sampleRate == rate) return
        _uiState.update { it.copy(sampleRate = rate) }
        settings.putString("sample_rate", rate.name)
        restartStreamIfRunning("sample rate change")
    }

    fun setChannelCount(count: ChannelCount) {
        if (_uiState.value.channelCount == count) return
        _uiState.update { it.copy(channelCount = count) }
        settings.putString("channel_count", count.name)
        restartStreamIfRunning("channel count change")
    }

    fun setAudioFormat(format: AudioFormat) {
        if (_uiState.value.audioFormat == format) return
        _uiState.update { it.copy(audioFormat = format) }
        settings.putString("audio_format", format.name)
        restartStreamIfRunning("audio format change")
    }

    fun setAndroidAudioSource(sourceName: String) {
        val source = AndroidAudioSource.resolve(sourceName)
        _uiState.update { it.copy(androidAudioSourceName = source.name) }
        settings.putString("android_audio_source", source.name)
        _audioEngine.setAudioSource(source)
    }

    fun setEnableHardwareAec(enabled: Boolean) {
        if (enabled && !_uiState.value.isHardwareAecAvailable) return
        _uiState.update { it.copy(enableHardwareAec = enabled) }
        settings.putBoolean("enable_hardware_aec", enabled)
        _audioEngine.setEnableAec(enabled)
    }

    fun setAutoConfig(enabled: Boolean) {
        _uiState.update { it.copy(isAutoConfig = enabled) }
        settings.putBoolean("is_auto_config", enabled)
        if (enabled) {
            applyAutoConfig()
        }
    }

    fun dismissErrorDialog() {
        _uiState.update {
            // No connection was attempted for an invalid target. Don't leave a stale error on the console.
            if (it.streamState == StreamState.Error && it.errorDetails == null && it.targetError() != null) {
                it.copy(streamState = StreamState.Idle, errorMessage = null, showErrorDialog = false)
            } else {
                it.copy(showErrorDialog = false)
            }
        }
    }

    fun dismissUdpWarningDialog() {
        _uiState.update { it.copy(showUdpWarningDialog = false) }
    }

    fun retryAfterError() {
        dismissErrorDialog()
        startStream()
    }

    // ---- Startup auto connect / auto reconnect -------------------------------
    // Both options read SharedPreferences on demand so toggling them in Settings
    // takes effect without recreating the ViewModel.

    /** Called by the Activity once RECORD_AUDIO is granted at launch. */
    fun onStartupPermissionsGranted() {
        if (startupAutoConnectConsumed) return
        startupAutoConnectConsumed = true
        if (settings.getBoolean("auto_start", false)) {
            Logger.i("AudioStreamViewModel", "Auto start is on: connecting at launch")
            startStream()
        }
    }

    /** Cancel a pending retry immediately when the option is switched off. */
    fun onAutoReconnectChanged() {
        if (!autoReconnectEnabled()) {
            cancelAutoReconnect()
        } else if (_uiState.value.streamState == StreamState.Error) {
            // Switched on while already disconnected: start retrying right away.
            scheduleAutoReconnect()
        }
    }

    private fun autoReconnectEnabled(): Boolean =
        settings.getBoolean("auto_reconnect", false)

    private fun isStreamActive(): Boolean {
        // The engine is authoritative: the uiState mirror is collected
        // asynchronously and can still read Connecting right after a success.
        val state = _audioEngine.currentStreamState()
        return state == StreamState.Streaming || state == StreamState.Connecting
    }

    private fun cancelAutoReconnect() {
        reconnectGeneration++
        reconnectJob?.cancel()
        reconnectJob = null
    }

    /**
     * A disconnect (or a failed attempt) arrives as [StreamState.Error]. Retry
     * `reconnect_retry_count` times every `reconnect_interval_seconds`; when
     * `reconnect_periodic_minutes` is not Off, repeat the same burst after that
     * many minutes until the user stops or the connection comes back.
     */
    private fun scheduleAutoReconnect() {
        if (!autoReconnectEnabled()) return
        if (reconnectJob?.isActive == true) return
        val generation = ++reconnectGeneration
        reconnectJob = auxiliaryScope.launch {
            runAutoReconnectLoop(generation)
        }
    }

    private suspend fun runAutoReconnectLoop(generation: Long) {
        val retries = settings.getInt("reconnect_retry_count", 5).coerceIn(1, 20)
        val intervalMs = settings.getInt("reconnect_interval_seconds", 5).coerceIn(1, 120) * 1000L
        val periodicMinutes = settings.getInt("reconnect_periodic_minutes", 5).coerceIn(0, 60)
        val periodicText =
            if (periodicMinutes > 0) "then every $periodicMinutes min" else "no periodic retry"
        Logger.i(
            "AudioStreamViewModel",
            "Auto reconnect armed: $retries attempt(s), ${intervalMs / 1000}s apart, $periodicText"
        )

        var round = 0
        while (reconnectGeneration == generation && autoReconnectEnabled()) {
            round++
            if (round > 1) {
                if (periodicMinutes <= 0) break
                delay(periodicMinutes * 60_000L)
                if (reconnectGeneration != generation || !autoReconnectEnabled()) break
            }

            var attempt = 0
            var connected = false
            while (attempt < retries && reconnectGeneration == generation && autoReconnectEnabled()) {
                if (isStreamActive()) {
                    connected = true
                    break
                }
                // The saved target can never connect; stop instead of looping on it.
                if (_uiState.value.targetError() != null) break

                delay(intervalMs)
                if (reconnectGeneration != generation) break
                if (isStreamActive()) {
                    connected = true
                    break
                }

                attempt++
                Logger.i("AudioStreamViewModel", "Auto reconnect attempt $attempt/$retries (round $round)")
                try {
                    startStreamInternal(autoReconnectAttempt = true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w("AudioStreamViewModel", "Auto reconnect attempt $attempt failed: ${e.message}")
                }
                if (_audioEngine.currentStreamState() == StreamState.Streaming) {
                    connected = true
                    break
                }
            }

            if (connected) {
                Logger.i("AudioStreamViewModel", "Auto reconnect succeeded")
                break
            }
            if (_uiState.value.targetError() != null) break
        }

        if (reconnectGeneration == generation) {
            reconnectJob = null
            // Retries are silent; after giving up (or when the periodic retry is
            // Off) surface the last error so the user can act on it.
            if (!isStreamActive() && _uiState.value.streamState == StreamState.Error) {
                _uiState.update { it.copy(showErrorDialog = it.errorMessage != null) }
            }
        }
    }

    fun close(): Job = synchronized(closeLock) {
        closeJob?.let { return@synchronized it }
        closed.set(true)
        discoveryManager.stopDiscovery()
        val engineCloseJob = _audioEngine.close()
        auxiliaryScope.cancel()
        closeJob = engineCloseJob
        engineCloseJob
    }

    override fun onCleared() {
        close()
        super.onCleared()
    }

    fun startDiscovery() {
        discoveryManager.startDiscovery()
    }
    fun stopDiscovery() {
        discoveryManager.stopDiscovery()
    }
    fun restartDiscovery() {
        discoveryManager.stopDiscovery()
        discoveryManager.startDiscovery()
    }

}
