# Synthesis review fixes — 15 November 2026

Branch: `synthesis/review-fixes-no-oboe`. Baseline: `e7835632af70e3ef68f339841fb54a64246ae4f2`.

This change addresses all ten concrete non-Oboe findings in the 15 November synthesis review and standardizes the affected render paths. Oboe/native playback, JNI, stream lifecycle, export, and USB implementations are unchanged. No new lo-fi filter or preset fields are added.

## Corrections

| Review finding | Result |
| --- | --- |
| ADD valid-patch crash | The noise/formant cutoff lower bound is capped by the upper bound, so independently valid parameters cannot construct an empty clamp range. |
| CRD discontinuous pitch cache | Skipped envelope updates retain the existing pitch ratio. Wow/flutter has a separate multiplier and continues without resetting the pitch envelope. |
| HYB metadata-only rendering | Every additional source set is derived from requested destination pads, including world percussion and upper melodic/effect pads. Empty requests produce no PCM. Engine routing uses an exhaustive enum instead of string identifiers. |
| STB missing sub-octave | Each organ/unison voice has an independent integrated half-frequency phase, rather than halving a wrapped fundamental phase. |
| BRS/PLK missing ninths | Chord rendering uses the complete interval list, preserving ninths and other extensions. Oscillator normalization follows the actual voice count. |
| ASI chappa filter interaction | Splash and modal body now have independent high-pass state and each advances at the correct sample cadence. |
| CHP random-divider bypass | Random arpeggio notes are latched until the divided note clock advances. Fixed seeds remain deterministic. |
| BRK bass attenuation | The bus DC blocker derives its pole from a 4 Hz cutoff and the actual render rate, replacing the fixed pole that cut into kick fundamentals. |
| BRS/PLK/STB anti-alias gap | All three use the shared oversampled post chain and proper decimation. Brass no longer downsamples with a two-sample average; pluck/stab saturation no longer runs directly at output sample rate. |
| New-renderer cancellation | PRC, BRS, PLK, STB, AFR, and ASI accept cancellation callbacks, check inside their sample loops, and respect helper-thread interruption. KitShaper and generators forward cancellation. |

## Shared rendering behavior

All generators now return raw rendered PCM. Final kit normalization is performed once in KitShaper, with pad gain applied afterward. This removes the older generator-level passes in ADD, CRD, LAT, BRK, SFX, and BNT as well as the renderer-level passes in BRS, PLK, and STB. Direct generator consumers should call KitShaper when they require the normal application headroom/dynamics policy.

The ten newer patch validators now preserve an explicitly zero level rather than raising it to 0.05. Existing nonzero presets retain their level values. No stored patch format changes or migrations are required.

Pluck and club-stab oscillator, envelope, filter, chorus, and echo timing all use the internal render rate. The final output remains mono 48 kHz PCM. Standard rendering uses 2× processing; strongly driven upper-register pluck/stab patches use 4× processing. Musical envelope durations and delay times do not scale with the oversampling factor. Echo smoothing preserves its physical decay time, and the phaser all-pass coefficients preserve their original −90° frequencies at the higher processing rate.

These corrections intentionally change affected sound: extended chords gain their missing tone, the organ gains a real sub-octave, breakbeat kicks retain more bass, pitch sweeps stop switching discontinuously, and output limiting/decimation becomes consistent. Existing stored PCM is unchanged until regenerated.

## Validation

A complete suite passed **62 tests** after the synthesis, normalization, and zero-level corrections. Following the final echo/phaser rate-coefficient adjustment, the two affected audio suites passed **34 tests** (23 existing audio regressions plus 11 synthesis-review regressions), with no failures or errors. This was a targeted final recheck, not a second complete suite.

New regressions cover valid additive boundary combinations, every hybrid metadata route, selective rendering and seed preservation, random arpeggio speed, ninth-tone spectral presence, organ sub-octave presence, pitch-cache switching suppression, kick fundamental retention, mid-render cancellation, raw-PCM generation, zero-level silence, and effect time/frequency preservation under oversampling.

The optimized, non-debuggable `audioPreview` APK built successfully. ELF LOAD alignment and APK ZIP alignment checks passed for all eight packaged native libraries across arm64-v8a and x86_64. Native libraries were rebuilt from unchanged source/configuration; this branch does not alter Oboe or native playback.

The APK was installed as the separate **404BOOM Audio Test** app on the connected Pixel 8 Pro. Startup displayed the app without the earlier compatibility dialog. Stab, pluck, brass, and hybrid kits populated in the UI; explicit fresh random-generation checks completed for pluck, brass, and hybrid. The same app process remained running, and its AndroidRuntime error log contained no crash entries during these checks. These are startup/render smoke checks, not exhaustive listening, real-time latency, thermal, or Oboe stress tests.

## Generation cost

Desktop JVM measurements compare the original and corrected complete single-pad render-plus-KitShaper pipeline using the same MIN7/root-48/250 ms/level-1 patch. Each path had three warm-ups and five alternating timed passes; values are medians. They are not phone timings.

| Engine | Original | Corrected |
| --- | ---: | ---: |
| BRS | 49.15 ms | 55.28 ms |
| PLK | 13.30 ms | 25.10 ms |
| STB | 11.12 ms | 22.63 ms |

Proper anti-aliasing adds processing: PLK/STB are about twice as costly in this short-patch test, and BRS about 12% higher. This change should not be described as making every engine faster. Removing duplicate normalization and unwanted HYB source rendering avoids other work; no aggregate phone-speed improvement is claimed.

All 15 HYB metadata-only presets produced zero PCM buffers. In one sequential desktop probe, the first cold request took 102 ms and subsequent presets took 1.8–18.6 ms. These mixed cold/warm timings are diagnostic, not a controlled speedup ratio against the earlier review.

The review's optional new physical-model architectures, new user-facing timbre controls, true stereo playback, and native/live-808 redesign ideas remain separate proposals. This branch fixes the concrete synthesis defects; it does not claim to implement or validate new acoustic instrument models.
