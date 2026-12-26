package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Specialized modal + waveguide percussion renderer for `[AFR]` African percussion pads
 * driven by [AfricanRenderConfig]. Separated from [ModalDrumSynth] with dead non-African
 * branches stripped while preserving bit-exact AFR acoustics.
 */
object AfricanModalRenderer {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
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
            val gRef = FastDspMath.fastTanNorm(safeF.coerceAtMost(96000.0 * 0.45) / 96000.0)
            val targetScale = when (normMode) {
                ModalNormMode.BOWED, ModalNormMode.NOISE_BURST -> 1.0 / (sqrt(safeQ) * (1.0 + 4.0 * gRef))
                ModalNormMode.IMPULSE -> 1.0 / (sqrt(1.0 + safeQ * 0.04) * (1.0 + 5.0 * gRef))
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

    fun render(
        patch: ModalDrumPatch,
        velocity: Int,
        checkCancelled: () -> Unit,
        config: AfricanRenderConfig
    ): ShortArray {
        val checked = modalCancellation(checkCancelled)
        checked()
        val level = patch.level.bounded(0.85f, 0f, 1f)
        if (velocity <= 0 || level <= 0f) {
            checked()
            return FloatRenderCapture.silence(SAMPLE_RATE / 10)
        }
        return AfricanModalSession(patch, velocity, level, checked, config).execute()
    }

    private class AfricanModalSession(
        private val patch: ModalDrumPatch,
        velocity: Int,
        private val level: Float,
        private val checked: () -> Unit,
        private val config: AfricanRenderConfig
    ) {
        private val acousticModes = config.acousticModes
        private val modeCount = (acousticModes?.ratios?.size ?: config.modeCount).coerceIn(1, MODE_COUNT)
        private val random = FastAudioRng(patch.seed.toLong() xor 0xA54FF53A5F1D36F1UL.toLong())
        private val baseHz = patch.fundamentalHz.bounded(160f, 32f, 8000f).toDouble()
        private val decaySec = patch.decayMs.bounded(220f, 25f, 1600f) / 1000.0
        private val baseQ = patch.resonanceQ.bounded(28f, 3f, 140f).toDouble()
        private val damping = patch.damping.bounded(0.45f, 0f, 1f).toDouble()
        private val hardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()
        private val dynamic = velocity.coerceIn(1, 127) / 127.0
        private val velGain = 0.28 + 0.72 * dynamic.pow(1.3)
        private val effHardness = (hardness * (0.55 + 0.45 * dynamic)).coerceIn(0.05, 1.0)
        private val bendSemi = config.bendSemi.toDouble()
        private val wireMix = patch.wireMix.bounded(0f, 0f, 1f).toDouble()
        private val wireDecaySec = patch.wireDecayMs.bounded(110f, 10f, 800f) / 1000.0
        private val wireHpHz = patch.wireHpHz.bounded(2400f, 400f, 14000f).toDouble()
        private val wgMix = patch.waveguideMix.bounded(0f, 0f, 1f).toDouble()
        private val wgFb = patch.waveguideFeedback.bounded(0.965f, 0.75f, 0.997f).toDouble()
        private val rawWgDamp = patch.waveguideDamp.bounded(0.35f, 0.02f, 0.92f).toDouble()
        private val stiffness = patch.stiffness.bounded(0.015f, 0f, 0.15f).toDouble()
        private val shellRoomMix = patch.shellRoomMix.bounded(0.14f, 0f, 0.5f).toDouble()

        private val cutoff = config.cutoffHz * (0.75 + 0.25 * dynamic)
        private val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        private val attackSeconds = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) * (1.0 + (1.0 - dynamic) * 1.4)

        private val oversample = if (!OfflineRenderRate.isInteractivePreview && patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) 4 else 2
        private val oversampleShift = if (oversample == 4) 2 else 1
        private val renderRate = SAMPLE_RATE * oversample
        private val strikeNoise = ExcitationNoise.forRender(patch.seed.toLong() xor 0x414652L, renderRate)
        private val wgDamp = ModalRefinement.poleAtRate((rawWgDamp * (1.28 - 0.56 * effHardness)).coerceIn(0.02, 0.92), renderRate)
        private val africanPitch = AfricanPitchEnvelope(config, renderRate)
        private val africanTone = ResonantSvf(cutoff.toDouble(), config.resonanceQ.toDouble(), renderRate)
        private val africanCavity = ResonantSvf(config.cavityHz.toDouble(), 2.4, renderRate)
        private val isModalShaker = patch.voice == DrumVoice.SHAKER
        private val isModalHatOrCymbal = patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL
        private val isModalCowbell = patch.voice == DrumVoice.COWBELL
        private val qScaleFactor = sqrt((baseQ / 32.0).coerceIn(0.38, 1.35))
        private val effQScale = if (isModalShaker) minOf(qScaleFactor, 0.32) else qScaleFactor
        private val tailFactor = if (isModalShaker) 2.6 else 5.4
        private val modalTail = decaySec * effQScale
        private val waveguideTail = if (wgMix > 0.0) -ln(1000.0) / ln(wgFb) / baseHz else 0.0
        private val length = ((maxOf(modalTail * tailFactor, wireDecaySec * tailFactor, waveguideTail) + 0.05) * SAMPLE_RATE)
            .toInt()
            .coerceIn(SAMPLE_RATE / 16, SAMPLE_RATE * 10)
        private val pcm = FloatRenderCapture.shadow(length)

        private val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        private val dt = 1.0 / renderRate
        private val isSustainedExciter = patch.exciter == ModalExciter.BOW_FRICTION
        private val resonatorNormMode = when (patch.exciter) {
            ModalExciter.BOW_FRICTION -> ModalNormMode.BOWED
            ModalExciter.BRUSH_BURST -> ModalNormMode.NOISE_BURST
            ModalExciter.MALLET_IMPULSE, ModalExciter.PLUCK_WAVEGUIDE -> ModalNormMode.IMPULSE
        }
        private val strikePos = patch.strikePosition.bounded(0.28f, 0.05f, 0.50f).toDouble()
        private val startInstHz = if (!config.bendUp && bendSemi != 0.0) {
            (baseHz * 2.0.pow(bendSemi / 12.0)).coerceIn(24.0, 14000.0)
        } else baseHz
        private val maxSafePulseSec = (0.35 / startInstHz.coerceAtLeast(32.0)).coerceAtLeast(0.00045)
        private val pulseDurSec = minOf(0.0042 - effHardness * 0.00355, maxSafePulseSec).coerceIn(0.00045, 0.006)
        private val burstDecaySec = when (patch.exciter) {
            ModalExciter.BRUSH_BURST -> (decaySec * 0.35).coerceIn(0.015, 0.14)
            ModalExciter.PLUCK_WAVEGUIDE -> 0.0035
            ModalExciter.BOW_FRICTION -> (decaySec * 0.55).coerceIn(0.04, 0.45)
            ModalExciter.MALLET_IMPULSE -> 0.0014
        }
        private val burstStep = exp(-dt / burstDecaySec)
        private var burstEnv = 1.0
        private val stickDecayStep = exp(-dt / (pulseDurSec * 0.8 + 0.0006))
        private var stickNoiseEnv = 1.0
        private val shakerPeakSec = (decaySec * 0.28).coerceAtLeast(0.010)

        private val modalHatHpf = if (isModalHatOrCymbal) {
            ResonantSvf(if (patch.voice == DrumVoice.CYMBAL) 2600.0 else 3800.0, 0.85, renderRate)
        } else null
        private val modalShakerHpf = if (isModalShaker) ResonantSvf(2800.0, 0.85, renderRate) else null
        private val modalCowbellHpf = if (isModalCowbell) {
            ResonantSvf((baseHz * 0.78).coerceIn(300.0, 560.0), 0.75, renderRate)
        } else null

        private val modeTaus = DoubleArray(modeCount) { m ->
            val quadCoeff = if (modalHatHpf != null || patch.voice == DrumVoice.CYMBAL) 0.010 else (0.045 + 0.14 * damping)
            (decaySec / (1.0 + m * (0.38 + 1.55 * damping) + m * m * quadCoeff)).coerceAtLeast(0.004)
        }
        private val modeStretch = DoubleArray(modeCount) { m ->
            if (acousticModes != null) {
                acousticModes.ratios[m]
            } else {
                val r = if (isModalCowbell && m == 1) 1.4815 else patch.geometry.ratios[m]
                r * sqrt(1.0 + stiffness * m * m)
            }
        }
        private val geomQBoosts = DoubleArray(modeCount) { m ->
            when (patch.geometry) {
                ModalGeometry.BELL_BRONZE -> 1.15 + m * 0.16
                ModalGeometry.PLATE_METAL -> 1.0 + m * 0.14
                ModalGeometry.TUBE_HOLLOW -> 1.10 + m * 0.06
                ModalGeometry.BAR_MARIMBA -> 1.0 + m * 0.08
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.10 * damping)
            }
        }
        private val modeStopTicks = if (config.pruneSilentModes && !isSustainedExciter) IntArray(modeCount) { m ->
            ((0.08 + 18.0 * modeTaus[m] * effQScale * geomQBoosts[m]) * renderRate).toInt().coerceAtMost(length * oversample)
        } else null
        private val resonators = Array(modeCount) { m ->
            val modeFreq = (startInstHz * modeStretch[m]).coerceIn(24.0, 18500.0)
            val qCap = if (isModalShaker) 18.0 else 4000.0
            val qM = (PI * modeFreq * modeTaus[m] * effQScale * geomQBoosts[m]).coerceIn(1.5, qCap)
            ModalResonator(modeFreq, qM, renderRate, normMode = resonatorNormMode)
        }
        private val modeBaseGains = DoubleArray(modeCount)
        private val modeGains = DoubleArray(modeCount) { m -> buildInitialModeGain(m) }
        private val modeNorm = 1.0 / modeBaseGains.sum().coerceAtLeast(0.25)

        private val wgBuffer = if (wgMix > 0.0) DoubleArray(WG_BUFFER_SIZE) else null
        private var wgWriteIdx = 0
        private var wgLpState = 0.0
        private var cachedWgHz = -1.0
        private var cachedWgIntDelay = 2
        private var cachedWgFrac = 0.0
        private var wgDcPrevIn = 0.0
        private var wgDcPrevOut = 0.0
        private val wgDcCoeff = exp(-2.0 * PI * 8.0 / renderRate)

        private val wireHpAlpha = 1.0 - exp(-2.0 * PI * wireHpHz / renderRate)
        private val wireLpAlpha = 1.0 - exp(-2.0 * PI * (if (isModalHatOrCymbal) 13500.0 else 10500.0) / renderRate)
        private var wireLowNoise = 0.0
        private var wireHpLp = 0.0
        private val wireStep = exp(-dt / wireDecaySec.coerceAtLeast(1e-4))
        private var wireEnv = 1.0
        private var resBuzzEnv = 0.0
        private val resBuzzAtk = 1.0 - exp(-dt / 0.0004)
        private val resBuzzRel = 1.0 - exp(-dt / 0.014)
        private val wireBpf = if (wireMix > 0.0) {
            ResonantSvf((wireHpHz * 1.35).coerceIn(1200.0, 9500.0), 1.35, renderRate)
        } else null

        private val fdnScale = renderRate / 96000.0
        private val fdnRoomScale = when {
            patch.voice == DrumVoice.RIMSHOT || patch.geometry == ModalGeometry.BAR_MARIMBA -> 0.65
            patch.geometry == ModalGeometry.BELL_BRONZE || baseHz < 90.0 -> 1.25
            else -> 1.0
        }
        private val fdnLen0 = (137 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(32)
        private val fdnLen1 = (211 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen0 + 16)
        private val fdnLen2 = (307 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen1 + 24)
        private val fdnLen3 = (439 * fdnScale * fdnRoomScale).roundToInt().coerceAtLeast(fdnLen2 + 32)
        private val fdnBuf0 = DoubleArray(fdnLen0)
        private val fdnBuf1 = DoubleArray(fdnLen1)
        private val fdnBuf2 = DoubleArray(fdnLen2)
        private val fdnBuf3 = DoubleArray(fdnLen3)
        private var fdnIdx0 = 0
        private var fdnIdx1 = 0
        private var fdnIdx2 = 0
        private var fdnIdx3 = 0
        private var fdnLp0 = 0.0
        private var fdnLp1 = 0.0
        private var fdnLp2 = 0.0
        private var fdnLp3 = 0.0
        private val fdnDamp = poleAtRenderRate(0.38 * 0.38, renderRate / 48000)
        private val fdnFb = 0.34
        private val useNonlinearModeCoupling = !isModalShaker &&
            (patch.geometry == ModalGeometry.BELL_BRONZE || patch.geometry == ModalGeometry.PLATE_METAL)

        private val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = (patch.voice == DrumVoice.KICK && drive > 0.0) || config.fundamentalHz < 120f,
            subCutoffHz = 95.0,
            dcCutoffHz = 4.0,
            applyVintageQuantize = true
        ).apply { outputHeadroom = if (patch.exciter == ModalExciter.PLUCK_WAVEGUIDE) 0.60 else 0.80 }

        private val releaseSamples = (length * 0.20).coerceIn(SAMPLE_RATE * 0.040, SAMPLE_RATE * 0.200)
        private var instHz = startInstHz
        private var lastUpdatedHz = startInstHz
        private var lastModalOut = 0.0

        private val isClap = patch.voice == DrumVoice.CLAP
        private val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + random.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        private val clapBurstEnv = DoubleArray(4)
        private val clapBurstStarted = BooleanArray(4)
        private val clapBurstStep = exp(-dt / 0.0045)
        private val pitchControlStride = (renderRate / 6000).coerceAtLeast(1)
        private val outputGain = config.outputGain
        private val invOutputGain = 1.0 / outputGain.coerceAtLeast(1e-6)
        private val isMirlitonBody = patch.geometry == ModalGeometry.BAR_MARIMBA || patch.geometry == ModalGeometry.PLATE_METAL
        private val headroomScale = 0.72 / (1.0 + maxOf(0.0, patch.transientPunch.toDouble()) * 0.45)

        private fun buildInitialModeGain(m: Int): Double {
            val modeFreq = startInstHz * modeStretch[m]
            val nominalFreq = baseHz * modeStretch[m]
            val nyquistGuard = ((18500.0 - modeFreq) / 2500.0).coerceIn(0.0, 1.0)
            val tilt = (0.35 + 0.65 * effHardness).pow(m * 0.55)
            val geomWeight = acousticModes?.weights?.get(m) ?: when (patch.geometry) {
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
            return weight * nyquistGuard
        }

        fun execute(): ShortArray {
            val totalTicks = length * oversample
            for (i in 0 until totalTicks) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checked()
                val t = i * dt
                updatePitch(i)
                val white = strikeNoise?.next() ?: (random.nextSignedDouble() * sqrt(renderRate / 96000.0))
                val exciterSig = stepExciter(t, white)
                val modalOut = stepModalBank(i, exciterSig)
                val totalResonator = stepWaveguide(exciterSig, modalOut)
                val withWires = stepWires(t, white, totalResonator)
                val receiverOutput = stepShellAndTone(withWires)
                writeOutputTick(i, t, receiverOutput)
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

        private fun updatePitch(i: Int) {
            instHz = (baseHz * africanPitch.nextRatio()).coerceIn(24.0, 14000.0)
            if (i % pitchControlStride != 0 || bendSemi == 0.0) return
            val stepThresh = (instHz * 0.002).coerceIn(0.05, 0.35)
            if (abs(instHz - lastUpdatedHz) <= stepThresh) return
            val rampSamples = if (i == 0) 0 else pitchControlStride
            val qCap = if (isModalShaker) 18.0 else 4000.0
            for (m in 0 until modeCount) {
                val rawMf = instHz * modeStretch[m]
                val mf = rawMf.coerceIn(24.0, 18500.0)
                modeGains[m] = modeBaseGains[m] * ((18500.0 - rawMf) / 2500.0).coerceIn(0.0, 1.0)
                val qM = (PI * mf * modeTaus[m] * effQScale * geomQBoosts[m]).coerceIn(1.5, qCap)
                if (modeStopTicks == null || i < modeStopTicks[m]) {
                    resonators[m].setFrequencyAndQ(mf, qM, rampSamples)
                }
            }
            lastUpdatedHz = instHz
        }

        private fun stepExciter(t: Double, white: Double): Double = when (patch.exciter) {
            ModalExciter.MALLET_IMPULSE -> {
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
                            if (!clapBurstStarted[b]) {
                                clapBurstStarted[b] = true
                                clapBurstEnv[b] = 1.0
                            }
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

        private fun stepModalBank(i: Int, exciterSig: Double): Double {
            var modalSum = 0.0
            val nlCouple = if (useNonlinearModeCoupling) {
                (lastModalOut * lastModalOut * 0.045 * dynamic).coerceAtMost(0.12)
            } else 0.0
            for (m in 0 until modeCount) {
                val gain = modeGains[m]
                if (gain > 0.0 && (modeStopTicks == null || i < modeStopTicks[m])) {
                    val modeIn = if (m >= 3 && nlCouple > 0.0) exciterSig + nlCouple else exciterSig
                    modalSum += resonators[m].process(modeIn) * gain
                }
            }
            var modalOut = modalSum * modeNorm * 0.68
            lastModalOut = modalOut
            return modalOut
        }

        private fun stepWaveguide(exciterSig: Double, modalOut: Double): Double {
            val buf = wgBuffer ?: return modalOut
            if (abs(instHz - cachedWgHz) > .001) {
                val omega = TWO_PI * instHz / renderRate
                val lpPhaseDelay = if (omega > 1e-6) {
                    atan2(wgDamp * sin(omega), 1.0 - wgDamp * cos(omega)) / omega
                } else wgDamp / (1.0 - wgDamp)
                val rawDelay = (renderRate / instHz - lpPhaseDelay).coerceIn(2.0, (WG_BUFFER_SIZE - 8).toDouble())
                cachedWgIntDelay = rawDelay.toInt()
                cachedWgFrac = rawDelay - cachedWgIntDelay
                cachedWgHz = instHz
            }
            val tap0 = buf[(wgWriteIdx - cachedWgIntDelay) and WG_BUFFER_MASK]
            val tap1 = buf[(wgWriteIdx - cachedWgIntDelay - 1) and WG_BUFFER_MASK]
            val delayed = tap0 + (tap1 - tap0) * cachedWgFrac
            wgLpState += (1.0 - wgDamp) * (delayed - wgLpState)
            val apOut = wgLpState
            val rawLoopIn = exciterSig * 0.65 + apOut * wgFb
            val loopDc = rawLoopIn - wgDcPrevIn + wgDcCoeff * wgDcPrevOut
            wgDcPrevIn = rawLoopIn
            wgDcPrevOut = loopDc
            buf[wgWriteIdx] = loopDc.coerceIn(-2.0, 2.0)
            wgWriteIdx = (wgWriteIdx + 1) and WG_BUFFER_MASK
            return modalOut * (1.0 - wgMix * 0.55) + apOut * wgMix * 1.15
        }

        private fun stepWires(t: Double, white: Double, totalResonator: Double): Double {
            val shapedResonator = when {
                modalHatHpf != null -> modalHatHpf.processHighPass(totalResonator) * 1.45
                modalShakerHpf != null -> modalShakerHpf.processHighPass(totalResonator) * 1.38
                modalCowbellHpf != null -> modalCowbellHpf.processHighPass(totalResonator) * 1.12
                else -> totalResonator
            }
            if (wireMix <= 0.0) return shapedResonator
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
            val mirlitonHarm = if (isMirlitonBody) {
                val normRes = shapedResonator * outputGain
                val reedDrive = 1.0 + wireMix * 3.2
                (FastDspMath.fastTanh(normRes * reedDrive) - normRes) * invOutputGain * 0.35
            } else 0.0
            val sympBuzz = rattle * (resBuzzEnv * 1.90 + absRes * 1.20) * activeWireEnv * wireMix * 2.6
            return shapedResonator * (1.0 - wireMix * 0.16) + mirlitonHarm + sympBuzz
        }

        private fun stepShellAndTone(withWires: Double): Double {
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
            val cavity = if (config.cavityMix > 0f) {
                africanCavity.processBandPass(shellOut) * config.cavityMix * 0.35
            } else 0.0
            return africanTone.process(shellOut + cavity)
        }

        private fun writeOutputTick(i: Int, t: Double, receiverOutput: Double) {
            val frame = i ushr oversampleShift
            val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
            val releaseNorm = ((length - 1 - frame) / releaseSamples).coerceIn(0.0, 1.0)
            val release = 0.5 * (1.0 - cos(PI * releaseNorm))
            val punch = SynthAudioCommon.transientMultiplier(t, patch.transientPunch, 0.015, 0f)
            val refinedOut = voiceRefinement.process(receiverOutput, t, instHz) * headroomScale
            if (postChain.step(i, refinedOut, attack * release * level * velGain * punch * outputGain)) {
                val limited = postChain.outputSample
                if (pcm.isNotEmpty()) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }
}
