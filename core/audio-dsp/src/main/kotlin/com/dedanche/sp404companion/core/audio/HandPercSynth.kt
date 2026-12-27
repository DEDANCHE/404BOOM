package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random


enum class HandPercGenre(val shortLabel: String) {
    ANY("ANY"),
    AFRO_PERUVIAN("AFRO-PERU"),
    BAILE_FUNK_RIO("BAILE FUNK"),
    BOMBA_PLENA_PR("BOMBA/PLENA"),
    BOSSA_NOVA("BOSSA"),
    CUMBIA_COLOMBIA("CUMBIA"),
    FLAMENCO_CAJON("FLAMENCO"),
    LATIN_JAZZ_70S("LATIN JAZZ"),
    MARACATU_NORDESTE("MARACATU"),
    MERENGUE_BACHATA("MERENGUE"),
    REGGAETON_PERREO("REGGAETON"),
    SALSA_CUBANA("SALSA"),
    SAMBA_BATUCADA("BATUCADA"),
    SON_JAROCHO_MEX("SON JAROCHO"),
    TIMBA_TIMBALES("TIMBA"),
    BELE("BÈLÈ"),
    GWO_KA("GWO KA"),
    SHATTA("SHATTA");
    val label: String get() = shortLabel
}

enum class HandPercBody(val shortLabel: String) {
    CONGA("CONGA"),
    BONGO("BONGO"),
    TIMBALE("TIMBALE"),
    SURDO_TAMBORA("SURDO"),
    CUICA("CUICA"),
    CAJON("CAJON"),
    CLAVE_WOOD("CLAVE"),
    CAMPANA_AGOGO("CAMPANA"),
    SHAKER_GUIRO("SHAKER"),
    PANDEIRO_FRAME("PANDEIRO")
}

enum class HandPercArticulation(val shortLabel: String) {
    OPEN("OPEN"),
    SLAP("SLAP"),
    MUFFLED("MUFFLED"),
    HEEL_TOE("HEEL-TOE"),
    SQUEEZE_BEND("SQUEEZE"),
    SCRAPE("SCRAPE")
}

data class HandPercPatch(
    val body: HandPercBody = HandPercBody.CONGA,
    val articulation: HandPercArticulation = HandPercArticulation.OPEN,
    val carrierHz: Float = 185f,
    val decayMs: Float = 260f,
    val cavityHz: Float = 115f,
    val cavityMix: Float = 0.42f,
    val squeezeSemi: Float = 3.5f,
    val slapSnap: Float = 0.45f,
    val beadDensity: Float = 0.55f,
    val toneHz: Float = 6800f,
    val resonanceQ: Float = 1.4f,
    val drive: Float = 0.22f,
    val driveCharacter: DriveCharacter = DriveCharacter.TAPE_WARMTH,
    val vintageMode: VintageMode = VintageMode.CLEAN_16BIT,
    val filter: AntiAliasFilter = AntiAliasFilter.LINEAR_PHASE_FIR,
    val level: Float = 0.88f,
    val seed: Int = 4041,
    val caribbeanHeel: Boolean = false,
    val caribbeanChacha: Boolean = false,
    val latReferenceVoice: LatReferenceVoice? = null
) {
    fun validated(): HandPercPatch = copy(
        carrierHz = carrierHz.bounded(185f, 45f, 3200f),
        decayMs = decayMs.bounded(260f, 35f, 1400f),
        cavityHz = cavityHz.bounded(115f, 45f, 950f),
        cavityMix = cavityMix.bounded(0.42f, 0f, 1f),
        squeezeSemi = squeezeSemi.bounded(3.5f, -14f, 18f),
        slapSnap = slapSnap.bounded(0.45f, 0f, 1f),
        beadDensity = beadDensity.bounded(0.55f, 0.05f, 1f),
        toneHz = toneHz.bounded(6800f, 650f, 18500f),
        resonanceQ = resonanceQ.bounded(1.4f, 0.6f, 5.5f),
        drive = drive.bounded(0.22f, 0f, 1f),
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 4041 else seed,
        latReferenceVoice = latReferenceVoice?.takeIf { it.body == body }
    )
}

private data class HandPercGenreProfile(
    val decay: Float = 1f,
    val cavity: Float = 0f,
    val squeeze: Float = 1f,
    val snap: Float = 0f,
    val beads: Float = 0f,
    val tone: Float = 1f,
    val resonance: Float = 1f,
    val drive: Float = 0f,
    val character: DriveCharacter? = null
)

private fun HandPercGenre.profile(): HandPercGenreProfile = when (this) {
    HandPercGenre.ANY -> HandPercGenreProfile()
    HandPercGenre.AFRO_PERUVIAN -> HandPercGenreProfile(.96f, .10f, .90f, .02f, -.02f, .88f, 1.02f, .00f)
    HandPercGenre.BAILE_FUNK_RIO -> HandPercGenreProfile(.72f, -.04f, 1.15f, .12f, .04f, 1.18f, 1.12f, .12f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.BOMBA_PLENA_PR -> HandPercGenreProfile(1.10f, .08f, 1.12f, .08f, .02f, 1.06f, 1.14f, .04f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.BOSSA_NOVA -> HandPercGenreProfile(.88f, -.04f, .82f, -.08f, -.05f, .80f, .86f, -.02f, DriveCharacter.TAPE_WARMTH)
    HandPercGenre.CUMBIA_COLOMBIA -> HandPercGenreProfile(1.08f, .00f, 1.00f, .02f, .10f, 1.04f, 1.02f, .01f)
    HandPercGenre.FLAMENCO_CAJON -> HandPercGenreProfile(.78f, .06f, .86f, .16f, -.08f, 1.12f, 1.18f, .04f)
    HandPercGenre.LATIN_JAZZ_70S -> HandPercGenreProfile(1.12f, .02f, .88f, -.06f, -.03f, .76f, .88f, -.01f, DriveCharacter.TAPE_WARMTH)
    HandPercGenre.MARACATU_NORDESTE -> HandPercGenreProfile(1.22f, .08f, 1.08f, .05f, .06f, .86f, 1.08f, .02f)
    HandPercGenre.MERENGUE_BACHATA -> HandPercGenreProfile(.82f, -.02f, .92f, .12f, .12f, 1.18f, 1.16f, .04f)
    HandPercGenre.REGGAETON_PERREO -> HandPercGenreProfile(.76f, -.02f, 1.18f, .10f, -.02f, 1.12f, 1.10f, .08f, DriveCharacter.TUBE_ASYMMETRIC)
    HandPercGenre.SALSA_CUBANA -> HandPercGenreProfile(.98f, .03f, 1.05f, .06f, .02f, 1.06f, 1.14f, .02f)
    HandPercGenre.SAMBA_BATUCADA -> HandPercGenreProfile(1.16f, .04f, 1.16f, .10f, .06f, 1.04f, 1.08f, .04f)
    HandPercGenre.SON_JAROCHO_MEX -> HandPercGenreProfile(.90f, .12f, .94f, .04f, .12f, .98f, 1.04f, .00f)
    HandPercGenre.TIMBA_TIMBALES -> HandPercGenreProfile(.84f, -.04f, 1.08f, .14f, -.05f, 1.16f, 1.22f, .08f, DriveCharacter.WAVEFOLD)
    HandPercGenre.BELE -> HandPercGenreProfile(.86f, .05f, 1.06f, .04f, .08f, 1.04f, 1.12f, .02f)
    HandPercGenre.GWO_KA -> HandPercGenreProfile(.94f, .08f, 1.12f, .06f, .10f, 1.10f, 1.16f, .03f)
    HandPercGenre.SHATTA -> HandPercGenreProfile(.72f, -.06f, 1.24f, .12f, .02f, 1.16f, 1.10f, .10f, DriveCharacter.TUBE_ASYMMETRIC)
}

private fun HandPercPatch.withGenreProfile(genre: HandPercGenre): HandPercPatch {
    val p = genre.profile()
    return copy(
        decayMs = decayMs * p.decay,
        cavityMix = cavityMix + p.cavity,
        squeezeSemi = squeezeSemi * p.squeeze,
        slapSnap = slapSnap + p.snap,
        beadDensity = beadDensity + p.beads,
        toneHz = toneHz * p.tone,
        resonanceQ = resonanceQ * p.resonance,
        drive = drive + p.drive,
        driveCharacter = p.character ?: driveCharacter
    ).validated()
}

/**
 * [LAT] Latin American Percussion Ensemble Engine.
 * Combines synthesis models inspired by Latin American percussion:
 * - Coupled circular membrane modes & Helmholtz wood cavities (Conga, Bongo, Surdo/Tambora, Cajon)
 * - Friction-stick nonlinear formant synthesis (Brazilian Cuica)
 * - 2-Op FM & inharmonic metallic bell synthesis (Campana, Bongo Bell, Agogo, Gongue)
 * - High-Q rosewood bar resonators (Claves, Cajita, Jamblock)
 * - Stochastic multi-bead & comb-teeth exciters (Guiro, Guira, Ganza, Cabasa, Maracas)
 */
object HandPercSynth {
    private val SAMPLE_RATE get() = OfflineRenderRate.current

    private val MEMBRANE_RATIOS = doubleArrayOf(1.0, 1.594, 2.136, 2.296, 2.653, 3.156)
    private val DJEMBE_HEAD_RATIOS = doubleArrayOf(1.0, 1.52, 1.73, 2.37, 2.97, 3.62)
    private val DJEMBE_BASS_RATIOS = doubleArrayOf(1.0, 4.5, 5.7, 7.4, 9.8, 12.0)
    private val TIMBALE_RATIOS = doubleArrayOf(1.0, 1.48, 2.04, 2.71, 3.44, 4.22)
    private val WOOD_BAR_RATIOS = doubleArrayOf(1.0, 2.756, 5.404, 8.93, 12.1, 16.2)
    private val BELL_RATIOS = doubleArrayOf(1.0, 1.4815, 2.09, 2.86, 3.64, 4.42)
    private val CAJON_RATIOS = doubleArrayOf(1.0, 1.42, 2.08, 2.62, 3.18, 4.05)

    fun render(patch: HandPercPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray =
        LatVoiceRenderer.render(patch, velocity, checkCancelled)

    fun renderAfrican(patch: HandPercPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig): ShortArray =
        renderConfigured(patch, velocity, checkCancelled, config)

    private fun renderConfigured(patch: HandPercPatch, velocity: Int, checkCancelled: () -> Unit, config: AfricanRenderConfig?): ShortArray =
        HandPercSession(patch, velocity, checkCancelled, config).execute()

    private class HandPercSession(
        patch: HandPercPatch,
        velocity: Int,
        private val checkCancelled: () -> Unit,
        private val config: AfricanRenderConfig?
    ) {
        val p = patch.validated().let { if (config != null) it.copy(carrierHz = config.fundamentalHz, toneHz = config.cutoffHz, resonanceQ = config.resonanceQ, decayMs = config.decayMs ?: it.decayMs) else it }
        val africanPitch = config?.let { AfricanPitchEnvelope(it, SAMPLE_RATE * 2) }
        val rng = FastAudioRng(p.seed.toLong() xor 0x6A09E667F3BCC909uL.toLong())
        val zeroVelocity = velocity <= 0
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(0.75)
        val djembe = config?.djembeStroke
        val djembeSlap = djembe == DjembeStroke.SLAP || djembe == DjembeStroke.FLAM
        val calibratedDjembe = djembe != null && config?.referenceCalibrated == true

        val oversample = 2
        val outputRate = SAMPLE_RATE
        val renderRate = outputRate * oversample
        val strikeNoise = ExcitationNoise.forRender(p.seed.toLong() xor 0x48414E44L, renderRate)
        val artDecayMult = when (p.articulation) {
            HandPercArticulation.MUFFLED -> 0.42
            HandPercArticulation.SLAP -> 0.62
            HandPercArticulation.HEEL_TOE -> 0.55
            HandPercArticulation.SCRAPE -> 0.85
            else -> 1.0
        }
        val decaySec = (p.decayMs / 1000.0) * artDecayMult
        val totalSec = (decaySec * 6.8 + 0.05).coerceIn(0.10, 2.8)
        val totalOut = (totalSec * SAMPLE_RATE).roundToInt().coerceAtLeast(256)
        val pcm = FloatRenderCapture.shadow(totalOut)

        val baseHz = p.carrierHz.toDouble()
        val cavHz = p.cavityHz.toDouble()
        val ratios = when (p.body) {
            HandPercBody.TIMBALE -> TIMBALE_RATIOS
            HandPercBody.CLAVE_WOOD -> WOOD_BAR_RATIOS
            HandPercBody.CAMPANA_AGOGO -> BELL_RATIOS
            HandPercBody.CAJON -> CAJON_RATIOS
            HandPercBody.PANDEIRO_FRAME -> doubleArrayOf(1.0, 1.91, 2.84, 3.97, 5.31, 6.72)
            else -> when {
                calibratedDjembe && djembe == DjembeStroke.BASS -> DJEMBE_BASS_RATIOS
                calibratedDjembe -> DJEMBE_HEAD_RATIOS
                else -> MEMBRANE_RATIOS
            }
        }
        val modeCount = ratios.size
        val contact = 0.17 + 0.32 * (1.0 - p.slapSnap)
        val modePhase = DoubleArray(modeCount) { if (it == 0) 0.0 else rng.nextUnitDouble() }
        val modeAmp = DoubleArray(modeCount)
        val modeDecayStep = DoubleArray(modeCount)
        // Stroke location changes modal excitation and damping, rather than just transposing a conga.
        val djembeWeights = when (djembe) {
            DjembeStroke.BASS -> if (calibratedDjembe) {
                doubleArrayOf(1.1, .06, .035, .018, .012, .008)
            } else doubleArrayOf(1.1, .16, .08, .05, .03, .02)
            DjembeStroke.TONE -> doubleArrayOf(.85, .70, .45, .23, .14, .08)
            DjembeStroke.SLAP, DjembeStroke.FLAM -> if (calibratedDjembe) {
                doubleArrayOf(.16, .48, .68, 1.0, .86, .30)
            } else doubleArrayOf(.16, .80, 1.0, .72, .48, .32)
            DjembeStroke.MUTE -> doubleArrayOf(.8, .32, .14, .06, .03, .015)
            null -> null
        }
        val djembeDamping = when (djembe) {
            DjembeStroke.BASS -> doubleArrayOf(1.0, 2.3, 3.3, 4.3, 5.5, 6.5)
            DjembeStroke.TONE -> doubleArrayOf(1.0, 1.1, 1.45, 2.0, 2.7, 3.4)
            DjembeStroke.SLAP, DjembeStroke.FLAM -> doubleArrayOf(2.8, 2.1, 1.8, 2.3, 2.8, 3.5)
            DjembeStroke.MUTE -> doubleArrayOf(1.8, 2.6, 3.5, 4.5, 5.5, 6.5)
            null -> null
        }
        init {
            for (m in 0 until modeCount) {
                val slapBoost = if (p.articulation == HandPercArticulation.SLAP && m >= 1) 1.65 else 1.0
                val muffleAtten = if (p.articulation == HandPercArticulation.MUFFLED && m >= 1) 0.35 else 1.0
                val baseW = when (p.body) {
                    HandPercBody.SHAKER_GUIRO -> if (m == 0) 0.12 else 0.25 / (m + 1)
                    HandPercBody.SURDO_TAMBORA -> if (m == 0) 1.0 else 0.36 / (m + 0.8)
                    HandPercBody.CLAVE_WOOD -> if (m == 0) 1.0 else 0.28 / (m * m + 1.0)
                    HandPercBody.CAMPANA_AGOGO -> if (m <= 1) 0.92 else 0.42 / (m + 0.5)
                    else -> (1.0 / (1.0 + m * 0.72)) * slapBoost * muffleAtten
                }
                val strikeWeight = if (m == 0) 1.0 else 0.6 + 0.4 * abs(sin(PI * contact * (m + 1)))
                val velocityTilt = if (djembe != null) (0.5 + 0.5 * velScale).pow(m * 0.3) else 1.0
                modeAmp[m] = (djembeWeights?.get(m) ?: baseW) * strikeWeight * velocityTilt
                val modeDampSlope = when (p.body) {
                    HandPercBody.CLAVE_WOOD -> 1.15
                    HandPercBody.CAMPANA_AGOGO -> 0.48
                    HandPercBody.SURDO_TAMBORA -> 0.88
                    else -> 0.65
                }
                val modeTau = (decaySec / (djembeDamping?.get(m) ?: (1.0 + m * modeDampSlope))).coerceAtLeast(0.004)
                modeDecayStep[m] = exp(-1.0 / (modeTau * renderRate))
            }
        }
        val modeEnv = DoubleArray(modeCount) { 1.0 }

        val cavityQ = when (p.body) {
            HandPercBody.CAJON -> 3.6
            HandPercBody.CLAVE_WOOD -> 6.5
            HandPercBody.CUICA -> 4.2
            else -> 2.4
        }
        val cavityFilter = ResonantSvf(cavHz.coerceIn(45.0, 1200.0), if (djembe != null) 3.2 else cavityQ, renderRate)
        val djembeShell = if (djembe != null) ResonantSvf((baseHz * 3.8).coerceIn(600.0, 5000.0), 2.8, renderRate) else null
        val toneSvf = ResonantSvf(p.toneHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val needShakerSvf = p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE || p.articulation == HandPercArticulation.HEEL_TOE
        val isAfricanShekere = config != null && p.body == HandPercBody.SHAKER_GUIRO
        val calibratedShekere = isAfricanShekere && config?.referenceCalibrated == true
        val shakerBandSvf = if (needShakerSvf) {
            val shakerHz = when {
                calibratedShekere -> (4600.0 - 10.5 * cavHz).coerceIn(2350.0, 3800.0)
                isAfricanShekere -> (4800.0 + baseHz * 2.2).coerceIn(5000.0, 9200.0)
                else -> (baseHz * 2.2).coerceIn(1400.0, 11500.0)
            }
            val shakerQ = if (isAfricanShekere) 1.35 else 1.85
            ResonantSvf(shakerHz, shakerQ, renderRate)
        } else null
        val shekereBeadHpf = if (isAfricanShekere) {
            ResonantSvf(if (calibratedShekere) 4000.0 else 5600.0, 0.82, renderRate)
        } else null
        val cajonSnareHpf = if (p.body == HandPercBody.CAJON) ResonantSvf(2800.0, 1.3, renderRate) else null
        val frictionFormant = if (p.body == HandPercBody.CUICA) ResonantSvf((baseHz * 3.8).coerceIn(600.0, 2600.0), 2.2, renderRate) else null
        val jingleRatios = doubleArrayOf(1.0, 1.37, 1.83, 2.41)
        val jinglePhases = DoubleArray(4)
        val jingleEnvs = DoubleArray(4) { 1.0 }
        val jingleSteps = DoubleArray(4) { exp(-1.0 / (renderRate * (0.045 + 0.04 * p.beadDensity) / (1.0 + it * 0.35))) }

        val squeezeTau = when (p.body) {
            HandPercBody.CUICA -> decaySec * 0.58
            HandPercBody.SURDO_TAMBORA -> 0.036
            else -> 0.028
        }.coerceAtLeast(0.008)
        val squeezeStep = exp(-1.0 / (squeezeTau * renderRate))
        var squeezeEnv = 1.0
        val slapStep = exp(-1.0 / ((if (djembeSlap) 0.0055 else if (djembe != null) 0.0075 else 0.011) * renderRate))
        var slapEnv = 1.0
        val heelStep = exp(-1.0 / (0.022 * renderRate))
        var heelEnv = if (p.articulation == HandPercArticulation.HEEL_TOE) 1.0 else 0.0
        val toeDelaySamples = ((0.015 + 0.014 * (1.0 - p.slapSnap)) * renderRate).roundToInt()
        val toeRampSamples = (0.0015 * renderRate).roundToInt().coerceAtLeast(16)
        val toeStep = exp(-1.0 / (0.009 * renderRate))
        var toeEnv = 0.0
        var timbalePingPhase = 0.0
        var fmModPhase = 0.0
        val flamDelay = ((0.017 + 0.015 * p.beadDensity) * renderRate).roundToInt()
        val flamRamp = (0.0008 * renderRate).roundToInt().coerceAtLeast(16)
        val pressureSamples = ((if (djembe == DjembeStroke.BASS) 0.006 else 0.0028) * renderRate).roundToInt()
        val pressurePulse = if (djembe != null) DoubleArray(pressureSamples) {
            0.5 * (1.0 - cos(2.0 * PI * it / pressureSamples))
        } else null
        val pressureStrength = when (djembe) {
            DjembeStroke.BASS -> 1.5
            DjembeStroke.TONE -> .3
            DjembeStroke.MUTE -> .2
            else -> .12
        }

        val roomTapA = (0.011 * renderRate).roundToInt()
        val roomTapB = (0.019 * renderRate).roundToInt()
        val roomBuf = DoubleArray(roomTapB + 4)
        var roomWrite = 0
        var roomLp = 0.0
        val roomLpAlpha = 1.0 - exp(-2.0 * PI * 4600.0 / renderRate)

        val shekereAttackSec = (0.012 + 0.022 * p.beadDensity).coerceIn(0.012, 0.036)
        val shekereAttackStep = exp(-1.0 / (renderRate * shekereAttackSec))
        var shekereAttackEnv = 1.0
        val gourdThumpSamples = (0.0085 * renderRate).roundToInt().coerceAtLeast(16)
        val shekereBodyGain = if (calibratedShekere) 0.17 else 0.07
        val shekereCavityGain = if (calibratedShekere) 0.62 else 0.44
        val shekereBeadAirGain = if (calibratedShekere) 0.32 else 0.58
        val djembeSlapGain = when {
            djembeSlap -> if (calibratedDjembe) 0.66 else 0.85
            calibratedDjembe -> 0.31
            else -> 0.45
        }

        val beadRate = (if (isAfricanShekere) (1600.0 + p.beadDensity * 6400.0) else (420.0 + p.beadDensity * 3800.0)) / renderRate
        var beadAccum = 0.0
        var beadGrainEnv = 0.0
        var beadGrainSign = 1.0
        val beadGrainStep = exp(-1.0 / (0.0006 * renderRate))
        var scrapePhase = 0.0
        val scrapeInc = (22.0 + p.beadDensity * 65.0) / renderRate
        var hpLow = 0.0
        val hpAlpha = 1.0 - exp(-2.0 * PI * 3000.0 / renderRate)
        var grainLp = 0.0
        val grainLpAlpha = 1.0 - 0.75.pow(96000.0 / renderRate)
        val fadeSamples = minOf((0.022 * renderRate).roundToInt(), totalOut * oversample / 4).coerceAtLeast(16)
        val totalRender = totalOut * oversample

        val postChain = PostChainProcessor(
            drive = p.drive.toDouble(),
            driveCharacter = p.driveCharacter,
            vintageMode = p.vintageMode,
            filterType = p.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = baseHz < 125.0
        )

        val gainScale = p.level * velScale * 0.92
        val pruneDjembeModes = djembe != null && config?.pruneSilentModes == true
        val invDecaySamples = 1.0 / (decaySec * renderRate).coerceAtLeast(1.0)
        val roomScale = if (p.body == HandPercBody.SHAKER_GUIRO || p.body == HandPercBody.CLAVE_WOOD) 0.0 else (0.15 + p.cavityMix * 0.30)

        fun execute(): ShortArray {
            if (zeroVelocity || p.level <= 0f) {
                checkCancelled()
                return FloatRenderCapture.silence(SAMPLE_RATE / 10)
            }
            for (outIdx in 0 until totalOut) {
                RenderCancellation.checkpoint(outIdx)
                if ((outIdx and 255) == 0) checkCancelled()
                for (os in 0 until oversample) {
                    val sampleIdx = outIdx * oversample + os
                    val raw = stepSample(sampleIdx)
                    val shaped = toneSvf.process(raw)
                    val attackFadeLen = (0.000333 * renderRate).roundToInt().coerceAtLeast(16)
                    val attackFade = if (sampleIdx < attackFadeLen) 0.5 * (1.0 - cos(PI * sampleIdx / attackFadeLen.toDouble())) else 1.0
                    val tailRem = totalRender - 1 - sampleIdx
                    val endFade = if (tailRem < fadeSamples) 0.5 * (1.0 - cos(PI * tailRem / fadeSamples)) else 1.0
                    if (postChain.step(sampleIdx, shaped * 0.85, gainScale * attackFade * endFade)) {
                        if (pcm.isNotEmpty()) pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    }
                    squeezeEnv *= squeezeStep
                    slapEnv *= slapStep
                    heelEnv *= heelStep
                    toeEnv *= toeStep
                }
            }
            if (FloatRenderCapture.nativeOnly()) {
                FloatRenderCapture.finishNative(totalOut)
                return ShortArray(0)
            }
            pcm[0] = 0
            pcm[pcm.lastIndex] = 0
            return SynthAudioCommon.trimRenderedTail(pcm)
        }

        private fun stepSample(sampleIdx: Int): Double {
            val heelPressure = if (p.caribbeanHeel) CaribbeanHeel.pressure(sampleIdx.toDouble() / renderRate, decaySec) else 0.0
            val pitchSemi = if (p.caribbeanHeel) p.squeezeSemi * heelPressure else if (p.body == HandPercBody.CUICA) {
                val tNorm = sampleIdx * invDecaySamples
                val whoop = sin((tNorm * PI).coerceIn(0.0, PI))
                p.squeezeSemi * (0.25 * squeezeEnv + 0.75 * whoop)
            } else p.squeezeSemi * squeezeEnv
            val pitchMult = africanPitch?.nextRatio() ?: FastDspMath.fastPow2Semi(pitchSemi)

            if (djembe == DjembeStroke.FLAM && sampleIdx in flamDelay until (flamDelay + flamRamp)) {
                for (m in modeEnv.indices) modeEnv[m] = (modeEnv[m] + .65 / ((1.0 + m * .2) * flamRamp)).coerceAtMost(1.0)
                slapEnv = (slapEnv + .65 / flamRamp).coerceAtMost(1.0)
            }
            if (p.articulation == HandPercArticulation.HEEL_TOE && sampleIdx in toeDelaySamples until (toeDelaySamples + toeRampSamples)) {
                val inc = 1.0 / toeRampSamples
                toeEnv = (toeEnv + inc).coerceAtMost(1.0)
                for (m in 0 until minOf(3, modeCount)) modeEnv[m] = (modeEnv[m] + (0.45 / (1.0 + m)) * inc).coerceAtMost(1.0)
            }

            var membraneSum = 0.0
            for (m in 0 until modeCount) {
                if (pruneDjembeModes && sampleIdx > flamDelay + flamRamp && modeEnv[m] < 1e-8) continue
                val rawFreq = baseHz * ratios[m] * pitchMult
                val nyqAtten = percussionBandGain(rawFreq, outputRate)
                val f = rawFreq.coerceAtLeast(22.0)
                var ph = modePhase[m] + f / renderRate
                if (ph >= 1.0) ph -= if (ph < 2.0) 1.0 else floor(ph)
                modePhase[m] = ph
                if (nyqAtten > 0.0) {
                    membraneSum += SynthAudioCommon.fastSinNorm(ph) * modeAmp[m] * modeEnv[m] * nyqAtten
                }
                modeEnv[m] *= modeDecayStep[m] * if (p.caribbeanHeel) CaribbeanHeel.damping(heelPressure, m, renderRate.toDouble()) else 1.0
            }

            val fmBell = if (p.body == HandPercBody.CAMPANA_AGOGO) {
                fmModPhase = (fmModPhase + (baseHz * 1.4815) / renderRate).let { if (it >= 1.0) it - floor(it) else it }
                val fmIdx = 1.6 * slapEnv + 0.35 * modeEnv[1]
                SynthAudioCommon.fastSinNorm((modePhase[0] + fmIdx * SynthAudioCommon.fastSinNorm(fmModPhase)).let { it - floor(it) }) * modeEnv[0] * 0.45
            } else 0.0

            val cuicaFormant = if (p.body == HandPercBody.CUICA) {
                FastDspMath.fastTanh(membraneSum * (1.8 + p.slapSnap * 1.6)) * 0.55
            } else 0.0

            val pressure = if (pressurePulse != null) {
                val first = if (sampleIdx < pressurePulse.size) pressurePulse[sampleIdx] else 0.0
                val s2Idx = sampleIdx - flamDelay
                val second = if (djembe == DjembeStroke.FLAM && s2Idx >= 0 && s2Idx < pressurePulse.size) pressurePulse[s2Idx] * .65 else 0.0
                (first + second) * pressureStrength
            } else if (isAfricanShekere && sampleIdx < gourdThumpSamples) {
                0.5 * (1.0 - cos(2.0 * PI * sampleIdx / gourdThumpSamples)) * p.cavityMix * 0.58
            } else 0.0
            val cavityInput = if (djembe != null) membraneSum * .35 + pressure else membraneSum + pressure
            val cavSig = cavityFilter.processBandPass(cavityInput) * p.cavityMix * 1.45

            val white = strikeNoise?.next() ?: (rng.nextSignedDouble() * kotlin.math.sqrt(renderRate / 96000.0))
            hpLow += hpAlpha * (white - hpLow)
            val hpNoise = white - hpLow

            val slapTransient = stepTransients(sampleIdx, white, hpNoise)
            val jingles = stepJingles(hpNoise)
            val friction = if (frictionFormant != null) {
                if ((sampleIdx and (16 * (SAMPLE_RATE / OfflineRenderRate.STANDARD) - 1)) == 0) frictionFormant.setCutoff((baseHz * (3.2 + 2.1 * squeezeEnv)).coerceIn(600.0, 3000.0))
                frictionFormant.processBandPass(cuicaFormant + hpNoise * modeEnv[0] * 0.035)
            } else 0.0
            val shellContact = djembeShell?.processBandPass(hpNoise * slapEnv + membraneSum * 0.14) ?: 0.0
            val bodyDry = if (djembe != null) {
                membraneSum * .76 +
                    cavSig * (if (djembe == DjembeStroke.BASS) 1.15 else .60) +
                    slapTransient * djembeSlapGain +
                    shellContact * (if (djembeSlap) .12 else .035)
            } else when (p.body) {
                HandPercBody.SHAKER_GUIRO -> if (isAfricanShekere) {
                    slapTransient * 1.45 + membraneSum * shekereBodyGain + cavSig * shekereCavityGain
                } else {
                    slapTransient * 1.25 + membraneSum * 0.12
                }
                HandPercBody.CAMPANA_AGOGO -> membraneSum * 0.68 + fmBell + slapTransient * 0.42
                HandPercBody.CUICA -> cuicaFormant * 0.7 + friction * 0.3 + cavSig * 0.55 + slapTransient * 0.25
                HandPercBody.PANDEIRO_FRAME -> membraneSum * 0.68 + cavSig * 0.35 + jingles + slapTransient * 0.4
                else -> membraneSum * 0.76 + cavSig * 0.65 + slapTransient * 0.68
            }
            val roomLen = roomBuf.size
            val rTap1 = roomBuf[(roomWrite - roomTapA + roomLen) % roomLen]
            val rTap2 = roomBuf[(roomWrite - roomTapB + roomLen) % roomLen]
            roomBuf[roomWrite] = bodyDry
            if (++roomWrite == roomLen) roomWrite = 0
            val rawRoom = rTap1 * 0.12 + rTap2 * 0.07
            roomLp += roomLpAlpha * (rawRoom - roomLp)
            return bodyDry + roomLp * roomScale
        }

        private fun stepTransients(sampleIdx: Int, white: Double, hpNoise: Double): Double {
            if (p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE) {
                if (modeEnv[0] <= 1e-5) return 0.0
                val sweepEnv = if (isAfricanShekere) {
                    val s = modeEnv[0] * (1.0 - shekereAttackEnv)
                    shekereAttackEnv *= shekereAttackStep
                    s
                } else modeEnv[0]
                val jitter = if (p.articulation == HandPercArticulation.SCRAPE) 1.0 else (0.45 + 1.1 * rng.nextUnitDouble())
                beadAccum += beadRate * jitter
                if (beadAccum >= 1.0) {
                    beadAccum -= 1.0
                    beadGrainEnv = 0.55 + rng.nextUnitDouble() * 0.65
                    beadGrainSign = if (rng.nextUnitDouble() < 0.5) 1.0 else -1.0
                }
                val rawGrain = beadGrainEnv * beadGrainSign * (0.65 + 0.35 * white) * sweepEnv
                grainLp += grainLpAlpha * (rawGrain - grainLp)
                beadGrainEnv *= beadGrainStep
                val ratchet = if (p.articulation == HandPercArticulation.SCRAPE) {
                    val strokePos = (sampleIdx * invDecaySamples).coerceIn(0.0, 1.0)
                    val arch = sin(strokePos * PI).coerceAtLeast(0.15)
                    (0.45 + 0.55 * (0.5 + 0.5 * SynthAudioCommon.fastSinNorm(scrapePhase))) * arch
                } else 1.0
                scrapePhase += scrapeInc
                if (scrapePhase >= 1.0) scrapePhase -= floor(scrapePhase)
                val airWeight = if (isAfricanShekere) 0.46 + 0.24 * p.beadDensity else 0.32
                val grainWeight = if (isAfricanShekere) 1.05 else 0.80
                val beadRaw = (hpNoise * sweepEnv * airWeight + grainLp * grainWeight) * ratchet
                val beadBody = shakerBandSvf!!.processBandPass(beadRaw)
                val beadAir = shekereBeadHpf?.processHighPass(beadRaw) ?: 0.0
                return if (isAfricanShekere) {
                    (beadBody * 0.78 + beadAir * shekereBeadAirGain) * (0.85 + p.slapSnap * 0.70)
                } else {
                    beadBody * (0.85 + p.slapSnap * 0.70)
                }
            }
            val heelBurst = if (heelEnv > 1e-4) hpNoise * heelEnv * 0.38 else 0.0
            val toeBurst = if (toeEnv > 1e-4) shakerBandSvf!!.processBandPass(hpNoise * toeEnv) * (0.60 + p.slapSnap * 0.45) else 0.0
            val slapScale = if (p.articulation == HandPercArticulation.MUFFLED) 0.35 else 1.0
            val timbalePing = if (p.body == HandPercBody.TIMBALE && (p.articulation == HandPercArticulation.SLAP || p.articulation == HandPercArticulation.MUFFLED) && slapEnv > 1e-4) {
                timbalePingPhase = (timbalePingPhase + (3150.0 / renderRate)).let { if (it >= 1.0) it - floor(it) else it }
                SynthAudioCommon.fastSinNorm(timbalePingPhase) * slapEnv * 0.28
            } else 0.0
            val cajonWires = if (cajonSnareHpf != null && p.articulation == HandPercArticulation.SLAP && slapEnv > 1e-4) {
                cajonSnareHpf.processHighPass(white * slapEnv) * 0.58
            } else 0.0
            val slapHead = if (slapEnv > 1e-4) hpNoise * p.slapSnap * slapEnv * 0.72 * slapScale else 0.0
            return slapHead + heelBurst + toeBurst + timbalePing + cajonWires
        }

        private fun stepJingles(hpNoise: Double): Double {
            if (p.body != HandPercBody.PANDEIRO_FRAME) return 0.0
            var ring = 0.0
            for (j in jinglePhases.indices) {
                jinglePhases[j] += 1850.0 * jingleRatios[j] / renderRate
                if (jinglePhases[j] >= 1.0) jinglePhases[j] -= 1.0
                ring += SynthAudioCommon.fastSinNorm(jinglePhases[j]) * jingleEnvs[j] / (1.0 + j * 0.45)
                jingleEnvs[j] *= jingleSteps[j]
            }
            return (ring * 0.09 + hpNoise * slapEnv * 0.12) * (0.4 + p.beadDensity)
        }
    }

    fun resolveGenre(genre: HandPercGenre, random: Random): HandPercGenre =
        if (genre == HandPercGenre.ANY) {
            HandPercGenre.entries.filter { it != HandPercGenre.ANY }.random(random)
        } else genre

    fun randomPatch(
        body: HandPercBody,
        genre: HandPercGenre = HandPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default
    ): HandPercPatch {
        val g = resolveGenre(genre, random)
        val subMidi = MusicalScale.subKickMidiNote(rootNote)
        val seed = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        val artPool = when (body) {
            HandPercBody.CUICA -> listOf(HandPercArticulation.SQUEEZE_BEND, HandPercArticulation.OPEN)
            HandPercBody.SHAKER_GUIRO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.MUFFLED, HandPercArticulation.SCRAPE)
            HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED)
            HandPercBody.PANDEIRO_FRAME -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.HEEL_TOE, HandPercArticulation.MUFFLED)
            else -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED, HandPercArticulation.HEEL_TOE)
        }
        val art = artPool[random.nextInt(artPool.size)]
        val (minHz, maxHz, baseDecay, baseCavMix, baseTone) = when (body) {
            HandPercBody.SURDO_TAMBORA -> floatArrayOf(50f, 115f, 360f, 0.64f, 3200f)
            HandPercBody.CAJON -> floatArrayOf(62f, 230f, 195f, 0.56f, 6400f)
            HandPercBody.CONGA -> floatArrayOf(130f, 340f, 240f, 0.44f, 7600f)
            HandPercBody.BONGO -> floatArrayOf(210f, 440f, 165f, 0.32f, 9200f)
            HandPercBody.TIMBALE -> floatArrayOf(240f, 520f, 220f, 0.24f, 11600f)
            HandPercBody.CUICA -> floatArrayOf(180f, 420f, 260f, 0.50f, 5400f)
            HandPercBody.CLAVE_WOOD -> floatArrayOf(780f, 2400f, 88f, 0.42f, 11200f)
            HandPercBody.CAMPANA_AGOGO -> floatArrayOf(460f, 1380f, 235f, 0.25f, 10800f)
            HandPercBody.SHAKER_GUIRO -> floatArrayOf(960f, 1950f, 165f, 0.16f, 11800f)
            HandPercBody.PANDEIRO_FRAME -> floatArrayOf(155f, 360f, 155f, 0.38f, 9800f)
        }
        val rawHz = minHz + random.nextFloat() * (maxHz - minHz)
        val hz = percussionScaleHz(subMidi + random.nextInt(0, 36), rootNote, scale, minHz, maxHz)
            .let { if (body == HandPercBody.SHAKER_GUIRO) rawHz else it }
        val vintage = when {
            g == HandPercGenre.LATIN_JAZZ_70S -> VintageMode.VINTAGE_12BIT
            random.nextInt(6) == 0 -> VintageMode.VINTAGE_12BIT
            else -> VintageMode.CLEAN_16BIT
        }
        val driveChar = when (g) {
            HandPercGenre.BAILE_FUNK_RIO, HandPercGenre.REGGAETON_PERREO, HandPercGenre.BOMBA_PLENA_PR -> DriveCharacter.TUBE_ASYMMETRIC
            HandPercGenre.TIMBA_TIMBALES -> DriveCharacter.WAVEFOLD
            else -> DriveCharacter.entries[random.nextInt(3)]
        }
        val decayMult = when (g) {
            HandPercGenre.BOSSA_NOVA, HandPercGenre.FLAMENCO_CAJON -> 0.84f
            HandPercGenre.MARACATU_NORDESTE, HandPercGenre.SAMBA_BATUCADA, HandPercGenre.BOMBA_PLENA_PR -> 1.16f
            else -> 1.0f
        }
        return HandPercPatch(
            body = body,
            articulation = art,
            carrierHz = hz,
            decayMs = baseDecay * decayMult * (0.72f + random.nextFloat() * 0.56f),
            cavityHz = (hz * (0.52f + random.nextFloat() * 0.26f)).coerceIn(52f, 760f),
            cavityMix = (baseCavMix + (random.nextFloat() - 0.5f) * 0.24f).coerceIn(0.08f, 0.85f),
            squeezeSemi = when (body) {
                HandPercBody.CUICA -> 5.5f + random.nextFloat() * 8.5f
                HandPercBody.CLAVE_WOOD, HandPercBody.SHAKER_GUIRO -> 0f
                else -> 1.0f + random.nextFloat() * 3.8f
            },
            slapSnap = if (art == HandPercArticulation.SLAP) 0.72f + random.nextFloat() * 0.24f else 0.28f + random.nextFloat() * 0.45f,
            beadDensity = 0.35f + random.nextFloat() * 0.60f,
            toneHz = (baseTone * (0.76f + random.nextFloat() * 0.48f)).coerceIn(1200f, 16500f),
            resonanceQ = 0.9f + random.nextFloat() * 1.4f,
            drive = 0.12f + random.nextFloat() * 0.34f,
            driveCharacter = driveChar,
            vintageMode = vintage,
            seed = seed
        ).withGenreProfile(g).let { p ->
            if (SynthesisRenderProfile.current.expressive) p.acousticStrike(0, p.acousticSource("")) else p
        }
    }

    fun generateRandomPercKit(
        genre: HandPercGenre = HandPercGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> = generatePercKit(
        genre, rootNote, scale, random, activePadIndices, referenceVoicing = true, checkCancelled = checkCancelled
    )

    fun generatePercKit(
        genre: HandPercGenre,
        rootNote: Int,
        scale: MusicalScale,
        random: Random,
        activePadIndices: Set<Int>,
        referenceVoicing: Boolean,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val checked = latCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val rootMult = CaribbeanVoicing.rootMultiplier(rootNote)
        val parts = if (referenceVoicing && SynthesisRenderProfile.current.expressive) targetGenre.acousticParts() else null
        fun finish(pad: KitPad, voiced: HandPercPatch): KitPad {
            checked()
            val alt = parts?.select(pad.padIndex, voiced.seed)
            // The input already carries the genre drive and resonance.
            val instrument = alt?.latin(voiced, rootNote, scale) ?: voiced
            val patch = if (parts == null) instrument else
                instrument.acousticStrike(pad.padIndex, alt?.source ?: instrument.acousticSource(pad.name))
            val pcm = if (pad.padIndex in activePadIndices) render(patch, checkCancelled = checked) else pad.pcm
            return pad.copy(name = alt?.name ?: pad.name, pcm = pcm, percPatch = patch)
        }

        if (targetGenre == HandPercGenre.SHATTA) {
            fun hit(index: Int, name: String, body: HandPercBody, art: HandPercArticulation, hz: Float, decay: Float): KitPad {
                checked()
                val bass = body == HandPercBody.SURDO_TAMBORA
                val tunedHz = if (bass && index == 0) CaribbeanVoicing.shattaKickHz(rootNote, false, random)
                    else if (bass && index == 1) CaribbeanVoicing.shattaKickHz(rootNote, true, random)
                    else CaribbeanVoicing.semiJitter(if (body != HandPercBody.SHAKER_GUIRO) hz * rootMult else hz, if (bass) 1.0 else 1.5, random)
                val jitteredHz = tunedHz
                val patch = HandPercPatch(
                    body = body,
                    articulation = art,
                    carrierHz = jitteredHz,
                    decayMs = CaribbeanVoicing.jitter(decay, 0.24, random),
                    cavityHz = (jitteredHz * CaribbeanVoicing.range(0.62, 0.84, random)).coerceIn(45f, 950f),
                    cavityMix = if (bass) CaribbeanVoicing.range(0.52, 0.82, random) else CaribbeanVoicing.range(0.12, 0.34, random),
                    squeezeSemi = if (bass) CaribbeanVoicing.range(1.8, 5.2, random) else CaribbeanVoicing.range(0.0, 1.5, random),
                    slapSnap = if (art == HandPercArticulation.SLAP) CaribbeanVoicing.range(0.76, 0.98, random) else CaribbeanVoicing.range(0.28, 0.58, random),
                    beadDensity = CaribbeanVoicing.range(0.58, 0.96, random),
                    toneHz = if (bass) CaribbeanVoicing.range(2400.0, 4400.0, random) else CaribbeanVoicing.range(8200.0, 12800.0, random),
                    drive = if (bass) CaribbeanVoicing.range(0.18, 0.42, random) else CaribbeanVoicing.range(0.08, 0.28, random),
                    driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
                    seed = random.nextInt(1, Int.MAX_VALUE)
                ).withGenreProfile(targetGenre)
                return KitPad(index, name, ShortArray(0), muteGroup = if (index in 4..6) ChokeGroups.HATS else 0, percPatch = patch)
            }
            val pads = listOf(
                hit(0, "Sub Kick", HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, 48f, 240f),
                hit(1, "Punch Kick", HandPercBody.SURDO_TAMBORA, HandPercArticulation.MUFFLED, 62f, 125f),
                hit(2, "Low Conga", HandPercBody.CONGA, HandPercArticulation.OPEN, 145f, 140f),
                hit(3, "Dry Slap", HandPercBody.CAJON, HandPercArticulation.SLAP, 210f, 85f),
                hit(4, "Closed Shaker", HandPercBody.SHAKER_GUIRO, HandPercArticulation.MUFFLED, 1500f, 45f),
                hit(5, "Open Shaker", HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1700f, 130f),
                hit(6, "Guiro", HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1300f, 100f),
                hit(7, "Wood Rim", HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, 1100f, 55f),
                hit(8, "High Bongo", HandPercBody.BONGO, HandPercArticulation.OPEN, 320f, 100f),
                hit(9, "Muted Bongo", HandPercBody.BONGO, HandPercArticulation.MUFFLED, 260f, 65f),
                hit(10, "Timbale", HandPercBody.TIMBALE, HandPercArticulation.SLAP, 390f, 90f),
                hit(11, "Bell", HandPercBody.CAMPANA_AGOGO, HandPercArticulation.MUFFLED, 850f, 100f),
                hit(12, "Frame Slap", HandPercBody.PANDEIRO_FRAME, HandPercArticulation.SLAP, 220f, 80f),
                hit(13, "Syncopated Click", HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, 1600f, 45f),
                hit(14, "Low Tom", HandPercBody.CONGA, HandPercArticulation.MUFFLED, 110f, 110f),
                hit(15, "Deep Surdo", HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, 55f, 320f)
            )
            return pads.map { pad -> finish(pad, requireNotNull(pad.percPatch)) }
        }
        if (targetGenre == HandPercGenre.BELE || targetGenre == HandPercGenre.GWO_KA) {
            val kitTuneMult = CaribbeanVoicing.semiJitter(rootMult, 0.8, random)
            val pads = CaribbeanVoicing.specs(targetGenre == HandPercGenre.BELE).mapIndexed { idx, v ->
                checked()
                val body = when (v.kind) {
                    1 -> HandPercBody.CLAVE_WOOD
                    2 -> HandPercBody.SHAKER_GUIRO
                    else -> HandPercBody.CONGA
                }
                val art = when (v.stroke) {
                    1 -> HandPercArticulation.SLAP
                    2 -> HandPercArticulation.MUFFLED
                    3 -> HandPercArticulation.SQUEEZE_BEND
                    else -> HandPercArticulation.OPEN
                }
                val jitteredHz = CaribbeanVoicing.semiJitter(v.hz * kitTuneMult, 1.3, random)
                val patch = HandPercPatch(
                    body = body,
                    articulation = art,
                    carrierHz = jitteredHz,
                    decayMs = CaribbeanVoicing.jitter(v.decay, 0.22, random),
                    cavityHz = (jitteredHz * CaribbeanVoicing.range(0.56, 0.76, random)).coerceIn(45f, 950f),
                    cavityMix = if (v.kind == 0) CaribbeanVoicing.range(0.42, 0.70, random) else CaribbeanVoicing.range(0.08, 0.26, random),
                    squeezeSemi = if (v.stroke == 3) CaribbeanVoicing.range(3.5, 7.0, random) else 0f,
                    slapSnap = if (v.stroke == 1) CaribbeanVoicing.range(0.75, 0.98, random) else CaribbeanVoicing.range(0.22, 0.50, random),
                    beadDensity = if (v.kind == 2 && v.stroke == 2) CaribbeanVoicing.range(0.35, 0.62, random) else CaribbeanVoicing.range(0.55, 0.88, random),
                    toneHz = if (v.kind == 0) CaribbeanVoicing.range(5000.0, 8200.0, random) else CaribbeanVoicing.range(8000.0, 12200.0, random),
                    drive = CaribbeanVoicing.range(0.04, 0.18, random),
                    seed = random.nextInt(1, Int.MAX_VALUE),
                    caribbeanHeel = v.stroke == 3,
                    caribbeanChacha = v.kind == 2
                ).withGenreProfile(targetGenre)
                KitPad(idx, v.name, ShortArray(0), percPatch = patch)
            }
            return pads.map { pad -> finish(pad, requireNotNull(pad.percPatch)) }
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        val rootClass = Math.floorMod(rootNote, 12)
        val scaleNotes = (0 until 24).map { 36 + rootClass + (it / scale.intervals.size) * 12 + scale.intervals[it % scale.intervals.size] }
        val scaleFrequencies = (24..108).filter { Math.floorMod(it - rootClass, 12) in scale.intervals }
            .map { Sub808Synth.noteToHz(it).toFloat() }.filter { it in 45f..3200f }
        fun fitScaleHz(hz: Float, minimum: Float, maximum: Float): Float {
            val target = hz.toDouble().coerceAtLeast(1.0)
            val candidates = scaleFrequencies.filter { it in minimum..maximum }
            return (if (candidates.isNotEmpty()) candidates else scaleFrequencies)
                .minByOrNull { abs(kotlin.math.ln(it.toDouble() / target)) } ?: hz.coerceIn(minimum, maximum)
        }
        fun scaleHz(minIdx: Int, maxIdx: Int, octShift: Int = 0): Float {
            val lo = minIdx.coerceIn(0, scaleNotes.lastIndex)
            val hi = maxIdx.coerceIn(lo, scaleNotes.lastIndex)
            val midi = scaleNotes[random.nextInt(lo, hi + 1)] + octShift * 12
            return Sub808Synth.noteToHz(midi).toFloat()
        }

        val subMidi = MusicalScale.subKickMidiNote(rootNote)
        val rootBassHz = percussionScaleHz(subMidi, rootNote, scale, 48f, 92f)
        val lowCongaHz = fitScaleHz(scaleHz(1, 5, 1), 135f, 225f)
        val midCongaHz = fitScaleHz(scaleHz(4, 9, 1), 185f, 295f)
        val highCongaHz = fitScaleHz(scaleHz(8, 13, 1), 245f, 395f)
        val bellLoHz = fitScaleHz(scaleHz(12, 16, 1), 480f, 880f)
        val bellHiHz = fitScaleHz(scaleHz(16, 21, 1), maxOf(720f, bellLoHz * 1.12f), 1320f)

        val vintage = VintageMode.CLEAN_16BIT
        val driveChar = when (targetGenre) {
            HandPercGenre.BAILE_FUNK_RIO, HandPercGenre.REGGAETON_PERREO, HandPercGenre.BOMBA_PLENA_PR -> DriveCharacter.TUBE_ASYMMETRIC
            HandPercGenre.TIMBA_TIMBALES -> DriveCharacter.WAVEFOLD
            else -> if (random.nextInt(3) == 0) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH
        }

        val decayScale = when (targetGenre) {
            HandPercGenre.MERENGUE_BACHATA -> 0.82f
            HandPercGenre.BOSSA_NOVA, HandPercGenre.FLAMENCO_CAJON -> 0.85f
            HandPercGenre.BAILE_FUNK_RIO, HandPercGenre.SON_JAROCHO_MEX -> 0.90f
            HandPercGenre.CUMBIA_COLOMBIA -> 1.08f
            HandPercGenre.LATIN_JAZZ_70S -> 1.12f
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.BOMBA_PLENA_PR -> 1.16f
            HandPercGenre.MARACATU_NORDESTE -> 1.25f
            HandPercGenre.REGGAETON_PERREO -> 0.92f
            else -> 1.0f
        }
        val toneScale = when (targetGenre) {
            HandPercGenre.BOSSA_NOVA, HandPercGenre.LATIN_JAZZ_70S -> 0.84f
            HandPercGenre.MARACATU_NORDESTE -> 0.86f
            HandPercGenre.MERENGUE_BACHATA -> 1.20f
            HandPercGenre.TIMBA_TIMBALES, HandPercGenre.BAILE_FUNK_RIO, HandPercGenre.FLAMENCO_CAJON -> 1.14f
            else -> 1.0f
        }

        fun vary(base: Float, pct: Float): Float =
            base * (1f + (random.nextFloat() * 2f - 1f) * pct)

        fun makePatch(
            body: HandPercBody,
            art: HandPercArticulation,
            hz: Float,
            decayMs: Float,
            cavHz: Float = hz * 0.62f,
            cavMix: Float = 0.42f,
            squeeze: Float = 2.5f,
            slap: Float = 0.42f,
            bead: Float = 0.55f,
            toneHz: Float = 6800f
        ): HandPercPatch {
            val fittedHz = fitScaleHz(hz, 45f, 3200f)
            val acousticCavHz = when (body) {
                HandPercBody.CONGA, HandPercBody.BONGO, HandPercBody.CAJON, HandPercBody.SURDO_TAMBORA ->
                    (cavHz * 0.55f + (fittedHz * 0.58f) * 0.45f).coerceIn(52f, 260f)
                else -> cavHz
            }
            return HandPercPatch(
                body = body,
                articulation = art,
                carrierHz = fittedHz,
                decayMs = vary(decayMs * decayScale, 0.16f),
                cavityHz = vary(acousticCavHz, 0.10f),
                cavityMix = vary(cavMix, 0.14f),
                squeezeSemi = vary(squeeze, 0.20f),
                slapSnap = vary(slap, 0.16f),
                beadDensity = vary(bead, 0.14f),
                toneHz = vary(toneHz * toneScale, 0.14f).coerceIn(650f, 18500f),
                resonanceQ = vary(1.30f, 0.22f),
                drive = if (targetGenre == HandPercGenre.BAILE_FUNK_RIO) random.nextDouble(0.24, 0.44).toFloat() else random.nextDouble(0.14, 0.36).toFloat(),
                driveCharacter = driveChar,
                vintageMode = vintage,
                seed = nextSeed()
            ).withGenreProfile(targetGenre)
        }

        val pads = mutableListOf<KitPad>()
        // Pad 0: Root-Locked Bass Drum (Surdo / Tambora / Cajon Bass / Alfaia / Barril / Tumba Sub)
        val p0 = when (targetGenre) {
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.BOSSA_NOVA, HandPercGenre.BAILE_FUNK_RIO ->
                makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, rootBassHz, 235f, rootBassHz, 0.64f, 3.2f, 0.28f, toneHz = 2800f)
            HandPercGenre.CUMBIA_COLOMBIA, HandPercGenre.MERENGUE_BACHATA, HandPercGenre.BOMBA_PLENA_PR ->
                makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, rootBassHz, 215f, rootBassHz, 0.60f, 3.0f, 0.38f, toneHz = 3600f)
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON, HandPercGenre.SON_JAROCHO_MEX ->
                makePatch(HandPercBody.CAJON, HandPercArticulation.OPEN, rootBassHz, 190f, rootBassHz * 0.95f, 0.72f, 1.8f, 0.34f, toneHz = 3200f)
            HandPercGenre.MARACATU_NORDESTE ->
                makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, rootBassHz, 265f, rootBassHz, 0.68f, 3.8f, 0.30f, toneHz = 2400f)
            HandPercGenre.REGGAETON_PERREO ->
                makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, rootBassHz, 165f, rootBassHz, 0.56f, 4.5f, 0.52f, toneHz = 4200f)
            else -> makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, rootBassHz, 185f, rootBassHz, 0.58f, 3.0f, 0.35f, toneHz = 3900f)
        }
        val p0Name = when (targetGenre) {
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.BOSSA_NOVA -> "Surdo Boom"
            HandPercGenre.BAILE_FUNK_RIO -> "Tamborzao Sub"
            HandPercGenre.CUMBIA_COLOMBIA, HandPercGenre.MERENGUE_BACHATA -> "Tambora Bass"
            HandPercGenre.BOMBA_PLENA_PR -> "Barril Buleador"
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON -> "Cajon Bass"
            HandPercGenre.SON_JAROCHO_MEX -> "Tarima Stomp"
            HandPercGenre.MARACATU_NORDESTE -> "Alfaia Boom"
            HandPercGenre.TIMBA_TIMBALES -> "Tumba Timba"
            HandPercGenre.LATIN_JAZZ_70S -> "Tumba Jazz"
            HandPercGenre.REGGAETON_PERREO -> "Dembow Sub"
            else -> "Tumba Bajo"
        }
        pads.add(KitPad(0, p0Name, ShortArray(0), percPatch = p0))

        // Pad 1: Low Conga / Alegre / Llamador / Surdo Muffled / Cajon Mute
        val p1 = when (targetGenre) {
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON ->
                makePatch(HandPercBody.CAJON, HandPercArticulation.MUFFLED, lowCongaHz * 0.95f, 180f, 115f, 0.54f, 1.2f, 0.42f)
            HandPercGenre.SON_JAROCHO_MEX ->
                makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.OPEN, lowCongaHz * 1.04f, 185f, 118f, 0.44f, 2.0f, 0.48f)
            else -> makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, lowCongaHz, 175f, 105f, 0.48f, 2.2f, 0.35f)
        }
        val p1Name = when (targetGenre) {
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON -> "Cajon Mute"
            HandPercGenre.CUMBIA_COLOMBIA -> "Alegre Low"
            HandPercGenre.MERENGUE_BACHATA -> "Tambora Open"
            HandPercGenre.BOMBA_PLENA_PR -> "Barril Mid"
            HandPercGenre.SON_JAROCHO_MEX -> "Pandero Low"
            HandPercGenre.SAMBA_BATUCADA -> "Surdo Mid"
            HandPercGenre.BAILE_FUNK_RIO -> "Atabaque Low"
            HandPercGenre.MARACATU_NORDESTE -> "Alfaia Mid"
            HandPercGenre.TIMBA_TIMBALES -> "Conga Timba"
            HandPercGenre.LATIN_JAZZ_70S -> "Conga Jazz"
            HandPercGenre.REGGAETON_PERREO -> "Tumba Perreo"
            else -> "Tumba Open"
        }
        pads.add(KitPad(1, p1Name, ShortArray(0), percPatch = p1))

        // Pad 2: Conga Slap / Cajon Snare Slap / Caixa
        val p2 = if (targetGenre == HandPercGenre.AFRO_PERUVIAN || targetGenre == HandPercGenre.FLAMENCO_CAJON) {
            makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, midCongaHz * 1.22f, 155f, 150f, 0.32f, 1.6f, 0.92f, toneHz = 10500f)
        } else {
            makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, midCongaHz * 1.18f, 175f, 145f, 0.30f, 3.0f, 0.88f, toneHz = 9500f)
        }
        val p2Name = when (targetGenre) {
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON -> "Cajon Slap"
            HandPercGenre.TIMBA_TIMBALES -> "Conga Songo"
            HandPercGenre.LATIN_JAZZ_70S -> "Conga Jazz Slap"
            HandPercGenre.REGGAETON_PERREO -> "Conga Dembow"
            HandPercGenre.BAILE_FUNK_RIO -> "Conga Baile"
            HandPercGenre.CUMBIA_COLOMBIA -> "Alegre Slap"
            HandPercGenre.MERENGUE_BACHATA -> "Tambora Crack"
            HandPercGenre.SAMBA_BATUCADA -> "Conga Batucada"
            HandPercGenre.MARACATU_NORDESTE -> "Alfaia Slap"
            HandPercGenre.BOMBA_PLENA_PR -> "Barril Slap"
            HandPercGenre.SON_JAROCHO_MEX -> "Pandero Slap"
            else -> "Conga Slap"
        }
        pads.add(KitPad(2, p2Name, ShortArray(0), percPatch = p2))

        // Pad 3: Bongo Macho Pop / Tamborim Crack / Genre Pop
        val p3 = makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.25f, 145f, 165f, 0.26f, 2.8f, 0.78f, toneHz = 9400f)
        val p3Name = when (targetGenre) {
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.BAILE_FUNK_RIO -> "Tamborim"
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON -> "Bongo Cajon"
            HandPercGenre.TIMBA_TIMBALES -> "Timbalito Pop"
            HandPercGenre.MARACATU_NORDESTE -> "Tarol Crack"
            HandPercGenre.BOMBA_PLENA_PR -> "Pandereta Pop"
            HandPercGenre.SON_JAROCHO_MEX -> "Pandero Pop"
            HandPercGenre.CUMBIA_COLOMBIA -> "Bongo Cumbia"
            HandPercGenre.MERENGUE_BACHATA -> "Bongo Bachata"
            else -> "Bongo Pop"
        }
        pads.add(KitPad(3, p3Name, ShortArray(0), percPatch = p3))

        // Pads 4..6: Choke Group 1 Latin Shakers / Maracas / Guiro / Guira / Ganza
        val shakerDens = if (targetGenre == HandPercGenre.MERENGUE_BACHATA || targetGenre == HandPercGenre.CUMBIA_COLOMBIA) 0.92f else 0.78f
        val p4 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.MUFFLED, 1450f, 58f, 800f, 0.1f, 0f, 0.48f, shakerDens, 11800f)
        val p5 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1180f, 115f, 650f, 0.15f, 0f, 0.64f, (shakerDens + 0.08f).coerceAtMost(1f), 10400f)
        val p6 = makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1020f, 235f, 550f, 0.2f, 0f, 0.78f, 0.52f, 9800f)
        val p4Name = when (targetGenre) {
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.MARACATU_NORDESTE -> "Ganza Chick"
            HandPercGenre.BAILE_FUNK_RIO -> "Chocalho Ch"
            HandPercGenre.MERENGUE_BACHATA -> "Guira Chick"
            HandPercGenre.CUMBIA_COLOMBIA -> "Guacharaca Ch"
            HandPercGenre.AFRO_PERUVIAN -> "Quijada Chick"
            HandPercGenre.FLAMENCO_CAJON -> "Palma Soft"
            HandPercGenre.BOMBA_PLENA_PR -> "Maraca Plena"
            HandPercGenre.SON_JAROCHO_MEX -> "Maraca Jarocha"
            HandPercGenre.BOSSA_NOVA -> "Ganzá Soft"
            else -> "Maraca Chick"
        }
        val p5Name = when (targetGenre) {
            HandPercGenre.SAMBA_BATUCADA, HandPercGenre.MARACATU_NORDESTE -> "Ganza Hit"
            HandPercGenre.BAILE_FUNK_RIO -> "Chocalho Hit"
            HandPercGenre.MERENGUE_BACHATA -> "Guira Open"
            HandPercGenre.CUMBIA_COLOMBIA -> "Maracon Hit"
            HandPercGenre.AFRO_PERUVIAN -> "Checo Shake"
            HandPercGenre.FLAMENCO_CAJON -> "Jaleo Shaker"
            HandPercGenre.BOMBA_PLENA_PR -> "Maraca Hit"
            HandPercGenre.SON_JAROCHO_MEX -> "Maraca Shake"
            else -> "Cabasa Hit"
        }
        val p6Name = when (targetGenre) {
            HandPercGenre.MERENGUE_BACHATA -> "Guira Scrape"
            HandPercGenre.SAMBA_BATUCADA -> "Reco-Reco"
            HandPercGenre.MARACATU_NORDESTE -> "Mineiro Long"
            HandPercGenre.CUMBIA_COLOMBIA -> "Guacharaca Lp"
            HandPercGenre.BAILE_FUNK_RIO -> "Reco Funk"
            HandPercGenre.AFRO_PERUVIAN -> "Quijada Long"
            HandPercGenre.FLAMENCO_CAJON -> "Escobilla Sw"
            HandPercGenre.SON_JAROCHO_MEX -> "Quijada Scrape"
            else -> "Guiro Scrape"
        }
        pads.add(KitPad(4, p4Name, ShortArray(0), muteGroup = ChokeGroups.HATS, percPatch = p4))
        pads.add(KitPad(5, p5Name, ShortArray(0), muteGroup = ChokeGroups.HATS, percPatch = p5))
        pads.add(KitPad(6, p6Name, ShortArray(0), muteGroup = ChokeGroups.HATS, percPatch = p6))

        // Pad 7: Genre-Tailored Rim / Cross-Stick / Repinique / Timbale Rim
        val (p7Name, p7) = when (targetGenre) {
            HandPercGenre.AFRO_PERUVIAN, HandPercGenre.FLAMENCO_CAJON ->
                "Cajon Rim" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, highCongaHz * 1.45f, 118f, 210f, 0.24f, 1.0f, 0.92f, toneHz = 11400f)
            HandPercGenre.BOSSA_NOVA, HandPercGenre.SON_JAROCHO_MEX ->
                "Rim Cross" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellLoHz * 1.18f, 78f, 460f, 0.36f, 0f, 0.64f, toneHz = 8600f)
            HandPercGenre.BOMBA_PLENA_PR ->
                "Cua Rim" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.42f, 84f, 540f, 0.34f, 0f, 0.84f, toneHz = 11200f)
            HandPercGenre.SAMBA_BATUCADA ->
                "Repinique Rim" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.SLAP, highCongaHz * 1.60f, 185f, 205f, 0.22f, 2.2f, 0.88f, toneHz = 12200f)
            HandPercGenre.MARACATU_NORDESTE ->
                "Tarol Rim" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.SLAP, highCongaHz * 1.52f, 175f, 210f, 0.22f, 1.8f, 0.86f, toneHz = 11800f)
            else ->
                "Timbale Rim" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.SLAP, highCongaHz * 1.65f, 210f, 220f, 0.2f, 1.5f, 0.85f, toneHz = 12500f)
        }
        pads.add(KitPad(7, p7Name, ShortArray(0), percPatch = p7))

        // Pads 8..15: Genre-Tailored Latin American Ensemble Variations
        val extras = when (targetGenre) {
            HandPercGenre.SALSA_CUBANA -> listOf(
                "Clave Son" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.85f, 85f, 650f, 0.45f, 0f, 0.72f, toneHz = 11500f),
                "Campana Mambo" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 185f, 450f, 0.28f, 0.4f, 0.65f, toneHz = 10800f),
                "Bongo Bell" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellHiHz * 1.15f, 165f, 520f, 0.22f, 0.5f, 0.82f, toneHz = 12200f),
                "Timbale Cascara" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.MUFFLED, highCongaHz * 1.68f, 115f, 210f, 0.18f, 1.2f, 0.76f, toneHz = 10200f),
                "Quinto Open" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, highCongaHz, 155f, 155f, 0.40f, 2.8f, 0.50f),
                "Quinto Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.12f, 150f, 152f, 0.34f, 3.4f, 0.90f, toneHz = 9200f),
                "Bongo Martillo" to makePatch(HandPercBody.BONGO, HandPercArticulation.HEEL_TOE, midCongaHz * 1.18f, 145f, 150f, 0.32f, 2.0f, 0.56f),
                "Timbale Abanico" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.HEEL_TOE, highCongaHz * 1.48f, 175f, 195f, 0.25f, 2.2f, 0.82f, toneHz = 11600f)
            )
            HandPercGenre.TIMBA_TIMBALES -> listOf(
                "Clave Rumba" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.92f, 80f, 660f, 0.46f, 0f, 0.82f, toneHz = 12400f),
                "Timbale Macho" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.62f, 245f, 205f, 0.24f, 2.6f, 0.76f, toneHz = 12200f),
                "Timbale Hembra" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, midCongaHz * 1.24f, 285f, 175f, 0.28f, 2.8f, 0.68f, toneHz = 11200f),
                "Cascara Shell" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.MUFFLED, highCongaHz * 1.72f, 112f, 220f, 0.16f, 1.0f, 0.84f, toneHz = 11400f),
                "Cha-Cha Bell" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellHiHz * 1.20f, 175f, 540f, 0.22f, 0.4f, 0.86f, toneHz = 12800f),
                "Mambo Campana" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz * 0.96f, 255f, 440f, 0.28f, 0.4f, 0.70f, toneHz = 11000f),
                "Jamblock Timba" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellLoHz * 1.32f, 98f, 520f, 0.40f, 0f, 0.78f, toneHz = 10800f),
                "Quinto Crack" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.18f, 148f, 155f, 0.30f, 3.8f, 0.94f, toneHz = 10200f)
            )
            HandPercGenre.SAMBA_BATUCADA -> listOf(
                "Cuica Whoop" to makePatch(HandPercBody.CUICA, HandPercArticulation.SQUEEZE_BEND, midCongaHz * 1.25f, 285f, 220f, 0.52f, 10.5f, 0.42f, toneHz = 5400f),
                "Cuica Low" to makePatch(HandPercBody.CUICA, HandPercArticulation.SQUEEZE_BEND, lowCongaHz * 1.18f, 250f, 185f, 0.55f, 6.5f, 0.38f, toneHz = 4600f),
                "Agogo Low" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 230f, 440f, 0.24f, 0.3f, 0.58f, toneHz = 9800f),
                "Agogo High" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellHiHz, 195f, 520f, 0.22f, 0.4f, 0.62f, toneHz = 11200f),
                "Repinique Open" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.48f, 215f, 195f, 0.25f, 2.6f, 0.74f, toneHz = 11400f),
                "Caixa Snare" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, midCongaHz * 1.35f, 145f, 165f, 0.28f, 1.4f, 0.94f, toneHz = 12200f),
                "Pandeiro Slap" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.SLAP, highCongaHz * 1.08f, 125f, 150f, 0.30f, 2.2f, 0.84f, toneHz = 10400f),
                "Surdo Corte" to makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.MUFFLED, rootBassHz * 1.35f, 185f, 92f, 0.58f, 2.2f, 0.36f, toneHz = 3200f)
            )
            HandPercGenre.BAILE_FUNK_RIO -> listOf(
                "Cuica Carioca" to makePatch(HandPercBody.CUICA, HandPercArticulation.SQUEEZE_BEND, midCongaHz * 1.32f, 240f, 230f, 0.48f, 12.0f, 0.54f, toneHz = 6200f),
                "Atabaque Punch" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, lowCongaHz * 1.06f, 155f, 118f, 0.52f, 4.2f, 0.56f, toneHz = 5600f),
                "Atabaque Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.12f, 140f, 152f, 0.32f, 4.5f, 0.95f, toneHz = 10400f),
                "Agogo Baile Lo" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellLoHz, 185f, 440f, 0.24f, 0.5f, 0.78f, toneHz = 11200f),
                "Agogo Baile Hi" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellHiHz, 155f, 520f, 0.22f, 0.5f, 0.84f, toneHz = 12400f),
                "Caixa Baile" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, midCongaHz * 1.40f, 130f, 168f, 0.26f, 1.8f, 0.96f, toneHz = 12800f),
                "Pandeiro Funk" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.HEEL_TOE, highCongaHz * 1.04f, 145f, 148f, 0.32f, 2.4f, 0.82f, 0.82f, 10800f),
                "Surdo Punch" to makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.SLAP, rootBassHz * 1.25f, 220f, 95f, 0.62f, 4.0f, 0.64f, toneHz = 3800f)
            )
            HandPercGenre.CUMBIA_COLOMBIA -> listOf(
                "Tambora Madera" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellLoHz * 1.45f, 95f, 480f, 0.42f, 0f, 0.78f, toneHz = 9800f),
                "Guacharaca" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1360f, 175f, 680f, 0.16f, 0f, 0.82f, 0.92f, 12400f),
                "Alegre Quemao" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.15f, 155f, 148f, 0.32f, 3.2f, 0.90f, toneHz = 9600f),
                "Llamador" to makePatch(HandPercBody.CONGA, HandPercArticulation.MUFFLED, midCongaHz * 0.96f, 165f, 122f, 0.46f, 1.4f, 0.34f),
                "Cumbia Cowbell" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz * 1.08f, 220f, 460f, 0.25f, 0.5f, 0.68f, toneHz = 10500f),
                "Jamblock Hi" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.35f, 105f, 560f, 0.38f, 0f, 0.72f, toneHz = 10800f),
                "Maracon Shake" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1220f, 130f, 640f, 0.14f, 0f, 0.66f, 0.88f, 11200f),
                "Bongo Hembra" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, midCongaHz * 1.05f, 195f, 145f, 0.34f, 2.2f, 0.46f)
            )
            HandPercGenre.MERENGUE_BACHATA -> listOf(
                "Tambora Palo" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellLoHz * 1.38f, 88f, 460f, 0.40f, 0f, 0.84f, toneHz = 10600f),
                "Guira Chaka" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1620f, 138f, 760f, 0.14f, 0f, 0.90f, 0.96f, 14200f),
                "Tambora Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, midCongaHz * 1.12f, 135f, 142f, 0.30f, 3.0f, 0.92f, toneHz = 10200f),
                "Bongo Martillo" to makePatch(HandPercBody.BONGO, HandPercArticulation.HEEL_TOE, midCongaHz * 1.15f, 145f, 148f, 0.32f, 2.0f, 0.58f),
                "Bongo Macho" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, highCongaHz * 1.18f, 158f, 162f, 0.28f, 2.6f, 0.64f, toneHz = 9600f),
                "Bongo Hembra" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, midCongaHz * 0.96f, 195f, 140f, 0.36f, 2.2f, 0.46f),
                "Campana Meren" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellHiHz * 1.08f, 185f, 510f, 0.24f, 0.4f, 0.80f, toneHz = 11800f),
                "Guira Accent" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.MUFFLED, 1780f, 62f, 820f, 0.10f, 0f, 0.78f, 0.94f, 13600f)
            )
            HandPercGenre.AFRO_PERUVIAN -> listOf(
                "Cajon HeelToe" to makePatch(HandPercBody.CAJON, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.02f, 175f, 125f, 0.52f, 1.5f, 0.52f),
                "Cajita Clack" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.45f, 92f, 520f, 0.40f, 0f, 0.82f, toneHz = 11200f),
                "Quijada Rattle" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1480f, 290f, 720f, 0.18f, 0f, 0.85f, 0.94f, 12800f),
                "Clave Peruana" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.75f, 82f, 620f, 0.44f, 0f, 0.74f, toneHz = 11400f),
                "Campana Landó" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 240f, 440f, 0.26f, 0.4f, 0.64f, toneHz = 10200f),
                "Conga Festejo" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, midCongaHz, 235f, 138f, 0.42f, 2.6f, 0.48f),
                "Bongo Macho" to makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.22f, 138f, 160f, 0.28f, 2.6f, 0.80f),
                "Cajon Corner" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, highCongaHz * 1.08f, 135f, 165f, 0.30f, 1.8f, 0.90f, toneHz = 11000f)
            )
            HandPercGenre.MARACATU_NORDESTE -> listOf(
                "Alfaia Repique" to makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.SLAP, lowCongaHz * 0.92f, 275f, 108f, 0.56f, 3.2f, 0.58f, toneHz = 4200f),
                "Gongue Low" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz * 0.88f, 310f, 410f, 0.26f, 0.4f, 0.62f, toneHz = 9600f),
                "Gongue High" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellHiHz * 0.95f, 260f, 490f, 0.24f, 0.5f, 0.68f, toneHz = 10800f),
                "Tarol Snare" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, midCongaHz * 1.32f, 150f, 160f, 0.28f, 1.5f, 0.92f, toneHz = 12000f),
                "Mineiro Shake" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1340f, 185f, 660f, 0.16f, 0f, 0.78f, 0.92f, 11800f),
                "Cuica Nação" to makePatch(HandPercBody.CUICA, HandPercArticulation.SQUEEZE_BEND, midCongaHz * 1.15f, 265f, 200f, 0.50f, 8.8f, 0.40f, toneHz = 5000f),
                "Atabaque Open" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, midCongaHz, 250f, 135f, 0.44f, 2.5f, 0.46f),
                "Atabaque Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.08f, 170f, 148f, 0.34f, 3.2f, 0.88f, toneHz = 9200f)
            )
            HandPercGenre.BOSSA_NOVA -> listOf(
                "Clave Bossa" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.55f, 82f, 580f, 0.42f, 0f, 0.65f, toneHz = 9600f),
                "Pandeiro Thumb" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.MUFFLED, lowCongaHz * 0.92f, 195f, 108f, 0.54f, 2.8f, 0.40f, toneHz = 3800f),
                "Pandeiro Slap" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.SLAP, highCongaHz * 1.06f, 120f, 148f, 0.30f, 2.0f, 0.80f, toneHz = 9800f),
                "Tamborim Bossa" to makePatch(HandPercBody.BONGO, HandPercArticulation.SLAP, highCongaHz * 1.32f, 128f, 175f, 0.24f, 2.4f, 0.76f, toneHz = 9200f),
                "Agogo Bossa" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 220f, 440f, 0.25f, 0.4f, 0.60f, toneHz = 9800f),
                "Cuica Suave" to makePatch(HandPercBody.CUICA, HandPercArticulation.SQUEEZE_BEND, midCongaHz * 1.16f, 250f, 200f, 0.48f, 7.6f, 0.34f, toneHz = 4600f),
                "Bongo Suave" to makePatch(HandPercBody.BONGO, HandPercArticulation.HEEL_TOE, midCongaHz * 1.12f, 170f, 146f, 0.34f, 1.8f, 0.44f, toneHz = 7800f),
                "Surdo Corte" to makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.MUFFLED, rootBassHz * 1.30f, 180f, 90f, 0.56f, 2.0f, 0.34f, toneHz = 3100f)
            )
            HandPercGenre.BOMBA_PLENA_PR -> listOf(
                "Cua Sticks" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.78f, 78f, 610f, 0.42f, 0f, 0.84f, toneHz = 11800f),
                "Barril Subidor" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.14f, 165f, 150f, 0.34f, 3.6f, 0.92f, toneHz = 9800f),
                "Pandereta Lo" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.OPEN, lowCongaHz * 1.05f, 195f, 120f, 0.44f, 2.4f, 0.52f, toneHz = 7800f),
                "Pandereta Hi" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.SLAP, highCongaHz * 1.16f, 125f, 155f, 0.30f, 2.6f, 0.86f, toneHz = 10800f),
                "Plena Guiro" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1280f, 200f, 620f, 0.20f, 0f, 0.80f, 0.84f, 11400f),
                "Bomba Bell" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 240f, 450f, 0.26f, 0.4f, 0.66f, toneHz = 10400f),
                "Barril Open" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, midCongaHz, 250f, 138f, 0.46f, 2.6f, 0.48f),
                "Plena HeelToe" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.HEEL_TOE, midCongaHz * 1.08f, 160f, 136f, 0.38f, 2.0f, 0.58f)
            )
            HandPercGenre.FLAMENCO_CAJON -> listOf(
                "Cajon Snare" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, midCongaHz * 1.32f, 140f, 162f, 0.30f, 1.4f, 0.96f, toneHz = 12200f),
                "Cajon Ghost" to makePatch(HandPercBody.CAJON, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.08f, 155f, 130f, 0.48f, 1.2f, 0.48f),
                "Palmas Secas" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.65f, 68f, 580f, 0.36f, 0f, 0.88f, toneHz = 11400f),
                "Palmas Sordas" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.MUFFLED, bellLoHz * 1.15f, 82f, 420f, 0.48f, 0f, 0.58f, toneHz = 6800f),
                "Castanet Hi" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 2.05f, 60f, 680f, 0.42f, 0f, 0.86f, toneHz = 13200f),
                "Cajon TopEdge" to makePatch(HandPercBody.CAJON, HandPercArticulation.SLAP, highCongaHz * 1.24f, 118f, 185f, 0.24f, 1.2f, 0.92f, toneHz = 12600f),
                "Pandero Dry" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.SLAP, highCongaHz * 1.06f, 115f, 148f, 0.30f, 1.8f, 0.82f, 0.74f, 10200f),
                "Cajon Mute" to makePatch(HandPercBody.CAJON, HandPercArticulation.MUFFLED, lowCongaHz * 0.96f, 165f, 112f, 0.56f, 1.0f, 0.36f)
            )
            HandPercGenre.LATIN_JAZZ_70S -> listOf(
                "Nuyorican Clv" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.72f, 84f, 620f, 0.44f, 0f, 0.70f, toneHz = 9600f),
                "Warm Campana" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 265f, 440f, 0.28f, 0.4f, 0.62f, toneHz = 8800f),
                "Bongo Martillo" to makePatch(HandPercBody.BONGO, HandPercArticulation.HEEL_TOE, midCongaHz * 1.16f, 162f, 148f, 0.34f, 2.0f, 0.52f),
                "Vintage Timb" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.48f, 250f, 190f, 0.26f, 2.2f, 0.66f, toneHz = 9400f),
                "Cascara 70s" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.MUFFLED, highCongaHz * 1.66f, 118f, 210f, 0.18f, 1.0f, 0.74f, toneHz = 8800f),
                "Quinto Jazz" to makePatch(HandPercBody.CONGA, HandPercArticulation.OPEN, highCongaHz, 235f, 152f, 0.42f, 2.6f, 0.46f),
                "Conga HeelToe" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.04f, 190f, 118f, 0.46f, 1.8f, 0.44f),
                "Jazz Cowbell" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.SLAP, bellHiHz * 1.12f, 185f, 510f, 0.22f, 0.4f, 0.74f, toneHz = 9600f)
            )
            HandPercGenre.SON_JAROCHO_MEX -> listOf(
                "Quijada Buzz" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.SCRAPE, 1420f, 275f, 700f, 0.18f, 0f, 0.84f, 0.90f, 12200f),
                "Pandero Oct" to makePatch(HandPercBody.PANDEIRO_FRAME, HandPercArticulation.HEEL_TOE, midCongaHz * 1.12f, 155f, 145f, 0.34f, 2.2f, 0.76f, 0.86f, 10600f),
                "Zapateado Lo" to makePatch(HandPercBody.CAJON, HandPercArticulation.OPEN, lowCongaHz * 0.92f, 170f, 110f, 0.62f, 1.4f, 0.46f, toneHz = 4400f),
                "Zapateado Hi" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellLoHz * 1.38f, 82f, 460f, 0.42f, 0f, 0.82f, toneHz = 10400f),
                "Clave Jarocha" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.OPEN, bellHiHz * 1.80f, 76f, 640f, 0.44f, 0f, 0.76f, toneHz = 11400f),
                "Maraca Son" to makePatch(HandPercBody.SHAKER_GUIRO, HandPercArticulation.OPEN, 1260f, 125f, 650f, 0.14f, 0f, 0.68f, 0.84f, 11200f),
                "Campana Son" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz * 1.04f, 230f, 450f, 0.26f, 0.4f, 0.64f, toneHz = 10200f),
                "Bongo Son" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, highCongaHz * 1.14f, 165f, 155f, 0.30f, 2.4f, 0.56f)
            )
            else -> listOf(
                // REGGAETON_PERREO
                "Palito Clave" to makePatch(HandPercBody.CLAVE_WOOD, HandPercArticulation.SLAP, bellHiHz * 1.72f, 88f, 620f, 0.40f, 0f, 0.82f, toneHz = 11400f),
                "Campana Dembow" to makePatch(HandPercBody.CAMPANA_AGOGO, HandPercArticulation.OPEN, bellLoHz, 235f, 450f, 0.26f, 0.4f, 0.72f, toneHz = 10800f),
                "Timbale Snap" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.SLAP, highCongaHz * 1.52f, 170f, 195f, 0.24f, 2.2f, 0.90f, toneHz = 11600f),
                "Timbale Roll" to makePatch(HandPercBody.TIMBALE, HandPercArticulation.OPEN, highCongaHz * 1.38f, 255f, 185f, 0.26f, 2.0f, 0.72f, toneHz = 11000f),
                "Quinto Slap" to makePatch(HandPercBody.CONGA, HandPercArticulation.SLAP, highCongaHz * 1.12f, 160f, 152f, 0.34f, 3.2f, 0.90f, toneHz = 9600f),
                "Bongo Perreo" to makePatch(HandPercBody.BONGO, HandPercArticulation.OPEN, midCongaHz * 1.18f, 180f, 150f, 0.32f, 2.4f, 0.52f),
                "Heel-Toe Conga" to makePatch(HandPercBody.CONGA, HandPercArticulation.HEEL_TOE, lowCongaHz * 1.05f, 185f, 120f, 0.44f, 1.8f, 0.48f),
                "Sub Tumba" to makePatch(HandPercBody.SURDO_TAMBORA, HandPercArticulation.OPEN, rootBassHz * 1.15f, 290f, rootBassHz, 0.62f, 3.0f, 0.40f, toneHz = 3400f)
            )
        }
        extras.forEachIndexed { idx, (label, patch) ->
            pads.add(KitPad(8 + idx, label, ShortArray(0), percPatch = patch))
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            val original = checkNotNull(pad.percPatch)
            val patch = if (referenceVoicing) LatReferenceVoicing.forPad(pad.name, original, ::fitScaleHz) else original
            finish(pad, patch)
        }
        val activeCount = pads.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
        checked()
        return result
    }
}
