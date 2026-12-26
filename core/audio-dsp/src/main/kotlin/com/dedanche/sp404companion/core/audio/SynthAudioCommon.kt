package com.dedanche.sp404companion.core.audio

import kotlin.math.*

enum class DriveCharacter(val label: String) {
    CLEAN("Clean"),
    TAPE_WARMTH("Tape Warmth"),
    TUBE_ASYMMETRIC("Tube (Asymmetric)"),
    WAVEFOLD("Wavefold (Drill)")
}

enum class VintageMode(val label: String) {
    CLEAN_16BIT("Modern 16-bit"),
    VINTAGE_12BIT("Vintage 12-bit (SP-1200)"),
    LOFI_8BIT("Gritty 8-bit")
}

enum class Sub808Click(val label: String) {
    NONE("None"),
    ANALOG_TICK("Analog Tick"),
    TOP_KICK("Top Kick Pop"),
    WOOD_THUD("Wood Thud")
}

enum class GlideCurve(val label: String) {
    EXPONENTIAL("Exponential"),
    LINEAR("Linear"),
    S_CURVE("S-Curve (Drill)")
}

enum class PercMode(val label: String) {
    WOODBLOCK("Woodblock"),
    CONGA("Conga"),
    AGOGO("Agogo")
}

enum class Sub808Genre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any 808 Style (Wildcard)", "Any 808", "Surprise cross-genre 808 sub randomization"),
    ACID_303("Acid 303 Squelch", "Acid 303", "Resonant 303 saw/square filter sweep & squelch"),
    AFROBEATS("Afrobeats Sub Bounce", "Afrobeats", "Warm syncopated bounce sub, soft knock & round body"),
    AMAPIANO_LOG("Amapiano Log Sub", "Log Drum", "Woody knock transient, bouncy 2nd/3rd harmonics"),
    BAILE_FUNK("Baile Funk Sub", "Baile Funk", "Tamborzao trunk punch, tube fuzz & bouncy fast drop"),
    BOOM_BAP("Boom-Bap Sub", "Boom-Bap", "Warm rounded punch & tape saturation"),
    DANCEHALL_90S("90s Dancehall / Bashment Sub", "90s Dancehall", "Heavyweight yard sub, rounded punch & octave bounce"),
    DETROIT_REESE("Detroit Reese", "Reese", "Tube saturation, 5th grit & LFO wobble"),
    DNB_ROLLER("DnB Sub Roller", "DnB", "Sustained sub pressure & modulated filter"),
    DONK_BOUNCE("UK Donk / Hard Bounce", "Donk Bounce", "Hollow FM-like octave bounce bass & steep pitch drop"),
    DUB_REGGAE("Dub & Dancehall Sub", "Dub Sub", "Heavyweight warm sine weight & bashment low-end"),
    ELECTRO_808("Electro / TR-808", "Electro 808", "Authentic clean TR-808 long boom"),
    JERSEY_CLUB("Jersey Club Sub", "Jersey", "Fast bouncing club sub, sharp pitch drop & tight release"),
    MIAMI_BASS("Miami Bass 808", "Miami Bass", "Extended booming trunk 808 sine & punchy attack"),
    NEO_SOUL("Neo-Soul Pocket Sub", "Neo-Soul", "Silky warm pocket sine sub, soft attack & tape glow"),
    PHONK_DRIFT("Phonk & Drift 808", "Phonk", "Memphis heavy overdrive & analog tick"),
    TECHNO_RUMBLE("Techno Rumble Sub", "Techno", "Dark warehouse sub pressure, tube rumble & long tail"),
    TRAP_DRILL("Trap & Drill 808", "Trap/Drill", "Clipped wavefold, S-glide & sharp click"),
    UK_GARAGE("UK Garage Organ Sub", "UKG", "Tight organ-sub punch, short snappy decay & bounce"),
    WEST_COAST("West Coast G-Funk", "G-Funk", "Smooth gliding sine wave & round thump"),
    SHATTA("Shatta Heavy Sub", "SHATTA", "Martinican-inspired deep bass, short punch and controlled harmonics"),
    BELE("Bèlè Inspired Sub", "BELE", "Short rounded bass accompaniment"),
    GWO_KA("Gwo Ka Inspired Sub", "GWO KA", "Deep articulated bass accompaniment")
}

enum class MusicalScale(val label: String, val intervals: IntArray) {
    CHROMATIC("Chromatic", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)),
    NATURAL_MINOR("Natural Minor (Aeolian)", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    MINOR_PENTATONIC("Minor Pentatonic", intArrayOf(0, 3, 5, 7, 10)),
    HARMONIC_MINOR("Harmonic Minor", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    PHRYGIAN("Phrygian (Dark b2)", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    DORIAN("Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    BLUES_MINOR("Minor Blues (b5)", intArrayOf(0, 3, 5, 6, 7, 10)),
    HIRAJOSHI("Hirajoshi (Japanese)", intArrayOf(0, 2, 3, 7, 8)),
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11));

    fun generateNotes(rootNote: Int, count: Int = 16): List<Int> {
        val notes = ArrayList<Int>(count)
        var oct = 0
        var step = 0
        while (notes.size < count) {
            val semitone = oct * 12 + intervals[step]
            val note = (rootNote + semitone).coerceIn(12, 84)
            notes.add(note)
            step++
            if (step >= intervals.size) {
                step = 0
                oct++
            }
        }
        return notes
    }

    /**
     * Quantizes a target semitone offset relative to [rootNote] onto the nearest scale degree
     * across octaves, avoiding index-assumption bugs on 5-, 6-, 7-, or 12-note scales.
     */
    fun quantizeSemitoneOffset(rootNote: Int, targetOffsetSemis: Int): Int {
        var bestSemi = targetOffsetSemis
        var bestDist = Int.MAX_VALUE
        for (oct in -2..4) {
            for (iv in intervals) {
                val candidate = oct * 12 + iv
                val dist = abs(candidate - targetOffsetSemis)
                if (dist < bestDist) {
                    bestDist = dist
                    bestSemi = candidate
                }
            }
        }
        return (rootNote + bestSemi).coerceIn(12, 84)
    }

    fun fifthNote(rootNote: Int): Int = quantizeSemitoneOffset(rootNote, 7)

    fun octaveNote(rootNote: Int, octaves: Int = 1): Int = (rootNote + 12 * octaves).coerceIn(12, 84)

    /**
     * Returns 4 distinct, scale-quantized melodic stab MIDI notes for Pads 13..16
     * ([Root, 3rd/Color, 5th, Octave] shifted by [baseOctaveShift] semitones).
     */
    fun stabNotes(rootNote: Int, baseOctaveShift: Int = 12): IntArray {
        val effectiveShift = if (rootNote + baseOctaveShift + 12 > 84) baseOctaveShift - 12 else baseOctaveShift
        val colorTarget = if (this == MAJOR) 4 else 3
        val n0 = quantizeSemitoneOffset(rootNote, effectiveShift)
        val n1 = quantizeSemitoneOffset(rootNote, effectiveShift + colorTarget)
        val n2 = quantizeSemitoneOffset(rootNote, effectiveShift + 7)
        val n3 = quantizeSemitoneOffset(rootNote, effectiveShift + 12)
        return intArrayOf(n0, n1, n2, n3)
    }

    companion object {
        /**
         * Folds [rootNote] into the sub-kick fundamental octave (MIDI 28..39, ~41.2..77.8 Hz)
         * so drum kicks sit in key with the sub-bass and melodic pads.
         */
        fun subKickMidiNote(rootNote: Int): Int {
            var n = rootNote
            while (n > 39) n -= 12
            while (n < 28) n += 12
            return n
        }
    }
}

/**
 * Precomputed L1-resident LUTs for hot-loop DSP transcendentals (SVF tan(pi * f / sr) and pitch ratios).
 */
object FastDspMath {
    private const val TAN_MAX_NORM = 0.455
    private const val TAN_STEPS = 1024
    private const val TAN_INV_STEP = TAN_STEPS / TAN_MAX_NORM
    private val TAN_LUT = DoubleArray(TAN_STEPS + 2) { i ->
        val norm = (i.toDouble() / TAN_STEPS) * TAN_MAX_NORM
        tan(PI * norm.coerceIn(0.0, 0.48))
    }

    private const val SEMI_MIN = -96.0
    private const val SEMI_MAX = 96.0
    private const val SEMI_STEPS = 2048
    private const val SEMI_INV_STEP = SEMI_STEPS / (SEMI_MAX - SEMI_MIN)
    private val POW2_SEMI_LUT = DoubleArray(SEMI_STEPS + 2) { i ->
        val semi = SEMI_MIN + (i.toDouble() / SEMI_STEPS) * (SEMI_MAX - SEMI_MIN)
        2.0.pow(semi / 12.0)
    }

    fun fastTanNorm(normCutoff: Double): Double {
        if (!normCutoff.isFinite() || normCutoff <= 0.0) return 0.0
        if (normCutoff >= 0.45) return TAN_LUT[(0.45 * TAN_INV_STEP).toInt()]
        val scaled = normCutoff * TAN_INV_STEP
        val idx = scaled.toInt()
        val frac = scaled - idx
        val v0 = TAN_LUT[idx]
        return v0 + (TAN_LUT[idx + 1] - v0) * frac
    }

    fun fastPow2Semi(semitones: Double): Double {
        if (!semitones.isFinite()) return 1.0
        if (semitones <= SEMI_MIN || semitones >= SEMI_MAX) {
            return 2.0.pow(semitones.coerceIn(-120.0, 120.0) / 12.0)
        }
        val scaled = (semitones - SEMI_MIN) * SEMI_INV_STEP
        val idx = scaled.toInt()
        val frac = scaled - idx
        val v0 = POW2_SEMI_LUT[idx]
        return v0 + (POW2_SEMI_LUT[idx + 1] - v0) * frac
    }

    fun fastTanh(x: Double): Double {
        if (!x.isFinite()) return 0.0
        if (x >= 4.2) return 1.0
        if (x <= -4.2) return -1.0
        val x2 = x * x
        return x * (10395.0 + x2 * (1260.0 + 21.0 * x2)) / (10395.0 + x2 * (4725.0 + x2 * (210.0 + x2)))
    }
}

/**
 * 2nd-order Butterworth biquad filter block (Q = 1/sqrt(2)), used for LR4 crossovers and AA IIR filtering.
 */
class BiquadFilter(
    cutoffHz: Double,
    sampleRate: Int,
    highPass: Boolean = false,
    q: Double = 1.0 / sqrt(2.0)
) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double
    private var z1 = 0.0
    private var z2 = 0.0

    init {
        require(sampleRate > 0) { "Invalid biquad sample rate: $sampleRate" }
        val maxCutoff = sampleRate * 0.45
        val safeCutoff = (if (cutoffHz.isFinite()) cutoffHz else 1000.0).coerceIn(minOf(15.0, maxCutoff), maxCutoff)
        val safeQ = if (q.isFinite()) q.coerceIn(.5, 8.0) else 1.0 / sqrt(2.0)
        val omega = 2.0 * PI * safeCutoff / sampleRate
        val cosW = cos(omega)
        val alpha = sin(omega) / (2.0 * safeQ)
        val norm = 1.0 + alpha
        if (highPass) {
            b0 = (1.0 + cosW) * 0.5 / norm
            b1 = -(1.0 + cosW) / norm
            b2 = b0
        } else {
            b0 = (1.0 - cosW) * 0.5 / norm
            b1 = 2.0 * b0
            b2 = b0
        }
        a1 = -2.0 * cosW / norm
        a2 = (1.0 - alpha) / norm
    }

    fun process(input: Double): Double = processFinite(if (input.isFinite()) input else 0.0)

    // Both the normal result and the reset result of a section are finite.
    fun processFinite(x: Double): Double {
        val y = b0 * x + z1
        if (!y.isFinite()) {
            z1 = 0.0
            z2 = 0.0
            return 0.0
        }
        val next1 = b1 * x - a1 * y + z2
        val next2 = b2 * x - a2 * y
        if (!next1.isFinite() || !next2.isFinite()) {
            z1 = 0.0
            z2 = 0.0
            return 0.0
        }
        z1 = if (abs(next1) < 1e-18) 0.0 else next1
        z2 = if (abs(next2) < 1e-18) 0.0 else next2
        return y
    }
}

class ButterworthLowPass(cutoffHz: Double, sampleRate: Int, order: Int = 8) {
    private companion object {
        // Keep the original coefficients for byte-exact reconstruction of saved recipes.
        val eighthOrderQs = doubleArrayOf(.509795579, .601344887, .899976223, 2.562915448)
        fun sectionQs(order: Int) = DoubleArray(order / 2) { section -> 0.5 / cos(PI * (2 * section + 1) / (2 * order)) }
        val tenthOrderQs = sectionQs(10)
        val twelfthOrderQs = sectionQs(12)
        val sixteenthOrderQs = sectionQs(16)
        val twentiethOrderQs = sectionQs(20)
    }

    private val stages = when (order) {
        8 -> eighthOrderQs
        10 -> tenthOrderQs
        12 -> twelfthOrderQs
        16 -> sixteenthOrderQs
        20 -> twentiethOrderQs
        else -> error("Unsupported Butterworth order: $order")
    }.let { qs ->
        Array(qs.size) { BiquadFilter(cutoffHz, sampleRate, q = qs[it]) }
    }

    fun process(input: Double): Double {
        var sample = if (input.isFinite()) input else 0.0
        for (stage in stages) sample = stage.processFinite(sample)
        return sample
    }
}

/**
 * 63-tap Blackman half-band FIR with linear phase (31 internal samples of group delay, >78 dB stopband attenuation).
 * Pre-packs the 16 non-zero symmetric odd tap weights and decimates every 2nd tick.
 */
class HalfBandFir {
    companion object {
        private const val CENTER = 31
        private const val PAIRS = 16
        private val CENTER_TAP: Double
        private val ODD_TAPS: DoubleArray

        init {
            val raw = DoubleArray(63) { i ->
                val n = i - CENTER
                val ideal = if (n == 0) .5 else sin(PI * .5 * n) / (PI * n)
                val window = .42 - .5 * cos(2 * PI * i / 62) + .08 * cos(4 * PI * i / 62)
                ideal * window
            }
            val sum = raw.sum()
            for (i in raw.indices) raw[i] /= sum
            CENTER_TAP = raw[CENTER]
            ODD_TAPS = DoubleArray(PAIRS) { k ->
                val distance = (k shl 1) + 1
                raw[CENTER - distance]
            }
        }
    }
    private val buffer = DoubleArray(64)
    private var write = 0
    fun push(input: Double) { buffer[write] = if (input.isFinite()) input else 0.0; write = (write + 1) and 63 }
    fun decimate(): Double {
        val c = (write - 1 - CENTER) and 63
        var y = CENTER_TAP * buffer[c]
        val buf = buffer
        val odd = ODD_TAPS
        for (k in 0 until PAIRS) {
            val distance = (k shl 1) + 1
            y += odd[k] * (buf[(c + distance) and 63] + buf[(c - distance) and 63])
        }
        return y
    }
    fun process(input: Double): Double { push(input); return decimate() }
}

/**
 * Complementary 4th-order Linkwitz-Riley (24 dB/oct) crossover separating clean sub-bass (< 95 Hz)
 * from upper harmonic midrange with flat all-pass magnitude reconstruction.
 */
class CleanSubCrossover(cutoffHz: Double = 90.0, sampleRate: Int = 96000) {
    private val clampedCutoff = cutoffHz.coerceIn(20.0, minOf(2000.0, sampleRate * 0.25))
    private val lp1 = BiquadFilter(clampedCutoff, sampleRate, highPass = false)
    private val lp2 = BiquadFilter(clampedCutoff, sampleRate, highPass = false)
    private val hp1 = BiquadFilter(clampedCutoff, sampleRate, highPass = true)
    private val hp2 = BiquadFilter(clampedCutoff, sampleRate, highPass = true)

    /** Returns Pair(cleanSubLowPass, midHighPass) */
    var low: Double = 0.0
        private set
    var high: Double = 0.0
        private set

    fun split(input: Double) {
        val safeInput = if (input.isFinite()) input else 0.0
        val sub = lp2.process(lp1.process(safeInput))
        val upper = hp2.process(hp1.process(safeInput))
        low = sub
        high = upper
    }

    fun process(input: Double): Pair<Double, Double> {
        split(input)
        return low to high
    }
}

/**
 * 2-Pole Resonant State Variable Filter (SVF) with trapezoidal integration (Cytomic SVF).
 * Unconditionally stable across all sample rates up to Nyquist, offering continuous cutoff frequency,
 * resonance Q factor control (0.5 to 8.0), and optional SID 6581 asymmetric integrator saturation.
 */
class ResonantSvf(
    cutoffHz: Double,
    resonanceQ: Double,
    private val sampleRate: Int = 96000,
    private val sidNonlinear: Boolean = false
) {
    private val invSampleRate = 1.0 / sampleRate
    private val maxCutoffHz = sampleRate * 0.45
    private var safeQ = if (resonanceQ.isFinite()) resonanceQ.coerceIn(0.5, 30.0) else 1.0
    private var k = 1.0 / safeQ
    private var g = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var a3 = 0.0
    private var ic1eq = 0.0
    private var ic2eq = 0.0
    private var lastCutoffHz = -1.0

    init {
        setCutoff(cutoffHz)
    }

    fun setCutoff(cutoffHz: Double) {
        val safeCutoff = if (cutoffHz.isFinite()) {
            if (cutoffHz < 20.0) 20.0 else if (cutoffHz > maxCutoffHz) maxCutoffHz else cutoffHz
        } else {
            1000.0
        }
        if (safeCutoff == lastCutoffHz) return
        lastCutoffHz = safeCutoff
        g = FastDspMath.fastTanNorm(safeCutoff * invSampleRate)
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    fun setResonance(resonanceQ: Double) {
        safeQ = if (resonanceQ.isFinite()) resonanceQ.coerceIn(0.5, 30.0) else 1.0
        k = 1.0 / safeQ
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    private fun clampState(v: Double): Double =
        if (v >= -16.0 && v <= 16.0) v else if (v > 16.0) 16.0 else if (v < -16.0) -16.0 else 0.0

    private fun clampOut(v: Double): Double =
        if (v >= -4.0 && v <= 4.0) v else if (v > 4.0) 4.0 else if (v < -4.0) -4.0 else 0.0

    private fun updateStates(raw1: Double, raw2: Double) {
        if (sidNonlinear) {
            // Strictly passive asymmetric MOS 6581 FET saturation: unity slope at 0, earlier positive clipping
            val g1 = if (raw1 >= 0.0) 0.86 else 0.58
            ic1eq = clampState(tanh(raw1 * g1) / g1)
            ic2eq = clampState(tanh(raw2 * 0.68) / 0.68)
        } else {
            ic1eq = clampState(raw1)
            ic2eq = clampState(raw2)
        }
    }

    fun processModes(v0: Double, modes: Int): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        var result = 0.0
        val resComp = if (sidNonlinear && safeQ > 1.35) (1.35 / safeQ).coerceAtLeast(0.48) else 1.0
        if (modes and 1 != 0) result += v2 * (0.5 + 0.5 * resComp)
        if (modes and 2 != 0) result += v1 * resComp
        if (modes and 4 != 0) result += input - k * v1 - v2
        if (sidNonlinear) {
            // Soft asymmetric 6581 output stage saturation preserves warmth without hard clipping on high-Q sweeps.
            val drive = if (result >= 0.0) 0.72 else 0.56
            result = tanh(result * drive) / drive
        }
        return clampOut(result)
    }

    fun process(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        return clampOut(v2) // Lowpass output with safety bound
    }

    fun processBandPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        // Normalize bandpass gain by k = 1 / Q so resonant center gain stays at 0 dB (unity)
        return clampOut(k * v1)
    }

    fun processHighPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        updateStates(2.0 * v1 - ic1eq, 2.0 * v2 - ic2eq)
        return clampOut(input - k * v1 - v2) // Highpass output with safety bound
    }
}


/**
 * 1st-Order Antiderivative Anti-Aliased (ADAA) Sinusoidal Wavefolder.
 * Eliminates high-order harmonic foldback aliasing on aggressive Drill 808s and FM clangs.
 */
class WavefoldAdaa {
    private var prevX = 0.0
    private var prevF = -2.0 / PI
    private var initialized = false

    fun reset() {
        prevX = 0.0
        prevF = -2.0 / PI
        initialized = false
    }

    private fun antiderivative(x: Double): Double =
        -(2.0 / PI) * cos(x * (PI * 0.5))

    fun process(sample: Double, drive: Double): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0.0 || !drive.isFinite()) return sample
        val gain = 1.0 + drive * 6.0
        val x = sample * gain
        val fX = antiderivative(x)
        val wet = if (!initialized) {
            initialized = true
            sin(x * (PI * 0.5))
        } else {
            val dx = x - prevX
            if (abs(dx) > 1e-6) {
                (fX - prevF) / dx
            } else {
                sin(0.5 * (x + prevX) * (PI * 0.5))
            }
        }
        prevX = x
        prevF = fX
        val autoGain = 1.0 / sqrt(1.0 + 0.6 * drive)
        val blended = sample * (1.0 - drive * 0.7) + wet * (drive * 0.7)
        return blended * autoGain
    }
}

/** Fixed patch drive constants are computed once, outside the sample loop. */
class FixedDriveSaturator(private val drive: Double, private val character: DriveCharacter) {
    private val autoGain = if (drive > 0 && drive.isFinite()) 1.0 / sqrt(1.0 + .6 * drive) else 1.0
    private val gain = 1.0 + drive * if (character == DriveCharacter.CLEAN) 2.0 else if (character == DriveCharacter.WAVEFOLD) 6.0 else 5.0
    private val norm = if (character == DriveCharacter.TAPE_WARMTH || character == DriveCharacter.TUBE_ASYMMETRIC) tanh(gain) else 1.0
    fun process(sample: Double): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0 || !drive.isFinite()) return sample
        val value = when (character) {
            DriveCharacter.CLEAN -> SynthAudioCommon.softLimit(sample * gain)
            DriveCharacter.TAPE_WARMTH -> sample + drive * (tanh(sample * gain) / norm - sample)
            DriveCharacter.TUBE_ASYMMETRIC -> {
                val x = sample * gain
                val bias = 0.14 * drive
                val asymGain = if (x >= 0.0) 1.0 + bias else 1.0 - bias
                val wet = tanh(x * asymGain)
                sample + drive * (wet / (if (gain > 1) norm else 1.0) - sample)
            }
            DriveCharacter.WAVEFOLD -> sample * (1.0 - drive * .7) + sin(sample * gain * (PI * .5)) * (drive * .7)
        }
        return value * autoGain
    }
}

/**
 * Shared post-processing chain for the procedural synthesis engines:
 * LR4 Sub Crossover -> ADAA Wavefold / Saturation -> Optional Vintage DAC Quantizer ->
 * DC Blocker -> Butterworth IIR or Linear-Phase Half-Band FIR Anti-Aliasing -> 2x or 4x Decimation.
 */
class PostChainProcessor(
    private val drive: Double,
    private val driveCharacter: DriveCharacter,
    private val vintageMode: VintageMode,
    private val filterType: AntiAliasFilter,
    sampleRate: Int,
    private val oversample: Int = 2,
    subProtect: Boolean = false,
    subCutoffHz: Double = 95.0,
    dcCutoffHz: Double = 4.0,
    private val applyVintageQuantize: Boolean = true
) {
    var outputHeadroom: Double = 1.0
    var limitOutputPeak = false
    private val saturator = FixedDriveSaturator(drive, driveCharacter)
    private val renderRate = (sampleRate * oversample).also {
        require(oversample == 2 || oversample == 4) { "Unsupported synthesis oversampling: $oversample" }
        require(sampleRate in 1..Int.MAX_VALUE / oversample) { "Invalid synthesis sample rate: $sampleRate" }
    }
    private val vintageActive = applyVintageQuantize && vintageMode != VintageMode.CLEAN_16BIT
    private val subCrossover = if (subProtect && (drive > 0.0 || vintageActive)) CleanSubCrossover(subCutoffHz, renderRate) else null
    private val wavefoldAdaa = if (driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.0) WavefoldAdaa() else null
    private val dcCoeff = exp(-2.0 * PI * dcCutoffHz / renderRate)
    private var lastDcIn = 0.0
    private var lastDcOut = 0.0
    private var finalDcIn = 0.0
    private var finalDcOut = 0.0
    private var vintageEnv = 0.0
    private var lofiQuantLp = 0.0
    private val vintageReleaseCoeff = exp(-1.0 / (renderRate * 0.024))
    private val lofiLpAlpha = 1.0 - exp(-2.0 * PI * 6500.0 / renderRate)
    private val lofiQuantDecay = poleAtRenderRate(0.90 * 0.90, renderRate / 48000.0)
    // Authentic E-mu SP-1200 chain: pre-ADC emphasis -> 26.04 kHz 12-bit R-2R S&H -> 4-pole 24 dB/oct SSM2044 filter -> output transformer weight
    private val isSp12Mode = vintageActive && vintageMode == VintageMode.VINTAGE_12BIT
    private val sp12ClockStep = 26040.0 / renderRate
    private var sp12Phase = 1.0
    private var sp12Hold = 0.0
    private var sp12HeldError = 0.0
    private var sp12PreEmphLp = 0.0
    private val sp12PreEmphAlpha = 1.0 - exp(-2.0 * PI * 3600.0 / renderRate)
    private val profile = SynthesisRenderProfile.current
    private val steepFilters = profile.usesSteepFilters && !OfflineRenderRate.isInteractivePreview
    private val sp12Adc = if (isSp12Mode) {
        ButterworthLowPass(minOf(10_000.0, renderRate * 0.36), renderRate, order = if (steepFilters) 16 else 8)
    } else null
    private var sp12ErrorLp = 0.0
    private val sp12ErrorAlpha = 1.0 - exp(-2.0 * PI * 2800.0 / renderRate)
    private var sp12LowShelfLp = 0.0
    private val sp12LowShelfAlpha = 1.0 - exp(-2.0 * PI * 165.0 / renderRate)
    private val sp12Cutoff = minOf(9600.0, sampleRate * 0.38)
    private val sp12ReconStage1 = if (isSp12Mode) BiquadFilter(sp12Cutoff, renderRate, q = 0.62, highPass = false) else null
    private val sp12ReconStage2 = if (isSp12Mode) BiquadFilter(sp12Cutoff, renderRate, q = 1.38, highPass = false) else null
    private var tonalVintageFilter: Pair<BiquadFilter, BiquadFilter>? = null

    fun limitVintageColorToTonalBand() {
        if (!isSp12Mode) return
        val cutoff = minOf(3500.0, renderRate * 0.25)
        tonalVintageFilter = BiquadFilter(cutoff, renderRate, q = 0.5412) to
            BiquadFilter(cutoff, renderRate, q = 1.3066)
    }

    // At 192 kHz, reject the band that could fold below 48 kHz before reusing the 96 kHz IIR stage.
    private val aaIirFirst = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR &&
        profile.usesMultistageIir && sampleRate == OfflineRenderRate.STANDARD && oversample == 4
    ) ButterworthLowPass(40_000.0, renderRate, order = 10) else null
    private val aaIir = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR) {
        val wideband = sampleRate == OfflineRenderRate.HIGH && profile != SynthesisRenderProfile.ORIGINAL
        val cutoff = if (wideband) 30_000.0 else (sampleRate * 0.43).coerceIn(minOf(16000.0, sampleRate * 0.36), 20500.0)
        val order = when {
            steepFilters && wideband -> 16
            steepFilters -> 20
            wideband -> 12
            else -> 8
        }
        ButterworthLowPass(cutoff, if (aaIirFirst == null) renderRate else renderRate / 2, order)
    } else null
    private val useFir = filterType == AntiAliasFilter.LINEAR_PHASE_FIR
    private val firStage1 = if (useFir && (!steepFilters || oversample == 4)) HalfBandFir() else null
    private val firStage2 = if (useFir && !steepFilters && oversample == 4) HalfBandFir() else null
    private val steepFir = if (useFir && steepFilters) SynthesisDecimationFir() else null
    private val captureWriter = FloatRenderCapture.currentWriter()

    var outputSample: Double = 0.0
        private set

    fun step(tick: Int, inputSignal: Double, outputGain: Double = 1.0): Boolean {
        val input = if (inputSignal.isFinite()) inputSignal else 0.0
        val gain = if (outputGain.isFinite()) outputGain else 0.0
        val cleanSub: Double
        val upperDriven: Double
        if (subCrossover != null) {
            subCrossover.split(input)
            cleanSub = subCrossover.low
            val upperBody = subCrossover.high
            upperDriven = wavefoldAdaa?.process(upperBody, drive)
                ?: saturator.process(upperBody)
        } else {
            cleanSub = 0.0
            upperDriven = wavefoldAdaa?.process(input, drive)
                ?: saturator.process(input)
        }
        val driven = cleanSub + upperDriven

        val quantized = if (vintageActive) {
            val quantTarget = upperDriven
            val quantLevel = abs(quantTarget) * abs(gain)
            // Key the wet path from the band sent to the DAC. The bypassed sub cannot open it.
            vintageEnv = if (quantLevel > vintageEnv) {
                quantLevel
            } else {
                vintageEnv * vintageReleaseCoeff + quantLevel * (1.0 - vintageReleaseCoeff)
            }
            val quantizedUpper = if (isSp12Mode) {
                // 1. Pre-ADC high-frequency pre-emphasis (+2.2 dB above 3.6 kHz) + warm analog input saturation
                sp12PreEmphLp += sp12PreEmphAlpha * (quantTarget - sp12PreEmphLp)
                val emphasized = quantTarget + (quantTarget - sp12PreEmphLp) * 0.28
                val preWarm = FastDspMath.fastTanh(emphasized * 1.22) * 0.86
                // 2. Band-limit before the hardware clock to reduce aliasing into the audible band.
                val adcIn = requireNotNull(sp12Adc).process(preWarm)
                sp12Phase += sp12ClockStep
                if (sp12Phase >= 1.0) {
                    sp12Phase -= floor(sp12Phase)
                    val quantizedAdc = SynthAudioCommon.quantizeVintage(adcIn, VintageMode.VINTAGE_12BIT)
                    // Keep the ladder's harmonic coloration and filter only its quantization residual.
                    sp12Hold = adcIn + 0.0012 * quantizedAdc * abs(quantizedAdc)
                    sp12HeldError = quantizedAdc - adcIn
                }
                sp12ErrorLp += sp12ErrorAlpha * (sp12HeldError - sp12ErrorLp)
                // 3. 4-pole 24 dB/oct SSM2044 reconstruction LPF with inter-stage OTA warmth
                val st1 = requireNotNull(sp12ReconStage1).process(sp12Hold + sp12ErrorLp)
                val otaWarm = FastDspMath.fastTanh(st1 * 1.12) * 0.90
                val recon = requireNotNull(sp12ReconStage2).process(otaWarm)
                // 4. Output transformer low-mid punch (~165 Hz shelf) smoothly envelope-gated for dead-silent tails
                sp12LowShelfLp += sp12LowShelfAlpha * (recon - sp12LowShelfLp)
                val sp12Out = recon + sp12LowShelfLp * 0.14
                val fade = ((vintageEnv - 0.04) / 0.12).coerceIn(0.0, 1.0)
                val color = (sp12Out - quantTarget) * fade * fade * (3.0 - 2.0 * fade)
                // Filter the DAC contribution of a tonal drum while retaining its dry strike.
                val tonalFilter = tonalVintageFilter
                quantTarget + if (tonalFilter == null) color else tonalFilter.second.process(tonalFilter.first.process(color))
            } else if (vintageEnv > 0.06) {
                val qOut = SynthAudioCommon.quantizeVintage(quantTarget, vintageMode)
                val err = qOut - quantTarget
                lofiQuantLp += lofiLpAlpha * (err - lofiQuantLp)
                val fade = ((vintageEnv - 0.06) / 0.14).coerceIn(0.0, 1.0)
                quantTarget + lofiQuantLp * fade * fade * (3.0 - 2.0 * fade)
            } else {
                lofiQuantLp *= lofiQuantDecay
                quantTarget
            }
            cleanSub + quantizedUpper
        } else {
            driven
        }

        val dc = quantized - lastDcIn + dcCoeff * lastDcOut
        lastDcIn = quantized
        lastDcOut = dc

        // The safety nonlinearity must precede decimation, including envelope/gain boosts.
        val limited = SynthAudioCommon.softLimit(dc * gain)
        // Asymmetric clipping and time-varying gain can introduce a new mean after the first blocker.
        val gainStaged = limited - finalDcIn + dcCoeff * finalDcOut
        finalDcIn = limited
        finalDcOut = gainStaged
        val emitted = if (steepFir != null) {
            if (firStage1 != null) {
                firStage1.push(gainStaged)
                if ((tick and 1) == 1) steepFir.push(firStage1.decimate())
            } else {
                steepFir.push(gainStaged)
            }
            if ((tick and (oversample - 1)) == oversample - 1) {
                outputSample = steepFir.decimate()
                true
            } else false
        } else if (firStage1 != null) {
            firStage1.push(gainStaged)
            if (oversample == 4) {
                if ((tick and 1) == 1) {
                    requireNotNull(firStage2).push(firStage1.decimate())
                }
                if ((tick and 3) == 3) {
                    outputSample = requireNotNull(firStage2).decimate()
                    true
                } else {
                    false
                }
            } else {
                if ((tick and 1) == 1) {
                    outputSample = firStage1.decimate()
                    true
                } else {
                    false
                }
            }
        } else {
            val prefiltered = aaIirFirst?.process(gainStaged) ?: gainStaged
            if (aaIirFirst != null && (tick and 1) == 0) false else {
                val filtered = requireNotNull(aaIir).process(prefiltered)
                if ((tick and (oversample - 1)) == oversample - 1) {
                    outputSample = filtered
                    true
                } else false
            }
        }
        if (emitted) {
            outputSample *= outputHeadroom
            if (limitOutputPeak) outputSample = SynthAudioCommon.softLimit(outputSample, ceiling = 0.999, knee = 0.97)
            captureWriter?.record(outputSample)
        }
        return emitted
    }
}

/**
 * Zero-allocation primitive XorShift64 PRNG for hot audio synthesis loops.
 */
class FastAudioRng(seed: Long) {
    private var state: Long = if (seed == 0L) -0x61c8864680b583ebL else seed

    fun nextLong(): Long {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return x
    }

    /** Returns uniform Double in [0.0, 1.0). */
    fun nextUnitDouble(): Double = ((nextLong() ushr 11) * (1.0 / 9007199254740992.0))

    /** Returns uniform Double in [-1.0, 1.0). */
    fun nextSignedDouble(): Double = nextUnitDouble() * 2.0 - 1.0

    /** Alias for nextSignedDouble() used by physical/synth engines. */
    fun nextSigned(): Double = nextSignedDouble()

    fun nextDouble(min: Double, max: Double): Double = min + (max - min) * nextUnitDouble()

    fun nextBoolean(): Boolean = (nextLong() and 1L) != 0L
}

object SynthAudioCommon {
    /** Retain a short floor tail; avoid keeping multi-second buffers of inaudible resonator state. */
    fun trimRenderedTail(pcm: ShortArray): ShortArray {
        if (pcm.size <= OfflineRenderRate.current / 10) {
            FloatRenderCapture.finalizeWithTrim(pcm.size, trimmed = false)
            return pcm
        }
        val length = FloatRenderCapture.tailLength(pcm.size)
            ?: RenderTailPolicy.length(pcm.size, OfflineRenderRate.current) { abs(pcm[it].toDouble()) / 32768.0 }
        if (length == pcm.size) {
            FloatRenderCapture.finalizeWithTrim(pcm.size, trimmed = false)
            return pcm
        }
        val out = pcm.copyOf(length)
        val fade = minOf(OfflineRenderRate.current / 200, length / 4)
        for (i in 0 until fade) {
            val idx = out.lastIndex - i
            out[idx] = (out[idx] * (i.toDouble() / fade)).roundToInt().toShort()
        }
        out[0] = 0
        out[out.lastIndex] = 0
        FloatRenderCapture.finalizeWithTrim(length, trimmed = true)
        return out
    }


    private const val SIN_LUT_SIZE = 4096
    private const val SIN_LUT_MASK = SIN_LUT_SIZE - 1
    private const val INV_TWO_PI = 1.0 / (2.0 * PI)
    private val SIN_LUT = DoubleArray(SIN_LUT_SIZE) { i ->
        sin(2.0 * PI * i.toDouble() / SIN_LUT_SIZE)
    }

    /** Fast linearly interpolated sine for normalized phase in [0.0, 1.0) (~96 dB SNR). */
    fun fastSinNorm(phaseNorm: Double): Double {
        if (!phaseNorm.isFinite()) return 0.0
        return fastSinUnitPhase(phaseNorm - floor(phaseNorm))
    }

    /** Same interpolation for oscillators whose phase is already in [0, 1). */
    fun fastSinUnitPhase(phase: Double): Double {
        val pos = phase * SIN_LUT_SIZE
        val i0 = pos.toInt() and SIN_LUT_MASK
        val i1 = (i0 + 1) and SIN_LUT_MASK
        val frac = pos - i0
        return SIN_LUT[i0] + (SIN_LUT[i1] - SIN_LUT[i0]) * frac
    }

    /** Fast linearly interpolated sine for radian phase (~96 dB SNR). */
    fun fastSinRad(radians: Double): Double = fastSinNorm(radians * INV_TWO_PI)

    /** Fast linearly interpolated cosine for normalized phase in [0.0, 1.0). */
    fun fastCosNorm(phaseNorm: Double): Double = fastSinNorm(phaseNorm + 0.25)

    /**
     * PolyBLEP (Polynomial Band-Limited Step) residual for anti-aliased rectangular/sawtooth edges.
     */
    /** Integrated BLEP corrects triangle slope changes without truncating its fundamental. */
    fun bandLimitedTriangle(phase: Double, dt: Double): Double {
        val p = phase - floor(phase)
        val shifted = (p + .25).let { it - floor(it) }
        val naive = 1.0 - 4.0 * abs(shifted - .5)
        fun blamp(t: Double): Double = when {
            t < dt -> (1.0 - t / dt).pow(3.0) / 3.0
            t > 1.0 - dt -> (1.0 + (t - 1.0) / dt).pow(3.0) / 3.0
            else -> 0.0
        }
        if (dt <= 0.0) return naive
        val valley = (p - .75).let { it - floor(it) }
        val peak = (p - .25).let { it - floor(it) }
        return naive + 4.0 * dt * (blamp(valley) - blamp(peak))
    }

    fun polyBlep(t: Double, dt: Double): Double {
        if (dt <= 0.0 || !dt.isFinite()) return 0.0
        return when {
            t < dt -> {
                val x = t / dt
                x + x - x * x - 1.0
            }
            t > 1.0 - dt -> {
                val x = (t - 1.0) / dt
                x * x + x + x + 1.0
            }
            else -> 0.0
        }
    }

    fun saturate(sample: Double, drive: Double, character: DriveCharacter): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0.0 || !drive.isFinite()) return sample
        val autoGain = 1.0 / sqrt(1.0 + 0.6 * drive)
        val sat = when (character) {
            DriveCharacter.CLEAN -> {
                val gain = 1.0 + drive * 2.0
                softLimit(sample * gain)
            }
            DriveCharacter.TAPE_WARMTH -> {
                val gain = 1.0 + drive * 5.0
                val wet = tanh(sample * gain) / tanh(gain)
                sample + drive * (wet - sample)
            }
            DriveCharacter.TUBE_ASYMMETRIC -> {
                // Smooth monotonic asymmetric soft-clipping curve producing even harmonics without foldback
                val gain = 1.0 + drive * 5.0
                val x = sample * gain
                val bias = 0.14 * drive
                val asymGain = if (x >= 0.0) 1.0 + bias else 1.0 - bias
                val wet = tanh(x * asymGain)
                val norm = if (gain > 1.0) tanh(gain) else 1.0
                val saturated = wet / norm
                sample + drive * (saturated - sample)
            }
            DriveCharacter.WAVEFOLD -> {
                // Sinusoidal wavefolding shaper for aggressive metallic drill bite
                val gain = 1.0 + drive * 6.0
                val x = sample * gain
                val wet = sin(x * (PI * 0.5))
                sample * (1.0 - drive * 0.7) + wet * (drive * 0.7)
            }
        }
        return sat * autoGain
    }

    fun quantizeVintage(sample: Double, mode: VintageMode): Double {
        if (!sample.isFinite()) return 0.0
        return when (mode) {
            VintageMode.CLEAN_16BIT -> sample
            VintageMode.VINTAGE_12BIT -> {
                val levels = 2048.0
                (sample * levels).roundToInt() / levels
            }
            VintageMode.LOFI_8BIT -> {
                val levels = 128.0
                (sample * levels).roundToInt() / levels
            }
        }
    }

    fun transientMultiplier(
        timeSeconds: Double,
        punch: Float,
        durationSeconds: Double = 0.015,
        sustainPunch: Float = 0f
    ): Double {
        if ((!punch.isFinite() || punch == 0f) && (!sustainPunch.isFinite() || sustainPunch == 0f)) return 1.0
        val attackMult = if (punch.isFinite() && punch != 0f && timeSeconds < durationSeconds) {
            val u = (timeSeconds / durationSeconds).coerceIn(0.0, 1.0)
            val window = 0.5 * (1.0 + cos(PI * u))
            (1.0 + punch.toDouble() * window * 1.5).coerceAtLeast(0.0)
        } else 1.0

        val sustainMult = if (sustainPunch.isFinite() && sustainPunch != 0f && timeSeconds > durationSeconds) {
            val tBody = timeSeconds - durationSeconds
            val u = (tBody / 0.02).coerceIn(0.0, 1.0)
            val fadeIn = 0.5 * (1.0 - cos(PI * u))
            (1.0 + sustainPunch.toDouble() * 0.8 * fadeIn).coerceAtLeast(0.0)
        } else 1.0

        return attackMult * sustainMult
    }

    /**
     * Transparent soft-knee limiter ensuring synthesizer outputs never clip past the digital ceiling.
     * Linear up to [knee] (-1.4 dBFS by default), smoothly compressing higher transients with tanh
     * towards [ceiling] (0.95 by default) to preserve dynamic punch without hard flat-top clipping.
     */
    fun softLimit(sample: Double, ceiling: Double = 0.95, knee: Double = 0.85): Double {
        if (!sample.isFinite()) return 0.0
        val absVal = abs(sample)
        if (absVal <= knee) return sample
        val headroom = ceiling - knee
        val excess = absVal - knee
        val compressed = knee + headroom * tanh(excess / headroom)
        return if (sample >= 0.0) compressed else -compressed
    }

    /**
     * Unified kit-aware stereo renderer using LR4 120 Hz mono-sub phase lock, role panning,
     * complementary allpass decorrelation, and damped early-reflection stereo room staging.
     */
    private fun renderStereoCoreFloat(
        pad: KitPad, mono: FloatArray, sampleRate: Int, checkCancelled: () -> Unit = {}
    ): FloatArray {
        if (mono.isEmpty()) return OfflineFloatAdmission.floats(0)
        // [OLD] sample-bank pads are strictly 100% dry (no room reflection, no Haas delay, no allpass decorrelation)
        if (pad.vintageDrumPatch?.isMachineVoice == true) {
            return OfflineFloatAdmission.floats(mono.size * 2) { idx ->
                if ((idx and 1023) == 0) checkCancelled()
                val s = mono[idx ushr 1]
                if (s.isFinite()) s else 0f
            }
        }

        val isMallet = pad.malletPatch != null
        val isVintageKick = pad.vintageDrumPatch?.let {
            VintageDrumSynth.hasActivePreset(it.presetId) && VintageDrumSynth.presetInfo(it.presetId).familyId == 0
        } == true
        val isLowAnchor = !isMallet && (
            pad.sub808Patch != null ||
                isVintageKick ||
                (pad.padIndex in 0..1 && pad.drumPatch?.rhythmModel == null) ||
                pad.voice == DrumVoice.KICK
            )
        if (isLowAnchor) {
            return OfflineFloatAdmission.floats(mono.size * 2) { idx ->
                if ((idx and 1023) == 0) checkCancelled()
                val s = mono[idx ushr 1]
                if (s.isFinite()) s else 0f
            }
        }

        val panTable = doubleArrayOf(
            0.0, 0.0, 0.06, -0.06,
            -0.22, 0.22, -0.32, 0.32,
            -0.16, 0.16, -0.26, 0.26,
            -0.12, 0.12, -0.34, 0.34
        )
        val worldPercussion = pad.isWorldPercussion()
        val pan = when {
            isLowAnchor -> 0.0
            isMallet -> ((pad.padIndex.coerceIn(0, 15) / 15.0) * 2.0 - 1.0) * 0.34
            else -> panTable[pad.padIndex and 15] * if (worldPercussion) 0.25 else 1.0
        }
        val clap = pad.hybridPatch?.takeIf { it.voice == DrumVoice.CLAP && SynthesisRenderProfile.current.expressive }
        val width = when {
            isLowAnchor -> 0.0
            clap != null -> .17 + .105 * clap.stroke + .09 * clap.roughness
            isMallet -> 0.24
            else -> if (worldPercussion) 0.12 else 0.32
        }
        val roomMix = when {
            isLowAnchor -> 0.0
            isMallet -> 0.06
            worldPercussion -> 0.04
            pad.padIndex >= 4 -> 0.08
            else -> 0.03
        }

        val angle = (pan + 1.0) * (PI * 0.25)
        val sqrt2 = sqrt(2.0)
        val leftGain = cos(angle) * sqrt2
        val rightGain = sin(angle) * sqrt2

        // 24 dB/oct Linkwitz-Riley sub crossover keeps bass <= 120 Hz strictly phase-locked center
        val subCrossover = CleanSubCrossover(120.0, sampleRate)
        val rateScale = (sampleRate / 48000).coerceAtLeast(1)
        val ap1Coeff = allPassAtRenderRate(0.42, rateScale)
        val ap2Coeff = allPassAtRenderRate(-0.34, rateScale)
        val haasDelay = (0.0065 * sampleRate).roundToInt().coerceIn(32, 768)
        val haasBuf = DoubleArray(haasDelay)
        var haasIdx = 0

        // Short prime early-reflection room taps (2.9 ms / 4.7 ms / 7.1 ms) damped above ~6.5 kHz
        val erLen = (0.0075 * sampleRate).roundToInt().coerceIn(48, 1024)
        val erTap1 = (0.0029 * sampleRate).roundToInt().coerceIn(8, erLen - 1)
        val erTap2 = (0.0047 * sampleRate).roundToInt().coerceIn(12, erLen - 1)
        val erTap3 = (0.0071 * sampleRate).roundToInt().coerceIn(16, erLen - 1)
        val erBuf = DoubleArray(erLen)
        var erIdx = 0
        val erDampAlpha = 1.0 - exp(-2.0 * PI * 6500.0 / sampleRate)
        var erLpState = 0.0

        var ap1X1 = 0.0
        var ap1Y1 = 0.0
        var ap2X1 = 0.0
        var ap2Y1 = 0.0

        val out = OfflineFloatAdmission.floats(mono.size * 2)
        val tailFade = minOf(32 * rateScale, mono.size / 4)
        for (i in mono.indices) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val s = if (mono[i].isFinite()) mono[i].toDouble() else 0.0
            subCrossover.split(s)
            val subMono = subCrossover.low
            val high = subCrossover.high

            val ap1Out = -ap1Coeff * high + ap1X1 + ap1Coeff * ap1Y1
            ap1X1 = high
            ap1Y1 = ap1Out
            val ap2Out = -ap2Coeff * ap1Out + ap2X1 + ap2Coeff * ap2Y1
            ap2X1 = ap1Out
            ap2Y1 = ap2Out

            val haasTap = haasBuf[haasIdx]
            haasBuf[haasIdx] = ap2Out
            haasIdx = if (haasIdx + 1 >= haasDelay) 0 else haasIdx + 1

            erLpState += erDampAlpha * (high - erLpState)
            erBuf[erIdx] = erLpState
            val t1 = erBuf[(erIdx - erTap1 + erLen) % erLen]
            val t2 = erBuf[(erIdx - erTap2 + erLen) % erLen]
            val t3 = erBuf[(erIdx - erTap3 + erLen) % erLen]
            erIdx = if (erIdx + 1 >= erLen) 0 else erIdx + 1

            val roomL = (t1 * 0.55 - t2 * 0.35 + t3 * 0.25) * roomMix
            val roomR = (-t1 * 0.35 + t2 * 0.55 - t3 * 0.25) * roomMix

            val transientCenterLock = (i.toDouble() / (0.0022 * sampleRate)).coerceIn(0.0, 1.0)
            val side = (haasTap * 0.55 + ap2Out * 0.45) * width * transientCenterLock
            val l = subMono + high * leftGain + side + roomL
            val r = subMono + high * rightGain - side + roomR

            val endWin = if (tailFade > 0 && i >= mono.size - tailFade) {
                0.5 * (1.0 - cos(PI * (mono.size - 1 - i).toDouble() / tailFade))
            } else {
                1.0
            }
            out[i * 2] = (softLimit(l, ceiling = 0.98, knee = 0.88) * endWin).toFloat()
            out[i * 2 + 1] = (softLimit(r, ceiling = 0.98, knee = 0.88) * endWin).toFloat()
        }
        return out
    }

    /**
     * Renders a mono-compatible, engine-aware 48 kHz interleaved stereo [ShortArray] ([L0, R0, ...])
     * from any [KitPad]'s mono PCM using LR4 120 Hz mono-sub crossover and role-aware early reflections.
     */
    fun renderStereoFromMonoPad(pad: KitPad, sampleRate: Int = 48000): ShortArray {
        val mono = pad.pcm
        if (mono.isEmpty()) return ShortArray(0)
        val monoFloat = OfflineFloatAdmission.floats(mono.size) { mono[it] / 32768.0f }
        val stereoFloat = renderStereoCoreFloat(pad, monoFloat, sampleRate)
        val out = ShortArray(stereoFloat.size) { i ->
            (stereoFloat[i] * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return if (pad.isWorldPercussion()) reservePercussionHeadroom(out) else out
    }

    /**
     * Float32 counterpart to [renderStereoFromMonoPad] preserving full IEEE-754 dynamic range
     * without 16-bit intermediate quantization.
     */
    fun renderStereoFromMonoFloat(
        pad: KitPad, mono: FloatArray, sampleRate: Int = 48000, checkCancelled: () -> Unit = {}
    ): FloatArray {
        val out = renderStereoCoreFloat(pad, mono, sampleRate, checkCancelled)
        return if (pad.isWorldPercussion()) reservePercussionHeadroomFloat(out) else out
    }
}

fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)
