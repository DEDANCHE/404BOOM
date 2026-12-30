# Repères sonores FM et variations par pad

Android et Windows partagent les mêmes paramètres. Les [médianes par famille](fm-old-reference-medians.csv) proviennent de bibliothèques locales de sons isolés. Le code embarque uniquement des valeurs arrondies.

FM propose 19 genres hors ANY. IDM Glitch utilise les mesures EFM Minimal, Hyperpop celles de Volca Metallic et Footwork/Juke celles de DX 80s Electro. Les opérateurs restent propres à chaque genre.

Le corpus historique comprend 13 machines. Le menu OLD en propose désormais 12. Les lignes TR-606 ci-dessous concernent l’ancienne version OLD. Pour le moteur actuel, consulter [VA / 6X6](calibration-6x6-genres.md).

## Corpus

Le corpus comprend 2 137 contenus audio distincts dans la sélection FM et 577 dans la sélection OLD. Le décompte élimine les doublons de données décodées par moteur. Une même prise peut guider plusieurs styles. La somme des lignes du CSV dépasse donc ces totaux. Les catégories reposent sur les noms des fichiers et des dossiers. Certains noms ambigus peuvent fausser les petites séries.

Les rapprochements FM décrivent des matériaux et des styles. Ils ne certifient pas la machine ayant produit chaque son. SY77, FM Percs, Metallic Drums, Hard Drums, Compu-Drums, Techno et Garage Stack proviennent de Crypton Drumbase. Les collections Serato, Drums In Your FACE! et les banques de genre complètent ces sources.

| Genre FM | Sources et analogies principales |
| --- | --- |
| Glass FM | Tibetan Bells, FM Percs, Synth Cym, SY77, Space Percussion |
| Dancehall | Banque Dancehall des années 90, SY77, Dancehall Reggaeton |
| Digitone | Techno 1 et 2, House Techno, FM Percs, DNC Toms |
| DX Electro | SY77, FM Percs, Compu-Drums, Syn Hats |
| EFM Minimal | Compu-Drums, Nuclear Modular, SY77, Mach. Hats |
| Formant FM | SY77, FM Percs, Nuclear Modular, Cyber Prc, Syn Hats |
| Gabber | Hard Drums, Vintage Machinez 909 Xtreme, Dubstep, Techno 1 |
| Industrial | Metallic Drums, Tec+Indu Per, Nuclear Modular, Techno 2 |
| Liquid DnB | Sons isolés de Break, Drum & Bass, Tamuz Breakzilla |
| TX Lo-Fi | LoFi Hats, Origin Sound Lo-Fi Nights et Study Beats, SY77 |
| Volca | Metallic Drums, FM Percs, Nuclear Modular, Synth Cym |
| West Coast | Nuclear Modular, Cyber Prc, FM Percs, Ana. Toms, SY77, Space Percussion |
| New Jack Swing | Newjack 1 et 2, R&B |
| UK Garage | Garage Stack, Club 909, House Techno |
| Dub Techno | Splice Senegalese Dub et Lofi Dub, Techno 1, House Techno |
| Amapiano Log | Afrobeat, DNC Toms et Dancehall Reggaeton pour les attaques. L'accord et la résonance du log drum restent issus du moteur. |

| Machine OLD | Collections de comparaison |
| --- | --- |
| DMX | Reverb, Drum Machines Collection |
| LinnDrum | Reverb, Drum Machines Collection, Goldbaby |
| DrumTraks | Reverb |
| Drumulator | Reverb, Goldbaby |
| SP-12 | Vintage Machinez 2 mono |
| TR-606 | Reverb, Drums In Your FACE! |
| TR-505 | Reverb, Goldbaby |
| TR-626 | Goldbaby, Drums In Your FACE! |
| TR-707 | Samples From Mars, Vintage Machinez mono |
| TR-727 | Samples From Mars, Drums In Your FACE! |
| DDD-1 | Drumbase, fichiers identifiés DDD1 du dossier partagé avec KPR77 |
| HR-16 | EdgeSounds, Drumbase |
| RX5 | Goldbaby, Drumbase |

## Mesures et utilisation

- Au maximum 48 candidats par source et famille après mélange déterministe avec la graine 404. Exclusion des boucles identifiées, des prises dépassant quatre secondes et des durées énergétiques aberrantes par famille. Sélection des versions originales chez Goldbaby.
- Conversion en mono, départ au premier franchissement de 2 % de la crête et analyse sur 1,8 s au maximum. T10, T50 et T95 indiquent quand 10 %, 50 % et 95 % de l'énergie cumulée sont atteints. La colonne attack10_pct donne la fraction des dix premières millisecondes.
- Centre de gravité spectral calculé en puissance sur les 125 premières millisecondes entre 30 Hz et 16 kHz. Niveau relatif à crête unitaire sur une fenêtre fixe de 200 ms, avec une pondération approximative par filtre passe-haut à 38 Hz et plateau de +4 dB à partir de 1 682 Hz. Cette mesure sert à comparer des frappes courtes. Elle ne constitue pas une mesure LUFS.
- BD, SD, CP, CH, OH, TM, CY, RM, CB, SH et PC désignent respectivement grosse caisse, caisse claire, clap, charley fermé, charley ouvert, toms et congas, cymbales, rim et bois, cloches, shakers et autres percussions.
- Chaque machine disposant d'une famille contribue une médiane à la référence commune de cette famille. En FM, la part de la mesure de style vaut n / (n + 3). Une famille absente reprend le repère commun. Les mesures d'attaque, de brillance et de densité interviennent par écart à ce repère.
- Pour une amplitude exponentielle, T95 vaut environ 1,498 fois la constante de décroissance. Le moteur rapproche progressivement la durée de cette estimation avec une pondération de 14 à 41 %. Les cloches longues, les rides et les toms accordés gardent davantage de leur durée d'origine.

## Variations et niveaux

Les 16 pads de chaque genre [FM], [VA](va-calibration.md) et [HYB](hyb-calibration.md) disposent de huit gestes de base avec nuances continues de force, durée, brillance et texture. La graine du patch et la position du pad déterminent le geste. Il est appliqué lors du tirage et ses réglages sont conservés dans le patch. La lecture répétée du même pad ne relance aucun tirage. Les presets VA fixes restent hors du tirage. Les sons HYB volontairement saturés ou à horloge réduite gardent leurs enveloppes.

Le réglage de niveau repose sur des rendus archivés à 48 kHz, graine 404, un kit par moteur. Ces valeurs sont des médianes de pads avant modification. Elles ne représentent ni la moyenne de tous les genres ni une validation des nouveaux rendus.

| Moteur | Niveau pondéré archivé sur 200 ms | Réglage des nouvelles recettes |
| --- | ---: | --- |
| ASI | −12,1 dB | −2,5 dB |
| AFR | −13,1 dB | −2 dB |
| VA / SUB | −13,7 / −13,9 dB | −1,5 dB |
| ADD | −14,4 dB | −1 dB |
| LAT / MLT / PRC | −15,9 / −16,1 / −16,2 dB | −0,5 dB |
| HYB / CHP | −19,7 / −19,6 dB | Gain conservé |
| OLD TR-606 | −14,8 dB | Chaîne usine conservée |
| FM Liquid DnB | −24,7 dB | Cibles et plafonds relevés par famille, ghost inchangé |

Les réductions sont fixes et interviennent après la saturation. Elles préservent les écarts de vélocité. Les plafonds mono FM pour kick, snare, charley fermé et ghost totalisent 0,845 avant conversion et spatialisation. Cette marge concerne ces quatre voix particulières. Les anciennes recettes enregistrées sans indicateur d'équilibrage conservent leurs niveaux. Régénérer un kit depuis la seule graine avec la nouvelle version peut produire des variations différentes.
