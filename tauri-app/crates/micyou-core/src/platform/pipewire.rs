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

use std::process::{Child, Command};
use std::sync::Mutex;

const SINK_NAME: &str = "MicYouVirtualSink";
const SOURCE_NAME: &str = "MicYouVirtualMic";

static STATE: Mutex<PipeWireState> = Mutex::new(PipeWireState {
    sink_node_id: None,
    source_node_id: None,
    loopback_child: None,
    is_setup: false,
    original_default_source: None,
});

struct PipeWireState {
    sink_node_id: Option<String>,
    source_node_id: Option<String>,
    loopback_child: Option<Child>,
    is_setup: bool,
    original_default_source: Option<String>,
}

pub fn is_available() -> bool {
    Command::new("pw-cli")
        .arg("--version")
        .output()
        .map(|o| o.status.success())
        .unwrap_or(false)
}

pub fn is_setup() -> bool {
    STATE.lock().map(|s| s.is_setup).unwrap_or(false)
}

pub fn setup(resource_dir: Option<&std::path::Path>) -> bool {
    if !is_available() {
        log::error!("[PipeWire] PipeWire is not available");
        return false;
    }

    log::info!("[PipeWire] Setting up PipeWire virtual audio device...");

    cleanup();

    if !create_virtual_sink() {
        log::error!("[PipeWire] Failed to create virtual Sink");
        return false;
    }

    wait_for_device(500);

    if !create_loopback() {
        log::error!("[PipeWire] Failed to create loopback");
        cleanup();
        return false;
    }

    wait_for_device(500);

    if !hide_virtual_sink() {
        log::warn!("[PipeWire] Failed to hide virtual Sink (non-fatal)");
    }

    let source_id = find_node_id_by_name(SOURCE_NAME);

    save_original_default_source();

    if !set_default_source() {
        log::warn!("[PipeWire] Failed to set default source (non-fatal)");
    }

    // Set ALSA_CONFIG_PATH to redirect ALSA output to virtual sink
    setup_alsa_config(resource_dir);

    let mut state = match STATE.lock() {
        Ok(s) => s,
        Err(e) => {
            log::error!("[PipeWire] Failed to lock state: {}", e);
            return false;
        }
    };

    state.source_node_id = source_id;
    state.is_setup = true;

    log::info!("[PipeWire] Virtual audio device setup complete");
    true
}

/// Set up ALSA_CONFIG_PATH environment variable to redirect ALSA output to virtual sink.
/// This is the key mechanism that makes cpal/ALSA route audio to the PipeWire virtual sink.
fn setup_alsa_config(resource_dir: Option<&std::path::Path>) {
    // Find the bundled ALSA config file
    let alsa_config = find_alsa_config(resource_dir);
    match alsa_config {
        Some(path) => {
            log::info!("[PipeWire] Setting ALSA_CONFIG_PATH={}", path.display());
            std::env::set_var("ALSA_CONFIG_PATH", &path);
        }
        None => {
            log::warn!(
                "[PipeWire] ALSA config file not found, audio may not route to virtual sink"
            );
        }
    }
}

/// Locate the bundled micyou-pipewire.conf inside the resolved resource
/// directory (see [`crate::platform::resources::find_resource_dir`]).
fn find_alsa_config(resource_dir: Option<&std::path::Path>) -> Option<std::path::PathBuf> {
    resource_dir
        .map(|dir| dir.join("alsa").join("micyou-pipewire.conf"))
        .filter(|path| path.exists())
}

pub fn cleanup() {
    log::info!("[PipeWire] Cleaning up virtual audio device...");

    let (had_original, loopback_child, sink_id) = {
        let mut state = match STATE.lock() {
            Ok(s) => s,
            Err(_) => return,
        };
        let had = state.original_default_source.is_some();
        let child = state.loopback_child.take();
        let sink = state.sink_node_id.take();
        state.is_setup = false;
        state.source_node_id = None;
        (had, child, sink)
    };

    if had_original {
        restore_original_default_source();
        std::thread::sleep(std::time::Duration::from_millis(200));
    }

    if let Some(child) = loopback_child {
        stop_loopback(child);
    }

    destroy_node_by_name(SOURCE_NAME, "Virtual Source");

    if let Some(id) = sink_id {
        destroy_node(&id, "Virtual Sink");
    } else {
        destroy_node_by_name(SINK_NAME, "Virtual Sink");
    }

    log::info!("[PipeWire] Virtual audio device cleanup complete");
}

fn create_virtual_sink() -> bool {
    log::debug!("[PipeWire] Creating virtual Sink: {}", SINK_NAME);

    match Command::new("pw-cli")
        .args([
            "create-node",
            "adapter",
            "factory.name=support.null-audio-sink",
            &format!("node.name={}", SINK_NAME),
            "media.class=Audio/Sink",
            "object.linger=true",
            "audio.position=[FL FR]",
            "monitor.mode=disabled",
        ])
        .output()
    {
        Ok(output) => {
            let stdout = String::from_utf8_lossy(&output.stdout);
            let stderr = String::from_utf8_lossy(&output.stderr);
            let combined = format!("{}{}", stdout, stderr);
            let exit_ok = output.status.success();

            if exit_ok || combined.contains("created") || combined.contains("bound") {
                let id = extract_numeric_id(&combined);
                if let Ok(mut state) = STATE.lock() {
                    state.sink_node_id = id.clone();
                }
                log::info!(
                    "[PipeWire] Virtual Sink created successfully (id: {:?})",
                    id
                );
                true
            } else {
                log::error!("[PipeWire] Failed to create virtual Sink: {}", combined);
                false
            }
        }
        Err(e) => {
            log::error!("[PipeWire] Error creating virtual Sink: {}", e);
            false
        }
    }
}

fn create_loopback() -> bool {
    log::debug!(
        "[PipeWire] Creating loopback: {} -> {}",
        SINK_NAME,
        SOURCE_NAME
    );

    let capture_props = format!(
        "{{\"node.target\": \"{}\", \"media.class\": \"Stream/Input/Audio\", \"stream.capture.sink\": true}}",
        SINK_NAME
    );
    let playback_props = format!(
        "{{\"node.name\": \"{}\", \"node.description\": \"{}\", \"media.class\": \"Audio/Source\"}}",
        SOURCE_NAME,
        SOURCE_NAME
    );

    match Command::new("pw-loopback")
        .arg(format!("--capture-props={}", capture_props))
        .arg(format!("--playback-props={}", playback_props))
        .spawn()
    {
        Ok(mut child) => {
            let pid = child.id();

            std::thread::sleep(std::time::Duration::from_millis(100));

            let is_alive = child.try_wait().ok().flatten().is_none();

            if is_alive {
                if let Ok(mut state) = STATE.lock() {
                    state.loopback_child = Some(child);
                }
                log::info!("[PipeWire] Loopback created successfully (pid: {})", pid);
                true
            } else {
                match child.wait() {
                    Ok(status) if status.success() => {
                        log::info!("[PipeWire] Loopback exited normally");
                        true
                    }
                    Ok(status) => {
                        log::error!("[PipeWire] Loopback exited with status: {}", status);
                        false
                    }
                    Err(e) => {
                        log::error!("[PipeWire] Failed to get loopback exit status: {}", e);
                        false
                    }
                }
            }
        }
        Err(e) => {
            log::error!("[PipeWire] Error creating loopback: {}", e);
            false
        }
    }
}

fn hide_virtual_sink() -> bool {
    log::debug!("[PipeWire] Hiding virtual Sink: {}", SINK_NAME);

    match Command::new("pw-cli")
        .args([
            "set-param",
            SINK_NAME,
            "Props",
            "{media.role=Communication device.intended-roles=Communication}",
        ])
        .output()
    {
        Ok(output) => {
            if output.status.success() {
                log::info!("[PipeWire] Virtual Sink hidden");
                true
            } else {
                let stderr = String::from_utf8_lossy(&output.stderr);
                log::warn!("[PipeWire] Failed to hide virtual Sink: {}", stderr);
                false
            }
        }
        Err(e) => {
            log::error!("[PipeWire] Error hiding virtual Sink: {}", e);
            false
        }
    }
}

fn set_default_source() -> bool {
    log::debug!("[PipeWire] Setting default source: {}", SOURCE_NAME);

    // Try wpctl first (preferred for PipeWire)
    let node_id = STATE.lock().ok().and_then(|s| s.source_node_id.clone());

    if let Some(ref id) = node_id {
        match Command::new("wpctl").args(["set-default", id]).output() {
            Ok(output) if output.status.success() => {
                log::info!("[PipeWire] Default source set via wpctl (id: {})", id);
                return true;
            }
            Ok(output) => {
                let stderr = String::from_utf8_lossy(&output.stderr);
                log::warn!("[PipeWire] wpctl set-default failed: {}", stderr);
            }
            Err(e) => {
                log::warn!("[PipeWire] wpctl set-default error: {}", e);
            }
        }
    }

    // Fallback to pactl
    match Command::new("pactl")
        .args(["set-default-source", SOURCE_NAME])
        .output()
    {
        Ok(output) if output.status.success() => {
            log::info!("[PipeWire] Default source set using pactl");
            true
        }
        Ok(output) => {
            let stderr = String::from_utf8_lossy(&output.stderr);
            log::warn!("[PipeWire] pactl failed to set default source: {}", stderr);
            false
        }
        Err(e) => {
            log::error!("[PipeWire] Error setting default source with pactl: {}", e);
            false
        }
    }
}

fn save_original_default_source() {
    match Command::new("pactl").arg("get-default-source").output() {
        Ok(output) if output.status.success() => {
            let source = String::from_utf8_lossy(&output.stdout).trim().to_string();
            if !source.is_empty() && source != SOURCE_NAME {
                if let Ok(mut state) = STATE.lock() {
                    state.original_default_source = Some(source.clone());
                }
                log::debug!("[PipeWire] Saved original default source: {}", source);
            }
        }
        _ => {
            log::warn!("[PipeWire] Failed to save original default source");
        }
    }
}

fn restore_original_default_source() {
    let original = STATE
        .lock()
        .ok()
        .and_then(|s| s.original_default_source.clone());
    let original = match original {
        Some(o) => o,
        None => return,
    };

    match Command::new("pactl")
        .args(["set-default-source", &original])
        .output()
    {
        Ok(output) if output.status.success() => {
            log::info!("[PipeWire] Restored original default source: {}", original);
        }
        Ok(output) => {
            let stderr = String::from_utf8_lossy(&output.stderr);
            log::warn!(
                "[PipeWire] Failed to restore original default source: {}",
                stderr
            );
        }
        Err(e) => {
            log::warn!("[PipeWire] Error restoring original default source: {}", e);
        }
    }

    if let Ok(mut state) = STATE.lock() {
        state.original_default_source = None;
    }
}

fn find_node_id_by_name(name: &str) -> Option<String> {
    match Command::new("pw-cli").arg("list-objects").output() {
        Ok(output) => {
            let stdout = String::from_utf8_lossy(&output.stdout);
            let mut current_id: Option<String> = None;
            for line in stdout.lines() {
                if let Some(caps) = regex_match_id(line) {
                    current_id = Some(caps);
                } else if current_id.is_some()
                    && line.contains("node.name")
                    && line.contains(&format!("\"{}\"", name))
                {
                    return current_id;
                }
            }
            None
        }
        Err(e) => {
            log::warn!("[PipeWire] Error finding node ID for '{}': {}", name, e);
            None
        }
    }
}

fn regex_match_id(line: &str) -> Option<String> {
    let trimmed = line.trim_start();
    if trimmed.starts_with("id ") || trimmed.starts_with("id\t") {
        let rest = &trimmed[3..].trim_start();
        let end = rest
            .find(|c: char| !c.is_ascii_digit())
            .unwrap_or(rest.len());
        if end > 0 {
            return Some(rest[..end].to_string());
        }
    }
    None
}

fn extract_numeric_id(text: &str) -> Option<String> {
    for word in text.split_whitespace() {
        if word.chars().all(|c| c.is_ascii_digit()) && !word.is_empty() {
            return Some(word.to_string());
        }
    }
    None
}

fn stop_loopback(mut child: Child) {
    let pid = child.id();
    unsafe {
        libc::kill(pid as i32, libc::SIGTERM);
    }
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(2);
    loop {
        match child.try_wait() {
            Ok(Some(_)) => break,
            Ok(None) if std::time::Instant::now() < deadline => {
                std::thread::sleep(std::time::Duration::from_millis(25));
            }
            _ => {
                let _ = child.kill();
                let _ = child.wait();
                break;
            }
        }
    }
    log::debug!("[PipeWire] Loopback process terminated (pid: {})", pid);
}

fn destroy_node(node_id: &str, description: &str) {
    match Command::new("pw-cli").args(["destroy", node_id]).output() {
        Ok(output) => {
            if output.status.success() {
                log::debug!("[PipeWire] {} destroyed (id: {})", description, node_id);
            } else {
                let stderr = String::from_utf8_lossy(&output.stderr);
                log::warn!("[PipeWire] Failed to destroy {}: {}", description, stderr);
            }
        }
        Err(e) => {
            log::error!("[PipeWire] Error destroying {}: {}", description, e);
        }
    }
}

fn destroy_node_by_name(node_name: &str, description: &str) {
    if let Some(id) = find_node_id_by_name(node_name) {
        destroy_node(&id, description);
    } else {
        log::debug!(
            "[PipeWire] {} node ID not found for destruction (name: {})",
            description,
            node_name
        );
    }
}

/// Wait for a PipeWire device to appear, polling at intervals.
fn wait_for_device(max_wait_ms: u64) {
    let check_interval_ms = 50u64;
    let mut waited = 0u64;
    while waited < max_wait_ms {
        if device_exists() {
            return;
        }
        std::thread::sleep(std::time::Duration::from_millis(check_interval_ms));
        waited += check_interval_ms;
    }
}

pub fn device_exists() -> bool {
    match Command::new("pw-cli").arg("list-objects").output() {
        Ok(output) => {
            let stdout = String::from_utf8_lossy(&output.stdout);
            stdout.contains(SINK_NAME) && stdout.contains(SOURCE_NAME)
        }
        Err(_) => false,
    }
}

struct DistroRule {
    key: &'static str,
    os_ids: &'static [&'static str],
    pkg_managers: &'static [&'static str],
    install_cmd: &'static str,
}

const DISTRO_RULES: &[DistroRule] = &[
    DistroRule {
        key: "arch",
        os_ids: &["arch", "cachyos", "manjaro", "endeavouros", "artix", "garuda", "parabola"],
        pkg_managers: &["pacman"],
        install_cmd: "sudo pacman -S pipewire pipewire-pulse",
    },
    DistroRule {
        key: "debian",
        os_ids: &[
            "debian", "ubuntu", "linuxmint", "mint", "pop", "elementary", "zorin", "kali",
            "deepin", "raspbian", "devuan",
        ],
        pkg_managers: &["apt", "apt-get"],
        install_cmd: "sudo apt install pipewire pipewire-pulse",
    },
    DistroRule {
        key: "fedora",
        os_ids: &["fedora", "rhel", "centos", "rocky", "alma", "nobara", "redhat"],
        pkg_managers: &["dnf"],
        install_cmd: "sudo dnf install pipewire pipewire-pulseaudio",
    },
    DistroRule {
        key: "opensuse",
        os_ids: &["suse", "opensuse", "opensuse-tumbleweed", "opensuse-leap"],
        pkg_managers: &["zypper"],
        install_cmd: "sudo zypper install pipewire pipewire-pulseaudio",
    },
    DistroRule {
        key: "alpine",
        os_ids: &["alpine"],
        pkg_managers: &["apk"],
        install_cmd: "sudo apk add pipewire pipewire-pulse",
    },
    DistroRule {
        key: "void",
        os_ids: &["void"],
        pkg_managers: &["xbps-install"],
        install_cmd: "sudo xbps-install -S pipewire",
    },
    DistroRule {
        key: "gentoo",
        os_ids: &["gentoo"],
        pkg_managers: &["emerge"],
        install_cmd: "sudo emerge --ask media-video/pipewire",
    },
];

/// Detects Linux distribution and returns `(distro_key, install_command)`.
pub fn detect_install_info() -> (String, String) {
    if let Some(info) = detect_from_os_release() {
        return info;
    }
    for rule in DISTRO_RULES {
        if rule.pkg_managers.iter().any(|bin| path_exists_or_on_path(bin)) {
            return (rule.key.to_string(), rule.install_cmd.to_string());
        }
    }
    (
        "debian".to_string(),
        "sudo apt install pipewire pipewire-pulse".to_string(),
    )
}

fn path_exists_or_on_path(bin: &str) -> bool {
    if std::path::Path::new(&format!("/usr/bin/{}", bin)).exists()
        || std::path::Path::new(&format!("/bin/{}", bin)).exists()
    {
        return true;
    }
    if let Ok(path_var) = std::env::var("PATH") {
        for dir in path_var.split(':') {
            if std::path::Path::new(dir).join(bin).exists() {
                return true;
            }
        }
    }
    false
}

fn detect_from_os_release() -> Option<(String, String)> {
    let content = std::fs::read_to_string("/etc/os-release")
        .or_else(|_| std::fs::read_to_string("/usr/lib/os-release"))
        .ok()?;
    parse_os_release_info(&content)
}

pub fn parse_os_release_info(content: &str) -> Option<(String, String)> {
    let mut id = String::new();
    let mut id_like = String::new();

    for line in content.lines() {
        let line = line.trim();
        if let Some(val) = line.strip_prefix("ID=") {
            id = val.trim_matches(|c| c == '"' || c == '\'').to_lowercase();
        } else if let Some(val) = line.strip_prefix("ID_LIKE=") {
            id_like = val.trim_matches(|c| c == '"' || c == '\'').to_lowercase();
        }
    }

    DISTRO_RULES
        .iter()
        .find(|rule| {
            rule.os_ids
                .iter()
                .any(|&tok| id == tok || id_like.split_whitespace().any(|l| l == tok))
        })
        .map(|rule| (rule.key.to_string(), rule.install_cmd.to_string()))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parse_os_release_maps_known_distros() {
        let cases = [
            ("ID=arch\n", "arch", "sudo pacman -S pipewire pipewire-pulse"),
            ("ID=cachyos\nID_LIKE=arch\n", "arch", "sudo pacman -S pipewire pipewire-pulse"),
            ("ID=ubuntu\nID_LIKE=debian\n", "debian", "sudo apt install pipewire pipewire-pulse"),
            ("ID=fedora\n", "fedora", "sudo dnf install pipewire pipewire-pulseaudio"),
            (
                "ID=\"opensuse-tumbleweed\"\nID_LIKE=\"opensuse suse\"\n",
                "opensuse",
                "sudo zypper install pipewire pipewire-pulseaudio",
            ),
        ];
        for (content, expected_distro, expected_cmd) in cases {
            let (distro, cmd) = parse_os_release_info(content).unwrap();
            assert_eq!(distro, expected_distro);
            assert_eq!(cmd, expected_cmd);
        }
    }
}
