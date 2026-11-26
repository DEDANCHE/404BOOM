package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
    var n = 0
    for (rate in listOf(48000,96000,192000,384000)) for (slow in listOf(0.00001,0.001,0.005,0.014,0.1,1.0)) {
        val fast = fmFastDecaySeconds(slow)
        check(fast > 0 && fast < slow); n++
        val a = exp(-1.0/(rate*fast)); val b = exp(-1.0/(rate*slow))
        check(a <= b); n++
        check(abs(fmModEnvelope(true,1.0,1.0)-1.0)<1e-12); n++
    }
    println("$n checks passed")
}
