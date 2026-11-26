package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun main() {
    val m = ExportDspMastering
    fun rejects(block: () -> Unit) { check(runCatching(block).exceptionOrNull() is IllegalArgumentException) }
    rejects { m.limitTruePeakFloat(floatArrayOf(1f),2) }
    rejects { m.limitTruePeakFloat(floatArrayOf(1f),0) }
    rejects { m.limitTruePeakFloat(floatArrayOf(1f),1,0) }
    rejects { m.limitTruePeakFloat(floatArrayOf(1f), ceilingDb=Double.NaN) }
    rejects { m.ditherFloatTo16Bit(floatArrayOf(1f),2) }
    check(m.limitTruePeakFloat(floatArrayOf(Float.NaN,Float.POSITIVE_INFINITY)).all { it==0f })
    check(m.ditherFloatTo16Bit(FloatArray(1024)).all { it==0.toShort() })
    check(m.ditherFloatTo24BitInt(FloatArray(1024)).all { it==0 })
    for(rate in listOf(48000,96000)) {
        val x=FloatArray(rate*2) { i -> if(i%2==0) (1.2*sin(2*PI*17000*(i/2)/rate)).toFloat() else 0f }
        repeat(2) { m.limitTruePeakFloat(x,2,rate) }
        val start=System.nanoTime()
        val y=OfflineFloatAdmission.run { m.limitTruePeakFloat(x,2,rate) }
        val elapsed=(System.nanoTime()-start)/1e6
        check(y.indices.filter { it%2==1 }.all { y[it]==0f })
        fun s(n:Int)=if(n in 0 until rate) y[2*n].toDouble() else 0.0
        val peak=(0 until rate).maxOf { f -> m.estimateSegmentTruePeak4x(s(f-1),s(f),s(f+1),s(f+2)) }
        check(peak<=10.0.pow(-1.0/20)+1e-7)
        check(m.ditherFloatTo16Bit(y,2).contentEquals(m.ditherFloatTo16Bit(y,2)))
        println("rate=$rate stereo 1s limiter_ms=$elapsed peak=$peak")
    }
    println("PASS: invalid inputs, silence, nonfinite, stereo isolation, peak and deterministic dither")
}
