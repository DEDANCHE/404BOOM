package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.random.Random

/** Density, surface texture and preferred plate gesture. The patch stores the resolved values. */
private data class Feel(val density: Float, val rough: Float, val plate: Int, val rim: Int, val clap: Int)
private val feels = HybridVoicing.entries.map { style -> when (style) {
    HybridVoicing.BOOM -> Feel(.59f, .38f, 0, 0, 1)
    HybridVoicing.GRIME -> Feel(.74f, .78f, 1, 1, 1)
    HybridVoicing.DUST -> Feel(.43f, .28f, 2, 0, 1)
    HybridVoicing.JAZZ -> Feel(.36f, .22f, 0, 2, 0)
    HybridVoicing.UKG -> Feel(.66f, .44f, 1, 2, 1)
    HybridVoicing.JUNGLE -> Feel(.83f, .62f, 3, 0, 2)
    HybridVoicing.DUB -> Feel(.40f, .18f, 2, 0, 1)
    HybridVoicing.EBM -> Feel(.78f, .90f, 3, 1, 2)
    HybridVoicing.DETROIT -> Feel(.69f, .51f, 1, 1, 1)
    HybridVoicing.IDM -> Feel(.31f, .93f, 2, 1, 2)
    HybridVoicing.AMA -> Feel(.86f, .39f, 0, 2, 2)
    HybridVoicing.PHONK -> Feel(.71f, .80f, 1, 1, 1)
    HybridVoicing.HOODTRAP -> Feel(.58f, .57f, 2, 2, 1)
    HybridVoicing.DRILL -> Feel(.52f, .42f, 0, 2, 1)
    HybridVoicing.SOUL -> Feel(.38f, .23f, 0, 0, 1)
    HybridVoicing.BIG -> Feel(.81f, .78f, 3, 1, 2)
    HybridVoicing.BAILE -> Feel(.74f, .66f, 1, 2, 1)
    HybridVoicing.SHATTA -> Feel(.68f, .52f, 0, 2, 1)
    HybridVoicing.RAGE -> Feel(.76f, .86f, 2, 1, 2)
} }
private val HybridVoicing.feel: Feel get() = feels[ordinal]

internal fun HybridDrumPatch.balancePair(slot: Int, earlier: List<KitPad>): HybridDrumPatch {
    // Match related strokes after genre shaping without retuning notes or drawing RNG.
    val anchor = when (slot) {
        1 -> 0
        5, 6 -> 4
        9 -> 8
        10 -> 2
        14 -> 13
        15 -> 6
        else -> return this
    }
    val main = earlier.getOrNull(anchor)?.hybridPatch ?: return this
    val style = HybridVoicing.entries.firstOrNull { it.id == voicingId }
    val naturalPair = style != null && style.drive < 2.0 && style != HybridVoicing.DUST &&
        main.voicingId == voicingId
    return when {
        // Preserve the note choices. Give the shorter percussion response its
        // own spectral space when both voices land in the same band.
        slot == 14 && naturalPair && voice == DrumVoice.PERC && main.voice == voice &&
            toneHz > main.toneHz * .84f ->
            copy(toneHz = maxOf(toneHz * .90f, main.toneHz * .80f),
                decayMs = minOf(decayMs, main.decayMs * .90f))
        slot == 15 && naturalPair && voice == DrumVoice.CYMBAL &&
            main.voice == DrumVoice.OPEN_HAT && decayMs >= main.decayMs &&
            toneHz in (main.toneHz * .90f)..(main.toneHz * 1.10f) ->
            copy(noiseMix = noiseMix * .94f, toneHz = toneHz * .955f)
        slot == 1 && voice == DrumVoice.KICK && main.voice == voice ->
            copy(decayMs = minOf(decayMs, main.decayMs * .91f),
                level = if (naturalPair) minOf(level, main.level * .97f) else level)
        slot == 10 && voice == DrumVoice.SNARE && main.voice == voice ->
            copy(baseHz = main.baseHz,
                level = if (naturalPair) minOf(level, main.level * .87f) else level,
                toneHz = if (naturalPair && kotlin.math.abs(toneHz - main.toneHz) < main.toneHz * .06f)
                    main.toneHz * .91f else toneHz,
                attackMix = minOf(attackMix, main.attackMix * .76f),
                combMix = minOf(combMix, main.combMix * .82f),
                decayMs = minOf(decayMs, main.decayMs * .88f))
        slot == 9 && voice == DrumVoice.TOM && main.voice == voice && baseHz > main.baseHz ->
            copy(decayMs = minOf(decayMs, main.decayMs * (if (naturalPair) (main.baseHz / baseHz).coerceIn(.86f, .94f) else .94f)),
                noiseDecayRatio = if (naturalPair) .75f * noiseDecayRatio + .25f * main.noiseDecayRatio else noiseDecayRatio,
                roughness = roughness * .7f + main.roughness * .3f)
        slot in 5..6 && main.voice == DrumVoice.CLOSED_HAT &&
            (voice == DrumVoice.CLOSED_HAT || voice == DrumVoice.OPEN_HAT) ->
            copy(level = if (naturalPair && voice == DrumVoice.CLOSED_HAT)
                    minOf(level, main.level * .92f) else level,
                toneHz = if (naturalPair) toneHz * .82f + main.toneHz * .18f else toneHz,
                roughness = roughness * .54f + main.roughness * .46f,
                density = density * .74f + main.density * .26f,
                decayMs = when {
                    voice == DrumVoice.CLOSED_HAT -> minOf(decayMs, main.decayMs * .85f)
                    // Separate an unusually short open hat without stretching long tails.
                    naturalPair -> maxOf(decayMs, minOf(decayMs * 1.12f, main.decayMs * 2.5f))
                    else -> decayMs
                })
        else -> return this
    }.validated()
}

internal fun HybridDrumPatch.articulate(style: HybridVoicing, slot: Int, pairSeed: Int): HybridDrumPatch {
    val feel = style.feel
    val random = Random(seed xor 0x484954)
    val gesture = when (voice) {
        DrumVoice.TOM -> when (slot) { 1 -> 3; 9 -> 1; else -> 0 }
        DrumVoice.CLOSED_HAT -> if (slot == 5) 2 else if (style == HybridVoicing.JAZZ) 1 else 0
        DrumVoice.OPEN_HAT -> when (style) {
            HybridVoicing.DRILL, HybridVoicing.UKG, HybridVoicing.JUNGLE -> 1
            HybridVoicing.JAZZ, HybridVoicing.DUB -> 2
            else -> 0
        }
        DrumVoice.CYMBAL -> feel.plate
        DrumVoice.KICK -> when {
            slot != 0 -> 2
            style == HybridVoicing.DUB || style == HybridVoicing.AMA -> 1
            else -> 0
        }
        DrumVoice.SNARE -> if (slot == 10) 2 else if (style == HybridVoicing.JAZZ) 1 else 0
        DrumVoice.CLAP -> feel.clap
        DrumVoice.RIMSHOT -> feel.rim
        DrumVoice.SHAKER -> random.nextInt(2)
        else -> 0
    }
    val color = when {
        voice == DrumVoice.SHAKER -> HybridNoiseMode.GRAIN
        voice == DrumVoice.CYMBAL && (style == HybridVoicing.EBM || style == HybridVoicing.DETROIT) -> HybridNoiseMode.METAL
        voice == DrumVoice.CLAP && style == HybridVoicing.IDM -> HybridNoiseMode.GRAIN
        voice == DrumVoice.RIMSHOT && style == HybridVoicing.UKG -> HybridNoiseMode.BLUE
        voice == DrumVoice.PERC && style == HybridVoicing.IDM -> HybridNoiseMode.VIOLET
        else -> noiseMode
    }
    return copy(stroke = gesture, density = feel.density + .12f * (random.nextFloat() - .5f),
        roughness = feel.rough + .12f * (random.nextFloat() - .5f), noiseMode = color,
        familySeed = if (voice == DrumVoice.TOM || voice == DrumVoice.OPEN_HAT || voice == DrumVoice.CLOSED_HAT)
            pairSeed else seed).validated()
}

/** Resolve gestures once, without changing the saved knob values or extending the kick tail. */
internal fun HybridDrumPatch.performance(velocity: Int): HybridDrumPatch {
    val force = velocity.coerceIn(1, 127) / 127f
    // Touch affects excitation only. Keep the existing velocity gain and full strike.
    fun curve(soft: Float, medium: Float, firm: Float): Float = when {
        velocity <= 32 -> soft
        velocity <= 64 -> soft + (medium - soft) * ((velocity - 32) / 32f)
        velocity <= 96 -> medium + (firm - medium) * ((velocity - 64) / 32f)
        else -> firm + (1f - firm) * ((velocity.coerceAtMost(127) - 96) / 31f)
    }
    val texture = when (voice) {
        DrumVoice.TOM -> curve(.69f, .82f, .94f)
        DrumVoice.SNARE -> curve(.89f, .94f, .98f)
        DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> curve(.84f, .93f, .98f)
        DrumVoice.CYMBAL -> curve(.78f, .90f, .96f)
        else -> 1f
    }
    fun shape(body: Float, attack: Float, air: Float, tone: Float, time: Float = 1f) =
        copy(bodyMix = bodyMix * body, attackMix = attackMix * attack * (.82f + .18f * force),
            noiseMix = noiseMix * air * texture, toneHz = toneHz * tone, decayMs = decayMs * time).validated()
    return when (voice) {
        DrumVoice.KICK -> when (stroke) {
            1 -> shape(1.09f, .78f, .79f, .82f).copy(pitchEnvSemis = pitchEnvSemis * .76f)
            2 -> shape(.91f, 1.08f, .88f, 1.05f, .79f)
            else -> shape(1f, 1.04f, .94f, 1f)
        }
        DrumVoice.SNARE -> when (stroke) {
            1 -> shape(.93f, .93f, 1.05f, .92f, .93f)
            2 -> shape(.77f, 1.14f, 1.1f, 1.12f, .83f)
            else -> shape(1.03f, 1f, .94f, 1f)
        }
        DrumVoice.TOM -> when (stroke) {
            2 -> shape(.93f, 1f, .81f, .86f, .67f)
            3 -> shape(1f, .86f, .56f, .82f).copy(combMix = .34f, modalQ = 24f)
            else -> copy(noiseMix = noiseMix * texture)
        }
        DrumVoice.RIMSHOT -> when (stroke) {
            1 -> shape(.88f, 1.15f, 1.08f, 1.21f).copy(modalQ = 38f)
            2 -> shape(.67f, 1.14f, .85f, 1.08f, .72f).copy(transientMode = HybridTransientMode.HP_CLICK)
            else -> shape(1.1f, .94f, .78f, .86f, .92f).copy(modalQ = 10f)
        }
        DrumVoice.CLOSED_HAT -> when (stroke) {
            1 -> shape(1f, .95f, 1f, 1f, 1.21f)
            2 -> shape(1.1f, .70f, .92f, .89f, .96f)
            else -> shape(1f, 1f, 1f, 1f, .93f)
        }
        DrumVoice.OPEN_HAT -> when (stroke) {
            1 -> shape(.97f, 1f, .96f, .98f, .79f)
            2 -> shape(1.1f, .91f, 1f, 1.01f, 1.09f)
            else -> this
        }
        DrumVoice.CYMBAL -> when (stroke) {
            1 -> shape(1.04f, 1.26f, .75f, 1.08f, .90f)
            2 -> shape(.86f, .73f, 1.09f, .93f)
            3 -> shape(1.12f, .94f, 1.12f, 1.09f, 1.13f)
            else -> copy(noiseMix = noiseMix * texture)
        }
        else -> this
    }
}

/** Two spring-coupled heads with a shared shell tuning. The outer amplitude envelope damps both. */
internal class TomHeads(p: HybridDrumPatch, rate: Int) {
    private val rack = p.stroke == 1
    private val ratio = (if (rack) 1.29 else 1.16) + Random(p.familySeed).nextDouble(-.045, .045)
    private val damped = p.stroke == 2
    // Tension changes during contact, then settles to the common shell ratio.
    private var tension = if (damped) 0.0 else .035 * p.attackMix
    private val relax = exp(-1.0 / (rate * if (rack) .009 else .015))
    private val ratioSquared = ratio * ratio
    private val coupling = (.065 + .18 * p.combMix) * if (damped) .78 else 1.0
    // Stronger head transfer during contact, relaxing over the same short
    // tension transient without changing the tuned steady-state interval.
    private val contactCoupling = if (rack) .32 else .48
    // A repeatable strike position changes the sympathetic head impulse,
    // without advancing the generator RNG or changing the tuning.
    private val offset = ((p.seed ushr 16) and 255) / 255.0 - .5
    private val loss = exp(-1.0 / (rate * when {
        damped -> .024
        rack -> .038
        else -> .060
    }))
    // Off-centre rack hits initially excite more of the lower membrane.
    private val lowerMix = (when { damped -> .24; rack -> .41; else -> .38 }) *
        (1.0 + .16 * (p.roughness - .5))
    private var top = 0.0
    private var bottom = 0.0
    private var topSpeed = 1.0
    // The second membrane receives a small sympathetic impulse on off-centre strokes.
    private var bottomSpeed = when {
        damped -> 0.0
        rack -> .065 + .024 * offset
        else -> .028 + .016 * offset
    }

    fun step(phaseStep: Double): Double {
        // Bound the integration step even for extreme pitch sweeps.
        val w = phaseStep.coerceIn(0.0, .48)
        val transfer = (coupling + contactCoupling * tension) * (top - bottom)
        topSpeed -= w * (top + transfer)
        bottomSpeed = (bottomSpeed - w * ((ratioSquared + tension) * bottom - transfer)) * loss
        tension *= relax
        top += w * topSpeed
        bottom += w * bottomSpeed
        return .86 * top + lowerMix * bottom
    }
}

private val metalDefault = doubleArrayOf(.54, .76, 1.0, 1.32, 1.76)
private val metalHat = doubleArrayOf(.62, .83, 1.0, 1.23, 1.57)
private val metalBell = doubleArrayOf(.46, .71, 1.0, 1.39, 1.81)
private val metalEdge = doubleArrayOf(.51, .79, 1.0, 1.48, 1.93)

/** Rate-independent random contacts plus a slow surface envelope. */
internal class SurfaceNoise(p: HybridDrumPatch, private val rate: Int, decay: Double) {
    private val rng = FastAudioRng(p.seed.toLong() xor 0x475241494EL)
    private val stride = (rate / 96000).coerceAtLeast(1)
    private val interval = stride * (720 - (600 * p.density).toInt())
    private val probability = (120.0 + 2400.0 * p.density * p.density) / 96000.0
    private val fall = exp(-1.0 / (rate * (.00045 + .0013 * (1.0 - p.roughness))))
    private val depth = p.roughness.toDouble()
    private val levelStep = exp(-1.0 / (rate * (decay * .43).coerceIn(.006, .12)))
    private val shaker = p.voice == DrumVoice.SHAKER
    private val back = shaker && p.stroke == 1
    private val grain = p.noiseMode == HybridNoiseMode.GRAIN || shaker
    private val hat = SynthesisRenderProfile.current.expressive &&
        (p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT)
    private val plateRate = when {
        p.voice == DrumVoice.OPEN_HAT -> 510.0
        p.stroke == 2 -> 1080.0
        else -> 910.0
    }
    private val rebound = (if (p.voice == DrumVoice.OPEN_HAT) .62 else .28) *
        (1.0 + .32 * (p.roughness - .5))
    private val contactChance = (plateRate / rate) * stride
    private var contact = 0.0
    private val center = (p.toneHz * .77).coerceIn(900.0, 8300.0)
    private val bands = if (p.noiseMode == HybridNoiseMode.METAL) {
        val ratios = when (p.voice) {
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT -> metalHat
            DrumVoice.CYMBAL -> when (p.stroke) {
                1 -> metalBell
                2, 3 -> metalEdge
                else -> metalDefault
            }
            else -> metalDefault
        }
        val ring = when (ratios) {
            metalBell -> 1.14
            metalEdge -> .89
            else -> 1.0
        }
        Array(ratios.size) { i -> ResonantSvf(center * ratios[i], (4.0 + 9.0 * depth) * ring, rate) }
    } else emptyArray()
    // The grain contacts excite a small cavity before reaching the patch high-pass.
    private val cavity = if (shaker && p.noiseMode == HybridNoiseMode.GRAIN)
        ResonantSvf((p.toneHz * .84).coerceIn(3900.0, 8600.0), .76, rate) else null
    // Four staggered shelving sections approximate +3 dB/oct at the 96 kHz source clock.
    private val shelves = if (p.noiseMode == HybridNoiseMode.BLUE)
        DoubleArray(4) { 1.0 - exp(-2 * PI * (240 shl (2 * it)) / 96000.0) } else null
    private val states = DoubleArray(shelves?.size ?: 0)
    private var env = 1.0
    private var impact = .8
    private var last = 0.0
    private var change = 0.0
    private var wander = 0.0
    private val smoothing = 1.0 - exp(-2 * PI * 85.0 / rate)
    private var target = 0.0

    fun color(mode: HybridNoiseMode, white: Double, tick: Int): Double = when (mode) {
        HybridNoiseMode.BLUE, HybridNoiseMode.VIOLET -> {
            if (tick % stride == 0) {
                if (shelves != null) {
                    var value = white
                    for (i in shelves.indices) {
                        states[i] += shelves[i] * (value - states[i])
                        value -= .5 * states[i]
                    }
                    change = value * 1.8
                } else change = 1.65 * (white - last)
                last = white
            }
            change
        }
        HybridNoiseMode.METAL -> {
            var sum = 0.0
            for (filter in bands) sum += filter.processBandPass(white)
            .32 * white + sum * .57
        }
        else -> white
    }

    fun move(input: Double, tick: Int): Double {
        if (tick % stride == 0) {
            if (tick % interval == 0) target = rng.nextSignedDouble()
            if (grain && rng.nextUnitDouble() < probability * (if (shaker) .86 + .28 * env else 1.0)) impact = minOf(1.85, impact + rng.nextDouble(.3, 1.2))
            if (hat && rng.nextUnitDouble() < contactChance * (.36 + .64 * env) * (1.0 - rebound * contact))
                contact = minOf(1.0, contact + rng.nextDouble(.25, .92))
        }
        wander += smoothing * (target - wander)
        env *= levelStep
        val variation = 1.0 + depth * (.22 * wander + .12 * (env - .5))
        if (hat) {
            contact *= fall
            return input * variation * (1.0 + depth * .18 * (contact - .3))
        }
        if (!grain) return input * variation
        impact *= fall
        val stroke = if (back) .15 + 3.2 * (1.0 - env) * env else if (shaker) .40 + .60 * env else 1.0
        val body = if (cavity != null) cavity.process(input) * 1.65 else input
        return body * variation * (.18 + impact) * stroke
    }
}
