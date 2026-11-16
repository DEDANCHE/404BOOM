# AFR review fixes — 16 November 2026

Branch: synthesis/afr-review-fixes. Reviewed parent: 7447783. Synthesis implementation: d5ac60e.

This change fixes all eight confirmed findings in AFR_ENGINE_REVIEW_2026-11-16.md and reduces the measured generation cost while retaining the dedicated-engine routing. AFR keeps twelve percussion voice types and ten genres. No string voices or lo-fi processing are added.

## Corrections

| Finding | Implemented behavior |
| --- | --- |
| Quiet modal voices exceed normalizer makeup range | AFR modal routes receive calibrated floating-point gain before the existing safety limiter, anti-alias stage and Short conversion: 6× for log/tama, 8× for bell/bar/rim and 32× for mbira. The global +12 dB normalization cap remains unchanged. The larger Mbira calibration also brings its body up relative to its sharp initial peak through the existing safety limiter. |
| RES / PNC have no effect | AFR-only resonant output filtering honors the full AFR Q range. PNC drives the appropriate wire/buzz or contact-noise parameters on every voice, including the upper part of its range. Cavity controls are also forwarded to meaningful receiver paths. |
| Upward Tama bend returns to base | A continuous AFR envelope moves from base to the signed destination when bendUp is true, or from the displaced pitch back to base otherwise. The inherited modal squeeze/release curve remains available unchanged to non-AFR callers. |
| Bass zero/sign/time settings ignored | Zero means no pitch motion; negative semitones keep their sign; time and direction work in membrane, modal and hand-percussion routes. AFR bypasses the membrane's forced minimum tension bloom. |
| Djembe becomes timbale above 320 Hz | Djembe Slap always uses the hand-membrane body. Tuning no longer selects a timbale or adds its fixed metallic ping. |
| Interruption fallback lost | AFR wraps caller cancellation with thread-interruption checks and forwards that guard into every receiver's sample loop. Both explicit callback cancellation and interruption work for all twelve voices. |
| Shekere cavity controls bypassed | AFR's shaker route includes the controlled cavity signal. Density controls collision density without selecting a different scrape/heel-toe stroke model at 0.7. |
| Valid high pitches silently clamp | AFR-specific membrane/hand paths honor the advertised 38–1800 Hz base-frequency range. Ordinary MembraneDrumPatch validation remains unchanged for other engines. |

## Isolation and compatibility

An internal AfricanRenderConfig and AFR-only receiver entry points carry the extra controls. Existing public renderer signatures and patch data formats remain unchanged. The ordinary membrane/modal/hand entry points retain their previous defaults; eight fixed default-renderer fixtures were checked against an independently compiled copy of the original source and were byte-identical.

Oboe/native playback, export, USB, UI implementations, build settings and the shared normalization policy are unchanged. The end-to-end audio contract is still PCM16/ShortArray; this is not a float32 pipeline migration. Existing saved PCM remains unchanged until regenerated.

## Generation cost and modal quality

All twelve modal attack partials remain available, subject to the existing Nyquist guard. AFR updates moving-pitch resonator coefficients every eight output frames while the pitch envelope itself advances continuously at the internal sample rate. Very quiet modes stop processing only after a conservative 18 decay constants plus an exciter-tail allowance. Reference comparisons cover all five modal geometries, with at most two PCM16 sample steps of difference from unpruned rendering in those fixtures.

AFR renders four or more requested pads with the existing bounded worker facility: caller plus one helper. Patch selection and seeds are determined before rendering. Metadata-only and small selective requests stay sequential. Full, selective and metadata-only generation preserve the same patch settings and requested pad PCM.

Desktop JVM timing: three warm-ups and five timed complete-kit generation-plus-KitShaper passes per version, medians. Both use C2 Natural Minor, seed 404, HARD 127, FULL tails, CLEAN master. The baseline is freshly compiled from pre-fix source snapshots of 7447783. Before and after use unchanged dependencies; the runs are sequential, with no Gradle build running. Stereo rendering, ZIP output, Android UI and playback are excluded.

| Genre | Reviewed rewrite | Fixed | Elapsed reduction |
| --- | ---: | ---: | ---: |
| Ethio | 522.65 ms | 385.81 ms | 26.2% |
| Amapiano | 646.30 ms | 461.68 ms | 28.6% |
| Shona | 583.50 ms | 429.82 ms | 26.3% |

These are representative desktop measurements, not phone-generation or audio-latency guarantees. They compare against the reviewed routing rewrite, not the older four-mode standalone AFR renderer. An earlier prototype dropped upper modes and was faster; the delivered version retains the full attack partial set instead.

## Level and artifact validation

All ten reference genres were rendered and shaped at seed 404. Every pad finishes within 3 dB of its policy target after its stored pad level; worst deviation is 2.80 dB. This is active-sample RMS using the app's threshold rule, not LUFS or a perceptual loudness certification. The existing -1.5 dBFS sample-peak ceiling is preserved.

| Ethio pad | Voice | Fixed active RMS |
| --- | --- | ---: |
| 1 | KEBERO_SKIN | -15.61 dBFS |
| 3 | KEBERO_RIM | -16.06 dBFS |
| 9 | TAMA_TALKING | -15.75 dBFS |
| 11 | GANKOGUI_BELL | -17.83 dBFS |
| 15 | BALAFON_BAR | -17.20 dBFS |
| 16 | MBIRA_TINE | -16.65 dBFS |

The combined reference ZIP contains 160 PCM16/stereo/48 kHz WAVs across ten genre folders, exact patch settings and source revision. It is a new reproducible reference set, not a recreation of uploaded unknown seeds. Independent checks verified every ZIP entry's CRC and size, every WAV's RIFF length/format, nonzero audio, zero channel endpoints and no duplicate PCM within each bank. Highest sample peak is -1.5003 dBFS; maximum L/R RMS imbalance is 1.620 dB; minimum L/R correlation is 0.9904.

## Tests and phone check

The complete Android build and full unit suite passed **79 tests**, including ten new AFR routing regressions. Tests cover controls on every voice, signed/timed bends, zero bend, settled Tama pitch, high-pitch skin rendering, djembe continuity across 320 Hz, shekere cavity/density independence, levels/headroom across all ten genres, deterministic selective/parallel generation, cancellation, and quiet-mode pruning against unpruned references. All twelve voices also showed monotonic RMS response at velocities 16, 64 and 127 in a separate probe.

The optimized audioPreview APK built successfully and passed ELF LOAD / ZIP alignment checks for all eight arm64-v8a and x86_64 native libraries. It was installed as the separate 404BOOM Audio Test app on the connected Pixel 8 Pro. The OS reported a successful cold start in 294 ms. After unlocking, fresh Ethio and Amapiano generation completed in the visible UI. On a selected Mbira pad, PNC changed from 38% to 53% and RES from 1.3 to 1.7, with rerender completion shown in the app. The app's AndroidRuntime error log remained clear during these checks.

A final test-only strengthening additionally checks callback cancellation after sample processing begins and interruption set during rendering, rather than only an already-interrupted entry. The strengthened ten-test AFR suite passed in a separate focused Gradle run. Production source was unchanged after the 79-test full run.

No calibrated listening, full-parameter-domain proof, exhaustive aliasing null test, thermal benchmark or Oboe stress test is claimed. The level tests use one deterministic reference seed per genre; metadata/scale tests cover more roots/scales/seeds. New timbres and transient balance should be auditioned with the included reference banks.

## Deliverables and evidence

Workspace deliverables:

- 404BOOM-AFR-review-fixes.apk
- afr-review-fixes/404BOOM-AFR-fixed-reference-banks.zip
- afr-review-fixes/AFR-fixed-levels.csv
- afr-review-fixes/validation.json

Reproducible probes, original source snapshots, before/after timing logs, default-renderer hashes, velocity results and full-suite XML are in review-tools/afr-fixes-2026-11-16. No push or merge to main was performed.
