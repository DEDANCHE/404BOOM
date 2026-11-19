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
    ANY("Random / Any", "Any", "Randomly pick an Asian percussion style");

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
    val seed: Int = 1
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
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f)
    )
}

/**
 * Pure Kotlin [ASI] Asian Percussion, Gamelan & Taiko Ensemble Synthesizer.
 *
 * Models festival Taiko barrel membranes, Korean Janggu hourglass skins,
 * Balinese/Javanese Gamelan ombak beat-pair bronze gongs, bidirectional pitch-gliding
 * Chinese opera gongs (Xiaoluo/Daluo), and carved temple woodblocks (Mokugyo/Hyoshigi).
 */
object AsianPercSynth {
    private const val SR = DrumSynth.SAMPLE_RATE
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
        val pool = AsianPercGenre.entries.filter { it != AsianPercGenre.ANY }
        return pool[random.nextInt(pool.size)]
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
            AsianPercGenre.JAVANESE_GAMELAN -> 3.2f
            AsianPercGenre.ZEN_TEMPLE, AsianPercGenre.TIBETAN_SINGING -> 2.1f
            AsianPercGenre.VIETNAMESE_DAN_DA -> 1.4f
            else -> 4.1f
        }
        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (g) {
            AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.OKINAWA_EISA, AsianPercGenre.KOREAN_SAMULNORI -> DriveCharacter.TUBE_ASYMMETRIC
            AsianPercGenre.CHINESE_OPERA_PERC -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.TAPE_WARMTH
        }
        val driveBase = when (g) {
            AsianPercGenre.TAIKO_MATSURI, AsianPercGenre.KOREAN_SAMULNORI, AsianPercGenre.OKINAWA_EISA -> 0.28f
            AsianPercGenre.INDIAN_MRIDANGAM -> 0.24f
            else -> 0.18f
        }
        fun nextSeed() = random.nextInt(1, 999999)
        fun vary(base: Float, pct: Float) = base * (1f + (random.nextFloat() * 2f - 1f) * pct)
        fun tuned(hz: Float) = (hz * 2.0.pow(random.nextDouble(-4.0, 4.0) / 1200.0)).toFloat()

        val isGamelan = g == AsianPercGenre.JAVANESE_GAMELAN
        val isBalinese = g == AsianPercGenre.BALINESE_KECAK
        val isOpera = g == AsianPercGenre.CHINESE_OPERA_PERC
        val isSamul = g == AsianPercGenre.KOREAN_SAMULNORI
        val isZen = g == AsianPercGenre.ZEN_TEMPLE
        val isOkinawa = g == AsianPercGenre.OKINAWA_EISA
        val isTibetan = g == AsianPercGenre.TIBETAN_SINGING
        val isCarnatic = g == AsianPercGenre.INDIAN_MRIDANGAM
        val isVietnam = g == AsianPercGenre.VIETNAMESE_DAN_DA

        val pad0Name = when (g) {
            AsianPercGenre.JAVANESE_GAMELAN -> "Kendang Ageng"
            AsianPercGenre.BALINESE_KECAK -> "Kendang Lanang"
            AsianPercGenre.CHINESE_OPERA_PERC -> "Dagu Bass"
            AsianPercGenre.KOREAN_SAMULNORI -> "Buk Barrel"
            AsianPercGenre.ZEN_TEMPLE -> "Temple Taiko"
            AsianPercGenre.OKINAWA_EISA -> "Ufudaiko Sub"
            AsianPercGenre.TIBETAN_SINGING -> "Nga Ritual Sub"
            AsianPercGenre.INDIAN_MRIDANGAM -> "Thoppi Bass"
            AsianPercGenre.VIETNAMESE_DAN_DA -> "Trong Chau"
            else -> "Odaiko Boom"
        }
        val pad1Name = when (g) {
            AsianPercGenre.JAVANESE_GAMELAN -> "Kendang Ciblon"
            AsianPercGenre.BALINESE_KECAK -> "Kendang Wadon"
            AsianPercGenre.CHINESE_OPERA_PERC -> "Bangu Snap"
            AsianPercGenre.KOREAN_SAMULNORI -> "Buk Rim"
            AsianPercGenre.ZEN_TEMPLE -> "Mokugyo Lo"
            AsianPercGenre.OKINAWA_EISA -> "Paranku Open"
            AsianPercGenre.TIBETAN_SINGING -> "Damaru Thump"
            AsianPercGenre.INDIAN_MRIDANGAM -> "Ghatam Pot"
            AsianPercGenre.VIETNAMESE_DAN_DA -> "Trong Com"
            else -> "Nagado Don"
        }
        val pad2Name = when {
            isOpera -> "Bangu High"
            isSamul -> "Sogo Drum"
            isOkinawa -> "Paranku Tight"
            isCarnatic -> "Valanthalai"
            else -> "Shime-Daiko"
        }
        val pad3Name = when {
            isOkinawa -> "Paranku Rim"
            isOpera -> "Bangu Edge"
            isCarnatic -> "Ghatam Rim"
            isSamul -> "Buk Fuchi Rim"
            else -> "Taiko Ka Rim"
        }
        val pad4Name = when {
            isCarnatic -> "Mridangam Gum"
            isGamelan || isBalinese -> "Kendang Ketip"
            isTibetan -> "Damaru Lo"
            isVietnam -> "Trong Bong Lo"
            else -> "Janggu Kung"
        }
        val pad5Name = when {
            isCarnatic -> "Mridangam Cha"
            isGamelan || isBalinese -> "Kendang Tak"
            isTibetan -> "Damaru Hi"
            isVietnam -> "Trong Bong Hi"
            else -> "Janggu Chae"
        }
        val pad6Name = when {
            isBalinese -> "Ceng-Ceng Cls"
            isOpera -> "Naobo Cls"
            isTibetan -> "Tingsha Mute"
            isCarnatic -> "Manjira Cls"
            else -> "Chappa Closed"
        }
        val pad7Name = when {
            isBalinese -> "Ceng-Ceng Opn"
            isOpera -> "Naobo Crash"
            isTibetan -> "Tingsha Ring"
            isCarnatic -> "Manjira Open"
            else -> "Chappa Open"
        }
        val pad8Name = when {
            isZen -> "Mokugyo Mid"
            isOpera -> "Ban Clapper"
            isVietnam -> "Song Lang"
            isCarnatic -> "Morsing Plk"
            else -> "Mokugyo"
        }
        val pad9Name = when {
            isZen -> "Mokugyo Hi"
            isOkinawa -> "Sanba Clack"
            isVietnam -> "Sinh Tien"
            else -> "Hyoshigi"
        }
        val pad10Name = when {
            isSamul -> "Kkwaenggwari"
            isBalinese -> "Kempli Gong"
            isCarnatic -> "Kanjira Up"
            isOkinawa -> "Surigane Up"
            else -> "Xiaoluo Up"
        }
        val pad11Name = when {
            isSamul -> "Jing Gong"
            isCarnatic -> "Kanjira Down"
            isTibetan -> "Rolmo Cymbal"
            else -> "Daluo Down"
        }
        val pad12Name = when {
            isBalinese -> "Reyong Lo"
            isZen || isTibetan -> "Rin Bowl Lo"
            isVietnam -> "Dan Da Stone1"
            else -> "Bonang Lo"
        }
        val pad13Name = when {
            isBalinese -> "Gangsa Hi"
            isZen || isTibetan -> "Rin Bowl Hi"
            isVietnam -> "Dan Da Stone2"
            else -> "Bonang Hi"
        }
        val pad14Name = when {
            isBalinese -> "Kajar"
            isZen || isTibetan -> "Keisu Bowl"
            isVietnam -> "T'rung Bamboo"
            else -> "Kenong"
        }
        val pad15Name = when {
            isGamelan || isBalinese -> "Gong Ageng"
            isZen || isTibetan -> "Temple Gong"
            isVietnam -> "Cong Chieng"
            else -> "Gong Ageng"
        }

        val pad1Voice = when {
            isZen -> AsianPercVoice.MOKUGYO_WOOD
            isSamul -> AsianPercVoice.TAIKO_RIM
            isVietnam -> AsianPercVoice.JANGGU_HEAD
            else -> AsianPercVoice.TAIKO_BARREL
        }
        val pad1Hz = when {
            isSamul -> tuned(percussionScaleHz(bonangLoMidi, subMidi, scale, 440f, 820f))
            isOpera -> tuned(percussionScaleHz(shimeMidi, subMidi, scale, 220f, 440f))
            isCarnatic -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 85f, 185f))
            isVietnam -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 95f, 210f))
            else -> tuned(percussionScaleHz(nagadoMidi, subMidi, scale, 72f, 225f))
        }

        val specs = listOf(
            // Pads 0..3: Taiko & Barrel Drums
            Triple(pad0Name, ChokeGroups.BASS, AsianPercPatch(
                voiceType = AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = tuned(odaikoHz),
                decayMs = vary(if (isZen || isTibetan) 740f else 620f, 0.14f),
                pitchGlideSemi = vary(if (isCarnatic) 12f else 10f, 0.14f),
                pitchGlideMs = vary(58f, 0.16f),
                barrelResonance = vary(if (isCarnatic) 0.80f else 0.72f, 0.10f),
                brightness = vary(0.45f, 0.14f),
                cutoffHz = vary(2400f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad1Name, 0, AsianPercPatch(
                voiceType = pad1Voice,
                fundamentalHz = pad1Hz,
                decayMs = vary(when {
                    isSamul -> 95f
                    isOpera -> 115f
                    isOkinawa || isVietnam -> 285f
                    isCarnatic -> 340f
                    else -> 360f
                }, 0.14f),
                pitchGlideSemi = when {
                    isZen || isSamul -> 0f
                    isVietnam -> vary(4.5f, 0.16f)
                    isCarnatic -> vary(5.5f, 0.16f)
                    else -> vary(7.5f, 0.16f)
                },
                pitchGlideMs = vary(if (isCarnatic) 55f else if (isOpera) 20f else 38f, 0.16f),
                barrelResonance = vary(when {
                    isCarnatic -> 0.86f
                    isZen -> 0.76f
                    isOpera -> 0.34f
                    isSamul -> 0.42f
                    else -> 0.56f
                }, 0.10f),
                brightness = vary(if (isSamul || isOpera) 0.88f else if (isCarnatic) 0.50f else 0.62f, 0.10f),
                cutoffHz = vary(when {
                    isSamul -> 9200f
                    isOpera -> 7600f
                    isCarnatic -> 2650f
                    else -> 3800f
                }, 0.12f),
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
                decayMs = vary(if (isVietnam) 190f else 135f, 0.14f),
                barrelResonance = vary(0.72f, 0.12f),
                brightness = vary(0.72f, 0.12f),
                cutoffHz = vary(5400f, 0.12f),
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
                decayMs = vary(95f, 0.15f),
                brightness = 0.95f,
                cutoffHz = vary(10400f, 0.08f),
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
                voiceType = if (isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = bonangLoHz,
                pitchGlideSemi = 0f,
                decayMs = vary(if (isBalinese) 540f else if (isTibetan || isZen) 1450f else 680f, 0.14f),
                ombakBeatHz = if (isVietnam) 0f else vary(ombakRate, 0.16f),
                barrelResonance = vary(if (isVietnam) 0.58f else 0.30f, 0.10f),
                brightness = vary(when {
                    isVietnam -> 0.85f
                    isTibetan || isZen -> 0.58f
                    else -> 0.74f
                }, 0.10f),
                cutoffHz = vary(if (isTibetan || isZen) 6800f else 8200f, 0.10f),
                resonanceQ = vary(if (isVietnam) 2.4f else 1.6f, 0.15f),
                drive = 0.15f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad13Name, 0, AsianPercPatch(
                voiceType = if (isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = bonangHiHz,
                pitchGlideSemi = 0f,
                decayMs = vary(if (isBalinese) 480f else if (isTibetan || isZen) 1300f else 580f, 0.14f),
                ombakBeatHz = if (isVietnam) 0f else vary(ombakRate * 1.1f, 0.16f),
                barrelResonance = vary(if (isVietnam) 0.54f else 0.28f, 0.10f),
                brightness = vary(if (isTibetan || isZen) 0.62f else 0.78f, 0.10f),
                cutoffHz = vary(if (isTibetan || isZen) 7600f else 9200f, 0.10f),
                resonanceQ = vary(if (isVietnam) 2.3f else 1.6f, 0.15f),
                drive = 0.15f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad14Name, 0, AsianPercPatch(
                voiceType = if (isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = percussionScaleHz(kenongMidi, subMidi, scale, 150f, 340f),
                pitchGlideSemi = 0f,
                decayMs = vary(if (isVietnam) 290f else if (isZen || isTibetan) 1550f else 980f, 0.14f),
                ombakBeatHz = if (isVietnam) 0f else vary(ombakRate * 0.85f, 0.16f),
                barrelResonance = vary(if (isVietnam) 0.74f else 0.34f, 0.10f),
                brightness = vary(if (isVietnam) 0.76f else if (isZen || isTibetan) 0.54f else 0.62f, 0.12f),
                cutoffHz = vary(if (isVietnam) 5800f else 6200f, 0.10f),
                resonanceQ = vary(if (isVietnam) 2.6f else 1.5f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad15Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = percussionScaleHz(gongAgengMidi, subMidi, scale, 65f, 155f),
                decayMs = vary(if (isTibetan) 1950f else 1550f, 0.14f),
                ombakBeatHz = vary(ombakRate * 0.65f, 0.16f),
                pitchGlideSemi = vary(-1.2f, 0.20f),
                pitchGlideMs = vary(280f, 0.15f),
                barrelResonance = vary(0.42f, 0.12f),
                brightness = vary(if (isTibetan || isZen) 0.50f else 0.56f, 0.12f),
                cutoffHz = vary(5200f, 0.10f),
                resonanceQ = vary(1.5f, 0.15f),
                drive = 0.22f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ))
        )

        val render: (Int, Triple<String, Int, AsianPercPatch>) -> KitPad = { idx, (label, muteGroup, rawPatch) ->
            checked()
            val patch = rawPatch.validated()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checked) else ShortArray(0)
            KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = muteGroup, asianPercPatch = patch)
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
        if (p.level <= 0f || velocity <= 0) return ShortArray(SR / 10)
        return AsianPercSession(p, velocity, checked).render()
    }

    private class AsianPercSession(
        private val p: AsianPercPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        private val oversampleShift = if (p.driveCharacter == DriveCharacter.WAVEFOLD && p.drive > 0.25f) 2 else 1
        private val oversample = 1 shl oversampleShift
        private val renderRate = SR * oversample
        private val invRenderRate = 1.0 / renderRate
        private val decayScale = when (p.voiceType) {
            AsianPercVoice.TAIKO_BARREL -> 0.42
            AsianPercVoice.JANGGU_HEAD -> 0.38
            AsianPercVoice.TAIKO_RIM -> 0.26
            AsianPercVoice.MOKUGYO_WOOD -> 0.24
            AsianPercVoice.HYOSHIGI_CLACK -> 0.20
            AsianPercVoice.OPERA_GONG -> 0.48
            AsianPercVoice.GAMELAN_BRONZE -> 0.52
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
        )

        private val ratios = when (p.voiceType) {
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
                else -> {
                    val contact = 0.18 + p.brightness * 0.30
                    0.55 + 0.45 * abs(sin(PI * contact * (m + 1)))
                }
            }
            brightTilt * strikeWeight / (1.0 + m * 0.36)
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
        private val displacedPitch = 2.0.pow(p.pitchGlideSemi / 12.0)
        private val pitchTarget = if (p.voiceType == AsianPercVoice.OPERA_GONG) displacedPitch else 1.0
        private var pitchRatio = if (p.voiceType == AsianPercVoice.OPERA_GONG) 1.0 else displacedPitch

        private val impactStep = exp(-1.0 / (renderRate * 0.0040))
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
            0.0020 + 0.0035 * ((0.68 - p.brightness) / 0.63).coerceIn(0.0, 1.0)
        } else 0.0014
        private val atkSamples = (renderRate * atkSec).roundToInt().coerceAtLeast(16)
        private val attack = DoubleArray(atkSamples) { 0.5 * (1.0 - cos(PI * it / atkSamples)) }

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
                val freqA = baseFrequencies[m] * pitchMult
                var phA = phasesA[m] + freqA * invRenderRate
                if (phA >= 1.0) phA -= if (phA < 2.0) 1.0 else floor(phA)
                phasesA[m] = phA
                val nyq = ((22000.0 - freqA) * 0.0005).coerceIn(0.0, 1.0)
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
                            val nyqB = ((22000.0 - freqB) * 0.0005).coerceIn(0.0, 1.0)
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
            val out = ShortArray(totalSamples)
            var usedSamples = totalSamples
            val outScale = p.level * velNorm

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
                val barrel = if (barrelSvf != null) {
                    barrelSvf.processBandPass(modalSum) * p.barrelResonance * 1.1
                } else 0.0

                val effImpact = impactEnv + bounceImpactEnv
                val needNoise = effImpact > 1e-4 || (splashHpf != null && splashEnv > 1e-5)
                val white = if (needNoise) rng.nextSigned() else 0.0
                val stickSnap = if (effImpact > 1e-4) {
                    stickLp += stickLpAlpha * (white - stickLp)
                    snapPhase += snapStep
                    if (snapPhase >= 1.0) snapPhase -= 1.0
                    (stickLp * 0.16 + SynthAudioCommon.fastSinNorm(snapPhase) * 0.22) * effImpact * p.brightness * stickGain * atk
                } else 0.0
                impactEnv *= impactStep
                bounceImpactEnv *= impactStep

                val metallicSplash = if (splashHpf != null && splashEnv > 1e-5) {
                    splashHpf.processHighPass(white * splashEnv * splashGain)
                } else 0.0
                splashEnv *= splashStep

                val raw = if (chappaHpf != null) {
                    (chappaHpf.processHighPass(modalSum * 0.85) + barrel * 0.25 + metallicSplash * 1.15) * atk + stickSnap * 1.15
                } else {
                    (modalSum + barrel + metallicSplash) * atk + stickSnap
                }

                val filtered = mainSvf.process(raw * 0.52)
                val frame = n ushr oversampleShift
                val fadeOut = tail.fade(frame)
                if (postChain.step(n, filtered, fadeOut * outScale)) {
                    out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, out[frame])) {
                        usedSamples = frame + 1
                        break
                    }
                }
            }

            checked()
            val result = tail.finish(out, usedSamples)
            checked()
            return result
        }
    }
}
