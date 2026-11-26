package com.dedanche.sp404companion.core.audio
fun main() {
    val pcm = shortArrayOf(0, 1)
    val input = floatArrayOf(0.000001f, 0.00004f)
    val pad = PadFloatAudio.bind(pcm, input)
    input[0] = 1f
    check(pad.resolve(pcm)!![0] == 0.000001f)
    pad.resolve(pcm)!![0] = 1f
    check(pad.resolve(pcm)!![0] == 0.000001f)
    check(pad.resolve(pcm.copyOf()) == null)
    val otherPcm = pcm.copyOf()
    val other = PadFloatAudio.bind(otherPcm, pad.resolve(pcm)!!)
    check(PadFloatAudio.same(pad, pcm, other, otherPcm))
    check(pad.contentHash(pcm) == other.contentHash(otherPcm))
    pcm[0] = 2
    check(!PadFloatAudio.same(pad, pcm, other, otherPcm))
    check(pad.resolve(pcm) == null)
    check(runCatching { PadFloatAudio.bind(pcm, floatArrayOf(Float.NaN, 0f)) }.isFailure)
    check(runCatching { PadFloatAudio.bind(pcm, floatArrayOf(0f)) }.isFailure)
    pcm[0] = 0
    check(pad.resolve(pcm) == null)
    println("10 checks passed")
}
