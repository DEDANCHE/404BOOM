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
