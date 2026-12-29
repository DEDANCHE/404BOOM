package com.dedanche.sp404companion.core.trxs

import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

object TrDspProcessor {

    data class WavInfo(
        val audio: ShortArray,
        val sampleRate: Int,
        val channels: Int
    )

    fun convertToMono(audio: ShortArray, channels: Int): ShortArray {
        val ch = channels.coerceIn(1, 2)
        if (ch <= 1) return audio.clone()
        val frames = audio.size / ch
        val mono = ShortArray(frames)
        for (i in 0 until frames) {
            val l = audio[i * ch].toInt()
            val r = audio[i * ch + 1].toInt()
            mono[i] = ((l + r) / 2).toShort()
        }
        return mono
    }

    fun resample(
        audio: ShortArray,
        srcRate: Int,
        dstRate: Int,
        channels: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val ch = channels.coerceIn(1, 2)
        if (audio.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) return audio.clone()
        val alignedSize = (audio.size / ch) * ch
        if (alignedSize <= 0) return audio.clone()
        val input = if (alignedSize == audio.size) audio else audio.copyOf(alignedSize)
        return PcmResampler.resample(input, ch, srcRate, dstRate, checkCancelled)
    }

    fun downsample22k(
        audio: ShortArray,
        currentRate: Int,
        channels: Int,
        checkCancelled: () -> Unit = {}
    ): Pair<ShortArray, Int> {
        val ch = channels.coerceIn(1, 2)
        if (currentRate <= 24000 || audio.isEmpty()) return Pair(audio.clone(), currentRate)
        val targetRate = 22050
        val out = resample(audio, currentRate, targetRate, ch, checkCancelled)
        return Pair(out, targetRate)
    }

    fun fitToOneBlock(audio: ShortArray, sampleRate: Int, channels: Int): ShortArray =
        fitToBlocks(audio, sampleRate, channels, 1)

    fun fitToBlocks(audio: ShortArray, sampleRate: Int, channels: Int, blocks: Int): ShortArray {
        require(blocks in 1..(KitData.MAX_SAMPLE_BYTES / KitData.BLOCK_SIZE))
        val ch = channels.coerceIn(1, 2)
        val maxFrames = blocks * KitData.BLOCK_SIZE / (2 * ch)
        val currentFrames = audio.size / ch
        if (currentFrames <= maxFrames) return audio.clone()

        val fadeFrames = (sampleRate * 0.030f).toInt().coerceIn(1, maxFrames)
        val out = ShortArray(maxFrames * ch)

        for (i in 0 until maxFrames) {
            val fadeFactor = if (i >= maxFrames - fadeFrames) {
                (maxFrames - 1 - i).toFloat() / fadeFrames
            } else 1.0f

            for (c in 0 until ch) {
                val orig = audio[i * ch + c].toFloat()
                out[i * ch + c] = (orig * fadeFactor).toInt().toShort()
            }
        }
        return out
    }

    fun normalize(audio: ShortArray): ShortArray {
        if (audio.isEmpty()) return audio
        var peak = 0
        for (s in audio) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
        }
        if (peak == 0 || peak >= 32700) return audio.clone()

        val factor = 32700.0 / peak.toDouble()
        val out = ShortArray(audio.size)
        for (i in audio.indices) {
            out[i] = (audio[i] * factor).coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return out
    }

    fun trim(audio: ShortArray, channels: Int, startFraction: Float, endFraction: Float): ShortArray {
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        if (totalFrames <= 0) return audio.clone()

        val sFrame = (totalFrames * startFraction.coerceIn(0f, 1f)).toInt().coerceIn(0, totalFrames - 1)
        val eFrame = (totalFrames * endFraction.coerceIn(0f, 1f)).toInt().coerceIn(sFrame + 1, totalFrames)
        if (sFrame == 0 && eFrame == totalFrames) return audio.clone()
        val trimmedFrames = (eFrame - sFrame).coerceAtLeast(1)

        val out = ShortArray(trimmedFrames * ch)
        System.arraycopy(audio, sFrame * ch, out, 0, out.size)

        // Raised-cosine de-click smoothing on cut edges (anti-click transient protection)
        val fadeFrames = 128.coerceAtMost(trimmedFrames / 2)
        if (fadeFrames > 1) {
            for (i in 0 until fadeFrames) {
                val factor = (0.5 * (1.0 - cos(Math.PI * i / fadeFrames))).toFloat()
                for (c in 0 until ch) {
                    if (sFrame > 0) out[i * ch + c] = (out[i * ch + c] * factor).toInt().toShort()
                    val endIdx = (trimmedFrames - 1 - i) * ch + c
                    if (eFrame < totalFrames) out[endIdx] = (out[endIdx] * factor).toInt().toShort()
                }
            }
        }
        return out
    }

    private fun pitchFrames(frames: Int, ratio: Double) =
        (frames / ratio).roundToInt().coerceAtLeast(1)

    fun pitchFits(samples: Int, channels: Int, semitones: Float): Boolean {
        val ch = channels.coerceIn(1, 2)
        return pitchFrames(samples / ch, 2.0.pow(semitones / 12.0)) <= KitData.MAX_SAMPLE_BYTES / (ch * 2)
    }

    fun pitchShift(audio: ShortArray, channels: Int, semitones: Float, checkCancelled: () -> Unit = {}): ShortArray {
        val ch = channels.coerceIn(1, 2)
        val frames = audio.size / ch
        if (abs(semitones) < 0.01f || frames == 0) return audio.clone()
        val ratio = 2.0.pow(semitones / 12.0)
        val outputFrames = pitchFrames(frames, ratio)
        require(outputFrames <= KitData.MAX_SAMPLE_BYTES / (ch * 2)) { "PITCH EXCEEDS 4 MB - TRIM FIRST" }
        return PcmResampler.resampleFiltered(audio, ch, frames, outputFrames, ratio, checkCancelled)
    }

    fun reverseAudio(audio: ShortArray, channels: Int): ShortArray {
        if (audio.isEmpty()) return audio
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        val out = ShortArray(audio.size)
        for (f in 0 until totalFrames) {
            val targetF = totalFrames - 1 - f
            for (c in 0 until ch) {
                out[targetF * ch + c] = audio[f * ch + c]
            }
        }
        return out
    }

    fun applyFade(audio: ShortArray, sampleRate: Int, channels: Int, fadeInMs: Float, fadeOutMs: Float): ShortArray {
        if (audio.isEmpty()) return audio
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        if (totalFrames <= 0) return audio.clone()
        val out = audio.clone()

        if (fadeInMs > 0f) {
            val fiFrames = ((fadeInMs / 1000f) * sampleRate).toInt().coerceIn(1, totalFrames)
            for (i in 0 until fiFrames) {
                val factor = (0.5 * (1.0 - cos(Math.PI * i / fiFrames))).toFloat()
                for (c in 0 until ch) {
                    out[i * ch + c] = (out[i * ch + c] * factor).toInt().toShort()
                }
            }
        }
        if (fadeOutMs > 0f) {
            val foFrames = ((fadeOutMs / 1000f) * sampleRate).toInt().coerceIn(1, totalFrames)
            for (i in 0 until foFrames) {
                val factor = (0.5 * (1.0 - cos(Math.PI * i / foFrames))).toFloat()
                for (c in 0 until ch) {
                    val endIdx = (totalFrames - 1 - i) * ch + c
                    out[endIdx] = (out[endIdx] * factor).toInt().toShort()
                }
            }
        }
        return out
    }

    fun toTrPcm(input: FloatArray, channels: Int, rate: Int, target: Int, checkCancelled: () -> Unit): ShortArray {
        val pcm = if (rate == target) input else WavFileDecoder.resampleFloat(input, channels, rate, target, checkCancelled)
        return ShortArray(pcm.size) { i ->
            if ((i and 4095) == 0) checkCancelled()
            val value = pcm[i]
            if (value.isFinite()) (value * 32768f).roundToInt().coerceIn(-32768, 32767).toShort() else 0
        }
    }

    fun parseWavInfo(bytes: ByteArray, forHardware: Boolean = false, checkCancelled: () -> Unit = {}): WavInfo? {
        if (bytes.size < 44) return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val riff = ByteArray(4)
        bb.get(riff)
        val riffStr = String(riff, Charsets.US_ASCII)
        if (riffStr != "RIFF" && riffStr != "RF64") return null
        bb.getInt()
        val wave = ByteArray(4)
        bb.get(wave)
        if (String(wave, Charsets.US_ASCII) != "WAVE") return null

        var fmtTag = 1
        var sampleRate = 44100
        var channels = 1
        var bitsPerSample = 16
        var dataOffset = 0
        var dataSize = 0
        var foundFmt = false
        var foundData = false

        var ds64DataSize = -1L
        while (bb.remaining() >= 8) {
            val chunkId = ByteArray(4)
            bb.get(chunkId)
            val chunkSizeU = bb.getInt().toLong() and 0xFFFFFFFFL
            val chunkName = String(chunkId, Charsets.US_ASCII)
            val chunkStart = bb.position()
            val remaining = bb.remaining().toLong()

            if (chunkName == "ds64" && chunkSizeU >= 24L && remaining >= 24L) {
                bb.getLong() // riffSize
                ds64DataSize = bb.getLong()
            } else if (chunkName == "fmt " && chunkSizeU >= 16L && remaining >= 16L) {
                fmtTag = bb.short.toInt() and 0xFFFF
                channels = (bb.short.toInt() and 0xFFFF).coerceAtLeast(1)
                sampleRate = bb.int
                bb.int // byteRate
                bb.short // blockAlign
                bitsPerSample = bb.short.toInt() and 0xFFFF
                if (fmtTag == 0xFFFE && chunkSizeU >= 40L && remaining >= 40L && chunkStart + 40 <= bb.limit()) {
                    val subTag = bb.getShort(chunkStart + 24).toInt() and 0xFFFF
                    val guidValid = (subTag == 1 || subTag == 3) &&
                        bb.getShort(chunkStart + 26).toInt() == 0 &&
                        bb.getShort(chunkStart + 28).toInt() == 0 &&
                        bb.getShort(chunkStart + 30).toInt() == 0x0010 &&
                        (bb.get(chunkStart + 32).toInt() and 0xFF) == 0x80 &&
                        bb.get(chunkStart + 33).toInt() == 0 &&
                        bb.get(chunkStart + 34).toInt() == 0 &&
                        (bb.get(chunkStart + 35).toInt() and 0xFF) == 0xAA &&
                        bb.get(chunkStart + 36).toInt() == 0 &&
                        (bb.get(chunkStart + 37).toInt() and 0xFF) == 0x38 &&
                        (bb.get(chunkStart + 38).toInt() and 0xFF) == 0x9B &&
                        (bb.get(chunkStart + 39).toInt() and 0xFF) == 0x71
                    fmtTag = if (guidValid) subTag else 0xFFFF
                } else if (fmtTag == 0xFFFE) {
                    fmtTag = 0xFFFF
                }
                foundFmt = true
            } else if (chunkName == "data") {
                dataOffset = chunkStart
                if (chunkSizeU == 0xFFFFFFFFL && ds64DataSize <= 0L) {
                    if (forHardware) throw IllegalArgumentException("TRUNCATED WAV DATA")
                    return null
                }
                if (forHardware) {
                    val declared = if (chunkSizeU == 0xFFFFFFFFL) ds64DataSize else chunkSizeU
                    require(declared <= remaining) { "TRUNCATED WAV DATA" }
                }
                val effectiveSize = if (chunkSizeU == 0xFFFFFFFFL) {
                    minOf(ds64DataSize, remaining)
                } else {
                    minOf(chunkSizeU, remaining)
                }
                dataSize = effectiveSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                foundData = true
            }

            if (foundFmt && foundData) break
            val advanceSize = if (chunkName == "data" && chunkSizeU == 0xFFFFFFFFL && ds64DataSize > 0L) ds64DataSize else chunkSizeU
            val paddedAdvance = advanceSize + (advanceSize and 1L)
            val nextPos = (chunkStart.toLong() + paddedAdvance).coerceAtMost(bb.limit().toLong()).toInt()
            if (nextPos < chunkStart) break
            bb.position(nextPos)
        }

        if (!foundFmt || !foundData || sampleRate !in 8000..192000 || dataSize <= 0) return null
        val supported = (fmtTag == 1 && (bitsPerSample == 8 || bitsPerSample == 16 || bitsPerSample == 24 || bitsPerSample == 32)) ||
            (fmtTag == 3 && (bitsPerSample == 32 || bitsPerSample == 64))
        if (!supported) return null
        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        if (forHardware) require(dataSize % (bytesPerSample * channels) == 0) { "INCOMPLETE WAV FRAME" }
        val totalFrames = dataSize / (bytesPerSample * channels)
        if (totalFrames <= 0) return null

        val outChannels = channels.coerceIn(1, 2)
        val outSampleCountLong = totalFrames.toLong() * outChannels.toLong()
        if (outSampleCountLong > 24_000_000L) return null
        val target = if (forHardware && sampleRate != 22050) 44100 else sampleRate
        if (forHardware) {
            val frames = (totalFrames.toLong() * target / sampleRate).coerceAtLeast(1)
            require(frames * outChannels * 2 <= KitData.MAX_SAMPLE_BYTES) { "SAMPLE EXCEEDS 4 MB HARDWARE LIMIT" }
        }
        val high = if (bitsPerSample > 16) FloatArray(outSampleCountLong.toInt()) else null
        val out = if (high == null) ShortArray(outSampleCountLong.toInt()) else null
        bb.position(dataOffset)
        for (f in 0 until totalFrames) {
            if ((f and 4095) == 0) checkCancelled()
            for (c in 0 until outChannels) {
                val i = f * outChannels + c
                if (high == null) {
                    out!![i] = if (bitsPerSample == 16) bb.short else (((bb.get().toInt() and 255) - 128) shl 8).toShort()
                } else {
                    val value = when {
                        fmtTag == 3 && bitsPerSample == 64 -> bb.double.toFloat()
                        fmtTag == 3 -> bb.float
                        bitsPerSample == 32 -> bb.int / 2147483648f
                        else -> {
                            val low = bb.short.toInt() and 65535
                            ((bb.get().toInt() shl 16) or low) / 8388608f
                        }
                    }
                    high[i] = if (value.isFinite()) value.coerceIn(-1f, 1f) else 0f
                }
            }
            if (channels > outChannels) bb.position(bb.position() + (channels - outChannels) * bytesPerSample)
        }
        val pcm = when {
            high == null -> requireNotNull(out)
            !forHardware && fmtTag == 3 -> ShortArray(high.size) { i ->
                if ((i and 4095) == 0) checkCancelled()
                (high[i] * 32767f).roundToInt().toShort()
            }
            else -> toTrPcm(high, outChannels, sampleRate, target, checkCancelled)
        }
        return WavInfo(pcm, if (high == null) sampleRate else target, outChannels)

    }


}
