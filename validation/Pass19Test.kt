package com.dedanche.sp404companion.core.audio
fun main() {
    for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
        val out = FloatRenderCapture.captureNative {
            repeat(16384) { FloatRenderCapture.record(.25) }
            FloatRenderCapture.finishNative(16384)
        }
        check(out.size == 16384 && out[8192] == .25f && out.first() == 0f && out.last() == 0f)
        Thread.currentThread().interrupt()
        check(runCatching { RenderTailPolicy.length(rate,rate) { .1 } }.exceptionOrNull() is java.util.concurrent.CancellationException)
        Thread.interrupted()
    }
    println("Pass19: exact-capacity capture and tail cancellation passed")
}
