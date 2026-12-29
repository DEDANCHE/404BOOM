# Audit [MLT] — Android et Windows

## Suite donnée à l’audit

Les dix points ci-dessous décrivent la révision initiale. Les modifications locales conservent la recette de frappe pendant les éditions, synchronisent le nom des notes et appliquent le contour aux couches de préécoute. Le [rendu version 4](mlt-calibration.md) refuse les styles inconnus, les anciennes versions de patch et les partages MLT par graine seule.

BUZZ reste accessible à zéro sur les marimbas à membrane. Le potentiomètre affiche le T60 nominal. KIT BALANCE est masqué pour MLT et le vibraphone indique HOLD en frappe étouffée. REROLL varie la frappe sur le pad existant. Quatre préécoutes ont été ajoutées pour le marimba basse, le ragtime, le gyil et le timbila.

Ces changements ont fait l’objet d’une relecture statique uniquement. Les scénarios ci-dessous restent à vérifier sur appareil.

## État initial

Revue statique de main au commit `7ca6f73`. Les références indiquent les fichiers et lignes de cette révision. Aucun test, build ou contrôle à l’écoute effectué. Les constats portent sur les chemins de code. Leur incidence sonore reste à mesurer.

## Périmètre

Le sélecteur expose 35 styles, cinq par famille, et ANY. Les sept familles sont le marimba, le xylophone, le balafon, le célesta, la kalimba/mbira, la boîte à musique et le vibraphone. Le générateur distribue 16 notes ascendantes dans la gamme. La plage disponible peut décaler la première note par rapport à la tonique.

Sources — MalletBarModels.kt:46–103, AsciiPickerModals.kt:197–198 et 524–549, MalletBarSynth.kt:475–483.

Les contrôles et la synthèse sont partagés. Le point 3 décrit spécifiquement le lecteur natif Android. Aucun résultat de lecture Android n’est extrapolé au périphérique audio Windows.

## À traiter en premier

### 1. Une édition isolée peut changer la vélocité

La génération du kit tire les vélocités en séquence avec la graine du kit. Plusieurs éditions individuelles, dont les potentiomètres et les réglages de frappe, recalculent un kit d’un seul pad avec la graine `(padIdx + 1) * 7919`. La recette peut donc recevoir une autre vélocité au premier ajustement. En mode non uniforme, le tirage mélodique peut aller de 96 à 124 ou de 76 à 104 en mode WARM. La vélocité intervient dans la dureté de frappe. Une comparaison avant/après un réglage de résonateur peut donc être faussée.

Conserver la vélocité de la recette pour les éditions ordinaires. Réserver le nouveau tirage à une régénération ou à une demande explicite de changement de dynamique. Vérifier que modifier puis restaurer un seul réglage retrouve la recette initiale.

Sources — ViewModelKitRolling.kt:804–829, ViewModelPadEditing.kt:414–427 et 883–898, KitShaper.kt:307–326 et 645–652, MalletBarSynth.kt:494–504.

### 2. La note du pad et du WAV peut rester ancienne après PITCH

Le réglage normalisé modifie `fundamentalHz` sans renommer le pad. L’édition classique actualise le jeton de note. Comme l’export WAV utilise le nom du pad, un marimba passé de C4 à C5 peut rester étiqueté `MRB C4 R`. Le risque concerne aussi les commandes MIDI empruntant le chemin normalisé.

Centraliser la mise à jour de la note après changement de fréquence. Préserver les noms personnalisés et les suffixes de jeu D/R. Comparer les noms issus du potentiomètre, du MIDI et de l’édition classique après franchissement d’un demi-ton.

Sources — SynthKnobProfile.kt:1230–1254, ViewModelPadEditing.kt:251–255 et 397–462, PadTweakEngine.kt:593–604, PadWavNames.kt:13–24, MalletBarSynth.kt:452–459.

### 3. Android peut remplacer le début du son après application du contour

ATTACK, BODY et TAIL modifient le rendu complet. Sur les pads mono compatibles, le lecteur prépare aussi six attaques, trois vélocités avec deux alternances. Le rendu de ces attaques applique la couleur générale et ajuste le niveau RMS par rapport au PCM traité. Cet ajustement global ne reproduit pas l’évolution temporelle du contour.

À 48 kHz, sur un pad assez long, le lecteur natif peut substituer 64 ms d’attaque avec un fondu final de 16 ms. Les 48 premières millisecondes peuvent donc provenir entièrement de la variante. Cette zone englobe la transition ATTACK/BODY et le début de TAIL. Le chargement asynchrone peut aussi faire varier le résultat entre le premier déclenchement et les suivants.

Appliquer le même contour temporel à la référence et aux variantes, à la fréquence effective, sans doubler le gain. Conserver les différences musicales de vélocité et d’alternance. Comparer ultérieurement le début du WAV et la lecture à vélocité fixe avec ATTACK à −12, 0 et +6 dB, avant et après préparation des couches.

Sources — PerformanceDialog.kt:142–160, KitShaper.kt:809–840 et 891–905, MalletPreviewSample.kt:22–68, PadPreviewPlayer.kt:353–390 et 420–458, AudioCore.h:213–216 et 445–456.

### 4. Un genre inconnu peut être remplacé silencieusement

Le décodeur de partage accepte MLT sans contrôler le nom de genre. Une valeur inconnue peut se résoudre en ANY à l’import ou reprendre le genre courant dans le coffre. Pour un ancien partage sans pads exacts, la régénération peut alors produire un autre style. Les contrôles d’intégrité du PCM K3 restent distincts. Un nom invalide ne prouve pas une altération de l’audio K3.

Distinguer ANY explicite, champ absent et genre inconnu. Signaler le genre inconnu avant toute régénération. Si les pads exacts sont disponibles, proposer de conserver leur audio en indiquant que le style est inconnu.

Sources — KitShareCodec.kt:146–164, ViewModelVaultAndShare.kt:504–509 et 910–921, MalletBarSynth.kt:158.

## Commandes et affichage

### 5. BUZZ disparaît sur le marimba guatémaltèque

Pour le marimba, la disponibilité dépend du niveau courant supérieur à 0,02. Le cycle 0 / 0,35 / 0,72 revient à zéro et masque alors le bouton et le potentiomètre. À 1 %, le synthétiseur peut encore appliquer le bourdonnement alors que ces commandes sont cachées, car le seuil audio vaut 0,005.

Enregistrer la capacité de l’instrument indépendamment du niveau. Vérifier le retour de zéro à une valeur positive sur les pads compatibles, y compris après sauvegarde.

Sources — MalletBarModels.kt:171–174, MalletBarSynth.kt:290–292, 325 et 722, ViewModelPadEditing.kt:681–693, AsciiPadTweakBar.kt:533–539, SynthKnobProfile.kt:614–619.

### 6. Deux durées pour le même réglage DECAY

Pour le marimba, le xylophone et le balafon, le potentiomètre affiche la constante de décroissance brute et le résumé affiche le T60 nominal. Une constante de 300 ms correspond à environ 2 072 ms au T60, par multiplication par ln(1000). Le T60 nominal ne mesure pas la durée réelle du son, notamment en frappe étouffée.

Afficher le T60 nominal dans les deux vues, avec une conversion inverse lors de la saisie. Préserver les valeurs stockées et la correspondance MIDI existante. Distinguer visuellement la frappe étouffée.

Sources — SynthKnobProfile.kt:596–604, 879–884 et 1232–1234, PadDisplayFormatters.kt:212–225 et 365–367, MalletBarModels.kt:175–177 et 209–212, MalletBarSynthTest.kt:151–159.

### 7. KIT BALANCE est proposé sans traitement MLT correspondant

Le dialogue mémorise le commutateur. Le traitement associé cible les grosses caisses, toms, caisses claires, charleys et cymbales. Les patchs MLT ne reçoivent aucune de ces catégories. Le gain de référence est un traitement indépendant.

Masquer uniquement KIT BALANCE pour MLT tant qu’aucune correction dédiée n’existe. Garder ATTACK, BODY et TAIL accessibles.

Sources — PerformanceDialog.kt:142–160, VoiceRefinement.kt:19, KitShaper.kt:809–820, PadPatchStorage.kt:34 et 94.

### 8. Vibraphone en mode DEAD, moteur affiché mais arrêté

La frappe étouffée force la vitesse effective à zéro alors que l’interface présente la vitesse mémorisée et la profondeur. Afficher « Moteur suspendu » en mode DEAD et signaler que la profondeur est inactive à vitesse nulle. Conserver les réglages pour le retour en frappe normale.

Sources — MalletBarModels.kt:166–170, AsciiPadTweakBar.kt:522–531, SynthKnobProfile.kt:884–885, VibraphoneRenderer.kt:175–179.

## Choix musicaux à arbitrer

### 9. REROLL peut changer la caisse de résonance

Le renouvellement d’un pad prépare les paramètres d’une nouvelle banque avec une nouvelle graine et garde un seul pad. Cela peut modifier la signature de caisse commune, voire remplacer un instrument édité manuellement par celui du style actif. Ce chemin ne signifie pas que les 16 sons sont rendus.

Pour une variation locale, conserver l’instrument et la graine de caisse du pad. Utiliser une nouvelle graine individuelle pour la frappe et les variations propres à la lame. Réserver un renouvellement complet au changement de kit.

Sources — ViewModelPadEditing.kt:922–932, 989–992 et 1010–1024, MalletBarModels.kt:161–162, MalletBarSynth.kt:221–226 et 443–449.

### 10. Douze styles de bois partagent le même groove générique

Parmi les quinze styles de marimba, xylophone et balafon, deux emploient le motif de roulement et un le motif afro dédié. Les douze autres passent par MALLET_MELODY_GROOVE. Cela limite la comparaison des articulations en préécoute, sans impliquer que les timbres sont identiques.

Diversifier en priorité les démonstrations des registres graves, du ragtime et des styles Gyil et Chopi. Conserver une préécoute commune pour comparer les timbres à jeu égal.

Source — AsciiGrooveSequencer.kt:1079–1094.

## Couverture existante et limites

La lecture de MalletBarSynthTest.kt montre des contrôles de sauvegarde, de caisse, de conversion T60 et de paramètres natifs. Malgré son nom évoquant seize genres, le contrôle des styles parcourt tous les genres hors ANY sur les pads 1, 6, 11 et 16. Un autre contrôle balaie les toniques MIDI 36 à 47 en pentatonique. Voir les lignes 24, 87, 151–159, 304–320, 421–435 et 829.

Ces contrôles n’ont pas été exécutés pendant cet audit. Les scénarios proposés ci-dessus sont des critères de vérification pour les prochaines corrections. Le rapport ne conclut ni sur la qualité subjective des 35 styles, ni sur les performances CPU, ni sur la fidélité de la sortie physique du SP-404MKII.
