# Génération, mutations et Slicer

## Résultats sur la graine 404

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

Choisir la cible à côté de MUTATE, puis la force SUBTLE, NORMAL ou WILD. Les cibles disponibles dépendent des paramètres exposés par la voix. Le bouton ALL retrouve la mutation complète. Le mode ciblé conserve la graine de frappe et la recette de rendu du pad quand elle existe.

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

MULTI combine les attaques graves, médium et aiguës sur les deux canaux. Le premier événement détecté est prioritaire lorsque les candidats dépassent la limite de pads. Le choix LEVEL est commun à toutes les slices de la session.

- NORMALIZE EACH conserve le traitement de niveau individuel de 404BOOM.
- KEEP SOURCE conserve les contrastes de la prise avant les traitements de sortie. Les microfondus anti-clic restent actifs.
- Le ZIP du Slicer contient SLICES.csv. Les bornes sont exprimées en trames du son décodé à 48 kHz, avant inversion et limitation de durée. Le début est inclus et la fin exclue. Les numéros de pad et de slice commencent à 1.

## Reproduire les mesures

Compiler `tools/audio/MeasureEngines.kt` avec le module JVM audio-dsp puis appeler `MeasureEnginesKt 404` en redirigeant la sortie vers un CSV. Les temps incluent l'initialisation éventuelle de la JVM et de chaque moteur. Utiliser plusieurs passages sur le même appareil avant de tirer une conclusion sur les performances.

`python tools/audio/compare_engines.py avant.csv apres.csv` produit le tableau comparatif sur la sortie standard et les alertes sur la sortie d'erreur. Le contrôle signale les banques incomplètes, les sorties muettes, les extrémités au-delà de 512 unités PCM, plus de deux échantillons en butée et les empreintes PCM identiques dans une banque. Une alerte appelle une inspection. Elle ne modifie aucun son.

La métrique T95 est le temps nécessaire pour atteindre 95 % de l'énergie cumulée du rendu brut. Les références de VA, HYB et FM sont regroupées par genre et rôle. ADD est comparé par genre, car les sources décrivent un matériau. Les groupes de moins de quatre références sont exclus. Les chiffres D20 de SDS-V et MLT décrivent une autre grandeur et restent séparés. Le résultat d'une graine de génération ne caractérise pas toute la distribution.
