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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.util.Logger
import com.lanrhyme.micyou.util.isReducedMotionEnabled
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

@Serializable
data class GitHubContributor(
    @SerialName("login") val login: String,
    @SerialName("avatar_url") val avatarUrl: String,
    @SerialName("html_url") val htmlUrl: String,
    @SerialName("contributions") val contributions: Int,
)

private data class ContributorBubble(
    val contributor: GitHubContributor,
    val size: Float,
    val floatPhase: Float,
    val floatAmpX: Float,
    val floatAmpY: Float,
    val floatSpeedX: Float,
    val floatSpeedY: Float,
) {
    var bitmap by mutableStateOf<ImageBitmap?>(null)
}

@Composable
fun ContributorsDialog(onDismiss: () -> Unit) {
    val client = remember {
        HttpClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; coerceInputValues = true })
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { client.close() }
    }

    var bubbles by remember { mutableStateOf<List<ContributorBubble>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) {
        try {
            val response = client.get("https://api.github.com/repos/MicYou-Dev/MicYou/contributors") {
                header(HttpHeaders.UserAgent, "MicYouApp")
                header(HttpHeaders.Accept, "application/vnd.github+json")
            }
            if (response.status.isSuccess()) {
                val list = response.body<List<GitHubContributor>>()
                bubbles = list.map { c ->
                    ContributorBubble(
                        contributor = c,
                        size = 70f + min(c.contributions.toFloat() * 2f, 50f),
                        floatPhase = Random.nextFloat() * 6.28f,
                        floatAmpX = 3f + Random.nextFloat() * 5f,
                        floatAmpY = 3f + Random.nextFloat() * 5f,
                        floatSpeedX = 0.6f + Random.nextFloat() * 0.8f,
                        floatSpeedY = 0.7f + Random.nextFloat() * 0.9f,
                    )
                }
                isLoading = false

                bubbles.forEach { bubble ->
                    launch(Dispatchers.IO) {
                        try {
                            val bytes = client.get(bubble.contributor.avatarUrl).readRawBytes()
                            bubble.bitmap =
                                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    ?.asImageBitmap()
                        } catch (e: Exception) {
                            Logger.e("Contributors", "Failed to load avatar for ${bubble.contributor.login}", e)
                        }
                    }
                }
            } else {
                error = "HTTP ${response.status.value}"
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

@Composable
private fun FloatingBubbleGrid(
    bubbles: List<ContributorBubble>,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val scrollState = rememberScrollState()

    val timeState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "float")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831853f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "floatTime",
        )
    }

    val fadeAnim = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) fadeAnim.animateTo(1f, animationSpec = tween(450))
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryContainerColor = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainerColor = MaterialTheme.colorScheme.onSecondaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface

    val rows = remember(bubbles) {
        val result = mutableListOf<List<ContributorBubble>>()
        var index = 0
        var rowSize = 3
        while (index < bubbles.size) {
            val end = min(index + rowSize, bubbles.size)
            result.add(bubbles.subList(index, end))
            index = end
            rowSize = if (rowSize == 3) 4 else 3
        }
        result
    }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .alpha(fadeAnim.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { bubble ->
                    ContributorBubbleItem(
                        bubble = bubble,
                        timeProvider = { timeState.value },
                        reducedMotion = reducedMotion,
                        primaryColor = primaryColor,
                        secondaryContainerColor = secondaryContainerColor,
                        onSecondaryContainerColor = onSecondaryContainerColor,
                        surfaceColor = surfaceColor,
                        onClick = { onClick(bubble.contributor.htmlUrl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContributorBubbleItem(
    bubble: ContributorBubble,
    timeProvider: () -> Float,
    reducedMotion: Boolean,
    primaryColor: Color,
    secondaryContainerColor: Color,
    onSecondaryContainerColor: Color,
    surfaceColor: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .graphicsLayer {
                if (!reducedMotion) {
                    val t = timeProvider()
                    translationX = sin(t * bubble.floatSpeedX + bubble.floatPhase) * bubble.floatAmpX
                    translationY = sin(t * bubble.floatSpeedY + bubble.floatPhase + 1.5f) * bubble.floatAmpY
                }
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .width(bubble.size.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(bubble.size.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(secondaryContainerColor)
                .border(2.dp, primaryColor.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            bubble.bitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } ?: Text(
                bubble.contributor.login.take(1).uppercase(),
                fontSize = (bubble.size * 0.35f).sp,
                fontWeight = FontWeight.Bold,
                color = onSecondaryContainerColor,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = bubble.contributor.login,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = onSecondaryContainerColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(surfaceColor.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
