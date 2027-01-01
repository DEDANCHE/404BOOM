package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal object ReggaeSkankPianoRenderer {
    fun render(
        buf: FloatArray,
        start: Int,
        patch: ReggaeSkankPatch,
        hz: Double,
        sr: Int,
        dt: Double,
        rng: Random,
        velNorm: Double,
        noteDecay: Double,
        voiceGain: Double,
        nyquist: Double,
        checkCancelled: () -> Unit
    ) {
        val isMuted = patch.articulation == ReggaeSkankArticulation.MUTED
        val bright = patch.brightness.toDouble()
        val attackSec = 0.0012
        val maxLen = minOf(buf.size - start, (noteDecay * 4.8 * sr).toInt().coerceAtLeast(256))
        val noiseSrScale = sqrt(sr / 48_000.0)

        // Unison string detuning driven by patch.detuneCents (authentic Kingston upright chorus)
        val unisonSemi = (patch.detuneCents.coerceIn(0.5f, 28f) / 1200.0)
        val unisonMuls = doubleArrayOf(1.0, 2.0.pow(unisonSemi * 0.52), 2.0.pow(-unisonSemi * 0.48))

        // Upright Piano: up to 14 inharmonic partials × 3 unison strings using fast phasor rotation (zero sin() in loop)
        val pianoB = (0.00032 * (hz / 261.63).pow(0.85)).coerceIn(0.00020, 0.0020)
        val pianoMaxPartials = 14
        val velBright = (bright * (0.68 + 0.42 * velNorm)).coerceIn(0.08, 1.15)
        var activePartials = 0
        for (k in 0 until pianoMaxPartials) {
            val fh = hz * (k + 1) * sqrt(1.0 + pianoB * (k + 1) * (k + 1))
            if (fh >= nyquist) break
            activePartials++
        }
        val pianoOscCount = activePartials * 3
        val pCos = DoubleArray(pianoOscCount)
        val pSin = DoubleArray(pianoOscCount)
        val pDCos = DoubleArray(pianoOscCount)
        val pDSin = DoubleArray(pianoOscCount)
        val pianoBaseW = DoubleArray(activePartials)
        val pianoDampStep = DoubleArray(activePartials)
        val pianoEnv = DoubleArray(activePartials) { 1.0 }
        for (k in 0 until activePartials) {
            val h = (k + 1).toDouble()
            val stretch = sqrt(1.0 + pianoB * h * h)
            val fhBase = hz * h * stretch
            val felt = (1.0 / h.pow(1.05 - 0.22 * velBright.coerceAtMost(1.0))) * velBright.coerceAtMost(1.0).pow(k * 0.14)
            pianoBaseW[k] = (if (k == 1 || k == 2) felt * 1.12 else felt) * (1.0 / 3.0)
            pianoDampStep[k] = exp(-dt * k * (1.85 - 0.85 * bright) / noteDecay.coerceAtLeast(0.045))
            // Independent natural partial phase dispersion (no artificial phase-aligned spike)
            val basePhi = rng.nextDouble() * REGGAE_SKANK_TWO_PI
            for (u in 0 until 3) {
                val idx = k * 3 + u
                val w = REGGAE_SKANK_TWO_PI * fhBase * unisonMuls[u] * dt
                val initPhi = basePhi + (if (u == 0) 0.0 else (rng.nextDouble() - 0.5) * 0.8)
                pCos[idx] = cos(initPhi)
                pSin[idx] = sin(initPhi)
                pDCos[idx] = cos(w)
                pDSin[idx] = sin(w)
            }
        }
        val hammerHz = hz * 5.2
        val hasHammerPing = hammerHz < nyquist
        val hamW = REGGAE_SKANK_TWO_PI * hammerHz * dt
        val hamInit = rng.nextDouble() * REGGAE_SKANK_TWO_PI
        var hamC = cos(hamInit)
        var hamS = sin(hamInit)
        val hamDC = cos(hamW)
        val hamDS = sin(hamW)

        // Preserve the original per-voice random stream position from the shared tonal renderer.
        repeat(20) { rng.nextDouble() }

        val gateAt = noteDecay * (when {
            isMuted -> 0.38
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.54
            else -> 0.84
        } * (0.95 + rng.nextDouble() * 0.10))
        val gateTau = if (isMuted) 0.011 else 0.024

        // Bandpassed mechanical transients: upright felt-hammer knock (~620 Hz)
        val mechFreqHz = (if (isMuted) 1100.0 else 620.0).coerceIn(220.0, sr * 0.36)
        val mechF = (2.0 * sin(PI * mechFreqHz / sr)).coerceIn(0.01, 0.90)
        val mechDamp = 0.60
        val mechDecay = if (isMuted) 0.013 else 0.009
        val mechGain = if (isMuted) 0.28 else 0.14
        var mechLow = 0.0
        var mechBand = 0.0

        val relFreqHz = 310.0.coerceIn(140.0, sr * 0.32)
        val relF = (2.0 * sin(PI * relFreqHz / sr)).coerceIn(0.01, 0.85)
        var relLow = 0.0
        var relBand = 0.0

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) {
                checkCancelled()
                if (i > 0) {
                    // Periodic unit-circle renormalization keeps recursive phasors drift-free over long tails.
                    for (idx in pCos.indices) {
                        val inv = 1.0 / sqrt(pCos[idx] * pCos[idx] + pSin[idx] * pSin[idx]).coerceAtLeast(1e-12)
                        pCos[idx] *= inv; pSin[idx] *= inv
                    }
                }
            }
            val t = i * dt
            val atk = if (t < attackSec) t / attackSec else 1.0
            val gate = if (t < gateAt) 1.0 else exp(-(t - gateAt) / gateTau)
            val prompt = 0.42 * exp(-t / 0.042)
            val aftersound = 0.58 * exp(-t / noteDecay)
            val bodyDecay = gate * (prompt + aftersound)
            if (t > attackSec && bodyDecay < 1e-4 && t >= gateAt + 0.032) break
            val amp = atk * bodyDecay

            val nWhite = (rng.nextDouble() * 2.0 - 1.0) * noiseSrScale
            mechLow += mechF * mechBand
            val mechHigh = nWhite - mechLow - mechDamp * mechBand
            mechBand += mechF * mechHigh
            if (!mechLow.isFinite() || !mechBand.isFinite()) {
                mechLow = 0.0; mechBand = 0.0
            }
            val mechHit = mechBand * exp(-t / mechDecay) * mechGain

            var relClick = 0.0
            if (t >= gateAt && t < gateAt + 0.032) {
                val rt = t - gateAt
                relLow += relF * relBand
                val relHigh = nWhite - relLow - 0.52 * relBand
                relBand += relF * relHigh
                if (!relLow.isFinite() || !relBand.isFinite()) {
                    relLow = 0.0; relBand = 0.0
                }
                val relFade = ((0.032 - rt) / 0.005).coerceIn(0.0, 1.0)
                relClick = relBand * exp(-rt / 0.011) * relFade * (0.11 * velNorm)
            }

            var sum = 0.0
            for (k in 0 until activePartials) {
                val baseIdx = k * 3
                var triad = 0.0
                for (u in 0 until 3) {
                    val idx = baseIdx + u
                    val nc = pCos[idx] * pDCos[idx] - pSin[idx] * pDSin[idx]
                    val ns = pSin[idx] * pDCos[idx] + pCos[idx] * pDSin[idx]
                    pCos[idx] = nc; pSin[idx] = ns
                    triad += ns
                }
                sum += triad * pianoBaseW[k] * pianoEnv[k]
                pianoEnv[k] *= pianoDampStep[k]
            }
            val hammerPing = if (hasHammerPing) {
                val hnc = hamC * hamDC - hamS * hamDS
                val hns = hamS * hamDC + hamC * hamDS
                hamC = hnc; hamS = hns
                exp(-t / 0.011) * hns * (0.18 + 0.22 * velNorm * bright)
            } else 0.0
            val sample = sum * 0.56 + hammerPing

            buf[start + i] += (((sample + mechHit) * amp + relClick) * voiceGain).toFloat()
        }
    }
}
