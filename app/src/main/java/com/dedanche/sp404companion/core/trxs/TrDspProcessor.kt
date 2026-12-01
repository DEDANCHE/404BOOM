package com.dedanche.sp404companion.core.trxs

import com.dedanche.sp404companion.core.audio.PcmResampler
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

    fun fitToOneBlock(audio: ShortArray, sampleRate: Int, channels: Int): ShortArray {
        val ch = channels.coerceIn(1, 2)
        val maxFramesPerBlock = 65536 / ch
        val currentFrames = audio.size / ch
        if (currentFrames <= maxFramesPerBlock) return audio.clone()

        val fadeFrames = (sampleRate * 0.030f).toInt().coerceIn(1, maxFramesPerBlock)
        val out = ShortArray(maxFramesPerBlock * ch)

        for (i in 0 until maxFramesPerBlock) {
            val fadeFactor = if (i >= maxFramesPerBlock - fadeFrames) {
                (maxFramesPerBlock - 1 - i).toFloat() / fadeFrames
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
        val trimmedFrames = (eFrame - sFrame).coerceAtLeast(1)

        val out = ShortArray(trimmedFrames * ch)
        System.arraycopy(audio, sFrame * ch, out, 0, out.size)

        // Raised-cosine de-click smoothing on cut edges (anti-click transient protection)
        val fadeFrames = 128.coerceAtMost(trimmedFrames / 2)
        if (fadeFrames > 1) {
            for (i in 0 until fadeFrames) {
                val factor = (0.5 * (1.0 - cos(Math.PI * i / fadeFrames))).toFloat()
                for (c in 0 until ch) {
                    out[i * ch + c] = (out[i * ch + c] * factor).toInt().toShort()
                    val endIdx = (trimmedFrames - 1 - i) * ch + c
                    out[endIdx] = (out[endIdx] * factor).toInt().toShort()
                }
            }
        }
        return out
    }

    fun pitchShift(audio: ShortArray, channels: Int, semitones: Float): ShortArray {
        if (abs(semitones) < 0.01f || audio.isEmpty()) return audio.clone()
        val ch = channels.coerceIn(1, 2)
        val inFrames = audio.size / ch
        if (inFrames <= 0) return audio.clone()
        val ratio = 2.0.pow(semitones.toDouble() / 12.0)
        val maxFrames = KitData.MAX_SAMPLE_BYTES / (ch * 2)
        val outFrames = (inFrames / ratio).roundToInt().coerceIn(1, maxFrames)
        val out = ShortArray(outFrames * ch)

        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inFrames - 1)
            val frac = (srcPos - idx0).toFloat()
            for (c in 0 until ch) {
                val s0 = audio[idx0 * ch + c].toFloat()
                val s1 = audio[idx1 * ch + c].toFloat()
                val interp = s0 + frac * (s1 - s0)
                out[i * ch + c] = interp.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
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

    fun parseWavInfo(bytes: ByteArray): WavInfo? {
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
                if (fmtTag == 0xFFFE && chunkSizeU >= 40L && chunkStart + 26 <= bb.limit()) {
                    fmtTag = bb.getShort(chunkStart + 24).toInt() and 0xFFFF
                }
                foundFmt = true
            } else if (chunkName == "data") {
                dataOffset = chunkStart
                val effectiveSize = if (chunkSizeU == 0xFFFFFFFFL && ds64DataSize > 0L) {
                    minOf(ds64DataSize, remaining)
                } else if (chunkSizeU == 0xFFFFFFFFL) {
                    remaining
                } else {
                    minOf(chunkSizeU, remaining)
                }
                dataSize = effectiveSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                foundData = true
            }

            if (foundFmt && foundData) break
            val paddedAdvance = chunkSizeU + (chunkSizeU and 1L)
            val nextPos = (chunkStart.toLong() + paddedAdvance).coerceAtMost(bb.limit().toLong()).toInt()
            if (nextPos < chunkStart) break
            bb.position(nextPos)
        }

        if (!foundFmt || !foundData || sampleRate !in 8000..192000 || dataSize <= 0) return null
        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        val totalFrames = dataSize / (bytesPerSample * channels)
        if (totalFrames <= 0) return null

        val outChannels = channels.coerceIn(1, 2)
        val out = ShortArray(totalFrames * outChannels)
        bb.position(dataOffset)

        for (f in 0 until totalFrames) {
            for (c in 0 until channels) {
                val sampleShort: Short = when {
                    fmtTag == 1 && bitsPerSample == 8 -> {
                        val u = bb.get().toInt() and 0xFF
                        ((u - 128) shl 8).toShort()
                    }
                    fmtTag == 1 && bitsPerSample == 16 -> bb.short
                    fmtTag == 1 && bitsPerSample == 24 -> {
                        val b0 = bb.get().toInt() and 0xFF
                        val b1 = bb.get().toInt() and 0xFF
                        val b2 = bb.get().toInt()
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        (s24 shr 8).toShort()
                    }
                    fmtTag == 1 && bitsPerSample == 32 -> (bb.int shr 16).toShort()
                    fmtTag == 3 && bitsPerSample == 32 -> {
                        val rawF = bb.float
                        val flt = if (rawF.isFinite()) rawF.coerceIn(-1.0f, 1.0f) else 0f
                        (flt * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
                    }
                    fmtTag == 3 && bitsPerSample == 64 -> {
                        val rawD = bb.double
                        val dbl = if (rawD.isFinite()) rawD.coerceIn(-1.0, 1.0) else 0.0
                        (dbl * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
                    }
                    else -> return null
                }
                if (c < outChannels) {
                    out[f * outChannels + c] = sampleShort
                }
            }
        }

        return WavInfo(out, sampleRate, outChannels)
    }

    fun parseWavBytes(bytes: ByteArray): Pair<ShortArray, Int>? {
        val info = parseWavInfo(bytes) ?: return null
        return Pair(info.audio, info.sampleRate)
    }

    data class SliceMarker(
        val index: Int,
        val startFrame: Int,
        val endFrame: Int,
        val startSec: Float,
        val endSec: Float,
        val durationMs: Float,
        val peakAmp: Float,
        val predictedDrumType: String
    )

    fun findNearestZeroCrossing(audio: ShortArray, channels: Int, targetFrame: Int, searchRadius: Int = 150): Int {
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        if (totalFrames < 2) return targetFrame.coerceAtLeast(0)
        val clampedTarget = targetFrame.coerceIn(0, totalFrames - 2)
        val minFrame = (clampedTarget - searchRadius).coerceAtLeast(0)
        val maxFrame = (clampedTarget + searchRadius).coerceAtMost(totalFrames - 2)

        var bestCrossing = -1
        var bestCrossingDist = Int.MAX_VALUE
        var bestFallback = clampedTarget
        var minAbsVal = Int.MAX_VALUE

        for (f in minFrame..maxFrame) {
            val sample = audio[f * ch].toInt()
            val nextSample = audio[(f + 1) * ch].toInt()

            if ((sample < 0 && nextSample >= 0) || (sample > 0 && nextSample <= 0)) {
                val dist = abs(f - clampedTarget)
                if (dist < bestCrossingDist) {
                    bestCrossingDist = dist
                    bestCrossing = f
                }
            }

            val absVal = abs(sample)
            if (absVal < minAbsVal) {
                minAbsVal = absVal
                bestFallback = f
            }
        }
        return if (bestCrossing >= 0) bestCrossing else bestFallback
    }

    fun detectTransients(
        audio: ShortArray,
        sampleRate: Int,
        channels: Int = 1,
        sensitivity: Float = 0.55f,
        minDistanceMs: Float = 60f,
        snapZeroCrossing: Boolean = true
    ): List<SliceMarker> {
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        if (totalFrames < 512 || sampleRate <= 0) return emptyList()

        val hop = 128
        val win = 256
        val numHops = (totalFrames - win) / hop
        if (numHops <= 2) return emptyList()

        val energies = FloatArray(numHops)
        for (h in 0 until numHops) {
            val start = h * hop
            var sumSquare = 0.0
            for (i in 0 until win) {
                val s = audio[(start + i) * ch].toDouble() / 32768.0
                sumSquare += s * s
            }
            energies[h] = sqrt(sumSquare / win).toFloat()
        }

        val diff = FloatArray(numHops)
        var maxDiff = 0.0001f
        var avgDiff = 0f
        for (h in 1 until numHops) {
            val d = (energies[h] - energies[h - 1]).coerceAtLeast(0f)
            diff[h] = d
            if (d > maxDiff) maxDiff = d
            avgDiff += d
        }
        avgDiff /= (numHops - 1)

        val sensCoeff = (1.0f - sensitivity).coerceIn(0.05f, 0.95f)
        val threshold = (avgDiff * 1.2f + maxDiff * sensCoeff * 0.45f).coerceAtLeast(0.003f)
        val minHopDist = ((minDistanceMs / 1000f) * sampleRate / hop).toInt().coerceAtLeast(3)

        val onsetFrames = mutableListOf<Int>()
        onsetFrames.add(0)

        var lastOnsetHop = -minHopDist
        for (h in 1 until numHops - 1) {
            val d = diff[h]
            if (d > threshold && d > diff[h - 1] && d >= diff[h + 1]) {
                if (h - lastOnsetHop >= minHopDist) {
                    var frame = h * hop
                    if (snapZeroCrossing) {
                        frame = findNearestZeroCrossing(audio, ch, frame)
                    }
                    if (frame > onsetFrames.last() + 256 && frame < totalFrames - 256) {
                        onsetFrames.add(frame)
                        lastOnsetHop = h
                    }
                }
            }
        }

        if (onsetFrames.size == 1 && totalFrames > 4410) {
            val step = totalFrames / 4
            for (i in 1..3) {
                val f = if (snapZeroCrossing) findNearestZeroCrossing(audio, ch, i * step) else i * step
                onsetFrames.add(f)
            }
        }

        val slices = mutableListOf<SliceMarker>()
        for (i in 0 until onsetFrames.size) {
            val start = onsetFrames[i]
            val end = if (i + 1 < onsetFrames.size) onsetFrames[i + 1] else totalFrames
            val sliceFrames = end - start
            if (sliceFrames <= 100) continue

            val durationSec = sliceFrames.toFloat() / sampleRate
            val durationMs = durationSec * 1000f

            var zeroCrossings = 0
            var peakAmp = 0f
            var lowFreqSum = 0.0
            var highFreqSum = 0.0

            val testLimit = sliceFrames.coerceAtMost(2048)
            for (f in 0 until testLimit - 1) {
                val s1 = audio[(start + f) * ch].toInt()
                val s2 = audio[(start + f + 1) * ch].toInt()
                if ((s1 < 0 && s2 >= 0) || (s1 > 0 && s2 <= 0)) {
                    zeroCrossings++
                }
                val absS = abs(s1) / 32768f
                if (absS > peakAmp) peakAmp = absS

                if (f < 512) {
                    lowFreqSum += absS
                } else {
                    highFreqSum += absS
                }
            }

            val zcr = zeroCrossings.toFloat() / testLimit.coerceAtLeast(1)
            val predicted = when {
                zcr < 0.08f && durationMs > 120f -> "BD"
                zcr in 0.12f..0.32f -> "SD"
                zcr > 0.35f && durationMs < 120f -> "CH"
                zcr > 0.30f && durationMs >= 120f -> "OH"
                lowFreqSum > highFreqSum * 1.5 -> "LT"
                else -> if (i % 2 == 0) "BD" else "SD"
            }

            slices.add(
                SliceMarker(
                    index = i,
                    startFrame = start,
                    endFrame = end,
                    startSec = start.toFloat() / sampleRate,
                    endSec = end.toFloat() / sampleRate,
                    durationMs = durationMs,
                    peakAmp = peakAmp,
                    predictedDrumType = predicted
                )
            )
        }

        return slices
    }

    fun extractSliceAudio(
        audio: ShortArray,
        channels: Int,
        startFrame: Int,
        endFrame: Int,
        sampleRate: Int = 44100
    ): ShortArray {
        val ch = channels.coerceIn(1, 2)
        val totalFrames = audio.size / ch
        if (totalFrames <= 0) return ShortArray(0)
        val clampedStart = startFrame.coerceIn(0, totalFrames - 1)
        val clampedEnd = endFrame.coerceIn(clampedStart + 1, totalFrames)
        val lengthFrames = (clampedEnd - clampedStart).coerceAtLeast(1)

        val out = ShortArray(lengthFrames * ch)
        System.arraycopy(audio, clampedStart * ch, out, 0, lengthFrames * ch)

        val maxFade = lengthFrames / 4
        if (maxFade >= 2) {
            val fadeFrames = ((2f / 1000f) * sampleRate).toInt().coerceIn(2, maxFade)
            for (i in 0 until fadeFrames) {
                val factorIn = i.toFloat() / fadeFrames
                val factorOut = (fadeFrames - 1 - i).toFloat() / fadeFrames
                for (c in 0 until ch) {
                    out[i * ch + c] = (out[i * ch + c] * factorIn).toInt().toShort()
                    val outIdx = (lengthFrames - 1 - i) * ch + c
                    out[outIdx] = (out[outIdx] * factorOut).toInt().toShort()
                }
            }
        }
        return out
    }

}
