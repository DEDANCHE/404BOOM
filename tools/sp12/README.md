# SP-12 EPROM decoder

> **Note:** 404BOOM now bundles the 6 authentic 32 KB factory EPROMs directly under `app/src/main/resources/old/sp12/` (`SP12LS12.bin`, `SP12LS34.bin`, `SP12MS1.bin`–`SP12MS4.bin`), decoded natively at 12-bit / 26,042 Hz (even=low nibble, odd=high nibble) in `Sp12SampleBank.kt`. The Python utilities below remain optional offline tools.

```bash
python3 tools/sp12/eprom_to_wav.py \
  SP12LS12.bin SP12LS34.bin SP12MS1.bin SP12MS2.bin SP12MS3.bin SP12MS4.bin \
  --output sp12_wavs \
  --rate 26040
```

The tool accepts a ZIP, directory or individual `.bin`/`.rom` file. It emits candidate 16-bit WAV files for:

- 8-bit linear
- 8-bit `mu-law`
- 8-bit `a-law`
- 16-bit words with 12-bit right or left alignment
- packed 12-bit words, little-endian or big-endian
- silent-boundary segments for each candidate

The best first result is selected visually by listening or spectrally by checking `manifest.json`; the decoder never modifies the original ROM dump.

# Private factory-sounds extraction

```bash
python3 tools/sp12/extract_factory_sounds.py \
  --source /path/to/factory_sounds.js \
  --output private/sp12
```

Use `--download` instead of `--source` to fetch the source file before extracting.
This creates 24 mono 26,042 Hz WAVs plus `manifest.json`; it does not copy ROM data
into `app/src/main/resources` or the distributed app assets.
