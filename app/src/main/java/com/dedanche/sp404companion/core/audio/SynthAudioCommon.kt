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
    AMAPIANO_LOG("Amapiano Log Sub", "Log Drum", "Woody knock transient, bouncy 2nd/3rd harmonics"),
    BAILE_FUNK("Baile Funk Sub", "Baile Funk", "Tamborzao trunk punch, tube fuzz & bouncy fast drop"),
    BOOM_BAP("Boom-Bap 12-Bit Sub", "Boom-Bap", "Warm SP-1200 12-bit punch & tape saturation"),
    CLEAN_SUB("Clean Studio Sub", "Clean Sub", "Pure sub weight with 90Hz protection"),
    DETROIT_REESE("Detroit Reese", "Reese", "Tube saturation, 5th grit & LFO wobble"),
    DNB_ROLLER("DnB Sub Roller", "DnB", "Sustained sub pressure & modulated filter"),
    DUB_REGGAE("Dub & Dancehall Sub", "Dub Sub", "Heavyweight warm sine weight & bashment low-end"),
    ELECTRO_808("Electro / TR-808", "Electro 808", "Authentic clean TR-808 long boom"),
    FOOTWORK_JUKE("Footwork / Juke 808", "Footwork", "Ultra-tight 160 BPM Chicago 808 punch & crisp click"),
    FUTURE_SCOOP("Future Pitch Scoop", "Scoop", "Reverse pitch rise & resonant snap"),
    JERSEY_CLUB("Jersey Club Sub", "Jersey", "Fast bouncing club sub, sharp pitch drop & tight release"),
    LOFI_CHILL("Lo-Fi Tape Sub", "Lo-Fi", "Dusty 8-bit grit, soft attack & vinyl sub"),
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
    DORIAN("Dorian", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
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
}

/**
 * Complementary 1st-order crossover filter separating clean sub-bass (< 90 Hz)
 * from upper harmonic midrange with exact linear reconstruction (LP + HP = Input).
 */
class CleanSubCrossover(cutoffHz: Double = 90.0, sampleRate: Int = 96000) {
    private val alpha = (1.0 - exp(-2 * PI * cutoffHz.coerceIn(20.0, 500.0) / sampleRate)).coerceIn(0.0001, 0.5)
    private var lp = 0.0

    /** Returns Pair(cleanSubLowPass, midHighPass) */
    fun process(input: Double): Pair<Double, Double> {
        val safeInput = if (input.isFinite()) input else 0.0
        lp += alpha * (safeInput - lp)
        val hp = safeInput - lp
        return Pair(lp, hp)
    }
}

/**
 * 2-Pole Resonant State Variable Filter (SVF) with trapezoidal integration (Cytomic SVF).
 * Unconditionally stable across all sample rates up to Nyquist, offering continuous cutoff frequency
 * and resonance Q factor control (0.5 to 8.0).
 */
class ResonantSvf(cutoffHz: Double, resonanceQ: Double, private val sampleRate: Int = 96000) {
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

    fun process(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = 2.0 * v1 - ic1eq
        ic2eq = 2.0 * v2 - ic2eq
        return v2.coerceIn(-4.0, 4.0) // Lowpass output with safety bound
    }

    fun processBandPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = 2.0 * v1 - ic1eq
        ic2eq = 2.0 * v2 - ic2eq
        // Normalize bandpass gain by k = 1 / Q so resonant center gain stays at 0 dB (unity)
        return (k * v1).coerceIn(-4.0, 4.0)
    }

    fun processHighPass(v0: Double): Double {
        val input = if (v0.isFinite()) v0 else 0.0
        val v3 = input - ic2eq
        val v1 = a1 * ic1eq + a2 * v3
        val v2 = ic2eq + a2 * ic1eq + a3 * v3
        ic1eq = 2.0 * v1 - ic1eq
        ic2eq = 2.0 * v2 - ic2eq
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

    private fun antiderivative(x: Double): Double =
        -(2.0 / PI) * cos(x * (PI * 0.5))

    fun process(sample: Double, drive: Double): Double {
        if (!sample.isFinite()) return 0.0
        if (drive <= 0.0 || !drive.isFinite()) return sample
        val gain = 1.0 + drive * 6.0
        val x = sample * gain
        val fX = antiderivative(x)
        val dx = x - prevX
        val wet = if (abs(dx) > 1e-6) {
            (fX - prevF) / dx
        } else {
            sin(0.5 * (x + prevX) * (PI * 0.5))
        }
        prevX = x
        prevF = fX
        val autoGain = 1.0 / sqrt(1.0 + 0.6 * drive)
        val blended = sample * (1.0 - drive * 0.7) + wet * (drive * 0.7)
        return blended * autoGain
    }
}

object SynthAudioCommon {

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
