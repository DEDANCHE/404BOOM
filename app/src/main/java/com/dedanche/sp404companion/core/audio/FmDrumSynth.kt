package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class FmAlgorithm(val label: String) {
    SERIAL_3_2_1("3->2->1 Serial"),     // Cascaded FM for metallic bells, snares, clangs, zap kicks
    PARALLEL_23_1("(2+3)->1 Dual"),     // Dual-ratio modulator strike for woodblocks, cowbells, mallets
    DUAL_CARRIER_1_2("3->2 + 1 Body"),  // Clean fundamental body on Op1 + FM harmonic burst on Op2
    Y_BRANCH_3_TO_12("3 -> (1 + 2)"),   // Shared Op3 modulator driving Op1 sub body + Op2 metallic top
    RING_MOD_12_3("PM Body + 1*2 Ring") // Legacy ID: Op1 body plus an Op1*Op2 ring layer, colored by Op3.
}

enum class FmOperatorWaveform(val label: String) {
    SINE("Sine"),
    HALF_SINE("Half-Sine (TX)"),
    ABS_SINE("Abs-Sine (TX)"),
    FEEDBACK_SAW("Saw Stack (TX)")
}

/** The level at the end of the operator decay, relative to its attack peak. */
data class FmOperatorShape(
    val waveform: FmOperatorWaveform,
    val attackMs: Float = 0f,
    val endLevel: Float = 0f
)

enum class FmDrumGenre(
    val label: String,
    val shortLabel: String = label,
    val tagline: String = ""
) {
    SHATTA("Shatta FM", "Shatta", "Deep punch and short digital percussion"),
    BELE("Bèlè FM", "Bèlè", "FM tanbou and tibwa"),
    GWO_KA("Gwo Ka FM", "Gwo Ka", "FM boula, makè and chacha"),
    ANY("Any FM Style (Wildcard)", "Any FM", "Surprise cross-style FM percussion roll"),
    AFRO_LOG_FM("Afro & Amapiano Log FM", "Afro Log FM", "Woody hollow TX log kicks, talking drum pitch bends, shakers & rim clacks"),
    AMBIENT_BELL("Crystalline Bell & Glass", "Glass FM", "Pure inharmonic FM bells, glass shakers, dark ghosts & ride cymbals"),
    DANCEHALL_90S("90s Dancehall Digital FM", "90s Dancehall", "TX81Z bashment bass kicks, FM laser zaps, timbale rims & cabasa"),
    DIGITONE_CLUB("Digitone / Elektron Club", "Digitone", "Punchy FM kicks, tight ghost snares, cabasa shakers & metallic cymbals"),
    DUB_TECHNO_STAB("Dub Techno Percussion FM", "Dub FM", "Deep sub-FM kicks, dark ghost snares, talk perc & ride cymbals"),
    DX_80S_ELECTRO("DX7 / RX5 80s Electro", "DX Electro", "Classic 80s FM drums, digital ghosts, cabasa shakers & 80s crashes"),
    GABBER_DIST_FM("Gabber / Hardcore FM", "Gabber FM", "Clipped crunch FM kicks, screech clangs, harsh snares & trash hats"),
    GLITCH_IDM("Glitch & Micro-FM", "Glitch FM", "Laser zaps, break ghosts, bit shakers & high-index FM crashes"),
    HYPER_ZAP("Hyperpop / Laser FM", "Hyper FM", "Extreme pitch-drop zaps, zap ghosts, laser shakers & hyper crashes"),
    INDUSTRIAL_CLANG("Industrial Warehouse FM", "Industrial", "Hard distorted FM kicks, grit ghosts, pipe clangs & china trash"),
    LIQUID_DNB("Liquid DnB FM Breaks", "DnB FM", "Fast tight FM kicks, break ghosts, cabasa shakers & ride cymbals"),
    LOFI_TX81Z("Lo-Fi TX81Z / 12-Bit FM", "TX Lo-Fi", "Dusty 12-bit TX81Z kicks, warm tape ghosts, cabasa & mellow chimes"),
    PC98_ARCADE_FM("PC-98 / OPN2 Arcade", "PC-98 FM", "Punchy YM2608 arcade drums, digital ghosts, bit shakers & syn toms"),
    SY77_GARAGE("SY77 / UKG 2-Step FM", "UKG FM", "Tight skippy FM kicks, crisp 2-step rims, glass claps & pedal hats"),
    TRANCE_PSY_FM("Psy & Acid Zap FM", "Psy FM", "Resonant squelch kicks, extreme laser zaps, sci-fi rims & metallic sweeps"),
    VOLCA_METALLIC("Volca Drum Resonator", "Volca FM", "Waveguide-like inharmonic rims, agogo perc, grit shakers & china trash")
}

data class FmDrumPatch(
    val voice: DrumVoice,
    val carrierHz: Float,
    val decayMs: Float,
    val algorithm: FmAlgorithm = FmAlgorithm.SERIAL_3_2_1,
    val mod1Ratio: Float = 1.414f,
    val mod1Index: Float = 2.2f,
    val mod1DecayMs: Float = 45f,
    val mod2Ratio: Float = 3.50f,
    val mod2Index: Float = 1.1f,
    val mod2DecayMs: Float = 22f,
    val feedback: Float = 0.15f,         // 0.0..1.0 Op3 self-feedback (2-sample DX7 averaged)
    val pitchSweepSemi: Float = 0f,      // -24..+42 semitones carrier pitch envelope
    val pitchDecayMs: Float = 20f,
    val noiseMix: Float = 0f,            // 0.0..1.0 filtered noise burst blend
    val noiseDecayMs: Float = 0f,
    val noiseHpHz: Float = 2200f,
    val toneHz: Float = 9500f,
    val resonance: Float = 1.0f,
    val drive: Float = 0.15f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.6f,
    val transientPunch: Float = 0.15f,
    val level: Float = 0.85f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val phaseStartDeg: Float = 0f,       // 0..360 degrees initial carrier phase
    val filterEnvSemi: Float = 0f,       // -36..+48 semitones resonant filter sweep
    val filterDecayMs: Float = 60f,
    val chordSemitones: List<Int> = emptyList(), // Optional stacked chord intervals (e.g. [0, 3, 7, 10])
    val fbDecayMs: Float = 38f,
    val modAttackMs: Float = 0f,
    val seed: Int = 404,
    val op4Ratio: Float = 5.14f,
    val op4Index: Float = 0f,
    val op4DecayMs: Float = 18f,
    val operatorWaveform: FmOperatorWaveform = FmOperatorWaveform.SINE,
    val mod1FixedHz: Float = 0f,
    val mod2FixedHz: Float = 0f,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val opDetuneCents: Float = 0f,       // 0..35 cents Yamaha OPN2/DX7 DT1 operator micro-detune
    val transientIndexBoost: Float = 0f,
    val renderVersion: Int = 0,
    val filterStages: Int = 0,
    val operator1: FmOperatorShape? = null,
    val operator2: FmOperatorShape? = null,
    val operator3: FmOperatorShape? = null,
    val operator4: FmOperatorShape? = null,
    val op4FixedHz: Float = 0f,
    val ghost: Boolean = false,
    val metalSeed: Int = 0,
    val metalBaseHz: Float = 0f,
    val snareShellGain: Float? = null,
    val snareWireGain: Float? = null
) {
    internal val refined: Boolean get() = renderVersion == FmDrumSynth.REFINED_VERSION
}

/**
 * Hardware-Modeled 4-Operator `[FM]` Percussion Synthesizer (DX7 / TX81Z / OPN2 / Elektron Digitone).
 *
 * - Band-limited TX81Z operator waveforms (`SINE`, DC-balanced cusp-smoothed `HALF_SINE`/`ABS_SINE`, Chebyshev 6-harmonic `FEEDBACK_SAW`).
 * - Authentic DX7 2-sample averaged Op3 feedback (up to 1.60 rad) with continuous Carson-rule Nyquist index limiting.
 * - Dual-stage Digitone percussion envelopes (fast 4.5 ms transient knock + 3.2 ms kick beater pitch whip).
 * - Yamaha OPN2/DX7 `DT1` operator micro-detune (`opDetuneCents`) for living bells, toms, and stabs.
 * - Dual-stage 24 dB/oct OTA-saturated resonant filter, 6-oscillator cross-FM Chladni bronze hats,
 *   2-mode Bessel snare shell + dual-band snare wires, and delay-compensated Volca resonator comb on rims/cowbells.
 */
object FmDrumSynth {
    const val SAMPLE_RATE = 48000
    internal const val REFINED_VERSION = 1

    fun resolveGenre(genre: FmDrumGenre, random: Random = Random.Default): FmDrumGenre {
        if (genre != FmDrumGenre.ANY) return genre
        val candidates = FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    fun randomPatch(
        voice: DrumVoice,
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): FmDrumPatch = FmKitGenerator.randomPatch(voice, genre, rootNote, scale, random)

    fun render(patch: FmDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        FmVoiceRenderer.render(patch, velocity, checkCancelled)

    fun generateRandomFmKit(
        genre: FmDrumGenre = FmDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = FmKitGenerator.generateRandomFmKit(
        genre = genre,
        rootNote = rootNote,
        scale = scale,
        random = random,
        activePadIndices = activePadIndices,
        checkCancelled = checkCancelled
    )

    internal fun generateLegacyFmKit(
        genre: FmDrumGenre, rootNote: Int, scale: MusicalScale, random: Random, checkCancelled: () -> Unit
    ): List<KitPad> = FmKitGenerator.generateRandomFmKit(
        genre, rootNote, scale, random, emptySet(), renderVersion = 0, checkCancelled = checkCancelled
    )
}
