# ASI and PRC deep review and source fixes — 16 November 2026

The requested PERC engine is treated as the app's [PRC] membrane tab (tab 12), confirmed in AsciiGeneratorScreen.kt. The [LAT] hand-percussion tab is a separate engine and was not included in this task. ASI is tab 18.

Work is local on synthesis/asi-prc-engine-fixes, with the previous BRK edits preserved. Before-edit snapshots are in review-tools/asi-prc-fixes-2026-11-16 outside the application repository. The original ASI/PRC production sources were at 706e5cf before this task.

**No APK build, compilation, automated tests, audio-render probes, benchmarks, device installation or listening tests were run.** The user's earlier no-tests instruction remains in effect. This document records source findings and implementation decisions, not measured post-fix audio/performance results.

## Confirmed source findings and implemented fixes

### P2 — ASI punch was ineffective on five voices

The six-knob PNC control changed only ombakBeatHz, while the renderer used that field only for GAMELAN_BRONZE, OPERA_GONG and CHAPPA_CYMBAL. It therefore did not control TAIKO_BARREL, TAIKO_RIM, JANGGU_HEAD, MOKUGYO_WOOD or HYOSHIGI_CLACK.

AsianPercPatch now declares supportsOmbak and centralizes the adjustment in withPunchDelta(). The metal voices retain beat-rate adjustment; the other voices adjust brightness/contact excitation. The PNC display shows Hz for metal beating and a percentage for attack brightness. Pitch/tone/decay edits with zero PNC delta leave the relevant field unchanged.

### P2 — ASI cymbal body resonance was computed and discarded

CHAPPA_CYMBAL calculated the barrel-resonator signal but omitted it from its final branch, making barrelResonance ineffective for that voice. The refined branch includes a restrained body component. The mix now responds continuously from zero instead of bypassing the bottom 1% of the parameter range. The resonator register also follows the full valid carrier range rather than flattening at the old 55/1600 Hz limits.

### P2 — Generated pitch mapping lost the requested musical notes

ASI head/wood/opera carriers used arbitrary Hz clipping and wide ±5–6% variation. PRC multiplied MIDI-note frequencies by non-octave factors, jittered them, and clipped them into role ranges. PRC pad names still used the pre-transform MIDI note. Scale generation could also collapse high list entries onto MIDI 84.

ASI now folds the root safely by pitch class, creates its 24-note pool without MIDI-endpoint clipping, and selects actual scale notes in the head/wood/opera registers. Small ±4-cent variation is retained for those acoustic carriers; existing pads 12–15 retain their exact musical frequencies. Fixed-pitch clackers/cymbals remain sound-design choices rather than being presented as melodic scale pads. Wood/rim presets no longer inherit an unintended generic six-semitone glide.

PRC now chooses an in-scale note within each role's register through percussionScaleHz(), without non-octave frequency multipliers or arbitrary Hz clipping. The 24-note pool preserves the root's pitch class. Generated note names use the resulting carrier; pitch tweaks update existing note tokens as well. This is a musical mapping policy, not a claim that every regional acoustic percussion tradition uses equal temperament.

### P2 — PRC mallet rolls did not properly re-excite the drum

The old roll multiplied the already-decaying membrane sum by delayed gain boosts and added some click noise. It did not replenish the individual modal envelopes. At short decay settings, there was little pitched body left for the later hits.

The new PRC renderer injects two smooth delayed strikes into individual mode, click, wire and bloom envelopes without resetting oscillator phase. rollSpacingMs and rollStrength are explicit validated patch parameters. Tail stopping waits until the last possible hit has passed. Quiet-mode/contact processing cannot sleep before those future strikes.

### P3 — PRC roles lacked distinct body profiles and radial structure

Apart from rim/roll special branches, the old engine used the same mode ratios, weights and damping for all roles with otherwise identical patch parameters. Its radial weighting treated each angular-order group uniformly and did not model separate radial nodal circles.

The PRC renderer now has explicit profiles for all seven roles. Eight setup-time Bessel-series radial projections replace the broad sine/cosine proxy for membrane roles; the rim uses a wood-contact profile. Velocity and mallet hardness alter partial balance and contact excitation. These remain lightweight sound-design models, not measured replicas of particular drums.

### P3 — Loaded-head and rim details were inconsistent

The old syahi interpolation moved only three higher modes toward harmonic targets, while later modes retained incompatible positions. Generated loading was also applied to every role in some genres, including drums that were not the tabla role. The rim contact had a fixed 1950 Hz tone, so PIT retuned only part of the strike.

PRC now interpolates the full eight-mode loaded-head bank toward nondecreasing harmonic targets. Automatic loading is limited to tabla-style generated roles and omitted for marching Spock/Brazilian repinique roles. Rim contact tracks the carrier. Bloom direction/time and independent wire decay can be specified in the patch; orchestral presets use a rising bloom into their target pitch.

### P3 — Ombak switching and glide processing needed refinement

ASI's pair enabled abruptly above 0.05 Hz. On the phase-modulated voices, only the first oscillator had phase modulation, so enabling the second changed more than just a tiny beat rate. Only the first oscillator's high-frequency rolloff was considered.

The pair now has a continuous zero-beat limit, shares the intended phase modulation, and attenuates each oscillator according to its own frequency. Signed opera-gong glides and drum impact drops use a cached recursive ratio envelope with explicit start/target endpoints. This changes the detailed curve from the former exponential-of-envelope calculation while retaining the intended sign, destination and time control. Base frequencies and attack curves are cached.

Hyoshigi's second contact now re-excites the individual mode envelopes, retaining their own decay rates. Quiet modes skip unnecessary output work; phases needed by gong/cymbal cross-modulation continue advancing even when their own mode is quiet.

### P3 — Tail limits, default entry cancellation and redundant work

The old ASI buffer capped at 4.2 seconds, and PRC at 3.2 seconds. Long settings could reach the final fade while the source was still ringing. Both render loops already checked thread interruption; this review does not claim their default loops ignored cancellation. Entry/setup, metadata-only generation and completion checks were less consistent.

A shared ASI/PRC render-tail helper now stops after a peak-relative quiet window and retains a fade at a bounded maximum. ASI's maximum buffer is 14 seconds; PRC's is 10 seconds. Typical renders can stop earlier. Longer audible tails intentionally require more work and memory than a prematurely shortened buffer; no generation-speed improvement is asserted.

Both entry points and kit render stages compose caller cancellation with thread checks before/after callbacks and at completion. Silent level-zero renders return a short silent buffer. Constant coefficients are precomputed, and quiet components avoid unnecessary oscillator/filter work.

Seeded patch construction completes before bounded parallel rendering. Four or more active pads use the existing caller-plus-one-helper worker; metadata-only and small selections remain sequential. The app's normal generation path already routes metadata through KitShaper's worker, so generator parallelism chiefly helps direct full-kit calls; it is not evidence of a phone speedup.

### P3 — PRC lacked the percussion headroom policy and sometimes added automatic bit reduction

The percussion-specific transparent peak reserve and conservative stereo treatment covered LAT/AFR/ASI but omitted membrane pads. The classification now includes PRC membrane pads as well. This uses the existing processing policy; no new limiter/filter or USB/export code was introduced.

ASI kits were already clean and remain so. Newly generated PRC kits now use CLEAN_16BIT consistently instead of randomly selecting 12-bit reduction for Industrial/Tribal presets. Explicit user-selected vintage modes remain honored. No new lo-fi processing is added.

## Every ASI voice

| Voice | Reviewed/refined behavior |
|---|---|
| TAIKO_BARREL | Five membrane modes, impact-tension drop and body resonator. Punch now changes attack brightness; tuned head carriers, velocity-dependent partials and a barrel-specific decay profile. |
| TAIKO_RIM | Dedicated rim ratios and a shorter ringing profile. Punch affects contact brightness; generated rim strikes start without an inherited generic glide. |
| JANGGU_HEAD | Near-harmonic head ratios and the lower paired-head body ratio. Proper musical register selection, active punch control and a distinct decay scale. |
| CHAPPA_CYMBAL | High-passed metal modes and splash noise. Body resonance now reaches the output; ombak transitions and high-frequency pair weighting are continuous. |
| MOKUGYO_WOOD | Hollow-wood ratios, body resonance and shorter wood damping. Stable generated pitch, active attack-brightness control and tuned wood carriers. |
| HYOSHIGI_CLACK | Wood-bar ratios with a delayed second contact. Re-excites each mode smoothly, with short clack damping and attack-brightness control. |
| OPERA_GONG | Inharmonic modes, phase coupling, splash and signed glide into a displaced target. Cached glide, correct pair weighting and protected coupling-oscillator state. |
| GAMELAN_BRONZE | Bronze ratios and controllable ombak pairs. Exact existing melodic-pad note selection retained, longer bronze damping and bounded natural tails. |

Ten named genres plus ANY remain sound-design variations of these eight models. No new regional-instrument authenticity claims or additional genre-specific measured models are made.

## Every PRC role

| Role | New body/excitation profile |
|---|---|
| TAIKO_BOOM | Strong low membrane mode, darker higher modes, lower barrel resonance and velocity-dependent tension/contact. |
| DEEP_TOM | Fuller low/mid membrane balance and a separate shell register; scale-correct carrier and coherent radial strike response. |
| MID_FRAME | More upper-mode participation and frame-like shell ratio; signed radial modal weighting varies with strike radius. |
| SNARE_MEMBRANE | Lighter membrane balance, separately seeded wire excitation and optional wire-decay override. |
| HIGH_TABLA | Loaded-head harmonic interpolation and a distinct modal balance; appropriate generated loading instead of applying it to every drum. |
| RIM_CLICK | Wood-contact ratios and a carrier-relative short rim tone; the punch and pitch controls affect the actual contact response. |
| MALLET_ROLL | Softer modal balance and two explicit smooth re-excitations. Adjustable spacing/strength, refreshed impact/wire/bloom envelopes and uninterrupted phases. |

Eight named genres plus ANY are retained. The exposed six-knob screen remains unchanged apart from corrected ASI PNC values and PRC note labels. New roll/bloom/wire fields are patch parameters, not additional screen controls.

## Routing, scope and verification limits

MembraneDrumSynth.renderPad now uses the PRC-specific MembraneVoiceRenderer. The existing renderAfrican/configured membrane path remains in place for AFR; its DSP loop was not rewritten. Djembe/HandPercSynth, the BRK source edits, Oboe/native playback, USB and export implementations were not changed by this task.

Changed sources: AsianPercSynth.kt, MembraneDrumSynth.kt, new MembraneVoiceRenderer.kt, new PercussionRenderSupport.kt, the membrane classification in PercussionVoicing.kt, and the ASI/PRC tweak/display portions of RandomPadGeneratorViewModel.kt. Earlier BRK edits in that ViewModel were preserved.

Only source inspection and whitespace/diff checks were performed. No current pass count, loudness result, byte-compatibility result, speedup, authenticity result or device result is claimed. Existing ASI/PRC seeds and saved patches can intentionally sound different with the new tuning/excitation/damping behavior. Before a future installation, compilation and checks of all voices/genres, cancellation, seeded partial generation, controls, tails, spectral balance, headroom and phone performance remain necessary when the user permits them. Nothing was pushed or merged.
