package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
 var n=0
 for (rate in listOf(48000,96000,192000)) for (drive in listOf(0.0,.85,2.0)) {
  val r=BridgedTResonator(rate); r.set(55.0,.1,drive)
  var peak=0.0
  repeat(rate) { i -> val v=r.process(if(i==0) .5 else 0.0); check(v.isFinite()); peak=max(peak,abs(v)) }
  check(peak in .01..1.0); n++
 }
 for (hz in 0..30000 step 10) { check(FmSpectralGuard.carrier(hz.toDouble(),22000.0,2000.0)==FmSpectralGuard.carrier(-hz.toDouble(),22000.0,2000.0)); n++ }
 for (i in 0..1000) { val p=i/1001.0; for (d in listOf(-.02,0.0,.01,.02)) { check(chipPulse(p,.01,.4,d).isFinite()); n++ } }
 println("PASS $n checks")
}
