# Vintage Drum Engine — Documentation API Portable (C++17 & C ABI)

## 1. Objectif de portabilité
Le cœur DSP dans `app/src/main/cpp/vde/` ne dépend d'aucune bibliothèque externe (uniquement la STL C++17 sans allocation temps réel). Deux façades sont exposées :
- **API C++17** (`src/engine/VintageDrumEngine.hpp`) : intégration directe dans JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2 ou applications standalone (incluant `triggerCustomPresetDirect()` pour le rendu de presets modifiés en calibration hors ligne).
- **API C ABI** (`include/vde/vde_c_api.h`) : liaison FFI universelle (JNI Android, Python `ctypes`, Rust, Swift, C) exposant 18 fonctions stables.

## 2. Cycle de vie temps réel (C ABI)
```c
#include "vde/vde_c_api.h"

vde_engine_t* eng = vde_create(48000.0f);
vde_set_mode(eng, VDE_MODE_ORIGINAL);

// Enregistrement lock-free (thread UI / MIDI)
vde_trigger(eng, /*presetId=*/0, /*velocity=*/0.95f, /*pan=*/0.0f, /*seed=*/12345u);

// Callback audio temps réel (0 alloc, 0 mutex, 0 exception)
float left[256], right[256];
vde_process_stereo(eng, left, right, 256);

vde_destroy(eng);
```

## 3. Garanties temps réel
- Toutes les structures internes (32 voix, buffers de reverse préalloués, file SPSC, états de filtres/résonateurs) sont allouées une seule fois dans `vde_create()` / le constructeur C++.
- `vde_process_stereo()` / `Engine::process()` :
  - aucune allocation dynamique (`new`/`malloc`),
  - aucun `std::mutex` ni verrou bloquant,
  - aucune exception (`noexcept`),
  - protection matérielle contre les nombres dénormalisés (`DenormalGuard` FTZ/DAZ) et garde `NaN`/`Inf` en sortie.
- Fréquences d'échantillonnage supportées : **44 100 Hz, 48 000 Hz, 88 200 Hz, 96 000 Hz** (reconfiguration sûre via `vde_set_sample_rate`).

## 4. Intégration embarquée (Daisy Seed / Korg logueSDK v2)
- Définir `VDE_MAX_VOICES` (défaut `32`, réductible à `8` ou `12` sur MCU Cortex-M7) et `VDE_DEFAULT_MODE_BUDGET` (défaut `12`, nombre adaptatif de modes modaux par voix) à la compilation pour ajuster l'empreinte RAM et CPU sans modifier le code source.
- Inspection de presets et macros de style Modern Mode exposés en C ABI : `vde_get_preset_family()`, `vde_get_preset_choke_group()`, `vde_set_modern_style()` (**`0=None, 1=Trap, 2=Drill, 3=Hoodtrap, 4=Phonk, 5=BoomBap, 6=Dancehall90s`**).
- Paramètres scalaires compacts additionnels dans `DrumPreset` (`PresetTypes.hpp`) : `melEqDb[10]` (`MelFormantEq`), `tiltHz`/`tiltStartDb`/`tiltEndDb`/`tiltTauMs` (`DynamicSpectralTilt`), `envT0..3Ms`/`envDb0..3` (`PiecewiseLogContour`), `postHpfHz`, `cymbalRingMix` (ring-mod bronze par paires `< 20.5 kHz`) et `cymbalPlateMix` (`BronzePlateDispersion` 4 all-pass Schroeder). Tous les résonateurs modaux (`SecondOrderResonator`) utilisent des pôles en `double` pour une parité exacte de `44.1` à `96 kHz`.
