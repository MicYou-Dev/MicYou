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

//! Compiled native PureVox6 & AEC7 neural models (pure-Rust `micyou-infer` VM).

#![cfg(feature = "noise-suppression")]

use std::collections::VecDeque;
use std::sync::{Arc, OnceLock};

use micyou_infer::{Graph, Session};
use rustfft::num_complex::Complex;
use rustfft::{Fft, FftPlanner};

pub(crate) const AEC_WIN_LEN: usize = 960;
pub(crate) const AEC_HOP_LEN: usize = 480;
const AEC_NFFT: usize = 960;
const AEC_N_BINS: usize = AEC_NFFT / 2 + 1;

const PUREVOX_FRAME_SIZE: usize = 960;
pub(crate) const PUREVOX_HOP_LEN: usize = 480;
const PUREVOX_SPEC_SIZE: usize = PUREVOX_FRAME_SIZE / 2 + 1;

fn sqrt_hann_window(size: usize) -> Vec<f32> {
    (0..size)
        .map(|i| {
            let value =
                0.5 - 0.5 * (2.0 * std::f64::consts::PI * i as f64 / (size - 1) as f64).cos();
            value.sqrt() as f32
        })
        .collect()
}

fn overlap_add_gain(window: &[f32], hop_length: usize) -> f32 {
    let average = (0..hop_length)
        .map(|i| window[i] * window[i] + window[i + hop_length] * window[i + hop_length])
        .sum::<f32>()
        / hop_length as f32;
    if average > 0.001 {
        1.0 / average.sqrt()
    } else {
        1.0
    }
}

mod native_models {
    use super::{Graph, OnceLock};

    static PUREVOX6_BLOB: &[u8] = include_bytes!("../assets/purevox6.mcy");
    static AEC7_BLOB: &[u8] = include_bytes!("../assets/aec7.mcy");

    pub fn purevox_graph() -> &'static Graph {
        static GRAPH: OnceLock<Graph> = OnceLock::new();
        GRAPH.get_or_init(|| {
            Graph::parse(PUREVOX6_BLOB)
                .expect("embedded purevox6.mcy must parse (blob is CI-verified)")
        })
    }

    pub fn aec_graph() -> &'static Graph {
        static GRAPH: OnceLock<Graph> = OnceLock::new();
        GRAPH.get_or_init(|| {
            Graph::parse(AEC7_BLOB).expect("embedded aec7.mcy must parse (blob is CI-verified)")
        })
    }
}

// ─── PureVox6 native noise suppression ────────────────────────────────────

pub(crate) struct PureVoxProcessor {
    sess: Session<'static>,
    window: Vec<f32>,
    ola_gain: f32,
    previous: [f32; PUREVOX_HOP_LEN],
    ola_accumulator: [f32; PUREVOX_FRAME_SIZE],
    spec_flat: Vec<f32>,
    enc_c: Vec<f32>,
    dec_c: Vec<f32>,
    tfa_c: Vec<f32>,
    inter_c: Vec<f32>,
    fft_forward: Arc<dyn Fft<f32>>,
    fft_inverse: Arc<dyn Fft<f32>>,
    // Pre-allocated scratch buffers (zero heap allocation per audio frame).
    scratch_fft: [f32; PUREVOX_FRAME_SIZE],
    scratch_complex: Vec<Complex<f32>>,
}

impl PureVoxProcessor {
    pub(crate) fn new() -> Result<Self, Box<dyn std::error::Error>> {
        let graph = native_models::purevox_graph();
        if graph.num_inputs() != 5 || graph.num_outputs() != 5 {
            return Err(format!(
                "purevox6 model contract mismatch: {} in / {} out",
                graph.num_inputs(),
                graph.num_outputs()
            )
            .into());
        }
        let sess = Session::new(graph);
        let window = sqrt_hann_window(PUREVOX_FRAME_SIZE);
        let ola_gain = overlap_add_gain(&window, PUREVOX_HOP_LEN);

        let mut planner = FftPlanner::new();
        let fft_forward = planner.plan_fft_forward(PUREVOX_FRAME_SIZE);
        let fft_inverse = planner.plan_fft_inverse(PUREVOX_FRAME_SIZE);

        Ok(Self {
            sess,
            window,
            ola_gain,
            previous: [0.0; PUREVOX_HOP_LEN],
            ola_accumulator: [0.0; PUREVOX_FRAME_SIZE],
            spec_flat: vec![0.0f32; PUREVOX_SPEC_SIZE * 2],
            enc_c: vec![0.0f32; 7368],
            dec_c: vec![0.0f32; 1440],
            tfa_c: vec![0.0f32; 800],
            inter_c: vec![0.0f32; 4608],
            fft_forward,
            fft_inverse,
            scratch_fft: [0.0; PUREVOX_FRAME_SIZE],
            scratch_complex: vec![Complex::default(); PUREVOX_FRAME_SIZE],
        })
    }

    /// Process one 480-sample hop into `out` without allocating.
    pub(crate) fn process_into(&mut self, input: &[f32], out: &mut [f32]) {
        if input.len() != PUREVOX_HOP_LEN || out.len() != PUREVOX_HOP_LEN {
            out.copy_from_slice(input);
            return;
        }

        self.scratch_fft[..PUREVOX_HOP_LEN].copy_from_slice(&self.previous);
        self.scratch_fft[PUREVOX_HOP_LEN..].copy_from_slice(input);
        self.previous.copy_from_slice(input);

        for ((c, &sample), &win) in self
            .scratch_complex
            .iter_mut()
            .zip(&self.scratch_fft)
            .zip(&self.window)
        {
            *c = Complex::new(sample * win, 0.0);
        }
        self.fft_forward.process(&mut self.scratch_complex);

        for i in 0..PUREVOX_SPEC_SIZE {
            self.spec_flat[i * 2] = self.scratch_complex[i].re;
            self.spec_flat[i * 2 + 1] = self.scratch_complex[i].im;
        }

        let inputs: [&[f32]; 5] = [
            &self.spec_flat,
            &self.enc_c,
            &self.dec_c,
            &self.tfa_c,
            &self.inter_c,
        ];
        if let Err(e) = self.sess.run(&inputs) {
            log::error!("PureVox inference failed: {e}");
            out.copy_from_slice(input);
            return;
        }

        match self.sess.output(0) {
            Ok(enh) => {
                for i in 0..PUREVOX_SPEC_SIZE {
                    self.scratch_complex[i] = Complex::new(enh[i * 2], enh[i * 2 + 1]);
                }
            }
            Err(e) => {
                log::error!("PureVox output read failed: {e}");
                out.copy_from_slice(input);
                return;
            }
        }
        for (i, cache) in [
            &mut self.enc_c,
            &mut self.dec_c,
            &mut self.tfa_c,
            &mut self.inter_c,
        ]
        .iter_mut()
        .enumerate()
        {
            if let Err(e) = self.sess.copy_output(i + 1, cache) {
                log::error!("PureVox cache readback failed: {e}");
            }
        }
        for i in PUREVOX_SPEC_SIZE..PUREVOX_FRAME_SIZE {
            self.scratch_complex[i] = self.scratch_complex[PUREVOX_FRAME_SIZE - i].conj();
        }

        self.fft_inverse.process(&mut self.scratch_complex);
        let scale = 1.0 / PUREVOX_FRAME_SIZE as f32;
        for ((acc, complex), &win) in self
            .ola_accumulator
            .iter_mut()
            .zip(&self.scratch_complex)
            .zip(&self.window)
        {
            *acc += complex.re * scale * win;
        }

        for (dst, &acc) in out.iter_mut().zip(&self.ola_accumulator[..PUREVOX_HOP_LEN]) {
            *dst = acc * self.ola_gain;
        }

        self.ola_accumulator
            .copy_within(PUREVOX_HOP_LEN..PUREVOX_FRAME_SIZE, 0);
        self.ola_accumulator[PUREVOX_FRAME_SIZE - PUREVOX_HOP_LEN..].fill(0.0);
    }
}

// ─── AEC7 native acoustic echo cancellation ──────────────────────────────

/// AEC7 cache state configuration, in compiled-model graph order.
const AEC_CACHE_CONFIGS: &[(&str, &[usize], usize)] = &[
    ("res_enc_conv", &[1, 135680], 1),
    ("res_enc_tfa", &[1, 248], 2),
    ("mic_enc_conv", &[1, 135680], 3),
    ("mic_enc_tfa", &[1, 248], 4),
    // output[5] = deep_enc_conv_o -> skipped
    ("deep_enc_tfa", &[1, 336], 6),
    ("dec_conv", &[1, 13440], 7),
    ("dec_tfa", &[1, 496], 8),
    ("inter", &[1, 7680], 9),
    ("res_prev1", &[1, 1, 1, 320], 10),
    ("res_prev2", &[1, 1, 1, 320], 11),
    ("mic_prev1", &[1, 1, 1, 320], 12),
    ("mic_prev2", &[1, 1, 1, 320], 13),
];

pub(crate) struct AecProcessor {
    sess: Session<'static>,
    mic_frame: Vec<f32>,
    far_frame: Vec<f32>,
    caches: [Vec<f32>; 12],
    window: Vec<f32>,
    window_sum: [f32; AEC_WIN_LEN],
    mic_previous: [f32; AEC_HOP_LEN],
    far_previous: [f32; AEC_HOP_LEN],
    ola_accumulator: [f32; AEC_WIN_LEN],
    fft_forward: Arc<dyn Fft<f32>>,
    fft_inverse: Arc<dyn Fft<f32>>,
    scratch_mic_frame: [f32; AEC_WIN_LEN],
    scratch_far_frame: [f32; AEC_WIN_LEN],
    scratch_time_frame: [f32; AEC_WIN_LEN],
    scratch_complex: Vec<Complex<f32>>,
}

impl AecProcessor {
    pub(crate) fn new() -> Result<Self, Box<dyn std::error::Error>> {
        let graph = native_models::aec_graph();
        if graph.num_inputs() != 14 || graph.num_outputs() != 14 {
            return Err(format!(
                "aec7 model contract mismatch: {} in / {} out",
                graph.num_inputs(),
                graph.num_outputs()
            )
            .into());
        }
        let sess = Session::new(graph);
        let window = sqrt_hann_window(AEC_WIN_LEN);

        let mut planner = FftPlanner::new();
        let fft_forward = planner.plan_fft_forward(AEC_NFFT);
        let fft_inverse = planner.plan_fft_inverse(AEC_NFFT);

        let caches: [Vec<f32>; 12] = std::array::from_fn(|idx| {
            let (_, shape, _) = AEC_CACHE_CONFIGS[idx];
            vec![0.0f32; shape.iter().product()]
        });

        Ok(Self {
            sess,
            mic_frame: vec![0.0f32; 2 * AEC_N_BINS],
            far_frame: vec![0.0f32; 2 * AEC_N_BINS],
            caches,
            window,
            window_sum: [0.0; AEC_WIN_LEN],
            mic_previous: [0.0; AEC_HOP_LEN],
            far_previous: [0.0; AEC_HOP_LEN],
            ola_accumulator: [0.0; AEC_WIN_LEN],
            fft_forward,
            fft_inverse,
            scratch_mic_frame: [0.0; AEC_WIN_LEN],
            scratch_far_frame: [0.0; AEC_WIN_LEN],
            scratch_time_frame: [0.0; AEC_WIN_LEN],
            scratch_complex: vec![Complex::default(); AEC_NFFT],
        })
    }

    pub(crate) fn reset(&mut self) {
        for tensor in &mut self.caches {
            tensor.fill(0.0);
        }
        self.window_sum.fill(0.0);
        self.mic_previous.fill(0.0);
        self.far_previous.fill(0.0);
        self.ola_accumulator.fill(0.0);
    }

    /// Process one 480-sample hop of mic and far-end audio into `out` without allocating.
    pub(crate) fn process_into(
        &mut self,
        mic_chunk: &[f32],
        far_chunk: &[f32],
        out: &mut [f32; AEC_HOP_LEN],
    ) -> Result<(), String> {
        if mic_chunk.len() != AEC_HOP_LEN || far_chunk.len() != AEC_HOP_LEN {
            return Err(format!(
                "invalid AEC frame lengths: mic={}, far={}, expected={AEC_HOP_LEN}",
                mic_chunk.len(),
                far_chunk.len()
            ));
        }

        self.scratch_mic_frame[..AEC_HOP_LEN].copy_from_slice(&self.mic_previous);
        self.scratch_mic_frame[AEC_HOP_LEN..].copy_from_slice(mic_chunk);
        self.mic_previous.copy_from_slice(mic_chunk);

        self.scratch_far_frame[..AEC_HOP_LEN].copy_from_slice(&self.far_previous);
        self.scratch_far_frame[AEC_HOP_LEN..].copy_from_slice(far_chunk);
        self.far_previous.copy_from_slice(far_chunk);

        forward_stft_free(
            &self.scratch_mic_frame,
            &mut self.mic_frame,
            &mut self.scratch_complex,
            &self.window,
            &self.fft_forward,
        );
        forward_stft_free(
            &self.scratch_far_frame,
            &mut self.far_frame,
            &mut self.scratch_complex,
            &self.window,
            &self.fft_forward,
        );

        let inputs: [&[f32]; 14] = [
            &self.mic_frame,
            &self.far_frame,
            &self.caches[0],
            &self.caches[1],
            &self.caches[2],
            &self.caches[3],
            &self.caches[4],
            &self.caches[5],
            &self.caches[6],
            &self.caches[7],
            &self.caches[8],
            &self.caches[9],
            &self.caches[10],
            &self.caches[11],
        ];
        self.sess.run(&inputs).map_err(|e| e.to_string())?;

        {
            let enhanced = self.sess.output(0).map_err(|e| e.to_string())?;
            let complex_buf = &mut self.scratch_complex;
            for bin in 0..AEC_NFFT {
                if bin < AEC_N_BINS {
                    complex_buf[bin] = Complex::new(enhanced[bin], enhanced[AEC_N_BINS + bin]);
                } else {
                    let mirror = AEC_NFFT - bin;
                    complex_buf[bin] =
                        Complex::new(enhanced[mirror], -enhanced[AEC_N_BINS + mirror]);
                }
            }
            self.fft_inverse.process(complex_buf);
            let scale = 1.0 / AEC_NFFT as f32;
            for ((sample, complex), &win) in self
                .scratch_time_frame
                .iter_mut()
                .zip(complex_buf.iter())
                .zip(&self.window)
            {
                *sample = complex.re * scale * win;
            }
        }

        for (cache, &(_, _, output_idx)) in self.caches.iter_mut().zip(AEC_CACHE_CONFIGS.iter()) {
            self.sess
                .copy_output(output_idx, cache)
                .map_err(|e| e.to_string())?;
        }

        for i in 0..AEC_WIN_LEN {
            self.ola_accumulator[i] += self.scratch_time_frame[i];
            self.window_sum[i] += self.window[i] * self.window[i];
        }

        for ((sample, &norm), &acc) in out
            .iter_mut()
            .zip(&self.window_sum[..AEC_HOP_LEN])
            .zip(&self.ola_accumulator[..AEC_HOP_LEN])
        {
            *sample = if norm > 1e-6 { acc / norm } else { acc };
        }

        self.ola_accumulator
            .copy_within(AEC_HOP_LEN..AEC_WIN_LEN, 0);
        self.window_sum.copy_within(AEC_HOP_LEN..AEC_WIN_LEN, 0);
        self.ola_accumulator[AEC_WIN_LEN - AEC_HOP_LEN..].fill(0.0);
        self.window_sum[AEC_WIN_LEN - AEC_HOP_LEN..].fill(0.0);

        Ok(())
    }
}

/// FIFO for far-end audio fed to AEC.
pub(crate) struct FarEndBuffer {
    buffer: VecDeque<f32>,
}

impl FarEndBuffer {
    pub(crate) fn new() -> Self {
        Self {
            buffer: VecDeque::with_capacity(AEC_HOP_LEN * 4),
        }
    }

    pub(crate) fn feed(&mut self, data: &[f32]) {
        const MAX_REFERENCE_SAMPLES: usize = 48_000 * 2;

        if data.len() >= MAX_REFERENCE_SAMPLES {
            self.buffer.clear();
            self.buffer
                .extend(data[data.len() - MAX_REFERENCE_SAMPLES..].iter().copied());
            return;
        }

        let overflow = self
            .buffer
            .len()
            .saturating_add(data.len())
            .saturating_sub(MAX_REFERENCE_SAMPLES);
        if overflow > 0 {
            self.buffer.drain(..overflow);
        }
        self.buffer.extend(data.iter().copied());
    }

    pub(crate) fn take_hop_into(&mut self, out: &mut [f32; AEC_HOP_LEN]) -> bool {
        if self.buffer.len() < AEC_HOP_LEN {
            return false;
        }
        for (dst, src) in out.iter_mut().zip(self.buffer.drain(..AEC_HOP_LEN)) {
            *dst = src;
        }
        true
    }

    pub(crate) fn clear(&mut self) {
        self.buffer.clear();
    }
}

fn forward_stft_free(
    windowed_frame: &[f32],
    out: &mut [f32],
    complex_buf: &mut [Complex<f32>],
    window: &[f32],
    fft_forward: &Arc<dyn Fft<f32>>,
) {
    for i in 0..AEC_WIN_LEN {
        complex_buf[i] = Complex::new(windowed_frame[i] * window[i], 0.0);
    }
    fft_forward.process(complex_buf);

    for bin in 0..AEC_N_BINS {
        out[bin] = complex_buf[bin].re;
        out[AEC_N_BINS + bin] = complex_buf[bin].im;
    }
}
