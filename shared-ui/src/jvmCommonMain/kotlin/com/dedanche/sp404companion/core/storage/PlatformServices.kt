package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AudioPlatformBridge
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqMidiInputBackend
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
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
    val seqStorage: SeqProjectStorage,
    val audioDecoder: AudioDecoderBackend,
    val audioBridge: AudioPlatformBridge,
    val exporter: Sp404UsbBackend,
    val trXsAudioFactory: (PadPreviewPlayer) -> TrXsAudioBackend,
    val rolandUsbMidi: TrXsMidiBackend,
    val midiTrigger: Sp404MidiBackend,
    val powerMonitor: UsbPowerBackend,
    val seqMidiInputFactory: ((SeqAddress, Int, Long) -> Unit) -> SeqMidiInputBackend
)
