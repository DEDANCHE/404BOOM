# SP-404MKII Companion — 16-Pad Multi-Engine Synth & Hybrid Kit Generator (ASCII GUI)

Minimalist Android companion app for the **Roland SP-404MKII** featuring **6 dedicated synthesis engines**, a **Cross-Engine Hybrid Kit Generator**, **SP-Series Master Color FX**, and a **16-Step ASCII Groove Auditioner**:

- **8-Tab Monochrome / CRT / PRISM ASCII Interface**:
  - **`[VA]`**: 16-pad random Virtual Analog subtractive drum kit generator across 22 genres (`DrumSynth` + `KitGenerator`)
  - **`[808]`**: Dedicated 16-pad random **808 sub-bass only** generator across 23 808 styles (`Sub808Synth` + `Sub808KitGenerator`) with Mute Group 1 mono choke
  - **`[FM]`**: Dedicated 16-pad **3-operator FM percussion & drum** generator (`FmDrumSynth`) across 12 FM styles
  - **`[MDL]`**: Dedicated 16-pad **Physical Modeling & Modal Resonator** generator (`ModalDrumSynth`) across 12 acoustic/world percussion styles
  - **`[CHP]`**: Dedicated 16-pad **8-Bit Chiptune PSG & LFSR Noise** generator (`ChipDrumSynth`) across 11 console/arcade styles
  - **`[GRN]`**: Dedicated 16-pad **Casio CZ Phase-Distortion & Micro-Grain** generator (`PdGrainDrumSynth`) across 9 industrial/IDM/acid styles
  - **`[HYB]`**: **Cross-Engine Hybrid Kit Mode** (`HybridKitGenerator`) combining `808`, `VA`, `FM`, `MDL`, `CHP`, and `GRN` into a single 16-pad SP-404MKII bank
  - **`[OPT]`**: Export mode, Target Project (`01`–`16`), **Master Color FX** (`CLEAN BYPASS`, `SP-303 VINYL SIM`, `SP-404 CASSETTE`, `SP-1200 26KHZ`, `MASTER GLUE`), Bus FX routing, USB MIDI Live trigger channel, Root Key (`C2`–`B2`), Musical Scale, Max Sample Tail, Kit Dynamics, Screen Layout, and Color Theme
- **16-Step ASCII Groove Auditioner**: Live `[> PLAY]` / `[# STOP]` bar with genre-authentic patterns, swing, step cursor, tap-BPM nudge, editable step grid (`[GRD]`), and Format-0 `.mid` export (`[MID]`)
- **Square 16-Pad Matrix & `[TWK]` Per-Pad Tweak**: Exact 1:1 square pad grid in both portrait and landscape, enlarged top tab bar, tap-to-preview, long-press-to-lock (`[LCK]`), and real-time `[TWK]` per-pad `PIT` / `DEC` / `TON` / `DRV` sculpting across all 6 synth engines
- **Kit Vault, Share Codes & Multi-Bank Queue**: Save/load kits in `[VLT]` with disk-staged `.zip` backup/restore, copy/import compact `SP404K1` share codes, and queue up to 10 banks (`A`–`J`) in `[Q]` for batch export
- **High-Headroom DSP Core**: 2x/4x oversampled `PostChainProcessor` with Cytomic `ResonantSvf`, ADAA `WavefoldAdaa`, LR4 clean-sub crossover, `PolyBLEP` anti-aliasing, and zero-allocation `FastAudioRng` + `SIN_LUT`
- **Hardware-Synced Export (`A`..`J`)**: `DIRECT BANK SMP` (USB-C CDC-ACM `0582:02E7` with bank-protect pre-check, Bus FX routing, auto-set Bank Tempo, and auto bank select), `USB SD /IMPORT`, or offline `LOCAL SD / ZIP` (16-bit/24-bit/32-bit float WAV)

## Build & Test
```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

## Credits & Protocol References
- **[SparkyMK2](https://github.com/spl33t/SparkyMK2)** (`GPL-3.0-or-later`): Reverse-engineered SP-404MKII USB CDC-ACM protocol specification (`docs/re/` — Channel `0x05`/`0x06` framing, `RFWV` header layout, Channel `0x06` File-API opcodes, project/pad metadata offsets, and device state machine), reimplemented cleanly in Kotlin.
- **[open404](https://github.com/iare-digital/open404)** (`MIT`, Copyright (c) 2026 Joe Amorosa `<404@iare.digital>`): Reference for SP-404MKII USB serial transport patterns, periodic `500 ms` keepalive heartbeat locking, and transfer/diagnostic error handling.

## License & Trademark Notice
- Licensed under the **[PolyForm Noncommercial License 1.0.0](LICENSE)** (`PolyForm-Noncommercial-1.0.0`).
- You may study, build, modify, and redistribute this repository for **personal, educational, research, or qualifying non-profit** purposes, provided you retain all `Required Notice:` and license notices.
- **Commercial use, resale, paid/ad-supported redistribution, or commercial app-store publication** by third parties is not permitted without a separate commercial license from the copyright holder (`DEDANCHE`). Commercial/Play Store releases are reserved exclusively to the author.
- *404BOOM is an independent third-party companion utility and is not affiliated with or endorsed by Roland Corporation.*
