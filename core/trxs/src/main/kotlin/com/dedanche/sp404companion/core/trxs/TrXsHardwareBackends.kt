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

data class TrXsMidiDevice(
    val id: String,
    val name: String,
    val isRoland: Boolean,
    val platformHandle: Any? = null
)

/**
 * Pure-JVM MIDI SysEx / kit transfer contract for TR-6S / TR-8S hardware.
 */
interface TrXsMidiBackend {
    fun listMidiDevices(): List<TrXsMidiDevice>
    fun interruptedUpload(machine: MachineType, targetSlot: Int): String? = null
    fun savedDeviceId(): Int = 17
    fun saveDeviceId(deviceId: Int) {}
    fun uploadKitToHardware(
        device: TrXsMidiDevice,
        sourceKit: KitData,
        targetSlot: Int,
        restartAfter: String? = null,
        deviceId: Int = savedDeviceId(),
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, String) -> Unit
    )
    fun requestHardwareKit(
        device: TrXsMidiDevice,
        machine: MachineType,
        targetSlot: Int,
        deviceId: Int = savedDeviceId(),
        progressCallback: (Float, String) -> Unit,
        completionCallback: (Boolean, KitData?, String) -> Unit
    )
}
