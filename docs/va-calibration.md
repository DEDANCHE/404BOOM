# Calibration VA des kits 8X8 et 9X9

Les 35 styles actuels incluent trois ajouts qui réutilisent des mesures existantes. Electro-Funk prend Electro 808 comme repère. Micro-House reprend House 909 et Afro-Tech s’appuie sur Techno 909 pour les durées, avec une articulation dérivée d’Afrobeats.

Consulter aussi les guides [6X6 et nouveaux genres](calibration-6x6-genres.md) et [SDS-V](sdsv-calibration.md).

Les mesures proviennent de fichiers audio externes. Le moteur Android et Windows utilise uniquement des constantes de synthèse. Elles s'appliquent aux nouvelles générations, aux relances partielles et aux frappes individuelles. Les patches sauvegardés conservent leurs paramètres. Une régénération par graine peut produire un son différent.

## Presets fixes

Les [prises individuelles](va-factory-measurements.csv) suivent les correspondances de pads du projet pour les banques Fischer 808 et Baker 909. Les [médianes de Vintage Machinez](va-machine-medians.csv) regroupent 112 prises mono avec différents réglages. Elles donnent un second point de comparaison. Le réglage central reste prioritaire.

| Preset | Repères mesurés | Réglage |
| --- | --- | --- |
| 8X8 Usine | Pic du kick à 51,1 Hz et T90 de 250,3 ms. Snare à 172,3 Hz. | Accord du kick, de la caisse claire et du rim. Durée des congas et des toms. Le mode de la clave à 2 422,5 Hz correspond à une commande de 792 Hz multipliée par 3,06. |
| 8X8 Court | Les prises BD0000, BD5000 et BD7500 atteignent 90 % de leur énergie entre 18,7 et 19,3 ms. | Conservation du kick court à 20 ms de constante de décroissance et des variantes fixes du rim, de la cloche et de la clave. Les douze autres pads héritent de la calibration usine. Les prises RS, CB et CL servent de repères communs. |
| 9X9 Usine | T90 du kick court, central et long de 55,2, 93,3 et 123,1 ms. Les deux snares ont le même pic à 149,4 Hz. Les deux rims culminent à 222,1 Hz. | Affinage des hauteurs, des toms et de leurs enveloppes. Maintien des différences d'accent, de la distinction ride/crash et des durées des trois kicks. |

Les temps T10, T50, T90 et T95 indiquent quand la frappe atteint la fraction correspondante de son énergie. Après réduction en mono et retrait de la médiane des 10 dernières millisecondes, la mesure commence à 2 % du pic. Le spectre de puissance couvre 30 Hz à 18 kHz sur le premier tiers de seconde au maximum. L'énergie rapportée à une seconde dépend du gain de la prise.

## Genres

Les [mesures par instrument](va-genre-medians.csv) couvrent 4 090 frappes distinctes et 6 642 observations, certaines banques servant à plusieurs genres. Le symbole † indique un assemblage de machines ou de styles voisins utilisé comme approximation. Les temps ci-dessous sont les médianes des sources externes. Une case vide de mesure exploitable est marquée par un tiret.

| Genre | Frappes | T95 kick (ms) | T95 snare (ms) | Banques de référence |
| --- | ---: | ---: | ---: | --- |
| `TR808_AFROBEATS` | 373 | 89.4 | 39.5 | Afrobeat, Afro Tech |
| `TR808_AMAPIANO_LOG` | 411 | 90.2 | 39.5 | Afrobeat, Afro Tech, Space Percussion, TR-808 mono † |
| `TR808_BAILE_FUNK` | 263 | 159.9 | 53.4 | Brazilian Funk, Spacy Funk, Masta Kit de Funk, TR-808 Xtreme |
| `TR808_BOOM_BAP` | 491 | 94.5 | 66.4 | BOOMBAP, Serato Boom Bap |
| `TR808_DANCEHALL_90S` | 393 | 98.6 | 58.1 | 90s Dancehall, Dancehall Reggaeton, Dancehall Kingz |
| `TR808_DRILL_UK_SLIDE` | 146 | 101.3 | 45 | Drill Essential, Buss Down Drill & Trap, Serato Drill |
| `TR808_DUB_REGGAE` | 73 | 94.9 | 53.5 | Senegalese Dub, Lo-Fi Dub Reggae, Clean 808 |
| `TR808_ELECTRO_808` | 66 | 81.1 | 45.2 | TR-808 mono, Clean 808, Club 808 et DMX † |
| `TR808_LOFI_CHILL` | 177 | 78.4 | 32.3 | Lo-Fi Nights, Vintage Crates 1, Study Beats |
| `TR808_MIAMI_BASS` | 87 | 127.6 | — | 808 Xtreme, Club 808, 808 mono et Gold Chains † |
| `TR808_NEO_SOUL` | 149 | 92.4 | 54.1 | Vinyl Soul, Vintage Crates 2, R&B, Trap Soul † |
| `TR808_PHONK_DRIFT` | 141 | 118.9 | 62.7 | Ultimate Phonk, Rare Phonk, Trap |
| `TR808_SYNTHWAVE_80S` | 47 | 53.4 | 48 | LinnDrum, DMX, TR-707 et Casio RZ-1 † |
| `TR808_TRAP_DRILL` | 158 | 107 | 49.4 | Trap, Studio Trap, The One, Drill Essential |
| `TR808_WEST_COAST` | 267 | 124.8 | 65.2 | West Coast Trap and RnB, Off the Hook West Coast, DMX, Gold Chains |
| `TR808_SHATTA` | 640 | 102.4 | 58.8 | 90s Dancehall, Reggaeton et Dancehall Reggaeton † |
| `TR909_ACID_RAVE` | 138 | 128.8 | 53.7 | 909 Xtreme, Club 909, EDM et 909 mono † |
| `TR909_DETROIT_TECHNO` | 118 | 122.7 | 53.6 | 909 et 808 mono, House Techno, Clean 909 † |
| `TR909_DISCO_BOOGIE` | 74 | 82.5 | 45.2 | LinnDrum, DMX, Live Break, Studio, Old School, House Techno † |
| `TR909_DNB_JUNGLE` | 290 | 93.7 | 77.6 | Break, Drum & Bass, Breakzilla |
| `TR909_FRENCH_HOUSE` | 112 | 150.1 | 45.2 | Tropic House, Live Break, House Techno, DMX † |
| `TR909_HARDCORE_909` | 90 | 137.5 | 58.3 | 909 Xtreme, Dubstep, Nuclear Modular, Club 909 † |
| `TR909_HOUSE_909` | 159 | 151.2 | 53.6 | 909 mono, Clean 909, Tropic House et House Techno |
| `TR909_INDUSTRIAL_EBM` | 111 | 130.9 | 56.1 | 909 et 808 Xtreme, Nuclear Modular, Dubstep † |
| `TR909_JERSEY_CLUB` | 284 | 102.2 | 40.5 | Jerk et Hoodtrap, Club 909, Issa Slap † |
| `TR909_REGGAETON` | 428 | 107.5 | 57.1 | Reggaeton, Dancehall Reggaeton, Reggae-ton, Dusty Roots |
| `TR909_TECH_HOUSE_GROOVE` | 166 | 138.8 | — | Afro Tech, House Techno, Tropic House, Club 909 † |
| `TR909_TECHNO_CLUB` | 95 | 166 | 54 | House Techno, Club 909, 909 mono, Nuclear Modular |
| `TR909_UK_GARAGE` | 110 | 152.3 | — | Tropic House, House Techno, Club 909 et R&B † |
| `TR909_HARDGROOVE` | 137 | 119.8 | 53.7 | Afro Tech, 909 Xtreme, Club 909 † |
| `TR909_TRANCE` | 108 | 154.3 | — | EDM, Clean 909, Club 909, Tropic House † |
| `TR909_BREAKS` | 340 | 92.3 | 57.8 | Golden Era, Breakzilla, Live Break, Drum & Bass |

### Méthode et limites

- Tri des frappes isolées par nom et dossier. Exclusion des boucles et motifs reconnaissables par leur nom. Sélection de 64 candidats maximum par famille et banque, avec la graine 404. Dédoublonnage par contenu audio décodé. Le classement automatique peut confondre des articulations.
- Analyse en mono à partir de 2 % du pic, sur une seconde au maximum. Rejet des prises trop faibles et des durées atypiques. La colonne `attack10_pct` décrit la part d'énergie dans les 10 premières millisecondes. Le centroïde spectral est calculé sur 30 Hz à 16 kHz pendant les 125 premières millisecondes au maximum. Le pic de caisse claire est recherché entre 120 et 350 Hz.
- BD kick, SD snare, CP clap, CH charley fermé, OH charley ouvert, TM tom, CY cymbale, RM rimshot, SH shaker et CB cloche. Les groupes de moins de cinq observations restent documentés et ne pilotent pas les corrections.
- `VaReference` utilise les médianes arrondies. Le rapport du T95 externe au T95 de la prise usine ajuste la durée du style dans des bornes propres à la famille. Les kicks de Miami Bass et Electro 808 conservent une part plus importante de leur tenue d'origine. Le tom médium sert de référence aux trois registres. Le charley fermé guide la couleur de la paire. La durée du bruit suit la proportion bruit/corps du style afin de ne compter la durée qu'une fois.
- Les prises externes ont été analysées seules. Les valeurs du tableau ne mesurent pas la sortie de cette version. Aucune écoute comparative ni validation des nouveaux rendus n'a été effectuée.
