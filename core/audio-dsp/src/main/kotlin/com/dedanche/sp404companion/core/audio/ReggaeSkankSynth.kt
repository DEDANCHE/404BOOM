package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
    STRAT_CHOP("GTR", "Guitar", 105f, 3350f, 0.12f, 0.76f, 7.5f, 2.5f),
    PIANO_BANG("PNO", "Piano", 160f, 2250f, 0.18f, 0.60f, 3.4f, 8.5f),
    ORGAN_BUBBLE("ORG", "Organ", 135f, 2350f, 0.22f, 0.64f, 2.2f, 3.5f),
    NYABINGHI("NYAB", "Nyabinghi", 150f, 1580f, 0.08f, 0.46f, 11.5f, 4.0f)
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

    val VOICING_NAMES = listOf("MIN", "MAJ", "m7", "M7", "SUS4", "SUS2", "DUB5", "DOM7", "m6")
    private val VOICING_INTERVALS = arrayOf(
        intArrayOf(0, 3, 7),
        intArrayOf(0, 4, 7),
        intArrayOf(0, 3, 7, 10),
        intArrayOf(0, 4, 7, 11),
        intArrayOf(0, 5, 7),
        intArrayOf(0, 2, 7),
        intArrayOf(0, 7, 12),
        intArrayOf(0, 4, 7, 10),
        intArrayOf(0, 3, 7, 9)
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
                row == 3 && col == 0 -> if (isMinor) 8 else 7 // m6 or DOM7 color chord
                row == 3 && col == 1 -> 6 // DUB5
                row == 3 && col == 2 -> 4 // SUS4
                row == 3 && col == 3 -> 5 // SUS2
                col == 2 && !isMinor && random.nextFloat() < 0.45f -> 7 // V7 dominant rocksteady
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
            val rawPatch = ReggaeSkankPatch(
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
            val patch = ReggaeSkankCalibration.apply(rawPatch)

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
            ReggaeSkankArticulation.SOFT -> (patch.brightness * 0.62f).coerceIn(0.05f, 1f)
            ReggaeSkankArticulation.MUTED -> (patch.brightness * 0.80f).coerceIn(0.05f, 1f)
            else -> patch.brightness
        }
        val effToneHz = when (art) {
            ReggaeSkankArticulation.BRIGHT -> (patch.toneHz * 1.22f).coerceIn(400f, 9500f)
            ReggaeSkankArticulation.SOFT -> (patch.toneHz * 0.60f).coerceIn(400f, 9500f)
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
        // Jamaican swung 16th/offbeat gap (~0.275 beat) for organic "chik-CHAK" / organ bubble lilt.
        val doubleGapSec = if (isDouble) (60.0 / effPatch.bpm * 0.275).coerceIn(0.095, 0.24) else 0.0
        val extraTailMs = (if (isDouble) doubleGapSec * 1000.0 + 135.0 else 75.0)
        val totalMs = (effDecayMs * 2.15 + extraTailMs).coerceIn(120.0, 1800.0)
        val totalFrames = (sr * totalMs / 1000.0).toInt().coerceIn(512, sr * 2)
        val buf = FloatArray(totalFrames)

        if (isDouble && effPatch.style == ReggaeSkankStyle.ORGAN_BUBBLE) {
            // Classic reggae organ double-bubble: tight pickup hit into accented offbeat pop.
            val pickupPatch = effPatch.copy(
                decayMs = (effPatch.decayMs * 0.58f).coerceIn(32f, 260f),
                toneHz = (effPatch.toneHz * 0.88f).coerceIn(400f, 9500f)
            )
            val popPatch = effPatch.copy(upstroke = !effPatch.upstroke)
            renderChordPass(buf, pickupPatch, freqs, sr, dt, rng, velNorm * 0.82, startOffsetSec = 0.0, gain = 0.68, checkCancelled)
            renderChordPass(buf, popPatch, chordNotesHz(popPatch), sr, dt, rng, velNorm, startOffsetSec = doubleGapSec, gain = 1.0, checkCancelled)
        } else {
            renderChordPass(buf, effPatch, freqs, sr, dt, rng, velNorm, startOffsetSec = 0.0, gain = 1.0, checkCancelled)
            if (isDouble) {
                val secondPatch = effPatch.copy(
                    upstroke = !effPatch.upstroke,
                    decayMs = (effPatch.decayMs * 0.68f).coerceIn(32f, 340f),
                    toneHz = (effPatch.toneHz * 0.86f).coerceIn(400f, 9500f)
                )
                renderChordPass(buf, secondPatch, chordNotesHz(secondPatch), sr, dt, rng, velNorm * 0.84, startOffsetSec = doubleGapSec, gain = 0.64, checkCancelled)
            }
        }

        // Dry instrument body / pickup resonance calibrated to FreePats CC0 spectral medians (zero echo/reverb/mod FX)
        when (effPatch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> {
                // Calibrated to FreePats FSBS Clean (67% presence 1.2-3.5 kHz, <1% air >3.5 kHz, 1739 Hz centroid)
                applyBandPeak(buf, sr, freqHz = 2150.0 + effPatch.brightness * 650.0, q = 1.45, gain = 0.52, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 440.0, q = 1.35, gain = -0.28, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 1350.0, q = 1.6, gain = 0.22, checkCancelled)
            }
            ReggaeSkankStyle.PIANO_BANG -> {
                // Calibrated to FreePats Upright KW (96% mid 300-1200 Hz, 524 Hz centroid, <0.05% air)
                applyBandPeak(buf, sr, freqHz = 420.0, q = 1.25, gain = 0.34, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 960.0, q = 1.35, gain = 0.24, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 2400.0, q = 1.7, gain = 0.08, checkCancelled)
            }
            ReggaeSkankStyle.NYABINGHI -> {
                // Calibrated to FreePats Spanish Classical Nylon (61% low 100-300 Hz, 31% mid, 360 Hz centroid)
                applyBandPeak(buf, sr, freqHz = 165.0, q = 2.0, gain = 0.44, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 285.0, q = 1.85, gain = 0.36, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 620.0, q = 1.9, gain = 0.16, checkCancelled)
            }
            ReggaeSkankStyle.ORGAN_BUBBLE -> {
                // Calibrated to FreePats Drawbar/Percussive Organ (272-362 Hz centroid, dense low-mid core, 7.5-8.3 dB crest)
                applyBandPeak(buf, sr, freqHz = 280.0, q = 1.25, gain = 0.34, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 820.0, q = 1.4, gain = 0.20, checkCancelled)
                applyBandPeak(buf, sr, freqHz = 1650.0, q = 1.6, gain = 0.12, checkCancelled)
            }
        }

        val hpfHz = when (effPatch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> if (art == ReggaeSkankArticulation.MUTED) 245.0 else 195.0
            ReggaeSkankStyle.NYABINGHI -> if (art == ReggaeSkankArticulation.MUTED) 185.0 else 135.0
            ReggaeSkankStyle.ORGAN_BUBBLE -> 120.0
            ReggaeSkankStyle.PIANO_BANG -> 125.0
        }
        applyHighPass(buf, sr, hpfHz, checkCancelled)

        // Dry tube/preamp saturation BEFORE speaker/tone roll-off so drive harmonics stay smooth & natural.
        if (effPatch.drive > 0.01f) {
            val driveAmt = 1.0 + effPatch.drive * 3.4
            val driveNorm = tanh(driveAmt)
            val driveBias = 0.075 * effPatch.drive
            val driveBiasTanh = tanh(driveBias)
            for (i in buf.indices) {
                if ((i and 4095) == 0) checkCancelled()
                val raw = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
                val asym = (tanh(raw * driveAmt + driveBias) - driveBiasTanh) / driveNorm
                buf[i] = if (asym.isFinite()) asym.toFloat() else 0f
            }
        }

        val cabCapHz = when (effPatch.style) {
            ReggaeSkankStyle.STRAT_CHOP -> 3950.0 + effPatch.brightness * 650.0
            ReggaeSkankStyle.NYABINGHI -> 2400.0 + effPatch.brightness * 750.0
            ReggaeSkankStyle.ORGAN_BUBBLE -> 3550.0 + effPatch.brightness * 650.0
            ReggaeSkankStyle.PIANO_BANG -> 3700.0 + effPatch.brightness * 700.0
        }
        val finalCutoff = minOf(
            cabCapHz,
            (effPatch.toneHz * (0.65f + 0.65f * velNorm.toFloat())).toDouble()
        ).coerceIn(320.0, sr * 0.44)
        applyLowPassTone(buf, sr, finalCutoff, resonance = if (art == ReggaeSkankArticulation.MUTED) 0.42 else 0.16, checkCancelled)

        val dcCoef = exp(-TWO_PI * 26.0 / sr)
        var dcX = 0.0
        var dcY = 0.0
        var peak = 0.0
        val fadeIn = (sr * 0.0011).toInt().coerceAtLeast(1)
        val fadeOut = (sr * 0.009).toInt().coerceAtLeast(16)
        for (i in buf.indices) {
            if ((i and 2047) == 0) checkCancelled()
            val raw = buf[i].toDouble().let { if (it.isFinite()) it else 0.0 }
            val rawDc = raw - dcX + dcCoef * dcY
            val dc = if (rawDc.isFinite()) {
                dcX = raw; dcY = rawDc; rawDc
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
            // Calibrated register decay curve from FreePats CC0 D20 medians (independent of strum direction).
            val regScale = ReggaeSkankCalibration.registerDecayScale(patch.style, patch.articulation, hz)
            val noteDecay = decaySec * regScale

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
        val isNyab = patch.style == ReggaeSkankStyle.NYABINGHI
        val exactPeriod = (sr / hz).coerceIn(8.0, sr / 40.0)
        val refCutHz = when {
            isMuted -> 1900.0 + patch.brightness * 2200.0
            isNyab -> 1750.0 + patch.brightness * 2200.0
            else -> 4600.0 + patch.brightness * 5400.0
        }
        var loopDampBase = exp(-TWO_PI * refCutHz / sr).coerceIn(0.05, 0.72)
        val regStiff = (261.63 / hz).pow(0.35).coerceIn(0.65, 1.45)
        val baseStiff = (if (isMuted) 0.04 else if (isNyab) 0.05 else 0.13) * regStiff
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
        val bufLen = delaySamples.toInt() + 8
        val line = DoubleArray(bufLen)

        // True physical pluck-position comb on low-passed excitation (eliminates harsh raw-noise fizz)
        val pickPos = when {
            isMuted -> 0.23
            isNyab -> 0.31
            else -> 0.15
        }
        val pickDelay = (delaySamples * pickPos).toInt().coerceIn(1, bufLen - 3)
        // Secondary Strat in-between dual-pickup comb (position 2/4 hollow "quack")
        val pickupDelay = (delaySamples * 0.105).toInt().coerceIn(1, bufLen - 3)
        val excitLen = delaySamples.toInt().coerceIn(6, bufLen - 2)
        val excit = DoubleArray(excitLen)
        var preLp = 0.0
        val excitCutHz = when {
            isMuted -> (1350.0 + 3400.0 * patch.brightness * velNorm)
            isNyab -> (820.0 + 2100.0 * patch.brightness * velNorm)
            else -> (1850.0 + 5800.0 * patch.brightness * velNorm)
        }.coerceIn(620.0, sr * 0.42)
        val excitLp = (1.0 - exp(-TWO_PI * excitCutHz / sr)).coerceIn(0.05, 0.92)
        for (i in 0 until excitLen) {
            val n = rng.nextDouble() * 2.0 - 1.0
            preLp += (n - preLp) * excitLp
            excit[i] = preLp
        }
        var excitMean = 0.0
        for (i in 0 until excitLen) excitMean += excit[i]
        excitMean /= excitLen
        for (i in 0 until excitLen) excit[i] -= excitMean
        val pickCombDepth = if (isNyab) 0.68 else 0.84
        for (i in 0 until excitLen) {
            var shaped = if (i >= pickDelay) excit[i] - excit[i - pickDelay] * pickCombDepth else excit[i]
            if (!isNyab && i >= pickupDelay) {
                shaped += excit[i - pickupDelay] * 0.28
            }
            val impulse = sin(TWO_PI * i / excitLen) * (if (isNyab) 0.34 else 0.22)
            line[i] = (shaped * 0.82 + impulse) * (0.85 + 0.32 * velNorm)
        }

        val baseFeedback = exp(-6.9078 / (noteDecay * sr / exactPeriod).coerceAtLeast(1.0))
            .coerceIn(0.72, 0.9965)
        val muteRatio = when {
            isMuted -> 0.24
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.44
            isNyab -> 0.80
            else -> 0.62
        }
        val muteSample = (noteDecay * muteRatio * sr).toInt()
        val muteRampSamples = (sr * (if (isMuted) 0.016 else 0.030)).coerceAtLeast(12.0)
        val maxLen = minOf(buf.size - start, (noteDecay * 4.4 * sr).toInt().coerceAtLeast(256))

        // Resonant percussive fret-slap / wood-knock transient (replaces static white hiss)
        val slapFreqHz = when {
            isMuted -> (1450.0 + patch.brightness * 750.0).coerceIn(900.0, sr * 0.36)
            isNyab -> (420.0 + patch.brightness * 280.0).coerceIn(260.0, sr * 0.25)
            else -> (2400.0 + patch.brightness * 1200.0).coerceIn(1200.0, sr * 0.38)
        }
        val slapF = (2.0 * sin(PI * slapFreqHz / sr)).coerceIn(0.01, 0.90)
        val slapDamp = if (isMuted) 0.38 else if (isNyab) 0.48 else 0.55
        val slapDecay = if (isMuted) 0.013 else if (isNyab) 0.009 else 0.0075
        val slapGain = when {
            isMuted -> 0.52
            isNyab -> 0.16
            else -> 0.15
        }
        var slapLow = 0.0
        var slapBand = 0.0

        var writePos = (excitLen + 1) % bufLen
        var lpState = 0.0
        var apState = 0.0
        val chirpCents = (if (isNyab) 6.5 else if (isMuted) 24.0 else 16.0) * velNorm
        // White noise PSD scales as 1/sr; sqrt(sr/48k) keeps SVF percussive transients dB-invariant at 48/96 kHz.
        val noiseSrScale = sqrt(sr / 48_000.0)
        // Subtle fret-hand palm/finger touch thump when choking the barre chord on guitar chops
        val hasMuteTouch = !isNyab && !isMuted && (
            patch.articulation == ReggaeSkankArticulation.CHOP ||
                patch.articulation == ReggaeSkankArticulation.TIGHT ||
                patch.articulation == ReggaeSkankArticulation.DOUBLE
            )
        val touchF = (2.0 * sin(PI * 1180.0 / sr)).coerceIn(0.01, 0.85)
        val touchLenSamples = (sr * 0.020).toInt().coerceAtLeast(16)
        val touchFadeSamples = (sr * 0.004).toInt().coerceAtLeast(4)
        var touchLow = 0.0
        var touchBand = 0.0

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) checkCancelled()
            val t = i.toDouble() / sr
            val muteFactor = if (i > muteSample) {
                ((i - muteSample).toDouble() / muteRampSamples).coerceIn(0.0, 1.0)
            } else 0.0
            // Sample-rate-invariant physical cutoff drop during mute ramp + dynamic group-delay compensation.
            val muteCutScale = 1.0 - muteFactor * (if (isMuted) 0.68 else 0.45)
            val instCutHz = (refCutHz * muteCutScale).coerceIn(550.0, sr * 0.42)
            val damp = exp(-TWO_PI * instCutHz / sr).coerceIn(0.04, 0.90)
            val maxLpBudget = (exactPeriod - apDelay - 5.5).coerceAtLeast(0.25)
            val instLpDelay = (damp / (1.0 - damp)).coerceAtMost(maxLpBudget)
            val chirpMul = 2.0.pow(-(chirpCents * exp(-t / 0.016)) / 1200.0)
            val instDelay = (exactPeriod * chirpMul - instLpDelay - apDelay).coerceIn(5.0, (bufLen - 3).toDouble())
            val readPos = writePos - instDelay
            var rIdx = readPos.toInt()
            if (readPos < 0.0) rIdx -= 1
            val frac = readPos - rIdx
            // 4-point Cubic Hermite interpolation preserves HF crispness across all high frets & 48/96 kHz
            val im1 = (((rIdx - 1) % bufLen) + bufLen) % bufLen
            val i0 = (im1 + 1) % bufLen
            val i1 = (i0 + 1) % bufLen
            val i2 = (i1 + 1) % bufLen
            val y0 = line[im1]
            val y1 = line[i0]
            val y2 = line[i1]
            val y3 = line[i2]
            val c0 = y1
            val c1 = 0.5 * (y2 - y0)
            val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
            val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
            val delayed = ((c3 * frac + c2) * frac + c1) * frac + c0

            val fb = baseFeedback * (1.0 - muteFactor * (if (isMuted) 0.42 else 0.30))

            lpState += (delayed - lpState) * (1.0 - damp)
            val dispOut = -stiffAp * lpState + apState
            apState = lpState + stiffAp * dispOut
            val next = if (dispOut.isFinite()) dispOut * fb else 0.0
            line[writePos] = next
            writePos = (writePos + 1) % bufLen

            val nWhite = (rng.nextDouble() * 2.0 - 1.0) * noiseSrScale
            slapLow += slapF * slapBand
            val slapHigh = nWhite - slapLow - slapDamp * slapBand
            slapBand += slapF * slapHigh
            if (!slapLow.isFinite() || !slapBand.isFinite()) {
                slapLow = 0.0; slapBand = 0.0
            }
            val slap = slapBand * exp(-t / slapDecay) * slapGain

            var muteTouch = 0.0
            if (hasMuteTouch && i >= muteSample && i < muteSample + touchLenSamples) {
                val relIdx = i - muteSample
                val mt = relIdx.toDouble() / sr
                touchLow += touchF * touchBand
                val touchHigh = nWhite - touchLow - 0.52 * touchBand
                touchBand += touchF * touchHigh
                if (!touchLow.isFinite() || !touchBand.isFinite()) {
                    touchLow = 0.0; touchBand = 0.0
                }
                val tailRem = touchLenSamples - relIdx
                val touchFade = if (tailRem < touchFadeSamples) tailRem.toDouble() / touchFadeSamples else 1.0
                muteTouch = touchBand * exp(-mt / 0.0065) * touchFade * 0.11 * velNorm
            }

            buf[start + i] += ((delayed + slap + muteTouch) * voiceGain * 0.92).toFloat()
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
        val bright = patch.brightness.toDouble()
        val isOrgan = patch.style == ReggaeSkankStyle.ORGAN_BUBBLE
        val attackSec = if (isOrgan) 0.0016 else 0.0012
        val maxLen = minOf(buf.size - start, (noteDecay * 4.8 * sr).toInt().coerceAtLeast(256))
        val noiseSrScale = sqrt(sr / 48_000.0)

        // Unison string detuning driven by patch.detuneCents (authentic Kingston upright chorus)
        val unisonSemi = (patch.detuneCents.coerceIn(0.5f, 28f) / 1200.0)
        val unisonMuls = doubleArrayOf(1.0, 2.0.pow(unisonSemi * 0.52), 2.0.pow(-unisonSemi * 0.48))

        // Upright Piano: up to 14 inharmonic partials × 3 unison strings using fast phasor rotation (zero sin() in loop)
        val pianoB = (0.00032 * (hz / 261.63).pow(0.85)).coerceIn(0.00020, 0.0020)
        val pianoMaxPartials = 14
        val velBright = (bright * (0.68 + 0.42 * velNorm)).coerceIn(0.08, 1.15)
        var activePartials = 0
        if (!isOrgan) {
            for (k in 0 until pianoMaxPartials) {
                val fh = hz * (k + 1) * sqrt(1.0 + pianoB * (k + 1) * (k + 1))
                if (fh >= nyquist) break
                activePartials++
            }
        }
        val pianoOscCount = activePartials * 3
        val pCos = DoubleArray(pianoOscCount)
        val pSin = DoubleArray(pianoOscCount)
        val pDCos = DoubleArray(pianoOscCount)
        val pDSin = DoubleArray(pianoOscCount)
        val pianoBaseW = DoubleArray(activePartials)
        val pianoDampStep = DoubleArray(activePartials)
        val pianoEnv = DoubleArray(activePartials) { 1.0 }
        for (k in 0 until activePartials) {
            val h = (k + 1).toDouble()
            val stretch = sqrt(1.0 + pianoB * h * h)
            val fhBase = hz * h * stretch
            val felt = (1.0 / h.pow(1.05 - 0.22 * velBright.coerceAtMost(1.0))) * velBright.coerceAtMost(1.0).pow(k * 0.14)
            pianoBaseW[k] = (if (k == 1 || k == 2) felt * 1.12 else felt) * (1.0 / 3.0)
            pianoDampStep[k] = exp(-dt * k * (1.85 - 0.85 * bright) / noteDecay.coerceAtLeast(0.045))
            // Independent natural partial phase dispersion (no artificial phase-aligned spike)
            val basePhi = rng.nextDouble() * TWO_PI
            for (u in 0 until 3) {
                val idx = k * 3 + u
                val w = TWO_PI * fhBase * unisonMuls[u] * dt
                val initPhi = basePhi + (if (u == 0) 0.0 else (rng.nextDouble() - 0.5) * 0.8)
                pCos[idx] = cos(initPhi)
                pSin[idx] = sin(initPhi)
                pDCos[idx] = cos(w)
                pDSin[idx] = sin(w)
            }
        }
        val hammerHz = hz * 5.2
        val hasHammerPing = !isOrgan && hammerHz < nyquist
        val hamW = TWO_PI * hammerHz * dt
        val hamInit = rng.nextDouble() * TWO_PI
        var hamC = cos(hamInit)
        var hamS = sin(hamInit)
        val hamDC = cos(hamW)
        val hamDS = sin(hamW)

        // Hammond B3: 9 drawbars (16', 5 1/3', 8', 4', 2 2/3', 2', 1 3/5', 1 1/3', 1') with genuine foldback & fast rotation
        val drawbarMults = doubleArrayOf(0.5, 1.5, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0)
        val drawbarFreqs = DoubleArray(drawbarMults.size) { d ->
            var fh = hz * drawbarMults[d]
            while (fh > 5870.0) fh *= 0.5
            fh
        }
        val sub16 = if (hz * 0.5 >= 58.0) 1.0 else 0.0
        val drawbarWeights = when (patch.articulation) {
            ReggaeSkankArticulation.BRIGHT -> doubleArrayOf(
                sub16 * 0.34, 0.42, 0.90, 0.82, 0.62 * bright, 0.48 * bright, 0.28 * bright, 0.18 * bright, 0.14 * bright
            )
            ReggaeSkankArticulation.SOFT, ReggaeSkankArticulation.MUTED -> doubleArrayOf(
                sub16 * 0.38, 0.24, 0.88, 0.58, 0.22 * bright, 0.12 * bright, 0.06 * bright, 0.0, 0.0
            )
            ReggaeSkankArticulation.WIDE -> doubleArrayOf(
                sub16 * 0.42, 0.40, 0.92, 0.78, 0.52 * bright, 0.36 * bright, 0.22 * bright, 0.16 * bright, 0.12 * bright
            )
            else -> doubleArrayOf(
                sub16 * 0.36, 0.44 * (0.65 + 0.35 * bright), 0.90, 0.78, 0.34 * bright, 0.24 * bright, 0.12 * bright, 0.08 * bright, 0.06 * bright
            )
        }
        val contactDelaysSec = DoubleArray(drawbarMults.size) { (0.00018 + rng.nextDouble() * 0.00145) }
        val dCos = DoubleArray(drawbarMults.size)
        val dSin = DoubleArray(drawbarMults.size)
        val dDCos = DoubleArray(drawbarMults.size)
        val dDSin = DoubleArray(drawbarMults.size)
        for (d in drawbarMults.indices) {
            val init = rng.nextDouble() * TWO_PI
            val w = TWO_PI * drawbarFreqs[d] * dt
            dCos[d] = cos(init); dSin[d] = sin(init)
            dDCos[d] = cos(w); dDSin[d] = sin(w)
        }
        val use3rdPerc = patch.articulation == ReggaeSkankArticulation.BRIGHT ||
            patch.articulation == ReggaeSkankArticulation.CHOP ||
            patch.articulation == ReggaeSkankArticulation.WIDE
        var percHz = hz * (if (use3rdPerc) 3.0 else 2.0)
        while (percHz > 5870.0) percHz *= 0.5
        val percInit = rng.nextDouble() * TWO_PI
        val percW = TWO_PI * percHz * dt
        var percC = cos(percInit); var percS = sin(percInit)
        val percDC = cos(percW); val percDS = sin(percW)
        val leakW = TWO_PI * (drawbarFreqs[2] * 1.498) * dt
        val leakInit = rng.nextDouble() * TWO_PI
        var leakC = cos(leakInit); var leakS = sin(leakInit)
        val leakDC = cos(leakW); val leakDS = sin(leakW)

        val gateAt = noteDecay * when {
            isMuted -> 0.38
            patch.articulation == ReggaeSkankArticulation.TIGHT -> 0.54
            isOrgan -> 0.74
            else -> 0.84
        }
        val gateTau = if (isMuted) 0.011 else if (isOrgan) 0.014 else 0.024

        // Bandpassed mechanical transients: B3 key-click (~1.9 kHz) / upright felt-hammer knock (~620 Hz)
        val mechFreqHz = (if (isOrgan) 1920.0 else if (isMuted) 1100.0 else 620.0).coerceIn(220.0, sr * 0.36)
        val mechF = (2.0 * sin(PI * mechFreqHz / sr)).coerceIn(0.01, 0.90)
        val mechDamp = if (isOrgan) 0.46 else 0.60
        val mechDecay = if (isOrgan) 0.0055 else if (isMuted) 0.013 else 0.009
        val mechGain = if (isOrgan) 0.19 else if (isMuted) 0.28 else 0.14
        var mechLow = 0.0
        var mechBand = 0.0

        val relFreqHz = (if (isOrgan) 2200.0 else 310.0).coerceIn(140.0, sr * 0.32)
        val relF = (2.0 * sin(PI * relFreqHz / sr)).coerceIn(0.01, 0.85)
        var relLow = 0.0
        var relBand = 0.0

        for (i in 0 until maxLen) {
            if ((i and 4095) == 0) {
                checkCancelled()
                // Periodic unit-circle renormalization keeps recursive phasors drift-free over long tails.
                if (i > 0) {
                    if (isOrgan) {
                        for (d in dCos.indices) {
                            val inv = 1.0 / sqrt(dCos[d] * dCos[d] + dSin[d] * dSin[d]).coerceAtLeast(1e-12)
                            dCos[d] *= inv; dSin[d] *= inv
                        }
                        val pInv = 1.0 / sqrt(percC * percC + percS * percS).coerceAtLeast(1e-12)
                        percC *= pInv; percS *= pInv
                        val lInv = 1.0 / sqrt(leakC * leakC + leakS * leakS).coerceAtLeast(1e-12)
                        leakC *= lInv; leakS *= lInv
                    } else {
                        for (idx in pCos.indices) {
                            val inv = 1.0 / sqrt(pCos[idx] * pCos[idx] + pSin[idx] * pSin[idx]).coerceAtLeast(1e-12)
                            pCos[idx] *= inv; pSin[idx] *= inv
                        }
                    }
                }
            }
            val t = i * dt
            val atk = if (t < attackSec) t / attackSec else 1.0
            val gate = if (t < gateAt) 1.0 else exp(-(t - gateAt) / gateTau)
            val bodyDecay = if (isOrgan) {
                gate * exp(-t / (noteDecay * 1.15))
            } else {
                val prompt = 0.42 * exp(-t / 0.042)
                val aftersound = 0.58 * exp(-t / noteDecay)
                gate * (prompt + aftersound)
            }
            if (t > attackSec && bodyDecay < 1e-4 && t >= gateAt + 0.032) break
            val amp = atk * bodyDecay

            val nWhite = (rng.nextDouble() * 2.0 - 1.0) * noiseSrScale
            mechLow += mechF * mechBand
            val mechHigh = nWhite - mechLow - mechDamp * mechBand
            mechBand += mechF * mechHigh
            if (!mechLow.isFinite() || !mechBand.isFinite()) {
                mechLow = 0.0; mechBand = 0.0
            }
            val mechHit = mechBand * exp(-t / mechDecay) * mechGain

            var relClick = 0.0
            if (t >= gateAt && t < gateAt + 0.032) {
                val rt = t - gateAt
                relLow += relF * relBand
                val relHigh = nWhite - relLow - 0.52 * relBand
                relBand += relF * relHigh
                if (!relLow.isFinite() || !relBand.isFinite()) {
                    relLow = 0.0; relBand = 0.0
                }
                val relFade = ((0.032 - rt) / 0.005).coerceIn(0.0, 1.0)
                val relGain = (if (isOrgan) 0.09 else 0.11) * velNorm
                val relTau = if (isOrgan) 0.004 else 0.011
                relClick = relBand * exp(-rt / relTau) * relFade * relGain
            }

            val sample = if (isOrgan) {
                var drawbars = 0.0
                for (d in drawbarFreqs.indices) {
                    val w = drawbarWeights[d]
                    if (w <= 0.0 || drawbarFreqs[d] >= nyquist) continue
                    val nc = dCos[d] * dDCos[d] - dSin[d] * dDSin[d]
                    val ns = dSin[d] * dDCos[d] + dCos[d] * dDSin[d]
                    dCos[d] = nc; dSin[d] = ns
                    val cEnv = ((t - contactDelaysSec[d]) / 0.00055).coerceIn(0.0, 1.0)
                    drawbars += ns * w * cEnv
                }
                val pnc = percC * percDC - percS * percDS
                val pns = percS * percDC + percC * percDS
                percC = pnc; percS = pns
                val perc = if (percHz < nyquist) {
                    exp(-t / 0.034) * pns * (0.34 + 0.24 * bright)
                } else 0.0
                val lnc = leakC * leakDC - leakS * leakDS
                val lns = leakS * leakDC + leakC * leakDS
                leakC = lnc; leakS = lns
                drawbars * 0.36 + perc + lns * 0.035
            } else {
                var sum = 0.0
                for (k in 0 until activePartials) {
                    val baseIdx = k * 3
                    var triad = 0.0
                    for (u in 0 until 3) {
                        val idx = baseIdx + u
                        val nc = pCos[idx] * pDCos[idx] - pSin[idx] * pDSin[idx]
                        val ns = pSin[idx] * pDCos[idx] + pCos[idx] * pDSin[idx]
                        pCos[idx] = nc; pSin[idx] = ns
                        triad += ns
                    }
                    sum += triad * pianoBaseW[k] * pianoEnv[k]
                    pianoEnv[k] *= pianoDampStep[k]
                }
                val hammerPing = if (hasHammerPing) {
                    val hnc = hamC * hamDC - hamS * hamDS
                    val hns = hamS * hamDC + hamC * hamDS
                    hamC = hnc; hamS = hns
                    exp(-t / 0.011) * hns * (0.18 + 0.22 * velNorm * bright)
                } else 0.0
                sum * 0.56 + hammerPing
            }

            buf[start + i] += (((sample + mechHit) * amp + relClick) * voiceGain).toFloat()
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
