package com.dedanche.sp404companion.core.audio

import kotlin.math.*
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
 * 11 distinct sound-design genres (+ ANY wildcard) for the Spectral Additive Engine.
 */
enum class AdditiveDrumGenre(
    val label: String,
    val shortLabel: String,
    val tagline: String = ""
) {
    ANY("Any Additive Genre (Wildcard)", "Any ADD", "Picks a fresh spectral additive genre on each roll"),
    CRYSTAL_GLASS("Crystal Glass & Ice", "Glass", "Pure harmonic partials, shimmering glass hits & bright hats"),
    METALLIC_GONG("Metallic Gong & Bronze", "Gong", "Stretched inharmonic partials, bronze resonance & dark chimes"),
    LASER_SPECTRAL("Laser & Spectral Zap", "Laser", "Ultra-fast harmonic chirp kicks, laser zaps & comb hats"),
    DRILL_BELL_DARK("Dark Drill Spectral Bell", "Drill Bell", "Minor inharmonic drill bells, sub-harmonic kicks & crisp snares"),
    DANCEHALL_90S("90s Dancehall Formant / Zap", "90s Dancehall", "Formant-swept yard sirens, hollow organ sub kicks & crisp 12-bit rims"),
    DUB_CHORD_PARTIAL("Dub Spectral Perc", "Dub Perc", "Formant-swept additive dub hits, warm rims & deep sub kicks"),
    IDM_PARTIAL_GLITCH("IDM Partial Glitch", "IDM Spec", "Extreme spectral stretch, comb-phased transients & micro-perc"),
    HOLLOW_CHIME("Hollow Odd-Harmonic Chime", "Hollow", "Odd-harmonic woody chimes, hollow clacks & tight claps"),
    WAREHOUSE_CLANK("Warehouse Steel Clank", "Clank", "Wavefolded spectral steel, industrial kicks & comb clangs"),
    AMBIENT_SHIMMER("Ambient Harmonic Shimmer", "Shimmer", "Unison-detuned crystalline tails, slow partials & airy clicks"),
    SYNTH_ORGAN_BASS("Harmonic Organ & Sub", "Organ Sub", "Drawbar-stacked sub kicks, organ percussion & mallet hits")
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
    private const val SAMPLE_RATE = 48000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_PARTIALS = 24

    // True minor-third bronze church / drill bell eigenmodes (Prime, Minor-3rd Tierce, 5th Quint, Nominal...)
    private val BELL_CHURCH_RATIOS = doubleArrayOf(
        1.000, 1.189, 1.498, 2.000, 2.515, 2.997,
        3.556, 4.000, 4.756, 5.404, 6.082, 6.784
    )

    // Chladni circular bronze plate eigenmodes for cymbals, hi-hats, and temple gongs
    private val PLATE_CYMBAL_RATIOS = doubleArrayOf(
        1.000, 1.342, 1.665, 2.138, 2.511, 2.936,
        3.412, 3.889, 4.462, 5.091, 5.784, 6.492
    )

    // 2D Circular Bessel membrane eigenmodes normalized to J01 for drum shells
    private val BESSEL_DRUM_RATIOS = doubleArrayOf(
        1.000, 1.593, 2.135, 2.295, 2.652, 2.917,
        3.155, 3.599, 4.059, 4.601, 5.136, 5.654
    )

    // Euler–Bernoulli free-free wooden bar eigenmodes for hollow chimes / marimba blocks
    private val WOOD_BAR_RATIOS = doubleArrayOf(
        1.000, 2.756, 5.404, 8.933, 13.344, 18.637
    )

    // Hammond drawbar harmonic emphasis for HARMONIC_ORGAN
    private val DRAWBAR_WEIGHTS = doubleArrayOf(
        1.00, 0.78, 0.64, 0.56, 0.38, 0.44, 0.24, 0.36
    )

    private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
        (if (isFinite()) this else fallback).coerceIn(min, max)

    fun resolveGenre(genre: AdditiveDrumGenre, random: Random = Random.Default): AdditiveDrumGenre {
        if (genre != AdditiveDrumGenre.ANY) return genre
        val candidates = AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY }
        return candidates[random.nextInt(candidates.size)]
    }

    /**
     * Renders an [AdditiveDrumPatch] at adaptive 2x/4x rate and decimates to 48 kHz mono 16-bit PCM.
     */
    fun render(patch: AdditiveDrumPatch, velocity: Int = 127, checkCancelled: () -> Unit = {}): ShortArray {
        val checked = additiveCancellation(checkCancelled)
        checked()
        if (velocity <= 0 || !patch.level.isFinite() || patch.level <= 0f) {
            checked()
            return ShortArray(SAMPLE_RATE / 10)
        }
        return AdditiveSession(patch, velocity, checked).execute()
    }

    private class AdditiveSession(
        private val patch: AdditiveDrumPatch,
        velocity: Int,
        private val checked: () -> Unit
    ) {
        val rng = FastAudioRng(patch.seed.toLong() xor 0x6A09E667F3BCC909L)
        val noiseRng = FastAudioRng(patch.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val clapRng = FastAudioRng(patch.seed.toLong() xor 0x13198A2E03707344L)
        val baseHz = patch.fundamentalHz.bounded(140f, 28f, 8000f).toDouble()
        val decaySec = patch.decayMs.bounded(260f, 25f, 1800f) / 1000.0
        val partialCount = patch.partialCount.coerceIn(4, MAX_PARTIALS)
        val stretch = patch.harmonicStretch.bounded(0f, -0.35f, 1.5f).toDouble()
        val oddEven = patch.oddEvenBalance.bounded(0f, -1f, 1f).toDouble()
        val rawTilt = patch.spectralTilt.bounded(0.55f, 0f, 1f).toDouble()
        val highDecayExp = patch.highPartialDecayExp.bounded(1.35f, 0.2f, 4.0f).toDouble()
        val formantCenter = patch.formantCenter.bounded(4f, 1f, 20f).toDouble()
        val formantDepth = patch.formantDepth.bounded(0f, 0f, 1f).toDouble()
        val formantSweep = patch.formantSweep.bounded(0f, -12f, 12f).toDouble()
        val combRate = patch.combRate.bounded(0f, 0f, 8f).toDouble()
        val combDepth = patch.combDepth.bounded(0f, 0f, 1f).toDouble()
        val shiftHz = patch.spectralShiftHz.bounded(0f, -350f, 700f).toDouble()
        val pitchSweepSemi = patch.pitchSweepSemi.bounded(0f, -24f, 48f).toDouble()
        val pitchDecaySec = patch.pitchDecayMs.bounded(25f, 2f, 400f) / 1000.0
        val noiseMix = patch.noiseMix.bounded(0.1f, 0f, 1f).toDouble()
        val noiseDecaySec = patch.noiseDecayMs.bounded(45f, 5f, 900f) / 1000.0
        val noiseHpHz = patch.noiseHpHz.bounded(1800f, 200f, 14000f).toDouble()
        val bloomMs = patch.partialBloomMs.bounded(0f, 0f, 180f).toDouble()
        val explicitCoupling = patch.phaseCoupling.bounded(0f, 0f, 1f).toDouble()
        val malletHardness = patch.malletHardness.bounded(0.55f, 0f, 1f).toDouble()

        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velGain = 0.28 + 0.72 * dynamic.pow(1.25)
        // Velocity brightens upper partials, hardens mallet impact, and opens the tone filter
        val tilt = (rawTilt * (0.62 + 0.38 * dynamic)).coerceIn(0.0, 1.0)
        val effMalletHardness = (malletHardness * (0.68 + 0.32 * dynamic)).coerceIn(0.05, 1.0)
        val baseCutoffHz = patch.toneHz.bounded(12000f, 400f, 18500f).toDouble() * (0.72 + 0.28 * dynamic)
        val resonanceQ = patch.resonance.bounded(1f, 0.5f, 8f).toDouble()
        val drive = patch.drive.bounded(0.15f, 0f, 1f).toDouble()
        val attackSec = (patch.attackMs.bounded(0.8f, 0.2f, 40f) / 1000.0) * (1.0 + (1.0 - dynamic) * 1.1)
        val level = patch.level.bounded(0.88f, 0f, 1f).toDouble()

        val transientPunch = patch.transientPunch.bounded(0.15f, -1f, 1f)
        val oversampleShift = if (patch.driveCharacter == DriveCharacter.WAVEFOLD && drive > 0.30) 2 else 1
        val oversample = 1 shl oversampleShift
        val renderRate = SAMPLE_RATE * oversample
        val invRenderRate = 1.0 / renderRate
        val controlInterval = renderRate / 1500 // 64 or 128 internal samples
        val invControlInterval = 1.0 / controlInterval
        val noiseActive = noiseMix > 0.0
        val bellTau = if (patch.articulation == VoiceArticulation.RIDE) (decaySec * 0.55).coerceIn(0.10, 0.28) else 0.0
        val tailDecay = maxOf(decaySec + bloomMs * 0.001, if (noiseActive) noiseDecaySec else 0.0, bellTau)
        val tail = PercussionRenderTail(
            rate = SAMPLE_RATE,
            decaySeconds = tailDecay,
            lastStrikeSeconds = if (patch.voice == DrumVoice.CLAP) 0.036 else 0.0,
            maximumSeconds = 18.0
        )
        val pcm = ShortArray(tail.maxFrames)
        var frames = tail.maxFrames

        // Voice acoustics classification
        val isLowGong = patch.voice == DrumVoice.CYMBAL &&
            patch.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC && baseHz < 320.0
        val isHatOrCymbal = (patch.voice == DrumVoice.CLOSED_HAT ||
            patch.voice == DrumVoice.OPEN_HAT || patch.voice == DrumVoice.CYMBAL) && !isLowGong
        val isBellRole = patch.voice == DrumVoice.COWBELL ||
            (patch.voice == DrumVoice.PERC && patch.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC)
        val isDrumShell = patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM ||
            patch.voice == DrumVoice.SNARE || patch.voice == DrumVoice.CLAP

        // Effective nonlinear gong/cymbal bloom and metallic cross-mode phase coupling
        val effBloomSec = bloomMs * 0.001
        val effPhaseCoupling = explicitCoupling.coerceIn(0.0, 1.0)

        // Precompute per-partial frequencies, spectral weights, bloom/decay steps, and drift LFOs
        val partialBaseInc = DoubleArray(partialCount)
        val partialShiftInc = DoubleArray(partialCount)
        val partialAmp = DoubleArray(partialCount)
        val partialDecayStep = DoubleArray(partialCount)
        val partialEnv = DoubleArray(partialCount) { 1.0 }
        val partialBloomState = DoubleArray(partialCount) { 0.0 }
        val partialBloomStep = DoubleArray(partialCount) { 0.0 }
        val partialBloomDepth = DoubleArray(partialCount) { 0.0 }
        val partialPhase = DoubleArray(partialCount)
        val partialCombGain = DoubleArray(partialCount) { 1.0 }
        val partialFormantGain = DoubleArray(partialCount) { 1.0 }
        val partialCombStep = DoubleArray(partialCount)
        val partialFormantStep = DoubleArray(partialCount)
        val partialProtected = BooleanArray(partialCount)
        val partialSpecHarm = DoubleArray(partialCount)
        val partialLogFreq = DoubleArray(partialCount)
        val partialDispersion = DoubleArray(partialCount)
        val partialDriftPhase = DoubleArray(partialCount)
        val partialDriftInc = DoubleArray(partialCount)
        val partialDriftDepth = DoubleArray(partialCount)

        val formantWidth = 1.45 + tilt * 2.65
        val effFormantMix = formantDepth
        val sweepFormantActive = formantSweep != 0.0 && effFormantMix > 0.0
        var activeCount = 0
        var energySumSq = 0.0
        val initialPitchRatio = AdditivePitchRatio.at(pitchSweepSemi)
        val strikePos = (0.14 + (1.0 - effMalletHardness) * 0.28).coerceIn(0.10, 0.45)

        private fun evalDualFormant(specHarm: Double, center: Double): Double {
            val d1 = (specHarm - center) / formantWidth
            val peak1 = exp(-0.5 * d1 * d1)
            val center2 = (center * 2.15 + 1.4).coerceAtMost(22.0)
            val d2 = (specHarm - center2) / (formantWidth * 1.15)
            val peak2 = 0.78 * exp(-0.5 * d2 * d2)
            val combinedPeak = maxOf(peak1, peak2)
            return (1.0 - effFormantMix * 0.58) + effFormantMix * 1.68 * combinedPeak
        }

        init {
        for (p in 0 until partialCount) {
            checked()
            // Fixed draws per candidate keep surviving partials deterministic when another is pruned.
            val ratioJitter = rng.nextSignedDouble()
            val initialPhase = rng.nextUnitDouble()
            val driftInit = rng.nextUnitDouble()
            val harmonicNum = p + 1
            val specIdx = if (patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK) (p / 2) else p
            val specHarm = specIdx + 1

            val rawRatio = when (patch.spectralMode) {
                AdditiveSpectralMode.HARMONIC_ORGAN -> harmonicNum.toDouble()
                AdditiveSpectralMode.ODD_HOLLOW_SQUARE -> {
                    if (stretch > 0.06 && (patch.voice == DrumVoice.PERC || patch.voice == DrumVoice.RIMSHOT)) {
                        // Blend odd clarinet pipe harmonics with Euler-Bernoulli wooden bar eigenmodes
                        val barIdx = p / 2
                        val barR = if (barIdx < WOOD_BAR_RATIOS.size) WOOD_BAR_RATIOS[barIdx] else 18.6 + (barIdx - 5) * 5.8
                        val oddR = harmonicNum.toDouble()
                        val barBlend = ((stretch - 0.06) / 0.45).coerceIn(0.0, 0.75)
                        if ((p and 1) == 0) oddR * (1.0 - barBlend) + barR * barBlend else oddR
                    } else {
                        harmonicNum.toDouble()
                    }
                }
                AdditiveSpectralMode.METALLIC_INHARMONIC -> {
                    val table = when {
                        isHatOrCymbal || isLowGong || patch.voice == DrumVoice.SHAKER -> PLATE_CYMBAL_RATIOS
                        isBellRole -> BELL_CHURCH_RATIOS
                        isDrumShell -> BESSEL_DRUM_RATIOS
                        else -> PLATE_CYMBAL_RATIOS
                    }
                    val baseR = if (p < table.size) table[p] else table.last() + (p - table.lastIndex) * (if (isBellRole) 0.78 else 0.72)
                    // Micro-detuned ombak beating on plate/gong modes; lathed bell tuning on Prime/Tierce/Quint/Nominal
                    val jitterScale = when {
                        isBellRole && p <= 3 -> 0.0016
                        isBellRole -> 0.008
                        else -> 0.016
                    }
                    val jitter = if (p == 0) 1.0 else 1.0 + ratioJitter * jitterScale
                    baseR * jitter
                }
                AdditiveSpectralMode.FORMANT_RESONANT -> {
                    if (p == 0 || patch.voice == DrumVoice.KICK) harmonicNum.toDouble()
                    else harmonicNum.toDouble() * (1.0 + ratioJitter * 0.004)
                }
                AdditiveSpectralMode.COMB_PHASER -> {
                    val beatOffset = if (p == 0) 0.0 else (if ((p and 1) == 0) 0.0048 else -0.0048)
                    harmonicNum.toDouble() * (1.0 + beatOffset)
                }
                AdditiveSpectralMode.CLUSTER_STACK -> {
                    if (p == 0) 1.0 else {
                        val octHarm = (p / 2) + 1
                        val detune = if ((p and 1) == 1) (0.0055 + 0.013 * combDepth) else -(0.0040 + 0.0085 * combDepth)
                        octHarm.toDouble() * (1.0 + detune)
                    }
                }
            }

            // Stretch partials above fundamental while preserving partial 0 pitch integrity;
            // blend stiff-bar Chladni dispersion on positive stretch for organic bell/wood partials.
            val stretchedRatio = if (p == 0 || rawRatio <= 1.0) {
                rawRatio
            } else if (stretch > 0.0) {
                val chladni = rawRatio * sqrt(1.0 + stretch * 0.015 * specIdx * specIdx)
                val powStretch = rawRatio.pow((1.0 + stretch * 0.40).coerceIn(1.0, 2.0))
                powStretch * 0.62 + chladni * 0.38
            } else {
                rawRatio.pow((1.0 + stretch * 0.55).coerceIn(0.45, 1.0))
            }

            // Keep kick/tom/bass fundamental strictly anchored without spectral frequency shift
            val anchorFund = patch.voice == DrumVoice.KICK || patch.voice == DrumVoice.TOM || baseHz < 120.0
            val pShift = if ((p == 0 || (patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK && specIdx == 0)) && anchorFund) {
                0.0
            } else {
                shiftHz * (1.0 + specIdx * 0.08)
            }
            val nominalHz = baseHz * stretchedRatio + pShift
            val dispersion = if ((specIdx == 0 && anchorFund) || patch.voice == DrumVoice.KICK) 0.0 else specIdx * 0.0024
            // Retain any partial that can enter the audible range during either sweep direction.
            val lowHz = baseHz * stretchedRatio * minOf(1.0, initialPitchRatio) + pShift
            val highHz = baseHz * stretchedRatio * maxOf(1.0, initialPitchRatio) * (1.0 + dispersion) + pShift
            if (lowHz >= 19700.0 || highHz <= -19700.0 || (lowHz >= -22.0 && highHz <= 22.0)) continue

            // Spectral tilt, strike-position spatial weighting & mode-specific harmonic contour
            val tiltPower = 1.42 - tilt * 1.12
            var weight = 1.0 / (1.0 + specIdx).toDouble().pow(tiltPower)

            if (patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN && specIdx < DRAWBAR_WEIGHTS.size) {
                weight *= (0.55 + 0.55 * DRAWBAR_WEIGHTS[specIdx])
            }
            // Subtle strike-position spatial weighting for organic struck-body nulls (never suppresses fundamental)
            if (specIdx >= 1 && !isHatOrCymbal && patch.voice != DrumVoice.KICK) {
                val spatial = 0.62 + 0.38 * abs(sin(PI * strikePos * (specIdx + 1)))
                weight *= spatial
            }

            val isEven = (specHarm and 1) == 0
            weight *= when (patch.spectralMode) {
                AdditiveSpectralMode.ODD_HOLLOW_SQUARE -> {
                    if (isEven) 0.11 + oddEven * (if (oddEven < 0.0) 0.09 else 0.55) else 1.16 - oddEven * 0.25
                }
                else -> {
                    if (isEven) (1.0 + oddEven * 0.85).coerceIn(0.04, 1.85)
                    else (1.0 - oddEven * 0.50).coerceIn(0.15, 1.65)
                }
            }

            // Hat / Cymbal voice shaping naturally attenuates the fundamental so upper shimmer dominates
            if (isHatOrCymbal) {
                if (specIdx < 2) weight *= 0.20
                else weight *= 1.28
            } else if (patch.voice == DrumVoice.KICK && specIdx == 0) {
                weight *= 1.48
            } else if (specIdx >= 4) {
                weight *= (0.48 + 0.72 * effMalletHardness)
            }

            if (weight <= 1e-4) continue

            partialBaseInc[activeCount] = (baseHz * stretchedRatio) / renderRate
            partialShiftInc[activeCount] = pShift / renderRate
            partialAmp[activeCount] = weight
            partialSpecHarm[activeCount] = specHarm.toDouble()
            partialLogFreq[activeCount] = ln((abs(nominalHz) / 40.0).coerceAtLeast(1.0))
            partialDispersion[activeCount] = dispersion
            partialProtected[activeCount] = specIdx == 0 && anchorFund
            if (effFormantMix > 0.0) {
                partialFormantGain[activeCount] = evalDualFormant(specHarm.toDouble(), formantCenter)
            }
            val referenceWeight = weight * partialFormantGain[activeCount]
            energySumSq += referenceWeight * referenceWeight

            // Individual partial decay rate + optional nonlinear gong/cymbal bloom rise
            val pTau = (decaySec / (1.0 + specIdx * 0.19 * highDecayExp)).coerceAtLeast(0.0025)
            partialDecayStep[activeCount] = exp(-1.0 / (renderRate * pTau))
            if (effBloomSec > 0.0 && specIdx >= 1) {
                val bloomTau = (effBloomSec * (0.18 + 0.82 * (specIdx.toDouble() / maxOf(1, partialCount - 1)))).coerceAtLeast(0.0015)
                partialBloomState[activeCount] = 1.0
                partialBloomStep[activeCount] = exp(-1.0 / (renderRate * bloomTau))
                partialBloomDepth[activeCount] = (0.38 + 0.52 * min(1.0, specIdx / 5.0)).coerceIn(0.0, 0.90)
            }

            // Organic thermal chorus drift LFOs on CLUSTER_STACK / AMBIENT_SHIMMER / gong tails
            val driftHz = 0.55 + (p % 7) * 0.34
            partialDriftPhase[activeCount] = driftInit
            partialDriftInc[activeCount] = driftHz / renderRate
            partialDriftDepth[activeCount] = when {
                specIdx == 0 && anchorFund -> 0.0
                patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK -> 0.0024 + 0.0036 * combDepth
                isLowGong -> 0.0016
                else -> 0.0
            }

            // Keep sub/kick harmonic phases aligned for clean transient punch without phase-smear hash
            val phaseZeroed = (patch.voice == DrumVoice.KICK && patch.spectralMode != AdditiveSpectralMode.METALLIC_INHARMONIC && p < 6) ||
                (p == 0 && (patch.voice == DrumVoice.TOM || baseHz < 160.0))
            partialPhase[activeCount] = if (phaseZeroed) 0.0 else initialPhase
            activeCount++
        }

        // Normalize spectral bank power with headroom for harmonic phase alignment & formant peak boost
        val normScale = if (energySumSq > 1e-6) 0.56 / sqrt(energySumSq) else 0.56
        for (p in 0 until activeCount) {
            partialAmp[p] *= normScale
        }
        }

        // Acoustic Mallet / Beater Strike Exciter (Hertzian contact impulse + felt/wood/glass chatter)
        val useMalletExciter = !isHatOrCymbal && patch.voice != DrumVoice.SHAKER
        val malletCenterHz = ((380.0 + effMalletHardness * effMalletHardness * 5600.0) * (0.80 + 0.20 * dynamic)).coerceIn(320.0, 9500.0)
        val malletSvf = if (useMalletExciter) ResonantSvf(malletCenterHz, 1.45 + 1.55 * effMalletHardness, renderRate) else null
        val malletTau = (0.0075 - effMalletHardness * 0.0052).coerceIn(0.0018, 0.008)
        val malletDecayStep = exp(-1.0 / (renderRate * malletTau))
        var malletEnv = if (useMalletExciter) 1.0 else 0.0
        val contactDurSec = (0.0024 - effMalletHardness * 0.0019).coerceIn(0.00045, 0.0025)
        val invContactDurSec = 1.0 / contactDurSec
        val malletGain = when (patch.voice) {
            DrumVoice.KICK -> 0.14 + 0.16 * effMalletHardness
            DrumVoice.RIMSHOT -> 0.24 + 0.22 * effMalletHardness
            DrumVoice.COWBELL, DrumVoice.PERC -> 0.08 + 0.30 * effMalletHardness
            else -> 0.10 + 0.12 * effMalletHardness
        } * (0.65 + 0.35 * transientPunch).coerceIn(0.20, 1.0)

        // Role-aware Helmholtz Shell/Wood Cavity + 3-Tap Micro-Reflection Halo (bypassed on KICK/sub)
        val useCavityRes = !isHatOrCymbal && patch.voice != DrumVoice.KICK && baseHz >= 110.0 &&
            (patch.spectralMode == AdditiveSpectralMode.ODD_HOLLOW_SQUARE || patch.voice == DrumVoice.TOM || patch.voice == DrumVoice.SNARE)
        val cavitySvf = if (useCavityRes) ResonantSvf((baseHz * 1.48).coerceIn(130.0, 2200.0), 2.4, renderRate) else null
        val useMicroHalo = patch.voice != DrumVoice.KICK && baseHz >= 110.0 &&
            (isLowGong || isHatOrCymbal || isBellRole || patch.spectralMode == AdditiveSpectralMode.CLUSTER_STACK || patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN)
        val haloTap1 = (0.0027 * renderRate).roundToInt().coerceAtLeast(16)
        val haloTap2 = (0.0049 * renderRate).roundToInt().coerceAtLeast(haloTap1 + 8)
        val haloTap3 = (0.0083 * renderRate).roundToInt().coerceAtLeast(haloTap2 + 8)
        val haloBuf = if (useMicroHalo) DoubleArray(haloTap3 + 8) else DoubleArray(0)
        var haloIdx = 0
        var haloLp = 0.0
        val haloLpAlpha = 1.0 - exp(-TWO_PI * 6500.0 / renderRate)

        // Hammond 3rd-harmonic percussion ping (HARMONIC_ORGAN) + Gong boss-buckle pitch glide
        val useOrganPerc = patch.spectralMode == AdditiveSpectralMode.HARMONIC_ORGAN && !isHatOrCymbal && patch.voice != DrumVoice.KICK
        var organPercEnv = if (useOrganPerc) 1.0 else 0.0
        val organPercDecay = exp(-1.0 / (renderRate * 0.024))
        val gongGlideSign = if ((patch.seed and 1) == 0) -1.0 else 1.0
        var gongGlideEnv = if (isLowGong) 1.0 else 0.0
        val gongGlideDecay = exp(-1.0 / (renderRate * 0.085))
        val cymbalAirHpf = if (isHatOrCymbal) ResonantSvf(7200.0, 0.95, renderRate) else null

        // Noise / Sympathetic Snare-Wire Transient Exciter setup
        val hatHpf = if (isHatOrCymbal) {
            ResonantSvf(if (patch.voice == DrumVoice.CYMBAL) 1800.0 else 3200.0, 0.75, renderRate)
        } else null
        val useSnareWire = noiseActive && (patch.voice == DrumVoice.SNARE || patch.voice == DrumVoice.CLAP || patch.voice == DrumVoice.RIMSHOT)
        val snareWireHpf = if (useSnareWire) ResonantSvf(5400.0, 1.15, renderRate) else null
        val noiseDecayStep = exp(-1.0 / (renderRate * noiseDecaySec.coerceAtLeast(0.002)))
        var noiseEnv = 1.0
        val noiseHpAlpha = 1.0 - exp(-TWO_PI * noiseHpHz / renderRate)
        val noiseUpperLpAlpha = 1.0 - exp(-TWO_PI * (if (isHatOrCymbal) 13200.0 else 10800.0) / renderRate)
        var noiseLpState = 0.0
        var noiseUpperLpState = 0.0
        val noiseBaseCutoff = (noiseHpHz * 1.45).coerceIn(600.0, 14000.0)
        val noiseFormantMix = if (isHatOrCymbal) 0.0 else effFormantMix
        private fun noiseCutoff(center: Double): Double {
            val target = (baseHz * center).coerceIn(max(600.0, noiseHpHz * 1.15).coerceAtMost(14000.0), 14000.0)
            return noiseBaseCutoff + (target - noiseBaseCutoff) * noiseFormantMix
        }
        var lastNoiseCutoff = noiseCutoff(formantCenter)
        val noiseBandFilter = if (noiseActive) ResonantSvf(
            cutoffHz = lastNoiseCutoff,
            resonanceQ = if (patch.voice == DrumVoice.CLAP) 1.45 else 0.85 + 1.30 * noiseFormantMix,
            sampleRate = renderRate
        ) else null

        // Pitch envelope setup
        val pitchDecayStep = exp(-1.0 / (renderRate * pitchDecaySec.coerceAtLeast(0.002)))
        var pitchEnv = if (pitchSweepSemi != 0.0) 1.0 else 0.0
        var bodyEnv = 1.0
        val bodyDecayStep = exp(-1.0 / (renderRate * decaySec))
        var cachedPitchRatio = 1.0

        // Clap multi-tap burst offsets in samples with seeded micro-timing jitter
        val isClap = patch.voice == DrumVoice.CLAP
        val tap1 = ((0.011 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(1)
        val tap2 = ((0.022 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(tap1 + 1)
        val tap3 = ((0.032 + clapRng.nextSignedDouble() * 0.0015) * renderRate).roundToInt().coerceAtLeast(tap2 + 1)

        val clapScale = (noiseDecaySec / 0.14).coerceIn(0.35, 2.0)
        val clapSteps = doubleArrayOf(0.0032 * clapScale, 0.0034 * clapScale, 0.0038 * clapScale, noiseDecaySec)
            .map { exp(-1.0 / (renderRate * it)) }.toDoubleArray()
        var clapSegment = 0

        // Main resonant filter and spectral gains
        val svf = ResonantSvf(baseCutoffHz, resonanceQ, renderRate)
        val subProtect = (patch.voice == DrumVoice.KICK || baseHz < 110.0) && !isHatOrCymbal
        val postChain = PostChainProcessor(
            drive = drive,
            driveCharacter = patch.driveCharacter,
            vintageMode = patch.vintageMode,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = subProtect,
            applyVintageQuantize = true
        )
        val voiceRefinement = VoiceRefinement(patch.voice, patch.articulation, patch.seed, renderRate, decaySec)
        var lastCutoff = baseCutoffHz

        var combPhase = 0.0
        val combPhaseInc = combRate * invRenderRate
        val combActive = combDepth > 0.0
        val combDepthEff = if (patch.spectralMode == AdditiveSpectralMode.COMB_PHASER) combDepth else combDepth * 0.72
        private val combLogFreqScale = 2.55 / TWO_PI
        private fun evalCombGain(logFreq: Double, ph: Double): Double {
            val c = 0.5 + 0.5 * SynthAudioCommon.fastCosNorm(logFreq * combLogFreqScale + ph)
            val notch = c * c // Deep liquid phaser notch with resonant crest emphasis
            return (1.0 - combDepthEff) + combDepthEff * 1.24 * notch
        }
        init {
            if (combActive) {
                for (p in 0 until activeCount) {
                    partialCombGain[p] = if (partialProtected[p]) 1.0 else evalCombGain(partialLogFreq[p], combPhase)
                }
            }
        }

        val strikeDecayStep = exp(-1.0 / (0.0055 * renderRate))
        var strikeEnv = 1.0
        val earlyStrikeScale = 0.06 + effMalletHardness * 0.44 + transientPunch.coerceAtLeast(0f) * 0.22
        val headroomScale = 0.70 / (1.0 + maxOf(0.0, transientPunch.toDouble()) * 0.45)
        val partialCachedInc = DoubleArray(activeCount)
        val partialCachedGain = DoubleArray(activeCount)
        val partialNyquist = DoubleArray(activeCount)
        val partialCouplingGuard = DoubleArray(activeCount)
        val partialCanReturn = BooleanArray(activeCount)
        val partialModSrc = IntArray(activeCount) { if (it < 3) 0 else (it % 3) }
        val partialCouplingScale = DoubleArray(activeCount) { p ->
            if (p >= 2) effPhaseCoupling * 0.068 * min(1.0, p * 0.16) else 0.0
        }
        val lowModeOut = DoubleArray(3)
        val lowModeFreq = DoubleArray(3)
        var livePartials = activeCount
        val pitchUpdateMask = 7 // Smooth 12 kHz control rate for pitch sweeps & gong glide
        val noiseDrainReset = (0.032 * renderRate).roundToInt()
        var noiseDrainLeft = if (noiseActive) noiseDrainReset else 0
        var modulationCanReturn = false

        fun execute(): ShortArray {
            val totalTicks = tail.maxFrames * oversample
            for (i in 0 until totalTicks) {
                if ((i and 2047) == 0) checked()
                val t = i * invRenderRate
                if ((i and pitchUpdateMask) == 0) updatePitchControl()
                if ((i and (controlInterval - 1)) == 0) updateSpectralControl()

                val additiveSum = stepPartials()
                val filtered = stepExciterNoiseAndFilter(i, t, additiveSum)

                val pitchInstHz = (baseHz * cachedPitchRatio).coerceIn(24.0, 12000.0)
                val attackGain = if (t < attackSec) 0.5 * (1.0 - cos(PI * (t / attackSec))) else 1.0
                val frame = i ushr oversampleShift
                val tailRelease = tail.fade(frame)
                val punch = SynthAudioCommon.transientMultiplier(t, transientPunch, 0.014, 0f)
                val totalGain = attackGain * tailRelease * level * velGain * punch

                if (postChain.step(i, voiceRefinement.process(filtered, t, pitchInstHz) * headroomScale, totalGain)) {
                    val limited = postChain.outputSample
                    pcm[frame] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(frame, pcm[frame]) && !modulationCanReturn) {
                        frames = frame + 1
                        break
                    }
                }

                pitchEnv *= pitchDecayStep
                bodyEnv *= bodyDecayStep
                strikeEnv *= strikeDecayStep
                organPercEnv *= organPercDecay
                gongGlideEnv *= gongGlideDecay
                if (combActive && combRate > 0.0) {
                    combPhase += combPhaseInc
                    if (combPhase >= 1.0) combPhase -= 1.0
                }
            }

            val result = tail.finish(pcm, frames)
            checked()
            return result
        }

        private fun updatePitchControl() {
            val nonlinearSemi = when {
                isLowGong -> gongGlideSign * 0.56 * gongGlideEnv
                isDrumShell && patch.voice != DrumVoice.KICK -> 0.38 * bodyEnv * bodyEnv * dynamic
                else -> 0.0
            }
            cachedPitchRatio = AdditivePitchRatio.at(pitchSweepSemi * pitchEnv + nonlinearSemi)
            while (livePartials > 0 && partialEnv[livePartials - 1] <= 1e-5) livePartials--
            val hasStrike = strikeEnv > 1e-4
            val hasSweep = pitchEnv > 1e-4 && pitchSweepSemi != 0.0
            for (p in 0 until livePartials) {
                if (partialEnv[p] <= 1e-5) continue
                val disp = if (hasStrike) (1.0 + partialDispersion[p] * strikeEnv) else 1.0
                val driftMult = if (partialDriftDepth[p] > 0.0) {
                    partialDriftPhase[p] += partialDriftInc[p] * (pitchUpdateMask + 1)
                    if (partialDriftPhase[p] >= 1.0) partialDriftPhase[p] -= floor(partialDriftPhase[p])
                    1.0 + partialDriftDepth[p] * SynthAudioCommon.fastSinNorm(partialDriftPhase[p])
                } else 1.0
                val incRaw = partialBaseInc[p] * cachedPitchRatio * disp * driftMult + partialShiftInc[p]
                partialCachedInc[p] = incRaw
                val frequency = abs(incRaw) * renderRate
                val nyquistSoft = ((19700.0 - frequency) * (1.0 / 3400.0)).coerceIn(0.0, 1.0) *
                    ((frequency - 22.0) * 0.125).coerceIn(0.0, 1.0)
                partialNyquist[p] = nyquistSoft
                if (p < 3) lowModeFreq[p] = frequency
                if (effPhaseCoupling > 0.0 && p >= 2) {
                    val modHz = lowModeFreq[partialModSrc[p]]
                    val carsonGuard = ((19700.0 - frequency - 2.0 * modHz) * (1.0 / 3400.0)).coerceIn(0.0, 1.0)
                    partialCouplingGuard[p] = partialCouplingScale[p] * nyquistSoft * carsonGuard
                }
                partialCanReturn[p] = hasSweep && nyquistSoft < 1.0
                val strikeBloom = if (partialSpecHarm[p] == 1.0 || !hasStrike) 1.0 else (1.0 + strikeEnv * earlyStrikeScale * min(1.0, p * 0.14))
                val organPing = if (useOrganPerc && p == 2 && organPercEnv > 1e-4) (1.0 + 0.55 * organPercEnv) else 1.0
                partialCachedGain[p] = partialAmp[p] * nyquistSoft * strikeBloom * organPing
            }
        }

        private fun updateSpectralControl() {
            if (combActive) {
                for (p in 0 until livePartials) {
                    if (partialEnv[p] <= 1e-5 || partialProtected[p]) continue
                    val target = evalCombGain(partialLogFreq[p], combPhase)
                    partialCombStep[p] = (target - partialCombGain[p]) * invControlInterval
                }
            }
            if (sweepFormantActive) {
                val curFormant = (formantCenter + formantSweep * (1.0 - bodyEnv)).coerceIn(1.0, 20.0)
                if (noiseBandFilter != null && noiseFormantMix > 0.0) {
                    val targetNoiseCutoff = noiseCutoff(curFormant)
                    if (abs(targetNoiseCutoff - lastNoiseCutoff) > 4.0) {
                        noiseBandFilter.setCutoff(targetNoiseCutoff)
                        lastNoiseCutoff = targetNoiseCutoff
                    }
                }
                for (p in 0 until livePartials) {
                    if (partialEnv[p] <= 1e-5) continue
                    val target = evalDualFormant(partialSpecHarm[p], curFormant)
                    partialFormantStep[p] = (target - partialFormantGain[p]) * invControlInterval
                }
            }
            val envCutoff = if (isHatOrCymbal) baseCutoffHz.coerceIn(400.0, 18500.0)
            else (baseCutoffHz * (0.45 + 0.55 * bodyEnv.coerceAtLeast(0.05))).coerceIn(220.0, 18500.0)
            if (abs(envCutoff - lastCutoff) > 4.0) {
                svf.setCutoff(envCutoff)
                lastCutoff = envCutoff
            }
        }

        private fun stepPartials(): Double {
            var additiveSum = 0.0
            modulationCanReturn = false
            for (p in 0 until livePartials) {
                val env = partialEnv[p]
                if (env > 1e-5) {
                    if (partialCanReturn[p] ||
                        (combActive && combRate > 0.0 && partialCombGain[p] < 0.02) ||
                        (partialBloomDepth[p] > 0.0 && partialBloomState[p] > 0.15)
                    ) {
                        modulationCanReturn = true
                    }
                    val bloomMult = if (partialBloomDepth[p] > 0.0) {
                        val b = 1.0 - partialBloomState[p] * partialBloomDepth[p]
                        partialBloomState[p] *= partialBloomStep[p]
                        b
                    } else 1.0
                    val amp = partialCachedGain[p] * partialCombGain[p] * partialFormantGain[p] * env * bloomMult
                    val phase = partialPhase[p]
                    val phaseMod = if (effPhaseCoupling > 0.0 && p >= 2) {
                        partialCouplingGuard[p] * lowModeOut[partialModSrc[p]]
                    } else 0.0
                    val s = SynthAudioCommon.fastSinNorm(phase + phaseMod)
                    if (p < 3) lowModeOut[p] = s * env * partialNyquist[p]
                    additiveSum += s * amp
                    var nextPhase = phase + partialCachedInc[p]
                    if (nextPhase >= 1.0) nextPhase -= if (nextPhase < 2.0) 1.0 else floor(nextPhase)
                    else if (nextPhase < 0.0) nextPhase -= floor(nextPhase)
                    partialPhase[p] = nextPhase
                    partialEnv[p] = env * partialDecayStep[p]
                    partialCombGain[p] += partialCombStep[p]
                    partialFormantGain[p] += partialFormantStep[p]
                } else {
                    partialEnv[p] = 0.0
                    if (p < 3) lowModeOut[p] = 0.0
                }
            }
            return additiveSum
        }

        private fun stepExciterNoiseAndFilter(i: Int, t: Double, additiveSum: Double): Double {
            val hertzianPulse = if (useMalletExciter && t < contactDurSec) {
                val u = t * invContactDurSec
                SynthAudioCommon.fastSinNorm(u) * (1.0 - u) * malletGain * 0.42
            } else 0.0
            val malletSig = hertzianPulse + if (malletEnv > 1e-4) {
                val exc = malletSvf!!.processBandPass(noiseRng.nextSignedDouble()) * malletEnv * malletGain
                malletEnv *= malletDecayStep
                exc
            } else 0.0

            if (isClap && (i == tap1 || i == tap2 || i == tap3)) {
                clapSegment++
                noiseEnv = 1.0
                noiseDrainLeft = noiseDrainReset
            }
            val noiseSig = if (noiseActive && (noiseEnv > 1e-5 || noiseDrainLeft > 0)) {
                val white = if (noiseEnv > 1e-5) {
                    noiseDrainLeft = noiseDrainReset
                    noiseRng.nextSignedDouble() * noiseEnv
                } else {
                    noiseDrainLeft--
                    0.0
                }
                noiseLpState += noiseHpAlpha * (white - noiseLpState)
                val hpNoise = white - noiseLpState
                noiseUpperLpState += noiseUpperLpAlpha * (hpNoise - noiseUpperLpState)
                val bodyNoise = noiseBandFilter!!.processBandPass(noiseUpperLpState) * 0.78 + noiseUpperLpState * 0.22
                val wireAir = if (snareWireHpf != null) {
                    snareWireHpf.processHighPass(hpNoise) * (0.28 + 0.16 * bodyEnv)
                } else 0.0
                val cymAir = if (cymbalAirHpf != null) {
                    cymbalAirHpf.processHighPass(hpNoise) * (0.14 + 0.18 * bodyEnv)
                } else 0.0
                noiseEnv *= if (isClap) clapSteps[clapSegment] else noiseDecayStep
                (bodyNoise + wireAir + cymAir) * noiseMix * 0.84
            } else 0.0

            val bodyRaw = additiveSum + malletSig + noiseSig
            val withCavity = if (cavitySvf != null) {
                bodyRaw + cavitySvf.processBandPass(additiveSum) * 0.18
            } else bodyRaw
            val preFilter = if (hatHpf != null) {
                hatHpf.processHighPass(withCavity) * 1.15
            } else {
                withCavity
            }
            val vcfSig = svf.process(preFilter)
            return if (useMicroHalo) {
                val hLen = haloBuf.size
                haloLp += haloLpAlpha * (vcfSig - haloLp)
                haloBuf[haloIdx] = haloLp
                var idx1 = haloIdx - haloTap1
                if (idx1 < 0) idx1 += hLen
                var idx2 = haloIdx - haloTap2
                if (idx2 < 0) idx2 += hLen
                var idx3 = haloIdx - haloTap3
                if (idx3 < 0) idx3 += hLen
                val t1 = haloBuf[idx1]
                val t2 = haloBuf[idx2]
                val t3 = haloBuf[idx3]
                if (++haloIdx == hLen) haloIdx = 0
                vcfSig + (t1 * 0.52 - t2 * 0.34 + t3 * 0.22) * 0.16
            } else vcfSig
        }
    }

    /**
     * Generates a 16-pad Spectral Additive drum & metallic percussion kit following the canonical
     * 16-pad SP-404 layout.
     */
    fun generateRandomAdditiveKit(
        genre: AdditiveDrumGenre = AdditiveDrumGenre.ANY,
        rootNote: Int = 36,
        scale: MusicalScale = MusicalScale.NATURAL_MINOR,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = additiveCancellation(checkCancelled)
        checked()
        val targetGenre = resolveGenre(genre, random)
        val pads = ArrayList<KitPad>(16)

        val vintage = if (targetGenre == AdditiveDrumGenre.DANCEHALL_90S) VintageMode.VINTAGE_12BIT else VintageMode.CLEAN_16BIT
        val driveChar = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> DriveCharacter.WAVEFOLD
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.DRILL_BELL_DARK -> DriveCharacter.TUBE_ASYMMETRIC
            else -> DriveCharacter.TAPE_WARMTH
        }
        val mainMode = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS -> AdditiveSpectralMode.HARMONIC_ORGAN
            AdditiveDrumGenre.METALLIC_GONG -> AdditiveSpectralMode.METALLIC_INHARMONIC
            AdditiveDrumGenre.LASER_SPECTRAL -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.DRILL_BELL_DARK -> AdditiveSpectralMode.METALLIC_INHARMONIC
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.HOLLOW_CHIME -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            AdditiveDrumGenre.WAREHOUSE_CLANK -> AdditiveSpectralMode.METALLIC_INHARMONIC
            AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> AdditiveSpectralMode.HARMONIC_ORGAN
            AdditiveDrumGenre.ANY -> AdditiveSpectralMode.HARMONIC_ORGAN
        }
        val genreMallet = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.WAREHOUSE_CLANK -> 0.84f
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER -> 0.34f
            AdditiveDrumGenre.METALLIC_GONG -> 0.38f
            else -> 0.58f
        }

        fun nextSeed(): Int = (random.nextLong() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)

        // Pad 01: Key-Locked Harmonic Sub Kick
        val subKickMidi = MusicalScale.subKickMidiNote(36 + Math.floorMod(rootNote, 12))
        val subKickBaseHz = Sub808Synth.noteToHz(subKickMidi).toFloat()
        val kick1 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = subKickBaseHz,
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DRILL_BELL_DARK -> random.nextDouble(340.0, 560.0).toFloat()
                AdditiveDrumGenre.DANCEHALL_90S -> random.nextDouble(280.0, 420.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(160.0, 260.0).toFloat()
                else -> random.nextDouble(220.0, 380.0).toFloat()
            },
            spectralMode = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME || targetGenre == AdditiveDrumGenre.DANCEHALL_90S) {
                AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            } else {
                AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) 10 else 8,
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.03f else 0.0f,
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0.35f
                AdditiveDrumGenre.DANCEHALL_90S -> -0.30f
                else -> -0.15f
            },
            spectralTilt = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0.22f else 0.34f,
            highPartialDecayExp = 3.0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(28.0, 42.0).toFloat()
                AdditiveDrumGenre.WAREHOUSE_CLANK -> random.nextDouble(20.0, 30.0).toFloat()
                else -> random.nextDouble(16.0, 26.0).toFloat()
            },
            pitchDecayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(18.0, 35.0).toFloat()
                else -> random.nextDouble(10.0, 22.0).toFloat()
            },
            noiseMix = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.035f else 0.015f,
            noiseDecayMs = 5.5f,
            noiseHpHz = 2600f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 1600f else 2800f,
            resonance = 1.05f,
            drive = if (targetGenre in setOf(AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.DRILL_BELL_DARK)) 0.24f else 0.14f,
            driveCharacter = driveChar,
            attackMs = 0.4f,
            transientPunch = 0.45f,
            level = 0.94f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 0.28f else 0.56f
        )
        pads.add(KitPad(0, "Add Kk ${Sub808Synth.noteName(subKickMidi)}", ShortArray(0), muteGroup = 0, additivePatch = kick1))

        // Pad 02: Genre-Shaped Secondary / Zap Kick (scale-locked)
        val kick2 = AdditiveDrumPatch(
            voice = DrumVoice.KICK,
            fundamentalHz = percussionScaleHz(subKickMidi + 3, subKickMidi, scale, 48f, 92f),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(220.0, 360.0).toFloat()
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(115.0, 195.0).toFloat()
                else -> random.nextDouble(140.0, 245.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> AdditiveSpectralMode.HARMONIC_ORGAN
            },
            partialCount = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.SYNTH_ORGAN_BASS)) 12 else 10,
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.04f else 0.0f,
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.SYNTH_ORGAN_BASS) 0.42f else -0.15f,
            spectralTilt = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.36f else 0.42f,
            highPartialDecayExp = 2.6f,
            combRate = 0f,
            combDepth = 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> random.nextDouble(30.0, 44.0).toFloat()
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(14.0, 24.0).toFloat()
                else -> random.nextDouble(22.0, 34.0).toFloat()
            },
            pitchDecayMs = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) random.nextDouble(26.0, 52.0).toFloat() else random.nextDouble(16.0, 32.0).toFloat(),
            noiseMix = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.04f else 0.02f,
            noiseDecayMs = 6.5f,
            noiseHpHz = 2600f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 2000f else 3400f,
            resonance = 1.15f,
            drive = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.26f else 0.16f,
            driveCharacter = driveChar,
            attackMs = 0.4f,
            transientPunch = 0.50f,
            level = 0.90f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = 0.64f
        )
        val kick2Name = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser Kick"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Kick"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Sub Kick"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Kick"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Kick"
            else -> "Spec Kick 2"
        }
        pads.add(KitPad(1, kick2Name, ShortArray(0), muteGroup = 0, additivePatch = kick2))

        // Pad 03: Spectral Snare
        val snare = AdditiveDrumPatch(
            voice = DrumVoice.SNARE,
            fundamentalHz = random.nextDouble(165.0, 224.0).toFloat(),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(105.0, 175.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.DUB_CHORD_PARTIAL -> random.nextDouble(175.0, 275.0).toFloat()
                else -> random.nextDouble(130.0, 225.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.FORMANT_RESONANT
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = 16,
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.WAREHOUSE_CLANK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(0.24, 0.52).toFloat()
                AdditiveDrumGenre.HOLLOW_CHIME -> 0.08f
                else -> random.nextDouble(0.10, 0.30).toFloat()
            },
            oddEvenBalance = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME) -0.45f else 0.0f,
            spectralTilt = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK) 0.78f else 0.70f,
            highPartialDecayExp = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 1.05f else 1.65f,
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 0.58f
                AdditiveDrumGenre.DANCEHALL_90S -> 0.48f
                else -> 0.25f
            },
            combRate = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH)) 3.2f else 0.6f,
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.AMBIENT_SHIMMER)) 0.45f else 0.18f,
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 55f else 0f,
            pitchSweepSemi = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) 16f else 11f,
            pitchDecayMs = 18f,
            noiseMix = random.nextDouble(0.42, 0.68).toFloat(),
            noiseDecayMs = random.nextDouble(95.0, 175.0).toFloat(),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK) 2200f else 1650f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 7800f else 11200f,
            resonance = 1.35f,
            drive = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.34f else 0.22f,
            driveCharacter = driveChar,
            attackMs = 0.4f,
            transientPunch = 0.35f,
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.26f else 0.08f,
            malletHardness = genreMallet
        )
        val snareName = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Snare"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Glass Snare"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Snare"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Snare"
            else -> "Spec Snare"
        }
        pads.add(KitPad(2, snareName, ShortArray(0), muteGroup = 0, additivePatch = snare))

        // Pad 04: Spectral Comb / Formant Clap
        val clap = AdditiveDrumPatch(
            voice = DrumVoice.CLAP,
            fundamentalHz = random.nextDouble(280.0, 420.0).toFloat(),
            decayMs = random.nextDouble(135.0, 235.0).toFloat(),
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.WAREHOUSE_CLANK -> AdditiveSpectralMode.METALLIC_INHARMONIC
                else -> AdditiveSpectralMode.FORMANT_RESONANT
            },
            partialCount = 14,
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME) 0.14f else 0.42f,
            spectralTilt = 0.84f,
            highPartialDecayExp = 1.3f,
            formantCenter = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 4.0f else 5.8f,
            formantDepth = 0.60f,
            combRate = if (targetGenre == AdditiveDrumGenre.IDM_PARTIAL_GLITCH) 4.2f else 1.4f,
            combDepth = 0.55f,
            noiseMix = 0.82f,
            noiseDecayMs = random.nextDouble(115.0, 205.0).toFloat(),
            noiseHpHz = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 1950f else 1350f,
            toneHz = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME) 7600f else 11800f,
            resonance = 1.65f,
            drive = 0.22f,
            driveCharacter = driveChar,
            attackMs = 0.5f,
            transientPunch = 0.28f,
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = 0.72f
        )
        pads.add(KitPad(3, "Spec Clap", ShortArray(0), muteGroup = 0, additivePatch = clap))

        // Pads 05, 06, 07: Genre-Shaped Metallic Hats (MG 1)
        val hatStretch = random.nextDouble(0.35, 0.82).toFloat()
        val hatShift = random.nextDouble(160.0, 420.0).toFloat()
        val hatMode = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> AdditiveSpectralMode.COMB_PHASER
            AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
            else -> AdditiveSpectralMode.METALLIC_INHARMONIC
        }
        val hatTag = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Steel"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow"
            AdditiveDrumGenre.DRILL_BELL_DARK -> "Drill"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr"
            else -> "Glass"
        }
        val hatClosed = AdditiveDrumPatch(
            voice = DrumVoice.CLOSED_HAT,
            fundamentalHz = random.nextDouble(410.0, 620.0).toFloat(),
            decayMs = if (targetGenre in setOf(AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.IDM_PARTIAL_GLITCH)) {
                random.nextDouble(34.0, 58.0).toFloat()
            } else {
                random.nextDouble(45.0, 82.0).toFloat()
            },
            spectralMode = hatMode,
            partialCount = 20,
            harmonicStretch = hatStretch,
            spectralTilt = 0.94f,
            highPartialDecayExp = 0.85f,
            combRate = if (hatMode == AdditiveSpectralMode.COMB_PHASER) 3.8f else 0.8f,
            combDepth = if (hatMode == AdditiveSpectralMode.COMB_PHASER) 0.55f else 0.2f,
            spectralShiftHz = hatShift,
            noiseMix = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.42f else 0.52f,
            noiseDecayMs = 45f,
            noiseHpHz = 6200f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 5800f else 8400f,
            resonance = 1.35f,
            drive = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.24f else 0.14f,
            attackMs = 0.3f,
            level = 0.82f,
            vintageMode = vintage,
            seed = nextSeed(),
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.CRYSTAL_GLASS) 0.14f else 0.30f
        )
        pads.add(KitPad(4, "$hatTag Cl Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatClosed))

        val hatPedal = hatClosed.copy(
            decayMs = random.nextDouble(62.0, 108.0).toFloat(),
            articulation = VoiceArticulation.PEDAL,
            noiseMix = 0.54f,
            toneHz = 6600f,
            seed = nextSeed()
        )
        pads.add(KitPad(5, "$hatTag Pd Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatPedal))

        val hatOpen = hatClosed.copy(
            voice = DrumVoice.OPEN_HAT,
            decayMs = random.nextDouble(220.0, 420.0).toFloat(),
            combRate = 2.6f,
            combDepth = 0.40f,
            noiseDecayMs = 280f,
            toneHz = 7600f,
            partialBloomMs = 16f,
            phaseCoupling = 0.34f,
            seed = nextSeed()
        )
        pads.add(KitPad(6, "$hatTag Op Hat", ShortArray(0), muteGroup = ChokeGroups.HATS, additivePatch = hatOpen))

        // Pad 08: Hollow / Glass / Yard / Clank Rimshot
        val rim = AdditiveDrumPatch(
            voice = DrumVoice.RIMSHOT,
            fundamentalHz = random.nextDouble(460.0, 760.0).toFloat(),
            decayMs = if (targetGenre == AdditiveDrumGenre.DANCEHALL_90S) {
                random.nextDouble(42.0, 72.0).toFloat()
            } else {
                random.nextDouble(46.0, 95.0).toFloat()
            },
            spectralMode = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) AdditiveSpectralMode.METALLIC_INHARMONIC else AdditiveSpectralMode.ODD_HOLLOW_SQUARE,
            partialCount = 12,
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.HOLLOW_CHIME) 0.14f else 0.28f,
            oddEvenBalance = -0.75f,
            spectralTilt = 0.72f,
            highPartialDecayExp = 1.85f,
            pitchSweepSemi = 8f,
            pitchDecayMs = 8f,
            noiseMix = 0.22f,
            noiseDecayMs = 15f,
            toneHz = 8800f,
            resonance = 2.1f,
            drive = 0.20f,
            attackMs = 0.3f,
            transientPunch = 0.42f,
            level = 0.85f,
            vintageMode = vintage,
            articulation = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.AMBIENT_SHIMMER)) {
                VoiceArticulation.SIDESTICK
            } else {
                VoiceArticulation.STANDARD
            },
            seed = nextSeed(),
            malletHardness = if (targetGenre == AdditiveDrumGenre.DANCEHALL_90S) 0.90f else 0.82f
        )
        val rimName = when (targetGenre) {
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Rim"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Rim"
            else -> "Hollow Rim"
        }
        pads.add(KitPad(7, rimName, ShortArray(0), muteGroup = 0, additivePatch = rim))

        // Pad 09: Low Formant / Harmonic Tom (scale-tuned)
        val lowTomMidi = scale.octaveNote(subKickMidi, 1)
        val tomMode = when (targetGenre) {
            AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.FORMANT_RESONANT
            AdditiveDrumGenre.HOLLOW_CHIME -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
            AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
            else -> AdditiveSpectralMode.HARMONIC_ORGAN
        }
        val tomUseComb = targetGenre in setOf(
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.DUB_CHORD_PARTIAL
        )
        val lowTom = AdditiveDrumPatch(
            voice = DrumVoice.TOM,
            fundamentalHz = Sub808Synth.noteToHz(lowTomMidi).toFloat(),
            decayMs = random.nextDouble(165.0, 285.0).toFloat(),
            spectralMode = tomMode,
            partialCount = 12,
            harmonicStretch = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.16f else 0.06f,
            spectralTilt = 0.56f,
            highPartialDecayExp = 1.75f,
            formantCenter = 3.2f,
            formantDepth = if (tomMode == AdditiveSpectralMode.FORMANT_RESONANT) 0.68f else 0.20f,
            formantSweep = if (targetGenre == AdditiveDrumGenre.DUB_CHORD_PARTIAL) 2.4f else 0f,
            combRate = if (tomUseComb) 1.4f else 0f,
            combDepth = if (tomUseComb) 0.35f else 0f,
            pitchSweepSemi = if (targetGenre == AdditiveDrumGenre.LASER_SPECTRAL) 16f else 12f,
            pitchDecayMs = 34f,
            noiseMix = 0.06f,
            noiseDecayMs = 18f,
            toneHz = 4400f,
            resonance = 1.4f,
            drive = 0.16f,
            attackMs = 0.6f,
            transientPunch = 0.25f,
            level = 0.88f,
            vintageMode = vintage,
            seed = nextSeed(),
            malletHardness = 0.48f
        )
        pads.add(KitPad(8, "Harm Tom Lo", ShortArray(0), muteGroup = 0, additivePatch = lowTom))

        // Pad 10: High Formant / Harmonic Tom (scale-5th tuned)
        val hiTomMidi = scale.fifthNote(lowTomMidi)
        val hiTom = lowTom.copy(
            fundamentalHz = Sub808Synth.noteToHz(hiTomMidi).toFloat(),
            decayMs = random.nextDouble(135.0, 225.0).toFloat(),
            formantCenter = 4.5f,
            seed = nextSeed()
        )
        pads.add(KitPad(9, "Harm Tom Hi", ShortArray(0), muteGroup = 0, additivePatch = hiTom))

        // Pad 11: Signature Genre Spectral Perc (scale-locked)
        val sigPercTargetMidi = scale.octaveNote(subKickMidi, 2)
        val sigPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = percussionScaleHz(sigPercTargetMidi, subKickMidi, scale, 220f, 580f),
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER -> random.nextDouble(340.0, 580.0).toFloat()
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(85.0, 175.0).toFloat()
                else -> random.nextDouble(140.0, 280.0).toFloat()
            },
            spectralMode = mainMode,
            partialCount = 18,
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.METALLIC_GONG -> random.nextDouble(0.28, 0.72).toFloat()
                AdditiveDrumGenre.DRILL_BELL_DARK -> random.nextDouble(0.0, 0.06).toFloat()
                else -> random.nextDouble(0.0, 0.24).toFloat()
            },
            spectralTilt = 0.74f,
            highPartialDecayExp = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 0.65f else 1.35f,
            formantCenter = random.nextDouble(3.0, 9.0).toFloat(),
            formantDepth = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 0.78f
                AdditiveDrumGenre.DANCEHALL_90S -> 0.72f
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.HOLLOW_CHIME -> 0.48f
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> 0.55f
                else -> 0.25f
            },
            formantSweep = when (targetGenre) {
                AdditiveDrumGenre.DUB_CHORD_PARTIAL -> -2.8f
                AdditiveDrumGenre.DANCEHALL_90S -> -3.6f
                AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> 4.2f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 1.8f
                else -> 0f
            },
            combRate = if (mainMode == AdditiveSpectralMode.COMB_PHASER) 3.8f else 1.2f,
            combDepth = if (mainMode == AdditiveSpectralMode.COMB_PHASER || targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 0.58f else 0.28f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL -> 18f
                AdditiveDrumGenre.DANCEHALL_90S -> 14f
                else -> 0f
            },
            pitchDecayMs = 28f,
            noiseMix = 0.08f,
            noiseDecayMs = 24f,
            toneHz = 12500f,
            resonance = 1.9f,
            drive = 0.22f,
            driveCharacter = driveChar,
            attackMs = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 4.0f else 0.5f,
            transientPunch = 0.22f,
            level = 0.86f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 58f else if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) 36f else 0f,
            phaseCoupling = if (mainMode == AdditiveSpectralMode.METALLIC_INHARMONIC) 0.24f else 0f,
            malletHardness = genreMallet
        )
        pads.add(KitPad(10, "${targetGenre.shortLabel} Perc", ShortArray(0), muteGroup = 0, additivePatch = sigPerc))

        // Pad 12: Bronze Gong / Steel Clang / Drill Bell / Crystal Bell (scale-locked)
        val bellTargetMidi = scale.octaveNote(subKickMidi, if (targetGenre == AdditiveDrumGenre.METALLIC_GONG || targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 1 else 2)
        val gongBell = AdditiveDrumPatch(
            voice = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG || targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) DrumVoice.CYMBAL else DrumVoice.COWBELL,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> percussionScaleHz(bellTargetMidi + 7, subKickMidi, scale, 145f, 240f)
                AdditiveDrumGenre.WAREHOUSE_CLANK -> percussionScaleHz(bellTargetMidi + 5, subKickMidi, scale, 175f, 305f)
                AdditiveDrumGenre.DRILL_BELL_DARK -> percussionScaleHz(bellTargetMidi + 12, subKickMidi, scale, 330f, 540f)
                else -> percussionScaleHz(bellTargetMidi + 14, subKickMidi, scale, 420f, 760f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.AMBIENT_SHIMMER -> random.nextDouble(480.0, 780.0).toFloat()
                AdditiveDrumGenre.DRILL_BELL_DARK -> random.nextDouble(340.0, 560.0).toFloat()
                else -> random.nextDouble(220.0, 420.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = 22,
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.DRILL_BELL_DARK -> random.nextDouble(0.0, 0.04).toFloat() // Preserve true minor-3rd church bell tuning
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> random.nextDouble(0.04, 0.14).toFloat()
                else -> random.nextDouble(0.18, 0.55).toFloat()
            },
            spectralTilt = 0.82f,
            highPartialDecayExp = 0.78f,
            spectralShiftHz = when (targetGenre) {
                AdditiveDrumGenre.WAREHOUSE_CLANK -> 140f
                AdditiveDrumGenre.DRILL_BELL_DARK, AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0f
                else -> 35f
            },
            combRate = 1.6f,
            combDepth = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK) 0.12f else 0.32f,
            noiseMix = 0.05f,
            noiseDecayMs = 20f,
            toneHz = 13500f,
            resonance = 1.4f,
            drive = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.42f else 0.14f,
            driveCharacter = driveChar,
            attackMs = 0.8f,
            transientPunch = 0.16f,
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> 82f
                AdditiveDrumGenre.AMBIENT_SHIMMER -> 64f
                AdditiveDrumGenre.WAREHOUSE_CLANK -> 22f
                else -> 12f
            },
            phaseCoupling = when (targetGenre) {
                AdditiveDrumGenre.METALLIC_GONG -> 0.44f
                AdditiveDrumGenre.WAREHOUSE_CLANK -> 0.48f
                AdditiveDrumGenre.DRILL_BELL_DARK -> 0.22f
                else -> 0.14f
            },
            malletHardness = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) 0.36f else 0.78f
        )
        val bellName = when (targetGenre) {
            AdditiveDrumGenre.METALLIC_GONG -> "Bronze Gong"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Steel Clang"
            AdditiveDrumGenre.DRILL_BELL_DARK -> "Drill Bell"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Bell"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Bell"
            else -> "Spec Bell"
        }
        pads.add(KitPad(11, bellName, ShortArray(0), muteGroup = 0, additivePatch = gongBell))

        // Pads 13..16: 4 Pure Additive Drum & Percussion Voices (Ghost Snare, Partial Shaker, Signature Second Perc, Crash/Ride/Gong)
        val ghostSnare = snare.copy(
            fundamentalHz = (snare.fundamentalHz * random.nextDouble(1.16, 1.38).toFloat()).coerceIn(195f, 340f),
            decayMs = random.nextDouble(52.0, 96.0).toFloat(),
            partialCount = 12,
            noiseMix = random.nextDouble(0.50, 0.75).toFloat(),
            noiseDecayMs = random.nextDouble(45.0, 88.0).toFloat(),
            level = 0.78f,
            articulation = if (targetGenre in setOf(
                    AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.DUB_CHORD_PARTIAL,
                    AdditiveDrumGenre.HOLLOW_CHIME, AdditiveDrumGenre.AMBIENT_SHIMMER
                )
            ) VoiceArticulation.MUTED else VoiceArticulation.SLAP,
            seed = nextSeed()
        ).validated()
        val ghostSnareName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.AMBIENT_SHIMMER -> "Glass Brush Ghst"
            AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Ghost Snr"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Ghost Snr"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Ghost Snr"
            else -> "Spec Ghost Snr"
        }

        val partialShaker = AdditiveDrumPatch(
            voice = DrumVoice.SHAKER,
            fundamentalHz = random.nextDouble(880.0, 1750.0).toFloat(),
            decayMs = random.nextDouble(68.0, 130.0).toFloat(),
            spectralMode = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH)) {
                AdditiveSpectralMode.COMB_PHASER
            } else {
                AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = 16,
            harmonicStretch = random.nextDouble(0.28, 0.72).toFloat(),
            spectralTilt = 0.92f,
            highPartialDecayExp = 0.75f,
            combRate = 4.5f,
            combDepth = 0.45f,
            spectralShiftHz = 260f,
            noiseMix = random.nextDouble(0.45, 0.65).toFloat(),
            noiseDecayMs = random.nextDouble(65.0, 120.0).toFloat(),
            noiseHpHz = random.nextDouble(3800.0, 5600.0).toFloat(),
            toneHz = random.nextDouble(7200.0, 10200.0).toFloat(),
            resonance = 1.45f,
            drive = 0.14f,
            attackMs = random.nextDouble(6.5, 14.0).toFloat(),
            transientPunch = 0.10f,
            level = 0.82f,
            vintageMode = vintage,
            articulation = if (random.nextBoolean()) VoiceArticulation.FORWARD else VoiceArticulation.BACKWARD,
            seed = nextSeed(),
            phaseCoupling = 0.22f
        ).validated()
        val shakerName = when (targetGenre) {
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Shaker"
            AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> "Comb Cabasa"
            AdditiveDrumGenre.METALLIC_GONG, AdditiveDrumGenre.WAREHOUSE_CLANK -> "Bronze Maraca"
            else -> "Spec Shaker"
        }

        val secondPercTargetMidi = scale.fifthNote(scale.octaveNote(subKickMidi, 2))
        val secondPerc = AdditiveDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH ->
                    percussionScaleHz(secondPercTargetMidi + 5, subKickMidi, scale, 320f, 640f)
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.HOLLOW_CHIME ->
                    percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 210f, 400f)
                else -> percussionScaleHz(secondPercTargetMidi, subKickMidi, scale, 260f, 540f)
            },
            decayMs = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH -> random.nextDouble(85.0, 165.0).toFloat()
                AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.METALLIC_GONG -> random.nextDouble(240.0, 440.0).toFloat()
                else -> random.nextDouble(125.0, 240.0).toFloat()
            },
            spectralMode = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER -> AdditiveSpectralMode.CLUSTER_STACK
                AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S -> AdditiveSpectralMode.FORMANT_RESONANT
                AdditiveDrumGenre.HOLLOW_CHIME -> AdditiveSpectralMode.ODD_HOLLOW_SQUARE
                AdditiveDrumGenre.LASER_SPECTRAL -> AdditiveSpectralMode.COMB_PHASER
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> AdditiveSpectralMode.HARMONIC_ORGAN
                else -> AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = 14,
            harmonicStretch = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME -> 0.16f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS, AdditiveDrumGenre.CRYSTAL_GLASS -> 0.04f
                else -> 0.34f
            },
            oddEvenBalance = when (targetGenre) {
                AdditiveDrumGenre.HOLLOW_CHIME -> -0.7f
                AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0.30f
                else -> 0.0f
            },
            spectralTilt = 0.68f,
            highPartialDecayExp = 1.45f,
            formantCenter = 4.2f,
            formantDepth = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.DANCEHALL_90S)) 0.62f else 0.30f,
            formantSweep = if (targetGenre in setOf(AdditiveDrumGenre.DUB_CHORD_PARTIAL, AdditiveDrumGenre.DANCEHALL_90S)) 3.2f else 0f,
            combRate = 3.2f,
            combDepth = if (targetGenre in setOf(AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.AMBIENT_SHIMMER)) 0.48f else 0.18f,
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 85f else 0f,
            pitchSweepSemi = when (targetGenre) {
                AdditiveDrumGenre.LASER_SPECTRAL, AdditiveDrumGenre.IDM_PARTIAL_GLITCH, AdditiveDrumGenre.DANCEHALL_90S -> 22f
                AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 0f
                else -> 9f
            },
            pitchDecayMs = 24f,
            noiseMix = 0.07f,
            noiseDecayMs = 18f,
            toneHz = 9600f,
            resonance = 1.85f,
            drive = 0.18f,
            driveCharacter = driveChar,
            attackMs = 0.5f,
            transientPunch = 0.28f,
            level = 0.85f,
            vintageMode = vintage,
            seed = nextSeed(),
            partialBloomMs = when (targetGenre) {
                AdditiveDrumGenre.AMBIENT_SHIMMER -> 45f
                AdditiveDrumGenre.CRYSTAL_GLASS -> 24f
                else -> 0f
            },
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.METALLIC_GONG) 0.26f else if (targetGenre in setOf(AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.SYNTH_ORGAN_BASS)) 0f else 0.10f,
            malletHardness = genreMallet
        ).validated()
        val secondPercName = when (targetGenre) {
            AdditiveDrumGenre.LASER_SPECTRAL -> "Laser Zap"
            AdditiveDrumGenre.DANCEHALL_90S -> "Yard Siren"
            AdditiveDrumGenre.METALLIC_GONG -> "Bronze Bowl"
            AdditiveDrumGenre.DUB_CHORD_PARTIAL -> "Dub Formant"
            AdditiveDrumGenre.HOLLOW_CHIME -> "Hollow Block"
            AdditiveDrumGenre.SYNTH_ORGAN_BASS -> "Organ Clave"
            AdditiveDrumGenre.CRYSTAL_GLASS -> "Crystal Ping"
            AdditiveDrumGenre.AMBIENT_SHIMMER -> "Shmr Mallet"
            else -> "Spec Perc 2"
        }

        val isRide = targetGenre in setOf(
            AdditiveDrumGenre.AMBIENT_SHIMMER, AdditiveDrumGenre.CRYSTAL_GLASS, AdditiveDrumGenre.DUB_CHORD_PARTIAL
        )
        val cymbal = AdditiveDrumPatch(
            voice = DrumVoice.CYMBAL,
            fundamentalHz = random.nextDouble(480.0, 820.0).toFloat(),
            decayMs = if (isRide) random.nextDouble(420.0, 720.0).toFloat() else random.nextDouble(260.0, 480.0).toFloat(),
            spectralMode = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) {
                AdditiveSpectralMode.CLUSTER_STACK
            } else {
                AdditiveSpectralMode.METALLIC_INHARMONIC
            },
            partialCount = 24,
            harmonicStretch = random.nextDouble(0.28, 0.68).toFloat(),
            spectralTilt = 0.90f,
            highPartialDecayExp = if (isRide) 0.62f else 0.78f,
            combRate = 1.9f,
            combDepth = 0.36f,
            spectralShiftHz = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 190f else 110f,
            noiseMix = random.nextDouble(0.24, 0.40).toFloat(),
            noiseDecayMs = random.nextDouble(220.0, 420.0).toFloat(),
            noiseHpHz = 3600f,
            toneHz = if (targetGenre == AdditiveDrumGenre.DRILL_BELL_DARK) 9800f else 11800f,
            resonance = 1.55f,
            drive = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.32f else 0.14f,
            driveCharacter = driveChar,
            attackMs = if (targetGenre == AdditiveDrumGenre.AMBIENT_SHIMMER) 8.0f else 0.8f,
            transientPunch = 0.16f,
            level = 0.84f,
            vintageMode = vintage,
            articulation = if (isRide && random.nextBoolean()) VoiceArticulation.RIDE else VoiceArticulation.STANDARD,
            seed = nextSeed(),
            partialBloomMs = if (isRide) 24f else 48f,
            phaseCoupling = if (targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK) 0.48f else 0.36f,
            malletHardness = 0.78f
        ).validated()
        val cymbalName = when {
            targetGenre == AdditiveDrumGenre.WAREHOUSE_CLANK -> "Clank Trash"
            targetGenre == AdditiveDrumGenre.METALLIC_GONG -> "Bronze Crash"
            isRide -> "Spec Ride Cym"
            else -> "Spec Crash"
        }

        listOf(
            ghostSnare to ghostSnareName,
            partialShaker to shakerName,
            secondPerc to secondPercName,
            cymbal to cymbalName
        ).forEachIndexed { idx, (patch, label) ->
            checked()
            val padIdx = 12 + idx
            pads.add(
                KitPad(
                    padIdx,
                    label,
                    ShortArray(0),
                    muteGroup = 0,
                    additivePatch = patch
                )
            )
        }

        val prepared = pads.map { pad ->
            checked()
            pad.copy(additivePatch = pad.additivePatch!!.validated())
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checked()
            if (pad.padIndex in activePadIndices) pad.copy(pcm = render(pad.additivePatch!!, checkCancelled = checked)) else pad
        }
        val activeCount = prepared.count { it.padIndex in activePadIndices }
        val result = if (activeCount >= 4) AudioRenderWorkers.mapIndexed(prepared, renderPad) else prepared.mapIndexed(renderPad)
        checked()
        return result
    }
}
