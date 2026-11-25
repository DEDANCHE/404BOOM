package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
    for (alpha in listOf(.005,.006,.008,.010,.018,.028,.035,.045,.065,.07,.08,.09,.12,.14,.16,.18,.22,.24,.25,.28,.32)) {
        for (scale in listOf(1,2,4)) {
            val a = smoothingAtRenderRate(alpha,scale)
            check(abs((1-a).pow(scale)-(1-alpha)) < 1e-12)
            for (period in listOf(8,16)) check(96000/period == 96000*scale/(period*scale))
        }
    }
    println("Pass13RateTest OK")
}
