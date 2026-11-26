package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/**
 * Spectral distribution and partial behavior for the Additive Synthesis Engine.
 */
enum class AdditiveSpectralMode(val label: String) {
    HARMONIC_ORGAN("Harmonic Drawbar"),
    ODD_HOLLOW_SQUARE("Odd Hollow Square"),
    METALLIC_INHARMONIC("Stretched Inharmonic"),
    FORMANT_RESONANT("Spectral Formant"),
    COMB_PHASER("Animated Comb Notch"),
    CLUSTER_STACK("Unison Cluster")
}

/**
 * 16 distinct sound-design genres (+ ANY wildcard) for the Spectral Additive Engine.
 */
enum class AdditiveDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Additive Genre (Wildcard)", "Any ADD", "Picks a fresh spectral additive genre on each roll"),
    AMBIENT_SHIMMER("Ambient Harmonic Shimmer", "Shimmer", "Unison-detuned crystalline tails, slow partials & airy clicks"),
    BOOM_BAP("Boom-Bap 12-Bit Spectral", "Boom-Bap", "Warm 12-bit punchy kicks, dusty spectral snares, crisp hats & mellow chops"),
    CHURCH_CARILLON("Cathedral Carillon & Bells", "Carillon", "True minor-3rd carillon bells, deep organ sub kicks & bronze crashes"),
    CRYSTAL_GLASS("Crystal Glass & Ice", "Glass", "Pure harmonic partials, shimmering glass hits & bright hats"),
    DANCEHALL_90S("90s Dancehall Formant / Zap", "90s Dancehall", "Formant-swept yard sirens, hollow organ sub kicks & crisp 12-bit rims"),
    DRILL_BELL_DARK("Dark Drill Spectral Bell", "Drill Bell", "Minor inharmonic drill bells, sub-harmonic kicks & crisp snares"),
    DUB_CHORD_PARTIAL("Dub Spectral Perc", "Dub Perc", "Formant-swept additive dub hits, warm rims & deep sub kicks"),
    HOLLOW_CHIME("Hollow Odd-Harmonic Chime", "Hollow", "Odd-harmonic woody chimes, hollow clacks & tight claps"),
    IDM_PARTIAL_GLITCH("IDM Partial Glitch", "IDM Spec", "Extreme spectral stretch, comb-phased transients & micro-perc"),
    KOTO_PLUCK_SPEC("Koto Pluck & Bamboo Spectral", "Koto Spec", "Plucked harmonic strings, formant bamboo clacks & airy brushed snares"),
    LASER_SPECTRAL("Laser & Spectral Zap", "Laser", "Ultra-fast harmonic chirp kicks, laser zaps & comb hats"),
    METALLIC_GONG("Metallic Gong & Bronze", "Gong", "Stretched inharmonic partials, bronze resonance & dark chimes"),
    PLASMA_FM_HYBRID("Plasma & Comb-Phased Hybrid", "Plasma", "Aggressive phase-coupled partials, comb-swept snares & acid zaps"),
    SUB_PHONK_COWBELL("Phonk Spectral Cowbell & 808", "Phonk ADD", "Saturated hollow cowbells, gritty 12-bit snares & distorted sub kicks"),
    SYNTH_ORGAN_BASS("Harmonic Organ & Sub", "Organ Sub", "Drawbar-stacked sub kicks, organ percussion & mallet hits"),
    TRAP("Trap & Sub Spectral", "Trap", "Deep sub-harmonic kicks, tight snapping snares, razor hats & dark trap bells"),
    VINTAGE_SOLINA_ENSEMBLE("Solina Choir & Ensemble Spec", "Solina Spec", "Unison-detuned choir clusters, formant sweeps & warm ensemble perc"),
    WAREHOUSE_CLANK("Warehouse Steel Clank", "Clank", "Wavefolded spectral steel, industrial kicks & comb clangs"),
    SHATTA("Shatta Spectral", "Shatta"),
    BELE("Bèlè Spectral", "Bèlè"),
    GWO_KA("Gwo Ka Spectral", "Gwo Ka")
}

data class AdditiveDrumPatch(
    val voice: DrumVoice,
    val fundamentalHz: Float,
    val decayMs: Float,
    val spectralMode: AdditiveSpectralMode = AdditiveSpectralMode.HARMONIC_ORGAN,
    val partialCount: Int = 18,
    val harmonicStretch: Float = 0.0f,
    val oddEvenBalance: Float = 0.0f,
    val spectralTilt: Float = 0.55f,
    val highPartialDecayExp: Float = 1.35f,
    val formantCenter: Float = 4.0f,
    val formantDepth: Float = 0.0f,
    val formantSweep: Float = 0.0f,
    val combRate: Float = 0.0f,
    val combDepth: Float = 0.0f,
    val spectralShiftHz: Float = 0.0f,
    val pitchSweepSemi: Float = 0.0f,
    val pitchDecayMs: Float = 25.0f,
    val noiseMix: Float = 0.10f,
    val noiseDecayMs: Float = 45.0f,
    val noiseHpHz: Float = 1800.0f,
    val toneHz: Float = 12000.0f,
    val resonance: Float = 1.0f,
    val drive: Float = 0.15f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val attackMs: Float = 0.8f,
    val transientPunch: Float = 0.15f,
    val level: Float = 0.88f,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val articulation: VoiceArticulation = VoiceArticulation.STANDARD,
    val seed: Int = 1,
    val partialBloomMs: Float = 0f,
    val phaseCoupling: Float = 0f,
    val malletHardness: Float = 0.55f
)

/**
 * Pure Kotlin Physical & Spectral Additive Drum & Percussion Synthesizer (`[ADD]`).
 *
 * Synthesizes 4..24 voice-aware acoustic eigenmodes per pad:
 * - **Voice-Aware Eigenmode Spectra**: Church/Drill minor-3rd bronze bell partials (`1.0, 1.189, 1.498, 2.0...`),
 *   Chladni circular bronze plate cymbal/gong modes, 2D Bessel drumhead ratios, Euler–Bernoulli hollow wooden
 *   bars blended with odd pipe harmonics, Hammond drawbar weights, and thermally drifting unison clusters.
 * - **Nonlinear Gong/Cymbal Bloom (`partialBloomMs`)**: Models delayed upper-partial energy transfer
 *   so bronze gongs, crash cymbals, and ambient crystals bloom organically after impact.
 * - **Cross-Mode Phase Coupling (`phaseCoupling`)**: Low modes subtly phase-modulate upper modes for
 *   shimmering metallic sizzle and bronze turbulence instead of sterile static sines.
 * - **Dual-Peak Acoustic Formants (`FORMANT_RESONANT`) & Sharp Resonant Comb Phaser (`COMB_PHASER`)**.
 * - **Acoustic Mallet / Beater Strike Exciter (`malletHardness`) & Sympathetic Snare-Wire Dual-Band Noise**.
 * - **Smooth 48 kHz Pitch-Chirp Control** with oversampled `PostChainProcessor` and `FloatRenderCapture`.
 */
object AdditiveDrumSynth {
    fun resolveGenre(genre: AdditiveDrumGenre, random: Random = Random.Default): AdditiveDrumGenre {
        if (genre != AdditiveDrumGenre.ANY) return genre
        val candidates = AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    fun render(patch: AdditiveDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        AdditiveVoiceRenderer.render(patch, velocity, checkCancelled)

    fun randomPatch(
        voice: DrumVoice,
        genre: AdditiveDrumGenre = AdditiveDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): AdditiveDrumPatch = AdditiveKitGenerator.randomPatch(voice, genre, rootNote, scale, random)

    fun generateRandomAdditiveKit(
        genre: AdditiveDrumGenre = AdditiveDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = AdditiveKitGenerator.generateRandomAdditiveKit(
        genre = genre,
        rootNote = rootNote,
        scale = scale,
        random = random,
        activePadIndices = activePadIndices,
        checkCancelled = checkCancelled
    )
}
