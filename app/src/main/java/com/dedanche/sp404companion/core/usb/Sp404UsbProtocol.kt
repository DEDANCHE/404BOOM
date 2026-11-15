package com.dedanche.sp404companion.core.usb

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

enum class WavBitFormat(
    val label: String,
    val shortTag: String,
    val folderName: String,
    val bitsPerSample: Int
) {
    PCM_16BIT("16-BIT 48KHZ (SP-404MK2)", "16B", "16bit_48kHz_SP404MK2", 16),
    PCM_24BIT("24-BIT 48KHZ", "24B", "24bit_48kHz", 24),
    FLOAT_32BIT("32-BIT FLOAT", "32F", "32bit_float_48kHz", 32)
}

enum class BusFxRoutingMode(val label: String) {
    AUTO_MIX("AUTO MIX"),   // 808/Kicks -> DRY (0), Snares/Hats/Percs -> BUS 1 (1)
    ALL_DRY("ALL DRY"),     // All 16 pads -> DRY (0)
    ALL_BUS1("ALL BUS 1"),  // All 16 pads -> BUS 1 (1)
    ALL_BUS2("ALL BUS 2");  // All 16 pads -> BUS 2 (2)

    fun resolveForPad(padIndex: Int, is808Kit: Boolean = false): Int = when (this) {
        AUTO_MIX -> if (is808Kit || padIndex in setOf(0, 1, 2, 3, 15)) 0 else 1
        ALL_DRY -> 0
        ALL_BUS1 -> 1
        ALL_BUS2 -> 2
    }
}

object Sp404UsbProtocol {
    const val VENDOR_ID = 0x0582
    const val PRODUCT_ID = 0x02E7
    const val AUDIO_MIDI_PRODUCT_ID = 0x0281
    const val CHUNK_SIZE = 20480
    const val WRITE_BATCH = 15
    const val SMP_HEADER_LEN = 512
    const val PAD_BLOCK_WRITE_LEN = 199
    const val PROJECT_SETTINGS_LEN = 147
    const val BANK_TEMPO_BASE = 0x21

    const val CLOSE_AFTER_WRITE_TIMEOUT_MS = 20_000L
    const val KEEPALIVE_INTERVAL_MS = 500L

    const val PARAM_SELECTED_BANK = 0x00
    const val PARAM_SELECTED_PAD = 0x01
    const val PARAM_TEMPO_SELECT = 0x0B

    const val KIND_SHORT: Byte = 0x12
    const val KIND_LONG: Byte = 0x13
    const val ADDR_HOST: Byte = 0x60
    const val ADDR_DEVICE: Byte = 0xE0.toByte()
    const val CH_CONTROL: Byte = 0x05
    const val CH_FILE: Byte = 0x06

    const val REPLY_SET_PARAM: Byte = 0x01
    const val REPLY_PAD_SLOT: Byte = 0x11
    const val REPLY_CHANGED: Byte = 0x1A
    const val REPLY_STOP: Byte = 0x1D
    const val REPLY_PAD_BLOCK: Byte = 0x1E
    const val REPLY_PAD_COMMIT: Byte = 0x1F
    const val REPLY_ERROR: Byte = 0x32
    const val REPLY_PROJECT_SETTINGS: Byte = 0x7D
    const val REPLY_STATUS: Byte = 0x7E

    const val FILE_OP_OPEN = 0x00
    const val FILE_OP_CLOSE = 0x03
    const val FILE_OP_WRITE = 0x06
    const val FILE_OP_SEEK = 0x07
    const val FILE_OP_MKDIR = 0x09
    const val FILE_OP_UNLINK = 0x0A
    const val FILE_OP_STAT = 0x12

    const val SYSEX_CMD_DATA: Byte = 0x02
    const val SYSEX_CMD_STATUS: Byte = 0x7A
    const val SYSEX_CMD_NOTIFY: Byte = 0x7C

    const val ERRNO_ENOENT = 2
    const val ERRNO_EEXIST = 17
    const val ERRNO_EINVAL = 22
    const val ERRNO_ENOSPC = 28
    const val ERRNO_EROFS = 30

    data class DecodedSeptet(val value: Int, val flags: Int) {
        val isLast: Boolean get() = (flags and 0b100) != 0
    }

    sealed class FileApiReply {
        data class Status(val result: Int, val extra: Int) : FileApiReply()
        data class Data(val handle: Int, val isLast: Boolean, val data: ByteArray) : FileApiReply()
    }

    fun shortControl(vararg payload: Int): ByteArray {
        require(payload.size in 1..7) { "Short payload must be 1..7 bytes" }
        val out = ByteArray(12)
        out[0] = KIND_SHORT
        out[1] = ADDR_HOST
        out[2] = ADDR_DEVICE
        out[3] = CH_CONTROL
        for (i in payload.indices) {
            out[4 + i] = (payload[i] and 0xFF).toByte()
        }
        out[11] = payload.size.toByte()
        return out
    }

    fun longControl(payload: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(16 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(KIND_LONG)
        buf.put(ADDR_HOST)
        buf.put(ADDR_DEVICE)
        buf.put(CH_CONTROL)
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(payload.size)
        buf.put(payload)
        return buf.array()
    }

    val STATUS_KEEPALIVE = shortControl(0xFE, 0x66, 0x00)
    val INIT_PACKET = byteArrayOf(
        0x13, 0x60, 0xE0.toByte(), 0x05, 0x00, 0x00, 0x00, 0x00, 0x90.toByte(), 0x26, 0xC2.toByte(), 0x39,
        0x09, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0x00, 0x00, 0x00, 0x00
    )

    fun projectSettingsRequest(projectIndex0Based: Int) = shortControl(0xFD, projectIndex0Based, 0x00)
    fun selectProject(projectIndex0Based: Int) = shortControl(0x9A, projectIndex0Based, 0x00)
    fun padBlockRequest(padId: Int) = shortControl(0x9E, padId and 0xFF, (padId shr 8) and 0xFF)
    fun importBegin() = shortControl(0xFB, 0xA0, 0x00)
    fun importReleaseSlot(padId: Int) = shortControl(0x91, padId and 0xFF, (padId shr 8) and 0xFF, 0x01, 0x00)
    fun stopCommand() = shortControl(0x9D)
    fun importCommit(padId: Int) = shortControl(0x9F, padId and 0xFF, (padId shr 8) and 0xFF)
    fun importEnd() = shortControl(0xFC, 0x00, 0x00)

    /** Builds a Channel 0x05 set-parameter frame targeting global scope (0xFFFF). */
    fun setGlobalParam(paramId: Int, value: Int): ByteArray {
        val payload = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
        payload.put(0x01)
        payload.put((paramId and 0xFF).toByte())
        payload.put(0x00)
        payload.putShort(0xFFFF.toShort())
        payload.putInt(value)
        return longControl(payload.array())
    }

    /** Sets Bank Tempo (param 0x21 + bankIdx, value = bpm * 100, range 40.00..200.00 BPM). */
    fun setBankTempo(bankIdx: Int, bpm: Int): ByteArray {
        val clampedBpm100 = (bpm.coerceIn(40, 200)) * 100
        return setGlobalParam(BANK_TEMPO_BASE + bankIdx.coerceIn(0, 9), clampedBpm100)
    }

    fun isBankProtectedIn7D(payload7D: ByteArray, bankIdx: Int): Boolean {
        if (bankIdx !in 0..9 || payload7D.size < PROJECT_SETTINGS_LEN) return false
        val wordOffset = 3 + (12 + bankIdx) * 4
        val word = ByteBuffer.wrap(payload7D, wordOffset, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return (word and 1) != 0
    }

    fun encodeSeptet(value: Int, topFlags: Int = 0): ByteArray {
        val v = value.toLong() and 0x7FFFFFFFFL
        return byteArrayOf(
            (((v shr 28) and 0x7FL).toInt() or topFlags).toByte(),
            ((v shr 21) and 0x7FL).toByte(),
            ((v shr 14) and 0x7FL).toByte(),
            ((v shr 7) and 0x7FL).toByte(),
            (v and 0x7FL).toByte()
        )
    }

    fun decodeSeptetFullOrNull(bytes: ByteArray, offset: Int): DecodedSeptet? {
        if (offset + 5 > bytes.size) return null
        var raw = 0L
        for (i in 0 until 5) {
            val b = bytes[offset + i].toInt() and 0xFF
            if ((b and 0x80) != 0) return null
            raw = (raw shl 7) or b.toLong()
        }
        return DecodedSeptet(
            value = raw.toInt(),
            flags = ((raw ushr 32) and 0x07L).toInt()
        )
    }

    fun decodeSeptetOrNull(bytes: ByteArray, offset: Int): Int? =
        decodeSeptetFullOrNull(bytes, offset)?.value

    fun parseDeviceErrorCodeOrNull(payload: ByteArray): Int? {
        if (payload.size < 5 || payload[0] != REPLY_ERROR) return null
        return ByteBuffer.wrap(payload, 1, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    fun deviceErrorMessage(code: Int): String = when (code) {
        -128 -> "media/storage full"
        -127 -> "media write-protected"
        -125 -> "unsupported audio format"
        -122 -> "media ejected"
        -119 -> "invalid audio format"
        -118 -> "invalid remote path"
        -116 -> "resource not found"
        -113 -> "storage write failed"
        -111 -> "no empty pad slot"
        -110 -> "invalid filename"
        -103 -> "device memory full"
        -102 -> "device memory fragmented"
        -99 -> "sample too short"
        -97 -> "sample too long"
        -92 -> "bank protected"
        -91 -> "one or more banks protected"
        -90 -> "import completed with errors"
        -1 -> "device rejected command"
        else -> "device error $code"
    }

    fun errnoMessage(errno: Int): String = when (errno) {
        ERRNO_ENOENT -> "not found (ENOENT)"
        ERRNO_EEXIST -> "already exists (EEXIST)"
        ERRNO_EINVAL -> "invalid argument (EINVAL)"
        ERRNO_ENOSPC -> "no space left on device (ENOSPC)"
        ERRNO_EROFS -> "read-only / protected storage (EROFS)"
        else -> "errno $errno"
    }

    fun parseFileApiReplyOrNull(sysex: ByteArray): FileApiReply? {
        if (sysex.size < 15 ||
            sysex[0] != 0xF0.toByte() ||
            sysex[1] != 0x41.toByte() ||
            sysex[2] != 0x7A.toByte() ||
            sysex[sysex.size - 1] != 0xF7.toByte()
        ) {
            return null
        }
        val first = decodeSeptetFullOrNull(sysex, 4) ?: return null
        val second = decodeSeptetFullOrNull(sysex, 9) ?: return null
        return when (sysex[3]) {
            SYSEX_CMD_STATUS -> FileApiReply.Status(result = first.value, extra = second.value)
            SYSEX_CMD_DATA -> {
                val len = second.value
                if (len < 0 || 14 + len > sysex.size - 1) return null
                FileApiReply.Data(
                    handle = first.value,
                    isLast = second.isLast,
                    data = sysex.copyOfRange(14, 14 + len)
                )
            }
            else -> null
        }
    }

    fun parseStatSizeOrNull(data: ByteArray): Long? {
        if (data.size < 8) return null
        val sizeU32 = ByteBuffer.wrap(data, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return sizeU32.toLong() and 0xFFFFFFFFL
    }

    fun fileApiFrame(txId: Int, op: Int, firstArg: ByteArray, secondArg: ByteArray, tail: ByteArray): ByteArray {
        val sysexLen = 3 + 2 + 5 + 5 + tail.size + 1
        val buf = ByteBuffer.allocate(16 + sysexLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(KIND_LONG)
        buf.put(ADDR_HOST)
        buf.put(ADDR_DEVICE)
        buf.put(CH_FILE)
        buf.putInt(0x0000019E)
        buf.putInt(txId)
        buf.putInt(sysexLen)
        buf.put(byteArrayOf(0xF0.toByte(), 0x41, 0x7A, 0x03, op.toByte()))
        buf.put(firstArg)
        buf.put(secondArg)
        buf.put(tail)
        buf.put(0xF7.toByte())
        return buf.array()
    }

    fun fileOpenWrite(txId: Int, remotePath: String): ByteArray {
        val pathBytes = (remotePath + "\u0000").toByteArray(Charsets.US_ASCII)
        return fileApiFrame(txId, FILE_OP_OPEN, encodeSeptet(0x602), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileSeek(txId: Int, handle: Int, offset: Int): ByteArray =
        fileApiFrame(txId, FILE_OP_SEEK, encodeSeptet(handle), encodeSeptet(offset), byteArrayOf(0x00))

    fun fileWrite(txId: Int, handle: Int, chunk: ByteArray, isLastInBatch: Boolean): ByteArray =
        fileApiFrame(
            txId, FILE_OP_WRITE,
            encodeSeptet(handle),
            encodeSeptet(chunk.size, if (isLastInBatch) 0x40 else 0x00),
            chunk
        )

    fun fileClose(txId: Int, handle: Int): ByteArray =
        fileApiFrame(txId, FILE_OP_CLOSE, encodeSeptet(handle), encodeSeptet(0), byteArrayOf(0x00))

    fun fileUnlink(txId: Int, remotePath: String): ByteArray {
        val pathBytes = (remotePath + "\u0000").toByteArray(Charsets.US_ASCII)
        return fileApiFrame(txId, FILE_OP_UNLINK, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileMkdir(txId: Int, remotePath: String): ByteArray {
        val pathBytes = (remotePath + "\u0000").toByteArray(Charsets.US_ASCII)
        return fileApiFrame(txId, FILE_OP_MKDIR, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileStat(txId: Int, remotePath: String): ByteArray {
        val pathBytes = (remotePath + "\u0000").toByteArray(Charsets.US_ASCII)
        return fileApiFrame(txId, FILE_OP_STAT, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun buildRfwvHeader(pcmBytesCount: Int, channels: Int = 1, sampleRate: Int = 48000): ByteArray {
        val header = ByteArray(SMP_HEADER_LEN)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        buf.put(byteArrayOf('R'.code.toByte(), 'F'.code.toByte(), 'W'.code.toByte(), 'V'.code.toByte()))
        buf.putInt(pcmBytesCount + SMP_HEADER_LEN - 8)
        buf.putInt(sampleRate)
        buf.putInt(channels)
        buf.putInt(16)

        val md5 = MessageDigest.getInstance("MD5").digest(header.copyOfRange(4, 20))
        System.arraycopy(md5, 0, header, 32, 16)

        var state = 0u
        for (i in 48 until SMP_HEADER_LEN) {
            state = state * 214013u + 2531011u
            header[i] = ((state shr 16) and 0xFFu).toByte()
        }
        return header
    }

    fun pcmToBigEndianBytes(pcm: ShortArray): ByteArray {
        val out = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            out[i * 2] = ((s shr 8) and 0xFF).toByte()
            out[i * 2 + 1] = (s and 0xFF).toByte()
        }
        return out
    }

    fun pcmToStandardWav(pcm: ShortArray, sampleRate: Int = 48000, channels: Int = 1): ByteArray =
        pcmToWav(pcm, WavBitFormat.PCM_16BIT, sampleRate, channels)

    fun pcmToWav(
        pcm: ShortArray,
        format: WavBitFormat = WavBitFormat.PCM_16BIT,
        sampleRate: Int = 48000,
        channels: Int = 1
    ): ByteArray {
        val ch = channels.coerceIn(1, 2)
        val bytesPerSample = when (format) {
            WavBitFormat.PCM_16BIT -> 2
            WavBitFormat.PCM_24BIT -> 3
            WavBitFormat.FLOAT_32BIT -> 4
        }
        val blockAlign = ch * bytesPerSample
        val audioFormatCode: Short = if (format == WavBitFormat.FLOAT_32BIT) 3 else 1 // 1 = PCM, 3 = IEEE Float
        val dataSize = pcm.size * bytesPerSample
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(audioFormatCode)
        buf.putShort(ch.toShort())
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * blockAlign)
        buf.putShort(blockAlign.toShort())
        buf.putShort(format.bitsPerSample.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)

        when (format) {
            WavBitFormat.PCM_16BIT -> {
                for (s in pcm) buf.putShort(s)
            }
            WavBitFormat.PCM_24BIT -> {
                for (s in pcm) {
                    val v24 = (s.toInt() shl 8).coerceIn(-8388608, 8388607)
                    buf.put((v24 and 0xFF).toByte())
                    buf.put(((v24 shr 8) and 0xFF).toByte())
                    buf.put(((v24 shr 16) and 0xFF).toByte())
                }
            }
            WavBitFormat.FLOAT_32BIT -> {
                for (s in pcm) {
                    val f = (s.toFloat() / 32768.0f).coerceIn(-1.0f, 1.0f)
                    buf.putFloat(f)
                }
            }
        }
        return buf.array()
    }

    fun patchPadBlockForImport(
        rawBlock1E: ByteArray,
        fileSize: Int,
        padName: String,
        muteGroup: Int = 0,
        busFxAssign: Int = 0
    ): ByteArray {
        val block = rawBlock1E.copyOf(PAD_BLOCK_WRITE_LEN)
        val buf = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(3 + 0 * 4, fileSize)
        buf.putInt(3 + 1 * 4, SMP_HEADER_LEN)
        buf.putInt(3 + 2 * 4, fileSize)
        buf.putInt(3 + 4 * 4, 0)
        buf.putInt(3 + 5 * 4, 0)
        buf.putInt(3 + 6 * 4, 1)
        buf.putInt(3 + 7 * 4, muteGroup.coerceIn(0, 10))
        buf.putInt(3 + 11 * 4, SMP_HEADER_LEN)
        buf.putInt(3 + 20 * 4, busFxAssign.coerceIn(0, 2))

        for (i in 175 until 199) block[i] = 0
        val cleanName = padName.filter { it.code in 0x20..0x7E }.take(23).toByteArray(Charsets.US_ASCII)
        System.arraycopy(cleanName, 0, block, 175, cleanName.size)

        return longControl(block)
    }
}
