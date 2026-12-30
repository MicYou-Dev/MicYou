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

package com.lanrhyme.micyou

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.lanrhyme.micyou.ui.kit.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.lanrhyme.micyou.network.ConnectionErrorDetails
import com.lanrhyme.micyou.theme.AppTheme
import com.lanrhyme.micyou.ui.dialog.PermissionDialog
import com.lanrhyme.micyou.ui.MobileHome
import com.lanrhyme.micyou.util.currentTimeSeconds
import com.lanrhyme.micyou.util.formatBytes
import com.lanrhyme.micyou.util.setAppLocale
import com.lanrhyme.micyou.viewmodel.UpdateDownloadState
import com.lanrhyme.micyou.util.openUrl
import com.lanrhyme.micyou.util.PermissionState
import com.lanrhyme.micyou.viewmodel.MainViewModel
import androidx.activity.ComponentActivity

@Composable
fun App(
    viewModel: MainViewModel? = null,
    activity: ComponentActivity? = null,
    // Permission dialog parameters (Android)
    showPermissionDialog: Boolean = false,
    currentPermissions: List<PermissionState> = emptyList(),
    onRequestPermissions: (List<String>) -> Unit = {},
    onPermissionDialogDismiss: () -> Unit = {},
    // Flag to indicate permission dialog has been dismissed (to control first launch dialog timing)
    isPermissionDialogDismissed: Boolean = true
) {
    val finalViewModel = viewModel ?: viewModel { MainViewModel() }
    val uiState by finalViewModel.uiState.collectAsState()
    val languageCode = uiState.language.code

    // Track initial language to avoid unnecessary recreate on first composition
    val initialLanguageCode = remember { languageCode }
    LaunchedEffect(languageCode) {
        if (languageCode != initialLanguageCode) {
            setAppLocale(languageCode)
            activity?.recreate()
        }
    }

    key(languageCode) {
        val seedColorObj = androidx.compose.ui.graphics.Color(uiState.seedColor.toInt())
        val updateInfo = uiState.updateInfo
        val showFirstLaunchDialog = uiState.showFirstLaunchDialog && isPermissionDialogDismissed

        AppTheme(
            themeMode = uiState.themeMode,
            seedColor = seedColorObj,
            useDynamicColor = uiState.useDynamicColor,
            oledPureBlack = uiState.oledPureBlack,
            paletteStyle = uiState.paletteStyle,
            useExpressiveShapes = uiState.useExpressiveShapes
        ) {
            MobileHome(finalViewModel)

            // Update Dialog
            if (updateInfo != null) {
                val downloadState = uiState.updateDownloadState
                val downloadProgress = uiState.updateDownloadProgress
                val downloadedBytes = uiState.updateDownloadedBytes
                val totalBytes = uiState.updateTotalBytes
                val updateError = uiState.updateErrorMessage
                val useMirrorDownload = uiState.useMirrorDownload
                val isDownloading = downloadState == UpdateDownloadState.Downloading
                val isInstalling = downloadState == UpdateDownloadState.Installing
                val isFailed = downloadState == UpdateDownloadState.Failed

                MicDialog(
                    onDismissRequest = {
                        if (!isDownloading && !isInstalling) {
                            finalViewModel.dismissUpdateDialog()
                        }
                    },
                    title = { Text(stringResource(R.string.updateTitle)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (isFailed) {
                                Text(String.format(stringResource(R.string.updateDownloadFailed), updateError ?: ""))
                            } else if (isInstalling) {
                                Text(stringResource(R.string.updateInstalling))
                            } else if (isDownloading) {
                                Text(stringResource(R.string.updateDownloading))
                                Spacer(Modifier.height(12.dp))
                                MicProgress(downloadProgress)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    formatBytes(downloadedBytes) + " / " + formatBytes(totalBytes),
                                    fontSize = 12.sp
                                )
                            } else {
                                Text(String.format(stringResource(R.string.updateMessage), updateInfo.versionName))

                                if (useMirrorDownload && updateInfo.mirrorUrl != null) {
                                    updateInfo.cdkExpiredTime?.let { expiredTime ->
                                        val now = currentTimeSeconds()
                                        val daysLeft = (expiredTime - now) / (24 * 60 * 60)
                                        if (daysLeft in 1..7) {
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                stringResource(R.string.mirrorCdkExpiredWarning),
                                                color = MaterialTheme.colorScheme.error,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        if (isFailed) {
                            MicButton(onClick = {
                                finalViewModel.openGitHubRelease()
                            }) {
                                Text(stringResource(R.string.updateGoToGitHub))
                            }
                        } else if (!isDownloading && !isInstalling) {
                            MicButton(onClick = {
                                finalViewModel.downloadAndInstallUpdate()
                            }) {
                                Text(stringResource(R.string.updateNow))
                            }
                        }
                    },
                    dismissButton = {
                        if (!isDownloading && !isInstalling) {
                            MicButton(primary = false, onClick = { finalViewModel.dismissUpdateDialog() }) {
                                Text(stringResource(R.string.updateLater))
                            }
                        }
                    }
                )
            }

            // First Launch Dialog
            if (showFirstLaunchDialog) {
                MicDialog(
                    onDismissRequest = { },
                    title = { Text(stringResource(R.string.firstLaunchTitle)) },
                    text = {
                        Column(
                            modifier = Modifier
                                .widthIn(min = 320.dp, max = 420.dp)
                                .heightIn(max = 400.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.firstLaunchMessage),
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = stringResource(R.string.firstLaunchQuickStartTitle),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            listOf(
                                R.string.firstLaunchStep1Title to R.string.firstLaunchStep1Desc,
                                R.string.firstLaunchStep2Title to R.string.firstLaunchStep2Desc,
                                R.string.firstLaunchStep3Title to R.string.firstLaunchStep3Desc,
                            ).forEach { (title, description) ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = panelShape(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                                        Text(stringResource(description), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        MicButton(onClick = {
                            openUrl("https://github.com/MicYou-Dev/MicYou")
                        }) {
                            Text(stringResource(R.string.firstLaunchDownloadPc))
                        }
                    },
                    dismissButton = {
                        MicButton(primary = false, onClick = {
                            finalViewModel.dismissFirstLaunchDialog()
                        }) {
                            Text(stringResource(R.string.firstLaunchGotItButton))
                        }
                    }
                )
            }

            // Permission Dialog (Android)
            if (showPermissionDialog && currentPermissions.isNotEmpty()) {
                PermissionDialog(
                    activity = activity,
                    permissions = currentPermissions,
                    onDismiss = onPermissionDialogDismiss,
                    onRequestPermissions = onRequestPermissions
                )
            }

            // Connection Error Dialog
            val errorDetailsValue = uiState.errorDetails
            val errorMessage = uiState.errorMessage
            if (uiState.showErrorDialog && errorDetailsValue != null) {
                ConnectionErrorDialog(
                    errorDetails = errorDetailsValue,
                    onDismiss = { finalViewModel.dismissErrorDialog() },
                    onRetry = { finalViewModel.retryAfterError() }
                )
            } else if (uiState.showErrorDialog && !errorMessage.isNullOrBlank()) {
                MicDialog(
                    onDismissRequest = finalViewModel::dismissErrorDialog,
                    title = { Text(stringResource(R.string.statusError)) },
                    text = { Text(errorMessage, Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = {
                        MicButton(finalViewModel::dismissErrorDialog) {
                            Text(stringResource(R.string.errorDialogDismiss))
                        }
                    },
                )
            }
        }
    }
}

/**
 * 连接错误对话框组件
 */
@Composable
private fun ConnectionErrorDialog(
    errorDetails: ConnectionErrorDetails,
    onDismiss: () -> Unit,
    onRetry: () -> Unit
) {
    MicDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = errorDetails.localizedTitle,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = errorDetails.localizedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (errorDetails.recoverySuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.errorSuggestionsTitle),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    errorDetails.recoverySuggestions.forEach { suggestion ->
                        Text(
                            text = if (suggestion.startsWith("•")) suggestion else "• $suggestion",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            MicButton(onClick = onRetry) {
                Text(stringResource(R.string.errorDialogRetry))
            }
        },
        dismissButton = {
            MicButton(primary = false, onClick = onDismiss) {
                Text(stringResource(R.string.errorDialogDismiss))
            }
        }
    )
}