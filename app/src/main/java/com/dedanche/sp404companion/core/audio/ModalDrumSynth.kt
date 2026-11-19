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
    AFRO_TALKING("Afro Talking Drum & Djembe", "Afro Modal", "Pitch-bending talking drum, djembe ghosts, shekere & cymbal wash"),
    AMAPIANO_LOG("Amapiano Log & Perc", "Amapiano", "Woody hollow log drums, log ghosts, caxixi shakers & log splashes"),
    BAILE_ATABAQUE("Baile Atabaque & Cuica", "Baile Modal", "Chesty atabaque drum, caixa ghosts, ganza shakers & surdo toms"),
    CARIBBEAN_STEEL("Caribbean Steel Pan", "Steel Pan", "Steel-pan resonators, timbale ghosts, caxixi & splash pans"),
    DANCEHALL_90S("90s Dancehall / Timbale", "90s Dancehall", "Crackling timbales, bongo/conga riddim shells, cabasa & 12-bit rims"),
    DUB_ROOTS("Dub & Nyabinghi", "Dub Modal", "Deep acoustic kick, brush ghosts, nyabinghi toms & warm rides"),
    GAMELAN_BRONZE("Gamelan & Bronze Gong", "Gamelan", "Shimmering bronze gongs, kecer shakers, kendang toms & kempul crashes"),
    INDUSTRIAL_PIPE("Industrial Pipe & Anvil", "Pipe/Anvil", "Metallic waveguide pipes, metal rattles, spring toms & anvil crashes"),
    JAPANESE_TAIKO("Japanese Taiko & Rim", "Taiko", "Thunderous odaiko membrane, shimedaiko, suzu rattles & chappa cymbals"),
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
        val qScaleFactor = sqrt((baseQ / 32.0).coerceIn(0.6, 1.35))
        val tailFactor = if (patch.voice == DrumVoice.SHAKER) 2.6 else 5.4
        val modalTail = decaySec * qScaleFactor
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

        // 12-Mode Parallel Bessel/Bar/Plate Resonator Bank with physical Q_m and spatial strike weighting
        val ratios = patch.geometry.ratios
        val isModalHatOrCymbal = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        val isModalCowbell = patch.voice == DrumVoice.COWBELL
        val modalHatHpf = if (isModalHatOrCymbal) {
            val hpfHz = if (patch.voice == DrumVoice.CYMBAL) 2600.0 else 3800.0
            ResonantSvf(hpfHz, 0.85, renderRate)
        } else null
        val modalCowbellHpf = if (isModalCowbell) {
            ResonantSvf((baseHz * 0.78).coerceIn(300.0, 560.0), 0.75, renderRate)
        } else null
        val modeTaus = DoubleArray(modeCount) { m ->
            (decaySec / (1.0 + m * (0.42 + 1.85 * damping))).coerceAtLeast(0.004)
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
            ((0.08 + 18.0 * modeTaus[m] * qScaleFactor * geomQBoosts[m]) * renderRate).toInt().coerceAtMost(length * oversample)
        } else null
        val resonators = Array(modeCount) { m ->
            val modeFreq = (startInstHz * modeStretch[m]).coerceIn(24.0, 18500.0)
            val qM = (PI * modeFreq * modeTaus[m] * qScaleFactor * geomQBoosts[m]).coerceIn(1.5, 4000.0)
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

        // 4-Channel Hadamard Feedback Delay Network (FDN) acoustic cavity resonator
        val fdnScale = oversample / 2
        val fdnLen0 = 137 * fdnScale
        val fdnLen1 = 211 * fdnScale
        val fdnLen2 = 307 * fdnScale
        val fdnLen3 = 439 * fdnScale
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
                        val qM = (PI * mf * modeTaus[m] * qScaleFactor * geomQBoosts[m]).coerceIn(1.5, 4000.0)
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
                    val pulse = if (t < pulseDurSec) {
                        0.5 * (1.0 - cos(TWO_PI * (t / pulseDurSec)))
                    } else 0.0
                    val stickAmt = if (patch.voice == DrumVoice.KICK) 0.015 else 0.03 + 0.09 * effHardness
                    val stickNoise = white * stickNoiseEnv * stickAmt
                    burstEnv *= burstStep
                    stickNoiseEnv *= stickDecayStep
                    pulse * 1.35 + stickNoise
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
                    } else {
                        burstEnv
                    }
                    val activeBurst = if (env > 1e-5) env else 0.0
                    burstEnv *= burstStep
                    white * activeBurst * 0.75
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

            // 2. Parallel 12-Mode Resonator Bank
            var modalSum = 0.0
            for (m in 0 until modeCount) {
                val gain = modeGains[m]
                if (gain > 0.0 && (modeStopTicks == null || i < modeStopTicks[m])) {
                    modalSum += resonators[m].process(exciterSig) * gain
                }
            }
            val modalOut = modalSum * modeNorm * 0.68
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

            // 4. Sympathetic Snare Wire / African Dezze-Mirliton Buzz Layer + Hat/Cowbell High-Pass Shaping
            val shapedResonator = when {
                modalHatHpf != null -> modalHatHpf.processHighPass(totalResonator) * 1.45
                modalCowbellHpf != null -> modalCowbellHpf.processHighPass(totalResonator) * 1.12
                else -> totalResonator
            }
            val withWires = if (wireMix > 0.0) {
                wireLowNoise += wireHpAlpha * (white - wireLowNoise)
                val hpWire = white - wireLowNoise
                wireHpLp += wireLpAlpha * (hpWire - wireHpLp)
                val rattle = (wireBpf?.processBandPass(wireHpLp) ?: wireHpLp) * 0.92 + wireHpLp * 0.08
                val activeWireEnv = if (wireEnv > 1e-5) wireEnv else 0.0
                wireEnv *= wireStep
                if (config != null) {
                    val absRes = abs(shapedResonator)
                    resBuzzEnv += (if (absRes > resBuzzEnv) resBuzzAtk else resBuzzRel) * (absRes - resBuzzEnv)
                    val mirlitonHarm = if (isMirlitonBody) {
                        val normRes = shapedResonator * outputGain
                        val reedDrive = 1.0 + wireMix * 3.2
                        (FastDspMath.fastTanh(normRes * reedDrive) - normRes) * invOutputGain * 0.35
                    } else 0.0
                    val sympBuzz = rattle * (resBuzzEnv * 1.90 + absRes * 1.20) * activeWireEnv * wireMix * 2.6
                    shapedResonator * (1.0 - wireMix * 0.16) + mirlitonHarm + sympBuzz
                } else {
                    val sympMod = if (patch.voice == DrumVoice.SNARE) (1.0 + 0.24 * tanh(shapedResonator * 2.2)) else 1.0
                    shapedResonator * (1.0 - wireMix * 0.30) + rattle * sympMod * wireMix * activeWireEnv * 0.90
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
            val cavity = if (config != null && config.cavityMix > 0f) africanCavity!!.processBandPass(shellOut) * config.cavityMix * 0.35 else 0.0
            val receiverOutput = if (africanTone != null) {
                africanTone.process(shellOut + cavity)
            } else {
                filtered += lpAlpha * (shellOut - filtered)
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

        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (targetGenre) {
            ModalDrumGenre.INDUSTRIAL_PIPE -> DriveCharacter.WAVEFOLD
            ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.JAPANESE_TAIKO -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFF).toInt()

        // Pad 01: Key-Locked Modal Acoustic Kick
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                ModalDrumGenre.JAPANESE_TAIKO -> random.nextDouble(280.0, 440.0).toFloat()
                ModalDrumGenre.NEO_SOUL_WOOD -> random.nextDouble(125.0, 185.0).toFloat()
                else -> random.nextDouble(160.0, 260.0).toFloat()
            },
            geometry = if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) ModalGeometry.TUBE_HOLLOW else ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(18.0, 30.0).toFloat(),
            damping = random.nextDouble(0.55, 0.80).toFloat(),
            malletHardness = if (targetGenre == ModalDrumGenre.NEO_SOUL_WOOD) 0.25f else random.nextDouble(0.40, 0.72).toFloat(),
            pitchBendSemi = random.nextDouble(10.0, 18.0).toFloat(),
            pitchBendMs = random.nextDouble(18.0, 32.0).toFloat(),
            strikePosition = 0.45f,
            stiffness = 0.01f,
            shellRoomMix = 0.22f,
            toneHz = if (targetGenre == ModalDrumGenre.NEO_SOUL_WOOD) 1900f else 3600f,
            drive = random.nextDouble(0.14, 0.34).toFloat(),
            driveCharacter = driveChar,
            transientPunch = 0.30f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val kick1Label = if (targetGenre == ModalDrumGenre.JAPANESE_TAIKO) "Taiko ${Sub808Synth.noteName(subKickMidi)}" else "MdlKick ${Sub808Synth.noteName(subKickMidi)}"
        pads.add(KitPad(0, kick1Label, ShortArray(0), muteGroup = 0, modalPatch = kick1))

        // Pad 02: Modal Resonant / Dub Kick (scale-locked sub fundamental)
        val kick2 = ModalDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi, subKickMidi, scale, 40f, 65f),
            decayMs = random.nextDouble(230.0, 390.0).toFloat(),
            geometry = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) ModalGeometry.PLATE_METAL else ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(24.0, 42.0).toFloat(),
            damping = random.nextDouble(0.45, 0.70).toFloat(),
            malletHardness = random.nextDouble(0.30, 0.60).toFloat(),
            pitchBendSemi = random.nextDouble(6.0, 14.0).toFloat(),
            pitchBendMs = random.nextDouble(24.0, 42.0).toFloat(),
            waveguideMix = if (targetGenre in setOf(ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.INDUSTRIAL_PIPE)) 0.24f else 0.08f,
            waveguideFeedback = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) 0.90f else 0.85f,
            toneHz = 2800f,
            drive = random.nextDouble(0.16, 0.38).toFloat(),
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(1, "Reso Dub Kick", ShortArray(0), muteGroup = 0, modalPatch = kick2))

        // Pad 03: Genre-Differentiated Modal Snare
        val snare = when (targetGenre) {
            ModalDrumGenre.NEO_SOUL_WOOD -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(155.0, 195.0).toFloat(),
                decayMs = random.nextDouble(105.0, 165.0).toFloat(),
                geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(16.0, 26.0).toFloat(),
                damping = 0.62f,
                malletHardness = 0.38f,
                pitchBendSemi = 4f,
                pitchBendMs = 14f,
                wireMix = 0.30f,
                wireDecayMs = 90f,
                wireHpHz = 1900f,
                toneHz = 5400f,
                drive = 0.22f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(210.0, 280.0).toFloat(),
                decayMs = random.nextDouble(140.0, 230.0).toFloat(),
                geometry = ModalGeometry.PLATE_METAL,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(34.0, 56.0).toFloat(),
                damping = 0.28f,
                malletHardness = 0.88f,
                pitchBendSemi = 8f,
                pitchBendMs = 18f,
                wireMix = 0.52f,
                wireDecayMs = 140f,
                wireHpHz = 2800f,
                toneHz = 13500f,
                drive = 0.34f,
                driveCharacter = driveChar,
                transientPunch = 0.35f,
                vintageMode = vintage,
                seed = nextSeed()
            )
            else -> ModalDrumPatch(
                voice = DrumVoice.SNARE,
                fundamentalHz = random.nextDouble(165.0, 230.0).toFloat(),
                decayMs = random.nextDouble(120.0, 210.0).toFloat(),
                geometry = ModalGeometry.MEMBRANE_CIRCULAR,
                exciter = ModalExciter.MALLET_IMPULSE,
                resonanceQ = random.nextDouble(20.0, 36.0).toFloat(),
                damping = random.nextDouble(0.38, 0.62).toFloat(),
                malletHardness = random.nextDouble(0.55, 0.85).toFloat(),
                pitchBendSemi = random.nextDouble(4.0, 9.0).toFloat(),
                pitchBendMs = 16f,
                wireMix = random.nextDouble(0.42, 0.70).toFloat(),
                wireDecayMs = random.nextDouble(95.0, 175.0).toFloat(),
                wireHpHz = random.nextDouble(2000.0, 3400.0).toFloat(),
                toneHz = random.nextDouble(7500.0, 13500.0).toFloat(),
                drive = random.nextDouble(0.15, 0.35).toFloat(),
                driveCharacter = driveChar,
                transientPunch = 0.25f,
                vintageMode = vintage,
                seed = nextSeed()
            )
        }.validated()
        pads.add(KitPad(2, "Modal Snare", ShortArray(0), muteGroup = 0, modalPatch = snare))

        // Pad 04: Modal Brush / Hand Clap
        val clap = ModalDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(260.0, 390.0).toFloat(),
            decayMs = random.nextDouble(130.0, 220.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.GAMELAN_BRONZE)) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(14.0, 28.0).toFloat(),
            damping = 0.50f,
            wireMix = if (targetGenre == ModalDrumGenre.NEO_SOUL_WOOD) 0.55f else 0.42f,
            wireDecayMs = random.nextDouble(110.0, 190.0).toFloat(),
            wireHpHz = 1800f,
            toneHz = random.nextDouble(6500.0, 12000.0).toFloat(),
            drive = 0.16f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val clapLabel = if (targetGenre == ModalDrumGenre.NEO_SOUL_WOOD) "Brush Clap" else "Modal Clap"
        pads.add(KitPad(3, clapLabel, ShortArray(0), muteGroup = 0, modalPatch = clap))

        // Pad 05: Modal Closed Hat / Shaker (Mute Group 1)
        val isWoodShaker = targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.DUB_ROOTS)
        val hatClosed = ModalDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = if (isWoodShaker) random.nextDouble(620.0, 880.0).toFloat() else random.nextDouble(420.0, 680.0).toFloat(),
            decayMs = random.nextDouble(44.0, 68.0).toFloat(),
            geometry = if (isWoodShaker) ModalGeometry.BAR_MARIMBA else ModalGeometry.PLATE_METAL,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(22.0, 45.0).toFloat(),
            damping = if (isWoodShaker) 0.44f else 0.28f,
            wireMix = if (isWoodShaker) 0.62f else 0.56f,
            wireDecayMs = 46f,
            wireHpHz = if (isWoodShaker) 5400f else 6200f,
            toneHz = random.nextDouble(12500.0, 17000.0).toFloat(),
            drive = 0.10f,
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
            decayMs = random.nextDouble(240.0, 420.0).toFloat(),
            wireMix = (hatClosed.wireMix * 0.78f).coerceIn(0.18f, 0.34f),
            wireDecayMs = 220f,
            resonanceQ = random.nextDouble(34.0, 64.0).toFloat(),
            seed = nextSeed()
        ).validated()
        val openLabel = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS)) "Modal Ride" else "Plate Op Hat"
        pads.add(KitPad(6, openLabel, ShortArray(0), muteGroup = 1, modalPatch = hatOpen))

        // Pad 08: Maple Sidestick / Rimshot
        val rim = ModalDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = random.nextDouble(340.0, 520.0).toFloat(),
            decayMs = random.nextDouble(55.0, 110.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S)) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(28.0, 52.0).toFloat(),
            damping = 0.42f,
            malletHardness = 0.85f,
            pitchBendSemi = 5f,
            pitchBendMs = 10f,
            strikePosition = 0.12f,
            stiffness = 0.035f,
            shellRoomMix = 0.16f,
            toneHz = 9500f,
            drive = 0.18f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        pads.add(KitPad(7, if (targetGenre in setOf(ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S)) "Timbale Rim" else "Maple Rimshot", ShortArray(0), muteGroup = 0, modalPatch = rim))

        // Pad 09: Conga / Bayan Low Drum (scale-tuned)
        val bayanMidi = scale.octaveNote(subKickMidi, 2)
        val conga = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(bayanMidi).toFloat(),
            decayMs = random.nextDouble(200.0, 360.0).toFloat(),
            geometry = ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(22.0, 38.0).toFloat(),
            damping = 0.48f,
            malletHardness = 0.50f,
            pitchBendSemi = random.nextDouble(3.0, 8.0).toFloat(),
            pitchBendMs = 45f,
            toneHz = 5500f,
            drive = 0.15f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val congaLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Bayan"
            ModalDrumGenre.BAILE_ATABAQUE -> "Atabaque Low"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Bass"
            else -> "Modal Conga"
        }
        pads.add(KitPad(8, congaLabel, ShortArray(0), muteGroup = 0, modalPatch = conga))

        // Pad 10: Tabla / Talking Drum / Cuica (Expressive Pitch-Bend, scale-5th tuned)
        val isSqueezeUp = targetGenre in setOf(ModalDrumGenre.AFRO_TALKING, ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.TABLA_INDIAN)
        val dayanMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val talkingDrum = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = Sub808Synth.noteToHz(dayanMidi).toFloat(),
            decayMs = random.nextDouble(220.0, 390.0).toFloat(),
            geometry = ModalGeometry.MEMBRANE_CIRCULAR,
            exciter = if (targetGenre == ModalDrumGenre.BAILE_ATABAQUE) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(26.0, 48.0).toFloat(),
            damping = 0.36f,
            malletHardness = 0.65f,
            pitchBendSemi = random.nextDouble(7.0, 14.0).toFloat(),
            pitchBendMs = random.nextDouble(75.0, 150.0).toFloat(),
            pitchBendUp = isSqueezeUp,
            strikePosition = 0.34f,
            shellRoomMix = 0.20f,
            toneHz = 6800f,
            drive = 0.16f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val talkLabel = when (targetGenre) {
            ModalDrumGenre.TABLA_INDIAN -> "Tabla Dayan"
            ModalDrumGenre.AFRO_TALKING -> "Talking Drum"
            ModalDrumGenre.BAILE_ATABAQUE -> "Cuica Bend"
            else -> "Bend Conga"
        }
        pads.add(KitPad(9, talkLabel, ShortArray(0), muteGroup = 0, modalPatch = talkingDrum))

        // Pad 11: Hollow Woodblock / Log Drum / Hyoshigi (scale-locked)
        val woodLogTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 1 else 3)
        val woodLog = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(
                woodLogTargetMidi, subKickMidi, scale,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 95f else 360f,
                if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 180f else 660f
            ),
            decayMs = if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) random.nextDouble(240.0, 420.0).toFloat() else random.nextDouble(90.0, 180.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.AFRO_TALKING)) ModalGeometry.TUBE_HOLLOW else ModalGeometry.BAR_MARIMBA,
            exciter = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) ModalExciter.PLUCK_WAVEGUIDE else ModalExciter.MALLET_IMPULSE,
            waveguideMix = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) .50f else 0f,
            waveguideFeedback = .965f,
            waveguideDamp = .30f,
            resonanceQ = random.nextDouble(32.0, 62.0).toFloat(),
            damping = 0.44f,
            malletHardness = 0.78f,
            pitchBendSemi = if (targetGenre == ModalDrumGenre.AMAPIANO_LOG) 7f else 0f,
            pitchBendMs = 24f,
            toneHz = 6200f,
            drive = 0.22f,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val woodLabel = when (targetGenre) {
            ModalDrumGenre.AMAPIANO_LOG -> "Log Drum"
            ModalDrumGenre.JAPANESE_TAIKO -> "Hyoshigi"
            else -> "Modal Wood"
        }
        pads.add(KitPad(10, woodLabel, ShortArray(0), muteGroup = 0, modalPatch = woodLog))

        // Pad 12: Bronze Gong / Bell / Anvil Pipe / Agogo
        val isIndustrialPipe = targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE
        val metalBell = ModalDrumPatch(
            voice = DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                ModalDrumGenre.GAMELAN_BRONZE -> random.nextDouble(240.0, 420.0).toFloat()
                ModalDrumGenre.INDUSTRIAL_PIPE -> random.nextDouble(310.0, 560.0).toFloat()
                else -> random.nextDouble(480.0, 740.0).toFloat()
            },
            decayMs = if (targetGenre == ModalDrumGenre.GAMELAN_BRONZE) random.nextDouble(420.0, 760.0).toFloat() else random.nextDouble(160.0, 320.0).toFloat(),
            geometry = if (isIndustrialPipe) ModalGeometry.PLATE_METAL else ModalGeometry.BELL_BRONZE,
            exciter = if (targetGenre == ModalDrumGenre.GAMELAN_BRONZE && random.nextBoolean()) ModalExciter.BOW_FRICTION else ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(45.0, 95.0).toFloat(),
            damping = 0.24f,
            malletHardness = 0.84f,
            waveguideMix = if (isIndustrialPipe) 0.45f else 0f,
            waveguideFeedback = 0.975f,
            strikePosition = 0.22f,
            stiffness = if (isIndustrialPipe) 0.032f else 0.014f,
            shellRoomMix = 0.26f,
            toneHz = 12500f,
            drive = if (isIndustrialPipe) 0.36f else 0.14f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val bellLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Bronze Gong"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Pipe"
            ModalDrumGenre.BAILE_ATABAQUE -> "Agogo Bell"
            else -> "Modal Bell"
        }
        pads.add(KitPad(11, bellLabel, ShortArray(0), muteGroup = 0, modalPatch = metalBell))

        // Pads 13..16: 4 Physical Modeling World Drum & Percussion Voices (Frame Ghost Snare, Caxixi/Ganza Shaker, Kendang/Timbale Tom, Bronze/Plate Cymbal)
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * random.nextDouble(1.26, 1.48).toFloat()).coerceIn(210f, 350f),
            decayMs = random.nextDouble(58.0, 105.0).toFloat(),
            wireMix = (snare.wireMix * 1.05f).coerceIn(0.24f, 0.58f),
            wireDecayMs = random.nextDouble(52.0, 98.0).toFloat(),
            malletHardness = 0.72f,
            strikePosition = 0.14f,
            drive = (snare.drive * 0.75f).coerceIn(0f, 0.7f),
            articulation = if (targetGenre in setOf(
                    ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.JAPANESE_TAIKO
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareLabel = when (targetGenre) {
            ModalDrumGenre.CARIBBEAN_STEEL -> "Timbale Ghost"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Rim Ghost"
            ModalDrumGenre.TABLA_INDIAN -> "Dayan Ghost"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS -> "Brush Ghost"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Pipe Ghost"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shimedaiko"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Ghost"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Ghost"
            ModalDrumGenre.BAILE_ATABAQUE -> "Caixa Ghost"
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Ghost"
            ModalDrumGenre.ANY -> "Modal Ghost"
        }

        val isMetalShaker = targetGenre in setOf(
            ModalDrumGenre.INDUSTRIAL_PIPE, ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.GAMELAN_BRONZE,
            ModalDrumGenre.TABLA_INDIAN
        )
        val shaker = ModalDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(520.0, 880.0).toFloat(),
            decayMs = random.nextDouble(75.0, 145.0).toFloat(),
            geometry = if (isMetalShaker) ModalGeometry.PLATE_METAL else ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(18.0, 34.0).toFloat(),
            damping = if (isMetalShaker) 0.30f else 0.46f,
            malletHardness = 0.62f,
            wireMix = random.nextDouble(0.24, 0.38).toFloat(),
            wireDecayMs = random.nextDouble(75.0, 140.0).toFloat(),
            wireHpHz = random.nextDouble(3800.0, 5800.0).toFloat(),
            shellRoomMix = 0.18f,
            toneHz = random.nextDouble(6800.0, 9800.0).toFloat(),
            attackMs = random.nextDouble(8.0, 16.0).toFloat(),
            drive = 0.12f,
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
            ModalDrumGenre.NEO_SOUL_WOOD -> "Soft Shaker"
            ModalDrumGenre.ANY -> "Modal Shaker"
        }

        val modalTomTargetMidi = scale.quantizeSemitoneOffset(subKickMidi, 15)
        val tom = ModalDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = percussionScaleHz(modalTomTargetMidi, subKickMidi, scale, 125f, 235f),
            decayMs = random.nextDouble(160.0, 310.0).toFloat(),
            geometry = when (targetGenre) {
                ModalDrumGenre.AMAPIANO_LOG, ModalDrumGenre.INDUSTRIAL_PIPE -> ModalGeometry.TUBE_HOLLOW
                else -> ModalGeometry.MEMBRANE_CIRCULAR
            },
            exciter = ModalExciter.MALLET_IMPULSE,
            resonanceQ = random.nextDouble(20.0, 36.0).toFloat(),
            damping = 0.42f,
            malletHardness = 0.58f,
            pitchBendSemi = random.nextDouble(5.0, 11.0).toFloat(),
            pitchBendMs = random.nextDouble(22.0, 48.0).toFloat(),
            strikePosition = 0.30f,
            shellRoomMix = 0.24f,
            toneHz = random.nextDouble(4200.0, 8500.0).toFloat(),
            drive = 0.16f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = nextSeed()
        ).validated()
        val tomLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kendang Tom"
            ModalDrumGenre.BAILE_ATABAQUE -> "Surdo Tom"
            ModalDrumGenre.TABLA_INDIAN -> "Dholak Tom"
            ModalDrumGenre.CARIBBEAN_STEEL, ModalDrumGenre.DANCEHALL_90S -> "Timbale Tom"
            ModalDrumGenre.JAPANESE_TAIKO -> "Shime Tom"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Spring Tom"
            ModalDrumGenre.AFRO_TALKING -> "Djembe Tom"
            ModalDrumGenre.AMAPIANO_LOG -> "Hollow Log Tom"
            ModalDrumGenre.DUB_ROOTS -> "Nyabinghi Tom"
            ModalDrumGenre.NEO_SOUL_WOOD -> "Maple Tom"
            ModalDrumGenre.ANY -> "Modal Tom"
        }

        val isLongRide = targetGenre in setOf(
            ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS
        )
        val cymbal = ModalDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(480.0, 820.0).toFloat(),
            decayMs = if (isLongRide) random.nextDouble(420.0, 720.0).toFloat() else random.nextDouble(260.0, 450.0).toFloat(),
            geometry = if (targetGenre in setOf(ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.JAPANESE_TAIKO, ModalDrumGenre.TABLA_INDIAN)) {
                ModalGeometry.BELL_BRONZE
            } else {
                ModalGeometry.PLATE_METAL
            },
            exciter = ModalExciter.BRUSH_BURST,
            resonanceQ = random.nextDouble(42.0, 78.0).toFloat(),
            damping = 0.18f,
            malletHardness = 0.82f,
            wireMix = 0.24f,
            wireDecayMs = 220f,
            wireHpHz = 6800f,
            waveguideMix = 0.22f,
            waveguideFeedback = 0.97f,
            waveguideDamp = 0.24f,
            stiffness = 0.08f,
            strikePosition = 0.18f,
            shellRoomMix = 0.22f,
            toneHz = if (targetGenre in setOf(ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS)) 11500f else 15500f,
            drive = if (targetGenre == ModalDrumGenre.INDUSTRIAL_PIPE) 0.28f else 0.14f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            articulation = if (isLongRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed()
        ).validated()
        val cymbalLabel = when (targetGenre) {
            ModalDrumGenre.GAMELAN_BRONZE -> "Kempul Crash"
            ModalDrumGenre.INDUSTRIAL_PIPE -> "Anvil Crash"
            ModalDrumGenre.NEO_SOUL_WOOD, ModalDrumGenre.DUB_ROOTS -> "Warm Ride"
            ModalDrumGenre.CARIBBEAN_STEEL -> "Splash Pan"
            ModalDrumGenre.DANCEHALL_90S -> "Yard Splash"
            ModalDrumGenre.JAPANESE_TAIKO -> "Chappa Cym"
            ModalDrumGenre.AFRO_TALKING -> "Cymbal Wash"
            ModalDrumGenre.AMAPIANO_LOG -> "Log Splash"
            ModalDrumGenre.BAILE_ATABAQUE -> "Prato Crash"
            ModalDrumGenre.TABLA_INDIAN -> "Manjira Crash"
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
