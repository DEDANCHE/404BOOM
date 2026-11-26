# 404BOOM

404BOOM is an Android drum and percussion synthesizer and companion app for the **Roland SP-404MKII**. Generate playable 16-pad kits at 48 kHz, build your own banks from synthesized or imported sounds, and export them as WAV files or send them to the sampler over USB.

## Get started

1. Open `[ENG1]` or `[ENG2]` for an engine kit, or `[ENG3]` for a bank dedicated to a particular instrument. Choose a genre where available.
2. Play the pads and collect sounds from different banks in `[PADS]`. Use `[+IMP WAV]` to add an audio file, `[BLEND]` to combine two pads, or `[SD PULL]` to read an existing SP-404MKII sample bank from accessible SD storage.
3. Save kits in the User Kit Vault, or use `[OPT]` → **EXPORT MODE** and then **EXPORT** to send a kit to the sampler or save it as files.

## Engines and instrument banks

| Group | Tabs |
| --- | --- |
| `[ENG1]` | `[VA]` virtual analog drums, `[FM]` FM percussion, `[MDL]` modal resonators, `[ADD]` additive synthesis, `[808]` tuned sub-bass, `[CHP]` chiptune percussion |
| `[ENG2]` | `[PRC]` membrane percussion, `[LAT]` Latin percussion, `[AFR]` African percussion, `[ASI]` Asian percussion and gamelan, `[MLT]` physical-modeled wooden mallet bars (Marimba, Xylophone, Balafon with mirliton buzz), `[SFX]` Battle FX (SFX2), including its independent NJD siren |
| `[ENG3]` | Dedicated 16-pad instrument banks listed below |

| Bank | Pads |
| --- | --- |
| `[BD]` | 16 bass drums and kicks |
| `[SN]` | 16 snares |
| `[CB]` | 8 cowbells followed by 8 agogôs |
| `[HH]` | 16 closed, open and pedal hi-hats |
| `[CUI]` | 16 cuíca articulations |
| `[CLG]` | 8 claves followed by 8 güiros |

`[BD]`, `[SN]`, `[CB]` and `[HH]` use the cross-engine `ANY` genre pool to select sounds that match the bank's instrument family.

## Export to the SP-404MKII

| Export mode | Destination | Workflow |
| --- | --- | --- |
| `DIRECT BANK SMP` | Internal storage on the sampler | Connect by USB and grant Android USB access. In `[OPT]`, set **TARGET PROJECT** to the project already active on the sampler. In **EXPORT**, enable **USB 404 BANKS** and select the destination bank. Destination pads must be empty. |
| `USB SD /IMPORT` | SD card inserted in the sampler | Connect by USB, enable **USB TO SP-404 SD /IMPORT** in **EXPORT**, and choose a bank label. 404BOOM writes a folder of 48 kHz, 16-bit WAV files under `/IMPORT`. Assign the sounds to pads using the sampler's import menu. |
| `LOCAL SD / FILES` | A location selected in Android | Choose a ZIP archive or a folder of WAV files. For a folder export to a card connected to Android, open or create `IMPORT` on that card, then tap **Use this folder**. For a ZIP export, extract the files into `IMPORT` before importing them on the sampler. |

From the sampler's top screen, hold **SHIFT** and press **pad 14**, then select **SAMPLE** to import audio from the SD card. For this workflow, select **16-bit PCM** in 404BOOM. Local WAV export also supports 24-bit PCM at 96 kHz (native high-resolution procedural rendering where supported; imported audio may require resampling), with mono or stereo output. [Roland sample import guide](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7958977178537867.html)

If Android disables **Use this folder** at the root of the SD card, open the `IMPORT` subfolder and select it there. Android 11 and later can restrict root selection for some SD cards. [Android storage picker documentation](https://developer.android.com/training/data-storage/shared/documents-files#document-tree-access)

USB MIDI live triggering is controlled separately under `[OPT]` → **USB MIDI LIVE**.

## Build from source

Open the repository in Android Studio. Install Android SDK 35, NDK `27.2.12479018`, CMake `3.22.1` and a JDK 21 toolchain. The app requires Android 8.0 (API 26) or later.

Run `./gradlew assembleDebug` on Linux or macOS, or `gradlew.bat assembleDebug` on Windows.

## Credits

Thanks to **TuscanPL and the [SparkyMK2 contributors](https://github.com/TuscanPL/SparkyMK2)** for documenting the SP-404MKII USB CDC transport, file commands and `.SMP` sample format. Their protocol research informed 404BOOM's direct USB export implementation. [Transport notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/01-transport.md) · [File and sample format notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/02-files.md)

## License

Copyright © 2026 DEDANCHE.

404BOOM is licensed under the [GNU Affero General Public License v3.0 only](LICENSE) (`AGPL-3.0-only`).

SFX2 is the active sound-effects engine.

### Caribbean modal prototypes
[MDL] now includes Bèlè and Gwo Ka with separate 16-pad procedural profiles. These are provisional acoustic-inspired models, not validated reproductions. See `validation/car1/` and the DSP roadmap.

CAR4 adds provisional BÈLÈ and GWO KA banks to PRC and LAT (64 pad slots).

CAR7 adds nine Caribbean-inspired practice grooves (marked ~). Select the matching Bèlè or Gwo Ka kit. These are original approximations, not traditional transcriptions.

CAR7b: Caribbean MIDI export uses expressive velocities and timing (experimental ternary variants for three grooves). Native preview remains straight-grid compatible. These are original practice loops, not authenticated transcriptions.

CAR-FINAL: native Caribbean groove velocities implemented; microtiming remains MIDI-only. Android build not validated.

CAR-FINAL: native per-pad microtiming for Caribbean grooves; causal delays, not exact signed MIDI timing.

### CHIP Caribbean profiles
Shatta (99 BPM), Bèlè (100 BPM), Gwo Ka (110 BPM); stylized PSG percussion, not acoustic reproductions.

### CAR-FINAL-6 — MEM
Added Shatta membrane kit with groove-aligned kick/rim slots, role-specific damping and tension bloom; preserved Bèlè/Gwo Ka voicings. BPM 99/100/110. Isolated groove harness: 10/10. Full engine and Android compilation and acoustic validation pending.

### AFR Caribbean profiles
Shatta (99 BPM), Bèlè (100 BPM), Gwo Ka (110 BPM). Provisional voicings using AFR renderers.

MDL includes Shatta (99 BPM), Bèlè (100 BPM) and Gwo Ka (110 BPM).

### CAR-FINAL-14 — LAT
Added dedicated Shatta 16-pad hand percussion kit (99 BPM), groove routing and Gwo Ka BPM 110. Static checks passed; full compilation and acoustic validation pending.

CAR-FINAL-16: additional original Caribbean practice variations and expressive Shatta timing.

CAR-FINAL-17: host render baseline and LAT compilation fix; see validation/carfinal17 and roadmap. Calibration pending.

### CAR-FINAL-17B — Output headroom
- Post-chain output gain applied after anti-alias filtering, before float capture and PCM conversion: CHP 0.60, ADD 0.90; other engines unity. Applies to all genres in these two engines. Internal saturation is unchanged.
- Incremental Kotlin host compilation against CAR-FINAL-17 baseline JAR succeeded. All 432 pads rendered (seed 17); no silent pads or full-scale samples. CHP peak 30832, ADD peak 30616. Other seven engines have identical reported metrics.
- Baseline CSV and updated CSV retained in validation/carfinal17. Baseline rail counter omitted -32767; final peak confirms neither rail is reached. Full Android/JNI build, other seeds and listening tests remain pending.

### CAR-FINAL-17C — Multiseed audit
10 seeds (17–26), 4320 pads, 0 rail samples, 0 silent pads, maximum absolute DC 3.610 PCM units. Crest factor and zero-crossing rate recorded; no FFT or velocity response test. Host incremental compilation with baseline and 17B patch JARs; Android and listening validation pending.

CAR-FINAL-17D: AFR Shatta Metal headroom correction; 4320 raw renders and 40 targeted velocity/FFT tests completed. See validation/carfinal17.

CAR-FINAL-17E/F: host KitShaper audit and onset spectral measurements in `validation/carfinal17/`; see roadmap for scope and outstanding validation.


### CAR-FINAL-17EF export audit completion
864/864 unique pad/channel comparisons recorded (HARD/FULL, seed 17), Float32 96 kHz and mastered PCM16 48 kHz. No silent or full-scale output in CSV. All six additional engine logs empty; launcher timed out after CSV completion, exit codes unavailable. Velocity sweep and Android/JNI validation remain pending. No production DSP changes.

CAR-FINAL-17F: targeted PRC velocity diagnostic uses fixed-window RMS and total energy to distinguish variable tail length from actual dynamics. Reports in `validation/carfinal17/`. No production DSP changes.

## Caribbean refinement V10 — host validation

Shatta, Bèlè and Gwo Ka: 27 profiles across VA, FM, MDL, ADD, 808, CHP, PRC, LAT and AFR (432 pad slots). Chacha uses shared fractional-time granular collisions and a heuristic 7 Hz shake cycle in MDL/PRC/LAT. V5–V8 refine membrane damping, stroke articulation and Shatta transients.

Fresh host DSP compilation: 1,296 multiseed renders and 1,728 velocity renders (32/64/96/127), no full-scale samples; nine granular rate/seed checks passed. See `validation/car-refine-v10/` and [DSP roadmap](404BOOM-CODEX-DSP-ROADMAP.md).

Pending V11: physical bidirectional membrane-mode coupling, targeted PRC velocity-response investigation and denser velocity sweeps. Acoustic reference comparison, Android build, hardware USB/SAF and Vault JSON/ZIP validation remain outstanding. SFX2 is outside the P3 refinement scope.
