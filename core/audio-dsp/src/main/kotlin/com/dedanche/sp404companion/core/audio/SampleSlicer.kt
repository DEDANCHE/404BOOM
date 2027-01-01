package com.dedanche.sp404companion.core.audio

import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Slices and resamples imported audio ([DecodedAudio]) into SP-404MKII-ready [KitPad] slots.
 */
object SampleSlicer {
    /** All positions refer to the original audio, even after a pad swap. */
    class Plan(
        private val audio: DecodedAudio, name: String, marks: List<Int>,
        reversed: Set<Int>, order: List<Int>, private val color: MasterColorMode,
        private val group: Int, private val pitch: Float,
        private val normalizeSlices: Boolean = true,
        val zipRate: Int = 48000
    ) {
        private val edges = marks.toList()
        private val backwards = reversed.toSet()
        private val slots = order.ifEmpty { (0 until edges.lastIndex).toList() }.toList()
        private val base = cleanName(name)
        val count get() = slots.size
        init {
            require(zipRate == 44100 || zipRate == 48000)
            require(audio.channels in 1..2 && audio.sampleRate == 48000)
            val availableFrames = minOf(audio.totalFrames, audio.pcmData.size / audio.channels)
            require(edges.size >= 2 && count in 1..16 && slots.distinct().sorted() == (0 until edges.lastIndex).toList())
            require(edges.first() >= 0 && edges.last() <= availableFrames)
            require(edges.zipWithNext().all { (a, b) -> b.toLong() - a >= 64L })
        }

        fun markersCsv(bpm: Int): String = buildString {
            appendLine("pad,source_slice,start_frame,end_frame_exclusive,rate_hz,reverse,bpm,normalize,pitch_st,limit_frames")
            slots.forEachIndexed { index, source ->
                appendLine(listOf(index + 1, source + 1, edges[source], edges[source + 1], audio.sampleRate,
                    source in backwards, bpm, normalizeSlices, pitch, audio.sampleRate * 8).joinToString(","))
            }
        }

        fun render(slot: Int, checkCancelled: () -> Unit): KitPad {
            val source = slots[slot]
            val pad = sliceIntoPads(audio, base, markers = listOf(edges[source], edges[source + 1]),
                pitchSemitones = pitch, colorMode = color, chokeGroup = group,
                reversedPads = if (source in backwards) setOf(0) else emptySet(), normalizeSlices = normalizeSlices,
                checkCancelled = checkCancelled).single()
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
        // Compressed breaks can change brightness without a large level rise.
        // Require an established signal so a lone click cannot earn the bonus.
        val detail = if (sensitivity.isFinite()) ((sensitivity - .65f) / .30f).coerceIn(0f, 1f) else 0f
        var lastRms = 0f
        var lastDifference = 0f
        var maxFlux = 0f
        for (h in 0 until numHops) {
            if (h % 64 == 0) checkCancelled()
            val start = h * hop
            val end = min(start + hop, mono.size)
            var sumSq = 0.0
            var diffSum = 0.0
            var prev = if (start > 0 && mono[start - 1].isFinite()) mono[start - 1] else 0f
            for (i in start until end) {
                val x = mono[i].let { if (it.isFinite()) it else 0f }
                sumSq += x * x
                diffSum += abs(x - prev)
                prev = x
            }
            val n = (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq / n).toFloat()
            val hfFlux = (diffSum / n).toFloat()
            val brightRise = if (detail > 0f && lastRms > .001f && rms >= lastRms * .80f && rms <= lastRms * 1.4f)
                (hfFlux - lastDifference * 1.25f).coerceIn(0f, rms * .85f) else 0f
            val score = rms + 0.5f * hfFlux + detail * brightRise * .60f
            lastRms = rms
            lastDifference = hfFlux
            flux[h] = score
            if (score > maxFlux) maxFlux = score
        }

        if (!maxFlux.isFinite() || maxFlux <= 1e-5f) return intArrayOf(0)

        val sens = if (sensitivity.isFinite()) sensitivity.coerceIn(.05f, .95f) else .5f
        val thresholdMult = 2.6f - sens * 1.45f // ~1.22 (sensitive) .. ~2.53 (strict)
        val noiseFloor = maxFlux * (0.08f - sens * 0.07f).coerceAtLeast(0.015f)
        val quietFloor = noiseFloor * (1f - 3f * (sens - .8f).coerceAtLeast(0f))
        val background = FloatArray(numHops)
        var envelope = 0f
        // Track the local peak in both directions. Avoid using a loud intro as a
        // permanent gate for a quieter phrase. Half-life is roughly 350 ms.
        for (i in flux.indices) {
            if ((i and 1023) == 0) checkCancelled()
            envelope = maxOf(flux[i], envelope * .99015f)
            background[i] = envelope
        }
        envelope = 0f
        for (i in flux.lastIndex downTo 0) {
            if ((i and 1023) == 0) checkCancelled()
            envelope = maxOf(flux[i], envelope * .99015f)
            background[i] = maxOf(background[i], envelope, maxFlux * .10f) / maxFlux
        }
        val minSpacingHops = (minimumSpacing(sens) * sampleRate / hop).roundToInt().coerceAtLeast(2)
        val avgWindow = 16 // ~80 ms

        data class Candidate(val hopIdx: Int, val strength: Float)
        // Keep the first strike plus the strongest remaining candidates in bounded memory.
        var firstHit: Candidate? = null
        val peaks = java.util.PriorityQueue<Candidate>(compareBy<Candidate> { it.strength }.thenByDescending { it.hopIdx })
        var lastAcceptedHop = -minSpacingHops

        for (h in 0 until numHops) {
            if (h % 64 == 0) checkCancelled()
            val cur = flux[h]
            val localFloor = noiseFloor * background[h]
            if (cur <= quietFloor * background[h] || cur < flux.getOrElse(h - 1) { 0f } || h != 0 && cur < flux.getOrElse(h + 1) { 0f }) continue
            // Estimate the background before the peak. Including the strike itself
            // in a short opening window can suppress the first hit after silence.
            val lo = (h - avgWindow).coerceAtLeast(0)
            var localSum = 0f
            for (k in lo until h) localSum += flux[k]
            val localMean = localSum / (h - lo).coerceAtLeast(1)
            val isolated = h >= 3 && cur > 4f * localMean &&
                cur > 2.5f * maxOf(flux[h - 1], flux[h - 2]) && h - lastAcceptedHop >= 2 * minSpacingHops
            if (cur <= localFloor && !isolated) continue
            val openingHit = h == 0
            val gap = h - lastAcceptedHop
            val flam = sens > .85f && h >= 3 && lastAcceptedHop >= 0 && gap in minSpacingHops..9 &&
                cur > localFloor * 2 && cur > 1.8f * minOf(flux[h - 1], flux[h - 2], flux[h - 3]) &&
                cur > flux[h - 1] * 1.12f
            // In dense material accept a small but abrupt rise over a stable bed.
            // A lone impulse without energy in either adjacent hop is usually a click.
            val preceding = if (h > 0) flux[h - 1] else 0f
            val following = if (h + 1 < numHops) flux[h + 1] else 0f
            val supported = maxOf(preceding, following) >= cur * .085f
            val fastRoll = sens >= .90f && gap in minSpacingHops..12 && lastAcceptedHop >= 0 &&
                h >= 3 && cur > localFloor * 2f && cur > preceding * 1.32f &&
                cur > minOf(flux[h - 2], flux[h - 3]) * 1.55f && following > .25f * cur
            // In a dense phrase the trailing mean still contains the previous hit.
            // Look for a new, sustained rise after a short trough, not a lone click.
            val recovery = sens >= .78f && lastAcceptedHop >= 0 && h >= 4 &&
                gap in minSpacingHops..avgWindow && cur > 1.4f * localFloor &&
                cur > 2.2f * maxOf(preceding, flux[h - 2]) &&
                following >= .32f * cur && cur > .57f * localMean
            val overBed = sens >= .65f && h >= 4 && localMean > localFloor &&
                cur > localMean * 1.24f && cur > preceding * 1.22f &&
                following > localMean * 1.06f && gap >= minSpacingHops
            // Quiet second strike after a loud hit. Require a trough and a sustained
            // neighbour so a single discontinuity cannot trigger this branch.
            val ghost = sens >= .84f && lastAcceptedHop >= 0 && h >= 4 &&
                gap in minSpacingHops..avgWindow && cur > 1.3f * localFloor &&
                cur > 1.85f * maxOf(preceding, flux[h - 2]) &&
                following >= .50f * cur && cur > .46f * localMean
            if (!openingHit && !supported && cur < .12f * maxFlux && !isolated) continue
            if ((openingHit || flam || fastRoll || recovery || ghost || overBed || cur > localMean * thresholdMult) && gap >= minSpacingHops) {
                // Lift isolated ghost notes after quiet gaps, keeping some absolute level weighting.
                val contrast = (cur / maxOf(localFloor, localMean)).coerceAtMost(6f)
                val bonus = if (isolated && sens > .75f && cur < .18f * maxFlux) 1f + (sens - .75f) else 1f
                val strength = cur * (1f + sens * .25f * contrast) * bonus / (1f - .6f * sens * (1f - background[h]))
                if (firstHit == null) firstHit = Candidate(h, strength)
                else if (maxSlices > 1 && (peaks.size < maxSlices - 1 || strength > peaks.element().strength)) {
                    if (peaks.size == maxSlices - 1) peaks.remove()
                    peaks.add(Candidate(h, strength))
                }
                lastAcceptedHop = h
            }
        }

        if (firstHit == null) {
            // Fall back to first active frame above noise floor
            for (i in mono.indices) {
                if (i % 4096 == 0) checkCancelled()
                if (abs(mono[i]) > 0.01f) {
                    return intArrayOf(findNearestZeroCrossing(mono, i, sampleRate / 400))
                }
            }
            return intArrayOf(0)
        }

        val chosen = (listOf(requireNotNull(firstHit)) + peaks).sortedBy { it.hopIdx }

        val snapRadius = (sampleRate / 1000).coerceAtLeast(1) // Keep the crossing before the attack
        val result = IntArray(chosen.size)
        for (i in chosen.indices) {
            // Refine each 5 ms peak with a short energy rise, preserving the original
            // timing of swung hits instead of quantizing to a grid.
            val peakFrame = chosen[i].hopIdx * hop
            val sub = (hop / 5).coerceAtLeast(1)
            var rawFrame = (peakFrame - hop / 2).coerceIn(0, mono.lastIndex)
            var previous = 0.0
            var best = 0.0
            for (start in maxOf(0, peakFrame - 2 * hop) until minOf(mono.size, peakFrame + hop) step sub) {
                var power = 0.0
                for (j in start until minOf(mono.size, start + sub)) {
                    val sample = mono[j].toDouble()
                    if (sample.isFinite()) power += sample * sample
                }
                val rise = power - previous
                if ((start == 0 || start >= peakFrame - hop) && rise > best && power > previous * 1.65) {
                    rawFrame = (start - sub).coerceAtLeast(0)
                    best = rise
                }
                previous = power
            }
            result[i] = findNearestZeroCrossing(mono, rawFrame, snapRadius)
        }
        return result.distinct().sorted().toIntArray()
    }

    // The upper sensitivity range admits fast sixteenth notes and flams.
    private fun minimumSpacing(sensitivity: Float): Double {
        val s = sensitivity.coerceIn(.5f, .95f)
        // Reserve the highest range for short double strikes.
        return .065 - .030 * ((s - .5f) / .45f) - .015 * ((s - .85f).coerceAtLeast(0f) / .10f)
    }

    /** Separate phrases at quiet gaps, keeping a short lead-in before each hit.
     * Each channel must be quiet. Keep only the longest gaps in bounded storage. */
    fun silenceBoundaries(audio: DecodedAudio, check: () -> Unit): List<Pair<Int, Int>> {
        val channels = audio.channels
        require(channels in 1..2 && audio.sampleRate == DrumSynth.SAMPLE_RATE)
        val frames = minOf(audio.totalFrames, audio.pcmData.size / channels)
        val rate = audio.sampleRate
        val minGap = rate * 70 / 1000
        val lead = rate / 500
        val high = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
        if (frames < 64) return emptyList()
        // Estimate background from the quietest 10% of evenly spaced 5 ms windows.
        // Bound both the work and the threshold so sustained music cannot become silence.
        val window = (rate / 200).coerceAtLeast(1)
        val probes = FloatArray((frames / window).coerceIn(1, 256))
        for (i in probes.indices) {
            check()
            val start = ((frames - window).coerceAtLeast(0).toLong() * i / (probes.size - 1).coerceAtLeast(1)).toInt()
            var peak = 0f
            for (f in start until minOf(start + window, frames)) {
                peak = maxOf(peak, frameAmplitude(audio.pcmData, high, channels, f))
            }
            probes[i] = peak
        }
        probes.sort()
        val threshold = (probes[probes.size / 10] * 1.45f)
            .coerceIn(.0005f, (probes.last() * .025f).coerceIn(.0005f, .012f))
        // Preserve quiet, coherent bass tails even if wide-band hiss raises the gate.
        // Track the two channels separately so opposite polarities cannot cancel.
        val bass = FloatArray(channels)
        val bassGate = threshold * .55f
        val cuts = IntArray(15)
        val lengths = IntArray(15)
        var first = -1
        var last = -1
        var weakest = 0
        // Short hysteresis protects soft tails around the gate. Do not let
        // low-level noise sustain the open gate after the release interval.
        var lastStrong = -rate
        val release = rate / 125
        for (frame in 0 until frames) {
            if (frame % 4096 == 0) check()
            var active = false
            var tail = false
            for (c in 0 until channels) {
                val x = sourceSample(audio.pcmData, high, frame * channels + c)
                bass[c] += .0284f * (x - bass[c])
                val level = abs(x)
                if (level > threshold || abs(bass[c]) > bassGate ||
                    abs(x - bass[c]) > threshold * 1.15f) active = true
                if (level > threshold * .64f) tail = true
            }
            if (active) lastStrong = frame
            else if (!tail || frame - lastStrong > release) continue
            val gap = frame - last - 1
            if (last < 0) first = maxOf(0, frame - lead)
            else if (gap >= minGap && gap > lengths[weakest]) {
                cuts[weakest] = frame - lead
                lengths[weakest] = gap
                for (i in lengths.indices) if (lengths[i] < lengths[weakest]) weakest = i
            }
            last = frame
        }
        if (first < 0) return emptyList()
        val end = minOf(frames, last + 1 + rate / 100)
        val marks = mutableListOf(first)
        for (cut in cuts.sorted()) if (cut - marks.last() >= 64 && end - cut >= 64) marks.add(cut)
        if (end - marks.last() >= 64) marks.add(end)
        return marks.zipWithNext()
    }

    fun detectBoundaries(
        decoded: DecodedAudio,
        mode: ChopMode = ChopMode.TRANSIENT_AUTO,
        sensitivity: Float = 0.5f,
        maxPads: Int = 16,
        checkCancelled: () -> Unit = {},
        focus: String = "ALL",
        fallbackToGrid: Boolean = true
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
                val breaks = focus == "BREAK"
                val multi = breaks || focus == "MULTI"
                val requested = if (sensitivity.isFinite()) sensitivity.coerceIn(0f, 1f) else .5f
                val sens = if (breaks) .75f + .20f * requested else requested
                val spacing = (decoded.sampleRate * minimumSpacing(sens)).roundToInt()
                // Keep a reserve before merging coincident stereo and multi-band attacks.
                val budget = if (breaks) maxSliceCount * 3 else if (multi || ch == 2) maxSliceCount * 2 else maxSliceCount
                val bands = if (multi) listOf("KICK", "SNARE", "HIGH") else listOf(focus)
                // The detector only retains frame indices, so all six stereo scans can share one buffer.
                val signal = FloatArray(totalFrames)
                // Imports have already been converted to the required 48 kHz clock.
                val lowStep = .025f
                val highStep = .48f
                val bandOnsets = bands.map { band -> (0 until ch).flatMap { channel ->
                    checkCancelled()
                    var hasSignal = false
                    var low = 0f
                    var upper = 0f
                    val lowBand = band == "KICK"
                    val midBand = band == "SNARE"
                    val highBand = band == "HIGH"
                    for (frame in signal.indices) {
                        if (frame % 4096 == 0) checkCancelled()
                        val sample = sourceSample(decoded.pcmData, high, frame * ch + channel)
                        if (lowBand || midBand) low += lowStep * (sample - low)
                        if (highBand || midBand) upper += highStep * (sample - upper)
                        val filtered = when {
                            lowBand -> low
                            midBand -> upper - low
                            highBand -> sample - upper
                            else -> sample
                        }
                        if (abs(filtered) > 1e-5f) hasSignal = true
                        signal[frame] = filtered
                    }
                    if (hasSignal) detectTransientFrames(signal, decoded.sampleRate, sens, budget, checkCancelled).toList()
                    else emptyList()
                } }
                val onsets = mutableListOf<Int>()
                // Keep insertion order for equal scores. Index stereo hits only in MULTI.
                val candidates = linkedSetOf<Int>()
                for (hits in bandOnsets) candidates.addAll(hits)
                val indexed = if (multi) bandOnsets.map { it.toIntArray().apply { sort() } } else emptyList()
                fun IntArray.supports(frame: Int): Boolean {
                    val radius = decoded.sampleRate / 250
                    val lower = binarySearch(frame - radius)
                    if (lower >= 0) return true
                    val next = -lower - 1
                    return next < size && this[next] <= frame + radius
                }
                val scored = candidates.map { frame ->
                    checkCancelled()
                    // Favor sustained energy rises over a single noisy sample.
                    val window = decoded.sampleRate / 80
                    fun energy(start: Int, end: Int): Double {
                        var sum = 0.0
                        for (k in start until end) {
                            val x = frameAmplitude(decoded.pcmData, high, ch, k)
                            sum += x * x
                        }
                        return sum / (end - start).coerceAtLeast(1)
                    }
                    val prior = energy(maxOf(0, frame - window), frame)
                    val attack = energy(frame, min(totalFrames, frame + window))
                    val afterSilence = prior < 1e-6 && attack > 1e-5
                    val rise = attack - .65 * min(prior, attack)
                    // Compress the rank of loud hits at high sensitivity so that
                    // a quiet, well-separated onset can compete with sustained peaks.
                    val contrast = ((attack - prior) / (attack + prior + 1e-10)).coerceIn(0.0, 1.0)
                    val lift = sens * contrast
                    val score = rise + lift * (sqrt(rise) - rise) * .28
                    // Boost closely aligned attacks from multiple bands, but cap stereo votes.
                    val support = if (multi) {
                        indexed.count { it.supports(frame) } - 1
                    } else 0
                    // A bass onset can be masked in full-band RMS by an ongoing melody.
                    // Measure its local rise on each channel without summing opposite phases.
                    val bassLift = if (multi && frame >= window &&
                        indexed.first().supports(frame)) {
                        var best = 0.0
                        for (channel in 0 until ch) {
                            var bass = 0f
                            var before = 0.0
                            var after = 0.0
                            for (i in maxOf(0, frame - 2 * window) until min(totalFrames, frame + window)) {
                                bass += lowStep * (sourceSample(decoded.pcmData, high, i * ch + channel) - bass)
                                if (i >= frame) after += bass * bass
                                else if (i >= frame - window) before += bass * bass
                            }
                            best = maxOf(best, (after - before) / (after + before + window * 1e-5))
                        }
                        .32 * sens * best
                    } else 0.0
                    // Breaks often have quieter ghost snares between very loud kicks.
                    // Give a supported mid-band onset more weight than a sustained wash.
                    val rank = if (breaks) {
                        val mid = indexed[1].supports(frame)
                        val onlyAir = !mid && !indexed[0].supports(frame)
                        val weight = when {
                            onlyAir -> .78
                            mid -> 1.0 + .40 * contrast
                            else -> 1.0
                        }
                        sqrt(score) * weight * (.80 + .20 * contrast)
                    } else score
                    frame to rank * (1.0 + .075 * support + bassLift) * (if (afterSilence) 1.6 else 1.0)
                }.sortedByDescending { it.second }
                scored.minOfOrNull { it.first }?.let { onsets.add(it) }
                for ((frame, _) in scored) {
                    if (onsets.size == maxSliceCount) break
                    if (onsets.none { abs(frame - it) < spacing }) onsets.add(frame)
                }
                onsets.sort()
                if (onsets.isEmpty()) {
                    if (fallbackToGrid) equalGridBoundaries(totalFrames, min(16, maxSliceCount)) else emptyList()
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
        order: List<Int> = emptyList(),
        collectorBudgetBytes: Long? = null,
        normalizeSlices: Boolean = true,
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
        require(slots.size <= maxSliceCount && slots.distinct().sorted() == boundaries.indices.toList())
        if (collectorBudgetBytes != null) {
            // Match both pitch converters and both eight-second caps before allocating pad buffers.
            val limit = maxPadFrames.toLong()
            val bytes = slots.sumOf { source ->
                val (start, end) = boundaries[source]
                val span = (end - start).toLong().coerceIn(0L, limit)
                if (span < 64L) return@sumOf 0L
                val floating = high != null
                val semi = pitchSemitones
                val frames = when {
                    !semi.isFinite() || abs(semi) < .05f -> span
                    floating -> span * decoded.sampleRate / pitchRate(semi, decoded.sampleRate)
                    else -> (span / Math.pow(2.0, semi.coerceIn(-48f, 48f) / 12.0)).roundToLong()
                }.coerceIn(1L, limit)
                val channels = if (ch == 2) 3 else 1
                frames * channels * (if (floating) 6 else 2)
            }
            require(bytes <= collectorBudgetBytes) { "PADS LIMIT • SHORTEN SLICES, FREE A BANK OR SAVE ZIP" }
        }
        return slots.mapNotNull { source ->
            val (rawStart, rawEnd) = boundaries[source]
            checkCancelled()
            val reverse = source in reversedPads
            val left = rawStart.coerceIn(0, totalFrames - 1)
            val right = rawEnd.coerceIn(left + 1, totalFrames)
            // Bound the first eight seconds in playback order, including for backwards cues.
            val start = if (reverse) maxOf(left, right - maxPadFrames) else left
            val end = if (reverse) right else min(right, left + maxPadFrames)
            val sliceFrames = end - start
            if (sliceFrames < 64) return@mapNotNull null

            if (high != null) {
                val semitones = pitchSemitones
                val slice = if (!reverse) FloatArray(sliceFrames * ch) {
                    if ((it and 4095) == 0) checkCancelled()
                    sourceSample(decoded.pcmData, high, start * ch + it)
                } else {
                    val result = FloatArray(sliceFrames * ch)
                    copyBackwards(start, end, ch, checkCancelled) { dst, src -> result[dst] = sourceSample(decoded.pcmData, high, src) }
                    result
                }
                val pitched = if (semitones.isFinite() && abs(semitones) >= 0.05f) {
                    val rate = pitchRate(semitones, decoded.sampleRate)
                    WavFileDecoder.resampleFloat(slice, ch, rate, decoded.sampleRate, checkCancelled, maxOutputFrames = maxPadFrames)
                } else slice
                val pitchedFrames = pitched.size / ch
                val framesPerMs = (decoded.sampleRate / 1000).coerceAtLeast(1)
                val fadeIn = fadeFrames(pitchedFrames, framesPerMs, true, edgePeak(ch) { pitched[it] })
                val fadeOut = fadeFrames(pitchedFrames, framesPerMs, false, edgePeak(ch) { pitched[pitched.lastIndex - it] })
                // The interior is unity gain. Touch only the two short edge regions.
                checkCancelled()
                for (f in 0 until fadeIn) {
                    val gain = fadeGain(f, fadeIn)
                    for (c in 0 until ch) pitched[f * ch + c] *= gain
                }
                for (f in 0 until fadeOut) {
                    val gain = fadeGain(f, fadeOut)
                    for (c in 0 until ch) pitched[(pitchedFrames - 1 - f) * ch + c] *= gain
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
                val normalized = if (normalizeSlices) KitHeadroom.matchHeadroomFloat(colored, -14f, checkCancelled = checkCancelled, inPlace = true) else colored
                // Produce the Float and PCM views together. Downmix before rounding.
                val stereoFloat = if (ch == 2) normalized else null
                val stereoPcm = if (ch == 2) ShortArray(normalized.size) else null
                val mono = if (ch == 2) FloatArray(normalized.size / 2) else normalized
                val monoPcm = ShortArray(mono.size)
                fun clean(x: Float) = if (x.isFinite()) x.coerceIn(-1f, 1f) else 0f
                fun quantize(x: Float) = (x * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
                for (f in mono.indices) {
                    if ((f and 2047) == 0) checkCancelled()
                    val i = f * ch
                    val left = clean(normalized[i])
                    if (stereoPcm != null) {
                        val right = clean(normalized[i + 1])
                        normalized[i] = left
                        normalized[i + 1] = right
                        stereoPcm[i] = quantize(left)
                        stereoPcm[i + 1] = quantize(right)
                        mono[f] = (left + right) * .5f
                    } else mono[f] = left
                    monoPcm[f] = quantize(mono[f])
                }
                val idx = outIdx++
                val name = if (slots.size == 1) cleanBase else "%s_%02d".format(Locale.ROOT, cleanBase, idx + 1)
                val pad = KitPad(padIndex = idx, name = name.take(18), pcm = monoPcm, stereoPcm = stereoPcm,
                    muteGroup = chokeGroup.coerceIn(0, 10)).withFloatAudio(mono)
                return@mapNotNull if (stereoFloat != null) pad.withStereoFloatAudio(stereoFloat) else pad
            }

            val slicePcm = ShortArray(sliceFrames * ch)
            if (reverse) {
                copyBackwards(start, end, ch, checkCancelled) { dst, src -> slicePcm[dst] = decoded.pcmData[src] }
            } else {
                System.arraycopy(decoded.pcmData, start * ch, slicePcm, 0, sliceFrames * ch)
            }

            val rawPitched = if (abs(pitchSemitones) >= 0.05f) {
                PcmResampler.pitchShiftPcm(slicePcm, ch, pitchSemitones, checkCancelled, maxOutputFrames = maxPadFrames)
            } else {
                slicePcm
            }
            val maxPitchedShorts = maxPadFrames * ch
            val pitched = if (rawPitched.size > maxPitchedShorts) rawPitched.copyOf(maxPitchedShorts) else rawPitched
            val pitchedFrames = pitched.size / ch
            val framesPerMs = decoded.sampleRate / 1000
            applyMicroFades(pitched, ch,
                fadeFrames(pitchedFrames, framesPerMs, true, edgePeak(ch) { pitched[it] / 32768f }),
                fadeFrames(pitchedFrames, framesPerMs, false, edgePeak(ch) { pitched[pitched.lastIndex - it] / 32768f }))

            val processed = MasterColorProcessor.processInterleaved(pitched, ch, colorMode, decoded.sampleRate, checkCancelled)
            val colored = if (normalizeSlices) KitHeadroom.matchHeadroom(processed, -14f,
                checkCancelled = checkCancelled) else processed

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
            val padName = if (slots.size == 1) cleanBase else "%s_%02d".format(Locale.ROOT, cleanBase, currentIdx + 1)
            KitPad(
                padIndex = currentIdx,
                name = padName.take(18),
                pcm = monoOut,
                stereoPcm = stereoOut,
                muteGroup = chokeGroup.coerceIn(0, 10)
            )
        }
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
        if (mono.size < 2) return 0
        val center = frame.coerceIn(0, mono.lastIndex)
        val limit = radius.coerceIn(0, mono.lastIndex)
        // Prefer a quiet boundary just before the attack over a steep crossing
        // just after it. Stop once distance alone exceeds the best score.
        var best = center
        var score = Float.POSITIVE_INFINITY
        for (distance in 0..limit) {
            if (distance.toFloat() > score) break
            for (side in 0..1) {
                if (distance == 0 && side == 1) continue
                val i = if (side == 0) center - distance else center + distance
                if (i !in 1..mono.lastIndex) continue
                val left = mono[i - 1]
                val right = mono[i]
                if (!left.isFinite() || !right.isFinite()) continue
                if ((left <= 0f && right >= 0f) || (left >= 0f && right <= 0f)) {
                    val cost = distance + minOf(8, limit).toFloat() * (abs(left) + abs(right)).coerceAtMost(1f)
                    if (cost < score) {
                        score = cost
                        best = i
                    }
                }
            }
        }
        return best
    }

    private fun sourceSample(pcm: ShortArray, high: FloatArray?, i: Int): Float {
        val x = high?.get(i)
        return if (x != null && x.isFinite()) x.coerceIn(-1f, 1f) else pcm[i] / 32768f
    }

    private fun frameAmplitude(pcm: ShortArray, high: FloatArray?, channels: Int, frame: Int): Float {
        if (high != null) return maxOf(abs(sourceSample(pcm, high, frame * channels)),
            abs(sourceSample(pcm, high, frame * channels + channels - 1)))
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
            if (frameAmplitude(pcm, high, channels, i) > 0.002f) {
                // Follow the decay for up to 60 ms while it remains above the quiet floor.
                var last = i
                for (j in i + 1 until minOf(totalFrames, i + 2881)) {
                    if (j - last > 240) break
                    if (frameAmplitude(pcm, high, channels, j) > .00035f) last = j
                }
                return (last + 240).coerceAtMost(totalFrames)
            }
        }
        return totalFrames
    }

    private inline fun edgePeak(channels: Int, sample: (Int) -> Float): Float =
        if (channels == 2) maxOf(abs(sample(0)), abs(sample(1))) else abs(sample(0))

    /** Fade lengths on the source timeline, for unpitched playback in either direction. */
    fun sourceFades(audio: DecodedAudio, first: Int, end: Int, reverse: Boolean): Pair<Int, Int> {
        val ch = audio.channels
        if (ch !in 1..2 || first < 0 || end > audio.pcmData.size / ch || end - first < 64) return 0 to 0
        val frames = minOf(end - first, audio.sampleRate * 8)
        val start = if (reverse) end - frames else first
        val high = audio.pcmFloat?.takeIf { it.size == audio.pcmData.size }
        fun edge(f: Int) = edgePeak(ch) { c ->
            val i = f * ch + c
            sourceSample(audio.pcmData, high, i)
        }
        val ms = (audio.sampleRate / 1000).coerceAtLeast(1)
        return fadeFrames(frames, ms, !reverse, edge(start)) to
            fadeFrames(frames, ms, reverse, edge(start + frames - 1))
    }

    private fun fadeFrames(frames: Int, framesPerMs: Int, attack: Boolean, edge: Float): Int {
        val amplitude = if (edge.isFinite()) (edge * 4f).coerceIn(0f, 1f) else 1f
        val ms = if (attack) .12f + .88f * amplitude * amplitude
            else .35f + 7.65f * amplitude * amplitude
        return min((framesPerMs * ms).roundToInt(), frames / if (attack) 100 else 12).coerceAtLeast(1)
    }

    private fun fadeGain(index: Int, length: Int): Float {
        val x = index.toFloat() / length
        return x * x * (3f - 2f * x)
    }

    private fun applyMicroFades(pcm: ShortArray, channels: Int, fadeInFrames: Int, fadeOutFrames: Int) {
        val totalFrames = pcm.size / channels
        if (totalFrames <= 0) return
        for (f in 0 until fadeInFrames.coerceAtMost(totalFrames)) {
            val g = fadeGain(f, fadeInFrames)
            for (c in 0 until channels) {
                pcm[f * channels + c] = (pcm[f * channels + c] * g).roundToInt().toShort()
            }
        }
        for (k in 0 until fadeOutFrames.coerceAtMost(totalFrames)) {
            val f = totalFrames - 1 - k
            val g = fadeGain(k, fadeOutFrames)
            for (c in 0 until channels) {
                pcm[f * channels + c] = (pcm[f * channels + c] * g).roundToInt().toShort()
            }
        }
    }
}
