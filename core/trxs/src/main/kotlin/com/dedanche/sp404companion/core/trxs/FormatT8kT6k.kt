package com.dedanche.sp404companion.core.trxs

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Binary reader, writer, converter, and validator for Roland TR-8S (.t8k) and TR-6S (.t6k) kit files.
 *
 * Implements the authentic little-endian Roland 'T8K ' 5-chunk container specification
 * (NAME, KIT , TONE, PCMT, WAVE/SMPL), bit-exact with `tr_manager/format_t8k_t6k.py` and `docs/FORMAT_SPEC.md`.
 */
object FormatT8kT6k {
    const val HEADER_SIZE = 0x40        // 64-byte file header
    const val CHUNK_HEADER_SIZE = 0x20  // 32-byte chunk header
    const val KIT_CHUNK_SIZE = 1312     // 1,312-byte KIT chunk payload
    const val BLOCK_SIZE = 0x20000      // 131,072 bytes (128 KB) per sample memory block
    const val INST_OFFSET = 0x184       // 388: offset of Pad 0 inside KIT chunk
    const val INST_STRIDE = 0x34        // 52 bytes per pad inside KIT chunk
    const val EXT_PAD_OFFSET = 0x3C0    // 960: offset of extended per-pad block inside KIT chunk
    const val EXT_PAD_STRIDE = 0x20     // 32 bytes per pad
    const val COLOR_OFFSET = 0x2A       // 42: offset of pad LED color indices inside KIT chunk

    private val T8K_MAGIC = byteArrayOf('T'.code.toByte(), '8'.code.toByte(), 'K'.code.toByte(), ' '.code.toByte())
    private val SMPL_MAGIC = byteArrayOf('S'.code.toByte(), 'M'.code.toByte(), 'P'.code.toByte(), 'L'.code.toByte())

    // 50-byte pad tail required after the 2-byte tone_id for user sample playback on hardware
    private val SAMPLE_PAD_TAIL: ByteArray = hexToBytes(
        "807f005180000001018000000000000000000000000000000000" +
        "18c832000001000100ff0000200000000000000000000000"
    )

    // Baseline 1312-byte KIT chunk templates for TR-8S and TR-6S (bit-aligned & verified 1312 bytes)
    private const val TR8S_KIT_B64 =
        "Q1ItNzggICAgICAgICAgIGUAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEDAwMBAQICAgIAAAAAAAAAAAAAAAAAAAAClnUUAgsK" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFrYngHAA0AADIBDw+AgIAEgIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAwAAAAAAAAAAAAAAAAAAAAAAAAAAHuAAigBANYA1tYAAAAAAAAAAAAAAAAAAAAAAAAAAFeA//8AAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAGBQUFBQUFBQUFBQUGBwgI" +
        "CAAAAAAAAAYHCAgIAAAAAAAABgcICAgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAACAAAAHACu0v/UYAAAAEBgAAAAAAAAAAAAAAAAAAAAAAYyDIAAAEAAQD/AAAgAAAAAAAAAAAAAABxAjb//1GAAAAB" +
        "AYAAAAAAAAAAAAAAAAAAAAAAGMgyAAABAAEA/wAAIAAAAAAAAAAAAAAAcgIm+/9RWQAAAQGAAAAAAAAAAAAAAAAAAAAAABjIMgAA" +
        "AQABAP8AACAAAAAAAAAAAAAAAHMCPQD/UX8AAAEBgAAAAAAAAAAAAAAAAAAAAAAYyDIAAAEAAQD/AAAgAAAAAAAAAAAAAAB0AnPR" +
        "/1GmAAABAYAAAAAAAAAAAAAAAAAAAAAAGMgyAAABAAEA/wAAIAAAAAAAAAAAAAAAdQJDr/9RgAAAAQGAAAAAAAAAAAAAAAAAAAAA" +
        "ABjIMgAAAQABAP8AACAAAAAAAAAAAAAAAHYCgID/UYAAAAEBgAAAAAAAAAAAAAAAAAAAAAAYyDIAAAEAAQD/AAAgAAAAAAAAAAAA" +
        "AAB3Am2A/1GmAAABAYAAAAAAAAAAAAAAAAAAAAAAGMgyAAABAAEA/wAAIAAAAAAAAAAAAAAAeAIXf/9RpgAAAQGAAAAAAAAAAAAA" +
        "AAAAAAAAABjIMgAAAQABAP8AACAAAAAAAAAAAAAAAHkChID/UXMAAAEBgAAAAAAAAAAAAAAAAAAAAAAYyDIAAAEAAQD/AAAgAAAA" +
        "AAAAAAAAAAB6AoD//1FZAAABAYAAAAAAAAAAAAAAAAAAAAAAGMgyAAABAAEA/wAAIAAAAAAAAAAAAAAAAwAAAAAA/wAAAyEvDQnA" +
        "LUCA1q6A1tYAAAAAAAAAAAAJAAAAAACAKCgBAwCA1tZDQIDWroDW1gAAAAAAAAAAAAEAAAAAAMAtQIDWroDW1kJAgNaugNbWAAAA" +
        "AAAAAAAAAQAAAAAAwC1AgNaugNbWQkCA1q6A1tYAAAAAAAAAAAABAAAAAADALUCA1q6A1tZCQIDWroDW1gAAAAAAAAAAAAEAAAAA" +
        "AMAtQIDWroDW1i1AgNaugNbWAAAAAAAAAAAAAQAAAAAAwC1AgNaugNbWLUCA1q6A1tYAAAAAAAAAAAAGAAAAAACAAigBFy0NCYA3" +
        "QIDWroDW1gAAAAAAAAAAAAYAAAAAAIACKAEXLQ0JgDdAgNaugNbWAAAAAAAAAAAAAQAAAAAAwC1AgNaugNbWNYCA1q6A1tYAAAAA" +
        "AAAAAAAHAAAAAH+AAigBFy0NCYA1IIDWroDW1gAAAAAAAAAAAA=="

    private const val TR6S_KIT_B64 =
        "AAAAAAAAAAAAAAAAAAAAAGMAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEDAQICAQICAgIAAAAAAAAAAAAAAAAAAAAClpkUAgsK" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAE4eHgHAA0AADIBDw+AgIAEgIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAYAAAAAAAAAAAAAAAAAAAAAAAAAAHRYgBSAAwGA1tYAAAAAAAAAAAAAAAAAAAAAAAAAAFmAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAGBgcIBQUFBQUFBQUGBwgA" +
        "AAAAAAAAAABgcIAAAAAAAAAAAABgcIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAABQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="

    val TR8S_DEFAULT_KIT_BODY: ByteArray = Base64.getDecoder().decode(TR8S_KIT_B64)
    val TR6S_DEFAULT_KIT_BODY: ByteArray = Base64.getDecoder().decode(TR6S_KIT_B64)

    init {
        check(TR8S_DEFAULT_KIT_BODY.size == KIT_CHUNK_SIZE) {
            "TR8S_DEFAULT_KIT_BODY must be $KIT_CHUNK_SIZE bytes, got ${TR8S_DEFAULT_KIT_BODY.size}"
        }
        check(TR6S_DEFAULT_KIT_BODY.size == KIT_CHUNK_SIZE) {
            "TR6S_DEFAULT_KIT_BODY must be $KIT_CHUNK_SIZE bytes, got ${TR6S_DEFAULT_KIT_BODY.size}"
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            out[i / 2] = ((Character.digit(hex[i], 16) shl 4) + Character.digit(hex[i + 1], 16)).toByte()
            i += 2
        }
        return out
    }

    fun calculateCrc32(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Long {
        val crc = CRC32()
        crc.update(data, offset, length)
        return crc.value and 0xFFFFFFFFL
    }

    fun formatAsciiName(text: String?, length: Int = 16, uppercase: Boolean = false): ByteArray {
        var clean = (text ?: "").trim()
        if (uppercase) clean = clean.uppercase()
        val sb = StringBuilder(length)
        for (ch in clean) {
            if (sb.length >= length) break
            sb.append(if (ch.code in 32..126) ch else '_')
        }
        while (sb.length < length) {
            sb.append(' ')
        }
        return sb.toString().toByteArray(StandardCharsets.US_ASCII)
    }

    private fun buildChunk(
        tag: String,
        count: Int,
        itemSize: Int,
        body: ByteArray,
        computeBodyCrc: Boolean = true
    ): Pair<ByteArray, ByteArray> {
        val tagBytes = tag.toByteArray(StandardCharsets.US_ASCII)
        require(tagBytes.size == 4) { "Chunk tag must be 4 bytes, got '$tag'" }
        val bodyCrc = if (computeBodyCrc) calculateCrc32(body).toInt() else 0

        val header = ByteArray(CHUNK_HEADER_SIZE)
        System.arraycopy(tagBytes, 0, header, 0, 4)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x04, 0)
        bb.putInt(0x08, body.size)
        bb.putInt(0x0C, 0)
        bb.putInt(0x10, count)
        bb.putInt(0x14, itemSize)
        bb.putInt(0x18, bodyCrc)
        val headerCrc = calculateCrc32(header, 0, 28).toInt()
        bb.putInt(0x1C, headerCrc)
        return Pair(header, body)
    }

    private fun applyTr8sStereoFlags(kitBuf: ByteArray, hasStereo: Boolean) {
        if (hasStereo) {
            kitBuf[68] = 2
            kitBuf[69] = 150.toByte()
            kitBuf[74] = 10
            kitBuf[161] = 0
            kitBuf[181] = 0
            for (idx in intArrayOf(285, 286, 288, 289, 290, 291, 292, 293, 294, 295)) {
                kitBuf[idx] = 5
            }
        } else {
            kitBuf[68] = 1
            kitBuf[69] = 146.toByte()
            kitBuf[74] = 7
            kitBuf[161] = 1
            kitBuf[181] = 123
            for (idx in intArrayOf(285, 286, 288, 289)) {
                kitBuf[idx] = 2
            }
            for (idx in intArrayOf(290, 291, 292, 293, 294, 295)) {
                kitBuf[idx] = 3
            }
        }
    }

    fun buildKitBody(kit: KitData, toneIds: List<Int>): ByteArray {
        val padCount = kit.padCount
        val defaultTemplate = if (kit.machine == MachineType.TR_6S) TR6S_DEFAULT_KIT_BODY else TR8S_DEFAULT_KIT_BODY
        val existingBody = kit.kitBody
        val hasExistingBody = existingBody != null && existingBody.size == KIT_CHUNK_SIZE
        val buf = if (existingBody != null && existingBody.size == KIT_CHUNK_SIZE) {
            existingBody.clone()
        } else {
            val copy = defaultTemplate.clone()
            if (padCount == 11) {
                for (k in 160 until 192) copy[k] = 0
            }
            copy
        }

        val nameBytes = formatAsciiName(kit.name, 16, uppercase = false)
        System.arraycopy(nameBytes, 0, buf, 0, 16)

        for (i in 0 until minOf(padCount, kit.slots.size)) {
            buf[COLOR_OFFSET + i] = kit.slots[i].color.coerceIn(0, 11).toByte()
        }

        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until padCount) {
            val ofs = INST_OFFSET + i * INST_STRIDE
            val tid = toneIds[i]
            val prevTid = bb.getShort(ofs).toInt() and 0xFFFF
            val extOfs = EXT_PAD_OFFSET + i * EXT_PAD_STRIDE
            if (tid >= KitData.USER_TONE_BASE) {
                if (prevTid < KitData.USER_TONE_BASE || buf[ofs + 4].toInt() != 0 || !hasExistingBody) {
                    System.arraycopy(SAMPLE_PAD_TAIL, 0, buf, ofs + 2, SAMPLE_PAD_TAIL.size)
                    buf[extOfs] = 0x0C
                    for (k in 1 until EXT_PAD_STRIDE) buf[extOfs + k] = 0
                }
            } else if (prevTid >= KitData.USER_TONE_BASE) {
                System.arraycopy(defaultTemplate, ofs + 2, buf, ofs + 2, INST_STRIDE - 2)
                System.arraycopy(defaultTemplate, extOfs, buf, extOfs, EXT_PAD_STRIDE)
            }
            bb.putShort(ofs, tid.toShort())

            // Hardware Pad Parameters: Level, Pan, Decay, Tune
            if (i < kit.slots.size) {
                val s = kit.slots[i]
                buf[ofs + 2] = s.level.coerceIn(0, 127).toByte()
                buf[ofs + 3] = s.pan.coerceIn(0, 127).toByte()
                buf[ofs + 5] = s.decay.coerceIn(0, 127).toByte()
                buf[ofs + 10] = (s.tune.coerceIn(-100, 100) + 128).toByte()
            }
        }

        if (padCount == 11) {
            val hasStereo = kit.slots.take(padCount).any { it.isUserSample && it.channels >= 2 }
            applyTr8sStereoFlags(buf, hasStereo)
        }

        return buf
    }

    data class EncodedSampleRecord(
        val toneEntry: ByteArray,
        val pcmtEntry: ByteArray,
        val paddedAudio: ByteArray
    )

    fun encodeSampleRecord(
        name: String,
        audio: ShortArray,
        channels: Int,
        sampleRate: Int,
        addr: Int,
        devId: ByteArray = KitData.DEFAULT_DEVID,
        category: Int = 0
    ): EncodedSampleRecord {
        val ch = channels.coerceIn(1, 2)
        val frames = audio.size / ch
        require(frames > 0) { "Sample '$name' has 0 audio frames" }

        val rawBytes = frames * ch * 2
        val allocSize = ((rawBytes + BLOCK_SIZE - 1) / BLOCK_SIZE) * BLOCK_SIZE
        require(allocSize <= KitData.MAX_SAMPLE_BYTES) {
            "Sample '$name' exceeds the 4.00 MB per-sample hardware limit."
        }

        val paddedAudio = encodePlanarPcm(audio, ch, allocSize)

        // 36-byte TONE entry
        val toneEntry = ByteArray(36)
        val name16 = formatAsciiName(name, 16, uppercase = false)
        System.arraycopy(name16, 0, toneEntry, 0, 16)
        toneEntry[16] = category.coerceIn(0, KitData.CATEGORIES.size - 1).toByte()
        toneEntry[17] = 2

        // 64-byte PCMT entry
        val channelBytes = frames * 2
        val rightAddr = if (ch == 2) addr + channelBytes else addr
        val pcmtEntry = ByteArray(64)
        val pbb = ByteBuffer.wrap(pcmtEntry).order(ByteOrder.LITTLE_ENDIAN)
        pbb.putInt(0x00, addr)
        pbb.putInt(0x04, rightAddr)
        pbb.putInt(0x08, channelBytes)
        pbb.putInt(0x0C, 0)
        pbb.putInt(0x10, frames - 1)
        pbb.putInt(0x14, frames - 1)
        pbb.putInt(0x18, sampleRate)
        pcmtEntry[0x1C] = ch.toByte()
        pcmtEntry[0x1D] = 0x12
        val dev12 = ByteArray(12)
        System.arraycopy(devId, 0, dev12, 0, minOf(12, devId.size))
        System.arraycopy(dev12, 0, pcmtEntry, 0x20, 12)

        return EncodedSampleRecord(toneEntry, pcmtEntry, paddedAudio)
    }

    fun serializeKit(kit: KitData): ByteArray = encodeKit(kit, forHardware = true)

    // The local reader supports zero samples, while hardware import requires at least one.
    fun serializeAutosave(kit: KitData): ByteArray = encodeKit(kit, forHardware = false)

    private fun encodeKit(kit: KitData, forHardware: Boolean): ByteArray {
        val padCount = kit.padCount
        val padIds = if (kit.machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS

        val toneOut = ByteArrayOutputStream()
        val pcmtOut = ByteArrayOutputStream()
        val waveOut = ByteArrayOutputStream()
        val toneIds = mutableListOf<Int>()
        var numUser = 0
        var addr = kit.baseAddress

        for (i in 0 until padCount) {
            val pid = padIds[i]
            val slot = kit.slots.getOrNull(i) ?: PadSlot(i, pid)
            val slotAudio = slot.audio
            if (slot.isUserSample && slotAudio != null) {
                val rec = encodeSampleRecord(
                    name = slot.name.ifEmpty { pid },
                    audio = slotAudio,
                    channels = slot.channels,
                    sampleRate = slot.sampleRate,
                    addr = addr,
                    devId = kit.devId,
                    category = slot.category
                )
                toneOut.write(rec.toneEntry)
                pcmtOut.write(rec.pcmtEntry)

                val smplHeader = ByteArray(16)
                System.arraycopy(SMPL_MAGIC, 0, smplHeader, 0, 4)
                val sbb = ByteBuffer.wrap(smplHeader).order(ByteOrder.LITTLE_ENDIAN)
                sbb.putInt(4, rec.paddedAudio.size)
                sbb.putInt(8, calculateCrc32(rec.paddedAudio).toInt())
                sbb.putInt(12, calculateCrc32(smplHeader, 0, 12).toInt())

                waveOut.write(smplHeader)
                waveOut.write(rec.paddedAudio)

                toneIds.add(KitData.USER_TONE_BASE + numUser)
                numUser++
                addr += rec.paddedAudio.size
            } else {
                val defaultRom = KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27
                val rawRom = slot.romToneId ?: defaultRom
                val romId = if (rawRom in 0 until KitData.USER_TONE_BASE) rawRom else defaultRom
                toneIds.add(romId)
            }
        }

        require(!forHardware || numUser > 0) {
            "A ${kit.extension} kit file requires at least 1 user sample; the ${kit.machine.displayName} fails with a Read Error when importing kits without audio."
        }

        val totalPcmBytes = (addr.toLong() and 0xFFFFFFFFL) - (kit.baseAddress.toLong() and 0xFFFFFFFFL)
        require(totalPcmBytes in 0L..KitData.MAX_KIT_BYTES.toLong()) {
            "Kit '${kit.name}' exceeds the 12.00 MB (96-block) hardware limit. Enable Mono, 22.05 kHz, or Fit 1-Blk."
        }

        val kitBodyBytes = buildKitBody(kit, toneIds)
        val nameBytes = formatAsciiName(kit.name, 16, uppercase = false)

        val chunks = listOf(
            buildChunk("NAME", 1, 16, nameBytes),
            buildChunk("KIT ", 1, kitBodyBytes.size, kitBodyBytes),
            buildChunk("TONE", numUser, 36, toneOut.toByteArray()),
            buildChunk("PCMT", numUser, 64, pcmtOut.toByteArray()),
            buildChunk("WAVE", numUser, 0, waveOut.toByteArray(), computeBodyCrc = false)
        )

        val allChunkHeaders = ByteArray(chunks.size * CHUNK_HEADER_SIZE)
        for ((idx, pair) in chunks.withIndex()) {
            System.arraycopy(pair.first, 0, allChunkHeaders, idx * CHUNK_HEADER_SIZE, CHUNK_HEADER_SIZE)
        }
        val chunksCrc = calculateCrc32(allChunkHeaders).toInt()

        val fileHeader = ByteArray(HEADER_SIZE)
        System.arraycopy(T8K_MAGIC, 0, fileHeader, 0, 4)
        val fbb = ByteBuffer.wrap(fileHeader).order(ByteOrder.LITTLE_ENDIAN)
        fbb.putInt(0x04, 0)
        fbb.putInt(0x08, chunks.size)
        fbb.putInt(0x0C, 0)
        for (k in 0x10 until 0x20) fileHeader[k] = 0x20
        System.arraycopy(kit.devId, 0, fileHeader, 0x20, minOf(12, kit.devId.size))
        fbb.putInt(0x38, chunksCrc)
        val fileHeadCrc = calculateCrc32(fileHeader, 0, 0x3C).toInt()
        fbb.putInt(0x3C, fileHeadCrc)

        val finalOut = ByteArrayOutputStream(HEADER_SIZE + chunks.sumOf { it.first.size + it.second.size })
        finalOut.write(fileHeader)
        for ((h, b) in chunks) {
            finalOut.write(h)
            finalOut.write(b)
        }
        return finalOut.toByteArray()
    }

    private fun detectMachineFromKitChunk(kitBody: ByteArray, pathHint: String = ""): MachineType {
        val lower = pathHint.lowercase()
        if (lower.endsWith(".t6k")) return MachineType.TR_6S
        if (lower.endsWith(".t8k")) return MachineType.TR_8S
        if (kitBody.size >= INST_OFFSET + 11 * INST_STRIDE) {
            val start = INST_OFFSET + 6 * INST_STRIDE
            val end = INST_OFFSET + 11 * INST_STRIDE
            var anyNonZero = false
            for (k in start until end) {
                if (kitBody[k].toInt() != 0) {
                    anyNonZero = true
                    break
                }
            }
            if (!anyNonZero) return MachineType.TR_6S
        }
        return MachineType.TR_8S
    }

    fun readKitBytes(bytes: ByteArray, pathHint: String = ""): KitData {
        require(bytes.size >= HEADER_SIZE && bytes.copyOfRange(0, 4).contentEquals(T8K_MAGIC)) {
            "Not a valid Roland TR-8S (.t8k) or TR-6S (.t6k) file (missing 'T8K ' header)."
        }

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val expectedHeaderCrc = bb.getInt(0x3C).toLong() and 0xFFFFFFFFL
        val actualHeaderCrc = calculateCrc32(bytes, 0, 0x3C)
        require(expectedHeaderCrc == actualHeaderCrc) {
            String.format("File header CRC-32 mismatch: expected 0x%08X, got 0x%08X", expectedHeaderCrc, actualHeaderCrc)
        }

        val numChunks = bb.getInt(0x08)
        require(numChunks in 1..64) { "Invalid chunk count ($numChunks) in kit file." }
        val expectedChunksCrc = bb.getInt(0x38).toLong() and 0xFFFFFFFFL
        val chunks = mutableMapOf<String, Pair<Int, ByteArray>>()
        val headerConcat = ByteArrayOutputStream(numChunks * CHUNK_HEADER_SIZE)
        var pos = HEADER_SIZE

        for (c in 0 until numChunks) {
            require(pos.toLong() + CHUNK_HEADER_SIZE <= bytes.size.toLong()) { "Unexpected end of file while reading chunk headers." }
            headerConcat.write(bytes, pos, CHUNK_HEADER_SIZE)
            val tag = String(bytes, pos, 4, StandardCharsets.US_ASCII)
            val bodySize = bb.getInt(pos + 0x08)
            val itemCount = bb.getInt(pos + 0x10)
            val bodyCrc = bb.getInt(pos + 0x18).toLong() and 0xFFFFFFFFL
            val headerCrc = bb.getInt(pos + 0x1C).toLong() and 0xFFFFFFFFL

            val calcHcrc = calculateCrc32(bytes, pos, 28)
            require(headerCrc == calcHcrc) { "Chunk '$tag' header CRC-32 mismatch." }
            require(bodySize >= 0 && pos.toLong() + CHUNK_HEADER_SIZE + bodySize.toLong() <= bytes.size.toLong()) {
                "Chunk '$tag' truncated."
            }

            val body = bytes.copyOfRange(pos + CHUNK_HEADER_SIZE, pos + CHUNK_HEADER_SIZE + bodySize)
            if (bodyCrc != 0L) {
                val calcBcrc = calculateCrc32(body)
                require(bodyCrc == calcBcrc) { "Chunk '$tag' body CRC-32 mismatch." }
            }
            chunks[tag] = Pair(itemCount, body)
            pos += CHUNK_HEADER_SIZE + bodySize
        }

        if (expectedChunksCrc != 0L) {
            val actualChunksCrc = calculateCrc32(headerConcat.toByteArray())
            require(expectedChunksCrc == actualChunksCrc) {
                "File chunk-header directory CRC-32 mismatch."
            }
        }

        for (req in listOf("NAME", "KIT ", "TONE", "PCMT", "WAVE")) {
            require(chunks.containsKey(req)) { "Missing required chunk '$req' in kit file." }
        }

        val kitName = String(requireNotNull(chunks["NAME"]).second, StandardCharsets.US_ASCII).trimEnd(' ', '\u0000')
        val kitBody = requireNotNull(chunks["KIT "]).second
        val (ntone, toneBody) = requireNotNull(chunks["TONE"])
        val pcmtBody = requireNotNull(chunks["PCMT"]).second
        val waveBody = requireNotNull(chunks["WAVE"]).second

        require(kitBody.size >= KIT_CHUNK_SIZE) { "KIT chunk body too short." }
        require(ntone in 0..64) { "Invalid TONE sample count ($ntone)." }
        require(toneBody.size.toLong() >= ntone.toLong() * 36L && pcmtBody.size.toLong() >= ntone.toLong() * 64L) {
            "TONE/PCMT chunk bodies truncated for $ntone sample(s)."
        }

        val machine = detectMachineFromKitChunk(kitBody, pathHint)
        val padIds = if (machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
        val padCount = padIds.size

        data class ParsedSample(
            val name: String,
            val audio: ShortArray,
            val sampleRate: Int,
            val channels: Int,
            val category: Int
        )

        val kitBb = ByteBuffer.wrap(kitBody).order(ByteOrder.LITTLE_ENDIAN)
        val referencedSampleIndices = buildSet {
            for (i in 0 until padCount) {
                val toneId = kitBb.getShort(INST_OFFSET + i * INST_STRIDE).toInt() and 0xFFFF
                val userIndex = toneId - KitData.USER_TONE_BASE
                if (userIndex in 0 until ntone) add(userIndex)
            }
        }

        val parsedSamples = mutableMapOf<Int, ParsedSample>()
        val pcmtBb = ByteBuffer.wrap(pcmtBody).order(ByteOrder.LITTLE_ENDIAN)
        val waveBb = ByteBuffer.wrap(waveBody).order(ByteOrder.LITTLE_ENDIAN)
        var q = 0
        var declaredPcmBytes = 0L
        var decodedPcmBytes = 0L

        for (i in 0 until ntone) {
            val tOfs = i * 36
            val sName = String(toneBody, tOfs, 16, StandardCharsets.US_ASCII).trimEnd(' ', '\u0000')
            val sCat = toneBody[tOfs + 16].toInt() and 0xFF

            val pOfs = i * 64
            val leftAddr = pcmtBb.getInt(pOfs + 0x00)
            val rightAddr = pcmtBb.getInt(pOfs + 0x04)
            val endFrame = pcmtBb.getInt(pOfs + 0x10)
            val sRate = pcmtBb.getInt(pOfs + 0x18).let { if (it in 8000..192000) it else 44100 }
            val sCh = (pcmtBody[pOfs + 0x1C].toInt() and 0xFF).coerceIn(1, 2)

            require(q.toLong() + 16L <= waveBody.size.toLong() && waveBody.copyOfRange(q, q + 4).contentEquals(SMPL_MAGIC)) {
                "Corrupt or missing SMPL block #${i + 1}"
            }
            val smplSize = waveBb.getInt(q + 4)
            val smplDataCrc = waveBb.getInt(q + 8).toLong() and 0xFFFFFFFFL
            val smplHcrc = waveBb.getInt(q + 12).toLong() and 0xFFFFFFFFL

            require(calculateCrc32(waveBody, q, 12) == smplHcrc) { "SMPL #${i + 1} header CRC-32 mismatch." }
            require(smplSize in (2 * sCh)..KitData.MAX_SAMPLE_BYTES && q.toLong() + 16L + smplSize.toLong() <= waveBody.size.toLong()) {
                "SMPL #${i + 1} audio truncated or exceeds ${KitData.MAX_SAMPLE_BYTES / (1024 * 1024)} MB limit."
            }
            require(smplSize.toLong() <= KitData.MAX_KIT_BYTES.toLong() - declaredPcmBytes) {
                "SMPL audio total exceeds ${KitData.MAX_KIT_BYTES / (1024 * 1024)} MB kit limit."
            }
            declaredPcmBytes += smplSize.toLong()
            require(calculateCrc32(waveBody, q + 16, smplSize) == smplDataCrc) {
                "SMPL #${i + 1} audio payload CRC-32 mismatch."
            }

            if (i in referencedSampleIndices) {
                val maxPossibleFrames = smplSize / (2 * sCh)
                val nFramesLong = ((endFrame.toLong() and 0xFFFFFFFFL) + 1L).coerceAtLeast(1L)
                val actualFrames = minOf(nFramesLong, maxPossibleFrames.toLong()).toInt().coerceAtLeast(1)
                val audioByteCount = actualFrames.toLong() * sCh.toLong() * 2L
                require(audioByteCount <= KitData.MAX_KIT_BYTES.toLong() - decodedPcmBytes) {
                    "Referenced kit audio exceeds ${KitData.MAX_KIT_BYTES / (1024 * 1024)} MB limit."
                }
                decodedPcmBytes += audioByteCount

                val rawBlock = waveBody.copyOfRange(q + 16, q + 16 + smplSize)
                val planarDelta = (rightAddr.toLong() and 0xFFFFFFFFL) - (leftAddr.toLong() and 0xFFFFFFFFL)
                val rightByteOffset = if (sCh == 2 && planarDelta >= actualFrames * 2L &&
                    planarDelta + actualFrames * 2L <= smplSize.toLong()
                ) {
                    planarDelta.toInt()
                } else {
                    actualFrames * 2
                }
                parsedSamples[i] = ParsedSample(
                    sName,
                    decodePlanarPcm(rawBlock, sCh, actualFrames, rightByteOffset),
                    sRate,
                    sCh,
                    sCat
                )
            }
            q += 16 + smplSize
        }

        val slots = mutableListOf<PadSlot>()
        var assignedPcmBytes = 0L

        for (i in 0 until padCount) {
            val pid = padIds[i]
            val defaultRomId = KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27
            val defaultRomName = KitData.DEFAULT_ROM_NAMES[pid] ?: "909 TONE"
            val defaultCat = KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0

            val ofs = INST_OFFSET + i * INST_STRIDE
            val tid = kitBb.getShort(ofs).toInt() and 0xFFFF
            val userIdx = tid - KitData.USER_TONE_BASE
            val padColor = (kitBody[COLOR_OFFSET + i].toInt() and 0xFF).coerceIn(0, 11)

            val padLevel = (if (ofs + 2 < kitBody.size) kitBody[ofs + 2].toInt() and 0xFF else 100).coerceIn(0, 127)
            val padPan = (if (ofs + 3 < kitBody.size) kitBody[ofs + 3].toInt() and 0xFF else 64).coerceIn(0, 127)
            val padDecay = (if (ofs + 5 < kitBody.size) kitBody[ofs + 5].toInt() and 0xFF else 64).coerceIn(0, 127)
            val rawTune = if (ofs + 10 < kitBody.size) kitBody[ofs + 10].toInt() and 0xFF else 128
            val padTune = (rawTune - 128).coerceIn(-100, 100)

            val ps = parsedSamples[userIdx]
            if (ps != null) {
                assignedPcmBytes += ps.audio.size.toLong() * 2L
                require(assignedPcmBytes <= KitData.MAX_KIT_BYTES.toLong()) {
                    "Assigned kit audio exceeds ${KitData.MAX_KIT_BYTES / (1024 * 1024)} MB limit."
                }
                slots.add(
                    PadSlot(
                        index = i,
                        padId = pid,
                        name = ps.name.ifEmpty { pid },
                        audio = ps.audio.clone(),
                        sampleRate = ps.sampleRate,
                        channels = ps.channels,
                        category = ps.category.coerceIn(0, KitData.CATEGORIES.size - 1),
                        romToneId = defaultRomId,
                        color = padColor,
                        level = padLevel,
                        pan = padPan,
                        tune = padTune,
                        decay = padDecay
                    )
                )
            } else {
                val safeRomId = if (tid in 0 until KitData.USER_TONE_BASE) tid else defaultRomId
                val rName = if (safeRomId == defaultRomId) defaultRomName else "ROM TONE $safeRomId"
                slots.add(
                    PadSlot(
                        index = i,
                        padId = pid,
                        name = rName,
                        audio = null,
                        sampleRate = 44100,
                        channels = 1,
                        category = defaultCat,
                        romToneId = safeRomId,
                        color = padColor,
                        level = padLevel,
                        pan = padPan,
                        tune = padTune,
                        decay = padDecay
                    )
                )
            }
        }

        val baseAddr = if (ntone > 0) pcmtBb.getInt(0) else KitData.SAMPLE_MEM_BASE
        val devId = bytes.copyOfRange(0x20, 0x2C)

        return KitData(
            machine = machine,
            name = kitName.ifEmpty { "USER KIT" },
            slots = slots,
            kitBody = kitBody,
            devId = devId,
            baseAddress = baseAddr
        )
    }

    private fun decodePlanarPcm(
        data: ByteArray,
        channels: Int,
        frames: Int,
        rightByteOffset: Int = frames * 2
    ): ShortArray {
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        return if (channels == 1) {
            val out = ShortArray(frames)
            for (i in 0 until frames) {
                out[i] = bb.short
            }
            out
        } else {
            // Planar stereo: [L0..L(frames-1), ...padding..., R0..R(frames-1)] -> Interleaved [L0, R0, L1, R1...]
            val out = ShortArray(frames * 2)
            val leftShorts = ShortArray(frames)
            val rightShorts = ShortArray(frames)
            for (i in 0 until frames) leftShorts[i] = bb.short
            bb.position(rightByteOffset)
            for (i in 0 until frames) rightShorts[i] = bb.short
            for (i in 0 until frames) {
                out[i * 2] = leftShorts[i]
                out[i * 2 + 1] = rightShorts[i]
            }
            out
        }
    }

    private fun encodePlanarPcm(audio: ShortArray, channels: Int, targetBytes: Int): ByteArray {
        val out = ByteArray(targetBytes)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        if (channels == 1) {
            for (s in audio) {
                bb.putShort(s)
            }
        } else {
            // Interleaved [L0, R0, L1, R1] -> Planar [L0..Ln, R0..Rn]
            val frames = audio.size / 2
            for (i in 0 until frames) {
                bb.putShort(audio[i * 2])
            }
            for (i in 0 until frames) {
                bb.putShort(audio[i * 2 + 1])
            }
        }
        return out
    }

    fun convertKitMachine(src: KitData, targetMachine: MachineType): KitData {
        if (src.machine == targetMachine) return src.deepCopy()

        val targetPads = if (targetMachine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
        val byId = src.slots.associateBy { it.padId }
        val targetSet = targetPads.toSet()
        val unmappedUserSamples = src.slots.filter { it.isUserSample && it.padId !in targetSet }.toMutableList()

        val newSlots = mutableListOf<PadSlot>()
        for ((idx, pid) in targetPads.withIndex()) {
            val existing = byId[pid]
            if (existing != null) {
                newSlots.add(
                    PadSlot(
                        index = idx,
                        padId = pid,
                        name = existing.name,
                        audio = existing.audio?.clone(),
                        sampleRate = existing.sampleRate,
                        channels = existing.channels,
                        category = existing.category,
                        romToneId = existing.romToneId,
                        color = existing.color,
                        level = existing.level,
                        pan = existing.pan,
                        tune = existing.tune,
                        decay = existing.decay
                    )
                )
            } else {
                newSlots.add(
                    PadSlot(
                        index = idx,
                        padId = pid,
                        name = KitData.DEFAULT_ROM_NAMES[pid] ?: "909 TONE",
                        audio = null,
                        sampleRate = 44100,
                        channels = 1,
                        category = KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0,
                        romToneId = KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27,
                        color = KitData.DEFAULT_PAD_COLORS[pid] ?: 0
                    )
                )
            }
        }

        if (targetMachine == MachineType.TR_6S && unmappedUserSamples.isNotEmpty()) {
            for (slot in newSlots) {
                if (!slot.isUserSample && unmappedUserSamples.isNotEmpty()) {
                    val extra = unmappedUserSamples.removeAt(0)
                    slot.name = extra.name
                    slot.audio = extra.audio?.clone()
                    slot.sampleRate = extra.sampleRate
                    slot.channels = extra.channels
                    slot.category = extra.category
                    slot.color = extra.color
                    slot.level = extra.level
                    slot.pan = extra.pan
                    slot.tune = extra.tune
                    slot.decay = extra.decay
                }
            }
        }

        return KitData(
            machine = targetMachine,
            name = src.name,
            slots = newSlots,
            kitBody = null,
            devId = src.devId.clone(),
            baseAddress = src.baseAddress
        )
    }

    fun generateCompanionManifest(kit: KitData): String {
        val padCount = kit.padCount
        val padIds = if (kit.machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
        val kitNameStr = String(formatAsciiName(kit.name, 16, false), StandardCharsets.US_ASCII)

        val sb = StringBuilder()
        sb.append("; Kit List  Version 1.00\r\n\r\n[KIT]\r\n")
        sb.append("1 = \"$kitNameStr\"\r\n")

        val userPadIndices = mutableListOf<Int>()
        for (i in 0 until padCount) {
            if (kit.slots.getOrNull(i)?.isUserSample == true) userPadIndices.add(i)
        }

        for (i in 0 until padCount) {
            val slot = kit.slots.getOrNull(i) ?: continue
            val padShort = padIds[i]
            val sNameStr = String(
                formatAsciiName(slot.name.ifEmpty { KitData.DEFAULT_ROM_NAMES[padShort] ?: padShort }, 16, false),
                StandardCharsets.US_ASCII
            )
            val usIdx = userPadIndices.indexOf(i)
            if (usIdx >= 0) {
                sb.append("; $padShort \"$sNameStr\"\t(US ${usIdx + 1})\r\n")
            } else {
                sb.append("; $padShort \"$sNameStr\"\r\n")
            }
        }
        sb.append(";\r\n\r\n[USER SAMPLE TONE]\r\n")
        for ((k, padIdx) in userPadIndices.withIndex()) {
            val slot = kit.slots.getOrNull(padIdx) ?: continue
            val sNameStr = String(formatAsciiName(slot.name, 16, false), StandardCharsets.US_ASCII)
            val catName = KitData.CATEGORIES.getOrElse(slot.category.coerceIn(0, KitData.CATEGORIES.size - 1)) { "IMPORT" }
            sb.append("${k + 1} = \"$sNameStr\" ;\t$catName\r\n")
        }
        return sb.toString()
    }

    fun encodeWavBytes(audio: ShortArray, sampleRate: Int, channels: Int): ByteArray {
        val ch = channels.coerceIn(1, 2)
        val sampleCount = (audio.size / ch) * ch
        val dataSize = sampleCount * 2
        val byteRate = sampleRate * ch * 2
        val blockAlign = ch * 2

        val bb = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(36 + dataSize)
        bb.put("WAVE".toByteArray(StandardCharsets.US_ASCII))
        bb.put("fmt ".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1.toShort()) // PCM
        bb.putShort(ch.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort(blockAlign.toShort())
        bb.putShort(16.toShort())
        bb.put("data".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(dataSize)
        for (i in 0 until sampleCount) {
            bb.putShort(audio[i])
        }
        return bb.array()
    }

    fun exportSdCardZip(kit: KitData, outputStream: OutputStream, includeWavs: Boolean = true) {
        val nonClosingOutput = object : java.io.FilterOutputStream(outputStream) {
            override fun write(b: ByteArray, off: Int, len: Int) {
                out.write(b, off, len)
            }
            override fun close() {
                out.flush()
            }
        }
        ZipOutputStream(nonClosingOutput).use { zip ->
            val machineDir = if (kit.machine == MachineType.TR_6S) "TR-6S" else "TR-8S"
            val safeKitName = kit.name.trim().replace(Regex("[^a-zA-Z0-9_]+"), "_").trim('_').ifEmpty { "USER_KIT" }
            val kitPrefix = "ROLAND/$machineDir/KIT"
            val samplePrefix = "ROLAND/$machineDir/SAMPLE"

            val kitBytes = serializeKit(kit)
            zip.putNextEntry(ZipEntry("$kitPrefix/$safeKitName${kit.extension}"))
            zip.write(kitBytes)
            zip.closeEntry()

            val manifest = generateCompanionManifest(kit)
            zip.putNextEntry(ZipEntry("$kitPrefix/$safeKitName.txt"))
            zip.write(manifest.toByteArray(StandardCharsets.US_ASCII))
            zip.closeEntry()

            if (includeWavs) {
                for (i in 0 until kit.padCount) {
                    val slot = kit.slots.getOrNull(i) ?: continue
                    val slotAudio = slot.audio
                    if (slot.isUserSample && slotAudio != null) {
                        val safeSampleName = slot.name.trim().replace(Regex("[^a-zA-Z0-9_]+"), "_").trim('_').ifEmpty { slot.padId }
                        val filename = String.format(java.util.Locale.ROOT, "%02d_%s_%s.wav", i + 1, slot.padId, safeSampleName)
                        val wavBytes = encodeWavBytes(slotAudio, slot.sampleRate, slot.channels)
                        zip.putNextEntry(ZipEntry("$samplePrefix/$filename"))
                        zip.write(wavBytes)
                        zip.closeEntry()
                    }
                }
            }
            zip.finish()
            zip.flush()
        }
    }

    fun parseKitFromBody(kitBody: ByteArray, machine: MachineType): KitData {
        val safeBody = if (kitBody.size < KIT_CHUNK_SIZE) {
            val padded = ByteArray(KIT_CHUNK_SIZE)
            System.arraycopy(kitBody, 0, padded, 0, kitBody.size)
            padded
        } else kitBody

        val kitNameBytes = safeBody.copyOfRange(0, 16)
        val kitName = String(kitNameBytes, StandardCharsets.US_ASCII).trimEnd(' ', '\u0000').ifEmpty { "DUMPED KIT" }
        val padCount = machine.padCount
        val padIds = if (machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
        val kitBb = ByteBuffer.wrap(safeBody).order(ByteOrder.LITTLE_ENDIAN)
        check((0 until padCount).none { i ->
            (kitBb.getShort(INST_OFFSET + i * INST_STRIDE).toInt() and 0xFFFF) >= KitData.USER_TONE_BASE
        }) {
            "This hardware kit references user samples. Downloading user-sample data from TR-X is not supported; the existing kit was not replaced."
        }

        val slots = mutableListOf<PadSlot>()
        for (i in 0 until padCount) {
            val pid = padIds[i]
            val defaultRomId = KitData.DEFAULT_ROM_TONE_IDS[pid] ?: 27
            val defaultRomName = KitData.DEFAULT_ROM_NAMES[pid] ?: "909 TONE"
            val defaultCat = KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0

            val ofs = INST_OFFSET + i * INST_STRIDE
            val tid = kitBb.getShort(ofs).toInt() and 0xFFFF
            val safeRomId = if (tid in 0 until KitData.USER_TONE_BASE) tid else defaultRomId
            val padColor = (safeBody[COLOR_OFFSET + i].toInt() and 0xFF).coerceIn(0, 11)

            val padLevel = (if (ofs + 2 < safeBody.size) safeBody[ofs + 2].toInt() and 0xFF else 100).coerceIn(0, 127)
            val padPan = (if (ofs + 3 < safeBody.size) safeBody[ofs + 3].toInt() and 0xFF else 64).coerceIn(0, 127)
            val padDecay = (if (ofs + 5 < safeBody.size) safeBody[ofs + 5].toInt() and 0xFF else 64).coerceIn(0, 127)
            val rawTune = if (ofs + 10 < safeBody.size) safeBody[ofs + 10].toInt() and 0xFF else 128
            val padTune = (rawTune - 128).coerceIn(-100, 100)

            val rName = if (safeRomId == defaultRomId) defaultRomName else "TONE $safeRomId"
            slots.add(
                PadSlot(
                    index = i,
                    padId = pid,
                    name = rName,
                    audio = null,
                    sampleRate = 44100,
                    channels = 1,
                    category = defaultCat,
                    romToneId = safeRomId,
                    color = padColor,
                    level = padLevel,
                    pan = padPan,
                    tune = padTune,
                    decay = padDecay
                )
            )
        }

        return KitData(
            machine = machine,
            name = kitName,
            slots = slots,
            kitBody = safeBody
        )
    }
}
