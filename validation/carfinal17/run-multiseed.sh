#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
a=app/src/main/java/com/dedanche/sp404companion/core/audio
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
sed '/^object KitShaper/,$d' "$a/KitShaper.kt" > "$work/KitShaperTypes.kt"
mapfile -t files < <(find "$a" -name '*.kt' ! -name AudioDecoder.kt ! -name PadPreviewPlayer.kt ! -name NativeAudio.kt ! -name KitShaper.kt ! -name SampleSlicer.kt)
kotlinc -J-Xmx1800m -language-version 2.0 "${files[@]}" "$work/KitShaperTypes.kt" validation/carfinal17/MultiSeedAudit.kt -include-runtime -d "$work/audit.jar"
java -Xmx1200m -jar "$work/audit.jar" > validation/carfinal17/render-17c.csv
