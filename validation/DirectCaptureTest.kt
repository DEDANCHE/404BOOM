package com.dedanche.sp404companion.core.audio
fun main() {
 for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
  val pcm = FloatRenderCapture.direct {
   check(FloatRenderCapture.shadow(100).isEmpty())
   repeat(100) { FloatRenderCapture.record(if(it==50) 1e-7 else 0.0) }
   FloatRenderCapture.finishNative(100)
   ShortArray(0)
  }
  check(pcm.size==100 && pcm[50]==1e-7f)
  check(FloatRenderCapture.direct { FloatRenderCapture.silence(rate/10) }.size==rate/10)
  check(runCatching { FloatRenderCapture.direct { error("cancel") } }.isFailure)
  check(!FloatRenderCapture.nativeOnly() && !FloatRenderCapture.isActive())
  check(FloatRenderCapture.shadow(100).size==100)
 }
 println("PASS direct capture, silence, sub-LSB, cleanup, legacy allocation")
}
