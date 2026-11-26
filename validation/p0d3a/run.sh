#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/dedanche/sp404companion/core/audio
sed '/^\/\*\*$/!b' "$src/SampleSlicer.kt" | awk '/^object SampleSlicer/{exit} {print}' | sed '/^\/\*\*$/,$!b' > "$tmp/Wav.kt"
# Remove trailing documentation for the slicer.
python3 - "$tmp/Wav.kt" "$src/AudioDecoder.kt" "$tmp/Model.kt" <<'PY'
import sys
from pathlib import Path
p=Path(sys.argv[1]); s=p.read_text(); p.write_text(s[:s.rfind('/**')])
s=Path(sys.argv[2]).read_text(); Path(sys.argv[3]).write_text('package com.dedanche.sp404companion.core.audio\n'+s[s.index('data class DecodedAudio('):s.index('object AudioDecoder')]+'''object DrumSynth { const val SAMPLE_RATE=48000 }
object AudioDecoder { fun resampleLinear(a:ShortArray,c:Int,s:Int,t:Int,k:()->Unit):ShortArray = error("not tested")
fun generatePeaks(a:ShortArray,c:Int,t:Int)=floatArrayOf() }
''')
PY
kotlinc "$tmp/Wav.kt" "$tmp/Model.kt" validation/p0d3a/Test.kt -include-runtime -d "$tmp/test.jar"
java -jar "$tmp/test.jar"
