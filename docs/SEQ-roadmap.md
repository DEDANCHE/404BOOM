# Feuille de route [SEQ]

`[PADS]` contient les sons. Dans `[SEQ]`, `[PAT]` contient les patterns et `[MIX]` donne accès aux réglages des pads. Les contrôles de `[PAT]` suivent les gestes de création et d’édition du SP‑404MKII. `[GEN]` est en pause.

| Passe | Livraison | Critère de fin |
| --- | --- | --- |
| 1 · Édition et sauvegarde | Onglets `[PAT]` et `[MIX]`, banques A–J, matrice 4 × 4, TR‑REC, BPM, swing, signature, longueur, copie, effacement, audition de sons et export MIDI | Programmer plusieurs mesures avec des sons de deux banques, enregistrer une variation, fermer et rouvrir l’app, puis retrouver les deux patterns |
| 2 · Lecture et mix | Moteur natif multi-mesures, changement de pattern en fin de boucle ou immédiat avec `SUB PAD`, volume, pan et Pad Mute | Enchaîner deux patterns et revenir de `[MIX]` à la même mesure d’édition |
| 3 · Enregistrement | `REC` en boucle, overdub, métronome, quantification, undo, sous-pas et Microscope pour le placement, la vélocité et la hauteur | Enregistrer une prise, corriger une frappe et réécouter la boucle à tempo constant |
| 4 · Génération `[GEN]` (en pause) | Choix du genre et de la banque de sons, génération, audition et variations, puis sauvegarde dans un emplacement de `[PAT]` | Générer deux variations d’un style avec les sons chargés, sauvegarder l’une et modifier ses notes dans `[PAT]` |
| 5 · Arrangement et export | `PATTERN CHAIN`, `BOUNCE` WAV et `MULTIPAD` ZIP de stems WAV dans `[PAT]`, puis validation des exports | Importer les WAV de pads au même point dans un DAW et importer un pattern sur le SP‑404MKII après chargement des sons aux bonnes adresses |
| 6 · Fichiers et USB natif | Import et export local des fichiers `.BIN` de notes de pads, puis transfert USB | Vérifier l’écriture sur un slot libre, la relecture et l’intégrité des slots voisins sur la machine |

## Données et lecture

- Un projet local contient 160 emplacements de patterns. Un événement référence un son par banque et pad, indépendamment de l’emplacement du pattern. Le premier projet associe les banques A–J aux dix premiers emplacements de banques de `[PADS]`.
- Les événements sont stockés à 480 ticks par noire. Le pattern définit le BPM, le swing, la signature et le nombre de mesures. Le calcul des positions servant au MIDI doit aussi servir à la lecture et au rendu WAV. Le mix appartient au projet.
- Le moteur de groove actuel travaille sur une grille courte et un seul kit. La passe 2 prépare les sons nécessaires hors du callback audio et effectue la transition à la limite de boucle côté natif. Les changements de fader passent par des commandes lissées.
- `EXPORT MID` exporte les notes de la boucle au format SMF 0. `EXPORT 404 MID` reprend la même correspondance des banques et des pads, valide la longueur de la boucle et applique les mutes, les priorités entre frappes simultanées et les coupures de notes provoquées par la frappe suivante du même groupe. L’import sur le SP‑404MKII reste à vérifier sur la machine.

## Première tranche

`PATTERN SELECT` donne accès aux emplacements. `REC` arme l’édition, le pad choisit la destination et le second `REC` démarre la prise. Les boutons de banques basculent entre leurs deux lettres.

## Lecture et mix

Dans `PATTERN SELECT`, le premier pad lance la boucle et le suivant prépare une transition en fin de pattern. `SUB PAD` + pad demande une bascule immédiate dès que les sons sont chargés. Un appui sur le pad actif ou sur `EXIT` arrête la lecture. Les éditions d’un pattern actif sont prises en compte au prochain tour disponible quand aucun autre pattern n’est en attente.

`[MIX]` regroupe les commandes existantes de volume, de balance et de Pad Mute. `SHIFT` + `REVERSE` puis un pad bascule son mute. `REMAIN` maintient ce mode pour plusieurs pads. Si les sons d’une transition dépassent le cache audio disponible, l’échec est affiché et la boucle active continue.

## Enregistrement et édition

`REC` arme la destination. Dans `RECORD SETTING`, `REMAIN` passe de Real-Time à TR‑REC. Avant le second `REC`, `EXIT` annule les réglages de la destination et le pad reste libre. Une fois la prise démarrée, le premier `EXIT` sauvegarde le pattern et revient aux emplacements pendant que la boucle continue. Le suivant arrête la lecture. `EXIT` dans un écran de réglages ouvert pendant la prise revient d’abord à la prise.

En Real-Time, `REC` alterne prise et répétition, et `DEL` active l’effacement pendant la durée d’un appui. `SHIFT` + `PATTERN SELECT` rétablit les notes du début de la prise, avec un nouveau point de départ à la reprise après répétition. Le même raccourci annule les notes modifiées en TR‑REC. `SHIFT` + pad 9 commande le clic. `VALUE` sélectionne la grille de quantification officielle, avec la force `STRENGTH` pour les grilles droites.

En TR‑REC, maintenir `SUB PAD` pendant la sélection du son. Un appui bref ouvre le sélecteur à une main. Maintenir aussi `VALUE` pendant le choix du pad permet de sélectionner le son en silence. Pendant l’édition d’une mesure, maintenir `DEL` et appuyer sur `A/F` efface les notes du son sélectionné. `B/G` efface les notes de tous les sons de cette mesure. `CTRL 1` règle les divisions et leurs masques documentés ou la longueur `HOLD STEP`. Maintenir `PATTERN EDIT` et toucher un pas occupé ouvre le Microscope pour ajuster l’item, la hauteur, la vélocité et la position. Un déplacement vers une position déjà occupée par le même pad conserve les deux notes à leurs positions précédentes. La lecture applique la hauteur locale sans changer l’adresse de déclenchement du pad dans le MIDI.

Pendant la lecture en TR‑REC, choisir un son via `SUB PAD`, puis toucher `REC` en rythme. Le séquenceur ajoute une note au point entendu, avec la hauteur, la vélocité et la tenue choisies. Dans `RECORD SETTING`, `CTRL 2` règle la quantification TAP, dont `OFF` et `1/32T`, et `CTRL 3` règle le shuffle de la grille TR‑REC. [Manuel Roland — Tap recording](https://static.roland.com/manuals/sp-404mk2_reference_v550/en-US/9359220393615499.html)

`SHIFT` + pad 10 sélectionne le décompte `OFF`, `1MEAS`, `2MEAS` ou `WAIT`. En mode `WAIT`, la première frappe lance la prise et les frappes suivantes sont conservées pendant le démarrage audio. `PATTERN EDIT` règle le BPM, la longueur lue et le début de la boucle sans effacer les mesures hors plage. La validation sur Android et l’entrée MIDI restent à couvrir.

Dans `PATTERN SELECT`, `SHIFT` + pad 11 ouvre `TAP TEMPO` pour le pattern sélectionné. Taper la pulsation sur `SUB PAD`, puis valider le BPM affiché avec `EXIT`. Dans `RECORD SETTING` et `PATTERN EDIT`, `SUB PAD` applique directement le tempo au pattern en cours. [Manuel Roland — Tap Tempo](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7936961178509451.html)

## Édition de patterns

- `COPY` sélectionne la source, puis la destination. `COPY` ou `VALUE` valide. Pour supprimer un pattern au repos, choisir le pad après `DEL`, puis valider avec `DEL` ou `VALUE`.
- Après avoir choisi les deux emplacements dans `COPY`, appuyer sur `REMAIN` pour afficher les pads référencés. Sélectionner les pads à extraire, éventuellement dans plusieurs banques. Appuyer de nouveau sur `REMAIN` puis valider avec `VALUE` ou `COPY`. Le nouveau pattern conserve les réglages de l’original et les notes des pads sélectionnés sur toute sa longueur. Une sélection vide empêche l’écrasement de la destination. [Manuel Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7932916378504075.html)
- Avec la lecture arrêtée, `SHIFT` + pad 5 ouvre `EXCHANGE`. Sélectionner deux emplacements, éventuellement dans deux banques, puis confirmer par `VALUE` ou `COPY`. Un emplacement vide permet de déplacer le pattern. `EXIT` annule. [Manuel Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7931738778502539.html)
- Dans `PATTERN SELECT`, à l’arrêt, maintenir `COPY` puis toucher `EXIT` pour ouvrir `COPY BANK`. Choisir la source, avancer le curseur avec `VALUE ▶`, choisir la destination puis confirmer par `VALUE` ou `COPY`. La destination reprend les 16 emplacements de la source, y compris les emplacements vides. [Manuel Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7933505178504843.html)
- À l’arrêt, maintenir `DEL` puis toucher `EXIT` pour ouvrir `DELETE BANK`. Choisir la banque et confirmer avec `VALUE`. L’écran indique le nombre de patterns à supprimer. Dans les deux écrans de banque, `EXIT` annule. [Manuel Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7934605978506379.html)
- Dans `PATTERN SELECT`, choisir la banque puis appuyer sur `SHIFT` + `COPY`. `VALUE` confirme la protection locale de la banque de patterns ou la retire. Tant que la banque est protégée, ses patterns restent lisibles et exportables. Créer, éditer, supprimer, échanger ou remplacer un pattern dans cette banque est bloqué. [Raccourci Roland](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/8003597978584715.html)
- Dans `PATTERN EDIT`, `VALUE` ouvre `DUPLICATE` et `CROP`. Maintenir `DEL`, sélectionner les mesures dans la boucle puis appuyer sur `VALUE` avant de relâcher `DEL`. Relâcher avant la validation annule la sélection. Un appui bref sur `DEL` permet de procéder à une main avec `VALUE` puis `CONFIRM`. `RECORD SETTING` ouvre la quantification par plage et par pad. L’écran affiche la plage et le nombre de notes sélectionnées. Si un déplacement devait superposer deux frappes du même pad, la frappe qui rencontre cette position occupée garde son placement d’origine. [Manuel Roland — Quantize](https://static.roland.com/manuals/sp-404mk2_reference_v500/en-US/7930714778501003.html)
- En TR‑REC, la grille signale les pas tenus. `PITCH/SPEED` bascule entre le pitch fixe et la saisie par gamme. Une pression sur `VALUE` fait défiler les gammes. Un pad référencé reste sélectionnable si son sample est absent de `[PADS]`.

## Chaînes de patterns

Dans `PATTERN SELECT`, maintenir `HOLD` et choisir un des 16 emplacements de chaîne. Ajouter les patterns des banques A–J au curseur `VALUE`, avec 16 entrées au maximum. `DEL` supprime l’entrée au curseur et `SHIFT` + `DEL` restaure la chaîne sauvegardée. `EXIT` enregistre. `SUB PAD` commande la lecture et `START/END` sélectionne la répétition `ALL`, `CURRENT` ou `OFF`. Les changements et la fin de `OFF` se font aux limites de boucle du moteur audio. [Manuel Roland — Pattern Chain](https://static.roland.com/manuals/sp-404mk2_reference_v500/en-US/7925133978493323.html)

## Rendu WAV des patterns

Sélectionner un pattern dans `PATTERN SELECT`, puis choisir `BOUNCE` pour le mix stéréo 48 kHz / 16 bits ou `MULTIPAD` pour un ZIP de stems stéréo 48 kHz / 32 bits flottants. Le moteur natif rend une boucle complète en conservant le placement, la hauteur, le gate, le panorama, le volume et les groupes de coupure. Les stems par pad audible sont prélevés avant le limiteur commun et partagent le même point de départ et la même longueur. Les pads audibles manquants doivent être chargés dans `[PADS]`. [Manuel Roland — Exporting Patterns](https://static.roland.com/manuals/sp-404mk2_app_v4/en-US/8027431578652811.html)

## Fichiers .BIN du SP‑404MKII

`IMPORT BIN` lit les fichiers `PTN` à notes de pads. Les adresses A–J, les vélocités, la hauteur de −12 à +12, la signature et les bornes de boucle sont conservées. Le fichier ne fournit pas le BPM. L’import reprend celui de la destination si elle contient déjà un pattern, ou 120 BPM pour un emplacement libre.

`EXPORT BIN` écrit le pattern entier, y compris les notes hors boucle, et conserve son code de signature lorsqu’il provient d’un fichier. Les nouveaux patterns exportables en BIN sont en 3/4 ou 4/4, dont les codes figurent dans les captures. Le gate est encodé comme le dernier tick inclus. Une note de 120 ticks s’écrit donc 119 dans le fichier. Les mouvements, les codes de hauteur inconnus et les notes de plus de 65 536 ticks sont signalés. Le codec s’appuie sur la [structure PTN documentée](https://github.com/TuscanPL/SparkyMK2/blob/main/docs/re/04-patterns.md) et les [captures de boucles et de notes transposées](https://github.com/gsterlin/sp404mk2-tools/blob/main/pattern/PTN00001-LIST.TXT).

Pour valider l’aller-retour sur la machine, exporter un projet Roland sur carte SD et ouvrir dans 404BOOM un fichier de son dossier `PTN`. Comparer les adresses de sons, la position, la vélocité et la hauteur des notes dans le Microscope, puis vérifier les bornes de boucle dans `PATTERN EDIT`. Réexporter le BIN modifié, puis le déposer sur un pad pattern libre dans l’app Roland, avec les mêmes sons aux mêmes adresses et le BPM d’origine. Vérifier la lecture et exporter de nouveau le projet sur carte SD pour comparer les durées de notes et les bornes de boucle dans le fichier produit par la machine. [Export du projet sur carte SD](https://static.roland.com/manuals/sp-404mk2_reference_v4/en-US/7960897178540171.html) · [Import de BIN dans l’app Roland](https://static.roland.com/manuals/sp-404mk2_app_v4/en-US/8026765978652043.html).

## Générateur [GEN]

- Les huit styles ont chacun des points d’appui rythmiques, des accents et des valeurs de départ pour le BPM et le shuffle.
- Choisir une banque de `[PADS]` et affecter les rôles aux sons présents. Le résultat utilise les adresses de pads et la même chronologie que les patterns créés dans `[PAT]`.
- Auditionner le brouillon, tirer une variation, puis choisir un emplacement de destination A–J. Le brouillon prend la forme d’un pattern standard éditable dans `[PAT]`. Le stockage demande une confirmation si le pad de destination est occupé.

À 0 %, `VARIATION` joue le motif de base avec le BPM et le shuffle choisis. Au-dessus de 0 %, `REROLL` change la figure rythmique. Les boucles s’organisent en phrases de quatre mesures avec un motif, une réponse, une reprise et une fin de phrase. Les boucles plus courtes placent la fin de phrase sur leur dernière mesure. Le niveau de variation dose les changements de placement, les nuances de vélocité et les fills propres au style. Les fins de blocs de huit mesures et la fin de boucle reçoivent des fills plus marqués. Une autre voix disponible prend le relais si la banque ne contient pas le son prévu pour le fill. Le microtiming dépend du style et du BPM. Les charlestons ouverts sont raccourcis à la frappe de charleston suivante, même si le sample ne fait partie d’aucun groupe d’exclusion.
