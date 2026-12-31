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

//! Buffer timing management, AGC, VAD, spectrum analysis, stereo helpers and RMS.

use std::sync::OnceLock;

/// Manages playback timing via single-frame duplication/dropping at buffer extremes.
pub(crate) struct BufferLevelManager {
    underrun_count: u32,
    overrun_count: u32,
}

impl BufferLevelManager {
    pub(crate) fn new() -> Self {
        Self {
            underrun_count: 0,
            overrun_count: 0,
        }
    }

    pub(crate) fn process(
        &mut self,
        input: &[f32],
        channels: usize,
        queued_ms: f64,
        output: &mut Vec<f32>,
    ) {
        output.clear();
        if channels == 0 || input.is_empty() {
            output.extend_from_slice(input);
            return;
        }

        let frames = input.len() / channels;

        if queued_ms < 15.0 {
            self.underrun_count += 1;
            self.overrun_count = 0;
            if frames >= 1 && self.underrun_count <= 3 {
                output.reserve(input.len() + channels);
                output.extend_from_slice(input);
                let last_frame_start = (frames - 1) * channels;
                output.extend_from_slice(&input[last_frame_start..last_frame_start + channels]);
                return;
            }
            output.extend_from_slice(input);
            return;
        }

        if queued_ms > 300.0 {
            self.overrun_count += 1;
            self.underrun_count = 0;
            if frames > 2 && self.overrun_count <= 3 {
                output.extend_from_slice(&input[channels..]);
                return;
            }
            output.extend_from_slice(input);
            return;
        }

        self.underrun_count = 0;
        self.overrun_count = 0;
        output.extend_from_slice(input);
    }
}

/// Deinterleave stereo samples into reusable `left` and `right` scratch buffers.
pub(crate) fn deinterleave_stereo(data: &[f32], left: &mut Vec<f32>, right: &mut Vec<f32>) {
    let frames = data.len() / 2;
    left.clear();
    right.clear();
    left.reserve(frames);
    right.reserve(frames);
    for frame in data.as_chunks::<2>().0 {
        left.push(frame[0]);
        right.push(frame[1]);
    }
}

/// Re-interleave `left` and `right` channels back into `data` in place.
pub(crate) fn reinterleave_stereo(left: &[f32], right: &[f32], data: &mut [f32]) {
    for ((frame, &l), &r) in data.as_chunks_mut::<2>().0.iter_mut().zip(left).zip(right) {
        frame[0] = l;
        frame[1] = r;
    }
}

/// Root-mean-square level of a sample block.
pub fn compute_rms(data: &[f32]) -> f32 {
    if data.is_empty() {
        return 0.0;
    }
    let sum: f32 = data.iter().map(|s| s * s).sum();
    (sum / data.len() as f32).sqrt()
}

/// Soft clip with Hermite smoothstep knee over `[0.95, 2.0]`.
#[inline]
pub(crate) fn soft_clip(sample: f32) -> f32 {
    let a = sample.abs();
    if a <= 0.95 {
        sample
    } else if a <= 2.0 {
        let sign = sample.signum();
        let t = (a - 0.95) / 1.05;
        let s = t * t * (3.0 - 2.0 * t);
        sign * (0.95 + 0.05 * s)
    } else {
        sample.signum()
    }
}

/// Compute 64-band logarithmic energy spectrum snapshot.
pub(crate) fn update_spectrum(data: &[f32], target: &mut Vec<f32>) {
    const BANDS: usize = 64;
    if target.len() != BANDS {
        target.resize(BANDS, 0.0);
    }
    if data.is_empty() {
        target.fill(0.0);
        return;
    }

    static BAND_LIMITS: OnceLock<[f32; BANDS + 1]> = OnceLock::new();
    let limits = BAND_LIMITS.get_or_init(|| {
        let mut array = [0.0; BANDS + 1];
        for (i, limit) in array.iter_mut().enumerate() {
            *limit = (i as f32 / BANDS as f32).powf(1.5);
        }
        array
    });

    for (band_idx, band_val) in target.iter_mut().enumerate() {
        let start = (limits[band_idx] * data.len() as f32) as usize;
        let end = ((limits[band_idx + 1] * data.len() as f32) as usize).min(data.len());
        if start >= end {
            *band_val *= 0.85;
            continue;
        }
        let rms = compute_rms(&data[start..end]);
        let db = if rms > 1e-10 {
            20.0 * rms.log10()
        } else {
            -100.0
        };
        let normalized = ((db + 60.0) / 60.0).clamp(0.0, 1.0);
        if normalized > *band_val {
            *band_val = normalized;
        } else {
            *band_val = *band_val * 0.85 + normalized * 0.15;
        }
    }
}
