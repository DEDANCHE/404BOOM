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

enum class Sfx2Genre(val shortLabel: String, val label: String) {
    ANY("ANY", "Any Battle / SFX"),
    CLASSIC_FX("CLASSIC", "SP-404 Battle FX"),
    ARCADE_RETRO("ARCADE", "8-Bit / Coin-Op"),
    DUB_STREET("STREET", "Dub Siren & Street"),
    SOUND_SYSTEM("HEAVY", "Heavy Sound System"),
    LOFI_VINYL("WARM", "Vinyl / Turntable FX"),
    CINEMATIC_FX("WIDE", "Sci-Fi & Cinematic"),
    HORROR_DARK("DEEP", "Horror & Dark Foley"),
    CARTOON_ARCADE("HIGH", "Cartoon & Vocal FX")
}

/**
 * Synthesis voices for the `[SFX]` 100% Dry Battle, Sound-System, Coin-Op, Turntable & Foley Engine.
 * Retains all legacy enum names first for 100% backwards-compatible Vault/Session JSON deserialization.
 */
enum class Sfx2Voice(val defaultLabel: String) {
    // Legacy enum entries (preserved for saved kits)
    LAZER_PEW("LAZER PEW"),
    LAZER_PLASMA("PLASMA ZAP"),
    POLICE_WAIL("POLICE WAIL"),
    POLICE_HILO("EURO HI-LO"),
    AMBULANCE_EU("SAMU SIREN"),
    AMBULANCE_YELP("FAST YELP"),
    FIRETRUCK_Q2B("Q2B ROTOR"),
    FIRETRUCK_HORN("TRUCK HORN"),
    ALARM_KLAXON("KLAXON"),
    ALARM_BEEP("PIEZO BEEP"),
    ANIMAL_COW("MOO HORN"),
    ANIMAL_GOAT("GOAT BLEAT"),
    ANIMAL_WOLF("WOLF HOWL"),
    ANIMAL_DOG("GUARD BARK"),
    ANIMAL_CAT("CAT MEOW"),
    ANIMAL_ELEPHANT("TRUMPET"),

    // New SP-404 Battle, Dub Sound-System, Turntable, Coin-Op & Cinematic voices
    AIRHORN_DANCEHALL("AIR HORN"),
    DUB_SIREN_NJD("DUB SIREN"),
    DUB_LICKSHOT("LICKSHOT"),
    VINYL_BRAKE("TAPE STOP"),
    VINYL_BACKSPIN("WHEEL UP"),
    DJ_SCRATCH("DJ SCRATCH"),
    COIN_1UP("COIN CHIME"),
    ARCADE_ARPEGGIO("1UP ARP"),
    EXPLOSION_LFSR("8BIT BOOM"),
    UFO_SAUCER("UFO WARBLE"),
    JUMP_BOING("JUMP BOING"),
    SUB_DROP_BOOM("SUB DROP"),
    RISER_WHOOSH("RISER UP"),
    BRAAAM_HORN("BRAAAM"),
    SONAR_PING("SONAR PING"),
    WATERPHONE_EERIE("WATERPHONE"),
    SLIDE_WHISTLE("SLIDE WHSL"),
    CARTOON_SPRING("BOING SPRG"),
    HOOVER_RAVE("RAVE HOOVR"),
    TAPE_CLUNK_REWIND("TAPE REWND")
}

data class Sfx2Patch(
    val voice: Sfx2Voice = Sfx2Voice.AIRHORN_DANCEHALL,
    val baseHz: Float = 320f,
    val modRateHz: Float = 3.2f,
    val modDepth: Float = 0.65f,
    val durationMs: Float = 820f,
    val formantShift: Float = 1.0f,
    val brightness: Float = 0.62f,
    val resonanceQ: Float = 2.4f,
    val spaceMix: Float = 0f,
    val drive: Float = 0f,
    val driveCharacter: DriveCharacter = DriveCharacter.CLEAN,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 4042
) {
    fun validated(): Sfx2Patch = copy(
        baseHz = baseHz.bounded(320f, 45f, 5200f),
        modRateHz = modRateHz.bounded(3.2f, 0.30f, 48f),
        modDepth = modDepth.bounded(0.65f, 0f, 1.5f),
        durationMs = durationMs.bounded(820f, 140f, 2400f),
        formantShift = formantShift.bounded(1.0f, 0.65f, 1.55f),
        brightness = brightness.bounded(0.62f, 0.1f, 1f),
        resonanceQ = resonanceQ.bounded(2.4f, 0.7f, 10f),
        spaceMix = 0f,
        drive = drive.bounded(0f, 0f, 0.65f),
        driveCharacter = driveCharacter,
        vintageMode = vintageMode,
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 4042 else seed
    )
}

/**
 * `[SFX]` SP-404MKII Dry Battle, Sound-System, Arcade Coin-Op, Turntable & Cinematic FX Synthesizer.
 *
 * Completely rewritten from zero around genre-curated 16-pad banks and physical/hardware synthesis:
 * - Dancehall triple air-horns, NJD 555-timer dub sirens & rapid lickshots
 * - Turntable angular-momentum backspins ("WHEEL UP!"), motor-torque vinyl brakes & crossfader scratches
 * - Authentic 15-bit LFSR arcade explosions, B5->E6 coin chimes, 60Hz frame-locked 1-Up arpeggios & saucers
 * - Sub-bass drops, Alpha-Juno rave hoovers, Zimmer braaams, sonar pings & inharmonic bowed waterphones
 * - Band-limited PolyBLEP Rosenberg glottal + 3-formant vocal tract models for cartoon/horror FX
 */
object Sfx2Synth {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI

    private val CLASSIC_BANK = arrayOf(
        Sfx2Voice.AIRHORN_DANCEHALL, Sfx2Voice.DUB_SIREN_NJD, Sfx2Voice.DUB_LICKSHOT, Sfx2Voice.VINYL_BACKSPIN,
        Sfx2Voice.VINYL_BRAKE, Sfx2Voice.DJ_SCRATCH, Sfx2Voice.LAZER_PEW, Sfx2Voice.LAZER_PLASMA,
        Sfx2Voice.POLICE_WAIL, Sfx2Voice.AMBULANCE_YELP, Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.RISER_WHOOSH,
        Sfx2Voice.COIN_1UP, Sfx2Voice.ARCADE_ARPEGGIO, Sfx2Voice.ALARM_KLAXON, Sfx2Voice.SONAR_PING
    )

    private val ARCADE_BANK = arrayOf(
        Sfx2Voice.COIN_1UP, Sfx2Voice.ARCADE_ARPEGGIO, Sfx2Voice.LAZER_PEW, Sfx2Voice.LAZER_PLASMA,
        Sfx2Voice.JUMP_BOING, Sfx2Voice.EXPLOSION_LFSR, Sfx2Voice.UFO_SAUCER, Sfx2Voice.DUB_LICKSHOT,
        Sfx2Voice.RISER_WHOOSH, Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.ALARM_BEEP, Sfx2Voice.ALARM_KLAXON,
        Sfx2Voice.SLIDE_WHISTLE, Sfx2Voice.CARTOON_SPRING, Sfx2Voice.VINYL_BRAKE, Sfx2Voice.SONAR_PING
    )

    private val STREET_DUB_BANK = arrayOf(
        Sfx2Voice.AIRHORN_DANCEHALL, Sfx2Voice.DUB_SIREN_NJD, Sfx2Voice.DUB_LICKSHOT, Sfx2Voice.VINYL_BACKSPIN,
        Sfx2Voice.POLICE_WAIL, Sfx2Voice.AMBULANCE_YELP, Sfx2Voice.POLICE_HILO, Sfx2Voice.AMBULANCE_EU,
        Sfx2Voice.FIRETRUCK_Q2B, Sfx2Voice.FIRETRUCK_HORN, Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.LAZER_PEW,
        Sfx2Voice.LAZER_PLASMA, Sfx2Voice.ALARM_KLAXON, Sfx2Voice.DJ_SCRATCH, Sfx2Voice.VINYL_BRAKE
    )

    private val SOUND_SYSTEM_BANK = arrayOf(
        Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.AIRHORN_DANCEHALL, Sfx2Voice.HOOVER_RAVE, Sfx2Voice.BRAAAM_HORN,
        Sfx2Voice.DUB_SIREN_NJD, Sfx2Voice.DUB_LICKSHOT, Sfx2Voice.VINYL_BACKSPIN, Sfx2Voice.VINYL_BRAKE,
        Sfx2Voice.RISER_WHOOSH, Sfx2Voice.LAZER_PLASMA, Sfx2Voice.POLICE_WAIL, Sfx2Voice.FIRETRUCK_HORN,
        Sfx2Voice.EXPLOSION_LFSR, Sfx2Voice.DJ_SCRATCH, Sfx2Voice.ALARM_KLAXON, Sfx2Voice.LAZER_PEW
    )

    private val VINYL_TAPE_BANK = arrayOf(
        Sfx2Voice.VINYL_BRAKE, Sfx2Voice.VINYL_BACKSPIN, Sfx2Voice.DJ_SCRATCH, Sfx2Voice.TAPE_CLUNK_REWIND,
        Sfx2Voice.AIRHORN_DANCEHALL, Sfx2Voice.DUB_SIREN_NJD, Sfx2Voice.DUB_LICKSHOT, Sfx2Voice.SUB_DROP_BOOM,
        Sfx2Voice.COIN_1UP, Sfx2Voice.SONAR_PING, Sfx2Voice.LAZER_PEW, Sfx2Voice.POLICE_WAIL,
        Sfx2Voice.FIRETRUCK_HORN, Sfx2Voice.RISER_WHOOSH, Sfx2Voice.CARTOON_SPRING, Sfx2Voice.ALARM_BEEP
    )

    private val CINEMATIC_BANK = arrayOf(
        Sfx2Voice.BRAAAM_HORN, Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.RISER_WHOOSH, Sfx2Voice.SONAR_PING,
        Sfx2Voice.WATERPHONE_EERIE, Sfx2Voice.LAZER_PLASMA, Sfx2Voice.UFO_SAUCER, Sfx2Voice.EXPLOSION_LFSR,
        Sfx2Voice.FIRETRUCK_Q2B, Sfx2Voice.FIRETRUCK_HORN, Sfx2Voice.ALARM_KLAXON, Sfx2Voice.ALARM_BEEP,
        Sfx2Voice.VINYL_BRAKE, Sfx2Voice.LAZER_PEW, Sfx2Voice.POLICE_WAIL, Sfx2Voice.TAPE_CLUNK_REWIND
    )

    private val HORROR_BANK = arrayOf(
        Sfx2Voice.WATERPHONE_EERIE, Sfx2Voice.BRAAAM_HORN, Sfx2Voice.SUB_DROP_BOOM, Sfx2Voice.ANIMAL_WOLF,
        Sfx2Voice.RISER_WHOOSH, Sfx2Voice.SONAR_PING, Sfx2Voice.UFO_SAUCER, Sfx2Voice.FIRETRUCK_Q2B,
        Sfx2Voice.ALARM_KLAXON, Sfx2Voice.ANIMAL_DOG, Sfx2Voice.ANIMAL_CAT, Sfx2Voice.TAPE_CLUNK_REWIND,
        Sfx2Voice.VINYL_BRAKE, Sfx2Voice.EXPLOSION_LFSR, Sfx2Voice.LAZER_PLASMA, Sfx2Voice.ALARM_BEEP
    )

    private val CARTOON_BANK = arrayOf(
        Sfx2Voice.SLIDE_WHISTLE, Sfx2Voice.CARTOON_SPRING, Sfx2Voice.JUMP_BOING, Sfx2Voice.COIN_1UP,
        Sfx2Voice.ARCADE_ARPEGGIO, Sfx2Voice.AIRHORN_DANCEHALL, Sfx2Voice.LAZER_PEW, Sfx2Voice.UFO_SAUCER,
        Sfx2Voice.VINYL_BACKSPIN, Sfx2Voice.DJ_SCRATCH, Sfx2Voice.ANIMAL_COW, Sfx2Voice.ANIMAL_GOAT,
        Sfx2Voice.ANIMAL_DOG, Sfx2Voice.ANIMAL_CAT, Sfx2Voice.ANIMAL_ELEPHANT, Sfx2Voice.ANIMAL_WOLF
    )

    fun resolveGenre(genre: Sfx2Genre, random: Random = Random.Default): Sfx2Genre {
        if (genre != Sfx2Genre.ANY) return genre
        val concrete = Sfx2Genre.entries.filter { it != Sfx2Genre.ANY }
        return concrete[random.nextInt(concrete.size)]
    }

    fun bankLayoutForGenre(genre: Sfx2Genre): Array<Sfx2Voice> = when (genre) {
        Sfx2Genre.CLASSIC_FX, Sfx2Genre.ANY -> CLASSIC_BANK
        Sfx2Genre.ARCADE_RETRO -> ARCADE_BANK
        Sfx2Genre.DUB_STREET -> STREET_DUB_BANK
        Sfx2Genre.SOUND_SYSTEM -> SOUND_SYSTEM_BANK
        Sfx2Genre.LOFI_VINYL -> VINYL_TAPE_BANK
        Sfx2Genre.CINEMATIC_FX -> CINEMATIC_BANK
        Sfx2Genre.HORROR_DARK -> HORROR_BANK
        Sfx2Genre.CARTOON_ARCADE -> CARTOON_BANK
    }

    fun render(patch: Sfx2Patch, velocity: Int = 115, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = fxCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) return FloatRenderCapture.silence(SAMPLE_RATE / 10)
        return Sfx2RenderSession(p, velocity, checked).execute()
    }

    fun randomPatch(
        voice: Sfx2Voice,
        genre: Sfx2Genre = Sfx2Genre.ANY,
        random: Random = Random.Default
    ): Sfx2Patch {
        val g = resolveGenre(genre, random)
        val seed = random.nextInt(1, Int.MAX_VALUE)
        val durScale = when (g) {
            Sfx2Genre.CINEMATIC_FX -> 1.32f
            Sfx2Genre.DUB_STREET -> 1.22f
            Sfx2Genre.HORROR_DARK -> 1.16f
            Sfx2Genre.SOUND_SYSTEM -> 1.06f
            Sfx2Genre.ARCADE_RETRO -> 0.88f
            Sfx2Genre.CLASSIC_FX -> 0.90f
            Sfx2Genre.CARTOON_ARCADE -> 0.92f
            else -> 1.0f
        }
        val pitchScale = when (g) {
            Sfx2Genre.HORROR_DARK -> 0.82f
            Sfx2Genre.CARTOON_ARCADE -> 1.15f
            Sfx2Genre.CINEMATIC_FX -> 0.94f
            Sfx2Genre.SOUND_SYSTEM -> 0.86f
            Sfx2Genre.DUB_STREET -> 0.88f
            else -> 1.0f
        }
        val formantGenreScale = when (g) {
            Sfx2Genre.HORROR_DARK -> 0.86f
            Sfx2Genre.CARTOON_ARCADE -> 1.14f
            Sfx2Genre.LOFI_VINYL -> 0.90f
            else -> 1.0f
        }
        val brightScale = when (g) {
            Sfx2Genre.LOFI_VINYL -> 0.72f
            Sfx2Genre.HORROR_DARK -> 0.80f
            Sfx2Genre.DUB_STREET -> 0.85f
            Sfx2Genre.ARCADE_RETRO, Sfx2Genre.CARTOON_ARCADE -> 1.10f
            else -> 1.0f
        }
        val modScale = when (g) {
            Sfx2Genre.ARCADE_RETRO, Sfx2Genre.CARTOON_ARCADE -> 1.14f
            Sfx2Genre.CLASSIC_FX -> 1.10f
            Sfx2Genre.SOUND_SYSTEM -> 1.05f
            Sfx2Genre.HORROR_DARK -> 0.86f
            Sfx2Genre.DUB_STREET -> 0.72f
            Sfx2Genre.CINEMATIC_FX -> 0.68f
            else -> 1.0f
        }
        fun r(min: Float, max: Float): Float = min + random.nextFloat() * (max - min)

        val base = when (voice) {
            Sfx2Voice.AIRHORN_DANCEHALL -> Sfx2Patch(voice, r(395f, 455f), r(7.5f, 10.5f), r(0.75f, 1.10f), r(920f, 1280f) * durScale, r(0.95f, 1.12f), r(0.78f, 0.95f), r(2.4f, 3.8f), seed = seed)
            Sfx2Voice.DUB_SIREN_NJD -> Sfx2Patch(voice, r(420f, 680f), r(3.2f, 9.5f), r(0.75f, 1.20f), r(880f, 1320f) * durScale, r(0.92f, 1.10f), r(0.68f, 0.88f), r(2.2f, 4.2f), seed = seed)
            Sfx2Voice.DUB_LICKSHOT -> Sfx2Patch(voice, r(310f, 460f), r(8.5f, 13.5f), r(0.80f, 1.20f), r(480f, 720f) * durScale, r(0.95f, 1.15f), r(0.74f, 0.94f), r(3.0f, 5.0f), seed = seed)
            Sfx2Voice.VINYL_BRAKE -> Sfx2Patch(voice, r(220f, 330f), r(4.0f, 8.0f), r(0.70f, 1.05f), r(540f, 860f) * durScale, r(0.90f, 1.08f), r(0.58f, 0.78f), r(1.8f, 3.0f), seed = seed)
            Sfx2Voice.VINYL_BACKSPIN -> Sfx2Patch(voice, r(190f, 280f), r(11.0f, 18.0f), r(0.80f, 1.20f), r(620f, 960f) * durScale, r(0.94f, 1.12f), r(0.70f, 0.90f), r(2.0f, 3.4f), seed = seed)
            Sfx2Voice.DJ_SCRATCH -> Sfx2Patch(voice, r(260f, 390f), r(7.0f, 12.5f), r(0.75f, 1.15f), r(440f, 680f) * durScale, r(0.92f, 1.12f), r(0.68f, 0.88f), r(2.4f, 4.0f), seed = seed)
            Sfx2Voice.COIN_1UP -> Sfx2Patch(voice, r(960f, 1040f), r(10.0f, 14.0f), r(0.50f, 0.85f), r(460f, 640f) * durScale, r(0.98f, 1.06f), r(0.82f, 0.98f), r(1.6f, 2.6f), seed = seed)
            Sfx2Voice.ARCADE_ARPEGGIO -> Sfx2Patch(voice, r(440f, 587f), r(14.0f, 22.0f), r(0.70f, 1.05f), r(480f, 700f) * durScale, r(0.96f, 1.10f), r(0.80f, 0.96f), r(1.8f, 3.0f), seed = seed)
            Sfx2Voice.EXPLOSION_LFSR -> Sfx2Patch(voice, r(68f, 105f), r(6.0f, 12.0f), r(0.75f, 1.15f), r(680f, 1080f) * durScale, r(0.88f, 1.08f), r(0.62f, 0.86f), r(1.8f, 3.2f), seed = seed)
            Sfx2Voice.UFO_SAUCER -> Sfx2Patch(voice, r(480f, 720f), r(9.0f, 15.5f), r(0.75f, 1.15f), r(760f, 1120f) * durScale, r(0.92f, 1.15f), r(0.74f, 0.94f), r(3.4f, 5.6f), seed = seed)
            Sfx2Voice.JUMP_BOING -> Sfx2Patch(voice, r(165f, 245f), r(8.0f, 14.0f), r(0.80f, 1.20f), r(340f, 520f) * durScale, r(0.94f, 1.12f), r(0.76f, 0.94f), r(2.4f, 4.0f), seed = seed)
            Sfx2Voice.SUB_DROP_BOOM -> Sfx2Patch(voice, r(88f, 128f), r(2.0f, 5.0f), r(0.80f, 1.15f), r(920f, 1450f) * durScale, r(0.88f, 1.04f), r(0.46f, 0.68f), r(1.6f, 2.8f), seed = seed)
            Sfx2Voice.RISER_WHOOSH -> Sfx2Patch(voice, r(180f, 290f), r(6.0f, 12.0f), r(0.80f, 1.20f), r(960f, 1480f) * durScale, r(0.92f, 1.16f), r(0.74f, 0.95f), r(3.2f, 5.4f), seed = seed)
            Sfx2Voice.BRAAAM_HORN -> Sfx2Patch(voice, r(58f, 82f), r(1.8f, 3.8f), r(0.70f, 1.05f), r(1150f, 1680f) * durScale, r(0.86f, 1.06f), r(0.66f, 0.86f), r(2.4f, 4.0f), seed = seed)
            Sfx2Voice.SONAR_PING -> Sfx2Patch(voice, r(1180f, 1620f), r(2.5f, 5.0f), r(0.40f, 0.75f), r(780f, 1180f) * durScale, r(0.96f, 1.08f), r(0.72f, 0.90f), r(3.8f, 6.2f), seed = seed)
            Sfx2Voice.WATERPHONE_EERIE -> Sfx2Patch(voice, r(290f, 430f), r(2.2f, 4.6f), r(0.75f, 1.15f), r(1250f, 1820f) * durScale, r(0.90f, 1.14f), r(0.70f, 0.92f), r(4.2f, 6.8f), seed = seed)
            Sfx2Voice.SLIDE_WHISTLE -> Sfx2Patch(voice, r(520f, 740f), r(4.0f, 7.5f), r(0.80f, 1.20f), r(580f, 880f) * durScale, r(0.96f, 1.12f), r(0.74f, 0.92f), r(2.8f, 4.4f), seed = seed)
            Sfx2Voice.CARTOON_SPRING -> Sfx2Patch(voice, r(135f, 195f), r(13.0f, 21.0f), r(0.85f, 1.25f), r(560f, 840f) * durScale, r(0.92f, 1.14f), r(0.74f, 0.94f), r(4.0f, 6.4f), seed = seed)
            Sfx2Voice.HOOVER_RAVE -> Sfx2Patch(voice, r(110f, 165f), r(5.5f, 9.0f), r(0.80f, 1.20f), r(760f, 1140f) * durScale, r(0.92f, 1.12f), r(0.78f, 0.96f), r(2.6f, 4.4f), seed = seed)
            Sfx2Voice.TAPE_CLUNK_REWIND -> Sfx2Patch(voice, r(310f, 460f), r(14.0f, 24.0f), r(0.75f, 1.15f), r(580f, 880f) * durScale, r(0.92f, 1.10f), r(0.66f, 0.86f), r(2.2f, 3.8f), seed = seed)
            Sfx2Voice.LAZER_PEW -> Sfx2Patch(voice, r(240f, 360f), r(6.0f, 14.0f), r(0.55f, 1.05f), r(260f, 410f) * durScale, r(0.90f, 1.20f), r(0.72f, 0.96f), r(3.2f, 5.8f), seed = seed)
            Sfx2Voice.LAZER_PLASMA -> Sfx2Patch(voice, r(190f, 310f), r(18.0f, 34.0f), r(0.75f, 1.25f), r(320f, 520f) * durScale, r(0.85f, 1.25f), r(0.75f, 0.98f), r(3.0f, 5.4f), seed = seed)
            Sfx2Voice.POLICE_WAIL -> Sfx2Patch(voice, r(620f, 740f), r(0.95f, 1.45f), r(0.85f, 1.15f), r(1100f, 1500f) * durScale, r(0.92f, 1.12f), r(0.65f, 0.88f), r(2.0f, 3.4f), seed = seed)
            Sfx2Voice.POLICE_HILO -> Sfx2Patch(voice, r(560f, 690f), r(1.8f, 2.4f), r(0.70f, 0.95f), r(1020f, 1400f) * durScale, r(0.92f, 1.12f), r(0.68f, 0.90f), r(2.2f, 3.6f), seed = seed)
            Sfx2Voice.AMBULANCE_EU -> Sfx2Patch(voice, r(425f, 465f), r(1.45f, 1.95f), r(0.80f, 1.05f), r(1080f, 1460f) * durScale, r(0.92f, 1.10f), r(0.62f, 0.84f), r(2.4f, 3.8f), seed = seed)
            Sfx2Voice.AMBULANCE_YELP -> Sfx2Patch(voice, r(680f, 790f), r(3.4f, 4.8f), r(0.85f, 1.15f), r(960f, 1340f) * durScale, r(0.94f, 1.14f), r(0.70f, 0.92f), r(2.2f, 3.6f), seed = seed)
            Sfx2Voice.FIRETRUCK_Q2B -> Sfx2Patch(voice, r(230f, 310f), r(0.75f, 1.15f), r(0.90f, 1.25f), r(1200f, 1680f) * durScale, r(0.88f, 1.10f), r(0.66f, 0.88f), r(2.0f, 3.5f), seed = seed)
            Sfx2Voice.FIRETRUCK_HORN -> Sfx2Patch(voice, r(215f, 275f), r(2.0f, 4.5f), r(0.30f, 0.60f), r(820f, 1200f) * durScale, r(0.90f, 1.12f), r(0.72f, 0.94f), r(2.0f, 3.2f), seed = seed)
            Sfx2Voice.ALARM_KLAXON -> Sfx2Patch(voice, r(360f, 450f), r(2.1f, 2.9f), r(0.65f, 1.00f), r(900f, 1250f) * durScale, r(0.90f, 1.15f), r(0.76f, 0.96f), r(2.8f, 4.6f), seed = seed)
            Sfx2Voice.ALARM_BEEP -> Sfx2Patch(voice, r(2550f, 3100f), r(5.2f, 7.6f), r(0.45f, 0.85f), r(760f, 1080f) * durScale, r(0.95f, 1.12f), r(0.80f, 0.98f), r(2.4f, 4.2f), seed = seed)
            Sfx2Voice.ANIMAL_COW -> Sfx2Patch(voice, r(105f, 134f), r(3.8f, 5.4f), r(0.55f, 0.85f), r(920f, 1280f) * durScale, r(0.92f, 1.08f), r(0.52f, 0.72f), r(4.2f, 6.2f), seed = seed)
            Sfx2Voice.ANIMAL_GOAT -> Sfx2Patch(voice, r(235f, 295f), r(14.0f, 18.5f), r(0.75f, 1.10f), r(680f, 960f) * durScale, r(0.92f, 1.12f), r(0.64f, 0.84f), r(4.5f, 6.6f), seed = seed)
            Sfx2Voice.ANIMAL_WOLF -> Sfx2Patch(voice, r(275f, 345f), r(4.5f, 6.2f), r(0.70f, 1.00f), r(1350f, 1780f) * durScale, r(0.90f, 1.10f), r(0.54f, 0.76f), r(4.6f, 6.6f), seed = seed)
            Sfx2Voice.ANIMAL_DOG -> Sfx2Patch(voice, r(125f, 180f), r(4.2f, 6.0f), r(0.70f, 1.05f), r(580f, 780f) * durScale, r(0.90f, 1.12f), r(0.60f, 0.80f), r(3.4f, 4.8f), seed = seed)
            Sfx2Voice.ANIMAL_CAT -> Sfx2Patch(voice, r(430f, 540f), r(5.0f, 7.2f), r(0.65f, 0.95f), r(760f, 1040f) * durScale, r(0.94f, 1.12f), r(0.66f, 0.86f), r(4.6f, 6.8f), seed = seed)
            Sfx2Voice.ANIMAL_ELEPHANT -> Sfx2Patch(voice, r(285f, 365f), r(24.0f, 36.0f), r(0.75f, 1.15f), r(880f, 1240f) * durScale, r(0.90f, 1.12f), r(0.74f, 0.94f), r(3.6f, 5.4f), seed = seed)
        }
        val keepExactPitch = voice == Sfx2Voice.COIN_1UP || voice == Sfx2Voice.SUB_DROP_BOOM
        return base.copy(
            baseHz = if (keepExactPitch) base.baseHz else base.baseHz * pitchScale,
            modRateHz = base.modRateHz * modScale,
            formantShift = base.formantShift * formantGenreScale,
            brightness = (base.brightness * brightScale).coerceIn(0.15f, 1f),
            resonanceQ = if (g == Sfx2Genre.SOUND_SYSTEM) base.resonanceQ * 1.25f else base.resonanceQ,
            drive = if (g == Sfx2Genre.LOFI_VINYL) 0.18f else base.drive,
            driveCharacter = if (g == Sfx2Genre.LOFI_VINYL) DriveCharacter.TAPE_WARMTH else base.driveCharacter,
            vintageMode = if (g == Sfx2Genre.LOFI_VINYL) VintageMode.VINTAGE_12BIT else base.vintageMode
        ).validated()
    }

    fun generateRandomSfx2Kit(
        genre: Sfx2Genre = Sfx2Genre.ANY,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): Pair<Sfx2Genre, List<KitPad>> {
        val checked = fxCancellation(checkCancelled)
        val resolved = resolveGenre(genre, random)
        val layout = bankLayoutForGenre(resolved)
        val templates = List(16) { idx ->
            checked()
            val voice = layout[idx]
            val patch = randomPatch(voice, resolved, random)
            KitPad(idx, voice.defaultLabel, ShortArray(0), sfx2Patch = patch)
        }
        val renderPad: (Int, KitPad) -> KitPad = { idx, pad ->
            checked()
            if (idx in activePadIndices) {
                pad.copy(pcm = render(pad.sfx2Patch!!, velocity = 127, checkCancelled = checked))
            } else {
                pad
            }
        }
        val activeCount = templates.count { it.padIndex in activePadIndices }
        val pads = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(templates, renderPad) else templates.mapIndexed(renderPad)
        return resolved to pads
    }

    private val ARP_RATIOS_MAJ9 = doubleArrayOf(1.0, 1.2599, 1.4983, 1.8877, 2.0, 2.2449)
    private val ARP_RATIOS_POWER = doubleArrayOf(1.0, 1.4983, 2.0, 2.5198, 2.9966, 4.0)
    private val WATERPHONE_RATIOS = doubleArrayOf(1.0, 1.4142, 1.7321, 2.2361, 2.8284, 3.3166)

    private class Sfx2RenderSession(
        private val patch: Sfx2Patch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        private val random = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC909UL.toLong())
        private val oversample = 2
        private val renderRate = SAMPLE_RATE * oversample
        private val dt = 1.0 / renderRate
        private val rateScale = (renderRate / 96000).coerceAtLeast(1)
        private val alpha0_005 = smoothingAtRenderRate(0.005, rateScale)
        private val alpha0_006 = smoothingAtRenderRate(0.006, rateScale)
        private val alpha0_008 = smoothingAtRenderRate(0.008, rateScale)
        private val alpha0_010 = smoothingAtRenderRate(0.010, rateScale)
        private val alpha0_018 = smoothingAtRenderRate(0.018, rateScale)
        private val alpha0_028 = smoothingAtRenderRate(0.028, rateScale)
        private val alpha0_035 = smoothingAtRenderRate(0.035, rateScale)
        private val alpha0_045 = smoothingAtRenderRate(0.045, rateScale)
        private val alpha0_065 = smoothingAtRenderRate(0.065, rateScale)
        private val alpha0_07 = smoothingAtRenderRate(0.07, rateScale)
        private val alpha0_08 = smoothingAtRenderRate(0.08, rateScale)
        private val alpha0_09 = smoothingAtRenderRate(0.09, rateScale)
        private val alpha0_12 = smoothingAtRenderRate(0.12, rateScale)
        private val alpha0_14 = smoothingAtRenderRate(0.14, rateScale)
        private val alpha0_16 = smoothingAtRenderRate(0.16, rateScale)
        private val alpha0_18 = smoothingAtRenderRate(0.18, rateScale)
        private val alpha0_22 = smoothingAtRenderRate(0.22, rateScale)
        private val alpha0_24 = smoothingAtRenderRate(0.24, rateScale)
        private val alpha0_25 = smoothingAtRenderRate(0.25, rateScale)
        private val alpha0_28 = smoothingAtRenderRate(0.28, rateScale)
        private val alpha0_32 = smoothingAtRenderRate(0.32, rateScale)
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velGain = 0.35 + 0.65 * dynamic.pow(1.1)

        private val bodySec = patch.durationMs / 1000.0
        private val tailSec = 0.035
        private val length = ((bodySec + tailSec) * SAMPLE_RATE).toInt().coerceIn(SAMPLE_RATE / 8, SAMPLE_RATE * 5)
        private val pcm = FloatRenderCapture.shadow(length)

        private val baseHz = patch.baseHz.toDouble()
        private val modRate = patch.modRateHz.toDouble()
        private val modDepth = patch.modDepth.toDouble()
        private val fShift = patch.formantShift.toDouble()
        private val bright = patch.brightness.toDouble()
        private val qBase = patch.resonanceQ.toDouble()
        private val variantBits = patch.seed and 3

        private var oscPhase = 0.0
        private var oscPhase2 = 0.0
        private var oscPhase3 = 0.0
        private var modPhase = 0.0
        private var subPhase = 0.0
        private var lfoPhase = 0.0
        private val rodPhases = DoubleArray(6)
        private var slewHz = baseHz
        private var noiseLp = 0.0
        private var breathLp = 0.0
        private var chestLp = 0.0
        private val chestLpAlpha = 1.0 - exp(-TWO_PI * 340.0 / renderRate)
        private var jitterState = 0.0
        private var flutterState = 0.0
        private var lastStepIdx = -1
        private var valveClickEnv = 0.0

        // Authentic 15-bit hardware Linear Feedback Shift Register for 8-bit coin-op explosions & glitches
        private var lfsr = ((patch.seed and 0x7FFF).takeIf { it != 0 } ?: 0x4041)
        private var lfsrPhase = 0.0
        private var lfsrOut = 1.0

        private val isSubVoice = patch.voice == Sfx2Voice.SUB_DROP_BOOM ||
            patch.voice == Sfx2Voice.BRAAAM_HORN ||
            patch.voice == Sfx2Voice.EXPLOSION_LFSR ||
            patch.voice == Sfx2Voice.HOOVER_RAVE

        private val f1 = ResonantSvf(500.0, qBase, renderRate)
        private val f2 = ResonantSvf(1300.0, (qBase * 0.92).coerceIn(1.2, 7.5), renderRate)
        private val f3 = ResonantSvf(2400.0, (qBase * 0.72).coerceIn(1.0, 5.5), renderRate)
        private val hornBpf = ResonantSvf((1220.0 * fShift).coerceIn(420.0, 4800.0), (1.9 + qBase * 0.24).coerceIn(1.3, 4.8), renderRate)
        private val hornPresenceBpf = ResonantSvf((2680.0 * fShift).coerceIn(1150.0, 6000.0), 1.95, renderRate)
        private val toneLpf = ResonantSvf((2600.0 + bright * 11200.0).coerceIn(950.0, 17000.0), 0.82, renderRate)
        private val hpf = ResonantSvf(if (isSubVoice) 24.0 else 65.0, 0.71, renderRate)
        private val warmGlue = (0.12 + (1.0 - bright) * 0.34).coerceIn(0.08, 0.44)

        private val postChain = PostChainProcessor(
            drive = patch.drive.toDouble(),
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = false,
            subCutoffHz = if (isSubVoice) 24.0 else 65.0,
            dcCutoffHz = 16.0,
            applyVintageQuantize = patch.vintageMode != VintageMode.CLEAN_16BIT
        )
        private var scratchFader = 1.0
        private val scratchFaderAlpha = 1.0 - exp(-dt / 0.001)

        fun execute(): ShortArray {
            val totalTicks = length * oversample
            val releaseSamples = (length * 0.07).coerceIn(SAMPLE_RATE * 0.012, SAMPLE_RATE * 0.05)
            for (i in 0 until totalTicks) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checked()
                val t = i * dt
                val u = (t / bodySec).coerceIn(0.0, 1.0)
                val white = random.nextSignedDouble()
                val raw = if (t < bodySec) synthesizeSample(i, t, u, white) else 0.0
                val glued = raw * (1.0 - warmGlue * 0.35) + FastDspMath.fastTanh(raw * (1.0 + warmGlue * 0.90)) * (warmGlue * 0.35)
                val shaped = hpf.processHighPass(toneLpf.process(glued))
                val frame = i ushr 1
                val relNorm = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
                val relEnv = 0.5 * (1.0 - cos(PI * relNorm))
                if (postChain.step(i, shaped, relEnv * patch.level * velGain)) {
                    if (pcm.isNotEmpty()) pcm[frame] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            checked()
            if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(length)
                return ShortArray(0)
            }
            pcm[0] = 0
            pcm[pcm.lastIndex] = 0
            return SynthAudioCommon.trimRenderedTail(pcm)
        }

        private fun synthesizeSample(tick: Int, t: Double, u: Double, white: Double): Double = when (patch.voice) {
            Sfx2Voice.AIRHORN_DANCEHALL -> stepAirhornDancehall(tick, t, u, white)
            Sfx2Voice.DUB_SIREN_NJD -> stepDubSirenNjd(tick, t, u)
            Sfx2Voice.DUB_LICKSHOT -> stepDubLickshot(tick, t, u, white)
            Sfx2Voice.VINYL_BRAKE -> stepVinylBrake(tick, t, u, white)
            Sfx2Voice.VINYL_BACKSPIN -> stepVinylBackspin(tick, t, u, white)
            Sfx2Voice.DJ_SCRATCH -> stepDjScratch(tick, t, u, white)
            Sfx2Voice.COIN_1UP -> stepCoin1Up(t, u)
            Sfx2Voice.ARCADE_ARPEGGIO -> stepArcadeArpeggio(t, u)
            Sfx2Voice.EXPLOSION_LFSR -> stepExplosionLfsr(tick, t, u)
            Sfx2Voice.UFO_SAUCER -> stepUfoSaucer(tick, t, u)
            Sfx2Voice.JUMP_BOING -> stepJumpBoing(tick, t, u)
            Sfx2Voice.SUB_DROP_BOOM -> stepSubDropBoom(t, u, white)
            Sfx2Voice.RISER_WHOOSH -> stepRiserWhoosh(tick, t, u, white)
            Sfx2Voice.BRAAAM_HORN -> stepBraaamHorn(tick, t, u, white)
            Sfx2Voice.SONAR_PING -> stepSonarPing(tick, t, u, white)
            Sfx2Voice.WATERPHONE_EERIE -> stepWaterphoneEerie(tick, t, u, white)
            Sfx2Voice.SLIDE_WHISTLE -> stepSlideWhistle(t, u, white)
            Sfx2Voice.CARTOON_SPRING -> stepCartoonSpring(tick, t, u)
            Sfx2Voice.HOOVER_RAVE -> stepHooverRave(tick, t, u)
            Sfx2Voice.TAPE_CLUNK_REWIND -> stepTapeClunkRewind(tick, t, u, white)
            Sfx2Voice.LAZER_PEW -> stepLazerPew(tick, t, u, white)
            Sfx2Voice.LAZER_PLASMA -> stepLazerPlasma(tick, t, u, white)
            Sfx2Voice.POLICE_WAIL -> stepPoliceWail(tick, t, u, white)
            Sfx2Voice.POLICE_HILO -> stepPoliceHiLo(t, u)
            Sfx2Voice.AMBULANCE_EU -> stepAmbulanceEu(t, u, white)
            Sfx2Voice.AMBULANCE_YELP -> stepAmbulanceYelp(tick, t, u)
            Sfx2Voice.FIRETRUCK_Q2B -> stepFiretruckQ2B(t, u, white)
            Sfx2Voice.FIRETRUCK_HORN -> stepFiretruckHorn(t, u, white)
            Sfx2Voice.ALARM_KLAXON -> stepAlarmKlaxon(t, u, white)
            Sfx2Voice.ALARM_BEEP -> stepAlarmBeep(t, u)
            Sfx2Voice.ANIMAL_COW -> stepAnimalCow(tick, t, u, white)
            Sfx2Voice.ANIMAL_GOAT -> stepAnimalGoat(tick, t, u, white)
            Sfx2Voice.ANIMAL_WOLF -> stepAnimalWolf(tick, t, u, white)
            Sfx2Voice.ANIMAL_DOG -> stepAnimalDog(tick, t, u, white)
            Sfx2Voice.ANIMAL_CAT -> stepAnimalCat(tick, t, u, white)
            Sfx2Voice.ANIMAL_ELEPHANT -> stepAnimalElephant(tick, t, u, white)
        }

        private fun advancePhase(phase: Double, hz: Double): Double {
            val next = phase + TWO_PI * hz.coerceAtLeast(0.0) * dt
            return if (next >= TWO_PI) next - TWO_PI * floor(next / TWO_PI) else next
        }

        private fun polyBlep(phaseNorm: Double, dtNorm: Double): Double = when {
            phaseNorm < dtNorm -> {
                val x = phaseNorm / dtNorm
                x + x - x * x - 1.0
            }
            phaseNorm > 1.0 - dtNorm -> {
                val x = (phaseNorm - 1.0) / dtNorm
                x * x + x + x + 1.0
            }
            else -> 0.0
        }

        private fun polyBlepSaw(phase: Double, hz: Double): Double {
            val p = phase / TWO_PI
            val dtNorm = (hz * dt).coerceIn(1e-6, 0.25)
            return (2.0 * p - 1.0) - polyBlep(p, dtNorm)
        }

        private fun polyBlepPulse(phase: Double, hz: Double, duty: Double = 0.5): Double {
            val p = phase / TWO_PI
            val dtNorm = (hz * dt).coerceIn(1e-6, 0.25)
            val raw = if (p < duty) 1.0 else -1.0
            val p2 = if (p >= duty) p - duty else p - duty + 1.0
            return raw + polyBlep(p, dtNorm) - polyBlep(p2, dtNorm)
        }

        private fun glottalWave(phase: Double, hz: Double, warmth: Double): Double {
            val p = phase / TWO_PI
            val dtNorm = (hz * dt).coerceIn(1e-6, 0.25)
            val openQuotient = 0.44 + 0.14 * warmth
            val pulse = if (p < openQuotient) {
                val x = p / openQuotient
                sin(PI * x) * (0.45 + 0.55 * x)
            } else {
                val r = (p - openQuotient) / (1.0 - openQuotient)
                -0.38 * exp(-r * (4.5 - 1.5 * warmth))
            }
            val pClosure = if (p >= openQuotient) p - openQuotient else p - openQuotient + 1.0
            val bandLimitedPulse = pulse + 0.38 * polyBlep(pClosure, dtNorm)
            val saw = -polyBlepSaw(phase, hz)
            return bandLimitedPulse * (0.76 + 0.16 * warmth) + saw * (0.24 - 0.12 * warmth)
        }

        private fun driveHornDriver(x: Double, drive: Double): Double {
            val asym = x + 0.16 * x * abs(x)
            return FastDspMath.fastTanh(asym * drive)
        }

        private fun stepLfsr(clockHz: Double): Double {
            lfsrPhase += clockHz.coerceIn(120.0, 36000.0) * dt
            if (lfsrPhase >= 1.0) {
                lfsrPhase -= floor(lfsrPhase)
                val bit = (lfsr xor (lfsr shr 1)) and 1
                lfsr = (lfsr shr 1) or (bit shl 14)
                lfsrOut = if ((lfsr and 1) != 0) 1.0 else -1.0
            }
            return lfsrOut
        }

        private fun smoothGate(u: Double, atk: Double = 0.03, rel: Double = 0.08): Double {
            val a = if (u < atk) 0.5 * (1.0 - cos(PI * (u / atk))) else 1.0
            val r = if (u > 1.0 - rel) 0.5 * (1.0 - cos(PI * ((1.0 - u) / rel).coerceIn(0.0, 1.0))) else 1.0
            return a * r
        }

        // === NEW SP-404 BATTLE, SOUND-SYSTEM, TURNTABLE, COIN-OP & CINEMATIC VOICES ===

        private fun stepAirhornDancehall(tick: Int, t: Double, u: Double, white: Double): Double {
            // Iconic SP-404 / Dancehall triple-blast compressed-air stadium horn ("BA! BA! BAAAAAA!")
            val blastU = when {
                u < 0.095 -> u / 0.095
                u in 0.120..0.215 -> (u - 0.120) / 0.095
                u >= 0.240 -> (u - 0.240) / 0.760
                else -> -1.0
            }
            val gate: Double
            val pitchEnv: Double
            if (blastU >= 0.0) {
                val isLong = u >= 0.240
                gate = if (isLong) smoothGate(blastU, 0.012, 0.16) else smoothGate(blastU, 0.025, 0.18)
                val chokeBend = if (isLong && blastU > 0.78) -0.09 * ((blastU - 0.78) / 0.22).pow(1.6) else 0.0
                pitchEnv = 1.0 + 0.042 * exp(-blastU * (if (isLong) 14.0 else 5.0)) + chokeBend
            } else {
                gate = 0.0
                pitchEnv = 1.0
            }
            lfoPhase = advancePhase(lfoPhase, 28.0 + modRate * 0.6)
            val flutter = 1.0 + 0.0055 * modDepth * sin(lfoPhase)
            // Classic stadium air-horn discordant plastic-diaphragm triad (1 : 1.196 : 1.488)
            val h1 = baseHz * pitchEnv * flutter
            val h2 = h1 * 1.196
            val h3 = h1 * 1.488
            oscPhase = advancePhase(oscPhase, h1)
            oscPhase2 = advancePhase(oscPhase2, h2)
            oscPhase3 = advancePhase(oscPhase3, h3)
            val s1 = polyBlepSaw(oscPhase, h1) * 0.58 + polyBlepPulse(oscPhase, h1, 0.36) * 0.42
            val s2 = polyBlepSaw(oscPhase2, h2) * 0.52 + polyBlepPulse(oscPhase2, h2, 0.41) * 0.34
            val s3 = polyBlepSaw(oscPhase3, h3) * 0.46
            noiseLp += alpha0_24 * (white - noiseLp)
            val airRush = noiseLp * 0.22 * gate
            val reed = driveHornDriver((s1 + s2 * 0.82 + s3 * 0.68) * gate + airRush, 2.35)
            if ((tick and (16 * rateScale - 1)) == 0) {
                f1.setCutoff((h1 * 2.15 * fShift).coerceIn(850.0, 3800.0))
                f2.setCutoff((h1 * 4.10 * fShift).coerceIn(1800.0, 5800.0))
            }
            val horn = f1.processBandPass(reed) * 0.70 + f2.processBandPass(reed) * 0.58 + hornPresenceBpf.processBandPass(reed) * 0.42 + reed * 0.34
            return horn * 0.76
        }

        private fun stepDubSirenNjd(tick: Int, t: Double, u: Double): Double {
            // Authentic NJD SE-1A / Jah Shaka 555-timer analog dub siren (4 LFO topologies via seed)
            lfoPhase = advancePhase(lfoPhase, modRate)
            val lfoNorm = lfoPhase / TWO_PI
            val lfo = when (variantBits) {
                0 -> if (lfoNorm < 0.5) 1.0 else -1.0 // Classic UK Steppers square Hi-Lo
                1 -> 1.0 - 2.0 * lfoNorm              // Rising/falling sawtooth laser siren
                2 -> sin(lfoPhase)                    // Smooth King Tubby sine wail
                else -> {                             // Stepped 4-stage capacitor staircase
                    val step = (lfoNorm * 4.0).toInt().coerceIn(0, 3)
                    -1.0 + step * 0.666
                }
            }
            val targetHz = (baseHz * (2.0.pow(lfo * (0.45 + 0.55 * modDepth)))).coerceIn(140.0, 3200.0)
            // Analog RC capacitor slew on 555 control voltage
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.0022))
            oscPhase = advancePhase(oscPhase, slewHz)
            val duty = (0.46 + 0.08 * sin(lfoPhase * 0.5)).coerceIn(0.25, 0.75)
            val sq = polyBlepPulse(oscPhase, slewHz, duty)
            val tri = (2.0 / PI) * kotlin.math.asin(sin(oscPhase))
            val vco = driveHornDriver(sq * 0.76 + tri * 0.34, 1.55)
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((slewHz * 2.4 * fShift).coerceIn(550.0, 6800.0))
            }
            val filtered = f1.process(vco) * 0.66 + vco * 0.34
            return filtered * smoothGate(u, 0.008, 0.10) * 0.58
        }

        private fun stepDubLickshot(tick: Int, t: Double, u: Double, white: Double): Double {
            // Rapid-fire Jamaican sound-system 3-burst laser lickshot ("PEW-PEW-PEW!")
            val hitIdx = (u * 3.0).toInt().coerceIn(0, 2)
            val localU = ((u * 3.0) - hitIdx).coerceIn(0.0, 1.0)
            val pitchDrop = exp(-localU * (5.2 + 2.2 * modDepth))
            val startMult = (7.5 - hitIdx * 0.85).coerceAtLeast(4.0)
            val instHz = (baseHz * 0.42 + baseHz * startMult * pitchDrop).coerceIn(75.0, 5600.0)
            oscPhase = advancePhase(oscPhase, instHz)
            modPhase = advancePhase(modPhase, instHz * 2.41)
            val fm = sin(modPhase) * 0.48 * exp(-localU * 5.0)
            val core = polyBlepPulse(oscPhase, instHz, 0.44) * 0.54 + sin(oscPhase + fm) * 0.58
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((instHz * 1.8 * fShift).coerceIn(380.0, 8200.0))
            }
            val snap = if (localU < 0.05) white * exp(-localU * 55.0) * 0.28 else 0.0
            val hitEnv = exp(-localU * 2.4) * smoothGate(localU, 0.015, 0.14)
            return FastDspMath.fastTanh((f2.processBandPass(core) * 0.58 + core * 0.62 + snap) * 1.35) * hitEnv * 0.84
        }

        private fun stepVinylBrake(tick: Int, t: Double, u: Double, white: Double): Double {
            // Turntable power-off / SP-404 Vinyl Stop: rich soulful minor-7th chord braking to 0 RPM + dust crackle
            val speed = (1.0 - u.pow(1.45)).coerceIn(0.0, 1.0)
            val wow = 1.0 + 0.025 * modDepth * sin(TWO_PI * modRate * t) * speed
            val f0 = baseHz * (0.04 + 0.96 * speed * speed) * wow
            oscPhase = advancePhase(oscPhase, f0)
            oscPhase2 = advancePhase(oscPhase2, f0 * 1.1892) // m3
            oscPhase3 = advancePhase(oscPhase3, f0 * 1.4983) // P5
            modPhase = advancePhase(modPhase, f0 * 1.7818)   // m7
            val chord = polyBlepSaw(oscPhase, f0) * 0.42 +
                polyBlepSaw(oscPhase2, f0 * 1.1892) * 0.30 +
                sin(oscPhase3) * 0.28 +
                sin(modPhase) * 0.22
            noiseLp += alpha0_12 * (white - noiseLp)
            val crackleThreshold = 1.0 - 0.015 * (48000.0 / renderRate).coerceIn(0.1, 1.0)
            val crackle = if (abs(white) > crackleThreshold) white * 0.45 * speed else noiseLp * 0.04 * speed
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((140.0 + 3600.0 * speed * fShift).coerceIn(110.0, 6200.0))
            }
            val warm = FastDspMath.fastTanh((f1.process(chord) + crackle) * 1.35)
            return warm * smoothGate(u, 0.008, 0.12) * 0.68
        }

        private fun stepVinylBackspin(tick: Int, t: Double, u: Double, white: Double): Double {
            // Sound-system "WHEEL UP / PULL UP!" rapid turntable rewind accelerating upward + stylus slip hiss
            val accel = if (u < 0.14) {
                // Brief forward grab & stop before yanking backward
                (1.0 - u / 0.14) * 0.85
            } else {
                val r = (u - 0.14) / 0.86
                0.35 + (4.8 + 2.4 * modDepth) * r.pow(1.55)
            }
            val warble = 1.0 + 0.08 * sin(TWO_PI * (modRate * (0.8 + 1.8 * u)) * t)
            val f0 = (baseHz * accel * warble).coerceIn(55.0, 5200.0)
            oscPhase = advancePhase(oscPhase, f0)
            oscPhase2 = advancePhase(oscPhase2, f0 * 1.3348)
            oscPhase3 = advancePhase(oscPhase3, f0 * 1.4983)
            val groove = polyBlepSaw(oscPhase, f0) * 0.44 + polyBlepPulse(oscPhase2, f0 * 1.3348, 0.38) * 0.32 + sin(oscPhase3) * 0.28
            breathLp += alpha0_28 * (white - breathLp)
            val slipHiss = breathLp * (0.14 + 0.22 * (accel / 6.0).coerceAtMost(1.0))
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((420.0 + f0 * 1.65 * fShift).coerceIn(380.0, 8800.0))
            }
            val out = f2.processBandPass(groove + slipHiss) * 0.68 + groove * 0.36 + slipHiss * 0.35
            return FastDspMath.fastTanh(out * 1.40) * smoothGate(u, 0.015, 0.15) * 0.82
        }

        private fun stepDjScratch(tick: Int, t: Double, u: Double, white: Double): Double {
            // Classic Fresh/Baby-Transformer vinyl scratch phrase with crossfader cuts
            val rubPhase = TWO_PI * (modRate * 0.55) * t
            val handVel = abs(cos(rubPhase)) * (0.55 + 0.95 * abs(sin(rubPhase * 0.5 + 0.4)))
            val targetFaderCut = if (((t * modRate * 2.0).toInt() and 3) == 3 && variantBits >= 2) 0.12 else 1.0
            scratchFader += scratchFaderAlpha * (targetFaderCut - scratchFader)
            val faderCut = scratchFader
            val f0 = (baseHz * (0.32 + (2.4 + 1.1 * modDepth) * handVel)).coerceIn(85.0, 4200.0)
            oscPhase = advancePhase(oscPhase, f0)
            oscPhase2 = advancePhase(oscPhase2, f0 * 1.995)
            // Classic vocal "AHH / FRESH" scratch sample formant + friction noise
            breathLp += alpha0_32 * (white - breathLp)
            val freshSrc = glottalWave(oscPhase, f0, 0.38) * 0.68 + polyBlepSaw(oscPhase2, f0 * 1.995) * 0.28 + breathLp * (0.26 * handVel)
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((650.0 + handVel * 950.0 * fShift).coerceIn(450.0, 3400.0))
                f2.setCutoff((1450.0 + handVel * 1650.0 * fShift).coerceIn(950.0, 5600.0))
            }
            val scratched = (f1.processBandPass(freshSrc) * 0.85 + f2.processBandPass(freshSrc) * 0.68 + freshSrc * 0.25) * faderCut
            return FastDspMath.fastTanh(scratched * 1.55) * smoothGate(u, 0.015, 0.12) * 0.84
        }

        private fun stepCoin1Up(t: Double, u: Double): Double {
            // Crystal-pure Arcade Coin-Insert / Extra-Credit two-note chime (perfect 4th grace note -> gleaming sustain)
            val isSecond = t >= 0.078
            val hz = if (!isSecond) baseHz else baseHz * 1.33484 // e.g. B5 -> E6
            val localT = if (!isSecond) t else (t - 0.078)
            oscPhase = advancePhase(oscPhase, hz)
            oscPhase2 = advancePhase(oscPhase2, hz * 2.0)
            val duty = if ((variantBits and 1) == 0) 0.25 else 0.50 // NES 25% vs 50% pulse
            val pulse = polyBlepPulse(oscPhase, hz, duty)
            val bell = sin(oscPhase) * 0.48 + sin(oscPhase2) * 0.22 * exp(-localT * 14.0)
            val noteEnv = if (!isSecond) 0.92 else exp(-localT * 3.8)
            return (pulse * 0.52 + bell * 0.62) * noteEnv * smoothGate(u, 0.004, 0.10) * 0.78
        }

        private fun stepArcadeArpeggio(t: Double, u: Double): Double {
            // Frame-locked 60Hz coin-op power-up / 1-Up fast arpeggio
            val ratios = if ((variantBits and 1) == 0) ARP_RATIOS_MAJ9 else ARP_RATIOS_POWER
            val stepRate = (modRate * 1.65).coerceIn(14.0, 38.0)
            val rawStep = (t * stepRate).toInt()
            val noteIdx = rawStep % ratios.size
            val octMult = if (rawStep >= ratios.size) 2.0 else 1.0
            val hz = (baseHz * ratios[noteIdx] * octMult).coerceIn(180.0, 6400.0)
            val stepFrac = (t * stepRate) - rawStep
            oscPhase = advancePhase(oscPhase, hz)
            val duty = if ((rawStep and 1) == 0) 0.25 else 0.125
            val chip = polyBlepPulse(oscPhase, hz, duty) * 0.68 + sin(oscPhase) * 0.36
            val stepEnv = (1.0 - 0.28 * stepFrac).coerceIn(0.5, 1.0)
            return chip * stepEnv * exp(-u * 1.35) * smoothGate(u, 0.005, 0.12) * 0.78
        }

        private fun stepExplosionLfsr(tick: Int, t: Double, u: Double): Double {
            // Authentic 1980s Atari/NES 15-bit LFSR hardware noise explosion + chest-thumping arcade sub boom
            val clockHz = (420.0 + (16500.0 + 6000.0 * modDepth) * exp(-u * 3.6)) * fShift
            val lfsrBit = stepLfsr(clockHz)
            val subHz = (34.0 + baseHz * 1.45 * exp(-t / 0.055)).coerceIn(30.0, 260.0)
            subPhase = advancePhase(subPhase, subHz)
            val subBoom = sin(subPhase) * exp(-u * 3.2) * 0.82
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((180.0 + 3800.0 * exp(-u * 2.8) * fShift).coerceIn(140.0, 6800.0))
            }
            val crunch = f1.process(lfsrBit) * 0.72 + lfsrBit * 0.24 * exp(-u * 4.0)
            val env = exp(-u * 2.35) * smoothGate(u, 0.003, 0.14)
            return FastDspMath.fastTanh((crunch + subBoom) * 1.45) * env * 0.72
        }

        private fun stepUfoSaucer(tick: Int, t: Double, u: Double): Double {
            // Classic Space-Invaders / Forbidden-Planet theremin UFO warble with stereo-ready ring shimmer
            lfoPhase = advancePhase(lfoPhase, modRate)
            val rise = 0.82 + 0.42 * sin(PI * u)
            val warble = 1.0 + (0.16 + 0.18 * modDepth) * sin(lfoPhase)
            val instHz = (baseHz * rise * warble).coerceIn(180.0, 3800.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 1.498)
            val sciFi = sin(oscPhase) * 0.68 + sin(oscPhase2) * 0.30 + (sin(oscPhase) * sin(oscPhase2)) * 0.34
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((instHz * 1.35 * fShift).coerceIn(400.0, 6500.0))
            }
            return (f2.processBandPass(sciFi) * 0.62 + sciFi * 0.52) * smoothGate(u, 0.05, 0.16) * 0.80
        }

        private fun stepJumpBoing(tick: Int, t: Double, u: Double): Double {
            // Classic platformer upward pitch-bend jump with springy vibrato snap
            val sweep = u.pow(0.52)
            lfoPhase = advancePhase(lfoPhase, modRate * 1.5)
            val springVib = 1.0 + 0.06 * modDepth * sin(lfoPhase) * (1.0 - u)
            val instHz = (baseHz * (1.0 + (2.6 + 1.1 * modDepth) * sweep) * springVib).coerceIn(90.0, 3600.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val wave = polyBlepPulse(oscPhase, instHz, 0.32) * 0.54 + sin(oscPhase) * 0.56
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((instHz * 2.0 * fShift).coerceIn(300.0, 7200.0))
            }
            val env = (1.0 - 0.55 * u) * smoothGate(u, 0.008, 0.16)
            return (f1.process(wave) * 0.66 + wave * 0.34) * env * 0.58
        }

        private fun stepSubDropBoom(t: Double, u: Double, white: Double): Double {
            // Club / Cinema massive sub-bass drop (smooth exponential dive to 30 Hz + chest impact transient)
            val endHz = 29.5
            val startHz = (baseHz * (1.15 + 0.35 * modDepth)).coerceIn(72.0, 195.0)
            val instHz = endHz + (startHz - endHz) * exp(-u * (3.4 + 1.4 * modDepth))
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.0)
            breathLp += alpha0_14 * (white - breathLp)
            val impactThud = if (t < 0.045) (breathLp * 0.55 + sin(TWO_PI * 160.0 * t) * 0.45) * exp(-t / 0.011) else 0.0
            val subBody = sin(oscPhase) * 0.90 + sin(oscPhase2) * (0.24 * exp(-u * 2.4))
            val env = (1.0 - 0.35 * u * u) * smoothGate(u, 0.004, 0.18)
            return FastDspMath.fastTanh((subBody + impactThud) * 1.42) * env * 0.90
        }

        private fun stepRiserWhoosh(tick: Int, t: Double, u: Double, white: Double): Double {
            // Tension build-up synth + jet-filter riser culminating in a crisp peak cut
            val curve = u.pow(1.85)
            lfoPhase = advancePhase(lfoPhase, modRate * (0.6 + 2.4 * curve))
            val trem = 0.82 + 0.18 * modDepth * sin(lfoPhase)
            val instHz = (baseHz * (0.75 + (4.2 + 1.8 * modDepth) * curve)).coerceIn(90.0, 5200.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 1.008)
            oscPhase3 = advancePhase(oscPhase3, instHz * 1.498)
            val superSaw = polyBlepSaw(oscPhase, instHz) * 0.42 + polyBlepSaw(oscPhase2, instHz * 1.008) * 0.40 + polyBlepSaw(oscPhase3, instHz * 1.498) * 0.26
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((240.0 + 7800.0 * curve * fShift).coerceIn(220.0, 11000.0))
            }
            val jetWhoosh = f2.processBandPass(white * 0.72 + superSaw * 0.55)
            val crescendo = (0.22 + 0.78 * u.pow(0.85)) * smoothGate(u, 0.04, 0.06) * trem
            return FastDspMath.fastTanh((superSaw * 0.52 + jetWhoosh * 0.82) * 1.42) * crescendo * 0.94
        }

        private fun stepBraaamHorn(tick: Int, t: Double, u: Double, white: Double): Double {
            // Monumental Cinema / Sound-System low brass + contrabassoon + sub-saw BRAAAM blast
            lfoPhase = advancePhase(lfoPhase, modRate)
            val drift = 1.0 - 0.035 * u + 0.008 * sin(lfoPhase)
            val f0 = (baseHz * drift).coerceIn(45.0, 130.0)
            oscPhase = advancePhase(oscPhase, f0)
            oscPhase2 = advancePhase(oscPhase2, f0 * 1.006)
            oscPhase3 = advancePhase(oscPhase3, f0 * 2.003)
            subPhase = advancePhase(subPhase, f0 * 0.5)
            val brass = polyBlepSaw(oscPhase, f0) * 0.52 +
                polyBlepSaw(oscPhase2, f0 * 1.006) * 0.48 +
                polyBlepPulse(oscPhase3, f0 * 2.003, 0.36) * 0.32 +
                sin(subPhase) * 0.44
            breathLp += alpha0_12 * (white - breathLp)
            val rasp = driveHornDriver(brass + breathLp * 0.14, 2.25)
            val swell = sin(PI * u.pow(0.65)).coerceIn(0.0, 1.0)
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((220.0 + (1150.0 + 650.0 * modDepth) * swell * fShift).coerceIn(180.0, 3400.0))
            }
            val out = f1.process(rasp) * 0.72 + hornBpf.processBandPass(rasp) * 0.34 * swell + sin(oscPhase) * 0.30
            return FastDspMath.fastTanh(out * 1.28) * smoothGate(u, 0.035, 0.18) * 0.68
        }

        private fun stepSonarPing(tick: Int, t: Double, u: Double, white: Double): Double {
            // Submarine hull-resonant crystal sonar ping with subtle metallic water shimmer
            val instHz = baseHz * (1.0 + 0.012 * exp(-t / 0.006))
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.756)
            val click = if (t < 0.008) white * exp(-t / 0.0016) * 0.22 else 0.0
            val ping = sin(oscPhase) * exp(-u * 3.4) * 0.82 + sin(oscPhase2) * exp(-t / 0.045) * 0.24
            if ((tick and (16 * rateScale - 1)) == 0) {
                f1.setCutoff((instHz * fShift).coerceIn(500.0, 4200.0))
            }
            val hull = f1.processBandPass(ping + click) * 0.42
            return (ping + hull + click * 0.4) * smoothGate(u, 0.003, 0.14) * 0.84
        }

        private fun stepWaterphoneEerie(tick: Int, t: Double, u: Double, white: Double): Double {
            // Bowed inharmonic bronze rods + sloshing water pitch-bend inside a stainless resonator bowl
            lfoPhase = advancePhase(lfoPhase, modRate * 0.72)
            val waterBend = 1.0 + (0.045 + 0.04 * modDepth) * sin(lfoPhase) * sin(PI * u)
            var sum = 0.0
            for (r in 0 until 6) {
                val rodHz = (baseHz * WATERPHONE_RATIOS[r] * waterBend * (if (r and 1 == 1) fShift else 1.0)).coerceIn(140.0, 8400.0)
                rodPhases[r] = advancePhase(rodPhases[r], rodHz)
                val bowEnv = sin(PI * ((u * 1.15 - r * 0.06).coerceIn(0.0, 1.0)))
                val weight = 1.0 / (1.0 + r * 0.48)
                sum += sin(rodPhases[r]) * weight * bowEnv
            }
            breathLp += alpha0_08 * (white - breathLp)
            val rosin = breathLp * 0.08 * sin(PI * u)
            if ((tick and (16 * rateScale - 1)) == 0) {
                f2.setCutoff((baseHz * 2.2 * waterBend * fShift).coerceIn(380.0, 5600.0))
            }
            return (sum * 0.46 + f2.processBandPass(sum + rosin) * 0.38) * smoothGate(u, 0.08, 0.20) * 0.84
        }

        private fun stepSlideWhistle(t: Double, u: Double, white: Double): Double {
            // Classic Piston Slide Whistle (upward whoop or comedic up-down arc) + gentle breath edge-tone
            val slide = if ((variantBits and 1) == 0) {
                u.pow(0.75)
            } else {
                sin(PI * u.pow(0.82))
            }
            val instHz = (baseHz * (0.72 + (1.65 + 0.55 * modDepth) * slide)).coerceIn(280.0, 3400.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.0)
            breathLp += alpha0_18 * (white - breathLp)
            val flute = sin(oscPhase) * 0.78 + sin(oscPhase2) * 0.14 + breathLp * 0.12
            return flute * smoothGate(u, 0.03, 0.12) * 0.80
        }

        private fun stepCartoonSpring(tick: Int, t: Double, u: Double): Double {
            // Jaw-harp / Looney-Tunes coiled doorstop spring ("BOIOIOIOING!")
            lfoPhase = advancePhase(lfoPhase, modRate * (1.15 - 0.35 * u))
            val bounce = sin(lfoPhase) * exp(-u * 1.6)
            val pitchBend = 1.0 + (0.35 + 0.25 * modDepth) * bounce + 0.28 * u
            val instHz = (baseHz * pitchBend).coerceIn(85.0, 720.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val twang = polyBlepSaw(oscPhase, instHz) * 0.68 + polyBlepPulse(oscPhase, instHz, 0.24) * 0.42
            if ((tick and (8 * rateScale - 1)) == 0) {
                val vowelHz = (680.0 + 1350.0 * (0.5 + 0.5 * bounce) * fShift).coerceIn(380.0, 4400.0)
                f1.setCutoff(vowelHz)
                f2.setCutoff((vowelHz * 1.95).coerceIn(850.0, 6200.0))
            }
            val jaw = f1.processBandPass(twang) * 1.15 + f2.processBandPass(twang) * 0.68 + twang * 0.32
            return FastDspMath.fastTanh(jaw * 2.10) * exp(-u * 1.25) * smoothGate(u, 0.005, 0.14) * 0.96
        }

        private fun stepHooverRave(tick: Int, t: Double, u: Double): Double {
            // Legendary Roland Alpha-Juno "Dominator / Mentasm" Rave Hoover PWM + super-saw pitch swoop
            val swoop = if (u < 0.32) {
                0.72 + 0.68 * (u / 0.32).pow(0.75)
            } else {
                1.40 - 0.52 * ((u - 0.32) / 0.68).pow(1.1)
            }
            lfoPhase = advancePhase(lfoPhase, modRate)
            val pwm = (0.50 + 0.36 * sin(lfoPhase)).coerceIn(0.12, 0.88)
            val f0 = (baseHz * swoop).coerceIn(55.0, 520.0)
            oscPhase = advancePhase(oscPhase, f0)
            oscPhase2 = advancePhase(oscPhase2, f0 * 1.011)
            oscPhase3 = advancePhase(oscPhase3, f0 * 0.989)
            subPhase = advancePhase(subPhase, f0 * 0.5)
            val hoover = polyBlepPulse(oscPhase, f0, pwm) * 0.48 +
                polyBlepSaw(oscPhase2, f0 * 1.011) * 0.42 +
                polyBlepSaw(oscPhase3, f0 * 0.989) * 0.42 +
                polyBlepPulse(subPhase, f0 * 0.5, 0.5) * 0.38
            if ((tick and (8 * rateScale - 1)) == 0) {
                f1.setCutoff((450.0 + 3800.0 * swoop * fShift).coerceIn(320.0, 7800.0))
            }
            return FastDspMath.fastTanh((f1.process(hoover) * 0.74 + hoover * 0.30) * 1.45) * smoothGate(u, 0.012, 0.14) * 0.66
        }

        private fun stepTapeClunkRewind(tick: Int, t: Double, u: Double, white: Double): Double {
            // Mechanical cassette button clunk -> high-speed chipmunk tape-spool rewind -> stop click
            val clunk = if (t < 0.032) {
                (sin(TWO_PI * 145.0 * t) * 0.65 + white * 0.55) * exp(-t / 0.007)
            } else 0.0
            val rewActive = u in 0.08..0.90
            val rewOut = if (rewActive) {
                val ru = (u - 0.08) / 0.82
                lfoPhase = advancePhase(lfoPhase, modRate * (1.2 + 0.8 * ru))
                val chirpHz = (baseHz * (2.6 + 1.8 * ru + 0.55 * modDepth * sin(lfoPhase))).coerceIn(550.0, 5400.0)
                oscPhase = advancePhase(oscPhase, chirpHz)
                breathLp += alpha0_25 * (white - breathLp)
                val tapeChatter = polyBlepSaw(oscPhase, chirpHz) * 0.44 + breathLp * 0.46
                if ((tick and (8 * rateScale - 1)) == 0) {
                    f2.setCutoff((1400.0 + 2400.0 * ru * fShift).coerceIn(900.0, 6800.0))
                }
                f2.processBandPass(tapeChatter) * 1.45 * smoothGate(ru, 0.06, 0.08)
            } else 0.0
            val stopClick = if (u >= 0.90) {
                val su = (u - 0.90) / 0.10
                (sin(TWO_PI * 210.0 * (t - 0.90 * bodySec)) * 0.5 + white * 0.45) * exp(-su * 9.0)
            } else 0.0
            return FastDspMath.fastTanh((clunk + rewOut + stopClick) * 1.50) * 0.86
        }

        // === REFINED LEGACY LASERS, SIRENS, ALARMS & VOCAL VOICES ===

        private fun stepLazerPew(tick: Int, t: Double, u: Double, white: Double): Double {
            val startHz = (baseHz * (12.8 + 4.6 * modDepth)).coerceIn(2200.0, 7800.0)
            val endHz = (baseHz * 0.32).coerceIn(58.0, 230.0)
            val fastDive = exp(-u * (7.2 + 2.8 * modDepth))
            val bodyDive = exp(-u * 2.6)
            val instHz = endHz + (startHz - endHz) * (0.68 * fastDive + 0.32 * bodyDive)
            oscPhase = advancePhase(oscPhase, instHz)
            val chirpRatio = (if (variantBits == 0) 2.71 else 3.14) * (0.75 + 0.025 * modRate).coerceIn(0.75, 1.85)
            modPhase = advancePhase(modPhase, instHz * chirpRatio)
            val subHz = 55.0 + 135.0 * exp(-t / 0.012)
            subPhase = advancePhase(subPhase, subHz)
            val fm = sin(modPhase) * (0.58 + 0.28 * bright) * exp(-u * 4.5)
            val core = sin(oscPhase + fm) * 0.60 + polyBlepSaw(oscPhase, instHz) * 0.42
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((instHz * 1.45 * fShift).coerceIn(320.0, 9500.0))
            }
            val resSweep = f2.processBandPass(core)
            val subPunch = if (t < 0.080) sin(subPhase) * exp(-t / 0.009) * 0.34 else 0.0
            val zapSnap = if (t < 0.020) white * exp(-t / 0.0022) * 0.32 else 0.0
            val env = exp(-u * 2.85) * smoothGate(u, 0.003, 0.07)
            val mix = (resSweep * 0.58 + core * 0.70 + subPunch + zapSnap) * 1.42
            return FastDspMath.fastTanh(mix) * env * 0.94
        }

        private fun stepLazerPlasma(tick: Int, t: Double, u: Double, white: Double): Double {
            val sweepHz = (baseHz * 0.60) + (baseHz * 9.4) * exp(-u * 3.3)
            lfoPhase = advancePhase(lfoPhase, modRate * (1.38 - 0.56 * u))
            val chirp = 1.0 + 0.50 * modDepth * sin(lfoPhase)
            val instHz = (sweepHz * chirp).coerceIn(80.0, 7600.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 1.503)
            val ring = sin(oscPhase) * sin(oscPhase2)
            val raw = FastDspMath.fastTanh((sin(oscPhase) * 1.25 + polyBlepSaw(oscPhase2, instHz * 1.503) * 0.68 + ring * 1.08) * (1.2 + bright))
            if ((tick and (8 * rateScale - 1)) == 0) {
                f2.setCutoff((450.0 + 4800.0 * exp(-u * 2.4) * fShift).coerceIn(350.0, 9200.0))
            }
            val resonant = f2.processBandPass(raw)
            val zap = if (t < 0.018) white * exp(-t / 0.0036) * 0.34 else 0.0
            val env = exp(-u * 2.05) * smoothGate(u, 0.004, 0.09)
            return FastDspMath.fastTanh((raw * 0.54 + resonant * 0.62 + hornPresenceBpf.processBandPass(raw) * 0.30 + zap) * 1.22) * env * 0.84
        }

        private fun stepPoliceWail(tick: Int, t: Double, u: Double, white: Double): Double {
            lfoPhase = advancePhase(lfoPhase, modRate)
            val norm = lfoPhase / TWO_PI
            val sweep = if (norm < 0.42) 0.5 - 0.5 * cos(PI * (norm / 0.42)) else 0.5 + 0.5 * cos(PI * ((norm - 0.42) / 0.58))
            val instHz = (baseHz * (0.94 + (1.12 + 0.35 * modDepth) * sweep)).coerceIn(320.0, 2500.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = polyBlepSaw(oscPhase, instHz)
            val sq = polyBlepPulse(oscPhase, instHz, 0.48)
            val horn = driveHornDriver(sin(oscPhase) * 0.48 + saw * 0.48 + sq * 0.36, 1.72 + 0.22 * sweep)
            if ((tick and (16 * rateScale - 1)) == 0) {
                f1.setCutoff((instHz * 1.85 * fShift).coerceIn(700.0, 4200.0))
            }
            val throat = f1.processBandPass(horn) * 0.28
            val body = hornBpf.processBandPass(horn) * 0.64 + hornPresenceBpf.processBandPass(horn) * 0.36 + throat + horn * 0.28 + white * 0.010
            return body * smoothGate(u, 0.035, 0.10) * 0.76
        }

        private fun stepPoliceHiLo(t: Double, u: Double): Double {
            val stepIdx = (t * modRate * 2.0).toInt() and 1
            if (stepIdx != lastStepIdx) {
                lastStepIdx = stepIdx
                valveClickEnv = 1.0
            }
            valveClickEnv *= exp(-dt / 0.0045)
            val baseRatio = if ((variantBits and 1) == 0) 1.335 else 1.260
            val ratio = 1.0 + (baseRatio - 1.0) * (0.65 + 0.42 * modDepth)
            val targetHz = if (stepIdx == 0) baseHz else baseHz * ratio
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.006))
            oscPhase = advancePhase(oscPhase, slewHz)
            oscPhase2 = advancePhase(oscPhase2, slewHz * 2.002)
            val sq = polyBlepPulse(oscPhase, slewHz, 0.47)
            val saw = polyBlepSaw(oscPhase, slewHz)
            val horn = driveHornDriver(sq * 0.50 + saw * 0.46 + sin(oscPhase) * 0.34 + sin(oscPhase2) * 0.24, 1.62)
            val nasal = hornBpf.processBandPass(horn) * 0.74 + hornPresenceBpf.processBandPass(horn) * 0.34 + horn * 0.28
            return (nasal + valveClickEnv * 0.05 * sin(oscPhase * 3.0)) * smoothGate(u, 0.02, 0.08) * 0.75
        }

        private fun stepAmbulanceEu(t: Double, u: Double, white: Double): Double {
            val stepIdx = ((t * modRate * 2.0).toInt()) % 3
            if (stepIdx != lastStepIdx) {
                lastStepIdx = stepIdx
                valveClickEnv = 1.0
            }
            valveClickEnv *= exp(-dt / 0.008)
            val targetHz = if (stepIdx == 1) baseHz * (1.0 + 0.498 * (0.65 + 0.38 * modDepth)) else baseHz
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.008))
            oscPhase = advancePhase(oscPhase, slewHz)
            oscPhase2 = advancePhase(oscPhase2, slewHz * 2.005)
            val pulse = polyBlepPulse(oscPhase, slewHz, 0.43)
            val reed = driveHornDriver(sin(oscPhase) * 0.58 + sin(oscPhase2) * 0.44 + pulse * 0.54, 1.52)
            val air = white * (0.020 + 0.07 * valveClickEnv)
            val body = hornBpf.processBandPass(reed + air) * 0.76 + hornPresenceBpf.processBandPass(reed) * 0.32 + reed * 0.30
            return body * smoothGate(u, 0.025, 0.09) * 0.75
        }

        private fun stepAmbulanceYelp(tick: Int, t: Double, u: Double): Double {
            lfoPhase = advancePhase(lfoPhase, modRate * 1.08)
            val norm = lfoPhase / TWO_PI
            val tri = if (norm < 0.45) norm / 0.45 else (1.0 - norm) / 0.55
            val instHz = (baseHz * (0.94 + (1.12 + 0.34 * modDepth) * tri)).coerceIn(380.0, 2700.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = polyBlepSaw(oscPhase, instHz)
            val sq = polyBlepPulse(oscPhase, instHz, 0.46)
            val horn = driveHornDriver(sin(oscPhase) * 0.42 + saw * 0.56 + sq * 0.28, 1.82)
            if ((tick and (16 * rateScale - 1)) == 0) {
                f1.setCutoff((instHz * 1.90 * fShift).coerceIn(850.0, 4600.0))
            }
            val throat = f1.processBandPass(horn) * 0.26
            return (hornBpf.processBandPass(horn) * 0.66 + hornPresenceBpf.processBandPass(horn) * 0.38 + throat + horn * 0.28) * smoothGate(u, 0.02, 0.09) * 0.75
        }

        private fun stepFiretruckQ2B(t: Double, u: Double, white: Double): Double {
            val spinPeak = (0.54 / (modRate / 0.95).coerceIn(0.65, 1.65)).coerceIn(0.28, 0.72)
            val spinCurve = if (u < spinPeak) (u / spinPeak).pow(1.40) else {
                val d = (u - spinPeak) / (1.0 - spinPeak)
                (1.0 - 0.54 * d * d).coerceAtLeast(0.32)
            }
            val instHz = (baseHz * (0.82 + (2.75 + 0.95 * modDepth) * spinCurve)).coerceIn(135.0, 1850.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.0)
            oscPhase3 = advancePhase(oscPhase3, instHz * 3.008)
            modPhase = advancePhase(modPhase, instHz * 4.015)
            subPhase = advancePhase(subPhase, instHz * 0.5)
            val vane = sin(oscPhase) * 0.52 + sin(oscPhase2) * 0.36 + sin(oscPhase3) * 0.24 + sin(modPhase) * 0.14
            noiseLp += alpha0_07 * (white - noiseLp)
            val airWhoosh = noiseLp * (0.16 + 0.24 * spinCurve) * (0.65 + 0.35 * sin(subPhase))
            val driven = driveHornDriver(vane + airWhoosh, 1.55 + 0.70 * spinCurve)
            return (hornBpf.processBandPass(driven) * 0.66 + hornPresenceBpf.processBandPass(driven) * 0.32 + driven * 0.42) * smoothGate(u, 0.045, 0.14) * 0.78
        }

        private fun stepFiretruckHorn(t: Double, u: Double, white: Double): Double {
            lfoPhase = advancePhase(lfoPhase, modRate)
            val reedVib = 1.0 + 0.008 * modDepth * sin(lfoPhase)
            val pitchSag = (1.0 - 0.032 * u + 0.018 * exp(-t / 0.038)) * reedVib
            val hz1 = baseHz * pitchSag
            val hz2 = baseHz * 1.255 * pitchSag
            val hz3 = baseHz * 1.498 * pitchSag
            oscPhase = advancePhase(oscPhase, hz1)
            oscPhase2 = advancePhase(oscPhase2, hz2)
            oscPhase3 = advancePhase(oscPhase3, hz3)
            val g1 = (t / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val g2 = ((t - 0.010) / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val g3 = ((t - 0.020) / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val s1 = polyBlepSaw(oscPhase, hz1) * g1
            val s2 = polyBlepSaw(oscPhase2, hz2) * g2
            val s3 = polyBlepSaw(oscPhase3, hz3) * g3
            val brass = driveHornDriver(s1 * 0.56 + s2 * 0.46 + s3 * 0.42 + sin(oscPhase) * 0.38 * g1, 2.15)
            val airBlast = white * (exp(-t / 0.045) * 0.32 + 0.03)
            return (hornBpf.processBandPass(brass) * 0.62 + hornPresenceBpf.processBandPass(brass) * 0.34 + brass * 0.46 + airBlast) * smoothGate(u, 0.012, 0.10) * 0.78
        }

        private fun stepAlarmKlaxon(t: Double, u: Double, white: Double): Double {
            val cycle = (t * modRate * 0.85) % 1.0
            val active = cycle < 0.74
            val localU = (cycle / 0.74).coerceIn(0.0, 1.0)
            val gate = if (active) smoothGate(localU, 0.05, 0.14) else 0.0
            val klaxonArc = 0.84 + (0.20 + 0.18 * modDepth) * sin(PI * localU.pow(0.75))
            val instHz = baseHz * klaxonArc
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 0.5)
            val saw = polyBlepSaw(oscPhase, instHz)
            val sq = polyBlepPulse(oscPhase, instHz, 0.34)
            val rasp = driveHornDriver(saw * 0.70 + sq * 0.56 + sin(oscPhase2) * 0.42 + white * 0.07, 2.25) * gate
            return (hornBpf.processBandPass(rasp) * 0.72 + hornPresenceBpf.processBandPass(rasp) * 0.36 + rasp * 0.36) * smoothGate(u, 0.01, 0.06) * 0.78
        }

        private fun stepAlarmBeep(t: Double, u: Double): Double {
            val rate = if ((variantBits and 1) == 0) modRate else modRate * 1.25
            val cycle = (t * rate) % 1.0
            val duty = if ((variantBits and 2) == 0) 0.44 else 0.34
            val gate = if (cycle < duty) smoothGate(cycle / duty, 0.04, 0.08) else 0.0
            oscPhase = advancePhase(oscPhase, baseHz)
            oscPhase2 = advancePhase(oscPhase2, baseHz * (1.0 + 0.135 * (0.55 + 0.65 * modDepth)))
            oscPhase3 = advancePhase(oscPhase3, baseHz * 2.0)
            val sq = polyBlepPulse(oscPhase, baseHz, 0.5)
            val piezo = sin(oscPhase) * 0.62 + sin(oscPhase2) * 0.44 + sin(oscPhase3) * 0.14 + sq * 0.18
            return piezo * gate * smoothGate(u, 0.01, 0.05) * 0.98
        }

        private fun updateAnimalFormants(tick: Int, f1Hz: Double, f2Hz: Double, f3Hz: Double) {
            if ((tick and (16 * rateScale - 1)) != 0) return
            f1.setCutoff((f1Hz * fShift).coerceIn(180.0, 2400.0))
            f2.setCutoff((f2Hz * fShift).coerceIn(450.0, 4200.0))
            f3.setCutoff((f3Hz * fShift).coerceIn(1100.0, 6200.0))
        }

        private fun runFormantBank(source: Double, g1: Double, g2: Double, g3: Double): Double {
            chestLp += chestLpAlpha * (source - chestLp)
            return f1.processBandPass(source) * g1 +
                f2.processBandPass(source) * g2 +
                f3.processBandPass(source) * g3 +
                chestLp * 0.16
        }

        private fun stepAnimalCow(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_006 * (white - jitterState)
            val pitchContour = 0.88 + 0.30 * sin(PI * u.pow(0.75)) - 0.14 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.92 + 0.16 * jitterState))
            val vib = 1.0 + 0.022 * (0.45 + 0.75 * modDepth) * sin(lfoPhase) + 0.016 * jitterState
            val instHz = (baseHz * pitchContour * vib).coerceIn(72.0, 260.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += alpha0_035 * (white - breathLp)
            val mouthOpen = ((u - 0.10) / 0.16).coerceIn(0.0, 1.0)
            val src = (glottalWave(oscPhase, instHz, 0.82) * (1.0 + 0.08 * jitterState) + breathLp * (0.16 + 0.08 * mouthOpen)) *
                smoothGate(u, 0.09, 0.18)
            val f1Hz = 240.0 + (290.0 * sin(PI * u.pow(0.8))) * mouthOpen
            val f2Hz = 650.0 + (410.0 * sin(PI * u.pow(0.85))) * mouthOpen
            updateAnimalFormants(tick, f1Hz, f2Hz, 2100.0)
            return runFormantBank(src, 1.15, 0.62 + 0.14 * mouthOpen, 0.22) * (0.86 + 0.22 * mouthOpen)
        }

        private fun stepAnimalGoat(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_010 * (white - jitterState)
            val pitchContour = 1.06 + 0.12 * sin(PI * u) - 0.20 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.88 + 0.28 * abs(jitterState)))
            val bleatSin = sin(lfoPhase)
            val instHz = (baseHz * pitchContour * (1.0 + 0.068 * modDepth * bleatSin + 0.018 * jitterState)).coerceIn(130.0, 520.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val bleatAmp = (0.60 + 0.40 * (0.5 + 0.5 * bleatSin)) * (1.0 + 0.10 * jitterState)
            breathLp += alpha0_09 * (white - breathLp)
            val src = (glottalWave(oscPhase, instHz, 0.34) + breathLp * 0.16) * bleatAmp * smoothGate(u, 0.035, 0.14)
            val f1Hz = 620.0 + 150.0 * sin(PI * u)
            val f2Hz = 1480.0 + 240.0 * (1.0 - u)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2680.0)
            return runFormantBank(src, 1.04, 0.98, 0.50)
        }

        private fun stepAnimalWolf(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_005 * (white - jitterState)
            val contour = when {
                u < 0.26 -> 0.68 + 0.82 * sin(PI * 0.5 * (u / 0.26))
                u < 0.74 -> 1.50 + 0.06 * sin(PI * ((u - 0.26) / 0.48))
                else -> 1.50 - 0.54 * ((u - 0.74) / 0.26).pow(1.2)
            }
            lfoPhase = advancePhase(lfoPhase, modRate * (0.94 + 0.12 * jitterState))
            val vib = 1.0 + 0.030 * (0.45 + 0.65 * modDepth) * sin(lfoPhase) * u.coerceIn(0.0, 1.0) + 0.014 * jitterState
            val instHz = (baseHz * contour * vib).coerceIn(160.0, 960.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += alpha0_065 * (white - breathLp)
            val breathAmt = 0.28 + 0.18 * exp(-u * 4.0) + 0.10 * sin(PI * u)
            val src = (sin(oscPhase) * 0.48 + glottalWave(oscPhase, instHz, 0.64) * 0.58 + breathLp * breathAmt) *
                smoothGate(u, 0.10, 0.24) * (1.0 + 0.07 * jitterState)
            val f1Hz = 340.0 + 360.0 * (contour - 0.68).coerceIn(0.0, 0.95)
            val f2Hz = 780.0 + 460.0 * (contour - 0.68).coerceIn(0.0, 0.95)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2400.0)
            return runFormantBank(src, 1.18, 0.84, 0.34)
        }

        private fun stepAnimalDog(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_028 * (white - jitterState)
            val isSecond = u >= 0.48
            val barkWindow = when {
                u < 0.40 -> u / 0.40
                u in 0.48..0.95 -> (u - 0.48) / 0.47
                else -> -1.0
            }
            val src: Double
            val chest: Double
            if (barkWindow >= 0.0) {
                val atkEnv = 0.5 * (1.0 - cos(PI * (barkWindow / 0.08).coerceIn(0.0, 1.0)))
                val decEnv = exp(-maxOf(0.0, barkWindow - 0.08) * 2.9) *
                    (0.5 * (1.0 + cos(PI * ((barkWindow - 0.78) / 0.22).coerceIn(0.0, 1.0))))
                val bEnv = atkEnv * decEnv
                val pitchBoost = if (isSecond) 1.08 else 1.0
                val pitchArc = (0.74 + (0.56 + 0.28 * modDepth) * exp(-barkWindow * 3.4) - 0.28 * barkWindow) * (1.0 + 0.065 * jitterState)
                val instHz = (baseHz * pitchBoost * pitchArc).coerceIn(75.0, 390.0)
                oscPhase = advancePhase(oscPhase, instHz)
                oscPhase2 = advancePhase(oscPhase2, instHz * 0.5)
                breathLp += alpha0_22 * (white - breathLp)
                val plosiveHuff = (white * 0.45 + breathLp * 0.85) * exp(-barkWindow * 11.0) * 0.72
                val tailBreath = breathLp * (0.56 + 0.42 * barkWindow)
                val growlSub = (sin(oscPhase2) * 0.65 + glottalWave(oscPhase2, instHz * 0.5, 0.28) * 0.45) * (0.42 + 0.30 * abs(jitterState))
                chest = sin(oscPhase2) * exp(-barkWindow * 6.0) * 0.36 * bEnv
                src = FastDspMath.fastTanh((glottalWave(oscPhase, instHz, 0.28) * 1.15 + growlSub + tailBreath + plosiveHuff) * 2.15) * bEnv
                val f1Hz = 540.0 + 200.0 * exp(-barkWindow * 4.5) - 230.0 * barkWindow
                val f2Hz = 1120.0 - 440.0 * barkWindow
                updateAnimalFormants(tick, f1Hz, f2Hz, 2150.0)
            } else {
                src = 0.0
                chest = 0.0
            }
            return runFormantBank(src, 1.22, 0.76, 0.34) + chest
        }

        private fun stepAnimalCat(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_008 * (white - jitterState)
            val pitchArc = 0.82 + 0.64 * sin(PI * u.pow(0.72)) - 0.22 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.94 + 0.14 * jitterState))
            val vib = 1.0 + 0.022 * (0.45 + 0.70 * modDepth) * sin(lfoPhase) + 0.014 * jitterState
            val instHz = (baseHz * pitchArc * vib).coerceIn(250.0, 1280.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += alpha0_09 * (white - breathLp)
            val openMouth = ((u - 0.14) / 0.14).coerceIn(0.0, 1.0)
            val src = (glottalWave(oscPhase, instHz, 0.52) * 0.80 + sin(oscPhase) * 0.24 + breathLp * (0.12 + 0.08 * exp(-u * 5.5))) *
                smoothGate(u, 0.09, 0.20) * (0.70 + 0.30 * openMouth)
            val f1Hz = when {
                u < 0.16 -> 250.0 + 90.0 * (u / 0.16)
                u < 0.54 -> 340.0 + 440.0 * ((u - 0.16) / 0.38)
                else -> 780.0 - 420.0 * ((u - 0.54) / 0.46)
            }
            val f2Hz = when {
                u < 0.18 -> 1050.0 + 1400.0 * (u / 0.18)
                else -> 2450.0 - 1630.0 * ((u - 0.18) / 0.82).pow(0.82)
            }
            updateAnimalFormants(tick, f1Hz, f2Hz, 3050.0)
            return runFormantBank(src, 1.04, 0.76 + 0.38 * openMouth, 0.42 * openMouth)
        }

        private fun stepAnimalElephant(tick: Int, t: Double, u: Double, white: Double): Double {
            jitterState += alpha0_018 * (white - jitterState)
            flutterState += alpha0_045 * (white - flutterState)
            val contour = when {
                u < 0.24 -> 0.72 + 1.22 * (u / 0.24).pow(0.72)
                u < 0.64 -> 1.94 - 0.16 * ((u - 0.24) / 0.40)
                else -> 1.78 - 0.82 * ((u - 0.64) / 0.36).pow(1.25)
            }
            val flutterEnv = sin(PI * u.coerceIn(0.0, 1.0)).pow(0.7)
            val flutterRate = (modRate * 0.65) * (0.72 + 0.58 * abs(jitterState))
            lfoPhase = advancePhase(lfoPhase, flutterRate)
            val organicFlutter = (sin(lfoPhase) * 0.55 + flutterState * 1.45).coerceIn(-1.0, 1.0) * flutterEnv
            val instHz = (baseHz * contour * (1.0 + 0.038 * modDepth * organicFlutter + 0.018 * jitterState)).coerceIn(170.0, 1380.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.005)
            oscPhase3 = advancePhase(oscPhase3, instHz * 3.012)
            breathLp += alpha0_16 * (white - breathLp)
            val airRoar = (breathLp * 0.42 + white * 0.18 * exp(-t / 0.08)) * (0.65 + 0.45 * (1.0 - u))
            val brassWave = glottalWave(oscPhase, instHz, 0.18) * 1.25 + sin(oscPhase2) * 0.60 + sin(oscPhase3) * 0.34
            val flutterAmp = 0.82 + 0.18 * organicFlutter
            val reed = driveHornDriver(brassWave + airRoar, 2.25 + 0.45 * flutterEnv) * flutterAmp * smoothGate(u, 0.025, 0.16)
            val f1Hz = 620.0 + 260.0 * (contour - 0.72).coerceIn(0.0, 1.2)
            val f2Hz = 1320.0 + 480.0 * (contour - 0.72).coerceIn(0.0, 1.2)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2600.0)
            val horn = runFormantBank(reed, 0.98, 0.92, 0.54)
            val directBrass = hornBpf.processBandPass(reed) * 0.30
            return (horn + directBrass) * 0.88
        }
    }
}
