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

// objc's msg_send! expands to cfgs rustc does not know about.
#![allow(unexpected_cfgs)]

mod app;
mod commands;
mod events;
mod host;
#[cfg(target_os = "linux")]
mod kwin_effects;
mod macos_dock;
mod macos_window;
mod menubar;
mod tray;
mod window;

/// The single executable also hosts the CLI and TUI frontends, so it keeps the
/// console subsystem on Windows to make their terminal I/O work. The GUI hides
/// the console window again when Windows allocated one just for this process;
/// a console inherited from a terminal must stay visible.
#[cfg(target_os = "windows")]
mod windows_console {
    use std::ffi::c_void;

    #[link(name = "kernel32")]
    extern "system" {
        fn GetConsoleProcessList(process_list: *mut u32, count: u32) -> u32;
        fn GetConsoleWindow() -> *mut c_void;
    }

    #[link(name = "user32")]
    extern "system" {
        fn ShowWindow(hwnd: *mut c_void, cmd_show: i32) -> i32;
    }

    const SW_HIDE: i32 = 0;

    pub fn hide_if_standalone() {
        unsafe {
            let mut processes = [0u32; 4];
            let count = GetConsoleProcessList(processes.as_mut_ptr(), processes.len() as u32);
            if count > 1 {
                return;
            }
            let console = GetConsoleWindow();
            if !console.is_null() {
                ShowWindow(console, SW_HIDE);
            }
        }
    }
}

/// Picks the WebKitGTK rendering path before GTK starts.
///
/// The accelerated DMA-BUF renderer is the default, including on NVIDIA:
/// with explicit sync disabled (`__NV_DISABLE_EXPLICIT_SYNC=1`) current
/// drivers render through it on KWin. `MICYOU_RENDERER=software` or
/// `--software-rendering` switches to CPU rendering. Variables already set
/// in the environment always win.
#[cfg(target_os = "linux")]
fn configure_renderer() {
    let software = std::env::args_os().any(|arg| arg == "--software-rendering")
        || std::env::var("MICYOU_RENDERER")
            .is_ok_and(|value| value.eq_ignore_ascii_case("software"));
    let set_default = |key: &str, value: &str| {
        if std::env::var_os(key).is_none() {
            std::env::set_var(key, value);
        }
    };

    if software {
        set_default("WEBKIT_DISABLE_DMABUF_RENDERER", "1");
        set_default("WEBKIT_DISABLE_COMPOSITING_MODE", "1");
        eprintln!("[Renderer] Software rendering fallback enabled");
    } else if std::path::Path::new("/proc/driver/nvidia/version").exists() {
        set_default("__NV_DISABLE_EXPLICIT_SYNC", "1");
    }
}

fn main() {
    let mut args = std::env::args_os().skip(1);
    let mode = args.next();
    let rest: Vec<std::ffi::OsString> = args.collect();

    match mode.as_ref().and_then(|arg| arg.to_str()) {
        Some("cli") | Some("--cli") => {
            if let Err(error) = micyou_cli::run(rest) {
                eprintln!("error: {error}");
                std::process::exit(1);
            }
            return;
        }
        Some("tui") | Some("--tui") => {
            if let Err(error) = micyou_tui::run(rest) {
                eprintln!("error: {error}");
                std::process::exit(1);
            }
            return;
        }
        _ => {}
    }

    #[cfg(target_os = "windows")]
    windows_console::hide_if_standalone();

    #[cfg(target_os = "linux")]
    configure_renderer();

    app::run()
}
