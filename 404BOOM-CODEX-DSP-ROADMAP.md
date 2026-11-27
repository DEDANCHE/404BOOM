# 404BOOM — Cahier des charges Codex : raffinement DSP intégral

## Mission et base
Partir de 404BOOM-VA-refinement-V1.zip (FM V2 et MDL V1 inclus), ou du dépôt courant après comparaison des différences. Ne pas écraser les travaux plus récents. Les propositions ci-dessous sont des tâches à vérifier et implémenter, pas des défauts tous confirmés. Les notes validation/va-v1.md et pass20.md signalent que la compilation complète et les mesures des moteurs restent à faire.

## Contraintes non négociables
Float32 interne, rendu offline natif 96 kHz, lecture temps réel 48 kHz, oversampling 192/384 kHz seulement si justifié. Export PCM24/96 kHz et PCM16/48 kHz SP-404MKII. Pas de réintroduction de DubSirenSynth historique; conserver SFX2 et NJD. Préserver API, interface, presets, genres, banques, articulations, seeds, licence AGPL-3.0-only et protocole USB. Pas de samples en remplacement de la synthèse. Pas de normalisation qui annule la vélocité. Pas de commit/push/merge distant sans autorisation.

## P0 — socle commun
- [ ] Cartographier chaque chemin de rendu, y compris native, mono/stéréo, blend, import, mastering, export; éliminer toute quantification PCM16 intermédiaire du chemin haute résolution.
- [ ] Auditer les constantes 48 kHz, coefficients de filtres, délais, enveloppes, horloges et phase; distinguer fréquence de sortie et fréquence interne. Pour un coefficient de rétention a, vérifier a_new=a_ref^(Fs_ref/Fs_new) lorsque le modèle le permet.
- [ ] Vérifier anti-aliasing oscillateurs, modulation et non-linéarités; décimation avec filtre adapté, réponse impulsionnelle et gain DC. Ne pas supprimer les limites de bande intentionnelles.
- [ ] Vérifier stabilité, NaN/Inf, DC, clipping, fins de samples, continuité de phase, stéréo et mono, paramètres extrêmes et vélocité.
- [ ] Budget mémoire incluant buffers retournés, intermédiaires, caches, conversions et exports; admission bornée sans deadlock, annulation coopérative et nettoyage sur exception. Mesurer le pic réel, pas seulement les réservations.
- [ ] Benchmark CPU et mémoire avant/après; éviter allocations dans les boucles et recalculs invariants; garder déterminisme par seed.
Fichiers: OfflineRenderRate, RenderRateMath, SynthAudioCommon, FloatRenderCapture, AudioRenderWorkers, RenderCancellation, RenderTailPolicy, VoiceRefinement, KitShaper, ExportDspMastering, MasterColorProcessor, PatchValidation, NativeAudio (Kotlin), plus sources natives et export.

## Moteurs — backlog détaillé
### VA — DrumSynth, VaVoiceRenderer, VaRenderSupport, VaPatchGenerator
P0: Bridged-T, OTA, stabilité, oscillateurs discontinus bandlimités, intermodulation des six oscillateurs métalliques. P1: diodes, saturation, enveloppes RC/VCA/VCO, bruit coloré, tolérances et dérive contrôlée. Kick: attaque et résonance; snare: double résonateur/bruit; tom: accordage; hats/cymbales: oscillateurs métalliques et enveloppes; clap: impulsions multiples; cowbell: battements; rimshot: transitoire; conga/shaker: excitation. P2: profilage et optimisation. Comparer aux schémas et références TR-808/606/909, sans prétendre à une émulation circuit exacte sans preuve.
### FM — FmDrumSynth, FmVoiceRenderer, FmRenderSupport, FmKitGenerator
P0: cinq algorithmes, quatre opérateurs, feedback indépendant du taux, enveloppes double pente, bande spectrale modulée et indices extrêmes. P1: ratios harmoniques/inharmoniques, enveloppes indépendantes, pitch, indices dynamiques, bruit, transitoires, battements et vélocité spectrale. Tester kicks, snares, toms, hats, cymbales, rides, cloches, cowbells, claps, rimshots, claves. P2: coût des opérateurs. Vérifier FM V2 par mesures, pas seulement tests scalaires.
### MDL — ModalDrumSynth, ModalVoiceRenderer, ModalRenderSupport, ModalRefinement, ModalKitGenerator
P0: position de frappe spécifique aux géométries, pondérations de membrane, stabilité waveguide/comb, accordage et amortissement. P1: 12 modes, doublets, couplage, pertes par matériau, masse/dureté excitateur, cavité, friction et non-linéarités. Membranes: modes de Bessel; barres: flexion et nœuds; cloches/plaques: modes inharmoniques; tubes: conditions aux limites. P2: buffers et résonateurs. Mesurer fréquences, T60 et réponse à la frappe.
### ADD — AdditiveDrumSynth, AdditiveVoiceRenderer, AdditiveRenderSupport, AdditiveKitGenerator
P0: vérifier plafond 19,7 kHz et son intention, garde par partiel, continuité de phase, énergie cumulée. P1: 24 partiels, enveloppes et décroissances indépendantes, inharmonicité, couplage de phase, battements, évolution de fréquence, bruit transitoire, vélocité spectrale. Cymbales, gongs, cloches, marimba, xylophone, balafon, snares. P2: oscillateurs actifs et coût CPU.
### 808 — Sub808Synth, Sub808KitGenerator, BassRenderSupport
P0: fondamentale, clics, DC, aliasing de saturation. P1: Bridged-T si pertinent, pitch double pente, décroissance, séparation attaque/sub, saturation asymétrique, harmoniques paires/impaires, maintien de fondamentale, vélocité, accordage sur toute la plage. Tester classic, deep sub, trap, drill, distorted, punchy, soft, industrial, short kick selon presets disponibles. P2: rendus longs.
### PRC — MembraneDrumSynth, MembraneVoiceRenderer, HandPercSynth, PercussionRenderSupport, PercussionVoicing
P0: coefficients, stabilité, pondérations. P1: tension/masse, membrane-cavité, position/surface de frappe, doigts/paume/baguette, non-linéarité, mute, résonance sympathique, variations seedées. Bass/open/slap/mute/rim/flam/heel/finger/roll selon articulations existantes. P2: résonateurs et excitateurs.
### LAT — LatVoiceRenderer, LatRenderSupport, HandPercSynth, CuicaBank, ClavesGuiroBank
Conga/bongo: membrane et slap; timbales: fût; cowbell/agogô: métal; claves: collision bois; güiro: stries et vitesse; maracas: collisions granulaires; cabasa: friction; cuíca: friction stick-slip et pression; surdo/tamborim si présents: tension et cavité. P0: stabilité, taux, continuité. P1: excitateurs spécifiques, gestes, distributions temporelles, vélocité, variation. Tester CUI/CLG/CB et partage de modèles sans uniformiser les timbres.
### AFR — AfricanPercSynth, AfricanModalRenderer, AfricanRenderConfig, HandPercSynth, MembraneDrumSynth
Dunun: membrane grave; log drum: cavité bois; djembe open/slap/mute/bass/flam: excitations distinctes; tama: tension variable; gankogui: métal; shekere: collisions; balafon: barres/calebasses; mbira: lamelles et buzz; kebero rim/skin: corps et membrane. P0: taux et stabilité. P1: modes, matériaux, articulations, couplage, variations. Vérifier profils régionaux sans inventer de caractéristiques.
### ASI — AsianPercSynth et dépendances
Taiko barrel/rim: membrane/fût/bois; janggu: modes asymétriques; chappa: collision métal; mokugyo: cavité bois; hyoshigi: collision bois; opera gong: pitch dynamique et modes; gamelan bronze: accordage et battements ombak si pertinents. P0: stabilité et taux. P1: mailloches, modes, pertes, longues résonances, non-linéarité et accordages spécifiques.
### MLT — MalletBarSynth
Marimba: modes accordés et tubes; xylophone: attaque brillante et courte; balafon: calebasses et mirliton non linéaire. P0: fréquences, position de frappe, accordage. P1: masse/dureté, amortissement par mode, résonateurs, couplage sympathique, répétitions. Rapports de barre uniforme libre 1:2,756:5,404:8,933 comme référence théorique, pas comme modèle universel des barres sculptées. P2: résonateurs.
### CHP — ChipDrumSynth, ChipRenderSupport
P0: horloges virtuelles, phase, LFSR, aliasing voulu vs accidentel. P1: pulse/square/triangle, duty, bruit, enveloppes discrètes, sweep, quantification et imperfections intentionnelles. P2: horloges/oscillateurs. Ne pas ajouter de nouvelles architectures sans accord; préserver le caractère numérique et sortie Float32. Vérifier chemins banque ANY, vault et UI.
### SFX2 — Sfx2Synth, FxRenderSupport
P0: filtres, taux, modulations extrêmes, stabilité, fins de samples, DC, saturation. P1: NJD (LFO/pitch/rate), lickshot, airhorn, sonar, subdrop; tape stop, wheel up, scratch, rewind; coin chime, 1UP, LFSR boom, UFO, jump, riser, BRAAAM, waterphone, slide whistle, spring, hoover. Auditer aussi les autres entrées de l'énumération Sfx2Voice et leur accessibilité. Stéréo et mono, déterminisme. Ne pas supprimer les entrées SFX2 au motif qu'elles sont dites legacy sans vérifier leur usage; ne pas réintroduire l'ancien moteur.

## Validation reproductible
Créer un harness JVM/natif utilisant les vrais moteurs et presets, sans stubs pour les tests d'intégration. Exporter Float32 de test avant mastering et WAV finaux. Inventorier toutes les voix, genres, articulations, seeds, notes, vélocités et taux supportés; matrice de couverture exhaustive des voix, pairwise des paramètres, cas limites ciblés. Vélocités 1/32/64/96/127 et 0 selon contrat. Tester 48/96 kHz et taux internes 192/384 lorsqu'utilisés. Mesurer FFT/STFT, F0 en cents, T20/T60, attaque, crest factor, RMS, peak, true peak, DC, THD/THD+N lorsque pertinent, énergie repliée par comparaison à une référence suréchantillonnée convergée, stéréo/corrélation, déterminisme, CPU/mémoire et annulation. Comparer aux références acoustiques/licenciées et baseline; documenter provenance, alignement, niveau et limites. Ne pas confondre bruit voulu et distorsion. Conserver les WAV de référence et rapports hors dépôt si volumineux.
Critères proposés à calibrer après baseline: zéro NaN/Inf, zéro crash, zéro fuite de réservation, aucune quantification prématurée; erreur F0 <= 5 cents sur voix accordées stables; durées d'enveloppe synthétiques <= 2% d'écart entre taux (hors changement voulu); aucun dépassement du plafond true peak configuré dans l'export masterisé; pas de régression d'aliasing sur cas ciblés; pas de régression CPU/mémoire >10% sans justification mesurée. Ne pas imposer ces seuils aux effets inharmoniques ou pitch glissant. Vérifier absence de clipping involontaire et préservation de la dynamique; rapporter toute exception.

## Passes groupées
1. Baseline, build, socle P0, harness et mémoire. Vérifier toolchain README (SDK 35, NDK 27.2.12479018, CMake 3.22.1, JDK 21), wrapper et CI; restaurer wrapper depuis source officielle vérifiée si manquant. Exécuter tests existants et établir métriques.
2. VA/FM/ADD/808/CHP: corrections P0/P1, voicing et tests de chaque famille; optimisation ciblée.
3. MDL/PRC/LAT/AFR/ASI/MLT: modèles physiques, articulations, références, tests; éviter doublons et divergences entre moteurs.
4. Mastering, exports, banques ENG3, vault, blend, import, performances globales, régressions (hors SFX2, explicitement exclu de P3). Tester WAV PCM24/96 et PCM16/48, mono/stéréo, ZIP/SAF, USB sans modifier le protocole.
5. Livraison: ./gradlew testDebugUnitTest assembleDebug (adapter aux tâches réellement disponibles), lint, tests instrumentés sur Android si disponible, APK, tests SP-404MKII sur matériel si disponible, documentation et ZIP consolidé. Pas de déclaration de validation matérielle sans matériel.

## Règles de travail et livrables
Exécuter les passes sans attendre une validation pour chaque micro-correction réversible. Avant changement risqué ou incompatible, documenter et demander accord. Corriger les échecs avant de poursuivre. Ne pas réécrire les moteurs sans justification. Créer validation/DSP-REFINEMENT-ROADMAP.md, validation/DSP-BASELINE.md, validation/DSP-RESULTS.md et tests versionnés. Après chaque grosse passe: fichiers modifiés, commandes exactes, résultats, métriques avant/après, régressions, blocages, reste à faire, archive consolidée. Distinguer test isolé, intégration, build et matériel. Si un outil manque, réaliser les autres tâches possibles et indiquer le blocage exact. Ne jamais inventer de résultats ni marquer une tâche terminée sans preuve.

## Future CHP V2 (after current DSP remediation)
- AUTHENTIC: faithful per-chip limitations, clocks, registers and DACs.
- EXTENDED: flexible modulation, oversampling, architecture hybridization and modern processing.
- Preserve existing presets and seeds; validate both modes independently. Not implemented yet.

## MDL C1.7
Analytical extreme-Q stability: 45,000 static and 60,000 interpolated matrices passed at 48/96 kHz. See validation/mdl-c17. Android and acoustic reference tests remain open.

### SH1 — Shatta
Implemented: 808 dedicated patch and groove, 99 BPM. Pending: VA/FM/MDL/ADD/CHP/PRC/LAT and runtime validation.

## CAR1–CAR3: Caribbean modal prototype
- BELE and GWO_KA appended to MDL genre enum; dedicated 16-pad profiles, existing explicit genre paths unchanged. Wildcard selection changes.
- Existing modal renderer reused; heel bend is a pitch-envelope approximation, chacha is a noise/resonator approximation, not a granular collision model. Frequencies and 100 BPM suggestion are provisional, not measured traditional values.
- validation/car1/run.sh: 64 successful raw patch renders at 48/96 kHz; deterministic patch generation and finite nonzero output. Peripheral stubs; full kit generator and Android build not compiled by this harness.
- Next: physical heel damping and chacha collision model, PRC/LAT integration, reference recordings and rhythm transcription; preserve SH1 and CHP roadmap.

## CAR4 — provisional Caribbean PRC/LAT banks
BÈLÈ and GWO KA: 16 pads each per engine. Shared voicing table compiled and tested; full engines not compiled. Existing synthesis reused; PRC wood/shaker approximations, no dedicated heel or granular model. Groove fallback unchanged.

## CAR5a — LAT collision overlap
Replaced overwrite of the previous shaker collision with signed exponential superposition. Applies to non-scrape LAT shakers including Chacha; existing shaker waveforms change. 16,000 standalone Kotlin analytical checks passed at 48/96/192/384 kHz. Full renderer build, audio tests, dedicated Chacha calibration, Tibwa/heel and traditional groove transcription remain pending.

### CAR5b
PRC rim frequency, bloom duration and spectral continuity corrections implemented. Isolated helper tests passed; full renderer and acoustic validation pending.

### CAR5c
Shared provisional heel pressure and modal damping in PRC/LAT; opt-in patch flag. 5490 helper checks passed. Full renderer and persistence not verified; Chacha refinement pending.

### CAR5d
LAT Chacha: dedicated Poisson collisions and gourd resonance; isolated Kotlin tests passed at four rates. Full renderer and persistence pending.

### CAR6 — partial acoustic integration, fragmented validation
PRC Chacha and cavity flag integrated; 192 finite nonzero renders across MDL/PRC/LAT at 48/96 kHz passed using isolated JVM renderer harnesses (validation/car6). Full kit generation, Android build, persistence, FFT, acoustic calibration, MDL granular Chacha and membrane-cavity coupling remain open.

### CAR6 — MDL Chacha
Dedicated Poisson grain excitation enabled only for Chacha profiles, with gourd bandpass and independent seeded RNG. Isolated MDL renderer compiled and 64 finite non-silent renders passed at 48/96 kHz. Acoustic calibration, FFT, persistence, membrane-cavity coupling and Android build remain open.

### CAR6 consolidated acoustic pass
- PRC and MDL cavity tuning 0.65 × fundamental, Q 2.4 for Caribbean drum profiles only; MDL cavity driven by weighted modal sum. This is feed-forward, not a calibrated bidirectional physical model.
- PRC Chacha stops new collisions after gesture duration.
- Isolated renderer compilation and 192/192 finite non-silent renders with FFT centroid and RMS: `validation/car6/*-final.csv`. FFT uses first 4096 samples with Hann window. No clipping peaks above 1 in this set; no perceptual loudness normalization applied.
- Gson flag regression tests added, not executed. Android build blocked by missing gradle-wrapper.jar (see android-final.log). Acoustic calibration and full app integration remain unverified. CAR7 can proceed independently, but release validation remains open.

### CAR7 initial
Nine original Caribbean-inspired practice grooves integrated in sequencer presets and AUTO routing for MDL/LAT/PRC. Isolated grid tests passed. Not authenticated transcriptions; ternary scheduling, accents, microtiming, reference research and Android integration remain open.

### CAR7b — expressive MIDI export
Nine original practice loops now export deterministic per-hit velocities and microtiming; WOULE, PADJANBEL and BELE_PIK use experimental 12-position ternary quantization. Native preview/editor and persisted grid remain 16 steps; swing override is not applied to Caribbean MIDI. No authentic transcription claim. Isolated performance helper tests passed; full exporter/Android integration and Makè variations remain open.

### CAR-FINAL partial
Native preview supports 12/16 subdivisions through JNI masks; existing binary patterns unchanged. Host C++ regression and isolated Kotlin groove tests pass. Native velocity/microtiming, dedicated electronic genre presets, Android/JNI build and musicological validation remain open. No claim of complete integration.

### CAR-FINAL native velocity
Per-step/pad gains transmitted through JNI, fixed-size bank, legacy gain unity. Kotlin groove tests and C++ regression including half-gain sample passed. Native microtiming, electronic presets and Android/JNI build remain open (wrapper JAR absent).

### CAR-FINAL timing
Native per-pad causal delays 0–12 MIDI ticks (480 PPQN), signed offsets shifted +6 ticks except first step. Host C++ onset test and nine Kotlin groove tests pass. SHATTA zero delays. Android/JNI and external MIDI event consumer not tested; electronic presets pending.

### CAR-FINAL-4 — ADD
Shatta, Bèlè and Gwo Ka spectral presets implemented; provisional acoustic targets. Groove regression passed; full compilation and listening validation pending. Next: CHIP.

### CAR-FINAL-5 — CHIP
Three Caribbean profiles integrated in source; isolated groove tests 10/10. CHIP compilation and acoustic validation pending.

### CAR-FINAL-6 — MEM
Added Shatta membrane kit with groove-aligned kick/rim slots, role-specific damping and tension bloom; preserved Bèlè/Gwo Ka voicings. BPM 99/100/110. Isolated groove harness: 10/10. Full engine and Android compilation and acoustic validation pending.

### CAR-FINAL-7 AFR
Added Shatta, Bèlè and Gwo Ka AFR kits with existing percussion renderers, automatic grooves and BPM. Groove harness passed; full AFR/Android build and acoustic validation pending.

### CAR-FINAL-9 ASI rollback
Removed Shatta, Bele and Gwo Ka from ASI by restoring pre-CAR-FINAL-8 sources. Other engines unchanged. ASI excluded from Caribbean integration scope. Full Android build not run.

### CAR-FINAL-11
808: added BELE and GWO_KA bass accompaniment profiles, BPM and monophonic groove mapping. Build and acoustic validation pending. ASI/MLT/SFX excluded.

### CAR-FINAL-12
MDL Shatta: dedicated modal kit, 99 BPM, groove routing; Gwo Ka 110 BPM. Build and listening validation pending.

### CAR-FINAL-14 — LAT
Added dedicated Shatta 16-pad hand percussion kit (99 BPM), groove routing and Gwo Ka BPM 110. Static checks passed; full compilation and acoustic validation pending.

### CAR-FINAL-15 — Cross-engine inventory
- README inventory: 12 ENG1/ENG2 engines plus 6 ENG3 instrument banks; PRC is membrane synthesis, not a separate MEM engine.
- Nine included engines: VA, FM, MDL, ADD, 808, CHP, PRC, LAT, AFR. ASI, MLT, SFX excluded by request.
- Static enum/BPM/groove-reference checks: 27 profiles; excluded enums checked. Isolated groove test: 10 cases passed.
- ENG3 dedicated instrument banks are not independent genre selectors; no new profiles added there.
- Full engine compilation, Android/JNI, kit rendering and acoustic validation remain outstanding. Gradle wrapper JAR absent.
- Next: CAR-FINAL-16 rhythmic authenticity, then CAR-FINAL-17 acoustic calibration.

### CAR-FINAL-16
Added original BELE_DOU_VAR, LEWOZ_VAR and SHATTA_VAR presets; expressive Shatta velocity and microtiming. Host groove tests: 12 cases passed. Variants are not authenticated transcriptions; full Android and acoustic validation pending.

### CAR-FINAL-17 — host render baseline
Fixed duplicate pressure declaration in HandPercSynth (heel pressure distinct from cavity excitation). Host Kotlin compilation with 1800 MB heap and language version 2.0 succeeded; Android-dependent sources and KitShaper processing excluded (actual type declarations extracted). Seed 17: 27 kits, 432 nonempty/nonzero pads. PCM rail hits: CHP 1021, ADD 1, all others zero. Max absolute mean DC 32.60 PCM units (CHP). Raw PCM metrics in validation/carfinal17/render.csv; reproducible run.sh. Rail hits are not proof of upstream clipping; investigate limiter and gain staging before calibration. No gain changes yet. Android/JNI and listening/reference validation pending.

### CAR-FINAL-17B — Output headroom
- Post-chain output gain applied after anti-alias filtering, before float capture and PCM conversion: CHP 0.60, ADD 0.90; other engines unity. Applies to all genres in these two engines. Internal saturation is unchanged.
- Incremental Kotlin host compilation against CAR-FINAL-17 baseline JAR succeeded. All 432 pads rendered (seed 17); no silent pads or full-scale samples. CHP peak 30832, ADD peak 30616. Other seven engines have identical reported metrics.
- Baseline CSV and updated CSV retained in validation/carfinal17. Baseline rail counter omitted -32767; final peak confirms neither rail is reached. Full Android/JNI build, other seeds and listening tests remain pending.

### CAR-FINAL-17C — Multiseed audit
10 seeds (17–26), 4320 pads, 0 rail samples, 0 silent pads, maximum absolute DC 3.610 PCM units. Crest factor and zero-crossing rate recorded; no FFT or velocity response test. Host incremental compilation with baseline and 17B patch JARs; Android and listening validation pending.

### CAR-FINAL-17D — AFR headroom and targeted spectral audit
See validation/carfinal17/CAR-FINAL-17D.md and CSV reports. 4320 raw renders and 40 targeted velocity/FFT tests completed. Android/JNI, KitShaper and listening validation pending.

### CAR-FINAL-17E/F — host shaping audit
Extracted the existing headroom functions into KitHeadroom (AudioDecoder delegates); KitShaper uses the same functions directly. Incremental host compilation succeeded. See validation/carfinal17/shaping-consolidated.csv for measured 48 kHz mono CLEAN outputs, seed 17, three dynamics and three tails. Spectral centroid is a 256-sample onset DFT, not a full-spectrum or authenticity validation. Stereo, 96 kHz, mastered PCM16, actual velocity sweeps and Android remain pending.

### 17EF export audit (partial)
Host incremental compilation: VA/FM/MDL 96 comparisons each, 288 total. HARD/FULL, seed 17, mono/stereo Float32 96 kHz and mastered PCM16 48 kHz. Remaining engines not executed due to execution timeout. No production DSP changes. Velocity and acoustic validation pending. Reproduce with validation/carfinal17/run-export.sh ENGINE.


### CAR-FINAL-17EF export audit completion
864/864 unique pad/channel comparisons recorded (HARD/FULL, seed 17), Float32 96 kHz and mastered PCM16 48 kHz. No silent or full-scale output in CSV. All six additional engine logs empty; launcher timed out after CSV completion, exit codes unavailable. Velocity sweep and Android/JNI validation remain pending. No production DSP changes.

### CAR-FINAL-17F velocity audit
Host incremental compilation and per-engine execution: 1728 raw PCM renders, seed 17, velocities 32/64/96/127, onset-window FFT 8192 at 48 kHz. CSV reports in validation/carfinal17. RMS monotonicity exceptions require review; no production DSP changes. Android and acoustic reference validation remain open.

### CAR-FINAL-17F — PRC diagnostic closure
Targeted Tibwa 1 diagnostic: compare total energy and zero-padded fixed 120 ms RMS across four velocities and ten kit seeds. Seed 17 reproduces the previous whole-file RMS inversion due to variable trimmed duration. No production DSP change. See validation/carfinal17/prc-velocity-diagnostic.csv and PrcVelocityDiagnostic.kt. Host incremental compilation only; Android/JNI and acoustic reference listening remain pending.

### Reprise P0-A — ordre des verrous
Correction de l'inversion potentielle entre admission mémoire et admission des workers : exécution séquentielle si le thread détient déjà le verrou mémoire. Cinq suites JVM réussies (`validation/p0/run.sh`), avec stub 808 limité aux tests de workers. Le budget reste cumulatif et non une mesure du pic réel. Cartographie haute résolution, benchmarks, Android/JNI et wrapper restent ouverts. Aucun changement des presets caribéens.

### P0-B — première passe rééchantillonnage
Coefficients FIR de décimation mis en cache (65 taps), sans changement de formule ni ordre des opérations. Test JVM : DC mono/stéréo, isolation des canaux, entrée vide, RMS à 1 kHz 0.7066304 et à 32 kHz 0.0000254384 (entrée 96 kHz). Reproduction : `validation/p0/run-rate.sh`. Cartographie partielle : VA/FM/MDL/ADD utilisent des renderers Float directs dans KitShaper, autres patches passent par FloatRenderCapture.direct (shadow vide exigé). Audio stocké sans patch ou préservé sans recette provient de PCM16 ; aucune restauration de précision possible. Blend/import/native restent à auditer. Pas de benchmark CPU/mémoire ni de validation Android dans cette passe.

### P0-C — audit des frontières PCM et mastering
PadBlender lit et stocke des ShortArray, mixage interne Float32; AudioDecoder stocke du PCM16; NativeAudio.load accepte ShortArray. Ces frontières ne sont pas supprimées dans cette passe. ExportDspMastering rejette désormais les canaux invalides, trames incomplètes, fréquence non positive et plafond non fini ou positif. Tests JVM de limites, silence, non-finis, isolation stéréo, dithering déterministe et plafond Catmull-Rom à 48/96 kHz : voir validation/p0/mastering-results.log. Chronométrage indicatif sur hôte, pas un benchmark Android ni une mesure du pic mémoire. Aucun changement des presets. Migration du stockage, audit JNI complet et validation Android restent ouverts.

### P0-D1 — optional mono Float32 storage (partial)
KitPad can bind and resolve a high-resolution mono buffer. Replacement or mutation of legacy PCM invalidates resolution; metadata-only copies preserve it. Host holder checks and extracted KitPad copy checks passed. No production caller binds Float32 yet; stereo, persistence, memory retention of stale holders, Blend/Import/export integration and Android compilation remain open. Do not enable production binding before these are addressed.

## P0-D2 — Blend Float32
Mono/stereo float buffers retained in KitPad and consumed by PadBlender. Six host checks passed using extracted KitPad and previous DSP jar (Kotlin language 2.0). Android, persistence, memory budget and export integration pending.

### P0-D3-A
Native 48 kHz WAV high-resolution buffer added; PCM24/32 and IEEE float. Legacy PCM retained. Host fixture checks PCM24, float sanitization and PCM16 fallback. Resampling, slicing and Android validation remain open.

### P0-D3-B — WAV Float32 resampling
Implemented Blackman-windowed sinc resampling for non-native WAV rates, with 48 MiB audio-buffer budget and cancellation. Host checks 7/7. MediaCodec, slicer propagation, Android build and performance benchmarking remain pending.

### P0-D3-C (partial)
High-resolution slice rendering now uses Float32 fades, sinc pitch conversion, color, headroom and KitPad binding. Boundary detection still uses PCM16; Android and end-to-end tests pending.

### P0-D3-C — boundary migration
Transient channel analysis, peak ranking and silence trimming now use the matching Float32 buffer when available. Existing detection thresholds retained. WAV/resampling host regression 7/7; full slicer compilation and integration tests still pending.

### P0-D3-C — bounded resampling
Float resampler output and kernel radius bounded; imported high-resolution pitch output capped at existing eight-second pad duration. Added mono/stereo output-cap regression checks. Extreme rate ratios may have reduced stopband rejection due to radius cap. Full SampleSlicer integration, Android build and Vault migration remain pending.

### P0-FINAL — grouped work, partial
- Vault optional little-endian `.f32` sidecars for mono/stereo, with bounded size, finite/range and frame-count checks; legacy PCM remains. ZIP allowlist, export and staged import updated. Existing total ZIP budget retained. No cryptographic integrity or sidecar presence manifest yet.
- Stored audio Float32 now used by KitShaper high-resolution export fallback; 48 kHz stored audio is upsampled, not native 96 kHz.
- Host PcmStorageIo test: 4 checks passed. Full Vault/ZIP integration, SampleSlicer compilation, export regression, JNI and Android build remain open. Do not mark P0 complete.

### P0-FINAL — memory and regression follow-up (still partial)
Float holder equality/hash no longer copies sample arrays; playback identity uses weak reference. Stale holders can still retain snapshots and Float32 arrays until discarded. Resampler validates channel count before division and enforces output cap even at equal rates. Host holder 9 checks, WAV/resampler 11 checks, existing storage test jar 4 checks. Android test invocation failed: gradle-wrapper.jar missing. Full KitPad/SampleSlicer/Vault integration, JNI, export regression and Android remain open. Do not mark P0 complete.

### P0 — invalidation définitive du cache Float32
Le holder libère son payload lors de la prochaine consultation après mutation détectée ou collecte du PCM original. Une copie KitPad avec un autre PCM ne détruit pas le cache du pad original. Test JVM du holder : 10 contrôles réussis, dont non-résurrection après mutation détectée. Nettoyage non immédiat sans consultation. Intégration Vault/Slicer/JNI/export et P1 non validés. Compilation Android exclue à la demande.

### P0 — remplacement PCM Vault
Suppression du sidecar Float32 obsolète avant remplacement PCM; 5 contrôles JVM réussis. En cas d’échec du remplacement, le sidecar peut être perdu mais ne sera pas associé au mauvais PCM. P1 et intégration complète non validés.

### P0 — staging PCM
Fichiers temporaires uniques; invalidation du sidecar seulement après écriture et fsync du PCM temporaire, même si le PCM quantifié est identique. 7 contrôles JVM réussis. Un échec du renommage après invalidation peut encore perdre le sidecar. P0 intégration et P1 restent ouverts; Android exclu.

### P0 — Vault rollback
Sidecar staged by rename and restored if PCM publication fails. Host checks 11/11 including injected failure. Crash recovery and concurrent writers not validated; P0 integration and P1 remain open. Android build excluded.

### P0 — validation hôte complémentaire
Accès PCM/Float32 sérialisés au niveau des opérations PcmStorageIo (pas une transaction Vault multi-fichiers). Tests stockage 11/11, tests AudioCore C++ réussis, export 24 cas WAV et 5 entrées invalides, DC/stéréo/anti-alias réussis sur les sources actuelles. Compilation Android exclue à la demande. JNI Android, intégration SampleSlicer/Vault, récupération après crash et mesure du pic mémoire restent ouverts; P0 non clôturé.

### P0 — SampleSlicer host integration
Six host scenarios passed using current SampleSlicer, extracted pure AudioDecoder and KitPad, current color/headroom/holder and precompiled car17audit DSP dependencies. Mono/stereo equal and single slicing, legacy PCM16 and +12 semitone pitch. Patch types are fixtures; Android, full Vault integration, JNI, crash recovery and peak memory remain open. No production code changed in this test pass.

### P0 — Vault storage integration
Removed erroneous Float32 restoration statements from readIndex (undefined pcmFile/pad); restoration remains in loadKitPads. Current PcmStorageIo passed 64 host checks across 16 mono/stereo pad pairs. Full JSON/ZIP Vault integration, crash recovery, JNI and peak memory remain unverified. Android build excluded.

### P0 — ZIP Float32 presence manifest
Export records mono/stereo Float32 masks; import checks declared masks before publishing revisions. Legacy archives without masks remain accepted. Source change only; JSON/ZIP integration not executed (org.json host dependency unavailable). JNI, crash recovery and peak memory remain open. Android excluded.

### P0 — Vault durability ordering
Directory fsync added before PCM publication and after publication/rollback cleanup. Orphan rollback files are not restored automatically (ambiguous commit state). Host storage tests: 64 + 11 checks passed. Actual crash recovery, JSON/ZIP, JNI and peak memory remain open. Android excluded.

### P0 — Vault recovery
Atomic PCM publication and rollback names linked to staged PCM; recovery restores only an uncommitted transaction with surviving staging file. Legacy/ambiguous backups discarded. 83 host checks passed (8 simulated recovery, 64 storage, 11 rollback). Requires atomic rename support and single process ownership. Real power-loss, JSON/ZIP, JNI and peak memory remain unverified. Android build excluded.

### P0 — process crash and bounded storage heap
Two separate JVM halt/restart scenarios passed (before and after atomic PCM publication; six assertions). Sixteen sequential maximum-duration stereo storage roundtrips passed under 64 MiB heap. Not a power-loss test or whole-kit peak memory measurement. JNI/Oboe and Vault JSON/ZIP integration remain unverified; Android build excluded. P0 remains open.

### P0 — grouped host closure evidence
Current PadFloatAudio compiled with WholeKitMemory.kt: 48 checks passed retaining 16 maximum-duration stereo holders (8 s at 48 kHz), heap limit 192 MiB, peak RSS 216276 KiB. This measures holders, not full application or export concurrency. Existing native host binary rerun successfully (SPSC, timing, swing, live 808, callback allocations); not a fresh JNI/Oboe build. JSON/ZIP integration and actual JNI/Oboe remain unverified; Android compilation excluded by request. Original P0 criteria remain open where not demonstrated, including exhaustive rate/alias audit and comparative benchmarks. Do not mark complete.

### P0 — reproducible native host build
CMake now separates Android/Oboe from standalone AudioCore tests; fresh Release build and CTest passed. See validation/p0close/native-fresh.log and native-sanitizers.log for sanitizer run. Actual JNI/Oboe, JSON/ZIP integration and comparative DSP benchmarks remain open. Android build excluded.

### P0 — fresh common DSP regression
Recompiled and ran validation/p0/run.sh, run-rate.sh and run-mastering.sh on current sources: all seven test entry points passed. Stopband 32 kHz RMS 2.54e-5, passband 1 kHz RMS 0.70663; limiter peak 0.891251 at both rates. Timings 8.81 ms (48 kHz), 7.20 ms (96 kHz) for one second stereo; single-run measurements, not comparative benchmarks. Logs in validation/p0close/*-fresh.log. Worker harness uses Worker808Stub. JSON/ZIP, actual JNI/Oboe and exhaustive comparative audit remain open; Android excluded. No production change.

### P0 — comparative FIR benchmark
Baseline converter from P0-A compared against current cached FIR on identical 192000-sample stereo input. Bit-exact output; 20 paired runs after warmup, alternating order: median baseline 6.132 ms, current 5.850 ms. Host only; no full-engine or comparative memory benchmark. Reproducible sources and log in validation/p0close. JSON/ZIP and actual JNI/Oboe remain unverified; Android compilation excluded. P0 not fully closed.

### P1 group — première correction VA/FM/CHP
VA: cache de normalisation diode Bridged-T (formule inchangée). FM: garde spectrale symétrique en fréquence signée. CHP: correction du résidu PWM lorsque le seuil se déplace en sens relatif inverse ou reste stationnaire. Tests hôte des supports avec dépendances CAR17 précompilées: 7014 contrôles, plus régressions ADD et FM (voir validation/p1group/results.txt). ADD et 808: supports compilés, pas de changement de voicing. Mesures audio des cinq moteurs et validation spectrale PWM restent ouvertes; P0 JSON/JNI reportés, Android exclu.

### P1 — five-engine host render smoke test
808: removed unreachable pre-warm branch (condition was subsumed by preceding branch); no intentional voicing change. Recompiled Sub808Synth and FiveEngineAudit against CAR17 baseline and P1 support jars. 240 nonempty/nonzero pads across VA/FM/ADD/808/CHP, three Caribbean profiles, seed 17; metrics in validation/p1group/five-render.csv. Baseline dependencies are precompiled, so this is not a full current-source integration or reference acoustic validation. ADD/808 voicing and broader P1 criteria remain open. Android excluded.

### P1 — current ADD/CHP saturation regression
Recompiled ChipDrumSynth, AdditiveVoiceRenderer and SynthAudioCommon from current sources against P1/CAR17 dependencies. FiveEngineAudit: 240 pads, zero full-scale PCM16 samples across all five engines; ADD peak 30616, CHP peak 30832. Previous saturation was measured with stale precompiled renderers. No production modification in this pass. Remaining dependencies precompiled, no full-source integration or acoustic reference validation. Android excluded.

### P1 — 808 chromatic tuning audit
73 clean 808 renders, MIDI 12–84, zero-crossing interpolation over 100–600 ms, all within 15 cents and no full-scale peak. See validation/p1group/tuning.csv and TuningAudit.kt. Uses current renderer jars and precompiled dependencies; no production change, no distorted-preset or ADD spectral validation. Android excluded.

### P1 — 808 drive spectral audit
80 renders across four drive characters, five drive levels and MIDI 24/36/48/60. Hann-window projections at fundamental, second and third harmonics; peak and full-scale counts recorded in validation/p1group/drive.csv. 78 renders without full-scale samples; MIDI 36 at drive 1 produces 4 (TAPE_WARMTH) and 19 (WAVEFOLD) full-scale samples. Investigate headroom before changing voicing. Full-scale samples alone do not prove clipping. Host dependencies partly precompiled; no production change. ADD spectral audit and Android-independent P1 closure remain open. Android build excluded.

### P1 — 808 output headroom
Sub808Synth applies 0.90 fixed gain after post-chain decimation, before FloatRenderCapture and PCM16 conversion. This reduces all 808 output levels by 0.915 dB without introducing another nonlinear stage. Current renderer recompiled against P1/CAR17 host jars; DriveAudit 80 renders, zero full-scale samples, maximum PCM16 magnitude 29567. CSV in validation/p1group/drive-headroom.csv. Broader preset coverage, ADD spectral validation and Android-independent P1 closure remain open. Android build excluded.

### P1 — ADD spectral survey
672 nonzero pad renders across all 21 concrete ADD genres and seeds 17/91. First 1024 samples at 48 kHz analyzed with Hann FFT; CSV records peak, RMS, centroid and energy fraction above 19.7 kHz. All spectra finite and nonzero. This is a survey, not an aliasing proof or acoustic reference comparison. Uses current renderer jar and partly precompiled CAR17 dependencies. No production change; Android excluded; P1 remains open.

### P1 — VA/FM/CHP spectral survey (partial)
ThreeSpectrumAudit.kt compiled on host against current P1 and precompiled CAR17 jars. Execution timed out after 1888 complete pad rows (VA 1152, FM 528, CHP 208). Maximum upper-band energy fractions 0.013939, 0.060899, 0.018748 respectively. VA/FM reached PCM full scale; investigate gain staging, not proof of clipping. First 1024 samples only; no acoustic reference or aliasing proof. No production changes. P1 remains open; Android excluded.

### P1 — VA/FM output headroom
Both renderers now set PostChainProcessor.outputHeadroom to 0.90 after decimation and before Float32 capture/PCM conversion, consistent with 808. Host compilation succeeded; targeted 160-pad survey across five affected genres and seeds 17/91, using current VA/FM/808 renderer jars and partly precompiled dependencies. See validation/p1group/vafm-headroom.csv. Fixed gain reduces nominal output by 0.915 dB; no new nonlinear processing. Full spectral coverage and acoustic reference validation remain open. Android excluded.

### P1 — current-source headroom survey continuation
Ran `timeout 22s kotlin -classpath /tmp/vafmhead.jar:/tmp/p1headroom.jar:/tmp/p1current.jar:/tmp/p1extra.jar:/tmp/p1support.jar:/tmp/car17audit.jar:/tmp/three-spectrum.jar com.dedanche.sp404companion.core.audio.ThreeSpectrumAuditKt` on host. Partial results in validation/p1group/three-current.csv; timeout before complete matrix. No production changes. Dependencies partly precompiled; acoustic references and full P1 closure remain open. Android excluded.

### P1 — completed split spectral matrix
Compiled SplitSpectrumAudit.kt with Kotlin 1.9 experimental K2 (`-language-version 2.0`) against the existing P1/CAR17 host jars. Six independent runs completed: VA 1152, FM 608, CHP 416 pads, seeds 17/91. CSV and logs in validation/p1group/split-*. First 1024 samples FFT; partly precompiled dependencies, no production changes. Acoustic reference and full-source integration remain open; Android excluded.

### P1 — fresh source integration
Fresh Kotlin K2 host compilation of all core/audio sources except Android-dependent AudioDecoder, PadPreviewPlayer, NativeAudio and SampleSlicer, plus ExportRateConverter and FiveEngineAudit; no precompiled DSP dependencies or stubs. 240 pads rendered across five engines and three Caribbean genres, seed 17. See validation/p1group/full-fresh-compile.log and full-fresh-render.csv. Acoustic reference comparison and exhaustive fresh-source coverage remain open; Android excluded. No production changes.

### P1 — fresh-source five-engine matrix (partial)
FreshMatrix.kt compiled with Kotlin K2 and -Xfriend-paths against the freshly built p1fullfresh.jar (no stale DSP dependencies). Ten engine/seed runs launched concurrently; host timeout interrupted six. 2816 complete pad rows: VA 448, FM 512, ADD 608, 808 832, CHP 416. Both 808 and CHP seeds completed; three 808 pads reached full scale at seed 17. Investigate before closure. CSV/logs included. No production changes. Acoustic references unavailable in this pass; Android excluded. P1 remains open.

### P1 — 808 headroom regression follow-up
Reduced Sub808Synth post-decimation fixed gain from 0.90 to 0.80 (additional 1.02 dB). Recompiled changed renderer with Kotlin K2 against fresh-source host integration jar. Seed 17 full 808 matrix recorded in validation/p1group/808-final-17.csv and log. This is a fixed gain adjustment, not an acoustic reference validation. Other incomplete matrices and Android-independent acoustic validation remain open; Android build excluded.

### P1 — completed FM and corrected 808 matrices
Host runs using fresh-source integration jar and corrected 808 renderer overlay: FM seeds 17/91 and corrected 808 seed 91 completed, no full-scale PCM samples. CSV/logs in validation/p1group. No production changes. VA/ADD incomplete fresh matrices and acoustic reference comparison remain open. Android build excluded.

### P1 — completed fresh-source VA/ADD matrices
Ran FreshMatrix against fresh-source p1fullfresh.jar and corrected 808 overlay, VA and ADD seeds 17/91. All four runs completed (1152 VA, 672 ADD); reports final-VA/ADD-*.csv and logs. No production changes. Numerical matrix complete across five engines (3680 pads total); acoustic reference comparisons and remaining roadmap criteria are not certified. Android build excluded.

### P1 — consolidated numerical acceptance / acoustic gate
Revalidated all 3680 unique matrix rows with closure.py (finite metrics, nonzero RMS, peak below full scale, valid spectral bounds). Fresh current 808 overlay tuning rerun: 73 notes, all within 5 cents. Reports closure.log and tuning-final.csv. No production changes. No reference WAV files found in project; acoustic fidelity, rate-paired envelope/aliasing tests and comparative full-engine performance are not certified. Numerical matrix and clean 808 tuning accepted; acoustic gate remains open, not a full P1 certification. Android build excluded.

### P2 — headroom regression
Seed 17: AFR 272, MLT 352, PRC 240, zero full-scale after correction. Post-decimation gain 0.80; AFR pluck waveguide 0.60. Three modified Kotlin files compiled against previous full DSP JVM build; full fresh integration and seed 91 pending. No Android build. Acoustic acceptance pending.

### P2 — fresh source multiseed matrix and ASI correction
Fresh host Kotlin K2 compilation of core/audio (excluding Android-dependent AudioDecoder, PadPreviewPlayer, NativeAudio, SampleSlicer), ExportRateConverter and PhysicalMatrix, without precompiled DSP dependencies. All 3392 renders completed, seeds 17/91. One ASI full-scale pad (TIBETAN_SINGING, seed 91, pad 7); set ASI PostChainProcessor.outputHeadroom to 0.80 after decimation. Recompiled ASI against fresh jar and reran both seeds (448 pads, maximum PCM peak 26708, zero full-scale). Consolidated matrix 3392/3392 without full-scale; logs and CSV under validation/p2group. ASI fixed gain -1.94 dB; acoustic reference, rate-paired and performance acceptance remain open. Android build excluded.

### P2 — screening spectral consolidé
Analyse des CSV finaux des deux seeds, six moteurs : médiane et maximum de la fraction énergétique au-dessus de 19,7 kHz, identification des cas extrêmes. Rapport validation/p2group/spectral-screen.csv. FFT de 1024 échantillons en début de rendu : indicateur de bande haute, pas une mesure d’aliasing ni une validation acoustique. Aucun changement DSP. T60, comparaison inter-taux et performances restent ouverts.

### P2 — paired Float32 rate screening
RatePair.kt compiled against fresh P2 host jar and corrected ASI overlay. Six selected genres, seed 17, 96 pads / 192 Float32 export renders at 48/96 kHz, all finite. 10 ms block RMS decay proxy from maximum to last block above -60 dB; not fitted physical T60. Two LAT MERENGUE_BACHATA pads exceed max(10 ms, 2%); maximum difference 30 ms. Other selected pads pass this screening. CSV includes render wall times (concurrent runs, not controlled CPU benchmark). No production changes. Full rate matrix, aliasing, controlled CPU/memory and acoustic acceptance remain open. Android excluded.

### P2 LAT — excitation clock correction (2026-11-26)
LatVoiceRenderer holds seeded noise over two internal ticks at 96 kHz, retaining the 48 kHz excitation sequence. Incremental Kotlin compilation against the P2 JVM build succeeded. MERENGUE_BACHATA paired rate tests, seeds 17/91: maximum measured decay discrepancy 30 -> 20 ms and 30 -> 0 ms respectively. Seed 17 pad 9 remains unresolved; 10 ms window metric is not sufficient to certify 2% T60. CSV reports in validation/p2group/rate-LAT*.csv. Full spectral, acoustic and performance regression pending; Android build excluded.

### P2 — grouped rate and spectral regression
Current LAT and ASI overlays on fresh P2 host build: sequential seed 91 rate pairs for six selected genres, 96 pads / 192 finite Float32 renders. MDL SHATTA pad 15 (0.92/0.89 s) and AFR SHATTA pad 7 (0.62/0.60 s) exceed screening tolerance; LAT seed 91 passes. Process wall time 2.23–5.04 s and peak RSS 84,836–127,392 kB, including JVM and kit generation; not comparative CPU/memory acceptance. LAT full spectral matrix rerun on seeds 17/91, 544 pads, maximum PCM peak 32024, upper-band maximum 2.121%; no full-scale. Reports group-rate-* and group-spectrum-* under validation/p2group. No production change in this pass. LAT seed 17 pad 9, MDL/AFR rate differences, actual aliasing, acoustic references and comparative benchmarks remain open. Android excluded.

### P2 — integrated energy decay diagnostic
Added DecayFit.kt: 1 ms integrated energy bins, reverse cumulative energy, least-squares fit from -5 to -35 dB extrapolated to 60 dB. Ran LAT MERENGUE_BACHATA seed 17 and MDL/AFR SHATTA seed 91 using current overlays; 48 pads / 96 rate-paired renders. This is a complementary decay estimator, not a physical T60 certification; non-exponential transients and finite tails can bias it. No production change. Reports fit-*.csv/log. Remaining rate differences require investigation before changing excitation or damping. Android excluded.

### P2 — expanded decay matrix
Current LAT/ASI overlays and fresh P2 JVM base, DecayFit harness: SHATTA for MDL/PRC/LAT/AFR, TAIKO_MATSURI for ASI, CONCERT_MARIMBA for MLT, seeds 17/91. 192 pads / 384 finite paired renders; 189 within 2% using absolute T48/T96 minus one. Exceptions MDL seed 91 pads 3 (2.549%) and 4 (2.274%), LAT seed 17 pad 6 (2.742%). Reports extended-*.csv/log. No production changes. Selected genres only; aliasing, acoustic references and comparative performance acceptance remain open. Android excluded.

### P2 — MDL excitation clock correction
ModalVoiceRenderer now holds source and wire noise across the extra 96 kHz ticks, preserving the 48 kHz RNG clock. Incremental Kotlin compilation against fresh P2 host base succeeded. SHATTA, BELE and GWO_KA, seeds 17/91: 96 pads / 192 finite paired renders, all within 2% estimated decay tolerance. SHATTA seed 91 pad 3 improved from 2.549% to 0.008%, pad 4 from 2.274% to 0.313%. Reports mdl-clock-*.csv. LAT SHATTA seed 17 pad 6 remains open; full spectral regression, aliasing, comparative performance and acoustic acceptance not certified. Android excluded.

### P2 — MDL full spectral regression
Reran all MDL genres, seeds 17/91, using the corrected MDL overlay on the fresh P2 host build: 672 PCM renders. Reports mdl-final-*.csv/log. No new production changes. LAT residual, actual aliasing, comparative performance and acoustic acceptance remain open. Android excluded.

### P2 — LAT ridge clock trial
Compiled trial aligning ridge hazard increments to the 48 kHz internal clock. Eight rate-paired kits (SHATTA, MERENGUE_BACHATA, BELE, GWO_KA; seeds 17/91), 256 finite renders. SHATTA seed 17 pad 6 improved from 2.742% to 1.813%, but MERENGUE_BACHATA seed 91 pad 9 regressed to 5.734%. Trial reverted to preserve baseline; patch retained in validation/p2group for investigation. P2 not closed. Android excluded.

### P2 — additional LAT trial
Compiled ridge clock alignment plus rate-invariant secondary tooth frequency cap; tested SHATTA and MERENGUE_BACHATA, seeds 17/91 (128 finite rate-paired renders). Reports lat-new-*.csv. Trial reverted pending acceptance; no production change. P2 remains open; Android excluded.

### P2 — acceptance decision and handoff
User accepts the LAT SHATTA seed 17 pad 6 estimated decay exception (2.742%, 4.77 ms); retain stable renderer, do not pursue further LAT tuning. Consolidated final per-engine PCM reports checked by close_matrix.py: 3392 unique rows, finite spectral metrics, positive RMS, no full-scale peaks. This is report validation, not a new audio render. Numerical matrix accepted; actual aliasing, controlled comparative CPU/RAM and licensed acoustic reference comparisons remain open and must be carried into global P3 acceptance, not silently marked passed. Android excluded.

### P2 — comparative host performance screening
Sequential seed 17 full physical matrices, base fresh P2 jar versus final MDL/LAT/ASI overlays, same JVM heap cap 512 MiB, GNU time CPU and peak RSS. Twelve process runs; comparison.csv and logs in validation/p2group/bench. Single cold JVM run per configuration, includes kit generation and FFT, not a controlled repeated benchmark or Android realtime measurement. No production changes. Actual aliasing and licensed acoustic references remain open.

### P2 — measured common decimation foldover
AliasProbe.kt compiled and run against the fresh P2 host DSP jar (common PostChainProcessor unchanged by later physical renderer overlays). 68 coherent sine probes at 48/96 kHz, 2x/4x, FIR/IIR, clean drive and 0.01 input amplitude. For inputs >= 0.75 times output rate, worst measured folded amplitude relative to input: FIR -93.43 dB, IIR -45.21 dB. CSV includes transition band; no claim of uniform stopband at Nyquist. This verifies actual common-chain tone foldover, not nonlinear or per-voice aliasing regression. No reference WAV found in tree. Carry per-voice aliasing and licensed acoustic comparison into P3 acceptance; P2 numerical work accepted with LAT exception, full acoustic certification pending. No production change; Android excluded.

### P3 — périmètre et première régression JVM
SFX2 entièrement exclu de P3, moteur conservé sans modification. Compilation Android exclue. Pass18ExportTest et MasteringBoundaryTest recompilés depuis les sources de production et exécutés : 24 cas WAV PCM16/48 et PCM24/96 mono/stéréo, 5 entrées invalides, DC et anti-aliasing du convertisseur, silence, non-finis, isolation stéréo, dithering déterministe et plafond 0.891251 à 48/96 kHz. Logs validation/p3. Aucun changement DSP. ENG3, vault, blend, import, ZIP/SAF, USB physique et recette acoustique restent ouverts.

### P3 — ENG3 / Blend / stockage / import hôte
Blend 6 contrôles, PCM Vault 64, slicer 6 (extraction des fonctions pures et fixtures de patches), ENG3 192 pads via KitShaper, seeds 17/91, jar DSP P2 précompilé. Aucun changement production. Vault JSON/ZIP, SAF, USB physique et fidélité acoustique restent ouverts. SFX2 et compilation Android exclus.

### P3 — protocole USB hôte
ProtocolAudit.kt exécuté contre le jar de production P3 export : 166159 contrôles (septets signés et flags, RFWV mono/stéréo, intégrité MD5 d'en-tête, troncature, budget PCM, entrées aléatoires des parseurs). Aucun changement du protocole. USB physique, SAF, Vault JSON/ZIP et références acoustiques non certifiés. SFX2 et compilation Android exclus.

### P3 — clôture de la passe hôte / registre de recette restante
SFX2 et compilation Android exclus. Vault JSON/ZIP reporté sur décision utilisateur (org.json indisponible). Réexécution des jars hôte avec dépendances précompilées : logs final-*.log et final-*.err. SAF réel et USB physique nécessitent un appareil ; références acoustiques licenciées absentes ; aliasing par voix, performances globales répétées et critères acoustiques P1/P2 non certifiés. Clôture administrative de la passe hôte uniquement, pas de certification intégrale P3. Aucun changement de production.

## Source audit pass 1
See validation/source-audit/REPORT.md. Bounded PCM reads and stream progress/overflow fixes; seven Kotlin checks and native mixer suite passed. Full review remains open.

### Audit source passe 2
Trois protections PCM supplémentaires, 13 contrôles JVM réussis. Voir validation/source-audit/REPORT.md.

### Audit source — passe 3
Transactions PCM : chemins relatifs, rollback sur échec fsync, verrou lecture stéréo. 17 contrôles JVM réussis. Injection fsync et concurrence non testées.

### Audit source — passe 4
Protection des trames USB mutables et bornage fileWrite. 8 cas ciblés + 166159 contrôles de régression JVM réussis. Voir validation/source-audit/pass4.log. USB physique non testé.

## Source audit pass 5 — USB transport
Reject short CDC line coding, unexpected control-line transfer length, and impossible bulk write counts. Avoid integer overflow in batch slicing. Four static checks passed; Android transport compilation, concurrency/timeouts and physical USB remain unverified. No protocol frame changes.

## Source audit pass 6 — USB cancellation and resource lifetime
Move session/framer allocation inside connection cleanup scope; propagate cancellation during best-effort stop and check before returning success; check cancellation before queued replies and after bulk reads; reject impossible read lengths. Preserve short acknowledgement compatibility. Six new static checks and four previous checks passed. Android compilation and physical USB not exercised; dynamic concurrency and timeout tests remain open.

## Source audit pass 7 — USB write cancellation
Check cancellation between bulk write slices and after completion; record pending reply inside write lock; validate drain length and cancellation after drain reads. Five new static checks and ten previous checks passed. Android compilation and physical USB not exercised.

### Source audit 08 — ZIP publication
Preserve publication journal if opening destination may truncate then fail; flag malformed recovery journal as unverified; ensure hash stream progresses on zero-byte reads. Four static checks passed. Android provider failure injection and compilation not performed.

### Source audit 09
SAF: five safeguards, static checks only; ambiguous rename preserves staging, provider tests pending.

### Source audit 10 — Vault ZIP
Reject missing manifest, malformed records, invalid IDs and unsafe staging paths; require creation of unique staging directory. Six static assertions passed. JSON runtime and Android compilation not tested. Legacy incomplete audio handling unchanged.

### Source audit 11 — Vault storage
Shared process lock across storage instances; reject aliased kit/revision paths; require exclusive directory creation; refresh cached index immediately after publication. Six static checks passed. Android/JSON runtime and multi-process concurrency not tested. Global lock serializes independent vaults.

### Source audit 12
- Reject unsupported snapshot versions and unchanged fallback pads in strict restore. Clamp imported mute groups to 0..10. Ignore orphan stereo float sidecars when stereo PCM is absent.
- Four static source checks passed; JSON runtime and Android compilation not performed.

### Source audit 14 grouped
AudioDecoder and SampleSlicer: reject oversized WAV, validate codec buffer bounds and frame alignment, reset input buffer, validate slicer format and zero pad/slice limits, cancellation in PCM conversion. Eight static checks passed. Android compilation and dynamic codec tests not performed.

### Source audit 15 grouped
- ExportRateConverter: sanitize nonfinite samples before interpolation/decimation; clamp double-to-float overflow to finite Float32 range.
- ExportDspMastering: include leading zero-padded interpolation segment in peak measurement, attributing it to first frame.
- Fresh JVM compilation and 50 rate conversion boundary cases passed; existing mastering boundary suite passed at 48/96 kHz. Logs in validation/source-audit-15.
- Android build, pitch-shift and MasterColorProcessor changes not performed in this pass. True-peak remains a Catmull-Rom approximation.

## Audit source 16 GROUPED
MasterColorProcessor: finite Float32 conversion, strict mono/stereo frame layout, cancellation on PCM bypass. 45 host checks passed against precompiled DSP dependencies. CLEAN Float32 bypass unchanged. Android build excluded. Pitch shift audit pending.

### Source audit 17 GROUPED
AudioDecoder PCM operations: validate mono/stereo frame alignment, guard fade and zero-crossing arithmetic with Long, add cancellation checkpoints. Static assertions passed; Android compilation and dynamic tests pending.

### Audit 18 GROUPED
Native AudioCore: reject invalid render buffers/dimensions and nonfinite velocity; bound enum conversions before integer casts; use sanitized glide tuning; size_t output indexing. Host C++ tests passed with UBSan and float-cast-overflow, including malformed patch and invalid render arguments. Android/JNI/Oboe hardware not tested.

### Audit 19 GROUPED
- JNI: reject invalid command codes and callback buffers; recover tuner allocation failure; correct empty and small-sample p99 metrics. Kotlin reports zero native handle.
- Host AudioCore UBSan regression passed; JNI/Oboe and Android not compiled or tested.

### Audit 20 grouped
PadPreviewPlayer: finite peak, bounded event count, positive sample rate and source duration bound before resampling. Four static checks; Android runtime pending.

### Source audit 21
Shutdown cleanup hardened in PadPreviewPlayer; bounded queue deferred pending reliable critical-command delivery. Static verification only.

### Caribbean refinement — after source audit 21
Shared Bèlè/Gwo Ka voicings: differentiated bass/open/slap/mute pitch and decay; MDL aligned for stroke distinctions. Shatta VA/FM/ADD/MDL shortened kick and/or snare tails. Chacha MDL/PRC/LAT: three signed collision populations (0.22/0.43/0.85 ms); LAT short stroke density reduced. No preset IDs or pad slots changed. Grain test at 48/96/192 kHz: 4434 events at each rate, finite and decays to silence. Fresh host DSP compilation succeeded; seed 17 matrix CSV contains 432 pads (outer command timed out after output; clean JVM exit not verified). Acoustic targets provisional, no reference recordings or Android build. Other engines not individually retuned for Shatta.

### Caribbean refine V2
Chacha: fractional collision timing with exponential aging within each sample, preserving RNG order. Grain RMS at 48/96/192 kHz: 0.446717/0.446700/0.446903, 4434 events each. MDL: differentiated bass/open/slap/mute/ghost/rim Q, hardness and strike position; Shatta kick transient punch 0.56. Provisional voicing, not calibrated acoustic references. Modified sources compiled against V1 DSP jar; Android excluded. See validation/car-refine-v2.

### Caribbean refine V3
Chacha collision strengths now favor lighter impacts (quadratic distribution, same RNG draws and timing); RMS 0.406816/0.406743/0.406900 at 48/96/192 kHz, 4434 events each. MDL open and bass damping reduced, mute and ghost damping increased; Shatta sub and punch kick transient settings differentiated. 432 pads seed 17 rendered, zero full-scale samples, max peak 31892. Modified files compiled against V1/V2 jars. No reference recordings, no Android build.

### Caribbean refine V4
Shared ChachaCollisions: mean-preserving 7 Hz shake cycle, two wall-contact bursts per cycle, fractional event age uses modulated intensity. Applies to MDL/PRC/LAT. GrainAudit and WallAudit passed at 48/96/192 kHz; full kit regression and acoustic reference comparison pending. Fixed shake frequency is a heuristic, not a measured physical parameter. Android build excluded.

### Caribbean V5–V8 grouped
MDL: additional damping of upper membrane modes for Caribbean cavity profiles. PRC: distinguish open and muted strokes by contact position/hardness. VA/FM/ADD: distinguish slap and muted spectral profiles. Shatta VA: shorter pitch transient and stronger punch; 808: lower tone cutoff range. V4 granular source retained. JVM compilation of modified files and granular dependencies against V1–V3 jars; 432-pad seed-17 matrix in validation/car-refine-v5-v8. No new coupled membrane model or velocity sweep; acoustic calibration and multi-seed acceptance pending. Android build excluded.
# V10 final host regression
Fresh compilation of production core/audio Kotlin excluding Android-dependent AudioDecoder, PadPreviewPlayer, NativeAudio and SampleSlicer; includes ExportRateConverter. No DSP stubs or precompiled DSP dependencies. Kotlin 2.0 experimental warning and existing always-false condition warning in SynthAudioCommon:887.
- MultiSeedAudit: seeds 17, 91, 23; 1296 pads, 144 per engine, no full-scale samples, maximum peak 32151/32768.
- VelocityAudit: seed 17, velocities 32/64/96/127; 1728 renders, no full-scale samples or nonfinite spectral centroids.
- WallAudit: nine rate/seed combinations, all pass; wall/middle collision ratio 1.9966–2.1015.
- No production changes in V10. No real reference WAV supplied/found; V9 acoustic fidelity and physical membrane coupling not certified. Android build excluded. Initial combined run timed out; completed separate seed and engine runs replace partial results.

## V11 follow-up — open, not implemented
- Implement and validate bidirectional membrane-mode coupling for Bèlè/Gwo Ka, preserving stable V10 presets and pad IDs; check bounded energy, damping and sample-rate stability.
- Investigate PRC velocity response using fixed-window RMS, energy and spectral evolution; distinguish tail-duration effects from actual nonmonotonic response before changing voicing.
- Extend velocity sweeps across seeds and rates, check monotonic response, clipping, finite output and articulation; compare against V10 baseline.
- Acoustic reference WAV comparison remains open. Android build excluded; physical USB/SAF and Vault JSON/ZIP remain deferred. No V11 DSP change or test is claimed here.


## MLT V2 — extension approuvée le 2026-11-27 (à implémenter)
Base de reprise : 404BOOM-pass22c1.zip. La validation générale 22C.2a reste bloquée et la passe 23 reste ouverte. Cette extension ne vaut pas validation de ces passes.

### Ordre impératif
- [ ] MLT-00 : inventorier les chemins MLT, enums, sérialisation, UI, générateur de kits et tests. Préparer un noyau modal opt-in, sans changer les rendus historiques. Nombre de modes variable, excitation spécifique, coefficients pré-calculés, garde de bande, budget mémoire et annulation. Réutiliser les briques LAT/AFR/MDL/VA si compatibles, sans modifier leurs presets.
- [x] MLT-01 : Célesta (CEL) — clôture DSP numérique, référence 01R. 6–8 modes initiaux, lame métallique accordée, marteau feutré à contact dépendant de la vélocité, résonateur individuel, damper et bruit mécanique. Styles Concert, Soft, Bright, Dreamy, Vintage, Dark, Muted.
- [ ] MLT-02 : Kalimba (KAL) — prochaine phase active. 4–8 modes initiaux, lamelle encastrée pincée, déplacement initial, relâchement du pouce, caisse, vibrations sympathiques et buzz Mbira. Styles Classic, Warm, Bright, Hollow, Deep, Mbira, Muted.
- [ ] MLT-03 : Music Box (MUB). Réutiliser le modèle de lamelle, excitation par picot, peigne, boîtier, désaccordage et bruit mécanique seedés. Styles Classic, Antique, Toy, Crystal, Dark, Broken, Muted.
- [ ] MLT-04 : Agogô (AGG). 8–12 modes initiaux par cloche, profils LOW/HIGH distincts, doublets, frappe, couplage et mute. Styles Low, High, Samba, Afro, Bright, Deep, Muted.
- [ ] MLT-05 : Cowbell (CWB). Plaques couplées, 8–12 modes initiaux, frappe bord/corps et mute; branche électronique à deux oscillateurs carrés bandlimités (540/800 Hz comme point de départ), enveloppes et filtre. Styles Acoustic, Latin, Deep, Muted, 808, Phonk, Industrial.
- [ ] MLT-06 : intégration progressive dès chaque instrument puis contrôle global UI, presets, vault, ANY, 16 pads, accordage, articulations, BPM, export. Ajouter les identifiants sans réordonner les anciens; gérer explicitement les changements de distribution ANY.
- [ ] MLT-07 : reprendre la calibration acoustique du Célesta (références Mustel, acquisition WAV bloquée par DNS), puis calibrage acoustique par références documentées et licenciées, optimisation CPU/mémoire, réglage des niveaux sans annuler la vélocité.
- [ ] MLT-08 : validation Android et intégration complète du Célesta, régressions, compilation Android/JNI, validation appareil et export SP-404MKII, nettoyage et archive consolidée.

### Contrats et validation
Conserver [MLT], les 22 styles concrets historiques (dont deux mixtes) et ANY. Ajouter 35 styles : cible 57 styles concrets et 8 instruments, hors ANY. Préserver les seeds et presets explicites; documenter toute évolution du wildcard. Les ratios et nombres de modes proposés sont des hypothèses à calibrer, pas des mesures. Les rapports théoriques de lamelle uniforme encastrée (1:6,267:17,55:34,39) et de barre libre (1:2,756:5,404:8,933) ne sont pas universels. Paramètres spécifiques par famille; éviter les contrôles sans effet. Prévoir des queues longues bornées par budget et extinction mesurée. Float32 interne, 96 kHz offline, 48 kHz monitoring, export existant inchangé. Pas de samples dans le moteur.

Fragmenter compilation et exécution, conserver les binaires intermédiaires et logs. Tester les vrais moteurs, chaque style et fréquence séparément, 16 pads, vélocités et seeds, articulations compatibles, valeurs extrêmes. Mesurer F0 si pertinente, modes, T60, attaque, RMS, crête, DC, clipping, NaN/Inf, aliasing avec référence suréchantillonnée, déterminisme, mémoire, CPU et annulation. Vérifier les rendus historiques contre baseline. Ne pas déclarer une fidélité acoustique ou matérielle sans preuve. En cas de blocage, consigner commande et erreur, ne pas répéter indéfiniment. Regrouper les corrections par instrument, pas les tests. Aucun code implémenté par cette mise à jour documentaire.

### MLT-01 update
Celesta renderer and seven styles implemented; targeted 14-render smoke tests passed. Full integration and acoustic validation pending. See validation/mlt/MLT-01.md. Next instrument: Kalimba.

## MLT-01B update
Beam mode shapes and felt contact pulse revised; 14 targeted renders pass peak checks. Body, mechanical noise and acoustic calibration pending.

### MLT-01C
Three body modes, revised modal damping and seeded mechanical transient implemented. 42 targeted peak checks passed. Acoustic calibration and Android integration pending. Kalimba deferred. See validation/mlt/MLT-01C.md.

## MLT-01D
Velocity response updated; 168 targeted PCM16 renders completed. FFT, acoustic calibration, Float32 and Android build pending.

## MLT-01E — partial spectral audit
Four Concert FFTs and Float32 renders completed; tail length parity, T60 and acoustic calibration remain open. See validation/mlt/MLT-01E.md.
# MLT-01F — format parity
Celesta uses unquantized post-chain magnitude for the shared quiet-stop detector. Both output formats use the same exact frame count and 5 ms end fade; no secondary format-dependent tail scan. Other renderers retain their existing defaults. The old FloatRenderCapture.magnitude already reads captured float frames, so the zero fallback alone was not the root cause: quantized versus unquantized thresholds and secondary trimming were divergent.
Targeted compilation and parity tests: 7 styles x 2 velocities x 2 rates, C5, 28 pairs. See logs. Reproduce with run-celesta.sh build and kotlin -classpath /tmp/404boom-celesta-build/test.jar com.dedanche.sp404companion.core.audio.CelestaParityTestKt 48000 (repeat 96000).
No acoustic calibration, modal T60 measurement or full Android build in this pass.

## MLT-01G
308 isolated metallic-mode T60 measurements PASS (max error 0.133%); 28 format parity comparisons PASS. See validation/mlt/MLT-01G.md. Acoustic calibration and full Android build pending.

## MLT-01H — partial
Reference candidate identified; network DNS blocked. WAV spectral comparison utility added and smoke-tested on synthetic audio. No DSP calibration or new Kotlin compilation.

## MLT-01I — reference decay estimator
18 synthetic T60 cases and 2 rejection tests pass. Real Mustel WAV acquisition still blocked by DNS; no DSP coefficients changed. See validation/mlt/MLT-01I.md.

## MLT-01J — caisse et mécanique
210 mesures T60 PASS (max 0.245239%), 28 comparaisons PCM16/Float32 PASS, compilation ciblée PASS. Bruit mécanique interpolé sur grille 24 kHz. Calibration réelle, comparaison inter-fréquences, registres et Android restent ouverts. Voir validation/mlt/MLT-01J.md.

## MLT-01K
189 renders, 63 deterministic comparisons PASS. See validation/mlt/MLT-01K.md and CSV. Rate waveform discrepancy remains diagnostic; no production changes.

## MLT-01L
Targeted compilation and 63 filtered/aligned comparisons PASS; max residual RMS 5.44%, all lags +1 sample. See validation/mlt/MLT-01L.md. Production DSP unchanged. Next: isolate residual filter/contact errors and register balance.

## MLT-01M — Contact force
Analytic bin-integrated hammer excitation; targeted build PASS; 245 renders; aligned maximum RMS error 1.9565%. Raw error 13.0184%. See validation/mlt/MLT-01M.md. Filter phase, register calibration and real recordings remain open.

## MLT-01N — Dynamics
168 Float32 renders passed; see validation/mlt/MLT-01N.md and CSV. Phase and acoustic calibration remain open.
# MLT-01O
Celesta only: bounded register gain (0–4 dB), velocity dependent, applied before post-chain output; ratios stored once. Empirical voicing, not acoustic calibration. No waveform normalization. Targeted Kotlin build PASS; 168 dynamics renders, 189 stability renders, 56 parity renders PASS. Maximum register spread 3.5485 dB (previous 6.3661); rate RMS difference 0.01011 dB; dynamics peak 0.29780522; aligned RMS error 1.95652%. Phase correction deferred: existing alignment accounts for one-sample delay; no shared filter change. Android build and real recordings not validated.

## MLT-01P — Range validation
854/854 Float32 renders passed (C2–C7, 7 styles, 48/96 kHz). Targeted build passed. See validation/mlt/MLT-01P.md. No production DSP changes. Remaining: extreme parameters, pitch, heap, Android and acoustic reference.

## MLT-01Q — Pitch validation
122 Concert renders, MIDI 36–96, 48/96 kHz, resonator mix disabled to isolate bar pitch. Positive zero crossings 200–500 ms, maximum error 1.627 cents, tolerance 5 cents. Targeted Kotlin compilation passed. Extreme parameters, allocation profiling, Android build and acoustic reference remain pending. No production DSP changes.

### MLT-01R — Robustesse
96 rendus extrêmes Float32 validés, compilation Kotlin ciblée PASS. Voir validation/mlt/MLT-01R.md et CSV. Clôture numérique ciblée possible; Android et calibration acoustique restent ouverts.

## MLT-01 — Clôture DSP numérique (2026-11-27)

Statut courant : TERMINÉ (périmètre numérique ciblé). Référence : MLT-01R. Les entrées précédentes sont historiques et ne constituent plus la liste des tâches actives.

- Sept styles CEL conservés, moteur indépendant, marteau à contact intégré analytiquement, résonateurs métalliques, caisse et mécanique, compensation de registre bornée.
- Validation ciblée : 308 mesures T60 métalliques (erreur max 0,133 %), 210 mesures caisse/mécanique (0,245239 %), 854 rendus de tessiture C2–C7, 122 mesures d’accordage Concert sans caisse (1,627 cent max), 96 rendus extrêmes Float32. Voir les rapports et CSV validation/mlt/MLT-01*.
- Parité PCM16/Float32 et cohérence 48/96 kHz validées sur les cas testés. Erreur temporelle résiduelle alignée 1,95652 % ; pas de modification des filtres communs.
- MLT-07 : calibration réelle des modes, niveaux et décroissances, référence Mustel à acquérir ; compensation actuelle empirique. Profilage sur appareil à compléter.
- MLT-06/08 : intégration globale, régressions historiques, Android/JNI, appareil, export SP-404MKII ; non validés par les compilations Kotlin ciblées.
- Réouvrir le DSP CEL seulement sur défaut reproductible ou données acoustiques nouvelles.

### Prochaine phase : MLT-02 — Kalimba
Moteur physique indépendant : lamelle encastrée pincée, déplacement initial, relâchement du pouce, caisse, vibrations sympathiques et buzz Mbira. Sept styles : Classic, Warm, Bright, Hollow, Deep, Mbira, Muted. Regrouper implémentation et corrections, fragmenter les tests en conservant les binaires. Préserver les identifiants historiques et le moteur CEL. Puis MLT-03 Music Box, MLT-04 Agogô, MLT-05 Cowbell, MLT-06 intégration, MLT-07 calibration, MLT-08 validation finale. Cible inchangée : 57 styles concrets + ANY.

Cette clôture est documentaire : aucun code DSP modifié ni nouveau test exécuté.
