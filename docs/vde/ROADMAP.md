# Vintage Drum Engine (`[OLD]` dans 404BOOM) — ROADMAP

> Moteur DSP C++17 sans samples émulant Oberheim DMX (1981), LinnDrum LM-2 (1982) et Kawai R-100 (1986), intégré dans 404BOOM sous `[ENG2] -> [OLD]` (remplaçant `[SFX]` dans l'interface) ainsi que dans `[ENG3]` (`[BD]`, `[SN]`, `[CB]`, `[HH]`), et utilisable en bibliothèque C++17 portable autonome.

## État des passes

| Passe | Contenu principal | Statut |
|---|---|---|
| **Passe 1** | Recherche documentaire (`RESEARCH.md`, `ROADMAP.md`, `API.md`, `CHANGELOG.md`), CMake portable `app/src/main/cpp/vde/`, cœur temps réel `src/core/` et briques DSP hybrides `src/dsp/` | **Terminé** |
| **Passe 2** | Émulation électronique dédiée (`CompandingDac` AM6070 µ-255 + 12-bit R-100, `ClockAndZoh`, `DmxElectronics`, `Lm2Electronics`, `R100Electronics`) | **Terminé** |
| **Passe 3** | 8 modèles de voix hybrides (`src/voices/`), 61 presets Original Mode (21 DMX, 16 LM-2, 24 R-100), Modern Mode complet (Trap/Drill/Hoodtrap/Phonk/Boom Bap), moteur polyphonique 32 voix (`src/engine/`) et `VdeCApi.cpp` | **Terminé** |
| **Passe 4** | Intégration native dans 404BOOM : `VintageDrumJni.cpp`, `NativeVdeAudio.kt`, `VintageDrumSynth.kt`, onglet `[OLD]` dans `[ENG2]` (désactivation UI de `[SFX]`), tweaks `[VOX]/[ORIG\|MOD]/[STY]/[REV]`, stockage/Vault/Share/export SP-404 & TR-Xs | **Terminé** |
| **Passe 5** | CLI `vde_render` + outils Python hors ligne (`analyze_drum.py`, `optimize_preset.py` DE/CMA-ES/local, `validate_audio.py` 15 métriques + A/B & ABX) | **Terminé** |
| **Passe 6** | Suite de tests C++ (unitaires, stabilité, déterminisme, 0-alloc, polyphonie, stress, UBSan), `vde_bench` (CPU/RAM), validation sonore (`AUDIO_VALIDATION.md`) & audit final | **Terminé** |
| **Passe 7** | Sous-menus par machine (`DMX` / `LM-2` / `R-100`), calibration Option C (`MelFormantEq`, `DynamicSpectralTilt`, `PiecewiseLogContour` + `[VA]` `VaColorContourShaper` 8X8/9X9), styles modernes par machine & ajout du 6e style **`90's Digital Dancehall` (`DH90`, 94 BPM)** | **Terminé** |
| **Passe 8** | Parité 96 kHz bruit/transitoire (`NoiseGenerators.hpp`, `DrumVoice.hpp`) et reconstruction fidélité physique des Toms DMX/LM-2, cymbales & DMX OHH (`48.11 → 69.77` sur export Android 96 kHz) | **Terminé** |
| **Passe 9** | Modélisation physique cymbales bronze (`MetallicBank` ring-mod par paires + `BronzePlateDispersion` 4 all-pass + HPF console 12 dB/oct + `SecondOrderResonator` en `double` pour parité 96 kHz) et intégration complète de `[OLD]` dans `[ENG3]` (`[BD]`, `[SN]`, `[CB]`, `[HH]`) | **Terminé** |

## Prochaines pistes identifiées (audit exports Android 96 kHz)
- **Parité 96 kHz sur les 3 derniers écarts mesurés** : resserrer l'écart 48 kHz vs 96 kHz sur **R-100 Closed HH** (`78.99` @ 48k vs `65.46` sur export 96k), **LM-2 Closed HH** (`69.49` vs `60.68`) et **DMX Ride Loud** (`71.08` vs `61.41`).
- **Validation matérielle complémentaires** : écoute A/B / ABX sur les banques exportées et calibrage éventuel des 11 presets R-100/DMX sans WAV de référence local dès disponibilité d'enregistrements de référence.

## Contraintes non négociables
- **0 sample / 0 ROM / 0 WAV embarqué / 0 reconstruction déguisée.**
- **Temps réel strict** : 0 allocation, 0 mutex, 0 exception, 0 appel bloquant dans le callback audio.
- **Portabilité** : cœur C++17 sans dépendance externe (`vde_c_api.h` prêt pour JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2, Android JNI, Windows, Linux, macOS).
- **Transparence** : aucune compilation, exécution de test ou métrique sonore annoncée sans exécution réelle vérifiée.
