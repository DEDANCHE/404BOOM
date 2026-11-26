#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
A=app/src/main/java/com/dedanche/sp404companion/core/audio
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
kotlinc "$A/OfflineFloatAdmission.kt" "$A/OfflineRenderRate.kt" "$A/../usb/ExportRateConverter.kt" validation/p0/RateConverterTest.kt -include-runtime -d "$TMP/rate.jar"
java -jar "$TMP/rate.jar"
