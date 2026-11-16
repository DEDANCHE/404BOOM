# 808 synthesis review and source fixes — 2026-11-16

## Scope and verification limits

Reviewed Sub808Synth, Sub808KitGenerator, Sub808Patch validation, the 808-only BassTexture implementation, scale helpers and the existing render-worker/tail interfaces. Coverage includes all 23 concrete genre recipes, the ANY selector, waveform morph, Reese unison, shaped sub-octave, harmonic/drawbar layers, four click settings and all three glide curves. The previous uncommitted VA work is preserved on synthesis/va-deep-review-fixes.

This is source review and editing only. No APK build, compilation, tests, render probes, benchmarks, device installation or listening checks were performed. git diff --check is the only automated validation. Runtime correctness, generation speed and sound quality remain unverified. No Oboe, native playback, export or USB implementation was reviewed or changed. No commit, push or merge is part of this request.

## Findings and applied fixes

| Finding | Source change and practical effect |
| --- | --- |
| Release remained nonzero beyond releaseMs, then was attenuated by a fixed end-of-buffer fade. Its audible shape depended on the allocated buffer. | Normalize the exponential release by its endpoint so it reaches zero at the declared release duration. After that, feed silence through the filters and effects to let their state decay. |
| A fixed 50 ms allowance cut delayed Techno rumble while it could still be audible. | Reuse the bounded FxRenderTail helper. Allow filter drain plus a conservative feedback-decay allowance. Quiet detection waits at least the longest delayed return plus 15 ms. The maximum allocation remains below the existing 16-second safety ceiling for legal 808 settings; quiet detection may finish earlier. |
| Donk and Amapiano additive textures bypassed the amplitude envelope and main tone filter. | Add them to source excitation before drive, accent and the main filter; apply the source envelope. Techno rumble remains after the main filter so its delayed state drains naturally. |
| Sub-octave protection started at the destination frequency and used a 48 kHz smoothing constant at a 96/192 kHz internal rate. | Initialize from actual starting glide/punch frequency and calculate the 5 ms smoothing coefficient at the render rate. |
| Sub-octave gain normalization still reduced the fundamental when infrasonic protection muted that oscillator. | Normalize using the actual guarded sub-octave weight; update once per output frame. This intentionally changes low-note balance. |
| Two 10 Hz DC blockers attenuated the lowest playable bass more than needed. | Use 4 Hz DC blocking for this renderer. This retains DC removal while reducing attenuation at the supported low notes. Shared post-processing implementation is unchanged. |
| Raw resonance reached the ladder filter, and raw accent/tempo bypassed the renderer's finite-value fallbacks. | Snapshot bounded resonance, accent, tempo and transient/body controls before use. Seed grit from the bounded tuning value. Preset validation continues rejecting corrupt numeric presets. |
| Velocity zero was coerced to one, and zero-level patches still ran a complete render. | Return short silence after the cancellation check when velocity is nonpositive or level is zero. |
| Render cancellation depended only on an optional callback inside the sample loop. | Check thread interruption and callback at entry, periodically, before finishing and after tail trimming. Apply the same policy to kit generation. |
| Glide, punch and filter sweeps repeated exp() in the hot loop; linear and S-curve glides kept evaluating it after landing. | Use an immutable interpolated semitone-ratio table covering ±72 semitones at 32 steps per semitone. Stop glide calculations at the target. Extremely small punch/filter modulation is treated as finished, avoiding denormal tails. This is an approximation and needs eventual audio verification. |
| LFO sine evaluation was duplicated for pitch and cutoff; cutoff coefficient work ran at output sample rate. | Reuse the pitch LFO value for cutoff and evaluate modulation targets at a 6 kHz control rate, retaining the existing 3 Hz coefficient-change threshold. Fast envelope/ladder sweeps need eventual listening verification. |
| Shaped-sub normalization recomputed a constant tanh() each tick. Some inactive waveform/harmonic work continued unnecessarily. | Cache shaped-sub gain normalization, skip inactive waveform endpoints and harmonic phase updates, allocate the Reese high-pass only when needed, and skip oscillator/grit evaluation after the source envelope finishes. |
| Bass textures advanced unused phases and evaluated fixed exponential envelopes per sample. | Advance only the selected texture's phase and use precomputed exponential multipliers. Replace delay-index modulo with wrap branches. |
| The public scale-kit renderer rendered every pad serially. | Use the existing bounded AudioRenderWorkers mapping while preserving note order and local render state. The genre-kit generator already used bounded workers and keeps that design. |
| At high roots, low pads were octave-folded through a 16-note helper while upper pads and slides used the original root. Out-of-range roots were clamped to C at a boundary. | Fit one root by whole octaves for the complete genre-kit layout, then derive seven lower degrees, four upper tones and all slides from that root. The independent 16-note scale helper still fits its full span. Both preserve pitch class when fitting generated roots. |
| Pad descriptions called the upper row a seventh and the choke group Group 1, although the code used a double octave and ChokeGroups.BASS. | Correct the descriptions, validate completed pad patches before rendering and preserve the existing pad roles and bass choke group. |
| Several recipes automatically selected 12-bit processing despite the established request for clean generation. | Fresh recipes now finish with CLEAN_16BIT. Explicit stored vintage choices remain honored by render(). Remove automatic vintage assignments and misleading bit-depth promises from 808 labels, including the paired VA/808 pad name. No new degradation/filter was added. |

## Voice and control coverage

The engine is one layered bass voice with genre recipes, rather than 23 independent renderers. All recipes receive the applicable envelope, tuning, cancellation, clean-generation and headroom fixes above.

| Style | Distinctive synthesis path examined | Relevant refinement |
| --- | --- | --- |
| Acid 303 | Saw-heavy morph, ladder resonance, large filter sweep, tick and glide | Finite ladder controls; cheaper sweep/glide calculations; release/filter drain |
| Afrobeats | Mild waveform morph, filter transient, woody click | Envelope/tone consistency and low-note balance |
| Amapiano Log | Resonant hollow body, shaped sub, second/third harmonics, additive log texture | Texture follows attack/release, drive and tone; incremental texture decay |
| Baile Funk | Strong pitch drop, tube drive, top-kick click | Release completion, sub guard timing and hot-loop refinement |
| Boom-Bap | Dark tone, shaped sub, wood click | Clean fresh resolution and corrected style/pad labels; low-note headroom |
| 90s Dancehall | Rounded sub, analog tick, body emphasis | Clean fresh resolution and corrected tagline; envelope/headroom fixes |
| Detroit Reese | Detuned side oscillators, high-pass side layer, LFO, waveform morph | Reused LFO, cached sweep ratios and active-layer processing |
| DnB Roller | Sustained sub, Reese detune, modulation and filter envelope | Correct sub smoothing, low-note balance, cheaper modulation and release drain |
| Donk Bounce | Wavefold drive, pitch drop, resonant filter, short FM-like additive layer | Additive layer obeys source envelope and tone; incremental texture envelopes |
| Dub Reggae | Slow attack, very low tone, long sub body | Reduced low-note DC attenuation, clean generation and continuous release |
| Electro 808 | Predominantly sinusoidal body, modest harmonics and top-kick click | Preserve original clean drive character; envelope, headroom and cancellation fixes |
| Footwork Juke | Fast attack, short body/release, click and pitch drop | End release at declared duration; remove fixed buffer-end shaping |
| Future Scoop | Negative punch semitones, wavefold drive, rising pitch | Keep negative scoop range; initialize sub guard from the low starting pitch |
| Jersey Club | Short percussive body, strong punch and click | Correct release termination and actual sub-layer normalization |
| Lo-Fi Chill | Soft attack, dark tone, grit and sub layer | Preserve legacy style identity; fresh patches use clean resolution without automatic bit reduction |
| Miami Bass | Long release, sinusoidal boom, tick and shaped sub | Correct long-release endpoint and filter drain; retain low-note body |
| Neo-Soul | Slow attack, warm sine/sub, gentle grit and glide | Continuous release, low-note balance and cheaper glide calculations |
| Phonk Drift | Wavefold drive, tick, harmonics, grit and filter transient | Fresh clean resolution; preserve intentional drive; sweep/headroom improvements |
| Rage Hyper | Heavy wavefold, bright morph, harmonic stack, S-curve glide | Preserve existing 4x wavefold policy; optimize morph/glide and release processing |
| Techno Rumble | Long source body, LFO, grit, tempo-related two-delay feedback | Bounded tempo, feedback-tail allowance, delayed-return quiet window and fewer unused texture calculations |
| Trap Drill | Wavefold/tube alternatives, S-glide, shaped sub, click and punch | Correct sub start/smoothing, shared release and glide refinements |
| UK Garage | Percussive organ second/third/fourth/sixth partials and filter transient | Preserve drawbars, optimize inactive layers elsewhere, correct release and kit register |
| West Coast | Smooth glide, top-kick transient, shaped bass body | All glide curves stop at their target; common kit register and low-note balance |

Four click selections were examined: NONE, ANALOG_TICK (2 ms window), TOP_KICK and WOOD_THUD (4 ms windows). The dedicated click transient remains independently controlled; it is not forced through the slower body attack. EXPONENTIAL, LINEAR and S_CURVE retain logarithmic pitch travel and the declared glide duration. Stored glide origins remain usable; a null origin requires a caller-supplied audition origin to produce a slide.

The 16 genre-kit roles remain: root, alternate punchy root and six further lower degrees; four upper tones; and fifth-to-root, octave-to-root, root-to-octave and upper-fifth-to-fifth slides. Upper tones follow the shared scale helper's root/color/fifth/double-octave layout. The separate public scale-kit method still returns 16 consecutive scale degrees. Random pad variation is prepared before worker rendering, keeping seeded patch order stable.

## Deliberate limits and follow-up

- Harmonics and nonlinear processing already run at 2x or 4x rate through the existing anti-alias path. The legal highest root plus punch can put some organ energy above output Nyquist, but its sixth harmonic remains below internal Nyquist at 2x. This review does not label that as a proven internally aliased oscillator or add an unverified harmonic guard.
- The existing oversampling selection policy is retained to avoid adding an unmeasured generation cost. Source changes remove repeated expensive work, but no speedup percentage is claimed.
- Correctly drained Techno rumble can create longer samples and more processing than the previously truncated version. The feedback allowance is a conservative source-derived bound, not a measured tail duration; quiet detection bounds unnecessary trailing work.
- Shared waveform helpers, saturation algorithms, ladder topology, output format and native playback remain unchanged. Computation remains floating point internally and the render API still returns ShortArray PCM; this is not a 32-bit-float pipeline conversion.
- The next authorized validation pass should compile and listen to minimum/maximum notes, long Miami releases, short club patches, high-resonance Acid sweeps, Amapiano/Donk attack/release controls, Techno delay tails, all glide curves and high-root scale kits. None of these checks was run here.
