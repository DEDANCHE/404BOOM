# FM engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed all five FM algorithms, all four operator waveforms, eleven named genres plus ANY, all sixteen generated pads, patch validation and FM tweak/mutation routing. Relevant articulation, tail, worker and oversampled post-chain contracts were inspected. Oboe/native playback, USB and export implementations were excluded. Pending MDL/ADD/CHP/SFX/BNT changes were preserved.

No APK, compilation, tests, render probes, listening, device actions or benchmarks were performed, as requested. Verification consists of source inspection and Git whitespace checking. Sound, spectrum, levels, device behavior and timings remain unverified. Work remains local on synthesis/sfx-bnt-engine-fixes; nothing was committed or pushed.

## Confirmed source issues and applied corrections

1. **Cowbells bypassed algorithm selection.** Every non-ring cowbell used a separate shared cross-modulation formula, so SERIAL, PARALLEL, DUAL and Y selections did not choose their stated graphs. Cowbells now execute the selected algorithm. Their fast/slow amplitude profile, high-pass and resonant coloration remain. This is an intentional cowbell timbre change requiring listening validation.
2. **The Y graph was voice-dependent.** Kick/snare body modulation mostly came from Op2 despite the algorithm stating shared Op3 modulation of two carriers. Op3 now modulates both branches consistently. The Op1 branch remains a sine-based body and Op2 supplies the colored top.
3. **Op4 was injected twice and bypassed modulation attack.** Several algorithms received Op4 through Op3 and again through a direct path. Op4 now follows one optional cascade into Op3, with modulation attack applied at that connection. Downstream indices determine whether the cascade reaches the output. Setting a downstream connection to zero legitimately disconnects upstream operators.
4. **The ring label described a different graph.** The implementation was an Op1 PM body plus an Op1-times-Op2 ring layer, not Op1-times-Op2 driving an Op3 audio carrier. The UI label now describes the implemented graph; the stored enum identifier remains unchanged. Mod1 index now controls a continuous bounded ring amount that reaches zero. Previously a fixed ring component remained even at zero index, and the index only changed part of its coloration. Op3 still colors both the body and ring phase through mod2 index.
5. **The dual-carrier edge did not fully follow its envelope or attack.** Op2 edge gain now observes modulation attack, uses its own output-frequency guard, and decays with mod1DecayMs without a residual carrier-envelope term. Its independent decay is included in tail sizing. A smooth bounded gain curve replaces the hard level clamp that made high mod1 index settings identical in this algorithm. The clean Op1 sine body is retained.
6. **Single chord offsets were ignored.** A singleton such as [7] previously rendered the unshifted root because only lists longer than one were used. Validation and direct rendering now snapshot the first four offsets, clamp them to −24..24 and remove duplicate exact notes. Empty means one root voice; a singleton transposes one bank voice. Repeated identical phase-aligned voices no longer produce unnecessary gain increases. These offsets apply to the FM bank; auxiliary voice layers retain their nominal-role tuning.
7. **Explicit noise decay was shortened silently.** Most roles capped noiseDecayMs at 1.15 times carrier decay despite accepting an independent setting. That cap is removed. Zero retains the automatic follow-carrier behavior. Explicit decay now accepts up to 1400 ms, matching the largest decay available through automatic mode; the validator and renderer agree. In the tweak UI, changing secondary decay resolves automatic mode into an explicit duration so the adjustment has an effect. Unrelated tweaks preserve the zero sentinel.
8. **A hidden snare pitch impulse bypassed the configured sweep.** Snare pitch added thirteen semitones even with pitchSweepSemi zero. Pitch now follows the explicit signed envelope. The impact envelope remains for rattle/transient shaping, and the separate shell/snap layers remain. This changes snare attacks deliberately.
9. **Frequency guards used static indices and inconsistent bandwidth limits.** The former guard retained full initial modulation indices throughout decay and used fixed 25.5/36 kHz limits described as output-Nyquist alignment. Guard estimates now use live modulation/attack/feedback envelopes and the actual internal rate. Modulation targets follow the graph: Op4 targets Op3, and Op3 targets the appropriate carrier/branch. Operator-base guards prevent out-of-range raw operator output from leaking through feedback or the auxiliary hat PM path. Y and DUAL top carriers receive their own output-frequency guards; the ring path has a sum-bandwidth estimate.
10. **Oversampling omitted some demanding patches.** Selection now includes chord register, fixed operator frequencies, an active Op4 ratio and nonsine waveforms. Nonsine operators use conservative harmonic-width estimates. The existing output anti-alias filter and pre-decimation nonlinear processing remain in place. These estimates are not a proof of alias-free FM: rectified waveforms have more harmonics than the finite estimate represents, and strong nested PM/feedback can exceed it. Conservative guards can audibly darken or suppress extreme settings.
11. **The hat PM layer ignored index-zero settings.** Its Op3 drive had fixed coefficients that remained when mod2 index and feedback were zero. That drive now follows the guarded live mod2 index, feedback and modulation attack. The existing independent inharmonic hat bank and its internal cross-modulation remain part of the hat voice; zero FM indices do not remove that separate role layer.
12. **Clap timing consumed the noise RNG and filters were gated abruptly.** Clap jitter now has its own seeded stream. Burst timing still runs with noiseMix zero because it also gates the FM layer, but noise RNG work is skipped when noise is disabled. The final clap strike restarts the noise-tail envelope. Noise excitation is enveloped before the high-pass/band-pass state, allowing the filters to drain with zero input. Snare sympathetic amplitude shaping is retained.
13. **Tails were truncated or sized from inactive layers.** Replaced the three-second ceiling and shaker-specific short multiplier with the existing percussion tail helper. Sizing covers active noise, the independent DUAL/Y edge, RIDE bell and scheduled clap/gesture/modulation-attack events. Quiet stopping includes protection for potential pitch/modulation/feedback/ring returns while the FM source remains live. Allocation is bounded at sixteen seconds with a smooth ceiling fade; legal settings may stop earlier when quiet. Longer real tails can cost more CPU than the former truncated render.
14. **Repeated inner-loop setup was unnecessary.** Per-chord frequencies, phase increments and guard terms are cached once per 48 kHz output frame instead of per oversampled tick. Immutable interpolated ratios replace pitch/filter exponentials. Headroom calculation moved out of the loop, snare shell phase updates only for snares, and inactive Op4 does not advance its oscillator. Sine evaluation itself remains unchanged; no approximate oscillator replacement was introduced.
15. **Kit generation rendered sequentially before all patches existed.** Patches and seeds are fully constructed before bounded rendering. Four or more active pads use the existing caller-plus-one-helper worker; small/metadata-only requests stay sequential. Active selection and pad order are preserved. UI generation can already use metadata plus KitShaper, so not every UI action receives another parallelism benefit.
16. **Cancellation omitted interruption and completion checks.** FM checks caller cancellation plus worker interruption at entry, periodically, after trimming and during generation/dispatch, without clearing interruption. Zero velocity/level requests return short silence after checking cancellation. Transient punch is bounded once before headroom/transient use.
17. **Generated notes and labels were inconsistent.** All named root kicks now use their exact root carrier, including Dub/DnB variants; detune and frequency clamps were removed. Root input is normalized to a pitch class before selecting the sub register. Low/high toms retain actual scale notes. Mallet frequencies move by a whole octave into the desired register instead of clipping to 260 Hz. Explicit PIT updates recognized generated kick labels; mutation retains their carrier. Custom names remain unchanged. Fresh clean electro ghosts are labeled Electro Ghost rather than promising an absent twelve-bit stage.

## Algorithm review

| Algorithm | Resulting routing and controls |
| --- | --- |
| 3→2→1 Serial | Op3 phase-modulates Op2, which phase-modulates Op1; optional Op4 feeds Op3. Independent index envelopes retained. |
| (2+3)→1 Dual | Op2 and Op3 sum into Op1 phase; Op4 enters through Op3 rather than a second direct connection. |
| 3→2 + 1 Body | Clean sine Op1 body plus Op2 top modulated by Op3; top gain/decay follows mod1 settings and attack. |
| 3→(1+2) Y | Shared Op3 drives both carriers for every voice, with independent branch indices. |
| PM Body + 1×2 Ring | Op1 PM body blended with an Op1/Op2 product; mod1 controls ring amount, mod2 controls Op3 coloration. Legacy enum ID retained. |

The indexed oscillators implement phase modulation, as is common in this style of digital FM synthesis. These are style-inspired algorithms, not an exact reproduction of a named hardware chip.

## Operator waveform review

| Waveform | Behavior retained and limits |
| --- | --- |
| Sine | Existing sine evaluation retained; live internal-bandwidth estimates apply. |
| Half-Sine | Existing centered half-rectified shape retained; 4x rate and conservative harmonic estimate used. Its sharp transitions still require spectrum validation. |
| Abs-Sine | Existing centered absolute-sine shape retained; its even-harmonic identity and residual harmonic bandwidth need listening/spectrum validation. |
| Saw Stack | Existing three-sine harmonic stack retained; oversampling/guard calculations include its wider spectrum. This is a finite stack, not an ideal sawtooth. |

DUAL's clean body and Y's sine-based body intentionally retain their algorithm-specific waveform; the selected operator waveform colors their top/modulator operators.

## All sixteen generated pads

| Pad | Voice | Relevant review result |
| --- | --- | --- |
| 01 | Sub/industrial/DnB/dub kick | Exact named root, preserved mutation anchor and selected graph retained. |
| 02 | Zap/laser/punch kick | Explicit signed pitch envelope and graph-aware guards. |
| 03 | Feedback snare | Removed hidden pitch boost; retained shell/snap/rattle layers and corrected noise decay. |
| 04 | Metallic clap | Correct algorithm, independently seeded timing, final tail retrigger and filter drain. |
| 05 | Closed hat | Guarded operator/hat drive; separate metallic cluster and hat choke group retained. |
| 06 | Pedal hat | Existing contact articulation, signed sweep and filter envelope retained. |
| 07 | Open hat | Extended operator/noise/feedback envelope handling and shared choke group retained. |
| 08 | Glass/micro rim | Fixed-frequency operator support included in rate/guard selection; graph and controls retained. |
| 09 | Low tom | Scale-root octave preserved without frequency clipping. |
| 10 | High tom | Scale-derived fifth preserved without frequency clipping. |
| 11 | Mallet/woodblock | Scale pitch preserved by octave movement; parallel/ring routing retained. |
| 12 | Cowbell/dub bell/anvil | Selected algorithm now honored; existing cowbell envelope/filter profile retained. |
| 13 | Ghost snare | Muted/slap contrast and role layers retained; accurate clean electro labeling. |
| 14 | Cabasa/glass/grit shaker | Zero-capable ring amount, full noise decay, gesture-aware tail and live guards. |
| 15 | Laser/bongo/talk percussion | Signed sweep/filter gesture and selected algorithm retained. |
| 16 | Ride/crash/china | Full source/independent bell tails, live operator/feedback estimates and role coloration retained. |

## Release limits and further upgrades

No new lo-fi filter or degradation stage was added. Fresh kits remain CLEAN_16BIT; explicitly saved vintage settings are honored. No patch fields or stored enum identities changed. Existing patches and regenerated seeded kits may sound different after the routing, envelopes, guards, randomness and tuning corrections.

Before release, check every algorithm and waveform, zero/disconnected indices, Op4 routing, fixed-frequency operators, chord singletons/extremes, high feedback, short/long noise decay, cowbell changes, snare attacks, hat modulation, cancellation and partial-pad determinism. Compare generation timing and matched levels on the phone. None of those checks ran; no speedup or audio-quality measurement is claimed.

Further upgrades requiring measured validation include harmonic-limited nonsine operator tables, oversampling chosen from measured PM/feedback error, and more exact sideband-aware index management. They are separate developments rather than guarantees supplied by the conservative guards in this source-only pass.
