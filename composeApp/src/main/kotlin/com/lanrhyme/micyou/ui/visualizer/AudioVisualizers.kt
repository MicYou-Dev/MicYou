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

package com.lanrhyme.micyou.ui.visualizer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lanrhyme.micyou.animation.rememberGlowAnimationState
import com.lanrhyme.micyou.animation.rememberRotationAnimationState
import com.lanrhyme.micyou.animation.rememberWaveAnimationState
import com.lanrhyme.micyou.util.isReducedMotionEnabled
import com.lanrhyme.micyou.viewmodel.VisualizerStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object VisualizerConstants {
    const val VOLUME_RING_BASE_RADIUS_FACTOR = 0.85f
    const val VOLUME_RING_STROKE_WIDTH_DP = 8
    const val VOLUME_RING_TICK_COUNT = 60
    const val VOLUME_RING_MAJOR_TICK_INTERVAL = 5
    const val VOLUME_RING_MAJOR_TICK_LENGTH_DP = 6
    const val VOLUME_RING_MINOR_TICK_LENGTH_DP = 3
    const val VOLUME_RING_INNER_GLOW_RADIUS_FACTOR = 0.6f

    const val RIPPLE_RING_COUNT = 4
    const val RIPPLE_BAR_COUNT = 48
    const val RIPPLE_BASE_INNER_RADIUS = 0.45f
    const val RIPPLE_BAR_HEIGHT_FACTOR = 0.18f
    const val RIPPLE_RING_WIDTH_BASE = 4f
    const val RIPPLE_GLOW_STEPS = 8

    const val BARS_COUNT = 48
    const val BARS_INNER_RADIUS_FACTOR = 0.35f
    const val BARS_HEIGHT_FACTOR = 0.35f

    const val WAVE_COUNT = 3
    const val WAVE_SEGMENTS = 72
    const val WAVE_BASE_RADIUS_FACTOR = 0.4f
    const val WAVE_RADIUS_INCREMENT = 0.15f
    const val WAVE_AMPLITUDE_FACTOR = 0.08f
    const val WAVE_CENTER_RADIUS_FACTOR = 0.25f

    const val GLOW_LAYERS = 12
    const val GLOW_RAY_COUNT = 8
    const val GLOW_CORE_RADIUS_FACTOR = 0.15f
    const val GLOW_RAY_LENGTH_FACTOR = 0.4f

    const val PARTICLES_COUNT = 36
    const val PARTICLES_BASE_DISTANCE_FACTOR = 0.35f
    const val PARTICLES_CENTER_GLOW_RADIUS_FACTOR = 0.2f
    const val PARTICLES_TRAIL_LENGTH_FACTOR = 0.1f

    const val CONNECTING_ARC_COUNT = 3
    const val CONNECTING_ARC_ANGLE_OFFSET = 120f
    const val CONNECTING_ARC_SWEEP_BASE = 50f

    const val ANIM_DURATION_WAVE = 2500
    const val ANIM_DURATION_GLOW = 2000
    const val ANIM_DURATION_ROTATION = 2500
    const val ANIM_DURATION_LEVEL_UPDATE = 100

    const val ALPHA_BACKGROUND_RING = 0.15f
    const val ALPHA_END_DOT = 0.9f
    const val ALPHA_TICK_ACTIVE = 0.4f
    const val ALPHA_TICK_INACTIVE = 0.1f
    const val ALPHA_RING_BASE = 0.35f
    const val ALPHA_RING_DECREMENT = 0.07f
    const val ALPHA_BAR_BASE = 0.5f
    const val ALPHA_INNER_GLOW = 0.15f
    const val ALPHA_GLOW_MAX = 0.35f
    const val ALPHA_CORE = 0.6f
    const val ALPHA_RAY = 0.3f
    const val ALPHA_PARTICLE_BASE = 0.3f
}

/**
 * Only instantiates infinite transitions for styles that actually animate them,
 * reads animation states inside the Canvas draw phase (avoiding 60/120fps
 * recompositions), and honors system reduced-motion settings.
 */
@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    audioLevel: Float,
    color: Color,
    style: VisualizerStyle = VisualizerStyle.Ripple,
) {
    val safeLevel = audioLevel.coerceIn(0f, 1f)
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }

    when (style) {
        VisualizerStyle.VolumeRing -> VolumeRingVisualizer(modifier, safeLevel, color, reducedMotion)
        VisualizerStyle.Ripple -> RippleVisualizer(
            modifier = modifier,
            audioLevel = safeLevel,
            color = color,
            wavePhaseState = rememberWaveAnimationState(VisualizerConstants.ANIM_DURATION_WAVE, reducedMotion),
            glowAlphaState = rememberGlowAnimationState(0.2f, 0.5f, VisualizerConstants.ANIM_DURATION_GLOW, reducedMotion),
        )
        VisualizerStyle.Bars -> BarsVisualizer(
            modifier = modifier,
            audioLevel = safeLevel,
            color = color,
            wavePhaseState = rememberWaveAnimationState(VisualizerConstants.ANIM_DURATION_WAVE, reducedMotion),
        )
        VisualizerStyle.Wave -> WaveVisualizer(
            modifier = modifier,
            audioLevel = safeLevel,
            color = color,
            wavePhaseState = rememberWaveAnimationState(VisualizerConstants.ANIM_DURATION_WAVE, reducedMotion),
        )
        VisualizerStyle.Glow -> GlowVisualizer(
            modifier = modifier,
            audioLevel = safeLevel,
            color = color,
            glowAlphaState = rememberGlowAnimationState(0.2f, 0.5f, VisualizerConstants.ANIM_DURATION_GLOW, reducedMotion),
        )
        VisualizerStyle.Particles -> ParticlesVisualizer(
            modifier = modifier,
            audioLevel = safeLevel,
            color = color,
            wavePhaseState = rememberWaveAnimationState(VisualizerConstants.ANIM_DURATION_WAVE, reducedMotion),
        )
    }
}

@Composable
private fun VolumeRingVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    reducedMotion: Boolean,
) {
    val animatedLevel = animateFloatAsState(
        targetValue = audioLevel,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else VisualizerConstants.ANIM_DURATION_LEVEL_UPDATE,
            easing = LinearEasing,
        ),
        label = "VolumeLevel",
    )

    Canvas(modifier = modifier) {
        val level = animatedLevel.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f * VisualizerConstants.VOLUME_RING_BASE_RADIUS_FACTOR
        val strokeWidth = VisualizerConstants.VOLUME_RING_STROKE_WIDTH_DP.dp.toPx()

        drawCircle(
            color = color.copy(alpha = VisualizerConstants.ALPHA_BACKGROUND_RING),
            radius = baseRadius,
            center = center,
            style = Stroke(width = strokeWidth),
        )

        val sweepAngle = 360f * level
        val startAngle = -90f
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = Offset(center.x - baseRadius, center.y - baseRadius),
            size = Size(baseRadius * 2f, baseRadius * 2f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        if (level > 0.05f) {
            val endAngleRad = Math.toRadians((startAngle + sweepAngle).toDouble()).toFloat()
            drawCircle(
                color = color.copy(alpha = VisualizerConstants.ALPHA_END_DOT),
                radius = strokeWidth * 0.8f,
                center = Offset(
                    center.x + baseRadius * cos(endAngleRad),
                    center.y + baseRadius * sin(endAngleRad),
                ),
            )
        }

        val majorLen = VisualizerConstants.VOLUME_RING_MAJOR_TICK_LENGTH_DP.dp.toPx()
        val minorLen = VisualizerConstants.VOLUME_RING_MINOR_TICK_LENGTH_DP.dp.toPx()
        val majorStroke = 2.dp.toPx()
        val minorStroke = 1.dp.toPx()
        val innerRadius = baseRadius - strokeWidth * 0.5f
        val outerRadius = baseRadius + strokeWidth * 0.5f

        for (i in 0 until VisualizerConstants.VOLUME_RING_TICK_COUNT) {
            val tickProgress = i.toFloat() / VisualizerConstants.VOLUME_RING_TICK_COUNT
            val tickAngleRad = Math.toRadians((-90f + tickProgress * 360f).toDouble()).toFloat()
            val isMajor = i % VisualizerConstants.VOLUME_RING_MAJOR_TICK_INTERVAL == 0
            val tickAlpha = if (tickProgress <= level) {
                VisualizerConstants.ALPHA_TICK_ACTIVE
            } else {
                VisualizerConstants.ALPHA_TICK_INACTIVE
            }
            val tickLength = if (isMajor) majorLen else minorLen
            val cosA = cos(tickAngleRad)
            val sinA = sin(tickAngleRad)
            drawLine(
                color = color.copy(alpha = tickAlpha),
                start = Offset(center.x + innerRadius * cosA, center.y + innerRadius * sinA),
                end = Offset(center.x + (outerRadius + tickLength) * cosA, center.y + (outerRadius + tickLength) * sinA),
                strokeWidth = if (isMajor) majorStroke else minorStroke,
            )
        }

        val glowRadius = baseRadius * VisualizerConstants.VOLUME_RING_INNER_GLOW_RADIUS_FACTOR * level
        if (glowRadius > 0f) {
            drawCircle(
                color = color.copy(alpha = VisualizerConstants.ALPHA_INNER_GLOW * level),
                radius = glowRadius,
                center = center,
            )
        }
    }
}

@Composable
private fun RippleVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    wavePhaseState: State<Float>,
    glowAlphaState: State<Float>,
) {
    Canvas(modifier = modifier) {
        val wavePhase = wavePhaseState.value
        val glowAlpha = glowAlphaState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f

        for (i in 0..VisualizerConstants.RIPPLE_RING_COUNT) {
            val waveRadius = baseRadius * (0.5f + i * 0.15f * audioLevel)
            val alpha = (VisualizerConstants.ALPHA_RING_BASE - i * VisualizerConstants.ALPHA_RING_DECREMENT) * audioLevel
            drawCircle(
                color = color.copy(alpha = alpha.coerceIn(0f, 1f)),
                radius = waveRadius,
                center = center,
                style = Stroke(width = (VisualizerConstants.RIPPLE_RING_WIDTH_BASE - i * 0.7f).dp.toPx()),
            )
        }

        val innerRadius = baseRadius * VisualizerConstants.RIPPLE_BASE_INNER_RADIUS
        val barStroke = 3.dp.toPx()
        for (i in 0 until VisualizerConstants.RIPPLE_BAR_COUNT) {
            val angle = (i.toFloat() / VisualizerConstants.RIPPLE_BAR_COUNT) * 360f + wavePhase
            val radians = Math.toRadians(angle.toDouble()).toFloat()
            val dynamicLevel = audioLevel * (0.4f + 0.6f * sin(angle * 0.08f + wavePhase * 0.025f))
            val barHeight = baseRadius * VisualizerConstants.RIPPLE_BAR_HEIGHT_FACTOR * dynamicLevel
            val cosR = cos(radians)
            val sinR = sin(radians)
            drawLine(
                color = color.copy(alpha = VisualizerConstants.ALPHA_BAR_BASE * audioLevel),
                start = Offset(center.x + innerRadius * cosR, center.y + innerRadius * sinR),
                end = Offset(center.x + (innerRadius + barHeight) * cosR, center.y + (innerRadius + barHeight) * sinR),
                strokeWidth = barStroke,
                cap = StrokeCap.Round,
            )
        }

        for (i in 0 until VisualizerConstants.RIPPLE_GLOW_STEPS) {
            val progress = i.toFloat() / VisualizerConstants.RIPPLE_GLOW_STEPS
            val glowRadius = baseRadius * 0.3f * (1f + progress * 0.5f)
            val alpha = glowAlpha * (1f - progress) * audioLevel
            drawCircle(
                color = color.copy(alpha = alpha.coerceIn(0f, 0.3f)),
                radius = glowRadius,
                center = center,
            )
        }
    }
}

@Composable
private fun BarsVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    wavePhaseState: State<Float>,
) {
    Canvas(modifier = modifier) {
        val wavePhase = wavePhaseState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f
        val innerRadius = baseRadius * VisualizerConstants.BARS_INNER_RADIUS_FACTOR

        for (i in 0 until VisualizerConstants.BARS_COUNT) {
            val angle = (i.toFloat() / VisualizerConstants.BARS_COUNT) * 360f
            val radians = Math.toRadians(angle.toDouble()).toFloat()
            val normalizedAngle = (angle + wavePhase) % 360f
            val dynamicLevel = audioLevel * (0.3f + 0.7f * abs(sin(normalizedAngle * 0.03f + wavePhase * 0.015f)))
            val barHeight = baseRadius * VisualizerConstants.BARS_HEIGHT_FACTOR * dynamicLevel
            val barWidth = (2.5f * (1f + dynamicLevel * 0.5f)).dp.toPx()
            val cosR = cos(radians)
            val sinR = sin(radians)
            drawLine(
                color = color.copy(alpha = (0.4f + dynamicLevel * 0.5f).coerceIn(0f, 1f)),
                start = Offset(center.x + innerRadius * cosR, center.y + innerRadius * sinR),
                end = Offset(center.x + (innerRadius + barHeight) * cosR, center.y + (innerRadius + barHeight) * sinR),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }

        drawCircle(
            color.copy(alpha = audioLevel * VisualizerConstants.ALPHA_INNER_GLOW),
            baseRadius * 0.3f,
            center,
        )
    }
}

@Composable
private fun WaveVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    wavePhaseState: State<Float>,
) {
    // Reuse Path across frames instead of allocating 3 Path instances per draw.
    val path = remember { Path() }

    Canvas(modifier = modifier) {
        val wavePhase = wavePhaseState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f

        for (waveIndex in 0 until VisualizerConstants.WAVE_COUNT) {
            val waveRadius = baseRadius * (
                VisualizerConstants.WAVE_BASE_RADIUS_FACTOR +
                    waveIndex * VisualizerConstants.WAVE_RADIUS_INCREMENT
                )
            val waveAmplitude = baseRadius * VisualizerConstants.WAVE_AMPLITUDE_FACTOR *
                audioLevel * (1f - waveIndex * 0.25f)
            path.rewind()

            for (i in 0..VisualizerConstants.WAVE_SEGMENTS) {
                val angle = (i.toFloat() / VisualizerConstants.WAVE_SEGMENTS) * 360f
                val radians = Math.toRadians(angle.toDouble()).toFloat()
                val waveOffset = waveAmplitude * sin(angle * 0.1f + wavePhase * 0.05f + waveIndex * 1.5f)
                val r = waveRadius + waveOffset
                val x = center.x + r * cos(radians)
                val y = center.y + r * sin(radians)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            drawPath(
                path = path,
                color = color.copy(alpha = (0.5f - waveIndex * 0.12f) * audioLevel),
                style = Stroke(width = (3f - waveIndex * 0.5f).dp.toPx()),
            )
        }

        drawCircle(
            color.copy(alpha = audioLevel * VisualizerConstants.ALPHA_INNER_GLOW),
            baseRadius * VisualizerConstants.WAVE_CENTER_RADIUS_FACTOR,
            center,
        )
    }
}

@Composable
private fun GlowVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    glowAlphaState: State<Float>,
) {
    Canvas(modifier = modifier) {
        val glowAlpha = glowAlphaState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f

        repeat(VisualizerConstants.GLOW_LAYERS) { i ->
            val progress = i.toFloat() / VisualizerConstants.GLOW_LAYERS
            val glowRadius = baseRadius * (0.2f + progress * 0.6f) * (1f + audioLevel * 0.3f)
            val alpha = (glowAlpha * (1f - progress * 0.8f) * audioLevel).coerceIn(0f, VisualizerConstants.ALPHA_GLOW_MAX)
            drawCircle(color.copy(alpha = alpha), glowRadius, center)
        }

        val coreRadius = baseRadius * VisualizerConstants.GLOW_CORE_RADIUS_FACTOR * (1f + audioLevel * 0.5f)
        drawCircle(color.copy(alpha = VisualizerConstants.ALPHA_CORE * audioLevel), coreRadius, center)

        val rayStroke = 2.dp.toPx()
        val rayLength = baseRadius * VisualizerConstants.GLOW_RAY_LENGTH_FACTOR * audioLevel
        for (i in 0 until VisualizerConstants.GLOW_RAY_COUNT) {
            val radians = Math.toRadians((i.toFloat() / VisualizerConstants.GLOW_RAY_COUNT * 360f).toDouble()).toFloat()
            drawLine(
                color = color.copy(alpha = VisualizerConstants.ALPHA_RAY * audioLevel),
                start = center,
                end = Offset(center.x + rayLength * cos(radians), center.y + rayLength * sin(radians)),
                strokeWidth = rayStroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun ParticlesVisualizer(
    modifier: Modifier,
    audioLevel: Float,
    color: Color,
    wavePhaseState: State<Float>,
) {
    Canvas(modifier = modifier) {
        val wavePhase = wavePhaseState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) / 2f
        val trailStroke = 1.5.dp.toPx()
        val trailLength = baseRadius * VisualizerConstants.PARTICLES_TRAIL_LENGTH_FACTOR * audioLevel

        for (i in 0 until VisualizerConstants.PARTICLES_COUNT) {
            val baseAngle = (i.toFloat() / VisualizerConstants.PARTICLES_COUNT) * 360f
            val angleOffset = sin(wavePhase * 0.02f + i * 0.5f) * 15f
            val radians = Math.toRadians((baseAngle + angleOffset).toDouble()).toFloat()
            val distanceVariation = sin(wavePhase * 0.03f + i * 0.3f) * 0.3f
            val baseDistance = baseRadius * (VisualizerConstants.PARTICLES_BASE_DISTANCE_FACTOR + distanceVariation)
            val distance = baseDistance * (0.5f + audioLevel * 0.8f)
            val cosR = cos(radians)
            val sinR = sin(radians)
            val x = center.x + distance * cosR
            val y = center.y + distance * sinR
            val particleSize = (3f + audioLevel * 4f * abs(sin(wavePhase * 0.02f + i))).dp.toPx()
            val alpha = (VisualizerConstants.ALPHA_PARTICLE_BASE + audioLevel * 0.5f).coerceIn(0f, 1f)

            drawCircle(color = color.copy(alpha = alpha), radius = particleSize / 2f, center = Offset(x, y))
            drawLine(
                color = color.copy(alpha = alpha * 0.5f),
                start = Offset(x, y),
                end = Offset(x - trailLength * cosR, y - trailLength * sinR),
                strokeWidth = trailStroke,
                cap = StrokeCap.Round,
            )
        }

        drawCircle(
            color.copy(alpha = audioLevel * VisualizerConstants.ALPHA_INNER_GLOW),
            baseRadius * VisualizerConstants.PARTICLES_CENTER_GLOW_RADIUS_FACTOR,
            center,
        )
    }
}

@Composable
fun ConnectingAnimation(
    modifier: Modifier = Modifier,
    color: Color,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val rotationState = rememberRotationAnimationState(
        durationMillis = VisualizerConstants.ANIM_DURATION_ROTATION,
        reducedMotion = reducedMotion,
    )

    Canvas(modifier = modifier) {
        val rotation = rotationState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f
        val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)

        for (i in 0..VisualizerConstants.CONNECTING_ARC_COUNT) {
            val arcAngle = rotation + i * VisualizerConstants.CONNECTING_ARC_ANGLE_OFFSET
            val sweepAngle = VisualizerConstants.CONNECTING_ARC_SWEEP_BASE + 30f * sin(rotation * 0.025f)
            val radiusFactor = 0.45f + i * 0.18f
            val r = radius * radiusFactor
            drawArc(
                color = color.copy(alpha = 0.5f - i * 0.12f),
                startAngle = arcAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = stroke,
            )
        }
    }
}
