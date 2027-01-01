package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal object ReggaeSkankStringRenderer {
    fun render(
        buf: FloatArray,
        start: Int,
        patch: ReggaeSkankPatch,
        hz: Double,
        sr: Int,
        rng: Random,
        velNorm: Double,
        noteDecay: Double,
        voiceGain: Double,
        checkCancelled: () -> Unit
    ) {
        val isMuted = patch.articulation == ReggaeSkankArticulation.MUTED
        val isNyab = patch.style == ReggaeSkankStyle.NYABINGHI
        val exactPeriod = (sr / hz).coerceIn(4.0, sr / 40.0)
        if (exactPeriod < 16.0) {
            renderShortPeriodString(
                buf, start, patch, hz, sr, rng, velNorm, noteDecay, voiceGain, checkCancelled
            )
            return
        }
        val refCutHz = when {
            isMuted -> 1900.0 + patch.brightness * 2200.0
            isNyab -> 1750.0 + patch.brightness * 2200.0
            else -> 4600.0 + patch.brightness * 5400.0
        }
        var loopDampBase = exp(-REGGAE_SKANK_TWO_PI * refCutHz / sr).coerceIn(0.05, 0.72)
        val regStiff = (261.63 / hz).pow(0.35).coerceIn(0.65, 1.45)
        val baseStiff = (if (isMuted) 0.04 else if (isNyab) 0.05 else 0.13) * regStiff
        var stiffAp = (baseStiff * (48_000.0 / sr)).coerceIn(0.0, 0.35)
        var lpDelay = lowPassPhaseDelay(loopDampBase, hz, sr)
        var apDelay = allPassPhaseDelay(stiffAp, hz, sr)
        if (lpDelay + apDelay > exactPeriod - 2.5) {
            val budget = (exactPeriod - 3.0).coerceAtLeast(0.25)
            val scale = (budget / (lpDelay + apDelay)).coerceIn(0.0, 1.0)
            stiffAp = (stiffAp * scale).coerceIn(0.0, 0.35)
            loopDampBase = (loopDampBase * scale).coerceIn(0.04, 0.65)
            lpDelay = lowPassPhaseDelay(loopDampBase, hz, sr)
            apDelay = allPassPhaseDelay(stiffAp, hz, sr)
        }
        val delaySamples = (exactPeriod - lpDelay - apDelay).coerceIn(3.0, sr / 40.0)
        val bufLen = delaySamples.toInt() + 8
        val line = DoubleArray(bufLen)

        // True physical pluck-position comb on low-passed excitation (eliminates harsh raw-noise fizz)
        val pickPos = (when {
            isMuted -> 0.23
            isNyab -> 0.31
            else -> 0.15
        } + (rng.nextDouble() - 0.5) * 0.018).coerceIn(0.08, 0.38)
        val pickDelay = (delaySamples * pickPos).toInt().coerceIn(1, bufLen - 3)
        // Secondary Strat in-between dual-pickup comb (position 2/4 hollow "quack")
        val pickupDelay = (delaySamples * 0.105).toInt().coerceIn(1, bufLen - 3)
        val excitLen = delaySamples.toInt().coerceIn(6, bufLen - 2)
        val excit = DoubleArray(excitLen)
        val excitCutHz = when {
            isMuted -> (1350.0 + 3400.0 * patch.brightness * velNorm)
            isNyab -> (820.0 + 2100.0 * patch.brightness * velNorm)
            else -> (1850.0 + 5800.0 * patch.brightness * velNorm)
        }.coerceIn(620.0, sr * 0.42)
        val sourceExcitLen = (
            (excitLen.toLong() * REGGAE_SKANK_WAVEGUIDE_EXCITATION_RATE + sr.toLong() - 1L) / sr.toLong()
            ).toInt().coerceAtLeast(2)
        val sourceExcit = DoubleArray(sourceExcitLen)
        val excitLp = (
            1.0 - exp(-REGGAE_SKANK_TWO_PI * excitCutHz / REGGAE_SKANK_WAVEGUIDE_EXCITATION_RATE)
            ).coerceIn(0.05, 0.92)
        var preLp = 0.0
        for (i in sourceExcit.indices) {
            val n = rng.nextDouble() * 2.0 - 1.0
            preLp += (n - preLp) * excitLp
            sourceExcit[i] = preLp
        }
        val sourceStep = (sourceExcitLen - 1).toDouble() / (excitLen - 1).coerceAtLeast(1)
        for (i in excit.indices) {
            val pos = i * sourceStep
            val a = pos.toInt().coerceAtMost(sourceExcit.lastIndex)
            val b = minOf(a + 1, sourceExcit.lastIndex)
            val frac = pos - a
            excit[i] = sourceExcit[a] + (sourceExcit[b] - sourceExcit[a]) * frac
        }
        var excitMean = 0.0
        for (i in 0 until excitLen) excitMean += excit[i]
        excitMean /= excitLen
        for (i in 0 until excitLen) excit[i] -= excitMean
        val pickCombDepth = if (isNyab) 0.68 else 0.84
        for (i in 0 until excitLen) {
            var shaped = if (i >= pickDelay) excit[i] - excit[i - pickDelay] * pickCombDepth else excit[i]
            if (!isNyab && i >= pickupDelay) {
                shaped += excit[i - pickupDelay] * 0.28
            }
            val impulse = sin(REGGAE_SKANK_TWO_PI * i / excitLen) * (if (isNyab) 0.34 else 0.22)
            line[i] = (shaped * 0.82 + impulse) * (0.85 + 0.32 * velNorm)
        }

        val baseFeedback = exp(-6.9078 / (noteDecay * sr / exactPeriod).coerceAtLeast(1.0))
            .coerceIn(0.72, 0.9965)
        val muteRatio = when {
            isMuted -> 0.24
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.44
            isNyab -> 0.80
            else -> 0.62
        }
        val muteSample = (noteDecay * muteRatio * sr).toInt()
        val muteRampSamples = (sr * (if (isMuted) 0.016 else 0.030)).coerceAtLeast(12.0)
        val maxLen = minOf(buf.size - start, (noteDecay * 4.4 * sr).toInt().coerceAtLeast(256))

        // Resonant percussive fret-slap / wood-knock transient (replaces static white hiss)
        val slapFreqHz = when {
            isMuted -> (1450.0 + patch.brightness * 750.0).coerceIn(900.0, sr * 0.36)
            isNyab -> (420.0 + patch.brightness * 280.0).coerceIn(260.0, sr * 0.25)
            else -> (2400.0 + patch.brightness * 1200.0).coerceIn(1200.0, sr * 0.38)
        }
        val slapF = (2.0 * sin(kotlin.math.PI * slapFreqHz / sr)).coerceIn(0.01, 0.90)
        val slapDamp = if (isMuted) 0.38 else if (isNyab) 0.48 else 0.55
        val slapDecay = if (isMuted) 0.013 else if (isNyab) 0.009 else 0.0075
        val slapGain = when {
            isMuted -> 0.52
            isNyab -> 0.16
            else -> 0.15
        }
        var slapLow = 0.0
        var slapBand = 0.0

        var writePos = (excitLen + 1) % bufLen
        var lpState = 0.0
        var apState = 0.0
        val chirpCents = (if (isNyab) 6.5 else if (isMuted) 24.0 else 16.0) * velNorm
        val noiseSrScale = sqrt(sr / 48_000.0)
        // Subtle fret-hand palm/finger touch thump when choking the barre chord on guitar chops
        val hasMuteTouch = !isNyab && !isMuted && (
            patch.articulation == ReggaeSkankArticulation.CHOP ||
                patch.articulation == ReggaeSkankArticulation.TIGHT ||
                patch.articulation == ReggaeSkankArticulation.DOUBLE
            )
        val touchF = (2.0 * sin(kotlin.math.PI * 1180.0 / sr)).coerceIn(0.01, 0.85)
        val touchLenSamples = (sr * 0.020).toInt().coerceAtLeast(16)
        val touchFadeSamples = (sr * 0.004).toInt().coerceAtLeast(4)
        val touchVariation = 0.94 + rng.nextDouble() * 0.12
        var touchLow = 0.0
        var touchBand = 0.0

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val muteFactor = if (i > muteSample) {
                ((i - muteSample).toDouble() / muteRampSamples).coerceIn(0.0, 1.0)
            } else 0.0
            // Sample-rate-invariant physical cutoff drop during mute ramp + dynamic group-delay compensation.
            val muteCutScale = 1.0 - muteFactor * (if (isMuted) 0.68 else 0.45)
            val instCutHz = (refCutHz * muteCutScale).coerceIn(550.0, sr * 0.42)
            val damp = exp(-REGGAE_SKANK_TWO_PI * instCutHz / sr).coerceIn(0.04, 0.90)
            val maxLpBudget = (exactPeriod - apDelay - 3.0).coerceAtLeast(0.1)
            val instLpDelay = lowPassPhaseDelay(damp, hz, sr).coerceAtMost(maxLpBudget)
            val chirpMul = 2.0.pow(-(chirpCents * exp(-t / 0.016)) / 1200.0)
            val instDelay = (exactPeriod * chirpMul - instLpDelay - apDelay).coerceIn(3.0, (bufLen - 3).toDouble())
            val readPos = writePos - instDelay
            var rIdx = readPos.toInt()
            if (readPos < 0.0) rIdx -= 1
            val frac = readPos - rIdx
            // 4-point Cubic Hermite interpolation preserves HF crispness across all high frets & 48/96 kHz
            val im1 = (((rIdx - 1) % bufLen) + bufLen) % bufLen
            val i0 = (im1 + 1) % bufLen
            val i1 = (i0 + 1) % bufLen
            val i2 = (i1 + 1) % bufLen
            val y0 = line[im1]
            val y1 = line[i0]
            val y2 = line[i1]
            val y3 = line[i2]
            val c0 = y1
            val c1 = 0.5 * (y2 - y0)
            val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
            val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
            val delayed = ((c3 * frac + c2) * frac + c1) * frac + c0

            val fb = baseFeedback * (1.0 - muteFactor * (if (isMuted) 0.42 else 0.30))

            lpState += (delayed - lpState) * (1.0 - damp)
            val dispOut = -stiffAp * lpState + apState
            apState = lpState + stiffAp * dispOut
            val next = if (dispOut.isFinite()) dispOut * fb else 0.0
            line[writePos] = next
            writePos = (writePos + 1) % bufLen

            val nWhite = (rng.nextDouble() * 2.0 - 1.0) * noiseSrScale
            slapLow += slapF * slapBand
            val slapHigh = nWhite - slapLow - slapDamp * slapBand
            slapBand += slapF * slapHigh
            if (!slapLow.isFinite() || !slapBand.isFinite()) {
                slapLow = 0.0; slapBand = 0.0
            }
            val slap = slapBand * exp(-t / slapDecay) * slapGain

            var muteTouch = 0.0
            if (hasMuteTouch && i >= muteSample && i < muteSample + touchLenSamples) {
                val relIdx = i - muteSample
                val mt = relIdx.toDouble() / sr
                touchLow += touchF * touchBand
                val touchHigh = nWhite - touchLow - 0.52 * touchBand
                touchBand += touchF * touchHigh
                if (!touchLow.isFinite() || !touchBand.isFinite()) {
                    touchLow = 0.0; touchBand = 0.0
                }
                val tailRem = touchLenSamples - relIdx
                val touchFade = if (tailRem < touchFadeSamples) tailRem.toDouble() / touchFadeSamples else 1.0
                muteTouch = touchBand * exp(-mt / 0.0065) * touchFade * 0.11 * velNorm * touchVariation
            }

            buf[start + i] += ((delayed + slap + muteTouch) * voiceGain * 0.92).toFloat()
        }
    }

    private fun renderShortPeriodString(
        buf: FloatArray,
        start: Int,
        patch: ReggaeSkankPatch,
        hz: Double,
        sr: Int,
        rng: Random,
        velNorm: Double,
        noteDecay: Double,
        voiceGain: Double,
        checkCancelled: () -> Unit
    ) {
        val harmonicCount = ((sr * 0.44 / hz).toInt()).coerceIn(1, 8)
        val cosine = DoubleArray(harmonicCount)
        val sine = DoubleArray(harmonicCount)
        val deltaCosine = DoubleArray(harmonicCount)
        val deltaSine = DoubleArray(harmonicCount)
        val weights = DoubleArray(harmonicCount)
        var weightSum = 0.0
        for (harmonic in 1..harmonicCount) {
            val index = harmonic - 1
            val phase = rng.nextDouble() * REGGAE_SKANK_TWO_PI
            val step = REGGAE_SKANK_TWO_PI * hz * harmonic / sr
            cosine[index] = cos(phase)
            sine[index] = sin(phase)
            deltaCosine[index] = cos(step)
            deltaSine[index] = sin(step)
            weights[index] = 1.0 / harmonic.toDouble().pow(1.18)
            weightSum += weights[index]
        }
        weightSum = weightSum.coerceAtLeast(1e-9)
        val attackFrames = (sr * 0.0011).toInt().coerceAtLeast(1)
        val gateAt = noteDecay * when (patch.articulation) {
            ReggaeSkankArticulation.MUTED -> 0.24
            ReggaeSkankArticulation.TIGHT -> 0.44
            else -> 0.62
        }
        val maxLen = minOf(buf.size - start, (noteDecay * 4.4 * sr).toInt().coerceAtLeast(256))
        val brightness = patch.brightness.coerceIn(0.05f, 1f).toDouble()
        var noiseLow = 0.0
        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            var tonal = 0.0
            for (harmonic in 0 until harmonicCount) {
                val nextCosine = cosine[harmonic] * deltaCosine[harmonic] - sine[harmonic] * deltaSine[harmonic]
                val nextSine = sine[harmonic] * deltaCosine[harmonic] + cosine[harmonic] * deltaSine[harmonic]
                cosine[harmonic] = nextCosine
                sine[harmonic] = nextSine
                val decay = noteDecay * (1.05 / (harmonic + 1).toDouble().pow(0.32))
                tonal += nextSine * weights[harmonic] * exp(-t / decay.coerceAtLeast(0.025))
            }
            val attack = (i.toDouble() / attackFrames).coerceIn(0.0, 1.0)
            val gate = if (t < gateAt) 1.0 else exp(-(t - gateAt) / 0.016)
            val noise = rng.nextDouble() * 2.0 - 1.0
            noiseLow += (noise - noiseLow) * (0.08 + brightness * 0.18)
            val pick = noiseLow * exp(-t / 0.0045) * (0.16 + 0.18 * velNorm)
            buf[start + i] += ((tonal / weightSum + pick) * attack * gate * voiceGain * 0.86).toFloat()
            if (t > gateAt + 0.05 && abs(tonal) < 1e-5 && abs(pick) < 1e-5) break
        }
    }

    private fun lowPassPhaseDelay(coefficient: Double, hz: Double, sampleRate: Int): Double {
        val omega = 2.0 * PI * hz / sampleRate
        val phase = atan2(coefficient * sin(omega), 1.0 - coefficient * cos(omega))
        return phase / omega
    }

    private fun allPassPhaseDelay(coefficient: Double, hz: Double, sampleRate: Int): Double {
        val omega = 2.0 * PI * hz / sampleRate
        val numeratorPhase = atan2(-sin(omega), cos(omega) - coefficient)
        val denominatorPhase = atan2(coefficient * sin(omega), 1.0 - coefficient * cos(omega))
        var phase = numeratorPhase - denominatorPhase
        while (phase > 0.0) phase -= 2.0 * PI
        return (-phase / omega).coerceAtLeast(0.0)
    }
}
