#!/usr/bin/env python3
"""
VintageDrumEngine — Automatic Compact Synthesis Coefficient Optimizer.

Fits compact, interpretable synthesis parameters (NEVER raw samples or waveform tables)
by minimizing a multi-resolution A-weighted STFT + temporal envelope + early transient cost
between `vde_render` output and a legally obtained hardware reference WAV.

3-Stage Hybrid Optimization Pipeline:
  1. Global search: Differential Evolution (`scipy.optimize.differential_evolution`)
  2. Covariance search: Self-contained NumPy CMA-ES (zero extra pip dependency)
  3. Local polish: Powell (`scipy.optimize.minimize`)

Anti-Double-Application Policy (RESEARCH.md §4):
  - Default (`--bypass-electronics 0`): keeps DMX / LM-2 / R-100 electronics active
    while optimizing the pre-electronics acoustic parameters against hardware audio.
  - Diagnostic (`--bypass-electronics 1`): bypasses vintage DAC/filter coloration for
    purely acoustic calibration.
"""

from __future__ import annotations

import argparse
import json
import math
import subprocess
import tempfile
from pathlib import Path
from typing import Callable

import numpy as np
from scipy.io import wavfile
from scipy.optimize import differential_evolution, minimize
from scipy.signal import hilbert, resample_poly, stft

EPS = 1e-12
SUPPORTED_VDE_SRS = (44100, 48000, 88200, 96000)

# Compact interpretable parameter vector (14 scalar physical/spectral coefficients)
PARAM_SPEC: list[tuple[str, float, float]] = [
    ("pitchSemitones",    -12.0,  12.0),
    ("attackMs",            0.0,  15.0),
    ("decayScale",          0.25,  3.5),
    ("sustainLevel",        0.0,   0.45),
    ("releaseMs",           8.0, 220.0),
    ("pitchEnvSemitones", -18.0,  24.0),
    ("transientShaper",    -0.8,   0.9),
    ("noiseLevel",          0.0,   1.8),
    ("modalBalance",        0.1,   1.8),
    ("harmonicBalance",     0.1,   1.8),
    ("fmAmount",            0.0,   1.8),
    ("resonance",           0.0,   0.45),
    ("damping",             0.0,   0.85),
    ("saturation",          0.0,   0.65),
]


def _resample_if_needed(x: np.ndarray, sr_in: int, sr_out: int) -> np.ndarray:
    if sr_in == sr_out or x.size == 0:
        return x
    g = math.gcd(sr_in, sr_out)
    return resample_poly(x, sr_out // g, sr_in // g).astype(np.float64)


def _active_rms(x: np.ndarray) -> float:
    pk = float(np.max(np.abs(x))) if x.size else 0.0
    if pk < EPS:
        return 1.0
    mask = np.abs(x) >= pk * 0.01
    if not np.any(mask):
        return float(np.sqrt(np.mean(x * x) + EPS))
    return float(np.sqrt(np.mean(x[mask] ** 2) + EPS))


def load_aligned_mono(path: Path, target_sr: int | None = None) -> tuple[int, np.ndarray]:
    """Load WAV (PCM8/16/24/32 or float), remove DC, align to onset, normalize by active RMS."""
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

    sr = int(sr)
    if target_sr is not None and sr != target_sr:
        x = _resample_if_needed(x, sr, target_sr)
        sr = target_sr

    peak = float(np.max(np.abs(x))) if x.size else 0.0
    if peak > 1e-9:
        onset = int(np.argmax(np.abs(x) >= peak * 0.015))
        preroll = max(4, int(round(0.0004 * sr)))
        x = x[max(0, onset - preroll) :]
        x = x / max(_active_rms(x), 1e-9)
    return sr, x


def a_weighting_curve(freqs: np.ndarray) -> np.ndarray:
    """IEC 61672 A-weighting curve normalized to unity (1.0) at 1000 Hz."""
    def _ra(f_hz: np.ndarray) -> np.ndarray:
        f2 = np.maximum(f_hz, 10.0) ** 2
        num = (12194.0 ** 2) * (f2 ** 2)
        den = (
            (f2 + 20.6 ** 2)
            * np.sqrt((f2 + 107.7 ** 2) * (f2 + 737.9 ** 2))
            * (f2 + 12194.0 ** 2)
        )
        return num / np.maximum(den, 1e-18)

    w_1k = float(_ra(np.array([1000.0]))[0])
    return _ra(freqs) / max(w_1k, 1e-12)


def multi_res_perceptual_loss(ref: np.ndarray, syn: np.ndarray, sr: int) -> float:
    """Compare full reference duration by zero-padding shorter candidate (prevents early-cut cheating)."""
    if ref.size < 256 or syn.size < 64:
        return 1e6

    n = max(ref.size, 256)
    r = np.zeros(n, dtype=np.float64)
    s = np.zeros(n, dtype=np.float64)
    r[: ref.size] = ref
    copy_len = min(syn.size, n)
    s[:copy_len] = syn[:copy_len]

    # 1. Multi-resolution STFT log + linear magnitude loss with A-weighting
    stft_loss = 0.0
    for nfft in (256, 512, 1024, 2048):
        if n < nfft:
            continue
        f, _, Zr = stft(r, fs=sr, nperseg=nfft, noverlap=nfft * 3 // 4)
        _, _, Zs = stft(s, fs=sr, nperseg=nfft, noverlap=nfft * 3 // 4)
        Mr = np.abs(Zr) + 1e-6
        Ms = np.abs(Zs) + 1e-6
        w = a_weighting_curve(f)[:, None]
        log_err = float(np.mean(w * np.abs(np.log10(Mr) - np.log10(Ms))))
        lin_err = float(np.linalg.norm(w * (Mr - Ms)) / (np.linalg.norm(w * Mr) + 1e-9))
        stft_loss += 1.4 * log_err + 0.8 * lin_err

    # 2. Temporal envelope loss (attack + body + tail alignment across full ref duration)
    er = np.abs(hilbert(r))
    es = np.abs(hilbert(s))
    win = max(8, int(0.002 * sr))
    ker = np.ones(win) / float(win)
    er = np.convolve(er, ker, mode="same")
    es = np.convolve(es, ker, mode="same")
    env_loss = float(np.mean(np.abs(np.log10(er + 1e-4) - np.log10(es + 1e-4))))

    # 3. Early transient window (first 12 ms) sharpness loss
    tr_n = min(n, int(0.012 * sr))
    tr_loss = float(np.mean(np.abs(er[:tr_n] - es[:tr_n])))

    return float(stft_loss + 1.25 * env_loss + 0.65 * tr_loss)


def run_cma_es(
    objective: Callable[[np.ndarray], float],
    x0: np.ndarray,
    bounds: list[tuple[float, float]],
    sigma0: float = 0.20,
    generations: int = 25,
    seed: int = 42,
) -> tuple[np.ndarray, float]:
    """Self-contained pure-NumPy CMA-ES operating in normalized [0, 1]^D space."""
    rng = np.random.default_rng(seed)
    dim = x0.size
    lo = np.array([b[0] for b in bounds], dtype=np.float64)
    hi = np.array([b[1] for b in bounds], dtype=np.float64)
    span = np.maximum(hi - lo, 1e-9)

    mean = np.clip((x0 - lo) / span, 0.0, 1.0)
    lam = max(8, 4 + int(3 * np.log(dim)))
    mu = lam // 2
    weights = np.log(mu + 0.5) - np.log(np.arange(1, mu + 1))
    weights /= np.sum(weights)
    mu_eff = 1.0 / np.sum(weights ** 2)

    cc = (4.0 + mu_eff / dim) / (dim + 4.0 + 2.0 * mu_eff / dim)
    cs = (mu_eff + 2.0) / (dim + mu_eff + 5.0)
    c1 = 2.0 / ((dim + 1.3) ** 2 + mu_eff)
    cmu = min(1.0 - c1, 2.0 * (mu_eff - 2.0 + 1.0 / mu_eff) / ((dim + 2.0) ** 2 + mu_eff))
    damps = 1.0 + 2.0 * max(0.0, np.sqrt((mu_eff - 1.0) / (dim + 1.0)) - 1.0) + cs
    chi_n = np.sqrt(dim) * (1.0 - 1.0 / (4.0 * dim) + 1.0 / (21.0 * dim * dim))

    C = np.eye(dim)
    pc = np.zeros(dim)
    ps = np.zeros(dim)
    sigma = sigma0

    best_x = x0.copy()
    best_val = objective(best_x)

    for gen in range(generations):
        eigvals, B = np.linalg.eigh(C)
        eigvals = np.maximum(eigvals, 1e-12)
        D = np.sqrt(eigvals)
        inv_sqrt_C = B @ np.diag(1.0 / D) @ B.T

        candidates = []
        vals = []
        for _ in range(lam):
            z = rng.standard_normal(dim)
            y = B @ (D * z)
            u = np.clip(mean + sigma * y, 0.0, 1.0)
            x_real = lo + u * span
            v = objective(x_real)
            candidates.append(u)
            vals.append(v)
            if v < best_val:
                best_val = v
                best_x = x_real.copy()

        order = np.argsort(vals)
        old_mean = mean.copy()
        mean = sum(weights[i] * candidates[order[i]] for i in range(mu))
        y_w = (mean - old_mean) / max(sigma, 1e-12)

        ps = (1.0 - cs) * ps + np.sqrt(cs * (2.0 - cs) * mu_eff) * (inv_sqrt_C @ y_w)
        ps_norm_factor = np.sqrt(1.0 - (1.0 - cs) ** (2 * (gen + 1)))
        hsig = float(np.linalg.norm(ps) / max(ps_norm_factor, 1e-12) < (1.4 + 2.0 / (dim + 1.0)) * chi_n)
        pc = (1.0 - cc) * pc + hsig * np.sqrt(cc * (2.0 - cc) * mu_eff) * y_w

        rank_mu = sum(
            weights[i] * np.outer((candidates[order[i]] - old_mean) / max(sigma, 1e-12),
                                  (candidates[order[i]] - old_mean) / max(sigma, 1e-12))
            for i in range(mu)
        )
        C = (1.0 - c1 - cmu) * C + c1 * (np.outer(pc, pc) + (1.0 - hsig) * cc * (2.0 - cc) * C) + cmu * rank_mu
        C = 0.5 * (C + C.T)
        sigma *= float(np.exp((cs / damps) * (np.linalg.norm(ps) / chi_n - 1.0)))
        sigma = float(np.clip(sigma, 1e-3, 0.5))

    return best_x, float(best_val)


def vector_to_params(vec: np.ndarray, bypass_electronics: bool) -> dict[str, float]:
    d = {name: round(float(val), 5) for (name, _, _), val in zip(PARAM_SPEC, vec)}
    d["bypassElectronics"] = 1.0 if bypass_electronics else 0.0
    return d


def _select_vde_sample_rate(ref_sr: int) -> int:
    if ref_sr in SUPPORTED_VDE_SRS:
        return ref_sr
    return 48000


def main() -> int:
    parser = argparse.ArgumentParser(description="Optimize compact VDE synthesis parameters against a reference WAV.")
    parser.add_argument("--renderer", type=Path, required=True, help="Path to compiled vde_render binary")
    parser.add_argument("--preset", type=int, required=True, help="Base preset ID [0..60]")
    parser.add_argument("--reference", type=Path, required=True, help="Reference WAV recording")
    parser.add_argument("--out", type=Path, required=True, help="Output compact JSON coefficients file")
    parser.add_argument("--bypass-electronics", type=int, default=0, choices=[0, 1])
    parser.add_argument("--de-maxiter", type=int, default=18)
    parser.add_argument("--cma-gens", type=int, default=20)
    parser.add_argument("--local-maxiter", type=int, default=80)
    parser.add_argument("--seed", type=int, default=1981)
    args = parser.parse_args()

    raw_sr, _ = load_aligned_mono(args.reference)
    render_sr = _select_vde_sample_rate(raw_sr)
    ref_sr, ref_audio = load_aligned_mono(args.reference, target_sr=render_sr)
    duration_sec = max(0.25, min(3.5, float(ref_audio.size) / ref_sr + 0.08))
    bounds = [(lo, hi) for _, lo, hi in PARAM_SPEC]

    with tempfile.TemporaryDirectory(prefix="vde_opt_") as tmpdir:
        tmp = Path(tmpdir)
        json_path = tmp / "params.json"
        wav_path = tmp / "candidate.wav"

        def evaluate(vec: np.ndarray) -> float:
            params = vector_to_params(vec, bool(args.bypass_electronics))
            json_path.write_text(json.dumps(params), encoding="utf-8")
            cmd = [
                str(args.renderer),
                "--preset", str(args.preset),
                "--out", str(wav_path),
                "--sr", str(ref_sr),
                "--mode", "modern",
                "--seed", str(args.seed),
                "--duration", f"{duration_sec:.3f}",
                "--bypass-electronics", str(args.bypass_electronics),
                "--override-json", str(json_path),
            ]
            res = subprocess.run(cmd, capture_output=True, check=False)
            if res.returncode != 0 or not wav_path.exists():
                return 1e6
            _, syn_audio = load_aligned_mono(wav_path, target_sr=ref_sr)
            return multi_res_perceptual_loss(ref_audio, syn_audio, ref_sr)

        # Stage 1: Differential Evolution (global search)
        de_res = differential_evolution(
            evaluate, bounds=bounds, maxiter=args.de_maxiter, popsize=6, seed=args.seed, polish=False
        )
        # Stage 2: CMA-ES covariance refinement
        cma_x, cma_loss = run_cma_es(evaluate, de_res.x, bounds, sigma0=0.14, generations=args.cma_gens, seed=args.seed)
        # Stage 3: Local Powell refinement (clip cma_x strictly inside bounds for SciPy float safety)
        lo_arr = np.array([b[0] for b in bounds], dtype=np.float64)
        hi_arr = np.array([b[1] for b in bounds], dtype=np.float64)
        cma_x_clipped = np.clip(cma_x, lo_arr, hi_arr)
        loc_res = minimize(
            evaluate, cma_x_clipped, method="Powell", bounds=bounds, options={"maxiter": args.local_maxiter}
        )

        best_vec = loc_res.x if loc_res.fun <= cma_loss else cma_x
        best_loss = float(min(loc_res.fun, cma_loss))
        result = {
            "preset_id": args.preset,
            "reference_file": args.reference.name,
            "sample_rate_hz": ref_sr,
            "final_loss": round(best_loss, 6),
            "stages": {
                "de_loss": round(float(de_res.fun), 6),
                "cma_es_loss": round(float(cma_loss), 6),
                "local_loss": round(float(loc_res.fun), 6),
            },
            "optimized_params": vector_to_params(best_vec, bool(args.bypass_electronics)),
        }
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(result, indent=2), encoding="utf-8")
        print(f"Optimization complete -> {args.out} (loss={best_loss:.5f})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
