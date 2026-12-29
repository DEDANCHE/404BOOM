package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/** Per-voice state at the oversampled rate. No allocations or random calls per tick. */
internal class HybridColor(
    style: HybridVoicing, sampleRate: Int, grit: Double, seed: Int
) {
    private val subAlpha = 1.0 - exp(-2.0 * PI * 120.0 / sampleRate)
    private val airAlpha = 1.0 - exp(-2.0 * PI * 3400.0 / sampleRate)
    private var low = 0.0
    private var lowMid = 0.0
    private val wet = (grit * .92).coerceIn(0.0, .86)
    private val bias = style.bias
    private val center = FastDspMath.fastTanh(bias)
    private val midDrive = 1.0 + grit * style.drive
    private val airDrive = 1.0 + grit * when (style) {
        HybridVoicing.EBM, HybridVoicing.GRIME -> 1.45
        HybridVoicing.HOODTRAP, HybridVoicing.DRILL -> 1.25
        HybridVoicing.DUST, HybridVoicing.JAZZ, HybridVoicing.DUB, HybridVoicing.SOUL -> .38
        else -> .85
    }
    // Sub-protected SP-1200 / MPC60 12-bit companded quantization on upper band (mid + air only).
    private val quantizeSp = (style == HybridVoicing.GRIME || style == HybridVoicing.BOOM ||
        style == HybridVoicing.DUST || style == HybridVoicing.JUNGLE) && grit > 0.15
    private val quantMix = if (quantizeSp) ((grit - 0.15) / 0.55).coerceIn(0.0, 0.72) else 0.0
    private val quantLevels = if (quantizeSp) (2048.0 - grit * 1408.0).coerceIn(384.0, 2048.0) else 2048.0
    private val flutter = style == HybridVoicing.DUST
    private val clocked = style == HybridVoicing.IDM
    private val steps = (sampleRate * if (flutter) .054 else .011).roundToInt().coerceAtLeast(1)
    private val cell = if (flutter || clocked) {
        val random = Random(seed xor 0x49444D)
        DoubleArray(32) {
            when {
                flutter -> 1.0 + (random.nextDouble() - .5) * .013
                it > 1 && random.nextDouble() < .28 -> .16
                else -> 1.0
            }
        }
    } else null
    private val slew = 1.0 - exp(-1.0 / (sampleRate * if (flutter) .026 else .00065))
    private var index = 0
    private var left = steps
    private var modulation = 1.0
    val pitchScale get() = if (flutter) modulation else 1.0

    fun process(input: Double): Double {
        if (cell != null) {
            left--
            if (left <= 0) {
                index = (index + 1) % cell.size
                left = steps
            }
            modulation += slew * (cell[index] - modulation)
        }
        low += subAlpha * (input - low)
        lowMid += airAlpha * (input - lowMid)
        val mid = lowMid - low
        val air = input - lowMid
        // Subtract the bias at silence. The downstream DC blocker removes residual asymmetry.
        val body = FastDspMath.fastTanh(mid * midDrive + bias) - center
        val top = FastDspMath.fastTanh(air * airDrive)
        var upper = (mid + air) * (1.0 - wet) + (body + top) * wet
        if (quantMix > 0.001) {
            val uSign = if (upper < 0.0) -1.0 else 1.0
            // Normalize over 1.5 peak headroom so hot transients never flat-clip at 1.0.
            val uNorm = (kotlin.math.abs(upper) * (1.0 / 1.5)).coerceAtMost(1.0)
            // Fast algebraic µ-law-like compander (zero ln/exp per sample, exact 0->0 & 1->1).
            val comp = uNorm / (0.18 + uNorm) * 1.18
            val qComp = kotlin.math.floor(comp * quantLevels + 0.5) / quantLevels
            val decomp = uSign * 1.5 * (0.18 * qComp / (1.18 - qComp).coerceAtLeast(1e-4))
            upper = upper * (1.0 - quantMix) + decomp * quantMix
        }
        return low + upper * (if (clocked) modulation else 1.0)
    }
}
