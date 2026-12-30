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

//! Non-neural noise reduction (RNNoise, Speex-style spectral subtraction) and dereverb.

use nnnoiseless::DenoiseState;
use rustfft::num_complex::Complex;
use rustfft::{Fft, FftPlanner};
use std::sync::Arc;

pub(crate) const RNNOISE_FRAME_SIZE: usize = 480;
const DEREVERB_DELAY: usize = 480;

/// Spectral-subtraction noise suppressor with pre-allocated FFT scratch buffer.
pub(crate) struct SpeexStyleNS {
    frame_size: usize,
    noise_estimate: Vec<f32>,
    adaptation_rate: f32,
    fft_forward: Arc<dyn Fft<f32>>,
    fft_inverse: Arc<dyn Fft<f32>>,
    scratch_complex: Vec<Complex<f32>>,
}

impl SpeexStyleNS {
    pub(crate) fn new() -> Self {
        let frame_size = RNNOISE_FRAME_SIZE;
        let mut planner = FftPlanner::new();
        let fft_forward = planner.plan_fft_forward(frame_size);
        let fft_inverse = planner.plan_fft_inverse(frame_size);
        Self {
            frame_size,
            noise_estimate: vec![0.0; frame_size / 2 + 1],
            adaptation_rate: 0.02,
            fft_forward,
            fft_inverse,
            scratch_complex: vec![Complex::default(); frame_size],
        }
    }

    pub(crate) fn process(&mut self, data: &mut [f32], intensity: f32) {
        let len = data.len();
        if len < self.frame_size {
            return;
        }

        let num_frames = len / self.frame_size;
        let mix = (intensity / 100.0).clamp(0.0, 1.0);
        let spec_size = self.frame_size / 2 + 1;
        let scale = 1.0 / self.frame_size as f32;

        for frame_idx in 0..num_frames {
            let offset = frame_idx * self.frame_size;
            for (c, &s) in self
                .scratch_complex
                .iter_mut()
                .zip(&data[offset..offset + self.frame_size])
            {
                *c = Complex::new(s, 0.0);
            }

            self.fft_forward.process(&mut self.scratch_complex);

            for (bin, noise_estimate) in self
                .scratch_complex
                .iter()
                .zip(self.noise_estimate.iter_mut())
                .take(spec_size)
            {
                let mag = bin.norm();
                *noise_estimate =
                    *noise_estimate * (1.0 - self.adaptation_rate) + mag * self.adaptation_rate;
            }

            for i in 0..spec_size {
                let mag = self.scratch_complex[i].norm();
                let phase = self.scratch_complex[i].arg();
                let noise = self.noise_estimate[i] * mix * 2.0;
                let clean_mag = (mag - noise).max(mag * 0.05);
                self.scratch_complex[i] = Complex::from_polar(clean_mag, phase);
                if i > 0 && i < self.frame_size - i {
                    self.scratch_complex[self.frame_size - i] = self.scratch_complex[i].conj();
                }
            }

            self.fft_inverse.process(&mut self.scratch_complex);

            for i in 0..self.frame_size {
                data[offset + i] = self.scratch_complex[i].re * scale;
            }
        }
    }
}

/// Process a single channel through RNNoise using stack-allocated 480-sample frames.
pub(crate) fn process_rnnoise_single_channel(
    data: &mut [f32],
    ns_buffer: &mut Vec<f32>,
    denoiser: &mut DenoiseState<'static>,
    intensity: f32,
) {
    let mix = (intensity / 100.0).clamp(0.0, 1.0);
    let input_len = data.len();
    ns_buffer.extend_from_slice(data);

    let mut write_idx = 0;
    let mut input_frame = [0.0f32; RNNOISE_FRAME_SIZE];
    let mut output_frame = [0.0f32; RNNOISE_FRAME_SIZE];

    while ns_buffer.len() >= RNNOISE_FRAME_SIZE {
        for (i, &s) in ns_buffer[..RNNOISE_FRAME_SIZE].iter().enumerate() {
            input_frame[i] = s * 32767.0;
        }
        let _vad_prob = denoiser.process_frame(&mut output_frame, &input_frame);

        let limit = (input_len - write_idx).min(RNNOISE_FRAME_SIZE);
        for i in 0..limit {
            let clean = output_frame[i] / 32767.0;
            let original = ns_buffer[i];
            data[write_idx + i] = original * (1.0 - mix) + clean * mix;
        }
        write_idx += limit;
        ns_buffer.drain(..RNNOISE_FRAME_SIZE);
    }

    for sample in ns_buffer.drain(..) {
        if write_idx < input_len {
            data[write_idx] = sample;
            write_idx += 1;
        }
    }
    if write_idx < input_len {
        data[write_idx..].fill(0.0);
    }
}

/// Fixed-delay comb filter dereverb (zero heap allocations).
pub(crate) struct DereverbState {
    left: [f32; DEREVERB_DELAY],
    right: [f32; DEREVERB_DELAY],
    index: usize,
}

impl DereverbState {
    pub(crate) fn new() -> Self {
        Self {
            left: [0.0; DEREVERB_DELAY],
            right: [0.0; DEREVERB_DELAY],
            index: 0,
        }
    }

    pub(crate) fn process(&mut self, data: &mut [f32], channels: usize, level: f32) {
        let mix = (level / 100.0).clamp(0.0, 1.0);
        if mix <= 0.0 || channels == 0 {
            return;
        }

        if channels == 1 {
            for sample in data.iter_mut() {
                let delayed = self.left[self.index];
                self.left[self.index] = *sample;
                *sample = (*sample - delayed * mix).clamp(-1.0, 1.0);
                self.index = (self.index + 1) % DEREVERB_DELAY;
            }
        } else {
            for frame in data.as_chunks_mut::<2>().0 {
                let delayed_l = self.left[self.index];
                let delayed_r = self.right[self.index];
                self.left[self.index] = frame[0];
                self.right[self.index] = frame[1];
                frame[0] = (frame[0] - delayed_l * mix).clamp(-1.0, 1.0);
                frame[1] = (frame[1] - delayed_r * mix).clamp(-1.0, 1.0);
                self.index = (self.index + 1) % DEREVERB_DELAY;
            }
        }
    }
}
