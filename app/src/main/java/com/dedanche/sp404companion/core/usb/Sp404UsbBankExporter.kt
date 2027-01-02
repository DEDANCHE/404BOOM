package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.PadWavNames
import com.dedanche.sp404companion.core.storage.AndroidUriFolderDestination
import com.dedanche.sp404companion.core.storage.AndroidUriZipDestination
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.PlatformFolderDestination
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.PulledSmpBank
import com.dedanche.sp404companion.core.storage.Sp404UsbBackend
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale

class Sp404UsbBankExporter(context: Context) : Sp404UsbBackend {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val exportPrefs by lazy {
        appContext.getSharedPreferences("sp404_export_prefs", Context.MODE_PRIVATE)
    }
    private val linkOpener by lazy { AndroidSp404LinkOpener(usbManager) }
    private val transfer by lazy {
        Sp404CdcBankTransfer(linkOpener, SharedPrefsReceiptStore(exportPrefs))
    }
    private val localZipExporter by lazy {
        Sp404LocalZipExporter(appContext, exportPrefs, ::reserveExportSequenceStart)
    }
    private val safFolderExporter by lazy {
        Sp404SafFolderExporter(appContext, exportPrefs, ::reserveExportSequenceStart, localZipExporter, transfer::sdFingerprint)
    }

    companion object {
        private val exportSeqLock = Any()

        internal fun sha256Key(value: String): String =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(Locale.ROOT, it) }

        internal fun formatExportWavName(
            engineTag: String,
            pad: KitPad,
            padIndex: Int,
            sequenceNumber: Long
        ): String {
            val padTag = PadWavNames.padNumber(padIndex)
            val seqTag = "%08d".format(Locale.ROOT, sequenceNumber.coerceAtLeast(1L))
            return PadWavNames.fileName(pad, engineTag, "${padTag}_${seqTag}")
        }
    }

    override fun reserveSlicerSequence(count: Int) = reserveExportSequenceStart(count)

    private fun reserveExportSequenceStart(count: Int): Long {
        if (count <= 0) return 1L
        synchronized(exportSeqLock) {
            val previous = exportPrefs.getLong("export_wav_seq", 0L)
            check(previous >= 0L) { "Invalid WAV sequence" }
            val last = Math.addExact(previous, count.toLong())
            check(exportPrefs.edit().putLong("export_wav_seq", last).commit()) {
                "Cannot reserve WAV export numbers"
            }
            return previous + 1L
        }
    }

    fun findSp404Device(): UsbDevice? = linkOpener.findSp404Device()
    fun hasPermission(device: UsbDevice): Boolean = linkOpener.hasPermission(device)

    fun resolveUsbDevice(ref: UsbSamplerDevice): UsbDevice? {
        val mgr = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        return mgr.deviceList[ref.deviceName]?.takeIf {
            it.deviceId == ref.deviceId && it.vendorId == ref.vendorId && it.productId == ref.productId
        }
    }

    override fun findSp404SamplerDevice(): UsbSamplerDevice? =
        findSp404Device()?.let { UsbSamplerDevice(it.deviceName, it.deviceId, it.vendorId, it.productId) }

    override fun hasPermission(device: UsbSamplerDevice): Boolean =
        resolveUsbDevice(device)?.let(::hasPermission) == true

    override suspend fun inspectHardwareBank(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return inspectHardwareBank(usb, projectNum1Based, bankChar)
    }

    override suspend fun exportBatchBanks(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        exportStereo: Boolean,
        batchExportId: String,
        onSdBankVerified: (Char, String) -> Unit,
        onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return exportBatchBanks(usb, projectNum1Based, entries, mode, busFxMode, exportStereo, batchExportId, onSdBankVerified, onProgress)
    }

    override suspend fun exportBank(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        targetBank: Char,
        pads: List<KitPad>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        is808Kit: Boolean,
        suggestedBpm: Int,
        genreTag: String,
        exportStereo: Boolean,
        padsOnly: Boolean,
        onSdBankVerified: (Char, String) -> Unit,
        onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return exportBank(
            usb, projectNum1Based, targetBank, pads, mode, busFxMode, is808Kit,
            suggestedBpm, genreTag, exportStereo, padsOnly, onSdBankVerified, onProgress
        )
    }

    suspend fun exportBank(
        device: UsbDevice,
        projectNum1Based: Int,
        targetBank: Char,
        pads: List<KitPad>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        is808Kit: Boolean,
        suggestedBpm: Int,
        genreTag: String,
        exportStereo: Boolean = false,
        padsOnly: Boolean = false,
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
        onProgress: (currentPad: Int, totalPads: Int, statusText: String) -> Unit
    ): Result<Unit> = transfer.exportBank(
        device = device,
        projectNum1Based = projectNum1Based,
        targetBank = targetBank,
        pads = pads,
        mode = mode,
        busFxMode = busFxMode,
        is808Kit = is808Kit,
        suggestedBpm = suggestedBpm,
        genreTag = genreTag,
        exportStereo = exportStereo,
        padsOnly = padsOnly,
        onSdBankVerified = onSdBankVerified,
        onProgress = onProgress
    )

    suspend fun exportBatchBanks(
        device: UsbDevice,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        exportStereo: Boolean = false,
        batchExportId: String? = null,
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
        onProgress: (currentStep: Int, totalSteps: Int, statusText: String) -> Unit
    ): Result<Unit> = transfer.exportBatchBanks(
        device = device,
        projectNum1Based = projectNum1Based,
        entries = entries,
        mode = mode,
        busFxMode = busFxMode,
        exportStereo = exportStereo,
        batchExportId = batchExportId,
        onSdBankVerified = onSdBankVerified,
        onProgress = onProgress
    )

    suspend fun inspectHardwareBank(
        device: UsbDevice,
        projectNum1Based: Int,
        bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>> =
        transfer.inspectHardwareBank(device, projectNum1Based, bankChar)

    override val unverifiedZipCount get() = localZipExporter.unverifiedZipCount
    override suspend fun dismissUnverifiedZipWarning(): Boolean = localZipExporter.dismissUnverifiedZipWarning()
    override suspend fun recoverLocalZipExports() = localZipExporter.recoverLocalZipExports()
    suspend fun <T> publishLocalZip(destination: Uri, render: (OutputStream) -> T): T =
        localZipExporter.publishLocalZip(destination, render)
    suspend fun discardUnusedZip(destination: Uri): Boolean = localZipExporter.discardUnusedZip(destination)

    override suspend fun <T> publishLocalZip(destination: PlatformZipDestination, render: (OutputStream) -> T): T {
        val androidDest = destination as? AndroidUriZipDestination
            ?: error("Unsupported ZIP destination: ${destination.destinationKey}")
        return localZipExporter.publishLocalZip(androidDest.uri, render)
    }

    override suspend fun discardUnusedZip(destination: PlatformZipDestination): Boolean {
        val androidDest = destination as? AndroidUriZipDestination ?: return false
        return localZipExporter.discardUnusedZip(androidDest.uri)
    }

    override fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean,
        samplerFormats: Set<MultiSamplerFormat>,
    ) = localZipExporter.exportBatchLocalZip(outputStream, projectNum1Based, entries, formats, exportStereo, samplerFormats)

    override fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>,
        engineTag: String,
        exportStereo: Boolean,
        shapingConfig: KitShapingConfig?,
        samplerFormats: Set<MultiSamplerFormat>,
    ) = localZipExporter.exportLocalZip(
        outputStream, bankChar, genreTag, suggestedBpm, pads, formats,
        engineTag, exportStereo, shapingConfig, samplerFormats
    )

    override suspend fun exportUnzippedToFolder(
        folder: PlatformFolderDestination,
        folderName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>,
        engineTag: String,
        exportStereo: Boolean,
        shapingConfig: KitShapingConfig?
    ): Int {
        val androidFolder = folder as? AndroidUriFolderDestination
            ?: error("Unsupported folder destination: ${folder.displayName}")
        return exportUnzippedToTreeUri(
            androidFolder.treeUri, folderName, bankChar, genreTag, suggestedBpm,
            pads, formats, engineTag, exportStereo, shapingConfig
        )
    }

    override suspend fun exportBatchUnzippedToFolder(
        folder: PlatformFolderDestination,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean,
        batchExportId: String?
    ): Int {
        val androidFolder = folder as? AndroidUriFolderDestination
            ?: error("Unsupported folder destination: ${folder.displayName}")
        return exportBatchUnzippedToTreeUri(
            androidFolder.treeUri, projectNum1Based, entries, formats, exportStereo, batchExportId
        )
    }

    override suspend fun pullProjectSmpBankFromFolder(
        folder: PlatformFolderDestination,
        bankChar: Char,
        maxPcmBytes: Int
    ): PulledSmpBank {
        val androidFolder = folder as? AndroidUriFolderDestination
            ?: error("Unsupported folder destination: ${folder.displayName}")
        return pullProjectSmpBankFromTreeUri(androidFolder.treeUri, bankChar, maxPcmBytes)
    }

    suspend fun exportUnzippedToTreeUri(
        treeUri: Uri,
        folderName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>,
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null,
        batchToken: String? = null,
        beforePublish: ((String, Int, Map<String, Long>, Map<String, String>) -> Unit)? = null
    ): Int = safFolderExporter.exportUnzippedToTreeUri(
        treeUri, folderName, bankChar, genreTag, suggestedBpm, pads, formats,
        engineTag, exportStereo, shapingConfig, batchToken, beforePublish
    )

    suspend fun exportBatchUnzippedToTreeUri(
        treeUri: Uri,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean = false,
        batchExportId: String? = null
    ): Int = safFolderExporter.exportBatchUnzippedToTreeUri(
        treeUri, projectNum1Based, entries, formats, exportStereo, batchExportId
    )

    suspend fun pullProjectSmpBankFromTreeUri(treeUri: Uri, bankChar: Char, maxPcmBytes: Int): PulledSmpBank =
        safFolderExporter.pullProjectSmpBankFromTreeUri(treeUri, bankChar, maxPcmBytes)

    internal class SerialStreamFramer : Sp404StreamFramer()
}
