# Source audit — pass 1
Base: P3-HOST-CLOSURE. Inventory: 111 Kotlin files and 3 C++/header files in app/src/main.
Reviewed in this pass: PcmStorageIo, ExportRateConverter, storage call sites and limits, native host test suite. Not an exhaustive review.
Fixes: bound PCM reads to 8 MiB (existing stereo ZIP limit), reject negative stream budgets, avoid integer overflow in bounded reads, ensure progress on zero-length reads. Existing PCM write behavior unchanged.
Tests: StorageBoundsAudit (7 checks), native AudioCoreTests compiled from source. Logs adjacent.
Remaining: full source review, Android/JNI integration, DSP, UI, concurrency, USB, storage transactions. No Android build; SFX2 excluded from P3 as previously requested.

## Passe 2 — PCM
- Limite écriture PCM16 8 Mio avant allocation, cohérente avec lecture.
- Lecture Float32 bornée même si le fichier grandit après contrôle de taille.
- Longueur stéréo revérifiée après lecture.
- 6 nouveaux contrôles JVM et 7 contrôles précédents réussis. Audit global non terminé; Android non compilé.

## Passe 3 — Transactions PCM
- Résolution du répertoire parent absolu pour les chemins relatifs (évite NPE).
- Synchronisation de l'invalidation du sidecar déplacée dans le bloc de rollback pour tenter la restauration si fsync échoue.
- Lecture stéréo synchronisée sur le même verrou que les écritures PCM.
- 4 nouveaux contrôles et 13 régressions réussis (pass3.log). Injection de panne fsync et concurrence stéréo non testées. Audit JSON statique seulement, org.json indisponible lors des passes précédentes. Audit global non terminé.

## Passe 4 — USB
- STATUS_KEEPALIVE et INIT_PACKET : tableaux indépendants à chaque accès, empêchant la corruption globale des trames par mutation externe.
- fileWrite : rejet des blocs vides ou supérieurs à CHUNK_SIZE (20480), cohérent avec le découpage du transport.
- 8 cas ciblés et 166159 contrôles de régression réussis. Compilation du protocole modifié avec dépendances DSP précompilées. Aucun changement des octets des trames valides. USB physique et Android non testés.

Pass 5: four transport boundary hardenings; static checks only (pass5.log).

### Pass 6
USB resource lifetime, cancellation propagation, read length validation. See pass6.log. Static checks only; no Android compilation or physical USB. Short acknowledgement semantics unchanged.
