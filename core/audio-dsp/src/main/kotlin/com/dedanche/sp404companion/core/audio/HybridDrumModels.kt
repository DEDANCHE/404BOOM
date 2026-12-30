package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Layer 1 body synthesis mode for `[HYB]`. */

enum class HybridBodyMode {
    VA_SINE,
    VA_TRI,
    VA_SAW,
    MODAL_COMB,
    SUB_FOLD
}

/** Layer 2 transient / attack synthesis mode for `[HYB]`. */
enum class HybridTransientMode {
    FM_2OP,
    HP_CLICK,
    NOISE_SNAP,
    CHIRP_ZAP
}

/** Layer 3 noise / texture generator mode for `[HYB]`. */
enum class HybridNoiseMode(val tag: String) {
    WHITE("WHT"), PINK("PNK"), BROWN("BRN"), LFSR("LFS"),
    BLUE("BLU"), VIOLET("VIO"), METAL("MTL"), GRAIN("GRN")
}

/** Layer 3 resonant multimode filter type for `[HYB]`. */
enum class HybridFilterMode {
    LP,
    BP,
    HP
}

enum class HybridDrumGenre(val displayName: String, val shortLabel: String, val description: String) {
    BOOM_BAP_NY("NY Boom Bap", "Boom Bap", "Short kicks, dry wooden snares & tight hats"),
    SP1200_GRIME("SP-1200 Grime", "SP-1200", "Tight knocks, sharp attacks & gritty breaks"),
    DUSTY_LOFI("Dusty Lo-Fi", "Lo-Fi", "Warm pink/brown noise & soft tape drive"),
    JAZZ_HOP("Jazz Hop", "Jazz Hop", "Acoustic modal snares, brushed hats & gentle swing texture"),
    UK_GARAGE("UK Garage / 2-Step", "UKG", "Tight FM 2-op rims, round VA kicks & crisp BP hats"),
    JUNGLE_BREAK("Jungle / Breakbeat", "Jungle", "Snappy modal breaks, fast decays & subtle LFSR grit"),
    DUB_TECHNO("Dub Techno", "Dub Tech", "Deep VA sub body, dark resonant comb & filtered hiss"),
    INDUSTRIAL_EBM("Industrial / EBM", "Indust", "Metallic FM clang, comb pipes, LFSR grit & hard drive"),
    ELECTRO_DETROIT("Electro / Detroit", "Electro", "Punchy pitch-env VA kicks & sharp metallic FM hits"),
    IDM_GLITCH("IDM / Glitch", "IDM", "Extreme non-integer FM ratios, short combs & chip noise"),
    AMAPIANO_SHATTA("Amapiano / Shatta", "Ama/Sht", "Woody modal logs, tight VA kicks & dusty shakers"),
    TRAP_PHONK("Trap / Phonk", "Phonk", "Deep sub body, dry click snaps & gritty cowbell FM"),
    HOODTRAP_JERSEY("Hoodtrap / Jersey", "Hood/Jrs", "Clipped jersey kicks, ultra-dry jerk snares, woody rims & bright hats"),
    DRILL("UK / NY Drill", "Drill", "Focused sub kicks, high-cracked 269 Hz drill snares, counter-rims & razor hats"),
    NEO_SOUL("Neo-Soul / R&B", "Neo-Soul", "Soft low kicks, damped snares, warm rims and loose hats"),
    BIG_BEAT("Big Beat", "Big Beat", "Fuzzy break kicks, broad snares and splashing crash accents"),
    BAILE_FUNK("Baile Funk / Carioca", "Baile", "Tamborzao chest kicks, dry slap snares, woody agogos & sharp hats"),
    SHATTA_BOUYON("Shatta / Bouyon", "Shatta", "Dry Caribbean punch kicks, snapping rims, clipped claps & bright shakers"),
    PLUGGNB_RAGE("Pluggnb / Rage", "Rage", "Hard-clipped sub kicks, thin laser snares, airy hats & crisp zaps"),
    ANY("Random Hybrid", "Any", "Randomly pick any [HYB] genre");

    val label: String get() = displayName

    fun suggestedBpm(): Int = when (this) {
        BOOM_BAP_NY -> 92
        SP1200_GRIME -> 90
        DUSTY_LOFI -> 78
        JAZZ_HOP -> 84
        UK_GARAGE -> 134
        JUNGLE_BREAK -> 172
        DUB_TECHNO -> 122
        INDUSTRIAL_EBM -> 132
        ELECTRO_DETROIT -> 126
        IDM_GLITCH -> 142
        AMAPIANO_SHATTA -> 110
        TRAP_PHONK -> 136
        HOODTRAP_JERSEY -> 144
        DRILL -> 142
        NEO_SOUL -> 86
        BIG_BEAT -> 126
        BAILE_FUNK -> 130
        SHATTA_BOUYON -> 108
        PLUGGNB_RAGE -> 148
        ANY -> 92
    }
}

/**
 * Pure-JVM parameter patch for the `[HYB]` Hybrid 3-Layer Drum Voice:
 * - Layer 1 (Body): VA (`sine`/`tri`/`saw` + fast exponential pitch env) or compact 4-mode/comb modal bank.
 * - Layer 2 (Transient): short 2-operator FM pair (non-integer ratio, fast mod decay) or HP click impulse.
 * - Layer 3 (Noise/Texture): eight seeded textures through a resonant multimode SVF.
 * - Output color: SP-1200-style clock reduction (sub-protected on kicks), gentle 12-bit grit & soft tape drive.
 */
data class HybridDrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val baseHz: Float = 120f,
    val decayMs: Float = 180f,
    val toneHz: Float = 4000f,
    val bodyMode: HybridBodyMode = HybridBodyMode.VA_SINE,
    val bodyMix: Float = 0.85f,
    val pitchEnvSemis: Float = 24f,
    val pitchEnvMs: Float = 26f,
    val modalQ: Float = 26f,
    val combMix: Float = 0.28f,
    val transientMode: HybridTransientMode = HybridTransientMode.HP_CLICK,
    val attackMix: Float = 0.45f,
    val fmRatio: Float = 2.71f,
    val fmIndex: Float = 3.2f,
    val fmDecayMs: Float = 16f,
    val noiseMode: HybridNoiseMode = HybridNoiseMode.PINK,
    val filterMode: HybridFilterMode = HybridFilterMode.BP,
    val filterQ: Float = 1.1f,
    val noiseMix: Float = 0.35f,
    val noiseDecayRatio: Float = 1.15f,
    val microDelayMs: Float = 0f,
    val grit: Float = 0.22f,
    val sampleRateReductionHz: Float = 26040f,
    val level: Float = 0.88f,
    val seed: Int = 1993,
    val voicingId: Int = 0,
    val stroke: Int = 0,
    val density: Float = .5f,
    val roughness: Float = .5f,
    val familySeed: Int = 0,
    val filterEnvSemi: Float = 0f
) {
    val strokes: List<String> get() = strokesByVoice[voice.ordinal]

    private companion object {
        // Validation runs on every hit. Share the immutable labels across patches.
        val strokesByVoice = Array(DrumVoice.entries.size) { index ->
            when (DrumVoice.entries[index]) {
                DrumVoice.CYMBAL -> listOf("BOW", "BELL", "EDGE", "CRASH")
                DrumVoice.CLOSED_HAT -> listOf("TIGHT", "LOOSE", "PEDAL")
                DrumVoice.OPEN_HAT -> listOf("OPEN", "HALF", "WIDE")
                DrumVoice.TOM -> listOf("FLOOR", "RACK", "DAMP", "LOG")
                DrumVoice.SNARE -> listOf("CENTER", "OFFSET", "EDGE")
                DrumVoice.KICK -> listOf("PUNCH", "SUB", "SHORT")
                DrumVoice.RIMSHOT -> listOf("WOOD", "STEEL", "STICK")
                DrumVoice.CLAP -> listOf("2 HANDS", "4 HANDS", "6 HANDS")
                DrumVoice.SHAKER -> listOf("FWD", "BACK")
                else -> emptyList()
            }
        }
    }

    fun validated(): HybridDrumPatch = copy(
        stroke = stroke.coerceIn(0, strokes.lastIndex.coerceAtLeast(0)),
        density = if (density.isFinite()) density.coerceIn(0f, 1f) else .5f,
        roughness = if (roughness.isFinite()) roughness.coerceIn(0f, 1f) else .5f,
        baseHz = if (baseHz.isFinite()) baseHz.coerceIn(28f, 14000f) else 120f,
        decayMs = if (decayMs.isFinite()) decayMs.coerceIn(20f, 2400f) else 180f,
        toneHz = if (toneHz.isFinite()) toneHz.coerceIn(120f, 19000f) else 4000f,
        bodyMix = if (bodyMix.isFinite()) bodyMix.coerceIn(0f, 1f) else 0.8f,
        pitchEnvSemis = if (pitchEnvSemis.isFinite()) pitchEnvSemis.coerceIn(0f, 48f) else 0f,
        pitchEnvMs = if (pitchEnvMs.isFinite()) pitchEnvMs.coerceIn(2f, 180f) else 24f,
        modalQ = if (modalQ.isFinite()) modalQ.coerceIn(4f, 120f) else 26f,
        combMix = if (combMix.isFinite()) combMix.coerceIn(0f, 1f) else 0.25f,
        attackMix = if (attackMix.isFinite()) attackMix.coerceIn(0f, 1f) else 0.45f,
        fmRatio = if (fmRatio.isFinite()) fmRatio.coerceIn(0.5f, 9.5f) else 2.71f,
        fmIndex = if (fmIndex.isFinite()) fmIndex.coerceIn(0f, 10f) else 3f,
        fmDecayMs = if (fmDecayMs.isFinite()) fmDecayMs.coerceIn(2f, 120f) else 16f,
        filterQ = if (filterQ.isFinite()) filterQ.coerceIn(0.5f, 6.5f) else 1.1f,
        noiseMix = if (noiseMix.isFinite()) noiseMix.coerceIn(0f, 1f) else 0.35f,
        noiseDecayRatio = if (noiseDecayRatio.isFinite()) noiseDecayRatio.coerceIn(0.15f, 2.5f) else 1.0f,
        microDelayMs = if (microDelayMs.isFinite()) microDelayMs.coerceIn(0f, 18f) else 0f,
        grit = if (grit.isFinite()) grit.coerceIn(0f, 1f) else 0.22f,
        sampleRateReductionHz = if (sampleRateReductionHz.isFinite()) sampleRateReductionHz.coerceIn(10000f, 48000f) else 26040f,
        level = if (level.isFinite()) level.coerceIn(0f, 1f) else 0.88f,
        filterEnvSemi = if (filterEnvSemi.isFinite()) filterEnvSemi.coerceIn(-36f, 48f) else 0f
    )
}

