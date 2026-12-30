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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog

// RevoUI's Android artifact requires API 23. Keep the page logic shared on API 21 and 22.
@Composable
internal fun MicTheme(
    dark: Boolean, oled: Boolean, expressive: Boolean, content: @Composable () -> Unit,
) {
    // Match the neutral page and card layers on the legacy Android build.
    val page = when {
        oled -> Color.Black
        dark -> Color(0xFF141416)
        else -> Color(0xFFF2F2F7)
    }
    val panel = if (dark) Color(0xFF1E1E22) else Color.White
    val scheme = MaterialTheme.colorScheme.copy(
        background = page, surfaceContainer = page, surface = panel, surfaceBright = panel,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

@Composable
internal fun MicCategoryTitle(title: String) {
    Text(title, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun MicSettingsHeader(title: String, navigation: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        navigation()
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
internal fun panelShape(): Shape = MaterialTheme.shapes.large

@Composable
internal fun MicButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    primary: Boolean = true, content: @Composable () -> Unit,
) {
    if (primary) Button(onClick, modifier, enabled) { content() }
    else FilledTonalButton(onClick, modifier, enabled) { content() }
}

@Composable
internal fun MicIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, description, Modifier.size(22.dp)) }
}

@Composable
internal fun MicSegments(
    labels: List<String>, selected: Int, onSelect: (Int) -> Unit, icons: List<ImageVector> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant, panelShape()).padding(3.dp)) {
        labels.forEachIndexed { i, label ->
            val active = selected == i
            val ink = if (active) colors.onPrimary else colors.onSurfaceVariant
            Row(
                Modifier.weight(1f).clip(panelShape()).background(if (active) colors.primary else Color.Transparent)
                    .selectable(active, role = Role.Tab) { onSelect(i) }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                icons.getOrNull(i)?.let { Icon(it, null, Modifier.size(18.dp), ink); Spacer(Modifier.width(6.dp)) }
                Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink)
            }
        }
    }
}

@Composable
internal fun MicInput(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    placeholder: String = "",
) {
    OutlinedTextField(value, onValueChange, modifier.trackTextFocus(), singleLine = true, label = { Text(label) },
        placeholder = { Text(placeholder) }, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions)
}

@Composable
private fun Item(
    title: String, summary: String, modifier: Modifier, icon: ImageVector? = null, trailing: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
internal fun MicToggle(
    title: String,
    summary: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Item(title, summary, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        Switch(checked, null, enabled = enabled)
    }
}

@Composable
internal fun MicSelect(
    title: String, labels: List<String>, selected: Int, enabled: Boolean = true, summary: String = "",
    onSelect: (Int) -> Unit,
) {
    var open by remember(enabled) { mutableStateOf(false) }
    Item(title, summary, Modifier.clickable(enabled && labels.isNotEmpty()) { open = true }) {
        Box {
            Text(labels.getOrNull(selected).orEmpty(), Modifier.widthIn(max = 150.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 13.sp)
            DropdownMenu(open, { open = false }) {
                labels.forEachIndexed { index, name ->
                    DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onSelect(index) })
                }
            }
        }
        Icon(Icons.Rounded.ArrowDropDown, null)
    }
}

@Composable
internal fun MicLink(title: String, summary: String, icon: ImageVector, onClick: (() -> Unit)? = null) {
    Item(title, summary, if (onClick == null) Modifier else Modifier.clickable(onClick = onClick), icon) {
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null)
    }
}

@Composable
internal fun MicSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, onValueChangeFinished: (() -> Unit)? = null,
) = Slider(value, onValueChange, modifier, valueRange = valueRange, onValueChangeFinished = onValueChangeFinished)

@Composable
internal fun MicDialogSurface(onDismiss: () -> Unit, wide: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss) {
        Surface(Modifier.fillMaxWidth(), shape = panelShape()) { Column(Modifier.padding(20.dp), content = content) }
    }
}

@Composable
internal fun MicProgress(progress: Float) = LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())

@Composable
internal fun MicSwatch(color: Color, label: String, selected: Boolean, custom: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .semantics { contentDescription = label }
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            if (custom || selected) Icon(if (custom) Icons.Rounded.Palette else Icons.Rounded.Check, null, tint = Color.White)
        }
    }
}

@Composable
internal fun MicSpinner() = CircularProgressIndicator(Modifier.size(32.dp))
