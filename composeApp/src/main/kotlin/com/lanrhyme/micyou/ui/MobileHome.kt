// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.audio.ChannelCount
import com.lanrhyme.micyou.audio.LinkQuality
import com.lanrhyme.micyou.theme.isDarkThemeActive
import com.lanrhyme.micyou.ui.background.CustomBackground
import com.lanrhyme.micyou.ui.background.HazeSurface
import com.lanrhyme.micyou.ui.compose.haze.HazeState
import com.lanrhyme.micyou.ui.compose.haze.rememberHazeState
import com.lanrhyme.micyou.ui.kit.*
import com.lanrhyme.micyou.ui.visualizer.AudioVisualizer
import com.lanrhyme.micyou.ui.visualizer.ConnectingAnimation
import com.lanrhyme.micyou.viewmodel.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileHome(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pad by viewModel.soundPadState.collectAsStateWithLifecycle()
    val padOpen = pad.available && pad.showPanel
    val linkQuality by viewModel.linkQuality.collectAsStateWithLifecycle(initialValue = null)
    val linkPanelOpen by viewModel.linkPanelOpen.collectAsStateWithLifecycle()
    var settingsPage by rememberSaveable { mutableStateOf<SettingsStart?>(null) }
    val settings = settingsPage != null
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    val background = state.backgroundSettings
    val black = state.oledPureBlack && isDarkThemeActive(state.themeMode)
    val haze = if (!black && background.enableHazeEffect && background.hasCustomBackground) rememberHazeState() else null
    val opacity = if (background.hasCustomBackground && !black) background.cardOpacity else 1f
    BackHandler(settings) { settingsPage = null }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }
    LaunchedEffect(pad.errorMessage) {
        pad.errorMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.soundPadConsumeError()
        }
    }

    TextFocusBox(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        CustomBackground(background, Modifier.fillMaxSize(), haze, black)
        AnimatedVisibility(!settings, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), contentAlignment = Alignment.TopCenter) {
                BoxWithConstraints(Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
                    val height = maxHeight
                    val gap = Arrangement.spacedBy(12.dp)
                    val full = Modifier.fillMaxWidth()
                    val header: @Composable () -> Unit = {
                        val openSettings = {
                            focus.clearFocus()
                            settingsPage = SettingsStart.General
                        }
                        if (background.hasCustomBackground && !black) {
                            Panel(opacity, haze, full) { Header(state, openSettings) }
                        } else Header(state, openSettings)
                    }
                    val controls: @Composable (Modifier) -> Unit = { modifier ->
                        if (padOpen) {
                            // Leave room for the grid below the transport even on short landscape screens.
                            BoxWithConstraints(modifier) {
                                val panel = Modifier.verticalScroll(rememberScrollState())
                                    .height(maxHeight.coerceAtLeast(300.dp))
                                SoundPadPanel(pad, viewModel, opacity, haze, haze != null, panel)
                            }
                        } else {
                            Panel(opacity, haze, modifier) { ConnectionControls(state, viewModel) }
                        }
                    }
                    val console: @Composable (Modifier) -> Unit = { modifier ->
                        Panel(opacity, haze, modifier) { StreamConsole(state, viewModel) }
                    }
                    val footer: @Composable () -> Unit = {
                        Panel(opacity, haze, full) {
                            Column {
                                // 链路质量面板（连接后由底部栏按钮展开，数据来自桌面端回传）
                                AnimatedVisibility(
                                    visible = linkPanelOpen && state.streamState == StreamState.Streaming,
                                ) {
                                    LinkQualityPanel(linkQuality)
                                }
                                BottomBar(state, viewModel, pad.available, padOpen, linkQuality, linkPanelOpen) {
                                    focus.clearFocus()
                                    settingsPage = SettingsStart.Audio
                                }
                            }
                        }
                    }
                    if (maxWidth >= 560.dp) {
                        Row(Modifier.fillMaxSize(), horizontalArrangement = gap) {
                            Column(Modifier.weight(1f), verticalArrangement = gap) {
                                if (height >= 260.dp || !WindowInsets.isImeVisible) header()
                                controls(full.weight(1f))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = gap) {
                                console(full.weight(1f))
                                if (height >= 180.dp || !WindowInsets.isImeVisible) footer()
                            }
                        }
                    } else {
                        // Keep one focus tree when the IME opens; allow vertical scroll on compact/large-font screens.
                        val pageHeight = height.coerceAtLeast(520.dp)
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).height(pageHeight),
                            verticalArrangement = gap,
                        ) {
                            header()
                            if (padOpen) {
                                controls(full.weight(1f))
                                console(full.height((pageHeight * 0.26f).coerceIn(136.dp, 200.dp)))
                            } else {
                                controls(full.heightIn(max = (pageHeight * 0.56f).coerceAtLeast(220.dp)))
                                console(full.weight(1f).heightIn(min = 160.dp))
                            }
                            footer()
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = settings,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            MobileSettingsPage(viewModel, { settingsPage = null }, haze, settingsPage ?: SettingsStart.General)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().imePadding())
    }
}

@Composable
internal fun Panel(
    opacity: Float, haze: HazeState?, modifier: Modifier, shape: Shape = panelShape(), content: @Composable () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceBright
    HazeSurface(
        hazeState = haze, enabled = haze != null, modifier = modifier, shape = shape,
        color = surface.copy(alpha = opacity), hazeColor = surface.copy(alpha = opacity * 0.75f),
        content = content,
    )
}

@Composable
private fun Header(state: AppUiState, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = when (state.streamState) {
        StreamState.Idle -> R.string.statusIdle
        StreamState.Connecting -> R.string.statusConnecting
        StreamState.Streaming -> R.string.statusStreaming
        StreamState.Error -> R.string.statusError
    }
    val tint = when (state.streamState) {
        StreamState.Idle -> colors.onSurfaceVariant
        StreamState.Connecting -> colors.tertiary
        StreamState.Streaming -> colors.primary
        StreamState.Error -> colors.error
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(36.dp).background(colors.primary, MaterialTheme.shapes.small), Alignment.Center) {
            Icon(painterResource(R.drawable.icon_pip), null, Modifier.size(22.dp), colors.onPrimary)
        }
        Text(
            stringResource(R.string.appName),
            modifier = Modifier.semantics { heading() },
            fontWeight = FontWeight.Bold, fontSize = 21.sp,
            letterSpacing = (-0.5).sp, maxLines = 1,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier
                    .background(tint.copy(alpha = 0.11f), CircleShape)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(6.dp).background(tint, CircleShape))
                Text(
                    stringResource(status), fontSize = 12.sp, lineHeight = 16.sp,
                    color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MicIcon(Icons.Rounded.Settings, stringResource(R.string.settingsTitle), onSettings)
    }
}

@Composable
private fun ConnectionControls(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val wifi = state.mode == ConnectionMode.Wifi
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.connectionModeLabel),
                Modifier.weight(1f).semantics { heading() },
                fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp,
            )
            if (wifi) {
                val scanning = state.isDiscovering && state.discoveredDevices.isEmpty()
                Row(
                    Modifier.weight(1f, fill = false).clip(MaterialTheme.shapes.small)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.refreshDevices),
                            onClick = vm::restartDiscovery,
                        ).heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp), colors.primary)
                    Text(
                        when {
                            scanning -> stringResource(R.string.scanningForDevices)
                            state.discoveredDevices.isEmpty() -> stringResource(R.string.refreshDevices)
                            else -> stringResource(R.string.serverCount, state.discoveredDevices.size)
                        },
                        color = colors.primary, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
        }
        MicSegments(
            listOf(stringResource(R.string.modeWifi), stringResource(R.string.modeUsb)),
            if (wifi) 0 else 1,
            { focus.clearFocus(); vm.setMode(if (it == 0) ConnectionMode.Wifi else ConnectionMode.Usb) },
            listOf(Icons.Rounded.Wifi, Icons.Rounded.Usb),
        )
        if (wifi && state.discoveredDevices.isNotEmpty()) {
            DiscoveredServers(state.discoveredDevices, state.ipAddress, state.port) {
                focus.clearFocus()
                vm.selectDiscoveredDevice(it)
            }
        }
        ConnectionFields(wifi, state.ipAddress, state.port, { vm.setIp(it) }, vm::setPort)
    }
}

@Composable
private fun StreamConsole(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val running = state.streamState == StreamState.Streaming
    val connecting = state.streamState == StreamState.Connecting
    val stop = running || connecting
    val action = stringResource(if (stop) R.string.stop else R.string.start)
    val toggle = {
        focus.clearFocus()
        if (stop) vm.stopStream() else vm.startStream()
        Unit
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val height = maxHeight
        if (height < 126.dp) {
            MicButton(toggle) { Text(action) }
            return@BoxWithConstraints
        }
        val size = (height - 58.dp).coerceIn(86.dp, 216.dp).coerceAtMost(maxWidth)
        val diameter = (size * 0.49f).coerceIn(50.dp, 96.dp)
        val error = state.streamState == StreamState.Error
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                when {
                    running -> LiveAudioVisualizer(
                        audioLevels = vm.audioLevels,
                        color = colors.primary,
                        style = state.visualizerStyle,
                        modifier = Modifier.fillMaxSize(),
                    )
                    connecting -> ConnectingAnimation(modifier = Modifier.fillMaxSize(), color = colors.tertiary)
                    else -> StandbyDial(colors.primary)
                }
                val press = remember { MutableInteractionSource() }
                FilledIconButton(
                    onClick = toggle, interactionSource = press,
                    modifier = Modifier.size(diameter).streamButtonPress(press), shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (running) colors.error else colors.primary,
                        contentColor = if (running) colors.onError else colors.onPrimary,
                    ),
                ) {
                    Icon(
                        when {
                            connecting -> Icons.Rounded.Close
                            running -> Icons.Rounded.LinkOff
                            else -> Icons.Rounded.Link
                        },
                        action, Modifier.size(diameter * 0.46f),
                    )
                }
            }
            Text(
                when {
                    error -> state.errorMessage ?: stringResource(R.string.statusError)
                    stop -> action
                    else -> stringResource(R.string.clickToStart)
                },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .semantics { if (error) liveRegion = LiveRegionMode.Polite },
                color = if (error) colors.error else colors.onSurface,
                textAlign = TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Isolates high-frequency audio level updates so StreamConsole does not recompose at 60 Hz. */
@Composable
private fun LiveAudioVisualizer(
    audioLevels: Flow<Float>,
    color: Color,
    style: VisualizerStyle,
    modifier: Modifier = Modifier,
) {
    val level by audioLevels.collectAsStateWithLifecycle(initialValue = 0f)
    AudioVisualizer(modifier, level, color, style)
}

/** A static dial at rest. Only the live visualizer subscribes to the audio level. */
@Composable
private fun StandbyDial(tint: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f
        if (radius < 40.dp.toPx()) return@Canvas
        drawCircle(
            Brush.radialGradient(listOf(tint.copy(alpha = 0.19f), Color.Transparent), radius = radius),
            radius,
        )
        drawCircle(tint.copy(alpha = 0.08f), radius * 0.61f)
        drawCircle(tint.copy(alpha = 0.20f), radius * 0.61f, style = Stroke(1.dp.toPx()))
        val count = when {
            radius > 80.dp.toPx() -> 60
            radius > 52.dp.toPx() -> 36
            else -> 24
        }
        repeat(count) { i ->
            val major = i % (count / 12) == 0
            rotate(i * 360f / count) {
                drawLine(
                    tint.copy(alpha = if (major) 0.48f else 0.18f),
                    center - Offset(0f, radius * 0.72f),
                    center - Offset(0f, radius * if (major) 0.81f else 0.76f),
                    if (major) 2.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomBar(
    state: AppUiState, vm: MainViewModel, padAvailable: Boolean, padOpen: Boolean,
    linkQuality: LinkQuality?, linkPanelOpen: Boolean, onAudioSettings: () -> Unit,
) {
    val audioShortcut: @Composable (Modifier) -> Unit = { shortcutModifier ->
        Row(
            shortcutModifier.clip(MaterialTheme.shapes.small)
                .clickable(
                    onClickLabel = stringResource(R.string.audioSection),
                    role = Role.Button, onClick = onAudioSettings,
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        ) {
            AudioSummary(state, Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp),
                MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val showLinkQuality = state.streamState == StreamState.Streaming
    if (padAvailable || showLinkQuality) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MicButton(vm::toggleMute, primary = state.isMuted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, null, Modifier.size(18.dp))
                        Text(stringResource(if (state.isMuted) R.string.unmuteLabel else R.string.muteLabel))
                    }
                }
                if (padAvailable) SoundPadToggleButton(padOpen, vm::toggleSoundPadPanel)
                if (showLinkQuality) {
                    LinkQualityToggleButton(
                        isActive = linkPanelOpen,
                        rttMs = linkQuality?.rttMs,
                        onToggle = vm::toggleLinkPanel,
                    )
                }
            }
            audioShortcut(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MicButton(vm::toggleMute, primary = state.isMuted) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, null, Modifier.size(18.dp))
                    Text(stringResource(if (state.isMuted) R.string.unmuteLabel else R.string.muteLabel))
                }
            }
            audioShortcut(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AudioSummary(state: AppUiState, modifier: Modifier) {
    val rate = state.sampleRate.value
    val channels = state.channelCount.localizedLabel()
    val format = state.audioFormat.label
    val summary = stringResource(R.string.streamFormat, rate, channels, format)
    val style = LocalTextStyle.current.copy(
        fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterEnd) {
        // Wrap between fields so that the sample size and codec always stay together.
        val fits = remember(summary, style, constraints.maxWidth) {
            measurer.measure(summary, style, softWrap = false).size.width <= constraints.maxWidth
        }
        Text(
            if (fits) summary else stringResource(R.string.streamFormatCompact, rate, channels, format),
            style = style, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ChannelCount.localizedLabel() = stringResource(
    if (this == ChannelCount.Mono) R.string.channelMono else R.string.channelStereo
)
