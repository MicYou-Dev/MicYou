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

use serde::Serialize;

#[derive(Debug, Clone, Serialize)]
pub struct BlackHoleStatus {
    pub installed: bool,
    pub switch_audio_source: bool,
    pub device_name: Option<String>,
}

#[cfg(any(target_os = "macos", test))]
fn is_blackhole_name(name: &str) -> bool {
    let lower = name.to_lowercase();
    lower.contains("blackhole")
}

/// Check if BlackHole is installed by scanning cpal output devices
#[cfg(target_os = "macos")]
pub fn is_installed() -> bool {
    use cpal::traits::{DeviceTrait, HostTrait};

    let host = cpal::default_host();
    if let Ok(devices) = host.output_devices() {
        for dev in devices {
            if let Some(name) = micyou_audio::device_name(&dev) {
                if is_blackhole_name(&name) {
                    return true;
                }
            }
        }
    }
    false
}

#[cfg(not(target_os = "macos"))]
pub fn is_installed() -> bool {
    false
}

/// Get the name of the first BlackHole device found
#[cfg(target_os = "macos")]
fn find_blackhole_device_name() -> Option<String> {
    use cpal::traits::{DeviceTrait, HostTrait};

    let host = cpal::default_host();
    if let Ok(devices) = host.output_devices() {
        for dev in devices {
            if let Some(name) = micyou_audio::device_name(&dev) {
                if is_blackhole_name(&name) {
                    return Some(name);
                }
            }
        }
    }
    None
}

#[cfg(not(target_os = "macos"))]
fn find_blackhole_device_name() -> Option<String> {
    None
}

/// Get the path to SwitchAudioSource, checking Homebrew paths on macOS
#[cfg(any(target_os = "macos", test))]
fn get_switch_audio_source_cmd() -> std::path::PathBuf {
    let paths = [
        "/opt/homebrew/bin/SwitchAudioSource",
        "/usr/local/bin/SwitchAudioSource",
    ];
    for path in &paths {
        if std::path::Path::new(path).exists() {
            return std::path::PathBuf::from(path);
        }
    }
    std::path::PathBuf::from("SwitchAudioSource")
}

/// Check if SwitchAudioSource CLI tool is installed
#[cfg(target_os = "macos")]
pub async fn is_switch_audio_source_installed() -> bool {
    let cmd = get_switch_audio_source_cmd();
    if cmd.is_absolute() {
        cmd.exists()
    } else {
        tokio::process::Command::new("which")
            .arg("SwitchAudioSource")
            .output()
            .await
            .map(|o| o.status.success())
            .unwrap_or(false)
    }
}

#[cfg(not(target_os = "macos"))]
pub async fn is_switch_audio_source_installed() -> bool {
    false
}

/// Get full BlackHole status for the frontend
pub async fn check_blackhole() -> Result<BlackHoleStatus, String> {
    let installed = is_installed();
    let switch_audio = is_switch_audio_source_installed().await;
    let device_name = if installed {
        find_blackhole_device_name()
    } else {
        None
    };

    Ok(BlackHoleStatus {
        installed,
        switch_audio_source: switch_audio,
        device_name,
    })
}

#[cfg(target_os = "macos")]
pub(crate) use routing::{follow_input, restore_input};

#[cfg(any(target_os = "macos", test))]
mod routing {
    use super::is_blackhole_name;
    use tokio_util::sync::CancellationToken;

    #[derive(serde::Deserialize)]
    struct Device {
        name: String,
        id: String,
    }

    // SwitchAudioSource -a emits one JSON object per line, not a JSON array.
    fn devices(output: &str) -> impl Iterator<Item = Device> + '_ {
        output.lines().filter_map(|line| {
            let device: Device = serde_json::from_str(line).ok()?;
            device.id.parse::<u32>().ok().filter(|id| *id > 0)?;
            Some(device)
        })
    }

    struct Route {
        owner: CancellationToken,
        original: String,
        target: String,
    }

    #[derive(Default)]
    struct InputState {
        route: Option<Route>,
    }

    impl InputState {
        async fn connect(
            &mut self,
            owner: CancellationToken,
            mut run: impl AsyncFnMut(&[&str]) -> Result<String, String>,
        ) -> Result<(), String> {
            if owner.is_cancelled() {
                return Ok(());
            }
            // A replacement connection inherits the original microphone.
            if let Some(route) = &mut self.route {
                route.owner = owner;
                return Ok(());
            }
            let list = run(&["-a", "-t", "input", "-f", "json"]).await?;
            let Some(target) = devices(&list).find(|dev| is_blackhole_name(&dev.name)) else {
                return Ok(());
            };
            let current = run(&["-c", "-t", "input", "-f", "json"]).await?;
            let original = devices(&current)
                .next()
                .ok_or("Cannot identify current input")?;
            if is_blackhole_name(&original.name) || owner.is_cancelled() {
                return Ok(());
            }
            run(&["-t", "input", "-i", &target.id]).await?;
            self.route = Some(Route {
                owner,
                original: original.id,
                target: target.id,
            });
            Ok(())
        }

        async fn restore(
            &mut self,
            force: bool,
            mut run: impl AsyncFnMut(&[&str]) -> Result<String, String>,
        ) -> Result<(), String> {
            let Some(route) = &self.route else {
                return Ok(());
            };
            if !force && !route.owner.is_cancelled() {
                return Ok(());
            }
            let current = run(&["-c", "-t", "input", "-f", "json"]).await?;
            let device = devices(&current)
                .next()
                .ok_or("Cannot identify current input")?;
            // A manual input change takes precedence. Keep failed restores for stop/quit to retry.
            if device.id == route.target && is_blackhole_name(&device.name) {
                run(&["-t", "input", "-i", &route.original]).await?;
            }
            self.route = None;
            Ok(())
        }
    }

    static INPUT: tokio::sync::Mutex<InputState> =
        tokio::sync::Mutex::const_new(InputState { route: None });

    async fn run(args: &[&str]) -> Result<String, String> {
        use std::time::Duration;
        let mut command = tokio::process::Command::new(super::get_switch_audio_source_cmd());
        command.args(args).kill_on_drop(true);
        let output = tokio::time::timeout(Duration::from_secs(2), command.output())
            .await
            .map_err(|_| "SwitchAudioSource timed out")?
            .map_err(|err| err.to_string())?;
        if !output.status.success() {
            return Err(format!("SwitchAudioSource exited with {}", output.status));
        }
        Ok(String::from_utf8_lossy(&output.stdout).into_owned())
    }

    // Keep external commands off the network handshake. Dropping the child guard also
    // covers task aborts without cancelling the transport's own token.
    pub(crate) fn follow_input(parent: &CancellationToken) -> tokio_util::sync::DropGuard {
        let session = parent.child_token();
        let guard = session.clone().drop_guard();
        tokio::spawn(async move {
            if let Err(error) = INPUT.lock().await.connect(session.clone(), run).await {
                log::warn!("[BlackHole] input switch failed: {error}");
                return;
            }
            session.cancelled().await;
            if let Err(error) = INPUT.lock().await.restore(false, run).await {
                log::warn!("[BlackHole] restore failed: {error}");
            }
        });
        guard
    }

    pub(crate) async fn restore_input() {
        if let Err(error) = INPUT.lock().await.restore(true, run).await {
            log::warn!("[BlackHole] restore on stop failed: {error}");
        }
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        const MIC: &str = r#"{"name":"Built-in Mic","id":"11"}"#;
        const BLACKHOLE: &str = r#"{"name":"BlackHole 2ch","id":"22"}"#;
        const DEVICES: &str = r#"{"name":"Built-in Mic","id":"11"}
{"name":"BlackHole 2ch","id":"22"}"#;

        async fn switch(args: &[&str]) -> Result<String, String> {
            match args {
                ["-a", "-t", "input", "-f", "json"] => Ok(DEVICES.into()),
                ["-c", "-t", "input", "-f", "json"] => Ok(MIC.into()),
                ["-t", "input", "-i", "22"] => Ok(String::new()),
                _ => panic!("Unexpected switch: {args:?}"),
            }
        }

        #[tokio::test]
        async fn takeover_keeps_original_and_failed_restore_retries_on_quit() {
            let mut state = InputState::default();
            let first = CancellationToken::new();
            let second = CancellationToken::new();
            state.connect(first.clone(), switch).await.unwrap();
            assert_eq!(state.route.as_ref().unwrap().original, "11");
            first.cancel();
            state
                .connect(second.clone(), async |_| panic!("duplicate switch"))
                .await
                .unwrap();
            state
                .restore(false, async |_| panic!("stale disconnect"))
                .await
                .unwrap();
            second.cancel();
            let failed = state
                .restore(false, async |args| match args {
                    ["-c", ..] => Ok(BLACKHOLE.into()),
                    ["-t", "input", "-i", "11"] => Err("device busy".into()),
                    _ => panic!("wrong device"),
                })
                .await;
            assert!(failed.is_err());
            let mut restored = false;
            state
                .restore(true, async |args| match args {
                    ["-c", ..] => Ok(BLACKHOLE.into()),
                    ["-t", "input", "-i", "11"] => {
                        restored = true;
                        Ok(String::new())
                    }
                    _ => panic!("wrong device"),
                })
                .await
                .unwrap();
            assert!(restored && state.route.is_none());
        }

        #[tokio::test]
        async fn manual_change_wins_even_on_forced_shutdown() {
            let mut state = InputState::default();
            state
                .connect(CancellationToken::new(), switch)
                .await
                .unwrap();
            state
                .restore(true, async |args| {
                    assert_eq!(args[0], "-c");
                    Ok(r#"{"name":"USB Mic","id":"33"}"#.into())
                })
                .await
                .unwrap();
            assert!(state.route.is_none());
        }

        #[tokio::test]
        async fn no_switch_without_a_restorable_input() {
            for current in [BLACKHOLE, "", r#"{"id":"","name":"Mic"}"#] {
                let mut state = InputState::default();
                let result = state
                    .connect(CancellationToken::new(), async |args| match args[0] {
                        "-a" => Ok(DEVICES.into()),
                        "-c" => Ok(current.into()),
                        _ => panic!("unsafe switch"),
                    })
                    .await;
                assert_eq!(result.is_ok(), current == BLACKHOLE);
                assert!(state.route.is_none());
            }
        }

        #[tokio::test]
        async fn cancelled_session_never_launches_commands() {
            let parent = CancellationToken::new();
            parent.cancel();
            let _guard = follow_input(&parent);
            tokio::task::yield_now().await;
            restore_input().await;
            assert!(INPUT.lock().await.route.is_none());
        }
    }
}
