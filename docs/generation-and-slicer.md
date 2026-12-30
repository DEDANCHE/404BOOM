# Génération, mutations et Slicer

## Choisir une banque

Dans **ENG1 → VA**, choisir **6X6** pour la TR-606. Classic conserve les mêmes paramètres de départ. Acid, Electro et Industrial font varier les paramètres et la graine de bruit. Les huit commandes sont PITCH, DECAY, TONE, ACCENT, SNAPPY, ATTACK, PUNCH et DAMP.

Les menus 8X8 et 9X9 réunissent 35 styles hors presets fixes. Le tirage VA aléatoire utilise ces deux familles. Pour 6X6 et SDS, sélectionner la machine directement. HYB, FM et 808 proposent chacun 19 genres hors ANY. Les [notes de calibration](calibration-6x6-genres.md) précisent les sources utilisées pour les douze ajouts.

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

Choisir la cible à côté de MUTATE, puis la force SUBTLE, MUSICAL ou WILD. Les cibles disponibles dépendent des paramètres exposés par la voix. Le bouton ALL retrouve la mutation complète. Le mode ciblé conserve la graine de frappe et la recette de rendu du pad quand elle existe.

| Intensité | Passages en mode ALL | Usage |
|---|---:|---|
| SUBTLE | 1 | Petits écarts en conservant l’articulation |
| MUSICAL | 2 | Variations intermédiaires en conservant l’articulation |
| WILD | 3 | Écarts plus marqués, avec changement possible d’articulation si la voix le permet |

| Cible | Effet |
|---|---|
| BODY | Modifie la caisse, le résonateur ou les modulateurs de corps. |
| ATTACK | Agit sur le contact, le clic ou le balayage initial. |
| TAIL | Agit sur la décroissance et les paramètres d'amortissement disponibles. |
| TEXTURE | Modifie le bruit, les timbres de caisse claire, le grain ou les vibrations parasites. |
| COLOR | Modifie la tonalité du filtre, la saturation ou la pente spectrale. |
| MORPH | Rapproche les potentiomètres de leur état initial de 25, 50 ou 75 % sur leur échelle normalisée. Il faut une même voix et les mêmes commandes. |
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
| SP-404MKII par USB sur Android | 48 kHz | Autoriser l’accès USB, vérifier le projet et sélectionner une banque avec des pads libres. Une copie de secours est créée dans PADS. |
| Carte SD depuis Windows | WAV extraits du ZIP | Pour le sampler, privilégier 48 kHz. Extraire les WAV dans le dossier `IMPORT` puis les affecter aux pads sur le SP-404MKII. |

Chaque tranche exportée est limitée à huit secondes dans le sens de lecture. Le CSV conserve les positions originales à 48 kHz même si le ZIP contient des WAV à 44,1 kHz.

## Reproduire les mesures

Compiler `tools/audio/MeasureEngines.kt` avec le module JVM audio-dsp puis appeler `MeasureEnginesKt 404` en redirigeant la sortie vers un CSV. Avec `MeasureEnginesKt 404 20`, la collecte couvre vingt graines consécutives, de 404 à 423. Les colonnes `first_pcm` et `last_pcm` distinguent les deux extrémités. Les temps incluent l'initialisation éventuelle de la JVM et de chaque moteur. Utiliser plusieurs passages sur le même appareil avant de tirer une conclusion sur les performances.

`python tools/audio/compare_engines.py avant.csv apres.csv` produit le tableau comparatif sur la sortie standard et les alertes sur la sortie d'erreur. Le contrôle signale les banques incomplètes, les sorties muettes, les extrémités au-delà de 512 unités PCM, plus de deux échantillons en butée et les empreintes PCM identiques dans une banque. Une alerte appelle une inspection. Elle ne modifie aucun son.

La métrique T95 est le temps nécessaire pour atteindre 95 % de l'énergie cumulée du rendu brut. Les références de VA, HYB et FM sont regroupées par genre et rôle. ADD est comparé par genre, car les sources décrivent un matériau. Les groupes de moins de quatre références sont exclus. Les chiffres D20 de SDS-V et MLT décrivent une autre grandeur et restent séparés. Le résultat d'une graine de génération ne caractérise pas toute la distribution.
