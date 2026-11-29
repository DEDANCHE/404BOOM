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
| `[ENG2]` | `[PRC]` membrane percussion, `[LAT]` Latin percussion, `[AFR]` African percussion, `[ASI]` Asian percussion and gamelan, `[MLT]` physical-modeled idiophones (Marimba, Xylophone, Balafon, Celesta, Kalimba, Music Box, Vibraphone — 5 styles each), `[SFX]` Battle FX (SFX2), including its independent NJD siren |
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

Run `testDebugUnitTest` for the JVM suite. With an Android device or emulator attached, run `connectedDebugAndroidTest` to verify the JNI preview loader. The host C++ mixer tests are available through CMake and CTest in `app/src/main/cpp`.

## Credits

Thanks to **TuscanPL and the [SparkyMK2 contributors](https://github.com/TuscanPL/SparkyMK2)** for documenting the SP-404MKII USB CDC transport, file commands and `.SMP` sample format. Their protocol research informed 404BOOM's direct USB export implementation. [Transport notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/01-transport.md) · [File and sample format notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/02-files.md)

## License

Copyright © 2026 DEDANCHE.

404BOOM is licensed under the [GNU Affero General Public License v3.0 only](LICENSE) (`AGPL-3.0-only`).

SFX2 is the active sound-effects engine.

### `[FM]` Four-Operator Percussion

Each operator has its own waveform, attack and end level. Op 2 through 4 also expose ratio, fixed frequency and modulation index. Use the `ALG` and `LP` controls to choose the routing and filter slope. The `SHELL` and `WIRES` controls balance the snare layers.

Playback uses three velocity layers and two alternating attacks per layer. The hats share a metal profile and the pedal or closed hat damps the open hat. The FM mix bus reserves transient headroom. `SP404K3` preserves every pad patch, render recipe and lock. K1 and K2 use the legacy renderer.

### `[MLT]` Physical-Modeled Idiophones
`[MLT]` now spans **7 instruments** (`35` concrete styles = `5` iconic genres per instrument + `ANY`):
- **Marimba (`MRB`)**, **Xylophone (`XYL`)**, **Balafon (`BLF`)** — arch-tuned bars (`1:4:10`, `1:3:6`, `1:3.82:7.55`), tube/calabash resonators, mirliton buzz, calibrated against CC0 VCSL WAV references.
- **Celesta (`CEL`)** — metal bars, felt-hammer analytic contact excitation, box modes (`CEL_CONCERT`, `CEL_SOFT`, `CEL_BRIGHT`, `CEL_DREAMY`, `CEL_VINTAGE`).
- **Kalimba (`KAL`)** — clamped cantilever steel tines (`1:6.08:16.85:33.2`), thumb pluck, mahogany box & Mbira buzz, calibrated against VCSL Kenya/Tanzania Kalimba & Zimbabwe Mbira.
- **Music Box (`MUB`)** — clamped steel comb (`1:6.18:17.20:33.8`), cylinder pin pluck, walnut/cedar box modes & warped-tooth beating (`MUB_BROKEN`).
- **Vibraphone (`VIB`)** — aluminum bars (`1:4.00:9.85` with upper-octave taper), motorized butterfly-valve tube tremolo, calibrated against VCSL Vibraphone WAVs.

Live playback uses three velocity layers with two alternating attacks per layer and a shared decay. Use `POS` to change the strike or pluck position. The vibraphone has separate `MOTOR`, `DEPTH`, `TUBE`, and `PEDAL` controls. `SP404K3` shares preserve the patch, render recipe, and lock state for every pad.

### Native Audio Engine (`Oboe` / C++)
- `AudioCore.h`: smooth-attack bus limiter + continuous `tanh` soft knee above `0.70f` and a dedicated mallet bus with a knee at `0.46f`. Choke fades last `10 ms`.
- `AudioEngine.cpp`: the initial Oboe buffer requests eight bursts, with a minimum of 768 frames.

### Caribbean & Engine Notes
- `[MDL]`, `[PRC]`, `[LAT]`, `[AFR]`, `[CHP]`, `[VA]`, `[FM]`, `[ADD]`, and `[808]` include Shatta (99 BPM), Bèlè (100 BPM), and Gwo Ka (110 BPM) procedural kits and grooves.
- Legacy host DSP validation scratch files under `validation/` were removed during repository cleanup; see [DSP roadmap](404BOOM-CODEX-DSP-ROADMAP.md) for architecture and pass history.
