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
 * Polyphonic oscillator / rompler timbre architecture per voice in the chord stack.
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
 * 10 sound-design genres (+ ANY wildcard) for the [CRD] Chord Stab & Tape/Rompler Poly-Stack Engine.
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
 * Pure Kotlin [CRD] Polyphonic Chord Stab & Tape/Rompler Poly-Stack Synthesizer.
 *
 * Generates full 16-pad scale-locked chord chop banks by stacking 4–6 bandlimited PolyBLEP
 * / additive / FM-tine voices per pad through a dynamic resonant filter, BBD chorus delay line,
 * tape wow/flutter modulator, and warm low-pass feedback tape echo.
 */
object ChordStabSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI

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

    /**
     * Renders a [ChordStabPatch] at 2x oversampling (96 kHz) and decimates to 48 kHz mono 16-bit PCM.
     */
    fun render(patch: ChordStabPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val validated = patch.validated()
        if (velocity <= 0 || validated.level <= 0f) return ShortArray(0)
        val rng = FastAudioRng(validated.seed.toLong() xor 0x9E3779B97F4A7C15uL.toLong())
        val rootMidi = validated.rootMidi.coerceIn(24, 84)
        val invIntervals = voicedIntervals(validated.quality.intervals, validated.inversion, validated.spreadVoicing)
        val staccatoMult = when (validated.articulation) {
            VoiceArticulation.MUTED -> 0.36
            VoiceArticulation.SLAP -> 0.72
            else -> 1.0
        }
        val decaySec = (validated.decayMs.bounded(380f, 45f, 2200f) / 1000.0) * staccatoMult
        val detuneCents = validated.unisonDetuneCents.bounded(12f, 0f, 45f).toDouble()
        val chorusMix = validated.chorusMix.bounded(0.35f, 0f, 1f).toDouble()
        val tapeEchoMix = validated.tapeEchoMix.bounded(0.25f, 0f, 0.85f).toDouble()
        val tapeEchoSec = validated.tapeEchoMs.bounded(185f, 40f, 450f) / 1000.0
        val wowFlutter = validated.wowFlutter.bounded(0.14f, 0f, 1f).toDouble()
        val strumSec = validated.strumMs.bounded(0f, 0f, 28f) / 1000.0
        val isReverse = validated.articulation == VoiceArticulation.BACKWARD
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.20)
        val baseCutoffHz = validated.cutoffHz.bounded(2800f, 280f, 18500f).toDouble() * (0.62 + 0.38 * dynamic)
        val resonanceQ = validated.resonance.bounded(1.45f, 0.5f, 5.5f).toDouble()
        val filterEnvSemi = validated.filterEnvSemi.bounded(18f, -24f, 48f).toDouble() *
            (0.58 + 0.42 * dynamic) *
            (if (patch.articulation == VoiceArticulation.SLAP) 1.25 else 1.0)
        val filterDecaySec = (patch.filterDecayMs.bounded(160f, 8f, 1200f) / 1000.0) * staccatoMult
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -12f, 24f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(26f, 4f, 300f) / 1000.0
        val attackSec = (patch.attackMs.bounded(2.0f, 0.3f, 120f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 0.8) *
            (if (patch.articulation == VoiceArticulation.MUTED) 0.5 else 1.0)
        val noiseMix = patch.noiseMix.bounded(0.05f, 0f, 0.6f).toDouble()
        val drive = patch.drive.bounded(0.20f, 0f, 1f).toDouble()
        val level = patch.level.bounded(0.86f, 0f, 1f).toDouble()

        val oversample = 2
        val renderRate = SAMPLE_RATE * oversample
        val echoFeedback = (0.28 + tapeEchoMix * 0.42).coerceIn(0.12, 0.58)
        // Size render window to let high-feedback tape echo decays settle cleanly below ~ -42 dB
        val echoRepeatsSec = if (tapeEchoMix > 0.04) {
            (ln(0.008) / ln(echoFeedback.coerceAtMost(0.65))).coerceIn(2.0, 5.5) * tapeEchoSec
        } else 0.0
        val echoTailSec = if (tapeEchoMix > 0.04) decaySec * 0.85 + echoRepeatsSec else 0.0
        val baseTotalSec = max(decaySec * (if (isReverse) 1.15 else 2.35), echoTailSec) + 0.06
        val totalSec = baseTotalSec.coerceIn(0.09, 2.55)
        val length = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(1)
        val renderLen = length * oversample
        val pcm = ShortArray(length)

        // Build individual note frequencies (plus optional sub-octave reinforcement on heavy stabs)
        val addSubNote = patch.timbre in setOf(
            PolyStackTimbre.BRASS_ORCH_HIT,
            PolyStackTimbre.SUPER_RAVE_STAB,
            PolyStackTimbre.DUB_TECHNO_CHORD
        ) && rootMidi >= 42
        val voiceCount = invIntervals.size + (if (addSubNote) 1 else 0)
        val voiceBaseInc = DoubleArray(voiceCount)
        val voicePhaseA = DoubleArray(voiceCount)
        val voicePhaseB = DoubleArray(voiceCount)
        val voicePhaseC = DoubleArray(voiceCount)
        val voiceGain = DoubleArray(voiceCount)
        val voiceDetuneMult = DoubleArray(voiceCount)
        val voiceHighHarmAtten = DoubleArray(voiceCount)
        val voiceStartSample = IntArray(voiceCount)
        val voiceTineEnv = DoubleArray(voiceCount) { 1.0 }
        val strumOnsetSamples = max(48, (0.0025 * renderRate).roundToInt())

        for (v in invIntervals.indices) {
            val midi = (rootMidi + invIntervals[v]).coerceIn(20, 108)
            val hz = Sub808Synth.noteToHz(midi)
            voiceBaseInc[v] = hz / renderRate
            voicePhaseA[v] = rng.nextUnitDouble()
            voicePhaseB[v] = rng.nextUnitDouble()
            voicePhaseC[v] = rng.nextUnitDouble()
            // Subtle voicing tilt so lowest/top anchor notes sit evenly
            voiceGain[v] = 1.0 - v * 0.04
            val spread = ((v % 2) * 2 - 1) * (0.65 + v * 0.12)
            voiceDetuneMult[v] = 2.0.pow((detuneCents * spread) / 1200.0)
            // Attenuate pre-tanh high harmonics on high soprano voices to avoid upper-register grit
            voiceHighHarmAtten[v] = 1.0 - ((hz - 850.0) / 2200.0).coerceIn(0.0, 0.72)
            voiceStartSample[v] = (v * strumSec * renderRate).roundToInt()
        }
        val subMidi = (rootMidi + invIntervals.first() - 12).coerceIn(24, 72)
        if (addSubNote) {
            val subIdx = voiceCount - 1
            val subHz = Sub808Synth.noteToHz(subMidi)
            voiceBaseInc[subIdx] = subHz / renderRate
            voicePhaseA[subIdx] = 0.0
            voicePhaseB[subIdx] = 0.25
            voicePhaseC[subIdx] = 0.0
            voiceGain[subIdx] = 0.58
            voiceDetuneMult[subIdx] = 2.0.pow((detuneCents * 0.25) / 1200.0)
            voiceHighHarmAtten[subIdx] = 1.0
            voiceStartSample[subIdx] = 0
        }
        val voiceNorm = 0.72 / sqrt(voiceGain.sumOf { it * it }.coerceAtLeast(1.0))

        // Polyphonic resonant filter + timbre-specific transient & BBD chorus + RE-201 dual-tap tape echo
        val svf = ResonantSvf(baseCutoffHz, resonanceQ, renderRate)
        val chorusBufLen = (0.025 * renderRate).roundToInt().coerceAtLeast(64)
        val chorusBuf = DoubleArray(chorusBufLen)
        var chorusWrite = 0
        var chorusPhase = rng.nextUnitDouble()
        val chorusInc = 0.68 / renderRate
        var choirPwmPhase = rng.nextUnitDouble()
        val choirPwmInc = 1.18 / renderRate

        val echoDelaySamples = (tapeEchoSec * renderRate).roundToInt().coerceIn(32, renderRate)
        val echoSecondaryOffset = (echoDelaySamples * 0.75).roundToInt().coerceIn(16, echoDelaySamples - 1)
        val echoBuf = DoubleArray(echoDelaySamples)
        var echoIdx = 0
        var echoLpState = 0.0
        var echoHpLpState = 0.0
        val echoLpAlpha = 1.0 - exp(-TWO_PI * 2600.0 / renderRate)
        val echoHpAlpha = 1.0 - exp(-TWO_PI * 145.0 / renderRate)

        val ampDecayStep = exp(-1.0 / (decaySec * renderRate))
        val filterDecayStep = exp(-1.0 / (filterDecaySec * renderRate))
        val pitchDecayStep = exp(-1.0 / (pitchDecaySec * renderRate))
        val tineDecayStep = exp(-1.0 / (0.042 * renderRate))

        var ampEnv = 1.0
        var filterEnv = 1.0
        var pitchEnv = if (abs(pitchSweepSemi) > 0.05) 1.0 else 0.0
        var tineEnv = 1.0
        var wowPhaseSlow = rng.nextUnitDouble()
        var wowPhaseFast = rng.nextUnitDouble()
        val wowIncSlow = 0.82 / renderRate
        val wowIncFast = 5.35 / renderRate

        var noiseLpState = 0.0
        val noiseHpAlpha = 1.0 - exp(-TWO_PI * 1600.0 / renderRate)

        val lowestActiveMidi = if (addSubNote) min(rootMidi + invIntervals.first(), subMidi) else (rootMidi + invIntervals.first())
        val minNoteHz = Sub808Synth.noteToHz(lowestActiveMidi)
        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = minNoteHz < 140.0
        )

        var cachedPitchEnv = -2.0
        var cachedFilterEnv = -2.0
        var cachedPitchRatio = 1.0
        var cachedWowRatio = 1.0
        var cachedCutoffHz = baseCutoffHz
        val releaseSamples = minOf(280, length / 5).toDouble().coerceAtLeast(10.0)
        val reverseDecayStep = exp(-1.0 / (0.014 * renderRate))
        var reverseTailEnv = 1.0

        val invRenderRate = 1.0 / renderRate
        val invAttackSec = 1.0 / attackSec
        val invDecaySec = 1.0 / decaySec
        val invReleaseSamples = 1.0 / releaseSamples
        val invStrumOnset = 1.0 / strumOnsetSamples.coerceAtLeast(1)
        val invNyquistFade = 1.0 / 0.035
        val maxBbdDelay = (chorusBufLen - 2).toDouble()
        val usePwm = patch.timbre == PolyStackTimbre.DARK_DRILL_CHOIR
        val useFifthHit = patch.timbre == PolyStackTimbre.BRASS_ORCH_HIT
        val useChorus = chorusMix > 0.01
        val useEcho = tapeEchoMix > 0.01
        val useWow = wowFlutter > 0.01
        val useAzimuthDip = patch.timbre == PolyStackTimbre.LOFI_VINYL_SAMPLE && wowFlutter > 0.05
        val isVinyl = patch.timbre == PolyStackTimbre.LOFI_VINYL_SAMPLE
        val useNoise = noiseMix > 1e-4
        val voiceCachedIncA = DoubleArray(voiceCount)
        val voiceCachedIncB = DoubleArray(voiceCount)
        val voiceCachedIncC = DoubleArray(voiceCount)
        val voiceCachedGainNyquist = DoubleArray(voiceCount)

        for (i in 0 until renderLen) {
            if ((i and 2047) == 0) checkCancelled()
            val t = i * invRenderRate

            // Control sub-rate pitch & filter updates
            if ((i and 7) == 0) {
                val wowOffset = if (useWow) {
                    val w = SynthAudioCommon.fastSinNorm(wowPhaseSlow) * 0.72 + SynthAudioCommon.fastSinNorm(wowPhaseFast) * 0.28
                    w * 0.0085 * wowFlutter
                } else 0.0
                cachedWowRatio = 1.0 + wowOffset
                if (pitchEnv > 1e-4 && abs(pitchEnv - cachedPitchEnv) > 1e-4) {
                    cachedPitchRatio = 2.0.pow((pitchSweepSemi * pitchEnv) / 12.0)
                    cachedPitchEnv = pitchEnv
                } else if (pitchEnv <= 1e-4) {
                    cachedPitchRatio = 1.0
                }
                val pitchWow = cachedPitchRatio * cachedWowRatio
                for (v in 0 until voiceCount) {
                    val incARaw = voiceBaseInc[v] * pitchWow
                    val incBRaw = incARaw * voiceDetuneMult[v]
                    val incA = incARaw.coerceIn(0.0, 0.44)
                    voiceCachedIncA[v] = incA
                    voiceCachedIncB[v] = incBRaw.coerceIn(0.0, 0.44)
                    if (useFifthHit) voiceCachedIncC[v] = (incA * 1.498307).coerceIn(0.0, 0.44)
                    val nyquistFade = ((0.205 - max(incARaw, incBRaw)) * invNyquistFade).coerceIn(0.0, 1.0)
                    voiceCachedGainNyquist[v] = voiceGain[v] * nyquistFade
                }

                val curFilterEnv = if (isReverse) (t * invDecaySec).coerceIn(0.0, 1.0) else filterEnv
                if (abs(curFilterEnv - cachedFilterEnv) > 1e-4) {
                    val envRatio = 2.0.pow((filterEnvSemi * curFilterEnv) / 12.0)
                    cachedCutoffHz = (baseCutoffHz * envRatio).coerceIn(180.0, 18500.0)
                    svf.setCutoff(cachedCutoffHz)
                    cachedFilterEnv = curFilterEnv
                }
            }

            // Sum polyphonic chord stack according to PolyStackTimbre with click-free note strum, per-voice tine, & Nyquist guard
            var chordSum = 0.0
            val pwmPos = if (usePwm) SynthAudioCommon.fastSinNorm(choirPwmPhase) else 0.0
            for (v in 0 until voiceCount) {
                val localSamples = i - voiceStartSample[v]
                if (localSamples < 0) continue
                val voiceOnsetRamp = if (localSamples < strumOnsetSamples) {
                    0.5 * (1.0 - cos(PI * localSamples * invStrumOnset))
                } else 1.0
                val vTine = voiceTineEnv[v]
                val incA = voiceCachedIncA[v]
                val incB = voiceCachedIncB[v]
                val pa = voicePhaseA[v]
                val pb = voicePhaseB[v]
                val pc = voicePhaseC[v]
                val harmAtten = voiceHighHarmAtten[v]
                val osc = when (patch.timbre) {
                    PolyStackTimbre.JAZZ_TAPE_RHODES -> {
                        val fund = SynthAudioCommon.fastSinNorm(pa)
                        val p2 = pa * 2.0
                        val body2 = SynthAudioCommon.fastSinNorm(if (p2 >= 1.0) p2 - 1.0 else p2) * 0.24 * harmAtten
                        val p7 = pb * 7.0
                        val tine = SynthAudioCommon.fastSinNorm(p7 - p7.toInt()) * 0.42 * vTine * harmAtten
                        tanh((fund + body2) * 1.15) + tine
                    }
                    PolyStackTimbre.JUNO_CHORUS_SAW -> {
                        val saw = bandlimitedSaw(pa, incA) * 0.56
                        val saw2 = bandlimitedSaw(pb, incB) * 0.34
                        val sub = SynthAudioCommon.fastSinNorm(pa) * 0.25
                        saw + saw2 + sub
                    }
                    PolyStackTimbre.M1_HOUSE_ORGAN -> {
                        // Percussive 90s organ drawbars (8', 4', 2 2/3', 2') + fast key click harmonic
                        val d1 = SynthAudioCommon.fastSinNorm(pa) * 0.56
                        val p2 = pa * 2.0
                        val d2 = SynthAudioCommon.fastSinNorm(if (p2 >= 1.0) p2 - 1.0 else p2) * 0.42
                        val p3 = pa * 3.0
                        val d3 = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * (0.28 + 0.38 * vTine) * harmAtten
                        val p4 = pb * 4.0
                        val d4 = SynthAudioCommon.fastSinNorm(p4 - p4.toInt()) * 0.18 * harmAtten
                        d1 + d2 + d3 + d4
                    }
                    PolyStackTimbre.DUB_TECHNO_CHORD -> {
                        val saw = bandlimitedSaw(pa, incA) * 0.52
                        val pulse = bandlimitedPulse(pb, incB, 0.34) * 0.48
                        saw + pulse
                    }
                    PolyStackTimbre.BRASS_ORCH_HIT -> {
                        val saw1 = bandlimitedSaw(pa, incA) * 0.56
                        val saw2 = bandlimitedSaw(pb, incB) * 0.42
                        val fifthHit = SynthAudioCommon.fastSinNorm(pc) * 0.24 * harmAtten
                        saw1 + saw2 + fifthHit
                    }
                    PolyStackTimbre.LOFI_VINYL_SAMPLE -> {
                        val tri = SynthAudioCommon.bandLimitedTriangle(pa, incA)
                        val warmSin = SynthAudioCommon.fastSinNorm(pb)
                        val p3 = pa * 3.0
                        val horn = SynthAudioCommon.fastSinNorm(p3 - p3.toInt()) * 0.22 * harmAtten
                        tanh((tri * 0.55 + warmSin * 0.48 + horn) * 1.28)
                    }
                    PolyStackTimbre.DARK_DRILL_CHOIR -> {
                        val pw = (0.28 + 0.16 * pwmPos + (v - 1.5) * 0.03).coerceIn(0.10, 0.85)
                        val p1 = bandlimitedPulse(pa, incA, pw) * 0.45
                        val tri2 = SynthAudioCommon.bandLimitedTriangle(pb, incB) * 0.55
                        p1 + tri2
                    }
                    PolyStackTimbre.SUPER_RAVE_STAB -> {
                        val s1 = bandlimitedSaw(pa, incA) * 0.52
                        val s2 = bandlimitedSaw(pb, incB) * 0.50
                        val s3 = bandlimitedPulse(pa, incA, 0.18) * 0.35
                        s1 + s2 + s3
                    }
                }
                chordSum += osc * voiceCachedGainNyquist[v] * voiceOnsetRamp
                var nextPa = pa + incA
                if (nextPa >= 1.0) nextPa -= 1.0
                voicePhaseA[v] = nextPa
                var nextPb = pb + incB
                if (nextPb >= 1.0) nextPb -= 1.0
                voicePhaseB[v] = nextPb
                if (useFifthHit) {
                    var nextPc = pc + voiceCachedIncC[v]
                    if (nextPc >= 1.0) nextPc -= 1.0
                    voicePhaseC[v] = nextPc
                }
                voiceTineEnv[v] = vTine * tineDecayStep
            }

            // Optional vinyl crackle / brass lip breath transient noise
            val noiseSig = if (useNoise) {
                val white = rng.nextSignedDouble()
                noiseLpState += noiseHpAlpha * (white - noiseLpState)
                val hpNoise = white - noiseLpState
                if (isVinyl) {
                    val crackle = if (rng.nextUnitDouble() < 0.0045) hpNoise * 1.8 else 0.0
                    (hpNoise * 0.28 + crackle) * noiseMix * ampEnv
                } else {
                    hpNoise * noiseMix * tineEnv * 0.75
                }
            } else 0.0

            val filtered = svf.process(chordSum * voiceNorm + noiseSig)

            val attackGain = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t * invAttackSec))) else 1.0
            val tapeAzimuthDip = if (useAzimuthDip) {
                1.0 - 0.10 * wowFlutter * (0.5 + 0.5 * SynthAudioCommon.fastSinNorm(wowPhaseSlow))
            } else 1.0
            val effectiveAmp = if (!isReverse) {
                ampEnv * attackGain * tapeAzimuthDip
            } else {
                if (t <= decaySec) {
                    (t * invDecaySec).coerceIn(0.0, 1.0).pow(1.85) * attackGain * tapeAzimuthDip
                } else {
                    reverseTailEnv *= reverseDecayStep
                    reverseTailEnv * tapeAzimuthDip
                }
            }
            val gatedVoice = filtered * effectiveAmp

            // 3-Phase Solina/Juno BBD Ensemble Chorus line (120-degree LFO phase spread, zero-allocation)
            val chorusOut = if (useChorus) {
                chorusBuf[chorusWrite] = gatedVoice

                val ph0 = chorusPhase
                val delay0 = ((8.2 + 3.0 * SynthAudioCommon.fastSinNorm(ph0)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
                val pos0 = (chorusWrite - delay0 + chorusBufLen) % chorusBufLen
                val i0a = pos0.toInt() % chorusBufLen
                val i0b = (i0a + 1) % chorusBufLen
                val frac0 = pos0 - floor(pos0)
                val tap0 = chorusBuf[i0a] * (1.0 - frac0) + chorusBuf[i0b] * frac0

                val ph1 = (chorusPhase + 0.3333).let { if (it >= 1.0) it - 1.0 else it }
                val delay1 = ((10.6 + 3.0 * SynthAudioCommon.fastSinNorm(ph1)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
                val pos1 = (chorusWrite - delay1 + chorusBufLen) % chorusBufLen
                val i1a = pos1.toInt() % chorusBufLen
                val i1b = (i1a + 1) % chorusBufLen
                val frac1 = pos1 - floor(pos1)
                val tap1 = chorusBuf[i1a] * (1.0 - frac1) + chorusBuf[i1b] * frac1

                val ph2 = (chorusPhase + 0.6667).let { if (it >= 1.0) it - 1.0 else it }
                val delay2 = ((13.0 + 3.0 * SynthAudioCommon.fastSinNorm(ph2)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
                val pos2 = (chorusWrite - delay2 + chorusBufLen) % chorusBufLen
                val i2a = pos2.toInt() % chorusBufLen
                val i2b = (i2a + 1) % chorusBufLen
                val frac2 = pos2 - floor(pos2)
                val tap2 = chorusBuf[i2a] * (1.0 - frac2) + chorusBuf[i2b] * frac2

                chorusWrite = (chorusWrite + 1) % chorusBufLen
                chorusPhase = (chorusPhase + chorusInc).let { if (it >= 1.0) it - 1.0 else it }
                val ensemble = (tap0 + tap1 + tap2) / 3.0
                gatedVoice * (1.0 - chorusMix * 0.30) + ensemble * chorusMix * 0.68
            } else {
                gatedVoice
            }

            // RE-201 dual-tap tape echo: warm LPF + feedback HPF applied cleanly on all repeats including the first
            val wetSignal = if (useEcho) {
                val mainTap = echoBuf[echoIdx]
                val echoReadOut = if (patch.stereoPingPongTap) {
                    val secIdx = (echoIdx + echoDelaySamples - echoSecondaryOffset) % echoDelaySamples
                    mainTap * 0.70 + echoBuf[secIdx] * 0.36
                } else {
                    mainTap
                }
                echoLpState += echoLpAlpha * (echoReadOut - echoLpState)
                echoHpLpState += echoHpAlpha * (echoLpState - echoHpLpState)
                val cleanEchoFb = echoLpState - echoHpLpState
                echoBuf[echoIdx] = tanh((chorusOut + cleanEchoFb * echoFeedback) * 0.92) / 0.92
                echoIdx = (echoIdx + 1) % echoDelaySamples
                chorusOut + cleanEchoFb * tapeEchoMix
            } else {
                chorusOut
            }

            val frame = if (oversample == 2) i shr 1 else i / oversample
            val tailRelease = ((length - 1 - frame) * invReleaseSamples).coerceIn(0.0, 1.0)
            val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.016, 0f)
            val totalGain = tailRelease * level * velGain * punch

            if (postChain.step(i, wetSignal, totalGain)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }

            ampEnv *= ampDecayStep
            filterEnv *= filterDecayStep
            pitchEnv *= pitchDecayStep
            tineEnv *= tineDecayStep
            if (usePwm) {
                choirPwmPhase = (choirPwmPhase + choirPwmInc).let { if (it >= 1.0) it - 1.0 else it }
            }
            if (useWow) {
                wowPhaseSlow = (wowPhaseSlow + wowIncSlow).let { if (it >= 1.0) it - 1.0 else it }
                wowPhaseFast = (wowPhaseFast + wowIncFast).let { if (it >= 1.0) it - 1.0 else it }
            }
        }

        val microFade = minOf(32, pcm.size / 4)
        for (f in 0 until microFade) {
            val w = 0.5 * (1.0 - cos(PI * f / microFade))
            pcm[f] = (pcm[f] * w).roundToInt().toShort()
            pcm[pcm.lastIndex - f] = (pcm[pcm.lastIndex - f] * w).roundToInt().toShort()
        }
        FloatRenderCapture.applyMicroFade(microFade)
        return SynthAudioCommon.trimRenderedTail(pcm)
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
            ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.DUB_TECHNO, ChordStabGenre.DANCEHALL_90S -> DriveCharacter.TAPE_WARMTH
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
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.NEO_SOUL_CHORD -> PolyStackTimbre.BRASS_ORCH_HIT
            ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DANCEHALL_90S -> PolyStackTimbre.BRASS_ORCH_HIT
            ChordStabGenre.DETROIT_RAVE -> PolyStackTimbre.BRASS_ORCH_HIT
            ChordStabGenre.TRANCE_EUPHORIA, ChordStabGenre.SYNTHWAVE_BRASS -> PolyStackTimbre.SUPER_RAVE_STAB
            ChordStabGenre.TRAP_DARK_PAD -> PolyStackTimbre.LOFI_VINYL_SAMPLE
            ChordStabGenre.ANY -> PolyStackTimbre.BRASS_ORCH_HIT
        }

        // Chop-flip genres choke each preceding chop in Mute Group 3 (independent of Bass Mute Group 2)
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
            ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> random.nextDouble(1350.0, 2400.0).toFloat()
            ChordStabGenre.DUB_TECHNO -> random.nextDouble(950.0, 1850.0).toFloat()
            ChordStabGenre.TRAP_DARK_PAD -> random.nextDouble(1250.0, 2300.0).toFloat()
            ChordStabGenre.DETROIT_RAVE, ChordStabGenre.TRANCE_EUPHORIA -> random.nextDouble(3200.0, 5800.0).toFloat()
            else -> random.nextDouble(2200.0, 4200.0).toFloat()
        }
        val baseWow = when (targetGenre) {
            ChordStabGenre.LOFI_JAZZ_SP -> random.nextDouble(0.24, 0.46).toFloat()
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
                ChordStabGenre.NEO_SOUL_CHORD, ChordStabGenre.LOFI_JAZZ_SP -> random.nextDouble(4.0, 15.0).toFloat()
                ChordStabGenre.BOOM_BAP_SOUL -> random.nextDouble(2.0, 8.0).toFloat()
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
                ChordStabGenre.LOFI_JAZZ_SP, ChordStabGenre.BOOM_BAP_SOUL -> 0.10f
                ChordStabGenre.DETROIT_RAVE -> 0.06f
                else -> 0.03f
            },
            drive = when (targetGenre) {
                ChordStabGenre.BOOM_BAP_SOUL, ChordStabGenre.DETROIT_RAVE -> random.nextDouble(0.26, 0.42).toFloat()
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

        // Smooth voice-leading anchor around tonic centroid so consecutive scale chords stay cohesive
        val targetCentroid = chordBaseRoot + 7.5
        fun bestVoiceLedInversion(midi: Int, quality: ChordQuality): Int {
            if (targetGenre == ChordStabGenre.DETROIT_RAVE) return 0
            return intArrayOf(-1, 0, 1).minBy { inv ->
                val centroid = midi + voicedIntervals(quality.intervals, inv).average()
                abs(centroid - targetCentroid)
            }
        }

        // Pads 01..07: 7 Diatonic Scale-Degree Chord Chops with smooth voice leading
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

        // Pad 08: Tonic +Octave Lift Chord Chop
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

        // Pad 09: Drop-2+4 Spread Bass Inversion Root Chop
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

        // Pad 10: Airy Open Upper Inversion on IV / bVI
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

        // Pad 11: Modal Suspended Stab (SUS4_7 / SUS2) on V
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

        // Pad 12: Turnaround Passing Chord (diatonic-aware or dim/dom turnaround)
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

        // Pad 13: Tight Staccato Chop Stab (diatonic root quality)
        val staccPatch = makeChop(
            midi = chordBaseRoot,
            quality = rootQ,
            inversion = 0,
            decayMult = 0.75f,
            cutoffMult = 1.22f,
            articulation = VoiceArticulation.MUTED
        )
        specs.add(ChordPadSpec(12, "Stab ${Sub808Synth.noteName(chordBaseRoot).dropLast(1)}${rootQ.shortLabel}", chopMuteGroup, staccPatch))

        // Pad 14: Contrast Poly-Timbre Layer Chop (Orch Hit / Brass / Juno / Vinyl alt)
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

        // Pad 15: Heavy Sub-Octave Power/Fifth Stack
        val subPowMidi = (chordBaseRoot - 12).coerceAtLeast(36)
        val powPatch = makeChop(
            midi = subPowMidi,
            quality = ChordQuality.POWER_OCT,
            timbre = if (targetGenre == ChordStabGenre.NEO_SOUL_CHORD) PolyStackTimbre.JUNO_CHORUS_SAW else mainTimbre,
            decayMult = 1.05f,
            cutoffMult = 0.82f
        )
        specs.add(ChordPadSpec(14, "Pow ${Sub808Synth.noteName(subPowMidi)}5", chopMuteGroup, powPatch))

        // Pad 16: Tape Echo Swell / Dub Wash Chop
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
