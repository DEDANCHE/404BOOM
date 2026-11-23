package com.dedanche.sp404companion.core.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class DecodedAudio(
    val pcmData: ShortArray,
    val channels: Int,
    val sampleRate: Int,
    val totalFrames: Int,
    val durationMs: Long,
    val peaks: FloatArray
)

object AudioDecoder {

    private const val TAG = "AudioDecoder"
    private const val TARGET_SAMPLE_RATE = 48000

    suspend fun decode(context: Context, uri: Uri): Result<DecodedAudio> = withContext(Dispatchers.IO) {
        val contextForCancellation = currentCoroutineContext()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            // Fast, bit-exact RIFF/WAVE path (handles 8/16/24-bit PCM and 32-bit IEEE float WAVs directly)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(12)
                var readHeader = 0
                while (readHeader < 12) {
                    val n = stream.read(header, readHeader, 12 - readHeader)
                    if (n <= 0) break
                    readHeader += n
                }
                if (readHeader == 12 &&
                    String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
                ) {
                    val rest = com.dedanche.sp404companion.core.storage.PcmStorageIo.readBoundedBytes(
                        stream,
                        48 * 1024 * 1024 - 12
                    )
                    if (rest != null) {
                        val allBytes = ByteArray(12 + rest.size)
                        System.arraycopy(header, 0, allBytes, 0, 12)
                        System.arraycopy(rest, 0, allBytes, 12, rest.size)
                        require(WavFileDecoder.completeRiff(allBytes)) { "Incomplete WAV file" }
                        WavFileDecoder.decodeOrNull(allBytes, contextForCancellation::ensureActive)?.let { wavDecoded ->
                            return@withContext Result.success(wavDecoded)
                        }
                    }
                }
            }

            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return@withContext Result.failure(Exception("Cannot open file descriptor for URI: $uri"))

            pfd.use {
                extractor.setDataSource(it.fileDescriptor)
            }

            // Locate audio track
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                return@withContext Result.failure(Exception("No audio track found in file"))
            }

            extractor.selectTrack(audioTrackIndex)

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: ""
            var activeChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2
            var activeSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else TARGET_SAMPLE_RATE
            require(activeChannels in 1..2) { "Import mono or stereo audio; downmix surround audio first" }
            require(activeSampleRate in 8000..192000) { "Unsupported sample rate" }
            if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) require(audioFormat.getLong(MediaFormat.KEY_DURATION) <= 600_000_000L) { "Import a sound of ten minutes or less" }
            audioFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val shortChunks = mutableListOf<ShortArray>()
            var totalDecodedShorts = 0L
            val bufferInfo = MediaCodec.BufferInfo()
            var isEos = false
            var inputDone = false
            val timeoutUs = 10000L
            val stallTimeoutNs = 10_000_000_000L
            var lastProgressNs = System.nanoTime()
            fun checkDecoderProgress() {
                contextForCancellation.ensureActive()
                check(System.nanoTime() - lastProgressNs < stallTimeoutNs) { "Audio decoder stalled" }
            }

            while (!isEos) {
                checkDecoderProgress()
                val inputIndex = if (inputDone) -1 else codec.dequeueInputBuffer(timeoutUs)
                if (inputIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inputIndex)
                    if (inputBuffer != null) {
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        lastProgressNs = System.nanoTime()
                    }
                }

                var outputIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                while (outputIndex != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    checkDecoderProgress()
                    if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val newFormat = codec.outputFormat
                        require((if (newFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) newFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT) == android.media.AudioFormat.ENCODING_PCM_16BIT) { "Decoder did not provide 16-bit PCM" }
                        val channels = if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        } else activeChannels
                        val sampleRate = if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        } else activeSampleRate
                        require(channels in 1..2) { "Only mono and stereo imports are supported" }
                        require(sampleRate in 8000..192000) { "Unsupported sample rate" }
                        require(totalDecodedShorts == 0L || (channels == activeChannels && sampleRate == activeSampleRate)) {
                            "Audio format changed during decoding. Convert the file to a fixed sample rate and channel count."
                        }
                        activeChannels = channels
                        activeSampleRate = sampleRate
                        Log.i(TAG, "Audio output format dynamically updated: $activeChannels channels, $activeSampleRate Hz")
                    } else if (outputIndex >= 0) {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)

                            val maxBytes = minOf(48L * 1024 * 1024, activeSampleRate.toLong() * activeChannels * 2 * 600)
                            require((totalDecodedShorts * 2) + bufferInfo.size <= maxBytes) { "Audio is too large; trim it before import (48 MiB decoded maximum)" }

                            val numShorts = bufferInfo.size / 2
                            if (numShorts > 0) {
                                val shortBuf = outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val chunk = ShortArray(numShorts)
                                shortBuf.get(chunk)
                                shortChunks.add(chunk)
                                totalDecodedShorts += numShorts
                                lastProgressNs = System.nanoTime()
                            }
                        }

                        codec.releaseOutputBuffer(outputIndex, false)

                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isEos = true
                            break
                        }
                    }
                    outputIndex = codec.dequeueOutputBuffer(bufferInfo, 0)
                }
            }

            if (totalDecodedShorts == 0L) {
                return@withContext Result.failure(Exception("Decoded audio stream is empty"))
            }

            val originalPcm = ShortArray(totalDecodedShorts.toInt())
            var destPos = 0
            for (i in shortChunks.indices) {
                val chunk = shortChunks[i]
                System.arraycopy(chunk, 0, originalPcm, destPos, chunk.size)
                destPos += chunk.size
                shortChunks[i] = ShortArray(0)
            }
            shortChunks.clear()

            require(originalPcm.size.toLong() * TARGET_SAMPLE_RATE / activeSampleRate * 2 <= 48L * 1024 * 1024) { "Resampled audio exceeds 48 MiB; trim it before import" }
            currentCoroutineContext().ensureActive()
            // Resample to 48kHz if required
            val (finalPcm, targetChannels) = if (activeSampleRate != TARGET_SAMPLE_RATE) {
                resampleLinear(originalPcm, activeChannels, activeSampleRate, TARGET_SAMPLE_RATE,
                    contextForCancellation::ensureActive) to activeChannels
            } else {
                originalPcm to activeChannels
            }

            val totalFrames = finalPcm.size / targetChannels
            val durationMs = (totalFrames * 1000L) / TARGET_SAMPLE_RATE

            // Generate downsampled peak cache for fast Canvas waveform rendering (~800 points)
            val peaks = generatePeaks(finalPcm, targetChannels, 800)

            Log.i(TAG, "Successfully decoded audio: $totalFrames frames, $durationMs ms, channels: $targetChannels, rate: $TARGET_SAMPLE_RATE")

            Result.success(
                DecodedAudio(
                    pcmData = finalPcm,
                    channels = targetChannels,
                    sampleRate = TARGET_SAMPLE_RATE,
                    totalFrames = totalFrames,
                    durationMs = durationMs,
                    peaks = peaks
                )
            )

        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio decoding failed", e)
            Result.failure(e)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    internal fun resampleLinear(
        input: ShortArray,
        channels: Int,
        srcRate: Int,
        dstRate: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val sRate = srcRate.coerceAtLeast(1)
        val dRate = dstRate.coerceAtLeast(1)
        val srcFrames = input.size / ch
        if (srcFrames <= 0) return ShortArray(0)
        val maxDstFrames = (Int.MAX_VALUE / ch).toLong().coerceAtLeast(1L)
        val dstFrames = (srcFrames.toLong() * dRate / sRate).coerceIn(1L, maxDstFrames).toInt()
        if (sRate > dRate) {
            return downsampleFiltered(input, ch, srcFrames, dstFrames, sRate.toDouble() / dRate, checkCancelled)
        }
        val output = ShortArray(dstFrames * ch)
        val ratio = sRate.toDouble() / dRate.toDouble()

        for (dstF in 0 until dstFrames) {
            if (dstF % 4096 == 0) checkCancelled()
            val srcPos = dstF * ratio
            val srcF0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val srcF1 = (srcF0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (srcPos - srcF0).toFloat().coerceIn(0f, 1f)

            for (c in 0 until ch) {
                val s0 = input[srcF0 * ch + c].toFloat()
                val s1 = input[srcF1 * ch + c].toFloat()
                val interpolated = s0 + frac * (s1 - s0)
                output[dstF * ch + c] = interpolated.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return output
    }

    internal fun generatePeaks(pcm: ShortArray, channels: Int, targetPoints: Int): FloatArray {
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / ch
        if (totalFrames <= 0) return FloatArray(0)
        val points = targetPoints.coerceAtMost(totalFrames).coerceAtLeast(1)
        val peaks = FloatArray(points)

        for (p in 0 until points) {
            val startFrame = (p.toLong() * totalFrames / points).toInt()
            val endFrame = (((p + 1).toLong() * totalFrames / points).toInt()).coerceAtMost(totalFrames)
            var maxVal = 0

            for (f in startFrame until endFrame) {
                for (c in 0 until ch) {
                    val s = abs(pcm[f * ch + c].toInt())
                    if (s > maxVal) maxVal = s
                }
            }
            peaks[p] = (maxVal / 32768f).coerceIn(0f, 1f)
        }
        return peaks
    }

    private fun downsampleFiltered(
        input: ShortArray, channels: Int, sourceFrames: Int, targetFrames: Int, ratio: Double,
        checkCancelled: () -> Unit
    ): ShortArray {
        val cutoff = 0.94 / ratio
        val radius = (24 * ratio).roundToInt().coerceIn(24, 256)
        val phases = 256
        val kernels = Array(phases) { phase ->
            val fractional = phase.toDouble() / phases
            val weights = DoubleArray(2 * radius + 1) { tap ->
                val distance = tap - radius - fractional
                if (abs(distance) >= radius) 0.0 else {
                    val angle = Math.PI * distance
                    val sinc = if (angle == 0.0) cutoff else kotlin.math.sin(angle * cutoff) / angle
                    sinc * (0.5 + 0.5 * kotlin.math.cos(angle / radius))
                }
            }
            val sum = weights.sum()
            for (tap in weights.indices) weights[tap] /= sum
            weights
        }
        return ShortArray(targetFrames * channels).also { output ->
            for (frame in 0 until targetFrames) {
                if (frame % 1024 == 0) checkCancelled()
                val position = frame * ratio
                val center = position.toInt()
                val phase = ((position - center) * phases).toInt().coerceIn(0, phases - 1)
                val weights = kernels[phase]
                for (channel in 0 until channels) {
                    var value = 0.0
                    for (tap in weights.indices) {
                        val source = (center + tap - radius).coerceIn(0, sourceFrames - 1)
                        value += input[source * channels + channel] * weights[tap]
                    }
                    output[frame * channels + channel] = value.roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
    }

    fun normalizePcm(pcm: ShortArray, checkCancelled: () -> Unit = {}): ShortArray {
        var maxAmp = 0
        for ((index, sample) in pcm.withIndex()) {
            if (index % 8192 == 0) checkCancelled()
            val amp = kotlin.math.abs(sample.toInt())
            if (amp > maxAmp) maxAmp = amp
        }
        if (maxAmp == 0 || maxAmp == 32000) return pcm

        val scale = 32000f / maxAmp.toFloat()
        val normalized = ShortArray(pcm.size)
        for (i in pcm.indices) {
            if (i % 8192 == 0) checkCancelled()
            normalized[i] = (pcm[i] * scale).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return normalized
    }

    fun reversePcm(pcm: ShortArray, channels: Int, checkCancelled: () -> Unit = {}): ShortArray {
        if (pcm.isEmpty()) return pcm
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / ch
        val reversed = ShortArray(pcm.size)
        for (srcF in 0 until totalFrames) {
            if (srcF % 4096 == 0) checkCancelled()
            val dstF = totalFrames - 1 - srcF
            for (c in 0 until ch) {
                reversed[dstF * ch + c] = pcm[srcF * ch + c]
            }
        }
        return reversed
    }

    /**
     * Rate-based pitch shift with band-limited downsampling and cubic interpolation for expansion.
     */
    fun pitchShiftPcm(pcm: ShortArray, channels: Int, semitones: Float, checkCancelled: () -> Unit = {}): ShortArray {
        if (pcm.isEmpty() || !semitones.isFinite() || kotlin.math.abs(semitones) < 0.01f) return pcm
        val ch = channels.coerceAtLeast(1)
        val clampedSemitones = semitones.coerceIn(-48f, 48f)
        val ratio = Math.pow(2.0, (clampedSemitones / 12.0).toDouble())
        val srcFrames = pcm.size / ch
        if (srcFrames <= 0) return ShortArray(0)
        val maxDstFrames = minOf((Int.MAX_VALUE / ch).toLong(), (16_000_000L / ch)).coerceAtLeast(1L)
        val dstFrames = (srcFrames / ratio).roundToLong().coerceIn(1L, maxDstFrames).toInt()
        if (ratio > 1.0) return downsampleFiltered(pcm, ch, srcFrames, dstFrames, ratio, checkCancelled)
        val shifted = ShortArray(dstFrames * ch)

        for (dstF in 0 until dstFrames) {
            if (dstF % 4096 == 0) checkCancelled()
            val srcPos = dstF * ratio
            val f1 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val f0 = (f1 - 1).coerceIn(0, srcFrames - 1)
            val f2 = (f1 + 1).coerceIn(0, srcFrames - 1)
            val f3 = (f1 + 2).coerceIn(0, srcFrames - 1)
            val frac = (srcPos - f1).toFloat()

            for (c in 0 until ch) {
                val y0 = pcm[f0 * ch + c].toFloat()
                val y1 = pcm[f1 * ch + c].toFloat()
                val y2 = pcm[f2 * ch + c].toFloat()
                val y3 = pcm[f3 * ch + c].toFloat()

                // 4-point, 3rd-order Hermite spline
                val c0 = y1
                val c1 = 0.5f * (y2 - y0)
                val c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
                val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)

                val interpolated = ((c3 * frac + c2) * frac + c1) * frac + c0
                shifted[dstF * ch + c] = interpolated.roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return shifted
    }

    /**
     * Applies vintage tape saturation and 1-pole high-frequency rolloff (~9.5 kHz)
     * emulating 7.5 ips / 3.75 ips tape transport slowdown characteristics.
     */
    fun applyWarmTapeSaturationAndFilter(
        pcm: ShortArray,
        channels: Int,
        cutoffHz: Float = 9500f,
        sampleRate: Int = 48000,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        val output = ShortArray(pcm.size)
        val ch = channels.coerceAtLeast(1)
        val safeRate = sampleRate.coerceAtLeast(1)
        val maxCutoff = (safeRate * 0.45f).coerceAtLeast(20f)
        val safeCutoff = (if (cutoffHz.isFinite()) cutoffHz else 9500f).coerceIn(20f, maxCutoff)

        val dt = 1.0f / safeRate
        val rc = 1.0f / (2.0f * Math.PI.toFloat() * safeCutoff)
        val alpha = (dt / (rc + dt)).coerceIn(0f, 1f)

        val lastOutputs = FloatArray(ch)

        val totalFrames = pcm.size / ch
        for (f in 0 until totalFrames) {
            if (f % 4096 == 0) checkCancelled()
            val i = f * ch
            for (c in 0 until ch) {
                val input = pcm[i + c].toFloat() / 32768.0f
                val saturated = (input * (1.15f - 0.15f * input * input)).coerceIn(-1.0f, 1.0f)
                val filtered = lastOutputs[c] + alpha * (saturated - lastOutputs[c])
                lastOutputs[c] = filtered

                output[i + c] = (filtered * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return output
    }

    /**
     * Destructively renders audio at Half-Speed (0.5x speed / -12 semitones down 1 octave),
     * doubling sample duration with classic tape warmth and de-clicking.
     */
    fun renderTapeHalfSpeed(
        pcm: ShortArray,
        channels: Int,
        applyWarmth: Boolean = true,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val shifted = pitchShiftPcm(pcm, channels, semitones = -12.0f, checkCancelled = checkCancelled)
        val warm = if (applyWarmth) {
            applyWarmTapeSaturationAndFilter(shifted, channels, cutoffHz = 9500f, sampleRate = sampleRate, checkCancelled = checkCancelled)
        } else shifted
        return applyDeclickEnvelope(warm, channels, checkCancelled = checkCancelled)
    }

    /**
     * Destructively renders audio at Double-Speed (2.0x speed / +12 semitones up 1 octave),
     * halving sample duration with de-clicking.
     */
    fun renderTapeDoubleSpeed(
        pcm: ShortArray,
        channels: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val shifted = pitchShiftPcm(pcm, channels, semitones = 12.0f, checkCancelled = checkCancelled)
        return applyDeclickEnvelope(shifted, channels, checkCancelled = checkCancelled)
    }

    /**
     * Finds the closest frame near targetFrame where the signal crosses zero (or reaches minimum amplitude)
     * within +/- searchWindowFrames to avoid DAC clicks and pops.
     */
    fun findNearestZeroCrossing(
        pcm: ShortArray,
        channels: Int,
        targetFrame: Int,
        searchWindowFrames: Int = 120
    ): Int {
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / ch
        if (totalFrames <= 0) return 0
        val center = targetFrame.coerceIn(0, totalFrames - 1)
        val start = (center - searchWindowFrames).coerceAtLeast(0)
        val end = (center + searchWindowFrames).coerceAtMost(totalFrames - 1)

        var bestFrame = center
        var minAmp = Int.MAX_VALUE
        var bestZeroFrame: Int? = null
        var bestZeroDistance = Int.MAX_VALUE

        for (f in start..end) {
            var anyZeroCrossing = false
            var allZeroCrossing = true
            var combinedAmp = 0

            for (c in 0 until ch) {
                val s0 = pcm[f * ch + c].toInt()
                val s1 = if (f + 1 < totalFrames) pcm[(f + 1) * ch + c].toInt() else s0
                val crossesZero = (s0 > 0 && s1 < 0) || (s0 < 0 && s1 > 0) || (s0 == 0)
                if (crossesZero) anyZeroCrossing = true else allZeroCrossing = false
                combinedAmp += kotlin.math.abs(s0)
            }

            if (allZeroCrossing || (ch > 1 && anyZeroCrossing && combinedAmp < 512)) {
                val dist = kotlin.math.abs(f - center)
                if (dist < bestZeroDistance) {
                    bestZeroDistance = dist
                    bestZeroFrame = f
                }
            }

            if (combinedAmp < minAmp) {
                minAmp = combinedAmp
                bestFrame = f
            }
        }
        return bestZeroFrame ?: bestFrame
    }

    /**
     * Applies an asymmetric cosine envelope (ultra-fast 0.25ms attack to preserve transient punch,
     * with a 2.5ms release fade-out to prevent pops at chop boundaries).
     */
    fun applyDeclickEnvelope(
        pcm: ShortArray,
        channels: Int,
        attackFrames: Int = 12, // 12 frames at 48kHz = 0.25 ms (preserves transient attack)
        releaseFrames: Int = 120, // 120 frames at 48kHz = 2.5 ms (smooth tail declick)
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val chCount = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / chCount
        if (totalFrames <= 1) return pcm

        val reqAttack = attackFrames.coerceAtLeast(0)
        val reqRelease = releaseFrames.coerceAtLeast(0)
        val reqSum = reqAttack + reqRelease
        if (reqSum <= 0) return pcm
        val (actualAttack, actualRelease) = if (reqSum > totalFrames) {
            val scaledAttack = (reqAttack.toLong() * totalFrames / reqSum).toInt()
            scaledAttack to (totalFrames - scaledAttack)
        } else {
            reqAttack to reqRelease
        }

        checkCancelled()
        val processed = pcm.clone()
        checkCancelled()
        val pi = Math.PI

        // Fade In (fast attack for punchy transient retention)
        if (actualAttack > 0) {
            for (f in 0 until actualAttack) {
                val multiplier = (0.5 * (1.0 - Math.cos(pi * f / actualAttack))).toFloat()
                for (ch in 0 until chCount) {
                    val idx = f * chCount + ch
                    processed[idx] = (processed[idx] * multiplier).roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }

        // Fade Out (smooth release fade)
        if (actualRelease > 0) {
            for (f in 0 until actualRelease) {
                val multiplier = (0.5 * (1.0 - Math.cos(pi * f / actualRelease))).toFloat()
                val frameIdx = totalFrames - 1 - f
                for (ch in 0 until chCount) {
                    val idx = frameIdx * chCount + ch
                    processed[idx] = (processed[idx] * multiplier).roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }

        return processed
    }

    /**
     * Symmetrical declick overload for backward compatibility.
     */
    fun applyDeclickEnvelope(
        pcm: ShortArray,
        channels: Int,
        fadeFrames: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray = applyDeclickEnvelope(
        pcm = pcm,
        channels = channels,
        attackFrames = fadeFrames,
        releaseFrames = fadeFrames,
        checkCancelled = checkCancelled
    )

    /**
     * Autocorrelation-based BPM estimator for musical loops (analyzes downsampled envelope energy in 60-180 BPM range).
     */
    fun estimateBpm(pcm: ShortArray, channels: Int, sampleRate: Int, checkCancelled: () -> Unit = {}): Float? {
        if (sampleRate <= 0 || pcm.isEmpty()) return null
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcm.size / ch
        if (totalFrames < sampleRate * 1.5) return null // Need at least 1.5 seconds

        // Downsample energy envelope to ~200 Hz
        val step = (sampleRate / 200).coerceAtLeast(1)
        val actualEnvRate = sampleRate.toDouble() / step
        val envLen = totalFrames / step
        if (envLen < 200) return null
        val env = FloatArray(envLen)
        for (i in 0 until envLen) {
            if (i % 256 == 0) checkCancelled()
            var sum = 0f
            val startF = i * step
            val endF = minOf(startF + step, totalFrames)
            for (f in startF until endF) {
                val base = f * ch
                for (c in 0 until ch) {
                    sum += kotlin.math.abs(pcm[base + c].toInt())
                }
            }
            env[i] = sum / ((endF - startF).coerceAtLeast(1) * ch)
        }

        // Subtract mean
        val mean = env.average().toFloat()
        for (i in env.indices) env[i] -= mean

        // Search lags corresponding to 60..180 BPM using actual envelope rate
        val minLag = (actualEnvRate * 60.0 / 180.0).roundToInt().coerceAtLeast(1)
        val maxLag = (actualEnvRate * 60.0 / 60.0).roundToInt().coerceAtMost(envLen / 2)
        if (minLag > maxLag) return null

        var bestLag = -1
        var bestCorr = -Double.MAX_VALUE
        for (lag in minLag..maxLag) {
            checkCancelled()
            var corr = 0.0
            val n = envLen - lag
            for (i in 0 until n) {
                corr += env[i].toDouble() * env[i + lag].toDouble()
            }
            val normCorr = if (n > 0) corr / n else 0.0
            if (normCorr > bestCorr) {
                bestCorr = normCorr
                bestLag = lag
            }
        }

        if (bestLag > 0 && bestCorr > 0.0) {
            val estimated = ((actualEnvRate * 60.0) / bestLag).toFloat()
            // Normalize to nominal 70-140 range if doubled/halved
            var finalBpm = estimated
            while (finalBpm < 68f) finalBpm *= 2f
            while (finalBpm > 155f) finalBpm /= 2f
            return (kotlin.math.round(finalBpm * 10f) / 10f)
        }
        return null
    }

    /**
     * Active-window RMS loudness matching against [targetRmsDbfs] while capping gain against peaks
     * so short, spiky percussion (e.g. closed hats/rims) is not squashed into saturation.
     */
    fun matchHeadroom(
        pcm: ShortArray, targetRmsDbfs: Float = -15f, postGain: Double = 1.0,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        if (pcm.isEmpty() || !targetRmsDbfs.isFinite()) return pcm
        val safePostGain = if (postGain.isFinite()) postGain.coerceIn(0.0, 1.0) else 1.0
        if (safePostGain <= 0.0) return ShortArray(pcm.size)
        var peakAbs = 0
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val s = pcm[i]
            val a = kotlin.math.abs(s.toInt())
            if (a > peakAbs) peakAbs = a
        }
        if (peakAbs <= 1) return if (safePostGain < 0.99999) ShortArray(pcm.size) { (pcm[it] * safePostGain).roundToInt().toShort() } else pcm

        // Compute RMS over active samples (>= 1% of peak) so trailing silence does not inflate gain.
        val activeThreshold = (peakAbs * 0.01).coerceAtLeast(2.0)
        var sumSq = 0.0
        var activeCount = 0
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val s = pcm[i]
            val v = s.toInt()
            val a = kotlin.math.abs(v)
            if (a >= activeThreshold) {
                sumSq += v.toDouble() * v
                activeCount++
            }
        }
        if (activeCount == 0) return pcm
        val currentRms = kotlin.math.sqrt(sumSq / activeCount)
        if (currentRms <= 1.0) return pcm

        val currentDbfs = 20.0 * kotlin.math.log10(currentRms / 32767.0)
        val gainDb = (targetRmsDbfs - currentDbfs).coerceIn(-18.0, 12.0)
        val maxLinearBeforeSoftLimit = (32767.0 * 1.15) / peakAbs
        val gain = minOf(Math.pow(10.0, gainDb / 20.0), maxLinearBeforeSoftLimit)
        val inv32767 = gain / 32767.0
        val outScale = 32767.0 * safePostGain

        val out = ShortArray(pcm.size)
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val limited = SynthAudioCommon.softLimit(pcm[i] * inv32767) * outScale
            out[i] = limited.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Float32 counterpart to [matchHeadroom] preserving full IEEE-754 precision.
     */
    fun matchHeadroomFloat(pcm: FloatArray, targetRmsDbfs: Float = -15f, postGain: Double = 1.0): FloatArray {
        if (pcm.isEmpty() || !targetRmsDbfs.isFinite()) return pcm
        val safePostGain = if (postGain.isFinite()) postGain.coerceIn(0.0, 1.0) else 1.0
        if (safePostGain <= 0.0) return FloatArray(pcm.size)
        var peakAbs = 0.0
        var hasNonFinite = false
        for (s in pcm) {
            if (!s.isFinite()) {
                hasNonFinite = true
                continue
            }
            val a = kotlin.math.abs(s.toDouble())
            if (a > peakAbs) peakAbs = a
        }
        fun sanitized(): FloatArray =
            if (!hasNonFinite) pcm else FloatArray(pcm.size) { if (pcm[it].isFinite()) pcm[it] else 0f }
        if (peakAbs <= 1e-5) {
            return if (safePostGain < 0.99999) {
                FloatArray(pcm.size) { if (pcm[it].isFinite()) (pcm[it] * safePostGain).toFloat() else 0f }
            } else {
                sanitized()
            }
        }

        val activeThreshold = maxOf(peakAbs * 0.01, 2.0 / 32767.0)
        var sumSq = 0.0
        var activeCount = 0
        for (s in pcm) {
            val v = if (s.isFinite()) s.toDouble() else 0.0
            val a = kotlin.math.abs(v)
            if (a >= activeThreshold) {
                sumSq += v * v
                activeCount++
            }
        }
        if (activeCount == 0) return sanitized()
        val currentRms = kotlin.math.sqrt(sumSq / activeCount)
        if (currentRms <= 1e-5) return sanitized()

        val currentDbfs = 20.0 * kotlin.math.log10(currentRms)
        val gainDb = (targetRmsDbfs - currentDbfs).coerceIn(-18.0, 12.0)
        val maxLinearBeforeSoftLimit = 1.15 / peakAbs
        val gain = minOf(Math.pow(10.0, gainDb / 20.0), maxLinearBeforeSoftLimit)

        val out = FloatArray(pcm.size)
        for (i in pcm.indices) {
            val s = if (pcm[i].isFinite()) pcm[i].toDouble() else 0.0
            val limited = SynthAudioCommon.softLimit(s * gain) * safePostGain
            out[i] = limited.toFloat()
        }
        return out
    }
}
