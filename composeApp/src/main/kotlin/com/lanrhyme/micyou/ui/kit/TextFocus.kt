// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.kit

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager

private class Field {
    var coordinates: LayoutCoordinates? = null
}

private class TextFocus {
    var active: Field? = null
    var container: LayoutCoordinates? = null
}

private val LocalTextFocus = staticCompositionLocalOf<TextFocus?> { null }

@Composable
internal fun Modifier.trackTextFocus(): Modifier {
    val focus = LocalTextFocus.current ?: return this
    val field = remember { Field() }
    DisposableEffect(field) {
        onDispose { if (focus.active === field) focus.active = null }
    }
    return onGloballyPositioned { field.coordinates = it }.onFocusChanged {
        if (it.hasFocus) focus.active = field
        else if (focus.active === field) focus.active = null
    }
}

/** Observe touches without consuming them. Each dialog owns its own focus manager and coordinates. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextFocusBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val focus = remember { TextFocus() }
    val manager = LocalFocusManager.current
    val imeVisible = WindowInsets.isImeVisible
    var wasVisible by remember { mutableStateOf(imeVisible) }
    LaunchedEffect(imeVisible) {
        if (wasVisible && !imeVisible && focus.active != null) manager.clearFocus()
        wasVisible = imeVisible
    }
    CompositionLocalProvider(LocalTextFocus provides focus) {
        Box(
            modifier.onGloballyPositioned { focus.container = it }.pointerInput(manager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val field = focus.active ?: return@awaitEachGesture
                    val container = focus.container ?: return@awaitEachGesture
                    val input = field.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                    if (container.localBoundingBoxOf(input).contains(down.position)) return@awaitEachGesture

                    // Wait until release so hiding the IME cannot move a button away from the finger.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                    if (focus.active === field) manager.clearFocus()
                }
            },
            content = content,
        )
    }
}
