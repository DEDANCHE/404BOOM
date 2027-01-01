# [SK] — Calibration des quatre instruments secs

## Périmètre

Les 4 instruments secs de `[SK]` (`GUITAR` / `STRAT_CHOP`, `PIANO` / `PIANO_BANG`, `ORGAN` / `ORGAN_BUBBLE`, `NYABINGHI`) sont calibrés dans `ReggaeSkankCalibration.kt` à partir de **138 enregistrements externes CC0-1.0** (FreePats). La calibration ajuste uniquement les paramètres secs (courbe de décroissance par registre, coupure spectrale, brillance d'attaque, marge de crête / saturation douce et résonances de caisse/baffle), sans aucun effet (zéro écho, zéro réverbe, zéro modulation) et sans lecture de fichier audio pendant la synthèse.

## Corpus externe de 138 enregistrements (CC0-1.0)

| Source et licence | Groupe mesuré | Fichiers | Cible `[SK]` |
| --- | --- | ---: | --- |
| [FreePats Electric Guitar FSBS Clean](https://github.com/freepats/electric-guitar-FSBS-clean), CC0-1.0 | `guitar_loud` (micro chevalet Strat, octaves 3–5) | 18 | `STRAT_CHOP` (frappes franches) |
| [FreePats Electric Guitar FSBS Clean](https://github.com/freepats/electric-guitar-FSBS-clean), CC0-1.0 | `guitar_soft` (couche douce, octaves 3–5) | 8 | `STRAT_CHOP` (`SOFT`) |
| [FreePats Upright Piano KW](https://github.com/freepats/upright-piano-KW), CC0-1.0 | `piano_loud` (`vH`, octaves 3–5) | 14 | `PIANO_BANG` (frappes franches) |
| [FreePats Upright Piano KW](https://github.com/freepats/upright-piano-KW), CC0-1.0 | `piano_soft` (`vL`, octaves 3–5) | 12 | `PIANO_BANG` (`SOFT`) |
| [FreePats Electric Organ — Drawbar](https://freepats.zenvoid.org/Organ/electric-organ.html), CC0-1.0 | `organ_drawbar` | 16 | `ORGAN_BUBBLE` (`CHOP`/`BRIGHT`/`WIDE`) |
| [FreePats Electric Organ — Percussive](https://freepats.zenvoid.org/Organ/electric-organ.html), CC0-1.0 | `organ_perc` | 28 | `ORGAN_BUBBLE` (`SOFT`/`MUTED`) |
| [FreePats Spanish Classical Guitar](https://github.com/freepats/spanish-classical-guitar), CC0-1.0 | `nylon` (cordes nylon, octaves 2–5) | 42 | `NYABINGHI` |

Aucun enregistrement n'est livré avec le dépôt.

## Méthode de mesure

Les métriques synthétiques reproductibles produites par l'implémentation actuelle sont
publiées dans [sk-synthetic-metrics.md](sk-synthetic-metrics.md). Le tableau peut être
régénéré avec `tools/audio/RenderSkMetrics.java` et vérifié avec son option `--check`.

Les [médianes par groupe](sk-reference-medians.csv) ont été extraites à `48 kHz` mono avec [tools/audio/measure_sk.py](../tools/audio/measure_sk.py) (NumPy + FFmpeg) :

- **Début** : premier dépassement de `5 %` du pic absolu.
- **Enveloppe** : blocs RMS de `10 ms`, temps du pic (`peak_ms`), franchissement soutenu à `-10 dB` (`d10_ms`) et `-20 dB` (`d20_ms`, séparé en tiers grave / médium / aigu).
- **Spectre skank (`120 ms`, fenêtre de Hann, FFT 8 192 points)** : centroïde spectral (`centroid_hz`), répartition d'énergie `100–300 Hz` (`low_pct`), `300–1200 Hz` (`mid_pct`), `1200–3500 Hz` (`pres_pct`), `3500–8000 Hz` (`air_pct`).
- **Attaque & dynamique** : énergie HF (`> 2 kHz`) sur les `30 ms` initiaux (`hf_atk_pct`) et facteur de crête sur `150 ms` (`crest_db`).

```bash
python tools/audio/measure_sk.py dossier_banques_locales > docs/sk-reference-medians.csv
```

## Médianes mesurées et adaptations retenues

| Instrument | Centroïde 120 ms | Bandes dominantes | HF attaque (30 ms) | Crête (150 ms) | Ratio D20 grave/aigu | Adaptation dans `[SK]` |
| --- | ---: | --- | ---: | ---: | ---: | --- |
| **Strat (`guitar_loud`)** | `1739 Hz` | `67.3 %` présence (`1.2–3.5 kHz`), `0.9 %` air | `27.2 %` | `10.25 dB` | — | Pic de présence centré `2.15–2.8 kHz`, roll-off baffle `4.0–4.6 kHz` (zéro fizz), creux `440 Hz`, drive léger (`0.12`) pour garder la crête franche. |
| **Strat (`guitar_soft`)** | `609 Hz` | `38.2 %` grave, `29.9 %` médium | `4.25 %` | `9.27 dB` | — | Contraste prononcé sur `SOFT` (`toneHz × 0.60`, `brightness × 0.62`), reproduisant la chute spectrale `1739 → 609 Hz`. |
| **Piano droit (`piano_loud` / `soft`)** | `524 / 454 Hz` | `96.0 %` médium (`300–1200 Hz`), `< 0.05 %` air | `0.20 / 0.01 %` | `8.52 / 8.05 dB` | `710 / 305 ms` (`2.33×`) | Coupure ramenée à `2250 Hz` (`1680 Hz` en `SOFT`), corps bois `420 / 960 Hz`, roll-off `3.7–4.4 kHz` et courbe de durée par registre. |
| **Orgue Hammond (`drawbar` / `perc`)** | `362 / 272 Hz` | `21–42 %` grave + `17–37 %` médium | `1.22 / 0.13 %` | `8.27 / 7.49 dB` | `4990 / 3720 ms` | Coupure `2350 Hz`, assise `280 / 820 Hz`, key-click centré `1.92 kHz` (moins acide), préampli chaud (`0.22–0.24`) pour une crête dense proche de `8 dB`. |
| **Guitare nylon (`nylon` → `NYABINGHI`)** | `360 Hz` | `60.7 %` grave (`100–300 Hz`), `31.5 %` médium | `1.15 %` | `8.83 dB` | `1665 / 605 ms` (`2.75×`) | Coupure abaissée à `1580 Hz`, caisse cèdre `165 / 285 Hz`, excitation doigt douce (`820–2900 Hz`), roll-off `2.4–3.15 kHz` et décroissance plus courte dans l'aigu. |
