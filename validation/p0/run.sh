#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
A=app/src/main/java/com/dedanche/sp404companion/core/audio
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
kotlinc "$A/OfflineFloatAdmission.kt" "$A/AudioRenderWorkers.kt" "$A/OfflineRenderRate.kt" "$A/RenderRateMath.kt" validation/Worker808Stub.kt validation/WorkerTest.kt validation/WorkerCancellationTest.kt validation/OfflineFloatAdmissionSmoke.kt validation/CoefficientRateTest.kt validation/p0/AdmissionOrderTest.kt -include-runtime -d "$TMP/tests.jar"
for t in AdmissionOrderTest WorkerTest WorkerCancellationTest OfflineFloatAdmissionSmoke CoefficientRateTest; do
 java -XX:ActiveProcessorCount=4 -cp "$TMP/tests.jar" "com.dedanche.sp404companion.core.audio.${t}Kt"
done
