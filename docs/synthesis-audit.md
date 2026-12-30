# Synthesis audit — Android and Windows

## Scope and evidence

Static inspection of the shared DSP sources and engine registry. The 17 registered tabs include five instrument banks that select existing synthesis engines. The local G:\SAMPLES spectral survey covers 946 observations across 30 instrument groups. See [band energy](strike-band-energy.csv), [envelopes](strike-envelopes.csv), [resonances](strike-resonances.csv) and [peak-relative RMS](strike-peak-rms.csv). The new band survey uses a Hann window in the first 50 ms after onset, with rounded medians of selected spectral energy fractions. The 1–8 kHz band is omitted. Observations may overlap earlier surveys.

| Tab | Static review focus | Result |
|---|---|---|
| VA | Patch limits, voice renderer and machine references | Shared finite-output protection and oscillator lookup improvement |
| 808 | Patch limits, bass envelope and post-chain | Shared finite-output protection and oscillator lookup improvement |
| FM | Patch limits, FM reference voicing and envelope tails | Shared post-chain protection and prior clap-tail optimization |
| HYB | Patch limits, families, sideband limiting and noise | Additional bounded spectral voicing for Boom Bap, Trap and Brazilian Phonk |
| CHP | Patch validation, register-specific rendering | Existing machine-specific rendering retained |
| ADD | Patch limits, partial decay and material reference | Modest high-partial damping for non-tonal toms |
| PRC | Membrane patch validation, contact and room decay | Shared acoustic color correction and post-chain protection |
| LAT | Hand percussion models, contact and material calibration | Shared acoustic color correction and post-chain protection |
| AFR | African patch validation and modal renderer | Shared acoustic color correction and post-chain protection |
| ASI | Asian patch validation and modal renderer | Shared acoustic color correction and post-chain protection |
| MLT | Mallet patch validation and specialized renderers | Shared post-chain protection applies to renderers using it |
| OLD | Vintage patch validation and original-machine rendering | Factory model and patch definitions retained |
| BD, SN, CB, HH, HC | Instrument selection and delegated generation | Changes inherited from the source engines when selected |

The common post-chain now sanitizes intermediate non-finite values before DC history and at the output boundary. Fast normalized sine lookup skips wrapping for already normalized phases. Reference-derived changes act in patch space and keep frequency and envelope validation.

## Branch inventory and review limits

Both app and desktopApp depend on core/audio-dsp. The [source inventory](synthesis-branches.csv) covers all 181 Kotlin files under that module's src/main, including support code. It counts syntax nodes, not executed paths or distinct sounds. The shared renderer is the scope. Platform playback drivers, native code and binary OLD data are outside the inventory.

The static pass used tree-sitter 0.27.0 and tree-sitter-kotlin 1.2.0. In parser input only, contextual names dynamic, out and open?. were disambiguated and leading decimal points were prefixed with zero. No source was compiled. Counts include 1,087 when expressions with 6,493 arms (906 else), 5,119 if expressions, 1,383 AND, 1,081 OR, 473 Elvis operators and 450 loops. A loop count does not establish termination.

The scan compared repeated case labels and chained conditions, identical if outcomes and selected binary expressions with identical operands. It compared simple qualified enum cases to local declarations in 559 switches. Of these, 158 name every value and 401 rely on a fallback. Imported unqualified names, compound guards and type inference are outside this enum comparison. The scan found a redundant shaker decision in ModalKitGenerator. It now draws the same random value once. Seven single-value fallbacks now explicitly name the remaining case in VA, HYB, PRC and modal code. This preserves current choices while making future enum extensions visible to the compiler.

| Route | Focus of manual inspection |
|---|---|
| VA | 606 direct circuit, 808 and 909 style versus fixed kit, SDS V sweep, envelope and noise, silent attack prefix |
| 808 | Separate note and glide origin, glide curves, click selection and velocity floor |
| FM | Legacy session versus refined master, algorithm routing, carrier guards and 48/96 kHz prefix length |
| HYB | Body, transient, texture and filter selectors, velocity response, zero-level prefix length |
| CHP | Generic waveform and register dispatch, NES expansions, AY, HuC, both SID paths, SAA, Paula, DMG, PSG and POKEY |
| ADD | Partial tables, material weighting, high mode damping and noise selection |
| PRC, LAT | Membrane roles, Roto fallback, contact, oversampling and held noise updates |
| AFR, ASI | Delegation to membrane and modal paths, secondary bell strike, resonator selection and room mix |
| MLT | Direct and HD attacks, single and phrase dispatch, bowed path, dedicated instrument renderers |
| OLD | Twelve synth bank selectors, level and velocity handling. Factory data unchanged |
| BD, SN, CB, HH, HC | Source filters, duplicate reserve, closed/open/pedal allocation and choke assignment |

ORIGINAL mallet attacks now use the same direct 48 kHz rate as their playback and contour processing. HD attacks keep the 96 kHz master before conversion. VA and FM attack previews respect silent velocity or level. HYB silence now respects the requested prefix length.

## Machine calibration

The [additional genre survey](genre-evolution.csv) uses the same two windows and T90 method described below on 878 observations in 32 groups from Afrobeat, 90s Dancehall, Reggaeton, Memphis and Hip Hop. These counts are observations, not unique recordings. HYB uses the measured snare centroid ratios to shift a small amount of noise energy later in the stroke. The extension is capped at 5% and the initial noise level is reduced. The Dancehall snare takes priority over Reggaeton in the shared Shatta profile. These proxy groups cannot establish individual acoustic accuracy for every named genre.

The PCM16 playback converter uses blocks of eight samples on ARM64 NEON and x64 SSE2, followed by scalar conversion of any remainder. The stereo Windows PCM16 and Android PCM16 paths use the same conversion. Float playback bypasses it. Both vector paths mask non-finite values and clamp before conversion. These code changes have no measured performance claim.

The [strike evolution survey](strike-evolution.csv) revisits 946 observations across 30 groups in G:\SAMPLES. These can overlap the earlier envelope survey. The first channel was aligned at 3% of peak. The analysis used Hann windows at 0–20 ms and 30–60 ms, requiring at least 10 ms and a peak above 0.5% of the hit peak in each window. Spectral centroids, strongest bins and high-band fractions are group medians. A bin maximum is not a fundamental frequency estimate. T90 quartiles describe dispersion after length filtering. Selection by filename and duration favors isolated short sounds. Ride groups also include crashes and other cymbals.

Closed-hat centroid medians fell from 6,437 to 6,068 Hz in Boom Bap and from 8,741 to 8,244 Hz in Trap. The corresponding open hats went from 6,205 to 6,862 Hz and 7,909 to 8,035 Hz. This motivated stronger late damping of closed hats than open hats, including separate ADD partial slopes. Boom Bap tom T90 spans 65–192 ms between quartiles, compared with 39–76 ms for snares. These are source statistics, not measured output targets. The expressive contour keeps more tom resonance and shortens the snare tail. FM and HYB preview attacks share the contour stage with the master before color processing.

The [machine survey](machine-envelopes.csv) contains 277 observations in 32 groups from G:\SAMPLES\AKAI MPC, Classic Drum Machines. Groups use machine and instrument tokens in filenames. Identical decoded first channels were counted once. Files had to be between 15 ms and 5 s with peak at least 0.02 and at least five observations per group. Kicks and snares were excluded because some labels covered very long material. E25 is the energy percentage up to 25 ms from the first crossing of 3% peak. T50 through T99 give cumulative energy times in milliseconds. Values are rounded medians, potentially overlapping earlier surveys.

808 and 909 tom T95 medians were 89 and 156 ms. Closed hats measured 29 and 43 ms, open hats 87 and 128 ms. These inform small adjustments to expressive VA duration multipliers after style shaping. They are directional corrections relative to the circuit anchors in VaReference, not direct substitutions for envelope time constants. Existing length exceptions and fixed kits bypass them. No machine-specific curve was imposed on unrelated synthesis models.

Structural coverage does not prove correctness of every branch, parameter combination or register emulation. No executable render, listening comparison, parameter sweep, device benchmark, test or build was performed. The sample statistics describe source recordings only.
