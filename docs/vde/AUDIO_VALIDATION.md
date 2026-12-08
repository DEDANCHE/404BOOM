# VintageDrumEngine (VDE) — Rapport de Validation Technique & Audio

Les sections 1 à 22 retracent les mesures de synthèse. La [section 23](#23-banques-de-samples-android-dmx-dx-et-lm2) décrit la validation des banques de samples DMX, DX et LM‑2, et la [section 24](#24-banque-e-mu-sp-12-eproms-usine-12-bits-et-audit-twk) consigne la validation de la banque E-mu SP-12 et de l'audit `[TWK]`. Les nouveaux kits utilisent les banques de samples des 9 machines actuellement sélectionnables dans `[OLD]` ; RX5 est conservé uniquement pour relire les sauvegardes historiques.

> **Politique de transparence** : Tous les chiffres ci-dessous proviennent **exclusivement d'exécutions locales réelles** (compilateur `zig c++` 0.17.0 / Clang C++17 sur Windows x86_64, Python 3.15.1 + NumPy 2.5.4 + SciPy 1.18.1, et Android NDK / Gradle). Aucune métrique contre enregistrement matériel propriétaire n'est inventée ; la section §5 documente le protocole reproductible pour toute comparaison hardware locale.

---

## 1. Vérification C++17 (Release `-O2` + UBSan + `-Werror`)

Flags de compilation utilisés (stricts, **0 warning**, **0 erreur**) :
```bash
-std=c++17 -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion -Werror -fno-exceptions -fno-rtti
```

| Binaire | Configuration | Résultat mesuré |
|---|---|---|
| `vde_tests` | Release `-O2 -Werror` | **9/9 PASS** |
| `vde_tests_ubsan` | `-O1 -g -fsanitize=undefined -Werror` | **9/9 PASS (0 UB)** |
| `vde_bench` | Release `-O2 -Werror` | **OK (12 scénarios + JSON)** |
| `vde_render` | Release `-O2 -Werror` | **OK (61/61 WAVs 48 kHz + 61/61 WAVs 96 kHz)** |

### Détail des 9 suites `vde_tests`
1. **Core RT Primitives** : `sanitizeFinite`, `clampf`, `analogSaturate`, `semitonesToRatio`, `DeterministicRng`, `LockFreeRingBuffer` (FIFO + saturation sûre), `CircularDelayLine` ($z^{-d}$ exact).
2. **Hybrid DSP Primitives** : `SecondOrderResonator::strike` à 30 Hz (sans explosion $1/\sin\omega$), `CoupledResonatorPair` (BIBO 5 s), `Cem3320Filter` (passband unitaire + haute résonance 0.92), `MultiPulseClapEnv` (offsets non triés), `ProceduralMicroReverb` (mono-compatibilité sans annulation L+R).
3. **Dedicated Vintage Electronics** : `Am6070MuLawDac` (zéro exact au silence + monotonicité), `KawaiR100Dac` (continuité autour de ±0,5), `VariableClockZoh` (latch immédiat `n=0`), `VintageElectronicsStage` (coloration active vs `calibrationBypassElectronics`).
4. **All 61 Presets × 4 Sample Rates** : 21 DMX + 16 LM-2 + 24 R-100 testés à `44.1 / 48 / 88.2 / 96 kHz` (finis, non silencieux, bornés ≤ 1.15, DC maîtrisé).
5. **Bit-Exact Determinism** : `memcmp == 0` à graine identique, micro-variations stochastiques à graines distinctes.
6. **Modern Mode Features & Choke** : **6 styles** (`Trap`, `Drill`, `Hoodtrap`, `Phonk`, `BoomBap`, `Dancehall90s`), pitch extrême `-48/+24 st`, `Reverse`, `Morph`, `Layering`, et choke hardware Open/Closed Hi-Hat.
7. **Strict Real-Time 0-Allocation Proof** : hook global `::operator new` / `new[]` autour de toute la chaîne lock-free + `processStereo` (Normal, Modern, Reverse, Layer, Morph, Choke) → **`0` allocation dynamique**.
8. **32-Voice Polyphony, Stress & Hostile Inputs** : rafale 64 voix (voice stealing ≤ 32 actives), 2 s de stress aléatoire avec modulation live, `NaN`/`Inf`/`NULL`/IDs hors bornes.
9. **Complete C ABI (18 Functions)** : couverture intégrale de `include/vde/vde_c_api.h` + 0-alloc RT + sécurité pointeurs `NULL` et bornes.

---

## 2. Empreinte Mémoire & Benchmarks CPU (`vde_bench`)

### Empreinte RAM statique mesurée (0 allocation audio-thread)
- `sizeof(DrumPreset)` = **480 octets** (61 presets = **28.6 KiB** en ROM/const)
- `sizeof(ModernParams)` = **112 octets**
- `sizeof(DrumVoice)` = **43 784 octets** (**42.76 KiB**)
- `sizeof(VintageDrumEngine)` = **2 942 656 octets** (**2 873.69 KiB** pour 32 voix + 4 slots Reverse préalloués)
  - *(Pour cible MCU embarquée type Daisy Seed / Cortex-M7 : compiler avec `-DVDE_MAX_VOICES=8 -DVDE_REVERSE_POOL_SLOTS=0` réduit l'empreinte à ~350 KiB.)*

### Latence & CPU temps réel mesurés localement (`-O2`, 400 blocs/scénario)

| Scénario | SR / Bloc | Moy. (µs) | Budget (µs) | CPU (%) | Facteur RT |
|---|---:|---:|---:|---:|---:|
| 1 voix DMX Kick (Orig) | 48k / 128 | 144.92 | 2 666.7 | 5.43 % | 18.4× |
| 1 voix LM-2 Snare (Orig) | 48k / 128 | 156.39 | 2 666.7 | 5.86 % | 17.1× |
| 1 voix R-100 Crash (Orig) | 48k / 128 | 90.97 | 2 666.7 | 3.41 % | 29.3× |
| 8 voix Full Kit (Orig) | 48k / 64 | 513.99 | 1 333.3 | 38.55 % | 2.6× |
| 8 voix Full Kit (Orig) | 48k / 128 | 982.21 | 2 666.7 | 36.83 % | 2.7× |
| 8 voix Full Kit (Mod / Trap) | 48k / 128 | 1 135.39 | 2 666.7 | 42.58 % | 2.3× |
| 16 voix Dense Kit (Orig) | 48k / 128 | 1 172.81 | 2 666.7 | 43.98 % | 2.3× |
| 32 voix Max Poly (8 modes) | 48k / 128 | 1 204.09 | 2 666.7 | 45.15 % | 2.2× |
| 32 voix Max Poly (4 modes) | 48k / 128 | 1 099.59 | 2 666.7 | 41.23 % | 2.4× |
| 32 voix Max Poly (2 modes) | 48k / 128 | 1 160.31 | 2 666.7 | 43.51 % | 2.3× |
| 8 voix Full Kit (Orig) | 96k / 256 | 1 702.47 | 2 666.7 | 63.84 % | 1.6× |
| 32 voix Max Poly (8 modes) | 96k / 256 | 2 152.56 | 2 666.7 | 80.72 % | 1.2× |

---

## 3. Validation de la Chaîne Python Hors-Ligne (Mesures Locales)

1. **Analyse acoustique (`analyze_drum.py`)** sur rendus `vde_render` 48 kHz :
   - `00_dmx_kick_soft.wav` : $F_0$ corps = **58.59 Hz**, pitch drop = **10.18 st**, attaque 10–90 % = **0.688 ms**, T60 = **225.56 ms**, crête = **13.77 dB**, centroïde = **59.5 Hz**.
   - `22_lm_2_snare_drum.wav` : $F_0$ corps = **199.22 Hz**, attaque = **0.771 ms**, T60 = **168.75 ms**, crête = **16.31 dB**, centroïde = **2 851.6 Hz**, 8 modes extraits.
   - `49_r_100_crash_2.wav` : T60 = **572.19 ms**, crête = **17.52 dB**, centroïde = **1 658.0 Hz**, 8 modes inharmoniques extraits.
2. **Validateur 15 métriques (`validate_audio.py`)** :
   - Auto-comparaison (`00_dmx_kick_soft.wav` vs lui-même) : **100.00 / 100 (`PASS`)**, erreur `0.0000` sur les 15 métriques.
   - Empreinte de l'électronique DMX (`00_dmx_kick_soft.wav` actif vs `--bypass-electronics 1`) : score **77.81 / 100**, $F_0$ préservé à **0.52 cents**, bande grave à **0.0007 dB**, coloration harmonique/ZOH mesurée (+24.9 dB médium / +28.5 dB aigu).
   - **Cohérence multi-fréquence 61 presets (`48 kHz` vs `96 kHz`, `compare-batch`)** : score moyen **91.3 / 100** (`min = 75.05`, `max = 97.49`, `34 PASS / 26 WARN / 1 FAIL` — seul `33_lm_2_hand_clap.wav` varie sur le pic d'enveloppe des 4 bursts de flam stochastiques multi-impulsions).
3. **Suite ABX aveugle (`abx-generate` + `abx-score`)** :
   - Vérifié bout-en-bout sur 10 essais : `9/10` → p-value binomiale exacte unilatérale = **0.010742** ($\frac{11}{1024}$).
4. **Optimiseur 3 étapes (`optimize_preset.py`)** :
   - Test de bout en bout (DE → CMA-ES → Powell sur `vde_render`) : décroissance monotone vérifiée (`DE = 2.7423` → `CMA-ES = 2.4072` → `Powell = 1.8246`).

---

## 4. Intégration Native Android / 404BOOM (`[ENG2] -> [OLD]`)

- Compilation CMake/NDK (`externalNativeBuildDebug`) de `libboom_audio.so` (`VintageDrumJni.cpp` + `VdeCApi.cpp`) sur les **4 ABIs** (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) + `compileDebugKotlin` : **PASS**.
- Suite de tests unitaires Gradle (`testDebugUnitTest`) : **35 suites, 255 tests, 0 échec, 0 erreur, 0 ignoré (`BUILD SUCCESSFUL`)**.

---

## 5. Protocole Reproductible de Validation contre Références Matérielles

Ce protocole compare les rendus du moteur de synthèse autonome à une banque de référence matérielle locale. Les trois commandes ci-dessous utilisent les références DMX, LM‑2 et R‑100 choisies pour l’audit d’origine.

```bash
# 1. Rendre les 61 presets VDE à 48 kHz
./vde_render --batch-all ./renders_48k --sr 48000 --mode original

# 2. Comparer toute la banque sur les 15 métriques objectives
python tools/vde/comparison/validate_audio.py compare-batch \
  --ref-dir ./hardware_refs_48k --syn-dir ./renders_48k --out validation_hardware.json

# 3. Générer et noter un test d'écoute aveugle ABX (p >= 0.05 = indiscernable)
python tools/vde/comparison/validate_audio.py abx-generate \
  ./hardware_refs_48k/00_dmx_kick_soft.wav ./renders_48k/00_dmx_kick_soft.wav \
  --dir ./abx_dmx_kick --trials 16
python tools/vde/comparison/validate_audio.py abx-score \
  ./abx_dmx_kick/answer_key.json ./abx_dmx_kick/responses.json
```

### Seuils objectifs cibles (`validate_audio.py`)
| Métrique | Seuil `PASS` | Seuil `WARN` |
|---|---:|---:|
| `lsd_db` (STFT multi-résolution) | ≤ 3.5 dB | ≤ 6.0 dB |
| `mel_distance_db` (40 bandes Mel) | ≤ 3.0 dB | ≤ 5.5 dB |
| `env_rmse_db` (Enveloppe temporelle) | ≤ 3.5 dB | ≤ 6.5 dB |
| `attack_err_ms` (Attaque 10–90 %) | ≤ 1.5 ms | ≤ 4.0 ms |
| `crest_err_db` (Facteur de crête) | ≤ 2.0 dB | ≤ 4.0 dB |
| `t60_err_ms` (Déclin Schroeder T60) | ≤ 45 ms | ≤ 110 ms |
| `f0_err_cents` (Fondamentale pitchée) | ≤ 25 cents | ≤ 60 cents |
| `band_low / mid / high / air` | ≤ 3.0 / 3.0 / 3.5 / 4.5 dB | ≤ 6.0 / 6.0 / 7.0 / 8.5 dB |
| Score composite perceptif | **≥ 78 / 100** (0 FAIL) | **≥ 60 / 100** (≤ 2 FAIL) |

---

## 6. Mesures Locales de Calibration Matérielle (Passes 7–9, 2026-12-02)

> **Transparence** : Aucun sample de référence n'est committé ni embarqué dans le dépôt. Les chiffres ci-dessous proviennent de mesures exécutées en local via `vde_render.exe` (C++17 compilé `-O2 -Wall -Wextra -Werror`, zéro override, `vde_tests.exe` **9/9 PASS**) et d'audits de ZIP WAV 96 kHz exportés depuis l'APK Android réel (`5c9d8c0`).

### 6.1 Suite complète `[OLD]` compilée (50 paires de référence locales, 48 kHz & 96 kHz)
| Machine | Voix mesurées | Moyenne 48 kHz | Moyenne 96 kHz | Moyenne globale |
|---|---:|---:|---:|---:|
| **LinnDrum LM-2** | 16 | `74.34` | `72.36` | **`73.35`** |
| **Oberheim DMX** | 20 | `73.50` | `72.87` | **`73.19`** |
| **Kawai R-100** | 14 | `73.31` | `70.91` | **`72.11`** |
| **Total `[OLD]`** | **50** | **`73.72`** | **`72.16`** | **`72.94`** |

- `33/50` voix dépassent `70 / 100` (top : `LM-2 Low Conga 86.32`, `DMX Snare Accent 85.53`, `R-100 BD 2 84.31`, `DMX Snare Med 84.06`, `R-100 Conga 83.34`).
- **8 cymbales Crash & Ride (après Passe 9 Bronze Plate)** : moyenne portée à **`68.18 / 100` (48 kHz)** | **`65.98 / 100` (96 kHz)** (`DMX Ride Soft 75.98 / 73.65`, `DMX Ride Loud 71.08 / 64.75`, `DMX Crash 68.28 / 61.38`, `LM-2 Ride 70.83 / 68.44`, `LM-2 Crash 61.88 / 63.06`, `R-100 Ride 1 70.68 / 69.55`, `R-100 Ride 2 63.78 / 63.25`, `R-100 Crash 1 62.90 / 63.75`).

### 6.2 Calibration `[VA]` Kotlin (32 paires locales, Passe 7)
- **Roland TR-808 (`8X8`)** : **`81.87 / 100`** (`81.74 / 100` avec limiteur master).
- **Roland TR-909 (`9X9`)** : **`72.52 / 100`**.

### 6.3 Audit des exports Android réels 96 kHz (APK `5c9d8c0`)
| Export Android (`96 kHz`) | Moyenne (réfs locales) | `max \|DC\|` | Faits marquants |
|---|---:|---:|---|
| `SP404_OLD_BANK_A_DMX81_62B8.zip` | **`71.50`** (15 réfs) | `0.000000` | `DMX OHH 48.11 → 69.77` (`+21.66`), `DMX CHH 75.35` (`+8.28`), `DMX Tom High 75.03` (`-4.5 dB` à 2 ms) |
| `SP404_OLD_BANK_A_LM282_A068.zip` | **`71.37`** (16 réfs) | `0.000000` | `LM-2 Low Conga 85.09`, `LM-2 Snare 80.81`, `LM-2 Ride 69.76` (`+3.44`), `LM-2 Clap 71.90` (`+5.72`) |
| `SP404_OLD_BANK_A_R10086_6632.zip` | **`71.55`** (10 réfs) | `0.000000` | `R-100 Conga 79.11`, `R-100 SD1 78.79`, `R-100 Crash 1 63.21` (`+4.76`), `R-100 OHH 71.48` |

*(Écarts 48 kHz vs 96 kHz identifiés pour la passe suivante : `R-100 Closed HH 78.99 → 65.46`, `LM-2 Closed HH 69.49 → 60.68`, `DMX Ride Loud 71.08 → 61.41`.)*

## 7. Calibration locale vers 80/100 (2026-12-03)

Le moteur actuel a été mesuré en mode Original à 48 et 96 kHz avec les graines 1981 et 404. La comparaison conserve la fréquence d'échantillonnage du WAV de référence. La colonne après provient du moteur recompilé avec ses presets, sans surcharge. Une troisième graine, 2603, a servi à vérifier les réglages des voix ajustées.

| Machine | Paires | Avant | Après | Après 48 kHz | Après 96 kHz |
|---|---:|---:|---:|---:|---:|
| LinnDrum LM-2 | 16 | 77,59 | **77,97** | 78,36 | 77,57 |
| Kawai R-100 | 14 | 59,31 | **68,42** | 69,31 | 67,53 |
| Oberheim DMX, crash seul | 1 | 67,02 | **67,02** | 65,87 | 68,17 |
| **Moyenne des 31 paires** | **31** | **68,99** | **73,30** | **73,87** | **72,73** |

Ce corpus comprend les 16 WAV LinnDrum, les 14 WAV Kawai appariés par référence de voix et le crash local `DXCRASH.wav`. Le lot de 50 paires de la section 6 utilisait un autre ensemble de références DMX.

- Les 17 réglages retenus gagnent en moyenne 7,87 points avec la troisième graine. Les gains les plus importants sur les deux graines de mesure concernent le R-100 Open Hi-Hat (+16,26), SD 2 (+16,14) et Conga (+14,86).
- Les voix R-100 SD 2 (55,81), BD 2 (63,73) et Shaker (64,13) restent prioritaires. Le R-100 Closed Hi-Hat atteint 75,81 à 48 kHz et 66,39 à 96 kHz.
- Le contrôle supplémentaire de 11 WAV EPROM Oberheim donne 62,68 en moyenne. Ces WAV sont décodés directement depuis les EPROM avant filtrage et enveloppe de la machine. Le score reste distinct du tableau. [Archive Electrongate](https://www.electrongate.com/dmxfiles/eproms.html)

## 8. Calibration `[VA]` TR-909 (2026-12-03)

Les 16 pads Original `9X9` ont été comparés aux WAV locaux référencés dans `VaMachineColorProfiles`. Les réglages ont été sélectionnés à 48 kHz avec les graines 1981 et 404, puis contrôlés à 48 et 96 kHz avec la graine 2603. Les scores « après » proviennent du moteur Kotlin recompilé, avec les profils intégrés.

| Mesure | Avant | Après |
|---|---:|---:|
| 48 kHz, trois graines | 68,01 | **72,50** |
| 96 kHz, graine de contrôle | 67,06 | **71,48** |
| **Moyenne des 64 comparaisons** | **67,77** | **72,24** |

- 13 profils d'égalisation et d'enveloppe ont été affinés. Les gains les plus importants sont ceux du charleston fermé (+11,68), du charleston fermé court (+10,45) et du charleston ouvert (+8,40).
- La crash (63,50), le charleston fermé court (63,61) et le charleston ouvert (66,61) restent les voix les plus éloignées de la cible. Les réglages synthétiques du kit et le profil TR-808 sont les mêmes qu'au départ de cette mesure.
- Ce protocole ne reprend pas les conditions exactes de la section 6.2. Le gain est calculé avec le même corpus et les mêmes graines avant et après. Les trois tests `VaRhythmKitsTest` passent.

## 9. Synthèse des charlestons et de la crash `[VA]` TR-909

La source synthétique associe impact filtré, résonances métalliques et bruit de traîne. Une résonance grave renforce les charlestons et la crash. Sur le charleston ouvert et la crash, la traîne monte progressivement derrière l’impact. Les WAV de la TR-909 servent à la comparaison.

| Pad | Avant | Après |
|---|---:|---:|
| 05 · Charleston fermé | 67,27 | **67,76** |
| 06 · Charleston fermé court | 63,61 | **67,17** |
| 07 · Charleston ouvert | 66,61 | **72,75** |
| 16 · Crash | 63,50 | **70,75** |
| **Moyenne des 16 pads** | **72,24** | **73,33** |

Le tableau reprend les 64 comparaisons de la section 8. Les douze autres pads, dont la ride, produisent les mêmes échantillons PCM dans ces conditions. Les graines 1981 et 404 ont aussi été rendues à 96 kHz sur les quatre pads retouchés. Le charleston fermé standard reste le moins stable d’un rendu à l’autre, avec des baisses ponctuelles allant jusqu’à 0,41 point sur les six cas.

## 10. Ajustement des cymbales 9X9 sur les WAV de référence

Les réglages des deux charlestons fermés utilisent chacun leur prise, `TR-909Hat C 02.wav` pour le standard et `TR-909Hat C 01.wav` pour le court. Les trois prises ouvertes présentent des T60 d’environ 42, 304 et 626 ms. La troisième prise sert de cible au charleston ouvert du kit. La crash utilise `TR-909Crash.wav`.

Le réglage porte sur l’enveloppe et la couleur spectrale des charlestons, puis sur l’attaque et la durée des résonances de la crash. Les WAV sont les références du comparateur et le moteur génère chaque son par synthèse.

| Pad | Avant | Après |
|---|---:|---:|
| 05 · Charleston fermé | 67,76 | **69,80** |
| 06 · Charleston fermé court | 67,17 | **69,98** |
| 07 · Charleston ouvert | 72,75 | **75,92** |
| 16 · Crash | 70,75 | **71,13** |
| **Moyenne des 16 pads** | **73,33** | **73,86** |

Le tableau reprend les 64 comparaisons de la section 8. Sur les graines 652 et 907, réservées à la validation à 48 et 96 kHz, la moyenne des quatre pads passe de 69,25 à 71,46 sur 16 comparaisons. Les douze autres pads produisent des rendus identiques sur les 48 comparaisons. Sur la graine 2603 à 48 kHz, le T60 du charleston ouvert passe de 575 à 607 ms pour une cible de 626 ms. La crash gagne 0,38 point en moyenne sur le tableau, avec deux baisses de 0,32 et 0,44 point sur cette graine. Les trois tests `VaRhythmKitsTest` passent.

## 11. Calibration Oberheim DMX `[OLD]` sur les références EPROM

Le corpus couvre 19 presets DMX Original et combine les WAV locaux et les aperçus EPROM d’Electrongate. Les variantes d’accent partagent la référence de leur voix. Le charleston ouvert est comparé à `HAT1A.wav`. Les deux charlestons fermés nécessitent des prises avec l’enveloppe et la coupure de la machine pour ce protocole. Les aperçus EPROM sont décodés avant les filtres et les enveloppes matériels. Les scores quantifient la proximité à ce corpus, avec l’électronique du moteur active. [Archive Electrongate](https://www.electrongate.com/dmxfiles/eproms.html)

Les scores ci-dessous utilisent les graines 1877 et 3207, réservées à la validation à 48 et 96 kHz. Chaque preset compte une fois dans la moyenne, y compris lorsqu’il a deux WAV de référence.

| Voix | Référence | Avant | Après |
|---|---|---:|---:|
| Kick Soft | `21KICK.wav` + `KICK64.wav` | 69,16 | 73,88 |
| Kick Med | `21KICK.wav` + `KICK64.wav` | 68,82 | 74,22 |
| Kick Accent | `21KICK.wav` + `KICK64.wav` | 69,10 | 72,20 |
| Snare Soft | `SNARE6.wav` | 69,43 | 78,82 |
| Snare Med | `SNARE6.wav` | 70,49 | 79,00 |
| Snare Accent | `SNARE6.wav` | 71,87 | 78,72 |
| Tom High | `DXTOM.wav` | 65,13 | 74,25 |
| Tom Mid | `STOM5.wav` | 54,96 | 66,64 |
| Tom Low | `SFLTOM2.wav` | 53,76 | 65,05 |
| HH Open | `HAT1A.wav` | 60,15 | 68,62 |
| Ride Soft | `RIDE.wav` + `RIDE2A.wav` | 61,24 | 66,13 |
| Ride Loud | `RIDE.wav` + `RIDE2A.wav` | 62,12 | 67,28 |
| Crash | `DXCRASH.wav` | 66,30 | 69,03 |
| Shaker | `DXSHK.wav` + `SHAKE6B.wav` | 59,45 | 61,74 |
| Shaker Acc | `DXSHK.wav` + `SHAKE6B.wav` | 61,40 | 61,40 |
| Handclap | `DXCLAP.wav` + `SHAKE6A.wav` | 66,50 | 66,50 |
| Rimshot | `dxrim.wav` + `STIK_B.wav` | 78,76 | 78,76 |
| Tambourine | `dxtamb.wav` + `STIK_A.wav` | 66,11 | 66,11 |
| Cowbell | `cowbell.wav` + `COWBELL.wav` | 67,54 | 73,10 |
| **Moyenne des 19 presets** | | **65,38** | **70,60** |

- À 48 kHz, la moyenne de validation passe de 65,17 à 70,64. À 96 kHz, elle passe de 65,59 à 70,56.
- Les trois kicks partagent une fondamentale à 54,5 Hz et les trois caisses claires une fondamentale à 176 Hz. Le T60 du tom grave passe de 952 à 315 ms sur la graine 1877 à 48 kHz, pour 224 ms dans `SFLTOM2.wav`.
- Les six presets hors réglage produisent des échantillons identiques à ceux du moteur de départ. La suite C++ VDE passe ses neuf tests, dont le rendu des 61 presets aux quatre fréquences prises en charge.

## 12. Roland TR‑707 et TR‑727 `[OLD]`

Les deux banques Original couvrent les 15 voix de chaque machine. Sur la TR‑707, le pad supplémentaire propose une caisse claire 2 à niveau réduit. La TR‑727 reprend le sifflet court sur deux pads, comme sur le panneau d’origine. Les paires qui partagent un canal emploient des groupes de coupure et la ride et la crash de la TR‑707 jouent indépendamment. [Spécifications TR‑707](https://support.roland.com/hc/en-us/articles/201925909-TR-707-Technical-Specifications) · [Manuel TR‑727](https://cdn.roland.com/assets/media/pdf/TR-727_OM.pdf#page=10)

Les ROM audio TR‑707 fournies servent à relever les fréquences et les résonances. Les WAV de la collection Drum Machines servent à la comparaison pour la TR‑707 et pour les 15 voix TR‑727 du sous-dossier `Orig`. Le moteur produit les sons à partir de paramètres de synthèse et d’un modèle de DAC linéaire et de maintien. [Banques WAV](https://archive.org/download/drum-machines-collection) · [Notes de service Roland](https://analogpolyphonic.com/public/files/roland-tr-707-service-notes.pdf#page=6)

Les moyennes comparent la synthèse initiale aux presets affinés, sur deux graines réservées (1877 et 3207) et les rendus à 48 et 96 kHz.

| Machine | Voix | Synthèse initiale | Après calibration | Après à 48 kHz | Après à 96 kHz |
|---|---:|---:|---:|---:|---:|
| TR‑707 | 15 | 59,32 | **72,83** | 72,81 | 72,86 |
| TR‑727 | 15 | 61,87 | **71,59** | 71,57 | 71,62 |

Le charleston ouvert TR‑707 (56,42), la quijada (55,54) et le star chime (56,50) restent les voix les plus éloignées de leurs références. Les 61 presets précédents ont produit les mêmes échantillons PCM à 48 et 96 kHz avec la graine 1981. Les neuf tests natifs et les deux tests Kotlin de génération des kits passent.

## 13. Audit et affinage des TR‑707 et TR‑727

L’audit couvre les 30 presets et compare la version de la section 12 aux nouveaux réglages, sur les mêmes WAV. Les graines 2579 et 5923 ont été réservées à la validation à 44,1, 48, 88,2 et 96 kHz, soit 240 comparaisons par version.

- Les dix canaux de chaque kit ont des groupes de coupure distincts. Un nouveau coup reprend le canal de la voix précédente. La ride et la crash de la TR‑707 restent indépendantes, et les déclenchements du moteur natif isolent les canaux des deux machines. Si les deux charlestons de la TR‑707 arrivent sur le même pas, le fermé est prioritaire. [Spécifications TR‑707](https://support.roland.com/hc/en-us/articles/201925909-TR-707-Technical-Specifications) · [Manuel TR‑727](https://cdn.roland.com/assets/media/pdf/TR-727_OM.pdf#page=10)
- En mode moderne, la résonance agit sur le filtre de reconstruction Roland. Lors d’un morphing, le passage entre les canaux à DAC partagé et dédié sélectionne la résolution de 8 ou 6 bits au milieu de la transition.
- Sur 12 presets, le filtrage, les transitoires ou les enveloppes ont été recalés. À 48 kHz, sur la graine 2579, l’écart d’énergie dans la bande 20–250 Hz passe de 17,69 à 0,43 dB sur le charleston ouvert, et de 21,63 à 0,52 dB sur la quijada. Sur ce même rendu, la traîne du charleston ouvert reste à 452 ms contre 388 ms sur le WAV, et celle du star chime atteint 1 821 ms contre 1 664 ms.

| Machine | Voix | Avant | Après |
|---|---|---:|---:|
| TR‑707 | Kick 1 | 81,33 | 81,33 |
| TR‑707 | Kick 2 | 83,06 | 83,06 |
| TR‑707 | Caisse claire 1 | 73,36 | 77,06 |
| TR‑707 | Caisse claire 2 | 77,02 | 77,02 |
| TR‑707 | Tom aigu | 77,92 | 77,92 |
| TR‑707 | Tom médium | 78,45 | 78,45 |
| TR‑707 | Tom grave | 70,25 | 70,25 |
| TR‑707 | Charleston fermé | 75,15 | 75,15 |
| TR‑707 | Charleston ouvert | 59,35 | 70,31 |
| TR‑707 | Rimshot | 75,65 | 75,65 |
| TR‑707 | Clap | 64,38 | 75,22 |
| TR‑707 | Cowbell | 77,66 | 77,66 |
| TR‑707 | Tambourin | 67,62 | 75,98 |
| TR‑707 | Ride | 67,72 | 70,70 |
| TR‑707 | Crash | 62,39 | 67,65 |
| TR‑727 | Bongo aigu | 72,57 | 72,57 |
| TR‑727 | Bongo grave | 75,13 | 75,13 |
| TR‑727 | Conga aigu étouffé | 74,68 | 74,68 |
| TR‑727 | Conga aigu ouvert | 83,11 | 83,11 |
| TR‑727 | Conga grave | 84,54 | 84,54 |
| TR‑727 | Timbale aiguë | 74,44 | 74,44 |
| TR‑727 | Timbale grave | 75,78 | 76,59 |
| TR‑727 | Agogo aigu | 79,85 | 79,85 |
| TR‑727 | Agogo grave | 76,51 | 76,51 |
| TR‑727 | Cabasa | 60,28 | 73,79 |
| TR‑727 | Maracas | 68,86 | 70,29 |
| TR‑727 | Sifflet court | 72,30 | 72,30 |
| TR‑727 | Sifflet long | 63,14 | 65,39 |
| TR‑727 | Quijada | 56,79 | 67,62 |
| TR‑727 | Star chime | 54,60 | 63,71 |
| **TR‑707** | **Moyenne** | **72,75** | **75,56** |
| **TR‑727** | **Moyenne** | **71,51** | **74,03** |

Les moyennes progressent aux quatre fréquences. Sur les maracas, un rendu recule de 0,12 point et la moyenne gagne 1,43 point. Les 61 presets des autres machines donnent les mêmes échantillons PCM à 48 et 96 kHz avec la graine 1981. Les neuf tests natifs et les deux tests Kotlin passent.

## 14. Deuxième passe d’audit des TR‑707 et TR‑727

Les 30 voix ont été comparées à la section 13 sur les mêmes WAV et deux nouvelles graines réservées (4879 et 5623). Chaque graine a été rendue à 44,1, 48, 88,2 et 96 kHz pour un total de 240 comparaisons par version.

| Machine | Voix | Avant | Après |
|---|---|---:|---:|
| TR‑707 | Ride | 71,87 | 74,37 |
| TR‑707 | Crash | 71,35 | 74,43 |
| TR‑727 | Sifflet court | 72,30 | 73,43 |
| TR‑727 | Sifflet long | 65,28 | 66,24 |
| TR‑727 | Star chime | 65,42 | 64,70 |
| **TR‑707** | **Moyenne des 15 voix** | **75,75** | **76,12** |
| **TR‑727** | **Moyenne des 15 voix** | **74,25** | **74,34** |

- La ride gagne en présence à l’attaque. La traîne de la crash passe de 2 026 à 1 920 ms pour une référence à 1 950 ms. Celle du sifflet long passe de 178 à 190 ms pour une référence à 187 ms.
- Le star chime reste sensible à la graine. Sur le jeu ci-dessus, sa traîne passe de 1 730 à 1 595 ms pour une référence à 1 664 ms, et le score baisse de 0,72 point. Sur le jeu utilisé pour départager les candidats (graines 6011 et 8159 aux quatre fréquences), la traîne passe de 1 810 à 1 661 ms et le score progresse de 63,13 à 66,10. La TR‑727 perd 0,04 point à 44,1 kHz.
- Les pads Roland conservent la coupure de la source après une édition en mode moderne. Le réglage de décroissance adapte sa durée et la lecture inversée utilise le signal déjà tronqué par cette coupure. Le panneau de réglage affiche le modèle Roland et les valeurs actives. Les dix groupes de coupure sont accessibles dans [TWK] et encodés sur l’export USB.
- Les 61 presets des autres machines ont produit les mêmes échantillons à 48 et 96 kHz avec la graine 1981.
- Les neuf tests natifs et les quatre tests JVM ciblés passent. Ils couvrent notamment la coupure des voix après édition, la lecture inversée, la restauration d’un kit Roland partagé et le groupe 10 dans les métadonnées USB.

## 15. Calibration sur les exports 43D5 et 8393

Les deux ZIP de [OLD] contiennent 16 pads WAV à 96 kHz chacun. Chaque pad a été comparé aux WAV de la section 12. Le deuxième pad de sifflet court de la TR‑727 et la caisse claire fantôme de la TR‑707 figurent dans le relevé des exports, puis la moyenne ne compte qu’une fois chaque voix de la machine.

Les colonnes du banc comparent la synthèse de la section 14 et les nouveaux réglages, sur les mêmes références, aux fréquences 44,1, 48, 88,2 et 96 kHz avec les graines 3407 et 9133. Les paramètres ont été essayés dans le moteur de calibration déjà compilé avant d’être reportés dans les presets. Le build Android et les suites de tests sont reportés.

| Machine | Voix | ZIP fourni | Banc avant | Banc après |
|---|---|---:|---:|---:|
| TR‑707 | Kick 1 | 79,37 | 81,32 | **82,52** |
| TR‑707 | Kick 2 | 80,45 | 83,04 | **83,87** |
| TR‑707 | Caisse claire 1 | 79,10 | 76,46 | **80,60** |
| TR‑707 | Caisse claire 2 | 74,72 | 77,80 | **80,06** |
| TR‑707 | Tom aigu | 77,59 | 77,92 | **80,43** |
| TR‑707 | Tom médium | 75,79 | 78,46 | **80,40** |
| TR‑707 | Tom grave | 68,93 | 70,25 | **76,65** |
| TR‑707 | Charleston fermé | 73,33 | 74,58 | **77,12** |
| TR‑707 | Charleston ouvert | 66,02 | 71,23 | **72,12** |
| TR‑707 | Rimshot | 74,68 | 75,07 | 75,07 |
| TR‑707 | Clap | 72,10 | 74,08 | **75,80** |
| TR‑707 | Cowbell | 72,19 | 77,68 | **82,23** |
| TR‑707 | Tambourin | 76,20 | 75,67 | 75,67 |
| TR‑707 | Ride | 77,13 | 71,98 | 71,98 |
| TR‑707 | Crash | 74,35 | 74,72 | **77,64** |
| TR‑727 | Bongo aigu | 72,20 | 72,25 | **74,40** |
| TR‑727 | Bongo grave | 73,22 | 75,23 | **76,23** |
| TR‑727 | Conga aigu étouffé | 74,16 | 74,68 | **75,60** |
| TR‑727 | Conga aigu ouvert | 80,53 | 83,19 | **85,09** |
| TR‑727 | Conga grave | 84,08 | 84,54 | **86,66** |
| TR‑727 | Timbale aiguë | 72,79 | 73,31 | 73,31 |
| TR‑727 | Timbale grave | 78,94 | 76,72 | **80,25** |
| TR‑727 | Agogo aigu | 78,54 | 79,74 | 79,74 |
| TR‑727 | Agogo grave | 75,68 | 76,44 | **77,51** |
| TR‑727 | Cabasa | 75,50 | 72,96 | 72,96 |
| TR‑727 | Maracas | 72,62 | 70,23 | **72,17** |
| TR‑727 | Sifflet court | 74,22 | 73,46 | **74,15** |
| TR‑727 | Sifflet long | 66,17 | 66,25 | 66,25 |
| TR‑727 | Quijada | 66,82 | 67,21 | 67,21 |
| TR‑727 | Star chime | 62,93 | 64,89 | 64,89 |
| **TR‑707** | **Moyenne des 15 voix** | **74,80** | **76,02** | **78,14** |
| **TR‑727** | **Moyenne des 15 voix** | **73,89** | **74,07** | **75,09** |

- Le recalage de la hauteur et des modes de résonance fait progresser les trois toms. Le tom grave gagne 6,40 points. L’équilibre entre le fondamental et les modes secondaires a aussi été revu sur les bongos et les congas.
- L’attaque mesurée de la timbale grave passe de 3,07 à 0,86 ms pour une référence à 0,75 ms. Sur le sifflet court, l’enveloppe restitue le creux entre les deux accents du début et le T60 passe de 184 à 169 ms pour une référence à 141 ms.
- Les variantes du sifflet long, de la timbale aiguë, de la quijada et du star chime ont été écartées. Sur le sifflet long, la trajectoire de hauteur a été mesurée à part pour distinguer la note audible des sous-harmoniques relevées par le score global.

## 16. Articulations de synthèse TR‑707 et TR‑727

Les observations ci-dessous viennent des WAV de référence de la section 12. Les scores de la section 15 correspondent au moteur précédent. Cette révision du moteur natif reste à mesurer et à écouter.

| Voix | Observation sur la référence | Modification de la synthèse |
|---|---|---|
| TR‑707, toms aigu, médium et grave | Entre 25 et 480 ms, le pic principal descend respectivement de 205 à 151 Hz, de 161 à 118 Hz et de 129 à 94 Hz | Deux constantes de descente propres à chaque peau. Deux résonances supplémentaires suivent sa hauteur. |
| TR‑707, charlestons | Sur les 25 premières ms, la corrélation des attaques atteint 0,88 après alignement | Même excitation initiale en mode Original, suivie de résonances et de coupures distinctes. |
| TR‑707, ride et crash | La ride conserve une composante vers 3,38 kHz dans sa queue. La crash présente des composantes graves vers 442 et 508 Hz dès la frappe. | Les modes correspondants ont chacun leur montée et leur amortissement. La transposition des oscillateurs métalliques est appliquée une seule fois. |
| TR‑727, bongos, congas et timbales | Sur la timbale aiguë, la résonance à 186 Hz est visible vers 25 ms et celle à 511 Hz reste présente vers 480 ms. La timbale grave présente notamment des pics à 153 et 558 Hz. | Les modes de la peau et du fût disposent d’enveloppes indépendantes. Les deux bongos et les trois congas ont chacun leurs propres modes. |
| TR‑727, sifflets | Les deux attaques présentent un creux vers 13 ms et un second accent vers 22 ms. Le sifflet long remonte vers 2,88 kHz à 153 ms. | Un oscillateur modulé suit les trajectoires de fréquence et de pression de chaque sifflet avec une composante de souffle. |
| TR‑727, quijada et star chime | Sur la quijada, les maxima d’énergie se répètent à environ 22 ms d’intervalle. Sur le star chime, le pic à 8,17 kHz précède celui à 10,95 kHz. | La quijada articule ensemble les impacts et les résonances de la mâchoire. Les trois modes du star chime atteignent leur maximum à des instants distincts. |

Le moteur stocke des fréquences, des gains et des durées. Il calcule le signal des oscillateurs et des générateurs de bruit à chaque frappe. En mode Original, chaque source Roland redémarre avec la même excitation procédurale. La graine du déclenchement continue de piloter les variations d’horloge du convertisseur.

## 17. Première passe vers 80/100 sur le LM‑2 et la TR‑707

Le moteur recompilé a été comparé à `723c8e3` sur les 16 voix du LM‑2 et les 15 voix de la TR‑707. Les deux graines de validation, 3061 et 7951, ont été rendues à 44,1, 48, 88,2 et 96 kHz, en mode Original, à vélocité maximale et avec les mêmes WAV de référence que dans les sections 7 et 12.

| Voix | Avant | Après |
|---|---:|---:|
| LM‑2 Charleston ouvert | 68,58 | 74,86 |
| LM‑2 Ride | 74,52 | 75,62 |
| TR‑707 Tom aigu | 73,34 | 80,88 |
| TR‑707 Tom médium | 74,35 | 78,55 |
| TR‑707 Tom grave | 69,25 | 77,86 |
| **Moyenne LM‑2** | **77,64** | **78,10** |
| **Moyenne TR‑707** | **76,14** | **77,50** |

À 96 kHz, le LM‑2 passe de 77,63 à 78,04 et la TR‑707 de 76,78 à 78,16. La moyenne progresse aux quatre fréquences sur les deux machines. Le charleston ouvert reçoit une résonance amortie à 358 Hz distincte du bruit métallique. Les trois toms reprennent une descente de hauteur plus proche des prises et un niveau de résonances secondaires propre à chaque peau.

Sur le charleston ouvert, l’essentiel du gain vient de la détection du pic grave présent dans la référence. L’erreur d’enveloppe passe de 6,73 à 6,86 dB et l’erreur de T60 de 21,69 à 18,20 ms. L’écoute à niveau égal et les exports Android restent à vérifier.

Les essais de filtrage du charleston fermé et les réglages de la crash LM‑2 ont été écartés après validation. Les 86 autres presets produisent les mêmes échantillons flottants sur les cas comparés, à 48 et 96 kHz au minimum. La cible de 80 pour les deux machines reste à atteindre.

## 18. Deuxième passe sur le LM‑2 et la TR‑707

Le moteur recompilé a été comparé au moteur de la section 17 sur 31 voix et 248 cas en mode Original, à vélocité maximale. Les graines 2203 et 8513 ont été rendues à 44,1, 48, 88,2 et 96 kHz.

| Voix | Avant | Après |
|---|---:|---:|
| LM‑2 Charleston fermé | 69,99 | 72,76 |
| TR‑707 Charleston ouvert | 67,97 | 72,59 |
| TR‑707 Rimshot | 73,15 | 75,13 |
| TR‑707 Ride | 70,68 | 73,35 |
| **Moyenne LM‑2** | **77,87** | **78,04** |
| **Moyenne TR‑707** | **77,45** | **78,07** |

À 96 kHz, le charleston fermé LM‑2 passe de 66,12 à 70,91 après recalage du bruit, du filtre de reconstruction et de la résonance à 364 Hz. Le charleston ouvert TR‑707 gagne 7,97 points à 48 kHz et 1,64 à 96 kHz. Les candidats pour la crash LM‑2 et le clap TR‑707 ont été écartés. Les 87 autres presets produisent les mêmes échantillons flottants sur les cas comparés à 48 et 96 kHz au minimum.

Les neuf suites natives passent sous Windows et sur un Pixel 8 Pro avec un exécutable ARM64 autonome. Huit WAV PCM16 des voix modifiées, aux fréquences 48 et 96 kHz, donnent les mêmes scores à deux décimales sur le Pixel et sous Windows. Sept fichiers ont des échantillons identiques. Pour le charleston fermé à 96 kHz, l’écart maximal est de 99 unités PCM16. L’APK installé a été conservé.

## 19. Troisième passe sur la TR‑727

Les 15 voix Original ont été comparées au moteur de la section 18 avec les graines de validation 3989 et 8147 à 44,1, 48, 88,2 et 96 kHz, à vélocité maximale. La validation compte 120 comparaisons par version.

| Voix | Avant | Après |
|---|---:|---:|
| Cabasa | 75,00 | 76,24 |
| Maracas | 71,66 | 72,37 |
| Sifflet court | 72,72 | 73,42 |
| Sifflet long | 60,69 | 70,92 |
| Quijada | 70,10 | 71,12 |
| Star chime | 62,49 | 65,11 |
| **Moyenne TR‑727** | **74,66** | **75,76** |

Le WAV du sifflet long comporte encore une note vers 250 ms. La coupure de la source est passée de 186 à 266 ms, avec une trajectoire de hauteur et de pression prolongée. Le T60 synthétique passe de 88 à 182 ms pour une référence à 187 ms, et l’erreur d’enveloppe passe de 28,35 à 5,63 dB. Le réglage du star chime retarde le mode à 10,95 kHz de 113 à 145 ms et ajuste son amortissement. Les 85 autres presets produisent les mêmes échantillons flottants sur les cas comparés à 48 et 96 kHz au minimum. La moyenne progresse aux quatre fréquences et reste sous 80/100.

Les neuf suites natives passent sous Windows et sur le Pixel 8 Pro. Le test de lecture inversée vérifie la durée à partir de la coupure du preset. Les deux sifflets, la quijada et le star chime ont été rendus à 48 et 96 kHz avec l’exécutable ARM64 autonome, sans reconstruction de l’APK. Sept des huit WAV sont identiques aux rendus Windows. La quijada à 48 kHz obtient 70,63 sur le Pixel et 70,50 sous Windows, avec un écart maximal de 472 unités PCM16.

## 20. Quatrième passe sur le Kawai R‑100

Les 24 voix Original ont été comparées aux prises publiques de Denhaku et quatre voix ont également été vérifiées sur les WAV locaux `Ch3`. Le moteur de départ est celui de la section 19. Les graines 1657 et 5849 ont été rendues à 44,1, 48, 88,2 et 96 kHz, à vélocité maximale. Le tableau couvre 192 comparaisons par version sur le corpus public. [Prises R‑100 de Denhaku](https://www.denhaku.com/r_box/r100/r100.htm)

| Voix | Prises publiques avant → après | Prises locales avant → après |
|---|---:|---:|
| BD 2 | 61,72 → 64,51 | 63,18 → 61,69 |
| SD 2 | 46,79 → 61,20 | 55,92 → 53,93 |
| Charleston ouvert | 51,10 → 55,11 | 71,31 → 71,59 |
| China | 55,00 → 67,23 | |
| **Moyenne des 24 voix** | **64,67 → 66,06** | |

La moyenne publique progresse aux quatre fréquences. Sur le cas SD 2 à 44,1 kHz avec la graine 1657, le pic du corps passe de 285,77 à 176,43 Hz pour une référence à 176,34 Hz. Le T60 synthétique moyen descend de 500 à 420 ms, pour 912 ms dans la prise publique. La traîne de la China se rapproche de la cible, de 887 à 597 ms pour 576 ms dans le WAV. Les candidats pour la SD 1 ont été écartés. Les 87 autres presets produisent les mêmes échantillons flottants sur les cas comparés à 48 et 96 kHz au minimum.

Les neuf suites natives passent sous Windows et sur le Pixel 8 Pro. Les huit rendus PCM16 à 48 et 96 kHz des quatre voix modifiées donnent les mêmes scores à deux décimales sur le Pixel et sous Windows. Quatre fichiers sont identiques et l’écart maximal sur les autres est de 72 unités PCM16. Le Pixel a utilisé des exécutables ARM64 autonomes et l’APK installé a été conservé.

## 21. Cinquième passe sur l’Oberheim DMX

Les 19 presets appariés ont été comparés au moteur de la section 20 en mode Original, à vélocité maximale, avec les graines 2333 et 9187 à 44,1, 48, 88,2 et 96 kHz. Les 248 comparaisons par version utilisent le corpus mixte EPROM et WAV locaux de l’audit. Chaque preset compte une fois dans la moyenne. Les deux charlestons fermés restent sans référence appariée.

| Voix | Avant | Après |
|---|---:|---:|
| Tom médium | 66,74 | 73,79 |
| Tom grave | 65,13 | 73,35 |
| Crash | 60,31 | 61,59 |
| Shaker accentué | 60,54 | 62,43 |
| **Moyenne des 19 presets** | **70,10** | **71,07** |

Le T60 du tom médium passe de 599 à 293 ms pour une cible de 262 ms. Le tom grave passe de 314 à 289 ms pour une cible de 224 ms. Sur la crash, le score monte de 54,00 à 56,65 face à `CRASH.wav` et passe de 66,62 à 66,54 face à `DXCRASH.wav`. Pour le shaker accentué, `DXSHK.wav` passe de 65,81 à 70,35 et `SHAKE6B.wav` de 55,26 à 54,51. Les candidats pour le shaker normal et le clap ont été écartés. Les 87 autres presets produisent les mêmes échantillons flottants sur les cas comparés à 48 et 96 kHz au minimum. La moyenne progresse aux quatre fréquences et reste sous 80/100.

Les neuf suites natives passent sous Windows et sur le Pixel 8 Pro. Les huit rendus PCM16 à 48 et 96 kHz des quatre voix modifiées donnent les mêmes scores à deux décimales sur le Pixel et sous Windows. Sept fichiers sont identiques. La crash à 96 kHz présente un écart maximal de 264 unités PCM16. Les tests utilisent des exécutables ARM64 autonomes sur le Pixel, avec l’APK installé conservé.

## 22. Sixième passe sur le LinnDrum LM‑2

Les 16 voix Original du moteur issu de la section 21 ont été comparées à la nouvelle révision avec les mêmes WAV LinnDrum. Les deux graines de validation, 8461 et 1151, ont été rendues à 44,1, 48, 88,2 et 96 kHz à vélocité maximale, soit 128 comparaisons par version.

| Voix | Avant | Après |
|---|---:|---:|
| Bass Drum | 76,49 | 78,70 |
| Sidestick | 78,18 | 79,47 |
| Hand Clap | 68,79 | 69,94 |
| Crash | 70,44 | 71,08 |
| **Moyenne des 16 voix** | **77,98** | **78,31** |

La moyenne progresse aux quatre fréquences et atteint 78,67 à 96 kHz. Le kick réduit son erreur d’enveloppe de 15,77 à 13,20 dB. Le T60 de la crash passe de 2 232 à 2 129 ms pour une cible à 2 073 ms, avec une hausse de l’erreur d’enveloppe de 7,87 à 9,63 dB. Le clap recule de 0,84 point à 48 kHz, puis gagne 2,23 points à 88,2 et à 96 kHz. Le charleston fermé et la ride ont conservé leurs réglages. Les 87 autres presets produisent les mêmes échantillons flottants sur les cas comparés à 48 et 96 kHz au minimum. La moyenne reste sous la cible de 80/100.

Les neuf suites natives passent sous Windows et sur le Pixel 8 Pro. Les huit rendus PCM16 à 48 et 96 kHz donnent les mêmes scores à deux décimales sur les deux plateformes. Quatre fichiers sont identiques et l’écart maximal est de 540 unités PCM16 sur la crash à 48 kHz. Les mesures sur le Pixel utilisent des exécutables ARM64 autonomes, avec l’APK installé conservé.

## 23. Banques de samples Android DMX, DX et LM2

| Vérification | Résultat consigné |
| --- | --- |
| Ressources Oberheim | Les 28 WAV des ressources Android fusionnées correspondent octet par octet aux fichiers de `DMXDX.zip`. Les codes récupérés du tom et du charley DX correspondent aux images EPROM comparées, au signe du zéro près. Deux octets au début du kick DMX diffèrent de l’image comparée. |
| Ressources LinnDrum | Les 29 segments ROM concaténés dans les dix fichiers BIN correspondent au ZIP fourni. Les WAV du kick et du clap sont mono PCM16 à 44,1 kHz. Les 12 fichiers intégrés correspondent aux données des ressources Android fusionnées. |
| Rendu et régression | Les 10 tests ciblés passent sous JUnit avec les sources finales LM‑2 recompilées et les classes Android déjà compilées. Ils couvrent les 16 pads LM‑2, l’absence d’écrêtage au rendu par défaut, l’accordage et la durée du charley, la récupération des codes Oberheim, le partage DX et les banques Roland. |

Pour reproduire les tests ciblés à partir d’un checkout propre, exécuter la commande suivante. Lors de la validation de la LM‑2, la dernière correction de gain a été vérifiée directement avec Kotlin et JUnit après les tests Gradle de la révision précédente.

```powershell
.\gradlew.bat :app:mergeDebugJavaResource :app:testDebugUnitTest --tests com.dedanche.sp404companion.OberheimSampleBankTest --tests com.dedanche.sp404companion.LinnDrumSampleBankTest --tests com.dedanche.sp404companion.VintageRolandKitsTest
```

Les nouvelles banques attendent une écoute sur téléphone et une nouvelle comparaison perceptive ou chiffrée avec les références.

## 24. Banque E-mu SP-12 (EPROMs usine 12 bits) et audit `[TWK]`

| Vérification | Résultat consigné |
| --- | --- |
| Intégrité des EPROMs SP-12 | Les 6 fichiers de 32 768 octets (`SP12LS12.bin`, `SP12LS34.bin`, `SP12MS1.bin`–`SP12MS4.bin`) embarqués dans `app/src/main/resources/old/sp12/` correspondent aux empreintes SHA-256 de l'archive d'usine fournie. |
| Décodage 12 bits pair/impair | Test de régularité sur les zones lisses (`Tom 1`) : dérivée seconde moyenne `d2 = 5,672` avec `even=lo / odd=hi`, contre `7,769` en 8 bits seuls et `13,305` avec nibbles inversés ; audit des 11 formes d'onde uniques sans chevauchement ni troncature (5 zéros initiaux confirmés). |
| Tests unitaires ciblés | Exécution réelle de `VintageRolandKitsTest`, `DrumulatorSampleBankTest`, `LinnDrumSampleBankTest` et `Rx5SampleBankTest` après l'audit `[TWK]` (`DEC 10%–100%` sur les 24 voix SP-12 et libellé `26kHz` Drumulator) : **`BUILD SUCCESSFUL`**. |

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.dedanche.sp404companion.VintageRolandKitsTest --tests com.dedanche.sp404companion.DrumulatorSampleBankTest --tests com.dedanche.sp404companion.LinnDrumSampleBankTest --tests com.dedanche.sp404companion.Rx5SampleBankTest --no-daemon --offline
```

L'écoute sur appareil Android pour les nouvelles banques (dont la SP-12) reste à effectuer.
