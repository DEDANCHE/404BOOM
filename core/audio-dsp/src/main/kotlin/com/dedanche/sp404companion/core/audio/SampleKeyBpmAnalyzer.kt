package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SampleKeyBpmEstimate(
    val bpm: Int?,
    val bpmConfidence: Int,
    val firstBeat: Int?,
    val f0Note: String?,
    val f0Hz: Int?,
    val keyRootMidi: Int?,
    val keyScale: MusicalScale?,
    val keyLabel: String?,
    val keyConfidence: Int
)

/**
 * Pure-JVM bounded analyzer for Slicer Studio:
 * - Dual-band (full-band + ~180 Hz low-band) onset novelty BPM detector with harmonic lag reinforcement
 *   and gentle tempo prior.
 * - Polyphonic chromagram (Goertzel across C2..B4) + Krumhansl-Schmuckler major/minor key estimator.
 * - Monophonic local autocorrelation F0 fallback for single hits / 808 one-shots.
 */
object SampleKeyBpmAnalyzer {
    private val PITCH_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    // Krumhansl-Schmuckler tonal hierarchy profiles (C=0..B=11)
    private val MAJOR_PROFILE = doubleArrayOf(
        6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88
    )
    private val MINOR_PROFILE = doubleArrayOf(
        6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17
    )

    private val EMPTY = SampleKeyBpmEstimate(
        bpm = null,
        bpmConfidence = 0,
        firstBeat = null,
        f0Note = null,
        f0Hz = null,
        keyRootMidi = null,
        keyScale = null,
        keyLabel = null,
        keyConfidence = 0
    )

    fun analyze(
        audio: DecodedAudio,
        from: Int = 0,
        untilFrame: Int = audio.totalFrames,
        checkCancelled: () -> Unit = {}
    ): SampleKeyBpmEstimate {
        val rate = audio.sampleRate
        val ch = audio.channels
        if (ch !in 1..2 || rate !in 1..384000 || from < 0 || untilFrame <= from) return EMPTY
        val available = minOf(audio.totalFrames, audio.pcmData.size / ch, untilFrame)
        val frames = minOf(available - from, rate * 45)
        if (frames <= 0) return EMPTY

        val hop = maxOf(1, rate / 200) // ~5 ms hop
        val numHops = frames / hop
        if (numHops <= 0) return EMPTY

        val lpAlpha = (1.0 - exp(-2.0 * PI * 180.0 / rate)).coerceIn(0.001, 0.9)
        val attacks = DoubleArray(numHops)
        var prevFull = 0.0
        var prevLow = 0.0
        var loudest = 0.0
        var anchor = 0
        var loudestChannel = 0
        val lpState = DoubleArray(ch)

        for (i in 0 until numHops) {
            if ((i and 31) == 0) checkCancelled()
            var energyFull = 0.0
            var energyLow = 0.0
            val base = (from + i * hop) * ch
            for (c in 0 until ch) {
                var sumFull = 0.0
                var sumLow = 0.0
                var lp = lpState[c]
                for (f in 0 until hop) {
                    val x = audio.pcmData[base + f * ch + c] / 32768.0
                    lp += lpAlpha * (x - lp)
                    sumFull += x * x
                    sumLow += lp * lp
                }
                lpState[c] = lp
                energyFull = max(energyFull, sumFull)
                energyLow = max(energyLow, sumLow)
                if (sumFull > loudest) {
                    loudest = sumFull
                    anchor = i * hop
                    loudestChannel = c
                }
            }
            val levelFull = ln(1.0 + 80.0 * sqrt(energyFull / hop))
            val levelLow = ln(1.0 + 80.0 * sqrt(energyLow / hop))
            val novFull = max(0.0, levelFull - prevFull)
            val novLow = max(0.0, levelLow - prevLow)
            attacks[i] = 0.65 * novFull + 0.35 * novLow
            prevFull = levelFull
            prevLow = levelLow
        }

        if (loudest < hop * 1e-8) return EMPTY

        // Center-smooth [1, 2, 1] to tolerate slight swing/humanization.
        var leftAttack = 0.0
        for (i in attacks.indices) {
            val raw = attacks[i]
            attacks[i] = leftAttack + 2.0 * raw + attacks.getOrElse(i + 1) { 0.0 }
            leftAttack = raw
        }

        fun similarity(x: DoubleArray, lag: Int): Double {
            var dot = 0.0
            var power = 0.0
            for (i in lag until x.size) {
                if ((i and 4095) == 0) checkCancelled()
                val a = x[i]
                val b = x[i - lag]
                dot += a * b
                power += a * a + b * b
            }
            return 2.0 * dot / (power + 1e-15)
        }

        // === BPM estimation (60..190 BPM with harmonic reinforcement + tempo prior) ===
        val ticks = rate.toDouble() / hop
        val minLag = ceil(ticks * 60.0 / 190.0).toInt().coerceAtLeast(2)
        val maxLag = min((ticks * 60.0 / 60.0).toInt(), attacks.size / 3)
        var bpm: Int? = null
        var confidence = 0
        var winner = 0
        var best = 0.22

        if (maxLag >= minLag) {
            val beatScores = DoubleArray(maxLag + 1)
            val correlations = DoubleArray(maxLag * 2 + 1) { -1.0 }
            fun correlation(lag: Int): Double {
                if (lag !in 1 until correlations.size || lag >= attacks.size) return 0.0
                val cached = correlations[lag]
                if (cached >= 0.0) return cached
                return similarity(attacks, lag).also { correlations[lag] = it }
            }

            for (lag in minLag..maxLag) {
                checkCancelled()
                val r1 = correlation(lag)
                val r2 = if (lag * 2 < attacks.size) correlation(lag * 2) else 0.0
                val baseScore = 0.75 * r1 + 0.25 * r2
                val candBpm = 60.0 * ticks / lag
                val octaveDist = log2(candBpm / 118.0) / 0.55
                val prior = 0.88 + 0.12 * exp(-0.5 * octaveDist * octaveDist)
                val score = baseScore * prior
                beatScores[lag] = score
                if (score > best) {
                    best = score
                    winner = lag
                }
            }

            if (winner > 0) {
                val offset = if (winner > minLag && winner < maxLag) {
                    val left = beatScores[winner - 1]
                    val right = beatScores[winner + 1]
                    0.5 * (right - left) / (2.0 * best - left - right).coerceAtLeast(1e-12)
                } else 0.0
                bpm = (60.0 * ticks / (winner + offset)).roundToInt().coerceIn(30, 300)
                var rival = 0.0
                for (lag in minLag..maxLag) {
                    if (abs(lag - winner) > 3) rival = max(rival, beatScores[lag])
                }
                confidence = ((best - 0.35 * rival) * 100.0).roundToInt().coerceIn(0, 100)
                // Exact bar-length lock for complete 4/4 loops
                if (from == 0 && frames == audio.totalFrames && confidence >= 45) {
                    val estimate = requireNotNull(bpm)
                    for (bars in intArrayOf(1, 2, 4, 8)) {
                        val exact = 240.0 * bars * rate / frames
                        if (abs(exact - estimate) <= estimate * 0.015) {
                            bpm = exact.roundToInt()
                            break
                        }
                    }
                }
            }
        }

        // === Phase / first beat estimation ===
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
                if (minOf(d, winner - d) > tolerance) alternative = max(alternative, phase[i])
            }
            if (score > alternative * 1.08) {
                val floor = 0.25 * score / maxOf(1, limit / winner)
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
            checkCancelled()
        }

        // === Monophonic local F0 estimate (useful for single hits / 808 one-shots) ===
        val step = max(1, rate / 8000)
        val hz = rate.toDouble() / step
        val start = anchor + hop
        val n = min((hz * 0.14).toInt(), (frames - start) / step)
        var f0Note: String? = null
        var f0Hz: Int? = null
        if (n >= hz * 0.05) {
            val x = DoubleArray(n) { i ->
                var sum = 0.0
                for (j in 0 until step) sum += audio.pcmData[(from + start + i * step + j) * ch + loudestChannel]
                sum / step
            }
            val mean = x.average()
            for (i in x.indices) x[i] -= mean
            val scores = DoubleArray(min(n / 2, (hz / 40.0).toInt()) + 1)
            for (i in 1 until scores.size) {
                if ((i and 15) == 0) checkCancelled()
                scores[i] = similarity(x, i)
            }
            var threshold = 0.78
            for (i in (hz / 1000.0).toInt() until scores.size) threshold = max(threshold, 0.94 * scores[i])
            for (i in max(2, (hz / 1000.0).toInt()) until scores.lastIndex) {
                val a = scores[i - 1]
                val b = scores[i]
                val c = scores[i + 1]
                if (b < threshold || b <= a || b < c) continue
                val period = i + 0.5 * (a - c) / (a - 2.0 * b + c)
                val midi = (69.0 + 12.0 * log2(hz / period / 440.0)).roundToInt()
                f0Note = Sub808Synth.noteName(midi)
                f0Hz = (hz / period).roundToInt()
                break
            }
        }

        // === Polyphonic Chromagram + Krumhansl-Schmuckler Key/Mode Estimator ===
        val keyResult = estimateKeyKrumhansl(audio, from, frames, checkCancelled)

        return SampleKeyBpmEstimate(
            bpm = bpm,
            bpmConfidence = confidence,
            firstBeat = firstBeat,
            f0Note = f0Note,
            f0Hz = f0Hz,
            keyRootMidi = keyResult.rootMidi,
            keyScale = keyResult.scale,
            keyLabel = keyResult.label,
            keyConfidence = keyResult.confidence
        )
    }

    private data class KeyResult(
        val rootMidi: Int? = null,
        val scale: MusicalScale? = null,
        val label: String? = null,
        val confidence: Int = 0
    )

    private fun estimateKeyKrumhansl(
        audio: DecodedAudio,
        from: Int,
        frames: Int,
        checkCancelled: () -> Unit
    ): KeyResult {
        val rate = audio.sampleRate
        val ch = audio.channels
        if (frames < rate / 4) return KeyResult()

        val decim = maxOf(1, rate / 12000)
        val effRate = rate.toDouble() / decim
        val maxSamples = min(frames / decim, (effRate * 20.0).toInt())
        if (maxSamples < 1024) return KeyResult()

        val mono = DoubleArray(maxSamples) { i ->
            if ((i and 4095) == 0) checkCancelled()
            var sum = 0.0
            for (d in 0 until decim) {
                val base = (from + i * decim + d) * ch
                for (c in 0 until ch) {
                    sum += audio.pcmData[base + c] / 32768.0
                }
            }
            sum / (decim * ch)
        }

        val winSize = when {
            maxSamples >= 4096 -> 4096
            maxSamples >= 2048 -> 2048
            else -> 1024
        }
        val window = DoubleArray(winSize) { i ->
            0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))
        }

        // Precompute Goertzel coefficients for MIDI 36..71 (C2..B4)
        val midiNotes = (36..71).filter { midi ->
            val f = 440.0 * 2.0.pow((midi - 69) / 12.0)
            f < effRate * 0.45
        }
        val coeffs = DoubleArray(midiNotes.size) { idx ->
            val f = 440.0 * 2.0.pow((midiNotes[idx] - 69) / 12.0)
            2.0 * cos(2.0 * PI * f / effRate)
        }
        val pitchClasses = IntArray(midiNotes.size) { idx -> midiNotes[idx] % 12 }

        val maxStart = (maxSamples - winSize).coerceAtLeast(0)
        val frameCount = min(32, max(1, (maxStart / (winSize / 2)) + 1))
        val chroma = DoubleArray(12)
        val windowed = DoubleArray(winSize)
        var usedFrames = 0

        for (fi in 0 until frameCount) {
            checkCancelled()
            val start = if (frameCount == 1) 0 else (maxStart.toLong() * fi / (frameCount - 1)).toInt()
            var sumSq = 0.0
            for (j in 0 until winSize) {
                val v = mono[start + j] * window[j]
                windowed[j] = v
                sumSq += v * v
            }
            val rms = sqrt(sumSq / winSize)
            if (rms <= 1e-4) continue
            usedFrames++

            for (m in midiNotes.indices) {
                val coeff = coeffs[m]
                var s1 = 0.0
                var s2 = 0.0
                for (j in 0 until winSize) {
                    val s0 = windowed[j] + coeff * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                val mag2 = max(0.0, s1 * s1 + s2 * s2 - coeff * s1 * s2)
                chroma[pitchClasses[m]] += sqrt(mag2)
            }
        }

        if (usedFrames == 0) return KeyResult()
        var normSq = 0.0
        for (v in chroma) normSq += v * v
        if (normSq <= 1e-12) return KeyResult()
        val invNorm = 1.0 / sqrt(normSq)
        for (i in chroma.indices) chroma[i] *= invNorm

        var bestCorr = -2.0
        var secondBest = -2.0
        var bestRoot = 0
        var bestIsMajor = true

        for (root in 0 until 12) {
            val majCorr = pearsonRotated(chroma, MAJOR_PROFILE, root)
            if (majCorr > bestCorr) {
                secondBest = bestCorr
                bestCorr = majCorr
                bestRoot = root
                bestIsMajor = true
            } else if (majCorr > secondBest) {
                secondBest = majCorr
            }

            val minCorr = pearsonRotated(chroma, MINOR_PROFILE, root)
            if (minCorr > bestCorr) {
                secondBest = bestCorr
                bestCorr = minCorr
                bestRoot = root
                bestIsMajor = false
            } else if (minCorr > secondBest) {
                secondBest = minCorr
            }
        }

        if (bestCorr < 0.42) return KeyResult()
        val confidence = ((bestCorr.coerceAtLeast(0.0) * 0.7 + (bestCorr - secondBest).coerceAtLeast(0.0) * 1.5) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
        val scale = if (bestIsMajor) MusicalScale.MAJOR else MusicalScale.NATURAL_MINOR
        val label = "${PITCH_NAMES[bestRoot]} ${if (bestIsMajor) "MAJ" else "MIN"}"
        return KeyResult(
            rootMidi = 36 + bestRoot,
            scale = scale,
            label = label,
            confidence = confidence
        )
    }

    private fun pearsonRotated(chroma: DoubleArray, profile: DoubleArray, root: Int): Double {
        var meanC = 0.0
        var meanP = 0.0
        for (i in 0 until 12) {
            meanC += chroma[i]
            meanP += profile[i]
        }
        meanC /= 12.0
        meanP /= 12.0
        var num = 0.0
        var denC = 0.0
        var denP = 0.0
        for (i in 0 until 12) {
            val dc = chroma[(i + root) % 12] - meanC
            val dp = profile[i] - meanP
            num += dc * dp
            denC += dc * dc
            denP += dp * dp
        }
        val den = sqrt(denC * denP)
        return if (den <= 1e-12) 0.0 else num / den
    }
}
