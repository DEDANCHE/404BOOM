package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
    for (rate in listOf(96000,192000,384000)) for (i in 1..99) {
        val p=i/100.0
        check(abs(ModalRefinement.poleAtRate(p,rate).pow(rate/96000.0)-p)<1e-12)
    }
    var previous=1.0
    for (hz in 0..40000) {
        val g=ModalRefinement.modeGuard(hz.toDouble())
        check(g in 0.0..1.0 && g<=previous)
        previous=g
    }
    check(ModalRefinement.modeGuard(16000.0)==1.0)
    check(ModalRefinement.modeGuard(18500.0)==0.0)
    check(384000.0/24 < 32768-16)
    println("40301 checks passed")
}
