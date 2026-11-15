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
    ETHIO_GROOVE("Ethio-Jazz Groove", "Ethio", "Warm kebero skin, talking-drum bends & buzzing krar/mbira"),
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
    MBIRA_TINE("MBR")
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
        level = (if (level.isFinite()) level else 0.88f).coerceIn(0.05f, 1f)
    )
}

/**
 * Pure Kotlin [AFR] African Percussion & Poly-Rhythmic Ensemble Synthesizer.
 *
 * Models coupled skin + Helmholtz goblet/gourd cavities (Dunun, Djembe),
 * tension-cord talking-drum glides (Tama), forged iron double-bells (Gankogui),
 * calabash bead shakers (Shekere), and mirliton-buzzed Balafon/Mbira resonators.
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

        val vintage = when (g) {
            AfricanPercGenre.NYABINGHI_ROOTS,
            AfricanPercGenre.ETHIO_GROOVE,
            AfricanPercGenre.GNAGA_MOROCCAN -> VintageMode.VINTAGE_12BIT
            AfricanPercGenre.SHONA_MBIRA_ZIM -> if (random.nextFloat() < 0.55f) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
            else -> if (random.nextFloat() < 0.22f) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        }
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
            isEthio -> "Masinko Tine"
            isShona -> "Nhare Mbira"
            isSabar -> "Xalam Pluck"
            else -> "Mbira Pluck"
        }

        val specs = listOf(
            // Pads 0..3: Low / Bass & Dunun / Log Foundation
            Triple(bassLabel0, ChokeGroups.BASS, AfricanPercPatch(
                voiceType = if (isAmapiano) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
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
                voiceType = if (isAmapiano || (isShona && random.nextBoolean())) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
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
                voiceType = if (isAmapiano && random.nextBoolean()) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = vary(Sub808Synth.midiToHz(fifthMidi).toFloat().coerceIn(85f, 175f), 0.06f),
                decayMs = vary(280f, 0.15f),
                pitchBendSemi = vary(8f, 0.16f),
                pitchBendMs = vary(34f, 0.15f),
                cavityHz = vary(132f, 0.12f),
                cavityMix = vary(0.48f, 0.12f),
                cutoffHz = vary(3600f, 0.14f),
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
                voiceType = AfricanPercVoice.DJEMBE_OPEN,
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
                voiceType = AfricanPercVoice.DJEMBE_SLAP,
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
                fundamentalHz = vary(Sub808Synth.midiToHz(upperOctMidi + 7).toFloat().coerceIn(400f, 820f), 0.05f),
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
                fundamentalHz = vary(Sub808Synth.midiToHz(melodicMidiB + 7).toFloat().coerceIn(620f, 1240f), 0.05f),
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
                voiceType = if (isShona) AfricanPercVoice.MBIRA_TINE else AfricanPercVoice.BALAFON_BAR,
                fundamentalHz = Sub808Synth.midiToHz(melodicMidiA).toFloat().coerceIn(310f, 820f),
                decayMs = vary(if (isShona) 420f else 340f, 0.14f),
                buzzAmount = vary(if (g == AfricanPercGenre.WEST_AFRICAN_MANDE || isEthio || isShona || isGnawa) 0.52f else 0.26f, 0.18f),
                cavityHz = Sub808Synth.midiToHz(melodicMidiA).toFloat().coerceIn(280f, 800f),
                cavityMix = vary(0.52f, 0.12f),
                cutoffHz = vary(7600f, 0.12f),
                resonanceQ = vary(1.6f, 0.15f),
                drive = 0.20f,
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(melodicLabel15, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.MBIRA_TINE,
                fundamentalHz = Sub808Synth.midiToHz(melodicMidiB).toFloat().coerceIn(380f, 980f),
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
            val pcm = if (idx in activePadIndices) renderPad(patch) else ShortArray(0)
            KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = muteGroup, africanPercPatch = patch)
        }
    }

    fun renderPad(patch: AfricanPercPatch, velocity: Int = 127): ShortArray {
        val p = patch.validated()
        val velNorm = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val decayTau = (p.decayMs / 1000.0) * 0.38
        val totalSec = (decayTau * 3.4 + 0.06).coerceIn(0.09, 2.2)
        val totalSamples = (totalSec * SR).roundToInt().coerceAtLeast(1024)
        val rng = FastAudioRng(p.seed.toLong() * 51782911L + 7L)

        val dynCutoff = (p.cutoffHz * (0.55 + 0.45 * velNorm)).coerceIn(350.0, 16000.0)
        val mainSvf = ResonantSvf(dynCutoff, p.resonanceQ.toDouble(), SR)
        val cavitySvf = ResonantSvf(p.cavityHz.toDouble(), if (p.voiceType == AfricanPercVoice.BALAFON_BAR) 8.5 else 3.2, SR)
        val beadBp = ResonantSvf(4200.0, 1.8, SR)
        val buzzBp = ResonantSvf(1350.0, 2.4, SR)
        val saturator = FixedDriveSaturator(p.drive.toDouble(), p.driveCharacter)
        val dcCoeff = exp(-2.0 * PI * 4.0 / SR)
        var dcIn = 0.0
        var dcOut = 0.0

        val ratios = when (p.voiceType) {
            AfricanPercVoice.LOG_DRUM -> doubleArrayOf(1.0, 1.98, 2.97, 4.02)
            AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(1.0, 1.49, 2.38, 3.62)
            AfricanPercVoice.BALAFON_BAR -> doubleArrayOf(1.0, 2.756, 5.404, 8.93)
            AfricanPercVoice.MBIRA_TINE -> doubleArrayOf(1.0, 2.98, 6.24, 9.85)
            else -> doubleArrayOf(1.0, 1.593, 2.135, 2.917)
        }
        val modeDamp = when (p.voiceType) {
            AfricanPercVoice.DJEMBE_SLAP -> doubleArrayOf(1.0, 1.1, 1.25, 1.45)
            AfricanPercVoice.DJEMBE_MUTE -> doubleArrayOf(1.0, 1.8, 2.8, 3.9)
            AfricanPercVoice.MBIRA_TINE, AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(1.0, 1.25, 1.65, 2.2)
            else -> doubleArrayOf(1.0, 1.45, 2.05, 2.8)
        }
        val modeWeights = when (p.voiceType) {
            AfricanPercVoice.DJEMBE_SLAP -> doubleArrayOf(0.45, 0.72, 0.65, 0.48)
            AfricanPercVoice.GANKOGUI_BELL -> doubleArrayOf(0.85, 0.68, 0.42, 0.24)
            AfricanPercVoice.BALAFON_BAR -> doubleArrayOf(0.92, 0.38, 0.16, 0.06)
            else -> doubleArrayOf(0.95, 0.52, 0.30, 0.16)
        }
        val phases = DoubleArray(4)
        val modeEnvs = DoubleArray(4) { 1.0 }
        val modeSteps = DoubleArray(4) { m -> exp(-1.0 / (SR * (decayTau / modeDamp[m]))) }

        val bendTau = (p.pitchBendMs / 1000.0) * 0.45
        val bendStep = exp(-1.0 / (SR * bendTau.coerceAtLeast(0.002)))
        var bendEnv = 1.0
        val slapNoiseStep = exp(-1.0 / (SR * 0.011))
        var slapNoiseEnv = 1.0
        val rattleStep = exp(-1.0 / (SR * (decayTau * 0.58)))
        var rattleEnv = 1.0
        val flamOffset = if (p.rattleDensity > 0.6f && p.voiceType == AfricanPercVoice.DJEMBE_SLAP) (0.024 * SR).roundToInt() else -1
        val shekereDoubleOffset = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE && p.rattleDensity > 0.7f) (0.045 * SR).roundToInt() else -1
        val targetRms = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE) -18.0f else -14.5f

        val out = ShortArray(totalSamples)
        val atkSamples = (SR * 0.0012).roundToInt().coerceAtLeast(8)

        for (n in 0 until totalSamples) {
            val atk = if (n < atkSamples) n.toDouble() / atkSamples else 1.0
            if (n == flamOffset) {
                for (m in 0 until 4) modeEnvs[m] = (modeEnvs[m] + 0.78).coerceAtMost(1.15)
                slapNoiseEnv = (slapNoiseEnv + 0.85).coerceAtMost(1.1)
                bendEnv = 1.0
            }
            if (n == shekereDoubleOffset) {
                rattleEnv = (rattleEnv + 0.72).coerceAtMost(1.0)
            }
            val pitchMult = if (p.pitchBendUp) {
                2.0.pow((p.pitchBendSemi * (1.0 - bendEnv)) / 12.0)
            } else {
                2.0.pow((p.pitchBendSemi * bendEnv) / 12.0)
            }
            bendEnv *= bendStep

            var modalSum = 0.0
            if (p.voiceType != AfricanPercVoice.SHEKERE_RATTLE) {
                for (m in 0 until 4) {
                    val freq = p.fundamentalHz * ratios[m] * pitchMult
                    phases[m] += freq / SR
                    if (phases[m] >= 1.0) phases[m] -= floor(phases[m])
                    val nyq = ((22000.0 - freq) / 2000.0).coerceIn(0.0, 1.0)
                    if (nyq > 0.0) {
                        modalSum += SynthAudioCommon.fastSinNorm(phases[m]) * modeWeights[m] * modeEnvs[m] * nyq
                    }
                    modeEnvs[m] *= modeSteps[m]
                }
            }

            // Coupled Helmholtz cavity (djembe goblet / balafon calabash / shekere gourd)
            val gourdKnock = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE && n < (0.018 * SR).roundToInt()) {
                sin(2.0 * PI * p.cavityHz * n / SR) * exp(-n / (SR * 0.006)) * p.cavityMix * 0.65
            } else 0.0
            val cavity = cavitySvf.processBandPass(modalSum + if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE) rng.nextSigned() * rattleEnv * 0.6 else 0.0) * p.cavityMix * 1.35 + gourdKnock

            val beadNoise = if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE || p.rattleDensity > 0.05f) {
                val grain = if (rng.nextUnitDouble() < (0.28 + p.rattleDensity * 0.64)) rng.nextSigned() else 0.0
                beadBp.processBandPass(grain) * rattleEnv * (if (p.voiceType == AfricanPercVoice.SHEKERE_RATTLE) 1.55 else p.rattleDensity * 0.35)
            } else 0.0
            rattleEnv *= rattleStep

            val slapSnap = if (p.voiceType == AfricanPercVoice.DJEMBE_SLAP) {
                rng.nextSigned() * slapNoiseEnv * 0.60
            } else 0.0
            slapNoiseEnv *= slapNoiseStep

            // Asymmetric threshold mirliton / bottle-cap sizzle buzz
            val buzz = if (p.buzzAmount > 0.02f) {
                val envRect = (abs(modalSum) - 0.035).coerceAtLeast(0.0)
                val sizzleSrc = envRect * (0.65 + 0.55 * rng.nextSigned())
                buzzBp.processBandPass(sizzleSrc) * p.buzzAmount * 2.4
            } else 0.0

            val combined = (modalSum + cavity + buzz) * atk + (beadNoise + slapSnap) * atk
            val filtered = mainSvf.process(combined * 0.72) * 1.25
            val driven = saturator.process(filtered)
            val dc = driven - dcIn + dcCoeff * dcOut
            dcIn = driven
            dcOut = dc
            val quant = SynthAudioCommon.quantizeVintage(dc, p.vintageMode)
            val limited = SynthAudioCommon.softLimit(quant) * p.level
            val fadeOut = if (n > totalSamples - 160) (totalSamples - 1 - n) / 160.0 else 1.0
            out[n] = (limited * fadeOut * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }

        val microFade = minOf(32, out.size / 4)
        for (f in 0 until microFade) {
            val w = 0.5 * (1.0 - cos(PI * f / microFade))
            out[f] = (out[f] * w).roundToInt().toShort()
            out[out.lastIndex - f] = (out[out.lastIndex - f] * w).roundToInt().toShort()
        }
        return AudioDecoder.matchHeadroom(SynthAudioCommon.trimRenderedTail(out), targetRmsDbfs = targetRms)
    }
}
