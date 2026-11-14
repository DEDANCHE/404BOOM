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
    BOOM_BAP("Boom-Bap 12-Bit Sub", "Boom-Bap", "Warm SP-1200 12-bit punch & tape saturation"),
    DETROIT_REESE("Detroit Reese", "Reese", "Tube saturation, 5th grit & LFO wobble"),
    DNB_ROLLER("DnB Sub Roller", "DnB", "Sustained sub pressure & modulated filter"),
    DONK_BOUNCE("UK Donk / Hard Bounce", "Donk Bounce", "Hollow FM-like octave bounce bass & steep pitch drop"),
    DUB_REGGAE("Dub & Dancehall Sub", "Dub Sub", "Heavyweight warm sine weight & bashment low-end"),
    ELECTRO_808("Electro / TR-808", "Electro 808", "Authentic clean TR-808 long boom"),
    FOOTWORK_JUKE("Footwork / Juke 808", "Footwork", "Ultra-tight 160 BPM Chicago 808 punch & crisp click"),
    FUTURE_SCOOP("Future Pitch Scoop", "Scoop", "Reverse pitch rise & resonant snap"),
    JERSEY_CLUB("Jersey Club Sub", "Jersey", "Fast bouncing club sub, sharp pitch drop & tight release"),
    LOFI_CHILL("Lo-Fi Tape Sub", "Lo-Fi", "Dusty 8-bit grit, soft attack & vinyl sub"),
    MIAMI_BASS("Miami Bass 808", "Miami Bass", "Extended booming trunk 808 sine & punchy attack"),
    NEO_SOUL("Neo-Soul Pocket Sub", "Neo-Soul", "Silky warm pocket sine sub, soft attack & tape glow"),
    PHONK_DRIFT("Phonk & Drift 808", "Phonk", "Memphis heavy overdrive & analog tick"),
    RAGE_HYPER("Rage / Hyperpop 808", "Rage", "Extreme wavefold fuzz, bright harmonics & fast S-slides"),
    TECHNO_RUMBLE("Techno Rumble Sub", "Techno", "Dark warehouse sub pressure, tube rumble & long tail"),
    TRAP_DRILL("Trap & Drill 808", "Trap/Drill", "Clipped wavefold, S-glide & sharp click"),
    UK_GARAGE("UK Garage Organ Sub", "UKG", "Tight organ-sub punch, short snappy decay & bounce"),
    WEST_COAST("West Coast G-Funk", "G-Funk", "Smooth gliding sine wave & round thump")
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
        val colorTarget = if (this == MAJOR) 4 else 3
        val n0 = quantizeSemitoneOffset(rootNote, baseOctaveShift)
        val n1 = quantizeSemitoneOffset(rootNote, baseOctaveShift + colorTarget)
        val n2 = quantizeSemitoneOffset(rootNote, baseOctaveShift + 7)
        val n3 = quantizeSemitoneOffset(rootNote, baseOctaveShift + 12)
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
 * 2nd-order Butterworth biquad filter block (Q = 1/sqrt(2)), used for LR4 crossovers and AA IIR filtering.
 */
class BiquadFilter(
    cutoffHz: Double,
    sampleRate: Int,
    highPass: Boolean = false
) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double
    private var z1 = 0.0
    private var z2 = 0.0

    init {
        val safeCutoff = if (cutoffHz.isFinite()) cutoffHz.coerceIn(15.0, sampleRate * 0.45) else 1000.0
        val omega = 2.0 * PI * safeCutoff / sampleRate
        val cosW = cos(omega)
        val alpha = sin(omega) / sqrt(2.0)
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

    fun process(input: Double): Double {
        val x = if (input.isFinite()) input else 0.0
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

/**
 * 23-tap Half-Band FIR decimation filter with linear phase (constant group delay of 11 samples).
 * Supports push() every oversampled tick and decimate() every 2nd tick to halve FIR CPU work.
 */
class HalfBandFir {
    private val buffer = DoubleArray(23)
    private var writeIdx = 0

    fun push(input: Double) {
        buffer[writeIdx] = if (input.isFinite()) input else 0.0
        writeIdx = (writeIdx + 1) % 23
    }

    fun decimate(): Double {
        // writeIdx points to oldest sample; latest pushed sample is at (writeIdx - 1 + 23) % 23
        val w = (writeIdx + 22) % 23
        return buffer[(w + 12) % 23] * 0.5 +
            (buffer[(w + 13) % 23] + buffer[(w + 11) % 23]) * 0.313922 +
            (buffer[(w + 15) % 23] + buffer[(w + 9) % 23]) * -0.089619 +
            (buffer[(w + 17) % 23] + buffer[(w + 7) % 23]) * 0.038745 +
            (buffer[(w + 19) % 23] + buffer[(w + 5) % 23]) * -0.016644 +
            (buffer[(w + 21) % 23] + buffer[(w + 3) % 23]) * 0.005921 +
            (buffer[w] + buffer[(w + 1) % 23]) * -0.002325
    }

    fun process(input: Double): Double {
        push(input)
        return decimate()
    }
}

/**
 * Complementary 4th-order Linkwitz-Riley (24 dB/oct) crossover separating clean sub-bass (< 95 Hz)
 * from upper harmonic midrange with flat all-pass magnitude reconstruction.
 */
class CleanSubCrossover(cutoffHz: Double = 90.0, sampleRate: Int = 96000) {
    private val lp1 = BiquadFilter(cutoffHz.coerceIn(20.0, 500.0), sampleRate, highPass = false)
    private val lp2 = BiquadFilter(cutoffHz.coerceIn(20.0, 500.0), sampleRate, highPass = false)
    private val hp1 = BiquadFilter(cutoffHz.coerceIn(20.0, 500.0), sampleRate, highPass = true)
    private val hp2 = BiquadFilter(cutoffHz.coerceIn(20.0, 500.0), sampleRate, highPass = true)

    /** Returns Pair(cleanSubLowPass, midHighPass) */
    fun process(input: Double): Pair<Double, Double> {
        val safeInput = if (input.isFinite()) input else 0.0
        val sub = lp2.process(lp1.process(safeInput))
        val upper = hp2.process(hp1.process(safeInput))
        return Pair(sub, upper)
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
    private val safeQ = if (resonanceQ.isFinite()) resonanceQ.coerceIn(0.5, 8.0) else 1.0
    private val k = 1.0 / safeQ
    private var g = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var a3 = 0.0
    private var ic1eq = 0.0
    private var ic2eq = 0.0

    init {
        setCutoff(cutoffHz)
    }

    fun setCutoff(cutoffHz: Double) {
        val safeCutoff = if (cutoffHz.isFinite()) cutoffHz.coerceIn(20.0, sampleRate * 0.45) else 1000.0
        g = tan(PI * safeCutoff / sampleRate)
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    private fun shapeSidNode(x: Double): Double =
        if (sidNonlinear) tanh(x * 0.72 + 0.06 * x * x) / 0.72 else x

    fun process(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = shapeSidNode(2.0 * v1 - ic1eq)
        ic2eq = if (sidNonlinear) tanh((2.0 * v2 - ic2eq) * 0.68) / 0.68 else 2.0 * v2 - ic2eq
        return v2.coerceIn(-4.0, 4.0) // Lowpass output with safety bound
    }

    fun processBandPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = shapeSidNode(2.0 * v1 - ic1eq)
        ic2eq = if (sidNonlinear) tanh((2.0 * v2 - ic2eq) * 0.68) / 0.68 else 2.0 * v2 - ic2eq
        // Normalize bandpass gain by k = 1 / Q so resonant center gain stays at 0 dB (unity)
        return (k * v1).coerceIn(-4.0, 4.0)
    }

    fun processHighPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = shapeSidNode(2.0 * v1 - ic1eq)
        ic2eq = if (sidNonlinear) tanh((2.0 * v2 - ic2eq) * 0.68) / 0.68 else 2.0 * v2 - ic2eq
        val hp = input - k * v1 - v2
        return hp.coerceIn(-4.0, 4.0) // Highpass output with safety bound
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

/**
 * Shared post-processing chain unified across all six synthesis engines:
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
    private val renderRate = sampleRate * oversample
    private val subCrossover = if (subProtect && drive > 0.0) CleanSubCrossover(subCutoffHz, renderRate) else null
    private val wavefoldAdaa = if (driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.0) WavefoldAdaa() else null
    private val dcCoeff = exp(-2.0 * PI * dcCutoffHz / renderRate)
    private var lastDcIn = 0.0
    private var lastDcOut = 0.0

    private val aaIir1 = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR) BiquadFilter(18500.0, renderRate) else null
    private val aaIir2 = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR) BiquadFilter(18500.0, renderRate) else null
    private val aaIir3 = if (filterType == AntiAliasFilter.BUTTERWORTH_IIR && oversample == 4) BiquadFilter(18500.0, renderRate) else null
    private val firStage1 = if (filterType == AntiAliasFilter.LINEAR_PHASE_FIR) HalfBandFir() else null
    private val firStage2 = if (filterType == AntiAliasFilter.LINEAR_PHASE_FIR && oversample == 4) HalfBandFir() else null

    var outputSample: Double = 0.0
        private set

    fun step(tick: Int, inputSignal: Double): Boolean {
        val driven = if (subCrossover != null) {
            val (cleanSub, upperBody) = subCrossover.process(inputSignal)
            cleanSub + (wavefoldAdaa?.process(upperBody, drive)
                ?: SynthAudioCommon.saturate(upperBody, drive, driveCharacter))
        } else {
            wavefoldAdaa?.process(inputSignal, drive)
                ?: SynthAudioCommon.saturate(inputSignal, drive, driveCharacter)
        }

        val quantized = if (applyVintageQuantize) {
            SynthAudioCommon.quantizeVintage(driven, vintageMode)
        } else {
            driven
        }

        val dc = quantized - lastDcIn + dcCoeff * lastDcOut
        lastDcIn = quantized
        lastDcOut = dc

        return if (firStage1 != null) {
            firStage1.push(dc)
            if (oversample == 4) {
                if ((tick and 1) == 1) {
                    firStage2!!.push(firStage1.decimate())
                }
                if ((tick and 3) == 3) {
                    outputSample = firStage2!!.decimate()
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
            val stage2 = aaIir2!!.process(aaIir1!!.process(dc))
            val filtered = aaIir3?.process(stage2) ?: stage2
            if (tick % oversample == oversample - 1) {
                outputSample = filtered
                true
            } else {
                false
            }
        }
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

    fun nextDouble(min: Double, max: Double): Double = min + (max - min) * nextUnitDouble()

    fun nextBoolean(): Boolean = (nextLong() and 1L) != 0L
}

object SynthAudioCommon {

    private const val SIN_LUT_SIZE = 1024
    private const val SIN_LUT_MASK = SIN_LUT_SIZE - 1
    private val SIN_LUT = DoubleArray(SIN_LUT_SIZE) { i ->
        sin(2.0 * PI * i.toDouble() / SIN_LUT_SIZE)
    }

    /** Fast linearly interpolated sine for normalized phase in [0.0, 1.0). */
    fun fastSinNorm(phaseNorm: Double): Double {
        val wrapped = phaseNorm - floor(phaseNorm)
        val pos = wrapped * SIN_LUT_SIZE
        val i0 = pos.toInt() and SIN_LUT_MASK
        val i1 = (i0 + 1) and SIN_LUT_MASK
        val frac = pos - floor(pos)
        return SIN_LUT[i0] + (SIN_LUT[i1] - SIN_LUT[i0]) * frac
    }

    /** Fast linearly interpolated cosine for normalized phase in [0.0, 1.0). */
    fun fastCosNorm(phaseNorm: Double): Double = fastSinNorm(phaseNorm + 0.25)

    /**
     * PolyBLEP (Polynomial Band-Limited Step) residual for anti-aliased rectangular/sawtooth edges.
     */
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
                (sample * gain).coerceIn(-1.0, 1.0)
            }
            DriveCharacter.TAPE_WARMTH -> {
                val gain = 1.0 + drive * 5.0
                val wet = tanh(sample * gain) / tanh(gain)
                sample + drive * (wet - sample)
            }
            DriveCharacter.TUBE_ASYMMETRIC -> {
                // Asymmetric soft-clipping curve producing 2nd and 4th order even harmonics
                val gain = 1.0 + drive * 5.0
                val x = sample * gain
                val wet = if (x >= 0.0) tanh(x) else (tanh(x * 0.6) / 0.6)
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
            val window = (1.0 - (timeSeconds / durationSeconds)).coerceIn(0.0, 1.0)
            (1.0 + punch.toDouble() * window * 1.5).coerceAtLeast(0.0)
        } else 1.0

        val sustainMult = if (sustainPunch.isFinite() && sustainPunch != 0f && timeSeconds > durationSeconds) {
            val tBody = timeSeconds - durationSeconds
            val fadeIn = (tBody / 0.02).coerceIn(0.0, 1.0)
            (1.0 + sustainPunch.toDouble() * 0.8 * fadeIn).coerceAtLeast(0.0)
        } else 1.0

        return attackMult * sustainMult
    }

    /**
     * Transparent soft-knee limiter ensuring synthesizer outputs never clip past the digital ceiling.
     * Linear up to [knee] (-1.4 dBFS by default), smoothly compressing higher transients with tanh
     * towards [ceiling] (-0.45 dBFS = 0.95 by default) to preserve dynamic punch without hard flat-top clipping.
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
}
