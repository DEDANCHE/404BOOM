# Simmons SDS-V • calibration des quatre kits VA

La référence est la banque [Simmons SDS5](https://drum-machine.app/archive-player.html?q=Simmons+SDS5) de la [Drum Machines Collection](https://archive.org/download/drum-machines-collection). L'archive analysée porte l'empreinte SHA-256 `9F7455A4B8D00A5C363D172868B432A0DF0004D417FBF5CD12BF076BD0F68025`. Les fichiers sources restent hors du dépôt. La provenance matérielle de chaque prise n'est pas certifiée.

Sur 109 WAV, 32 fichiers numérotés sans identification et un doublon PCM sont exclus. Les 76 frappes restantes incluent un Crack isolé et deux charleys à la pédale. Ces trois fichiers sont descriptifs. Aucun équivalent explicite du laser, du clap, de la cowbell ou de la crash ne permet une calibration directe de ces pads.

| Famille | N | Fin à −20 dB (ms) | Énergie au-dessus de 5 kHz (%) |
|---|---:|---:|---:|
| Kick | 16 | 192 | 0,88 |
| Snare | 25 | 190 | 7,42 |
| Tom | 20 | 377 | 2,96 |
| Rimshot | 7 | 20 | 3,26 |
| Charley fermé | 3 | 15 | 77,06 |
| Charley ouvert | 2 | 723 | 79,27 |

## Comparaison des rendus

Le [tableau des 64 pads](sdsv-comparison.csv) compare la révision initiale c1ccef1 et les réglages locaux. Chaque ligne donne les médianes de trois générations avec les graines Kotlin 1, 2 et 3. Les rendus directs de VaRhythmKits.generate utilisent les seize pads à 48 kHz mono, avant traitement du kit. Le ZIP d'écoute utilise la graine 1. Les mesures ne couvrent ni les haut-parleurs ni la chaîne de sortie des applications.

Le script `python tools/audio/measure_sdsv.py chemin.zip` utilise NumPy et SciPy. Il accepte aussi un dossier contenant les rendus PCM 16 bits signés little-endian nommés `SDSV_CLASSIC-0-1.pcm` (style, index à partir de zéro, graine). Le CSV affiche les pads à partir de 1.

Après alignement au seuil de 2 % du pic, la fin correspond au dernier bloc RMS de 5 ms encore à moins de 20 dB du maximum. Les pics spectraux sont relevés entre 0 et 35 ms puis entre 55 et 125 ms. Une dominante spectrale ne désigne pas nécessairement la fondamentale. La part d'aigus utilise les 200 premières millisecondes. Les petits groupes de charleys donnent des repères indicatifs.

Classic conserve deux registres de grosse caisse et quatre toms accordés ensemble. Electro privilégie les frappes brèves. Synthwave prolonge volontairement les résonances. Industrial compense les remontées de queue dues au wavefold. Le réglage DAMP amortit désormais le second oscillateur de la cowbell et sa modulation en anneau. La transition du bruit de snare est progressive entre 85 et 140 ms.
