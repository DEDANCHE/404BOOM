# Percussion bank audit corrections

Branch: synthesis/bank-audit-fixes. Parent: 9df7f7a. Synthesis implementation commit: 41c90ec. Scope: LAT, ASI and AFR synthesis plus their shared peak/stereo treatment.

## Implemented

- Musical register selection chooses actual scale notes rather than forcing MIDI-derived pitches to arbitrary Hz bounds. Bonang Lo/Hi stay ordered, bell pairs use a common scale/register reference, and AFR melodic instruments preserve scale membership. Bonang and Kenong no longer inherit an unintended six-semitone pitch-drop default.
- Kebero rim has dedicated short inharmonic rim modes, a contact transient and reduced bass-cavity weighting. Kebero bass, mid, open and slap use a separate skin profile; higher-register slap strokes have their own modal balance and contact noise.
- Krar uses harmonic plucked-string modes with a contact-position spectrum and frequency-dependent damping. Masinko uses harmonic modes, a longer bow attack, modest vibrato and separately filtered friction noise. These are lightweight synthetic approximations, not measured or validated acoustic instrument replicas.
- Pandeiro uses a frame membrane and a separate inharmonic jingle component instead of a muffled surdo assignment.
- Janggu head ratios/cavity differ from taiko; hyoshigi wood modes differ from taiko rim. LAT contact weighting, heel/toe timing and cuica moving-formant/friction synthesis improve articulation using existing patch controls. Hyoshigi bounce and djembe flam timing respond to existing brightness/rattle controls.
- Newly generated LAT/ASI/AFR patches use CLEAN_16BIT instead of randomly applying bit reduction. Existing saved patches still retain their explicit vintage setting. No lo-fi filter was added.
- These three families receive transparent whole-buffer attenuation only when necessary to meet a -1.5 dBFS sample-peak ceiling after final shaping and stereo rendering. It does not add compression, makeup gain or a louder RMS target.
- Their default stereo panning is one quarter of the previous pan amount, with decorrelation width reduced from 0.30 to 0.10. Low anchors stay centered; other engines retain their previous policy. Mono remains available through the existing PCM path.
- Bossa's bell is named Agogo Bossa rather than Campana Dembow. Masinko Bow replaces the misleading Masinko Tine name for newly generated Ethio kits.

Full tails and existing FULL/MED/TIGHT choices are retained. No destructive shortening of gong or drum decays is applied. New voice enum values are appended, preserving existing enum order and old patch fields.

## Precision and scope

The app's current synthesis/pad/output contract uses ShortArray. A float32 output container cannot recover precision already quantized to that representation. Changing the entire audio/output contract would extend into the excluded native/export work. This change therefore keeps that contract and does not claim genuine float32 synthesis delivery.

Replacement reference banks use accurately labeled 48 kHz / PCM16 / stereo WAVs, with full patch parameters and source revision. They are newly generated C2 Natural Minor / seed 404 kits, not exact reconstructions of the uploaded banks (which did not contain complete patch seeds or version metadata). Original archives remain unchanged. The standalone verification harness creates these artifacts; app export and USB functions are not modified, including their existing README behavior.

Optional architectural proposals from the audit—new UI controls for every instrument, arbitrary tuning systems, a full physical string solver and an end-to-end float pipeline—are not represented as bug fixes. Existing knobs now influence more articulation detail. No acoustic authenticity or subjective listening approval is claimed.

## Validation

A complete run passed **69 tests**, including the six new bank-regression tests. After the final kebero-skin and independent bow-filter adjustments, the affected suites passed **40 tests** (23 existing audio regressions, 11 earlier synthesis-review tests, and 6 percussion-bank tests), with no failures/errors. The final check was targeted; it was not a second full-suite run. Full-run XML evidence and final-run results are retained in the workspace review-tools directory.

The new regressions check all 12 root pitch classes across all 9 available scales and 8 seeds (864 root/scale/seed combinations), musical register/order, metadata-only generation, dedicated model selection, clean generation across genres, actual harmonic string modes, rim/body contrast, pandeiro jingle energy, deterministic output, zero level and cancellation. A 48-pad render test also checks mono/stereo peak ceilings, endpoints, stereo balance and correlation.

The final optimized audioPreview APK built successfully. ELF LOAD and APK ZIP alignment checks passed for all eight arm64-v8a/x86_64 native libraries. The APK and bank ZIP entries also passed independent CRC/size checks.

The APK was installed in the separate 404BOOM Audio Test app on the connected Pixel 8 Pro. The system reported a successful cold launch in 340 ms. After the user unlocked the phone, fresh LAT, AFR and ASI generation completed in the visible UI. The Ethio preset displayed Kebero Rim, Krar Pluck and Masinko Bow. The same app process remained running and its AndroidRuntime error log contained no crash entries during the checks. This is a startup/generation smoke test, not a listening, audio-latency or thermal benchmark.

## Corrected reference banks

All 48 new WAVs were independently re-read and verified as 48 kHz PCM16 stereo, nonempty/non-silent, with valid RIFF sizes, finite decoded samples and zero-valued channel endpoints. All three bank ZIPs have 16 WAVs plus README, full patch manifest and measurements; the combined download contains all three bank folders. Every ZIP entry passed CRC verification.

| Bank | Highest sample peak | Largest L/R RMS imbalance | Lowest L/R correlation |
| --- | ---: | ---: | ---: |
| LAT | -1.5003 dBFS | 2.069 dB | 0.9921 |
| ASI | -1.5003 dBFS | 1.711 dB | 0.9891 |
| AFR | -1.5003 dBFS | 1.851 dB | 0.9904 |

These are new reference generations; they do not overwrite the uploaded archives. Existing saved PCM remains unchanged until regenerated. The replacement bank files include truthful PCM16 format documentation rather than implying additional float precision.

## Generation cost

Desktop JVM comparison: two warm-ups per path, five alternating timed passes, median of complete kit synthesis plus KitShaper. Both paths use the same genre, root C2, Natural Minor, seed 404, HARD 127 and FULL tails. Original generator/KitShaper object bodies were preserved from parent 9df7f7a and compiled against compatible current patch types. Stereo rendering, ZIP packaging, Android/UI overhead and playback are excluded. A source-equivalent AudioDecoder normalization stub allows the app's synthesis path to run on the desktop JVM.

| Engine | Original median | Corrected median | Change |
| --- | ---: | ---: | ---: |
| LAT / Bossa | 898.66 ms | 981.64 ms | +9.2% |
| ASI / Taiko | 1378.90 ms | 1204.41 ms | -12.7% |
| AFR / Ethio | 557.23 ms | 536.87 ms | -3.7% |

LAT has additional frame/jingle and articulation processing. ASI/AFR were faster in this reference workload. Generation changes intentionally alter the patches selected from a given seed, so this is a representative same-seed kit comparison rather than a controlled identical-patch microbenchmark. Do not project these desktop numbers onto phone timing or claim every engine became faster. No extra oversampling stage was added.

## Delivered artifacts

- 404BOOM-percussion-bank-fixes.apk — isolated optimized test app.
- 404BOOM-corrected-percussion-banks.zip — all three corrected reference bank folders.
- 404BOOM_LAT_BANK_A_FIXED.zip, 404BOOM_ASI_BANK_A_FIXED.zip, 404BOOM_AFR_BANK_A_FIXED.zip — individual banks.
- validation.json and artifact-hashes.json beside the individual bank downloads.

Artifacts are in the workspace deliverables directory. Oboe/native playback, export, USB, build configuration and UI implementations are unchanged. No push or merge to main was performed.
