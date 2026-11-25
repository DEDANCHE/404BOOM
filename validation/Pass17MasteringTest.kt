package com.dedanche.sp404companion.core.audio
import kotlin.random.Random
fun main() {
    val rng = Random(17)
    for (rate in listOf(48000,96000,192000,384000)) for (ch in 1..2) for (frames in listOf(1,7,192,193,257,10000)) {
        val pcm = FloatArray(frames*ch) { rng.nextFloat()*4-2 }
        check(ExportDspMastering.limitTruePeakFloat(pcm,ch,rate).contentEquals(ReferenceMastering.limitTruePeakFloat(pcm,ch,rate)))
    }
    Thread.currentThread().interrupt()
    check(runCatching { ExportDspMastering.ditherFloatTo24BitInt(FloatArray(2048)) }.exceptionOrNull() is java.util.concurrent.CancellationException)
    Thread.interrupted()
    println("PASS 48 bit-exact limiter comparisons and cancellation")
}
