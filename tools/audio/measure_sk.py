"""Print [SK] reference medians for local SOURCE/GROUP/... one-shots. Requires NumPy and FFmpeg."""
import csv
from collections import defaultdict
from pathlib import Path
import subprocess
import sys

import numpy as np


SR = 48000


def band_pct(power, hz, lo, hi):
    total = power.sum()
    if total <= 1e-20:
        return 0.0
    mask = (hz >= lo) & (hz < hi)
    return 100.0 * power[mask].sum() / total


def measure(path):
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-nostdin", "-i", str(path),
        "-ac", "1", "-ar", str(SR), "-f", "f32le", "pipe:1"
    ])
    x = np.frombuffer(raw, "<f4").astype(float)
    if not x.size or not np.isfinite(x).all() or not np.any(x):
        raise ValueError(f"Invalid signal: {path}")
    peak_abs = abs(x).max()
    onset = int(np.argmax(abs(x) > 0.05 * peak_abs))
    x = x[onset:]
    if len(x) < SR // 10:
        raise ValueError(f"Too short: {path}")

    # 10 ms RMS blocks for envelope tracking
    hop = SR // 100
    blocks = len(x) // hop
    rms = np.sqrt(np.mean(x[:blocks * hop].reshape(blocks, hop) ** 2, axis=1))
    rms_max = rms.max()
    db = 20.0 * np.log10(1e-10 + rms / max(rms_max, 1e-10))
    peak_ms = 10.0 * int(np.argmax(rms))

    def crossing_ms(thresh_db, sustain_blocks=3):
        c = np.flatnonzero(np.convolve((db < thresh_db).astype(int), np.ones(sustain_blocks), "valid") >= sustain_blocks)
        return float(10 * c[0]) if c.size else float(10 * blocks)

    d10_ms = crossing_ms(-10.0, 2)
    d20_ms = crossing_ms(-20.0, 4)

    # 120 ms skank-chop window spectral profile (Hann-windowed 8192-pt FFT)
    win_len = min(len(x), int(0.120 * SR))
    w120 = x[:win_len]
    spec120 = abs(np.fft.rfft(w120 * np.hanning(win_len), 8192)) ** 2
    hz = np.fft.rfftfreq(8192, 1.0 / SR)
    audible = (hz >= 70.0) & (hz <= 10000.0)
    p_aud = spec120 * audible
    p_sum = p_aud.sum() + 1e-20
    dominant = float(hz[np.argmax(spec120 * ((hz >= 70.0) & (hz <= 2500.0)))])
    centroid = float((hz * p_aud).sum() / p_sum)

    low_pct = band_pct(p_aud, hz, 100.0, 300.0)
    mid_pct = band_pct(p_aud, hz, 300.0, 1200.0)
    pres_pct = band_pct(p_aud, hz, 1200.0, 3500.0)
    air_pct = band_pct(p_aud, hz, 3500.0, 8000.0)

    # First 30 ms attack HF energy (> 2 kHz)
    atk_len = min(len(x), int(0.030 * SR))
    spec_atk = abs(np.fft.rfft(x[:atk_len] * np.hanning(atk_len), 4096)) ** 2
    hz_atk = np.fft.rfftfreq(4096, 1.0 / SR)
    hf_atk_pct = band_pct(spec_atk, hz_atk, 2000.0, 12000.0)

    # Crest factor in first 150 ms
    w150 = x[:min(len(x), int(0.150 * SR))]
    rms150 = float(np.sqrt(np.mean(w150 ** 2))) + 1e-10
    crest_db = float(20.0 * np.log10((abs(w150).max() + 1e-10) / rms150))

    return (
        dominant, d10_ms, d20_ms, peak_ms, centroid,
        low_pct, mid_pct, pres_pct, air_pct, hf_atk_pct, crest_db
    )


def main(root):
    groups = defaultdict(list)
    for path in sorted(root.rglob("*")):
        if path.suffix.lower() not in {".wav", ".aiff", ".aif", ".mp3", ".flac", ".ogg"} or not path.is_file():
            continue
        parts = path.relative_to(root).parts
        if len(parts) < 3:
            continue
        try:
            groups[(parts[0], "/".join(parts[1:-1]))].append(measure(path))
        except Exception as exc:
            print(f"SKIP {path}: {exc}", file=sys.stderr)

    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow([
        "source", "group", "count",
        "dom_hz_low", "dom_hz_mid", "dom_hz_high",
        "d10_ms", "d20_ms_low", "d20_ms_mid", "d20_ms_high",
        "peak_ms", "centroid_hz",
        "low_pct", "mid_pct", "pres_pct", "air_pct",
        "hf_atk_pct", "crest_db"
    ])
    for (source, group), rows in sorted(groups.items()):
        if len(rows) < 3:
            continue
        data = np.array(sorted(rows, key=lambda r: r[0]))
        thirds = [np.median(part, axis=0) for part in np.array_split(data, 3)]
        med = np.median(data, axis=0)
        out.writerow([
            source, group, len(rows),
            round(thirds[0][0], 1), round(thirds[1][0], 1), round(thirds[2][0], 1),
            round(med[1], 1),
            round(thirds[0][2], 1), round(thirds[1][2], 1), round(thirds[2][2], 1),
            round(med[3], 1), round(med[4], 1),
            round(med[5], 2), round(med[6], 2), round(med[7], 2), round(med[8], 2),
            round(med[9], 2), round(med[10], 2)
        ])


if __name__ == "__main__":
    main(Path(sys.argv[1]))
