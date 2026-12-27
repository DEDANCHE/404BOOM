# Calibration du moteur additif

Les 16 genres de [ADD] ont chacun 16 pads. Le tirage ANY utilise la même sélection sur Android et Windows. Les réglages de synthèse proviennent des profils du moteur, des [mesures de timbre](add-reference-medians.csv) et des [références de batterie](fm-old-calibration.md). Aucun enregistrement n'est intégré à l'application.

## Nouveaux genres

| Profil | BPM suggéré | Signature | Prises retenues |
| --- | ---: | --- | ---: |
| Kalimba / Mbira | 102 | Lames pincées, résonance de caisse et battements de deux lames | 86 |
| Angklung / Bambou | 116 | Tubes appariés, frappes de cadre et résonances courtes | 33 |
| Udu | 96 | Résonance grave de la cavité, montée de hauteur après la frappe et claques de paume | 105 |
| Waterphone | 124 | Tiges métalliques, résonances mobiles et apparition progressive des partiels | 11 |

Les sons de kalimba et de mbira proviennent des banques Doru Malaia Ethnic Super Drums et NorthStar Global Instruments. Les mêmes collections fournissent l'angklung, le bambou et l'udu. Les prises Waterphone proviennent de NorthStar, avec cinq sons de waterphone et six effets métalliques aquatiques. Les tempos sont des choix musicaux.

## Autres familles de référence

| Profil | Prises | Sources locales |
| --- | ---: | --- |
| Kawai K5000 | 35 | AKAI Synth Vibra, SH1109S.Bell et FX Synth Bel |
| Synclavier | 51 | Crypton FM Percs, AKAI SE1003 Bells et M.Synth |
| Synth Organ Bass | 40 | EdgeSounds Analog Organ, AKAI Power Organ et Synth Organ |
| Church Carillon | 84 | Doru Malaia Church Bell |
| Gamelan Bronze | 45 | NorthStar Gamelan et Gongs |
| Wood Mallet | 44 | AKAI Xylophones, Mini Marimba et NorthStar Wood Blocks |
| Handpan Steel | 28 | NorthStar Steel Drums et Tibetan Bowl |
| Crystal Glass | 17 | FatLoud Clean Glassy et NorthStar Hand Chimes |
| Vocal Formant | 36 | AKAI Choir, Air Voice et Rich Voice |
| Koto Pluck | 80 | NorthStar Kotos et AKAI Koto 1 et 2 |
| Dub Spectral | 14 | Splice Originals Lofi Dub Reggae, accords isolés |
| Comb Techno | 97 | Crypton Techno Percs, Metalic Drums 1 et 2 |

Ces collections permettent de comparer des timbres voisins. Aucune prise directe de K5000 ou de Synclavier n'a été identifiée. Le profil Handpan s'appuie surtout sur des steel drums. Le caractère du verre repose sur des percussions traitées et des carillons.

## Mesures

Le corpus comprend 806 fichiers distincts après dédoublonnage des données décodées. Plusieurs prises peuvent correspondre à différentes notes ou aux canaux d'une même séance. La sélection exclut les boucles identifiées, les prises de moins de 30 ms ou de plus de 12 s et celles dont l'attaque est trop tardive.

Après réduction en mono, l'analyse commence au premier franchissement de 2 % de la crête et couvre au maximum 1,8 s. T10, T50 et T95 indiquent les temps de cumul de 10 %, 50 % et 95 % de l'énergie sur cette fenêtre. L'attaque est la fraction de l'énergie des 200 premières millisecondes présente dans les 10 premières. Les centres spectraux sont pondérés par la puissance entre 30 Hz et 16 kHz, sur les fenêtres 0–45 ms et 70–190 ms. Le rapport spectral est la médiane des rapports individuels valides. La colonne n_ratio en donne l'effectif.

## Application au tirage

- La pondération des mesures de timbre vaut n / (n + 18). Elle réduit notamment l'influence du petit groupe Waterphone. L'attaque guide la dureté du contact. Le centre spectral et son évolution guident la brillance et l'amortissement des partiels aigus.
- Les pads accordés 11, 12 et 15 suivent partiellement le T95 du matériau. Les autres pads suivent des repères communs par famille de batterie. Le rapport à la durée initiale est borné avant interpolation. Les mesures d'orgue ou de chœur ne dictent donc pas la durée d'un kick.
- Huit profils de frappe font varier la force, la durée, la brillance et la texture. Les variantes utilisent la graine du patch et le numéro de pad. Elles conservent la fondamentale, les groupes de coupure et le nombre de partiels.
- Les durées de corps des charleys suivent l'ordre fermé, pédale, ouvert. Le tom aigu reste plus court que le grave. La frappe fantôme a une durée de corps plafonnée à 80 % de la caisse claire et son gain est multiplié par 0,68.
- Les paramètres sont calculés avant le rendu et conservés dans le patch. La lecture répétée et la restauration d'un patch conservent la variante choisie. Les anciens partages par graine passent par le profil de génération d'origine avec les 12 choix initiaux pour ANY. Les nouveaux tirages ANY utilisent les 16 genres.
