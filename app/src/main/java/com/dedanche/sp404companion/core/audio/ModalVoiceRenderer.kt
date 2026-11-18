package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** MDL-only rendering; the existing AFR receiver stays on its established path. */
internal object ModalVoiceRenderer {
    private const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val MODE_COUNT = 12
    private const val WG_BUFFER_SIZE = 16384
    private const val WG_BUFFER_MASK = WG_BUFFER_SIZE - 1

    private enum class ModalNormMode {
        IMPULSE,
        NOISE_BURST,
        BOWED
    }

    /** TPT band-pass modes with excitation-specific scaling and interpolated coefficient targets. */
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
            val safeF = freqHz.coerceIn(20.0, sampleRate * .45)
            val safeQ = q.coerceIn(.5, 4000.0)
            val g = tan(PI * safeF / sampleRate)
            val targetA1 = 1.0 / (1.0 + g * (g + 1.0 / safeQ))
            val targetA2 = g * targetA1
            val targetA3 = g * targetA2
            val targetScale = when (normMode) {
                ModalNormMode.BOWED, ModalNormMode.NOISE_BURST -> 1.0 / (sqrt(safeQ) * (1.0 + 4.0 * g))
                ModalNormMode.IMPULSE -> 1.0 / (sqrt(1.0 + safeQ * .04) * (1.0 + 5.0 * g))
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
            if (!ic1eq.isFinite() || !ic2eq.isFinite()) { ic1eq = 0.0; ic2eq = 0.0; return 0.0 }
            return (v1 * impScale).coerceIn(-4.0, 4.0)
        }
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun render(patch: ModalDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = modalCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level == 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        val modeCount = MODE_COUNT
        val random = FastAudioRng(patch.seed.toLong() xor 0xA54FF53A5F1D36F1UL.toLong())
        val wireRandom = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val baseHz = patch.fundamentalHz.bounded(160f, 32f, 8000f).toDouble()
        val decaySec = patch.decayMs.bounded(220f, 25f, 1600f) / 1000.0
        val baseQ = patch.resonanceQ.bounded(28f, 3f, 140f).toDouble()
        val damping = patch.damping.bounded(0.45f, 0f, 1f).toDouble()
        val hardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()
        val bendSemi = patch.pitchBendSemi.bounded(0f, -18f, 24f).toDouble()
        val bendSec = patch.pitchBendMs.bounded(45f, 4f, 400f) / 1000.0
        val wireMix = patch.wireMix.bounded(0f, 0f, 1f).toDouble()
        val wireDecaySec = patch.wireDecayMs.bounded(110f, 10f, 800f) / 1000.0
        val wireHpHz = patch.wireHpHz.bounded(2400f, 400f, 14000f).toDouble()
        val wgMix = patch.waveguideMix.bounded(0f, 0f, 1f).toDouble()
        val wgFb = patch.waveguideFeedback.bounded(0.965f, 0.75f, 0.997f).toDouble()
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        // Harder velocity increases upper modal excitation brightness and shortens mallet contact time
        val effHardness = (hardness * (0.55 + 0.45 * dynamic)).coerceIn(0.0, 1.0)
        val rawWgDamp = patch.waveguideDamp.bounded(0.35f, 0.02f, 0.92f).toDouble()
        val dampPosition = ((rawWgDamp - .02) / .90).coerceIn(0.0, 1.0)
        val wgDamp = .02 + .90 * (1.0 - (1.0 - dampPosition).pow(1.28 - .56 * effHardness))
        val stiffness = patch.stiffness.bounded(0.015f, 0f, 0.15f).toDouble()
        val shellRoomMix = patch.shellRoomMix.bounded(0.14f, 0f, 0.5f).toDouble()

        val cutoff = patch.toneHz.bounded(11000f, 500f, 18000f) * (0.75 + 0.25 * dynamic)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.4)
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val oversample = if (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val qScaleFactor = sqrt(baseQ / 32.0)
        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val initialRatio = ModalPitchRatio.at(bendSemi)
        val minimumHz = (baseHz * minOf(1.0, initialRatio)).coerceIn(24.0, 14000.0)
        val initialHz = if (patch.pitchBendUp) baseHz else (baseHz * initialRatio).coerceIn(24.0, 14000.0)

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        val dt = 1.0 / renderRate
        val pitchControlStride = oversample * 8 // 6 kHz at either internal rate.
        val controlDt = dt * pitchControlStride
        val isSustainedExciter = patch.exciter == ModalExciter.BOW_FRICTION
        val resonatorNormMode = when (patch.exciter) {
            ModalExciter.BOW_FRICTION -> ModalNormMode.BOWED
            ModalExciter.BRUSH_BURST -> ModalNormMode.NOISE_BURST
            ModalExciter.MALLET_IMPULSE, ModalExciter.PLUCK_WAVEGUIDE -> ModalNormMode.IMPULSE
        }
        val strikePos = patch.strikePosition.bounded(0.28f, 0.05f, 0.50f).toDouble()

        // Contact width follows hardness and start pitch, with a 0.45 ms minimum contact floor.
        val startInstHz = initialHz
        val maxSafePulseSec = (0.35 / startInstHz.coerceAtLeast(32.0)).coerceAtLeast(0.00045)
        val pulseDurSec = minOf(0.0042 - effHardness * 0.00355, maxSafePulseSec).coerceIn(0.00045, 0.006)
        // Preserve strike area across contact widths; cap the gain for very short contacts.
        val malletAreaGain = (.00225 / pulseDurSec).coerceIn(.35, 4.0)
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
        val ratios = patch.geometry.ratios.copyOf()
        // Bronze bells/gongs keep their geometry and body; bright cymbals retain crash shaping.
        val isGong = patch.geometry == ModalGeometry.BELL_BRONZE &&
            (patch.voice == DrumVoice.COWBELL || (patch.voice == DrumVoice.CYMBAL && baseHz < 420.0))
        val isModalHatOrCymbal = (patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL) && !isGong
        val isModalCowbell = patch.voice == DrumVoice.COWBELL && !isGong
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
        val geometryBoosts = DoubleArray(modeCount) { m ->
            when (patch.geometry) {
                ModalGeometry.BELL_BRONZE -> 1.15 + m * .16
                ModalGeometry.PLATE_METAL -> 1.0 + m * .14
                ModalGeometry.TUBE_HOLLOW -> 1.10 + m * .06
                ModalGeometry.BAR_MARIMBA -> 1.0 + m * .08
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * .10 * damping)
            }
        }
        val modeActive = BooleanArray(modeCount) { minimumHz * modeStretch[it] < 18500.0 }
        val modeMaxTaus = DoubleArray(modeCount) { m ->
            val frequency = (minimumHz * modeStretch[m]).coerceIn(24.0, renderRate * .45)
            (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0) / (PI * frequency)
        }
        // Include source duration, real modal Q, loop sustain and independent articulation tails.
        val sourceSeconds = when (patch.exciter) {
            ModalExciter.MALLET_IMPULSE -> maxOf(pulseDurSec, (pulseDurSec * .8 + .0006) * 12.0)
            ModalExciter.PLUCK_WAVEGUIDE -> pulseDurSec * 1.4
            ModalExciter.BRUSH_BURST -> burstDecaySec * 12.0 + if (patch.voice == DrumVoice.CLAP) .035 else 0.0
            ModalExciter.BOW_FRICTION -> burstDecaySec * 12.0 + .012
        }
        val longestModeTau = modeMaxTaus.indices.filter { modeActive[it] }.maxOfOrNull { modeMaxTaus[it] } ?: 0.0
        val waveguideTau = if (wgMix > 0.0) -1.0 / (ln(wgFb) * minimumHz) else 0.0
        val wireTau = if (wireMix > 0.0) wireDecaySec else 0.0
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * .55).coerceIn(.10, .28) else 0.0
        val maximumSeconds = maxOf(sourceSeconds + maxOf(longestModeTau, waveguideTau) * 9.2,
            wireTau * 9.2 + if (patch.voice == DrumVoice.CLAP) .035 else 0.0, bellTau * 9.2) + .18
        val lastEvent = maxOf(if (patch.voice == DrumVoice.CLAP) .035 else 0.0,
            if (patch.exciter == ModalExciter.BOW_FRICTION) .06 else 0.0,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decaySec * .16
                VoiceArticulation.BACKWARD -> decaySec * .48
                else -> 0.0
            })
        val tail = ModalRenderTail(SAMPLE_RATE, maximumSeconds, lastEvent)
        val length = tail.maxFrames
        val pcm = ShortArray(length)
        var frames = length
        val modeStopTicks = IntArray(modeCount) { m ->
            ((sourceSeconds + modeMaxTaus[m] * 18.0) * renderRate).toInt().coerceAtMost(length * oversample)
        }
        val resonators = Array(modeCount) { m ->
            val frequency = (initialHz * modeStretch[m]).coerceIn(24.0, renderRate * .45)
            val qM = (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
            ModalResonator(frequency, qM, renderRate, normMode = resonatorNormMode)
        }

        val modeBaseGains = DoubleArray(modeCount)
        val modeGains = DoubleArray(modeCount) { m ->
            val modeFreq = initialHz * modeStretch[m]
            val nominalFrequency = baseHz * modeStretch[m]
            // Output-band roll-off suppresses high ratios; retuned states remain warm internally.
            val nyquistGuard = ((18500.0 - modeFreq) / 2500.0).coerceIn(0.0, 1.0)
            val tilt = (0.35 + 0.65 * effHardness).pow(m * 0.55)
            val geomWeight = when (patch.geometry) {
                ModalGeometry.BAR_MARIMBA -> if (m == 1) 0.72 else 1.0 / (1.0 + m * 0.55)
                ModalGeometry.TUBE_HOLLOW -> if (m <= 2) 0.88 else 1.0 / (1.0 + m * 0.45)
                ModalGeometry.BELL_BRONZE -> if (m == 3) 0.85 else 1.0 / (1.0 + m * 0.30)
                ModalGeometry.PLATE_METAL -> 1.0 / (1.0 + m * 0.35)
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.55)
            }
            val lowFreqComp = if (!isSustainedExciter && m == 0 && nominalFrequency < 180.0) {
                (180.0 / nominalFrequency.coerceAtLeast(32.0)).pow(0.36)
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
            val spatialWeight = .02 + .98 * abs(sin((m + 1) * PI * strikePos))
            val weight = tilt * geomWeight * spatialWeight * lowFreqComp * voiceModeScale
            modeBaseGains[m] = if (modeActive[m]) weight else 0.0
            modeBaseGains[m] * nyquistGuard
        }
        val modeNorm = 1.0 / modeBaseGains.sum().coerceAtLeast(.25)
        val modeGainSteps = DoubleArray(modeCount)

        // Karplus-Strong fractional-delay waveguide with continuous bounded interpolation and loop DC guard
        val wgBuffer = if (wgMix > 0.0) DoubleArray(WG_BUFFER_SIZE) else null
        var wgWriteIdx = 0
        var wgLpState = 0.0
        var cachedWgHz = -1.0
        var wgDelay = renderRate / initialHz
        var wgDelayStep = 0.0
        var wgDelayRemaining = 0
        var wgDcPrevIn = 0.0
        var wgDcPrevOut = 0.0
        val wgDcCoeff = exp(-2.0 * PI * 4.0 / renderRate)

        // Sympathetic snare wire / brush rattle noise layer
        val wireHpAlpha = 1.0 - exp(-2.0 * PI * wireHpHz / renderRate)
        val wireLpAlpha = 1.0 - exp(-2.0 * PI * (if (isModalHatOrCymbal) 13500.0 else 10500.0) / renderRate)
        var wireLowNoise = 0.0
        var wireHpLp = 0.0
        val wireStep = exp(-dt / wireDecaySec.coerceAtLeast(1e-4))
        var wireEnv = 1.0
        val wireBpf = if (wireMix > 0.0) {
            ResonantSvf((wireHpHz * 1.35).coerceIn(1200.0, 9500.0), 1.35, renderRate)
        } else null

        // Control-rate (6 kHz) pitch-bend envelope with internal-rate coefficient interpolation.
        val bendControlStep = exp(-controlDt / bendSec.coerceAtLeast(1e-4))
        var bendEnv = 1.0

        // 4-Channel Hadamard Feedback Delay Network (FDN) acoustic cavity resonator
        val fdnScale = oversample / 2
        val fdnLen0 = 137 * fdnScale
        val fdnLen1 = 211 * fdnScale
        val fdnLen2 = 307 * fdnScale
        val fdnLen3 = 439 * fdnScale
        val fdnBuf0 = if (shellRoomMix > 0.0) DoubleArray(fdnLen0) else null
        val fdnBuf1 = if (shellRoomMix > 0.0) DoubleArray(fdnLen1) else null
        val fdnBuf2 = if (shellRoomMix > 0.0) DoubleArray(fdnLen2) else null
        val fdnBuf3 = if (shellRoomMix > 0.0) DoubleArray(fdnLen3) else null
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
            subProtect = (patch.voice == DrumVoice.KICK || baseHz < 120.0) && drive > 0.0,
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        )

        var instHz = initialHz
        var lastUpdatedHz = initialHz
        var lastModalOut = 0.0

        // Clap multi-burst jitter if ModalExciter.BRUSH_BURST is used on a clap voice
        val isClap = patch.voice == DrumVoice.CLAP
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + clapRandom.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0045)

        var bowAttack = 0.0
        val bowAttackStep = 1.0 - exp(-dt / .012)
        val headroomScale = .72 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * .45)
        for (i in 0 until length * oversample) {
            if (i % 1024 == 0) checked()
            val t = i * dt

            if (i % pitchControlStride == 0 && bendSemi != 0.0) {
                val shape = if (patch.pitchBendUp) (1.0 - bendEnv) * bendEnv * 4.0 else bendEnv
                bendEnv *= bendControlStep
                instHz = (baseHz * ModalPitchRatio.at(bendSemi * shape)).coerceIn(24.0, 14000.0)
                val stepThreshold = (instHz * .0005).coerceIn(.02, .15)
                if (abs(instHz - lastUpdatedHz) > stepThreshold) {
                    for (m in 0 until modeCount) {
                        if (!modeActive[m] || i >= modeStopTicks[m]) continue
                        val rawFrequency = instHz * modeStretch[m]
                        val frequency = rawFrequency.coerceIn(24.0, renderRate * .45)
                        val targetGain = modeBaseGains[m] * ((18500.0 - rawFrequency) / 2500.0).coerceIn(0.0, 1.0)
                        modeGainSteps[m] = (targetGain - modeGains[m]) / pitchControlStride
                        val qM = (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
                        resonators[m].setFrequencyAndQ(frequency, qM, pitchControlStride)
                    }
                    lastUpdatedHz = instHz
                } else {
                    // A completed gain ramp must not continue drifting while pitch is stationary.
                    modeGainSteps.fill(0.0)
                }
            }

            // 1. Strike, brush, pluck or finite friction excitation.
            val white = if (t < sourceSeconds) random.nextSignedDouble() else 0.0
            val exciterSig = when (patch.exciter) {
                ModalExciter.MALLET_IMPULSE -> {
                    val pulse = if (t < pulseDurSec) {
                        0.5 * (1.0 - cos(TWO_PI * (t / pulseDurSec)))
                    } else 0.0
                    val stickAmt = if (patch.voice == DrumVoice.KICK) 0.015 else 0.03 + 0.09 * effHardness
                    val stickNoise = white * stickNoiseEnv * stickAmt
                    burstEnv *= burstStep
                    stickNoiseEnv *= stickDecayStep
                    pulse * malletAreaGain * 1.35 + stickNoise
                }
                ModalExciter.BRUSH_BURST -> {
                    val env = if (isClap) {
                        var bursts = 0.0
                        for (b in 0..3) {
                            if (t >= clapBurstStart[b]) {
                                if (!clapBurstStarted[b]) { clapBurstStarted[b] = true; clapBurstEnv[b] = 1.0; wireEnv = 1.0 }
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
                        // Bipolar component reduces bias; the loop DC guard removes the remaining mean.
                        val bipolarPulse = sin(TWO_PI * phaseNorm)
                        (white * 0.65 + bipolarPulse * 0.45) * win
                    } else 0.0
                    burstEnv *= burstStep
                    pluckBurst * 1.35
                }
                ModalExciter.BOW_FRICTION -> {
                    bowAttack += bowAttackStep * (1.0 - bowAttack)
                    val effectiveBurst = if (burstEnv > 1e-5) burstEnv * bowAttack else 0.0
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
            var modalCanReturn = false
            for (m in 0 until modeCount) {
                if (modeActive[m] && i < modeStopTicks[m]) {
                    val gain = modeGains[m]
                    // Warm muted modes so a later bend does not reveal a frozen or unexcited state.
                    modalSum += resonators[m].process(exciterSig) * gain
                    modeGains[m] = (gain + modeGainSteps[m]).coerceIn(0.0, modeBaseGains[m])
                    if (gain < modeBaseGains[m] * .25 && bendEnv > 1e-4 && bendSemi != 0.0) modalCanReturn = true
                }
            }
            val modalOut = modalSum * modeNorm * 0.68
            lastModalOut = modalOut

            // 3. Frequency-compensated Karplus-Strong waveguide with continuous fractional reads
            val totalResonator = if (wgMix > 0.0) {
                if (abs(instHz - cachedWgHz) > .001) {
                    val omega = TWO_PI * instHz / renderRate
                    val lpPhaseDelay = if (omega > 1e-6) atan2(wgDamp * sin(omega), 1.0 - wgDamp * cos(omega)) / omega else wgDamp / (1.0 - wgDamp)
                    val dcPhaseLead = atan2(sin(omega), 1.0 - cos(omega)) -
                        atan2(wgDcCoeff * sin(omega), 1.0 - wgDcCoeff * cos(omega))
                    val targetDelay = (renderRate / instHz - lpPhaseDelay + dcPhaseLead / omega)
                        .coerceIn(2.0, (WG_BUFFER_SIZE - 8).toDouble())
                    if (cachedWgHz < 0.0) {
                        wgDelay = targetDelay
                        wgDelayStep = 0.0
                        wgDelayRemaining = 0
                    } else {
                        wgDelayStep = (targetDelay - wgDelay) / pitchControlStride
                        wgDelayRemaining = pitchControlStride
                    }
                    cachedWgHz = instHz
                }
                if (wgDelayRemaining > 0) { wgDelay += wgDelayStep; wgDelayRemaining-- }
                val intDelay = wgDelay.toInt()
                val frac = wgDelay - intDelay
                val tap0 = wgBuffer!![(wgWriteIdx - intDelay) and WG_BUFFER_MASK]
                val tap1 = wgBuffer!![(wgWriteIdx - intDelay - 1) and WG_BUFFER_MASK]
                val delayed = tap0 + (tap1 - tap0) * frac
                // Convex fractional reads stay bounded and continuous through integer-delay crossings.
                wgLpState += (1.0 - wgDamp) * (delayed - wgLpState)
                val apOut = wgLpState

                val rawLoopIn = exciterSig * 0.65 + apOut * wgFb
                val loopDc = rawLoopIn - wgDcPrevIn + wgDcCoeff * wgDcPrevOut
                wgDcPrevIn = rawLoopIn
                wgDcPrevOut = loopDc
                wgBuffer!![wgWriteIdx] = loopDc.coerceIn(-2.0, 2.0)
                wgWriteIdx = (wgWriteIdx + 1) and WG_BUFFER_MASK

                modalOut * (1.0 - wgMix * 0.55) + apOut * wgMix * 1.15
            } else {
                modalOut
            }

            // 4. Sympathetic Snare Wire / Rattle Layer + Hat/Cowbell High-Pass Shaping
            val shapedResonator = when {
                modalHatHpf != null -> modalHatHpf.processHighPass(totalResonator) * 1.45
                modalCowbellHpf != null -> modalCowbellHpf.processHighPass(totalResonator) * 1.12
                else -> totalResonator
            }
            val withWires = if (wireMix > 0.0) {
                val activeWireEnv = if (wireEnv > 1e-5) wireEnv else 0.0
                val wireWhite = if (activeWireEnv > 0.0) wireRandom.nextSignedDouble() * activeWireEnv else 0.0
                wireLowNoise += wireHpAlpha * (wireWhite - wireLowNoise)
                val hpWire = wireWhite - wireLowNoise
                wireHpLp += wireLpAlpha * (hpWire - wireHpLp)
                val sympMod = if (patch.voice == DrumVoice.SNARE) (1.0 + 0.24 * tanh(shapedResonator * 2.2)) else 1.0
                val rattle = ((wireBpf?.processBandPass(wireHpLp) ?: wireHpLp) * 0.92 + wireHpLp * 0.08) * sympMod
                val v = shapedResonator * (1.0 - wireMix * 0.30) + rattle * wireMix * 0.90
                wireEnv *= wireStep
                v
            } else {
                shapedResonator
            }

            // 5. 4-Channel Hadamard FDN Acoustic Shell Cavity + Tone Low-Pass
            val shellOut = if (shellRoomMix > 0.0) {
                fdnLp0 += (1.0 - fdnDamp) * (fdnBuf0!![fdnIdx0] - fdnLp0)
                fdnLp1 += (1.0 - fdnDamp) * (fdnBuf1!![fdnIdx1] - fdnLp1)
                fdnLp2 += (1.0 - fdnDamp) * (fdnBuf2!![fdnIdx2] - fdnLp2)
                fdnLp3 += (1.0 - fdnDamp) * (fdnBuf3!![fdnIdx3] - fdnLp3)
                val h0 = 0.5 * (fdnLp0 + fdnLp1 + fdnLp2 + fdnLp3)
                val h1 = 0.5 * (fdnLp0 - fdnLp1 + fdnLp2 - fdnLp3)
                val h2 = 0.5 * (fdnLp0 + fdnLp1 - fdnLp2 - fdnLp3)
                val h3 = 0.5 * (fdnLp0 - fdnLp1 - fdnLp2 + fdnLp3)
                val inj = withWires * 0.5
                fdnBuf0!![fdnIdx0] = inj + h0 * fdnFb
                fdnBuf1!![fdnIdx1] = -inj + h1 * fdnFb
                fdnBuf2!![fdnIdx2] = inj + h2 * fdnFb
                fdnBuf3!![fdnIdx3] = -inj + h3 * fdnFb
                fdnIdx0 = if (fdnIdx0 + 1 >= fdnLen0) 0 else fdnIdx0 + 1
                fdnIdx1 = if (fdnIdx1 + 1 >= fdnLen1) 0 else fdnIdx1 + 1
                fdnIdx2 = if (fdnIdx2 + 1 >= fdnLen2) 0 else fdnIdx2 + 1
                fdnIdx3 = if (fdnIdx3 + 1 >= fdnLen3) 0 else fdnIdx3 + 1
                val fdnWet = 0.5 * (h0 + h1 - h2 + h3)
                withWires * (1.0 - shellRoomMix * 0.35) + fdnWet * shellRoomMix * 0.85
            } else withWires
            filtered += lpAlpha * (shellOut - filtered)
            val receiverOutput = filtered

            val frame = i / oversample
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val release = tail.fade(frame)
            val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, .015, 0f)
            val refinedOut = voiceRefinement.process(receiverOutput, t, instHz.toDouble()) * headroomScale
            if (postChain.step(i, refinedOut, attack * release * level * velGain * punch)) {
                val limited = postChain.outputSample
                pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                if (tail.shouldStop(frame, pcm[frame]) && !modalCanReturn) { frames = frame + 1; break }
            }
        }

        val result = tail.finish(pcm, frames)
        checked()
        return result
    }

}
