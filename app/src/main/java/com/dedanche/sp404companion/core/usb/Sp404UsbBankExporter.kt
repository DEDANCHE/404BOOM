package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class UsbExportTarget(val label: String) {
    DIRECT_BANK("DIRECT BANK SMP"),
    SD_IMPORT_DIR("USB SD /IMPORT"),
    LOCAL_SD_ZIP("LOCAL SD / ZIP")
}

class Sp404UsbBankExporter(context: Context) {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager
    private val txCounter = AtomicInteger(1)

    fun findSp404Device(): UsbDevice? =
        usbManager.deviceList.values.firstOrNull { device ->
            device.vendorId == Sp404UsbProtocol.VENDOR_ID &&
                device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                }
        }

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    private suspend fun withSp404Session(
        device: UsbDevice,
        block: suspend (
            conn: UsbDeviceConnection,
            epOut: UsbEndpoint,
            epIn: UsbEndpoint,
            framer: SerialStreamFramer
        ) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val dataInterface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA }
            ?: return@withContext Result.failure(IllegalStateException("USB CDC interface not found"))

        var epOut: UsbEndpoint? = null
        var epIn: UsbEndpoint? = null
        for (i in 0 until dataInterface.endpointCount) {
            val ep = dataInterface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_OUT) epOut = ep
                if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep
            }
        }
        if (epOut == null || epIn == null) {
            return@withContext Result.failure(IllegalStateException("USB Bulk endpoints missing"))
        }

        val conn = usbManager.openDevice(device)
            ?: return@withContext Result.failure(IllegalStateException("Failed to open USB device"))

        val controlIf = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_COMM }

        val framer = SerialStreamFramer()

        try {
            controlIf?.let { conn.claimInterface(it, true) }
            conn.claimInterface(dataInterface, true)

            val commInterfaceId = controlIf?.id ?: 0
            val lineCoding = byteArrayOf(0x00, 0x10, 0x0E, 0x00, 0x00, 0x00, 0x08) // 921600 8N1
            conn.controlTransfer(0x21, 0x20, 0, commInterfaceId, lineCoding, lineCoding.size, 500)
            conn.controlTransfer(0x21, 0x22, 0x03, commInterfaceId, null, 0, 500) // DTR + RTS
            delay(350)

            drainEndpoint(conn, epIn, framer)
            sendRaw(conn, epOut, Sp404UsbProtocol.STATUS_KEEPALIVE)
            delay(40)
            sendRaw(conn, epOut, Sp404UsbProtocol.INIT_PACKET)
            delay(60)
            drainEndpoint(conn, epIn, framer)

            block(conn, epOut, epIn, framer)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching {
                conn.releaseInterface(dataInterface)
                controlIf?.let { conn.releaseInterface(it) }
                conn.close()
            }
        }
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
        onProgress: (currentPad: Int, totalPads: Int, statusText: String) -> Unit
    ): Result<Unit> {
        require(targetBank in 'A'..'J') { "Invalid bank: $targetBank" }
        require(pads.size == 16) { "Expected 16 pads, got ${pads.size}" }
        require(mode != UsbExportTarget.LOCAL_SD_ZIP) { "Use exportLocalZip for offline ZIP export" }

        return withSp404Session(device) { conn, epOut, epIn, framer ->
            if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                exportToUsbSdImport(conn, epOut, epIn, framer, targetBank, genreTag, pads, onProgress)
            } else {
                exportDirectToFlashBank(
                    conn = conn,
                    epOut = epOut,
                    epIn = epIn,
                    framer = framer,
                    projectNum = projectNum1Based,
                    bankChar = targetBank,
                    pads = pads,
                    busFxMode = busFxMode,
                    is808Kit = is808Kit,
                    suggestedBpm = suggestedBpm,
                    onProgress = onProgress
                )
            }
        }
    }

    suspend fun exportBatchBanks(
        device: UsbDevice,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        onProgress: (currentStep: Int, totalSteps: Int, statusText: String) -> Unit
    ): Result<Unit> {
        require(entries.isNotEmpty()) { "Batch queue is empty" }
        require(mode != UsbExportTarget.LOCAL_SD_ZIP) { "Use exportBatchLocalZip for offline ZIP export" }
        val totalPads = entries.size * 16

        return withSp404Session(device) { conn, epOut, epIn, framer ->
            if (mode == UsbExportTarget.DIRECT_BANK) {
                val targetProj0 = projectNum1Based - 1
                framer.clearQueues()
                sendRaw(conn, epOut, Sp404UsbProtocol.selectProject(targetProj0))
                awaitControlReply(conn, epIn, framer, timeoutMs = 4000) { p ->
                    p.size >= 2 && p[0] == 0x1A.toByte()
                }
                delay(150)
                sendRaw(conn, epOut, Sp404UsbProtocol.projectSettingsRequest(targetProj0))
                val settings7D = awaitControlReply(conn, epIn, framer, timeoutMs = 1500) { p ->
                    p.size >= Sp404UsbProtocol.PROJECT_SETTINGS_LEN &&
                        p[0] == 0x7D.toByte() &&
                        p[1] == targetProj0.toByte()
                }
                if (settings7D != null) {
                    val protectedBanks = entries
                        .map { it.bankChar }
                        .filter { bank -> Sp404UsbProtocol.isBankProtectedIn7D(settings7D, bank - 'A') }
                    if (protectedBanks.isNotEmpty()) {
                        throw IllegalStateException("BANK ${protectedBanks.joinToString(",")} PROTECTED ON SP-404")
                    }
                }
            }

            entries.forEachIndexed { batchIdx, entry ->
                kotlin.coroutines.coroutineContext.ensureActive()
                val baseStep = batchIdx * 16
                if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                    exportToUsbSdImport(
                        conn, epOut, epIn, framer, entry.bankChar,
                        "${entry.engineTag}_${entry.genreLabel}", entry.pads
                    ) { cur, _, text ->
                        onProgress(baseStep + cur, totalPads, "[${batchIdx + 1}/${entries.size}] $text")
                    }
                } else {
                    exportDirectToFlashBank(
                        conn = conn,
                        epOut = epOut,
                        epIn = epIn,
                        framer = framer,
                        projectNum = projectNum1Based,
                        bankChar = entry.bankChar,
                        pads = entry.pads,
                        busFxMode = busFxMode,
                        is808Kit = entry.is808Kit,
                        suggestedBpm = entry.suggestedBpm,
                        skipProjectInit = true
                    ) { cur, _, text ->
                        onProgress(baseStep + cur, totalPads, "[${batchIdx + 1}/${entries.size}] $text")
                    }
                }
            }
        }
    }

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT)
    ) {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        ZipOutputStream(outputStream).use { zip ->
            val masterManifest = StringBuilder()
            masterManifest.appendLine("SP-404MKII COMPANION — MULTI-BANK BATCH SESSION (PROJECT %02d)".format(Locale.ROOT, projectNum1Based))
            masterManifest.appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }}")
            masterManifest.appendLine("========================================================================")

            entries.forEach { entry ->
                val cleanGenre = entry.genreLabel.replace(Regex("[^A-Za-z0-9_-]"), "").take(12).ifEmpty { "KIT" }
                val baseFolder = "BANK_${entry.bankChar}_${entry.engineTag}_${cleanGenre}_${entry.seedHex}"
                masterManifest.appendLine("BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel} | #${entry.seedHex} | ${entry.suggestedBpm} BPM -> /$baseFolder/")

                for (fmt in activeFormats) {
                    val folder = if (multiFmt) "$baseFolder/${fmt.folderName}" else baseFolder
                    entry.pads.forEachIndexed { idx, pad ->
                        val safeName = pad.name.lowercase(Locale.ROOT)
                            .replace("#", "_sharp")
                            .replace(Regex("[^a-z0-9_.-]+"), "_")
                            .trim('_')
                            .ifBlank { "pad" }
                        val wavName = "$folder/%02d_%s.wav".format(Locale.ROOT, idx + 1, safeName)
                        zip.putNextEntry(ZipEntry(wavName))
                        zip.write(Sp404UsbProtocol.pcmToWav(pad.pcm, fmt, DrumSynth.SAMPLE_RATE))
                        zip.closeEntry()
                    }
                }
            }

            masterManifest.appendLine()
            masterManifest.appendLine("Copy 16-bit 48kHz BANK_X_* folders to SD card /IMPORT/ and batch-import per bank (SHIFT + PAD 14).")
            zip.putNextEntry(ZipEntry("BATCH_MANIFEST.txt"))
            zip.write(masterManifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }
    }

    fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT)
    ) {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        ZipOutputStream(outputStream).use { zip ->
            for (fmt in activeFormats) {
                val prefixDir = if (multiFmt) "${fmt.folderName}/" else ""
                pads.forEachIndexed { idx, pad ->
                    val safeName = pad.name.lowercase(Locale.ROOT)
                        .replace("#", "_sharp")
                        .replace(Regex("[^a-z0-9_.-]+"), "_")
                        .trim('_')
                        .ifBlank { "pad" }
                    val wavName = "$prefixDir%02d_%s.wav".format(Locale.ROOT, idx + 1, safeName)
                    zip.putNextEntry(ZipEntry(wavName))
                    zip.write(Sp404UsbProtocol.pcmToWav(pad.pcm, fmt, DrumSynth.SAMPLE_RATE))
                    zip.closeEntry()
                }
            }

            val readme = buildString {
                appendLine("SP-404MKII COMPANION 16-PAD KIT [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
                appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }}")
                appendLine("=================================================================")
                pads.forEachIndexed { idx, pad ->
                    val choke = if (pad.muteGroup > 0) " [MUTE GRP ${pad.muteGroup}]" else ""
                    appendLine("PAD %02d : %s%s".format(Locale.ROOT, idx + 1, pad.name, choke))
                }
                appendLine()
                appendLine("Copy 16-bit 48kHz WAVs to SD card /IMPORT/ and batch import to Bank $bankChar (SHIFT + PAD 14).")
            }
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }
    }

    fun exportUnzippedToTreeUri(
        treeUri: Uri,
        folderName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat>
    ): Int {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

        val kitFolderUri = DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            folderName
        ) ?: throw IllegalStateException("Cannot create folder $folderName")

        var writtenFiles = 0
        for (fmt in activeFormats) {
            val targetDirUri = if (multiFmt) {
                DocumentsContract.createDocument(
                    resolver,
                    kitFolderUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    fmt.folderName
                ) ?: kitFolderUri
            } else {
                kitFolderUri
            }

            pads.forEachIndexed { idx, pad ->
                val safeName = pad.name.lowercase(Locale.ROOT)
                    .replace("#", "_sharp")
                    .replace(Regex("[^a-z0-9_.-]+"), "_")
                    .trim('_')
                    .ifBlank { "pad" }
                val fileName = "%02d_%s.wav".format(Locale.ROOT, idx + 1, safeName)
                val fileUri = DocumentsContract.createDocument(resolver, targetDirUri, "audio/wav", fileName)
                    ?: throw IllegalStateException("Cannot create $fileName")
                resolver.openOutputStream(fileUri)?.use { out ->
                    out.write(Sp404UsbProtocol.pcmToWav(pad.pcm, fmt, DrumSynth.SAMPLE_RATE))
                }
                writtenFiles++
            }
        }

        val readmeUri = DocumentsContract.createDocument(resolver, kitFolderUri, "text/plain", "README.txt")
        if (readmeUri != null) {
            val readme = buildString {
                appendLine("SP-404MKII COMPANION 16-PAD KIT [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
                appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }}")
                pads.forEachIndexed { idx, pad ->
                    appendLine("PAD %02d : %s".format(Locale.ROOT, idx + 1, pad.name))
                }
            }
            resolver.openOutputStream(readmeUri)?.use { it.write(readme.toByteArray(Charsets.UTF_8)) }
        }
        return writtenFiles
    }

    fun exportBatchUnzippedToTreeUri(
        treeUri: Uri,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>
    ): Int {
        var total = 0
        entries.forEach { entry ->
            val cleanGenre = entry.genreLabel.replace(Regex("[^A-Za-z0-9_-]"), "").take(12).ifEmpty { "KIT" }
            val folder = "PRJ%02d_BANK_${entry.bankChar}_${entry.engineTag}_${cleanGenre}_${entry.seedHex}"
                .format(Locale.ROOT, projectNum1Based)
            total += exportUnzippedToTreeUri(
                treeUri = treeUri,
                folderName = folder,
                bankChar = entry.bankChar,
                genreTag = "${entry.engineTag}_${entry.genreLabel}",
                suggestedBpm = entry.suggestedBpm,
                pads = entry.pads,
                formats = formats
            )
        }
        return total
    }

    private suspend fun exportDirectToFlashBank(
        conn: UsbDeviceConnection,
        epOut: UsbEndpoint,
        epIn: UsbEndpoint,
        framer: SerialStreamFramer,
        projectNum: Int,
        bankChar: Char,
        pads: List<KitPad>,
        busFxMode: BusFxRoutingMode,
        is808Kit: Boolean,
        suggestedBpm: Int,
        skipProjectInit: Boolean = false,
        onProgress: (Int, Int, String) -> Unit
    ) {
        val bankIdx = bankChar - 'A'
        val targetProj0 = projectNum - 1

        if (!skipProjectInit) {
            framer.clearQueues()
            sendRaw(conn, epOut, Sp404UsbProtocol.selectProject(targetProj0))
            awaitControlReply(conn, epIn, framer, timeoutMs = 4000) { p ->
                p.size >= 2 && p[0] == 0x1A.toByte()
            }
            delay(150)

            // Pre-check Bank Protect flag via FD -> 7D project settings
            sendRaw(conn, epOut, Sp404UsbProtocol.projectSettingsRequest(targetProj0))
            val settings7D = awaitControlReply(conn, epIn, framer, timeoutMs = 1500) { p ->
                p.size >= Sp404UsbProtocol.PROJECT_SETTINGS_LEN &&
                    p[0] == 0x7D.toByte() &&
                    p[1] == targetProj0.toByte()
            }
            if (settings7D != null && Sp404UsbProtocol.isBankProtectedIn7D(settings7D, bankIdx)) {
                throw IllegalStateException("BANK $bankChar IS PROTECTED ON SP-404")
            }
        }

        for (padOffset in 0 until 16) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val kitPad = pads[padOffset]
            val padId = (bankIdx shl 4) or padOffset
            val padLo = (padId and 0xFF).toByte()
            val padHi = ((padId shr 8) and 0xFF).toByte()
            onProgress(padOffset + 1, 16, "BANK $bankChar:${padOffset + 1}/16 ${kitPad.name}")

            val pcmBE = Sp404UsbProtocol.pcmToBigEndianBytes(kitPad.pcm)
            val rfwvHeader = Sp404UsbProtocol.buildRfwvHeader(pcmBE.size, channels = 1)
            val totalFileSize = rfwvHeader.size + pcmBE.size

            sendRaw(conn, epOut, Sp404UsbProtocol.padBlockRequest(padId))
            val rawBlock1E = awaitControlReply(conn, epIn, framer, timeoutMs = 2000) { p ->
                p.size >= 199 && p[0] == 0x1E.toByte() && p[1] == padLo && p[2] == padHi
            } ?: throw IllegalStateException("Timeout reading pad $bankChar${padOffset + 1} block")

            val samplePath = "/SP404REMOTE///ROLAND/SP-404MKII/PROJECT_%02d/SMPL/BANK%d-%02d.SMP"
                .format(Locale.ROOT, projectNum, bankIdx + 1, padOffset + 1)
            val tmpPath = samplePath.replace(".SMP", ".TMP")

            sendRaw(conn, epOut, Sp404UsbProtocol.importBegin())
            delay(20)

            try {
                sendRaw(conn, epOut, Sp404UsbProtocol.importReleaseSlot(padId))
                awaitControlReply(conn, epIn, framer, 600) { p -> p.isNotEmpty() && p[0] == 0x11.toByte() }

                sendRaw(conn, epOut, Sp404UsbProtocol.stopCommand())
                awaitControlReply(conn, epIn, framer, 600) { p -> p.isNotEmpty() && p[0] == 0x1D.toByte() }

                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileUnlink(txCounter.getAndIncrement(), tmpPath))
                awaitFileStatus(conn, epIn, framer, 400)
                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileUnlink(txCounter.getAndIncrement(), samplePath))
                awaitFileStatus(conn, epIn, framer, 400)

                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileOpenWrite(txCounter.getAndIncrement(), samplePath))
                val (handle, _) = awaitFileStatus(conn, epIn, framer, 2000)
                if (handle <= 0 || handle == 0x7F) {
                    throw IllegalStateException("Cannot open $bankChar${padOffset + 1} (check bank protect)")
                }

                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileSeek(txCounter.getAndIncrement(), handle, 512))
                awaitFileStatus(conn, epIn, framer, 800)

                var offset = 0
                var batchCount = 0
                while (offset < pcmBE.size) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val end = minOf(offset + Sp404UsbProtocol.CHUNK_SIZE, pcmBE.size)
                    batchCount++
                    val isLast = (end == pcmBE.size) || (batchCount >= Sp404UsbProtocol.WRITE_BATCH)
                    val chunk = pcmBE.copyOfRange(offset, end)
                    if (isLast) framer.clearFileStatus()
                    sendRaw(conn, epOut, Sp404UsbProtocol.fileWrite(txCounter.getAndIncrement(), handle, chunk, isLast))
                    if (isLast) {
                        val (written, _) = awaitFileStatus(conn, epIn, framer, 4000)
                        if (written < 0) throw IllegalStateException("Flash write failed on $bankChar${padOffset + 1}")
                        batchCount = 0
                    } else {
                        delay(4)
                    }
                    offset = end
                }

                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileSeek(txCounter.getAndIncrement(), handle, 0))
                awaitFileStatus(conn, epIn, framer, 800)
                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileWrite(txCounter.getAndIncrement(), handle, rfwvHeader, isLastInBatch = true))
                val (hdrWritten, _) = awaitFileStatus(conn, epIn, framer, 2000)
                if (hdrWritten < 0) throw IllegalStateException("Header write failed on $bankChar${padOffset + 1}")

                framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
                awaitFileStatus(conn, epIn, framer, 6000)

                val patchedBlockFrame = Sp404UsbProtocol.patchPadBlockForImport(
                    rawBlock1E = rawBlock1E,
                    fileSize = totalFileSize,
                    padName = kitPad.name,
                    muteGroup = kitPad.muteGroup,
                    busFxAssign = busFxMode.resolveForPad(padOffset, is808Kit = is808Kit)
                )
                sendRaw(conn, epOut, patchedBlockFrame)
                awaitControlReply(conn, epIn, framer, 1500) { p ->
                    p.isNotEmpty() && p[0] == 0x1E.toByte()
                }

                sendRaw(conn, epOut, Sp404UsbProtocol.importCommit(padId))
                val commitReply = awaitControlReply(conn, epIn, framer, 1500) { p ->
                    p.size >= 4 && p[0] == 0x1F.toByte() && p[1] == padLo && p[2] == padHi
                }
                if (commitReply != null && commitReply[3] != 0.toByte()) {
                    throw IllegalStateException("Commit refused (code ${commitReply[3]}) on $bankChar${padOffset + 1}")
                }
            } finally {
                sendRaw(conn, epOut, Sp404UsbProtocol.importEnd())
                delay(25)
            }
        }

        // Auto-set Bank Tempo (0x21 + bankIdx = BPM * 100)
        val tempoParamId = Sp404UsbProtocol.BANK_TEMPO_BASE + bankIdx
        sendRaw(conn, epOut, Sp404UsbProtocol.setBankTempo(bankIdx, suggestedBpm))
        awaitControlReply(conn, epIn, framer, 500) { p -> p.size >= 2 && p[0] == 0x01.toByte() && p[1] == tempoParamId.toByte() }

        // Auto-switch hardware screen to the exported bank (0x00) and Pad 01 (0x01)
        sendRaw(conn, epOut, Sp404UsbProtocol.setGlobalParam(0x00, bankIdx))
        awaitControlReply(conn, epIn, framer, 500) { p -> p.size >= 2 && p[0] == 0x01.toByte() && p[1] == 0x00.toByte() }
        sendRaw(conn, epOut, Sp404UsbProtocol.setGlobalParam(0x01, 0))
        awaitControlReply(conn, epIn, framer, 500) { p -> p.size >= 2 && p[0] == 0x01.toByte() && p[1] == 0x01.toByte() }
    }

    private suspend fun exportToUsbSdImport(
        conn: UsbDeviceConnection,
        epOut: UsbEndpoint,
        epIn: UsbEndpoint,
        framer: SerialStreamFramer,
        bankChar: Char,
        genreTag: String,
        pads: List<KitPad>,
        onProgress: (Int, Int, String) -> Unit
    ) {
        val cleanGenre = genreTag.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        val dirPath = "/IMPORT/KIT_${bankChar}_$cleanGenre"
        framer.clearFileStatus()
        sendRaw(conn, epOut, Sp404UsbProtocol.fileMkdir(txCounter.getAndIncrement(), dirPath))
        awaitFileStatus(conn, epIn, framer, 1000)

        for (i in 0 until 16) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val pad = pads[i]
            onProgress(i + 1, 16, "SD/IMPORT ${i + 1}/16 ${pad.name}")
            val wavBytes = Sp404UsbProtocol.pcmToStandardWav(pad.pcm)
            val safeName = pad.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(16)
            val filePath = "$dirPath/%02d_%s.wav".format(Locale.ROOT, i + 1, safeName)

            framer.clearFileStatus()
            sendRaw(conn, epOut, Sp404UsbProtocol.fileOpenWrite(txCounter.getAndIncrement(), filePath))
            val (handle, _) = awaitFileStatus(conn, epIn, framer, 2000)
            if (handle <= 0 || handle == 0x7F) {
                throw IllegalStateException("Cannot create $filePath on SD card")
            }

            var offset = 0
            var batchCount = 0
            while (offset < wavBytes.size) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val end = minOf(offset + Sp404UsbProtocol.CHUNK_SIZE, wavBytes.size)
                batchCount++
                val isLast = (end == wavBytes.size) || (batchCount >= Sp404UsbProtocol.WRITE_BATCH)
                if (isLast) framer.clearFileStatus()
                sendRaw(conn, epOut, Sp404UsbProtocol.fileWrite(txCounter.getAndIncrement(), handle, wavBytes.copyOfRange(offset, end), isLast))
                if (isLast) {
                    val (written, _) = awaitFileStatus(conn, epIn, framer, 4000)
                    if (written < 0) throw IllegalStateException("SD write failed on $filePath")
                    batchCount = 0
                } else {
                    delay(4)
                }
                offset = end
            }

            framer.clearFileStatus()
            sendRaw(conn, epOut, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
            awaitFileStatus(conn, epIn, framer, 4000)
        }
    }

    private fun sendRaw(conn: UsbDeviceConnection, epOut: UsbEndpoint, data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            val len = minOf(16384, data.size - offset)
            val slice = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
            val sent = conn.bulkTransfer(epOut, slice, slice.size, 2500)
            if (sent <= 0) throw IllegalStateException("USB bulk write failed ($sent)")
            offset += sent
        }
    }

    private fun drainEndpoint(conn: UsbDeviceConnection, epIn: UsbEndpoint, framer: SerialStreamFramer) {
        val buf = ByteArray(4096)
        while (true) {
            val n = conn.bulkTransfer(epIn, buf, buf.size, 20)
            if (n <= 0) break
            framer.push(buf, n)
        }
        framer.clearQueues()
    }

    private suspend fun awaitFileStatus(
        conn: UsbDeviceConnection,
        epIn: UsbEndpoint,
        framer: SerialStreamFramer,
        timeoutMs: Long
    ): Pair<Int, Int> {
        framer.pollFileStatus()?.let { return it }
        val readBuf = ByteArray(4096)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val n = conn.bulkTransfer(epIn, readBuf, readBuf.size, 100)
            if (n > 0) {
                framer.push(readBuf, n)
                framer.pollFileStatus()?.let { return it }
            }
        }
        return -1 to -1
    }

    private suspend fun awaitControlReply(
        conn: UsbDeviceConnection,
        epIn: UsbEndpoint,
        framer: SerialStreamFramer,
        timeoutMs: Long,
        predicate: (ByteArray) -> Boolean
    ): ByteArray? {
        framer.pollControl(predicate)?.let { return it }
        val readBuf = ByteArray(4096)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val n = conn.bulkTransfer(epIn, readBuf, readBuf.size, 100)
            if (n > 0) {
                framer.push(readBuf, n)
                framer.pollControl(predicate)?.let { return it }
            }
        }
        return null
    }

    private class SerialStreamFramer {
        private var raw = ByteArray(4096)
        private var rawLen = 0
        private val controlQueue = ArrayDeque<ByteArray>()
        private val fileStatusQueue = ArrayDeque<Pair<Int, Int>>()

        fun clearQueues() {
            controlQueue.clear()
            fileStatusQueue.clear()
            rawLen = 0
        }

        fun clearFileStatus() {
            fileStatusQueue.clear()
        }

        private fun enqueueControl(payload: ByteArray) {
            if (controlQueue.size >= 256) {
                controlQueue.removeFirst()
            }
            controlQueue.addLast(payload)
        }

        fun push(chunk: ByteArray, length: Int) {
            if (length <= 0) return
            val required = rawLen + length
            if (required > raw.size) {
                val newCap = maxOf(required, raw.size * 2)
                raw = raw.copyOf(newCap)
            }
            System.arraycopy(chunk, 0, raw, rawLen, length)
            rawLen = required
            parseFrames()
        }

        private fun parseFrames() {
            var pos = 0
            while (pos < rawLen) {
                val kind = raw[pos]
                if ((kind != Sp404UsbProtocol.KIND_SHORT && kind != Sp404UsbProtocol.KIND_LONG) ||
                    (pos + 1 < rawLen && raw[pos + 1] != Sp404UsbProtocol.ADDR_DEVICE)
                ) {
                    pos++
                    continue
                }
                if (pos + 4 > rawLen) break
                val channel = raw[pos + 3]

                if (kind == Sp404UsbProtocol.KIND_SHORT) {
                    if (pos + 12 > rawLen) break
                    val payloadLen = (raw[pos + 11].toInt() and 0xFF).coerceAtMost(7)
                    val payload = raw.copyOfRange(pos + 4, pos + 4 + payloadLen)
                    if (channel == Sp404UsbProtocol.CH_CONTROL) {
                        enqueueControl(payload)
                    }
                    pos += 12
                } else {
                    if (pos + 16 > rawLen) break
                    val payloadLen = ByteBuffer.wrap(raw, pos + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (payloadLen < 0 || payloadLen > (1 shl 20)) {
                        pos++
                        continue
                    }
                    if (pos + 16 + payloadLen > rawLen) break
                    val payload = raw.copyOfRange(pos + 16, pos + 16 + payloadLen)
                    if (channel == Sp404UsbProtocol.CH_CONTROL) {
                        enqueueControl(payload)
                    } else if (channel == Sp404UsbProtocol.CH_FILE) {
                        parseSysExStatus(payload)?.let { fileStatusQueue.addLast(it) }
                    }
                    pos += 16 + payloadLen
                }
            }
            if (pos > 0) {
                val remaining = rawLen - pos
                if (remaining > 0) {
                    System.arraycopy(raw, pos, raw, 0, remaining)
                }
                rawLen = remaining
            }
        }

        private fun parseSysExStatus(sysex: ByteArray): Pair<Int, Int>? {
            if (sysex.size >= 15 &&
                sysex[0] == 0xF0.toByte() && sysex[1] == 0x41.toByte() &&
                sysex[2] == 0x7A.toByte() && sysex[3] == 0x7A.toByte() &&
                sysex[sysex.size - 1] == 0xF7.toByte()
            ) {
                val res = Sp404UsbProtocol.decodeSeptetOrNull(sysex, 4) ?: return null
                val extra = Sp404UsbProtocol.decodeSeptetOrNull(sysex, 9) ?: return null
                return res to extra
            }
            return null
        }

        fun pollFileStatus(): Pair<Int, Int>? =
            if (fileStatusQueue.isEmpty()) null else fileStatusQueue.removeFirst()

        fun pollControl(predicate: (ByteArray) -> Boolean): ByteArray? {
            val it = controlQueue.iterator()
            while (it.hasNext()) {
                val msg = it.next()
                if (predicate(msg)) {
                    it.remove()
                    return msg
                }
            }
            return null
        }
    }
}
