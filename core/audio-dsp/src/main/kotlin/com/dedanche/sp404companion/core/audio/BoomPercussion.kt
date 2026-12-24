package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

// Each row links a decay time constant to a noise band and the impact/texture balance.
private class Strike(val ms: Int, val hz: Int, val attack: Float, val noise: Float)

// Pass-2 calibrated to C:\Users\andre\Desktop\BOOMBAP (1,114 clean one-shot WAVs).
private val hands = listOf(
    Strike(19, 1080, .15f, .85f), Strike(23, 1340, .28f, .94f),
    Strike(27, 1520, .22f, .87f), Strike(31, 1680, .19f, .98f),
    Strike(33, 1890, .29f, .91f), Strike(37, 2120, .35f, .95f),
    Strike(41, 2460, .25f, .90f), Strike(46, 2860, .30f, .85f)
)
private val sticks = listOf(
    Strike(16, 1680, .34f, .19f), Strike(18, 2080, .58f, .31f),
    Strike(20, 2420, .62f, .43f), Strike(22, 2980, .43f, .49f),
    Strike(24, 3360, .67f, .41f), Strike(26, 3840, .42f, .37f),
    Strike(29, 4280, .56f, .50f), Strike(34, 4920, .60f, .46f)
)
private val shells = listOf(
    Strike(44, 850, .34f, .12f), Strike(54, 1080, .56f, .17f),
    Strike(64, 1280, .46f, .20f), Strike(74, 1480, .48f, .24f),
    Strike(84, 1680, .54f, .23f), Strike(94, 1860, .41f, .31f),
    Strike(104, 2060, .61f, .38f), Strike(116, 2250, .66f, .49f)
)
private val cymbals = listOf(
    Strike(92, 6200, .34f, .86f), Strike(112, 4800, .53f, .74f),
    Strike(128, 3200, .41f, .64f), Strike(146, 3960, .37f, .79f),
    Strike(164, 4680, .32f, .84f), Strike(186, 5420, .39f, .92f),
    Strike(212, 4100, .30f, .77f), Strike(245, 7100, .33f, .97f)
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
            decayMs = minOf(base.decayMs * .95f, beat * .17f), noiseDecayRatio = .94f,
            toneHz = base.toneHz * .95f, attackMix = base.attackMix * .58f,
            microDelayMs = .75f + index * .68f, bodyMix = .14f + rng.nextFloat() * .19f,
            filterQ = 1.7f + rng.nextFloat() * .95f
        )
        DrumVoice.RIMSHOT -> base.copy(
            baseHz = (360f + index * 110f) * vary(), bodyMix = .53f,
            decayMs = minOf(base.decayMs * .92f, beat * .075f), noiseDecayRatio = .78f,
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
            toneHz = base.toneHz * 1.05f,
            decayMs = minOf(base.decayMs, beat * .92f), noiseDecayRatio = 1.10f,
            filterQ = 1.95f * vary(), combMix = if (index in 1..3) .88f else .38f,
            modalQ = if (index in 1..3) 87f else 38f,
            transientMode = HybridTransientMode.FM_2OP, fmDecayMs = 12f * vary()
        )
        else -> null
    }
}
