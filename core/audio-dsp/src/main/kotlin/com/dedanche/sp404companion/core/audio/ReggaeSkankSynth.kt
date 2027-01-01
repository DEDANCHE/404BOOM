package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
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

    private const val TWO_PI = REGGAE_SKANK_TWO_PI
    private val previewCache = ReggaeSkankPreviewCache()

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
        val style = resolveGenre(genre, random).style
            ?: error("Resolved SKANK genre $genre has no instrument style")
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
        if (OfflineRenderRate.isInteractivePreview) {
            val patch = rawPatch.validated()
            val rate = sampleRate.coerceIn(16_000, 192_000)
            return previewCache.getOrRender(patch, rate, velocity) {
                renderFloatUncached(patch, rate, velocity, checkCancelled, null)
            }
        }
        return renderFloatUncached(rawPatch, sampleRate, velocity, checkCancelled, null)
    }

    internal fun renderFloatProfiled(
        rawPatch: ReggaeSkankPatch,
        sampleRate: Int,
        velocity: Int,
        timing: ReggaeSkankStageTiming
    ): FloatArray = renderFloatUncached(rawPatch, sampleRate, velocity, {}, timing)

    fun clearPreviewCache() = previewCache.clear()

    fun previewCacheStats(): ReggaeSkankPreviewCacheStats = previewCache.stats()

    private fun renderFloatUncached(
        rawPatch: ReggaeSkankPatch,
        sampleRate: Int,
        velocity: Int,
        checkCancelled: () -> Unit,
        timing: ReggaeSkankStageTiming?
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

        val voiceStart = if (timing != null) System.nanoTime() else 0L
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
        if (timing != null) timing.voicesNanos += System.nanoTime() - voiceStart

        // Dry instrument body / pickup resonance calibrated to FreePats CC0 spectral medians (zero echo/reverb/mod FX)
        val filtersStart = if (timing != null) System.nanoTime() else 0L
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
        if (timing != null) timing.filtersNanos += System.nanoTime() - filtersStart

        val finalizationStart = if (timing != null) System.nanoTime() else 0L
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
        ReggaeSkankLeveler.apply(buf, sr, effPatch)
        if (timing != null) timing.finalizationNanos += System.nanoTime() - finalizationStart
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
            val voiceRng = Random(rng.nextInt())
            val noteDecay = decaySec * regScale * (0.96 + voiceRng.nextDouble() * 0.08)

            if (useWaveguide) {
                ReggaeSkankStringRenderer.render(
                    buf, start, patch, hz, sr, voiceRng, velNorm, noteDecay, invChord, checkCancelled
                )
            } else {
                if (patch.style == ReggaeSkankStyle.ORGAN_BUBBLE) {
                    ReggaeSkankOrganRenderer.render(
                        buf, start, patch, hz, sr, dt, voiceRng, velNorm, noteDecay, invChord, nyquist, checkCancelled
                    )
                } else {
                    ReggaeSkankPianoRenderer.render(
                        buf, start, patch, hz, sr, dt, voiceRng, velNorm, noteDecay, invChord, nyquist, checkCancelled
                    )
                }
            }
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
