package com.dedanche.sp404companion.core.audio
fun main() {
    Thread.currentThread().interrupt()
    check(runCatching { FloatRenderCapture.captureNative {} }.exceptionOrNull() is java.util.concurrent.CancellationException)
    Thread.interrupted()
    check(!FloatRenderCapture.isActive())
    OfflineRenderRate.at(96000) {
        check(runCatching { FloatRenderCapture.captureNative {
            repeat(1024) { FloatRenderCapture.record(0.1) }
            Thread.currentThread().interrupt()
            FloatRenderCapture.record(0.1)
        } }.exceptionOrNull() is java.util.concurrent.CancellationException)
        Thread.interrupted()
        check(!FloatRenderCapture.isActive())
        val out = FloatRenderCapture.captureNative {
            repeat(40000) { FloatRenderCapture.record(0.1) }
            FloatRenderCapture.finishNative(40000)
        }
        check(out.size == 40000 && out[20000] == 0.1f)
    }
    println("PASS cancellation, cleanup, growth")
}
