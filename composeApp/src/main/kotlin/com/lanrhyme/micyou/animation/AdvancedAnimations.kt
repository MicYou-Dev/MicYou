/*
 * MicYou — Turns your Android device into a high-quality PC microphone.
 * Copyright (C) 2026 LanRhyme <https://github.com/MicYou-Dev/MicYou>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version, with the MicYou Plugin Exception.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */

package com.lanrhyme.micyou.animation

import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import kotlin.math.pow

object EasingFunctions {
    val EaseInOutCubic: Easing = Easing { x ->
        if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }
}

@Composable
fun rememberGlowAnimationState(
    minValue: Float = 0.2f,
    maxValue: Float = 0.5f,
    durationMillis: Int = 2000,
    reducedMotion: Boolean = false,
): State<Float> {
    if (reducedMotion) return remember(minValue, maxValue) { mutableFloatStateOf((minValue + maxValue) / 2f) }
    val transition = rememberInfiniteTransition(label = "GlowTransition")
    return transition.animateFloat(
        initialValue = minValue,
        targetValue = maxValue,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = EasingFunctions.EaseInOutCubic),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "GlowAlpha",
    )
}

@Composable
fun rememberRotationAnimationState(
    durationMillis: Int = 2500,
    reducedMotion: Boolean = false,
): State<Float> {
    if (reducedMotion) return remember { mutableFloatStateOf(0f) }
    val transition = rememberInfiniteTransition(label = "RotationTransition")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "Rotation",
    )
}

@Composable
fun rememberWaveAnimationState(
    durationMillis: Int = 2500,
    reducedMotion: Boolean = false,
): State<Float> = rememberRotationAnimationState(durationMillis, reducedMotion)
