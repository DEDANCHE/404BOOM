# Vintage Drum Engine — CHANGELOG

> Les changements globaux de 404BOOM (genres, refactor multi-module, preview audio, USB, TR-Xs et UI) sont maintenant consignés dans le [changelog racine](../../CHANGELOG.md). Ce fichier reste consacré au moteur `[OLD]` / VDE.

## 2026-12-07 — Intégration avec la refonte globale

- Le sélecteur `[OLD]` propose de nouveau `ANY` à la racine tout en conservant séparément le genre concret résolu.
- Les 10 banques de samples restent inchangées par la curation des moteurs de synthèse.
- Les exports de pattern SP-404 utilisent désormais une transaction `.PART` / `.BAK` avec vérification et restauration ; les anciennes données `[OLD]` ne sont pas modifiées.
- `[MLT]` reste regroupé par instrument. `[OLD]`, `[CHP]`, `[SFX]` et `[ENG3]` ne partagent pas la liste curée des moteurs `[VA]`/`[808]`/`[FM]`/`[MDL]`/`[ADD]`.

## 2026-12-06 / 2026-12-07 — 10 machines de samples dans `[OLD]`, banque E-mu SP-12 embarquée & audit `[TWK]`

- **Extension à 10 machines de samples dans `[OLD]`** :
  - Ajout des banques embarquées **Roland TR-707**, **Roland TR-727**, **Roland TR-505**, **Casio RZ-1**, **SCI Drumtraks**, **E-mu Drumulator** (6 banques usine µ-law), **Yamaha RX5** (6 banques cartouches `WRC01A`–`WRC04`) et **E-mu SP-12**, avec profils DAC/VCF matériels (`VintageDacDsp` et filtrage dynamique TPT anti-souffle sur toms/timbales).
  - Nettoyage des menus de genres : `Drumulator`, `RZ-1`, `TR-505` et `SP-12` n'exposent que leurs banques de samples usine (les anciens codes de partage conservés via `VintageDrumSynth.normalizeGenre()`).
- **Ajout de l'E-mu SP-12 (1985) en mode samples uniquement (`Sp12SampleBank.kt`)** :
  - Intégration des 6 EPROMs usine de 32 Ko (`SP12LS12.bin`, `SP12LS34.bin`, `SP12MS1.bin`–`SP12MS4.bin`) dans `app/src/main/resources/old/sp12/`.
  - Décodage 12 bits linéaire à `26 042 Hz` (nibbles LSB pair/impair et lecture du répertoire ROM), rendu DAC/SSM2044 par famille de voix, groupe de mute `1` sur les hi-hats, et 2 kits complets de 16 pads (`Factory Kit A (1985)` acoustique et `Factory Kit B (E-Drums)`) couvrant les **24 sons usine** (IDs `388..411`), sans mode moderne ni fallback de synthèse.
- **Audit des contrôles `[TWK]` & correctifs** :
  - **E-mu SP-12** : activation du paramètre `DEC` (`10%–100%`, `DECAY_MIN = 0.10f..1.0f`) sur **toutes les 24 voix** (`isSp12Voice` dans `VintageDrumSynth.kt`, `AsciiPadTweakBar.kt`, `PadTweakEngine.kt`) en complément de `TUNE ±12 st` et `VOL`, avec télémétrie `SP-12 12B · 26kHz · TUNE ±12ST · DEC`.
  - **E-mu Drumulator** : correction du libellé de télémétrie dans `PadDisplayFormatters.kt` de `32kHz` vers `26kHz` (`DRUMULATOR 8B µ-LAW · 26kHz`).
- **Vérification** : suite Gradle `.\gradlew.bat :app:testDebugUnitTest` sur `VintageRolandKitsTest`, `DrumulatorSampleBankTest`, `LinnDrumSampleBankTest` et `Rx5SampleBankTest` — **`BUILD SUCCESSFUL`**.

## 2026-12-04 — Banques de samples dans `[OLD]`

- **Sélecteur de machines**. `[MACHINE]` charge directement les banques usine DMX et LM‑2. Les modes de genre ainsi que les banques DX, R‑100, TR‑707 et TR‑727 restent lisibles à partir des kits sauvegardés et des codes de partage.
- **Clap DMX**. Le pad 04 des nouveaux kits utilise le fichier fourni `CLAP.w64`, un WAV mono 16 bits à 24 kHz. Les recettes de kits existantes conservent leur clap.
- **Genres des banques de samples**. Le menu affiche **Original** pour DMX, DX et LM‑2, accompagné de Trap, Drill, Hoodtrap, Phonk et Boom Bap. Les styles ajustent les niveaux et les commandes de hauteur disponibles, ainsi que la durée du charley fermé LM‑2. Les grooves et BPM suivent les styles de la TR‑707. Les noms de genre sauvegardés avec `_SAMPLES` restent valides.
- **Oberheim DMX et DX**. Ajout de 16 pads DMX et 12 pads DX à partir des 28 WAV mono de `DMXDX.zip`. Le moteur récupère les codes EPROM 8 bits, les décode avec l’AM6070, puis rééchantillonne à la fréquence de sortie. Les quatre pads vides de la DX sont conservés dans le partage de kits. [PR #33](https://github.com/DEDANCHE/404BOOM/pull/33)
- **LinnDrum LM‑2**. La nouvelle banque de 16 pads assemble les ROM fournies et deux prises audio LinnDrum pour le kick et le clap. Le réglage de hauteur suit les commandes de la machine, avec caisse claire et sidestick liés, toms et congas indépendants. Le charley fermé dispose de son réglage de durée. Une marge de niveau évite l’écrêtage dû au rééchantillonnage. [PR #34](https://github.com/DEDANCHE/404BOOM/pull/34)
- **Interface et export**. Les commandes de préécoute, Vault et file d’attente ainsi que le vumètre sont regroupés dans `[TWK]`. Les anciens kits DMX et LM‑2 restent lisibles. En mode `[STR]`, les WAV de ces banques placent chaque pad au centre.
- **Vérification**. Les 10 tests JUnit ciblés passent sur le code final LM‑2, Oberheim et Roland. Les ressources audio Android ont été contrôlées. L’écoute de ces banques sur téléphone reste ouverte. [Rapport de validation](AUDIO_VALIDATION.md#23-banques-de-samples-android-dmx-dx-et-lm2)

## [0.9.0] — Passe 9 : Modélisation Cymbales Bronze Plate, Parité Modale 96 kHz & `[OLD]` dans `[ENG3]` (2026-12-02)
### Ajouté / Modifié
- **DSP Cymbales Bronze Plate (`Oscillators.hpp`, `WaveguideAndReverb.hpp`, `DrumVoice.hpp`, `PresetTypes.hpp`)** :
  - `MetallicBank` : abaissement du clamp de ratio `0.25f → 0.10f` (restauration des modes plaque 366–380 Hz des cymbales LM-2), ancrage de l'anti-aliasing FM/pulse sur `f / 48000.0f` (parité 48/96 kHz), et ajout de la **ring-modulation bronze par paires** (`cymbalRingMix`, strictement band-limitée `< 20.5 kHz`, 15–28 partiels inharmoniques supplémentaires).
  - `BronzePlateDispersion` : diffuseur 4 étages all-pass Schroeder en cascade à délais premiers (`2.83 / 4.57 / 6.91 / 9.83 ms`, `CircularDelayLine<1024>`, zéro heap, invariant 44.1–96 kHz) avec séparation impact baguette direct vs halo de plaque (`cymbalPlateMix`).
  - HPF cymbale Crash/Ride passé en **2 pôles 12 dB/oct doux (95–220 Hz)** pour préserver le corps bas-médium naturel (20–250 Hz) des enregistrements EPROM sans modifier le HPF 24 dB/oct des Hi-Hats.
- **Parité 96 kHz des résonateurs modaux (`Resonators.hpp`)** :
  - Passage de `SecondOrderResonator` en précision `double` interne avec plafond de pôle relevé (`0.99995f → 0.999995`), corrigeant la troncature du T60 modal à `1.44 s` à 96 kHz (`dt60` ramené de `381 ms` à `3.5 ms`, parité 48k/96k `77.4 → 88.3`).
- **Calibration des 8 Crash & Ride (`DmxPresets.hpp`, `Lm2Presets.hpp`, `R100Presets.hpp`)** :
  - Moyenne compilée des 8 Crash & Ride portée à **`68.18 / 100` (48 kHz)** et **`65.98 / 100` (96 kHz)** (`DMX Ride Soft 75.98 / 73.65`, `LM-2 Ride 70.83 / 68.44`, `R-100 Ride 1 70.68 / 69.55`, `R-100 Crash 1 62.90 / 63.75`) ; moyenne globale 50 paires `[OLD]` : **`73.72 / 100` (48 kHz)** | **`72.16 / 100` (96 kHz)** ; `vde_tests.exe` **9/9 PASS** (`-Wall -Wextra -Werror`).
- **Intégration `[OLD]` dans `[ENG3]` (`DrumHitBank.kt`)** :
  - Ajout de la source `"OLD"` dans `[BD]` (Kicks DMX/LM-2/R-100), `[SN]` (Snares DMX/LM-2/R-100), `[CB]` (Cowbells DMX/LM-2/R-100 + R-100 Agogo Low/High) et `[HH]` (Closed & Open HH DMX/LM-2/R-100) en Original et tous les styles Modern, avec génération métadonnées-seules sans surcoût au roll (`KitShaper.shapeKit` rend uniquement les pads retenus).

## [0.8.0] — Passe 8 : Parité Bruit/Transitoire 96 kHz & Fidélité Physique DMX / LM-2 (2026-12-02)
### Corrigé / Calibré
- **Parité 96 kHz bruit & transitoires (`NoiseGenerators.hpp`, `DrumVoice.hpp`)** :
  - Normalisation PSD `srNoiseScale_ = sqrt(sr / 48000)` + LPF air `20.5 kHz` sur `bands_[2]` lorsque `sr > 52 kHz` pour éliminer le repliement ultrasonique (24–48 kHz) dans les horloges ZOH 20–32 kHz ; `srImpulseScale_ = sr / 48000` sur `clickImpulse`.
  - Abaissement du plancher HPF cymbales et excitation dédiée des modes de cloche (`bellMode`).
- **Reconstruction fidélité physique de 12 voix DMX & LM-2 (`DmxPresets.hpp`, `Lm2Presets.hpp`)** :
  - Verrouillage physique des attaques (`0.45–0.50 ms` sur les 6 Toms DMX/LM-2, `0.55–0.70 ms` sur Rides/OHH, `2.2–2.5 ms` sur Crashes ; `envT0Ms = 0, envDb0 = 0`) supprimant tout effet de fade-in artificiel.
  - **DMX Open HH** corrigé de `48.11` à **`71.91`** à 96 kHz (`69.77` confirmé sur export Android réel).

## [0.7.0] — Passe 7 : Calibration Option C (`[OLD]` + `[VA]`), Styles Modernes par Machine & `90's Digital Dancehall` (2026-12-01 / 2026-12-02)
### Ajouté / Modifié
- **Sous-menus par machine (`[ENG2] -> [OLD]`)** :
  - Organisation du sélecteur `VintageDrumGenre` par machine (**Oberheim DMX 81**, **LinnDrum LM-2 82**, **Kawai R-100 86**) avec mode Original et **6 styles Modern** dédiés par machine.
- **Briques DSP Option C (100 % sans samples, zéro heap)** :
  - C++17 `[OLD]` (`TptFilters.hpp`, `Envelopes.hpp`, `DrumVoice.hpp`, `PresetTypes.hpp`) : `MelFormantEq` (10 bandes espacées Mel à 0 dB DC exact), `DynamicSpectralTilt`, `PiecewiseLogContour` (4 nœuds log-dB), `postHpfHz` par preset, et parité de graine PRNG dans `triggerCustomPresetDirect`.
  - Kotlin `[VA]` (`VaRenderSupport.kt`, `VaVoiceRenderer.kt`) : `VaColorContourShaper` et 32 profils calibrés `VaMachineColorProfiles` sans casser la sérialisation `DrumPatch` (**`8X8` = `81.87 / 100`**, **`9X9` = `72.52 / 100`**).
- **Styles Modernes différenciés par machine + 6e style `90's Digital Dancehall` (`styleId = 6` / `DH90`, 94 BPM)** :
  - `withStyleOverlay(style, family, machine, choke)` dans `PresetTypes.hpp` couvrant les 8 familles de voix et les 3 machines ; ajout de `ModernStyle::Dancehall90s = 6` dans `Types.hpp`, `PresetTypes.hpp`, `VintageDrumEngine.hpp`, `DrumVoice.hpp`, `VdeCApi.cpp`, `VintageDrumJni.cpp`, `main.cpp`, `vde_tests.cpp`, `VintageDrumSynth.kt` (`DMX_DANCEHALL_90S`, `LM2_DANCEHALL_90S`, `R100_DANCEHALL_90S`, label `"DH90"`) et `AsciiGrooveSequencer.kt` (`DANCEHALL_90S_GROOVE`).
  - Vérification complète : Gradle `testDebugUnitTest` **35 suites / 255 tests / 0 échec**, C++ `vde_tests.exe` **9/9 PASS**, build APK `:app:assembleDebug` OK.

## [0.6.0] — Passe 6 (2026-12-01)
### Ajouté / Corrigé & Vérifié en local
- **Suite de tests C++17 autonome (`app/src/main/cpp/vde/tests/vde_tests.cpp`)** :
  - 9 suites complètes compilées avec `-std=c++17 -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion -Werror -fno-exceptions -fno-rtti` (0 warning) en Release (`-O2`) et sous **UndefinedBehaviorSanitizer** (`-fsanitize=undefined`, 0 UB) : **9/9 PASS**.
  - Preuve formelle **0 allocation temps réel** via hook global `::operator new` sur toute la chaîne contrôle lock-free + callback `processStereo` (Original, Modern, Reverse, Morph, Layer, Choke, 32 voix).
  - Couverture des 61 presets × 4 sample rates (`44.1 / 48 / 88.2 / 96 kHz`), déterminisme bit-exact, polyphonie 32 voix / voice stealing / stress test / entrées hostiles (`NaN`/`Inf`/`NULL`/hors bornes), et des **18 fonctions C ABI**.
- **Benchmark CPU & empreinte RAM (`app/src/main/cpp/vde/benchmarks/vde_bench.cpp`)** :
  - Mesures locales réelles (emprise mémoire statique + 12 scénarios 1 à 32 voix à 48 kHz et 96 kHz, export JSON `--json`).
- **Correctifs issus des tests locaux** :
  - `CompandingDac.hpp` : cast explicite `static_cast<unsigned int>(biased)` pour zéro warning `-Wsign-conversion` sous `-Werror`.
  - `VdeCApi.cpp` : `vde_get_preset_name()` retourne désormais `nullptr` hors bornes `[0..60]` (aligné sur `-1` des autres accesseurs C ABI et sur la garde `VintageDrumJni.cpp`).
  - `optimize_preset.py` : `np.clip(cma_x, lo, hi)` avant Powell pour éliminer l'`OptimizeWarning` flottant aux bornes.
- **Validation audio & documentation (`docs/vde/AUDIO_VALIDATION.md`)** :
  - Rapport transparent contenant exclusivement les résultats réellement mesurés localement (`vde_tests`, `vde_tests_ubsan`, `vde_bench`, 61 presets `vde_render` 48 vs 96 kHz, `analyze_drum.py`, `validate_audio.py`, ABX et `optimize_preset.py`).

## [0.5.0] — Passe 5 (2026-12-01)
### Ajouté
- **CLI C++17 hors-ligne (`app/src/main/cpp/vde/tools/renderer/main.cpp`)** :
  - Exécutable autonome `vde_render` sans dépendance externe (WAV PCM 16-bit mono/stéréo, `--list`, `--preset`, `--batch-all`, `--sr`, `--mode`, `--style`, `--vel`, `--pan`, `--seed`, `--duration`, `--bypass-electronics`, `--param id=val`, `--override-json`).
- **Suite Python d'analyse, calibration & validation (`tools/vde/`)** :
  - `analysis/analyze_drum.py` : analyse acoustique multi-résolution (FFT/STFT, onset, attaque 10–90 %, crête, T60 Schroeder, top 8 pics modaux + ratios/amplitudes/phases/T60, trajectoire de pitch drop, 4 bandes spectrales, ratio tonal/bruit et bruit de queue → JSON compact, 0 dump de forme d'onde).
  - `optimization/optimize_preset.py` : optimiseur 3 étapes (**Differential Evolution** + **CMA-ES** autonome NumPy + **Powell** local) sur 14 paramètres DSP scalaires compacts uniquement, perte multi-résolution STFT pondérée A (log + linéaire) + enveloppe + transitoire précoce, protocole anti-double-application `--bypass-electronics`.
  - `comparison/validate_audio.py` : comparateur WAV à **15 métriques objectives** (`lsd_db`, `mel_distance_db`, `centroid_err_hz`, `rolloff85_err_hz`, `bandwidth_err_hz`, `flatness_err`, `env_rmse_db`, `attack_err_ms`, `crest_err_db`, `t60_err_ms`, `f0_err_cents`, 4 bandes d'énergie) + score perceptif composite `0..100` (`compare` & `compare-batch`), générateur de packs d'écoute aveugle **ABX** égalisés RMS / crête ≤ -1 dBFS (`abx-generate`) et notation binomiale exacte unilatérale (`abx-score`).
  - `tools/vde/README.md` : documentation complète de la chaîne hors-ligne et du protocole anti-double-application.

## [0.4.0] — Passe 4 (2026-12-01)
### Ajouté / Modifié
- **Bridge natif C++17 / Android JNI (`app/src/main/cpp/`)** :
  - `VintageDrumJni.cpp` : pont JNI complet (`nativeRenderPreset` PCM16 + `nativeRenderPresetFloat` Float32 natif 48/96 kHz + gardes `ExceptionCheck`) compilé avec `VdeCApi.cpp` directement dans `libboom_audio.so` (`CMakeLists.txt`).
  - `NativeVdeAudio.kt` : chargement sûr de `libboom_audio` (exécution 100 % C++17 natif sur Android, fallback JVM sans samples pour les tests unitaires hôtes).
- **Intégration 404BOOM (`[ENG2] -> [OLD]`)** :
  - `VintageDrumSynth.kt` : `VintageDrumGenre` (10 banques : DMX 81, LM-2 82, R-100 86, Mixed Vintage, Trap, Drill, Hoodtrap, Phonk, Boom Bap, Wildcard), `VintageDrumPatch`, miroir 1-à-1 des 61 presets, support natif `OfflineRenderRate.current` (48/96 kHz), rendu Float32 direct pour l'export 24-bit/32-bit float, et disposition 16 pads alignée sur `AsciiGrooveSequencer`.
  - `EngineTab.OLD` (`tabId = 31`, `storagePrefix = "vintageDrum"`) câblé dans `KitGenerator`, `KitShaper`, `SynthAudioCommon` (ancrage mono sub Kick), `AsciiGrooveSequencer` (grooves adaptés par machine/style), `PadPatchStorage`, `RestoredAppSnapshot`, `LocalKitStorage`, `KitShareCodec` (`"OLD"` dans `VALID_ENGINE_TAGS`), `Sp404UsbBankExporter` (`"OLD"`), `ViewModelCollectorAndGroove`, `GeneratorUiState`, `PadDisplayFormatters`, `PadTweakEngine`, `ViewModelKitRolling`, `ViewModelExportAndBatch`, `ViewModelVaultAndShare` et `RandomPadGeneratorViewModel`.
  - **Interface `[ENG2]`** : `[SFX]` remplacé par **`[OLD]`** dans `AsciiGeneratorScreen.kt` (les classes `Sfx2` restent préservées en interne pour rétrocompatibilité des vaults/sessions sauvegardés) ; puces interactives `[VOX]`, `[ORIG/MOD]`, `[STY]` et `[REV]` dans `AsciiPadTweakBar.kt` ; modal de choix machine/style et titre d'export dans `AsciiPickerModals.kt`.

## [0.3.0] — Passe 3 (2026-12-01)
### Ajouté
- **Presets & profils machines (`src/presets/` & `src/machines/`)** :
  - `PresetTypes.hpp` : structure compacte `DrumPreset` (0 sample / 0 PCM), `ModernParams` (28 paramètres), macros de styles `ModernStyle` (**Trap, Drill, Hoodtrap, Phonk, Boom Bap**) et `morphPresets()`.
  - `DmxPresets.hpp` : **21 presets Oberheim DMX (1981)** (IDs 0..20, 3 paliers VCA Soft/Med/Accent, choke HH/Cymbal).
  - `Lm2Presets.hpp` : **16 presets LinnDrum LM-2 (1982)** (IDs 21..36, CV dynamique CEM3320 sur Bass/Toms/Congas, LPF 2 pôles sur Snare/Hats/Cymbals/Perc).
  - `R100Presets.hpp` : **24 presets Kawai R-100 (1986/1987)** (IDs 37..60, inventaire complet 8 banques × 3 sons, micro-réverb gatée 80s sur BD 2 / SD 2 / Handclap).
  - `PresetRegistry.hpp` : registre statique unifié sans allocation (61 presets).
- **8 modèles de voix hybrides (`src/voices/DrumVoice.hpp`)** :
  - Kick, Snare, Tom/Conga, Hi-Hat/Ride/Crash/China, Clap, Metallic/Cowbell/Agogo, Shaker/Cabasa/Tambourine et Wood/Rimshot/Sidestick/Timbale/Claves.
  - Mode **Original** historique intact + **Modern Mode** complet (`±48` st avec suivi de pitch sur bruit spectral 3 bandes, glide, ADSR + sustain Drill/Trap, pitch env, transient shaper asservi à `attackMs`, damping HF sur bruit, balances modal/harmonique/FM/bruit, largeur stéréo mono-compatible sur signaux secs hors Kick, **Reverse** temps réel sans allocation à fondu non-chevauchant, anti-clic 1,2 ms sur voice stealing, `envelopeEstimate_` invariant en SR + plafond de sécurité 12 s, choke 8 ms, mise à jour live sans clic).
- **Moteur polyphonique 32 voix & C ABI (`src/engine/`)** :
  - `VintageDrumEngine.hpp` : 32 voix préallouées, file SPSC lock-free 256 événements (retour `bool`), rejet sûr des `presetId` hors plage, voice stealing intelligent, choke hardware, layering equal-power sans auto-choke, morphing complet (`arePresetsMorphCompatible()` + électronique/Q/collisions/waveguide), budget modal CPU adaptatif, `DenormalGuard` FTZ/DAZ et limiteur master transparent.
  - `VdeCApi.cpp` : implémentation complète des 18 fonctions de `include/vde/vde_c_api.h` avec validation stricte des bornes (`-1` sur métadonnées hors plage).

## [0.2.0] — Passe 1 + Passe 2 (2026-12-01)
### Ajouté
- **Documentation (`docs/vde/`)** :
  - `RESEARCH.md` : étude documentée et sourcée des Oberheim DMX (1981), LinnDrum LM-2 (1982) et Kawai R-100 (1986/1987) avec étiquetage strict `[DOCUMENTÉ]` / `[MESURÉ]` / `[ESTIMÉ]` / `[INCONNU]`.
  - `ROADMAP.md`, `API.md`, `CHANGELOG.md`, `app/src/main/cpp/vde/README.md`, `app/src/main/cpp/vde/LICENSE`.
- **Core temps réel C++17 (`app/src/main/cpp/vde/src/core/` & `include/vde/vde_c_api.h`)** :
  - Types fondamentaux, constantes multi-fréquences (44.1 / 48 / 88.2 / 96 kHz), garde FTZ/DAZ (`DenormalGuard`), protection `NaN`/`Inf`, `analogSaturate()` à gain petit-signal unitaire.
  - PRNG déterministe `DeterministicRng` (XorShift64*), `ParamSmoother`, `LockFreeRingBuffer` SPSC (`std::is_trivially_copyable` + `approxSize()`), `PreallocatedBuffer` et `CircularDelayLine` (convention exacte $z^{-d}$).
  - ABI C `vde_c_api.h` enrichie : `vde_get_preset_family()`, `vde_get_preset_choke_group()`, `vde_set_modern_style()`.
- **Briques DSP hybrides (`app/src/main/cpp/vde/src/dsp/`)** :
  - Oscillateurs protégés `clampSampleRate`/`NaN`, FM 2-op, banque métallique inharmonique (`oscillators/Oscillators.hpp`).
  - Résonateurs modaux IIR 2e ordre à frappe analytique exacte (amplitude crête $A$ exacte dès 20 Hz sans explosion $1/\sin\omega$) et normalisation résonante unitaire $b_0=(1-r^2)\sin\omega$ rendant `CoupledResonatorPair` prouvablement BIBO stable (`resonators/Resonators.hpp`).
  - Filtres TPT/ZDF SVF, 1-pôle TPT et ladder 4 pôles non-linéaire type CEM3320 avec cache de coefficient `G` et gain passband unitaire (`filters/TptFilters.hpp`).
  - Enveloppes exponentielles, ADSR protégée `NaN`, enveloppe pitch non-linéaire (court-circuit `std::pow` une fois stabilisée), multi-impulsions clap robuste aux offsets non triés (`envelopes/Envelopes.hpp`).
  - Bruit blanc/rose (Kellet avec flush dénormalisés), bruit spectral dynamique 3 bandes initialisé par défaut et collisions stochastiques bornées/invariantes en SR (`noise/NoiseGenerators.hpp`).
  - Banque modale adaptative avec garde Nyquist et `hfDamp` protégé pour sous-modes (`modal/ModalBank.hpp`), synthèse additive à mute temporaire au-dessus de Nyquist (`additive/AdditiveBank.hpp`), shaper spectral 3 bandes (`spectral/SpectralShaper.hpp`), guide d'ondes compensé en retard et micro-réverbération procédurale FDN 4 lignes avec tap stéréo mono-compatible sans annulation (`physical/WaveguideAndReverb.hpp`).
- **Émulation électronique vintage dédiée (`app/src/main/cpp/vde/src/dsp/electronics/`)** :
  - `CompandingDac.hpp` : loi AM6070 µ-255 15 segments exacte (zéro exact au silence, DNL de corde + INL continue + erreur zéro-crossing bipolaire), quantification 12-bit non-linéaire R-100 continue (sans discontinuité à ±0,5) et bit depth variable Modern Mode avec cache de niveaux.
  - `ClockAndZoh.hpp` : émulation d'horloge variable par voix avec maintien d'ordre zéro (ZOH), latch immédiat du premier transitoire (`n=0`) à espacement exact, jitter RC invariant en fréquence d'échantillonnage (44.1/48/88.2/96 kHz), mise à jour temps réel sans clic (`setClockHz`) et cadencement du DAC strictement sur les fronts d'horloge.
  - `MachineElectronics.hpp` : circuits dédiés `DmxElectronics` (pre-DAC soft-limit + AM6070 + CEM3320 à coefficient `G` mis en cache + CEM3360 3 paliers d'accent), `Lm2Electronics` (CEM3320 4 pôles à CV transitoire `std::exp` sur Bass/Toms/Congas vs LPF analogique 2 pôles 12 dB/oct sur Snare/Hats/Cymbals/Perc) et `R100Electronics` (32 kHz + 12-bit non-linéaire + LPF Butterworth 4 pôles + présence 3,6 kHz asservie à la coupure), bruit de fond analogique asservi à l'activité (`NoiseFloorGate`), `updateLiveConfig()` temps réel et `calibrationBypassElectronics`.
