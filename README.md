# 404BOOM

Synthétiseur de batteries, percussions et effets sonores **48 kHz / 96 kHz** et compagnon **Roland SP-404MKII** pour **Android** et **Windows Desktop**.

Générez des kits de 16 pads, sculptez chaque son en temps réel, découpez vos samples dans **Slicer Studio**, gérez vos kits **TR-6S / TR-8S** et exportez vers **SP-404MKII**, **Elektron Octatrack**, **Akai MPC**, **Ableton Live**, **Koala / SFZ** ou **REAPER**.

> **Aucune librairie audio externe requise à l'exécution.** Mixeur natif C++ via **Oboe** (Android), **WASAPI** (Windows), **CoreAudio** (macOS) et **ALSA** (Linux).

---

## Téléchargements & Builds

Les artefacts sont produits automatiquement sur GitHub Actions :
- **Android Debug APK** : [Android CI](https://github.com/DEDANCHE/404BOOM/actions/workflows/android-ci.yml) (`404BOOM-android-debug-apk`)
- **Windows x64 Portable ZIP** : [Windows Desktop Portable](https://github.com/DEDANCHE/404BOOM/actions/workflows/build-android-windows.yml) (`404BOOM-windows-x64-portable`)

### Compiler en local

- **Android** (SDK 35, NDK `27.2.12479018`, CMake `3.22.1`, JDK 21, API 26+) :
  ```bash
  ./gradlew :app:assembleDebug
  ```
- **Windows Portable** (JDK 21, CMake, MSVC) :
  ```bat
  gradlew.bat :desktopApp:buildDesktopNativeAudio :desktopApp:createDistributable
  ```
- **Tests** :
  ```bash
  ./gradlew testDebugUnitTest
  ```

---

## Moteurs de synthèse

| Onglet | Contenu |
| --- | --- |
| **`[PG1]`** | `[VA]` analogique virtuel (`8X8`, `9X9`, `SDS`, `6X6`) · `[FM]` 4-op · `[HYB]` hybride 3 couches (19 genres) · `[ADD]` additif · `[808]` sub-bass · `[CHP]` chiptune (15 puces / 120 styles) |
| **`[PG2]`** | `[PRC]` membranes · `[LAT]` latines · `[AFR]` africaines · `[ASI]` asiatiques & gamelan · `[MLT]` maillets modélisés (Marimba, Xylophone, Balafon, Celesta, Kalimba, Music Box, Vibraphone) · `[OLD]` 12 boîtes à rythmes vintage synthétisées (DMX, LM-2, Drumtraks, Drumulator, SP-12, TR-505/626/707/727, DDD-1, HR-16, RX5) |
| **`[PG3]`** | Banques dédiées 16 pads : `[BD]` kicks · `[SN]` snares · `[HH]` hats · `[CB]` cowbells · `[HC]` claps · `[SK]` Reggae Skank (Guitare, Piano, Orgue, Nyabinghi) |
| **`[PG4]`** | `[FX1]` lasers, zaps & sirènes (police/ambulance) · `[FX2]` bruitages arcade / 8-bit · `[FX3]` glitch, data & modem |

---

## Outils principaux

### Sculpture & édition
- **8 contrôles contextuels par pad** (potentiomètres sur Android, sliders sur Windows) + barre rapide (`A/B`, `UNDO`, `REROLL`, `MUTATE`).
- **Mutate** (`SUBTLE` / `MUSICAL` / `WILD`), **Undo/Redo** multi-niveaux, snapshots de banque **`[+A]` / `[+B]`**, **Chromatic 16-Pad** (`[16-KEY -> PADS]` / `[16-KEY -> ZIP]`).
- **MIDI · A/B Lab** : profils sauvegardés (**SP404**, **LPAD**, **MPD**, **CUST**), MIDI Learn note/CC, réponse de vélocité, pédale charley `CC4` et comparaison à l'aveugle à volume égalisé.

### `[PADS]` : Collector & TR-Xs
- **`[SP404MK2]`** : banques collector 16 pads (`[+IMP WAV]`, `[BLEND]`, `[SD PULL]`).
- **`[TR-Xs]`** : gestionnaire de kits **Roland TR-6S** (`.t6k`, 6 pads) et **TR-8S** (`.t8k`, 11 pads) sur Android et Windows avec import/export ZIP SD, drag-and-drop et pré-écoute native.

### **`[SLICER]`** — Slicer Studio
- Découpe manuelle ou automatique (**`AUTO TRANSIENTS`**, **`SPLIT AT SILENCE`**, grille 1/4/8/16).
- **`AUTO ZERO-CROSS`** en 1 clic pour éviter les clics, ajustements `IN/OUT ±1 frame`, **`SCRUB`**, comparaison **`A SOURCE` / `B SLICE`**, **`MATCH RMS`**, **`DUP` / `SWAP` / `REV`**.
- Détection **BPM** (60–190 BPM) et **KEY** (gamme + tonique appliquables en 1 clic).
- Export ZIP **16-bit WAV** (`48 kHz` ou `44.1 kHz` + `SLICES.csv`), ou transfert direct **USB 48 kHz**.

---

## Export multi-cible

La popup **Export** (Android & Windows) propose un sélecteur unifié par boutons :

| Cible | Format généré |
| --- | --- |
| **SP-404MKII** | **USB Direct** (banques `A..J`, projet `1..16`), **USB SD `/IMPORT`**, **ZIP** ou **dossier WAV** (`16-bit 48 kHz` / `24-bit 96 kHz`, mono/stéréo) |
| **Octatrack** | **Sample Chain** 16 tranches équidistantes (`.wav` avec marqueurs RIFF `cue`/`LIST` + fichier `.ot` 832 octets), `44.1 kHz` ou `48 kHz`, option `+ 16 WAVs` |
| **Akai MPC** | Program Drum `.xpm` (v2.1 XML) + WAVs (noms et choke groups mappés) |
| **Ableton Live** | Drum Rack `.adg` (XML compressé gzip) + WAVs |
| **Koala / SFZ** | Instrument `.sfz` (`one_shot`, `group`/`off_by`) + WAVs |
| **REAPER** | Track Template `.RTrackTemplate` (bus dossier + pistes enfants) + WAVs |

> En mode **SP-404MKII ZIP**, vous pouvez cocher librement les presets à inclure (`All` / `None`). Les exports locaux sont rendus en float **96 kHz** puis convertis (et ditherés) vers le format choisi.
> Sur SP-404MKII : maintenez **SHIFT + PAD 14** pour importer les WAVs 16-bit 48 kHz depuis `/IMPORT/`. ([Guide Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7958977178537867.html))

---

## Raccourcis Windows & Drag-and-Drop

| Action | Raccourci |
| --- | --- |
| Écouter / stopper le pad | `Space` / `Shift + Space` |
| Roll / Mutate / Reroll / Lock | `Ctrl + G` / `Ctrl + M` / `Ctrl + R` / `Ctrl + L` |
| Undo / Redo | `Ctrl + Z` / `Ctrl + Y` ou `Ctrl + Shift + Z` |
| Export popup / Export WAV rapide | `Ctrl + E` / `Ctrl + S` |
| Options / Changer de thème | `Ctrl + ,` / `Ctrl + Tab` (`+ Shift`) |
| Glisser-déposer | Pastille **`WAV`** d'un pad, **`DRAG 16 WAV`**, **`DRAG ZIP`** (kits & TR-Xs) |

Le thème Desktop professionnel par défaut est **Studio Ember**. Il s'applique à l'interface réelle
au démarrage, aux pads, au panneau de paramètres, aux popups, à **PADS** et à **Slicer Studio**.
Il est modifiable dans **Options → Appearance** (`Ctrl+,`), aux côtés des thèmes matériels TR-8S /
TR-6S et des autres palettes existantes.

---

## Architecture du projet

| Module | Rôle |
| --- | --- |
| `:app` | Hôte Android, USB/MIDI, Oboe & bridges natifs |
| `:desktopApp` | Hôte Windows Desktop (`boom_audio.dll` WASAPI, MIDI, packaging portable) |
| `:shared-ui` | Interface Compose partagée, ViewModel, Slicer Studio & TR-Xs |
| `:core:audio-dsp` | Moteurs de synthèse pur-JVM, `KitShaper`, `SynthKnobBank` |
| `:core:storage` | Persistance, Vault, USB CDC SP-404, `MultiSamplerPresetBuilder`, `SampleChainBuilder`, `OutboundWavStager` |
| `:core:trxs` | Codecs pur-JVM Roland TR-6S / TR-8S (`.t6k` / `.t8k`) |
| `:core:live-audio` | Bridge audio temps réel, pré-écoute & MIDI live |

---

## Documentation

- [Journal des modifications (`CHANGELOG.md`)](CHANGELOG.md)
- [Guide génération & Slicer (FR)](docs/generation-and-slicer.md)
- [Notes de calibration 6X6 & genres](docs/calibration-6x6-genres.md)
- [Mesures de référence HYB](docs/hyb-reference-touch.md)
- [Roadmap CHP](docs/CHP-roadmap.md)

## Crédits & Licence

Merci à **TuscanPL** et aux contributeurs de [SparkyMK2](https://github.com/TuscanPL/SparkyMK2) pour la documentation du protocole USB CDC et du format `.SMP` du SP-404MKII ([transport](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/01-transport.md) · [fichiers](https://github.com/TuscanPL/SparkyMK2/blob/3007b5d4a796ecf752c7866c1cead87d31c5e416/docs/re/02-files.md)).

Copyright © 2026 DEDANCHE — Licence **[AGPL-3.0-only](LICENSE)**.
