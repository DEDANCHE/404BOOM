# Calibration HYB

Le catalogue comprend 19 genres et le choix ANY. Cette campagne de mesures couvre les 16 genres initiaux. Baile Funk / Carioca, Shatta / Bouyon et Pluggnb / Rage utilisent des [familles de référence voisines](calibration-6x6-genres.md). Les mesures ci-dessous ne décrivent pas ces trois nouveaux rendus.

Les réglages s'appliquent à la génération de kits Android et Windows. Le moteur conserve la synthèse des trois couches, la note du kick principal, les groupes de sourdine et les limites de durée liées au tempo. Les patches enregistrés gardent leurs paramètres. Régénérer à partir d'une graine peut produire un son différent.

## Références externes

Les [médianes par instrument](hyb-reference-medians.csv) regroupent 3 063 frappes distinctes issues de banques locales. Quelques références servent à plusieurs genres, soit 3 148 observations après dédoublonnage par genre. Les banques indiquées comme proches servent de repères de timbre ou d'enveloppe. Elles ne constituent pas une référence directe du style complet.

| Genre | Frappes | Banques et repères | Choix de réglage |
| --- | ---: | --- | --- |
| NY Boom Bap | 491 | BOOMBAP, Serato Boom Bap | Conserver le bois et le relâchement bref du timbre. Réduire le clic du kick. |
| SP-1200 Grime | 284 | Goldbaby SP-1200, prises R | Renforcer la peau de caisse claire, raccourcir le rim et éclaircir les hats. |
| Dusty Lo-Fi | 177 | Lo-Fi Nights, Vintage Crates 1, Study Beats | Raccourcir la caisse claire et ouvrir le haut des hats sans réintroduire de filtre global. |
| Jazz Hop | 75 | Vintage Hip Hop & Jazzy Beats, Serato Studio et Live Break | Atténuer le coup de baguette et raccourcir le charley fermé. |
| UK Garage | 110 | Proches · Tropic House, House Techno, Club 909, R&B | Adoucir le kick et donner plus de durée au clap. Très peu de snares de référence. |
| Jungle Break | 290 | Break, Tamuz Breakzilla, Drum & Bass | Donner plus de corps au backbeat et calmer les cymbales, en gardant de la place à 172 BPM. |
| Dub Techno | 87 | Proches · House Techno, Clean 909, Lo-Fi Dub Reggae et Senegalese Dub | Éclaircir le clap et le raccourcir, avec un kick sombre. |
| Industrial EBM | 100 | Proches · 808 et 909 Xtreme, Nuclear Modular et Dubstep | Conserver la saturation et réduire le pic FM. Séparer davantage les deux hats. |
| Electro Detroit | 105 | Machines · 808 et 909 mono, Clean 808 et Clean 909 | Réduire le balayage du kick et l'agressivité de la caisse claire. Laisser sonner le ride. |
| IDM Glitch | 54 | Proches · 8Bit Drum Hits, Nuclear Modular, Space Percussion, RZ-1 | Garder les rapports FM irréguliers et modérer les attaques. |
| Amapiano / Shatta | 365 | Proches · Afrobeat, Dancehall Reggaeton, Reggae-ton | Allonger le shaker et les toms, alléger l'attaque du shaker. |
| Trap / Phonk | 139 | Ultimate Phonk, Rare Phonk, Trap | Laisser davantage sonner le rim et arrondir les aigus du hat fermé. |
| Hoodtrap / Jersey | 232 | Jerk et Hoodtrap | Élargir le clap et réduire l'attaque du kick. Conserver l'accord de peau existant. |
| Drill | 146 | Drill Essential, Buss Down Drill & Trap, Serato Drill | Réduire le pic des timbres et prolonger le clap, sans transposer la caisse claire. |
| Neo-Soul | 149 | Proches · Vinyl Soul, Vintage Crates 2, R&B, Trap Soul | Relever la peau et la brillance du charley, garder une frappe douce. |
| Big Beat | 344 | Proches · 1993 Drums, Golden Era, Live Break, Indie Rock | Garder une caisse claire large, resserrer le hat ouvert et assombrir la cymbale. |

## Lecture des mesures

- Tri des fichiers par nom et dossier, avec exclusion des boucles, de nombreux roulements et des éléments mélodiques. Tirage reproductible avec la graine 404, jusqu'à 64 candidats par instrument et par banque avant filtrage. Dédoublonnage sur les données audio décodées. Le classement automatique peut laisser passer des erreurs. Les groupes de moins de cinq frappes sont indicatifs.
- Analyse en mono à la fréquence d'origine à partir du premier dépassement de 2 % du pic. Fenêtre maximale d'une seconde. Rejet des fichiers silencieux, des attaques trop tardives et des durées atypiques pour l'instrument.
- `t95_ms` mesure le temps écoulé jusqu'à 95 % de l'énergie. `attack10_pct` donne la part d'énergie dans les 10 premières millisecondes. `centroid_hz` est le centre de gravité du spectre de puissance entre 30 Hz et 16 kHz sur les 125 premières millisecondes au maximum.
- `band_peak_hz` désigne le maximum spectral dans la bande 32–115 Hz pour le kick, 120–350 Hz pour la snare, 55–280 Hz pour le tom et 150–900 Hz pour le rim. La bande des autres instruments couvre 40 Hz à 16 kHz. Un pic peut correspondre à un harmonique.
- Codes des instruments et pads d'archive associés — BD kick 1, SD snare 3, CP clap 4, CH charley fermé 5, OH charley ouvert 7, RM rimshot 8, TM tom grave 9, CY cymbale 16, SH shaker 13, CB cloche 12.
- Les colonnes `archive_*` reprennent les mêmes calculs sur les fichiers HYB Perf14 à 48 kHz, graines 404 à 408. Ces archives précèdent certaines évolutions du moteur, notamment celles du Boom Bap. Une valeur `archive_n` nulle indique une comparaison indisponible. Neo-Soul et Big Beat n'ont aucun rendu historique dans ce lot.

## Interprétation

Les constantes de décroissance de `HybridDecay` pilotent des enveloppes exponentielles. Les recopier depuis le T95 allongerait excessivement les sons. Les écarts orientent des corrections partielles de la durée, du niveau de l'attaque et du rapport peau/bruit. Par exemple, la snare Jungle concentrait environ 64 % de son énergie dans les 10 premières millisecondes dans les archives contre 24 % dans les références. La nouvelle voix privilégie la peau et réduit le bruit initial.

Les fichiers audio restent externes au dépôt. Aucune mesure de sortie après réglage ni écoute comparative de cette version n'a été effectuée.
