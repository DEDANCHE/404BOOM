package com.dedanche.sp404companion.core.audio

import kotlin.math.*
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
    TABLA_INDIAN("Tabla & Dholak", "Tabla", "Pitched bayan/dayan tabla bends, dholak toms, ghungroo & manjira")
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
    val strikePosition: Float = 0.28f      // 0.05..0.50 normalized mallet strike point for spatial partial weighting
)

object ModalDrumSynth {
    const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val MODE_COUNT = 12
    private const val WG_BUFFER_SIZE = 16384
    private const val WG_BUFFER_MASK = WG_BUFFER_SIZE - 1

    private enum class ModalNormMode {
        IMPULSE,
        NOISE_BURST,
        BOWED
    }

    /**
     * High-Q 2-Pole Cytomic State Variable Bandpass Resonator (supports Q up to 4000).
     * Uses impulse scaling `1 / (1 + 6*g)` for strikes, noise-bandwidth scaling `1 / sqrt(1 + Q*g)`
     * for brush bursts, and `sqrt(Q)` normalization for sustained bowing.
     */
    private class ModalResonator(
        freqHz: Double,
        q: Double,
        private val sampleRate: Int,
        private val normMode: ModalNormMode = ModalNormMode.IMPULSE
    ) {
        private var a1 = 0.0
        private var a2 = 0.0
        private var a3 = 0.0
        private var impScale = 1.0
        private var ic1eq = 0.0
        private var ic2eq = 0.0
        private var remaining = 0
        private var da1 = 0.0
        private var da2 = 0.0
        private var da3 = 0.0
        private var dScale = 0.0

        init {
            setFrequencyAndQ(freqHz, q)
        }

        fun setFrequencyAndQ(freqHz: Double, q: Double, transitionSamples: Int = 0) {
            val safeF = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val safeQ = q.coerceIn(0.5, 4000.0)
            val k = 1.0 / safeQ
            val g = FastDspMath.fastTanNorm(safeF / sampleRate)
            val targetA1 = 1.0 / (1.0 + g * (g + k))
            val targetA2 = g * targetA1
            val targetA3 = g * targetA2
            val targetScale = when (normMode) {
                ModalNormMode.BOWED, ModalNormMode.NOISE_BURST -> 1.0 / (sqrt(safeQ) * (1.0 + 4.0 * g))
                ModalNormMode.IMPULSE -> 1.0 / (sqrt(1.0 + safeQ * 0.04) * (1.0 + 5.0 * g))
            }
            remaining = transitionSamples
            if (transitionSamples > 0) {
                da1 = (targetA1 - a1) / transitionSamples
                da2 = (targetA2 - a2) / transitionSamples
                da3 = (targetA3 - a3) / transitionSamples
                dScale = (targetScale - impScale) / transitionSamples
            } else {
                a1 = targetA1; a2 = targetA2; a3 = targetA3; impScale = targetScale
            }
        }

        fun process(v0: Double): Double {
            if (remaining > 0) {
                a1 += da1; a2 += da2; a3 += da3; impScale += dScale
                remaining--
            }
            val v3 = v0 - ic2eq
            val v1 = a1 * ic1eq + a2 * v3
            val v2 = ic2eq + a2 * ic1eq + a3 * v3
            ic1eq = (2.0 * v1 - ic1eq).coerceIn(-32.0, 32.0)
            ic2eq = (2.0 * v2 - ic2eq).coerceIn(-32.0, 32.0)
            if (!ic1eq.isFinite() || !ic2eq.isFinite()) {
                ic1eq = 0.0; ic2eq = 0.0; return 0.0
            }
            return (v1 * impScale).coerceIn(-4.0, 4.0)
        }
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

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

    internal fun renderAfrican(patch: ModalDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig): ShortArray =
        renderConfigured(patch, velocity, checkCancelled, config)

    private fun renderConfigured(patch: ModalDrumPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig?): ShortArray {
        val checked = modalCancellation(checkCancelled)
        checked()
        val level = patch.level.bounded(0.85f, 0f, 1f)
        if (velocity <= 0 || level <= 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        val modeCount = config?.modeCount?.coerceIn(1, MODE_COUNT) ?: MODE_COUNT
        val random = FastAudioRng(patch.seed.toLong() xor 0xA54FF53A5F1D36F1UL.toLong())
        val baseHz = patch.fundamentalHz.bounded(160f, 32f, 8000f).toDouble()
        val decaySec = patch.decayMs.bounded(220f, 25f, 1600f) / 1000.0
        val baseQ = patch.resonanceQ.bounded(28f, 3f, 140f).toDouble()
        val damping = patch.damping.bounded(0.45f, 0f, 1f).toDouble()
        val hardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()
        val tensionDroop = if (config == null && patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR && !patch.pitchBendUp) (2.5 * (velocity.coerceIn(1, 127) / 127.0)) else 0.0
        val bendSemi = config?.bendSemi?.toDouble() ?: (patch.pitchBendSemi.bounded(0f, -18f, 24f).toDouble() + tensionDroop).coerceIn(-18.0, 26.0)
        val bendSec = patch.pitchBendMs.bounded(45f, 4f, 400f) / 1000.0
        val wireMix = patch.wireMix.bounded(0f, 0f, 1f).toDouble()
        val wireDecaySec = patch.wireDecayMs.bounded(110f, 10f, 800f) / 1000.0
        val wireHpHz = patch.wireHpHz.bounded(2400f, 400f, 14000f).toDouble()
        val wgMix = patch.waveguideMix.bounded(0f, 0f, 1f).toDouble()
        val wgFb = patch.waveguideFeedback.bounded(0.965f, 0.75f, 0.997f).toDouble()
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        // Harder velocity increases upper modal excitation brightness and shortens mallet contact time
        val effHardness = (hardness * (0.55 + 0.45 * dynamic)).coerceIn(0.05, 1.0)
        val rawWgDamp = patch.waveguideDamp.bounded(0.35f, 0.02f, 0.92f).toDouble()
        val wgDamp = (rawWgDamp * (1.28 - 0.56 * effHardness)).coerceIn(0.02, 0.92)
        val stiffness = patch.stiffness.bounded(0.015f, 0f, 0.15f).toDouble()
        val shellRoomMix = patch.shellRoomMix.bounded(0.14f, 0f, 0.5f).toDouble()

        val cutoff = (config?.cutoffHz ?: patch.toneHz.bounded(11000f, 500f, 18000f)) * (0.75 + 0.25 * dynamic)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.4)

        val oversample = if (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) 4 else 2
        val oversampleShift = if (oversample == 4) 2 else 1
        val renderRate = SAMPLE_RATE * oversample
        val africanPitch = config?.let { AfricanPitchEnvelope(it, renderRate) }
        val africanTone = config?.let { ResonantSvf(cutoff.toDouble(), it.resonanceQ.toDouble(), renderRate) }
        val africanCavity = config?.let { ResonantSvf(it.cavityHz.toDouble(), 2.4, renderRate) }
        val isModalShaker = patch.voice == DrumVoice.SHAKER
        val qScaleFactor = sqrt((baseQ / 32.0).coerceIn(0.6, 1.35))
        val effQScale = if (isModalShaker) minOf(qScaleFactor, 0.32) else qScaleFactor
        val tailFactor = if (isModalShaker) 2.6 else 5.4
        val modalTail = decaySec * effQScale
        val waveguideTail = if (wgMix > 0.0) -ln(1000.0) / ln(wgFb) / baseHz else 0.0
        val length = ((maxOf(modalTail * tailFactor, wireDecaySec * tailFactor, waveguideTail) + 0.05) * SAMPLE_RATE)
            .toInt()
            .coerceIn(SAMPLE_RATE / 16, SAMPLE_RATE * 10)
        val pcm = ShortArray(length)

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        val dt = 1.0 / renderRate
        val controlDt = dt * oversample
        val isSustainedExciter = patch.exciter == ModalExciter.BOW_FRICTION
        val resonatorNormMode = when (patch.exciter) {
            ModalExciter.BOW_FRICTION -> ModalNormMode.BOWED
            ModalExciter.BRUSH_BURST -> ModalNormMode.NOISE_BURST
            ModalExciter.MALLET_IMPULSE, ModalExciter.PLUCK_WAVEGUIDE -> ModalNormMode.IMPULSE
        }
        val strikePos = patch.strikePosition.bounded(0.28f, 0.05f, 0.50f).toDouble()

        // Mallet strike pulse duration: soft felt = 4.2ms, hard wood/metal = 0.65ms, capped under 0.35 start cycle
        val startInstHz = if (!(config?.bendUp ?: patch.pitchBendUp) && bendSemi != 0.0) {
            (baseHz * 2.0.pow(bendSemi / 12.0)).coerceIn(24.0, 14000.0)
        } else baseHz
        val maxSafePulseSec = (0.35 / startInstHz.coerceAtLeast(32.0)).coerceAtLeast(0.00045)
        val pulseDurSec = minOf(0.0042 - effHardness * 0.00355, maxSafePulseSec).coerceIn(0.00045, 0.006)
        val burstDecaySec = when (patch.exciter) {
            ModalExciter.BRUSH_BURST -> (decaySec * 0.35).coerceIn(0.015, 0.14)
            ModalExciter.PLUCK_WAVEGUIDE -> 0.0035
            ModalExciter.BOW_FRICTION -> (decaySec * 0.55).coerceIn(0.04, 0.45)
            ModalExciter.MALLET_IMPULSE -> 0.0014
        }
        val burstStep = exp(-dt / burstDecaySec)
        var burstEnv = 1.0
        val stickDecayStep = exp(-dt / (pulseDurSec * 0.8 + 0.0006))
        var stickNoiseEnv = 1.0
        val shakerPeakSec = (decaySec * 0.28).coerceAtLeast(0.010)

        // Velocity-scaled acoustic sub-body thump + fast 2.8 ms beater contact knock on KICK / TOM
        val useAcousticBody = config == null &&
            (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM) &&
            (patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR || patch.geometry == ModalGeometry.TUBE_HOLLOW)
        var bodyPhase = 0.0
        var bodyEnv = if (useAcousticBody) 1.0 else 0.0
        val bodyDecayStep = exp(-dt / (decaySec * (if (patch.voice == DrumVoice.KICK) 0.58 else 0.42)).coerceIn(0.025, 0.35))
        val beaterDurSec = 0.0028
        val beaterHz = if (patch.voice == DrumVoice.KICK) (950.0 + 1650.0 * effHardness) else (1200.0 + 1800.0 * effHardness)

        // Coupled batter/resonant head doublet on MEMBRANE_CIRCULAR TOM & SNARE
        val useResHeadDoublet = config == null &&
            patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR &&
            (patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.SNARE)
        var resHeadPhase = 0.0
        var resHeadEnv = if (useResHeadDoublet) 1.0 else 0.0
        val resHeadStep = exp(-dt / (decaySec * 0.65).coerceIn(0.030, 0.40))

        // 12-Mode Parallel Bessel/Bar/Plate Resonator Bank with physical Q_m and spatial strike weighting
        val ratios = patch.geometry.ratios
        val isModalHatOrCymbal = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        val isModalCowbell = patch.voice == DrumVoice.COWBELL
        val modalHatHpf = if (isModalHatOrCymbal) {
            val hpfHz = if (patch.voice == DrumVoice.CYMBAL) 2600.0 else 3800.0
            ResonantSvf(hpfHz, 0.85, renderRate)
        } else null
        val modalShakerHpf = if (isModalShaker) ResonantSvf(2800.0, 0.85, renderRate) else null
        val modalCowbellHpf = if (isModalCowbell) {
            ResonantSvf((baseHz * 0.78).coerceIn(300.0, 560.0), 0.75, renderRate)
        } else null
        val modeTaus = DoubleArray(modeCount) { m ->
            // Physical thermoelastic quadratic high-frequency damping (gentler on metallic hats/cymbals so >3.8 kHz modes shimmer)
            val quadCoeff = if (modalHatHpf != null || patch.voice == DrumVoice.CYMBAL) 0.010 else (0.045 + 0.14 * damping)
            (decaySec / (1.0 + m * (0.38 + 1.55 * damping) + m * m * quadCoeff)).coerceAtLeast(0.004)
        }
        val modeStretch = DoubleArray(modeCount) { m ->
            val r = if (isModalCowbell && m == 1) 1.4815 else ratios[m]
            r * sqrt(1.0 + stiffness * m * m)
        }
        val geomQBoosts = DoubleArray(modeCount) { m ->
            when (patch.geometry) {
                ModalGeometry.BELL_BRONZE -> 1.15 + m * 0.16
                ModalGeometry.PLATE_METAL -> 1.0 + m * 0.14
                ModalGeometry.TUBE_HOLLOW -> 1.10 + m * 0.06
                ModalGeometry.BAR_MARIMBA -> 1.0 + m * 0.08
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.10 * damping)
            }
        }
        // AFR strikes have no sustained excitation. Keep every attack partial; stop only after
        // a conservative 18 decay constants plus the exciter tail, below the PCM16 noise floor.
        val modeStopTicks = if (config?.pruneSilentModes == true && !isSustainedExciter) IntArray(modeCount) { m ->
            ((0.08 + 18.0 * modeTaus[m] * effQScale * geomQBoosts[m]) * renderRate).toInt().coerceAtMost(length * oversample)
        } else null
        val resonators = Array(modeCount) { m ->
            val modeFreq = (startInstHz * modeStretch[m]).coerceIn(24.0, 18500.0)
            val qCap = if (isModalShaker) 18.0 else 4000.0
            val qM = (PI * modeFreq * modeTaus[m] * effQScale * geomQBoosts[m]).coerceIn(1.5, qCap)
            ModalResonator(modeFreq, qM, renderRate, normMode = resonatorNormMode)
        }

        val modeBaseGains = DoubleArray(modeCount)
        val modeGains = DoubleArray(modeCount) { m ->
            val modeFreq = startInstHz * modeStretch[m]
            val nominalFreq = baseHz * modeStretch[m]
            // Smooth Nyquist roll-off prevents high ratios (e.g. BAR_MARIMBA upper modes) from aliasing
            val nyquistGuard = ((18500.0 - modeFreq) / 2500.0).coerceIn(0.0, 1.0)
            val tilt = (0.35 + 0.65 * effHardness).pow(m * 0.55)
            val geomWeight = when (patch.geometry) {
                ModalGeometry.BAR_MARIMBA -> if (m == 1) 0.72 else 1.0 / (1.0 + m * 0.55)
                ModalGeometry.TUBE_HOLLOW -> if (m <= 2) 0.88 else 1.0 / (1.0 + m * 0.45)
                ModalGeometry.BELL_BRONZE -> if (m == 3) 0.85 else 1.0 / (1.0 + m * 0.30)
                ModalGeometry.PLATE_METAL -> 1.0 / (1.0 + m * 0.35)
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.55)
            }
            val lowFreqComp = if (!isSustainedExciter && m == 0 && nominalFreq < 180.0) {
                (180.0 / nominalFreq.coerceAtLeast(32.0)).pow(0.36)
            } else 1.0
            val voiceModeScale = when {
                isModalHatOrCymbal -> when (m) {
                    0 -> 0.06
                    1 -> 0.18
                    2 -> 0.42
                    else -> 1.35
                }
                isModalShaker -> when (m) {
                    0 -> 0.06
                    1 -> 0.16
                    2 -> 0.38
                    else -> 1.32
                }
                isModalCowbell && (m == 0 || m == 1) -> 1.45
                else -> 1.0
            }
            val spatialWeight = abs(sin((m + 1) * PI * strikePos)).coerceAtLeast(0.12)
            val weight = tilt * geomWeight * spatialWeight * lowFreqComp * voiceModeScale
            modeBaseGains[m] = weight
            weight * nyquistGuard
        }
        var modeNorm = 1.0 / modeGains.sum().coerceAtLeast(0.25)

        // Karplus-Strong fractional-delay waveguide with continuous bounded interpolation and loop DC guard
        val wgBuffer = if (wgMix > 0.0) DoubleArray(WG_BUFFER_SIZE) else null
        var wgWriteIdx = 0
        var wgLpState = 0.0
        var cachedWgHz = -1.0
        var cachedWgIntDelay = 2
        var cachedWgFrac = 0.0
        var wgDcPrevIn = 0.0
        var wgDcPrevOut = 0.0
        val wgDcCoeff = exp(-2.0 * PI * 8.0 / renderRate)

        // Sympathetic snare wire / African dezze-mirliton buzzer layer
        val wireHpAlpha = 1.0 - exp(-2.0 * PI * wireHpHz / renderRate)
        val wireLpAlpha = 1.0 - exp(-2.0 * PI * (if (isModalHatOrCymbal) 13500.0 else 10500.0) / renderRate)
        var wireLowNoise = 0.0
        var wireHpLp = 0.0
        val wireStep = exp(-dt / wireDecaySec.coerceAtLeast(1e-4))
        var wireEnv = 1.0
        var resBuzzEnv = 0.0
        val resBuzzAtk = 1.0 - exp(-dt / 0.0004)
        val resBuzzRel = 1.0 - exp(-dt / 0.014)
        val wireBpf = if (wireMix > 0.0) {
            ResonantSvf((wireHpHz * 1.35).coerceIn(1200.0, 9500.0), 1.35, renderRate)
        } else null

        // Control-rate (48 kHz) pitch-bend envelope
        val bendControlStep = exp(-controlDt / bendSec.coerceAtLeast(1e-4))
        var bendEnv = 1.0
        val bendLn2Scale = (bendSemi / 12.0) * ln(2.0)

        // 4-Channel Hadamard Feedback Delay Network (FDN) acoustic cavity resonator scaled by geometry & size
        val fdnScale = oversample / 2
        val fdnRoomScale = when {
            patch.voice == DrumVoice.RIMSHOT || patch.geometry == ModalGeometry.BAR_MARIMBA -> 0.65
            patch.geometry == ModalGeometry.BELL_BRONZE || baseHz < 90.0 -> 1.25
            else -> 1.0
        }
        val fdnLen0 = (137 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(32)
        val fdnLen1 = (211 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen0 + 16)
        val fdnLen2 = (307 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen1 + 24)
        val fdnLen3 = (439 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen2 + 32)
        val fdnBuf0 = DoubleArray(fdnLen0)
        val fdnBuf1 = DoubleArray(fdnLen1)
        val fdnBuf2 = DoubleArray(fdnLen2)
        val fdnBuf3 = DoubleArray(fdnLen3)
        var fdnIdx0 = 0
        var fdnIdx1 = 0
        var fdnIdx2 = 0
        var fdnIdx3 = 0
        var fdnLp0 = 0.0
        var fdnLp1 = 0.0
        var fdnLp2 = 0.0
        var fdnLp3 = 0.0
        val fdnDamp = poleAtRenderRate(0.38 * 0.38, oversample)
        val fdnFb = 0.34

        // Helmholtz shell air-cavity resonator for circular membranes and hollow log/tube shells
        val shellCavitySvf = if (config == null &&
            (patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR || patch.geometry == ModalGeometry.TUBE_HOLLOW) &&
            (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.PERC || patch.voice == DrumVoice.SNARE)
        ) {
            ResonantSvf((baseHz * 1.48).coerceIn(80.0, 1400.0), 2.1, renderRate)
        } else null
        val useNonlinearModeCoupling = !isModalShaker &&
            (patch.geometry == ModalGeometry.BELL_BRONZE || patch.geometry == ModalGeometry.PLATE_METAL)

        val lpAlpha = 1.0 - exp(-2.0 * PI * cutoff / renderRate)
        var filtered = 0.0

        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0) || (config != null && config.fundamentalHz < 120f),
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        )

        val releaseSamples = (length * 0.20).coerceIn(SAMPLE_RATE * 0.040, SAMPLE_RATE * 0.200)
        var instHz = startInstHz
        var lastUpdatedHz = startInstHz
        var lastModalOut = 0.0

        // Clap multi-burst jitter if ModalExciter.BRUSH_BURST is used on a clap voice
        val isClap = patch.voice == DrumVoice.CLAP
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + random.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0045)
        val pitchControlStride = oversample * if (config != null) 8 else 1
        val pitchStrideMask = pitchControlStride - 1
        val outputGain = config?.outputGain ?: 1.0
        val invOutputGain = 1.0 / outputGain.coerceAtLeast(1e-6)
        val isMirlitonBody = patch.geometry == ModalGeometry.BAR_MARIMBA || patch.geometry == ModalGeometry.PLATE_METAL

        for (i in 0 until length * oversample) {
            if ((i and 1023) == 0) checked()
            val t = i * dt

            if (africanPitch != null) instHz = (baseHz * africanPitch.nextRatio()).coerceIn(24.0, 14000.0)
            if ((i and pitchStrideMask) == 0 && bendSemi != 0.0) {
                if (config == null) {
                    val mult = if (patch.pitchBendUp) {
                        val squeeze = (1.0 - bendEnv) * bendEnv * 4.0
                        exp(bendLn2Scale * squeeze)
                    } else exp(bendLn2Scale * bendEnv)
                    bendEnv *= bendControlStep
                    instHz = (baseHz * mult).coerceIn(24.0, 14000.0)
                }
                val stepThresh = (instHz * 0.002).coerceIn(0.05, 0.35)
                if (abs(instHz - lastUpdatedHz) > stepThresh) {
                    val rampSamples = if (i == 0) 0 else pitchControlStride
                    for (m in 0 until modeCount) {
                        val rawMf = instHz * modeStretch[m]
                        val mf = rawMf.coerceIn(24.0, 18500.0)
                        modeGains[m] = modeBaseGains[m] * ((18500.0 - rawMf) / 2500.0).coerceIn(0.0, 1.0)
                        val qCap = if (isModalShaker) 18.0 else 4000.0
                        val qM = (PI * mf * modeTaus[m] * effQScale * geomQBoosts[m]).coerceIn(1.5, qCap)
                        if (modeStopTicks == null || i < modeStopTicks[m]) resonators[m].setFrequencyAndQ(mf, qM, rampSamples)
                    }
                    modeNorm = 1.0 / modeGains.sum().coerceAtLeast(0.25)
                    lastUpdatedHz = instHz
                }
            }

            // 1. Zero-Mean Exciter Signal
            val white = random.nextSignedDouble()
            val exciterSig = when (patch.exciter) {
                ModalExciter.MALLET_IMPULSE -> {
                    // Hertzian contact law pulse (sin^1.5) + soft-mallet micro-rebound
                    val pulse = if (t < pulseDurSec) {
                        val s = sin(PI * (t / pulseDurSec)).coerceAtLeast(0.0)
                        s * sqrt(s)
                    } else if (t < pulseDurSec * 2.15 && patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR) {
                        val u = (t - pulseDurSec) / (pulseDurSec * 1.15)
                        sin(PI * u).coerceAtLeast(0.0) * 0.14 * (1.0 - effHardness * 0.7)
                    } else 0.0
                    val stickAmt = if (patch.voice == DrumVoice.KICK) 0.015 else 0.03 + 0.09 * effHardness
                    val stickNoise = white * stickNoiseEnv * stickAmt
                    burstEnv *= burstStep
                    stickNoiseEnv *= stickDecayStep
                    pulse * 1.38 + stickNoise
                }
                ModalExciter.BRUSH_BURST -> {
                    val env = if (isClap) {
                        var bursts = 0.0
                        for (b in 0..3) {
                            if (t >= clapBurstStart[b]) {
                                if (!clapBurstStarted[b]) { clapBurstStarted[b] = true; clapBurstEnv[b] = 1.0 }
                                bursts += clapBurstEnv[b] * 0.72
                                clapBurstEnv[b] *= clapBurstStep
                            }
                        }
                        minOf(bursts + if (t >= clapBurstStart[3]) 0.45 * burstEnv else 0.0, 1.15)
                    } else if (isModalShaker) {
                        val x = t / shakerPeakSec
                        val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                        val beadMod = 0.68 + 0.62 * abs(white)
                        (swell * beadMod).coerceIn(0.0, 1.25)
                    } else {
                        burstEnv
                    }
                    val activeBurst = if (env > 1e-5) env else 0.0
                    burstEnv *= burstStep
                    white * activeBurst * (if (patch.voice == DrumVoice.SNARE || modalHatHpf != null) 1.25 else 0.75)
                }
                ModalExciter.PLUCK_WAVEGUIDE -> {
                    val pluckDur = pulseDurSec * 1.4
                    val pluckBurst = if (t < pluckDur) {
                        val phaseNorm = t / pluckDur
                        val win = 0.5 * (1.0 - cos(TWO_PI * phaseNorm))
                        // Zero-mean bipolar pluck excitation prevents DC drift in feedback loop
                        val bipolarPulse = sin(TWO_PI * phaseNorm)
                        (white * 0.65 + bipolarPulse * 0.45) * win
                    } else 0.0
                    burstEnv *= burstStep
                    pluckBurst * 1.35
                }
                ModalExciter.BOW_FRICTION -> {
                    val effectiveBurst = if (burstEnv > 1e-5) burstEnv else 0.0
                    val bowVel = (0.35 + 0.55 * effHardness) * effectiveBurst
                    val relVel = bowVel - lastModalOut * 0.85
                    val bowNoise = 0.045 * white * effectiveBurst
                    val slipStick = tanh(relVel * 3.2) * (0.28 * effectiveBurst + bowNoise)
                    burstEnv *= burstStep
                    slipStick
                }
            }

            // 2. Parallel 12-Mode Resonator Bank + Nonlinear Bronze Coupling + Acoustic Sub-Body / Beater / Resonant Head Doublet
            var modalSum = 0.0
            val nlCouple = if (useNonlinearModeCoupling) (lastModalOut * lastModalOut * 0.045 * dynamic).coerceAtMost(0.12) else 0.0
            for (m in 0 until modeCount) {
                val gain = modeGains[m]
                if (gain > 0.0 && (modeStopTicks == null || i < modeStopTicks[m])) {
                    val modeIn = if (m >= 3 && nlCouple > 0.0) exciterSig + nlCouple else exciterSig
                    modalSum += resonators[m].process(modeIn) * gain
                }
            }
            var modalOut = modalSum * modeNorm * 0.68
            if (useAcousticBody) {
                bodyPhase += TWO_PI * instHz * dt
                if (bodyPhase >= TWO_PI) bodyPhase -= TWO_PI
                val subThump = SynthAudioCommon.fastSinRad(bodyPhase) * bodyEnv *
                    (if (patch.voice == DrumVoice.KICK) 0.28 else 0.16) * (0.55 + 0.45 * dynamic)
                val beaterKnock = if (t < beaterDurSec) {
                    (0.5 * (1.0 - cos(TWO_PI * t / beaterDurSec))) *
                        SynthAudioCommon.fastSinRad(TWO_PI * beaterHz * t) * (0.12 + 0.18 * effHardness) * dynamic
                } else 0.0
                modalOut += subThump + beaterKnock
                bodyEnv *= bodyDecayStep
            }
            if (useResHeadDoublet) {
                resHeadPhase += TWO_PI * instHz * 0.968 * dt
                if (resHeadPhase >= TWO_PI) resHeadPhase -= TWO_PI
                modalOut += SynthAudioCommon.fastSinRad(resHeadPhase) * resHeadEnv * 0.11 * (0.60 + 0.40 * dynamic)
                resHeadEnv *= resHeadStep
            }
            lastModalOut = modalOut

            // 3. Frequency-compensated Karplus-Strong waveguide with continuous fractional reads
            val totalResonator = if (wgBuffer != null) {
                if (abs(instHz - cachedWgHz) > .001) {
                    val omega = TWO_PI * instHz / renderRate
                    val lpPhaseDelay = if (omega > 1e-6) atan2(wgDamp * sin(omega), 1.0 - wgDamp * cos(omega)) / omega else wgDamp / (1.0 - wgDamp)
                    val rawDelay = (renderRate / instHz - lpPhaseDelay).coerceIn(2.0, (WG_BUFFER_SIZE - 8).toDouble())
                    cachedWgIntDelay = rawDelay.toInt()
                    cachedWgFrac = rawDelay - cachedWgIntDelay
                    cachedWgHz = instHz
                }
                val intDelay = cachedWgIntDelay
                val frac = cachedWgFrac
                val tap0 = wgBuffer[(wgWriteIdx - intDelay) and WG_BUFFER_MASK]
                val tap1 = wgBuffer[(wgWriteIdx - intDelay - 1) and WG_BUFFER_MASK]
                val delayed = tap0 + (tap1 - tap0) * frac
                // Convex fractional reads stay bounded and continuous through integer-delay crossings.
                wgLpState += (1.0 - wgDamp) * (delayed - wgLpState)
                val apOut = wgLpState

                val rawLoopIn = exciterSig * 0.65 + apOut * wgFb
                val loopDc = rawLoopIn - wgDcPrevIn + wgDcCoeff * wgDcPrevOut
                wgDcPrevIn = rawLoopIn
                wgDcPrevOut = loopDc
                wgBuffer[wgWriteIdx] = loopDc.coerceIn(-2.0, 2.0)
                wgWriteIdx = (wgWriteIdx + 1) and WG_BUFFER_MASK

                modalOut * (1.0 - wgMix * 0.55) + apOut * wgMix * 1.15
            } else {
                modalOut
            }

            // 4. Sympathetic Snare Wire / African Dezze-Mirliton Buzz Layer + Hat/Shaker/Cowbell High-Pass Shaping
            val shapedResonator = when {
                modalHatHpf != null -> modalHatHpf.processHighPass(totalResonator) * 1.45
                modalShakerHpf != null -> modalShakerHpf.processHighPass(totalResonator) * 1.38
                modalCowbellHpf != null -> modalCowbellHpf.processHighPass(totalResonator) * 1.12
                else -> totalResonator
            }
            val withWires = if (wireMix > 0.0) {
                wireLowNoise += wireHpAlpha * (white - wireLowNoise)
                val hpWire = white - wireLowNoise
                wireHpLp += wireLpAlpha * (hpWire - wireHpLp)
                val rattle = (wireBpf?.processBandPass(wireHpLp) ?: wireHpLp) * 0.92 + wireHpLp * 0.08
                val activeWireEnv = if (isModalShaker) {
                    val x = t / shakerPeakSec
                    val swell = if (x > 0.0) x * (0.35 + 0.65 * sqrt(x)) * exp(1.35 * (1.0 - x)) else 0.0
                    swell.coerceIn(0.0, 1.0)
                } else if (wireEnv > 1e-5) wireEnv else 0.0
                wireEnv *= wireStep
                val absRes = abs(shapedResonator)
                resBuzzEnv += (if (absRes > resBuzzEnv) resBuzzAtk else resBuzzRel) * (absRes - resBuzzEnv)
                if (config != null) {
                    val mirlitonHarm = if (isMirlitonBody) {
                        val normRes = shapedResonator * outputGain
                        val reedDrive = 1.0 + wireMix * 3.2
                        (FastDspMath.fastTanh(normRes * reedDrive) - normRes) * invOutputGain * 0.35
                    } else 0.0
                    val sympBuzz = rattle * (resBuzzEnv * 1.90 + absRes * 1.20) * activeWireEnv * wireMix * 2.6
                    shapedResonator * (1.0 - wireMix * 0.16) + mirlitonHarm + sympBuzz
                } else {
                    val sympMod = if (patch.voice == DrumVoice.SNARE) {
                        val chatter = if (activeWireEnv < 0.24) {
                            1.0 + 0.32 * ((0.24 - activeWireEnv) / 0.24) * maxOf(0.0, white)
                        } else 1.0
                        (0.68 + 0.95 * resBuzzEnv + 0.22 * tanh(shapedResonator * 2.2)) * chatter
                    } else 1.0
                    shapedResonator * (1.0 - wireMix * 0.30) + rattle * sympMod * wireMix * activeWireEnv * 0.92
                }
            } else {
                shapedResonator
            }

            // 5. 4-Channel Hadamard FDN Acoustic Shell Cavity + Tone Low-Pass
            val shellOut = if (shellRoomMix > 0.0) {
                fdnLp0 += (1.0 - fdnDamp) * (fdnBuf0[fdnIdx0] - fdnLp0)
                fdnLp1 += (1.0 - fdnDamp) * (fdnBuf1[fdnIdx1] - fdnLp1)
                fdnLp2 += (1.0 - fdnDamp) * (fdnBuf2[fdnIdx2] - fdnLp2)
                fdnLp3 += (1.0 - fdnDamp) * (fdnBuf3[fdnIdx3] - fdnLp3)
                val h0 = 0.5 * (fdnLp0 + fdnLp1 + fdnLp2 + fdnLp3)
                val h1 = 0.5 * (fdnLp0 - fdnLp1 + fdnLp2 - fdnLp3)
                val h2 = 0.5 * (fdnLp0 + fdnLp1 - fdnLp2 - fdnLp3)
                val h3 = 0.5 * (fdnLp0 - fdnLp1 - fdnLp2 + fdnLp3)
                val inj = withWires * 0.5
                fdnBuf0[fdnIdx0] = inj + h0 * fdnFb
                fdnBuf1[fdnIdx1] = -inj + h1 * fdnFb
                fdnBuf2[fdnIdx2] = inj + h2 * fdnFb
                fdnBuf3[fdnIdx3] = -inj + h3 * fdnFb
                fdnIdx0 = if (fdnIdx0 + 1 >= fdnLen0) 0 else fdnIdx0 + 1
                fdnIdx1 = if (fdnIdx1 + 1 >= fdnLen1) 0 else fdnIdx1 + 1
                fdnIdx2 = if (fdnIdx2 + 1 >= fdnLen2) 0 else fdnIdx2 + 1
                fdnIdx3 = if (fdnIdx3 + 1 >= fdnLen3) 0 else fdnIdx3 + 1
                val fdnWet = 0.5 * (h0 + h1 - h2 + h3)
                withWires * (1.0 - shellRoomMix * 0.35) + fdnWet * shellRoomMix * 0.85
            } else withWires
            val cavity = if (config != null && config.cavityMix > 0f) {
                africanCavity!!.processBandPass(shellOut) * config.cavityMix * 0.35
            } else if (shellCavitySvf != null) {
                shellCavitySvf.processBandPass(shellOut) * 0.16
            } else 0.0
            val receiverOutput = if (africanTone != null) {
                africanTone.process(shellOut + cavity)
            } else {
                filtered += lpAlpha * ((shellOut + cavity) - filtered)
                filtered
            }

            val frame = i ushr oversampleShift
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val releaseNorm = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
            val release = 0.5 * (1.0 - cos(PI * releaseNorm))
            val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.015, 0f)
            val headroomScale = 0.72 / (1.0 + maxOf(0.0, patch.transientPunch.toDouble()) * 0.45)
            val refinedOut = voiceRefinement.process(receiverOutput, t, instHz.toDouble()) * headroomScale
            if (postChain.step(i, refinedOut, attack * release * level * velGain * punch * outputGain)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        checked()
        pcm[0] = 0
        pcm[pcm.lastIndex] = 0
        return SynthAudioCommon.trimRenderedTail(pcm)
    }

    /**
     * Generates a single genre- and voice-aware physical-modeling [ModalDrumPatch] with
     * varied geometry, exciter, strike position, stiffness, and waveguide balance.
     */
    fun randomPatch(
        voice: DrumVoice,
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): ModalDrumPatch {
        val targetGenre = resolveGenre(genre, random)
        val kit = generateRandomModalKit(
            genre = targetGenre,
            rootNote = rootNote,
            scale = scale,
            random = random,
            activePadIndices = emptySet()
        )
        val matching = kit.mapNotNull { it.modalPatch }.filter { it.voice == voice }
        return if (matching.isNotEmpty()) matching[random.nextInt(matching.size)] else kit.first().modalPatch!!
    }

    /**
     * Generates a 16-pad physical modeling & world drum/percussion kit tailored to [genre], [rootNote], and [scale].
     */
    fun generateRandomModalKit(
        genre: ModalDrumGenre = ModalDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = modalCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val pads = ArrayList<KitPad>(16)

        val vintage = when (targetGenre) {
            ModalDrumGenre.DANCEHALL_90S -> VintageMode.VINTAGE_12BIT
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> if (random.nextInt(4) == 0) VintageMode.LOFI_8BIT else VintageMode.CLEAN_16BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (targetGenre) {
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> DriveCharacter.WAVEFOLD
            ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.LATIN_TIMBALES -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()
        fun <T> pick(vararg items: T): T = items[random.nextInt(items.size)]

        // Pad 01: Key-Locked Modal Acoustic Kick (multi-archetype mallet, strike radius & damping)
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.CELTIC_BODHRAN -> random.nextDouble(270.0, 460.0).toFloat()
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> random.nextDouble(125.0, 195.0).toFloat()
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> random.nextDouble(95.0, 165.0).toFloat()
                ModalDrumGenre.CRYSTAL_GLASS_BOW -> random.nextDouble(220.0, 360.0).toFloat()
                else -> random.nextDouble(155.0, 275.0).toFloat()
            },
            geometry = when (targetGenre) {
                ModalDrumGenre.AMAPIANO_LOG -> ModalGeometry.TUBE_HOLLOW
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> pick(ModalGeometry.TUBE_HOLLOW, ModalGeometry.MEMBRANE_CIRCULAR)
                ModalDrumGenre.CRYSTAL_GLASS_BOW -> pick(ModalGeometry.BAR_MARIMBA, ModalGeometry.MEMBRANE_CIRCULAR)
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = if (targetGenre == ModalDrumGenre.MINIMAL_GLITCH_PHYS && random.nextInt(3) == 0) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(16.0, 34.0).toFloat(),
            damping = when (targetGenre) {
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> random.nextDouble(0.62, 0.85).toFloat()
                else -> random.nextDouble(0.45, 0.78).toFloat()
            },
            malletHardness = when (targetGenre) {
                ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.CRYSTAL_GLASS_BOW -> random.nextDouble(0.18, 0.42).toFloat()
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> random.nextDouble(0.62, 0.90).toFloat()
                else -> random.nextDouble(0.35, 0.76).toFloat()
            },
            pitchBendSemi = random.nextDouble(8.0, 20.0).toFloat(),
            pitchBendMs = random.nextDouble(16.0, 36.0).toFloat(),
            strikePosition = random.nextDouble(0.30, 0.49).toFloat(),
            stiffness = random.nextDouble(0.004, 0.024).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.34).toFloat(),
            waveguideMix = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) random.nextDouble(0.10, 0.24).toFloat() else 0f,
            toneHz = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) random.nextDouble(1600.0, 2600.0).toFloat() else random.nextDouble(2800.0, 4800.0).toFloat(),
            drive = random.nextDouble(0.12, 0.36).toFloat(),
            driveCharacter = driveChar,
            transientPunch = random.nextDouble(0.22, 0.44).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val kick1Label = when (targetGenre) {
            ModalDrumGenre.JAPANESE_TAIKO -> "Taiko ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran ${Sub808Synth.noteName(subKickMidi)}"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "JazzBd ${Sub808Synth.noteName(subKickMidi)}"
            else -> "MdlKick ${Sub808Synth.noteName(subKickMidi)}"
        }
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, modalPatch = kick1))

        // Pad 02: Modal Resonant / Dub / Bodhran Kick (scale-locked sub fundamental)
        val kick2 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi, subKickMidi, scale, 40f, 65f),
            decayMs = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) random.nextDouble(260.0, 440.0).toFloat() else random.nextDouble(210.0, 400.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.INDUSTRIAL_PIPE -> ModalGeometry.PLATE_METAL
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> ModalGeometry.BELL_BRONZE
                else -> pick(ModalGeometry.MEMBRANE_CIRCULAR, ModalGeometry.TUBE_HOLLOW)
            },
            exciter = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN && random.nextBoolean()) ModalExciter.BRUSH_BURST else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(22.0, 46.0).toFloat(),
            damping = random.nextDouble(0.40, 0.72).toFloat(),
            malletHardness = random.nextDouble(0.25, 0.65).toFloat(),
            pitchBendSemi = if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) random.nextDouble(4.0, 9.0).toFloat() else random.nextDouble(6.0, 15.0).toFloat(),
            pitchBendMs = random.nextDouble(22.0, 48.0).toFloat(),
            pitchBendUp = targetGenre == ModalDrumGenre.CELTIC_BODHRAN && random.nextBoolean(),
            strikePosition = random.nextDouble(0.18, 0.44).toFloat(),
            stiffness = random.nextDouble(0.006, 0.028).toFloat(),
            waveguideMix = if (targetGenre in setOf(ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS)) random.nextDouble(0.18, 0.34).toFloat() else random.nextDouble(0.04, 0.14).toFloat(),
            waveguideFeedback = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) 0.91f else random.nextDouble(0.82, 0.90).toFloat(),
            toneHz = random.nextDouble(2200.0, 3800.0).toFloat(),
            drive = random.nextDouble(0.14, 0.40).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(1, if (targetGenre == ModalDrumGenre.CELTIC_BODHRAN) "Tipper Kick" else "Reso Dub Kick", ShortArray(0), muteGroup = 0, modalPatch = kick2))

        // Pad 03: Genre-Differentiated Modal Snare (multi-archetype)
        val snareArche = random.nextInt(3)
        val snare = when (targetGenre) {
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(150.0, 205.0).toFloat(),
                decayMs = random.nextDouble(98.0, 175.0).toFloat(),
                geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(20.0, 34.0).toFloat() else random.nextDouble(15.0, 28.0).toFloat(),
                damping = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.52, 0.74).toFloat(),
                malletHardness = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(0.48, 0.72).toFloat() else random.nextDouble(0.32, 0.58).toFloat(),
                pitchBendSemi = random.nextDouble(3.0, 6.5).toFloat(),
                pitchBendMs = random.nextDouble(11.0, 20.0).toFloat(),
                wireMix = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(0.45, 0.72).toFloat() else random.nextDouble(0.26, 0.48).toFloat(),
                wireDecayMs = random.nextDouble(85.0, 155.0).toFloat(),
                wireHpHz = random.nextDouble(1700.0, 2500.0).toFloat(),
                strikePosition = random.nextDouble(0.16, 0.34).toFloat(),
                shellRoomMix = random.nextDouble(0.16, 0.32).toFloat(),
                toneHz = random.nextDouble(5200.0, 8800.0).toFloat(),
                drive = random.nextDouble(0.18, 0.34).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(205.0, 290.0).toFloat(),
                decayMs = random.nextDouble(130.0, 235.0).toFloat(),
                geometry = if (snareArche == 2) ModalGeometry.TUBE_HOLLOW else ModalGeometry.PLATE_METAL,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(32.0, 58.0).toFloat(),
                damping = random.nextDouble(0.22, 0.42).toFloat(),
                malletHardness = random.nextDouble(0.72, 0.94).toFloat(),
                pitchBendSemi = random.nextDouble(6.0, 11.0).toFloat(),
                pitchBendMs = random.nextDouble(14.0, 24.0).toFloat(),
                wireMix = random.nextDouble(0.42, 0.65).toFloat(),
                wireDecayMs = random.nextDouble(110.0, 185.0).toFloat(),
                wireHpHz = random.nextDouble(2400.0, 3400.0).toFloat(),
                strikePosition = random.nextDouble(0.12, 0.28).toFloat(),
                stiffness = random.nextDouble(0.015, 0.045).toFloat(),
                toneHz = random.nextDouble(10500.0, 14800.0).toFloat(),
                drive = random.nextDouble(0.22, 0.42).toFloat(),
                driveCharacter = driveChar,
                transientPunch = random.nextDouble(0.28, 0.48).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(195.0, 285.0).toFloat(),
                decayMs = random.nextDouble(68.0, 130.0).toFloat(),
                geometry = pick(ModalGeometry.PLATE_METAL, ModalGeometry.BAR_MARIMBA, ModalGeometry.TUBE_HOLLOW),
                exciter = if (random.nextBoolean()) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
                waveguideMix = random.nextDouble(0.22, 0.48).toFloat(),
                waveguideFeedback = random.nextDouble(0.86, 0.95).toFloat(),
                resonanceQ = random.nextDouble(26.0, 48.0).toFloat(),
                damping = random.nextDouble(0.32, 0.56).toFloat(),
                malletHardness = random.nextDouble(0.75, 0.95).toFloat(),
                wireMix = random.nextDouble(0.32, 0.58).toFloat(),
                wireDecayMs = random.nextDouble(55.0, 110.0).toFloat(),
                toneHz = random.nextDouble(8500.0, 14500.0).toFloat(),
                drive = random.nextDouble(0.18, 0.36).toFloat(),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(160.0, 240.0).toFloat(),
                decayMs = random.nextDouble(110.0, 215.0).toFloat(),
                geometry = if (snareArche == 2) ModalGeometry.TUBE_HOLLOW else ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(18.0, 38.0).toFloat(),
                damping = random.nextDouble(0.34, 0.65).toFloat(),
                malletHardness = random.nextDouble(0.48, 0.88).toFloat(),
                pitchBendSemi = random.nextDouble(4.0, 10.0).toFloat(),
                pitchBendMs = random.nextDouble(12.0, 24.0).toFloat(),
                wireMix = random.nextDouble(0.38, 0.72).toFloat(),
                wireDecayMs = random.nextDouble(90.0, 180.0).toFloat(),
                wireHpHz = random.nextDouble(1900.0, 3500.0).toFloat(),
                strikePosition = random.nextDouble(0.14, 0.34).toFloat(),
                shellRoomMix = random.nextDouble(0.12, 0.30).toFloat(),
                toneHz = random.nextDouble(7200.0, 13800.0).toFloat(),
                drive = random.nextDouble(0.14, 0.38).toFloat(),
                driveCharacter = driveChar,
                transientPunch = random.nextDouble(0.18, 0.38).toFloat(),
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        pads.add(KitPad(2, if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) "Brush Snare" else "Modal Snare", ShortArray(0), muteGroup = 0, modalPatch = snare))

        // Pad 04: Modal Brush / Hand Clap / Clack
        val clap = ModalDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(250.0, 410.0).toFloat(),
            decayMs = random.nextDouble(115.0, 225.0).toFloat(),
            geometry = when {
                targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.MINIMAL_GLITCH_PHYS) -> ModalGeometry.PLATE_METAL
                targetGenre == ModalDrumGenre.CELTIC_BODHRAN -> ModalGeometry.BAR_MARIMBA
                else -> pick(ModalGeometry.BAR_MARIMBA, ModalGeometry.MEMBRANE_CIRCULAR)
            },
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(14.0, 32.0).toFloat(),
            damping = random.nextDouble(0.36, 0.62).toFloat(),
            malletHardness = random.nextDouble(0.50, 0.85).toFloat(),
            wireMix = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) random.nextDouble(0.48, 0.68).toFloat() else random.nextDouble(0.34, 0.56).toFloat(),
            wireDecayMs = random.nextDouble(95.0, 195.0).toFloat(),
            wireHpHz = random.nextDouble(1600.0, 2600.0).toFloat(),
            toneHz = random.nextDouble(6200.0, 12500.0).toFloat(),
            drive = random.nextDouble(0.12, 0.28).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val clapLabel = when (targetGenre) {
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Brush Clap"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bone Clack"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Slap"
            ModalDrumGenre.LATIN_TIMBALES -> "Palmas Clap"
            else -> "Modal Clap"
        }
        pads.add(KitPad(3, clapLabel, ShortArray(0), muteGroup = 0, modalPatch = clap))

        // Pad 05: Modal Closed Hat / Shaker (Mute Group 1)
        val isWoodShaker = targetGenre in setOf(
            ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.DUB_ROOTS,
            ModalDrumGenre.LATIN_TIMBALES, ModalDrumGenre.CELTIC_BODHRAN
        )
        val hatClosed = ModalDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = if (isWoodShaker) random.nextDouble(580.0, 920.0).toFloat() else random.nextDouble(410.0, 720.0).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.MINIMAL_GLITCH_PHYS) random.nextDouble(24.0, 48.0).toFloat() else random.nextDouble(40.0, 72.0).toFloat(),
            geometry = if (isWoodShaker) ModalGeometry.BAR_MARIMBA else pick(ModalGeometry.PLATE_METAL, ModalGeometry.BELL_BRONZE),
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(22.0, 50.0).toFloat(),
            damping = if (isWoodShaker) random.nextDouble(0.38, 0.56).toFloat() else random.nextDouble(0.20, 0.36).toFloat(),
            malletHardness = random.nextDouble(0.60, 0.90).toFloat(),
            wireMix = if (isWoodShaker) random.nextDouble(0.56, 0.74).toFloat() else random.nextDouble(0.56, 0.74).toFloat(),
            wireDecayMs = random.nextDouble(38.0, 58.0).toFloat(),
            wireHpHz = if (isWoodShaker) 5400f else 6200f,
            toneHz = if (targetGenre == ModalDrumGenre.ACOUSTIC_JAZZ_KIT) random.nextDouble(9800.0, 14000.0).toFloat() else random.nextDouble(12500.0, 17400.0).toFloat(),
            drive = random.nextDouble(0.08, 0.22).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(4, if (isWoodShaker) "Seed Cl Hat" else "Plate Cl Hat", ShortArray(0), muteGroup = 1, modalPatch = hatClosed))

        // Pad 06: Modal Pedal Hat (Mute Group 1) - Foot-clamped chick articulation
        val hatPedal = hatClosed.copy(
            articulation = VoiceArticulation.PEDAL,
            decayMs = random.nextDouble(52.0, 92.0).toFloat(),
            wireDecayMs = random.nextDouble(48.0, 82.0).toFloat(),
            pitchBendSemi = -5f,
            pitchBendMs = 20f,
            damping = (hatClosed.damping + 0.18f).coerceAtMost(0.85f),
            attackMs = random.nextDouble(2.2, 4.2).toFloat(),
            toneHz = (hatClosed.toneHz * 0.78f).coerceIn(6800f, 13000f),
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(5, if (isWoodShaker) "Seed Pd Hat" else "Plate Pd Hat", ShortArray(0), muteGroup = 1, modalPatch = hatPedal))

        // Pad 07: Modal Open Hat / Ride (Mute Group 1)
        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(235.0, 440.0).toFloat(),
            wireMix = (hatClosed.wireMix * 0.78f).coerceIn(0.18f, 0.36f),
            wireDecayMs = random.nextDouble(190.0, 280.0).toFloat(),
            resonanceQ = random.nextDouble(34.0, 68.0).toFloat(),
            seed = nextSeed()
        ).validated()
        val openLabel = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) "Modal Ride" else "Plate Op Hat"
        pads.add(KitPad(6, openLabel, ShortArray(0), muteGroup = 1, modalPatch = hatOpen))

        // Pad 08: Sidestick / Rimshot / Clave (multi-archetype geometry & waveguide)
        val rimArche = random.nextInt(3)
        val rim = ModalDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = random.nextDouble(330.0, 560.0).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.LATIN_TIMBALES) random.nextDouble(45.0, 85.0).toFloat() else random.nextDouble(52.0, 115.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES, ModalDrumGenre.INDUSTRIAL_PIPE)) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = if (rimArche == 2) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
            waveguideMix = if (rimArche == 2) random.nextDouble(0.20, 0.42).toFloat() else 0f,
            resonanceQ = random.nextDouble(26.0, 56.0).toFloat(),
            damping = random.nextDouble(0.32, 0.56).toFloat(),
            malletHardness = random.nextDouble(0.72, 0.96).toFloat(),
            pitchBendSemi = random.nextDouble(3.0, 8.0).toFloat(),
            pitchBendMs = random.nextDouble(8.0, 16.0).toFloat(),
            strikePosition = random.nextDouble(0.08, 0.22).toFloat(),
            stiffness = random.nextDouble(0.018, 0.055).toFloat(),
            shellRoomMix = random.nextDouble(0.10, 0.24).toFloat(),
            toneHz = random.nextDouble(7500.0, 12500.0).toFloat(),
            drive = random.nextDouble(0.12, 0.28).toFloat(),
            articulation = if (rimArche == 0) VoiceArticulation.SIDESTICK else VoiceArticulation.STANDARD,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val rimLabel = when (targetGenre) {
            ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> "Timbale Rim"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran Rim"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Tap"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Clack"
            else -> "Maple Rimshot"
        }
        pads.add(KitPad(7, rimLabel, ShortArray(0), muteGroup = 0, modalPatch = rim))

        // Pad 09: Conga / Bayan / Bongo / Bowed Low Perc (scale-tuned)
        val bayanMidi = scale.octaveNote(subKickMidi, 2)
        val conga = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(bayanMidi).toFloat(),
            decayMs = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) random.nextDouble(280.0, 520.0).toFloat() else random.nextDouble(185.0, 370.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.CRYSTAL_GLASS_BOW -> ModalGeometry.BAR_MARIMBA
                ModalDrumGenre.MINIMAL_GLITCH_PHYS -> pick(ModalGeometry.TUBE_HOLLOW, ModalGeometry.BELL_BRONZE)
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(20.0, 44.0).toFloat(),
            damping = random.nextDouble(0.32, 0.60).toFloat(),
            malletHardness = random.nextDouble(0.38, 0.68).toFloat(),
            pitchBendSemi = random.nextDouble(2.5, 9.0).toFloat(),
            pitchBendMs = random.nextDouble(32.0, 65.0).toFloat(),
            strikePosition = random.nextDouble(0.18, 0.40).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.30).toFloat(),
            toneHz = random.nextDouble(4400.0, 7600.0).toFloat(),
            drive = random.nextDouble(0.10, 0.24).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val congaLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Bayan"
            ModalDrumGenre.BAILE_ATABAQUE -> "Atabaque Low"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Bass"
            ModalDrumGenre.LATIN_TIMBALES -> "Tumba Conga"
            ModalDrumGenre.CELTIC_BODHRAN -> "Frame Bass"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Glass Lo"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Floor Brush"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Pluck Pipe"
            else -> "Modal Conga"
        }
        pads.add(KitPad(8, congaLabel, ShortArray(0), muteGroup = 0, modalPatch = conga))

        // Pad 10: Tabla / Talking Drum / Cuica / Bongo Macho (Expressive Pitch-Bend, scale-5th tuned)
        val isSqueezeUp = targetGenre in setOf(ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.CELTIC_BODHRAN)
        val dayanMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val talkingDrum = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(dayanMidi).toFloat(),
            decayMs = random.nextDouble(210.0, 410.0).toFloat(),
            geometry = if (targetGenre == ModalDrumGenre.CRYSTAL_GLASS_BOW) ModalGeometry.BELL_BRONZE else ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = if (targetGenre in setOf(ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(24.0, 52.0).toFloat(),
            damping = random.nextDouble(0.26, 0.48).toFloat(),
            malletHardness = random.nextDouble(0.45, 0.78).toFloat(),
            pitchBendSemi = random.nextDouble(6.0, 15.0).toFloat(),
            pitchBendMs = random.nextDouble(68.0, 165.0).toFloat(),
            pitchBendUp = isSqueezeUp,
            strikePosition = random.nextDouble(0.22, 0.42).toFloat(),
            shellRoomMix = random.nextDouble(0.14, 0.28).toFloat(),
            toneHz = random.nextDouble(5200.0, 8800.0).toFloat(),
            drive = random.nextDouble(0.12, 0.26).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val talkLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Dayan"
            ModalDrumGenre.AFRO_TALKING -> "Talking Drum"
            ModalDrumGenre.BAILE_ATABAQUE -> "Cuica Bend"
            ModalDrumGenre.LATIN_TIMBALES -> "Bongo Macho"
            ModalDrumGenre.CELTIC_BODHRAN -> "Bodhran Bend"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Glass Hi"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Bend Waveguide"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Rack Tom Jazz"
            else -> "Bend Conga"
        }
        pads.add(KitPad(9, talkLabel, ShortArray(0), muteGroup = 0, modalPatch = talkingDrum))

        // Pad 11: Hollow Woodblock / Log Drum / Clave / Hyoshigi (scale-locked)
        val woodLogTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 1 else 3)
        val isPluckLog = targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS) || random.nextInt(4) == 0
        val woodLog = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(
                woodLogTargetMidi, subKickMidi, scale,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 95f else 360f,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 180f else 660f
            ),
            decayMs = if (targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.CRYSTAL_GLASS_BOW)) random.nextDouble(230.0, 440.0).toFloat() else random.nextDouble(115.0, 210.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.MINIMAL_GLITCH_PHYS)) ModalGeometry.TUBE_HOLLOW else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.MALLET_IMPULSE,
            waveguideMix = if (isPluckLog) random.nextDouble(0.28, 0.46).toFloat() else 0f,
            waveguideFeedback = random.nextDouble(0.88, 0.945).toFloat(),
            waveguideDamp = random.nextDouble(0.18, 0.42).toFloat(),
            resonanceQ = random.nextDouble(30.0, 68.0).toFloat(),
            damping = random.nextDouble(0.30, 0.54).toFloat(),
            malletHardness = random.nextDouble(0.62, 0.92).toFloat(),
            pitchBendSemi = if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) random.nextDouble(5.0, 9.0).toFloat() else 0f,
            pitchBendMs = 24f,
            strikePosition = random.nextDouble(0.15, 0.42).toFloat(),
            toneHz = random.nextDouble(5200.0, 9200.0).toFloat(),
            drive = random.nextDouble(0.14, 0.30).toFloat(),
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val woodLabel = when (targetGenre) {
            ModalDrumGenre.AMAPIANO_LOG -> "Log Drum"
            ModalDrumGenre.JAPANESE_TAIKO -> "Hyoshigi"
            ModalDrumGenre.LATIN_TIMBALES -> "Rosewood Clave"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Marimba"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Pluck Ping"
            ModalDrumGenre.CELTIC_BODHRAN -> "Boxwood Clack"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Jazz Woodblock"
            else -> "Modal Wood"
        }
        pads.add(KitPad(10, woodLabel, ShortArray(0), muteGroup = 0, modalPatch = woodLog))

        // Pad 12: Bronze Gong / Bell / Anvil Pipe / Agogo / Temple Chime
        val isIndustrialPipe = targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS)
        val metalBell = ModalDrumPatch(
            voice = DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW -> random.nextDouble(240.0, 440.0).toFloat()
                ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> random.nextDouble(310.0, 580.0).toFloat()
                else -> random.nextDouble(460.0, 760.0).toFloat()
            },
            decayMs = if (targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) random.nextDouble(420.0, 780.0).toFloat() else random.nextDouble(160.0, 340.0).toFloat(),
            geometry = if (isIndustrialPipe) ModalGeometry.PLATE_METAL else ModalGeometry.BELL_BRONZE,
            exciter = if ((targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.CRYSTAL_GLASS_BOW)) && random.nextBoolean()) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(42.0, 98.0).toFloat(),
            damping = random.nextDouble(0.14, 0.34).toFloat(),
            malletHardness = random.nextDouble(0.68, 0.94).toFloat(),
            waveguideMix = if (isIndustrialPipe) random.nextDouble(0.32, 0.52).toFloat() else 0f,
            waveguideFeedback = 0.975f,
            strikePosition = random.nextDouble(0.14, 0.32).toFloat(),
            stiffness = if (isIndustrialPipe) random.nextDouble(0.022, 0.048).toFloat() else random.nextDouble(0.008, 0.022).toFloat(),
            shellRoomMix = random.nextDouble(0.18, 0.34).toFloat(),
            toneHz = random.nextDouble(9500.0, 14500.0).toFloat(),
            drive = if (isIndustrialPipe) random.nextDouble(0.26, 0.44).toFloat() else random.nextDouble(0.10, 0.24).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Bronze Gong"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Pipe"
            ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.LATIN_TIMBALES -> "Agogo Bell"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Temple Chime"
            ModalDrumGenre.CELTIC_BODHRAN -> "Silver Spoons"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Pipe"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Ride Bell"
            else -> "Modal Bell"
        }
        pads.add(KitPad(11, bellLabel, ShortArray(0), muteGroup = 0, modalPatch = metalBell))

        // Pads 13..16: 4 Physical Modeling World Drum & Percussion Voices (Frame Ghost Snare, Caxixi/Ganza Shaker, Kendang/Timbale Tom, Bronze/Plate Cymbal)
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * random.nextDouble(1.25, 1.50).toFloat()).coerceIn(210f, 355f),
            decayMs = random.nextDouble(55.0, 108.0).toFloat(),
            wireMix = (snare.wireMix * 1.05f).coerceIn(0.24f, 0.62f),
            wireDecayMs = random.nextDouble(50.0, 100.0).toFloat(),
            malletHardness = random.nextDouble(0.58, 0.84).toFloat(),
            strikePosition = random.nextDouble(0.10, 0.22).toFloat(),
            drive = (snare.drive * 0.75f).coerceIn(0f, 0.7f),
            articulation = if (targetGenre in setOf(
                    ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.ACOUSTIC_JAZZ_KIT
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareLabel = when (targetGenre) {
            ModalDrumGenre.CARIBBEAN_STEEL -> "Timbale Ghost"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Rim Ghost"
            ModalDrumGenre.TABLA_INDIAN -> "Dayan Ghost"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Brush Ghost"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Pipe Ghost"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shimedaiko"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Ghost"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Ghost"
            ModalDrumGenre.BAILE_ATABAQUE -> "Caixa Ghost"
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Ghost"
            ModalDrumGenre.CELTIC_BODHRAN -> "Tipper Ghost"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Felt Ghost"
            ModalDrumGenre.LATIN_TIMBALES -> "Cascara Ghost"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Wave Ghost"
            ModalDrumGenre.ANY -> "Modal Ghost"
        }

        val isMetalShaker = targetGenre in setOf(
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.GAMELAN_BRONZE,
            ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.MINIMAL_GLITCH_PHYS
        )
        val shaker = ModalDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(500.0, 920.0).toFloat(),
            decayMs = random.nextDouble(72.0, 150.0).toFloat(),
            geometry = if (isMetalShaker) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(12.0, 26.0).toFloat(),
            damping = if (isMetalShaker) random.nextDouble(0.28, 0.44).toFloat() else random.nextDouble(0.42, 0.62).toFloat(),
            malletHardness = random.nextDouble(0.48, 0.78).toFloat(),
            wireMix = random.nextDouble(0.42, 0.62).toFloat(),
            wireDecayMs = random.nextDouble(70.0, 145.0).toFloat(),
            wireHpHz = random.nextDouble(3800.0, 6600.0).toFloat(),
            shellRoomMix = random.nextDouble(0.12, 0.24).toFloat(),
            toneHz = random.nextDouble(8200.0, 13200.0).toFloat(),
            attackMs = random.nextDouble(5.0, 14.0).toFloat(),
            drive = random.nextDouble(0.08, 0.20).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed()
        ).validated()
        val shakerLabel = when (targetGenre) {
            ModalDrumGenre.BAILE_ATABAQUE -> "Ganza Shaker"
            ModalDrumGenre.AFRO_TALKING -> "Shekere"
            ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.CARIBBEAN_STEEL -> "Caxixi"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Maraca"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Metal Rattle"
            ModalDrumGenre.TABLA_INDIAN -> "Ghungroo"
            ModalDrumGenre.GAMELAN_BRONZE -> "Kecer Shaker"
            ModalDrumGenre.JAPANESE_TAIKO -> "Suzu Rattle"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Soft Shaker"
            ModalDrumGenre.CELTIC_BODHRAN -> "Spoon Rattle"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Glass Bead Shk"
            ModalDrumGenre.LATIN_TIMBALES -> "Guiro Shaker"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Grain Shk"
            ModalDrumGenre.ANY -> "Modal Shaker"
        }

        val modalTomTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, 15)
        val tomExciter = if (targetGenre == ModalDrumGenre.MINIMAL_GLITCH_PHYS && random.nextBoolean()) {
            ModalExciter.PLUCK_WAVEGUIDE
        } else {
            ModalExciter.MALLET_IMPULSE
        }
        val tom = ModalDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = percussionScaleHz(modalTomTargetMidi, subKickMidi, scale, 125f, 235f),
            decayMs = random.nextDouble(155.0, 325.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.MINIMAL_GLITCH_PHYS -> ModalGeometry.TUBE_HOLLOW
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = tomExciter,
            waveguideMix = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.24, 0.44).toFloat() else 0f,
            waveguideFeedback = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.92, 0.965).toFloat() else 0.965f,
            waveguideDamp = if (tomExciter == ModalExciter.PLUCK_WAVEGUIDE) random.nextDouble(0.22, 0.40).toFloat() else 0.35f,
            resonanceQ = random.nextDouble(18.0, 40.0).toFloat(),
            damping = random.nextDouble(0.32, 0.56).toFloat(),
            malletHardness = random.nextDouble(0.42, 0.78).toFloat(),
            pitchBendSemi = random.nextDouble(4.0, 12.0).toFloat(),
            pitchBendMs = random.nextDouble(20.0, 50.0).toFloat(),
            strikePosition = random.nextDouble(0.20, 0.38).toFloat(),
            shellRoomMix = random.nextDouble(0.16, 0.32).toFloat(),
            toneHz = random.nextDouble(4000.0, 9000.0).toFloat(),
            drive = random.nextDouble(0.12, 0.26).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val tomLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Tom"
            ModalDrumGenre.BAILE_ATABAQUE -> "Surdo Tom"
            ModalDrumGenre.TABLA_INDIAN -> "Dholak Tom"
            ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S, ModalDrumGenre.LATIN_TIMBALES -> "Timbale Tom"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shime Tom"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Spring Tom"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Tom"
            ModalDrumGenre.AMAPIANO_LOG -> "Hollow Log Tom"
            ModalDrumGenre.DUB_ROOTS -> "Nyabinghi Tom"
            ModalDrumGenre.NEO_SOUL_WOOD -> "Maple Tom"
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Calfskin Tom"
            ModalDrumGenre.CELTIC_BODHRAN -> "Frame Tom"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Tom"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Wave Tom"
            ModalDrumGenre.ANY -> "Modal Tom"
        }

        val isLongRide = targetGenre in setOf(
            ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS,
            ModalDrumGenre.ACOUSTIC_JAZZ_KIT, ModalDrumGenre.CRYSTAL_GLASS_BOW
        )
        val cymbal = ModalDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(460.0, 860.0).toFloat(),
            decayMs = if (isLongRide) random.nextDouble(420.0, 740.0).toFloat() else random.nextDouble(250.0, 460.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.TABLA_INDIAN, ModalDrumGenre.CRYSTAL_GLASS_BOW)) {
                ModalGeometry.BELL_BRONZE
            } else {
                ModalGeometry.PLATE_METAL
            },
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(40.0, 82.0).toFloat(),
            damping = random.nextDouble(0.14, 0.28).toFloat(),
            malletHardness = random.nextDouble(0.68, 0.92).toFloat(),
            wireMix = random.nextDouble(0.18, 0.34).toFloat(),
            wireDecayMs = random.nextDouble(180.0, 260.0).toFloat(),
            wireHpHz = random.nextDouble(6000.0, 7800.0).toFloat(),
            waveguideMix = random.nextDouble(0.14, 0.30).toFloat(),
            waveguideFeedback = 0.97f,
            waveguideDamp = random.nextDouble(0.18, 0.34).toFloat(),
            stiffness = random.nextDouble(0.05, 0.11).toFloat(),
            strikePosition = random.nextDouble(0.12, 0.28).toFloat(),
            shellRoomMix = random.nextDouble(0.16, 0.28).toFloat(),
            toneHz = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT)) random.nextDouble(10500.0, 13200.0).toFloat() else random.nextDouble(13800.0, 17200.0).toFloat(),
            drive = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) 0.28f else random.nextDouble(0.10, 0.22).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (isLongRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kempul Crash"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Crash"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> "Warm Ride"
            ModalDrumGenre.CARIBBEAN_STEEL -> "Splash Pan"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Splash"
            ModalDrumGenre.JAPANESE_TAIKO -> "Chappa Cym"
            ModalDrumGenre.AFRO_TALKING -> "Cymbal Wash"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Splash"
            ModalDrumGenre.BAILE_ATABAQUE -> "Prato Crash"
            ModalDrumGenre.TABLA_INDIAN -> "Manjira Crash"
            ModalDrumGenre.CELTIC_BODHRAN -> "Celtic Chime"
            ModalDrumGenre.CRYSTAL_GLASS_BOW -> "Bowed Splash"
            ModalDrumGenre.LATIN_TIMBALES -> "Plato Splash"
            ModalDrumGenre.MINIMAL_GLITCH_PHYS -> "Micro Plate"
            ModalDrumGenre.ANY -> "Modal Cymbal"
        }

        val upperModalPads = listOf(
            ghostSnare to ghostSnareLabel,
            shaker to shakerLabel,
            tom to tomLabel,
            cymbal to cymbalLabel
        )
        upperModalPads.forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIndex = padIdx,
                    name = label,
                    pcm = ShortArray(0),
                    muteGroup = 0,
                    modalPatch = patch
                )
            )
        }

        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.modalPatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
