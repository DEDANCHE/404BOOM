package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [BRS] Physical Brass & Horn Section Engine.
 */
enum class BrassHornGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Brass Style (Wildcard)", "Any BRS", "Picks a fresh 16-pad brass & horn stab bank each roll"),
    TRAP_TUBA("Trap Tuba & Sub Blasts", "Trap Tuba", "Massive sub-octave tuba blasts, brassy swells & section hits"),
    FUNK_SECTION("Funk & Soul Horn Section", "Funk Horn", "Tight James Brown-style brass stabs, falls & punchy sax/trumpet"),
    MIAMI_BASS_HORN("Miami Bass & Rave Brass", "Miami Brs", "Wide detuned 80s/90s synth-brass blasts & fifth horn stacks"),
    JAZZ_MUTED("Jazz Muted Trumpet & Cups", "Jazz Mute", "Smoky Harmon-muted jazz stabs, cup-mute chops & warm chords"),
    ORCH_STAB("Orchestral & Cinema Brass", "Orch Brs", "Epic brassy chord blasts, French horn fifths & trombone slams"),
    AFROBEAT_HORNS("Fela Afrobeat Horn Section", "Afro Horn", "Unison baritone/tenor sax & trumpet call-and-response stabs"),
    REGGAE_STEPPERS_HORN("Roots Reggae & Dub Horns", "Dub Horns", "Warm trombone/trumpet skank stabs & mournful minor horn swells"),
    DRILL_DARK_BRASS("UK/NY Drill Dark Brass", "Drill Brs", "Menacing minor-second brass swells, sub-tuba slides & gritty stabs")
}

/**
 * Acoustic horn archetypes with measured bell cutoff frequencies, bore reflection Q,
 * flare dispersion, 3-band body/bell/sheen formants, mouthpiece cup resonance,
 * tonguing chiff bands, and Burgers shockwave scaling.
 */
enum class BrassInstrument(val label: String, val shortTag: String) {
    TRUMPET("Trumpet", "Trpt"),
    TROMBONE("Trombone", "Tbn"),
    FRENCH_HORN("French Horn", "FHrn"),
    TUBA("Tuba", "Tuba"),
    BARI_SAX_HORN("Bari Sax/Horn", "Bari"),
    SYNTH_BRASS_80S("80s Synth Brass", "SynBrs")
}

/**
 * Authentic brass breath & embouchure articulations.
 */
enum class BrassArticulation(val label: String, val shortTag: String) {
    STAB("Stab", ""),
    FALL("Fall", "Fall"),
    SWELL_FP("Swell fp<f", "Swl"),
    STACCATO_POP("Staccato", "Pop"),
    RIP_UP("Rip Up", "Rip"),
    SHAKE_GROWL("Growl/Shake", "Grl")
}

/**
 * Physical brass mute acoustic networks.
 */
enum class BrassMuteType(val label: String, val shortTag: String) {
    OPEN("Open Bell", ""),
    HARMON_STEM_OUT("Harmon Stem-Out", "Hrmn"),
    CUP_MUTE("Cup Mute", "Cup"),
    STOPPED_CUIVRE("Stopped Cuivre", "Stp")
}

data class BrassHornPatch(
    val rootMidi: Int = 48,
    val isChordStab: Boolean = false,
    val chordQuality: ChordQuality = ChordQuality.POWER_OCT,
    val lipBuzz: Float = 0.62f,
    val flareCutoffHz: Float = 3600f,
    val scoopSemis: Float = -1.8f,
    val scoopMs: Float = 28f,
    val sectionDetuneCents: Float = 14f,
    val decayMs: Float = 360f,
    val attackMs: Float = 14f,
    val resonanceQ: Float = 1.65f,
    val drive: Float = 0.26f,
    val driveCharacter: DriveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val isMuted: Boolean = false,
    val level: Float = 0.86f,
    val seed: Int = 1,
    val instrument: BrassInstrument = BrassInstrument.TRUMPET,
    val articulation: BrassArticulation = BrassArticulation.STAB,
    val muteType: BrassMuteType = BrassMuteType.OPEN,
    val brassiness: Float = 0.65f,
    val roomMix: Float = 0.18f,
    val fallSemis: Float = 0f,
    val growlDepth: Float = 0f
) {
    fun effectiveMute(): BrassMuteType = when {
        muteType != BrassMuteType.OPEN -> muteType
        isMuted -> BrassMuteType.HARMON_STEM_OUT
        else -> BrassMuteType.OPEN
    }

    fun validated(): BrassHornPatch {
        val resolvedMute = effectiveMute()
        return copy(
            rootMidi = rootMidi.coerceIn(24, 84),
            lipBuzz = (if (lipBuzz.isFinite()) lipBuzz else 0.62f).coerceIn(0.1f, 1f),
            flareCutoffHz = (if (flareCutoffHz.isFinite()) flareCutoffHz else 3600f).coerceIn(500f, 14000f),
            scoopSemis = (if (scoopSemis.isFinite()) scoopSemis else -1.8f).coerceIn(-7f, 4f),
            scoopMs = (if (scoopMs.isFinite()) scoopMs else 28f).coerceIn(4f, 120f),
            sectionDetuneCents = (if (sectionDetuneCents.isFinite()) sectionDetuneCents else 14f).coerceIn(0f, 45f),
            decayMs = (if (decayMs.isFinite()) decayMs else 360f).coerceIn(70f, 1500f),
            attackMs = (if (attackMs.isFinite()) attackMs else 14f).coerceIn(2f, 90f),
            resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.65f).coerceIn(0.6f, 5.5f),
            drive = (if (drive.isFinite()) drive else 0.26f).coerceIn(0f, 1f),
            isMuted = resolvedMute != BrassMuteType.OPEN,
            level = (if (level.isFinite()) level else 0.86f).coerceIn(0f, 1f),
            muteType = resolvedMute,
            brassiness = (if (brassiness.isFinite()) brassiness else 0.65f).coerceIn(0f, 1f),
            roomMix = (if (roomMix.isFinite()) roomMix else 0.18f).coerceIn(0f, 0.55f),
            fallSemis = (if (fallSemis.isFinite()) fallSemis else 0f).coerceIn(-12f, 0f),
            growlDepth = (if (growlDepth.isFinite()) growlDepth else 0f).coerceIn(0f, 1f)
        )
    }
}

/**
 * Pure Kotlin [BRS] Physical-Acoustic Brass & Horn Section Synthesizer.
 *
 * Built from zero around brass instrument acoustics:
 * 1. Asymmetric soft-rectified lip-reed valve coupled to a cubic-Hermite fractional bore waveguide
 *    with phase-compensated bell LP reflection and exponential-flare allpass dispersion.
 * 2. Nonlinear Burgers-Fubini acoustic shockwave steepening with Grey & Moorer harmonic-bloom lag
 *    (fundamental locks first, upper cuivré partials bloom 14-32 ms later and relax faster on release).
 * 3. Mouthpiece-cup Helmholtz attack ping + 3-formant bell/body/sheen radiation + close-mic warmth.
 * 4. Register-split horn section orchestration on chords (low Tuba/Bari anchor, mid Trombone/Horn body,
 *    bright Lead Trumpet top) with staggered human tongue onsets, lip-lock micro-transients, and delayed vibrato.
 * 5. Authentic articulations (Stab, partial-rippled Fall & Rip Up, fp<f Swell, Staccato Pop, Flutter Growl/Shake)
 *    and physical mute resonators (Harmon Stem-Out, Cup Mute, Stopped Cuivré).
 * 6. Studio booth / scoring-stage 6-tap early reflections + dual cross-coupled diffused hall tail.
 */
object BrassHornSynth {
    private const val SR = DrumSynth.SAMPLE_RATE
    private const val INV_TWO_PI = 1.0 / (2.0 * PI)

    private data class InstrumentSpec(
        val bellCutoffHz: Double,
        val boreFeedback: Double,
        val flareDispersionA: Double,
        val f1Hz: Double,
        val f1Q: Double,
        val f1Gain: Double,
        val f2Hz: Double,
        val f2Q: Double,
        val f2Gain: Double,
        val f3Hz: Double,
        val f3Q: Double,
        val f3Gain: Double,
        val mouthpieceHz: Double,
        val mouthpiecePingGain: Double,
        val lowWarmthHz: Double,
        val lowWarmthGain: Double,
        val chiffHz: Double,
        val chiffQ: Double,
        val chiffGain: Double,
        val breathGain: Double,
        val shockScale: Double,
        val bloomLagSec: Double,
        val bellRadGain: Double,
        val bellLowLeak: Double,
        val vibRateHz: Double,
        val vibDepth: Double,
        val boreCoupling: Double,
        val valveRippleAmt: Double
    )

    private fun specFor(instrument: BrassInstrument): InstrumentSpec = when (instrument) {
        BrassInstrument.TRUMPET -> InstrumentSpec(
            bellCutoffHz = 1480.0, boreFeedback = 0.56, flareDispersionA = 0.16,
            f1Hz = 1140.0, f1Q = 2.0, f1Gain = 0.34,
            f2Hz = 2680.0, f2Q = 2.3, f2Gain = 0.28,
            f3Hz = 4550.0, f3Q = 2.4, f3Gain = 0.18,
            mouthpieceHz = 2620.0, mouthpiecePingGain = 0.24,
            lowWarmthHz = 260.0, lowWarmthGain = 0.08,
            chiffHz = 3150.0, chiffQ = 1.5, chiffGain = 0.22,
            breathGain = 0.042, shockScale = 1.08, bloomLagSec = 0.017,
            bellRadGain = 1.12, bellLowLeak = 0.34,
            vibRateHz = 5.4, vibDepth = 0.0020, boreCoupling = 0.30,
            valveRippleAmt = 0.24
        )
        BrassInstrument.TROMBONE -> InstrumentSpec(
            bellCutoffHz = 760.0, boreFeedback = 0.64, flareDispersionA = 0.22,
            f1Hz = 560.0, f1Q = 1.85, f1Gain = 0.38,
            f2Hz = 1460.0, f2Q = 2.2, f2Gain = 0.30,
            f3Hz = 2850.0, f3Q = 2.2, f3Gain = 0.17,
            mouthpieceHz = 1640.0, mouthpiecePingGain = 0.20,
            lowWarmthHz = 190.0, lowWarmthGain = 0.16,
            chiffHz = 1950.0, chiffQ = 1.4, chiffGain = 0.19,
            breathGain = 0.038, shockScale = 1.20, bloomLagSec = 0.023,
            bellRadGain = 1.04, bellLowLeak = 0.44,
            vibRateHz = 4.8, vibDepth = 0.0017, boreCoupling = 0.34,
            valveRippleAmt = 0.05 // Smooth trombone slide glissando
        )
        BrassInstrument.FRENCH_HORN -> InstrumentSpec(
            bellCutoffHz = 520.0, boreFeedback = 0.69, flareDispersionA = 0.32,
            f1Hz = 370.0, f1Q = 1.7, f1Gain = 0.42,
            f2Hz = 960.0, f2Q = 1.9, f2Gain = 0.26,
            f3Hz = 1920.0, f3Q = 2.0, f3Gain = 0.14,
            mouthpieceHz = 1150.0, mouthpiecePingGain = 0.06,
            lowWarmthHz = 175.0, lowWarmthGain = 0.20,
            chiffHz = 820.0, chiffQ = 1.2, chiffGain = 0.05,
            breathGain = 0.022, shockScale = 0.96, bloomLagSec = 0.044,
            bellRadGain = 0.88, bellLowLeak = 0.54,
            vibRateHz = 4.4, vibDepth = 0.0014, boreCoupling = 0.36,
            valveRippleAmt = 0.28 // Horn partial rip
        )
        BrassInstrument.TUBA -> InstrumentSpec(
            bellCutoffHz = 270.0, boreFeedback = 0.67, flareDispersionA = 0.35,
            f1Hz = 195.0, f1Q = 1.6, f1Gain = 0.46,
            f2Hz = 540.0, f2Q = 2.0, f2Gain = 0.32,
            f3Hz = 1120.0, f3Q = 2.1, f3Gain = 0.14,
            mouthpieceHz = 780.0, mouthpiecePingGain = 0.18,
            lowWarmthHz = 115.0, lowWarmthGain = 0.28,
            chiffHz = 920.0, chiffQ = 1.3, chiffGain = 0.18,
            breathGain = 0.036, shockScale = 0.94, bloomLagSec = 0.028,
            bellRadGain = 0.78, bellLowLeak = 0.68,
            vibRateHz = 3.8, vibDepth = 0.0010, boreCoupling = 0.34,
            valveRippleAmt = 0.14
        )
        BrassInstrument.BARI_SAX_HORN -> InstrumentSpec(
            bellCutoffHz = 460.0, boreFeedback = 0.58, flareDispersionA = 0.28,
            f1Hz = 330.0, f1Q = 2.1, f1Gain = 0.44,
            f2Hz = 980.0, f2Q = 2.5, f2Gain = 0.36,
            f3Hz = 2350.0, f3Q = 2.4, f3Gain = 0.20,
            mouthpieceHz = 1320.0, mouthpiecePingGain = 0.22,
            lowWarmthHz = 145.0, lowWarmthGain = 0.22,
            chiffHz = 1750.0, chiffQ = 1.6, chiffGain = 0.24,
            breathGain = 0.064, shockScale = 0.88, bloomLagSec = 0.015,
            bellRadGain = 0.96, bellLowLeak = 0.52,
            vibRateHz = 5.0, vibDepth = 0.0019, boreCoupling = 0.28,
            valveRippleAmt = 0.12
        )
        BrassInstrument.SYNTH_BRASS_80S -> InstrumentSpec(
            bellCutoffHz = 980.0, boreFeedback = 0.42, flareDispersionA = 0.10,
            f1Hz = 620.0, f1Q = 1.4, f1Gain = 0.26,
            f2Hz = 1850.0, f2Q = 1.7, f2Gain = 0.22,
            f3Hz = 3600.0, f3Q = 1.8, f3Gain = 0.14,
            mouthpieceHz = 2100.0, mouthpiecePingGain = 0.06,
            lowWarmthHz = 160.0, lowWarmthGain = 0.14,
            chiffHz = 2400.0, chiffQ = 1.3, chiffGain = 0.08,
            breathGain = 0.015, shockScale = 0.65, bloomLagSec = 0.012,
            bellRadGain = 0.95, bellLowLeak = 0.50,
            vibRateHz = 5.2, vibDepth = 0.0018, boreCoupling = 0.20,
            valveRippleAmt = 0.0
        )
    }

    /**
     * Picks a realistic brass section member for each chord tone based on its MIDI register
     * (e.g., low root -> Tuba/Bari, middle voices -> Trombone/French Horn, top voice -> Trumpet),
     * blended with the patch's primary [BrassInstrument] identity.
     */
    private fun registerOrchestratedSpec(primary: BrassInstrument, noteMidi: Int, isChord: Boolean): InstrumentSpec {
        if (!isChord || primary == BrassInstrument.SYNTH_BRASS_80S) return specFor(primary)
        val regInst = when {
            noteMidi <= 44 -> if (primary == BrassInstrument.BARI_SAX_HORN) BrassInstrument.BARI_SAX_HORN else BrassInstrument.TUBA
            noteMidi <= 58 -> if (primary == BrassInstrument.FRENCH_HORN) BrassInstrument.FRENCH_HORN else BrassInstrument.TROMBONE
            else -> BrassInstrument.TRUMPET
        }
        val a = specFor(primary)
        val b = specFor(regInst)
        if (a === b || primary == regInst) return a
        // 55% register-authentic bore + 45% primary section identity for cohesive orchestral blend
        fun mix(x: Double, y: Double) = x * 0.45 + y * 0.55
        return a.copy(
            bellCutoffHz = mix(a.bellCutoffHz, b.bellCutoffHz),
            boreFeedback = mix(a.boreFeedback, b.boreFeedback),
            flareDispersionA = mix(a.flareDispersionA, b.flareDispersionA),
            shockScale = mix(a.shockScale, b.shockScale),
            bloomLagSec = mix(a.bloomLagSec, b.bloomLagSec),
            bellRadGain = mix(a.bellRadGain, b.bellRadGain),
            bellLowLeak = mix(a.bellLowLeak, b.bellLowLeak),
            vibRateHz = mix(a.vibRateHz, b.vibRateHz),
            vibDepth = mix(a.vibDepth, b.vibDepth),
            boreCoupling = mix(a.boreCoupling, b.boreCoupling)
        )
    }

    fun resolveGenre(genre: BrassHornGenre, random: Random): BrassHornGenre {
        if (genre != BrassHornGenre.ANY) return genre
        val pool = BrassHornGenre.entries.filter { it != BrassHornGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    /**
     * Folds [targetMidi] by octaves into [range] and snaps to the nearest in-scale MIDI note
     * relative to [rootNote] and [scale], preventing out-of-key boundary clamping.
     */
    private fun inScaleRegister(targetMidi: Int, rootNote: Int, scale: MusicalScale, range: IntRange): Int {
        var folded = targetMidi
        while (folded < range.first) folded += 12
        while (folded > range.last) folded -= 12
        val pitchClasses = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        val candidates = range.filter { Math.floorMod(it - rootNote, 12) in pitchClasses }
        if (candidates.isEmpty()) return folded.coerceIn(range)
        return candidates.minBy { abs(it - folded) }
    }

    private fun diatonicBrassChordQuality(
        chordMidi: Int,
        rootNote: Int,
        scale: MusicalScale,
        genre: BrassHornGenre,
        fallbackPool: List<ChordQuality>,
        rng: Random
    ): ChordQuality {
        if (genre in setOf(BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS) && rng.nextFloat() < 0.55f) {
            return ChordQuality.POWER_OCT
        }
        val mask = scale.intervals.map { Math.floorMod(it, 12) }.toSet()
        fun hasInterval(semi: Int) = Math.floorMod(chordMidi + semi - rootNote, 12) in mask
        val hasMin3 = hasInterval(3)
        val hasMaj3 = hasInterval(4)
        val hasMaj7 = hasInterval(11)
        return when {
            hasMin3 -> if (genre in setOf(BrassHornGenre.JAZZ_MUTED, BrassHornGenre.REGGAE_STEPPERS_HORN, BrassHornGenre.FUNK_SECTION) && rng.nextBoolean()) {
                ChordQuality.MIN9
            } else {
                ChordQuality.MIN7
            }
            hasMaj3 -> when {
                genre in setOf(BrassHornGenre.FUNK_SECTION, BrassHornGenre.AFROBEAT_HORNS) -> ChordQuality.DOM9
                hasMaj7 -> ChordQuality.MAJ7
                else -> ChordQuality.SUS4_7
            }
            else -> fallbackPool[rng.nextInt(fallbackPool.size)]
        }
    }

    fun generateRandomBrassKit(
        genre: BrassHornGenre,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val g = resolveGenre(genre, random)
        val baseRoot = rootNote.coerceIn(24, 52)
        val scalePool = scale.generateNotes(baseRoot, 24)
        fun degreeMidi(deg: Int): Int = scalePool[deg.coerceIn(0, scalePool.lastIndex)]

        val qualities = when (g) {
            BrassHornGenre.JAZZ_MUTED, BrassHornGenre.REGGAE_STEPPERS_HORN -> listOf(
                ChordQuality.MIN7, ChordQuality.MIN9, ChordQuality.DOM9, ChordQuality.MAJ7, ChordQuality.SUS4_7
            )
            BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS, BrassHornGenre.ORCH_STAB -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.SUS2, ChordQuality.POWER_OCT
            )
            else -> listOf(
                ChordQuality.POWER_OCT, ChordQuality.MIN7, ChordQuality.DOM9, ChordQuality.MAJ7, ChordQuality.SUS4_7
            )
        }

        // Structured 16-pad scale degree plan prevents duplicate adjacent pitches while keeping organic jitter
        val subDegrees = intArrayOf(0, 4, 2, 6)
        val leadDegrees = intArrayOf(7, 9, 10, 11, 12, 14)
        val chordDegrees = intArrayOf(7, 10, 11, 12, 13, 14)

        data class PadSpec(val name: String, val muteGroup: Int, val patch: BrassHornPatch)
        val specs = (0 until 16).map { idx ->
            checkCancelled()
            val isSubBlast = idx < 4
            val isChord = idx >= 9 || (idx in 6..8 && random.nextFloat() < 0.35f)
            val rawTarget = when {
                isSubBlast -> degreeMidi(subDegrees[idx]) - 12
                idx < 10 -> {
                    val baseDeg = leadDegrees[(idx - 4).coerceIn(0, leadDegrees.lastIndex)]
                    val jitter = if (idx > 4 && random.nextFloat() < 0.35f) 1 else 0
                    degreeMidi(baseDeg + jitter)
                }
                else -> {
                    val baseDeg = chordDegrees[(idx - 10).coerceIn(0, chordDegrees.lastIndex)]
                    val jitter = if (random.nextFloat() < 0.35f) 1 else 0
                    degreeMidi(baseDeg + jitter)
                }
            }
            val midi = when {
                isSubBlast -> inScaleRegister(rawTarget, baseRoot, scale, 24..46)
                idx < 10 -> inScaleRegister(rawTarget, baseRoot, scale, 40..72)
                else -> inScaleRegister(rawTarget, baseRoot, scale, 46..78)
            }
            val quality = if (isChord) {
                diatonicBrassChordQuality(midi, baseRoot, scale, g, qualities, random)
            } else {
                qualities[random.nextInt(qualities.size)]
            }
            val patch = buildPatch(g, idx, midi, isSubBlast, isChord, quality, random).validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val mute = patch.effectiveMute()
            val artTag = patch.articulation.shortTag
            val name = when {
                isChord -> {
                    val prefix = when {
                        mute != BrassMuteType.OPEN -> mute.shortTag
                        patch.instrument == BrassInstrument.SYNTH_BRASS_80S -> "SynBrs"
                        patch.articulation == BrassArticulation.SWELL_FP -> "SwlHrn"
                        else -> "Horn"
                    }
                    "$prefix ${noteLabel}${quality.shortLabel}"
                }
                mute != BrassMuteType.OPEN -> {
                    if (artTag.isNotEmpty()) "${mute.shortTag} $artTag $noteLabel" else "${mute.shortTag} $noteLabel"
                }
                artTag.isNotEmpty() -> "${patch.instrument.shortTag} $artTag $noteLabel"
                else -> "${patch.instrument.shortTag} $noteLabel"
            }
            val muteGroup = when {
                isSubBlast -> ChokeGroups.BASS
                isChord -> ChokeGroups.CHORDS
                else -> 0
            }
            PadSpec(name, muteGroup, patch)
        }
        return AudioRenderWorkers.mapIndexed(specs) { idx, spec ->
            checkCancelled()
            val pcm = if (idx in activePadIndices) renderPad(spec.patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = spec.name, pcm = pcm, muteGroup = spec.muteGroup, brassPatch = spec.patch)
        }
    }

    private fun buildPatch(
        genre: BrassHornGenre,
        padIdx: Int,
        midi: Int,
        isSubBlast: Boolean,
        isChord: Boolean,
        quality: ChordQuality,
        rng: Random
    ): BrassHornPatch {
        val instrument = when (genre) {
            BrassHornGenre.TRAP_TUBA -> when {
                isSubBlast -> BrassInstrument.TUBA
                padIdx in 4..8 -> BrassInstrument.TROMBONE
                padIdx >= 13 -> BrassInstrument.FRENCH_HORN
                else -> BrassInstrument.TROMBONE
            }
            BrassHornGenre.FUNK_SECTION -> when {
                isSubBlast -> BrassInstrument.BARI_SAX_HORN
                padIdx in 4..6 -> BrassInstrument.TRUMPET
                padIdx in 7..8 -> BrassInstrument.TROMBONE
                else -> if (midi >= 60) BrassInstrument.TRUMPET else BrassInstrument.TROMBONE
            }
            BrassHornGenre.MIAMI_BASS_HORN -> BrassInstrument.SYNTH_BRASS_80S
            BrassHornGenre.JAZZ_MUTED -> when {
                isSubBlast -> BrassInstrument.TROMBONE
                padIdx in 4..10 -> BrassInstrument.TRUMPET
                else -> if (midi < 56) BrassInstrument.TROMBONE else BrassInstrument.TRUMPET
            }
            BrassHornGenre.ORCH_STAB -> when {
                isSubBlast -> BrassInstrument.TUBA
                padIdx in 4..7 -> BrassInstrument.FRENCH_HORN
                padIdx in 8..11 -> BrassInstrument.TROMBONE
                else -> if (padIdx >= 14) BrassInstrument.FRENCH_HORN else BrassInstrument.TRUMPET
            }
            BrassHornGenre.AFROBEAT_HORNS -> when {
                isSubBlast -> BrassInstrument.BARI_SAX_HORN
                padIdx in 4..7 -> BrassInstrument.TRUMPET
                else -> if (rng.nextFloat() < 0.5f) BrassInstrument.TROMBONE else BrassInstrument.TRUMPET
            }
            BrassHornGenre.REGGAE_STEPPERS_HORN -> when {
                isSubBlast -> BrassInstrument.TROMBONE
                padIdx in 4..7 -> BrassInstrument.TROMBONE
                else -> BrassInstrument.TRUMPET
            }
            BrassHornGenre.DRILL_DARK_BRASS -> when {
                isSubBlast -> BrassInstrument.TUBA
                padIdx in 4..8 -> BrassInstrument.TROMBONE
                else -> BrassInstrument.FRENCH_HORN
            }
            BrassHornGenre.ANY -> if (isSubBlast) BrassInstrument.TUBA else BrassInstrument.TRUMPET
        }

        val muteType = when (genre) {
            BrassHornGenre.JAZZ_MUTED -> when {
                isSubBlast -> BrassMuteType.CUP_MUTE
                padIdx in 4..9 -> BrassMuteType.HARMON_STEM_OUT
                padIdx % 2 == 0 -> BrassMuteType.CUP_MUTE
                else -> BrassMuteType.HARMON_STEM_OUT
            }
            BrassHornGenre.REGGAE_STEPPERS_HORN -> {
                if (!isSubBlast && padIdx in setOf(6, 7, 11)) BrassMuteType.CUP_MUTE else BrassMuteType.OPEN
            }
            BrassHornGenre.ORCH_STAB -> {
                if (padIdx == 6) BrassMuteType.STOPPED_CUIVRE else BrassMuteType.OPEN
            }
            BrassHornGenre.DRILL_DARK_BRASS -> {
                if (padIdx == 7) BrassMuteType.STOPPED_CUIVRE else BrassMuteType.OPEN
            }
            else -> BrassMuteType.OPEN
        }

        val articulation = when {
            padIdx in 4..5 && genre in setOf(
                BrassHornGenre.FUNK_SECTION,
                BrassHornGenre.AFROBEAT_HORNS,
                BrassHornGenre.JAZZ_MUTED
            ) -> BrassArticulation.STACCATO_POP
            padIdx in 6..7 && genre in setOf(
                BrassHornGenre.FUNK_SECTION,
                BrassHornGenre.AFROBEAT_HORNS,
                BrassHornGenre.JAZZ_MUTED,
                BrassHornGenre.REGGAE_STEPPERS_HORN
            ) -> if (padIdx == 6) BrassArticulation.FALL else BrassArticulation.RIP_UP
            padIdx == 8 && genre in setOf(
                BrassHornGenre.FUNK_SECTION,
                BrassHornGenre.AFROBEAT_HORNS,
                BrassHornGenre.DRILL_DARK_BRASS
            ) -> BrassArticulation.FALL
            padIdx >= 12 && genre in setOf(
                BrassHornGenre.TRAP_TUBA,
                BrassHornGenre.DRILL_DARK_BRASS,
                BrassHornGenre.ORCH_STAB,
                BrassHornGenre.REGGAE_STEPPERS_HORN
            ) -> BrassArticulation.SWELL_FP
            isSubBlast && padIdx >= 2 && genre in setOf(
                BrassHornGenre.TRAP_TUBA,
                BrassHornGenre.DRILL_DARK_BRASS,
                BrassHornGenre.AFROBEAT_HORNS
            ) -> BrassArticulation.SHAKE_GROWL
            padIdx == 5 && genre == BrassHornGenre.MIAMI_BASS_HORN -> BrassArticulation.RIP_UP
            else -> BrassArticulation.STAB
        }

        val genreParams = when (genre) {
            BrassHornGenre.TRAP_TUBA -> floatArrayOf(0.76f, if (isSubBlast) 1550f else 3300f, -2.0f, 15f, if (isSubBlast) 520f + rng.nextFloat() * 160f else 320f + rng.nextFloat() * 140f, 0.80f, 0.25f)
            BrassHornGenre.FUNK_SECTION -> floatArrayOf(0.70f, 5200f, -1.1f, 10f, 200f + rng.nextFloat() * 140f, 0.74f, 0.14f)
            BrassHornGenre.MIAMI_BASS_HORN -> floatArrayOf(0.82f, 4800f, -1.8f, 22f, 360f + rng.nextFloat() * 200f, 0.68f, 0.18f)
            BrassHornGenre.JAZZ_MUTED -> floatArrayOf(0.56f, 3200f, -1.3f, 6f, 260f + rng.nextFloat() * 160f, 0.58f, 0.19f)
            BrassHornGenre.ORCH_STAB -> floatArrayOf(0.72f, 4200f, -0.8f, 18f, 450f + rng.nextFloat() * 260f, 0.76f, 0.32f)
            BrassHornGenre.AFROBEAT_HORNS -> floatArrayOf(0.74f, 4900f, -1.5f, 14f, 250f + rng.nextFloat() * 170f, 0.78f, 0.16f)
            BrassHornGenre.REGGAE_STEPPERS_HORN -> floatArrayOf(0.58f, 3100f, -1.4f, 11f, 390f + rng.nextFloat() * 230f, 0.56f, 0.26f)
            BrassHornGenre.DRILL_DARK_BRASS -> floatArrayOf(0.80f, if (isSubBlast) 1650f else 3200f, -2.8f, 17f, 460f + rng.nextFloat() * 220f, 0.84f, 0.28f)
            BrassHornGenre.ANY -> floatArrayOf(0.66f, 3800f, -1.4f, 13f, 330f, 0.68f, 0.18f)
        }
        val lipBuzz = genreParams[0]
        val flareHz = genreParams[1]
        val scoop = genreParams[2]
        val detune = genreParams[3]
        val baseDecay = genreParams[4]
        val baseBrassiness = genreParams[5]
        val baseRoom = genreParams[6]

        val decay = when (articulation) {
            BrassArticulation.STACCATO_POP -> (baseDecay * 0.52f).coerceIn(95f, 175f)
            BrassArticulation.SWELL_FP -> (baseDecay * 1.35f).coerceIn(380f, 980f)
            BrassArticulation.FALL -> (baseDecay * 1.15f).coerceIn(260f, 620f)
            else -> baseDecay
        }
        val baseAttack = when (genre) {
            BrassHornGenre.FUNK_SECTION, BrassHornGenre.AFROBEAT_HORNS -> 5f + rng.nextFloat() * 6f
            BrassHornGenre.DRILL_DARK_BRASS, BrassHornGenre.REGGAE_STEPPERS_HORN -> 18f + rng.nextFloat() * 20f
            BrassHornGenre.ORCH_STAB -> 14f + rng.nextFloat() * 16f
            else -> 10f + rng.nextFloat() * 14f
        }
        val attackMs = when (articulation) {
            BrassArticulation.STACCATO_POP -> (baseAttack * 0.65f).coerceIn(3f, 9f)
            BrassArticulation.SWELL_FP -> (baseAttack + 20f + rng.nextFloat() * 18f).coerceIn(24f, 75f)
            else -> baseAttack
        }
        val finalScoop = when (articulation) {
            BrassArticulation.RIP_UP -> -(3.5f + rng.nextFloat() * 2.5f)
            BrassArticulation.STACCATO_POP -> (scoop * 0.45f)
            else -> scoop * (0.75f + rng.nextFloat() * 0.45f)
        }
        val fallSemis = when (articulation) {
            BrassArticulation.FALL -> -(4.5f + rng.nextFloat() * 4.5f)
            else -> 0f
        }
        val growlDepth = when (articulation) {
            BrassArticulation.SHAKE_GROWL -> 0.52f + rng.nextFloat() * 0.34f
            else -> if (genre == BrassHornGenre.AFROBEAT_HORNS && isSubBlast) 0.18f else 0f
        }
        val muteBrassBoost = if (muteType == BrassMuteType.STOPPED_CUIVRE) 0.14f else 0f

        return BrassHornPatch(
            rootMidi = midi,
            isChordStab = isChord,
            chordQuality = quality,
            lipBuzz = (lipBuzz + (rng.nextFloat() - 0.35f) * 0.16f).coerceIn(0.22f, 0.98f),
            flareCutoffHz = flareHz * (0.82f + rng.nextFloat() * 0.36f),
            scoopSemis = finalScoop,
            scoopMs = when (articulation) {
                BrassArticulation.RIP_UP -> 42f + rng.nextFloat() * 34f
                BrassArticulation.STACCATO_POP -> 7f + rng.nextFloat() * 10f
                else -> 14f + rng.nextFloat() * 24f
            },
            sectionDetuneCents = (detune + (rng.nextFloat() - 0.5f) * 6f).coerceIn(2f, 34f),
            decayMs = decay,
            attackMs = attackMs,
            resonanceQ = when (muteType) {
                BrassMuteType.HARMON_STEM_OUT -> 2.1f + rng.nextFloat() * 0.6f
                BrassMuteType.STOPPED_CUIVRE -> 2.3f + rng.nextFloat() * 0.5f
                else -> 1.15f + rng.nextFloat() * 0.55f
            },
            drive = when (genre) {
                BrassHornGenre.TRAP_TUBA, BrassHornGenre.DRILL_DARK_BRASS -> 0.28f + rng.nextFloat() * 0.12f
                BrassHornGenre.JAZZ_MUTED -> 0.14f + rng.nextFloat() * 0.08f
                else -> 0.18f + rng.nextFloat() * 0.11f
            },
            driveCharacter = if (genre == BrassHornGenre.ORCH_STAB || genre == BrassHornGenre.JAZZ_MUTED) {
                DriveCharacter.TAPE_WARMTH
            } else {
                DriveCharacter.TUBE_ASYMMETRIC
            },
            vintageMode = if (genre == BrassHornGenre.JAZZ_MUTED || genre == BrassHornGenre.REGGAE_STEPPERS_HORN) {
                VintageMode.VINTAGE_12BIT
            } else {
                VintageMode.CLEAN_16BIT
            },
            isMuted = muteType != BrassMuteType.OPEN,
            seed = rng.nextInt(1, 99999),
            instrument = instrument,
            articulation = articulation,
            muteType = muteType,
            brassiness = (baseBrassiness + muteBrassBoost + (rng.nextFloat() - 0.5f) * 0.14f).coerceIn(0.18f, 0.98f),
            roomMix = (baseRoom + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.05f, 0.44f),
            fallSemis = fallSemis,
            growlDepth = growlDepth
        )
    }

    private fun polyBlep(t: Double, dt: Double): Double {
        if (!dt.isFinite() || dt <= 0.0) return 0.0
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

    private fun nextPow2(n: Int): Int {
        var p = 16
        while (p < n && p < 65536) p = p shl 1
        return p
    }

    /**
     * Exact phase delay (samples) of a 1-pole lowpass y[n] = y[n-1] + alpha*(x[n] - y[n-1])
     * at angular frequency omega = 2*pi*f/fs.
     */
    private fun onePolePhaseDelaySamples(alpha: Double, omega: Double): Double {
        if (omega <= 1e-6) return (1.0 - alpha) / alpha
        val oneMinusA = 1.0 - alpha
        val num = oneMinusA * sin(omega)
        val den = 1.0 - oneMinusA * cos(omega)
        return atan2(num, den) / omega
    }

    /**
     * Exact phase delay (samples) of a 1st-order allpass H(z) = (a + z^-1) / (1 + a*z^-1)
     * modeling exponential brass-bell flare dispersion while keeping fundamental tuning exact.
     */
    private fun allpassPhaseDelaySamples(a: Double, omega: Double): Double {
        if (omega <= 1e-6) return (1.0 - a) / (1.0 + a)
        val s = sin(omega)
        val c = cos(omega)
        var phase = atan2(-s, a + c) - atan2(-a * s, 1.0 + a * c)
        while (phase > 0.0) phase -= 2.0 * PI
        while (phase <= -2.0 * PI) phase += 2.0 * PI
        return -phase / omega
    }

    /** Exact phase lead (samples) of a 1st-order DC blocker y[n] = x[n] - dc[n] with smoothing alpha. */
    private fun dcPhaseLeadSamples(dcAlpha: Double, omega: Double): Double {
        if (omega <= 1e-6) return 0.0
        val c = 1.0 - dcAlpha
        val s = sin(omega)
        val co = cos(omega)
        val lead = atan2(s, 1.0 - co) - atan2(c * s, 1.0 - c * co)
        return lead / omega
    }

    private class BrassEnvelopeParams(
        val articulation: BrassArticulation,
        val attackSec: Double,
        val holdSec: Double,
        val releaseSec: Double,
        val peakSec: Double,
        val scoopSemis: Double,
        val scoopTau: Double,
        val fallSemis: Double
    )

    private fun buildEnvelopeParams(p: BrassHornPatch): BrassEnvelopeParams {
        val noteSec = (p.decayMs / 1000.0).coerceIn(0.070, 1.500)
        val atkSec = (p.attackMs / 1000.0).coerceIn(0.002, 0.095)
        val scoopTau = (p.scoopMs / 1000.0).coerceIn(0.004, 0.140)
        return when (p.articulation) {
            BrassArticulation.STAB -> BrassEnvelopeParams(
                articulation = p.articulation,
                attackSec = atkSec,
                holdSec = (noteSec * 0.46).coerceIn(0.035, 0.85),
                releaseSec = (noteSec * 0.54).coerceIn(0.048, 0.55),
                peakSec = atkSec,
                scoopSemis = p.scoopSemis.toDouble(),
                scoopTau = scoopTau,
                fallSemis = 0.0
            )
            BrassArticulation.STACCATO_POP -> BrassEnvelopeParams(
                articulation = p.articulation,
                attackSec = (atkSec * 0.65).coerceIn(0.002, 0.014),
                holdSec = (noteSec * 0.24).coerceIn(0.022, 0.095),
                releaseSec = (noteSec * 0.48).coerceIn(0.032, 0.140),
                peakSec = atkSec,
                scoopSemis = p.scoopSemis.toDouble(),
                scoopTau = (scoopTau * 0.65).coerceAtLeast(0.004),
                fallSemis = 0.0
            )
            BrassArticulation.SWELL_FP -> {
                val peak = (noteSec * 0.68).coerceIn(0.14, 1.05)
                BrassEnvelopeParams(
                    articulation = p.articulation,
                    attackSec = atkSec.coerceAtLeast(0.014),
                    holdSec = (noteSec * 0.08).coerceIn(0.025, 0.10),
                    releaseSec = (noteSec * 0.36).coerceIn(0.090, 0.48),
                    peakSec = peak,
                    scoopSemis = p.scoopSemis.toDouble() * 0.45,
                    scoopTau = (scoopTau * 1.4).coerceAtMost(0.16),
                    fallSemis = 0.0
                )
            }
            BrassArticulation.FALL -> {
                val effFall = if (p.fallSemis < -0.5f) p.fallSemis.toDouble() else -6.0
                BrassEnvelopeParams(
                    articulation = p.articulation,
                    attackSec = atkSec,
                    holdSec = (noteSec * 0.32).coerceIn(0.045, 0.24),
                    releaseSec = (noteSec * 0.64).coerceIn(0.11, 0.52),
                    peakSec = atkSec,
                    scoopSemis = p.scoopSemis.toDouble(),
                    scoopTau = scoopTau,
                    fallSemis = effFall
                )
            }
            BrassArticulation.RIP_UP -> {
                val effRip = if (p.scoopSemis < -1.0f) p.scoopSemis.toDouble() else -4.5
                BrassEnvelopeParams(
                    articulation = p.articulation,
                    attackSec = (atkSec * 0.9).coerceIn(0.004, 0.030),
                    holdSec = (noteSec * 0.44).coerceIn(0.045, 0.72),
                    releaseSec = (noteSec * 0.52).coerceIn(0.055, 0.48),
                    peakSec = atkSec,
                    scoopSemis = effRip,
                    scoopTau = scoopTau.coerceIn(0.022, 0.085),
                    fallSemis = 0.0
                )
            }
            BrassArticulation.SHAKE_GROWL -> BrassEnvelopeParams(
                articulation = p.articulation,
                attackSec = atkSec,
                holdSec = (noteSec * 0.54).coerceIn(0.060, 0.92),
                releaseSec = (noteSec * 0.46).coerceIn(0.055, 0.46),
                peakSec = atkSec,
                scoopSemis = p.scoopSemis.toDouble(),
                scoopTau = scoopTau,
                fallSemis = 0.0
            )
        }
    }

    private fun evalBreathPressure(lt: Double, ep: BrassEnvelopeParams): Double {
        if (lt <= 0.0) return 0.0
        return when (ep.articulation) {
            BrassArticulation.SWELL_FP -> {
                val holdEnd = ep.peakSec + ep.holdSec
                when {
                    lt < ep.attackSec -> {
                        val u = lt / ep.attackSec
                        val s = sin(0.5 * PI * u)
                        0.24 * s * s
                    }
                    lt < ep.peakSec -> {
                        val u = (lt - ep.attackSec) / (ep.peakSec - ep.attackSec).coerceAtLeast(1e-4)
                        0.24 + 0.76 * u.pow(1.68)
                    }
                    lt < holdEnd -> {
                        val u = (lt - ep.peakSec) / ep.holdSec.coerceAtLeast(1e-4)
                        1.0 - 0.06 * u
                    }
                    else -> {
                        val u = (lt - holdEnd) / ep.releaseSec.coerceAtLeast(1e-4)
                        0.94 * exp(-4.2 * u)
                    }
                }
            }
            BrassArticulation.STACCATO_POP -> {
                val holdEnd = ep.attackSec + ep.holdSec
                when {
                    lt < ep.attackSec -> {
                        val u = lt / ep.attackSec
                        val s = sin(0.5 * PI * u)
                        1.10 * s * s
                    }
                    lt < holdEnd -> {
                        val u = (lt - ep.attackSec) / ep.holdSec.coerceAtLeast(1e-4)
                        1.10 - 0.22 * u
                    }
                    else -> {
                        val u = (lt - holdEnd) / ep.releaseSec.coerceAtLeast(1e-4)
                        0.88 * exp(-5.0 * u)
                    }
                }
            }
            BrassArticulation.FALL -> {
                val holdEnd = ep.attackSec + ep.holdSec
                when {
                    lt < ep.attackSec -> {
                        val u = lt / ep.attackSec
                        val s = sin(0.5 * PI * u)
                        s * s
                    }
                    lt < holdEnd -> {
                        val u = (lt - ep.attackSec) / ep.holdSec.coerceAtLeast(1e-4)
                        1.0 - 0.06 * u
                    }
                    else -> {
                        val u = (lt - holdEnd) / ep.releaseSec.coerceAtLeast(1e-4)
                        0.94 * exp(-2.9 * u)
                    }
                }
            }
            else -> {
                val holdEnd = ep.attackSec + ep.holdSec
                when {
                    lt < ep.attackSec -> {
                        val u = lt / ep.attackSec
                        val s = sin(0.5 * PI * u)
                        s * s
                    }
                    lt < holdEnd -> {
                        val u = (lt - ep.attackSec) / ep.holdSec.coerceAtLeast(1e-4)
                        1.0 - 0.10 * u
                    }
                    else -> {
                        val u = (lt - holdEnd) / ep.releaseSec.coerceAtLeast(1e-4)
                        0.90 * exp(-4.1 * u)
                    }
                }
            }
        }
    }

    /**
     * Evaluates instantaneous articulation pitch offset in semitones, including subtle
     * brass partial/valve ripples during RIP_UP and FALL gestures.
     */
    private fun evalPitchOffsetSemis(lt: Double, ep: BrassEnvelopeParams, valveRippleAmt: Double): Double {
        if (lt <= 0.0) return ep.scoopSemis
        var semis = 0.0
        if (abs(ep.scoopSemis) > 1e-4) {
            val env = exp(-lt / ep.scoopTau)
            if (env > 1e-4) {
                semis += ep.scoopSemis * env
                if (ep.articulation == BrassArticulation.RIP_UP && valveRippleAmt > 1e-3 && env > 0.05) {
                    val ripple = sin(PI * (1.0 - env) * 5.0) * valveRippleAmt * env * (1.0 - env) * 2.2
                    semis += ripple
                }
            }
        }
        if (ep.articulation == BrassArticulation.FALL && ep.fallSemis < -1e-4) {
            val fallStart = ep.attackSec + ep.holdSec
            if (lt > fallStart) {
                val u = ((lt - fallStart) / ep.releaseSec.coerceAtLeast(1e-4)).coerceIn(0.0, 1.35)
                val baseDrop = ep.fallSemis * u.pow(1.42)
                val ripple = if (valveRippleAmt > 1e-3) {
                    sin(PI * u * 6.0) * valveRippleAmt * u * exp(-1.6 * u) * 1.4
                } else {
                    0.0
                }
                semis += baseDrop + ripple
            }
        }
        return semis
    }

    fun renderPad(patch: BrassHornPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        checkCancelled()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(0)

        val primarySpec = specFor(p.instrument)
        val mute = p.effectiveMute()
        val velLin = velocity.coerceIn(1, 127) / 127.0
        val velNorm = velLin.pow(0.72)
        val velShockScale = 0.16 + 0.84 * velLin.pow(1.10)
        val velBright = 0.34 + 0.66 * velLin.pow(0.95)

        val oversample = if (p.drive > 0.72f) 4 else 2
        val renderRate = SR * oversample
        val invRenderRate = 1.0 / renderRate
        val rng = FastAudioRng(p.seed.toLong() * 1315423911L + 17L)

        val envParams = buildEnvelopeParams(p)
        val activeNoteSec = when (p.articulation) {
            BrassArticulation.SWELL_FP -> envParams.peakSec + envParams.holdSec + envParams.releaseSec * 1.15
            else -> envParams.attackSec + envParams.holdSec + envParams.releaseSec * 1.15
        }
        val roomTailSec = if (p.roomMix > 0.01f) 0.115 + p.roomMix * 0.14 else 0.025
        val maxOnsetSec = if (p.sectionDetuneCents > 0.25f) 0.015 else 0.0
        val totalSamples = ((activeNoteSec + roomTailSec + maxOnsetSec + 0.025) * SR)
            .roundToInt()
            .coerceIn(2880, SR * 3)

        val intervals = if (p.isChordStab) p.chordQuality.intervals.toList() else listOf(0)
        val playersPerNote = when {
            p.sectionDetuneCents <= 0.1f -> 1
            !p.isChordStab -> 3
            else -> 2
        }
        val voiceCount = intervals.size * playersPerNote
        val isSynthBrass = p.instrument == BrassInstrument.SYNTH_BRASS_80S

        val voiceBaseHz = DoubleArray(voiceCount)
        val voiceOnsetSamples = IntArray(voiceCount)
        val voicePhases = DoubleArray(voiceCount)
        val voiceSaw2Phases = DoubleArray(voiceCount)
        val voiceSubPhases = DoubleArray(voiceCount)
        val voiceVibPhases = DoubleArray(voiceCount)
        val voiceVibRateIncs = DoubleArray(voiceCount)
        val voiceVibDelaySec = DoubleArray(voiceCount)
        val voiceVibDepths = DoubleArray(voiceCount)
        val voiceWanderPhases = DoubleArray(voiceCount)
        val voiceWanderRateIncs = DoubleArray(voiceCount)
        val voiceWanderDepth = DoubleArray(voiceCount)
        val voiceAttackKickCents = DoubleArray(voiceCount)
        val voiceBrightTrim = DoubleArray(voiceCount)
        val voicePanWeight = DoubleArray(voiceCount)

        // Per-voice register-orchestrated physical bore parameters
        val voiceBellAlpha = DoubleArray(voiceCount)
        val voiceBoreFeedback = DoubleArray(voiceCount)
        val voiceDispersionA = DoubleArray(voiceCount)
        val voiceBoreCoupling = DoubleArray(voiceCount)
        val voiceBellRadGain = DoubleArray(voiceCount)
        val voiceBellLowLeak = DoubleArray(voiceCount)
        val voiceBaseShock = DoubleArray(voiceCount)
        val voiceBloomAtkCoeff = DoubleArray(voiceCount)
        val voiceBloomRelCoeff = DoubleArray(voiceCount)
        val voiceValveRipple = DoubleArray(voiceCount)

        // Per-voice fractional bore waveguide buffers & filter states
        val boreBufs = Array(voiceCount) { DoubleArray(0) }
        val boreMasks = IntArray(voiceCount)
        val boreWrites = IntArray(voiceCount)
        val boreBellLp = DoubleArray(voiceCount)
        val boreApX1 = DoubleArray(voiceCount)
        val boreApY1 = DoubleArray(voiceCount)
        val boreDc = DoubleArray(voiceCount)
        val boreLastOut = DoubleArray(voiceCount)
        val voiceShockEnv = DoubleArray(voiceCount)
        val voiceCurDelayCorr = DoubleArray(voiceCount)
        val voiceLastDelayHz = DoubleArray(voiceCount) { -1.0 }

        val boreDcAlpha = (1.0 - exp(-2.0 * PI * 18.0 / renderRate)).coerceIn(1e-5, 0.05)
        val muteShockBoost = if (mute == BrassMuteType.STOPPED_CUIVRE) 1.16 else 1.0
        val onsetSpreadMs = when {
            p.sectionDetuneCents <= 0.1f -> 0.0
            p.articulation == BrassArticulation.STACCATO_POP -> 4.5
            p.articulation == BrassArticulation.SWELL_FP -> 13.0
            else -> 9.0
        }

        var vi = 0
        for ((noteIdx, semi) in intervals.withIndex()) {
            val midiNote = (p.rootMidi + semi).coerceIn(20, 96)
            val noteHz = Sub808Synth.midiToHz(midiNote).toDouble()
            val vSpec = registerOrchestratedSpec(p.instrument, midiNote, p.isChordStab)
            val vBellAlpha = (1.0 - exp(-2.0 * PI * vSpec.bellCutoffHz / renderRate)).coerceIn(0.008, 0.85)
            // Grey & Moorer temporal harmonic bloom: upper cuivré partials lag attack by 15-45 ms and drop faster on release
            val bloomLag = (vSpec.bloomLagSec + envParams.attackSec * 1.35).coerceIn(0.014, 0.085)
            val bloomAtkC = 1.0 - exp(-1.0 / (renderRate * bloomLag))
            val bloomRelC = 1.0 - exp(-1.0 / (renderRate * (bloomLag * 0.52).coerceAtLeast(0.006)))

            for (pl in 0 until playersPerNote) {
                val cents = when {
                    playersPerNote == 1 -> 0.0
                    pl == 0 -> (rng.nextSigned() * 0.18) * p.sectionDetuneCents
                    pl == 1 -> -(0.52 + rng.nextUnitDouble() * 0.35) * p.sectionDetuneCents
                    else -> (0.58 + rng.nextUnitDouble() * 0.42) * p.sectionDetuneCents
                }
                val hz = noteHz * 2.0.pow(cents / 1200.0)
                voiceBaseHz[vi] = hz
                val staggerMs = if (pl == 0 && noteIdx == 0) {
                    0.0
                } else if (onsetSpreadMs > 0.0) {
                    (pl * 0.55 + rng.nextUnitDouble() * 0.65) * onsetSpreadMs
                } else {
                    0.0
                }
                voiceOnsetSamples[vi] = (staggerMs * 0.001 * renderRate).roundToInt().coerceAtLeast(0)
                voicePhases[vi] = if (p.sectionDetuneCents <= 0.1f) 0.0 else rng.nextUnitDouble()
                voiceSaw2Phases[vi] = rng.nextUnitDouble()
                voiceSubPhases[vi] = voicePhases[vi]
                voiceVibPhases[vi] = rng.nextUnitDouble()
                voiceVibRateIncs[vi] = (vSpec.vibRateHz * (0.88 + rng.nextUnitDouble() * 0.24)) * invRenderRate
                voiceVibDelaySec[vi] = 0.095 + rng.nextUnitDouble() * 0.075
                voiceVibDepths[vi] = vSpec.vibDepth
                voiceWanderPhases[vi] = rng.nextUnitDouble()
                voiceWanderRateIncs[vi] = (0.7 + rng.nextUnitDouble() * 0.9) * invRenderRate
                voiceWanderDepth[vi] = if (p.sectionDetuneCents > 0.1f) (0.0005 + 0.0012 * (p.sectionDetuneCents / 30.0)) else 0.0
                // Subtle physical lip-lock attack micro-transient (disabled when sectionDetuneCents == 0)
                voiceAttackKickCents[vi] = if (p.sectionDetuneCents > 0.1f) rng.nextSigned() * 14.0 else 0.0
                voiceBrightTrim[vi] = if (playersPerNote == 1) 1.0 else (0.91 + rng.nextUnitDouble() * 0.18)
                voicePanWeight[vi] = when {
                    noteIdx == 0 -> 1.08
                    noteIdx == intervals.lastIndex && intervals.size >= 4 -> 1.02
                    else -> 0.94
                }

                voiceBellAlpha[vi] = vBellAlpha
                voiceBoreFeedback[vi] = vSpec.boreFeedback
                voiceDispersionA[vi] = vSpec.flareDispersionA
                voiceBoreCoupling[vi] = vSpec.boreCoupling
                voiceBellRadGain[vi] = vSpec.bellRadGain
                voiceBellLowLeak[vi] = vSpec.bellLowLeak
                voiceBaseShock[vi] = (0.06 + 0.90 * p.brassiness) * vSpec.shockScale * velShockScale * muteShockBoost
                voiceBloomAtkCoeff[vi] = bloomAtkC
                voiceBloomRelCoeff[vi] = bloomRelC
                voiceValveRipple[vi] = vSpec.valveRippleAmt

                val maxDownSemis = abs(envParams.fallSemis) + max(0.0, -envParams.scoopSemis) + 2.5
                val minHz = (hz * 2.0.pow(-maxDownSemis / 12.0)).coerceAtLeast(18.0)
                val reqSamples = ceil(renderRate / minHz).toInt() + 28
                val bufSize = nextPow2(reqSamples)
                boreBufs[vi] = DoubleArray(bufSize)
                boreMasks[vi] = bufSize - 1
                vi++
            }
        }

        // Dynamic bell flare + 3-formant radiation + mouthpiece Helmholtz ping + close-mic warmth
        val flareSvf = ResonantSvf(p.flareCutoffHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val boreTopSvf = ResonantSvf((p.flareCutoffHz * 1.48).coerceIn(600.0, 15500.0), 0.72, renderRate)
        val formant1 = ResonantSvf(primarySpec.f1Hz, primarySpec.f1Q, renderRate)
        val formant2 = ResonantSvf(primarySpec.f2Hz, primarySpec.f2Q, renderRate)
        val formant3 = ResonantSvf(primarySpec.f3Hz, primarySpec.f3Q, renderRate)
        val mouthpieceCup = ResonantSvf(primarySpec.mouthpieceHz, 2.8, renderRate)
        val lowWarmth = ResonantSvf(primarySpec.lowWarmthHz, 1.1, renderRate)
        val chiffFilter = ResonantSvf(primarySpec.chiffHz, primarySpec.chiffQ, renderRate)
        val breathFilter = ResonantSvf((primarySpec.chiffHz * 1.25).coerceIn(1100.0, 6200.0), 1.1, renderRate)

        // Authentic physical mute resonator networks
        val muteSeedShift = ((abs(p.seed) % 180) - 90).toDouble()
        val harmonHpf = BiquadFilter(560.0 + muteSeedShift * 0.3, renderRate, highPass = true, q = 0.85)
        val harmonPeak1 = ResonantSvf(1840.0 + muteSeedShift, 3.4, renderRate)
        val harmonPeak2 = ResonantSvf(3460.0 + muteSeedShift * 1.4, 3.0, renderRate)
        val cupRootHz = Sub808Synth.midiToHz(p.rootMidi).toDouble()
        val cupHpf = BiquadFilter(minOf(210.0, cupRootHz * 1.45).coerceAtLeast(45.0), renderRate, highPass = true, q = 0.72)
        val cupPeak = ResonantSvf(760.0 + muteSeedShift * 0.5, 1.9, renderRate)
        val cupLpf = ResonantSvf(2300.0 + muteSeedShift, 0.78, renderRate)
        val stoppedHpf = BiquadFilter(490.0, renderRate, highPass = true, q = 0.80)
        val stoppedPeak1 = ResonantSvf(1180.0 + muteSeedShift * 0.6, 2.8, renderRate)
        val stoppedPeak2 = ResonantSvf(2760.0 + muteSeedShift, 2.6, renderRate)

        // Studio booth / scoring-hall 6-tap early reflections + dual cross-coupled damped diffusion tail
        val roomMix = p.roomMix.toDouble()
        val roomBufSize = nextPow2((0.044 * renderRate).toInt() + 16)
        val roomBuf = if (roomMix > 1e-4) DoubleArray(roomBufSize) else DoubleArray(0)
        val roomMask = roomBufSize - 1
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = (1.0 - exp(-2.0 * PI * 3600.0 / renderRate)).coerceIn(0.02, 0.85)
        val roomTaps = intArrayOf(
            (0.0061 * renderRate).roundToInt().coerceAtLeast(1),
            (0.0109 * renderRate).roundToInt().coerceAtLeast(2),
            (0.0163 * renderRate).roundToInt().coerceAtLeast(3),
            (0.0219 * renderRate).roundToInt().coerceAtLeast(4),
            (0.0283 * renderRate).roundToInt().coerceAtLeast(5),
            (0.0357 * renderRate).roundToInt().coerceAtLeast(6)
        )
        val roomGains = doubleArrayOf(0.34, -0.28, 0.24, -0.20, 0.16, -0.13)

        val tailDelayA = (0.0389 * renderRate).roundToInt().coerceAtLeast(16)
        val tailDelayB = (0.0527 * renderRate).roundToInt().coerceAtLeast(20)
        val tailSizeA = nextPow2(tailDelayA + 8)
        val tailSizeB = nextPow2(tailDelayB + 8)
        val tailBufA = if (roomMix > 1e-4) DoubleArray(tailSizeA) else DoubleArray(0)
        val tailBufB = if (roomMix > 1e-4) DoubleArray(tailSizeB) else DoubleArray(0)
        val tailMaskA = tailSizeA - 1
        val tailMaskB = tailSizeB - 1
        var tailWriteA = 0
        var tailWriteB = 0
        var tailLpA = 0.0
        var tailLpB = 0.0
        val tailDampAlpha = (1.0 - exp(-2.0 * PI * 2550.0 / renderRate)).coerceIn(0.015, 0.75)
        // Larger rooms get lush scoring-hall bloom; tight booths stay crisp and dry
        val tailFeedback = (0.16 + 0.62 * roomMix).coerceIn(0.16, 0.44)

        val postChain = PostChainProcessor(
            p.drive.toDouble(), p.driveCharacter, p.vintageMode, AntiAliasFilter.BUTTERWORTH_IIR, SR, oversample
        )

        val growlEff = if (p.articulation == BrassArticulation.SHAKE_GROWL) {
            max(0.45, p.growlDepth.toDouble())
        } else {
            p.growlDepth.toDouble()
        }
        val growlRateInc = (25.5 + (abs(p.seed) % 6)).toDouble() * invRenderRate
        val shakeRateInc = (7.8 + (abs(p.seed) % 17) * 0.1) * invRenderRate
        var growlPhase = 0.0
        var shakePhase = 0.0

        val chiffTau = (envParams.attackSec * 0.95 + 0.009).coerceIn(0.008, 0.032)
        val invChiffTau = 1.0 / chiffTau
        val invAttackKickTau = 1.0 / 0.014

        val out = ShortArray(totalSamples)
        val voiceNorm = 1.0 / sqrt(voiceCount.toDouble())
        val fadeSamples = (totalSamples * 0.10).roundToInt().coerceIn((SR * 0.024).roundToInt(), (SR * 0.115).roundToInt())
        val invFadeSamples = 1.0 / fadeSamples
        val maxVoiceHz = renderRate * 0.22
        val minVoiceHz = 18.0
        val saw2DetuneRatio = 2.0.pow(9.0 / 1200.0)

        var smoothedBloomEnv = 0.0
        var smoothedMouthPing = 0.0
        var maxOnsetSample = 0
        for (v in 0 until voiceCount) {
            if (voiceOnsetSamples[v] > maxOnsetSample) maxOnsetSample = voiceOnsetSamples[v]
        }
        val minVoicesDoneSample = maxOnsetSample + (envParams.attackSec * renderRate).roundToInt() + 64
        val quietThresholdFrames = (0.045 * SR).roundToInt().coerceAtLeast(1920)
        var quietFrames = 0
        var renderedFrames = totalSamples

        for (i in 0 until totalSamples * oversample) {
            if ((i and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }

            growlPhase += growlRateInc
            if (growlPhase >= 1.0) growlPhase -= 1.0
            shakePhase += shakeRateInc
            if (shakePhase >= 1.0) shakePhase -= 1.0

            val growlWave = SynthAudioCommon.fastSinNorm(growlPhase)
            val shakeWave = SynthAudioCommon.fastSinNorm(shakePhase)

            var hornSum = 0.0
            var avgPressure = 0.0
            var avgShockBloom = 0.0
            var activeVoices = 0
            var chiffSum = 0.0
            var fallAirSum = 0.0

            for (v in 0 until voiceCount) {
                val localSample = i - voiceOnsetSamples[v]
                if (localSample < 0) continue

                val lt = localSample * invRenderRate
                var pressure = evalBreathPressure(lt, envParams)
                if (pressure <= 1e-5 && abs(boreLastOut[v]) <= 1e-5) continue
                activeVoices++

                var growlPitchMod = 1.0
                if (growlEff > 1e-3) {
                    val growlOn = (lt / 0.030).coerceIn(0.0, 1.0)
                    val flutter = 1.0 - growlEff * 0.30 * growlOn * (0.5 - 0.5 * growlWave)
                    pressure *= flutter
                    if (p.articulation == BrassArticulation.SHAKE_GROWL && voiceBaseHz[v] >= 160.0) {
                        val shakeSemis = growlEff * 0.42 * growlOn * shakeWave
                        growlPitchMod = FastDspMath.fastPow2Semi(shakeSemis)
                    }
                }

                // Asymmetric Grey & Moorer harmonic bloom follower: lags attack, relaxes faster on release
                val pNorm = pressure.coerceIn(0.0, 1.15)
                val prevShock = voiceShockEnv[v]
                val sCoeff = if (pNorm > prevShock) voiceBloomAtkCoeff[v] else voiceBloomRelCoeff[v]
                val shockEnv = prevShock + sCoeff * (pNorm - prevShock)
                voiceShockEnv[v] = shockEnv

                avgPressure += pressure
                avgShockBloom += shockEnv

                // Tongue release "T/D" chiff transient per player
                if (lt < chiffTau * 5.0) {
                    val cEnv = exp(-lt * invChiffTau) * (1.0 - exp(-lt / 0.0018))
                    chiffSum += cEnv * voicePanWeight[v]
                }

                // Delayed vibrato + slow human embouchure pitch drift + attack lip-lock micro-transient
                var vp = voiceVibPhases[v] + voiceVibRateIncs[v]
                if (vp >= 1.0) vp -= 1.0
                voiceVibPhases[v] = vp
                val vibOn = if (lt > voiceVibDelaySec[v]) {
                    1.0 - exp(-(lt - voiceVibDelaySec[v]) / 0.14)
                } else {
                    0.0
                }
                val vibMult = 1.0 + voiceVibDepths[v] * vibOn * SynthAudioCommon.fastSinNorm(vp)

                var wp = voiceWanderPhases[v] + voiceWanderRateIncs[v]
                if (wp >= 1.0) wp -= 1.0
                voiceWanderPhases[v] = wp
                val wanderMult = 1.0 + voiceWanderDepth[v] * SynthAudioCommon.fastSinNorm(wp)

                val pitchSemis = evalPitchOffsetSemis(lt, envParams, voiceValveRipple[v])
                val attackKickSemis = if (lt < 0.070 && abs(voiceAttackKickCents[v]) > 1e-3) {
                    (voiceAttackKickCents[v] / 100.0) * exp(-lt * invAttackKickTau)
                } else {
                    0.0
                }
                val totalSemis = pitchSemis + attackKickSemis
                val pitchMult = if (abs(totalSemis) > 1e-4) FastDspMath.fastPow2Semi(totalSemis) else 1.0
                val freq = (voiceBaseHz[v] * pitchMult * vibMult * wanderMult * growlPitchMod)
                    .coerceIn(minVoiceHz, maxVoiceHz)
                val dt = freq * invRenderRate

                var ph = voicePhases[v] + dt
                if (ph >= 1.0) ph -= 1.0
                voicePhases[v] = ph

                val hfGuard = 1.0 - ((freq - 520.0) / 3800.0).coerceIn(0.0, 0.58)
                val fallDamp = if (envParams.articulation == BrassArticulation.FALL && pitchSemis < -0.5) {
                    fallAirSum += (-pitchSemis / 9.0).coerceIn(0.0, 0.85) * pNorm
                    (1.0 + pitchSemis * 0.058).coerceIn(0.42, 1.0)
                } else {
                    1.0
                }

                // 2-step exact Burgers-Fubini acoustic shockwave steepening driven by lagged shockEnv
                val sigmaRad = (voiceBaseShock[v] * voiceBrightTrim[v] * (0.06 + 0.94 * shockEnv) * hfGuard * fallDamp)
                    .coerceIn(0.0, 0.89)
                val sigmaNorm = sigmaRad * INV_TWO_PI
                val s0 = SynthAudioCommon.fastSinNorm(ph)
                val u1 = SynthAudioCommon.fastSinNorm(ph + sigmaNorm * s0)
                val u2 = SynthAudioCommon.fastSinNorm(ph + sigmaNorm * u1)

                val voiceOut = if (isSynthBrass) {
                    val dt2 = (dt * saw2DetuneRatio).coerceAtMost(0.24)
                    var ph2 = voiceSaw2Phases[v] + dt2
                    if (ph2 >= 1.0) ph2 -= 1.0
                    voiceSaw2Phases[v] = ph2
                    var phSub = voiceSubPhases[v] + dt * 0.5
                    if (phSub >= 1.0) phSub -= 1.0
                    voiceSubPhases[v] = phSub
                    val saw1 = 2.0 * ph - 1.0 - polyBlep(ph, dt)
                    val saw2 = 2.0 * ph2 - 1.0 - polyBlep(ph2, dt2)
                    val subSin = SynthAudioCommon.fastSinNorm(phSub)
                    val analogCore = 0.42 * saw1 + 0.40 * saw2 + 0.24 * subSin
                    (analogCore * 0.72 + u2 * 0.34) * pNorm
                } else {
                    // Asymmetric soft-rectified lip-reed valve opening
                    val phLip = ph + (sigmaNorm * 0.58) * u1
                    val cLip = SynthAudioCommon.fastCosNorm(phLip)
                    val lipThresh = -0.32 + 0.56 * shockEnv * (0.65 + 0.35 * p.lipBuzz)
                    val rawOpen = cLip - lipThresh
                    val knee = 0.065 + 0.14 * (1.0 - pNorm.coerceIn(0.0, 1.0))
                    val aperture = 0.5 * (rawOpen + sqrt(rawOpen * rawOpen + knee * knee))
                    val lipPulse = (aperture - 0.32 * (1.0 - 0.45 * shockEnv)) * 1.45

                    // Cubic-Hermite fractional bore waveguide with exact phase compensation for
                    // bell LP reflection + exponential bell-flare allpass dispersion
                    val buf = boreBufs[v]
                    val mask = boreMasks[v]
                    val wIdx = boreWrites[v]
                    val vBellAlpha = voiceBellAlpha[v]
                    val vDispA = voiceDispersionA[v]
                    val period = renderRate / freq
                    if (voiceLastDelayHz[v] < 0.0 ||
                        ((localSample and 7) == 0 && abs(freq - voiceLastDelayHz[v]) > voiceBaseHz[v] * 0.0004)
                    ) {
                        val omega0 = 2.0 * PI * dt
                        voiceCurDelayCorr[v] = onePolePhaseDelaySamples(vBellAlpha, omega0) +
                            allpassPhaseDelaySamples(vDispA, omega0) -
                            dcPhaseLeadSamples(boreDcAlpha, omega0)
                        voiceLastDelayHz[v] = freq
                    }
                    val shockShift = (0.36 * voiceBaseShock[v] * shockEnv * boreLastOut[v].coerceIn(-1.2, 1.2))
                        .coerceIn(-min(period * 0.16, 2.0), min(period * 0.16, 2.0))
                    val rawDelay = period - voiceCurDelayCorr[v] - shockShift
                    val effFeedback = if (rawDelay < 4.0) {
                        voiceBoreFeedback[v] * (rawDelay / 4.0).coerceIn(0.15, 1.0)
                    } else {
                        voiceBoreFeedback[v]
                    }
                    val readDelay = rawDelay.coerceIn(4.0, (buf.size - 6).toDouble())
                    val readPos = wIdx - readDelay
                    val idx1 = floor(readPos).toInt()
                    val tFrac = readPos - idx1
                    val y0 = buf[(idx1 - 1) and mask]
                    val y1 = buf[idx1 and mask]
                    val y2 = buf[(idx1 + 1) and mask]
                    val y3 = buf[(idx1 + 2) and mask]
                    val c1 = 0.5 * (y2 - y0)
                    val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
                    val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
                    val boreDelayed = ((c3 * tFrac + c2) * tFrac + c1) * tFrac + y1

                    // 1st-order allpass bell-flare dispersion
                    val apOut = vDispA * (boreDelayed - boreApY1[v]) + boreApX1[v]
                    boreApX1[v] = boreDelayed
                    boreApY1[v] = apOut

                    // Bell acoustic impedance junction: LP reflects into bore, HP radiates out of bell
                    val bellLp = boreBellLp[v] + vBellAlpha * (apOut - boreBellLp[v])
                    boreBellLp[v] = bellLp
                    val bellHighRad = apOut - bellLp

                    // Bore DC removal + standing-wave coupling back into lip pressure differential
                    val dcState = boreDc[v] + boreDcAlpha * (bellLp - boreDc[v])
                    boreDc[v] = dcState
                    val reflected = (bellLp - dcState) * effFeedback

                    val drivePressure = (pNorm * (0.92 + 0.32 * p.lipBuzz) - voiceBoreCoupling[v] * reflected)
                        .coerceIn(0.0, 2.0)
                    val excite = (0.54 * u2 + 0.56 * lipPulse) * drivePressure
                    val boreIn = tanh((excite * 0.62 + reflected) * 0.78) / 0.78
                    buf[wIdx] = boreIn
                    boreWrites[v] = (wIdx + 1) and mask
                    boreLastOut[v] = apOut

                    bellHighRad * voiceBellRadGain[v] + (bellLp - dcState) * voiceBellLowLeak[v] + u2 * shockEnv * 0.17
                }

                hornSum += voiceOut * voicePanWeight[v]
            }

            if (activeVoices > 0) {
                avgPressure /= activeVoices.toDouble()
                avgShockBloom /= activeVoices.toDouble()
            }
            smoothedBloomEnv = smoothedBloomEnv * 0.96 + avgShockBloom * 0.04
            val chiffLevel = chiffSum * voiceNorm
            smoothedMouthPing = smoothedMouthPing * 0.92 + chiffLevel * 0.08
            hornSum *= voiceNorm

            // Tonguing "T/D" chiff transient + continuous turbulent breath air + slack-fall breath puff
            val white = rng.nextSigned()
            val chiff = if (chiffLevel > 1e-4) {
                chiffFilter.processBandPass(white) * chiffLevel * primarySpec.chiffGain * (0.65 + 0.35 * velNorm)
            } else {
                0.0
            }
            val muteAirBoost = if (mute == BrassMuteType.HARMON_STEM_OUT) 1.85 else 1.0
            val fallAirBoost = 1.0 + (fallAirSum * voiceNorm) * 1.6
            val air = if (avgPressure > 1e-3) {
                breathFilter.processBandPass(white) * avgPressure * primarySpec.breathGain * muteAirBoost * fallAirBoost
            } else {
                0.0
            }

            // Control-rate dynamic bell flare filter tracking lagged harmonic bloom + velocity
            if ((i and 15) == 0) {
                val dynEnv = (0.06 + 1.14 * smoothedBloomEnv.coerceIn(0.0, 1.15))
                val flareFreq = (p.flareCutoffHz * velBright * (0.72 + 0.34 * p.brassiness) * dynEnv).coerceIn(280.0, 14500.0)
                flareSvf.setCutoff(flareFreq)
                boreTopSvf.setCutoff((flareFreq * 1.48).coerceIn(450.0, 15500.0))
            }

            // Mouthpiece cup Helmholtz ping emphasizes the brass attack transient before bore settles
            val rawHorn = hornSum + chiff + air
            val mpPing = mouthpieceCup.processBandPass(rawHorn) *
                primarySpec.mouthpiecePingGain * (0.18 + 0.82 * smoothedMouthPing.coerceIn(0.0, 1.0))
            val flared = boreTopSvf.process(flareSvf.process(rawHorn + mpPing))

            // 3-formant brass radiation (F1 body + F2 brass presence + F3 studio sheen) + close-mic warmth
            val bodyColored = flared +
                formant1.processBandPass(flared) * primarySpec.f1Gain +
                formant2.processBandPass(flared) * primarySpec.f2Gain +
                formant3.processBandPass(flared) * primarySpec.f3Gain * (0.45 + 0.55 * velNorm) +
                lowWarmth.process(flared) * primarySpec.lowWarmthGain

            // Physical mute resonator network
            val mutedSig = when (mute) {
                BrassMuteType.OPEN -> bodyColored
                BrassMuteType.HARMON_STEM_OUT -> {
                    val hp = harmonHpf.process(bodyColored)
                    (hp * 0.28 + harmonPeak1.processBandPass(hp) * 1.15 + harmonPeak2.processBandPass(hp) * 0.88) * 2.15
                }
                BrassMuteType.CUP_MUTE -> {
                    val hp = cupHpf.process(bodyColored)
                    val warm = hp * 0.65 + cupPeak.processBandPass(hp) * 0.60 + bodyColored * 0.22
                    cupLpf.process(warm)
                }
                BrassMuteType.STOPPED_CUIVRE -> {
                    val hp = stoppedHpf.process(bodyColored)
                    hp * 0.34 + stoppedPeak1.processBandPass(hp) * 0.84 + stoppedPeak2.processBandPass(hp) * 0.68
                }
            }

            // Studio booth / scoring-hall early reflections + dual cross-coupled damped hall tail
            val staged = if (roomMix > 1e-4) {
                roomBuf[roomWrite] = mutedSig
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
                // Orthogonal cross-coupling (Hadamard-like 2x2 rotation) builds smooth non-metallic hall bloom
                val fbA = (tailLpA + tailLpB) * (0.7071 * tailFeedback)
                val fbB = (tailLpA - tailLpB) * (0.7071 * tailFeedback)
                tailBufA[tailWriteA] = roomLp * 0.52 + fbA
                tailBufB[tailWriteB] = roomLp * 0.48 + fbB
                tailWriteA = (tailWriteA + 1) and tailMaskA
                tailWriteB = (tailWriteB + 1) and tailMaskB

                val roomWet = roomLp * 0.68 + (tailLpA - tailLpB) * 0.36
                mutedSig * (1.0 - roomMix * 0.28) + roomWet * roomMix
            } else {
                mutedSig
            }

            val frame = i / oversample
            val fadeOut = if (frame >= totalSamples - fadeSamples) {
                val rem = (totalSamples - 1 - frame).coerceAtLeast(0).toDouble() * invFadeSamples
                0.5 * (1.0 - cos(PI * rem))
            } else {
                1.0
            }

            if (postChain.step(i, staged * 0.60, p.level * velNorm * fadeOut)) {
                val sampleOut = postChain.outputSample
                out[frame] = (sampleOut * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                if (i >= minVoicesDoneSample && activeVoices == 0 && abs(sampleOut) < 1.5e-4) {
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
}
