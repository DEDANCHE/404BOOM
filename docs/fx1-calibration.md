# [FX1] — Calibration SFX avec banques externes CC0-1.0

## Périmètre

Les 8 styles de `[FX1]` (`SfxSynth`, onglet `[PG4]`) sont calibrés dans `SfxCalibration.kt` à partir de **47 enregistrements externes CC0-1.0** issus de `Kenney Digital Audio`, `Kenney Sci-Fi Sounds`, `50-CC0-Retro-Synth-SFX` et `MMRetroArcadeSoundsPack` (miroir [`lavenderdotpet/CC0-Public-Domain-Sounds`](https://github.com/lavenderdotpet/CC0-Public-Domain-Sounds)). Aucun fichier audio n'est livré dans le dépôt Git.

## Médianes mesurées à 48 kHz

Extraites avec [tools/audio/measure_fx1.py](../tools/audio/measure_fx1.py) (NumPy + FFmpeg) et enregistrées dans [fx1-reference-medians.csv](fx1-reference-medians.csv) :

| Groupe CC0 | Fichiers | Durée | D20 | Sweep (`f_start → f_end`) | Centroïde | Bandes (`L / M / H`) | Crête | Cible `[FX1]` |
| --- | ---: | ---: | ---: | --- | ---: | --- | ---: | --- |
| `laser_beam` | 14 | `866 ms` | `285 ms` | `164 → 94 Hz` | `645 Hz` | `69 / 7 / 5 %` | `16.7 dB` | `LASER_BEAM` |
| `laser_rapid` | 20 | `332 ms` | `230 ms` | `1178 → 328 Hz` | `1094 Hz` | `27 / 45 / 12 %` | `15.5 dB` | `LASER_RAPID` |
| `zap_snap` | 6 | `1134 ms` | `820 ms` | `305 → 299 Hz` | `319 Hz` | `96 / 4 / 0.1 %` | `9.8 dB` | `ZAP_SNAP` |
| `zap_arc` | 3 | `805 ms` | `780 ms` | `199 → 141 Hz` | `391 Hz` | `93 / 1 / 5.7 %` | `9.3 dB` | `ZAP_ARC` |
| `alarm_siren` | 3 | `1040 ms` | `1040 ms` | `4008 ↔ 4992 Hz` | `5337 Hz` | `0 / 2 / 89 %` | `13.6 dB` | `ALARM_SIREN` |
| `siren_loop` | 1 | `391 ms` | `391 ms` | `246 → 258 Hz` | `306 Hz` | `93 / 6 / 0.7 %` | `2.74 dB` | `DUB_SIREN` |

## Adaptations retenues

- **`LASER_BEAM`** : `endFreqHz` ramené à `94 Hz`, `decayMs = 285 ms`, `toneHz = 3600 Hz`, crête dynamique préservée (`drive = 0.22`).
- **`LASER_RAPID`** : `1280 → 260 Hz` (`230 ms`, `toneHz = 4600 Hz`), aligné sur le profil `1178 → 328 Hz` des lasers rapides Kenney.
- **`ZAP_SNAP` / `ZAP_ARC`** : coupures ramenées à `2900 / 3400 Hz`, drive plus dense (`0.34 / 0.42`) pour une crête proche de `9.3–9.8 dB`.
- **`DUB_SIREN`** : saturation préampli chaude relevée (`drive = 0.44`) et coupure `2650 Hz` inspirées du profil dense `siren_loop` (`crest = 2.74 dB`).
- **`ALARM_SIREN`** : coupure ouverte à `6800 Hz` pour retrouver la brillance `alarm_siren` (`5337 Hz` de centroïde).
- **`POLICE_SIREN` / `AMBULANCE_SIREN`** : hauteurs classiques préservées (`580 → 1360 Hz` et `435 ↔ 580 Hz`), durées `1080 / 1120 ms` et coupures pavillon `4800 / 3400 Hz`.
