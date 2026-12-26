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

package com.lanrhyme.micyou.ui.dialog
import com.lanrhyme.micyou.R

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.res.stringResource
import com.lanrhyme.micyou.ui.dialog.ContributorsDialog
import com.lanrhyme.micyou.util.Logger

@Serializable
data class GitHubContributor(
    @SerialName("login")
    val login: String,
    @SerialName("avatar_url")
    val avatarUrl: String,
    @SerialName("html_url")
    val htmlUrl: String,
    @SerialName("contributions")
    val contributions: Int
)

/**
 * Each contributor becomes a "bubble" that floats with a unique phase/amplitude.
 */
private data class ContributorBubble(
    val contributor: GitHubContributor,
    val size: Float,         // dp size
    val floatPhase: Float,   // random phase offset for floating animation
    val floatAmpX: Float,    // horizontal float amplitude (dp)
    val floatAmpY: Float,    // vertical float amplitude (dp)
    val floatSpeedX: Float,  // horizontal oscillation speed factor
    val floatSpeedY: Float,  // vertical oscillation speed factor
) {
    var bitmap by mutableStateOf<ImageBitmap?>(null)
}

@Composable
fun ContributorsDialog(onDismiss: () -> Unit) {
    var bubbles by remember { mutableStateOf<List<ContributorBubble>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) {
        try {
            val client = HttpClient {
                install(ContentNegotiation) {
                    json(Json { ignoreUnknownKeys = true; coerceInputValues = true })
                }
            }
    val response = client.get("https://api.github.com/repos/MicYou-Dev/MicYou/contributors") {
                header(HttpHeaders.UserAgent, "MicYouApp")
                header(HttpHeaders.Accept, "application/vnd.github+json")
            }
            if (response.status.isSuccess()) {
                val list = response.body<List<GitHubContributor>>()
                bubbles = list.map { c ->
                    val sz = 70f + min(c.contributions.toFloat() * 2f, 50f)
                    ContributorBubble(
                        contributor = c,
                        size = sz,
                        floatPhase = Random.nextFloat() * 6.28f,
                        floatAmpX = 4f + Random.nextFloat() * 8f,
                        floatAmpY = 4f + Random.nextFloat() * 8f,
                        floatSpeedX = 0.6f + Random.nextFloat() * 0.8f,
                        floatSpeedY = 0.7f + Random.nextFloat() * 0.9f)
                }
                isLoading = false

                // Load avatar images in parallel
                bubbles.forEach { bubble ->
                    launch(Dispatchers.IO) {
                        try {
                            val imgResponse = client.get(bubble.contributor.avatarUrl)
    val bytes = imgResponse.readBytes()
                            bubble.bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (e: Exception) {
                            Logger.e("Contributors", "Failed to load avatar for ${bubble.contributor.login}", e)
                        }
                    }
                }
            } else {
                error = "Failed to load contributors (${response.status})"
                isLoading = false
            }
        } catch (e: Exception) {
            error = e.message ?: "Unknown error"
            isLoading = false
            Logger.e("Contributors", "API error", e)
        }
    }

    CommunityDialog(
        title = stringResource(R.string.contributorsLabel),
        count = if (bubbles.isEmpty()) null else stringResource(R.string.contributorsCount, bubbles.size.toString()),
        loading = if (isLoading) stringResource(R.string.contributorsLoading) else null,
        error = error,
        dismiss = onDismiss,
    ) {
        FloatingBubbleGrid(bubbles, Modifier.fillMaxWidth().fillMaxHeight(0.8f)) { uriHandler.openUri(it) }
    }
}

/**
 * Displays contributor bubbles in a scrollable wrapped grid layout,
 * each bubble gently floating with sinusoidal animation.
 */
@Composable
private fun FloatingBubbleGrid(
    bubbles: List<ContributorBubble>,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit
) {
    val scrollState = rememberScrollState()

    // Global infinite transition driving the floating animation
    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831853f, // 2*PI
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floatTime"
    )

    // Fade-in for initial appearance
    val fadeAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fadeAnim.animateTo(1f, animationSpec = tween(600))
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryContainerColor = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainerColor = MaterialTheme.colorScheme.onSecondaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface

    // Use a scrollable FlowRow-like layout
    // FlowRow is available on Android, but the manual row layout keeps the
    // bubble wrapping independent of the container width measurement
    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .alpha(fadeAnim.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Wrap bubbles into rows dynamically
        // We use a simple approach: place items using FlowRow behavior via wrapping
        BubbleFlowLayout(bubbles = bubbles, time = time) { bubble, offsetX, offsetY ->
            ContributorBubbleItem(
                bubble = bubble,
                offsetX = offsetX,
                offsetY = offsetY,
                primaryColor = primaryColor,
                secondaryContainerColor = secondaryContainerColor,
                onSecondaryContainerColor = onSecondaryContainerColor,
                surfaceColor = surfaceColor,
                onClick = { onClick(bubble.contributor.htmlUrl) }
            )
        }
    }
}

/**
 * A custom flow layout that wraps bubbles into rows and applies floating offsets.
 */
@Composable
private fun BubbleFlowLayout(
    bubbles: List<ContributorBubble>,
    time: Float,
    content: @Composable (ContributorBubble, Float, Float) -> Unit
) {
    // We'll use a simple approach — arrange bubbles in rows of Arrangement
    // Each row is a horizontal arrangement of bubbles
    val rows = remember(bubbles) {
        // Create staggered rows: alternate between 3 and 4 items per row for visual interest
        val result = mutableListOf<List<ContributorBubble>>()
    var index = 0
        var rowSize = 3
        while (index < bubbles.size) {
            val end = min(index + rowSize, bubbles.size)
            result.add(bubbles.subList(index, end))
            index = end
            rowSize = if (rowSize == 3) 4 else 3  // Alternate
        }
        result
    }

    rows.forEachIndexed { rowIndex, row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            row.forEach { bubble ->
                val floatX = sin(time * bubble.floatSpeedX + bubble.floatPhase) * bubble.floatAmpX
                val floatY = sin(time * bubble.floatSpeedY + bubble.floatPhase + 1.5f) * bubble.floatAmpY
                content(bubble, floatX, floatY)
            }
        }
    }
}

@Composable
private fun ContributorBubbleItem(
    bubble: ContributorBubble,
    offsetX: Float,
    offsetY: Float,
    primaryColor: Color,
    secondaryContainerColor: Color,
    onSecondaryContainerColor: Color,
    surfaceColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .graphicsLayer {
                translationX = offsetX
                translationY = offsetY
            }
            .width(bubble.size.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Avatar
        Box(
            modifier = Modifier
                .size(bubble.size.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(secondaryContainerColor)
                .border(
                    width = 2.5.dp,
                    color = primaryColor.copy(alpha = 0.25f),
                    shape = CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            bubble.bitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = bubble.contributor.login,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } ?: Text(
                bubble.contributor.login.take(1).uppercase(),
                fontSize = (bubble.size * 0.35f).sp,
                fontWeight = FontWeight.Bold,
                color = onSecondaryContainerColor
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Name label
        Text(
            text = bubble.contributor.login,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = onSecondaryContainerColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(
                    surfaceColor.copy(alpha = 0.75f),
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
