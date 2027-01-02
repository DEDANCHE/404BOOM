# Génération, mutations et Slicer

## Frappes et jeu MIDI

Avec **HYB → ANY**, une nouvelle génération privilégie une famille de caisse claire et de charley différente de la précédente. Le choix explicite d’un genre ou d’une graine reste prioritaire. En mode EXPRESSIVE, le deuxième kick, le ghost snare et le tom aigu tiennent compte de la frappe principale de leur famille. Les charleys ouvert, fermé et à la pédale partagent une partie de leur texture. Cette coordination porte sur les patches générés avant la réintégration des pads verrouillés.

Dans **MIDI · A/B → VELOCITY**, choisir **TOUCH** pour adapter la réponse au type de frappe. Sur les notes intermédiaires, deux frappes successives du même pad sur le même canal alternent légèrement en intensité. La vélocité maximale reste à 127. Les pads OLD, CHP, les basses 808 dédiées et les samples sans modèle conservent une réponse linéaire avec TOUCH. Les quatre courbes précédentes restent disponibles. Un Note On de vélocité zéro ne déclenche ni apprentissage ni frappe.

Le profil **EXPRESSIVE** différencie davantage les gestes de frappe. En mode **DYNAMIC**, les sons étouffés, les frappes à la pédale et les contretemps de shaker sont atténués. Les mutations de durée sont plus progressives pour les kicks, caisses claires et charleys fermés. Dans ADD, les frappes trop proches peuvent être différenciées par leur durée et leur couleur, sans changer l'accordage.

## Suivre une boucle dans le Slicer

À partir de 65 % de sensibilité, le détecteur recherche aussi les attaques qui dépassent brièvement un fond sonore continu. Les impulsions faibles isolées sur un seul bloc sont filtrées sauf après une pause nette. Au zoom maximal, la fenêtre atteint un échantillon. Les zones de fondu sont ombrées quand leur largeur atteint deux pixels. Pendant le déplacement, l’écoute du dernier marqueur se termine sur ce marqueur. L’écoute des autres marqueurs commence au point choisi.

Activer **SNAP ATTACK** avant de choisir une grille de 1/4 à 1/32. Sur une boucle dont la durée est proche d'un nombre entier de pas, le Slicer répartit un écart de tempo de 2,5 % au maximum, limité à un quart de pas. Il recherche ensuite les attaques proches des coupes internes. Sans attaque nette, la coupe reste sur la grille. Choisir **SNAP OFF** pour conserver le tempo saisi. La préécoute au curseur et la découpe utilisent le même point de coupe.

En mode **MULTI**, une attaque détectée à gauche et à droite dans une même bande compte une fois. Les bandes grave, médium et aiguë peuvent chacune contribuer au classement. La molette verticale règle le zoom autour du pointeur et le défilement horizontal déplace la vue agrandie. Sur écran tactile, pincer pour zoomer puis déplacer la fenêtre dans la vue d'ensemble.

Les exports ZIP du Slicer conservent le WAV 16 bits à 44,1 ou 48 kHz. Les positions dans SLICES.csv restent exprimées dans la source à 48 kHz. En cas d'annulation, écarter toute archive partielle laissée par le fournisseur de stockage.

## Choisir une banque

Dans **ENG1 → VA**, choisir **6X6** pour la TR-606. Classic conserve les mêmes paramètres de départ. Acid, Electro et Industrial font varier les paramètres et la graine de bruit. Les huit commandes sont PITCH, DECAY, TONE, ACCENT, SNAPPY, ATTACK, PUNCH et DAMP.

Les menus 8X8 et 9X9 réunissent 35 styles hors presets fixes. Le tirage VA aléatoire utilise ces deux familles. Pour 6X6 et SDS, sélectionner la machine directement. HYB, FM et 808 proposent chacun 19 genres hors ANY. Les [notes de calibration](calibration-6x6-genres.md) précisent les sources utilisées pour les douze ajouts.

## Variations et écoute

En session, RANDOM conserve les huit derniers couples genre/graine par moteur pour les onze générateurs utilisant le sélecteur commun. Le tirage ANY privilégie un genre absent de cet historique. En cas de choix limité, il privilégie un genre plus ancien. CHP évite aussi la dernière famille quand c'est possible. Un genre imposé ne change pas. La première génération et la saisie manuelle contournent cette sélection. Les huit entrées ne contiennent aucun PCM. L'historique audio précédent/suivant reste limité à trois kits.

Le générateur tire maintenant parmi **24 profils** de frappe pour les moteurs qui utilisent PadVariation. Les 12 nouveaux profils associent force, longueur, brillance et texture. Les variantes des deux kicks et des charleys ouverts et fermés sont orientées dans des directions différentes. Les profils ne garantissent pas 24 sons distincts pour chaque instrument. Les corrections sont appliquées à la préparation des paramètres, sans régénération automatique du son.

La génération interactive place le pad sélectionné en tête des travaux s'il est déverrouillé. La publication du kit reste groupée. Les vélocités sont tirées dans l'ordre des pads, indépendamment de l'ordre des travaux. Les modifications de banque intervenues entre le lancement et la publication restent prioritaires.

VA, HYB, FM, ADD, MLT et les percussions acoustiques utilisent ces profils selon les paramètres propres à chaque moteur. Les kits VA sans style conservent le tirage initial sur huit profils. Les mêmes graines peuvent produire des variantes différentes dans les styles concernés.

Sur HYB, MUTATE ALL garde la hauteur des kicks, caisses claires, toms et charleys. SUBTLE conserve le geste. MUSICAL a une chance sur trois de changer le geste sur la dernière passe. WILD en choisit un différent quand la voix le permet. Le tom de type log reste dédié à sa fonction. Une barre de 180 ms sous le pad indique la vélocité du pointeur. Une souris envoie 127.

## Slicer sur Android et Windows

**A SOURCE** lit la sélection à l'endroit, sans normalisation individuelle, avec environ 83 ms de contexte de chaque côté si disponibles. **B SLICE** reprend les bornes, le sens et le niveau choisis. La préécoute est plafonnée à huit secondes. Pour comparer une attaque, laisser la lecture à l'endroit et sélectionner KEEP SOURCE.

Au-dessus de 85 % de sensibilité, le détecteur recherche aussi les doubles frappes avec une remontée après un creux. À 95 %, l'espacement minimal visé est de 20 ms. Les échos peuvent créer des coupes supplémentaires. **SNAP ATTACK** recherche une montée d'amplitude à moins de 12,5 ms du pointeur puis affine la coupe avant la frappe. Cette fenêtre diminue avec le zoom.

**SPLIT AT SILENCE** repère les pauses d'au moins 70 ms où aucun canal ne dépasse 0,004 en amplitude absolue (environ −48 dBFS). Les quinze pauses les plus longues donnent jusqu'à seize tranches. La coupe précède la reprise de 2 ms. Le silence intérieur reste dans la tranche précédente. Un enregistrement entièrement silencieux conserve ses marqueurs.

Le détail de la tranche sélectionnée affiche les bornes, la durée, le tempo et la fréquence estimée. Sur Android, ouvrir SEND. Sur Windows, Maj + flèches gauche/droite déplace IN d'une trame et Alt + Maj + flèches déplace OUT. Ces raccourcis permettent un ajustement précis même avec SNAP actif. Les pistes gauche et droite sont séparées au zoom détaillé.

À l'import, le Slicer analyse jusqu'à 45 secondes en arrière-plan. **USE** applique le tempo proposé sans déplacer les marqueurs. Le calcul recherche des répétitions de 65 à 180 BPM sur au moins trois périodes. Le pourcentage indique la régularité des attaques avec une pénalité si plusieurs tempos sont plausibles. Il ne représente pas une probabilité statistique. Vérifier en particulier les tempos doubles ou divisés par deux.

**F0** indique une note fondamentale locale près du passage le plus fort. Cette mesure est adaptée aux sons monophoniques stables. Un tiret indique une périodicité insuffisante. La note ne donne pas la tonalité musicale de toute la boucle.

Le réglage SWING précède le choix de la division dans BEAT GRID. À 50 %, les intervalles sont égaux. À 60 %, la première tranche occupe 60 % de chaque paire. Les temps pairs restent fixes. Le mode 3T suspend le swing. Au zoom élevé, les déplacements manuels cherchent un passage par zéro dans une fenêtre réduite. La détection automatique reste indépendante du zoom.

**SNAP** alterne entre OFF, ATTACK, 1/8, 1/16 et 1/32. Les trois divisions suivent la grille relative au premier marqueur avec le swing ou les triolets actifs. Les bornes extérieures restent libres. Un ajustement local privilégie les niveaux faibles et les passages par zéro sur les deux canaux. **SCRUB** permet d'écouter un extrait pendant le déplacement. Pour les breaks, essayer MULTIBAND et augmenter SENS pour favoriser les frappes faibles.

## Sources et portée de la calibration

Les [références HYB](hyb-reference-medians.csv) donnent la proportion d'énergie dans les dix premières millisecondes pour le kick, la caisse claire et les deux charleys. L'ajustement du mélange d'attaque est limité à ±5,85 %, ou ±2,925 % pour les styles fortement saturés et Dust. Baile Funk utilise les [mesures Brazilian Phonk](hyb-calibration.md). Shatta/Bouyon combine Amapiano Shatta et Hoodtrap Jersey à 75/25. Pluggnb/Rage combine Hoodtrap Jersey et Trap Phonk à parts égales.

Les autres réglages exploitent les mesures archivées pour les [charleys VA](va-genre-medians.csv), les [attaques et harmoniques FM](fm-old-reference-medians.csv), les [durées ADD](add-reference-medians.csv), les [percussions acoustiques](acoustic-percussion-medians.csv) et les [résonateurs MLT](mlt-reference-medians.csv). Les mesures décrivent les sources. Aucune mesure des nouvelles sorties n'a été effectuée.

### Mesures complémentaires DRUMS

Sur les 372 WAV analysés dans DRUMS, 140 kicks et caisses claires ont servi de repères supplémentaires. Les pourcentages sont les médianes de la fraction d'énergie cumulée pendant les dix premières millisecondes du premier canal à partir de 1 % du pic.

| Dossier | Kicks | Attaque kick | Snares | Attaque snare |
|---|---:|---:|---:|---:|
| REGGAE-TON | 24 | 6,86 % | 45 | 17,99 % |
| HIP HOP | 20 | 8,06 % | 51 | 31,20 % |

Pour ces deux voix, les estimations de Shatta/Bouyon intègrent 25 % des valeurs REGGAE-TON. Pluggnb/Rage intègre 25 % des valeurs HIP HOP. Les 75 % restants proviennent des interpolations décrites plus haut. Les deux genres restent à confronter à des prises dédiées.

### Banque externe BOOMBAP

Sur le premier canal de chaque fichier, la fraction médiane d'énergie restante après 120 ms est de 1,05 % pour le kick, 0,45 % pour la caisse claire, 0,03 % pour le charley fermé, 24,31 % pour le charley ouvert, 0,65 % pour le clap, 0,05 % pour le rim, 20,37 % pour le tom et 48,94 % pour la cymbale. La mesure commence au premier dépassement de 1 % du pic. Ces résultats orientent une réduction progressive des déclins les plus longs du kick, de la caisse claire et du charley fermé dans HYB Boom Bap.

Les 1 179 WAV locaux ont été mesurés à leur fréquence native. Pour chaque trame, la mesure retient le maximum absolu des canaux. Le départ est la première trame dépassant 1 % du pic. T95 est le temps nécessaire pour cumuler 95 % de la somme des carrés. La dispersion observée guide les variations de durée HYB Boom Bap. Les coefficients restent des choix de conception. Les fichiers audio ne sont pas inclus.

| Voix | WAV | T95 médian en ms | Quartiles 25–75 % en ms |
|---|---:|---:|---:|
| Kick | 123 | 92,65 | 70,5–121,5 |
| Snare | 226 | 69,14 | 54,2–89,3 |
| Charley fermé | 252 | 61,18 | 45,6–86,0 |
| Charley ouvert | 100 | 198,95 | 120,1–243,8 |
| Clap | 98 | 84,26 | 59,8–118,0 |
| Rim | 69 | 36,88 | 28,2–55,8 |
| Tom | 205 | 227,96 | 132,6–336,6 |
| Cymbale | 106 | 547,37 | 292,6–1 159,8 |

Une deuxième mesure sur ces fichiers utilise le premier canal et les 45 premières millisecondes après le franchissement de 1 % du pic. Après fenêtrage de Hann, la proportion médiane d'énergie spectrale au-dessus de 5 kHz vaut 67,32 % pour le charley fermé, 70,45 % pour le charley ouvert et 45,07 % pour les cymbales. Ces écarts guident de petites corrections de filtre sur HYB Boom Bap.

## Mesures historiques sur la graine 404

Les tableaux suivants précèdent le passage de la TR-606 dans VA et les derniers ajustements. Ils documentent la campagne initiale. Les résultats actuels restent à mesurer.

Les [501 comparaisons de durée](engine-t95.csv) utilisent les références externes déjà mesurées dans le dépôt. La base de comparaison inclut le travail SDS-V précédent. La distance est la valeur absolue du logarithme du rapport entre T95 généré et T95 de référence. Une diminution indique un rapprochement sur cette seule mesure.

| Moteur | Groupes | Plus proches | Plus éloignés | Distance médiane avant → après |
|---|---:|---:|---:|---:|
| VA | 237 | 91 | 8 | 0,218 → 0,194 |
| HYB | 110 | 35 | 3 | 0,501 → 0,486 |
| FM | 138 | 101 | 11 | 0,550 → 0,501 |
| ADD | 16 | 9 | 0 | 0,947 → 0,895 |

Le [contrôle des sorties PCM brutes](engine-audit.csv) couvre 359 banques de 16 pads. Aucun pad muet. Onze pads ont plus de deux échantillons en butée, dont sept VA, trois CHP SAA1099 et un ADD. Les 38 extrémités au-delà de 512 unités PCM concernent OLD. Les trois paires d'empreintes égales correspondent aux pads 1 et 2, 5 et 6, 10 et 11 du kit OLD Drumtraks. Ces indicateurs précèdent les traitements de sortie. Ils ne démontrent ni un clic audible ni un écrêtage du fichier exporté.

Les changements de calibration ciblent les durées des nouvelles générations VA, HYB, FM et ADD. Les autres familles ont fait l'objet du contrôle de sortie. Les temps de calcul ont été relevés pendant des compilations concurrentes, ce qui exclut de conclure à un gain de vitesse.

## Modifier un pad

Choisir la cible à côté de MUTATE, puis la force SUBTLE, MUSICAL ou WILD. Les cibles disponibles dépendent des paramètres exposés par la voix. Le bouton de cible ouvre un sélecteur. Cochez les commandes à protéger puis choisissez **APPLY**. Une étoile signale les verrous mémorisés pour cet emplacement pendant la session. Ils concernent les mutations et MORPH. Les réglages manuels, REROLL et RESTORE restent indépendants. Avec des verrous actifs, ALL varie les commandes sonores libres. **UNLOCK ALL → APPLY** rétablit la mutation complète. Le mode ciblé conserve la graine de frappe et la recette de rendu du pad quand elle existe.

| Intensité | Passages en mode ALL | Usage |
|---|---:|---|
| SUBTLE | 1 | Petits écarts en conservant l’articulation |
| MUSICAL | 2 | Variations intermédiaires avec changement de frappe possible sur HYB |
| WILD | 3 | Écarts plus marqués, avec changement possible d’articulation si la voix le permet |

| Cible | Effet |
|---|---|
| BODY | Modifie la caisse, le résonateur ou les modulateurs de corps. |
| ATTACK | Agit sur le contact, le clic ou le balayage initial. |
| TAIL | Agit sur la décroissance et les paramètres d'amortissement disponibles. |
| TEXTURE | Modifie le bruit, les timbres de caisse claire, le grain ou les vibrations parasites. |
| COLOR | Modifie la tonalité du filtre, la saturation ou la pente spectrale. |
| MORPH | Rapproche les potentiomètres de leur état initial de 20, 50 ou 80 % sur leur échelle normalisée. Il faut une même voix et les mêmes commandes. |
| RESTORE | Recharge le pad d'origine avec ses données audio puis revient à ALL. Cette opération peut être annulée. |

L'original correspond au début de l'historique local du pad. Les effets d'un paramètre peuvent se chevaucher, par exemple la résonance agit sur le spectre et la durée. Les contrôles ciblés exigent un patch de synthèse. Les banques OLD restent fixes.

## Découper un sample

1. Ouvrir **SLICER** sur Android ou **Slicer Studio** sur Windows. Importer une prise mono ou stéréo, ou charger la démo.
2. Choisir une grille régulière ou détecter les attaques. Augmenter **SENS** pour les frappes faibles. **TRIM** retire le silence aux extrémités. Les reprises après un silence interne sont privilégiées à la détection.
3. Zoomer par pincement ou avec la molette. Déplacer un marqueur sur la forme d’onde. En vue agrandie, **IN −1/+1** et **OUT −1/+1** déplacent la borne d’une trame. Une tranche doit conserver au moins 64 trames. La borne commune modifie aussi la tranche voisine.
4. Activer **SCRUB** pour écouter des extraits de la source pendant le déplacement, à raison de dix extraits par seconde au maximum. Jouer ensuite le pad pour vérifier le résultat avec son sens de lecture et son niveau.
5. **PREV** et **NEXT** suivent l’ordre des tranches dans le fichier. **SORT** réordonne les pads par famille estimée puis par énergie. Le symbole ≈ signale une ressemblance à vérifier à l’oreille. Aucun pad n’est supprimé automatiquement. **UNDO** annule le tri.

MULTI combine les attaques graves, médium et aiguës sur les deux canaux. Le premier événement détecté est prioritaire lorsque les candidats dépassent la limite de pads. Le choix LEVEL est commun à toutes les slices de la session.

- NORMALIZE EACH conserve le traitement de niveau individuel de 404BOOM.
- KEEP SOURCE conserve les contrastes de la prise avant les traitements de sortie. Les microfondus anti-clic restent actifs.
- Le ZIP du Slicer contient SLICES.csv. Les bornes sont exprimées en trames du son décodé à 48 kHz, avant inversion et limitation de durée. Le début est inclus et la fin exclue. Les numéros de pad et de slice commencent à 1.

## Sauvegarder et transférer la découpe

La sauvegarde automatique locale conserve les marqueurs, l’ordre des pads, les inversions, le tempo et la normalisation. Conserver le fichier source séparément. Réimporter le même signal décodé pour retrouver les réglages. Le message **LOCAL SAVE FAILED** signale un problème de lecture ou d’écriture. Conserver alors une copie du ZIP avant de quitter.

Pour passer d’Android à Windows ou inversement, extraire le ZIP, ouvrir le même original sur l’autre appareil et copier le texte complet de `SLICES.csv`, en-tête compris. Appuyer sur **PASTE CSV**. Vérifier les bornes et le tempo. **UNDO** et **REDO** couvrent aussi le tempo et la normalisation de la découpe importée.

| Destination | Format | Procédure |
|---|---|---|
| ZIP Android ou Windows | WAV PCM 16 bits, 48 kHz par défaut ou 44,1 kHz | Choisir le format avant **SAVE ZIP**. La stéréo est disponible pour une source stéréo. |
| SP-404MKII par USB sur Android et Windows | 48 kHz | Autoriser l’accès USB, vérifier le projet et sélectionner une banque avec des pads libres. Une copie de secours est créée dans PADS. |
| Carte SD depuis Windows | WAV extraits du ZIP | Pour le sampler, privilégier 48 kHz. Extraire les WAV dans le dossier `IMPORT` puis les affecter aux pads sur le SP-404MKII. |

Chaque tranche exportée est limitée à huit secondes dans le sens de lecture. Le CSV conserve les positions originales à 48 kHz même si le ZIP contient des WAV à 44,1 kHz.

## Reproduire les mesures

Compiler `tools/audio/MeasureEngines.kt` avec le module JVM audio-dsp puis appeler `MeasureEnginesKt 404` en redirigeant la sortie vers un CSV. Avec `MeasureEnginesKt 404 20`, la collecte couvre vingt graines consécutives, de 404 à 423. Les colonnes `first_pcm` et `last_pcm` distinguent les deux extrémités. Les temps incluent l'initialisation éventuelle de la JVM et de chaque moteur. Utiliser plusieurs passages sur le même appareil avant de tirer une conclusion sur les performances.

`python tools/audio/compare_engines.py avant.csv apres.csv` produit le tableau comparatif sur la sortie standard et les alertes sur la sortie d'erreur. Le contrôle signale les banques incomplètes, les sorties muettes, les extrémités au-delà de 512 unités PCM, plus de deux échantillons en butée et les empreintes PCM identiques dans une banque. Une alerte appelle une inspection. Elle ne modifie aucun son.

La métrique T95 est le temps nécessaire pour atteindre 95 % de l'énergie cumulée du rendu brut. Les références de VA, HYB et FM sont regroupées par genre et rôle. ADD est comparé par genre, car les sources décrivent un matériau. Les groupes de moins de quatre références sont exclus. Les chiffres D20 de SDS-V et MLT décrivent une autre grandeur et restent séparés. Le résultat d'une graine de génération ne caractérise pas toute la distribution.

## Transfert direct sous Windows

Sauvegardez le projet avant le premier envoi. Cette fonction expérimentale reste à vérifier sur matériel. Branchez un seul SP-404MKII avec un câble de données et fermez les autres applications utilisant son port série. Windows doit présenter un seul port COM CDC correspondant à `0582:02E7`. Une connexion MIDI seule ne suffit pas.

Dans **OPT**, lancez la détection USB. Vérifiez le projet actif sur le sampler, puis choisissez **EXPORT → USB · SP-404MKII** et une banque dont les pads de destination sont libres. Dans le Slicer, sélectionnez **USB SP-404MKII**. Pour un lot, choisissez d’abord la destination USB puis **FLASH USB**. Gardez le câble branché jusqu’à la fin du transfert. Sur les deux plateformes, le transfert direct relit le fichier temporaire avant son affectation au pad puis vérifie la version publiée. Cette seconde lecture peut rallonger le transfert.

**USB · SD /IMPORT** dépose les WAV sur la carte du sampler pour une affectation ultérieure. Si le port est indisponible, exportez un ZIP et décompressez-le dans le dossier `IMPORT` de la carte.

## Profondeur, comparaison et lecture USB

Sur Android et Windows, ouvrez la cible de mutation puis choisissez **DEPTH** de 1 à 100 % pour une cible sonore, MORPH ou ALL avec verrous. Le curseur règle la profondeur maximale du geste. Les commandes discrètes avancent au minimum d'un cran si elles changent. Pour MORPH, la valeur représente la fraction de retour vers la référence. Changer de préréglage d'intensité efface le pourcentage personnalisé.

Lors d'une bascule A/B, la préécoute atténue le son entrant s'il est plus fort, dans une limite d'environ 12 dB. Le calcul utilise une estimation de la puissance des trames actives. Les données du pad et le niveau exporté restent inchangés.

**SCAN** exige le projet déjà actif sur le SP-404MKII. Sous Windows, le dialogue d'envoi direct affiche les numéros occupés lors de la dernière lecture. Sur Android, consultez la grille de lecture dans les options. Relancez la lecture après toute modification de banque. Le contrôle avant écriture reste indépendant de cet aperçu.

La miniature des pads utilise une échelle en racine carrée et signale en orange les crêtes échantillonnées proches du maximum numérique. Cet aperçu ne permet pas de conclure à une saturation. Dans le Slicer, le défilement horizontal avance au moins d'une trame au zoom maximal.

## Envoi de pads individuels

Pour un kit, sélectionnez **EXPORT → USB · SP-404MKII → USB PADS**. Activez les numéros voulus sur la grille puis choisissez **APPLY**. Par défaut, le pad 7 arrive en position 7, même si les six premiers ne sont pas envoyés. La banque de destination est choisie dans le dialogue d'export. Le symbole **!** reprend la dernière lecture de la banque indiquée. Sur Android, contrôlez la lettre de banque avant confirmation. Le logiciel vérifie les emplacements sur le sampler avant l'écriture.

Une sélection explicite exige le projet déjà actif. Elle conserve le tempo de la banque et évite les commandes finales de sélection de banque et de pad. La banque source PADS est conservée. Un export local simultané contient le kit entier. Pour reprendre après interruption, gardez le même kit, les mêmes réglages et la même sélection. Cette sélection concerne uniquement l'envoi direct d'un kit, hors Slicer, lots et dossier SD. Sauvegardez le projet avant utilisation. Le transfert partiel reste à valider sur matériel.

## Commandes de mutation

**GESTURE** agit sur les paramètres de frappe disponibles. **MATERIAL** regroupe les paramètres de caisse, de résonance et de texture compatibles. Les cibles dépendent des commandes présentes sur le pad. **LOCK DECAY** protège les commandes de décroissance, d'amortissement et de résonance temporelle exposées. La durée audible peut encore varier avec le timbre. Le repère sur la glissière et le point sur le potentiomètre indiquent un écart avec la référence A/B. Un double appui restaure la valeur de référence lorsque celle-ci est disponible.

## Routage et journal USB

Dans **USB PADS**, choisissez les sources puis touchez une correspondance pour changer son numéro de destination. Deux destinations déjà attribuées sont échangées. **1:1** rétablit les numéros d'origine. Après lecture de la banque, **FIRST FREE** propose les premiers emplacements libres dans l'ordre des sources. Vérifiez la lettre de banque, les numéros et le projet avant de valider. Une affectation automatique est liée à la banque lue. Une nouvelle lecture est nécessaire si le contenu du sampler a changé.

**LAST TRANSFER** affiche jusqu'à 96 lignes du dernier envoi de kit en mémoire. Pour reprendre après interruption, rétablissez exactement les mêmes correspondances. Ne relancez pas FIRST FREE après un envoi partiel, car les pads déjà reçus ne sont plus libres.

## Nouveautés Slicer, Chromatic 16, Sample Chain & Presets

- **AUTO TRANSIENTS & AUTO ZERO-CROSS (Slicer Studio)** : bouton `AUTO TRANSIENTS` dédié avec sensibilité réglable (`SENS` + préréglages `LOW 25%`, `MED 50%`, `HIGH 80%`) et bouton `AUTO ZERO-CROSS` en 1 clic qui recale toutes les coupes sur le passage par zéro le plus propre (±5 ms) en une seule opération annulable.
- **Détection BPM double-bande & Key polyphonique** : `SampleKeyBpmAnalyzer` combine nouveauté pleine bande et passe-bas ~180 Hz (60–190 BPM) avec un chromagramme Goertzel (moyenne boxcar anti-aliasing) corrélé aux profils Krumhansl-Schmuckler majeur/mineur. Un clic sur le bouton de tonalité verrouille `KEY` + `SCALE` sans régénérer le kit.
- **Rendu Chromatic 16-Pad** : depuis la barre `TWK` (`[16-KEY -> PADS]` / `[16-KEY -> ZIP]`) ou le menu du pad (`[CHROMATIC -> PADS]` / `[CHROMATIC -> ZIP]`), génère 16 pads pitchés selon la gamme active (`ChromaticBankBuilder`, plafond 6 s avec fondu de sortie 5 ms, choke group monophonique).
- **Export Sample Chain (`.wav` + `.ot`)** : concatène les 16 pads en un WAV 44,1 kHz (natif Octatrack) à 16 tranches équidistantes avec marqueurs RIFF `cue `/`LIST`/`adtl`/`labl` (Ableton Simpler, Digitakt, OP-1) et sidecar Octatrack `.ot` de 832 octets avec checksum.
- **Presets multi-sampler dans les ZIP** : chaque archive de kit/batch/slicer embarque automatiquement `.xpm` (Akai MPC v2.1), `.sfz` (Koala / SFZ), `.adg` (Ableton Live Drum Rack en XML gzippé) et `.RTrackTemplate` (REAPER) avec noms de pads et choke groups mappés.
- **Desktop TR-Xs, drag-and-drop sortant & MIDI Learn** : onglet `TR-Xs` actif sur Desktop (`[DRAG ZIP]`), pastille `WAV` sur chaque pad + poignées `DRAG 16 WAV` / `DRAG ZIP`, raccourcis `Ctrl+Y` / `Space` / `Shift+Space` (désactivés dans Slicer, TR-Xs et modales), et profils MIDI Learn par contrôleur (`SP404MK2`, `LAUNCHPAD`, `MPD` canal 10, `CUSTOM`).

## Repères sonores

Dans le Slicer, **FIRST BEAT** place le curseur sur la première pulsation estimée quand une phase se distingue. Il ne garantit pas le premier temps de la mesure. **BREAK GRID** propose jusqu'à 16 tranches sur la région active, en rapprochant les coupes des attaques. Vérifiez la grille à l'écoute. UNDO restaure les marqueurs précédents.

Sur les commandes de hauteur en Hz, le nom de note indique le demi-ton le plus proche. **L** signale un verrou de mutation. Le réglage manuel reste possible.

## Édition Android et Windows

- Dans la mutation, LOCK PITCH protège les commandes de hauteur. ART varie uniquement l’articulation des voix compatibles. HEAR A et HEAR B permettent de comparer deux états disponibles sans remplacer le pad actif. COPY ONE CONTROL applique immédiatement le réglage choisi depuis un pad compatible. Annuler permet de revenir en arrière.
- Dans le Slicer, les repères vert menthe indiquent les attaques détectées. Au-dessus de 65 % de sensibilité, le détecteur tient aussi compte des changements de brillance à niveau stable. MATCH LOOP END cherche une fin proche qui réduit la rupture de niveau et de pente sur chaque canal, puis joue quatre passages. La recherche est limitée à 4 ms et au douzième de la durée, pour les tranches de 128 images audio à 8 secondes. Vérifier également la tranche suivante si la limite est commune. Annuler restaure la découpe.
- Pour le transfert USB, lire la banque cible avant de choisir les destinations. Le signe ! signale les pads occupés lors de la lecture. SAVE remplace la mémoire choisie parmi trois emplacements locaux. LOAD rappelle le routage pour le projet et la banque compatibles, sans envoyer de son ni autoriser un écrasement. Le temps restant est indicatif, surtout après une reprise. Après interruption, relire la banque avant tout nouvel envoi.

## Comparaison, export et reprise USB

- Dans MUTATE, toucher A / ORIGINAL pour parcourir les états précédents du pad, du plus récent au plus ancien. HEAR B conserve la version éditée. MATCH atténue le côté le plus fort selon la fenêtre de 80 ms la plus énergique. RAW conserve les niveaux enregistrés. Cette écoute ne déplace pas l’historique.
- Dans le Slicer, une sensibilité de 84 % ou plus active une recherche supplémentaire des frappes faibles après un creux. Une attaque doit être soutenue dans la fenêtre suivante. MATCH LOOP END indique sa plage si la tranche est trop courte ou trop longue.
- CHECK PAD ENDS indique les pads dont la dernière valeur dépasse environ −36 dBFS avec une énergie résiduelle sur la dernière milliseconde. Écouter ces fins avant l’export. L’indicateur examine le PCM stocké, sans appliquer de fondu ni modifier les boucles.
- Après remplacement d’un pad routé, rouvrir USB PADS et valider le routage. Une modification du projet ou du kit pendant la demande d’autorisation USB peut interrompre l’envoi. Le journal distingue les nouvelles confirmations, les pads déjà vérifiés et les destinations sans confirmation. Le temps restant est une estimation fondée sur les nouvelles confirmations de la banque.

## Repères visuels et édition groupée

- Sur la grille principale, [*] indique un historique d’édition disponible et [L*] un pad verrouillé avec historique. La durée du PCM à 48 kHz apparaît sur les pads non compacts. Une barre orange signale un pic proche de la pleine échelle dans les points affichés. Ce repère ne prouve pas une saturation.
- Dans le Slicer, sélectionner plusieurs tranches en mode groupe. IN−1 et IN+1 déplacent ensemble leurs débuts d’une image audio. OUT−1 et OUT+1 déplacent les fins. Une limite commune modifie aussi la tranche voisine. La commande entière reste bloquée si elle sort du fichier ou raccourcit une tranche sous 64 images. Une seule annulation restaure les limites.
- La crête en dBFS mesure la tranche source sélectionnée sur tous les canaux, avant normalisation et traitement. Le calcul se fait en arrière-plan. MATCH LOOP END compare aussi la courbure locale de chaque canal.
- USB PADS → USB HISTORY affiche au maximum 20 bilans locaux d’envois directs de kits. Chaque ligne indique la date locale, le projet, la banque, le résultat et les nombres de pads nouveaux, précédemment confirmés et prévus. Les demandes abandonnées avant le démarrage du transfert, les lots et le Slicer ne sont pas inclus. Cet historique ne garantit pas l’état actuel du sampler.

## Détection et écoute sur Android et Windows

- Dans MUTATE, toucher PITCH ESTIMATE pour estimer la hauteur du corps du son, puis toucher à nouveau pour masquer la valeur. Le calcul analyse le pad mono à 48 kHz, ignore les 12 premières millisecondes après le départ détecté et utilise au maximum 120 ms. La plage est de 40 à 1 000 Hz. Un son court, bruité ou très modulé peut produire NO STABLE PITCH ou une harmonique. Aucun réglage ne change.
- BREAK analyse les graves, les médiums et les aigus séparément. Il favorise les remontées brèves des médiums et réduit le poids des aigus isolés. SENS parcourt la plage sensible de 75 à 95 %. MULTIBAND conserve sa plage normale. BREAK GRID reste la commande de grille au tempo.
- MATCH LOOP END compare également la forme du signal dans les 16 à 32 images audio précédant les deux limites. À proximité du début de fichier ou dans le silence, seuls les critères locaux s’appliquent. Un marqueur hors écran ne peut plus être saisi par erreur au bord de la forme d’onde.
- En cas de commande USB non résolue, reconnecter le SP puis relire la destination avant de reprendre. Les contrôles se font entre lots de données. Le protocole ne fournit pas un identifiant unique pour chaque réponse fichier.
