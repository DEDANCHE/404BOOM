package com.dedanche.sp404companion.core.audio
import kotlin.math.abs
fun main() {
 var n=0
 for(rate in listOf(48000,96000)) {
  var prev=1.0
  for(hz in 0..rate) {
   val g=ModalRefinement.modeGuard(hz.toDouble(),rate)
   check(g in 0.0..1.0 && g<=prev); prev=g; n++
   for(offset in listOf(3.4,4.9,6.2,7.8)) {
    val b=ModalRefinement.modeGuard(hz+offset,rate)
    check(abs(g*ModalRefinement.relativeGuard(g*.3,.3,b)-b)<1e-12); n++
   }
  }
  check(ModalRefinement.modeGuard(16000.0*rate/48000,rate)==1.0)
  check(ModalRefinement.modeGuard(18500.0*rate/48000,rate)==0.0); n+=2
 }
 println("$n checks passed")
}
