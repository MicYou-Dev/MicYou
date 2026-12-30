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

//! 10-band Biquad Peaking Equalizer with dirty-checked coefficient updates.

use super::settings::EqualizerConfig;

const BAND_COUNT: usize = 10;
const SAMPLE_RATE: f64 = 48_000.0;
const FREQUENCIES: [f64; BAND_COUNT] = [
    31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];

#[derive(Clone, Copy)]
struct BiquadFilter {
    a0: f64,
    a1: f64,
    a2: f64,
    b1: f64,
    b2: f64,
    x1: f64,
    x2: f64,
    y1: f64,
    y2: f64,
}

impl BiquadFilter {
    const fn new() -> Self {
        Self {
            a0: 1.0,
            a1: 0.0,
            a2: 0.0,
            b1: 0.0,
            b2: 0.0,
            x1: 0.0,
            x2: 0.0,
            y1: 0.0,
            y2: 0.0,
        }
    }

    fn set_peaking_eq(&mut self, sample_rate: f64, center_freq: f64, q: f64, db_gain: f64) {
        let w0 = 2.0 * std::f64::consts::PI * center_freq / sample_rate;
        let (sin_w0, cos_w0) = w0.sin_cos();
        let alpha = sin_w0 / (2.0 * q);
        let a = 10.0_f64.powf(db_gain / 40.0);

        let b0_raw = 1.0 + alpha * a;
        let b1_raw = -2.0 * cos_w0;
        let b2_raw = 1.0 - alpha * a;
        let a0_raw = 1.0 + alpha / a;
        let a1_raw = -2.0 * cos_w0;
        let a2_raw = 1.0 - alpha / a;

        self.a0 = b0_raw / a0_raw;
        self.a1 = b1_raw / a0_raw;
        self.a2 = b2_raw / a0_raw;
        self.b1 = a1_raw / a0_raw;
        self.b2 = a2_raw / a0_raw;
    }

    #[inline]
    fn process(&mut self, x: f64) -> f64 {
        let y = self.a0 * x + self.a1 * self.x1 + self.a2 * self.x2
            - self.b1 * self.y1
            - self.b2 * self.y2;
        self.x2 = self.x1;
        self.x1 = x;
        self.y2 = self.y1;
        self.y1 = y;
        y
    }
}

pub(crate) struct EqualizerEffect {
    filters_ch1: [BiquadFilter; BAND_COUNT],
    filters_ch2: [BiquadFilter; BAND_COUNT],
    pre_amp_gain: f32,
    cached_pre_amp: f32,
    cached_gains: [f32; BAND_COUNT],
    initialized: bool,
    #[cfg(test)]
    pub(crate) recompute_count: usize,
}

impl EqualizerEffect {
    pub(crate) fn new() -> Self {
        let mut eq = Self {
            filters_ch1: [BiquadFilter::new(); BAND_COUNT],
            filters_ch2: [BiquadFilter::new(); BAND_COUNT],
            pre_amp_gain: 1.0,
            cached_pre_amp: 0.0,
            cached_gains: [0.0; BAND_COUNT],
            initialized: false,
            #[cfg(test)]
            recompute_count: 0,
        };
        eq.update_filters(&EqualizerConfig::default());
        eq
    }

    /// Recomputes biquad coefficients only when `pre_amp` or any band gain changed.
    pub(crate) fn update_filters(&mut self, config: &EqualizerConfig) {
        let mut gains = [0.0f32; BAND_COUNT];
        for (dst, src) in gains.iter_mut().zip(&config.gains) {
            *dst = *src;
        }
        if self.initialized
            && self.cached_pre_amp.to_bits() == config.pre_amp.to_bits()
            && self
                .cached_gains
                .iter()
                .zip(&gains)
                .all(|(a, b)| a.to_bits() == b.to_bits())
        {
            return;
        }

        self.cached_pre_amp = config.pre_amp;
        self.cached_gains = gains;
        self.initialized = true;
        self.pre_amp_gain = 10.0_f32.powf(config.pre_amp / 20.0);
        for (i, &freq) in FREQUENCIES.iter().enumerate() {
            let gain = gains[i] as f64;
            self.filters_ch1[i].set_peaking_eq(SAMPLE_RATE, freq, 1.0, gain);
            self.filters_ch2[i].set_peaking_eq(SAMPLE_RATE, freq, 1.0, gain);
        }
        #[cfg(test)]
        {
            self.recompute_count += 1;
        }
    }

    pub(crate) fn process(&mut self, data: &mut [f32], channels: usize) {
        if channels == 1 {
            for sample in data.iter_mut() {
                let mut s = (*sample * self.pre_amp_gain) as f64;
                for filter in &mut self.filters_ch1 {
                    s = filter.process(s);
                }
                *sample = s as f32;
            }
        } else if channels == 2 {
            for frame in data.as_chunks_mut::<2>().0 {
                let mut l = (frame[0] * self.pre_amp_gain) as f64;
                let mut r = (frame[1] * self.pre_amp_gain) as f64;
                for filter in &mut self.filters_ch1 {
                    l = filter.process(l);
                }
                for filter in &mut self.filters_ch2 {
                    r = filter.process(r);
                }
                frame[0] = l as f32;
                frame[1] = r as f32;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn equalizer_caches_coefficients_until_parameters_change() {
        let mut eq = EqualizerEffect::new();
        assert_eq!(eq.recompute_count, 1);

        let mut cfg = EqualizerConfig::default();
        eq.update_filters(&cfg);
        assert_eq!(eq.recompute_count, 1, "unchanged config must skip recompute");

        cfg.gains[3] = 6.0;
        eq.update_filters(&cfg);
        assert_eq!(eq.recompute_count, 2, "changed band must trigger recompute");

        eq.update_filters(&cfg);
        assert_eq!(eq.recompute_count, 2, "repeated update must remain cached");

        cfg.pre_amp = -3.0;
        eq.update_filters(&cfg);
        assert_eq!(eq.recompute_count, 3, "changed pre_amp must trigger recompute");
    }
}
