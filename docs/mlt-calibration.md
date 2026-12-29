# [MLT] — Calibration des sept familles

## Périmètre

Les 35 styles disposent chacun de réglages de durée, de contact et de résonateur dans `MalletCalibration.kt`. ANY choisit un style avant la calibration. Les réglages s'appliquent aux nouvelles banques du générateur commun Android et Windows. Aucune lecture de fichier de référence pendant la synthèse.

## Rendu MLT version 4

Seuls les patchs MLT version 4 et les partages SP404K3 complets de cette version sont acceptés. Les anciens kits MLT doivent être régénérés. Le vibraphone conserve sa vitesse de moteur indépendamment de l'accord du tube. Les autres moteurs gardent leurs propres règles de partage.

### Articulations et stéréo

Le bouton ART parcourt neuf articulations. SOFT adoucit le contact, HARD accentue la frappe et MUTE amortit partiellement la lame. FLAM espace ses deux frappes de 26 ms. GLISS suit cinq notes du kit, en descendant sur les quatre derniers pads. TREMOLO alterne douze frappes sur 816 ms. Les trois autres choix sont la frappe simple, la frappe bloquée et le roulement court.

Chaque pad mémorise sa position et quatre intervalles de glissando. En stéréo, les seize positions vont de gauche à droite. La largeur augmente entre 80 et 240 Hz selon la fondamentale. La composante latérale filtrée comporte deux réflexions à 4 et 8 ms à vitesse normale. Le rendu mono conserve le signal direct.

### Jeu en direct

Le lecteur natif partagé Android et Windows alterne quatre attaques par pad. Il interpole les deux couches encadrant la vélocité reçue, avec des points de référence MIDI à 15, 43, 71, 99 et 127. En dessous de 15, le timbre reste celui de la couche la plus douce et le volume continue de diminuer. Le numéro de variante est commun aux deux couches pour une frappe donnée.

Les 20 attaques sont préparées en arrière-plan sur 2 048 trames au maximum à 48 kHz, soit environ 43 ms. Le fondu vers la suite de la note dure au maximum 16 ms. Pour 16 pads, les attaques seules représentent au plus 1,25 Mio en PCM 16 bits ou 2,5 Mio dans le mélangeur flottant. Pendant la préparation, la lecture utilise le son de base. L'export WAV rend une frappe déterministe par pad et ne contient pas les 20 attaques de jeu.

La commande [DAMP] étouffe le pad sélectionné sur 115 ms. L'aftertouch MIDI activé dans le profil ajuste la durée entre 8 et 230 ms à partir d'une pression de 16. Les aigus s'éteignent plus vite. Sur le vibraphone, rouvrir la pédale interrompt l'amortissement sans recréer l'énergie déjà dissipée.

### Matériaux par pad

[MAT] parcourt les profils de la famille sélectionnée. Le choix reste dans le patch. Les coefficients sont des choix de modélisation relatifs aux mesures de famille, sans enregistrements séparés pour chaque matériau.

| Famille | Profils |
|---|---|
| Marimba | Palissandre du Honduras, padouk, synthétique |
| Xylophone | Palissandre, Kelon, ébène |
| Balafon | Bois dur, calebasse, membrane |
| Célesta | Acier, feutre ancien |
| Kalimba | Acier, lamelle usée |
| Boîte à musique | Acier trempé, peigne ancien |
| Vibraphone | Aluminium, alliage ancien |

La simulation ajoute les pertes liées à la fréquence et au matériau, une vibration du support et des résonances secondaires des tubes voisins. Les frottements, les petites variations de tension et le retour des mécanismes sont reproductibles à graine identique.

### Synthèse commune

- Les 16 lames partagent une caisse. La graine de chacune fixe des variations de rigidité, densité, position et accord. L'écart ajouté à l'accord est limité à 1,7 cent hors usure.
- Chaque frappe utilise une impulsion normalisée avec un profil de pression propre à la famille et à la dureté. Le retour mécanique de la boîte à musique excite séparément le mécanisme.
- Les fréquences nominales des deux notes adjacentes dans la gamme sont mémorisées à la génération. Leur résonance est simulée dans le son du pad, sans déclencher les pads voisins. Elles restent fixes après une édition individuelle. La frappe étouffée coupe cette contribution.
- Les quatre frappes d'un roulement varient en temps, accent, brillance et position. La graine les rend reproductibles en préécoute et à l'export.
- L'usure supplémentaire concerne les marimbas Lo-Fi, xylophones vintage, balafons cassette, célestas vintage et boîtes Antique et Broken. Elle modifie l'accord, le contact, l'amortissement et le résonateur.
- Les impulsions et les coefficients sont préparés avant la boucle de rendu. Les modes indépendants sont retirés après 2,2 fois leur T60 depuis la dernière excitation et réactivés à la frappe suivante. Le coût net sur ARM64 et x64 n'a pas été mesuré.

## Corpus de 669 notes et frappes isolées

| Source et attribution | Sélection | Nombre |
|---|---|---:|
| [Versilian Community Sample Library, Sam Gossner et contributeurs](https://github.com/sgossner/VCSL/tree/7f9e4b50cf48d03092cbcb8091c77bc67cd81409), CC0 | Marimba 30, xylophone 48, balafon 54, kalimba Kenya/Tanzanie 42, mbira Zimbabwe 48, vibraphone 44 | 266 |
| [Hugo Kant, Balafon](https://hugokant.com/samples/balafon), CC BY 3.0 | 264 coups ouverts et 88 étouffés | 352 |
| [pjcohen, Celesta Notes](https://sample.cloud/packs/freesound-celesta-notes), [original sur Freesound](https://freesound.org/people/pjcohen/sounds/410657/) | Aperçus MP3 de notes isolées, origine acoustique du clavier non confirmée | 39 |
| [folkman, Music Box In the Key of D](https://freesound.org/people/folkman/packs/4540/) | 12 aperçus MP3, identifiants 70177 à 70188 | 12 |

Les 18 fichiers VSCO 2 CE susceptibles de recouper VCSL et les rendus General MIDI ne figurent pas dans les médianes. Aucun enregistrement n'est livré avec le code.

## Méthode

Les [médianes par groupe](mlt-reference-medians.csv) proviennent de signaux mono à 24 kHz. Début au premier dépassement de 5 % du pic absolu. Mesure RMS par blocs de 10 ms. D20 désigne ici le premier passage sous −20 dB du maximum RMS pendant au moins 40 ms, depuis le début détecté. Ce n'est pas une mesure normalisée de réverbération. La position du maximum RMS est fournie à titre indicatif.

Une FFT de 8 192 points avec fenêtre de Hann sur 20 à 170 ms donne le pic dominant au-dessus de 50 Hz. Il peut s'agir d'un partiel. Les tiers grave, médium et aigu sont formés par tri sur ce pic. La colonne HF indique la proportion d'énergie spectrale des 40 premières millisecondes au-dessus du plus élevé des seuils de 2 kHz et du double du pic dominant. La compression MP3 et la pièce de prise de son peuvent influer sur ces valeurs.

Pour refaire les mesures sur des copies locales, ranger les notes par source puis par groupe comme dans le CSV. La commande `python tools/audio/measure_mlt.py dossier_sources` écrit les médianes sur la sortie standard avec NumPy et FFmpeg. Pour VCSL, regrouper les kalimbas Kenya et Tanzanie, séparer les deux mbiras et conserver les différents maillets par instrument. Utiliser uniquement les coups de vibraphone, sans archet.

## Passage des mesures aux sons

Le générateur interpole les durées sur une échelle logarithmique en fonction de la fréquence du pad. Il utilise les extrémités de la courbe au-delà de la plage mesurée. Une exponentielle simple donnerait T60 = 3 × D20. Le modèle atténue progressivement les longues durées, puis applique 55 % de la correction logarithmique avec un multiplicateur de durée limité à 0,60–1,65. La durée interne des bois reste une constante de temps. La proportion HF infléchit la dureté, la coupure et l'amortissement, sans ajout de bruit enregistré.

| Famille | Adaptation retenue |
|---|---|
| Marimba | Courbe commune de 30 frappes, graves prolongés et contact adouci. Durées réduites pour les roulements et le style guatémaltèque par rapport à la référence de concert. |
| Xylophone | Maillet dur pour orchestral et étouffé, moyen pour ragtime et roulements, doux pour vintage. |
| Balafon | Références traditionnelles, douces et dures pour Mande, gyil et timbila. Références Hugo Kant pour cassette et Afro Groove. Compensation de l'étouffement déjà calculé par le moteur. |
| Célesta | Référence commune, marteau différencié et limitation des longues résonances. |
| Kalimba et mbira | D20 médian de 270 ms pour la kalimba. Mbira pondérée à 80 % Nyamaropa et 20 % Mavembe, avec renforcement du bourdonnement. |
| Boîte à musique | Chute plus rapide des dents aiguës, corrections propres à chaque profil mécanique. |
| Vibraphone | Maillet doux pour Jazz et Dark, dur pour Concert, Soul et Motor Off. Vitesse du moteur et pédale préservées. |

Les coefficients de style sont des choix de conception. Les 35 styles ne représentent pas 35 banques enregistrées séparément. En particulier, le gyil, le timbila et la marimba guatémaltèque sont des adaptations de leur famille. Les mesures décrivent les références, pas les sorties du moteur. Aucune compilation, écoute comparative ou mesure de performance du nouveau rendu n'a été effectuée.
