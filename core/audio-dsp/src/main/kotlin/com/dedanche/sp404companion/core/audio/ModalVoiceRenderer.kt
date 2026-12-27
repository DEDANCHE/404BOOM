package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * Physical-Modeling `[MDL]` Modal Resonator + Waveguide + Acoustic Shell Synthesizer.
 *
 * Rebuilt from zero around true acoustic percussion physics:
 * - **12-Mode TPT Modal Bank + 4-Mode Bronze/Plate Ombak Doublets**: Exact frequency/Q impulse-invariant
 *   scaling so low drum fundamentals carry full acoustic weight while upper modes obey natural mallet rolloff.
 * - **Hertzian Nonlinear Mallet Contact & Direct Acoustic Click**: Force curve `sin(pi * t / T_c)^alpha`
 *   (soft felt yarn `alpha ~ 1.4` to hard wood/metal `alpha ~ 3.2`) plus direct-radiated contact transient.
 * - **Helmholtz Stick-Slip Bow Friction**: Non-monotonic Friedlander friction curve for realistic bowed
 *   cymbals, singing bowls, vibraphones, and rubbed cuicas.
 * - **Cubic Hermite Karplus-Strong Waveguide + Stiffness Allpass + Strike-Position Comb**: 4-tap Catmull-Rom
 *   fractional delay eliminates pitch-dependent linear-interpolation dulling, with exact LP + allpass + DC
 *   phase-delay compensation for razor-accurate tuning across all registers.
 * - **Coupled Helmholtz Shell Air-Cavity, Nonlinear Steel-Pan/Gong Shimmer Bridge & Membrane Tension Droop**.
 * - **Sub-Clean 4-Channel Hadamard FDN Shell/Room Cavity** with geometry-scaled tap lengths and 115 Hz HPF.
 *
 * Note: The `[AFR]` receiver path stays on `ModalDrumSynth.renderAfrican` untouched.
 */
object ModalVoiceRenderer {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI
    private const val MODE_COUNT = 12
    private const val WG_BUFFER_SIZE = 32768
    private const val WG_BUFFER_MASK = WG_BUFFER_SIZE - 1

    private enum class ModalNormMode {
        IMPULSE,
        NOISE_BURST,
        BOWED
    }

    /** TPT band-pass modal resonator with physics-calibrated impulse/noise/bow gain and smooth glides. */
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
            val g = tan(PI * safeF / sampleRate)
            // Match the analog amplitude decay via the bilinear pole radius.
            // Keep the preset Q for excitation normalization; bound the correction
            // to underdamped poles for very low-Q modes.
            val decay = PI * safeF / (sampleRate * safeQ)
            val damping = ((1.0 + g * g) * tanh(decay) / g).coerceAtMost(2.0)
            val targetA1 = 1.0 / (1.0 + g * (g + damping))
            val targetA2 = g * targetA1
            val targetA3 = g * targetA2
            // Balanced TPT impulse-invariant scaling at a fixed 96 kHz reference so 48k/96k/4x keep identical spectral tilt
            val gRef = tan(PI * safeF.coerceAtMost(96000.0 * 0.45) / 96000.0)
            val targetScale = when (normMode) {
                ModalNormMode.BOWED -> 3.8 / (sqrt(maxOf(1.0, safeQ * 0.015)) * (1.0 + 4.5 * gRef))
                ModalNormMode.NOISE_BURST -> 1.0 / (sqrt(safeQ) * (1.0 + 4.5 * gRef))
                ModalNormMode.IMPULSE -> 1.0 / (sqrt(1.0 + safeQ * 0.035) * (0.45 + 6.5 * gRef))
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

    /** Catmull-Rom cubic Hermite fractional delay read on power-of-two circular buffer. */
    private fun readCubicWg(buf: DoubleArray, writeIdx: Int, delay: Double): Double {
        val intDelay = delay.toInt()
        val frac = delay - intDelay
        val i1 = (writeIdx - intDelay) and WG_BUFFER_MASK
        val i0 = (i1 + 1) and WG_BUFFER_MASK
        val i2 = (i1 - 1) and WG_BUFFER_MASK
        val i3 = (i1 - 2) and WG_BUFFER_MASK
        val y0 = buf[i0]
        val y1 = buf[i1]
        val y2 = buf[i2]
        val y3 = buf[i3]
        val c0 = y1
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * frac + c2) * frac + c1) * frac + c0
    }

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun render(patch: ModalDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = modalCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level.bounded(0.85f, 0f, 1f) <= 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        return ModalSession(patch, velocity, checked).execute()
    }

    fun renderFloat(patch: ModalDrumPatch, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        val checked = modalCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || patch.level.bounded(0.85f, 0f, 1f) <= 0f) return FloatArray(SAMPLE_RATE / 10)
        return FloatRenderCapture.captureNative { ModalSession(patch, velocity, checked, floatOnly = true).execute() }
    }

    private class ModalSession(
        private val patch: ModalDrumPatch,
        velocity: Int,
        private val checked: () -> Unit,
        private val floatOnly: Boolean = false
    ) {
        val modeCount = MODE_COUNT
        val random = FastAudioRng(patch.seed.toLong() xor 0xA54FF53A5F1D36F1UL.toLong())
        val wireRandom = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val clapRandom = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val baseHz = patch.fundamentalHz.bounded(160f, 32f, 8000f).toDouble()
        val decaySec = patch.decayMs.bounded(220f, 25f, 1600f) / 1000.0
        val baseQ = patch.resonanceQ.bounded(28f, 3f, 140f).toDouble()
        val damping = patch.damping.bounded(0.45f, 0f, 1f).toDouble()
        val hardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()
        val rawBendSemi = patch.pitchBendSemi.bounded(0f, -18f, 24f).toDouble()
        val bendSec = patch.pitchBendMs.bounded(45f, 4f, 400f) / 1000.0
        val wireMix = patch.wireMix.bounded(0f, 0f, 1f).toDouble()
        val wireDecaySec = patch.wireDecayMs.bounded(110f, 10f, 800f) / 1000.0
        val wireHpHz = patch.wireHpHz.bounded(2400f, 400f, 14000f).toDouble()
        val wgMix = patch.waveguideMix.bounded(0f, 0f, 1f).toDouble()
        val wgFb = patch.waveguideFeedback.bounded(0.965f, 0.75f, 0.997f).toDouble()
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.3)

        // Harder velocity increases upper modal excitation brightness and shortens Hertzian mallet contact time
        val effHardness = (hardness * (0.55 + 0.45 * dynamic)).coerceIn(0.0, 1.0)
        val rawWgDamp = patch.waveguideDamp.bounded(0.35f, 0.02f, 0.92f).toDouble()
        val dampPosition = ((rawWgDamp - 0.02) / 0.90).coerceIn(0.0, 1.0)
        val referenceWgDamp = 0.02 + 0.90 * (1.0 - (1.0 - dampPosition).pow(1.28 - 0.56 * effHardness))
        val stiffness = patch.stiffness.bounded(0.015f, 0f, 0.15f).toDouble()
        val shellRoomMix = patch.shellRoomMix.bounded(0.14f, 0f, 0.5f).toDouble()

        // Natural physical membrane tension droop on hard struck circular drumheads (only when user bend isn't upward)
        val naturalMembraneDroop = if (patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR && !patch.pitchBendUp &&
            patch.exciter == ModalExciter.MALLET_IMPULSE && abs(rawBendSemi) < 0.25 &&
            patch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.SNARE)
        ) {
            1.85 * dynamic * dynamic
        } else 0.0
        val bendSemi = (rawBendSemi + naturalMembraneDroop).coerceIn(-18.0, 24.0)
        val effBendSec = if (naturalMembraneDroop > 0.0) minOf(bendSec, 0.032) else bendSec

        val cutoff = patch.toneHz.bounded(11000f, 500f, 18000f) * (0.75 + 0.25 * dynamic)
        val drive = patch.drive.bounded(0f, 0f, 1f).toDouble()
        val attackSeconds = (patch.attackMs.bounded(0.5f, 0.1f, 30f) / 1000.0) *
            (1.0 + (1.0 - dynamic) * 1.4)
        val level = patch.level.bounded(0.85f, 0f, 1f)

        val oversampleShift = if (!OfflineRenderRate.isInteractivePreview && patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.35) 2 else 1
        val oversample = 1 shl oversampleShift
        val outputRate = SAMPLE_RATE
        val renderRate = outputRate * oversample
        val wgDamp = ModalRefinement.poleAtRate(referenceWgDamp, renderRate)
        val qScaleFactor = sqrt(baseQ / 32.0)
        val transientPunch = patch.transientPunch.bounded(0f, -1f, 1f)
        val initialRatio = ModalPitchRatio.at(bendSemi)
        val minimumHz = (baseHz * minOf(1.0, initialRatio)).coerceIn(24.0, 14000.0)
        val initialHz = if (patch.pitchBendUp) baseHz else (baseHz * initialRatio).coerceIn(24.0, 14000.0)

        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec, baseHz)
        val contact = ContactNoise.forVoice(patch.voice, renderRate, baseHz, decaySec)
        val dt = 1.0 / renderRate
        val pitchControlStride = renderRate / 12000 // 12 kHz control rate for liquid pitch glides
        val controlDt = dt * pitchControlStride
        val isSustainedExciter = patch.exciter == ModalExciter.BOW_FRICTION
        val resonatorNormMode = when (patch.exciter) {
            ModalExciter.BOW_FRICTION -> ModalNormMode.BOWED
            ModalExciter.BRUSH_BURST -> ModalNormMode.NOISE_BURST
            ModalExciter.MALLET_IMPULSE, ModalExciter.PLUCK_WAVEGUIDE -> ModalNormMode.IMPULSE
        }
        val strikePos = patch.strikePosition.bounded(0.28f, 0.05f, 0.50f).toDouble()

        // Hertzian contact pulse parameters: soft felt = 4.2 ms (alpha=1.4), hard wood/metal = 0.55 ms (alpha=3.2)
        val maxSafePulseSec = (0.35 / initialHz.coerceAtLeast(32.0)).coerceAtLeast(0.00045)
        val pulseDurSec = minOf(0.0042 - effHardness * 0.00365, maxSafePulseSec).coerceIn(0.00045, 0.006)
        val hertzAlpha = 1.4 + 1.8 * effHardness
        val malletAreaGain = (0.00215 / pulseDurSec).coerceIn(0.35, 3.8)
        val burstDecaySec = when (patch.exciter) {
            ModalExciter.BRUSH_BURST -> (decaySec * 0.35).coerceIn(0.015, 0.14)
            ModalExciter.PLUCK_WAVEGUIDE -> 0.0035
            ModalExciter.BOW_FRICTION -> (decaySec * 0.55).coerceIn(0.04, 0.45)
            ModalExciter.MALLET_IMPULSE -> 0.0014
        }
        val burstStep = exp(-dt / burstDecaySec)
        var burstEnv = 1.0
        val stickDecayStep = exp(-dt / (pulseDurSec * 0.75 + 0.0005))
        var stickNoiseEnv = 1.0

        // Geometry classification & acoustic shaping
        val ratios = patch.geometry.ratios.copyOf()
        val isGong = patch.geometry == ModalGeometry.BELL_BRONZE &&
            (patch.voice == DrumVoice.COWBELL || (patch.voice == DrumVoice.CYMBAL && baseHz < 420.0))
        val isModalHatOrCymbal = (patch.voice == DrumVoice.CLOSED_HAT || patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL) && !isGong
        val isModalCowbell = patch.voice == DrumVoice.COWBELL && !isGong
        val isBronzeOrPlate = patch.geometry == ModalGeometry.BELL_BRONZE || patch.geometry == ModalGeometry.PLATE_METAL
        val modalHatHpf = if (isModalHatOrCymbal) {
            val hpfHz = when {
                patch.geometry == ModalGeometry.BAR_MARIMBA -> 1500.0
                patch.voice == DrumVoice.CYMBAL -> 2800.0
                else -> 3600.0
            }
            ResonantSvf(hpfHz, 0.80, renderRate)
        } else null
        val cymbalAirHpf = if (patch.voice == DrumVoice.CYMBAL && !isGong) {
            ResonantSvf(6800.0, 0.90, renderRate)
        } else null
        val modalCowbellHpf = if (isModalCowbell) {
            ResonantSvf((baseHz * 0.78).coerceIn(300.0, 560.0), 0.75, renderRate)
        } else null

        // Direct acoustic stick/mallet contact-click filter (adds authentic physical wood/metal tap)
        val useDirectClick = patch.exciter == ModalExciter.MALLET_IMPULSE && !isModalHatOrCymbal && patch.voice != DrumVoice.SHAKER
        val directClickHz = if (patch.voice == DrumVoice.KICK) {
            (360.0 + effHardness * effHardness * 1700.0).coerceIn(340.0, 2200.0)
        } else {
            (520.0 + effHardness * effHardness * 5200.0).coerceIn(420.0, 7200.0)
        }
        val directClickFilter = if (useDirectClick) {
            ResonantSvf(directClickHz, if (patch.voice == DrumVoice.KICK) 1.25 else 1.85, renderRate)
        } else null
        val directClickMix = when (patch.voice) {
            DrumVoice.RIMSHOT -> 0.14 + 0.12 * effHardness
            DrumVoice.KICK -> 0.03 + 0.045 * effHardness
            else -> 0.06 + 0.09 * effHardness
        }

        // Coupled Helmholtz shell air-cavity resonator (adds 3D wood/drumhead chest resonance)
        val useShellCavity = !isModalHatOrCymbal && patch.voice != DrumVoice.SHAKER &&
            patch.geometry in setOf(ModalGeometry.MEMBRANE_CIRCULAR, ModalGeometry.TUBE_HOLLOW, ModalGeometry.BAR_MARIMBA)
        val cavityFreqHz = when (patch.geometry) {
            ModalGeometry.MEMBRANE_CIRCULAR -> (baseHz * if (patch.caribbeanCavity) 0.65 else 0.78).coerceIn(42.0, 420.0)
            ModalGeometry.TUBE_HOLLOW -> (baseHz * 1.44).coerceIn(75.0, 1400.0)
            else -> (baseHz * 1.98).coerceIn(110.0, 2200.0)
        }
        val shellCavityRes = if (useShellCavity) ResonantSvf(cavityFreqHz, if (patch.caribbeanCavity) 2.4 else 3.2, renderRate) else null
        val shellCavityMix = when (patch.geometry) {
            ModalGeometry.TUBE_HOLLOW -> 0.24
            ModalGeometry.MEMBRANE_CIRCULAR -> if (patch.voice == DrumVoice.KICK) 0.18 else 0.16
            else -> 0.14
        }

        // 12-Mode Parallel Resonator Bank + 4-Mode Ombak Beating Doublets for Bronze Bells / Steel Pans
        val modeTaus = DoubleArray(modeCount) { m ->
            (decaySec / (1.0 + m * (0.42 + 1.85 * damping + if (patch.caribbeanCavity) 0.22 * damping else 0.0))).coerceAtLeast(0.004)
        }
        val modeStretch = DoubleArray(modeCount) { m ->
            val r = if (isModalCowbell && m == 1) 1.4815 else ratios[m]
            r * sqrt(1.0 + stiffness * m * m)
        }
        val geometryBoosts = DoubleArray(modeCount) { m ->
            when (patch.geometry) {
                ModalGeometry.BELL_BRONZE -> 1.15 + m * 0.16
                ModalGeometry.PLATE_METAL -> 1.0 + m * 0.14
                ModalGeometry.TUBE_HOLLOW -> 1.10 + m * 0.06
                ModalGeometry.BAR_MARIMBA -> 1.0 + m * 0.08
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.10 * damping)
            }
        }
        val modeActive = BooleanArray(modeCount) { ModalRefinement.modeGuard(minimumHz * modeStretch[it], outputRate) > 0.0 }
        val modeMaxTaus = DoubleArray(modeCount) { m ->
            val frequency = (minimumHz * modeStretch[m]).coerceIn(24.0, renderRate * 0.45)
            (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0) / (PI * frequency)
        }

        val sourceSeconds = when (patch.exciter) {
            ModalExciter.MALLET_IMPULSE -> maxOf(pulseDurSec, (pulseDurSec * 0.75 + 0.0005) * 12.0)
            ModalExciter.PLUCK_WAVEGUIDE -> pulseDurSec * 1.4
            ModalExciter.BRUSH_BURST -> burstDecaySec * 12.0 + if (patch.voice == DrumVoice.CLAP) 0.035 else 0.0
            ModalExciter.BOW_FRICTION -> burstDecaySec * 12.0 + 0.012
        }
        val longestModeTau = modeMaxTaus.indices.filter { modeActive[it] }.maxOfOrNull { modeMaxTaus[it] } ?: 0.0
        val waveguideTau = if (wgMix > 0.0) -1.0 / (ln(wgFb) * minimumHz) else 0.0
        val wireTau = if (wireMix > 0.0) wireDecaySec else 0.0
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val maximumSeconds = maxOf(
            sourceSeconds + maxOf(longestModeTau, waveguideTau) * 9.2,
            wireTau * 9.2 + if (patch.voice == DrumVoice.CLAP) 0.035 else 0.0,
            bellTau * 9.2
        ) + 0.18
        val lastEvent = maxOf(
            sourceSeconds,
            if (patch.caribbeanChacha && patch.voice == DrumVoice.SHAKER) decaySec else 0.0,
            if (patch.voice == DrumVoice.CLAP) 0.035 else 0.0,
            if (patch.exciter == ModalExciter.BOW_FRICTION) 0.06 else 0.0,
            when (patch.articulation) {
                VoiceArticulation.FORWARD -> decaySec * 0.16
                VoiceArticulation.BACKWARD -> decaySec * 0.48
                else -> 0.0
            }
        )
        val tail = ModalRenderTail(SAMPLE_RATE, maximumSeconds, lastEvent)
        val length = tail.maxFrames
        val pcm = if (floatOnly) null else ShortArray(length)
        var frames = length
        val modeStopTicks = IntArray(modeCount) { m ->
            ((sourceSeconds + modeMaxTaus[m] * 18.0) * renderRate).toInt().coerceAtMost(length * oversample)
        }
        // Compact only at an existing stop tick, preserving summation order and mode IDs.
        private val liveModes = IntArray(modeCount)
        private var liveCount = 0
        private var nextModeStop = Int.MAX_VALUE
        private var gainsMoving = false

        init {
            for (m in 0 until modeCount) {
                if (modeActive[m]) {
                    liveModes[liveCount++] = m
                    nextModeStop = minOf(nextModeStop, modeStopTicks[m])
                }
            }
        }

        private fun retireModes(tick: Int) {
            var count = 0
            nextModeStop = Int.MAX_VALUE
            for (index in 0 until liveCount) {
                val m = liveModes[index]
                if (modeStopTicks[m] > tick) {
                    liveModes[count++] = m
                    nextModeStop = minOf(nextModeStop, modeStopTicks[m])
                }
            }
            liveCount = count
        }

        val resonators = Array(modeCount) { m ->
            val frequency = (initialHz * modeStretch[m]).coerceIn(24.0, renderRate * 0.45)
            val qM = (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
            ModalResonator(frequency, qM, renderRate, normMode = resonatorNormMode)
        }

        // 4 Paired Ombak / Steel-Pan Beating Doublets (detuned +3.2..+6.8 Hz on BELL_BRONZE & PLATE_METAL)
        val useOmbakDoublets = isBronzeOrPlate && !isModalCowbell &&
            patch.voice != DrumVoice.KICK && patch.voice != DrumVoice.SNARE
        val ombakOffsetsHz = doubleArrayOf(3.4, 4.9, 6.2, 7.8)
        val ombakResonators = if (useOmbakDoublets) Array(4) { m ->
            val frequency = (initialHz * modeStretch[m] + ombakOffsetsHz[m]).coerceIn(24.0, renderRate * 0.45)
            val qM = (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
            ModalResonator(frequency, qM, renderRate, normMode = resonatorNormMode)
        } else null

        val modeBaseGains = DoubleArray(modeCount)
        val modeGains = DoubleArray(modeCount) { m ->
            val modeFreq = initialHz * modeStretch[m]
            val nominalFrequency = baseHz * modeStretch[m]
            val nyquistGuard = ModalRefinement.modeGuard(modeFreq, outputRate)
            val tilt = (0.36 + 0.64 * effHardness).pow(m * 0.50)
            val geomWeight = when (patch.geometry) {
                ModalGeometry.BAR_MARIMBA -> if (m == 1) 0.72 else 1.0 / (1.0 + m * 0.52)
                ModalGeometry.TUBE_HOLLOW -> if (m <= 2) 0.90 else 1.0 / (1.0 + m * 0.44)
                ModalGeometry.BELL_BRONZE -> if (m == 3) 0.88 else 1.0 / (1.0 + m * 0.28)
                ModalGeometry.PLATE_METAL -> 1.0 / (1.0 + m * 0.34)
                ModalGeometry.MEMBRANE_CIRCULAR -> 1.0 / (1.0 + m * 0.52)
            }
            val lowFreqComp = if (!isSustainedExciter && m == 0 && nominalFrequency < 180.0) {
                (180.0 / nominalFrequency.coerceAtLeast(32.0)).pow(0.32)
            } else 1.0
            val voiceModeScale = when {
                isModalHatOrCymbal && patch.geometry == ModalGeometry.BAR_MARIMBA -> when (m) {
                    0 -> 0.25
                    1 -> 0.65
                    2 -> 1.15
                    else -> 1.45
                }
                isModalHatOrCymbal -> when (m) {
                    0 -> 0.06
                    1 -> 0.18
                    2 -> 0.42
                    else -> 1.38
                }
                isModalCowbell && (m == 0 || m == 1) -> 1.48
                patch.voice == DrumVoice.KICK -> when (m) {
                    0 -> 2.05
                    1 -> 0.65
                    else -> 0.34 / (1.0 + (m - 1) * 0.55)
                }
                patch.voice == DrumVoice.SNARE -> when (m) {
                    0 -> 1.45
                    1 -> 1.15
                    2 -> 0.85
                    else -> 0.65 / (1.0 + (m - 2) * 0.25)
                }
                patch.voice == DrumVoice.CLAP -> when (m) {
                    0 -> 0.42
                    1 -> 0.72
                    else -> 1.05 / (1.0 + (m - 1) * 0.22)
                }
                else -> 1.0
            }
            val spatialWeight = if (patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR) {
                // 2D circular drumhead radial/angular Bessel nodal weighting:
                // center strikes (strikePos -> 0.50 => r -> 0) emphasize radially symmetric J01/J02/J03;
                // edge strikes (strikePos -> 0.05 => r -> 0.86) excite angular modes.
                val r = ((0.50 - strikePos) / 0.45).coerceIn(0.0, 1.0) * 0.86
                when (m) {
                    0 -> cos(PI * 0.45 * r).coerceAtLeast(0.20)                      // J01 fundamental
                    3 -> abs(cos(PI * 1.18 * r)).coerceAtLeast(0.14)                 // J02 second radial
                    8 -> abs(cos(PI * 1.82 * r)).coerceAtLeast(0.10)                 // J03 third radial
                    1 -> (0.12 + 0.88 * sin(PI * 0.92 * r)).coerceIn(0.10, 1.0)      // J11 first angular
                    2 -> (0.08 + 0.92 * sin(PI * 0.85 * r).pow(1.4)).coerceIn(0.08, 1.0) // J21
                    else -> (0.10 + 0.90 * abs(sin((m + 1) * PI * (0.15 + 0.70 * r)))).coerceIn(0.08, 1.0)
                }
            } else {
                0.02 + 0.98 * abs(sin((m + 1) * PI * strikePos))
            }
            val weight = tilt * geomWeight * spatialWeight * lowFreqComp * voiceModeScale
            modeBaseGains[m] = if (modeActive[m]) weight else 0.0
            modeBaseGains[m] * nyquistGuard
        }
        val modeNorm = 1.0 / modeBaseGains.sum().coerceAtLeast(0.25)
        val modeGainSteps = DoubleArray(modeCount)
        val ombakGains = DoubleArray(4) { m -> ModalRefinement.modeGuard(initialHz * modeStretch[m] + ombakOffsetsHz[m], outputRate) }
        val ombakGainSteps = DoubleArray(4)

        // Nonlinear bronze / steel-pan harmonic energy-transfer bridge strength
        val nonlinearShimmerAmt = when {
            patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.SNARE -> 0.0
            isGong -> 0.12
            patch.geometry == ModalGeometry.PLATE_METAL && !isModalHatOrCymbal -> 0.09
            isModalHatOrCymbal -> 0.08
            else -> 0.0
        }

        // Cubic Hermite Karplus-Strong waveguide with stiffness dispersion allpass & strike-position comb
        val wgBuffer = if (wgMix > 0.0) DoubleArray(WG_BUFFER_SIZE) else null
        var wgWriteIdx = 0
        var wgLpState = 0.0
        var cachedWgHz = -1.0
        var wgDelay = (renderRate / initialHz).coerceIn(4.0, (WG_BUFFER_SIZE - 16).toDouble())
        var wgDelayStep = 0.0
        var wgDelayRemaining = 0
        var wgDcPrevIn = 0.0
        var wgDcPrevOut = 0.0
        val wgDcCoeff = exp(-TWO_PI * 4.0 / renderRate)
        // 1st-order stiffness dispersion allpass H(z) = (a + z^-1) / (1 + a z^-1)
        val wgStiffCoeff = (stiffness * 3.8).coerceIn(0.0, 0.52)
        var wgApX1 = 0.0
        var wgApY1 = 0.0
        // Strike-position exciter comb delay line for localized pluck/tube strike
        val wgCombLen = ((renderRate / initialHz) * strikePos).roundToInt().coerceIn(2, (renderRate / 24.0 * 0.5).roundToInt())
        val wgCombBuf = if (wgMix > 0.0 && patch.exciter == ModalExciter.PLUCK_WAVEGUIDE) DoubleArray(wgCombLen) else null
        var wgCombIdx = 0

        // Sympathetic snare wire / brush rattle noise layer (dual-band shell crack + 6 kHz coiled wire sizzle)
        val wireHpAlpha = 1.0 - exp(-TWO_PI * wireHpHz / renderRate)
        val wireLpAlpha = 1.0 - exp(-TWO_PI * (if (isModalHatOrCymbal) 13500.0 else 10800.0) / renderRate)
        var wireLowNoise = 0.0
        var wireHpLp = 0.0
        val wireStep = exp(-dt / wireDecaySec.coerceAtLeast(1e-4))
        var wireEnv = 1.0
        val wireBpf = if (wireMix > 0.0) {
            val wireCenter = if (patch.voice == DrumVoice.SNARE) {
                (wireHpHz * 1.20).coerceIn(1100.0, 8500.0)
            } else {
                (wireHpHz * 1.35).coerceIn(1200.0, 9500.0)
            }
            ResonantSvf(wireCenter, if (patch.voice == DrumVoice.SNARE) 1.05 else 1.35, renderRate)
        } else null
        val wireSizzleHpf = if (wireMix > 0.0 && patch.voice == DrumVoice.SNARE) {
            ResonantSvf(6000.0, 1.1, renderRate)
        } else null
        val clapPalmBpf = if (wireMix > 0.0 && patch.voice == DrumVoice.CLAP) {
            ResonantSvf((1180.0 + (baseHz - 250.0) * 1.8).coerceIn(1050.0, 1650.0), 1.85, renderRate)
        } else null
        var clapBurstGate = 1.0
        var snareHeadEnv = 0.0
        val snareHeadRel = exp(-dt / 0.008)
        var wireAttack = if (patch.voice == DrumVoice.SNARE) 0.0 else 1.0
        val wireAttackStep = 1.0 - exp(-dt / 0.0012)

        // Control-rate (12 kHz) pitch-bend envelope with internal-rate coefficient interpolation
        val bendControlStep = exp(-controlDt / effBendSec.coerceAtLeast(1e-4))
        var bendEnv = 1.0

        // Geometry-scaled 4-Channel Hadamard FDN Acoustic Shell / Room Cavity with 115 Hz sub-protect HPF
        val fdnScale = renderRate / 96000.0
        val fdnSizeMult = when (patch.geometry) {
            ModalGeometry.BELL_BRONZE -> 1.45
            ModalGeometry.PLATE_METAL -> 1.25
            ModalGeometry.BAR_MARIMBA, ModalGeometry.TUBE_HOLLOW -> 0.85
            ModalGeometry.MEMBRANE_CIRCULAR -> 1.05
        }
        val fdnLen0 = (137 * fdnScale * fdnSizeMult).roundToInt().coerceAtLeast(48)
        val fdnLen1 = (211 * fdnScale * fdnSizeMult).roundToInt().coerceAtLeast(64)
        val fdnLen2 = (307 * fdnScale * fdnSizeMult).roundToInt().coerceAtLeast(96)
        val fdnLen3 = (439 * fdnScale * fdnSizeMult).roundToInt().coerceAtLeast(128)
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
        val fdnDamp = poleAtRenderRate(0.38 * 0.38, renderRate / 48000)
        val fdnFb = if (isBronzeOrPlate) 0.42 else 0.34
        val fdnHpAlpha = exp(-TWO_PI * 115.0 / renderRate)
        var fdnHpState = 0.0
        var fdnHpPrev = 0.0

        // Dynamic 2-Pole Acoustic Air-Radiation Filter (bright attack warming smoothly into resonance)
        val radFilterQ = when (patch.geometry) {
            ModalGeometry.BELL_BRONZE, ModalGeometry.PLATE_METAL -> 0.96
            ModalGeometry.TUBE_HOLLOW, ModalGeometry.BAR_MARIMBA -> 0.88
            ModalGeometry.MEMBRANE_CIRCULAR -> 0.78
        }
        val radiationSvf = ResonantSvf(cutoff.toDouble(), radFilterQ, renderRate)
        var radEnv = 1.0
        val radDecayStep = exp(-dt / (decaySec * 0.65).coerceAtLeast(0.025))
        var lastRadCut = cutoff.toDouble()
        val useReboundChatter = patch.exciter == ModalExciter.MALLET_IMPULSE && effHardness > 0.55 &&
            patch.voice != DrumVoice.KICK &&
            patch.geometry in setOf(ModalGeometry.BAR_MARIMBA, ModalGeometry.BELL_BRONZE, ModalGeometry.PLATE_METAL)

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
        ).apply {
            if (patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
                patch.voice == DrumVoice.PERC && patch.geometry == ModalGeometry.MEMBRANE_CIRCULAR
            ) limitVintageColorToTonalBand()
        }

        var instHz = initialHz
        var lastUpdatedHz = initialHz
        var lastModalOut = 0.0
        var lastFundOut = 0.0

        // Clap multi-burst jitter if ModalExciter.BRUSH_BURST is used on a clap voice
        val isClap = patch.voice == DrumVoice.CLAP
        val clapBurstStart = DoubleArray(4) { b ->
            if (isClap && b > 0) (b * 0.011 + clapRandom.nextDouble(-0.0015, 0.0015)).coerceAtLeast(0.0) else b * 0.011
        }
        val clapBurstEnv = DoubleArray(4)
        val clapBurstStarted = BooleanArray(4)
        val clapBurstStep = exp(-dt / 0.0045)

        var bowAttack = 0.0
        val bowAttackStep = 1.0 - exp(-dt / 0.012)
        var bowVibPhase = 0.0
        val bowVibInc = 4.8 / renderRate
        val headroomScale = 0.72 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * 0.45)
        var modalCanReturn = false
        var rawPulse = 0.0
        val noiseStride = if (SynthesisRenderProfile.current.dynamicExcitation) renderRate / 96000 else outputRate / 48000
        var heldWhite = 0.0
        var heldWire = 0.0
        val chacha = if (patch.caribbeanChacha && patch.voice == DrumVoice.SHAKER) ChachaCollisions(renderRate.toDouble()) else null
        val chachaRng = FastAudioRng(patch.seed.toLong() xor 0x434841434841L)
        val chachaRandom: () -> Double = chachaRng::nextUnitDouble
        val chachaGourd = if (chacha != null) ResonantSvf(1280.0, 1.8, renderRate) else null

        fun execute(): ShortArray {
            var nextBend = if (bendSemi != 0.0) 0 else Int.MAX_VALUE
            var nextNoise = 0
            for (i in 0 until length * oversample) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checked()
                val t = i * dt

                if (i == nextModeStop) retireModes(i)
                if (i == nextBend) {
                    updateBend()
                    nextBend += pitchControlStride
                }

                val refreshNoise = i == nextNoise
                if (refreshNoise) {
                    nextNoise += noiseStride
                    heldWhite = if (t < sourceSeconds) random.nextSignedDouble() else 0.0
                }
                val white = if (t < sourceSeconds) contact?.process(heldWhite) ?: heldWhite else 0.0
                val exciterSig = if (chacha != null) {
                    val duration = decaySec.coerceAtLeast(0.001)
                    val arch = sin(PI * (t / duration).coerceIn(0.0, 1.0))
                    chacha.step(if (t < duration) 2200.0 * (0.15 + 0.85 * arch) else 0.0, chachaRandom)
                    val grain = chacha.value * exp(-t / duration)
                    grain * 0.35 + (chachaGourd?.processBandPass(grain) ?: 0.0) * 0.5
                } else stepExciter(t, white)
                val modalOut = stepModalBank(white, exciterSig)
                lastModalOut = modalOut
                val totalResonator = stepWaveguide(exciterSig, modalOut)
                val withWires = stepWires(refreshNoise, totalResonator)
                val shellOut = stepShellAndRad(i, withWires)

                radEnv *= radDecayStep
                val receiverOutput = radiationSvf.process(shellOut)

                val frame = i ushr oversampleShift
                val attack = if (t < attackSeconds) 0.5 * (1.0 - cos(PI * (t / attackSeconds))) else 1.0
                val release = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.015, 0f)
                val refinedOut = voiceRefinement.process(receiverOutput, t, instHz) * headroomScale
                if (postChain.step(i, refinedOut, attack * release * level * velGain * punch)) {
                    val limited = postChain.outputSample
                    if (pcm != null) pcm[frame] = (limited * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, pcm?.get(frame) ?: 0) && !modalCanReturn) {
                        frames = frame + 1
                        break
                    }
                }
            }

            val result = if (pcm != null) tail.finish(pcm, frames) else {
                FloatRenderCapture.finishNative(frames)
                ShortArray(0)
            }
            checked()
            return result
        }

        private fun updateBend() {
            val shape = if (patch.pitchBendUp) (1.0 - bendEnv) * bendEnv * 4.0 else bendEnv
            bendEnv *= bendControlStep
            instHz = (baseHz * ModalPitchRatio.at(bendSemi * shape)).coerceIn(24.0, 14000.0)
            val stepThreshold = (instHz * 0.0004).coerceIn(0.015, 0.12)
            gainsMoving = false
            if (abs(instHz - lastUpdatedHz) > stepThreshold) {
                for (index in 0 until liveCount) {
                    val m = liveModes[index]
                    val rawFrequency = instHz * modeStretch[m]
                    val frequency = rawFrequency.coerceIn(24.0, renderRate * 0.45)
                    val targetGain = modeBaseGains[m] * ModalRefinement.modeGuard(rawFrequency, outputRate)
                    modeGainSteps[m] = (targetGain - modeGains[m]) / pitchControlStride
                    if (modeGainSteps[m] != 0.0) gainsMoving = true
                    val qM = (PI * frequency * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
                    resonators[m].setFrequencyAndQ(frequency, qM, pitchControlStride)
                    if (ombakResonators != null && m < 4) {
                        val obFreq = (rawFrequency + ombakOffsetsHz[m]).coerceIn(24.0, renderRate * 0.45)
                        val obQ = (PI * obFreq * modeTaus[m] * qScaleFactor * geometryBoosts[m]).coerceIn(1.5, 4000.0)
                        ombakResonators[m].setFrequencyAndQ(obFreq, obQ, pitchControlStride)
                        val obGuard = ModalRefinement.modeGuard(rawFrequency + ombakOffsetsHz[m], outputRate)
                        ombakGainSteps[m] = (obGuard - ombakGains[m]) / pitchControlStride
                        if (ombakGainSteps[m] != 0.0) gainsMoving = true
                    }
                }
                lastUpdatedHz = instHz
            }
        }

        private fun stepExciter(t: Double, white: Double): Double {
            rawPulse = 0.0
            return when (patch.exciter) {
                ModalExciter.MALLET_IMPULSE -> {
                    val primaryPulse = if (t < pulseDurSec) {
                        val backReaction = (1.0 - 0.32 * lastModalOut).coerceIn(0.25, 1.55)
                        sin(PI * (t / pulseDurSec)).pow(hertzAlpha) * backReaction
                    } else 0.0
                    val reboundPulse = if (useReboundChatter && t >= pulseDurSec * 1.18 && t < pulseDurSec * 1.66) {
                        val ru = (t - pulseDurSec * 1.18) / (pulseDurSec * 0.48)
                        sin(PI * ru).pow(2.0) * (0.14 * effHardness)
                    } else 0.0
                    val pulse = primaryPulse + reboundPulse
                    rawPulse = pulse
                    val stickAmt = if (patch.voice == DrumVoice.KICK) 0.004 else 0.03 + 0.09 * effHardness
                    val stickNoise = white * stickNoiseEnv * stickAmt
                    burstEnv *= burstStep
                    stickNoiseEnv *= stickDecayStep
                    pulse * malletAreaGain * 1.38 + stickNoise
                }
                ModalExciter.BRUSH_BURST -> {
                    val env = if (isClap) {
                        var bursts = 0.0
                        for (b in 0..3) {
                            if (t >= clapBurstStart[b]) {
                                if (!clapBurstStarted[b]) {
                                    clapBurstStarted[b] = true
                                    clapBurstEnv[b] = 1.0
                                    if (b == 3) wireEnv = 1.0
                                }
                                bursts += clapBurstEnv[b] * 0.72
                                clapBurstEnv[b] *= clapBurstStep
                            }
                        }
                        val tailFollow = if (t >= clapBurstStart[3]) 0.52 * wireEnv else 0.0
                        clapBurstGate = (bursts + tailFollow).coerceIn(0.0, 1.15)
                        minOf(bursts + if (t >= clapBurstStart[3]) 0.45 * burstEnv else 0.0, 1.15)
                    } else {
                        burstEnv
                    }
                    val activeBurst = if (env > 1e-5) env else 0.0
                    burstEnv *= burstStep
                    white * activeBurst * 0.92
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
                    // Friedlander / McIntyre-Schumacher-Woodhouse non-monotonic stick-slip friction law
                    bowAttack += bowAttackStep * (1.0 - bowAttack)
                    bowVibPhase = (bowVibPhase + bowVibInc).let { if (it >= 1.0) it - floor(it) else it }
                    val bowPressureMod = 1.0 + 0.08 * SynthAudioCommon.fastSinNorm(bowVibPhase)
                    val effectiveBurst = if (burstEnv > 1e-5) burstEnv * bowAttack else 0.0
                    val bowVel = (0.34 + 0.56 * effHardness) * effectiveBurst * bowPressureMod
                    val relVel = bowVel - lastFundOut * 1.25
                    val smoothSign = relVel / sqrt(relVel * relVel + 0.018)
                    val frictionCurve = smoothSign * (0.42 + 0.58 / (1.0 + abs(relVel) * 2.8))
                    val rosinNoise = 0.45 * white * effectiveBurst
                    burstEnv *= burstStep
                    frictionCurve * (1.25 * effectiveBurst + rosinNoise) + rosinNoise * 1.50
                }
            }
        }

        private fun stepModalBank(white: Double, exciterSig: Double): Double {
            val shimmerDrive = if (nonlinearShimmerAmt > 0.0) {
                val u = (lastModalOut * 1.6).coerceIn(-1.5, 1.5)
                (FastDspMath.fastTanh(u) - u) * nonlinearShimmerAmt
            } else 0.0
            var modalSum = 0.0
            modalCanReturn = false
            val bendCanReturn = bendEnv > 1e-4 && bendSemi != 0.0
            for (index in 0 until liveCount) {
                val m = liveModes[index]
                val gain = modeGains[m]
                val modeInput = if (m >= 3 && shimmerDrive != 0.0) exciterSig + shimmerDrive else exciterSig
                var mOut = resonators[m].process(modeInput)
                if (ombakResonators != null && m < 4) {
                    val obOut = ombakResonators[m].process(modeInput)
                    // The parent guard already applies to the mixed output; use a relative guard for the detuned branch.
                    val relativeGuard = ModalRefinement.relativeGuard(gain, modeBaseGains[m], ombakGains[m])
                    mOut = mOut * 0.64 + obOut * 0.42 * relativeGuard
                    if (gainsMoving) ombakGains[m] = (ombakGains[m] + ombakGainSteps[m]).coerceIn(0.0, 1.0)
                }
                if (m == 0) lastFundOut = mOut
                modalSum += mOut * gain
                if (gainsMoving) modeGains[m] = (gain + modeGainSteps[m]).coerceIn(0.0, modeBaseGains[m])
                if (bendCanReturn && gain < modeBaseGains[m] * 0.25) modalCanReturn = true
            }
            val directClick = if (directClickFilter != null && (rawPulse > 1e-5 || stickNoiseEnv > 1e-4)) {
                val clickInput = if (patch.voice == DrumVoice.KICK) {
                    rawPulse * 0.94 + white * stickNoiseEnv * 0.03
                } else {
                    rawPulse * 0.65 + white * stickNoiseEnv * 0.35
                }
                directClickFilter.processBandPass(clickInput) * directClickMix
            } else 0.0
            val shellCavity = if (shellCavityRes != null) {
                shellCavityRes.processBandPass(if (patch.caribbeanCavity) modalSum * modeNorm * 0.75 + exciterSig * 0.15 else lastFundOut * 0.75 + exciterSig * 0.15) * shellCavityMix
            } else 0.0
            return (modalSum * modeNorm * 0.68) + directClick + shellCavity
        }

        private fun stepWaveguide(exciterSig: Double, modalOut: Double): Double {
            if (wgMix <= 0.0) return modalOut
            if (abs(instHz - cachedWgHz) > 0.001) {
                val omega = TWO_PI * instHz / renderRate
                val lpPhaseDelay = if (omega > 1e-6) {
                    atan2(wgDamp * sin(omega), 1.0 - wgDamp * cos(omega)) / omega
                } else wgDamp / (1.0 - wgDamp)
                val apPhaseDelay = if (omega > 1e-6 && wgStiffCoeff > 1e-5) {
                    val numPhase = atan2(-sin(omega), wgStiffCoeff + cos(omega))
                    val denPhase = atan2(-wgStiffCoeff * sin(omega), 1.0 + wgStiffCoeff * cos(omega))
                    var delta = denPhase - numPhase
                    if (delta < 0.0) delta += TWO_PI
                    delta / omega
                } else 0.0
                val dcPhaseLead = atan2(sin(omega), 1.0 - cos(omega)) -
                    atan2(wgDcCoeff * sin(omega), 1.0 - wgDcCoeff * cos(omega))
                val targetDelay = (renderRate / instHz - lpPhaseDelay - apPhaseDelay + dcPhaseLead / omega)
                    .coerceIn(3.0, (WG_BUFFER_SIZE - 12).toDouble())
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
            if (wgDelayRemaining > 0) {
                wgDelay += wgDelayStep
                wgDelayRemaining--
            }
            val delayed = readCubicWg(wgBuffer!!, wgWriteIdx, wgDelay.coerceIn(3.0, (WG_BUFFER_SIZE - 12).toDouble()))
            wgLpState += (1.0 - wgDamp) * (delayed - wgLpState)
            val dispersed = if (wgStiffCoeff > 1e-5) {
                val apOut = wgStiffCoeff * wgLpState + wgApX1 - wgStiffCoeff * wgApY1
                wgApX1 = wgLpState
                wgApY1 = apOut
                apOut
            } else wgLpState

            val wgExc = if (wgCombBuf != null) {
                val combDel = wgCombBuf[wgCombIdx]
                wgCombBuf[wgCombIdx] = exciterSig
                if (++wgCombIdx == wgCombBuf.size) wgCombIdx = 0
                (exciterSig - combDel * 0.72) * 0.72
            } else exciterSig * 0.65

            val rawLoopIn = wgExc + dispersed * wgFb
            val loopSat = FastDspMath.fastTanh(rawLoopIn * 1.06) / 1.06
            val loopDc = loopSat - wgDcPrevIn + wgDcCoeff * wgDcPrevOut
            wgDcPrevIn = loopSat
            wgDcPrevOut = loopDc
            wgBuffer[wgWriteIdx] = loopDc.coerceIn(-2.0, 2.0)
            wgWriteIdx = (wgWriteIdx + 1) and WG_BUFFER_MASK

            return modalOut * (1.0 - wgMix * 0.55) + dispersed * wgMix * 1.15
        }

        private fun stepWires(refreshNoise: Boolean, totalResonator: Double): Double {
            val shapedResonator = when {
                modalHatHpf != null -> {
                    val hp = modalHatHpf.processHighPass(totalResonator)
                    val air = if (cymbalAirHpf != null) cymbalAirHpf.processHighPass(hp) * 0.22 else 0.0
                    hp * 1.42 + air
                }
                modalCowbellHpf != null -> modalCowbellHpf.processHighPass(totalResonator) * 1.12
                else -> totalResonator
            }
            if (wireMix <= 0.0) return shapedResonator
            val activeWireEnv = if (isClap) {
                if (clapBurstGate > 1e-5) clapBurstGate else 0.0
            } else {
                if (wireEnv > 1e-5) wireEnv else 0.0
            }
            if (refreshNoise) heldWire = if (activeWireEnv > 0.0) wireRandom.nextSignedDouble() else 0.0
            val wireWhite = heldWire * activeWireEnv
            wireLowNoise += wireHpAlpha * (wireWhite - wireLowNoise)
            val hpWire = wireWhite - wireLowNoise
            wireHpLp += wireLpAlpha * (hpWire - wireHpLp)
            val absHead = abs(shapedResonator)
            snareHeadEnv = if (absHead > snareHeadEnv) absHead else snareHeadEnv * snareHeadRel
            if (patch.voice == DrumVoice.SNARE) {
                wireAttack += wireAttackStep * (1.0 - wireAttack)
            }
            val sympMod = if (patch.voice == DrumVoice.SNARE) {
                (0.36 + 0.64 * minOf(1.0, snareHeadEnv * 4.5)) *
                    (1.0 + 0.24 * FastDspMath.fastTanh(shapedResonator * 2.2)) * wireAttack
            } else 1.0
            val wireCrack = (wireBpf?.processBandPass(wireHpLp) ?: wireHpLp) * 0.88 + wireHpLp * 0.12
            val wireAir = if (wireSizzleHpf != null) wireSizzleHpf.processHighPass(hpWire) * 0.22 else 0.0
            val rattle = if (clapPalmBpf != null) {
                clapPalmBpf.processBandPass(wireHpLp) * 0.76 + wireCrack * 0.60
            } else {
                (wireCrack + wireAir) * sympMod
            }
            val v = if (isClap) {
                shapedResonator * (1.0 - wireMix * 0.55) * (0.20 + 0.80 * minOf(1.0, clapBurstGate)) + rattle * wireMix * 1.05
            } else {
                shapedResonator * (1.0 - wireMix * 0.30) + rattle * wireMix * 0.90
            }
            wireEnv *= wireStep
            return v
        }

        private fun stepShellAndRad(i: Int, withWires: Double): Double {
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
                fdnBuf0[fdnIdx0] = inj + h0 * fdnFb
                fdnBuf1[fdnIdx1] = -inj + h1 * fdnFb
                fdnBuf2[fdnIdx2] = inj + h2 * fdnFb
                fdnBuf3[fdnIdx3] = -inj + h3 * fdnFb
                if (++fdnIdx0 == fdnLen0) fdnIdx0 = 0
                if (++fdnIdx1 == fdnLen1) fdnIdx1 = 0
                if (++fdnIdx2 == fdnLen2) fdnIdx2 = 0
                if (++fdnIdx3 == fdnLen3) fdnIdx3 = 0
                val fdnRaw = 0.5 * (h0 + h1 - h2 + h3)
                fdnHpState = fdnHpAlpha * (fdnHpState + fdnRaw - fdnHpPrev)
                fdnHpPrev = fdnRaw
                withWires * (1.0 - shellRoomMix * 0.32) + fdnHpState * shellRoomMix * 0.88
            } else withWires
            if ((i and (16 * (SAMPLE_RATE / OfflineRenderRate.STANDARD) - 1)) == 0) {
                val targetRadCut = if (isModalHatOrCymbal) {
                    cutoff.toDouble().coerceIn(2200.0, 18000.0)
                } else {
                    (cutoff * (0.62 + 0.38 * radEnv)).coerceIn(320.0, 18000.0)
                }
                if (abs(targetRadCut - lastRadCut) > 6.0) {
                    radiationSvf.setCutoff(targetRadCut)
                    lastRadCut = targetRadCut
                }
            }
            return shellOut
        }
    }
}
