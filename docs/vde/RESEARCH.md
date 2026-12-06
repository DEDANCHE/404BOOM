# Vintage Drum Engine — Recherche Technique & Sources Matérielles

Les inventaires ci-dessous décrivent le matériel et les travaux de synthèse. La [section 6](#6-banques-de-samples-dans-404boom) précise la provenance et le traitement des banques de lecture utilisées dans `[OLD]`.

> **Convention de rigueur** : Chaque donnée technique ci-dessous est explicitement classée selon quatre niveaux de certitude :
> - **`[DOCUMENTÉ]`** : Confirmé par manuels d'utilisation, manuels de service, schémas électroniques publiés ou datasheets fabricants (AMD, Curtis Electromusic, Oberheim, Linn Electronics, Kawai).
> - **`[MESURÉ]`** : Issu d'analyses spectrales/temporelles publiées ou mesures directes reproductibles.
> - **`[ESTIMÉ]`** : Valeur d'ingénierie plausible utilisée comme point de départ de modélisation (à affiner par l'optimiseur hors ligne `tools/vde/optimization/optimize_preset.py` face à des enregistrements de référence).
> - **`[INCONNU]`** : Donnée propriétaire ou non disponible dans les schémas publics consultés (explicitement signalée, jamais inventée).

---

## 1. Oberheim DMX (1981)

### 1.1 Architecture matérielle
- **Processeur principal** : Zilog Z80 pilotant un bus numérique vers **8 cartes voix modulaires enfichables** (`Voice Cards`, révisions initiales et Mark II Type 1675/1677/1678) `[DOCUMENTÉ]`.
- **Stockage audio original** : EPROMs enfichables `2716` (2 Ko), `2732` (4 Ko) et `2764` (8 Ko) selon la carte et la durée de l'instrument (cymbales multiplexées sur plusieurs EPROMs) `[DOCUMENTÉ]`.
- **Horloge de lecture et adressage** : Chaque carte voix possède son propre circuit d'horloge indépendant (`U5`) et un compteur binaire 12 bits (`CD4040` / `U6`) incrémentant les adresses EPROM lors d'un déclenchement `[DOCUMENTÉ]`.
  - Plage typique des fréquences d'horloge par voix : **~16 kHz à ~28 kHz** (moyenne usine ~20–24 kHz selon la carte) `[DOCUMENTÉ]`.
  - Tuning interne par trimmer potentiométrique (`T1`) modifiant directement la fréquence d'horloge de lecture (changement simultané de hauteur et de bande passante/aliasing) `[DOCUMENTÉ]`.
  - Fréquences exactes en Hz de chaque voix individuelle sorties d'usine : dépendent du calibrage manuel de chaque trimmer `T1` et varient d'une unité à l'autre `[ESTIMÉ : Kick ~20 kHz, Snare ~24 kHz, Toms ~18-24 kHz, Hats/Cymbals ~26-28 kHz, Clap/Perc ~22-24 kHz]`.
- **Conversion DAC & Companding** :
  - **AMD AM6070** (DAC multiplieur 8 bits à companding **µ-255 à 15 segments**, 1 bit de signe + 3 bits de corde + 4 bits de pas, plage dynamique effective ~12–13 bits mais bruit de quantification corrélé à l'amplitude) `[DOCUMENTÉ]`.
- **Filtrage analogique & VCA** :
  - Filtre passe-bas analogique 4 pôles (24 dB/oct) basé sur **Curtis CEM3320** sur les cartes voix (notamment révisions Mark II) atténuant les images d'échantillonnage et le bruit de quantification haute fréquence `[DOCUMENTÉ]`.
  - Étages VCA / dynamique utilisant des circuits **CEM3360** (dual VCA) ou équivalents discrets pour gérer les 3 niveaux d'accentuation (`Soft / Medium / Accent`) et les enveloppes de coupure/decay `[DOCUMENTÉ]`.
  - Fréquences de coupure exactes par carte : `[ESTIMÉ : 5,5 kHz – 11 kHz selon la voix, avec tolérance composants ±2 %]`.
- **Comportement de déclenchement, accent et choke** :
  - 3 boutons par canal en façade : 3 niveaux dynamiques sur Kick & Snare, 3 hauteurs sur Toms, Closed / Accented Closed / Open sur Hi-Hat (Closed coupe Open), Ride Soft/Loud + Crash sur Cymbal, Shaker Norm/Acc + Handclaps sur Perc 1, Rimshot + Tambourine (+ variante EPROM Cowbell/Claves) sur Perc 2 `[DOCUMENTÉ]`.

### 1.2 Inventaire des voix modélisées (Original Mode — 21 presets)
| Carte | Preset DMX | Notes techniques |
|---|---|---|
| Kick | `DMX Kick Soft`, `DMX Kick Med`, `DMX Kick Accent` | 1 modèle acoustique (batterie jouée par Peter Erskine `[DOCUMENTÉ]`), 3 niveaux VCA/saturation |
| Snare | `DMX Snare Soft`, `DMX Snare Med`, `DMX Snare Accent` | Caisse claire sèche, fortement compressée, attaque franche `[DOCUMENTÉ]` |
| Toms (2 cartes) | `DMX Tom High`, `DMX Tom Mid`, `DMX Tom Low` | Variations de pitch par horloge/enveloppe `[DOCUMENTÉ]` |
| Hi-Hat | `DMX HH Closed`, `DMX HH Closed Acc`, `DMX HH Open` | Groupe choke HH (Closed coupe Open) `[DOCUMENTÉ]` |
| Cymbal | `DMX Ride Soft`, `DMX Ride Loud`, `DMX Crash` | Cymbales multiplexées longue durée `[DOCUMENTÉ]` |
| Perc 1 | `DMX Shaker`, `DMX Shaker Acc`, `DMX Handclap` | Claps de groupe enregistrés en studio (Marcus Ryle et al.) `[DOCUMENTÉ]` |
| Perc 2 | `DMX Rimshot`, `DMX Tambourine`, `DMX Cowbell (EPROM)` | Stock Perc 2 + variante EPROM usine Cowbell `[DOCUMENTÉ]` |

---

## 2. LinnDrum LM-2 (1982)

### 2.1 Architecture matérielle
- **Processeur principal** : Zilog Z80 + cartes logique/voix analogiques (`DRM Board-MUX Drums`, `SNR/SSTK`) `[DOCUMENTÉ]`.
- **Stockage audio original** : **15 sons d'usine** sur EPROMs enfichables `2732` (4 Ko) et `2764` (8 Ko) `[DOCUMENTÉ]`.
- **Horloge de lecture et tuning** :
  - Fréquences de lecture par voix comprises entre **~28 kHz et ~35 kHz** selon la voix (oscillateurs matériels type XR2206 / timers 555 + compteurs 74LS) `[DOCUMENTÉ]`.
  - Potentiomètres de tuning en façade sur **Snare** (partagé avec **Sidestick**), **Hi/Mid/Low Toms**, et **Hi/Low Congas** `[DOCUMENTÉ]`.
  - Réglage matériel de **decay sur le Hi-Hat** (tension/fermeture de pédale) `[DOCUMENTÉ]`.
  - Valeurs exactes d'horloge individuelle en Hz pour chaque canal : `[ESTIMÉ : Bass ~28 kHz, Snare/Sidestick ~31 kHz, Toms/Congas ~28-32 kHz, Hats/Cymbals ~34-35 kHz, Clap/Cabasa/Tamb/Cowbell ~30-33 kHz]`.
- **Conversion DAC & Companding** :
  - **AMD AM6070** (DAC multiplieur 8 bits, loi de companding **µ-255 15 segments**) `[DOCUMENTÉ]`.
- **Filtrage analogique & Enveloppe CV dynamique (spécificité LM-2)** :
  - **Curtis CEM3320** configuré en passe-bas 4 pôles (24 dB/oct, résonance quasi nulle) sur les canaux **Bass, Toms et Congas** `[DOCUMENTÉ]`.
  - **Façonnage transitoire dynamique** : au déclenchement, un circuit d'enveloppe CV (timer `LM556` + AOP `TL082`) envoie une impulsion qui ouvre largement le CEM3320 pendant le transitoire d'attaque, puis referme progressivement le filtre pendant l'amortissement afin de masquer le souffle de quantification 8 bits dans les queues faibles `[DOCUMENTÉ]`.
  - Courbes exactes RC en ms de chaque canal CEM3320 : `[ESTIMÉ : ouverture < 2 ms, fermeture 120-420 ms selon voix, coupure repos ~900-2200 Hz, pic attaque ~9-13 kHz]`.
- **Choke & Dynamique** :
  - Closed Hi-Hat (2 niveaux programmables + bouton decay) coupe immédiatement Open Hi-Hat `[DOCUMENTÉ]`.
  - Bass, Cabasa, Tambourine, Ride : 2 niveaux programmables ; Snare : 3 niveaux programmables `[DOCUMENTÉ]`.

### 2.2 Inventaire complet des 15 voix usine (Original Mode)
1. `LM-2 Bass Drum`
2. `LM-2 Snare Drum`
3. `LM-2 Sidestick`
4. `LM-2 Closed Hi-Hat` (choke group HH + decay réglable)
5. `LM-2 Open Hi-Hat` (choke group HH)
6. `LM-2 High Tom`
7. `LM-2 Mid Tom`
8. `LM-2 Low Tom`
9. `LM-2 High Conga`
10. `LM-2 Low Conga`
11. `LM-2 Cabasa`
12. `LM-2 Tambourine`
13. `LM-2 Hand Clap`
14. `LM-2 Cowbell`
15. `LM-2 Crash Cymbal` (+ `LM-2 Ride Cymbal` = 16e entrée pour compléter les 16 pads, correspondant exactement à la liste complète LM-2 où Closed/Open HH partagent la voix HH + Ride séparé `[DOCUMENTÉ]`).

---

## 3. Kawai R-100 (1986 / sortie internationale 1987)

### 3.1 Architecture matérielle
- **Format numérique & Stockage** :
  - **24 instruments internes** stockés sur ROMs masquées (série `MN234001`) `[DOCUMENTÉ]`.
  - Résolution **12 bits PCM non-linéaire compressé** (encodage propriétaire Kawai, distinct du µ-law téléphonique standard ; les outils communautaires comme *MTG R100Builder* confirment une fréquence nominale de **31,25 kHz / 32 kHz**) `[DOCUMENTÉ]`.
  - Détail bit-à-bit exact de la table de décompression propriétaire de l'ASIC Kawai : `[INCONNU — non publié dans les schémas publics ; modélisé par une loi non-linéaire 12 bits documentée dans CompandingDac.hpp et calibrable hors ligne]`.
- **Adressage & Horloge** :
  - Génération d'adresses et timing assurés par des ASIC/gate-arrays Mitsubishi & Fujitsu (notamment **Mitsubishi M60009-0104FP**) `[DOCUMENTÉ]`.
  - Fréquence d'échantillonnage nominale : **32 kHz** (Nyquist ≈ 16 kHz) avec pitch numérique/horloge variable par voix `[DOCUMENTÉ]`.
- **Filtrage & Sorties** :
  - Filtrage passe-bas analogique post-DAC pour rejeter les images au-delà de Nyquist (~14–16 kHz) tout en conservant l'agressivité et le tranchant 12 bits caractéristiques (son prisé en industriel / Wax Trax! / hip-hop) `[DOCUMENTÉ]`.
  - 8 sorties audio individuelles + sortie stéréo Master (L/Mono, R) + 8 pads sensibles à la vélocité organisés en 8 banques × 3 sons `[DOCUMENTÉ]`.
  - Schéma exact des valeurs de composants passifs de l'étage de sortie analogique : `[ESTIMÉ : LPF 4 pôles Butterworth/Bessel ~14,5 kHz + légère bosse de présence 2,5-5 kHz + saturation douce étage op-amp]`.

### 3.2 Inventaire complet des 24 voix usine (Original Mode)
- **Bass Drums (3)** : `R-100 BD 1 (Tight)`, `R-100 BD 2 (Gated Cavern)`, `R-100 BD 3 (Heavy)` `[DOCUMENTÉ]`.
- **Snare Drums (3)** : `R-100 SD 1 (Crack)`, `R-100 SD 2 (Gated Cavern)`, `R-100 SD 3 (Punch)` `[DOCUMENTÉ]`.
- **Toms (3)** : `R-100 High Tom`, `R-100 Mid Tom`, `R-100 Low Tom` (3 modèles distincts, non simples transpositions) `[DOCUMENTÉ]`.
- **Hi-Hats (2)** : `R-100 Closed HH`, `R-100 Open HH` (choke group HH) `[DOCUMENTÉ]`.
- **Cymbals (5)** : `R-100 Crash 1`, `R-100 Crash 2`, `R-100 Ride 1`, `R-100 Ride 2`, `R-100 China Cymbal` `[DOCUMENTÉ]`.
- **Percussions (8)** : `R-100 Handclap`, `R-100 Cowbell`, `R-100 Shaker`, `R-100 Agogo`, `R-100 Conga`, `R-100 Tambourine`, `R-100 Timbale`, `R-100 Claves` `[DOCUMENTÉ]`.

---

## 4. Stratégie anti-double-application électronique

Lors de l'optimisation automatique des paramètres contre des enregistrements de référence déjà passés dans le DAC et les filtres analogiques d'une vraie machine, l'optimiseur doit éviter d'empiler deux fois la perte de bande passante et la distorsion de quantification :
- En **mode de calibrage sur enregistrements matériels** : `calibrationBypassElectronics = false` est conservé dans la boucle de rendu afin que le synthétiseur physique optimise uniquement l'excitation acoustique *pré-DAC*, tandis que l'étage électronique fixe (`DmxElectronics` / `Lm2Electronics` / `R100Electronics`) reproduit la coloration du DAC, de l'horloge et du filtre.
- En **mode d'analyse purement acoustique** (ou diagnostic isolé d'une voix) : `calibrationBypassElectronics = true` permet de mesurer séparément la contribution du modèle physique et celle de l'étage électronique.
- **Observations acoustiques issues des calibrations locales `[MESURÉ]`** : les cymbales Crash/Ride EPROM (DMX, LM-2, R-100) conservent un corps bas-médium naturel (`-20` à `-32 dB` dans `20–250 Hz` dû aux micros overhead de studio, modélisé par un HPF console 2 pôles `12 dB/oct` à `95–220 Hz` + dispersion all-pass 4 étages `BronzePlateDispersion`), alors que les Hi-Hats coupent nettement sous `1.8–3.4 kHz` (`24 dB/oct`). À `96 kHz`, les résonateurs modaux nécessitent un calcul des pôles en `double` (`r <= 0.999995`) ainsi qu'un filtrage air `20.5 kHz` sur le bruit et un ancrage `f / 48000` de la bande FM/pulse pour éviter tout repliement ultrasonique dans les horloges ZOH `20–32 kHz`.

---

## 5. Sources principales consultées
1. *Oberheim DMX Service Manual* & *The DMX Files / Electrongate* (schémas cartes voix, Z80, EPROMs 2716/2732/2764, CD4040, AM6070, CEM3320/CEM3360).
2. *LinnDrum (LM-2) Service Manual & Technical Errata* (Linn Electronics — AM6070 µ-255, CEM3320 + LM556/TL082 CV dynamique, 15 voix EPROM, tuning & HH decay).
3. *AMD AM6070 Datasheet* (8-bit Companding D/A Converter, loi Bell µ-255 15 segments).
4. *Curtis Electromusic Specialties CEM3320 & CEM3360 Datasheets* (4-pole VCF / Dual VCA).
5. *Kawai R-100 Owner's Manual & Service Manual* (ManualsLib / Elektrotanya — 24 sons 12-bit/32 kHz, ROMs MN234001, ASIC Mitsubishi M60009-0104FP, 8 sorties individuelles).
6. *Music & Technology / Mu:zines (1987)* & *MTG R100Builder technical notes* (format 31.25/32 kHz 12-bit et inventaire des 24 sons R-100).

## 6. Banques de samples dans 404BOOM

- **Oberheim DMX et DX**. Les fichiers sources sont les WAV PCM mono de `DMXDX.zip`. Les niveaux PCM permettent de retrouver les codes 8 bits selon deux courbes de décodage. 23 fichiers correspondent à la grille par segments de l’AM6070 et cinq à la grille logarithmique DWAV. Le lecteur applique ensuite la courbe AM6070 et le rééchantillonnage à bande limitée. Les dumps Electrongate servent de référence pour les comparaisons d’octets. [Archive EPROM](https://www.electrongate.com/dmxfiles/eproms.html) · [Code de DWAV](https://www.electrongate.com/software/dwav.c)
- **LinnDrum LM‑2**. Les segments de 4 096 octets du ZIP fourni sont assemblés dans l’ordre des adresses. Les toms partagent les mêmes données ROM et utilisent trois horloges. Les congas partagent aussi leurs données et utilisent deux horloges. Le kick et le clap viennent de prises de sortie audio, lues en PCM à leur fréquence source de 44,1 kHz. Les fréquences de départ des ROM sont des estimations issues du modèle de circuit MAME. Le réglage de durée du charley fermé représente la branche RC commutée décrite par ce modèle. [Modèle LinnDrum de MAME](https://github.com/mamedev/mame/blob/master/src/mame/linn/linndrum.cpp) · [Prises audio LM‑2](https://danigb.github.io/audio-pack/published/LM-2/)
- **Sorties audio**. Les trois machines matérielles proposent un mix gauche/droite. Le panoramique de la LinnDrum est réglable par voie, et la DX répartit une partie de ses voies dans une image fixe. Dans 404BOOM, les fichiers de pads exportés en stéréo ont deux canaux identiques. [Manuel DMX](https://www.electrongate.com/dmxfiles/DMX_owners_manual_rev3.pdf#page=8) · [Manuel DX](https://manualzz.com/doc/26548971/oberheim-dx-digital-drum-machine-owner-s-manual) · [Manuel LinnDrum](https://analogpolyphonic.com/public/files/linndrum-owners-manual.pdf#page=3)

Le pad 04 des nouveaux kits DMX utilise le WAV fourni sous le nom `CLAP.w64`. Ses niveaux PCM correspondent à la grille par segments de l’AM6070. Le pad 08 de la LM‑2 utilise le shaker `SHAKE6` fourni dans le ZIP.

- **E-mu SP-12 (1985)**. Les 6 EPROMs 27256 d’usine de 32 Ko (`SP12MS1`/`SP12MS2`/`SP12LS12` pour la Banque 0 ; `SP12MS3`/`SP12MS4`/`SP12LS34` pour la Banque 1) encodent chacune `65 536` échantillons linéaires 12 bits offset-binaire (`0x800` = silence) à `26 042 Hz`. Les 8 bits de poids fort proviennent des EPROMs `MS` (`0x0000..0x7FFF` et `0x8000..0xFFFF`), et les 4 bits de poids faible sont compactés dans `LS12`/`LS34` (nibble bas `& 0x0F` pour les adresses paires, nibble haut `>> 4` pour les adresses impaires). Les répertoires inversés en fin de `SP12MS2.bin` et `SP12MS4.bin` décrivent **24 sons** (11 formes d’onde uniques, 5 échantillons initiaux ignorés) avec leur accordage d’usine (`Bass 2`, `Snare 2`, `ESnare 1`, `Tom 1..4`, `E Tom 1..4`, `Claps 1/2`), les enveloppes VCA des charleys/ride, et le filtrage dynamique 4 pôles `SSM2044` sur les canaux Toms (`0–1`). `[TWK]` expose `TUNE` (`±12 st`), `DEC` (`10%–100%` sur toutes les voix) et `VOL`.
- **Autres banques matérielles embarquées (`[OLD]`)** : **Roland TR-707** (`25 / 12,5 kHz`, 8/6 bits, faders groupés), **Roland TR-727** (`44,1 kHz`, percussions latines, faders groupés), **Roland TR-505** (IC11 `8 bits / 25 kHz`), **Casio RZ-1** (CM5/CM6 `8 bits / 20 kHz`), **SCI Drumtraks** (`AM6070` µ-law `24 / 16 kHz`, accordage 16 pas `-8..+7 st`), **E-mu Drumulator** (6 banques µ-law `26 042 Hz`), et **Yamaha RX5** (6 banques cartouches `WRC01A`–`WRC04` `8/12 bits / 25 kHz`, Voice Edit `TUNE`/`ATK`/`DEC`/`BEND`/`REV`).
