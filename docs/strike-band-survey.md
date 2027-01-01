# Strike references and editing

[Aggregate measurements](strike-band-survey.csv) cover 1,705 files in 47 groups
from BOOM BAP, TRAP, Afrobeat, Reggaeton, Brazilian Phonk and HIP HOP on the local
sample drive. No audio is bundled. The first 48 eligible WAVs per group were
retained, with at least six observations needed to report a group. Path labels
are heuristic. Hats can include both open and closed strikes. No deduplication
or individual listening was performed.

The analysis uses channel one, rates of at least 22,050 Hz, durations between
45 and 1,600 ms, peak above 0.02 and below 2. Alignment starts at 3% of peak.
Non-overlapping 10 ms rectangular FFT windows give approximate energy below
400 Hz and from 4 kHz up. The final window is zero padded. Shares use the first
five windows. T90 indicates the midpoint of the window containing the 90th
percentile of cumulative energy. Columns report medians unless marked p25 or
p75. Weak bands and short windows are sensitive to spectral leakage.

Boom Bap snare low-band share was 42.1% versus 7.1% for Trap. Tom high-band
T90 was 85 ms versus 185 ms in the low band in Boom Bap. HYB uses these
directions to rebalance shell and wire and shorten tom noise independently.
Trap and Brazilian Phonk serve as proxies for Hoodtrap/Drill and Baile.
These are input statistics, not measured output targets. Other changes to
coupling, strike response and modulation are design choices.

Random HYB rolls use held pads as context. Reproducing a partial roll requires
the held patches as well as the seed. Explicit seed entry bypasses this context.

In Slicer, wheel over a marker in the top 22 dp to move it one frame per event.
Elsewhere the wheel zooms. During a drag, moving vertically between 16 and 60 dp
from the grab point progressively reduces horizontal motion to one eighth. Snapping still
applies to dragging. Wide views show a solid RMS core inside lighter peaks.
Close views retain the sample trace.

## Dynamics and transient refinement

[Strike dynamics](strike-dynamics.csv) contains 2,244 retained WAV observations
in 45 groups from the same six banks. This second selection overlaps the first.
It uses the same first-channel, duration, level and alignment rules, up to 80
observations per group. Matching hashes of aligned samples were skipped across
banks. Values beyond 1.5 interquartile ranges on either crest or T90 were
removed within each group. Groups with fewer than eight remaining files were
omitted. Early energy is the percentage in the first 20 ms. Dominant frequency
uses the strongest 35–14,000 Hz bin in a Hann-windowed attack up to 80 ms.

Crest uses the file peak and the RMS of the first 120 ms with zero padding.
The expressive float render uses selected medians and proxy families for
a limited density adjustment before limiting (−0.85 to +0.60 dB). Bongo uses
Trap, conga uses Afrobeat and shekere uses Afrobeat shaker as a proxy.
This measure is not integrated loudness. No output comparison was performed.

Partial live rolls borrow at most six velocity units from held recipes, giving
matching drum voices three times the weight. Hard 127, explicit seeds, chip
and vintage kits bypass this borrowing. Stored recipes keep the resolved value.

In the spectral view, PEAK estimates the strongest frequency near the selected
source start on a semitone grid from 40 Hz to 10.24 kHz. It sums channel
powers over up to 4,096 frames. It does not infer a musical key. Automatic
cuts refine 5 ms peaks using shorter energy windows without snapping to a grid.

## Attack windows and playing controls

[Window medians](strike-windows.csv) cover 1,725 observations in 45 groups.
The same six banks and filename heuristics were used with a cap of 50
aligned first-channel samples per group and a minimum of ten. Identical
aligned sample hashes were skipped across banks. The surveys overlap.
E5 through E250 are cumulative percentages of total energy at those times
in milliseconds. The spectral peaks use Hann windows at 0–40 and 30–100 ms,
from 40 Hz to 12 kHz. A body peak requires 70 ms of available signal and
at least 0.1% of the initial peak power. A value of −1 means fewer than six
usable body peaks. Flatness is the geometric to arithmetic power ratio in
the initial window, as a percentage. A spectral peak need not be the fundamental.

HYB uses the observed kick and tom peak ratios to adjust sweep depth by at
most 7.2% for Boom Bap, Hoodtrap, Drill and Baile. Final tuning stays fixed.
The open bongo has a slightly stronger initial contact. Other variations of
pitch envelopes and material are design choices, not direct measurements.

Double-tap or double-click a knob to recall the pad's A/B reference when
available. Slider labels highlight deviations. The 808 glide knob uses a
quadratic curve over 0–300 ms, so the midpoint gives 75 ms. MIDI follows
the same mapping. Manual seeds bypass the live twelve-roll genre history.
Partial rolls can separate similar newly generated patches from held
strikes without changing the note, mute group or random draw order.

## Duration families

[strike-families.csv](strike-families.csv) summarizes 1,678 external one-shots from six local banks in G:\SAMPLES. The survey considered up to 220 per voice with duplicate filtering, using the first channel and a 3% peak onset threshold. For each of nine voices, strikes sorted by time to 90% cumulative energy were split into three nearly equal groups. Short, middle and long are relative to that voice. They do not identify materials or vintage machines.

Rows give counts and medians for T90 in milliseconds, energy percentage in the first 20 ms, spectral power percentage above 4 kHz in a Hann-windowed first 50 ms, and peak level relative to initial RMS in dB (up to 50 ms). These statistics guide HYB decay and contact variation. They describe the source files, not measured synthesizer output.

## Contact and sustained energy

From six local G:/SAMPLES folders (BOOM BAP, HIP HOP, TRAP, Afrobeat,
Reggaeton and Brazilian Phonk), the survey retained at most 24 WAV files
per label and folder. Labels come from filename tokens, not manual listening.
Loop, BPM, fill and roll names were excluded. First-channel duplicate audio
was removed. The selection used 40 ms to 4 s sources, peak at least 0.01,
and at least 30 ms remaining after the first 3% peak crossing.

| Filename group | Count | T90 ms | First difference T90 ms | Initial 20 ms energy % |
|---|---:|---:|---:|---:|
| Closed / CH / CHH | 99 | 48.42 | 39.86 | 58.71 |
| Open / OH / OHH | 123 | 203.99 | 204.83 | 14.69 |
| Ride | 92 | 206.88 | 179.58 | 26.67 |
| Crash | 118 | 393.59 | 387.89 | 5.57 |
| Tom | 122 | 138.45 | 49.88 | 22.41 |
| Kick | 144 | 96.00 | 49.88 | 24.82 |
| Snare | 144 | 59.09 | 62.79 | 44.00 |

Values are group medians. First differences emphasize fast changes and
depend on sample rate. They are a proxy for brightness duration. The
shorter relative duration on closed hats and rides motivates damping the
upper three HYB plate modes, leaving the open hat unchanged and applying
very little damping to crashes. Tom contact decays faster than the body.
Coefficients are design choices. No rendered output or timing was measured.

## Attack and body spectra

[Contact bands](contact-bands.csv) summarizes 1,768 WAV observations in 12
filename groups under G:/SAMPLES. These may overlap earlier surveys. Up to
18 per group per top-level bank were used, excluding underscore folders,
quarantaine, and names containing loop, BPM, fill or roll. First-channel
duplicates were removed. Rates were at least 22.05 kHz. The read was capped
at 384,001 frames. Files over four seconds in the read window were excluded.

After aligning to 3% peak, windows cover 0-40 and 40-80 ms. Both must be
present and the latter must contain at least 0.001% of the total energy.
Percentages are independent medians of Hann-windowed FFT power within
0-300 Hz, 300-3000 Hz and 3000-24000 Hz relative to full-spectrum power.
They need not sum to 100. T90 measures cumulative energy in milliseconds.
Filename groups may contain processed or mislabelled sounds. These are
reference observations, not measurements of rendered kits.

The conga group gains low-band share after impact, while bongo stays
midrange-heavy. LAT shifts cavity balance accordingly. Tom energy is
mostly low after impact, motivating shorter FM noise and faster upper ADD
partial decay on non-tonal toms. The marimba and kalimba groups have few
observations, so MLT only adjusts damping and resonator balance slightly.

## Genre-specific contact

[Genre contact](genre-contact.csv) contains 1,839 observations across seven
local folders. The selection follows the contact and sustained energy survey
above with up to 50 files per filename group per bank. Groups with fewer
than eight observations were omitted. Earlier surveys may contain the same
files. Counts refer to this table only. Difference T90 is measured on the
first difference of the original-rate signal. No sample audio is bundled.

HYB uses the existing reference-family mapping. For example, BOOM, JAZZ and
SOUL share the Boom Bap reference. BAILE uses Brazilian Phonk and PHONK uses
Memphis. The tables are proxies when a dedicated genre bank is missing.
The extra decay correction is bounded between -5.5% and +6%, or +2.5% at
most on kicks and snares. Attack variation is limited to 4.5 percentage
points in either direction. Missing groups and driven or clocked styles
receive no additional correction. These are tuning decisions, not measured
changes to the synthesized audio.

## Supplementary genre coverage

[Supplementary measurements](genre-supplement.csv) covers 491 observations
across 29 groups. Genre tokens came from local paths and instrument tokens
from filenames. Up to 80 unique first-channel WAVs per group were retained,
50 ms to 3 s long, excluding loop, BPM, fill and roll names. Medians use a
3% peak onset, T90, first 20 ms energy and the proportion of FFT power above
4 kHz in the first 40 ms with a Hann window. Counts overlap earlier surveys.

HYB blends matching kick, snare, tom, clap and ride groups into existing
references with weight n/(n+24). Generic hats and DnB are documented only.
UKG and industrial kicks have only five and eight observations respectively.
The names are provisional labels. Strongly driven profiles bypass this extra
adjustment. The data describe sources, not rendered output.

## Genre and attack survey

[Aggregated measurements](genre-band-decay.csv) cover 362 observations across 19 groups from the local G:/SAMPLES library. Genre and voice labels come from paths and may be inaccurate. Counts may overlap previous surveys. No source audio is bundled.

The survey used first-channel audio from WAV, AIFF and FLAC files of 0.1–2 seconds at 22.05 kHz or higher. It excluded common loop and fill names, deduplicated by hash, aligned at 3% of peak and required a usable second window. Groups contain 4–100 observations. Columns report median energy shares above 4 kHz in consecutive 40 ms Hann windows and the median first 10 ms energy share.

UKG snares (37) fell from 5.01% to 3.55% above 4 kHz. Jungle snares (84) rose from 17.77% to 29.73%. These trends guide modest HYB snare attack and wire duration adjustments. Eight Industrial kicks alone do not justify a genre-wide change. These measurements do not establish perceptual similarity.

## Attack and decay survey

The [median measurements](attack-decay-survey.csv) come from local G:/SAMPLES one-shots. The first pass measured 1,406 entries. The CH abbreviation returned an implausible 362 ms median T95 and little high-frequency energy. The excluded row is retained for transparency. A separate pass required an explicit closed hat or hi-hat label and no more than 10 ms of leading silence. Its 90 entries replace the ambiguous group. The resulting 16 groups contain 1,406 observations, not necessarily distinct across passes.

Files were selected in sorted path order, with up to 90 observations per group, using file and folder names. The survey accepted WAV, AIF, AIFF and FLAC at 22.05 kHz or above, 90 ms to 2.5 s long. It skipped names containing loop, BPM, fill, roll or break and deduplicated decoded first-channel data within each pass. The first sample above 3% of peak sets the time origin. Energy columns give cumulative squared amplitude as a percentage of total energy. T95 and T99 give the times to 95% and 99%. The spectral column measures the share above 4 kHz in a 30 ms Hann window.

Boom snares reached 77.34% energy at 30 ms and T95 at 63.41 ms. Boom kicks reached T95 at 74.50 ms. Bongo and conga medians were 36.90 and 86.82 ms. Explicit closed hats reached T95 at 45.38 ms and open hats at 206.25 ms. These observations informed relative damping and contact adjustments. They do not measure rendered output or specify oscillator time constants. Directory order, names and pack concentration can bias each group. No source recordings are included.

## Multiband distributions

[First survey](band-distributions.csv) reports independent quartiles for 2,431 observations across 30 labelled groups. The count repeats on each percentile row. Groups contain 6–90 items. The same file selection limits as the attack survey apply, with a 15 ms leading silence limit and explicit hat labels. A path match supplies each genre tag, with Brazil and Trap used as proxies for Baile and Hoodtrap. Only the eight snare groups with explicit profiles in HybridFamily alter the new wire response. Six Industrial kicks cannot establish a snare model.

T95 covers the full aligned file. Crest factor uses up to 120 ms. Complete 20 ms Hann windows use 4,096 FFT points. Low, mid and high are below 250 Hz, 250 Hz to below 4 kHz and 4 kHz upwards. Late percentages are the fraction of each band's energy after 40 ms within the measured windows. Independent medians need not sum to 100. The two 45–300 Hz maxima use the first and third windows. They are spectral peaks, not pitch estimates. Flatness averages the geometric-to-arithmetic power ratio of the first two windows. It is an indicator of spectral spread and cannot separate noise from tonal sources.

The HYB snare maps the shared shell and damping factors to a point between the lower and upper T95 quartiles. It bounds the change in wire decay to −5.5% through +4.5% and contact to ±4%, with reduced influence on driven styles. No new random draws or runtime sample dependency are introduced.

## Supplementary bank

[Separate survey](supplementary-bank.csv) covers 3,349 observations in 54 groups. Rows labelled desktop come from the supplied BOOMBAP collection. The other rows come from the external SAMPLES drive, excluding temporary and quarantine folders. This pass recognizes additional instrument labels and drum abbreviations. The same signal windows and percentile definitions apply. Deduplication is local to each pass. Do not add survey totals to estimate unique recordings.

The TR-808 snare interquartile range is 37.66–50.54 ms, compared with 58.50–111.55 ms for the TR-909. Styled VA snare decay jitter now spans ±4.5% and ±7.8% respectively. The additional BoomBap snare lower quartile contributes only to shorter contacts. The mallet response uses a small velocity and hardness adjustment for balafon, xylophone and vibraphone.

For twelve percussion families, a wider T95 interquartile range reduces the influence of the supplementary median. The shift is bounded before blending. Tamborim and doumbek were excluded because of unusually long or scattered durations. Industry labels were kept separate from Industrial, and the eight explicitly labelled Industrial kicks were insufficient to define a kit. Folder names and abbreviations can be ambiguous. No listening validation or device measurements are implied.

## Residual energy over time

[Decay windows](decay-windows.csv) cover 2,150 observations in 39 retained groups. Each group has three rows, for the 25th, 50th and 75th percentiles. The sample count repeats. This is a separate survey and can overlap earlier measurements.

The analysis sampled the local G:/SAMPLES library. The source labels came from explicit instrument tokens in filenames and genre or machine tokens in paths. It skipped temporary and quarantine trees and rejected names containing loop, BPM, fill, roll or break. Sorted candidates were shuffled with seed 404. At most 300 candidates per group were considered and 64 accepted. Groups below eight observations and ambiguous or inconsistent hat spellings were omitted. Inputs were first-channel WAV, AIF, AIFF or FLAC, 100 ms to 2 s, at least 22.05 kHz. The onset was the first sample over 3% of peak, within the first 12 ms. Deduplication used the aligned, peak-normalized recording rounded to five decimals.

The three energy columns give the elapsed time until 1%, 0.01% and 0.0001% of total squared amplitude remain. They are reverse energy integrals, not room reverberation times. File truncation and the noise floor can strongly affect the last two columns of time data. The final column gives the energy remaining at 80 ms. Two adjacent 25 ms windows are independently centered and Hann-weighted. Peak columns locate the strongest bin between 42 and 360 Hz. High columns measure the share above 4 kHz. Low band maxima are not fundamental estimates.

For snares the median time to 1% residual energy was 69.85 ms for Drill, 94.69 ms for BoomBap and 120.74 ms for Phonk. These measurements guide small changes to wire damping in six HYB profiles. UKG and Jungle retain earlier anchors. No new Industrial profile was inferred. The BoomBap kick band peak fell from 118.43 to 64.60 Hz. Longer sweeps now settle slightly earlier without changing the tuned note. The numbers describe source recordings only.
