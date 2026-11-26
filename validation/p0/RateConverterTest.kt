package com.dedanche.sp404companion.core.audio
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.*
fun main() {
    val dc = FloatArray(4096) { 0.25f }
    for (ch in 1..2) {
        check(ExportRateConverter.doubleRate(dc,ch).all { abs(it-0.25f)<1e-6 })
        check(ExportRateConverter.halfRate(dc,ch).all { abs(it-0.25f)<1e-6 })
    }
    fun rms(f: Double): Double {
        val x=FloatArray(9600) { sin(2*PI*f*it/96000).toFloat() }
        val y=ExportRateConverter.halfRate(x,1).drop(64).dropLast(64)
        return sqrt(y.map { it.toDouble()*it }.average())
    }
    val pass=rms(1000.0); val stop=rms(32000.0)
    check(abs(pass-1/sqrt(2.0))<0.01); check(stop<0.001)
    val stereo=FloatArray(4096) { if(it%2==0) 0.25f else 0f }
    check(ExportRateConverter.halfRate(stereo,2).filterIndexed { i,_ -> i%2==1 }.all { it==0f })
    check(ExportRateConverter.halfRate(FloatArray(0),1).isEmpty())
    println("DC, passband RMS=$pass, stopband RMS=$stop, stereo isolation, empty input: PASS")
}
