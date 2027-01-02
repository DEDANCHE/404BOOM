"""Print [FX1] SFX reference medians for local SOURCE/GROUP/... recordings. Requires NumPy and FFmpeg."""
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
    return float(100.0 * power[(hz >= lo) & (hz < hi)].sum() / total)


def measure(path):
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-nostdin", "-protocol_whitelist", "file", "-i", str(path),
        "-ac", "1", "-ar", str(SR), "-f", "f32le", "pipe:1"
    ], timeout=30)
    x = np.frombuffer(raw, "<f4").astype(float)
    if not x.size or not np.isfinite(x).all() or not np.any(x):
        raise ValueError(f"Invalid signal: {path}")
    peak_abs = abs(x).max()
    onset = int(np.argmax(abs(x) > 0.04 * peak_abs))
    x = x[onset:]
    if len(x) < SR // 20:
        raise ValueError(f"Too short: {path}")

    # Envelope (10 ms RMS blocks)
    hop = SR // 100
    blocks = max(1, len(x) // hop)
    rms = np.sqrt(np.mean(x[:blocks * hop].reshape(blocks, hop) ** 2, axis=1))
    rms_max = rms.max()
    db = 20.0 * np.log10(1e-10 + rms / max(rms_max, 1e-10))
    dur_ms = 1000.0 * len(x) / SR

    def crossing_ms(thresh_db, sustain=2):
        c = np.flatnonzero(np.convolve((db < thresh_db).astype(int), np.ones(sustain), "valid") >= sustain)
        return float(10 * c[0]) if c.size else float(dur_ms)

    d20_ms = crossing_ms(-20.0, 2)

    # Use 65536-pt FFT so windows up to 1.2 s (57600 samples @ 48 kHz) are never silently truncated.
    win_len = min(len(x), int(1.2 * SR))
    w = x[:win_len]
    spec = abs(np.fft.rfft(w * np.hanning(win_len), 65536)) ** 2
    hz = np.fft.rfftfreq(65536, 1.0 / SR)
    aud = (hz >= 60.0) & (hz <= 12000.0)
    p_aud = spec * aud
    centroid = float((hz * p_aud).sum() / (p_aud.sum() + 1e-20))
    dom_hz = float(hz[np.argmax(spec * ((hz >= 60.0) & (hz <= 5000.0)))])

    low_pct = band_pct(p_aud, hz, 60.0, 400.0)
    mid_pct = band_pct(p_aud, hz, 400.0, 1800.0)
    high_pct = band_pct(p_aud, hz, 1800.0, 8000.0)

    # Start vs end dominant pitch ratio (sweep direction!)
    seg_len = min(len(x) // 2, int(0.080 * SR))
    if seg_len >= 512:
        s0 = abs(np.fft.rfft(x[:seg_len] * np.hanning(seg_len), 4096)) ** 2
        end_pos = min(len(x), max(seg_len, int(dur_ms * 0.65 * SR / 1000)))
        s1 = abs(np.fft.rfft(x[end_pos - seg_len:end_pos] * np.hanning(seg_len), 4096)) ** 2
        hz_s = np.fft.rfftfreq(4096, 1.0 / SR)
        f_start = float(hz_s[np.argmax(s0 * ((hz_s >= 80.0) & (hz_s <= 6000.0)))])
        f_end = float(hz_s[np.argmax(s1 * ((hz_s >= 60.0) & (hz_s <= 6000.0)))])
    else:
        f_start = dom_hz
        f_end = dom_hz

    rms_w = float(np.sqrt(np.mean(w ** 2))) + 1e-10
    crest_db = float(20.0 * np.log10((abs(w).max() + 1e-10) / rms_w))
    return (dur_ms, d20_ms, dom_hz, f_start, f_end, centroid, low_pct, mid_pct, high_pct, crest_db)


def main(root):
    groups = defaultdict(list)
    for path in sorted(root.rglob("*")):
        if path.suffix.lower() not in {".wav", ".ogg", ".flac", ".mp3"} or not path.is_file():
            continue
        parts = path.relative_to(root).parts
        if len(parts) < 3:
            continue
        try:
            groups[(parts[0], parts[1])].append(measure(path))
        except Exception as exc:
            print(f"SKIP {path}: {exc}", file=sys.stderr)

    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow([
        "source", "group", "count",
        "dur_ms", "d20_ms", "dom_hz", "f_start_hz", "f_end_hz",
        "centroid_hz", "low_pct", "mid_pct", "high_pct", "crest_db"
    ])
    for (source, group), rows in sorted(groups.items()):
        med = np.median(np.array(rows), axis=0)
        out.writerow([source, group, len(rows), *[round(float(v), 2) for v in med]])


if __name__ == "__main__":
    main(Path(sys.argv[1]))
