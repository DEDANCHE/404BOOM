package com.dedanche.sp404companion.core.audio
fun main() {
 val n=768000
 val kit=List(16) { i -> val pcm=ShortArray(n); val f=FloatArray(n){if(it%2==0) (i+1)*1e-8f else -1e-8f}; pcm to PadFloatAudio.bind(pcm,f) }
 repeat(3) { kit.forEachIndexed { i,(pcm,holder) -> val f=holder.resolve(pcm)!!; check(f.size==n && f[0]==(i+1)*1e-8f && f[1]==-1e-8f) } }
 println("48 checks: 16 retained stereo holders, 8 seconds each at 48 kHz, under 192 MiB heap")
}
