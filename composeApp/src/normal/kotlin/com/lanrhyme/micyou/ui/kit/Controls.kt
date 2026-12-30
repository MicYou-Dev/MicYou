// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.kit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.reverienook.revo.ui.*

@Composable
internal fun MicTheme(
    dark: Boolean, oled: Boolean, expressive: Boolean, content: @Composable () -> Unit,
) {
    // MaterialKolor resolves the user's seed and wallpaper. RevoUI supplies the neutral surfaces.
    val palette = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    val style = RevoStyle(
        dark = dark,
        primary = palette.primary,
        radius = if (expressive) 18.dp else 12.dp,
        contrast = if (dark) RevoContrast.Standard else RevoContrast.High,
    )
    RevoTheme(style) {
        val c = RevoTheme.colors
        val background = if (oled) Color.Black else c.bg
        val scheme = palette.copy(
            background = background, onBackground = c.text,
            surface = c.panel, surfaceBright = c.panel, onSurface = c.text,
            surfaceContainer = background, surfaceContainerHigh = c.panelHi,
            surfaceVariant = c.panelHi, outlineVariant = c.hairline,
            primary = c.accent, onPrimary = c.onAccent,
        )
        MaterialTheme(colorScheme = scheme, shapes = shapes) {
            CompositionLocalProvider(LocalContentColor provides c.text, content = content)
        }
    }
}

@Composable
internal fun MicCategoryTitle(title: String) {
    Box(Modifier.semantics { heading() }) {
        RevoSettingCategoryTitle(title)
    }
}

@Composable
internal fun MicSettingsHeader(title: String, navigation: @Composable () -> Unit) =
    RevoSettingHeader(title, navigationIcon = navigation)

@Composable
internal fun panelShape(): Shape = RevoTheme.current.smoothCardShape

@Composable
internal fun MicButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    primary: Boolean = true, content: @Composable () -> Unit,
) = RevoButton(onClick, modifier, primary, enabled, content = content)

@Composable
internal fun MicIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    RevoIconButton(description, onClick, size = 48.dp, iconSize = 22.dp) { tint, size ->
        Icon(icon, null, Modifier.size(size), tint)
    }
}

@Composable
internal fun MicSegments(
    labels: List<String>, selected: Int, onSelect: (Int) -> Unit, icons: List<ImageVector> = emptyList(),
) {
    if (icons.isEmpty()) {
        RevoSegmentedBar(labels, selected, onSelect)
    } else {
        RevoSegmentedBar(labels.size, selected, onSelect, Modifier.fillMaxWidth().height(48.dp)) { i, active ->
            val tint = if (active) RevoTheme.colors.onAccent else RevoTheme.colors.subText
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icons[i], null, Modifier.size(18.dp), tint)
                Text(labels[i], color = tint, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MicInput(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    placeholder: String = "",
) = RevoTextInput(value, onValueChange, placeholder, modifier.trackTextFocus(), keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions, label = label)

@Composable
internal fun MicToggle(
    title: String,
    summary: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) = RevoSettingSwitch(title, checked, onChange, enabled = enabled, summary = summary)

@Composable
internal fun MicSelect(
    title: String, labels: List<String>, selected: Int, enabled: Boolean = true, summary: String = "",
    onSelect: (Int) -> Unit,
) = RevoSettingDropdown(title, labels, selected, onSelect, enabled = enabled, summary = summary)

@Composable
internal fun MicLink(title: String, summary: String, icon: ImageVector, onClick: (() -> Unit)? = null) {
    val leading: @Composable () -> Unit = { Icon(icon, null, Modifier.size(20.dp), RevoTheme.colors.accent) }
    if (onClick == null) RevoSettingItem(title, summary = summary, icon = leading)
    else RevoSettingNavigation(title, onClick, summary = summary, icon = leading)
}

@Composable
internal fun MicSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, onValueChangeFinished: (() -> Unit)? = null,
) = RevoSlider(value, onValueChange, modifier, valueRange, onValueChangeFinished = onValueChangeFinished)

@Composable
internal fun MicDialogSurface(onDismiss: () -> Unit, wide: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    RevoDialogSurface(onDismiss, maxWidth = if (wide) 620.dp else 440.dp, content = content)

@Composable
internal fun MicProgress(progress: Float) = RevoLinearProgressIndicator(progress, Modifier.fillMaxWidth())

@Composable
internal fun MicSwatch(color: Color, label: String, selected: Boolean, custom: Boolean, onClick: () -> Unit) =
    RevoSettingColorSwatch(color, label, onClick, selected = selected, custom = custom)

@Composable
internal fun MicSpectrum(hsv: FloatArray, onChange: (FloatArray) -> Unit, modifier: Modifier) {
    RevoHsvPicker(
        RevoHsv(hsv[0], hsv[1], hsv[2]),
        { onChange(floatArrayOf(it.hue, it.saturation, it.value)) },
        modifier,
    )
}

@Composable
internal fun MicSpinner() = RevoCircularProgressIndicator(modifier = Modifier.size(32.dp))
