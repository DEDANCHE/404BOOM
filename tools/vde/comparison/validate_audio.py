#!/usr/bin/env python3
"""
VintageDrumEngine (VDE) — Offline Audio Validation & Blind ABX Suite.

100% sample-free offline quality assurance tool for comparing synthesized drum
hits (produced by `vde_render`) against reference recordings (or previous VDE
builds for regression testing).

Subcommands:
  compare         Compare one reference WAV against one synthesized WAV across
                  15 objective acoustic & perceptual metrics + composite score.
  compare-batch   Compare all matching WAV pairs in two directories and emit a
                  kit/bank summary report.
  abx-generate    Generate a level-matched, peak-safe blind ABX listening test
                  pack (A.wav, B.wav, X_01..X_N.wav, answer_key.json, scorecard).
  abx-score       Score a completed ABX scorecard using an exact one-sided
                  binomial test (H0: p = 0.5, perceptual indistinguishability).

Dependencies: Python 3.9+, NumPy, SciPy (no external packages required).
"""

from __future__ import annotations

import argparse
import json
import math
import random
import sys
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import numpy as np
from scipy import signal
from scipy.io import wavfile

EPS = 1e-12
DB_FLOOR = -80.0

# 15 named objective comparison metrics with PASS / WARN thresholds (smaller = better)
METRIC_THRESHOLDS: Dict[str, Tuple[float, float]] = {
    "lsd_db": (3.5, 6.0),
    "mel_distance_db": (3.0, 5.5),
    "centroid_err_hz": (250.0, 600.0),
    "rolloff85_err_hz": (600.0, 1400.0),
    "bandwidth_err_hz": (400.0, 900.0),
    "flatness_err": (0.06, 0.14),
    "env_rmse_db": (3.5, 6.5),
    "attack_err_ms": (1.5, 4.0),
    "crest_err_db": (2.0, 4.0),
    "t60_err_ms": (45.0, 110.0),
    "f0_err_cents": (25.0, 60.0),
    "band_low_err_db": (3.0, 6.0),
    "band_mid_err_db": (3.0, 6.0),
    "band_high_err_db": (3.5, 7.0),
    "band_air_err_db": (4.5, 8.5),
}

METRIC_WEIGHTS: Dict[str, float] = {
    "lsd_db": 1.6,
    "mel_distance_db": 1.8,
    "centroid_err_hz": 0.9,
    "rolloff85_err_hz": 0.7,
    "bandwidth_err_hz": 0.6,
    "flatness_err": 0.7,
    "env_rmse_db": 1.5,
    "attack_err_ms": 1.2,
    "crest_err_db": 1.0,
    "t60_err_ms": 1.1,
    "f0_err_cents": 1.0,
    "band_low_err_db": 1.1,
    "band_mid_err_db": 1.0,
    "band_high_err_db": 1.0,
    "band_air_err_db": 0.8,
}


# ---------------------------------------------------------------------------
# WAV Loading, Resampling, Onset Alignment & Normalization
# ---------------------------------------------------------------------------

def load_wav_mono(path: Path) -> Tuple[np.ndarray, int]:
    """Load WAV file (PCM8/16/24/32 or float32/64) and return mono float64 in [-1, 1]."""
    sr, data = wavfile.read(str(path))
    if data.dtype == np.uint8:
        x = (data.astype(np.float64) - 128.0) / 128.0
    elif data.dtype == np.int16:
        x = data.astype(np.float64) / 32768.0
    elif data.dtype == np.int32:
        # Handle both 24-bit left-justified and full 32-bit PCM
        max_abs = float(np.max(np.abs(data))) if data.size > 0 else 1.0
        scale = 2147483648.0 if max_abs > 8388608.0 else 8388608.0
        x = data.astype(np.float64) / scale
    elif np.issubdtype(data.dtype, np.floating):
        x = data.astype(np.float64)
    else:
        raise ValueError(f"Unsupported WAV dtype {data.dtype} in {path}")

    if x.ndim == 2:
        x = np.mean(x, axis=1)
    x = np.nan_to_num(x, nan=0.0, posinf=0.0, neginf=0.0)
    # Remove DC offset
    if x.size > 0:
        x = x - float(np.mean(x))
    return x, int(sr)


def write_wav_pcm16(path: Path, x: np.ndarray, sr: int) -> None:
    """Write mono float array as 16-bit PCM WAV."""
    path.parent.mkdir(parents=True, exist_ok=True)
    clipped = np.clip(x, -1.0, 1.0)
    pcm = np.round(clipped * 32767.0).astype(np.int16)
    wavfile.write(str(path), int(sr), pcm)


def resample_if_needed(x: np.ndarray, sr_in: int, sr_out: int) -> np.ndarray:
    """Polyphase resample x from sr_in to sr_out when sample rates differ."""
    if sr_in == sr_out or x.size == 0:
        return x
    g = math.gcd(sr_in, sr_out)
    up = sr_out // g
    down = sr_in // g
    return signal.resample_poly(x, up, down).astype(np.float64)


def detect_onset_index(x: np.ndarray, sr: int, threshold_db: float = -35.0) -> int:
    """Detect drum transient onset using short-window energy threshold."""
    if x.size == 0:
        return 0
    peak = float(np.max(np.abs(x)))
    if peak < EPS:
        return 0
    thresh = peak * (10.0 ** (threshold_db / 20.0))
    idx = np.flatnonzero(np.abs(x) >= thresh)
    if idx.size == 0:
        return 0
    # Step back up to 0.5 ms to preserve initial transient ramp
    preroll = int(round(0.0005 * sr))
    return max(0, int(idx[0]) - preroll)


def align_and_normalize(
    ref: np.ndarray,
    syn: np.ndarray,
    sr: int,
    max_duration_s: float = 4.0,
) -> Tuple[np.ndarray, np.ndarray]:
    """Trim leading silence, align lengths, and RMS-normalize both signals."""
    ref_onset = detect_onset_index(ref, sr)
    syn_onset = detect_onset_index(syn, sr)

    ref_trim = ref[ref_onset:]
    syn_trim = syn[syn_onset:]

    max_samples = int(round(max_duration_s * sr))
    n = min(max(ref_trim.size, syn_trim.size), max_samples)
    n = max(n, min(2048, max_samples))

    r = np.zeros(n, dtype=np.float64)
    s = np.zeros(n, dtype=np.float64)
    r[: min(ref_trim.size, n)] = ref_trim[: min(ref_trim.size, n)]
    s[: min(syn_trim.size, n)] = syn_trim[: min(syn_trim.size, n)]

    # Fine-align within +/- 5 ms using envelope cross-correlation
    max_lag = min(int(round(0.005 * sr)), n // 4)
    if max_lag > 2:
        win = max(1, int(round(0.001 * sr)))
        kernel = np.ones(win, dtype=np.float64) / float(win)
        er = np.convolve(np.abs(r), kernel, mode="same")
        es = np.convolve(np.abs(s), kernel, mode="same")
        corr = signal.correlate(er, es, mode="full")
        mid = corr.size // 2
        window_corr = corr[mid - max_lag : mid + max_lag + 1]
        best_lag = int(np.argmax(window_corr)) - max_lag
        if best_lag > 0:
            s_shifted = np.zeros_like(s)
            s_shifted[best_lag:] = s[:-best_lag]
            s = s_shifted
        elif best_lag < 0:
            shift = -best_lag
            s_shifted = np.zeros_like(s)
            s_shifted[:-shift] = s[shift:]
            s = s_shifted

    # Active-region RMS normalization (above -40 dB of peak)
    def active_rms(sig: np.ndarray) -> float:
        pk = float(np.max(np.abs(sig)))
        if pk < EPS:
            return 1.0
        mask = np.abs(sig) >= pk * 0.01
        if not np.any(mask):
            return float(np.sqrt(np.mean(sig * sig) + EPS))
        return float(np.sqrt(np.mean(sig[mask] ** 2) + EPS))

    r_norm = r / max(active_rms(r), EPS)
    s_norm = s / max(active_rms(s), EPS)
    return r_norm, s_norm


# ---------------------------------------------------------------------------
# Feature Extraction Helpers (15 Objective Metrics)
# ---------------------------------------------------------------------------

def _hz_to_mel(hz: np.ndarray) -> np.ndarray:
    return 2595.0 * np.log10(1.0 + hz / 700.0)


def _mel_to_hz(mel: np.ndarray) -> np.ndarray:
    return 700.0 * (10.0 ** (mel / 2595.0) - 1.0)


def build_mel_filterbank(
    n_fft: int, sr: int, n_mels: int = 40, fmin: float = 30.0, fmax: Optional[float] = None
) -> np.ndarray:
    """Build triangular Mel filterbank matrix of shape (n_mels, n_fft // 2 + 1)."""
    if fmax is None:
        fmax = min(18000.0, 0.5 * sr)
    n_bins = n_fft // 2 + 1
    freqs = np.linspace(0.0, 0.5 * sr, n_bins)
    mel_pts = np.linspace(_hz_to_mel(np.array(fmin)), _hz_to_mel(np.array(fmax)), n_mels + 2)
    hz_pts = _mel_to_hz(mel_pts)

    fb = np.zeros((n_mels, n_bins), dtype=np.float64)
    for m in range(n_mels):
        f_left, f_center, f_right = hz_pts[m], hz_pts[m + 1], hz_pts[m + 2]
        up = (freqs - f_left) / max(f_center - f_left, EPS)
        down = (f_right - freqs) / max(f_right - f_center, EPS)
        tri = np.maximum(0.0, np.minimum(up, down))
        area = float(np.sum(tri))
        if area > EPS:
            tri /= area
        fb[m] = tri
    return fb


def compute_multires_lsd(r: np.ndarray, s: np.ndarray, sr: int) -> float:
    """Metric 1: Multi-resolution STFT Log-Spectral Distance (dB)."""
    fft_sizes = [256, 512, 1024, 2048]
    lsds: List[float] = []
    for n_fft in fft_sizes:
        if r.size < n_fft:
            continue
        hop = n_fft // 4
        _, _, Zr = signal.stft(r, fs=sr, window="hann", nperseg=n_fft, noverlap=n_fft - hop)
        _, _, Zs = signal.stft(s, fs=sr, window="hann", nperseg=n_fft, noverlap=n_fft - hop)
        mr = np.maximum(20.0 * np.log10(np.abs(Zr) + EPS), DB_FLOOR)
        ms = np.maximum(20.0 * np.log10(np.abs(Zs) + EPS), DB_FLOOR)
        # Weight frames by active energy so silent tail doesn't dilute LSD
        frame_e = np.sum(np.abs(Zr) ** 2 + np.abs(Zs) ** 2, axis=0)
        active = frame_e >= float(np.max(frame_e)) * 1e-5
        if not np.any(active):
            active = np.ones_like(frame_e, dtype=bool)
        diff_sq = (mr[:, active] - ms[:, active]) ** 2
        frame_lsd = np.sqrt(np.mean(diff_sq, axis=0))
        lsds.append(float(np.mean(frame_lsd)))
    return float(np.mean(lsds)) if lsds else 0.0


def compute_mel_distance(r: np.ndarray, s: np.ndarray, sr: int) -> float:
    """Metric 2: 40-band Mel-filterbank perceptual log-energy distance (dB)."""
    n_fft = 1024
    hop = 256
    if r.size < n_fft:
        r = np.pad(r, (0, n_fft - r.size))
    if s.size < n_fft:
        s = np.pad(s, (0, n_fft - s.size))
    _, _, Zr = signal.stft(r, fs=sr, window="hann", nperseg=n_fft, noverlap=n_fft - hop)
    _, _, Zs = signal.stft(s, fs=sr, window="hann", nperseg=n_fft, noverlap=n_fft - hop)
    fb = build_mel_filterbank(n_fft, sr, n_mels=40)
    pr = np.maximum(fb @ (np.abs(Zr) ** 2), 10.0 ** (DB_FLOOR / 10.0))
    ps = np.maximum(fb @ (np.abs(Zs) ** 2), 10.0 ** (DB_FLOOR / 10.0))
    lr = 10.0 * np.log10(pr)
    ls = 10.0 * np.log10(ps)
    frame_e = np.sum(np.abs(Zr) ** 2 + np.abs(Zs) ** 2, axis=0)
    active = frame_e >= float(np.max(frame_e)) * 1e-5
    if not np.any(active):
        active = np.ones_like(frame_e, dtype=bool)
    return float(np.sqrt(np.mean((lr[:, active] - ls[:, active]) ** 2)))


def compute_spectral_descriptors(x: np.ndarray, sr: int) -> Dict[str, float]:
    """Compute centroid, rolloff85, bandwidth, flatness, and 4-band relative dB."""
    n_fft = 1
    while n_fft < min(max(x.size, 2048), 65536):
        n_fft <<= 1
    seg = x[:n_fft]
    win = np.hanning(seg.size)
    spec = np.abs(np.fft.rfft(seg * win, n=n_fft))
    power = spec * spec
    total_p = float(np.sum(power)) + EPS
    freqs = np.fft.rfftfreq(n_fft, d=1.0 / sr)

    # Centroid (Hz)
    centroid = float(np.sum(freqs * power) / total_p)

    # Bandwidth (Hz, std dev around centroid)
    bandwidth = float(np.sqrt(np.sum(((freqs - centroid) ** 2) * power) / total_p))

    # Rolloff 85% (Hz)
    cum = np.cumsum(power) / total_p
    idx85 = int(np.searchsorted(cum, 0.85))
    idx85 = min(idx85, freqs.size - 1)
    rolloff85 = float(freqs[idx85])

    # Spectral flatness (geometric / arithmetic mean over 50 Hz .. min(16 kHz, nyquist))
    valid = (freqs >= 50.0) & (freqs <= min(16000.0, 0.48 * sr))
    p_valid = np.maximum(power[valid], 1e-18)
    geom = float(np.exp(np.mean(np.log(p_valid))))
    arith = float(np.mean(p_valid)) + EPS
    flatness = float(np.clip(geom / arith, 0.0, 1.0))

    # 4-band relative energy (dB relative to total power)
    def band_db(f_lo: float, f_hi: float) -> float:
        mask = (freqs >= f_lo) & (freqs < f_hi)
        if not np.any(mask):
            return DB_FLOOR
        ratio = float(np.sum(power[mask])) / total_p
        return float(max(10.0 * math.log10(ratio + EPS), DB_FLOOR))

    nyq = 0.5 * sr + 1.0
    return {
        "centroid_hz": centroid,
        "rolloff85_hz": rolloff85,
        "bandwidth_hz": bandwidth,
        "flatness": flatness,
        "band_low_db": band_db(20.0, 250.0),
        "band_mid_db": band_db(250.0, 2500.0),
        "band_high_db": band_db(2500.0, 10000.0),
        "band_air_db": band_db(10000.0, nyq),
    }


def compute_rms_envelope(x: np.ndarray, sr: int, win_ms: float = 2.0) -> np.ndarray:
    """Compute smoothed RMS envelope."""
    win = max(4, int(round(win_ms * 1e-3 * sr)))
    kernel = np.ones(win, dtype=np.float64) / float(win)
    sq = np.convolve(x * x, kernel, mode="same")
    return np.sqrt(np.maximum(sq, 0.0))


def compute_temporal_descriptors(x: np.ndarray, sr: int) -> Dict[str, float]:
    """Compute attack time (10%-90% ms), crest factor (dB), and Schroeder T60 (ms)."""
    env = compute_rms_envelope(x, sr, win_ms=1.5)
    peak_env = float(np.max(env)) + EPS
    peak_idx = int(np.argmax(env))

    # Attack 10% -> 90%
    pre = env[: peak_idx + 1]
    idx10_arr = np.flatnonzero(pre >= 0.10 * peak_env)
    idx90_arr = np.flatnonzero(pre >= 0.90 * peak_env)
    idx10 = int(idx10_arr[0]) if idx10_arr.size > 0 else 0
    idx90 = int(idx90_arr[0]) if idx90_arr.size > 0 else peak_idx
    attack_ms = max(0.0, (idx90 - idx10) * 1000.0 / float(sr))

    # Crest factor (dB): peak / active RMS
    peak_sample = float(np.max(np.abs(x))) + EPS
    mask = np.abs(x) >= peak_sample * 0.01
    rms_active = float(np.sqrt(np.mean(x[mask] ** 2) + EPS)) if np.any(mask) else peak_sample
    crest_db = float(20.0 * math.log10(peak_sample / max(rms_active, EPS)))

    # Schroeder T60 (ms) from peak_idx onward (-5 dB to -35 dB extrapolated x2)
    tail = x[peak_idx:]
    if tail.size < 16:
        t60_ms = 0.0
    else:
        energy_rev = np.cumsum(tail[::-1] ** 2)[::-1]
        energy_rev = energy_rev / max(float(energy_rev[0]), EPS)
        edc_db = 10.0 * np.log10(np.maximum(energy_rev, 1e-12))
        i5 = np.flatnonzero(edc_db <= -5.0)
        i35 = np.flatnonzero(edc_db <= -35.0)
        if i5.size > 0 and i35.size > 0 and int(i35[0]) > int(i5[0]):
            t30_s = (int(i35[0]) - int(i5[0])) / float(sr)
            t60_ms = 2.0 * t30_s * 1000.0
        else:
            # Fallback: -20 dB drop extrapolated x3
            i20 = np.flatnonzero(edc_db <= -20.0)
            if i20.size > 0:
                t60_ms = 3.0 * (int(i20[0]) / float(sr)) * 1000.0
            else:
                t60_ms = (tail.size / float(sr)) * 1000.0

    return {
        "attack_ms": attack_ms,
        "crest_db": crest_db,
        "t60_ms": t60_ms,
    }


def estimate_f0_hz(x: np.ndarray, sr: int, fmin: float = 32.0, fmax: float = 1200.0) -> Optional[float]:
    """Estimate dominant fundamental frequency in the body window (10–150 ms)."""
    start = min(int(round(0.008 * sr)), max(0, x.size - 256))
    end = min(x.size, start + int(round(0.16 * sr)))
    seg = x[start:end]
    if seg.size < 256:
        seg = x[: min(x.size, 4096)]
    if seg.size < 128 or float(np.max(np.abs(seg))) < 1e-6:
        return None

    n_fft = 1
    while n_fft < max(seg.size * 2, 8192):
        n_fft <<= 1
    win = np.hanning(seg.size)
    mag = np.abs(np.fft.rfft(seg * win, n=n_fft))
    freqs = np.fft.rfftfreq(n_fft, d=1.0 / sr)

    band = (freqs >= fmin) & (freqs <= fmax)
    if not np.any(band):
        return None
    band_mag = mag[band]
    band_freqs = freqs[band]
    peak_local = int(np.argmax(band_mag))
    peak_val = float(band_mag[peak_local])
    median_val = float(np.median(band_mag)) + EPS

    # Reject purely broadband / unpitched hits (hats, claps, white noise)
    if peak_val / median_val < 4.5:
        return None

    # Parabolic interpolation around FFT peak
    k_global = int(np.flatnonzero(band)[0]) + peak_local
    if 0 < k_global < mag.size - 1:
        y0 = math.log(float(mag[k_global - 1]) + EPS)
        y1 = math.log(float(mag[k_global]) + EPS)
        y2 = math.log(float(mag[k_global + 1]) + EPS)
        denom = y0 - 2.0 * y1 + y2
        delta = 0.5 * (y0 - y2) / denom if abs(denom) > 1e-12 else 0.0
        delta = max(-0.5, min(0.5, delta))
        return float((k_global + delta) * sr / n_fft)
    return float(band_freqs[peak_local])


# ---------------------------------------------------------------------------
# Full 15-Metric Comparison Engine
# ---------------------------------------------------------------------------

def compare_signals(
    ref_raw: np.ndarray,
    sr_ref: int,
    syn_raw: np.ndarray,
    sr_syn: int,
) -> Dict[str, Any]:
    """Compare reference and synthesized audio across all 15 objective metrics."""
    sr = sr_ref
    syn_res = resample_if_needed(syn_raw, sr_syn, sr)
    r, s = align_and_normalize(ref_raw, syn_res, sr)

    # 1. Multi-res STFT LSD
    lsd_db = compute_multires_lsd(r, s, sr)
    # 2. Mel perceptual distance
    mel_distance_db = compute_mel_distance(r, s, sr)

    # 3–6 & 12–15. Spectral descriptors & 4-band energies
    spec_r = compute_spectral_descriptors(r, sr)
    spec_s = compute_spectral_descriptors(s, sr)

    centroid_err_hz = abs(spec_s["centroid_hz"] - spec_r["centroid_hz"])
    centroid_err_pct = 100.0 * centroid_err_hz / max(spec_r["centroid_hz"], 1.0)
    rolloff85_err_hz = abs(spec_s["rolloff85_hz"] - spec_r["rolloff85_hz"])
    bandwidth_err_hz = abs(spec_s["bandwidth_hz"] - spec_r["bandwidth_hz"])
    flatness_err = abs(spec_s["flatness"] - spec_r["flatness"])

    band_low_err_db = abs(spec_s["band_low_db"] - spec_r["band_low_db"])
    band_mid_err_db = abs(spec_s["band_mid_db"] - spec_r["band_mid_db"])
    band_high_err_db = abs(spec_s["band_high_db"] - spec_r["band_high_db"])
    band_air_err_db = abs(spec_s["band_air_db"] - spec_r["band_air_db"])

    # 7. Temporal envelope RMSE (dB) over active region
    env_r = compute_rms_envelope(r, sr, win_ms=2.0)
    env_s = compute_rms_envelope(s, sr, win_ms=2.0)
    er_db = np.maximum(20.0 * np.log10(env_r / max(float(np.max(env_r)), EPS) + EPS), -60.0)
    es_db = np.maximum(20.0 * np.log10(env_s / max(float(np.max(env_s)), EPS) + EPS), -60.0)
    active_env = (er_db > -55.0) | (es_db > -55.0)
    if np.any(active_env):
        env_rmse_db = float(np.sqrt(np.mean((er_db[active_env] - es_db[active_env]) ** 2)))
    else:
        env_rmse_db = 0.0

    # 8–10. Attack, Crest, T60
    temp_r = compute_temporal_descriptors(r, sr)
    temp_s = compute_temporal_descriptors(s, sr)
    attack_err_ms = abs(temp_s["attack_ms"] - temp_r["attack_ms"])
    crest_err_db = abs(temp_s["crest_db"] - temp_r["crest_db"])
    t60_err_ms = abs(temp_s["t60_ms"] - temp_r["t60_ms"])
    t60_err_pct = 100.0 * t60_err_ms / max(temp_r["t60_ms"], 1.0)

    # 11. Fundamental pitch F0 error (cents)
    f0_r = estimate_f0_hz(r, sr)
    f0_s = estimate_f0_hz(s, sr)
    if f0_r is not None and f0_s is not None and f0_r > 0.0 and f0_s > 0.0:
        f0_err_cents = abs(1200.0 * math.log2(f0_s / f0_r))
        f0_pitched = True
    elif f0_r is None and f0_s is None:
        f0_err_cents = 0.0
        f0_pitched = False
    else:
        # One hit is clearly pitched and the other is unpitched: penalize mismatch
        f0_err_cents = 1200.0
        f0_pitched = True

    metrics_15: Dict[str, float] = {
        "lsd_db": round(lsd_db, 4),
        "mel_distance_db": round(mel_distance_db, 4),
        "centroid_err_hz": round(centroid_err_hz, 3),
        "rolloff85_err_hz": round(rolloff85_err_hz, 3),
        "bandwidth_err_hz": round(bandwidth_err_hz, 3),
        "flatness_err": round(flatness_err, 5),
        "env_rmse_db": round(env_rmse_db, 4),
        "attack_err_ms": round(attack_err_ms, 4),
        "crest_err_db": round(crest_err_db, 4),
        "t60_err_ms": round(t60_err_ms, 3),
        "f0_err_cents": round(f0_err_cents, 3),
        "band_low_err_db": round(band_low_err_db, 4),
        "band_mid_err_db": round(band_mid_err_db, 4),
        "band_high_err_db": round(band_high_err_db, 4),
        "band_air_err_db": round(band_air_err_db, 4),
    }

    # Evaluate per-metric status & weighted perceptual similarity score (0..100)
    statuses: Dict[str, str] = {}
    weighted_sum = 0.0
    total_weight = 0.0
    fail_count = 0
    warn_count = 0

    for name, val in metrics_15.items():
        pass_thr, warn_thr = METRIC_THRESHOLDS[name]
        w = METRIC_WEIGHTS[name]
        if name == "f0_err_cents" and not f0_pitched:
            statuses[name] = "N/A_UNPITCHED"
            continue
        if val <= pass_thr:
            statuses[name] = "PASS"
        elif val <= warn_thr:
            statuses[name] = "WARN"
            warn_count += 1
        else:
            statuses[name] = "FAIL"
            fail_count += 1
        # Smooth exponential score: 100 at 0, ~80 at pass_thr, ~55 at warn_thr
        norm_err = val / max(pass_thr, EPS)
        sub_score = 100.0 * math.exp(-0.223 * norm_err)
        weighted_sum += w * sub_score
        total_weight += w

    composite_score = round(weighted_sum / max(total_weight, EPS), 2)
    if fail_count == 0 and composite_score >= 78.0:
        verdict = "PASS"
    elif fail_count <= 2 and composite_score >= 60.0:
        verdict = "WARN"
    else:
        verdict = "FAIL"

    return {
        "sample_rate_hz": sr,
        "duration_compared_s": round(r.size / float(sr), 4),
        "verdict": verdict,
        "composite_score_100": composite_score,
        "summary_counts": {
            "pass": sum(1 for v in statuses.values() if v == "PASS"),
            "warn": warn_count,
            "fail": fail_count,
            "unpitched_skipped": sum(1 for v in statuses.values() if v == "N/A_UNPITCHED"),
        },
        "metrics": metrics_15,
        "metric_status": statuses,
        "extra": {
            "centroid_err_pct": round(centroid_err_pct, 2),
            "t60_err_pct": round(t60_err_pct, 2),
            "ref_f0_hz": round(f0_r, 2) if f0_r is not None else None,
            "syn_f0_hz": round(f0_s, 2) if f0_s is not None else None,
            "ref_spectral": {k: round(v, 4) for k, v in spec_r.items()},
            "syn_spectral": {k: round(v, 4) for k, v in spec_s.items()},
            "ref_temporal": {k: round(v, 4) for k, v in temp_r.items()},
            "syn_temporal": {k: round(v, 4) for k, v in temp_s.items()},
        },
    }


# ---------------------------------------------------------------------------
# Blind ABX Test Pack Generator & Exact Binomial Scorer
# ---------------------------------------------------------------------------

def _peak_safe_rms_match(a: np.ndarray, b: np.ndarray, target_peak: float = 0.891) -> Tuple[np.ndarray, np.ndarray]:
    """Match active RMS of a and b, then scale both identically so max peak <= target_peak (-1 dBFS)."""
    def active_rms(x: np.ndarray) -> float:
        pk = float(np.max(np.abs(x)))
        if pk < EPS:
            return 1.0
        mask = np.abs(x) >= pk * 0.01
        return float(np.sqrt(np.mean(x[mask] ** 2) + EPS)) if np.any(mask) else pk

    ra = active_rms(a)
    rb = active_rms(b)
    b_matched = b * (ra / max(rb, EPS))

    global_peak = max(float(np.max(np.abs(a))), float(np.max(np.abs(b_matched))), EPS)
    scale = target_peak / global_peak
    return a * scale, b_matched * scale


def generate_abx_pack(
    ref_path: Path,
    syn_path: Path,
    out_dir: Path,
    trials: int = 10,
    seed: int = 42,
) -> Dict[str, Any]:
    """Create level-matched blind ABX WAV pack + answer key + blank scorecard."""
    if trials < 1 or trials > 100:
        raise ValueError("trials must be between 1 and 100")

    ref, sr_ref = load_wav_mono(ref_path)
    syn, sr_syn = load_wav_mono(syn_path)
    syn = resample_if_needed(syn, sr_syn, sr_ref)

    # Align onset & length, match RMS level peak-safely, and apply 2 ms end fade-out (click-free ABX)
    r_al, s_al = align_and_normalize(ref, syn, sr_ref)
    r_lvl, s_lvl = _peak_safe_rms_match(r_al, s_al)
    fade_n = min(int(round(0.002 * sr_ref)), r_lvl.size // 4)
    if fade_n > 1:
        ramp = np.linspace(1.0, 0.0, fade_n, dtype=np.float64)
        r_lvl = r_lvl.copy()
        s_lvl = s_lvl.copy()
        r_lvl[-fade_n:] *= ramp
        s_lvl[-fade_n:] *= ramp

    rng = random.Random(seed)
    ref_is_a = rng.choice([True, False])
    wav_a = r_lvl if ref_is_a else s_lvl
    wav_b = s_lvl if ref_is_a else r_lvl

    out_dir.mkdir(parents=True, exist_ok=True)
    write_wav_pcm16(out_dir / "A.wav", wav_a, sr_ref)
    write_wav_pcm16(out_dir / "B.wav", wav_b, sr_ref)

    trial_answers: Dict[str, str] = {}
    scorecard_trials: Dict[str, str] = {}
    for i in range(1, trials + 1):
        label = rng.choice(["A", "B"])
        tid = f"X_{i:02d}"
        write_wav_pcm16(out_dir / f"{tid}.wav", wav_a if label == "A" else wav_b, sr_ref)
        trial_answers[tid] = label
        scorecard_trials[tid] = ""

    answer_key = {
        "schema": "vde_abx_answer_key_v1",
        "seed": seed,
        "sample_rate_hz": sr_ref,
        "ref_file": str(ref_path),
        "syn_file": str(syn_path),
        "mapping": {
            "A": "reference" if ref_is_a else "synthesized",
            "B": "synthesized" if ref_is_a else "reference",
        },
        "trials": trial_answers,
    }
    scorecard_template = {
        "schema": "vde_abx_responses_v1",
        "listener": "anonymous",
        "instructions": "Fill each X_XX entry with 'A' or 'B' after blind listening, then run `validate_audio.py abx-score`.",
        "responses": scorecard_trials,
    }

    (out_dir / "answer_key.json").write_text(json.dumps(answer_key, indent=2), encoding="utf-8")
    (out_dir / "scorecard_template.json").write_text(json.dumps(scorecard_template, indent=2), encoding="utf-8")
    return answer_key


def exact_binomial_upper_tail(k: int, n: int, p: float = 0.5) -> float:
    """Exact one-sided binomial p-value P(X >= k | X ~ Bin(n, p))."""
    if n <= 0:
        return 1.0
    if k <= 0:
        return 1.0
    if k > n:
        return 0.0
    prob = 0.0
    for i in range(k, n + 1):
        prob += math.comb(n, i) * (p ** i) * ((1.0 - p) ** (n - i))
    return min(1.0, max(0.0, prob))


def score_abx(answer_key_path: Path, responses_path: Path) -> Dict[str, Any]:
    """Score a blind ABX test with exact one-sided binomial significance."""
    key = json.loads(answer_key_path.read_text(encoding="utf-8"))
    resp = json.loads(responses_path.read_text(encoding="utf-8"))

    truth: Dict[str, str] = key.get("trials", {})
    guesses: Dict[str, str] = resp.get("responses", {})

    total = 0
    correct = 0
    missing: List[str] = []
    for tid, ans in truth.items():
        g = str(guesses.get(tid, "")).strip().upper()
        if g not in ("A", "B"):
            missing.append(tid)
            continue
        total += 1
        if g == ans.upper():
            correct += 1

    p_value = exact_binomial_upper_tail(correct, total, p=0.5)
    accuracy_pct = (100.0 * correct / total) if total > 0 else 0.0

    if total == 0:
        conclusion = "NO_VALID_RESPONSES"
    elif p_value >= 0.05:
        conclusion = "INDISTINGUISHABLE (p >= 0.05, cannot reject H0: random guessing)"
    elif p_value >= 0.01:
        conclusion = "WEAKLY_DISTINGUISHABLE (0.01 <= p < 0.05)"
    else:
        conclusion = "STATISTICALLY_DISTINGUISHABLE (p < 0.01)"

    return {
        "listener": resp.get("listener", "anonymous"),
        "trials_scored": total,
        "trials_missing": len(missing),
        "correct": correct,
        "accuracy_pct": round(accuracy_pct, 2),
        "p_value_one_sided": round(p_value, 6),
        "alpha": 0.05,
        "conclusion": conclusion,
        "reveal_mapping": key.get("mapping", {}),
    }


# ---------------------------------------------------------------------------
# CLI Entrypoint
# ---------------------------------------------------------------------------

def _cmd_compare(args: argparse.Namespace) -> int:
    ref, sr_ref = load_wav_mono(Path(args.ref))
    syn, sr_syn = load_wav_mono(Path(args.syn))
    report = compare_signals(ref, sr_ref, syn, sr_syn)
    report["ref_file"] = str(args.ref)
    report["syn_file"] = str(args.syn)

    if args.out:
        out_p = Path(args.out)
        out_p.parent.mkdir(parents=True, exist_ok=True)
        out_p.write_text(json.dumps(report, indent=2), encoding="utf-8")

    if args.json_only:
        print(json.dumps(report, indent=2))
    else:
        print(f"VDE Audio Validation: {report['verdict']} | Score: {report['composite_score_100']}/100")
        print(f"  Ref: {args.ref}")
        print(f"  Syn: {args.syn}")
        for k, v in report["metrics"].items():
            st = report["metric_status"][k]
            print(f"  {k:<18s} = {v:>10.4f}  [{st}]")
        if args.out:
            print(f"Report saved to: {args.out}")
    return 0 if report["verdict"] != "FAIL" else 1


def _cmd_compare_batch(args: argparse.Namespace) -> int:
    ref_dir = Path(args.ref_dir)
    syn_dir = Path(args.syn_dir)
    ref_files = sorted(ref_dir.glob("*.wav"))
    if not ref_files:
        print(f"No .wav files found in {ref_dir}", file=sys.stderr)
        return 2

    results: List[Dict[str, Any]] = []
    missing: List[str] = []
    for rf in ref_files:
        sf = syn_dir / rf.name
        if not sf.exists():
            missing.append(rf.name)
            continue
        ref, sr_ref = load_wav_mono(rf)
        syn, sr_syn = load_wav_mono(sf)
        rep = compare_signals(ref, sr_ref, syn, sr_syn)
        rep["file"] = rf.name
        results.append(rep)

    scores = [r["composite_score_100"] for r in results]
    summary = {
        "ref_dir": str(ref_dir),
        "syn_dir": str(syn_dir),
        "pairs_evaluated": len(results),
        "missing_in_syn": missing,
        "mean_score_100": round(float(np.mean(scores)), 2) if scores else 0.0,
        "min_score_100": round(float(np.min(scores)), 2) if scores else 0.0,
        "max_score_100": round(float(np.max(scores)), 2) if scores else 0.0,
        "verdict_counts": {
            "PASS": sum(1 for r in results if r["verdict"] == "PASS"),
            "WARN": sum(1 for r in results if r["verdict"] == "WARN"),
            "FAIL": sum(1 for r in results if r["verdict"] == "FAIL"),
        },
        "items": results,
    }
    if args.out:
        out_p = Path(args.out)
        out_p.parent.mkdir(parents=True, exist_ok=True)
        out_p.write_text(json.dumps(summary, indent=2), encoding="utf-8")

    print(
        f"Batch compared {len(results)} pairs | Mean Score: {summary['mean_score_100']}/100 | "
        f"PASS={summary['verdict_counts']['PASS']} WARN={summary['verdict_counts']['WARN']} "
        f"FAIL={summary['verdict_counts']['FAIL']}"
    )
    return 0 if summary["verdict_counts"]["FAIL"] == 0 else 1


def _cmd_abx_generate(args: argparse.Namespace) -> int:
    generate_abx_pack(
        ref_path=Path(args.ref),
        syn_path=Path(args.syn),
        out_dir=Path(args.dir),
        trials=args.trials,
        seed=args.seed,
    )
    print(f"Blind ABX pack ({args.trials} trials) generated in: {args.dir}")
    print("  Listen to A.wav, B.wav, and X_01..X_N.wav, fill scorecard_template.json, then run `abx-score`.")
    return 0


def _cmd_abx_score(args: argparse.Namespace) -> int:
    res = score_abx(Path(args.answer_key), Path(args.responses))
    print(json.dumps(res, indent=2))
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="validate_audio.py",
        description="VDE 15-metric objective audio validator & blind ABX toolkit.",
    )
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_cmp = sub.add_parser("compare", help="Compare one reference WAV vs one synthesized WAV (15 metrics).")
    p_cmp.add_argument("ref", help="Path to reference WAV file.")
    p_cmp.add_argument("syn", help="Path to synthesized WAV file.")
    p_cmp.add_argument("--out", help="Optional JSON output report path.")
    p_cmp.add_argument("--json-only", action="store_true", help="Print JSON report to stdout only.")
    p_cmp.set_defaults(func=_cmd_compare)

    p_bat = sub.add_parser("compare-batch", help="Compare all matching WAV files in two directories.")
    p_bat.add_argument("--ref-dir", required=True, help="Directory of reference WAVs.")
    p_bat.add_argument("--syn-dir", required=True, help="Directory of synthesized WAVs.")
    p_bat.add_argument("--out", help="Optional JSON summary report path.")
    p_bat.set_defaults(func=_cmd_compare_batch)

    p_gen = sub.add_parser("abx-generate", help="Generate a level-matched blind ABX listening test pack.")
    p_gen.add_argument("ref", help="Path to reference WAV.")
    p_gen.add_argument("syn", help="Path to synthesized WAV.")
    p_gen.add_argument("--dir", required=True, help="Output directory for ABX pack.")
    p_gen.add_argument("--trials", type=int, default=10, help="Number of blind X trials (default: 10).")
    p_gen.add_argument("--seed", type=int, default=42, help="RNG seed for blind assignment.")
    p_gen.set_defaults(func=_cmd_abx_generate)

    p_scr = sub.add_parser("abx-score", help="Score a completed ABX test with exact binomial p-value.")
    p_scr.add_argument("answer_key", help="Path to answer_key.json.")
    p_scr.add_argument("responses", help="Path to filled responses JSON.")
    p_scr.set_defaults(func=_cmd_abx_score)

    return parser


def main(argv: Optional[List[str]] = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
