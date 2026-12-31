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
