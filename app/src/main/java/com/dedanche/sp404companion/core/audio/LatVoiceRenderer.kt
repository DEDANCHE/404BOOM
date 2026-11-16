package com.dedanche.sp404companion.core.audio

import kotlin.math.*

/** LAT-only voice receiver; AFR keeps its established configured path. */
internal object LatVoiceRenderer {
    private const val SAMPLE_RATE = 48_000

    private val MEMBRANE_RATIOS = doubleArrayOf(1.0, 1.594, 2.136, 2.296, 2.653, 3.156)
    private val TIMBALE_RATIOS = doubleArrayOf(1.0, 1.48, 2.04, 2.71, 3.44, 4.22)
    private val WOOD_BAR_RATIOS = doubleArrayOf(1.0, 2.756, 5.404, 8.93, 12.1, 16.2)
    private val BELL_RATIOS = doubleArrayOf(1.0, 1.4815, 2.09, 2.86, 3.64, 4.42)
    private val CAJON_RATIOS = doubleArrayOf(1.0, 1.42, 2.08, 2.62, 3.18, 4.05)

    fun render(patch: HandPercPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray {
        val checked = latCancellation(checkCancelled)
        checked()
        val p = patch.validated()
        if (velocity <= 0 || p.level == 0f) { checked(); return ShortArray(SAMPLE_RATE / 10) }
        val phaseRng = FastAudioRng(p.seed.toLong() xor 0x6A09E667F3BCC909uL.toLong())
        val noiseRng = FastAudioRng(p.seed.toLong() xor 0x3C6EF372FE94F82BL)
        val beadRng = FastAudioRng(p.seed.toLong() xor 0x13198A2E03707344L)
        val velScale = (velocity.coerceIn(1, 127) / 127.0).pow(.75)

        val oversample = if ((p.driveCharacter == DriveCharacter.WAVEFOLD && p.drive > .35f) ||
            p.body == HandPercBody.CUICA || p.body == HandPercBody.CAMPANA_AGOGO) 4 else 2
        val renderRate = SAMPLE_RATE * oversample
        val artDecayMult = when (p.articulation) {
            HandPercArticulation.MUFFLED -> 0.42
            HandPercArticulation.SLAP -> 0.62
            HandPercArticulation.HEEL_TOE -> 0.55
            HandPercArticulation.SCRAPE -> 0.85
            else -> 1.0
        }
        val decaySec = (p.decayMs / 1000.0) * artDecayMult
        val baseHz = p.carrierHz.toDouble()
        val cavHz = p.cavityHz.toDouble()
        val ratios = when (p.body) {
            HandPercBody.TIMBALE -> TIMBALE_RATIOS
            HandPercBody.CLAVE_WOOD -> WOOD_BAR_RATIOS
            HandPercBody.CAMPANA_AGOGO -> BELL_RATIOS
            HandPercBody.CAJON -> CAJON_RATIOS
            HandPercBody.PANDEIRO_FRAME -> doubleArrayOf(1.0, 1.91, 2.84, 3.97, 5.31, 6.72)
            else -> MEMBRANE_RATIOS
        }
        val modeCount = ratios.size
        val contact = 0.17 + 0.32 * (1.0 - p.slapSnap)
        val modePhase = DoubleArray(modeCount) { if (it == 0) 0.0 else phaseRng.nextUnitDouble() }
        val modeAmp = DoubleArray(modeCount)
        val modeDecayStep = DoubleArray(modeCount)
        // Stroke location changes modal excitation and damping, rather than just transposing a conga.
        for (m in 0 until modeCount) {
            val slapBoost = if (p.articulation == HandPercArticulation.SLAP && m >= 1) 1.65 else 1.0
            val muffleAtten = if (p.articulation == HandPercArticulation.MUFFLED && m >= 1) 0.35 else 1.0
            val baseW = when (p.body) {
                HandPercBody.SHAKER_GUIRO -> if (m == 0) 0.12 else 0.25 / (m + 1)
                HandPercBody.SURDO_TAMBORA -> if (m == 0) 1.0 else 0.36 / (m + 0.8)
                HandPercBody.CLAVE_WOOD -> if (m == 0) 1.0 else 0.28 / (m * m + 1.0)
                HandPercBody.CAMPANA_AGOGO -> if (m <= 1) 0.92 else 0.42 / (m + 0.5)
                HandPercBody.BONGO -> if (m == 0) .92 else .95 / (1.0 + m * .45)
                else -> 1.0 / (1.0 + m * .72)
            }
            val strikeWeight = if (m == 0) 1.0 else 0.6 + 0.4 * abs(sin(PI * contact * (m + 1)))
            val velocityTilt = (.55 + .45 * velScale).pow(m * .25)
            modeAmp[m] = baseW * slapBoost * muffleAtten * strikeWeight * velocityTilt
            val modeDampSlope = when (p.body) {
                HandPercBody.CLAVE_WOOD -> 1.15
                HandPercBody.CAMPANA_AGOGO -> 0.48
                HandPercBody.SURDO_TAMBORA -> 0.88
                HandPercBody.BONGO -> .95
                else -> 0.65
            }
            val modeTau = (decaySec / (1.0 + m * modeDampSlope)).coerceAtLeast(0.004)
            modeDecayStep[m] = exp(-1.0 / (modeTau * renderRate))
        }
        val modeEnv = DoubleArray(modeCount) { 1.0 }

        val cavityQ = when (p.body) {
            HandPercBody.CAJON -> 3.6
            HandPercBody.CLAVE_WOOD -> 6.5
            HandPercBody.CUICA -> 4.2
            HandPercBody.BONGO -> 3.0
            else -> 2.4
        }
        val cavityFilter = if (p.cavityMix > 0f) ResonantSvf(cavHz, cavityQ, renderRate) else null
        val toneSvf = ResonantSvf(p.toneHz.toDouble(), p.resonanceQ.toDouble(), renderRate)
        val shakerBandSvf = if (p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE || p.articulation == HandPercArticulation.HEEL_TOE)
            ResonantSvf((baseHz * 2.2).coerceIn(1400.0, 11500.0), 1.85, renderRate) else null
        val cajonSnareHpf = if (p.body == HandPercBody.CAJON && p.articulation == HandPercArticulation.SLAP) ResonantSvf(2800.0, 1.3, renderRate) else null
        val frictionFormant = if (p.body == HandPercBody.CUICA) ResonantSvf((baseHz * 3.8).coerceIn(600.0, 2600.0), 2.2, renderRate) else null
        var lastFrictionCutoff = (baseHz * 3.8).coerceIn(600.0, 2600.0)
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
        val slapStep = exp(-1.0 / (0.011 * renderRate))
        var slapEnv = 1.0
        val heelStep = exp(-1.0 / (0.022 * renderRate))
        var heelEnv = if (p.articulation == HandPercArticulation.HEEL_TOE) 1.0 else 0.0
        val toeDelaySamples = ((0.015 + 0.014 * (1.0 - p.slapSnap)) * renderRate).roundToInt()
        val toeRampSamples = (0.0015 * renderRate).roundToInt().coerceAtLeast(16)
        val toeStep = exp(-1.0 / (0.009 * renderRate))
        var toeEnv = 0.0
        var timbalePingPhase = 0.0
        var fmModPhase = 0.0
        val roomTapA = (0.011 * renderRate).roundToInt()
        val roomTapB = (0.019 * renderRate).roundToInt()
        val roomScale = if (p.body == HandPercBody.SHAKER_GUIRO || p.body == HandPercBody.CLAVE_WOOD) 0.0 else .45 * p.cavityMix
        val roomBuf = if (roomScale > 0.0) DoubleArray(roomTapB + 4) else null
        var roomWrite = 0

        val beadRate = (420.0 + p.beadDensity * 3800.0) / renderRate
        var beadAccum = 0.0
        var nextBeadInterval = 1.0
        var beadGrainEnv = 0.0
        var beadGrainSign = 1.0
        val beadGrainStep = exp(-1.0 / (0.0006 * renderRate))
        var scrapePhase = 0.0
        val scrapeInc = (22.0 + p.beadDensity * 65.0) / renderRate
        var hpLow = 0.0
        val hpAlpha = 1.0 - exp(-2.0 * PI * 3000.0 / renderRate)
        var grainLp = 0.0
        val grainLpAlpha = 1.0 - .75.pow(96000.0 / renderRate)
        val attackTicks = renderRate / 3000
        val lastStrikeSeconds = if (p.articulation == HandPercArticulation.HEEL_TOE) (toeDelaySamples + toeRampSamples).toDouble() / renderRate else 0.0
        val jingleTau = if (p.body == HandPercBody.PANDEIRO_FRAME) .045 + .04 * p.beadDensity else 0.0
        val cavityTau = if (p.cavityMix > 0f) cavityQ / (PI * cavHz) else 0.0
        val tail = PercussionRenderTail(SAMPLE_RATE, maxOf(decaySec, jingleTau, cavityTau, .022), lastStrikeSeconds + .019, maximumSeconds = 16.0)
        val totalOut = tail.maxFrames
        val pcm = ShortArray(totalOut)
        var frames = totalOut
        val formantStride = renderRate / 1500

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

        renderLoop@ for (outIdx in 0 until totalOut) {
            if ((outIdx and 255) == 0) checked()
            for (os in 0 until oversample) {
                val sampleIdx = outIdx * oversample + os
                val strokeProgress = sampleIdx.toDouble() / (decaySec * renderRate)
                val whoop = sin(PI * strokeProgress.coerceIn(0.0, 1.0))
                val pitchSemi = if (p.articulation == HandPercArticulation.SQUEEZE_BEND) {
                    p.squeezeSemi * (if (p.body == HandPercBody.CUICA) .25 * squeezeEnv + .75 * whoop else whoop)
                } else p.squeezeSemi * squeezeEnv
                val pitchMult = LatPitchRatio.at(pitchSemi)

                var membraneSum = 0.0
                var modalCanReturn = false
                for (m in 0 until modeCount) {
                    // Once the final strike has passed, sub-quantization modes need no oscillator work.
                    if (modeEnv[m] < 1e-8 && sampleIdx > toeDelaySamples + toeRampSamples) continue
                    val rawFreq = baseHz * ratios[m] * pitchMult
                    val nyqAtten = if (rawFreq > 19500.0) {
                        ((22000.0 - rawFreq) / 2500.0).coerceIn(0.0, 1.0)
                    } else {
                        1.0
                    }
                    if (nyqAtten < 1.0 && abs(pitchSemi) > .01 && modeEnv[m] > 1e-4) modalCanReturn = true
                    modePhase[m] += rawFreq / renderRate
                    if (modePhase[m] >= 1.0) modePhase[m] -= floor(modePhase[m])
                    if (nyqAtten > 0.0) {
                        membraneSum += SynthAudioCommon.fastSinNorm(modePhase[m]) * modeAmp[m] * modeEnv[m] * nyqAtten
                    }
                    modeEnv[m] *= modeDecayStep[m]
                }

                // FM metallic clang overtone for Campana / Agogo / Timbale
                val fmBell = if (p.body == HandPercBody.CAMPANA_AGOGO) {
                    fmModPhase = (fmModPhase + (baseHz * pitchMult * 1.4815) / renderRate) % 1.0
                    val fmIdx = 1.6 * slapEnv + 0.35 * modeEnv[1]
                    SynthAudioCommon.fastSinNorm((modePhase[0] + (fmIdx / (2.0 * PI)) * SynthAudioCommon.fastSinNorm(fmModPhase)) % 1.0) * modeEnv[0] * 0.45
                } else 0.0

                // Cuica friction-stick vocal formant waveshaping
                val cuicaFormant = if (p.body == HandPercBody.CUICA) {
                    tanh(membraneSum * (1.8 + p.slapSnap * 1.6)) * 0.55
                } else 0.0

                val cavSig = (cavityFilter?.processBandPass(membraneSum) ?: 0.0) * p.cavityMix * 1.45
                if (p.articulation == HandPercArticulation.HEEL_TOE && sampleIdx in toeDelaySamples until (toeDelaySamples + toeRampSamples)) {
                    val inc = 1.0 / toeRampSamples
                    toeEnv = (toeEnv + inc).coerceAtMost(1.0)
                    if (p.body == HandPercBody.PANDEIRO_FRAME) {
                        for (j in jingleEnvs.indices) jingleEnvs[j] = (jingleEnvs[j] + .55 * inc / (1.0 + j * .35)).coerceAtMost(1.0)
                    }
                    for (m in 0 until minOf(3, modeCount)) {
                        modeEnv[m] = (modeEnv[m] + (0.45 / (1.0 + m)) * inc).coerceAtMost(1.0)
                    }
                }

                val rattling = (p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE) &&
                    modeEnv[0] > 1e-5 && (p.articulation != HandPercArticulation.SCRAPE || strokeProgress < 1.0)
                val noiseNeeded = rattling || slapEnv > 1e-4 || heelEnv > 1e-4 || toeEnv > 1e-4 ||
                    (p.body == HandPercBody.CUICA && modeEnv[0] > 1e-5)
                val white = if (noiseNeeded) noiseRng.nextSignedDouble() else 0.0
                hpLow += hpAlpha * (white - hpLow)
                val hpNoise = white - hpLow

                val slapTransient = if (p.body == HandPercBody.SHAKER_GUIRO || p.articulation == HandPercArticulation.SCRAPE) {
                    val isScrape = p.articulation == HandPercArticulation.SCRAPE
                    val stroke = if (isScrape) whoop.coerceAtLeast(0.0) else 1.0
                    val sourceActive = modeEnv[0] > 1e-5 && (!isScrape || strokeProgress < 1.0)
                    if (sourceActive) {
                        beadAccum += beadRate
                        if (beadAccum >= nextBeadInterval) {
                            beadAccum -= nextBeadInterval
                            nextBeadInterval = if (isScrape) 1.0 else beadRng.nextDouble(.65, 1.35)
                            beadGrainEnv = .55 + beadRng.nextUnitDouble() * .65
                            beadGrainSign = if (beadRng.nextUnitDouble() < .5) 1.0 else -1.0
                        }
                    }
                    val rawGrain = if (sourceActive) beadGrainEnv * beadGrainSign * (.65 + .35 * white) * modeEnv[0] else 0.0
                    grainLp += grainLpAlpha * (rawGrain - grainLp)
                    beadGrainEnv *= beadGrainStep
                    val ratchet = if (isScrape) (.45 + .55 * (.5 + .5 * SynthAudioCommon.fastSinNorm(scrapePhase))) * stroke else 1.0
                    scrapePhase += scrapeInc
                    if (scrapePhase >= 1.0) scrapePhase -= 1.0
                    val noise = if (sourceActive) hpNoise * modeEnv[0] * .32 else 0.0
                    shakerBandSvf!!.processBandPass((noise + grainLp * .80) * ratchet) * (.85 + p.slapSnap * .70)
                } else {
                    val heelBurst = if (heelEnv > 1e-4) hpNoise * heelEnv * 0.38 else 0.0
                    val toeBurst = if (toeEnv > 1e-4) shakerBandSvf!!.processBandPass(hpNoise * toeEnv) * (0.60 + p.slapSnap * 0.45) else 0.0
                    val slapScale = if (p.articulation == HandPercArticulation.MUFFLED) 0.35 else 1.0
                    val timbalePing = if (p.body == HandPercBody.TIMBALE && (p.articulation == HandPercArticulation.SLAP || p.articulation == HandPercArticulation.MUFFLED) && slapEnv > 1e-4) {
                        timbalePingPhase = (timbalePingPhase + (3150.0 / renderRate)) % 1.0
                        SynthAudioCommon.fastSinNorm(timbalePingPhase) * slapEnv * 0.28
                    } else 0.0
                    val cajonWires = if (p.body == HandPercBody.CAJON && p.articulation == HandPercArticulation.SLAP && slapEnv > 1e-4) {
                        cajonSnareHpf!!.processHighPass(white * slapEnv) * 0.58
                    } else 0.0
                    val slapHead = if (slapEnv > 1e-4) hpNoise * p.slapSnap * slapEnv * 0.72 * slapScale else 0.0
                    slapHead + heelBurst + toeBurst + timbalePing + cajonWires
                }

                val jingles = if (p.body == HandPercBody.PANDEIRO_FRAME) {
                    var ring = 0.0
                    for (j in jinglePhases.indices) {
                        if (jingleEnvs[j] < 1e-8 && sampleIdx > toeDelaySamples + toeRampSamples) continue
                        jinglePhases[j] += 1850.0 * jingleRatios[j] / renderRate
                        if (jinglePhases[j] >= 1.0) jinglePhases[j] -= 1.0
                        ring += SynthAudioCommon.fastSinNorm(jinglePhases[j]) * jingleEnvs[j] / (1.0 + j * 0.45)
                        jingleEnvs[j] *= jingleSteps[j]
                    }
                    (ring * 0.09 + hpNoise * slapEnv * 0.12) * (0.4 + p.beadDensity)
                } else 0.0
                val friction = if (p.body == HandPercBody.CUICA) {
                    if ((sampleIdx and (formantStride - 1)) == 0) {
                        val cutoff = (baseHz * pitchMult * (3.2 + 2.1 * squeezeEnv)).coerceIn(600.0, 3000.0)
                        if (abs(cutoff - lastFrictionCutoff) > 4.0) { frictionFormant!!.setCutoff(cutoff); lastFrictionCutoff = cutoff }
                    }
                    frictionFormant!!.processBandPass(cuicaFormant + hpNoise * modeEnv[0] * .035)
                } else 0.0
                val bodyDry = when (p.body) {
                    HandPercBody.SHAKER_GUIRO -> slapTransient * 1.25 + membraneSum * .12 + cavSig * .25
                    HandPercBody.CAMPANA_AGOGO -> membraneSum * .68 + fmBell + cavSig * .40 + slapTransient * .42
                    HandPercBody.CUICA -> cuicaFormant * .7 + friction * .3 + cavSig * .55 + slapTransient * .25
                    HandPercBody.PANDEIRO_FRAME -> membraneSum * .68 + cavSig * .35 + jingles + slapTransient * .4
                    else -> membraneSum * .76 + cavSig * .65 + slapTransient * .68
                }
                val raw = if (roomBuf != null) {
                    val roomLen = roomBuf.size
                    var tapA = roomWrite - roomTapA
                    var tapB = roomWrite - roomTapB
                    if (tapA < 0) tapA += roomLen
                    if (tapB < 0) tapB += roomLen
                    val reflection = (roomBuf[tapA] * .12 + roomBuf[tapB] * .07) * roomScale
                    roomBuf[roomWrite] = bodyDry
                    roomWrite++
                    if (roomWrite == roomLen) roomWrite = 0
                    bodyDry + reflection
                } else bodyDry

                val shaped = toneSvf.process(raw)
                val attackFade = if (sampleIdx < attackTicks) .5 * (1.0 - cos(PI * sampleIdx / attackTicks)) else 1.0
                if (postChain.step(sampleIdx, shaped * .85, gainScale * attackFade * tail.fade(outIdx))) {
                    pcm[outIdx] = (postChain.outputSample * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                    if (tail.shouldStop(outIdx, pcm[outIdx]) && !modalCanReturn) { frames = outIdx + 1; break@renderLoop }
                }

                squeezeEnv *= squeezeStep
                slapEnv *= slapStep
                heelEnv *= heelStep
                toeEnv *= toeStep
            }
        }

        val result = tail.finish(pcm, frames)
        checked()
        return result
    }

}
