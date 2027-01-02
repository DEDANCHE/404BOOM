package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.RenderCancellation
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-JVM Sample Chain builder (16 equidistant slices):
 * - Single RIFF WAV with embedded `cue ` + `LIST`/`adtl`/`labl` slice markers (Ableton Simpler, Reaper, etc.)
 * - Elektron Octatrack `.ot` sidecar binary (832 bytes, big-endian `DPS1SMPA` + checksum)
 * - Compatible with Digitakt / OP-1 / SP-404 equal-grid workflows.
 */
object SampleChainBuilder {
    const val SLICE_COUNT = 16
    const val SAMPLE_RATE = 48000
    const val OCTATRACK_SAMPLE_RATE = 44100
    const val MAX_TOTAL_PCM_BYTES = 128L * 1024L * 1024L
    const val OT_FILE_SIZE = 832
    const val OT_NO_LOOP = -1 // 0xFFFFFFFF

    private val NON_ASCII_LABEL = Regex("[^A-Za-z0-9 _-]+")

    data class SampleChainBundle(
        val baseName: String,
        val wavBytes: ByteArray,
        val otBytes: ByteArray,
        val readmeText: String,
        val sliceFrames: Int,
        val totalFrames: Int,
        val channels: Int,
        val sampleRate: Int
    )

    fun buildChain(
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        exportStereo: Boolean,
        @Suppress("UNUSED_PARAMETER") shapingConfig: KitShapingConfig? = null,
        sampleRate: Int = OCTATRACK_SAMPLE_RATE,
        inputSampleRate: Int = SAMPLE_RATE
    ): SampleChainBundle {
        require(sampleRate > 0 && inputSampleRate > 0) { "Invalid sample rate" }
        val activePads = pads.take(SLICE_COUNT)
        require(activePads.any { it.pcm.isNotEmpty() }) { "No audio to export in sample chain" }

        val channels = if (exportStereo) 2 else 1
        val resolvedPads = Array<ShortArray?>(SLICE_COUNT) { null }
        val sliceNames = Array(SLICE_COUNT) { i ->
            RenderCancellation.checkpoint(i)
            val pad = activePads.getOrNull(i)
            if (pad != null && pad.pcm.isNotEmpty()) {
                val basePcm = resolvePadPcm(pad, exportStereo)
                val pcm = if (sampleRate != inputSampleRate) {
                    PcmResampler.resample(basePcm, channels, inputSampleRate, sampleRate) {
                        RenderCancellation.checkpoint(i)
                    }
                } else basePcm
                resolvedPads[i] = pcm
                sanitizeLabel("PAD %02d %s".format(Locale.ROOT, i + 1, pad.name))
            } else {
                "PAD %02d EMPTY".format(Locale.ROOT, i + 1)
            }
        }

        val maxFrames = resolvedPads.maxOfOrNull { arr ->
            if (arr == null) 0 else arr.size / channels
        } ?: 0
        val sliceFrames = maxOf(1, maxFrames)
        val totalFramesLong = sliceFrames.toLong() * SLICE_COUNT.toLong()
        val totalBytesLong = totalFramesLong * channels.toLong() * 2L
        require(totalBytesLong <= MAX_TOTAL_PCM_BYTES && totalBytesLong < Int.MAX_VALUE - 4096L) {
            "Sample chain exceeds maximum safe WAV size"
        }
        val totalFrames = totalFramesLong.toInt()

        val chainPcm = ShortArray(totalFrames * channels)
        for (i in 0 until SLICE_COUNT) {
            val src = resolvedPads[i] ?: continue
            val dstOffset = i * sliceFrames * channels
            src.copyInto(chainPcm, destinationOffset = dstOffset, startIndex = 0, endIndex = src.size)
        }

        val wavBytes = buildCueWav(chainPcm, channels, sampleRate, sliceFrames, sliceNames)
        val otBytes = buildOctatrackOt(totalFrames, sliceFrames, suggestedBpm, sampleRate)
        val baseName = "${MultiSamplerPresetBuilder.safePresetBaseName(bankChar, genreTag)}_CHAIN"
        val readmeText = buildReadme(
            baseName = baseName,
            bankChar = bankChar,
            genreTag = genreTag,
            suggestedBpm = suggestedBpm,
            sliceNames = sliceNames,
            sliceFrames = sliceFrames,
            totalFrames = totalFrames,
            channels = channels,
            sampleRate = sampleRate
        )

        return SampleChainBundle(
            baseName = baseName,
            wavBytes = wavBytes,
            otBytes = otBytes,
            readmeText = readmeText,
            sliceFrames = sliceFrames,
            totalFrames = totalFrames,
            channels = channels,
            sampleRate = sampleRate
        )
    }

    fun exportSampleChainZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        exportStereo: Boolean = false,
        sampleRate: Int = OCTATRACK_SAMPLE_RATE,
        inputSampleRate: Int = SAMPLE_RATE,
        includeIndividualWavs: Boolean = false
    ) {
        val bundle = buildChain(
            bankChar = bankChar,
            genreTag = genreTag,
            suggestedBpm = suggestedBpm,
            pads = pads,
            exportStereo = exportStereo,
            sampleRate = sampleRate,
            inputSampleRate = inputSampleRate
        )
        val channels = if (exportStereo) 2 else 1
        ZipOutputStream(outputStream).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry("${bundle.baseName}.wav"))
            zip.write(bundle.wavBytes)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("${bundle.baseName}.ot"))
            zip.write(bundle.otBytes)
            zip.closeEntry()

            if (includeIndividualWavs) {
                pads.take(SLICE_COUNT).forEachIndexed { idx, pad ->
                    RenderCancellation.checkpoint(idx)
                    if (pad.pcm.isEmpty()) return@forEachIndexed
                    val basePcm = resolvePadPcm(pad, exportStereo)
                    val pcm = if (sampleRate != inputSampleRate) {
                        PcmResampler.resample(basePcm, channels, inputSampleRate, sampleRate) {
                            RenderCancellation.checkpoint(idx)
                        }
                    } else basePcm
                    val sliceName = sanitizeLabel(pad.name).replace(' ', '_')
                    val entryName = "SLICES/%02d_%s.wav".format(Locale.ROOT, idx + 1, sliceName)
                    zip.putNextEntry(ZipEntry(entryName))
                    zip.write(Sp404UsbProtocol.pcmToWav(pcm, WavBitFormat.PCM_16BIT, sampleRate, channels))
                    zip.closeEntry()
                }
            }

            zip.putNextEntry(ZipEntry("README_CHAIN.txt"))
            val extra = if (includeIndividualWavs) "\nSLICES/ contains the individual 16-bit ${sampleRate} Hz WAV slices.\n" else ""
            zip.write((bundle.readmeText + extra).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun resolvePadPcm(pad: KitPad, exportStereo: Boolean): ShortArray {
        if (!exportStereo) return pad.pcm
        val stereo = pad.stereoPcm
        if (stereo != null && stereo.size == pad.pcm.size * 2) return stereo
        val upmixed = ShortArray(pad.pcm.size * 2)
        for (i in pad.pcm.indices) {
            val s = pad.pcm[i]
            upmixed[i * 2] = s
            upmixed[i * 2 + 1] = s
        }
        return upmixed
    }

    private fun sanitizeLabel(raw: String): String =
        raw.replace(NON_ASCII_LABEL, " ").replace(Regex("\\s+"), " ").trim().take(24).ifBlank { "SLICE" }

    internal fun buildCueWav(
        pcm: ShortArray,
        channels: Int,
        sampleRate: Int,
        sliceFrames: Int,
        labels: Array<String>
    ): ByteArray {
        require(labels.size == SLICE_COUNT)
        val blockAlign = channels * 2
        val byteRate = sampleRate * blockAlign
        val dataSize = pcm.size * 2
        val cueChunkDataSize = 4 + 24 * SLICE_COUNT

        val labelPayloads = Array(SLICE_COUNT) { i ->
            val ascii = labels[i].toByteArray(Charsets.US_ASCII)
            ByteArray(ascii.size + 1).also { ascii.copyInto(it) }
        }
        var listDataSize = 4 // "adtl"
        for (payload in labelPayloads) {
            val subSize = 4 + payload.size // dwCuePointID (4) + null-terminated label
            val pad = subSize and 1
            listDataSize += 8 + subSize + pad
        }

        val totalSize = 12 + // RIFF header + WAVE
            (8 + 16) + // fmt
            (8 + dataSize) + // data
            (8 + cueChunkDataSize) + // cue
            (8 + listDataSize) // LIST

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        // RIFF header
        writeAscii(buf, "RIFF")
        buf.putInt(totalSize - 8)
        writeAscii(buf, "WAVE")

        // fmt chunk (16 bytes PCM)
        writeAscii(buf, "fmt ")
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign.toShort())
        buf.putShort(16)

        // data chunk
        writeAscii(buf, "data")
        buf.putInt(dataSize)
        for (i in pcm.indices) {
            if ((i and 65535) == 0) RenderCancellation.checkpoint(i)
            buf.putShort(pcm[i])
        }

        // cue chunk
        writeAscii(buf, "cue ")
        buf.putInt(cueChunkDataSize)
        buf.putInt(SLICE_COUNT)
        for (i in 0 until SLICE_COUNT) {
            val pos = i * sliceFrames
            buf.putInt(i + 1) // dwIdentifier (1-based)
            buf.putInt(pos) // dwPosition
            writeAscii(buf, "data") // fccChunk
            buf.putInt(0) // dwChunkStart
            buf.putInt(0) // dwBlockStart
            buf.putInt(pos) // dwSampleOffset
        }

        // LIST / adtl / labl chunks
        writeAscii(buf, "LIST")
        buf.putInt(listDataSize)
        writeAscii(buf, "adtl")
        for (i in 0 until SLICE_COUNT) {
            val payload = labelPayloads[i]
            val subSize = 4 + payload.size
            writeAscii(buf, "labl")
            buf.putInt(subSize)
            buf.putInt(i + 1) // dwCuePointID
            buf.put(payload)
            if ((subSize and 1) != 0) buf.put(0.toByte())
        }

        return buf.array()
    }

    internal fun buildOctatrackOt(
        totalFrames: Int,
        sliceFrames: Int,
        suggestedBpm: Int,
        sampleRate: Int
    ): ByteArray {
        val bpm = suggestedBpm.coerceIn(30, 300)
        val buf = ByteBuffer.allocate(OT_FILE_SIZE).order(ByteOrder.BIG_ENDIAN)

        // 0..15: FORM + 0x00000000 + DPS1SMPA
        writeAscii(buf, "FORM")
        buf.putInt(0)
        writeAscii(buf, "DPS1SMPA")

        // 16..22: version/header padding
        buf.put(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00))

        // 23..26: tempo (BPM * 24)
        buf.putInt(bpm * 24)

        // 27..34: trimLen & loopLen (25 units per beat = 100 per bar)
        val barsUnits = ((totalFrames.toDouble() * bpm / (sampleRate.toDouble() * 60.0)) * 25.0)
            .roundToLong()
            .coerceAtLeast(25L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        buf.putInt(barsUnits)
        buf.putInt(barsUnits)

        // 35..38: stretch (0 = Off)
        buf.putInt(0)
        // 39..42: loop (0 = Off)
        buf.putInt(0)
        // 43..44: gain (48 = 0.0 dB)
        buf.putShort(48)
        // 45: quantize (0xFF = Direct)
        buf.put(0xFF.toByte())
        // 46..49: trimStart
        buf.putInt(0)
        // 50..53: trimEnd
        buf.putInt(totalFrames)
        // 54..57: loopPoint
        buf.putInt(0)

        // 58..825: 64 slices (start, end, loopPoint) = 64 * 12 = 768 bytes
        for (i in 0 until 64) {
            if (i < SLICE_COUNT) {
                buf.putInt(i * sliceFrames)
                buf.putInt((i + 1) * sliceFrames)
                buf.putInt(OT_NO_LOOP)
            } else {
                buf.putInt(0)
                buf.putInt(0)
                buf.putInt(0)
            }
        }

        // 826..829: sliceCount
        buf.putInt(SLICE_COUNT)

        // 830..831: 16-bit unsigned sum checksum of bytes 16..829 inclusive
        val arr = buf.array()
        var sum = 0
        for (i in 16..829) {
            sum += arr[i].toInt() and 0xFF
        }
        buf.putShort((sum and 0xFFFF).toShort())
        return arr
    }

    private fun writeAscii(buf: ByteBuffer, text: String) {
        for (ch in text) buf.put(ch.code.toByte())
    }

    private fun buildReadme(
        baseName: String,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        sliceNames: Array<String>,
        sliceFrames: Int,
        totalFrames: Int,
        channels: Int,
        sampleRate: Int
    ): String = buildString {
        val sliceMs = (sliceFrames * 1000.0 / sampleRate).roundToInt()
        val totalMs = (totalFrames * 1000.0 / sampleRate).roundToInt()
        appendLine("404BOOM SAMPLE CHAIN [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
        appendLine("=================================================================")
        appendLine("FILE       : $baseName.wav + $baseName.ot")
        appendLine("FORMAT     : 16-BIT / ${sampleRate} Hz / ${if (channels == 2) "STEREO (2CH)" else "MONO (1CH)"}")
        appendLine("SLICES     : $SLICE_COUNT equidistant slices")
        appendLine("SLICE LEN  : $sliceFrames frames (~$sliceMs ms)")
        appendLine("TOTAL LEN  : $totalFrames frames (~$totalMs ms)")
        appendLine()
        appendLine("SLICE MAP:")
        sliceNames.forEachIndexed { i, name ->
            appendLine("  SLICE %02d (frame %7d) : %s".format(Locale.ROOT, i + 1, i * sliceFrames, name))
        }
        appendLine()
        appendLine("QUICK LOAD:")
        appendLine("  - Elektron Octatrack : copy BOTH .wav and .ot to the same CF card folder.")
        appendLine("  - Digitakt / OP-1    : load .wav and use equal 16-slice grid.")
        appendLine("  - Ableton / DAWs     : .wav includes embedded RIFF cue/LIST slice markers.")
    }
}
