package com.dedanche.sp404companion.core.audio
fun main() {
    check(smoothSpectralTransition(-1.0) == 0.0)
    check(smoothSpectralTransition(2.0) == 1.0)
    check(smoothSpectralTransition(0.5) == 0.5)
    var last = 0.0
    for (i in 0..10000) {
        val v = smoothSpectralTransition(i / 10000.0)
        check(v in last..1.0)
        last = v
    }
    val h = 1e-6
    check(smoothSpectralTransition(h)/h < 1e-5)
    check((1-smoothSpectralTransition(1-h))/h < 1e-5)
    println("PASS: endpoints, midpoint, 10001 monotonic samples, endpoint slopes")
}
