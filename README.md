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
- **16-Step ASCII Groove Auditioner**: Live `[> PLAY]` / `[# STOP]` bar with genre-authentic patterns, swing, step cursor, and tap-BPM nudge
- **Hardware-Synced Export (`A`..`J`)**: `DIRECT BANK SMP` (USB-C CDC-ACM `0582:02E7` with bank-protect pre-check, Bus FX routing, auto-set Bank Tempo, and auto bank select), `USB SD /IMPORT`, or offline `LOCAL SD / ZIP`

## Build
```bash
./gradlew assembleDebug
```
