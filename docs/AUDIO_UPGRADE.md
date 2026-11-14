# Audio upgrade and validation

Branch: `audio/oboe-synthesis-upgrades`. Baseline: `86c208f8d3f07762ae23ada98bdc7111a1bdf6a2`. Work dated 14 November 2026. The work was initially kept local; the user subsequently authorized committing, pushing, and merging to main on the same date. Export and USB implementations are outside the scope.

## Playback

Oboe 1.11.0 replaces the AudioTrack preview mixer. The native callback mixes immutable samples with a fixed voice pool, bounded SPSC command queue, within-buffer event offsets, fading choke/steal tails, and audio-frame groove timing. A serialized control worker owns sample upload/retirement, stream recreation, routing, and lifecycle transitions. Expensive sample rendering remains outside the audio callback.

The optional live 808 adds persistent phase, legato/retrigger, held gates/note-off, glide, and oversampled oscillator/filter processing. Sample playback remains the default. Master-color processing uses the rendered sample path. Live and sampled paths are separate implementations; bit-exact sound parity is not claimed.

Live playback caches fixed patch constants, bypasses unused waveform calculations, and updates only the selected filter. The large Compose screen is split into independent sections to avoid a device verifier failure seen in the initial nondebuggable preview. See [PHONE_VALIDATION.md](PHONE_VALIDATION.md) for the final startup and generation results, including the remaining modal timing difference.

Bass and hat choke groups are independent, including hybrid kits. Shared groove patterns map musical roles to each engine's actual pad layout. Callback logs report buffer frames, underruns, dropped commands, maximum processing time, and a histogram-derived p99 upper bound. These measure processing, not physical tap-to-speaker latency.

## Synthesis changes

| Engine | Changes |
| --- | --- |
| VA | Noise-color Q reaches snare/clap/shaker noise; clap bursts cannot restart from exponential underflow; continuous filter topology; shared articulations. |
| FM | Independent continuous phase for the 1.58 snare partial; per-note chord/sideband guards; continuous filter topology; shared articulations. |
| Modal | Larger low-frequency waveguide buffer; continuous fractional delay; cached delay tuning; bending modal weights and sufficient long-tail allocation; shared articulations. |
| Chip | DPCM output envelope; authoritative 7/15-bit LFSR selection; fractional clock accumulation; random arpeggiation changes on clock ticks; shared articulations. |
| PD/grain | Hat high-pass follows the combined signal; actual-frequency guard for the dual oscillator; sufficient freeze-tail allocation; shared articulations. |
| 808 | Bandlimited triangle, pitch-aware sub guard, protected clean sub, high-passed Reese sides, defined release tail; log/donk attack textures, tempo-based rumble, and optional resonant ladder-style acid filter. |

Shared drum articulations include pedal chick, sidestick, muted/slap gestures, ride bell, and directional shaker strokes where applicable. These are synthesized gestures, not exact acoustic or historical hardware models. Shared DSP also moves intentional limiting before downsampling, strengthens IIR/FIR anti-alias filtering, removes per-sample crossover Pair allocation, preserves pad gain after normalization, and trims inaudible tails.

## Generation regression

The initial upgrade rerendered cached HARD-127 pads during shaping; dynamic modes could also render a full kit twice. All seven UI roll paths now construct patch metadata first and render each unlocked pad once at its intended velocity. Shaping reuses populated HARD-127 PCM. A bounded helper thread plus the caller renders pads in parallel on devices with at least four processors. Seeded patch/velocity selection happens before parallel processing, preserving deterministic results. Modal delay compensation no longer repeats expensive trigonometry for a stationary pitch. Unused 808 texture processing is skipped. Shared post-processing caches fixed distortion gain/normalization constants outside the sample loop, with a regression against the reference transfer curves.

## 16 KB compatibility

The reported APK had 4 KB LOAD alignment in `libboom_audio.so`. The inspected graphics-path, Oboe, and C++ runtime libraries already had 16 KB alignment. NDK 27 now receives `ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON`, and both native targets explicitly link with 16 KB maximum/common page sizes. `tools/Verify-ApkAlignment.ps1` checks every packaged arm64/x86-64 library's LOAD segments and APK ZIP alignment. Making the app nondebuggable alone would not repair this defect.

## Builds

Use JDK 21, Android SDK 35, NDK `27.2.12479018`, and CMake `3.22.1`:

```powershell
./gradlew.bat testDebugUnitTest assembleAudioPreview
./tools/Verify-ApkAlignment.ps1 -Apk app/build/outputs/apk/audioPreview/app-audioPreview.apk -Sdk $env:ANDROID_HOME
```

`audioPreview` is a nondebuggable, debug-key-signed local test build with application ID `com.dedanche.sp404companion.audio`; it installs separately from the original app. Debug has the same test application ID. The regular release application ID is unchanged. Native playback uses `-O2` even in debug builds.

The test variants include `AudioBenchmarkActivity` and frozen original DSP fixtures under `src/debug/.../baseline` to allow same-device comparisons. Those fixtures come from the baseline commit above and are excluded from the normal release build. Launch the benchmark only on the `.audio` package. It compares one complete Electro 808 kit and pads 0/2/4/11 of five representative drum kits, with seed 404 and HARD-127/FULL shaping. It is a focused comparison, not exhaustive performance coverage.

## Completed checks

- JVM suite: 33 tests, zero failures/errors, including 12 new audio regressions.
- Native core tests on the connected Pixel 8 Pro: within-buffer timing, arbitrary buffer sizes, choke isolation, stealing fades, swing, 100,000-command SPSC concurrency, live 808 pitch/gates, and zero callback allocations passed.
- Earlier debug playback observation: approximately 53,000 callbacks, zero reported underruns or dropped commands; p99 processing upper bound 1,024 microseconds. This is one device/session, not a latency guarantee.
- Earlier three-pass debug Electro 808 comparison: original median 27,575 ms; upgraded 15,184 ms. Debug timings include substantial interpreter/debug overhead; see the final phone results for the optimized build.

The connected phone reports a 4,096-byte memory page size. APK ELF/ZIP alignment is checked, but execution on an actual 16 KB runtime remains to be tested. Remaining validation also includes matched-level listening across all styles, physical latency measurement, sustained worst-case UI/render/playback load, and more Android devices. Optional live drum ports and exact vintage DAC/chip emulation are future work; PCM drum playback is retained deliberately.
