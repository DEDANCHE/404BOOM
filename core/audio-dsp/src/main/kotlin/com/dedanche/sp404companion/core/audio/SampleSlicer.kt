package com.dedanche.sp404companion.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class SliceMix(
    val pitch: Int = 0, val gain: Int = 0, val pan: Int = 0,
    val attack: Int = 2, val release: Int = 8, val normalize: Boolean = true,
    val mode: String = "SHOT", val stretch: Int = 100
)

/**
 * Slices and resamples imported audio ([DecodedAudio]) into SP-404MKII-ready [KitPad] slots.
 */
object SampleSlicer {
    /** All positions refer to the original audio, even after a pad swap. */
    class Plan(
        private val audio: DecodedAudio, name: String, marks: List<Int>, mixes: List<SliceMix>,
        reversed: Set<Int>, order: List<Int>, private val color: MasterColorMode,
        private val group: Int, private val pitch: Float
    ) {
        private val edges = marks.toList()
        private val settings = mixes.toList()
        private val backwards = reversed.toSet()
        private val slots = order.ifEmpty { (0 until edges.lastIndex).toList() }.toList()
        private val base = cleanName(name)
        val count get() = slots.size
        init {
            require(count in 1..16 && slots.sorted() == (0 until edges.lastIndex).toList())
            require(edges.first() >= 0 && edges.last() <= audio.totalFrames)
            require(edges.zipWithNext().all { (a, b) -> b - a >= 64 })
        }

        fun render(slot: Int, checkCancelled: () -> Unit): KitPad {
            val source = slots[slot]
            val pad = sliceIntoPads(audio, base, markers = listOf(edges[source], edges[source + 1]),
                pitchSemitones = pitch, colorMode = color, chokeGroup = group,
                reversedPads = if (source in backwards) setOf(0) else emptySet(),
                mixes = listOfNotNull(settings.getOrNull(source)), checkCancelled = checkCancelled).single()
            val label = if (count == 1) base else "%s_%02d".format(Locale.ROOT, base, slot + 1)
            return pad.copy(padIndex = slot, name = label)
        }
    }

    private fun cleanName(name: String) =
        name.replace(Regex("[^A-Za-z0-9_-]"), "").take(10).ifEmpty { "SMP" }

    private fun pitchRate(semi: Float, sampleRate: Int = DrumSynth.SAMPLE_RATE) =
        (sampleRate * Math.pow(2.0, semi.coerceIn(-48f, 48f) / 12.0)).roundToInt().coerceAtLeast(1)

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

    fun detectBoundaries(
        decoded: DecodedAudio,
        mode: ChopMode = ChopMode.TRANSIENT_AUTO,
        sensitivity: Float = 0.5f,
        maxPads: Int = 16,
        checkCancelled: () -> Unit = {},
        focus: String = "ALL"
    ): List<Pair<Int, Int>> {
        require(decoded.channels in 1..2 && decoded.sampleRate == DrumSynth.SAMPLE_RATE) { "Invalid import audio format" }
        require(decoded.pcmData.size % decoded.channels == 0) { "Incomplete PCM frame" }
        if (maxPads <= 0) return emptyList()
        val ch = decoded.channels
        val totalFrames = minOf(decoded.totalFrames, decoded.pcmData.size / ch).coerceAtLeast(0)
        if (totalFrames <= 0 || decoded.pcmData.isEmpty()) return emptyList()

        checkCancelled()
        val high = decoded.pcmFloat?.takeIf { it.size == decoded.pcmData.size }
        val maxSliceCount = maxPads.coerceIn(1, 16)
        return when (mode) {
            ChopMode.SINGLE_PAD -> {
                val trimStart = trimLeadingSilenceFrame(decoded.pcmData, high, ch, totalFrames, checkCancelled)
                val trimEnd = trimTrailingSilenceFrame(decoded.pcmData, high, ch, totalFrames, trimStart, checkCancelled)
                listOf(trimStart to trimEnd)
            }
            ChopMode.EQUAL_8 -> equalGridBoundaries(totalFrames, min(8, maxSliceCount))
            ChopMode.EQUAL_16 -> equalGridBoundaries(totalFrames, min(16, maxSliceCount))
            ChopMode.TRANSIENT_AUTO -> {
                val spacing = (decoded.sampleRate * 0.065).roundToInt()
                val bands = if (focus == "MULTI") listOf("KICK", "SNARE", "HIGH") else listOf(focus)
                val channelOnsets = bands.flatMap { band -> (0 until ch).flatMap { channel ->
                    checkCancelled()
                    var hasSignal = false
                    var low = 0f
                    var upper = 0f
                    val signal = FloatArray(totalFrames) { frame ->
                        if (frame % 4096 == 0) checkCancelled()
                        val sample = high?.get(frame * ch + channel) ?: (decoded.pcmData[frame * ch + channel] / 32768.0f)
                        low += .025f * (sample - low)
                        upper += .48f * (sample - upper)
                        val filtered = when (band) {
                            "KICK" -> low
                            "SNARE" -> upper - low
                            "HIGH" -> sample - upper
                            else -> sample
                        }
                        if (abs(filtered) > 1e-5f) hasSignal = true
                        filtered
                    }
                    if (hasSignal) detectTransientFrames(signal, decoded.sampleRate, sensitivity, maxSliceCount, checkCancelled).toList()
                    else emptyList()
                } }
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
        markers: List<Int>? = null,
        reversedPads: Set<Int> = emptySet(),
        mixes: List<SliceMix> = emptyList(),
        order: List<Int> = emptyList(),
        collectorBudgetBytes: Long? = null,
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
        val boundaries = if (markers == null) {
            detectBoundaries(decoded, mode, sensitivity, maxSliceCount, checkCancelled)
        } else {
            require(markers.size in 2..(maxSliceCount + 1) && markers.first() >= 0 && markers.last() <= totalFrames)
            markers.zipWithNext().also { spans ->
                require(spans.all { (start, end) -> end.toLong() - start >= 64 }) { "Invalid slice boundaries" }
            }
        }

        val cleanBase = cleanName(baseName)
        val maxPadFrames = decoded.sampleRate * 8 // cap individual imported pad slice at 8 seconds

        var outIdx = 0
        val slots = order.ifEmpty { boundaries.indices.toList() }
        require(slots.sorted() == boundaries.indices.toList())
        if (collectorBudgetBytes != null) {
            // Match both pitch converters and both eight-second caps before allocating pad buffers.
            val limit = maxPadFrames.toLong()
            val bytes = slots.sumOf { source ->
                val (start, end) = boundaries[source]
                val span = (end - start).toLong().coerceIn(0L, limit)
                if (span < 64L) return@sumOf 0L
                val mix = mixes.getOrNull(source)
                val floating = high != null || mix != null
                val semi = mix?.pitch?.toFloat() ?: pitchSemitones
                val frames = when {
                    !semi.isFinite() || abs(semi) < .05f -> span
                    floating -> span * decoded.sampleRate / pitchRate(semi, decoded.sampleRate)
                    else -> (span / Math.pow(2.0, semi.coerceIn(-48f, 48f) / 12.0)).roundToLong()
                }.coerceIn(1L, limit)
                val channels = if (ch == 2 || (mix?.pan ?: 0) != 0) 3 else 1
                stretchedFrames(frames.toInt(), mix?.stretch ?: 100, maxPadFrames).toLong() * channels * (if (floating) 6 else 2)
            }
            require(bytes <= collectorBudgetBytes) { "PADS LIMIT • SHORTEN SLICES, FREE A BANK OR SAVE ZIP" }
        }
        return slots.mapNotNull { source ->
            val (rawStart, rawEnd) = boundaries[source]
            checkCancelled()
            val mix = mixes.getOrNull(source)
            val reverse = source in reversedPads
            val left = rawStart.coerceIn(0, totalFrames - 1)
            val right = rawEnd.coerceIn(left + 1, totalFrames)
            // Bound the first eight seconds in playback order, including for backwards cues.
            val start = if (reverse) maxOf(left, right - maxPadFrames) else left
            val end = if (reverse) right else min(right, left + maxPadFrames)
            val sliceFrames = end - start
            if (sliceFrames < 64) return@mapNotNull null

            if (high != null || mix != null) {
                val semitones = mix?.pitch?.toFloat() ?: pitchSemitones
                fun read(i: Int) = high?.get(i) ?: (decoded.pcmData[i] / 32768f)
                val slice = if (!reverse) FloatArray(sliceFrames * ch) { read(start * ch + it) } else {
                    val result = FloatArray(sliceFrames * ch)
                    copyBackwards(start, end, ch, checkCancelled) { dst, src -> result[dst] = read(src) }
                    result
                }
                val shifted = if (semitones.isFinite() && abs(semitones) >= 0.05f) {
                    val rate = pitchRate(semitones, decoded.sampleRate)
                    WavFileDecoder.resampleFloat(slice, ch, rate, decoded.sampleRate, checkCancelled, maxOutputFrames = maxPadFrames)
                } else slice
                val pitched = stretchAudio(shifted, ch, mix?.stretch ?: 100, maxPadFrames, checkCancelled)
                val pitchedFrames = pitched.size / ch
                val framesPerMs = (decoded.sampleRate / 1000).coerceAtLeast(1)
                val fadeIn = mix?.let { min(it.attack.coerceAtLeast(0) * framesPerMs, pitchedFrames / 2) } ?: min(framesPerMs * 2, pitchedFrames / 8)
                val fadeOut = mix?.let { min(it.release.coerceAtLeast(0) * framesPerMs, pitchedFrames / 2) } ?: min(framesPerMs * 8, pitchedFrames / 3)
                for (f in 0 until pitchedFrames) {
                    if (f % 4096 == 0) checkCancelled()
                    val gain = minOf(1f, if (fadeIn == 0) 1f else f.toFloat() / fadeIn,
                        if (fadeOut == 0) 1f else (pitchedFrames - 1 - f).toFloat() / fadeOut)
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
                val normalized = if (mix?.normalize == false) colored else KitHeadroom.matchHeadroomFloat(colored, -14f, checkCancelled = checkCancelled)
                val level = Math.pow(10.0, (mix?.gain ?: 0) / 20.0).toFloat()
                val balance = ((mix?.pan ?: 0) / 100f).coerceIn(-1f, 1f)
                val leftGain = min(1f, 1f - balance)
                val rightGain = min(1f, 1f + balance)
                val upmixMonoPan = ch == 1 && mix != null && mix.pan != 0
                val stereoFloat: FloatArray?
                val mono: FloatArray
                if (upmixMonoPan) {
                    val stereo = FloatArray(normalized.size * 2)
                    mono = FloatArray(normalized.size)
                    for (i in normalized.indices) {
                        if (i % 4096 == 0) checkCancelled()
                        val s = if (normalized[i].isFinite()) (normalized[i] * level).coerceIn(-1f, 1f) else 0f
                        val l = (s * leftGain).coerceIn(-1f, 1f)
                        val r = (s * rightGain).coerceIn(-1f, 1f)
                        stereo[i * 2] = l
                        stereo[i * 2 + 1] = r
                        mono[i] = (l + r) * 0.5f
                    }
                    stereoFloat = stereo
                } else {
                    for (i in normalized.indices) {
                        if (i % 4096 == 0) checkCancelled()
                        val panGain = if (ch == 1) 1f else if (i % 2 == 0) leftGain else rightGain
                        normalized[i] = if (normalized[i].isFinite()) (normalized[i] * level * panGain).coerceIn(-1f, 1f) else 0f
                    }
                    stereoFloat = if (ch == 2) normalized else null
                    mono = if (ch == 2) FloatArray(normalized.size / 2) { (normalized[it * 2] + normalized[it * 2 + 1]) * 0.5f } else normalized
                }
                fun quantize(a: FloatArray) = ShortArray(a.size) { (a[it] * 32768f).roundToInt().coerceIn(-32768, 32767).toShort() }
                val idx = outIdx++
                val name = if (boundaries.size == 1) cleanBase else "%s_%02d".format(Locale.ROOT, cleanBase, idx + 1)
                val pad = KitPad(padIndex = idx, name = name.take(18), pcm = quantize(mono), stereoPcm = stereoFloat?.let(::quantize), muteGroup = chokeGroup.coerceIn(0, 10)).withFloatAudio(mono)
                return@mapNotNull if (stereoFloat != null) pad.withStereoFloatAudio(stereoFloat) else pad
            }

            val slicePcm = ShortArray(sliceFrames * ch)
            if (reverse) {
                copyBackwards(start, end, ch, checkCancelled) { dst, src -> slicePcm[dst] = decoded.pcmData[src] }
            } else {
                System.arraycopy(decoded.pcmData, start * ch, slicePcm, 0, sliceFrames * ch)
            }

            val rawPitched = if (abs(pitchSemitones) >= 0.05f) {
                PcmResampler.pitchShiftPcm(slicePcm, ch, pitchSemitones, checkCancelled)
            } else {
                slicePcm
            }
            val maxPitchedShorts = maxPadFrames * ch
            val pitched = if (rawPitched.size > maxPitchedShorts) rawPitched.copyOf(maxPitchedShorts) else rawPitched
            val pitchedFrames = pitched.size / ch
            // De-click 2 ms fade-in & 8 ms fade-out after pitch-shift and 8 s cap (matches float path)
            applyMicroFades(pitched, ch, fadeInFrames = min(96, pitchedFrames / 8), fadeOutFrames = min(384, pitchedFrames / 3))

            val colored = KitHeadroom.matchHeadroom(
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
            val padName = if (boundaries.size == 1) cleanBase else "%s_%02d".format(Locale.ROOT, cleanBase, currentIdx + 1)
            KitPad(
                padIndex = currentIdx,
                name = padName.take(18),
                pcm = monoOut,
                stereoPcm = stereoOut,
                muteGroup = chokeGroup.coerceIn(0, 10)
            )
        }
    }

    private fun stretchedFrames(n: Int, percent: Int, maxPadFrames: Int = 384000) =
        ((n.toLong() * percent.coerceIn(50, 200) + 50) / 100).coerceIn(1L, maxPadFrames.toLong()).toInt()

    // Waveform-similarity overlap-add. Both channels follow the same analysis position.
    private fun stretchAudio(src: FloatArray, ch: Int, percent: Int, maxPadFrames: Int, check: () -> Unit): FloatArray {
        val n = src.size / ch
        val size = stretchedFrames(n, percent, maxPadFrames)
        if (n == size || n == 0) return src
        val hop = minOf(480, n / 4, size / 3)
        if (hop < 4) return FloatArray(size * ch) { src[it % src.size] }
        val out = FloatArray(size * ch)
        src.copyInto(out, endIndex = 2 * hop * ch)
        var pos = hop
        while (pos + hop < size) {
            check()
            val length = minOf(2 * hop, size - pos)
            val center = (pos.toLong() * n / size).toInt().coerceAtMost(n - length)
            var best = center
            var cost = Double.MAX_VALUE
            val radius = minOf(144, hop / 2)
            for (candidate in maxOf(0, center - radius)..minOf(n - length, center + radius) step 2) {
                var score = abs(candidate - center) * 1e-6
                for (j in 0 until hop step 6) for (c in 0 until ch) {
                    val d = out[(pos + j) * ch + c] - src[(candidate + j) * ch + c]
                    score += d * d
                }
                if (score < cost) {
                    best = candidate
                    cost = score
                }
            }
            for (j in 0 until length) {
                val w = min(1f, j.toFloat() / hop)
                for (c in 0 until ch) {
                    val k = (pos + j) * ch + c
                    out[k] += w * (src[(best + j) * ch + c] - out[k])
                }
            }
            pos += hop
        }
        return out
    }

    // Reverse the frame order while retaining left/right order within every frame.
    private inline fun copyBackwards(
        start: Int, end: Int, channels: Int, checkCancelled: () -> Unit, copy: (Int, Int) -> Unit
    ) {
        for (frame in 0 until (end - start)) {
            if (frame % 4096 == 0) checkCancelled()
            val source = (end - 1 - frame) * channels
            for (channel in 0 until channels) copy(frame * channels + channel, source + channel)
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
