# Roland TR-626 ROM extraction

`extract.py` exports the TR-626's 30 samples as mono, unsigned 8-bit PCM WAVs at
25,000 Hz. It uses the original ROM bytes directly: no normalization, effects,
or resampling. Each output directory also contains `manifest.csv` with the ROM
offsets, frame counts, and hashes.

Run it on the supplied ZIP, which contains both the raw and unscrambled ROMs:

```sh
python3 tools/tr626/extract.py Roland_TR-626_Sound_Rom_1.zip tr626-wav
```

The script verifies that applying the raw-ROM transform reproduces the
unscrambled ROM in the ZIP. A standalone `.bin` can also be converted with an
explicit layout:

```sh
python3 tools/tr626/extract.py TR-626_Sound_Rom.bin tr626-wav --layout raw
python3 tools/tr626/extract.py TR-626_Sound_Rom_UnScrambled.bin tr626-wav --layout plain
```

The raw-ROM transform swaps address lines 6 and 8, then restores the paired
and cymbal sample banks to linear sample order. The format, rate, address map,
and transformation follow the public analysis in
[MrHighMan's ROM sample map](https://github.com/B0ss-M/MrHighMan/blob/641cfd59aaa57d7b22d510ae92440e5884795bef/tests/gen_drum_roms.py#L34-L40)
and [TR-626 transform and sample table](https://github.com/B0ss-M/MrHighMan/blob/641cfd59aaa57d7b22d510ae92440e5884795bef/tests/gen_drum_roms.py#L112-L131).

Run the focused tests with:

```sh
python3 tools/tr626/test_extract.py
```
