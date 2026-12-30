# CHP — génération et références

Dans GENRE, saisir quatre chiffres hexadécimaux (0000 à FFFF) dans SEED # puis choisir ROLL CURRENT. Garder la même sélection de genre, y compris ANY, la tonalité, la gamme et les réglages de génération pour reproduire le tirage dans la même version. Les pads verrouillés conservent leur son. La graine ne contient ni les éditions manuelles ni les sons verrouillés.

RANDOM évite la dernière graine et tente d'éviter le dernier genre résolu dans les sélections aléatoires. La recherche est limitée à 64 nouvelles graines. Le premier tirage et la saisie manuelle ignorent l'historique.

## Repères sonores

Les [mesures](chp-reference.csv) portent sur sept frappes isolées de [T-STUDIO](https://tnosite.com/en/chiptune_sample-2/) et [Dirt-Samples](https://github.com/tidalcycles/Dirt-Samples/tree/master/sid). Sur le premier canal à 44,1 kHz, le départ correspond au premier dépassement de 1 % du pic absolu. T10, T50 et T95 indiquent quand la somme des carrés atteint respectivement 10 %, 50 % et 95 % de l'énergie. La dernière colonne mesure la part des dix premières millisecondes.

ChipKitVoicing utilise T95 comme repère pour orienter le déclin des voix concernées. Le poids dépend de la famille (9 à 18 %) et l'écart relatif est borné avant pondération. T95 diffère du temps de déclin d'une enveloppe. Les associations des deux charleys SID aux articulations ouverte et fermée sont des choix de conception. Les sept sons ne constituent pas une mesure matérielle des quinze familles.

Les variations interviennent après le choix du style et avant le rendu des pads déverrouillés. Le générateur prépare la banque entière dans le même ordre pour conserver les mêmes variations lors d'un tirage partiel. Les WAV de référence ne sont pas embarqués.
