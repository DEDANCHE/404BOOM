# `[808]` — Calibration sur banques externes CC0

## Périmètre

Les 25 genres `[808]` concrets sont audités contre des one-shots externes. **23 sont
calibrés** à partir de références directes ou de proxies explicitement signalés. Les deux
genres d'accompagnement inspirés des traditions martiniquaises, `BELE` et `GWO_KA`, ne
possèdent pas de corpus public CC0 suffisamment ciblé dans le jeu sélectionné : leurs
patchs restent inchangés.

Les références proviennent de [Faderhaus Sound Packs Vol. 1](https://github.com/Faderhaus-vst/soundpacks/tree/main),
publiées sous [CC0 1.0](https://github.com/Faderhaus-vst/soundpacks/blob/main/LICENSE).
Le manifeste versionné [sub808-reference-map.json](sub808-reference-map.json) contient,
par genre, les sélections, l'URL et le SHA-256 de chaque archive.

## Méthode

1. Seuls les fichiers `808s`, `Bass` et `Log Drums` sont décodés à 48 kHz mono.
2. Le signal démarre au premier franchissement de 5 % du pic.
3. L'enveloppe est mesurée en blocs RMS de 10 ms : D10, D20, peak.
4. Le spectre sur les 150 premières ms fournit la fréquence dominante, le centroïde,
   les bandes 20–120 Hz / 120–1200 Hz / 1200–12000 Hz, l'attaque HF et la crête.
5. Les fichiers audio externes restent hors du dépôt. Chaque groupe est dédupliqué
   par SHA-256 avant calcul de la médiane.

Les résultats bruts sont dans [sub808-reference-medians.csv](sub808-reference-medians.csv).
Les rapports synthétiques avant/après calibration sont dans
[sub808-synthetic-metrics.md](sub808-synthetic-metrics.md).

## Application au patch

`Sub808GenreCalibration` n'applique qu'une correction douce aux patches nouvellement
générés :

- décay : multiplicateur borné à `0,75–1,35`, exposant de déplacement `0,30` ;
- release : racine carrée du facteur de décay, bornée à `0,80–1,20` ;
- tone/cutoff : multiplicateur `0,78–1,22`, exposant `0,35` ;
- harmoniques 2/3, présence sub : multiplicateur `0,80–1,25` ;
- drive : correction bornée à `[-0,06 ; +0,08]` vers la crête mesurée.

Les corrections finales, y compris les nombres d'échantillons, les cibles externes et
le statut `direct` / `proxy`, sont versionnées dans
[sub808-calibration-scales.csv](sub808-calibration-scales.csv).

## Direct et proxy

- `direct` : le pack porte le genre ou contient explicitement la basse ciblée.
- `proxy` : corpus adjacent utilisé comme repère, sans prétention d'identité culturelle
  ou historique. Exemples : Jersey Club pour Baltimore, Dancehall pour Dub/Shatta,
  Drum & Bass Reese pour Detroit Reese.
- `none` : aucun corpus assez ciblé n'est déclaré ; aucune correction n'est appliquée.

La calibration agit sur la morphologie sonore, pas sur l'identité musicale du genre.
Les sources ne sont donc ni des presets ni des samples embarqués.

## Reproduction

```sh
set -euo pipefail
REFS="$(mktemp -d /tmp/404boom-refs.XXXXXX)"
python3 tools/audio/fetch_sub808_references.py \
  "$REFS" docs/sub808-reference-map.json
python3 tools/audio/measure_sub808.py "$REFS" \
  docs/sub808-reference-map.json \
  > docs/sub808-reference-medians.csv

# Générer un fixture WAV par genre avec le moteur courant.
./gradlew :core:audio-dsp:compileKotlin
KOTLIN_VERSION="$(sed -n 's/^kotlin = "\(.*\)"/\1/p' gradle/libs.versions.toml)"
KOTLIN_STDLIB="$(find "${GRADLE_USER_HOME:-$HOME/.gradle}" \
  -name "kotlin-stdlib-$KOTLIN_VERSION.jar" -print -quit)"
javac -cp "core/audio-dsp/build/classes/kotlin/main:$KOTLIN_STDLIB" \
  tools/audio/RenderSub808Calibration.java
java -cp tools/audio:core/audio-dsp/build/classes/kotlin/main:$KOTLIN_STDLIB \
  RenderSub808Calibration --raw /tmp/404boom-808-rendered

# Mesurer les fixtures avec une carte synthétique puis dériver les échelles bornées.
python3 tools/audio/measure_sub808.py \
  /tmp/404boom-808-rendered - \
  > /tmp/sub808-synthetic-baseline.csv
python3 tools/audio/calibrate_sub808.py \
  docs/sub808-reference-medians.csv /tmp/sub808-synthetic-baseline.csv \
  > docs/sub808-calibration-scales.csv
```

Le générateur Kotlin et `Sub808MetricsTest` verrouillent les signatures synthétiques
après calibration. `Sub808ExternalCalibrationTest` vérifie la couverture des 25 genres,
les deux exceptions non calibrées, les bornes et le comportement déterministe.
