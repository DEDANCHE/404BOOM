package com.dedanche.sp404companion.core.audio
fun main() {
 var n=0
 for(rate in listOf(48000,96000)) {
  var prev=1.0
  for(i in 0..48000) {
   val g=percussionBandGain(i.toDouble()*rate/96000,rate)
   check(g in 0.0..1.0 && g<=prev+1e-12); prev=g; n++
  }
  check(percussionBandGain(rate*.5,rate)==0.0)
 }
 println("$n spectral checks passed")
}
