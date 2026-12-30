// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.ui.kit.MicDialogSurface
import com.lanrhyme.micyou.ui.kit.MicIcon
import com.lanrhyme.micyou.ui.kit.MicSpinner

@Composable
internal fun CommunityDialog(
    title: String,
    count: String?,
    loading: String?,
    error: String?,
    dismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    MicDialogSurface(dismiss, wide = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (count != null) Text(count, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MicIcon(Icons.Rounded.Close, stringResource(R.string.close), dismiss)
        }
        Spacer(Modifier.height(14.dp))
        when {
            loading != null -> Column(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MicSpinner()
                Text(loading, style = MaterialTheme.typography.bodyMedium)
            }
            error != null -> Text(error, color = MaterialTheme.colorScheme.error)
            else -> content()
        }
    }
}
