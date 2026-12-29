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



enum class HandPercGenre(val shortLabel: String) {
    ANY("ANY"),
    AFRO_PERUVIAN("AFRO-PERU"),
    BAILE_FUNK_RIO("BAILE FUNK"),
    BOMBA_PLENA_PR("BOMBA/PLENA"),
    BOSSA_NOVA("BOSSA"),
    CUMBIA_COLOMBIA("CUMBIA"),
    FLAMENCO_CAJON("FLAMENCO"),
    LATIN_JAZZ_70S("LATIN JAZZ"),
    MARACATU_NORDESTE("MARACATU"),
    MERENGUE_BACHATA("MERENGUE"),
    REGGAETON_PERREO("REGGAETON"),
    SALSA_CUBANA("SALSA"),
    SAMBA_BATUCADA("BATUCADA"),
    SON_JAROCHO_MEX("SON JAROCHO"),
    TIMBA_TIMBALES("TIMBA"),
    BELE("BÈLÈ"),
    GWO_KA("GWO KA"),
    SHATTA("SHATTA");
    val label: String get() = shortLabel
}

enum class HandPercBody(val shortLabel: String) {
    CONGA("CONGA"),
    BONGO("BONGO"),
    TIMBALE("TIMBALE"),
    SURDO_TAMBORA("SURDO"),
    CUICA("CUICA"),
    CAJON("CAJON"),
    CLAVE_WOOD("CLAVE"),
    CAMPANA_AGOGO("CAMPANA"),
    SHAKER_GUIRO("SHAKER"),
    PANDEIRO_FRAME("PANDEIRO")
}

enum class HandPercArticulation(val shortLabel: String) {
    OPEN("OPEN"),
    SLAP("SLAP"),
    MUFFLED("MUFFLED"),
    HEEL_TOE("HEEL-TOE"),
    SQUEEZE_BEND("SQUEEZE"),
    SCRAPE("SCRAPE")
}

data class HandPercPatch(
    val body: HandPercBody = HandPercBody.CONGA,
    val articulation: HandPercArticulation = HandPercArticulation.OPEN,
    val carrierHz: Float = 185f,
    val decayMs: Float = 260f,
    val cavityHz: Float = 115f,
    val cavityMix: Float = 0.42f,
    val squeezeSemi: Float = 3.5f,
    val slapSnap: Float = 0.45f,
    val beadDensity: Float = 0.55f,
    val toneHz: Float = 6800f,
    val resonanceQ: Float = 1.4f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 4041,
    val caribbeanHeel: Boolean = false,
    val caribbeanChacha: Boolean = false,
    val latReferenceVoice: LatReferenceVoice? = null
) {
    fun validated(): HandPercPatch = copy(
        carrierHz = carrierHz.bounded(185f, 45f, 3200f),
        decayMs = decayMs.bounded(260f, 35f, 1400f),
        cavityHz = cavityHz.bounded(115f, 45f, 950f),
        cavityMix = cavityMix.bounded(0.42f, 0f, 1f),
        squeezeSemi = squeezeSemi.bounded(3.5f, -14f, 18f),
        slapSnap = slapSnap.bounded(0.45f, 0f, 1f),
        beadDensity = beadDensity.bounded(0.55f, 0.05f, 1f),
        toneHz = toneHz.bounded(6800f, 650f, 18500f),
        resonanceQ = resonanceQ.bounded(1.4f, 0.6f, 5.5f),
        drive = drive.bounded(0.22f, 0f, 1f),
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 4041 else seed,
        latReferenceVoice = latReferenceVoice?.takeIf { it.body == body }
    )
}

internal data class HandPercGenreProfile(
    val decay: Float = 1f,
    val cavity: Float = 0f,
    val squeeze: Float = 1f,
    val snap: Float = 0f,
    val beads: Float = 0f,
    val tone: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val character: DriveCharacter? = null
)

internal fun HandPercGenre.profile(): HandPercGenreProfile = when (this) {
    HandPercGenre.ANY -> HandPercGenreProfile()
    HandPercGenre.AFRO_PERUVIAN -> HandPercGenreProfile(.96f, .10f, .90f, .02f, -.02f, .88f, 1.02f, .00f)
    HandPercGenre.BAILE_FUNK_RIO -> HandPercGenreProfile(.72f, -.04f, 1.15f, .12f, .04f, 1.18f, 1.12f, .12f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.BOMBA_PLENA_PR -> HandPercGenreProfile(1.10f, .08f, 1.12f, .08f, .02f, 1.06f, 1.14f, .04f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.BOSSA_NOVA -> HandPercGenreProfile(.88f, -.04f, .82f, -.08f, -.05f, .80f, .86f, -.02f, DriveCharacter.TAPE_WARMTH)
    HandPercGenre.CUMBIA_COLOMBIA -> HandPercGenreProfile(1.08f, .00f, 1.00f, .02f, .10f, 1.04f, 1.02f, .01f)
    HandPercGenre.FLAMENCO_CAJON -> HandPercGenreProfile(.78f, .06f, .86f, .16f, -.08f, 1.12f, 1.18f, .04f)
    HandPercGenre.LATIN_JAZZ_70S -> HandPercGenreProfile(1.12f, .02f, .88f, -.06f, -.03f, .76f, .88f, -.01f, DriveCharacter.TAPE_WARMTH)
    HandPercGenre.MARACATU_NORDESTE -> HandPercGenreProfile(1.22f, .08f, 1.08f, .05f, .06f, .86f, 1.08f, .02f)
    HandPercGenre.MERENGUE_BACHATA -> HandPercGenreProfile(.82f, -.02f, .92f, .12f, .12f, 1.18f, 1.16f, .04f)
    HandPercGenre.REGGAETON_PERREO -> HandPercGenreProfile(.76f, -.02f, 1.18f, .10f, -.02f, 1.12f, 1.10f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.SALSA_CUBANA -> HandPercGenreProfile(.98f, .03f, 1.05f, .06f, .02f, 1.06f, 1.14f, .02f)
    HandPercGenre.SAMBA_BATUCADA -> HandPercGenreProfile(1.16f, .04f, 1.16f, .10f, .06f, 1.04f, 1.08f, .04f)
    HandPercGenre.SON_JAROCHO_MEX -> HandPercGenreProfile(.90f, .12f, .94f, .04f, .12f, .98f, 1.04f, .00f)
    HandPercGenre.TIMBA_TIMBALES -> HandPercGenreProfile(.84f, -.04f, 1.08f, .14f, -.05f, 1.16f, 1.22f, .08f, DriveCharacter.WAVEFOLD)
    HandPercGenre.BELE -> HandPercGenreProfile(.86f, .05f, 1.06f, .04f, .08f, 1.04f, 1.12f, .02f)
    HandPercGenre.GWO_KA -> HandPercGenreProfile(.94f, .08f, 1.12f, .06f, .10f, 1.10f, 1.16f, .03f)
    HandPercGenre.SHATTA -> HandPercGenreProfile(.72f, -.06f, 1.24f, .12f, .02f, 1.16f, 1.10f, .10f, DriveCharacter.TUBE_ASYMMETRIC)
}

internal fun HandPercPatch.withGenreProfile(genre: HandPercGenre): HandPercPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        cavityMix = cavityMix + p.cavity,
        squeezeSemi = squeezeSemi * p.squeeze,
        slapSnap = slapSnap + p.snap,
        beadDensity = beadDensity + p.beads,
        toneHz = toneHz * p.tone,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
}

/**
 * [LAT] Latin American Percussion Ensemble Engine.
 * Combines synthesis models inspired by Latin American percussion:
 * - Coupled circular membrane modes & Helmholtz wood cavities (Conga, Bongo, Surdo/Tambora, Cajon)
 * - Friction-stick nonlinear formant synthesis (Brazilian Cuica)
 * - 2-Op FM & inharmonic metallic bell synthesis (Campana, Bongo Bell, Agogo, Gongue)
 * - High-Q rosewood bar resonators (Claves, Cajita, Jamblock)
 * - Stochastic multi-bead & comb-teeth exciters (Guiro, Guira, Ganza, Cabasa, Maracas)
 */
