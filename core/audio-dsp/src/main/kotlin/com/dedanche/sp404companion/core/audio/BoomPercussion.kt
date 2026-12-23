package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

// Each row links a decay time constant to a noise band and the impact/texture balance.
private class Strike(val ms: Int, val hz: Int, val attack: Float, val noise: Float)

private val hands = listOf(
    Strike(30, 950, .15f, .85f), Strike(41, 1260, .28f, .94f),
    Strike(52, 1410, .22f, .87f), Strike(61, 1520, .19f, .98f),
    Strike(57, 1750, .29f, .91f), Strike(68, 1930, .35f, .95f),
    Strike(83, 2240, .25f, .90f), Strike(97, 2660, .30f, .85f)
)
private val sticks = listOf(
    Strike(23, 1640, .34f, .19f), Strike(27, 2040, .58f, .31f),
    Strike(32, 2350, .62f, .43f), Strike(39, 2910, .43f, .49f),
    Strike(24, 3250, .67f, .41f), Strike(32, 3750, .42f, .37f),
    Strike(42, 4180, .56f, .50f), Strike(49, 4860, .60f, .46f)
)
private val shells = listOf(
    Strike(65, 1100, .34f, .12f), Strike(82, 1540, .56f, .17f),
    Strike(98, 1820, .46f, .20f), Strike(117, 2070, .48f, .24f),
    Strike(132, 2370, .54f, .23f), Strike(143, 2660, .41f, .31f),
    Strike(161, 2970, .61f, .38f), Strike(180, 3280, .66f, .49f)
)
private val cymbals = listOf(
    Strike(135, 6200, .34f, .86f), Strike(189, 4800, .53f, .74f),
    Strike(224, 2450, .41f, .64f), Strike(278, 3560, .37f, .79f),
    Strike(327, 4400, .32f, .84f), Strike(382, 5210, .39f, .92f),
    Strike(474, 3100, .30f, .77f), Strike(569, 6950, .33f, .97f)
)

internal fun boomPercussion(p: HybridDrumPatch, slot: Int, pairSeed: Int, beat: Float, rng: Random): HybridDrumPatch? {
    val tom = p.voice == DrumVoice.TOM
    val options = when (p.voice) {
        DrumVoice.CLAP -> hands
        DrumVoice.RIMSHOT -> sticks
        DrumVoice.TOM -> shells
        DrumVoice.CYMBAL -> cymbals
        else -> return null
    }
    val family = if (tom) Random(pairSeed xor 0x544F4D) else rng
    val index = family.nextInt(options.size)
    val strike = options[index]
    val high = tom && slot == 9
    fun vary() = .86f + .28f * rng.nextFloat()
    val base = p.copy(
        decayMs = strike.ms * (.90f + .20f * family.nextFloat()),
        toneHz = strike.hz * vary(), attackMix = strike.attack * vary(),
        filterMode = HybridFilterMode.BP, noiseMode = HybridNoiseMode.WHITE,
        noiseMix = strike.noise, filterQ = .84f + rng.nextFloat() * .52f,
        microDelayMs = .28f, transientMode = HybridTransientMode.HP_CLICK,
        grit = p.grit * .71f
    )
    return when (p.voice) {
        DrumVoice.CLAP -> base.copy(
            decayMs = minOf(base.decayMs * .88f, beat * .17f), noiseDecayRatio = .94f,
            toneHz = base.toneHz * .77f, attackMix = base.attackMix * .58f,
            microDelayMs = .75f + index * .68f, bodyMix = .14f + rng.nextFloat() * .19f,
            filterQ = 1.7f + rng.nextFloat() * .95f
        )
        DrumVoice.RIMSHOT -> base.copy(
            baseHz = (315f + index * 95f) * vary(), bodyMix = .53f,
            decayMs = minOf(base.decayMs * .88f, beat * .075f), noiseDecayRatio = .78f,
            noiseMix = base.noiseMix * 1.55f, filterQ = 1.44f * vary(),
            modalQ = 9f + 3f * index, combMix = .15f + rng.nextFloat() * .37f,
            transientMode = if (index % 3 == 0) HybridTransientMode.FM_2OP else HybridTransientMode.HP_CLICK,
            fmDecayMs = 3.8f, fmIndex = 3.7f, fmRatio = 2.67f * vary()
        )
        DrumVoice.TOM -> base.copy(
            bodyMode = HybridBodyMode.MODAL_COMB, bodyMix = .88f,
            decayMs = minOf(base.decayMs, beat * .26f) * if (high) .74f else 1f,
            toneHz = base.toneHz * if (high) 1.32f else 1f,
            pitchEnvSemis = (2.1f + index * .59f) * vary(), pitchEnvMs = (if (high) 8f else 12f) * vary(),
            modalQ = 9f + 1.6f * index, combMix = .08f + index * .018f
        )
        DrumVoice.CYMBAL -> base.copy(
            baseHz = (1570f + index * 320f) * vary(), bodyMix = .25f,
            toneHz = base.toneHz * .85f,
            decayMs = minOf(base.decayMs, beat * .92f), noiseDecayRatio = 1.10f,
            filterQ = 1.95f * vary(), combMix = if (index in 1..3) .88f else .38f,
            modalQ = if (index in 1..3) 87f else 38f,
            transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 12f * vary()
        )
        else -> null
    }
}
