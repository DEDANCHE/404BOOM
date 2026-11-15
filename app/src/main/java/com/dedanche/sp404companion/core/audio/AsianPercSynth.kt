package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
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
        val g = resolveGenre(genre, random)
        val subMidi = MusicalScale.subKickMidiNote(rootNote)
        val scaleNotes = scale.generateNotes(subMidi, 24)
        fun pickScaleMidi(minIdx: Int, maxIdx: Int): Int {
            val lo = minIdx.coerceIn(0, scaleNotes.lastIndex)
            val hi = maxIdx.coerceIn(lo, scaleNotes.lastIndex)
            return scaleNotes[random.nextInt(lo, hi + 1)]
        }

        val odaikoHz = Sub808Synth.midiToHz(subMidi).toFloat().coerceIn(36f, 76f)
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

        val specs = listOf(
            // Pads 0..3: Taiko & Barrel Drums
            Triple(pad0Name, ChokeGroups.BASS, AsianPercPatch(
                voiceType = AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = vary(odaikoHz, 0.06f),
                decayMs = vary(if (isZen || isTibetan) 740f else 620f, 0.14f),
                pitchGlideSemi = vary(if (isCarnatic) 12f else 10f, 0.14f),
                pitchGlideMs = vary(58f, 0.16f),
                barrelResonance = vary(0.72f, 0.10f),
                brightness = vary(0.45f, 0.14f),
                cutoffHz = vary(2400f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad1Name, 0, AsianPercPatch(
                voiceType = if (isZen || isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = vary(Sub808Synth.midiToHz(nagadoMidi).toFloat().coerceIn(72f, 225f), 0.06f),
                decayMs = vary(if (isOpera) 150f else if (isOkinawa) 280f else 360f, 0.14f),
                pitchGlideSemi = vary(7.5f, 0.16f),
                pitchGlideMs = vary(38f, 0.16f),
                barrelResonance = vary(0.56f, 0.12f),
                brightness = vary(0.62f, 0.12f),
                cutoffHz = vary(3800f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad2Name, 0, AsianPercPatch(
                voiceType = if (isCarnatic) AsianPercVoice.JANGGU_HEAD else AsianPercVoice.TAIKO_BARREL,
                fundamentalHz = vary(Sub808Synth.midiToHz(shimeMidi).toFloat().coerceIn(155f, 340f), 0.06f),
                decayMs = vary(if (isCarnatic) 240f else 185f, 0.14f),
                pitchGlideSemi = vary(5.5f, 0.16f),
                pitchGlideMs = vary(22f, 0.15f),
                barrelResonance = vary(0.35f, 0.15f),
                brightness = vary(0.85f, 0.10f),
                cutoffHz = vary(7400f, 0.12f),
                drive = vary(driveBase + 0.06f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isOkinawa) "Paranku Rim" else "Taiko Ka Rim", 0, AsianPercPatch(
                voiceType = AsianPercVoice.TAIKO_RIM,
                fundamentalHz = vary(680f, 0.10f),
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
            Triple(if (isCarnatic) "Mridangam Gum" else "Janggu Kung", 0, AsianPercPatch(
                voiceType = AsianPercVoice.JANGGU_HEAD,
                fundamentalHz = vary((odaikoHz * (1.35f + random.nextFloat() * 0.25f)).coerceIn(68f, 130f), 0.06f),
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
            Triple(if (isCarnatic) "Mridangam Cha" else "Janggu Chae", 0, AsianPercPatch(
                voiceType = AsianPercVoice.JANGGU_HEAD,
                fundamentalHz = vary(Sub808Synth.midiToHz(shimeMidi + 7).toFloat().coerceIn(210f, 400f), 0.06f),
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
                fundamentalHz = vary(if (isBalinese) 960f else if (isTibetan) 1320f else 840f, 0.09f),
                decayMs = vary(if (isTibetan) 130f else 85f, 0.16f),
                ombakBeatHz = vary(ombakRate, 0.15f),
                brightness = vary(0.88f, 0.08f),
                cutoffHz = vary(11500f, 0.08f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad7Name, ChokeGroups.HATS, AsianPercPatch(
                voiceType = AsianPercVoice.CHAPPA_CYMBAL,
                fundamentalHz = vary(if (isBalinese) 960f else if (isTibetan) 1320f else 840f, 0.09f),
                decayMs = vary(if (isOpera || isTibetan) 620f else 440f, 0.16f),
                ombakBeatHz = vary(ombakRate, 0.15f),
                brightness = vary(0.94f, 0.06f),
                cutoffHz = 12800f,
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.18f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 8..11: Temple Wood & Opera Gongs
            Triple(pad8Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.MOKUGYO_WOOD,
                fundamentalHz = vary(Sub808Synth.midiToHz(bonangLoMidi).toFloat().coerceIn(300f, 590f), 0.06f),
                decayMs = vary(if (isVietnam) 190f else 135f, 0.14f),
                barrelResonance = vary(0.68f, 0.12f),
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
                fundamentalHz = vary(if (isZen) 640f else 1180f, 0.08f),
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
                voiceType = AsianPercVoice.OPERA_GONG,
                fundamentalHz = vary(Sub808Synth.midiToHz(bonangHiMidi).toFloat().coerceIn(440f, 920f), 0.05f),
                decayMs = vary(if (isSamul) 420f else 520f, 0.14f),
                ombakBeatHz = vary(ombakRate * 1.15f, 0.16f),
                pitchGlideSemi = vary(if (isSamul) 1.5f else if (isCarnatic) 6.5f else 4.2f, 0.15f),
                pitchGlideMs = vary(140f, 0.16f),
                brightness = vary(0.86f, 0.10f),
                cutoffHz = vary(9600f, 0.10f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = if (isSamul) 0.28f else 0.20f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad11Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.OPERA_GONG,
                fundamentalHz = vary(Sub808Synth.midiToHz(kenongMidi).toFloat().coerceIn(130f, 300f), 0.05f),
                decayMs = vary(if (isSamul || isTibetan) 1100f else 820f, 0.14f),
                ombakBeatHz = vary(ombakRate, 0.16f),
                pitchGlideSemi = vary(if (isSamul) -1.2f else -4.8f, 0.15f),
                pitchGlideMs = vary(210f, 0.16f),
                brightness = vary(0.78f, 0.10f),
                cutoffHz = vary(7800f, 0.10f),
                resonanceQ = vary(1.7f, 0.15f),
                drive = 0.24f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 12..15: Gamelan Bronze, Lithophone & Singing Bowls (Scale-Tuned)
            Triple(pad12Name, 0, AsianPercPatch(
                voiceType = if (isVietnam) AsianPercVoice.MOKUGYO_WOOD else AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = bonangLoHz,
                pitchGlideSemi = 0f,
                decayMs = vary(if (isBalinese) 540f else if (isTibetan) 1350f else 680f, 0.14f),
                ombakBeatHz = vary(ombakRate, 0.16f),
                brightness = vary(if (isVietnam) 0.85f else 0.74f, 0.10f),
                cutoffHz = vary(8200f, 0.10f),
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
                decayMs = vary(if (isBalinese) 480f else if (isTibetan) 1200f else 580f, 0.14f),
                ombakBeatHz = vary(ombakRate * 1.1f, 0.16f),
                brightness = vary(0.78f, 0.10f),
                cutoffHz = vary(9200f, 0.10f),
                resonanceQ = vary(if (isVietnam) 2.3f else 1.6f, 0.15f),
                drive = 0.15f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(pad14Name, 0, AsianPercPatch(
                voiceType = AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = percussionScaleHz(kenongMidi, subMidi, scale, 150f, 340f),
                pitchGlideSemi = 0f,
                decayMs = vary(if (isZen || isTibetan) 1450f else 980f, 0.14f),
                ombakBeatHz = vary(ombakRate * 0.85f, 0.16f),
                brightness = vary(0.62f, 0.12f),
                cutoffHz = vary(6200f, 0.10f),
                resonanceQ = vary(1.5f, 0.15f),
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
                brightness = vary(0.56f, 0.12f),
                cutoffHz = vary(5200f, 0.10f),
                resonanceQ = vary(1.5f, 0.15f),
                drive = 0.22f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ))
        )

        return specs.mapIndexed { idx, (label, muteGroup, rawPatch) ->
            checkCancelled()
            val patch = rawPatch.validated()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = muteGroup, asianPercPatch = patch)
        }
    }

    fun renderPad(patch: AsianPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val oversample = 2
        val renderRate = SR * oversample
        val decayTau = (p.decayMs / 1000.0) * 0.42
        val totalSec = (decayTau * 6.8 + 0.08).coerceIn(0.10, 4.2)
        val totalSamples = (totalSec * SR).roundToInt().coerceAtLeast(1024)
        val renderLen = totalSamples * oversample
        val rng = FastAudioRng(p.seed.toLong() * 83492791L + 11L)

        val dynCutoff = (p.cutoffHz * (0.55 + 0.45 * velNorm)).coerceIn(350.0, 16000.0)
        val mainSvf = ResonantSvf(dynCutoff, p.resonanceQ.toDouble(), renderRate)
        val barrelRatio = if (p.voiceType == AsianPercVoice.JANGGU_HEAD) 1.16 else 1.42
        val barrelSvf = ResonantSvf((p.fundamentalHz * barrelRatio).coerceIn(55.0, 1600.0), 3.4, renderRate)
        val chappaHpf = ResonantSvf(4400.0, 1.1, renderRate)
        val splashHpf = ResonantSvf(4400.0, 1.1, renderRate)
        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = AntiAliasFilter.BUTTERWORTH_IIR,
            sampleRate = SR,
            oversample = oversample,
            subProtect = p.fundamentalHz < 120f
        )

        val ratios = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE -> doubleArrayOf(1.0, 1.48, 2.01, 2.67, 3.45)
            AsianPercVoice.OPERA_GONG -> doubleArrayOf(1.0, 1.41, 2.18, 3.05, 4.12)
            AsianPercVoice.MOKUGYO_WOOD -> doubleArrayOf(1.0, 1.62, 2.48, 3.74, 5.10)
            AsianPercVoice.HYOSHIGI_CLACK -> doubleArrayOf(1.0, 2.76, 5.40, 8.93, 12.10)
            AsianPercVoice.TAIKO_RIM -> doubleArrayOf(1.0, 1.78, 2.86, 4.15, 5.62)
            AsianPercVoice.JANGGU_HEAD -> doubleArrayOf(1.0, 1.98, 2.97, 4.13, 5.21)
            AsianPercVoice.CHAPPA_CYMBAL -> doubleArrayOf(1.0, 1.342, 1.665, 2.138, 2.664)
            else -> doubleArrayOf(1.0, 1.593, 2.135, 2.295, 2.917)
        }
        val modeDamp = when (p.voiceType) {
            AsianPercVoice.GAMELAN_BRONZE, AsianPercVoice.OPERA_GONG -> doubleArrayOf(1.0, 1.25, 1.55, 1.95, 2.45)
            AsianPercVoice.CHAPPA_CYMBAL -> doubleArrayOf(1.0, 1.15, 1.30, 1.48, 1.70)
            else -> doubleArrayOf(1.0, 1.45, 1.95, 2.45, 3.10)
        }
        val contact = 0.18 + p.brightness * 0.30
        val modeWeights = DoubleArray(5) { m ->
            val brightTilt = (0.45 + 0.55 * p.brightness).pow(m * 0.55)
            val strikeWeight = (0.55 + 0.45 * kotlin.math.abs(sin(PI * contact * (m + 1))))
            brightTilt * strikeWeight / (1.0 + m * 0.35)
        }

        val phasesA = DoubleArray(5)
        val phasesB = DoubleArray(5)
        val modeEnvs = DoubleArray(5) { 1.0 }
        val modeSteps = DoubleArray(5) { m -> exp(-1.0 / (renderRate * (decayTau / modeDamp[m]))) }
        val useOmbakPair = p.ombakBeatHz > 0.05f && p.voiceType in setOf(
            AsianPercVoice.GAMELAN_BRONZE, AsianPercVoice.OPERA_GONG, AsianPercVoice.CHAPPA_CYMBAL
        )

        val glideTau = (p.pitchGlideMs / 1000.0) * 0.45
        val glideStep = exp(-1.0 / (renderRate * glideTau.coerceAtLeast(0.002)))
        var glideEnv = 1.0
        val impactStep = exp(-1.0 / (renderRate * 0.0040))
        var impactEnv = 1.0
        val splashStep = exp(-1.0 / (renderRate * (decayTau * 0.55)))
        var splashEnv = 1.0
        val hyoshigiBounceSample = if (p.voiceType == AsianPercVoice.HYOSHIGI_CLACK) ((0.010 + 0.008 * (1.0 - p.brightness)) * renderRate).roundToInt() else -1
        val bounceRampSamples = (0.0012 * renderRate).roundToInt().coerceAtLeast(8)
        var bounceModeScale = 0.0
        val bounceModeStep = exp(-1.0 / (renderRate * (decayTau * 0.72)))
        var bounceImpactEnv = 0.0

        val out = ShortArray(totalSamples)
        val atkSamples = (renderRate * 0.0014).roundToInt().coerceAtLeast(16)
        val releaseSamples = (totalSamples * 0.14).coerceIn(SR * 0.025, SR * 0.180)
        var stickLp = 0.0
        val stickLpAlpha = 1.0 - exp(-2.0 * PI * 3600.0 / renderRate)

        for (n in 0 until renderLen) {
            if ((n and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val atk = if (n < atkSamples) 0.5 * (1.0 - cos(PI * n / atkSamples)) else 1.0
            if (hyoshigiBounceSample >= 0 && n in hyoshigiBounceSample until (hyoshigiBounceSample + bounceRampSamples)) {
                val ramp = 1.0 / bounceRampSamples
                bounceModeScale = (bounceModeScale + 0.58 * ramp).coerceAtMost(0.60)
                bounceImpactEnv = (bounceImpactEnv + 0.75 * ramp).coerceAtMost(0.80)
            }
            // Opera gongs glide smoothly *after* initial strike; drums drop from impact tension
            val pitchMult = if (p.voiceType == AsianPercVoice.OPERA_GONG) {
                2.0.pow((p.pitchGlideSemi * (1.0 - glideEnv)) / 12.0)
            } else {
                2.0.pow((p.pitchGlideSemi * glideEnv) / 12.0)
            }
            glideEnv *= glideStep

            var modalSum = 0.0
            for (m in 0 until 5) {
                val freqA = p.fundamentalHz * ratios[m] * pitchMult
                phasesA[m] += freqA / renderRate
                if (phasesA[m] >= 1.0) phasesA[m] -= floor(phasesA[m])
                val nyq = ((22000.0 - freqA) / 2000.0).coerceIn(0.0, 1.0)
                if (nyq > 0.0) {
                    val fmJitter = if (p.voiceType == AsianPercVoice.OPERA_GONG || p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) {
                        0.042 * SynthAudioCommon.fastSinNorm(phasesA[(m + 2) % 5]) * modeEnvs[0] * nyq
                    } else 0.0
                    var s = SynthAudioCommon.fastSinNorm((phasesA[m] + fmJitter).let { it - floor(it) })
                    if (useOmbakPair) {
                        val freqB = freqA + p.ombakBeatHz * (1.0 + m * 0.25)
                        phasesB[m] += freqB / renderRate
                        if (phasesB[m] >= 1.0) phasesB[m] -= floor(phasesB[m])
                        s = 0.55 * s + 0.45 * SynthAudioCommon.fastSinNorm(phasesB[m])
                    }
                    modalSum += s * modeWeights[m] * (modeEnvs[m] + bounceModeScale * 0.55) * nyq
                }
                modeEnvs[m] *= modeSteps[m]
            }
            bounceModeScale *= bounceModeStep

            val barrel = if (p.barrelResonance > 0.01f) {
                barrelSvf.processBandPass(modalSum) * p.barrelResonance * 1.1
            } else 0.0

            val effImpact = impactEnv + bounceImpactEnv
            val white = rng.nextSigned()
            stickLp += stickLpAlpha * (white - stickLp)
            val stickSnap = if (effImpact > 1e-4) {
                (stickLp * 0.14 + SynthAudioCommon.fastSinNorm(phasesA[2]) * 0.22) * effImpact * p.brightness * 0.40 * atk
            } else 0.0
            impactEnv *= impactStep
            bounceImpactEnv *= impactStep

            val metallicSplash = if ((p.voiceType == AsianPercVoice.CHAPPA_CYMBAL || p.voiceType == AsianPercVoice.OPERA_GONG) && splashEnv > 1e-5) {
                val bronzeNoise = white * splashEnv * (if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) 0.26 else 0.05)
                splashHpf.processHighPass(bronzeNoise)
            } else 0.0
            splashEnv *= splashStep

            val raw = if (p.voiceType == AsianPercVoice.CHAPPA_CYMBAL) {
                (chappaHpf.processHighPass(modalSum * 0.85) + stickSnap * 1.15 + metallicSplash * 1.15) * atk
            } else {
                (modalSum + barrel + metallicSplash) * atk + stickSnap
            }

            val filtered = mainSvf.process(raw * 0.56)
            val frame = n / oversample
            val rem = (totalSamples - 1 - frame).toDouble()
            val fadeOut = if (rem >= releaseSamples) 1.0 else 0.5 * (1.0 - cos(PI * (rem / releaseSamples).coerceIn(0.0, 1.0)))
            if (postChain.step(n, filtered, fadeOut * p.level * velNorm)) {
                out[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        out[0] = 0
        out[out.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(out)
    }
}
