package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [STB] 90s Club / UKG / House Stab Engine.
 */
enum class ClubStabGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Club Stab (Wildcard)", "Any STB", "Picks a fresh 16-pad 90s house, UKG & rave stab bank each roll"),
    HOUSE_90S_M1("90s House & M1 Organ", "90s M1", "Iconic M1 organ bass/chords, bright piano hammers & club slapback"),
    UKG_2STEP("UK Garage & Speed 2-Step", "UKG Stab", "Snappy minor-7th organ hits, punchy sub stabs & tight skippy chords"),
    JUNGLE_RAVE("90s Jungle & Rave Chords", "Rave Stb", "Detuned Juno/Alpha fifth stabs, M1 piano hits & warehouse slap"),
    DEEP_HOUSE("Deep House & Dub Chords", "Deep Hse", "Warm filtered minor-9th stabs, BBD chorus & smoky room tails"),
    FRENCH_TOUCH("French Touch & Disco Filter", "French Hse", "Phased resonant filter-swept chord stabs, sub-octave punches & grit"),
    DETROIT_TECHNO_CHORD("Detroit Techno Minor Stabs", "Detroit", "Deep dubby minor-9th saw/organ chords with warm tape echo & filter sweep"),
    HARDCORE_BREAKBEAT_92("92 Hardcore & Prodigy Rave", "92 Rave", "Raw 12-bit rave organ/piano stabs, fifth stacks & gritty overdrive"),
    AMAPIANO_JAZZ_CHORD("Amapiano Deep Rhodes/Organ", "Amapi Stb", "Soulful minor-9th/11th percussive organ & warm electric chord stabs")
}

/**
 * Authentic 90s club / UKG / house hardware & sampler stab architectures.
 */
enum class ClubStabStyle(val label: String, val shortTag: String) {
    AUTO("Auto Hybrid", "Stb"),
    M1_ORGAN_2("Korg M1 Organ 2", "M1Org"),
    M1_HOUSE_PIANO("Korg M1 House Piano", "M1Pno"),
    JUNO_RAVE_STAB("Juno / S950 Rave Stab", "Rave"),
    DEEP_RHODES_ORGAN("Deep Rhodes / Organ", "Deep"),
    FRENCH_DISCO_CHORD("French Disco Filter", "Frnch")
}

data class ClubStabPatch(
    val rootMidi: Int = 57,
    val quality: ChordQuality = ChordQuality.MIN7,
    val organMix: Float = 0.65f, // 1.0 = M1 organ perc, 0.0 = Juno/rave saw stack
    val pianoHammer: Float = 0.38f,
    val detuneCents: Float = 14f,
    val cutoffHz: Float = 3600f,
    val resonanceQ: Float = 2.0f,
    val decayMs: Float = 270f,
    val slapEchoMix: Float = 0.22f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isFrenchPhased: Boolean = false,
    val level: Float = 0.88f,
    val seed: Int = 1,
    val stabStyle: ClubStabStyle = ClubStabStyle.AUTO,
    val chorusMix: Float = 0.18f,
    val phaserFeedback: Float = 0.42f,
    val strumMs: Float = 0f,
    val compPump: Float = 0.24f
) {
    fun resolvedStyle(): ClubStabStyle = when {
        stabStyle != ClubStabStyle.AUTO -> stabStyle
        isFrenchPhased -> ClubStabStyle.FRENCH_DISCO_CHORD
        organMix >= 0.72f -> ClubStabStyle.M1_ORGAN_2
        pianoHammer >= 0.52f && organMix >= 0.35f -> ClubStabStyle.M1_HOUSE_PIANO
        organMix <= 0.30f -> ClubStabStyle.JUNO_RAVE_STAB
        else -> ClubStabStyle.DEEP_RHODES_ORGAN
    }

    fun validated(): ClubStabPatch = copy(
        rootMidi = rootMidi.coerceIn(28, 84),
        organMix = (if (organMix.isFinite()) organMix else 0.65f).coerceIn(0f, 1f),
        pianoHammer = (if (pianoHammer.isFinite()) pianoHammer else 0.38f).coerceIn(0f, 1f),
        detuneCents = (if (detuneCents.isFinite()) detuneCents else 14f).coerceIn(0f, 40f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 3600f).coerceIn(350f, 14000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 2.0f).coerceIn(0.6f, 6.0f),
        decayMs = (if (decayMs.isFinite()) decayMs else 270f).coerceIn(65f, 1200f),
        slapEchoMix = (if (slapEchoMix.isFinite()) slapEchoMix else 0.22f).coerceIn(0f, 0.7f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f),
        chorusMix = (if (chorusMix.isFinite()) chorusMix else 0.18f).coerceIn(0f, 0.85f),
        phaserFeedback = (if (phaserFeedback.isFinite()) phaserFeedback else 0.42f).coerceIn(0f, 0.78f),
        strumMs = (if (strumMs.isFinite()) strumMs else 0f).coerceIn(0f, 18f),
        compPump = (if (compPump.isFinite()) compPump else 0.24f).coerceIn(0f, 0.85f)
    )
}

/**
 * Pure Kotlin [STB] 90s Club / UKG / House / Rave / French Touch / Amapiano Stab Synthesizer.
 *
 * Built from zero around 5 classic club hardware & sampler architectures:
 * 1. M1_ORGAN_2: Korg M1 Organ 2 drawbars (16' + 8' + 4' + percussive 2-2/3' + 2'), mechanical
 *    key-click transient, and 800 Hz crossover dual-rotor Leslie Doppler horn + bass drum cabinet.
 * 2. M1_HOUSE_PIANO: Triple-string unison Korg M1 Piano 16' with stiff-string stretched partials
 *    (1x..6.095x), bright metallic FM hammer strike, dual-band hammer knock (woody thump + steel bite),
 *    and resonant soundboard + duplex sheen formants.
 * 3. JUNO_RAVE_STAB: Detuned 3-osc Juno/Alpha saw + swept PWM + sub square + Akai S950 attack snap,
 *    chord-tracked sampler formant resonance, and pitch-proportional S950 variable-clock 12-bit grit.
 * 4. DEEP_RHODES_ORGAN: Railsback stretch-tuned Fender Rhodes (6.272x & 13.92x clamped steel tines +
 *    velocity magnetic pickup bark + warm suitcase tremolo) blended with a 16'+8' deep organ bed.
 * 5. FRENCH_DISCO_CHORD: Sampled disco strings + Burgers-Fubini disco horn + clav chord stack through
 *    per-voice 24 dB/oct resonant filters, a 6-stage resonant-feedback Small Stone phaser, and
 *    Alesis 3630-style aggressive club bus pump compression.
 *
 * Finished with Hermite 3-phase BBD chorus, Hadamard-diffused club/warehouse room reflections,
 * and dual-tap syncopated tape-modulated club slapback echo.
 */
object ClubStabSynth {
    private const val SR = DrumSynth.SAMPLE_RATE
    private const val TWO_PI = 2.0 * PI
    private const val INV_TWO_PI = 1.0 / TWO_PI

    fun resolveGenre(genre: ClubStabGenre, random: Random): ClubStabGenre {
        if (genre != ClubStabGenre.ANY) return genre
        val pool = ClubStabGenre.entries.filter { it != ClubStabGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    private fun inScaleRegister(targetMidi: Int, rootNote: Int, scale: MusicalScale, range: IntRange): Int {
        var folded = targetMidi
        while (folded < range.first) folded += 12
        while (folded > range.last) folded -= 12
        val pitchClasses = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        val candidates = range.filter { Math.floorMod(it - rootNote, 12) in pitchClasses }
        if (candidates.isEmpty()) return folded.coerceIn(range)
        return candidates.minBy { abs(it - folded) }
    }

    private fun diatonicClubChordQuality(
        chordMidi: Int,
        rootNote: Int,
        scale: MusicalScale,
        genre: ClubStabGenre,
        fallbackPool: List<ChordQuality>,
        rng: Random
    ): ChordQuality {
        if (genre in setOf(ClubStabGenre.JUNGLE_RAVE, ClubStabGenre.HARDCORE_BREAKBEAT_92) && rng.nextFloat() < 0.55f) {
            return ChordQuality.POWER_OCT
        }
        val mask = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        fun hasInterval(semi: Int) = Math.floorMod(chordMidi + semi - rootNote, 12) in mask
        val hasMin3 = hasInterval(3)
        val hasMaj3 = hasInterval(4)
        val hasMaj7 = hasInterval(11)
        return when {
            hasMin3 -> if (genre in setOf(ClubStabGenre.DEEP_HOUSE, ClubStabGenre.DETROIT_TECHNO_CHORD, ClubStabGenre.AMAPIANO_JAZZ_CHORD, ClubStabGenre.FRENCH_TOUCH) && rng.nextBoolean()) {
                ChordQuality.MIN9
            } else {
                ChordQuality.MIN7
            }
            hasMaj3 -> when {
                hasMaj7 && genre in setOf(ClubStabGenre.DEEP_HOUSE, ClubStabGenre.AMAPIANO_JAZZ_CHORD, ClubStabGenre.FRENCH_TOUCH) -> ChordQuality.MAJ7
                rng.nextBoolean() -> ChordQuality.DOM9
                else -> ChordQuality.SUS4_7
            }
            else -> fallbackPool[rng.nextInt(fallbackPool.size)]
        }
    }

    fun generateRandomClubStabKit(
        genre: ClubStabGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val baseRoot = rootNote.coerceIn(24, 54)
        val scalePool = scale.generateNotes(baseRoot, 24)
        fun degreeMidi(deg: Int): Int = scalePool[deg.coerceIn(0, scalePool.lastIndex)]

        var bassRoot = rootNote
        while (bassRoot < 28) bassRoot += 12
        while (bassRoot > 40) bassRoot -= 12
        val subPool = scale.generateNotes(bassRoot, 8)
        val subDegrees = intArrayOf(0, 4, 2, 5)
        val midChordDegrees = intArrayOf(7, 8, 9, 10, 11, 12)
        val highChordDegrees = intArrayOf(10, 11, 12, 13, 14, 16)
        val qualities = when (g) {
            ClubStabGenre.DEEP_HOUSE, ClubStabGenre.DETROIT_TECHNO_CHORD, ClubStabGenre.AMAPIANO_JAZZ_CHORD -> listOf(
                ChordQuality.MIN9, ChordQuality.MIN7, ChordQuality.DOM9, ChordQuality.SUS4_7, ChordQuality.MAJ7
            )
            ClubStabGenre.JUNGLE_RAVE, ClubStabGenre.HARDCORE_BREAKBEAT_92 -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.SUS2, ChordQuality.POWER_OCT
            )
            else -> listOf(
                ChordQuality.MIN7, ChordQuality.MIN9, ChordQuality.POWER_OCT, ChordQuality.SUS4_7, ChordQuality.DOM9
            )
        }

        val specs = (0 until 16).map { idx ->
            checkCancelled()
            val isOrganSub = idx < 4
            val midi = when {
                isOrganSub -> {
                    val deg = if (idx == 0) 0 else (subDegrees[idx] + random.nextInt(0, 2)).coerceIn(1, subPool.lastIndex)
                    inScaleRegister(subPool[deg], bassRoot, scale, 28..45)
                }
                idx < 10 -> {
                    val baseDeg = midChordDegrees[(idx - 4).coerceIn(0, midChordDegrees.lastIndex)]
                    val jitter = if (idx > 4 && random.nextFloat() < 0.35f) 1 else 0
                    inScaleRegister(degreeMidi(baseDeg + jitter) + 12, baseRoot, scale, 45..70)
                }
                else -> {
                    val baseDeg = highChordDegrees[(idx - 10).coerceIn(0, highChordDegrees.lastIndex)]
                    val jitter = if (random.nextFloat() < 0.35f) 1 else 0
                    inScaleRegister(degreeMidi(baseDeg + jitter) + 12, baseRoot, scale, 50..76)
                }
            }
            val q = if (isOrganSub) {
                ChordQuality.POWER_OCT
            } else {
                diatonicClubChordQuality(midi, baseRoot, scale, g, qualities, random)
            }
            val patch = buildPatch(g, idx, midi, isOrganSub, q, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val styleTag = patch.resolvedStyle().shortTag
            val name = if (isOrganSub) {
                "M1Sub $noteLabel"
            } else {
                "$styleTag ${noteLabel}${q.shortLabel}"
            }
            val muteGroup = if (isOrganSub) ChokeGroups.BASS else ChokeGroups.CHORDS
            Triple(name, muteGroup, patch)
        }
        return AudioRenderWorkers.mapIndexed(specs) { idx, (name, muteGroup, patch) ->
            checkCancelled()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = name, pcm = pcm, muteGroup = muteGroup, clubStabPatch = patch)
        }
    }

    private fun buildPatch(
        genre: ClubStabGenre,
        padIdx: Int,
        midi: Int,
        isOrganSub: Boolean,
        q: ChordQuality,
        rng: Random
    ): ClubStabPatch {
        val style = if (isOrganSub) {
            ClubStabStyle.M1_ORGAN_2
        } else when (genre) {
            ClubStabGenre.HOUSE_90S_M1 -> if (padIdx in 4..8) ClubStabStyle.M1_HOUSE_PIANO else ClubStabStyle.M1_ORGAN_2
            ClubStabGenre.UKG_2STEP -> if (padIdx in 12..14) ClubStabStyle.DEEP_RHODES_ORGAN else ClubStabStyle.M1_ORGAN_2
            ClubStabGenre.JUNGLE_RAVE -> if (padIdx in 10..13) ClubStabStyle.M1_HOUSE_PIANO else ClubStabStyle.JUNO_RAVE_STAB
            ClubStabGenre.DEEP_HOUSE -> ClubStabStyle.DEEP_RHODES_ORGAN
            ClubStabGenre.FRENCH_TOUCH -> ClubStabStyle.FRENCH_DISCO_CHORD
            ClubStabGenre.DETROIT_TECHNO_CHORD -> if (padIdx % 3 == 0) ClubStabStyle.DEEP_RHODES_ORGAN else ClubStabStyle.JUNO_RAVE_STAB
            ClubStabGenre.HARDCORE_BREAKBEAT_92 -> if (padIdx % 2 == 0) ClubStabStyle.M1_HOUSE_PIANO else ClubStabStyle.JUNO_RAVE_STAB
            ClubStabGenre.AMAPIANO_JAZZ_CHORD -> if (padIdx in 13..15) ClubStabStyle.M1_ORGAN_2 else ClubStabStyle.DEEP_RHODES_ORGAN
            ClubStabGenre.ANY -> ClubStabStyle.M1_ORGAN_2
        }

        val cfg = when (genre) {
            ClubStabGenre.HOUSE_90S_M1 -> floatArrayOf(0.84f, 0.64f, 9f, 4400f, 1.7f, 240f, 0.18f, 0.16f, 0.26f)
            ClubStabGenre.UKG_2STEP -> floatArrayOf(0.80f, 0.36f, 10f, 3400f, 2.1f, 180f, 0.14f, 0.18f, 0.30f)
            ClubStabGenre.JUNGLE_RAVE -> floatArrayOf(0.22f, 0.58f, 22f, 5600f, 2.5f, 285f, 0.30f, 0.24f, 0.34f)
            ClubStabGenre.DEEP_HOUSE -> floatArrayOf(0.46f, 0.28f, 13f, 2200f, 2.0f, 390f, 0.26f, 0.42f, 0.22f)
            ClubStabGenre.FRENCH_TOUCH -> floatArrayOf(0.18f, 0.34f, 16f, 3800f, 3.2f, 270f, 0.16f, 0.30f, 0.58f)
            ClubStabGenre.DETROIT_TECHNO_CHORD -> floatArrayOf(0.32f, 0.20f, 15f, 2400f, 2.8f, 420f, 0.38f, 0.34f, 0.24f)
            ClubStabGenre.HARDCORE_BREAKBEAT_92 -> floatArrayOf(0.55f, 0.76f, 24f, 6200f, 2.5f, 255f, 0.26f, 0.22f, 0.42f)
            ClubStabGenre.AMAPIANO_JAZZ_CHORD -> floatArrayOf(0.68f, 0.32f, 11f, 2900f, 1.8f, 370f, 0.22f, 0.36f, 0.20f)
            ClubStabGenre.ANY -> floatArrayOf(0.65f, 0.38f, 14f, 3600f, 2.0f, 270f, 0.22f, 0.20f, 0.24f)
        }

        val isPhased = genre == ClubStabGenre.FRENCH_TOUCH ||
            (genre == ClubStabGenre.DETROIT_TECHNO_CHORD && rng.nextFloat() < 0.35f)
        val strum = when {
            isOrganSub -> 0f
            style == ClubStabStyle.DEEP_RHODES_ORGAN -> 3.5f + rng.nextFloat() * 7.5f
            style == ClubStabStyle.M1_HOUSE_PIANO -> 1.5f + rng.nextFloat() * 3.5f
            else -> 0f
        }

        return ClubStabPatch(
            rootMidi = midi,
            quality = q,
            organMix = if (isOrganSub) 0.96f else (cfg[0] + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.05f, 0.98f),
            pianoHammer = if (isOrganSub) 0.16f else (cfg[1] + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.05f, 0.95f),
            detuneCents = if (isOrganSub) 4f + rng.nextFloat() * 4f else (cfg[2] + (rng.nextFloat() - 0.5f) * 6f).coerceIn(3f, 36f),
            cutoffHz = cfg[3] * (0.80f + rng.nextFloat() * 0.40f),
            resonanceQ = (cfg[4] + (rng.nextFloat() - 0.5f) * 0.6f).coerceIn(0.8f, 5.2f),
            decayMs = if (isOrganSub) 195f + rng.nextFloat() * 65f else cfg[5] + rng.nextFloat() * 140f,
            slapEchoMix = if (isOrganSub) 0.05f else (cfg[6] + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0.04f, 0.58f),
            drive = when (genre) {
                ClubStabGenre.FRENCH_TOUCH, ClubStabGenre.HARDCORE_BREAKBEAT_92 -> 0.28f + rng.nextFloat() * 0.14f
                else -> 0.16f + rng.nextFloat() * 0.12f
            },
            driveCharacter = if (genre in setOf(ClubStabGenre.FRENCH_TOUCH, ClubStabGenre.HARDCORE_BREAKBEAT_92)) {
                DriveCharacter.TUBE_ASYMMETRIC
            } else {
                DriveCharacter.TAPE_WARMTH
            },
            vintageMode = when (genre) {
                ClubStabGenre.JUNGLE_RAVE, ClubStabGenre.HOUSE_90S_M1, ClubStabGenre.HARDCORE_BREAKBEAT_92, ClubStabGenre.DETROIT_TECHNO_CHORD -> VintageMode.VINTAGE_12BIT
                else -> VintageMode.CLEAN_16BIT
            },
            isFrenchPhased = isPhased,
            seed = rng.nextInt(1, 99999),
            stabStyle = style,
            chorusMix = if (isOrganSub) 0.04f else (cfg[7] + (rng.nextFloat() - 0.5f) * 0.10f).coerceIn(0f, 0.68f),
            phaserFeedback = if (genre == ClubStabGenre.FRENCH_TOUCH) 0.48f + rng.nextFloat() * 0.16f else 0.36f,
            strumMs = strum,
            compPump = if (isOrganSub) 0.18f else cfg[8]
        )
    }

    private fun bandlimitedSaw(phase: Double, dt: Double): Double =
        2.0 * phase - 1.0 - SynthAudioCommon.polyBlep(phase, dt)

    private fun bandlimitedPulse(phase: Double, dt: Double, width: Double): Double {
        var p = if (phase < width) 1.0 else -1.0
        p += SynthAudioCommon.polyBlep(phase, dt)
        var pf = phase - width
        if (pf < 0.0) pf += 1.0
        p -= SynthAudioCommon.polyBlep(pf, dt)
        return p
    }

    private fun nextPow2(n: Int): Int {
        var p = 16
        while (p < n && p < 65536) p = p shl 1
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

    private fun allpassCoeffForHz(freqHz: Double, sampleRate: Int): Double {
        val w = (PI * freqHz / sampleRate).coerceIn(1e-4, PI * 0.44)
        val g = tan(w)
        return ((g - 1.0) / (g + 1.0)).coerceIn(-0.98, 0.98)
    }

    fun renderPad(patch: ClubStabPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(0)
        return ClubSession(p, velocity, checkCancelled).execute()
    }

    private class ClubSession(
        private val p: ClubStabPatch,
        velocity: Int,
        private val checkCancelled: () -> Unit
    ) {
        val style = p.resolvedStyle()
        val oversample = if (p.drive > 0.70f && p.rootMidi >= 60) 4 else 2
        val renderRate = SR * oversample
        val invRenderRate = 1.0 / renderRate
        val velLin = velocity.coerceIn(1, 127) / 127.0
        val velNorm = velLin.pow(0.75)
        val velBright = 0.34 + 0.66 * velLin.pow(0.90)
        val rng = FastAudioRng(p.seed.toLong() * 618033988L + 13L)

        val intervals = p.quality.intervals
        val dryTechnical = p.detuneCents <= 0.1f && p.slapEchoMix <= 0.001f && p.pianoHammer <= 0.001f && !p.isFrenchPhased
        val effChorus = if (dryTechnical) 0.0 else p.chorusMix.toDouble()
        val effRoom = if (dryTechnical) {
            0.0
        } else when (style) {
            ClubStabStyle.M1_HOUSE_PIANO, ClubStabStyle.JUNO_RAVE_STAB -> 0.19
            ClubStabStyle.DEEP_RHODES_ORGAN -> 0.18
            ClubStabStyle.FRENCH_DISCO_CHORD -> 0.14
            else -> 0.11
        }
        val effPump = if (dryTechnical) 0.0 else p.compPump.toDouble()

        val decaySec = (p.decayMs / 1000.0).coerceIn(0.065, 1.20)
        val strumSec = if (p.detuneCents <= 0.1f) 0.0 else (p.strumMs / 1000.0)
        val slapSec = when (style) {
            ClubStabStyle.JUNO_RAVE_STAB -> 0.118
            ClubStabStyle.DEEP_RHODES_ORGAN -> 0.136
            ClubStabStyle.FRENCH_DISCO_CHORD -> 0.106
            else -> 0.096
        }
        val echoTailExtra = if (p.slapEchoMix > 0.01f) slapSec * 3.0 else 0.0
        val totalSamples = ((decaySec * 2.45 + (intervals.size - 1) * strumSec + echoTailExtra + 0.15) * SR)
            .roundToInt()
            .coerceIn(4800, SR * 2)

        val voiceCount = intervals.size
        val useFourPole = style in setOf(ClubStabStyle.JUNO_RAVE_STAB, ClubStabStyle.FRENCH_DISCO_CHORD) ||
            (style == ClubStabStyle.AUTO && p.organMix < 0.45f)
        val stage1Q = if (useFourPole) (0.72 + (p.resonanceQ - 0.6) * 0.56).coerceIn(0.65, 3.8) else p.resonanceQ.toDouble()
        val stage2Q = if (useFourPole) (0.68 + (p.resonanceQ - 0.6) * 0.42).coerceIn(0.65, 3.2) else 0.707

        val voiceMidi = IntArray(voiceCount)
        val voiceBaseHz = DoubleArray(voiceCount)
        val voiceDtA = DoubleArray(voiceCount)
        val voiceDtB = DoubleArray(voiceCount)
        val voiceDtC = DoubleArray(voiceCount)
        val voicePhA = DoubleArray(voiceCount)
        val voicePhB = DoubleArray(voiceCount)
        val voicePhC = DoubleArray(voiceCount)
        val voiceSubPh = DoubleArray(voiceCount)
        val voiceTine1Ph = DoubleArray(voiceCount)
        val voiceTine2Ph = DoubleArray(voiceCount)
        val voiceStartSample = IntArray(voiceCount)
        val voiceHoldSamples = IntArray(voiceCount)
        val voiceAmpEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceDecayStep = DoubleArray(voiceCount)
        val voiceFiltEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceFiltStep = DoubleArray(voiceCount)
        val voiceFiltLast = DoubleArray(voiceCount) { -2.0 }
        val voiceFiltTol = DoubleArray(voiceCount)
        val voiceSvf1 = Array(voiceCount) { ResonantSvf(p.cutoffHz.toDouble(), stage1Q, renderRate) }
        val voiceSvf2 = if (useFourPole) Array(voiceCount) { ResonantSvf(p.cutoffHz.toDouble(), stage2Q, renderRate) } else emptyArray()
        val voicePercEnv = DoubleArray(voiceCount) { 1.0 }
        val voicePerc2Env = DoubleArray(voiceCount) { 1.0 }
        val voiceHammerEnv = DoubleArray(voiceCount) { 1.0 }
        val voiceGain = DoubleArray(voiceCount)
        val voiceHarmAtten = DoubleArray(voiceCount)

        val holdFrac = when (style) {
            ClubStabStyle.M1_ORGAN_2 -> 0.24
            ClubStabStyle.M1_HOUSE_PIANO -> 0.14
            ClubStabStyle.JUNO_RAVE_STAB -> 0.18
            ClubStabStyle.DEEP_RHODES_ORGAN -> 0.22
            ClubStabStyle.FRENCH_DISCO_CHORD -> 0.22
            ClubStabStyle.AUTO -> 0.20
        }
        val atkSamples = (renderRate * 0.0014).roundToInt().coerceAtLeast(10)
        val invAtkSamples = 1.0 / atkSamples
        val hasDetune = p.detuneCents > 0.1f

        init {
        for (v in 0 until voiceCount) {
            val midi = (p.rootMidi + intervals[v]).coerceIn(24, 92)
            // Subtle Railsback stretch tuning on M1 House Piano & Deep Rhodes
            val stretchCents = if (hasDetune && style in setOf(ClubStabStyle.M1_HOUSE_PIANO, ClubStabStyle.DEEP_RHODES_ORGAN)) {
                val oct = (midi - 60) / 12.0
                if (oct >= 0.0) oct * oct * 2.2 else -oct * oct * 1.1
            } else 0.0
            val hz = Sub808Synth.midiToHz(midi).toDouble() * 2.0.pow(stretchCents / 1200.0)
            voiceMidi[v] = midi
            voiceBaseHz[v] = hz
            val dt0 = hz * invRenderRate
            val detLo = 2.0.pow(-p.detuneCents / 2400.0)
            val detHi = 2.0.pow(p.detuneCents / 2400.0)
            // Triple-string piano spread uses narrower micro-detune for organic shimmer
            val pianoSpread = if (style == ClubStabStyle.M1_HOUSE_PIANO) 0.55 else 1.0
            voiceDtA[v] = dt0 * (if (hasDetune) 2.0.pow((-p.detuneCents * pianoSpread) / 2400.0) else 1.0)
            voiceDtB[v] = dt0 * (if (hasDetune) 2.0.pow((p.detuneCents * pianoSpread) / 2400.0) else 1.0)
            voiceDtC[v] = dt0 * (if (hasDetune) (if (style == ClubStabStyle.M1_HOUSE_PIANO) 1.0 else detHi * 0.5 + detLo * 0.5) else 1.0)

            voicePhA[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            voicePhB[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            voicePhC[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            voiceSubPh[v] = if (!hasDetune) 0.0 else rng.nextUnitDouble()
            voiceTine1Ph[v] = rng.nextUnitDouble()
            voiceTine2Ph[v] = rng.nextUnitDouble()

            val startSec = if (strumSec > 1e-4) v * strumSec else 0.0
            voiceStartSample[v] = (startSec * renderRate).roundToInt()

            val keyScale = 2.0.pow(((57 - midi) / 42.0).coerceIn(-0.40, 0.30))
            val vDecayTau = (decaySec * 0.42 * keyScale).coerceAtLeast(0.025)
            voiceHoldSamples[v] = (decaySec * holdFrac * renderRate).roundToInt()
            voiceDecayStep[v] = exp(-1.0 / (renderRate * vDecayTau))
            voiceFiltStep[v] = exp(-1.0 / (renderRate * (vDecayTau * 0.72).coerceAtLeast(0.018)))
            voiceFiltTol[v] = if (hasDetune) (0.955 + rng.nextUnitDouble() * 0.09) else 1.0
            voiceGain[v] = if (v == 0) 1.08 else if (v == voiceCount - 1) 0.96 else 0.94
            voiceHarmAtten[v] = 1.0 - ((hz - 750.0) / 2400.0).coerceIn(0.0, 0.72)
        }
        }

        val voiceNorm = 1.0 / sqrt(voiceGain.sumOf { it * it }.coerceAtLeast(1.0))

        // Timbre-specific acoustic body & hardware resonators
        val hammerKnockBp = ResonantSvf(if (style == ClubStabStyle.M1_HOUSE_PIANO) 1850.0 else 2150.0, 2.0, renderRate)
        val hammerThumpLp = ResonantSvf(220.0, 1.3, renderRate)
        val pianoBodyLow = ResonantSvf(285.0, 1.4, renderRate)
        val pianoBodyMid = ResonantSvf(980.0, 1.8, renderRate)
        val pianoDuplexSheen = ResonantSvf(3350.0, 2.1, renderRate)
        val organCabinet = ResonantSvf(640.0, 1.5, renderRate)
        val discoStringF1 = ResonantSvf(520.0, 1.8, renderRate)
        val discoStringF2 = ResonantSvf(1750.0, 2.0, renderRate)
        val discoHornFormant = ResonantSvf(1080.0, 2.1, renderRate)
        // Chord-tracked Akai S950 sampler formant resonance on JUNO_RAVE_STAB
        val s950FormantHz = (760.0 * 2.0.pow(((p.rootMidi - 57) / 18.0).coerceIn(-0.8, 1.0))).coerceIn(480.0, 2200.0)
        val s950Formant = ResonantSvf(s950FormantHz, 1.9, renderRate)
        val clubSubHpf = BiquadFilter(42.0, renderRate, highPass = true, q = 0.707)

        // Dual-rotor 800 Hz crossover Leslie Doppler cabinet for M1_ORGAN_2 (bypassed on M1Sub bass pads)
        val useLeslie = style == ClubStabStyle.M1_ORGAN_2 && effChorus > 0.05 && p.rootMidi >= 43
        val leslieXoverLp = BiquadFilter(800.0, renderRate, highPass = false, q = 0.707)
        val leslieXoverHp = BiquadFilter(800.0, renderRate, highPass = true, q = 0.707)
        val leslieSize = nextPow2((0.008 * renderRate).roundToInt() + 16)
        val leslieBuf = if (useLeslie) DoubleArray(leslieSize) else DoubleArray(0)
        val leslieMask = leslieSize - 1
        var leslieWrite = 0
        var leslieHornPhase = rng.nextUnitDouble()
        var leslieDrumPhase = rng.nextUnitDouble()
        val leslieHornInc = 6.10 * invRenderRate
        val leslieDrumInc = 5.22 * invRenderRate

        // Akai S950 variable-clock 12-bit ZOH imaging crunch (preserves clean sub < 180 Hz)
        val useS950Clock = !dryTechnical && p.vintageMode == VintageMode.VINTAGE_12BIT &&
            style in setOf(ClubStabStyle.JUNO_RAVE_STAB, ClubStabStyle.M1_HOUSE_PIANO)
        val s950SubSplitLp = BiquadFilter(180.0, renderRate, highPass = false, q = 0.707)
        val s950ReconstructLp = ResonantSvf(8600.0, 0.75, renderRate)
        val s950ClockRate = (20500.0 * 2.0.pow(((p.rootMidi - 57) / 24.0).coerceIn(-0.4, 0.5))).coerceIn(16000.0, 28000.0)
        val s950Step = s950ClockRate * invRenderRate
        var s950Phase = 0.0
        var s950Held = 0.0

        // 6-stage resonant-feedback Small Stone analog phaser
        val phaserX = DoubleArray(6)
        val phaserY = DoubleArray(6)
        var phaserFbState = 0.0
        var phaserLfoPhase = rng.nextUnitDouble()
        val phaserLfoInc = 1.45 * invRenderRate
        var phaserA = allpassCoeffForHz(900.0, renderRate)
        val phaserFbGain = p.phaserFeedback.toDouble()

        // 3-phase Hermite BBD Chorus
        val useChorus = effChorus > 0.01
        val chorusSize = nextPow2((0.024 * renderRate).roundToInt() + 16)
        val chorusBuf = if (useChorus) DoubleArray(chorusSize) else DoubleArray(0)
        val chorusMask = chorusSize - 1
        var chorusWrite = 0
        var chorusPhase = rng.nextUnitDouble()
        val chorusInc = 0.62 * invRenderRate
        var bbdLp = 0.0
        val bbdLpAlpha = (1.0 - exp(-TWO_PI * 6600.0 * invRenderRate)).coerceIn(0.04, 0.92)
        val maxBbdDelay = (chorusSize - 6).toDouble()

        // Club/warehouse 6-tap early reflections + dual Hadamard-diffused room tail
        val useRoom = effRoom > 1e-4
        val roomSize = nextPow2((0.036 * renderRate).roundToInt() + 16)
        val roomBuf = if (useRoom) DoubleArray(roomSize) else DoubleArray(0)
        val roomMask = roomSize - 1
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = (1.0 - exp(-TWO_PI * 3800.0 * invRenderRate)).coerceIn(0.02, 0.85)
        val roomTaps = intArrayOf(
            (0.0053 * renderRate).roundToInt().coerceAtLeast(1),
            (0.0097 * renderRate).roundToInt().coerceAtLeast(2),
            (0.0149 * renderRate).roundToInt().coerceAtLeast(3),
            (0.0203 * renderRate).roundToInt().coerceAtLeast(4),
            (0.0261 * renderRate).roundToInt().coerceAtLeast(5),
            (0.0317 * renderRate).roundToInt().coerceAtLeast(6)
        )
        val roomGains = doubleArrayOf(0.30, -0.25, 0.21, -0.17, 0.14, -0.11)
        val tailDelayA = (0.0331 * renderRate).roundToInt().coerceAtLeast(16)
        val tailDelayB = (0.0443 * renderRate).roundToInt().coerceAtLeast(20)
        val tailSizeA = nextPow2(tailDelayA + 8)
        val tailSizeB = nextPow2(tailDelayB + 8)
        val tailBufA = if (useRoom) DoubleArray(tailSizeA) else DoubleArray(0)
        val tailBufB = if (useRoom) DoubleArray(tailSizeB) else DoubleArray(0)
        val tailMaskA = tailSizeA - 1
        val tailMaskB = tailSizeB - 1
        var tailWriteA = 0
        var tailWriteB = 0
        var tailLpA = 0.0
        var tailLpB = 0.0
        val tailDampAlpha = (1.0 - exp(-TWO_PI * 2650.0 * invRenderRate)).coerceIn(0.015, 0.75)
        val tailFeedback = if (style == ClubStabStyle.DEEP_RHODES_ORGAN) 0.30 else 0.22

        // Dual-tap syncopated tape-modulated club slapback / dub echo (0.667x pre-slap + 1.0x main)
        val useSlap = p.slapEchoMix > 0.005f
        val slapNominal = (slapSec * renderRate).roundToInt().coerceAtLeast(64)
        val slapSize = nextPow2(slapNominal + (0.008 * renderRate).roundToInt() + 16)
        val slapBuf = if (useSlap) DoubleArray(slapSize) else DoubleArray(0)
        val slapMask = slapSize - 1
        var slapWrite = 0
        val slapHp = BiquadFilter(230.0, renderRate, highPass = true, q = 0.707)
        val slapLpAlpha = 1.0 - exp(-TWO_PI * 3500.0 * invRenderRate)
        var slapLpState = 0.0
        var slapModPhase = rng.nextUnitDouble()
        val slapModInc = 1.25 * invRenderRate

        // Alesis 3630-style club bus compressor
        var compEnv = 0.0
        val compAtkAlpha = 1.0 - exp(-1.0 / (0.0035 * renderRate))
        val compRelAlpha = 1.0 - exp(-1.0 / (0.068 * renderRate))

        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val percStep = exp(-1.0 / (renderRate * (if (style == ClubStabStyle.M1_HOUSE_PIANO) 0.040 else 0.022)))
        val perc2Step = exp(-1.0 / (renderRate * 0.016))
        val hammerStep = exp(-1.0 / (renderRate * (if (style == ClubStabStyle.M1_HOUSE_PIANO) 0.010 else 0.005)))
        val raveSnapStep = exp(-1.0 / (renderRate * 0.016))
        var raveSnapEnv = if (style == ClubStabStyle.JUNO_RAVE_STAB && hasDetune) 1.0 else 0.0
        var pwmPhase = rng.nextUnitDouble()
        val pwmInc = (if (style == ClubStabStyle.DEEP_RHODES_ORGAN) 4.4 else 2.4) * invRenderRate
        val organPercIsThird = (p.seed and 1) == 0

        val out = ShortArray(totalSamples)
        val fadeSamples = minOf(200, totalSamples / 6).coerceAtLeast(32)
        val invFadeSamples = 1.0 / fadeSamples
        val organMixD = p.organMix.toDouble()
        val sawMixD = 1.0 - organMixD
        val hammerAmt = p.pianoHammer.toDouble() * (0.28 + 0.72 * velLin * velLin)
        val useHammer = p.pianoHammer > 0.001f
        var maxVoiceStartSample = 0
        init {
            for (v in 0 until voiceCount) {
                if (voiceStartSample[v] > maxVoiceStartSample) maxVoiceStartSample = voiceStartSample[v]
            }
        }
        val minVoicesDoneSample = maxVoiceStartSample + atkSamples
        val quietThresholdFrames = if (useSlap) {
            ((slapSec * 1.15 + 0.045) * SR).roundToInt().coerceAtLeast(1920)
        } else {
            1920
        }
        var quietFrames = 0
        var renderedFrames = totalSamples

        var polySum = 0.0
        var hammerSum = 0.0
        var discoStringSum = 0.0
        var discoHornSum = 0.0

        fun execute(): ShortArray {
            for (n in 0 until totalSamples * oversample) {
                if ((n and 1023) == 0) {
                    if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                    checkCancelled()
                }

                val modLfo = SynthAudioCommon.fastSinNorm(pwmPhase)
                pwmPhase = (pwmPhase + pwmInc).let { if (it >= 1.0) it - 1.0 else it }
                val white = rng.nextSigned()

                val raveSnapMult = if (raveSnapEnv > 1e-4) {
                    val m = FastDspMath.fastPow2Semi(1.6 * raveSnapEnv)
                    raveSnapEnv *= raveSnapStep
                    m
                } else 1.0

                val anyVoiceAlive = stepVoices(n, modLfo, raveSnapMult)
                val dry = stepDryPhaserComp(n, white, modLfo)
                val chorused = stepChorus(dry)
                val roomed = stepRoom(chorused)
                val wet = stepSlap(roomed)

                val frame = n / oversample
                val fadeOut = if (frame >= totalSamples - fadeSamples) {
                    val rem = (totalSamples - 1 - frame).coerceAtLeast(0).toDouble() * invFadeSamples
                    0.5 * (1.0 - cos(PI * rem))
                } else 1.0

                if (postChain.step(n, wet, p.level * velNorm * fadeOut)) {
                    val sampleOut = postChain.outputSample
                    out[frame] = (sampleOut * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (n >= minVoicesDoneSample && !anyVoiceAlive && abs(sampleOut) < 1.5e-4) {
                        if (++quietFrames >= quietThresholdFrames) {
                            renderedFrames = frame + 1
                            break
                        }
                    } else {
                        quietFrames = 0
                    }
                }
            }

            val renderedOut = if (renderedFrames < out.size) out.copyOf(renderedFrames.coerceAtLeast(16)) else out
            val microFade = minOf(32, renderedOut.size / 4)
            for (f in 0 until microFade) {
                val w = 0.5 * (1.0 - cos(PI * f / microFade))
                renderedOut[f] = (renderedOut[f] * w).roundToInt().toShort()
                renderedOut[renderedOut.lastIndex - f] = (renderedOut[renderedOut.lastIndex - f] * w).roundToInt().toShort()
            }
            FloatRenderCapture.applyMicroFade(microFade)
            return SynthAudioCommon.trimRenderedTail(renderedOut)
        }

        private fun stepVoices(n: Int, modLfo: Double, raveSnapMult: Double): Boolean {
            val filtTick = (n and 7) == 0
            polySum = 0.0
            hammerSum = 0.0
            discoStringSum = 0.0
            discoHornSum = 0.0
            var anyVoiceAlive = false

            for (v in 0 until voiceCount) {
                val ls = n - voiceStartSample[v]
                if (ls < 0) continue

                val atk = if (ls < atkSamples) ls * invAtkSamples else 1.0
                val curAmp = voiceAmpEnv[v]
                if (ls >= voiceHoldSamples[v]) voiceAmpEnv[v] = curAmp * voiceDecayStep[v]
                val vEnv = atk * curAmp
                if (vEnv <= 1e-6) continue
                anyVoiceAlive = true

                val curFilt = voiceFiltEnv[v]
                voiceFiltEnv[v] = curFilt * voiceFiltStep[v]
                if (filtTick && abs(curFilt - voiceFiltLast[v]) > 2.5e-4) {
                    val envSpan = when (style) {
                        ClubStabStyle.JUNO_RAVE_STAB, ClubStabStyle.FRENCH_DISCO_CHORD -> 0.24 + 1.10 * curFilt
                        ClubStabStyle.M1_HOUSE_PIANO -> 0.24 + 0.95 * curFilt
                        else -> 0.32 + 0.82 * curFilt
                    }
                    val cut = (p.cutoffHz * voiceFiltTol[v] * velBright * envSpan).coerceIn(220.0, 14500.0)
                    voiceSvf1[v].setCutoff(cut)
                    if (useFourPole) voiceSvf2[v].setCutoff((cut * 1.06).coerceIn(260.0, 14500.0))
                    voiceFiltLast[v] = curFilt
                }

                val vPerc = voicePercEnv[v]
                val vPerc2 = voicePerc2Env[v]
                val vHam = voiceHammerEnv[v]
                voicePercEnv[v] = vPerc * percStep
                voicePerc2Env[v] = vPerc2 * perc2Step
                voiceHammerEnv[v] = vHam * hammerStep
                val harmAtten = voiceHarmAtten[v]

                val dtA = (voiceDtA[v] * raveSnapMult).coerceAtMost(0.42)
                val dtB = (voiceDtB[v] * raveSnapMult).coerceAtMost(0.42)
                val dtC = (voiceDtC[v] * raveSnapMult).coerceAtMost(0.42)

                var phA = voicePhA[v] + dtA
                if (phA >= 1.0) phA -= floor(phA)
                voicePhA[v] = phA
                var phB = voicePhB[v] + dtB
                if (phB >= 1.0) phB -= floor(phB)
                voicePhB[v] = phB
                var phC = voicePhC[v] + dtC
                if (phC >= 1.0) phC -= floor(phC)
                voicePhC[v] = phC
                var subPh = voiceSubPh[v] + dtA * 0.5
                if (subPh >= 1.0) subPh -= floor(subPh)
                voiceSubPh[v] = subPh

                val voiceSrc = when (style) {
                    ClubStabStyle.M1_ORGAN_2 -> {
                        // Korg M1 Organ 2: 16' + 8' + 4' + percussive 2-2/3' or 4' + 2'
                        val p2 = (phA * 2.0).let { if (it >= 1.0) it - 1.0 else it }
                        val p3 = (phA * 3.0 + 0.08).let { it - it.toInt() }
                        val p4 = (phB * 4.0).let { it - it.toInt() }
                        val percBoost2 = if (!organPercIsThird) 0.34 * vPerc else 0.16 * vPerc
                        val percBoost3 = if (organPercIsThird) 0.38 * vPerc else 0.18 * vPerc
                        val org = SynthAudioCommon.fastSinNorm(subPh) * 0.58 +
                            SynthAudioCommon.fastSinNorm(phA) * 0.46 +
                            SynthAudioCommon.fastSinNorm(p2) * (0.24 + percBoost2) +
                            SynthAudioCommon.fastSinNorm(p3) * (0.14 + percBoost3) * harmAtten +
                            SynthAudioCommon.fastSinNorm(p4) * 0.12 * harmAtten
                        val sawBlend = if (sawMixD > 0.01) bandlimitedSaw(phB, dtB) * 0.55 else 0.0
                        if (useHammer && vHam > 1e-4) hammerSum += vHam * voiceGain[v] * 0.65
                        org * organMixD + sawBlend * sawMixD
                    }

                    ClubStabStyle.M1_HOUSE_PIANO -> {
                        // Triple-string unison Korg M1 Piano 16': stretched steel-string partials 1x..6.095x + bright FM strike
                        val f1 = (SynthAudioCommon.fastSinNorm(phA) + SynthAudioCommon.fastSinNorm(phB) + SynthAudioCommon.fastSinNorm(phC)) * 0.19
                        val p2 = (phA * 2.003).let { it - floor(it) }
                        val p3 = (phB * 3.012).let { it - floor(it) }
                        val p4 = (phC * 4.028).let { it - floor(it) }
                        val p5 = (phA * 5.055).let { it - floor(it) }
                        val p6 = (phB * 6.095).let { it - floor(it) }
                        val velHi = 0.25 + 0.75 * velLin * velLin
                        val f2 = SynthAudioCommon.fastSinNorm(p2) * (0.28 + 0.16 * vPerc) * harmAtten
                        val f3 = SynthAudioCommon.fastSinNorm(p3) * (0.12 + 0.28 * vPerc * velHi) * harmAtten
                        val f4 = SynthAudioCommon.fastSinNorm(p4) * (0.04 + 0.30 * vPerc * velHi) * harmAtten
                        val f56 = if (dtA * 6.1 < 0.42) {
                            (SynthAudioCommon.fastSinNorm(p5) * 0.22 + SynthAudioCommon.fastSinNorm(p6) * 0.16) * vPerc2 * velHi * harmAtten
                        } else 0.0
                        val fmMod = SynthAudioCommon.fastSinNorm(p3) * (1.05 * vPerc * velHi * (0.35 + 0.65 * hammerAmt) * harmAtten)
                        val fmStrike = SynthAudioCommon.fastSinNorm(phC + fmMod * INV_TWO_PI) * 0.44 * (0.25 + 0.75 * vPerc) * velHi
                        val subGlue = SynthAudioCommon.fastSinNorm(subPh) * (0.16 * organMixD)
                        if (useHammer && vHam > 1e-4) hammerSum += vHam * voiceGain[v] * 1.18
                        f1 + f2 + f3 + f4 + f56 + fmStrike + subGlue
                    }

                    ClubStabStyle.JUNO_RAVE_STAB -> {
                        val s1 = bandlimitedSaw(phA, dtA) * 0.42
                        val s2 = bandlimitedSaw(phB, dtB) * 0.40
                        val s3 = bandlimitedSaw(phC, dtC) * 0.30
                        val pw = (0.30 + 0.16 * modLfo).coerceIn(0.12, 0.85)
                        val pwm = bandlimitedPulse(phA, dtA, pw) * 0.28
                        val subSq = bandlimitedPulse(subPh, dtA * 0.5, 0.5) * (0.26 + 0.22 * organMixD)
                        if (useHammer && vHam > 1e-4) hammerSum += vHam * voiceGain[v] * 0.55
                        s1 + s2 + s3 + pwm + subSq
                    }

                    ClubStabStyle.DEEP_RHODES_ORGAN -> {
                        val fund = SynthAudioCommon.fastSinNorm(phA)
                        val p2 = (phA * 2.0).let { if (it >= 1.0) it - 1.0 else it }
                        val h2 = SynthAudioCommon.fastSinNorm(p2) * 0.22 * harmAtten
                        val barkAmt = (0.18 + 0.48 * velLin * velLin) * (0.35 + 0.65 * vPerc)
                        val rhodesBody = tanh((fund + h2 + barkAmt * 0.24 * fund * fund) * (1.08 + barkAmt * 0.35))
                        // Dual clamped-rod steel tines (6.272x primary bell + 13.92x glassy attack ping)
                        val incT1 = dtA * 6.272
                        val tine1 = if (incT1 < 0.42) {
                            var pt = voiceTine1Ph[v] + incT1
                            if (pt >= 1.0) pt -= floor(pt)
                            voiceTine1Ph[v] = pt
                            SynthAudioCommon.fastSinNorm(pt) * (0.18 + 0.28 * hammerAmt) * vPerc * harmAtten
                        } else 0.0
                        val incT2 = dtA * 13.92
                        val tine2 = if (incT2 < 0.42) {
                            var pt2 = voiceTine2Ph[v] + incT2
                            if (pt2 >= 1.0) pt2 -= floor(pt2)
                            voiceTine2Ph[v] = pt2
                            SynthAudioCommon.fastSinNorm(pt2) * 0.18 * velLin * vPerc2 * harmAtten
                        } else 0.0
                        val deepOrg = SynthAudioCommon.fastSinNorm(subPh) * 0.44 +
                            SynthAudioCommon.fastSinNorm(phB) * 0.34
                        if (useHammer && vHam > 1e-4) hammerSum += vHam * voiceGain[v] * 0.45
                        (rhodesBody + tine1 + tine2) * (1.0 - organMixD * 0.42) + deepOrg * (0.35 + organMixD * 0.45)
                    }

                    ClubStabStyle.FRENCH_DISCO_CHORD -> {
                        // Sampled 70s disco strings + Burgers-Fubini disco horn + clav chord
                        val s1 = bandlimitedSaw(phA, dtA) * 0.44
                        val s2 = bandlimitedSaw(phB, dtB) * 0.42
                        val clavPw = bandlimitedPulse(phC, dtC, 0.22) * (0.28 + 0.24 * vPerc) * harmAtten
                        val discoSub = SynthAudioCommon.fastSinNorm(subPh) * 0.30
                        val sigma = (0.58 * velLin * harmAtten) * INV_TWO_PI
                        val h0 = SynthAudioCommon.fastSinNorm(phA)
                        val hornWave = SynthAudioCommon.fastSinNorm(phA + sigma * h0)
                        discoStringSum += (s1 + s2) * voiceGain[v] * vEnv
                        discoHornSum += hornWave * voiceGain[v] * vEnv
                        if (useHammer && vHam > 1e-4) hammerSum += vHam * voiceGain[v] * 0.65
                        s1 * 0.42 + s2 * 0.42 + clavPw + discoSub + hornWave * 0.24
                    }

                    ClubStabStyle.AUTO -> {
                        val org = SynthAudioCommon.fastSinNorm(subPh) * 0.56 + SynthAudioCommon.fastSinNorm(phA) * 0.48
                        val saw = bandlimitedSaw(phA, dtA) * 0.55 + bandlimitedSaw(phB, dtB) * 0.45
                        org * organMixD + saw * sawMixD
                    }
                }

                var vf = voiceSvf1[v].process(voiceSrc * voiceGain[v] * vEnv)
                if (useFourPole) vf = voiceSvf2[v].process(FastDspMath.fastTanh(vf * 1.08) / 1.08)
                polySum += vf
            }
            return anyVoiceAlive
        }

        private fun stepDryPhaserComp(n: Int, white: Double, modLfo: Double): Double {
            // Dual-band hammer strike (steel bite + woody cabinet thump on piano)
            val hammerKnock = if (useHammer && hammerSum > 1e-4) {
                val hAmt = hammerSum * voiceNorm * hammerAmt
                val bite = hammerKnockBp.processBandPass(white) * hAmt * 0.46
                val thump = if (style == ClubStabStyle.M1_HOUSE_PIANO) hammerThumpLp.process(white * hAmt) * 0.28 else 0.0
                bite + thump
            } else 0.0

            var dry = when (style) {
                ClubStabStyle.M1_HOUSE_PIANO -> {
                    val pBase = polySum * voiceNorm + hammerKnock
                    pBase + pianoBodyLow.processBandPass(pBase) * 0.22 +
                        pianoBodyMid.processBandPass(pBase) * 0.20 +
                        pianoDuplexSheen.processBandPass(pBase) * 0.14 * velNorm
                }
                ClubStabStyle.M1_ORGAN_2 -> {
                    val oBase = polySum * voiceNorm + hammerKnock
                    val cab = oBase + organCabinet.processBandPass(oBase) * 0.16
                    if (useLeslie) {
                        val lowDrum = leslieXoverLp.process(cab)
                        val hiHorn = leslieXoverHp.process(cab)
                        leslieBuf[leslieWrite] = hiHorn
                        val hSin = SynthAudioCommon.fastSinNorm(leslieHornPhase)
                        val dSin = SynthAudioCommon.fastSinNorm(leslieDrumPhase)
                        val hDelay = ((2.1 + 0.48 * hSin * effChorus) * 0.001 * renderRate).coerceIn(4.0, (leslieSize - 6).toDouble())
                        val hDoppler = hermiteRead(leslieBuf, leslieMask, leslieWrite - hDelay)
                        leslieWrite = (leslieWrite + 1) and leslieMask
                        leslieHornPhase = (leslieHornPhase + leslieHornInc).let { if (it >= 1.0) it - 1.0 else it }
                        leslieDrumPhase = (leslieDrumPhase + leslieDrumInc).let { if (it >= 1.0) it - 1.0 else it }
                        hDoppler * (1.0 - 0.15 * effChorus * (0.5 + 0.5 * hSin)) +
                            lowDrum * (1.0 - 0.09 * effChorus * (0.5 + 0.5 * dSin))
                    } else cab
                }
                ClubStabStyle.JUNO_RAVE_STAB -> {
                    val rBase = polySum * voiceNorm + hammerKnock
                    rBase + s950Formant.processBandPass(rBase) * 0.22
                }
                ClubStabStyle.DEEP_RHODES_ORGAN -> {
                    val dBase = polySum * voiceNorm + hammerKnock
                    val glued = tanh(dBase * 1.10) / 1.06
                    if (effChorus > 0.08) {
                        val trem = (0.06 + 0.10 * effChorus).coerceAtMost(0.16)
                        glued * (1.0 - trem * (0.5 + 0.5 * modLfo))
                    } else glued
                }
                ClubStabStyle.FRENCH_DISCO_CHORD -> {
                    val fBase = polySum * voiceNorm + hammerKnock
                    val dStr = discoStringSum * voiceNorm
                    val dHrn = discoHornSum * voiceNorm
                    fBase * 0.78 +
                        discoStringF1.processBandPass(dStr) * 0.28 +
                        discoStringF2.processBandPass(dStr) * 0.24 +
                        discoHornFormant.processBandPass(dHrn) * 0.26
                }
                else -> polySum * voiceNorm + hammerKnock
            }

            // Optional Akai S950 variable-clock 12-bit upper-band imaging crunch (preserves clean sub < 180 Hz)
            if (useS950Clock) {
                val cleanLow = s950SubSplitLp.process(dry)
                val upper = dry - cleanLow
                s950Phase += s950Step
                if (s950Phase >= 1.0) {
                    s950Phase -= 1.0
                    s950Held = upper
                }
                val s950Upper = s950ReconstructLp.process(s950Held)
                dry = cleanLow + upper * 0.58 + s950Upper * 0.42
            }

            dry = clubSubHpf.process(dry) * 0.92

            // 6-stage resonant-feedback Small Stone analog phaser
            if (p.isFrenchPhased && dry != 0.0) {
                if ((n and 7) == 0) {
                    val sweepNorm = 0.5 + 0.5 * SynthAudioCommon.fastSinNorm(phaserLfoPhase)
                    val notchHz = 260.0 * FastDspMath.fastPow2Semi(3.55 * 12.0 * sweepNorm)
                    phaserA = allpassCoeffForHz(notchHz, renderRate)
                }
                phaserLfoPhase = (phaserLfoPhase + phaserLfoInc).let { if (it >= 1.0) it - 1.0 else it }
                var xPh = tanh((dry + phaserFbState * phaserFbGain) * 0.92) / 0.92
                val a = phaserA
                for (st in 0 until 6) {
                    val yPh = a * (xPh - phaserY[st]) + phaserX[st]
                    phaserX[st] = xPh
                    phaserY[st] = yPh
                    xPh = yPh
                }
                phaserFbState = xPh
                dry = dry * 0.56 + xPh * 0.52
            }

            // Alesis 3630-style club bus pump compression
            if (effPump > 0.02) {
                val absD = abs(dry)
                compEnv += (if (absD > compEnv) compAtkAlpha else compRelAlpha) * (absD - compEnv)
                val thresh = 0.26 - 0.12 * effPump
                val ratio = 1.0 - 0.58 * effPump
                val gComp = if (compEnv > thresh) (thresh + (compEnv - thresh) * ratio) / compEnv else 1.0
                dry *= gComp * (1.0 + 0.32 * effPump)
            }
            return dry
        }

        private fun stepChorus(dry: Double): Double {
            if (!useChorus) return dry
            chorusBuf[chorusWrite] = dry
            val d0 = ((7.2 + 2.4 * SynthAudioCommon.fastSinNorm(chorusPhase)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t0 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d0)
            val ph1 = (chorusPhase + 0.333333).let { if (it >= 1.0) it - 1.0 else it }
            val d1 = ((9.6 + 2.4 * SynthAudioCommon.fastSinNorm(ph1)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t1 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d1)
            val ph2 = (chorusPhase + 0.666667).let { if (it >= 1.0) it - 1.0 else it }
            val d2 = ((12.0 + 2.4 * SynthAudioCommon.fastSinNorm(ph2)) * 0.001 * renderRate).coerceIn(4.0, maxBbdDelay)
            val t2 = hermiteRead(chorusBuf, chorusMask, chorusWrite - d2)
            chorusWrite = (chorusWrite + 1) and chorusMask
            chorusPhase = (chorusPhase + chorusInc).let { if (it >= 1.0) it - 1.0 else it }
            bbdLp += bbdLpAlpha * ((t0 + t1 + t2) * (1.0 / 3.0) - bbdLp)
            return dry * (1.0 - effChorus * 0.26) + bbdLp * (effChorus * 0.68)
        }

        private fun stepRoom(chorused: Double): Double {
            if (!useRoom) return chorused
            roomBuf[roomWrite] = chorused
            var er = 0.0
            for (tIdx in roomTaps.indices) {
                er += roomBuf[(roomWrite - roomTaps[tIdx]) and roomMask] * roomGains[tIdx]
            }
            roomWrite = (roomWrite + 1) and roomMask
            roomLp += roomLpAlpha * (er - roomLp)

            val rdA = tailBufA[(tailWriteA - tailDelayA) and tailMaskA]
            val rdB = tailBufB[(tailWriteB - tailDelayB) and tailMaskB]
            tailLpA += tailDampAlpha * (rdA - tailLpA)
            tailLpB += tailDampAlpha * (rdB - tailLpB)
            val fbA = (tailLpA + tailLpB) * (0.7071 * tailFeedback)
            val fbB = (tailLpA - tailLpB) * (0.7071 * tailFeedback)
            tailBufA[tailWriteA] = roomLp * 0.52 + fbA
            tailBufB[tailWriteB] = roomLp * 0.48 + fbB
            tailWriteA = (tailWriteA + 1) and tailMaskA
            tailWriteB = (tailWriteB + 1) and tailMaskB

            val roomWet = roomLp * 0.66 + (tailLpA - tailLpB) * 0.36
            return chorused * (1.0 - effRoom * 0.22) + roomWet * effRoom
        }

        private fun stepSlap(roomed: Double): Double {
            if (!useSlap) return roomed
            val slapSend = slapHp.process(roomed)
            val modShift = SynthAudioCommon.fastSinNorm(slapModPhase) * (0.0009 * renderRate)
            slapModPhase = (slapModPhase + slapModInc).let { if (it >= 1.0) it - 1.0 else it }
            val mainDelay = (slapNominal + modShift).coerceIn(16.0, (slapSize - 6).toDouble())
            val preDelay = (mainDelay * 0.667).coerceAtLeast(10.0)
            val rawSlap = hermiteRead(slapBuf, slapMask, slapWrite - mainDelay) * 0.72 +
                hermiteRead(slapBuf, slapMask, slapWrite - preDelay) * 0.32
            slapLpState += slapLpAlpha * (rawSlap - slapLpState)
            slapBuf[slapWrite] = FastDspMath.fastTanh((slapSend * 0.78 + slapLpState * 0.30) * 0.92) / 0.92
            slapWrite = (slapWrite + 1) and slapMask
            return roomed + slapLpState * p.slapEchoMix
        }
    }
}
