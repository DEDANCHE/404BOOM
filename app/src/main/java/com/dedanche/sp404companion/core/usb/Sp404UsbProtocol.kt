package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.ExportDspMastering
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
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
    PCM_24BIT("24-BIT 96KHZ", "24B", "24bit_96kHz", 24),
    FLOAT_32BIT("32-BIT FLOAT", "32F", "32bit_float_48kHz", 32);

    val exportSampleRate: Int get() = if (this == PCM_24BIT) 96000 else 48000

    companion object {
        val exportFormats = listOf(PCM_16BIT, PCM_24BIT)
        fun normalizeExports(formats: Set<WavBitFormat>): Set<WavBitFormat> =
            formats.map { if (it == FLOAT_32BIT) PCM_24BIT else it }.toSet()
    }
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
    const val FILE_OP_READ = 0x04
    const val FILE_OP_WRITE = 0x06
    const val FILE_OP_SEEK = 0x07
    const val FILE_OP_MKDIR = 0x09
    const val FILE_OP_UNLINK = 0x0A
    const val FILE_OP_RMDIR = 0x0B
    const val FILE_OP_STAT = 0x12
    const val FILE_OP_RENAME = 0x17

    const val SYSEX_CMD_DATA: Byte = 0x02
    const val SYSEX_CMD_STATUS: Byte = 0x7A
    const val SYSEX_CMD_NOTIFY: Byte = 0x7C

    const val FILE_ERROR_RESULT = -1
    const val ERRNO_ENOENT = 2
    const val ERRNO_EEXIST = 17
    const val ERRNO_EINVAL = 22
    const val ERRNO_ENOSPC = 28
    const val ERRNO_EROFS = 30

    data class DecodedSeptet(val value: Int, val flags: Int) {
        val isLast: Boolean get() = (flags and 0b100) != 0
    }

    data class ParsedPadBlockMetadata(
        val padId: Int,
        val name: String,
        val fileSize: Int,
        val muteGroup: Int,
        val busFxAssign: Int
    ) {
        val isEmpty: Boolean get() = fileSize <= SMP_HEADER_LEN && name.isBlank()
    }

    data class ParsedRfwvSample(
        val pcm: ShortArray,
        val channels: Int,
        val sampleRate: Int
    )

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

    val STATUS_KEEPALIVE: ByteArray get() = shortControl(0xFE, 0x66, 0x00)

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

    private fun bankSettingsWordIn7D(payload7D: ByteArray, bankIdx: Int): Int? {
        if (bankIdx !in 0..9 || payload7D.size < PROJECT_SETTINGS_LEN) return null
        val wordOffset = 3 + (12 + bankIdx) * 4
        return ByteBuffer.wrap(payload7D, wordOffset, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    fun isBankProtectedIn7D(payload7D: ByteArray, bankIdx: Int): Boolean =
        ((bankSettingsWordIn7D(payload7D, bankIdx) ?: 0) and 1) != 0

    fun bankTempoHundredthsIn7D(payload7D: ByteArray, bankIdx: Int): Int? =
        bankSettingsWordIn7D(payload7D, bankIdx)?.let { (it ushr 1) and 0xFFFF }

    fun encodeSeptet(value: Int, topFlags: Int = 0): ByteArray {
        val v = value.toLong() and 0xFFFFFFFFL
        val topByte = if (value < 0 && topFlags == 0) {
            ((value.toLong() shr 28) and 0x7FL).toInt()
        } else {
            ((v shr 28) and 0x0FL).toInt() or (topFlags and 0x70)
        }
        return byteArrayOf(
            topByte.toByte(),
            ((v shr 21) and 0x7FL).toByte(),
            ((v shr 14) and 0x7FL).toByte(),
            ((v shr 7) and 0x7FL).toByte(),
            (v and 0x7FL).toByte()
        )
    }

    fun decodeSeptetFullOrNull(bytes: ByteArray, offset: Int): DecodedSeptet? {
        if (offset < 0 || offset > bytes.size - 5) return null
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
                if (len < 0 || len > sysex.size - 15) return null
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

    private fun fileApiFrame(op: Int, firstArg: ByteArray, secondArg: ByteArray, tail: ByteArray): ByteArray {
        require(firstArg.size == 5 && secondArg.size == 5) { "File API septet arguments must be 5 bytes each" }
        val sysexLen = 3 + 2 + 5 + 5 + tail.size + 1
        val buf = ByteBuffer.allocate(16 + sysexLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(KIND_LONG)
        buf.put(ADDR_HOST)
        buf.put(ADDR_DEVICE)
        buf.put(CH_FILE)
        // Reserved value and tag fields are unused by the device.
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(sysexLen)
        buf.put(byteArrayOf(0xF0.toByte(), 0x41, 0x7A, 0x03, op.toByte()))
        buf.put(firstArg)
        buf.put(secondArg)
        buf.put(tail)
        buf.put(0xF7.toByte())
        return buf.array()
    }

    private fun encodeRemotePathBytes(remotePath: String): ByteArray {
        require(remotePath.isNotEmpty() && remotePath.all { it.code in 0x20..0x7E }) {
            "Remote path must contain printable ASCII characters only"
        }
        return (remotePath + "\u0000").toByteArray(Charsets.US_ASCII)
    }

    private fun fileOpen(remotePath: String, write: Boolean): ByteArray {
        val pathBytes = encodeRemotePathBytes(remotePath)
        val flags = if (write) 0x602 else 0
        return fileApiFrame(FILE_OP_OPEN, encodeSeptet(flags), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileOpenWrite(remotePath: String): ByteArray =
        fileOpen(remotePath, write = true)

    fun fileOpenRead(remotePath: String): ByteArray =
        fileOpen(remotePath, write = false)

    fun fileRead(handle: Int, count: Int): ByteArray {
        require(count in 1..CHUNK_SIZE)
        return fileApiFrame(FILE_OP_READ, encodeSeptet(handle), encodeSeptet(count), byteArrayOf(0))
    }

    fun fileSeek(handle: Int, offset: Int): ByteArray =
        fileApiFrame(FILE_OP_SEEK, encodeSeptet(handle), encodeSeptet(offset), byteArrayOf(0x00))

    fun fileWrite(handle: Int, chunk: ByteArray, isLastInBatch: Boolean): ByteArray {
        require(chunk.size in 1..CHUNK_SIZE)
        return fileApiFrame(
            FILE_OP_WRITE,
            encodeSeptet(handle),
            encodeSeptet(chunk.size, if (isLastInBatch) 0x40 else 0x00),
            chunk
        )
    }

    fun fileClose(handle: Int): ByteArray =
        fileApiFrame(FILE_OP_CLOSE, encodeSeptet(handle), encodeSeptet(0), byteArrayOf(0x00))

    fun fileUnlink(remotePath: String): ByteArray {
        val pathBytes = encodeRemotePathBytes(remotePath)
        return fileApiFrame(FILE_OP_UNLINK, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileRmdir(remotePath: String): ByteArray {
        val pathBytes = encodeRemotePathBytes(remotePath)
        return fileApiFrame(FILE_OP_RMDIR, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileRename(from: String, to: String): ByteArray {
        val source = encodeRemotePathBytes(from)
        val target = encodeRemotePathBytes(to)
        require(source.size <= 200 && target.size <= 200)
        val paths = ByteArray(400)
        source.copyInto(paths)
        target.copyInto(paths, destinationOffset = 200)
        return fileApiFrame(FILE_OP_RENAME, encodeSeptet(0), encodeSeptet(paths.size), paths)
    }

    fun fileMkdir(remotePath: String): ByteArray {
        val pathBytes = encodeRemotePathBytes(remotePath)
        return fileApiFrame(FILE_OP_MKDIR, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun fileStat(remotePath: String): ByteArray {
        val pathBytes = encodeRemotePathBytes(remotePath)
        return fileApiFrame(FILE_OP_STAT, encodeSeptet(0), encodeSeptet(pathBytes.size), pathBytes)
    }

    fun buildRfwvHeader(pcmBytesCount: Int, channels: Int = 1, sampleRate: Int = 48000): ByteArray {
        require(sampleRate == 48000 && channels in 1..2)
        require(pcmBytesCount >= 0 && pcmBytesCount <= Int.MAX_VALUE - SMP_HEADER_LEN &&
            pcmBytesCount % (channels * 2) == 0)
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

    internal fun wavHeader(sampleCount: Int, format: WavBitFormat, sampleRate: Int, channels: Int): ByteArray =
        allocateWavBuffer(sampleCount, format, sampleRate, channels, headerOnly = true).array()

    private fun allocateWavBuffer(
        sampleCount: Int,
        format: WavBitFormat,
        sampleRate: Int,
        channels: Int,
        headerOnly: Boolean = false
    ): ByteBuffer {
        require(channels in 1..2) { "Invalid WAV channel count" }
        val ch = channels
        require(sampleRate > 0 && sampleRate.toLong() * ch * (format.bitsPerSample / 8) <= Int.MAX_VALUE) { "Invalid WAV sample rate" }
        require(sampleCount >= 0 && sampleCount % ch == 0) { "Invalid WAV sample count $sampleCount for $ch channels" }
        val bytesPerSample = when (format) {
            WavBitFormat.PCM_16BIT -> 2
            WavBitFormat.PCM_24BIT -> 3
            WavBitFormat.FLOAT_32BIT -> 4
        }
        val blockAlign = ch * bytesPerSample
        val isFloat = format == WavBitFormat.FLOAT_32BIT
        val audioFormatCode: Short = if (isFloat) 3 else 1 // 1 = PCM, 3 = IEEE Float
        val dataSizeLong = sampleCount.toLong() * bytesPerSample
        val headerSize = if (isFloat) 58 else 44
        val padding = (dataSizeLong and 1L).toInt()
        val totalBytes = headerSize.toLong() + dataSizeLong + padding
        require(totalBytes <= Int.MAX_VALUE) { "WAV buffer exceeds 2GB limit" }
        val dataSize = dataSizeLong.toInt()
        val bytes = if (headerOnly) ByteArray(headerSize) else OfflineFloatAdmission.bytes(totalBytes.toInt())
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt((headerSize - 8) + dataSize + padding)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(if (isFloat) 18 else 16)
        buf.putShort(audioFormatCode)
        buf.putShort(ch.toShort())
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * blockAlign)
        buf.putShort(blockAlign.toShort())
        buf.putShort(format.bitsPerSample.toShort())
        if (isFloat) {
            buf.putShort(0) // cbSize = 0 for non-PCM WAVE_FORMAT_IEEE_FLOAT
            buf.put("fact".toByteArray(Charsets.US_ASCII))
            buf.putInt(4)
            buf.putInt(sampleCount / ch)
        }
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        return buf
    }

    fun pcmToWav(
        pcm: ShortArray,
        format: WavBitFormat = WavBitFormat.PCM_16BIT,
        sampleRate: Int = 48000,
        channels: Int = 1
    ): ByteArray = OfflineFloatAdmission.run {
        val buf = allocateWavBuffer(pcm.size, format, sampleRate, channels)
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
        buf.array()
    }

    fun floatPcmToWav(
        pcm: FloatArray,
        format: WavBitFormat = WavBitFormat.FLOAT_32BIT,
        sampleRate: Int = 48000,
        channels: Int = 1
    ): ByteArray = OfflineFloatAdmission.run {
        val ch = channels
        val buf = allocateWavBuffer(pcm.size, format, sampleRate, ch)
        when (format) {
            WavBitFormat.PCM_16BIT -> {
                val mastered = ExportDspMastering.limitTruePeakFloat(pcm, ch, sampleRate, ceilingDb = -1.0)
                val dithered = ExportDspMastering.ditherFloatTo16Bit(mastered, ch, noiseShape = true)
                for (s in dithered) {
                    buf.putShort(s)
                }
            }
            WavBitFormat.PCM_24BIT -> {
                val mastered = ExportDspMastering.limitTruePeakFloat(pcm, ch, sampleRate, ceilingDb = -1.0)
                val dithered = ExportDspMastering.ditherFloatTo24BitInt(mastered)
                for (v24 in dithered) {
                    buf.put((v24 and 0xFF).toByte())
                    buf.put(((v24 shr 8) and 0xFF).toByte())
                    buf.put(((v24 shr 16) and 0xFF).toByte())
                }
            }
            WavBitFormat.FLOAT_32BIT -> {
                val mastered = ExportDspMastering.limitTruePeakFloat(pcm, ch, sampleRate)
                for (s in mastered) {
                    buf.putFloat(if (s.isFinite()) s else 0.0f)
                }
            }
        }
        buf.array()
    }

    internal fun padMetadataWriteStatusOrNull(reply: ByteArray, padLo: Byte, padHi: Byte): Int? =
        when {
            reply.firstOrNull() != REPLY_PAD_BLOCK -> null
            reply.size == 2 -> reply[1].toInt() and 0xFF
            reply.size == 4 && reply[1] == padLo && reply[2] == padHi -> reply[3].toInt() and 0xFF
            else -> null
        }

    fun patchPadBlockForImport(
        rawBlock1E: ByteArray,
        fileSize: Int,
        padName: String,
        muteGroup: Int = 0,
        busFxAssign: Int = 0
    ): ByteArray {
        require(rawBlock1E.size >= PAD_BLOCK_WRITE_LEN && rawBlock1E[0] == REPLY_PAD_BLOCK) {
            "Invalid pad metadata block for import patch"
        }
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

    fun parsePadBlockMetadata(rawBlock1E: ByteArray): ParsedPadBlockMetadata? {
        if (rawBlock1E.size < PAD_BLOCK_WRITE_LEN || rawBlock1E[0] != REPLY_PAD_BLOCK) return null
        val padId = (rawBlock1E[1].toInt() and 0xFF) or ((rawBlock1E[2].toInt() and 0xFF) shl 8)
        val buf = ByteBuffer.wrap(rawBlock1E).order(ByteOrder.LITTLE_ENDIAN)
        val fileSize = buf.getInt(3 + 0 * 4)
        val muteGroup = buf.getInt(3 + 7 * 4).coerceIn(0, 10)
        val busFxAssign = buf.getInt(3 + 20 * 4).coerceIn(0, 2)
        val nameEnd = (175 until 199).firstOrNull { rawBlock1E[it] == 0.toByte() } ?: 199
        val name = String(rawBlock1E, 175, (nameEnd - 175).coerceAtLeast(0), Charsets.US_ASCII)
            .filter { it.code in 0x20..0x7E }
            .trim()
        return ParsedPadBlockMetadata(
            padId = padId,
            name = name,
            fileSize = fileSize,
            muteGroup = muteGroup,
            busFxAssign = busFxAssign
        )
    }

    fun parseRfwvSmp(bytes: ByteArray, maxRetainedPcmBytes: Int = Int.MAX_VALUE): ParsedRfwvSample? {
        if (bytes.size <= SMP_HEADER_LEN) return null
        if (bytes[0] != 'R'.code.toByte() ||
            bytes[1] != 'F'.code.toByte() ||
            bytes[2] != 'W'.code.toByte() ||
            bytes[3] != 'V'.code.toByte()
        ) {
            return null
        }
        val hdr = ByteBuffer.wrap(bytes, 0, 20).order(ByteOrder.BIG_ENDIAN)
        val sampleRate = hdr.getInt(8)
        val channels = hdr.getInt(12)
        val bitsPerSample = hdr.getInt(16)
        if (sampleRate != 48000 || channels !in 1..2 || bitsPerSample != 16) return null
        val digest = MessageDigest.getInstance("MD5").digest(bytes.copyOfRange(4, 20))
        if (!MessageDigest.isEqual(digest, bytes.copyOfRange(32, 48))) return null

        val payloadBytes = bytes.size - SMP_HEADER_LEN
        val declaredSize = hdr.getInt(4).toLong() and 0xFFFFFFFFL
        if (declaredSize != bytes.size.toLong() - 8 || payloadBytes % (channels * 2) != 0) return null
        // Stereo pads retain both the interleaved source and a mono copy.
        val retainedBytes = payloadBytes.toLong() + if (channels == 2) payloadBytes / 2L else 0L
        require(retainedBytes <= maxRetainedPcmBytes) { "SD PULL bank exceeds its decoded audio limit" }
        val sampleCount = payloadBytes / 2
        if (sampleCount <= 0) return null
        val pcm = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val hi = bytes[SMP_HEADER_LEN + i * 2].toInt()
            val lo = bytes[SMP_HEADER_LEN + i * 2 + 1].toInt() and 0xFF
            pcm[i] = ((hi shl 8) or lo).toShort()
        }
        return ParsedRfwvSample(pcm = pcm, channels = channels, sampleRate = sampleRate)
    }
}
