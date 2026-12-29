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

/**
 * Sound-design genres (+ ANY wildcard) for the [ASI] Asian Percussion, Gamelan & Taiko Ensemble Engine.
 */

enum class AsianPercGenre(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    TAIKO_MATSURI("Taiko Matsuri", "Taiko", "Thunderous Odaiko, Nagado, tight Shime-Daiko & oak rim strikes"),
    JAVANESE_GAMELAN("Javanese Gamelan", "Gamelan", "Warm ombak-beating Bonang, Kenong & blooming Gong Ageng"),
    BALINESE_KECAK("Balinese Kebyar", "Balinese", "Fast shimmering bronze beat-pairs, ceng-ceng cymbals & kendang"),
    CHINESE_OPERA_PERC("Chinese Opera Perc", "Opera", "Xiaoluo/Daluo pitch-gliding gongs, bo cymbals & wooden clacks"),
    KOREAN_SAMULNORI("Korean Samulnori", "Samul", "Janggu hourglass skin/whip, Buk barrel & Kkwaenggwari gong"),
    ZEN_TEMPLE("Zen Temple", "Zen", "Mokugyo hollow woodblock, hyoshigi clappers & meditative singing gongs"),
    OKINAWA_EISA("Okinawan Eisa & Paranku", "Okinawa", "Hand-held paranku frame drums, lively festival taiko & kane bells"),
    TIBETAN_SINGING("Tibetan Bowls & Ritual Cymbals", "Tibetan", "Deep harmonic singing bowls, tingsha bell chimes & dungchen sub"),
    INDIAN_MRIDANGAM("Carnatic Mridangam & Ghatam", "Carnatic", "Harmonic syahi membrane strokes, clay-pot ghatam thuds & kanjira bends"),
    VIETNAMESE_DAN_DA("Royal Nhac & Lithophone", "Lithophone", "Resonant stone/bamboo bars, ceremonial bronze gongs & wood clappers"),
    KABUKI_HAYASHI("Kabuki Hayashi", "Kabuki", "Tsuzumi shoulder-drum bends, sharp hyoshigi clacks & theatrical gongs"),
    BHANGRA_DHOL_PUNJAB("Bhangra Dhol & Tumbi", "Bhangra", "Booming Punjabi dhol dagga bass, sharp tilli cracks & chimta chimes"),
    THAI_PIPHAT("Thai Piphat & Ranat", "Piphat", "Hardwood ranat xylophone bars, khong wong bronze gongs & ching cymbals"),
    SHAKUHACHI_LOFI_ZEN("Lo-Fi Zen & Bamboo", "Lo-Fi Zen", "Dusty 12-bit temple woodblocks, warm singing bowls & meditative taiko"),
    ANY("Random / Any", "Any", "Randomly pick an Asian percussion style"),
    KERALA_CHENDA("Kerala Chenda", "Chenda", "Taut stick drums, bending hourglass heads and short bronze accents"),
    BIANZHONG_COURT("Bianzhong & Court Drums", "Bianzhong", "Tuned bronze bells, barrel drums, clappers and low gong swells");

    val label: String get() = displayName
    val tagline: String get() = description
}

enum class AsianPercVoice(val shortLabel: String) {
    TAIKO_BARREL("TKO"),
    TAIKO_RIM("RIM"),
    JANGGU_HEAD("JNG"),
    CHAPPA_CYMBAL("CHP"),
    MOKUGYO_WOOD("MOK"),
    HYOSHIGI_CLACK("HYO"),
    OPERA_GONG("OPR"),
    GAMELAN_BRONZE("GML")
}

data class AsianPercPatch(
    val voiceType: AsianPercVoice = AsianPercVoice.TAIKO_BARREL,
    val fundamentalHz: Float = 82f,
    val decayMs: Float = 420f,
    val ombakBeatHz: Float = 3.8f,
    val pitchGlideSemi: Float = 6.0f,
    val pitchGlideMs: Float = 65f,
    val barrelResonance: Float = 0.45f,
    val brightness: Float = 0.62f,
    val cutoffHz: Float = 6800f,
    val resonanceQ: Float = 1.5f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val level: Float = 0.88f,
    val seed: Int = 1,
    val referenceVoice: AsianReferenceVoice? = null
) {
    val supportsOmbak: Boolean
        get() = voiceType == AsianPercVoice.GAMELAN_BRONZE || voiceType == AsianPercVoice.OPERA_GONG || voiceType == AsianPercVoice.CHAPPA_CYMBAL

    fun withPunchDelta(delta: Float): AsianPercPatch = if (supportsOmbak) {
        copy(ombakBeatHz = ombakBeatHz + delta * 10f).validated()
    } else {
        copy(brightness = brightness + delta * .65f).validated()
    }

    fun validated(): AsianPercPatch = copy(
        fundamentalHz = (if (fundamentalHz.isFinite()) fundamentalHz else 82f).coerceIn(32f, 2200f),
        decayMs = (if (decayMs.isFinite()) decayMs else 420f).coerceIn(45f, 2400f),
        ombakBeatHz = (if (ombakBeatHz.isFinite()) ombakBeatHz else 3.8f).coerceIn(0f, 16f),
        pitchGlideSemi = (if (pitchGlideSemi.isFinite()) pitchGlideSemi else 6f).coerceIn(-16f, 16f),
        pitchGlideMs = (if (pitchGlideMs.isFinite()) pitchGlideMs else 65f).coerceIn(10f, 450f),
        barrelResonance = (if (barrelResonance.isFinite()) barrelResonance else 0.45f).coerceIn(0f, 1f),
        brightness = (if (brightness.isFinite()) brightness else 0.62f).coerceIn(0.05f, 1f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 6800f).coerceIn(350f, 16000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.5f).coerceIn(0.5f, 6.0f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f),
        referenceVoice = referenceVoice?.takeIf { it.engineVoice == voiceType }
    )
}

internal data class AsianGenreProfile(
    val decay: Float = 1f,
    val ombak: Float = 1f,
    val glide: Float = 1f,
    val barrel: Float = 0f,
    val brightness: Float = 0f,
    val cutoff: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val character: DriveCharacter? = null
)

internal fun AsianPercGenre.profile(): AsianGenreProfile = when (this) {
    AsianPercGenre.ANY -> AsianGenreProfile()
    AsianPercGenre.KERALA_CHENDA -> AsianGenreProfile(.93f, .74f, 1.04f, .06f, .08f, 1.08f, 1.03f, .01f)
    AsianPercGenre.BIANZHONG_COURT -> AsianGenreProfile(1.09f, .48f, .80f, .03f, -.03f, .96f, 1.12f, -.02f)
    AsianPercGenre.TAIKO_MATSURI -> AsianGenreProfile(1.12f, .90f, 1.12f, .10f, .04f, .90f, 1.00f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    AsianPercGenre.JAVANESE_GAMELAN -> AsianGenreProfile(1.18f, 1.00f, .72f, .02f, -.02f, .90f, 1.12f)
    AsianPercGenre.BALINESE_KECAK -> AsianGenreProfile(.92f, 1.60f, 1.04f, .00f, .14f, 1.08f, 1.16f, .02f)
    AsianPercGenre.CHINESE_OPERA_PERC -> AsianGenreProfile(.86f, 1.18f, 1.24f, -.02f, .12f, 1.06f, 1.18f, .06f, DriveCharacter.WAVEFOLD)
    AsianPercGenre.KOREAN_SAMULNORI -> AsianGenreProfile(.80f, .84f, 1.08f, .08f, .08f, 1.04f, 1.14f, .06f, DriveCharacter.TUBE_ASYMMETRIC)
    AsianPercGenre.ZEN_TEMPLE -> AsianGenreProfile(1.30f, .58f, .62f, .16f, -.16f, .72f, 1.08f, -.01f, DriveCharacter.TAPE_WARMTH)
    AsianPercGenre.OKINAWA_EISA -> AsianGenreProfile(.74f, .82f, 1.06f, -.02f, .12f, 1.14f, 1.18f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    AsianPercGenre.TIBETAN_SINGING -> AsianGenreProfile(1.42f, .48f, .54f, .12f, -.12f, .78f, 1.04f, .00f, DriveCharacter.TAPE_WARMTH)
    AsianPercGenre.INDIAN_MRIDANGAM -> AsianGenreProfile(.94f, .70f, 1.30f, .16f, .00f, .88f, 1.22f, .04f)
    AsianPercGenre.VIETNAMESE_DAN_DA -> AsianGenreProfile(.68f, .38f, .70f, .12f, .16f, 1.08f, 1.26f, .01f)
    AsianPercGenre.KABUKI_HAYASHI -> AsianGenreProfile(.82f, 1.16f, 1.18f, .02f, .10f, 1.12f, 1.18f, .05f, DriveCharacter.WAVEFOLD)
    AsianPercGenre.BHANGRA_DHOL_PUNJAB -> AsianGenreProfile(1.02f, .76f, 1.16f, .14f, .04f, .98f, 1.10f, .10f, DriveCharacter.TUBE_ASYMMETRIC)
    AsianPercGenre.THAI_PIPHAT -> AsianGenreProfile(.78f, .92f, .86f, .06f, .14f, 1.12f, 1.20f, .03f)
    AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> AsianGenreProfile(1.20f, .52f, .58f, .18f, -.20f, .62f, .90f, .06f, DriveCharacter.TAPE_WARMTH)
}

internal fun AsianPercPatch.withGenreProfile(genre: AsianPercGenre): AsianPercPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        ombakBeatHz = if (supportsOmbak) ombakBeatHz * p.ombak else 0f,
        pitchGlideSemi = if (referenceVoice == null) pitchGlideSemi * p.glide else pitchGlideSemi,
        barrelResonance = barrelResonance + p.barrel,
        brightness = brightness + p.brightness,
        cutoffHz = cutoffHz * p.cutoff,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
}

/**
 * Pure Kotlin [ASI] Asian Percussion, Gamelan & Taiko Ensemble Synthesizer.
 *
 * Models festival Taiko barrel membranes, Korean Janggu hourglass skins,
 * Balinese/Javanese Gamelan ombak beat-pair bronze gongs, bidirectional pitch-gliding
 * Chinese opera gongs (Xiaoluo/Daluo), and carved temple woodblocks (Mokugyo/Hyoshigi).
 */
