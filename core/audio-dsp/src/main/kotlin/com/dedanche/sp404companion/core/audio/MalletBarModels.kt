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
    VIBRAPHONE("VIB", "Vibraphone"),
    HANDPAN("HNP", "Handpan")
}

enum class MusicBoxProfile { STANDARD, ANTIQUE, BROKEN, TOY }

enum class MalletGlissPreset(val shortLabel: String, val steps: List<Int>) {
    ASC("ASC", listOf(2, 4, 5, 7)),
    DESC("DESC", listOf(-2, -4, -5, -7)),
    PENT("PENT", listOf(2, 5, 7, 12)),
    CHORD("CHRD", listOf(3, 7, 10, 12)),
    OCT("OCT", listOf(5, 7, 12, 19))
}

enum class MalletArticulation(val shortLabel: String, val label: String) {
    SINGLE("1HIT", "Single Hit"),
    DEAD_STROKE("DEAD", "Dead Stroke"),
    ROLL("ROLL", "Mallet Roll"),
    SOFT("SOFT", "Soft Strike"),
    HARD("HARD", "Hard Accent"),
    FLAM("FLAM", "Flam"),
    GLISS("GLISS", "Glissando"),
    TREMOLO("TREMOLO", "Tremolo"),
    MUTE("MUTE", "Partial Mute"),
    BOWED("BOW", "Bowed Sustain");

    val suffix: String get() = when (this) {
        SINGLE -> ""
        DEAD_STROKE -> " D"
        ROLL -> " R"
        BOWED -> " BW"
        else -> " " + shortLabel.take(2)
    }

    /** Preserves dynamic contrast through KitHeadroom RMS normalization. */
    val headroomOffsetDb: Float get() = when (this) {
        SINGLE, ROLL, GLISS, TREMOLO -> 0f
        DEAD_STROKE -> -1.2f
        SOFT -> -2.8f
        HARD -> 1.6f
        FLAM -> 0.4f
        MUTE -> -1.6f
        BOWED -> -1.0f
    }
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
    VIB_DARK("Dark Wool Vibraphone", "VIB Dark", "Ultra-soft wool mallets, dark filtered aluminum & slow dreamy paddles"),
    HNP_KURD("Handpan Kurd", "HNP Kurd", "Warm nitrided steel dome with harmonic 1:2:3 fields & Gu cavity"),
    HNP_CELTIC("Handpan Celtic", "HNP Celt", "Bright stainless handpan with lush octave & fifth shimmer"),
    HNP_DEEP("Handpan Deep", "HNP Deep", "Low-register bass handpan with resonant Helmholtz Gu bloom"),
    HNP_MUTED("Handpan Muted", "HNP Mute", "Dry palm-muted handpan percussive tone-field plucks"),
    HNP_AMBIENT("Handpan Ambient", "HNP Amb", "Long crystalline stainless sustain for atmospheric pads & beds")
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
        MalletGenre.HNP_KURD, MalletGenre.HNP_CELTIC, MalletGenre.HNP_DEEP,
        MalletGenre.HNP_MUTED, MalletGenre.HNP_AMBIENT -> MalletInstrument.HANDPAN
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
    MalletGenre.HNP_DEEP, MalletGenre.HNP_AMBIENT -> 88
    MalletGenre.HNP_KURD, MalletGenre.HNP_CELTIC -> 96
    MalletGenre.HNP_MUTED -> 104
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
    val renderVersion: Int = MalletBarSynth.REFINED_VERSION,
    val material: MalletMaterial = MalletMaterial.standard(instrument),
    val stagePosition: Float = 0f,
    val glissSteps: List<Int> = listOf(2, 4, 5, 7),
    val lowerBarHz: Float = 0f,
    val upperBarHz: Float = 0f,
    val bodySeed: Int = 0,
    val vibMotorHz: Float? = null,
    val vibMotorDepth: Float? = null,
    val hasMembrane: Boolean = instrument == MalletInstrument.MARIMBA && buzzAmount > 0f
) {
    val stageWidth: Float get() = ((fundamentalHz - 80f) / 160f).coerceIn(0f, 1f)
    val refined: Boolean get() = renderVersion == MalletBarSynth.REFINED_VERSION
    val cabinetSeed: Int get() = if (bodySeed != 0) bodySeed else seed
    val motorSettingHz: Float get() = vibMotorHz ?: 0f
    val motorSettingDepth: Float get() = vibMotorDepth ?: (0.38f + 0.34f * resonatorMix)
    val motorHz: Float get() =
        if (instrument == MalletInstrument.VIBRAPHONE && articulation != MalletArticulation.DEAD_STROKE) motorSettingHz else 0f
    val motorDepth: Float get() = if (motorHz > 0f) motorSettingDepth else 0f
    val buzzControlAvailable: Boolean get() =
        instrument == MalletInstrument.BALAFON ||
        instrument == MalletInstrument.KALIMBA ||
        (instrument == MalletInstrument.MARIMBA && (hasMembrane || buzzAmount > 0f))
    // Preserve the on-disk units of wooden patches while reporting a common T60.
    val decayFactor: Float get() = if (instrument.usesWoodDecay()) WOOD_T60_FACTOR else 1f
    val decayT60Ms: Float get() = decayMs * decayFactor

    fun retunedName(name: String, newHz: Float): String {
        fun note(hz: Float) = Sub808Synth.noteName((69 + 12 * kotlin.math.log2(hz / 440.0)).roundToInt())
        val suffix = articulation.suffix.takeIf { name.endsWith(it) }.orEmpty()
        val base = name.dropLast(suffix.length)
        val token = base.substringAfterLast(' ')
        if (token != note(fundamentalHz)) return name
        return base.dropLast(token.length) + note(newHz) + suffix
    }

    val resolvedMusicBoxProfile: MusicBoxProfile
        get() = musicBoxProfile ?: MusicBoxProfile.STANDARD

    fun stageLabel(): String {
        val pct = (stagePosition * 100f).roundToInt()
        return when {
            pct <= -5 -> "L${-pct}"
            pct >= 5 -> "R$pct"
            else -> "CTR"
        }
    }

    fun glissPresetLabel(): String =
        MalletGlissPreset.entries.firstOrNull { it.steps == glissSteps }?.shortLabel ?: "CUST"

    fun rerollStrike(random: Random): MalletBarPatch {
        fun offset(radius: Float) = (2f * random.nextFloat() - 1f) * radius
        return copy(
            seed = random.nextInt(1, Int.MAX_VALUE),
            bodySeed = cabinetSeed,
            malletHardness = malletHardness + offset(.18f),
            strikePosition = strikePosition + offset(.10f),
            toneHz = toneHz * (1f + offset(.16f)),
            decayMs = decayMs * (1f + offset(.19f)),
            resonatorMix = resonatorMix + offset(.09f),
            buzzAmount = buzzAmount * (1f + offset(.20f))
        ).validated()
    }

    fun validated(): MalletBarPatch = copy(
        material = if (material.instrument == instrument) material else MalletMaterial.standard(instrument),
        stagePosition = stagePosition.bounded(0f, -1f, 1f),
        glissSteps = glissSteps.also { require(it.size == 4 && it.all { step -> step in -48..48 }) },
        lowerBarHz = lowerBarHz.bounded(0f, 0f, 3520f),
        upperBarHz = upperBarHz.bounded(0f, 0f, 3520f),
        fundamentalHz = fundamentalHz.bounded(261.63f, 55f, 3520f),
        decayMs = decayMs.bounded(185f, 24f, if (instrument.usesWoodDecay()) 5500f / WOOD_T60_FACTOR else 4000f),
        malletHardness = malletHardness.bounded(0.36f, 0.05f, 1f),
        strikePosition = strikePosition.bounded(0.36f, 0.08f, 0.50f),
        resonatorMix = resonatorMix.bounded(0.42f, 0f, 1f),
        resonatorQ = resonatorQ.bounded(4.3f, 1.5f, 12f),
        resonatorDetune = resonatorDetune.bounded(1f, 0.94f, 1.06f),
        hasMembrane = instrument == MalletInstrument.MARIMBA && buzzControlAvailable,
        buzzAmount = if (buzzControlAvailable) buzzAmount.bounded(0f, 0f, 1f) else 0f,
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
    ).also { require(it.refined) { "Unsupported MLT render version" } }
}

internal val WOOD_T60_FACTOR = kotlin.math.ln(1000.0).toFloat()

internal fun MalletInstrument.usesWoodDecay(): Boolean =
    this == MalletInstrument.MARIMBA || this == MalletInstrument.XYLOPHONE || this == MalletInstrument.BALAFON

/**
 * Pure Kotlin Physical-Modeling Mallet Synthesizer (`[MLT]`):
 * Marimba (`1:4:10`), Xylophone (`1:3:6`), and West African Balafon (`1:3.82:7.55` + mirliton buzz).
 *
 * Uses a private session class with small helper methods to stay 100% immune to Android ART DEX register pressure.
 */
