package com.dedanche.sp404companion.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ChopMode(val label: String) {
    TRANSIENT_AUTO("TRANSIENT AUTO"),
    EQUAL_16("16 EQUAL CHOPS"),
    EQUAL_8("8 EQUAL CHOPS"),
    SINGLE_PAD("SINGLE PAD (1X)")
}

/**
 * Pure-Kotlin RIFF/WAVE decoder supporting 8/16/24-bit PCM and 32-bit IEEE Float WAV files
 * (including WAVE_FORMAT_EXTENSIBLE), resampled to 48 kHz for import and unit-testable slicing.
 */
object WavFileDecoder {

    fun readRiff(input: java.io.InputStream, maxBytes: Int, checkCancelled: () -> Unit): ByteArray? {
        fun fill(bytes: ByteArray, start: Int): Boolean {
            var offset = start
            while (offset < bytes.size) {
                checkCancelled()
                val count = input.read(bytes, offset, minOf(bytes.size - offset, 64 * 1024))
                if (count < 0) return false
                if (count == 0) {
                    val byte = input.read()
                    if (byte < 0) return false
                    bytes[offset++] = byte.toByte()
                } else {
                    offset += count
                }
            }
            return true
        }

        val header = ByteArray(12)
        if (!fill(header, 0) ||
            String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
        ) return null

        val declared = (ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(4).toLong() and 0xFFFFFFFFL) + 8
        require(declared in header.size.toLong()..maxBytes.toLong()) {
            if (declared > maxBytes) "WAV exceeds import size limit" else "Incomplete WAV file"
        }
        // Read the declared RIFF container into one buffer, ignoring bytes beyond it.
        val bytes = OfflineFloatAdmission.bytes(declared.toInt())
        header.copyInto(bytes)
        require(fill(bytes, header.size) && completeRiff(bytes, checkCancelled)) { "Incomplete WAV file" }
        return bytes
    }

    private data class ResampleKernelKey(val quantizedStep: Long, val maxRadius: Int)
    private class CachedResampleKernel(val radius: Int, val tapCount: Int, val phases: Int, val table: DoubleArray)
    private val kernelCache = object : LinkedHashMap<ResampleKernelKey, CachedResampleKernel>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ResampleKernelKey, CachedResampleKernel>?): Boolean = size > 16
    }

    internal fun clearKernelCache() {
        synchronized(kernelCache) {
            kernelCache.clear()
        }
    }

    private fun cachedKernel(step: Double, maxRadius: Int, checkCancelled: () -> Unit): CachedResampleKernel {
        val key = ResampleKernelKey(Math.round(step * 1_000_000.0), maxRadius)
        synchronized(kernelCache) {
            kernelCache[key]?.let { return it }
        }
        val design = RateConversionKernel(step, maxRadius = maxRadius)
        val radius = design.radius
        val tapCount = radius * 2 + 1
        val phases = 64
        val table = DoubleArray((phases + 1) * tapCount)
        for (p in 0..phases) {
            checkCancelled()
            val frac = p.toDouble() / phases
            val base = p * tapCount
            var norm = 0.0
            for (j in -radius..radius) {
                val w = design.weight(j - frac)
                table[base + j + radius] = w
                norm += w
            }
            if (norm > 1e-12) {
                val invNorm = 1.0 / norm
                for (k in 0 until tapCount) table[base + k] *= invNorm
            }
        }
        val built = CachedResampleKernel(radius, tapCount, phases, table)
        synchronized(kernelCache) {
            kernelCache[key] = built
        }
        return built
    }

    fun resampleFloat(input: FloatArray, channels: Int, sourceRate: Int, targetRate: Int, checkCancelled: () -> Unit = {}, maxOutputFrames: Int = 12_582_912): FloatArray {
        require(channels in 1..2 && input.size % channels == 0 && sourceRate > 0 && targetRate > 0)
        require(maxOutputFrames > 0)
        checkCancelled()
        if (input.isEmpty()) return input
        val frames = input.size / channels
        if (sourceRate == targetRate) {
            val limit = minOf(frames, maxOutputFrames, 12_582_912 / channels)
            return OfflineFloatAdmission.floats(limit * channels) { index ->
                if ((index and 8191) == 0) checkCancelled()
                val value = input[index]
                if (value.isFinite()) value else 0f
            }
        }
        val count = (frames.toLong() * targetRate / sourceRate).coerceIn(1L, minOf(maxOutputFrames.toLong(), 12_582_912L / channels)).toInt()
        val output = OfflineFloatAdmission.floats(count * channels)
        // Isolate invalid source samples before convolution to avoid spreading a NaN
        // over a full FIR window. Clean input uses its original storage.
        var source = input
        for (index in input.indices) {
            if ((index and 8191) == 0) checkCancelled()
            if (!input[index].isFinite()) {
                if (source === input) source = OfflineFloatAdmission.copy(input, input.size)
                source[index] = 0f
            }
        }
        val step = sourceRate.toDouble() / targetRate
        val kernel = cachedKernel(step, maxRadius = 512, checkCancelled = checkCancelled)
        val radius = kernel.radius
        val tapCount = kernel.tapCount
        val phases = kernel.phases
        val table = kernel.table
        for (f in 0 until count) {
            if ((f and 255) == 0) checkCancelled()
            val position = f * step
            val center = position.toInt()
            val scaledPhase = (position - center) * phases
            val p0 = scaledPhase.toInt().coerceIn(0, phases - 1)
            val alpha = scaledPhase - p0
            val oneMinusAlpha = 1.0 - alpha
            val row0 = p0 * tapCount
            val row1 = (p0 + 1) * tapCount
            val firstIdx = center - radius
            val interior = firstIdx >= 0 && firstIdx + tapCount <= frames
            if (channels == 1) {
                var sum = 0.0
                if (interior) {
                    for (k in 0 until tapCount) {
                        sum += source[firstIdx + k] * (table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha)
                    }
                } else {
                    for (k in 0 until tapCount) {
                        val idx = (firstIdx + k).coerceIn(0, frames - 1)
                        sum += source[idx] * (table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha)
                    }
                }
                output[f] = sum.toFloat()
            } else {
                var sumL = 0.0
                var sumR = 0.0
                if (interior) {
                    var baseIdx = firstIdx * 2
                    for (k in 0 until tapCount) {
                        val w = table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha
                        sumL += source[baseIdx] * w
                        sumR += source[baseIdx + 1] * w
                        baseIdx += 2
                    }
                } else {
                    for (k in 0 until tapCount) {
                        val baseIdx = (firstIdx + k).coerceIn(0, frames - 1) * 2
                        val w = table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha
                        sumL += source[baseIdx] * w
                        sumR += source[baseIdx + 1] * w
                    }
                }
                output[f * 2] = sumL.toFloat()
                output[f * 2 + 1] = sumR.toFloat()
            }
        }
        return output
    }

    fun completeRiff(bytes: ByteArray): Boolean = completeRiff(bytes) {}

    private fun completeRiff(bytes: ByteArray, checkCancelled: () -> Unit): Boolean {
        if (bytes.size < 12) return false
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return false
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val limit = (header.getInt(4).toLong() and 0xFFFFFFFFL) + 8
        if (limit !in 12L..bytes.size.toLong()) return false
        var offset = 12L
        var chunks = 0
        while (offset + 8 <= limit) {
            if (chunks >= 65536) return false
            if ((chunks++ and 127) == 0) checkCancelled()
            val size = header.getInt(offset.toInt() + 4).toLong() and 0xFFFFFFFFL
            val end = offset + 8 + size
            if (end > limit) return false
            // Older 404BOOM WAV exports omitted the final pad byte of odd-sized audio data.
            offset = if (end == limit) end else end + (size and 1L)
        }
        return offset == limit
    }

    internal const val DEFAULT_FLOAT_BUDGET_BYTES = 48L * 1024 * 1024

    fun decodeOrNull(bytes: ByteArray, checkCancelled: () -> Unit = {}): DecodedAudio? =
        decode(bytes, DrumSynth.SAMPLE_RATE, checkCancelled)

    fun decodeAtSourceRate(bytes: ByteArray, checkCancelled: () -> Unit): DecodedAudio? =
        decode(bytes, null, checkCancelled)

    internal fun decodeWithFloatBudgetOrNull(
        bytes: ByteArray,
        maxFloatBytes: Long,
        checkCancelled: () -> Unit = {}
    ): DecodedAudio? = decode(bytes, DrumSynth.SAMPLE_RATE, checkCancelled, maxFloatBytes)

    private fun decode(
        bytes: ByteArray,
        playbackRate: Int?,
        checkCancelled: () -> Unit,
        maxFloatBytes: Long = DEFAULT_FLOAT_BUDGET_BYTES
    ): DecodedAudio? {
        if (bytes.size < 44) return null
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null
        if (String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null

        var audioFormat = -1
        var blockAlign = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riffEnd = (buf.getInt(4).toLong() and 0xFFFFFFFFL) + 8
        if (riffEnd !in 12L..bytes.size.toLong()) return null
        // Validate the entire RIFF in the same pass that reads the format.
        var chunks = 0
        while (pos.toLong() + 8 <= riffEnd) {
            if (chunks >= 65536) return null
            if (chunks++ % 128 == 0) checkCancelled()
            val chunkId = buf.getInt(pos)
            val chunkSizeU32 = buf.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val chunkDataStart = pos + 8
            val dataEnd = chunkDataStart.toLong() + chunkSizeU32
            val chunkEnd = if (dataEnd == riffEnd) dataEnd else dataEnd + (chunkSizeU32 and 1L)
            if (chunkEnd > riffEnd) return null
            val safeSize = chunkSizeU32.toInt()

            if (chunkId == 0x20746D66) { // "fmt " in little-endian order
                if (safeSize < 16 || safeSize == 17 || audioFormat != -1) return null
                if (safeSize >= 18) {
                    val extra = buf.getShort(chunkDataStart + 16).toInt() and 0xFFFF
                    if (extra > safeSize - 18) return null
                }
                blockAlign = buf.getShort(chunkDataStart + 12).toInt() and 0xFFFF
                var fmt = buf.getShort(chunkDataStart).toInt() and 0xFFFF
                channels = buf.getShort(chunkDataStart + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(chunkDataStart + 4)
                bitsPerSample = buf.getShort(chunkDataStart + 14).toInt() and 0xFFFF
                if (fmt == 0xFFFE) {
                    if (safeSize < 40) return null
                    val validBits = buf.getShort(chunkDataStart + 18).toInt() and 0xFFFF
                    if (validBits > bitsPerSample) return null
                    val extensionSize = buf.getShort(chunkDataStart + 16).toInt() and 0xFFFF
                    if (extensionSize < 22 || extensionSize > safeSize - 18) return null
                    val guid = bytes.copyOfRange(chunkDataStart + 24, chunkDataStart + 40)
                    val waveGuidSuffix = byteArrayOf(0, 0, 0, 0, 0, 0, 0x10, 0, 0x80.toByte(),
                        0, 0, 0xAA.toByte(), 0, 0x38, 0x9B.toByte(), 0x71)
                    val subFormat = guid[0].toInt()
                    waveGuidSuffix[0] = guid[0]
                    if ((subFormat != 1 && subFormat != 3) || !guid.contentEquals(waveGuidSuffix)) return null
                    fmt = subFormat
                }
                audioFormat = fmt
            } else if (chunkId == 0x61746164) { // "data"
                if (dataOffset >= 0) return null
                dataOffset = chunkDataStart
                dataSize = safeSize
            }

            pos = chunkEnd.toInt()
        }

        if (pos.toLong() != riffEnd || dataOffset < 0 || dataSize <= 0 || channels !in 1..2 || sampleRate !in 8000..192000) {
            return null
        }

        val bytesPerSample = when {
            audioFormat == 1 && bitsPerSample in setOf(8, 16, 24, 32) -> bitsPerSample / 8
            audioFormat == 3 && bitsPerSample == 32 -> 4
            else -> return null
        }
        val frameBytes = bytesPerSample * channels
        if (blockAlign != frameBytes || dataSize % frameBytes != 0) return null
        val frames = dataSize.toLong() / frameBytes
        val targetRate = playbackRate ?: sampleRate
        val maxSamples = 48L * 1024 * 1024 / Short.SIZE_BYTES
        val targetFrames = (frames * targetRate / sampleRate).coerceAtLeast(1L)
        if (frames * channels > maxSamples || targetFrames * channels > maxSamples) return null

        // Bound simultaneous source, resampled and playback buffers.
        // 24/32-bit inputs keep the Float32 path; 8/16-bit resampled inputs fall back to
        // direct ShortArray resampling when the Float32 working set exceeds maxFloatBytes.
        val floatBytes = if (sampleRate == targetRate) frames * channels * 6 else (frames * 4 + targetFrames * 6) * channels
        val highResolution = if (bitsPerSample >= 24) {
            if (floatBytes > maxFloatBytes) return null
            true
        } else if (sampleRate != targetRate) {
            if (floatBytes <= maxFloatBytes) {
                true
            } else {
                if ((frames + targetFrames) * channels * Short.SIZE_BYTES > 48L * 1024 * 1024) return null
                false
            }
        } else {
            false
        }
        val pcmFloat = if (highResolution) FloatArray((frames * channels).toInt()) { i ->
            if (i % 4096 == 0) checkCancelled()
            val offset = dataOffset + i * bytesPerSample
            when {
                // Preserve float headroom while bounding hostile magnitudes before resampling.
                audioFormat == 3 -> buf.getFloat(offset).let { if (it.isFinite()) it.coerceIn(-32f, 32f) else 0f }
                bitsPerSample == 8 -> ((bytes[offset].toInt() and 255) - 128) / 128f
                bitsPerSample == 16 -> buf.getShort(offset) / 32768f
                bitsPerSample == 24 -> {
                    val v = (bytes[offset + 2].toInt() shl 16) or
                        ((bytes[offset + 1].toInt() and 255) shl 8) or (bytes[offset].toInt() and 255)
                    v / 8388608f
                }
                else -> (buf.getInt(offset) / 2147483648.0).toFloat()
            }
        } else null

        val finalFloat = pcmFloat?.let { if (sampleRate == targetRate) it else resampleFloat(it, channels, sampleRate, targetRate, checkCancelled) }
        val decodedShorts: ShortArray = if (sampleRate != targetRate && finalFloat != null) ShortArray(finalFloat.size) { i ->
            if (i % 4096 == 0) checkCancelled()
            (finalFloat[i].coerceIn(-1f, 1f) * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
        } else {
            val rawShorts = when (audioFormat) {
                1 -> when (bitsPerSample) {
                    8 -> ShortArray(dataSize) { i ->
                        if (i % 4096 == 0) checkCancelled()
                        val unsigned = bytes[dataOffset + i].toInt() and 0xFF
                        ((unsigned - 128) shl 8).coerceIn(-32768, 32767).toShort()
                    }
                    16 -> {
                        val count = dataSize / 2
                        ShortArray(count) { i ->
                            if (i % 4096 == 0) checkCancelled()
                            buf.getShort(dataOffset + i * 2)
                        }
                    }
                    24 -> {
                        val count = dataSize / 3
                        ShortArray(count) { i ->
                            if (i % 4096 == 0) checkCancelled()
                            val b0 = bytes[dataOffset + i * 3].toInt() and 0xFF
                            val b1 = bytes[dataOffset + i * 3 + 1].toInt() and 0xFF
                            val b2 = bytes[dataOffset + i * 3 + 2].toInt() // signed high byte
                            val v24 = (b2 shl 16) or (b1 shl 8) or b0
                            (v24 shr 8).coerceIn(-32768, 32767).toShort()
                        }
                    }
                    32 -> {
                        val count = dataSize / 4
                        ShortArray(count) { i ->
                            if (i % 4096 == 0) checkCancelled()
                            val v32 = buf.getInt(dataOffset + i * 4)
                            (v32 shr 16).coerceIn(-32768, 32767).toShort()
                        }
                    }
                    else -> return null
                }
                3 -> if (bitsPerSample == 32) {
                    val count = dataSize / 4
                    ShortArray(count) { i ->
                        if (i % 4096 == 0) checkCancelled()
                        val f = buf.getFloat(dataOffset + i * 4)
                        val safe = if (f.isFinite()) f.coerceIn(-1.0f, 1.0f) else 0f
                        (safe * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
                    }
                } else {
                    return null
                }
                else -> return null
            }
            if (sampleRate != targetRate) PcmResampler.resample(rawShorts, channels, sampleRate, targetRate, checkCancelled)
            else rawShorts
        }

        if (decodedShorts.isEmpty()) return null

        val finalPcm = decodedShorts

        val totalFrames = finalPcm.size / channels
        if (totalFrames <= 0) return null
        val durationMs = (totalFrames * 1000L) / targetRate
        val peaks = generateWaveformPeaks(finalPcm, channels, 800)
        return DecodedAudio(
            pcmData = finalPcm,
            channels = channels,
            sampleRate = targetRate,
            totalFrames = totalFrames,
            durationMs = durationMs,
            peaks = peaks,
            pcmFloat = finalFloat
        )
    }
}
