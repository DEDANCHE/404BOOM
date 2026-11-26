package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
fun main() {
 for (rate in listOf(48000,96000,192000,384000)) {
  val a=ChachaCollisions(rate.toDouble()); val b=ChachaCollisions(rate.toDouble()); val r=Random(42); val s=Random(42)
  repeat(rate*2) { a.step(2000.0){r.nextDouble()}; b.step(2000.0){s.nextDouble()}; check(a.value.isFinite() && a.value==b.value) }
  check(a.count in 3700..4300); println("$rate: ${a.count} collisions; deterministic and finite")
 }
}
