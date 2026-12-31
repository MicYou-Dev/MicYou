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
import com.lanrhyme.micyou.R

import android.content.Intent
import android.media.AudioRecord
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readFully
import io.ktor.utils.io.readInt
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writeInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import io.github.jaredmdobson.concentus.OpusApplication
import io.github.jaredmdobson.concentus.OpusEncoder
import java.io.EOFException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import com.lanrhyme.micyou.network.AudioPacketMessage
import com.lanrhyme.micyou.network.AudioPacketMessageOrdered
import com.lanrhyme.micyou.network.CLIENT_PLATFORM
import com.lanrhyme.micyou.network.CODEC_OPUS
import com.lanrhyme.micyou.network.ConnectMessage
import com.lanrhyme.micyou.network.HANDSHAKE_CLIENT
import com.lanrhyme.micyou.network.HANDSHAKE_SERVER
import com.lanrhyme.micyou.network.calculateUdpPort
import com.lanrhyme.micyou.network.MessageWrapper
import com.lanrhyme.micyou.network.MAX_CONTROL_PAYLOAD_SIZE
import com.lanrhyme.micyou.network.PACKET_MAGIC
import com.lanrhyme.micyou.network.UDP_CUSTOM_HEADER_SIZE
import com.lanrhyme.micyou.network.UDP_MAX_DATAGRAM_SIZE
import com.lanrhyme.micyou.network.UDP_PACKET_MAGIC
import com.lanrhyme.micyou.network.UDP_PCM_PAYLOAD_SIZE
import com.lanrhyme.micyou.service.AudioService
import com.lanrhyme.micyou.util.Constants
import com.lanrhyme.micyou.util.ContextHelper
import com.lanrhyme.micyou.util.getString
import com.lanrhyme.micyou.util.Logger
import com.lanrhyme.micyou.viewmodel.ConnectionMode
import com.lanrhyme.micyou.viewmodel.StreamState
import com.lanrhyme.micyou.viewmodel.TransportProtocol
import com.lanrhyme.micyou.network.hasControlMessage
import com.lanrhyme.micyou.network.MuteMessage
import com.lanrhyme.micyou.network.PluginMessage
import com.lanrhyme.micyou.network.PongMessage
internal suspend fun awaitJobWithin(job: Job, timeoutMs: Long): Boolean =
    withTimeoutOrNull(timeoutMs) {
        job.join()
        true
    } == true

internal enum class AudioReadStatus { Data, Waiting, Failed, Stalled }

/** libopus 支持的采样率；44.1kHz 不在其中，捕获时会映射到 48kHz。 */
private val OPUS_SAMPLE_RATES = intArrayOf(8000, 12000, 16000, 24000, 48000)

internal fun classifyAudioRead(
    readCount: Int,
    lastSuccessfulReadMs: Long,
    nowMs: Long,
    stallTimeoutMs: Long
): AudioReadStatus = when {
    readCount < 0 -> AudioReadStatus.Failed
    readCount > 0 -> AudioReadStatus.Data
    nowMs - lastSuccessfulReadMs >= stallTimeoutMs -> AudioReadStatus.Stalled
    else -> AudioReadStatus.Waiting
}

/** Process-wide single-owner state machine for a native resource. */
internal class RecorderOwnerGate<T : Any> {
    internal sealed interface State<T : Any> {
        data class Creating<T : Any>(
            val token: Any,
            val completion: CompletableDeferred<Unit>
        ) : State<T>
        data class Active<T : Any>(val resource: T) : State<T>
        data class Teardown<T : Any>(
            val resource: T,
            val completion: CompletableDeferred<Unit>
        ) : State<T>
    }

    internal sealed interface TeardownResult {
        data class Started(val completion: CompletableDeferred<Unit>) : TeardownResult
        data class Existing(val completion: CompletableDeferred<Unit>) : TeardownResult
        data class Rejected(val ownerIsActive: Boolean) : TeardownResult
    }

    private val lock = Any()
    private var owner: State<T>? = null

    fun create(
        blockedMessage: () -> String,
        discard: (T) -> Unit = {},
        factory: () -> T
    ): T {
        val token = Any()
        val completion = CompletableDeferred<Unit>()
        synchronized(lock) {
            check(owner == null, blockedMessage)
            owner = State.Creating(token, completion)
        }

        val resource = try {
            factory()
        } catch (failure: Throwable) {
            synchronized(lock) {
                val current = owner
                if (current is State.Creating && current.token === token) {
                    owner = null
                    current.completion.completeExceptionally(failure)
                }
            }
            throw failure
        }

        val installed = synchronized(lock) {
            val current = owner
            if (current is State.Creating && current.token === token) {
                owner = State.Active(resource)
                current.completion.complete(Unit)
                true
            } else {
                false
            }
        }
        if (!installed) {
            discard(resource)
            throw IllegalStateException("Recorder owner changed while the resource was being created")
        }
        return resource
    }

    fun beginTeardown(resource: T): TeardownResult = synchronized(lock) {
        when (val current = owner) {
            is State.Creating -> TeardownResult.Rejected(ownerIsActive = false)
            is State.Active -> {
                if (current.resource !== resource) {
                    TeardownResult.Rejected(ownerIsActive = true)
                } else {
                    val completion = CompletableDeferred<Unit>()
                    owner = State.Teardown(resource, completion)
                    TeardownResult.Started(completion)
                }
            }
            is State.Teardown -> {
                if (current.resource === resource) {
                    TeardownResult.Existing(current.completion)
                } else {
                    TeardownResult.Rejected(ownerIsActive = false)
                }
            }
            null -> TeardownResult.Rejected(ownerIsActive = false)
        }
    }

    fun completeTeardown(resource: T, completion: CompletableDeferred<Unit>) {
        synchronized(lock) {
            val current = owner
            if (current is State.Teardown &&
                current.resource === resource && current.completion === completion
            ) {
                owner = null
                completion.complete(Unit)
            }
        }
    }
}

/** Associates the globally visible engine with the exact session and recorder it owns. */
internal class ActiveEngineOwner<E : Any, R : Any> {
    private data class Entry<E : Any, R : Any>(
        val engine: WeakReference<E>,
        val session: Any,
        val owner: R
    )

    private val lock = Any()
    private var entry: Entry<E, R>? = null

    fun publish(engine: E, session: Any, owner: R) = synchronized(lock) {
        entry = Entry(WeakReference(engine), session, owner)
    }

    fun get(): E? = synchronized(lock) { entry?.engine?.get() }

    fun isCurrent(engine: E, session: Any, owner: R): Boolean = synchronized(lock) {
        val current = entry
        current?.engine?.get() === engine && current.session === session && current.owner === owner
    }

    fun clearIfCurrent(engine: E, session: Any, owner: R): Boolean = synchronized(lock) {
        val current = entry
        if (current?.engine?.get() === engine && current.session === session && current.owner === owner) {
            entry = null
            true
        } else {
            false
        }
    }
}

class AudioEngine constructor() {
    companion object {
        private const val MAX_UDP_CONSECUTIVE_FAILURES = 500
        private const val HEARTBEAT_TIMEOUT_MS = 5000L
        private const val AUDIO_READ_STALL_TIMEOUT_MS = 5000L
        private const val AUDIO_READ_IDLE_DELAY_MS = 5L
        private const val STOP_TIMEOUT_MS = 5000L
        private const val CLOSE_FINAL_WAIT_MS = 15000L
        private const val FEC_GROUP_SIZE = 12 // 每 12 个包生成一个 FEC 包（约 87ms @44100Hz）
        private const val RECORDER_TEARDOWN_BLOCKED_ERROR =
            "Native audio recorder teardown is still in progress; restart the app process to recover"
        private val sessionCounter = AtomicLong(System.currentTimeMillis().coerceAtLeast(1L))
        private val recorderOwnerGate = RecorderOwnerGate<AudioRecord>()

        /**
         * AudioRecord.stop() can remain blocked in native code indefinitely. The process gate keeps
         * a hard upper bound of one detached worker and one retained recorder across AudioEngine
         * instances. The worker closure contains only the recorder snapshot and completion signal.
         */
        private fun stopAndReleaseRecorderAsync(recorder: AudioRecord?): CompletableDeferred<Unit>? {
            if (recorder == null) return null
            return when (val teardown = recorderOwnerGate.beginTeardown(recorder)) {
                is RecorderOwnerGate.TeardownResult.Existing -> teardown.completion
                is RecorderOwnerGate.TeardownResult.Rejected -> {
                    val failure = IllegalStateException(
                        "Recorder teardown rejected because the process owner does not match"
                    )
                    val isStarted = try {
                        recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING
                    } catch (e: Exception) {
                        Logger.e("AudioEngine", "Fatal recorder owner mismatch with unknown recorder state", e)
                        true
                    }
                    if (!isStarted) {
                        try {
                            recorder.release()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to release rejected unstarted recorder: ${e.message}")
                        }
                    } else {
                        Logger.e(
                            "AudioEngine",
                            "Fatal recorder owner mismatch: refusing to start a second stop thread",
                            failure
                        )
                    }
                    CompletableDeferred<Unit>().also { it.completeExceptionally(failure) }
                }
                is RecorderOwnerGate.TeardownResult.Started -> {
                    val completion = teardown.completion
                    Thread({
                        try {
                            recorder.stop()
                        } catch (_: Exception) {
                        }
                        try {
                            recorder.release()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to release recorder: ${e.message}")
                        } finally {
                            recorderOwnerGate.completeTeardown(recorder, completion)
                        }
                    }, "AudioRecord-stop").apply {
                        isDaemon = true
                        start()
                    }
                    completion
                }
            }
        }

        private val activeEngineOwner = ActiveEngineOwner<AudioEngine, AudioRecord>()

        private fun getActiveEngine(): AudioEngine? = activeEngineOwner.get()

        fun requestDisconnectFromNotification() {
            getActiveEngine()?.stop()
        }

        fun isStreaming(): Boolean {
            val state = getActiveEngine()?.currentStreamState()
            return state == StreamState.Streaming || state == StreamState.Connecting
        }

        /**
         * Entry points for surfaces that live outside the ViewModel (the
         * floating mute overlay and the foreground service). They act on the
         * process-wide active engine and return null when there is none.
         */
        fun currentMuted(): Boolean = getActiveEngine()?.currentMuteState() ?: false

        fun observeMute(): Flow<Boolean>? = getActiveEngine()?.isMuted

        fun observeStreamState(): Flow<StreamState>? = getActiveEngine()?.streamState

        fun toggleMuteFromExternal(): Boolean? = getActiveEngine()?.toggleMute()

        fun isHardwareAecAvailable(): Boolean = try {
            AcousticEchoCanceler.isAvailable()
        } catch (_: Throwable) {
            false
        }
    }
    private val _state = MutableStateFlow(StreamState.Idle)
    val streamState: Flow<StreamState> = _state

    fun currentStreamState(): StreamState = _state.value
    private val _audioLevels = MutableStateFlow(0f)
    val audioLevels: Flow<Float> = _audioLevels

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: Flow<String?> = _lastError

    private val _isMuted = MutableStateFlow(false)
    val isMuted: Flow<Boolean> = _isMuted

    private val _aecSessionStatus = MutableStateFlow(HardwareAecSessionStatus.Inactive)
    val aecSessionStatus: Flow<HardwareAecSessionStatus> = _aecSessionStatus

    private val _activeAudioSource = MutableStateFlow<AndroidAudioSource?>(null)
    val activeAudioSource: Flow<AndroidAudioSource?> = _activeAudioSource

    private fun currentCaptureConfig(): CaptureConfig =
        CaptureConfig(preferredSource = audioSource, enableAec = enableAEC)

    /**
     * Serializes mute reads, writes and control-channel sends. Both the in-app
     * mute button (main thread) and the floating overlay reach this state, so a
     * plain "read, flip, write then send later" path could overwrite a newer
     * toggle with a stale one.
     */
    private val muteLock = Any()

    // 跨设备插件消息（MessageWrapper 字段 7）：reader 循环收到的桌面端插件
    // 消息在此广播；SoundPad 等控制器自行按 source 过滤。DROP_OLDEST 保证
    // reader 循环永不因消费者慢而阻塞。
    private val _pluginMessages = MutableSharedFlow<PluginMessage>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val pluginMessages: SharedFlow<PluginMessage> = _pluginMessages.asSharedFlow()

    // 桌面端每秒推送的链路质量（MessageWrapper 字段 8）；旧桌面不发送，
    // 此时保持 null，界面据此隐藏入口。
    private val _linkQuality = MutableStateFlow<LinkQuality?>(null)
    val linkQuality: Flow<LinkQuality?> = _linkQuality

    fun currentLinkQuality(): LinkQuality? = _linkQuality.value

    private data class StopResources(
        val sessionJob: Job?,
        val recorder: AudioRecord?,
        val tcpSocket: Socket?,
        val input: ByteReadChannel?,
        val output: ByteWriteChannel?,
        val udpSocket: DatagramSocket?,
        val channel: Channel<MessageWrapper>?
    )

    private var job: Job? = null
    private var stopTimedOutJob: Job? = null
    private var stopTimedOutResources: StopResources? = null
    private var configRestartJob: Job? = null
    private var configRestartRequest: Long = 0
    private val startStopMutex = Mutex()
    private val stopOperationMutex = Mutex()
    private val lifecycleJob = SupervisorJob()
    private val lifecycleScope = CoroutineScope(lifecycleJob + Dispatchers.IO)
    private val cleanupJob = SupervisorJob()
    private val cleanupScope = CoroutineScope(cleanupJob + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val closeLock = Any()
    private var closeJob: Job? = null
    private val proto = ProtoBuf { }

    @Volatile
    private var sendChannel: Channel<MessageWrapper>? = null
    @Volatile
    private var activeRecorder: AudioRecord? = null
    @Volatile
    private var activeTcpSocket: Socket? = null
    @Volatile
    private var activeInput: ByteReadChannel? = null
    @Volatile
    private var activeOutput: ByteWriteChannel? = null

    @Volatile
    private var udpSocket: DatagramSocket? = null
    @Volatile
    private var udpServerAddress: InetSocketAddress? = null

    @Volatile
    private var enableNS: Boolean = false
    @Volatile
    private var enableAGC: Boolean = false
    @Volatile
    private var enableAEC: Boolean = false
    @Volatile
    private var audioSource: AndroidAudioSource = AndroidAudioSource.Mic

    private var savedIp: String = ""
    private var savedPort: Int = 0
    private var savedMode: ConnectionMode = ConnectionMode.Wifi
    private var savedSampleRate: SampleRate = SampleRate.Rate44100
    private var savedChannelCount: ChannelCount = ChannelCount.Mono
    private var savedAudioFormat: AudioFormat = AudioFormat.PCM_16BIT
    private var savedTransportProtocol: TransportProtocol = TransportProtocol.Both
    @Volatile
    private var desiredRunning: Boolean = false
    @Volatile
    private var lifecycleGeneration: Long = 0
    private var startRequestGeneration: Long = 0


    suspend fun start(
        ip: String,
        port: Int,
        mode: ConnectionMode,
        isClient: Boolean,
        sampleRate: SampleRate,
        channelCount: ChannelCount,
        audioFormat: AudioFormat,
        transportProtocol: TransportProtocol
    ) {
        if (!isClient) return
        check(!closed.get()) { "AudioEngine is closed" }
        Logger.i("AudioEngine", "Starting Android AudioEngine: mode=$mode, protocol=$transportProtocol, ip=$ip, port=$port, sampleRate=${sampleRate.value}, channels=${channelCount.label}, format=${audioFormat.label}")
        _lastError.value = null

        savedIp = ip
        savedPort = port
        savedMode = mode
        savedSampleRate = sampleRate
        savedChannelCount = channelCount
        savedAudioFormat = audioFormat
        savedTransportProtocol = transportProtocol

        val connectionComplete = CompletableDeferred<Unit>()
        var launchedJob: Job? = null
        var stoppingJob: Job? = null
        var requestToken = 0L
        var firstAttempt = true
        var startIgnored = false
        val sessionId = sessionCounter.updateAndGet { current ->
            if (current == Long.MAX_VALUE) 1L else current + 1L
        }
        while (launchedJob == null && !startIgnored) {
            stoppingJob = null
            startStopMutex.withLock {
                if (firstAttempt) {
                    if (closed.get()) throw IllegalStateException("AudioEngine is closed")
                    configRestartJob?.takeIf { it !== currentCoroutineContext()[Job] }?.cancel()
                    val wasDesiredRunning = desiredRunning
                    val timedOutJob = stopTimedOutJob
                    if (timedOutJob != null && !timedOutJob.isCompleted) {
                        throw IllegalStateException("Previous audio session did not stop within $STOP_TIMEOUT_MS ms")
                    }
                    if (timedOutJob?.isCompleted == true) {
                        stopTimedOutJob = null
                        stopTimedOutResources = null
                    }
                    if (wasDesiredRunning && job?.isCompleted == false) {
                        Logger.w("AudioEngine", "AudioEngine already running, ignoring start request")
                        connectionComplete.complete(Unit)
                        startIgnored = true
                        return@withLock
                    }
                    desiredRunning = true
                    startRequestGeneration++
                    requestToken = startRequestGeneration
                } else if (!desiredRunning || requestToken != startRequestGeneration) {
                    throw CancellationException("Audio start request superseded while waiting for previous session")
                }

                val currentJob = job
                if (currentJob != null && !currentJob.isCompleted) {
                    Logger.i("AudioEngine", "Waiting for the previous stopped generation before starting")
                    stoppingJob = currentJob
                } else {
                    lifecycleGeneration++
                    val sessionGeneration = lifecycleGeneration
                    _state.value = StreamState.Connecting
                    _linkQuality.value = null
                    val sessionJob = lifecycleScope.launch(start = CoroutineStart.LAZY) {
                    var recorder: AudioRecord? = null
                    var sessionUdpSocket: DatagramSocket? = null
                    var sessionUdpAddress: InetSocketAddress? = null
                    var sessionNoiseSuppressor: NoiseSuppressor? = null
                    var sessionAutomaticGainControl: AutomaticGainControl? = null
                    var sessionAcousticEchoCanceler: AcousticEchoCanceler? = null
                    var sessionUdpConsecutiveFailures = 0
                    // Monotonic clock: a wall-clock jump must not fake a heartbeat timeout.
                    // Written by the reader coroutine, read by the capture loop.
                    val sessionLastPingReceivedTime = AtomicLong(SystemClock.elapsedRealtime())
                    val channel = Channel<MessageWrapper>(
                        capacity = Constants.MESSAGE_CHANNEL_CAPACITY,
                        onBufferOverflow = BufferOverflow.DROP_OLDEST
                    )
                    startStopMutex.withLock {
                        if (lifecycleGeneration == sessionGeneration && desiredRunning) {
                            sendChannel = channel
                        }
                    }

                    var tcpSocket: Socket? = null
                    var input: ByteReadChannel? = null
                    var output: ByteWriteChannel? = null
                    var selectorManager: SelectorManager? = null
                    var closeConnection: () -> Unit = {}
                    var batteryReporter: BatteryStatusReporter? = null
                    val sessionJobIdentity = requireNotNull(currentCoroutineContext()[Job])

                    try {
                        if (lifecycleGeneration != sessionGeneration || !desiredRunning) {
                            throw CancellationException("Audio session superseded before initialization")
                        }
                        val androidSampleRate = sampleRate.value
                        // Opus 编码器仅支持 8/12/16/24/48kHz；把 44.1kHz 采集映射到 48kHz，
                        // 保证线上 codec 始终合法（44.1kHz 单独配置的用户极少）。
                        val opusSampleRate = if (androidSampleRate in OPUS_SAMPLE_RATES) androidSampleRate else 48000
                        val androidChannelConfig = if (channelCount == ChannelCount.Stereo)
                            android.media.AudioFormat.CHANNEL_IN_STEREO
                        else
                            android.media.AudioFormat.CHANNEL_IN_MONO
                        val resolvedAudioFormat = resolveAudioFormat(audioFormat)
                        if (resolvedAudioFormat.captureFormat != audioFormat) {
                            Logger.w(
                                "AudioEngine",
                                "Requested ${audioFormat.label} is not supported for capture; " +
                                    "falling back to ${resolvedAudioFormat.captureFormat.label} for capture and wire format"
                            )
                        }
                        val androidAudioFormat = resolvedAudioFormat.androidEncoding
                        val wireAudioFormat = resolvedAudioFormat.wireFormat
                        val minBufSize = AudioRecord.getMinBufferSize(opusSampleRate, androidChannelConfig, androidAudioFormat)

                        if (minBufSize <= 0 || minBufSize == AudioRecord.ERROR || minBufSize == AudioRecord.ERROR_BAD_VALUE) {
                            val msg = String.format(getString(R.string.errorAudioFormatNotSupported), audioFormat.label, androidAudioFormat.toString(), androidSampleRate)
                            Logger.e("AudioEngine", msg + ", minBufSize=$minBufSize")
                            throw IllegalStateException(msg)
                        }

                        val sessionCaptureConfig = currentCaptureConfig()
                        var actualCaptureSource = sessionCaptureConfig.requestedSource
                        try {
                            recorder = recorderOwnerGate.create(
                                blockedMessage = { RECORDER_TEARDOWN_BLOCKED_ERROR },
                                discard = { unstarted ->
                                    try {
                                        unstarted.release()
                                    } catch (e: Exception) {
                                        Logger.w("AudioEngine", "Failed to release discarded recorder: ${e.message}")
                                    }
                                }
                            ) {
                                val requestedSource = sessionCaptureConfig.requestedSource
                                if (sessionCaptureConfig.enableAec && sessionCaptureConfig.preferredSource != AndroidAudioSource.VoiceCommunication) {
                                    Logger.i(
                                        "AudioEngine",
                                        "Device AEC enabled: overriding audio source ${sessionCaptureConfig.preferredSource.name} with VoiceCommunication"
                                    )
                                }
                                Logger.d("AudioEngine", "Initializing AudioRecord with source ${requestedSource.name} (id=${requestedSource.sourceId})")
                                val captureResult = createRecorderWithFallback(
                                    requestedSource = requestedSource,
                                    create = { source ->
                                        AudioRecord(
                                            source.sourceId,
                                            opusSampleRate,
                                            androidChannelConfig,
                                            androidAudioFormat,
                                            minBufSize * 3
                                        )
                                    },
                                    isInitialized = { it.state == AudioRecord.STATE_INITIALIZED },
                                    release = { candidate ->
                                        try {
                                            candidate.release()
                                        } catch (e: Exception) {
                                            Logger.w("AudioEngine", "Failed to release uninitialized AudioRecord: ${e.message}")
                                        }
                                    },
                                    onFallback = { failedSource, reason ->
                                        Logger.w("AudioEngine", "${failedSource.name} failed ($reason), falling back to MIC")
                                    }
                                )
                                actualCaptureSource = captureResult.actualSource
                                captureResult.recorder
                            }
                        } catch (e: SecurityException) {
                            Logger.e("AudioEngine", "Record permission denied", e)
                            throw IllegalStateException(getString(R.string.errorRecordingPermissionDenied), e)
                        }

                        val sessionRecorder = requireNotNull(recorder)
                        startStopMutex.withLock {
                            if (lifecycleGeneration != sessionGeneration || !desiredRunning || job !== sessionJobIdentity) {
                                throw CancellationException("Audio session superseded during recorder initialization")
                            }
                            activeRecorder = sessionRecorder
                            _activeAudioSource.value = actualCaptureSource
                            activeEngineOwner.publish(this@AudioEngine, sessionJobIdentity, sessionRecorder)
                        }
                        if (sessionRecorder.state != AudioRecord.STATE_INITIALIZED) {
                            val msg = getString(R.string.errorAudioRecordInitFailed)
                            Logger.e("AudioEngine", msg)
                            throw IllegalStateException(msg)
                        }

                        // Keep creating and holding these effects even though enableNS/enableAGC
                        // stay false: attaching them affects system audio behavior on some devices,
                        // so this block is intentional and must not be removed as dead code.
                        try {
                            if (NoiseSuppressor.isAvailable()) {
                                sessionNoiseSuppressor = NoiseSuppressor.create(sessionRecorder.audioSessionId)
                                sessionNoiseSuppressor?.enabled = enableNS
                                Logger.d("AudioEngine", "NoiseSuppressor initialized, enabled=$enableNS")
                            } else {
                                Logger.d("AudioEngine", "NoiseSuppressor not available")
                            }
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to initialize NoiseSuppressor: ${e.message}")
                        }

                        try {
                            if (AutomaticGainControl.isAvailable()) {
                                sessionAutomaticGainControl = AutomaticGainControl.create(sessionRecorder.audioSessionId)
                                sessionAutomaticGainControl?.enabled = enableAGC
                                Logger.d("AudioEngine", "AutomaticGainControl initialized, enabled=$enableAGC")
                            } else {
                                Logger.d("AudioEngine", "AutomaticGainControl not available")
                            }
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to initialize AutomaticGainControl: ${e.message}")
                        }

                        val aecResult = initializeAecEffect(
                            requested = sessionCaptureConfig.enableAec,
                            isAvailable = { AcousticEchoCanceler.isAvailable() },
                            create = { AcousticEchoCanceler.create(sessionRecorder.audioSessionId) },
                            enable = { it.setEnabled(true) },
                            isEnabled = { it.enabled },
                            release = { effect ->
                                try {
                                    effect.release()
                                } catch (e: Exception) {
                                    Logger.w("AudioEngine", "Failed to release failed AcousticEchoCanceler: ${e.message}")
                                }
                            },
                            onFailure = { reason ->
                                Logger.w("AudioEngine", "AcousticEchoCanceler did not activate: $reason")
                            }
                        )
                        sessionAcousticEchoCanceler = aecResult.effect
                        if (lifecycleGeneration == sessionGeneration) {
                            _aecSessionStatus.value = aecResult.status
                        }
                        if (aecResult.status == HardwareAecSessionStatus.Active) {
                            Logger.d("AudioEngine", "AcousticEchoCanceler initialized and enabled")
                        }

                        val sessionSelectorManager = SelectorManager(Dispatchers.IO)
                        selectorManager = sessionSelectorManager

                        val targetIp = if (mode == ConnectionMode.Usb) "127.0.0.1" else ip
                        Logger.i("AudioEngine", "Connecting with protocol $transportProtocol to $targetIp:$port")

                        // TCP 控制与握手通道（Tcp 和 Both 模式均需要）
                        Logger.i("AudioEngine", "Connecting via TCP to $targetIp:$port")
                        val socketBuilder = aSocket(sessionSelectorManager)
                        tcpSocket = socketBuilder.tcp().connect(targetIp, port) {
                            keepAlive = true
                            socketTimeout = 10000L
                            noDelay = true
                        }
                        Logger.i("AudioEngine", "TCP connected to $targetIp:$port")
                        input = tcpSocket.openReadChannel()
                        output = tcpSocket.openWriteChannel(autoFlush = true)
                        startStopMutex.withLock {
                            if (lifecycleGeneration != sessionGeneration || !desiredRunning) {
                                throw CancellationException("Audio session superseded during TCP connection")
                            }
                            activeTcpSocket = tcpSocket
                            activeInput = input
                            activeOutput = output
                        }

                        // UDP 音频传输：WiFi 模式下且协议为 TCP+UDP
                        if (mode == ConnectionMode.Wifi && transportProtocol == TransportProtocol.Both) {
                            val udpPort = calculateUdpPort(port)
                            Logger.i("AudioEngine", "Connecting via UDP to $targetIp:$udpPort")
                            sessionUdpSocket = DatagramSocket().also {
                                it.sendBufferSize = 256 * 1024 // 256KB send buffer
                                Logger.d("AudioEngine", "UDP send buffer: ${it.sendBufferSize / 1024}KB")
                            }
                            sessionUdpAddress = InetSocketAddress(targetIp, udpPort)
                            startStopMutex.withLock {
                                if (lifecycleGeneration != sessionGeneration || !desiredRunning) {
                                    throw CancellationException("Audio session superseded during UDP setup")
                                }
                                udpSocket = sessionUdpSocket
                                udpServerAddress = sessionUdpAddress
                            }
                            Logger.i("AudioEngine", "UDP connected to $targetIp:$udpPort")
                        }

                        closeConnection = {
                            tcpSocket.close()
                            sessionUdpSocket?.close()
                        }

                        // TCP Handshake
                        val out = output
                        val inChannel = input
                        Logger.d("AudioEngine", "Starting handshake")
                        out.writeFully(HANDSHAKE_CLIENT.encodeToByteArray())
                        out.flush()
                        val responseBuffer = ByteArray(HANDSHAKE_SERVER.length)
                        inChannel.readFully(responseBuffer, 0, responseBuffer.size)

                        if (responseBuffer.decodeToString() != HANDSHAKE_SERVER) {
                            val msg = getString(R.string.errorHandshakeFailedDetailed)
                            Logger.e("AudioEngine", "Handshake failed: received ${responseBuffer.decodeToString()}")
                            throw IllegalStateException(msg)
                        }
                        Logger.i("AudioEngine", "Handshake successful")
                        val transportStr = if (transportProtocol == TransportProtocol.Tcp) "tcp" else "both"
                        val connectBytes = proto.encodeToByteArray(
                            MessageWrapper.serializer(),
                            MessageWrapper(connect = ConnectMessage(sessionId, CLIENT_PLATFORM, transportStr))
                        )
                        out.writeInt(PACKET_MAGIC)
                        out.writeInt(connectBytes.size)
                        out.writeFully(connectBytes)
                        out.flush()

                        if (lifecycleGeneration != sessionGeneration || !desiredRunning) {
                            throw CancellationException("Audio session superseded before recording started")
                        }
                        if (activeEngineOwner.isCurrent(this@AudioEngine, sessionJobIdentity, sessionRecorder)) {
                            val context = ContextHelper.getContext()
                            if (context != null) {
                                val intent = Intent(context, AudioService::class.java).apply {
                                    action = AudioService.ACTION_START
                                    putExtra(AudioService.EXTRA_USE_WIFI_LOCK, mode == ConnectionMode.Wifi)
                                }
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                    context.startForegroundService(intent)
                                } else {
                                    context.startService(intent)
                                }
                            }
                        }

                        recorder.startRecording()
                        if (sessionRecorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                            throw IllegalStateException("Audio recorder failed to enter recording state")
                        }
                        if (lifecycleGeneration != sessionGeneration || !desiredRunning) {
                            throw CancellationException("Audio session superseded while recording started")
                        }
                        _state.value = StreamState.Streaming
                        _lastError.value = null
                        connectionComplete.complete(Unit)

                        val latestConfig = currentCaptureConfig()
                        if (needsCaptureRestart(sessionCaptureConfig, latestConfig)) {
                            Logger.i(
                                "AudioEngine",
                                "Capture config changed while connecting ($sessionCaptureConfig -> $latestConfig), restarting..."
                            )
                            scheduleConfigRestart()
                        }

                        val writerJob = launch {
                            Logger.d("AudioEngine", "Writer loop started")
                            val writerUdpBuf = ByteArray(UDP_MAX_DATAGRAM_SIZE)
                            val writerUdpPacket = DatagramPacket(writerUdpBuf, 0)
                            for (msg in channel) {
                                try {
                                    val shouldUseUdp = when (transportProtocol) {
                                        TransportProtocol.Tcp -> false
                                        TransportProtocol.Both -> mode == ConnectionMode.Wifi && !msg.hasControlMessage()
                                    }

                                    val localUdpSocket = sessionUdpSocket
                                    val localUdpAddress = sessionUdpAddress
                                    if (shouldUseUdp && localUdpSocket != null && localUdpAddress != null) {
                                        sessionUdpConsecutiveFailures = sendAudioPacketViaUdp(
                                            msg, localUdpSocket, localUdpAddress,
                                            writerUdpBuf, writerUdpPacket, sessionUdpConsecutiveFailures
                                        )
                                    } else {
                                        val outChannel = output
                                        if (!outChannel.isClosedForWrite) {
                                            val packetBytes = proto.encodeToByteArray(MessageWrapper.serializer(), msg)
                                            outChannel.writeInt(PACKET_MAGIC)
                                            outChannel.writeInt(packetBytes.size)
                                            outChannel.writeFully(packetBytes)
                                            outChannel.flush()
                                        }
                                    }
                                } catch (e: Exception) {
                                    Logger.e("AudioEngine", "Error writing to socket", e)
                                    break
                                }
                            }
                            Logger.d("AudioEngine", "Writer loop stopped")
                        }

                        // 电量上报：注册粘性广播时立刻拿到当前电量并发出首包，
                        // 之后仅在电量/充电状态变化时推送（field 9）。
                        ContextHelper.getContext()?.let { context ->
                            batteryReporter = BatteryStatusReporter(context).also { reporter ->
                                reporter.start { status ->
                                    channel.trySend(MessageWrapper(clientStatus = status))
                                }
                            }
                        }

                        val readerJob = launch {
                            val inChannel = input
                            Logger.d("AudioEngine", "Reader loop started")
                            try {
                                while (isActive) {
                                    val magic = try {
                                        inChannel.readInt()
                                    } catch (e: Exception) {
                                        if (isActive && _state.value == StreamState.Streaming && !isNormalDisconnect(e)) {
                                            Logger.d("AudioEngine", "Reader loop: socket closed or EOF: ${e.message}")
                                        }
                                        break
                                    }

                                    if (magic != PACKET_MAGIC) {
                                        Logger.w("AudioEngine", "Invalid Magic: ${magic.toString(16)}")
                                        throw java.io.IOException("Invalid Packet Magic")
                                    }
                                    val length = inChannel.readInt()
                                    // Same bound as the server's MAX_CONTROL_PAYLOAD_LEN: a corrupt
                                    // length would otherwise allocate gigabytes or desync the stream.
                                    if (length < 0 || length > MAX_CONTROL_PAYLOAD_SIZE) {
                                        throw java.io.IOException("Invalid control frame length: $length")
                                    }

                                    if (length > 0) {
                                        val packetBytes = ByteArray(length)
                                        inChannel.readFully(packetBytes)
                                        try {
                                            val wrapper = proto.decodeFromByteArray(MessageWrapper.serializer(), packetBytes)
                                            if (wrapper.mute != null) {
                                                synchronized(muteLock) {
                                                    _isMuted.value = wrapper.mute.isMuted
                                                }
                                                Logger.i("AudioEngine", "Received Mute Command: ${wrapper.mute.isMuted}")
                                            }

                                            if (wrapper.ping != null) {
                                                sessionLastPingReceivedTime.set(SystemClock.elapsedRealtime())
                                                channel.send(MessageWrapper(pong = PongMessage(wrapper.ping.timestamp)))
                                            }

                                            wrapper.pluginMessage?.let { pm ->
                                                _pluginMessages.tryEmit(pm)
                                            }

                                            // 桌面端每秒推送的链路质量（field 8）
                                            wrapper.stats?.let { stats ->
                                                _linkQuality.value = LinkQuality(
                                                    rttMs = stats.rttMs,
                                                    jitterMs = stats.jitterMs,
                                                    packetLoss = stats.packetLoss,
                                                    latencyMs = stats.latencyMs
                                                )
                                            }
                                        } catch (e: Exception) {
                                            Logger.e("AudioEngine", "Error decoding incoming message", e)
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                if (isActive && _state.value == StreamState.Streaming && !isNormalDisconnect(e)) {
                                    Logger.e("AudioEngine", "Error reading from socket", e)
                                }
                            }
                            Logger.d("AudioEngine", "Reader loop stopped")
                        }

                        channel.send(MessageWrapper(mute = MuteMessage(_isMuted.value)))
                        // Size raw PCM so the custom header plus worst-case protobuf/FEC metadata stays <= 1472 bytes.
                        val udpSafePayloadSize = UDP_PCM_PAYLOAD_SIZE
                        val bytesPerSample = resolvedAudioFormat.bytesPerSample
                        val frameAlignBytes = bytesPerSample * channelCount.value
                        val alignedPayloadSize = (udpSafePayloadSize / frameAlignBytes) * frameAlignBytes
                        val readBufSize = minOf(minBufSize, alignedPayloadSize).coerceAtLeast(frameAlignBytes)
                        val useFloatRead = androidAudioFormat == android.media.AudioFormat.ENCODING_PCM_FLOAT &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        val buffer = if (useFloatRead) null else ByteArray(readBufSize)
                        val floatBuffer = if (useFloatRead) FloatArray(readBufSize / 4) else null

                        // Opus 编码：固定 20ms 帧。AudioRecord 返回的块大小任意，
                        // 先把 PCM 转成 Short 累积到 opusPcmAccumulator，凑满一帧再编码发送。
                        val opusChannels = if (channelCount == ChannelCount.Stereo) 2 else 1
                        val opusFrameSamples = (opusSampleRate * 20) / 1000
                        val opusEncoder = OpusEncoder(opusSampleRate, opusChannels, OpusApplication.OPUS_APPLICATION_VOIP)
                        val opusEncodedBuf = ByteArray(4000) // Concentus 要求输出缓冲区至少 4000 字节
                        val pcmShortBuf = ShortArray(
                            AudioPcmProcessor.requiredShortBufferSize(readBufSize, resolvedAudioFormat.captureFormat)
                        )
                        val opusPcmAccumulator = ShortArray(
                            AudioPcmProcessor.requiredOpusAccumulatorSize(opusFrameSamples, opusChannels, pcmShortBuf.size)
                        )
                        var opusPendingSamples = 0

                        val captureUdpBuf = ByteArray(UDP_MAX_DATAGRAM_SIZE)
                        val captureUdpPacket = DatagramPacket(captureUdpBuf, 0)
                        var sequenceNumber = 0
                        val fecGroupBuffer = ArrayList<ByteArray>(FEC_GROUP_SIZE)
                        var fecGroupStartSeq = 0
                        sessionLastPingReceivedTime.set(SystemClock.elapsedRealtime())
                        var lastSuccessfulAudioRead = SystemClock.elapsedRealtime()

                        try {
                            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                        } catch (_: Throwable) {
                        }

                        while (isActive) {
                            if (writerJob.isCancelled || writerJob.isCompleted) throw Exception("Writer job failed")
                            if (readerJob.isCancelled || readerJob.isCompleted) throw Exception("Reader job failed - connection lost")
                            if (SystemClock.elapsedRealtime() - sessionLastPingReceivedTime.get() > HEARTBEAT_TIMEOUT_MS) {
                                throw Exception("Heartbeat timeout - server unreachable ($HEARTBEAT_TIMEOUT_MS ms)")
                            }

                            var readCount = 0
                            val readStatusCount: Int
                            if (floatBuffer != null) {
                                readCount = recorder.read(floatBuffer, 0, floatBuffer.size, AudioRecord.READ_NON_BLOCKING)
                                readStatusCount = if (readCount > 0) readCount * 4 else readCount
                            } else {
                                val byteBuf = requireNotNull(buffer)
                                // API 23+ supports READ_NON_BLOCKING; API 21-22 uses the 3-arg blocking overload.
                                readCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    recorder.read(byteBuf, 0, byteBuf.size, AudioRecord.READ_NON_BLOCKING)
                                } else {
                                    recorder.read(byteBuf, 0, byteBuf.size)
                                }
                                readStatusCount = readCount
                            }

                            val readNow = SystemClock.elapsedRealtime()
                            when (classifyAudioRead(readStatusCount, lastSuccessfulAudioRead, readNow, AUDIO_READ_STALL_TIMEOUT_MS)) {
                                AudioReadStatus.Failed -> throw IllegalStateException("Audio recorder read failed with code $readStatusCount")
                                AudioReadStatus.Stalled -> throw IllegalStateException(
                                    "Audio recorder produced no data for $AUDIO_READ_STALL_TIMEOUT_MS ms"
                                )
                                AudioReadStatus.Waiting -> {
                                    delay(AUDIO_READ_IDLE_DELAY_MS)
                                    continue
                                }
                                AudioReadStatus.Data -> lastSuccessfulAudioRead = readNow
                            }

                            if (readCount > 0) {
                                _audioLevels.value = if (floatBuffer != null) {
                                    AudioPcmProcessor.calculateRmsFromFloat(floatBuffer, readCount)
                                } else {
                                    AudioPcmProcessor.calculateRmsFromBytes(
                                        requireNotNull(buffer), readCount, resolvedAudioFormat.captureFormat
                                    )
                                }

                                if (!_isMuted.value) {
                                    val shortsIn = if (floatBuffer != null) {
                                        AudioPcmProcessor.convertFloatToShort(floatBuffer, readCount, pcmShortBuf)
                                    } else {
                                        AudioPcmProcessor.convertBytesToShort(
                                            requireNotNull(buffer), readCount, resolvedAudioFormat.captureFormat, pcmShortBuf
                                        )
                                    }
                                    val copyLen = minOf(shortsIn, opusPcmAccumulator.size - opusPendingSamples)
                                    if (copyLen > 0) {
                                        System.arraycopy(pcmShortBuf, 0, opusPcmAccumulator, opusPendingSamples, copyLen)
                                        opusPendingSamples += copyLen
                                    }

                                    // 每凑满 20ms 帧就编码并发送一个 Opus 包。
                                    val frameSizePerChannel = opusFrameSamples * opusChannels
                                    while (opusPendingSamples >= frameSizePerChannel) {
                                        val encodedLen = opusEncoder.encode(opusPcmAccumulator, 0, opusFrameSamples, opusEncodedBuf, 0, opusEncodedBuf.size)
                                        val encoded = opusEncodedBuf.copyOf(encodedLen)

                                        val remaining = opusPendingSamples - frameSizePerChannel
                                        if (remaining > 0) {
                                            System.arraycopy(opusPcmAccumulator, frameSizePerChannel, opusPcmAccumulator, 0, remaining)
                                        }
                                        opusPendingSamples = remaining

                                        val packet = AudioPacketMessage(
                                            buffer = encoded,
                                            sampleRate = opusSampleRate,
                                            channelCount = opusChannels,
                                            audioFormat = wireAudioFormat.value,
                                            codec = CODEC_OPUS
                                        )
                                        val wrapper = MessageWrapper(
                                            audioPacket = AudioPacketMessageOrdered(
                                                sequenceNumber = sequenceNumber++,
                                                audioPacket = packet,
                                                timestamp = System.currentTimeMillis(),
                                                sessionId = sessionId
                                            )
                                        )

                                        val localUdpSocket = sessionUdpSocket
                                        val localUdpAddress = sessionUdpAddress
                                        if (localUdpSocket != null && localUdpAddress != null) {
                                            sessionUdpConsecutiveFailures = sendAudioPacketViaUdp(
                                                wrapper, localUdpSocket, localUdpAddress,
                                                captureUdpBuf, captureUdpPacket, sessionUdpConsecutiveFailures
                                            )

                                            fecGroupBuffer.add(encoded)
                                            if (fecGroupBuffer.size >= FEC_GROUP_SIZE) {
                                                val xorResult = AudioPcmProcessor.xorBuffers(fecGroupBuffer)
                                                val fecPacket = AudioPacketMessage(
                                                    buffer = xorResult,
                                                    sampleRate = opusSampleRate,
                                                    channelCount = opusChannels,
                                                    audioFormat = wireAudioFormat.value,
                                                    codec = CODEC_OPUS
                                                )
                                                val fecWrapper = MessageWrapper(
                                                    audioPacket = AudioPacketMessageOrdered(
                                                        sequenceNumber = sequenceNumber,
                                                        audioPacket = fecPacket,
                                                        timestamp = System.currentTimeMillis(),
                                                        fecBuffer = byteArrayOf(1),
                                                        fecSequenceNumber = fecGroupStartSeq,
                                                        sessionId = sessionId,
                                                        fecPacketLengths = fecGroupBuffer.map { it.size }
                                                    )
                                                )
                                                sessionUdpConsecutiveFailures = sendAudioPacketViaUdp(
                                                    fecWrapper, localUdpSocket, localUdpAddress,
                                                    captureUdpBuf, captureUdpPacket, sessionUdpConsecutiveFailures
                                                )
                                                fecGroupBuffer.clear()
                                                fecGroupStartSeq = sequenceNumber
                                            }
                                        } else {
                                            channel.send(wrapper)
                                        }
                                    }
                                } else {
                                    // 静音时丢弃累积的 PCM，避免恢复后把静音前的残留音频发出去。
                                    opusPendingSamples = 0
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        connectionComplete.completeExceptionally(e)
                        throw e
                    } catch (e: Exception) {
                        // Closing the session channel is part of the normal stop path. A send
                        // racing with that close must not surface "Channel is already closed"
                        // as a connection error or prevent a subsequent reconnect.
                        if (!desiredRunning || isChannelClosed(e)) {
                            val cancellation = CancellationException("Audio session stopped")
                            connectionComplete.completeExceptionally(cancellation)
                            throw cancellation
                        }
                        val errorMsg = when {
                            e is UdpCircuitBreakerException -> e.message ?: getString(R.string.connectionDisconnected)
                            e is java.net.ConnectException && e.message?.contains("Connection refused", ignoreCase = true) == true ->
                                getString(R.string.connectionRejected)
                            e is java.net.SocketTimeoutException ->
                                getString(R.string.connectionTimeout)
                            e is java.net.NoRouteToHostException ->
                                getString(R.string.connectionUnreachable)
                            e.message?.contains("Heartbeat timeout", ignoreCase = true) == true ->
                                e.message ?: getString(R.string.connectionUnreachable)
                            e.message?.contains("Reader job failed", ignoreCase = true) == true ->
                                getString(R.string.connectionDisconnected)
                            else -> e.message ?: getString(R.string.connectionDisconnected)
                        }
                        Logger.e("AudioEngine", "Connection lost", e)
                        if (lifecycleGeneration == sessionGeneration) {
                            _state.value = StreamState.Error
                            _lastError.value = errorMsg
                        }
                        connectionComplete.completeExceptionally(Exception(errorMsg, e))
                    } finally {
                        connectionComplete.completeExceptionally(CancellationException("Audio session ended before startup completed"))
                        Logger.d("AudioEngine", "Cleaning up resources for generation $sessionGeneration")
                        batteryReporter?.stop()
                        batteryReporter = null
                        _linkQuality.value = null
                        channel.close()
                        val recorderToRelease = recorder
                        val recorderStopCompletion = stopAndReleaseRecorderAsync(recorderToRelease)
                        // Do not retain the recorder in this session coroutine while native stop runs.
                        recorder = null
                        // A new session must not race the native AudioRecord teardown. The stop
                        // worker still owns the recorder; waiting here only keeps the session
                        // lifecycle alive until that ownership is released. NonCancellable is
                        // required because this finally block normally runs after cancellation.
                        try {
                            withContext(NonCancellable) {
                                recorderStopCompletion?.await()
                            }
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "AudioRecord teardown did not complete cleanly: ${e.message}")
                        }
                        try {
                            closeConnection()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to close connection: ${e.message}")
                        }
                        try {
                            selectorManager?.close()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to close selector manager: ${e.message}")
                        }
                        try {
                            sessionNoiseSuppressor?.release()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to release NoiseSuppressor: ${e.message}")
                        }
                        try {
                            sessionAutomaticGainControl?.release()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to release AutomaticGainControl: ${e.message}")
                        }
                        try {
                            sessionAcousticEchoCanceler?.release()
                        } catch (e: Exception) {
                            Logger.w("AudioEngine", "Failed to release AcousticEchoCanceler: ${e.message}")
                        }

                        startStopMutex.withLock {
                            if (sendChannel === channel) sendChannel = null
                            if (activeRecorder === recorderToRelease) activeRecorder = null
                            if (activeTcpSocket === tcpSocket) activeTcpSocket = null
                            if (activeInput === input) activeInput = null
                            if (activeOutput === output) activeOutput = null
                            if (udpSocket === sessionUdpSocket) {
                                udpSocket = null
                                udpServerAddress = null
                            }
                            if (job === sessionJobIdentity) job = null
                            if (lifecycleGeneration == sessionGeneration) {
                                _aecSessionStatus.value = HardwareAecSessionStatus.Inactive
                                _activeAudioSource.value = null
                                if (_state.value != StreamState.Error) _state.value = StreamState.Idle
                            }
                        }

                        if (recorderToRelease != null &&
                            activeEngineOwner.clearIfCurrent(this@AudioEngine, sessionJobIdentity, recorderToRelease)
                        ) {
                            stopStreamingNotification()
                            Logger.i("AudioEngine", "AudioEngine stopped")
                        }
                    }
                }
                job = sessionJob
                launchedJob = sessionJob
                sessionJob.start()
                }
            }

            val previousJob = stoppingJob
            if (previousJob != null) {
                val previousStopped = withTimeoutOrNull(STOP_TIMEOUT_MS) {
                    previousJob.join()
                    true
                } == true
                if (!previousStopped) {
                    val error = IllegalStateException("Previous audio session did not stop within $STOP_TIMEOUT_MS ms")
                    startStopMutex.withLock {
                        if (requestToken == startRequestGeneration) {
                            desiredRunning = false
                            startRequestGeneration++
                            stopTimedOutJob = previousJob
                            stopTimedOutResources = StopResources(
                                previousJob,
                                activeRecorder,
                                activeTcpSocket,
                                activeInput,
                                activeOutput,
                                udpSocket,
                                sendChannel
                            )
                            _state.value = StreamState.Error
                            _lastError.value = error.message
                        }
                    }
                    throw error
                }
                firstAttempt = false
            }
        }

        try {
            connectionComplete.await()
        } catch (e: Exception) {
            launchedJob?.cancel()
            if (launchedJob != null) {
                withTimeoutOrNull(STOP_TIMEOUT_MS) { launchedJob.join() }
            }
            throw e
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun sendAudioPacketViaUdp(
        wrapper: MessageWrapper,
        socket: DatagramSocket,
        serverAddress: InetSocketAddress,
        sendBuf: ByteArray,
        datagramPacket: DatagramPacket,
        consecutiveFailures: Int
    ): Int {
        return try {
            val packetBytes = proto.encodeToByteArray(MessageWrapper.serializer(), wrapper)
            val length = packetBytes.size
            val totalLength = UDP_CUSTOM_HEADER_SIZE + length
            require(totalLength <= UDP_MAX_DATAGRAM_SIZE && totalLength <= sendBuf.size) {
                "UDP datagram exceeds $UDP_MAX_DATAGRAM_SIZE bytes: $totalLength"
            }
            sendBuf[0] = (UDP_PACKET_MAGIC shr 24).toByte()
            sendBuf[1] = (UDP_PACKET_MAGIC shr 16).toByte()
            sendBuf[2] = (UDP_PACKET_MAGIC shr 8).toByte()
            sendBuf[3] = UDP_PACKET_MAGIC.toByte()
            sendBuf[4] = (length shr 24).toByte()
            sendBuf[5] = (length shr 16).toByte()
            sendBuf[6] = (length shr 8).toByte()
            sendBuf[7] = length.toByte()
            System.arraycopy(packetBytes, 0, sendBuf, UDP_CUSTOM_HEADER_SIZE, length)
            datagramPacket.setData(sendBuf, 0, totalLength)
            datagramPacket.socketAddress = serverAddress
            socket.send(datagramPacket)
            0
        } catch (e: Exception) {
            Logger.w("AudioEngine", "UDP send failed: ${e.message}")
            val updatedFailures = consecutiveFailures + 1
            if (updatedFailures >= MAX_UDP_CONSECUTIVE_FAILURES) {
                val err = UdpCircuitBreakerException("UDP send failed $updatedFailures consecutive times, triggering disconnect")
                Logger.e("AudioEngine", err.message!!)
                throw err
            }
            updatedFailures
        }
    }

    fun stop() {
        lifecycleScope.launch {
            try {
                stopAndWait()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("AudioEngine", "Failed to stop audio stream", e)
            }
        }
    }

    fun close(): Job = synchronized(closeLock) {
        closeJob?.let { return@synchronized it }
        closed.set(true)
        val closeOperation = cleanupScope.launch {
            try {
                stopAndWait()
            } catch (e: IllegalStateException) {
                Logger.w("AudioEngine", "Stop timed out while closing; waiting up to $CLOSE_FINAL_WAIT_MS ms for final completion")
                var pendingResources: StopResources? = null
                val pendingCompletion = startStopMutex.withLock {
                    pendingResources = stopTimedOutResources
                    stopTimedOutJob
                }
                if (pendingCompletion == null) throw e
                // close has a total upper bound of STOP_TIMEOUT_MS + CLOSE_FINAL_WAIT_MS (20 s).
                if (awaitJobWithin(pendingCompletion, CLOSE_FINAL_WAIT_MS)) {
                    finalizeStoppedSession(pendingCompletion, pendingResources, userInitiated = true)
                } else {
                    forceAbandonStoppedSession(pendingCompletion, pendingResources)
                }
            } finally {
                lifecycleJob.cancel()
                // The close coroutine is itself a cleanupJob child, so cancel (rather than join)
                // here; it completes immediately after this finally block.
                cleanupJob.cancel()
            }
        }
        closeJob = closeOperation
        closeOperation
    }

    suspend fun stopAndWait(userInitiated: Boolean = true): Boolean = stopOperationMutex.withLock {
        stopAndWaitLocked(userInitiated)
    }

    private suspend fun stopAndWaitLocked(userInitiated: Boolean): Boolean {
        var pendingResources: StopResources? = null
        val pendingCompletion = startStopMutex.withLock {
            stopTimedOutJob?.also {
                pendingResources = stopTimedOutResources
                if (userInitiated) {
                    desiredRunning = false
                    lifecycleGeneration++
                    startRequestGeneration++
                    configRestartRequest++
                    configRestartJob?.cancel()
                    configRestartJob = null
                }
            }
        }
        if (pendingCompletion != null) {
            val completed = withTimeoutOrNull(STOP_TIMEOUT_MS) {
                pendingCompletion.join()
                true
            } == true
            if (!completed) {
                throw IllegalStateException("AudioEngine stop timed out after $STOP_TIMEOUT_MS ms")
            }
            finalizeStoppedSession(pendingCompletion, pendingResources, userInitiated)
            return true
        }

        var currentJob: Job? = null
        var currentRecorder: AudioRecord? = null
        var currentSocket: Socket? = null
        var currentInput: ByteReadChannel? = null
        var currentOutput: ByteWriteChannel? = null
        var currentUdpSocket: DatagramSocket? = null
        var currentChannel: Channel<MessageWrapper>? = null
        var stopGeneration = 0L

        startStopMutex.withLock {
            if (userInitiated) {
                desiredRunning = false
                lifecycleGeneration++
                startRequestGeneration++
                configRestartRequest++
                configRestartJob?.cancel()
                configRestartJob = null
            }
            stopGeneration = lifecycleGeneration
            currentJob = job
            currentRecorder = activeRecorder
            currentSocket = activeTcpSocket
            currentInput = activeInput
            currentOutput = activeOutput
            currentUdpSocket = udpSocket
            currentChannel = sendChannel
            currentJob?.cancel(CancellationException("AudioEngine stopping"))
        }

        // Interrupt cancellable resources in a lifecycle child. Native AudioRecord.stop() is
        // deliberately detached below so it cannot keep lifecycleJob or completion waiting.
        val interruptJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                currentInput?.cancel(CancellationException("AudioEngine stopping"))
            } catch (_: Exception) {
            }
            try {
                currentChannel?.close()
            } catch (_: Exception) {
            }
            try {
                currentUdpSocket?.close()
            } catch (_: Exception) {
            }
            try {
                currentSocket?.close()
            } catch (_: Exception) {
            }
        }
        val recorderStopCompletion = stopAndReleaseRecorderAsync(currentRecorder)

        val stopCompletionJob = lifecycleScope.launch {
            interruptJob.join()
            recorderStopCompletion?.await()
            currentJob?.join()
        }
        val stopped = awaitJobWithin(stopCompletionJob, STOP_TIMEOUT_MS)

        val resources = StopResources(
            currentJob,
            currentRecorder,
            currentSocket,
            currentInput,
            currentOutput,
            currentUdpSocket,
            currentChannel
        )
        if (stopped) {
            finalizeStoppedSession(stopCompletionJob, resources, userInitiated)
        } else {
            startStopMutex.withLock {
                stopTimedOutJob = stopCompletionJob
                stopTimedOutResources = resources
                if (lifecycleGeneration == stopGeneration && (userInitiated || !desiredRunning)) {
                    _state.value = StreamState.Error
                    _lastError.value = "AudioEngine stop timed out after $STOP_TIMEOUT_MS ms"
                }
            }
            val error = IllegalStateException("AudioEngine stop timed out after $STOP_TIMEOUT_MS ms")
            Logger.e("AudioEngine", "Timed out waiting $STOP_TIMEOUT_MS ms for audio session to stop")
            throw error
        }
        return true
    }

    private suspend fun forceAbandonStoppedSession(
        completionJob: Job,
        resources: StopResources?
    ) {
        val timeoutMessage = "AudioEngine close abandoned stop after ${STOP_TIMEOUT_MS + CLOSE_FINAL_WAIT_MS} ms total"
        resources?.sessionJob?.cancel(CancellationException(timeoutMessage))
        completionJob.cancel(CancellationException(timeoutMessage))
        configRestartJob?.cancel(CancellationException(timeoutMessage))

        startStopMutex.withLock {
            desiredRunning = false
            lifecycleGeneration++
            startRequestGeneration++
            configRestartRequest++
            configRestartJob = null
            if (stopTimedOutJob === completionJob || stopTimedOutJob === resources?.sessionJob) {
                stopTimedOutJob = null
                stopTimedOutResources = null
            }
            if (resources != null) {
                if (job === resources.sessionJob) job = null
                if (activeRecorder === resources.recorder) activeRecorder = null
                if (activeTcpSocket === resources.tcpSocket) activeTcpSocket = null
                if (activeInput === resources.input) activeInput = null
                if (activeOutput === resources.output) activeOutput = null
                if (udpSocket === resources.udpSocket) {
                    udpSocket = null
                    udpServerAddress = null
                }
                if (sendChannel === resources.channel) sendChannel = null
            }
            _state.value = StreamState.Error
            _lastError.value = timeoutMessage
            _aecSessionStatus.value = HardwareAecSessionStatus.Inactive
            _activeAudioSource.value = null
        }
        if (resources?.sessionJob != null && resources.recorder != null &&
            activeEngineOwner.clearIfCurrent(this, resources.sessionJob, resources.recorder)
        ) {
            stopStreamingNotification()
        }
        Logger.e("AudioEngine", timeoutMessage)
    }

    private suspend fun finalizeStoppedSession(
        completionJob: Job,
        resources: StopResources?,
        userInitiated: Boolean
    ) {
        startStopMutex.withLock {
            if (stopTimedOutJob === completionJob || stopTimedOutJob === resources?.sessionJob) {
                stopTimedOutJob = null
                stopTimedOutResources = null
            }
            if (resources != null) {
                if (job === resources.sessionJob) job = null
                if (activeRecorder === resources.recorder) activeRecorder = null
                if (activeTcpSocket === resources.tcpSocket) activeTcpSocket = null
                if (activeInput === resources.input) activeInput = null
                if (activeOutput === resources.output) activeOutput = null
                if (udpSocket === resources.udpSocket) {
                    udpSocket = null
                    udpServerAddress = null
                }
                if (sendChannel === resources.channel) sendChannel = null
            }
            if (userInitiated || !desiredRunning) {
                _state.value = StreamState.Idle
                _aecSessionStatus.value = HardwareAecSessionStatus.Inactive
                _activeAudioSource.value = null
            }
        }
        if (userInitiated && resources?.sessionJob != null && resources.recorder != null &&
            activeEngineOwner.clearIfCurrent(this, resources.sessionJob, resources.recorder)
        ) {
            stopStreamingNotification()
        }
    }

    private fun stopStreamingNotification() {
        val context = ContextHelper.getContext() ?: return
        try {
            val intent = Intent(context, AudioService::class.java).apply { action = AudioService.ACTION_STOP }
            context.startService(intent)
        } catch (e: Exception) {
            Logger.w("AudioEngine", "Failed to stop streaming notification: ${e.message}")
        }
    }

    /**
     * Send a cross-device plugin message over the TCP control channel
     * (MessageWrapper field 7). Non-blocking; returns false when no session
     * is active or the send buffer is full.
     */
    fun sendPluginMessage(message: PluginMessage): Boolean {
        if (_state.value != StreamState.Streaming && _state.value != StreamState.Connecting) {
            return false
        }
        val ch = sendChannel ?: return false
        return try {
            ch.trySend(MessageWrapper(pluginMessage = message)).isSuccess
        } catch (e: Exception) {
            Logger.w("AudioEngine", "Failed to enqueue plugin message: ${e.message}")
            false
        }
    }

    fun currentMuteState(): Boolean = _isMuted.value

    /**
     * Flips the mute flag and returns the new state immediately, so the caller
     * can redraw without waiting for the flow round trip. The flip, write and
     * control-channel send all happen under [muteLock], which keeps rapid taps
     * and the in-app button in sync instead of letting an older coroutine
     * overwrite a newer state.
     */
    fun toggleMute(): Boolean {
        val muted = synchronized(muteLock) {
            val next = !_isMuted.value
            _isMuted.value = next
            sendMuteMessageLocked(next)
            next
        }
        Logger.i("AudioEngine", "Mute toggled: $muted")
        return muted
    }

    /**
     * Must be called while holding [muteLock]. Uses trySend so the caller never
     * suspends and can never fall behind a newer toggle.
     */
    private fun sendMuteMessageLocked(muted: Boolean) {
        if (_state.value != StreamState.Streaming && _state.value != StreamState.Connecting) return
        val channel = sendChannel ?: return
        val result = channel.trySend(MessageWrapper(mute = MuteMessage(muted)))
        if (result.isFailure) {
            Logger.w("AudioEngine", "Failed to send mute message: ${result.exceptionOrNull()?.message}")
        }
    }

    fun setAudioSource(source: AndroidAudioSource) {
        if (this.audioSource != source) {
            this.audioSource = source
            Logger.d("AudioEngine", "Audio source changed to: ${source.name}")

            if (!enableAEC && desiredRunning && _state.value == StreamState.Streaming) {
                Logger.i("AudioEngine", "Restarting audio stream with new source...")
                scheduleConfigRestart()
            }
        }
    }

    fun setEnableAec(enabled: Boolean) {
        if (this.enableAEC != enabled) {
            this.enableAEC = enabled
            Logger.d("AudioEngine", "Hardware AEC changed to: $enabled")
            if (desiredRunning && _state.value == StreamState.Streaming) {
                Logger.i("AudioEngine", "Restarting audio stream after AEC change...")
                scheduleConfigRestart()
            }
        }
    }

    private fun scheduleConfigRestart() {
        val request = ++configRestartRequest
        configRestartJob?.cancel()
        configRestartJob = lifecycleScope.launch {
            val capturedGeneration = startStopMutex.withLock {
                if (!desiredRunning || request != configRestartRequest) return@launch
                lifecycleGeneration
            }

            try {
                stopAndWait(userInitiated = false)

                val shouldRestart = startStopMutex.withLock {
                    desiredRunning &&
                        lifecycleGeneration == capturedGeneration &&
                        request == configRestartRequest
                }
                if (!shouldRestart) return@launch

                start(savedIp, savedPort, savedMode, true, savedSampleRate, savedChannelCount, savedAudioFormat, savedTransportProtocol)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("AudioEngine", "Failed to restart audio stream after config change", e)
            }
        }
    }

    private fun isNormalDisconnect(e: Throwable): Boolean {
        if (e is kotlinx.coroutines.CancellationException) return true
        if (e is EOFException) return true
        if (e is java.io.IOException) {
            val msg = e.message ?: ""
            if (msg.contains("Socket closed", ignoreCase = true)) return true
            if (msg.contains("Connection reset", ignoreCase = true)) return true
            if (msg.contains("Broken pipe", ignoreCase = true)) return true
        }
        return false
    }

    private fun isChannelClosed(e: Throwable): Boolean {
        val message = e.message ?: return false
        return message.contains("Channel is already closed", ignoreCase = true) ||
            message.contains("Channel was closed", ignoreCase = true)
    }
}

private class UdpCircuitBreakerException(message: String) : Exception(message)
