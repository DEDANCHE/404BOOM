# Percussions acoustiques sur Android et Windows

Les 16 genres PRC, 17 LAT, 17 AFR et 16 ASI conservent leurs 16 pads. Dans chaque kit, deux emplacements peuvent accueillir une autre percussion ou une articulation différente. Les 132 possibilités du tableau réutilisent les modèles physiques disponibles. Plusieurs genres partagent un instrument.

## Tirage et jeu

Chaque emplacement indiqué a une chance sur deux de recevoir la variante. Le kit peut donc conserver les deux sons initiaux, en changer un seul ou changer les deux. La graine du patch et le numéro du pad fixent ce choix. Le tirage n'utilise aucun nombre supplémentaire dans la suite aléatoire du kit. Les pads de basse et les groupes de coupure gardent leur place. Les variantes accordées suivent la gamme dans le registre de l'instrument.

Les huit profils de frappe font varier la force, la durée, la brillance et la texture sur les 16 pads, y compris les instruments d'origine. Le tirage intervient à la génération. Une frappe répétée ne remplace pas l'instrument. Les patchs conservent les paramètres réalisés. Les anciens partages par graine passent par la génération d'origine.

| Moteur | Paramètres qui varient avec la frappe | Éléments conservés |
| --- | --- | --- |
| PRC | Rayon de frappe, dureté, tension, fût, résonance des fils, force des roulements | Espacement des roulements et absence de fils sur les peaux sans timbre |
| LAT | Impact de la main, cavité, flexion de la peau et densité des grains | Articulation du son initial lorsqu'il reste sur le pad |
| AFR | Excitation de la cavité, temps de flexion, bourdonnement, densité des perles | Fréquence commune de la cavité du djembé et sens des glissés |
| ASI | Brillance, résonance du fût, durée du glissé et vitesse des battements métalliques | Intervalle et sens du glissé des gongs d'opéra |

## Références externes et limites

L'analyse locale a recensé 4 041 contenus audio distincts dans Doru Malaia Ethnic Super Drums et NorthStar Global Instruments. La [table retenue](acoustic-percussion-medians.csv) comporte 137 catégories de Doru Malaia, soit 2 264 observations avant dédoublonnage entre catégories. Les noms de dossiers servent à classer les prises. Plusieurs dossiers peuvent contenir une même prise. Les réglages antérieurs de chaque moteur restent la base du son.

La sélection limite chaque dossier à 20 candidats après mélange avec la graine 404. Les fenêtres et mesures suivent la [méthode de calibration ADD](add-calibration.md). La durée T95, l'énergie des dix premières millisecondes, la brillance initiale et l'évolution du spectre servent de repères. La pondération n / (n + 8) limite l'influence des petites séries. Les durées initiales se rapprochent partiellement de T95 / 1,498, valeur théorique pour une décroissance exponentielle simple. L'inflexion est bornée avant d'ajouter la nuance de frappe.

Les correspondances décrivent des analogies sonores lorsque le moteur ne possède pas de modèle dédié. Par exemple, les castagnettes utilisent le résonateur de bois, le chocalho utilise le modèle de cabasa et le saron demung utilise le résonateur de bronze. Le tableau décrit des choix de conception pour les kits. Les sources ne certifient ni la provenance historique ni l'instrumentation traditionnelle de chacun des genres. Aucun fichier audio externe n'est livré avec l'application.

## Six nouveaux ensembles

Les [mesures de 14 familles](acoustic-ensemble-modes.csv) regroupent 297 prises distinctes des mêmes collections après dédoublonnage. Les dossiers PRC_Bata et PRC_Pandeiro de NorthStar complètent les prises de Doru Malaia. La conversion de T95 en durée de patch tient compte du coefficient de décroissance de chaque résonateur.

Sur les 200 premières millisecondes, une fenêtre exponentielle de 90 ms et une FFT de 65 536 points servent à repérer les pics espacés de 24 Hz au minimum. Les rapports de fréquence et gains médians sont relatifs au pic de référence. Les peaux PRC utilisent sept bandes au-dessus de ce pic et ASI en utilise six. Seules 7 prises de chenda sur 20 fournissent des pics exploitables. Pour les thalams, seules 2 prises sur 7 en fournissent. Les ilathalams gardent donc le modèle de cymbale existant avec les mesures de durée, d'attaque et de couleur.

## PRC

| Genre | Premier tirage possible | Second tirage possible |
| --- | --- | --- |
| Taiko & Cinema Booms | Pad 07 · Okedo Rope | Pad 10 · Chu Daiko |
| Concert Toms & Timpani | Pad 09 · Gran Tom | Pad 11 · Piccolo Tom |
| Marching Drumline & Quads | Pad 06 · Tenor Six | Pad 10 · Mini Spock |
| Jazz Calfskin & Toms | Pad 07 · Brush Rack | Pad 14 · Concert Floor |
| Frame Drum & Bodhran | Pad 06 · Doira | Pad 08 · Duff |
| Darbuka, Bendir & Riq | Pad 05 · Tonbak | Pad 10 · Dumbek |
| Tabla, Dohol & Bass Drum | Pad 09 · Pakhawaj | Pad 10 · Dholak |
| Brazilian Batucada & Surdo | Pad 07 · Rebolo | Pad 08 · Atabaque |
| Afro Djembe & Ashiko | Pad 06 · Bougarabou | Pad 15 · Kpanlogo |
| Dub & Nyabinghi Skins | Pad 07 · Nyah Bass | Pad 10 · Bongo Mute |
| Industrial Tension & Wire | Pad 07 · Plate Drum | Pad 15 · Tank Tom |
| Roto-Toms & Octobans | Pad 07 · Concert Six | Pad 11 · Tube Tenor |
| Cuban Batá | Pad 07 · Itotele Open | Pad 11 · Chacha Dry |
| Forró & Zabumba | Pad 07 · Rebolo | Pad 11 · Tamborim |
| Persian Tombak & Daf | Pad 06 · Doira | Pad 07 · Daf Open |
| Ghana Drum Ensemble | Pad 06 · Apentemma | Pad 07 · Kpanlogo |

## LAT

| Genre | Premier tirage possible | Second tirage possible |
| --- | --- | --- |
| AFRO-PERU | Pad 12 · Castanuelas | Pad 15 · Cajita Tap |
| BAILE FUNK | Pad 11 · Tamborim Rio | Pad 15 · Chocalho |
| BOMBA/PLENA | Pad 12 · Pandero Seco | Pad 14 · Maraca Bomba |
| BOSSA | Pad 14 · Ganza Leve | Pad 15 · Caxixi Bossa |
| CUMBIA | Pad 13 · Guache | Pad 14 · Tablitas |
| FLAMENCO | Pad 12 · Palillos | Pad 15 · Pandereta |
| LATIN JAZZ | Pad 13 · Cabasa Jazz | Pad 16 · Cha Cha Bell |
| MARACATU | Pad 13 · Agbe | Pad 14 · Ganza Nacao |
| MERENGUE | Pad 13 · Bongo Seco | Pad 16 · Maraca Meren |
| REGGAETON | Pad 12 · Guira Corta | Pad 15 · Maraca Perreo |
| SALSA | Pad 11 · Cha Cha Bell | Pad 15 · Maraca Son |
| BATUCADA | Pad 13 · Repique | Pad 15 · Chocalho |
| SON JAROCHO | Pad 15 · Quijada Tap | Pad 16 · Pandero Son |
| TIMBA | Pad 13 · Charanga Bell | Pad 15 · Chekere |
| BÈLÈ | Pad 13 · Tibwa Cross | Pad 16 · Chacha Bele |
| GWO KA | Pad 14 · Chacha Roll | Pad 16 · Ka Rim |
| SHATTA | Pad 11 · Ka Slap | Pad 13 · Chacha Cut |

## AFR

| Genre | Premier tirage possible | Second tirage possible |
| --- | --- | --- |
| West African Mande | Pad 08 · Kenkeni | Pad 14 · Krin |
| Afrobeat Lagos | Pad 08 · Sakara | Pad 14 · Agogo Tap |
| Amapiano & Afro-Log | Pad 08 · Log Knock | Pad 14 · Caxixi Log |
| Ethio-Jazz Groove | Pad 08 · Kebero Tap | Pad 14 · Sistrum |
| Congolese Soukous | Pad 08 · Lokole Tap | Pad 14 · Likembe |
| Nyabinghi Roots | Pad 08 · Kette Tap | Pad 14 · Binghi Bell |
| Moroccan Gnawa & Krakeb | Pad 08 · Tbel Edge | Pad 14 · Qraqeb Snap |
| Afro-House & Tribal Tech | Pad 08 · Tribal Slit | Pad 14 · Axatse House |
| Zimbabwe Shona Mbira | Pad 08 · Ngoma Edge | Pad 14 · Sanza |
| Senegalese Sabar & Tama | Pad 08 · Sabar Rim | Pad 14 · Calabash |
| Ghana Ewe & Kpanlogo | Pad 08 · Apentemma | Pad 14 · Atoke |
| Nigeria Fuji & Bata | Pad 08 · Bata Edge | Pad 14 · Asalato |
| South Africa Gqom & Kwaito | Pad 08 · Gqom Knock | Pad 14 · Gqom Metal Hit |
| Tuareg Tinde & Sahara | Pad 08 · Tinde Skin | Pad 14 · Gourd Tap |
| Shatta Martinique | Pad 12 · Tibwa Rim | Pad 14 · Chacha Cut |
| Bèlè Martinique | Pad 13 · Tibwa Cross | Pad 16 · Chacha Bele |
| Gwo Ka Guadeloupe | Pad 14 · Chacha Roll | Pad 16 · Ka Rim |

## ASI

| Genre | Premier tirage possible | Second tirage possible |
| --- | --- | --- |
| Taiko Matsuri | Pad 05 · Okedo | Pad 10 · Atarigane |
| Javanese Gamelan | Pad 09 · Saron Demung | Pad 10 · Ketuk |
| Balinese Kebyar | Pad 09 · Pemade | Pad 10 · Kantil |
| Chinese Opera Perc | Pad 05 · Tanggu | Pad 10 · Bianzhong |
| Korean Samulnori | Pad 09 · Janggu Rim | Pad 10 · Sogo Tap |
| Zen Temple | Pad 05 · Keisu Low | Pad 10 · Rin Chime |
| Okinawan Eisa & Paranku | Pad 05 · Uchiwa | Pad 09 · Paranku Tap |
| Tibetan Bowls & Ritual Cymbals | Pad 09 · Damaru Tap | Pad 10 · Drilbu |
| Carnatic Mridangam & Ghatam | Pad 09 · Ghatam Tap | Pad 10 · Manjira |
| Royal Nhac & Lithophone | Pad 05 · Trong Tap | Pad 10 · Phach |
| Kabuki Hayashi | Pad 09 · Tsuke Board | Pad 10 · Suzu |
| Bhangra Dhol & Tumbi | Pad 09 · Khartal | Pad 10 · Chimta Ring |
| Thai Piphat & Ranat | Pad 05 · Klong Hit | Pad 10 · Ching Tap |
| Lo-Fi Zen & Bamboo | Pad 05 · Bamboo Node | Pad 10 · Temple Bell |
| Kerala Chenda | Pad 09 · Manjira Tap | Pad 10 · Wood Clap |
| Bianzhong & Court Drums | Pad 05 · Wood Block | Pad 10 · Bronze Clash |
