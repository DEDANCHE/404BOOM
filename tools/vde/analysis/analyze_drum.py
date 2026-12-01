#!/usr/bin/env python3
"""
VintageDrumEngine — Offline Acoustic & Spectral Drum Analyzer.

Analyzes legally obtained hardware reference recordings OR synthesized WAV renders
and exports ONLY compact, interpretable acoustic/physical/electronic metrics (JSON).
Strictly prohibits storing raw waveforms, PCM tables, or full spectrograms.

Capabilities:
  - Multi-resolution FFT & STFT (256 / 512 / 1024 / 2048 / 4096+)
  - Transient onset & 10-90% attack-time / active crest-factor detection
  - Top modal / inharmonic frequency, amplitude, phase & per-mode T60 extraction
  - Amplitude envelope & T20/T60 decay measurement
  - Initial pitch F0 & pitch-drop trajectory tracking
  - Tonal vs noisy separation (spectral flatness & harmonic-to-noise indicator)
  - 4-band noise energy & decay analysis
  - Digital vs analog character indicators (rolloff, high-band imaging, noise floor)
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

import numpy as np
from scipy.io import wavfile
from scipy.signal import find_peaks, hilbert, stft

EPS = 1e-12


def load_mono_wav(path: Path) -> tuple[int, np.ndarray]:
    """Load mono/stereo WAV (PCM8/16/24/32 or float32/64), remove DC, return [-1, 1] float64."""
    sr, data = wavfile.read(str(path))
    if data.dtype == np.uint8:
        x = (data.astype(np.float64) - 128.0) / 128.0
    elif data.dtype == np.int16:
        x = data.astype(np.float64) / 32768.0
    elif data.dtype == np.int32:
        max_abs = float(np.max(np.abs(data))) if data.size > 0 else 1.0
        scale = 2147483648.0 if max_abs > 8388608.0 else 8388608.0
        x = data.astype(np.float64) / scale
    elif np.issubdtype(data.dtype, np.floating):
        x = data.astype(np.float64)
    else:
        raise ValueError(f"Unsupported WAV dtype {data.dtype} in {path}")

    if x.ndim > 1:
        x = x.mean(axis=1)
    x = np.nan_to_num(x, nan=0.0, posinf=0.0, neginf=0.0)
    if x.size > 0:
        x = x - float(np.mean(x))
    return int(sr), x


def trim_to_onset(x: np.ndarray, sr: int, threshold_db: float = -42.0) -> tuple[np.ndarray, int]:
    peak = float(np.max(np.abs(x))) if x.size else 0.0
    if peak < 1e-9:
        return x, 0
    thresh = peak * (10.0 ** (threshold_db / 20.0))
    idx = int(np.argmax(np.abs(x) >= thresh))
    pre = max(0, idx - int(0.001 * sr))
    return x[pre:], pre


def extract_envelope_and_transients(x: np.ndarray, sr: int) -> dict[str, float]:
    if x.size == 0:
        return {
            "duration_ms": 0.0,
            "peak_dbfs": -120.0,
            "rms_active_dbfs": -120.0,
            "crest_factor_db": 0.0,
            "attack_10_90_ms": 0.0,
            "t60_decay_ms": 0.0,
        }

    peak = float(np.max(np.abs(x))) + EPS
    active_mask = np.abs(x) >= peak * 0.01
    rms_active = float(np.sqrt(np.mean(x[active_mask] ** 2))) + EPS if np.any(active_mask) else peak
    crest_db = float(20.0 * np.log10(peak / rms_active))

    analytic = np.abs(hilbert(x))
    # Smooth envelope (~1.5 ms)
    win = max(5, int(0.0015 * sr))
    kernel = np.ones(win) / float(win)
    env = np.convolve(analytic, kernel, mode="same")
    env_peak_idx = int(np.argmax(env))
    env_peak = float(env[env_peak_idx]) + EPS

    # 10% -> 90% attack rise time
    pre_env = env[: env_peak_idx + 1]
    idx10 = int(np.argmax(pre_env >= 0.10 * env_peak)) if pre_env.size else 0
    idx90 = int(np.argmax(pre_env >= 0.90 * env_peak)) if pre_env.size else 0
    attack_ms = max(0.05, float(idx90 - idx10) * 1000.0 / sr)

    # T20 & extrapolated T60 from post-peak envelope
    tail = env[env_peak_idx:]
    tail_db = 20.0 * np.log10(np.maximum(tail, 1e-9) / env_peak)
    t_sec = np.arange(tail.size, dtype=np.float64) / sr
    idx_m5 = int(np.argmax(tail_db <= -5.0)) if np.any(tail_db <= -5.0) else 0
    idx_m25 = int(np.argmax(tail_db <= -25.0)) if np.any(tail_db <= -25.0) else tail.size - 1
    idx_m60 = int(np.argmax(tail_db <= -60.0)) if np.any(tail_db <= -60.0) else tail.size - 1

    if idx_m25 > idx_m5 + 4:
        t20_sec = float(t_sec[idx_m25] - t_sec[idx_m5])
        t60_est_ms = float(t20_sec * 3.0 * 1000.0)
    else:
        t60_est_ms = float(t_sec[idx_m60] * 1000.0)

    return {
        "duration_ms": round(float(x.size) * 1000.0 / sr, 2),
        "peak_dbfs": round(float(20.0 * np.log10(peak)), 2),
        "rms_active_dbfs": round(float(20.0 * np.log10(rms_active)), 2),
        "crest_factor_db": round(crest_db, 2),
        "attack_10_90_ms": round(attack_ms, 3),
        "t60_decay_ms": round(max(5.0, t60_est_ms), 2),
    }


def extract_modes(x: np.ndarray, sr: int, max_modes: int = 8) -> dict[str, Any]:
    if x.size < 32 or float(np.max(np.abs(x))) < 1e-9:
        return {"base_freq_hz": 0.0, "modes": []}

    n_fft = min(16384, max(2048, 1 << int(np.ceil(np.log2(max(2048, x.size))))))
    seg = x[: min(x.size, n_fft)]
    win = np.hanning(seg.size)
    spec = np.fft.rfft(seg * win, n=n_fft)
    mag = np.abs(spec) + EPS
    mag_db = 20.0 * np.log10(mag / float(np.max(mag)))
    freqs = np.fft.rfftfreq(n_fft, d=1.0 / sr)
    phases = np.angle(spec)

    min_bin_dist = max(2, int(25.0 * n_fft / sr))
    peaks, _ = find_peaks(mag_db, height=-34.0, prominence=4.0, distance=min_bin_dist)
    valid_peaks = [p for p in peaks if 28.0 <= freqs[p] <= min(16000.0, sr * 0.45)]
    valid_peaks.sort(key=lambda p: mag[p], reverse=True)
    selected = sorted(valid_peaks[:max_modes], key=lambda p: freqs[p])

    if not selected:
        f0 = float(freqs[int(np.argmax(mag[1:])) + 1])
        return {"base_freq_hz": round(f0, 2), "modes": []}

    # Estimate per-mode decay via STFT tracking (safe for short signals)
    nperseg = min(1024, max(32, min(x.size, max(256, x.size // 6))))
    noverlap = min(nperseg - 1, (nperseg * 3) // 4)
    f_stft, t_stft, Zxx = stft(x, fs=sr, nperseg=nperseg, noverlap=noverlap)
    S_db = 20.0 * np.log10(np.abs(Zxx) + 1e-10)

    base_hz = float(freqs[selected[0]])
    top_amp = float(max(mag[p] for p in selected)) + EPS
    modes = []
    for p in selected:
        f_hz = float(freqs[p])
        amp = float(mag[p] / top_amp)
        stft_bin = int(np.argmin(np.abs(f_stft - f_hz)))
        track = S_db[stft_bin]
        pk_t = int(np.argmax(track))
        drop = track[pk_t:] - track[pk_t]
        t_rel = t_stft[pk_t:] - t_stft[pk_t]
        below = np.where(drop <= -20.0)[0]
        if below.size > 0 and below[0] > 0:
            t60_ms = float(t_rel[below[0]] * 3.0 * 1000.0)
        else:
            t60_ms = float(max(20.0, (x.size / sr) * 1000.0))
        modes.append({
            "freq_hz": round(f_hz, 2),
            "ratio": round(f_hz / max(18.0, base_hz), 4),
            "amplitude": round(amp, 4),
            "phase_rad": round(float(phases[p]), 4),
            "t60_ms": round(max(8.0, min(8000.0, t60_ms)), 1),
        })

    return {"base_freq_hz": round(base_hz, 2), "modes": modes}


def track_pitch_trajectory(x: np.ndarray, sr: int) -> dict[str, float]:
    """Tracks early attack F0 vs settled body F0 to measure beater/membrane pitch drop."""
    def dominant_low_f0(seg: np.ndarray) -> float:
        if seg.size < 64:
            return 0.0
        n_fft = 4096
        w = np.hanning(seg.size)
        spec = np.abs(np.fft.rfft(seg * w, n=n_fft))
        freqs = np.fft.rfftfreq(n_fft, d=1.0 / sr)
        mask = (freqs >= 30.0) & (freqs <= 1200.0)
        sub = spec[mask]
        if sub.size == 0 or float(np.max(sub)) < 1e-9:
            return 0.0
        return float(freqs[mask][int(np.argmax(sub))])

    early = x[: min(x.size, int(0.014 * sr))]
    mid_start = min(x.size, int(0.025 * sr))
    mid_end = min(x.size, int(0.110 * sr))
    body = x[mid_start:mid_end] if mid_end > mid_start + 128 else x
    f_start = dominant_low_f0(early)
    f_body = dominant_low_f0(body)
    if f_start > 20.0 and f_body > 20.0:
        drop_st = float(12.0 * np.log2(f_start / f_body))
    else:
        drop_st = 0.0
    return {
        "initial_f0_hz": round(f_start, 2),
        "body_f0_hz": round(f_body, 2),
        "pitch_drop_semitones": round(drop_st, 2),
    }


def analyze_spectral_and_bands(x: np.ndarray, sr: int) -> dict[str, Any]:
    if x.size == 0 or float(np.max(np.abs(x))) < 1e-9:
        return {
            "spectral_centroid_hz": 0.0,
            "spectral_bandwidth_hz": 0.0,
            "spectral_rolloff_85_hz": 0.0,
            "spectral_flatness": 0.0,
            "tonal_vs_noise_ratio": 0.0,
            "band_energy_db": {
                "low_20_250hz_db": -80.0,
                "mid_250_2500hz_db": -80.0,
                "high_2500_10000hz_db": -80.0,
                "air_10000_nyq_db": -80.0,
            },
            "tail_noise_floor_dbfs": -120.0,
        }

    # Adaptive FFT covering full hit body/tail up to 65536 samples
    n_fft = 2048
    while n_fft < min(x.size, 65536):
        n_fft <<= 1
    seg = x[: min(x.size, n_fft)]
    spec = np.abs(np.fft.rfft(seg * np.hanning(seg.size), n=n_fft))
    power = spec * spec + 1e-18
    freqs = np.fft.rfftfreq(n_fft, d=1.0 / sr)
    total_power = float(np.sum(power))

    centroid = float(np.sum(freqs * power) / total_power)
    bandwidth = float(np.sqrt(np.sum(((freqs - centroid) ** 2) * power) / total_power))
    cumsum = np.cumsum(power) / total_power
    idx85 = min(int(np.searchsorted(cumsum, 0.85)), freqs.size - 1)
    rolloff85 = float(freqs[idx85])

    # Band-limited flatness (50 Hz .. min(16 kHz, 0.48 * sr)) avoids DC/Nyquist filter bias
    valid = (freqs >= 50.0) & (freqs <= min(16000.0, 0.48 * sr))
    p_valid = np.maximum(power[valid], 1e-18) if np.any(valid) else power
    flatness = float(np.clip(np.exp(np.mean(np.log(p_valid))) / (np.mean(p_valid) + EPS), 0.0, 1.0))

    # 4-band relative energy (dB vs total) + noise/digital-character bands
    bands = {
        "low_20_250hz_db": (20.0, 250.0),
        "mid_250_2500hz_db": (250.0, 2500.0),
        "high_2500_10000hz_db": (2500.0, 10000.0),
        "air_10000_nyq_db": (10000.0, sr * 0.5 + 1.0),
    }
    band_energies: dict[str, float] = {}
    for label, (lo, hi) in bands.items():
        mask = (freqs >= lo) & (freqs < hi)
        bp = float(np.sum(power[mask])) if np.any(mask) else 1e-18
        band_energies[label] = round(float(max(10.0 * np.log10(bp / total_power + EPS), -80.0)), 2)

    # Estimate tail noise floor (last 10% of audio)
    tail_seg = x[int(x.size * 0.90) :]
    tail_rms = float(np.sqrt(np.mean(tail_seg * tail_seg))) if tail_seg.size else 1e-9
    tail_floor_db = round(float(20.0 * np.log10(max(tail_rms, 1e-9))), 2)

    # Tonal vs noisy indicator (1.0 = pure tonal, 0.0 = flat broadband noise)
    tonal_ratio = round(max(0.0, min(1.0, 1.0 - float(np.sqrt(flatness)))), 3)

    return {
        "spectral_centroid_hz": round(centroid, 1),
        "spectral_bandwidth_hz": round(bandwidth, 1),
        "spectral_rolloff_85_hz": round(rolloff85, 1),
        "spectral_flatness": round(flatness, 5),
        "tonal_vs_noise_ratio": tonal_ratio,
        "band_energy_db": band_energies,
        "tail_noise_floor_dbfs": tail_floor_db,
    }


def analyze_wav(path: Path) -> dict[str, Any]:
    sr, raw = load_mono_wav(path)
    x, onset_sample = trim_to_onset(raw, sr)
    return {
        "source_file": path.name,
        "sample_rate_hz": sr,
        "onset_offset_samples": onset_sample,
        "temporal": extract_envelope_and_transients(x, sr),
        "pitch": track_pitch_trajectory(x, sr),
        "modal": extract_modes(x, sr, max_modes=8),
        "spectral": analyze_spectral_and_bands(x, sr),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Analyze a drum WAV into compact interpretable acoustic metrics.")
    parser.add_argument("input_wav", type=Path, help="Input mono or stereo WAV file")
    parser.add_argument("--out", type=Path, default=None, help="Optional output JSON report path")
    args = parser.parse_args()

    report = analyze_wav(args.input_wav)
    text = json.dumps(report, indent=2)
    if args.out is not None:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(text, encoding="utf-8")
        print(f"Wrote compact analysis report to {args.out}")
    else:
        print(text)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
