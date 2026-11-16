# BNT focused second review and fixes — 16 November 2026

Scope: all six CircuitBentSynth modes, shared FX pulse correction, and BNT pitch/mutation callers. This extends the earlier SFX/BNT review on synthesis/sfx-bnt-engine-fixes. The first-pass SFX work remains in the working tree; this second pass changes no SFX rendering algorithm. Main remains at the upstream BRK-removal baseline, 7d67cb6.

**No APK build, compiler, automated test, audio-render probe, benchmark, phone installation or listening test was run.** Work was limited to source/caller inspection and patch whitespace checks. Before-second-pass snapshots are stored under review-tools/bnt-deep-fixes-2026-11-16 outside the repository.

## Additional findings and source fixes

### P2 — Moving duty changes the velocity of the trailing pulse edge

The previous pulse helper used the phase increment for both pulse edges. When the smoothed duty changes, the falling-edge coordinate moves by phase increment minus width change. This is especially important for the capacitor's simultaneous phase and width modulation.

The BNT pulse helper now receives widthChange. Leading/trailing BLEP windows use the absolute travel of their respective edge, including negative relative motion. Standard pulse voices pass the smoothed duty delta; the capacitor voice tracks its own prior modulated width. This is a local transition correction, not a claim that arbitrary PM/PWM/nonlinear clock reduction is alias-free.

### P2 — One RNG made otherwise independent controls interact

Pitch events, vowel targets, dropout decisions and audio noise shared one random stream. Enabling sputter caused extra draws and therefore changed later pitch/vowel choices. Noise-producing modes also advanced the scheduler's random stream at audio rate.

There are now independent seeded pitch, vowel, sputter and noise generators. Changing sputter no longer changes the pitch-event stream; enabling noise does not consume vowel or pitch draws. The bend parameter still intentionally controls the shared pitch/vowel event schedule. Exact old random sequences change; seeded reproducibility is a source design property that has not been runtime-tested here.

### P2 — Quiet output could occur before later stochastic activity

The first-pass tail heuristic allowed quiet stopping while glitch/dropout scheduling was still active. A temporary low gate is not proof that a later event cannot become louder.

BNT now has a finite source window of 8.3 envelope time constants, ending with a 30 ms raised-cosine release. Pitch, vowel, noise and dropout scheduling stops when that window closes. Tone and post-chain filter state then drains, with quiet stopping allowed only after source closure plus a guard interval. The maximum buffer is the source window plus 300 ms (still bounded by the shared 16-second ceiling). At current DEC limits this is approximately 0.632–13.58 seconds before quiet trimming.

The 8.3-tau point is about −72 dB on the bare envelope, not a measured final PCM loudness guarantee; resonance/drive alter the output. The final source release and ceiling fade are deliberate time bounds. No claim of a mathematically infinite tail or measured latency improvement is made. Source work is skipped during the drain interval.

### P2 — Restricted arp targets could introduce an unlisted root

The previous jump scheduler reset the pitch target to zero whenever it did not choose a new event, even if a custom pitchSteps set omitted zero. Its initial state also assumed zero. The first duty update advanced the sequence index before playing the declared first step.

With arp bending enabled, a restricted step set now starts on a listed target and retains its last target between stochastic changes. A set containing zero starts at the base target. With bend disabled, the neutral base remains the intended result. The duty sequence now starts at index zero. These rules apply to jump targets; voltage sag, optional pitch slew and modulation sidebands can still move instantaneous audio away from scale notes.

### P2 — Speech resonance had redundant explicit attenuation

ResonantSvf.processBandPass() already multiplies by k=1/Q to normalize center gain. BNT then divided each formant's weight by sqrt(Q), imposing an additional level reduction as resonance increased.

The extra Q-dependent division has been removed; fixed formant weights feed the existing bounded speech waveshaper. Q still changes bandwidth and the final tone-filter response. High-Q integrated RMS can naturally differ, and the result has not been level-matched or listened to. Formant filters are now allocated only for the speech mode.

### P3 — Note mutation changed tuning while retaining the old name

PIT label handling was corrected in the first pass, but MUTATE still drifted the carrier of a named Bent-note pad by an arbitrary frequency ratio and retained its old note label.

MUTATE now preserves the carrier for recognized Bent-note pads while changing their circuit/timbre parameters. Descriptively named FX retain their free pitch mutation. PIT remains the explicit way to retune named notes, updating their label. This does not add a new UI control or change other engines' mutation behavior.

### P3 — Unused sub work and irrelevant formant setup

When subMix is zero, the second pass skips the sub oscillator's phase/output work. Non-speech modes no longer construct the three speech resonators. Existing first-pass reductions of unused second-pulse work and per-sample pow calculations remain. Timing and memory effects are unmeasured.

## Complete BNT voice audit

| Mode | Current source contract and refinement |
|---|---|
| CLOCK_DROOP | Voltage/clock sag, primary pulse and controlled ring blend. Retains continuous starvation onset, zero random-jump probability at zero bend, common sub blend, 4 Hz DC blocker and the new bounded source/drain policy. |
| XOR_RING_GLITCH | Two pulse oscillators with DC-balanced ring and bipolar XOR-equivalent blending. Both moving-duty edge corrections are retained; no fresh hard sign-threshold is added. Pitch/dropout streams are independent. |
| FORMANT_TOY_SPEECH | Saw/pulse/noise excitation through three moving formant bands. Corrected Q weighting, speech-only resonator allocation and independent vowel/noise randomness. A static vowel at zero bend is intentional; this is not intelligible text-to-speech. |
| STEPPED_NOISE_BURST | LFSR/noise clocking with pulse interaction and optional sub. Fine noise no longer changes pitch/dropout random sequences. Intrinsic stepped noise and DAC/clock reduction remain intentional. |
| CAPACITOR_SQUEAL | Capacitor curve, PM/PWM and stochastic jumps. Duty and phase travel are tracked separately; zero bend disables random jumps, and source scheduling ends before tail stopping. No exact analog-circuit or alias-free claim is made. |
| BIT_CRUSH_ARP | Scale-derived jump targets, duty stepping and pulse sub. Correct first duty step, allowed-target initialization/hold, optional glide, and note-preserving mutation. It remains a stochastic arp, not a newly added ordered sequencer. |

Six genres plus ANY continue to generate 16 pads from these modes. No new mode/genre or lo-fi stage was added. The existing clock/DAC transformation remains user-controlled and intrinsic to BNT.

## First-pass fixes retained

- Entry, periodic and completion cancellation checks preserve thread interruption state.
- Zero random bend disables stochastic jumps; zero clock starvation captures every internal sample and has zero quantization strength.
- Sub and duty controls reach every relevant voice. The low-end clock/sputter thresholds were removed.
- The upstream DC blocker uses 4 Hz and the redundant final drive stage is removed.
- Generated carriers preserve pitch class, arp target sets use the selected scale, and named note labels follow PIT.
- Full seeded patch construction precedes bounded rendering workers; metadata-only/small selections remain sequential.
- Fresh patches use CLEAN_16BIT instead of an automatic second vintage quantizer. Explicit older vintage choices remain honored.

## Scope and verification limits

Changed in this second pass: CircuitBentSynth.kt, the BNT-only fxPulse helper in FxRenderSupport.kt, and the BNT mutation branch in RandomPadGeneratorViewModel.kt. Other FX support functions and the first-pass SFX renderer were left as they were. AFR/djembe, ASI/PRC, Oboe/native playback, USB/export code and the upstream removal of BRK were not changed.

No test pass count, successful compilation, listening quality, measured headroom/alias rejection, old PCM compatibility, seed equivalence or phone speed result is asserted. The new source window, RNG separation, pulse handling and formant weighting intentionally change existing BNT sounds. Future build/audio/cancellation/seed/level/tail/device checks remain necessary when permitted. Changes are local and uncommitted; nothing has been pushed or merged.
