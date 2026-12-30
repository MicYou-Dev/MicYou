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

use serde::{Deserialize, Serialize};
use std::fs;
use std::io::Write;
use std::path::{Path, PathBuf};

/// Mode lock: guarantees GUI, CLI and TUI never run the audio server at the same time.
/// Stored at the platform data dir as `mode.lock` with JSON `{ mode, pid }`.
#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
pub enum RunMode {
    #[serde(rename = "gui")]
    Gui,
    #[serde(rename = "cli")]
    Cli,
    #[serde(rename = "tui")]
    Tui,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModeLock {
    pub mode: RunMode,
    pub pid: u32,
    pub started_at: u64,
}

pub fn data_dir() -> PathBuf {
    #[cfg(target_os = "windows")]
    {
        std::env::var("APPDATA")
            .map(PathBuf::from)
            .unwrap_or_else(|_| PathBuf::from("."))
            .join("micyou")
    }
    #[cfg(not(target_os = "windows"))]
    {
        std::env::var("XDG_DATA_HOME")
            .ok()
            .filter(|p| !p.is_empty())
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var("HOME")
                    .ok()
                    .map(|h| PathBuf::from(h).join(".local/share"))
            })
            .unwrap_or_else(|| PathBuf::from("."))
            .join("micyou")
    }
}

pub fn lock_path() -> PathBuf {
    data_dir().join("mode.lock")
}

/// Returns true when a process with `pid` is alive on this system.
pub fn pid_alive(pid: u32) -> bool {
    if pid == 0 {
        return false;
    }
    #[cfg(unix)]
    {
        // Signal 0 performs existence check without delivering a signal
        unsafe { libc::kill(pid as i32, 0) == 0 }
    }
    #[cfg(windows)]
    {
        use winapi::um::processthreadsapi::OpenProcess;
        use winapi::um::winnt::PROCESS_QUERY_LIMITED_INFORMATION;
        let handle = unsafe { OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, 0, pid) };
        if handle.is_null() {
            return false;
        }
        unsafe { winapi::um::handleapi::CloseHandle(handle) };
        true
    }
    #[cfg(not(any(unix, windows)))]
    {
        false
    }
}

/// Returns true when the MicYou process that wrote a lock with `pid` is still
/// running. The OS reuses PIDs, so after a crash or power loss the PID may belong
/// to an unrelated program. A process whose executable cannot be queried is
/// assumed to be MicYou.
pub fn owner_alive(pid: u32) -> bool {
    pid_alive(pid) && process_exe(pid).is_none_or(|exe| is_micyou_exe(&exe))
}

fn is_micyou_exe(exe: &Path) -> bool {
    // A substring match also covers wrapped or suffixed binary names.
    exe.file_name()
        .is_some_and(|name| name.to_string_lossy().to_lowercase().contains("micyou"))
}

#[cfg(target_os = "linux")]
fn process_exe(pid: u32) -> Option<PathBuf> {
    fs::read_link(format!("/proc/{pid}/exe")).ok()
}

#[cfg(target_os = "macos")]
fn process_exe(pid: u32) -> Option<PathBuf> {
    use std::os::unix::ffi::OsStringExt;

    let mut buf = vec![0u8; libc::PROC_PIDPATHINFO_MAXSIZE as usize];
    let len = unsafe { libc::proc_pidpath(pid as i32, buf.as_mut_ptr().cast(), buf.len() as u32) };
    if len <= 0 {
        return None;
    }
    buf.truncate(len as usize);
    Some(std::ffi::OsString::from_vec(buf).into())
}

#[cfg(windows)]
fn process_exe(pid: u32) -> Option<PathBuf> {
    use std::os::windows::ffi::OsStringExt;
    use winapi::um::processthreadsapi::OpenProcess;
    use winapi::um::winbase::QueryFullProcessImageNameW;
    use winapi::um::winnt::PROCESS_QUERY_LIMITED_INFORMATION;

    let handle = unsafe { OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, 0, pid) };
    if handle.is_null() {
        return None;
    }
    let mut buf = vec![0u16; 32768];
    let mut len = buf.len() as u32;
    let ok = unsafe { QueryFullProcessImageNameW(handle, 0, buf.as_mut_ptr(), &mut len) };
    unsafe { winapi::um::handleapi::CloseHandle(handle) };
    if ok == 0 {
        return None;
    }
    Some(std::ffi::OsString::from_wide(&buf[..len as usize]).into())
}

#[cfg(not(any(target_os = "linux", target_os = "macos", windows)))]
fn process_exe(_pid: u32) -> Option<PathBuf> {
    None
}

pub fn read_lock() -> Option<ModeLock> {
    let path = lock_path();
    let raw = fs::read_to_string(path).ok()?;
    serde_json::from_str(&raw).ok()
}

/// Ignore abandoned locks when reporting a running server. A read-only command
/// must not delete the file, as a new owner may have acquired it in the meantime.
pub fn read_active_lock() -> Option<ModeLock> {
    read_lock().filter(|lock| owner_alive(lock.pid))
}

/// Acquire the mode lock for `mode`. Returns Ok(()) when acquired or the lock
/// is stale (its owner is no longer running; it is overwritten). Returns Err with
/// a helpful message when another running MicYou process owns the lock.
pub fn acquire(mode: RunMode) -> Result<(), String> {
    let dir = data_dir();
    fs::create_dir_all(&dir)
        .map_err(|e| format!("cannot create data dir {}: {e}", dir.display()))?;

    if let Some(existing) = read_lock() {
        if existing.mode == mode && existing.pid == std::process::id() {
            return Ok(());
        }
        if owner_alive(existing.pid) {
            let other = match existing.mode {
                RunMode::Gui => "MicYou GUI",
                RunMode::Cli => "MicYou CLI",
                RunMode::Tui => "MicYou TUI",
            };
            return Err(format!(
                "{other} is already running (pid {})\n\
                 Use the GUI or tray to switch modes, or stop the other process first",
                existing.pid
            ));
        }
        // Stale lock: overwrite
    }

    let lock = ModeLock {
        mode,
        pid: std::process::id(),
        started_at: std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0),
    };
    let path = lock_path();
    let mut file = fs::File::create(&path).map_err(|e| format!("cannot create lock: {e}"))?;
    let raw = serde_json::to_string_pretty(&lock).map_err(|e| e.to_string())?;
    file.write_all(raw.as_bytes()).map_err(|e| e.to_string())?;
    Ok(())
}

/// Remove the mode lock if we own it.
pub fn release() {
    if let Some(existing) = read_lock() {
        if existing.pid == std::process::id() {
            if let Err(e) = fs::remove_file(lock_path()) {
                log::warn!("[mode] failed to remove mode lock: {e}");
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::RunMode;

    #[cfg(unix)]
    #[test]
    fn lock_with_pid_reused_by_another_program_is_stale() {
        use crate::modes::mode_status;

        let data_home =
            std::env::temp_dir().join(format!("micyou-mode-lock-{}", std::process::id()));
        std::fs::create_dir_all(data_home.join("micyou")).unwrap();
        std::env::set_var("XDG_DATA_HOME", &data_home);

        // A live process that is not MicYou, as after a reboot recycles the PID.
        let mut other = std::process::Command::new("sleep")
            .arg("30")
            .spawn()
            .unwrap();
        let raw = format!(r#"{{"mode":"cli","pid":{},"started_at":0}}"#, other.id());
        std::fs::write(super::lock_path(), raw).unwrap();

        let status = mode_status();
        let stale = super::read_active_lock();
        let preserved = super::read_lock().map(|lock| lock.pid);
        let acquired = super::acquire(RunMode::Gui);
        let current = super::read_active_lock().map(|lock| lock.pid);

        other.kill().unwrap();
        other.wait().unwrap();
        std::fs::remove_dir_all(&data_home).unwrap();

        assert!(!status.running);
        assert!(stale.is_none());
        assert_eq!(preserved, Some(other.id()));
        assert_eq!(current, Some(std::process::id()));
        assert_eq!(acquired, Ok(()));
        // The test binary is a micyou one, so its own PID still counts.
        assert!(super::owner_alive(std::process::id()));
    }

    #[test]
    fn tui_mode_has_stable_lock_value() {
        assert_eq!(serde_json::to_string(&RunMode::Tui).unwrap(), "\"tui\"");
        assert_eq!(
            serde_json::from_str::<RunMode>("\"tui\"").unwrap(),
            RunMode::Tui
        );
    }
}
