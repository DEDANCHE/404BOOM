# LAT engine deep review and source fixes — 2026-11-16

## Scope and verification

Reviewed ten HandPercBody models, six articulations, ten named genres plus ANY, all sixteen pad slots and each genre's eight variation recipes. Reviewed patch bounds, LAT tweak/mutation routing and the relevant shared post-chain, tail and worker contracts. Oboe/native playback, USB and export implementations were excluded. Pending FM/MDL/ADD/CHP/SFX/BNT work and the ENG1/ENG2 menu labels were preserved.

No APK, compilation, tests, render probes, listening checks, device actions or benchmarks were performed, as requested. Verification consists of source inspection, comparison against the pre-edit AFR receiver source, and Git whitespace checking. Sound, spectra, levels, timing and device behavior remain unverified. Work remains local on synthesis/sfx-bnt-engine-fixes; nothing was committed or pushed.

## AFR isolation

HandPercSynth.render now uses LatVoiceRenderer with LAT-specific support in LatRenderSupport. The existing renderAfrican entry point and configured receiver remain unchanged. A source comparison confirmed that the AFR entry/configured-render block is identical to the snapshot. HandPercPatch.validated and its bounds are unchanged, so this pass does not alter AFR's validation behavior either.

This separation is intentional: LAT's gestures, body profiles, source routing and tails differ from the previously refined AFR/Djembe path. A later shared abstraction must preserve those contracts. No serialized fields, enum identities or storage schemas changed.

## Findings and applied changes

1. **High modes were forced onto one frequency.** The renderer attenuated modes between 19.5 and 22 kHz but simultaneously clamped their oscillator frequency to 19.5 kHz. Several distinct modes could therefore pile up at that frequency. LAT now advances each mode at its actual instantaneous frequency and applies the existing output-band taper separately. Muted phases keep advancing until the mode is exhausted, including through bend-related returns. This corrects the clamp artifact; it is not a promise of alias-free nonlinear synthesis.
2. **SQUEEZE_BEND was not a separate gesture.** Outside the existing cuica body behavior, SQUEEZE and OPEN had the same pitch and decay code. SQUEEZE now follows a rise/fall pressure arch, while ordinary strokes retain their decaying pitch offset. Cuica's established blended whoop is retained for its squeeze gesture, and cuica OPEN uses a drop. Signed squeeze and zero depth are honored.
3. **Conga and bongo were identical models at equal patch settings.** Both used the same ratios, weights, damping and cavity Q. Bongo now has a distinct upper-mode excitation profile, tighter upper-mode damping and a different cavity Q. Its shared membrane ratios remain. This is a synthetic profile distinction, not a measured or authenticated bongo model.
4. **Some bodies bypassed articulation weighting.** Geometry-specific branches for wood, bell, surdo and shaker did not receive the common SLAP boost/MUFFLED attenuation applied in the default branch. The spectral articulation factors now apply after body weighting for every body. Existing articulation decay multipliers, heel/toe timing and contact layers remain.
5. **Some cavity controls had no output route.** Campana calculated a cavity signal and discarded it; LAT shaker did the same. Their body mixes now include bounded existing-cavity contributions. A zero cavity mix skips that filter. Derived shell reflections now scale from zero with cavity mix instead of retaining a fixed minimum wet amount. The LAT tweak branch preserves the validator's full 0..1 cavity range instead of raising zero to 0.05 or lowering values above 0.92 on unrelated edits. These corrections deliberately alter some body/space balances.
6. **Bell PM depth was implicit, and its ratio changed during bends.** The old depth constant was applied directly in phase cycles. As a timbre refinement, LAT now defines that constant in radians and converts it explicitly to cycles. Separately, the modulator now follows the bent carrier at its 1.4815 ratio. The depth convention change deliberately reduces the former very deep modulation and needs listening validation; the old cycle-based depth was not itself proof of a runtime failure.
7. **The scrape never ended as a stroke.** Its arch had a minimum floor and kept scheduling teeth throughout the full decay tail. A scrape now has a finite raised-arch gesture ending at the configured effective stroke duration. New grains stop then; the grain and resonant-filter state can drain. The quiet low modal component remains independent. Regular scrape teeth and stochastic shaker collisions remain different exciters.
8. **Bead timing used random work every internal sample.** Stochastic timing now draws its next interval at each collision instead of jittering every sample's accumulator increment. Noise, modal starting phases and bead events use separate seeded streams. Density still controls collision rate and scrape speed. Exhausted noise and jingle sources skip unnecessary random/oscillator work. These changes alter seeded sounds and collision character; determinism is local to each patch/render.
9. **Pandeiro was incomplete in the generated kit.** The preset named Pandeiro Slap still selected BONGO even though PANDEIRO_FRAME existed. It now uses the frame/jingle model. Heel-toe on that model re-excites jingles along with the low membrane modes. Short membrane settings reserve enough tail for the independent jingle decay. The Afro-Peruvian muted cajon slot is now named Cajon Mute instead of Tumba Open.
10. **Long and auxiliary tails were truncated.** Replaced the 2.8-second ceiling with the established percussion tail helper, using effective articulation decay, cavity decay, jingle decay, heel/toe timing and room-return allowance. It stops after a peak-relative quiet window, protects potentially returning bent modes and applies a smooth fade at its sixteen-second ceiling. Maximum legal LAT decay produces a buffer of roughly thirteen seconds; this is an allocation bound, not a promised output duration or noise-floor measurement.
11. **Nonlinear voices always ran at 2x.** Cuica's waveshaping, campana's PM layer and strongly driven wavefold patches now use 4x internal processing; the other voices retain 2x. Grain smoothing and the attack ramp preserve their physical duration across those rates. The existing anti-alias path and pre-decimation drive/limiting remain. Higher rates can cost more CPU and do not eliminate every nonlinear sideband.
12. **Expensive control/setup work remained in the inner loop.** Pitch uses an immutable interpolated ratio table instead of per-sample pow. Cuica formant coefficients update at 1.5 kHz only when cutoff changes by more than 4 Hz, and the formant tracks the instantaneous gesture pitch. Cavity, shaker/toe, cajon-wire, friction and room processors are created only when relevant. Room indices use bounded wrapping instead of repeated modulo. Dead modes and jingle oscillators can be skipped after the final possible re-excitation.
13. **Generation moved notes off scale.** Root input was clamped as a MIDI number, register frequencies were clipped to arbitrary Hz boundaries, and tonal carriers were detuned by up to seven percent after scale selection. Generation now preserves the root pitch class, constructs an unclipped note pool, and chooses actual scale notes inside the requested instrument register. Tonal recipe multipliers are resolved back to the scale. The high bell register is constrained above the low register. Noise/shaker carrier color remains freely varied. Cavity frequencies remain independent physical color parameters; bends, modal ratios, explicit pitch tweaks and mutation need not stay on scale.
14. **Direct kit generation rendered inline.** All patches and seeds are now constructed before rendering. Four or more active pads use the existing bounded caller-plus-one-helper worker; small and metadata-only requests stay sequential. Output order, active-pad selection and shaker choke groups are preserved. The UI may already render metadata in KitShaper, so not every UI action gains another parallelism benefit.
15. **Cancellation missed worker interruption and completion.** LAT checks both the caller callback and thread interruption at entry, periodic output-frame boundaries, after trim and during generation/dispatch, without clearing interruption. Zero velocity/level returns short silence after checking cancellation. The legacy AFR behavior is not switched to this receiver.

## Ten body models

| Body | Review outcome |
| --- | --- |
| Conga | Existing membrane ratios and cavity body retained; articulation weighting, scale selection and finite tail behavior corrected. |
| Bongo | Distinct tighter modal/cavity profile instead of an exact conga duplicate. |
| Timbale | Existing inharmonic shell and short ping retained; modes keep actual frequency and SLAP/MUFFLED behavior remains audible. |
| Surdo/Tambora | Bass-heavy profile retained; full articulation weighting, tuned nominal carriers and bass-protected post-processing. |
| Cuica | Distinct squeeze/drop gestures, coherent moving formant, signed pitch and 4x nonlinear processing. |
| Cajon | Existing wood-panel modes and slap wires retained; heel/toe re-excitation and accurate muted-slot labeling. |
| Clave/Wood | Wide bar ratios retained; no high-mode pileup, full articulation weighting and scale-note register selection. |
| Campana/Agogo | Actual cavity route, ratio-preserving PM, explicit phase units, scale-note selection and 4x processing. |
| Shaker/Guiro | Independent event/noise streams, finite scrapes, actual cavity route and efficient filter drain. |
| Pandeiro frame | Frame plus jingles retained; correct generated slap model, toe re-excitation and independent jingle tail allowance. |

## Six articulations

| Articulation | Behavior |
| --- | --- |
| OPEN | Full body decay with the configured decaying pitch offset. |
| SLAP | Shorter decay, brighter upper excitation and existing contact/wire/ping components. |
| MUFFLED | Shorter decay and consistent upper-mode attenuation across body profiles. |
| HEEL_TOE | Heel contact followed by a timed toe burst and low-mode re-excitation; frame jingles also retrigger where present. |
| SQUEEZE_BEND | Explicit rise/fall pressure gesture; cuica keeps its blended whoop character. |
| SCRAPE | Finite stroke arch with repeated teeth and a draining resonant tail. |

beadDensity specifically colors shaker/scrape and pandeiro behavior. It is not reinterpreted as an unrelated effect on every body. Models and preset names are style-inspired synthetic approximations, not claims of exact acoustic replication.

## Sixteen pad slots and genre variations

| Pad | Role | Review result |
| --- | --- | --- |
| 01 | Surdo, tambora, cajon bass, alfaia or tumba bass | Actual scale carrier and full bass-body tail. |
| 02 | Tumba/alegre low or muted cajon | Correct body label, articulation and cavity routing. |
| 03 | Conga/cajon slap | Spectral slap behavior and wire/contact profile retained. |
| 04 | Bongo pop/tamborim-style crack | Now uses a bongo profile distinct from conga. |
| 05 | Maraca chick | Short muffled shaker, independent event stream; choke group retained. |
| 06 | Ganza/cabasa hit | Density/rattle behavior retained; choke group retained. |
| 07 | Guiro/guira scrape | Finite scrape gesture and filter drain; choke group retained. |
| 08 | Timbale rim | Actual high modes and full articulation response. |
| 09–16 | Eight genre-specific ensemble voices | Every recipe inspected; body selection, tuning and shared voice fixes apply as detailed below. |

- **Salsa/Timba:** Clave Son, Campana Mambo, Bongo Bell, Timbale Cascara, Quinto Open/Slap, Bongo Martillo and Timbale Abanico.
- **Samba/Baile:** Cuica Whoop/Low, Agogo Low/High, Repinique Rim, Caixa Snare, corrected Pandeiro Slap and Surdo Corte.
- **Cumbia/Merengue:** Tambora Madera, Guacharaca, Alegre Quemao, Llamador, Cumbia Cowbell, Jamblock Hi, Maracon Shake and Bongo Hembra.
- **Afro-Peruvian:** Cajon HeelToe, Cajita Clack, Quijada Rattle, Clave Peruana, Campana Landó, Conga Festejo, Bongo Macho and Cajon Corner.
- **Maracatu:** Alfaia Repique, Gongue Low/High, Tarol Snare, Mineiro Shake, Cuica Nação and Atabaque Open/Slap.
- **Bossa/Reggaeton:** Clave Madera, Pandeiro Thumb, Quinto Open, Cuica Bossa, Agogo Bossa/Campana Dembow, Bongo Lo Open, Heel-Toe Conga and Timbale Snap.

## Release limits and further upgrades

No new lo-fi filter or degradation stage was added. Fresh kits remain CLEAN_16BIT; explicitly saved vintage settings remain honored. Existing patches and regenerated seeded kits can sound different because excitation, body selection, pitch, PM units, scale fitting, cavity routing and tails were corrected.

Before release, listen and compare every body/articulation combination, cavity zero/endpoints, cuica signed gestures, pandeiro jingles/toe strikes, short/long scrapes, high wood modes, bell bends, velocity response and generation time on the phone. Check repeatability, partial-pad selection and cancellation. None of those checks ran. Longer audible decays and 4x nonlinear voices may cost more CPU despite reduced control/random/allocation work; no measured speedup is claimed.

Possible future upgrades include measured body/strike spectra, more physical stochastic collision dynamics, gesture-specific friction excitation beyond the current modal waveshaper, and a shared receiver abstraction with explicit AFR/LAT contracts. Those need measured/listening validation and were not substituted silently into this source-only pass.
