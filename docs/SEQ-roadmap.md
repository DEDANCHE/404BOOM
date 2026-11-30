# Feuille de route [SEQ]

`[PADS]` contient les sons. Dans `[SEQ]`, `[PAT]` contient les patterns, `[MIX]` donne accès aux réglages des pads et `[GEN]` génère des grooves par genre. Les trois onglets partagent le projet et sa lecture. Les contrôles d’enregistrement et d’édition de `[PAT]` suivent les gestes du SP‑404MKII.

| Passe | Livraison | Critère de fin |
| --- | --- | --- |
| 1 · Édition et sauvegarde | Onglets `[PAT]` et `[MIX]`, banques A–J, matrice 4 × 4, TR‑REC, BPM, swing, signature, longueur, copie, effacement, audition de sons et export MIDI | Programmer plusieurs mesures avec des sons de deux banques, enregistrer une variation, fermer et rouvrir l’app, puis retrouver les deux patterns |
| 2 · Lecture et mix | Moteur natif multi-mesures, changement de pattern en fin de boucle ou immédiat avec `SUB PAD`, volume, pan et Pad Mute | Enchaîner deux patterns et revenir de `[MIX]` à la même mesure d’édition |
| 3 · Enregistrement | `REC` en boucle, overdub, métronome, quantification, undo, sous-pas et Microscope pour le placement, la vélocité et la hauteur | Enregistrer une prise, corriger une frappe et réécouter la boucle à tempo constant |
| 4 · Génération `[GEN]` | Choix du genre et de la banque de sons, génération, audition et variations, puis sauvegarde dans un emplacement de `[PAT]` | Générer deux variations d’un style avec les sons chargés, sauvegarder l’une et modifier ses notes dans `[PAT]` |
| 5 · Arrangement et export | `PATTERN CHAIN`, `BOUNCE`, `MULTIPAD EXPORT` en WAV et validation du profil MIDI Roland | Importer les WAV de pads au même point dans un DAW et importer un pattern sur le SP‑404MKII après chargement des sons aux bonnes adresses |
| 6 · USB natif | Encoder puis écrire un pattern `.bin` depuis Android dans un emplacement défini | Vérifier l’écriture sur un slot libre, la relecture et l’intégrité des slots voisins sur la machine |

## Données et lecture

- Un projet local contient 160 emplacements de patterns. Un événement référence un son par banque et pad, indépendamment de l’emplacement du pattern. Le premier projet associe les banques A–J aux dix premiers emplacements de banques de `[PADS]`.
- Les événements sont stockés à 480 ticks par noire. Le pattern définit le BPM, le swing, la signature et le nombre de mesures. Le calcul des positions servant au MIDI doit aussi servir à la lecture et au rendu WAV. Le mix appartient au projet.
- Le moteur de groove actuel travaille sur une grille courte et un seul kit. La passe 2 prépare les sons nécessaires hors du callback audio et effectue la transition à la limite de boucle côté natif. Les changements de fader passent par des commandes lissées.
- `EXPORT MID` exporte les notes de la boucle au format SMF 0. `EXPORT 404 MID` reprend la même correspondance des banques et des pads, valide la longueur de la boucle et applique les mutes, les priorités entre frappes simultanées et les coupures de notes provoquées par la frappe suivante du même groupe. L’import Roland et la passe USB native restent à vérifier sur un SP‑404MKII.

## Première tranche

`PATTERN SELECT` donne accès aux emplacements. `REC` arme l’édition, le pad choisit la destination et `REC` ouvre la grille TR‑REC. `SUB PAD` choisit un son, `REMAIN` alterne `TRIG` et `HOLD STEP`, et `EXIT` revient aux emplacements. Les boutons de banques basculent entre leurs deux lettres.

## Lecture et mix

Dans `PATTERN SELECT`, le premier pad lance la boucle et le suivant prépare une transition en fin de pattern. `SUB PAD` + pad demande une bascule immédiate dès que les sons sont chargés. Un appui sur le pad actif ou sur `EXIT` arrête la lecture. Les éditions d’un pattern actif sont prises en compte au prochain tour disponible quand aucun autre pattern n’est en attente.

`[MIX]` regroupe les commandes existantes de volume, de balance et de Pad Mute. `SHIFT` + `REVERSE` puis un pad bascule son mute. `REMAIN` maintient ce mode pour plusieurs pads. Si les sons d’une transition dépassent le cache audio disponible, l’échec est affiché et la boucle active continue.

## Enregistrement et édition

`REC` arme la destination. Dans `RECORD SETTING`, `REMAIN` passe de Real-Time à TR‑REC. En Real-Time, `REC` alterne prise et répétition, `DEL` active l’effacement pendant la durée d’un appui, et `SHIFT` + `PATTERN SELECT` annule la dernière prise. `SHIFT` + pad 9 commande le clic. `VALUE` sélectionne la grille de quantification officielle, avec la force `STRENGTH` pour les grilles droites.

En TR‑REC, `SUB PAD` choisit le son. `CTRL 1` règle les divisions et leurs masques documentés ou la longueur `HOLD STEP`. `PATTERN EDIT` + pas ouvre le Microscope pour ajuster l’item, la hauteur, la vélocité et la position. Un déplacement vers une position déjà occupée par le même pad conserve les deux notes à leurs positions précédentes. La lecture applique la hauteur locale sans changer l’adresse de déclenchement du pad dans le MIDI.

`SHIFT` + pad 10 sélectionne le décompte `OFF`, `1MEAS`, `2MEAS` ou `WAIT`. En mode `WAIT`, la première frappe lance la prise et les frappes suivantes sont conservées pendant le démarrage audio. `PATTERN EDIT` règle le BPM, la longueur lue et le début de la boucle sans effacer les mesures hors plage. La validation sur Android, l’entrée MIDI et les commandes du mode chromatique restent à couvrir.

## Générateur [GEN]

- Les huit styles ont chacun des points d’appui rythmiques, des accents et des valeurs de départ pour le BPM et le shuffle.
- Choisir une banque de `[PADS]` et affecter les rôles aux sons présents. Le résultat utilise les adresses de pads et la même chronologie que les patterns créés dans `[PAT]`.
- Auditionner le brouillon, tirer une variation, puis choisir un emplacement de destination A–J. Le brouillon prend la forme d’un pattern standard éditable dans `[PAT]`. Le stockage demande une confirmation si le pad de destination est occupé.

À 0 %, `VARIATION` joue le motif de base avec le BPM et le shuffle choisis. Au-dessus de 0 %, `REROLL` change la figure rythmique. Les boucles s’organisent en phrases de quatre mesures avec un motif, une réponse, une reprise et une fin de phrase. Les boucles plus courtes placent la fin de phrase sur leur dernière mesure. Le niveau de variation dose les changements de placement, les nuances de vélocité et les fills propres au style. Les fins de blocs de huit mesures et la fin de boucle reçoivent des fills plus marqués. Une autre voix disponible prend le relais si la banque ne contient pas le son prévu pour le fill. Le microtiming dépend du style et du BPM. Les charlestons ouverts sont raccourcis à la frappe de charleston suivante, même si le sample ne fait partie d’aucun groupe d’exclusion.
