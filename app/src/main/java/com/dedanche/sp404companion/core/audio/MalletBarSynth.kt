package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Physical wooden-bar idiophone family for the `[MLT]` Mallet Synth Engine.
 * Each instrument uses its authentic undercut bar eigenmode ratios and acoustic resonator model:
 * - [MARIMBA]: Rosewood bar arch-tuned to `1 : 4 : 10` + deep quarter-wave tube resonator + soft yarn mallet.
 * - [XYLOPHONE]: Dense rosewood/kelon bar arch-tuned to `1 : 3 : 6` + short dry tube + hard mallet click.
 * - [BALAFON]: West African hand-carved bar (`1 : 3.82 : 7.55`) + Helmholtz calabash + nonlinear mirliton buzz membrane.
 */
enum class MalletInstrument(val shortLabel: String, val label: String) {
    MARIMBA("MRB", "Marimba"),
    XYLOPHONE("XYL", "Xylophone"),
    BALAFON("BLF", "Balafon")
}

enum class MalletArticulation(val shortLabel: String, val label: String) {
    SINGLE("1HIT", "Single Hit"),
    DEAD_STROKE("DEAD", "Dead Stroke"),
    ROLL("ROLL", "Mallet Roll")
}

enum class MalletGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Mallet Style (Wildcard)", "Any MLT", "Picks Marimba, Xylophone, or Balafon on each roll"),
    CONCERT_MARIMBA("Concert Rosewood Marimba", "Marimba", "Warm 1:4:10 arch-tuned rosewood bars, yarn mallets & deep tubes"),
    BASS_MARIMBA("Bass Marimba (Low)", "Bass Mrb", "Sub-register rosewood bars, soft wool mallets & long tube sustain"),
    ORCHESTRAL_XYLOPHONE("Orchestral Xylophone", "Xylophone", "Crisp 1:3:6 dry wooden bars & hard mallet snap"),
    VINTAGE_XYLO("Vintage 12-Bit Xylophone", "LoFi Xylo", "Gritty 12-bit woody xylophone with warm tape drive"),
    MANDE_BALAFON("Mande Balafon (Mirliton)", "Balafon", "West African gourd balafon with organic mirliton membrane buzz"),
    DRY_BALAFON("Dry Acoustic Balafon", "Dry Blf", "Tight calabash resonance, subtle mirliton & woody bark"),
    TROPICAL_MARIMBA("Latin / Tropical Marimba", "Trop Mrb", "Bright resonant wooden bars with medium rubber mallets"),
    MALLET_ENSEMBLE("Mallet Trio (Mrb+Blf+Xyl)", "MLT Trio", "Bass Marimba low, Balafon mid & Xylophone high across 16 pads")
}

fun MalletGenre.suggestedBpm(): Int = when (this) {
    MalletGenre.CONCERT_MARIMBA -> 108
    MalletGenre.BASS_MARIMBA -> 96
    MalletGenre.ORCHESTRAL_XYLOPHONE -> 128
    MalletGenre.VINTAGE_XYLO -> 94
    MalletGenre.MANDE_BALAFON -> 118
    MalletGenre.DRY_BALAFON -> 114
    MalletGenre.TROPICAL_MARIMBA -> 122
    MalletGenre.MALLET_ENSEMBLE -> 112
    MalletGenre.ANY -> 112
}

data class MalletBarPatch(
    val instrument: MalletInstrument = MalletInstrument.MARIMBA,
    val fundamentalHz: Float = 261.63f,
    val decayMs: Float = 420f,
    val malletHardness: Float = 0.32f,      // 0..1 (0 = soft yarn/wool, 1 = hard wood/acrylic)
    val strikePosition: Float = 0.36f,      // 0.08..0.50 (0.50 = center fundamental, 0.15 = edge overtones)
    val resonatorMix: Float = 0.52f,        // 0..1 quarter-wave tube or calabash Helmholtz mix
    val resonatorQ: Float = 6.2f,           // 1.5..12.0 resonator sharpness
    val resonatorDetune: Float = 1.0f,      // 0.94..1.06 subtle resonator tuning offset
    val buzzAmount: Float = 0f,             // 0..1 Balafon mirliton spider-silk membrane buzz
    val buzzThreshold: Float = 0.14f,       // 0.04..0.45 amplitude threshold where mirliton stops buzzing
    val woodDamping: Float = 0.42f,         // 0..1 high-mode wooden decay damping
    val toneHz: Float = 8800f,
    val resonance: Float = 0.95f,
    val drive: Float = 0.10f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val articulation: MalletArticulation = MalletArticulation.SINGLE,
    val level: Float = 0.88f,
    val seed: Int = 404
) {
    fun validated(): MalletBarPatch = copy(
        fundamentalHz = fundamentalHz.bounded(261.63f, 55f, 3520f),
        decayMs = decayMs.bounded(420f, 24f, 1800f),
        malletHardness = malletHardness.bounded(0.32f, 0.05f, 1f),
        strikePosition = strikePosition.bounded(0.36f, 0.08f, 0.50f),
        resonatorMix = resonatorMix.bounded(0.52f, 0f, 1f),
        resonatorQ = resonatorQ.bounded(6.2f, 1.5f, 12f),
        resonatorDetune = resonatorDetune.bounded(1f, 0.94f, 1.06f),
        buzzAmount = buzzAmount.bounded(0f, 0f, 1f),
        buzzThreshold = buzzThreshold.bounded(0.14f, 0.04f, 0.45f),
        woodDamping = woodDamping.bounded(0.42f, 0.08f, 0.95f),
        toneHz = toneHz.bounded(8800f, 900f, 18000f),
        resonance = resonance.bounded(0.95f, 0.5f, 6f),
        drive = drive.bounded(0.10f, 0f, 1f),
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 404 else seed
    )
}

/**
 * Pure Kotlin Physical-Modeling Mallet Synthesizer (`[MLT]`):
 * Marimba (`1:4:10`), Xylophone (`1:3:6`), and West African Balafon (`1:3.82:7.55` + mirliton buzz).
 *
 * Uses a private session class with small helper methods to stay 100% immune to Android ART DEX register pressure.
 */
object MalletBarSynth {
    const val TAB = 28
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    // Authentic arch-undercut bar eigenmode ratios per instrument
    private val MARIMBA_RATIOS = doubleArrayOf(1.000, 3.998, 9.96, 17.55, 26.8, 37.4)
    private val XYLOPHONE_RATIOS = doubleArrayOf(1.000, 3.004, 6.08, 10.65, 16.4, 23.2)
    private val BALAFON_RATIOS = doubleArrayOf(1.000, 3.820, 7.55, 12.90, 19.8, 28.1)

    private val MARIMBA_WEIGHTS = doubleArrayOf(1.00, 0.50, 0.21, 0.090, 0.040, 0.018)
    private val XYLOPHONE_WEIGHTS = doubleArrayOf(1.00, 0.98, 0.50, 0.25, 0.125, 0.058)
    private val BALAFON_WEIGHTS = doubleArrayOf(1.00, 0.60, 0.29, 0.135, 0.060, 0.026)

    fun resolveGenre(genre: MalletGenre, random: Random = Random.Default): MalletGenre {
        if (genre != MalletGenre.ANY) return genre
        val concrete = MalletGenre.entries.filter { it != MalletGenre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun render(patch: MalletBarPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return ShortArray(SAMPLE_RATE / 10)
        return MalletBarSession(p, velocity, checked).execute()
    }

    fun generateRandomMalletKit(
        genre: MalletGenre = MalletGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val rootPitchClass = Math.floorMod(rootNote, 12)
        val baseMidi = when (targetGenre) {
            MalletGenre.BASS_MARIMBA -> 36 + rootPitchClass          // C2..
            MalletGenre.CONCERT_MARIMBA, MalletGenre.TROPICAL_MARIMBA -> 48 + rootPitchClass // C3..
            MalletGenre.MANDE_BALAFON, MalletGenre.DRY_BALAFON -> 50 + rootPitchClass        // D3..
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.VINTAGE_XYLO -> 65 + rootPitchClass // F4.. authentic concert xylophone register
            MalletGenre.MALLET_ENSEMBLE -> 48 + rootPitchClass       // C3.. across bass/mid/high
            MalletGenre.ANY -> 48 + rootPitchClass
        }
        val maxMidi = when (targetGenre) {
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.VINTAGE_XYLO -> 96 // C7 authentic xylophone top
            MalletGenre.BASS_MARIMBA -> 84
            else -> 91 // G6 authentic concert marimba / balafon range
        }
        val minMidi = when (targetGenre) {
            MalletGenre.BASS_MARIMBA -> 36
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.VINTAGE_XYLO -> 53 // F3 floor on wide pentatonic
            else -> 43
        }
        val notes = generateMalletNotes(scale, baseMidi, minMidi, maxMidi)
        val vintage = if (targetGenre == MalletGenre.VINTAGE_XYLO) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT

        // Shared kit character jitter so all 16 bars belong to the same physical instrument
        val kitHardnessOffset = random.nextDouble(-0.04, 0.04).toFloat()
        val kitDecayScale = random.nextDouble(0.92, 1.08).toFloat()
        val kitBuzzOffset = random.nextDouble(-0.05, 0.07).toFloat()

        val pads = List(16) { idx ->
            checked()
            val midi = notes[idx].coerceIn(36, 96)
            val hz = Sub808Synth.noteToHz(midi).toFloat()
            val regNorm = (idx / 15.0f).coerceIn(0f, 1f) // 0 = lowest bar, 1 = highest bar
            val instrument = when (targetGenre) {
                MalletGenre.CONCERT_MARIMBA, MalletGenre.BASS_MARIMBA, MalletGenre.TROPICAL_MARIMBA -> MalletInstrument.MARIMBA
                MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.VINTAGE_XYLO -> MalletInstrument.XYLOPHONE
                MalletGenre.MANDE_BALAFON, MalletGenre.DRY_BALAFON -> MalletInstrument.BALAFON
                MalletGenre.MALLET_ENSEMBLE -> when {
                    idx < 5 -> MalletInstrument.MARIMBA
                    idx < 11 -> MalletInstrument.BALAFON
                    else -> MalletInstrument.XYLOPHONE
                }
                MalletGenre.ANY -> MalletInstrument.MARIMBA
            }
            // Lower wooden bars naturally ring longer than short high bars
            val registerDecay = 1.24f - 0.56f * regNorm
            val patch = when (instrument) {
                MalletInstrument.MARIMBA -> {
                    val isBass = targetGenre == MalletGenre.BASS_MARIMBA || (targetGenre == MalletGenre.MALLET_ENSEMBLE && idx < 5)
                    val isTrop = targetGenre == MalletGenre.TROPICAL_MARIMBA
                    val tropChirmia = if (isTrop) ((0.18f - regNorm * 0.09f) + random.nextDouble(-0.02, 0.02).toFloat()).coerceIn(0.05f, 0.22f) else 0f
                    MalletBarPatch(
                        instrument = MalletInstrument.MARIMBA,
                        fundamentalHz = hz,
                        decayMs = ((if (isBass) 215f else if (isTrop) 115f else 155f) * registerDecay * kitDecayScale),
                        malletHardness = ((if (isBass) 0.24f else if (isTrop) 0.54f else 0.36f) + regNorm * 0.14f + kitHardnessOffset),
                        strikePosition = (0.40f - regNorm * 0.09f + random.nextDouble(-0.02, 0.02).toFloat()),
                        resonatorMix = (if (isBass) 0.52f else if (isTrop) 0.34f else 0.42f) - regNorm * 0.12f,
                        resonatorQ = (if (isBass) 5.0f else if (isTrop) 3.5f else 4.3f) - regNorm * 0.9f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.0035, 0.0035).toFloat(),
                        buzzAmount = tropChirmia,
                        buzzThreshold = 0.17f,
                        woodDamping = (if (isTrop) 0.26f else if (isBass) 0.36f else 0.30f) + random.nextDouble(-0.03, 0.03).toFloat(),
                        toneHz = (if (isBass) 4600f else if (isTrop) 10400f else 7800f) + regNorm * 2600f,
                        resonance = if (isTrop) 1.02f else 0.88f,
                        drive = if (isTrop) 0.14f else 0.07f,
                        vintageMode = vintage,
                        level = if (isBass) 0.91f else 0.89f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
                MalletInstrument.XYLOPHONE -> {
                    val isLofi = targetGenre == MalletGenre.VINTAGE_XYLO
                    MalletBarPatch(
                        instrument = MalletInstrument.XYLOPHONE,
                        fundamentalHz = hz,
                        decayMs = ((if (isLofi) 62f else 52f) * registerDecay * kitDecayScale),
                        malletHardness = ((if (isLofi) 0.80f else 0.90f) + regNorm * 0.08f + kitHardnessOffset),
                        strikePosition = (0.28f - regNorm * 0.07f + random.nextDouble(-0.02, 0.02).toFloat()),
                        resonatorMix = (0.18f - regNorm * 0.07f).coerceAtLeast(0.08f),
                        resonatorQ = 2.2f - regNorm * 0.4f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.005, 0.005).toFloat(),
                        buzzAmount = 0f,
                        woodDamping = 0.20f + random.nextDouble(-0.03, 0.03).toFloat(),
                        toneHz = (if (isLofi) 8200f else 13800f) + regNorm * 2600f,
                        resonance = 1.12f,
                        drive = if (isLofi) 0.24f else 0.09f,
                        driveCharacter = if (isLofi) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                        vintageMode = vintage,
                        level = 0.89f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
                MalletInstrument.BALAFON -> {
                    val isDry = targetGenre == MalletGenre.DRY_BALAFON
                    // Larger low/mid calabashes carry richer mirliton buzz; small high gourds bark drier
                    val baseBuzz = (if (isDry) 0.28f else 0.72f) * (1.12f - 0.28f * regNorm)
                    MalletBarPatch(
                        instrument = MalletInstrument.BALAFON,
                        fundamentalHz = hz,
                        decayMs = ((if (isDry) 76f else 98f) * registerDecay * kitDecayScale),
                        malletHardness = ((if (isDry) 0.70f else 0.64f) + regNorm * 0.12f + kitHardnessOffset),
                        strikePosition = (0.31f - regNorm * 0.08f + random.nextDouble(-0.03, 0.03).toFloat()),
                        resonatorMix = (if (isDry) 0.28f else 0.38f) - regNorm * 0.10f,
                        resonatorQ = 3.0f - regNorm * 0.5f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.016, 0.016).toFloat(),
                        buzzAmount = (baseBuzz + kitBuzzOffset + random.nextDouble(-0.05, 0.05).toFloat()).coerceIn(0.14f, 0.95f),
                        buzzThreshold = if (isDry) 0.18f else 0.09f,
                        woodDamping = 0.28f + random.nextDouble(-0.04, 0.04).toFloat(),
                        toneHz = (if (isDry) 9000f else 10800f) + regNorm * 2200f,
                        resonance = 1.05f,
                        drive = 0.13f,
                        vintageMode = vintage,
                        level = 0.90f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
            }.validated()
            val noteLabel = Sub808Synth.noteName(midi)
            val padName = "${instrument.shortLabel} $noteLabel"
            KitPad(idx, padName, ShortArray(0), muteGroup = 0, malletPatch = patch)
        }

        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) {
                pad.copy(pcm = render(pad.malletPatch!!, checkCancelled = checked))
            } else {
                pad
            }
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        return if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
    }

    /**
     * Generates 16 strictly ascending scale notes across the instrument's full concert range (`minMidi..maxMidi`),
     * shifting `baseMidi` down by full octaves when needed (e.g. pentatonic scales on Xylophone) so top pads
     * never collapse onto repeated clamped notes.
     */
    private fun generateMalletNotes(scale: MusicalScale, baseMidi: Int, minMidi: Int, maxMidi: Int): List<Int> {
        val iv = scale.intervals
        val count = 16
        val topOct = (count - 1) / iv.size
        val topStep = (count - 1) % iv.size
        val topSpan = topOct * 12 + iv[topStep]
        var start = baseMidi
        while (start + topSpan > maxMidi && start - 12 >= minMidi) {
            start -= 12
        }
        return List(count) { idx ->
            val oct = idx / iv.size
            val step = idx % iv.size
            (start + oct * 12 + iv[step]).coerceIn(36, 96)
        }
    }

    private class MalletBarSession(
        private val p: MalletBarPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val oversample = 2
        private val renderRate = SAMPLE_RATE * oversample
        private val dt = 1.0 / renderRate
        private val rng = FastAudioRng(p.seed.toLong() * 2654435761L xor 0x517CC1B727220A95L)
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velGain = 0.30 + 0.70 * dynamic.pow(1.2)
        private val effHardness = (p.malletHardness * (0.68 + 0.32 * dynamic)).coerceIn(0.05, 1.0)

        private val isDead = p.articulation == MalletArticulation.DEAD_STROKE
        private val isRoll = p.articulation == MalletArticulation.ROLL
        private val baseDecaySec = (p.decayMs * 0.001) * (if (isDead) 0.22 else 1.0)
        // 4-strike human L/R alternating roll with subtle micro-timing jitter
        private val rollTick1 = if (isRoll) ((0.050 + rng.nextSignedDouble() * 0.003) * renderRate).roundToInt() else -1
        private val rollTick2 = if (isRoll) ((0.100 + rng.nextSignedDouble() * 0.004) * renderRate).roundToInt() else -1
        private val rollTick3 = if (isRoll) ((0.152 + rng.nextSignedDouble() * 0.004) * renderRate).roundToInt() else -1
        private val lastStrikeSec = if (isRoll) 0.160 else 0.0

        private val tail = PercussionRenderTail(
            rate = SAMPLE_RATE,
            decaySeconds = baseDecaySec.coerceAtLeast(0.03),
            lastStrikeSeconds = lastStrikeSec,
            maximumSeconds = 6.0
        )

        private val baseRatios = when (p.instrument) {
            MalletInstrument.MARIMBA -> MARIMBA_RATIOS
            MalletInstrument.XYLOPHONE -> XYLOPHONE_RATIOS
            MalletInstrument.BALAFON -> BALAFON_RATIOS
        }
        private val baseWeights = when (p.instrument) {
            MalletInstrument.MARIMBA -> MARIMBA_WEIGHTS
            MalletInstrument.XYLOPHONE -> XYLOPHONE_WEIGHTS
            MalletInstrument.BALAFON -> BALAFON_WEIGHTS
        }

        private val modeCount = baseRatios.size
        private val modeInc = DoubleArray(modeCount)
        private val modeWeight = DoubleArray(modeCount)
        private val modeDecayStep = DoubleArray(modeCount)
        private val modeEnv = DoubleArray(modeCount) { if (isRoll) 0.56 else 1.0 }
        private val modePhase = DoubleArray(modeCount)
        private var lastFundOut = 0.0

        // Pitch-aware register norm (0 = deep bass bar C2, 1 = soprano bar C6+)
        private val pitchNorm = ((kotlin.math.ln(p.fundamentalHz.toDouble() / 65.41) / kotlin.math.ln(16.0))).coerceIn(0.0, 1.0)

        // Subtle sympathetic cord/wood-grain companion on fundamental (bass marimba & balafon warmth)
        private val useSympathetic = p.instrument != MalletInstrument.XYLOPHONE && !isDead
        private val sympInc = (p.fundamentalHz * (1.0 + if (p.instrument == MalletInstrument.BALAFON) 0.0016 else 0.0009)) / renderRate
        private var sympPhase = 0.0
        private val sympMix = when (p.instrument) {
            MalletInstrument.MARIMBA -> 0.12 - 0.07 * pitchNorm
            MalletInstrument.BALAFON -> 0.14 - 0.05 * pitchNorm
            MalletInstrument.XYLOPHONE -> 0.0
        }

        // Fast-decaying off-center torsional wood mode (~2.2-2.6x f0): gives authentic struck-wood clunk without polluting sustain
        private val offCenter = ((0.50 - p.strikePosition.toDouble()) / 0.42).coerceIn(0.0, 1.0)
        private val torsionRatio = when (p.instrument) {
            MalletInstrument.MARIMBA -> 2.42 + rng.nextSignedDouble() * 0.05
            MalletInstrument.XYLOPHONE -> 2.18 + rng.nextSignedDouble() * 0.04
            MalletInstrument.BALAFON -> 2.34 + rng.nextSignedDouble() * 0.08
        }
        private val torsionHz = (p.fundamentalHz * torsionRatio).coerceAtMost(14500.0)
        private val torsionInc = torsionHz / renderRate
        private var torsionPhase = 0.0
        private var torsionEnv = if (isRoll) 0.55 else 1.0
        private val torsionDecayStep = exp(-dt / (baseDecaySec * 0.14).coerceIn(0.005, 0.024))
        private val torsionWeight = (0.06 + 0.19 * offCenter) * (0.45 + 0.65 * effHardness) * ((18000.0 - torsionHz) / 3500.0).coerceIn(0.0, 1.0)

        // Two-stage struck-wood kinetic attack envelope: gives authentic fast woody impact drop before tube sustain
        private var strikeBoostEnv = if (isRoll) 0.55 else 1.0
        private val strikeBoostStep = exp(-dt / when (p.instrument) {
            MalletInstrument.XYLOPHONE -> 0.015
            MalletInstrument.BALAFON -> 0.024
            MalletInstrument.MARIMBA -> 0.030
        })
        private val strikeBoostAmt = when (p.instrument) {
            MalletInstrument.XYLOPHONE -> 0.94
            MalletInstrument.BALAFON -> 0.82
            MalletInstrument.MARIMBA -> 0.62 + 0.28 * effHardness
        }

        // Physical Hertzian mallet-bar contact duration T_c (scales shorter on small high bars, longer on massive bass bars)
        private val barMassScale = (1.18 - 0.34 * pitchNorm)
        private val contactDurSec = (0.0042 * barMassScale * exp(-2.25 * effHardness)).coerceIn(0.00040, 0.0048)
        private val invContactDurSec = 1.0 / contactDurSec
        // Dimensionless derivative normalizer (T_c * fs): makes d(hertz)/du peak at ~±1.77 regardless of T_c or sample rate
        private val hertzDerivNorm = contactDurSec * renderRate

        // Dual-formant zero-DC wooden impact exciter: woody body "thock" + crisp mallet-head clack
        private val thockHz = when (p.instrument) {
            MalletInstrument.MARIMBA -> (340.0 + p.fundamentalHz * 0.75 + effHardness * 520.0).coerceIn(300.0, 1650.0)
            MalletInstrument.XYLOPHONE -> (1350.0 + p.fundamentalHz * 0.95 + effHardness * 1150.0).coerceIn(1150.0, 4200.0)
            MalletInstrument.BALAFON -> (720.0 + p.fundamentalHz * 0.85 + effHardness * 740.0).coerceIn(580.0, 2600.0)
        }
        private val thockSvf = ResonantSvf(thockHz, 1.85 + 0.85 * effHardness, renderRate)
        private val clickSvf = ResonantSvf(
            (p.fundamentalHz * (2.6 + 3.8 * effHardness) + 950.0).coerceIn(1400.0, 11000.0),
            2.1 + 2.2 * effHardness,
            renderRate
        )
        private val clickStep = exp(-dt / (0.0056 - effHardness * 0.0036).coerceIn(0.0014, 0.0058))
        private var clickEnv = 1.0
        private var prevHertz = 0.0
        private var impactAgeSec = 0.0
        private var rollHandBright = 1.0

        // Impact stiffness pitch chirp (hard mallet briefly sharpens bar on impact; bass yarn bars stay rock-solid)
        private val impactPitchSemi = (0.02 + 0.17 * effHardness) * (0.65 + 0.35 * pitchNorm) * dynamic
        private val impactPitchStep = exp(-dt / (0.0045 + (1.0 - effHardness) * 0.0040))
        private var impactPitchEnv = 1.0

        // Acoustic resonator: quarter-wave tube (Marimba/Xylo) or Helmholtz calabash gourd (Balafon)
        private val effResMix = p.resonatorMix * (if (isDead) 0.38 else 1.0)
        // Compensates in-phase (0 deg) SVF fundamental sum so sweeping RES trades dry wood vs tube cleanly
        private val dryFundComp = 1.0 / (1.0 + effResMix * 0.38)
        private val resonatorHz = (p.fundamentalHz.toDouble() * p.resonatorDetune.toDouble()).coerceIn(45.0, 4200.0)
        private val resonatorSvf = if (effResMix > 0.001) {
            ResonantSvf(resonatorHz, p.resonatorQ.toDouble(), renderRate)
        } else null
        // Secondary air-column / gourd-shell formant:
        // - Marimba: closed-open quarter-wave 3rd harmonic (~2.96*f0) warm tube bloom
        // - Xylophone: short tube 3rd harmonic reinforcement
        // - Balafon: earthy hollow calabash shell formant (~520-1150 Hz)
        private val secondaryResHz = when (p.instrument) {
            MalletInstrument.BALAFON -> (540.0 + p.fundamentalHz * 0.45).coerceIn(480.0, 1150.0)
            MalletInstrument.MARIMBA -> (resonatorHz * 2.96).coerceIn(180.0, 6200.0)
            MalletInstrument.XYLOPHONE -> (resonatorHz * 2.98).coerceIn(320.0, 9500.0)
        }
        private val secondaryResQ = when (p.instrument) {
            MalletInstrument.BALAFON -> 2.1
            MalletInstrument.MARIMBA -> (p.resonatorQ * 0.45).coerceIn(1.6, 3.8)
            MalletInstrument.XYLOPHONE -> 1.9
        }
        private val secondaryResSvf = if (effResMix > 0.001) {
            ResonantSvf(secondaryResHz, secondaryResQ, renderRate)
        } else null
        private val secondaryResGain = when (p.instrument) {
            MalletInstrument.BALAFON -> 0.34
            MalletInstrument.MARIMBA -> 0.16
            MalletInstrument.XYLOPHONE -> 0.28
        }
        // Gentle resonator build-up on mid/high bars (low-f0 SVF already has natural Q/(pi*f0) acoustic bloom)
        private var resBloomEnv = if (p.instrument == MalletInstrument.XYLOPHONE) 0.92 else (0.82 - 0.28 * pitchNorm)
        private val resBloomAlpha = 1.0 - exp(-dt / when (p.instrument) {
            MalletInstrument.MARIMBA -> 0.0075
            MalletInstrument.BALAFON -> 0.0055
            MalletInstrument.XYLOPHONE -> 0.0024
        })

        // Authentic Balafon mirliton buzz membrane: pitch-locked calabash reed/kazoo comb (2f0..6f0) + subtle silk flutter
        private val useBuzz = p.buzzAmount > 0.005f
        private val buzzBodyBpf = if (useBuzz) ResonantSvf((780.0 + p.fundamentalHz * 1.45).coerceIn(680.0, 2250.0), 1.95, renderRate) else null
        private val buzzAirBpf = if (useBuzz) ResonantSvf((1950.0 + p.fundamentalHz * 1.65).coerceIn(1650.0, 3800.0), 1.40, renderRate) else null
        private var buzzEnvTrack = 0.0
        private val buzzAtkAlpha = 1.0 - exp(-dt / 0.0020)
        private val buzzRelAlpha = 1.0 - exp(-dt / 0.020)
        private var buzzNoiseLp = 0.0
        private val buzzNoiseAlpha = 1.0 - exp(-TWO_PI * 3200.0 / renderRate)
        private var buzzFlutter = 0.0
        private val buzzFlutterAlpha = 1.0 - exp(-TWO_PI * 34.0 / renderRate)

        // Subtle 3-tap acoustic wood-frame early reflection halo (tailored per instrument body & bar register)
        private val frameScale = when (p.instrument) {
            MalletInstrument.BALAFON -> 0.84
            MalletInstrument.XYLOPHONE -> 0.90
            MalletInstrument.MARIMBA -> 1.06
        } * (0.94 + 0.12 * (1.0 - pitchNorm))
        private val roomTap1 = (0.0031 * frameScale * renderRate).roundToInt().coerceAtLeast(16)
        private val roomTap2 = (0.0064 * frameScale * renderRate).roundToInt().coerceAtLeast(roomTap1 + 8)
        private val roomTap3 = (0.0108 * frameScale * renderRate).roundToInt().coerceAtLeast(roomTap2 + 8)
        private val roomBuf = DoubleArray(roomTap3 + 8)
        private var roomIdx = 0
        private var roomLp = 0.0
        private val roomLpAlpha = 1.0 - exp(-TWO_PI * (when (p.instrument) {
            MalletInstrument.MARIMBA -> 4200.0
            MalletInstrument.BALAFON -> 3600.0
            MalletInstrument.XYLOPHONE -> 5600.0
        }) / renderRate)
        private val roomMix = if (isDead) 0.032 else when (p.instrument) {
            MalletInstrument.MARIMBA -> 0.115
            MalletInstrument.BALAFON -> 0.10
            MalletInstrument.XYLOPHONE -> 0.078
        }

        // Subtle warm wood-body saturation amount (gives organic rosewood/gourd cohesion on loud hits)
        private val woodWarmth = when (p.instrument) {
            MalletInstrument.MARIMBA -> 0.22 + 0.18 * (1.0 - pitchNorm)
            MalletInstrument.BALAFON -> 0.28 + 0.16 * effHardness
            MalletInstrument.XYLOPHONE -> 0.14 + 0.16 * effHardness
        }

        // Lightweight 1-pole DC blocker (~18 Hz) to guarantee zero DC from asymmetric mirliton/transients
        private var dcPrevIn = 0.0
        private var dcPrevOut = 0.0
        private val dcR = exp(-TWO_PI * 18.0 / renderRate)

        private val toneSvf = ResonantSvf((p.toneHz * (0.74 + 0.26 * dynamic)).coerceIn(700.0, 18000.0), p.resonance.toDouble(), renderRate)
        private val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = p.fundamentalHz < 130f,
            applyVintageQuantize = true
        )

        init {
            val detuneSpread = when (p.instrument) {
                MalletInstrument.BALAFON -> 0.0095
                MalletInstrument.XYLOPHONE -> 0.0028
                MalletInstrument.MARIMBA -> 0.0016
            }
            var weightSqSum = 0.0
            for (m in 0 until modeCount) {
                val jitter = if (m == 0) 1.0 else 1.0 + rng.nextSignedDouble() * detuneSpread
                val modeHz = p.fundamentalHz * baseRatios[m] * jitter
                modeInc[m] = modeHz / renderRate
                // Chaigne-Doutaut Hertzian contact spectral rolloff: soft mallets low-pass upper modes, hard mallets ring them brightly
                val fcProduct = modeHz * contactDurSec
                val hertzRolloff = if (m == 0) 1.0 else exp(-0.14 * fcProduct * fcProduct).coerceIn(0.08, 1.0)
                val malletTilt = if (m == 0) 1.0 else (0.36 + 0.86 * effHardness).pow(m * 0.40) * hertzRolloff
                val modalShape = sin(PI * p.strikePosition * (m + 1))
                val spatial = if (m == 0) 1.0 else (0.32 + 0.68 * abs(modalShape))
                val nyqAtten = ((20500.0 - modeHz) / 3000.0).coerceIn(0.0, 1.0)
                val w = baseWeights[m] * malletTilt * spatial * nyqAtten
                modeWeight[m] = w
                weightSqSum += w * w
                // Viscoelastic wood internal friction: Xylophone lets 3x/6x ring crisply; Marimba damps upper modes warmly
                val dampExp = when (p.instrument) {
                    MalletInstrument.XYLOPHONE -> 1.00
                    MalletInstrument.BALAFON -> 1.18
                    MalletInstrument.MARIMBA -> 1.28
                }
                val dampMult = 1.0 + (m.toDouble().pow(dampExp)) * (0.55 + 2.05 * p.woodDamping) * (if (isDead) 1.55 else 1.0)
                val modeTau = (baseDecaySec / dampMult).coerceAtLeast(0.0032)
                modeDecayStep[m] = exp(-dt / modeTau)
                // Struck-bar zero-displacement physics: modes launch coherently from 0 (or 0.5 for inverted lobe)
                val basePh = if (m == 0 || modalShape >= 0.0) 0.0 else 0.5
                val microDisp = if (m == 0) 0.0 else rng.nextSignedDouble() * 0.012
                modePhase[m] = (basePh + microDisp + 1.0) % 1.0
            }
            val norm = if (weightSqSum > 1e-6) 0.68 / kotlin.math.sqrt(weightSqSum) else 0.68
            for (m in 0 until modeCount) modeWeight[m] *= norm
            // Keep perceived loudness balanced when resonator adds in-phase fundamental reinforcement
            modeWeight[0] *= dryFundComp
        }

        private fun checkRollStrike(tick: Int) {
            if (!isRoll) return
            val strength = when (tick) {
                rollTick1 -> { rollHandBright = 0.91; 0.74 }
                rollTick2 -> { rollHandBright = 1.07; 0.90 }
                rollTick3 -> { rollHandBright = 0.98; 1.06 }
                else -> return
            }
            for (m in 0 until modeCount) {
                val modeBoost = if (m == 0) 1.0 else rollHandBright / (1.0 + m * 0.16)
                modeEnv[m] = (modeEnv[m] * 0.42 + strength * modeBoost).coerceAtMost(1.32)
            }
            strikeBoostEnv = (strikeBoostEnv * 0.25 + strength * 0.95).coerceAtMost(1.2)
            clickEnv = (clickEnv * 0.3 + strength * 0.92 * rollHandBright).coerceAtMost(1.25)
            torsionEnv = (torsionEnv * 0.25 + strength * rollHandBright).coerceAtMost(1.25)
            resBloomEnv = (resBloomEnv * 0.65).coerceAtLeast(0.45)
            impactPitchEnv = 0.88
            impactAgeSec = 0.0
            prevHertz = 0.0
        }

        private fun stepModes(): Double {
            val pitchMult = if (impactPitchEnv > 1e-5) {
                val pm = 1.0 + impactPitchSemi * 0.05946 * impactPitchEnv
                impactPitchEnv *= impactPitchStep
                pm
            } else 1.0
            // Fundamental stays locked to concert pitch; upper flexural modes carry the brief impact tension chirp
            val fundPitchMult = 1.0 + (pitchMult - 1.0) * 0.35
            val kineticMult = 1.0 + strikeBoostAmt * strikeBoostEnv
            strikeBoostEnv *= strikeBoostStep
            var fundOut = 0.0
            var totalOut = 0.0
            for (m in 0 until modeCount) {
                val env = modeEnv[m]
                if (env <= 1e-6 || modeWeight[m] <= 1e-6) continue
                val incMult = if (m == 0) fundPitchMult else pitchMult
                var ph = modePhase[m] + modeInc[m] * incMult
                if (ph >= 1.0) ph -= floor(ph)
                modePhase[m] = ph
                val s = SynthAudioCommon.fastSinNorm(ph) * modeWeight[m] * env * (if (m == 0) (1.0 + strikeBoostAmt * 0.68 * strikeBoostEnv) else kineticMult)
                if (m == 0) fundOut = s
                totalOut += s
                modeEnv[m] = env * modeDecayStep[m]
            }
            if (useSympathetic && modeEnv[0] > 1e-6) {
                var sp = sympPhase + sympInc * fundPitchMult
                if (sp >= 1.0) sp -= floor(sp)
                sympPhase = sp
                val symp = SynthAudioCommon.fastSinNorm(sp) * modeWeight[0] * modeEnv[0] * sympMix
                fundOut += symp * 0.6
                totalOut += symp
            }
            if (torsionEnv > 1e-5 && torsionWeight > 1e-5) {
                var tp = torsionPhase + torsionInc * pitchMult
                if (tp >= 1.0) tp -= floor(tp)
                torsionPhase = tp
                totalOut += SynthAudioCommon.fastSinNorm(tp) * torsionWeight * torsionEnv * kineticMult
                torsionEnv *= torsionDecayStep
            }
            lastFundOut = fundOut
            return totalOut
        }

        private fun stepMalletContact(): Double {
            // Sample-rate-normalized differentiated Hertzian contact force (zero-DC bipolar impulse, peak ~±1.77)
            val hertz = if (impactAgeSec < contactDurSec) {
                val u = impactAgeSec * invContactDurSec
                val arch = sin(PI * u)
                arch * kotlin.math.sqrt(arch.coerceAtLeast(0.0))
            } else 0.0
            val dhertz = (hertz - prevHertz) * hertzDerivNorm
            prevHertz = hertz
            impactAgeSec += dt
            val thockDrive = dhertz * (0.28 + 0.42 * effHardness) * (if (isDead) 1.38 else 1.0) +
                (if (clickEnv > 1e-4) rng.nextSignedDouble() * clickEnv * (0.14 + 0.18 * effHardness) else 0.0)
            val thock = thockSvf.processBandPass(thockDrive)
            val clickNoise = if (clickEnv > 1e-5) {
                val clickScale = 0.05 + 0.85 * effHardness.pow(1.45)
                val n = clickSvf.processBandPass(rng.nextSignedDouble()) * clickEnv * clickScale * rollHandBright
                clickEnv *= clickStep
                n
            } else 0.0
            return thock * (0.88 + 0.62 * effHardness) + clickNoise
        }

        private fun stepResonator(fundOut: Double, modesOut: Double, contact: Double): Double {
            if (resonatorSvf == null) return 0.0
            resBloomEnv += resBloomAlpha * (1.0 - resBloomEnv)
            // High soprano bars (> C5) radiate directly into air and couple progressively less to small tubes
            val registerGain = (1.12 - 0.55 * pitchNorm * pitchNorm).coerceIn(0.42, 1.12)
            val primary = resonatorSvf.processBandPass(fundOut + contact * 0.22)
            // Secondary resonator catches actual upper bar modes (3x on Xylo/Marimba, gourd shell formant on Balafon)
            val secondary = secondaryResSvf?.processBandPass(modesOut * 0.78 + contact * 0.36) ?: 0.0
            // Subtle air-column compression on loud strikes prevents sterile linear tube ringing
            val tubeSum = FastDspMath.fastTanh((primary + secondary * secondaryResGain) * 1.18) * 0.85
            return tubeSum * resBloomEnv * effResMix * registerGain * 0.72
        }

        private fun stepMirlitonBuzz(fundOut: Double, resonatorOut: Double): Double {
            if (!useBuzz) return 0.0
            // Real mirliton membrane is driven by acoustic air pressure inside the calabash gourd + bar fundamental
            val pressure = resonatorOut * 0.90 + fundOut * 0.80
            val absP = abs(pressure)
            val alpha = if (absP > buzzEnvTrack) buzzAtkAlpha else buzzRelAlpha
            buzzEnvTrack += alpha * (absP - buzzEnvTrack)
            val normTrack = buzzEnvTrack * 2.4
            val thresh = p.buzzThreshold * 0.52
            val rawGate = ((normTrack - thresh) / (thresh * 1.15 + 0.055)).coerceIn(0.0, 1.0)
            if (rawGate <= 1e-4) return 0.0
            // Slow organic membrane flutter modulates unilateral wax-rim stopper contact (pitch-locked kazoo buzz)
            buzzFlutter += buzzFlutterAlpha * (rng.nextSignedDouble() - buzzFlutter)
            buzzNoiseLp += buzzNoiseAlpha * (rng.nextSignedDouble() - buzzNoiseLp)
            // Smooth near-threshold membrane chatter: normalized LP flutter crossfades organically as gourd pressure drops
            val edgeBlend = ((0.45 - rawGate) / 0.45).coerceIn(0.0, 1.0)
            val normFlutter = (buzzFlutter * 18.0).coerceIn(-1.0, 1.0)
            val edgeChatter = (1.0 - edgeBlend * (0.18 - 0.16 * normFlutter)).coerceIn(0.55, 1.08)
            val gate = rawGate.pow(1.55) * edgeChatter
            val rimGap = 0.018 + buzzFlutter * 0.012
            val posSnap = max(0.0, pressure - rimGap)
            val negSnap = max(0.0, -pressure - rimGap * 2.4)
            // Asymmetric unilateral reed snap generates pitch-synchronous 2f0..6f0 harmonics with minimal hiss
            val contactWave = posSnap - 0.32 * negSnap + 0.55 * (posSnap * posSnap * 5.0)
            val driveGain = 9.5 + p.buzzAmount * 16.0
            val buzzHarm = FastDspMath.fastTanh(contactWave * driveGain)
            val rattle = buzzHarm * (0.94 + 0.14 * buzzFlutter) + buzzNoiseLp * absP * 0.14
            val body = buzzBodyBpf!!.processBandPass(rattle)
            val air = buzzAirBpf!!.processBandPass(rattle)
            return (body * 0.82 + air * 0.18) * gate * p.buzzAmount * 1.65
        }

        private fun applyWoodRoom(dry: Double): Double {
            val len = roomBuf.size
            var t1 = roomIdx - roomTap1; if (t1 < 0) t1 += len
            var t2 = roomIdx - roomTap2; if (t2 < 0) t2 += len
            var t3 = roomIdx - roomTap3; if (t3 < 0) t3 += len
            val er = roomBuf[t1] * 0.50 - roomBuf[t2] * 0.34 + roomBuf[t3] * 0.20
            roomLp += roomLpAlpha * (er - roomLp)
            roomBuf[roomIdx] = dry
            if (++roomIdx == len) roomIdx = 0
            return dry + roomLp * roomMix
        }

        private fun blockDc(x: Double): Double {
            val y = x - dcPrevIn + dcR * dcPrevOut
            dcPrevIn = x
            dcPrevOut = y
            return y
        }

        fun execute(): ShortArray {
            val out = ShortArray(tail.maxFrames)
            var used = out.size
            val totalTicks = out.size * oversample
            // Soft yarn mallets swell smoothly (~1.8-2.6ms); hard xylophone mallets snap instantaneously (~0.25ms)
            val attackSec = (0.00025 + (1.0 - effHardness).pow(1.4) * 0.0022).coerceIn(0.00025, 0.0028)
            for (i in 0 until totalTicks) {
                if ((i and 1023) == 0) checked()
                checkRollStrike(i)
                val modesOut = stepModes()
                val fundOut = lastFundOut
                val contact = stepMalletContact()
                val resonator = stepResonator(fundOut, modesOut, contact)
                val mirliton = stepMirlitonBuzz(fundOut, resonator)
                val t = i * dt
                val onset = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t / attackSec))) else 1.0
                val raw = (modesOut + resonator + contact + mirliton) * onset
                // Subtle warm wood-body saturation (gain-compensated fast tanh) for rosewood/gourd cohesion
                val warm = raw * (1.0 - woodWarmth * 0.35) + FastDspMath.fastTanh(raw * (1.0 + woodWarmth * 0.85)) * (woodWarmth * 0.35)
                val dry = blockDc(warm)
                val withRoom = applyWoodRoom(dry)
                val filtered = toneSvf.process(withRoom)
                val frame = i ushr 1
                if (postChain.step(i, filtered, tail.fade(frame) * p.level * velGain)) {
                    out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, out[frame])) {
                        used = frame + 1
                        break
                    }
                }
            }
            checked()
            val result = tail.finish(out, used)
            checked()
            return result
        }
    }
}
