package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.DecodedAudio
import kotlinx.coroutines.flow.StateFlow

/**
 * Pure-JVM contract for decoding user-selected audio files into 48 kHz mono PCM.
 */
interface AudioDecoderBackend {
    suspend fun decode(source: PlatformDocumentSource): Result<DecodedAudio>
}

/**
 * Pure-JVM contract for monitoring USB bus power drain warnings.
 */
interface UsbPowerBackend {
    val isPowerDrainWarningActive: StateFlow<Boolean>
    fun checkConnectedDevices()
    fun dismissWarning()
    fun cleanup()
}
