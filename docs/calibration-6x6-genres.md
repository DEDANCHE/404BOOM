# Références de synthèse 6X6 et douze styles

Les [mesures](606-reference.csv) portent sur des fichiers externes. Aucun rendu du moteur n’a été mesuré pendant cette passe. Les coefficients d’enveloppe sont des estimations initiales. Aucun WAV de référence n’est distribué.

## Méthode

Sept prises isolées à 44,1 kHz proviennent de [RolandTR606 dans tidal-drum-machines](https://github.com/ritchse/tidal-drum-machines/tree/main/machines/RolandTR606). Le nom de la banque identifie la source. La provenance matérielle exacte des prises reste à confirmer.

Sur le premier canal, le départ correspond au premier échantillon dépassant 1 % du pic absolu. T10, T50 et T95 indiquent le temps nécessaire pour cumuler 10 %, 50 % et 95 % de l’énergie. La dernière colonne donne la part d’énergie des dix premières millisecondes.

Le dossier local DRUMS apporte 120 frappes PCM de deux secondes au maximum. Chaque ligne donne les médianes de la sélection, limitée à 40 fichiers par famille. Les 22 kicks de REGGAE-TON servent de repère pour le début des basses Perreo. Leur durée ne détermine pas celle d’une basse tenue.

## Choix par famille

| Cible | Référence utilisée | Adaptation |
|---|---|---|
| 6X6 | Sept prises RolandTR606 | Décroissances par circuit. Tom médium interpolé. Les variantes accentuées partagent les coefficients de leur famille. |
| Electro-Funk | [Electro 808](va-genre-medians.csv) | Kick sec, clap étalé, cloche accordée |
| Micro-House | [House 909](va-genre-medians.csv) | Enveloppes courtes, accent réduit |
| Afro-Tech | [Techno 909 et Afrobeats](va-genre-medians.csv) | Corps de kick grave, toms plus longs |
| HYB Baile Funk | [Brazilian Phonk](brazilian-phonk-reference.csv) | Attaques, déclins, timbre de caisse claire et cloche |
| Shatta/Bouyon, Pluggnb/Rage | [Amapiano Shatta, Hoodtrap Jersey, Trap Phonk](hyb-reference-medians.csv) et DRUMS | Durées de corps, caisse claire et charleys adaptées à chaque kit |
| IDM Glitch, Hyperpop, Footwork/Juke | [EFM Minimal, Volca Metallic, DX 80s Electro](fm-old-reference-medians.csv) respectivement | Référence par voix, en conservant les opérateurs du genre |
| Dub Techno, Perreo, Baltimore Club | DRUMS BD et REGGAE-TON | Plages de décroissance choisies musicalement de 1350–2240, 420–680 et 310–510 ms respectivement |

Ces familles voisines ne constituent pas douze banques authentifiées par genre. Les valeurs de décroissance des patches ne sont pas directement comparables au T95 mesuré.

## Utilisation

Dans le Slicer, activer SCRUB pour écouter le signal source au déplacement. Zoomer pour afficher IN et OUT au pas d’une trame. Le ZIP propose 16 bits à 44,1 ou 48 kHz. Les positions du CSV sont toujours exprimées en trames du signal source à 48 kHz. Le transfert direct Android reste à 48 kHz. Sous Windows, utiliser le ZIP ou le dossier pour la carte SD.

MUTATE propose SUBTLE, MUSICAL et WILD. Les variations générales conservent l’articulation en SUBTLE et MUSICAL. WILD autorise les changements d’articulation compatibles. Les kits OLD restent fixes.
