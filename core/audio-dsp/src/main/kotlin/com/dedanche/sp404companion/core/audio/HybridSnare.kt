package com.dedanche.sp404companion.core.audio

import kotlin.math.exp
import kotlin.random.Random

/** Both articulations use the same head tuning. Strike position and wire excitation vary per hit. */
internal fun HybridVoicing.snarePatch(p: HybridDrumPatch, ghost: Boolean, rng: Random): HybridDrumPatch {
    fun spread(amount: Float) = 1f + (rng.nextFloat() * 2f - 1f) * amount

    fun hit(
        tuning: Float, tone: Float, body: Float, stick: Float, wires: Float,
        bend: Float, ring: Float, fm: Float = 0f, ratio: Float = 2.71f
    ) = p.copy(
        baseHz = p.baseHz * tuning,
        bodyMode = HybridBodyMode.MODAL_COMB,
        bodyMix = body * if (ghost) .76f else 1f,
        pitchEnvSemis = bend * spread(.12f) * if (ghost) .53f else 1f,
        pitchEnvMs = if (ghost) 4.2f else 6.1f * spread(.18f),
        modalQ = 8f + 32f * ring,
        combMix = ring * if (ghost) .5f else 1f,
        transientMode = if (fm > 0f) HybridTransientMode.FM_2OP else HybridTransientMode.HP_CLICK,
        attackMix = stick * spread(.10f) * if (ghost) .44f else 1f,
        fmIndex = (if (fm > 0f) fm else p.fmIndex) * if (ghost) .42f else 1f,
        fmRatio = ratio * spread(.045f),
        fmDecayMs = if (ghost) 3.2f else 5.2f * spread(.16f),
        microDelayMs = if (ghost) .83f else .24f * spread(.5f),
        toneHz = tone * spread(.115f) * if (ghost) .79f else 1f,
        filterMode = HybridFilterMode.BP,
        filterQ = (.75f + .48f * ring) * spread(.1f),
        noiseMode = HybridNoiseMode.WHITE,
        noiseMix = wires * spread(.065f) * if (ghost) .82f else 1f,
        grit = p.grit * if (ghost) .48f else .83f
    )

    val voiced = when (this) {
        HybridVoicing.BOOM -> hit(.96f, 3150f, .91f, .66f, .65f, 3.5f, .09f)
        HybridVoicing.GRIME -> hit(1.03f, 4250f, .76f, .71f, .83f, 4.4f, .18f)
        HybridVoicing.DUST -> hit(.90f, 2460f, .84f, .37f, .72f, 2.4f, .07f)
        HybridVoicing.JAZZ -> hit(1.04f, 3680f, .70f, .26f, .89f, 1.8f, .26f)
        HybridVoicing.UKG -> hit(1.29f, 5150f, .66f, .72f, .70f, 5.3f, .19f, 2.8f, 3.42f)
        HybridVoicing.JUNGLE -> hit(1.09f, 4700f, .82f, .60f, .94f, 4.7f, .16f)
        HybridVoicing.DUB -> hit(.84f, 2280f, .87f, .29f, .68f, 2.8f, .32f)
        HybridVoicing.EBM -> hit(.94f, 3920f, .78f, .76f, .85f, 6.8f, .52f, 5.4f, 4.17f)
        HybridVoicing.DETROIT -> hit(1.13f, 5100f, .74f, .60f, .86f, 6f, .22f, 3.3f, 2.03f)
        HybridVoicing.IDM -> hit(1.19f, 4380f, .64f, .68f, .78f, 7f, .37f, 5.8f, 4.73f * spread(.24f))
            .copy(noiseMode = HybridNoiseMode.LFSR)
        HybridVoicing.AMA -> hit(1.24f, 3440f, .83f, .59f, .56f, 3.1f, .22f)
        HybridVoicing.PHONK -> hit(1.06f, 4950f, .81f, .72f, .87f, 4.8f, .11f)
    }
    return voiced.validated()
}

/** A short bright contact followed by a lower, broader buzz. The caller applies the wire decay. */
internal class HybridSnareWires(toneHz: Double, rate: Int, velocity: Double) {
    private val buzz = ResonantSvf((toneHz * .49).coerceIn(650.0, 3600.0), 1.12, rate)
    private val contactStep = exp(-1.0 / (rate * .011))
    private val riseStep = 1.0 - exp(-1.0 / (rate * .00068))
    private val hardness = .42 + .58 * velocity
    private var contact = 1.0
    private var rise = 0.0

    fun process(noise: Double, filtered: Double): Double {
        val lower = buzz.processBandPass(noise)
        rise += (1.0 - rise) * riseStep
        val bright = filtered * (.71 + .54 * contact * hardness)
        contact *= contactStep
        return (bright + .69 * lower) * rise
    }
}
