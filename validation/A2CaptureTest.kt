package com.dedanche.sp404companion.core.audio
fun main() {
 for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
  check(runCatching { FloatRenderCapture.captureNative { repeat(16384) { FloatRenderCapture.record(0.1) } } }.isFailure)
  check(FloatRenderCapture.captureNative { FloatRenderCapture.finishNative(0) }.isEmpty())
  check(runCatching { FloatRenderCapture.captureNative { FloatRenderCapture.finishNative(0); FloatRenderCapture.record(1.0) } }.isFailure)
  check(runCatching { FloatRenderCapture.captureNative { FloatRenderCapture.finishNative(0); FloatRenderCapture.finishNative(0) } }.isFailure)
  check(FloatRenderCapture.captureNative { repeat(16384) { FloatRenderCapture.record(0.1) }; FloatRenderCapture.finishNative(16384) }.size == 16384)
  check(!FloatRenderCapture.isActive())
 }
 println("PASS 12 checks across 48/96 kHz")
}
