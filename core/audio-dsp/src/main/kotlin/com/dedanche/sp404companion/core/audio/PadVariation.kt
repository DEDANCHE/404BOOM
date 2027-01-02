package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * Correlated gestures, drawn from the individual patch seed. No extra draws from
 * the kit RNG, including on partial rolls. All results live in ordinary controls.
 */
internal class PadVariation private constructor(
    val force: Float, val length: Float, val brightness: Float, val texture: Float
) {
    companion object {
        private val gestures = arrayOf(
            PadVariation(.80f, -.85f, .35f, -.55f),  // tight, hard contact
            PadVariation(-.65f, -.55f, -.75f, -.40f), // muted
            PadVariation(.45f, .45f, -.65f, -.70f),  // round, body forward
            PadVariation(.60f, -.35f, .85f, .55f),   // edge
            PadVariation(-.55f, .65f, .35f, .70f),   // light, open
            PadVariation(.15f, -.70f, -.30f, .85f),  // dry, coarse
            PadVariation(-.25f, .80f, -.20f, -.60f), // resonant
            PadVariation(.75f, .20f, .60f, -.30f),   // bright, defined
            PadVariation(.72f, -.61f, -.52f, -.78f), // firm wooden contact
            PadVariation(-.78f, -.76f, .22f, .48f), // short ghost
            PadVariation(.36f, .58f, .72f, -.18f), // ringing bell
            PadVariation(-.34f, .36f, -.46f, .78f), // loose wires
            PadVariation(.95f, -.54f, .66f, -.25f), // close stick
            PadVariation(-.44f, .76f, -.80f, -.32f), // soft mallet
            PadVariation(.12f, -.94f, .53f, .25f), // pedal
            PadVariation(.48f, .72f, .31f, .62f), // open wash
            PadVariation(-.66f, .14f, .61f, .93f), // brush
            PadVariation(.82f, -.13f, -.27f, .36f), // shoulder
            PadVariation(.14f, .94f, -.43f, -.92f), // open skin
            PadVariation(-.24f, -.82f, -.59f, .43f), // palm damping
            PadVariation(.54f, -.75f, .93f, .08f), // rim tip
            PadVariation(.26f, .11f, -.85f, .31f), // felt
            PadVariation(-.71f, .53f, .08f, -.80f), // light centre
            PadVariation(.02f, .28f, .82f, -.53f) // glancing tip
        )

        fun from(seed: Int, slot: Int, factory: Boolean = false, voice: DrumVoice? = null, rhythmModel: VaRhythmModel? = null): PadVariation {
            val rng = Random(seed xor (slot * 0x45d9f3b) xor 0x504144)
            // A second candidate gives each generated voice a more suitable
            // contact while keeping factory rolls on their original stream.
            val first = gestures[rng.nextInt(if (factory) 8 else gestures.size)]
            val g = if (factory || voice == null) first else {
                val second = gestures[rng.nextInt(gestures.size)]
                fun suitability(v: PadVariation): Float = when (voice) {
                    DrumVoice.KICK -> v.force - .5f * v.length - .3f * v.texture
                    DrumVoice.SNARE -> v.force - .55f * v.length
                    DrumVoice.TOM -> v.force - .35f * v.texture
                    DrumVoice.CLOSED_HAT -> -v.length + .25f * v.brightness
                    DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> v.length + .25f * v.brightness
                    DrumVoice.CLAP -> v.texture - .35f * v.length
                    DrumVoice.RIMSHOT -> v.force + .35f * v.brightness - .5f * v.length
                    DrumVoice.SHAKER -> v.texture + .25f * v.brightness
                    DrumVoice.COWBELL -> v.brightness - .25f * v.texture
                    DrumVoice.PERC -> .35f * v.force + .25f * v.texture
                }
                if (rng.nextFloat() < .55f && suitability(second) > suitability(first)) second else first
            }
            fun vary(x: Float) = (x + .36f * (rng.nextFloat() - .5f)).coerceIn(-1f, 1f)
            val force = vary(g.force)
            val length = vary(g.length)
            val brightness = vary(g.brightness)
            val texture = vary(g.texture)
            if (factory) return PadVariation(force, length, brightness, texture)
            // Bias paired voices in opposite directions without drawing more random numbers.
            return when (voice) {
                DrumVoice.KICK -> PadVariation(
                    force,
                    if (rhythmModel == VaRhythmModel.TR808 && slot == 2) .84f * length + .16f
                    else .84f * length + (if (slot == 0) .16f else -.16f),
                    brightness,
                    texture
                )
                // MPC reference E10: hats 47%, claps 19%, toms 19%, cymbals 12%.
                // Retain a common metallic color range while separating attack and sustain.
                DrumVoice.CLOSED_HAT -> PadVariation(.84f * force + .16f, .74f * length - .26f,
                    .78f * brightness + .12f * texture + .10f, texture)
                DrumVoice.OPEN_HAT -> PadVariation(.9f * force - .1f, .8f * length + .2f,
                    .78f * brightness + .12f * texture + .10f, texture)
                DrumVoice.TOM -> PadVariation(force, .88f * length - .12f * force,
                    .75f * brightness + .15f * texture - .1f, .86f * texture - .14f)
                DrumVoice.SNARE -> PadVariation(force, .84f * length - .16f * force,
                    .87f * brightness + .13f * texture, .88f * texture - .12f * force)
                DrumVoice.RIMSHOT -> PadVariation(force, .8f * length - .2f, brightness, texture)
                DrumVoice.SHAKER -> PadVariation(.9f * force - .1f, length,
                    .82f * brightness + .18f * texture, texture)
                DrumVoice.CLAP -> PadVariation(.88f * force + .12f, .85f * length - .15f,
                    .9f * brightness - .1f, texture)
                DrumVoice.CYMBAL -> PadVariation(.90f * force - .10f, length,
                    .8f * brightness + .2f * force, .84f * texture + .16f * brightness)
                else -> PadVariation(force, length, brightness, texture)
            }
        }
    }
}

// Vary the strike, never the common oscillator tuning, pitch scale or choke assignment.
internal fun DrumPatch.varyVaStrike(slot: Int, factory: Boolean = false): DrumPatch {
    val v = PadVariation.from(seed, slot, factory, voice, rhythmModel)
    val metal = voice == DrumVoice.CYMBAL || voice == DrumVoice.OPEN_HAT || voice == DrumVoice.CLOSED_HAT
    val time = 1f + v.length * when (voice) {
        DrumVoice.KICK, DrumVoice.TOM -> .095f
        DrumVoice.SNARE, DrumVoice.CLAP -> .13f
        DrumVoice.CLOSED_HAT, DrumVoice.SHAKER -> .20f
        else -> .155f
    }
    val noisy = metal || voice == DrumVoice.SHAKER || voice == DrumVoice.CLAP || voice == DrumVoice.SNARE
    val snappy = if (voice != DrumVoice.SNARE) snareSnappy else {
        val thin = rhythmModel == VaRhythmModel.TR909 && snareSnappy <= .43f
        (snareSnappy + .105f * v.texture).coerceIn(if (thin) .15f else .20f, if (thin) .43f else .98f)
    }
    return copy(
        decayMs = decayMs * time,
        toneHz = toneHz * (1f + v.brightness * if (metal) .095f else .145f),
        attackMs = attackMs * (1f - .24f * v.force),
        transientPunch = transientPunch + v.force * if (metal) .065f else .115f,
        // Shorter noisy contact on hard tom strokes, independent of the tuned tail.
        noiseDecayMs = (noiseDecayMs * time * (1f + .085f * v.texture) *
            (if (!factory && voice == DrumVoice.TOM) .94f - .055f * v.force else 1f)).let {
            if (it <= 0f) 0f else maxOf(5f, it)
        },
        noise = if (noisy) noise * (1f + .095f * v.texture) else noise,
        snareSnappy = snappy,
        clapSpreadMs = if (voice == DrumVoice.CLAP) clapSpreadMs * (1f + .18f * v.texture - (if (factory) 0f else .06f * v.force)) else clapSpreadMs,
        pitchDecayMs = when (voice) {
            DrumVoice.KICK, DrumVoice.TOM, DrumVoice.PERC -> pitchDecayMs *
                (1f - .15f * v.force + if (factory) 0f else .045f * v.length)
            else -> pitchDecayMs
        },
        bellDamping = if (voice == DrumVoice.COWBELL)
            bellDamping - .08f * v.length else bellDamping,
        clickLevel = if (voice == DrumVoice.KICK) clickLevel *
            (1f + .16f * v.brightness + (if (factory) 0f else .045f * v.force)) else clickLevel
    ).validated()
}

internal fun HybridDrumPatch.varyHybridStrike(slot: Int, style: HybridVoicing): HybridDrumPatch {
    val v = PadVariation.from(seed, slot, voice = voice)
    if (style.drive >= 2.0 || style == HybridVoicing.DUST) {
        // Vary material without moving the clipped/clocked voices' envelopes or drive.
        return copy(
            toneHz = toneHz * (1f + .11f * v.brightness),
            filterQ = filterQ * (1f + .12f * v.force),
            fmIndex = fmIndex * (1f + .13f * v.brightness),
            density = density + v.length * when (voice) {
                DrumVoice.CLOSED_HAT -> .065f
                DrumVoice.OPEN_HAT, DrumVoice.CYMBAL -> .115f
                else -> .09f
            },
            roughness = roughness + .12f * v.texture
        ).validated()
    }
    val skin = voice == DrumVoice.KICK || voice == DrumVoice.SNARE || voice == DrumVoice.TOM
    val metal = voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT || voice == DrumVoice.CYMBAL
    val isBoom = style == HybridVoicing.BOOM
    val time = when (voice) {
        // Keep the dry end of the range for kicks and wires, including Boom Bap.
        DrumVoice.KICK, DrumVoice.SNARE -> (.13f * v.length).coerceAtMost(.035f)
        DrumVoice.TOM -> if (isBoom) 0f else .09f * v.length
        DrumVoice.CLOSED_HAT, DrumVoice.SHAKER -> .18f * v.length
        DrumVoice.CYMBAL, DrumVoice.OPEN_HAT -> .12f * v.length
        else -> .15f * v.length
    }
    val wire = voice == DrumVoice.SNARE
    val variedToneHz = if (metal) {
        (toneHz * (1f + .055f * v.brightness)).coerceAtMost(10350f)
    } else {
        toneHz * (1f + .125f * v.brightness)
    }
    return copy(
        decayMs = decayMs * (1f + time),
        toneHz = variedToneHz,
        bodyMix = bodyMix * (1f - (if (skin) .075f else .12f) * v.texture),
        attackMix = attackMix * (1f + .17f * v.force),
        pitchEnvMs = if (skin) pitchEnvMs * (1f - .14f * v.force) else pitchEnvMs,
        modalQ = if (isBoom) modalQ else modalQ * (1f + (if (skin) .085f else .16f) * v.length),
        fmIndex = fmIndex * (1f + .145f * v.brightness),
        fmDecayMs = fmDecayMs * (1f - .15f * v.force),
        noiseMix = noiseMix * (1f + (if (wire) .16f else .095f) * v.texture),
        noiseDecayRatio = noiseDecayRatio * (1f + if (skin) minOf(0f, .12f * v.length) else .08f * v.texture),
        density = density + .11f * v.texture,
        roughness = roughness + .105f * v.texture
    ).validated()
}
