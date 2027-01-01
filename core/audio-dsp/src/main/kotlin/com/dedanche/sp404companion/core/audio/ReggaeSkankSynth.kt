package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 4 dry reggae skank instruments selectable from the `[SK]` `GENRE` picker.
 * Each roll generates 16 dry chord pads with varied voicings & articulations
 * (chop, muted, double, wide, bright, soft, tight, downstroke) for one instrument.
 */
enum class ReggaeSkankStyle(
    val shortLabel: String,
    val displayName: String,
    val defaultDecayMs: Float,
    val defaultToneHz: Float,
    val defaultDrive: Float,
    val defaultBrightness: Float,
    val defaultStrumMs: Float,
    val defaultDetune: Float
) {
    STRAT_CHOP("GTR", "Guitar", 105f, 3800f, 0.14f, 0.78f, 7.5f, 2.5f),
    PIANO_BANG("PNO", "Piano", 165f, 3900f, 0.16f, 0.80f, 3.4f, 9.0f),
    ORGAN_BUBBLE("ORG", "Organ", 135f, 3300f, 0.14f, 0.74f, 2.2f, 4.0f),
    NYABINGHI("NYAB", "Nyabinghi", 145f, 2650f, 0.10f, 0.64f, 11.5f, 4.5f)
}

enum class ReggaeSkankGenre(
    val shortLabel: String,
    val label: String,
    val style: ReggaeSkankStyle?
) {
    ANY("Any", "Any Instrument", null),
    GUITAR("Guitar", "Reggae Guitar", ReggaeSkankStyle.STRAT_CHOP),
    PIANO("Piano", "Upright Piano", ReggaeSkankStyle.PIANO_BANG),
    ORGAN("Organ", "Hammond B3 Organ", ReggaeSkankStyle.ORGAN_BUBBLE),
    NYABINGHI("Nyabinghi", "Nyabinghi Pluck", ReggaeSkankStyle.NYABINGHI);

    fun suggestedBpm(): Int = ReggaeSkankSynth.BPM
}

enum class ReggaeSkankArticulation(
    val shortLabel: String,
    val label: String
) {
    CHOP("CHOP", "Chop"),
    MUTED("MUTE", "Muted"),
    DOUBLE("2CHK", "Double"),
    WIDE("WIDE", "Wide"),
    BRIGHT("BRGT", "Bright"),
    SOFT("SOFT", "Soft"),
    TIGHT("TGHT", "Tight"),
    DOWN("DOWN", "Down")
}

data class ReggaeSkankPatch(
    val style: ReggaeSkankStyle = ReggaeSkankStyle.STRAT_CHOP,
    val articulation: ReggaeSkankArticulation = ReggaeSkankArticulation.CHOP,
    val rootMidi: Int = 60,
    val voicing: Int = 0,
    val inversion: Int = 0,
    val strumMs: Float = style.defaultStrumMs,
    val decayMs: Float = style.defaultDecayMs,
    val toneHz: Float = style.defaultToneHz,
    val drive: Float = style.defaultDrive,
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
            detuneCents = finite(detuneCents, style.defaultDetune, 0f, 28f),
            brightness = finite(brightness, style.defaultBrightness, 0.05f, 1f),
            level = finite(level, 0.92f, 0.08f, 1f),
            bpm = bpm.coerceIn(60, 160)
        )
    }

    fun formattedName(): String =
        "${articulation.shortLabel} ${Sub808Synth.noteName(rootMidi)}${ReggaeSkankSynth.VOICING_NAMES.getOrElse(voicing) { "MIN" }}"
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

    fun resolveGenre(genre: ReggaeSkankGenre, random: Random): ReggaeSkankGenre {
        if (genre != ReggaeSkankGenre.ANY) return genre
        val concrete = ReggaeSkankGenre.entries.filter { it.style != null }
        return concrete[random.nextInt(concrete.size)]
    }

    fun chordNotesHz(patch: ReggaeSkankPatch): DoubleArray {
        val base = VOICING_INTERVALS[patch.voicing.coerceIn(0, VOICING_INTERVALS.lastIndex)]
        val upperStrings = patch.style == ReggaeSkankStyle.STRAT_CHOP ||
            patch.style == ReggaeSkankStyle.NYABINGHI
        val liftWhole = upperStrings && patch.voicing == 6 && patch.rootMidi < 55
        val notes = IntArray(base.size) { i ->
            val raw = patch.rootMidi + base[i]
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
        val effectiveUp = if (patch.articulation == ReggaeSkankArticulation.DOWN) false else patch.upstroke
        val ordered = if (effectiveUp) notes.reversedArray() else notes
        return DoubleArray(ordered.size) { i ->
            440.0 * 2.0.pow((ordered[i] - 69) / 12.0)
        }
    }

    /**
     * Generates 16 dry skank variations for ONE instrument chosen via `genre`:
     * Row 1 (0..3):   Standard chops & bright/soft variations across 4 chords
     * Row 2 (4..7):   Muted chops & tight staccato across chords
     * Row 3 (8..11):  Double offbeat chops & downstrokes across chords
     * Row 4 (12..15): Wide strums & color extensions (7ths / sus / dub5) across chords
     */
    fun generateKit(
        genre: ReggaeSkankGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        activePadIndices: Set<Int> = emptySet(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val style = (genre.style ?: ReggaeSkankStyle.STRAT_CHOP)
        val scaleIntervals = scale.intervals.takeIf { it.isNotEmpty() } ?: intArrayOf(0, 2, 3, 5, 7, 8, 10)
        val rootClass = ((rootNote % 12) + 12) % 12
        val baseOctave = 60 + ((rootClass + 5) % 12 - 5)

        val articulationPlan = arrayOf(
            ReggaeSkankArticulation.CHOP, ReggaeSkankArticulation.CHOP, ReggaeSkankArticulation.BRIGHT, ReggaeSkankArticulation.SOFT,
            ReggaeSkankArticulation.MUTED, ReggaeSkankArticulation.MUTED, ReggaeSkankArticulation.TIGHT, ReggaeSkankArticulation.MUTED,
            ReggaeSkankArticulation.DOUBLE, ReggaeSkankArticulation.DOUBLE, ReggaeSkankArticulation.DOWN, ReggaeSkankArticulation.DOUBLE,
            ReggaeSkankArticulation.WIDE, ReggaeSkankArticulation.WIDE, ReggaeSkankArticulation.CHOP, ReggaeSkankArticulation.TIGHT
        )
        val altDegrees = intArrayOf(5, 2, 6, 1)
        val fourthDeg = altDegrees[random.nextInt(altDegrees.size)]
        val baseDegrees = intArrayOf(0, 3, 4, fourthDeg)
        val row4Extra = intArrayOf(0, 4, 2, 5)

        return List(16) { index ->
            checkCancelled()
            val row = index / 4
            val col = index % 4
            val art = articulationPlan[index]
            val degIdx = (if (row == 3) row4Extra[col] else baseDegrees[col]) % scaleIntervals.size
            val degSemi = scaleIntervals[degIdx]
            var rawRoot = baseOctave + degSemi
            while (rawRoot > 72) rawRoot -= 12
            while (rawRoot < 48) rawRoot += 12
            val thirdDeg = scaleIntervals[(degIdx + 2) % scaleIntervals.size] +
                if (degIdx + 2 >= scaleIntervals.size) 12 else 0
            val isMinor = (thirdDeg - degSemi) == 3

            val voicing = when {
                row == 3 && col == 2 -> 4 // SUS4
                row == 3 && col == 3 -> 5 // SUS2
                row == 3 && col == 1 -> 6 // DUB5
                row == 2 && col == 1 && random.nextBoolean() -> if (isMinor) 2 else 3
                random.nextFloat() < 0.35f -> if (isMinor) 2 else 3
                isMinor -> 0
                else -> 1
            }
            val seed = random.nextInt(1, Int.MAX_VALUE)
            val baseLevel = when (style) {
                ReggaeSkankStyle.STRAT_CHOP -> 0.94f
                ReggaeSkankStyle.PIANO_BANG -> 0.88f
                ReggaeSkankStyle.ORGAN_BUBBLE -> 0.86f
                ReggaeSkankStyle.NYABINGHI -> 0.92f
            }
            val patch = ReggaeSkankPatch(
                style = style,
                articulation = art,
                rootMidi = rawRoot,
                voicing = voicing,
                inversion = (col + row + random.nextInt(0, 2)) % 3,
                strumMs = (style.defaultStrumMs * (0.76f + random.nextFloat() * 0.48f)).coerceIn(0f, 20f),
                decayMs = (style.defaultDecayMs * (0.85f + random.nextFloat() * 0.32f)).coerceIn(36f, 650f),
                toneHz = (style.defaultToneHz * (0.86f + random.nextFloat() * 0.30f)).coerceIn(500f, 9200f),
                drive = (style.defaultDrive + (random.nextFloat() - 0.5f) * 0.12f).coerceIn(0f, 0.90f),
                detuneCents = (style.defaultDetune * (0.72f + random.nextFloat() * 0.56f)).coerceIn(0f, 24f),
                brightness = (style.defaultBrightness + (random.nextFloat() - 0.5f) * 0.14f).coerceIn(0.15f, 1f),
                level = if (art == ReggaeSkankArticulation.MUTED) (baseLevel + 0.04f).coerceAtMost(0.98f) else baseLevel,
                seed = seed,
                upstroke = art != ReggaeSkankArticulation.DOWN,
                bpm = BPM
            ).validated()

            KitPad(
                padIndex = index,
                name = patch.formattedName(),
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
        val art = patch.articulation
        // Derive effective dry articulation shaping without mutating stored knob values.
        val effDecayMs = when (art) {
            ReggaeSkankArticulation.MUTED -> (patch.decayMs * 0.50f).coerceIn(32f, 260f)
            ReggaeSkankArticulation.TIGHT -> (patch.decayMs * 0.66f).coerceIn(32f, 400f)
            ReggaeSkankArticulation.DOUBLE -> (patch.decayMs * 0.72f).coerceIn(36f, 420f)
            ReggaeSkankArticulation.WIDE -> (patch.decayMs * 1.38f).coerceIn(48f, 750f)
            else -> patch.decayMs
        }
        val effStrumMs = when (art) {
            ReggaeSkankArticulation.MUTED, ReggaeSkankArticulation.TIGHT -> (patch.strumMs * 0.62f).coerceIn(0f, 16f)
            ReggaeSkankArticulation.WIDE -> (patch.strumMs * 1.65f).coerceIn(0f, 22f)
            else -> patch.strumMs
        }
        val effBright = when (art) {
            ReggaeSkankArticulation.BRIGHT -> (patch.brightness * 1.18f).coerceIn(0.05f, 1f)
            ReggaeSkankArticulation.SOFT -> (patch.brightness * 0.76f).coerceIn(0.05f, 1f)
            ReggaeSkankArticulation.MUTED -> (patch.brightness * 0.84f).coerceIn(0.05f, 1f)
            else -> patch.brightness
        }
        val effToneHz = when (art) {
            ReggaeSkankArticulation.BRIGHT -> (patch.toneHz * 1.22f).coerceIn(400f, 9500f)
            ReggaeSkankArticulation.SOFT -> (patch.toneHz * 0.74f).coerceIn(400f, 9500f)
            ReggaeSkankArticulation.MUTED -> (patch.toneHz * 0.78f).coerceIn(400f, 9500f)
            else -> patch.toneHz
        }
        val effPatch = patch.copy(
            decayMs = effDecayMs,
            strumMs = effStrumMs,
            brightness = effBright,
            toneHz = effToneHz
        )

        val sr = sampleRate.coerceIn(16_000, 192_000)
        val dt = 1.0 / sr
        val freqs = chordNotesHz(effPatch)
        val rng = Random(effPatch.seed xor 0x5A17)
        val artVel = if (art == ReggaeSkankArticulation.SOFT) 0.78 else if (art == ReggaeSkankArticulation.BRIGHT) 1.06 else 1.0
        val velNorm = ((velocity.coerceIn(1, 127) / 127.0).pow(0.75) * artVel).coerceIn(0.05, 1.15)

        val isDouble = art == ReggaeSkankArticulation.DOUBLE
        val doubleGapSec = if (isDouble) (60.0 / effPatch.bpm * 0.25).coerceIn(0.085, 0.22) else 0.0
        val extraTailMs = (if (isDouble) doubleGapSec * 1000.0 + 120.0 else 70.0)
        val totalMs = (effDecayMs * 2.1 + extraTailMs).coerceIn(115.0, 1750.0)
        val totalFrames = (sr * totalMs / 1000.0).toInt().coerceIn(512, sr * 2)
        val buf = FloatArray(totalFrames)

        renderChordPass(buf, effPatch, freqs, sr, dt, rng, velNorm, startOffsetSec = 0.0, gain = 1.0, checkCancelled)
        if (isDouble) {
            renderChordPass(buf, effPatch, freqs, sr, dt, rng, velNorm * 0.84, startOffsetSec = doubleGapSec, gain = 0.64, checkCancelled)
        }

        // Dry instrument body / pickup resonance & speaker roll-off (zero echo/reverb/mod FX)
        when (effPatch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> {
                applyBandPeak(buf, sr, freqHz = 3100.0 + effPatch.brightness * 900.0, q = 1.6, gain = 0.42, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 480.0, q = 1.25, gain = -0.24, checkCancelled)
                applyLowPassTone(buf, sr, 5000.0 + effPatch.brightness * 650.0, resonance = 0.14, checkCancelled)
            }
            ReggaeSkankStyle.PIANO_BANG -> {
                applyBandPeak(buf, sr, freqHz = 210.0, q = 1.4, gain = 0.30, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 1280.0, q = 1.2, gain = 0.26, checkCancelled)
            }
            ReggaeSkankStyle.NYABINGHI -> {
                applyBandPeak(buf, sr, freqHz = 195.0, q = 2.4, gain = 0.45, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 520.0, q = 2.0, gain = 0.32, checkCancelled)
            }
            ReggaeSkankStyle.ORGAN_BUBBLE -> Unit
        }

        val hpfHz = when (effPatch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> if (art == ReggaeSkankArticulation.MUTED) 245.0 else 195.0
            ReggaeSkankStyle.NYABINGHI -> if (art == ReggaeSkankArticulation.MUTED) 210.0 else 165.0
            ReggaeSkankStyle.ORGAN_BUBBLE -> 145.0
            ReggaeSkankStyle.PIANO_BANG -> 125.0
        }
        applyHighPass(buf, sr, hpfHz, checkCancelled)

        val finalCutoff = (effPatch.toneHz * (0.65f + 0.65f * velNorm.toFloat())).toDouble()
            .coerceIn(320.0, sr * 0.44)
        applyLowPassTone(buf, sr, finalCutoff, resonance = if (art == ReggaeSkankArticulation.MUTED) 0.42 else 0.16, checkCancelled)

        val driveAmt = 1.0 + effPatch.drive * 3.6
        val driveNorm = tanh(driveAmt)
        val driveBias = 0.08 * effPatch.drive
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
            val asym = if (effPatch.drive > 0.01f) {
                (tanh(raw * driveAmt + driveBias) - driveBiasTanh) / driveNorm
            } else raw
            val rawDc = asym - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = asym; dcY = rawDc; rawDc
            } else {
                dcX = 0.0; dcY = 0.0; 0.0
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
            val scale = (0.90 * velNorm.coerceAtMost(1.0) * effPatch.level / peak).toFloat()
            for (i in buf.indices) buf[i] *= scale
        }
        return buf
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
        val useWaveguide = patch.style == ReggaeSkankStyle.STRAT_CHOP ||
            patch.style == ReggaeSkankStyle.NYABINGHI

        for (v in freqs.indices) {
            checkCancelled()
            val jitterMs = (rng.nextDouble() - 0.5) * 1.2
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
        val isMuted = patch.articulation == ReggaeSkankArticulation.MUTED
        val exactPeriod = (sr / hz).coerceIn(8.0, sr / 40.0)
        val refCutHz = when {
            isMuted -> 2200.0 + patch.brightness * 2800.0
            patch.style == ReggaeSkankStyle.NYABINGHI -> 4200.0 + patch.brightness * 5600.0
            else -> 5400.0 + patch.brightness * 7000.0
        }
        var loopDampBase = exp(-TWO_PI * refCutHz / sr).coerceIn(0.06, 0.72)
        val baseStiff = if (isMuted) 0.05 else if (patch.style == ReggaeSkankStyle.NYABINGHI) 0.07 else 0.12
        var stiffAp = (baseStiff * (48_000.0 / sr)).coerceIn(0.0, 0.35)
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

        val pickPos = when {
            isMuted -> 0.24
            patch.style == ReggaeSkankStyle.NYABINGHI -> 0.28
            else -> 0.16
        }
        val pickDelay = (delaySamples * pickPos).toInt().coerceIn(1, bufLen - 2)
        val excitLen = delaySamples.toInt().coerceIn(6, bufLen - 1)
        val rawNoise = DoubleArray(excitLen) { rng.nextDouble() * 2.0 - 1.0 }
        var preLp = 0.0
        val excitCutHz = (1600.0 + 7200.0 * patch.brightness * velNorm).coerceIn(800.0, sr * 0.42)
        val excitLp = (1.0 - exp(-TWO_PI * excitCutHz / sr)).coerceIn(0.05, 0.92)
        for (i in 0 until excitLen) {
            preLp += (rawNoise[i] - preLp) * excitLp
            val comb = if (i >= pickDelay) preLp - rawNoise[i - pickDelay] * 0.72 else preLp
            val impulse = sin(TWO_PI * i / excitLen) * 0.28
            line[i] = (comb * 0.78 + impulse) * (0.85 + 0.30 * velNorm)
        }

        val baseFeedback = exp(-6.9078 / (noteDecay * sr / exactPeriod).coerceAtLeast(1.0))
            .coerceIn(0.75, 0.9965)
        val muteRatio = when {
            isMuted -> 0.34
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.48
            patch.style == ReggaeSkankStyle.NYABINGHI -> 0.78
            else -> 0.64
        }
        val muteSample = (noteDecay * muteRatio * sr).toInt()
        val maxLen = minOf(buf.size - start, (noteDecay * 4.4 * sr).toInt().coerceAtLeast(256))
        val scratchDecay = if (isMuted) 0.017 else 0.0085
        val scratchGain = when {
            isMuted -> 0.44
            patch.style == ReggaeSkankStyle.NYABINGHI -> 0.12
            else -> 0.16
        }
        val scrapeLp = exp(-TWO_PI * 5300.0 / sr)
        var writePos = (excitLen + 1) % bufLen
        var lpState = 0.0
        var apState = 0.0
        var scrapeState = 0.0
        val chirpCents = (if (isMuted) 26.0 else 18.0) * velNorm

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val chirpMul = 2.0.pow(-(chirpCents * exp(-t / 0.017)) / 1200.0)
            val instDelay = (exactPeriod * chirpMul - lpDelay - apDelay).coerceIn(5.0, (bufLen - 2).toDouble())
            val readPos = writePos - instDelay
            var rIdx = readPos.toInt()
            if (readPos < 0.0) rIdx -= 1
            val frac = readPos - rIdx
            val i0 = ((rIdx % bufLen) + bufLen) % bufLen
            val i1 = (i0 + 1) % bufLen
            val delayed = line[i0] + (line[i1] - line[i0]) * frac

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
        val isMuted = patch.articulation == ReggaeSkankArticulation.MUTED
        var phi = rng.nextDouble() * TWO_PI
        var phi2 = rng.nextDouble() * TWO_PI
        var phi3 = rng.nextDouble() * TWO_PI
        val bright = patch.brightness.toDouble()
        val isOrgan = patch.style == ReggaeSkankStyle.ORGAN_BUBBLE
        val attackSec = if (isOrgan) 0.0020 else 0.0014
        val noiseDecay = if (isMuted) 0.015 else if (isOrgan) 0.007 else 0.010
        val noiseGain = if (isMuted) 0.22 else if (isOrgan) 0.12 else 0.06
        val maxLen = minOf(buf.size - start, (noteDecay * 4.8 * sr).toInt().coerceAtLeast(256))
        val breathLp = exp(-TWO_PI * 3900.0 / sr)
        var breathState = 0.0
        val pianoB = (0.00028 * (hz / 261.63).pow(0.8)).coerceIn(0.00018, 0.0016)
        val pianoCount = 8
        val pianoStretch = DoubleArray(pianoCount) { k -> sqrt(1.0 + pianoB * (k + 1) * (k + 1)) }
        val pianoBaseW = DoubleArray(pianoCount) { k -> (1.0 / (k + 1).toDouble().pow(0.95)) * bright.pow(k * 0.16) }
        val pianoDampStep = DoubleArray(pianoCount) { k -> exp(-dt * k * (1.7 - 0.8 * bright) / noteDecay.coerceAtLeast(0.05)) }
        val pianoEnv = DoubleArray(pianoCount) { 1.0 }
        val gateAt = noteDecay * when {
            isMuted -> 0.42
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.56
            isOrgan -> 0.78
            else -> 0.85
        }
        val gateTau = if (isMuted) 0.012 else if (isOrgan) 0.018 else 0.026

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i * dt
            val atk = if (t < attackSec) t / attackSec else 1.0
            val gate = if (t < gateAt) 1.0 else exp(-(t - gateAt) / gateTau)
            val envDecay = gate * exp(-t / noteDecay)
            if (t > attackSec && envDecay < 1e-4) break
            val amp = atk * envDecay

            phi += TWO_PI * hz * dt
            phi2 += TWO_PI * hz * 1.0028 * dt
            phi3 += TWO_PI * hz * 0.9972 * dt

            val sample = if (isOrgan) {
                val fb6 = if (hz * 6.0 < 5200.0 && hz * 6.0 < nyquist) 1.0 else 0.0
                val fb8 = if (hz * 8.0 < 5200.0 && hz * 8.0 < nyquist) 1.0 else 0.0
                val perc = if (hz * 3.0 < nyquist) exp(-t / 0.036) * sin(phi * 3.0) * (0.34 + 0.25 * bright) else 0.0
                val leakage = sin(phi * 1.498) * 0.04 + (if (hz * 5.0 < nyquist) sin(phi * 5.0) * 0.025 else 0.0)
                val drawbars =
                    sin(phi) * 0.86 +
                        sin(phi * 2.0) * 0.74 +
                        (if (hz * 3.0 < nyquist) sin(phi * 3.0) * 0.44 * bright else 0.0) +
                        (if (hz * 4.0 < nyquist) sin(phi * 4.0) * 0.30 * bright else 0.0) +
                        sin(phi * 6.0) * 0.15 * bright * fb6 +
                        sin(phi * 8.0) * 0.08 * bright * fb8
                drawbars * 0.44 + perc + leakage
            } else {
                val hammer = if (hz * 5.2 < nyquist) {
                    exp(-t / 0.013) * sin(phi * 5.2) * (0.20 + 0.22 * velNorm * bright)
                } else 0.0
                var sum = 0.0
                for (k in 0 until pianoCount) {
                    val h = k + 1
                    val stretch = pianoStretch[k]
                    val fh = hz * h * stretch
                    if (fh >= nyquist) break
                    val w = pianoBaseW[k] * pianoEnv[k]
                    pianoEnv[k] *= pianoDampStep[k]
                    val s = (sin(phi * h * stretch) + sin(phi2 * h * stretch) + sin(phi3 * h * stretch)) * (1.0 / 3.0)
                    sum += s * w
                }
                sum * 0.62 + hammer
            }

            val nWhite = rng.nextDouble() * 2.0 - 1.0
            breathState = breathState * breathLp + nWhite * (1.0 - breathLp)
            val chiff = (nWhite - breathState) * exp(-t / noiseDecay) * noiseGain

            buf[start + i] += ((sample + chiff) * amp * voiceGain).toFloat()
        }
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
            val x = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            low += f * band
            val high = x - low - damp * band
            band += f * high
            if (!low.isFinite() || !band.isFinite()) {
                low = 0.0; band = 0.0
            }
            buf[i] = (x + band * gain).toFloat()
        }
    }

    private fun applyHighPass(buf: FloatArray, sr: Int, cutoffHz: Double, checkCancelled: () -> Unit) {
        val c = cutoffHz.coerceIn(40.0, 600.0)
        val a = exp(-TWO_PI * c / sr)
        var prevX = 0.0
        var prevY = 0.0
        for (i in buf.indices) {
            if ((i and 4095) == 0) checkCancelled()
            val x = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            val y = a * (prevY + x - prevX)
            if (y.isFinite()) {
                prevX = x; prevY = y
                buf[i] = y.toFloat()
            } else {
                prevX = 0.0; prevY = 0.0
                buf[i] = 0f
            }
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
            val x = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            low += f * band
            val high = x - low - q * band
            band += f * high
            if (low.isFinite() && band.isFinite()) {
                buf[i] = low.toFloat()
            } else {
                low = 0.0; band = 0.0
                buf[i] = 0f
            }
        }
    }
}
