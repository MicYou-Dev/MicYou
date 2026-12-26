// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.R
import top.reverienook.revo.ui.*

// Only the API 21 fallback needs the button's interaction source. Jelly observes the touch directly.
internal fun Modifier.streamButtonPress(@Suppress("UNUSED_PARAMETER") source: MutableInteractionSource) =
    liquidJelly(maxOffset = 4.dp, clipShape = CircleShape)

@Composable
internal fun ConnectionFields(
    wifi: Boolean, ip: String, port: String, onIp: (String) -> Unit, onPort: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    var expanded by remember(wifi) { mutableStateOf(false) }
    val openPort = {
        focus.clearFocus()
        expanded = true
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (wifi) {
            MicInput(
                ip, onIp, stringResource(R.string.targetIpLabel), Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onNext = { openPort() }),
            )
        }
        Box(if (wifi) Modifier.width(96.dp) else Modifier.fillMaxWidth()) {
            PortButton(port, expanded, openPort)
            RevoNumberInputPopup(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                initialText = port,
                range = 1.0..65535.0,
                onConfirm = {
                    expanded = false
                    onPort(it.toInt().toString())
                },
                labels = RevoNumberInputLabels(
                    backspace = stringResource(R.string.keypadBackspace),
                    clear = stringResource(R.string.keypadClear),
                    cancel = stringResource(R.string.cancel),
                    confirm = stringResource(R.string.confirm),
                    moveLeft = stringResource(R.string.keypadLeft),
                    moveRight = stringResource(R.string.keypadRight),
                ),
            )
        }
    }
}

@Composable
private fun PortButton(port: String, expanded: Boolean, open: () -> Unit) {
    val colors = RevoTheme.colors
    val shape = RevoSmoothCornerShape(RevoTheme.corners.md)
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .pressScale(interaction).clip(shape).background(colors.panelHi)
            .border(1.dp, if (expanded) colors.accent else Color.Transparent, shape)
            .clickable(interaction, null, role = Role.Button, onClick = open)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tint = if (expanded) colors.accent else colors.icon
            Text(
                stringResource(R.string.portLabel), Modifier.weight(1f), fontSize = 12.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Medium, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.Dialpad, null, Modifier.size(14.dp), tint)
        }
        Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
            Text(port, fontSize = 14.sp, lineHeight = 20.sp, color = colors.text, maxLines = 1)
        }
    }
}
