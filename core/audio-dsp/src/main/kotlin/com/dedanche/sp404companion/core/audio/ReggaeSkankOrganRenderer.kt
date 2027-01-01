package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal object ReggaeSkankOrganRenderer {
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
        val attackSec = 0.0016
        val maxLen = minOf(buf.size - start, (noteDecay * 4.8 * sr).toInt().coerceAtLeast(256))
        val noiseSrScale = sqrt(sr / 48_000.0)

        // Preserve the original per-voice random stream position from the shared tonal renderer.
        rng.nextDouble()

        // Hammond B3: 9 drawbars (16', 5 1/3', 8', 4', 2 2/3', 2', 1 3/5', 1 1/3', 1') with genuine foldback & fast rotation
        val drawbarMults = doubleArrayOf(0.5, 1.5, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0)
        val drawbarFreqs = DoubleArray(drawbarMults.size) { d ->
            var fh = hz * drawbarMults[d]
            while (fh > 5870.0) fh *= 0.5
            fh
        }
        val sub16 = if (hz * 0.5 >= 58.0) 1.0 else 0.0
        val drawbarWeights = when (patch.articulation) {
            ReggaeSkankArticulation.BRIGHT -> doubleArrayOf(
                sub16 * 0.34, 0.42, 0.90, 0.82, 0.62 * bright, 0.48 * bright, 0.28 * bright, 0.18 * bright, 0.14 * bright
            )
            ReggaeSkankArticulation.SOFT, ReggaeSkankArticulation.MUTED -> doubleArrayOf(
                sub16 * 0.38, 0.24, 0.88, 0.58, 0.22 * bright, 0.12 * bright, 0.06 * bright, 0.0, 0.0
            )
            ReggaeSkankArticulation.WIDE -> doubleArrayOf(
                sub16 * 0.42, 0.40, 0.92, 0.78, 0.52 * bright, 0.36 * bright, 0.22 * bright, 0.16 * bright, 0.12 * bright
            )
            else -> doubleArrayOf(
                sub16 * 0.36, 0.44 * (0.65 + 0.35 * bright), 0.90, 0.78, 0.34 * bright, 0.24 * bright, 0.12 * bright, 0.08 * bright, 0.06 * bright
            )
        }
        val contactDelaysSec = DoubleArray(drawbarMults.size) { (0.00018 + rng.nextDouble() * 0.00145) }
        val dCos = DoubleArray(drawbarMults.size)
        val dSin = DoubleArray(drawbarMults.size)
        val dDCos = DoubleArray(drawbarMults.size)
        val dDSin = DoubleArray(drawbarMults.size)
        for (d in drawbarMults.indices) {
            val init = rng.nextDouble() * REGGAE_SKANK_TWO_PI
            val w = REGGAE_SKANK_TWO_PI * drawbarFreqs[d] * dt
            dCos[d] = cos(init); dSin[d] = sin(init)
            dDCos[d] = cos(w); dDSin[d] = sin(w)
        }
        val use3rdPerc = patch.articulation == ReggaeSkankArticulation.BRIGHT ||
            patch.articulation == ReggaeSkankArticulation.CHOP ||
            patch.articulation == ReggaeSkankArticulation.WIDE
        var percHz = hz * (if (use3rdPerc) 3.0 else 2.0)
        while (percHz > 5870.0) percHz *= 0.5
        val percInit = rng.nextDouble() * REGGAE_SKANK_TWO_PI
        val percW = REGGAE_SKANK_TWO_PI * percHz * dt
        var percC = cos(percInit); var percS = sin(percInit)
        val percDC = cos(percW); val percDS = sin(percW)
        val leakW = REGGAE_SKANK_TWO_PI * (drawbarFreqs[2] * 1.498) * dt
        val leakInit = rng.nextDouble() * REGGAE_SKANK_TWO_PI
        var leakC = cos(leakInit); var leakS = sin(leakInit)
        val leakDC = cos(leakW); val leakDS = sin(leakW)

        val gateAt = noteDecay * (when {
            isMuted -> 0.38
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.54
            else -> 0.74
        } * (0.95 + rng.nextDouble() * 0.10))
        val gateTau = if (isMuted) 0.011 else 0.014

        // Bandpassed mechanical transients: B3 key-click (~1.9 kHz)
        val mechFreqHz = 1920.0.coerceIn(220.0, sr * 0.36)
        val mechF = (2.0 * sin(PI * mechFreqHz / sr)).coerceIn(0.01, 0.90)
        val mechDamp = 0.46
        val mechDecay = 0.0055
        val mechGain = 0.19
        var mechLow = 0.0
        var mechBand = 0.0

        val relFreqHz = 2200.0.coerceIn(140.0, sr * 0.32)
        val relF = (2.0 * sin(PI * relFreqHz / sr)).coerceIn(0.01, 0.85)
        var relLow = 0.0
        var relBand = 0.0

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) {
                checkCancelled()
                if (i > 0) {
                    // Periodic unit-circle renormalization keeps recursive phasors drift-free over long tails.
                    for (d in dCos.indices) {
                        val inv = 1.0 / sqrt(dCos[d] * dCos[d] + dSin[d] * dSin[d]).coerceAtLeast(1e-12)
                        dCos[d] *= inv; dSin[d] *= inv
                    }
                    val pInv = 1.0 / sqrt(percC * percC + percS * percS).coerceAtLeast(1e-12)
                    percC *= pInv; percS *= pInv
                    val lInv = 1.0 / sqrt(leakC * leakC + leakS * leakS).coerceAtLeast(1e-12)
                    leakC *= lInv; leakS *= lInv
                }
            }
            val t = i * dt
            val atk = if (t < attackSec) t / attackSec else 1.0
            val gate = if (t < gateAt) 1.0 else exp(-(t - gateAt) / gateTau)
            val bodyDecay = gate * exp(-t / (noteDecay * 1.15))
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
                relClick = relBand * exp(-rt / 0.004) * relFade * (0.09 * velNorm)
            }

            var drawbars = 0.0
            for (d in drawbarFreqs.indices) {
                val w = drawbarWeights[d]
                if (w <= 0.0 || drawbarFreqs[d] >= nyquist) continue
                val nc = dCos[d] * dDCos[d] - dSin[d] * dDSin[d]
                val ns = dSin[d] * dDCos[d] + dCos[d] * dDSin[d]
                dCos[d] = nc; dSin[d] = ns
                val cEnv = ((t - contactDelaysSec[d]) / 0.00055).coerceIn(0.0, 1.0)
                drawbars += ns * w * cEnv
            }
            val pnc = percC * percDC - percS * percDS
            val pns = percS * percDC + percC * percDS
            percC = pnc; percS = pns
            val perc = if (percHz < nyquist) {
                exp(-t / 0.034) * pns * (0.34 + 0.24 * bright)
            } else 0.0
            val leakFreq = drawbarFreqs[2] * 1.498
            val leak = if (leakFreq < nyquist) {
                val lnc = leakC * leakDC - leakS * leakDS
                val lns = leakS * leakDC + leakC * leakDS
                leakC = lnc; leakS = lns
                lns * 0.035
            } else 0.0
            val sample = drawbars * 0.36 + perc + leak

            buf[start + i] += (((sample + mechHit) * amp + relClick) * voiceGain).toFloat()
        }
    }
}
