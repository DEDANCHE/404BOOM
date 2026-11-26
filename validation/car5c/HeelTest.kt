package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
 var n=0
 for (decay in listOf(.035,.1,.22,.26,1.4)) {
  val duration=(decay*.65).coerceIn(.025,.35)
  for(i in 0..1000) { val p=CaribbeanHeel.pressure(duration*i/1000,decay); check(p in 0.0..1.0); n++ }
  check(abs(CaribbeanHeel.pressure(duration/2,decay)-1)<1e-12); n++
  for(rate in listOf(48000.0,96000.0,192000.0,384000.0)) for(mode in 0..11) {
   val step=CaribbeanHeel.damping(.5,mode,rate); check(step in 0.0..1.0); check(abs(step.pow(rate)-exp(-.5*(8+3*mode)))<1e-10); n+=2
  }
 }
 println("$n checks passed")
}
