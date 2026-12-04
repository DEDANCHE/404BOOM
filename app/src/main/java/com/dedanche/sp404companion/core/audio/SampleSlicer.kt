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

    internal fun readRiff(input: java.io.InputStream, maxBytes: Int, checkCancelled: () -> Unit): ByteArray? {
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
        require(fill(bytes, header.size) && completeRiff(bytes)) { "Incomplete WAV file" }
        return bytes
    }

    internal fun resampleFloat(input: FloatArray, channels: Int, sourceRate: Int, targetRate: Int, checkCancelled: () -> Unit = {}, maxOutputFrames: Int = 12_582_912): FloatArray {
        require(channels in 1..2 && input.size % channels == 0 && sourceRate > 0 && targetRate > 0)
        require(maxOutputFrames > 0)
        if (input.isEmpty()) return input
        val frames = input.size / channels
        if (sourceRate == targetRate) {
            val limit = minOf(frames, maxOutputFrames, 12_582_912 / channels)
            return if (limit == frames) input else input.copyOf(limit * channels)
        }
        val count = (frames.toLong() * targetRate / sourceRate).coerceIn(1L, minOf(maxOutputFrames.toLong(), 12_582_912L / channels)).toInt()
        val output = FloatArray(count * channels)
        val cutoff = min(1.0, targetRate.toDouble() / sourceRate) * 0.90
        val radius = kotlin.math.ceil(24 / cutoff).coerceAtMost(512.0).toInt()
        val tapCount = radius * 2 + 1
        // 64-phase precomputed polyphase Blackman-sinc filter bank (10-30x faster than per-sample trig).
        val phases = 64
        val table = DoubleArray((phases + 1) * tapCount)
        for (p in 0..phases) {
            val frac = p.toDouble() / phases
            val base = p * tapCount
            var norm = 0.0
            for (j in -radius..radius) {
                val x = j - frac
                val z = Math.PI * cutoff * x
                val window = if (abs(x) >= radius) 0.0 else 0.42 + 0.5 * kotlin.math.cos(Math.PI * x / radius) + 0.08 * kotlin.math.cos(2 * Math.PI * x / radius)
                val w = cutoff * (if (abs(z) < 1e-12) 1.0 else kotlin.math.sin(z) / z) * window
                table[base + j + radius] = w
                norm += w
            }
            if (norm > 1e-12) {
                val invNorm = 1.0 / norm
                for (k in 0 until tapCount) table[base + k] *= invNorm
            }
        }
        val step = sourceRate.toDouble() / targetRate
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
            if (channels == 1) {
                var sum = 0.0
                for (k in 0 until tapCount) {
                    val idx = (center + k - radius).coerceIn(0, frames - 1)
                    sum += input[idx] * (table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha)
                }
                output[f] = sum.toFloat()
            } else {
                var sumL = 0.0
                var sumR = 0.0
                for (k in 0 until tapCount) {
                    val baseIdx = (center + k - radius).coerceIn(0, frames - 1) * 2
                    val w = table[row0 + k] * oneMinusAlpha + table[row1 + k] * alpha
                    sumL += input[baseIdx] * w
                    sumR += input[baseIdx + 1] * w
                }
                output[f * 2] = sumL.toFloat()
                output[f * 2 + 1] = sumR.toFloat()
            }
        }
        return output
    }

    internal fun completeRiff(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val limit = (header.getInt(4).toLong() and 0xFFFFFFFFL) + 8
        if (limit !in 12L..bytes.size.toLong()) return false
        var offset = 12L
        while (offset + 8 <= limit) {
            val size = header.getInt(offset.toInt() + 4).toLong() and 0xFFFFFFFFL
            val end = offset + 8 + size
            if (end > limit) return false
            // Older 404BOOM WAV exports omitted the final pad byte of odd-sized audio data.
            offset = if (end == limit) end else end + (size and 1L)
        }
        return offset == limit
    }

    fun decodeOrNull(bytes: ByteArray, checkCancelled: () -> Unit = {}): DecodedAudio? =
        decode(bytes, DrumSynth.SAMPLE_RATE, checkCancelled)

    internal fun decodeAtSourceRate(bytes: ByteArray, checkCancelled: () -> Unit): DecodedAudio? =
        decode(bytes, null, checkCancelled)

    private fun decode(bytes: ByteArray, playbackRate: Int?, checkCancelled: () -> Unit): DecodedAudio? {
        if (bytes.size < 44) return null
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null
        if (String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE" || !completeRiff(bytes)) return null

        var audioFormat = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riffEnd = (buf.getInt(4).toLong() and 0xFFFFFFFFL) + 8
        if (riffEnd !in 12L..bytes.size.toLong()) return null
        while (pos.toLong() + 8 <= riffEnd) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSizeU32 = buf.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val chunkDataStart = pos + 8
            val dataEnd = chunkDataStart.toLong() + chunkSizeU32
            val chunkEnd = if (dataEnd == riffEnd) dataEnd else dataEnd + (chunkSizeU32 and 1L)
            if (chunkEnd > riffEnd) return null
            val safeSize = chunkSizeU32.toInt()

            if (chunkId == "fmt " && safeSize >= 16) {
                var fmt = buf.getShort(chunkDataStart).toInt() and 0xFFFF
                channels = buf.getShort(chunkDataStart + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(chunkDataStart + 4)
                bitsPerSample = buf.getShort(chunkDataStart + 14).toInt() and 0xFFFF
                if (fmt == 0xFFFE && safeSize >= 40) {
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
            } else if (chunkId == "data") {
                dataOffset = chunkDataStart
                dataSize = safeSize
                if (audioFormat != -1) break
            }

            pos = chunkEnd.toInt()
        }

        if (dataOffset < 0 || dataSize <= 0 || channels !in 1..2 || sampleRate !in 8000..192000) {
            return null
        }

        val bytesPerSample = when {
            audioFormat == 1 && bitsPerSample in setOf(8, 16, 24, 32) -> bitsPerSample / 8
            audioFormat == 3 && bitsPerSample == 32 -> 4
            else -> return null
        }
        val frameBytes = bytesPerSample * channels
        if (dataSize % frameBytes != 0) return null
        val frames = dataSize.toLong() / frameBytes
        val targetRate = playbackRate ?: sampleRate
        val maxSamples = 48L * 1024 * 1024 / Short.SIZE_BYTES
        val targetFrames = (frames * targetRate / sampleRate).coerceAtLeast(1L)
        if (frames * channels > maxSamples || targetFrames * channels > maxSamples) return null

        // Bound simultaneous source, resampled and playback buffers.
        val highResolution = bitsPerSample >= 24 || sampleRate != targetRate
        val floatBytes = if (sampleRate == targetRate) frames * channels * 6 else (frames * 4 + targetFrames * 6) * channels
        if (highResolution && floatBytes > 48L * 1024 * 1024) return null
        val pcmFloat = if (highResolution) FloatArray((frames * channels).toInt()) { i ->
            if (i % 4096 == 0) checkCancelled()
            val offset = dataOffset + i * bytesPerSample
            when {
                audioFormat == 3 -> buf.getFloat(offset).let { if (it.isFinite()) it else 0f }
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
        } else when (audioFormat) {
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

        if (decodedShorts.isEmpty()) return null


        val finalPcm = if (sampleRate != targetRate && finalFloat == null) {
            AudioDecoder.resampleLinear(decodedShorts, channels, sampleRate, targetRate, checkCancelled)
        } else {
            decodedShorts
        }

        val totalFrames = finalPcm.size / channels
        if (totalFrames <= 0) return null
        val durationMs = (totalFrames * 1000L) / targetRate
        val peaks = AudioDecoder.generatePeaks(finalPcm, channels, 800)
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

/**
 * Slices and resamples imported audio ([DecodedAudio]) into SP-404MKII-ready [KitPad] slots.
 */
object SampleSlicer {

    /**
     * Detects rhythmic/percussive transient frame indices in a 48 kHz mono float buffer.
     * Uses 5 ms hop RMS energy + high-frequency first-difference flux against an 80 ms local mean.
     */
    fun detectTransientFrames(
        mono: FloatArray,
        sampleRate: Int = DrumSynth.SAMPLE_RATE,
        sensitivity: Float = 0.5f,
        maxSlices: Int = 16,
        checkCancelled: () -> Unit = {}
    ): IntArray {
        if (maxSlices <= 0) return intArrayOf()
        if (mono.isEmpty()) return intArrayOf()
        val hop = (sampleRate / 200).coerceAtLeast(1) // 5 ms hop (~240 samples @ 48kHz)
        val numHops = (mono.size - 1) / hop + 1
        if (numHops < 4) return intArrayOf(0)

        val flux = FloatArray(numHops)
        var maxFlux = 0f
        for (h in 0 until numHops) {
            if (h % 64 == 0) checkCancelled()
            val start = h * hop
            val end = min(start + hop, mono.size)
            var sumSq = 0.0
            var diffSum = 0.0
            var prev = if (start > 0) mono[start - 1] else 0f
            for (i in start until end) {
                val x = mono[i]
                sumSq += x * x
                diffSum += abs(x - prev)
                prev = x
            }
            val n = (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq / n).toFloat()
            val hfFlux = (diffSum / n).toFloat()
            val score = rms + 0.5f * hfFlux
            flux[h] = score
            if (score > maxFlux) maxFlux = score
        }

        if (maxFlux <= 1e-5f) return intArrayOf(0)

        val sens = sensitivity.coerceIn(0.05f, 0.95f)
        val thresholdMult = 2.6f - sens * 1.45f // ~1.22 (sensitive) .. ~2.53 (strict)
        val noiseFloor = maxFlux * (0.08f - sens * 0.05f).coerceAtLeast(0.015f)
        val minSpacingHops = (0.065 * sampleRate / hop).roundToInt().coerceAtLeast(2) // >= 65 ms
        val avgWindow = 16 // ~80 ms

        data class Candidate(val hopIdx: Int, val strength: Float)
        val peaks = ArrayList<Candidate>()
        var lastAcceptedHop = -minSpacingHops

        for (h in 0 until numHops) {
            if (h % 64 == 0) checkCancelled()
            val cur = flux[h]
            if (cur <= noiseFloor || cur < flux.getOrElse(h - 1) { 0f } || h != 0 && cur < flux.getOrElse(h + 1) { 0f }) continue
            val lo = (h - avgWindow).coerceAtLeast(0)
            val hi = (h + 2).coerceAtMost(numHops)
            var localSum = 0f
            for (k in lo until hi) localSum += flux[k]
            val localMean = localSum / (hi - lo).coerceAtLeast(1)
            val openingHit = h == 0 && cur > noiseFloor
            if ((openingHit || cur > localMean * thresholdMult) && (h - lastAcceptedHop) >= minSpacingHops) {
                peaks.add(Candidate(h, cur))
                lastAcceptedHop = h
            }
        }

        if (peaks.isEmpty()) {
            // Fall back to first active frame above noise floor
            for (i in mono.indices) {
                if (i % 4096 == 0) checkCancelled()
                if (abs(mono[i]) > 0.01f) {
                    return intArrayOf(findNearestZeroCrossing(mono, i, sampleRate / 400))
                }
            }
            return intArrayOf(0)
        }

        val chosen = if (peaks.size > maxSlices) {
            peaks.sortedByDescending { it.strength }
                .take(maxSlices)
                .sortedBy { it.hopIdx }
        } else {
            peaks
        }

        val snapRadius = (sampleRate / 400).coerceAtLeast(16) // 2.5 ms zero-crossing snap
        val result = IntArray(chosen.size)
        for (i in chosen.indices) {
            val rawFrame = (chosen[i].hopIdx * hop - hop / 2).coerceIn(0, mono.lastIndex)
            result[i] = findNearestZeroCrossing(mono, rawFrame, snapRadius)
        }
        return result.distinct().sorted().toIntArray()
    }

    fun sliceIntoPads(
        decoded: DecodedAudio,
        baseName: String,
        mode: ChopMode = ChopMode.TRANSIENT_AUTO,
        sensitivity: Float = 0.5f,
        pitchSemitones: Float = 0f,
        colorMode: MasterColorMode = MasterColorMode.CLEAN,
        chokeGroup: Int = 1,
        maxPads: Int = 16,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        require(decoded.channels in 1..2 && decoded.sampleRate == DrumSynth.SAMPLE_RATE) { "Invalid import audio format" }
        require(decoded.pcmData.size % decoded.channels == 0) { "Incomplete PCM frame" }
        if (maxPads <= 0) return emptyList()
        val ch = decoded.channels
        val totalFrames = minOf(decoded.totalFrames, decoded.pcmData.size / ch).coerceAtLeast(0)
        if (totalFrames <= 0 || decoded.pcmData.isEmpty()) return emptyList()

        checkCancelled()
        val high = decoded.pcmFloat?.takeIf { it.size == decoded.pcmData.size }
        val maxSliceCount = maxPads.coerceIn(1, 16)
        val boundaries: List<Pair<Int, Int>> = when (mode) {
            ChopMode.SINGLE_PAD -> {
                val trimStart = trimLeadingSilenceFrame(decoded.pcmData, high, ch, totalFrames, checkCancelled)
                val trimEnd = trimTrailingSilenceFrame(decoded.pcmData, high, ch, totalFrames, trimStart, checkCancelled)
                listOf(trimStart to trimEnd)
            }
            ChopMode.EQUAL_8 -> equalGridBoundaries(totalFrames, min(8, maxSliceCount))
            ChopMode.EQUAL_16 -> equalGridBoundaries(totalFrames, min(16, maxSliceCount))
            ChopMode.TRANSIENT_AUTO -> {
                val spacing = (decoded.sampleRate * 0.065).roundToInt()
                val channelOnsets = (0 until ch).flatMap { channel ->
                    checkCancelled()
                    var hasSignal = false
                    val signal = FloatArray(totalFrames) { frame ->
                        if (frame % 4096 == 0) checkCancelled()
                        val sample = high?.get(frame * ch + channel) ?: (decoded.pcmData[frame * ch + channel] / 32768.0f)
                        if (abs(sample) > 1e-5f) hasSignal = true
                        sample
                    }
                    if (hasSignal) detectTransientFrames(signal, decoded.sampleRate, sensitivity, maxSliceCount, checkCancelled).toList()
                    else emptyList()
                }
                val onsets = mutableListOf<Int>()
                val scored = channelOnsets.distinct().map { frame ->
                    var peak = 0f
                    val end = min(totalFrames - 1, frame + 64)
                    for (k in frame..end) {
                        val amp = frameAmplitude(decoded.pcmData, high, ch, k)
                        if (amp > peak) peak = amp
                    }
                    frame to peak
                }.sortedByDescending { it.second }
                for ((frame, _) in scored) {
                    if (onsets.size == maxSliceCount) break
                    if (onsets.none { abs(frame - it) < spacing }) onsets.add(frame)
                }
                onsets.sort()
                if (onsets.isEmpty()) {
                    equalGridBoundaries(totalFrames, min(16, maxSliceCount))
                } else {
                    onsets.indices.map { idx ->
                        val start = onsets[idx]
                        val end = if (idx + 1 < onsets.size) onsets[idx + 1] else trimTrailingSilenceFrame(decoded.pcmData, high, ch, totalFrames, start, checkCancelled)
                        start to end.coerceAtLeast(start + 1)
                    }
                }
            }
        }

        val cleanBase = baseName.replace(Regex("[^A-Za-z0-9_-]"), "").take(10).ifEmpty { "SMP" }
        val maxPadFrames = decoded.sampleRate * 8 // cap individual imported pad slice at 8 seconds

        var outIdx = 0
        return boundaries.mapNotNull { (rawStart, rawEnd) ->
            checkCancelled()
            val start = rawStart.coerceIn(0, totalFrames - 1)
            val end = min(rawEnd.coerceIn(start + 1, totalFrames), start + maxPadFrames)
            val sliceFrames = end - start
            if (sliceFrames < 64) return@mapNotNull null

            if (high != null) {
                val slice = high.copyOfRange(start * ch, end * ch)
                val pitched = if (pitchSemitones.isFinite() && abs(pitchSemitones) >= 0.05f) {
                    val rate = (48000 * Math.pow(2.0, pitchSemitones.coerceIn(-48f, 48f) / 12.0)).roundToInt()
                    WavFileDecoder.resampleFloat(slice, ch, rate, 48000, checkCancelled, maxOutputFrames = maxPadFrames)
                } else slice
                val pitchedFrames = pitched.size / ch
                val fadeIn = min(96, pitchedFrames / 8)
                val fadeOut = min(384, pitchedFrames / 3)
                for (f in 0 until pitchedFrames) {
                    if (f % 4096 == 0) checkCancelled()
                    val gain = minOf(1f, f.toFloat() / fadeIn.coerceAtLeast(1), (pitchedFrames - 1 - f).toFloat() / fadeOut.coerceAtLeast(1))
                    for (c in 0 until ch) pitched[f * ch + c] *= gain
                }
                val colored = when {
                    colorMode == MasterColorMode.CLEAN -> pitched
                    ch == 2 -> {
                        val (l, r) = MasterColorProcessor.processStereoFloat(FloatArray(pitched.size / 2) { pitched[it * 2] }, FloatArray(pitched.size / 2) { pitched[it * 2 + 1] }, colorMode, decoded.sampleRate, checkCancelled)
                        FloatArray(l.size * 2) { if (it % 2 == 0) l[it / 2] else r[it / 2] }
                    }
                    else -> MasterColorProcessor.processFloat(pitched, colorMode, decoded.sampleRate, checkCancelled)
                }
                checkCancelled()
                val normalized = AudioDecoder.matchHeadroomFloat(colored, -14f)
                for (i in normalized.indices) {
                    if (i % 4096 == 0) checkCancelled()
                    normalized[i] = if (normalized[i].isFinite()) normalized[i].coerceIn(-1f, 1f) else 0f
                }
                val mono = if (ch == 2) FloatArray(normalized.size / 2) { (normalized[it * 2] + normalized[it * 2 + 1]) * 0.5f } else normalized
                fun quantize(a: FloatArray) = ShortArray(a.size) { (a[it] * 32768f).roundToInt().coerceIn(-32768, 32767).toShort() }
                val idx = outIdx++
                val name = if (boundaries.size == 1) cleanBase else "%s_%02d".format(cleanBase, idx + 1)
                val pad = KitPad(padIndex = idx, name = name.take(18), pcm = quantize(mono), stereoPcm = if (ch == 2) quantize(normalized) else null, muteGroup = chokeGroup.coerceIn(0, 10)).withFloatAudio(mono)
                return@mapNotNull if (ch == 2) pad.withStereoFloatAudio(normalized) else pad
            }

            val slicePcm = ShortArray(sliceFrames * ch)
            System.arraycopy(decoded.pcmData, start * ch, slicePcm, 0, sliceFrames * ch)

            val rawPitched = if (abs(pitchSemitones) >= 0.05f) {
                AudioDecoder.pitchShiftPcm(slicePcm, ch, pitchSemitones, checkCancelled)
            } else {
                slicePcm
            }
            val maxPitchedShorts = maxPadFrames * ch
            val pitched = if (rawPitched.size > maxPitchedShorts) rawPitched.copyOf(maxPitchedShorts) else rawPitched
            val pitchedFrames = pitched.size / ch
            // De-click 2 ms fade-in & 8 ms fade-out after pitch-shift and 8 s cap (matches float path)
            applyMicroFades(pitched, ch, fadeInFrames = min(96, pitchedFrames / 8), fadeOutFrames = min(384, pitchedFrames / 3))

            val colored = AudioDecoder.matchHeadroom(
                MasterColorProcessor.processInterleaved(pitched, ch, colorMode, decoded.sampleRate, checkCancelled),
                -14.0f,
                checkCancelled = checkCancelled
            )

            val monoOut: ShortArray
            val stereoOut: ShortArray?
            if (ch == 2) {
                val fCount = colored.size / 2
                monoOut = ShortArray(fCount) { f ->
                    if (f % 4096 == 0) checkCancelled()
                    ((colored[f * 2].toInt() + colored[f * 2 + 1].toInt()) / 2).toShort()
                }
                stereoOut = colored
            } else {
                monoOut = colored
                stereoOut = null
            }

            val currentIdx = outIdx++
            val padName = if (boundaries.size == 1) cleanBase else "%s_%02d".format(cleanBase, currentIdx + 1)
            KitPad(
                padIndex = currentIdx,
                name = padName.take(18),
                pcm = monoOut,
                stereoPcm = stereoOut,
                muteGroup = chokeGroup.coerceIn(0, 10)
            )
        }
    }

    private fun equalGridBoundaries(totalFrames: Int, count: Int): List<Pair<Int, Int>> =
        (0 until count).map { i ->
            val start = (i.toLong() * totalFrames / count).toInt()
            val end = (((i + 1).toLong() * totalFrames / count).toInt()).coerceAtLeast(start + 1)
            start to end
        }

    private fun findNearestZeroCrossing(mono: FloatArray, frame: Int, radius: Int): Int {
        val lo = (frame - radius).coerceAtLeast(1)
        val hi = (frame + radius).coerceAtMost(mono.lastIndex)
        var bestFrame = frame.coerceIn(0, mono.lastIndex)
        var bestDist = Int.MAX_VALUE
        for (i in lo..hi) {
            val prev = mono[i - 1]
            val cur = mono[i]
            if ((prev <= 0f && cur >= 0f) || (prev >= 0f && cur <= 0f)) {
                val dist = abs(i - frame)
                if (dist < bestDist) {
                    bestDist = dist
                    bestFrame = i
                }
            }
        }
        return bestFrame
    }

    private fun frameAmplitude(pcm: ShortArray, high: FloatArray?, channels: Int, frame: Int): Float {
        if (high != null) return maxOf(abs(high[frame * channels]), abs(high[frame * channels + channels - 1]))
        val left = abs(pcm[frame * channels].toInt())
        val right = if (channels == 2) abs(pcm[frame * channels + 1].toInt()) else left
        return maxOf(left, right) / 32768.0f
    }

    private fun trimLeadingSilenceFrame(pcm: ShortArray, high: FloatArray?, channels: Int, totalFrames: Int, checkCancelled: () -> Unit): Int {
        for (i in 0 until totalFrames) {
            if (i % 4096 == 0) checkCancelled()
            if (frameAmplitude(pcm, high, channels, i) > 0.004f) return (i - 48).coerceAtLeast(0)
        }
        return 0
    }

    private fun trimTrailingSilenceFrame(pcm: ShortArray, high: FloatArray?, channels: Int, totalFrames: Int, minFrame: Int, checkCancelled: () -> Unit): Int {
        for (i in (totalFrames - 1) downTo minFrame) {
            if (i % 4096 == 0) checkCancelled()
            if (frameAmplitude(pcm, high, channels, i) > 0.002f) return (i + 240).coerceAtMost(totalFrames)
        }
        return totalFrames
    }

    private fun applyMicroFades(pcm: ShortArray, channels: Int, fadeInFrames: Int, fadeOutFrames: Int) {
        val totalFrames = pcm.size / channels
        if (totalFrames <= 0) return
        for (f in 0 until fadeInFrames.coerceAtMost(totalFrames)) {
            val g = f.toFloat() / fadeInFrames.coerceAtLeast(1)
            for (c in 0 until channels) {
                pcm[f * channels + c] = (pcm[f * channels + c] * g).roundToInt().toShort()
            }
        }
        for (k in 0 until fadeOutFrames.coerceAtMost(totalFrames)) {
            val f = totalFrames - 1 - k
            val g = k.toFloat() / fadeOutFrames.coerceAtLeast(1)
            for (c in 0 until channels) {
                pcm[f * channels + c] = (pcm[f * channels + c] * g).roundToInt().toShort()
            }
        }
    }
}
