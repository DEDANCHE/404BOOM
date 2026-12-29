"""Print MLT reference medians for local SOURCE/GROUP/... one-shots. Requires NumPy and FFmpeg."""
import csv
from collections import defaultdict
from pathlib import Path
import subprocess
import sys

import numpy as np


def measure(path):
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-nostdin", "-i", str(path),
        "-ac", "1", "-ar", "24000", "-f", "f32le", "pipe:1"
    ])
    x = np.frombuffer(raw, "<f4").astype(float)
    if not x.size or not np.isfinite(x).all() or not np.any(x):
        raise ValueError(f"Invalid signal: {path}")
    x = x[np.argmax(abs(x) > .05 * abs(x).max()):]
    if len(x) < 960:
        raise ValueError(f"Too short: {path}")
    rms = np.sqrt(np.mean(x[:len(x) // 240 * 240].reshape(-1, 240) ** 2, axis=1))
    db = 20 * np.log10(1e-10 + rms / rms.max())
    crossings = np.flatnonzero(np.convolve((db < -20).astype(int), np.ones(4), "valid") >= 4)
    if not crossings.size:
        raise ValueError(f"No sustained D20 crossing: {path}")

    def spectrum(y):
        return abs(np.fft.rfft(y * np.hanning(len(y)), 8192)) ** 2

    hz = np.fft.rfftfreq(8192, 1 / 24000)
    dominant = hz[np.argmax(spectrum(x[480:4080]) * (hz > 50))]
    power = spectrum(x[:960])
    high = 100 * power[hz > max(2000, 2 * dominant)].sum() / power.sum()
    return dominant, 10 * crossings[0], high, 10 * np.argmax(rms)


def main(root):
    groups = defaultdict(list)
    for path in sorted(root.rglob("*")):
        if path.suffix.lower() not in {".wav", ".aiff", ".aif", ".mp3", ".flac"} or not path.is_file():
            continue
        parts = path.relative_to(root).parts
        if len(parts) < 3:
            raise ValueError("Expected SOURCE/GROUP/file")
        groups[parts[0], "/".join(parts[1:-1])].append(measure(path))
    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow("source,group,count,dominant_hz_low,dominant_hz_mid,dominant_hz_high,d20_ms_low,d20_ms_mid,d20_ms_high,d20_ms_all,hf_pct_all,peak_ms_all".split(","))
    for (source, group), rows in groups.items():
        data = np.array(sorted(rows))
        if len(rows) < 3:
            raise ValueError(f"Need three or more hits for {group}")
        thirds = np.array([np.median(part, axis=0) for part in np.array_split(data, 3)])
        out.writerow([source, group, len(rows), *thirds[:, 0].round(1), *thirds[:, 1],
                      *np.median(data, axis=0)[1:].round(2)])


if __name__ == "__main__":
    main(Path(sys.argv[1]))
