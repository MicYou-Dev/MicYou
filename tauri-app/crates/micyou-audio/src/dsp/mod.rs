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

//! Modular DSP chain operating on 48 kHz interleaved `f32` PCM samples.

mod dynamics;
mod eq;
#[cfg(feature = "noise-suppression")]
mod neural;
mod noise;
mod settings;

pub use dynamics::compute_rms;
pub use settings::{
    parse_plugin_chain_node, plugin_chain_node, AudioDspSettings, EqualizerConfig,
    ExternalDspHook, PLUGIN_CHAIN_NODE, PLUGIN_NODE_PREFIX,
};

use std::sync::{Arc, RwLock};

use nnnoiseless::DenoiseState;

use dynamics::{deinterleave_stereo, reinterleave_stereo, soft_clip, update_spectrum, BufferLevelManager};
use eq::EqualizerEffect;
#[cfg(feature = "noise-suppression")]
use neural::{AecProcessor, FarEndBuffer, PureVoxProcessor, AEC_HOP_LEN, PUREVOX_HOP_LEN};
use noise::{process_rnnoise_single_channel, DereverbState, SpeexStyleNS, RNNOISE_FRAME_SIZE};

#[cfg(feature = "noise-suppression")]
use crate::AecFailure;

/// Main DSP processor operating on 48 kHz f32 PCM samples.
pub struct DspProcessor {
    settings: Arc<RwLock<AudioDspSettings>>,
    denoiser_left: Box<DenoiseState<'static>>,
    denoiser_right: Box<DenoiseState<'static>>,
    ns_buffer_left: Vec<f32>,
    ns_buffer_right: Vec<f32>,
    #[cfg(feature = "noise-suppression")]
    purevox_left: Option<PureVoxProcessor>,
    #[cfg(feature = "noise-suppression")]
    purevox_right: Option<PureVoxProcessor>,
    #[cfg(feature = "noise-suppression")]
    purevox_load_failed: bool,
    #[cfg(feature = "noise-suppression")]
    aec: Option<AecProcessor>,
    #[cfg(feature = "noise-suppression")]
    aec_session_failed: bool,
    #[cfg(feature = "noise-suppression")]
    aec_failure: Option<AecFailure>,
    #[cfg(feature = "noise-suppression")]
    far_end: FarEndBuffer,
    speex_ns: SpeexStyleNS,
    equalizer: EqualizerEffect,
    buffer_manager: BufferLevelManager,
    dereverb: DereverbState,
    agc_envelope: f32,
    agc_smoothed_gain: f32,
    vad_fade: f32,
    raw_spectrum: Vec<f32>,
    processed_spectrum: Vec<f32>,
    accum_buffer: Vec<f32>,
    output_buffer: Vec<f32>,
    to_process_buf: Vec<f32>,
    // Pre-allocated channel scratch buffers reused across all stereo/mono stages.
    scratch_left: Vec<f32>,
    scratch_right: Vec<f32>,
    #[cfg(feature = "noise-suppression")]
    scratch_mono: Vec<f32>,
    #[cfg(feature = "noise-suppression")]
    scratch_aec_out: Vec<f32>,
    external_hook: Option<ExternalDspHook>,
}

impl DspProcessor {
    pub fn new(settings: Arc<RwLock<AudioDspSettings>>) -> Self {
        Self {
            settings,
            denoiser_left: DenoiseState::new(),
            denoiser_right: DenoiseState::new(),
            ns_buffer_left: Vec::with_capacity(RNNOISE_FRAME_SIZE * 2),
            ns_buffer_right: Vec::with_capacity(RNNOISE_FRAME_SIZE * 2),
            #[cfg(feature = "noise-suppression")]
            purevox_left: None,
            #[cfg(feature = "noise-suppression")]
            purevox_right: None,
            #[cfg(feature = "noise-suppression")]
            purevox_load_failed: false,
            #[cfg(feature = "noise-suppression")]
            aec: None,
            #[cfg(feature = "noise-suppression")]
            aec_session_failed: false,
            #[cfg(feature = "noise-suppression")]
            aec_failure: None,
            #[cfg(feature = "noise-suppression")]
            far_end: FarEndBuffer::new(),
            speex_ns: SpeexStyleNS::new(),
            equalizer: EqualizerEffect::new(),
            buffer_manager: BufferLevelManager::new(),
            dereverb: DereverbState::new(),
            agc_envelope: 0.0,
            agc_smoothed_gain: 1.0,
            vad_fade: 1.0,
            raw_spectrum: vec![0.0; 64],
            processed_spectrum: vec![0.0; 64],
            accum_buffer: Vec::new(),
            output_buffer: vec![0.0; 960],
            to_process_buf: Vec::new(),
            scratch_left: Vec::with_capacity(RNNOISE_FRAME_SIZE * 2),
            scratch_right: Vec::with_capacity(RNNOISE_FRAME_SIZE * 2),
            #[cfg(feature = "noise-suppression")]
            scratch_mono: Vec::with_capacity(AEC_HOP_LEN * 2),
            #[cfg(feature = "noise-suppression")]
            scratch_aec_out: Vec::with_capacity(AEC_HOP_LEN * 2),
            external_hook: None,
        }
    }

    pub fn set_external_hook(&mut self, hook: Option<ExternalDspHook>) {
        self.external_hook = hook;
    }

    /// Process a chunk of f32 PCM audio in-place. Returns `(raw_rms, processed_rms)`.
    pub fn process(&mut self, data: &mut Vec<f32>, channels: usize, queued_ms: f64) -> (f32, f32) {
        if data.is_empty() {
            return (0.0, 0.0);
        }

        let raw_rms = compute_rms(data);
        update_spectrum(data, &mut self.raw_spectrum);

        self.accum_buffer.extend_from_slice(data);
        let channels = channels.max(1);
        let samples_per_frame = RNNOISE_FRAME_SIZE * channels;
        let frame_count = self.accum_buffer.len() / samples_per_frame;

        if frame_count == 0 {
            data.clear();
            return (raw_rms, 0.0);
        }

        let process_count = frame_count * samples_per_frame;
        self.to_process_buf.clear();
        self.to_process_buf
            .extend_from_slice(&self.accum_buffer[..process_count]);
        self.accum_buffer.drain(..process_count);

        let mut to_process = std::mem::take(&mut self.to_process_buf);

        // Hold the read guard only while running the stages that don't mutate
        // `self.settings` (the settings RwLock is never written from the audio
        // thread, so reading without cloning avoids per-frame heap copies).
        let settings_arc = Arc::clone(&self.settings);
        let settings = settings_arc
            .read()
            .unwrap_or_else(|poisoned| poisoned.into_inner());

        for (chain_position, effect) in settings.processing_chain.iter().enumerate() {
            match effect.as_str() {
                "AEC" =>
                {
                    #[cfg(feature = "noise-suppression")]
                    if settings.aec_enabled {
                        self.apply_aec(&mut to_process, channels);
                    }
                }
                "NoiseReduction" if settings.ns_enabled => {
                    self.apply_noise_reduction(&mut to_process, channels, &settings);
                }
                "Dereverb" if settings.dereverb_enabled => {
                    self.dereverb
                        .process(&mut to_process, channels, settings.dereverb_level);
                }
                "Equalizer" if settings.equalizer.enabled => {
                    self.equalizer.update_filters(&settings.equalizer);
                    self.equalizer.process(&mut to_process, channels);
                }
                "Amplifier" if settings.gain.abs() > 0.01 => {
                    let gain_linear = 10.0_f32.powf(settings.gain / 20.0);
                    for sample in to_process.iter_mut() {
                        *sample *= gain_linear;
                    }
                }
                "AGC" if settings.agc_enabled => {
                    let attack_rate = settings.agc_attack / 1000.0;
                    let decay_rate = settings.agc_decay / 10000.0;
                    self.apply_agc(&mut to_process, settings.agc_target, attack_rate, decay_rate);
                }
                "VAD" if settings.vad_enabled => {
                    self.apply_vad(&mut to_process, settings.vad_threshold);
                }
                PLUGIN_CHAIN_NODE => {
                    if let Some(hook) = &mut self.external_hook {
                        hook(PLUGIN_CHAIN_NODE, 0, &mut to_process, channels, queued_ms);
                    }
                }
                node if node.starts_with(PLUGIN_NODE_PREFIX) => {
                    let occurrence = settings.processing_chain[..chain_position]
                        .iter()
                        .filter(|previous| previous.as_str() == node)
                        .count();
                    if let Some(hook) = &mut self.external_hook {
                        hook(node, occurrence, &mut to_process, channels, queued_ms);
                    }
                }
                _ => {}
            }
        }
        drop(settings);

        self.buffer_manager
            .process(&to_process, channels, queued_ms, &mut self.output_buffer);

        for sample in self.output_buffer.iter_mut() {
            *sample = soft_clip(*sample);
        }

        self.to_process_buf = to_process;

        data.clear();
        data.extend_from_slice(&self.output_buffer);

        let processed_rms = compute_rms(data);
        update_spectrum(data, &mut self.processed_spectrum);

        (raw_rms, processed_rms)
    }

    pub fn get_spectrums(&self) -> (Vec<f32>, Vec<f32>) {
        (self.raw_spectrum.clone(), self.processed_spectrum.clone())
    }

    #[cfg(feature = "noise-suppression")]
    pub fn set_far_end_audio(&mut self, far_end: &[f32]) {
        self.far_end.feed(far_end);
    }

    #[cfg(not(feature = "noise-suppression"))]
    pub fn set_far_end_audio(&mut self, _far_end: &[f32]) {}

    #[cfg(feature = "noise-suppression")]
    pub fn take_aec_failure(&mut self) -> Option<AecFailure> {
        self.aec_failure.take()
    }

    #[cfg(not(feature = "noise-suppression"))]
    pub fn take_aec_failure(&mut self) -> Option<crate::AecFailure> {
        None
    }

    #[cfg(feature = "noise-suppression")]
    pub fn reset_aec_session(&mut self) {
        self.far_end.clear();
        self.aec_failure = None;
        self.aec_session_failed = false;
        if let Some(aec) = &mut self.aec {
            aec.reset();
        }
    }

    #[cfg(not(feature = "noise-suppression"))]
    pub fn reset_aec_session(&mut self) {}

    // ── AEC ───────────────────────────────────────────────────────────────

    #[cfg(feature = "noise-suppression")]
    fn ensure_aec_loaded(&mut self) -> bool {
        if self.aec.is_some() {
            return true;
        }
        if self.aec_session_failed {
            return false;
        }
        match AecProcessor::new() {
            Ok(processor) => {
                log::info!("[DSP] AEC7 native model ready");
                self.aec = Some(processor);
                true
            }
            Err(error) => {
                log::error!("[DSP] Failed to initialize AEC7 model: {error}");
                self.aec_session_failed = true;
                self.aec_failure = Some(AecFailure::ModelLoadFailed);
                false
            }
        }
    }

    #[cfg(feature = "noise-suppression")]
    fn fail_aec_inference(&mut self) {
        self.aec = None;
        self.aec_session_failed = true;
        self.aec_failure = Some(AecFailure::InferenceFailed);
    }

    #[cfg(feature = "noise-suppression")]
    fn process_aec_mono(&mut self, input: &[f32]) -> Result<(), String> {
        if !input.len().is_multiple_of(AEC_HOP_LEN) {
            return Err(format!(
                "invalid AEC input length: {}, expected a multiple of {AEC_HOP_LEN}",
                input.len()
            ));
        }

        let processor = self
            .aec
            .as_mut()
            .expect("AEC model must be loaded before processing");
        self.scratch_aec_out.clear();
        self.scratch_aec_out.reserve(input.len());

        let mut far_hop = [0.0f32; AEC_HOP_LEN];
        let mut clean_hop = [0.0f32; AEC_HOP_LEN];

        for chunk in input.as_chunks::<AEC_HOP_LEN>().0 {
            if self.far_end.take_hop_into(&mut far_hop) {
                processor.process_into(chunk, &far_hop, &mut clean_hop)?;
                self.scratch_aec_out.extend_from_slice(&clean_hop);
            } else {
                self.scratch_aec_out.extend_from_slice(chunk);
            }
        }

        Ok(())
    }

    #[cfg(feature = "noise-suppression")]
    fn apply_aec(&mut self, data: &mut Vec<f32>, channels: usize) {
        if !self.ensure_aec_loaded() {
            return;
        }

        let result = if channels > 1 {
            self.scratch_mono.clear();
            self.scratch_mono.reserve(data.len() / channels);
            let inv = 1.0 / channels as f32;
            for frame in data.chunks_exact(channels) {
                self.scratch_mono.push(frame.iter().sum::<f32>() * inv);
            }
            let mono = std::mem::take(&mut self.scratch_mono);
            let res = self.process_aec_mono(&mono);
            self.scratch_mono = mono;
            res
        } else {
            self.process_aec_mono(data)
        };

        if let Err(error) = result {
            log::error!("[DSP] AEC inference failed: {error}");
            self.fail_aec_inference();
            return;
        }

        if channels == 1 {
            data.clear();
            data.extend_from_slice(&self.scratch_aec_out);
        } else {
            data.clear();
            data.reserve(self.scratch_aec_out.len() * channels);
            for &sample in &self.scratch_aec_out {
                data.extend(std::iter::repeat_n(sample, channels));
            }
        }
    }

    // ── Noise Reduction ───────────────────────────────────────────────────

    fn apply_noise_reduction(
        &mut self,
        data: &mut [f32],
        channels: usize,
        settings: &AudioDspSettings,
    ) {
        match settings.ns_type.as_str() {
            "RNNoise" => self.apply_rnnoise(data, channels, settings.ns_intensity),
            #[cfg(feature = "noise-suppression")]
            "PureVox" => self.apply_purevox(data, channels, settings.ns_intensity),
            "Speexdsp" => self.apply_speex(data, channels, settings.ns_intensity),
            _ => {}
        }
    }

    fn apply_rnnoise(&mut self, data: &mut [f32], channels: usize, intensity: f32) {
        if data.is_empty() || channels == 0 {
            return;
        }
        if channels >= 2 {
            deinterleave_stereo(data, &mut self.scratch_left, &mut self.scratch_right);
            process_rnnoise_single_channel(
                &mut self.scratch_left,
                &mut self.ns_buffer_left,
                &mut self.denoiser_left,
                intensity,
            );
            process_rnnoise_single_channel(
                &mut self.scratch_right,
                &mut self.ns_buffer_right,
                &mut self.denoiser_right,
                intensity,
            );
            reinterleave_stereo(&self.scratch_left, &self.scratch_right, data);
        } else {
            process_rnnoise_single_channel(
                data,
                &mut self.ns_buffer_left,
                &mut self.denoiser_left,
                intensity,
            );
        }
    }

    #[cfg(feature = "noise-suppression")]
    fn apply_purevox(&mut self, data: &mut [f32], channels: usize, intensity: f32) {
        if self.purevox_left.is_none() && !self.purevox_load_failed {
            match PureVoxProcessor::new() {
                Ok(proc) => {
                    log::info!("[DSP] PureVox native model ready (L)");
                    self.purevox_left = Some(proc);
                }
                Err(e) => {
                    log::error!("[DSP] Failed to initialize PureVox model: {e}");
                    self.purevox_load_failed = true;
                    self.apply_rnnoise(data, channels, intensity);
                    return;
                }
            }
        }
        if channels >= 2 && self.purevox_right.is_none() && !self.purevox_load_failed {
            match PureVoxProcessor::new() {
                Ok(proc) => {
                    log::info!("[DSP] PureVox native model ready (R)");
                    self.purevox_right = Some(proc);
                }
                Err(e) => {
                    log::error!("[DSP] Failed to initialize PureVox model (R): {e}");
                }
            }
        }

        if channels >= 2 {
            deinterleave_stereo(data, &mut self.scratch_left, &mut self.scratch_right);
            Self::process_purevox_single_channel(&mut self.scratch_left, &mut self.purevox_left, intensity);
            Self::process_purevox_single_channel(&mut self.scratch_right, &mut self.purevox_right, intensity);
            reinterleave_stereo(&self.scratch_left, &self.scratch_right, data);
        } else {
            Self::process_purevox_single_channel(data, &mut self.purevox_left, intensity);
        }
    }

    #[cfg(feature = "noise-suppression")]
    fn process_purevox_single_channel(
        data: &mut [f32],
        purevox: &mut Option<PureVoxProcessor>,
        intensity: f32,
    ) {
        let Some(proc) = purevox else {
            return;
        };
        let mix = (intensity / 100.0).clamp(0.0, 1.0);
        let mut clean = [0.0f32; PUREVOX_HOP_LEN];
        for chunk in data.chunks_mut(PUREVOX_HOP_LEN) {
            let len = chunk.len();
            proc.process_into(chunk, &mut clean[..len]);
            for i in 0..len {
                chunk[i] = chunk[i] * (1.0 - mix) + clean[i] * mix;
            }
        }
    }

    fn apply_speex(&mut self, data: &mut [f32], channels: usize, intensity: f32) {
        if channels >= 2 && data.len() >= 2 {
            deinterleave_stereo(data, &mut self.scratch_left, &mut self.scratch_right);
            self.speex_ns.process(&mut self.scratch_left, intensity);
            self.speex_ns.process(&mut self.scratch_right, intensity);
            reinterleave_stereo(&self.scratch_left, &self.scratch_right, data);
        } else {
            self.speex_ns.process(data, intensity);
        }
    }

    // ── AGC & VAD ─────────────────────────────────────────────────────────

    fn apply_agc(&mut self, data: &mut [f32], target: f32, attack: f32, decay: f32) {
        let target_linear = target / 32767.0;
        let gate_threshold = 0.005_f32;

        for sample in data.iter_mut() {
            let abs_sample = sample.abs();
            if abs_sample > self.agc_envelope {
                self.agc_envelope += attack * (abs_sample - self.agc_envelope);
            } else {
                self.agc_envelope += decay * (abs_sample - self.agc_envelope);
            }
            if self.agc_envelope > gate_threshold {
                let desired_gain = (target_linear / self.agc_envelope).clamp(0.1, 5.0);
                self.agc_smoothed_gain += 0.005_f32 * (desired_gain - self.agc_smoothed_gain);
            } else {
                self.agc_smoothed_gain += 0.002_f32 * (1.0 - self.agc_smoothed_gain);
            }
            *sample *= self.agc_smoothed_gain;
        }
    }

    fn apply_vad(&mut self, data: &mut [f32], threshold_db: f32) {
        let rms = compute_rms(data);
        let rms_db = if rms > 1e-10 {
            20.0 * rms.log10()
        } else {
            -100.0
        };
        let target_fade = if rms_db >= threshold_db { 1.0 } else { 0.0 };
        let fade_speed = if target_fade > self.vad_fade { 0.1 } else { 0.02 };
        self.vad_fade = (self.vad_fade + fade_speed * (target_fade - self.vad_fade)).clamp(0.0, 1.0);
        for sample in data.iter_mut() {
            *sample *= self.vad_fade;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn plugin_hook_runs_when_chain_contains_plugin_node() {
        let settings = Arc::new(RwLock::new(AudioDspSettings {
            processing_chain: vec![
                "AEC".to_string(),
                PLUGIN_CHAIN_NODE.to_string(),
                "Amplifier".to_string(),
            ],
            ..Default::default()
        }));
        let mut processor = DspProcessor::new(settings);
        let calls = Arc::new(std::sync::Mutex::new(0usize));
        let calls_clone = calls.clone();
        processor.set_external_hook(Some(Box::new(
            move |node: &str, index: usize, data: &mut Vec<f32>, channels: usize, _queued_ms: f64| {
                assert_eq!(node, PLUGIN_CHAIN_NODE);
                assert_eq!(index, 0);
                assert_eq!(channels, 1);
                for sample in data.iter_mut() {
                    *sample += 0.5;
                }
                *calls_clone.lock().unwrap() += 1;
            },
        )));

        let mut data = vec![0.1f32; 960];
        processor.process(&mut data, 1, 10.0);
        assert_eq!(*calls.lock().unwrap(), 1);
        assert!(data.iter().any(|s| (*s - 0.6).abs() < 0.001));
    }

    #[test]
    fn plugin_hook_skipped_when_chain_has_no_plugin_node() {
        let settings = Arc::new(RwLock::new(AudioDspSettings::default()));
        let mut processor = DspProcessor::new(settings);
        let calls = Arc::new(std::sync::Mutex::new(0usize));
        let calls_clone = calls.clone();
        processor.set_external_hook(Some(Box::new(
            move |_node: &str, _index: usize, _data: &mut Vec<f32>, _ch: usize, _q: f64| {
                *calls_clone.lock().unwrap() += 1;
            },
        )));

        let mut data = vec![0.1f32; 960];
        processor.process(&mut data, 1, 10.0);
        assert_eq!(*calls.lock().unwrap(), 0);
    }

    #[test]
    fn per_plugin_nodes_invoke_hook_in_chain_order() {
        let settings = Arc::new(RwLock::new(AudioDspSettings {
            processing_chain: vec![
                "AEC".to_string(),
                plugin_chain_node("eq"),
                "Amplifier".to_string(),
                plugin_chain_node("comp"),
            ],
            ..Default::default()
        }));
        let mut processor = DspProcessor::new(settings);
        let seen = Arc::new(std::sync::Mutex::new(Vec::<String>::new()));
        let seen_clone = seen.clone();
        processor.set_external_hook(Some(Box::new(
            move |node: &str, _index: usize, _data: &mut Vec<f32>, _channels: usize, _queued_ms: f64| {
                seen_clone.lock().unwrap().push(node.to_string());
            },
        )));

        let mut data = vec![0.1f32; 960];
        processor.process(&mut data, 1, 10.0);
        assert_eq!(
            *seen.lock().unwrap(),
            vec![plugin_chain_node("eq"), plugin_chain_node("comp")]
        );
    }

    #[test]
    fn plugin_node_helpers_round_trip() {
        assert_eq!(plugin_chain_node("my.eq"), "Plugin:my.eq");
        assert_eq!(parse_plugin_chain_node("Plugin:my.eq"), Some("my.eq"));
        assert_eq!(parse_plugin_chain_node(PLUGIN_CHAIN_NODE), None);
        assert_eq!(parse_plugin_chain_node("Equalizer"), None);
        assert_eq!(parse_plugin_chain_node("Plugin:"), Some(""));
    }

    #[test]
    fn unsupported_noise_reduction_type_uses_default() {
        let mut settings = AudioDspSettings {
            ns_type: "RemovedAlgorithm".to_string(),
            ..Default::default()
        };
        settings.normalize();
        assert_eq!(settings.ns_type, AudioDspSettings::default().ns_type);
    }

    #[cfg(feature = "noise-suppression")]
    #[test]
    fn far_end_buffer_consumes_distinct_hops_in_order() {
        let mut buffer = FarEndBuffer::new();
        let samples: Vec<f32> = (0..AEC_HOP_LEN * 2 + 60).map(|s| s as f32).collect();
        buffer.feed(&samples);

        let mut first = [0.0f32; AEC_HOP_LEN];
        let mut second = [0.0f32; AEC_HOP_LEN];
        assert!(buffer.take_hop_into(&mut first));
        assert!(buffer.take_hop_into(&mut second));
        assert_eq!(first[0], 0.0);
        assert_eq!(first[AEC_HOP_LEN - 1], 479.0);
        assert_eq!(second[0], 480.0);
        assert_eq!(second[AEC_HOP_LEN - 1], 959.0);
        assert!(!buffer.take_hop_into(&mut first));

        buffer.clear();
        assert!(!buffer.take_hop_into(&mut first));
    }

    #[cfg(feature = "noise-suppression")]
    #[test]
    fn new_session_retries_aec_model_after_load_failure() {
        let settings = Arc::new(RwLock::new(AudioDspSettings::default()));
        let mut processor = DspProcessor::new(settings);
        processor.aec_session_failed = true;
        processor.aec_failure = Some(AecFailure::ModelLoadFailed);
        processor.far_end.feed(&[1.0; AEC_HOP_LEN]);

        processor.reset_aec_session();

        let mut hop = [0.0f32; AEC_HOP_LEN];
        assert!(!processor.aec_session_failed);
        assert_eq!(processor.aec_failure, None);
        assert!(!processor.far_end.take_hop_into(&mut hop));
    }

    #[cfg(feature = "noise-suppression")]
    #[test]
    fn inference_failure_is_latched_until_next_session() {
        let settings = Arc::new(RwLock::new(AudioDspSettings::default()));
        let mut processor = DspProcessor::new(settings);

        processor.fail_aec_inference();

        assert!(processor.aec.is_none());
        assert!(processor.aec_session_failed);
        assert_eq!(processor.take_aec_failure(), Some(AecFailure::InferenceFailed));
        assert_eq!(processor.take_aec_failure(), None);
        assert!(!processor.ensure_aec_loaded());

        processor.reset_aec_session();

        assert!(!processor.aec_session_failed);
        assert_eq!(processor.aec_failure, None);
    }

    #[cfg(feature = "noise-suppression")]
    #[test]
    fn invalid_aec_input_length_is_rejected_before_processing() {
        let settings = Arc::new(RwLock::new(AudioDspSettings::default()));
        let mut processor = DspProcessor::new(settings);
        let input = vec![0.0; AEC_HOP_LEN - 1];

        let error = processor.process_aec_mono(&input).unwrap_err();
        assert!(error.contains("invalid AEC input length"));
    }

    #[test]
    fn gain_vad_and_agc_behave_expectedly() {
        let mut processor = DspProcessor::new(Arc::new(RwLock::new(AudioDspSettings {
            gain: 20.0,
            ..Default::default()
        })));
        let mut data = vec![0.1; 480];
        processor.process(&mut data, 1, 80.0);
        assert!(data[0] > 0.9);

        let mut processor = DspProcessor::new(Arc::new(RwLock::new(AudioDspSettings {
            gain: -20.0,
            ..Default::default()
        })));
        let mut data = vec![0.5; 480];
        processor.process(&mut data, 1, 80.0);
        assert!(data[0] < 0.1);

        let mut processor = DspProcessor::new(Arc::new(RwLock::new(AudioDspSettings {
            vad_enabled: true,
            vad_threshold: -10.0,
            ..Default::default()
        })));
        let mut data = vec![0.001; 960];
        for _ in 0..20 {
            processor.process(&mut data, 1, 80.0);
        }
        assert!(data[data.len() - 1].abs() < 0.01);

        let mut processor = DspProcessor::new(Arc::new(RwLock::new(AudioDspSettings {
            agc_enabled: true,
            agc_target: 16000.0,
            agc_attack: 90.0,
            agc_decay: 10.0,
            ..Default::default()
        })));
        let mut data = vec![0.01; 4800];
        for _ in 0..10 {
            processor.process(&mut data, 1, 80.0);
        }
        assert!(data[data.len() - 1].abs() > 0.01);
    }

    #[test]
    fn aec_availability_downgrade_preserves_other_stages() {
        let mut settings = AudioDspSettings {
            aec_enabled: true,
            ns_enabled: true,
            gain: 6.0,
            ..Default::default()
        };

        assert!(!settings.apply_aec_availability(crate::aec::AecAvailability::ready()));
        assert!(settings.aec_enabled);

        assert!(settings.apply_aec_availability(crate::aec::AecAvailability::unsupported()));
        assert!(!settings.aec_enabled);
        assert!(settings.ns_enabled);
        assert_eq!(settings.gain, 6.0);
        assert!(!settings.apply_aec_availability(crate::aec::AecAvailability::unsupported()));
    }
}

#[cfg(all(test, feature = "noise-suppression"))]
mod native_tests {
    use super::*;

    struct Lcg(u64);
    impl Lcg {
        fn next_f32(&mut self) -> f32 {
            self.0 = self
                .0
                .wrapping_mul(6364136223846793005)
                .wrapping_add(1442695040888963407);
            ((self.0 >> 40) as f32 / (1u64 << 24) as f32) * 2.0 - 1.0
        }
    }

    #[test]
    fn purevox_suppresses_stationary_noise() {
        let mut proc = PureVoxProcessor::new().expect("PureVoxProcessor must build");
        let mut rng = Lcg(0x5eed_2026_0927_0001);
        let hop = PUREVOX_HOP_LEN;
        let mut out_tail = Vec::with_capacity(100 * hop);
        let mut in_tail = Vec::with_capacity(100 * hop);
        let mut out = [0.0f32; PUREVOX_HOP_LEN];
        for f in 0..200 {
            let frame: [f32; PUREVOX_HOP_LEN] = std::array::from_fn(|_| rng.next_f32() * 0.05);
            proc.process_into(&frame, &mut out);
            if f >= 100 {
                out_tail.extend_from_slice(&out);
                in_tail.extend_from_slice(&frame);
            }
        }
        let (r_out, r_in) = (compute_rms(&out_tail), compute_rms(&in_tail));
        assert!(out_tail.iter().all(|v| v.is_finite()));
        assert!(r_out < 0.8 * r_in, "stationary noise ratio {}", r_out / r_in);
    }

    #[test]
    fn aec_attenuates_noise_echo() {
        let mut proc = AecProcessor::new().expect("AecProcessor must build");
        let mut rng = Lcg(0x5eed_2026_0927_0003);
        let hop = AEC_HOP_LEN;
        let mut out_tail = Vec::with_capacity(50 * hop);
        let mut mic_tail = Vec::with_capacity(50 * hop);
        let mut out = [0.0f32; AEC_HOP_LEN];
        for f in 0..200 {
            let far: [f32; AEC_HOP_LEN] = std::array::from_fn(|_| rng.next_f32() * 0.3);
            let mic: [f32; AEC_HOP_LEN] = std::array::from_fn(|i| 0.7 * far[i]);
            proc.process_into(&mic, &far, &mut out).expect("aec frame must succeed");
            if f >= 150 {
                out_tail.extend_from_slice(&out);
                mic_tail.extend_from_slice(&mic);
            }
        }
        let (r_out, r_mic) = (compute_rms(&out_tail), compute_rms(&mic_tail));
        assert!(out_tail.iter().all(|v| v.is_finite()));
        assert!(r_out < 0.5 * r_mic, "aligned noise echo ratio {}", r_out / r_mic);
    }

    #[test]
    fn dsp_processor_chain_smoke() {
        let settings = AudioDspSettings {
            ns_enabled: true,
            ns_type: "PureVox".to_string(),
            ns_intensity: 100.0,
            aec_enabled: true,
            ..Default::default()
        };
        let mut dsp = DspProcessor::new(Arc::new(RwLock::new(settings)));

        let mut rng = Lcg(0x5eed_2026_0927_0002);
        let hop = AEC_HOP_LEN;
        for f in 0..60 {
            let far: Vec<f32> = (0..hop).map(|_| rng.next_f32() * 0.2).collect();
            dsp.set_far_end_audio(&far);
            let mut data: Vec<f32> = (0..hop)
                .map(|i| far[i] * 0.5 + rng.next_f32() * 0.03)
                .collect();
            let (raw, processed) = dsp.process(&mut data, 1, 200.0);
            assert!(raw.is_finite() && processed.is_finite(), "frame {f}");
            if !data.is_empty() {
                assert_eq!(data.len() % hop, 0, "frame {f}: ragged output");
                assert!(data.iter().all(|v| v.is_finite()), "frame {f}: NaN/inf");
            }
        }
        assert!(dsp.take_aec_failure().is_none());
    }
}
