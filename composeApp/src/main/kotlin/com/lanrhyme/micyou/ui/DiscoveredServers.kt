// SPDX-License-Identifier: GPL-3.0-or-later
package com.lanrhyme.micyou.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanrhyme.micyou.network.DiscoveredDevice

@Composable
internal fun DiscoveredServers(
    servers: List<DiscoveredDevice>,
    host: String,
    port: String,
    onSelect: (DiscoveredDevice) -> Unit,
) {
    // A single row keeps manual entry and the start button accessible on busy networks.
    val portNumber = port.toIntOrNull()
    val selectedIndex = servers.indexOfFirst { it.hostAddress == host.trim() && it.port == portNumber }
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        val layout = scroll.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (item == null || item.offset < layout.viewportStartOffset ||
            item.offset + item.size > layout.viewportEndOffset
        ) {
            scroll.animateScrollToItem(selectedIndex)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val single = servers.size == 1
        val cardWidth = if (single) Modifier.width(maxWidth) else Modifier.widthIn(max = maxWidth.coerceAtMost(280.dp))
        LazyRow(
            Modifier.fillMaxWidth().selectableGroup(), state = scroll,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(servers, key = { _, server -> "${server.hostAddress}:${server.port}" }) { index, device ->
                ServerCard(device, index == selectedIndex, cardWidth, fillContent = single) {
                    onSelect(device)
                }
            }
        }
    }
}

@Composable
private fun ServerCard(
    device: DiscoveredDevice,
    selected: Boolean,
    modifier: Modifier,
    fillContent: Boolean,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val accent = colors.primary
    val fill by animateColorAsState(
        if (selected) accent.copy(alpha = 0.12f) else colors.surfaceVariant.copy(alpha = 0.6f),
        label = "serverSelection",
    )
    val address = if (':' in device.hostAddress) "[${device.hostAddress}]" else device.hostAddress
    val name = device.name.removeSurrounding("MicYou (", ")").ifBlank { device.name }
    Row(
        modifier
            .clip(shape).background(fill)
            .border(1.dp, if (selected) accent.copy(alpha = 0.45f) else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.DesktopWindows, null, Modifier.size(22.dp), accent)
        Column(
            Modifier.weight(1f, fill = fillContent),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                name, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row {
                Text(
                    address, Modifier.weight(1f, fill = false), color = colors.onSurfaceVariant,
                    fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(":${device.port}", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null, Modifier.size(19.dp), if (selected) accent else colors.onSurfaceVariant,
        )
    }
}
