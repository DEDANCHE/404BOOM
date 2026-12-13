package com.dedanche.sp404companion.core.trxs

/**
 * Pure-JVM audio preview contract for TR-6S / TR-8S pads and ROM voices.
 */
interface TrXsAudioBackend {
    fun play(audio: ShortArray, sampleRate: Int = 44100, channels: Int = 1, gain: Float = 1f)
    fun playRomPreview(padId: String, tune: Int = 0, decay: Int = 64, level: Int = 100)
    fun stop()
    fun release()
}
