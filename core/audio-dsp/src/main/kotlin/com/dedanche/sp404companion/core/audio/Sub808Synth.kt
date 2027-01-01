package com.dedanche.sp404companion.core.audio

import kotlin.math.*
import kotlin.random.Random

data class Sub808Patch(
    val rootNote: Int = 36, // MIDI note: 36 is C2 (~65.4 Hz), 24 is C1 (~32.7 Hz)
    val tuneCents: Float = 0f, // -50 to +50 cents
    val attackMs: Float = 4f, // 0.5ms to 500ms
    val decayMs: Float = 900f, // 50ms to 3000ms
    val sustainLevel: Float = 0.65f, // 0.0 to 1.0
    val releaseMs: Float = 150f, // 10ms to 1000ms
    val punchSemi: Float = 12f, // -24 to +24 semitones initial scoop/drop
    val punchDecayMs: Float = 25f, // 2ms to 150ms
    val drive: Float = 0.2f, // 0.0 to 1.0 (tube / soft saturation)
    val toneHz: Float = 2800f, // 150Hz to 12000Hz (Low-pass cutoff)
    val subOsc: Float = 0f, // 0.0 to 1.0 (Sub-octave -1 oct blend)
    val secondHarmonic: Float = 0.15f, // 0.0 to 1.0 (2nd harmonic / octave up blend)
    val velocitySens: Float = 0.5f, // 0.0 to 1.0
    val level: Float = 0.85f, // 0.0 to 1.0
    val filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val resonance: Float = 1.0f,
    val glideMs: Float = 0f, // 0 to 300ms portamento glide
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val transientPunch: Float = 0f, // -1.0 to +1.0 attack punch multiplier
    val subProtect: Boolean = true, // Crossover sub protection (< 90Hz clean)
    val clickType: Sub808Click = Sub808Click.NONE,
    val clickLevel: Float = 0f, // 0.0 to 1.0
    val thirdHarmonic: Float = 0f, // 0.0 to 1.0 (3rd harmonic / 5th blend)
    val glideCurve: GlideCurve = GlideCurve.EXPONENTIAL,
    val sustainPunch: Float = 0f, // -1.0 to +1.0 body sustain shaping
    val glideFromNote: Int? = null, // null has no fixed origin; callers may supply an audition origin
    val phaseStartDeg: Float = 0f, // 0 to 360 degrees initial phase (90° = instant peak displacement)
    val lfoRate: Float = 0f, // 0 to 10 Hz pitch modulation
    val lfoDepth: Float = 0f, // 0.0 to 1.0 modulation depth
    val noiseGrit: Float = 0f, // 0.0 to 1.0 analog noise & tape texture
    val detuneCents: Float = 0f, // 0 to 40 cents Reese unison oscillator detune
    val filterEnvSemi: Float = 0f, // -24 to +36 semitones transient filter sweep
    val subHarmonicShape: Float = 0f, // 0 to 1 warm saturated sub-octave presence for small speakers
    val filterDecayMs: Float = 65f, // 4 to 600ms independent filter envelope decay
    val waveShapeMix: Float = 0f, // 0 = Sine, 0.5 = PolyBLEP Tri, 1.0 = PolyBLEP Saw
    val genre: Sub808Genre? = null,
    val tempoBpm: Float = 128f,
    val ladderFilter: Boolean = false,
    val accent: Float = 0f,
    val organDrawbars: Boolean = false // UKG M1/B3 percussive organ drawbar harmonic stack
)

object Sub808Synth {
    const val MIN_NOTE = 12
    const val MAX_NOTE = 84
    const val SAMPLE_RATE = 48000
    internal const val RENDER_VERSION = 1
    private val offlineRate get() = OfflineRenderRate.current
    private val previewCache = Sub808PreviewCache()

    /** Fit the complete layout by whole octaves, preserving the requested key. */
    fun fitRoot(rootNote: Int, maximumOffset: Int): Int {
        val pitchClass = Math.floorMod(rootNote, 12)
        val maximumRoot = MAX_NOTE - maximumOffset
        return when {
            rootNote < MIN_NOTE -> MIN_NOTE + pitchClass
            rootNote > maximumRoot -> maximumRoot - Math.floorMod(maximumRoot - pitchClass, 12)
            else -> rootNote
        }
    }

    private const val TWO_PI = 2 * PI

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun noteName(note: Int): String {
        val octave = (note / 12) - 1
        val semitone = (note % 12 + 12) % 12
        return "${NOTE_NAMES[semitone]}$octave"
    }

    fun noteToHz(note: Int, tuneCents: Float = 0f): Double {
        return 440.0 * 2.0.pow((note - 69.0 + tuneCents / 100.0) / 12.0)
    }

    fun midiToHz(note: Int): Double = noteToHz(note)

    fun resolveGenre(
        genre: Sub808Genre = Sub808Genre.ANY,
        random: Random = Random.Default
    ): Sub808Genre {
        if (genre != Sub808Genre.ANY) return genre
        val genres = CuratedGenreSets.sub808
        return genres[random.nextInt(genres.size)]
    }

    fun randomPatch(
        genre: Sub808Genre = Sub808Genre.ANY,
        rootNote: Int = 36,
        random: Random = Random.Default
    ): Sub808Patch = randomPatchInternal(genre, rootNote, random, applyExternalCalibration = true)

    internal fun randomPatchUncalibrated(
        genre: Sub808Genre,
        rootNote: Int,
        random: Random
    ): Sub808Patch = randomPatchInternal(genre, rootNote, random, applyExternalCalibration = false)

    private fun randomPatchInternal(
        genre: Sub808Genre,
        rootNote: Int,
        random: Random,
        applyExternalCalibration: Boolean
    ): Sub808Patch {
        val targetGenre = resolveGenre(genre, random)
        val note = fitRoot(rootNote, 0)

        val rawPatch = when (targetGenre) {
            Sub808Genre.TRAP_DRILL -> {
                val drive = random.nextDouble(0.65, 0.90).toFloat()
                val driveChar = if (random.nextBoolean()) DriveCharacter.WAVEFOLD else DriveCharacter.TUBE_ASYMMETRIC
                val punchSemi = random.nextDouble(12.0, 18.0).toFloat()
                val clickType = if (random.nextBoolean()) Sub808Click.TOP_KICK else Sub808Click.ANALOG_TICK
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.8, 2.5).toFloat(),
                    decayMs = random.nextDouble(1200.0, 2400.0).toFloat(),
                    sustainLevel = random.nextDouble(0.72, 0.92).toFloat(),
                    releaseMs = random.nextDouble(90.0, 160.0).toFloat(),
                    punchSemi = punchSemi,
                    punchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                    drive = drive,
                    driveCharacter = driveChar,
                    toneHz = random.nextDouble(3500.0, 7500.0).toFloat(),
                    resonance = random.nextDouble(1.0, 2.2).toFloat(),
                    subOsc = if (random.nextBoolean()) random.nextDouble(0.12, 0.32).toFloat() else 0.14f,
                    subHarmonicShape = random.nextDouble(0.25, 0.65).toFloat(),
                    secondHarmonic = random.nextDouble(0.25, 0.50).toFloat(),
                    thirdHarmonic = if (driveChar == DriveCharacter.WAVEFOLD) random.nextDouble(0.20, 0.45).toFloat() else 0.15f,
                    glideCurve = GlideCurve.S_CURVE,
                    glideMs = random.nextDouble(70.0, 150.0).toFloat(),
                    clickType = clickType,
                    clickLevel = random.nextDouble(0.18, 0.38).toFloat(),
                    phaseStartDeg = 0f,
                    transientPunch = random.nextDouble(0.25, 0.60).toFloat(),
                    sustainPunch = random.nextDouble(0.05, 0.30).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.BOOM_BAP -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(3.0, 12.0).toFloat(),
                    decayMs = random.nextDouble(600.0, 1100.0).toFloat(),
                    sustainLevel = random.nextDouble(0.55, 0.75).toFloat(),
                    releaseMs = random.nextDouble(100.0, 200.0).toFloat(),
                    punchSemi = random.nextDouble(4.0, 12.0).toFloat(),
                    punchDecayMs = random.nextDouble(20.0, 40.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.38).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(260.0, 600.0).toFloat(), // Warm, dark, acoustic low-pass
                    resonance = random.nextDouble(0.8, 1.4).toFloat(),
                    subOsc = random.nextDouble(0.35, 0.70).toFloat(), // Heavy foundational sub
                    secondHarmonic = random.nextDouble(0.08, 0.22).toFloat(),
                    thirdHarmonic = 0f,
                    subHarmonicShape = random.nextDouble(0.35, 0.75).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.12, 0.28).toFloat(),
                    phaseStartDeg = 0f,
                    transientPunch = random.nextDouble(-0.10, 0.25).toFloat(),
                    sustainPunch = random.nextDouble(0.10, 0.35).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.ELECTRO_808 -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.8, 2.2).toFloat(),
                    decayMs = random.nextDouble(1100.0, 2200.0).toFloat(),
                    sustainLevel = random.nextDouble(0.65, 0.85).toFloat(),
                    releaseMs = random.nextDouble(120.0, 220.0).toFloat(),
                    punchSemi = random.nextDouble(10.0, 16.0).toFloat(),
                    punchDecayMs = random.nextDouble(16.0, 28.0).toFloat(),
                    phaseStartDeg = 0f,
                    drive = random.nextDouble(0.08, 0.24).toFloat(),
                    driveCharacter = DriveCharacter.CLEAN,
                    toneHz = random.nextDouble(1600.0, 3600.0).toFloat(),
                    resonance = random.nextDouble(1.0, 1.8).toFloat(),
                    subHarmonicShape = random.nextDouble(0.12, 0.28).toFloat(),
                    secondHarmonic = random.nextDouble(0.10, 0.25).toFloat(),
                    thirdHarmonic = 0.05f,
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.15, 0.32).toFloat(),
                    transientPunch = random.nextDouble(0.15, 0.40).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.DETROIT_REESE -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(3.0, 14.0).toFloat(),
                    decayMs = random.nextDouble(1400.0, 2600.0).toFloat(),
                    sustainLevel = random.nextDouble(0.85, 0.96).toFloat(),
                    releaseMs = random.nextDouble(200.0, 380.0).toFloat(),
                    punchSemi = random.nextDouble(0.0, 6.0).toFloat(),
                    punchDecayMs = random.nextDouble(20.0, 45.0).toFloat(),
                    drive = random.nextDouble(0.42, 0.72).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(2400.0, 5500.0).toFloat(),
                    resonance = random.nextDouble(1.8, 3.8).toFloat(),
                    subOsc = random.nextDouble(0.20, 0.45).toFloat(),
                    secondHarmonic = random.nextDouble(0.35, 0.58).toFloat(),
                    thirdHarmonic = random.nextDouble(0.30, 0.52).toFloat(),
                    lfoRate = random.nextDouble(1.8, 4.0).toFloat(), // Raw analog Detroit Reese
                    lfoDepth = random.nextDouble(0.55, 0.85).toFloat(),
                    detuneCents = random.nextDouble(18.0, 32.0).toFloat(),
                    filterEnvSemi = random.nextDouble(10.0, 22.0).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(40.0, 100.0).toFloat(),
                    clickType = Sub808Click.NONE,
                    phaseStartDeg = 0f,
                    sustainPunch = random.nextDouble(0.20, 0.50).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.ACID_303 -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.8, 2.4).toFloat(),
                    decayMs = random.nextDouble(280.0, 560.0).toFloat(),
                    sustainLevel = random.nextDouble(0.20, 0.45).toFloat(),
                    releaseMs = random.nextDouble(55.0, 120.0).toFloat(),
                    punchSemi = random.nextDouble(4.0, 12.0).toFloat(),
                    punchDecayMs = random.nextDouble(16.0, 32.0).toFloat(),
                    drive = random.nextDouble(0.38, 0.68).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(360.0, 820.0).toFloat(),
                    resonance = random.nextDouble(3.4, 5.2).toFloat(),
                    filterEnvSemi = random.nextDouble(22.0, 34.0).toFloat(),
                    filterDecayMs = random.nextDouble(75.0, 145.0).toFloat(),
                    waveShapeMix = random.nextDouble(0.75, 1.0).toFloat(),
                    secondHarmonic = random.nextDouble(0.28, 0.48).toFloat(),
                    thirdHarmonic = random.nextDouble(0.22, 0.40).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(45.0, 85.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.15, 0.32).toFloat(),
                    transientPunch = random.nextDouble(0.25, 0.55).toFloat(),
                    accent = random.nextDouble(0.35, 0.72).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.DONK_BOUNCE -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.5, 1.4).toFloat(),
                    decayMs = random.nextDouble(210.0, 380.0).toFloat(),
                    sustainLevel = random.nextDouble(0.10, 0.25).toFloat(),
                    releaseMs = random.nextDouble(40.0, 85.0).toFloat(),
                    punchSemi = random.nextDouble(14.0, 22.0).toFloat(),
                    punchDecayMs = random.nextDouble(22.0, 42.0).toFloat(),
                    drive = random.nextDouble(0.32, 0.58).toFloat(),
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    toneHz = random.nextDouble(950.0, 2200.0).toFloat(),
                    resonance = random.nextDouble(2.4, 3.6).toFloat(),
                    filterEnvSemi = random.nextDouble(16.0, 24.0).toFloat(),
                    filterDecayMs = random.nextDouble(38.0, 68.0).toFloat(),
                    waveShapeMix = random.nextDouble(0.35, 0.65).toFloat(),
                    secondHarmonic = random.nextDouble(0.50, 0.72).toFloat(),
                    thirdHarmonic = random.nextDouble(0.28, 0.48).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.35, 0.60).toFloat(),
                    transientPunch = random.nextDouble(0.45, 0.78).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.PHONK_DRIFT -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.6, 2.0).toFloat(),
                    decayMs = random.nextDouble(800.0, 1600.0).toFloat(),
                    sustainLevel = random.nextDouble(0.78, 0.95).toFloat(),
                    releaseMs = random.nextDouble(80.0, 160.0).toFloat(),
                    punchSemi = random.nextDouble(15.0, 22.0).toFloat(),
                    punchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                    drive = random.nextDouble(0.75, 0.96).toFloat(), // Maximum overdriven wall of fuzz
                    driveCharacter = DriveCharacter.WAVEFOLD,
                    toneHz = random.nextDouble(3800.0, 8800.0).toFloat(),
                    resonance = random.nextDouble(1.2, 2.4).toFloat(),
                    secondHarmonic = random.nextDouble(0.35, 0.58).toFloat(),
                    thirdHarmonic = random.nextDouble(0.30, 0.50).toFloat(),
                    subOsc = random.nextDouble(0.15, 0.35).toFloat(),
                    subHarmonicShape = random.nextDouble(0.35, 0.65).toFloat(),
                    noiseGrit = random.nextDouble(0.15, 0.32).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.18, 0.36).toFloat(),
                    transientPunch = random.nextDouble(0.35, 0.70).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.DNB_ROLLER -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(2.0, 5.5).toFloat(),
                    decayMs = random.nextDouble(1400.0, 2600.0).toFloat(),
                    sustainLevel = random.nextDouble(0.85, 0.96).toFloat(),
                    releaseMs = random.nextDouble(160.0, 320.0).toFloat(),
                    punchSemi = random.nextDouble(3.0, 8.0).toFloat(),
                    punchDecayMs = random.nextDouble(16.0, 32.0).toFloat(),
                    drive = random.nextDouble(0.32, 0.55).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(1200.0, 3200.0).toFloat(),
                    resonance = random.nextDouble(2.0, 3.8).toFloat(),
                    subOsc = random.nextDouble(0.42, 0.72).toFloat(), // Dominant deep sub
                    secondHarmonic = random.nextDouble(0.20, 0.38).toFloat(),
                    thirdHarmonic = random.nextDouble(0.14, 0.30).toFloat(),
                    lfoRate = random.nextDouble(3.2, 6.2).toFloat(),
                    lfoDepth = random.nextDouble(0.20, 0.45).toFloat(),
                    detuneCents = random.nextDouble(10.0, 20.0).toFloat(),
                    filterEnvSemi = random.nextDouble(6.0, 14.0).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(50.0, 130.0).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.WEST_COAST -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(1.5, 4.5).toFloat(),
                    decayMs = random.nextDouble(1200.0, 2400.0).toFloat(),
                    sustainLevel = random.nextDouble(0.75, 0.90).toFloat(),
                    releaseMs = random.nextDouble(160.0, 280.0).toFloat(),
                    punchSemi = random.nextDouble(6.0, 14.0).toFloat(),
                    punchDecayMs = random.nextDouble(18.0, 30.0).toFloat(),
                    drive = random.nextDouble(0.12, 0.28).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(1100.0, 2600.0).toFloat(),
                    subOsc = random.nextDouble(0.28, 0.52).toFloat(),
                    subHarmonicShape = random.nextDouble(0.18, 0.38).toFloat(),
                    waveShapeMix = random.nextDouble(0.06, 0.18).toFloat(),
                    secondHarmonic = random.nextDouble(0.18, 0.35).toFloat(),
                    thirdHarmonic = 0.06f,
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.15, 0.30).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(85.0, 170.0).toFloat(), // Signature G-Funk slide
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.DUB_TECHNO -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(4.0, 10.0).toFloat(),
                    decayMs = random.nextDouble(1350.0, 2240.0).toFloat(),
                    sustainLevel = random.nextDouble(0.80, 0.94).toFloat(),
                    releaseMs = random.nextDouble(220.0, 420.0).toFloat(),
                    punchSemi = random.nextDouble(2.5, 6.0).toFloat(),
                    punchDecayMs = random.nextDouble(18.0, 34.0).toFloat(),
                    drive = random.nextDouble(0.06, 0.16).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(420.0, 920.0).toFloat(),
                    subOsc = random.nextDouble(0.45, 0.72).toFloat(),
                    secondHarmonic = random.nextDouble(0.08, 0.18).toFloat(),
                    thirdHarmonic = 0.02f,
                    clickLevel = random.nextDouble(0.02, 0.08).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.REGGATON_PERREO -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(1.0, 2.8).toFloat(),
                    decayMs = random.nextDouble(420.0, 680.0).toFloat(),
                    sustainLevel = random.nextDouble(0.62, 0.78).toFloat(),
                    releaseMs = random.nextDouble(85.0, 160.0).toFloat(),
                    punchSemi = random.nextDouble(9.0, 16.0).toFloat(),
                    punchDecayMs = random.nextDouble(16.0, 26.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.34).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(950.0, 1850.0).toFloat(),
                    subOsc = random.nextDouble(0.32, 0.56).toFloat(),
                    secondHarmonic = random.nextDouble(0.18, 0.34).toFloat(),
                    thirdHarmonic = random.nextDouble(0.05, 0.14).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.16, 0.28).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.BALTIMORE_CLUB -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.6, 1.8).toFloat(),
                    decayMs = random.nextDouble(310.0, 510.0).toFloat(),
                    sustainLevel = random.nextDouble(0.55, 0.72).toFloat(),
                    releaseMs = random.nextDouble(70.0, 130.0).toFloat(),
                    punchSemi = random.nextDouble(12.0, 21.0).toFloat(),
                    punchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                    drive = random.nextDouble(0.26, 0.46).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(1350.0, 2600.0).toFloat(),
                    subOsc = random.nextDouble(0.28, 0.50).toFloat(),
                    secondHarmonic = random.nextDouble(0.22, 0.40).toFloat(),
                    thirdHarmonic = random.nextDouble(0.08, 0.20).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.22, 0.38).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.AMAPIANO_LOG -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.8, 2.2).toFloat(),
                    decayMs = random.nextDouble(220.0, 480.0).toFloat(), // Percussive hollow wooden log bounce
                    sustainLevel = random.nextDouble(0.20, 0.42).toFloat(), // Low sustain for tight bounce
                    releaseMs = random.nextDouble(60.0, 120.0).toFloat(),
                    punchSemi = random.nextDouble(14.0, 22.0).toFloat(),
                    punchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                    drive = random.nextDouble(0.30, 0.55).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(650.0, 1400.0).toFloat(),
                    resonance = random.nextDouble(2.6, 4.8).toFloat(), // High resonance gives the hollow log drum sound
                    filterEnvSemi = random.nextDouble(16.0, 28.0).toFloat(),
                    secondHarmonic = random.nextDouble(0.40, 0.65).toFloat(),
                    thirdHarmonic = random.nextDouble(0.22, 0.42).toFloat(),
                    subOsc = 0.22f,
                    subHarmonicShape = random.nextDouble(0.35, 0.75).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.22, 0.42).toFloat(),
                    transientPunch = random.nextDouble(0.40, 0.75).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.UK_GARAGE -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(1.0, 3.5).toFloat(),
                    decayMs = random.nextDouble(320.0, 620.0).toFloat(), // Snappy 2-step bounce
                    sustainLevel = random.nextDouble(0.38, 0.60).toFloat(),
                    releaseMs = random.nextDouble(55.0, 110.0).toFloat(),
                    punchSemi = random.nextDouble(8.0, 16.0).toFloat(),
                    punchDecayMs = random.nextDouble(14.0, 24.0).toFloat(),
                    drive = random.nextDouble(0.20, 0.42).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(1200.0, 2800.0).toFloat(),
                    resonance = random.nextDouble(1.5, 2.6).toFloat(),
                    subOsc = random.nextDouble(0.15, 0.35).toFloat(),
                    secondHarmonic = random.nextDouble(0.30, 0.52).toFloat(),
                    thirdHarmonic = random.nextDouble(0.12, 0.26).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.15, 0.32).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true,
                    organDrawbars = true
                )
            }
            Sub808Genre.JERSEY_CLUB -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.5, 1.5).toFloat(),
                    decayMs = random.nextDouble(180.0, 360.0).toFloat(), // Staccato triplet kick bass
                    sustainLevel = random.nextDouble(0.12, 0.32).toFloat(), // Near zero sustain leaves room for fast triplets
                    releaseMs = random.nextDouble(40.0, 85.0).toFloat(),
                    punchSemi = random.nextDouble(16.0, 24.0).toFloat(),
                    punchDecayMs = random.nextDouble(8.0, 16.0).toFloat(),
                    drive = random.nextDouble(0.35, 0.62).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(2200.0, 4800.0).toFloat(),
                    secondHarmonic = random.nextDouble(0.20, 0.40).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.20, 0.38).toFloat(),
                    transientPunch = random.nextDouble(0.50, 0.82).toFloat(),
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.TECHNO_RUMBLE -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(4.0, 14.0).toFloat(),
                    decayMs = random.nextDouble(1400.0, 2800.0).toFloat(),
                    sustainLevel = random.nextDouble(0.80, 0.96).toFloat(),
                    releaseMs = random.nextDouble(250.0, 480.0).toFloat(),
                    punchSemi = random.nextDouble(2.0, 7.0).toFloat(),
                    punchDecayMs = random.nextDouble(24.0, 48.0).toFloat(),
                    drive = random.nextDouble(0.45, 0.78).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(260.0, 580.0).toFloat(), // Cavernous warehouse low-pass
                    resonance = random.nextDouble(2.2, 4.6).toFloat(),
                    subOsc = random.nextDouble(0.40, 0.75).toFloat(),
                    secondHarmonic = random.nextDouble(0.12, 0.28).toFloat(),
                    thirdHarmonic = random.nextDouble(0.10, 0.24).toFloat(),
                    lfoRate = random.nextDouble(1.5, 4.0).toFloat(),
                    lfoDepth = random.nextDouble(0.15, 0.35).toFloat(),
                    noiseGrit = random.nextDouble(0.25, 0.50).toFloat(),
                    sustainPunch = random.nextDouble(0.30, 0.65).toFloat(), // Pumping body
                    phaseStartDeg = 0f,
                    clickType = Sub808Click.NONE,
                    subProtect = true
                )
            }
            Sub808Genre.DUB_REGGAE -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(8.0, 22.0).toFloat(),
                    decayMs = random.nextDouble(1200.0, 2400.0).toFloat(),
                    sustainLevel = random.nextDouble(0.85, 0.98).toFloat(),
                    releaseMs = random.nextDouble(180.0, 340.0).toFloat(),
                    punchSemi = random.nextDouble(0.0, 4.0).toFloat(),
                    punchDecayMs = random.nextDouble(28.0, 55.0).toFloat(),
                    drive = random.nextDouble(0.10, 0.26).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(190.0, 380.0).toFloat(), // Super deep, round sub foundation
                    resonance = random.nextDouble(0.8, 1.4).toFloat(),
                    subOsc = random.nextDouble(0.48, 0.78).toFloat(), // Massive sub-octave weight
                    subHarmonicShape = random.nextDouble(0.15, 0.32).toFloat(),
                    secondHarmonic = random.nextDouble(0.04, 0.12).toFloat(),
                    thirdHarmonic = 0f,
                    clickType = Sub808Click.NONE,
                    phaseStartDeg = 0f,
                    sustainPunch = random.nextDouble(0.20, 0.45).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.SHATTA -> Sub808Patch(
                rootNote = note,
                attackMs = random.nextDouble(0.8, 2.5).toFloat(),
                decayMs = random.nextDouble(420.0, 850.0).toFloat(),
                sustainLevel = random.nextDouble(0.72, 0.90).toFloat(),
                releaseMs = random.nextDouble(65.0, 125.0).toFloat(),
                punchSemi = random.nextDouble(7.0, 13.0).toFloat(),
                punchDecayMs = random.nextDouble(12.0, 22.0).toFloat(),
                drive = random.nextDouble(0.35, 0.58).toFloat(),
                driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                toneHz = random.nextDouble(520.0, 1150.0).toFloat(),
                subOsc = random.nextDouble(0.30, 0.55).toFloat(),
                subHarmonicShape = random.nextDouble(0.28, 0.52).toFloat(),
                secondHarmonic = random.nextDouble(0.14, 0.26).toFloat(),
                thirdHarmonic = random.nextDouble(0.06, 0.14).toFloat(),
                clickType = Sub808Click.TOP_KICK,
                clickLevel = random.nextDouble(0.22, 0.38).toFloat(),
                subProtect = true
            )
            Sub808Genre.BELE -> Sub808Patch(
                rootNote = note,
                attackMs = random.nextDouble(1.5, 4.0).toFloat(),
                decayMs = random.nextDouble(160.0, 280.0).toFloat(),
                sustainLevel = random.nextDouble(0.25, 0.45).toFloat(),
                releaseMs = random.nextDouble(65.0, 125.0).toFloat(),
                punchSemi = random.nextDouble(1.0, 3.0).toFloat(),
                punchDecayMs = random.nextDouble(12.0, 24.0).toFloat(),
                drive = random.nextDouble(0.06, 0.14).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                toneHz = random.nextDouble(280.0, 520.0).toFloat(),
                resonance = random.nextDouble(1.6, 2.4).toFloat(),
                subOsc = 0f,
                secondHarmonic = random.nextDouble(0.12, 0.22).toFloat(),
                thirdHarmonic = random.nextDouble(0.02, 0.06).toFloat(),
                clickType = Sub808Click.WOOD_THUD,
                clickLevel = random.nextDouble(0.20, 0.35).toFloat(),
                subProtect = true
            )
            Sub808Genre.GWO_KA -> Sub808Patch(
                rootNote = note,
                attackMs = random.nextDouble(1.5, 4.0).toFloat(),
                decayMs = random.nextDouble(320.0, 580.0).toFloat(),
                sustainLevel = random.nextDouble(0.40, 0.65).toFloat(),
                releaseMs = random.nextDouble(65.0, 125.0).toFloat(),
                punchSemi = random.nextDouble(7.0, 12.0).toFloat(),
                punchDecayMs = random.nextDouble(18.0, 35.0).toFloat(),
                drive = random.nextDouble(0.18, 0.32).toFloat(),
                driveCharacter = DriveCharacter.TAPE_WARMTH,
                toneHz = random.nextDouble(220.0, 420.0).toFloat(),
                subOsc = random.nextDouble(0.25, 0.45).toFloat(),
                secondHarmonic = random.nextDouble(0.12, 0.22).toFloat(),
                thirdHarmonic = random.nextDouble(0.02, 0.06).toFloat(),
                clickType = Sub808Click.NONE,
                subProtect = true
            )
            Sub808Genre.DANCEHALL_90S -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(2.5, 8.0).toFloat(),
                    decayMs = random.nextDouble(720.0, 1450.0).toFloat(),
                    sustainLevel = random.nextDouble(0.68, 0.84).toFloat(),
                    releaseMs = random.nextDouble(140.0, 260.0).toFloat(),
                    punchSemi = random.nextDouble(4.0, 10.0).toFloat(),
                    punchDecayMs = random.nextDouble(16.0, 30.0).toFloat(),
                    drive = random.nextDouble(0.22, 0.42).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(260.0, 540.0).toFloat(), // Punchy 90s Kingston yard weight
                    resonance = random.nextDouble(1.1, 1.9).toFloat(),
                    subOsc = random.nextDouble(0.38, 0.68).toFloat(),
                    subHarmonicShape = random.nextDouble(0.25, 0.52).toFloat(),
                    secondHarmonic = random.nextDouble(0.14, 0.28).toFloat(),
                    thirdHarmonic = random.nextDouble(0.04, 0.12).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.10, 0.22).toFloat(),
                    phaseStartDeg = 0f,
                    sustainPunch = random.nextDouble(0.28, 0.55).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.BAILE_FUNK -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(0.8, 2.2).toFloat(),
                    decayMs = random.nextDouble(340.0, 660.0).toFloat(), // Bouncy favela kick
                    sustainLevel = random.nextDouble(0.55, 0.78).toFloat(),
                    releaseMs = random.nextDouble(60.0, 115.0).toFloat(),
                    punchSemi = random.nextDouble(16.0, 22.0).toFloat(),
                    punchDecayMs = random.nextDouble(10.0, 18.0).toFloat(),
                    phaseStartDeg = 0f,
                    drive = random.nextDouble(0.50, 0.82).toFloat(),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    toneHz = random.nextDouble(2200.0, 5000.0).toFloat(),
                    resonance = random.nextDouble(1.4, 2.6).toFloat(),
                    subOsc = random.nextDouble(0.12, 0.30).toFloat(),
                    subHarmonicShape = random.nextDouble(0.30, 0.58).toFloat(),
                    secondHarmonic = random.nextDouble(0.25, 0.48).toFloat(),
                    thirdHarmonic = random.nextDouble(0.18, 0.38).toFloat(),
                    clickType = Sub808Click.TOP_KICK,
                    clickLevel = random.nextDouble(0.22, 0.40).toFloat(),
                    transientPunch = random.nextDouble(0.45, 0.80).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.NEO_SOUL -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(12.0, 40.0).toFloat(), // Pillowy smooth attack
                    decayMs = random.nextDouble(1100.0, 2200.0).toFloat(),
                    sustainLevel = random.nextDouble(0.75, 0.92).toFloat(),
                    releaseMs = random.nextDouble(200.0, 420.0).toFloat(),
                    punchSemi = random.nextDouble(0.0, 4.0).toFloat(),
                    punchDecayMs = random.nextDouble(25.0, 50.0).toFloat(),
                    drive = random.nextDouble(0.06, 0.20).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(360.0, 850.0).toFloat(), // Mellow, warm, organic
                    resonance = random.nextDouble(0.8, 1.3).toFloat(),
                    subOsc = random.nextDouble(0.20, 0.45).toFloat(),
                    secondHarmonic = random.nextDouble(0.10, 0.24).toFloat(),
                    thirdHarmonic = 0f,
                    noiseGrit = random.nextDouble(0.05, 0.16).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(35.0, 85.0).toFloat(),
                    clickType = Sub808Click.NONE,
                    phaseStartDeg = 0f,
                    subProtect = true
                )
            }
            Sub808Genre.AFROBEATS -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(2.5, 6.0).toFloat(),
                    decayMs = random.nextDouble(280.0, 520.0).toFloat(),
                    sustainLevel = random.nextDouble(0.18, 0.38).toFloat(),
                    releaseMs = random.nextDouble(160.0, 320.0).toFloat(),
                    punchSemi = random.nextDouble(12.0, 20.0).toFloat(),
                    punchDecayMs = random.nextDouble(22.0, 42.0).toFloat(),
                    drive = random.nextDouble(0.18, 0.36).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(420.0, 950.0).toFloat(),
                    resonance = random.nextDouble(1.4, 2.3).toFloat(),
                    filterEnvSemi = random.nextDouble(10.0, 18.0).toFloat(),
                    filterDecayMs = random.nextDouble(32.0, 65.0).toFloat(),
                    secondHarmonic = random.nextDouble(0.22, 0.42).toFloat(),
                    thirdHarmonic = random.nextDouble(0.06, 0.16).toFloat(),
                    subOsc = random.nextDouble(0.20, 0.40).toFloat(),
                    subHarmonicShape = random.nextDouble(0.25, 0.48).toFloat(),
                    waveShapeMix = random.nextDouble(0.12, 0.28).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(35.0, 75.0).toFloat(),
                    clickType = Sub808Click.WOOD_THUD,
                    clickLevel = random.nextDouble(0.22, 0.42).toFloat(),
                    transientPunch = random.nextDouble(0.28, 0.50).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.MIAMI_BASS -> {
                Sub808Patch(
                    rootNote = note,
                    attackMs = random.nextDouble(1.5, 4.0).toFloat(),
                    decayMs = random.nextDouble(1150.0, 2100.0).toFloat(),
                    sustainLevel = random.nextDouble(0.62, 0.84).toFloat(),
                    releaseMs = random.nextDouble(420.0, 820.0).toFloat(),
                    punchSemi = random.nextDouble(12.0, 18.0).toFloat(),
                    punchDecayMs = random.nextDouble(22.0, 38.0).toFloat(),
                    drive = random.nextDouble(0.14, 0.30).toFloat(),
                    driveCharacter = DriveCharacter.TAPE_WARMTH,
                    toneHz = random.nextDouble(320.0, 780.0).toFloat(),
                    secondHarmonic = random.nextDouble(0.10, 0.24).toFloat(),
                    subOsc = random.nextDouble(0.25, 0.48).toFloat(),
                    subHarmonicShape = random.nextDouble(0.20, 0.42).toFloat(),
                    glideCurve = GlideCurve.EXPONENTIAL,
                    glideMs = random.nextDouble(45.0, 95.0).toFloat(),
                    clickType = Sub808Click.ANALOG_TICK,
                    clickLevel = random.nextDouble(0.18, 0.35).toFloat(),
                    transientPunch = random.nextDouble(0.32, 0.55).toFloat(),
                    subProtect = true
                )
            }
            Sub808Genre.ANY -> error("Unreachable")
        }

        val enriched = when (targetGenre) {
            Sub808Genre.DETROIT_REESE -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.45, 0.85).toFloat(),
                filterDecayMs = random.nextDouble(120.0, 260.0).toFloat()
            )
            Sub808Genre.DNB_ROLLER -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.28, 0.58).toFloat(),
                filterDecayMs = random.nextDouble(95.0, 210.0).toFloat()
            )
            Sub808Genre.PHONK_DRIFT -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.25, 0.55).toFloat(),
                filterEnvSemi = random.nextDouble(8.0, 18.0).toFloat(),
                filterDecayMs = random.nextDouble(30.0, 65.0).toFloat()
            )
            Sub808Genre.TECHNO_RUMBLE -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.20, 0.45).toFloat(),
                filterEnvSemi = random.nextDouble(6.0, 14.0).toFloat(),
                filterDecayMs = random.nextDouble(80.0, 180.0).toFloat()
            )
            Sub808Genre.AMAPIANO_LOG -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.12, 0.30).toFloat(),
                filterDecayMs = random.nextDouble(22.0, 42.0).toFloat()
            )
            Sub808Genre.UK_GARAGE -> rawPatch.copy(
                filterEnvSemi = random.nextDouble(10.0, 20.0).toFloat(),
                filterDecayMs = random.nextDouble(28.0, 55.0).toFloat()
            )
            Sub808Genre.TRAP_DRILL, Sub808Genre.BAILE_FUNK, Sub808Genre.JERSEY_CLUB -> rawPatch.copy(
                waveShapeMix = random.nextDouble(0.08, 0.28).toFloat(),
                filterDecayMs = random.nextDouble(24.0, 52.0).toFloat()
            )
            else -> rawPatch
        }
        // Fresh patches use clean resolution; explicit saved vintage choices remain renderable.
        val generated = enriched.copy(
            genre = targetGenre,
            ladderFilter = targetGenre == Sub808Genre.ACID_303,
            tempoBpm = targetGenre.suggestedBpm().toFloat(),
            vintageMode = VintageMode.CLEAN_16BIT
        )
        return if (applyExternalCalibration) {
            Sub808GenreCalibration.apply(generated)
        } else {
            generated.validated()
        }
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun saturate(sample: Double, drive: Double, character: DriveCharacter = DriveCharacter.TAPE_WARMTH): Double {
        return SynthAudioCommon.saturate(sample, drive, character)
    }


    fun render(
        patch: Sub808Patch,
        overrideNote: Int = patch.rootNote,
        velocity: Int = 127,
        fromNote: Int? = patch.glideFromNote,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val checked = bassCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level.bounded(0.85f, 0f, 1f) == 0f) return FloatRenderCapture.silence(32)
        if (OfflineRenderRate.isInteractivePreview) {
            val validated = patch.validated()
            if (FloatRenderCapture.nativeOnly()) {
                previewCache.getOrRenderFloat(
                    validated,
                    overrideNote,
                    velocity,
                    fromNote,
                    offlineRate,
                    RENDER_VERSION,
                    SynthesisRenderProfile.current,
                    render = {
                        Sub808RenderSession(validated, overrideNote, velocity, fromNote, checked, null).render()
                        checkNotNull(FloatRenderCapture.capturedCopy())
                    },
                    replay = FloatRenderCapture::replayNative
                )
                return ShortArray(0)
            }
            if (!FloatRenderCapture.isActive()) {
                return previewCache.getOrRender(
                    validated,
                    overrideNote,
                    velocity,
                    fromNote,
                    offlineRate,
                    RENDER_VERSION,
                    SynthesisRenderProfile.current
                ) {
                    Sub808RenderSession(validated, overrideNote, velocity, fromNote, checked, null).render()
                }
            }
        }
        return Sub808RenderSession(patch, overrideNote, velocity, fromNote, checked, null).render()
    }

    internal fun renderProfiled(
        patch: Sub808Patch,
        overrideNote: Int,
        velocity: Int,
        fromNote: Int?,
        timing: Sub808StageTiming
    ): ShortArray {
        val validated = patch.validated()
        if (velocity <= 0 || validated.level == 0f) return FloatRenderCapture.silence(32)
        return Sub808RenderSession(validated, overrideNote, velocity, fromNote, {}, timing).render()
    }

    fun clearPreviewCache() = previewCache.clear()

    fun previewCacheStats(): Sub808PreviewCacheStats = previewCache.stats()

    private class Sub808RenderSession(
        private val patch: Sub808Patch,
        overrideNote: Int,
        velocity: Int,
        fromNote: Int?,
        private val checked: () -> Unit,
        private val timing: Sub808StageTiming?
    ) {
        private val note = overrideNote.coerceIn(MIN_NOTE, MAX_NOTE)
        private val cents = patch.tuneCents.bounded(0f, -50f, 50f)
        private val targetHz = noteToHz(note, cents).coerceIn(16.0, 2000.0)
        private val fromHz = fromNote?.let { noteToHz(it.coerceIn(MIN_NOTE, MAX_NOTE), cents).coerceIn(16.0, 2000.0) } ?: targetHz
        private val glideSemitones = 12.0 * ln(fromHz / targetHz) / ln(2.0)
        private val glideSec = patch.glideMs.bounded(0f, 0f, 300f) / 1000.0
        private val isGliding = glideSec > 0.0 && fromHz != targetHz

        private val attackSec = (patch.attackMs.bounded(4f, 0.5f, 500f) / 1000.0).coerceAtLeast(0.0005)
        private val decaySec = patch.decayMs.bounded(900f, 50f, 3000f) / 1000.0
        private val sustain = patch.sustainLevel.bounded(0.65f, 0f, 1f).toDouble()
        private val releaseSec = patch.releaseMs.bounded(150f, 10f, 1000f) / 1000.0
        private val punchSemi = patch.punchSemi.bounded(12f, -24f, 24f).toDouble()
        private val punchDecaySec = patch.punchDecayMs.bounded(25f, 2f, 150f) / 1000.0
        private val drive = patch.drive.bounded(0.2f, 0f, 1f).toDouble()
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velSens = patch.velocitySens.bounded(0.5f, 0f, 1f).toDouble()
        private val cutoff = patch.toneHz.bounded(2800f, 150f, 12000f) * (1.0 - velSens * (1.0 - dynamic) * 0.5)

        // Taper sub-octave oscillator below 46 Hz so low notes (e.g., C1 = 32.7 Hz) avoid infrasonic (<20 Hz) excursion
        private val initialHz = (if (isGliding) fromHz else targetHz) * BassPitchRatio.at(punchSemi)
        private val subOscLevel = patch.subOsc.bounded(0f, 0f, 1f).toDouble()
        private var subGuard = smoothSpectralTransition((initialHz - 28.0) / 18.0)
        private val subShape = patch.subHarmonicShape.bounded(0f, 0f, 1f).toDouble()
        private val secondHarmLevel = patch.secondHarmonic.bounded(0.15f, 0f, 1f).toDouble()
        private val thirdHarmLevel = patch.thirdHarmonic.bounded(0.0f, 0f, 1f).toDouble()
        private val clickLevel = (patch.clickLevel.bounded(0f, 0f, 1f).toDouble() * 0.38).coerceIn(0.0, 0.45)
        private val lfoRate = patch.lfoRate.bounded(0f, 0f, 10f).toDouble()
        private val lfoDepth = patch.lfoDepth.bounded(0f, 0f, 1f).toDouble()
        private val noiseGrit = patch.noiseGrit.bounded(0f, 0f, 1f).toDouble()
        private val random = FastAudioRng((note * 1000L + (cents * 10).toLong()) xor 0xBB67AE8584CAA73BUL.toLong())
        private val velLevelScale = if (velSens > 0.0) (1.0 - 0.90 * (1.0 - dynamic)).pow(0.25 + 0.75 * velSens) else 1.0
        private val level = patch.level.bounded(0.85f, 0f, 1f) * velLevelScale

        private val waveShape = patch.waveShapeMix.bounded(0f, 0f, 1f).toDouble()
        private val oversample = bassOversample(
            targetHz, if (isGliding) fromHz else targetHz, punchSemi, drive,
            waveShape, patch.driveCharacter == DriveCharacter.WAVEFOLD, patch.ladderFilter
        )
        private val renderRate = offlineRate * oversample
        private val gritSource = ExcitationNoise.forRender((note * 1000L + (cents * 10).toLong()) xor 0x383038L, renderRate)
        private val texture = if (patch.genre == Sub808Genre.DONK_BOUNCE || patch.genre == Sub808Genre.AMAPIANO_LOG || patch.genre == Sub808Genre.TECHNO_RUMBLE) {
            BassTexture(patch.genre, renderRate, patch.tempoBpm.bounded(128f, 60f, 200f))
        } else null
        private val resonance = patch.resonance.bounded(1f, .5f, 8f).toDouble()
        private val accent = patch.accent.bounded(0f, 0f, 1f).toDouble()
        private val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        private val sustainPunch = patch.sustainPunch.bounded(0f, -1f, 1f)
        private val programEnd = attackSec + decaySec + releaseSec
        private val tailExtraSec = if (texture != null) 0.65 + texture.tailSeconds else 0.15
        private val tail = TransientRenderTail(
            offlineRate, programEnd + tailExtraSec, programEnd,
            maxOf(.05, (texture?.maximumDelaySeconds ?: 0.0) + .015)
        )
        private val length = tail.maxFrames
        private val preWarmSaturator = FixedDriveSaturator((drive - 0.25).coerceAtLeast(0.0) * 0.35, DriveCharacter.TUBE_ASYMMETRIC)
        private val subGuardAlpha = 1.0 - exp(-1.0 / (renderRate * .005))
        private val subShapeGain = 1.0 + subShape * 2.2
        private val subShapeNorm = 1.0 / tanh(subShapeGain)
        private val ladder = if (patch.ladderFilter) LadderFilter(renderRate).apply { set(cutoff, resonance) } else null
        private val dt = 1.0 / renderRate
        private val gritAlpha = 1.0 - exp(-TWO_PI * minOf(cutoff, 1100.0) / renderRate)

        private val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = offlineRate,
            oversample = oversample,
            subProtect = patch.subProtect,
            subCutoffHz = (targetHz * 1.38).coerceIn(48.0, 260.0),
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        ).apply { outputHeadroom = 0.80 }

        private val detuneCents = patch.detuneCents.bounded(0f, 0f, 40f).toDouble()
        private val detuneRatio = if (detuneCents > 0.0) 2.0.pow(detuneCents / 1200.0) else 1.0
        private val detuneMinusRatio = if (detuneCents > 0.0) 2.0.pow(-detuneCents * 0.83 / 1200.0) else 1.0
        private val baseFilterEnvSemi = patch.filterEnvSemi.bounded(0f, -24f, 36f).toDouble()
        private val baseFilterDecaySec = patch.filterDecayMs.bounded(65f, 4f, 600f) / 1000.0
        // Roland TB-303 accent gimmick: boosts filter envelope sweep depth and tightens decay snap
        private val effFilterEnvSemi = (baseFilterEnvSemi + accent * dynamic * 20.0).coerceIn(-24.0, 48.0)
        private val effFilterDecaySec = (baseFilterDecaySec * (1.0 - accent * 0.18).coerceAtLeast(0.65)).coerceAtLeast(0.004)
        private val organDrawbars = patch.organDrawbars

        // Cytomic Resonant SVF (upgraded to 24 dB/oct OTA-saturated cascade when resonant or swept)
        private val use24DbSvf = !patch.ladderFilter && (resonance > 1.85 || abs(effFilterEnvSemi) > 10.0)
        private val resonantSvf1 = ResonantSvf(cutoff, resonance, renderRate)
        private val resonantSvf2 = if (use24DbSvf) ResonantSvf((cutoff * 1.12).coerceAtMost(14000.0), 0.78, renderRate) else null
        private var lastSvfCutoff = cutoff

        // Coherent harmonic phase alignment with quadrature 2nd-harmonic & inverted 3rd-harmonic crest reduction
        private val startPhase = ((patch.phaseStartDeg.bounded(0f, 0f, 360f) % 360f) * (PI / 180.0))
        private var phase = startPhase
        private var unisonPlusPhase = (startPhase + PI * 0.33) % TWO_PI
        private var unisonMinusPhase = (startPhase + PI * 0.67) % TWO_PI
        private var subPhase = (startPhase * 0.5) % TWO_PI
        private var secondHarmPhase = (startPhase * 2.0 + PI * 0.5) % TWO_PI
        private var thirdHarmPhase = (startPhase * 3.0 + PI) % TWO_PI
        private var fourthHarmPhase = (startPhase * 4.0) % TWO_PI
        private var sixthHarmPhase = (startPhase * 6.0) % TWO_PI
        private var clickPhase = 0.0
        private var gritLp1 = 0.0
        private var gritLp2 = 0.0
        private val reeseHpf = if (detuneCents > 0.0) ResonantSvf(maxOf(90.0, targetHz * 1.35).coerceAtMost(420.0), 0.707, renderRate) else null

        // Precomputed incremental exponential multipliers
        private val decayTau = (decaySec * 0.45).coerceAtLeast(1e-5)
        private val releaseTau = (releaseSec / 3.5).coerceAtLeast(1e-5)
        private val decayStep = exp(-dt / decayTau)
        private val decayFloor = exp(-decaySec / decayTau)
        private val decaySpan = 1.0 - decayFloor
        private val releaseStep = exp(-dt / releaseTau)
        private val releaseFloor = exp(-3.5)
        private val releaseSpan = 1.0 - releaseFloor
        private var decayTailEnv = 1.0
        private var releaseTailEnv = 1.0
        private var inRelease = false

        private val preGlideHoldSec = if (isGliding) minOf(0.018, glideSec * 0.20) else 0.0
        private val activeGlideSec = (glideSec - preGlideHoldSec).coerceAtLeast(1e-5)
        private val glideTau = (activeGlideSec / 3.0).coerceAtLeast(1e-5)
        private val glideStep = exp(-dt / glideTau)
        private val glideExpFloor = exp(-3.0)
        private val glideExpSpan = (1.0 - glideExpFloor).coerceAtLeast(1e-6)
        private var glideExpEnv = 1.0

        // Stabilize the late part of deep single-note pitch drops. Preserve slides,
        // reverse sweeps and the deliberately convex log/donk envelopes.
        private val settle = if (isGliding || punchSemi <= 4.0 || patch.genre == Sub808Genre.AMAPIANO_LOG ||
            patch.genre == Sub808Genre.DONK_BOUNCE || !SynthesisRenderProfile.current.expressive) 0.0
            else .18 * ((88.0 - targetHz) / 48.0).coerceIn(0.0, 1.0)
        private val punchDecayStep = exp(-dt / punchDecaySec.coerceAtLeast(1e-5))
        private var punchExpEnv = 1.0
        private val isConvexKnockGenre = patch.genre == Sub808Genre.AMAPIANO_LOG || patch.genre == Sub808Genre.DONK_BOUNCE
        // Fast 3.5 ms transient pitch whip + 14 ms TR-808 bridged-T 2nd-harmonic chest bloom
        private val fastPunchStep = exp(-dt / 0.0035)
        private var fastPunchEnv = 1.0
        private val fastWhipSemi = if (punchSemi > 4.0) minOf(6.0, punchSemi * (if (isGliding) 0.14 else 0.24)) * dynamic else 0.0
        private val useChestBloom = !isGliding && punchSemi >= 4.0 && cutoff > 260.0
        private val chestBloomStep = exp(-dt / 0.014)
        private var chestBloomEnv = if (useChestBloom) 1.0 else 0.0
        private val harmDecayStep = exp(-dt / (decaySec * 0.42).coerceIn(0.055, 0.24))
        private var harmDecayEnv = 1.0
        private var lastLadderRes = resonance
        private val clickVelScale = 0.45 + 0.55 * dynamic

        private val filterDecayStep = exp(-dt / effFilterDecaySec)
        private var filterExpEnv = 1.0
        private var c13AccentState = 0.0
        private val c13ChargeAlpha = 1.0 - exp(-dt / 0.0065)
        private val c13DischStep = exp(-dt / 0.068)

        private val organDrawStep = exp(-dt / 0.085)
        private var organDrawEnv = 1.0
        private val organKeyClickStep = exp(-dt / 0.016)
        private var organKeyClickEnv = 1.0
        private val organRotaryRatio = 2.0.pow(3.5 / 1200.0)

        private val clickDecayStep = exp(-dt / 0.0012)
        private var clickExpEnv = 1.0

        private val unisonBlend = if (detuneCents > 0.0) 0.56 else 0.0
        private val organExtra = if (organDrawbars) 1.06 else 0.0
        private val subPresenceExtra = subShape * 0.46
        private val fixedWeight = 1.0 + unisonBlend * 0.65 + secondHarmLevel * 0.48 + thirdHarmLevel * 0.44 + organExtra + subPresenceExtra
        private var normFactor = 1.0 / (fixedWeight + subOscLevel * subGuard * .7)
        private val hasLfo = lfoRate > 0.0 && lfoDepth > 0.0
        private val hasClick = patch.clickType != Sub808Click.NONE && clickLevel > 0.0

        private fun stepEnvelope(t: Double): Double = when {
            t < attackSec -> 0.5 * (1.0 - cos(PI * (t / attackSec)))
            t < attackSec + decaySec -> {
                val v = sustain + (1.0 - sustain) * ((decayTailEnv - decayFloor) / decaySpan).coerceIn(0.0, 1.0)
                decayTailEnv *= decayStep
                v
            }
            t < programEnd -> {
                if (!inRelease) {
                    inRelease = true
                    releaseTailEnv = 1.0
                }
                val v = sustain * ((releaseTailEnv - releaseFloor) / releaseSpan).coerceIn(0.0, 1.0)
                releaseTailEnv *= releaseStep
                v
            }
            else -> 0.0
        }

        private fun stepBaseHz(t: Double): Double {
            if (!isGliding || t >= glideSec) return targetHz
            val remaining = if (t < preGlideHoldSec) {
                1.0
            } else {
                val x = ((t - preGlideHoldSec) / activeGlideSec).coerceIn(0.0, 1.0)
                when (patch.glideCurve) {
                    GlideCurve.EXPONENTIAL -> {
                        val value = ((glideExpEnv - glideExpFloor) / glideExpSpan).coerceIn(0.0, 1.0)
                        glideExpEnv *= glideStep
                        value
                    }
                    GlideCurve.LINEAR -> 1.0 - x
                    GlideCurve.S_CURVE -> 1.0 - x * x * (3.0 - 2.0 * x)
                }
            }
            return targetHz * BassPitchRatio.at(glideSemitones * remaining)
        }

        private fun stepPitchMultiplier(): Double {
            if (!((punchSemi != 0.0 && punchExpEnv > 1e-8) || (fastWhipSemi > 0.0 && fastPunchEnv > 1e-6))) return 1.0
            val shapedPunchEnv = if (isConvexKnockGenre) {
                0.62 * punchExpEnv + 0.38 * punchExpEnv * (2.0 - punchExpEnv)
            } else punchExpEnv * (1.0 - settle * (1.0 - punchExpEnv))
            val totalSemi = punchSemi * shapedPunchEnv + fastWhipSemi * fastPunchEnv
            val pm = BassPitchRatio.at(totalSemi)
            punchExpEnv *= punchDecayStep
            if (fastWhipSemi > 0.0) fastPunchEnv *= fastPunchStep
            return pm
        }

        private fun advancePhasesAndFilter(i: Int, t: Double, baseHz: Double, lfoRaw: Double, dPhase: Double) {
            phase = (phase + dPhase).let { if (it >= TWO_PI) it % TWO_PI else it }
            if (unisonBlend > 0.0) {
                unisonPlusPhase = (unisonPlusPhase + dPhase * detuneRatio).let { if (it >= TWO_PI) it % TWO_PI else it }
                unisonMinusPhase = (unisonMinusPhase + dPhase * detuneMinusRatio).let { if (it >= TWO_PI) it % TWO_PI else it }
            }
            if (accent > 0.0) {
                val resWeight = 0.4 + 0.6 * (resonance / 8.0)
                val target = filterExpEnv * resWeight
                val alpha = if (target > c13AccentState) c13ChargeAlpha else (1.0 - c13DischStep)
                c13AccentState += alpha * (target - c13AccentState)
            }
            // 48 kHz zipper-free filter envelope, TB-303 C13 accent accumulator, glide key-tracking, and LFO modulation
            if (i % oversample == 0 && (hasLfo || effFilterEnvSemi != 0.0 || isGliding || accent > 0.0)) {
                val envSemi = effFilterEnvSemi * filterExpEnv + accent * dynamic * 12.0 * c13AccentState
                val envMult = if (envSemi != 0.0) BassPitchRatio.at(envSemi) else 1.0
                val glideKeyTrack = if (isGliding && t < glideSec) (baseHz / targetHz).coerceIn(0.25, 4.0).pow(0.35) else 1.0
                val lfoFilterMult = if (lfoRaw != 0.0) BassPitchRatio.at(lfoRaw * 11.0) else 1.0
                val targetCut = (cutoff * envMult * glideKeyTrack * lfoFilterMult).coerceIn(100.0, 14000.0)
                val targetRes = if (ladder != null && accent > 0.0) {
                    (resonance * (1.0 + 0.16 * accent * (filterExpEnv + 0.5 * c13AccentState))).coerceAtMost(7.6)
                } else resonance
                if (abs(targetCut - lastSvfCutoff) > 2.5 || abs(targetRes - lastLadderRes) > 0.04) {
                    resonantSvf1.setCutoff(targetCut)
                    resonantSvf2?.setCutoff((targetCut * 1.12).coerceAtMost(14000.0))
                    ladder?.set(targetCut, targetRes)
                    lastSvfCutoff = targetCut
                    lastLadderRes = targetRes
                }
            }
            if ((effFilterEnvSemi != 0.0 || accent > 0.0) && filterExpEnv > 0.0) {
                filterExpEnv = if (filterExpEnv > 1e-8) filterExpEnv * filterDecayStep else 0.0
            }
            if (subOscLevel > 0.0) subPhase = (subPhase + dPhase * 0.5).let { if (it >= TWO_PI) it % TWO_PI else it }
            if (secondHarmLevel > 0.0 || organDrawbars || subShape > 0.0 || useChestBloom) {
                secondHarmPhase = (secondHarmPhase + dPhase * 2.0).let { if (it >= TWO_PI) it % TWO_PI else it }
            }
            if (thirdHarmLevel > 0.0 || organDrawbars || subShape > 0.0) {
                thirdHarmPhase = (thirdHarmPhase + dPhase * 3.0).let { if (it >= TWO_PI) it % TWO_PI else it }
            }
            if (organDrawbars) {
                fourthHarmPhase = (fourthHarmPhase + dPhase * 4.0 * organRotaryRatio).let { if (it >= TWO_PI) it % TWO_PI else it }
                sixthHarmPhase = (sixthHarmPhase + dPhase * 6.0 / organRotaryRatio).let { if (it >= TWO_PI) it % TWO_PI else it }
            }
        }

        private fun stepClick(t: Double): Double {
            if (!hasClick || t >= 0.004) return 0.0
            val onset = if (t < 0.00035) t / 0.00035 else 1.0
            return when (patch.clickType) {
                Sub808Click.NONE -> 0.0
                Sub808Click.ANALOG_TICK -> if (t < 0.002) {
                    val envTick = sin(PI * t / 0.002)
                    (0.72 * sin(TWO_PI * 1800.0 * t) + 0.28 * sin(TWO_PI * 2650.0 * t)) * envTick * clickLevel * 0.45 * clickVelScale
                } else 0.0
                Sub808Click.TOP_KICK -> {
                    val fPop = 90.0 + 450.0 * clickExpEnv
                    clickExpEnv *= clickDecayStep
                    clickPhase = (clickPhase + TWO_PI * fPop / renderRate).let { if (it >= TWO_PI) it % TWO_PI else it }
                    val win = onset * 0.5 * (1.0 + cos(PI * (t / 0.004)))
                    sin(clickPhase) * win * clickLevel * 0.50 * clickVelScale
                }
                Sub808Click.WOOD_THUD -> {
                    val win = onset * 0.5 * (1.0 + cos(PI * (t / 0.004)))
                    val v = (sin(TWO_PI * 950.0 * t) + 0.3 * sin(TWO_PI * 1900.0 * t)) * clickExpEnv * win * clickLevel * 0.45 * clickVelScale
                    clickExpEnv *= clickDecayStep
                    v
                }
            }
        }

        private fun stepOscillators(i: Int, env: Double, coreInc: Double): Double {
            // Fundamental waveform morph (Phase-aligned Sine <-> PolyBLEP Tri <-> PolyBLEP Saw)
            val oscCore = if (env <= 0.0) 0.0 else bassMorphWave(phase, coreInc, waveShape)

            // True multi-oscillator asymmetric +-detune Saw/Tri Reese unison (sub < 90 Hz kept strictly mono-coherent)
            val oscFundamental = if (env > 0.0 && unisonBlend > 0.0) {
                val sidePlus = bassMorphWave(unisonPlusPhase, coreInc * detuneRatio, waveShape)
                val sideMinus = bassMorphWave(unisonMinusPhase, coreInc * detuneMinusRatio, waveShape)
                oscCore + requireNotNull(reeseHpf).processHighPass(0.5 * (sidePlus + sideMinus) * unisonBlend)
            } else {
                oscCore
            }

            val oscSub = if (env > 0.0 && subOscLevel > 0.0) {
                val pureSub = SynthAudioCommon.fastSinRad(subPhase)
                val shapedSub = if (subShape > 0.0) {
                    val satSub = tanh(pureSub * subShapeGain) * subShapeNorm
                    pureSub * (1.0 - subShape * 0.55) + satSub * (subShape * 0.55)
                } else pureSub
                shapedSub * subOscLevel * subGuard
            } else 0.0

            // MaxxBass-style psychoacoustic fundamental 2nd/3rd presence for small-speaker translation
            val oscSubPresence = if (env > 0.0 && subShape > 0.0) {
                (SynthAudioCommon.fastSinRad(secondHarmPhase) * 0.46 +
                    SynthAudioCommon.fastSinRad(thirdHarmPhase) * 0.20) * subShape
            } else 0.0

            val chestBloom = if (env > 0.0 && chestBloomEnv > 1e-5) {
                val cb = SynthAudioCommon.fastSinRad(secondHarmPhase) * 0.10 * chestBloomEnv * dynamic
                chestBloomEnv *= chestBloomStep
                cb
            } else 0.0

            val harmFloor = (0.48 + 0.28 * drive).coerceAtMost(0.76)
            val harmBloom = harmFloor + (0.82 - harmFloor) * harmDecayEnv + 0.18 * punchExpEnv
            if (secondHarmLevel > 0.0 || thirdHarmLevel > 0.0) harmDecayEnv *= harmDecayStep
            val oscSecondHarm = if (env > 0.0 && secondHarmLevel > 0.0) {
                SynthAudioCommon.fastSinRad(secondHarmPhase) * secondHarmLevel * harmBloom
            } else 0.0
            val oscThirdHarm = if (env > 0.0 && thirdHarmLevel > 0.0) {
                SynthAudioCommon.fastSinRad(thirdHarmPhase) * thirdHarmLevel * harmBloom
            } else 0.0

            // Authentic Korg M1 / B3 UKG organ drawbar stack with percussive 3rd-harmonic key-click & rotary shimmer
            val oscOrgan = if (env > 0.0 && organDrawbars) {
                val percEnv = 0.24 + 0.76 * organDrawEnv
                val keyClick = organKeyClickEnv * 0.28
                organDrawEnv *= organDrawStep
                organKeyClickEnv *= organKeyClickStep
                (SynthAudioCommon.fastSinRad(secondHarmPhase) * 0.42 +
                    SynthAudioCommon.fastSinRad(thirdHarmPhase) * (0.28 + keyClick) +
                    SynthAudioCommon.fastSinRad(fourthHarmPhase) * 0.22 +
                    SynthAudioCommon.fastSinRad(sixthHarmPhase) * 0.14) * percEnv
            } else 0.0

            // Silky 2-pole low-passed analog tape grit (zero HF roughness on Lo-Fi sub tails)
            val gritWhite = if (env <= 0.0 || noiseGrit <= 0.0) 0.0
                else if (gritSource != null) gritSource.next() * noiseGrit * .20
                else random.nextSignedDouble() * noiseGrit * 0.20 * sqrt(renderRate / 96000.0)
            if (noiseGrit > 0.0) {
                gritLp1 += gritAlpha * (gritWhite - gritLp1)
                gritLp2 += gritAlpha * (gritLp1 - gritLp2)
            }
            if (i % oversample == 0) normFactor = 1.0 / (fixedWeight + subOscLevel * subGuard * .7)
            return (oscFundamental + oscSub + oscSubPresence + chestBloom + oscSecondHarm + oscThirdHarm + oscOrgan) * normFactor * env + gritLp2 * env
        }

        private fun stepFilterStage(raw: Double, currentHz: Double, env: Double): Double {
            val excitation = if (texture != null && !texture.isRumble) texture.process(raw, currentHz, env) else raw
            val preWarm = if (!patch.subProtect && drive > 0.25) {
                preWarmSaturator.process(excitation)
            } else excitation
            val accented = preWarm * (1.0 + accent * dynamic * .28)
            val filterOutput = if (ladder != null) {
                ladder.process(accented)
            } else {
                val st1 = resonantSvf1.process(accented)
                if (resonantSvf2 != null) resonantSvf2.process(tanh(st1 * 1.10) / 1.10) else st1
            }
            return if (texture?.isRumble == true) texture.process(filterOutput, currentHz, env) else filterOutput
        }

        fun render(): ShortArray {
            val pcm = FloatRenderCapture.shadow(length)
            val captureWriter = FloatRenderCapture.currentWriter()
            var renderedFrames = length
            val totalOversampled = length * oversample
            for (i in 0 until totalOversampled) {
                if ((i and 1023) == 0) checked()
                val voicesStart = timing?.let { System.nanoTime() }
                val t = i * dt
                val env = stepEnvelope(t)
                val baseHz = stepBaseHz(t)
                val lfoRaw = if (hasLfo && t > attackSec) {
                    SynthAudioCommon.fastSinRad(TWO_PI * lfoRate * (t - attackSec)) * lfoDepth
                } else 0.0
                val currentHz = baseHz * stepPitchMultiplier() * (1.0 + lfoRaw * 0.0045)
                if (subOscLevel > 0.0 && env > 0.0) {
                    val targetGuard = smoothSpectralTransition((currentHz - 28.0) / 18.0)
                    subGuard += subGuardAlpha * (targetGuard - subGuard)
                    if (targetGuard == 0.0 && subGuard < 1e-8) subGuard = 0.0
                }
                val dPhase = TWO_PI * currentHz / renderRate
                val coreInc = (currentHz / renderRate).coerceAtMost(0.45)
                advancePhasesAndFilter(i, t, baseHz, lfoRaw, dPhase)
                val clickSample = stepClick(t)
                val darkClickBypass = if (!isGliding && clickSample != 0.0 && cutoff < 1400.0) {
                    clickSample * (0.32 * (1.0 - (cutoff / 1400.0).coerceIn(0.0, 1.0)))
                } else 0.0
                val raw = stepOscillators(i, env, coreInc) + (clickSample - darkClickBypass)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, sustainPunch)
                if (timing != null) timing.voicesNanos += System.nanoTime() - voicesStart!!

                val filtersStart = timing?.let { System.nanoTime() }
                val textured = stepFilterStage(raw, currentHz, env) + darkClickBypass
                val emitted = postChain.step(i, textured, level * punch)
                if (timing != null) timing.filtersNanos += System.nanoTime() - filtersStart!!

                if (emitted) {
                    val finalizationStart = timing?.let { System.nanoTime() }
                    val frame = i / oversample
                    val fade = tail.fade(frame)
                    captureWriter?.scaleLast(fade)
                    val limited = postChain.outputSample * fade
                    val sample = if (pcm.isEmpty()) 0.toShort() else (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (pcm.isNotEmpty()) pcm[frame] = sample
                    val shouldStop = tail.shouldStop(frame, sample)
                    if (timing != null) timing.finalizationNanos += System.nanoTime() - finalizationStart!!
                    if (shouldStop) {
                        renderedFrames = frame + 1
                        break
                    }
                }
            }
            checked()
            val finalizationStart = timing?.let { System.nanoTime() }
            val result = if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(renderedFrames)
                ShortArray(0)
            } else tail.finish(pcm, renderedFrames)
            if (timing != null) timing.finalizationNanos += System.nanoTime() - finalizationStart!!
            checked()
            return result
        }
    }

}
