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

            // 绘制色相渐变条
            for (x in 0..width.toInt() step 2) {
                val hueValue = (x / width) * 360f
                val color = Color.hsv(hueValue, 1f, 1f)
                drawLine(
                    color = color,
                    start = Offset(x.toFloat(), 0f),
                    end = Offset(x.toFloat(), height),
                    strokeWidth = 2f
                )
            }

            // 绘制选择指示器
            val indicatorX = (hue / 360f) * width
            val indicatorY = height / 2f

            // 外圈白色
            drawCircle(
                color = Color.White,
                radius = 10f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 3f)
            )
            // 内圈黑色
            drawCircle(
                color = Color.Black,
                radius = 10f,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 1f)
            )
            // 中心填充当前色相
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

            // 绘制基础色相渐变（从左到右：白色 -> 纯色）
            // 使用最大明度(V=1)来绘制，这样面板背景不会随选择改变
            for (x in 0..width.toInt() step 2) {
                val sat = x / width
                val color = Color.hsv(hue, sat, 1f) // 始终使用 V=1
                drawLine(
                    color = color,
                    start = Offset(x.toFloat(), 0f),
                    end = Offset(x.toFloat(), height),
                    strokeWidth = 2f
                )
            }

            // 绘制明度渐变遮罩（从上到下：透明 -> 黑色）
            // 这样无论选择什么颜色，面板左上角始终是白色
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,  // 顶部保持原色（白色到纯色）
                        Color.Black          // 底部变为黑色
                    ),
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
