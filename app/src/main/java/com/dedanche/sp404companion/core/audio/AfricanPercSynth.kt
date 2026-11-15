package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Sound-design genres (+ ANY wildcard) for the [AFR] African Percussion & Poly-Rhythmic Ensemble Engine.
 */
enum class AfricanPercGenre(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    WEST_AFRICAN_MANDE("West African Mande", "Mande", "Dunun trio, goblet djembe, tama talking drum & balafon"),
    AFROBEAT_LAGOS("Afrobeat Lagos", "Afrobeat", "Punchy ashiko/conga groove, gankogui bells & crisp shekere"),
    AMAPIANO_LOG("Amapiano & Afro-Log", "Amapiano", "Deep wooden log-drum sub thumps, shaker sweeps & rim clicks"),
    ETHIO_GROOVE("Ethio-Jazz Groove", "Ethio", "Warm kebero skin, talking-drum bends & buzzing krar & bowed masinko"),
    CONGOLESE_SOUKOUS("Congolese Soukous", "Soukous", "Bright talking drums, lokole slit-log & high iron bells"),
    NYABINGHI_ROOTS("Nyabinghi Roots", "Nyabinghi", "Deep fundeh/repeater drums, calabash thuds & gourd rattle"),
    GNAGA_MOROCCAN("Moroccan Gnawa & Krakeb", "Gnawa", "Deep guembri/tbel pulse, iron qraqeb clatters & trance buzz"),
    AFRO_HOUSE_TRIBAL("Afro-House & Tribal Tech", "Afro House", "Tight club djembe/conga rollers, crisp shakers & warm log bass"),
    SHONA_MBIRA_ZIM("Zimbabwe Shona Mbira", "Shona Mbira", "Interlocking hosho gourd shakers, deep ngoma & buzzing dezze mbira"),
    SENEGAL_SABAR("Senegalese Sabar & Tama", "Sabar", "High-tension sabar stick cracks, rapid tama pitch bends & bass gorong"),
    ANY("Random / Any", "Any", "Randomly pick an African percussion style");

    val label: String get() = displayName
    val tagline: String get() = description
}

enum class AfricanPercVoice(val shortLabel: String) {
    DUNUN_BASS("DUN"),
    LOG_DRUM("LOG"),
    DJEMBE_OPEN("DJM"),
    DJEMBE_SLAP("SLP"),
    DJEMBE_MUTE("MUT"),
    TAMA_TALKING("TAM"),
    GANKOGUI_BELL("BEL"),
    SHEKERE_RATTLE("SHK"),
    BALAFON_BAR("BLF"),
    MBIRA_TINE("MBR"),
    KEBERO_RIM("RIM"),
    KRAR_STRING("KRR"),
    MASINKO_STRING("MSK"),
    KEBERO_SKIN("KEB")
}

data class AfricanPercPatch(
    val voiceType: AfricanPercVoice = AfricanPercVoice.DJEMBE_OPEN,
    val fundamentalHz: Float = 165f,
    val decayMs: Float = 280f,
    val pitchBendSemi: Float = 4f,
    val pitchBendMs: Float = 55f,
    val pitchBendUp: Boolean = false,
    val cavityHz: Float = 92f,
    val cavityMix: Float = 0.42f,
    val buzzAmount: Float = 0.18f,
    val rattleDensity: Float = 0.45f,
    val cutoffHz: Float = 6200f,
    val resonanceQ: Float = 1.4f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val level: Float = 0.88f,
    val seed: Int = 1
) {
    fun validated(): AfricanPercPatch = copy(
        fundamentalHz = (if (fundamentalHz.isFinite()) fundamentalHz else 165f).coerceIn(38f, 1800f),
        decayMs = (if (decayMs.isFinite()) decayMs else 280f).coerceIn(45f, 1600f),
        pitchBendSemi = (if (pitchBendSemi.isFinite()) pitchBendSemi else 4f).coerceIn(-18f, 18f),
        pitchBendMs = (if (pitchBendMs.isFinite()) pitchBendMs else 55f).coerceIn(10f, 360f),
        cavityHz = (if (cavityHz.isFinite()) cavityHz else 92f).coerceIn(45f, 950f),
        cavityMix = (if (cavityMix.isFinite()) cavityMix else 0.42f).coerceIn(0f, 1f),
        buzzAmount = (if (buzzAmount.isFinite()) buzzAmount else 0.18f).coerceIn(0f, 1f),
        rattleDensity = (if (rattleDensity.isFinite()) rattleDensity else 0.45f).coerceIn(0f, 1f),
        cutoffHz = (if (cutoffHz.isFinite()) cutoffHz else 6200f).coerceIn(400f, 16000f),
        resonanceQ = (if (resonanceQ.isFinite()) resonanceQ else 1.4f).coerceIn(0.5f, 6.0f),
        drive = (if (drive.isFinite()) drive else 0.22f).coerceIn(0f, 1f),
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0f, 1f)
    )
}

/**
 * Pure Kotlin [AFR] African Percussion & Poly-Rhythmic Ensemble Synthesizer.
 *
 * Models coupled skin + Helmholtz goblet/gourd cavities (Dunun, Djembe),
 * tension-cord talking-drum glides (Tama), forged iron double-bells (Gankogui),
 * calabash bead shakers (Shekere), mirliton-buzzed Balafon/Mbira resonators, kebero skin/rim, and harmonic plucked/bowed strings.
 */
object AfricanPercSynth {
    private const val SR = DrumSynth.SAMPLE_RATE

    fun resolveGenre(genre: AfricanPercGenre, random: Random): AfricanPercGenre {
        if (genre != AfricanPercGenre.ANY) return genre
        val pool = AfricanPercGenre.entries.filter { it != AfricanPercGenre.ANY }
        return pool[random.nextInt(pool.size)]
    }

    fun generateRandomAfricanPercKit(
        genre: AfricanPercGenre = AfricanPercGenre.ANY,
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

        val bassHz = Sub808Synth.midiToHz(subMidi).toFloat().coerceIn(42f, 88f)
        val fifthMidi = pickScaleMidi(3, 6)
        val octMidi = pickScaleMidi(5, 9)
        val thirdMidi = pickScaleMidi(7, 12)
        val upperFifthMidi = pickScaleMidi(10, 15)
        val upperOctMidi = pickScaleMidi(13, 19)
        val melodicMidiA = pickScaleMidi(14, 21)
        val melodicMidiB = pickScaleMidi(15, 23)
        val bellLoHz = percussionScaleHz(upperOctMidi + 7, subMidi, scale, 400f, 820f)
        val bellHiHz = percussionScaleHz(upperOctMidi + 14, subMidi, scale, maxOf(620f, bellLoHz * 1.20f), 1640f)

        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (g) {
            AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFRO_HOUSE_TRIBAL -> DriveCharacter.TUBE_ASYMMETRIC
            AfricanPercGenre.SENEGAL_SABAR, AfricanPercGenre.GNAGA_MOROCCAN -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.TAPE_WARMTH
        }
        val driveBase = when (g) {
            AfricanPercGenre.AMAPIANO_LOG, AfricanPercGenre.AFROBEAT_LAGOS, AfricanPercGenre.AFRO_HOUSE_TRIBAL -> 0.28f
            AfricanPercGenre.NYABINGHI_ROOTS, AfricanPercGenre.SENEGAL_SABAR, AfricanPercGenre.GNAGA_MOROCCAN -> 0.32f
            else -> 0.20f
        }
        fun nextSeed() = random.nextInt(1, 999999)
        fun vary(base: Float, pct: Float) = base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        val isAmapiano = g == AfricanPercGenre.AMAPIANO_LOG || g == AfricanPercGenre.AFRO_HOUSE_TRIBAL
        val isAfrobeat = g == AfricanPercGenre.AFROBEAT_LAGOS
        val isEthio = g == AfricanPercGenre.ETHIO_GROOVE
        val isSoukous = g == AfricanPercGenre.CONGOLESE_SOUKOUS
        val isNyabinghi = g == AfricanPercGenre.NYABINGHI_ROOTS
        val isGnawa = g == AfricanPercGenre.GNAGA_MOROCCAN
        val isShona = g == AfricanPercGenre.SHONA_MBIRA_ZIM
        val isSabar = g == AfricanPercGenre.SENEGAL_SABAR

        val bassLabel0 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Drum Lo"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tribal Log Sub"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Ashiko Bass"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Bass"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Lokole Bass"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Nyabinghi Bass"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Bass"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Bass"
            AfricanPercGenre.SENEGAL_SABAR -> "Gorong Bass"
            else -> "Dunun Bass"
        }
        val bassLabel1 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Drum Hi"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Afro Kick Log"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Lo"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Mid"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Lokole Hi"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Fundeh Lo"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Guembri Thmp"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Mutumba Lo"
            AfricanPercGenre.SENEGAL_SABAR -> "Mbung Mbung"
            else -> "Kenkeni"
        }
        val bassLabel2 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Log Thump"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tom Roller"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Hi"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Rim"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Tam-Tam Mid"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Lo"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Rim"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Mid"
            AfricanPercGenre.SENEGAL_SABAR -> "Lambe Mid"
            else -> "Sangban"
        }
        val midLabel4 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Afro Wood"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Club Conga"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Ashiko Tone"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Open"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Tone"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Open"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Open"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Open"
            AfricanPercGenre.SENEGAL_SABAR -> "Nder Open"
            else -> "Djembe Tone"
        }
        val slapLabel5 = when (g) {
            AfricanPercGenre.AMAPIANO_LOG -> "Amapiano Rim"
            AfricanPercGenre.AFRO_HOUSE_TRIBAL -> "Tribal Slap"
            AfricanPercGenre.AFROBEAT_LAGOS -> "Conga Slap"
            AfricanPercGenre.ETHIO_GROOVE -> "Kebero Slap"
            AfricanPercGenre.CONGOLESE_SOUKOUS -> "Ngoma Slap"
            AfricanPercGenre.NYABINGHI_ROOTS -> "Repeater Slap"
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tarija Slap"
            AfricanPercGenre.SHONA_MBIRA_ZIM -> "Ngoma Slap"
            AfricanPercGenre.SENEGAL_SABAR -> "Sabar Stick"
            else -> "Djembe Slap"
        }
        val bellLoLabel = when {
            isAfrobeat -> "Agogo Lo"
            isSoukous -> "Toke Bell Lo"
            isGnawa -> "Qraqeb Open"
            isShona -> "Ngororombe Lo"
            else -> "Gankogui Lo"
        }
        val bellHiLabel = when {
            isAfrobeat -> "Agogo Hi"
            isSoukous -> "Toke Bell Hi"
            isGnawa -> "Qraqeb Shut"
            isShona -> "Ngororombe Hi"
            else -> "Gankogui Hi"
        }
        val melodicLabel14 = when {
            isEthio -> "Krar Pluck"
            isAmapiano -> "Marimba Log"
            isGnawa -> "Guembri Plk"
            isShona -> "Dezze Low"
            else -> "Balafon Buzz"
        }
        val melodicLabel15 = when {
            isNyabinghi -> "Kalimba Thmb"
            isEthio -> "Masinko Bow"
            isShona -> "Nhare Mbira"
            isSabar -> "Xalam Pluck"
            else -> "Mbira Pluck"
        }

        val specs = listOf(
            // Pads 0..3: Low / Bass & Dunun / Log Foundation
            Triple(bassLabel0, ChokeGroups.BASS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else if (isAmapiano) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = vary(bassHz, 0.06f),
                decayMs = vary(if (isAmapiano) 510f else if (isNyabinghi || isGnawa) 490f else 420f, 0.14f),
                pitchBendSemi = vary(if (isAmapiano) 13.5f else if (isSabar) 12.5f else 11f, 0.14f),
                pitchBendMs = vary(if (isAmapiano) 62f else 48f, 0.15f),
                cavityHz = vary((bassHz * 1.12f).coerceIn(48f, 120f), 0.08f),
                cavityMix = vary(if (isAmapiano) 0.48f else 0.62f, 0.12f),
                buzzAmount = if (isGnawa) vary(0.28f, 0.2f) else 0.12f,
                cutoffHz = vary(if (isAmapiano) 2100f else 2800f, 0.15f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel1, 0, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else if (isAmapiano || (isShona && random.nextBoolean())) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = vary(Sub808Synth.midiToHz(octMidi).toFloat().coerceIn(72f, 240f), 0.06f),
                decayMs = vary(if (isAmapiano) 290f else 210f, 0.15f),
                pitchBendSemi = vary(if (isAmapiano) 9f else 6.5f, 0.16f),
                pitchBendMs = vary(28f, 0.16f),
                cavityHz = vary(if (isAmapiano) 128f else 185f, 0.10f),
                cavityMix = vary(0.38f, 0.14f),
                buzzAmount = if (isGnawa) vary(0.35f, 0.2f) else 0.10f,
                cutoffHz = vary(if (isAmapiano) 3200f else 4600f, 0.14f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel2, 0, AfricanPercPatch(
                voiceType = if (isEthio || isGnawa) AfricanPercVoice.KEBERO_RIM else if (isAmapiano && random.nextBoolean()) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = if (isEthio || isGnawa) vary(720f, 0.07f) else vary(Sub808Synth.midiToHz(fifthMidi).toFloat().coerceIn(85f, 175f), 0.06f),
                decayMs = vary(if (isEthio || isGnawa) 85f else 280f, 0.15f),
                pitchBendSemi = vary(if (isEthio || isGnawa) 0.7f else 8f, 0.16f),
                pitchBendMs = vary(34f, 0.15f),
                cavityHz = vary(132f, 0.12f),
                cavityMix = vary(if (isEthio || isGnawa) 0.14f else 0.48f, 0.12f),
                cutoffHz = vary(if (isEthio || isGnawa) 8800f else 3600f, 0.14f),
                drive = vary(driveBase * 0.9f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isNyabinghi) "Calabash Bass" else if (isSabar) "Tulli Bass" else "Djembe Bass", ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_OPEN,
                fundamentalHz = vary((bassHz * (1.28f + random.nextFloat() * 0.22f)).coerceIn(68f, 125f), 0.06f),
                decayMs = vary(310f, 0.14f),
                pitchBendSemi = vary(9f, 0.15f),
                pitchBendMs = vary(36f, 0.15f),
                cavityHz = vary(82f, 0.10f),
                cavityMix = vary(0.68f, 0.10f),
                cutoffHz = vary(3200f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 4..7: Hand Drum / Djembe / Conga Articulations (Choke Group)
            Triple(midLabel4, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else AfricanPercVoice.DJEMBE_OPEN,
                fundamentalHz = vary(Sub808Synth.midiToHz(thirdMidi).toFloat().coerceIn(165f, 310f), 0.06f),
                decayMs = vary(240f, 0.14f),
                pitchBendSemi = vary(5.5f, 0.18f),
                pitchBendMs = vary(28f, 0.15f),
                cavityHz = vary(115f, 0.12f),
                cavityMix = vary(0.45f, 0.12f),
                cutoffHz = vary(5400f, 0.14f),
                drive = vary(driveBase * 0.8f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(slapLabel5, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else AfricanPercVoice.DJEMBE_SLAP,
                fundamentalHz = vary(Sub808Synth.midiToHz(upperFifthMidi).toFloat().coerceIn(250f, 460f), 0.06f),
                decayMs = vary(if (isAmapiano) 115f else if (isSabar) 125f else 155f, 0.15f),
                pitchBendSemi = vary(if (isSabar) 9.5f else 7f, 0.16f),
                pitchBendMs = vary(18f, 0.15f),
                cavityHz = vary(128f, 0.10f),
                cavityMix = vary(0.25f, 0.15f),
                cutoffHz = vary(if (isSabar) 10200f else 8800f, 0.12f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = vary(driveBase + 0.08f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isSabar) "Sabar Flam" else "Djembe Flam", ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_SLAP,
                fundamentalHz = vary(Sub808Synth.midiToHz(upperFifthMidi - 2).toFloat().coerceIn(230f, 430f), 0.06f),
                decayMs = vary(185f, 0.14f),
                pitchBendSemi = vary(6.5f, 0.16f),
                pitchBendMs = vary(22f, 0.15f),
                cavityHz = vary(120f, 0.10f),
                cavityMix = vary(0.30f, 0.14f),
                rattleDensity = vary(0.72f, 0.15f),
                cutoffHz = vary(8200f, 0.12f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isSabar) "Nder Mute" else "Djembe Mute", ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_MUTE,
                fundamentalHz = vary(Sub808Synth.midiToHz(octMidi + 5).toFloat().coerceIn(140f, 245f), 0.06f),
                decayMs = vary(82f, 0.16f),
                pitchBendSemi = vary(3.2f, 0.18f),
                pitchBendMs = vary(16f, 0.15f),
                cavityHz = vary(95f, 0.10f),
                cavityMix = vary(0.35f, 0.14f),
                cutoffHz = vary(2900f, 0.14f),
                drive = vary(driveBase * 0.7f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 8..11: Talking Drum & Forged Iron Bells
            Triple(if (isSabar) "Tama Glide Up" else "Tama Lo-Hi", 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.TAMA_TALKING,
                fundamentalHz = vary(Sub808Synth.midiToHz(thirdMidi - 2).toFloat().coerceIn(135f, 245f), 0.06f),
                decayMs = vary(290f, 0.14f),
                pitchBendSemi = vary(if (isSoukous || isSabar) 11.5f else 9.5f, 0.15f),
                pitchBendMs = vary(110f, 0.18f),
                pitchBendUp = true,
                cavityHz = vary(148f, 0.10f),
                cavityMix = vary(0.32f, 0.14f),
                cutoffHz = vary(5200f, 0.12f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isSabar) "Tama Glide Dn" else "Tama Hi-Lo", 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.TAMA_TALKING,
                fundamentalHz = vary(Sub808Synth.midiToHz(thirdMidi).toFloat().coerceIn(145f, 260f), 0.06f),
                decayMs = vary(260f, 0.14f),
                pitchBendSemi = vary(if (isSabar) 10.5f else 8.5f, 0.15f),
                pitchBendMs = vary(95f, 0.18f),
                pitchBendUp = false,
                cavityHz = vary(165f, 0.10f),
                cavityMix = vary(0.30f, 0.14f),
                cutoffHz = vary(5600f, 0.12f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bellLoLabel, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.GANKOGUI_BELL,
                fundamentalHz = bellLoHz,
                decayMs = vary(if (isGnawa) 220f else 310f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 14f,
                buzzAmount = vary(if (isGnawa) 0.28f else 0.12f, 0.20f),
                cutoffHz = vary(9600f, 0.10f),
                resonanceQ = vary(2.0f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bellHiLabel, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.GANKOGUI_BELL,
                fundamentalHz = bellHiHz,
                decayMs = vary(if (isGnawa) 140f else 260f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 12f,
                buzzAmount = vary(if (isGnawa) 0.32f else 0.14f, 0.20f),
                cutoffHz = vary(11200f, 0.10f),
                resonanceQ = vary(2.1f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 12..15: Shakers, Balafon & Mbira
            Triple(if (isNyabinghi) "Gourd Rattle" else if (isShona) "Hosho Shake" else "Shekere Down", 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.SHEKERE_RATTLE,
                fundamentalHz = vary(320f, 0.12f),
                decayMs = vary(if (isAmapiano || isShona) 195f else 165f, 0.16f),
                cavityHz = vary(360f, 0.12f),
                cavityMix = vary(0.42f, 0.15f),
                rattleDensity = vary(0.85f, 0.12f),
                cutoffHz = vary(9800f, 0.10f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.14f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isShona) "Hosho Accent" else "Shekere Slap", 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.SHEKERE_RATTLE,
                fundamentalHz = vary(180f, 0.12f),
                decayMs = vary(115f, 0.16f),
                cavityHz = vary(210f, 0.12f),
                cavityMix = vary(0.72f, 0.12f),
                rattleDensity = vary(0.55f, 0.15f),
                cutoffHz = vary(8400f, 0.10f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = 0.22f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(melodicLabel14, 0, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KRAR_STRING else if (isShona) AfricanPercVoice.MBIRA_TINE else AfricanPercVoice.BALAFON_BAR,
                fundamentalHz = percussionScaleHz(melodicMidiA, subMidi, scale, 310f, 820f),
                pitchBendSemi = 0f,
                rattleDensity = 0f,
                decayMs = vary(if (isShona) 420f else 340f, 0.14f),
                buzzAmount = vary(if (g == AfricanPercGenre.WEST_AFRICAN_MANDE || isEthio || isShona || isGnawa) 0.52f else 0.26f, 0.18f),
                cavityHz = percussionScaleHz(melodicMidiA, subMidi, scale, 280f, 800f),
                cavityMix = vary(0.52f, 0.12f),
                cutoffHz = vary(7600f, 0.12f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.20f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(melodicLabel15, 0, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.MASINKO_STRING else AfricanPercVoice.MBIRA_TINE,
                fundamentalHz = percussionScaleHz(melodicMidiB, subMidi, scale, 380f, 980f),
                pitchBendSemi = 0f,
                rattleDensity = 0f,
                decayMs = vary(if (isShona) 540f else 460f, 0.14f),
                buzzAmount = vary(if (isNyabinghi) 0.18f else if (isShona) 0.58f else 0.42f, 0.18f),
                cavityHz = vary(260f, 0.12f),
                cavityMix = vary(0.45f, 0.12f),
                cutoffHz = vary(8800f, 0.12f),
                resonanceQ = vary(1.5f, 0.15f),
                drive = 0.16f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ))
        )

        return specs.mapIndexed { idx, (label, muteGroup, rawPatch) ->
            checkCancelled()
            val patch = rawPatch.validated()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = muteGroup, africanPercPatch = patch)
        }
    }

    fun renderPad(patch: AfricanPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val oversample = 2
        val renderRate = SR * oversample
        val decayTau = (p.decayMs / 1000.0) * 0.38
        val totalSec = (decayTau * 6.8 + 0.06).coerceIn(0.10, 3.2)
        val totalSamples = (totalSec * SR).roundToInt().coerceAtLeast(1024)
        val renderLen = totalSamples * oversample
        val rng = FastAudioRng(p.seed.toLong() * 51782911L + 7L)

        val dynCutoff = (p.cutoffHz * (0.55 + 0.45 * velNorm)).coerceIn(350.0, 16000.0)
        val mainSvf = ResonantSvf(dynCutoff, p.resonanceQ.toDouble(), renderRate)
        val cavitySvf = ResonantSvf(p.cavityHz.toDouble(), if (p.voiceType == AfricanPercVoice.BALAFON_BAR) 8.5 else 3.2, renderRate)
        val beadBp = ResonantSvf(4400.0, 1.8, renderRate)
        val buzzBp = ResonantSvf(1350.0, 2.0, renderRate)
        val bowFrictionBp = ResonantSvf(2100.0, 1.4, renderRate)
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
            AfricanPercVoice.KEBERO_SKIN -> doubleArrayOf(1.0, 1.52, 2.25, 3.08)
            AfricanPercVoice.DUNUN_BASS -> doubleArrayOf(1.0, 1.48, 2.05, 2.81)
            AfricanPercVoice.KEBERO_RIM -> doubleArrayOf(1.0, 2.71, 4.63, 7.19)
            AfricanPercVoice.KRAR_STRING, AfricanPercVoice.MASINKO_STRING -> doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
            AfricanPercVoice.LOG_DRUM -> doubleArrayOf(1.0, 1.98, 2.97, 4.02)
            AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(1.0, 1.49, 2.38, 3.62)
            AfricanPercVoice.BALAFON_BAR -> doubleArrayOf(1.0, 2.756, 5.404, 8.93)
            AfricanPercVoice.MBIRA_TINE -> doubleArrayOf(1.0, 2.98, 6.24, 9.85)
            else -> doubleArrayOf(1.0, 1.593, 2.135, 2.917)
        }
        val modeDamp = when (p.voiceType) {
            AfricanPercVoice.KEBERO_SKIN -> doubleArrayOf(1.0, 1.35, 1.9, 2.6)
            AfricanPercVoice.KRAR_STRING -> doubleArrayOf(1.0, 1.15, 1.4, 1.85, 2.5, 3.3)
            AfricanPercVoice.MASINKO_STRING -> doubleArrayOf(1.0, 1.02, 1.06, 1.12, 1.2, 1.3)
            AfricanPercVoice.KEBERO_RIM -> doubleArrayOf(1.0, 1.6, 2.5, 3.8)
            AfricanPercVoice.DJEMBE_SLAP -> doubleArrayOf(1.0, 1.1, 1.25, 1.45)
            AfricanPercVoice.DJEMBE_MUTE -> doubleArrayOf(1.0, 1.8, 2.8, 3.9)
            AfricanPercVoice.MBIRA_TINE, AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(1.0, 1.25, 1.65, 2.2)
            else -> doubleArrayOf(1.0, 1.45, 2.05, 2.8)
        }
        val modeWeights = when (p.voiceType) {
            AfricanPercVoice.KEBERO_SKIN -> if (p.fundamentalHz >= 250f) doubleArrayOf(0.6, 0.78, 0.55, 0.35) else doubleArrayOf(0.95, 0.58, 0.35, 0.2)
            AfricanPercVoice.KRAR_STRING -> DoubleArray(6) { m -> abs(sin(PI * 0.23 * (m + 1))) / (m + 1) }
            AfricanPercVoice.MASINKO_STRING -> doubleArrayOf(0.8, 0.52, 0.4, 0.3, 0.24, 0.18)
            AfricanPercVoice.KEBERO_RIM -> doubleArrayOf(0.9, 0.65, 0.4, 0.22)
            AfricanPercVoice.DJEMBE_SLAP -> doubleArrayOf(0.45, 0.72, 0.65, 0.48)
            AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(0.85, 0.68, 0.42, 0.24)
            AfricanPercVoice.BALAFON_BAR -> doubleArrayOf(0.92, 0.38, 0.16, 0.06)
            else -> doubleArrayOf(0.95, 0.52, 0.30, 0.16)
        }
        val modeCount = ratios.size
        val phases = DoubleArray(modeCount)
        val modeEnvs = DoubleArray(modeCount) { 1.0 }
        val modeSteps = DoubleArray(modeCount) { m -> exp(-1.0 / (renderRate * (decayTau / modeDamp[m]))) }

        val bendTau = (p.pitchBendMs / 1000.0) * 0.45
        val bendStep = exp(-1.0 / (renderRate * bendTau.coerceAtLeast(0.002)))
        var bendEnv = 1.0
        val slapNoiseStep = exp(-1.0 / (renderRate * 0.009))
        var slapNoiseEnv = 1.0
        val rattleStep = exp(-1.0 / (renderRate * (decayTau * 0.52)))
        var rattleEnv = 1.0
        val flamOffset = if (p.rattleDensity > 0.6f && p.voiceType == AfricanPercVoice.DJEMBE_SLAP) ((0.016 + 0.018 * p.rattleDensity) * renderRate).roundToInt() else -1
        val flamRampSamples = (0.0015 * renderRate).roundToInt().coerceAtLeast(8)
        var flamModeScale = 0.0
        val flamStep = exp(-1.0 / (renderRate * (decayTau * 0.65)))
        var flamSlapEnv = 0.0
        val shekereDoubleOffset = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE && p.rattleDensity > 0.7f) (0.045 * renderRate).roundToInt() else -1
        val doubleRattleStep = exp(-1.0 / (renderRate * (decayTau * 0.45)))
        var doubleRattleEnv = 0.0

        val out = ShortArray(totalSamples)
        val bowed = p.voiceType == AfricanPercVoice.MASINKO_STRING
        val atkSamples = (renderRate * if (bowed) 0.022 else 0.0014).roundToInt().coerceAtLeast(16)
        val releaseSamples = (totalSamples * 0.14).coerceIn(SR * 0.025, SR * 0.140)
        var slapLow = 0.0
        val slapHpAlpha = 1.0 - exp(-2.0 * PI * 2800.0 / renderRate)
        var beadGrain = 0.0
        val beadGrainDecay = exp(-1.0 / (renderRate * 0.0005))

        for (n in 0 until renderLen) {
            if ((n and 1023) == 0) {
                if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded render")
                checkCancelled()
            }
            val atk = if (n < atkSamples) 0.5 * (1.0 - cos(PI * n / atkSamples)) else 1.0
            if (flamOffset >= 0 && n in flamOffset until (flamOffset + flamRampSamples)) {
                val ramp = 1.0 / flamRampSamples
                flamModeScale = (flamModeScale + 0.72 * ramp).coerceAtMost(0.75)
                flamSlapEnv = (flamSlapEnv + 0.75 * ramp).coerceAtMost(0.80)
                bendEnv = (bendEnv + 0.45 * ramp).coerceAtMost(1.0)
            }
            if (shekereDoubleOffset >= 0 && n in shekereDoubleOffset until (shekereDoubleOffset + flamRampSamples)) {
                doubleRattleEnv = (doubleRattleEnv + 0.68 / flamRampSamples).coerceAtMost(0.72)
            }
            val pitchMult = if (p.pitchBendUp) {
                2.0.pow((p.pitchBendSemi * (1.0 - bendEnv)) / 12.0)
            } else {
                2.0.pow((p.pitchBendSemi * bendEnv) / 12.0)
            }
            bendEnv *= bendStep

            val vibrato = if (bowed) 1.0 + 0.0015 * SynthAudioCommon.fastSinNorm(n * (4.7 / renderRate)) else 1.0
            var modalSum = 0.0
            if (p.voiceType != AfricanPercVoice.SHEKERE_RATTLE) {
                for (m in 0 until modeCount) {
                    val freq = p.fundamentalHz * ratios[m] * pitchMult * vibrato
                    phases[m] += freq / renderRate
                    if (phases[m] >= 1.0) phases[m] -= floor(phases[m])
                    val nyq = ((22000.0 - freq) / 2000.0).coerceIn(0.0, 1.0)
                    if (nyq > 0.0) {
                        modalSum += SynthAudioCommon.fastSinNorm(phases[m]) * modeWeights[m] * (modeEnvs[m] + flamModeScale * 0.5) * nyq
                    }
                    modeEnvs[m] *= modeSteps[m]
                }
            }
            flamModeScale *= flamStep

            // Coupled Helmholtz cavity (djembe goblet / balafon calabash / shekere gourd knock)
            val gourdKnock = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE && n < (0.018 * renderRate).roundToInt()) {
                sin(2.0 * PI * p.cavityHz * n / renderRate) * exp(-n / (renderRate * 0.006)) * p.cavityMix * 0.60
            } else 0.0
            val cavity = cavitySvf.processBandPass(modalSum) * p.cavityMix * 1.35 + gourdKnock

            val effRattleEnv = rattleEnv + doubleRattleEnv
            val white = rng.nextSigned()
            slapLow += slapHpAlpha * (white - slapLow)
            val hpWhite = white - slapLow
            val beadNoise = if ((p.voiceType == AfricanPercVoice.SHEKERE_RATTLE || p.rattleDensity > 0.05f) && effRattleEnv > 1e-5) {
                if (rng.nextUnitDouble() < (0.18 + p.rattleDensity * 0.45) / oversample) {
                    beadGrain = white
                }
                val b = beadBp.processBandPass((beadGrain * 0.55 + hpWhite * 0.45) * effRattleEnv) *
                    (if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE) 1.35 else p.rattleDensity * 0.28)
                beadGrain *= beadGrainDecay
                b
            } else 0.0
            rattleEnv *= rattleStep
            doubleRattleEnv *= doubleRattleStep

            val effSlapEnv = slapNoiseEnv + flamSlapEnv
            val slapSnap = if ((p.voiceType == AfricanPercVoice.DJEMBE_SLAP || p.voiceType == AfricanPercVoice.KEBERO_RIM || (p.voiceType == AfricanPercVoice.KEBERO_SKIN && p.fundamentalHz >= 250f)) && effSlapEnv > 1e-5) {
                hpWhite * effSlapEnv * 0.52
            } else 0.0
            slapNoiseEnv *= slapNoiseStep
            flamSlapEnv *= slapNoiseStep

            // Organic mirliton / bottle-cap membrane buzz (harmonic nonlinearity + subtle gated sizzle)
            val buzz = if (p.buzzAmount > 0.02f) {
                val envRect = (abs(modalSum) - 0.035).coerceAtLeast(0.0)
                if (envRect > 1e-4) {
                    val mirlitonHarm = tanh(modalSum * 3.6) - modalSum * 0.82
                    val sizzleSrc = envRect * (0.72 + 0.14 * hpWhite)
                    (mirlitonHarm * 0.28 + buzzBp.processBandPass(sizzleSrc) * 0.65) * p.buzzAmount
                } else 0.0
            } else 0.0

            val bowFriction = if (bowed) bowFrictionBp.processBandPass(hpWhite * modeEnvs[0]) * 0.045 else 0.0
            val rimBody = if (p.voiceType == AfricanPercVoice.KEBERO_RIM) modalSum * 0.9 else modalSum
            val combined = (rimBody + cavity + buzz + bowFriction) * atk + (beadNoise + slapSnap) * atk
            val filtered = mainSvf.process(combined * 0.62)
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
