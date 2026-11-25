package com.dedanche.sp404companion.core.audio
fun main() {
 for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
  val result = FloatRenderCapture.capture {
   FloatRenderCapture.record(0.00001)
   check(FloatRenderCapture.magnitude(0, 0) > 0.3)
   check(FloatRenderCapture.magnitude(1, 12) == 12.0)
   FloatRenderCapture.record(Double.MAX_VALUE)
   check(FloatRenderCapture.magnitude(1, 12) == 0.0)
   shortArrayOf(0,0)
  }
  check(result[0] == 0.00001f && result[1] == 0f)
  check(FloatRenderCapture.magnitude(0, Short.MIN_VALUE) == 32768.0)
  try { FloatRenderCapture.capture { error("cancel") } } catch (_: IllegalStateException) {}
  check(!FloatRenderCapture.isActive())
 }
 println("PASS: unquantized magnitude, fallback, finite values, cleanup at both rates")
}
