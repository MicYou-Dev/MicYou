// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.lanrhyme.micyou.theme.DefaultSeedArgb
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.ui.kit.*

private val seeds = listOf(
    DefaultSeedArgb, 0xFF9D8BC9L, 0xFFBD8D8BL, 0xFFBDA989L, 0xFF768A5AL,
    0xFF4A672DL, 0xFF72A29BL, 0xFF7198AEL, 0xFF625A8AL, 0xFF8A665AL, 0xFF888888L,
)

private fun Color.hex() = "#%06X".format(toArgb() and 0xffffff)
private fun Color.hsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeColors(selected: Long, onSelect: (Long) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.themeColorLabel), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            seeds.forEach { seed ->
                val color = Color(seed.toInt())
                MicSwatch(color, color.hex(), selected == seed, false) { onSelect(seed) }
            }
            MicSwatch(Color(selected.toInt()), stringResource(R.string.colorPickerTitle),
                selected !in seeds, true) { picking = true }
        }
    }
    if (picking) {
        ColorDialog(Color(selected.toInt()), { picking = false }) {
            onSelect(it.toArgb().toLong() and 0xFFFFFFFFL)
            picking = false
        }
    }
}

@Composable
private fun ColorDialog(initial: Color, dismiss: () -> Unit, confirm: (Color) -> Unit) {
    var hsv by remember(initial) { mutableStateOf(initial.hsv()) }
    var hex by remember(initial) { mutableStateOf(initial.hex()) }
    val current = Color.hsv(hsv[0], hsv[1], hsv[2])
    val valid = hex.length == 7 && hex.startsWith('#')
    MicDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.colorPickerTitle)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MicSpectrum(hsv, {
                    hsv = it
                    hex = Color.hsv(it[0], it[1], it[2]).hex()
                }, Modifier.widthIn(max = 264.dp).fillMaxWidth().aspectRatio(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(40.dp).background(current, CircleShape))
                    MicInput(hex, { entry ->
                        val digits = entry.trim().removePrefix("#").uppercase()
                        if (digits.length <= 6 && digits.all { it in "0123456789ABCDEF" }) {
                            hex = "#$digits"
                            if (digits.length == 6) {
                                hsv = Color(digits.toInt(16) or 0xFF000000.toInt()).hsv().also {
                                    if (it[1] == 0f) it[0] = hsv[0]
                                }
                            }
                        }
                    }, "HEX", Modifier.weight(1f), KeyboardOptions(keyboardType = KeyboardType.Ascii))
                }
                if (!valid) Text(stringResource(R.string.hexFormatError), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { MicButton({ confirm(current) }, enabled = valid) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { MicButton(dismiss, primary = false) { Text(stringResource(R.string.cancel)) } },
    )
}
