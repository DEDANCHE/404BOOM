#!/usr/bin/env python3
"""Measure CC0 808/bass one-shots for Sub808Genre calibration.

Audio stays outside the repository. The output contains numerical medians plus source counts only.
"""
import csv
import fnmatch
import hashlib
import json
from pathlib import Path
import subprocess
import sys

import numpy as np


SR = 48_000
AUDIO_SUFFIXES = {".wav", ".aif", ".aiff", ".flac", ".mp3", ".ogg"}


def band_pct(power, hz, lo, hi):
    total = power.sum()
    if total <= 1e-20:
        return 0.0
    return float(100.0 * power[(hz >= lo) & (hz < hi)].sum() / total)


def decode(path):
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-nostdin", "-protocol_whitelist", "file", "-i", str(path),
        "-ac", "1", "-ar", str(SR), "-f", "f32le", "pipe:1"
    ], timeout=30)
    samples = np.frombuffer(raw, dtype="<f4").astype(np.float64)
    if samples.size == 0 or not np.isfinite(samples).all() or not np.any(samples):
        raise ValueError(f"invalid or silent signal: {path}")
    return samples


def sustained_crossing(block_db, threshold_db, count, start):
    below = np.convolve((block_db[start:] < threshold_db).astype(int), np.ones(count), "valid") >= count
    indices = np.flatnonzero(below)
    return float(10 * (start + indices[0])) if indices.size else float(10 * len(block_db))


def measure(path):
    samples = decode(path)
    peak = float(np.max(np.abs(samples)))
    onset = int(np.argmax(np.abs(samples) > 0.05 * peak))
    samples = samples[onset:]
    if len(samples) < SR // 10:
        raise ValueError(f"too short: {path}")

    hop = SR // 100
    block_count = len(samples) // hop
    blocks = samples[:block_count * hop].reshape(block_count, hop)
    block_rms = np.sqrt(np.mean(blocks * blocks, axis=1))
    block_peak = max(float(block_rms.max()), 1e-10)
    block_db = 20.0 * np.log10((block_rms + 1e-10) / block_peak)
    peak_block = int(np.argmax(block_rms))

    window_150 = samples[:min(len(samples), SR * 150 // 1000)]
    window_30 = samples[:min(len(samples), SR * 30 // 1000)]
    spectral_150 = np.abs(np.fft.rfft(window_150 * np.hanning(len(window_150)), 8192)) ** 2
    spectral_30 = np.abs(np.fft.rfft(window_30 * np.hanning(len(window_30)), 4096)) ** 2
    hz = np.fft.rfftfreq(8192, 1.0 / SR)
    hz_attack = np.fft.rfftfreq(4096, 1.0 / SR)
    audible_mask = (hz >= 20.0) & (hz <= 12_000.0)
    audible_power = spectral_150 * audible_mask
    dominant_mask = (hz >= 20.0) & (hz <= 180.0)
    centroid = float((hz * audible_power).sum() / (audible_power.sum() + 1e-20))
    dominant = float(hz[np.argmax(spectral_150 * dominant_mask)])
    rms_150 = float(np.sqrt(np.mean(window_150 * window_150))) + 1e-12
    crest = float(20.0 * np.log10((np.max(np.abs(window_150)) + 1e-12) / rms_150))
    return (
        len(samples) * 1000.0 / SR,
        sustained_crossing(block_db, -10.0, 2, peak_block),
        sustained_crossing(block_db, -20.0, 4, peak_block),
        10.0 * peak_block,
        dominant,
        centroid,
        band_pct(audible_power, hz, 20.0, 120.0),
        band_pct(audible_power, hz, 120.0, 1_200.0),
        band_pct(audible_power, hz, 1_200.0, 12_000.0),
        band_pct(spectral_30, hz_attack, 2_000.0, 12_000.0),
        crest,
        20.0 * np.log10(rms_150),
    )


def matched_files(root, patterns):
    files = []
    for path in root.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in AUDIO_SUFFIXES:
            continue
        relative = path.relative_to(root).as_posix()
        if any(fnmatch.fnmatch(relative.lower(), pattern.lower()) for pattern in patterns):
            files.append(path)
    unique = {}
    for path in files:
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        unique.setdefault(digest, path)
    return sorted(unique.values())


def main(root, manifest_path):
    if manifest_path == Path("-"):
        directories = sorted(path.name for path in root.iterdir() if path.is_dir())
        manifest = {
            "genres": [
                {
                    "genre": name,
                    "evidence": "synthetic",
                    "patterns": [f"{name}/*.wav"]
                }
                for name in directories
            ]
        }
    else:
        marker = root / ".manifest.sha256"
        if marker.is_symlink() or not marker.is_file():
            raise RuntimeError("Reference generation marker is missing or invalid; run fetch_sub808_references.py.")
        expected = hashlib.sha256(manifest_path.read_bytes()).hexdigest()
        actual = marker.read_text(encoding="ascii").strip()
        if actual != expected:
            raise RuntimeError("Reference generation does not match the requested manifest.")
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    rows = []
    for genre in manifest["genres"]:
        files = matched_files(root, genre["patterns"])
        if genre["evidence"] == "none":
            rows.append([genre["genre"], "none", 0, 0, "", "", "", "", "", "", "", "", "", "", "", "", ""])
            continue
        required_count = 1 if genre["evidence"] == "synthetic" else 2
        if len(files) < required_count:
            raise RuntimeError(f"{genre['genre']} matched only {len(files)} files: {genre['patterns']}")
        measured = []
        valid_archives = set()
        for path in files:
            try:
                measured.append(measure(path))
                valid_archives.add(path.relative_to(root).parts[0])
            except Exception as error:
                print(f"SKIP {path}: {error}", file=sys.stderr)
        if len(measured) < required_count:
            raise RuntimeError(f"{genre['genre']} has only {len(measured)} valid measurements")
        med = np.median(np.array(measured), axis=0)
        patterns = " + ".join(genre["patterns"])
        rows.append([
            genre["genre"], genre["evidence"], len(measured), len(valid_archives),
            patterns,
            *[round(float(value), 3) for value in med],
        ])

    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow([
        "genre", "evidence", "sample_count", "archive_count", "selection",
        "duration_ms", "d10_ms", "d20_ms", "peak_ms", "dominant_hz", "centroid_hz",
        "low_20_120_pct", "mid_120_1200_pct", "high_1200_12000_pct",
        "hf_attack_pct", "crest_db", "rms_150_dbfs"
    ])
    writer.writerows(rows)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(
            "Usage: measure_sub808.py EXTRACTED_ROOT docs/sub808-reference-map.json\n"
            "       measure_sub808.py RENDERED_ROOT -"
        )
    main(Path(sys.argv[1]), Path(sys.argv[2]))
