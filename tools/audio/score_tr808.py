"""Score the 16 factory pads against dry WAVs, without embedding reference audio.

Usage: python tools/audio/score_tr808.py renders references --set fischer
RenderVaAudit.java writes mono signed little-endian 16-bit PCM at 48 kHz,
named 0.pcm–15.pcm. Run it with the app runtime, core module and Kotlin JARs.
Run with --set jones for the independent Sunshine Jones recordings.
Dependencies: numpy and scipy.
"""

import argparse
import csv
import warnings
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.ndimage import uniform_filter1d
from scipy.signal.windows import tukey


VOICES = (
    "Low Conga", "Mid Conga", "Bass Drum", "Snare Drum", "Closed Hat", "Maracas",
    "Open Hat", "Rim Shot", "Hand Clap", "Low Tom", "High Tom", "Cowbell",
    "High Conga", "Clave", "Mid Tom", "Cymbal",
)
FISCHER = (
    "LC50", "MC50", "BD5050", "SD5050", "CH", "MA", "OH50", "RS", "CP", "LT50",
    "HT50", "CB", "HC50", "CL", "MT50", "CY5050",
)
JONES = tuple(
    "TR808 " + name for name in (
        "CONGA LO", "CONGA MID", "KICK 5", "SNARE 4", "HAT 1", "MARACA", "HAT 4",
        "RIM", "CLAP", "TOM LO", "TOM HI", "COWBELL", "CONGA HI", "CLAVE", "TOM MID",
        "CYMBAL",
    )
)
PITCH_BANDS = (
    (140, 240), (220, 350), (35, 75), (130, 300), None, None, None, (380, 650),
    None, (60, 115), (125, 245), (460, 1050), (315, 500), (1950, 3200),
    (90, 175), None,
)
BANDS_HZ = np.array([45, 70, 105, 160, 240, 360, 540, 810, 1220, 1830,
                     2750, 4100, 6150, 9200, 13800, 18000])
FFT_SIZE = 32768


def align(samples, rate):
    samples = np.asarray(samples, dtype=np.float64)
    if samples.ndim == 2:
        samples = samples.mean(axis=1)
    if samples.size == 0 or not np.isfinite(samples).all():
        raise ValueError("Empty or non-finite audio")
    samples -= np.median(samples[-max(1, rate // 100):])
    envelope = uniform_filter1d(samples ** 2, size=max(1, round(rate * .001)))
    active = np.flatnonzero(envelope > envelope.max() * .0001)
    if not active.size:
        raise ValueError("Silent audio")
    return samples[active[0]:]


def spectrum(samples, rate, ms):
    audio = samples[:round(rate * ms / 1000)]
    audio = audio - np.mean(audio)
    power = np.abs(np.fft.rfft(audio * tukey(audio.size, .12), FFT_SIZE)) ** 2
    hz = np.fft.rfftfreq(FFT_SIZE, 1 / rate)
    audible = (hz >= 20) & (hz <= 18000)
    hz, power = hz[audible], power[audible]
    centers = np.arange(len(BANDS_HZ))
    position = np.interp(np.log(hz), np.log(BANDS_HZ), centers)
    lower = position.astype(np.int64)
    upper = np.minimum(lower + 1, centers[-1])
    share = position - lower
    bands = np.bincount(lower, power * (1 - share), minlength=len(centers))
    bands += np.bincount(upper, power * share, minlength=len(centers))
    total = bands.sum()
    if total <= 0:
        raise ValueError(f"No measurable spectrum in the first {ms} ms")
    return hz, power, bands / total


def features(raw, rate, pitch_band):
    audio = align(raw, rate)
    energy = np.cumsum(audio ** 2)
    times = np.searchsorted(energy, energy[-1] * np.array([.1, .5, .9])) * 1000 / rate
    _, _, attack_bands = spectrum(audio, rate, 18)
    hz, power, body_bands = spectrum(audio, rate, 180)
    if pitch_band is None:
        frequency = float(hz @ power / power.sum())
    else:
        window = (hz >= pitch_band[0]) & (hz <= pitch_band[1])
        frequency = hz[window][np.argmax(power[window])]
    return times, frequency, attack_bands, body_bands


def ratio(a, b):
    return np.minimum(a, b) / np.maximum(a, b)


def compare(render, reference, pitched):
    times, hz, attack_bands, body_bands = render
    ref_times, ref_hz, ref_attack, ref_body = reference
    # The 2 ms floor keeps onset alignment below the analysis window from dominating.
    attack = np.mean(ratio(times[:2] + 2.0, ref_times[:2] + 2.0))
    decay = ratio(times[2], ref_times[2])
    # One semitone of pitch error gives about 79 points for the pitch criterion.
    tuning = ratio(hz, ref_hz) ** (4 if pitched else 1)
    timbre = (np.sqrt(attack_bands * ref_attack).sum() + np.sqrt(body_bands * ref_body).sum()) / 2
    return 100 * np.array([attack, decay, tuning, timbre])


def main(voices=VOICES, pitch_bands=PITCH_BANDS, reference_sets=None, description=__doc__):
    if reference_sets is None:
        reference_sets = {"fischer": FISCHER, "jones": JONES}
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("renders", type=Path)
    parser.add_argument("references", type=Path)
    parser.add_argument("--set", choices=reference_sets, required=True)
    parser.add_argument("--csv", type=Path)
    args = parser.parse_args()
    files = reference_sets[args.set]
    rows = []
    with warnings.catch_warnings():
        # Some Fischer files have a single trailing padding byte missing.
        warnings.filterwarnings("ignore", message="Reached EOF prematurely")
        for i, (voice, filename, pitch_band) in enumerate(zip(voices, files, pitch_bands, strict=True)):
            if filename is None:
                print(f"{i + 1:2} {voice:19} no comparable recording")
                continue
            rate, reference = wavfile.read(args.references / f"{filename}.wav")
            render = np.fromfile(args.renders / f"{i}.pcm", dtype="<i2")
            if np.any((render == -32768) | (np.abs(render.astype(np.int32)) >= 32767)):
                raise ValueError(f"{voice}: full-scale samples in the render")
            scores = compare(features(render, 48000, pitch_band),
                             features(reference, rate, pitch_band), pitch_band is not None)
            rows.append([i + 1, voice, filename, *np.round(scores, 2), round(scores.mean(), 2)])
    print(f"{'Pad / voice':22} {'Attack':>7} {'Decay':>7} {'Tuning':>7} {'Timbre':>7} {'Score':>7}")
    for pad, voice, _, *scores in rows:
        print(f"{pad:2} {voice:19} " + " ".join(f"{score:7.2f}" for score in scores))
    average = np.mean([row[-1] for row in rows])
    print(f"{args.set}: {average:.2f}/100 across {len(rows)} pads")
    if args.csv:
        with args.csv.open("w", encoding="utf-8", newline="") as out:
            writer = csv.writer(out)
            writer.writerow(["pad", "voice", "reference", "attack", "decay", "tuning", "timbre", "score"])
            writer.writerows(rows)


if __name__ == "__main__":
    main()
