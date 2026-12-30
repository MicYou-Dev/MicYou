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

//! Interactive terminal frontend embedded in the single `micyou` executable.

mod events;
mod i18n;
mod logger;
mod serve;
mod theme;
mod tui;

use clap::Parser;
use std::ffi::OsString;

#[derive(Parser)]
#[command(
    name = "micyou tui",
    version,
    about = "MicYou interactive terminal audio server"
)]
struct Args {
    /// 音频服务器端口（UDP 端口自动 +1，默认读共享 server.json）
    #[arg(long)]
    port: Option<u16>,
    /// 服务模式：wifi | usb | web（默认读共享 server.json）
    #[arg(long, value_parser = ["wifi", "usb", "web"])]
    mode: Option<String>,
    /// 指定输出音频设备名称
    #[arg(long)]
    device: Option<String>,
    /// 绑定地址
    #[arg(long)]
    bind: Option<String>,
}

/// Run the TUI frontend. `args` are the arguments after the leading `tui`
/// mode selector.
pub fn run(args: impl IntoIterator<Item = OsString>) -> Result<(), String> {
    #[cfg(target_os = "linux")]
    micyou_core::platform::alsa::filter_alsa_stderr();

    let args = Args::parse_from(std::iter::once(OsString::from("micyou tui")).chain(args));
    let runtime = tokio::runtime::Builder::new_multi_thread()
        .enable_all()
        .build()
        .map_err(|e| format!("failed to start async runtime: {e}"))?;
    runtime.block_on(serve::run(serve::ServeArgs {
        port: args.port,
        mode: args.mode,
        device: args.device,
        bind: args.bind,
    }))
}
