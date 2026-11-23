package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.AudioDecoder
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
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
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val txCounter = AtomicInteger(1)
    private val usbSessionLock = Mutex()
    private data class FlashTarget(val device: String, val project: Int, val bank: Char)
    private data class FlashReceipt(
        val pads: List<KitPad>, val routing: BusFxRoutingMode, val bass: Boolean, val stereo: Boolean,
        val fingerprint: String,
        val attempts: MutableMap<Int, FlashPadAttempt> = mutableMapOf(),
        val confirmed: MutableSet<Int> = mutableSetOf()
    )

    private data class FlashPadAttempt(
        val originalBlock: ByteArray,
        val stagingPath: String,
        var publishStarted: Boolean = false,
        var metadataStarted: Boolean = false
    )

    private fun usbIdentity(device: UsbDevice): String =
        runCatching { device.serialNumber }.getOrNull()?.takeIf { it.isNotBlank() }
            ?.let { "serial:$it" } ?: device.deviceName
    private data class SdStage(val path: String, val files: MutableList<String> = mutableListOf())

    private suspend fun flashReceipt(
        session: UsbSession, device: UsbDevice, project: Int, bank: Char, pads: List<KitPad>,
        routing: BusFxRoutingMode, bass: Boolean, stereo: Boolean
    ): Pair<FlashTarget, FlashReceipt> {
        val target = FlashTarget(usbIdentity(device), project, bank)
        val fingerprint = flashFingerprint(pads, routing, bass, stereo)
        val receipt = FlashReceipt(pads, routing, bass, stereo, fingerprint)
        val saved = exportPrefs.getString(flashReceiptKey(target), null)?.let { JSONObject(it) }
        if (saved != null) {
            val attempts = saved.getJSONArray("pads")
            for (index in 0 until attempts.length()) {
                val record = attempts.getJSONObject(index)
                val offset = record.getInt("offset")
                val block = Base64.decode(record.getString("block"), Base64.NO_WRAP)
                val token = record.getString("token")
                check(offset in pads.indices && block.size == Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN &&
                    token.length == 36 && java.util.UUID.fromString(token).toString() == token)
                check(offset !in receipt.attempts)
                receipt.attempts[offset] = FlashPadAttempt(
                    originalBlock = block,
                    stagingPath = flashStagingPath(flashSamplePath(project, bank, offset), token),
                    publishStarted = record.getBoolean("publish"),
                    metadataStarted = record.getBoolean("metadata")
                )
                if (record.getBoolean("confirmed")) receipt.confirmed.add(offset)
            }
            val sameKit = saved.getString("fingerprint") == fingerprint
            if (!sameKit || receipt.confirmed.isNotEmpty()) {
                // Allow a fresh export once the user has cleared the affected slots on the sampler.
                val samplesStillPresent = receipt.attempts.keys.any {
                    statFileSize(session, flashSamplePath(project, bank, it)) != null
                }
                check(sameKit || !samplesStillPresent) {
                    "Bank $bank has an interrupted export. Resume it with the original kit and routing."
                }
                if (!samplesStillPresent) {
                    for (attempt in receipt.attempts.values) unlinkRemoteFile(session, attempt.stagingPath)
                    clearFlashReceipts(listOf(target))
                    receipt.attempts.clear()
                    receipt.confirmed.clear()
                }
            }
        }
        return target to receipt
    }

    private fun flashReceiptKey(target: FlashTarget) =
        "flash_receipt_v1_${target.device}_${target.project}_${target.bank}"

    private fun flashStagingPath(samplePath: String, token: String) =
        samplePath.removeSuffix(".SMP") + "_$token.PART"

    private fun flashFingerprint(pads: List<KitPad>, routing: BusFxRoutingMode, bass: Boolean, stereo: Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val fields = ByteBuffer.allocate(12)
        digest.update(routing.name.toByteArray(Charsets.US_ASCII))
        digest.update(if (bass) 1.toByte() else 0.toByte())
        digest.update(if (stereo) 1.toByte() else 0.toByte())
        for (pad in pads) {
            digest.update(if (pad.pcm.isEmpty()) 0.toByte() else 1.toByte())
            if (pad.pcm.isEmpty()) continue
            val name = pad.name.filter { it.code in 0x20..0x7E }.take(23).toByteArray(Charsets.US_ASCII)
            val (pcm, channels) = pad.resolvedPcm(stereo)
            fields.clear()
            fields.putInt(name.size).putInt(channels).putInt(pcm.size)
            digest.update(fields.array())
            digest.update(pad.muteGroup.coerceIn(0, 10).toByte())
            digest.update(name)
            digest.update(Sp404UsbProtocol.pcmToBigEndianBytes(pcm))
        }
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    private fun saveFlashReceipt(target: FlashTarget, receipt: FlashReceipt) {
        val attempts = JSONArray()
        for ((offset, pad) in receipt.attempts) {
            attempts.put(JSONObject()
                .put("offset", offset)
                .put("block", Base64.encodeToString(pad.originalBlock, Base64.NO_WRAP))
                .put("token", pad.stagingPath.substringAfterLast('_').removeSuffix(".PART"))
                .put("publish", pad.publishStarted)
                .put("metadata", pad.metadataStarted)
                .put("confirmed", offset in receipt.confirmed))
        }
        val record = JSONObject().put("fingerprint", receipt.fingerprint).put("pads", attempts)
        check(exportPrefs.edit().putString(flashReceiptKey(target), record.toString()).commit()) {
            "Cannot save the USB export receipt"
        }
    }

    private fun clearFlashReceipts(targets: List<FlashTarget>) {
        val edit = exportPrefs.edit()
        for (target in targets) edit.remove(flashReceiptKey(target))
        check(edit.commit()) { "Export completed, but the USB export receipt could not be cleared" }
    }
    private val exportSeqLock = Any()
    private val exportPrefs by lazy {
        appContext.getSharedPreferences("sp404_export_prefs", Context.MODE_PRIVATE)
    }

    companion object {
        internal fun resolvePadEngineTag(pad: KitPad, fallbackTag: String): String {
            if (fallbackTag != "PADS") return fallbackTag
            return when {
                pad.drumPatch != null -> "VA"
                pad.sub808Patch != null -> "808"
                pad.fmPatch != null -> "FM"
                pad.modalPatch != null -> "MDL"
                pad.chipPatch != null -> "CHP"
                pad.additivePatch != null -> "ADD"
                pad.percPatch != null -> "LAT"
                pad.sfxPatch != null -> "SFX"
                pad.sfx2Patch != null -> "SFX"
                pad.membranePatch != null -> "PRC"
                pad.africanPercPatch != null -> "AFR"
                pad.asianPercPatch != null -> "ASI"
                else -> "PADS"
            }
        }

        internal fun formatExportWavName(
            engineTag: String,
            pad: KitPad,
            padIndex: Int,
            sequenceNumber: Long
        ): String {
            val cleanEngine = resolvePadEngineTag(pad, fallbackTag = engineTag)
                .uppercase(Locale.ROOT)
                .replace(Regex("[^A-Z0-9]+"), "")
                .take(24)
                .ifEmpty { "KIT" }
            val safeVoice = pad.name.lowercase(Locale.ROOT)
                .replace("#", "_sharp")
                .replace(Regex("[^a-z0-9_.-]+"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(150)
                .ifBlank { "pad" }
            val padTag = "P%02d".format(Locale.ROOT, padIndex + 1)
            val seqTag = "%08d".format(Locale.ROOT, sequenceNumber.coerceAtLeast(1L))
            return "${safeVoice}_${cleanEngine}_${padTag}_${seqTag}.wav"
        }
    }

    private fun reserveExportSequenceStart(count: Int): Long {
        if (count <= 0) return 1L
        synchronized(exportSeqLock) {
            val start = exportPrefs.getLong("export_wav_seq", 0L) + 1L
            exportPrefs.edit().putLong("export_wav_seq", start + count - 1L).apply()
            return start
        }
    }

    private class UsbSession(
        val conn: UsbDeviceConnection,
        val epOut: UsbEndpoint,
        val epIn: UsbEndpoint,
        val framer: SerialStreamFramer,
        val writeMutex: Mutex = Mutex(),
        var fileRepliesReliable: Boolean = true,
        var echoesFileTransactions: Boolean = false,
        val fileTransactions: MutableSet<Int> = mutableSetOf()
    )

    fun findSp404Device(): UsbDevice? =
        usbManager?.deviceList?.values?.firstOrNull { device ->
            device.vendorId == Sp404UsbProtocol.VENDOR_ID &&
                device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                }
        }

    fun hasPermission(device: UsbDevice): Boolean = usbManager?.hasPermission(device) == true

    private suspend fun withSp404Session(
        device: UsbDevice,
        block: suspend (session: UsbSession) -> Unit
    ): Result<Unit> = usbSessionLock.withLock {
        withContext(Dispatchers.IO) { runUsbSession(device, block) }
    }

    private suspend fun runUsbSession(device: UsbDevice, block: suspend (UsbSession) -> Unit): Result<Unit> {
        val controlIf = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_COMM }
            ?: return Result.failure(IllegalStateException("USB CDC control interface not found"))

        val dataInterface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA }
            ?: return Result.failure(IllegalStateException("USB CDC data interface not found"))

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
            return Result.failure(IllegalStateException("USB Bulk endpoints missing"))
        }

        val conn = usbManager?.openDevice(device)
            ?: return Result.failure(IllegalStateException("Failed to open USB device"))

        val session = UsbSession(conn, epOut, epIn, SerialStreamFramer())
        var controlClaimed = false
        var dataClaimed = false
        var keepaliveJob: Job? = null

        return try {
            controlClaimed = conn.claimInterface(controlIf, true)
            if (!controlClaimed) {
                throw IllegalStateException("Failed to claim USB CDC control interface")
            }
            dataClaimed = conn.claimInterface(dataInterface, true)
            if (!dataClaimed) {
                throw IllegalStateException("Failed to claim USB CDC data interface")
            }

            // 921600 8N1 (validated against SparkyMK2 firmware v5.52 captures)
            val lineCoding = byteArrayOf(0x00, 0x10, 0x0E, 0x00, 0x00, 0x00, 0x08)
            val lcRes = conn.controlTransfer(0x21, 0x20, 0, controlIf.id, lineCoding, lineCoding.size, 500)
            if (lcRes < 0) {
                throw IllegalStateException("CDC SET_LINE_CODING failed ($lcRes)")
            }
            val clsRes = conn.controlTransfer(0x21, 0x22, 0x03, controlIf.id, null, 0, 500) // DTR + RTS
            if (clsRes < 0) {
                throw IllegalStateException("CDC SET_CONTROL_LINE_STATE failed ($clsRes)")
            }
            delay(350)

            drainEndpoint(session)

            // Verify link with STATUS_KEEPALIVE (FE 66 00 -> 7E ...) instead of blind INIT_PACKET
            sendRawLocked(session, Sp404UsbProtocol.STATUS_KEEPALIVE)
            awaitControlReply(session, timeoutMs = 2000L) { p ->
                p.isNotEmpty() && p[0] == Sp404UsbProtocol.REPLY_STATUS
            } ?: throw IllegalStateException("SP-404MKII did not answer CDC status poll")

            coroutineScope {
                keepaliveJob = launch {
                    while (isActive) {
                        delay(Sp404UsbProtocol.KEEPALIVE_INTERVAL_MS)
                        try {
                            sendRawLocked(session, Sp404UsbProtocol.STATUS_KEEPALIVE)
                        } catch (c: CancellationException) {
                            throw c
                        } catch (_: Exception) {
                        }
                    }
                }
                try {
                    block(session)
                    keepaliveJob?.cancelAndJoin()
                    if (dataClaimed && controlClaimed) {
                        runCatching {
                            // Best-effort 9D stop command on clean disconnect (per SparkyMK2)
                            sendRawLocked(session, Sp404UsbProtocol.stopCommand())
                        }
                    }
                } finally {
                    keepaliveJob?.cancel()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            keepaliveJob?.cancel()
            if (dataClaimed) runCatching { conn.releaseInterface(dataInterface) }
            if (controlClaimed) runCatching { conn.releaseInterface(controlIf) }
            runCatching { conn.close() }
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
        exportStereo: Boolean = false,
        onProgress: (currentPad: Int, totalPads: Int, statusText: String) -> Unit
    ): Result<Unit> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(targetBank in 'A'..'J') { "Invalid bank: $targetBank" }
        require(pads.size == 16) { "Expected 16 pads, got ${pads.size}" }
        require(pads.any { it.pcm.isNotEmpty() }) { "No non-empty pads to export" }
        require(mode != UsbExportTarget.LOCAL_SD_ZIP) { "Use exportLocalZip for offline ZIP export" }

        return withSp404Session(device) { session ->
            if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                exportToUsbSdImport(session, usbIdentity(device), targetBank, genreTag, pads, exportStereo, onProgress)
            } else {
                val (target, receipt) = flashReceipt(session, device, projectNum1Based, targetBank, pads, busFxMode, is808Kit, exportStereo)
                exportDirectToFlashBank(
                    target = target,
                    receipt = receipt,
                    session = session,
                    projectNum = projectNum1Based,
                    bankChar = targetBank,
                    pads = pads,
                    busFxMode = busFxMode,
                    is808Kit = is808Kit,
                    suggestedBpm = suggestedBpm,
                    exportStereo = exportStereo,
                    onProgress = onProgress
                )
                clearFlashReceipts(listOf(target))
            }
        }
    }

    suspend fun exportBatchBanks(
        device: UsbDevice,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        mode: UsbExportTarget,
        busFxMode: BusFxRoutingMode,
        exportStereo: Boolean = false,
        onProgress: (currentStep: Int, totalSteps: Int, statusText: String) -> Unit
    ): Result<Unit> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(entries.isNotEmpty()) { "Batch queue is empty" }
        require(entries.all { entry ->
            entry.bankChar in 'A'..'J' && entry.pads.size == 16 && entry.pads.any { it.pcm.isNotEmpty() }
        }) { "Invalid batch entry" }
        require(mode != UsbExportTarget.LOCAL_SD_ZIP) { "Use exportBatchLocalZip for offline ZIP export" }
        require(entries.map { it.bankChar }.toSet().size == entries.size) { "Duplicate destination banks" }
        val totalPads = entries.size * 16

        return withSp404Session(device) { session ->
            val receipts = if (mode == UsbExportTarget.DIRECT_BANK) {
                entries.associate { entry ->
                    entry.bankChar to flashReceipt(session, device, projectNum1Based, entry.bankChar, entry.pads,
                        busFxMode, entry.is808Kit, exportStereo)
                }
            } else emptyMap()
            if (mode == UsbExportTarget.DIRECT_BANK) {
                val targetProj0 = projectNum1Based - 1
                selectProjectAndCheckProtect(
                    session = session,
                    targetProj0 = targetProj0,
                    banksToCheck = entries.map { it.bankChar }.distinct()
                )
                val plannedPads = mutableSetOf<Int>()
                for (entry in entries) {
                    preflightFlashBank(session, projectNum1Based, entry.bankChar, entry.pads, plannedPads,
                        receipts.getValue(entry.bankChar).second)
                }
            }

            entries.forEachIndexed { batchIdx, entry ->
                kotlin.coroutines.coroutineContext.ensureActive()
                val baseStep = batchIdx * 16
                if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                    exportToUsbSdImport(
                        session, usbIdentity(device), entry.bankChar,
                        "${entry.engineTag}_${entry.genreLabel}", entry.pads, exportStereo
                    ) { cur, _, text ->
                        onProgress(baseStep + cur, totalPads, "[${batchIdx + 1}/${entries.size}] $text")
                    }
                } else {
                    val (target, receipt) = receipts.getValue(entry.bankChar)
                    exportDirectToFlashBank(
                        target = target,
                        receipt = receipt,
                        session = session,
                        projectNum = projectNum1Based,
                        bankChar = entry.bankChar,
                        pads = entry.pads,
                        busFxMode = busFxMode,
                        is808Kit = entry.is808Kit,
                        suggestedBpm = entry.suggestedBpm,
                        skipProjectInit = true,
                        exportStereo = exportStereo
                    ) { cur, _, text ->
                        onProgress(baseStep + cur, totalPads, "[${batchIdx + 1}/${entries.size}] $text")
                    }
                }
            }
            if (receipts.isNotEmpty()) clearFlashReceipts(receipts.values.map { it.first })
        }
    }

    private fun encodePadWav(
        pad: KitPad,
        padsInKit: List<KitPad>,
        fmt: WavBitFormat,
        exportStereo: Boolean,
        shapingConfig: KitShapingConfig?,
        floatCache: MutableMap<Int, Pair<FloatArray, Int>>,
        cacheKey: Int
    ): ByteArray {
        if (fmt == WavBitFormat.PCM_16BIT && ((pad.preserveRenderedAudio && pad.renderRecipe == null) || !KitShaper.hasPatch(pad))) {
            val (pcmData, channels) = pad.resolvedPcm(exportStereo)
            return Sp404UsbProtocol.pcmToWav(pcmData, fmt, DrumSynth.SAMPLE_RATE, channels)
        }
        val (floatPcm, channels) = floatCache.getOrPut(cacheKey) {
            KitShaper.resolvePadFloatForExport(pad, padsInKit, shapingConfig, exportStereo)
        }
        return Sp404UsbProtocol.floatPcmToWav(floatPcm, fmt, DrumSynth.SAMPLE_RATE, channels)
    }

    private fun buildKitReadme(
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        activeFormats: List<WavBitFormat>,
        exportStereo: Boolean,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ): String = buildString {
        appendLine("SP-404MKII COMPANION 16-PAD KIT [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
        appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
        appendLine("=================================================================")
        pads.forEachIndexed { idx, pad ->
            val choke = if (pad.pcm.isNotEmpty() && pad.muteGroup > 0) " [MUTE GRP ${pad.muteGroup}]" else ""
            val padLabel = if (pad.pcm.isEmpty()) "[EMPTY]" else pad.name
            appendLine("PAD %02d : %s%s".format(Locale.ROOT, idx + 1, padLabel, choke))
        }
        if (groovePattern != null) {
            appendLine()
            append(AsciiGrooveSequencer.buildGrooveSummaryText(groovePattern, suggestedBpm, swingOverride))
        }
        appendLine()
        appendLine("Copy 16-bit 48kHz WAVs to SD card /IMPORT/ and batch import to Bank $bankChar (SHIFT + PAD 14).")
    }

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        exportStereo: Boolean = false,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ) {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val totalFiles = entries.sumOf { entry -> entry.pads.count { it.pcm.isNotEmpty() } } * activeFormats.size
        var seq = reserveExportSequenceStart(totalFiles)
        ZipOutputStream(outputStream).use { zip ->
            val masterManifest = StringBuilder()
            masterManifest.appendLine("SP-404MKII COMPANION — MULTI-BANK BATCH SESSION (PROJECT %02d)".format(Locale.ROOT, projectNum1Based))
            masterManifest.appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
            masterManifest.appendLine("========================================================================")

            entries.forEach { entry ->
                val cleanGenre = entry.genreLabel.replace(Regex("[^A-Za-z0-9_-]"), "").take(12).ifEmpty { "KIT" }
                val baseFolder = "BANK_${entry.bankChar}_${entry.engineTag}_${cleanGenre}_${entry.seedHex}"
                masterManifest.appendLine("BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel} | #${entry.seedHex} | ${entry.suggestedBpm} BPM -> /$baseFolder/")
                val floatCache = HashMap<Int, Pair<FloatArray, Int>>(16)

                for (fmt in activeFormats) {
                    val folder = if (multiFmt) "$baseFolder/${fmt.folderName}" else baseFolder
                    entry.pads.forEachIndexed { idx, pad ->
                        if (pad.pcm.isEmpty()) return@forEachIndexed
                        val fileName = formatExportWavName(entry.engineTag, pad, idx, seq++)
                        val wavName = "$folder/$fileName"
                        zip.putNextEntry(ZipEntry(wavName))
                        zip.write(
                            encodePadWav(pad, entry.pads, fmt, exportStereo, entry.shapingConfig, floatCache, idx)
                        )
                        zip.closeEntry()
                    }
                }

                val bankGroove = entry.groovePattern ?: groovePattern
                if (bankGroove != null) {
                    zip.putNextEntry(ZipEntry("$baseFolder/GROOVE_PATTERN.mid"))
                    zip.write(AsciiGrooveSequencer.exportPatternToMidi(bankGroove, entry.suggestedBpm, swingOverride.takeIf { entry.groovePattern == null }))
                    zip.closeEntry()
                }
            }

            masterManifest.appendLine()
            masterManifest.appendLine("Copy 16-bit 48kHz BANK_X_* folders to SD card /IMPORT/ and batch-import per bank (SHIFT + PAD 14).")
            zip.putNextEntry(ZipEntry("BATCH_MANIFEST.txt"))
            zip.write(masterManifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ) {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val totalFiles = pads.count { it.pcm.isNotEmpty() } * activeFormats.size
        var seq = reserveExportSequenceStart(totalFiles)
        val floatCache = HashMap<Int, Pair<FloatArray, Int>>(16)
        ZipOutputStream(outputStream).use { zip ->
            for (fmt in activeFormats) {
                val prefixDir = if (multiFmt) "${fmt.folderName}/" else ""
                pads.forEachIndexed { idx, pad ->
                    if (pad.pcm.isEmpty()) return@forEachIndexed
                    val fileName = formatExportWavName(engineTag, pad, idx, seq++)
                    val wavName = "$prefixDir$fileName"
                    zip.putNextEntry(ZipEntry(wavName))
                    zip.write(encodePadWav(pad, pads, fmt, exportStereo, shapingConfig, floatCache, idx))
                    zip.closeEntry()
                }
            }

            val readme = buildKitReadme(
                bankChar = bankChar,
                genreTag = genreTag,
                suggestedBpm = suggestedBpm,
                pads = pads,
                activeFormats = activeFormats,
                exportStereo = exportStereo,
                groovePattern = groovePattern,
                swingOverride = swingOverride
            )
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            if (groovePattern != null) {
                zip.putNextEntry(ZipEntry("GROOVE_PATTERN.mid"))
                zip.write(AsciiGrooveSequencer.exportPatternToMidi(groovePattern, suggestedBpm, swingOverride))
                zip.closeEntry()
            }
        }
    }

    fun exportUnzippedToTreeUri(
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
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
    ): Int {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        var seq = reserveExportSequenceStart(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

        val safeFolderName = folderName.replace(Regex("[/\\\\:*?\"<>|\\x00-\\x1F]"), "_").trim().ifBlank { "404BOOM_KIT" }
        val kitFolderUri = DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            safeFolderName
        ) ?: throw IllegalStateException("Cannot create folder $safeFolderName")

        var writtenFiles = 0
        val floatCache = HashMap<Int, Pair<FloatArray, Int>>(16)
        for (fmt in activeFormats) {
            val targetDirUri = if (multiFmt) {
                DocumentsContract.createDocument(
                    resolver,
                    kitFolderUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    fmt.folderName
                ) ?: throw IllegalStateException("Cannot create format folder ${fmt.folderName}")
            } else {
                kitFolderUri
            }

            pads.forEachIndexed { idx, pad ->
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val fileName = formatExportWavName(engineTag, pad, idx, seq++)
                val fileUri = DocumentsContract.createDocument(resolver, targetDirUri, "audio/wav", fileName)
                    ?: throw IllegalStateException("Cannot create $fileName")
                val wrote = resolver.openOutputStream(fileUri)?.use { out ->
                    out.write(encodePadWav(pad, pads, fmt, exportStereo, shapingConfig, floatCache, idx))
                    true
                } ?: false
                if (!wrote) {
                    throw IllegalStateException("Cannot open output stream for $fileName")
                }
                writtenFiles++
            }
        }

        fun writeCompanionFile(mime: String, name: String, content: ByteArray) {
            val uri = DocumentsContract.createDocument(resolver, kitFolderUri, mime, name)
                ?: throw IllegalStateException("Partial export: saved $writtenFiles WAVs, could not create $name")
            val output = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Partial export: saved $writtenFiles WAVs, could not open $name")
            try {
                output.use { it.write(content) }
            } catch (failure: java.io.IOException) {
                throw IllegalStateException("Partial export: saved $writtenFiles WAVs, could not write $name", failure)
            }
        }

        val readme = buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo,
            groovePattern, swingOverride)
        writeCompanionFile("text/plain", "README.txt", readme.toByteArray(Charsets.UTF_8))
        if (groovePattern != null) {
            writeCompanionFile("audio/midi", "GROOVE_PATTERN.mid",
                AsciiGrooveSequencer.exportPatternToMidi(groovePattern, suggestedBpm, swingOverride))
        }
        return writtenFiles
    }

    fun exportBatchUnzippedToTreeUri(
        treeUri: Uri,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean = false,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null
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
                formats = formats,
                engineTag = entry.engineTag,
                exportStereo = exportStereo,
                shapingConfig = entry.shapingConfig,
                groovePattern = entry.groovePattern ?: groovePattern,
                swingOverride = swingOverride.takeIf { entry.groovePattern == null }
            )
        }
        return total
    }

    /**
     * Reads metadata (pad names, byte sizes, mute groups, bus FX assignments) for all 16 pads
     * of [bankChar] in [projectNum1Based] from a connected SP-404MKII over USB CDC control frames.
     */
    suspend fun inspectHardwareBank(
        device: UsbDevice,
        projectNum1Based: Int,
        bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(bankChar in 'A'..'J') { "Invalid bank: $bankChar" }
        val results = ArrayList<Sp404UsbProtocol.ParsedPadBlockMetadata>(16)
        val res = withSp404Session(device) { session ->
            ensureProjectSelected(session, projectNum1Based - 1)
            val bankIdx = bankChar - 'A'
            for (padOffset in 0 until 16) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val padId = (bankIdx shl 4) or padOffset
                val padLo = (padId and 0xFF).toByte()
                val padHi = ((padId shr 8) and 0xFF).toByte()
                sendRawLocked(session, Sp404UsbProtocol.padBlockRequest(padId))
                val rawBlock = awaitControlReply(session, timeoutMs = 3000L) { p ->
                    p.size >= Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN &&
                        p[0] == Sp404UsbProtocol.REPLY_PAD_BLOCK &&
                        p[1] == padLo && p[2] == padHi
                } ?: throw IllegalStateException("Timeout reading pad $bankChar${padOffset + 1}")
                Sp404UsbProtocol.parsePadBlockMetadata(rawBlock)?.let { results.add(it) }
            }
        }
        return res.map { results }
    }

    /**
     * Pulls an SP-404MKII SD card bank (`BANK1-01.SMP..BANK1-16.SMP` inside `/EXPORT/PROJECT_XX/SMPL`
     * or a selected folder) via Storage Access Framework and decodes `RFWV` audio into 16 [KitPad]s.
     */
    fun pullProjectSmpBankFromTreeUri(treeUri: Uri, bankChar: Char): List<KitPad> {
        require(bankChar in 'A'..'J') { "Invalid bank: $bankChar" }
        val bankNum = (bankChar - 'A') + 1
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val foundFiles = HashMap<Int, Uri>(16)
        var bankDirectory: String? = null
        val padRegex = Regex("^BANK${bankNum}-(\\d{2})\\.SMP$", RegexOption.IGNORE_CASE)

        fun scanDir(dirDocId: String, depth: Int) {
            if (depth > 2) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null, null, null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth == 0 || name.equals("SMPL", ignoreCase = true)) {
                            scanDir(docId, depth + 1)
                        }
                    } else {
                        val match = padRegex.matchEntire(name)
                        if (match != null) {
                            val pad1 = match.groupValues[1].toIntOrNull()
                            if (pad1 != null && pad1 in 1..16) {
                                check(bankDirectory == null || bankDirectory == dirDocId) {
                                    "Bank found in multiple folders. Select one project's SMPL folder."
                                }
                                bankDirectory = dirDocId
                                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                check(foundFiles.putIfAbsent(pad1 - 1, uri) == null) { "Duplicate sample for $bankChar$pad1" }
                            }
                        }
                    }
                }
            }
        }

        scanDir(rootDocId, 0)

        return (0 until 16).map { padIdx ->
            val fileUri = foundFiles[padIdx]
            val parsed = fileUri?.let { uri ->
                resolver.openInputStream(uri)?.use { stream ->
                    PcmStorageIo.readBoundedBytes(stream, 16 * 1024 * 1024)
                }?.let { Sp404UsbProtocol.parseRfwvSmp(it) }
            }
            if (parsed == null) {
                KitPad(padIndex = padIdx, name = "---", pcm = ShortArray(0))
            } else {
                val resampled = if (parsed.sampleRate != DrumSynth.SAMPLE_RATE) {
                    AudioDecoder.resampleLinear(parsed.pcm, parsed.channels, parsed.sampleRate, DrumSynth.SAMPLE_RATE)
                } else {
                    parsed.pcm
                }
                val monoPcm: ShortArray
                val stereoPcm: ShortArray?
                if (parsed.channels == 2) {
                    val frames = resampled.size / 2
                    monoPcm = ShortArray(frames) { f -> ((resampled[f * 2].toInt() + resampled[f * 2 + 1].toInt()) / 2).toShort() }
                    stereoPcm = resampled
                } else {
                    monoPcm = resampled
                    stereoPcm = null
                }
                KitPad(
                    padIndex = padIdx,
                    name = "SP_${bankChar}%02d".format(Locale.ROOT, padIdx + 1),
                    pcm = monoPcm,
                    stereoPcm = stereoPcm
                )
            }
        }
    }

    private suspend fun ensureProjectSelected(session: UsbSession, targetProj0: Int) {
        session.framer.clearQueues()
        val currentProj0 = queryCurrentProject(session)
        if (currentProj0 != targetProj0) {
            var refusalCode: Int? = null
            sendRawLocked(session, Sp404UsbProtocol.selectProject(targetProj0))
            val selectDone = awaitControlReply(session, timeoutMs = 10_000L) { p ->
                if (p.size < 2 || p[0] != Sp404UsbProtocol.REPLY_CHANGED) return@awaitControlReply false
                if (p.size == 2) {
                    val code = p[1].toInt() and 0xFF
                    if (code != 0) {
                        refusalCode = code
                        return@awaitControlReply true
                    }
                    return@awaitControlReply false
                }
                (p[1].toInt() and 0xFF) == targetProj0
            }
            if (refusalCode != null) {
                throw IllegalStateException("Project select refused (status $refusalCode)")
            }
            if (selectDone == null) {
                throw IllegalStateException("Timeout waiting for SP-404MKII to finish loading project ${targetProj0 + 1}")
            }
            val verifiedProj0 = queryCurrentProject(session)
            if (verifiedProj0 != targetProj0) {
                throw IllegalStateException(
                    "Active project mismatch on SP-404MKII (expected ${targetProj0 + 1}, got ${verifiedProj0 + 1})"
                )
            }
        }
    }

    private suspend fun selectProjectAndCheckProtect(
        session: UsbSession,
        targetProj0: Int,
        banksToCheck: List<Char>
    ) {
        ensureProjectSelected(session, targetProj0)

        // Pre-check Bank Protect flag via FD -> 7D project settings
        fun matchesSettings(p: ByteArray) =
            p.size >= Sp404UsbProtocol.PROJECT_SETTINGS_LEN &&
                p[0] == Sp404UsbProtocol.REPLY_PROJECT_SETTINGS &&
                (p[1].toInt() and 0xFF) == targetProj0
        session.framer.discardControl(::matchesSettings)
        sendRawLocked(session, Sp404UsbProtocol.projectSettingsRequest(targetProj0))
        val settings7D = awaitControlReply(session, timeoutMs = 3000L, ::matchesSettings)
            ?: throw IllegalStateException("Timeout reading SP-404MKII project settings")

        val protectedBanks = banksToCheck.filter { bank ->
            Sp404UsbProtocol.isBankProtectedIn7D(settings7D, bank - 'A')
        }
        if (protectedBanks.isNotEmpty()) {
            throw IllegalStateException("BANK ${protectedBanks.joinToString(",")} PROTECTED ON SP-404")
        }
    }

    private suspend fun queryCurrentProject(session: UsbSession): Int {
        // Drop stale keepalive 0x7E replies so we observe the active project after any recent switch
        session.framer.discardControl { it.isNotEmpty() && it[0] == Sp404UsbProtocol.REPLY_STATUS }
        sendRawLocked(session, Sp404UsbProtocol.STATUS_KEEPALIVE)
        val status = awaitControlReply(session, timeoutMs = 3000L) { p ->
            p.size >= 2 && p[0] == Sp404UsbProtocol.REPLY_STATUS
        } ?: throw IllegalStateException("Timeout querying SP-404MKII active project")
        return status[1].toInt() and 0xFF
    }

    private fun flashSamplePath(projectNum: Int, bank: Char, offset: Int): String =
        "/SP404REMOTE///ROLAND/SP-404MKII/PROJECT_%02d/SMPL/BANK%d-%02d.SMP"
            .format(Locale.ROOT, projectNum, bank - 'A' + 1, offset + 1)

    private suspend fun preflightFlashBank(
        session: UsbSession, projectNum: Int, bank: Char, pads: List<KitPad>, plannedPads: MutableSet<Int>,
        receipt: FlashReceipt
    ) {
        for ((offset, pad) in pads.withIndex()) {
            if (pad.pcm.isEmpty()) continue
            val id = (bank - 'A') * 16 + offset
            check(plannedPads.add(id)) { "Duplicate flash target $bank${offset + 1}" }
            val path = flashSamplePath(projectNum, bank, offset)
            val block = readFlashPad(session, bank, offset)
            checkFlashPadTarget(session, bank, offset, path, block, receipt)
        }
    }

    private suspend fun readFlashPad(session: UsbSession, bank: Char, offset: Int): ByteArray {
        val id = (bank - 'A') * 16 + offset
        val label = "$bank${offset + 1}"
        fun matches(p: ByteArray) = p.size >= Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN &&
            p[0] == Sp404UsbProtocol.REPLY_PAD_BLOCK && p[1] == id.toByte() && p[2] == 0.toByte()
        session.framer.discardControl(::matches)
        sendRawLocked(session, Sp404UsbProtocol.padBlockRequest(id))
        return awaitControlReply(session, 3000L, ::matches)
            ?: throw IllegalStateException("Timeout reading pad $label")
    }

    /** Returns true when this attempt has already published its SMP. */
    private suspend fun checkFlashPadTarget(
        session: UsbSession, bank: Char, offset: Int, path: String, block: ByteArray, receipt: FlashReceipt
    ): Boolean {
        val label = "$bank${offset + 1}"
        val metadata = checkNotNull(Sp404UsbProtocol.parsePadBlockMetadata(block)) { "Invalid pad $label" }
        val attempt = receipt.attempts[offset]
        val size = statFileSize(session, path)
        val confirmed = offset in receipt.confirmed
        val unchanged = attempt == null ||
            attempt.originalBlock.contentEquals(block.copyOf(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN))
        check(statFileSize(session, path.removeSuffix(".SMP") + ".TMP") == null) {
            "Pad $label has an unfinished file. Inspect the bank before resuming."
        }
        if (size == null) {
            check(!confirmed && unchanged && metadata.fileSize >= 0 && metadata.isEmpty) {
                "Pad $label changed. Inspect the bank before resuming."
            }
            return false
        }
        check(attempt != null && attempt.publishStarted) {
            "Pad $label is occupied or has unfinished files. Choose an empty pad or export to SD."
        }
        val pad = receipt.pads[offset]
        val (pcm, channels) = pad.resolvedPcm(receipt.stereo)
        val pcmBytes = Sp404UsbProtocol.pcmToBigEndianBytes(pcm)
        val header = Sp404UsbProtocol.buildRfwvHeader(pcmBytes.size, channels = channels)
        val expectedSize = header.size + pcmBytes.size
        val expectedName = pad.name.filter { it.code in 0x20..0x7E }.take(23).trim()
        val expectedBus = receipt.routing.resolveForPad(offset, is808Kit = receipt.bass).coerceIn(0, 2)
        val expectedMetadata = attempt.metadataStarted && metadata.fileSize == expectedSize &&
            metadata.name == expectedName && metadata.muteGroup == pad.muteGroup.coerceIn(0, 10) &&
            metadata.busFxAssign == expectedBus
        check((expectedMetadata || (!confirmed && unchanged && metadata.fileSize >= 0 && metadata.isEmpty)) &&
            size == expectedSize.toLong() && remoteFileMatches(session, path, header, pcmBytes)) {
            "Pad $label audio or metadata changed. Inspect the bank before resuming."
        }
        return true
    }

    private suspend fun exportDirectToFlashBank(
        target: FlashTarget,
        receipt: FlashReceipt,
        session: UsbSession,
        projectNum: Int,
        bankChar: Char,
        pads: List<KitPad>,
        busFxMode: BusFxRoutingMode,
        is808Kit: Boolean,
        suggestedBpm: Int,
        skipProjectInit: Boolean = false,
        exportStereo: Boolean = false,
        onProgress: (Int, Int, String) -> Unit
    ) {
        val bankIdx = bankChar - 'A'
        val targetProj0 = projectNum - 1

        if (!skipProjectInit) {
            selectProjectAndCheckProtect(session, targetProj0, listOf(bankChar))
            preflightFlashBank(session, projectNum, bankChar, pads, mutableSetOf(), receipt)
        }

        for (padOffset in 0 until 16) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val kitPad = pads[padOffset]
            if (kitPad.pcm.isEmpty() || padOffset in receipt.confirmed) continue
            val padId = (bankIdx shl 4) or padOffset
            val padLo = (padId and 0xFF).toByte()
            val padHi = ((padId shr 8) and 0xFF).toByte()
            onProgress(padOffset + 1, 16, "BANK $bankChar:${padOffset + 1}/16 ${kitPad.name}")

            val (pcmData, channels) = kitPad.resolvedPcm(exportStereo)
            val pcmBE = Sp404UsbProtocol.pcmToBigEndianBytes(pcmData)
            val rfwvHeader = Sp404UsbProtocol.buildRfwvHeader(pcmBE.size, channels = channels)
            val totalFileSize = rfwvHeader.size + pcmBE.size

            val samplePath = flashSamplePath(projectNum, bankChar, padOffset)
            val liveBlock = readFlashPad(session, bankChar, padOffset)
            val alreadyPublished = checkFlashPadTarget(session, bankChar, padOffset, samplePath, liveBlock, receipt)
            val attempt = receipt.attempts.getOrPut(padOffset) {
                val token = java.util.UUID.randomUUID().toString()
                FlashPadAttempt(liveBlock.copyOf(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN), flashStagingPath(samplePath, token))
            }
            saveFlashReceipt(target, receipt)

            try {
                sendRawLocked(session, Sp404UsbProtocol.importBegin())
                delay(20)
                if (!alreadyPublished) {
                    sendShortCommandChecked(
                        session = session,
                        frame = Sp404UsbProtocol.importReleaseSlot(padId),
                        expectedReply = Sp404UsbProtocol.REPLY_PAD_SLOT,
                        operation = "release slot $bankChar${padOffset + 1}"
                    )
                    sendShortCommandChecked(
                        session = session,
                        frame = Sp404UsbProtocol.stopCommand(),
                        expectedReply = Sp404UsbProtocol.REPLY_STOP,
                        operation = "stop before write $bankChar${padOffset + 1}"
                    )

                    val handle = openFileWrite(session, attempt.stagingPath, "pad $bankChar${padOffset + 1}")
                    var fileClosed = false
                    try {
                        seekFileChecked(session, handle, Sp404UsbProtocol.SMP_HEADER_LEN, "$bankChar${padOffset + 1}")
                        writeBatchedChecked(session, handle, pcmBE, "flash PCM $bankChar${padOffset + 1}")
                        seekFileChecked(session, handle, 0, "$bankChar${padOffset + 1}")
                        writeBatchedChecked(session, handle, rfwvHeader, "flash RFWV header $bankChar${padOffset + 1}")

                        closeWrittenFileChecked(session, handle, "flash close $bankChar${padOffset + 1}")
                        fileClosed = true
                    } finally {
                        if (!fileClosed) {
                            withContext(NonCancellable) {
                                withTimeoutOrNull(2000L) {
                                    runCatching {
                                        if (session.fileRepliesReliable && session.fileTransactions.isEmpty()) {
                                            closeWrittenFileChecked(session, handle, "cleanup close $bankChar${padOffset + 1}", timeoutMs = 1500L)
                                        } else {
                                            session.writeMutex.withLock {
                                                sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val statSize = statFileSize(session, attempt.stagingPath)
                    if (statSize == null || statSize != totalFileSize.toLong()) {
                        throw IllegalStateException(
                            "Flash size mismatch on $bankChar${padOffset + 1} (got $statSize, expected $totalFileSize)"
                        )
                    }

                    check(statFileSize(session, samplePath) == null) {
                        "Pad $bankChar${padOffset + 1} was filled during export"
                    }
                    attempt.publishStarted = true
                    saveFlashReceipt(target, receipt)
                    renameRemotePath(session, attempt.stagingPath, samplePath)
                }

                if (!alreadyPublished || checkNotNull(Sp404UsbProtocol.parsePadBlockMetadata(liveBlock)).isEmpty) {
                    val patchedBlockFrame = Sp404UsbProtocol.patchPadBlockForImport(
                        rawBlock1E = attempt.originalBlock,
                        fileSize = totalFileSize,
                        padName = kitPad.name,
                        muteGroup = kitPad.muteGroup,
                        busFxAssign = busFxMode.resolveForPad(padOffset, is808Kit = is808Kit)
                    )
                    fun matchesWriteReply(p: ByteArray) =
                        Sp404UsbProtocol.padMetadataWriteStatusOrNull(p, padLo, padHi) != null
                    session.framer.discardControl(::matchesWriteReply)
                    attempt.metadataStarted = true
                    saveFlashReceipt(target, receipt)
                    sendRawLocked(session, patchedBlockFrame)
                    val padWriteReply = awaitControlReply(session, 3000L, ::matchesWriteReply) ?: throw IllegalStateException("Timeout writing pad $bankChar${padOffset + 1} metadata")
                    val writeStatus = checkNotNull(Sp404UsbProtocol.padMetadataWriteStatusOrNull(padWriteReply, padLo, padHi))
                    if (writeStatus != 0) {
                        throw IllegalStateException("Pad metadata write refused (status $writeStatus) on $bankChar${padOffset + 1}")
                    }
                    throwIfDeviceError(session.framer, "pad metadata write $bankChar${padOffset + 1}")
                }

                fun matchesCommit(p: ByteArray) =
                    p.size >= 4 && p[0] == Sp404UsbProtocol.REPLY_PAD_COMMIT && p[1] == padLo && p[2] == padHi
                session.framer.discardControl(::matchesCommit)
                sendRawLocked(session, Sp404UsbProtocol.importCommit(padId))
                val commitReply = awaitControlReply(session, timeoutMs = 3000L, ::matchesCommit)
                    ?: throw IllegalStateException("Timeout committing pad $bankChar${padOffset + 1}")
                if (commitReply[3] != 0.toByte()) {
                    throw IllegalStateException("Commit refused (code ${commitReply[3].toInt() and 0xFF}) on $bankChar${padOffset + 1}")
                }
                throwIfDeviceError(session.framer, "commit $bankChar${padOffset + 1}")
                receipt.confirmed.add(padOffset)
                saveFlashReceipt(target, receipt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                throw IllegalStateException("Bank $bankChar confirmed pads ${receipt.confirmed.sorted().map { it + 1 }}. ${failure.message}", failure)
            } finally {
                withContext(NonCancellable) {
                    withTimeoutOrNull(2800L) {
                        runCatching { sendRawLocked(session, Sp404UsbProtocol.importEnd()) }
                        delay(25)
                    }
                }
            }
        }

        // Auto-set Bank Tempo (0x21 + bankIdx = BPM * 100) and select target bank/pad
        val tempoParamId = Sp404UsbProtocol.BANK_TEMPO_BASE + bankIdx
        try {
            setGlobalParamChecked(session, tempoParamId, suggestedBpm.coerceIn(40, 200) * 100)
            setGlobalParamChecked(session, Sp404UsbProtocol.PARAM_SELECTED_BANK, bankIdx)
            setGlobalParamChecked(session, Sp404UsbProtocol.PARAM_SELECTED_PAD, 0)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw IllegalStateException(
                "Bank $bankChar audio committed on pads ${receipt.confirmed.sorted().map { it + 1 }}. Retry to finalize. ${failure.message}", failure
            )
        }
    }

    private suspend fun exportToUsbSdImport(
        session: UsbSession,
        deviceIdentity: String,
        bankChar: Char,
        genreTag: String,
        pads: List<KitPad>,
        exportStereo: Boolean = false,
        onProgress: (Int, Int, String) -> Unit
    ) {
        val cleanGenre = genreTag.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        val stageKey = "sd_stage_v1_$deviceIdentity"
        exportPrefs.getString(stageKey, null)?.let { saved ->
            val record = JSONObject(saved)
            val oldPath = record.getString("path")
            val files = record.getJSONArray("files")
            check(Regex("/404BOOM_STAGE_[0-9a-f]{32}").matches(oldPath))
            val old = SdStage(oldPath)
            for (index in 0 until files.length()) {
                val name = files.getString(index)
                check(Regex("[0-9]{2}_[a-zA-Z0-9_-]{1,16}\\.wav").matches(name))
                old.files.add("$oldPath/$name")
            }
            removeSdStage(session, old)
            saveSdStage(stageKey, null)
        }
        val token = java.util.UUID.randomUUID().toString().replace("-", "")
        val dirPath = "/IMPORT/KIT_${bankChar}_${cleanGenre}_$token"
        val stage = SdStage("/404BOOM_STAGE_$token")
        ensureDirAllowExists(session, "/IMPORT")
        check(statFileSize(session, stage.path) == null) { "SD staging path is already in use" }
        saveSdStage(stageKey, stage)
        var published = false
        try {
            ensureDirAllowExists(session, stage.path, allowExisting = false)
            for (i in 0 until 16) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val pad = pads[i]
                if (pad.pcm.isEmpty()) continue
                onProgress(i + 1, 16, "SD/IMPORT ${i + 1}/16 ${pad.name}")
                val (pcmData, channels) = pad.resolvedPcm(exportStereo)
                val wavBytes = Sp404UsbProtocol.pcmToStandardWav(pcmData, channels = channels)
                val safeName = pad.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(16).ifBlank { "pad" }
                val filePath = "${stage.path}/%02d_%s.wav".format(Locale.ROOT, i + 1, safeName)
                stage.files.add(filePath)
                saveSdStage(stageKey, stage)

                val handle = openFileWrite(session, filePath, filePath)
                var fileClosed = false
                try {
                    writeBatchedChecked(session, handle, wavBytes, "SD write $filePath")
                    closeWrittenFileChecked(session, handle, "SD close $filePath")
                    fileClosed = true
                } finally {
                    if (!fileClosed) {
                        withContext(NonCancellable) {
                            withTimeoutOrNull(2000L) {
                                runCatching {
                                    if (session.fileRepliesReliable && session.fileTransactions.isEmpty()) {
                                        closeWrittenFileChecked(session, handle, "SD cleanup close $filePath", timeoutMs = 1500L)
                                    } else {
                                        session.writeMutex.withLock {
                                            sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val statSize = statFileSize(session, filePath)
                if (statSize == null || statSize != wavBytes.size.toLong()) {
                    throw IllegalStateException("SD size mismatch on $filePath (got $statSize, expected ${wavBytes.size})")
                }
            }
            check(statFileSize(session, dirPath) == null) { "SD import directory is already in use" }
            renameRemotePath(session, stage.path, dirPath)
            published = true
            saveSdStage(stageKey, null)
        } finally {
            if (!published && session.fileRepliesReliable && session.fileTransactions.isEmpty()) {
                withContext(NonCancellable) {
                    withTimeoutOrNull(5000L) {
                        runCatching {
                            removeSdStage(session, stage)
                            saveSdStage(stageKey, null)
                        }
                    }
                }
            }
        }
    }

    private fun saveSdStage(key: String, stage: SdStage?) {
        val edit = exportPrefs.edit()
        if (stage == null) {
            edit.remove(key)
        } else {
            val record = JSONObject().put("path", stage.path)
                .put("files", JSONArray(stage.files.map { it.substringAfterLast('/') }))
            edit.putString(key, record.toString())
        }
        check(edit.commit()) { "Cannot save the SD export receipt" }
    }

    private suspend fun removeSdStage(session: UsbSession, stage: SdStage) {
        if (statFileSize(session, stage.path) == null) return
        for (file in stage.files) unlinkRemoteFile(session, file)
        remotePathCommand(session, "rmdir ${stage.path}", allowMissing = true) {
            Sp404UsbProtocol.fileRmdir(it, stage.path)
        }
    }

    private suspend fun unlinkRemoteFile(session: UsbSession, path: String) =
        remotePathCommand(session, "unlink $path", allowMissing = true) { Sp404UsbProtocol.fileUnlink(it, path) }

    private suspend fun renameRemotePath(session: UsbSession, from: String, to: String) =
        remotePathCommand(session, "rename $from to $to") { Sp404UsbProtocol.fileRename(it, from, to) }

    private suspend fun remotePathCommand(
        session: UsbSession, operation: String, allowMissing: Boolean = false,
        frame: (Int) -> ByteArray
    ) {
        session.framer.clearFileReplies()
        sendRawLocked(session, frame(txCounter.getAndIncrement()))
        val reply = awaitFileStatusChecked(session, operation, timeoutMs = 5000L)
        check(reply.result >= 0 || (allowMissing && reply.result == -1 && reply.extra == Sp404UsbProtocol.ERRNO_ENOENT)) {
            "$operation failed: ${Sp404UsbProtocol.errnoMessage(reply.extra)}"
        }
    }

    private suspend fun sendShortCommandChecked(
        session: UsbSession,
        frame: ByteArray,
        expectedReply: Byte,
        operation: String,
        timeoutMs: Long = 3000L
    ) {
        fun matches(p: ByteArray) = p.isNotEmpty() && p[0] == expectedReply
        session.framer.discardControl(::matches)
        sendRawLocked(session, frame)
        val reply = awaitControlReply(session, timeoutMs, ::matches)
            ?: throw IllegalStateException("Timeout waiting for $operation")
        val status = reply.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
        if (status != 0) {
            throw IllegalStateException("$operation refused (status $status)")
        }
        throwIfDeviceError(session.framer, operation)
    }

    private suspend fun setGlobalParamChecked(session: UsbSession, paramId: Int, value: Int) {
        fun matches(p: ByteArray) =
            p.size >= 2 && p[0] == Sp404UsbProtocol.REPLY_SET_PARAM && p[1] == (paramId and 0xFF).toByte()
        session.framer.discardControl(::matches)
        sendRawLocked(session, Sp404UsbProtocol.setGlobalParam(paramId, value))
        val reply = awaitControlReply(session, timeoutMs = 1000L, ::matches)
            ?: throw IllegalStateException("Timeout setting SP-404 parameter 0x%02X".format(paramId))
        if (reply.size >= 3 && reply[2] != 0.toByte()) {
            throw IllegalStateException("Set parameter 0x%02X refused (status ${reply[2].toInt() and 0xFF})".format(paramId))
        }
    }

    private suspend fun ensureDirAllowExists(session: UsbSession, remotePath: String, allowExisting: Boolean = true) {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileMkdir(txCounter.getAndIncrement(), remotePath))
        val reply = awaitFileStatusChecked(session, "mkdir $remotePath", timeoutMs = 3000L)
        if (reply.result >= 0 || (allowExisting && reply.result == -1 && reply.extra == Sp404UsbProtocol.ERRNO_EEXIST)) {
            return
        }
        throw IllegalStateException("mkdir $remotePath failed: ${Sp404UsbProtocol.errnoMessage(reply.extra)}")
    }

    private suspend fun openFileWrite(session: UsbSession, remotePath: String, label: String): Int =
        openRemoteFile(session, remotePath, label, write = true)

    private suspend fun openRemoteFile(session: UsbSession, remotePath: String, label: String, write: Boolean): Int {
        session.framer.clearFileReplies()
        val txId = txCounter.getAndIncrement()
        val frame = if (write) Sp404UsbProtocol.fileOpenWrite(txId, remotePath)
        else Sp404UsbProtocol.fileOpenRead(txId, remotePath)
        sendRawLocked(session, frame)
        val reply = awaitFileStatusChecked(session, "open $label", timeoutMs = 5000L)
        if (reply.result < 0) {
            throw IllegalStateException(
                "Cannot open $label (${Sp404UsbProtocol.errnoMessage(reply.extra)}; check SD card / bank protect)"
            )
        }
        return reply.result
    }

    private suspend fun seekFileChecked(session: UsbSession, handle: Int, offset: Int, label: String) {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileSeek(txCounter.getAndIncrement(), handle, offset))
        val reply = awaitFileStatusChecked(session, "seek $offset on $label", timeoutMs = 5000L)
        if (reply.result != offset) {
            throw IllegalStateException(
                "Seek failed on $label (got ${reply.result}, expected $offset; ${Sp404UsbProtocol.errnoMessage(reply.extra)})"
            )
        }
    }

    private suspend fun writeBatchedChecked(session: UsbSession, handle: Int, data: ByteArray, label: String) {
        var offset = 0
        while (offset < data.size) {
            kotlin.coroutines.coroutineContext.ensureActive()
            session.framer.clearFileReplies()
            var batchChunks = 0
            var expectedBatchBytes = 0
            while (offset < data.size && batchChunks < Sp404UsbProtocol.WRITE_BATCH) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val end = minOf(offset + Sp404UsbProtocol.CHUNK_SIZE, data.size)
                val chunk = data.copyOfRange(offset, end)
                batchChunks++
                expectedBatchBytes += chunk.size
                val isLast = (end == data.size) || (batchChunks >= Sp404UsbProtocol.WRITE_BATCH)
                sendRawLocked(session, Sp404UsbProtocol.fileWrite(txCounter.getAndIncrement(), handle, chunk, isLast))
                if (!isLast) {
                    delay(4)
                }
                offset = end
            }
            val reply = awaitFileStatusChecked(session, label, timeoutMs = 5000L)
            if (reply.result != expectedBatchBytes) {
                val detail = if (reply.result < 0) {
                    Sp404UsbProtocol.errnoMessage(reply.extra)
                } else {
                    "accepted ${reply.result} of $expectedBatchBytes bytes"
                }
                throw IllegalStateException("$label failed ($detail)")
            }
        }
    }

    private suspend fun closeWrittenFileChecked(
        session: UsbSession,
        handle: Int,
        label: String,
        timeoutMs: Long = Sp404UsbProtocol.CLOSE_AFTER_WRITE_TIMEOUT_MS
    ) {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
        val reply = awaitFileStatusChecked(session, label, timeoutMs = timeoutMs)
        if (reply.result < 0) {
            throw IllegalStateException("$label failed (${Sp404UsbProtocol.errnoMessage(reply.extra)})")
        }
    }

    private suspend fun remoteFileMatches(
        session: UsbSession, path: String, vararg segments: ByteArray
    ): Boolean {
        val handle = openRemoteFile(session, path, path, write = false)
        return try {
            for (expected in segments) {
                var offset = 0
                while (offset < expected.size) {
                    val count = minOf(Sp404UsbProtocol.CHUNK_SIZE, expected.size - offset)
                    session.framer.clearFileReplies()
                    sendRawLocked(session, Sp404UsbProtocol.fileRead(txCounter.getAndIncrement(), handle, count))
                    if (!readAndCompareChunk(session, path, handle, expected, offset, count)) return false
                    offset += count
                }
            }
            true
        } finally {
            withContext(NonCancellable) {
                if (session.fileRepliesReliable) {
                    closeWrittenFileChecked(session, handle, "close read handle for $path", timeoutMs = 5000L)
                } else {
                    runCatching {
                        session.writeMutex.withLock {
                            sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(txCounter.getAndIncrement(), handle))
                        }
                    }
                }
            }
        }
    }

    private suspend fun readAndCompareChunk(
        session: UsbSession, path: String, handle: Int, expected: ByteArray, offset: Int, count: Int
    ): Boolean {
        var read = 0
        var matches = true
        try {
            while (true) {
                when (val reply = readFileReply(session, "read $path", timeoutMs = 5000L)) {
                    is Sp404UsbProtocol.FileApiReply.Data -> {
                        check(reply.handle == handle && reply.data.size <= count - read &&
                            (reply.isLast || reply.data.isNotEmpty())) { "Unexpected data while reading $path" }
                        if (matches && reply.data.indices.any { reply.data[it] != expected[offset + read + it] }) {
                            matches = false
                        }
                        read += reply.data.size
                        if (reply.isLast) return matches && read == count
                    }
                    is Sp404UsbProtocol.FileApiReply.Status -> {
                        check(reply.result >= 0) { "Read failed for $path: ${Sp404UsbProtocol.errnoMessage(reply.extra)}" }
                        return matches && read == count
                    }
                }
            }
        } catch (failure: Exception) {
            session.fileRepliesReliable = false
            throw failure
        } finally {
            session.fileTransactions.clear()
        }
    }

    private suspend fun statFileSize(session: UsbSession, remotePath: String): Long? {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileStat(txCounter.getAndIncrement(), remotePath))
        return when (val reply = awaitFileReply(session, "stat $remotePath", timeoutMs = 5000L)) {
            is Sp404UsbProtocol.FileApiReply.Data -> Sp404UsbProtocol.parseStatSizeOrNull(reply.data)
                ?: throw IllegalStateException("Malformed stat reply for $remotePath")
            is Sp404UsbProtocol.FileApiReply.Status -> {
                if (reply.result == -1 && reply.extra == Sp404UsbProtocol.ERRNO_ENOENT) {
                    null
                } else {
                    throw IllegalStateException("stat $remotePath failed (${Sp404UsbProtocol.errnoMessage(reply.extra)})")
                }
            }
        }
    }

    private fun throwIfDeviceError(framer: SerialStreamFramer, operation: String) {
        val code = framer.pollDeviceError() ?: return
        throw IllegalStateException("$operation: ${Sp404UsbProtocol.deviceErrorMessage(code)} (error $code)")
    }

    private suspend fun sendRawLocked(session: UsbSession, data: ByteArray) {
        kotlin.coroutines.coroutineContext.ensureActive()
        val isFile = data.size >= 16 && data[0] == Sp404UsbProtocol.KIND_LONG && data[3] == Sp404UsbProtocol.CH_FILE
        if (isFile) check(session.fileRepliesReliable) { "Reopen the USB session before sending another file command" }
        try {
            session.writeMutex.withLock {
                sendRaw(session.conn, session.epOut, data)
            }
        } catch (failure: Exception) {
            if (isFile) session.fileRepliesReliable = false
            throw failure
        }
        if (isFile) {
            session.fileTransactions.add(ByteBuffer.wrap(data, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int)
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

    private suspend fun drainEndpoint(session: UsbSession) {
        val buf = ByteArray(4096)
        val deadline = android.os.SystemClock.elapsedRealtime() + 500
        for (read in 0 until 64) {
            kotlin.coroutines.coroutineContext.ensureActive()
            if (android.os.SystemClock.elapsedRealtime() >= deadline) break
            val n = session.conn.bulkTransfer(session.epIn, buf, buf.size, 20)
            if (n <= 0) {
                session.framer.clearQueues()
                return
            }
        }
        throw IllegalStateException("USB input did not become idle during connection")
    }

    private suspend fun awaitFileStatusChecked(
        session: UsbSession,
        operation: String,
        timeoutMs: Long
    ): Sp404UsbProtocol.FileApiReply.Status {
        return when (val reply = awaitFileReply(session, operation, timeoutMs)) {
            is Sp404UsbProtocol.FileApiReply.Status -> reply
            is Sp404UsbProtocol.FileApiReply.Data ->
                throw IllegalStateException("Unexpected data packet instead of status for $operation")
        }
    }

    private suspend fun awaitFileReply(
        session: UsbSession,
        operation: String,
        timeoutMs: Long
    ): Sp404UsbProtocol.FileApiReply = try {
        readFileReply(session, operation, timeoutMs)
    } catch (failure: Exception) {
        session.fileRepliesReliable = false
        throw failure
    } finally {
        session.fileTransactions.clear()
    }

    private suspend fun readFileReply(
        session: UsbSession, operation: String, timeoutMs: Long
    ): Sp404UsbProtocol.FileApiReply {
        fun pollMatchingReply(): Sp404UsbProtocol.FileApiReply? {
            throwIfDeviceError(session.framer, operation)
            while (true) {
                val frame = session.framer.pollFileReply() ?: return null
                // Some firmware may not echo the transaction. Only require an echo after
                // observing a nonzero response ID that matches a request in this session.
                val matches = frame.transaction != 0 && frame.transaction in session.fileTransactions
                if (matches) session.echoesFileTransactions = true
                if (matches || !session.echoesFileTransactions) return frame.payload
            }
        }
        pollMatchingReply()?.let { return it }
        val readBuf = ByteArray(4096)
        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        var consecutiveFastErrors = 0
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val t0 = android.os.SystemClock.elapsedRealtime()
            val n = session.conn.bulkTransfer(session.epIn, readBuf, readBuf.size, 100)
            if (n > 0) {
                consecutiveFastErrors = 0
                session.framer.push(readBuf, n)
                pollMatchingReply()?.let { return it }
            } else if (n < 0 && (android.os.SystemClock.elapsedRealtime() - t0) < 5L) {
                consecutiveFastErrors++
                if (consecutiveFastErrors >= 8) {
                    session.fileRepliesReliable = false
                    throw IllegalStateException("USB disconnected during $operation")
                }
            } else {
                consecutiveFastErrors = 0
            }
        }
        session.fileRepliesReliable = false
        throw IllegalStateException("Timeout waiting for $operation. Reopen USB before retrying.")
    }

    private suspend fun awaitControlReply(
        session: UsbSession,
        timeoutMs: Long,
        predicate: (ByteArray) -> Boolean
    ): ByteArray? {
        throwIfDeviceError(session.framer, "device control")
        session.framer.pollControl(predicate)?.let { return it }
        val readBuf = ByteArray(4096)
        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        var consecutiveFastErrors = 0
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val t0 = android.os.SystemClock.elapsedRealtime()
            val n = session.conn.bulkTransfer(session.epIn, readBuf, readBuf.size, 100)
            if (n > 0) {
                consecutiveFastErrors = 0
                session.framer.push(readBuf, n)
                throwIfDeviceError(session.framer, "device control")
                session.framer.pollControl(predicate)?.let { return it }
            } else if (n < 0 && (android.os.SystemClock.elapsedRealtime() - t0) < 5L) {
                consecutiveFastErrors++
                if (consecutiveFastErrors >= 8) {
                    throw IllegalStateException("USB disconnected while waiting for control reply")
                }
            } else {
                consecutiveFastErrors = 0
            }
        }
        return null
    }

    internal class SerialStreamFramer {
        private var raw = ByteArray(4096)
        private var rawLen = 0
        private val controlQueue = ArrayDeque<ByteArray>()
        data class FileReplyEnvelope(val transaction: Int, val payload: Sp404UsbProtocol.FileApiReply)
        private val fileReplyQueue = ArrayDeque<FileReplyEnvelope>()
        private val deviceErrorQueue = ArrayDeque<Int>()
        private val queueLock = Any()

        fun clearQueues() {
            synchronized(queueLock) {
                controlQueue.clear()
                fileReplyQueue.clear()
                deviceErrorQueue.clear()
                rawLen = 0
            }
        }

        fun clearFileReplies() {
            synchronized(queueLock) {
                fileReplyQueue.clear()
            }
        }

        fun discardControl(predicate: (ByteArray) -> Boolean) {
            synchronized(queueLock) {
                val it = controlQueue.iterator()
                while (it.hasNext()) {
                    if (predicate(it.next())) it.remove()
                }
            }
        }

        private fun enqueueControlLocked(payload: ByteArray) {
            val devErr = Sp404UsbProtocol.parseDeviceErrorCodeOrNull(payload)
            if (devErr != null) {
                if (deviceErrorQueue.size >= 32) deviceErrorQueue.removeFirst()
                deviceErrorQueue.addLast(devErr)
                return
            }
            if (payload.isNotEmpty() && payload[0] == Sp404UsbProtocol.REPLY_STATUS) {
                // Keep only the latest keepalive 0x7E status so background polls never crowd controlQueue
                val it = controlQueue.iterator()
                while (it.hasNext()) {
                    val existing = it.next()
                    if (existing.isNotEmpty() && existing[0] == Sp404UsbProtocol.REPLY_STATUS) it.remove()
                }
            }
            if (controlQueue.size >= 256) {
                controlQueue.removeFirst()
            }
            controlQueue.addLast(payload)
        }

        fun push(chunk: ByteArray, length: Int) {
            if (length <= 0) return
            synchronized(queueLock) {
                val required = rawLen + length
                if (required > raw.size) {
                    val newCap = maxOf(required, raw.size * 2)
                    raw = raw.copyOf(newCap)
                }
                System.arraycopy(chunk, 0, raw, rawLen, length)
                rawLen = required
                parseFramesLocked()
            }
        }

        private fun parseFramesLocked() {
            var pos = 0
            while (pos < rawLen) {
                val kind = raw[pos]
                if ((kind != Sp404UsbProtocol.KIND_SHORT && kind != Sp404UsbProtocol.KIND_LONG) ||
                    (pos + 1 < rawLen && raw[pos + 1] != Sp404UsbProtocol.ADDR_DEVICE) ||
                    (pos + 2 < rawLen && raw[pos + 2] != Sp404UsbProtocol.ADDR_HOST)
                ) {
                    pos++
                    continue
                }
                if (pos + 4 > rawLen) break
                val channel = raw[pos + 3]
                if (channel != Sp404UsbProtocol.CH_CONTROL && channel != Sp404UsbProtocol.CH_FILE) {
                    pos++
                    continue
                }

                if (kind == Sp404UsbProtocol.KIND_SHORT) {
                    if (pos + 12 > rawLen) break
                    val payloadLen = (raw[pos + 11].toInt() and 0xFF).coerceAtMost(7)
                    val payload = raw.copyOfRange(pos + 4, pos + 4 + payloadLen)
                    if (channel == Sp404UsbProtocol.CH_CONTROL) {
                        enqueueControlLocked(payload)
                    }
                    // Short CH_FILE frames are notifications, never replies (SparkyMK2 files.rs)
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
                        enqueueControlLocked(payload)
                    } else {
                        Sp404UsbProtocol.parseFileApiReplyOrNull(payload)?.let {
                            val transaction = ByteBuffer.wrap(raw, pos + 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                            if (fileReplyQueue.size == 128) fileReplyQueue.removeFirst()
                            fileReplyQueue.addLast(FileReplyEnvelope(transaction, it))
                        }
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

        fun pollDeviceError(): Int? = synchronized(queueLock) {
            if (deviceErrorQueue.isEmpty()) null else deviceErrorQueue.removeFirst()
        }

        fun pollFileReply(): FileReplyEnvelope? = synchronized(queueLock) {
            if (fileReplyQueue.isEmpty()) null else fileReplyQueue.removeFirst()
        }

        fun pollControl(predicate: (ByteArray) -> Boolean): ByteArray? = synchronized(queueLock) {
            val it = controlQueue.iterator()
            while (it.hasNext()) {
                val msg = it.next()
                if (predicate(msg)) {
                    it.remove()
                    return@synchronized msg
                }
            }
            null
        }
    }
}
