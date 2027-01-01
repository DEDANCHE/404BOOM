package com.dedanche.sp404companion.core.usb

import android.content.SharedPreferences
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Low-level USB CDC bulk transport, File-API, and Control-API framing for SP-404MKII
 * extracted from [Sp404UsbBankExporter].
 */
internal class Sp404UsbTransport(
    private val usbManager: UsbManager?,
    private val exportPrefs: SharedPreferences,
    private val cleanFlashOwnerFiles: suspend (UsbSession, Map<String, *>) -> Unit
) {
    private val usbSessionLock = Mutex()

    companion object {
        internal const val FLASH_OWNER_CLEANUP_PREFIX = "flash_owner_cleanup_v1_"
    }

    class UsbSession(
        val conn: UsbDeviceConnection,
        val epOut: UsbEndpoint,
        val epIn: UsbEndpoint,
        val framer: Sp404UsbBankExporter.SerialStreamFramer,
        val writeMutex: Mutex = Mutex(),
        @Volatile var fileRepliesReliable: Boolean = true,
        @Volatile var fileReplyPending: Boolean = false
    ) {
        // One reader per session. A complete multi-chunk write has a single status reply.
        val fileReadBuffer = ByteArray(4096)
        val controlReadBuffer = ByteArray(4096)

        fun beginFileCommand() {
            if (fileReplyPending || !fileRepliesReliable) {
                fileRepliesReliable = false
                error("Unresolved USB file command. Reconnect and inspect the destination.")
            }
            framer.clearFileReplies()
        }

        fun acceptBytes(bytes: ByteArray, count: Int) {
            try {
                framer.push(bytes, count)
            } catch (failure: Exception) {
                fileRepliesReliable = false
                throw failure
            }
        }
    }

    fun findSp404Device(): UsbDevice? =
        usbManager?.deviceList?.values?.firstOrNull { device ->
            device.vendorId == Sp404UsbProtocol.VENDOR_ID &&
                device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                }
        }

    fun hasPermission(device: UsbDevice): Boolean = usbManager?.hasPermission(device) == true

    suspend fun withSp404Session(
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

        if (!hasPermission(device)) {
            return Result.failure(SecurityException("USB permission not granted"))
        }
        val conn = usbManager?.openDevice(device)
            ?: return Result.failure(IllegalStateException("Failed to open USB device"))

        var controlClaimed = false
        var dataClaimed = false

        return try {
            val session = UsbSession(conn, epOut, epIn, Sp404UsbBankExporter.SerialStreamFramer())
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
            if (lcRes != lineCoding.size) {
                throw IllegalStateException("CDC SET_LINE_CODING failed ($lcRes)")
            }
            val clsRes = conn.controlTransfer(0x21, 0x22, 0x03, controlIf.id, null, 0, 500) // DTR + RTS
            if (clsRes != 0) {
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
            try {
                sendRawLocked(session, Sp404UsbProtocol.stopCommand())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort stop; connection is closed below.
            }
            kotlin.coroutines.coroutineContext.ensureActive()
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

    suspend fun unlinkRemoteFile(session: UsbSession, path: String) =
        remotePathCommand(session, "unlink $path", allowMissing = true) { Sp404UsbProtocol.fileUnlink(path) }

    suspend fun renameRemotePath(session: UsbSession, from: String, to: String) =
        remotePathCommand(session, "rename $from to $to") { Sp404UsbProtocol.fileRename(from, to) }

    suspend fun remotePathCommand(
        session: UsbSession, operation: String, allowMissing: Boolean = false,
        frame: () -> ByteArray
    ) {
        session.beginFileCommand()
        sendRawLocked(session, frame())
        val reply = awaitFileStatusChecked(session, operation, timeoutMs = 5000L)
        check(reply.result >= 0 || (allowMissing && reply.result == -1 && reply.extra == Sp404UsbProtocol.ERRNO_ENOENT)) {
            "$operation failed: ${Sp404UsbProtocol.errnoMessage(reply.extra)}"
        }
    }

    suspend fun sendShortCommandChecked(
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

    suspend fun setGlobalParamChecked(session: UsbSession, paramId: Int, value: Int) {
        val frame = Sp404UsbProtocol.setGlobalParam(paramId, value)
        val expectedEcho = frame.copyOfRange(16, frame.size)
        fun matches(p: ByteArray) = p.contentEquals(expectedEcho)
        session.framer.discardControl(::matches)
        sendRawLocked(session, frame)
        awaitControlReply(session, timeoutMs = 3000L, ::matches)
            ?: throw IllegalStateException("Timeout setting SP-404 parameter 0x%02X".format(paramId))
        throwIfDeviceError(session.framer, "set parameter 0x%02X".format(paramId))
    }

    suspend fun ensureDirAllowExists(session: UsbSession, remotePath: String, allowExisting: Boolean = true) {
        session.beginFileCommand()
        sendRawLocked(session, Sp404UsbProtocol.fileMkdir(remotePath))
        val reply = awaitFileStatusChecked(session, "mkdir $remotePath", timeoutMs = 3000L)
        if (reply.result >= 0 || (allowExisting && reply.result == -1 && reply.extra == Sp404UsbProtocol.ERRNO_EEXIST)) {
            return
        }
        throw IllegalStateException("mkdir $remotePath failed: ${Sp404UsbProtocol.errnoMessage(reply.extra)}")
    }

    suspend fun openFileWrite(session: UsbSession, remotePath: String, label: String): Int =
        openRemoteFile(session, remotePath, label, write = true)

    suspend fun openRemoteFile(session: UsbSession, remotePath: String, label: String, write: Boolean): Int {
        session.beginFileCommand()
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

    suspend fun seekFileChecked(session: UsbSession, handle: Int, offset: Int, label: String) {
        session.beginFileCommand()
        sendRawLocked(session, Sp404UsbProtocol.fileSeek(handle, offset))
        val reply = awaitFileStatusChecked(session, "seek $offset on $label", timeoutMs = 5000L)
        if (reply.result != offset) {
            throw IllegalStateException(
                "Seek failed on $label (got ${reply.result}, expected $offset; ${Sp404UsbProtocol.errnoMessage(reply.extra)})"
            )
        }
    }

    suspend fun writeBatchedChecked(session: UsbSession, handle: Int, data: ByteArray, label: String) {
        var offset = 0
        while (offset < data.size) {
            kotlin.coroutines.coroutineContext.ensureActive()
            session.beginFileCommand()
            var batchChunks = 0
            var expectedBatchBytes = 0
            while (offset < data.size && batchChunks < Sp404UsbProtocol.WRITE_BATCH) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val end = offset + minOf(Sp404UsbProtocol.CHUNK_SIZE, data.size - offset)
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
                // An acknowledged short write is fatal, but replies are still aligned
                // so the caller may close and remove its unpublished staging file.
                val detail = if (reply.result < 0) {
                    Sp404UsbProtocol.errnoMessage(reply.extra)
                } else {
                    "accepted ${reply.result} of $expectedBatchBytes bytes"
                }
                throw IllegalStateException("$label failed at byte ${offset - expectedBatchBytes} of ${data.size} ($detail)")
            }
        }
    }

    suspend fun closeWrittenFileChecked(
        session: UsbSession,
        handle: Int,
        label: String,
        timeoutMs: Long = Sp404UsbProtocol.CLOSE_AFTER_WRITE_TIMEOUT_MS
    ) {
        session.beginFileCommand()
        sendRawLocked(session, Sp404UsbProtocol.fileClose(handle))
        val reply = awaitFileStatusChecked(session, label, timeoutMs = timeoutMs)
        if (reply.result < 0) {
            throw IllegalStateException("$label failed (${Sp404UsbProtocol.errnoMessage(reply.extra)})")
        }
    }

    suspend fun remoteFileMatches(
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

    suspend fun closeRemoteFileHandle(session: UsbSession, handle: Int, path: String) {
        withContext(NonCancellable) {
            if (session.fileRepliesReliable && !session.fileReplyPending) {
                runCatching {
                    closeWrittenFileChecked(session, handle, "close file handle for $path", timeoutMs = 5000L)
                }
            } else {
                runCatching {
                    session.writeMutex.withLock {
                        sendRaw(session.conn, session.epOut, Sp404UsbProtocol.fileClose(handle))
                    }
                }
            }
        }
    }

    suspend fun readRemoteChunk(
        session: UsbSession, path: String, handle: Int, count: Int,
        onData: (Int, ByteArray) -> Unit
    ): Boolean {
        var read = 0
        try {
            session.beginFileCommand()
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

    suspend fun readRemoteFile(session: UsbSession, path: String, maxBytes: Int): ByteArray {
        val size = statFileSize(session, path)
            ?: throw IllegalStateException("File not found on SP-404MKII: $path")
        check(size in 1L..maxBytes.toLong()) { "Remote file size out of range ($size bytes): $path" }
        val total = size.toInt()
        val out = java.io.ByteArrayOutputStream(total)
        val handle = openRemoteFile(session, path, path, write = false)
        try {
            var offset = 0
            while (offset < total) {
                val count = minOf(Sp404UsbProtocol.CHUNK_SIZE, total - offset)
                val ok = readRemoteChunk(session, path, handle, count) { _, data ->
                    out.write(data)
                }
                check(ok) { "Incomplete read on $path at offset $offset" }
                offset += count
            }
        } finally {
            closeRemoteFileHandle(session, handle, path)
        }
        return out.toByteArray()
    }

    suspend fun statFileSize(session: UsbSession, remotePath: String): Long? {
        session.beginFileCommand()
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

    fun throwIfDeviceError(framer: Sp404UsbBankExporter.SerialStreamFramer, operation: String) {
        val code = framer.pollDeviceError() ?: return
        throw IllegalStateException("$operation: ${Sp404UsbProtocol.deviceErrorMessage(code)} (error $code)")
    }

    suspend fun sendRawLocked(session: UsbSession, data: ByteArray) {
        kotlin.coroutines.coroutineContext.ensureActive()
        val isFile = data.size >= 16 && data[0] == Sp404UsbProtocol.KIND_LONG && data[3] == Sp404UsbProtocol.CH_FILE
        if (isFile) check(session.fileRepliesReliable) { "Reopen the USB session before sending another file command" }
        try {
            session.writeMutex.withLock {
                val context = kotlin.coroutines.coroutineContext
                sendRaw(session.conn, session.epOut, data) { context.ensureActive() }
                if (isFile) session.fileReplyPending = true
                context.ensureActive()
            }
        } catch (failure: Exception) {
            if (isFile) session.fileRepliesReliable = false
            throw failure
        }
    }

    fun sendRaw(conn: UsbDeviceConnection, epOut: UsbEndpoint, data: ByteArray, checkActive: () -> Unit = {}) {
        var offset = 0
        while (offset < data.size) {
            checkActive()
            val len = minOf(16384, data.size - offset)
            val sent = conn.bulkTransfer(epOut, data, offset, len, 2500)
            if (sent !in 1..len) throw IllegalStateException("USB bulk write failed ($sent/$len)")
            offset += sent
        }
    }

    suspend fun drainEndpoint(session: UsbSession) {
        val buf = ByteArray(4096)
        val deadline = android.os.SystemClock.elapsedRealtime() + 500
        for (read in 0 until 64) {
            kotlin.coroutines.coroutineContext.ensureActive()
            if (android.os.SystemClock.elapsedRealtime() >= deadline) break
            val n = session.conn.bulkTransfer(session.epIn, buf, buf.size, 20)
            check(n <= buf.size) { "Invalid USB drain length: $n" }
            kotlin.coroutines.coroutineContext.ensureActive()
            if (n <= 0) {
                session.framer.clearQueues()
                return
            }
        }
        throw IllegalStateException("USB input did not become idle during connection")
    }

    suspend fun awaitFileStatusChecked(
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

    suspend fun awaitFileReply(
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

    suspend fun readFileReply(
        session: UsbSession, operation: String, timeoutMs: Long
    ): Sp404UsbProtocol.FileApiReply {
        fun pollFileReply(): Sp404UsbProtocol.FileApiReply? {
            throwIfDeviceError(session.framer, operation)
            // File commands are serialized. The header tag is not a transaction identifier.
            return session.framer.pollFileReply()
        }
        kotlin.coroutines.coroutineContext.ensureActive()
        pollFileReply()?.let { return it }
        val readBuf = session.fileReadBuffer
        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        var consecutiveFastErrors = 0
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val t0 = android.os.SystemClock.elapsedRealtime()
            val n = session.conn.bulkTransfer(session.epIn, readBuf, readBuf.size, 100)
            check(n <= readBuf.size) { "Invalid USB bulk read length: $n" }
            kotlin.coroutines.coroutineContext.ensureActive()
            if (n > 0) {
                consecutiveFastErrors = 0
                session.acceptBytes(readBuf, n)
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

    suspend fun awaitControlReply(
        session: UsbSession,
        timeoutMs: Long,
        predicate: (ByteArray) -> Boolean
    ): ByteArray? {
        kotlin.coroutines.coroutineContext.ensureActive()
        throwIfDeviceError(session.framer, "device control")
        session.framer.pollControl(predicate)?.let { return it }
        val readBuf = session.controlReadBuffer
        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        var consecutiveFastErrors = 0
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val t0 = android.os.SystemClock.elapsedRealtime()
            val n = session.conn.bulkTransfer(session.epIn, readBuf, readBuf.size, 100)
            check(n <= readBuf.size) { "Invalid USB bulk read length: $n" }
            kotlin.coroutines.coroutineContext.ensureActive()
            if (n > 0) {
                consecutiveFastErrors = 0
                session.acceptBytes(readBuf, n)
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

}
