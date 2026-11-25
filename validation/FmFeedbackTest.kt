package com.dedanche.sp404companion.core.audio
fun main() {
 for (stride in listOf(1,2,4)) {
  val h=FmFeedbackHistory(2,stride)
  for(i in 0 until 1000) {
   val expected=0.5*((i-stride+1).coerceAtLeast(0)+(i-2*stride+1).coerceAtLeast(0))
   check(h.average(0)==expected)
   check(h.average(1)==0.0)
   h.push(0,(i+1).toDouble())
  }
 }
 check(fmModEnvelope(false,1.0,0.2)==0.2)
 check(kotlin.math.abs(fmModEnvelope(true,1.0,0.2)-0.64)<1e-12)
 println("6002 feedback/envelope checks passed")
}
