# BRK synthesis engine — deep review, 16 November 2026

> Historical review baseline: the measurements below apply to 706e5cf. The subsequent source implementation is described in [BRK_FIXES_2026-11-16.md](BRK_FIXES_2026-11-16.md). No build or tests have been run against that implementation.

Scope: BreakbeatKitSynth.kt, its generated patches, tweak mapping, and the existing KitShaper loudness policy. Current source reviewed at 706e5cf on synthesis/djembe-refinement; BRK production source remains unchanged from 49aba30. The second pass adds multi-seed, full root/scale, boundary and per-voice timing evidence. Oboe, USB and export implementations were excluded. No APK was rebuilt for this review. This is a review, not an implementation of BRK changes. No new lo-fi processing is recommended.

## Findings, ordered by priority

### P2 — PIT is ineffective for clap and shaker

BreakbeatKitSynth.kt:214–242, plus baseHz-dependent sub protection at line 176. The SHAKER and CLAP synthesis branches never use carrierHz to tune their sound. With otherwise identical seeded patches, 220 Hz and 600 Hz produce byte-identical PCM for each voice. The visible PIT display and adjustment still change carrierHz (RandomPadGeneratorViewModel.kt:435,3162). Below 120 Hz, that parameter changes sub-protection routing instead of the instrument's pitch, so it is not a consistent workaround.

Suggested fix: give clap a tunable noise/formant band and shaker a tunable bead/resonator band, or explicitly disable PIT for those voices. Keep band limits independent of the general low-frequency safety crossover. Regression: changing PIT in both directions should cause a continuous, intentional spectral change while decay and burst timing stay stable.

### P2 — Unrelated tweaks silently reduce snare-wire mix

RandomPadGeneratorViewModel.kt:3166 clamps wireSnareMix to 0.95 on every tweak, even when punchDelta is zero. BreakbeatPatch.validated() permits 1.0 and the generator legitimately creates values above 0.95. Consequently a pitch-only, tone-only, decay-only, drive-only or room-only tweak can also alter the wire sound, while the displayed PNC amount stays unchanged.

In a metadata sweep of 100 JAZZ_BRUSHES seeds, 78 of 400 snare/clap patch instances exceeded the tweak cap, affecting 63 of those 100 kits. Seed 1's Break Snare and Brush Swish both start at 1.0 and become 0.95. The first five affected cases were rendered before/after the wire-only change and all produced different PCM. The desktop probe reproduces the exact adjustment expression; it does not instantiate the Android ViewModel or claim a new phone UI test.

Suggested fix: retain the existing wire value when PNC is unchanged, or consistently use the validated 0..1 range. Test that each unrelated knob preserves wireSnareMix exactly, including generated and imported values at 0.96 and 1.0. Evidence: extended/tweak-crosstalk.csv.

### P2 — Claps miss the existing kit loudness target by approximately 3–8 dB

BreakbeatKitSynth.kt:233–242 and KitShaper.kt:343,378. Across all six genres, seed 404, HARD_127/FULL, clap active RMS is −21.90 to −19.75 dBFS. Its existing policy target, including the patch's 0.88 level, is approximately −15.61 dBFS. Other instruments use their respective role targets; this is not a comparison that requires hats to be as loud as kicks. Clap peaks are already near −1.56 dBFS in most banks. This suggests insufficient sustained energy relative to the short burst peaks, rather than simply insufficient overall gain.

Suggested refinement: balance the four burst levels and later noise body; use a dedicated transient/body balance if necessary. Check crest factor and perceived level with listening as well as active RMS. Do not blindly raise global gain or the normalization ceiling: that would push the existing peaks harder. The second pass extends this to seeds 1/7/73/404: all 24 claps are below target by 3.38–8.24 dB, averaging 5.28 dB. The other eight generated voice types stay within 0.43 dB of their respective role targets across the remaining 360 pads. Evidence: kits.csv and extended/levels-384.csv. Listening has not been performed, so the measurements establish a mismatch with the current policy, not a universal preferred clap loudness.

### P2 — Frequency clamps break kick and tom root tracking

BreakbeatKitSynth.kt:361,439–441. Frequency clamps are applied after deriving scale-note frequencies. Those clamps collapse multiple roots onto the same pitch; the seeded ±6% variation then repeats exactly. For SOUL_BREAK_70S / natural minor / seed 404, low tom is 141.15909 Hz for MIDI roots 37–47. All three tom carrier values are identical for roots 40–47: 141.15909 / 181.54669 / 233.47699 Hz. The low tom even exceeds its nominal 135 Hz pre-variation cap after variation.

The kick has the same class of problem: roots 37/38/39 all produce 67.45128 Hz, while roots 40/41/42 all produce 47.612667 Hz, for the same SOUL_BREAK_70S / seed 404 metadata. The desired folded kick notes range from 41.20 to 77.78 Hz, but are clipped to 48..68 Hz before random variation. Both the main and ghost kick repeat across those groups. Evidence: extended/kick-tuning.csv.

Suggested fix: select an octave of the actual requested scale note that fits the voice range, then apply small optional cents detuning. Where a pitch class cannot fit a narrow range, document a deliberate musical policy rather than silently clipping its frequency. Verify all roots/scales and the low/mid/high ordering. The extended sweep covers six genres, all nine scales, four seeds and roots 36–47: 1,536 of 2,376 adjacent-root transitions leave all three representative tom pitches unchanged. Evidence: tuning.csv and extended/tuning-all.csv. This finding concerns the generator's intended musical mapping, not acoustic drums needing perfect equal-tempered tuning.

### P2 — Default render does not respond to thread interruption

BreakbeatKitSynth.kt:84,184. All 11 DrumVoice values finish rendering with the thread already interrupted when using the default empty callback. An explicit callback that throws on the third checkpoint does cancel every voice. The app's generation path supplies ensureActive(), so this is a public/default renderer cancellation gap; the test does not demonstrate that the normal app path cannot cancel.

Suggested fix: compose Thread.currentThread().isInterrupted with the caller callback at entry and at periodic checkpoints, as the AFR wrapper now does. Keep the caller's interruption status intact. Cover cancellation before rendering and after synthesis has started. The second pass also sets interruption inside the third callback without throwing: all eleven voices continue through 98 checkpoints instead of cancelling.

### P3 — COWBELL and PERC silently use exactly the TOM model

BreakbeatKitSynth.kt:269–277. The fallback branch handles TOM, COWBELL and PERC identically. Same patch/seed yields byte-identical PCM for all three. Neither extra role is generated by the current six genre banks, so this does not break those 96 pads; it makes the public renderer's supported voice contract misleading.

Suggested fix: explicitly reject or document unsupported roles, or add a cowbell resonator/oscillator profile and a defined PERC profile. Shared closed/open hat synthesis is different: those roles intentionally use distinct generated decay settings and common choke-group metadata.

### P3 — Avoidable generation work

BreakbeatKitSynth.kt:207–210,279–292,297–311,350–357. CYMBAL recomputes a constant-rate exponential inside the internal-sample loop; other envelopes already use recursive poles. The room tank is fully computed even at roomMix=0. RAW_ROOM still computes a compressor follower whose value is never used by the bypassed compressor. Kit generation renders pads sequentially.

Suggested order: replace the ride envelope with a cached recursive pole, bypass unused room/follower work, then evaluate bounded caller-plus-one-helper rendering with seeded patches constructed first. Require waveform tolerances/determinism tests and measurements on the phone before claiming a speedup. These are source-level opportunities; no CPU percentage is asserted here.

## Every voice and recommended refinement

There are nine generated voice types. The renderer accepts eleven enum values, including the two fallback aliases above. Each genre generates 16 pads.

| Voice | Current synthesis | Refinement / upgrade |
|---|---|---|
| Kick | Swept sine, 8.5 ms pitch envelope, noise/third-harmonic beater, per-pad room and bus | Fix root-note clipping; separate shell/body damping from the beater, add independent pitch depth/time and velocity-dependent strike position, and preserve the low fundamental. |
| Snare | Two pitched modes at 1:1.52, short noise beater, filtered wire noise with amplitude coupling | Add several selectively excited shell/head modes, separate wire decay and tension, and a continuous brush exciter. Retain controllable wire/body balance. |
| Clap | Four noise bursts at 0/11/22/34 ms plus later wire-band tail | Fix PIT and crest/body balance first; then add bounded seeded timing/level variation between hands without changing repeatability. |
| Closed hat | Six polyBLEP square oscillators plus high-passed noise; short envelope | Give the closed contact its own damping spectrum and attack profile, while keeping the generated choke metadata. |
| Open hat | Same metallic source as closed hat, longer generated decay | Add separate fast contact and slower metal decay components; avoid making openness only a longer copy. |
| Cymbal / ride | Hat metallic source plus a 140 ms bell component | Use a broader inharmonic mode bank with separate bell/bow/edge profiles, independent bell decay and velocity-dependent excitation. Optimize its current exponential first. |
| Tom | Two pitched modes at 1:1.41 and a short noise beater | Fix root/scale mapping; then separate head/shell damping, add a few audible attack modes, and differentiate rack/floor/timbale profiles beyond parameter changes. |
| Rimshot | Two ringing modes at 1:2.18 with noise snap | Separate wooden stick/contact from shell/rim ringing; add a short cross-stick profile and strike-position control. |
| Shaker | Seeded bead events, band-passed noise, fixed 14.5 Hz modulation | Fix PIT with a tunable resonator; vary collision density/energy and stroke direction. Keep DEC independent from bead density. |
| Cowbell — not generated | Exact TOM fallback | Add a defined metal profile or explicitly remove support. |
| Perc — not generated | Exact TOM fallback | Define the intended instrument/profile or explicitly remove support. |

## Genre coverage

| Genre | Room | Bus | Generated bit-depth mode |
|---|---|---|---|
| 70s Soul | 70s room | 70s tape | Existing 12-bit mode |
| Amen Jungle | Garage | 303 vinyl | Clean 16-bit |
| Yard Riddim | Dub chamber | 303 vinyl | Existing 12-bit mode |
| Dusty Break | 70s room | 303 vinyl | Existing 12-bit mode |
| Jazz Brush | Tight | 70s tape | Clean 16-bit |
| UK Live | Garage | Cassette | Clean 16-bit |

ANY selects one of these six. Existing coloration is described here so it is reviewable; no extra degradation/filter is proposed. A useful optional reference preset would use the already available RAW_ROOM and CLEAN_16BIT paths, with drive=0, while keeping ordinary musical tone shaping. Switching busCrush to zero on a colored bus is not a bypass: compression and saturation retain a minimum amount by design. PNC changes busCrush for all voices and also wireSnareMix for snare/clap; it is therefore not a dead control. RES is room amount, not resonant-filter Q.

## Visible control contract

| Control | Current behavior | Review outcome |
|---|---|---|
| PIT | Multiplies carrierHz | Effective for pitched drums/metal source; ineffective for clap and shaker above the sub-protection switch. |
| DEC | Multiplies decayMs, validated 35..1400 ms | Changes body/noise decay; cymbal bell still has a fixed 140 ms constant, and long renders hit the 2.8 s buffer cap. |
| TON | Multiplies cutoffHz, validated 450..18500 Hz | Effective low-pass tone control for every voice. This is ordinary tone shaping; no extra lo-fi filter is proposed. |
| DRV | Changes the shared post-chain drive, validated 0..1 | Effective; zero does not disable a separately selected colored BRK bus. |
| PNC | Changes busCrush and wireSnareMix | Effective on generated colored-bus patches; wire component is relevant only for snare/clap. RAW_ROOM intentionally bypasses busCrush processing. |
| RES | Adds roomMix, validated 0..0.85 | Room wet amount, not filter resonance or room size. |

Each voice's wire/brush/room/crush/pitch sensitivity is recorded in controls.csv. brushSwish modifies only SNARE; setting it on TOM does not create a brush tom. Non-PNC tweaks currently have the hidden wire-clamp issue above.

## Additional voice and envelope observations

Velocity is a final gain factor, pow(velocity/127, 0.75), applied after BRK's source, room, tone filter and compressor/saturator. The shared safety/quantization stage can then behave differently with amplitude, but the strike source and upstream compressor are not driven by velocity. A more expressive acoustic model would put velocity into strike hardness, mode balance and wire/bead excitation, then calibrate output levels independently. This is an upgrade proposal, not a claim that gain-only velocity is a rendering failure.

CYMBAL's bell has its own hard-coded 140 ms decay, independent of DEC. In a RAW_ROOM/CLEAN_16BIT, no-room/no-drive comparison at 410 Hz, reducing DEC from 70 to 35 ms changes cymbal RMS in the 100–150 ms window by only 0.42 dB. The closed-hat source without the bell changes by 14.39 dB under the same control settings. DEC still affects the cymbal sizzle and buffer duration; the test does not say the entire DEC control is dead. A separately exposed or deliberately coupled bell-decay parameter would make short ride/bell sounds easier to program. Evidence: extended/bell-decay.csv.

All generated pads currently inherit level=0.88. Names such as Ghost Kick describe a different tuning/decay/tone recipe, not a guaranteed lower normalized loudness. If quieter ghost notes are intended in HARD_127 banks, use explicit per-pad level or an articulation-level policy rather than relying on shorter decay alone.

## Architecture and quality limits

The source comment describes a shared bus, but state is actually allocated separately for every render call. The room algorithm is shared code; simultaneous pads do not feed one common compressor envelope or room tank in this offline one-shot model. A true kit bus would need coordinated simultaneous audio processing and is a larger architectural choice, not a one-line renderer fix.

The room is an early-reflection model, not a dense long reverb. Its allpass state is a one-internal-sample delay (about 10.4 microseconds at 96 kHz), followed by four feedback taps. A bounded delay-based diffuser would be a possible upgrade when a smoother room is wanted. No unstable feedback was found: the feedback factor times the sum of tap magnitudes is 0.28 × (0.45+0.37+0.29+0.21) = 0.3696 before the stable room filters/allpass. The stress checks found no runaway output.

JAZZ_BRUSHES includes an actual brush attack parameter on its swish/ghost snares. The toms named Brush Lo/Hi Tom and Tape Brush use the generic tom model, without a brush exciter. Treat a continuous brush stroke as a future voice design improvement, rather than claiming those names prove a rendering failure.

Renders cap their initial buffer duration at 2.8 seconds and fade the end. At the maximum 1.4 second decay constant, the raw body envelope is still approximately −16.4 dB relative to its initial amplitude when the final 160 ms fade begins; it guarantees a finite buffer, not a complete natural tail. An energy-based tail policy with a memory/time ceiling would make long cymbals and toms more predictable. No discontinuous endpoint was found in the tested banks.

The room wet-path high-pass is 55 Hz; the separate post-bus DC blocker is correctly derived at 4 Hz. The old high-corner bus DC bug is already fixed and is not an outstanding finding. The current code is an inspired sound-design model; no measurement establishes an authentic SP-303 compressor reproduction or a measured acoustic drum replica.

## Desktop generation-cost sample

The second-pass harness measured a common synthetic patch (carrier 220 Hz, decay 240 ms, default colored bus/FIR), six warmups and median/min/max of seven complete renders. These are isolated JBR 21 desktop timings, not Android performance or a profile of the normal low kick pitch. Returned sample counts can differ because the tail is trimmed after the allocated buffer has already been rendered.

| Voice | Median ms | Min–max ms |
|---|---:|---:|
| Kick | 40.88 | 34.71–54.84 |
| Snare | 45.21 | 44.30–60.66 |
| Clap | 42.19 | 39.35–49.01 |
| Closed hat | 44.13 | 43.23–47.59 |
| Open hat | 43.53 | 42.48–51.94 |
| Tom | 47.67 | 40.16–56.69 |
| Rimshot | 48.43 | 42.79–51.43 |
| Shaker | 51.59 | 44.01–65.93 |
| Cymbal | 50.57 | 45.51–62.25 |

No optimization was applied or measured against a modified production engine. The numbers establish current workload cost only; they do not prove that a suggested optimization will be faster on the phone. Source-level priorities remain constant-envelope caching, avoiding unused wet/bypass processing, and then bounded kit parallelism without disturbing seeded construction/cancellation. Evidence: extended/voice-cost.csv.

## Validation and reproducibility

Desktop Kotlin 2.0.21 / JBR 21, 48 kHz output, seed 404. Source compiled directly with cached project dependencies; no APK build, installation, playback-engine change, or hardware latency test was performed. Existing AudioDecoder.matchHeadroom pure normalization implementation was used in the desktop stub. Generation timing was not used as a phone performance claim.

- First pass: all six genres / 96 pads generated nonempty, nonzero PCM with zero first/last samples.
- Second pass: six genres × four seeds / 384 shaped pads, containing 26,144,803 samples, passed the same checks. No full-scale clipping samples were found.
- 121 boundary cases covered all eleven accepted roles, minimum/maximum controls, NaN/infinite input fallback, all four bus modes and both anti-alias filters. No render crashed, returned an all-silent buffer, exceeded 2.8 seconds, or hit full-scale clipping. This is sampled boundary coverage, not an exhaustive proof of every parameter combination.
- Highest shaped peak: −1.56070 dBFS. Largest absolute full-buffer DC average: −78.67935 dBFS.
- Seeded metadata and selected-pad generation matched the corresponding full renders for every genre.
- All eleven accepted enum values were deterministic, silent at level zero, and had increasing energy at velocities 16/64/127.
- All accepted values cancelled through an explicit mid-render callback; none cancelled from a pre-interrupted thread through the default callback.
- PIT/room/crush/brush/wire sensitivity matrix: review-tools/brk-review-2026-11-16/controls.csv. Brush affects snare; wire affects snare and clap. Room and crush affected every tested role with the default colored bus.
- Measurements: kits.csv, tuning.csv, probes.txt. Runner: Run-Review.ps1; harness: BrkReview.kt, stored outside the application repository.

Priority implementation order: PIT, unrelated-tweak preservation and cancellation contracts; kick/tom note mapping; clap body/peak balance; unused work and envelope caching; then individual acoustic/brush/metal voice upgrades. Validate each step against clean references and repeatable seeds. BRK production code has not been modified.

Second-pass evidence and runner: review-tools/brk-review-2026-11-16/extended/BrkDeepReview.kt and Run-Deep-Review.ps1, outside the application repository. Only this review document was updated during the second pass; application source, build outputs and installed APKs were left unchanged.
