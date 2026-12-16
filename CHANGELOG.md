# Changelog

## Unreleased

- Removed the dedicated CUI and CLG banks. OLD now ships fourteen synthesized kits across seven machines. Removed the recorded sample and EPROM assets.
- Desktop sequencer saves use file-backed storage, including patterns larger than a Java Preferences value.
- Fixed desktop single-kit ZIP and folder exports, active kit pack preparation, and SP-404 SD sample import. Desktop ZIP export stages the archive before replacing its destination.
- Auto-roll preserves the current seed and resolved genre when every pad is locked.
- Disabled incomplete TR‑Xs hardware kit transfer on desktop. Use the kit file and SD ZIP workflows.
- Added GitHub Actions builds for an Android debug APK and a Windows x64 MSI.

## 2026-12-08

### Added

- Added **Roland TR-626 (1987)** to `[OLD]` using 30 user-supplied 8-bit / 25 kHz PCM WAVs across **2×16-pad kits** (`Kit A (Drums)` and `Kit B (Alt & Latin)`), with per-voice `TUNE` (`±12st`), `DEC` (`10%–100%`), and `VOL`.
- Added root `build.gradle.kts` (`apply false` plugin declarations) and explicit `NativeAudio` keep rule in `proguard-rules.pro`.

### Changed

- Filled all remaining empty pads in `[OLD]` (`TR-707`, `TR-727`, `RZ-1`, `Drumtraks`) with shared machine voices so every `[OLD]` machine populates all 16 pads, while preserving legacy `SP404K3` empty-slot decoding.

### Fixed

- Fixed `VintageDrumPatch` default `presetId` / `seed` preservation, LinnDrum `DrumVoice.TOM` filter routing, `VaVoiceRenderer` `decay` sanitization, `CoupledMalletModes` underdamped guard, `PostChainProcessor` non-integer sample-rate ratio, `TUBE_ASYMMETRIC` monotonicity, and `MasterColorProcessor` DC-blocker/softLimit order.
- Hardened `PadPreviewPlayer` streaming latch/cache eviction, `StreamingPadPreview.stop()`, `AudioEngine.cpp` `presentationTime()` / `sequenceCapture()`, `Sp404UsbBankExporter` `.BAK` overwrite & flash receipt retirement, `RolandUsbMidi` pre-flight/DT1 filtering, `FormatT8kT6k` planar stereo offset, `TrDspProcessor` pre-allocation validation, `LocalKitStorage` float budget & `rootNote` bounds, `PresetVaultStorage` mute group bounds (`0..16`), and ViewModel/Sequencer concurrency & gesture keys.

## 2026-12-07

### Added

- SHATTA profiles are available in `[VA]` for TR-808 and TR-909, and in `[808]`, `[FM]`, `[MDL]` and `[ADD]`.
- Bèlè and Gwo Ka remain available across the applicable acoustic engines, including `[PRC]` and `[AFR]`.
- `[OLD]` exposes an `ANY` machine/style wildcard at the root of its picker.
- Added a regression test that rejects a TR-X hardware KIT body referencing user tones without the associated sample payload.

### Changed

- Removed every engine and fixture that is not directly represented by the current interface: `SFX2`, hidden `[OLD]` aliases, `MIXED_VINTAGE`, native DMX/LM-2/R-100 synthesis, native TR-707/TR-727 synthesis, DX, RX5, the complete VDE C++/JNI engine and its tools/docs, `NesReferencePad`, and the disconnected spectral shaper.
- TR-707 and TR-727 remain available only through their visible sample-bank machines. `[OLD]` is now sample-bank only.
- `[PRC]`, `[LAT]`, `[AFR]` and `[ASI]` keep their complete genre catalogs.
- Each acoustic genre now applies a deterministic sound profile to decay, drive, tone/cutoff, resonance, cavity/barrel character, and genre-specific pitch or noise behavior while retaining controlled per-roll variation.
- `[MLT]` keeps its complete instrument-grouped picker and `ANY` pool.
- Curated menus and `ANY` pools are shared for synthesis engines that use a reduced active genre set. `[CHP]`, `[MLT]`, `[OLD]` and `[ENG3]` keep their own established catalogs.
- The generator workspace UI, pad editing ViewModel operations, sequencer pattern tools, and pure audio/sequence models were split into focused source modules.
- Added pure JVM Gradle modules `:core:audio-dsp` and `:core:sequencer`; Android adapters and platform services remain in `:app`.

### Fixed

- TR-X hardware fetch no longer accepts a KIT that references unavailable user samples and silently substitutes ROM tones. The active local kit remains unchanged with an explicit error.
- SP-404 pattern overwrite now stages the replacement, preserves the original as a recoverable backup, verifies the published BIN, and reconciles rollback in a fresh USB session after cancellation or lost acknowledgements.
- Long imported/sample previews drain their `AudioTrack` buffer instead of stopping immediately after the source buffer is queued.
- TR-X undo/redo restores the complete pad descriptor, including category, color, level, pan, tune and decay.
- Genre, scale and root-note changes cancel obsolete in-flight kit renders before committing new state.
- `[OLD] ANY` preserves the wildcard selection while storing the concrete generated bank separately.

### Validation

- Android CI runs the JVM suite, builds the debug APK, and uploads `404BOOM-debug-apk`.
- Validation is authoritative per run in `.github/workflows/android-ci.yml`.

## Earlier versions

No archived VDE documentation or native engine is retained in the current codebase.
