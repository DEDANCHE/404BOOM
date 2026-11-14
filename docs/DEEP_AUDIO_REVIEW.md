# 404BOOM — synthesis and audio-engine deep review

Reviewed 14 November 2026, commit [86c208f8d3f0](https://github.com/DEDANCHE/404BOOM/commit/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2).

Scope: all six synthesis engines, their individual voices, kit composition, shared DSP, preview mixer, and local groove scheduling. Export and USB implementations are excluded. This is the historical review of the baseline revision before implementation. For subsequent changes and validation, see [AUDIO_UPGRADE.md](AUDIO_UPGRADE.md).

## Overall assessment

The project has a useful sound-design foundation: reproducible patches, separate pitch and noise envelopes, oversampling, resonant filtering, voice-specific transient layers, a common post chain, and cancellable background rendering. The largest gains now come from correcting signal routing and playback timing, then refining the individual voices.

There is **no Oboe engine in this revision**. The repository tree has no native source/CMake integration, the app build has no Oboe dependency, and playback is implemented by PadPreviewPlayer using AudioTrack. The synthesizers render complete mono 48 kHz ShortArrays before playback. Oboe work is therefore a migration, not an adjustment to an existing Oboe callback. [Build configuration](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/build.gradle.kts#L1), [playback implementation](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L25).

## Findings, ordered by impact

### 1. [P1] Hybrid hi-hats choke the 808 bass

Sub808KitGenerator assigns group 1 to every bass pad. HybridKitGenerator retains that group for pads 0 and 1 and also assigns group 1 to the hats. PadPreviewPlayer chokes all active slots with a matching positive group.

**Trigger:** play the hybrid bass, then a closed/open/pedal hat. The bass begins a 160-sample choke. A groove step containing bass followed by a hat can choke the newly started bass before it has meaningfully sounded.

**Fix:** assign independent logical groups, for example BASS_MONO and HATS, and remap groups when combining kits. Add a playback assertion that hats cannot mute bass and bass notes cannot mute hats. This is the first fix to make.

Evidence: [bass assignment](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/Sub808KitGenerator.kt#L90), [hybrid composition](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/HybridKitGenerator.kt#L149), [choke matching](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L83). The focused runtime check confirms bass=1, slide=1, hat=1.

### 2. [P1] DPCM voice retains a loud limit cycle after the envelope decays

The DPCM branch scales the *target* by activeEnv, but returns dpcmAccum without an output envelope. Its fixed delta step keeps moving above and below a near-zero target. The result is a persistent clock-related residual rather than a fading percussion tail. This affects the generated Chip Phonk DPCM kick and tom as well as direct DPCM patches.

**Reproduction:** KICK, 55 Hz, 30 ms decay, DPCM_1BIT, continuous clock mode, no drive or nonlinear DAC. RMS is 0.11447 at 50–100 ms and still 0.10274 at 130–180 ms, approximately −19.8 dBFS in the later window.

**Fix:** model the reconstructed DPCM signal separately from the voice envelope, then apply that envelope to its output; optionally idle the delta decoder when a voice ends. Preserve intentional quantization texture while ensuring the tail decays.

Evidence: [delta decoder](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ChipDrumSynth.kt#L425), [DPCM kit kick](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ChipDrumSynth.kt#L515).

### 3. [P2] Groove timing depends on UI scheduling and block-boundary insertion

startGroove launches on the ViewModel's default main dispatcher, calls previewActivePad sequentially, and uses millisecond coroutine delays. The mixer accepts no event timestamp or within-block offset; newly accepted voices begin at the next mixed block. At 48 kHz, 256 frames span 5.33 ms. UI scheduling and already-buffered audio add further uncertainty. Closely timed events can also land on different blocks if the mixer runs between play calls.

**Fix:** run the sequencer on the audio frame clock. Submit events ahead of time as sampleID, targetFrame, velocity, and chokeGroup. Apply all same-frame events as one batch with explicit choke precedence. Derive the visual step cursor from the transport; do not make it drive the transport.

Evidence: [groove scheduler](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/ui/viewmodel/RandomPadGeneratorViewModel.kt#L892), [trigger API](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L74), [block mixing](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L203). Timing impact is inferred from the code; no Android latency measurement was made.

### 4. [P2] Playback cannot recover a failed AudioTrack and drops short-write remainders

A negative write result only sets isPlaying=false; the next iteration reuses the same track. Initialization failure silently ends the mixer. track.play failures are swallowed while isPlaying is set true. Voice positions advance before write completion, and a positive result below BLOCK_FRAMES is not retried.

**Fix:** use a stream lifecycle state machine. Retry unwritten data, distinguish recoverable errors, rebuild invalid/dead streams on a control thread, and expose failures to the UI. Preserve or deliberately terminate voice state during recovery. The Android API documents short transfers and ERROR_DEAD_OBJECT requiring recreation. [AudioTrack reference](https://developer.android.com/reference/android/media/AudioTrack#write(short%5B%5D,%20int,%20int,%20int)).

Evidence: [write handling](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L251), [track creation](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L141).

### 5. [P2] FM snare's 1.58-ratio partial resets at every fundamental cycle

The snare shell computes sin(op1Phases[0] * 1.58). op1Phases is wrapped at 2π, so this fractional-ratio partial jumps whenever the fundamental wraps. Immediately before a wrap its sine is approximately −0.482; immediately after, it is near zero. This produces a periodic discontinuity and an unintended harmonic spectrum.

**Fix:** give the 1.58-ratio shell partial its own integrated phase, as the VA snare already does. Keep each phase continuous through pitch envelopes and modulo only that oscillator's own cycle.

Evidence: [FM shell](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L436), [carrier wrapping](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L340), [VA independent phases](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L438).

### 6. [P2] VA noiseColorQ does nothing on the voices that receive it

The noise-color filter produces noiseSource, but the SNARE, CLAP, and SHAKER signal branches use separate raw-noise variables. randomPatch specifically enriches those voices with noiseColorQ, so the generated setting is ineffective.

**Runtime confirmation:** otherwise identical renders with noiseColorQ=0 versus 3 are byte-for-byte identical for snare, clap, and shaker.

**Fix:** route their appropriate noise components through the color stage, or remove the unsupported parameter for those voices. Keep wire/palm/shaker filtering distinct; apply the Q control at a documented point in each chain.

Evidence: [unused colored source and alternate branches](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L605), [generated values](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L1741).

### 7. [P2] Grain hats high-pass only the PD body

hatPdHpf processes pdRaw before the grain layer is mixed. grainOut, including its broadband parallel bypass, reaches the final low-pass without equivalent high-pass filtering. The comment claiming that the bypass stays inside the high-passed path does not match the routing.

**Trigger:** hat/cymbal voice with grainMix>0; jitter plus grainParallelBypass makes the broadband path especially apparent.

**Fix:** use a separate high-pass state for the grain layer or place one high-pass after the combined hat signal. Do not process independent signals consecutively through one filter instance as though they were separate channels.

Evidence: [PD-only high-pass](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L281), [grain bypass and final mix](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L351).

### 8. [P2] Output hard clipping happens after anti-alias filtering

VA, FM, modal, chip, and PD/grain clamp postChain.outputSample to ±1 before multiplying by level and applying softLimit. A resonant peak can therefore be hard clipped even when the final level is low. Because clipping follows decimation, the resulting harmonics have no oversampled anti-alias stage. The playback soft limiter adds another nonlinear stage at the output sample rate.

**Fix:** maintain float headroom through the renderer and mixer. Put deliberate distortion inside the oversampled chain. Apply final gain before a controlled safety limiter, and instrument internal peak excursions rather than silently truncating them. Keep a deliberate “crushed” option if that sound is wanted.

Evidence: [VA output clamp](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L650), [FM](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L494), [modal](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L522), [chip](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ChipDrumSynth.kt#L462), [grain](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L368). Occurrence frequency needs float-stage instrumentation; this is not a claim that every preset clips.

### 9. [P2] Modal waveguide delay is too short for the low end at 4× rate

The fixed 4096-sample waveguide buffer limits rawDelay to 4088. At 192 kHz, a 32 Hz note needs roughly 6000 samples and a 40 Hz note roughly 4800, before small phase compensation terms. A valid low-frequency patch with WAVEFOLD drive>0.35 switches to 4× and silently clamps the delay, pushing the waveguide component toward roughly 47 Hz while the modal body remains near the intended pitch.

**Fix:** size the delay from maximum render rate and minimum supported instantaneous frequency, including downward bends. Alternatively run the waveguide at a fixed internal rate and resample its output.

Evidence: [buffer size](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L89), [adaptive rate](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L182), [delay clamp](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L437).

### 10. [P2] Voice stealing cuts the previous waveform without a release

When all 16 slots are busy, play overwrites a chosen slot immediately. Preferring a choking slot does not preserve its remaining fade; its previous PCM and position disappear. releaseAll likewise cuts all voices immediately. Long 808s and modal tails make this easier to encounter.

**Fix:** reserve a small pool of retiring voices, or retain a bounded fade-out tail when stealing. Prioritize the quietest/oldest expendable voice with protected bass policies. Use distinct stop-with-release and immediate-reset commands.

Evidence: [slot replacement](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L101), [releaseAll](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L116).

### 11. [P2] Shared grooves trigger the snare in the kick lane on four engine tabs

The shared patterns use pad 2 as a kick position for the VA/hybrid layouts. FM, modal, chip and PD/grain instead put their main snare at pad 2 and clap at pad 3. patternForTab selects a pattern but does not translate its instrument roles into each engine's pad layout. For example, FOUR_FLOOR repeatedly triggers pad 2, so those tabs play their snare on the kick beats.

**Fix:** represent patterns with semantic roles such as KICK, SNARE, CLAP and CLOSED_HAT, then resolve them through an engine-specific layout. Preserve raw pad assignments for a user-edited grid, with an explicit distinction between role patterns and pad patterns.

Evidence: [shared four-floor pattern](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/AsciiGrooveSequencer.kt#L79), [FM snare at pad 2](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L762), [tab pattern selection](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/AsciiGrooveSequencer.kt#L280).

## Shared DSP refinements

These are upgrade recommendations, separate from the defects above.

- **Specify anti-alias performance.** The IIR path uses two 18.5 kHz biquads at 2× and three at 4×; the FIR path uses short half-band stages. Define passband ripple and rejection targets, then compare renders to a high-rate reference. Oversampling is helpful but does not itself prove adequate rejection for feedback FM, ring modulation, hard sync, and waveform quantization. [Post chain](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/SynthAudioCommon.kt#L376).
- **Normalize once, and preserve user level.** Engines normalize generated pads, and KitShaper normalizes again after color. A focused kick test changes raw RMS by 4× when level moves 0.2→0.8, but the shaped result changes by only 1.189×: a 12.04 dB change becomes about 1.51 dB. Normalize the base voice at generation time; apply the user's pad gain afterward. Repeated limiting also alters crest factor. [Final shaping](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/KitShaper.kt#L179), [headroom matching](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/AudioDecoder.kt#L592).
- **Avoid a second universal attack envelope.** PadPreviewPlayer applies a 64-sample attack ramp even though renderers already shape attacks. That changes the first 1.33 ms of every sound and can soften rimshots and ticks. Keep click prevention at the source and at actual discontinuities such as stealing/choking. [Playback ramp](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PadPreviewPlayer.kt#L228).
- **Separate protection from character.** The 808 preWarm stage precedes the “clean sub” crossover, and output limiting follows it. subProtect therefore does not guarantee a completely undistorted sub band. Define whether it means reduced distortion or a truly clean parallel fundamental. [808 pre-warm](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/Sub808Synth.kt#L974).
- **Use primitive outputs for crossover processing.** CleanSubCrossover returns Pair<Double,Double> per internal sample. This is an allocation/boxing risk in an Android hot loop; escape elimination must be measured rather than assumed. Use persistent primitive fields or an inlined primitive interface before moving this DSP into real-time rendering. [Crossover](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/SynthAudioCommon.kt#L231).
- **Make render duration follow actual tails.** Modal Q and waveguide feedback can outlast the decay-based allocation; frozen grain decay is multiplied after length is chosen. Use a maximum duration plus a sustained energy threshold, accounting for resonators, freeze, and effect tails. [Modal allocation](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L184), [grain allocation and freeze](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L155).
- **Make filter controls continuous.** VA/FM/chip switch between a one-pole filter and a two-pole resonant SVF around Q≈1. This changes topology rather than just resonance. Use the same filter topology throughout, with a calibrated neutral setting and gain behavior.
- **Make velocity semantics explicit.** All renderers clamp velocity to at least 1, so velocity zero still renders a sound. For a future note-event engine, interpret note-on velocity zero at the event layer. Add several transient/noise variations without changing the tuned body, while preserving deterministic seed behavior.

## Voice-by-voice refinement plan

The tables describe the code's current synthesis approach and proposed improvements. They are engineering/design recommendations, not listening-test judgments. FM, modal, chip, and grain share DrumVoice labels, but not every label has a dedicated implementation or generated pad in each engine.

### Virtual analog — DrumSynth

Reference: [voice generation](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L404), [noise mixing](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/DrumSynth.kt#L571).

| Voice | Current behavior | Refinement / upgrade |
|---|---|---|
| Kick | Swept sine, short second harmonic, optional click, parallel resonator | Retain the dual pitch time scales; independently control click level/decay and body saturation. Calibrate bridge Q compensation against the SVF's actual Q clamp. Offer a phase/coherence control for layering with 808. |
| Snare | Three shell modes, stick snap, modulated filtered wire noise | Fix noiseColorQ routing. Decouple shell decay, wire delay, wire decay, and wire tension. Let velocity change the shell/wire balance and early rattle rather than only brightness/gain. |
| Clap | Four jittered noise bursts, palm band-pass, blooming tail | Fix color routing. Add burst count and spread, independently tuned palm and diffuse tail, plus optional stereo decorrelation above the low-mid body. Keep seed-repeatable timing. |
| Closed hat | Six pulse oscillators, intermodulation, band/high-pass, fast noise | Add independent metallic/noise balance and a bounded hit-to-hit phase variation. Calibrate short tails by measured energy rather than sample allocation alone. |
| Pedal hat | A separate kit patch using the closed-hat renderer | Add an explicit foot-chick exciter/envelope and short low-mid impact; let pedal pressure increase damping instead of only shortening the closed-hat patch. |
| Open hat | Pulse cluster, fast+slow envelope and fixed-rate shimmer | Expose openness as coupled damping/filter/envelope parameters. Share a coherent metallic model across articulations and retain independent hat choke groups. |
| Tom | Fundamental plus 1.58 mode and pitch-dependent pitch-envelope time | Add membrane modes 2.14/2.30 with independently damped gains, shell/body blend, and scale-tuned low/high pairs. Keep the fundamental clean. |
| Cowbell | Two odd-harmonic stacks, ratio control, intermodulation and shaping | Preserve the characteristic two pitches. Separate strike brightness from sustained ratio; give the upper stack independent decay and optionally add a second bell size. |
| Rimshot | Three modes plus a 3.8 kHz stick click | Separate sidestick from rimshot excitation and body gain. Use strike position to change modal weights and keep its transient free of the extra playback fade. |
| Shaker | High-passed noise with asymmetric impact envelope and periodic grain modulation | Fix noiseColorQ routing. Replace fixed 145/83 Hz modulation with seeded collision events and forward/backward stroke envelopes. Add a small multi-variation bank. |
| Cymbal | Six inharmonic pulse sources, ring terms, noise and two decay scales | Add ride/crash/bell articulation, frequency-dependent modal damping and slowly decorrelated motion. Keep the low-frequency contribution controlled without flattening the strike. |
| Perc: woodblock | Two main modes and click | Add cavity size and strike-position controls; tune modal decay separately from click. |
| Perc: conga | Three membrane-like modes and short noisy slap | Add open/muted/slap articulations, damping from hand pressure and velocity-dependent transient pitch tension. |
| Perc: agogo | Three metallic partials and ping | Offer paired high/low bells with linked ratios and separate damping of high partials. |

### FM — FmDrumSynth

Reference: [algorithms](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L332), [voice shaping](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L402).

| Voice / role | Refinement / upgrade |
|---|---|
| Sub / body kick | Prefer the clean body plus FM top architecture when low-end stability matters. Add independent carrier amplitude envelopes and a controllable onset phase. |
| Zap / laser kick | Keep a short bright FM transient and slower body pitch sweep separate. Bound modulation according to instantaneous bandwidth, not only summed starting indices. |
| Snare | Fix the fractional partial phase discontinuity. Give membrane, FM wire sidebands and white-noise wires independent envelopes; retain the brief impact pitch layer. |
| Clap | Expose spread, burst count and tail bloom instead of fixed 11.5 ms spacing. Apply a coherent burst envelope to tonal and noisy components while preserving a diffuse tail. |
| Closed hat | Retain the extra bronze cluster and high-pass cascade; add ratio-spread and stochastic phase controls so brightness does not require high feedback. |
| Pedal hat | Add a short impact carrier and stronger time-varying damping; keep it distinct from a quieter closed hat. |
| Open hat | Independently decay feedback/index and amplitude. Replace fixed shimmer with a subtle seeded slow modulation option. |
| Rimshot / click | Use low-ratio parallel modulators with a much shorter index envelope than body decay. Expose click-to-body balance. |
| Low / high tom | Link fundamental tuning to the scale, keep ratios stable between toms, and let velocity scale the brief modulation burst more strongly than the sustained body. |
| Cowbell / anvil | The non-ring algorithms are overridden by a dedicated two-carrier cowbell path. Make this topology explicit to avoid an algorithm control that appears to select a different route. Provide bell and anvil modes with different decay dispersion. |
| Mallet / woodblock | Use independent carrier decay and modulator-attack controls, with low-index steady-state behavior for a clear perceived note. |
| Cymbal | Generic FM plus high-pass exists; the extra bronze bank is hat-only. Add a dedicated distributed cymbal bank and high-mode decay shaping. |
| Shaker | Only the tail factor is specialized. Add stochastic FM/noise collision bursts and an asymmetric stroke envelope if this label is exposed. |
| Melodic stabs / bells | Compute bandwidth guards per chord voice, including interval multiplication, operator waveform harmonics, and cascade depth. Current guards are calculated from the base note and reused for all chord voices. Add per-operator amplitude envelopes and a fixed/ratio frequency mode that is clear in the UI. |

Further concern: DUAL_CARRIER topGain has a 0.15 minimum even if nyquistMod1 becomes zero. Guarding modulation indices alone does not band-limit the audible top oscillator. High-ratio/high-note patches need carrier-level attenuation or band-limited operator output. [Guard](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L279), [chord multipliers](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L334), [top gain floor](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/FmDrumSynth.kt#L375).

### Modal / physical modeling — ModalDrumSynth

Reference: [mode construction](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L206), [exciters and waveguide](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ModalDrumSynth.kt#L377).

| Voice / role | Refinement / upgrade |
|---|---|
| Acoustic / taiko kick | Preserve low-frequency compensation; normalize mallet energy across contact durations so softness changes spectrum without unpredictable loudness. |
| Resonant / dub kick | Fix the 4× waveguide range. Measure modal and waveguide tuning together, including loop high-pass phase delay. |
| Snare | Add two coupled membranes and shell-to-wire excitation instead of relying mainly on an externally decaying noise layer. |
| Brush clap | Keep the multi-burst brush exciter; add a broader, more damped modal distribution so a clap does not retain a strong pitched cavity. |
| Closed hat / seed shaker | Use distributed plate/collision modes and frequency-dependent damping. For SHAKER-labelled patches, explicitly choose whether low modes survive; they currently bypass the hat-specific high-pass branch. |
| Pedal hat | Model rapid damping of an already ringing plate, plus a foot-chick impulse. A short preset alone cannot capture this articulation. |
| Open hat / ride | Separate open hat from ride: ride bell/body modes and long plate tails need different weighting and choke policy. |
| Rimshot / sidestick | Couple a stick impulse to wood and shell modes. Expose strike position and damping, with calibrated gain as spatial weights change. |
| Conga / bayan | Link membrane mode weights to stroke location; add pressure-dependent pitch and decay rather than one common bend. |
| Tabla / talking drum / cuica | Use separate gesture shapes. pitchBendUp currently rises then returns through a squeeze curve, so present it as a gesture rather than a one-way rise. Add controlled friction feedback for cuica. |
| Woodblock / log / clappers | Add paired cavity/body modes and optional impact doubling. Tune waveguide and modal components together. |
| Bronze bell / gong / agogo | Recalculate anti-alias mode weights during bends. The frequencies are clamped at 18.5 kHz while gains derive from the initial frequencies, which can crowd modes near the ceiling on upward bends. Fade modes out instead of pinning them together. |
| Melodic plucks | Use crossfaded/interpolated delay changes rather than resetting allpass history whenever intDelay changes. Calibrate decay by seconds across pitch, and stop after measured tail energy falls below threshold. |
| Bowed / friction role | Make bow speed, pressure and contact point explicit; keep excitation energy bounded and compare sustained loudness across Q settings. |

### Chiptune — ChipDrumSynth

Reference: [PSG controls](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ChipDrumSynth.kt#L286), [waveform branches](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/ChipDrumSynth.kt#L370).

| Voice / role | Refinement / upgrade |
|---|---|
| Triangle kick | Keep the 32-step waveform as an explicit character mode. Add selectable authentic stepped versus cleaner band-limited reconstruction, retaining a predictable low-end level. |
| Pulse / DPCM kick | Fix the DPCM output tail first. For pulses, couple duty to envelope deliberately and compensate DC/level changes as duty moves. |
| Snare | Keep fast triangle shell plus high-passed LFSR tail; expose shell/rattle balance and a separate noise decay. |
| Clap | Add programmable tracker burst patterns and tail clock variation. Preserve intentional frame stepping without making every clap identical. |
| Closed hat | Expose LFSR width, clock and post-filter separately. Selecting LFSR_7BIT alone currently does not select the 7-bit register: lfsr7Bit is the actual switch. Consolidate this duplicate state. |
| Pedal hat | Add a short clock-change gesture and lower impact layer; keep it in the dedicated hat choke group. |
| Open hat | Offer separate fast strike and clocked tail decay, with predictable duration despite DAC envelope quantization. |
| Rim / blip | Preserve periodic short-register texture; allow noise period and tonal pitch to be controlled independently. |
| Low / high tom | Match triangle/pulse body levels and fix DPCM tom tails. Add linked pitch-sweep shapes across the pair. |
| Arp / zap | Add deterministic up/down/random-per-tick modes. Current RANDOM shuffles once, then repeats the shuffled order. Use a fractional tick accumulator if precise long-run tick rates are required. |
| Cowbell | Preserve the two-pulse ratio, but band-limit the upper oscillator when pitch×ratio exceeds the internal Nyquist range. Keep metal intermodulation separate from pulse duty. |
| Noise crash / cymbal | Add a clock sweep and frequency-dependent tail shaping; do not rely only on a longer version of the hat/noise envelope. |
| Shaker | Add per-stroke LFSR clock bursts rather than only changing the generic tail factor. |
| Melodic stabs / SID | Offer real chip-inspired modes separately from stylized modes. The generic symmetric DAC curve is not a complete NES pulse/TND mixer, and the SID path is an inspired ring/filter model. Preserve these sounds, but label fidelity accurately and add calibrated models only if desired. |

### Phase distortion / micro-grain — PdGrainDrumSynth

Reference: [PD curves](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L70), [grain cloud](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/PdGrainDrumSynth.kt#L288).

| Voice / role | Refinement / upgrade |
|---|---|
| PD body kick | Keep pitch, PD amount and filter envelopes independent. Add a clean fundamental layer when extreme distortion weakens the perceived root. |
| Hard-sync kick | Measure derivative discontinuities against a high-rate reference. A zero endpoint removes a value jump but does not guarantee a fully band-limited waveform. |
| Snare | Maintain the separate fast body envelope and grain coupling; add a controllable delay from membrane impact to grain-wire response. |
| Foley clap | Shape grain spawning into the palm bursts, not only the already-running cloud's output. Expose spread, cluster density and diffuse tail. |
| Closed hat | Fix high-pass routing for the grain signal. Separate noisy and tonal grain contributions, with a short, reproducible strike. |
| Pedal hat | Add an actual short collision event plus rapid damping, with a different grain-size distribution from closed hats. |
| Open hat | Give strike and tail separate grain-density and size trajectories. Handle choke as an envelope applied to the active voice. |
| CZ rim | Use a short PD transient and two stable body modes; expose transient/body proportion instead of only drive. |
| Low / high tom | Link tuning and pitch envelopes; add weak independent detuned modes without making the sustained note unstable. |
| Micro-grain perc | Fix freeze duration sizing and retain active grains through the natural tail. Normalize against measured window energy when density/skew changes, with bounded pool saturation behavior. |
| Scrape / clang / cowbell | For cowbell, preserve the two pitched lines. For scrape, add time-varying grain centers and a density gesture so it evolves rather than behaving like a static noise burst. |
| Cymbal | Apply the corrected high-pass to both body and cloud; add a broader distribution of pitched grains and longer high-frequency-dependent decay. |
| Shaker | Add direction-dependent collision envelopes and sparse random impacts; generic PD plus cloud is not yet a dedicated shaker model. |
| Melodic CZ stabs | Derive the second line's harmonic guard from its actual frequency. Add separate line envelopes, key tracking and controllable stereo width above the bass band. |

## 808 engine: components and every style

[808 renderer](https://github.com/DEDANCHE/404BOOM/blob/86c208f8d3f07762ae23ada98bdc7111a1bdf6a2/app/src/main/java/com/dedanche/sp404companion/core/audio/Sub808Synth.kt#L694) combines a phase-integrated fundamental, optional detuned sines, sub-octave, added harmonics, click, grit, organ drawbars, pitch punch, glide and resonant filtering.

Priority component upgrades:

1. **True performance glide:** current PCM slides use a fixed fromNote. There is no running voice whose pitch and envelope follow the previously played note. Add legato/retrigger modes and a persistent native 808 voice if live playing is a goal. Keep the existing fixed slide samples as a separate feature.
2. **Independent gates:** the current “sustain” parameter is an asymptotic level inside a fixed one-shot duration. Add gate length and note-off release for a live engine, and explicit hold duration for offline rendering.
3. **Triangle band-limiting:** the triangle branch is a direct geometric triangle, despite the patch comment naming PolyBLEP. Implement a BLAMP/integrated band-limited construction or suitable wavetable set; retain the existing saw BLEP.
4. **Pitch-aware sub protection:** the sub-octave guard is based on targetHz, not instantaneous glide/punch frequency. Recalculate smoothly through slides so a low starting pitch cannot briefly introduce unintended infrasonic sub content.
5. **Stable bass under Reese layers:** keep a phase-coherent clean center fundamental; high-pass detuned side content and shape the detuned waveforms consistently with the main waveform when a richer Reese is wanted.
6. **Release shaping:** define release duration by a target attenuation and avoid relying on the final 18 ms fade to finish a still-audible tail.
7. **Audition parity:** preserve renderer transient shapes in playback; remove the universal extra attack fade and use controlled steals.

| Style | Targeted refinement |
|---|---|
| Trap / Drill | Add legato glide from the active note, selectable retrigger, protected fundamental and separately distorted upper band. |
| Boom-Bap | Keep quantized character but offer optional dither and velocity-dependent transient grit; preserve pad gain after normalization. |
| Lo-Fi Chill | Add slow, bounded drift with a stable pitch center; keep noise separate from the sub and avoid repeated limiting. |
| Electro 808 | Calibrate phase, exponential body decay and pitch-click balance; offer a restrained pure analog-style mode. |
| Detroit Reese | Keep a clean center sub, high-pass detuned side voices and let the side waveform follow the selected morph. |
| Future Scoop | Add independent moving filter/notch contours and consistent loudness through the motion. |
| Acid 303 | Add gate/accent/slide interaction and optionally a ladder-style filter model; the present SVF bass is an acid-inspired voice. |
| Donk Bounce | Separate the woody/FM-like strike from the sub body, with an independent short strike decay. |
| Phonk Drift | Keep the aggressive upper band, improve anti-aliasing and stop the final output clamp from setting the tone accidentally. |
| DnB Roller | Add controlled movement above a stable fundamental; expose detune and filter motion independently. |
| West Coast | Add performance legato, smooth pitch trajectories and retrigger policy. |
| Amapiano Log | Add a resonant pitched strike or modal/FM layer with its own decay and pitch contour. |
| UK Garage | Give organ drawbars independent percussive decay and accent/gate behavior. |
| Jersey Club | Add short, repeatable gate patterns and transient variations for repeated triplet/stutter hits. |
| Rage / Hyper | Use stronger measured alias suppression and controlled upper-band wavefolding with retained sub headroom. |
| Techno Rumble | Add an explicit filtered diffuse/reverb layer with tempo-related decay; a distorted long bass alone does not model that layer. |
| Dub / Reggae | Provide long gate-aware release, subtle transient options and stable mono fundamental. |
| Baile Funk | Separate the chesty transient from sustained bass; add retrigger-safe short articulations. |
| Neo-Soul | Broaden low-velocity timbral response and release behavior, with subtle rather than obligatory pitch punch. |
| Footwork / Juke | Add click-free rapid retrigger and short gate variants; use sample-frame scheduling for fast repetitions. |
| Afrobeats | Add light round-robin attack variation and independent short/long articulation while keeping the note stable. |
| Miami Bass | Offer a controlled extended decay with an explicit sub-octave floor, phase-consistent layering and enough mix headroom. |

These are proposed extensions to each style, not assertions that the present presets already model the named hardware or playing technique.

## Oboe migration proposal

Start by replacing playback while retaining the existing offline Kotlin renderers. This isolates latency improvements from changes to the sound.

### Stage A — native sample playback

- Add a C++ Oboe engine with a fixed voice pool and float mixing. Copy rendered PCM into immutable native sample storage on a worker/control thread.
- Send small commands across JNI. Use one serialized producer feeding a bounded SPSC queue, or a proven bounded multi-producer queue if multiple producers are required.
- Use handles plus generations for sample lifetime. Retire sample buffers only after the audio thread acknowledges they are unused; avoid reference-count destruction or buffer deallocation inside the callback.
- Consume targetFrame timestamps and split callback rendering at event offsets. Handle arbitrary numFrames rather than assuming 256.
- Keep the audio thread responsible for voice state, choke envelopes, steals and transport position. Publish compact meter/cursor snapshots atomically and update the UI at a lower rate.
- Keep the stream active during performance/groove sessions, writing silence when needed; close it through a control-thread lifecycle when the session ends.

Request low-latency performance and exclusive sharing, then inspect the actual configuration. Negotiate the device rate or use Oboe conversion for 48 kHz assets, and tune from a small burst-based buffer using underrun evidence. No locks, memory allocation, file access, sleeps or heavy one-time work belong in the audio callback. These are supported by [Android's Oboe latency guidance](https://developer.android.com/games/sdk/oboe/low-latency-audio).

Use an error callback and a serialized control path for recreation. A reopened stream may have a different format/rate. Keep stop/close operations out of the data callback. [Oboe full guide](https://github.com/google/oboe/blob/main/docs/FullGuide.md). Use [LatencyTuner](https://google.github.io/oboe/classoboe_1_1_latency_tuner.html) where supported and record actual buffer/underrun behavior.

### Stage B — persistent live 808 voice

Port the 808 oscillator/envelope/filter path first because it benefits most from legato, note-off, phase continuity and genuine retrigger modes. Keep smoothed parameter targets and fixed oversampling state. Compare native output against the pinned Kotlin renderer within an agreed numerical/spectral tolerance.

### Stage C — optional live drums

Port other voices only when parameter interaction or memory reduction justifies it. Pre-rendered drum samples are a valid low-latency architecture. The expensive grain/resonator generation and kit normalization should remain outside the callback until their worst-case execution cost is demonstrated.

### Acceptance criteria

| Area | Required check |
|---|---|
| Trigger timing | Same-frame chords start together; scheduled events land on the specified output frame. |
| Choke behavior | Hats affect only hats; mono bass affects only bass. |
| Stealing | A full voice pool has bounded CPU cost and no discontinuous waveform replacement. |
| Callback safety | Zero callback allocations/locks; bounded command consumption with a defined overflow policy. |
| Load | Measure callback worst-case and p99 duration, buffer occupancy and underrun count during rapid pads plus kit rendering and UI activity. |
| Lifecycle | Repeated foreground/background and output-stream recreation recover without stale sample handles or dead callbacks. |
| Sound | Compare native/Kotlin body pitch, envelope trajectory, spectrum and transient timing. |
| Latency | Measure tap-to-output on representative Android devices; distinguish software queueing from device-path latency. Do not promise a fixed latency from the API name alone. |

## Verification and limits

A standalone JVM harness compiles the unmodified pure Kotlin DSP and generators from the pinned snapshot. Its only substitute is an AudioDecoder wrapper containing the repository's exact matchHeadroom method, avoiding Android decoder dependencies. It does not run an Android app, device callback, USB code, or export code.

The completed render sweep covers **1,328 pads across 83 concrete named genres**, at root C2 / natural minor with seed 404: 368 VA, 352 808, 160 FM, 160 modal, 144 chip and 144 PD/grain. Every pad rendered without a harness assertion failure and had zero first/last samples. Peaks ranged from 1,564 to 31,112 PCM units; the largest absolute whole-buffer mean was 491.88 units (about 1.50% of full scale). This is useful smoke-test coverage, not a claim of perceptual consistency or spectral correctness.

Metrics include sample count, peak, whole-buffer mean, final 50 ms RMS and total kit generation time. Zero first/last samples alone do **not** prove click-free output. The focused tests reproduce the choke metadata collision, DPCM residual, inactive noiseColorQ, and level normalization behavior. The LFSR check also confirms that changing only the waveform enum from LFSR_15BIT to LFSR_7BIT leaves output identical with the same lfsr7Bit flag.

Desktop render time is not an Android performance benchmark. The repository's full Gradle/JUnit suite was not executed; mixed protocol/export tests were kept outside the review. Listening comparisons, spectral alias measurements, exhaustive parameter-boundary fuzzing and device latency/underrun tests remain necessary.

## Recommended work order

1. Separate bass and hat choke groups; correct groove role mappings; fix DPCM decay, FM partial phase, VA noise-color routing and grain-hat filtering.
2. Preserve float headroom and user gain; correct low-frequency waveguide capacity and voice-steal release behavior.
3. Add focused regression tests for those failures, plus internal peak and spectral measurements.
4. Replace AudioTrack playback and UI-clock sequencing with Oboe playback and frame-timestamped events.
5. Add persistent 808 legato/gate behavior.
6. Refine the per-voice timbres and style-specific features, using matched-level listening comparisons and measured spectra.
