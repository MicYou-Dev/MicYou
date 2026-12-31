// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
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

private enum class SettingsTab(val titleRes: Int, val icon: ImageVector) {
    General(R.string.generalSection, Icons.Rounded.Tune),
    Appearance(R.string.appearanceSection, Icons.Rounded.Palette),
    Audio(R.string.audioSection, Icons.Rounded.GraphicEq),
    About(R.string.aboutSection, Icons.Rounded.Info),
}

@Composable
internal fun MobileSettingsPage(
    viewModel: MainViewModel, onClose: () -> Unit, hazeState: HazeState?, start: SettingsStart,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val background = state.backgroundSettings
    val wallpaper = background.hasCustomBackground && !(state.oledPureBlack && isDarkThemeActive(state.themeMode))
    val cardOpacity = if (wallpaper) background.cardOpacity else 1f
    val section = SettingsSection(cardOpacity, hazeState)
    val context = LocalContext.current
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (FloatingMuteOverlay.canDrawOverlays(context)) {
            viewModel.setFloatingMuteButton(true)
            viewModel.showSnackbar(context.getString(R.string.floatingMuteEnabled))
        } else {
            viewModel.showSnackbar(context.getString(R.string.floatingMutePermissionDenied))
        }
    }
    val onOverlayToggle: (Boolean) -> Unit = { enabled ->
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
    var selectedTab by rememberSaveable(start) {
        mutableStateOf(if (start == SettingsStart.Audio) SettingsTab.Audio else SettingsTab.General)
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(if (wallpaper) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 600.dp && maxWidth > maxHeight
        val isTablet = isWide && maxWidth >= 820.dp && maxHeight >= 520.dp

        if (isWide) {
            val horizontalPad = if (isTablet) 24.dp else 14.dp
            val verticalPad = if (isTablet) 16.dp else 8.dp
            val navWidth = if (isTablet) 244.dp else 204.dp
            val paneGap = if (isTablet) 16.dp else 12.dp
            val headerGap = if (isTablet) 12.dp else 8.dp
            Box(
                Modifier.fillMaxSize()
                    .symmetricSafeDrawingPadding(true)
                    .padding(horizontal = horizontalPad, vertical = verticalPad),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier.widthIn(max = 1120.dp).fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(headerGap),
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(paneGap),
                    ) {
                        Row(
                            Modifier.width(navWidth),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MicIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close), onClose)
                            Text(
                                stringResource(R.string.settingsTitle),
                                modifier = Modifier.semantics { heading() },
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isTablet) 20.sp else 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            stringResource(selectedTab.titleRes),
                            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isTablet) 18.sp else 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(paneGap),
                    ) {
                        Panel(cardOpacity, hazeState, Modifier.width(navWidth)) {
                            Column(
                                Modifier.fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SettingsTab.entries.forEach { tab ->
                                    val active = selectedTab == tab
                                    val colors = MaterialTheme.colorScheme
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .background(if (active) colors.primary.copy(alpha = 0.16f) else Color.Transparent)
                                            .selectable(selected = active, role = Role.Tab) { selectedTab = tab }
                                            .heightIn(min = 48.dp)
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = if (active) colors.primary else colors.onSurfaceVariant,
                                        )
                                        Text(
                                            stringResource(tab.titleRes),
                                            fontSize = 14.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (active) colors.primary else colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        key(selectedTab) {
                            Column(
                                Modifier.weight(1f).fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 16.dp),
                            ) {
                                section.Group(selectedTab.titleRes, showTitle = false) {
                                    when (selectedTab) {
                                        SettingsTab.General -> GeneralSettings(state, viewModel, onOverlayToggle)
                                        SettingsTab.Appearance -> AppearanceSettings(state, viewModel)
                                        SettingsTab.Audio -> AudioSettingsPage(state, viewModel)
                                        SettingsTab.About -> AboutSettings(viewModel)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
                    item { section.Group(R.string.generalSection) { GeneralSettings(state, viewModel, onOverlayToggle) } }
                    item { section.Group(R.string.appearanceSection) { AppearanceSettings(state, viewModel) } }
                    item { section.Group(R.string.audioSection) { AudioSettingsPage(state, viewModel) } }
                    item { section.Group(R.string.aboutSection) { AboutSettings(viewModel) } }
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
    fun Group(title: Int, showTitle: Boolean = true, content: @Composable SettingsSection.() -> Unit) {
        if (showTitle) MicCategoryTitle(stringResource(title))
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
        val counts = remember(s.reconnectRetryCount) {
            sortedSetOf(1, 2, 3, 5, 10, 20, s.reconnectRetryCount).toList()
        }
        val intervals = remember(s.reconnectIntervalSeconds) {
            sortedSetOf(3, 5, 10, 15, 30, 60, s.reconnectIntervalSeconds).toList()
        }
        val periods = remember(s.reconnectPeriodicMinutes) {
            sortedSetOf(0, 1, 2, 5, 10, 30, 60, s.reconnectPeriodicMinutes).toList()
        }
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
    val labelText = stringResource(label)
    val valueText = if (max == 1f) "${(value * 100).toInt()}%" else "${value.toInt()} px"
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(labelText, fontSize = 14.sp)
        Text(valueText, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }
    MicSlider(
        value,
        change,
        Modifier.fillMaxWidth().semantics { contentDescription = "$labelText: $valueText" },
        0f..max,
    )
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
    val language = Locale.getDefault().language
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
