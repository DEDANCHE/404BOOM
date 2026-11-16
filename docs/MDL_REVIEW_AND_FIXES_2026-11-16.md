# MDL engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed all five modal geometries, four exciters, eleven named genres plus ANY, all sixteen generated pads, MDL patch bounds and tweak/mutation routing. The existing post-processing, articulation, worker and AFR entry-point contracts were inspected where relevant to the MDL changes. Oboe/native playback, USB and export implementations were excluded. Pending ADD/CHP/SFX/BNT work was preserved.

No APK, compilation, tests, render probes, benchmarks, device actions or listening checks were performed, as requested. Verification consists of source inspection, comparison of the retained AFR implementation with the pre-edit snapshot, and Git whitespace checking. Sound, pitch accuracy, runtime stability and timing remain unverified.

Changes remain local on synthesis/sfx-bnt-engine-fixes. Nothing was committed or pushed.

## Architecture and AFR isolation

ModalDrumSynth.render now dispatches to ModalVoiceRenderer, with MDL-specific support in ModalRenderSupport. The existing renderAfrican entry point and configured renderer remain unchanged, as does their original resonator implementation. A source comparison confirmed that the retained AFR entry/configured-render block is identical to the snapshot. This isolates MDL corrections from the already refined AFR/Djembe receiver.

The MDL resonator implementation is intentionally separate because interpolation, control ranges, excitation and tails now differ. A future shared abstraction must preserve those engine-specific contracts rather than silently switching AFR to the new behavior. No patch fields, enum identities or persistence schemas changed.

## Findings and applied fixes

1. **Most of the resonance control range was inactive.** sqrt((Q / 32).coerceIn(0.6, 1.35)) only changed between approximately Q19.2 and Q43.2 despite accepting Q3..140. MDL now uses sqrt(Q / 32) across the accepted range. Individual physical mode Q remains bounded at 1.5..4000, so that safety ceiling can still limit extreme settings. Strong resonance can now produce longer audible decays and requires listening/headroom validation.
2. **Zero bend still bent circular membranes.** A hidden velocity-dependent addition imposed up to 2.5 semitones even at pitchBendSemi zero. The explicit signed bend now controls pitch directly. Positive/negative drops and squeeze gestures remain distinct; zero is neutral. Velocity still affects hardness, tone, gain and contact time.
3. **Filtered-out modes froze.** A mode with zero output-band gain stopped receiving excitation and stopped updating its state. When a bend brought it back, it could reveal stale state or no strike at all. Every potentially audible live mode now advances, including while muted. Modes that cannot enter the output band during the bend are excluded; expired modes can stop after a conservative source-duration plus eighteen-decay-constant bound.
4. **Out-of-band resonators collapsed onto the same 18.5 kHz frequency.** MDL now separates output-band gain from internal state frequency. The state can track up to the internal safe frequency ceiling, while output is tapered from 16 to 18.5 kHz. This avoids using the output boundary as every high mode's actual resonance frequency. It is not a guarantee of alias-free time-varying synthesis.
5. **Pitch retuning repeated coefficient trigonometry at 48 kHz.** Signed ratio lookup and a 6 kHz target schedule now drive internal-rate interpolation of resonator coefficients and gain. Geometry factors are cached. Mode normalization is fixed from the potentially audible bank rather than recomputed from the changing output guards, avoiding guard-dependent gain pumping. Quiet stopping is held off while a live bend-muted mode may return. Extreme bends and high Q still need stress testing, especially because coefficient interpolation changes the time-varying filter behavior.
6. **Resonator state had only an output clamp.** MDL now bounds its integrator state and resets nonfinite state. Output bounds and the existing oversampled post-chain remain in place. These are numerical safeguards, not evidence that every parameter combination has been tested.
7. **Hardness unintentionally changed strike strength through contact width.** A fixed-height mallet pulse became much shorter as hardness increased. MDL now compensates pulse area around a 2.25 ms reference contact, with gain bounded to 0.35..4.0. The very soft hardness floor was removed. This keeps contact width primarily useful for timbre while limiting compensation for very short contacts. Noise strike components retain their hardness dependence. Level, drive and attack changes need listening validation.
8. **Strike-position weighting had broad flat floors.** The old abs(sin(...)).coerceAtLeast(0.12) masked motion around every mode node. A continuous two-percent residual coupling plus sinusoidal weighting now lets those positions change progressively. This remains an approximate geometry-inspired strike model, not a complete spatial membrane/bar solution.
9. **Waveguide tuning ignored one loop filter.** Delay compensation previously covered the loop low-pass but omitted the loop DC block. MDL now includes the discrete DC filter's phase lead, uses a 4 Hz loop DC corner to retain bass, and interpolates fractional delay targets during bends. Convex delay reads and bounded feedback remain. Interpolation, damping and nonlinear loop bounds still affect real pitch; no cents-accuracy claim is made.
10. **Waveguide damping saturated across part of its control range.** Hardness multiplied the damping coefficient and then clipped it, making several high settings identical for soft strikes. A monotonic endpoint-preserving curve now maps the entire 0.02..0.92 control range while retaining hardness coloration.
11. **Exciter, wires and clap jitter shared randomness.** Independent seeded streams now handle source noise, wires and clap timing. Wire noise is enveloped before its filters, allowing filter state to drain after excitation. Brush-clap strikes retrigger the wire envelope alongside the existing four excitation bursts. Bow/friction now has a short attack rather than starting with its maximum friction force; its excitation remains finite.
12. **Tail sizing omitted actual modal behavior and used early shaker truncation.** The old 2.6/5.4 multipliers did not account for geometry Q boosts and treated inactive wire decay as a real tail. Sizing now considers bounded modal Q at the lowest bend frequency, finite excitation, active wire decay, conservative waveguide sustain, shell drain and independent RIDE bell decay. The ceiling is eighteen seconds with a smooth final fade. Output may stop earlier after a quiet window and the last scheduled event/gesture peak. The quiet window spans the longest allowed waveguide return. Extreme high-feedback settings can exceed the ceiling and will be faded; their full theoretical sustain is not promised.
13. **Inactive effects still allocated buffers.** Waveguide and shell arrays are now allocated only when those layers are enabled. Source random draws stop after finite excitation; cached headroom and geometry calculations avoid repeated setup work. Four or more active generated pads use the existing bounded caller-plus-one-helper worker after every patch and seed has been constructed. Metadata-only/small requests stay sequential. The UI can already render metadata through KitShaper, so this does not imply an extra speedup for every UI action.
14. **Cancellation missed interruption and completion.** MDL checks the caller callback and worker interruption at entry, periodic render points, trim completion and generation/dispatch boundaries without clearing interruption. Zero velocity and zero-level requests return short silence after checking cancellation. Transient punch is bounded once before use.
15. **Tuned pad labels disagreed with stored frequencies.** The named kick now uses the exact root frequency, including Taiko and Neo-Soul. Removed the detune and nonmusical frequency clamps. Root input is reduced to a pitch class before sub-register selection. Bayan/conga and Dayan/talking-drum scale notes no longer get clipped to fixed Hz limits. Explicit PIT updates recognized generated note labels; mutation retains recognized named-kick carriers. Custom names are preserved.
16. **Bronze geometry inherited unrelated voice shaping.** Bronze bells/gongs retain their geometry's second-mode ratio and body instead of inheriting the generic cowbell ratio/high-pass. Low bronze cymbal-role gongs also retain body. Bright cymbals retain crash-style weighting and high-pass shaping. Classification uses existing geometry, role and nominal register; crossing its register boundary can change treatment.

## Applied voice refinements

The Industrial Pipe wood/log slot now uses PLUCK_WAVEGUIDE with an explicit 50% waveguide layer, instead of exposing that exciter only through custom patches. Other wood/bar presets no longer receive a generic two-semitone tension drop. Amapiano's deliberate seven-semitone log gesture remains. These are intentional fresh-kit sound changes, not compatibility-neutral metadata edits.

## Geometry review

| Geometry | Identity and refinements |
| --- | --- |
| Circular membrane | Existing twelve ratios and damping profile retained; neutral bend zero, full resonance range and live bend state. |
| Struck wood bar | Existing wide modal ratios retained; never-audible upper modes excluded, contact-area and strike-position behavior refined. |
| Metallic plate/pan | Existing geometry ratios retained; interpolated retuning and conservative modal decay bounds. |
| Hollow log/pipe | Hollow resonances retained; waveguide phase compensation, damping range and plucked Industrial variant. |
| Bronze bell/gong | Geometry ratios and body preserved; long Q-dependent tails, finite friction attack and bright-cymbal distinction. |

## Exciter review

| Exciter | Current behavior |
| --- | --- |
| Mallet strike | Finite raised-cosine force pulse and hardness-dependent stick noise; bounded pulse-area compensation. |
| Brush/wire burst | Finite noise envelope, four timed clap bursts where applicable, separate sympathetic wire stream. |
| Plucked waveguide | Windowed noise/bipolar pluck drives modes and the optional fractional-delay loop; zero waveguideMix still disables that loop. |
| Bow/friction | Short attack into the existing feedback-dependent friction law, followed by decaying finite excitation and resonant drain. |

## All sixteen generated pads

| Pad | Voice | Review result |
| --- | --- | --- |
| 01 | Acoustic/Taiko/felt kick | Exact named root, contact-area correction and preserved mutation anchor. |
| 02 | Resonant/dub kick | Full resonance range, bounded waveguide tail and compensated loop pitch. |
| 03 | Modal snare | Genre membrane/plate contrast retained; independent wire noise and finite filter drain. |
| 04 | Brush/hand clap | Four modal bursts retained; wires retrigger with strikes and timing has its own RNG. |
| 05 | Seed/plate closed hat | Existing bright shaping and choke group 1 retained; unnecessary modes pruned safely. |
| 06 | Pedal hat | Contact articulation, darker tone and choke group 1 retained; signed bend handled directly. |
| 07 | Open hat/ride | Full decay handling and choke group 1 retained. |
| 08 | Maple/timbale rim | Hardness/strike-position response refined; bar/plate contrast retained. |
| 09 | Conga/bayan/djembe-bass variant | Actual scale-root octave retained without Hz clipping. This is the MDL genre variant, not the separate AFR Djembe engine. |
| 10 | Dayan/talking drum/cuica | Scale-derived fifth preserved; live squeeze/drop modes and short friction attack. |
| 11 | Wood/log/hyoshigi/pipe | Unnecessary bar pitch drop removed; Amapiano gesture retained; Industrial pluck enabled. |
| 12 | Gong/bell/agogo/anvil | Bronze ratios/body retained; full Q and optional bowed/waveguide sustain handled. |
| 13 | Ghost snare | Muted/slap contrast retained; independent wires and refined strike weighting. |
| 14 | Caxixi/ganza/metal rattle | Collision gestures retained; gesture-aware quiet stopping and removal of shaker-specific early cutoff. |
| 15 | Kendang/timbale/log tom | Existing genre geometry and strike contrast retained; full resonance response and interpolated bend. |
| 16 | Bronze/plate crash or ride | Bright-cymbal treatment retained; wire/waveguide/independent bell tails accounted for. |

## Release limits and follow-up

No new lo-fi filter or degradation stage was added. Fresh kits remain CLEAN_16BIT; explicitly saved vintage settings are honored. Existing patches and seeded kit regeneration may sound different after these corrections.

Before release, check all five geometries with all four exciters, fast signed bends, high Q, waveguide integer-delay crossings, low notes, long gongs/rides, hardness/strike-position extremes, wire/clap timing, partial-pad determinism and cancellation. Compare actual generation times and levels on the phone. None of these checks ran. Longer valid decays and keeping temporarily muted modes alive can cost more CPU despite lower coefficient-update overhead and skipped allocations.

Further upgrades that need measured validation include exact fractional-delay pitch calibration, energy-preserving retuning, geometry-specific spatial excitation beyond the present sinusoidal approximation, and a shared resonator abstraction with explicit AFR/MDL behavior contracts. They were not silently substituted into this source-only pass.
