package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Noise-band centres in Hz, independent of the pitch of the struck plate. */
private class MetalProfile(
    val hat: Int, val ride: Int, val attack: Float, val resonance: Float,
    val noise: HybridNoiseMode = HybridNoiseMode.WHITE
)

private val HybridVoicing.metals: MetalProfile
    get() = when (this) {
        HybridVoicing.BOOM -> error("Boom Bap uses its own plate families")
        HybridVoicing.GRIME -> MetalProfile(7000, 4650, .31f, 1.15f, HybridNoiseMode.LFSR)
        HybridVoicing.DUST -> MetalProfile(4330, 3750, .17f, .92f, HybridNoiseMode.PINK)
        HybridVoicing.JAZZ -> MetalProfile(5920, 4850, .15f, 1.08f)
        HybridVoicing.UKG -> MetalProfile(7810, 5800, .35f, 1.44f)
        HybridVoicing.JUNGLE -> MetalProfile(6820, 5180, .31f, 1.18f, HybridNoiseMode.LFSR)
        HybridVoicing.DUB -> MetalProfile(4170, 3290, .14f, 1.32f)
        HybridVoicing.EBM -> MetalProfile(7510, 5440, .46f, 1.6f, HybridNoiseMode.LFSR)
        HybridVoicing.DETROIT -> MetalProfile(8270, 6960, .39f, 1.35f)
        HybridVoicing.IDM -> MetalProfile(6860, 5390, .44f, 1.55f, HybridNoiseMode.LFSR)
        HybridVoicing.AMA -> MetalProfile(5170, 4190, .22f, .98f)
        HybridVoicing.PHONK -> MetalProfile(7010, 5500, .34f, 1.14f)
        HybridVoicing.HOODTRAP -> MetalProfile(7720, 6910, .39f, 1.24f)
        HybridVoicing.DRILL -> MetalProfile(8130, 7040, .41f, 1.37f)
        HybridVoicing.SOUL -> MetalProfile(5610, 4450, .16f, .88f, HybridNoiseMode.PINK)
        HybridVoicing.BIG -> MetalProfile(7490, 5140, .38f, 1.31f)
        HybridVoicing.BAILE -> MetalProfile(7380, 5620, .36f, 1.22f)
        HybridVoicing.SHATTA -> MetalProfile(7850, 6100, .34f, 1.16f)
        HybridVoicing.RAGE -> MetalProfile(8420, 6900, .44f, 1.48f, HybridNoiseMode.LFSR)
    }

internal fun HybridVoicing.metalPatch(p: HybridDrumPatch, slot: Int, pairSeed: Int, rng: Random): HybridDrumPatch {
    val spec = metals
    val ride = p.voice == DrumVoice.CYMBAL
    val open = p.voice == DrumVoice.OPEN_HAT
    val pedal = slot == 5
    // Keep one plate pitch across closed, pedal and open strokes, even on a partial roll.
    val plate = Random((if (ride) p.seed else pairSeed) xor 0x484154)
    val size = .84f + plate.nextFloat() * .32f
    val band = when {
        ride -> spec.ride.toFloat()
        pedal -> spec.hat * .73f
        open -> spec.hat * .93f
        else -> spec.hat.toFloat()
    }
    val soft = this == HybridVoicing.JAZZ || this == HybridVoicing.DUB || this == HybridVoicing.DUST || this == HybridVoicing.SOUL
    val force = when {
        pedal -> .56f
        ride -> .63f
        open -> .82f
        else -> 1f
    }
    return p.copy(
        baseHz = (if (ride) 3350f else 4750f) * size,
        toneHz = band * size * (.94f + rng.nextFloat() * .12f),
        bodyMode = HybridBodyMode.MODAL_COMB,
        bodyMix = if (pedal) .28f else .19f,
        transientMode = if (soft || pedal) HybridTransientMode.HP_CLICK else HybridTransientMode.FM_2OP,
        attackMix = spec.attack * force * (.87f + rng.nextFloat() * .26f),
        fmRatio = if (this == HybridVoicing.DETROIT) 4.62f else p.fmRatio,
        fmIndex = if (this == HybridVoicing.IDM) 6.4f else p.fmIndex * .69f,
        fmDecayMs = minOf(p.fmDecayMs, if (ride) 13f else 6f),
        filterMode = HybridFilterMode.BP, filterQ = spec.resonance * (.9f + rng.nextFloat() * .2f),
        // Keep the stepped texture on short strokes and let the longer wash span the full band.
        noiseMode = when {
            ride && (this == HybridVoicing.GRIME || this == HybridVoicing.JUNGLE) -> HybridNoiseMode.WHITE
            open && this == HybridVoicing.JUNGLE -> HybridNoiseMode.WHITE
            else -> spec.noise
        },
        noiseMix = if (pedal) .72f else .9f,
        grit = if (soft) p.grit * .48f else p.grit,
        microDelayMs = p.microDelayMs * .48f
    ).validated()
}
