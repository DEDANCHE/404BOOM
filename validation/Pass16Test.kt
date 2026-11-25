package com.dedanche.sp404companion.core.audio
fun main() {
    Thread.currentThread().interrupt()
    RenderCancellation.checkpoint(1)
    check(runCatching { RenderCancellation.checkpoint(1024) }.exceptionOrNull() is java.util.concurrent.CancellationException)
    Thread.interrupted()
    OfflineRenderRate.at(96000) {
        val a = FloatRenderCapture.captureNative {
            repeat(100) { FloatRenderCapture.record(0.2) }
            FloatRenderCapture.applyDelayedClack(200)
            FloatRenderCapture.finishNative(300)
        }
        check(a.size == 300 && a[150] == 0f && a[250] > 0f)
    }
    println("PASS cancellation checkpoint and delayed clack gap")
}
