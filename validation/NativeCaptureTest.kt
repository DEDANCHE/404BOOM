package com.dedanche.sp404companion.core.audio
fun main() {
 for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
  val result = FloatRenderCapture.captureNative {
   repeat(100) { FloatRenderCapture.record(if (it == 50) 0.000001 else 0.0) }
   FloatRenderCapture.finishNative(100)
  }
  check(result.size == 100 && result[50] == 0.000001f)
  check(runCatching { FloatRenderCapture.captureNative { FloatRenderCapture.record(1.0); FloatRenderCapture.finishNative(2) } }.isFailure)
  check(!FloatRenderCapture.isActive())
 }
 println("PASS native capture, sub-LSB precision, length validation, cleanup")
}
