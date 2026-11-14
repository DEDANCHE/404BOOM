package com.dedanche.sp404companion.baseline
/** The original headroom function is unchanged; reuse it in this debug-only fixture. */
object AudioDecoder {
    fun matchHeadroom(pcm: ShortArray, targetRmsDbfs: Float = -15f): ShortArray =
        com.dedanche.sp404companion.core.audio.AudioDecoder.matchHeadroom(pcm, targetRmsDbfs)
}
