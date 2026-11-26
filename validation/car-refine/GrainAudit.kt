package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main() {
 for(rate in listOf(48000.0,96000.0,192000.0)) {
  val g=ChachaCollisions(rate); val r=Random(17); var sum=0.0
  repeat(rate.toInt()*2) { g.step(2200.0){r.nextDouble()}; check(g.value.isFinite()); sum+=g.value*g.value }
  check(g.count in 4000L..4800L); println("$rate,${g.count},${sqrt(sum/(rate*2))}")
  repeat(rate.toInt()/10){g.step(0.0){r.nextDouble()}}; check(abs(g.value)<1e-12)
 }
}
