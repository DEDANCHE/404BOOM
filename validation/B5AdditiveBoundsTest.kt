package com.dedanche.sp404companion.core.audio
fun main() {
 var n=0
 for (limit in listOf(19700.0,44100.0)) for (base in listOf(20.0,100.0,10000.0,20000.0,45000.0)) for (shift in listOf(-50000.0,-20000.0,0.0,20000.0)) for (sweep in listOf(-24.0,0.0,42.0)) for (disp in listOf(0.0,0.3)) {
  val keep=additivePartialMayEnterBand(base,shift,sweep,disp,limit)
  for(i in 0..100) for (glide in listOf(-0.56,0.56)) for (drift in listOf(0.994,1.006)) {
   val f=base*AdditivePitchRatio.at(sweep*i/100.0+glide)*(1+disp*i/100.0)*drift+shift
   if(kotlin.math.abs(f)>22 && kotlin.math.abs(f)<limit) check(keep)
   n++
  }
 }
 println("PASS: $n sampled frequency bounds")
}
