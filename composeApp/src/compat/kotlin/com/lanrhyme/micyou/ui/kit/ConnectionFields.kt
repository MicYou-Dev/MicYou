// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lanrhyme.micyou.R

internal fun Modifier.streamButtonPress(source: MutableInteractionSource) = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.52f), label = "press")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

// RevoUI requires API 23. Keep the Android numeric IME on legacy builds.
@Composable
internal fun ConnectionFields(
    wifi: Boolean, ip: String, port: String, onIp: (String) -> Unit, onPort: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (wifi) {
            MicInput(
                ip, onIp, stringResource(R.string.targetIpLabel), Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Uri),
            )
        }
        MicInput(
            port, onPort, stringResource(R.string.portLabel),
            if (wifi) Modifier.width(96.dp) else Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Number),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}
