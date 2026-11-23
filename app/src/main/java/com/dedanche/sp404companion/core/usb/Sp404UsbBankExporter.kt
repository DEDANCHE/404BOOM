package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class UsbExportTarget(val label: String) {
    DIRECT_BANK("DIRECT BANK SMP"),
    SD_IMPORT_DIR("USB SD /IMPORT"),
    LOCAL_SD_ZIP("LOCAL SD / FILES")
}

class Sp404UsbBankExporter(context: Context) {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val usbSessionLock = Mutex()
    private data class FlashTarget(val device: String, val project: Int, val bank: Char)
    private data class FlashReceipt(
        val pads: List<KitPad>, val routing: BusFxRoutingMode, val bass: Boolean, val stereo: Boolean,
        val fingerprint: String,
        val attempts: MutableMap<Int, FlashPadAttempt> = mutableMapOf(),
        val confirmed: MutableSet<Int> = mutableSetOf(),
        var ownerRecorded: Boolean = false,
        var completedBpm: Int? = null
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
    private data class SdStage(
        val path: String,
        val files: MutableList<String> = mutableListOf(),
        val destination: String? = null,
        val receiptKey: String? = null
    )
    private data class PublishedSdBank(val receiptKey: String, val path: String)

    private suspend fun flashReceipt(
        session: UsbSession, device: UsbDevice, project: Int, bank: Char, pads: List<KitPad>,
        routing: BusFxRoutingMode, bass: Boolean, stereo: Boolean
    ): Pair<FlashTarget, FlashReceipt> {
        val attached = FlashTarget(usbIdentity(device), project, bank)
        val fingerprint = flashFingerprint(pads, routing, bass, stereo)
        val receipt = FlashReceipt(pads, routing, bass, stereo, fingerprint)
        val currentKey = flashReceiptKey(attached)
        val currentRecord = exportPrefs.getString(currentKey, null)?.let { JSONObject(it) }
        val hasSerial = attached.device.startsWith("serial:")
        val directMatch = currentRecord?.let { record ->
            if (hasSerial) true else {
                val candidate = receipt.copy(attempts = mutableMapOf(), confirmed = mutableSetOf())
                restoreFlashAttempts(attached, candidate, record)
                hasFlashOwner(session, candidate) ||
                    (!candidate.ownerRecorded && candidate.attempts.values.any { statFileSize(session, it.stagingPath) != null })
            }
        } == true
        val recovered = if (!hasSerial && !directMatch) {
            findReconnectedFlashReceipt(session, attached, receipt)
        } else null
        val saved = recovered?.second ?: currentRecord?.takeIf {
            directMatch || !it.optBoolean("ownerRecorded")
        }
        val target = recovered?.first ?: if (currentRecord != null && saved == null) {
            // Keep the other sampler's receipt under its existing key.
            attached.copy(device = "attempt:${java.util.UUID.randomUUID()}")
        } else attached
        if (saved != null) {
            val hadConfirmedPads = restoreFlashAttempts(target, receipt, saved)
            if (!target.device.startsWith("serial:") && !receipt.ownerRecorded && receipt.attempts.values.any { it.publishStarted }) {
                val legacyHasProof = hasFlashOwner(session, receipt) ||
                    receipt.attempts.values.any { statFileSize(session, it.stagingPath) != null }
                check(legacyHasProof || receipt.attempts.keys.none {
                    statFileSize(session, flashSamplePath(project, bank, it)) != null
                }) { "This older flash receipt has no ownership proof. Inspect bank $bank before resuming." }
            }
            val sameKit = saved.getString("fingerprint") == fingerprint
            if (!sameKit || hadConfirmedPads) {
                // Allow a fresh export once the user has cleared the affected slots on the sampler.
                val samplesStillPresent = receipt.attempts.keys.any {
                    statFileSize(session, flashSamplePath(project, bank, it)) != null
                }
                check(sameKit || !samplesStillPresent) {
                    "Bank $bank has an interrupted export. Resume it with the original kit and routing."
                }
                if (!samplesStillPresent) {
                    for (attempt in receipt.attempts.values) unlinkRemoteFile(session, attempt.stagingPath)
                    retireFlashExport(session, target, receipt)
                    receipt.ownerRecorded = false
                    receipt.completedBpm = null
                    receipt.attempts.clear()
                    receipt.confirmed.clear()
                }
            }
        }
        return target to receipt
    }

    private suspend fun findReconnectedFlashReceipt(
        session: UsbSession, target: FlashTarget, receipt: FlashReceipt
    ): Pair<FlashTarget, JSONObject>? {
        val prefix = "flash_receipt_v1_"
        val suffix = "_${target.project}_${target.bank}"
        var match: Pair<FlashTarget, JSONObject>? = null
        for ((key, value) in exportPrefs.all) {
            if (!key.startsWith(prefix) || !key.endsWith(suffix) || value !is String ||
                key == flashReceiptKey(target)) continue
            val previousDevice = key.removePrefix(prefix).removeSuffix(suffix)
            if (previousDevice.startsWith("serial:")) continue
            val record = JSONObject(value)
            val candidate = receipt.copy(attempts = mutableMapOf(), confirmed = mutableSetOf())
            restoreFlashAttempts(target, candidate, record)
            val matches = hasFlashOwner(session, candidate) ||
                (!candidate.ownerRecorded && candidate.attempts.values.any { statFileSize(session, it.stagingPath) != null })
            if (!matches) continue
            check(match == null) { "Multiple interrupted flash exports match bank ${target.bank}. Inspect the sampler before resuming." }
            match = target.copy(device = previousDevice) to record
        }
        return match
    }

    private fun restoreFlashAttempts(target: FlashTarget, receipt: FlashReceipt, saved: JSONObject): Boolean {
        val attempts = saved.getJSONArray("pads")
        receipt.ownerRecorded = saved.optBoolean("ownerRecorded")
        receipt.completedBpm = saved.optInt("completedBpm", -1).takeIf { it in 40..200 }
        val verifiedReceipts = saved.optInt("version") >= 2
        var hadConfirmedPads = false
        for (index in 0 until attempts.length()) {
            val record = attempts.getJSONObject(index)
            val offset = record.getInt("offset")
            val block = Base64.decode(record.getString("block"), Base64.NO_WRAP)
            val token = record.getString("token")
            check(offset in receipt.pads.indices && block.size == Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN &&
                token.length == 36 && java.util.UUID.fromString(token).toString() == token)
            check(offset !in receipt.attempts)
            receipt.attempts[offset] = FlashPadAttempt(
                originalBlock = block,
                stagingPath = flashStagingPath(flashSamplePath(target.project, target.bank, offset), token),
                publishStarted = record.getBoolean("publish"),
                metadataStarted = record.getBoolean("metadata")
            )
            if (record.getBoolean("confirmed")) {
                hadConfirmedPads = true
                if (verifiedReceipts) receipt.confirmed.add(offset)
            }
        }
        return hadConfirmedPads
    }

    private fun flashReceiptKey(target: FlashTarget) =
        "flash_receipt_v1_${target.device}_${target.project}_${target.bank}"

    private fun flashStagingPath(samplePath: String, token: String) =
        samplePath.removeSuffix(".SMP") + "_$token.PART"

    private fun flashOwnerPath(receipt: FlashReceipt): String? =
        receipt.attempts.values.firstOrNull()?.stagingPath?.let { "$it.OWNER" }

    private fun flashOwnerBytes(path: String): ByteArray =
        path.substringAfterLast('_').removeSuffix(".PART.OWNER").toByteArray(Charsets.US_ASCII)

    private suspend fun hasFlashOwner(session: UsbSession, receipt: FlashReceipt): Boolean {
        val path = flashOwnerPath(receipt) ?: return false
        val token = flashOwnerBytes(path)
        return statFileSize(session, path) == token.size.toLong() && remoteFileMatches(session, path, token)
    }

    private suspend fun ensureFlashOwner(session: UsbSession, target: FlashTarget, receipt: FlashReceipt) {
        if (target.device.startsWith("serial:") || receipt.ownerRecorded) return
        val path = checkNotNull(flashOwnerPath(receipt))
        val token = flashOwnerBytes(path)
        if (!hasFlashOwner(session, receipt)) {
            val handle = openFileWrite(session, path, "flash ownership file")
            try {
                writeBatchedChecked(session, handle, token, "write flash ownership file")
            } finally {
                closeRemoteFileHandle(session, handle, path)
            }
            check(hasFlashOwner(session, receipt)) { "Cannot verify the flash ownership file" }
        }
        receipt.ownerRecorded = true
        saveFlashReceipt(target, receipt)
    }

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
        val record = JSONObject().put("version", 3).put("fingerprint", receipt.fingerprint).put("pads", attempts)
            .put("ownerRecorded", receipt.ownerRecorded)
        receipt.completedBpm?.let { record.put("completedBpm", it) }
        check(exportPrefs.edit().putString(flashReceiptKey(target), record.toString()).commit()) {
            "Cannot save the USB export receipt"
        }
    }

    private val flashOwnerPathPattern = Regex(
        "/SP404REMOTE///ROLAND/SP-404MKII/PROJECT_(0[1-9]|1[0-6])/SMPL/" +
            "BANK([1-9]|10)-(0[1-9]|1[0-6])_[0-9a-f-]{36}[.]PART[.]OWNER"
    )

    private suspend fun retireFlashExport(session: UsbSession, target: FlashTarget, receipt: FlashReceipt) {
        val edit = exportPrefs.edit().remove(flashReceiptKey(target))
        val cleanup = linkedMapOf<String, String>()
        if (receipt.ownerRecorded) flashOwnerPath(receipt)?.let { path ->
            val key = FLASH_OWNER_CLEANUP_PREFIX + sha256Key(path)
            edit.putString(key, path)
            cleanup[key] = path
        }
        check(edit.commit()) { "Cannot finalize the USB export receipt" }
        try {
            cleanFlashOwnerFiles(session, cleanup)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A later flash session can retry cleanup without changing the confirmed pads.
        }
    }

    private suspend fun cleanFlashOwnerFiles(session: UsbSession, pending: Map<String, *>) {
        for ((key, value) in pending) {
            if (!key.startsWith(FLASH_OWNER_CLEANUP_PREFIX) || value !is String) continue
            try {
                recoverFlashOwnerCleanup(session, key, value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // A failed cleanup stays in the journal. Stop only if the transport itself needs reopening.
                if (!session.fileRepliesReliable || session.fileReplyPending) throw failure
            }
        }
    }

    private suspend fun recoverFlashOwnerCleanup(session: UsbSession, key: String, value: String) {
        // Older receipts store the marker path alone.
        val record = if (value.startsWith("{")) JSONObject(value) else JSONObject().put("path", value)
        val path = record.getString("path")
        if (!flashOwnerPathPattern.matches(path) || key != FLASH_OWNER_CLEANUP_PREFIX + sha256Key(path)) return
        val recordedIdentity = record.optString("identity").takeIf { it.isNotEmpty() }
        val identityPath = path.substringBeforeLast('/') + "/404BOOM_CLEANUP.ID"
        val size = statFileSize(session, path)
        if (size == null) {
            if (recordedIdentity == null || readRemoteIdentity(session, identityPath, "flash cleanup identity") != recordedIdentity) return
        } else {
            val token = flashOwnerBytes(path)
            if (size != token.size.toLong() || !remoteFileMatches(session, path, token)) return
            if (recordedIdentity == null) {
                val identity = readRemoteIdentity(session, identityPath, "flash cleanup identity")
                    ?: createFlashCleanupIdentity(session, identityPath)
                record.put("identity", identity)
                check(exportPrefs.edit().putString(key, record.toString()).commit()) {
                    "Cannot save flash cleanup identity"
                }
            } else if (readRemoteIdentity(session, identityPath, "flash cleanup identity") != recordedIdentity) return
            unlinkRemoteFile(session, path)
        }
        check(exportPrefs.edit().remove(key).commit()) { "Cannot save flash cleanup progress" }
    }

    private suspend fun readRemoteIdentity(session: UsbSession, path: String, label: String): String? {
        val size = statFileSize(session, path) ?: return null
        check(size == 36L) { "Invalid $label" }
        val bytes = ByteArray(36)
        val handle = openRemoteFile(session, path, label, write = false)
        try {
            check(readRemoteChunk(session, path, handle, bytes.size) { offset, data ->
                data.copyInto(bytes, destinationOffset = offset)
            }) { "Incomplete $label" }
        } finally {
            closeRemoteFileHandle(session, handle, path)
        }
        val identity = bytes.toString(Charsets.US_ASCII)
        check(java.util.UUID.fromString(identity).toString() == identity) { "Invalid $label" }
        return identity
    }

    private suspend fun createFlashCleanupIdentity(session: UsbSession, path: String): String {
        val identity = java.util.UUID.randomUUID().toString()
        val token = identity.toByteArray(Charsets.US_ASCII)
        val staging = "$path.PART"
        val handle = openFileWrite(session, staging, "flash cleanup identity")
        try {
            writeBatchedChecked(session, handle, token, "write flash cleanup identity")
        } finally {
            closeRemoteFileHandle(session, handle, staging)
        }
        check(statFileSize(session, staging) == token.size.toLong() &&
            remoteFileMatches(session, staging, token)) { "Cannot verify the staged flash cleanup identity" }
        val existing = readRemoteIdentity(session, path, "flash cleanup identity")
        if (existing != null) {
            unlinkRemoteFile(session, staging)
            return existing
        }
        renameRemotePath(session, staging, path)
        check(readRemoteIdentity(session, path, "flash cleanup identity") == identity) { "Cannot verify flash cleanup identity" }
        return identity
    }

    private val exportSeqLock = Any()
    private val exportPrefs by lazy {
        appContext.getSharedPreferences("sp404_export_prefs", Context.MODE_PRIVATE)
    }

    companion object {
        private const val FLASH_OWNER_CLEANUP_PREFIX = "flash_owner_cleanup_v1_"
        private const val ZIP_JOURNAL_PREFIX = "zip_publication_v1_"
        private const val ZIP_WARNING_COUNT_KEY = "zip_unverified_count_v1"
        private const val ZIP_STAGE_PREFIX = "404boom_export_"
        private val zipPublicationLock = Mutex()
        private val activeZipDestinations = mutableSetOf<String>()
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val zipRecoveryDispatcher = Dispatchers.IO.limitedParallelism(4)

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
        var fileReplyPending: Boolean = false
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
        recoverFlashCleanup: Boolean = false,
        block: suspend (session: UsbSession) -> Unit
    ): Result<Unit> = usbSessionLock.withLock {
        withContext(Dispatchers.IO) {
            if (recoverFlashCleanup) {
                val pending = exportPrefs.all.filterKeys { it.startsWith(FLASH_OWNER_CLEANUP_PREFIX) }
                if (pending.isNotEmpty()) {
                    // A timed-out file reply belongs to this connection. Reopen before exporting.
                    withTimeoutOrNull(7_000L) {
                        runUsbSession(device) { session -> cleanFlashOwnerFiles(session, pending) }
                    }
                }
            }
            runUsbSession(device, block)
        }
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

            // Keep status polling outside the operation, as in SparkyMK2's exclusive session.
            block(session)
            runCatching { sendRawLocked(session, Sp404UsbProtocol.stopCommand()) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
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
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
        onProgress: (currentPad: Int, totalPads: Int, statusText: String) -> Unit
    ): Result<Unit> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(targetBank in 'A'..'J') { "Invalid bank: $targetBank" }
        require(pads.size == 16) { "Expected 16 pads, got ${pads.size}" }
        require(pads.any { it.pcm.isNotEmpty() }) { "No non-empty pads to export" }
        require(mode != UsbExportTarget.LOCAL_SD_ZIP) { "Use exportLocalZip for offline ZIP export" }

        return withSp404Session(device, recoverFlashCleanup = mode == UsbExportTarget.DIRECT_BANK) { session ->
            if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                val fingerprint = sdFingerprint(targetBank, sdGenre(genreTag), pads, exportStereo)
                val published = exportToUsbSdImport(
                    session, sdCardIdentity(session), "single", fingerprint,
                    targetBank, genreTag, pads, exportStereo, onProgress
                )
                clearSdReceipts(listOf(published.receiptKey))
                onSdBankVerified(targetBank, published.path)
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
        batchExportId: String? = null,
        onSdBankVerified: (Char, String) -> Unit = { _, _ -> },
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

        return withSp404Session(device, recoverFlashCleanup = mode == UsbExportTarget.DIRECT_BANK) { session ->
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

            val sdCard = if (mode == UsbExportTarget.SD_IMPORT_DIR) sdCardIdentity(session) else null
            val sdFingerprints = if (sdCard != null) {
                entries.associate { entry ->
                    entry.bankChar to sdFingerprint(entry.bankChar, sdGenre("${entry.engineTag}_${entry.genreLabel}"),
                        entry.pads, exportStereo)
                }
            } else emptyMap()
            val sdScope = "batch_" + sha256Key(buildString {
                append(projectNum1Based)
                for ((bank, fingerprint) in sdFingerprints.toSortedMap()) append("|$bank:$fingerprint")
                batchExportId?.let { append("|$it") }
            })
            entries.forEachIndexed { batchIdx, entry ->
                kotlin.coroutines.coroutineContext.ensureActive()
                val baseStep = batchIdx * 16
                if (mode == UsbExportTarget.SD_IMPORT_DIR) {
                    val published = exportToUsbSdImport(
                        session, checkNotNull(sdCard), sdScope,
                        sdFingerprints.getValue(entry.bankChar), entry.bankChar,
                        "${entry.engineTag}_${entry.genreLabel}", entry.pads, exportStereo
                    ) { cur, _, text ->
                        onProgress(baseStep + cur, totalPads, "[${batchIdx + 1}/${entries.size}] $text")
                    }
                    onSdBankVerified(entry.bankChar, published.path)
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

    private val _unverifiedZipCount = MutableStateFlow(0)
    val unverifiedZipCount = _unverifiedZipCount.asStateFlow()

    suspend fun dismissUnverifiedZipWarning(): Boolean = zipPublicationLock.withLock {
        val cleared = exportPrefs.edit().remove(ZIP_WARNING_COUNT_KEY).commit()
        if (cleared) _unverifiedZipCount.value = 0
        cleared
    }

    private val zipPermissions =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    suspend fun recoverLocalZipExports() {
        val pending = zipPublicationLock.withLock {
            _unverifiedZipCount.value = exportPrefs.getInt(ZIP_WARNING_COUNT_KEY, 0)
            if (activeZipDestinations.isEmpty()) {
                appContext.cacheDir.listFiles { file ->
                    file.isFile && file.name.startsWith(ZIP_STAGE_PREFIX) && file.extension == "zip"
                }?.forEach { it.delete() }
            }
            exportPrefs.all.filterKeys { it.startsWith(ZIP_JOURNAL_PREFIX) }
        }
        supervisorScope {
            for ((key, value) in pending) {
                if (value is String) launch { recoverZipPublication(key, value) }
            }
        }
    }

    private suspend fun recoverZipPublication(key: String, value: String) {
        val reserved = zipPublicationLock.withLock {
            exportPrefs.getString(key, null) == value && activeZipDestinations.add(key)
        }
        if (!reserved) return
        try {
            val record = JSONObject(value)
            val uri = Uri.parse(record.getString("uri"))
            val actual = withContext(zipRecoveryDispatcher) {
                appContext.contentResolver.openInputStream(uri)?.use(::sha256Stream)
            } ?: return
            zipPublicationLock.withLock {
                if (exportPrefs.getString(key, null) != value) return
                clearZipPublication(key, unverified = actual != record.getString("hash"))
            }
            releaseZipPermissions(uri, record.getInt("newPermissions"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // An unavailable provider leaves the receipt for a later recovery.
        } finally {
            releaseZipDestination(key)
        }
    }

    private suspend fun releaseZipDestination(key: String) {
        withContext(NonCancellable) {
            zipPublicationLock.withLock { activeZipDestinations.remove(key) }
        }
    }

    private fun clearZipPublication(key: String, unverified: Boolean = false) {
        val edit = exportPrefs.edit().remove(key)
        val warningCount = if (unverified) {
            (exportPrefs.getInt(ZIP_WARNING_COUNT_KEY, 0).toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else null
        warningCount?.let { edit.putInt(ZIP_WARNING_COUNT_KEY, it) }
        check(edit.commit()) { "Cannot clear the ZIP publication record" }
        warningCount?.let { _unverifiedZipCount.value = it }
    }

    private fun releaseZipPermissions(uri: Uri, permissions: Int) {
        if (permissions != 0) {
            runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, permissions) }
        }
    }

    suspend fun <T> publishLocalZip(destination: Uri, render: (OutputStream) -> T): T {
        val resolver = appContext.contentResolver
        val key = ZIP_JOURNAL_PREFIX + sha256Key(destination.toString())
        zipPublicationLock.withLock {
            check(!exportPrefs.contains(key)) { "The previous ZIP publication could not be recovered" }
            check(activeZipDestinations.add(key)) { "This ZIP destination is already in use" }
        }
        var temporary: java.io.File? = null
        var newPermissions = 0
        var journaled = false
        try {
            check(resolver.openInputStream(destination)?.use { it.read() == -1 } == true) {
                "Choose a new ZIP file. An existing file will not be replaced."
            }
            val prior = resolver.persistedUriPermissions.firstOrNull { it.uri == destination }
            val priorPermissions =
                (if (prior?.isReadPermission == true) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                (if (prior?.isWritePermission == true) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
            try {
                resolver.takePersistableUriPermission(destination, zipPermissions)
            } catch (failure: SecurityException) {
                throw IllegalStateException("Choose a folder that supports recoverable ZIP exports", failure)
            }
            newPermissions = zipPermissions and priorPermissions.inv()
            val publicationId = java.util.UUID.randomUUID().toString()
            suspend fun saveZipPublication(hash: String) = zipPublicationLock.withLock {
                val record = JSONObject().put("uri", destination.toString())
                    .put("hash", hash).put("newPermissions", newPermissions).put("id", publicationId)
                check(exportPrefs.edit().putString(key, record.toString()).commit()) {
                    "Cannot save the ZIP publication record"
                }
            }
            saveZipPublication("")
            journaled = true

            val stagedFile = java.io.File.createTempFile(ZIP_STAGE_PREFIX, ".zip", appContext.cacheDir)
            temporary = stagedFile
            val result = stagedFile.outputStream().buffered().use(render)
            kotlin.coroutines.coroutineContext.ensureActive()
            val stagedHash = stagedFile.inputStream().use(::sha256Stream)
            check(resolver.openInputStream(destination)?.use { it.read() == -1 } == true) {
                "The destination ZIP changed during export"
            }
            saveZipPublication(stagedHash)

            val output = resolver.openOutputStream(destination, "wt")
                ?: throw IllegalStateException("Cannot open destination URI")
            output.use { out ->
                stagedFile.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                }
            }
            check(resolver.openInputStream(destination)?.use(::sha256Stream) == stagedHash) {
                "The destination ZIP did not match the staged archive"
            }
            zipPublicationLock.withLock { clearZipPublication(key) }
            releaseZipPermissions(destination, newPermissions)
            return result
        } catch (failure: Exception) {
            val resolved = if (journaled) false else {
                releaseZipPermissions(destination, newPermissions)
                discardEmptyZipDocument(destination)
            }
            if (!resolved && failure !is CancellationException) {
                throw IllegalStateException("${failure.message ?: "ZIP export failed"}. Check the destination ZIP.", failure)
            }
            throw failure
        } finally {
            try {
                temporary?.delete()
            } finally {
                releaseZipDestination(key)
            }
        }
    }

    suspend fun discardUnusedZip(destination: Uri): Boolean {
        val key = ZIP_JOURNAL_PREFIX + sha256Key(destination.toString())
        val reserved = zipPublicationLock.withLock {
            !exportPrefs.contains(key) && activeZipDestinations.add(key)
        }
        if (!reserved) return false
        return try {
            discardEmptyZipDocument(destination)
        } finally {
            releaseZipDestination(key)
        }
    }

    private fun discardEmptyZipDocument(destination: Uri): Boolean = runCatching {
        val resolver = appContext.contentResolver
        val empty = resolver.openInputStream(destination)?.use { it.read() == -1 }
        empty == false || (empty == true && DocumentsContract.deleteDocument(resolver, destination))
    }.getOrDefault(false)

    private fun sha256Stream(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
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
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null,
        batchToken: String? = null,
        beforePublish: ((String, Int, Map<String, Long>, Map<String, String>) -> Unit)? = null
    ): Int {
        val activeFormats = formats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        var seq = reserveExportSequenceStart(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        val resolver = appContext.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

        val safeFolderName = folderName.replace(Regex("[/\\\\:*?\"<>|\\x00-\\x1F]"), "_").trim().ifBlank { "404BOOM_KIT" }
        val stagingName = localStageName(batchToken ?: java.util.UUID.randomUUID().toString())
        val kitFolderUri = DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            stagingName
        ) ?: throw IllegalStateException("Cannot create an export staging folder")

        var publicationStarted = false
        try {
            val flagsColumn = DocumentsContract.Document.COLUMN_FLAGS
            resolver.query(kitFolderUri, arrayOf(flagsColumn), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(flagsColumn)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) {
                    check((cursor.getInt(column) and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0) {
                        "This folder provider cannot publish a completed kit. Choose another folder or export ZIP."
                    }
                }
            }

            val writtenSizes = linkedMapOf<String, Long>()
            val writtenHashes = linkedMapOf<String, String>()
            fun writeFile(parent: Uri, mime: String, name: String, content: ByteArray, relativeName: String = name) {
                val file = DocumentsContract.createDocument(resolver, parent, mime, name)
                    ?: throw IllegalStateException("Cannot create $name")
                val output = resolver.openOutputStream(file)
                    ?: throw IllegalStateException("Cannot open $name for writing")
                output.use { it.write(content) }
                val sizeColumn = DocumentsContract.Document.COLUMN_SIZE
                val nameColumn = DocumentsContract.Document.COLUMN_DISPLAY_NAME
                var actualName = name
                resolver.query(file, arrayOf(sizeColumn, nameColumn), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val column = cursor.getColumnIndex(sizeColumn)
                        if (column >= 0 && !cursor.isNull(column)) {
                            check(cursor.getLong(column) == content.size.toLong()) { "Incomplete write for $name" }
                        }
                        val display = cursor.getColumnIndex(nameColumn)
                        if (display >= 0) actualName = cursor.getString(display) ?: name
                    }
                }
                val directory = relativeName.substringBeforeLast('/', "")
                val path = if (directory.isEmpty()) actualName else "$directory/$actualName"
                check(writtenSizes.put(path, content.size.toLong()) == null) { "Duplicate export file $path" }
                writtenHashes[path] = content.inputStream().use(::sha256Stream)
            }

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
                    kotlin.coroutines.coroutineContext.ensureActive()
                    if (pad.pcm.isEmpty()) return@forEachIndexed
                    val fileName = formatExportWavName(engineTag, pad, idx, seq++)
                    val wav = encodePadWav(pad, pads, fmt, exportStereo, shapingConfig, floatCache, idx)
                    val relativeName = if (multiFmt) "${fmt.folderName}/$fileName" else fileName
                    writeFile(targetDirUri, "audio/wav", fileName, wav, relativeName)
                    writtenFiles++
                }
            }

            val readme = buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo,
                groovePattern, swingOverride)
            writeFile(kitFolderUri, "text/plain", "README.txt", readme.toByteArray(Charsets.UTF_8))
            if (groovePattern != null) {
                writeFile(kitFolderUri, "audio/midi", "GROOVE_PATTERN.mid",
                    AsciiGrooveSequencer.exportPatternToMidi(groovePattern, suggestedBpm, swingOverride))
            }
            if (batchToken != null) {
                writeFile(kitFolderUri, "text/plain", localReceiptMarker(batchToken), byteArrayOf(1))
            }
            val existingNames = localDocuments(treeUri, rootDocId).mapTo(mutableSetOf()) { it.name.lowercase(Locale.ROOT) }
            var finalName = safeFolderName
            var suffix = 2
            while (finalName.lowercase(Locale.ROOT) in existingNames) {
                finalName = "$safeFolderName (${suffix++})"
            }

            kotlin.coroutines.coroutineContext.ensureActive()
            beforePublish?.invoke(finalName, writtenFiles, writtenSizes, writtenHashes)
            publicationStarted = true
            val published = try {
                DocumentsContract.renameDocument(resolver, kitFolderUri, finalName)
            } catch (failure: UnsupportedOperationException) {
                publicationStarted = false
                throw IllegalStateException("This folder provider cannot publish the kit", failure)
            } catch (failure: Exception) {
                // A provider may have applied the rename before losing its reply.
                throw IllegalStateException("Cannot confirm folder publication for $finalName", failure)
            }
            if (published == null) {
                publicationStarted = false
                throw IllegalStateException("Cannot publish folder $finalName")
            }
            if (batchToken == null) {
                val publishedId = DocumentsContract.getDocumentId(published)
                val documents = localDocuments(treeUri, publishedId).associateBy { it.name }
                verifyPublishedLocalBank(treeUri, finalName, documents, writtenSizes, writtenHashes)
            }
            return writtenFiles
        } finally {
            if (!publicationStarted) runCatching { DocumentsContract.deleteDocument(resolver, kitFolderUri) }
        }
    }

    suspend fun exportBatchUnzippedToTreeUri(
        treeUri: Uri,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>,
        exportStereo: Boolean = false,
        groovePattern: GroovePattern? = null,
        swingOverride: Int? = null,
        batchExportId: String? = null
    ): Int {
        val resolver = appContext.contentResolver
        val root = DocumentsContract.getTreeDocumentId(treeUri)
        val operation = sha256Key(buildString {
            fun field(value: Any?) {
                val encoded = value?.toString().orEmpty()
                append(encoded.length).append(':').append(encoded)
            }
            field(treeUri)
            field(projectNum1Based)
            field(formats.map { it.name }.sorted())
            field(exportStereo)
            for (entry in entries.sortedBy { it.bankChar }) {
                field(sdFingerprint(entry.bankChar, entry.genreLabel, entry.pads, exportStereo))
                field(entry.engineTag)
                field(entry.seedHex)
                field(entry.suggestedBpm)
                field(entry.shapingConfig)
                field(entry.groovePattern ?: groovePattern)
                field(swingOverride.takeIf { entry.groovePattern == null })
                for (pad in entry.pads) {
                    field(pad.name)
                    field(pad.muteGroup)
                    field(pad.preserveRenderedAudio)
                    field(PadPatchStorage.encode(pad))
                }
            }
            batchExportId?.let { field(it) }
        })
        var total = 0
        val completed = mutableListOf<Char>()
        for (entry in entries) {
            val receiptKey = "local_batch_v1_${operation}_${entry.bankChar}"
            try {
                val saved = exportPrefs.getString(receiptKey, null)?.let(::parseLocalBankReceipt)
                if (saved != null) {
                    if (publishedLocalBankMarker(treeUri, root, saved) != null) {
                        completed.add(entry.bankChar)
                        total += saved.wavCount
                        continue
                    }
                    localDocuments(treeUri, root).firstOrNull { it.name == localStageName(saved.token) }?.let { stage ->
                        check(stage.isDirectory && DocumentsContract.deleteDocument(resolver, stage.uri(treeUri))) {
                            "Cannot remove the incomplete staging folder"
                        }
                    }
                }
                val cleanGenre = entry.genreLabel.replace(Regex("[^A-Za-z0-9_-]"), "").take(12).ifEmpty { "KIT" }
                val folder = "PRJ%02d_BANK_${entry.bankChar}_${entry.engineTag}_${cleanGenre}_${entry.seedHex}"
                    .format(Locale.ROOT, projectNum1Based)
                val token = java.util.UUID.randomUUID().toString()
                var receipt = LocalBankReceipt(token)
                saveLocalBankReceipt(receiptKey, receipt)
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
                    swingOverride = swingOverride.takeIf { entry.groovePattern == null },
                    batchToken = token,
                    beforePublish = { name, count, sizes, hashes ->
                        receipt = LocalBankReceipt(token, name, count, sizes, hashes)
                        saveLocalBankReceipt(receiptKey, receipt)
                    }
                )
                check(publishedLocalBankMarker(treeUri, root, receipt) != null) { "Cannot confirm the published folder" }
                completed.add(entry.bankChar)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val savedBanks = completed.joinToString(", ").ifEmpty { "none" }
                throw IllegalStateException("Bank ${entry.bankChar}: ${failure.message}. Published banks: $savedBanks.", failure)
            }
        }
        return total
    }

    private data class LocalDocument(val id: String, val name: String, val isDirectory: Boolean, val size: Long?) {
        fun uri(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    private data class LocalBankReceipt(
        val token: String,
        val finalName: String? = null,
        val wavCount: Int = 0,
        val sizes: Map<String, Long> = emptyMap(),
        val hashes: Map<String, String> = emptyMap()
    )

    private fun localStageName(token: String) = ".404boom_$token.part"
    private fun localReceiptMarker(token: String) = ".404boom_${token}_receipt.txt"

    private fun localDocuments(tree: Uri, parent: String): List<LocalDocument> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE)
        val cursor = appContext.contentResolver.query(uri, projection, null, null, null)
            ?: throw IllegalStateException("Cannot list the selected export directory")
        return cursor.use {
            val id = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val name = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mime = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val size = it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            buildList {
                while (it.moveToNext()) {
                    add(LocalDocument(it.getString(id), it.getString(name),
                        it.getString(mime) == DocumentsContract.Document.MIME_TYPE_DIR,
                        if (size < 0 || it.isNull(size)) null else it.getLong(size)))
                }
            }
        }
    }

    private fun saveLocalBankReceipt(key: String, receipt: LocalBankReceipt) {
        val sizes = JSONObject()
        for ((path, size) in receipt.sizes) sizes.put(path, size)
        val record = JSONObject().put("token", receipt.token).put("name", receipt.finalName)
            .put("count", receipt.wavCount).put("sizes", sizes).put("hashes", JSONObject(receipt.hashes))
        check(exportPrefs.edit().putString(key, record.toString()).commit()) { "Cannot save the folder export receipt" }
    }

    private fun parseLocalBankReceipt(raw: String): LocalBankReceipt {
        val record = JSONObject(raw)
        val token = record.getString("token")
        require(java.util.UUID.fromString(token).toString() == token)
        val sizes = record.getJSONObject("sizes")
        val hashes = record.optJSONObject("hashes")
        return LocalBankReceipt(token, record.optString("name").ifEmpty { null }, record.getInt("count"),
            sizes.keys().asSequence().associateWith { sizes.getLong(it) },
            hashes?.let { json -> json.keys().asSequence().associateWith { json.getString(it) } }.orEmpty())
    }

    private suspend fun publishedLocalBankMarker(tree: Uri, root: String, receipt: LocalBankReceipt): Uri? {
        val expected = receipt.finalName ?: return null
        val folders = localDocuments(tree, root).filter { it.name == expected || it.name.startsWith("$expected (") }
        for (folder in folders.filter { it.isDirectory }) {
            val documents = localDocuments(tree, folder.id).associateBy { it.name }
            val marker = documents[localReceiptMarker(receipt.token)] ?: continue
            verifyPublishedLocalBank(tree, folder.name, documents, receipt.sizes, receipt.hashes)
            return marker.uri(tree)
        }
        check(folders.none { it.name == expected }) { "Cannot verify existing export folder $expected" }
        return null
    }

    private suspend fun verifyPublishedLocalBank(
        tree: Uri,
        folderName: String,
        documents: Map<String, LocalDocument>,
        sizes: Map<String, Long>,
        hashes: Map<String, String>
    ) {
        check(hashes.isNotEmpty() && hashes.keys == sizes.keys) {
            "Cannot verify the contents of export $folderName. Keep the source and choose a fresh destination."
        }
        val subdirectories = mutableMapOf<String, Map<String, LocalDocument>>()
        for ((relative, size) in sizes) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val parent = relative.substringBefore('/', "")
            val name = relative.substringAfterLast('/')
            val siblings = if (parent.isEmpty()) documents else subdirectories.getOrPut(parent) {
                val directory = checkNotNull(documents[parent]?.takeIf { it.isDirectory }) {
                    "Published folder changed: $folderName"
                }
                localDocuments(tree, directory.id).associateBy { it.name }
            }
            val file = siblings[name]
            check(file != null && !file.isDirectory && (file.size == null || file.size == size)) {
                "Published file changed: $folderName/$relative"
            }
            val actualHash = appContext.contentResolver.openInputStream(file.uri(tree))?.use(::sha256Stream)
            check(actualHash == hashes.getValue(relative)) {
                "Published file contents changed: $folderName/$relative"
            }
        }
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

    data class PulledSmpBank(val pads: List<KitPad>, val rejectedPadNumbers: List<Int>)

    /**
     * Pulls an SP-404MKII SD card bank (`BANK1-01.SMP..BANK1-16.SMP` inside `/EXPORT/PROJECT_XX/SMPL`
     * or a selected folder) via Storage Access Framework and decodes `RFWV` audio into 16 [KitPad]s.
     */
    suspend fun pullProjectSmpBankFromTreeUri(treeUri: Uri, bankChar: Char, maxPcmBytes: Int): PulledSmpBank {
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

        val rejectedPads = mutableListOf<Int>()
        var remainingPcmBytes = maxPcmBytes
        val pads = (0 until 16).map { padIdx ->
            kotlin.coroutines.coroutineContext.ensureActive()
            val fileUri = foundFiles[padIdx]
            val bytes = fileUri?.let { uri ->
                try {
                    resolver.openInputStream(uri)?.use { stream ->
                        PcmStorageIo.readBoundedBytes(stream, 16 * 1024 * 1024)
                    }
                } catch (_: java.io.IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            val parsed = bytes?.let { Sp404UsbProtocol.parseRfwvSmp(it, remainingPcmBytes) }
            if (parsed == null) {
                if (fileUri != null) rejectedPads.add(padIdx + 1)
                KitPad(padIndex = padIdx, name = "---", pcm = ShortArray(0))
            } else {
                val stereoPcm = parsed.pcm.takeIf { parsed.channels == 2 }
                val monoPcm = stereoPcm?.let { interleaved ->
                    ShortArray(interleaved.size / 2) { frame ->
                        ((interleaved[frame * 2].toInt() + interleaved[frame * 2 + 1].toInt()) / 2).toShort()
                    }
                } ?: parsed.pcm
                remainingPcmBytes -= (monoPcm.size + (stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
                KitPad(
                    padIndex = padIdx,
                    name = "SP_${bankChar}%02d".format(Locale.ROOT, padIdx + 1),
                    pcm = monoPcm,
                    stereoPcm = stereoPcm
                )
            }
        }
        return PulledSmpBank(pads, rejectedPads)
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
        val settings7D = readProjectSettings(session, targetProj0)
        val protectedBanks = banksToCheck.filter { bank ->
            Sp404UsbProtocol.isBankProtectedIn7D(settings7D, bank - 'A')
        }
        if (protectedBanks.isNotEmpty()) {
            throw IllegalStateException("BANK ${protectedBanks.joinToString(",")} PROTECTED ON SP-404")
        }
    }

    private suspend fun readProjectSettings(session: UsbSession, targetProj0: Int): ByteArray {
        fun matchesSettings(p: ByteArray) =
            p.size >= Sp404UsbProtocol.PROJECT_SETTINGS_LEN &&
                p[0] == Sp404UsbProtocol.REPLY_PROJECT_SETTINGS &&
                (p[1].toInt() and 0xFF) == targetProj0
        session.framer.discardControl(::matchesSettings)
        sendRawLocked(session, Sp404UsbProtocol.projectSettingsRequest(targetProj0))
        return awaitControlReply(session, timeoutMs = 3000L, ::matchesSettings)
            ?: throw IllegalStateException("Timeout reading SP-404MKII project settings")
    }

    private suspend fun readFlashBankTempo(session: UsbSession, project: Int, bank: Int): Int {
        requireActiveFlashProject(session, project)
        val settings = readProjectSettings(session, project)
        requireActiveFlashProject(session, project)
        return checkNotNull(Sp404UsbProtocol.bankTempoHundredthsIn7D(settings, bank))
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

    private suspend fun requireActiveFlashProject(session: UsbSession, expected: Int) {
        val active = queryCurrentProject(session)
        check(active == expected) {
            "SP-404MKII switched from project ${expected + 1} to ${active + 1}. Export stopped."
        }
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
        session: UsbSession, bank: Char, offset: Int, path: String, block: ByteArray, receipt: FlashReceipt,
        requirePublishedMetadata: Boolean = false
    ): Boolean {
        val label = "$bank${offset + 1}"
        val metadata = checkNotNull(Sp404UsbProtocol.parsePadBlockMetadata(block)) { "Invalid pad $label" }
        val attempt = receipt.attempts[offset]
        val size = statFileSize(session, path)
        val confirmed = requirePublishedMetadata || offset in receipt.confirmed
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

        val tempo = suggestedBpm.coerceIn(40, 200)
        val tempoHundredths = tempo * 100
        // Preflight above (or at batch start) has already verified each confirmed pad on the device.
        if (receipt.completedBpm == tempo &&
            pads.indices.all { pads[it].pcm.isEmpty() || it in receipt.confirmed } &&
            readFlashBankTempo(session, targetProj0, bankIdx) == tempoHundredths
        ) {
            onProgress(16, 16, "BANK $bankChar ALREADY VERIFIED")
            return
        }

        val committedPads = mutableListOf<Int>()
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
            var importStarted = false
            var importEnded = false
            try {
                requireActiveFlashProject(session, targetProj0)
                importStarted = true
                sendRawLocked(session, Sp404UsbProtocol.importBegin())
                delay(20)
                requireActiveFlashProject(session, targetProj0)
                val liveBlock = readFlashPad(session, bankChar, padOffset)
                val alreadyPublished = checkFlashPadTarget(session, bankChar, padOffset, samplePath, liveBlock, receipt)
                val attempt = receipt.attempts.getOrPut(padOffset) {
                    val token = java.util.UUID.randomUUID().toString()
                    FlashPadAttempt(liveBlock.copyOf(Sp404UsbProtocol.PAD_BLOCK_WRITE_LEN), flashStagingPath(samplePath, token))
                }
                saveFlashReceipt(target, receipt)
                ensureFlashOwner(session, target, receipt)
                if (!alreadyPublished) {
                    requireActiveFlashProject(session, targetProj0)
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
                                        if (session.fileRepliesReliable && !session.fileReplyPending) {
                                            closeWrittenFileChecked(session, handle, "cleanup close $bankChar${padOffset + 1}", timeoutMs = 1500L)
                                        } else {
                                            session.writeMutex.withLock {
                                                sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(handle))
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

                    requireActiveFlashProject(session, targetProj0)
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
                    requireActiveFlashProject(session, targetProj0)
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
                requireActiveFlashProject(session, targetProj0)
                session.framer.discardControl(::matchesCommit)
                sendRawLocked(session, Sp404UsbProtocol.importCommit(padId))
                val commitReply = awaitControlReply(session, timeoutMs = 3000L, ::matchesCommit)
                    ?: throw IllegalStateException("Timeout committing pad $bankChar${padOffset + 1}")
                if (commitReply[3] != 0.toByte()) {
                    throw IllegalStateException("Commit refused (code ${commitReply[3].toInt() and 0xFF}) on $bankChar${padOffset + 1}")
                }
                sendRawLocked(session, Sp404UsbProtocol.importEnd())
                importEnded = true
                // The sampler can acknowledge an edit before sending its separate error frame.
                awaitControlReply(session, timeoutMs = 250L) { false }
                requireActiveFlashProject(session, targetProj0)
                val publishedBlock = readFlashPad(session, bankChar, padOffset)
                checkFlashPadTarget(session, bankChar, padOffset, samplePath, publishedBlock, receipt,
                    requirePublishedMetadata = true)
                requireActiveFlashProject(session, targetProj0)
                committedPads.add(padOffset)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                throw IllegalStateException("Bank $bankChar confirmed pads ${receipt.confirmed.sorted().map { it + 1 }}. ${failure.message}", failure)
            } finally {
                if (importStarted && !importEnded) {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(2800L) {
                            runCatching { sendRawLocked(session, Sp404UsbProtocol.importEnd()) }
                        }
                    }
                }
            }
        }

        // Auto-set Bank Tempo (0x21 + bankIdx = BPM * 100) and select target bank/pad
        val tempoParamId = Sp404UsbProtocol.BANK_TEMPO_BASE + bankIdx
        try {
            requireActiveFlashProject(session, targetProj0)
            setGlobalParamChecked(session, tempoParamId, tempoHundredths)
            requireActiveFlashProject(session, targetProj0)
            setGlobalParamChecked(session, Sp404UsbProtocol.PARAM_SELECTED_BANK, bankIdx)
            requireActiveFlashProject(session, targetProj0)
            setGlobalParamChecked(session, Sp404UsbProtocol.PARAM_SELECTED_PAD, 0)
            if (committedPads.isNotEmpty()) awaitControlReply(session, timeoutMs = 250L) { false }
            check(readFlashBankTempo(session, targetProj0, bankIdx) == tempoHundredths) {
                "SP-404 did not retain the requested bank tempo"
            }
            receipt.confirmed.addAll(committedPads)
            receipt.completedBpm = tempo
            saveFlashReceipt(target, receipt)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw IllegalStateException(
                "Bank $bankChar could not be finalized. Retry to verify the import. ${failure.message}", failure
            )
        }
    }

    private suspend fun exportToUsbSdImport(
        session: UsbSession,
        card: String,
        operationScope: String,
        fingerprint: String,
        bankChar: Char,
        genreTag: String,
        pads: List<KitPad>,
        exportStereo: Boolean = false,
        onProgress: (Int, Int, String) -> Unit
    ): PublishedSdBank {
        val cleanGenre = sdGenre(genreTag)
        check(readSdCardIdentity(session) == card) { "SD card changed during export" }
        val stageKey = "sd_stage_v3_$card"
        val receiptPrefix = "sd_receipt_v4_${card}_"
        val receiptSuffix = "${operationScope}_$fingerprint"
        val receiptKey = receiptPrefix + receiptSuffix
        val legacyStageKeys = exportPrefs.all.keys.filter {
            it.startsWith("sd_stage_v2_") && it.endsWith("_$card")
        }.sorted()
        for (pendingKey in listOf(stageKey) + legacyStageKeys) {
            val saved = exportPrefs.getString(pendingKey, null) ?: continue
            check(readSdCardIdentity(session) == card) { "SD card changed during recovery" }
            val pendingReceiptPrefix = if (pendingKey == stageKey) receiptPrefix else {
                val device = pendingKey.removePrefix("sd_stage_v2_").removeSuffix("_$card")
                "sd_receipt_v3_${device}_${card}_"
            }
            val record = JSONObject(saved)
            val oldPath = record.getString("path")
            val files = record.getJSONArray("files")
            check(Regex("/404BOOM_STAGE_[0-9a-f]{32}").matches(oldPath))
            val destination = record.optString("destination").takeIf { it.isNotEmpty() }
            val oldReceiptKey = record.optString("receiptKey").takeIf { it.isNotEmpty() }
            if (destination != null) {
                require(isSdExportDirectory(destination) &&
                    destination.endsWith(oldPath.substringAfterLast('_')) &&
                    oldReceiptKey != null && oldReceiptKey.startsWith(pendingReceiptPrefix))
            }
            val old = SdStage(oldPath, destination = destination, receiptKey = oldReceiptKey)
            for (index in 0 until files.length()) {
                val name = files.getString(index)
                check(Regex("[0-9]{2}_[a-zA-Z0-9_-]{1,16}\\.wav").matches(name))
                old.files.add("$oldPath/$name")
            }
            if (destination != null && statFileSize(session, destination) != null) {
                check(statFileSize(session, oldPath) == null) { "Conflicting SD export directories" }
                saveSdReceipt(checkNotNull(oldReceiptKey), destination)
            } else {
                removeSdStage(session, old)
            }
            saveSdStage(pendingKey, null)
        }

        val legacyReceiptSuffix = "_${card}_$receiptSuffix"
        val legacyReceipts = exportPrefs.all.keys.filter {
            it.startsWith("sd_receipt_v3_") && it.endsWith(legacyReceiptSuffix)
        }.sorted()
        for (key in listOf(receiptKey) + legacyReceipts) {
            val previous = exportPrefs.getString(key, null) ?: continue
            require(isSdExportDirectory(previous))
            if (statFileSize(session, previous) != null &&
                publishedSdBankMismatch(session, card, previous, pads, exportStereo) == null
            ) {
                if (key != receiptKey) {
                    check(exportPrefs.edit().putString(receiptKey, previous).remove(key).commit()) {
                        "Cannot migrate the SD export receipt"
                    }
                }
                onProgress(16, 16, "SD/IMPORT BANK $bankChar ALREADY SAVED")
                return PublishedSdBank(receiptKey, previous)
            }
            clearSdReceipts(listOf(key))
        }
        val token = java.util.UUID.randomUUID().toString().replace("-", "")
        val dirPath = "/IMPORT/KIT_${bankChar}_${cleanGenre}_$token"
        val stage = SdStage("/404BOOM_STAGE_$token")
        ensureDirAllowExists(session, "/IMPORT")
        check(statFileSize(session, stage.path) == null) { "SD staging path is already in use" }
        saveSdStage(stageKey, stage)
        var publicationStarted = false
        try {
            ensureDirAllowExists(session, stage.path, allowExisting = false)
            for (i in 0 until 16) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val pad = pads[i]
                if (pad.pcm.isEmpty()) continue
                onProgress(i + 1, 16, "SD/IMPORT ${i + 1}/16 ${pad.name}")
                val (pcmData, channels) = pad.resolvedPcm(exportStereo)
                val wavBytes = Sp404UsbProtocol.pcmToStandardWav(pcmData, channels = channels)
                val filePath = "${stage.path}/${sdWavName(i, pad)}"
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
                                    if (session.fileRepliesReliable && !session.fileReplyPending) {
                                        closeWrittenFileChecked(session, handle, "SD cleanup close $filePath", timeoutMs = 1500L)
                                    } else {
                                        session.writeMutex.withLock {
                                            sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(handle))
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
            check(readSdCardIdentity(session) == card) { "SD card changed during export" }
            check(statFileSize(session, dirPath) == null) { "SD import directory is already in use" }
            saveSdStage(stageKey, stage.copy(destination = dirPath, receiptKey = receiptKey))
            publicationStarted = true
            renameRemotePath(session, stage.path, dirPath)
            val mismatch = publishedSdBankMismatch(session, card, dirPath, pads, exportStereo)
            check(mismatch == null) { "SD export verification failed at $mismatch. Retry to write a new folder." }
            saveSdReceipt(receiptKey, dirPath)
            saveSdStage(stageKey, null)
            return PublishedSdBank(receiptKey, dirPath)
        } finally {
            if (!publicationStarted && session.fileRepliesReliable && !session.fileReplyPending) {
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

    private suspend fun publishedSdBankMismatch(
        session: UsbSession,
        card: String,
        directory: String,
        pads: List<KitPad>,
        stereo: Boolean
    ): String? {
        check(readSdCardIdentity(session) == card) { "SD card changed before verification" }
        for ((index, pad) in pads.withIndex()) {
            if (pad.pcm.isEmpty()) continue
            val (pcm, channels) = pad.resolvedPcm(stereo)
            val wav = Sp404UsbProtocol.pcmToStandardWav(pcm, channels = channels)
            val path = "$directory/${sdWavName(index, pad)}"
            if (statFileSize(session, path) != wav.size.toLong() || !remoteFileMatches(session, path, wav)) {
                check(readSdCardIdentity(session) == card) { "SD card changed during verification" }
                return path
            }
        }
        check(readSdCardIdentity(session) == card) { "SD card changed during verification" }
        return null
    }

    private val sdCardIdPath = "/404BOOM_CARD.ID"
    private val sdCardIdStagingPath = "/404BOOM_CARD.ID.PART"

    private suspend fun sdCardIdentity(session: UsbSession): String {
        readSdCardIdentity(session)?.let { id ->
            if (statFileSize(session, sdCardIdStagingPath) != null) unlinkRemoteFile(session, sdCardIdStagingPath)
            return id
        }

        val token = java.util.UUID.randomUUID().toString().toByteArray(Charsets.US_ASCII)
        val handle = openFileWrite(session, sdCardIdStagingPath, "SD card identifier")
        try {
            writeBatchedChecked(session, handle, token, "Write SD card identifier")
        } finally {
            closeRemoteFileHandle(session, handle, sdCardIdStagingPath)
        }
        check(statFileSize(session, sdCardIdStagingPath) == token.size.toLong() &&
            remoteFileMatches(session, sdCardIdStagingPath, token)) { "Cannot verify the staged SD card identifier" }
        if (statFileSize(session, sdCardIdPath) == null) {
            renameRemotePath(session, sdCardIdStagingPath, sdCardIdPath)
        } else {
            unlinkRemoteFile(session, sdCardIdStagingPath)
        }
        return checkNotNull(readSdCardIdentity(session)) { "Cannot verify the SD card identifier" }
    }

    private suspend fun readSdCardIdentity(session: UsbSession): String? =
        readRemoteIdentity(session, sdCardIdPath, "SD card identifier")

    private fun sdWavName(index: Int, pad: KitPad): String {
        val name = pad.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(16).ifBlank { "pad" }
        return "%02d_%s.wav".format(Locale.ROOT, index + 1, name)
    }

    private fun isSdExportDirectory(path: String): Boolean =
        Regex("/IMPORT/KIT_[A-J]_[a-zA-Z0-9]{1,10}_[0-9a-f]{32}").matches(path)

    private fun sdGenre(tag: String): String =
        tag.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }

    private fun sha256Key(value: String): String =
        Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun sdFingerprint(bank: Char, genre: String, pads: List<KitPad>, stereo: Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("$bank:$genre\n".toByteArray(Charsets.US_ASCII))
        val metadata = ByteBuffer.allocate(8)
        for ((index, pad) in pads.withIndex()) {
            if (pad.pcm.isEmpty()) continue
            val (pcm, channels) = pad.resolvedPcm(stereo)
            digest.update(sdWavName(index, pad).toByteArray(Charsets.US_ASCII))
            digest.update(0.toByte())
            metadata.clear()
            metadata.putInt(channels).putInt(pcm.size)
            digest.update(metadata.array())
            digest.update(Sp404UsbProtocol.pcmToBigEndianBytes(pcm))
        }
        return Base64.encodeToString(digest.digest(), Base64.URL_SAFE or Base64.NO_WRAP)
    }

    private fun saveSdReceipt(key: String, destination: String) {
        check(exportPrefs.edit().putString(key, destination).commit()) { "Cannot save the SD export result" }
    }

    private fun clearSdReceipts(keys: List<String>) {
        val edit = exportPrefs.edit()
        keys.forEach { edit.remove(it) }
        check(edit.commit()) { "Cannot clear the SD export receipts" }
    }

    private fun saveSdStage(key: String, stage: SdStage?) {
        val edit = exportPrefs.edit()
        if (stage == null) {
            edit.remove(key)
        } else {
            val record = JSONObject().put("path", stage.path)
                .put("files", JSONArray(stage.files.map { it.substringAfterLast('/') }))
                .put("destination", stage.destination)
                .put("receiptKey", stage.receiptKey)
            edit.putString(key, record.toString())
        }
        check(edit.commit()) { "Cannot save the SD export receipt" }
    }

    private suspend fun removeSdStage(session: UsbSession, stage: SdStage) {
        if (statFileSize(session, stage.path) == null) return
        for (file in stage.files) unlinkRemoteFile(session, file)
        remotePathCommand(session, "rmdir ${stage.path}", allowMissing = true) {
            Sp404UsbProtocol.fileRmdir(stage.path)
        }
    }

    private suspend fun unlinkRemoteFile(session: UsbSession, path: String) =
        remotePathCommand(session, "unlink $path", allowMissing = true) { Sp404UsbProtocol.fileUnlink(path) }

    private suspend fun renameRemotePath(session: UsbSession, from: String, to: String) =
        remotePathCommand(session, "rename $from to $to") { Sp404UsbProtocol.fileRename(from, to) }

    private suspend fun remotePathCommand(
        session: UsbSession, operation: String, allowMissing: Boolean = false,
        frame: () -> ByteArray
    ) {
        session.framer.clearFileReplies()
        sendRawLocked(session, frame())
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
        val frame = Sp404UsbProtocol.setGlobalParam(paramId, value)
        val expectedEcho = frame.copyOfRange(16, frame.size)
        fun matches(p: ByteArray) = p.contentEquals(expectedEcho)
        session.framer.discardControl(::matches)
        sendRawLocked(session, frame)
        awaitControlReply(session, timeoutMs = 3000L, ::matches)
            ?: throw IllegalStateException("Timeout setting SP-404 parameter 0x%02X".format(paramId))
        throwIfDeviceError(session.framer, "set parameter 0x%02X".format(paramId))
    }

    private suspend fun ensureDirAllowExists(session: UsbSession, remotePath: String, allowExisting: Boolean = true) {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileMkdir(remotePath))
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
        val frame = if (write) Sp404UsbProtocol.fileOpenWrite(remotePath)
        else Sp404UsbProtocol.fileOpenRead(remotePath)
        sendRawLocked(session, frame)
        val reply = awaitFileStatusChecked(session, "open $label", timeoutMs = 5000L)
        // Handles are opaque signed values. Only -1 signals an open failure.
        if (reply.result == Sp404UsbProtocol.FILE_ERROR_RESULT) {
            throw IllegalStateException(
                "Cannot open $label (${Sp404UsbProtocol.errnoMessage(reply.extra)}; check SD card / bank protect)"
            )
        }
        return reply.result
    }

    private suspend fun seekFileChecked(session: UsbSession, handle: Int, offset: Int, label: String) {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileSeek(handle, offset))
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
                sendRawLocked(session, Sp404UsbProtocol.fileWrite(handle, chunk, isLast))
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
        sendRawLocked(session, Sp404UsbProtocol.fileClose(handle))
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
                    var matches = true
                    val complete = readRemoteChunk(session, path, handle, count) { read, data ->
                        if (matches && data.indices.any { data[it] != expected[offset + read + it] }) matches = false
                    }
                    if (!complete || !matches) return false
                    offset += count
                }
            }
            true
        } finally {
            closeRemoteFileHandle(session, handle, path)
        }
    }

    private suspend fun closeRemoteFileHandle(session: UsbSession, handle: Int, path: String) {
        withContext(NonCancellable) {
            if (session.fileRepliesReliable && !session.fileReplyPending) {
                closeWrittenFileChecked(session, handle, "close file handle for $path", timeoutMs = 5000L)
            } else {
                runCatching {
                    session.writeMutex.withLock {
                        sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(handle))
                    }
                }
            }
        }
    }

    private suspend fun readRemoteChunk(
        session: UsbSession, path: String, handle: Int, count: Int,
        onData: (Int, ByteArray) -> Unit
    ): Boolean {
        var read = 0
        try {
            session.framer.clearFileReplies()
            sendRawLocked(session, Sp404UsbProtocol.fileRead(handle, count))
            while (true) {
                when (val reply = readFileReply(session, "read $path", timeoutMs = 5000L)) {
                    is Sp404UsbProtocol.FileApiReply.Data -> {
                        check(reply.handle == handle && reply.data.size <= count - read &&
                            (reply.isLast || reply.data.isNotEmpty())) { "Unexpected data while reading $path" }
                        onData(read, reply.data)
                        read += reply.data.size
                        if (reply.isLast) return read == count
                    }
                    is Sp404UsbProtocol.FileApiReply.Status -> {
                        check(reply.result >= 0) { "Read failed for $path: ${Sp404UsbProtocol.errnoMessage(reply.extra)}" }
                        return read == count
                    }
                }
            }
        } catch (failure: Exception) {
            session.fileRepliesReliable = false
            throw failure
        } finally {
            session.fileReplyPending = false
        }
    }

    private suspend fun statFileSize(session: UsbSession, remotePath: String): Long? {
        session.framer.clearFileReplies()
        sendRawLocked(session, Sp404UsbProtocol.fileStat(remotePath))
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
        if (isFile) session.fileReplyPending = true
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
            is Sp404UsbProtocol.FileApiReply.Data -> {
                session.fileRepliesReliable = false
                throw IllegalStateException("Unexpected data packet instead of status for $operation")
            }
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
        session.fileReplyPending = false
    }

    private suspend fun readFileReply(
        session: UsbSession, operation: String, timeoutMs: Long
    ): Sp404UsbProtocol.FileApiReply {
        fun pollFileReply(): Sp404UsbProtocol.FileApiReply? {
            throwIfDeviceError(session.framer, operation)
            // File commands are serialized. The header tag is not a transaction identifier.
            return session.framer.pollFileReply()
        }
        pollFileReply()?.let { return it }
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
                pollFileReply()?.let { return it }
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
        private val fileReplyQueue = ArrayDeque<Sp404UsbProtocol.FileApiReply>()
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
                    (pos + 1 < rawLen && raw[pos + 1] != Sp404UsbProtocol.ADDR_DEVICE)
                ) {
                    pos++
                    continue
                }
                if (pos + 4 > rawLen) break
                val channel = raw[pos + 3]
                // The destination is consistent on the file channel, but varies on control replies.
                if (channel != Sp404UsbProtocol.CH_CONTROL &&
                    (channel != Sp404UsbProtocol.CH_FILE || raw[pos + 2] != Sp404UsbProtocol.ADDR_HOST)
                ) {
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
                            if (fileReplyQueue.size == 128) fileReplyQueue.removeFirst()
                            fileReplyQueue.addLast(it)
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

        fun pollFileReply(): Sp404UsbProtocol.FileApiReply? = synchronized(queueLock) {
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
