"""Join MeasureEngines CSV to the project's external reference medians. No audio repair."""
import csv
from collections import Counter, defaultdict
from pathlib import Path
from statistics import median
import sys

DOCS = Path(__file__).resolve().parents[2] / "docs"
ROLES = dict(zip("KICK SNARE CLOSED_HAT OPEN_HAT CLAP TOM CYMBAL RIMSHOT SHAKER PERC COWBELL".split(),
                 "BD SD CH OH CP TM CY RM SH PC CB".split()))


def read(path):
    with open(path, encoding="utf-8-sig", newline="") as stream:
        yield from csv.DictReader(stream)


def references():
    for engine, filename in (("VA", "va-genre-medians"), ("HYB", "hyb-reference-medians"),
                             ("FM", "fm-old-reference-medians"), ("ADD", "add-reference-medians")):
        for row in read(DOCS / (filename + ".csv")):
            if int(row["n"]) < 4 or row.get("engine", engine) != engine:
                continue
            key = engine, row.get("genre", row.get("profile")), row.get("role", "*")
            yield key, float(row["t95_ms"])


def scores(path):
    banks = defaultdict(list)
    durations = defaultdict(list)
    for row in read(path):
        engine, genre = row["engine"], row["genre"]
        banks[engine, genre, row.get("seed", "404")].append(row)
        role = "*" if engine == "ADD" else ROLES.get(row["voice"])
        durations[engine, genre, role].append(float(row["t95_ms"]))
    for label, pads in banks.items():
        counts = Counter(p.get("hash") for p in pads)
        if len(pads) != 16 or len({p["pad"] for p in pads}) != 16:
            print("Incomplete bank", label, file=sys.stderr)
        for p in pads:
            if (int(p["peak"]) == 0 or int(p.get("edge", 0)) > 512 or int(p.get("rail_samples", 0)) > 2
                    or (p.get("hash") and counts[p["hash"]] > 1)):
                print("Review", label, p["pad"], p["voice"], file=sys.stderr)
    return {k: median(v) for k, v in durations.items()}


if __name__ == "__main__":
    before, after = map(scores, sys.argv[1:3])
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["engine", "genre", "role", "reference_t95_ms", "before_ms", "after_ms"])
    for key, target in sorted(references()):
        if key in before and key in after:
            writer.writerow([*key, target, round(before[key], 2), round(after[key], 2)])
