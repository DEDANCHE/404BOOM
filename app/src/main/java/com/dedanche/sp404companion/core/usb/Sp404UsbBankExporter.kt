package com.dedanche.sp404companion.core.usb

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import com.dedanche.sp404companion.core.audio.GrooveTempo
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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

private typealias UsbSession = Sp404UsbTransport.UsbSession

class Sp404UsbBankExporter(context: Context) : Sp404UsbBackend {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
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
        val currentRecord = exportPrefs.getString(currentKey, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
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
            val parsed = runCatching {
                val rec = JSONObject(value)
                val cand = receipt.copy(attempts = mutableMapOf(), confirmed = mutableSetOf())
                restoreFlashAttempts(target, cand, rec)
                rec to cand
            }.getOrNull() ?: continue
            val (record, candidate) = parsed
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
            digest.update(pad.muteGroup.coerceIn(0, Sp404UsbProtocol.MAX_MUTE_GROUP).toByte())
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

    private val exportPrefs by lazy {
        appContext.getSharedPreferences("sp404_export_prefs", Context.MODE_PRIVATE)
    }
    private val localZipExporter by lazy {
        Sp404LocalZipExporter(appContext, exportPrefs, ::reserveExportSequenceStart)
    }
    private val safFolderExporter by lazy {
        Sp404SafFolderExporter(appContext, exportPrefs, ::reserveExportSequenceStart, localZipExporter, ::sdFingerprint)
    }
    private val transport by lazy {
        Sp404UsbTransport(usbManager, exportPrefs, ::cleanFlashOwnerFiles)
    }

    companion object {
        private val exportSeqLock = Any()
        private const val FLASH_OWNER_CLEANUP_PREFIX = Sp404UsbTransport.FLASH_OWNER_CLEANUP_PREFIX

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
            val last = Math.addExact(previous, count.toLong())
            check(exportPrefs.edit().putLong("export_wav_seq", last).commit()) {
                "Cannot reserve WAV export numbers"
            }
            return previous + 1L
        }
    }


    fun findSp404Device(): UsbDevice? = transport.findSp404Device()
    fun hasPermission(device: UsbDevice): Boolean = transport.hasPermission(device)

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

    override suspend fun exportPatternBin(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        slotIndex: Int,
        patternBytes: ByteArray,
        allowOverwrite: Boolean
    ): Result<Unit> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return exportPatternBin(usb, projectNum1Based, slotIndex, patternBytes, allowOverwrite)
    }

    override suspend fun importPatternBin(
        device: UsbSamplerDevice,
        projectNum1Based: Int,
        slotIndex: Int,
        maxBytes: Int
    ): Result<ByteArray> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return importPatternBin(usb, projectNum1Based, slotIndex, maxBytes)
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
        onSdBankVerified: (Char, String) -> Unit,
        onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> {
        val usb = resolveUsbDevice(device) ?: return Result.failure(IllegalStateException("USB DEVICE DISCONNECTED"))
        return exportBank(
            usb, projectNum1Based, targetBank, pads, mode, busFxMode, is808Kit,
            suggestedBpm, genreTag, exportStereo, onSdBankVerified, onProgress
        )
    }

    private suspend fun withSp404Session(
        device: UsbDevice,
        recoverFlashCleanup: Boolean = false,
        block: suspend (session: UsbSession) -> Unit
    ): Result<Unit> = transport.withSp404Session(device, recoverFlashCleanup, block)

    private suspend fun unlinkRemoteFile(session: UsbSession, path: String) = transport.unlinkRemoteFile(session, path)
    private suspend fun renameRemotePath(session: UsbSession, from: String, to: String) = transport.renameRemotePath(session, from, to)
    private suspend fun remotePathCommand(session: UsbSession, operation: String, allowMissing: Boolean = false, frame: () -> ByteArray) =
        transport.remotePathCommand(session, operation, allowMissing, frame)
    private suspend fun sendShortCommandChecked(session: UsbSession, frame: ByteArray, expectedReply: Byte, operation: String, timeoutMs: Long = 3000L) =
        transport.sendShortCommandChecked(session, frame, expectedReply, operation, timeoutMs)
    private suspend fun setGlobalParamChecked(session: UsbSession, paramId: Int, value: Int) =
        transport.setGlobalParamChecked(session, paramId, value)
    private suspend fun ensureDirAllowExists(session: UsbSession, remotePath: String, allowExisting: Boolean = true) =
        transport.ensureDirAllowExists(session, remotePath, allowExisting)
    private suspend fun openFileWrite(session: UsbSession, remotePath: String, label: String): Int =
        transport.openFileWrite(session, remotePath, label)
    private suspend fun openRemoteFile(session: UsbSession, remotePath: String, label: String, write: Boolean): Int =
        transport.openRemoteFile(session, remotePath, label, write)
    private suspend fun seekFileChecked(session: UsbSession, handle: Int, offset: Int, label: String) =
        transport.seekFileChecked(session, handle, offset, label)
    private suspend fun writeBatchedChecked(session: UsbSession, handle: Int, data: ByteArray, label: String) =
        transport.writeBatchedChecked(session, handle, data, label)
    private suspend fun closeWrittenFileChecked(session: UsbSession, handle: Int, label: String, timeoutMs: Long = Sp404UsbProtocol.CLOSE_AFTER_WRITE_TIMEOUT_MS) =
        transport.closeWrittenFileChecked(session, handle, label, timeoutMs)
    private suspend fun remoteFileMatches(session: UsbSession, path: String, vararg segments: ByteArray): Boolean =
        transport.remoteFileMatches(session, path, *segments)
    private suspend fun closeRemoteFileHandle(session: UsbSession, handle: Int, path: String) =
        transport.closeRemoteFileHandle(session, handle, path)
    private suspend fun readRemoteChunk(session: UsbSession, path: String, handle: Int, count: Int, onData: (Int, ByteArray) -> Unit): Boolean =
        transport.readRemoteChunk(session, path, handle, count, onData)
    private suspend fun statFileSize(session: UsbSession, remotePath: String): Long? =
        transport.statFileSize(session, remotePath)
    private fun throwIfDeviceError(framer: SerialStreamFramer, operation: String) =
        transport.throwIfDeviceError(framer, operation)
    private suspend fun sendRawLocked(session: UsbSession, data: ByteArray) = transport.sendRawLocked(session, data)
    private fun sendRaw(conn: UsbDeviceConnection, epOut: UsbEndpoint, data: ByteArray) = transport.sendRaw(conn, epOut, data)
    private suspend fun awaitControlReply(session: UsbSession, timeoutMs: Long, predicate: (ByteArray) -> Boolean): ByteArray? =
        transport.awaitControlReply(session, timeoutMs, predicate)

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
    ) = localZipExporter.exportBatchLocalZip(outputStream, projectNum1Based, entries, formats, exportStereo)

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
    ) = localZipExporter.exportLocalZip(
        outputStream, bankChar, genreTag, suggestedBpm, pads, formats,
        engineTag, exportStereo, shapingConfig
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
                retireFlashExport(session, target, receipt)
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
            val sdReceiptKeys = mutableListOf<String>()
            val flashTargets = mutableListOf<Pair<FlashTarget, FlashReceipt>>()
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
                    sdReceiptKeys.add(published.receiptKey)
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
                    flashTargets += target to receipt
                }
            }
            if (sdReceiptKeys.isNotEmpty()) clearSdReceipts(sdReceiptKeys)
            for ((target, receipt) in flashTargets) retireFlashExport(session, target, receipt)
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
                session.framer.discardControl { p -> p.size >= 3 && p[0] == Sp404UsbProtocol.REPLY_PAD_BLOCK && p[1] == padLo && p[2] == padHi }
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

    // PulledSmpBank moved to com.dedanche.sp404companion.core.storage.PulledSmpBank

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

    private fun flashPatternPath(projectNum: Int, patternIndex0: Int): String =
        "/SP404REMOTE///ROLAND/SP-404MKII/PROJECT_%02d/PTN/PTN%05d.BIN"
            .format(Locale.ROOT, projectNum, patternIndex0 + 1)

    suspend fun exportPatternBin(
        device: UsbDevice,
        projectNum1Based: Int,
        patternIndex0: Int,
        binBytes: ByteArray,
        allowOverwrite: Boolean = false
    ): Result<Unit> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(patternIndex0 in 0 until 160) { "Invalid pattern slot: $patternIndex0" }
        require(binBytes.isNotEmpty()) { "Pattern BIN payload is empty" }
        val targetProj0 = projectNum1Based - 1
        val bankChar = 'A' + (patternIndex0 / 16)
        val slotLabel = "$bankChar${(patternIndex0 % 16) + 1}"
        val stagingPath = flashPatternPath(projectNum1Based, patternIndex0) + ".PART"
        val backupPath = flashPatternPath(projectNum1Based, patternIndex0) + ".BAK"
        var originalExisted = false
        var overwriteArmed = false
        var publicationAttempted = false
        var recoveredPublished = false
        var cancellation: kotlinx.coroutines.CancellationException? = null
        val export = try {
            withSp404Session(device, recoverFlashCleanup = true) { session ->
            selectProjectAndCheckProtect(session, targetProj0, listOf(bankChar))
            val path = flashPatternPath(projectNum1Based, patternIndex0)
            if (statFileSize(session, backupPath) != null) {
                if (statFileSize(session, path) == null) {
                    renameRemotePath(session, backupPath, path)
                } else if (!allowOverwrite) {
                    error("Pattern $slotLabel has an unresolved backup. Existing pattern was left untouched.")
                }
            }
            if (!allowOverwrite) {
                check(statFileSize(session, path) == null) {
                    "Pattern slot $slotLabel is already occupied on SP-404MKII"
                }
            }
            requireActiveFlashProject(session, targetProj0)
            runCatching { unlinkRemoteFile(session, stagingPath) }
            val handle = openFileWrite(session, stagingPath, "pattern $slotLabel")
            var closed = false
            try {
                transport.writeBatchedChecked(session, handle, binBytes, "write pattern $slotLabel")
                closeWrittenFileChecked(session, handle, "close pattern $slotLabel")
                closed = true
                check(statFileSize(session, stagingPath) == binBytes.size.toLong()) {
                    "Pattern staging size mismatch on SP-404MKII for $slotLabel"
                }
                originalExisted = statFileSize(session, path) != null
                if (allowOverwrite && originalExisted) {
                    if (statFileSize(session, backupPath) != null) {
                        unlinkRemoteFile(session, backupPath)
                    }
                    check(statFileSize(session, backupPath) == null) {
                        "Cannot clear stale pattern backup for $slotLabel"
                    }
                    overwriteArmed = true
                    renameRemotePath(session, path, backupPath)
                }
                publicationAttempted = true
                renameRemotePath(session, stagingPath, path)
                requireActiveFlashProject(session, targetProj0)
                check(statFileSize(session, path) == binBytes.size.toLong() && remoteFileMatches(session, path, binBytes)) {
                    "Pattern verification failed on SP-404MKII for $slotLabel"
                }
                runCatching { unlinkRemoteFile(session, backupPath) }
            } finally {
                if (!closed) {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(2000L) {
                            runCatching {
                                if (session.fileRepliesReliable && !session.fileReplyPending) {
                                    closeRemoteFileHandle(session, handle, stagingPath)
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
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            cancellation = c
            Result.failure(c)
        }
        if (export.isSuccess || (!overwriteArmed && !publicationAttempted)) {
            cancellation?.let { throw it }
            return export
        }

        val recovery = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            withTimeoutOrNull(10_000L) {
                withSp404Session(device, recoverFlashCleanup = false) { session ->
                    ensureProjectSelected(session, targetProj0)
                    val path = flashPatternPath(projectNum1Based, patternIndex0)
                    val backupExists = statFileSize(session, backupPath) != null
                    if (overwriteArmed && backupExists) {
                        if (statFileSize(session, path) != null) unlinkRemoteFile(session, path)
                        renameRemotePath(session, backupPath, path)
                    } else if (!originalExisted && statFileSize(session, path) == binBytes.size.toLong() &&
                        remoteFileMatches(session, path, binBytes)
                    ) {
                        recoveredPublished = true
                    }
                    runCatching { unlinkRemoteFile(session, stagingPath) }
                }
            } ?: Result.failure(IllegalStateException("Pattern recovery timed out"))
        }
        cancellation?.let { throw it }
        if (recoveredPublished) return Result.success(Unit)
        recovery.exceptionOrNull()?.let { recoveryErr ->
            export.exceptionOrNull()?.addSuppressed(recoveryErr)
        }
        return export
    }

    suspend fun importPatternBin(
        device: UsbDevice,
        projectNum1Based: Int,
        patternIndex0: Int,
        maxBytes: Int
    ): Result<ByteArray> {
        require(projectNum1Based in 1..16) { "Invalid SP-404 project: $projectNum1Based" }
        require(patternIndex0 in 0 until 160) { "Invalid pattern slot: $patternIndex0" }
        require(maxBytes > 0) { "Invalid maxBytes: $maxBytes" }
        var payload: ByteArray? = null
        return withSp404Session(device, recoverFlashCleanup = false) { session ->
            ensureProjectSelected(session, projectNum1Based - 1)
            val path = flashPatternPath(projectNum1Based, patternIndex0)
            payload = transport.readRemoteFile(session, path, maxBytes)
        }.map {
            checkNotNull(payload) { "USB pattern read returned no data" }
        }
    }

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
            metadata.name == expectedName &&
            metadata.muteGroup == pad.muteGroup.coerceIn(0, Sp404UsbProtocol.MAX_MUTE_GROUP) &&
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

        val tempo = GrooveTempo.clamp(suggestedBpm)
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
            var currentAttempt: FlashPadAttempt? = null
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
                currentAttempt = attempt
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
                receipt.confirmed.add(padOffset)
                saveFlashReceipt(target, receipt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                throw IllegalStateException("Bank $bankChar confirmed pads ${receipt.confirmed.sorted().map { it + 1 }}. ${failure.message}", failure)
            } finally {
                val stagingToClean = currentAttempt?.takeIf { !it.publishStarted }?.stagingPath
                if (stagingToClean != null && !importEnded && session.fileRepliesReliable && !session.fileReplyPending) {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(2000L) {
                            runCatching { unlinkRemoteFile(session, stagingToClean) }
                        }
                    }
                }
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
                check(PadWavNames.isStagedSdName(name))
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
                val filePath = "${stage.path}/${PadWavNames.sdFileName(pad, i)}"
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
            val path = "$directory/${PadWavNames.sdFileName(pad, index)}"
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
            digest.update(PadWavNames.sdFileName(pad, index).toByteArray(Charsets.US_ASCII))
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
                    val maxPayload = if (channel == Sp404UsbProtocol.CH_CONTROL) 64 * 1024 else 256 * 1024
                    if (payloadLen < 0 || payloadLen > maxPayload) {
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
