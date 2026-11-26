#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
a=app/src/main/java/com/dedanche/sp404companion/core/audio
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
mapfile -t files < <(find "$a" -name '*.kt' ! -name AudioDecoder.kt ! -name PadPreviewPlayer.kt ! -name NativeAudio.kt ! -name SampleSlicer.kt)
kotlinc -J-Xmx1800m -language-version 2.0 "${files[@]}" app/src/main/java/com/dedanche/sp404companion/core/usb/ExportRateConverter.kt validation/carfinal17/VelocityAudit.kt -include-runtime -d "$work/audit.jar"
java -Xmx1200m -jar "$work/audit.jar" "$@"
