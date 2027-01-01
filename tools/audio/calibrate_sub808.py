#!/usr/bin/env python3
"""Derive bounded Sub808 patch adjustments from external and synthetic medians."""
import csv
from pathlib import Path
import sys


def clamp(value, lower, upper):
    return max(lower, min(upper, value))


def ratio(target, current, fallback=1.0):
    return target / current if current > 1e-12 else fallback


def main(reference_path, synthetic_path):
    with reference_path.open(encoding="utf-8", newline="") as ref_file:
        reference = {row["genre"]: row for row in csv.DictReader(ref_file)}
    with synthetic_path.open(encoding="utf-8", newline="") as syn_file:
        synthetic = {row["genre"]: row for row in csv.DictReader(syn_file)}
    rows = []
    for genre, current in synthetic.items():
        external = reference[genre]
        evidence = external["evidence"]
        if evidence == "none":
            rows.append([
                genre, evidence, 0, "", "", 1.0, "", "", 1.0, 1.0, 0.0
            ])
            continue
        ref_d20 = float(external["d20_ms"])
        cur_d20 = float(current["d20_ms"])
        ref_centroid = float(external["centroid_hz"])
        cur_centroid = float(current["centroid_hz"])
        ref_mid = float(external["mid_120_1200_pct"])
        cur_mid = float(current["mid_120_1200_pct"])
        ref_crest = float(external["crest_db"])
        cur_crest = float(current["crest_db"])

        decay_scale = clamp(ratio(ref_d20, cur_d20) ** 0.30, 0.75, 1.35)
        tone_scale = clamp(ratio(ref_centroid, cur_centroid) ** 0.35, 0.78, 1.22)
        harmonic_scale = clamp(ratio(ref_mid, cur_mid, 1.0) ** 0.20, 0.80, 1.25)
        drive_delta = clamp((cur_crest - ref_crest) * 0.018, -0.06, 0.08)
        rows.append([
            genre, evidence, int(external["sample_count"]),
            round(ref_d20, 3), round(cur_d20, 3), round(decay_scale, 4),
            round(ref_centroid, 3), round(cur_centroid, 3), round(tone_scale, 4),
            round(harmonic_scale, 4), round(drive_delta, 4)
        ])

    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow([
        "genre", "evidence", "sample_count",
        "reference_d20_ms", "synthetic_d20_ms", "decay_scale",
        "reference_centroid_hz", "synthetic_centroid_hz", "tone_scale",
        "harmonic_scale", "drive_delta"
    ])
    writer.writerows(rows)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: calibrate_sub808.py REFERENCE.csv SYNTHETIC.csv")
    main(Path(sys.argv[1]), Path(sys.argv[2]))
