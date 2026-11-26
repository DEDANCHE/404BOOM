package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main(){
val t=DoubleArray(32){((if(it<16) 15-it else it-16)/7.5)-1.0}; var n=0
for(rate in listOf(48000,96000,192000,384000)) for(hz in listOf(100.0,350.0,3000.0,10000.0)) {
 val inc=hz/rate; check(abs(bassMorphWave(0.0,inc,1.0))<1e-12); n++
 for(i in 0..1023){val p=i/1024.0; val x=chipTriangle4Bit(p,inc,t); check(x.isFinite() && x>=-1.000000001 && x<=1.000000001); check(abs(x-chipTriangle4Bit(p+1,inc,t))<1e-8); n+=2}
}
println("$n checks passed")
}
