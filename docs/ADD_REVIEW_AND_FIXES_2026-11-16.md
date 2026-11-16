# ADD engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed all six AdditiveSpectralMode branches, all sixteen generated pads across eleven named genres, ADD tweak and mutation routing, patch bounds, and the existing articulation, tail, worker and post-processing contracts they use. Oboe/native playback, USB and export implementations were excluded. Pending CHP/SFX/BNT changes were preserved.

No APK, compilation, tests, render probes, benchmarks, device actions or listening checks were performed, as requested. Source inspection and Git whitespace checking are the verification completed here. Timing, audio quality, spectra and device behavior remain unverified. Work is local on synthesis/sfx-bnt-engine-fixes; no commit or push was made.

## Findings and applied changes

### Partial selection, pitch and envelopes

- **Negative sweeps lost audible partials.** Setup discarded every partial whose final nominal frequency was outside 22–18600 Hz, even when a negative sweep placed it inside the audio band at the start. Setup now considers a conservative frequency interval spanning both sweep endpoints and strike dispersion. Only candidates that cannot enter the supported band are removed.
- **Negative spectral shifts froze phase.** The old render loop clamped negative phase increments to zero, potentially turning a shifted partial into a static offset. Phase now advances in either direction and wraps consistently. Frequency guards use absolute frequency, fade around the low-frequency boundary, and use output Hz rather than oversampling-dependent normalized constants. Partials crossing through zero become quiet instead of producing a held DC component.
- **High-frequency attenuation was applied twice.** Static setup attenuation and the dynamic sweep guard both reduced the same upper partials. One dynamic guard now covers 16.3–19.7 kHz, with a separate 22–30 Hz low-frequency fade. Power normalization uses the retained bank and its initial formant weights; there is no time-varying bank normalization that pumps as partials enter or leave range.
- **Filter/formant motion depended on the first surviving partial.** If the fundamental was pruned, partialEnv[0] represented another partial with another decay rate; if none survived, its default value stayed at one. An independent body envelope now drives filter and formant progress, including noise-only results. Strike-bloom fundamental recognition also uses the original spectral harmonic rather than compacted array position.
- **Tiny legal pitch sweeps were ignored.** Removed the 0.05-semitone activation threshold. A bounded interpolated ratio table covers the full −24..48 range without render-loop pow calls. Frequency modulation still uses the existing short control interval.

### Controls and spectral modes

- **Formant and comb depths were overridden.** FORMANT_RESONANT forced at least 85% formant depth; COMB_PHASER forced at least 55% comb depth. Both now respect the full configured depth, including zero. The mode still determines its frequency topology. Generated formant/comb recipes already provide explicit nonzero depths.
- **A stopped comb clock changed the wrong effect.** Comb depth with rate zero used to feed a fallback formant emphasis. It now produces a static comb at its current phase. Nonzero rate animates it. Kicks can use comb shaping on upper partials while anchored kick/tom/bass fundamentals are protected. Previously every kick bypassed the comb entirely.
- **Negative odd/even settings were inert in the hollow mode.** The full −1..1 range now changes the balance. Negative values progressively reduce the even-partial floor and strengthen odd components; positive values increase even weight.
- **Noise-formant routing jumped at depth thresholds.** Noise-filter cutoff and resonance now blend continuously with formant depth instead of switching at 0.15/0.35. With a swept formant, the noise band follows the same center trajectory. The resonant band-pass remains the existing exciter filter, with no additional Q attenuation or new lo-fi stage.
- **Spectral updates repeated costly trigonometry excessively.** Comb/formant target gains now update at 1.5 kHz and interpolate at the internal render rate. Filter coefficients update only when cutoff changes by more than 4 Hz. Static gains remain static, finished partials are excluded, and headroom calculations moved out of the loop. Strong wavefold drive uses 4x internal sampling; other patches retain 2x. This is a quality/CPU tradeoff, not a measured speedup claim.

### Excitation, tails and generation

- **Later clap bursts inherited an almost dead noise envelope.** Each of the four strikes now retriggers excitation. The early bursts use short decay steps scaled by noiseDecayMs; the final strike uses noiseDecayMs directly. Envelope recurrences replace per-sample burst exponentials. Excitation is enveloped before the noise filters so their state can drain after the source becomes quiet. This intentionally changes clap tail energy and requires listening validation.
- **Noise and clap timing changed when the partial bank changed.** Topology, noise and clap timing now use separate seeded RNG streams. Each candidate partial consumes a fixed pair of topology/phase draws before pruning. Changing how many earlier partials survive no longer shifts later phases or the noise/timing streams. Old seeds may produce a different sound than the former implementation; deterministic state is local to each render.
- **Long and low-level noise tails were truncated.** Buffer sizing ignored noiseMix at or below 0.02 and imposed a six-second ceiling. Sizing now includes any nonzero noise layer and an independent RIDE bell decay. The existing percussion tail helper supplies a quiet window and a smooth bounded ceiling. At the largest legal decay, its allocation is about 16.73 seconds, below the new eighteen-second cap. Quiet stopping is held off while live swept or deeply notched partials may return. This does not guarantee that an output lasts that long or meets a measured noise-floor target.
- **Low bronze gongs were treated as bright crashes.** CYMBAL + METALLIC_INHARMONIC below 320 Hz now retains its low partial weights and bypasses the bright-cymbal high-pass. Bright crashes and hats retain their existing treatment. This is a source-level low-gong classification using existing fields; crossing its boundary changes the voice treatment.
- **Named root kicks were detuned and clipped.** Removed the random detune and 65 Hz clamp; Pad 01 now stores the exact named root frequency. Root input is reduced to a pitch class before choosing its sub register. The redundant high-tom frequency clamp was removed. The secondary kick remains an intentionally contrasting drum pitch. Named-kick mutation retains its carrier; explicit PIT changes update recognized generated note labels. Custom names remain untouched. Warehouse's metallic rim is now labeled Clank Rim.
- **Generation was sequential and metadata inconsistently validated.** All sixteen patches are constructed and validated before rendering. Four or more active pads use the existing caller-plus-one-helper worker; small and metadata-only requests remain sequential. Patch order and active-pad selection are preserved. UI generation can already use metadata followed by KitShaper rendering, so this direct-generator change does not imply an extra speedup for every UI action.
- **Cancellation omitted interruption and completion checks.** Entry, setup, periodic loop, trim completion and generation/dispatch checks now combine the caller callback with worker interruption, without clearing the interruption flag. Zero velocity or zero level returns short silence after checking cancellation. Transient punch is bounded once before it is used in source/headroom calculations.

## Six spectral modes

| Mode | Retained identity and refinement |
| --- | --- |
| Harmonic Drawbar | Integer harmonic bank, tilt and individual decays; protected bass carrier and improved signed sweep handling. |
| Odd Hollow Square | Harmonic bank with odd emphasis; the full signed odd/even control now works. |
| Stretched Inharmonic | Seeded bronze/plate ratios and stiffness/stretch; low-gong body and stable per-candidate random draws. |
| Spectral Formant | Slightly dispersed harmonic bank with a controllable spectral peak; depth zero is respected and sweep uses its own body envelope. |
| Animated Comb Notch | Slightly offset partials and logarithmic notches; depth zero, static-rate behavior and interpolated animation corrected. |
| Unison Cluster | Paired detuned spectral groups; paired weights/decays retained, sweep guards and fundamental recognition corrected. |

## All sixteen generated voices

| Pad | Voice | Relevant review result |
| --- | --- | --- |
| 01 | Harmonic sub kick | Exact named tuning; aligned attack phases and clean-sub processing retained. |
| 02 | Secondary/zap kick | Genre pitch contrast retained; full signed sweep and tail handling. |
| 03 | Spectral snare | Body/wire balance retained; stable noise stream and independent filter envelope. |
| 04 | Comb/formant clap | Four true noise retriggers, continuous formant routing and controlled final tail. |
| 05 | Metallic closed hat | High-frequency emphasis and high-pass retained; single frequency guard and depth fixes. |
| 06 | Pedal hat | Existing contact gesture retained; shared hat choke group preserved. |
| 07 | Open hat | Longer partial/noise decays retained; full tail drain and hat choke group preserved. |
| 08 | Hollow/clank rim | Hollow balance now responds across its range; Warehouse label matches its metallic source. |
| 09 | Low harmonic/formant tom | Root-octave pitch and anchored carrier retained; independent formant progress. |
| 10 | High harmonic/formant tom | Scale-derived fifth retained; common spectral/tail fixes. |
| 11 | Signature spectral percussion | All genre modes retained; signed sweeps and interpolated spectral motion. |
| 12 | Bronze gong/crystal bell | Low metallic gong keeps body; other bells retain their own frequency topology. |
| 13 | Ghost snare | Muted/slap contrast retained; stable partial/noise streams. |
| 14 | Partial shaker/cabasa | Forward/backward collisions retained; comb motion and noise-tail handling. |
| 15 | Signature second percussion | Laser/formant/hollow/mallet variants retained; full depth and signed pitch behavior. |
| 16 | Crash/ride/gong contrast | Bright cymbal processing retained; independent RIDE bell room and long-tail handling. |

## Release limits and further upgrades

No new lo-fi filter or degradation stage was added. Fresh kits remain CLEAN_16BIT; explicitly stored vintage settings are honored. No patch fields, enum identities or storage schemas changed. Existing patches can sound different because depth overrides, clap envelopes, spectral guards, random draw ordering and low-gong handling were corrected.

Before release, listen and compare spectra for signed sweeps through zero, entering upper partials, extreme formant/comb controls, short clap decays, low-gong body, high-drive wavefolding and long rides. Check cancellation, partial-pad determinism and actual generation times on the phone. None of these checks ran. Strong wavefolding and longer audible tails can consume more CPU despite reduced modulation overhead.

A future per-partial oscillator recurrence or pruning based on measured output error could reduce sine evaluations further, but requires drift/error and listening checks. Dedicated gong/crash role metadata could replace the existing-field low-gong heuristic if a later storage/UI change is desired. Those are separate upgrades, not verified fixes silently included in this source-only pass.
