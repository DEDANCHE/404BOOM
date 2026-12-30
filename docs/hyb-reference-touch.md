# HYB reference measurements for 1.0.3

The shared Android and Windows generator uses aggregate measurements from nine local sample banks under `G:\SAMPLES`. No source audio, sample paths or external dependencies are required at runtime.

## Selection

Each bank was scanned for WAV candidates in deterministic shuffled order (sorted paths, seed 404 per bank). Instrument labels came from the filename and immediate parent folder. This is a heuristic classification. Loop, vocal and tempo tags were excluded. Files had to be 35 ms to 2 s long, at least 22.05 kHz, and reach 0.02 peak on the first channel. Measurements start at 3% of peak. The duration limit for each class filters out likely mislabelled loops and unusually long hits.

Each cell shows median time to 90% cumulative energy in milliseconds / median power-weighted spectral centroid over the first 50 ms in Hz (number of observations). Groups below 10 were excluded. Each group contributes at most 48 observations. The 2,430 observations may include duplicates across banks. Senegalese Dub did not reach the minimum. The initial desktop BOOMBAP survey is excluded from this table.

| Bank | Kick | Snare | Closed hat | Open hat | Tom | Clap | Cymbal |
|---|---|---|---|---|---|---|---|
| BOOM BAP | 105/132 (48) | 45/1256 (48) | 47/6497 (48) | 181/6431 (48) | 126/370 (48) | 62/2361 (48) | 197/6332 (46) |
| TRAP | 109/134 (48) | 54/2859 (48) | 26/9229 (48) | 179/7986 (48) | 118/372 (48) | 53/2925 (48) | 255/6433 (48) |
| Brazilian Phonk | 159/155 (48) | 45/2740 (48) | 25/7814 (48) | 204/7089 (48) | 118/307 (48) | 62/2661 (48) | 308/7938 (48) |
| MEMPHIS | 86/140 (48) | 47/1797 (48) | 39/7808 (48) | 223/6798 (48) | 121/283 (48) | 52/2754 (48) | 285/7433 (48) |
| Afrobeat | 61/122 (48) | 31/1591 (48) | 32/7511 (48) | 208/7120 (14) | 122/282 (19) | 46/2481 (20) | — |
| HIP HOP | 102/158 (48) | 52/1752 (48) | 33/8164 (48) | 197/8735 (38) | 112/313 (35) | 62/2870 (48) | 212/5929 (48) |
| 90´s Dancehall | 68/129 (48) | 44/1569 (48) | 23/7956 (48) | — | 92/237 (10) | 41/2312 (26) | — |
| Reggaeton | 97/369 (48) | 51/1337 (48) | 32/8081 (48) | 113/10220 (11) | — | 49/2760 (29) | 194/6977 (22) |
| AKAI MPC / Samples From Mars – Classic Drum Machines | — | — | 31/7648 (48) | — | 114/241 (48) | 56/1932 (48) | 356/6131 (48) |
| T90 upper bound (ms) | 310 | 240 | 115 | 500 | 340 | 220 | 750 |

## How to interpret the profiles

### Early brightness and sustain

An additional pass sampled 32 files per row (576 observations, potentially overlapping previous passes). The two HF columns are median percentages of spectral power above 4 kHz in Hann-windowed segments. The last column is median energy in milliseconds 50–100 as a percentage of the whole hit. The three folders were BOOM BAP, TRAP and AKAI MPC Classic Drum Machines. Rounded zeros denote very little measured energy.

| Bank and hit | HF 0–10 ms | HF 10–50 ms | Energy 50–100 ms |
|---|---:|---:|---:|
| Boom clap | 8 | 15 | 25 |
| Boom closed hat | 83 | 80 | 8 |
| Boom kick | 0 | 0 | 28 |
| Boom open hat | 70 | 78 | 26 |
| Boom cymbal | 78 | 76 | 16 |
| Boom snare | 4 | 14 | 8 |
| Boom tom | 4 | 0 | 15 |
| Trap clap | 17 | 19 | 14 |
| Trap closed hat | 99 | 99 | 1 |
| Trap kick | 0 | 0 | 29 |
| Trap open hat | 100 | 100 | 23 |
| Trap cymbal | 77 | 85 | 24 |
| Trap snare | 23 | 26 | 11 |
| Trap tom | 1 | 0 | 20 |
| Machine clap | 6 | 7 | 14 |
| Machine closed hat | 84 | 90 | 2 |
| Machine cymbal | 74 | 85 | 17 |
| Machine tom | 1 | 0 | 21 |

The Boom snare starts with less high-frequency energy than its following wire burst. This informed a short rise of the filtered wire component, with the head signal driving a smoothed pressure envelope. Tom sustain and pedal contact remain articulation-dependent. No new audio files are distributed.

### Instrument mapping

The [peak-relative RMS survey](strike-peak-rms.csv) records 946 observations across the same groups, with possible overlap between surveys. RMS covers up to 80 ms after the 3% peak onset, relative to the whole-file peak. Rise time measures the first crossing of 80% of that peak. Both columns report group medians. These differences informed bounded attenuation for selected HYB voices. The sources did not provide reliable velocity-layer labels, so the 32, 64, 96 and 127 velocity curves require subsequent rendered comparison.

The [resonance survey](strike-resonances.csv) uses the same bank groups as the envelope survey. The 946 observations can overlap previous passes. Dominant frequency is the largest FFT peak above 35 Hz in the first 50 ms, with a Hann window. A spectral peak need not be the fundamental. Crest compares the whole-file peak with RMS in the first 100 ms after onset. Late centroid is the power centroid at 25–100 ms relative to 0–50 ms, excluding frequencies below 35 Hz. All columns are group medians. These references constrain HYB hat noise-band shifts to ±3.2% and reduce the variation of sharp contacts. Oscillator tuning is unchanged. The source statistics do not measure rendered kit quality.

The [second survey](strike-envelopes.csv) records 946 observations across 30 groups. It can overlap the first survey. Sources include BOOM BAP, TRAP, Brazilian Phonk, AKAI MPC Classic Drum Machines and a percussion pool drawn from AfroLATIN, Afrobeat, Splice, Tropicool, Reggaeton, Touch, Dancehall and AKAI Soulful directories where matching instruments were available. The ride label pools cymbals and crashes. Mallets include struck and plucked bars. Filenames are approximate labels.

This pass takes up to 32 files per group (45–1600 ms, minimum peak 0.02, first channel, onset at 3% peak). E5 through E50 are cumulative percentages of total energy. Tail times indicate when residual energy reaches −20, −40 or −60 dB relative to total energy. The last four columns give spectral energy shares for the first 50 ms. Independent rounded medians need not sum to 100%. Tail times depend on the source file trim and noise floor.

Boom Bap, Baile and Rage blend 25% of the corresponding E10 medians into their earlier attack anchors. VA, FM and ADD share gesture adjustments based on machine hits. The acoustic engines share material adjustments. Wooden MLT bars receive a small contact and damping correction. CHIP correlates paired hat duration without importing external oscillator shapes. These are bounded design choices, not direct reproductions of the recordings.

These banks are proxies for related timbres. They do not establish an acoustic match for each genre.

- NY Boom Bap, Jazz Hop and Neo Soul use BOOM BAP.
- Drill, Hoodtrap/Jersey and Pluggnb/Rage use TRAP.
- Baile Funk uses Brazilian Phonk. Trap/Phonk and SP-1200 Grime use MEMPHIS.
- Amapiano/Shatta uses Afrobeat and keeps its existing cymbal tuning. Bass logs bypass the adjustment.
- Shatta/Bouyon uses Dancehall with Reggaeton for open hats and cymbals.
- IDM, Detroit, Industrial and Dub Techno use Classic Drum Machines for closed hats, toms, claps and cymbals, and TRAP for the other measured voices.
- Dusty Lo-Fi, UK Garage, Jungle and Big Beat use HIP HOP.

`HybridVoicing.referenceTouch` works on new expressive kits before the final family adjustments. It compares each instrument with the midpoint of the Boom Bap and Trap medians. Time changes are capped at −7% to +5.5%, with no positive extension for kicks or snares. Tone scaling is limited to 0.91–1.075. These bounds describe this stage only. The optional variation uses the patch seed, slot and profile ID. It leaves the kit random stream alone. Boom Bap snare noise mix is reduced by 7% at this stage.

The measurements describe the source files. Rendered loudness, peak levels, CPU consumption and perceptual results have not been verified.
