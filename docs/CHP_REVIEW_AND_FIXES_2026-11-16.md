# CHP engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed ChipDrumSynth, its patch validator, the CHP tweak/mutation branches, and the shared articulation, post-processing, tail and worker contracts it calls. All ten waveform branches and all sixteen generated pads were inspected. Oboe, native playback, USB and export implementations were excluded. Pending SFX/BNT edits were preserved.

This is a source review. No APK, compilation, tests, render probes, benchmarks, device installation or listening checks were performed, as requested. Git whitespace checking is the only automated check. Audio quality, CPU timings and device behavior remain unverified. Changes remain local on synthesis/sfx-bnt-engine-fixes; no commit or push was made.

## Confirmed issues and changes

1. **Noise PIT was inaudible.** The UI changed baseHz while pure LFSR output depended only on lfsrRateHz. Pure-noise PIT now changes the shift clock and displays that clock. Sweep and arpeggio multipliers also transpose that clock, so the sweep portion of PNC is effective. Tonal and hybrid PIT still tunes the tonal carrier. The noise clock remains bounded to 300–48000 Hz; upward changes saturate at that limit. For a direct pure-noise patch, baseHz remains an unused tonal-carrier field: set lfsrRateHz to tune noise.
2. **Cowbell ratio was overridden.** The renderer always substituted 1.4815 for a cowbell, silently defeating ringModRatio and its mutation. It now honors the patch ratio. The generated Phonk pulse cowbell explicitly requests its former 1.4815 ratio.
3. **Ring oscillator could run past a safe range.** A 20 kHz carrier multiplied by an 8:1 ratio reached 160 kHz. The carrier now folds neither oscillator independently: it is capped at 20000 / max(1, ratio), preserving the requested ratio while keeping both oscillator fundamentals at or below 20 kHz. Extreme requested carriers can therefore be lowered. This bounds fundamentals; it is not a guarantee that every modulation sideband or quantized harmonic is alias-free.
4. **PWM used the wrong trailing-edge travel and carried a duty-dependent mean.** Each pulse edge now receives its own PolyBLEP width. Duty targets settle over 1 ms, and pulse centering plus width-dependent normalization prevents narrow pulses from entering the subsequent safety clamp just because they were centered. This deliberately changes narrow-pulse level/shape and needs listening validation. Square waves retain their unit plateau scale.
5. **Volume DAC resolution was off by one bit.** Four-bit volume formerly had nine nonnegative settings, from a divisor of eight. It now has sixteen settings including zero, using a divisor of fifteen. Noise/envelope quantization uses the same divisor. DPCM accumulator step size now follows bitDepth instead of always using seven intervals. The named four-bit triangle retains its fixed sixteen-level waveform table; changing bitDepth affects its stepped volume, not that table.
6. **Decays were truncated.** The shaker had a 2.6-time-constant buffer, and every patch hit a four-second ceiling. CHP now uses the established percussion tail helper: peak-relative quiet stopping, a window of quiet output, enough room for clap strikes, and a smooth fade at the bounded ceiling. Allocation follows 9.2 decay constants plus strike/drain allowance, capped at twelve seconds (current legal decay reaches roughly 11.22 seconds). Short RIDE patches reserve room for their independent bell envelope. The helper can stop earlier when output is quiet; these bounds are not a promised rendered duration or noise-floor measurement.
7. **Cancellation missed worker interruption and completion.** CHP now checks both thread interruption and the caller callback at entry, every 1024 internal samples and completion, without clearing interruption. Generation does the same, including metadata-only requests. Zero velocity and zero-level requests return short silence after cancellation checks.
8. **Unused work remained in the render loop.** Inactive ring oscillators and LFSRs are skipped; pure-noise patches skip tonal phase advancement. A shared immutable interpolated semitone table replaces continuous pitch/filter-envelope exponentials. The continuous-mode static arp ratio is cached. Random mode no longer shuffles a table it never used; its decisions have a separate RNG from clap timing.
9. **Direct kit generation rendered sequentially.** Patches and seeds are now fully constructed before rendering. Four or more active pads use the existing bounded caller-plus-one-helper worker; small or metadata-only requests use the sequential path. Active selection and output order are retained. The regular UI may generate metadata then render in KitShaper, so this generator change does not imply that every UI action gains another speedup.
10. **Generated tuning and labels were inconsistent.** Root kick frequency is now the exact named note; the random detune and 66 Hz clamp were removed. The input root is reduced to a pitch class before sub-register selection. Tom notes no longer get moved off scale by frequency clamps. The zap carrier follows the root, and its arp offsets are quantized to the selected scale in a lower reference octave to avoid the generic MIDI-84 ceiling. Sweeps intentionally depart from those nominal notes. The YM square kick is labeled PulseKick instead of TriKick. Explicit pitch tweaks update generated note labels; mutation retains the base frequency of recognized named kicks.
11. **The SID filter switch was overridden by waveform choice.** sidNonlinearFilter now controls that filter explicitly. SID_RING_MOD no longer forces it on when false. Existing C64 tom/bell/ring presets already request it; other genres can use the ring waveform with a linear filter.
12. **Arp patch data was not bounded or snapshotted.** Validation and direct rendering now copy at most 64 steps, clamp each to −24..36 semitones, and replace an empty table with a root step. Repeated steps/order are preserved. No serialized fields or enum identities were added or removed.

## Waveform audit

| Waveform | Behavior and refinement |
| --- | --- |
| Pulse 12.5% | Narrow PSG pulse; corrected moving-edge handling, centering and headroom. |
| Pulse 25% | PSG pulse and sweep kick; same PWM fixes; optional LFSR blend retained. |
| Square 50% | Symmetric PSG pulse; cowbell second oscillator now honors the requested ratio. |
| Pulse 75% | Wide pulse and high-tom source; same duty morph and headroom corrections. |
| 4-Bit Triangle | Fixed 32-position, sixteen-level staircase; volume DAC, tuning and tail corrections apply. |
| 15-Bit LFSR | Long-register noise; clock PIT plus clock sweep/arp routing, DAC resolution and tail fixes. |
| 7-Bit LFSR | Short-register metallic noise; same control fixes; short-register feedback remains distinct. |
| Triangle + LFSR | Fast snare body plus high-passed wire tail; independent envelopes retained, volume/tail corrections apply. |
| C64 SID Ring-Mod | Triangle times pulse; ratio limit and explicit nonlinear-filter switch corrected. |
| 1-Bit DPCM Drum | Procedural delta-modulated target; accumulator resolution follows bitDepth, unused noise work skipped when absent. It does not decode a recorded console sample. |

These are console-inspired synthesis models, not cycle-accurate console emulations. The DAC curve comment now states that accurately. No new lo-fi filter, vintage quantizer or post-decimation distortion was added.

## Sixteen generated voices

| Pad | Voice | Review outcome |
| --- | --- | --- |
| 01 | Triangle/DPCM/pulse sub kick | Exact named pitch, correct waveform prefix, preserved note anchor during mutation. |
| 02 | Pulse sweep laser kick | Signed sweep retained; improved pulse edges, duty morph and tails. |
| 03 | Hybrid LFSR snare | Fast body and wire tail retained; corrected volume resolution and cancellation. |
| 04 | Four-burst clap | Seeded timing independent of arp mode; clock PIT now effective. |
| 05 | Closed hat | Noise-clock PIT and bounded clock transposition; choke group 1 retained. |
| 06 | Pedal hat | Existing contact articulation and darker clock/filter retained; choke group 1 retained. |
| 07 | Open hat | Fast/slow envelope blend retained; tail can drain; choke group 1 retained. |
| 08 | Metallic rim/blip | Seven-bit clock PIT and optional sidestick articulation retained. |
| 09 | Low tom | Actual scale-root octave retained without frequency clipping. |
| 10 | High tom | Scale-derived fifth retained without frequency clipping; SID toggle honored. |
| 11 | Bit arp zap | Root-based carrier and scale-derived arp; UP/DOWN/RANDOM and divider retained. |
| 12 | Cowbell/clank | Configurable ratio works; oscillator frequencies bounded together. |
| 13 | Ghost snare | Pulse/DPCM contrast and muted/slap articulation retained; DAC/edge fixes apply. |
| 14 | Shaker | Forward/backward collision gestures retained; removed early shaker-specific tail cutoff. |
| 15 | Wood/block/ring percussion | Genre waveform contrast retained; pulse/ring safety and filter fixes apply. |
| 16 | Crash cymbal | Noise-clock PIT, DAC resolution and full tail handling; optional RIDE bell room retained. |

## Deliberate boundaries and follow-up validation

The fixed triangle staircase, clocked noise and frame-stepped amplitude/pitch are part of CHP's character. Their residual aliasing is not eliminated by bounding the ring fundamentals. A future selectable band-limited staircase or hardware-specific clock table would be a separate synthesis upgrade, requiring listening and spectrum checks rather than an unverified replacement here.

Before release, validate all waveform extremes, pulse morph levels, high-ratio SID patches, quiet/long RIDE tails, clock-limit tweaks, seed repeatability, partial-pad selection and cancellation. Compare actual generation times on the target phone. These checks were not executed. Longer audible decays may require more rendering time; no measured speedup is claimed.

Existing patch shapes and seeded kit regeneration can sound different after these corrections. Serialization shape is unchanged. Existing saved note labels that were already inaccurate are not silently rewritten unless they match the recognized generated-label form. Custom names are preserved.
