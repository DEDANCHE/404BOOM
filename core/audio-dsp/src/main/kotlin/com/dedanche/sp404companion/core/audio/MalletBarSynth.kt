package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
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
    BALAFON("BLF", "Balafon"),
    CELESTA("CEL", "Celesta"),
    KALIMBA("KAL", "Kalimba"),
    MUSIC_BOX("MUB", "Music Box"),
    VIBRAPHONE("VIB", "Vibraphone")
}

enum class MusicBoxProfile { STANDARD, ANTIQUE, BROKEN, TOY }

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
    ANY("Any Mallet Style (Wildcard)", "Any MLT", "Picks any mallet instrument style on each roll"),
    CONCERT_MARIMBA("Concert Rosewood Marimba", "Marimba", "Warm 1:4:10 arch-tuned rosewood bars, yarn mallets & deep tubes"),
    BASS_MARIMBA("Bass Marimba (Low)", "Bass Mrb", "Sub-register rosewood bars, soft wool mallets & long tube sustain"),
    LOFI_DUSTY_MARIMBA("Lo-Fi 12-Bit Marimba", "LoFi Mrb", "Dusty 12-bit sampled rosewood marimba with warm tube drive"),
    GUATEMALAN_CHIRMIA("Guatemalan Tela Marimba", "Guate Mrb", "Hormigo marimba de tecomates with organic tela membrane buzz"),
    MARIMBA_ROLLS("Concert Marimba Rolls", "Mrb Rolls", "Expressive 4-stroke yarn mallet rolls across 16 rosewood bars"),
    ORCHESTRAL_XYLOPHONE("Orchestral Xylophone", "Xylophone", "Crisp 1:3:6 dry wooden bars & hard mallet snap"),
    ORCHESTRAL_XYLO_ROLLS("Xylophone Treble Rolls", "Xylo Roll", "Fast 4-stroke hard-mallet xylophone tremolos across F4-C7"),
    JAZZ_RAGTIME_XYLO("1920s Ragtime Xylophone", "Rag Xylo", "Snappy vintage ebonite-mallet ragtime xylophone with warm tubes"),
    VINTAGE_XYLO("Vintage 12-Bit Xylophone", "LoFi Xylo", "Gritty 12-bit woody xylophone with warm tape drive"),
    DEAD_STROKE_XYLO("Dead-Stroke Xylophone", "Dead Xylo", "Tight muted dead-stroke rosewood xylophone percussive plucks"),
    MANDE_BALAFON("Mande Balafon (Mirliton)", "Balafon", "West African gourd balafon with organic mirliton membrane buzz"),
    GHANAIAN_GYIL("Ghanaian Bass Gyil", "Gyil Blf", "Deep resonant Dagara rosewood gyil with rich spider-silk buzz"),
    CHOPI_TIMBILA("Chopi Timbila (Mozambique)", "Timbila", "Hardwood Mozambican timbila with resonant gourds & vibrant buzz"),
    CASSETTE_BALAFON("12-Bit Tape Balafon", "Tape Blf", "Dusty 12-bit tube-driven Mande balafon for lo-fi & afro-psych beats"),
    AFRO_GROOVE_BALAFON("Afro Balafon Live Kit", "Afro Blf", "Single hits low/mid, dead-stroke plucks & accent rolls on top pads"),
    CEL_CONCERT("Celesta Concert", "CEL Concert", "Metal bars and felt hammer: concert"),
    CEL_SOFT("Celesta Soft", "CEL Soft", "Metal bars and felt hammer: soft"),
    CEL_BRIGHT("Celesta Bright", "CEL Bright", "Metal bars and felt hammer: bright"),
    CEL_DREAMY("Celesta Dreamy", "CEL Dreamy", "Metal bars and felt hammer: dreamy"),
    CEL_VINTAGE("Celesta Vintage", "CEL Vintage", "Metal bars and felt hammer: vintage"),
    KAL_CLASSIC("Kalimba Classic", "KAL Classic", "Clamped steel tines, warm mahogany box & thumb pluck"),
    KAL_WARM("Kalimba Warm", "KAL Warm", "Soft thumb-pad plucked tines & mellow wooden soundbox"),
    KAL_BRIGHT("Kalimba Bright", "KAL Bright", "Crisp fingernail pluck with sparkling 6x/17x cantilever shimmer"),
    KAL_DEEP("Kalimba Deep", "KAL Deep", "Low bass lamellophone tines with rich warm box resonance"),
    KAL_MBIRA("Mbira (Zimbabwe)", "Mbira", "Zimbabwean Nyamaropa mbira with bottle-cap & shell buzz"),
    MUB_CLASSIC("Music Box Classic", "MUB Classic", "Steel comb teeth, cedar box & delicate cylinder pin pluck"),
    MUB_ANTIQUE("Music Box Antique", "MUB Antique", "19th-century detuned steel comb with warm clockwork tick"),
    MUB_CRYSTAL("Music Box Crystal", "MUB Crystal", "Pure crystalline steel comb with sparkling 6x/17x overtones"),
    MUB_DARK("Music Box Dark", "MUB Dark", "Closed-lid dark mahogany music box with mellow tone"),
    MUB_BROKEN("Music Box Broken", "MUB Broken", "Warped 12-bit detuned comb teeth & worn mechanical escapement"),
    VIB_CONCERT("Vibraphone Concert", "VIB Concert", "Aluminum 1:4:10 bars, cord mallets & slow motorized tube tremolo"),
    VIB_JAZZ("Jazz Ballad Vibraphone", "VIB Jazz", "Lush 1950s Milt Jackson slow-motor vibraphone with warm wool mallets"),
    VIB_SOUL("Neo-Soul Vibraphone", "VIB Soul", "Tape-warmed fast-motor vibraphone for R&B, lo-fi & house chords"),
    VIB_MOTOR_OFF("Motor-Off Vibraphone", "VIB Pure", "Motorless aluminum bar sustain for modern jazz & ambient voicings"),
    VIB_DARK("Dark Wool Vibraphone", "VIB Dark", "Ultra-soft wool mallets, dark filtered aluminum & slow dreamy paddles")
}

val MalletGenre.instrument: MalletInstrument?
    get() = when (this) {
        MalletGenre.ANY -> null
        MalletGenre.CONCERT_MARIMBA, MalletGenre.BASS_MARIMBA,
        MalletGenre.LOFI_DUSTY_MARIMBA, MalletGenre.GUATEMALAN_CHIRMIA,
        MalletGenre.MARIMBA_ROLLS -> MalletInstrument.MARIMBA
        MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.ORCHESTRAL_XYLO_ROLLS,
        MalletGenre.JAZZ_RAGTIME_XYLO, MalletGenre.VINTAGE_XYLO,
        MalletGenre.DEAD_STROKE_XYLO -> MalletInstrument.XYLOPHONE
        MalletGenre.MANDE_BALAFON, MalletGenre.GHANAIAN_GYIL, MalletGenre.CHOPI_TIMBILA,
        MalletGenre.CASSETTE_BALAFON, MalletGenre.AFRO_GROOVE_BALAFON -> MalletInstrument.BALAFON
        MalletGenre.CEL_CONCERT, MalletGenre.CEL_SOFT, MalletGenre.CEL_BRIGHT,
        MalletGenre.CEL_DREAMY, MalletGenre.CEL_VINTAGE -> MalletInstrument.CELESTA
        MalletGenre.KAL_CLASSIC, MalletGenre.KAL_WARM, MalletGenre.KAL_BRIGHT,
        MalletGenre.KAL_DEEP, MalletGenre.KAL_MBIRA -> MalletInstrument.KALIMBA
        MalletGenre.MUB_CLASSIC, MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_CRYSTAL,
        MalletGenre.MUB_DARK, MalletGenre.MUB_BROKEN -> MalletInstrument.MUSIC_BOX
        MalletGenre.VIB_CONCERT, MalletGenre.VIB_JAZZ, MalletGenre.VIB_SOUL,
        MalletGenre.VIB_MOTOR_OFF, MalletGenre.VIB_DARK -> MalletInstrument.VIBRAPHONE
    }

fun MalletGenre.suggestedBpm(): Int = when (this) {
    MalletGenre.CONCERT_MARIMBA -> 108
    MalletGenre.BASS_MARIMBA -> 96
    MalletGenre.LOFI_DUSTY_MARIMBA -> 88
    MalletGenre.GUATEMALAN_CHIRMIA -> 116
    MalletGenre.MARIMBA_ROLLS -> 104
    MalletGenre.ORCHESTRAL_XYLOPHONE -> 128
    MalletGenre.ORCHESTRAL_XYLO_ROLLS -> 134
    MalletGenre.JAZZ_RAGTIME_XYLO -> 136
    MalletGenre.VINTAGE_XYLO -> 94
    MalletGenre.DEAD_STROKE_XYLO -> 124
    MalletGenre.MANDE_BALAFON -> 118
    MalletGenre.GHANAIAN_GYIL -> 110
    MalletGenre.CHOPI_TIMBILA -> 132
    MalletGenre.CASSETTE_BALAFON -> 92
    MalletGenre.AFRO_GROOVE_BALAFON -> 120
    MalletGenre.CEL_SOFT, MalletGenre.CEL_DREAMY -> 88
    MalletGenre.CEL_CONCERT, MalletGenre.CEL_VINTAGE -> 100
    MalletGenre.CEL_BRIGHT -> 110
    MalletGenre.KAL_DEEP, MalletGenre.KAL_WARM -> 92
    MalletGenre.KAL_CLASSIC -> 106
    MalletGenre.KAL_BRIGHT, MalletGenre.KAL_MBIRA -> 118
    MalletGenre.MUB_DARK, MalletGenre.MUB_ANTIQUE -> 86
    MalletGenre.MUB_CLASSIC, MalletGenre.MUB_CRYSTAL, MalletGenre.MUB_BROKEN -> 98
    MalletGenre.VIB_JAZZ, MalletGenre.VIB_DARK -> 82
    MalletGenre.VIB_SOUL, MalletGenre.VIB_CONCERT, MalletGenre.VIB_MOTOR_OFF -> 96
    MalletGenre.ANY -> 112
}

data class MalletBarPatch(
    val instrument: MalletInstrument = MalletInstrument.MARIMBA,
    val fundamentalHz: Float = 261.63f,
    val decayMs: Float = 185f,
    val malletHardness: Float = 0.36f,      // 0..1 (0 = soft yarn/wool, 1 = hard wood/acrylic)
    val strikePosition: Float = 0.36f,      // 0.08..0.50 (0.50 = center fundamental, 0.15 = edge overtones)
    val resonatorMix: Float = 0.42f,        // 0..1 quarter-wave tube or calabash Helmholtz mix
    val resonatorQ: Float = 4.3f,           // 1.5..12.0 resonator sharpness
    val resonatorDetune: Float = 1.0f,      // 0.94..1.06 subtle resonator tuning offset
    val buzzAmount: Float = 0f,             // 0..1 Balafon mirliton spider-silk membrane buzz
    val buzzThreshold: Float = 0.14f,       // 0.04..0.45 amplitude threshold where mirliton stops buzzing
    val woodDamping: Float = 0.30f,         // 0..1 high-mode wooden decay damping
    val toneHz: Float = 8400f,
    val resonance: Float = 0.90f,
    val drive: Float = 0.08f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val articulation: MalletArticulation = MalletArticulation.SINGLE,
    val level: Float = 0.89f,
    val seed: Int = 404,
    val musicBoxProfile: MusicBoxProfile? = null,
    val renderVersion: Int = 0,
    val bodySeed: Int = 0,
    val vibMotorHz: Float? = null,
    val vibMotorDepth: Float? = null
) {
    val refined: Boolean get() = renderVersion == MalletBarSynth.REFINED_VERSION
    val cabinetSeed: Int get() = if (refined && bodySeed != 0) bodySeed else seed
    val legacyVibMotorHz: Float get() =
        if (resonatorDetune < VibraphoneRenderer.MOTOR_ON_TAG) 0f
        else ((resonatorDetune - 1f) * 180f).coerceIn(2.2f, 8.5f)
    val motorSettingHz: Float get() = if (refined) vibMotorHz ?: 0f else legacyVibMotorHz
    val motorSettingDepth: Float get() = vibMotorDepth ?: (0.38f + 0.34f * resonatorMix)
    val motorHz: Float get() =
        if (instrument == MalletInstrument.VIBRAPHONE && articulation != MalletArticulation.DEAD_STROKE) motorSettingHz else 0f
    val motorDepth: Float get() = if (motorHz > 0f) motorSettingDepth else 0f
    val buzzControlAvailable: Boolean get() =
        instrument == MalletInstrument.BALAFON ||
        instrument == MalletInstrument.KALIMBA ||
        (instrument == MalletInstrument.MARIMBA && buzzAmount > 0.02f)
    // Preserve the on-disk units of wooden patches while reporting a common T60.
    val decayT60Ms: Float
        get() = if (instrument.usesWoodDecay()) decayMs * WOOD_T60_FACTOR else decayMs

    val resolvedMusicBoxProfile: MusicBoxProfile
        get() = musicBoxProfile ?: when {
            resonatorDetune > 1.02f -> MusicBoxProfile.TOY
            drive >= 0.12f -> MusicBoxProfile.BROKEN
            drive in 0.08f..0.11f && decayMs >= 1400f -> MusicBoxProfile.ANTIQUE
            else -> MusicBoxProfile.STANDARD
        }

    fun validated(): MalletBarPatch = copy(
        fundamentalHz = fundamentalHz.bounded(261.63f, 55f, 3520f),
        decayMs = decayMs.bounded(185f, 24f, if (instrument.usesWoodDecay()) 5500f / WOOD_T60_FACTOR else 4000f),
        malletHardness = malletHardness.bounded(0.36f, 0.05f, 1f),
        strikePosition = strikePosition.bounded(0.36f, 0.08f, 0.50f),
        resonatorMix = resonatorMix.bounded(0.42f, 0f, 1f),
        resonatorQ = resonatorQ.bounded(4.3f, 1.5f, 12f),
        resonatorDetune = resonatorDetune.bounded(1f, 0.94f, 1.06f),
        buzzAmount = buzzAmount.bounded(0f, 0f, 1f),
        buzzThreshold = buzzThreshold.bounded(0.14f, 0.04f, 0.45f),
        woodDamping = woodDamping.bounded(0.30f, 0.08f, 0.95f),
        toneHz = toneHz.bounded(8400f, 900f, 18000f),
        resonance = resonance.bounded(0.90f, 0.5f, 6f),
        drive = drive.bounded(0.08f, 0f, 1f),
        level = level.bounded(0.89f, 0f, 1f),
        seed = if (seed == 0) 404 else seed,
        musicBoxProfile = resolvedMusicBoxProfile.takeIf { instrument == MalletInstrument.MUSIC_BOX },
        vibMotorHz = vibMotorHz?.bounded(0f, 0f, 8.5f)?.takeIf { instrument == MalletInstrument.VIBRAPHONE },
        vibMotorDepth = vibMotorDepth?.bounded(0.5f, 0f, 0.85f)?.takeIf { instrument == MalletInstrument.VIBRAPHONE }
    ).also { require(it.renderVersion in 0..MalletBarSynth.REFINED_VERSION) }
}

private val WOOD_T60_FACTOR = kotlin.math.ln(1000.0).toFloat()

private fun MalletInstrument.usesWoodDecay(): Boolean =
    this == MalletInstrument.MARIMBA || this == MalletInstrument.XYLOPHONE || this == MalletInstrument.BALAFON

/**
 * Pure Kotlin Physical-Modeling Mallet Synthesizer (`[MLT]`):
 * Marimba (`1:4:10`), Xylophone (`1:3:6`), and West African Balafon (`1:3.82:7.55` + mirliton buzz).
 *
 * Uses a private session class with small helper methods to stay 100% immune to Android ART DEX register pressure.
 */
object MalletBarSynth {
    const val TAB = 28
    const val SAMPLE_RATE = 48000
    const val REFINED_VERSION = 1
    private val previewFrames = ThreadLocal<Int>()
    private val directRate = ThreadLocal<Boolean>()
    fun <T> withDirectRate(block: () -> T): T {
        val previous = directRate.get()
        directRate.set(true)
        return try { block() } finally {
            if (previous == null) directRate.remove() else directRate.set(previous)
        }
    }
    fun frameBudget(rate: Int, fullFrames: Int): Int {
        val prefix = previewFrames.get() ?: return fullFrames
        return minOf(fullFrames, (prefix.toLong() * rate / SAMPLE_RATE).toInt().coerceAtLeast(1))
    }
    fun prefixOnly(): Boolean = previewFrames.get() != null

    fun renderPreviewAttack(
        patch: MalletBarPatch, velocity: Int, frames: Int, checkCancelled: () -> Unit = {}
    ): FloatArray {
        require(frames in 1..4096)
        val previous = previewFrames.get()
        previewFrames.set(frames)
        return try {
            OfflineRenderRate.at(OfflineRenderRate.HIGH) {
                FloatRenderCapture.direct { render(patch, velocity, checkCancelled) }
            }
        } finally {
            if (previous == null) previewFrames.remove() else previewFrames.set(previous)
        }
    }
    private val offlineRate get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI

    // Authentic arch-undercut bar eigenmode ratios per instrument
    private val MARIMBA_RATIOS = doubleArrayOf(1.000, 3.998, 9.96, 17.55, 26.8, 37.4)
    private val XYLOPHONE_RATIOS = doubleArrayOf(1.000, 3.004, 6.08, 10.65, 16.4, 23.2)
    private val BALAFON_RATIOS = doubleArrayOf(1.000, 3.820, 7.55, 12.90, 19.8, 28.1)

    // Calibrated against VCSL acoustic idiophones (Soft/Medium/Hard, soft/pp..loud/ff)
    private val MARIMBA_WEIGHTS = doubleArrayOf(1.00, 0.78, 0.34, 0.14, 0.060, 0.025)
    private val XYLOPHONE_WEIGHTS = doubleArrayOf(1.00, 1.12, 0.78, 0.44, 0.24, 0.12)
    private val BALAFON_WEIGHTS = doubleArrayOf(1.00, 0.65, 0.30, 0.14, 0.064, 0.028)

    fun resolveGenre(genre: MalletGenre, random: Random = Random.Default): MalletGenre {
        if (genre != MalletGenre.ANY) return genre
        return MalletGenre.entries.filter { it != MalletGenre.ANY }.random(random)
    }

    fun render(patch: MalletBarPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        OfflineFloatAdmission.run { renderAdmitted(patch, velocity, checkCancelled) }

    private fun renderAdmitted(patch: MalletBarPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        val rate = offlineRate
        if (velocity <= 0 || p.level <= 0f) return FloatRenderCapture.silence(frameBudget(rate, rate / 10))
        if (directRate.get() == true) {
            if (FloatRenderCapture.nativeOnly()) {
                return renderMaster(p, velocity, checked)
            }
            val samples = FloatRenderCapture.direct { renderMaster(p, velocity, checked) }
            checked()
            if (samples.isNotEmpty()) {
                samples[0] = 0f
                if (!prefixOnly()) samples[samples.lastIndex] = 0f
            }
            return OfflineFloatAdmission.shorts(samples.size) { i ->
                if ((i and 1023) == 0) checked()
                (samples[i] * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
        if (rate == OfflineRenderRate.HIGH && FloatRenderCapture.nativeOnly()) {
            return renderMaster(p, velocity, checked)
        }
        // One master clock keeps seeded excitation and tail detection consistent.
        val master = OfflineRenderRate.at(OfflineRenderRate.HIGH) {
            FloatRenderCapture.direct { renderMaster(p, velocity, checked) }
        }
        checked()
        val samples = if (rate == OfflineRenderRate.HIGH) master else
            com.dedanche.sp404companion.core.usb.ExportRateConverter.halfRate(master, 1)
        checked()
        samples[0] = 0f
        if (!prefixOnly()) samples[samples.lastIndex] = 0f
        if (rate != OfflineRenderRate.HIGH) {
            // Resampling can create a new peak. Reduce the whole waveform if needed.
            var peak = 0.999f
            for (i in samples.indices) {
                if ((i and 1023) == 0) checked()
                peak = maxOf(peak, kotlin.math.abs(samples[i]))
            }
            if (peak > 0.999f) {
                val gain = 0.999f / peak
                for (i in samples.indices) {
                    if ((i and 1023) == 0) checked()
                    samples[i] *= gain
                }
            }
        }
        if (FloatRenderCapture.nativeOnly()) {
            for (i in samples.indices) {
                if ((i and 1023) == 0) checked()
                FloatRenderCapture.record(samples[i].toDouble())
            }
            FloatRenderCapture.finishNative(samples.size, exactLength = true, fadeEnd = false)
            return ShortArray(0)
        }
        return OfflineFloatAdmission.shorts(samples.size) { i ->
            if ((i and 1023) == 0) checked()
            (samples[i] * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun renderMaster(p: MalletBarPatch, velocity: Int, checked: () -> Unit): ShortArray =
        when (p.instrument) {
            MalletInstrument.CELESTA -> CelestaRenderer.render(p, velocity, offlineRate, checked)
            MalletInstrument.KALIMBA -> KalimbaRenderer.render(p, velocity, offlineRate, checked)
            MalletInstrument.MUSIC_BOX -> MusicBoxRenderer.render(p, velocity, offlineRate, checked)
            MalletInstrument.VIBRAPHONE -> VibraphoneRenderer.render(p, velocity, offlineRate, checked)
            else -> MalletBarSession(p, velocity, checked).execute()
        }

    fun generateRandomMalletKit(
        genre: MalletGenre = MalletGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = generateMalletKit(genre, rootNote, scale, random, activePadIndices, REFINED_VERSION, checkCancelled)

    fun generateLegacyMalletKit(
        genre: MalletGenre, rootNote: Int, scale: MusicalScale, random: Random, checkCancelled: () -> Unit
    ): List<KitPad> = generateMalletKit(genre, rootNote, scale, random, emptySet(), 0, checkCancelled)

    private fun generateMalletKit(
        genre: MalletGenre, rootNote: Int, scale: MusicalScale, random: Random,
        activePadIndices: Set<Int>, renderVersion: Int, checkCancelled: () -> Unit
    ): List<KitPad> {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val instrument = targetGenre.instrument ?: MalletInstrument.MARIMBA
        val rootPitchClass = Math.floorMod(rootNote, 12)
        val floorMidi = when (targetGenre) {
            MalletGenre.CEL_CONCERT, MalletGenre.CEL_SOFT, MalletGenre.CEL_BRIGHT, MalletGenre.CEL_DREAMY, MalletGenre.CEL_VINTAGE -> 60
            MalletGenre.KAL_DEEP -> 45                                                       // A2.. deep bass kalimba
            MalletGenre.KAL_CLASSIC, MalletGenre.KAL_WARM, MalletGenre.KAL_BRIGHT, MalletGenre.KAL_MBIRA -> 55 // G3.. thumb piano
            MalletGenre.MUB_CLASSIC, MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_CRYSTAL, MalletGenre.MUB_DARK, MalletGenre.MUB_BROKEN -> 67 // G4.. music box cylinder
            MalletGenre.VIB_CONCERT, MalletGenre.VIB_JAZZ, MalletGenre.VIB_SOUL, MalletGenre.VIB_MOTOR_OFF, MalletGenre.VIB_DARK -> 53 // F3.. concert vibraphone
            MalletGenre.BASS_MARIMBA -> 36                                                   // C2..
            MalletGenre.GHANAIAN_GYIL -> 41                                                  // F2.. deep bass gyil
            MalletGenre.CHOPI_TIMBILA -> 45                                                  // A2.. Mozambican timbila
            MalletGenre.CONCERT_MARIMBA, MalletGenre.LOFI_DUSTY_MARIMBA,
            MalletGenre.GUATEMALAN_CHIRMIA, MalletGenre.MARIMBA_ROLLS,
            MalletGenre.MANDE_BALAFON, MalletGenre.CASSETTE_BALAFON,
            MalletGenre.AFRO_GROOVE_BALAFON, MalletGenre.ANY -> 48                           // C3..
            MalletGenre.JAZZ_RAGTIME_XYLO -> 60                                              // C4.. ragtime range
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.ORCHESTRAL_XYLO_ROLLS,
            MalletGenre.VINTAGE_XYLO, MalletGenre.DEAD_STROKE_XYLO -> 65                     // F4.. concert xylophone
        }
        val baseMidi = floorMidi + Math.floorMod(rootPitchClass - floorMidi, 12)
        val maxMidi = when (targetGenre) {
            MalletGenre.CEL_CONCERT, MalletGenre.CEL_SOFT, MalletGenre.CEL_BRIGHT, MalletGenre.CEL_DREAMY, MalletGenre.CEL_VINTAGE -> 96
            MalletGenre.KAL_CLASSIC, MalletGenre.KAL_WARM, MalletGenre.KAL_BRIGHT, MalletGenre.KAL_DEEP, MalletGenre.KAL_MBIRA -> 88
            MalletGenre.MUB_CLASSIC, MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_CRYSTAL, MalletGenre.MUB_DARK, MalletGenre.MUB_BROKEN -> 96
            MalletGenre.VIB_CONCERT, MalletGenre.VIB_JAZZ, MalletGenre.VIB_SOUL, MalletGenre.VIB_MOTOR_OFF, MalletGenre.VIB_DARK -> 89
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.ORCHESTRAL_XYLO_ROLLS,
            MalletGenre.VINTAGE_XYLO, MalletGenre.JAZZ_RAGTIME_XYLO,
            MalletGenre.DEAD_STROKE_XYLO -> 96 // C7
            MalletGenre.BASS_MARIMBA -> 84
            MalletGenre.GHANAIAN_GYIL, MalletGenre.CHOPI_TIMBILA -> 86
            else -> 91 // G6 authentic concert marimba / balafon range
        }
        val minMidi = when (targetGenre) {
            MalletGenre.CEL_CONCERT, MalletGenre.CEL_SOFT, MalletGenre.CEL_BRIGHT, MalletGenre.CEL_DREAMY, MalletGenre.CEL_VINTAGE -> 48
            MalletGenre.KAL_CLASSIC, MalletGenre.KAL_WARM, MalletGenre.KAL_BRIGHT, MalletGenre.KAL_DEEP, MalletGenre.KAL_MBIRA -> 43
            MalletGenre.MUB_CLASSIC, MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_CRYSTAL, MalletGenre.MUB_DARK, MalletGenre.MUB_BROKEN -> 55
            MalletGenre.VIB_CONCERT, MalletGenre.VIB_JAZZ, MalletGenre.VIB_SOUL, MalletGenre.VIB_MOTOR_OFF, MalletGenre.VIB_DARK -> 45
            MalletGenre.BASS_MARIMBA -> 36
            MalletGenre.GHANAIAN_GYIL, MalletGenre.CHOPI_TIMBILA -> 38
            MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.ORCHESTRAL_XYLO_ROLLS,
            MalletGenre.VINTAGE_XYLO, MalletGenre.JAZZ_RAGTIME_XYLO,
            MalletGenre.DEAD_STROKE_XYLO -> 48 // C3 floor guarantees zero C7 clamping across all 12 roots & pentatonics
            else -> 43
        }
        val notes = generateMalletNotes(scale, baseMidi, minMidi, maxMidi)
        val vintage = when (targetGenre) {
            MalletGenre.VINTAGE_XYLO, MalletGenre.LOFI_DUSTY_MARIMBA,
            MalletGenre.CASSETTE_BALAFON, MalletGenre.CEL_VINTAGE,
            MalletGenre.MUB_BROKEN -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }

        // Shared kit character jitter so all 16 bars belong to the same physical instrument
        val kitHardnessOffset = random.nextDouble(-0.04, 0.04).toFloat()
        val kitDecayScale = random.nextDouble(0.92, 1.08).toFloat()
        val kitBuzzOffset = random.nextDouble(-0.05, 0.07).toFloat()
        val bodySeed = (kitDecayScale.toRawBits() xor kitHardnessOffset.toRawBits() xor kitBuzzOffset.toRawBits())
            .let { if (it == 0) 404 else it }

        val pads = List(16) { idx ->
            checked()
            val midi = notes[idx].coerceIn(36, 96)
            val hz = Sub808Synth.noteToHz(midi).toFloat()
            val regNorm = (idx / 15.0f).coerceIn(0f, 1f) // 0 = lowest bar, 1 = highest bar
            val articulation = when (targetGenre) {
                MalletGenre.DEAD_STROKE_XYLO -> MalletArticulation.DEAD_STROKE
                MalletGenre.MARIMBA_ROLLS, MalletGenre.ORCHESTRAL_XYLO_ROLLS -> MalletArticulation.ROLL
                MalletGenre.AFRO_GROOVE_BALAFON -> when {
                    idx in 10..12 -> MalletArticulation.DEAD_STROKE
                    idx >= 13 -> MalletArticulation.ROLL
                    else -> MalletArticulation.SINGLE
                }
                else -> MalletArticulation.SINGLE
            }
            // Lower wooden bars naturally ring longer than short high bars
            val registerDecay = 1.24f - 0.56f * regNorm
            val patch = when (instrument) {
                MalletInstrument.CELESTA -> CelestaRenderer.patch(
                    style = targetGenre,
                    hz = hz,
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    registerDecay = registerDecay,
                    regNorm = regNorm,
                    hardnessOffset = kitHardnessOffset,
                    decayScale = kitDecayScale,
                    articulation = articulation
                )
                MalletInstrument.KALIMBA -> KalimbaRenderer.patch(
                    style = targetGenre,
                    hz = hz,
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    registerDecay = registerDecay,
                    regNorm = regNorm,
                    hardnessOffset = kitHardnessOffset,
                    decayScale = kitDecayScale,
                    buzzOffset = kitBuzzOffset,
                    articulation = articulation
                )
                MalletInstrument.MUSIC_BOX -> MusicBoxRenderer.patch(
                    style = targetGenre,
                    hz = hz,
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    registerDecay = registerDecay,
                    regNorm = regNorm,
                    hardnessOffset = kitHardnessOffset,
                    decayScale = kitDecayScale,
                    articulation = articulation
                )
                MalletInstrument.VIBRAPHONE -> VibraphoneRenderer.patch(
                    style = targetGenre,
                    hz = hz,
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    registerDecay = registerDecay,
                    regNorm = regNorm,
                    hardnessOffset = kitHardnessOffset,
                    decayScale = kitDecayScale,
                    articulation = articulation
                )
                MalletInstrument.MARIMBA -> {
                    val isBass = targetGenre == MalletGenre.BASS_MARIMBA
                    val isLofi = targetGenre == MalletGenre.LOFI_DUSTY_MARIMBA
                    val isGuate = targetGenre == MalletGenre.GUATEMALAN_CHIRMIA
                    val isRoll = targetGenre == MalletGenre.MARIMBA_ROLLS
                    val buzz = if (isGuate) ((0.48f - regNorm * 0.14f) + random.nextDouble(-0.03, 0.03).toFloat()).coerceIn(0.24f, 0.60f) else 0f
                    val baseDecay = when {
                        isBass -> 215f
                        isRoll -> 175f
                        isLofi -> 145f
                        isGuate -> 130f
                        else -> 155f
                    }
                    val baseHard = when {
                        isGuate -> 0.56f
                        isLofi -> 0.30f
                        isRoll -> 0.26f
                        isBass -> 0.30f
                        else -> 0.36f
                    }
                    MalletBarPatch(
                        instrument = MalletInstrument.MARIMBA,
                        fundamentalHz = hz,
                        decayMs = (baseDecay * registerDecay * kitDecayScale),
                        malletHardness = (baseHard + regNorm * 0.14f + kitHardnessOffset),
                        strikePosition = (0.40f - regNorm * 0.09f + random.nextDouble(-0.02, 0.02).toFloat()),
                        resonatorMix = (when {
                            isBass -> 0.52f
                            isRoll -> 0.48f
                            isGuate -> 0.40f
                            else -> 0.42f
                        }) - regNorm * 0.12f,
                        resonatorQ = (when {
                            isBass -> 5.0f
                            isGuate -> 4.2f
                            else -> 4.3f
                        }) - regNorm * 0.9f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.0035, 0.0035).toFloat(),
                        buzzAmount = buzz,
                        buzzThreshold = if (isGuate) 0.12f else 0.17f,
                        woodDamping = (when {
                            isBass -> 0.36f
                            isGuate -> 0.26f
                            else -> 0.30f
                        }) + random.nextDouble(-0.03, 0.03).toFloat(),
                        toneHz = (when {
                            isLofi -> 4200f
                            isBass -> 5600f
                            isGuate -> 10400f
                            else -> 7800f
                        }) + regNorm * 2400f,
                        resonance = if (isGuate) 1.02f else 0.88f,
                        drive = when {
                            isLofi -> 0.28f
                            isGuate -> 0.14f
                            else -> 0.07f
                        },
                        driveCharacter = if (isLofi) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                        vintageMode = vintage,
                        articulation = articulation,
                        level = if (isBass) 0.91f else 0.89f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
                MalletInstrument.XYLOPHONE -> {
                    val isLofi = targetGenre == MalletGenre.VINTAGE_XYLO
                    val isRag = targetGenre == MalletGenre.JAZZ_RAGTIME_XYLO
                    val isXyloRoll = targetGenre == MalletGenre.ORCHESTRAL_XYLO_ROLLS
                    MalletBarPatch(
                        instrument = MalletInstrument.XYLOPHONE,
                        fundamentalHz = hz,
                        decayMs = ((if (isXyloRoll) 74f else if (isRag) 72f else if (isLofi) 68f else 56f) * registerDecay * kitDecayScale),
                        malletHardness = ((if (isLofi) 0.70f else if (isXyloRoll) 0.72f else if (isRag) 0.78f else 0.92f) + regNorm * 0.08f + kitHardnessOffset),
                        strikePosition = ((if (isRag) 0.32f else 0.27f) - regNorm * 0.06f + random.nextDouble(-0.02, 0.02).toFloat()),
                        resonatorMix = ((if (isRag) 0.30f else if (isXyloRoll) 0.28f else if (isLofi) 0.24f else 0.22f) - regNorm * 0.12f).coerceAtLeast(0.08f),
                        resonatorQ = (if (isRag) 3.2f else 2.7f) - regNorm * 0.6f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.005, 0.005).toFloat(),
                        buzzAmount = 0f,
                        woodDamping = (if (isRag) 0.24f else 0.22f) + random.nextDouble(-0.03, 0.03).toFloat(),
                        toneHz = (if (isLofi) 8200f else if (isRag) 11600f else 14200f) + regNorm * 2600f,
                        resonance = 1.10f,
                        drive = if (isLofi) 0.24f else if (isRag) 0.14f else 0.08f,
                        driveCharacter = if (isLofi) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                        vintageMode = vintage,
                        articulation = articulation,
                        level = 0.89f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
                MalletInstrument.BALAFON -> {
                    val isGyil = targetGenre == MalletGenre.GHANAIAN_GYIL
                    val isTimbila = targetGenre == MalletGenre.CHOPI_TIMBILA
                    val isTape = targetGenre == MalletGenre.CASSETTE_BALAFON
                    val isAfroGroove = targetGenre == MalletGenre.AFRO_GROOVE_BALAFON
                    // Larger low/mid calabashes carry richer mirliton buzz; small high gourds bark drier
                    val baseBuzz = (when {
                        isGyil -> 0.88f
                        isTimbila -> 0.80f
                        isTape -> 0.68f
                        isAfroGroove -> 0.54f
                        else -> 0.68f
                    }) * (1.12f - 0.28f * regNorm)
                    MalletBarPatch(
                        instrument = MalletInstrument.BALAFON,
                        fundamentalHz = hz,
                        decayMs = ((when {
                            isGyil -> 152f
                            isTape -> 94f
                            isTimbila -> 88f
                            isAfroGroove -> 82f
                            else -> 102f
                        }) * registerDecay * kitDecayScale),
                        malletHardness = ((when {
                            isTimbila -> 0.78f
                            isAfroGroove -> 0.72f
                            isGyil -> 0.48f
                            isTape -> 0.58f
                            else -> 0.62f
                        }) + regNorm * 0.12f + kitHardnessOffset),
                        strikePosition = ((if (isTimbila) 0.25f else 0.31f) - regNorm * 0.08f + random.nextDouble(-0.03, 0.03).toFloat()),
                        resonatorMix = (when {
                            isGyil -> 0.50f
                            isTimbila -> 0.46f
                            isAfroGroove -> 0.30f
                            else -> 0.36f
                        }) - regNorm * 0.10f,
                        resonatorQ = (when {
                            isGyil -> 4.0f
                            isTimbila -> 3.8f
                            else -> 3.0f
                        }) - regNorm * 0.5f,
                        resonatorDetune = 1.0f + random.nextDouble(-0.016, 0.016).toFloat(),
                        buzzAmount = (baseBuzz + kitBuzzOffset + random.nextDouble(-0.05, 0.05).toFloat()).coerceIn(0.14f, 0.96f),
                        buzzThreshold = if (isGyil || isTimbila) 0.08f else 0.09f,
                        woodDamping = (if (isGyil) 0.34f else if (isTimbila) 0.18f else 0.28f) + random.nextDouble(-0.04, 0.04).toFloat(),
                        toneHz = (when {
                            isTape -> 5200f
                            isGyil -> 7200f
                            isTimbila -> 12800f
                            isAfroGroove -> 12200f
                            else -> 10400f
                        }) + regNorm * 2200f,
                        resonance = 1.05f,
                        drive = when {
                            isTape -> 0.30f
                            isAfroGroove -> 0.20f
                            isGyil || isTimbila -> 0.16f
                            else -> 0.13f
                        },
                        driveCharacter = if (isTape) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH,
                        vintageMode = vintage,
                        articulation = articulation,
                        level = 0.90f,
                        seed = random.nextInt(1, Int.MAX_VALUE)
                    )
                }
            }.validated().let { initial ->
                if (renderVersion == 0) initial else initial.copy(
                    renderVersion = renderVersion,
                    bodySeed = bodySeed,
                    vibMotorHz = initial.legacyVibMotorHz.takeIf { instrument == MalletInstrument.VIBRAPHONE },
                    vibMotorDepth = (0.38f + 0.34f * initial.resonatorMix).takeIf { instrument == MalletInstrument.VIBRAPHONE },
                    resonatorDetune = if (instrument == MalletInstrument.VIBRAPHONE) 1f else initial.resonatorDetune
                ).validated()
            }
            val noteLabel = Sub808Synth.noteName(midi)
            val artSuffix = when (articulation) {
                MalletArticulation.DEAD_STROKE -> " D"
                MalletArticulation.ROLL -> " R"
                MalletArticulation.SINGLE -> ""
            }
            val padName = "${instrument.shortLabel} $noteLabel$artSuffix"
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

    /** Preserve the tonic on pad 1 whenever there is room for 16 ascending notes in the instrument's range. */
    private fun generateMalletNotes(scale: MusicalScale, baseMidi: Int, minMidi: Int, maxMidi: Int): List<Int> {
        val count = 16
        val notes = (minMidi..maxMidi).filter { Math.floorMod(it - baseMidi, 12) in scale.intervals }
        check(notes.size >= count) { "Mallet range must fit a full kit in ${scale.label}" }
        val starts = notes.subList(0, notes.size - count + 1)
        val tonic = starts.indexOfLast { it <= baseMidi && Math.floorMod(it - baseMidi, 12) == 0 }
        val start = if (tonic >= 0) tonic else starts.indexOfLast { it <= baseMidi }.coerceAtLeast(0)
        return notes.subList(start, start + count)
    }

    private class MalletBarSession(
        private val p: MalletBarPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val oversample = 2
        private val renderRate = offlineRate * oversample
        private val dt = 1.0 / renderRate
        private val rng = FastAudioRng(p.seed.toLong() * 2654435761L xor 0x517CC1B727220A95L)
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val isXylo = p.instrument == MalletInstrument.XYLOPHONE
        private val isMarimba = p.instrument == MalletInstrument.MARIMBA
        private val velGain = 0.30 + 0.70 * dynamic.pow(1.2)
        // Acoustic mallet bars soften Hertzian contact on pp/soft hits (~12-30 dB upper-mode drop vs ff)
        private val effHardness = when (p.instrument) {
            MalletInstrument.XYLOPHONE -> (p.malletHardness * (0.44 + 0.56 * dynamic)).coerceIn(0.05, 1.0)
            MalletInstrument.MARIMBA -> (p.malletHardness * (0.42 + 0.58 * dynamic)).coerceIn(0.05, 1.0)
            MalletInstrument.BALAFON -> (p.malletHardness * (0.48 + 0.52 * dynamic)).coerceIn(0.05, 1.0)
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
        }

        private val isDead = p.articulation == MalletArticulation.DEAD_STROKE
        private val isRoll = p.articulation == MalletArticulation.ROLL
        private val baseDecaySec = if (isDead) maxOf(p.decayMs * 0.001 * 0.24, 0.016) else (p.decayMs * 0.001)
        // Pitch-aware register norm (0 = deep bass bar C2, 1 = soprano bar C6+)
        private val pitchNorm = ((kotlin.math.ln(p.fundamentalHz.toDouble() / 65.41) / kotlin.math.ln(16.0))).coerceIn(0.0, 1.0)
        // Instrument- and register-aware 4-strike human L/R alternating roll cadence (faster on Xylophone, broader on Bass Marimba)
        private val rollStepSec = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> 0.039
            MalletInstrument.BALAFON -> 0.047
            MalletInstrument.MARIMBA -> 0.060 - 0.012 * pitchNorm
        }
        private val rollTick1 = if (isRoll) ((rollStepSec + rng.nextSignedDouble() * 0.0025) * renderRate).roundToInt() else -1
        private val rollTick2 = if (isRoll) ((rollStepSec * 2.0 + rng.nextSignedDouble() * 0.003) * renderRate).roundToInt() else -1
        private val rollTick3 = if (isRoll) ((rollStepSec * 3.04 + rng.nextSignedDouble() * 0.003) * renderRate).roundToInt() else -1
        private val lastStrikeSec = if (isRoll) rollStepSec * 3.15 else 0.0

        private val tail = PercussionRenderTail(
            rate = offlineRate,
            decaySeconds = baseDecaySec.coerceAtLeast(0.03),
            lastStrikeSeconds = lastStrikeSec,
            maximumSeconds = 6.0
        )

        // Soprano xylophone (> 1.15 kHz) and upper marimba (> 750 Hz) bars taper smoothly toward solid-bar ratios
        private val xyloSopBlend = if (isXylo) {
            val u = ((p.fundamentalHz.toDouble() - 1150.0) / 950.0).coerceIn(0.0, 1.0)
            u * u * (3.0 - 2.0 * u)
        } else 0.0
        private val mrbSopBlend = if (isMarimba) {
            val u = ((p.fundamentalHz.toDouble() - 750.0) / 1050.0).coerceIn(0.0, 1.0)
            u * u * (3.0 - 2.0 * u)
        } else 0.0
        private val baseRatios = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> if (mrbSopBlend > 1e-4) {
                doubleArrayOf(
                    1.000,
                    3.998 * (1.0 - mrbSopBlend) + 3.66 * mrbSopBlend,
                    9.96 * (1.0 - mrbSopBlend) + 8.60 * mrbSopBlend,
                    17.55,
                    26.8,
                    37.4
                )
            } else MARIMBA_RATIOS
            MalletInstrument.XYLOPHONE -> if (xyloSopBlend > 1e-4) {
                doubleArrayOf(
                    1.000,
                    3.004 * (1.0 - xyloSopBlend) + 2.756 * xyloSopBlend,
                    6.08 * (1.0 - xyloSopBlend) + 5.44 * xyloSopBlend,
                    10.65 * (1.0 - xyloSopBlend) + 9.20 * xyloSopBlend,
                    16.4,
                    23.2
                )
            } else XYLOPHONE_RATIOS
            MalletInstrument.BALAFON -> BALAFON_RATIOS
        }
        private val baseWeights = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> MARIMBA_WEIGHTS
            MalletInstrument.XYLOPHONE -> XYLOPHONE_WEIGHTS
            MalletInstrument.BALAFON -> BALAFON_WEIGHTS
        }

        private val modeCount = baseRatios.size
        private val modeInc = OfflineFloatAdmission.doubles(modeCount)
        private val modeWeight = OfflineFloatAdmission.doubles(modeCount)
        private val modeDecayStep = OfflineFloatAdmission.doubles(modeCount)
        private val modeEnv = OfflineFloatAdmission.doubles(modeCount) { if (isRoll) 0.56 else 1.0 }
        private val modePhase = OfflineFloatAdmission.doubles(modeCount)
        private var lastFundOut = 0.0
        // Acoustic f0 bar/resonator bloom (+7..+12 dB on low/mid marimba & bass balafon; instant upper-mode wood attack)
        private var fundBloomEnv = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> 0.16
            MalletInstrument.MARIMBA -> (0.14 + 0.78 * pitchNorm.pow(2.4)).coerceIn(0.14, 0.94)
            MalletInstrument.BALAFON -> (0.24 + 0.70 * pitchNorm.pow(1.6)).coerceIn(0.24, 0.96)
        }
        private val fundBloomAlpha = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> 1.0 - exp(-dt / (0.0105 - 0.0055 * pitchNorm).coerceIn(0.0030, 0.0110))
            MalletInstrument.MARIMBA -> 1.0 - exp(-dt / (0.018 * (1.0 - 0.82 * pitchNorm.pow(1.8))).coerceIn(0.0025, 0.018))
            MalletInstrument.BALAFON -> 1.0 - exp(-dt / (0.013 * (1.0 - 0.78 * pitchNorm.pow(1.4))).coerceIn(0.0022, 0.013))
        }

        // Subtle sympathetic cord/wood-grain companion on fundamental (bass marimba & balafon warmth)
        private val useSympathetic = !isXylo && !isDead
        private val sympInc = (p.fundamentalHz * (1.0 + if (p.instrument == MalletInstrument.BALAFON) 0.0016 else 0.0009)) / renderRate
        private var sympPhase = 0.0
        private val sympMix = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> 0.12 - 0.07 * pitchNorm
            MalletInstrument.BALAFON -> 0.14 - 0.05 * pitchNorm
            MalletInstrument.XYLOPHONE -> 0.0
        }

        // Fast-decaying off-center torsional wood mode (~2.2-2.6x low/mid -> ~1.7x soprano on VCSL xylophone)
        private val offCenter = ((0.50 - p.strikePosition.toDouble()) / 0.42).coerceIn(0.0, 1.0)
        private val torsionRatio = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> 2.42 + rng.nextSignedDouble() * 0.05
            MalletInstrument.XYLOPHONE -> (2.36 * (1.0 - xyloSopBlend) + 1.72 * xyloSopBlend) + rng.nextSignedDouble() * 0.04
            MalletInstrument.BALAFON -> 2.34 + rng.nextSignedDouble() * 0.08
        }
        private val rawTorsionHz = p.fundamentalHz * torsionRatio
        private val torsionHz = rawTorsionHz.coerceAtMost(14500.0)
        private val torsionInc = torsionHz / renderRate
        private var torsionPhase = 0.0
        private var torsionEnv = if (isRoll) 0.55 else 1.0
        private val torsionDecayStep = exp(-dt / (baseDecaySec * 0.14).coerceIn(0.005, 0.024))
        private val torsionWeight = (0.06 + 0.19 * offCenter) * (0.45 + 0.65 * effHardness) * (if (isDead) 1.35 else 1.0) * ((14500.0 - rawTorsionHz) / 5500.0).coerceIn(0.0, 1.0)
        // Dead-stroke mallet mass-loading slightly flattens bar resonance (~20 cents) as the mallet stays pressed on the wood
        private val deadPitchFactor = if (isDead) 0.9885 else 1.0

        // Two-stage struck-wood kinetic attack envelope: gives authentic fast woody impact drop before tube sustain
        private var strikeBoostEnv = if (isRoll) 0.55 else 1.0
        private val strikeBoostStep = exp(-dt / when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> 0.015
            MalletInstrument.BALAFON -> 0.024
            MalletInstrument.MARIMBA -> 0.030
        })
        private val strikeBoostAmt = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> 0.94
            MalletInstrument.BALAFON -> 0.82
            MalletInstrument.MARIMBA -> 0.62 + 0.28 * effHardness
        }

        // Physical Hertzian mallet-bar contact duration T_c (scales shorter on small high bars, longer on massive bass bars)
        private val barMassScale = (1.18 - 0.34 * pitchNorm)
        private val contactDurSec = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.XYLOPHONE -> (0.0048 * barMassScale * exp(-3.15 * effHardness)).coerceIn(0.00016, 0.0052)
            MalletInstrument.MARIMBA -> (0.0048 * barMassScale * exp(-3.10 * effHardness)).coerceIn(0.00038, 0.0055)
            MalletInstrument.BALAFON -> (0.0042 * barMassScale * exp(-2.65 * effHardness)).coerceIn(0.00032, 0.0048)
        }
        private val invContactDurSec = 1.0 / contactDurSec
        // Dimensionless derivative normalizer (T_c * fs): makes d(hertz)/du peak at ~±2.22 regardless of T_c or sample rate
        private val hertzDerivNorm = contactDurSec * renderRate
        // Keeps fixed-Hz filtered white-noise RMS invariant across 48 kHz (renderRate=96k) and 96 kHz (renderRate=192k)
        private val noiseRateScale = kotlin.math.sqrt(renderRate / 96000.0)
        private val strikeSource = ExcitationNoise.forRender(p.seed.toLong() xor 0x424152L, renderRate)
        private val flutterSource = ExcitationNoise.forRender(p.seed.toLong() xor 0x464C54L, renderRate)
        private val buzzSource = ExcitationNoise.forRender(p.seed.toLong() xor 0x42555AL, renderRate)
        private fun strikeWhite() = strikeSource?.next() ?: (rng.nextSignedDouble() * noiseRateScale)

        // Dual-formant zero-DC wooden impact exciter: woody body "thock" + crisp mallet-head clack
        private val thockHz = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> (340.0 + p.fundamentalHz * 0.75 + effHardness * 520.0).coerceIn(300.0, 1650.0)
            MalletInstrument.XYLOPHONE -> (1650.0 + p.fundamentalHz * 0.95 + effHardness * 1550.0).coerceIn(1300.0, 4800.0)
            MalletInstrument.BALAFON -> (720.0 + p.fundamentalHz * 0.85 + effHardness * 740.0).coerceIn(580.0, 2600.0)
        }
        private val thockSvf = ResonantSvf(thockHz, 1.85 + 0.85 * effHardness, renderRate)
        private val clickSvf = ResonantSvf(
            if (isXylo) (p.fundamentalHz * (2.8 + 4.2 * effHardness) + 1400.0).coerceIn(1800.0, 11500.0)
            else (p.fundamentalHz * (2.6 + 3.8 * effHardness) + 950.0).coerceIn(1400.0, 11000.0),
            2.1 + 2.2 * effHardness,
            renderRate
        )
        private val clickStep = exp(-dt / ((if (isXylo) 0.0050 - effHardness * 0.0032 else 0.0056 - effHardness * 0.0036).coerceIn(0.0014, 0.0058)))
        private var clickEnv = if (isRoll) 0.56 else 1.0
        private var prevHertz = 0.0
        private var impactAgeSec = 0.0
        private var rollHandBright = 1.0
        private var rollStrikeScale = if (isRoll) 0.56 else 1.0

        // Impact stiffness pitch chirp (hard mallet briefly sharpens bar on impact; bass yarn bars stay rock-solid)
        private val impactPitchSemi = (0.02 + 0.17 * effHardness) * (0.65 + 0.35 * pitchNorm) * dynamic
        private val impactPitchStep = exp(-dt / (0.0045 + (1.0 - effHardness) * 0.0040))
        private var impactPitchEnv = if (isRoll) 0.56 else 1.0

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
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.BALAFON -> (540.0 + p.fundamentalHz * 0.45).coerceIn(480.0, 1150.0)
            MalletInstrument.MARIMBA -> (resonatorHz * 2.96).coerceIn(180.0, 6200.0)
            MalletInstrument.XYLOPHONE -> (resonatorHz * 2.98).coerceIn(320.0, 9500.0)
        }
        private val secondaryResQ = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.BALAFON -> 2.1
            MalletInstrument.MARIMBA -> (p.resonatorQ * 0.45).coerceIn(1.6, 3.8)
            MalletInstrument.XYLOPHONE -> 1.9
        }
        private val secondaryResSvf = if (effResMix > 0.001) {
            ResonantSvf(secondaryResHz, secondaryResQ, renderRate)
        } else null
        private val secondaryResGain = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.BALAFON -> 0.34
            MalletInstrument.MARIMBA -> 0.16
            MalletInstrument.XYLOPHONE -> 0.28
        }
        // Gentle resonator build-up on mid/high bars (low-f0 SVF already has natural Q/(pi*f0) acoustic bloom)
        private var resBloomEnv = if (isXylo) 0.45 else (0.82 - 0.28 * pitchNorm)
        private val resBloomAlpha = 1.0 - exp(-dt / when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> 0.0075
            MalletInstrument.BALAFON -> 0.0055
            MalletInstrument.XYLOPHONE -> 0.0065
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
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.BALAFON -> 0.84
            MalletInstrument.XYLOPHONE -> 0.90
            MalletInstrument.MARIMBA -> 1.06
        } * (0.94 + 0.12 * (1.0 - pitchNorm))
        private val roomTap1 = (0.0031 * frameScale * renderRate).roundToInt().coerceAtLeast(16)
        private val roomTap2 = (0.0064 * frameScale * renderRate).roundToInt().coerceAtLeast(roomTap1 + 8)
        private val roomTap3 = (0.0108 * frameScale * renderRate).roundToInt().coerceAtLeast(roomTap2 + 8)
        private val roomBuf = OfflineFloatAdmission.doubles(roomTap3 + 8)
        private var roomIdx = 0
        // 1-tap all-pass diffuser (~1.7 ms) turns static 3-tap comb echoes into an organic wood-frame halo
        private val roomApLen = (0.0017 * frameScale * renderRate).roundToInt().coerceAtLeast(12)
        private val roomApBuf = OfflineFloatAdmission.doubles(roomApLen)
        private var roomApIdx = 0
        private var roomLp = 0.0
        private val roomLpAlpha = 1.0 - exp(-TWO_PI * (when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> 4200.0
            MalletInstrument.BALAFON -> 3600.0
            MalletInstrument.XYLOPHONE -> 5600.0
        }) / renderRate)
        private val roomMix = if (isDead) 0.032 else when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
            MalletInstrument.MARIMBA -> 0.115
            MalletInstrument.BALAFON -> 0.10
            MalletInstrument.XYLOPHONE -> 0.078
        }

        // Subtle warm wood-body saturation amount (gives organic rosewood/gourd cohesion on loud hits)
        private val woodWarmth = when (p.instrument) {
            MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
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
            sampleRate = offlineRate,
            oversample = oversample,
            subProtect = p.fundamentalHz < 130f,
            applyVintageQuantize = true
        ).apply {
            outputHeadroom = 0.68
            limitOutputPeak = true
        }

        init {
            val detuneSpread = when (p.instrument) {
                MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
                MalletInstrument.BALAFON -> 0.032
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
                val hertzRolloff = when {
                    m == 0 || p.refined -> 1.0
                    isXylo -> exp(-0.22 * fcProduct * fcProduct).coerceIn(0.015, 1.0)
                    isMarimba -> exp(-0.16 * fcProduct * fcProduct).coerceIn(0.015, 1.0)
                    else -> exp(-0.15 * fcProduct * fcProduct).coerceIn(0.020, 1.0)
                }
                val malletTilt = when {
                    m == 0 -> 1.0
                    isXylo -> (0.28 + 1.02 * effHardness).pow(m * 0.42) * hertzRolloff
                    else -> (0.32 + 0.96 * effHardness).pow(m * 0.40) * hertzRolloff
                }
                val modalShape = sin(PI * p.strikePosition * (m + 1))
                val spatial = when {
                    m == 0 -> 1.0
                    p.refined -> modalShape
                    else -> 0.32 + 0.68 * abs(modalShape)
                }
                val nyqAtten = ((20500.0 - modeHz) / 3000.0).coerceIn(0.0, 1.0)
                val w = baseWeights[m] * malletTilt * spatial * nyqAtten
                modeWeight[m] = w
                weightSqSum += w * w
                // Viscoelastic wood internal friction: marimba damps 4x/10x warmly; balafon rings upper wood slats crisply
                val dampExp = when (p.instrument) {
                    MalletInstrument.CELESTA, MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX, MalletInstrument.VIBRAPHONE -> error("Uses dedicated renderer")
                    MalletInstrument.XYLOPHONE -> 1.32
                    MalletInstrument.BALAFON -> 1.14
                    MalletInstrument.MARIMBA -> 1.48
                }
                val dampMult = 1.0 + (m.toDouble().pow(dampExp)) * (0.55 + 2.05 * p.woodDamping) * (if (isDead) 1.55 else 1.0)
                val modeTau = (baseDecaySec / dampMult).coerceAtLeast(if (isXylo) 0.0028 else 0.0032)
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

        private fun modeT60(step: Double): Double = -ln(1000.0) * dt / ln(step)

        private val contactForce = if (p.refined) malletContactForce(contactDurSec, renderRate) else DoubleArray(0)
        private val coupled = if (p.refined && effResMix > 0.001) CoupledMalletModes(
            renderRate, p.fundamentalHz * deadPitchFactor, modeT60(modeDecayStep[0]),
            resonatorHz, malletTubeT60(resonatorHz, p.resonatorQ.toDouble()),
            p.fundamentalHz * (if (p.instrument == MalletInstrument.BALAFON) 0.035 else 0.024) * effResMix
        ) else null
        private val fundamentalBank = if (p.refined && coupled == null) ModalIdiophoneCore(renderRate, listOf(
            ModalIdiophoneCore.Mode(modeInc[0] * renderRate * deadPitchFactor, modeT60(modeDecayStep[0]), modeWeight[0])
        )) else null
        private val upperBank = if (p.refined) ModalIdiophoneCore(renderRate, buildList {
            for (mode in 1 until modeCount) add(ModalIdiophoneCore.Mode(
                modeInc[mode] * renderRate * deadPitchFactor, modeT60(modeDecayStep[mode]), modeWeight[mode]
            ))
            if (torsionWeight > 1e-5) add(ModalIdiophoneCore.Mode(
                torsionInc * renderRate, modeT60(torsionDecayStep), torsionWeight
            ))
            if (useSympathetic) add(ModalIdiophoneCore.Mode(
                sympInc * renderRate, modeT60(modeDecayStep[0]), modeWeight[0] * sympMix
            ))
        }) else null

        private fun stepCoupledModes(): Double {
            val force = contactForce.getOrElse((impactAgeSec * renderRate).roundToInt()) { 0.0 } * rollStrikeScale
            coupled?.step(force)
            lastFundOut = if (coupled != null) coupled.bar * modeWeight[0] else fundamentalBank?.step(force) ?: 0.0
            return lastFundOut + (upperBank?.step(force * rollHandBright) ?: 0.0)
        }

        // Smooth click-free mallet-contact ramp state for ROLL re-strikes (zero 1-sample amplitude jumps)
        private val attackSec = (0.00025 + (1.0 - effHardness).pow(1.4) * 0.0022).coerceIn(0.00025, 0.0028)
        private val contactClickGuardSec = 0.00015
        private val rollRampTicks = (attackSec * renderRate).roundToInt().coerceAtLeast(12)
        private var rollRampRemaining = 0
        private val rollModeDelta = OfflineFloatAdmission.doubles(modeCount)
        private var rollStrikeDelta = 0.0
        private var rollTorsionDelta = 0.0
        private var rollResDelta = 0.0

        private fun checkRollStrike(tick: Int) {
            if (!isRoll) return
            if (rollRampRemaining > 0) {
                for (m in 0 until modeCount) {
                    modeEnv[m] = (modeEnv[m] + rollModeDelta[m]).coerceIn(0.0, 1.32)
                }
                strikeBoostEnv = (strikeBoostEnv + rollStrikeDelta).coerceIn(0.0, 1.2)
                torsionEnv = (torsionEnv + rollTorsionDelta).coerceIn(0.0, 1.25)
                resBloomEnv = (resBloomEnv + rollResDelta).coerceIn(0.45, 1.0)
                rollRampRemaining--
            }
            val strength = when (tick) {
                rollTick1 -> { rollHandBright = 0.91; 0.74 }
                rollTick2 -> { rollHandBright = 1.07; 0.90 }
                rollTick3 -> { rollHandBright = 0.98; 1.06 }
                else -> return
            }
            if (p.refined) {
                rollStrikeScale = strength
                clickEnv = (clickEnv * 0.3 + strength * 0.92 * rollHandBright).coerceAtMost(1.25)
                impactAgeSec = 0.0
                prevHertz = 0.0
                return
            }
            val invRamp = 1.0 / rollRampTicks
            for (m in 0 until modeCount) {
                val modeBoost = if (m == 0) 1.0 else rollHandBright / (1.0 + m * 0.16)
                val target = (modeEnv[m] * 0.42 + strength * modeBoost).coerceAtMost(1.32)
                rollModeDelta[m] = (target - modeEnv[m]) * invRamp
            }
            val targetStrike = (strikeBoostEnv * 0.25 + strength * 0.95).coerceAtMost(1.2)
            rollStrikeDelta = (targetStrike - strikeBoostEnv) * invRamp
            val targetTorsion = (torsionEnv * 0.25 + strength * rollHandBright).coerceAtMost(1.25)
            rollTorsionDelta = (targetTorsion - torsionEnv) * invRamp
            val targetRes = (resBloomEnv * 0.65).coerceAtLeast(0.45)
            rollResDelta = (targetRes - resBloomEnv) * invRamp
            rollRampRemaining = rollRampTicks
            rollStrikeScale = strength
            clickEnv = (clickEnv * 0.3 + strength * 0.92 * rollHandBright).coerceAtMost(1.25)
            impactPitchEnv = (0.88 * strength).coerceAtMost(1.0)
            impactAgeSec = 0.0
            prevHertz = 0.0
        }

        private fun stepModes(): Double {
            if (p.refined) return stepCoupledModes()
            val pitchMult = if (impactPitchEnv > 1e-5) {
                val pm = 1.0 + impactPitchSemi * 0.05946 * impactPitchEnv
                impactPitchEnv *= impactPitchStep
                pm
            } else 1.0
            // Fundamental stays locked to concert pitch; upper flexural modes carry the brief impact tension chirp
            val fundPitchMult = (1.0 + (pitchMult - 1.0) * 0.35) * deadPitchFactor
            val upperPitchMult = pitchMult * deadPitchFactor
            if (fundBloomEnv < 0.9999) {
                fundBloomEnv += fundBloomAlpha * (1.0 - fundBloomEnv)
            }
            val fundKineticMult = if (isXylo) (1.0 + strikeBoostAmt * 0.68 * strikeBoostEnv) * fundBloomEnv else fundBloomEnv
            val kineticMult = 1.0 + strikeBoostAmt * strikeBoostEnv
            val inRollRamp = rollRampRemaining > 0
            if (!inRollRamp) {
                if (strikeBoostEnv > 1e-7) strikeBoostEnv *= strikeBoostStep else strikeBoostEnv = 0.0
            }
            var fundOut = 0.0
            var totalOut = 0.0
            for (m in 0 until modeCount) {
                val env = modeEnv[m]
                if (env <= 1e-6 || modeWeight[m] <= 1e-6) continue
                val incMult = if (m == 0) fundPitchMult else upperPitchMult
                var ph = modePhase[m] + modeInc[m] * incMult
                if (ph >= 1.0) ph -= floor(ph)
                modePhase[m] = ph
                val s = SynthAudioCommon.fastSinNorm(ph) * modeWeight[m] * env * (if (m == 0) fundKineticMult else kineticMult)
                if (m == 0) fundOut = s
                totalOut += s
                if (!inRollRamp) modeEnv[m] = env * modeDecayStep[m]
            }
            if (useSympathetic && modeEnv[0] > 1e-6) {
                var sp = sympPhase + sympInc * fundPitchMult
                if (sp >= 1.0) sp -= floor(sp)
                sympPhase = sp
                val symp = SynthAudioCommon.fastSinNorm(sp) * modeWeight[0] * modeEnv[0] * sympMix * fundKineticMult
                fundOut += symp * 0.6
                totalOut += symp
            }
            if (torsionEnv > 1e-5 && torsionWeight > 1e-5) {
                var tp = torsionPhase + torsionInc * upperPitchMult
                if (tp >= 1.0) tp -= floor(tp)
                torsionPhase = tp
                totalOut += SynthAudioCommon.fastSinNorm(tp) * torsionWeight * torsionEnv * kineticMult
                if (!inRollRamp) torsionEnv *= torsionDecayStep
            }
            lastFundOut = fundOut
            return totalOut
        }

        private fun stepMalletContact(): Double {
            if (impactAgeSec >= contactDurSec + 0.08 && clickEnv <= 1e-5) return 0.0
            // Sample-rate-normalized differentiated Hertzian contact force (zero-DC bipolar impulse, peak ~±2.22)
            val hertz = if (impactAgeSec < contactDurSec) {
                val u = impactAgeSec * invContactDurSec
                val arch = sin(PI * u)
                arch * kotlin.math.sqrt(arch.coerceAtLeast(0.0))
            } else 0.0
            val dhertz = (hertz - prevHertz) * hertzDerivNorm * rollStrikeScale
            prevHertz = hertz
            impactAgeSec += dt
            val thockDrive = if (isXylo) {
                dhertz * (0.34 + 0.50 * effHardness) * (if (isDead) 1.38 else 1.0) +
                    (if (clickEnv > 1e-4) strikeWhite() * clickEnv * (0.18 + 0.26 * effHardness) else 0.0)
            } else {
                dhertz * (0.28 + 0.42 * effHardness) * (if (isDead) 1.38 else 1.0) +
                    (if (clickEnv > 1e-4) strikeWhite() * clickEnv * (0.14 + 0.18 * effHardness) else 0.0)
            }
            val thock = thockSvf.processBandPass(thockDrive)
            val clickNoise = if (clickEnv > 1e-5) {
                val clickScale = if (isXylo) 0.04 + 1.15 * effHardness.pow(1.65) else 0.05 + 0.85 * effHardness.pow(1.45)
                val n = clickSvf.processBandPass(strikeWhite()) * clickEnv * clickScale * rollHandBright
                clickEnv *= clickStep
                n
            } else 0.0
            return thock * (if (isXylo) 0.94 + 0.76 * effHardness else 0.88 + 0.62 * effHardness) + clickNoise
        }

        private fun stepResonator(fundOut: Double, modesOut: Double, contact: Double): Double {
            if (resonatorSvf == null) return 0.0
            resBloomEnv += resBloomAlpha * (1.0 - resBloomEnv)
            // High soprano bars (> C5) radiate directly into air and couple progressively less to small tubes
            val registerGain = (1.12 - 0.55 * pitchNorm * pitchNorm).coerceIn(0.42, 1.12)
            val primary = coupled?.let { it.tube * modeWeight[0] * 2.4 }
                ?: resonatorSvf.processBandPass(fundOut + contact * 0.22)
            // Secondary resonator focuses on upper bar modes (3x on Xylo/Marimba, gourd shell formant on Balafon) without comb-phasing f0
            val upperModes = modesOut - fundOut
            val secondary = secondaryResSvf?.processBandPass(upperModes * 0.85 + fundOut * 0.20 + contact * 0.38) ?: 0.0
            // Subtle air-column compression on loud strikes prevents sterile linear tube ringing
            val tubeSum = FastDspMath.fastTanh((primary + secondary * secondaryResGain) * 1.18) * 0.85
            return tubeSum * resBloomEnv * effResMix * registerGain * 0.72
        }

        private fun softRect(x: Double): Double {
            val eps = 0.002
            return (0.5 * (x + kotlin.math.sqrt(x * x + eps * eps)) - 0.5 * eps).coerceAtLeast(0.0)
        }

        private fun stepMirlitonBuzz(fundOut: Double, resonatorOut: Double): Double {
            if (!useBuzz) return 0.0
            // Real mirliton membrane is driven by acoustic air pressure inside the calabash gourd + bar fundamental
            val velScale = 0.55 + 0.45 * dynamic
            val pressure = (resonatorOut * 0.90 + fundOut * 0.88) * velScale
            val absP = abs(pressure)
            val alpha = if (absP > buzzEnvTrack) buzzAtkAlpha else buzzRelAlpha
            buzzEnvTrack += alpha * (absP - buzzEnvTrack)
            val normTrack = buzzEnvTrack * 2.4
            val thresh = p.buzzThreshold * 0.52
            val rawGate = ((normTrack - thresh) / (thresh * 1.15 + 0.055)).coerceIn(0.0, 1.0)
            val gatedRattle = if (rawGate <= 1e-4) {
                0.0
            } else {
                // Slow organic membrane flutter modulates unilateral wax-rim stopper contact (pitch-locked kazoo buzz)
                val flutter = flutterSource?.next() ?: (rng.nextSignedDouble() * noiseRateScale)
                val buzz = buzzSource?.next() ?: (rng.nextSignedDouble() * noiseRateScale)
                buzzFlutter += buzzFlutterAlpha * (flutter - buzzFlutter)
                buzzNoiseLp += buzzNoiseAlpha * (buzz - buzzNoiseLp)
                // Smooth near-threshold membrane chatter: normalized LP flutter crossfades organically as gourd pressure drops
                val edgeBlend = ((0.45 - rawGate) / 0.45).coerceIn(0.0, 1.0)
                val normFlutter = (buzzFlutter * 18.0).coerceIn(-1.0, 1.0)
                val edgeChatter = (1.0 - edgeBlend * (0.18 - 0.16 * normFlutter)).coerceIn(0.55, 1.08)
                val gate = rawGate.pow(1.55) * edgeChatter
                val rimGap = 0.018 + normFlutter * 0.010
                val posSnap = softRect(pressure - rimGap)
                val negSnap = softRect(-pressure - rimGap * 2.4)
                // Asymmetric unilateral reed snap generates pitch-synchronous 2f0..6f0 harmonics with minimal hiss
                val contactWave = posSnap - 0.32 * negSnap + 0.55 * (posSnap * posSnap * 5.0)
                val driveGain = 9.5 + p.buzzAmount * 16.0
                val buzzHarm = FastDspMath.fastTanh(contactWave * driveGain)
                (buzzHarm * (0.94 + 0.12 * normFlutter) + buzzNoiseLp * absP * 0.14) * gate
            }
            // Always step BPFs so gourd cavity rings out naturally without retaining stale state across ROLL strokes
            val body = buzzBodyBpf!!.processBandPass(gatedRattle)
            val air = buzzAirBpf!!.processBandPass(gatedRattle)
            return (body * 0.82 + air * 0.18) * p.buzzAmount * 1.85
        }

        private fun applyWoodRoom(dry: Double): Double {
            val len = roomBuf.size
            var t1 = roomIdx - roomTap1; if (t1 < 0) t1 += len
            var t2 = roomIdx - roomTap2; if (t2 < 0) t2 += len
            var t3 = roomIdx - roomTap3; if (t3 < 0) t3 += len
            val er = roomBuf[t1] * 0.50 - roomBuf[t2] * 0.34 + roomBuf[t3] * 0.20
            val apZ = roomApBuf[roomApIdx]
            val diffused = -0.42 * er + apZ
            roomApBuf[roomApIdx] = er + 0.42 * diffused
            if (++roomApIdx == roomApLen) roomApIdx = 0
            roomLp += roomLpAlpha * (diffused - roomLp)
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
            val frames = frameBudget(offlineRate, tail.maxFrames)
            FloatRenderCapture.hintCapacity(frames)
            val out = FloatRenderCapture.shadow(frames)
            var used = frames
            val totalTicks = frames * oversample
            for (i in 0 until totalTicks) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checked()
                checkRollStrike(i)
                val modesOut = stepModes()
                val fundOut = lastFundOut
                val contact = stepMalletContact()
                val resonator = stepResonator(fundOut, modesOut, contact)
                val mirliton = stepMirlitonBuzz(fundOut, resonator)
                val t = i * dt
                val modeOnset = if (!p.refined && t < attackSec) 0.5 * (1.0 - cos(PI * (t / attackSec))) else 1.0
                val contactOnset = if (t < contactClickGuardSec) 0.5 * (1.0 - cos(PI * (t / contactClickGuardSec))) else 1.0
                val raw = (modesOut + resonator + mirliton) * modeOnset + contact * contactOnset
                // Subtle warm wood-body saturation (gain-compensated fast tanh) for rosewood/gourd cohesion
                val warm = raw * (1.0 - woodWarmth * 0.35) + FastDspMath.fastTanh(raw * (1.0 + woodWarmth * 0.85)) * (woodWarmth * 0.35)
                val dry = blockDc(warm)
                val withRoom = applyWoodRoom(dry)
                val filtered = toneSvf.process(withRoom)
                val frame = i ushr 1
                if (postChain.step(i, filtered, tail.fade(frame) * p.level * velGain)) {
                    if (out.isNotEmpty()) out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, out.getOrElse(frame) { 0.toShort() })) {
                        used = frame + 1
                        break
                    }
                }
            }
            checked()
            val result = if (FloatRenderCapture.nativeOnly()) {
                if (prefixOnly()) FloatRenderCapture.finishNative(used, exactLength = true, fadeEnd = false)
                else FloatRenderCapture.finishNative(used)
                ShortArray(0)
            } else tail.finish(out, used)
            checked()
            return result
        }
    }
}
