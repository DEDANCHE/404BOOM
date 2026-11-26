package com.dedanche.sp404companion.core.audio
fun main() {
 var n=0
 for(rate in listOf(48000,96000)) {
  var prev=1.0
  for(i in 0..rate) { val g=percussionBandGain(i.toDouble(),rate); check(g in 0.0..1.0 && g<=prev); prev=g;n++ }
  check(percussionBandGain(19500.0*rate/48000,rate)==1.0)
  check(percussionBandGain(22000.0*rate/48000,rate)==0.0);n+=2
 }
 println("$n checks passed")
}
