package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.core.usb.WavBitFormat
import kotlinx.coroutines.flow.StateFlow
import java.io.OutputStream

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

/**
 * Pure-JVM contract for live SP-404MKII MIDI triggering, clock sync, and BUS FX CCs.
 */
interface Sp404MidiBackend {
    fun ensureConnected()
    fun disconnect()
    fun sendCc(channel0Based: Int, ccNumber: Int, value: Int)
    fun setBusFxEnabled(bus: Sp404FxBus, enabled: Boolean)
    fun setBusFxParam(bus: Sp404FxBus, paramIndex1To6: Int, value: Int)
    fun setBankVolume(bankIndex: Int, level0To127: Int)
    fun triggerChromatic(note: Int, velocity: Int = 120)
    fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int = 120, presentationNs: Long = 0L)
    fun startMidiClock(bpm: Int)
    fun updateMidiClockBpm(bpm: Int)
    fun stopMidiClock()
    fun listOutputPorts(): List<String> = emptyList()
    fun selectedOutputPortName(): String? = null
    fun selectOutputPort(portName: String?) {}
    fun close()
}

interface PlatformZipDestination : PlatformDocumentSink {
    val destinationKey: String
}

interface PlatformFolderDestination {
    val displayName: String
}

interface PlatformFolderSource {
    val displayName: String
    suspend fun listAudioFiles(supportedExtensions: Set<String>, maxBytes: Long): Pair<List<PlatformDocumentSource>, Int>
}

data class PulledSmpBank(val pads: List<KitPad>, val rejectedPadNumbers: List<Int>)

/**
 * Pure-JVM contract for SP-404MKII USB bank transfers, local ZIP publication, and folder exports.
 */
interface Sp404UsbBackend {
    val unverifiedZipCount: StateFlow<Int>
    suspend fun recoverLocalZipExports()
    suspend fun dismissUnverifiedZipWarning(): Boolean
    suspend fun <T> publishLocalZip(destination: PlatformZipDestination, render: (OutputStream) -> T): T
    suspend fun discardUnusedZip(destination: PlatformZipDestination): Boolean

    fun findSp404SamplerDevice(): UsbSamplerDevice?
    fun hasPermission(device: UsbSamplerDevice): Boolean

    suspend fun inspectHardwareBank(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>>

    suspend fun exportPatternBin(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        slotIndex: Int,
        patternBytes: ByteArray,
        allowOverwrite: Boolean = false
    ): Result<Unit>

    suspend fun importPatternBin(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        slotIndex: Int,
        maxBytes: Int
    ): Result<ByteArray>

    suspend fun exportBatchBanks(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode = BusFxRoutingMode.AUTO_MIX,
        exportStereo: Boolean = false,
        batchExportId: String = "",
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
        onProgress: (Int, Int, String) -> Unit
    ): Result<Unit>

    suspend fun exportBank(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        targetBank: Char,
        pads: List<KitPad>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode = BusFxRoutingMode.AUTO_MIX,
        is808Kit: Boolean = false,
        suggestedBpm: Int = 120,
        genreTag: String = "SP404KIT",
        exportStereo: Boolean = false,
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
        onProgress: (Int, Int, String) -> Unit
    ): Result<Unit>

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        exportStereo: Boolean = false
    )

    fun reserveSlicerSequence(count: Int): Long = error("No WAV sequence store")

    fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null
    )

    suspend fun exportUnzippedToFolder(
        folder: PlatformFolderDestination,
        folderName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>,
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null
    ): Int

    suspend fun exportBatchUnzippedToFolder(
        folder: PlatformFolderDestination,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean = false,
        batchExportId: String? = null
    ): Int

    suspend fun pullProjectSmpBankFromFolder(
        folder: PlatformFolderDestination,
        bankChar: Char,
        maxPcmBytes: Int
    ): PulledSmpBank
}
