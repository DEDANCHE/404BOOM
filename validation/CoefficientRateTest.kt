package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
 for (rate in listOf(96000,192000,384000)) {
  for (pole in listOf(.38*.38,.85*.85,.90*.90)) {
   val actual = poleAtRenderRate(pole,rate/48000)
   check(abs(actual.pow(rate/48000)-pole)<1e-12)
  }
  for (tap in listOf(137,211,307,439)) {
   check(abs(tap*(rate/96000.0)/rate-tap/96000.0)<1e-12)
  }
  check(rate/(rate/12000)==12000)
  check(rate/(rate/6000)==6000)
 }
 println("CoefficientRateTest OK")
}
