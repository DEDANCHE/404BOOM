# Vintage Drum Engine (`[OLD]` dans 404BOOM) — ROADMAP

Dans 404BOOM, `[ENG2]` → `[OLD]` propose les banques de samples usine de **9 machines sélectionnables** : **Oberheim DMX**, **LinnDrum LM‑2**, **Roland TR‑707**, **Roland TR‑727**, **Roland TR‑505**, **Casio RZ‑1**, **SCI Drumtraks**, **E‑mu Drumulator** et **E‑mu SP‑12**. Le support RX5 reste interne pour les kits sauvegardés, mais il n'est plus exposé ni tiré dans le pool `[OLD]`. Leurs sons compatibles alimentent aussi les banques `[ENG3]`. Les banques DX, Kawai R‑100 et les anciens kits de synthèse DMX, LM‑2, TR‑707 et TR‑727 restent lisibles depuis les kits sauvegardés.

Le choix `ANY` est à nouveau disponible à la racine du sélecteur ; il conserve le choix wildcard dans l’état UI et range la machine effectivement générée dans `resolvedVintageDrumGenre`.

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
| **Banques DMX / DX** | 28 WAV intégrés, récupération des codes EPROM, décodage AM6070, réglages partagés par voie et partage des kits DX avec quatre pads vides | **Fusionné** |
| **Banque LM‑2** | 16 pads issus des ROM fournies et de deux prises audio, réglages de la machine, protection des crêtes et export stéréo centré | **Fusionné** |
| **Banques TR-707 / TR-727 / TR-505 / RZ-1 / Drumtraks / Drumulator / RX5** | 7 banques de samples matériels historiquement intégrées ; RX5 reste lisible pour les sauvegardes mais est retirée du sélecteur `[OLD]` courant | **Support archivé pour RX5** |
| **Banque E-mu SP-12 & audit `[TWK]`** | 6 EPROMs usine 32 Ko embarquées (`12-bit / 26 042 Hz`), 24 sons répartis sur 2 kits samples uniquement (`Factory Kit A` & `Factory Kit B`), `TUNE ±12 st` + `DEC 10%–100%` sur les 24 voix + `VOL`, et télémétrie Drumulator `26kHz` | **Terminé** |

## Validation restante

- Écouter les banques usine `[OLD]` (dont DMX, LM‑2, TR‑707/727/505, RZ‑1, Drumtraks, Drumulator, RX5 et SP‑12) sur téléphone et comparer des exports Android à 48 et 96 kHz avec les références retenues. Vérifier les fins de sons des toms, le découpage des charleys et le comportement des réglages `[TWK]`.

## Contraintes non négociables
- **Cœur C++17 sans ressources sonores embarquées**. Les fichiers WAV et ROM des banques de lecture sont fournis comme ressources Android.
- **Temps réel strict** : 0 allocation, 0 mutex, 0 exception, 0 appel bloquant dans le callback audio.
- **Portabilité** : cœur C++17 sans dépendance externe (`vde_c_api.h` prêt pour JUCE, VST3, CLAP, Daisy Seed, Korg logueSDK v2, Android JNI, Windows, Linux, macOS).
- **Transparence** : aucune compilation, exécution de test ou métrique sonore annoncée sans exécution réelle vérifiée.
