package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AudioPlatformBridge
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.seq.PerformanceMidiInputBackend
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend

/**
 * Platform service container injected into [RandomPadGeneratorViewModel] so all business logic
 * and UI state remain 100% pure-JVM and shared between Android and Desktop.
 */
class PlatformServices(
    val paths: PlatformPaths,
    val storage: LocalKitStorage,
    val vaultStorage: PresetVaultStorage,
    val audioDecoder: AudioDecoderBackend,
    val audioBridge: AudioPlatformBridge,
    val exporter: Sp404UsbBackend,
    val trXsAudioFactory: (PadPreviewPlayer) -> TrXsAudioBackend,
    val rolandUsbMidi: TrXsMidiBackend,
    val midiTrigger: Sp404MidiBackend,
    val powerMonitor: UsbPowerBackend,
    val performanceMidiInputFactory: ((Int, Int, Int) -> Unit) -> PerformanceMidiInputBackend
)
