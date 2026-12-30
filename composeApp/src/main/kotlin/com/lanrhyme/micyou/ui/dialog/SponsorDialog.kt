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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import androidx.compose.ui.res.stringResource
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.ui.kit.MicButton
import com.lanrhyme.micyou.util.currentTimeSeconds
import com.lanrhyme.micyou.util.getAifadianApiToken
import com.lanrhyme.micyou.util.getAifadianUserId
import com.lanrhyme.micyou.util.Logger
import com.lanrhyme.micyou.util.md5
@Serializable
private data class AifadianResponse(
    @SerialName("ec") val ec: Int = -1,
    @SerialName("em") val em: String = "",
    @SerialName("data") val data: AifadianData? = null
)

@Serializable
private data class AifadianData(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("total_page") val totalPage: Int = 0,
    @SerialName("page_size") val pageSize: Int = 100,
    @SerialName("page") val page: Int = 1,
    @SerialName("list") val list: List<AifadianSponsor> = emptyList()
)

@Serializable
private data class AifadianSponsor(
    @SerialName("user") val user: AifadianUser? = null,
    @SerialName("all_sum_amount") val allSumAmount: String = "0",
    @SerialName("create_time") val createTime: Int = 0,
    @SerialName("first_pay_time") val firstPayTime: Int = 0,
    @SerialName("current_plan") val currentPlan: AifadianPlan? = null
)

@Serializable
private data class AifadianUser(
    @SerialName("user_id") val userId: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("avatar") val avatar: String = ""
)

@Serializable
private data class AifadianPlan(
    @SerialName("name") val name: String = ""
)

@Serializable
private data class AifadianRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("params") val params: String,
    @SerialName("ts") val ts: Long,
    @SerialName("sign") val sign: String
)

private class SponsorItem(
    val sponsor: AifadianSponsor,
    bitmap: ImageBitmap? = null
) {
    val userName: String get() = sponsor.user?.name ?: "Anonymous"
    val userAvatar: String get() = sponsor.user?.avatar ?: ""
    val userId: String get() = sponsor.user?.userId ?: ""
    val amount: String get() = sponsor.allSumAmount
    val timestamp: Int get() = if (sponsor.firstPayTime > 0) sponsor.firstPayTime else sponsor.createTime
    var bitmap by mutableStateOf(bitmap)
}

private fun buildSignedRequest(userId: String, apiToken: String, params: Map<String, String>): AifadianRequest {
    val ts = currentTimeSeconds()
    val paramsEntries = params.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" }
    val paramsJson = "{$paramsEntries}"
    val signStr = "${apiToken}params${paramsJson}ts${ts}user_id${userId}"
    val sign = md5(signStr)
    return AifadianRequest(userId = userId, params = paramsJson, ts = ts, sign = sign)
}

@Composable
fun SponsorsDialog(onDismiss: () -> Unit) {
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

    var sponsors by remember { mutableStateOf<List<SponsorItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val apiToken = getAifadianApiToken()
                val userId = getAifadianUserId()
                if (apiToken.isBlank() || userId.isBlank()) {
                    error = "API not configured"
                    isLoading = false
                    return@launch
                }

                val allSponsors = mutableListOf<AifadianSponsor>()
                var currentPage = 1
                var totalPages = 1

                while (currentPage <= totalPages) {
                    val request = buildSignedRequest(
                        userId = userId,
                        apiToken = apiToken,
                        params = mapOf("page" to currentPage.toString(), "per_page" to "100")
                    )

                    val response = client.post("https://afdian.com/api/open/query-sponsor") {
                        contentType(ContentType.Application.Json)
                        setBody(request)
                    }

                    if (response.status.isSuccess()) {
                        val result = response.body<AifadianResponse>()
                        if (result.ec == 200 && result.data != null) {
                            allSponsors.addAll(result.data.list)
                            totalPages = result.data.totalPage
                            currentPage++
                        } else {
                            error = result.em.ifBlank { "API error (ec=${result.ec})" }
                            isLoading = false
                            return@launch
                        }
                    } else {
                        error = "HTTP ${response.status}"
                        isLoading = false
                        return@launch
                    }
                }

                val sorted = allSponsors.sortedByDescending { if (it.firstPayTime > 0) it.firstPayTime else it.createTime }
                sponsors = sorted.map { SponsorItem(sponsor = it) }
                isLoading = false

                sponsors.forEach { item ->
                    launch(Dispatchers.IO) {
                        try {
                            if (item.userAvatar.isNotBlank()) {
                                val imgResponse = client.get(item.userAvatar)
                                val bytes = imgResponse.readBytes()
                                item.bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }
                        } catch (e: Exception) {
                            Logger.e("Sponsors", "Failed to load avatar for ${item.userName}", e)
                        }
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Unknown error"
                isLoading = false
                Logger.e("Sponsors", "API error", e)
            }
        }
    }

    CommunityDialog(
        title = stringResource(R.string.sponsorsLabel),
        count = if (sponsors.isEmpty()) null else stringResource(R.string.sponsorsCount, sponsors.size.toString()),
        loading = if (isLoading) stringResource(R.string.sponsorsLoading) else null,
        error = error,
        dismiss = onDismiss,
    ) {
        if (sponsors.isEmpty()) {
            Text(stringResource(R.string.sponsorsEmpty), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(stringResource(R.string.sponsorsDisclaimer), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(sponsors, key = { it.userId.ifBlank { sponsors.indexOf(it).toString() } }) { item ->
                    SponsorListItem(item)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        MicButton({ uriHandler.openUri("https://afdian.com/a/LanRhyme") }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sponsorsGoToAifadian))
        }
    }
}

@Composable
private fun SponsorListItem(item: SponsorItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                item.bitmap?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = item.userName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } ?: Text(
                    item.userName.take(1).uppercase(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.userName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTimestamp(item.timestamp.toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "\u00A5${item.amount}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun formatTimestamp(timestamp: Long): String {
    if (timestamp <= 0) return ""
    return try {
        val instant = Instant.fromEpochSeconds(timestamp)
        val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        "${localDateTime.year}-${localDateTime.monthNumber.toString().padStart(2, '0')}-${localDateTime.dayOfMonth.toString().padStart(2, '0')}"
    } catch (e: Exception) {
        timestamp.toString()
    }
}