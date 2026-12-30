package com.dedanche.sp404companion.core.audio

import kotlin.math.exp
import kotlin.random.Random

/** Both articulations use the same head tuning. Strike position and wire excitation vary per hit. */
internal fun HybridVoicing.snarePatch(p: HybridDrumPatch, ghost: Boolean, rng: Random, snareSeed: Int): HybridDrumPatch {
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
        // Same shell for the backbeat and ghost, independent strike variation.
        // Preserve the dry wooden shell and its fast wire release across all eight families.
        HybridVoicing.BOOM -> when (Random(snareSeed xor 0x534E).nextInt(8)) {
            0 -> hit(1.11f, 2860f, .86f, .82f, .78f, 3.5f, .08f)
            1 -> hit(.85f, 3240f, .98f, .51f, .42f, 2.2f, .12f)
            2 -> hit(1.43f, 3760f, .58f, .84f, .96f, 4.6f, .18f)
            3 -> hit(1.08f, 4680f, .73f, .56f, .90f, 3.1f, .14f)
            4 -> hit(.96f, 3440f, .91f, .66f, .68f, 3.5f, .09f)
            5 -> hit(1.25f, 2520f, .79f, .90f, .49f, 2.6f, .22f)
            6 -> hit(.91f, 4120f, .78f, .39f, .96f, 1.7f, .06f)
            else -> hit(1.02f, 2980f, .93f, .73f, .53f, 5.2f, .15f)
        }
        HybridVoicing.GRIME -> hit(.97f, 3550f, .85f, .60f, .74f, 3.8f, .16f)
        HybridVoicing.DUST -> hit(.97f, 2350f, .88f, .33f, .68f, 2.2f, .07f)
        HybridVoicing.JAZZ -> hit(.97f, 3050f, .79f, .22f, .77f, 1.8f, .22f)
        HybridVoicing.UKG -> hit(1.18f, 4670f, .72f, .62f, .70f, 4.7f, .18f, 2.4f, 3.42f)
        HybridVoicing.JUNGLE -> hit(1.04f, 3910f, .90f, .51f, .82f, 4.1f, .18f)
        HybridVoicing.DUB -> hit(.91f, 2170f, .90f, .26f, .65f, 2.7f, .30f)
        HybridVoicing.EBM -> hit(.89f, 3660f, .83f, .68f, .81f, 6.3f, .47f, 4.9f, 4.17f)
        HybridVoicing.DETROIT -> hit(.97f, 4100f, .84f, .49f, .74f, 5.2f, .20f, 2.7f, 2.03f)
        HybridVoicing.IDM -> hit(1.10f, 4040f, .70f, .61f, .74f, 6.6f, .35f, 5.5f, 4.73f * spread(.24f))
            .copy(noiseMode = HybridNoiseMode.LFSR)
        HybridVoicing.AMA -> hit(1.27f, 3720f, .84f, .52f, .61f, 3.0f, .19f)
        HybridVoicing.PHONK -> hit(1.07f, 4750f, .84f, .62f, .86f, 4.3f, .11f)
        // These two kits already draw the head and ghost around their target pitches.
        HybridVoicing.HOODTRAP -> hit(1f, 5270f, .79f, .67f, .79f, 4.1f, .10f)
        HybridVoicing.DRILL -> hit(1f, 7240f, .71f, .71f, .88f, 5.1f, .13f, 2.9f, 3.65f)
        HybridVoicing.SOUL -> hit(1.09f, 3370f, .86f, .37f, .64f, 2.5f, .16f)
        HybridVoicing.BIG -> hit(1.03f, 4190f, .90f, .67f, .89f, 4.7f, .30f, 2.6f, 2.36f)
        HybridVoicing.BAILE -> hit(1.05f, 4950f, .76f, .68f, .84f, 4.4f, .14f)
        HybridVoicing.SHATTA -> hit(1.08f, 5400f, .72f, .70f, .80f, 4.2f, .12f)
        HybridVoicing.RAGE -> hit(1.12f, 6400f, .68f, .76f, .92f, 5.6f, .24f, 3.2f, 3.88f)
    }
    if (this != HybridVoicing.BOOM) return voiced.validated()
    val touch = Random(snareSeed xor 0x57495245)
    val strike = when (touch.nextInt(4)) {
        0 -> voiced.copy(attackMix = voiced.attackMix * .76f, toneHz = voiced.toneHz * .81f)
        1 -> voiced.copy(noiseDecayRatio = voiced.noiseDecayRatio * .76f, filterQ = 1.22f)
        2 -> voiced.copy(toneHz = voiced.toneHz * 1.31f, noiseMix = voiced.noiseMix * 1.13f)
        else -> voiced.copy(attackMix = voiced.attackMix * 1.14f, noiseMix = voiced.noiseMix * .75f)
    }
    return strike.copy(baseHz = strike.baseHz * (.95f + touch.nextFloat() * .10f)).validated()
}

/** A short bright contact followed by a lower, broader buzz. The caller applies the wire decay. */
internal class HybridSnareWires(toneHz: Double, rate: Int, velocity: Double, tension: Double = .5) {
    // Higher tension lifts the wire resonance but shortens its contact with the bottom head.
    private val offset = tension - .5
    private val buzz = ResonantSvf((toneHz * (.49 + .19 * offset)).coerceIn(650.0, 3600.0), 1.12 + .38 * offset, rate)
    private val contactStep = exp(-1.0 / (rate * (.011 - .007 * offset)))
    private val riseStep = 1.0 - exp(-1.0 / (rate * .00068))
    private val hardness = .42 + .58 * velocity
    private val follow = 1.0 - exp(-1.0 / (rate * .0014))
    private var headPressure = 0.0
    private var contact = 1.0
    private var rise = 0.0

    fun process(noise: Double, filtered: Double, bodySignal: Double = 0.0): Double {
        val lower = buzz.processBandPass(noise)
        rise += (1.0 - rise) * riseStep
        val bright = filtered * (.71 + .54 * contact * hardness)
        contact *= contactStep
        headPressure += follow * (kotlin.math.abs(bodySignal).coerceAtMost(1.0) - headPressure)
        val headMod = 1.0 + .22 * headPressure
        return (bright + .69 * lower) * rise * headMod
    }
}
