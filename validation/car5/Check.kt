package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
 var count=0
 for(rate in listOf(48000.0,96000.0,192000.0,384000.0)) {
  val g=CollisionGrain(rate,.00055); val events=mutableListOf<Pair<Int,Double>>()
  for(i in 0 until 4000) {
   if(i%17==0 || i%31==0) { val a=if(i%2==0) 1.2 else -.7; g.add(a); events.add(i to a) }
   val expected=events.sumOf{(t,a)->a*exp(-(i-t)/(rate*.00055))}
   check(abs(g.value-expected)<1e-10); count++; g.advance()
  }
 }
 println("$count collision superposition checks passed")
}
