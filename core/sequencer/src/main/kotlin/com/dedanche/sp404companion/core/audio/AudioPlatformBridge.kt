package com.dedanche.sp404companion.core.audio

/**
 * Pure-JVM platform bridge for [PadPreviewPlayer] (audio routing, long-clip streaming, logging).
 */
interface AudioPlatformBridge {
    val isForegroundByDefault: Boolean get() = true
    fun preferredOutputDeviceId(routingMode: PreviewAudioRouting): Int = 0
    fun listOutputDevices(): List<String> = emptyList()
    fun selectedOutputDeviceName(): String? = null
    fun selectOutputDevice(deviceName: String?) {}
    suspend fun playStreaming(
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        routingMode: PreviewAudioRouting
    )
    fun logDebug(tag: String, message: String) {}
    fun logWarn(tag: String, message: String, error: Throwable) {}
}

object NoOpAudioPlatformBridge : AudioPlatformBridge {
    override suspend fun playStreaming(
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        routingMode: PreviewAudioRouting
    ) {
        // No-op when no platform streaming backend is attached.
    }
}
