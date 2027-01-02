# Calibration `[FX2]` & `[FX3]` sur banques externes CC0-1.0

Mesures acoustiques reproduites avec [`tools/audio/measure_fx2_fx3.py`](../tools/audio/measure_fx2_fx3.py) (FFT **65536 points**, sans troncature jusqu’à 1.2 s @ 48 kHz) sur **109 enregistrements CC0-1.0** (téléchargés uniquement en scratch hors dépôt depuis `lavenderdotpet/CC0-Public-Domain-Sounds` : `50-CC0-retro-synth-SFX`, `50-cc0-sci-fi-sfx`, `kenney_digitalaudio`, `kenney_interfacesounds`).

Aucun fichier audio n’est stocké dans le dépôt ni lu à la synthèse.

## Résultats médians mesurés (`docs/fx2-fx3-reference-medians.csv`)

### `[FX2]` Arcade 8-bit (`ArcadeSynth` — 62 sons)
| Groupe | n | dur (ms) | d20 (ms) | dom (Hz) | centroid (Hz) | crest (dB) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `blip` | 14 | 477.84 | 255.0 | 675.29 | 1068.28 | 13.04 |
| `coin` | 2 | 322.72 | 190.0 | 1029.79 | 1005.41 | 10.26 |
| `explosion` | 6 | 1013.44 | 290.0 | 358.89 | 738.11 | 20.29 |
| `game_over` | 5 | 432.85 | 310.0 | 175.05 | 415.06 | 9.99 |
| `hit` | 3 | 433.52 | 350.0 | 104.00 | 494.00 | 9.55 |
| `jump` | 5 | 347.35 | 190.0 | 875.24 | 883.98 | 13.68 |
| `one_up` | 5 | 628.56 | 140.0 | 286.38 | 369.26 | 12.50 |
| `power_up` | 12 | 515.23 | 170.0 | 1089.48 | 2458.06 | 12.50 |
| `score` | 4 | 402.61 | 270.0 | 2418.09 | 2315.62 | 12.37 |
| `warp` | 6 | 309.68 | 260.0 | 402.10 | 624.68 | 13.27 |

### `[FX3]` Glitch, Data & Modem (`GlitchSynth` — 47 sons)
| Groupe | n | dur (ms) | d20 (ms) | dom (Hz) | centroid (Hz) | crest (dB) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `crt` | 6 | 805.44 | 780.0 | 139.53 | 398.21 | 9.33 |
| `data` | 10 | 571.06 | 190.0 | 413.45 | 2369.59 | 16.19 |
| `error` | 8 | 178.73 | 110.0 | 205.81 | 1022.39 | 17.74 |
| `glitch` | 4 | 18.53 | 18.53 | 74.34 | 2709.54 | 12.21 |
| `radar` | 6 | 71.06 | 16.67 | 512.70 | 1716.58 | 21.57 |
| `servo` | 8 | 3888.51 | 3888.51 | 400.63 | 1170.61 | 13.77 |
| `static` | 5 | 947.58 | 450.0 | 188.96 | 217.51 | 10.63 |

## Application
- [`ArcadeCalibration.kt`](../core/audio-dsp/src/main/kotlin/com/dedanche/sp404companion/core/audio/ArcadeCalibration.kt) et [`GlitchCalibration.kt`](../core/audio-dsp/src/main/kotlin/com/dedanche/sp404companion/core/audio/GlitchCalibration.kt) tirent doucement `decayMs` (`45%`), `toneHz` (`55%`) et `drive` (`50%`) vers ces médianes lors de `generateKit(...)` tout en conservant la variété par pad et le format one-shot sec exploitable sur SP-404MK2 (ex. boucles `servo` ramenées à `440 ms`).
