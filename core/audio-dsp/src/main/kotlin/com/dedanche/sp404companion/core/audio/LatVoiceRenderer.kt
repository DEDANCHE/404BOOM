package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/**
 * [PERC] / [LAT] Latin American & Hand Percussion physical/hybrid renderer.
 * AFR keeps its own established HandPercSynth.renderAfrican path untouched.
 */
object LatVoiceRenderer {
    private val SAMPLE_RATE get() = OfflineRenderRate.current
    private const val TWO_PI = 2.0 * PI

    private val CONGA_RATIOS = doubleArrayOf(1.0, 1.594, 2.136, 2.296, 2.653, 3.156)
    private val BONGO_RATIOS = doubleArrayOf(1.0, 1.560, 2.100, 2.340, 2.780, 3.310)
    private val TIMBALE_HEAD_RATIOS = doubleArrayOf(1.0, 1.540, 2.110, 2.320, 2.910, 3.550)
    private val TIMBALE_CASCARA_RATIOS = doubleArrayOf(1.0, 1.480, 2.260, 3.380, 4.720, 6.180)
    private val WOOD_BAR_RATIOS = doubleArrayOf(1.0, 2.756, 5.404, 8.930, 12.10, 16.20)
    private val BELL_RATIOS = doubleArrayOf(1.0, 1.4815, 2.090, 2.860, 3.640, 4.420)
    private val CAJON_RATIOS = doubleArrayOf(1.0, 1.460, 2.160, 2.840, 3.620, 4.480)
    private val PANDEIRO_RATIOS = doubleArrayOf(1.0, 1.880, 2.790, 3.920, 5.240, 6.620)
    private val PLATINELA_RATIOS = doubleArrayOf(1.000, 1.372, 1.834, 2.411, 3.120, 4.080)
    private val CONGA_SLAP_WEIGHTS = doubleArrayOf(0.92, 0.43, 0.32, 0.20, 0.24, 0.18)

    fun render(patch: HandPercPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = latCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level <= 0f) {
            checked()
            return FloatRenderCapture.silence(SAMPLE_RATE / 10)
        }
        return LatSession(p, velocity, checked).execute()
    }

    private class LatSession(
        private val p: HandPercPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        val phaseRng = FastAudioRng(p.seed.toLong() xor 0x6A09E667F3BCC909uL.toLong())
        val noiseRng = FastAudioRng(p.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val beadRng = FastAudioRng(p.seed.toLong() xor 0x13198A2E03707344L)
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velScale = dynamic.pow(0.75)

        val isCuica = p.body == HandPercBody.CUICA
        val isCampana = p.body == HandPercBody.CAMPANA_AGOGO
        val isTimbale = p.body == HandPercBody.TIMBALE
        val isCajon = p.body == HandPercBody.CAJON
        val isClave = p.body == HandPercBody.CLAVE_WOOD
        val isSurdo = p.body == HandPercBody.SURDO_TAMBORA
        val isPandeiro = p.body == HandPercBody.PANDEIRO_FRAME
        val isShaker = p.body == HandPercBody.SHAKER_GUIRO
        val isCascara = isTimbale && p.articulation == HandPercArticulation.MUFFLED
        val isSlap = p.articulation == HandPercArticulation.SLAP
        val isMuffled = p.articulation == HandPercArticulation.MUFFLED
        val isHeelToe = p.articulation == HandPercArticulation.HEEL_TOE
        val isScrape = p.articulation == HandPercArticulation.SCRAPE
        val isSqueezeBend = p.articulation == HandPercArticulation.SQUEEZE_BEND
        val usesWhoop = isCuica || isScrape || isSqueezeBend
        val reference = p.latReferenceVoice
        val measuredCuica = reference == LatReferenceVoice.CUICA
        val measuredGuiro = reference == LatReferenceVoice.GUIRO
        val measuredCabasa = reference == LatReferenceVoice.CABASA
        val measuredPandeiro = reference == LatReferenceVoice.PANDEIRO
        val measuredTimbale = reference == LatReferenceVoice.TIMBALE

        val oversample = if (!OfflineRenderRate.isInteractivePreview && (
            (p.driveCharacter == DriveCharacter.WAVEFOLD && p.drive > 0.35f) ||
            isCuica || isCampana || isTimbale
        )) 4 else 2
        val outputRate = SAMPLE_RATE
        val renderRate = outputRate * oversample
        val dt = 1.0 / renderRate
        val bandScale = outputRate / 48000.0
        val bandCeiling = 22000.0 * bandScale
        val bandWidth = 2500.0 * bandScale
        val fullBandCeiling = bandCeiling - bandWidth
        // Preserve the seeded excitation clock across offline output rates.
        val noiseStride = if (SynthesisRenderProfile.current.dynamicExcitation) renderRate / 96000 else (outputRate / 48000).coerceAtLeast(1)
        var heldWhite = 0.0

        val artDecayMult = when (p.articulation) {
            HandPercArticulation.MUFFLED -> if (isCascara) 0.52 else 0.42
            HandPercArticulation.SLAP -> 0.62
            HandPercArticulation.HEEL_TOE -> 0.58
            HandPercArticulation.SCRAPE -> 0.90
            else -> 1.0
        }
        val decaySec = (p.decayMs / 1000.0) * artDecayMult
        val invDecaySec = 1.0 / decaySec.coerceAtLeast(1e-4)
        // Muffled finger-loading slightly raises skin pitch (~+0.75 semi) on hand drums
        val mufflePitchMult = if (isMuffled && (p.body == HandPercBody.CONGA || p.body == HandPercBody.BONGO || isPandeiro)) {
            LatPitchRatio.at(0.75)
        } else 1.0
        val baseHz = p.carrierHz.toDouble() * mufflePitchMult
        val cavHz = p.cavityHz.toDouble()

        val ratios = reference?.ratios ?: when {
            isCascara -> TIMBALE_CASCARA_RATIOS
            isTimbale -> TIMBALE_HEAD_RATIOS
            p.body == HandPercBody.BONGO -> BONGO_RATIOS
            isClave -> WOOD_BAR_RATIOS
            isCampana -> BELL_RATIOS
            isCajon -> CAJON_RATIOS
            isPandeiro -> PANDEIRO_RATIOS
            else -> CONGA_RATIOS
        }
        val modeCount = ratios.size
        val activeModeCount = if (isCuica) 2 else modeCount
        val modeBaseHz = DoubleArray(activeModeCount) { baseHz * ratios[it] }
        val contact = 0.16 + 0.34 * (1.0 - p.slapSnap)
        val modePhase = DoubleArray(modeCount) { if (it == 0) 0.0 else phaseRng.nextUnitDouble() }
        val modeAmp = DoubleArray(modeCount)
        val modeDecayStep = DoubleArray(modeCount)
        val modeEnv = DoubleArray(modeCount) { 1.0 }
        val referenceWeights = if (reference == LatReferenceVoice.CONGA && isSlap) CONGA_SLAP_WEIGHTS else reference?.weights

        init {
            val isHandSkin = p.body == HandPercBody.CONGA || p.body == HandPercBody.BONGO || isPandeiro
            for (m in 0 until modeCount) {
                // Authentic slap damps the fundamental (0,1) mode and excites upper rim/whip modes
                val slapModeWeight = when {
                    isSlap && isHandSkin && m == 0 -> 0.44
                    isSlap && m >= 1 -> 1.65
                    else -> 1.0
                }
                val muffleAtten = if (isMuffled && !isCascara && m >= 1) 0.34 else 1.0
                val baseW = referenceWeights?.get(m) ?: when {
                    isShaker -> if (m == 0) 0.10 else 0.22 / (m + 1)
                    isSurdo -> if (m == 0) 1.05 else 0.32 / (m + 0.85)
                    isClave -> if (m == 0) 1.0 else 0.26 / (m * m + 1.0)
                    isCampana -> if (m <= 1) 0.94 else 0.44 / (m + 0.5)
                    isCascara -> if (m == 0) 0.42 else 0.92 / (1.0 + m * 0.42)
                    p.body == HandPercBody.BONGO -> if (m == 0) 0.92 else 0.95 / (1.0 + m * 0.45)
                    else -> 1.0 / (1.0 + m * 0.70)
                }
                val strikeWeight = if (m == 0) 1.0 else 0.58 + 0.42 * abs(sin(PI * contact * (m + 1)))
                val velocityTilt = (0.54 + 0.46 * velScale).pow(m * 0.28)
                modeAmp[m] = baseW * slapModeWeight * muffleAtten * strikeWeight * velocityTilt

                val modeDampSlope = when {
                    isClave -> 1.15
                    isCampana -> 0.46
                    isSurdo -> 0.92
                    p.body == HandPercBody.BONGO -> 0.95
                    isCascara -> 0.55
                    else -> 0.65
                }
                val slapFundDamp = if (isSlap && isHandSkin && m == 0) 1.75 else 1.0
                val muffleUpperDamp = if (isMuffled && !isCascara && m >= 1) 2.1 else 1.0
                val modeTau = (decaySec / ((1.0 + m * modeDampSlope) * slapFundDamp * muffleUpperDamp)).coerceAtLeast(0.004)
                modeDecayStep[m] = exp(-dt / modeTau)
            }
        }

        // Paired beating doublets: bottom-head coupling (Surdo), asymmetric wall (Campana), second bar (Clave)
        val hasDoublet = isSurdo || reference == LatReferenceVoice.CAMPANA ||
            (reference == null && (isCampana || isClave))
        val doubletRatio = when {
            isSurdo -> 1.006
            isCampana -> 1.0085
            isClave -> 1.018
            else -> 1.0
        }
        val doubletWeight = when {
            isSurdo -> 0.24
            isCampana -> if (reference == LatReferenceVoice.CAMPANA) 0.18 else 0.32
            else -> 0.20
        }
        var doubletPhase = phaseRng.nextUnitDouble()
        var doubletEnv = if (hasDoublet) 1.0 else 0.0
        val doubletStep = exp(-dt / (decaySec * (if (isClave) 0.52 else 0.85)).coerceAtLeast(0.006))

        // Helmholtz wood-stave / Cajon sound-port / cupped-palm Clave cavity
        val cavityQ = when {
            isCajon -> 3.8
            isClave -> 6.2
            isCuica -> 4.2
            p.body == HandPercBody.BONGO -> 3.0
            isSurdo -> 3.2
            else -> 2.5
        }
        val cavityFilter = if (p.cavityMix > 0f) ResonantSvf(cavHz, cavityQ, renderRate) else null
        // Wooden stave shell-wall resonance (Conga/Bongo oak staves, Cajon birch walls, Surdo shell)
        val staveResFilter = if (p.body == HandPercBody.CONGA || p.body == HandPercBody.BONGO || isCajon || isSurdo) {
            ResonantSvf((baseHz * 3.1).coerceIn(480.0, 1150.0), 2.6, renderRate)
        } else null
        // Velocity-sensitive acoustic radiation + 16 ms transient brightness opening on hard strikes
        val baseToneHz = (p.toneHz.toDouble() * (0.64 + 0.36 * dynamic)).coerceIn(500.0, 18500.0)
        val useToneRad = isSlap || isCampana || isTimbale || isClave
        val toneRadBoostOct = if (useToneRad) 0.32 * dynamic else 0.0
        val toneRadStep = exp(-dt * oversample / 0.016)
        var toneRadEnv = if (useToneRad) 1.0 else 0.0
        var lastToneCutoff = (baseToneHz * 2.0.pow(toneRadBoostOct)).coerceIn(500.0, 18500.0)
        val toneSvf = ResonantSvf(lastToneCutoff, p.resonanceQ.toDouble(), renderRate)
        val velSqueezeMult = if (isSqueezeBend && isCuica) 1.0 else (0.72 + 0.28 * dynamic)
        val squeezeDepth = p.squeezeSemi * velSqueezeMult

        // Voice-specific physical formant & transient filters
        val slapCrackBpf = if (isSlap && (p.body == HandPercBody.CONGA || p.body == HandPercBody.BONGO || isCajon || isPandeiro)) {
            val crackHz = if (isCajon) 1950.0 else (baseHz * 7.6).coerceIn(1450.0, 2950.0)
            ResonantSvf(crackHz, 2.1, renderRate)
        } else null
        val shakerBandSvf = if (isShaker || isScrape || isHeelToe) {
            val bandHz = when (reference) {
                LatReferenceVoice.CABASA -> 9600.0
                LatReferenceVoice.MARACAS -> (baseHz * 2.1).coerceIn(2400.0, 4250.0)
                else -> (baseHz * 2.1).coerceIn(1400.0, 11200.0)
            }
            ResonantSvf(bandHz, if (measuredCabasa) 1.30 else 1.95, renderRate)
        } else null
        val guiroGourdBpf = when {
            isScrape -> ResonantSvf(if (measuredGuiro) 920.0 else 1280.0, 2.2, renderRate)
            p.caribbeanChacha -> ResonantSvf(p.carrierHz.toDouble(), 1.8, renderRate)
            else -> null
        }
        val shakerAirMix = if (measuredCabasa) 0.78 else 0.52
        val guiroGourdMix = if (measuredGuiro) 0.71 else 0.42
        val shakerAirHpf = if (isShaker || isScrape) {
            val airHz = if (measuredCabasa) 7400.0 else (baseHz * 3.4).coerceIn(3600.0, 12800.0)
            ResonantSvf(airHz, 0.90, renderRate)
        } else null
        val pandeiroAirHpf = if (isPandeiro) ResonantSvf(9000.0, 0.95, renderRate) else null
        val timbaleShellBpf = if (isTimbale && !isCascara) ResonantSvf((baseHz * 6.4).coerceIn(2200.0, 3900.0), 3.4, renderRate) else null
        val cajonSnareHpf = if (isCajon && isSlap) ResonantSvf(2600.0, 1.25, renderRate) else null
        val cajonSnareBpf = if (isCajon && isSlap) ResonantSvf(4200.0, 1.45, renderRate) else null
        val isOpenHandDrum = (p.body == HandPercBody.CONGA || p.body == HandPercBody.BONGO) && p.articulation == HandPercArticulation.OPEN
        val palmThudHz = (baseHz * 1.18).coerceIn(170.0, 340.0)
        val skinDroopSemi = if (isOpenHandDrum) (0.35 + 0.25 * dynamic) else 0.0
        val skinDroopStep = exp(-dt / 0.024)
        var skinDroopEnv = if (isOpenHandDrum) 1.0 else 0.0
        val platinelaBaseHz = 1650.0 + (p.beadDensity * 380.0) + ((p.seed and 15) * 8.0)

        // Brazilian Cuica dual sweeping vocal-tract formants (F1 chest + F2 nasal "oo->ee") + clean release
        var lastCuicaF1 = if (measuredCuica) (baseHz * 1.55).coerceIn(350.0, 1740.0) else (baseHz * 2.4).coerceIn(440.0, 1100.0)
        var lastCuicaF2 = if (measuredCuica) (baseHz * 3.20).coerceIn(800.0, 3200.0) else (baseHz * 5.8).coerceIn(1350.0, 2900.0)
        val cuicaF1 = if (isCuica) ResonantSvf(lastCuicaF1, 2.8, renderRate) else null
        val cuicaF2 = if (isCuica) ResonantSvf(lastCuicaF2, 2.4, renderRate) else null
        val cuicaDryMix = if (measuredCuica) 0.52 else 0.30
        val cuicaUpperMix = if (measuredCuica) 0.30 else 0.54
        val cuicaGrip = 0.35 + 0.65 * p.slapSnap
        val cuicaClothGain = 0.045 + 0.03 * p.slapSnap
        var cuicaStickPhase = 0.0
        val cuicaReleaseStep = exp(-8.0 * dt * invDecaySec)
        var cuicaReleaseEnv = 1.0

        // Pandeiro 6-partial cupped brass platinelas anchored cleanly at 1850.0 Hz + seeded micro-chink chatter
        val jinglePhases = DoubleArray(PLATINELA_RATIOS.size) { if (it == 0) 0.0 else phaseRng.nextUnitDouble() }
        val jingleEnvs = DoubleArray(PLATINELA_RATIOS.size) { 1.0 }
        val jingleDecayScale = when {
            measuredPandeiro && isSlap -> 0.40
            measuredPandeiro && isMuffled -> 0.48
            measuredPandeiro -> 0.62
            else -> 1.0
        }
        val jingleTau = if (isPandeiro) (0.062 + 0.045 * p.beadDensity) * jingleDecayScale else 0.0
        val jingleSteps = DoubleArray(PLATINELA_RATIOS.size) { idx ->
            val tau = (0.062 + 0.045 * p.beadDensity) * jingleDecayScale / (1.0 + idx * 0.34)
            exp(-dt / tau)
        }
        val chinkSamples = if (isPandeiro) {
            intArrayOf(
                ((0.018 + beadRng.nextUnitDouble() * 0.008) * renderRate).roundToInt(),
                ((0.036 + beadRng.nextUnitDouble() * 0.011) * renderRate).roundToInt(),
                ((0.058 + beadRng.nextUnitDouble() * 0.014) * renderRate).roundToInt()
            )
        } else null
        var nextChinkIdx = 0

        // Physical pressure-pulse exciter for Helmholtz air-pumping (Surdo, Cajon, Conga, Heel-Toe)
        val pressurePulseDur = when {
            isSurdo -> 0.0060
            isCajon -> 0.0056
            isHeelToe && !isTimbale -> 0.0065
            p.body == HandPercBody.CONGA -> 0.0046
            else -> 0.0
        }
        val pressureGain = when {
            isSurdo -> 0.92
            isCajon && !isSlap -> 0.88
            isHeelToe && !isTimbale -> 0.84
            p.body == HandPercBody.CONGA && !isSlap -> 0.56
            else -> 0.0
        } * (0.65 + 0.35 * dynamic)

        val squeezeTau = when {
            isCuica -> decaySec * 0.58
            isSurdo -> 0.038
            p.body == HandPercBody.CONGA -> 0.024
            else -> 0.026
        }.coerceAtLeast(0.008)
        val squeezeStep = exp(-dt / squeezeTau)
        var squeezeEnv = 1.0

        val slapStep = exp(-dt / 0.011)
        var slapEnv = 1.0
        // Sympathetic Cajon bordonera snare wires sustain 55-95 ms on top-corner slaps
        val bordoneraStep = exp(-dt / (0.055 + 0.040 * p.slapSnap))
        var bordoneraEnv = if (isCajon && isSlap) 1.0 else 0.0

        val heelStep = exp(-dt / 0.022)
        var heelEnv = if (isHeelToe) 1.0 else 0.0
        val toeDelaySamples = ((0.016 + 0.014 * (1.0 - p.slapSnap)) * renderRate).roundToInt()
        val toeRampSamples = (0.0015 * renderRate).roundToInt().coerceAtLeast(16)
        val toeStep = exp(-dt / 0.009)
        var toeEnv = 0.0

        // Pitch-tracked Timbale hoop pings and Clave/Campana stick impact frequencies
        val timbalePingInc1 = (((if (isCascara) 2250.0 else 2080.0) + baseHz * 1.15).coerceIn(1900.0, 4400.0)) * dt
        val timbalePingInc2 = (((if (isCascara) 2250.0 else 2080.0) + baseHz * 1.15).coerceIn(1900.0, 4400.0) * 1.60).coerceIn(3000.0, 7200.0) * dt
        val hardImpactInc = (baseHz * (if (isClave) 2.2 else 5.8)).coerceIn(2400.0, 5600.0) * dt
        val timbaleHoopMix = if (measuredTimbale) 0.50 else 1.0
        val timbaleFmMix = if (measuredTimbale) 0.09 else 0.20
        val bellFmMix = when (reference) {
            LatReferenceVoice.CAMPANA -> 0.23
            LatReferenceVoice.AGOGO_LOW, LatReferenceVoice.AGOGO_HIGH -> 0.12
            else -> 0.48
        }
        val ridgeToothInc = (baseHz * 1.85).coerceIn(1400.0, 5200.0) * dt
        val ridgeToothInc2 = (ridgeToothInc * 2.756).coerceAtMost(0.45)
        var timbalePingPhase1 = 0.0
        var timbalePingPhase2 = 0.0
        var fmModPhase = 0.0
        var impactClickPhase = 0.0
        var ridgeToothPhase = 0.0
        var ridgeToothPhase2 = 0.0

        // Damped 3-tap zero-feedback studio percussion room early reflections
        val roomTap1 = (0.0073 * renderRate).roundToInt().coerceAtLeast(16)
        val roomTap2 = (0.0131 * renderRate).roundToInt().coerceAtLeast(roomTap1 + 8)
        val roomTap3 = (0.0214 * renderRate).roundToInt().coerceAtLeast(roomTap2 + 8)
        val roomScale = if (isShaker || isClave) 0.0 else 0.42 * p.cavityMix
        val roomBuf = if (roomScale > 0.0) DoubleArray(roomTap3 + 8) else null
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = 1.0 - exp(-TWO_PI * 4800.0 / renderRate)

        // Multi-bead Poisson capsule & discrete carved-ridge Guiro/Guira exciter (zero pow/exp in loop)
        val beadRate = (460.0 + p.beadDensity * 3900.0) * (if (measuredCabasa) 1.4 else 1.0) / renderRate
        var beadAccum = 0.0
        var nextBeadInterval = 1.0
        val chacha = if (p.caribbeanChacha && isShaker && !isScrape) ChachaCollisions(renderRate.toDouble()) else null
        val beadGrains = CollisionGrain(renderRate.toDouble(), 0.00055)
        var beadGrainSign = 1.0
        var ridgeAccum = 0.88
        var nextRidgeInterval = 1.0
        var ridgeImpulseEnv = 0.0
        val ridgeImpulseStep = exp(-dt / 0.00095)
        val ridgeBaseRate = (if (measuredGuiro) 47.0 + p.beadDensity * 38.0 else 20.0 + p.beadDensity * 30.0) / renderRate
        val shakerPeakSec = when {
            measuredCabasa -> 0.006
            isMuffled -> 0.008
            else -> maxOf(decaySec * 0.24, 0.012)
        }
        val invShakerPeak = 1.0 / shakerPeakSec
        val shakerExpStep = exp(-1.25 * dt * invShakerPeak)
        var shakerExpEnv = exp(1.25)

        var hpLow = 0.0
        val hpAlpha = 1.0 - exp(-TWO_PI * 2800.0 / renderRate)
        var grainLp = 0.0
        val grainLpAlpha = 1.0 - (if (measuredCabasa) 0.56 else 0.72).pow(96000.0 / renderRate)
        val attackTicks = renderRate / 3000

        val lastStrikeSeconds = when {
            isHeelToe -> (toeDelaySamples + toeRampSamples).toDouble() / renderRate
            isShaker && !isScrape -> shakerPeakSec
            else -> 0.0
        }
        val cavityTau = if (p.cavityMix > 0f) cavityQ / (PI * cavHz) else 0.0
        val tail = PercussionRenderTail(
            SAMPLE_RATE,
            maxOf(decaySec, jingleTau, cavityTau, if (isCajon && isSlap) 0.095 else 0.022),
            lastStrikeSeconds + 0.022,
            maximumSeconds = 16.0
        )
        val totalOut = tail.maxFrames
        val pcm = FloatRenderCapture.shadow(totalOut)
        var frames = totalOut

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = baseHz < 125.0
        )

        val gainScale = p.level * velScale * 0.90
        var modalCanReturn = false

        private fun wrapNorm(phase: Double): Double =
            if (phase < 1.0) phase else if (phase < 2.0) phase - 1.0 else phase - floor(phase)

        private fun bandGain(frequency: Double): Double =
            if (frequency <= fullBandCeiling) 1.0 else smoothSpectralTransition((bandCeiling - frequency) / bandWidth)

        fun execute(): ShortArray {
            renderLoop@ for (outIdx in 0 until totalOut) {
                RenderCancellation.checkpoint(outIdx)
                if ((outIdx and 255) == 0) checked()
                val tailFade = tail.fade(outIdx)
                for (os in 0 until oversample) {
                    val sampleIdx = outIdx * oversample + os
                    val t = sampleIdx * dt
                    val raw = stepSample(sampleIdx, os, t)
                    val shaped = toneSvf.process(raw)
                    val attackFade = if (sampleIdx < attackTicks) 0.5 * (1.0 - cos(PI * sampleIdx / attackTicks)) else 1.0
                    if (postChain.step(sampleIdx, shaped * 0.85, gainScale * attackFade * tailFade)) {
                        val s16 = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                        if (pcm.isNotEmpty()) pcm[outIdx] = s16
                        if (tail.shouldStop(outIdx, s16) && !modalCanReturn) {
                            frames = outIdx + 1
                            break@renderLoop
                        }
                    }
                    squeezeEnv *= squeezeStep
                    slapEnv *= slapStep
                    bordoneraEnv *= bordoneraStep
                    heelEnv *= heelStep
                    toeEnv *= toeStep
                    if (skinDroopEnv > 1e-5) skinDroopEnv *= skinDroopStep
                }
            }
            val result = if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(frames)
                ShortArray(0)
            } else tail.finish(pcm, frames)
            checked()
            return result
        }

        private fun updateControlRate(pitchMult: Double, whoop: Double) {
            if (isCuica) {
                val pitchedHz = baseHz * pitchMult
                val f1Target = if (measuredCuica) (pitchedHz * (1.55 + 0.55 * whoop)).coerceIn(350.0, 1740.0)
                    else (pitchedHz * (1.85 + 1.35 * whoop)).coerceIn(420.0, 1250.0)
                val f2Target = if (measuredCuica) (pitchedHz * (3.20 + 1.15 * whoop)).coerceIn(800.0, 3200.0)
                    else (pitchedHz * (4.60 + 2.80 * whoop)).coerceIn(1300.0, 3200.0)
                if (abs(f1Target - lastCuicaF1) > maxOf(2.0, lastCuicaF1 * 0.005)) {
                    requireNotNull(cuicaF1).setCutoff(f1Target)
                    lastCuicaF1 = f1Target
                }
                if (abs(f2Target - lastCuicaF2) > maxOf(3.0, lastCuicaF2 * 0.005)) {
                    requireNotNull(cuicaF2).setCutoff(f2Target)
                    lastCuicaF2 = f2Target
                }
            }
            if (useToneRad && toneRadEnv > 1e-4) {
                val targetTone = (baseToneHz * LatPitchRatio.at(toneRadBoostOct * 12.0 * toneRadEnv)).coerceIn(500.0, 18500.0)
                if (abs(targetTone - lastToneCutoff) > maxOf(2.0, lastToneCutoff * 0.004)) {
                    toneSvf.setCutoff(targetTone)
                    lastToneCutoff = targetTone
                }
                toneRadEnv *= toneRadStep
            }
        }

        private fun stepSample(sampleIdx: Int, os: Int, t: Double): Double {
            val strokeProgress = t * invDecaySec
            val whoop = if (usesWhoop && strokeProgress < 1.0) {
                SynthAudioCommon.fastSinUnitPhase(0.5 * strokeProgress).coerceAtLeast(0.0)
            } else 0.0
            val pressure = if (p.caribbeanHeel) CaribbeanHeel.pressure(sampleIdx.toDouble() / renderRate, decaySec) else 0.0
            val pitchSemi = if (p.caribbeanHeel) p.squeezeSemi * pressure else (if (isSqueezeBend) {
                squeezeDepth * (if (isCuica) 0.22 * squeezeEnv + 0.78 * whoop else whoop)
            } else {
                squeezeDepth * squeezeEnv
            }) + skinDroopSemi * skinDroopEnv
            val pitchMult = LatPitchRatio.at(pitchSemi)

            if (os == 0) updateControlRate(pitchMult, whoop)

            if (isHeelToe && sampleIdx in toeDelaySamples until (toeDelaySamples + toeRampSamples)) {
                val inc = 1.0 / toeRampSamples
                toeEnv = (toeEnv + inc).coerceAtMost(1.0)
                if (isPandeiro) {
                    for (j in jingleEnvs.indices) {
                        jingleEnvs[j] = (jingleEnvs[j] + 0.58 * inc / (1.0 + j * 0.32)).coerceAtMost(1.0)
                    }
                }
                for (m in 1 until minOf(4, modeCount)) {
                    modeEnv[m] = (modeEnv[m] + (0.52 / (1.0 + (m - 1) * 0.5)) * inc).coerceAtMost(1.0)
                }
            }

            var membraneSum = 0.0
            modalCanReturn = false
            for (m in 0 until activeModeCount) {
                if (modeEnv[m] < 1e-8 && sampleIdx > toeDelaySamples + toeRampSamples) continue
                val rawFreq = modeBaseHz[m] * pitchMult
                val nyqAtten = bandGain(rawFreq)
                if (nyqAtten < 1.0 && abs(pitchSemi) > 0.01 && modeEnv[m] > 1e-4) modalCanReturn = true
                val ph = wrapNorm(modePhase[m] + rawFreq * dt)
                modePhase[m] = ph
                if (nyqAtten > 0.0) {
                    membraneSum += SynthAudioCommon.fastSinUnitPhase(ph) * modeAmp[m] * modeEnv[m] * nyqAtten
                }
                modeEnv[m] *= modeDecayStep[m] * if (p.caribbeanHeel) CaribbeanHeel.damping(pressure, m, renderRate.toDouble()) else 1.0
            }

            // Paired beating doublet (Surdo bottom head, Campana folded steel wall, Clave paired rosewood bar)
            if (hasDoublet && doubletEnv > 1e-7) {
                val dFreq = baseHz * doubletRatio * pitchMult
                val doubletGain = bandGain(dFreq)
                doubletPhase = wrapNorm(doubletPhase + dFreq * dt)
                if (doubletGain < 1.0 && abs(pitchSemi) > 0.01 && doubletEnv > 1e-4) modalCanReturn = true
                membraneSum += SynthAudioCommon.fastSinUnitPhase(doubletPhase) * doubletWeight * doubletEnv * doubletGain
                doubletEnv *= doubletStep
            }

            // Nyquist-guarded nonlinear FM metallic clang (Campana mouth vs dry neck SLAP + Timbale brass shimmer)
            val fmBell = when {
                isCampana -> {
                    val modRatio = if (isSlap) 1.56 else 1.4815
                    val modFreq = baseHz * pitchMult * modRatio
                    fmModPhase = wrapNorm(fmModPhase + modFreq * dt)
                    val fmIdx = ((if (isSlap) 2.25 else 1.85) * slapEnv + 0.40 * modeEnv[1]) * (0.7 + 0.3 * dynamic)
                    val fmNyq = bandGain(baseHz * pitchMult + modFreq * (1.0 + fmIdx))
                    SynthAudioCommon.fastSinNorm(modePhase[0] + (fmIdx / TWO_PI) * SynthAudioCommon.fastSinNorm(fmModPhase)) * modeEnv[0] * bellFmMix * fmNyq
                }
                isTimbale && !isCascara -> {
                    val modFreq = baseHz * pitchMult * 2.11
                    fmModPhase = wrapNorm(fmModPhase + modFreq * dt)
                    val fmIdx = 0.55 * slapEnv + 0.14 * modeEnv[1]
                    val fmNyq = bandGain(baseHz * pitchMult + modFreq * (1.0 + fmIdx))
                    SynthAudioCommon.fastSinNorm(modePhase[0] + (fmIdx / TWO_PI) * SynthAudioCommon.fastSinNorm(fmModPhase)) * modeEnv[0] * timbaleFmMix * fmNyq
                }
                else -> 0.0
            }

            // Direct Helmholtz cavity + wooden stave wall excitation from palm/mallet pressure + membrane
            val airPulse = if (pressurePulseDur > 0.0 && t < pressurePulseDur) {
                latHertzianPulse(t, pressurePulseDur) * pressureGain
            } else 0.0
            val cavInput = membraneSum + airPulse
            val cavSig = (cavityFilter?.processBandPass(cavInput) ?: 0.0) * p.cavityMix * 1.45
            val staveSig = if (staveResFilter != null) {
                staveResFilter.processBandPass(cavInput) * (0.12 + 0.16 * p.cavityMix)
            } else 0.0

            val rattling = (isShaker || isScrape) &&
                modeEnv[0] > 1e-5 && (!isScrape || strokeProgress < 1.0)
            val noiseNeeded = rattling || slapEnv > 1e-4 || bordoneraEnv > 1e-4 || heelEnv > 1e-4 ||
                toeEnv > 1e-4 || (isCuica && modeEnv[0] > 1e-5 && cuicaReleaseEnv > 1e-4)
            if (sampleIdx % noiseStride == 0) {
                heldWhite = if (noiseNeeded) noiseRng.nextSignedDouble() else 0.0
            }
            val white = if (noiseNeeded) heldWhite else 0.0
            hpLow += hpAlpha * (white - hpLow)
            val hpNoise = white - hpLow

            // Brazilian Cuica: stick-slip friction oscillator -> dual sweeping vocal formants F1 + F2 + clean release
            val cuicaSignal = if (isCuica) {
                if (strokeProgress >= 0.92) cuicaReleaseEnv *= cuicaReleaseStep
                val stickFreq = (baseHz * pitchMult).coerceIn(60.0, 3200.0)
                val stickInc = stickFreq * dt
                cuicaStickPhase = wrapNorm(cuicaStickPhase + stickInc)
                val grip = cuicaGrip * (0.35 + 0.65 * whoop)
                val bowEnv = modeEnv[0] * (0.28 + 0.72 * whoop) * cuicaReleaseEnv
                val rawStick = if (bowEnv > 1e-5) latCuicaStickSlip(cuicaStickPhase, stickInc, grip) * bowEnv else 0.0
                val clothWhisper = hpNoise * bowEnv * cuicaClothGain
                val excited = rawStick + clothWhisper
                val f1 = requireNotNull(cuicaF1).processBandPass(excited)
                val f2 = requireNotNull(cuicaF2).processBandPass(excited)
                rawStick * cuicaDryMix + f1 * 0.68 + f2 * cuicaUpperMix
            } else 0.0

            val slapTransient = if (isShaker || isScrape) {
                stepShakerOrScrape(t, strokeProgress, whoop, white, hpNoise)
            } else {
                stepStrikeTransients(t, white, hpNoise)
            }
            val jingles = if (isPandeiro) stepPandeiroJingles(sampleIdx, hpNoise) else 0.0

            val bodyDry = when (p.body) {
                HandPercBody.SHAKER_GUIRO -> if (isScrape) {
                    slapTransient * 1.42 + membraneSum * 0.015 * ridgeImpulseEnv + cavSig * 0.24
                } else {
                    slapTransient * 1.28 + membraneSum * 0.09 + cavSig * 0.28
                }
                HandPercBody.CAMPANA_AGOGO -> membraneSum * 0.66 + fmBell + cavSig * 0.36 + slapTransient * 0.46
                HandPercBody.CUICA -> cuicaSignal * 0.88 + cavSig * 0.42 + slapTransient * 0.16
                HandPercBody.PANDEIRO_FRAME -> membraneSum * 0.66 + cavSig * 0.35 + jingles + slapTransient * 0.42
                HandPercBody.CLAVE_WOOD -> membraneSum * 0.72 + cavSig * 0.52 + slapTransient * 0.56
                else -> membraneSum * 0.74 + cavSig * 0.68 + staveSig + slapTransient * 0.66
            }

            // Damped 3-tap zero-feedback studio percussion room early reflections
            return if (roomBuf != null) {
                val roomLen = roomBuf.size
                var t1 = roomWrite - roomTap1
                if (t1 < 0) t1 += roomLen
                var t2 = roomWrite - roomTap2
                if (t2 < 0) t2 += roomLen
                var t3 = roomWrite - roomTap3
                if (t3 < 0) t3 += roomLen
                val erSum = roomBuf[t1] * 0.50 - roomBuf[t2] * 0.34 + roomBuf[t3] * 0.20
                roomLp += roomLpAlpha * (erSum - roomLp)
                roomBuf[roomWrite] = bodyDry
                if (++roomWrite == roomLen) roomWrite = 0
                bodyDry + roomLp * roomScale * 0.26
            } else bodyDry
        }

        private fun stepShakerOrScrape(
            t: Double,
            strokeProgress: Double,
            whoop: Double,
            white: Double,
            hpNoise: Double
        ): Double {
            val strokeArch = if (isScrape) {
                whoop
            } else {
                val x = t * invShakerPeak
                val arch = if (x > 0.0) (x * sqrt(sqrt(x)) * shakerExpEnv).coerceIn(0.0, 1.0) else 0.0
                shakerExpEnv *= shakerExpStep
                arch
            }
            val sourceActive = modeEnv[0] > 1e-5 && (!isScrape || strokeProgress < 1.0)
            if (sourceActive) {
                if (isScrape) {
                    // Discrete carved-ridge Guiro/Guira wooden knocks (20-50 ridges/sec with organic spacing)
                    ridgeAccum += ridgeBaseRate * (0.72 + 0.56 * strokeArch)
                    if (ridgeAccum >= nextRidgeInterval) {
                        ridgeAccum -= nextRidgeInterval
                        nextRidgeInterval = beadRng.nextDouble(0.78, 1.22)
                        ridgeImpulseEnv = 0.72 + 0.28 * beadRng.nextUnitDouble()
                        beadGrainSign = if (beadRng.nextUnitDouble() < 0.5) 1.0 else -1.0
                    }
                } else if (chacha != null) {
                    chacha.step(beadRate * renderRate * (0.15 + 0.85 * strokeArch), beadRng)
                } else {
                    beadAccum += beadRate
                    if (beadAccum >= nextBeadInterval) {
                        beadAccum -= nextBeadInterval
                        nextBeadInterval = beadRng.nextDouble(0.55, 1.45)
                        val amplitude = 0.55 + beadRng.nextUnitDouble() * 0.65
                        beadGrains.add(if (beadRng.nextUnitDouble() < 0.5) amplitude else -amplitude)
                    }
                }
            }
            val toothClick = if (isScrape && ridgeImpulseEnv > 1e-4) {
                ridgeToothPhase = wrapNorm(ridgeToothPhase + ridgeToothInc)
                ridgeToothPhase2 = wrapNorm(ridgeToothPhase2 + ridgeToothInc2)
                val t1 = SynthAudioCommon.fastSinNorm(ridgeToothPhase)
                val t2 = SynthAudioCommon.fastSinNorm(ridgeToothPhase2)
                (t1 * 0.42 + t2 * (0.14 + 0.14 * p.slapSnap) + hpNoise * 0.75) * ridgeImpulseEnv * 0.55 * strokeArch
            } else 0.0
            val rawGrain = if (sourceActive) {
                if (isScrape) {
                    (ridgeImpulseEnv * (beadGrainSign * 0.35 + white * 0.85) + hpNoise * ridgeImpulseEnv * 0.45) * strokeArch * modeEnv[0]
                } else {
                    val swell = if (isMuffled) (0.55 + 0.45 * strokeArch) else (0.18 + 0.82 * strokeArch)
                    ((chacha?.value ?: beadGrains.value) * (0.62 + 0.38 * white) + hpNoise * if (chacha != null) 0.12 else 0.34) * swell * modeEnv[0]
                }
            } else 0.0
            grainLp += grainLpAlpha * (rawGrain - grainLp)
            beadGrains.advance()
            ridgeImpulseEnv *= ridgeImpulseStep
            val bodyBand = requireNotNull(shakerBandSvf).processBandPass(grainLp + toothClick)
            val gourdBand = if (guiroGourdBpf != null) guiroGourdBpf.processBandPass(grainLp + toothClick) * guiroGourdMix else 0.0
            val airBand = requireNotNull(shakerAirHpf).processHighPass(grainLp)
            return (bodyBand * 0.85 + gourdBand + airBand * shakerAirMix) * (0.95 + p.slapSnap * 0.72)
        }

        private fun stepStrikeTransients(t: Double, white: Double, hpNoise: Double): Double {
            val heelBurst = if (heelEnv > 1e-4) hpNoise * heelEnv * 0.16 else 0.0
            val toeBurst = if (toeEnv > 1e-4) requireNotNull(shakerBandSvf).processBandPass(hpNoise * toeEnv) * (0.68 + p.slapSnap * 0.48) else 0.0
            val slapScale = if (isMuffled && !isCascara) 0.32 else 1.0
            val palmThud = if (isOpenHandDrum && t < 0.005) {
                latHertzianPulse(t, 0.005) * SynthAudioCommon.fastSinRad(TWO_PI * palmThudHz * t) * 0.22 * dynamic
            } else 0.0

            // Pitch-tracked 2-mode steel-hoop timbale rimshot / cascara stick-on-brass click + brass shell ping
            val timbaleMetallic = if (isTimbale && (isSlap || isCascara || isHeelToe || p.articulation == HandPercArticulation.OPEN) && slapEnv > 1e-4) {
                timbalePingPhase1 = wrapNorm(timbalePingPhase1 + timbalePingInc1)
                timbalePingPhase2 = wrapNorm(timbalePingPhase2 + timbalePingInc2)
                val hoop = (SynthAudioCommon.fastSinNorm(timbalePingPhase1) * 0.65 +
                    SynthAudioCommon.fastSinNorm(timbalePingPhase2) * 0.42) * slapEnv *
                    (if (isCascara) 0.36 else if (isSlap) 0.42 else if (isHeelToe) 0.28 else 0.16)
                val brassShell = timbaleShellBpf?.processBandPass(hoop + hpNoise * slapEnv * 0.25) ?: 0.0
                (hoop + brassShell * 0.26) * timbaleHoopMix
            } else 0.0

            // Dry rosewood Clave / folded-steel Campana Hertzian stick impact
            val hardImpact = if ((isClave || isCampana) && t < 0.0016) {
                impactClickPhase = wrapNorm(impactClickPhase + hardImpactInc)
                SynthAudioCommon.fastSinNorm(impactClickPhase) * latHertzianPulse(t, 0.0016) * (0.38 + 0.25 * p.slapSnap) * dynamic
            } else 0.0

            // Sympathetic Cajon bordonera snare wires buzzing over 55-95 ms, AM-coupled to faceplate
            val cajonWires = if (isCajon && isSlap && bordoneraEnv > 1e-4) {
                val wireRaw = white * bordoneraEnv * (1.0 + 0.22 * SynthAudioCommon.fastSinNorm(modePhase[0]))
                val wireHi = requireNotNull(cajonSnareHpf).processHighPass(wireRaw)
                val wireMid = requireNotNull(cajonSnareBpf).processBandPass(wireRaw)
                (wireHi * 0.48 + wireMid * 0.42) * (0.55 + 0.45 * p.slapSnap)
            } else 0.0

            // Cupped-palm Conga/Bongo/Cajon/Pandeiro resonant slap crack
            val rawSlap = if (slapEnv > 1e-4) hpNoise * p.slapSnap * slapEnv * slapScale else 0.0
            val slapCrack = if (slapCrackBpf != null) {
                slapCrackBpf.processBandPass(rawSlap) * 0.92 + rawSlap * 0.38
            } else {
                rawSlap * 0.68
            }
            return slapCrack + palmThud + heelBurst + toeBurst + timbaleMetallic + hardImpact + cajonWires
        }

        private fun stepPandeiroJingles(sampleIdx: Int, hpNoise: Double): Double {
            if (chinkSamples != null && nextChinkIdx < chinkSamples.size && sampleIdx == chinkSamples[nextChinkIdx]) {
                val chinkStrength = (0.38 - nextChinkIdx * 0.09) * (0.5 + 0.5 * p.beadDensity) * (if (isMuffled) 0.65 else 1.0)
                for (j in 1 until jingleEnvs.size) {
                    jingleEnvs[j] = (jingleEnvs[j] + chinkStrength / (1.0 + j * 0.25)).coerceAtMost(1.0)
                }
                nextChinkIdx++
            }
            var ring = 0.0
            for (j in jinglePhases.indices) {
                if (jingleEnvs[j] < 1e-8 && sampleIdx > toeDelaySamples + toeRampSamples) continue
                val jingleHz = if (j == 0) 1850.0 else platinelaBaseHz * PLATINELA_RATIOS[j]
                val ph = jinglePhases[j] + jingleHz * dt
                jinglePhases[j] = if (ph >= 1.0) ph - 1.0 else ph
                ring += SynthAudioCommon.fastSinNorm(jinglePhases[j]) * jingleEnvs[j] / (1.0 + j * 0.42)
                jingleEnvs[j] *= jingleSteps[j]
            }
            val brassAir = pandeiroAirHpf?.processHighPass(hpNoise * jingleEnvs[0]) ?: 0.0
            return (ring * 0.14 + hpNoise * slapEnv * 0.11 + brassAir * 0.12 * dynamic) * (0.45 + p.beadDensity)
        }
    }
}
