# VA engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed all eleven DrumVoice branches, all three PercMode variants, click/bridge/noise/filter controls, velocity layers, the recipe routing for twenty-four concrete KitFlavor styles plus RANDOM, and the sixteen-pad VA kit layout. Relevant patch validation, UI tweak/mutation routing, articulation, tail, worker and oversampled post-processing contracts were inspected. Oboe/native playback, USB and export implementations were excluded.

No APK, compilation, tests, render probes, listening checks, device actions or benchmarks were performed, as requested. Verification consists of source inspection and Git whitespace checking. Sound, spectrum, level matching, cancellation timing and generation performance remain unverified.

Changes are local on synthesis/va-deep-review-fixes, based on main commit 6562d63. Main is unchanged; nothing was committed or pushed. Previously published engine/menu changes remain intact.

## Findings and applied corrections

1. **Hats/cymbals bypassed noise colour.** noiseColorBpf produced noiseSource, but these branches mixed raw highNoise instead. Their noise layer now uses noiseSource. The shaker's intrinsic noise can also be coloured with noise mix zero.
2. **Noise colour switched abruptly and ignored low values.** The former condition Q > 0.5 made the lower control range inactive, then switched in a different gain/timbre. A zero-Q bypass and continuous wet amount now work across 0..6. Filter Q has a safe 0.5 floor while the wet blend continues to change below that floor. Mixing weights sum to one instead of adding an extra broadband gain. Disabled snare/clap noise no longer allocates its band-pass processor.
3. **Zero noise mix retained a separate random layer on hats/cymbals.** Removed their fixed fifteen-percent additive floor. These noise layers now reach zero, while their metal oscillators remain. Shaker is intentionally a noise instrument: its noise control remains a spectral balance rather than a master mute. Kick/snare bridge excitation and percussion contact sounds remain voice components, so zero noise is not a promise that every intrinsic transient becomes deterministic or silent.
4. **Shaker ignored explicit noise decay.** Its gamma-shaped stroke previously used carrier decay even when noiseDecayMs was provided. Explicit noise decay now sets that stroke's timing; zero retains the follow-carrier behavior. Pitch-dependent noise filtering still follows its sweep.
5. **Fast hat recipes were clamped above their stated decay.** Several Footwork/Trap-style recipes generate 13–19 ms closed hats, but validation/rendering raised them to 20 ms. Closed-hat decay now supports 8..600 ms in both paths. Other voices retain their 20 ms minimum. No stored fields or enum identities changed.
6. **Pulse duty bias entered metal intermodulation.** Hat/cymbal pulses had a nonzero mean from their fixed asymmetric duty. Their PolyBLEP pulse is now centered and normalized before ring products, reducing avoidable static bias at that stage while retaining bounded plateau levels. This intentionally changes metal-body level/shape and requires listening comparison. The existing DC blockers and post-chain remain.
7. **Fixed tail factors cut low-level sound or rendered unnecessary silence.** Replaced the shaker 2.6/general 7.0 allocation factors with the established percussion tail helper. Sizing includes active noise, independent RIDE bell decay, actual final clap timing, modulation/attack duration and gesture peaks. Output can stop after a peak-relative quiet window, with a smooth fade at an eight-second ceiling. Current legal decays fit within roughly six seconds of allocation; this is not a promised rendered duration or measured noise floor.
8. **Cancellation missed worker interruption and completion.** VA now checks caller cancellation and thread interruption at entry, periodically, after trimming and during VA-kit dispatch, without clearing interruption. Zero velocity or zero level returns short silence after checking cancellation.
9. **Drift, oscillator detuning, clap timing and noise shared a random stream.** Independent seeded streams now cover these purposes. Changing drift no longer shifts the clap/noise random sequence as a side effect. Seeded sounds can differ from the former implementation, but each stream is local to its render.
10. **Inner-loop pitch/filter work repeated exponentials and irrelevant updates.** An immutable interpolated ratio table replaces pitch/filter exp calls. Removed an unused parallel sweep calculation and detector state. Only the current voice's relevant amplitude/harmonic envelopes advance. Shaker cutoff coefficients update at 1.5 kHz only for meaningful pitch changes; bridge retuning caches the actual clamped cutoff rather than repeatedly setting the same limit. The actual oscillator and noise processing remain at the internal sample rate.
11. **Secondary articulation pitch ignored the sweep.** The shared articulation processor now receives instantaneous oscillator pitch instead of the nominal anchor. This keeps pitch-dependent sidestick components aligned with the configured sweep. Fixed-frequency contact layers remain intentionally independent.
12. **Direct kit generation rendered VA drums sequentially.** The fourteen VA drum patches are constructed before their own rendering and use the existing bounded caller-plus-one-helper worker when at least four are active. Small/metadata-only requests remain sequential. Pad order and choke groups are preserved. The two embedded 808 slots retain their established construction/render path; the 808 engine was not modified. The UI can already render metadata through KitShaper, so this does not imply another speedup for every UI action.
13. **Velocity-layer metadata could disagree with the sound.** Multi-velocity rendering now snapshots its input velocities and records the same 0..127 values passed to the renderer. Zero produces silence; values above 127 no longer leave out-of-range metadata. The nonempty-input precondition remains.
14. **Fresh recipes forced extra vintage reduction.** Newly generated VA DrumPatch values now finish as CLEAN_16BIT for every style. Existing stored patches still honor an explicitly chosen vintage mode. No new lo-fi filter, degradation stage or global gain boost was added. The Boom-Bap tagline no longer promises twelve-bit VA kicks. The separate embedded 808 recipe settings are unchanged.
15. **Bridge calibration needed a clear contract.** The requested bridge Q is now explicitly capped at the resonator constructor's supported limit. The existing Q-based impulse compensation is retained: this stage receives a short trigger, and its unit-center-gain band-pass has Q-dependent impulse amplitude. This is not treated as a reason to add or remove arbitrary steady-state makeup gain. Hardware-authenticity comments were replaced with style-inspired descriptions.

## Every VA voice

| Voice | Source and review result |
| --- | --- |
| Kick | Two-timescale exponential pitch drop, sine/harmonic body, optional bridge and click; cached pitch ratios, bounded transient controls and fuller quiet tail handling. |
| Snare | Three shell modes, bridge, stick and filtered wires; continuous noise colour and independent random streams. Snappy retains its body/wire balance and wire-center control. |
| Clap | Four humanized bursts, palm tone and rising tail; actual last burst is included in quiet-stop timing and noise colour remains active. |
| Closed hat | Six pulse oscillators, ring products and filtered noise; centered pulses, working colour/zero-noise endpoint and genuinely fast decays. |
| Open hat | Same metal family with a fast/slow decay blend and shimmer; pulse/colour fixes, full noise tail and shared hat choke group. |
| Tom | Integrated 1.58-ratio shell mode and pitch envelope scaled by register; actual modal phase and source envelopes retained. |
| Cowbell | Two tunable odd-harmonic banks plus intermodulation, damping and filtering; full controls retained and only relevant envelopes advance. |
| Rimshot | Three pitched shell components plus a fixed stick click; source/control behavior retained with improved shared tail and cancellation handling. |
| Shaker | Gamma-shaped noise stroke, spectral blend and gesture/collision layer; explicit noise decay, colour and pitch-filter updates now work consistently. |
| Cymbal | Six pulse oscillators, ring products, band/high-pass filtering and noise; centered pulse mean, working colour and zero additive-noise endpoint. |
| PERC / Woodblock | Fundamental, 2.32-ratio bar component and click; existing short wood envelope and configured pitch gesture retained. |
| PERC / Conga | Fundamental plus 1.59/2.14 shell ratios and contact noise; only the relevant modal envelopes advance. |
| PERC / Agogo | Fundamental plus 2.52/4.65 partials and fixed ping; existing metallic/zap gesture retained. |

These are synthetic style models rather than exact reproductions of named analog drum circuits. The voice-specific noise control is not identical to a universal wet/dry knob on every instrument.

## Click and articulation coverage

Kick click options NONE, ANALOG_TICK, TOP_KICK and WOOD_THUD retain their separate windows/oscillators. Contact components are additive voice details, not the same parameter as the optional broadband noise layer.

STANDARD, MUTED, SLAP, PEDAL, SIDESTICK, RIDE and the shaker FORWARD/BACKWARD gestures retain the shared articulation implementation. VA now reserves tail/event room for its relevant independent bell/gesture and supplies swept pitch to the pitch-dependent articulation. The shared articulation implementation was not edited for other engines.

## Sixteen-pad kit layout

| Pad | Role |
| --- | --- |
| 01–02 | Existing root and slide/octave 808 slots; 808 synthesis path unchanged. |
| 03 | Main VA kick. |
| 04 | Main VA snare. |
| 05–07 | Closed, pedal and open hats; choke group 1 retained. |
| 08 | Rimshot/sidestick-style accent. |
| 09 | Clap. |
| 10 | Low tom or conga. |
| 11 | High tom or shaker. |
| 12 | Cowbell or cymbal. |
| 13 | Ghost snare with the existing muted/slap contrast. |
| 14 | Woodblock/clave. |
| 15 | Agogo or synthetic zap. |
| 16 | Contrasting splash/cowbell. |

VA drum frequencies remain genre-calibrated rather than being advertised as scale-locked melodic notes. The root/scale controls also serve the embedded bass slots. This pass does not silently quantize every analog percussion anchor to a melodic grid.

The style routing covers Acid Rave, Afrobeats, Amapiano, Baile Funk, Boom-Bap, Breakcore/IDM, Dancehall, DnB/Jungle, Dub, Electro 808, Footwork, House 909, Jersey, Chillhop, Miami Bass, Neo-Soul, Phonk, Rage, Reggaeton, Synthwave, Techno, Trap/Drill, UK Garage and West Coast. Differences in envelopes, click choice, pitch, bridge strength, drive, tone and articulation are retained. Fresh VA patches use clean output resolution even when a style name describes a dusty or tape-like aesthetic.

## Release limits and further upgrades

Before release, compare all voices and PERC modes, fast closed hats, noise-colour values near zero, hat/cymbal noise zero, shaker independent decay, clap spread extremes, short/long RIDE tails, bridge extremes, velocities, seeded repeatability, partial-pad selection and cancellation. Compare matched levels and real generation times on the phone. None of these checks ran; no measured speedup, hardware accuracy or alias-free guarantee is claimed.

Pulse shaping, ring products, nonlinear drive and fast parameter movement still need spectrum/listening checks at extreme settings. Longer audible tails can cost more CPU despite fewer repeated calculations, skipped envelope updates and bounded parallelism. No native playback, float-output pipeline, USB or export changes were made.

Further optional upgrades include calibrated circuit models, measured transient/velocity targets and oscillator/sideband error measurements. Those require validation and were not silently substituted into this source-only pass.
