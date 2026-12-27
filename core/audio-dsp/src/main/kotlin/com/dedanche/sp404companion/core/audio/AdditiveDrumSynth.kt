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
 * 16 spectral additive genres plus the ANY wildcard.
 */
enum class AdditiveDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Additive Genre (Wildcard)", "Any ADD", "Picks a fresh spectral additive genre on each roll"),
    KAWAI_K5000("Kawai K5000 / Digital Additive", "K5000 ADD", "Icy 128-partial additive kicks, spectral formant snares, harmonic hats & K5000 chimes"),
    SYNTH_ORGAN_BASS("Harmonic Organ & Sub", "Organ Sub", "Drawbar-stacked sub kicks, organ percussion & mallet hits"),
    CHURCH_CARILLON("Cathedral Carillon & Bells", "Carillon", "True minor-3rd carillon bells, deep organ sub kicks & bronze crashes"),
    SYNCLAVIER_RESYN("NED Synclavier / Fairlight", "Synclavier", "12-bit 80s resynthesis kicks, snappy brass/wood attacks & selective partial decay"),
    GAMELAN_BRONZE("Gamelan & Balinese Bronze", "Gamelan", "Paired detuned bronze metallophones, deep kenong kicks, ceng-ceng cymbals & ombak shimmer"),
    WOOD_MALLET_SPEC("Marimba & Wood Bars", "Wood Bars", "Euler-Bernoulli hollow wood kicks, rosewood marimba, vibraphone & crisp woodblock rims"),
    CRYSTAL_GLASS("Crystal Glass & Ice", "Glass", "Pure harmonic partials, shimmering glass hits & bright hats"),
    VOCAL_FORMANT("Choir / Vowel Formant Perc", "Vocal Fmt", "Sweeping triple-formant vowels, spectral beatbox kicks, choir claps & airy breath"),
    KOTO_PLUCK_SPEC("Koto Pluck & Bamboo Spectral", "Koto Spec", "Plucked harmonic strings, formant bamboo clacks & airy brushed snares"),
    DUB_CHORD_PARTIAL("Dub Spectral Perc", "Dub Perc", "Formant-swept additive dub hits, warm rims & deep sub kicks"),
    COMB_TECHNO("Razor / Comb-Phaser Techno", "Comb Tech", "Animated comb-notched club kicks, frequency-shifted snares, phased hats & industrial clangs"),
    HANDPAN_STEEL("Steel Pan & Handpan", "Handpan", "Tuned 1:2:3 steel plate harmonics, soft mallet ding, hang bass & calypso shimmer"),
    KALIMBA_MBIRA("Kalimba & Mbira", "Kalimba", "Thumb strikes, plucked steel tines and a warm resonating box"),
    ANGKLUNG_BAMBOO("Angklung & Bamboo", "Angklung", "Paired bamboo tubes, hollow knocks and short rattling chords"),
    UDU_CLAY("Udu & Clay Drums", "Udu", "Deep air pulses, palm slaps and dry ceramic rim taps"),
    WATERPHONE("Waterphone & Metal", "Waterphone", "Struck rods, moving resonances and slowly blooming metal")
}

data class AdditiveDrumPatch(
    val voice: DrumVoice = DrumVoice.KICK,
    val fundamentalHz: Float = 120f,
    val decayMs: Float = 220f,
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
        val candidates = CuratedGenreSets.additive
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
