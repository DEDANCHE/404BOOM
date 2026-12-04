# VintageDrumEngine (VDE) — Offline Calibration & Validation Toolchain

Outils 100 % hors-ligne pour analyser des enregistrements de référence, calibrer les **14 paramètres scalaires compacts** de chaque voix (sans jamais copier, embarquer ni approximer une forme d'onde), et valider la fidélité acoustique & perceptive de `VintageDrumEngine`.

Le moteur C++ reste autonome et sans samples. Les scripts de calibration utilisent des références audio externes pour produire des paramètres DSP, des mesures et des fichiers de comparaison. Le rendu des banques DMX, DX et LM‑2 actuelles passe par Kotlin et les ressources Android.

---

## 1. CLI de rendu C++ (`vde_render`)

Source : [`app/src/main/cpp/vde/tools/renderer/main.cpp`](../../app/src/main/cpp/vde/tools/renderer/main.cpp)

Le moteur C++17 autonome rend en WAV PCM 16 bits les **91 presets** (`0..90`) des DMX, LM‑2, R‑100, TR‑707 et TR‑727. Pour mesurer les banques de samples actuelles avec `validate_audio.py`, utiliser des WAV exportés depuis 404BOOM comme rendus à analyser. Les vérifications JVM des banques Android sont décrites dans le [rapport de validation](../../docs/vde/AUDIO_VALIDATION.md#23-banques-de-samples-android-dmx-dx-et-lm2).

### Options principales
- `--list` : affiche les presets (`id | machine | family | choke | name`).
- `--preset <0..90> --out <file.wav>` : rend un preset unique.
- `--batch-all <dir>` : rend tous les presets dans un répertoire existant.
- `--sr <44100|48000|88200|96000>` : fréquence d'échantillonnage (défaut `48000`).
- `--mode <original|modern>` & `--style <none|trap|drill|hoodtrap|phonk|boombap|dancehall90s|0..6>` : mode Original (électronique vintage) ou Modern (**6 styles** + `none`).
- `--vel <0.05..1.0>`, `--pan <-1.0..1.0>`, `--seed <uint32>`, `--duration <sec>`, `--stereo <0|1>`.
- `--bypass-electronics <0|1>` : **mode calibration anti-double-application** (`VDE_PARAM_BYPASS_ELECTRONICS = 27`) — court-circuite l'électronique machine (`1`) pour isoler la synthèse pure, ou la laisse active (`0`) par défaut.
- `--override-json <file.json>` : charge un fichier JSON de paramètres scalaires (JSON plat ou sortie `"optimized_params"` de `optimize_preset.py`).
- `--param <id>=<val>` (répétable, `id` dans `0..27`) : surcharges explicites prioritaires sur `--override-json`.
- `--pipe-eval` : serveur de rendu persistant sur `stdin`/`stdout` (sortie Float32 binaire sans relancer le processus) acceptant des surcharges scalaires par ligne (`cymbalRingMix`, `cymbalPlateMix`, `fmDecayMs`, `mel0..mel9`, `tiltHz/Start/End/Tau`, `envT0..3/Db0..3`, `postHpfHz`, paramètres physiques).

---

## 2. Analyse acoustique multi-résolution (`analyze_drum.py`)

Source : [`tools/vde/analysis/analyze_drum.py`](analysis/analyze_drum.py)

Extrait un profil acoustique compact (JSON uniquement, aucun dump de forme d'onde) à partir d'un fichier WAV (PCM 8/16/24/32 ou float, suppression DC automatique) :
- STFT multi-résolution, onset, temps d'attaque 10–90 %, facteur de crête sur région active, T60.
- Top 8 pics modaux (fréquences, ratios harmoniques/inharmoniques, amplitudes, phases, T60 par mode).
- Trajectoire de pitch drop (kick / toms), énergie 4 bandes (20–250 Hz, 250 Hz–2.5 kHz, 2.5–10 kHz, >10 kHz), platitude spectrale limitée en bande, ratio tonal/bruit et plancher de bruit de queue.

```bash
python tools/vde/analysis/analyze_drum.py path/to/ref_kick.wav --out kick_profile.json
```

---

## 3. Optimiseur de paramètres compacts (`optimize_preset.py`)

Source : [`tools/vde/optimization/optimize_preset.py`](optimization/optimize_preset.py)

Optimise uniquement les **14 paramètres DSP scalaires** (`pitchSemitones`, `attackMs`, `decayScale`, `sustainLevel`, `releaseMs`, `pitchEnvSemitones`, `transientShaper`, `noiseLevel`, `modalBalance`, `harmonicBalance`, `fmAmount`, `resonance`, `damping`, `saturation`) en 3 étapes :
1. **Differential Evolution** (exploration globale)
2. **CMA-ES** (implémentation NumPy autonome, adaptation de covariance)
3. **Powell** (affinage local)

Fonction de perte combinée : STFT multi-résolution pondérée A (normalisée à 1 kHz, log + linéaire) + enveloppe temporelle sur toute la durée de référence (sans troncature prématurée) + transitoire précoce (0–12 ms).

```bash
python tools/vde/optimization/optimize_preset.py \
  --renderer ./build/vde_render \
  --preset 0 \
  --reference path/to/dmx_kick_ref.wav \
  --out dmx_kick_calibrated.json \
  --bypass-electronics 0
```

### Protocole anti-double-application
- Si la référence est un enregistrement **sortie ligne complète** de la machine matérielle (DMX / LM-2 / R-100), lancer l'optimiseur avec `--bypass-electronics 0` (défaut) : l'électronique VDE (AM6070 µ-255, horloge variable ZOH, CEM3320) reste active pour que la synthèse converge vers le signal pré-DAC sans jamais doubler la coloration matérielle.
- Utiliser `--bypass-electronics 1` uniquement en diagnostic ou si la référence est un son acoustique brut (ou un export sec pré-électronique) pour calibrer la synthèse pure avant de réactiver l'électronique machine.

---

## 4. Validation audio 15 métriques & ABX aveugle (`validate_audio.py`)

Source : [`tools/vde/comparison/validate_audio.py`](comparison/validate_audio.py)

### 15 métriques objectives
1. `lsd_db` — Log-Spectral Distance STFT multi-résolution (256/512/1024/2048)
2. `mel_distance_db` — Distance perceptive sur 40 bandes Mel (30 Hz–18 kHz)
3. `centroid_err_hz` — Erreur de centroïde spectral
4. `rolloff85_err_hz` — Erreur de rolloff spectral 85 %
5. `bandwidth_err_hz` — Erreur de largeur de bande spectrale
6. `flatness_err` — Erreur de platitude spectrale (tonal vs bruit)
7. `env_rmse_db` — RMSE d'enveloppe temporelle (dB)
8. `attack_err_ms` — Erreur de temps d'attaque 10–90 % (ms)
9. `crest_err_db` — Erreur de facteur de crête (dB)
10. `t60_err_ms` — Erreur de temps de déclin T60 Schroeder (ms)
11. `f0_err_cents` — Erreur de fondamentale F0 (cents ; `N/A_UNPITCHED` seulement si les deux sons sont non pitchés)
12. `band_low_err_db` — Erreur d'énergie bande grave (20–250 Hz)
13. `band_mid_err_db` — Erreur d'énergie bande médium (250 Hz–2.5 kHz)
14. `band_high_err_db` — Erreur d'énergie bande aiguë (2.5–10 kHz)
15. `band_air_err_db` — Erreur d'énergie bande air (>10 kHz)

### Exemples d'utilisation
```bash
# Comparer une paire WAV (15 métriques + score composite 0..100)
python tools/vde/comparison/validate_audio.py compare ref.wav syn.wav --out report.json

# Comparer un dossier de rendus
python tools/vde/comparison/validate_audio.py compare-batch --ref-dir refs/ --syn-dir renders/ --out bank_report.json

# Générer un pack d'écoute aveugle ABX (égalisé RMS, crête <= -1 dBFS, fade-out 2 ms anti-clic)
python tools/vde/comparison/validate_audio.py abx-generate ref.wav syn.wav --dir abx_kick --trials 12

# Noter les réponses avec p-value binomiale exacte unilatérale
python tools/vde/comparison/validate_audio.py abx-score abx_kick/answer_key.json abx_kick/responses.json
```
