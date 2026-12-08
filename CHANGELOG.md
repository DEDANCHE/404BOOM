# Changelog

## 2026-12-07

### Added

- SHATTA profiles are available in `[VA]` for TR-808 and TR-909, and in `[808]`, `[FM]`, `[MDL]` and `[ADD]`.
- Bèlè and Gwo Ka remain available across the applicable acoustic engines, including `[PRC]` and `[AFR]`.
- `[OLD]` exposes an `ANY` machine/style wildcard at the root of its picker.
- Added a regression test that rejects a TR-X hardware KIT body referencing user tones without the associated sample payload.

### Changed

- Yamaha RX5 is removed from the selectable `[OLD]` machine list and factory-bank pool. Existing RX5 saved kits and share codes remain loadable through their preserved internal patch support.
- `[PRC]`, `[LAT]`, `[AFR]` and `[ASI]` keep their complete genre catalogs.
- Each acoustic genre now applies a deterministic sound profile to decay, drive, tone/cutoff, resonance, cavity/barrel character, and genre-specific pitch or noise behavior while retaining controlled per-roll variation.
- `[MLT]` keeps its complete instrument-grouped picker and `ANY` pool.
- Curated menus and `ANY` pools are shared for synthesis engines that use a reduced active genre set. `[CHP]`, `[SFX]`, `[MLT]`, `[OLD]` and `[ENG3]` keep their own established catalogs.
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
- Validation is authoritative per run in `.github/workflows/android-ci.yml`; individual historical VDE metrics remain documented in `docs/vde/AUDIO_VALIDATION.md`.

## Earlier versions

Vintage Drum Engine releases and low-level audio validation history remain in [docs/vde/CHANGELOG.md](docs/vde/CHANGELOG.md) and [docs/vde/AUDIO_VALIDATION.md](docs/vde/AUDIO_VALIDATION.md).
