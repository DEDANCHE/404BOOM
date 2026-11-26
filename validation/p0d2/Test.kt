package com.dedanche.sp404companion.core.audio
fun main() {
 val a = KitPad(0,"a",ShortArray(256)).withFloatAudio(FloatArray(256){0.00001f})
 val b = KitPad(1,"b",ShortArray(256))
 val cfg = PadBlendConfig(crossoverHz=0f, transientMs=0f)
 val out = PadBlender.blendPads(a,b,cfg)
 check(out.resolvedMonoFloat().any { it != 0f })
 check(out.pcm.all { it == 0.toShort() })
 val again = PadBlender.blendPads(out,b,cfg)
 check(again.resolvedMonoFloat().any { it != 0f })
 val st = a.copy(stereoPcm=ShortArray(512)).withStereoFloatAudio(FloatArray(512){if(it%2==0) 0.00001f else 0f})
 val stereo = PadBlender.blendPads(st,st,cfg)
 check(stereo.resolvedStereoFloat().size==512)
 check(stereo.resolvedStereoFloat().any{it!=0f})
 check(st.copy(stereoPcm=ShortArray(512)).resolvedStereoFloat().all{it==0f})
 println("6 checks passed")
}
