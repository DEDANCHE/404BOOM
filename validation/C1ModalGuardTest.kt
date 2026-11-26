package com.dedanche.sp404companion.core.audio
import kotlin.math.abs
fun main() {
 var n=0
 for (f in 0..20000) for (offset in listOf(3.4,4.9,6.2,7.8)) {
  val a=ModalRefinement.modeGuard(f.toDouble()); val b=ModalRefinement.modeGuard(f+offset)
  val g=ModalRefinement.relativeGuard(a*.3,.3,b)
  check(g in 0.0..1.0 && abs(a*g-b)<1e-12); n++
 }
 println("$n checks passed")
}
