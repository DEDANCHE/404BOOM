package com.dedanche.sp404companion.core.audio
fun main() {
 for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
  val frames = rate / 10
  val offset = rate / 100
  val pcm = FloatRenderCapture.direct {
   repeat(frames) { FloatRenderCapture.record(if (it == frames/2) 0.1 else 0.0) }
   FloatRenderCapture.finishNative(frames)
   check(FloatRenderCapture.capturedFrames() == frames)
   FloatRenderCapture.applyDelayedClack(offset)
   ShortArray(0)
  }
  check(pcm.size == frames + offset)
  check(pcm[frames/2] > 0.05f && pcm[frames/2+offset] > 0.02f)
  check(!FloatRenderCapture.isActive())
 }
 println("PASS composite capture at 48/96 kHz")
}
