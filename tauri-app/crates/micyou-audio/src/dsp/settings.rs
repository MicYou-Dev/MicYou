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

/// Host-provided DSP stage invoked at plugin chain nodes. The first argument
/// is the chain node name: either the legacy synthetic [`PLUGIN_CHAIN_NODE`]
/// (runs every registered plugin, in registry order) or a per-plugin node
/// ([`PLUGIN_NODE_PREFIX`] + plugin id, runs just that plugin). The second
/// argument is the 0-based occurrence of that node among entries with the same
/// name (always 0 unless a plugin opted into `dsp.allowMultipleNodes`).
pub type ExternalDspHook = Box<dyn FnMut(&str, usize, &mut Vec<f32>, usize, f64) + Send>;

/// Legacy synthetic processing-chain node that invokes all registered plugins.
pub const PLUGIN_CHAIN_NODE: &str = "Plugins";

/// Prefix of per-plugin processing-chain nodes: `Plugin:<plugin-id>`.
pub const PLUGIN_NODE_PREFIX: &str = "Plugin:";

/// Build the processing-chain node name for a plugin id.
pub fn plugin_chain_node(plugin_id: &str) -> String {
    format!("{PLUGIN_NODE_PREFIX}{plugin_id}")
}

/// Extract the plugin id from a per-plugin chain node name.
pub fn parse_plugin_chain_node(node: &str) -> Option<&str> {
    node.strip_prefix(PLUGIN_NODE_PREFIX)
}

#[derive(Debug, Clone, PartialEq, serde::Deserialize, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct EqualizerConfig {
    pub enabled: bool,
    pub pre_amp: f32,
    pub gains: Vec<f32>, // 10 bands
}

impl Default for EqualizerConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            pre_amp: 0.0,
            gains: vec![0.0; 10],
        }
    }
}

/// Audio DSP settings, synced from the frontend.
#[derive(Debug, Clone, serde::Deserialize, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct AudioDspSettings {
    pub gain: f32, // dB, -50 to +50
    pub ns_enabled: bool,
    pub ns_type: String,   // "PureVox", "RNNoise", "Speexdsp"
    pub ns_intensity: f32, // 0..100
    pub dereverb_enabled: bool,
    pub dereverb_level: f32, // 0..100
    pub agc_enabled: bool,
    pub agc_target: f32, // 0..32767
    pub agc_attack: f32, // raw slider value 1..100, maps to 0.001..0.1
    pub agc_decay: f32,  // raw slider value 1..100, maps to 0.0001..0.01
    pub vad_enabled: bool,
    pub vad_threshold: f32, // dB, -100..0
    pub aec_enabled: bool,

    /// Output playback ring buffer headroom in milliseconds (100..1200).
    #[serde(default = "default_output_buffer_ms")]
    pub output_buffer_ms: u32,

    #[serde(default)]
    pub processing_chain: Vec<String>,
    #[serde(default)]
    pub equalizer: EqualizerConfig,
}

impl Default for AudioDspSettings {
    fn default() -> Self {
        Self {
            gain: 0.0,
            ns_enabled: false,
            ns_type: "PureVox".to_string(),
            ns_intensity: 50.0,
            dereverb_enabled: false,
            dereverb_level: 50.0,
            agc_enabled: false,
            agc_target: 16000.0,
            agc_attack: 50.0,
            agc_decay: 50.0,
            vad_enabled: false,
            vad_threshold: -40.0,
            aec_enabled: false,
            output_buffer_ms: 300,
            processing_chain: vec![
                "AEC".to_string(),
                "NoiseReduction".to_string(),
                "Dereverb".to_string(),
                "Equalizer".to_string(),
                "Amplifier".to_string(),
                "AGC".to_string(),
                "VAD".to_string(),
            ],
            equalizer: EqualizerConfig::default(),
        }
    }
}

impl AudioDspSettings {
    pub fn normalize(&mut self) {
        if !matches!(self.ns_type.as_str(), "PureVox" | "RNNoise" | "Speexdsp") {
            self.ns_type = Self::default().ns_type;
        }
        self.enforce_aec_availability();
    }

    /// Clears `aec_enabled` when this platform cannot capture a far-end reference.
    pub fn enforce_aec_availability(&mut self) -> bool {
        self.apply_aec_availability(crate::aec::aec_reference_availability())
    }

    pub(crate) fn apply_aec_availability(&mut self, availability: crate::aec::AecAvailability) -> bool {
        if !self.aec_enabled || availability.available {
            return false;
        }
        log::warn!(
            "[AEC] Disabled: no far-end reference capture is available ({})",
            availability
                .reason
                .map(|reason| reason.as_str())
                .unwrap_or("unknown")
        );
        self.aec_enabled = false;
        true
    }
}

fn default_output_buffer_ms() -> u32 {
    300
}
