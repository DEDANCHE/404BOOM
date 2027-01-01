package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 16 varied reggae offbeat skank archetypes for the `[SK]` tab inside `[ENG3]`.
 *
 * Uses physical Karplus-Strong waveguide strings (with pick-position comb, pickup
 * RLC resonance, string inharmonicity, and fret-hand muting) for guitar/clav/nyabinghi,
 * multi-drawbar tonewheel + doppler rotary for B3, stretched-partial unison strings
 * for upright piano, pitch-scooped formant brass for horn stabs, dispersive all-pass
 * spring reverb tank, and wow/flutter band-limited Space-Echo tape delay.
 */
enum class ReggaeSkankStyle(
    val shortLabel: String,
    val displayName: String,
    val defaultDecayMs: Float,
    val defaultToneHz: Float,
    val defaultDrive: Float,
    val defaultFx: Float,
    val defaultBrightness: Float,
    val defaultStrumMs: Float,
    val defaultDetune: Float
) {
    STRAT_CHOP("STRT", "Strat Chop", 105f, 3800f, 0.14f, 0.12f, 0.78f, 7.5f, 2.5f),
    TELE_QUACK("TELE", "Tele Quack", 92f, 4600f, 0.18f, 0.40f, 0.86f, 6.0f, 2.0f),
    MUTED_SCRATCH("MUTE", "Muted Chk", 58f, 2700f, 0.22f, 0.14f, 0.65f, 4.2f, 3.0f),
    ORGAN_BUBBLE("B3", "B3 Bubble", 135f, 3300f, 0.18f, 0.48f, 0.74f, 2.2f, 4.5f),
    CLAV_D6("CLAV", "Clav D6", 88f, 5400f, 0.30f, 0.36f, 0.90f, 4.5f, 2.0f),
    PIANO_BANG("PNO", "Piano Skank", 165f, 3900f, 0.18f, 0.18f, 0.80f, 3.4f, 9.5f),
    SPRING_DUB("SPRG", "Spring Dub", 118f, 3500f, 0.22f, 0.70f, 0.74f, 8.0f, 3.5f),
    ECHO_DUB("ECHO", "Tape Echo", 102f, 3200f, 0.24f, 0.64f, 0.70f, 7.2f, 4.0f),
    PHASER_ROOTS("PHSR", "Phaser Roots", 126f, 4200f, 0.16f, 0.74f, 0.82f, 8.5f, 4.0f),
    WAH_CHOP("WAH", "Wah Chop", 112f, 2600f, 0.22f, 0.78f, 0.76f, 6.5f, 2.5f),
    HORN_STAB("HORN", "Horn Stab", 170f, 3100f, 0.26f, 0.30f, 0.78f, 3.2f, 11.5f),
    MELODICA("MLDC", "Melodica", 190f, 2750f, 0.12f, 0.50f, 0.70f, 3.5f, 6.0f),
    NYABINGHI("NYAB", "Nyabinghi", 145f, 2650f, 0.10f, 0.18f, 0.64f, 11.5f, 4.5f),
    DIGITAL_90S("DIGI", "Digi Org", 120f, 5000f, 0.32f, 0.36f, 0.85f, 1.5f, 5.5f),
    DOUBLE_CHOP("2CHK", "Double Chk", 84f, 3900f, 0.20f, 0.58f, 0.80f, 5.5f, 3.0f),
    DUB_SUB_CHORD("DUB", "Dub Chord", 260f, 1550f, 0.36f, 0.56f, 0.48f, 4.2f, 7.0f)
}

data class ReggaeSkankPatch(
    val style: ReggaeSkankStyle = ReggaeSkankStyle.STRAT_CHOP,
    val rootMidi: Int = 60,
    val voicing: Int = 0,
    val inversion: Int = 0,
    val strumMs: Float = style.defaultStrumMs,
    val decayMs: Float = style.defaultDecayMs,
    val toneHz: Float = style.defaultToneHz,
    val drive: Float = style.defaultDrive,
    val fxMix: Float = style.defaultFx,
    val detuneCents: Float = style.defaultDetune,
    val brightness: Float = style.defaultBrightness,
    val level: Float = 0.92f,
    val seed: Int = 1,
    val upstroke: Boolean = true,
    val bpm: Int = ReggaeSkankSynth.BPM
) {
    fun validated(): ReggaeSkankPatch {
        fun finite(v: Float, fallback: Float, lo: Float, hi: Float): Float =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi)
        return copy(
            rootMidi = rootMidi.coerceIn(43, 76),
            voicing = voicing.coerceIn(0, ReggaeSkankSynth.VOICING_NAMES.lastIndex),
            inversion = inversion.coerceIn(0, 2),
            strumMs = finite(strumMs, style.defaultStrumMs, 0f, 22f),
            decayMs = finite(decayMs, style.defaultDecayMs, 32f, 750f),
            toneHz = finite(toneHz, style.defaultToneHz, 400f, 9500f),
            drive = finite(drive, style.defaultDrive, 0f, 1f),
            fxMix = finite(fxMix, style.defaultFx, 0f, 1f),
            detuneCents = finite(detuneCents, style.defaultDetune, 0f, 28f),
            brightness = finite(brightness, style.defaultBrightness, 0.05f, 1f),
            level = finite(level, 0.92f, 0.08f, 1f),
            bpm = bpm.coerceIn(60, 160)
        )
    }
}

object ReggaeSkankSynth {
    const val TAB = 34
    const val BPM = 76
    const val GENRE = "SKANKS"
    const val SAMPLE_RATE = DrumSynth.SAMPLE_RATE

    val VOICING_NAMES = listOf("MIN", "MAJ", "m7", "M7", "SUS4", "SUS2", "DUB5")
    private val VOICING_INTERVALS = arrayOf(
        intArrayOf(0, 3, 7),
        intArrayOf(0, 4, 7),
        intArrayOf(0, 3, 7, 10),
        intArrayOf(0, 4, 7, 11),
        intArrayOf(0, 5, 7),
        intArrayOf(0, 2, 7),
        intArrayOf(0, 7, 12)
    )

    private const val TWO_PI = 2.0 * PI

    fun chordNotesHz(patch: ReggaeSkankPatch): DoubleArray {
        val base = VOICING_INTERVALS[patch.voicing.coerceIn(0, VOICING_INTERVALS.lastIndex)]
        val upperStrings = when (patch.style) {
            ReggaeSkankStyle.DUB_SUB_CHORD, ReggaeSkankStyle.ORGAN_BUBBLE,
            ReggaeSkankStyle.PIANO_BANG, ReggaeSkankStyle.DIGITAL_90S -> false
            else -> true
        }
        val liftWhole = upperStrings && patch.voicing == 6 && patch.rootMidi < 55
        val notes = IntArray(base.size) { i ->
            val raw = patch.rootMidi + base[i]
            // Lift guitar/clav/nyabinghi skank voicings into the top-string sweet spot (G3–E5).
            when {
                liftWhole -> raw + 12
                upperStrings && patch.voicing != 6 && raw < 55 -> raw + 12
                else -> raw
            }
        }
        if (patch.voicing != 6) {
            repeat(patch.inversion.coerceIn(0, 2)) {
                if (notes.isNotEmpty()) {
                    val minIdx = notes.indices.minByOrNull { notes[it] } ?: 0
                    notes[minIdx] += 12
                }
            }
        } else {
            // Invert power-fifth + octave cleanly without duplicate unisons.
            when (patch.inversion.coerceIn(0, 2)) {
                1 -> {
                    val r = notes[0]
                    notes[0] = r + 7; notes[1] = r + 12; notes[2] = r + 19
                }
                2 -> {
                    val r = notes[0]
                    notes[0] = r + 12; notes[1] = r + 19; notes[2] = r + 24
                }
            }
        }
        notes.sort()
        val ordered = if (patch.upstroke) notes.reversedArray() else notes
        return DoubleArray(ordered.size) { i ->
            440.0 * 2.0.pow((ordered[i] - 69) / 12.0)
        }
    }

    fun generateKit(
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val scaleIntervals = scale.intervals.takeIf { it.isNotEmpty() } ?: intArrayOf(0, 2, 3, 5, 7, 8, 10)
        val rootClass = ((rootNote % 12) + 12) % 12
        val baseOctave = 60 + ((rootClass + 5) % 12 - 5)
        val styles = ReggaeSkankStyle.entries
        val degreePlan = intArrayOf(0, 0, 0, 3, 4, 0, 0, 3, 0, 5, 4, 0, 2, 3, 0, 0)
        val preferredVoicings = intArrayOf(0, 2, 6, 0, 2, 1, 0, 4, 0, 5, 2, 0, 0, 6, 2, 0)

        return List(16) { index ->
            checkCancelled()
            val style = styles[index % styles.size]
            val degIdx = degreePlan[index] % scaleIntervals.size
            val degSemi = scaleIntervals[degIdx]
            var rawRoot = baseOctave + degSemi
            while (rawRoot > 72) rawRoot -= 12
            while (rawRoot < 48) rawRoot += 12
            val thirdDeg = scaleIntervals[(degIdx + 2) % scaleIntervals.size] +
                if (degIdx + 2 >= scaleIntervals.size) 12 else 0
            val isMinor = (thirdDeg - degSemi) == 3
            val rawVoicing = preferredVoicings[index]
            val voicing = when {
                rawVoicing == 0 && !isMinor && scaleIntervals.size >= 5 -> 1
                rawVoicing == 1 && isMinor && scaleIntervals.size >= 5 -> 0
                rawVoicing == 2 && !isMinor && scaleIntervals.size >= 5 -> 3
                else -> rawVoicing
            }
            val seed = random.nextInt(1, Int.MAX_VALUE)
            val patch = ReggaeSkankPatch(
                style = style,
                rootMidi = if (style == ReggaeSkankStyle.DUB_SUB_CHORD) (rawRoot - 5).coerceIn(45, 65) else rawRoot,
                voicing = voicing,
                inversion = random.nextInt(0, 3),
                strumMs = (style.defaultStrumMs * (0.72f + random.nextFloat() * 0.56f)).coerceIn(0f, 20f),
                decayMs = (style.defaultDecayMs * (0.82f + random.nextFloat() * 0.38f)).coerceIn(36f, 650f),
                toneHz = (style.defaultToneHz * (0.84f + random.nextFloat() * 0.34f)).coerceIn(500f, 9200f),
                drive = (style.defaultDrive + (random.nextFloat() - 0.5f) * 0.14f).coerceIn(0f, 0.95f),
                fxMix = (style.defaultFx + (random.nextFloat() - 0.5f) * 0.18f).coerceIn(0f, 1f),
                detuneCents = (style.defaultDetune * (0.7f + random.nextFloat() * 0.65f)).coerceIn(0f, 25f),
                brightness = (style.defaultBrightness + (random.nextFloat() - 0.5f) * 0.16f).coerceIn(0.15f, 1f),
                level = when (style) {
                    ReggaeSkankStyle.MUTED_SCRATCH -> 0.98f
                    ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankStyle.TELE_QUACK, ReggaeSkankStyle.CLAV_D6 -> 0.94f
                    ReggaeSkankStyle.DUB_SUB_CHORD -> 0.82f
                    ReggaeSkankStyle.HORN_STAB -> 0.84f
                    ReggaeSkankStyle.ORGAN_BUBBLE, ReggaeSkankStyle.MELODICA, ReggaeSkankStyle.DIGITAL_90S -> 0.86f
                    else -> 0.90f
                },
                seed = seed,
                upstroke = when (style) {
                    ReggaeSkankStyle.PIANO_BANG, ReggaeSkankStyle.HORN_STAB, ReggaeSkankStyle.ORGAN_BUBBLE -> random.nextBoolean()
                    else -> random.nextFloat() < 0.8f
                },
                bpm = BPM
            ).validated()

            val chordTag = "${Sub808Synth.noteName(patch.rootMidi)}${VOICING_NAMES[patch.voicing]}"
            KitPad(
                padIndex = index,
                name = "${style.displayName} $chordTag",
                pcm = ShortArray(0),
                skankPatch = patch
            )
        }
    }

    fun render(
        patch: ReggaeSkankPatch,
        sampleRate: Int = SAMPLE_RATE,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val floats = renderFloat(patch, sampleRate, velocity, checkCancelled)
        return ShortArray(floats.size) { i ->
            val v = floats[i]
            val clamped = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
            (clamped * 32767f).toInt().toShort()
        }
    }

    fun renderFloat(
        rawPatch: ReggaeSkankPatch,
        sampleRate: Int = SAMPLE_RATE,
        velocity: Int = 127,
        checkCancelled: () -> Unit = {}
    ): FloatArray {
        val patch = rawPatch.validated()
        val sr = sampleRate.coerceIn(16_000, 192_000)
        val dt = 1.0 / sr
        val freqs = chordNotesHz(patch)
        val rng = Random(patch.seed xor 0x5A17)
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)

        val extraTailMs = when (patch.style) {
            ReggaeSkankStyle.ECHO_DUB -> (60_000.0 / patch.bpm * 0.75 * 2.4).coerceIn(450.0, 1300.0)
            ReggaeSkankStyle.SPRING_DUB -> 360.0 + patch.fxMix * 420.0
            ReggaeSkankStyle.DOUBLE_CHOP -> (60_000.0 / patch.bpm * 0.28 + 150.0).coerceIn(220.0, 480.0)
            ReggaeSkankStyle.DUB_SUB_CHORD -> 280.0 + patch.fxMix * 340.0
            else -> 75.0
        }
        val totalMs = (patch.decayMs * 2.1 + extraTailMs).coerceIn(115.0, 1850.0)
        val totalFrames = (sr * totalMs / 1000.0).toInt().coerceIn(512, sr * 2)
        val buf = FloatArray(totalFrames)

        // Core chord render (plus tight second bubble chop for DOUBLE_CHOP)
        renderChordPass(buf, patch, freqs, sr, dt, rng, velNorm, startOffsetSec = 0.0, gain = 1.0, checkCancelled)
        if (patch.style == ReggaeSkankStyle.DOUBLE_CHOP) {
            val gapSec = (60.0 / patch.bpm * 0.25).coerceIn(0.085, 0.22)
            val secondGain = 0.50 + 0.36 * patch.fxMix
            renderChordPass(buf, patch, freqs, sr, dt, rng, velNorm * 0.85, startOffsetSec = gapSec, gain = secondGain, checkCancelled)
        }

        // Body / pickup / cabinet resonance before time-based dub FX
        when (patch.style) {
            ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankStyle.SPRING_DUB, ReggaeSkankStyle.ECHO_DUB,
            ReggaeSkankStyle.PHASER_ROOTS, ReggaeSkankStyle.DOUBLE_CHOP ->
                applyBandPeak(buf, sr, freqHz = 3100.0 + patch.brightness * 900.0, q = 1.6, gain = 0.42, checkCancelled)
            ReggaeSkankStyle.TELE_QUACK -> {
                applyCombNotch(buf, sr, patch.fxMix, delayMs = 1.35, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 2450.0, q = 2.0, gain = 0.45, checkCancelled)
            }
            ReggaeSkankStyle.CLAV_D6 -> {
                applyCombNotch(buf, sr, patch.fxMix * 0.9f, delayMs = 0.78, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 3650.0, q = 2.2, gain = 0.48, checkCancelled)
            }
            ReggaeSkankStyle.PIANO_BANG -> {
                applyBandPeak(buf, sr, freqHz = 210.0, q = 1.4, gain = 0.30, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 1280.0, q = 1.2, gain = 0.26, checkCancelled)
            }
            ReggaeSkankStyle.NYABINGHI -> {
                applyBandPeak(buf, sr, freqHz = 195.0, q = 2.4, gain = 0.45, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 520.0, q = 2.0, gain = 0.32, checkCancelled)
            }
            ReggaeSkankStyle.MELODICA -> {
                applyBandPeak(buf, sr, freqHz = 1350.0, q = 2.1, gain = 0.40, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 2650.0, q = 1.8, gain = 0.22, checkCancelled)
            }
            else -> Unit
        }

        // Style-specific modulation & vintage dub space processors
        when (patch.style) {
            ReggaeSkankStyle.PHASER_ROOTS ->
                applyPhaser(buf, sr, patch.fxMix, checkCancelled)
            ReggaeSkankStyle.WAH_CHOP ->
                applyAutoWah(buf, sr, patch.fxMix, patch.toneHz.toDouble(), checkCancelled)
            ReggaeSkankStyle.SPRING_DUB ->
                applySpringTank(buf, sr, patch.fxMix, checkCancelled)
            ReggaeSkankStyle.ECHO_DUB ->
                applyTapeEcho(buf, sr, patch.bpm, patch.fxMix, checkCancelled)
            ReggaeSkankStyle.DUB_SUB_CHORD -> {
                applyLowPassTone(buf, sr, (patch.toneHz * 0.80f).toDouble(), resonance = 0.56, checkCancelled)
                applySpringTank(buf, sr, patch.fxMix * 0.54f, checkCancelled)
            }
            ReggaeSkankStyle.ORGAN_BUBBLE ->
                applyRotaryLeslie(buf, sr, patch.fxMix, checkCancelled)
            else -> Unit
        }

        // Amp cabinet roll-off / Fender mid-scoop for electric guitar & clavinet chops
        when (patch.style) {
            ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankStyle.TELE_QUACK, ReggaeSkankStyle.MUTED_SCRATCH,
            ReggaeSkankStyle.CLAV_D6, ReggaeSkankStyle.SPRING_DUB, ReggaeSkankStyle.ECHO_DUB,
            ReggaeSkankStyle.PHASER_ROOTS, ReggaeSkankStyle.WAH_CHOP, ReggaeSkankStyle.DOUBLE_CHOP -> {
                val cabLp = (if (patch.style == ReggaeSkankStyle.CLAV_D6) 5700.0 else 5000.0) + patch.brightness * 650.0
                applyBandPeak(buf, sr, freqHz = 480.0, q = 1.25, gain = -0.24, checkCancelled)
                applyLowPassTone(buf, sr, cabLp, resonance = 0.14, checkCancelled)
            }
            else -> Unit
        }

        // Rhythm-section high-pass so skanks carve cleanly above reggae bass & one-drop kick
        val hpfHz = when (patch.style) {
            ReggaeSkankStyle.DUB_SUB_CHORD -> 0.0
            ReggaeSkankStyle.PIANO_BANG, ReggaeSkankStyle.HORN_STAB -> 125.0
            ReggaeSkankStyle.ORGAN_BUBBLE, ReggaeSkankStyle.DIGITAL_90S -> 145.0
            ReggaeSkankStyle.MELODICA, ReggaeSkankStyle.NYABINGHI -> 165.0
            ReggaeSkankStyle.MUTED_SCRATCH -> 255.0
            ReggaeSkankStyle.CLAV_D6 -> 225.0
            else -> 195.0
        }
        if (hpfHz > 0.0) applyHighPass(buf, sr, hpfHz, checkCancelled)

        // Master tone filter, asymmetric tube/tape drive, DC block, micro-fades & normalization
        val finalCutoff = (patch.toneHz * (0.65f + 0.65f * velNorm.toFloat())).toDouble()
            .coerceIn(320.0, sr * 0.44)
        applyLowPassTone(buf, sr, finalCutoff, resonance = if (patch.style == ReggaeSkankStyle.MUTED_SCRATCH) 0.52 else 0.16, checkCancelled)

        val driveAmt = 1.0 + patch.drive * 3.6
        val driveNorm = tanh(driveAmt)
        val driveBias = 0.08 * patch.drive
        val driveBiasTanh = tanh(driveBias)
        val dcCoef = exp(-TWO_PI * 26.0 / sr)
        var dcX = 0.0
        var dcY = 0.0
        var peak = 0.0
        val fadeIn = (sr * 0.0011).toInt().coerceAtLeast(1)
        val fadeOut = (sr * 0.009).toInt().coerceAtLeast(16)
        for (i in buf.indices) {
            if ((i and 2047) == 0) checkCancelled()
            val raw = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            val asym = if (patch.drive > 0.01f) {
                (tanh(raw * driveAmt + driveBias) - driveBiasTanh) / driveNorm
            } else raw
            val rawDc = asym - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = asym
                dcY = rawDc
                rawDc
            } else {
                dcX = 0.0
                dcY = 0.0
                0.0
            }
            var env = 1.0
            if (i < fadeIn) env *= i.toDouble() / fadeIn
            val rem = buf.size - 1 - i
            if (rem < fadeOut) env *= rem.toDouble() / fadeOut
            val out = if (dc.isFinite()) dc * env else 0.0
            buf[i] = out.toFloat()
            val a = abs(out)
            if (a > peak) peak = a
        }
        if (peak > 1e-5) {
            val scale = (0.90 * velNorm * patch.level / peak).toFloat()
            for (i in buf.indices) buf[i] *= scale
        }
        return buf
    }

    private fun isWaveguideStyle(style: ReggaeSkankStyle): Boolean = when (style) {
        ReggaeSkankStyle.STRAT_CHOP,
        ReggaeSkankStyle.TELE_QUACK,
        ReggaeSkankStyle.MUTED_SCRATCH,
        ReggaeSkankStyle.CLAV_D6,
        ReggaeSkankStyle.SPRING_DUB,
        ReggaeSkankStyle.ECHO_DUB,
        ReggaeSkankStyle.PHASER_ROOTS,
        ReggaeSkankStyle.WAH_CHOP,
        ReggaeSkankStyle.NYABINGHI,
        ReggaeSkankStyle.DOUBLE_CHOP -> true
        else -> false
    }

    private fun renderChordPass(
        buf: FloatArray,
        patch: ReggaeSkankPatch,
        freqs: DoubleArray,
        sr: Int,
        dt: Double,
        rng: Random,
        velNorm: Double,
        startOffsetSec: Double,
        gain: Double,
        checkCancelled: () -> Unit
    ) {
        val nyquist = sr * 0.45
        val decaySec = (patch.decayMs / 1000.0).coerceAtLeast(0.025)
        val invChord = (1.0 / freqs.size.coerceAtLeast(1)) * gain
        val detuneMul = patch.detuneCents / 1200.0
        val useWaveguide = isWaveguideStyle(patch.style)

        for (v in freqs.indices) {
            checkCancelled()
            val jitterMs = (rng.nextDouble() - 0.5) * (if (patch.style == ReggaeSkankStyle.HORN_STAB) 4.0 else 1.2)
            val delaySec = (startOffsetSec + (v * patch.strumMs + jitterMs) / 1000.0).coerceAtLeast(0.0)
            val start = (delaySec * sr).toInt()
            if (start >= buf.size) continue

            val drift = (rng.nextDouble() - 0.5) * 2.0 * detuneMul
            val hz = (freqs[v] * 2.0.pow(drift)).coerceIn(45.0, nyquist * 0.45)
            val noteDecay = decaySec * (0.90 + 0.18 * (1.0 - v.toDouble() / freqs.size.coerceAtLeast(1)))

            if (useWaveguide) {
                renderPluckedString(buf, start, patch, hz, sr, rng, velNorm, noteDecay, invChord, checkCancelled)
            } else {
                renderTonalVoice(buf, start, patch, hz, sr, dt, rng, velNorm, noteDecay, invChord, nyquist, checkCancelled)
            }
        }
    }

    /**
     * Extended Karplus-Strong waveguide plucked string with:
     * - Fractional delay interpolation (exact fret pitch)
     * - Pick-position comb excitation (bridge / dual / Clavinet D6)
     * - One-pole string damping inside the loop
     * - Fret-hand lift mute gate that ramps loop loss for authentic reggae "chk!" cutoffs
     * - Subtle pick-scrape attack transient
     */
    private fun renderPluckedString(
        buf: FloatArray,
        start: Int,
        patch: ReggaeSkankPatch,
        hz: Double,
        sr: Int,
        rng: Random,
        velNorm: Double,
        noteDecay: Double,
        voiceGain: Double,
        checkCancelled: () -> Unit
    ) {
        val exactPeriod = (sr / hz).coerceIn(8.0, sr / 40.0)
        // Rate-invariant loop damping & stiffness dispersion calibrated against 48 kHz reference.
        val refCutHz = when (patch.style) {
            ReggaeSkankStyle.CLAV_D6 -> 7200.0 + patch.brightness * 9000.0
            ReggaeSkankStyle.TELE_QUACK -> 6500.0 + patch.brightness * 8200.0
            ReggaeSkankStyle.MUTED_SCRATCH -> 2200.0 + patch.brightness * 2800.0
            ReggaeSkankStyle.NYABINGHI -> 4200.0 + patch.brightness * 5600.0
            else -> 5400.0 + patch.brightness * 7000.0
        }
        var loopDampBase = exp(-TWO_PI * refCutHz / sr).coerceIn(0.06, 0.72)
        val baseStiff = when (patch.style) {
            ReggaeSkankStyle.CLAV_D6 -> 0.16
            ReggaeSkankStyle.NYABINGHI -> 0.07
            ReggaeSkankStyle.MUTED_SCRATCH -> 0.05
            else -> 0.12
        }
        val rateRatio = 48_000.0 / sr.toDouble()
        var stiffAp = (baseStiff * rateRatio).coerceIn(0.0, 0.35)
        // Ensure filter phase delay leaves at least 5.0 samples in the delay line even at 16 kHz E6.
        var lpDelay = loopDampBase / (1.0 - loopDampBase)
        var apDelay = (1.0 + stiffAp) / (1.0 - stiffAp)
        if (lpDelay + apDelay > exactPeriod - 5.0) {
            val budget = (exactPeriod - 6.0).coerceAtLeast(0.5)
            val scale = (budget / (lpDelay + apDelay)).coerceIn(0.0, 1.0)
            stiffAp = (stiffAp * scale).coerceIn(0.0, 0.35)
            loopDampBase = (loopDampBase * scale).coerceIn(0.04, 0.65)
            lpDelay = loopDampBase / (1.0 - loopDampBase)
            apDelay = (1.0 + stiffAp) / (1.0 - stiffAp)
        }
        val delaySamples = (exactPeriod - lpDelay - apDelay).coerceIn(5.0, sr / 40.0)
        val bufLen = delaySamples.toInt() + 6
        val line = DoubleArray(bufLen)

        // Pick position along the string (smaller = brighter, sharper bridge snap)
        val pickPos = when (patch.style) {
            ReggaeSkankStyle.CLAV_D6 -> 0.095
            ReggaeSkankStyle.TELE_QUACK -> 0.13
            ReggaeSkankStyle.MUTED_SCRATCH -> 0.24
            ReggaeSkankStyle.NYABINGHI -> 0.28
            else -> 0.16
        }
        val pickDelay = (delaySamples * pickPos).toInt().coerceIn(1, bufLen - 2)
        val excitLen = delaySamples.toInt().coerceIn(6, bufLen - 1)
        val rawNoise = DoubleArray(excitLen) { rng.nextDouble() * 2.0 - 1.0 }
        // Gentle velocity-dependent LP shaping on the pick burst (rate-invariant)
        var preLp = 0.0
        val excitCutHz = (1600.0 + 7200.0 * patch.brightness * velNorm).coerceIn(800.0, sr * 0.42)
        val excitLp = (1.0 - exp(-TWO_PI * excitCutHz / sr)).coerceIn(0.05, 0.92)
        for (i in 0 until excitLen) {
            preLp += (rawNoise[i] - preLp) * excitLp
            val comb = if (i >= pickDelay) preLp - rawNoise[i - pickDelay] * 0.72 else preLp
            // Add subtle stiff-string fundamental impulse for Clavinet/Strat body
            val impulse = sin(TWO_PI * i / excitLen) * (if (patch.style == ReggaeSkankStyle.CLAV_D6) 0.42 else 0.28)
            line[i] = (comb * 0.78 + impulse) * (0.85 + 0.30 * velNorm)
        }

        // Loop gain set for target T60 using the exact compensated period (rate-invariant).
        val baseFeedback = exp(-6.9078 / (noteDecay * sr / exactPeriod).coerceAtLeast(1.0))
            .coerceIn(0.75, 0.9965)
        val muteTimeSec = noteDecay * when (patch.style) {
            ReggaeSkankStyle.MUTED_SCRATCH -> 0.34
            ReggaeSkankStyle.CLAV_D6 -> 0.58
            ReggaeSkankStyle.NYABINGHI -> 0.78
            else -> 0.64
        }
        val muteSample = (muteTimeSec * sr).toInt()
        val maxLen = minOf(buf.size - start, (noteDecay * 4.4 * sr).toInt().coerceAtLeast(256))
        val scratchDecay = if (patch.style == ReggaeSkankStyle.MUTED_SCRATCH) 0.017 else 0.0085
        val scratchGain = when (patch.style) {
            ReggaeSkankStyle.MUTED_SCRATCH -> 0.48
            ReggaeSkankStyle.STRAT_CHOP, ReggaeSkankStyle.TELE_QUACK -> 0.16
            ReggaeSkankStyle.CLAV_D6 -> 0.18
            ReggaeSkankStyle.NYABINGHI -> 0.12
            else -> 0.11
        }
        val scrapeLp = exp(-TWO_PI * 5300.0 / sr)
        var writePos = (excitLen + 1) % bufLen
        var lpState = 0.0
        var apState = 0.0
        var scrapeState = 0.0
        // Subtle tension pitch chirp on hard upstrokes (string pulled sharp briefly at attack).
        val chirpCents = (if (patch.style == ReggaeSkankStyle.MUTED_SCRATCH) 26.0 else 18.0) * velNorm

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val chirpMul = 2.0.pow(-(chirpCents * exp(-t / 0.017)) / 1200.0)
            // Scale total exact period so attack pitch chirp stays accurate on damped high notes.
            val instDelay = (exactPeriod * chirpMul - lpDelay - apDelay).coerceIn(5.0, (bufLen - 2).toDouble())
            val readPos = writePos - instDelay
            var rIdx = readPos.toInt()
            if (readPos < 0.0) rIdx -= 1
            val frac = readPos - rIdx
            val i0 = ((rIdx % bufLen) + bufLen) % bufLen
            val i1 = (i0 + 1) % bufLen
            val delayed = line[i0] + (line[i1] - line[i0]) * frac

            // Mute via controlled feedback loss + gentle damping (avoids huge pitch droop on high frets).
            val muteFactor = if (i > muteSample) {
                ((i - muteSample).toDouble() / (sr * 0.032).coerceAtLeast(16.0)).coerceIn(0.0, 1.0)
            } else 0.0
            val damp = (loopDampBase + muteFactor * 0.09).coerceIn(0.04, 0.76)
            val fb = baseFeedback * (1.0 - muteFactor * 0.30)

            lpState += (delayed - lpState) * (1.0 - damp)
            val dispOut = -stiffAp * lpState + apState
            apState = lpState + stiffAp * dispOut
            val next = if (dispOut.isFinite()) dispOut * fb else 0.0
            line[writePos] = next
            writePos = (writePos + 1) % bufLen

            val nWhite = rng.nextDouble() * 2.0 - 1.0
            scrapeState = scrapeState * scrapeLp + nWhite * (1.0 - scrapeLp)
            val scrape = (nWhite - scrapeState) * exp(-t / scratchDecay) * scratchGain

            buf[start + i] += ((delayed + scrape) * voiceGain * 0.92).toFloat()
        }
    }

    /**
     * Dedicated physical/tonal synthesis for keyboard & horn skank voices:
     * B3 tonewheel organ, stretched-partial upright piano, brass horn stab,
     * plastic-reed melodica, 90s digital FM organ, and warm dub sub-chord.
     */
    private fun renderTonalVoice(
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
        val phase0 = rng.nextDouble() * TWO_PI
        val phase1 = rng.nextDouble() * TWO_PI
        val phase2 = rng.nextDouble() * TWO_PI
        val bright = patch.brightness.toDouble()
        val attackSec = when (patch.style) {
            ReggaeSkankStyle.HORN_STAB -> 0.012
            ReggaeSkankStyle.MELODICA -> 0.016
            ReggaeSkankStyle.ORGAN_BUBBLE, ReggaeSkankStyle.DIGITAL_90S -> 0.0020
            else -> 0.0014
        }
        val noiseDecay = when (patch.style) {
            ReggaeSkankStyle.HORN_STAB -> 0.036
            ReggaeSkankStyle.MELODICA -> 0.048
            ReggaeSkankStyle.ORGAN_BUBBLE -> 0.007
            else -> 0.010
        }
        val noiseGain = when (patch.style) {
            ReggaeSkankStyle.HORN_STAB -> 0.16
            ReggaeSkankStyle.MELODICA -> 0.11
            ReggaeSkankStyle.ORGAN_BUBBLE -> 0.12
            else -> 0.06
        }
        val scoopCents = if (patch.style == ReggaeSkankStyle.HORN_STAB) -32.0 - rng.nextDouble() * 18.0 else 0.0
        val maxLen = minOf(buf.size - start, (noteDecay * 4.8 * sr).toInt().coerceAtLeast(256))
        val breathLp = exp(-TWO_PI * 3900.0 / sr)
        var breathState = 0.0
        // Upright piano inharmonicity coefficient scales slightly with register.
        val pianoB = (0.00028 * (hz / 261.63).pow(0.8)).coerceIn(0.00018, 0.0016)
        // Track integrated phase for pitch scoop/vibrato accuracy.
        var phi = phase0
        var phi2 = phase1
        var phi3 = phase2
        // Precompute piano harmonic arrays & horn weights outside the sample loop.
        val pianoCount = 8
        val pianoStretch = DoubleArray(pianoCount) { k -> sqrt(1.0 + pianoB * (k + 1) * (k + 1)) }
        val pianoBaseW = DoubleArray(pianoCount) { k -> (1.0 / (k + 1).toDouble().pow(0.95)) * bright.pow(k * 0.16) }
        val pianoDampStep = DoubleArray(pianoCount) { k -> exp(-dt * k * (1.7 - 0.8 * bright) / noteDecay.coerceAtLeast(0.05)) }
        val pianoEnv = DoubleArray(pianoCount) { 1.0 }
        val brassBright = 0.76 + 0.28 * ((hz - 220.0) / 360.0).coerceIn(0.0, 1.0)
        val sawWeights = DoubleArray(10) { k -> (if ((k + 1) % 2 == 1) 1.0 else -1.0) / (k + 1) }

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i * dt
            val atk = if (t < attackSec) t / attackSec else 1.0
            val gate = when (patch.style) {
                ReggaeSkankStyle.ORGAN_BUBBLE -> if (t < noteDecay * 0.78) 1.0 else exp(-(t - noteDecay * 0.78) / 0.018)
                ReggaeSkankStyle.PIANO_BANG -> if (t < noteDecay * 0.85) 1.0 else exp(-(t - noteDecay * 0.85) / 0.026)
                else -> 1.0
            }
            val envDecay = gate * exp(-t / noteDecay)
            if (t > attackSec && envDecay < 1e-4) break
            val amp = atk * envDecay

            val falloff = if (patch.style == ReggaeSkankStyle.HORN_STAB && patch.decayMs < 240f && t > noteDecay * 0.65) {
                val drop = ((t - noteDecay * 0.65) / 0.09).coerceIn(0.0, 1.0)
                2.0.pow((-38.0 * drop * drop) / 1200.0)
            } else 1.0
            val scoop = if (scoopCents != 0.0) 2.0.pow((scoopCents * exp(-t / 0.016)) / 1200.0) else 1.0
            val vib = if (patch.style == ReggaeSkankStyle.MELODICA || patch.style == ReggaeSkankStyle.HORN_STAB) {
                val depth = if (patch.style == ReggaeSkankStyle.MELODICA) 0.0058 else 0.0038
                1.0 + sin(TWO_PI * 5.4 * t) * depth * (t / 0.14).coerceAtMost(1.0)
            } else 1.0
            val instHz = hz * scoop * falloff * vib
            phi += TWO_PI * instHz * dt
            phi2 += TWO_PI * instHz * 1.0028 * dt
            phi3 += TWO_PI * instHz * 0.9972 * dt

            val sample = when (patch.style) {
                ReggaeSkankStyle.ORGAN_BUBBLE -> {
                    // Real B3 9-drawbar balance with upper foldback (< 5.2 kHz) + 3rd-harmonic percussion + leakage
                    val fb6 = if (instHz * 6.0 < 5200.0) 1.0 else 0.0
                    val fb8 = if (instHz * 8.0 < 5200.0) 1.0 else 0.0
                    val perc = exp(-t / 0.036) * sin(phi * 3.0) * (0.34 + 0.25 * bright)
                    val leakage = sin(phi * 1.498) * 0.04 + sin(phi * 5.0) * 0.025
                    val drawbars =
                        sin(phi) * 0.86 +
                            sin(phi * 2.0) * 0.74 +
                            sin(phi * 3.0) * 0.44 * bright +
                            sin(phi * 4.0) * 0.30 * bright +
                            sin(phi * 6.0) * 0.15 * bright * fb6 +
                            sin(phi * 8.0) * 0.08 * bright * fb8
                    (drawbars * 0.44 + perc + leakage)
                }

                ReggaeSkankStyle.PIANO_BANG -> {
                    // 3 unison strings with stretched inharmonic partials + felt/wood hammer thump
                    val hammer = if (instHz * 5.2 < nyquist) {
                        exp(-t / 0.013) * sin(phi * 5.2) * (0.20 + 0.22 * velNorm * bright)
                    } else 0.0
                    var sum = 0.0
                    for (k in 0 until pianoCount) {
                        val h = k + 1
                        val stretch = pianoStretch[k]
                        val fh = instHz * h * stretch
                        if (fh >= nyquist) break
                        val w = pianoBaseW[k] * pianoEnv[k]
                        pianoEnv[k] *= pianoDampStep[k]
                        val s = (sin(phi * h * stretch) + sin(phi2 * h * stretch) + sin(phi3 * h * stretch)) * (1.0 / 3.0)
                        sum += s * w
                    }
                    sum * 0.62 + hammer
                }

                ReggaeSkankStyle.HORN_STAB -> {
                    val flare = (0.45 + 0.55 * bright * velNorm) * brassBright * (0.55 + 0.55 * exp(-t / 0.045))
                    val b1 = bandlimitedSaw(instHz, phi, nyquist, sawWeights, flare.coerceIn(0.25, 1.0))
                    val b2 = bandlimitedSaw(instHz * 1.0028, phi2, nyquist, sawWeights, (flare * 0.92).coerceIn(0.25, 1.0))
                    (b1 + b2) * 0.52 * (0.76 + 0.34 * exp(-t / 0.038))
                }

                ReggaeSkankStyle.MELODICA -> {
                    val reed =
                        sin(phi) * 0.76 +
                            sin(phi * 2.0) * 0.30 * bright +
                            sin(phi * 3.0) * 0.54 * bright +
                            sin(phi * 4.0) * 0.16 * bright +
                            sin(phi * 5.0) * 0.24 * bright +
                            sin(phi * 7.0) * 0.10 * bright
                    reed * 0.58
                }

                ReggaeSkankStyle.DIGITAL_90S -> {
                    // Glassy TX81Z/DX 4-op-style stab: feedback mod + detuned pair + sub
                    val modIdx = (2.8 * bright) * exp(-t / (noteDecay * 0.48)) + 0.30
                    val opA = sin(phi + modIdx * sin(phi * 2.0 + 0.35 * sin(phi * 4.0)))
                    val opB = sin(phi2 + (modIdx * 0.6) * sin(phi2 * 3.0))
                    val sub = sin(phi * 0.5) * 0.24
                    (opA * 0.54 + opB * 0.32 + sub)
                }

                else -> {
                    // Warm dub sub-chord (vintage Rhodes-meets-organ pad)
                    val body = sin(phi) * 0.90 + sin(phi * 2.0) * 0.38 * bright + sin(phi * 3.0) * 0.16 * bright
                    val tine = sin(phi * 4.0) * 0.14 * bright * exp(-t / 0.055)
                    val warmDetune = sin(phi3) * 0.18
                    (body * 0.56 + tine + warmDetune)
                }
            }

            val nWhite = rng.nextDouble() * 2.0 - 1.0
            breathState = breathState * breathLp + nWhite * (1.0 - breathLp)
            val chiff = (nWhite - breathState) * exp(-t / noiseDecay) * noiseGain

            buf[start + i] += ((sample + chiff) * amp * voiceGain).toFloat()
        }
    }

    private fun bandlimitedSaw(
        hz: Double,
        p: Double,
        nyquist: Double,
        weights: DoubleArray,
        bright: Double
    ): Double {
        var sum = 0.0
        var tilt = 1.0
        val step = bright.pow(0.26)
        for (k in weights.indices) {
            if (hz * (k + 1) >= nyquist) break
            sum += weights[k] * sin(p * (k + 1)) * tilt
            tilt *= step
        }
        return sum * 0.72
    }

    private fun applyBandPeak(
        buf: FloatArray,
        sr: Int,
        freqHz: Double,
        q: Double,
        gain: Double,
        checkCancelled: () -> Unit
    ) {
        val c = freqHz.coerceIn(120.0, sr * 0.36)
        val f = (2.0 * sin(PI * c / sr)).coerceIn(0.01, 0.92)
        val damp = (1.0 / q.coerceIn(0.6, 5.0)).coerceIn(0.18, 1.0)
        var low = 0.0
        var band = 0.0
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = buf[i].toDouble()
            low += f * band
            val high = x - low - damp * band
            band += f * high
            buf[i] = (x + band * gain).toFloat()
        }
    }

    private fun applyCombNotch(buf: FloatArray, sr: Int, mix: Float, delayMs: Double, checkCancelled: () -> Unit) {
        val d = (sr * delayMs / 1000.0).toInt().coerceIn(8, 512)
        val wet = (0.35 + 0.50 * mix).coerceIn(0.0, 0.88)
        val copy = buf.copyOf()
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val delayed = if (i >= d) copy[i - d] else 0f
            buf[i] = (copy[i] * (1.0 - wet * 0.45) - delayed * wet * 0.55).toFloat()
        }
    }

    private fun applyPhaser(buf: FloatArray, sr: Int, mix: Float, checkCancelled: () -> Unit) {
        val wet = (0.30 + 0.54 * mix).coerceIn(0.0, 0.85)
        val z = DoubleArray(4)
        var fb = 0.0
        val rate = 0.85 + mix * 1.25
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val sweep = (420.0 + 1950.0 * (0.5 + 0.5 * sin(TWO_PI * rate * t + 0.4))).coerceIn(80.0, sr * 0.42)
            val tw = tan(PI * sweep / sr)
            val k = (tw - 1.0) / (tw + 1.0)
            val dry = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            var x = dry + fb * 0.44
            for (s in 0 until 4) {
                val y = k * x + z[s]
                z[s] = x - k * y
                x = y
            }
            if (x.isFinite()) {
                fb = x.coerceIn(-2.0, 2.0)
                buf[i] = (dry * (1.0 - wet * 0.5) + x * wet * 0.5).toFloat()
            } else {
                fb = 0.0
                z.fill(0.0)
                buf[i] = 0f
            }
        }
    }

    private fun applyAutoWah(buf: FloatArray, sr: Int, mix: Float, baseTone: Double, checkCancelled: () -> Unit) {
        val wet = (0.42 + 0.52 * mix).coerceIn(0.0, 0.94)
        var low = 0.0
        var band = 0.0
        var env = 0.0
        val q = (0.20 + (1.0 - mix) * 0.24).coerceIn(0.16, 0.55)
        val atkCoef = exp(-1.0 / (sr * 0.00022))
        val relCoef = exp(-1.0 / (sr * 0.021))
        val minHz = 360.0
        val maxHz = baseTone.coerceIn(700.0, sr * 0.34)
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = buf[i].toDouble()
            val a = abs(x)
            env = if (a > env) env * atkCoef + a * (1.0 - atkCoef) else env * relCoef + a * (1.0 - relCoef)
            val cutoff = (minHz + (maxHz - minHz) * (env * 2.9).coerceIn(0.0, 1.0)).coerceIn(220.0, sr * 0.36)
            val f = (2.0 * sin(PI * cutoff / sr)).coerceIn(0.01, 0.92)
            low += f * band
            val high = x - low - q * band
            band += f * high
            buf[i] = (x * (1.0 - wet) + band * wet * 1.48).toFloat()
        }
    }

    /**
     * Dispersive vintage spring reverb tank: 4 cascaded all-pass diffusers create
     * the metallic chirp/boing characteristic of a Fender/King Tubby spring tank.
     */
    private fun applySpringTank(buf: FloatArray, sr: Int, mix: Float, checkCancelled: () -> Unit) {
        if (mix <= 0.02f) return
        val wet = (0.20 + 0.44 * mix).coerceIn(0.0, 0.65)
        val apDelaysMs = doubleArrayOf(3.1, 4.7, 6.3, 8.9)
        val apLines = Array(apDelaysMs.size) { k -> FloatArray((sr * apDelaysMs[k] / 1000.0).toInt().coerceAtLeast(16)) }
        val apPos = IntArray(apDelaysMs.size)
        val delaysMs = doubleArrayOf(27.3, 39.1, 53.7, 71.2)
        val feedbacks = doubleArrayOf(0.48, 0.43, 0.40, 0.34)
        val lines = Array(delaysMs.size) { k -> FloatArray((sr * delaysMs[k] / 1000.0).toInt().coerceAtLeast(32)) }
        val pos = IntArray(delaysMs.size)
        val lp = DoubleArray(delaysMs.size)
        val springLp = exp(-TWO_PI * 7200.0 / sr)
        val apCoef = 0.62

        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val dry = buf[i].toDouble()
            // Chirp diffusion stage
            var diffused = dry
            for (a in apLines.indices) {
                val line = apLines[a]
                val p = apPos[a]
                val rd = line[p].toDouble()
                val out = -apCoef * diffused + rd
                line[p] = (diffused + apCoef * out).toFloat()
                apPos[a] = (p + 1) % line.size
                diffused = out
            }
            // Feedback spring tank
            var rev = 0.0
            for (k in lines.indices) {
                val line = lines[k]
                val p = pos[k]
                val rd = line[p].toDouble()
                lp[k] = lp[k] * springLp + rd * (1.0 - springLp)
                line[p] = (diffused * 0.34 + lp[k] * feedbacks[k]).toFloat()
                pos[k] = (p + 1) % line.size
                rev += rd * (if (k % 2 == 0) 1.0 else -0.78)
            }
            buf[i] = (dry * (1.0 - wet * 0.30) + rev * wet * 0.44).toFloat()
        }
    }

    /**
     * Multi-head Space-Echo style tape delay (slap head + main dotted-8th head) with
     * separate delay line (proper wet/feedback separation), wow/flutter, band-limiting, and saturation.
     */
    private fun applyTapeEcho(buf: FloatArray, sr: Int, bpm: Int, mix: Float, checkCancelled: () -> Unit) {
        if (mix <= 0.02f) return
        val baseDelaySec = (60.0 / bpm * 0.75).coerceIn(0.18, 0.62)
        val baseDelay = (baseDelaySec * sr).toInt().coerceIn(256, buf.size)
        val slapDelay = (baseDelay / 3).coerceIn(128, baseDelay)
        val feedback = (0.36 + 0.24 * mix).coerceIn(0.25, 0.58)
        val wet = (0.30 + 0.38 * mix).coerceIn(0.20, 0.68)
        val flutterDepth = (sr * 0.00065).coerceAtLeast(1.0)
        val tapeLp = exp(-TWO_PI * 4200.0 / sr)
        val tapeHp = exp(-TWO_PI * 185.0 / sr)
        var lp = 0.0
        var hpX = 0.0
        var hpY = 0.0
        val delayLine = FloatArray(buf.size)
        for (i in 0 until buf.size) {
            if ((i and 4095) == 0) checkCancelled()
            val dry = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            val mod = sin(TWO_PI * 1.85 * (i.toDouble() / sr)) * flutterDepth
            val readMain = i - baseDelay + mod
            val readSlap = i - slapDelay + mod * 0.5
            var rawEcho = 0.0
            if (readMain >= 0.0 && readMain < delayLine.size - 1.0) {
                val i0 = readMain.toInt()
                val frac = (readMain - i0).toDouble()
                rawEcho += delayLine[i0] + (delayLine[i0 + 1] - delayLine[i0]) * frac
            }
            if (readSlap >= 0.0 && readSlap < delayLine.size - 1.0) {
                val j0 = readSlap.toInt()
                val frac = (readSlap - j0).toDouble()
                rawEcho += (delayLine[j0] + (delayLine[j0 + 1] - delayLine[j0]) * frac) * 0.26
            }
            // Tape band-limiting: warm LP + subtle HP so repeats thin out like real oxide tape
            lp = lp * tapeLp + rawEcho * (1.0 - tapeLp)
            val hp = lp - hpX + tapeHp * hpY
            hpX = lp
            hpY = hp
            val echo = if (hp.isFinite()) tanh(hp * 1.32) else 0.0
            val fbWrite = dry + echo * feedback
            delayLine[i] = if (fbWrite.isFinite()) fbWrite.toFloat() else 0f
            val mixed = dry + echo * wet
            buf[i] = if (mixed.isFinite()) mixed.toFloat() else 0f
        }
    }

    /**
     * Dual AM + Doppler PM rotary speaker approximation for the Hammond B3 bubble skank.
     */
    private fun applyRotaryLeslie(buf: FloatArray, sr: Int, mix: Float, checkCancelled: () -> Unit) {
        if (mix <= 0.02f) return
        val maxDelay = (sr * 0.009).toInt().coerceAtLeast(24)
        val base = buf.copyOf()
        val depth = (0.20f + 0.42f * mix).coerceIn(0f, 0.65f)
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val lfo = sin(TWO_PI * 6.6 * t)
            val d = maxDelay * (0.45 + 0.34 * lfo)
            val read = i - d
            val doppler = if (read >= 0.0 && read < base.size - 1.0) {
                val i0 = read.toInt()
                val frac = (read - i0).toFloat()
                val s0 = base[i0]
                s0 + (base[i0 + 1] - s0) * frac
            } else 0f
            val am = (1.0f - depth * 0.24f) + depth * 0.24f * lfo.toFloat()
            buf[i] = (base[i] * (1.0f - depth * 0.38f) + doppler * depth * 0.48f) * am
        }
    }

    private fun applyHighPass(buf: FloatArray, sr: Int, cutoffHz: Double, checkCancelled: () -> Unit) {
        val c = cutoffHz.coerceIn(40.0, 600.0)
        val a = exp(-TWO_PI * c / sr)
        var prevX = 0.0
        var prevY = 0.0
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = buf[i].toDouble()
            val y = a * (prevY + x - prevX)
            prevX = x
            prevY = y
            buf[i] = if (y.isFinite()) y.toFloat() else 0f
        }
    }

    private fun applyLowPassTone(buf: FloatArray, sr: Int, cutoffHz: Double, resonance: Double, checkCancelled: () -> Unit) {
        val c = cutoffHz.coerceIn(220.0, sr * 0.44)
        val f = (2.0 * sin(PI * c / sr)).coerceIn(0.01, 0.95)
        val q = (1.0 - resonance.coerceIn(0.0, 0.85)).coerceIn(0.18, 1.0)
        var low = 0.0
        var band = 0.0
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = buf[i].toDouble()
            low += f * band
            val high = x - low - q * band
            band += f * high
            buf[i] = if (low.isFinite()) low.toFloat() else 0f
        }
    }
}
