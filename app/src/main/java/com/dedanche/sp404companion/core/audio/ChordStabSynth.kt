package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Chord voicings & interval stacks (semitones above root) for the [CRD] Chord Stab & Poly-Stack Engine.
 */
enum class ChordQuality(
    val label: String,
    val shortLabel: String,
    val intervals: IntArray
) {
    MIN7("Minor 7th", "m7", intArrayOf(0, 3, 7, 10)),
    MIN9("Minor 9th", "m9", intArrayOf(0, 3, 7, 10, 14)),
    MIN11("Minor 11th", "m11", intArrayOf(0, 7, 10, 14, 17)),
    MAJ7("Major 7th", "M7", intArrayOf(0, 4, 7, 11)),
    MAJ9("Major 9th", "M9", intArrayOf(0, 4, 7, 11, 14)),
    DOM9("Dominant 9th", "9", intArrayOf(0, 4, 7, 10, 14)),
    SUS2("Suspended 2nd", "sus2", intArrayOf(0, 2, 7, 14)),
    SUS4_7("7th Sus 4", "7sus4", intArrayOf(0, 5, 7, 10, 14)),
    POWER_OCT("Power / Fifth Stack", "5+8", intArrayOf(0, 7, 12, 19)),
    DUB_MIN_INV("Dub Drop-2 Minor", "m7/i", intArrayOf(-5, 0, 3, 7, 10)),
    DIM7("Diminished 7th", "dim7", intArrayOf(0, 3, 6, 9))
}

/**
 * Polyphonic hardware / acoustic instrument synthesis model per chord voice.
 */
enum class PolyStackTimbre(val label: String, val shortLabel: String) {
    JAZZ_TAPE_RHODES("Warm Tape EP / Tine", "Tape EP"),
    JUNO_CHORUS_SAW("Juno Poly-Saw Stack", "Juno Saw"),
    M1_HOUSE_ORGAN("90s House Organ / M1", "M1 Organ"),
    DUB_TECHNO_CHORD("Dub Techno Tape Chord", "Dub Cord"),
    BRASS_ORCH_HIT("Rompler Brass / Orch Hit", "Orch Hit"),
    LOFI_VINYL_SAMPLE("SP-303 Vinyl Resample", "Vinyl Cr"),
    DARK_DRILL_CHOIR("Dark Choir / Pad Stab", "Drk Pad"),
    SUPER_RAVE_STAB("90s Rave / Hoover Stab", "Rave Stb")
}

/**
 * 11 sound-design genres (+ ANY wildcard) for the [CRD] Chord Stab & Tape/Rompler Poly-Stack Engine.
 */
enum class ChordStabGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Chord Style (Wildcard)", "Any CRD", "Picks a fresh 16-pad chord & rompler chop bank each roll"),
    DUB_TECHNO("Deep Dub Techno", "Dub Tech", "Minor 9/11 chords through dark tape echo & warm LPF tails"),
    HOUSE_90S_M1("90s House & Garage Organ", "90s House", "Classic M1 organ stabs, Juno minor 7ths & soulful M7 chops"),
    LOFI_JAZZ_SP("Lo-Fi Jazz & SP-303 Chops", "LoFi Jazz", "Warm tape Rhodes m9/M9, dusty vinyl flutter & smoky chops"),
    NEO_SOUL_CHORD("Neo-Soul & Rhodes Keys", "Neo-Soul", "Lush m11, M9 & 7sus4 tine electric piano poly chop bank"),
    DETROIT_RAVE("Detroit Techno & Rave Stabs", "Rave Stab", "Minor power stacks, hoover chords & classic orchestra hits"),
    TRANCE_EUPHORIA("Euphoric Trance & SuperSaw", "Trance", "Lush detuned Juno supersaw M7/m9 progression stabs & plucks"),
    BOOM_BAP_SOUL("Boom-Bap Vinyl Sample Chops", "Soul Chop", "90s sampled dom9/m7 horn & EP hits with 12-bit SP crunch"),
    TRAP_DARK_PAD("Dark Trap & Plugg Choir", "Dark Pad", "Minor & dim7 detuned bell/choir stabs, sub roots & inverse flips"),
    SYNTHWAVE_BRASS("80s Synthwave Brass & Poly", "80s Poly", "Analog brassy M7/sus2 saw stacks, BBD chorus & pitch drops"),
    UKG_SPEED_CHORD("UKG & Speed Garage", "UKG Chord", "Snappy m7 organs, minor drop-2 inversions & punchy 2-step hits"),
    DANCEHALL_90S("90s Dancehall Organ & Brass", "90s Dancehall", "Skanking M1 organ chords, Kingston brass hits & dub tape echo tails")
}

data class ChordStabPatch(
    val rootMidi: Int = 60,
    val quality: ChordQuality = ChordQuality.MIN7,
    val inversion: Int = 0,
    val timbre: PolyStackTimbre = PolyStackTimbre.JAZZ_TAPE_RHODES,
    val decayMs: Float = 380f,
    val unisonDetuneCents: Float = 12f,
    val chorusMix: Float = 0.35f,
    val tapeEchoMix: Float = 0.25f,
    val tapeEchoMs: Float = 185f,
    val wowFlutter: Float = 0.14f,
    val strumMs: Float = 0.0f,
    val stereoPingPongTap: Boolean = true,
    val spreadVoicing: Boolean = false,
    val cutoffHz: Float = 2800f,
    val resonance: Float = 1.45f,
    val filterEnvSemi: Float = 18f,
    val filterDecayMs: Float = 160f,
    val pitchSweepSemi: Float = 0f,
    val pitchDecayMs: Float = 26f,
    val attackMs: Float = 2.0f,
    val noiseMix: Float = 0.05f,
    val drive: Float = 0.20f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val transientPunch: Float = 0.18f,
    val level: Float = 0.86f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val seed: Int = 1
)

/**
 * Pure Kotlin [CRD] True-Polyphonic Instrument, Chord Stab & Tape/Rompler Poly-Stack Synthesizer.
 *
 * Built from zero with true per-voice polyphonic filters/envelopes and 8 bespoke synthesis engines:
 * - JAZZ_TAPE_RHODES: Railsback stretch-tuned Fender Rhodes tonebar + clamped-rod steel tines (6.272x, 13.92x),
 *   velocity-driven asymmetric magnetic pickup bark, felt hammer thump, suitcase preamp saturation & tremolo.
 * - JUNO_CHORUS_SAW: Phase-locked Roland Juno-60/106 DCO (saw + LFO PWM pulse + -1 oct square sub),
 *   true per-voice 4-pole 24 dB/oct IR3109 VCF with analog component tolerance, HPF bass boost, and BBD chorus.
 * - M1_HOUSE_ORGAN: 90s M1/Hammond 16'+8'+4'+2-2/3'+2' drawbars, 32 ms 3rd-harmonic percussion,
 *   key-click mechanical transient, and dual-rotor 800 Hz crossover Leslie Doppler horn + bass drum cabinet.
 * - DUB_TECHNO_CHORD: Prophet/DX7 hybrid (detuned saw/pulse + glassy 3x FM bell shimmer), per-voice 24 dB
 *   analog filter sweeps, 4-stage allpass-dispersed Spring Reverb tank, and wow-modulated 3-head RE-201 Space Echo.
 * - BRASS_ORCH_HIT: Fairlight/S950 Orchestra Hit with register-orchestrated Burgers-Fubini brass + bowed strings
 *   + bow-rosin attack transient + pitched Timpani/Gran Cassa impact + cymbal splash + scoring hall bloom.
 * - LOFI_VINYL_SAMPLE: Sampled Wurlitzer/Rhodes + cup-muted horn ensemble through SP-303 Vinyl Sim bus
 *   compression, RIAA/stylus cartridge EQ, multi-scale vinyl dust/pops, and tape azimuth flutter.
 * - DARK_DRILL_CHOIR: Glottal choir with delayed vocal vibrato & breath aspiration split across Male (bass/tenor)
 *   and Female (alto/soprano) morphing 3-formant vocal tracts ("Ooh" <-> "Ah") + dark plugg bell + cathedral tail.
 * - SUPER_RAVE_STAB: 5-oscillator JP-8000 SuperSaw (with side-oscillator low-mud trim) + swept Alpha-Juno PWM
 *   Hoover sub-layer, per-voice 24 dB rave filters, tight 66 Hz punch HPF, and warehouse room reflections.
 */
object ChordStabSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val INV_TWO_PI = 1.0 / TWO_PI
    private const val LN2 = 0.6931471805599453

    private val SUPERSAW_OFFSETS = doubleArrayOf(-1.0, -0.43, 0.0, 0.43, 1.0)
    private val SUPERSAW_GAINS = doubleArrayOf(0.24, 0.28, 0.36, 0.28, 0.24)

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: ChordStabGenre, random: Random = Random.Default): ChordStabGenre {
        if (genre != ChordStabGenre.ANY) return genre
        val candidates = ChordStabGenre.entries.filter { it != ChordStabGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Computes sorted semitone offsets for [intervals] shifted by [inversion] rotations,
     * with optional [spread] Drop-2+4 / open-10th register spacing.
     */
    internal fun voicedIntervals(intervals: IntArray, inversion: Int, spread: Boolean = false): IntArray {
        if (intervals.isEmpty()) return intArrayOf(0)
        val inv = inversion.coerceIn(-3, 3)
        val n = intervals.size
        val out = IntArray(n) { i ->
            val rawIdx = i + inv
            val oct = floor(rawIdx.toDouble() / n).toInt()
            val modIdx = ((rawIdx % n) + n) % n
            intervals[modIdx] + oct * 12
        }
        out.sort()
        if (spread && out.size >= 4) {
            val candidate = out[1] + 12
            if (out.none { it == candidate }) {
                out[1] = candidate
                out.sort()
            }
        }
        return out
    }

    private fun polyBlep(t: Double, dt: Double): Double {
        if (dt <= 0.0) return 0.0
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

    private fun bandlimitedSaw(phase: Double, inc: Double): Double {
        var s = 2.0 * phase - 1.0
        s -= polyBlep(phase, inc)
        return s
    }

    private fun bandlimitedPulse(phase: Double, inc: Double, width: Double): Double {
        var p = if (phase < width) 1.0 else -1.0
        p += polyBlep(phase, inc)
        var pFall = phase - width
        if (pFall < 0.0) pFall += 1.0
        p -= polyBlep(pFall, inc)
        return p
    }

    private fun nextPow2(n: Int): Int {
        var p = 16
        while (p < n && p < 131072) p = p shl 1
        return p
    }

    private fun hermiteRead(buf: DoubleArray, mask: Int, pos: Double): Double {
        val idx1 = floor(pos).toInt()
        val t = pos - idx1
        val y0 = buf[(idx1 - 1) and mask]
        val y1 = buf[idx1 and mask]
        val y2 = buf[(idx1 + 1) and mask]
        val y3 = buf[(idx1 + 2) and mask]
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * t + c2) * t + c1) * t + y1
    }

    /**
     * Renders a [ChordStabPatch] at 2x oversampling (96 kHz) and decimates to 48 kHz mono 16-bit PCM.
     */
    fun render(patch: ChordStabPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val vPatch = patch.validated()
        if (velocity <= 0 || vPatch.level <= 0f) return ShortArray(0)
        return ChordSession(vPatch, velocity, checkCancelled).execute()
    }

    private class ChordSession(
        private val vPatch: ChordStabPatch,
        velocity: Int,
        private val checkCancelled: () -> Unit
    ) {

        val rng = FastAudioRng(vPatch.seed.toLong() xor 0x9E3779B97F4A7C15uL.toLong())
        val rootMidi = vPatch.rootMidi.coerceIn(24, 84)
        val invIntervals = voicedIntervals(vPatch.quality.intervals, vPatch.inversion, vPatch.spreadVoicing)
        val timbre = vPatch.timbre

        val staccatoMult = when (vPatch.articulation) {
            VoiceArticulation.MUTED -> 0.36
            VoiceArticulation.SLAP -> 0.72
            else -> 1.0
        }
        val decaySec = (vPatch.decayMs.bounded(380f, 45f, 2200f) / 1000.0) * staccatoMult
        val detuneCents = vPatch.unisonDetuneCents.bounded(12f, 0f, 45f).toDouble()
        val chorusMix = vPatch.chorusMix.bounded(0.35f, 0f, 1f).toDouble()
        val tapeEchoMix = vPatch.tapeEchoMix.bounded(0.25f, 0f, 0.85f).toDouble()
        val tapeEchoSec = vPatch.tapeEchoMs.bounded(185f, 40f, 450f) / 1000.0
        val wowFlutter = vPatch.wowFlutter.bounded(0.14f, 0f, 1f).toDouble()
        val strumSec = vPatch.strumMs.bounded(0f, 0f, 28f) / 1000.0
        val isReverse = vPatch.articulation == VoiceArticulation.BACKWARD

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.15)
        val baseCutoffHz = vPatch.cutoffHz.bounded(2800f, 280f, 18500f).toDouble() * (0.58 + 0.42 * dynamic)
        val resonanceQ = vPatch.resonance.bounded(1.45f, 0.5f, 5.5f).toDouble()
        val filterEnvSemi = vPatch.filterEnvSemi.bounded(18f, -24f, 48f).toDouble() *
            (0.54 + 0.46 * dynamic) *
            (if (vPatch.articulation == VoiceArticulation.SLAP) 1.25 else 1.0)
        val filterDecaySec = (vPatch.filterDecayMs.bounded(160f, 8f, 1200f) / 1000.0) * staccatoMult
        val pitchSweepSemi = vPatch.pitchSweepSemi.bounded(0f, -12f, 24f).toDouble()
        val pitchDecaySec = vPatch.pitchDecayMs.bounded(26f, 4f, 300f) / 1000.0
        val attackSec = (vPatch.attackMs.bounded(2.0f, 0.3f, 120f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 0.75) *
            (if (vPatch.articulation == VoiceArticulation.MUTED) 0.5 else 1.0)
        val noiseMix = vPatch.noiseMix.bounded(0.05f, 0f, 0.6f).toDouble()
        val drive = vPatch.drive.bounded(0.20f, 0f, 1f).toDouble()
        val level = vPatch.level.bounded(0.86f, 0f, 1f).toDouble()
        val transientPunch = vPatch.transientPunch.bounded(0.18f, -1f, 1f).toDouble()

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val invRenderRate = 1.0 / renderRate

        val echoFeedback = (0.30 + tapeEchoMix * 0.42).coerceIn(0.14, 0.60)
        val echoRepeatsSec = if (tapeEchoMix > 0.04) {
            (ln(0.008) / ln(echoFeedback.coerceAtMost(0.65))).coerceIn(2.0, 5.5) * tapeEchoSec
        } else 0.0
        val echoTailSec = if (tapeEchoMix > 0.04) decaySec * 0.85 + echoRepeatsSec else 0.0

        val dryTechnicalPatch = chorusMix <= 1e-4 && tapeEchoMix <= 1e-4 && noiseMix <= 1e-4 && detuneCents <= 0.1
        val roomMix = if (dryTechnicalPatch) {
            0.0
        } else when (timbre) {
            PolyStackTimbre.BRASS_ORCH_HIT -> 0.28
            PolyStackTimbre.DARK_DRILL_CHOIR -> 0.32
            PolyStackTimbre.DUB_TECHNO_CHORD -> 0.24
            PolyStackTimbre.SUPER_RAVE_STAB -> 0.18
            PolyStackTimbre.JAZZ_TAPE_RHODES, PolyStackTimbre.LOFI_VINYL_SAMPLE -> 0.14
            PolyStackTimbre.M1_HOUSE_ORGAN -> 0.12
            PolyStackTimbre.JUNO_CHORUS_SAW -> 0.14
        }
        val useSpringTank = !dryTechnicalPatch && timbre == PolyStackTimbre.DUB_TECHNO_CHORD
        val roomTailSec = if (roomMix > 1e-4) (if (useSpringTank) 0.16 else 0.12) else 0.0
        val maxStrumSec = (invIntervals.size - 1).coerceAtLeast(0) * strumSec
        val baseTotalSec = max(decaySec * (if (isReverse) 1.15 else 2.35) + maxStrumSec + roomTailSec, echoTailSec) + 0.06
        val totalSec = baseTotalSec.coerceIn(0.09, 2.70)
        val length = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(1)
        val renderLen = length * oversample
        val pcm = ShortArray(length)

        val addSubNote = timbre in setOf(
            PolyStackTimbre.BRASS_ORCH_HIT,
            PolyStackTimbre.SUPER_RAVE_STAB,
            PolyStackTimbre.DUB_TECHNO_CHORD
        ) && rootMidi >= 42
        val voiceCount = invIntervals.size + (if (addSubNote) 1 else 0)

        // True polyphonic per-voice state (filters, filter envelopes, analog tolerance, key-scaled decay)
        val useFourPole = timbre in setOf(
            PolyStackTimbre.JUNO_CHORUS_SAW,
            PolyStackTimbre.DUB_TECHNO_CHORD,
            PolyStackTimbre.SUPER_RAVE_STAB,
            PolyStackTimbre.BRASS_ORCH_HIT
        )
        val stage1Q = if (useFourPole) (0.72 + (resonanceQ - 0.5) * 0.55).coerceIn(0.65, 3.8) else resonanceQ
        val stage2Q = if (useFourPole) (0.68 + (resonanceQ - 0.5) * 0.42).coerceIn(0.65, 3.2) else 0.707

        val voiceMidi = IntArray(voiceCount)
        val voiceBaseHz = DoubleArray(voiceCount)
        val voiceBaseInc = DoubleArray(voiceCount)
        val voicePhaseA = DoubleArray(voiceCount)
        val voicePhaseB = DoubleArray(voiceCount)
        val voicePhaseC = DoubleArray(voiceCount)
        val voicePhaseTine1 = DoubleArray(voiceCount)
        val voicePhaseTine2 = DoubleArray(voiceCount)
        val voicePhaseSub = DoubleArray(voiceCount)
        val voiceVibPhase = DoubleArray(voiceCount)
        val voiceVibInc = DoubleArray(voiceCount)
        val voiceGain = DoubleArray(voiceCount)
        val voiceDetuneMult = DoubleArray(voiceCount)
        val voiceHighHarmAtten = DoubleArray(voiceCount)
        val voiceStartSample = IntArray(voiceCount)
        val voiceHoldSamples = IntArray(voiceCount)
        val voiceAmpEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceDecayStep = DoubleArray(voiceCount)
        val voiceFilterEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceFilterDecayStep = DoubleArray(voiceCount)
        val voiceCutoffTolerance = DoubleArray(voiceCount)
        val voiceLastFiltEnv = DoubleArray(voiceCount) { -2.0 }
        val voiceSvf1 = Array(voiceCount) { ResonantSvf(baseCutoffHz, stage1Q, renderRate) }
        val voiceSvf2 = if (useFourPole) Array(voiceCount) { ResonantSvf(baseCutoffHz, stage2Q, renderRate) } else emptyArray()
        val voiceTineEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceTine2Env = DoubleArray(voiceCount) { 1.0 }
        val voiceHammerEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceKeyVel = DoubleArray(voiceCount)

        val isSuperRave = timbre == PolyStackTimbre.SUPER_RAVE_STAB
        val superPhases = if (isSuperRave) DoubleArray(voiceCount * 5) else DoubleArray(0)
        val superDetuneMults = if (isSuperRave) DoubleArray(voiceCount * 5) else DoubleArray(0)
        // JP-8000 SuperSaw side-oscillator low-cut state (prevents low-mid mud on stacked chords)
        val superSideLp = if (isSuperRave) DoubleArray(voiceCount) else DoubleArray(0)
        val superSideHpAlpha = (1.0 - exp(-TWO_PI * 190.0 * invRenderRate)).coerceIn(0.001, 0.25)

        val holdFraction = when {
            isReverse || vPatch.articulation == VoiceArticulation.MUTED -> 0.0
            timbre in setOf(
                PolyStackTimbre.JAZZ_TAPE_RHODES,
                PolyStackTimbre.M1_HOUSE_ORGAN,
                PolyStackTimbre.DARK_DRILL_CHOIR,
                PolyStackTimbre.LOFI_VINYL_SAMPLE
            ) -> 0.18
            timbre == PolyStackTimbre.BRASS_ORCH_HIT -> 0.22
            else -> 0.05
        }
        val voiceAttackSamples = max(24, (attackSec * renderRate).roundToInt())
        val invVoiceAttackSamples = 1.0 / voiceAttackSamples
        val hasAnalogSpread = detuneCents > 0.1 || strumSec > 1e-4
        val subMidi = (rootMidi + invIntervals.first() - 12).coerceIn(24, 72)

        init {
        for (v in invIntervals.indices) {
            val midi = (rootMidi + invIntervals[v]).coerceIn(20, 108)
            // Subtle Railsback piano stretch tuning on Rhodes & Vinyl EP (+2.2c/oct above C4, -1.2c/oct below)
            val stretchCents = if (hasAnalogSpread && timbre in setOf(PolyStackTimbre.JAZZ_TAPE_RHODES, PolyStackTimbre.LOFI_VINYL_SAMPLE)) {
                val octFromC4 = (midi - 60) / 12.0
                if (octFromC4 >= 0.0) octFromC4 * octFromC4 * 2.1 else -octFromC4 * octFromC4 * 1.1
            } else 0.0
            val hz = Sub808Synth.noteToHz(midi) * 2.0.pow(stretchCents / 1200.0)
            voiceMidi[v] = midi
            voiceBaseHz[v] = hz
            voiceBaseInc[v] = hz * invRenderRate
            val zeroPhaseLock = detuneCents <= 0.1 && timbre == PolyStackTimbre.M1_HOUSE_ORGAN
            voicePhaseA[v] = if (zeroPhaseLock) 0.0 else rng.nextUnitDouble()
            voicePhaseB[v] = if (zeroPhaseLock) 0.0 else rng.nextUnitDouble()
            voicePhaseC[v] = rng.nextUnitDouble()
            voicePhaseTine1[v] = rng.nextUnitDouble()
            voicePhaseTine2[v] = rng.nextUnitDouble()
            voicePhaseSub[v] = voicePhaseA[v]
            voiceVibPhase[v] = rng.nextUnitDouble()
            voiceVibInc[v] = (4.6 + rng.nextUnitDouble() * 1.1) * invRenderRate

            val registerTilt = when {
                v == 0 -> 1.06
                v == invIntervals.lastIndex && invIntervals.size >= 4 -> 0.95
                else -> 0.96 - v * 0.025
            }
            val humanVel = if (hasAnalogSpread) (0.91 + rng.nextUnitDouble() * 0.18) else 1.0
            voiceKeyVel[v] = (dynamic * humanVel).coerceIn(0.15, 1.12)
            voiceGain[v] = registerTilt * humanVel

            val spreadSign = if ((v and 1) == 0) 1.0 else -1.0
            val spreadScale = 0.58 + (v % 3) * 0.20
            voiceDetuneMult[v] = 2.0.pow((detuneCents * spreadSign * spreadScale) / 1200.0)
            voiceHighHarmAtten[v] = 1.0 - ((hz - 820.0) / 2300.0).coerceIn(0.0, 0.74)

            val strumJitterSec = if (strumSec > 1e-4 && v > 0) rng.nextSignedDouble() * strumSec * 0.14 else 0.0
            val startSec = (v * strumSec + strumJitterSec).coerceAtLeast(0.0)
            voiceStartSample[v] = (startSec * renderRate).roundToInt()

            val keyScale = 2.0.pow(((60 - midi) / 40.0).coerceIn(-0.42, 0.32))
            val voiceDecaySec = (decaySec * keyScale).coerceAtLeast(0.035)
            voiceHoldSamples[v] = (voiceDecaySec * holdFraction * renderRate).roundToInt()
            voiceDecayStep[v] = exp(-1.0 / (voiceDecaySec * renderRate))

            // Analog poly-synth per-voice VCF component tolerance (±4.5% cutoff, ±5% filter decay)
            val vFiltTol = if (hasAnalogSpread) (0.955 + rng.nextUnitDouble() * 0.09) else 1.0
            val vFiltDecTol = if (hasAnalogSpread) (0.95 + rng.nextUnitDouble() * 0.10) else 1.0
            voiceCutoffTolerance[v] = vFiltTol
            voiceFilterDecayStep[v] = exp(-1.0 / ((filterDecaySec * vFiltDecTol).coerceAtLeast(0.008) * renderRate))

            if (isSuperRave) {
                val effDetune = max(8.0, detuneCents)
                for (s in 0 until 5) {
                    val idx = v * 5 + s
                    superPhases[idx] = rng.nextUnitDouble()
                    superDetuneMults[idx] = 2.0.pow((SUPERSAW_OFFSETS[s] * effDetune) / 1200.0)
                }
            }
        }

        if (addSubNote) {
            val subIdx = voiceCount - 1
            val subHz = Sub808Synth.noteToHz(subMidi)
            voiceMidi[subIdx] = subMidi
            voiceBaseHz[subIdx] = subHz
            voiceBaseInc[subIdx] = subHz * invRenderRate
            voicePhaseA[subIdx] = 0.0
            voicePhaseB[subIdx] = 0.25
            voicePhaseC[subIdx] = 0.0
            voicePhaseSub[subIdx] = 0.0
            voiceKeyVel[subIdx] = dynamic
            voiceGain[subIdx] = 0.62
            voiceDetuneMult[subIdx] = 2.0.pow((detuneCents * 0.22) / 1200.0)
            voiceHighHarmAtten[subIdx] = 1.0
            voiceStartSample[subIdx] = 0
            voiceHoldSamples[subIdx] = (decaySec * holdFraction * renderRate).roundToInt()
            voiceDecayStep[subIdx] = exp(-1.0 / ((decaySec * 1.12).coerceAtLeast(0.04) * renderRate))
            voiceCutoffTolerance[subIdx] = 0.92
            voiceFilterDecayStep[subIdx] = exp(-1.0 / (filterDecaySec * renderRate))
            if (isSuperRave) {
                for (s in 0 until 5) {
                    val idx = subIdx * 5 + s
                    superPhases[idx] = rng.nextUnitDouble()
                    superDetuneMults[idx] = 2.0.pow((SUPERSAW_OFFSETS[s] * max(5.0, detuneCents * 0.5)) / 1200.0)
                }
            }
        }
        }
        val voiceNorm = 0.72 / sqrt(voiceGain.sumOf { it * it }.coerceAtLeast(1.0))

        // Timbre-specific acoustic/hardware coloration filters
        val rhodesWarmth = ResonantSvf(250.0, 1.2, renderRate)
        val rhodesReed = ResonantSvf(1080.0, 1.5, renderRate)
        val junoHpf = BiquadFilter(72.0, renderRate, highPass = true, q = 0.78)
        val junoBassBoost = ResonantSvf(135.0, 1.5, renderRate)
        val organCabinet = ResonantSvf(680.0, 1.6, renderRate)
        val keyClickFilter = ResonantSvf(2350.0, 1.6, renderRate)
        val leslieXoverLp = BiquadFilter(800.0, renderRate, highPass = false, q = 0.707)
        val leslieXoverHp = BiquadFilter(800.0, renderRate, highPass = true, q = 0.707)
        val useLeslie = timbre == PolyStackTimbre.M1_HOUSE_ORGAN && chorusMix > 0.04
        val leslieBufSize = nextPow2((0.008 * renderRate).roundToInt() + 16)
        val leslieBuf = if (useLeslie) DoubleArray(leslieBufSize) else DoubleArray(0)
        val leslieMask = leslieBufSize - 1
        var leslieWrite = 0
        var leslieHornPhase = rng.nextUnitDouble()
        var leslieDrumPhase = rng.nextUnitDouble()
        val leslieHornInc = 6.15 * invRenderRate
        val leslieDrumInc = 5.28 * invRenderRate

        val stringFormant1 = ResonantSvf(440.0, 1.8, renderRate)
        val stringFormant2 = ResonantSvf(1280.0, 2.1, renderRate)
        val brassFormantLow = ResonantSvf(420.0, 1.7, renderRate)
        val brassFormantHi = ResonantSvf(1180.0, 2.1, renderRate)
        val bowRosinFilter = ResonantSvf(4100.0, 1.6, renderRate)
        val cymbalFilter = ResonantSvf(5400.0, 1.3, renderRate)
        val vinylRumbleHpf = BiquadFilter(88.0, renderRate, highPass = true, q = 0.72)
        val vinylChest = ResonantSvf(265.0, 1.4, renderRate)
        val vinylStylusLpf = ResonantSvf(5400.0, 0.75, renderRate)
        val vinylHornFormant = ResonantSvf(820.0, 2.2, renderRate)
        var sp303CompEnv = 0.0
        val sp303Atk = 1.0 - exp(-1.0 / (0.006 * renderRate))
        val sp303Rel = 1.0 - exp(-1.0 / (0.095 * renderRate))

        // Dual-register vocal tracts for DARK_DRILL_CHOIR: Male (Bass/Tenor) + Female (Alto/Soprano)
        val choirMaleF1 = ResonantSvf(320.0, 3.2, renderRate)
        val choirMaleF2 = ResonantSvf(760.0, 3.4, renderRate)
        val choirMaleF3 = ResonantSvf(2250.0, 2.9, renderRate)
        val choirFemF1 = ResonantSvf(410.0, 3.3, renderRate)
        val choirFemF2 = ResonantSvf(1020.0, 3.5, renderRate)
        val choirFemF3 = ResonantSvf(2720.0, 3.0, renderRate)
        val raveHpf = BiquadFilter(66.0, renderRate, highPass = true, q = 0.80)

        // Orchestral Timpani / Gran Cassa + Bow Rosin + Cymbal impact for BRASS_ORCH_HIT
        val isOrchHit = timbre == PolyStackTimbre.BRASS_ORCH_HIT
        val timpaniBaseHz = Sub808Synth.noteToHz(((rootMidi % 12) + 36).coerceIn(32, 46))
        var timpaniPhase = 0.0
        var timpaniEnv = if (isOrchHit && !isReverse) 1.0 else 0.0
        var timpaniPitchEnv = 1.0
        val timpaniDecayStep = exp(-1.0 / (0.145 * renderRate))
        val timpaniPitchStep = exp(-1.0 / (0.026 * renderRate))
        var cymbalEnv = if (isOrchHit && !isReverse) 1.0 else 0.0
        val cymbalDecayStep = exp(-1.0 / (0.058 * renderRate))
        var rosinEnv = if (isOrchHit && !isReverse) 1.0 else 0.0
        val rosinDecayStep = exp(-1.0 / (0.024 * renderRate))

        // 3-Phase Solina/Juno BBD Ensemble Chorus with Hermite read + 6.8 kHz BBD anti-alias LP
        val chorusBufSize = nextPow2((0.026 * renderRate).roundToInt() + 16)
        val chorusBuf = if (chorusMix > 0.01) DoubleArray(chorusBufSize) else DoubleArray(0)
        val chorusMask = chorusBufSize - 1
        var chorusWrite = 0
        var chorusPhase = rng.nextUnitDouble()
        val chorusInc = (if (timbre == PolyStackTimbre.JUNO_CHORUS_SAW) 0.54 else 0.68) * invRenderRate
        var bbdLpState = 0.0
        val bbdLpAlpha = (1.0 - exp(-TWO_PI * 6800.0 * invRenderRate)).coerceIn(0.05, 0.92)

        // Multi-head wow-modulated RE-201 Space Echo
        val useEcho = tapeEchoMix > 0.01
        val echoNominalSamples = (tapeEchoSec * renderRate).roundToInt().coerceIn(64, renderRate)
        val echoBufSize = nextPow2(echoNominalSamples + (0.012 * renderRate).roundToInt() + 16)
        val echoBuf = if (useEcho) DoubleArray(echoBufSize) else DoubleArray(0)
        val echoMask = echoBufSize - 1
        var echoWrite = 0
        var echoLpState = 0.0
        var echoHpLpState = 0.0
        var echoWowPhase = rng.nextUnitDouble()
        val echoWowInc = 1.15 * invRenderRate
        val echoLpAlpha = 1.0 - exp(-TWO_PI * 2450.0 * invRenderRate)
        val echoHpAlpha = 1.0 - exp(-TWO_PI * 155.0 * invRenderRate)

        // 4-stage allpass-dispersed Spring Reverb Tank for DUB_TECHNO_CHORD
        val springDelay = (0.0313 * renderRate).roundToInt().coerceAtLeast(32)
        val springSize = nextPow2(springDelay + 16)
        val springBuf = if (useSpringTank) DoubleArray(springSize) else DoubleArray(0)
        val springMask = springSize - 1
        var springWrite = 0
        var springLp = 0.0
        var springHp = 0.0
        val springLpAlpha = (1.0 - exp(-TWO_PI * 3100.0 * invRenderRate)).coerceIn(0.02, 0.85)
        val springHpAlpha = (1.0 - exp(-TWO_PI * 240.0 * invRenderRate)).coerceIn(0.002, 0.25)
        // 4 cascaded dispersion allpasses create authentic spring-tank metallic chirp ("boing")
        val spApX = DoubleArray(4)
        val spApY = DoubleArray(4)
        val spApCoeff = -0.64

        // Acoustic room / hall / cathedral diffusion stage
        val roomBufSize = nextPow2((0.046 * renderRate).toInt() + 16)
        val roomBuf = if (roomMix > 1e-4) DoubleArray(roomBufSize) else DoubleArray(0)
        val roomMask = roomBufSize - 1
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = (1.0 - exp(-TWO_PI * 3500.0 * invRenderRate)).coerceIn(0.02, 0.85)
        val roomTaps = intArrayOf(
            (0.0067 * renderRate).roundToInt().coerceAtLeast(1),
            (0.0117 * renderRate).roundToInt().coerceAtLeast(2),
            (0.0173 * renderRate).roundToInt().coerceAtLeast(3),
            (0.0239 * renderRate).roundToInt().coerceAtLeast(4),
            (0.0311 * renderRate).roundToInt().coerceAtLeast(5),
            (0.0383 * renderRate).roundToInt().coerceAtLeast(6)
        )
        val roomGains = doubleArrayOf(0.32, -0.26, 0.23, -0.19, 0.15, -0.12)
        val diffDelayA = (0.0367 * renderRate).roundToInt().coerceAtLeast(16)
        val diffDelayB = (0.0491 * renderRate).roundToInt().coerceAtLeast(20)
        val diffSizeA = nextPow2(diffDelayA + 8)
        val diffSizeB = nextPow2(diffDelayB + 8)
        val diffBufA = if (roomMix > 1e-4) DoubleArray(diffSizeA) else DoubleArray(0)
        val diffBufB = if (roomMix > 1e-4) DoubleArray(diffSizeB) else DoubleArray(0)
        val diffMaskA = diffSizeA - 1
        val diffMaskB = diffSizeB - 1
        var diffWriteA = 0
        var diffWriteB = 0
        var diffLpA = 0.0
        var diffLpB = 0.0
        val diffDampAlpha = (1.0 - exp(-TWO_PI * 2550.0 * invRenderRate)).coerceIn(0.015, 0.75)
        val diffFeedback = when (timbre) {
            PolyStackTimbre.DARK_DRILL_CHOIR, PolyStackTimbre.BRASS_ORCH_HIT -> 0.43
            PolyStackTimbre.DUB_TECHNO_CHORD -> 0.34
            else -> 0.22
        }

        // Envelopes & LFOs
        val globalAmpDecayStep = exp(-1.0 / (decaySec * renderRate))
        val pitchDecayStep = exp(-1.0 / (pitchDecaySec * renderRate))
        val tine1DecayStep = exp(-1.0 / ((if (timbre == PolyStackTimbre.M1_HOUSE_ORGAN) 0.032 else 0.068) * renderRate))
        val tine2DecayStep = exp(-1.0 / (0.018 * renderRate))
        val hammerDecayStep = exp(-1.0 / (0.007 * renderRate))
        val keyClickDecayStep = exp(-1.0 / (0.0042 * renderRate))

        var globalAmpEnv = 1.0
        val hasPitchSweep = abs(pitchSweepSemi) > 0.05
        var pitchEnv = if (hasPitchSweep) 1.0 else 0.0
        var tineGlobalEnv = 1.0
        var keyClickEnv = 1.0

        var wowPhaseSlow = rng.nextUnitDouble()
        var wowPhaseFast = rng.nextUnitDouble()
        val wowIncSlow = 0.78 * invRenderRate
        val wowIncFast = 5.20 * invRenderRate
        var modLfoPhase = rng.nextUnitDouble()
        val modLfoInc = when (timbre) {
            PolyStackTimbre.SUPER_RAVE_STAB -> 4.6 * invRenderRate
            PolyStackTimbre.M1_HOUSE_ORGAN -> 5.6 * invRenderRate
            PolyStackTimbre.JAZZ_TAPE_RHODES -> 4.4 * invRenderRate
            else -> 0.85 * invRenderRate
        }
        var choirMorphPhase = rng.nextUnitDouble()
        val choirMorphInc = 0.42 * invRenderRate

        var noiseLpState = 0.0
        val noiseHpAlpha = 1.0 - exp(-TWO_PI * 1650.0 * invRenderRate)
        var crackleLp = 0.0
        val crackleAlpha = 1.0 - exp(-TWO_PI * 3800.0 * invRenderRate)

        val lowestActiveMidi = if (addSubNote) min(rootMidi + invIntervals.first(), subMidi) else (rootMidi + invIntervals.first())
        val minNoteHz = Sub808Synth.noteToHz(lowestActiveMidi)
        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = vPatch.driveCharacter,
            vintageMode = vPatch.vintageMode,
            filterType = vPatch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = minNoteHz < 140.0
        )

        val releaseSamples = minOf(280, length / 5).toDouble().coerceAtLeast(10.0)
        val invReleaseSamples = 1.0 / releaseSamples
        val reverseDecayStep = exp(-1.0 / (0.014 * renderRate))
        var reverseTailEnv = 1.0
        val invAttackSec = 1.0 / attackSec
        val invDecaySec = 1.0 / decaySec
        val invNyquistFade = 1.0 / 0.035
        val maxBbdDelay = (chorusBufSize - 6).toDouble()

        val useChorus = chorusMix > 0.01
        val useWow = wowFlutter > 0.01
        val isVinyl = timbre == PolyStackTimbre.LOFI_VINYL_SAMPLE
        val useAzimuthDip = isVinyl && wowFlutter > 0.05
        val useNoise = noiseMix > 1e-4
        val keyClickAmount = if (timbre == PolyStackTimbre.M1_HOUSE_ORGAN) {
            (noiseMix * 1.4 + max(0.0, transientPunch) * 0.55).coerceIn(0.0, 0.85)
        } else 0.0

        val pitchScaleLn2 = (pitchSweepSemi / 12.0) * LN2
        var maxVoiceStartSample = 0
        init {
            for (v in 0 until voiceCount) {
                if (voiceStartSample[v] > maxVoiceStartSample) maxVoiceStartSample = voiceStartSample[v]
            }
        }
        val minVoicesDoneSample = maxVoiceStartSample + voiceAttackSamples
        val quietThresholdFrames = if (useEcho) {
            ((tapeEchoSec * 1.15 + 0.045) * SAMPLE_RATE).roundToInt().coerceAtLeast(1920)
        } else {
            1920 // 40 ms
        }
        var quietFrames = 0
        var renderedFrames = length

        var chordFilteredSum = 0.0
        var orchBrassLowSum = 0.0
        var orchBrassHiSum = 0.0
        var orchStringSum = 0.0
        var vinylHornSum = 0.0
        var choirMaleSum = 0.0
        var choirFemSum = 0.0
        var choirBellSum = 0.0
        var hammerNoiseSum = 0.0

        fun execute(): ShortArray {
            for (i in 0 until renderLen) {
                if ((i and 2047) == 0) {
                    if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                    checkCancelled()
                }
                val t = i * invRenderRate
                val wowRatio = if (useWow) {
                    val w = SynthAudioCommon.fastSinNorm(wowPhaseSlow) * 0.72 + SynthAudioCommon.fastSinNorm(wowPhaseFast) * 0.28
                    1.0 + w * 0.0085 * wowFlutter
                } else 1.0
                val pitchRatio = if (hasPitchSweep && pitchEnv > 1e-6) {
                    FastDspMath.fastPow2Semi(pitchSweepSemi * pitchEnv)
                } else 1.0
                val pitchWow = pitchRatio * wowRatio

                if (timbre == PolyStackTimbre.DARK_DRILL_CHOIR && (i and 15) == 0) {
                    val morph = 0.5 + 0.5 * SynthAudioCommon.fastSinNorm(choirMorphPhase)
                    choirMaleF1.setCutoff(300.0 + 230.0 * morph)
                    choirMaleF2.setCutoff(720.0 + 310.0 * morph)
                    choirMaleF3.setCutoff(2180.0 + 180.0 * morph)
                    choirFemF1.setCutoff(380.0 + 290.0 * morph)
                    choirFemF2.setCutoff(960.0 + 410.0 * morph)
                    choirFemF3.setCutoff(2640.0 + 240.0 * morph)
                }

                val lfoWave = SynthAudioCommon.fastSinNorm(modLfoPhase)
                val white = rng.nextSignedDouble()
                noiseLpState += noiseHpAlpha * (white - noiseLpState)
                val hpNoise = white - noiseLpState

                val anyVoiceAlive = stepVoices(i, t, lfoWave, pitchWow)
                val noiseSig = if (useNoise) {
                    if (isVinyl) {
                        val tick = if (rng.nextUnitDouble() < 0.0028) white * 1.4 else 0.0
                        val pop = if (rng.nextUnitDouble() < 0.00035) white * 3.2 else 0.0
                        crackleLp += crackleAlpha * ((tick + pop) - crackleLp)
                        (hpNoise * 0.20 + crackleLp) * noiseMix * globalAmpEnv
                    } else {
                        hpNoise * noiseMix * tineGlobalEnv * 0.65
                    }
                } else 0.0

                val bodyOut = stepBodyMix(white, hpNoise, lfoWave, noiseSig)
                val gatedVoice = evalGatedVoice(t, bodyOut)
                val chorusOut = stepChorus(gatedVoice)
                val spaced = stepRoomOrSpring(chorusOut)
                val wetSignal = stepEcho(spaced)

                val frame = i shr 1
                val tailRelease = ((length - 1 - frame) * invReleaseSamples).coerceIn(0.0, 1.0)
                val punch = SynthAudioCommon.transientMultiplier(t, vPatch.transientPunch, 0.016, 0f)
                val totalGain = tailRelease * level * velGain * punch

                if (postChain.step(i, wetSignal, totalGain)) {
                    val limited = postChain.outputSample
                    pcm[frame] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (!isReverse && i >= minVoicesDoneSample && !anyVoiceAlive && abs(limited) < 1.5e-4) {
                        if (++quietFrames >= quietThresholdFrames) {
                            renderedFrames = frame + 1
                            break
                        }
                    } else {
                        quietFrames = 0
                    }
                }

                globalAmpEnv *= globalAmpDecayStep
                pitchEnv *= pitchDecayStep
                tineGlobalEnv *= tine1DecayStep
                keyClickEnv *= keyClickDecayStep
                modLfoPhase = (modLfoPhase + modLfoInc).let { if (it >= 1.0) it - 1.0 else it }
                if (timbre == PolyStackTimbre.DARK_DRILL_CHOIR) {
                    choirMorphPhase = (choirMorphPhase + choirMorphInc).let { if (it >= 1.0) it - 1.0 else it }
                }
                if (useWow) {
                    wowPhaseSlow = (wowPhaseSlow + wowIncSlow).let { if (it >= 1.0) it - 1.0 else it }
                    wowPhaseFast = (wowPhaseFast + wowIncFast).let { if (it >= 1.0) it - 1.0 else it }
                }
            }

            val renderedPcm = if (renderedFrames < pcm.size) pcm.copyOf(renderedFrames.coerceAtLeast(16)) else pcm
            val microFade = minOf(32, renderedPcm.size / 4)
            for (f in 0 until microFade) {
                val w = 0.5 * (1.0 - cos(PI * f / microFade))
                renderedPcm[f] = (renderedPcm[f] * w).roundToInt().toShort()
                renderedPcm[renderedPcm.lastIndex - f] = (renderedPcm[renderedPcm.lastIndex - f] * w).roundToInt().toShort()
            }
            FloatRenderCapture.applyMicroFade(microFade)
            return SynthAudioCommon.trimRenderedTail(renderedPcm)
        }

        private fun stepVoices(i: Int, t: Double, lfoWave: Double, pitchWow: Double): Boolean {
            val updateFiltTick = (i and 7) == 0
            chordFilteredSum = 0.0
            orchBrassLowSum = 0.0
            orchBrassHiSum = 0.0
            orchStringSum = 0.0
            vinylHornSum = 0.0
            choirMaleSum = 0.0
            choirFemSum = 0.0
            choirBellSum = 0.0
            hammerNoiseSum = 0.0
            var anyVoiceAlive = false

            for (v in 0 until voiceCount) {
                val localSamples = i - voiceStartSample[v]
                if (localSamples < 0) continue

                val onsetRamp = if (localSamples < voiceAttackSamples) {
                    0.5 * (1.0 - cos(PI * localSamples * invVoiceAttackSamples))
                } else 1.0

                val vAmp = if (!isReverse) {
                    val cur = voiceAmpEnv[v]
                    if (localSamples >= voiceHoldSamples[v]) {
                        voiceAmpEnv[v] = cur * voiceDecayStep[v]
                    }
                    cur * onsetRamp
                } else {
                    1.0
                }
                if (vAmp <= 1e-5) continue
                anyVoiceAlive = true

                // Per-voice filter envelope (each strummed note triggers its OWN fresh VCF sweep!)
                val curVFilterEnv = if (isReverse) {
                    (t * invDecaySec).coerceIn(0.0, 1.0)
                } else {
                    val f = voiceFilterEnv[v]
                    voiceFilterEnv[v] = f * voiceFilterDecayStep[v]
                    f
                }
                if (updateFiltTick && abs(curVFilterEnv - voiceLastFiltEnv[v]) > 2.5e-4) {
                    val envRatio = FastDspMath.fastPow2Semi(filterEnvSemi * curVFilterEnv)
                    val cutHz = (baseCutoffHz * voiceCutoffTolerance[v] * envRatio).coerceIn(180.0, 18500.0)
                    voiceSvf1[v].setCutoff(cutHz)
                    if (useFourPole) voiceSvf2[v].setCutoff((cutHz * 1.06).coerceIn(220.0, 18500.0))
                    voiceLastFiltEnv[v] = curVFilterEnv
                }

                val vTine1 = voiceTineEnv[v]
                val vTine2 = voiceTine2Env[v]
                val vHammer = voiceHammerEnv[v]
                val harmAtten = voiceHighHarmAtten[v]
                val vVel = voiceKeyVel[v]
                val vMidi = voiceMidi[v]

                var incA = voiceBaseInc[v] * pitchWow
                var incB = incA * voiceDetuneMult[v]

                if (timbre == PolyStackTimbre.DARK_DRILL_CHOIR && detuneCents > 0.1) {
                    val vLt = localSamples * invRenderRate
                    val vibOn = if (vLt > 0.08) 1.0 - exp(-(vLt - 0.08) / 0.14) else 0.0
                    val vib = 1.0 + 0.0032 * vibOn * SynthAudioCommon.fastSinNorm(voiceVibPhase[v])
                    incA *= vib
                    incB *= vib
                    var nextVp = voiceVibPhase[v] + voiceVibInc[v]
                    if (nextVp >= 1.0) nextVp -= 1.0
                    voiceVibPhase[v] = nextVp
                }

                val nyquistFade = ((0.205 - max(incA, incB)) * invNyquistFade).coerceIn(0.0, 1.0)
                if (nyquistFade <= 0.0) continue
                incA = incA.coerceIn(0.0, 0.44)
                incB = incB.coerceIn(0.0, 0.44)

                val pa = voicePhaseA[v]
                val pb = voicePhaseB[v]
                val pc = voicePhaseC[v]
                val voiceWeight = voiceGain[v] * nyquistFade * vAmp
                stepSingleVoice(v, localSamples, incA, incB, pa, pb, pc, voiceWeight, harmAtten, vTine1, vTine2, vHammer, vVel, vMidi, lfoWave)

                var nextPa = pa + incA
                if (nextPa >= 1.0) nextPa -= 1.0
                voicePhaseA[v] = nextPa
                var nextPb = pb + incB
                if (nextPb >= 1.0) nextPb -= 1.0
                voicePhaseB[v] = nextPb

                voiceTineEnv[v] = vTine1 * tine1DecayStep
                voiceTine2Env[v] = vTine2 * tine2DecayStep
                voiceHammerEnv[v] = vHammer * hammerDecayStep
            }
            return anyVoiceAlive
        }

        private fun stepSingleVoice(
            v: Int,
            localSamples: Int,
            incA: Double,
            incB: Double,
            pa: Double,
            pb: Double,
            pc: Double,
            voiceWeight: Double,
            harmAtten: Double,
            vTine1: Double,
            vTine2: Double,
            vHammer: Double,
            vVel: Double,
            vMidi: Int,
            lfoWave: Double
        ) {
            var filterTarget = 0.0
            var filterMode = 0 // 0: chordFilteredSum, 1: brassLow/Hi, 2: choirMale/Fem

                when (timbre) {
                    PolyStackTimbre.JAZZ_TAPE_RHODES -> {
                        val fund = SynthAudioCommon.fastSinNorm(pa)
                        val p2 = pa * 2.0
                        val h2 = SynthAudioCommon.fastSinNorm(if (p2 >= 1.0) p2 - 1.0 else p2) * 0.20 * harmAtten
                        val p3 = pa * 3.0
                        val h3 = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * 0.09 * vTine1 * harmAtten

                        val tonebar = fund + h2 + h3
                        val barkAmt = (0.14 + 0.56 * vVel * vVel) * (0.35 + 0.65 * vTine1)
                        val barked = tanh((tonebar + barkAmt * (0.28 * tonebar * tonebar - 0.10 * tonebar)) * (1.05 + barkAmt * 0.45))

                        val incT1 = incA * 6.272
                        val tine1 = if (incT1 < 0.42) {
                            val pt1 = voicePhaseTine1[v]
                            var nPt1 = pt1 + incT1
                            if (nPt1 >= 1.0) nPt1 -= 1.0
                            voicePhaseTine1[v] = nPt1
                            SynthAudioCommon.fastSinNorm(pt1) * (0.16 + 0.34 * vVel) * vTine1 * harmAtten
                        } else 0.0

                        val incT2 = incA * 13.92
                        val tine2 = if (incT2 < 0.42) {
                            val pt2 = voicePhaseTine2[v]
                            var nPt2 = pt2 + incT2
                            if (nPt2 >= 1.0) nPt2 -= 1.0
                            voicePhaseTine2[v] = nPt2
                            SynthAudioCommon.fastSinNorm(pt2) * 0.24 * vVel * vTine2 * harmAtten
                        } else 0.0

                        if (vHammer > 0.01) hammerNoiseSum += vHammer * voiceWeight * 0.22
                        filterTarget = (barked + tine1 + tine2) * voiceWeight
                    }

                    PolyStackTimbre.JUNO_CHORUS_SAW -> {
                        val saw = bandlimitedSaw(pa, incA) * 0.52
                        val pw = (0.36 + 0.18 * lfoWave).coerceIn(0.12, 0.85)
                        val pulse = bandlimitedPulse(pa, incA, pw) * 0.34
                        val subInc = incA * 0.5
                        val pSub = voicePhaseSub[v]
                        val subSq = bandlimitedPulse(pSub, subInc, 0.5) * 0.24
                        var nSub = pSub + subInc
                        if (nSub >= 1.0) nSub -= 1.0
                        voicePhaseSub[v] = nSub
                        val detSaw = if (detuneCents > 0.5) bandlimitedSaw(pb, incB) * 0.24 else 0.0
                        filterTarget = (saw + pulse + subSq + detSaw) * voiceWeight
                    }

                    PolyStackTimbre.M1_HOUSE_ORGAN -> {
                        val subInc = incA * 0.5
                        val pSub = voicePhaseSub[v]
                        val d16 = if (v <= 1) SynthAudioCommon.fastSinNorm(pSub) * 0.34 else SynthAudioCommon.fastSinNorm(pSub) * 0.14
                        var nSub = pSub + subInc
                        if (nSub >= 1.0) nSub -= 1.0
                        voicePhaseSub[v] = nSub

                        val d8 = SynthAudioCommon.fastSinNorm(pa) * 0.54
                        val p2 = pa * 2.0
                        val d4 = SynthAudioCommon.fastSinNorm(if (p2 >= 1.0) p2 - 1.0 else p2) * 0.42
                        val p3 = pa * 3.0
                        val d223 = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * (0.22 + 0.48 * vTine1) * harmAtten
                        val p4 = pb * 4.0
                        val d2 = SynthAudioCommon.fastSinNorm(p4 - p4.toInt()) * 0.16 * harmAtten
                        filterTarget = (d16 + d8 + d4 + d223 + d2) * voiceWeight
                    }

                    PolyStackTimbre.DUB_TECHNO_CHORD -> {
                        val saw = bandlimitedSaw(pa, incA) * 0.48
                        val pulse = bandlimitedPulse(pb, incB, 0.36) * 0.40
                        val p3 = pa * 3.0
                        val fmMod = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * (0.44 * vTine1 * vVel * harmAtten)
                        val fmBell = SynthAudioCommon.fastSinNorm(pa + fmMod * INV_TWO_PI) * 0.30 * vTine1
                        filterTarget = (saw + pulse + fmBell) * voiceWeight
                    }

                    PolyStackTimbre.BRASS_ORCH_HIT -> {
                        // Register-orchestrated Fairlight/S950 hit: Tuba/Trombone lows + Trumpet/Violin highs
                        val bloom = 1.0 - exp(-(localSamples * invRenderRate) / 0.018)
                        val sigma = (0.68 * vVel * bloom * harmAtten).coerceIn(0.0, 0.84) * INV_TWO_PI
                        val s0 = SynthAudioCommon.fastSinNorm(pa)
                        val u1 = SynthAudioCommon.fastSinNorm(pa + sigma * s0)
                        val brassWave = SynthAudioCommon.fastSinNorm(pa + sigma * u1)

                        val incFifth = (incA * 1.498307).coerceIn(0.0, 0.44)
                        val fifthWave = SynthAudioCommon.fastSinNorm(pc) * 0.26 * harmAtten
                        var nextPc = pc + incFifth
                        if (nextPc >= 1.0) nextPc -= 1.0
                        voicePhaseC[v] = nextPc

                        val str1 = bandlimitedSaw(pa, incA) * 0.44
                        val str2 = bandlimitedSaw(pb, incB) * 0.40
                        orchStringSum += (str1 + str2) * voiceWeight
                        filterTarget = (brassWave * 0.72 + fifthWave) * voiceWeight
                        filterMode = 1
                    }

                    PolyStackTimbre.LOFI_VINYL_SAMPLE -> {
                        val fund = SynthAudioCommon.fastSinNorm(pa)
                        val tri = SynthAudioCommon.bandLimitedTriangle(pa, incA)
                        val p2 = pa * 2.0
                        val reed2 = SynthAudioCommon.fastSinNorm(if (p2 >= 1.0) p2 - 1.0 else p2) * 0.22 * harmAtten
                        val p3 = pa * 3.0
                        val reed3 = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * 0.14 * vTine1 * harmAtten
                        val wurlReed = tanh((tri * 0.46 + fund * 0.42 + reed2 + reed3) * 1.24)
                        val sigma = (0.42 * harmAtten) * INV_TWO_PI
                        val h0 = SynthAudioCommon.fastSinNorm(pb)
                        val mutedHorn = SynthAudioCommon.fastSinNorm(pb + sigma * h0) * 0.34
                        filterTarget = wurlReed * voiceWeight
                        vinylHornSum += mutedHorn * voiceWeight
                    }

                    PolyStackTimbre.DARK_DRILL_CHOIR -> {
                        // Softer glottal-sloped saw/tri vocal source split into Male (<56) & Female (>=56) tracts
                        val s1 = bandlimitedSaw(pa, incA) * 0.44
                        val s2 = bandlimitedSaw(pb, incB) * 0.40
                        val warmTri = SynthAudioCommon.bandLimitedTriangle(pa, incA) * 0.30
                        filterTarget = (s1 + s2 + warmTri) * voiceWeight
                        filterMode = 2

                        val incBell = incA * 4.012
                        if (incBell < 0.42 && vTine1 > 0.01) {
                            val pt = voicePhaseTine1[v]
                            var nPt = pt + incBell
                            if (nPt >= 1.0) nPt -= 1.0
                            voicePhaseTine1[v] = nPt
                            choirBellSum += SynthAudioCommon.fastSinNorm(pt) * 0.20 * vTine1 * harmAtten * voiceWeight
                        }
                    }

                    PolyStackTimbre.SUPER_RAVE_STAB -> {
                        // JP-8000 5-osc SuperSaw (side oscillators gently high-passed to avoid low-mid mud)
                        var centerOsc = 0.0
                        var sideOsc = 0.0
                        val baseIdx = v * 5
                        for (s in 0 until 5) {
                            val idx = baseIdx + s
                            val sInc = (incA * superDetuneMults[idx]).coerceIn(0.0, 0.44)
                            val sp = superPhases[idx]
                            val oscS = bandlimitedSaw(sp, sInc) * SUPERSAW_GAINS[s]
                            if (s == 2) centerOsc = oscS else sideOsc += oscS
                            var nSp = sp + sInc
                            if (nSp >= 1.0) nSp -= 1.0
                            superPhases[idx] = nSp
                        }
                        superSideLp[v] += superSideHpAlpha * (sideOsc - superSideLp[v])
                        val cleanSides = sideOsc - superSideLp[v]
                        // Alpha-Juno swept PWM Hoover layer with rapid sub-chorus motion
                        val hooverPw = (0.34 + 0.22 * lfoWave).coerceIn(0.10, 0.86)
                        val hooverPwm = bandlimitedPulse(pb, incB, hooverPw) * 0.34
                        filterTarget = (centerOsc + cleanSides + hooverPwm) * voiceWeight
                    }
                }

                var filteredVoice = voiceSvf1[v].process(filterTarget)
                if (useFourPole) {
                    filteredVoice = voiceSvf2[v].process(FastDspMath.fastTanh(filteredVoice * 1.08) / 1.08)
                }
                when (filterMode) {
                    1 -> if (vMidi <= 55) orchBrassLowSum += filteredVoice else orchBrassHiSum += filteredVoice
                    2 -> if (vMidi < 56) choirMaleSum += filteredVoice else choirFemSum += filteredVoice
                    else -> chordFilteredSum += filteredVoice
                }
        }

        private fun stepBodyMix(white: Double, hpNoise: Double, lfoWave: Double, noiseSig: Double): Double {
            return when (timbre) {
                PolyStackTimbre.BRASS_ORCH_HIT -> {
                    val brassLow = orchBrassLowSum + brassFormantLow.processBandPass(orchBrassLowSum) * 0.38
                    val brassHi = orchBrassHiSum + brassFormantHi.processBandPass(orchBrassHiSum) * 0.36
                    val stringColored = orchStringSum * 0.50 +
                        stringFormant1.processBandPass(orchStringSum) * 0.30 +
                        stringFormant2.processBandPass(orchStringSum) * 0.26
                    val rosinSig = if (rosinEnv > 1e-4) {
                        rosinEnv *= rosinDecayStep
                        bowRosinFilter.processBandPass(white) * rosinEnv * 0.14
                    } else 0.0
                    val timpSig = if (timpaniEnv > 1e-4) {
                        val tHz = timpaniBaseHz * (1.0 + 0.58 * timpaniPitchEnv)
                        val tInc = (tHz * invRenderRate).coerceAtMost(0.25)
                        timpaniPhase += tInc
                        if (timpaniPhase >= 1.0) timpaniPhase -= 1.0
                        val tBody = SynthAudioCommon.fastSinNorm(timpaniPhase) +
                            0.28 * SynthAudioCommon.fastSinNorm((timpaniPhase * 1.59).let { it - floor(it) }) * timpaniPitchEnv
                        timpaniEnv *= timpaniDecayStep
                        timpaniPitchEnv *= timpaniPitchStep
                        tBody * timpaniEnv * 0.46
                    } else 0.0
                    val cymSig = if (cymbalEnv > 1e-4) {
                        cymbalEnv *= cymbalDecayStep
                        cymbalFilter.processBandPass(white) * cymbalEnv * (0.14 + 0.25 * noiseMix)
                    } else 0.0
                    (brassLow + brassHi) * 0.64 * voiceNorm + stringColored * 0.44 * voiceNorm + rosinSig + timpSig + cymSig + noiseSig
                }

                PolyStackTimbre.LOFI_VINYL_SAMPLE -> {
                    val hornLayer = vinylHornFormant.processBandPass(vinylHornSum) * 0.52 + vinylHornSum * 0.26
                    val rawMix = (chordFilteredSum + hornLayer) * voiceNorm + noiseSig
                    // SP-303 Vinyl Sim bus compressor glue before stylus EQ
                    val absSig = abs(rawMix)
                    sp303CompEnv += (if (absSig > sp303CompEnv) sp303Atk else sp303Rel) * (absSig - sp303CompEnv)
                    val compGain = if (sp303CompEnv > 0.22) (0.22 + (sp303CompEnv - 0.22) * 0.52) / sp303CompEnv else 1.0
                    val glued = rawMix * compGain * 1.12
                    val hpV = vinylRumbleHpf.process(glued)
                    vinylStylusLpf.process(hpV + vinylChest.processBandPass(hpV) * 0.26)
                }

                PolyStackTimbre.DARK_DRILL_CHOIR -> {
                    // Inject gentle vocal breath aspiration directly into both Male & Female formant tracts
                    val breathExcite = hpNoise * (0.04 + 0.24 * noiseMix) * globalAmpEnv
                    val mIn = choirMaleSum * voiceNorm + breathExcite * 0.45
                    val fIn = choirFemSum * voiceNorm + breathExcite * 0.55
                    val maleVocal = choirMaleF1.processBandPass(mIn) * 0.74 +
                        choirMaleF2.processBandPass(mIn) * 0.56 +
                        choirMaleF3.processBandPass(mIn) * 0.28 +
                        mIn * 0.20
                    val femVocal = choirFemF1.processBandPass(fIn) * 0.70 +
                        choirFemF2.processBandPass(fIn) * 0.58 +
                        choirFemF3.processBandPass(fIn) * 0.34 +
                        fIn * 0.20
                    maleVocal + femVocal + choirBellSum * voiceNorm
                }

                PolyStackTimbre.JAZZ_TAPE_RHODES -> {
                    val epRaw = chordFilteredSum * voiceNorm + noiseSig
                    val hammerThump = if (hammerNoiseSum > 1e-4) rhodesWarmth.process(white * hammerNoiseSum) * 0.55 else 0.0
                    val epBody = epRaw + rhodesWarmth.processBandPass(epRaw) * 0.16 + rhodesReed.processBandPass(epRaw) * 0.14 + hammerThump
                    // Suitcase 73 tube preamp glue (gentle chord intermodulation) + warm tremolo
                    val preamp = tanh(epBody * 1.12) / 1.08
                    if (chorusMix > 0.05 || wowFlutter > 0.05) {
                        val tremDepth = (0.06 + 0.10 * max(chorusMix, wowFlutter)).coerceAtMost(0.18)
                        preamp * (1.0 - tremDepth * (0.5 + 0.5 * lfoWave))
                    } else preamp
                }

                PolyStackTimbre.M1_HOUSE_ORGAN -> {
                    val orgRaw = chordFilteredSum * voiceNorm + noiseSig
                    val click = if (keyClickAmount > 1e-4 && keyClickEnv > 1e-4) {
                        keyClickFilter.processBandPass(white) * keyClickEnv * keyClickAmount * 0.36
                    } else 0.0
                    val cabinet = orgRaw + organCabinet.processBandPass(orgRaw) * 0.18 + click
                    // Dual-rotor 800 Hz crossover Leslie Doppler horn + bass drum cabinet
                    if (useLeslie) {
                        val lowDrum = leslieXoverLp.process(cabinet)
                        val hiHorn = leslieXoverHp.process(cabinet)
                        leslieBuf[leslieWrite] = hiHorn
                        val hSin = SynthAudioCommon.fastSinNorm(leslieHornPhase)
                        val dSin = SynthAudioCommon.fastSinNorm(leslieDrumPhase)
                        val hornDelay = ((2.2 + 0.52 * hSin * chorusMix) * 0.001 * renderRate).coerceIn(4.0, (leslieBufSize - 6).toDouble())
                        val hornDoppler = hermiteRead(leslieBuf, leslieMask, leslieWrite - hornDelay)
                        leslieWrite = (leslieWrite + 1) and leslieMask
                        leslieHornPhase = (leslieHornPhase + leslieHornInc).let { if (it >= 1.0) it - 1.0 else it }
                        leslieDrumPhase = (leslieDrumPhase + leslieDrumInc).let { if (it >= 1.0) it - 1.0 else it }
                        val hornMod = hornDoppler * (1.0 - 0.16 * chorusMix * (0.5 + 0.5 * hSin))
                        val drumMod = lowDrum * (1.0 - 0.10 * chorusMix * (0.5 + 0.5 * dSin))
                        hornMod + drumMod
                    } else cabinet
                }

                PolyStackTimbre.JUNO_CHORUS_SAW -> {
                    val jRaw = junoHpf.process(chordFilteredSum * voiceNorm + noiseSig)
                    jRaw + junoBassBoost.processBandPass(jRaw) * 0.22
                }

                PolyStackTimbre.SUPER_RAVE_STAB -> {
                    raveHpf.process(chordFilteredSum * voiceNorm + noiseSig)
                }

                else -> chordFilteredSum * voiceNorm + noiseSig
            }
        }

        private fun evalGatedVoice(t: Double, bodyOut: Double): Double {
            val tapeAzimuthDip = if (useAzimuthDip) {
                1.0 - 0.10 * wowFlutter * (0.5 + 0.5 * SynthAudioCommon.fastSinNorm(wowPhaseSlow))
            } else 1.0

            return if (!isReverse) {
                bodyOut * tapeAzimuthDip
            } else {
                val attackGain = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t * invAttackSec))) else 1.0
                val revAmp = if (t <= decaySec) {
                    val u = (t * invDecaySec).coerceIn(0.0, 1.0)
                    u * (0.70 * u + 0.30 * sqrt(u)) * attackGain
                } else {
                    reverseTailEnv *= reverseDecayStep
                    reverseTailEnv
                }
                bodyOut * revAmp * tapeAzimuthDip
            }
        }

        private fun stepChorus(gatedVoice: Double): Double {
            if (!useChorus) return gatedVoice
            chorusBuf[chorusWrite] = gatedVoice

            val d0 = ((7.8 + 2.8 * SynthAudioCommon.fastSinNorm(chorusPhase)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val tap0 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d0)

            val ph1 = (chorusPhase + 0.333333).let { if (it >= 1.0) it - 1.0 else it }
            val d1 = ((10.4 + 2.8 * SynthAudioCommon.fastSinNorm(ph1)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val tap1 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d1)

            val ph2 = (chorusPhase + 0.666667).let { if (it >= 1.0) it - 1.0 else it }
            val d2 = ((12.9 + 2.8 * SynthAudioCommon.fastSinNorm(ph2)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val tap2 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d2)

            chorusWrite = (chorusWrite + 1) and chorusMask
            chorusPhase = (chorusPhase + chorusInc).let { if (it >= 1.0) it - 1.0 else it }

            val rawEnsemble = (tap0 + tap1 + tap2) * (1.0 / 3.0)
            bbdLpState += bbdLpAlpha * (rawEnsemble - bbdLpState)
            return gatedVoice * (1.0 - chorusMix * 0.30) + bbdLpState * chorusMix * 0.72
        }

        private fun stepRoomOrSpring(chorusOut: Double): Double {
            if (roomMix <= 1e-4) return chorusOut
            return if (useSpringTank) {
                val spTap = springBuf[(springWrite - springDelay) and springMask]
                var disp = spTap
                for (k in 0 until 4) {
                    val yAp = spApCoeff * (disp - spApY[k]) + spApX[k]
                    spApX[k] = disp
                    spApY[k] = yAp
                    disp = yAp
                }
                springLp += springLpAlpha * (disp - springLp)
                springHp += springHpAlpha * (springLp - springHp)
                val cleanSpring = springLp - springHp
                springBuf[springWrite] = FastDspMath.fastTanh((chorusOut * 0.65 + cleanSpring * 0.54) * 0.90) / 0.90
                springWrite = (springWrite + 1) and springMask
                chorusOut * (1.0 - roomMix * 0.22) + cleanSpring * (roomMix * 1.15)
            } else {
                roomBuf[roomWrite] = chorusOut
                var er = 0.0
                for (tIdx in roomTaps.indices) {
                    er += roomBuf[(roomWrite - roomTaps[tIdx]) and roomMask] * roomGains[tIdx]
                }
                roomWrite = (roomWrite + 1) and roomMask
                roomLp += roomLpAlpha * (er - roomLp)

                val rdA = diffBufA[(diffWriteA - diffDelayA) and diffMaskA]
                val rdB = diffBufB[(diffWriteB - diffDelayB) and diffMaskB]
                diffLpA += diffDampAlpha * (rdA - diffLpA)
                diffLpB += diffDampAlpha * (rdB - diffLpB)
                val fbA = (diffLpA + diffLpB) * (0.7071 * diffFeedback)
                val fbB = (diffLpA - diffLpB) * (0.7071 * diffFeedback)
                diffBufA[diffWriteA] = roomLp * 0.52 + fbA
                diffBufB[diffWriteB] = roomLp * 0.48 + fbB
                diffWriteA = (diffWriteA + 1) and diffMaskA
                diffWriteB = (diffWriteB + 1) and diffMaskB

                val roomWet = roomLp * 0.64 + (diffLpA - diffLpB) * 0.40
                chorusOut * (1.0 - roomMix * 0.26) + roomWet * roomMix
            }
        }

        private fun stepEcho(spaced: Double): Double {
            if (!useEcho) return spaced
            val wowShift = SynthAudioCommon.fastSinNorm(echoWowPhase) * (0.0014 * renderRate) * (0.35 + 0.65 * wowFlutter)
            echoWowPhase = (echoWowPhase + echoWowInc).let { if (it >= 1.0) it - 1.0 else it }

            val mainDelay = (echoNominalSamples + wowShift).coerceIn(16.0, (echoBufSize - 6).toDouble())
            val head3 = hermiteRead(echoBuf, echoMask, echoWrite - mainDelay)
            val echoReadOut = if (vPatch.stereoPingPongTap) {
                val head2 = hermiteRead(echoBuf, echoMask, echoWrite - (mainDelay * 0.75).coerceAtLeast(8.0))
                val head1 = hermiteRead(echoBuf, echoMask, echoWrite - (mainDelay * 0.50).coerceAtLeast(6.0))
                head3 * 0.58 + head2 * 0.30 + head1 * 0.16
            } else {
                head3
            }

            echoLpState += echoLpAlpha * (echoReadOut - echoLpState)
            echoHpLpState += echoHpAlpha * (echoLpState - echoHpLpState)
            val cleanEchoFb = echoLpState - echoHpLpState
            echoBuf[echoWrite] = FastDspMath.fastTanh((spaced + cleanEchoFb * echoFeedback) * 0.92) / 0.92
            echoWrite = (echoWrite + 1) and echoMask
            return spaced + cleanEchoFb * tapeEchoMix
        }
    }

    private fun diatonicQualityForDegree(
        chordRootMidi: Int,
        keyRootMidi: Int,
        scale: MusicalScale,
        genre: ChordStabGenre,
        preferExt: Boolean
    ): ChordQuality {
        val scaleMask = scale.intervals.map { ((it % 12) + 12) % 12 }.toSet()
        fun inScale(semiAboveChordRoot: Int): Boolean {
            val relToKey = (((chordRootMidi + semiAboveChordRoot - keyRootMidi) % 12) + 12) % 12
            return relToKey in scaleMask
        }
        val hasMaj3 = inScale(4)
        val hasMin3 = inScale(3)
        val hasDim5 = inScale(6) && !inScale(7)
        val hasMaj7 = inScale(11)

        if (genre == ChordStabGenre.DETROIT_RAVE && !preferExt) return ChordQuality.POWER_OCT
        if (genre == ChordStabGenre.DUB_TECHNO) {
            return if (hasMaj3 && !hasMin3) ChordQuality.SUS2 else if (preferExt) ChordQuality.MIN11 else ChordQuality.MIN9
        }
        return when {
            hasDim5 -> ChordQuality.DIM7
            hasMin3 -> when {
                genre in setOf(ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.NEO_SOUL_CHORD) ->
                    if (preferExt) ChordQuality.MIN11 else ChordQuality.MIN9
                genre == ChordStabGenre.UKG_SPEED_CHORD -> ChordQuality.DUB_MIN_INV
                preferExt -> ChordQuality.MIN9
                else -> ChordQuality.MIN7
            }
            hasMaj3 -> when {
                hasMaj7 -> if (preferExt) ChordQuality.MAJ9 else ChordQuality.MAJ7
                else -> if (preferExt) ChordQuality.DOM9 else ChordQuality.SUS4_7
            }
            else -> ChordQuality.SUS2
        }
    }

    /**
     * Generates a full 16-pad scale-locked Chord Chop Bank ([CRD]) for SP-404MKII polyphonic
     * stab performance and hip-hop/house/dub chop flipping.
     */
    fun generateRandomChordKit(
        genre: ChordStabGenre = ChordStabGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val targetGenre = resolveGenre(genre, random)
        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        fun renderPad(idx: Int, patch: ChordStabPatch): ShortArray {
            checkCancelled()
            if (idx !in activePadIndices) return ShortArray(0)
            return render(patch, checkCancelled = checkCancelled)
        }

        val chordBaseRoot = (rootNote + 12).coerceIn(48, 63)
        val scaleNotes = Sub808Synth.padNotes(chordBaseRoot, scale)

        val vintage = when (targetGenre) {
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DETROIT_RAVE, ChordStabGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            ChordStabGenre.DETROIT_RAVE, ChordStabGenre.TRAP_DARK_PAD -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val mainTimbre = when (targetGenre) {
            ChordStabGenre.DUB_TECHNO -> PolyStackTimbre.DUB_TECHNO_CHORD
            ChordStabGenre.HOUSE_90S_M1 -> PolyStackTimbre.M1_HOUSE_ORGAN
            ChordStabGenre.LOFI_JAZZ_SP -> PolyStackTimbre.LOFI_VINYL_SAMPLE
            ChordStabGenre.NEO_SOUL_CHORD -> PolyStackTimbre.JAZZ_TAPE_RHODES
            ChordStabGenre.DETROIT_RAVE -> PolyStackTimbre.SUPER_RAVE_STAB
            ChordStabGenre.TRANCE_EUPHORIA -> PolyStackTimbre.JUNO_CHORUS_SAW
            ChordStabGenre.BOOM_BAP_SOUL -> PolyStackTimbre.LOFI_VINYL_SAMPLE
            ChordStabGenre.TRAP_DARK_PAD -> PolyStackTimbre.DARK_DRILL_CHOIR
            ChordStabGenre.SYNTHWAVE_BRASS -> PolyStackTimbre.JUNO_CHORUS_SAW
            ChordStabGenre.UKG_SPEED_CHORD -> PolyStackTimbre.M1_HOUSE_ORGAN
            ChordStabGenre.DANCEHALL_90S -> PolyStackTimbre.M1_HOUSE_ORGAN
            ChordStabGenre.ANY -> PolyStackTimbre.JAZZ_TAPE_RHODES
        }
        val contrastTimbre = when (targetGenre) {
            ChordStabGenre.DUB_TECHNO -> PolyStackTimbre.JAZZ_TAPE_RHODES
            ChordStabGenre.HOUSE_90S_M1, ChordStabGenre.UKG_SPEED_CHORD -> PolyStackTimbre.JUNO_CHORUS_SAW
            ChordStabGenre.LOFI_JAZZ_SP -> PolyStackTimbre.JAZZ_TAPE_RHODES
            ChordStabGenre.NEO_SOUL_CHORD -> PolyStackTimbre.LOFI_VINYL_SAMPLE
            ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DANCEHALL_90S -> PolyStackTimbre.BRASS_ORCH_HIT
            ChordStabGenre.DETROIT_RAVE -> PolyStackTimbre.BRASS_ORCH_HIT
            ChordStabGenre.TRANCE_EUPHORIA, ChordStabGenre.SYNTHWAVE_BRASS -> PolyStackTimbre.SUPER_RAVE_STAB
            ChordStabGenre.TRAP_DARK_PAD -> PolyStackTimbre.LOFI_VINYL_SAMPLE
            ChordStabGenre.ANY -> PolyStackTimbre.BRASS_ORCH_HIT
        }

        val chopMuteGroup = if (targetGenre in setOf(
                ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL,
                ChordStabGenre.UKG_SPEED_CHORD, ChordStabGenre.TRAP_DARK_PAD
            )
        ) ChokeGroups.CHORDS else 0

        val baseDecayMs = when (targetGenre) {
            ChordStabGenre.UKG_SPEED_CHORD, ChordStabGenre.DETROIT_RAVE -> random.nextDouble(160.0, 290.0).toFloat()
            ChordStabGenre.HOUSE_90S_M1, ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DANCEHALL_90S -> random.nextDouble(190.0, 340.0).toFloat()
            ChordStabGenre.DUB_TECHNO, ChordStabGenre.TRANCE_EUPHORIA -> random.nextDouble(320.0, 560.0).toFloat()
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.NEO_SOUL_CHORD -> random.nextDouble(420.0, 740.0).toFloat()
            else -> random.nextDouble(340.0, 620.0).toFloat()
        }
        val baseCutoffHz = when (targetGenre) {
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> random.nextDouble(1500.0, 2600.0).toFloat()
            ChordStabGenre.DUB_TECHNO -> random.nextDouble(950.0, 1850.0).toFloat()
            ChordStabGenre.TRAP_DARK_PAD -> random.nextDouble(1500.0, 2700.0).toFloat()
            ChordStabGenre.DETROIT_RAVE, ChordStabGenre.TRANCE_EUPHORIA -> random.nextDouble(3200.0, 5800.0).toFloat()
            else -> random.nextDouble(2300.0, 4400.0).toFloat()
        }
        val baseWow = when (targetGenre) {
            ChordStabGenre.LOFI_JAZZ_SP -> random.nextDouble(0.24, 0.44).toFloat()
            ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DUB_TECHNO, ChordStabGenre.DANCEHALL_90S -> random.nextDouble(0.14, 0.28).toFloat()
            ChordStabGenre.NEO_SOUL_CHORD, ChordStabGenre.SYNTHWAVE_BRASS -> random.nextDouble(0.08, 0.18).toFloat()
            else -> 0.04f
        }
        val baseEchoMix = when (targetGenre) {
            ChordStabGenre.DUB_TECHNO -> random.nextDouble(0.45, 0.68).toFloat()
            ChordStabGenre.DANCEHALL_90S -> random.nextDouble(0.34, 0.52).toFloat()
            ChordStabGenre.TRANCE_EUPHORIA, ChordStabGenre.SYNTHWAVE_BRASS -> random.nextDouble(0.24, 0.42).toFloat()
            ChordStabGenre.DETROIT_RAVE, ChordStabGenre.TRAP_DARK_PAD -> random.nextDouble(0.22, 0.38).toFloat()
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> 0.14f
            else -> 0.18f
        }
        val baseDetune = when (targetGenre) {
            ChordStabGenre.TRANCE_EUPHORIA, ChordStabGenre.DETROIT_RAVE -> random.nextDouble(16.0, 28.0).toFloat()
            ChordStabGenre.SYNTHWAVE_BRASS, ChordStabGenre.TRAP_DARK_PAD -> random.nextDouble(11.0, 20.0).toFloat()
            else -> random.nextDouble(5.0, 12.0).toFloat()
        }

        fun makeChop(
            midi: Int,
            quality: ChordQuality,
            inversion: Int = 0,
            timbre: PolyStackTimbre = mainTimbre,
            decayMult: Float = 1f,
            cutoffMult: Float = 1f,
            echoBonus: Float = 0f,
            attackMs: Float = if (targetGenre in setOf(ChordStabGenre.NEO_SOUL_CHORD, ChordStabGenre.TRAP_DARK_PAD)) 5.5f else 1.5f,
            articulation: VoiceArticulation = VoiceArticulation.STANDARD
        ): ChordStabPatch = ChordStabPatch(
            rootMidi = midi.coerceIn(36, 76),
            quality = quality,
            inversion = inversion,
            timbre = timbre,
            decayMs = (baseDecayMs * decayMult * random.nextDouble(0.92, 1.08).toFloat()).coerceIn(65f, 1800f),
            unisonDetuneCents = baseDetune,
            chorusMix = if (timbre in setOf(PolyStackTimbre.JUNO_CHORUS_SAW, PolyStackTimbre.JAZZ_TAPE_RHODES, PolyStackTimbre.DARK_DRILL_CHOIR)) {
                random.nextDouble(0.32, 0.62).toFloat()
            } else {
                0.22f
            },
            tapeEchoMix = (baseEchoMix + echoBonus).coerceIn(0f, 0.78f),
            tapeEchoMs = when (targetGenre) {
                ChordStabGenre.DUB_TECHNO -> random.nextDouble(165.0, 245.0).toFloat()
                ChordStabGenre.DANCEHALL_90S -> 156f
                ChordStabGenre.UKG_SPEED_CHORD -> 148f
                else -> random.nextDouble(135.0, 220.0).toFloat()
            },
            wowFlutter = (baseWow * random.nextDouble(0.85, 1.18)).toFloat().coerceIn(0f, 1f),
            strumMs = when (targetGenre) {
                ChordStabGenre.NEO_SOUL_CHORD, ChordStabGenre.LOFI_JAZZ_SP -> random.nextDouble(5.0, 16.0).toFloat()
                ChordStabGenre.BOOM_BAP_SOUL -> random.nextDouble(2.5, 9.0).toFloat()
                else -> 0f
            },
            stereoPingPongTap = true,
            cutoffHz = (baseCutoffHz * cutoffMult * random.nextDouble(0.92, 1.08)).toFloat().coerceIn(380f, 16000f),
            resonance = if (targetGenre == ChordStabGenre.DUB_TECHNO) random.nextDouble(1.8, 3.0).toFloat() else random.nextDouble(1.05, 1.85).toFloat(),
            filterEnvSemi = when (targetGenre) {
                ChordStabGenre.DETROIT_RAVE, ChordStabGenre.HOUSE_90S_M1, ChordStabGenre.SYNTHWAVE_BRASS -> random.nextDouble(20.0, 34.0).toFloat()
                ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> random.nextDouble(9.0, 18.0).toFloat()
                else -> random.nextDouble(14.0, 26.0).toFloat()
            },
            filterDecayMs = (baseDecayMs * decayMult * 0.55f).coerceIn(35f, 650f),
            pitchSweepSemi = if (targetGenre == ChordStabGenre.DETROIT_RAVE && random.nextBoolean()) -5f else if (targetGenre == ChordStabGenre.LOFI_JAZZ_SP) -1.2f else 0f,
            pitchDecayMs = 24f,
            attackMs = attackMs,
            noiseMix = when (targetGenre) {
                ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> 0.11f
                ChordStabGenre.DETROIT_RAVE -> 0.06f
                else -> 0.03f
            },
            drive = when (targetGenre) {
                ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DETROIT_RAVE -> random.nextDouble(0.24, 0.40).toFloat()
                ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.DUB_TECHNO -> random.nextDouble(0.18, 0.30).toFloat()
                else -> 0.14f
            },
            driveCharacter = driveChar,
            transientPunch = if (targetGenre in setOf(ChordStabGenre.HOUSE_90S_M1, ChordStabGenre.UKG_SPEED_CHORD, ChordStabGenre.DETROIT_RAVE, ChordStabGenre.DANCEHALL_90S)) 0.34f else 0.16f,
            level = 0.88f,
            vintageMode = vintage,
            articulation = articulation,
            seed = nextSeed()
        ).validated()

        data class ChordPadSpec(val padIndex: Int, val name: String, val muteGroup: Int, val patch: ChordStabPatch)
        val specs = ArrayList<ChordPadSpec>(16)

        val targetCentroid = chordBaseRoot + 7.5
        fun bestVoiceLedInversion(midi: Int, quality: ChordQuality): Int {
            if (targetGenre == ChordStabGenre.DETROIT_RAVE) return 0
            return intArrayOf(-1, 0, 1).minBy { inv ->
                val centroid = midi + voicedIntervals(quality.intervals, inv).average()
                abs(centroid - targetCentroid)
            }
        }

        val degreeRomans = arrayOf("I", "II", "III", "IV", "V", "VI", "VII")
        for (deg in 0 until 7) {
            val degMidi = scaleNotes.getOrElse(deg) { chordBaseRoot + deg }
            val q = diatonicQualityForDegree(
                chordRootMidi = degMidi,
                keyRootMidi = chordBaseRoot,
                scale = scale,
                genre = targetGenre,
                preferExt = (deg % 2 == 0)
            )
            val patch = makeChop(
                midi = degMidi,
                quality = q,
                inversion = if (deg == 0) 0 else bestVoiceLedInversion(degMidi, q)
            )
            val padLabel = "${degreeRomans[deg]} ${Sub808Synth.noteName(degMidi).dropLast(1)}${q.shortLabel}"
            specs.add(ChordPadSpec(deg, padLabel, chopMuteGroup, patch))
        }

        val liftMidi = (scaleNotes.getOrElse(0) { chordBaseRoot } + 12).coerceAtMost(76)
        val liftQuality = diatonicQualityForDegree(liftMidi, chordBaseRoot, scale, targetGenre, preferExt = true)
        val liftPatch = makeChop(midi = liftMidi, quality = liftQuality, decayMult = 0.9f, cutoffMult = 1.18f)
        specs.add(
            ChordPadSpec(
                7,
                "I+ ${Sub808Synth.noteName(liftMidi).dropLast(1)}${liftQuality.shortLabel}",
                chopMuteGroup,
                liftPatch
            )
        )

        val rootQ = diatonicQualityForDegree(chordBaseRoot, chordBaseRoot, scale, targetGenre, preferExt = true)
        val drop2Patch = makeChop(midi = chordBaseRoot, quality = rootQ, inversion = -1, decayMult = 1.08f).copy(spreadVoicing = true)
        specs.add(
            ChordPadSpec(
                8,
                "Drop2 ${Sub808Synth.noteName(chordBaseRoot).dropLast(1)}${rootQ.shortLabel}",
                chopMuteGroup,
                drop2Patch
            )
        )

        val upperDegMidi = scaleNotes.getOrElse(3) { chordBaseRoot + 5 }
        val upperQ = diatonicQualityForDegree(upperDegMidi, chordBaseRoot, scale, targetGenre, preferExt = true)
        val inv1Patch = makeChop(midi = upperDegMidi, quality = upperQ, inversion = 1, cutoffMult = 1.15f).copy(spreadVoicing = true)
        specs.add(
            ChordPadSpec(
                9,
                "Inv1 ${Sub808Synth.noteName(upperDegMidi).dropLast(1)}${upperQ.shortLabel}",
                chopMuteGroup,
                inv1Patch
            )
        )

        val domMidi = scaleNotes.getOrElse(4) { chordBaseRoot + 7 }
        val susQ = if (targetGenre in setOf(ChordStabGenre.NEO_SOUL_CHORD, ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.UKG_SPEED_CHORD)) {
            ChordQuality.SUS4_7
        } else {
            ChordQuality.SUS2
        }
        val susPatch = makeChop(midi = domMidi, quality = susQ, inversion = 0, articulation = VoiceArticulation.SLAP)
        specs.add(
            ChordPadSpec(
                10,
                "Sus ${Sub808Synth.noteName(domMidi).dropLast(1)}${susQ.shortLabel}",
                chopMuteGroup,
                susPatch
            )
        )

        val turnMidi = scaleNotes.getOrElse(5) { chordBaseRoot + 8 }
        val turnQ = when (targetGenre) {
            ChordStabGenre.TRAP_DARK_PAD, ChordStabGenre.DETROIT_RAVE -> ChordQuality.DIM7
            ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.LOFI_JAZZ_SP -> ChordQuality.DOM9
            else -> diatonicQualityForDegree(turnMidi, chordBaseRoot, scale, targetGenre, preferExt = true)
        }
        val turnPatch = makeChop(midi = turnMidi, quality = turnQ, inversion = bestVoiceLedInversion(turnMidi, turnQ), cutoffMult = 0.92f)
        specs.add(
            ChordPadSpec(
                11,
                "Turn ${Sub808Synth.noteName(turnMidi).dropLast(1)}${turnQ.shortLabel}",
                chopMuteGroup,
                turnPatch
            )
        )

        val staccPatch = makeChop(
            midi = chordBaseRoot,
            quality = rootQ,
            inversion = 0,
            decayMult = 0.75f,
            cutoffMult = 1.22f,
            articulation = VoiceArticulation.MUTED
        )
        specs.add(ChordPadSpec(12, "Stab ${Sub808Synth.noteName(chordBaseRoot).dropLast(1)}${rootQ.shortLabel}", chopMuteGroup, staccPatch))

        val altMidi = scaleNotes.getOrElse(2) { chordBaseRoot + 3 }
        val altQ = diatonicQualityForDegree(altMidi, chordBaseRoot, scale, targetGenre, preferExt = false)
        val altPatch = makeChop(
            midi = altMidi,
            quality = altQ,
            inversion = 0,
            timbre = contrastTimbre,
            decayMult = 0.90f,
            cutoffMult = 1.15f,
            articulation = VoiceArticulation.SLAP
        )
        specs.add(
            ChordPadSpec(
                13,
                "${contrastTimbre.shortLabel.take(4)} ${Sub808Synth.noteName(altMidi).dropLast(1)}${altQ.shortLabel}",
                chopMuteGroup,
                altPatch
            )
        )

        val subPowMidi = (chordBaseRoot - 12).coerceAtLeast(36)
        val powPatch = makeChop(
            midi = subPowMidi,
            quality = ChordQuality.POWER_OCT,
            timbre = if (targetGenre == ChordStabGenre.NEO_SOUL_CHORD) PolyStackTimbre.JUNO_CHORUS_SAW else mainTimbre,
            decayMult = 1.05f,
            cutoffMult = 0.82f
        )
        specs.add(ChordPadSpec(14, "Pow ${Sub808Synth.noteName(subPowMidi)}5", chopMuteGroup, powPatch))

        val washMidi = scaleNotes.getOrElse(6) { chordBaseRoot + 10 }
        val washQ = if (targetGenre == ChordStabGenre.DETROIT_RAVE) ChordQuality.DUB_MIN_INV else ChordQuality.MIN11
        val washPatch = makeChop(
            midi = washMidi,
            quality = washQ,
            inversion = -1,
            decayMult = 1.45f,
            cutoffMult = 0.95f,
            echoBonus = 0.34f,
            attackMs = if (targetGenre in setOf(ChordStabGenre.DETROIT_RAVE, ChordStabGenre.UKG_SPEED_CHORD)) 12f else 28f
        ).copy(spreadVoicing = true)
        specs.add(ChordPadSpec(15, "DubWash ${Sub808Synth.noteName(washMidi).dropLast(1)}", 0, washPatch))

        return AudioRenderWorkers.mapIndexed(specs) { _, spec ->
            KitPad(
                padIndex = spec.padIndex,
                name = spec.name,
                pcm = renderPad(spec.padIndex, spec.patch),
                muteGroup = spec.muteGroup,
                chordPatch = spec.patch
            )
        }
    }
}
