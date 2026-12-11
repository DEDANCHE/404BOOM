"""Rank the seven OLD synth banks against their bundled references at DAC input rate."""

import argparse

import numpy as np

import calibrate_old_synth as cal


def references():
    for vid, stem, label, family, clock, partials in cal.DMX_VOICES:
        ref, rate = cal.load_dmx(stem)
        yield "dmx", vid, label, cal.trim_leading_silence(ref, clock or rate), family, partials, cal.companded_8bit
    for vid, stem, label, _, family, recorded, partials in cal.LM2_VOICES:
        ref, _ = cal.load_lm2(stem, recorded)
        quantize = cal.quantize_lm2_recorded if recorded else cal.companded_8bit
        yield "lm2", vid, label, ref, family, partials, quantize
    for vid, stem, label, _, family, partials in cal.DRUMTRAKS_VOICES:
        yield "drumtraks", vid, label, cal.load_drumtraks(stem), family, partials, cal.companded_8bit
    for vid, label, bank, start, length, _, family, _, _, partials in cal.SP12_VOICES:
        yield "sp12", vid, label, cal.load_sp12(bank, start, length), family, partials, cal.quantize_sp12_12bit
    for vid, folder, stem, family in cal.drumulator_voices():
        yield "drumulator", vid, f"{folder}/{stem}", cal.load_drumulator(folder, stem), family, 16, cal.quantize_drumulator_mulaw
    for vid, stem, label, family, partials in cal.TR505_VOICES:
        yield "tr505", vid, label, cal.load_tr505(stem), family, partials, cal.quantize_tr505
    for vid, stem, label, family, partials in cal.TR626_VOICES:
        yield "tr626", vid, label, cal.load_tr626(stem), family, partials, cal.quantize_tr626


def refine(model, ref, family, partials, quantize, before, temporal=False):
    clock = model["clock"]
    best, errors = model, before
    ref_energy = np.dot(ref, ref)

    def energy_error(signal):
        return abs(10 * np.log10(max(np.dot(signal, signal), 1e-12) / ref_energy))

    energy_limit = max(1.0, energy_error(quantize(cal.synth(model))))

    def consider(candidate):
        nonlocal best, errors
        signal = quantize(cal.synth(candidate))
        if energy_error(signal) > energy_limit:
            return
        result = cal.scores(ref, signal, clock)
        if all(a <= b for a, b in zip(result, before)) and sum(result) < sum(errors) - 0.001:
            best, errors = candidate, result

    def shift(codes, steps):
        return np.where(codes == cal.SILENT_CODE, cal.SILENT_CODE, np.clip(codes + steps, 0, 254))

    if temporal:
        frame_times = cal.frame_positions(len(ref), clock) / clock
        for start, end in ((0.0, 0.015), (0.015, 0.045), (0.045, 0.12), (0.12, np.inf)):
            frames = (frame_times >= start) & (frame_times < end)
            if not frames.any():
                continue
            for component in ("partials", slice(0, 10), slice(10, 21), slice(21, cal.BANDS)):
                base = best
                for steps in (-8, -4, -2, 2, 4, 8):
                    candidate = dict(base)
                    if component == "partials":
                        candidate["partials"] = [
                            dict(p, amp=np.where(frames, shift(p["amp"], steps), p["amp"]))
                            for p in base["partials"]
                        ]
                    else:
                        candidate["noise"] = base["noise"].copy()
                        region = base["noise"][component]
                        candidate["noise"][component] = np.where(frames, shift(region, steps), region)
                    consider(candidate)
        return best, errors

    for count in (max(12, partials + 4), max(20, partials + 8)):
        base = cal.analyse(ref, clock, count, model["seed"], family)
        for blend in (0.0, 0.5, 1.0):
            candidate = cal.fit_noise(dict(base), ref, quantize, blend=blend)
            onset, gains = candidate["transient"]
            candidate["transient"] = onset, np.round(gains, 5)
            consider(candidate)

    noise_regions = (slice(0, 10), slice(10, 21), slice(21, cal.BANDS))
    for component in ("partials", "noise", "transient", *noise_regions):
        base = best
        for steps in (-8, -4, -2, 2, 4, 8):
            candidate = dict(base)
            if component == "partials":
                candidate["partials"] = [dict(p, amp=shift(p["amp"], steps)) for p in base["partials"]]
            elif component == "noise":
                candidate["noise"] = shift(base["noise"], steps)
            elif isinstance(component, slice):
                candidate["noise"] = base["noise"].copy()
                candidate["noise"][component] = shift(base["noise"][component], steps)
            else:
                onset, gains = base["transient"]
                candidate["transient"] = onset, np.round(gains * 10 ** (-steps / 40), 5)
            consider(candidate)
    return best, errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--top", type=int, default=14, help="number of largest combined errors to examine")
    parser.add_argument("--apply", action="store_true", help="write accepted changes to the complete model files")
    parser.add_argument("--temporal", action="store_true", help="adjust partial and noise gains by time region")
    args = parser.parse_args()
    banks = {}
    cases = []
    for machine, vid, label, ref, family, partials, quantize in references():
        path = cal.RES / "synth" / f"{machine}.osm"
        if machine not in banks:
            banks[machine] = dict(cal.read_models(path, machine.upper()))
        model = banks[machine][vid]
        if model["length"] != len(ref):
            raise ValueError(f"{machine} {vid}: reference length mismatch")
        errors = cal.scores(ref, quantize(cal.synth(model)), model["clock"])
        cases.append((errors, machine, vid, label, ref, family, partials, quantize))
        cal._NOISE.clear()

    for machine, models in banks.items():
        scores = [case[0] for case in cases if case[1] == machine]
        if len(scores) != len(models):
            raise ValueError(f"{machine}: incomplete audit")
        print(f"{machine:10} {len(scores):3} voices; mean envelope/spectrum dB {np.mean(scores, axis=0)}")

    changed = set()
    improved = 0
    ranked = sorted(cases, key=lambda case: sum(case[0]), reverse=True)
    print("machine       id voice                       envelope dB       spectrum dB")
    for before, machine, vid, label, ref, family, partials, quantize in ranked[:args.top]:
        after = before
        if args.apply:
            old = banks[machine][vid]
            candidate, after = refine(old, ref, family, partials, quantize, before, temporal=args.temporal)
            if candidate is not old:
                changed.add(machine)
                improved += 1
                banks[machine][vid] = candidate
            cal._NOISE.clear()
        print(f"{machine:10} {vid:4} {label:27} {before[0]:.3f} -> {after[0]:.3f}   {before[1]:.3f} -> {after[1]:.3f}")
    if args.apply:
        for machine in sorted(changed):
            cal.write_models(cal.RES / "synth" / f"{machine}.osm", machine.upper(), banks[machine].items())
        print(f"Improved voices: {improved}/{min(args.top, len(cases))}")


if __name__ == "__main__":
    main()
