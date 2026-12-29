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
    GHANA_KPATSA_EWE("Ghana Ewe & Kpanlogo", "Kpanlogo", "Tight Ewe atsimevu/kagan drums, interlocking gankogui bells & axatse rattles"),
    NIGERIA_FUJI_BATA("Nigeria Fuji & Bata", "Fuji Bata", "Hyper-expressive talking-drum bends, sharp bata slap & sekere groove"),
    SOUTH_AFRICA_GQOM("South Africa Gqom & Kwaito", "Gqom", "Dark sub-heavy broken log-drums, hypnotic tom thuds & gritty warehouse snaps"),
    DESERT_TUAREG_TINDE("Tuareg Tinde & Sahara", "Tuareg", "Deep mortar tinde thumps, dry desert claps, hypnotic calabash & sand shakers"),
    ANY("Random / Any", "Any", "Randomly pick an African percussion style"),
    SHATTA("Shatta Martinique", "Shatta", "Deep kicks and dry percussion"),
    BELE("Bèlè Martinique", "Bèlè", "Tanbou and tibwa"),
    GWO_KA("Gwo Ka Guadeloupe", "Gwo Ka", "Boula, makè and chacha");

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
    val seed: Int = 1,
    val referenceCalibrated: Boolean = false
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

internal data class AfricanGenreProfile(
    val decay: Float = 1f,
    val bend: Float = 1f,
    val cavity: Float = 0f,
    val buzz: Float = 0f,
    val rattle: Float = 0f,
    val cutoff: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val character: DriveCharacter? = null
)

internal fun AfricanPercGenre.profile(): AfricanGenreProfile = when (this) {
    AfricanPercGenre.ANY -> AfricanGenreProfile()
    AfricanPercGenre.WEST_AFRICAN_MANDE -> AfricanGenreProfile(1.08f, 1.05f, .05f, .04f, .04f, .98f, 1.04f)
    AfricanPercGenre.AFROBEAT_LAGOS -> AfricanGenreProfile(.92f, .92f, -.02f, -.02f, .06f, 1.10f, 1.02f, .02f)
    AfricanPercGenre.AMAPIANO_LOG -> AfricanGenreProfile(1.06f, 1.22f, -.04f, -.02f, -.04f, .72f, .92f, .10f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.ETHIO_GROOVE -> AfricanGenreProfile(1.14f, 1.08f, .08f, .04f, -.02f, .86f, 1.12f, .02f, DriveCharacter.TAPE_WARMTH)
    AfricanPercGenre.CONGOLESE_SOUKOUS -> AfricanGenreProfile(.84f, 1.18f, .02f, .00f, .04f, 1.08f, 1.06f, .04f)
    AfricanPercGenre.NYABINGHI_ROOTS -> AfricanGenreProfile(1.20f, .90f, .10f, .04f, .04f, .76f, 1.04f, .03f, DriveCharacter.TAPE_WARMTH)
    AfricanPercGenre.GNAGA_MOROCCAN -> AfricanGenreProfile(.94f, .82f, .08f, .18f, .12f, 1.00f, 1.18f, .07f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.AFRO_HOUSE_TRIBAL -> AfricanGenreProfile(.80f, 1.04f, -.04f, -.02f, .02f, 1.04f, 1.10f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.SHONA_MBIRA_ZIM -> AfricanGenreProfile(1.10f, .94f, .04f, .16f, .10f, .92f, 1.16f, .02f)
    AfricanPercGenre.SENEGAL_SABAR -> AfricanGenreProfile(.76f, 1.30f, -.02f, .10f, -.04f, 1.18f, 1.22f, .08f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.GHANA_KPATSA_EWE -> AfricanGenreProfile(.88f, 1.02f, -.02f, .06f, .06f, 1.12f, 1.10f, .04f)
    AfricanPercGenre.NIGERIA_FUJI_BATA -> AfricanGenreProfile(.96f, 1.38f, .02f, .08f, .00f, 1.08f, 1.16f, .09f, DriveCharacter.WAVEFOLD)
    AfricanPercGenre.SOUTH_AFRICA_GQOM -> AfricanGenreProfile(1.16f, 1.20f, -.04f, -.02f, -.06f, .66f, .94f, .14f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.DESERT_TUAREG_TINDE -> AfricanGenreProfile(.86f, .86f, .12f, .10f, .14f, .82f, 1.08f, .04f)
    AfricanPercGenre.SHATTA -> AfricanGenreProfile(.72f, 1.26f, -.06f, .02f, .04f, 1.14f, 1.12f, .12f, DriveCharacter.TUBE_ASYMMETRIC)
    AfricanPercGenre.BELE -> AfricanGenreProfile(.88f, 1.12f, .04f, .04f, .10f, 1.06f, 1.12f, .03f)
    AfricanPercGenre.GWO_KA -> AfricanGenreProfile(.96f, 1.18f, .07f, .08f, .12f, 1.10f, 1.16f, .04f)
}

internal fun AfricanPercPatch.withGenreProfile(genre: AfricanPercGenre): AfricanPercPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        pitchBendSemi = pitchBendSemi * p.bend,
        cavityMix = cavityMix + p.cavity,
        buzzAmount = buzzAmount + p.buzz,
        rattleDensity = rattleDensity + p.rattle,
        cutoffHz = cutoffHz * p.cutoff,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
}

/**
 * Pure Kotlin [AFR] African Percussion Ensemble Orchestrator.
 *
 * Routes every African percussion voice exclusively to the best-suited specialized engine:
 * - [MembraneDrumSynth]: Dunun, Gorong, Tbel, and Kebero skin drums
 * - [ModalDrumSynth]: Tama talking drum bends, Kebero rim, Gankogui bells, Balafon bars, Mbira tines & Lokole log drums
 * - [HandPercSynth]: Djembe / Ashiko / Sabar open, slap, flam & mute strokes plus Shekere / Hosho gourd shakers
 */
