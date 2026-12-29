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

package com.lanrhyme.micyou.util

import com.lanrhyme.micyou.network.UDP_PORT_OFFSET

/**
 * 应用全局常量定义
 */
object Constants {
    // 注意：PACKET_MAGIC 定义在 Protocol.kt 中，使用 PACKET_MAGIC 常量

    // ==================== 端口配置 ====================
    /** 默认 TCP 端口 (Wi-Fi / USB 模式) */
    const val DEFAULT_TCP_PORT = 8554

    /** 默认 UDP 端口 (TCP 端口 + UDP_PORT_OFFSET，见 Protocol.kt) */
    const val DEFAULT_UDP_PORT = DEFAULT_TCP_PORT + UDP_PORT_OFFSET

    // ==================== Channel 容量配置 ====================
    /** 控制消息发送通道容量 */
    const val MESSAGE_CHANNEL_CAPACITY = 64
}
