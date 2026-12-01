# Vintage Drum Engine (`[OLD]` dans 404BOOM) — ROADMAP

> Moteur DSP C++17 sans samples émulant Oberheim DMX (1981), LinnDrum LM-2 (1982) et Kawai R-100 (1986), intégré dans 404BOOM sous `[ENG2] -> [OLD]` (remplaçant `[SFX]` dans l'interface) et utilisable en bibliothèque C++17 portable autonome.

## État des passes

| Passe | Contenu principal | Statut |
|---|---|---|
| **Passe 1** | Recherche documentaire (`RESEARCH.md`, `ROADMAP.md`, `API.md`, `CHANGELOG.md`), CMake portable `app/src/main/cpp/vde/`, cœur temps réel `src/core/` et briques DSP hybrides `src/dsp/` | **Terminé** |
| **Passe 2** | Émulation électronique dédiée (`CompandingDac` AM6070 µ-255 + 12-bit R-100, `ClockAndZoh`, `DmxElectronics`, `Lm2Electronics`, `R100Electronics`) | **Terminé** |
| **Passe 3** | 8 modèles de voix hybrides (`src/voices/`), 61 presets Original Mode (21 DMX, 16 LM-2, 24 R-100), Modern Mode complet (Trap/Drill/Hoodtrap/Phonk/Boom Bap), moteur polyphonique 32 voix (`src/engine/`) et `VdeCApi.cpp` | **Terminé** |
| **Passe 4** | Intégration native dans 404BOOM : `VintageDrumJni.cpp`, `NativeVdeAudio.kt`, `VintageDrumSynth.kt`, onglet `[OLD]` dans `[ENG2]` (désactivation UI de `[SFX]`), tweaks `[VOX]/[ORIG|MOD]/[STY]/[REV]`, stockage/Vault/Share/export SP-404 & TR-Xs | **Terminé** |
| **Passe 5** | CLI `vde_render` + outils Python hors ligne (`analyze_drum.py`, `optimize_preset.py` DE/CMA-ES/local, `validate_audio.py` 15 métriques + A/B & ABX) | **Terminé** |
| **Passe 6** | Suite de tests C++ (unitaires, stabilité, déterminisme, 0-alloc, polyphonie, stress, UBSan), `vde_bench` (CPU/RAM), validation sonore (`AUDIO_VALIDATION.md`) & audit final | **Terminé** |

## Contraintes non négociables
- **0 sample / 0 ROM / 0 WAV embarqué / 0 reconstruction déguisée.**
- **Temps réel strict** : 0 allocation, 0 mutex, 0 exception, 0 appel bloquant dans le callback audio.
- **Portabilité** : cœur C++17 sans dépendance externe (`vde_c_api.h` prêt pour JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2, Android JNI, Windows, Linux, macOS).
- **Transparence** : aucune compilation, exécution de test ou métrique sonore annoncée sans exécution réelle vérifiée.
