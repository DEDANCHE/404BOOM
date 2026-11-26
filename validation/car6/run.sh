#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
A=app/src/main/java/com/dedanche/sp404companion/core/audio
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
case "$1" in
prc) model=MembraneDrumSynth; renderer=MembraneVoiceRenderer; support=PercussionRenderSupport;;
lat) model=HandPercSynth; renderer=LatVoiceRenderer; support=LatRenderSupport; extra="$A/PercussionRenderSupport.kt";;
esac
sed "/^object $model/,\$d" "$A/$model.kt" > "$T/Model.kt"
{ echo 'package com.dedanche.sp404companion.core.audio'; sed -n '/^enum class DrumVoice/,/^}/p; /^enum class AntiAliasFilter/,/^}/p' "$A/DrumSynth.kt"; } > "$T/Enums.kt"
sed '/^val KitPad\./d' "$A/VoiceRefinement.kt" > "$T/VoiceRefinement.kt"
kotlinc "$T"/*.kt validation/car1/Stub.kt validation/car6/Spectrum.kt "validation/car6/$1.kt" "$A"/{CaribbeanVoicing,CaribbeanHeel,ChachaCollisions,CollisionGrain,SpectralTransition,SynthAudioCommon,FloatRenderCapture,OfflineFloatAdmission,OfflineRenderRate,RenderTailPolicy,RenderRateMath,RenderCancellation}.kt "$A/$renderer.kt" "$A/$support.kt" ${extra:+"$extra"} -include-runtime -d "$T/test.jar"
java -jar "$T/test.jar"
