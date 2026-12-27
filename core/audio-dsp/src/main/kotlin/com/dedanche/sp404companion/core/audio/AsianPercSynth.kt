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

private data class AsianGenreProfile(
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

private fun AsianPercGenre.profile(): AsianGenreProfile = when (this) {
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
object AsianPercSynth {
    private val SR get() = OfflineRenderRate.current
    private const val MODE_COUNT = 7
    private val MOD_SOURCE = IntArray(MODE_COUNT) { (it + 2) % MODE_COUNT }
    private val TAIKO_AZIM = intArrayOf(0, 1, 2, 0, 3, 1, 2)
    private val TAIKO_ROOTS = doubleArrayOf(2.4048, 3.8317, 5.1356, 5.5201, 6.3802, 7.0156, 8.4172)

    /** Convergent Bessel J_m(x) series for membrane strike radii (accurate < 1e-12 for |x| <= 4.5). */
    private fun besselJ(order: Int, x: Double): Double {
        val half = x * 0.5
        val negHalfSq = -(half * half)
        var fact = 1.0
        for (i in 2..order) fact *= i
        var term = half.pow(order) / fact
        var sum = term
        for (k in 1..12) {
            term *= negHalfSq / (k * (order + k))
            sum += term
            if (abs(term) < 1e-13) break
        }
        return sum
    }

    fun resolveGenre(genre: AsianPercGenre, random: Random): AsianPercGenre {
        if (genre != AsianPercGenre.ANY) return genre
        return AsianPercGenre.entries.filter { it != AsianPercGenre.ANY }.random(random)
    }

    fun randomPatch(
        voiceType: AsianPercVoice,
        genre: AsianPercGenre = AsianPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): AsianPercPatch {
        val g = resolveGenre(genre, random)
        val subMidi = MusicalScale.subKickMidiNote(24 + Math.floorMod(rootNote, 12))
        AsianEnsembles.single(g, voiceType, subMidi, scale, random)?.let { return it }
        val seed = random.nextInt(1, 999999)
        val spec = when (voiceType) {
            AsianPercVoice.TAIKO_BARREL -> floatArrayOf(46f, 230f, 440f, 8.5f, 0.65f, 0.56f, 4200f)
            AsianPercVoice.TAIKO_RIM -> floatArrayOf(420f, 920f, 92f, 0f, 0.34f, 0.90f, 9600f)
            AsianPercVoice.JANGGU_HEAD -> floatArrayOf(75f, 410f, 245f, 5.5f, 0.42f, 0.72f, 6400f)
            AsianPercVoice.CHAPPA_CYMBAL -> floatArrayOf(640f, 1620f, 340f, 0f, 0.20f, 0.88f, 12200f)
            AsianPercVoice.MOKUGYO_WOOD -> floatArrayOf(260f, 780f, 145f, 0f, 0.70f, 0.72f, 5800f)
            AsianPercVoice.HYOSHIGI_CLACK -> floatArrayOf(820f, 1640f, 92f, 0f, 0.28f, 0.94f, 10800f)
            AsianPercVoice.OPERA_GONG -> floatArrayOf(280f, 920f, 540f, if (random.nextBoolean()) 4.8f else -4.6f, 0.38f, 0.84f, 9200f)
            AsianPercVoice.GAMELAN_BRONZE -> floatArrayOf(92f, 1180f, 780f, 0f, 0.48f, 0.74f, 8600f)
        }
        val minHz = spec[0]
        val maxHz = spec[1]
        val baseDecay = spec[2]
        val baseGlide = spec[3]
        val baseBarrel = spec[4]
        val baseBright = spec[5]
        val baseCut = spec[6]
        val hz = percussionScaleHz(subMidi + random.nextInt(0, 36), subMidi, scale, minHz, maxHz)
        val ombak = when (g) {
            AsianPercGenre.BALINESE_KECAK -> 5.8f + random.nextFloat() * 3.2f
            AsianPercGenre.JAVANESE_GAMELAN, AsianPercGenre.THAI_PIPHAT -> 2.4f + random.nextFloat() * 2.4f
            AsianPercGenre.ZEN_TEMPLE, AsianPercGenre.TIBETAN_SINGING, AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> 1.2f + random.nextFloat() * 2.0f
            else -> 2.2f + random.nextFloat() * 4.0f
        }
        val vintage = when {
            g == AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> VintageMode.VINTAGE_12BIT
            random.nextInt(6) == 0 -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (g) {
            AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.OKINAWA_EISA, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.BHANGRA_DHOL_PUNJAB -> DriveCharacter.TUBE_ASYMMETRIC
            AsianPercGenre.CHINESE_OPERA_PERC, AsianPercGenre.KABUKI_HAYASHI -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.entries[random.nextInt(3)]
        }
        val glide = if (baseGlide == 0f) 0f else baseGlide * (0.65f + random.nextFloat() * 0.70f)
        return AsianPercPatch(
            voiceType = voiceType,
            fundamentalHz = hz,
            decayMs = baseDecay * (0.68f + random.nextFloat() * 0.68f),
            ombakBeatHz = if (voiceType == AsianPercVoice.GAMELAN_BRONZE || voiceType == AsianPercVoice.OPERA_GONG || voiceType == AsianPercVoice.CHAPPA_CYMBAL) ombak else 0f,
            pitchGlideSemi = glide,
            pitchGlideMs = (24f + random.nextFloat() * 115f),
            barrelResonance = (baseBarrel + (random.nextFloat() - 0.5f) * 0.28f).coerceIn(0.10f, 0.94f),
            brightness = (baseBright + (random.nextFloat() - 0.5f) * 0.26f).coerceIn(0.18f, 0.98f),
            cutoffHz = (baseCut * (if (g == AsianPercGenre.SHAKUHACHI_LOFI_ZEN) 0.72f else 1.0f) * (0.76f + random.nextFloat() * 0.46f)).coerceIn(900f, 14500f),
            resonanceQ = 1.0f + random.nextFloat() * 1.9f,
            drive = 0.12f + random.nextFloat() * 0.30f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = seed
        ).withGenreProfile(g).let { p ->
            if (SynthesisRenderProfile.current.expressive) p.acousticStrike(0, p.acousticSource("")) else p
        }
    }

    fun generateRandomAsianPercKit(
        genre: AsianPercGenre = AsianPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val g = resolveGenre(genre, random)
        val subMidi = MusicalScale.subKickMidiNote(24 + Math.floorMod(rootNote, 12))
        AsianEnsembles.prepare(g, subMidi, scale, random, checked)?.let { ensemble ->
            return renderEnsemble(ensemble, g, subMidi, scale, activePadIndices, checked)
        }
        val scaleNotes = List(24) { subMidi + (it / scale.intervals.size) * 12 + scale.intervals[it % scale.intervals.size] }
        fun pickScaleMidi(minIdx: Int, maxIdx: Int): Int {
            val lo = minIdx.coerceIn(0, scaleNotes.lastIndex)
            val hi = maxIdx.coerceIn(lo, scaleNotes.lastIndex)
            return scaleNotes[random.nextInt(lo, hi + 1)]
        }

        val odaikoHz = Sub808Synth.midiToHz(subMidi).toFloat()
        val nagadoMidi = pickScaleMidi(3, 6)
        val shimeMidi = pickScaleMidi(7, 11)
        val bonangLoMidi = pickScaleMidi(12, 16)
        val bonangHiMidi = pickScaleMidi(15, 20)
        val bonangLoHz = percussionScaleHz(bonangLoMidi, subMidi, scale, 280f, 620f)
        val bonangHiHz = percussionScaleHz(bonangHiMidi, subMidi, scale, maxOf(420f, bonangLoHz * 1.01f), 1240f)
        val kenongMidi = pickScaleMidi(8, 13)
        val gongAgengMidi = pickScaleMidi(4, 7)

        val ombakRate = when (g) {
            AsianPercGenre.BALINESE_KECAK -> 6.8f
            AsianPercGenre.JAVANESE_GAMELAN, AsianPercGenre.THAI_PIPHAT -> 3.2f
            AsianPercGenre.ZEN_TEMPLE, AsianPercGenre.TIBETAN_SINGING, AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> 2.1f
            AsianPercGenre.VIETNAMESE_DAN_DA -> 1.4f
            AsianPercGenre.KABUKI_HAYASHI -> 4.6f
            else -> 4.1f
        }
        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (g) {
            AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.OKINAWA_EISA, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.BHANGRA_DHOL_PUNJAB -> DriveCharacter.TUBE_ASYMMETRIC
            AsianPercGenre.CHINESE_OPERA_PERC, AsianPercGenre.KABUKI_HAYASHI -> DriveCharacter.WAVEFOLD
            else -> if (random.nextInt(4) == 0) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH
        }
        val driveBase = when (g) {
            AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.OKINAWA_EISA, AsianPercGenre.BHANGRA_DHOL_PUNJAB -> 0.28f
            AsianPercGenre.INDIAN_MRIDANGAM, AsianPercGenre.KABUKI_HAYASHI -> 0.24f
            AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> 0.26f
            else -> 0.18f
        }
        fun nextSeed() = random.nextInt(1, 999999)
        fun vary(base: Float, pct: Float) = base * (1f + (random.nextFloat() * 2f - 1f) * pct)
        fun tuned(hz: Float) = (hz * 2.0.pow(random.nextDouble(-4.0, 4.0) / 1200.0)).toFloat()

        val isGamelan = g == AsianPercGenre.JAVANESE_GAMELAN
        val isBalinese = g == AsianPercGenre.BALINESE_KECAK
        val isOpera = g == AsianPercGenre.CHINESE_OPERA_PERC
        val isSamul = g == AsianPercGenre.KOREAN_SAMULNORI
        val isZen = g == AsianPercGenre.ZEN_TEMPLE || g == AsianPercGenre.SHAKUHACHI_LOFI_ZEN
        val isOkinawa = g == AsianPercGenre.OKINAWA_EISA
        val isTibetan = g == AsianPercGenre.TIBETAN_SINGING
        val isCarnatic = g == AsianPercGenre.INDIAN_MRIDANGAM
        val isVietnam = g == AsianPercGenre.VIETNAMESE_DAN_DA
        val isKabuki = g == AsianPercGenre.KABUKI_HAYASHI
        val isBhangra = g == AsianPercGenre.BHANGRA_DHOL_PUNJAB
        val isPiphat = g == AsianPercGenre.THAI_PIPHAT
        val isLofiZen = g == AsianPercGenre.SHAKUHACHI_LOFI_ZEN

        val pad0Name = when (g) {
            AsianPercGenre.JAVANESE_GAMELAN -> "Kendang Ageng"
            AsianPercGenre.BALINESE_KECAK -> "Kendang Lanang"
            AsianPercGenre.CHINESE_OPERA_PERC -> "Dagu Bass"
            AsianPercGenre.KOREAN_SAMULNORI -> "Buk Barrel"
            AsianPercGenre.ZEN_TEMPLE -> "Temple Taiko"
            AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> "LoFi Odaiko"
            AsianPercGenre.OKINAWA_EISA -> "Ufudaiko Sub"
            AsianPercGenre.TIBETAN_SINGING -> "Nga Ritual Sub"
            AsianPercGenre.INDIAN_MRIDANGAM -> "Thoppi Bass"
            AsianPercGenre.VIETNAMESE_DAN_DA -> "Trong Chau"
            AsianPercGenre.KABUKI_HAYASHI -> "O-Daiko Stage"
            AsianPercGenre.BHANGRA_DHOL_PUNJAB -> "Dhol Dagga"
            AsianPercGenre.THAI_PIPHAT -> "Taphon Bass"
            else -> "Odaiko Boom"
        }
        val pad1Name = when (g) {
            AsianPercGenre.JAVANESE_GAMELAN -> "Kendang Ciblon"
            AsianPercGenre.BALINESE_KECAK -> "Kendang Wadon"
            AsianPercGenre.CHINESE_OPERA_PERC -> "Bangu Snap"
            AsianPercGenre.KOREAN_SAMULNORI -> "Buk Rim"
            AsianPercGenre.ZEN_TEMPLE -> "Mokugyo Lo"
            AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> "Bamboo Thump"
            AsianPercGenre.OKINAWA_EISA -> "Paranku Open"
            AsianPercGenre.TIBETAN_SINGING -> "Damaru Thump"
            AsianPercGenre.INDIAN_MRIDANGAM -> "Ghatam Pot"
            AsianPercGenre.VIETNAMESE_DAN_DA -> "Trong Com"
            AsianPercGenre.KABUKI_HAYASHI -> "Otsuzumi Lo"
            AsianPercGenre.BHANGRA_DHOL_PUNJAB -> "Dhol Tilli"
            AsianPercGenre.THAI_PIPHAT -> "Klong That"
            else -> "Nagado Don"
        }
        val pad2Name = when {
            isOpera -> "Bangu High"
            isSamul -> "Sogo Drum"
            isOkinawa -> "Paranku Tight"
            isCarnatic -> "Valanthalai"
            isKabuki -> "Kotsuzumi Pon"
            isBhangra -> "Dholak Slap"
            isPiphat -> "Taphon Tight"
            else -> "Shime-Daiko"
        }
        val pad3Name = when {
            isOkinawa -> "Paranku Rim"
            isOpera -> "Bangu Edge"
            isCarnatic -> "Ghatam Rim"
            isSamul -> "Buk Fuchi Rim"
            isBhangra -> "Dhol Rim"
            isKabuki -> "Tsuke Clack"
            else -> "Taiko Ka Rim"
        }
        val pad4Name = when {
            isCarnatic -> "Mridangam Gum"
            isGamelan || isBalinese -> "Kendang Ketip"
            isTibetan -> "Damaru Lo"
            isVietnam -> "Trong Bong Lo"
            isKabuki -> "Kotsuzumi Po"
            isBhangra -> "Dholak Bass"
            isPiphat -> "Taphon Mid"
            else -> "Janggu Kung"
        }
        val pad5Name = when {
            isCarnatic -> "Mridangam Cha"
            isGamelan || isBalinese -> "Kendang Tak"
            isTibetan -> "Damaru Hi"
            isVietnam -> "Trong Bong Hi"
            isKabuki -> "Kotsuzumi Ta"
            isBhangra -> "Dholak Snap"
            isPiphat -> "Taphon Snap"
            else -> "Janggu Chae"
        }
        val pad6Name = when {
            isBalinese -> "Ceng-Ceng Cls"
            isOpera -> "Naobo Cls"
            isTibetan -> "Tingsha Mute"
            isCarnatic -> "Manjira Cls"
            isBhangra -> "Chimta Cls"
            isPiphat -> "Ching Chap"
            else -> "Chappa Closed"
        }
        val pad7Name = when {
            isBalinese -> "Ceng-Ceng Opn"
            isOpera -> "Naobo Crash"
            isTibetan -> "Tingsha Ring"
            isCarnatic -> "Manjira Open"
            isBhangra -> "Chimta Shk"
            isPiphat -> "Ching Ring"
            else -> "Chappa Open"
        }
        val pad8Name = when {
            isLofiZen -> "Dust Mokugyo"
            isZen -> "Mokugyo Mid"
            isOpera -> "Ban Clapper"
            isVietnam -> "Song Lang"
            isCarnatic -> "Morsing Plk"
            isPiphat -> "Ranat Ek Lo"
            isKabuki -> "Hyoshigi Lo"
            else -> "Mokugyo"
        }
        val pad9Name = when {
            isZen -> "Mokugyo Hi"
            isOkinawa -> "Sanba Clack"
            isVietnam -> "Sinh Tien"
            isPiphat -> "Ranat Ek Hi"
            isBhangra -> "Kato Clack"
            else -> "Hyoshigi"
        }
        val pad10Name = when {
            isSamul -> "Kkwaenggwari"
            isBalinese -> "Kempli Gong"
            isCarnatic -> "Kanjira Up"
            isOkinawa -> "Surigane Up"
            isKabuki -> "Atarigane"
            isBhangra -> "Tumbi Bend"
            isPiphat -> "Khong Wong Lo"
            else -> "Xiaoluo Up"
        }
        val pad11Name = when {
            isSamul -> "Jing Gong"
            isCarnatic -> "Kanjira Down"
            isTibetan -> "Rolmo Cymbal"
            isKabuki -> "Dora Gong"
            isPiphat -> "Khong Wong Hi"
            else -> "Daluo Down"
        }
        val pad12Name = when {
            isBalinese -> "Reyong Lo"
            isZen || isTibetan -> "Rin Bowl Lo"
            isVietnam -> "Dan Da Stone1"
            isPiphat -> "Ranat Thum Lo"
            isBhangra -> "Bhangra Bell Lo"
            isOkinawa -> "Kutu Bell Lo"
            isSamul -> "Sogo Bell Lo"
            isKabuki -> "Kagura Suzu Lo"
            isCarnatic -> "Jalra Chime Lo"
            else -> "Bonang Lo"
        }
        val pad13Name = when {
            isBalinese -> "Gangsa Hi"
            isZen || isTibetan -> "Rin Bowl Hi"
            isVietnam -> "Dan Da Stone2"
            isPiphat -> "Ranat Thum Hi"
            isBhangra -> "Bhangra Bell Hi"
            isOkinawa -> "Kutu Bell Hi"
            isSamul -> "Sogo Bell Hi"
            isKabuki -> "Kagura Suzu Hi"
            isCarnatic -> "Jalra Chime Hi"
            else -> "Bonang Hi"
        }
        val pad14Name = when {
            isBalinese -> "Kajar"
            isZen || isTibetan -> "Keisu Bowl"
            isVietnam -> "T'rung Bamboo"
            isPiphat -> "Mong Gong"
            isBhangra -> "Dhol Drone"
            isOkinawa -> "Sanshin Chime"
            isSamul -> "Jing Mid"
            isKabuki -> "Kane Bell"
            isCarnatic -> "Talam Bell"
            else -> "Kenong"
        }
        val pad15Name = when {
            isGamelan || isBalinese -> "Gong Ageng"
            isZen || isTibetan -> "Temple Gong"
            isVietnam -> "Cong Chieng"
            isPiphat -> "Khong Chai"
            isBhangra -> "Bhangra Gong"
            isOkinawa -> "Eisa Gong"
            isSamul -> "Jing Low Gong"
            isKabuki -> "O-Dora Gong"
            isCarnatic -> "Sankh Drone"
            else -> "Gong Ageng"
        }

        val pad1Voice = when {
            isZen -> AsianPercVoice.MOKUGYO_WOOD
            isSamul -> AsianPercVoice.TAIKO_RIM
            isVietnam || isKabuki || isBhangra -> AsianPercVoice.JANGGU_HEAD
            else -> AsianPercVoice.TAIKO_BARREL
        }
        val pad1Hz = when {
            isSamul -> tuned(percussionScaleHz(bonangLoMidi, subMidi, scale, 440f, 820f))
            isOpera -> tuned(percussionScaleHz(shimeMidi, subMidi, scale, 220f, 440f))
            isBhangra -> tuned(percussionScaleHz(shimeMidi, subMidi, scale, 185f, 360f))
            isKabuki -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 110f, 240f))
            isCarnatic -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 85f, 185f))
            isVietnam -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 95f, 210f))
            else -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 72f, 225f))
        }
        val lofiCutScale = if (isLofiZen) 0.68f else 1.0f

        val specs = listOf(
            // Pads 0..3: Taiko & Barrel Drums
            Triple(pad0Name, ChokeGroups.BASS, AsianPercPatch(
                voiceType = AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = tuned(odaikoHz),
                decayMs = vary(if (isZen || isTibetan) 740f else if (isBhangra) 540f else 620f, 0.14f),
                pitchGlideSemi = vary(if (isCarnatic || isBhangra) 13.5f else if (isKabuki) 11.5f else 10f, 0.14f),
                pitchGlideMs = vary(if (isBhangra) 48f else 58f, 0.16f),
                barrelResonance = vary(if (isCarnatic || isBhangra) 0.82f else 0.72f, 0.10f),
                brightness = vary(if (isBhangra) 0.62f else 0.45f, 0.14f),
                cutoffHz = vary(2400f * lofiCutScale, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad1Name, 0, AsianPercPatch(
                voiceType = pad1Voice,
                fundamentalHz = if (isOkinawa) pad1Hz * 1.35f else pad1Hz,
                decayMs = vary(when {
                    isSamul -> 95f
                    isOpera -> 115f
                    isBhangra -> 175f
                    isOkinawa -> 185f
                    isKabuki -> 240f
                    isVietnam -> 285f
                    isCarnatic -> 340f
                    else -> 360f
                }, 0.14f),
                pitchGlideSemi = when {
                    isZen || isSamul -> 0f
                    isKabuki -> vary(-7.0f, 0.16f)
                    isBhangra -> vary(8.5f, 0.16f)
                    isOkinawa -> vary(3.2f, 0.16f)
                    isVietnam -> vary(4.5f, 0.16f)
                    isCarnatic -> vary(5.5f, 0.16f)
                    else -> vary(7.5f, 0.16f)
                },
                pitchGlideMs = vary(if (isCarnatic || isKabuki) 58f else if (isOpera || isBhangra || isOkinawa) 22f else 38f, 0.16f),
                barrelResonance = vary(when {
                    isCarnatic -> 0.86f
                    isZen -> 0.76f
                    isOkinawa -> 0.30f
                    isOpera || isBhangra -> 0.36f
                    isSamul -> 0.42f
                    else -> 0.56f
                }, 0.10f),
                brightness = vary(if (isSamul || isOpera || isBhangra || isOkinawa) 0.86f else if (isCarnatic) 0.50f else 0.62f, 0.10f),
                cutoffHz = vary(when {
                    isSamul -> 9200f
                    isOpera || isBhangra -> 7800f
                    isOkinawa -> 6800f
                    isCarnatic -> 2650f
                    else -> 3800f
                } * lofiCutScale, 0.12f),
                resonanceQ = vary(if (isCarnatic || isZen) 2.5f else if (isSamul) 2.1f else 1.5f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad2Name, 0, AsianPercPatch(
                voiceType = if (isCarnatic) AsianPercVoice.JANGGU_HEAD else AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = tuned(percussionScaleHz(shimeMidi, subMidi, scale, if (isOpera) 260f else 155f, if (isOpera) 520f else 340f)),
                decayMs = vary(if (isOpera) 110f else if (isCarnatic) 240f else 185f, 0.14f),
                pitchGlideSemi = vary(if (isOpera) 4.0f else 5.5f, 0.16f),
                pitchGlideMs = vary(if (isOpera) 16f else 22f, 0.15f),
                barrelResonance = vary(0.35f, 0.15f),
                brightness = vary(if (isOpera) 0.92f else 0.85f, 0.08f),
                cutoffHz = vary(if (isOpera) 8800f else 7400f, 0.12f),
                drive = vary(driveBase + 0.06f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad3Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.TAIKO_RIM,
                pitchGlideSemi = 0f,
                fundamentalHz = tuned(percussionScaleHz(bonangHiMidi, subMidi, scale, 520f, 880f)),
                decayMs = vary(88f, 0.16f),
                brightness = vary(0.92f, 0.08f),
                cutoffHz = vary(9800f, 0.10f),
                resonanceQ = vary(2.2f, 0.15f),
                drive = vary(0.24f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 4..7: Janggu & Chappa / Ceng-Ceng / Naobo Hand Cymbals
            Triple(pad4Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.JANGGU_HEAD,
                fundamentalHz = tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 68f, 140f)),
                decayMs = vary(310f, 0.14f),
                pitchGlideSemi = vary(if (isCarnatic) 8.5f else 6.5f, 0.16f),
                pitchGlideMs = vary(34f, 0.16f),
                barrelResonance = vary(0.44f, 0.14f),
                brightness = vary(0.52f, 0.14f),
                cutoffHz = vary(3600f, 0.14f),
                drive = vary(driveBase * 0.9f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad5Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.JANGGU_HEAD,
                fundamentalHz = tuned(percussionScaleHz(scale.quantizeSemitoneOffset(subMidi, shimeMidi - subMidi + 7), subMidi, scale, 210f, 440f)),
                decayMs = vary(165f, 0.14f),
                pitchGlideSemi = vary(4.0f, 0.16f),
                pitchGlideMs = vary(18f, 0.15f),
                barrelResonance = vary(0.28f, 0.15f),
                brightness = vary(0.90f, 0.08f),
                cutoffHz = vary(8600f, 0.10f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad6Name, ChokeGroups.HATS, AsianPercPatch(
                voiceType = AsianPercVoice.CHAPPA_CYMBAL,
                fundamentalHz = tuned(percussionScaleHz(bonangHiMidi + 12, subMidi, scale, if (isTibetan) 980f else 680f, if (isTibetan) 1680f else 1240f)),
                decayMs = vary(if (isTibetan) 150f else 85f, 0.16f),
                ombakBeatHz = vary(ombakRate, 0.15f),
                brightness = vary(if (isTibetan || isCarnatic) 0.78f else 0.88f, 0.08f),
                cutoffHz = vary(11500f, 0.08f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad7Name, ChokeGroups.HATS, AsianPercPatch(
                voiceType = AsianPercVoice.CHAPPA_CYMBAL,
                fundamentalHz = tuned(percussionScaleHz(bonangHiMidi + 12, subMidi, scale, if (isTibetan) 980f else 680f, if (isTibetan) 1680f else 1240f)),
                decayMs = vary(if (isTibetan) 980f else if (isOpera) 620f else 440f, 0.16f),
                ombakBeatHz = vary(ombakRate, 0.15f),
                brightness = vary(if (isTibetan || isCarnatic) 0.82f else 0.94f, 0.06f),
                cutoffHz = 12800f,
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.18f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 8..11: Temple Wood, Opera Gongs & Expressive Frame Drums
            Triple(pad8Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.MOKUGYO_WOOD,
                pitchGlideSemi = 0f,
                fundamentalHz = tuned(percussionScaleHz(bonangLoMidi, subMidi, scale, 280f, 620f)),
                decayMs = vary(if (isVietnam) 190f else if (isPiphat) 115f else 135f, 0.14f),
                barrelResonance = vary(if (isPiphat) 0.65f else 0.72f, 0.12f),
                brightness = vary(if (isPiphat) 0.90f else 0.72f, 0.12f),
                cutoffHz = vary((if (isPiphat) 10200f else 5400f) * lofiCutScale, 0.12f),
                resonanceQ = vary(2.8f, 0.15f),
                drive = 0.14f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad9Name, 0, AsianPercPatch(
                voiceType = if (isZen) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.HYOSHIGI_CLACK,
                pitchGlideSemi = 0f,
                fundamentalHz = tuned(percussionScaleHz(bonangHiMidi + 7, subMidi, scale, if (isZen) 480f else 880f, if (isZen) 840f else 1560f)),
                decayMs = vary(if (isOkinawa) 68f else 95f, 0.15f),
                brightness = 0.95f,
                cutoffHz = vary(10400f * lofiCutScale, 0.08f),
                resonanceQ = vary(2.4f, 0.15f),
                drive = 0.18f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad10Name, 0, AsianPercPatch(
                voiceType = if (isCarnatic) AsianPercVoice.JANGGU_HEAD else AsianPercVoice.OPERA_GONG,
                fundamentalHz = tuned(percussionScaleHz(
                    if (isCarnatic) shimeMidi else bonangHiMidi,
                    subMidi, scale,
                    if (isCarnatic) 180f else 440f,
                    if (isCarnatic) 360f else 920f
                )),
                decayMs = vary(if (isCarnatic) 245f else if (isSamul) 420f else 520f, 0.14f),
                ombakBeatHz = if (isCarnatic) 0f else vary(ombakRate * 1.15f, 0.16f),
                pitchGlideSemi = vary(when {
                    isCarnatic -> -5.5f // Kanjira finger press bends upward to resting pitch
                    isSamul -> 1.5f
                    isBalinese -> 0.6f
                    isOpera -> 4.8f
                    else -> 4.2f
                }, 0.15f),
                pitchGlideMs = vary(if (isCarnatic) 95f else 140f, 0.16f),
                barrelResonance = vary(if (isCarnatic) 0.52f else 0.36f, 0.12f),
                brightness = vary(if (isCarnatic) 0.74f else 0.86f, 0.10f),
                cutoffHz = vary(if (isCarnatic) 6400f else 9600f, 0.10f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = if (isSamul) 0.28f else 0.20f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad11Name, 0, AsianPercPatch(
                voiceType = if (isCarnatic) AsianPercVoice.JANGGU_HEAD else AsianPercVoice.OPERA_GONG,
                fundamentalHz = tuned(percussionScaleHz(
                    if (isCarnatic) nagadoMidi else kenongMidi,
                    subMidi, scale,
                    if (isCarnatic) 120f else 130f,
                    if (isCarnatic) 250f else 300f
                )),
                decayMs = vary(if (isCarnatic) 285f else if (isSamul || isTibetan) 1200f else 820f, 0.14f),
                ombakBeatHz = if (isCarnatic) 0f else vary(if (isTibetan) 2.6f else ombakRate, 0.16f),
                pitchGlideSemi = vary(when {
                    isCarnatic -> 5.5f // Kanjira release bends downward to resting pitch
                    isTibetan -> -0.35f // Rolmo ritual cymbals shimmer without opera dive
                    isSamul -> -1.2f
                    isOpera -> -5.2f
                    else -> -4.8f
                }, 0.15f),
                pitchGlideMs = vary(if (isCarnatic) 115f else 210f, 0.16f),
                barrelResonance = vary(if (isCarnatic) 0.58f else 0.38f, 0.12f),
                brightness = vary(if (isTibetan) 0.84f else if (isCarnatic) 0.66f else 0.78f, 0.10f),
                cutoffHz = vary(if (isCarnatic) 5200f else 7800f, 0.10f),
                resonanceQ = vary(1.7f, 0.15f),
                drive = 0.24f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 12..15: Gamelan Bronze, Lithophone, Bamboo & Singing Bowls (Scale-Tuned)
            Triple(pad12Name, 0, AsianPercPatch(
                voiceType = if (isVietnam || isPiphat) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = bonangLoHz,
                pitchGlideSemi = 0f,
                decayMs = vary(if (isPiphat) 145f else if (isBalinese) 540f else if (isTibetan || isZen) 1450f else 680f, 0.14f),
                ombakBeatHz = if (isVietnam || isPiphat) 0f else vary(ombakRate, 0.16f),
                barrelResonance = vary(if (isVietnam || isPiphat) 0.62f else 0.30f, 0.10f),
                brightness = vary(when {
                    isVietnam || isPiphat -> 0.88f
                    isTibetan || isZen -> 0.58f
                    else -> 0.74f
                }, 0.10f),
                cutoffHz = vary((if (isPiphat) 10400f else if (isTibetan || isZen) 6800f else 8200f) * lofiCutScale, 0.10f),
                resonanceQ = vary(if (isVietnam || isPiphat) 2.5f else 1.6f, 0.15f),
                drive = 0.15f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad13Name, 0, AsianPercPatch(
                voiceType = if (isVietnam || isPiphat) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = bonangHiHz,
                pitchGlideSemi = 0f,
                decayMs = vary(if (isPiphat) 120f else if (isBalinese) 480f else if (isTibetan || isZen) 1300f else 580f, 0.14f),
                ombakBeatHz = if (isVietnam || isPiphat) 0f else vary(ombakRate * 1.1f, 0.16f),
                barrelResonance = vary(if (isVietnam || isPiphat) 0.58f else 0.28f, 0.10f),
                brightness = vary(if (isPiphat) 0.90f else if (isTibetan || isZen) 0.62f else 0.78f, 0.10f),
                cutoffHz = vary((if (isPiphat) 10800f else if (isTibetan || isZen) 7600f else 9200f) * lofiCutScale, 0.10f),
                resonanceQ = vary(if (isVietnam || isPiphat) 2.4f else 1.6f, 0.15f),
                drive = 0.15f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad14Name, 0, AsianPercPatch(
                voiceType = if (isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = percussionScaleHz(kenongMidi, subMidi, scale, 150f, 340f),
                pitchGlideSemi = 0f,
                decayMs = vary(if (isVietnam) 290f else if (isPiphat) 380f else if (isZen || isTibetan) 1550f else 980f, 0.14f),
                ombakBeatHz = if (isVietnam) 0f else if (isPiphat) 1.6f else vary(ombakRate * 0.85f, 0.16f),
                barrelResonance = vary(if (isVietnam) 0.74f else 0.34f, 0.10f),
                brightness = vary(if (isVietnam) 0.76f else if (isZen || isTibetan) 0.54f else 0.62f, 0.12f),
                cutoffHz = vary((if (isVietnam) 5800f else 6200f) * lofiCutScale, 0.10f),
                resonanceQ = vary(if (isVietnam) 2.6f else 1.5f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad15Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = percussionScaleHz(gongAgengMidi, subMidi, scale, 65f, 155f),
                decayMs = vary(if (isPiphat) 520f else if (isTibetan) 1950f else 1550f, 0.14f),
                ombakBeatHz = if (isPiphat) 1.4f else vary(ombakRate * 0.65f, 0.16f),
                pitchGlideSemi = vary(-1.2f, 0.20f),
                pitchGlideMs = vary(280f, 0.15f),
                barrelResonance = vary(0.42f, 0.12f),
                brightness = vary(if (isTibetan || isZen) 0.50f else 0.56f, 0.12f),
                cutoffHz = vary(5200f * lofiCutScale, 0.10f),
                resonanceQ = vary(1.5f, 0.15f),
                drive = 0.22f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ))
        )

        return renderEnsemble(specs, g, subMidi, scale, activePadIndices, checked)
    }

    private fun renderEnsemble(
        specs: List<Triple<String, Int, AsianPercPatch>>, g: AsianPercGenre, subMidi: Int,
        scale: MusicalScale, activePadIndices: Set<Int>, checked: () -> Unit
    ): List<KitPad> {
        val parts = if (SynthesisRenderProfile.current.expressive) g.acousticParts() else null
        val render: (Int, Triple<String, Int, AsianPercPatch>) -> KitPad = { idx, (label, muteGroup, rawPatch) ->
            checked()
            val alt = parts?.select(idx, rawPatch.seed)
            val voiced = (alt?.asian(rawPatch, subMidi, scale)
                ?: AsianPercCalibration.forPad(label, rawPatch, g, subMidi, scale)).withGenreProfile(g)
            val patch = if (parts == null) voiced else voiced.acousticStrike(idx, alt?.source ?: voiced.acousticSource(label))
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checked) else ShortArray(0)
            KitPad(padIndex = idx, name = alt?.name ?: label, pcm = pcm, muteGroup = muteGroup, asianPercPatch = patch)
        }
        val activeCount = specs.indices.count { it in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(specs, render) else specs.mapIndexed(render)
        checked()
        return result
    }

    fun renderPad(patch: AsianPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = percussionCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (p.level <= 0f || velocity <= 0) return FloatRenderCapture.silence(SR / 10)
        return AsianPercSession(p, velocity, checked).render()
    }

    private class AsianPercSession(
        private val p: AsianPercPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        private val oversampleShift = if (!OfflineRenderRate.isInteractivePreview && p.driveCharacter == DriveCharacter.WAVEFOLD && p.drive > 0.25f) 2 else 1
        private val oversample = 1 shl oversampleShift
        private val renderRate = SR * oversample
        private val invRenderRate = 1.0 / renderRate
        private val reference = p.referenceVoice
        private val measuredOperaGong = reference == AsianReferenceVoice.XIAOLUO || reference == AsianReferenceVoice.DALUO
        private val measuredGongAgeng = reference == AsianReferenceVoice.GONG_AGENG
        private val decayScale = when (p.voiceType) {
            AsianPercVoice.TAIKO_BARREL -> 0.42
            AsianPercVoice.JANGGU_HEAD -> 0.38
            AsianPercVoice.TAIKO_RIM -> 0.26
            AsianPercVoice.MOKUGYO_WOOD -> 0.24
            AsianPercVoice.HYOSHIGI_CLACK -> 0.20
            AsianPercVoice.OPERA_GONG -> 0.48
            AsianPercVoice.GAMELAN_BRONZE -> if (measuredGongAgeng) 1.68 else 0.52
            AsianPercVoice.CHAPPA_CYMBAL -> 0.38
        }
        private val decayTau = p.decayMs * 0.001 * decayScale
        private val tail = PercussionRenderTail(
            rate = SR,
            decaySeconds = decayTau,
            lastStrikeSeconds = if (p.voiceType == AsianPercVoice.HYOSHIGI_CLACK) 0.022 else 0.0,
            maximumSeconds = 14.0
        )
        private val totalSamples = tail.maxFrames
        private val renderLen = totalSamples * oversample
        private val rng = FastAudioRng(p.seed.toLong() * 83492791L + 11L)
        private val strikeNoise = ExcitationNoise.forRender(p.seed.toLong() xor 0x415349L, renderRate)
        private val splashNoise = ExcitationNoise.forRender(p.seed.toLong() xor 0x434850L, renderRate)

        private val dynCutoff = (p.cutoffHz * (0.55 + 0.45 * velNorm)).coerceIn(350.0, 16000.0)
        private val mainSvf = ResonantSvf(dynCutoff, p.resonanceQ.toDouble(), renderRate)
        private val barrelSvf = if (p.barrelResonance > 0f) {
            val barrelRatio = when (p.voiceType) {
                AsianPercVoice.TAIKO_BARREL -> 0.84
                AsianPercVoice.JANGGU_HEAD -> 1.16
                AsianPercVoice.MOKUGYO_WOOD -> 1.22
                AsianPercVoice.TAIKO_RIM -> 1.55
                AsianPercVoice.GAMELAN_BRONZE -> 1.48
                AsianPercVoice.OPERA_GONG -> 1.46
                else -> 1.65
            }
            val barrelQ = when (p.voiceType) {
                AsianPercVoice.TAIKO_BARREL -> 2.6
                AsianPercVoice.JANGGU_HEAD -> 3.0
                AsianPercVoice.MOKUGYO_WOOD -> 4.4
                AsianPercVoice.TAIKO_RIM -> 3.2
                AsianPercVoice.GAMELAN_BRONZE -> 2.2
                AsianPercVoice.OPERA_GONG -> 2.4
                else -> 2.0
            }
            ResonantSvf((p.fundamentalHz * barrelRatio).coerceIn(35.0, 6000.0), barrelQ, renderRate)
        } else null
        private val chappaHpf = if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) {
            ResonantSvf((p.fundamentalHz * 0.72).coerceIn(420.0, 2600.0), 0.85, renderRate)
        } else null
        private val splashHpf = if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL || p.voiceType == AsianPercVoice.OPERA_GONG) {
            val splashHz = (p.fundamentalHz * if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) 2.4 else 2.2)
                .coerceIn(2400.0, 6400.0)
            ResonantSvf(splashHz, 1.1, renderRate)
        } else null
        private val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = SR,
            oversample = oversample,
            subProtect = p.fundamentalHz < 120f
        ).apply { outputHeadroom = 0.80 }

        private val ratios = reference?.ratios ?: when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE -> doubleArrayOf(1.000, 1.490, 2.012, 2.675, 3.455, 4.380, 5.440)
            AsianPercVoice.OPERA_GONG -> doubleArrayOf(1.000, 1.412, 2.180, 3.052, 4.124, 5.290, 6.640)
            AsianPercVoice.MOKUGYO_WOOD -> doubleArrayOf(1.000, 1.620, 2.480, 3.740, 5.100, 6.720, 8.450)
            AsianPercVoice.HYOSHIGI_CLACK -> doubleArrayOf(1.000, 2.756, 3.880, 5.404, 7.200, 8.933, 13.344)
            AsianPercVoice.TAIKO_RIM -> doubleArrayOf(1.000, 1.780, 2.860, 4.150, 5.620, 7.350, 9.200)
            AsianPercVoice.JANGGU_HEAD -> doubleArrayOf(1.000, 1.990, 2.980, 4.020, 5.060, 6.140, 7.240)
            AsianPercVoice.CHAPPA_CYMBAL -> doubleArrayOf(1.000, 1.342, 1.665, 2.138, 2.664, 3.410, 4.385)
            AsianPercVoice.TAIKO_BARREL -> doubleArrayOf(1.000, 1.593, 2.135, 2.295, 2.653, 2.917, 3.500)
        }
        private val baseFrequencies = DoubleArray(MODE_COUNT) { p.fundamentalHz * ratios[it] }
        private val modeDamp = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE -> doubleArrayOf(1.0, 1.22, 1.48, 1.85, 2.32, 2.90, 3.60)
            AsianPercVoice.OPERA_GONG -> doubleArrayOf(1.0, 1.24, 1.54, 1.92, 2.40, 2.98, 3.68)
            AsianPercVoice.CHAPPA_CYMBAL -> doubleArrayOf(1.0, 1.14, 1.28, 1.46, 1.68, 1.96, 2.30)
            AsianPercVoice.JANGGU_HEAD -> doubleArrayOf(1.0, 1.32, 1.72, 2.25, 2.88, 3.60, 4.45)
            AsianPercVoice.HYOSHIGI_CLACK -> doubleArrayOf(1.0, 1.42, 1.95, 2.25, 2.85, 3.30, 4.20)
            AsianPercVoice.MOKUGYO_WOOD -> doubleArrayOf(1.0, 1.50, 2.10, 2.75, 3.50, 4.40, 5.40)
            AsianPercVoice.TAIKO_RIM -> doubleArrayOf(1.0, 1.48, 2.02, 2.65, 3.35, 4.15, 5.10)
            AsianPercVoice.TAIKO_BARREL -> doubleArrayOf(1.0, 1.45, 1.95, 2.35, 2.95, 3.55, 4.30)
        }
        private val modeWeights = DoubleArray(MODE_COUNT) { m ->
            val brightTilt = (0.46 + 0.54 * p.brightness).pow(m * 0.52) * (0.65 + 0.35 * velNorm).pow(m * 0.24)
            val strikeWeight = when (p.voiceType) {
                AsianPercVoice.TAIKO_BARREL -> {
                    val strikeRadius = (0.12 + p.brightness * 0.34).coerceIn(0.10, 0.48)
                    0.18 + 0.82 * abs(besselJ(TAIKO_AZIM[m], TAIKO_ROOTS[m] * strikeRadius))
                }
                AsianPercVoice.HYOSHIGI_CLACK -> {
                    val contact = 0.18 + p.brightness * 0.30
                    val base = 0.55 + 0.45 * abs(sin(PI * contact * (m + 1)))
                    if (m == 2 || m == 4) base * 0.42 else base
                }
                AsianPercVoice.JANGGU_HEAD -> {
                    // Harmonic syahi overtone emphasis on modes 1 & 2 (2x, 3x) for Mridangam / Janggu clarity
                    val contact = 0.18 + p.brightness * 0.30
                    val base = 0.55 + 0.45 * abs(sin(PI * contact * (m + 1)))
                    if ((m == 1 || m == 2) && p.brightness > 0.45f) base * (1.0 + 0.28 * p.brightness) else base
                }
                else -> {
                    val contact = 0.18 + p.brightness * 0.30
                    0.55 + 0.45 * abs(sin(PI * contact * (m + 1)))
                }
            }
            val referenceWeight = reference?.weights?.get(m)
            when {
                referenceWeight == null -> brightTilt * strikeWeight / (1.0 + m * 0.36)
                reference == AsianReferenceVoice.TAIKO -> brightTilt * referenceWeight * (0.66 + 0.34 * strikeWeight)
                else -> brightTilt * referenceWeight
            }
        }

        private val gongBloomAmount = if (p.voiceType == AsianPercVoice.GAMELAN_BRONZE && p.fundamentalHz < 220f) {
            ((220.0 - p.fundamentalHz) / 155.0).coerceIn(0.0, 1.0)
        } else 0.0
        private val bloomStep = exp(-1.0 / (renderRate * (decayTau * 0.24).coerceIn(0.055, 0.160)))
        private var bloomEnv = 0.0

        private val phaseCoupled = p.voiceType == AsianPercVoice.OPERA_GONG ||
            p.voiceType == AsianPercVoice.CHAPPA_CYMBAL ||
            gongBloomAmount > 0.0
        private val fmBaseDepth = when {
            p.voiceType == AsianPercVoice.CHAPPA_CYMBAL -> 0.048 + 0.040 * p.brightness
            p.voiceType == AsianPercVoice.OPERA_GONG -> 0.040 + 0.032 * p.brightness
            gongBloomAmount > 0.0 -> 0.018 * gongBloomAmount * (0.4 + 0.6 * p.brightness)
            else -> 0.0
        }
        private val phasesA = DoubleArray(MODE_COUNT)
        private val phasesB = DoubleArray(MODE_COUNT)
        private var prevSines = DoubleArray(MODE_COUNT)
        private var nextSines = DoubleArray(MODE_COUNT)
        private var prevNyq = DoubleArray(MODE_COUNT)
        private var nextNyq = DoubleArray(MODE_COUNT)
        private val modeEnvs = DoubleArray(MODE_COUNT) { 1.0 }
        private val modeSteps = DoubleArray(MODE_COUNT) { m -> exp(-1.0 / (renderRate * (decayTau / modeDamp[m]))) }
        private val useOmbakPair = p.supportsOmbak && p.ombakBeatHz > 0f
        private val ombakOffsets = DoubleArray(MODE_COUNT) { m -> p.ombakBeatHz * (1.0 + m * 0.25) }

        private val glideTau = (p.pitchGlideMs / 1000.0) * 0.45
        private val glideStep = exp(-1.0 / (renderRate * glideTau.coerceAtLeast(0.002)))
        private val glideSemi = p.pitchGlideSemi * if (measuredOperaGong) (0.25 + 0.75 * velNorm) else 1.0
        private val displacedPitch = 2.0.pow(glideSemi / 12.0)
        private val pitchTarget = if (p.voiceType == AsianPercVoice.OPERA_GONG && !measuredOperaGong) displacedPitch else 1.0
        private var pitchRatio = when {
            measuredOperaGong -> 1.0 / displacedPitch // The selected note is the gong's resting pitch.
            p.voiceType == AsianPercVoice.OPERA_GONG -> 1.0
            else -> displacedPitch
        }
        private val modalGlide = if (measuredOperaGong) doubleArrayOf(1.0, 0.74, 0.46, 0.32, 0.22, 0.14, 0.08) else null

        private val impactDecay = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE, AsianPercVoice.OPERA_GONG, AsianPercVoice.CHAPPA_CYMBAL -> 0.0065
            AsianPercVoice.HYOSHIGI_CLACK, AsianPercVoice.MOKUGYO_WOOD, AsianPercVoice.TAIKO_RIM -> 0.0026
            AsianPercVoice.JANGGU_HEAD, AsianPercVoice.TAIKO_BARREL -> 0.0042
        }
        private val impactStep = exp(-1.0 / (renderRate * impactDecay))
        private var impactEnv = 1.0
        private val splashStep = exp(-1.0 / (renderRate * (decayTau * 0.55)))
        private var splashEnv = 1.0
        private val splashGain = if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) {
            0.18 * (0.45 + 0.55 * p.brightness)
        } else 0.05

        private val hyoshigiBounceSample = if (p.voiceType == AsianPercVoice.HYOSHIGI_CLACK) {
            ((0.010 + 0.008 * (1.0 - p.brightness)) * renderRate).roundToInt()
        } else -1
        private val bounceRampSamples = (0.0012 * renderRate).roundToInt().coerceAtLeast(8)
        private val bounceRampStep = 1.0 / bounceRampSamples
        private val pruneAfter = maxOf(hyoshigiBounceSample + bounceRampSamples, (renderRate * 0.08).roundToInt())
        private var bounceImpactEnv = 0.0

        private val atkSec = if (p.voiceType == AsianPercVoice.GAMELAN_BRONZE && p.brightness < 0.68f && p.fundamentalHz < 450f) {
            val softFeel = ((0.68 - p.brightness) / 0.63).coerceIn(0.0, 1.0)
            if (p.brightness < 0.45f) 0.0080 + 0.0080 * softFeel else 0.0020 + 0.0035 * softFeel
        } else 0.0014
        private val atkSamples = (renderRate * atkSec).roundToInt().coerceAtLeast(16)
        private val attack = DoubleArray(atkSamples) { 0.5 * (1.0 - cos(PI * it / atkSamples)) }

        // Odaiko / Nagado back-head sympathetic coupling (delayed 3.5 ms across keyaki barrel) & deep gong sub-hum
        private val useTaikoBackHead = p.voiceType == AsianPercVoice.TAIKO_BARREL &&
            (reference == null || reference == AsianReferenceVoice.TAIKO)
        private val backHeadDelaySamples = (0.0035 * renderRate).roundToInt()
        private var backHeadPhase = 0.0
        private var backHeadEnv = if (useTaikoBackHead) 1.0 else 0.0
        private val backHeadStep = exp(-1.0 / (renderRate * (decayTau * 0.82).coerceAtLeast(0.025)))
        private var gongSubPhase = 0.0

        // 3-tap damped temple / festival hall early-reflection halo
        private val hallTap1 = (0.0084 * renderRate).roundToInt().coerceAtLeast(16)
        private val hallTap2 = (0.0157 * renderRate).roundToInt().coerceAtLeast(hallTap1 + 8)
        private val hallTap3 = (0.0263 * renderRate).roundToInt().coerceAtLeast(hallTap2 + 8)
        private val hallMix = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE, AsianPercVoice.OPERA_GONG -> 0.16 + 0.12 * p.barrelResonance
            AsianPercVoice.TAIKO_BARREL -> 0.12 + 0.14 * p.barrelResonance
            AsianPercVoice.HYOSHIGI_CLACK, AsianPercVoice.MOKUGYO_WOOD -> 0.05
            else -> 0.10 + 0.08 * p.barrelResonance
        }
        private val hallBuf = DoubleArray(hallTap3 + 8)
        private var hallIdx = 0
        private var hallLp = 0.0
        private val hallLpAlpha = 1.0 - exp(-2.0 * PI * 4600.0 * invRenderRate)

        private val snapHz = when (p.voiceType) {
            AsianPercVoice.TAIKO_BARREL -> (p.fundamentalHz * 3.8).coerceIn(380.0, 2400.0)
            AsianPercVoice.JANGGU_HEAD -> (p.fundamentalHz * 3.2).coerceIn(420.0, 3200.0)
            AsianPercVoice.TAIKO_RIM, AsianPercVoice.HYOSHIGI_CLACK, AsianPercVoice.MOKUGYO_WOOD ->
                (p.fundamentalHz * 2.5).coerceIn(720.0, 4600.0)
            AsianPercVoice.OPERA_GONG, AsianPercVoice.CHAPPA_CYMBAL ->
                (p.fundamentalHz * 2.6).coerceIn(1100.0, 5200.0)
            AsianPercVoice.GAMELAN_BRONZE -> (p.fundamentalHz * 1.85).coerceIn(320.0, 2800.0)
        }
        private val snapStep = snapHz * invRenderRate
        private var snapPhase = 0.0
        private var stickLp = 0.0
        private val stickCutoffHz = if (p.voiceType == AsianPercVoice.GAMELAN_BRONZE) {
            1400.0 + 1800.0 * p.brightness
        } else {
            3400.0 + 1800.0 * p.brightness
        }
        private val stickLpAlpha = 1.0 - exp(-2.0 * PI * stickCutoffHz * invRenderRate)
        private val stickGain = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE -> 0.24
            AsianPercVoice.TAIKO_RIM, AsianPercVoice.HYOSHIGI_CLACK -> 0.48
            else -> 0.40
        }

        private fun stepModal(n: Int, pitchMult: Double): Double {
            if (gongBloomAmount > 0.0) {
                bloomEnv = 1.0 - (1.0 - bloomEnv) * bloomStep
            }
            val fmEnv = if (gongBloomAmount > 0.0) modeEnvs[0] * bloomEnv else modeEnvs[0]
            val fmActive = phaseCoupled && fmEnv > 1e-4
            var modalSum = 0.0
            for (m in 0 until MODE_COUNT) {
                val env = modeEnvs[m]
                val quietMode = env < 1e-8 && n > pruneAfter
                if (quietMode && !fmActive) {
                    nextSines[m] = 0.0
                    nextNyq[m] = 0.0
                    continue
                }
                val modePitch = if (modalGlide != null) 1.0 + (pitchMult - 1.0) * modalGlide[m] else pitchMult
                val freqA = baseFrequencies[m] * modePitch
                var phA = phasesA[m] + freqA * invRenderRate
                if (phA >= 1.0) phA -= if (phA < 2.0) 1.0 else floor(phA)
                phasesA[m] = phA
                val nyq = percussionBandGain(freqA, SR)
                if (nyq > 0.0) {
                    val fmJitter = if (fmActive) {
                        val src = MOD_SOURCE[m]
                        fmBaseDepth * prevSines[src] * prevNyq[src] * fmEnv * nyq
                    } else 0.0
                    val sA = SynthAudioCommon.fastSinNorm(phA + fmJitter)
                    if (fmActive) {
                        nextSines[m] = sA
                        nextNyq[m] = nyq
                    }
                    if (!quietMode) {
                        var s = sA * nyq
                        if (useOmbakPair) {
                            val freqB = freqA + ombakOffsets[m]
                            var phB = phasesB[m] + freqB * invRenderRate
                            if (phB >= 1.0) phB -= if (phB < 2.0) 1.0 else floor(phB)
                            phasesB[m] = phB
                            val nyqB = percussionBandGain(freqB, SR)
                            s = 0.55 * s + 0.45 * SynthAudioCommon.fastSinNorm(phB + fmJitter) * nyqB
                        }
                        val bloomGain = if (m >= 2 && gongBloomAmount > 0.0) {
                            (1.0 - gongBloomAmount * 0.72) + gongBloomAmount * 0.92 * bloomEnv
                        } else 1.0
                        modalSum += s * modeWeights[m] * env * bloomGain
                    }
                } else if (fmActive) {
                    nextSines[m] = 0.0
                    nextNyq[m] = 0.0
                }
                modeEnvs[m] = env * modeSteps[m]
            }
            if (fmActive) {
                val tmpS = prevSines
                prevSines = nextSines
                nextSines = tmpS
                val tmpN = prevNyq
                prevNyq = nextNyq
                nextNyq = tmpN
            }
            return modalSum
        }

        fun render(): ShortArray {
            val out = FloatRenderCapture.shadow(totalSamples)
            var usedSamples = totalSamples
            val outScale = p.level * velNorm
            var bachiPhase = 0.0

            for (n in 0 until renderLen) {
                if ((n and 1023) == 0) checked()
                val atk = if (n < attack.size) attack[n] else 1.0
                if (hyoshigiBounceSample >= 0 && n >= hyoshigiBounceSample && n < hyoshigiBounceSample + bounceRampSamples) {
                    for (m in 0 until MODE_COUNT) {
                        modeEnvs[m] = (modeEnvs[m] + 0.58 * bounceRampStep / (1.0 + m * 0.15)).coerceAtMost(1.5)
                    }
                    bounceImpactEnv = (bounceImpactEnv + 0.75 * bounceRampStep).coerceAtMost(0.80)
                }

                // Opera gongs glide smoothly *after* initial strike; drums settle from impact/finger displacement
                val pitchMult = pitchRatio
                pitchRatio = pitchTarget + (pitchRatio - pitchTarget) * glideStep

                val modalSum = stepModal(n, pitchMult)
                val backHead = if (useTaikoBackHead && n >= backHeadDelaySamples && backHeadEnv > 1e-6) {
                    backHeadPhase += (p.fundamentalHz * 0.972 * pitchMult) * invRenderRate
                    if (backHeadPhase >= 1.0) backHeadPhase -= floor(backHeadPhase)
                    val bh = SynthAudioCommon.fastSinNorm(backHeadPhase) * 0.16 * backHeadEnv
                    backHeadEnv *= backHeadStep
                    bh
                } else 0.0
                val gongSub = if (!measuredGongAgeng && gongBloomAmount > 0.0 && modeEnvs[0] > 1e-6) {
                    gongSubPhase += (p.fundamentalHz * 0.5 * pitchMult) * invRenderRate
                    if (gongSubPhase >= 1.0) gongSubPhase -= floor(gongSubPhase)
                    SynthAudioCommon.fastSinNorm(gongSubPhase) * 0.14 * gongBloomAmount * bloomEnv * modeEnvs[0]
                } else 0.0
                val barrel = if (barrelSvf != null) {
                    barrelSvf.processBandPass(modalSum + backHead) * p.barrelResonance * 1.1
                } else 0.0

                val effImpact = impactEnv + bounceImpactEnv
                val needNoise = effImpact > 1e-4 || (splashHpf != null && splashEnv > 1e-5)
                val white = if (!needNoise) 0.0 else strikeNoise?.next()
                    ?: (rng.nextSigned() * kotlin.math.sqrt(renderRate / 96000.0))
                val stickSnap = if (effImpact > 1e-4) {
                    stickLp += stickLpAlpha * (white - stickLp)
                    snapPhase += snapStep
                    if (snapPhase >= 1.0) snapPhase -= 1.0
                    val bachiThump = if (useTaikoBackHead) {
                        bachiPhase += snapStep * 0.32
                        if (bachiPhase >= 1.0) bachiPhase -= 1.0
                        SynthAudioCommon.fastSinNorm(bachiPhase) * 0.18 * effImpact
                    } else 0.0
                    ((stickLp * 0.16 + SynthAudioCommon.fastSinNorm(snapPhase) * 0.22) * effImpact * p.brightness * stickGain + bachiThump) * atk
                } else 0.0
                impactEnv *= impactStep
                bounceImpactEnv *= impactStep

                val metallicSplash = if (splashHpf != null && splashEnv > 1e-5) {
                    splashHpf.processHighPass((splashNoise?.next() ?: white) * splashEnv * splashGain)
                } else 0.0
                splashEnv *= splashStep

                val dryRaw = if (chappaHpf != null) {
                    (chappaHpf.processHighPass(modalSum * 0.85) + barrel * 0.25 + metallicSplash * 1.15) * atk + stickSnap * 1.15
                } else {
                    (modalSum + backHead + gongSub + barrel + metallicSplash) * atk + stickSnap
                }
                val hLen = hallBuf.size
                var ht1 = hallIdx - hallTap1; if (ht1 < 0) ht1 += hLen
                var ht2 = hallIdx - hallTap2; if (ht2 < 0) ht2 += hLen
                var ht3 = hallIdx - hallTap3; if (ht3 < 0) ht3 += hLen
                val hallSum = hallBuf[ht1] * 0.50 - hallBuf[ht2] * 0.34 + hallBuf[ht3] * 0.22
                hallLp += hallLpAlpha * (hallSum - hallLp)
                hallBuf[hallIdx] = dryRaw
                if (++hallIdx == hLen) hallIdx = 0
                val raw = dryRaw + hallLp * hallMix

                val filtered = mainSvf.process(raw * 0.52)
                val frame = n ushr oversampleShift
                val fadeOut = tail.fade(frame)
                if (postChain.step(n, filtered, fadeOut * outScale)) {
                    if (out.isNotEmpty()) out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, out.getOrElse(frame) { 0.toShort() })) {
                        usedSamples = frame + 1
                        break
                    }
                }
            }

            checked()
            val result = if (FloatRenderCapture.nativeOnly()) {
            FloatRenderCapture.finishNative(usedSamples)
            ShortArray(0)
        } else tail.finish(out, usedSamples)
            checked()
            return result
        }
    }
}
