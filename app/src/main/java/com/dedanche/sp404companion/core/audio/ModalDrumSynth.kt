package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class ModalGeometry(val label: String, val ratios: DoubleArray) {
    MEMBRANE_CIRCULAR(
        "Circular Membrane",
        doubleArrayOf(1.000, 1.594, 2.136, 2.296, 2.653, 2.918, 3.155, 3.500, 3.600, 4.060, 4.154, 4.602)
    ),
    BAR_MARIMBA(
        "Struck Wood Bar",
        doubleArrayOf(1.000, 2.756, 5.404, 8.933, 13.340, 18.640, 24.820, 31.880, 39.830, 48.660, 58.370, 68.970)
    ),
    PLATE_METAL(
        "Metallic Plate/Pan",
        doubleArrayOf(1.000, 1.414, 1.879, 2.414, 3.172, 4.195, 4.862, 5.618, 6.440, 7.310, 8.240, 9.280)
    ),
    TUBE_HOLLOW(
        "Hollow Log / Pipe",
        doubleArrayOf(1.000, 1.500, 2.000, 2.756, 3.000, 4.133, 5.000, 5.404, 6.798, 7.500, 8.933, 10.200)
    ),
    BELL_BRONZE(
        "Bronze Bell / Gong",
        doubleArrayOf(1.000, 1.500, 2.000, 2.400, 3.000, 4.200, 5.400, 6.800, 8.200, 9.800, 11.500, 13.400)
    )
}

enum class ModalExciter(val label: String) {
    MALLET_IMPULSE("Mallet Strike"),
    BRUSH_BURST("Brush / Wire Burst"),
    PLUCK_WAVEGUIDE("Karplus-Strong Waveguide"),
    BOW_FRICTION("Bowed / Friction Swell")
}

enum class ModalDrumGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    ANY("Any Modal Style (Wildcard)", "Any Modal", "Surprise cross-culture physical modeling roll"),
    ACOUSTIC_JAZZ_KIT("Acoustic Jazz Brush & Maple", "Jazz Brush", "Warm calfskin kick, wire brush swirls, ride pings & woody rims"),
    AFRO_TALKING("Afro Talking Drum & Djembe", "Afro Modal", "Pitch-bending talking drum, djembe ghosts, shekere & cymbal wash"),
    AMAPIANO_LOG("Amapiano Log & Perc", "Amapiano", "Woody hollow log drums, log ghosts, caxixi shakers & log splashes"),
    BAILE_ATABAQUE("Baile Atabaque & Cuica", "Baile Modal", "Chesty atabaque drum, caixa ghosts, ganza shakers & surdo toms"),
    BOOM_BAP("Boom-Bap 12-Bit Modal", "Boom-Bap", "Dusty 12-bit felt kicks, crisp maple snares, brushed hats & wood rims"),
    CARIBBEAN_STEEL("Caribbean Steel Pan", "Steel Pan", "Steel-pan resonators, timbale ghosts, caxixi & splash pans"),
    CELTIC_BODHRAN("Celtic Bodhran & Frame", "Bodhran", "Skin frame drum bends, tipper bounce rolls, bone clacks & silver spoons"),
    CRYSTAL_GLASS_BOW("Crystal Marimba & Bowed Glass", "Bowed Glass", "Sustained bowed bar swells, glass marimba taps, temple chimes & soft felt"),
    DANCEHALL_90S("90s Dancehall / Timbale", "90s Dancehall", "Crackling timbales, bongo/conga riddim shells, cabasa & 12-bit rims"),
    DUB_ROOTS("Dub & Nyabinghi", "Dub Modal", "Deep acoustic kick, brush ghosts, nyabinghi toms & warm rides"),
    GAMELAN_BRONZE("Gamelan & Bronze Gong", "Gamelan", "Shimmering bronze gongs, kecer shakers, kendang toms & kempul crashes"),
    INDUSTRIAL_PIPE("Industrial Pipe & Anvil", "Pipe/Anvil", "Metallic waveguide pipes, metal rattles, spring toms & anvil crashes"),
    JAPANESE_TAIKO("Japanese Taiko & Rim", "Taiko", "Thunderous odaiko membrane, shimedaiko, suzu rattles & chappa cymbals"),
    LATIN_TIMBALES("Latin Timbales, Bongos & Clave", "Latin Perc", "Cracking brass timbales, bongo machos, clave blocks & guiro shakers"),
    MINIMAL_GLITCH_PHYS("Micro-Physical Waveguide Glitch", "Micro Phys", "Plucked Karplus-Strong micro-pings, damped springs & dry click hats"),
    NEO_SOUL_WOOD("Neo-Soul Organic Wood", "Neo-Soul", "Dampened felt kick, dry maple brush ghosts, maple toms & warm rides"),
    TABLA_INDIAN("Tabla & Dholak", "Tabla", "Pitched bayan/dayan tabla bends, dholak toms, ghungroo & manjira"),
    TRAP("Trap & Dark 808 Modal", "Trap", "Punchy sub-locked kicks, tight snapping snares, metallic hats & dark bells"),
    BELE("Bèlè Martinique", "Bèlè", "Tanbou and tibwa"),
    GWO_KA("Gwo Ka Guadeloupe", "Gwo Ka", "Boula, makè and chacha"),
    SHATTA("Shatta Martinique", "Shatta", "Deep modal kicks, dry claps and sharp percussion")
}

data class ModalDrumPatch(
    val voice: DrumVoice,
    val fundamentalHz: Float,
    val decayMs: Float,
    val geometry: ModalGeometry = ModalGeometry.MEMBRANE_CIRCULAR,
    val exciter: ModalExciter = ModalExciter.MALLET_IMPULSE,
    val resonanceQ: Float = 28f,          // 3..140 modal Q scaling factor
    val damping: Float = 0.45f,           // 0..1 high-mode decay damping
    val malletHardness: Float = 0.55f,    // 0..1 strike pulse sharpness (0 = soft felt, 1 = hard wood/metal)
    val pitchBendSemi: Float = 0f,        // -18..+24 semitones tension pitch bend (tabla / talking drum / cuica)
    val pitchBendMs: Float = 45f,
    val pitchBendUp: Boolean = false,     // false = downward drop, true = upward tension squeeze
    val wireMix: Float = 0f,              // 0..1 sympathetic snare wire / brush rattle blend
    val wireDecayMs: Float = 110f,
    val wireHpHz: Float = 2400f,
    val waveguideMix: Float = 0f,         // 0..1 Karplus-Strong fractional delay string/tube resonance
    val waveguideFeedback: Float = 0.965f,// 0.75..0.997 loop sustain
    val waveguideDamp: Float = 0.35f,     // 0.02..0.92 loop lowpass damping
    val stiffness: Float = 0.015f,        // 0..0.15 dispersion stiffness stretching upper partials
    val shellRoomMix: Float = 0.14f,      // 0..0.5 2-tap acoustic shell early reflections
    val toneHz: Float = 11000f,
    val drive: Float = 0.14f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.5f,
    val transientPunch: Float = 0.20f,
    val level: Float = 0.85f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val seed: Int = 404,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val strikePosition: Float = 0.28f,
    val caribbeanChacha: Boolean = false,
    val caribbeanCavity: Boolean = false
)
object ModalDrumSynth {
    const val SAMPLE_RATE = 48000

    fun resolveGenre(genre: ModalDrumGenre, random: Random = Random.Default): ModalDrumGenre {
        if (genre != ModalDrumGenre.ANY) return genre
        val candidates = ModalDrumGenre.entries.filter { it != ModalDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Renders a physical-modeling modal resonator + Karplus-Strong waveguide percussion patch
     * at adaptive 2x/4x internal rate and decimates to 48 kHz.
     */
    fun render(patch: ModalDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        ModalVoiceRenderer.render(patch, velocity, checkCancelled)

    internal fun renderAfrican(
        patch: ModalDrumPatch,
        velocity: Int,
        checkCancelled: () -> Unit,
        config: AfricanRenderConfig
    ): ShortArray = AfricanModalRenderer.render(patch, velocity, checkCancelled, config)

    fun randomPatch(
        voice: DrumVoice,
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): ModalDrumPatch = ModalKitGenerator.randomPatch(voice, genre, rootNote, scale, random)

    fun generateRandomModalKit(
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = ModalKitGenerator.generateRandomModalKit(
        genre = genre,
        rootNote = rootNote,
        scale = scale,
        random = random,
        activePadIndices = activePadIndices,
        checkCancelled = checkCancelled
    )
}
