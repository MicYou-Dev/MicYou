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

//! Keyboard & mouse input handling and config persistence for the TUI.

use super::{split_layout, TuiApp};
use crossterm::event::{
    KeyCode, KeyEvent, KeyEventKind, KeyModifiers, MouseButton, MouseEvent, MouseEventKind as K,
};
use micyou_core::server::ServerState;
use ratatui::layout::Rect;

/// Handle mouse events: click tabs to switch, click list rows to select,
/// scroll wheel to navigate lists and logs.
pub(super) fn handle_mouse(
    app: &mut TuiApp,
    mouse: MouseEvent,
    area: Rect,
    state: &ServerState,
) -> bool {
    let chunks = split_layout(area);
    let (col, row) = (mouse.column, mouse.row);
    match mouse.kind {
        K::Down(MouseButton::Left) | K::Up(MouseButton::Left) => {
            let is_up = matches!(mouse.kind, K::Up(_));
            if row == chunks[1].y {
                if let Some(tab) = app.tab_hit(col) {
                    app.tab = tab;
                }
                return false;
            }
            let body = chunks[2];
            if row > body.y && row < body.y + body.height - 1 {
                let row_in = (row - body.y - 1) as usize;
                match app.tab {
                    1 if row_in <= 6 => {
                        app.selected_setting = row_in;
                        if is_up {
                            toggle_setting(app, row_in, state);
                        }
                    }
                    2 => {
                        let len = app.settings.processing_chain.len();
                        if row_in < len {
                            app.chain_index = row_in;
                        }
                    }
                    3 if row_in <= 4 => {
                        app.selected_conn = row_in;
                        if is_up {
                            act_conn(app, row_in);
                        }
                    }
                    _ => {}
                }
            }
            false
        }
        K::ScrollDown => {
            match app.tab {
                1 => app.selected_setting = (app.selected_setting + 1).min(6),
                2 => {
                    let len = app.settings.processing_chain.len();
                    if app.chain_index + 1 < len {
                        app.chain_index += 1;
                    }
                }
                3 => app.selected_conn = (app.selected_conn + 1).min(4),
                4 => app.log_offset = app.log_offset.saturating_add(1),
                _ => {}
            }
            false
        }
        K::ScrollUp => {
            match app.tab {
                1 => app.selected_setting = app.selected_setting.saturating_sub(1),
                2 => app.chain_index = app.chain_index.saturating_sub(1),
                3 => app.selected_conn = app.selected_conn.saturating_sub(1),
                4 => app.log_offset = app.log_offset.saturating_sub(1),
                _ => {}
            }
            false
        }
        _ => false,
    }
}

fn toggle_setting(app: &mut TuiApp, idx: usize, state: &ServerState) {
    match idx {
        1 if app.aec_runtime_available => {
            app.settings.aec_enabled = !app.settings.aec_enabled;
        }
        2 => app.settings.ns_enabled = !app.settings.ns_enabled,
        3 => app.settings.dereverb_enabled = !app.settings.dereverb_enabled,
        4 => app.settings.agc_enabled = !app.settings.agc_enabled,
        5 => app.settings.vad_enabled = !app.settings.vad_enabled,
        _ => {}
    }
    sync_settings(app, state);
}

fn act_conn(app: &mut TuiApp, idx: usize) {
    match idx {
        0 => {
            app.prefs.mode = match app.prefs.mode.as_str() {
                "wifi" => "usb".to_string(),
                "usb" => "web".to_string(),
                _ => "wifi".to_string(),
            };
            app.mode.clone_from(&app.prefs.mode);
            sync_server_prefs(app);
        }
        3 => {
            app.prefs.auto_bind = !app.prefs.auto_bind;
            if !app.prefs.auto_bind && app.prefs.bind_address.is_empty() {
                app.prefs.bind_address = "0.0.0.0".to_string();
            }
            sync_server_prefs(app);
        }
        _ => {}
    }
}

/// Windows reports a key-up event after every key-down; ignore releases.
pub(super) fn is_actionable_key(key: &KeyEvent) -> bool {
    key.kind != KeyEventKind::Release
}

pub(super) fn handle_key(app: &mut TuiApp, key: KeyEvent, state: &ServerState) -> bool {
    match key.code {
        KeyCode::Char('q') | KeyCode::Char('Q') | KeyCode::Esc => return true,
        KeyCode::Char('c') if key.modifiers.contains(KeyModifiers::CONTROL) => return true,
        KeyCode::Tab | KeyCode::Right => app.tab = (app.tab + 1) % 5,
        KeyCode::BackTab | KeyCode::Left => app.tab = (app.tab + 4) % 5,
        KeyCode::Up => match app.tab {
            1 => app.selected_setting = app.selected_setting.saturating_sub(1),
            3 => app.selected_conn = app.selected_conn.saturating_sub(1),
            4 => app.log_offset = app.log_offset.saturating_add(1),
            2 => {
                let chain = &mut app.settings.processing_chain;
                if app.chain_index > 0 {
                    chain.swap(app.chain_index, app.chain_index - 1);
                    app.chain_index -= 1;
                    sync_settings(app, state);
                }
            }
            _ => {}
        },
        KeyCode::Down => match app.tab {
            1 => app.selected_setting = (app.selected_setting + 1).min(6),
            3 => app.selected_conn = (app.selected_conn + 1).min(4),
            4 => app.log_offset = app.log_offset.saturating_sub(1),
            2 => {
                let chain = &mut app.settings.processing_chain;
                if app.chain_index + 1 < chain.len() {
                    chain.swap(app.chain_index, app.chain_index + 1);
                    app.chain_index += 1;
                    sync_settings(app, state);
                }
            }
            _ => {}
        },
        KeyCode::Enter => {
            if app.tab == 1 {
                toggle_setting(app, app.selected_setting, state);
            } else if app.tab == 3 {
                act_conn(app, app.selected_conn);
            }
        }
        KeyCode::Char('-') | KeyCode::Char('_') => {
            if app.tab == 1 {
                match app.selected_setting {
                    0 => app.settings.gain = (app.settings.gain - 1.0).clamp(-50.0, 50.0),
                    6 => {
                        app.settings.output_buffer_ms =
                            (app.settings.output_buffer_ms.saturating_sub(100)).clamp(100, 1200);
                    }
                    _ => {}
                }
                sync_settings(app, state);
            } else if app.tab == 3 {
                match app.selected_conn {
                    1 => {
                        app.prefs.port = app.prefs.port.saturating_sub(10).max(1024);
                        app.port = app.prefs.port;
                        sync_server_prefs(app);
                    }
                    2 => {
                        app.prefs.web_port = app.prefs.web_port.saturating_sub(10).max(1024);
                        sync_server_prefs(app);
                    }
                    _ => {}
                }
            }
        }
        KeyCode::Char('+') | KeyCode::Char('=') => {
            if app.tab == 1 {
                match app.selected_setting {
                    0 => app.settings.gain = (app.settings.gain + 1.0).clamp(-50.0, 50.0),
                    6 => {
                        app.settings.output_buffer_ms =
                            (app.settings.output_buffer_ms + 100).clamp(100, 1200);
                    }
                    _ => {}
                }
                sync_settings(app, state);
            } else if app.tab == 3 {
                match app.selected_conn {
                    1 => {
                        app.prefs.port = app.prefs.port.saturating_add(10);
                        app.port = app.prefs.port;
                        sync_server_prefs(app);
                    }
                    2 => {
                        app.prefs.web_port = app.prefs.web_port.saturating_add(10);
                        sync_server_prefs(app);
                    }
                    _ => {}
                }
            }
        }
        _ => {}
    }
    false
}

fn sync_settings(app: &mut TuiApp, state: &ServerState) {
    if let Err(e) = state.controls().apply_dsp_settings(app.settings.clone()) {
        app.log(format!("[err] {e}"));
    }
}

fn sync_server_prefs(app: &mut TuiApp) {
    if let Err(e) = micyou_core::config::save_server_prefs(&app.prefs) {
        app.log(format!("[err] {e}"));
    }
}
