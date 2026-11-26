#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
s=app/src/main/java/com/dedanche/sp404companion/core/audio
t=$(mktemp -d); trap 'rm -rf "$t"' EXIT
python3 - "$s" "$t" <<'PY'
import sys,pathlib
s,t=map(pathlib.Path,sys.argv[1:]); a=(s/'AudioDecoder.kt').read_text(); p=(s/'KitGenerator.kt').read_text();
(t/'AudioDecoder.kt').write_text('package com.dedanche.sp404companion.core.audio\nimport kotlin.math.*\n'+a[a.index('data class DecodedAudio'):a.index('object AudioDecoder')]+ 'object AudioDecoder { private const val TARGET_SAMPLE_RATE=48000\n'+a[a.index('    internal fun resampleLinear('):])
(t/'KitPad.kt').write_text(p[:p.index('enum class KitFlavor')]+ '\n'+ '\n'.join('class '+x for x in ['DrumPatch','Sub808Patch','FmDrumPatch','ModalDrumPatch','ChipDrumPatch','AdditiveDrumPatch','HandPercPatch','Sfx2Patch','MembraneDrumPatch','AfricanPercPatch','AsianPercPatch','MalletBarPatch','PadRenderRecipe'])+'\nobject DrumSynth { const val SAMPLE_RATE=48000 }\n')
PY
kotlinc -language-version 2.0 -Xfriend-paths="${DSP_JAR:-/tmp/car17audit.jar}" -classpath "${DSP_JAR:-/tmp/car17audit.jar}" "$t"/*.kt "$s"/{SampleSlicer,PadFloatAudio,MasterColorProcessor,KitHeadroom,OfflineFloatAdmission}.kt validation/p0slicer/Test.kt -include-runtime -d "$t/test.jar"
java -cp "$t/test.jar:${DSP_JAR:-/tmp/car17audit.jar}" com.dedanche.sp404companion.core.audio.TestKt
