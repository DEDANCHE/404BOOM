# SFX and BNT deep review and source fixes — 16 November 2026

Baseline: 7d67cb6 on main, including the upstream removal of BRK. Work is local on synthesis/sfx-bnt-engine-fixes. The removed BRK engine was not restored. This review covers DubSirenSynth, CircuitBentSynth and their control/generation callers; Oboe/native playback, USB and export implementations are excluded.

**No APK build, compilation, automated tests, audio-render probes, benchmarks, installation or listening checks were run.** The user's no-build/no-tests instructions remain in effect. Findings below are established by source inspection; post-change audio/performance results are unverified. Before-edit snapshots are stored under review-tools/sfx-bnt-fixes-2026-11-16 outside the repository.

## Confirmed findings and implementation

### P2 — SFX tail length could omit the first quiet echo and truncate feedback

The former tail estimator enabled echo/spring time only above a 5% mix threshold, while the render branches processed effects above 0.1%. A low wet mix with a long delay could therefore finish before the first delayed return. The estimator also ignored echoFeedback and limited tails to about 1.45 seconds, regardless of the repeat strength.

Effect processing and tail accounting now use the same nonzero-mix policy. Echo duration is budgeted from delay time and feedback, and quiet stopping spans the longest delayed return after the dry source ends. Spring time is budgeted separately. A final fade and 16-second ceiling bound extreme settings; the ceiling can still shorten a very high-feedback effect. No claim of an infinite or unconditionally complete decay is made.

### P2 — SFX feedback could not reach zero and changed with wet amount

Patch validation previously clamped echoFeedback to at least 0.1; the loop then imposed a separate minimum gain of 0.15 and coupled feedback to tapeEchoMix. Turning the nominal feedback value down could not remove recirculation, and changing wet amount also changed the loop decay.

Feedback now accepts zero and drives the loop coefficient directly. Wet amount controls the output mix independently. The two return-head weights are normalized to sum to one, keeping their gain separate from the feedback setting. Zero feedback still permits the first dual-head returns; tapeEchoMix=0 bypasses the echo.

### P2 — BNT zero bend still produced random pitch jumps

Glitch probability retained a fixed 18% floor. In CAPACITOR_SQUEAL and BIT_CRUSH_ARP, selected jumps did not consistently scale with bend amount. Thus setting bendIntensity to zero did not neutralize stochastic pitch jumps.

Random jump probability now goes to zero with bend amount. Capacitor jump size is also scaled by that amount. Optional glitchSlewMs (default 1.2 ms, validated 0..20 ms) smooths frequency transitions while preserving oscillator phase; zero retains abrupt transitions. Clock-starvation pitch sag is an independent, intentional behavior and is not disabled by setting random bend to zero.

### P2 — BNT clock processing jumped at the low end

The old renderer bypassed sample-and-hold below 2% starvation, then abruptly enabled a reduced clock and fixed-strength quantization. Its low-end control was not continuous with the bypassed state.

At zero starvation the new clock captures every internal sample and quantization strength is zero. A continuous clock curve and quantization blend introduce the existing clock/DAC character progressively. The scheduler countdown is advanced consistently so configured event intervals no longer include an extra internal sample. The built-in clock reduction is retained because it defines BNT; no extra lo-fi stage was added.

### P2 — BNT sub/duty controls were ignored in several modes

subMix reached only the speech and bit-arp branches. The speech source ignored dutyCycle, and the capacitor pulse used a fixed center width instead of the patch value. BIT_CRUSH_ARP used fixed widths for most steps.

All six modes now receive the same controlled sub blend before the clock stage, with a pulse sub for bit arp and a sine sub elsewhere. Speech excitation includes a pulse component so dutyCycle matters. Capacitor PWM is centered on the requested duty, and arp widths derive from it. Duty movement is smoothed. Small nonzero sputter values are no longer discarded by the old 5% threshold.

### P2 — BNT bass was attenuated before sub protection

A 35 Hz DC blocker preceded the shared sub-protected post-chain. It attenuated low kicks/sub components before the later crossover could preserve them. The blocker is now derived at 4 Hz. The redundant final tanh stage was also removed so the shared post-chain handles the global drive once; the speech voice retains its own bounded formant waveshaping.

### P2 — BNT long decays were faded while still strong

The old maximum buffer was two seconds with a six-millisecond final fade. At the maximum 1.6-second decay constant, the mathematical envelope is still about −10.9 dB at two seconds.

The new buffer budget follows the envelope, with a 16-second absolute ceiling and a longer end fade. Quiet stopping waits until a conservative late-envelope point and uses a 100 ms window, covering slow sub cycles and the ordinary glitch interval. This is a bounded render policy, not proof that every stochastic future event is inaudible. Longer tails intentionally increase audio length/work compared with the old truncation; no speedup is claimed.

### P3 — Carrier generation and arp offsets contradicted the musical labels

Both generators clipped transposed roots to a fixed MIDI range and used wide carrier detuning. BNT's named notes could therefore disagree with their carrier. Its fixed arp intervals were not valid in every selected scale, and a generic MIDI quantizer's upper clamp could collapse a high step onto an unrelated pitch class.

Roots now fold by pitch class, and carriers fit their register by whole octaves without the former ±6–8% jitter. BNT generated arp steps are selected directly from allowed relative scale offsets without a MIDI-84 clamp. New pitchSteps values are validated to at most 16 distinct offsets in −24..36 semitones. Existing named Bent-note labels update when PIT changes; descriptive labels such as Bent Clap and Speak Vowel A are preserved.

The primary carriers and arp targets are scale-based. Intentional sag, capacitor sweeps, pitch slew, FM/ring sidebands and noise are not guaranteed to stay on scale notes. Comments now describe that distinction rather than promising fully scale-locked glitch audio.

### P3 — Some SFX rate controls were unused; oscillator/effect work continued unnecessarily

LASER_ZAP and TAPE_REWIND ignored modRateHz in their pitch trajectories. SFX also kept generating the dry oscillator and modulation during an effects-only tail, allocated disabled delay tanks, and repeatedly used general circular remainder/floor operations for known bounded tap reads.

Laser and rewind now include restrained rate-dependent pitch movement. Dry generation stops when its gate ends, while the tone filter and effect returns continue. Disabled tanks are not allocated/run. Bounded wrap/read helpers replace unnecessary general remainder operations, and horn-detune phase updates run only for the horn voice.

### P3 — Hard XOR and capacitor pulse correction discarded transition information

BNT applied a fresh hard Boolean threshold to already band-limited oscillator samples. Its capacitor voice then phase-modulated a pulse while passing only the unmodulated carrier increment to the pulse correction.

The XOR branch now uses the bipolar product equivalent, retaining oscillator transition correction instead of re-thresholding it. Capacitor pulse correction uses the actual signed phase advance, including reverse motion, and respects the requested pulse width. Moving PWM, nonlinear products and deliberate clock starvation can still produce spectral artifacts; the implementation is not claimed to be alias-free.

### P3 — Default cancellation and repeatable parallel generation needed completion

Both old renderers called only the supplied cancellation callback; their default callback did not inspect thread interruption. Both now check thread status and caller cancellation at entry, periodically, before/after final trimming and in kit rendering. The interruption flag is preserved. Level-zero rendering returns a short silent buffer.

All seeded patches are constructed before work is dispatched. Four or more active pads use the existing bounded caller-plus-one-helper worker; metadata-only/small selections stay sequential. Each render owns its random and effect state. The app's usual generation path already uses KitShaper workers, so this direct-generator change alone is not evidence of a phone speed improvement.

## Every SFX voice

| Mode | Source and refinement |
|---|---|
| CLASSIC_SIREN | Smoothed sine LFO driving the pulse/saw/sub source; velocity affects excitation into the resonator and effects. |
| STEPPED_ARP | Seeded eight-step pitch modulation with smoothed transitions; table-based pitch ratios and corrected carrier-note selection. Its FX modulation pattern remains free rather than a newly added musical sequencer. |
| LASER_ZAP | Descending curved zap with a restrained rate-dependent ripple; no longer ignores modRateHz. |
| HORN_RISER | Rising contour with two detuned saw components and controllable sub; unused detune work is skipped in other modes. |
| SPACE_ECHO_CHIRP | Smoothed chirp gating into spring/dual-head delay; delay-aware tail stopping retains later returns even at low wet amount. |
| TAPE_REWIND | Spin-up/brake curve, filtered scrub noise and rate-dependent motion; source work stops at the dry gate while effects decay. |

Six genres plus ANY remain 16-pad variations of these six modes. The spring is a dispersive delay approximation and the echo is an inspired dual-head effect; neither is presented as a measured hardware reproduction or a real recording played backward.

## Every BNT voice

| Mode | Source and refinement |
|---|---|
| CLOCK_DROOP | Sagging primary clock with pulse/ring blend; continuous starvation onset, lower DC corner, common sub and longer bounded decay. |
| XOR_RING_GLITCH | Dual pulse product and bipolar XOR-equivalent blend; retains corrected transitions and gains a working sub blend. |
| FORMANT_TOY_SPEECH | Three smoothed formant bands with noise consonants; duty-sensitive excitation, independent audible sub, and velocity-dependent tone. This is a toy vocal effect, not intelligible speech synthesis. |
| STEPPED_NOISE_BURST | Clocked LFSR/noise excitation with pulse interaction; preserved deliberate stepped noise, common sub, corrected clock control and tails. |
| CAPACITOR_SQUEAL | Capacitor pitch curve and phase/PWM modulation; zero-bend random-jump fix, signed pulse correction and active duty control. |
| BIT_CRUSH_ARP | Seeded, scale-aware pitch choices and duty steps; optional pitch slew, controllable pulse sub and a validated step pattern. |

Six genres plus ANY are retained. The existing MODEM CHAOS enum identifier is unchanged for compatibility; no modem protocol or exact analog-circuit simulation is claimed.

## Six-knob behavior

| Control | SFX | BNT |
|---|---|---|
| PIT | Carrier frequency | Carrier frequency; exact Bent-note labels follow it |
| DEC | Dry gate duration; effects may ring afterward | Envelope decay; tail budget follows it |
| TON | Tone cutoff plus the existing rate macro | Tone cutoff plus the existing formant macro |
| DRV | Shared post-chain drive | Existing drive/starvation macro; intrinsic clock processing remains |
| PNC | Spring amount | Bend amount / stochastic pitch motion |
| RES | Filter Q plus the existing echo-amount macro | Tone Q and speech formant resonance |

Existing multi-parameter knob macros were retained; this task does not add advanced controls to the UI. Feedback, duty, sub, slew and step settings remain patch-level controls.

## Performance, compatibility and verification limits

Shared immutable interpolated curves replace repeated per-sample power calculations for pitch ratios and contour shapes. The capacitor/sag curves, source coefficients and rate increments are cached. BNT avoids pulse calculations for unused oscillators. These alter numerical curves slightly; no bit-identical compatibility is claimed.

New SFX and BNT patches use CLEAN_16BIT rather than automatically adding a second 12-bit vintage stage. Explicit existing vintage choices remain honored. BNT's user-controlled sample/clock reduction and DAC behavior remain intrinsic to its sound. No extra lo-fi filter, change to the 16-bit output pipeline, shared normalizer, Oboe engine, USB or export implementation was added.

Changed application files: DubSirenSynth.kt, CircuitBentSynth.kt, new FxRenderSupport.kt, and the BNT note-label portion of RandomPadGeneratorViewModel.kt. Other engines and the upstream BRK removal remain intact. Work is uncommitted/local; no push or merge was performed.

Validation is limited to source/caller inspection and patch whitespace checks. Build success, audible quality, pitch/scale behavior across presets, peak/RMS balance, cancellation timing, seeded equivalence, alias rejection, actual tail length and device performance remain unverified until builds/tests are permitted. Longer natural tails can cost more processing despite the loop reductions. Existing SFX/BNT presets and seeds can sound different after these fixes.
