package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.*

internal data class SlicePulse(val bpm: Int?, val confidence: Int, val note: String?, val hz: Int? = null, val firstBeat: Int? = null)

/** Bounded analysis of the source. Never changes the marks or the playback rate. */
internal fun estimatePulse(
    audio: DecodedAudio, check: () -> Unit, from: Int = 0, untilFrame: Int = audio.totalFrames
): SlicePulse {
    val rate = audio.sampleRate
    val ch = audio.channels
    if (ch !in 1..2 || rate !in 1..384000 || from < 0 || untilFrame <= from) return SlicePulse(null, 0, null)
    val available = minOf(audio.totalFrames, audio.pcmData.size / ch, untilFrame)
    val frames = minOf(available - from, rate * 45)
    if (frames <= 0) return SlicePulse(null, 0, null)
    val hop = maxOf(1, rate / 200)
    val attacks = DoubleArray(frames / hop)
    var previous = 0.0
    var loudest = 0.0
    var anchor = 0
    var channel = 0
    for (i in attacks.indices) {
        if (i % 32 == 0) check()
        var energy = 0.0
        for (c in 0 until ch) {
            var sum = 0.0
            for (f in i * hop until (i + 1) * hop) {
                val x = audio.pcmData[(from + f) * ch + c] / 32768.0
                sum += x * x
            }
            energy = max(energy, sum)
            if (sum > loudest) {
                loudest = sum
                anchor = i * hop
                channel = c
            }
        }
        val level = ln(1.0 + 80 * sqrt(energy / hop))
        attacks[i] = max(0.0, level - previous)
        previous = level
    }
    if (loudest < hop * 1e-8) return SlicePulse(null, 0, null)
    // Smooth by one bin on either side to tolerate off-grid hits.
    // Centre the smoothing kernel. A one-bin shift used to erase an attack at frame 0.
    var leftAttack = 0.0
    for (i in attacks.indices) {
        val raw = attacks[i]
        attacks[i] = leftAttack + 2 * raw + attacks.getOrElse(i + 1) { 0.0 }
        leftAttack = raw
    }
    fun similarity(x: DoubleArray, lag: Int): Double {
        var dot = 0.0
        var power = 0.0
        for (i in lag until x.size) {
            if ((i and 4095) == 0) check()
            val a = x[i]
            val b = x[i - lag]
            dot += a * b
            power += a * a + b * b
        }
        return 2 * dot / (power + 1e-15)
    }
    val ticks = rate.toDouble() / hop
    val minLag = ceil(ticks / 3).toInt()
    val maxLag = min((ticks * 60 / 65).toInt(), attacks.size / 3)
    val beatScores = DoubleArray(maxLag + 1)
    // Octave candidates reuse the same correlations.
    val correlations = DoubleArray(maxLag * 2 + 1) { -1.0 }
    fun correlation(lag: Int): Double {
        val cached = correlations[lag]
        if (cached >= 0.0) return cached
        return similarity(attacks, lag).also { correlations[lag] = it }
    }
    var best = .24
    var winner = 0
    var bpm: Int? = null
    for (lag in minLag..maxLag) {
        check()
        val score = .75 * correlation(lag) + .25 * correlation(2 * lag)
        beatScores[lag] = score
        if (score > best) {
            best = score
            winner = lag
        }
    }
    var confidence = 0
    if (winner > 0) {
        val offset = if (winner > minLag && winner < maxLag) {
            val left = beatScores[winner - 1]
            val right = beatScores[winner + 1]
            0.5 * (right - left) / (2 * best - left - right).coerceAtLeast(1e-12)
        } else 0.0
        bpm = (60 * ticks / (winner + offset)).roundToInt()
        var rival = 0.0
        for (lag in minLag..maxLag) {
            if (abs(lag - winner) > 3) rival = max(rival, beatScores[lag])
        }
        confidence = ((best - .35 * rival) * 100).roundToInt().coerceIn(0, 100)
        // Correct grid drift only for complete 4/4 loops with a close onset estimate.
        if (from == 0 && frames == audio.totalFrames && confidence >= 45) {
            val estimate = requireNotNull(bpm)
            for (bars in intArrayOf(1, 2, 4, 8)) {
                val exact = 240.0 * bars * rate / frames
                if (abs(exact - estimate) <= estimate * .015) {
                    bpm = exact.roundToInt()
                    break
                }
            }
        }
    }
    // Estimate a local fundamental on the loudest channel, away from the initial click.
    val step = max(1, rate / 8000)
    val hz = rate.toDouble() / step
    val start = anchor + hop
    val n = min((hz * .14).toInt(), (frames - start) / step)
    var note: String? = null
    var frequency: Int? = null
    if (n >= hz * .05) {
        val x = DoubleArray(n) { i ->
            var sum = 0.0
            for (j in 0 until step) sum += audio.pcmData[(from + start + i * step + j) * ch + channel]
            sum / step
        }
        val mean = x.average()
        for (i in x.indices) x[i] -= mean
        val scores = DoubleArray(min(n / 2, (hz / 40).toInt()) + 1)
        for (i in 1 until scores.size) {
            if (i % 16 == 0) check()
            scores[i] = similarity(x, i)
        }
        var threshold = .78
        for (i in (hz / 1000).toInt() until scores.size) threshold = max(threshold, .94 * scores[i])
        for (i in max(2, (hz / 1000).toInt()) until scores.lastIndex) {
            val a = scores[i - 1]
            val b = scores[i]
            val c = scores[i + 1]
            if (b < threshold || b <= a || b < c) continue
            val period = i + .5 * (a - c) / (a - 2 * b + c)
            val midi = (69 + 12 * log2(hz / period / 440)).roundToInt()
            note = Sub808Synth.noteName(midi)
            frequency = (hz / period).roundToInt()
            break
        }
    }
    // Estimate phase from repeated attacks, not from the loudest individual hit.
    // Abstain on ambiguous phases. This estimates a beat, not the meter.
    var firstBeat: Int? = null
    if (winner > 0 && confidence >= 35 && from == 0) {
        val phase = DoubleArray(winner)
        val limit = minOf(attacks.size, 16 * winner)
        for (i in 0 until limit) phase[i % winner] += attacks[i]
        val strongest = phase.indices.maxByOrNull { phase[it] } ?: 0
        val score = phase[strongest]
        val tolerance = maxOf(2, winner / 20)
        var alternative = 0.0
        for (i in phase.indices) {
            val d = abs(i - strongest)
            if (minOf(d, winner - d) > tolerance) alternative = maxOf(alternative, phase[i])
        }
        if (score > alternative * 1.08) {
            val floor = .25 * score / maxOf(1, limit / winner)
            var hit = if (strongest > winner - tolerance) strongest - winner else strongest
            while (hit < limit) {
                val lo = maxOf(0, hit - tolerance)
                val hi = minOf(limit - 1, hit + tolerance)
                val peak = (lo..hi).maxByOrNull { attacks[it] }
                if (peak != null && attacks[peak] > floor) {
                    firstBeat = peak * hop
                    break
                }
                hit += winner
            }
        }
        check()
    }
    return SlicePulse(bpm, confidence, note, frequency, firstBeat)
}
