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

package com.lanrhyme.micyou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.audio.LinkQuality
import com.lanrhyme.micyou.ui.kit.MicButton
import java.util.Locale

/**
 * 底部栏入口：只在连上桌面端后显示。桌面端每秒回传一次链路质量，
 * 因此这个按钮同时是「有实时统计」的指示器。
 */
@Composable
fun LinkQualityToggleButton(
    isActive: Boolean,
    rttMs: Int? = null,
    onToggle: () -> Unit
) {
    MicButton(onToggle, primary = isActive) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Speed, null, Modifier.size(18.dp))
            Text(
                if (rttMs != null) "${stringResource(R.string.linkQualityLabel)} $rttMs ms"
                else stringResource(R.string.linkQualityLabel)
            )
        }
    }
}

/**
 * 链路质量面板内容：RTT / 抖动 / 丢包 / 端到端延迟，全部由桌面端测量后回传，
 * 手机端只负责展示（手机不主动发 ping）。外层由 [Panel] 提供卡片背景。
 */
@Composable
fun LinkQualityPanel(
    quality: LinkQuality?,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 平板/横屏的底栏很宽：把四项指标并排成一行，避免面板在页面底部堆成高塔。
        val wide = maxWidth >= 520.dp
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    stringResource(R.string.linkQualityLabel),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                if (quality != null) {
                    GradeBadge(quality)
                }
            }

            if (quality == null) {
                Text(
                    stringResource(R.string.linkQualityWaiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val rtt = "${quality.rttMs} ms"
                val jitter = String.format(Locale.US, "%.1f ms", quality.jitterMs)
                val loss = String.format(Locale.US, "%.2f%%", quality.packetLoss * 100f)
                val latency = "${quality.latencyMs} ms"
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        MetricCell(stringResource(R.string.linkQualityRtt), rtt, Modifier.weight(1f))
                        MetricCell(stringResource(R.string.linkQualityJitter), jitter, Modifier.weight(1f))
                        MetricCell(stringResource(R.string.linkQualityLoss), loss, Modifier.weight(1f))
                        MetricCell(stringResource(R.string.linkQualityLatency), latency, Modifier.weight(1f))
                    }
                } else {
                    MetricRow(stringResource(R.string.linkQualityRtt), rtt)
                    MetricRow(stringResource(R.string.linkQualityJitter), jitter)
                    MetricRow(stringResource(R.string.linkQualityLoss), loss)
                    MetricRow(stringResource(R.string.linkQualityLatency), latency)
                }
            }

            Text(
                stringResource(R.string.linkQualityHint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Wide-panel cell: label above value, so four metrics line up in one row. */
@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun GradeBadge(quality: LinkQuality) {
    val (labelRes, color) = when {
        quality.rttMs <= 60 && quality.packetLoss <= 0.01f ->
            R.string.linkQualityExcellent to MaterialTheme.colorScheme.primary
        quality.rttMs <= 150 && quality.packetLoss <= 0.05f ->
            R.string.linkQualityGood to MaterialTheme.colorScheme.secondary
        quality.rttMs <= 300 && quality.packetLoss <= 0.15f ->
            R.string.linkQualityFair to MaterialTheme.colorScheme.tertiary
        else ->
            R.string.linkQualityPoor to MaterialTheme.colorScheme.error
    }
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
