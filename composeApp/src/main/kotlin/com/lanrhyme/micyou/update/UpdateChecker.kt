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

package com.lanrhyme.micyou.update

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.lanrhyme.micyou.util.ContextHelper
import com.lanrhyme.micyou.util.getAppVersion
import com.lanrhyme.micyou.util.Logger

@Serializable
data class GitHubAsset(
    @SerialName("name")
    val name: String,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String,
    @SerialName("size")
    val size: Long,
    @SerialName("content_type")
    val contentType: String = ""
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name")
    val tagName: String,
    @SerialName("html_url")
    val htmlUrl: String,
    @SerialName("body")
    val body: String,
    @SerialName("assets")
    val assets: List<GitHubAsset> = emptyList()
)

// MirrorChyan API response
@Serializable
data class MirrorChyanResponse(
    @SerialName("code")
    val code: Int,
    @SerialName("msg")
    val msg: String,
    @SerialName("data")
    val data: MirrorChyanData? = null
)

@Serializable
data class MirrorChyanData(
    @SerialName("version_name")
    val versionName: String,
    @SerialName("version_number")
    val versionNumber: Int,
    @SerialName("url")
    val url: String? = null,
    @SerialName("filesize")
    val filesize: Long? = null,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("update_type")
    val updateType: String? = null, // incremental | full
    @SerialName("os")
    val os: String? = null,
    @SerialName("arch")
    val arch: String? = null,
    @SerialName("channel")
    val channel: String? = null, // stable | beta | alpha
    @SerialName("release_note")
    val releaseNote: String,
    @SerialName("cdk_expired_time")
    val cdkExpiredTime: Long? = null
)

// Combined update info
data class UpdateInfo(
    val versionName: String,
    val releaseNote: String,
    val mirrorUrl: String? = null, // MirrorChyan download URL
    val mirrorFilesize: Long? = null,
    val mirrorSha256: String? = null,
    val mirrorUpdateType: String? = null,
    val cdkExpiredTime: Long? = null,
    val githubRelease: GitHubRelease? = null,
    val isLatest: Boolean = false
)

data class DownloadProgress(
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val progress: Float = 0f
)

class UpdateChecker {
    companion object {
        const val MIRROR_RID = "MicYou"
        const val MIRROR_API_BASE = "https://mirrorchyan.com/api"
        private const val GITHUB_RELEASE_API = "https://api.github.com/repos/MicYou-Dev/MicYou/releases/latest"
        private const val GITHUB_RELEASE_WEB = "https://github.com/MicYou-Dev/MicYou/releases/latest"
        private const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            })
        }
    }

    private val downloadClient = HttpClient()

    private val _downloadProgress = MutableStateFlow(DownloadProgress())
    val downloadProgress: StateFlow<DownloadProgress> = _downloadProgress.asStateFlow()

    fun close() {
        try { client.close() } catch (_: Throwable) {}
        try { downloadClient.close() } catch (_: Throwable) {}
    }

    suspend fun checkUpdate(cdk: String? = null): Result<UpdateInfo?> {
        val currentVersion = getAppVersion()
        if (currentVersion == "dev") return Result.success(null)
    val mirrorInfo = cdk
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { mirrorCdk -> checkUpdateViaMirror(currentVersion, mirrorCdk).getOrNull() }

        if (mirrorInfo?.mirrorUrl != null) {
            return Result.success(mirrorInfo)
        }

        return checkUpdateViaGitHub(currentVersion)
    }

    private suspend fun checkUpdateViaMirror(currentVersion: String, cdk: String): Result<UpdateInfo?> {
        return try {
            val url = "$MIRROR_API_BASE/resources/$MIRROR_RID/latest?os=${getMirrorOs()}&cdk=$cdk"

            val response = client.get(url) {
                header(HttpHeaders.UserAgent, "MicYou_${getPlatformName()}")
            }

            if (!response.status.isSuccess()) return Result.failure(Exception("HTTP Error: ${response.status.value}"))
    val mirrorResponse: MirrorChyanResponse = response.body()
    val data = mirrorResponse.data

            if (mirrorResponse.code != 0 || data == null) {
                Logger.w("UpdateChecker", "MirrorChyan error: code=${mirrorResponse.code}, msg=${mirrorResponse.msg}")
                return Result.failure(Exception(mirrorResponse.msg))
            }
    val isLatest = !isNewerVersion(currentVersion, data.versionName.removePrefix("v"))
            Result.success(data.toUpdateInfo(isLatest))
        } catch (e: Exception) {
            Logger.e("UpdateChecker", "MirrorChyan check failed", e)
            Result.failure(e)
        }
    }

    private suspend fun checkUpdateViaGitHub(currentVersion: String): Result<UpdateInfo?> {
        return try {
            val apiResponse = client.get(GITHUB_RELEASE_API) {
                header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
                header(HttpHeaders.Accept, "application/vnd.github+json")
            }

            if (apiResponse.status.isSuccess()) {
                val latestRelease: GitHubRelease = apiResponse.body()
    val latestVersion = latestRelease.tagName.removePrefix("v")
                if (isNewerVersion(currentVersion, latestVersion)) {
                    return Result.success(latestRelease.toUpdateInfo())
                }
                return Result.success(null)
            }

            if (apiResponse.status == HttpStatusCode.Forbidden || apiResponse.status == HttpStatusCode.TooManyRequests) {
                Logger.w("UpdateChecker", "GitHub API rate limited, trying website fallback...")
                return checkUpdateViaWebsiteFallback(currentVersion)
            }

            Result.failure(Exception("HTTP Error: ${apiResponse.status.value}"))
        } catch (e: Exception) {
            Logger.e("UpdateChecker", "API check failed, trying fallback...", e)
            return checkUpdateViaWebsiteFallback(currentVersion)
        }
    }

    private suspend fun checkUpdateViaWebsiteFallback(currentVersion: String): Result<UpdateInfo?> {
        return try {
            val response = client.get(GITHUB_RELEASE_WEB) {
                header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
            }
    val finalUrl = response.call.request.url.toString()

            if (finalUrl.contains("/tag/")) {
                val tag = finalUrl.substringAfterLast("/")
    val latestVersion = tag.removePrefix("v")

                if (isNewerVersion(currentVersion, latestVersion)) {
                    return Result.success(UpdateInfo(
                        versionName = tag,
                        releaseNote = "New version released",
                        githubRelease = GitHubRelease(
                            tagName = tag,
                            htmlUrl = finalUrl,
                            body = "New version released"
                        ),
                        isLatest = false
                    ))
                }
            }
            Result.success(null)
        } catch (e: Exception) {
            Logger.e("UpdateChecker", "Website fallback also failed", e)
            Result.failure(e)
        }
    }

    suspend fun downloadUpdate(downloadUrl: String, targetPath: String): Result<String> {
        _downloadProgress.value = DownloadProgress()
        Logger.i("UpdateChecker", "Downloading from: $downloadUrl")
        return try {
            downloadClient.prepareGet(downloadUrl) {
                header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
            }.execute { response ->
                val totalBytes = response.contentLength() ?: 0L
                var downloadedBytes = 0L
                val channel: ByteReadChannel = response.body()
    val buffer = ByteArray(8192)

                writeToFile(targetPath) { writeChunk ->
                    while (!channel.isClosedForRead) {
                        val bytesRead = channel.readAvailable(buffer)
                        if (bytesRead <= 0) break
                        writeChunk(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        val progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
                        _downloadProgress.value = DownloadProgress(downloadedBytes, totalBytes, progress)
                    }
                }

                Logger.i("UpdateChecker", "Download completed: $targetPath ($downloadedBytes bytes)")
                Result.success(targetPath)
            }
        } catch (e: Exception) {
            Logger.e("UpdateChecker", "Download failed", e)
            _downloadProgress.value = DownloadProgress()
            Result.failure(e)
        }
    }

    fun findAssetForPlatform(release: GitHubRelease): GitHubAsset? {
        return findPlatformAsset(release.assets)
    }

    private fun MirrorChyanData.toUpdateInfo(isLatest: Boolean): UpdateInfo {
        return UpdateInfo(
            versionName = versionName,
            releaseNote = releaseNote,
            mirrorUrl = if (isLatest) null else url,
            mirrorFilesize = if (isLatest) null else filesize,
            mirrorSha256 = if (isLatest) null else sha256,
            mirrorUpdateType = if (isLatest) null else updateType,
            cdkExpiredTime = cdkExpiredTime,
            isLatest = isLatest
        )
    }

    private fun GitHubRelease.toUpdateInfo(): UpdateInfo {
        return UpdateInfo(
            versionName = tagName,
            releaseNote = body,
            githubRelease = this,
            isLatest = false
        )
    }

    private fun isNewerVersion(current: String, latest: String): Boolean =
        compareSemverNewer(current, latest)
}

internal fun compareSemverNewer(current: String, latest: String): Boolean {
    val c = current.removePrefix("v").split(".").map { it.substringBefore("-").toIntOrNull() ?: 0 }
    val l = latest.removePrefix("v").split(".").map { it.substringBefore("-").toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(c.size, l.size)) {
        val curr = c.getOrElse(i) { 0 }
        val late = l.getOrElse(i) { 0 }
        if (late != curr) return late > curr
    }
    return false
}

internal fun resolveAndroidUpdateFileName(
    targetUrl: String,
    fallbackAssetName: String?,
    versionName: String,
): String {
    val qName = Regex("(?i)[?&](?:filename|file|name)=([^&]+)")
        .find(targetUrl)
        ?.groupValues
        ?.get(1)
        ?.substringAfterLast("/")
    val pName = targetUrl.substringBefore("?").substringAfterLast("/").takeIf { it.contains(".") }
    val ext = pName?.substringAfterLast(".", "")?.takeIf { it.isNotBlank() }
        ?: qName?.substringAfterLast(".", "")?.takeIf { it.isNotBlank() }
        ?: fallbackAssetName?.substringAfterLast(".", "")?.takeIf { it.isNotBlank() }
        ?: "apk"
    return pName
        ?: qName?.takeIf { it.contains(".") }
        ?: "MicYou-${versionName.removePrefix("v")}-android.$ext"
}

// Platform-specific: write downloaded bytes to file
suspend fun writeToFile(path: String, writer: suspend ((ByteArray, Int, Int) -> Unit) -> Unit) {
    val file = java.io.File(path)
    file.parentFile?.mkdirs()
    java.io.FileOutputStream(file).use { fos ->
        writer { buffer, offset, length ->
            fos.write(buffer, offset, length)
        }
    }
}

// Platform-specific: find the right asset for the current platform
fun findPlatformAsset(assets: List<GitHubAsset>): GitHubAsset? {
    return assets.find { it.name.contains("Android") && it.name.endsWith(".apk") }
}

// Platform-specific: get the download directory for updates
fun getUpdateDownloadPath(fileName: String): String {
    val context = ContextHelper.getContext()
    val downloadDir = context?.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
        ?: java.io.File(System.getProperty("java.io.tmpdir") ?: "/tmp")
    return java.io.File(downloadDir, fileName).absolutePath
}

// Platform-specific: install the downloaded update file
fun installUpdate(filePath: String) {
    val context = ContextHelper.getContext() ?: run {
        Logger.e("UpdateInstaller", "Context not available")
        return
    }

    try {
        val file = java.io.File(filePath)
        if (!file.exists()) {
            Logger.e("UpdateInstaller", "APK file not found: $filePath")
            return
        }
    val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Logger.e("UpdateInstaller", "Failed to install APK", e)
    }
}

// Platform-specific: get OS string for MirrorChyan API
fun getMirrorOs(): String = "android"

// Platform-specific: get architecture string for MirrorChyan API
fun getMirrorArch(): String {
    return when {
        android.os.Build.SUPPORTED_ABIS.any { it.contains("arm64") } -> "arm64"
        android.os.Build.SUPPORTED_ABIS.any { it.contains("arm") } -> "arm"
        android.os.Build.SUPPORTED_ABIS.any { it.contains("x86_64") || it.contains("x64") } -> "amd64"
        android.os.Build.SUPPORTED_ABIS.any { it.contains("x86") || it.contains("i386") } -> "386"
        else -> "arm64"
    }
}

// Platform-specific: get platform name for user_agent
fun getPlatformName(): String = "Android"