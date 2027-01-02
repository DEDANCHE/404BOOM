# 404BOOM

Pad thumbnails are sampled amplitude previews. Pull sideways during a vertical knob drag to slow adjustment progressively, up to 8×. Double-tap or double-click to reset.

**MUTATE → PITCH ESTIMATE** measures periodicity in the selected mono pad on demand. A weak or unstable signal can return no reading. See the [decay measurements](docs/decay-windows.csv) and [sampling limits](docs/strike-band-survey.md).

### Slicer audition

- **BREAK** prioritizes quieter drum attacks across three frequency bands. **BREAK GRID** uses beat timing and remains a separate command.
- **MATCH LOOP END** also compares up to 32 source frames before the two boundaries when sufficient material is available.

- **DUP** assigns a linked copy of the selected slice to the next free pad. **DROP COPY** removes the selected copy while keeping at least one pad for each slice. Linked copies share boundaries and reverse settings and export as separate WAV files.
- **FIT HIT** zooms around the selected attack. In SELECT mode, arrow buttons move selected slices together. Windows shortcuts are Ctrl+D for duplication, Ctrl+F for attack zoom and Ctrl+Left/Right for group movement.
- The duration readout shows frames and milliseconds. Rotary tooltips show the reset value for modified controls.

- **SELECT** starts a group with the current pad. Tap pads to add or remove them. **REV ×N** flips each selected slice in one undo step. **DONE** returns to audition. **SWAP** lets you drag one pad onto another.
- **AUTO HEIGHT** chooses a display gain from the selected slice. It samples a bounded number of frames and can miss isolated peaks. Audio gain is unchanged.

- **FIT SLICE** frames the current interval. **PREV HIT** and **NEXT HIT** revisit detected attacks after a successful onset scan. SENS also controls the range and threshold of SNAP ATTACK.
- **MATCH RMS** compares A SOURCE and B SLICE without the usual source margin. Each preview targets −20 dBFS RMS with at most 6 dB boost and a PCM peak ceiling. Quiet or peaky clips can remain below target. The adjustment never enters a pad or an export.
- At sufficient zoom, diagonal guides show the source extent of the unpitched edge fades, including reverse and the eight-second pad limit. **EST. LOOP** reports a possible whole 4/4 loop from the detected tempo. This is a duration check, not a guarantee of seamless playback.

In the Slicer beat controls, **WAVE HEIGHT** cycles 1×, 2×, 4× and 8× independently of time zoom. Windows also supports Ctrl+Shift+G. Only the display changes. AUTO/MULTI ranks nearby attacks across frequency bands, and SPLIT AT SILENCE estimates a threshold from quiet sections of the source.

See [HYB reference measurements](docs/hyb-reference-touch.md) for the nine source banks, instrument statistics and mapping to the 19 expressive profiles.

Slicer offers one-frame IN/OUT adjustments at every zoom level. CANCEL ANALYSIS stops boundary detection. If SESSION CHANGED appears, another editor has changed the saved grid. Copy your cuts before reopening the sample to avoid losing unsaved work.

Android and Windows share USB routing memories, level-matched mutation history, pad endpoint warnings and Slicer loop controls. See the [editing guide](docs/generation-and-slicer.md), [acoustic survey](docs/strike-band-survey.md), [band distributions](docs/band-distributions.csv) and [supplementary measurements](docs/supplementary-bank.csv). The USB routing dialog keeps the last 20 direct kit transfer summaries locally. No external audio library is needed at runtime.

The next version targets Android 1.0.3-ascii and Windows 1.0.3. CI artifact names are
`404BOOM-android-debug-apk` and `404BOOM-windows-x64-portable`.

In Slicer, use BPM ÷2 or ×2 to change the grid tempo without resampling. The
4/4 indicator compares the full source duration with 1, 2, 4 or 8 bars at the
current tempo (±2.5%). A dash means no close match. Local edits retain swing,
triplets and snap. Use RETRY after freeing disk space if a write fails.
On Windows, focus a rotary control with Tab and use the arrows for 1% steps
or Shift + arrows for 0.1% of its range.

404BOOM is an Android drum and percussion synthesizer and companion app for the **Roland SP-404MKII**. Generate playable 16-pad kits at 48 kHz, build your own banks from synthesized or imported sounds, and export them as WAV files or send them to the sampler over USB.

See [CHANGELOG.md](CHANGELOG.md) for the latest refactor, genre, reliability and USB changes.

## Android and Windows builds

[Android CI](https://github.com/DEDANCHE/404BOOM/actions/workflows/android-ci.yml) publishes a debug APK. [Windows Desktop Portable](https://github.com/DEDANCHE/404BOOM/actions/workflows/build-android-windows.yml) publishes a Windows x64 portable ZIP. Both use standard GitHub-hosted runners. Open a successful run and download the appropriate artifact. From an Android SDK checkout, run `bash ./gradlew :app:assembleDebug`. To build the Windows portable distribution locally with JDK 21, CMake, and MSVC, run `gradlew.bat :desktopApp:buildDesktopNativeAudio :desktopApp:createDistributable`.

The Windows app supports local kit ZIP and folder exports, active kit packs, SP-404 SD sample import, experimental direct USB export, and the **TR‑Xs** tab (`.t8k`/`.t6k` import/save, drag-and-drop import, SD ZIP export, and `[DRAG ZIP]`). The native desktop mixer supports audible hardware output via WASAPI (Windows), CoreAudio (macOS), and ALSA (Linux).

### Windows controls

- Press **Ctrl + ,** for Options. Use **Appearance** to pick a theme, or press **Ctrl + Tab** in the main window to cycle forward and **Ctrl + Shift + Tab** to cycle back. Tab and Shift + Tab move keyboard focus.
- Press **Ctrl + E** to choose WAV formats, mono or stereo, and a ZIP archive, folder, or **Sample Chain (.WAV + .OT)**. Select a bank from A to J, then choose **Export bank** to open the file picker. **Queue bank** adds the kit to the batch. A dot marks a queued bank.
- Press **Ctrl + Z** to undo, **Ctrl + Y** or **Ctrl + Shift + Z** to redo, **Space** to audition the selected pad (**Shift + Space** to stop), **Ctrl + G** to roll, **Ctrl + M** to mutate, **Ctrl + R** to reroll, **Ctrl + L** to lock, and **Ctrl + S** for a quick WAV export.
- Drag the **`WAV`** pill on any pad to drop a 48 kHz 16-bit WAV directly into a DAW or Explorer. Use **`DRAG 16 WAV`** or **`DRAG ZIP`** next to `EXPORT` (or **`[DRAG ZIP]`** on TR-Xs) to drag a full kit at once.
- Use the arrow keys to select a pad. The inspector stays beside the grid in tall windows. In compact windows, use the inspector for Mutate and Reroll. Shortcuts pause while Slicer Studio, TR-Xs, or modal dialogs (including MIDI · A/B) are active.

## Get started

1. Open `[PG1]` or `[PG2]` for an engine kit, `[PG3]` for a bank dedicated to a particular instrument (including `[SK]` Reggae Skank), or `[PG4]` for sound effects (`[FX1]`–`[FX3]`). Choose a machine/genre where available.
2. Play the pads and collect sounds from different banks in `[PADS]` — split between **`[SP404MK2]`** (16-pad collector banks with `[+IMP WAV]`, `[BLEND]`, and `[SD PULL]`) and **`[TR-Xs]`** (Roland **TR-6S** 6-pad / **TR-8S** 11-pad `.t6k` / `.t8k` kit manager with drag-and-drop zones, configurable MIDI Device ID `17..32`, and native preview on Android and Desktop) — or slice imported audio in **`[SLICER]`**.
3. Sculpt the selected pad in real time with the **8 contextual rotary knobs** (Android) or **8 flat sliders** (Desktop) across every engine including `[OLD]`, plus the compact 1-line Android quick bar (`[TWK]`, `A/B`, `UNDO`, `REROLL`, `MUTATE`), multi-level Undo/Redo (`Ctrl+Z` / `Ctrl+Y` / `Ctrl+Shift+Z` on Desktop), whole-bank A/B snapshots, **Chromatic 16-Pad** pitch rendering (`[16-KEY -> PADS]` / `[16-KEY -> ZIP]`), and MIDI CC `1..8`.
4. Save kits in the User Kit Vault, or use `[OPT]` → **EXPORT MODE** and then **EXPORT** to send a kit to the sampler, export a **Sample Chain** (`.wav` + `.ot`), or save a multi-sampler ZIP (`.xpm`, `.sfz`, `.adg`, `.RTrackTemplate`).

### MIDI input and blind comparison

Open **MIDI · A/B** in the pad tweak panel on Android or Windows. Scroll the toolbar horizontally on narrow screens.

- Choose one of the four saved local controller profiles (**SP404**, **LPAD**, **MPD** on channel 10, **CUST**). Connected MIDI input devices are listed at the top of the panel and automatically select the matching profile when available. Use **LOAD PRESET** to restore a template. **LEARN NOTE** accepts any MIDI note and channel. Select a knob label and move a CC to bind it to that pad in that bank. A learned CC overrides its default. Incoming notes are never echoed to MIDI OUT.
- Select SOFT, LINEAR, FIRM or HARD to change the velocity response. **CC4 HAT** reserves CC4 for the pedal while enabled. Position 0 lets the open hat decay naturally and 127 closes it in 8 ms. Polyphonic pressure damps the addressed plate. Channel pressure targets the last cymbal or open hat on that channel. Pressure below 16 is ignored.
- Edit a pad, open **A/B LAB** and press A or B. **MATCH** reduces the louder side using the strongest 80 ms of each recording. **BLIND** randomly assigns X and Y. Use **REVEAL** after choosing a side. Closing the dialog restores normal playback. The comparison never replaces the kit or changes an export.

New HYB rolls share shell and plate characteristics across related instruments. Boom Bap keeps a short main kick, dry snare and quieter ghost, with longer tom and cymbal decays. The generated settings are saved in the patch. No reference WAVs are bundled.

## Engines and instrument banks

| Group | Tabs |
| --- | --- |
| `[PG1]` | `[VA]` virtual analog drums (`8X8`, `9X9`, `SDS` and `6X6`), `[FM]` FM percussion, **`[HYB]` 3-layer hybrid drum synth** (VA / Modal-Comb body, FM 2-op / HP click attack, resonant multimode noise SVF), `[ADD]` additive synthesis, `[808]` tuned sub-bass, `[CHP]` chiptune percussion |
| `[PG2]` | `[PRC]` membrane percussion (12 genres, 12/12 calibrated), `[LAT]` Latin percussion, `[AFR]` African percussion, `[ASI]` Asian percussion and gamelan, `[MLT]` physical-modeled idiophones (Marimba, Xylophone, Balafon, Celesta, Kalimba, Music Box, Vibraphone — grouped by instrument), `[OLD]` twelve vintage machines rendered by synthesis |
| `[PG3]` | Dedicated 16-pad instrument banks listed below plus `[SK]` Reggae Skank chords (Guitar, Piano, Organ, Nyabinghi) |
| `[PG4]` | `[FX1]` lasers, zaps & police/ambulance sirens, `[FX2]` 8-bit arcade/video-game SFX, `[FX3]` glitch, data & modem SFX |

| Bank | Pads |
| --- | --- |
| `[BD]` | 16 bass drums and kicks |
| `[SN]` | 16 snares |
| `[HH]` | 16 closed, open and pedal hi-hats |
| `[CB]` | 16 cowbells and bells |
| `[HC]` | 16 handclaps |

The five banks draw from the cross-engine `ANY` pool. `[CB]` includes synthesized cowbells, campanas and African bells. `[HC]` includes handclaps from `[VA]`, the TR-808/TR-909 models and `[OLD]`, alongside clap patches from the other synthesis engines.

### Genre selection

- `[VA]`, `[HYB]` and `[FM]` offer 35 VA styles across 8X8 and 9X9, 19 HYB genres and 19 FM genres. The fixed factory and short presets are separate. VA `ANY` draws from 8X8 and 9X9. Select SDS or 6X6 directly.
  - `[VA] 8X8` includes UK Drill, Lo-Fi, Neo-Soul, Synthwave and Electro-Funk.
  - `[VA] 9X9` includes Reggaeton, Hardgroove, Trance, Breaks, Micro-House and Afro-Tech.
  - `[VA] 6X6` offers TR-606 Classic, Acid, Electro and Industrial. The eight controls are Pitch, Decay, Tone, Accent, Snappy, Attack, Punch and Damp.
  - `[HYB]` includes Neo-Soul, Big Beat, Baile Funk, Shatta / Bouyon and Pluggnb / Rage.
  - `[FM]` includes New Jack Swing, UK Garage, Dub Techno, Amapiano, IDM / Glitch, Hyperpop and Footwork / Juke.
- `[ADD]` and `[PRC]` each offer 12 curated genres. `[808]` exposes 19 curated genres (including `ACID_303`, `DETROIT_REESE`, `ELECTRO_808`, `TECHNO_RUMBLE`, `UK_GARAGE`). `[CHP]` exposes 15 hardware families × 8 curated styles = 120 genres (including `SID 8580 PAL`, `SAA1099`, and `Amiga Paula 8-Bit`).
- `[LAT]`, `[AFR]` and `[ASI]` keep their **complete** genre lists with specialized 16-pad labels and voicings across all pads (preserving every acoustic reference match). Their `ANY` pools include every concrete style.
- Each acoustic genre applies an explicit profile over the renderer inputs—decay, drive, tone/cutoff, resonance, cavity/barrel response, pitch behavior and genre-specific excitation—before a bounded per-roll variation is applied.
- `[MLT]` remains grouped by instrument, while `[CHP]`, `[OLD]` and `[ENG3]` keep their established catalogs.
- Existing VA kits with the retired `TR808_BELE` and `TR808_GWO_KA` names load as standalone Bèlè and Gwo Ka styles. `TR909_SHATTA` maps to the active `8X8` Shatta style. Regenerating a kit from one of these older names can change its sound.

## Slicer Studio [SLICER]

On Android, open **[SLICER]**. On Windows, open **Slicer Studio**. Import a mono or stereo file or start with the demo loop.

Compare **A SOURCE** (forward audio with about 83 ms of context on each side when available) and **B SLICE** (the edited cut including its direction and level setting). Both previews have a maximum duration of eight seconds. **SNAP ATTACK** looks for a nearby rise in either channel. Choose **SENS** above 85% to separate closely spaced double hits. Check the result by ear since strong echoes can also trigger a marker.

**AUTO TRANSIENTS** detects rhythmic attacks using the active **SENS** slider (with quick presets **LOW 25%**, **MED 50%**, **HIGH 80%**). **AUTO ZERO-CROSS** snaps every slice boundary to its nearest low-click zero crossing in one undoable edit.

**USE BPM** applies the estimated dual-band tempo (60–190 BPM with harmonic reinforcement) without moving markers. The percentage measures pulse regularity. Polyphonic **KEY** detection (Goertzel chromagram + Krumhansl-Schmuckler major/minor profiles) lets you apply the detected root and scale with one click (**`KEY · %`**), while **F0** reports local monophonic pitch for single hits. Use **SWING** before selecting a division. **SNAP** follows the chosen subdivision when moving internal markers. Triplet mode suspends swing.

**SPLIT AT SILENCE** finds gaps of at least 70 ms on both channels and keeps up to 16 regions. It trims the outer silence and keeps the pauses inside the loop. Changing the grid resets slice order and reversal. Undo restores them. The selected slice shows duration, tempo and frequency when enough periodic audio is available. Android shows this readout under **SEND**.

On Windows, hold **Shift** and press **←/→** to move IN by one frame. Hold **Alt+Shift** and press **←/→** for OUT. The closest zoom shows four to seven frames on longer sources. Stereo detail shows left above right.

1. Choose an equal grid or use **MULTI** to detect attacks across frequency bands. Increase **SENS** for quieter hits.
2. Zoom with a pinch or the mouse wheel. Drag a marker, then use **IN −1/+1** or **OUT −1/+1** to move an edge by one source frame. **SCRUB** plays short excerpts of the source as you drag.
3. Audition the 16 square pads. **TRIM** removes outer silence. **SORT** reorders pads by estimated family and energy. An ≈ marker suggests a similar slice. Review it by ear before changing the layout.
4. Choose **NORMALIZE EACH** or **KEEP SOURCE**. Export a **16-bit PCM WAV ZIP** at **48 kHz** (default) or **44.1 kHz**. Direct USB transfer uses 48 kHz on Android and Windows. Windows support is experimental and has not been verified on hardware. It requires a single matching CDC COM port (0582:02E7). If unavailable, extract the ZIP to the SD card’s `IMPORT` folder.

The app saves edit decisions locally. Reimport the same decoded audio to restore them. Keep the original file. To transfer edits, open the same source on the other device, copy the contents of `SLICES.csv` from the ZIP and use **PASTE CSV**. Frame numbers always refer to the 48 kHz source, even for a 44.1 kHz ZIP.

See the [French editing guide](docs/generation-and-slicer.md) and [6X6 and genre calibration notes](docs/calibration-6x6-genres.md).

For regular kit generators, **RANDOM** keeps eight recent seed and genre pairs per engine during the session. A wildcard prefers genres outside this window and falls back to older choices in small pools. A fixed genre stays fixed. Entering a seed bypasses the history. Only the recent metadata is retained for this purpose.

## Real-time sculpting & 8-knob panel

**MUTATE** offers **SUBTLE**, **MUSICAL** and **WILD**. Choose **ALL** for a full mutation or select a specific target. Only WILD allows articulation changes during a full mutation, where supported. OLD factory banks remain fixed.

- **8 contextual controls per voice**: Android displays 8 TR-style rotary knobs below the 4×4 pad grid; Desktop displays 8 flat sliders beside the grid. Every synthesis engine (including `[OLD]`) exposes its 8 most musical sculpting parameters.
- **1-line Android quick bar**: `[TWK]`, `A/B` (`A*` when comparing original), `UNDO`, `REROLL`, and `MUTATE` sit on one compact row above the pad grid.
- **History & MIDI**: Multi-level per-pad Undo/Redo (`[UND]` / `[RDO]`, 10 snapshots per pad; `Ctrl+Shift+Z` on Desktop), whole-bank A/B snapshots (`[+A]` / `[+B]` / `[A/B]`), `MutateIntensity` (`SUBTLE` / `MEDIUM` / `WILD`), unified `SynthKnobBank` `[TWK]` sliders on both Android and Desktop, and Android MIDI CC `1..8` mapping with live readout.

## Export to the SP-404MKII

| Export mode | Destination | Workflow |
| --- | --- | --- |
| `DIRECT BANK SMP` | Internal storage on the sampler | Connect by USB and grant Android USB access. In `[OPT]`, set **TARGET PROJECT** to the project already active on the sampler. In **EXPORT**, enable **USB 404 BANKS** and select the destination bank. Destination pads must be empty. |
| `USB SD /IMPORT` | SD card inserted in the sampler | Connect by USB, enable **USB TO SP-404 SD /IMPORT** in **EXPORT**, and choose a bank label. 404BOOM writes a folder of 48 kHz, 16-bit WAV files under `/IMPORT`. Assign the sounds to pads using the sampler's import menu. |
| `LOCAL SD / FILES` | A location selected in Android | Choose a ZIP archive or a folder of WAV files. For a folder export to a card connected to Android, open or create `IMPORT` on that card, then tap **Use this folder**. For a ZIP export, extract the files into `IMPORT` before importing them on the sampler. |

Kit, batch, and slicer ZIP exports also bundle ready-to-load multi-sampler presets mapped with pad names and choke groups:
- **`.xpm`** — Akai MPC v2.1 Drum Program XML (`PadNoteMap`, `PadGroupMap`, sibling WAV stems).
- **`.sfz`** — SFZ / Koala Sampler (`loop_mode=one_shot`, `group`/`off_by`).
- **`.adg`** — Ableton Live Drum Rack (gzipped XML, `BranchInfo`, relative sibling paths).
- **`.RTrackTemplate`** — REAPER Track Template (folder bus + child tracks referencing sibling WAVs).

Choose **Sample Chain (.WAV + .OT)** in the Export dialog to concatenate the 16 pads into a single equidistant 44.1 kHz WAV with embedded RIFF `cue `/`LIST`/`adtl`/`labl` slice markers and an 832-byte Elektron Octatrack `.ot` sidecar (also compatible with Digitakt, OP-1, and Ableton Simpler).

From the sampler's top screen, hold **SHIFT** and press **pad 14**, then select **SAMPLE** to import audio from the SD card. For this workflow, select **16-bit PCM** in 404BOOM. Local WAV export also supports 24-bit PCM at 96 kHz (native high-resolution procedural rendering where supported; imported audio may require resampling), with mono or stereo output. [Roland sample import guide](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7958977178537867.html)

Local ZIP and folder exports render procedural pads in 32-bit float at 96 kHz. The 24-bit WAV uses that rate directly; the 16-bit WAV is low-pass filtered and downsampled to 48 kHz before PCM quantization. Float-derived files get linked peak limiting and dither; stored 48 kHz 16-bit PCM is copied as-is when exporting its existing channel layout to 16-bit. Imported 48 kHz audio can be upsampled for 24-bit export, but upsampling does not recover lost detail. The pad mixer runs at 48 kHz; live FM and mallet strike layers are rendered in float at 96 kHz before conversion and blended into their 48 kHz tails.

New procedural kits save a versioned render profile. The shared synthesis decimator uses steeper Butterworth IIR filters (including a 30 kHz cutoff at 96 kHz) or a longer linear-phase FIR, depending on the patch. The longer FIR also preserves more of the audible band when converting the 96 kHz master to 48 kHz. SP-1200 color filters the signal before its 26.04 kHz sampler clock to reduce audible foldback. New mallet pads use the same 96 kHz master for export and 48 kHz preview. Older exact kit shares retain their saved filter profile; sampled vintage presets retain their hardware-specific DAC response. PCM converted from other rates for playback uses band-limited interpolation.

Pad WAVs begin with the voice and its render engine, for example `BD_HYB_kick_1_P01_00000001.wav`. Use the `P01` field to place the sample on pad 1 when importing from the SD card.

For `[OLD]`, **[STR]** writes each pad to a two-channel WAV with identical left and right channels. **[MNO]** writes a single channel.

If Android disables **Use this folder** at the root of the SD card, open the `IMPORT` subfolder and select it there. Android 11 and later can restrict root selection for some SD cards. [Android storage picker documentation](https://developer.android.com/training/data-storage/shared/documents-files#document-tree-access)

USB MIDI live triggering is controlled separately under `[OPT]` → **USB MIDI LIVE**.

### USB safety

- A TR-X hardware fetch that references user samples is rejected unless the sample payload is actually available. 404BOOM never silently replaces referenced user tones with ROM defaults.

## Build from source

Open the repository in Android Studio. Install Android SDK 35, NDK `27.2.12479018`, CMake `3.22.1` and a JDK 21 toolchain. The app requires Android 8.0 (API 26) or later.

Run `./gradlew assembleDebug` on Linux or macOS, or `gradlew.bat assembleDebug` on Windows.

Run `testDebugUnitTest` for the JVM suite. With an Android device or emulator attached, run `connectedDebugAndroidTest` to verify the JNI preview loader. The host C++ mixer tests are available through CMake and CTest in `app/src/main/cpp`.

### Project structure

The Gradle build contains seven modules:

| Module | Responsibility |
| --- | --- |
| `:app` | Android host, USB/MIDI adapters, Oboe/native bridges, and Android platform services |
| `:desktopApp` | Windows desktop host (`boom_audio.dll` WASAPI mixer, MIDI, file storage, portable ZIP packaging) |
| `:shared-ui` | Shared Compose UI (Android & Desktop), ViewModel, Slicer Studio, and TR-Xs screens |
| `:core:audio-dsp` | Pure JVM synthesis engines (`VA`, `808`, `FM`, `HYB`, `ADD`, `CHP`, `LAT`, `PRC`, `AFR`, `ASI`, `MLT`, `OLD`), DSP primitives, `KitShaper`, and `SynthKnobBank` |
| `:core:storage` | Pure JVM persistence, `PadPatchStorage`, `KitShareCodec`, Preset Vault models, unified SP-404 USB CDC transport/transfer (`Sp404CdcTransport`, `Sp404CdcBankTransfer`), `MultiSamplerPresetBuilder`, `SampleChainBuilder`, and `OutboundWavStager` |
| `:core:trxs` | Pure JVM Roland TR-6S / TR-8S (`.t6k` / `.t8k`) codecs |
| `:core:live-audio` | Native audio bridge, pad preview and MIDI performance input |

Compose screens and ViewModel responsibilities are split into focused files, including `AsciiGeneratorWorkspace`, `ViewModelPadEditing`, Slicer tools and dedicated session/generation/export coordinators.

## Credits

Thanks to **TuscanPL and the [SparkyMK2 contributors](https://github.com/TuscanPL/SparkyMK2)** for documenting the SP-404MKII USB CDC transport, file commands and `.SMP` sample format. Their protocol research informed 404BOOM's direct USB export implementation. [Transport notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/01-transport.md) · [File and sample format notes](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/02-files.md)

## License

Copyright © 2026 DEDANCHE.

404BOOM is licensed under the [GNU Affero General Public License v3.0 only](LICENSE) (`AGPL-3.0-only`).

### `[OLD]` Vintage Drums

`[OLD]` supplies sounds to the five `[ENG3]` banks. Tap **[MACHINE]** to choose one of **twelve synthesized drum machines** (all voice and pad names omit the `SYNTH` prefix):

- **DMX SYNTH** — the DMX kit rendered by pure synthesis (no samples). Each voice model was fitted only to the bundled DMX voice at its playback clock by `tools/audio/calibrate_old_synth.py`, then written to a virtual 8-bit companded EPROM and played through the DMX clock and DAC stage. `PIT` changes the playback clock like the DMX.
- **LM2 SYNTH** — 16-pad LM2 kit rendered by pure synthesis and calibrated only on the bundled LM-2 capture/ROM resources.
- **DRUMTRAKS SYNTH** — the 16-pad Drumtraks kit rendered by pure synthesis, calibrated only on the bundled Drumtraks EPROM bank.
- **DRUMULATOR SYNTH** — pure-synthesis variants of all six bundled Drumulator kits, calibrated only on the corresponding Drumulator preset resources.
- **SP-12 SYNTH** — Kit A and Kit B rendered by pure synthesis. Both kits use models fitted only to the bundled SP-12 ROM slices and reproduced through a virtual 12-bit SP-12 DAC.
- **505 SYNTH** — 16-pad pure-synthesis 505 kit calibrated only on the bundled 25 kHz TR-505 voices.
- **626 SYNTH** — Kit A and Kit B rendered by pure synthesis, calibrated only on the bundled 25 kHz TR-626 WAV voices.
- **707 SYNTH** — 16-pad pure-synthesis TR-707 kit calibrated at 25 kHz clean float (no 8-bit tail noise floor).
- **727 SYNTH** — 16-pad pure-synthesis TR-727 Latin percussion kit calibrated at 25 kHz clean float.
- **DDD-1 SYNTH** — 16-pad pure-synthesis Korg DDD-1 (1986) kit calibrated at 32 kHz clean float.
- **HR-16 SYNTH** — 16-pad pure-synthesis Alesis HR-16 (1987) kit calibrated at 32 kHz clean float.
- **RX5 SYNTH** — Yamaha RX5 (1986) calibrated at 32 kHz clean float from KB6 hardware references across **three banks (48 voices)**: **Kit A** (standard 16-pad kit), **Kit B** (Heavy kicks/snares, 4 E-Toms, China, FM Perc & Ride Cup), and **Kit C** (Timpani, Congas, Bongos, Timbales, Cuica, Agogo, Castanet, Whistle, Glass FX & Mallet Crash).
- Every `[OLD]` voice exposes independent `PIT`, `DEC`, `TON`, `DRV`, `PNC` and `RES` controls (plus machine-specific `old.a` / `old.b` knobs such as `VCA` / `HPF`). `VOL` is fixed at 100%; all controls are neutral by default to preserve the factory voicing.
- New kits start at 0 semitones and 100% pad level.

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
- `OboeAudioBackend.cpp`: the initial Oboe buffer requests eight bursts, with a minimum of 768 frames.

### `[CHP]` Atari POKEY NTSC
In `[CHP]`, choose **Atari POKEY NTSC**, then pick Original Drum / Percussion, Arcade 80s Coin & Laser, Phonk 8-Bit, 90s Dancehall Casio / 8-Bit, or Boom Bap. Each kit has 16 pads synthesized from POKEY register writes. The `AUTO` groove uses the selected kit's own pad layout.

See the [CHP implementation roadmap](docs/CHP-roadmap.md) for the shipped NES/Famicom expansions, AY‑3‑8910, and HuC6280 profiles.

### `[HYB]` Hybrid 3-Layer Drum Engine

`[HYB]` replaces `[MDL]` on tab 3 with a cohesive 3-layer drum voice per pad:
- **Layer 1 — Body**: VA (`VA_SINE`, `VA_TRI`, PolyBLEP `VA_SAW` with exponential pitch envelope) or lazy 4-mode resonator bank + damped comb with sustained tonal core (dual-tone `curHz` + `1.48×` for cowbells).
- **Layer 2 — Transient / Attack**: Nyquist-clamped 2-operator FM pair or rate-invariant high-pass click impulse (bypasses the body low-pass on kicks for crisp attack).
- **Layer 3 — Noise / Texture**: rate-invariant `WHITE`, `PINK`, `BROWN`, or `LFSR` chip noise routed through a resonant multimode SVF (`LP` / `BP` / `HP`).
- **Output color**: continuous sub-protected SP-1200-style clock reduction & tape warmth drive, plus a 24 ms half-cosine fade-out on every render.

Choose from 19 genres or use `ANY`. The genres are `NY Boom Bap`, `SP-1200 Grime`, `Dusty Lo-Fi`, `Jazz Hop`, `UK Garage / 2-Step`, `Jungle / Breakbeat`, `Dub Techno`, `Industrial / EBM`, `Electro / Detroit`, `IDM / Glitch`, `Amapiano / Shatta`, `Trap / Phonk`, `Hoodtrap / Jersey`, `UK / NY Drill`, `Neo-Soul / R&B`, `Big Beat`, `Baile Funk / Carioca`, `Shatta / Bouyon` and `Pluggnb / Rage`. Each pad exposes 8 voice-contextual knobs (`PITCH`, `DECAY`, `TONE` + 5 best params per family) and 4 quick-cycle pills in `[TWK]` (`[BODY]`, `[ATK]`, `[NOISE]`, `[FLT]`). `[HYB]` accepts only HYB kits. MDL vault entries, share codes and mixed MDL/HYB banks are unsupported.

HYB uses the current BPM override when rolling a kit or a single pad. Otherwise each style uses its suggested tempo. The generator stores the resulting envelope times and sound profile in each patch. Changing the playback tempo leaves existing pads untouched. Roll again to use the new timing, or lock the sounds you want to keep.

The ghost snare on pad 11 receives a 5–8 dB trim relative to the main snare's nominal gain, applied after level matching. The measured difference varies with the transient, drive and velocity. Open hats and cymbals use six inharmonic resonators. Claps combine staggered bursts with a second filtered strike. The GRIT control blends separate midrange and high-frequency saturation while the low band bypasses this stage.

New rolls use the revised tuning and style settings (including 1,183-WAV calibrated NY Boom Bap voicing and refined per-genre articulation across the other 18 `[HYB]` styles). A seed alone may produce different results across versions. Use a HYB snapshot or WAV export to retain a specific performance.

### Caribbean & Engine Notes
- `[HYB]`, `[PRC]`, `[LAT]`, `[AFR]`, `[VA]`, `[FM]`, `[ADD]`, and `[808]` include Shatta (99–110 BPM), Bèlè (100 BPM), and Gwo Ka (110 BPM) procedural kits and grooves (`[PRC]`, `[LAT]`, and `[AFR]` expose Bèlè/Gwo Ka in the active genre picker; `[HYB]` exposes `Amapiano / Shatta`).
- Genre profiles preserve the identity of Bèlè/Gwo Ka after their calibrated/reference voice routing; per-roll variation changes continuous parameters without randomly replacing the genre topology.
- `[VA]` includes hardware-calibrated spectral/contour coloration (`VaColorContourShaper`) for the Roland TR-808 (`8X8`) and TR-909 (`9X9`) voice families.
- See the [global changelog](CHANGELOG.md) for current architecture and feature history.
