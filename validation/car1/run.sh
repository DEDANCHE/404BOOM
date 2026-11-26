#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
A=app/src/main/java/com/dedanche/sp404companion/core/audio
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
sed '/^object ModalDrumSynth/,$d' "$A/ModalDrumSynth.kt" >"$T/Model.kt"
echo 'object ModalDrumSynth { const val SAMPLE_RATE = 48000 }' >>"$T/Model.kt"
{ echo 'package com.dedanche.sp404companion.core.audio'; sed -n '/^enum class DrumVoice/,/^}/p; /^enum class AntiAliasFilter/,/^}/p' "$A/DrumSynth.kt"; } >"$T/Enums.kt"
sed '/^val KitPad\./d' "$A/VoiceRefinement.kt" >"$T/VoiceRefinement.kt"
kotlinc "$T"/*.kt validation/car1/{Run,Stub}.kt validation/car6/Spectrum.kt "$A/CaribbeanModalProfiles.kt" "$A"/{ChachaCollisions,CollisionGrain,ModalVoiceRenderer,ModalRenderSupport,ModalRefinement,SynthAudioCommon,FloatRenderCapture,OfflineFloatAdmission,OfflineRenderRate,RenderTailPolicy,RenderRateMath,RenderCancellation}.kt -include-runtime -d "$T/test.jar"
java -jar "$T/test.jar"
