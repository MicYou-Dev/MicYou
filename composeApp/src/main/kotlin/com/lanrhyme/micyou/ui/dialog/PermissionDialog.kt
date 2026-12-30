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

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.ui.kit.MicButton
import com.lanrhyme.micyou.ui.kit.MicDialog
import com.lanrhyme.micyou.ui.kit.panelShape
import com.lanrhyme.micyou.util.PermissionState
import com.lanrhyme.micyou.util.PermissionType

fun getRequiredPermissions(activity: ComponentActivity): List<PermissionState> {
    val permissions = mutableListOf(
        PermissionState(
            type = PermissionType.RECORD_AUDIO,
            manifestPermission = Manifest.permission.RECORD_AUDIO,
            isGranted = ContextCompat.checkSelfPermission(
                activity,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        permissions.add(
            PermissionState(
                type = PermissionType.POST_NOTIFICATIONS,
                manifestPermission = Manifest.permission.POST_NOTIFICATIONS,
                isGranted = ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
            )
        )
    }
    return permissions
}

fun hasAllRequiredPermissions(permissions: List<PermissionState>): Boolean =
    permissions.filter { it.type.isRequired }.all { it.isGranted }

@Composable
fun PermissionDialog(
    activity: ComponentActivity? = null,
    permissions: List<PermissionState>,
    onDismiss: () -> Unit,
    onRequestPermissions: (List<String>) -> Unit,
) {
    val realActivity = activity ?: (LocalContext.current as? ComponentActivity) ?: return
    val hasRequiredPermissions = hasAllRequiredPermissions(permissions)
    val ungrantedPermissions = permissions.filter { !it.isGranted }

    MicDialog(
        onDismissRequest = {
            if (hasRequiredPermissions) onDismiss()
        },
        title = { Text(stringResource(R.string.permissionDialogTitle)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.permissionDialogMessage),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                permissions.forEach { permission ->
                    PermissionCard(
                        permission = permission,
                        onRequestPermission = { perm -> onRequestPermissions(listOf(perm)) },
                    )
                }
            }
        },
        confirmButton = {
            if (hasRequiredPermissions) {
                MicButton(onClick = onDismiss) {
                    Text(stringResource(R.string.permissionAllGranted))
                }
            } else {
                MicButton(onClick = {
                    val toRequest = ungrantedPermissions.map { it.manifestPermission }
                    if (toRequest.isNotEmpty()) onRequestPermissions(toRequest)
                }) {
                    Text(stringResource(R.string.permissionRequestButton))
                }
            }
        },
        dismissButton = {
            if (!hasRequiredPermissions) {
                // Escape hatch when RECORD_AUDIO is permanently denied ("Don't ask again").
                MicButton(
                    primary = false,
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", realActivity.packageName, null),
                        )
                        try { realActivity.startActivity(intent) } catch (_: Throwable) {}
                    },
                ) {
                    Text(stringResource(R.string.settingsTitle))
                }
            }
        },
    )
}

@Composable
private fun PermissionCard(
    permission: PermissionState,
    onRequestPermission: (String) -> Unit,
) {
    val icon: ImageVector = when (permission.type) {
        PermissionType.RECORD_AUDIO -> Icons.Rounded.Mic
        PermissionType.POST_NOTIFICATIONS -> Icons.Rounded.Notifications
    }
    val label = when (permission.type) {
        PermissionType.RECORD_AUDIO -> stringResource(R.string.permissionRecordAudioLabel)
        PermissionType.POST_NOTIFICATIONS -> stringResource(R.string.permissionPostNotificationsLabel)
    }
    val description = when (permission.type) {
        PermissionType.RECORD_AUDIO -> stringResource(R.string.permissionRecordAudioDesc)
        PermissionType.POST_NOTIFICATIONS -> stringResource(R.string.permissionPostNotificationsDesc)
    }
    val grantedStateDesc = stringResource(
        if (permission.isGranted) R.string.permissionAllGranted else R.string.permissionRequestButton
    )
    val canRequest = !permission.isGranted

    Card(
        shape = panelShape(),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { stateDescription = grantedStateDesc }
            .then(
                if (canRequest) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.permissionRequestButton),
                        onClick = { onRequestPermission(permission.manifestPermission) },
                    )
                } else {
                    Modifier
                }
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (permission.isGranted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (permission.type.isRequired) {
                        stringResource(R.string.permissionRequired)
                    } else {
                        stringResource(R.string.permissionOptional)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (permission.type.isRequired) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (permission.isGranted) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.permissionAllGranted),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
