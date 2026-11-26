package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
 val n=4800
 fun decoded(ch:Int, high:Boolean=true):DecodedAudio { val f=FloatArray(n*ch){i -> (sin(i/ch*0.07)*0.1*(if(i%ch==0) 1.0 else -0.5)).toFloat()}; return DecodedAudio(ShortArray(f.size){(f[it]*32768).roundToInt().toShort()},ch,48000,n,100,floatArrayOf(),if(high) f else null) }
 for(ch in 1..2) for(mode in listOf(ChopMode.EQUAL_8,ChopMode.SINGLE_PAD)) {
 val pads=SampleSlicer.sliceIntoPads(decoded(ch),"test",mode)
 check(pads.size==if(mode==ChopMode.EQUAL_8) 8 else 1)
 for(p in pads){val f=p.resolvedMonoFloat(); check(f.size==p.pcm.size && f.all{it.isFinite()}); check(f.indices.any{abs(f[it]-p.pcm[it]/32768f)>1e-7}); if(ch==2) check(p.resolvedStereoFloat().size==f.size*2) }
 println("PASS $ch $mode")
 }
 check(SampleSlicer.sliceIntoPads(decoded(1,false),"legacy",ChopMode.SINGLE_PAD).size==1); println("PASS legacy")
 check(SampleSlicer.sliceIntoPads(decoded(2),"pitch",ChopMode.SINGLE_PAD,pitchSemitones=12f).single().pcm.size in 2000..2400); println("PASS pitch")
}
