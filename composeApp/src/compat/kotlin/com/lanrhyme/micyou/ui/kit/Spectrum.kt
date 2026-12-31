// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
internal fun MicSpectrum(hsv: FloatArray, onChange: (FloatArray) -> Unit, modifier: Modifier) {
    val latest by rememberUpdatedState(hsv)
    Column(modifier) {
        SaturationValuePanel(hsv[0], hsv[1], hsv[2], { s, v -> onChange(floatArrayOf(latest[0], s, v)) },
            Modifier.fillMaxWidth().weight(1f))
        Spacer(Modifier.height(12.dp))
        HueSlider(hsv[0], { onChange(floatArrayOf(it, latest[1], latest[2])) }, Modifier.fillMaxWidth().height(32.dp))
    }
}

private val HUE_GRADIENT_COLORS = listOf(
    Color.hsv(0f, 1f, 1f),
    Color.hsv(60f, 1f, 1f),
    Color.hsv(120f, 1f, 1f),
    Color.hsv(180f, 1f, 1f),
    Color.hsv(240f, 1f, 1f),
    Color.hsv(300f, 1f, 1f),
    Color.hsv(360f, 1f, 1f),
)

@Composable
private fun HueSlider(
    hue: Float,
    onHueChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val newHue = ((change.position.x / size.width) * 360f).coerceIn(0f, 360f)
                    onHueChanged(newHue)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val newHue = ((offset.x / size.width) * 360f).coerceIn(0f, 360f)
                    onHueChanged(newHue)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            drawRect(brush = Brush.horizontalGradient(HUE_GRADIENT_COLORS))

            // 绘制选择指示器
            val indicatorX = (hue / 360f) * width
            val indicatorY = height / 2f

            drawCircle(
                color = Color.White,
                radius = 10f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = Color.Black,
                radius = 10f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 1f)
            )
            drawCircle(
                color = Color.hsv(hue, 1f, 1f),
                radius = 6f,
                center = Offset(indicatorX, indicatorY)
            )
        }
    }
}

/**
 * 饱和度/明度选择面板
 */
@Composable
private fun SaturationValuePanel(
    hue: Float,
    saturation: Float,
    value: Float,
    onSaturationValueChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hueColor = remember(hue) { Color.hsv(hue, 1f, 1f) }
    Box(modifier = modifier.clip(RoundedCornerShape(8.dp))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        val sat = (change.position.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        onSaturationValueChanged(sat, v)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val sat = (offset.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                        onSaturationValueChanged(sat, v)
                    }
                }
        ) {
            val width = size.width
            val height = size.height

            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = height
                )
            )

            // 绘制选择指示器
            val indicatorX = saturation * width
            val indicatorY = (1f - value) * height

            drawCircle(
                color = Color.White,
                radius = 8f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = Color.Black,
                radius = 8f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 1f)
            )
        }
    }
}
