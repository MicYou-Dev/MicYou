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
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    val state by viewModel.uiState.collectAsState()
    val pad by viewModel.soundPadState.collectAsState()
    val padOpen = pad.available && pad.showPanel
    val linkQuality by viewModel.linkQuality.collectAsState(initial = null)
    val linkPanelOpen by viewModel.linkPanelOpen.collectAsState()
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
                BoxWithConstraints(Modifier.widthIn(max = 1120.dp).fillMaxSize()) {
                    val width = maxWidth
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
                    val controls: @Composable (Modifier, Boolean) -> Unit = { modifier, scrollable ->
                        if (padOpen) {
                            // Leave room for the grid below the transport even on short landscape screens.
                            BoxWithConstraints(modifier) {
                                // Always fill the height handed in by the parent: a weighted card
                                // can be shorter than 300dp on compact tablets.
                                val panel = Modifier.verticalScroll(rememberScrollState()).height(maxHeight)
                                SoundPadPanel(pad, viewModel, opacity, haze, haze != null, panel)
                            }
                        } else {
                            Panel(opacity, haze, modifier) {
                                ConnectionControls(state, viewModel, scrollable = scrollable)
                            }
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
                    val expanded = width >= 840.dp && height >= 520.dp && width > height
                    if (expanded) {
                        // 展开宽度（平板横屏）：连接/音效控制固定在左侧栏，主操作区占满右栏，
                        // 顶栏和底栏横跨整个内容区，避免把竖向卡片拉成大片空白。
                        val sideWidth = (width * 0.34f).coerceIn(360.dp, 420.dp)
                        Column(Modifier.fillMaxSize(), verticalArrangement = gap) {
                            header()
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = gap) {
                                Box(Modifier.width(sideWidth).fillMaxHeight()) {
                                    if (padOpen) controls(Modifier.fillMaxSize(), true)
                                    else controls(Modifier.fillMaxWidth(), true)
                                }
                                console(Modifier.weight(1f).fillMaxHeight())
                            }
                            footer()
                        }
                    } else if (width >= 600.dp) {
                        // 中等宽度（平板竖屏、折叠屏内屏、横屏手机）：单列居中，卡片按内容取高，
                        // 避免沿用手机的双栏拉伸导致卡片高度失真。高度充足时让卡片填满剩余
                        // 空间并把底栏沉到底部（打开音效面板时音效网格与控制台平分剩余高度）；
                        // 短窗口退回整页滚动。
                        val fillHeight = if (padOpen) height >= 720.dp else height >= 560.dp
                        val columnModifier = if (fillHeight) {
                            Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight()
                        } else {
                            Modifier.widthIn(max = 680.dp).fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        }
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Column(columnModifier, verticalArrangement = gap) {
                                header()
                                if (padOpen) {
                                    if (fillHeight) {
                                        controls(full.weight(1f), true)
                                        console(full.weight(1f))
                                    } else {
                                        val padHeight = (height * 0.50f).coerceIn(340.dp, 540.dp)
                                        controls(full.height(padHeight), true)
                                        val compactConsole = (height * 0.24f).coerceIn(180.dp, 240.dp)
                                        console(full.height(compactConsole))
                                    }
                                } else {
                                    // The page itself scrolls here, so the connection card must wrap its
                                    // content instead of adding a second, unbounded vertical scroll.
                                    controls(full, false)
                                    if (fillHeight) {
                                        console(full.weight(1f))
                                    } else {
                                        val consoleHeight = (height * 0.38f).coerceIn(300.dp, 420.dp)
                                        console(full.height(consoleHeight))
                                    }
                                }
                                footer()
                                if (!fillHeight) Spacer(Modifier.height(4.dp))
                            }
                        }
                    } else {
                        // Keep one focus tree when the IME opens. The page can scroll on small screens.
                        val pageHeight = height.coerceAtLeast(480.dp)
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).height(pageHeight),
                            verticalArrangement = gap,
                        ) {
                            header()
                            if (padOpen) {
                                controls(full.weight(1f), true)
                                console(full.height((pageHeight * 0.26f).coerceAtMost(200.dp)))
                            } else {
                                controls(full.heightIn(max = pageHeight - 276.dp), true)
                                console(full.weight(1f))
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
            stringResource(R.string.appName), fontWeight = FontWeight.Bold, fontSize = 21.sp,
            letterSpacing = (-0.5).sp, maxLines = 1,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier.background(tint.copy(alpha = 0.09f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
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
private fun ConnectionControls(state: AppUiState, vm: MainViewModel, scrollable: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val wifi = state.mode == ConnectionMode.Wifi
    val scrollModifier = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(
        Modifier.fillMaxWidth().then(scrollModifier).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.connectionModeLabel), Modifier.weight(1f),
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
                        ).heightIn(min = 40.dp).padding(horizontal = 4.dp),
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
        // 平板/大屏卡片有更充裕的空间，让表盘随可用高度放大而不再被手机尺寸上限锁死。
        val roomy = maxWidth >= 420.dp && height >= 320.dp
        val size = (height - 58.dp).coerceIn(86.dp, if (roomy) 300.dp else 216.dp).coerceAtMost(maxWidth)
        val diameter = (size * 0.49f).coerceIn(50.dp, if (roomy) 132.dp else 96.dp)
        val error = state.streamState == StreamState.Error
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                when {
                    running -> {
                        val level by vm.audioLevels.collectAsState(initial = 0f)
                        AudioVisualizer(Modifier.fillMaxSize(), level, colors.primary, state.visualizerStyle)
                    }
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
                modifier = Modifier.widthIn(max = 440.dp).padding(horizontal = 16.dp),
                color = if (error) colors.error else colors.onSurface,
                textAlign = TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 宽底栏把按钮排在一行，音频摘要靠右；手机上仍把摘要按钮限制在 160dp 以留出空间。
        val wideBar = maxWidth >= 420.dp
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                when {
                    wideBar -> Modifier.weight(1f, fill = false)
                    padAvailable -> Modifier.fillMaxWidth()
                    else -> Modifier.widthIn(max = 160.dp)
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MicButton(vm::toggleMute, primary = state.isMuted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, null, Modifier.size(18.dp))
                        Text(stringResource(if (state.isMuted) R.string.unmuteLabel else R.string.muteLabel))
                    }
                }
                if (padAvailable) SoundPadToggleButton(padOpen, vm::toggleSoundPadPanel)
                // 连接后出现：桌面端每秒回传的链路质量
                if (state.streamState == StreamState.Streaming) {
                    LinkQualityToggleButton(
                        isActive = linkPanelOpen,
                        rttMs = linkQuality?.rttMs,
                        onToggle = vm::toggleLinkPanel,
                    )
                }
            }
            if (!padAvailable) {
                Row(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                        .clickable(
                            onClickLabel = stringResource(R.string.audioSection),
                            role = Role.Button, onClick = onAudioSettings,
                        )
                        .heightIn(min = 48.dp),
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
        val fits = measurer.measure(summary, style, softWrap = false).size.width <= constraints.maxWidth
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
