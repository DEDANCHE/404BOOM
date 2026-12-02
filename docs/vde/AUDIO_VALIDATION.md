# VintageDrumEngine (VDE) — Rapport de Validation Technique & Audio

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

Aucun enregistrement propriétaire n'étant embarqué dans le dépôt, la validation contre une banque matérielle DMX / LM-2 / R-100 locale s'exécute en 3 commandes :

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
