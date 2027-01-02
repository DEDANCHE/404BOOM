# Changelog

## Unreleased

- Added `[PG4]` engines (`[FX1]` lasers/zaps/police & ambulance sirens, `[FX2]` 8-bit arcade SFX, `[FX3]` glitch/data/modem SFX) calibrated with reference measurements (`tools/audio/measure_fx1.py`, `tools/audio/measure_fx2_fx3.py`), and renamed `[ENG1..3]` to `[PG1..3]`.
- Unified SP-404 USB CDC transport and bank transfer into pure JVM (`Sp404CdcTransport`, `Sp404CdcBankTransfer`) shared between Android and Desktop, and added configurable TR-XS MIDI Device ID (`17..32`).
- Enabled the **TR-Xs** tab (`.t8k`/`.t6k` open/save, drag-and-drop import, SD ZIP export, `[DRAG ZIP]`) on Desktop alongside SP-404MKII, TR-6S, and TR-8S collector drop targets.
- Added atomic, SHA-256-cached Desktop outbound drag-and-drop for single pad `WAV`s, full kits (`DRAG 16 WAV`, `DRAG ZIP`), and TR-Xs SD ZIPs (`OutboundWavStager`, `platformOutboundWavDrag`, `platformOutboundFilesDrag`), with self-drop protection and gesture consumption.
- Added multi-sampler presets inside kit/batch/slicer ZIPs: Akai MPC v2.1 `.xpm`, Koala/SFZ `.sfz`, Ableton Live Drum Rack `.adg` (gzipped XML), and REAPER `.RTrackTemplate` (`MultiSamplerPresetBuilder`).
- Added **Sample Chain** export (`SampleChainBuilder`): 16 equidistant 44.1 kHz slices with RIFF `cue `/`LIST`/`adtl`/`labl` markers and an 832-byte Elektron Octatrack `.ot` sidecar (with 128 MB cap and cancellation checkpoints).
- Added **Chromatic 16-Pad** rendering (`ChromaticBankBuilder`) from any pad using the active `KEY` + `SCALE`, with 6 s cap, 5 ms truncation fade-out, and export to `[PADS]` or ZIP.
- Upgraded **Slicer Studio** with **`AUTO TRANSIENTS`** (sensitivity presets `LOW 25%`, `MED 50%`, `HIGH 80%`), 1-click **`AUTO ZERO-CROSS`**, dual-band BPM detection (60–190 BPM), and polyphonic Goertzel + Krumhansl-Schmuckler `KEY` detection with 1-click apply (`SampleKeyBpmAnalyzer`).
- Extended Desktop shortcuts (`Ctrl+Y` redo, `Space` audition, `Shift+Space` stop) with TR-XS / modal guards, and upgraded MIDI Learn with per-controller profiles (`SP404MK2`, `LAUNCHPAD`, `MPD` on Ch 10, `CUSTOM`), device auto-selection, reactive slot labels, and `PlatformBackHandler` inside `PerformanceDialog`.
- Added unit tests: `SfxSynthTest`, `ArcadeSynthTest`, `GlitchSynthTest`, `ChromaticBankBuilderTest`, `SampleKeyBpmAnalyzerTest`, `MultiSamplerPresetBuilderTest`, `SampleChainBuilderTest`, `Sp404CdcTransferTest`, `NativeAudioContractTest`, and `PadTweakEngineZeroDeltaTest`.

- Added on-demand pitch estimation, BREAK onset ranking, local correlation for loop matching and visible-only marker grabbing.
- Windows now performs a one-time migration of every legacy desktop session to Studio Ember and applies the production Studio shell, real pad waveforms, metadata and rounded controls instead of restoring the old ASCII surfaces.
- Audited HYB partial-roll family seeding, locked ghost-snare tuning, live kick round-robin attacks and peak limiting, and skipped muted-noise DSP work.
- Refined HYB wire tails using residual-energy windows. Locked kick and floor tom frequencies guide compatible tom choices. Adjusted 808 pitch recovery, expressive VA sweeps, FM tom modulation, ADD hat partials and acoustic strike response.
- Shared the tail fade across PCM and floating-point rendering. Bounded stereo allocation to the retained length and added cancellation points during matched audition.
- Android and Windows now check USB file command state before each batch and invalidate the session on control framing errors.

- Added a [supplementary acoustic survey](docs/supplementary-bank.csv) to guide percussion decay, mallet response and machine-specific variation in styled VA snares. OLD factory kits are unchanged.

- HYB uses snare decay quartiles from eight reference groups and selects the least similar candidate for repeated hits. Adjusted FM tom modes, VA velocity sweeps, ADD partial damping and styled CHP noise variants.
- Added per-slice source peak readings, grouped marker nudges, pad duration and edited-pad indicators.
- Added bounded local history for direct USB kits. Stereo true-peak measurement now shares a coefficient pass, and the existing 24-bit writer isolates channel dither streams. Slicer exports remain 16-bit.

- Refined BoomBap drum envelopes and related strokes, expressive VA drive, FM metal decay, ADD partial losses and acoustic contact variation. See the [attack survey](docs/attack-decay-survey.csv).
- Added non-destructive history audition with MATCH and RAW levels, denser desktop waveforms and a stored-pad endpoint warning.
- Direct USB selections expire when the source pad changes. Transfer estimates exclude previously verified pads.
- Adjusted Slicer ghost note detection, loop matching and edge fades. Limited parallel rendering under memory pressure and shared stereo PCM interpolation work.

- Android and Windows show both USB pad grids, store three local routing presets and estimate remaining time from confirmed transfers.
- Added mutation pitch protection, articulation changes on compatible voices, individual control copying and A/B audition.
- Slicer highlights detected attacks and offers reversible loop-end alignment. High sensitivity also considers brightness changes.
- Updated HYB UKG and Jungle snares using measured attack spectra. Refined velocity response, preview cache eviction and chip noise processing.

- HYB links related strikes across the 16 pads and uses five additional reference banks. Expressive kicks, shells, toms, hats and rides have separate contact and decay refinements.
- FM, VA, membrane, hand percussion, African, Asian and mallet models refine the relationship between strike and material. OLD factory data and CHP register programs are unchanged.
- Slicer adds dense-background onset detection, single-frame zoom, shaded fades and boundary-aligned marker audition.
- PCM16 playback shares ARM64 NEON and x64 SSE2 conversion where available. WAV writers check payload length before handing off buffers. Stereo 16-bit dither keeps independent channel state. Android checks transfer size before opening the USB session.

### 1.0.3 preview

- Documented the synthesis engine registry review and additional spectral band measurements. Hardened shared DSP finite-output handling and adjusted contact color and tom partial damping.

- Added stereo waveform overview at wide zoom levels with cancellable background analysis.
- Expanded voice-dependent gesture selection and applied bounded Brazilian Phonk RMS trims from the reference survey.
- Reduced oscillator phase wrapping overhead and suspended speculative preview preparation under memory pressure.

- Added linked slice duplication, group movement, attack zoom and precise duration readouts.
- Protected the first five milliseconds of new voices during voice stealing and shortened same-sample choke fades.
- Reduced idle FM clap calculations and additive phase wrapping overhead. Cancelled queued attack preparation when the app leaves the foreground.
- Serialized kit writes across processes and rejected saves based on stale session revisions. Checked cached PCM files before reusing them.
- Refined HYB level trims from peak-relative RMS reference measurements.

- Added Slicer group reversal, automatic waveform height and bounded onset ranking.
- Tuned HYB hit diversity using [resonance measurements](docs/strike-resonances.csv). Highlighted rotary values that differ from reset.
- Guarded native preview against irregular stereo buffers, sustained DC bias and abrupt endpoints.
- Retained a previous session manifest and its referenced audio. Audio cleanup pauses when a recovery archive cannot be read.

- Added bounded pad waveform thumbnails, fine sideways knob drags and discrete morph steps.
- Refined HYB tom coupling, snare wire pressure and pedal bounce. Reduced peak gain on harder contacts outside driven styles.
- Added selected-slice framing, onset navigation, fade guides and optional preview RMS matching. Empty onset scans preserve the current cuts.
- Reduced the cue cache budget under memory pressure and guarded analysis completion against stale jobs.

- Refined instrument gestures with an additional survey of attacks, decays and band energies. See [measurements](docs/strike-envelopes.csv).
- Linked targeted attack and tail mutations, reduced resonance and feedback excursions, and added a retry for unchanged controls.
- Added vertical waveform zoom, adaptive silence detection and multiband onset scoring.
- Reduced batch parallelism under heap pressure and bounded RIFF chunk traversal.

- Applied measured instrument corrections to new expressive HYB kits, with seeded contact and damping variation. Skipped clap state on other voices and precomputed modal weights.
- Slicer preserves transients when snapping automatic cuts and refines the estimated tempo near whole 4/4 loops. Peak calculation supports cancellation.
- Local grids distinguish sample rates and check for conflicting edits before replacement. Matching legacy grids are imported on reopen.
- Windows restores the machine theme when the saved theme is unavailable. Slicer controls expose selection state and longer Windows labels have hover text.

- HYB varies noise excitation with velocity on snares, toms, hats and cymbals.
  Metallic patches use separate resonance ratios for hats, bells and edges.
- Slicer adds half/double tempo and 4/4 length hints, retains grid settings locally,
  and allows retrying failed writes. High sensitivity admits quieter isolated hits.
- Zoomed waveform bins share one table of frame boundaries across channels.
- Windows rotary controls support arrow keys and show full names and values on hover.
- Android debug artifact renamed to `404BOOM-android-debug-apk`.

- Added eight-roll genre and seed history, attack snapping, close-hit detection and source/slice comparison. Added proxy measurements for the three HYB styles without dedicated recordings.
- Adjusted Android synthesis concurrency for heat and battery saver, released generated caches under memory pressure and shortened the Oboe queue on negotiated low-latency streams.
- Handled WASAPI event and buffer-release failures during device changes. Kept the session writer alive after recoverable snapshot errors.

- Added 24 strike profiles across supported instruments, refined HYB contact and short tails, varied FM and additive high-frequency decay, and adjusted mallet contact. New generations can differ for previously used seeds.
- Added Slicer pulse and pitch estimates, swing, beat snapping, silence splitting, per-slice readouts and Windows one-frame shortcuts. Improved stereo zoom and marker persistence.
- Prioritized the selected pad during interactive rendering. Tightened validation of WAV frame alignment and format chunks. Added guards around concurrent export requests.

- Moved TR-606 from OLD to VA / 6X6 with Classic, Acid, Electro and Industrial kits. Added eight circuit controls and adjusted envelopes using [external one-shot measurements](docs/606-reference.csv).
- Added Electro-Funk, Micro-House and Afro-Tech to VA, Baile Funk, Shatta/Bouyon and Pluggnb/Rage to HYB, IDM Glitch, Hyperpop and Footwork/Juke to FM, and Dub Techno, Perreo and Baltimore Club to 808.
- Added three mutation strengths, adaptive pad labels and MIDI reconnection safeguards. Adjusted voice stealing and choke handling at full polyphony.
- Removed GRV, SEQ and unused USB pattern BIN operations. The shared playback module is now `:core:live-audio`.
- Added bank and stereo frame checks before export. Windows folder exports check the staging directory and cancellation before publication.

- **`[OLD]` now contains 12 synthesized drum machines.**
  - Added **Korg DDD-1 (1986)** (`MACHINE=22`, 32 kHz float), **Alesis HR-16 (1987)** (`MACHINE=23`, 32 kHz float), and **Yamaha RX5 (1986)** (`MACHINE=24`, 32 kHz float, **48 voices across 3 banks**: `Kit A` standard, `Kit B` Heavy/E-Tom/FX, and `Kit C` Latin & Perc — calibrated from KB6 references).
  - Switched **TR-707** and **TR-727** recalibration to clean 24-bit/float end-to-end (eliminates `-53 dBFS` 8-bit linear quantization noise floor on decaying tails).
- **`[CHP]` Expanded to 15 hardware families × 8 curated styles = 120 genres**:
  - Removed 48 Lo-Fi `[CHP]` genres (with backward-compatible legacy migration via `ChipDrumSynth.parseGenreOrNull`).
  - Added **SID 8580 PAL**, **Philips SAA1099**, and **Commodore Amiga Paula 8-Bit** (`ExtendedChipKits.kt`), 2-pass hardware calibration across all 15 chips, 60 Hz tracker arpeggios, `CHIP_BREAK_GROOVE`, `chp.arp` / `chp.punch` / `LED` knobs, and DC blocking.
- **`[808]` now offers 19 curated genres.**
  - Added `ACID_303`, `DETROIT_REESE`, `ELECTRO_808`, `TECHNO_RUMBLE`, and `UK_GARAGE` to `CuratedGenreSets.sub808`, lowered `subProtect` crossover (`48..260 Hz`), added drive-aware harmonic sustain floor, 5 dedicated `[808]` grooves, and smart `808.res` / `808.accent` / `808.unison` knobs.
- **`[HYB]` Expanded to 14 calibrated genres**:
  - Added **`HOODTRAP_JERSEY`** (calibrated from 1,273 WAVs in `jerk_hoodtrap kits`) and **`DRILL`** (calibrated from 9,143 WAVs in `LEAK DRILL KITS`) with matching `HOODTRAP / JERSEY` and `UK DRILL` grooves.
- **UI & Full Audit Hardening (Lots A/B/C/D + Pass 2)**:
  - Exposed `[RDO]`, whole-bank snapshot `[+A]`/`[+B]`/`[A/B]`, and `MutateIntensity` (`SUBTLE`/`MED`/`WILD`) in the UI, and unified the Android `[TWK]` popup on `SynthKnobBank`.
  - Fixed `Sid8580Kit` combined pulse+saw DC bug, `KitShaper.suggestedBpm()` for new chips, `VaVoiceRenderer` TR-808 Conga/`BRIDGE=0%` drones, `[CHP]` 9-knob overflow, `[OLD]` `VCA` exponential decay, live-preview Undo corruption, Desktop `SupervisorJob`/`Ctrl+S`/autosave flush/`JvmSp404MidiBackend`, `PcmStorageIo`/Vault ZIP limits, `JniBridge.cpp` truncation parity, `OboeAudioBackend` stereo fallback, `AudioCore.h` groove fade race, and ASan/UBSan C++ CI.
- **16-pad specialization & calibration across engines**:
  - **`[ADD]`**: Curated 12 genres with `AdditiveGenreProfile` and replaced generic instruments (`SYNCLAVIER_RESYN`, `VOCAL_FORMANT`, `HANDPAN_STEEL`).
  - **`[PRC]`**: Streamlined to 12 calibrated genres (`MembraneCalibration` 12/12) with `MembraneGenreBlueprint`.
  - **`[LAT]`, `[AFR]`, `[ASI]`**: Specialized remaining generic pad labels/voicings across all 16 pads while preserving all `LatReferenceVoicing` and `AsianPercCalibration` matches.
  - **`[808]`**: Per-genre slide timing (`JERSEY_CLUB`/`DNB_ROLLER`/`UK_GARAGE` tight, `TRAP_DRILL`/`PHONK_DRIFT`/`DUB_REGGAE` lush), `S_CURVE` on `SHATTA`/`BAILE_FUNK`, and woodier `ALT` pocket drive for `AMAPIANO_LOG`.
  - **`[ENG3]`**: Added `OLD` pedal hi-hat detection (`RX5 PHH`) so `[HH]` Pedal slots draw from `[OLD]`.
  - **`[HYB]`**: Two calibration passes for `BOOM_BAP_NY` against 1,183 reference WAVs, plus refined articulation across all 11 other `[HYB]` genres.
- **Warning & safety cleanup**:
  - Removed redundant `out` projections in `KitShareCodec.kt` and `PresetVaultStorage.kt`, simplified null guard in `FormatT8kT6k.kt`, and guarded `addSuppressed` against null in `Sp404UsbBankExporter.kt`.

- HYB now generates tempo-aware envelopes, instrument trims and seeded variations for all twelve styles. Added a six-resonator metal layer, staggered clap strikes, split-band saturation, Jazz Hop brush attacks, Dusty Lo-Fi pitch drift and IDM rhythmic gating.

- **New `[HYB]` 3-Layer Hybrid Drum Engine (replaces `[MDL]`)**:
  - Architecture: Layer 1 Body (`VA_SINE`/`VA_TRI`/`VA_SAW` with PolyBLEP or lazy 4-mode + damped comb resonator with sustained tonal/cowbell core), Layer 2 Transient (`FM_2OP` Nyquist-clamped or rate-invariant `HP_CLICK`, bypassing body LPF on kicks), Layer 3 Noise (`WHITE`/`PINK`/`BROWN`/`LFSR` rate-invariant through resonant multimode SVF `LP`/`BP`/`HP`), plus sub-protected SP-1200-style grit/drive and 24 ms anti-click tail fade.
  - HYB offers 19 genres plus `ANY`, root-note tuning for kicks and dedicated log drum and cowbell voicings.
  - Voice-contextual 8-knob panel (`PITCH`, `DECAY`, `TONE` + 5 best params per voice; vinyl crackle/`DUST` removed) and 4 quick-cycle pills (`[BODY]`, `[ATK]`, `[NOISE]`, `[FLT]`).
  - HYB accepts only native HYB banks and share codes. The African percussion engine retains its own synthesis path.
  - Corrected key and scale tracking for the kick, log drum, toms and pitched percussion. Click-based hats expose BODY instead of an inactive FM ratio.
- **UI, Controls & Editing**:
  - Added 8 TR-style rotary knobs on Android (`TrRotaryArcCanvas` with optimistic `pendingNorm` drag) and 8 flat sliders on Desktop across all engines including `[OLD]`.
  - Compacted Android `AndroidPadQuickBar` (`[TWK]`, `A/B`, `UNDO`, `REROLL`, `MUTATE`) onto a single row above the 4×4 pad grid.
  - Added multi-level per-pad Undo/Redo (10 snapshots/pad, `Ctrl+Shift+Z` on Desktop), whole-bank A/B snapshots, `MutateIntensity` (`SUBTLE`/`MEDIUM`/`WILD`), and Android MIDI CC `1..8` mapping with live readout.
- **Slicer Studio (`[SLICER]`)**:
  - Added optional SCRUB audition, single-frame marker edits, adaptive fades, manual sorting and CSV import. Undo and redo include the tempo and normalization choice.
  - Slicer ZIPs support 16-bit PCM at 44.1 or 48 kHz. The CSV keeps 48 kHz source coordinates. Direct USB bank transfer remains Android-only at 48 kHz.
- **Performance & Windows Desktop Portable**:
  - Fast 48 kHz / `2×` interactive preview across all engines, 8-worker parallel roll with progressive `onPadReady` updates, and `RawSynthCache` (LRU 64).
  - Bundled `boom_audio.dll` with static MSVC runtime (`/MT`), WASAPI `eMultimedia`/`GetMixFormat()` fallback, hardened JavaSound fallback, TR Manager desktop theme, and isolated desktop MIDI inputs.
  - Desktop saves use file-backed storage, staged ZIP exports, and Windows portable ZIP packaging via GitHub Actions.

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
