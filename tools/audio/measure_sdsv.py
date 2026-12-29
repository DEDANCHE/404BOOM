"""Measure the Simmons SDS5 ZIP or a directory of 48 kHz mono s16le renders."""
from collections import defaultdict
from pathlib import Path
import hashlib
import io
import re
import sys
import warnings
import zipfile

import numpy as np
from scipy.io import wavfile


def metrics(x, rate):
    x = x.astype(float)
    if x.ndim > 1:
        x = x.mean(axis=1)
    x -= np.median(x)
    x /= max(abs(x).max(), 1e-10)
    x = x[np.argmax(abs(x) >= .02):]
    block = round(.005 * rate)
    rms = np.sqrt(np.mean(x[:len(x)//block*block].reshape(-1, block)**2, axis=1))
    end = np.flatnonzero(rms >= rms.max() * .1)[-1] + 1

    def peak(start, stop):
        y = x[round(start * rate):round(stop * rate)]
        if len(y) < rate * .012 or abs(y).max() < .01:
            return np.nan
        spectrum = abs(np.fft.rfft(y * np.hanning(len(y)), n=rate))
        return 30 + spectrum[30:12000].argmax()

    y = x[:rate//5]
    power = abs(np.fft.rfft(y))**2
    hf = power[np.fft.rfftfreq(len(y), 1/rate) >= 5000].sum() / power.sum()
    return rms.argmax()*block*1000/rate, end*block*1000/rate, peak(0, .035), peak(.055, .125), hf*100


def groups(path):
    if path.is_dir():
        for file in sorted(path.glob("*.pcm")):
            style, pad, seed = file.stem.split("-")
            yield f"{style}-{int(pad)+1:02d}", metrics(np.fromfile(file, dtype="<i2"), 48000)
        return
    seen = set()
    with zipfile.ZipFile(path) as archive:
        for item in archive.infolist():
            name = Path(item.filename)
            if name.suffix.lower() != ".wav" or name.parent.name == "sds5_misc":
                continue
            with warnings.catch_warnings():
                warnings.filterwarnings("ignore", "Chunk .non-data. not understood", wavfile.WavFileWarning)
                rate, x = wavfile.read(io.BytesIO(archive.read(item)))
            key = (rate, x.shape, hashlib.sha256(x.tobytes()).digest())
            if key in seen:
                continue
            seen.add(key)
            family = re.sub(r"\d+$", "", name.stem).strip().split(" ")[0]
            yield family.replace("BassDrumrum", "Kick"), metrics(x, rate)


if __name__ == "__main__":
    data = defaultdict(list)
    for group, values in groups(Path(sys.argv[1])):
        data[group].append(values)
    print("group,count,peak_ms,end20_ms,early_hz,body_hz,hf_pct")
    for name, rows in sorted(data.items()):
        medians = [round(float(np.nanmedian(c)), 2) if np.isfinite(c).any() else ""
                   for c in zip(*rows)]
        print(name, len(rows), *medians, sep=",")
