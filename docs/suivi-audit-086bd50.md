# 404BOOM · Suivi des 17 points de l’audit 086bd50

Les changements ci-dessous ont fait l’objet d’une relecture du code. Aucun test, build, essai matériel ou contrôle d’écoute n’a été lancé pour cette passe.

| Point | Modification | Vérification à prévoir |
|---|---|---|
| 1 | Le Vault et le pack actif passent par un ZIP temporaire. Windows contrôle l’index et les CRC avant publication. Android réutilise le journal de publication et refuse le remplacement d’un document non vide. | Simuler une erreur sur le dernier pad et vérifier que l’ancien fichier reste lisible. |
| 2 | SP404K3 conserve le mode de rendu de chaque pad. Pour une ancienne recette sans ce champ, la seconde tentative reste soumise à l’empreinte PCM. | Échanger un kit mixte entre Android et Windows dans les deux sens. |
| 3 | Les tirages publient la banque complète après le dernier rendu. Une édition de pad ou un changement de verrou invalide le tirage en cours. | Interrompre un tirage à mi-parcours et comparer Vault, partage et reprise. |
| 4 | Le Slicer affiche et transmet le tempo USB limité à 40–200 BPM, indépendamment du groove. | Sur SP-404MKII, vérifier que 30, 96 et 240 donnent 40, 96 et 200 BPM. |
| 5 | Le numéro et les affectations du profil MIDI changent ensemble. Les écritures se suivent dans l’ordre des modifications. | Alterner P1 et P2 pendant les écritures, puis rouvrir les profils. |
| 6 | Réappliquer la grille capture le mix, l’ordre et les inversions dans une même action. | Enchaîner grille, UNDO et REDO après une permutation seule, puis avec effets. |
| 7 | En secours silencieux, Windows demande une réouverture audio après cinq secondes. REFRESH I/O permet de relancer la même sortie. | Démarrer sans sortie puis reconnecter une interface avec AUTO. |
| 8 | Windows planifie les notes MIDI LIVE datées jusqu’à 100 ms dans le futur. Les messages en retard partent immédiatement. | Mesurer le décalage audio/MIDI à plusieurs tailles de tampon. |
| 9 | STOP et les fins de notes partent vers l’ancien port. Les événements différés de cette connexion sont invalidés. | Changer de port en pleine lecture puis fermer après une frappe. |
| 10 | Windows laisse finir une opération Vault avant de quitter et attend les écritures de session, MIDI et TR en arrière-plan. | Fermer juste après une édition, puis simuler une erreur de stockage. |
| 11 | Les exports WAV rapides sont sérialisés. Les collisions de noms ajoutent un suffixe. | Utiliser Ctrl+S deux fois sur le même pad puis fermer immédiatement. |
| 12 | Le rendu vers PADS ou USB estime le poids des pads avant allocation. Le ZIP direct traite une tranche à la fois. | Comparer les WAV en présence de pitch, panoramique, inversion et permutation. Essayer une banque au-delà du quota PADS. |
| 13 | L’import multiple conserve les données flottantes disponibles. Le plafond de 72 Mio couvre les tableaux PCM assemblés. Les décodeurs et tampons temporaires utilisent de la mémoire supplémentaire. | Comparer un WAV 24 bits seul puis en lot à gain identique. |
| 14 | Android consigne les identifiants de sons par modèle TR et emplacement de kit. Le signe « ? » indique une validation incertaine. | Consulter la procédure TR ci-dessous sur du matériel de validation. |
| 15 | Batá, Ghana, Forró, Tombak, Chenda et Bianzhong utilisent chacun un motif AUTO dédié de 16 pas. | Écouter chaque motif, puis sélectionner un groove générique manuellement. |
| 16 | L’import ASI refuse un genre inconnu et accepte la valeur explicite ANY. | Comparer une recette valide, ANY et une valeur inconnue. |
| 17 | Le lancement manuel Android CI propose l’option instrumented sur un émulateur Android 35 x86_64. Elle est désactivée par défaut. | Une fois les essais autorisés, consulter les rapports JNI et streaming. Les essais physiques restent distincts. |

## Reprise TR-6S et TR-8S

Le relevé local identifie le modèle, le numéro du kit, son nom et les couples pad/son. Deux appareils du même modèle peuvent partager le même emplacement dans ce relevé. Vérifier la machine branchée et les sons indiqués avant de confirmer une nouvelle écriture.

À la relance, l’application redemande l’état de lecture et les capacités libres, puis interroge la machine pour chaque nouvelle allocation. Les commandes utilisées ne permettent pas de vérifier le contenu PCM de chaque son déjà écrit. Une relance confirmée réécrit tous les sons du kit et peut créer des doublons. L’application ne supprime aucun son de la machine. Pour une validation matérielle, réserver un kit de travail et sauvegarder le contenu de la machine au préalable.
