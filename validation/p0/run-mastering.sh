#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
A=app/src/main/java/com/dedanche/sp404companion/core/audio
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
kotlinc "$A/OfflineFloatAdmission.kt" "$A/RenderCancellation.kt" "$A/ExportDspMastering.kt" validation/p0/MasteringBoundaryTest.kt -include-runtime -d "$TMP/test.jar"
java -jar "$TMP/test.jar"
