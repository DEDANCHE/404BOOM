package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Physical differences are fixed at kit creation, independent of playback order. */
internal fun MalletBarPatch.voiceBar(style: MalletGenre, notes: List<Int>, index: Int): MalletBarPatch {
    val rng = Random(seed xor cabinetSeed xor 0x1D10F04)
    fun spread() = rng.nextDouble(-1.0, 1.0).toFloat()
    val density = spread()
    val stiffness = spread()
    val wear = when (style) {
        MalletGenre.VINTAGE_XYLO, MalletGenre.CEL_VINTAGE, MalletGenre.CASSETTE_BALAFON,
        MalletGenre.LOFI_DUSTY_MARIMBA -> .55f
        MalletGenre.MUB_ANTIQUE -> .75f
        MalletGenre.MUB_BROKEN -> 1f
        else -> 0f
    }
    val cents = .85f * (stiffness - density) + wear * spread() * 3.2f
    // A soft mallet averages a wider stretch of the bar and masks small position errors.
    val contactSpread = (.016f + .012f * wear) * (.8f + .3f * malletHardness)
    fun neighbor(i: Int) = notes.getOrNull(i)?.let { Sub808Synth.noteToHz(it).toFloat() } ?: 0f
    return copy(
        material = MalletMaterial.forStyle(style, instrument),
        stagePosition = index / 7.5f - 1f,
        glissSteps = (1..4).map { offset ->
            val direction = if (index + 4 <= notes.lastIndex) 1 else -1
            notes[index + direction * offset] - notes[index]
        },
        lowerBarHz = neighbor(index - 1), upperBarHz = neighbor(index + 1),
        fundamentalHz = fundamentalHz * 2f.pow(cents / 1200f),
        strikePosition = strikePosition + spread() * contactSpread,
        malletHardness = malletHardness + .032f * stiffness - wear * .035f,
        decayMs = decayMs * (1f + .052f * density - .065f * wear),
        woodDamping = woodDamping + .024f * density - .019f * stiffness + wear * .048f,
        resonatorQ = resonatorQ * (1f + .035f * stiffness - wear * .08f),
        resonatorDetune = resonatorDetune + wear * spread() * .004f
    ).validated()
}

/** Adjacent bars receive a weak impulse through the support. No cross-pad playback state. */
internal fun MalletBarPatch.withNeighbors(modes: List<ModalIdiophoneCore.Mode>): List<ModalIdiophoneCore.Mode> {
    if (articulation == MalletArticulation.DEAD_STROKE || resonatorMix <= 0f || (lowerBarHz == 0f && upperBarHz == 0f)) return modes
    val transfer = when (instrument) {
        MalletInstrument.MARIMBA -> .030
        MalletInstrument.XYLOPHONE -> .015
        MalletInstrument.BALAFON -> .021
        MalletInstrument.CELESTA -> .022
        MalletInstrument.KALIMBA -> .034
        MalletInstrument.MUSIC_BOX -> .026
        MalletInstrument.VIBRAPHONE -> .038
        MalletInstrument.HANDPAN -> .042
    }
    return buildList(modes.size + 6) {
        addAll(modes)
        // The support is shared across the kit. Short, leaky air modes also couple
        // through the neighboring tubes without feeding the main oscillator back.
        val support = when (instrument) {
            MalletInstrument.MARIMBA -> 168.0
            MalletInstrument.XYLOPHONE -> 370.0
            MalletInstrument.BALAFON -> 225.0
            MalletInstrument.VIBRAPHONE -> 155.0
            MalletInstrument.CELESTA -> 285.0
            MalletInstrument.KALIMBA -> 410.0
            MalletInstrument.MUSIC_BOX -> 675.0
            MalletInstrument.HANDPAN -> 115.0
        }
        // A slightly stretched partial dies before the main resonance, creating
        // a short tension transient without changing the tuned sustain.
        val strain = ((seed ushr 8) and 255) / 255.0
        val ratio = 1.0 + (.0015 + .0035 * strain) * malletHardness
        add(ModalIdiophoneCore.Mode(fundamentalHz * ratio, .022 + .019 * strain,
            .026 * malletHardness * resonatorMix))
        val frameHz = support * (.97 + (cabinetSeed and 255) * (.06 / 255))
        val frameLoss = (.041 + .005 * resonatorQ) / material.friction
        add(ModalIdiophoneCore.Mode(frameHz, frameLoss, .025 * resonatorMix * material.cavity))
        val tubeBank = instrument == MalletInstrument.MARIMBA || instrument == MalletInstrument.XYLOPHONE ||
            instrument == MalletInstrument.VIBRAPHONE
        fun addNeighbor(hz: Float) {
            if (hz <= 0f) return
            val distance = abs(hz / fundamentalHz - 1f)
            if (distance < .01f || distance > .6f) return
            val gain = transfer * resonatorMix / (1.0 + 5.0 * distance)
            add(ModalIdiophoneCore.Mode(hz.toDouble(), (decayT60Ms * .00029).coerceIn(.025, .48), gain))
            if (tubeBank) {
                val airHz = hz.toDouble() * resonatorDetune
                val airT60 = malletTubeT60(airHz, resonatorQ * .82)
                add(ModalIdiophoneCore.Mode(airHz * 2.97, airT60 * .62, gain * .46))
            }
        }
        addNeighbor(lowerBarHz)
        addNeighbor(upperBarHz)
    }
}

/** A small delayed release excites only the action, never a second pitched strike. */
internal class MalletRelease(p: MalletBarPatch, rate: Int) {
    private val delay: Int
    private val amount: Double

    init {
        val rng = Random(p.seed xor 0x40B17)
        val time = when (p.instrument) {
            MalletInstrument.KALIMBA -> rng.nextDouble(.0025, .0055)
            MalletInstrument.CELESTA -> rng.nextDouble(.009, .016)
            MalletInstrument.MUSIC_BOX -> rng.nextDouble(.004, .007)
            else -> rng.nextDouble(.004, .009)
        }
        delay = (rate * time).toInt()
        val level = when (p.instrument) {
            MalletInstrument.KALIMBA -> .14
            MalletInstrument.MUSIC_BOX -> if (p.resolvedMusicBoxProfile == MusicBoxProfile.BROKEN) .21 else .14
            MalletInstrument.CELESTA -> .12
            else -> .075
        }
        amount = level * p.material.friction * rng.nextDouble(.82, 1.12)
    }

    fun action(noise: DoubleArray, age: Int): Double {
        if (age in noise.indices) return noise[age]
        val offset = age - delay
        return if (offset in noise.indices) -amount * noise[noise.lastIndex - offset] else 0.0
    }
}

/** Shape the contact pressure once per strike. Keep the integrated impulse unchanged. */
internal fun MalletBarPatch.contacts(base: DoubleArray, hard: Double, count: Int): Array<DoubleArray> {
    val rng = Random(seed xor 0x151C40)
    val compliance = when (instrument) {
        MalletInstrument.MARIMBA -> .60 - .86 * hard // yarn through rubber
        MalletInstrument.XYLOPHONE -> .38 - .92 * hard // ebonite through hard wood
        MalletInstrument.BALAFON -> .52 - .64 * hard // leather through rubber
        MalletInstrument.CELESTA -> .68 - .65 * hard // felt
        MalletInstrument.KALIMBA -> .42 - .95 * hard // thumb through nail
        MalletInstrument.MUSIC_BOX -> -.12 - .38 * hard // pin release
        MalletInstrument.VIBRAPHONE -> .57 - .84 * hard // wool through cord
        MalletInstrument.HANDPAN -> .54 - .78 * hard // fingerpad through dome slap
    }
    val worn = vintageMode == VintageMode.VINTAGE_12BIT ||
        (instrument == MalletInstrument.MUSIC_BOX && resolvedMusicBoxProfile == MusicBoxProfile.ANTIQUE)
    return Array(count) { strike ->
        val side = if (count == 1) 0.0 else if (strike % 2 == 0) -1.0 else 1.0
        val position = (strikePosition + .025 * side + rng.nextDouble(-.009, .009)).coerceIn(.08, .50)
        val shape = compliance + (position - .30) * .66 + rng.nextDouble(-.04, .04)
        val skew = .16 * side + if (worn) rng.nextDouble(-.28, .28) else 0.0
        // Fine surface drag during contact, zero at both ends of the pulse.
        val drag = rng.nextDouble(-.075, .075) * material.friction
        val ripple = 2.0 * kotlin.math.PI * rng.nextDouble(1.7, 3.2)
        val pulse = if (strike == count - 1) base else DoubleArray(base.size)
        var integral = 0.0
        val softCushion = hard < 0.42 && (
            instrument == MalletInstrument.MARIMBA ||
                instrument == MalletInstrument.VIBRAPHONE ||
                instrument == MalletInstrument.HANDPAN ||
                instrument == MalletInstrument.CELESTA
            )
        for (k in base.indices) {
            val x = (k + .5) * 2.0 / base.size - 1.0
            val friction = drag * (1.0 - x * x) * kotlin.math.sin(ripple * x)
            val rebound = if (softCushion) (0.42 - hard) * 0.22 * (1.0 - x) else 0.0
            val weight = (1.0 + shape * (3.0 * x * x - .5) + skew * x + friction + rebound).coerceAtLeast(.12)
            pulse[k] = base[k] * weight
            integral += pulse[k]
        }
        if (integral > 0.0) for (k in pulse.indices) pulse[k] /= integral
        pulse
    }
}

/** The one-shot path needs neither a timing RNG nor four accent controls. */
internal fun MalletBarPatch.rollTicks(step: Double, sr: Int): IntArray {
    if (articulation != MalletArticulation.ROLL) return intArrayOf(0)
    val rng = Random(seed xor 0x3C6EF372)
    val jitter = if (instrument == MalletInstrument.MUSIC_BOX) .002 else .0025
    val lean = rng.nextDouble(-.0008, .0008)
    return IntArray(4) { i ->
        if (i == 0) 0 else {
            val hand = if (i % 2 == 0) -lean else lean
            val offset = rng.nextDouble(-jitter, jitter) + hand
            kotlin.math.round((step * (if (i == 3) 3.04 else i.toDouble()) + offset) * sr).toInt()
        }
    }
}

internal fun MalletBarPatch.prepareActions(
    pulses: Array<DoubleArray>, noise: Array<DoubleArray>, hard: Double
) {
    val roll = pulses.size > 1
    val strengths = if (!roll) null else when (instrument) {
        MalletInstrument.CELESTA -> doubleArrayOf(.56, .68, .78, .88)
        MalletInstrument.KALIMBA -> doubleArrayOf(.52, .62, .72, .82)
        else -> doubleArrayOf(.50, .60, .70, .80)
    }
    val colors = if (!roll) null else when (instrument) {
        MalletInstrument.CELESTA -> doubleArrayOf(1.0, .91, 1.07, .98)
        MalletInstrument.KALIMBA -> doubleArrayOf(1.0, .92, 1.06, .98)
        MalletInstrument.MUSIC_BOX -> doubleArrayOf(1.0, .94, 1.05, .98)
        else -> doubleArrayOf(1.0, .92, 1.05, .97)
    }
    if (strengths != null && colors != null) humanize(strengths, colors)
    val scale = if (instrument == MalletInstrument.MUSIC_BOX) .30 + .70 * hard else .25 + .75 * hard
    val mix = if (instrument == MalletInstrument.MUSIC_BOX || instrument == MalletInstrument.CELESTA) .55 else .58
    for (i in pulses.indices) {
        val gain = strengths?.get(i) ?: 1.0
        val color = colors?.get(i) ?: 1.0
        for (k in pulses[i].indices) {
            pulses[i][k] *= gain
            noise[i][k] = pulses[i][k] * (1.0 - mix + mix * scale * noise[i][k]) * color
        }
    }
}

internal fun MalletBarPatch.humanize(strengths: DoubleArray, brightness: DoubleArray) {
    if (articulation != MalletArticulation.ROLL) return
    val rng = Random(seed xor 0x17A77)
    val lead = rng.nextDouble(.025, .07)
    for (i in strengths.indices) {
        val hand = if (i % 2 == 0) lead else -lead
        strengths[i] *= 1.0 + hand + rng.nextDouble(-.055, .055)
        brightness[i] *= 1.0 + hand * .65 + rng.nextDouble(-.035, .035)
    }
}

/**
 * Short amplitude-dependent tension pitch glide on hard strikes.
 * Starts at f0 * 2^(cents/1200) and decays exponentially back to f0.
 */
internal class ImpactPitchGlide(
    sampleRate: Int,
    private val fundamentalHz: Double,
    private val cents: Double,
    tauSec: Double,
    private val baseGain: Double
) {
    private val dt = 1.0 / sampleRate
    private val pitchDecay = exp(-dt / tauSec.coerceAtLeast(0.004))
    private val ampDecay = exp(-dt / (tauSec * 1.15).coerceAtLeast(0.005))
    private val maxRatioDelta = 2.0.pow(cents / 1200.0) - 1.0
    private var ratioEnv = 0.0
    private var ampEnv = 0.0
    private var phase = 0.0

    fun trigger(scale: Double = 1.0) {
        if (abs(cents) < 0.1 || baseGain <= 1e-4) return
        ratioEnv = 1.0
        ampEnv = (baseGain * scale).coerceIn(0.0, 0.35)
        phase = 0.0
    }

    fun step(): Double {
        if (ampEnv < 1e-5) return 0.0
        val hz = fundamentalHz * (1.0 + maxRatioDelta * ratioEnv)
        phase += 2.0 * PI * hz * dt
        if (phase >= 2.0 * PI) phase -= 2.0 * PI
        val out = sin(phase) * ampEnv
        ratioEnv *= pitchDecay
        ampEnv *= ampDecay
        return out
    }
}
