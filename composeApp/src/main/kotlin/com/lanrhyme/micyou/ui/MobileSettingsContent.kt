// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.audio.ChannelCount
import com.lanrhyme.micyou.audio.HardwareAecSessionStatus
import com.lanrhyme.micyou.audio.SampleRate
import com.lanrhyme.micyou.audio.availableAudioFormats
import com.lanrhyme.micyou.audio.displayedAudioSourceName
import com.lanrhyme.micyou.audio.getAudioSourceOptions
import com.lanrhyme.micyou.theme.*
import com.lanrhyme.micyou.ui.compose.haze.HazeState
import com.lanrhyme.micyou.ui.dialog.ContributorsDialog
import com.lanrhyme.micyou.ui.dialog.SponsorsDialog
import com.lanrhyme.micyou.ui.kit.*
import com.lanrhyme.micyou.ui.overlay.FloatingMuteOverlay
import com.lanrhyme.micyou.util.AppLanguage
import com.lanrhyme.micyou.util.OpenSourceLibrariesList
import com.lanrhyme.micyou.util.getAppVersion
import com.lanrhyme.micyou.viewmodel.*

internal enum class SettingsStart(val index: Int) { General(0), Audio(2) }

@Composable
internal fun MobileSettingsPage(
    viewModel: MainViewModel, onClose: () -> Unit, hazeState: HazeState?, start: SettingsStart,
) {
    val state by viewModel.uiState.collectAsState()
    val background = state.backgroundSettings
    val wallpaper = background.hasCustomBackground && !(state.oledPureBlack && isDarkThemeActive(state.themeMode))
    val section = SettingsSection(if (wallpaper) background.cardOpacity else 1f, hazeState)
    val context = LocalContext.current
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (FloatingMuteOverlay.canDrawOverlays(context)) {
            viewModel.setFloatingMuteButton(true)
            viewModel.showSnackbar(context.getString(R.string.floatingMuteEnabled))
        } else {
            viewModel.showSnackbar(context.getString(R.string.floatingMutePermissionDenied))
        }
    }

    val generalContent: @Composable SettingsSection.() -> Unit = {
        GeneralSettings(state, viewModel) { enabled ->
            when {
                !enabled -> viewModel.setFloatingMuteButton(false)
                FloatingMuteOverlay.canDrawOverlays(context) -> {
                    viewModel.setFloatingMuteButton(true)
                    viewModel.showSnackbar(context.getString(R.string.floatingMuteEnabled))
                }
                else -> {
                    viewModel.showSnackbar(context.getString(R.string.floatingMutePermissionRequest))
                    FloatingMuteOverlay.overlayPermissionIntent(context)?.let { overlayPermission.launch(it) }
                }
            }
        }
    }
    val appearanceContent: @Composable SettingsSection.() -> Unit = { AppearanceSettings(state, viewModel) }
    val audioContent: @Composable SettingsSection.() -> Unit = { AudioSettingsPage(state, viewModel) }
    val aboutContent: @Composable SettingsSection.() -> Unit = { AboutSettings(viewModel) }

    Column(
        Modifier.fillMaxSize()
            .background(if (wallpaper) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
            .safeDrawingPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= 840.dp) {
                // 大屏设置：左侧分类导航 + 右侧当前分类，不再把全部设置挤在中间一条窄列。
                var selectedSection by rememberSaveable { mutableStateOf(start.index) }
                val categories = listOf(
                    Triple(0, R.string.generalSection, Icons.Rounded.Settings),
                    Triple(1, R.string.appearanceSection, Icons.Rounded.Palette),
                    Triple(2, R.string.audioSection, Icons.Rounded.Mic),
                    Triple(3, R.string.aboutSection, Icons.Rounded.Info),
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Column(Modifier.width(232.dp).fillMaxHeight()) {
                        MicSettingsHeader(stringResource(R.string.settingsTitle)) {
                            MicIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close), onClose)
                        }
                        Spacer(Modifier.height(12.dp))
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (category in categories) {
                                val (index, title, icon) = category
                                MicButton(
                                    onClick = { selectedSection = index },
                                    modifier = Modifier.fillMaxWidth(),
                                    primary = selectedSection == index,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(icon, null, Modifier.size(18.dp))
                                        Text(stringResource(title))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(20.dp))
                    LazyColumn(
                        Modifier.weight(1f, fill = false).widthIn(max = 760.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        item {
                            when (selectedSection) {
                                1 -> section.Group(R.string.appearanceSection, appearanceContent)
                                2 -> section.Group(R.string.audioSection, audioContent)
                                3 -> section.Group(R.string.aboutSection, aboutContent)
                                else -> section.Group(R.string.generalSection, generalContent)
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.widthIn(max = 712.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                        MicSettingsHeader(stringResource(R.string.settingsTitle)) {
                            MicIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close), onClose)
                        }
                    }
                    LazyColumn(
                        Modifier.widthIn(max = 712.dp).fillMaxWidth().weight(1f),
                        state = rememberLazyListState(initialFirstVisibleItemIndex = start.index),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    ) {
                        item { section.Group(R.string.generalSection, generalContent) }
                        item { section.Group(R.string.appearanceSection, appearanceContent) }
                        item { section.Group(R.string.audioSection, audioContent) }
                        item { section.Group(R.string.aboutSection, aboutContent) }
                    }
                }
            }
        }
    }
    if (state.showMirrorCdkDialog) {
        MirrorCdkDialog(state.mirrorCdk, viewModel::dismissMirrorCdkDialog, viewModel::confirmMirrorCdk)
    }
}

private class SettingsSection(val opacity: Float, val haze: HazeState?) {
    @Composable
    fun Group(title: Int, content: @Composable SettingsSection.() -> Unit) {
        MicCategoryTitle(stringResource(title))
        Column(Modifier.clip(panelShape()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            this@SettingsSection.content()
        }
    }

    @Composable
    fun Tile(content: @Composable () -> Unit) {
        Panel(opacity, haze, Modifier.fillMaxWidth(), MaterialTheme.shapes.extraSmall, content)
    }
}

@Composable
private fun SettingsSection.GeneralSettings(s: AppUiState, vm: MainViewModel, onOverlay: (Boolean) -> Unit) {
    Tile {
        MicSelect(stringResource(R.string.languageLabel), AppLanguage.entries.map {
            if (it == AppLanguage.System) stringResource(R.string.themeSystem) else it.label
        }, s.language.ordinal) {
            vm.setLanguage(AppLanguage.entries[it])
        }
    }
    Tile {
        MicSelect(stringResource(R.string.transportProtocolLabel), TransportProtocol.entries.map { it.label },
            s.transportProtocol.ordinal) { vm.setTransportProtocol(TransportProtocol.entries[it]) }
    }
    Tile {
        MicToggle(stringResource(R.string.autoStartLabel), stringResource(R.string.autoStartDesc), s.autoStart, vm::setAutoStart)
    }
    Tile {
        MicToggle(stringResource(R.string.autoReconnectLabel), stringResource(R.string.autoReconnectDesc),
            s.autoReconnect, vm::setAutoReconnect)
    }
    if (s.autoReconnect) {
        val counts = sortedSetOf(1, 2, 3, 5, 10, 20, s.reconnectRetryCount).toList()
        val intervals = sortedSetOf(3, 5, 10, 15, 30, 60, s.reconnectIntervalSeconds).toList()
        val periods = sortedSetOf(0, 1, 2, 5, 10, 30, 60, s.reconnectPeriodicMinutes).toList()
        Tile {
            MicSelect(stringResource(R.string.reconnectRetryCountLabel),
                counts.map { stringResource(R.string.reconnectRetryCountValue, it) }, counts.indexOf(s.reconnectRetryCount)
            ) { vm.setReconnectRetryCount(counts[it]) }
        }
        Tile {
            MicSelect(stringResource(R.string.reconnectIntervalLabel),
                intervals.map { stringResource(R.string.reconnectIntervalValue, it) }, intervals.indexOf(s.reconnectIntervalSeconds)
            ) { vm.setReconnectIntervalSeconds(intervals[it]) }
        }
        Tile {
            MicSelect(stringResource(R.string.reconnectPeriodicLabel), periods.map {
                if (it == 0) stringResource(R.string.reconnectPeriodicOff) else stringResource(R.string.reconnectPeriodicValue, it)
            }, periods.indexOf(s.reconnectPeriodicMinutes)) { vm.setReconnectPeriodicMinutes(periods[it]) }
        }
    }
    Tile {
        MicToggle(stringResource(R.string.keepScreenOnLabel), stringResource(R.string.keepScreenOnDesc),
            s.keepScreenOn, vm::setKeepScreenOn)
    }
    Tile {
        MicToggle(stringResource(R.string.floatingMuteLabel), stringResource(R.string.floatingMuteDesc),
            s.floatingMuteButton, onOverlay)
    }
    Tile {
        MicToggle(stringResource(R.string.autoCheckUpdateLabel), stringResource(R.string.autoCheckUpdateDesc),
            s.autoCheckUpdate, vm::setAutoCheckUpdate)
    }
    Tile {
        MicToggle(stringResource(R.string.mirrorDownloadLabel), stringResource(R.string.mirrorDownloadDesc),
            s.useMirrorDownload, vm::setUseMirrorDownload)
    }
}

@Composable
private fun SettingsSection.AppearanceSettings(s: AppUiState, vm: MainViewModel) {
    Tile {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.themeLabel), fontWeight = FontWeight.Medium, fontSize = 14.sp)
            MicSegments(
                listOf(stringResource(R.string.themeSystem), stringResource(R.string.themeLight), stringResource(R.string.themeDark)),
                s.themeMode.ordinal, { vm.setThemeMode(ThemeMode.entries[it]) },
            )
        }
    }
    if (isDynamicColorSupported()) {
        Tile {
            MicToggle(stringResource(R.string.useDynamicColorLabel), stringResource(R.string.useDynamicColorDesc),
                s.useDynamicColor, vm::setUseDynamicColor)
        }
    }
    if (!s.useDynamicColor || !isDynamicColorSupported()) {
        Tile {
            ThemeColors(s.seedColor, vm::setSeedColor)
        }
    }
    Tile {
        MicSelect(stringResource(R.string.paletteStyleLabel), PaletteStyle.entries.map {
            when (it) {
                PaletteStyle.TonalSpot -> stringResource(R.string.paletteStyleTonal)
                PaletteStyle.Vibrant -> stringResource(R.string.paletteStyleVibrant)
                PaletteStyle.Expressive -> stringResource(R.string.paletteStyleExpressive)
                PaletteStyle.Monochrome -> stringResource(R.string.paletteStyleMonochrome)
                PaletteStyle.Rainbow -> stringResource(R.string.paletteStyleRainbow)
                PaletteStyle.Neutral -> stringResource(R.string.paletteStyleNeutral)
                PaletteStyle.FruitSalad -> stringResource(R.string.paletteStyleFruitSalad)
                PaletteStyle.Fidelity -> stringResource(R.string.paletteStyleFidelity)
                PaletteStyle.Content -> stringResource(R.string.paletteStyleContent)
            }
        },
            s.paletteStyle.ordinal, summary = stringResource(R.string.paletteStyleDesc)
        ) { vm.setPaletteStyle(PaletteStyle.entries[it]) }
    }
    Tile {
        MicToggle(stringResource(R.string.oledPureBlackLabel), stringResource(R.string.oledPureBlackDesc),
            s.oledPureBlack, vm::setOledPureBlack)
    }
    Tile {
        MicToggle(stringResource(R.string.useExpressiveShapesLabel), stringResource(R.string.useExpressiveShapesDesc),
            s.useExpressiveShapes, vm::setUseExpressiveShapes)
    }
    val visualizers = VisualizerStyle.entries.map {
        stringResource(when (it) {
            VisualizerStyle.VolumeRing -> R.string.visualizerStyleVolumeRing
            VisualizerStyle.Ripple -> R.string.visualizerStyleRipple
            VisualizerStyle.Bars -> R.string.visualizerStyleBars
            VisualizerStyle.Wave -> R.string.visualizerStyleWave
            VisualizerStyle.Glow -> R.string.visualizerStyleGlow
            VisualizerStyle.Particles -> R.string.visualizerStyleParticles
        })
    }
    Tile {
        MicSelect(stringResource(R.string.visualizerStyleLabel), visualizers, s.visualizerStyle.ordinal) {
            vm.setVisualizerStyle(VisualizerStyle.entries[it])
        }
    }
    val bg = s.backgroundSettings
    Tile {
        MicLink(stringResource(R.string.backgroundSettingsLabel), stringResource(R.string.selectBackgroundImage),
            Icons.Rounded.Image, vm::pickBackgroundImage)
    }
    if (bg.hasCustomBackground) {
        Tile {
            Column(Modifier.padding(horizontal = 18.dp)) {
                BackgroundSlider(R.string.backgroundBrightnessLabel, bg.brightness, vm::setBackgroundBrightness)
                BackgroundSlider(R.string.backgroundBlurLabel, bg.blurRadius, vm::setBackgroundBlur, 50f)
                BackgroundSlider(R.string.cardOpacityLabel, bg.cardOpacity, vm::setCardOpacity)
            }
        }
        Tile {
            MicToggle(stringResource(R.string.enableHazeEffectLabel), stringResource(R.string.enableHazeEffectDesc),
                bg.enableHazeEffect, vm::setEnableHazeEffect)
        }
        Tile {
            MicLink(stringResource(R.string.clearBackgroundImage), "", Icons.Rounded.DeleteOutline, vm::clearBackgroundImage)
        }
    }
}

@Composable
private fun BackgroundSlider(label: Int, value: Float, change: (Float) -> Unit, max: Float = 1f) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), fontSize = 14.sp)
        Text(if (max == 1f) "${(value * 100).toInt()}%" else "${value.toInt()} px",
            color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }
    MicSlider(value, change, Modifier.fillMaxWidth(), 0f..max)
}

@Composable
private fun SettingsSection.AudioSettingsPage(s: AppUiState, vm: MainViewModel) {
    Tile {
        MicToggle(stringResource(R.string.autoConfigLabel), stringResource(R.string.autoConfigDesc),
            s.isAutoConfig, vm::setAutoConfig)
    }
    Tile {
        MicSelect(stringResource(R.string.sampleRateLabel), SampleRate.entries.map { "${it.value} Hz" },
            s.sampleRate.ordinal, !s.isAutoConfig) { vm.setSampleRate(SampleRate.entries[it]) }
    }
    Tile {
        MicSelect(stringResource(R.string.channelCountLabel), ChannelCount.entries.map { it.localizedLabel() },
            s.channelCount.ordinal, !s.isAutoConfig) { vm.setChannelCount(ChannelCount.entries[it]) }
    }
    val formats = availableAudioFormats()
    Tile {
        MicSelect(stringResource(R.string.audioFormatLabel), formats.map { it.label },
            formats.indexOf(s.audioFormat), !s.isAutoConfig) { vm.setAudioFormat(formats[it]) }
    }
    val sources = getAudioSourceOptions()
    val effectiveSourceName = displayedAudioSourceName(
        savedSourceName = s.androidAudioSourceName,
        enableAec = s.enableHardwareAec,
        activeAudioSource = s.activeAudioSource,
    )
    Tile {
        MicSelect(stringResource(R.string.audioSourceLabel),
            sources.map { source -> source.labelRes?.let { stringResource(it) } ?: source.label ?: source.name },
            sources.indexOfFirst { it.name == effectiveSourceName }.coerceAtLeast(0),
            sources.isNotEmpty() && !s.enableHardwareAec,
        ) { vm.setAndroidAudioSource(sources[it].name) }
    }
    val aecSummary = when {
        !s.isHardwareAecAvailable -> stringResource(R.string.hardwareAecUnavailable)
        s.aecSessionStatus == HardwareAecSessionStatus.Failed -> stringResource(R.string.hardwareAecSessionFailed)
        else -> stringResource(R.string.hardwareAecDesc)
    }
    Tile {
        MicToggle(
            stringResource(R.string.hardwareAecLabel),
            aecSummary,
            s.enableHardwareAec,
            vm::setEnableHardwareAec,
            enabled = s.isHardwareAecAvailable,
        )
    }
}

@Composable
private fun SettingsSection.AboutSettings(vm: MainViewModel) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    var license by remember { mutableStateOf(false) }
    var contributors by remember { mutableStateOf(false) }
    var sponsors by remember { mutableStateOf(false) }
    val repository = "https://github.com/MicYou-Dev/MicYou"
    Tile {
        MicLink(stringResource(R.string.versionLabel), getAppVersion() + " · " + stringResource(R.string.checkUpdate),
            Icons.Rounded.Info, vm::checkUpdateManual)
    }
    Tile {
        MicLink(stringResource(R.string.developerLabel), "LanRhyme、ChinsaaWei、ChouChiu", Icons.Rounded.Person)
    }
    Tile {
        MicLink(stringResource(R.string.githubRepoLabel), repository, Icons.Rounded.Language) { uri.openUri(repository) }
    }
    Tile {
        MicLink(stringResource(R.string.contributorsLabel), stringResource(R.string.contributorsDesc),
            Icons.Rounded.People) { contributors = true }
    }
    Tile {
        MicLink(stringResource(R.string.sponsorsLabel), stringResource(R.string.sponsorsDesc),
            Icons.Rounded.Favorite) { sponsors = true }
    }
    Tile {
        MicLink(stringResource(R.string.openSourceLicense), stringResource(R.string.viewLibraries),
            Icons.Rounded.Description) { license = true }
    }
    Tile {
        MicLink(stringResource(R.string.exportLog), stringResource(R.string.exportLogDesc),
            Icons.AutoMirrored.Rounded.TextSnippet) {
            vm.exportLog { path ->
                vm.showSnackbar(if (path == null) context.getString(R.string.logExportFailed)
                else context.getString(R.string.logExported, path))
            }
        }
    }
    Tile {
        MicLink(stringResource(R.string.softwareIntro), stringResource(R.string.introText), Icons.Rounded.Mic)
    }
    if (contributors) ContributorsDialog { contributors = false }
    if (sponsors) SponsorsDialog { sponsors = false }
    if (license) {
        MicDialog(
            onDismissRequest = { license = false },
            title = { Text(stringResource(R.string.licensesTitle)) },
            text = { OpenSourceLibrariesList() },
            confirmButton = { MicButton({ license = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
private fun MirrorCdkDialog(cdk: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val uri = LocalUriHandler.current
    val language = androidx.compose.ui.text.intl.Locale.current.language
    var input by remember(cdk) { mutableStateOf(cdk) }
    MicDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mirrorCdkLabel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.mirrorCdkDesc))
                MicInput(input, { input = it }, stringResource(R.string.mirrorCdkLabel), Modifier.fillMaxWidth(),
                    placeholder = stringResource(R.string.mirrorCdkPlaceholder))
                MicButton({
                    val locale = if (language == "zh") "zh" else "en"
                    uri.openUri("https://mirrorchyan.com/$locale/get-start")
                }, primary = false) { Text(stringResource(R.string.mirrorCdkGetLink)) }
            }
        },
        confirmButton = {
            MicButton({ onConfirm(input) }, enabled = input.isNotBlank()) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { MicButton(onDismiss, primary = false) { Text(stringResource(R.string.cancel)) } },
    )
}
