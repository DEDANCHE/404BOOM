package com.dedanche.sp404companion.core.audio
fun main() {
 for(rate in listOf(48000,96000)) {
 val c=rate*23.0/48; val w=rate*3.0/48
 check(FmSpectralGuard.carrier(c-w,c,w)==1.0)
 check(FmSpectralGuard.carrier(c,c,w)==0.0)
 check(FmSpectralGuard.carrier(c-w/2,c,w)==0.5)
 var prev=1.0
 for(i in 0..10000){val v=FmSpectralGuard.carrier(c-w+w*i/10000,c,w);check(v in 0.0..1.0 && v<=prev+1e-12);prev=v}
 }
 println("FM guard: 20002 monotonicity checks passed")
}
