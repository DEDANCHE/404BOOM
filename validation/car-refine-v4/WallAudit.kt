package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
import kotlin.math.*
fun main() {
 for(rate in listOf(48000,96000,192000)) for(seed in listOf(17,91,123)) {
  val g=ChachaCollisions(rate.toDouble()); val r=Random(seed); var wall=0L; var middle=0L
  repeat(rate*4) { i -> val before=g.count; g.step(2200.0){r.nextDouble()}; val n=g.count-before; if(abs(cos(2*PI*7*(i+.5)/rate))>sqrt(.5)) wall+=n else middle+=n; check(g.value.isFinite()) }
  check(wall>middle*1.5); println("$rate,$seed,$wall,$middle,${wall.toDouble()/middle}")
 }
}
