package com.dedanche.sp404companion.core.audio
import kotlin.math.*
object SynthAudioCommon {
    fun polyBlep(t: Double, dt: Double): Double {
        if (dt <= 0.0 || !dt.isFinite()) return 0.0
        return when {
            t < dt -> {
                val x = t / dt
                x + x - x * x - 1.0
            }
            t > 1.0 - dt -> {
                val x = (t - 1.0) / dt
                x * x + x + x + 1.0
            }
            else -> 0.0
        }
    }

fun fastSinRad(x:Double)=sin(x)
fun bandLimitedTriangle(p:Double,d:Double)=error("not tested") as Double
}
