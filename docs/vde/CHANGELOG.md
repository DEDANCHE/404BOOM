# Vintage Drum Engine — CHANGELOG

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
