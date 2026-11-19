package com.dedanche.sp404companion.core.audio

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
    ETHIO_GROOVE("Ethio-Jazz Groove", "Ethio", "Warm kebero skin & rim, talking-drum bends, balafon & mbira"),
    CONGOLESE_SOUKOUS("Congolese Soukous", "Soukous", "Bright talking drums, lokole slit-log & high iron bells"),
    NYABINGHI_ROOTS("Nyabinghi Roots", "Nyabinghi", "Deep fundeh/repeater drums, calabash thuds & gourd rattle"),
    GNAGA_MOROCCAN("Moroccan Gnawa & Krakeb", "Gnawa", "Deep tbel pulse, iron qraqeb clatters & trance buzz"),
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
    KEBERO_SKIN("KEB"),
    DJEMBE_BASS("DBS"),
    DJEMBE_FLAM("DFL")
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
 * Pure Kotlin [AFR] African Percussion Ensemble Orchestrator.
 *
 * Routes every African percussion voice exclusively to the best-suited specialized engine:
 * - [MembraneDrumSynth]: Dunun, Gorong, Tbel, and Kebero skin drums
 * - [ModalDrumSynth]: Tama talking drum bends, Kebero rim, Gankogui bells, Balafon bars, Mbira tines & Lokole log drums
 * - [HandPercSynth]: Djembe / Ashiko / Sabar open, slap, flam & mute strokes plus Shekere / Hosho gourd shakers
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
            AfricanPercGenre.GNAGA_MOROCCAN -> "Tbel Lo"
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
            isEthio -> "Ethio Balafon"
            isAmapiano -> "Marimba Log"
            isGnawa -> "Gnawa Balafon"
            isShona -> "Dezze Low"
            else -> "Balafon Buzz"
        }
        val melodicLabel15 = when {
            isNyabinghi -> "Kalimba Thmb"
            isEthio -> "Ethio Mbira"
            isShona -> "Nhare Mbira"
            isSabar -> "Sabar Mbira"
            else -> "Mbira Tine"
        }

        val specs = listOf(
            // Pads 0..3: Low / Bass & Dunun / Log Foundation
            Triple(bassLabel0, ChokeGroups.BASS, AfricanPercPatch(
                voiceType = when {
                    isEthio -> AfricanPercVoice.KEBERO_SKIN
                    isAmapiano || isSoukous -> AfricanPercVoice.LOG_DRUM
                    else -> AfricanPercVoice.DUNUN_BASS
                },
                fundamentalHz = vary(bassHz, if (isAmapiano) 0.004f else if (isSoukous) 0.012f else 0.025f),
                decayMs = vary(if (isAmapiano) 510f else if (isSoukous) 285f else if (isNyabinghi || isGnawa) 490f else 420f, 0.14f),
                pitchBendSemi = vary(if (isAmapiano) 13.5f else if (isSabar) 12.5f else if (isSoukous) 7.5f else 11f, 0.14f),
                pitchBendMs = vary(if (isAmapiano) 62f else if (isSoukous) 34f else 48f, 0.15f),
                cavityHz = vary((bassHz * 1.12f).coerceIn(48f, 120f), 0.08f),
                cavityMix = vary(if (isAmapiano) 0.48f else if (isSoukous) 0.52f else 0.62f, 0.12f),
                buzzAmount = if (isGnawa) vary(0.28f, 0.2f) else 0.12f,
                cutoffHz = vary(if (isAmapiano) 2100f else if (isSoukous) 3400f else 2800f, 0.15f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel1, 0, AfricanPercPatch(
                voiceType = when {
                    isEthio -> AfricanPercVoice.KEBERO_SKIN
                    isAmapiano || isSoukous || (isShona && random.nextBoolean()) -> AfricanPercVoice.LOG_DRUM
                    else -> AfricanPercVoice.DUNUN_BASS
                },
                fundamentalHz = vary(percussionScaleHz(octMidi, subMidi, scale, 72f, 240f), if (isAmapiano) 0.006f else 0.025f),
                decayMs = vary(if (isAmapiano) 290f else if (isSoukous) 190f else 210f, 0.15f),
                pitchBendSemi = vary(if (isAmapiano) 9f else if (isSoukous) 5.5f else 6.5f, 0.16f),
                pitchBendMs = vary(28f, 0.16f),
                cavityHz = vary(if (isAmapiano || isSoukous) 134f else 185f, 0.10f),
                cavityMix = vary(if (isSoukous) 0.48f else 0.38f, 0.14f),
                buzzAmount = if (isGnawa) vary(0.35f, 0.2f) else 0.10f,
                cutoffHz = vary(if (isAmapiano) 3200f else if (isSoukous) 4400f else 4600f, 0.14f),
                drive = vary(driveBase * 0.85f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bassLabel2, 0, AfricanPercPatch(
                voiceType = if (isEthio || isGnawa) AfricanPercVoice.KEBERO_RIM else if (isAmapiano) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DUNUN_BASS,
                fundamentalHz = if (isEthio || isGnawa) {
                    percussionScaleHz(upperOctMidi + 12, subMidi, scale, 540f, 920f)
                } else {
                    vary(percussionScaleHz(fifthMidi, subMidi, scale, 75f, 175f), if (isAmapiano) 0.006f else 0.025f)
                },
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
            Triple(if (isAmapiano) "Log Drum 4th" else if (isNyabinghi) "Calabash Bass" else if (isSabar) "Tulli Bass" else "Djembe Bass", if (isAmapiano) ChokeGroups.BASS else ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isAmapiano) AfricanPercVoice.LOG_DRUM else AfricanPercVoice.DJEMBE_BASS,
                fundamentalHz = vary(percussionScaleHz(scale.quantizeSemitoneOffset(subMidi, 5), subMidi, scale, 56f, 128f), if (isAmapiano) 0.006f else 0.025f),
                decayMs = vary(if (isAmapiano) 340f else 310f, 0.14f),
                pitchBendSemi = vary(if (isAmapiano) 10.5f else 9f, 0.15f),
                pitchBendMs = vary(36f, 0.15f),
                cavityHz = vary(82f, 0.10f),
                cavityMix = vary(if (isAmapiano) 0.46f else 0.68f, 0.10f),
                cutoffHz = vary(if (isAmapiano) 2600f else 3200f, 0.14f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 4..7: Hand Drum / Djembe / Conga Articulations (Choke Group)
            Triple(midLabel4, ChokeGroups.HATS, AfricanPercPatch(
                voiceType = if (isEthio) AfricanPercVoice.KEBERO_SKIN else AfricanPercVoice.DJEMBE_OPEN,
                fundamentalHz = vary(percussionScaleHz(thirdMidi, subMidi, scale, 165f, 310f), 0.04f),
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
                fundamentalHz = vary(percussionScaleHz(upperFifthMidi, subMidi, scale, 250f, 460f), 0.04f),
                decayMs = vary(if (isAmapiano) 115f else if (isSabar) 125f else 155f, 0.15f),
                pitchBendSemi = vary(if (isSabar) 9.5f else 7f, 0.16f),
                pitchBendMs = vary(18f, 0.15f),
                cavityHz = vary(128f, 0.10f),
                cavityMix = vary(0.25f, 0.15f),
                buzzAmount = if (isSabar) vary(0.36f, 0.15f) else 0.18f,
                cutoffHz = vary(if (isSabar) 10800f else 8800f, 0.12f),
                resonanceQ = vary(1.8f, 0.15f),
                drive = vary(driveBase + 0.08f, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isSabar) "Sabar Flam" else "Djembe Flam", ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_FLAM,
                fundamentalHz = vary(percussionScaleHz(upperFifthMidi - 2, subMidi, scale, 230f, 430f), 0.04f),
                decayMs = vary(185f, 0.14f),
                pitchBendSemi = vary(6.5f, 0.16f),
                pitchBendMs = vary(22f, 0.15f),
                cavityHz = vary(120f, 0.10f),
                cavityMix = vary(0.30f, 0.14f),
                buzzAmount = if (isSabar) vary(0.34f, 0.15f) else 0.18f,
                rattleDensity = vary(0.72f, 0.15f),
                cutoffHz = vary(if (isSabar) 9600f else 8200f, 0.12f),
                drive = vary(driveBase, 0.12f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(if (isSabar) "Nder Mute" else "Djembe Mute", ChokeGroups.HATS, AfricanPercPatch(
                voiceType = AfricanPercVoice.DJEMBE_MUTE,
                fundamentalHz = vary(percussionScaleHz(octMidi + 5, subMidi, scale, 140f, 245f), 0.04f),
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
                fundamentalHz = vary(percussionScaleHz(thirdMidi - 2, subMidi, scale, 135f, 245f), 0.04f),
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
                fundamentalHz = vary(percussionScaleHz(thirdMidi, subMidi, scale, 145f, 260f), 0.04f),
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
                decayMs = vary(if (isGnawa) 235f else 310f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 14f,
                buzzAmount = vary(if (isGnawa) 0.48f else 0.12f, 0.18f),
                cutoffHz = vary(9600f, 0.10f),
                resonanceQ = vary(if (isGnawa) 2.3f else 2.0f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            Triple(bellHiLabel, 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.GANKOGUI_BELL,
                fundamentalHz = bellHiHz,
                decayMs = vary(if (isGnawa) 118f else 260f, 0.14f),
                pitchBendSemi = 0.4f,
                pitchBendMs = 12f,
                buzzAmount = vary(if (isGnawa) 0.56f else 0.14f, 0.18f),
                cutoffHz = vary(11200f, 0.10f),
                resonanceQ = vary(if (isGnawa) 2.4f else 2.1f, 0.15f),
                drive = vary(0.18f, 0.15f),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )),
            // Pads 12..15: Shakers, Balafon & Mbira
            Triple(if (isNyabinghi) "Gourd Rattle" else if (isShona) "Hosho Shake" else "Shekere Down", 0, AfricanPercPatch(
                voiceType = AfricanPercVoice.SHEKERE_RATTLE,
                fundamentalHz = percussionScaleHz(upperFifthMidi, subMidi, scale, 240f, 420f),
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
                fundamentalHz = percussionScaleHz(thirdMidi, subMidi, scale, 140f, 250f),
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
                voiceType = AfricanPercVoice.MBIRA_TINE,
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

        val render: (Int, Triple<String, Int, AfricanPercPatch>) -> KitPad = { idx, (label, muteGroup, rawPatch) ->
            checkCancelled()
            val patch = rawPatch.validated()
            val pcm = if (idx in activePadIndices) renderPad(patch, checkCancelled = checkCancelled) else ShortArray(0)
            KitPad(padIndex = idx, name = label, pcm = pcm, muteGroup = muteGroup, africanPercPatch = patch)
        }
        return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(specs, render) else specs.mapIndexed(render)
    }

    fun renderPad(patch: AfricanPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val p = patch.validated()
        val checked: () -> Unit = {
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded AFR render")
            checkCancelled()
            if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Superseded AFR render")
        }
        checked()
        val config = AfricanRenderConfig(
            p.fundamentalHz, p.pitchBendSemi, p.pitchBendMs, p.pitchBendUp,
            p.cutoffHz, p.resonanceQ, p.cavityHz, p.cavityMix,
            outputGain = when (p.voiceType) {
                AfricanPercVoice.MBIRA_TINE -> 32.0
                AfricanPercVoice.LOG_DRUM, AfricanPercVoice.TAMA_TALKING -> 6.0
                AfricanPercVoice.GANKOGUI_BELL, AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.KEBERO_RIM -> 8.0
                else -> 1.0
            },
            modeCount = 12,
            decayMs = p.decayMs,
            djembeStroke = when (p.voiceType) {
                AfricanPercVoice.DJEMBE_BASS -> DjembeStroke.BASS
                AfricanPercVoice.DJEMBE_OPEN -> DjembeStroke.TONE
                AfricanPercVoice.DJEMBE_SLAP -> DjembeStroke.SLAP
                AfricanPercVoice.DJEMBE_MUTE -> DjembeStroke.MUTE
                AfricanPercVoice.DJEMBE_FLAM -> DjembeStroke.FLAM
                else -> null
            }
        )

        return when (p.voiceType) {
            AfricanPercVoice.DUNUN_BASS -> MembraneDrumSynth.renderAfrican(
                MembraneDrumPatch(
                    role = MembranePadRole.DEEP_TOM,
                    fundamentalHz = p.fundamentalHz,
                    strikeRadius = 0.24f,
                    tensionBloom = 0f,
                    decayMs = p.decayMs.coerceIn(45f, 1800f),
                    shellResonance = p.cavityMix.coerceIn(0f, 1f),
                    wireBuzz = (p.buzzAmount * 0.25f).coerceIn(0f, 1f),
                    malletHardness = 0.45f,
                    cutoffHz = p.cutoffHz.coerceIn(350f, 16000f),
                    resonanceQ = p.resonanceQ.coerceIn(0.5f, 6.0f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.KEBERO_SKIN -> {
                // Smoothly interpolate strike radius and hardness across bass-to-slap register (no jump at 250 Hz)
                val highReg = ((p.fundamentalHz - 140f) / 180f).coerceIn(0f, 1f)
                MembraneDrumSynth.renderAfrican(
                    MembraneDrumPatch(
                        role = MembranePadRole.MID_FRAME,
                        fundamentalHz = p.fundamentalHz,
                        strikeRadius = 0.28f + 0.44f * highReg,
                        tensionBloom = 0f,
                        decayMs = p.decayMs.coerceIn(45f, 1800f),
                        shellResonance = p.cavityMix.coerceIn(0f, 1f),
                        wireBuzz = (p.buzzAmount * 0.22f).coerceIn(0f, 1f),
                        malletHardness = 0.46f + 0.30f * highReg,
                        cutoffHz = p.cutoffHz.coerceIn(350f, 16000f),
                        resonanceQ = p.resonanceQ.coerceIn(0.5f, 6.0f),
                        drive = p.drive,
                        driveCharacter = p.driveCharacter,
                        vintageMode = p.vintageMode,
                        level = p.level,
                        seed = p.seed
                    ),
                    velocity = velocity,
                    checkCancelled = checked,
                    config = config
                )
            }

            AfricanPercVoice.LOG_DRUM -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.TOM,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.TUBE_HOLLOW,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 28f,
                    damping = 0.42f,
                    malletHardness = 0.56f,
                    pitchBendSemi = p.pitchBendSemi,
                    pitchBendMs = p.pitchBendMs,
                    pitchBendUp = p.pitchBendUp,
                    wireMix = (p.buzzAmount * 0.15f).coerceIn(0f, 1f),
                    shellRoomMix = (p.cavityMix * 0.40f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.26f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.TAMA_TALKING -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.TOM,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 32f,
                    damping = 0.36f,
                    malletHardness = 0.52f,
                    pitchBendSemi = p.pitchBendSemi,
                    pitchBendMs = p.pitchBendMs,
                    pitchBendUp = p.pitchBendUp,
                    wireMix = p.buzzAmount * 0.25f,
                    shellRoomMix = (p.cavityMix * 0.38f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.34f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.KEBERO_RIM -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.RIMSHOT,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.BAR_MARIMBA,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 40f,
                    damping = 0.54f,
                    malletHardness = 0.88f,
                    pitchBendSemi = 0f,
                    wireMix = (p.buzzAmount * 0.25f + p.rattleDensity * 0.05f).coerceIn(0f, 1f),
                    shellRoomMix = 0.04f,
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.22f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.GANKOGUI_BELL -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.COWBELL,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.BELL_BRONZE,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 48f,
                    damping = 0.35f,
                    malletHardness = 0.86f,
                    stiffness = 0.025f,
                    wireMix = (p.buzzAmount * 0.22f).coerceIn(0f, 1f),
                    wireDecayMs = (p.decayMs * 0.28f).coerceIn(18f, 95f),
                    wireHpHz = 3600f,
                    shellRoomMix = (p.cavityMix * 0.20f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.30f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.BALAFON_BAR -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.PERC,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.BAR_MARIMBA,
                    exciter = ModalExciter.MALLET_IMPULSE,
                    resonanceQ = 44f,
                    damping = 0.46f,
                    malletHardness = 0.62f,
                    wireMix = (p.buzzAmount * 0.35f).coerceIn(0f, 1f),
                    wireDecayMs = (p.decayMs * 0.45f).coerceIn(30f, 180f),
                    wireHpHz = 1200f,
                    shellRoomMix = (p.cavityMix * 0.42f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.28f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.MBIRA_TINE -> ModalDrumSynth.renderAfrican(
                ModalDrumPatch(
                    voice = DrumVoice.PERC,
                    fundamentalHz = p.fundamentalHz,
                    decayMs = p.decayMs,
                    geometry = ModalGeometry.PLATE_METAL,
                    exciter = ModalExciter.PLUCK_WAVEGUIDE,
                    resonanceQ = 58f,
                    damping = 0.28f,
                    malletHardness = 0.70f,
                    waveguideMix = 0.30f,
                    waveguideFeedback = 0.96f,
                    waveguideDamp = 0.32f,
                    wireMix = (p.buzzAmount * 0.30f).coerceIn(0f, 1f),
                    wireDecayMs = (p.decayMs * 0.35f).coerceIn(25f, 140f),
                    wireHpHz = 1800f,
                    shellRoomMix = (p.cavityMix * 0.35f).coerceIn(0f, 0.5f),
                    toneHz = p.cutoffHz,
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    level = p.level,
                    vintageMode = p.vintageMode,
                    seed = p.seed,
                    strikePosition = 0.25f
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_OPEN, AfricanPercVoice.DJEMBE_BASS -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.OPEN,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.28f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_SLAP, AfricanPercVoice.DJEMBE_FLAM -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.SLAP,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.84f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.DJEMBE_MUTE -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.CONGA,
                    articulation = HandPercArticulation.MUFFLED,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix * 0.5f,
                    squeezeSemi = p.pitchBendSemi.coerceIn(-14f, 18f),
                    slapSnap = 0.22f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )

            AfricanPercVoice.SHEKERE_RATTLE -> HandPercSynth.renderAfrican(
                HandPercPatch(
                    body = HandPercBody.SHAKER_GUIRO,
                    articulation = HandPercArticulation.OPEN,
                    carrierHz = p.fundamentalHz,
                    decayMs = p.decayMs.coerceIn(35f, 1400f),
                    cavityHz = p.cavityHz.coerceIn(45f, 950f),
                    cavityMix = p.cavityMix,
                    squeezeSemi = 0f,
                    slapSnap = 0.35f * (0.55f + p.buzzAmount * 0.45f),
                    beadDensity = p.rattleDensity.coerceIn(0.05f, 1f),
                    toneHz = p.cutoffHz.coerceIn(650f, 18500f),
                    resonanceQ = p.resonanceQ.coerceIn(0.6f, 5.5f),
                    drive = p.drive,
                    driveCharacter = p.driveCharacter,
                    vintageMode = p.vintageMode,
                    level = p.level,
                    seed = p.seed
                ),
                velocity = velocity,
                checkCancelled = checked,
                config = config
            )
        }
    }
}
