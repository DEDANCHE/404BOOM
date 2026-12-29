package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

enum class FmAlgorithm(val label: String) {
    SERIAL_3_2_1("3->2->1 Serial"),     // Cascaded FM for metallic bells, snares, clangs, zap kicks
    PARALLEL_23_1("(2+3)->1 Dual"),     // Dual-ratio modulator strike for woodblocks, cowbells, mallets
    DUAL_CARRIER_1_2("3->2 + 1 Body"),  // Clean fundamental body on Op1 + FM harmonic burst on Op2
    Y_BRANCH_3_TO_12("3 -> (1 + 2)"),   // Shared Op3 modulator driving Op1 sub body + Op2 metallic top
    RING_MOD_12_3("PM Body + 1*2 Ring"), // Legacy ID: Op1 body plus an Op1*Op2 ring layer, colored by Op3.
    DUAL_STACK_43_21("4->3 + 2->1 Dual Stack"), // Two independent FM pairs (Amapiano log drums, layered kicks/stabs)
    PARALLEL_4_CARRIER("1+2+3+4 Additive"),     // Four parallel carriers for organs, bells, and clean FM chords
    CROSS_FB_METAL("3<->2 Cross-FB")            // Cross-coupled Op2/Op3 feedback for abrasive metal & snares
}

enum class FmOperatorWaveform(val label: String) {
    SINE("Sine"),
    HALF_SINE("Half-Sine (TX)"),
    ABS_SINE("Abs-Sine (TX)"),
    FEEDBACK_SAW("Saw Stack (TX)"),
    QUARTER_SINE("Quarter-Sine (TX)"),
    DOUBLE_SINE("Double-Sine (TX)"),
    FOLDED_SINE("Folded Sine (WC)")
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
    ANY("Any FM Style (Wildcard)", "Any FM", "Surprise cross-style FM percussion roll"),
    AMBIENT_BELL("Crystalline Bell & Glass", "Glass FM", "Pure inharmonic FM bells, glass shakers, dark ghosts & ride cymbals"),
    DANCEHALL_90S("90s Dancehall Digital FM", "90s Dancehall", "TX81Z bashment bass kicks, FM laser zaps, timbale rims & cabasa"),
    DIGITONE_CLUB("Digitone / Elektron Club", "Digitone", "Punchy FM kicks, tight ghost snares, cabasa shakers & metallic cymbals"),
    DX_80S_ELECTRO("DX7 80s Electro", "DX Electro", "Classic 80s FM drums, digital ghosts, cabasa shakers & 80s crashes"),
    EFM_MINIMAL("Machinedrum / EFM Minimal", "EFM Minimal", "Surgical minimal FM kicks, crisp micro-rims, rubbery pitch-mod toms & tight hats"),
    FS1R_FORMANT("FS1R / Formant FM", "Formant FM", "Vocal formant-swept FM kicks, talking snares, hollow formant rims & airy shakers"),
    GABBER_DIST_FM("Gabber / Hardcore FM", "Gabber FM", "Clipped crunch FM kicks, screech clangs, harsh snares & trash hats"),
    INDUSTRIAL_CLANG("Industrial Warehouse FM", "Industrial", "Hard distorted FM kicks, grit ghosts, pipe clangs & china trash"),
    LIQUID_DNB("Liquid DnB FM Breaks", "DnB FM", "Fast tight FM kicks, break ghosts, cabasa shakers & ride cymbals"),
    LOFI_TX81Z("Lo-Fi TX81Z / 12-Bit FM", "TX Lo-Fi", "Dusty 12-bit TX81Z kicks, warm tape ghosts, cabasa & mellow chimes"),
    VOLCA_METALLIC("Volca Drum Resonator", "Volca FM", "Waveguide-like inharmonic rims, agogo perc, grit shakers & china trash"),
    WEST_COAST_FM("Buchla / West Coast FM", "Buchla FM", "Complex-oscillator wavefolded kicks, LPG woody bongos, metallic strikes & resonant clacks"),
    NEW_JACK_SWING("New Jack Swing", "New Jack", "Knocking kicks, wide digital claps & swung metallic hats"),
    UK_GARAGE("UK Garage / 2-Step", "UK Garage", "Short kicks, glass rims & clipped ghost snares"),
    DUB_TECHNO("Dub Techno", "Dub Techno", "Deep round kicks, muted metal & slowly closing toms"),
    AMAPIANO_LOG("Amapiano / Log Drum", "Amapiano", "Tuned log drums, soft kicks & bright sand shakers"),
    IDM_GLITCH("IDM / Glitch / Braindance", "IDM FM", "Surgical micro-clicks, inharmonic ratios & rapid pitch mod"),
    HYPERPOP("Hyperpop / PC Music", "HyperFM", "Plastic metallic snares, ultra-bright kicks & glassy zaps"),
    FOOTWORK_JUKE("Footwork / Juke 160", "Juke FM", "Tight 160 BPM kicks, hollow FM toms, sharp cowbells & clipped hats")
}

data class FmDrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val carrierHz: Float = 120f,
    val decayMs: Float = 180f,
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
    val snareWireGain: Float? = null,
    val referenceBalanced: Boolean = false,
    val modPitchSweepSemi: Float = 0f,  // -36..+48 semitones independent modulator ratio-glide
    val formantMix: Float = 0f,          // 0..1 parallel dual-formant vowel bank (FS1R)
    val vactrolLpg: Float = 0f           // 0..1 Buchla / West Coast vactrol low-pass gate
) {
    val refined: Boolean get() = renderVersion == FmDrumSynth.REFINED_VERSION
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
    const val REFINED_VERSION = 1

    fun resolveGenre(genre: FmDrumGenre, random: Random = Random.Default): FmDrumGenre {
        if (genre != FmDrumGenre.ANY) return genre
        return CuratedGenreSets.fm.random(random)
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

    fun generateLegacyFmKit(
        genre: FmDrumGenre, rootNote: Int, scale: MusicalScale, random: Random, checkCancelled: () -> Unit
    ): List<KitPad> = FmKitGenerator.generateRandomFmKit(
        genre, rootNote, scale, random, emptySet(), renderVersion = 0, checkCancelled = checkCancelled
    )
}
