package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure stateless pad patch tweaking, mutation, and raw-PCM DSP processing extracted from
 * [RandomPadGeneratorViewModel]. Zero Android or ViewModel dependencies.
 */
object PadTweakEngine {
    fun applyEngineParameter(kp: KitPad, parameter: Int, delta: Float): KitPad {
        val amount = delta.coerceIn(-1f, 1f)
        val updated = when {
            kp.drumPatch != null -> {
                val p = kp.drumPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(sweep = (p.sweep + amount * 0.20f).coerceIn(0f, 1f))
                    1 -> p.copy(noise = (p.noise + amount * 0.12f).coerceIn(0f, 1f))
                    2 -> p.copy(attackMs = (p.attackMs + amount * 8f).coerceIn(0.1f, 30f))
                    3 -> p.copy(snareSnappy = (p.snareSnappy + amount * 0.18f).coerceIn(0f, 1f))
                    4 -> if (p.rhythmModel == VaRhythmModel.SDSV) p else p.copy(bridgeMix = (p.bridgeMix + amount * 0.15f).coerceIn(0f, 1f))
                    5 -> p.copy(filterEnvSemi = (p.filterEnvSemi + amount * 8f).coerceIn(-36f, 48f))
                    6 -> p.copy(noiseColorQ = (p.noiseColorQ + amount).coerceIn(0f, 6f))
                    7 -> p.copy(resonance = (p.resonance + amount * 0.25f).coerceIn(0.5f, 8f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(drumPatch = q.validated(), pcm = ShortArray(0), stereoPcm = null)
            }
            kp.sub808Patch != null -> {
                val p = kp.sub808Patch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(subOsc = (p.subOsc + amount * 0.18f).coerceIn(0f, 1f))
                    1 -> p.copy(secondHarmonic = (p.secondHarmonic + amount * 0.18f).coerceIn(0f, 1f))
                    2 -> p.copy(thirdHarmonic = (p.thirdHarmonic + amount * 0.18f).coerceIn(0f, 1f))
                    3 -> p.copy(waveShapeMix = (p.waveShapeMix + amount * 0.18f).coerceIn(0f, 1f))
                    4 -> p.copy(attackMs = (p.attackMs + amount * 8f).coerceIn(0.5f, 500f))
                    5 -> p.copy(releaseMs = (p.releaseMs + amount * 120f).coerceIn(10f, 1000f))
                    6 -> p.copy(glideMs = (p.glideMs + amount * 80f).coerceIn(0f, 300f))
                    7 -> p.copy(noiseGrit = (p.noiseGrit + amount * 0.18f).coerceIn(0f, 1f))
                    8 -> p.copy(detuneCents = (p.detuneCents + amount * 12f).coerceIn(0f, 40f))
                    else -> p
                }
                kp.copy(sub808Patch = q.validated(), pcm = ShortArray(0))
            }
            kp.fmPatch != null -> {
                val p = kp.fmPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(mod1Index = (p.mod1Index + amount * 0.35f).coerceIn(0f, 14f))
                    1 -> p.copy(mod2Index = (p.mod2Index + amount * 0.35f).coerceIn(0f, 14f))
                    2 -> p.copy(feedback = (p.feedback + amount * 0.12f).coerceIn(0f, 1f))
                    3 -> p.copy(noiseMix = (p.noiseMix + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(pitchSweepSemi = (p.pitchSweepSemi + amount * 8f).coerceIn(-24f, 42f))
                    5 -> p.copy(attackMs = (p.attackMs + amount * 8f).coerceIn(0.1f, 30f))
                    6 -> p.copy(op4Index = (p.op4Index + amount * 0.35f).coerceIn(0f, 14f))
                    7 -> p.copy(phaseStartDeg = (p.phaseStartDeg + amount * 36f).coerceIn(0f, 360f))
                    8 -> p.copy(filterDecayMs = (p.filterDecayMs + amount * 40f).coerceIn(5f, 800f))
                    else -> p
                }
                kp.copy(fmPatch = q.validated(), pcm = ShortArray(0), stereoPcm = null)
            }
            kp.hybridPatch != null -> {
                val p = kp.hybridPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(bodyMix = (p.bodyMix + amount * 0.1f).coerceIn(0f, 1f))
                    1 -> p.copy(attackMix = (p.attackMix + amount * 0.1f).coerceIn(0f, 1f))
                    2 -> p.copy(noiseMix = (p.noiseMix + amount * 0.1f).coerceIn(0f, 1f))
                    3 -> p.copy(combMix = (p.combMix + amount * 0.1f).coerceIn(0f, 1f))
                    4 -> p.copy(grit = (p.grit + amount * 0.1f).coerceIn(0f, 1f))
                    5 -> p.copy(fmIndex = (p.fmIndex + amount * 0.8f).coerceIn(0f, 10f))
                    6 -> p.copy(fmRatio = (p.fmRatio + amount * 0.25f).coerceIn(0.5f, 9.5f))
                    7 -> p.copy(microDelayMs = (p.microDelayMs + amount * 2f).coerceIn(0f, 18f))
                    8 -> p.copy(filterQ = (p.filterQ + amount * 0.5f).coerceIn(0.5f, 6.5f))
                    else -> p
                }
                kp.copy(hybridPatch = q.validated(), pcm = ShortArray(0), stereoPcm = null)
            }
            kp.modalPatch != null -> {
                val p = kp.modalPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(resonanceQ = (p.resonanceQ + amount * 12f).coerceIn(3f, 140f))
                    1 -> p.copy(malletHardness = (p.malletHardness + amount * 0.12f).coerceIn(0f, 1f))
                    2 -> p.copy(wireMix = (p.wireMix + amount * 0.12f).coerceIn(0f, 1f))
                    3 -> p.copy(waveguideFeedback = (p.waveguideFeedback + amount * 0.018f).coerceIn(0.75f, 0.997f))
                    4 -> p.copy(stiffness = (p.stiffness + amount * 0.018f).coerceIn(0f, 0.15f))
                    5 -> p.copy(shellRoomMix = (p.shellRoomMix + amount * 0.06f).coerceIn(0f, 0.5f))
                    6 -> p.copy(pitchBendSemi = (p.pitchBendSemi + amount * 4f).coerceIn(-18f, 24f))
                    7 -> p.copy(strikePosition = (p.strikePosition + amount * 0.10f).coerceIn(0.05f, 0.50f))
                    8 -> p.copy(damping = (p.damping + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(modalPatch = q.validated(), pcm = ShortArray(0))
            }
            kp.additivePatch != null -> {
                val p = kp.additivePatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(partialCount = (p.partialCount + if (amount > 0f) 1 else if (amount < 0f) -1 else 0).coerceIn(4, 24))
                    1 -> p.copy(harmonicStretch = (p.harmonicStretch + amount * 0.12f).coerceIn(-0.35f, 1.5f))
                    2 -> p.copy(oddEvenBalance = (p.oddEvenBalance + amount * 0.18f).coerceIn(-1f, 1f))
                    3 -> p.copy(formantDepth = (p.formantDepth + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(combDepth = (p.combDepth + amount * 0.12f).coerceIn(0f, 1f))
                    5 -> p.copy(noiseMix = (p.noiseMix + amount * 0.12f).coerceIn(0f, 1f))
                    6 -> p.copy(phaseCoupling = (p.phaseCoupling + amount * 0.12f).coerceIn(0f, 1f))
                    7 -> p.copy(partialBloomMs = (p.partialBloomMs + amount * 30f).coerceIn(0f, 180f))
                    8 -> p.copy(spectralShiftHz = (p.spectralShiftHz + amount * 120f).coerceIn(-350f, 700f))
                    else -> p
                }
                kp.copy(additivePatch = q.validated(), pcm = ShortArray(0))
            }
            kp.chipPatch != null -> {
                val p = kp.chipPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(noiseMix = (p.noiseMix + amount * 0.12f).coerceIn(0f, 1f))
                    1 -> p.copy(pitchSweepSemi = (p.pitchSweepSemi + amount * 8f).coerceIn(-24f, 42f))
                    2 -> p.copy(tickRateHz = (p.tickRateHz + amount * 24f).coerceIn(0f, 240f))
                    3 -> {
                        val arpPresets = listOf(intArrayOf(0), intArrayOf(0, 7), intArrayOf(0, 3, 7), intArrayOf(0, 4, 7), intArrayOf(0, 12))
                        val curIdx = arpPresets.indexOfFirst { it.contentEquals(p.arpSemitones) }.let { if (it < 0) 0 else it }
                        val nextIdx = (curIdx + if (amount > 0f) 1 else if (amount < 0f) -1 else 0).mod(arpPresets.size)
                        p.copy(arpSemitones = arpPresets[nextIdx])
                    }
                    4 -> p.copy(dutyCycleEnd = if (p.dutyCycleEnd >= 0f) (p.dutyCycleEnd + amount * 0.10f).coerceIn(0.05f, 0.95f) else p.dutyCycleEnd)
                    5 -> p.copy(filterEnvSemi = (p.filterEnvSemi + amount * 8f).coerceIn(-36f, 48f))
                    6 -> p.copy(bitDepth = (p.bitDepth + if (amount > 0f) 1 else if (amount < 0f) -1 else 0).coerceIn(3, 8))
                    7 -> p.copy(lfsrRateHz = (p.lfsrRateHz + amount * 3000f).coerceIn(300f, 48000f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(chipPatch = q.validated(), pcm = ShortArray(0))
            }
            kp.percPatch != null -> {
                val p = kp.percPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(cavityMix = (p.cavityMix + amount * 0.12f).coerceIn(0f, 1f))
                    1 -> p.copy(slapSnap = (p.slapSnap + amount * 0.12f).coerceIn(0f, 1f))
                    2 -> p.copy(beadDensity = (p.beadDensity + amount * 0.12f).coerceIn(0.05f, 1f))
                    3 -> p.copy(squeezeSemi = (p.squeezeSemi + amount * 4f).coerceIn(-14f, 18f))
                    4 -> p.copy(resonanceQ = (p.resonanceQ + amount * 0.35f).coerceIn(0.6f, 5.5f))
                    5 -> p.copy(toneHz = (p.toneHz * (1f + amount * 0.12f)).coerceIn(650f, 18500f))
                    6 -> p.copy(cavityHz = (p.cavityHz * (1f + amount * 0.12f)).coerceIn(45f, 950f))
                    7 -> p.copy(drive = (p.drive + amount * 0.10f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(percPatch = q.validated(), pcm = ShortArray(0))
            }
            kp.membranePatch != null -> {
                val p = kp.membranePatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(shellResonance = (p.shellResonance + amount * 0.12f).coerceIn(0f, 1f))
                    1 -> p.copy(wireBuzz = (p.wireBuzz + amount * 0.12f).coerceIn(0f, 1f))
                    2 -> p.copy(malletHardness = (p.malletHardness + amount * 0.12f).coerceIn(0.05f, 1f))
                    3 -> p.copy(tensionBloom = (p.tensionBloom + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(strikeRadius = (p.strikeRadius + amount * 0.12f).coerceIn(0.05f, 0.95f))
                    5 -> p.copy(resonanceQ = (p.resonanceQ + amount * 0.35f).coerceIn(0.5f, 6f))
                    6 -> p.copy(rollStrength = (p.rollStrength + amount * 0.12f).coerceIn(0f, 1f))
                    7 -> p.copy(cutoffHz = (p.cutoffHz * (1f + amount * 0.12f)).coerceIn(350f, 16000f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(membranePatch = q.validated(), pcm = ShortArray(0))
            }
            kp.africanPercPatch != null -> {
                val p = kp.africanPercPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(pitchBendSemi = (p.pitchBendSemi + amount * 4f).coerceIn(-18f, 18f))
                    1 -> p.copy(cavityMix = (p.cavityMix + amount * 0.12f).coerceIn(0f, 1f))
                    2 -> p.copy(buzzAmount = (p.buzzAmount + amount * 0.12f).coerceIn(0f, 1f))
                    3 -> p.copy(rattleDensity = (p.rattleDensity + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(cavityHz = (p.cavityHz * (1f + amount * 0.12f)).coerceIn(45f, 950f))
                    5 -> p.copy(cutoffHz = (p.cutoffHz * (1f + amount * 0.12f)).coerceIn(400f, 16000f))
                    6 -> p.copy(resonanceQ = (p.resonanceQ + amount * 0.35f).coerceIn(0.5f, 6f))
                    7 -> p.copy(drive = (p.drive + amount * 0.10f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(africanPercPatch = q.validated(), pcm = ShortArray(0))
            }
            kp.asianPercPatch != null -> {
                val p = kp.asianPercPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(ombakBeatHz = (p.ombakBeatHz + amount * 1.2f).coerceIn(0f, 16f))
                    1 -> p.copy(pitchGlideSemi = (p.pitchGlideSemi + amount * 3f).coerceIn(-16f, 16f))
                    2 -> p.copy(pitchGlideMs = (p.pitchGlideMs + amount * 30f).coerceIn(10f, 450f))
                    3 -> p.copy(barrelResonance = (p.barrelResonance + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(brightness = (p.brightness + amount * 0.12f).coerceIn(0.05f, 1f))
                    5 -> p.copy(cutoffHz = (p.cutoffHz * (1f + amount * 0.12f)).coerceIn(350f, 16000f))
                    6 -> p.copy(resonanceQ = (p.resonanceQ + amount * 0.35f).coerceIn(0.5f, 6f))
                    7 -> p.copy(drive = (p.drive + amount * 0.10f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(asianPercPatch = q.validated(), pcm = ShortArray(0))
            }
            kp.malletPatch != null -> {
                val p = kp.malletPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(malletHardness = (p.malletHardness + amount * 0.12f).coerceIn(0.05f, 1f))
                    1 -> p.copy(strikePosition = (p.strikePosition + amount * 0.08f).coerceIn(0.08f, 0.50f))
                    2 -> p.copy(resonatorMix = (p.resonatorMix + amount * 0.12f).coerceIn(0f, 1f))
                    3 -> p.copy(resonatorQ = (p.resonatorQ + amount * 0.8f).coerceIn(1.5f, 12f))
                    4 -> if (p.buzzControlAvailable) p.copy(buzzAmount = (p.buzzAmount + amount * 0.12f).coerceIn(0f, 1f)) else p
                    5 -> p.copy(woodDamping = (p.woodDamping + amount * 0.12f).coerceIn(0.08f, 0.95f))
                    6 -> p.copy(resonance = (p.resonance + amount * 0.15f).coerceIn(0.5f, 6f))
                    7 -> p.copy(resonatorDetune = (p.resonatorDetune + amount * 0.012f).coerceIn(0.94f, 1.06f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(malletPatch = q.validated(), pcm = ShortArray(0), stereoPcm = null)
            }
            kp.skankPatch != null -> {
                val p = kp.skankPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(strumMs = (p.strumMs + amount * 2.2f).coerceIn(0f, 22f))
                    1 -> p.copy(decayMs = (p.decayMs * (1f + amount * 0.14f)).coerceIn(32f, 750f))
                    2 -> p.copy(toneHz = (p.toneHz * (1f + amount * 0.18f)).coerceIn(400f, 9500f))
                    3 -> p.copy(drive = (p.drive + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(inversion = (p.inversion + if (amount > 0f) 1 else if (amount < 0f) -1 else 0).coerceIn(0, 2))
                    5 -> p.copy(detuneCents = (p.detuneCents + amount * 2.5f).coerceIn(0f, 28f))
                    6 -> p.copy(brightness = (p.brightness + amount * 0.12f).coerceIn(0.05f, 1f))
                    7 -> p.copy(voicing = (p.voicing + if (amount > 0f) 1 else if (amount < 0f) -1 else 0).coerceIn(0, ReggaeSkankSynth.VOICING_NAMES.lastIndex))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0.08f, 1f))
                    else -> p
                }
                val validated = q.validated()
                val name = if (parameter == 7) validated.formattedName() else kp.name
                kp.copy(name = name, skankPatch = validated, pcm = ShortArray(0), stereoPcm = null)
            }
            kp.sfxPatch != null -> {
                val p = kp.sfxPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(freqHz = (p.freqHz * (1f + amount * 0.18f)).coerceIn(80f, 6400f))
                    1 -> p.copy(endFreqHz = (p.endFreqHz * (1f + amount * 0.18f)).coerceIn(40f, 6400f))
                    2 -> p.copy(decayMs = (p.decayMs * (1f + amount * 0.16f)).coerceIn(40f, 1800f))
                    3 -> p.copy(lfoRateHz = (p.lfoRateHz * (1f + amount * 0.20f)).coerceIn(0.2f, 28f))
                    4 -> p.copy(lfoDepth = (p.lfoDepth + amount * 0.12f).coerceIn(0f, 1f))
                    5 -> p.copy(toneHz = (p.toneHz * (1f + amount * 0.18f)).coerceIn(350f, 12000f))
                    6 -> p.copy(resonance = (p.resonance + amount * 0.10f).coerceIn(0f, 0.90f))
                    7 -> p.copy(drive = (p.drive + amount * 0.12f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0.08f, 1f))
                    else -> p
                }.validated()
                val name = if (parameter == 0) q.formattedName() else kp.name
                kp.copy(name = name, sfxPatch = q, pcm = ShortArray(0), stereoPcm = null)
            }
            kp.arcadePatch != null -> {
                val p = kp.arcadePatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(freqHz = (p.freqHz * (1f + amount * 0.18f)).coerceIn(65f, 4800f))
                    1 -> p.copy(decayMs = (p.decayMs * (1f + amount * 0.16f)).coerceIn(35f, 1600f))
                    2 -> p.copy(arpRateHz = (p.arpRateHz * (1f + amount * 0.20f)).coerceIn(3f, 60f))
                    3 -> p.copy(duty = (p.duty + amount * 0.125f).coerceIn(0.125f, 0.75f))
                    4 -> p.copy(bits = (p.bits + (if (amount > 0f) 1 else if (amount < 0f) -1 else 0)).coerceIn(3, 12))
                    5 -> p.copy(toneHz = (p.toneHz * (1f + amount * 0.18f)).coerceIn(450f, 14000f))
                    6 -> p.copy(noiseMix = (p.noiseMix + amount * 0.12f).coerceIn(0f, 1f))
                    7 -> p.copy(drive = (p.drive + amount * 0.12f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0.08f, 1f))
                    else -> p
                }.validated()
                val name = if (parameter == 0) q.formattedName() else kp.name
                kp.copy(name = name, arcadePatch = q, pcm = ShortArray(0), stereoPcm = null)
            }
            kp.glitchPatch != null -> {
                val p = kp.glitchPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(freqHz = (p.freqHz * (1f + amount * 0.18f)).coerceIn(80f, 8000f))
                    1 -> p.copy(decayMs = (p.decayMs * (1f + amount * 0.16f)).coerceIn(40f, 1600f))
                    2 -> p.copy(rateHz = (p.rateHz * (1f + amount * 0.20f)).coerceIn(4f, 90f))
                    3 -> p.copy(crush = (p.crush + amount * 0.12f).coerceIn(0f, 1f))
                    4 -> p.copy(bits = (p.bits + (if (amount > 0f) 1 else if (amount < 0f) -1 else 0)).coerceIn(3, 12))
                    5 -> p.copy(toneHz = (p.toneHz * (1f + amount * 0.18f)).coerceIn(400f, 14000f))
                    6 -> p.copy(noiseMix = (p.noiseMix + amount * 0.12f).coerceIn(0f, 1f))
                    7 -> p.copy(drive = (p.drive + amount * 0.12f).coerceIn(0f, 1f))
                    8 -> p.copy(level = (p.level + amount * 0.12f).coerceIn(0.08f, 1f))
                    else -> p
                }.validated()
                val name = if (parameter == 0) q.formattedName() else kp.name
                kp.copy(name = name, glitchPatch = q, pcm = ShortArray(0), stereoPcm = null)
            }
            kp.vintageDrumPatch != null -> {
                val p = kp.vintageDrumPatch ?: return kp
                val q = when (parameter) {
                    0 -> p.copy(pitchSemitones = (p.pitchSemitones + amount * 2f).coerceIn(-12f, 12f))
                    1 -> p.copy(decayScale = (p.decayScale + amount * 0.10f).coerceIn(0.10f, 1f))
                    2 -> p.copy(toneScale = (p.toneScale + amount * 0.12f).coerceIn(0.25f, 4f))
                    3 -> p.copy(drive = (p.drive + amount * 0.08f).coerceIn(0f, 0.60f))
                    4 -> p.copy(transientPunch = (p.transientPunch + amount * 0.12f).coerceIn(-1f, 1f))
                    5 -> p.copy(resonance = (p.resonance + amount * 0.10f).coerceIn(-0.5f, 0.5f))
                    6 -> p.copy(characterA = (p.characterA + amount * 0.12f).coerceIn(0f, 1f))
                    7 -> p.copy(characterB = (p.characterB + amount * 0.12f).coerceIn(0f, 1f))
                    else -> p
                }
                kp.copy(vintageDrumPatch = q.validated(), pcm = ShortArray(0), preserveRenderedAudio = false)
            }
            else -> kp
        }
        return updated
    }

    fun applyPadTweak(
        kp: KitPad,
        pitchDeltaSemis: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        punchDelta: Float,
        resDelta: Float,
        articulation: VoiceArticulation?,
        handPercArticulation: HandPercArticulation?,
        checkCancel: () -> Unit
    ): KitPad {
        val pitchRatio = 2.0.pow(pitchDeltaSemis / 12.0).toFloat()
        val subDecayMult = sqrt(decayMult.toDouble()).toFloat()
        val subToneMult = sqrt(toneMult.toDouble()).toFloat()
        val toneTilt = toneMult - 1f
        val drumPatch = kp.drumPatch
        val sub808Patch = kp.sub808Patch
        val fmPatch = kp.fmPatch
        val modalPatch = kp.modalPatch
        val chipPatch = kp.chipPatch
        val additivePatch = kp.additivePatch
        val percPatch = kp.percPatch
        val vintageDrumPatch = kp.vintageDrumPatch
        val membranePatch = kp.membranePatch
        val africanPercPatch = kp.africanPercPatch
        val asianPercPatch = kp.asianPercPatch
        val malletPatch = kp.malletPatch
            val updatedKitPad: KitPad = when {
                drumPatch != null -> {
                    val p = drumPatch.copy(
                        articulation = articulation ?: drumPatch.articulation,
                        pitchHz = drumPatch.pitchHz * pitchRatio,
                        decayMs = drumPatch.decayMs * decayMult,
                        noiseDecayMs = if (drumPatch.noiseDecayMs > 0f) drumPatch.noiseDecayMs * decayMult else 0f,
                        pitchDecayMs = drumPatch.pitchDecayMs * subDecayMult,
                        filterDecayMs = drumPatch.filterDecayMs * subDecayMult,
                        toneHz = drumPatch.toneHz * toneMult,
                        filterEnvSemi = drumPatch.filterEnvSemi + toneTilt * 10f,
                        drive = drumPatch.drive + driveDelta,
                        bridgeMix = if (drumPatch.rhythmModel == VaRhythmModel.SDSV) 0f else drumPatch.bridgeMix + driveDelta * 0.25f,
                        transientPunch = drumPatch.transientPunch + punchDelta,
                        snareSnappy = drumPatch.snareSnappy + punchDelta * 0.6f,
                        sweep = drumPatch.sweep + punchDelta * 0.35f,
                        resonance = drumPatch.resonance + resDelta
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                sub808Patch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val oldRoot = sub808Patch.rootNote
                    val newRoot = (oldRoot + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                    val oldGlideFrom = sub808Patch.glideFromNote
                    val newGlideFrom = oldGlideFrom?.let { (it + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) }
                    val p = sub808Patch.copy(
                        rootNote = newRoot,
                        glideFromNote = newGlideFrom,
                        decayMs = sub808Patch.decayMs * decayMult,
                        releaseMs = sub808Patch.releaseMs * subDecayMult,
                        filterDecayMs = sub808Patch.filterDecayMs * subDecayMult,
                        toneHz = sub808Patch.toneHz * toneMult,
                        filterEnvSemi = sub808Patch.filterEnvSemi + toneTilt * 10f,
                        secondHarmonic = sub808Patch.secondHarmonic + toneTilt * 0.14f,
                        waveShapeMix = sub808Patch.waveShapeMix + toneTilt * 0.12f,
                        drive = sub808Patch.drive + driveDelta,
                        subHarmonicShape = (sub808Patch.subHarmonicShape + driveDelta * 0.25f).coerceIn(0f, 1f),
                        transientPunch = sub808Patch.transientPunch + punchDelta,
                        punchSemi = sub808Patch.punchSemi + punchDelta * 12f,
                        clickLevel = sub808Patch.clickLevel + punchDelta * 0.5f,
                        accent = if (sub808Patch.accent > 0f || sub808Patch.ladderFilter) {
                            (sub808Patch.accent + punchDelta * 0.35f).coerceIn(0f, 1f)
                        } else sub808Patch.accent,
                        resonance = sub808Patch.resonance + resDelta
                    ).validated()
                    val updatedName = if (semiInt != 0) {
                        var nm = kp.name
                        if (oldGlideFrom != null && newGlideFrom != null) {
                            nm = nm.replace(
                                "${Sub808Synth.noteName(oldGlideFrom)}>${Sub808Synth.noteName(oldRoot)}",
                                "${Sub808Synth.noteName(newGlideFrom)}>${Sub808Synth.noteName(newRoot)}"
                            )
                        } else {
                            nm = nm.replace(Sub808Synth.noteName(oldRoot), Sub808Synth.noteName(newRoot))
                        }
                        nm
                    } else kp.name
                    kp.copy(name = updatedName, sub808Patch = p, pcm = ShortArray(0))
                }
                fmPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(fmPatch.carrierHz / 440.0)).roundToInt()
                    val notePrefix = listOf("FM Kick ", "FMKick ", "FM Log ", "FMLog ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = fmPatch.copy(
                        articulation = articulation ?: fmPatch.articulation,
                        carrierHz = fmPatch.carrierHz * pitchRatio,
                        decayMs = fmPatch.decayMs * decayMult,
                        mod1DecayMs = fmPatch.mod1DecayMs * subDecayMult,
                        mod2DecayMs = fmPatch.mod2DecayMs * subDecayMult,
                        op4DecayMs = fmPatch.op4DecayMs * subDecayMult,
                        fbDecayMs = fmPatch.fbDecayMs * subDecayMult,
                        noiseDecayMs = if (subDecayMult == 1f) fmPatch.noiseDecayMs
                            else (if (fmPatch.noiseDecayMs > 0f) fmPatch.noiseDecayMs else fmPatch.decayMs) * subDecayMult,
                        toneHz = fmPatch.toneHz * toneMult,
                        mod1Index = fmPatch.mod1Index * subToneMult,
                        mod2Index = fmPatch.mod2Index * subToneMult,
                        op4Index = if (fmPatch.op4Index > 0f) fmPatch.op4Index * subToneMult else 0f,
                        filterEnvSemi = fmPatch.filterEnvSemi + toneTilt * 10f + resDelta * 2.5f,
                        drive = fmPatch.drive + driveDelta,
                        feedback = fmPatch.feedback + driveDelta * 0.25f,
                        transientPunch = fmPatch.transientPunch + punchDelta,
                        transientIndexBoost = (fmPatch.transientIndexBoost + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = if (fmPatch.pitchSweepSemi >= 0f && punchDelta < 0f) {
                            (fmPatch.pitchSweepSemi + punchDelta * 14f).coerceAtLeast(0f)
                        } else {
                            fmPatch.pitchSweepSemi + punchDelta * 14f
                        },
                        resonance = fmPatch.resonance + resDelta
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, fmPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.hybridPatch != null -> {
                    val h = kp.hybridPatch ?: return kp
                    val p = h.copy(
                        baseHz = (h.baseHz * pitchRatio).coerceIn(28f, 14000f),
                        decayMs = (h.decayMs * decayMult).coerceIn(20f, 2400f),
                        toneHz = (h.toneHz * toneMult).coerceIn(120f, 19000f),
                        grit = (h.grit + driveDelta).coerceIn(0f, 1f),
                        attackMix = (h.attackMix + punchDelta * 0.5f).coerceIn(0f, 1f),
                        filterQ = (h.filterQ + resDelta * 1.2f).coerceIn(0.5f, 6.5f)
                    )
                    kp.copy(hybridPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                modalPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(modalPatch.fundamentalHz / 440.0)).roundToInt()
                    val notePrefix = listOf("MdlKick ", "Taiko ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = modalPatch.copy(
                        articulation = articulation ?: modalPatch.articulation,
                        fundamentalHz = modalPatch.fundamentalHz * pitchRatio,
                        decayMs = modalPatch.decayMs * decayMult,
                        wireDecayMs = modalPatch.wireDecayMs * subDecayMult,
                        toneHz = modalPatch.toneHz * toneMult,
                        malletHardness = modalPatch.malletHardness + toneTilt * 0.35f + punchDelta * 0.6f,
                        damping = modalPatch.damping - toneTilt * 0.25f,
                        resonanceQ = modalPatch.resonanceQ * subDecayMult * (1f + resDelta * 0.45f).coerceIn(0.55f, 1.8f),
                        drive = modalPatch.drive + driveDelta,
                        waveguideFeedback = modalPatch.waveguideFeedback + driveDelta * 0.04f,
                        transientPunch = modalPatch.transientPunch + punchDelta,
                        pitchBendSemi = modalPatch.pitchBendSemi + punchDelta * 6f
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, modalPatch = p, pcm = ShortArray(0))
                }
                chipPatch != null -> {
                    val orig = chipPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.baseHz / 440.0)).roundToInt()
                    val notePrefix = listOf("Shatta DPCM ", "Shatta TriKick ", "Shatta PulseKick ", "DPCM ", "TriKick ", "PulseKick ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val noiseOnly = orig.waveform.isNoiseOnly
                    val registerApu = orig.usesRegisterChip
                    val clockSteps = when {
                        noiseOnly -> pitchDeltaSemis.roundToInt()
                        orig.waveform == ChipWaveform.HYBRID_TRI_LFSR -> toneMult.compareTo(1f)
                        else -> 0
                    }
                    val noiseRate = when {
                        orig.sid6581 || orig.sid8580 -> orig.lfsrRateHz * (if (noiseOnly) pitchRatio else 1f)
                        registerApu && clockSteps == 0 -> orig.lfsrRateHz
                        orig.dmgApu -> DmgChipKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.megaDrivePsg -> MegaDrivePsgKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.saa1099 -> Saa1099Kit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.amigaPaula -> AmigaPaulaKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.pokeyProgramVersion != 0 -> AtariPokeyKit.stepNoiseClock(orig, clockSteps)
                        orig.nesProgramVersion != 0 -> NesChipKit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.ay38910 -> Ay38910Kit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        orig.huc6280 -> Huc6280Kit.stepNoiseClock(orig.lfsrRateHz, clockSteps)
                        else -> orig.lfsrRateHz * subToneMult * (if (noiseOnly) pitchRatio else 1f)
                    }
                    val nextSweep = if (orig.pokeyProgramVersion == 0 && punchDelta != 0f &&
                        (abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM)
                    ) {
                        val sw = orig.pitchSweepSemi + punchDelta * 14f
                        when {
                            orig.pitchSweepSemi > 0f -> sw.coerceAtLeast(0f)
                            orig.pitchSweepSemi < 0f -> sw.coerceAtMost(0f)
                            else -> sw.coerceAtLeast(0f)
                        }
                    } else orig.pitchSweepSemi
                    val resEnvBoost = if (resDelta != 0f && (orig.sidNonlinearFilter || kotlin.math.abs(orig.filterEnvSemi) > 0.1f)) {
                        resDelta * 3.0f
                    } else 0f
                    val p = orig.copy(
                        articulation = articulation ?: orig.articulation,
                        baseHz = if (registerApu && noiseOnly) orig.baseHz else orig.baseHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        pitchDecayMs = orig.pitchDecayMs * subDecayMult,
                        toneHz = if (registerApu && !orig.sid6581 && !orig.sid8580 && !orig.amigaPaula && !orig.saa1099) orig.toneHz else orig.toneHz * toneMult,
                        lfsrRateHz = noiseRate,
                        noiseMix = if (orig.hasRegisterNoiseBlend) orig.noiseMix + driveDelta else orig.noiseMix,
                        filterEnvSemi = if (registerApu && !orig.sid6581 && !orig.sid8580) orig.filterEnvSemi else orig.filterEnvSemi + toneTilt * 10f + resEnvBoost,
                        drive = if (registerApu || orig.hasRegisterNoiseBlend) orig.drive else orig.drive + driveDelta,
                        transientPunch = if (registerApu) orig.transientPunch else orig.transientPunch + punchDelta,
                        pitchSweepSemi = nextSweep,
                        resonance = if (registerApu && !orig.sid6581 && !orig.sid8580) orig.resonance else orig.resonance + resDelta
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.baseHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, chipPatch = p, pcm = ShortArray(0))
                }
                additivePatch != null -> {
                    val orig = additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val combCoupled = orig.combDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val formantCoupled = orig.formantDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val stretchCoupled = orig.harmonicStretch > 0.05f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val nextStretch = if (stretchCoupled) {
                        val s = orig.harmonicStretch + driveDelta * 0.25f
                        if (orig.harmonicStretch >= 0f) s.coerceAtLeast(0f) else s
                    } else orig.harmonicStretch
                    val nextCoupling = if (orig.phaseCoupling > 0.01f || orig.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                        (orig.phaseCoupling + driveDelta * 0.35f).coerceIn(0f, 1f)
                    } else orig.phaseCoupling
                    val nextSweep = if (kotlin.math.abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM) {
                        val sw = orig.pitchSweepSemi + punchDelta * 12f
                        if (orig.pitchSweepSemi >= 0f) sw.coerceAtLeast(0f) else sw
                    } else orig.pitchSweepSemi
                    val p = orig.copy(
                        articulation = articulation ?: orig.articulation,
                        fundamentalHz = orig.fundamentalHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        noiseDecayMs = orig.noiseDecayMs * subDecayMult,
                        toneHz = orig.toneHz * toneMult,
                        spectralTilt = orig.spectralTilt + toneTilt * 0.45f,
                        highPartialDecayExp = orig.highPartialDecayExp / subDecayMult.coerceIn(0.6f, 1.5f),
                        combDepth = if (combCoupled) orig.combDepth + resDelta * 0.14f else orig.combDepth,
                        formantCenter = if (formantCoupled) orig.formantCenter + resDelta * 1.1f else orig.formantCenter,
                        formantDepth = if (formantCoupled) orig.formantDepth + resDelta * 0.10f else orig.formantDepth,
                        drive = orig.drive + driveDelta,
                        harmonicStretch = nextStretch,
                        phaseCoupling = nextCoupling,
                        transientPunch = orig.transientPunch + punchDelta,
                        malletHardness = (orig.malletHardness + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = nextSweep,
                        resonance = orig.resonance + resDelta
                    ).validated()
                    val updatedName = if (namedNote && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        "Add Kk " + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, additivePatch = p, pcm = ShortArray(0))
                }
                percPatch != null -> {
                    val p = percPatch.copy(
                        articulation = handPercArticulation ?: percPatch.articulation,
                        carrierHz = percPatch.carrierHz * pitchRatio,
                        cavityHz = percPatch.cavityHz * pitchRatio,
                        decayMs = percPatch.decayMs * decayMult,
                        toneHz = percPatch.toneHz * toneMult,
                        drive = percPatch.drive + driveDelta,
                        slapSnap = percPatch.slapSnap + punchDelta,
                        cavityMix = (percPatch.cavityMix + resDelta * 0.08f).coerceIn(0f, 1f),
                        resonanceQ = percPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(percPatch.carrierHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, percPatch = p, pcm = ShortArray(0))
                }
                vintageDrumPatch != null -> {
                    val stored = vintageDrumPatch
                    val patch = stored.copy(
                        pitchSemitones = stored.pitchSemitones + pitchDeltaSemis,
                        decayScale = stored.decayScale * decayMult,
                        toneScale = stored.toneScale * toneMult,
                        drive = stored.drive + driveDelta,
                        transientPunch = stored.transientPunch + punchDelta,
                        resonance = stored.resonance + resDelta
                    ).validated()
                    if (patch == stored) return kp
                    kp.copy(vintageDrumPatch = patch, pcm = ShortArray(0), preserveRenderedAudio = false)
                }
                membranePatch != null -> {
                    val p = membranePatch.copy(
                        fundamentalHz = membranePatch.fundamentalHz * pitchRatio,
                        decayMs = membranePatch.decayMs * decayMult,
                        wireDecayMs = if (membranePatch.wireDecayMs > 0f) membranePatch.wireDecayMs * decayMult else 0f,
                        cutoffHz = membranePatch.cutoffHz * toneMult,
                        drive = membranePatch.drive + driveDelta,
                        malletHardness = membranePatch.malletHardness + punchDelta,
                        resonanceQ = membranePatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(membranePatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, membranePatch = p, pcm = ShortArray(0))
                }
                africanPercPatch != null -> {
                    val p = africanPercPatch.copy(
                        fundamentalHz = africanPercPatch.fundamentalHz * pitchRatio,
                        cavityHz = africanPercPatch.cavityHz * pitchRatio,
                        decayMs = africanPercPatch.decayMs * decayMult,
                        cutoffHz = africanPercPatch.cutoffHz * toneMult,
                        drive = africanPercPatch.drive + driveDelta,
                        buzzAmount = africanPercPatch.buzzAmount + punchDelta,
                        resonanceQ = africanPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(africanPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, africanPercPatch = p, pcm = ShortArray(0))
                }
                asianPercPatch != null -> {
                    val p = asianPercPatch.copy(
                        fundamentalHz = asianPercPatch.fundamentalHz * pitchRatio,
                        decayMs = asianPercPatch.decayMs * decayMult,
                        cutoffHz = asianPercPatch.cutoffHz * toneMult,
                        drive = asianPercPatch.drive + driveDelta,
                        resonanceQ = asianPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(asianPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, asianPercPatch = p.withPunchDelta(punchDelta), pcm = ShortArray(0))
                }
                malletPatch != null -> {
                    val orig = malletPatch
                    val toneTilt = if (toneMult != 1f && toneMult > 0f) kotlin.math.ln(toneMult.toDouble()).toFloat() else 0f
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchRatio,
                        lowerBarHz = orig.lowerBarHz * pitchRatio,
                        upperBarHz = orig.upperBarHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        woodDamping = orig.woodDamping - toneTilt * 0.16f,
                        drive = orig.drive + driveDelta,
                        malletHardness = orig.malletHardness + punchDelta,
                        resonatorMix = orig.resonatorMix + resDelta * 0.30f,
                        resonatorQ = orig.resonatorQ + resDelta * 1.4f
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) orig.retunedName(kp.name, p.fundamentalHz) else kp.name
                    kp.copy(name = newName, malletPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.skankPatch != null -> {
                    val orig = kp.skankPatch ?: return kp
                    val p = orig.copy(
                        rootMidi = (orig.rootMidi + kotlin.math.round(pitchDeltaSemis).toInt()).coerceIn(43, 76),
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        drive = orig.drive + driveDelta,
                        strumMs = orig.strumMs - punchDelta * 6f,
                        detuneCents = orig.detuneCents + resDelta * 4f
                    ).validated()
                    val name = if (pitchDeltaSemis != 0f) p.formattedName() else kp.name
                    kp.copy(name = name, skankPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.sfxPatch != null -> {
                    val orig = kp.sfxPatch ?: return kp
                    val p = orig.copy(
                        freqHz = (orig.freqHz * pitchRatio).coerceIn(80f, 6400f),
                        endFreqHz = (orig.endFreqHz * pitchRatio).coerceIn(40f, 6400f),
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        drive = orig.drive + driveDelta,
                        lfoDepth = orig.lfoDepth + punchDelta * 0.25f,
                        resonance = orig.resonance + resDelta * 0.18f
                    ).validated()
                    val name = if (pitchDeltaSemis != 0f) p.formattedName() else kp.name
                    kp.copy(name = name, sfxPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.arcadePatch != null -> {
                    val orig = kp.arcadePatch ?: return kp
                    val p = orig.copy(
                        freqHz = (orig.freqHz * pitchRatio).coerceIn(65f, 4800f),
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        drive = orig.drive + driveDelta,
                        bits = (orig.bits - (punchDelta * 3f).roundToInt()).coerceIn(3, 12),
                        noiseMix = orig.noiseMix + resDelta * 0.20f
                    ).validated()
                    val name = if (pitchDeltaSemis != 0f) p.formattedName() else kp.name
                    kp.copy(name = name, arcadePatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.glitchPatch != null -> {
                    val orig = kp.glitchPatch ?: return kp
                    val p = orig.copy(
                        freqHz = (orig.freqHz * pitchRatio).coerceIn(80f, 8000f),
                        decayMs = orig.decayMs * decayMult,
                        toneHz = orig.toneHz * toneMult,
                        drive = orig.drive + driveDelta,
                        crush = (orig.crush + punchDelta * 0.25f).coerceIn(0f, 1f),
                        noiseMix = orig.noiseMix + resDelta * 0.20f
                    ).validated()
                    val name = if (pitchDeltaSemis != 0f) p.formattedName() else kp.name
                    kp.copy(name = name, glitchPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                else -> {
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitchRatio, decayMult, toneMult, driveDelta, checkCancel, resDelta) }
                }
            }

        return updatedKitPad
    }

    fun mutatePad(
        kp: KitPad,
        tab: Int,
        canChangeArticulation: Boolean,
        rng: Random,
        newSeed: Int,
        strength: Float = 1f,
        checkCancel: () -> Unit
    ): KitPad {
        fun drift(lo: Double = 0.90, hi: Double = 1.10): Float = 1f + (rng.nextDouble(lo, hi).toFloat() - 1f) * strength
        fun delta(span: Double = 0.08): Float = rng.nextDouble(-span, span).toFloat() * strength
        val drumPatch = kp.drumPatch
        val sub808Patch = kp.sub808Patch
        val fmPatch = kp.fmPatch
        val modalPatch = kp.modalPatch
        val chipPatch = kp.chipPatch
        val additivePatch = kp.additivePatch
        val percPatch = kp.percPatch
        val vintageDrumPatch = kp.vintageDrumPatch
        val membranePatch = kp.membranePatch
        val africanPercPatch = kp.africanPercPatch
        val asianPercPatch = kp.asianPercPatch
        val malletPatch = kp.malletPatch
            val mutatedPad: KitPad = when {
                drumPatch != null -> {
                    val orig = drumPatch
                    val is606 = orig.rhythmModel == VaRhythmModel.TR606
                    val is808 = orig.rhythmModel == VaRhythmModel.TR808
                    val is909 = orig.rhythmModel == VaRhythmModel.TR909
                    val isSds = orig.rhythmModel == VaRhythmModel.SDSV
                    val validArts = orig.voice.articulations()
                    val nextArt = if (!is606 && canChangeArticulation && validArts.size > 1 && rng.nextInt(8) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val lockPitch = (orig.voice == DrumVoice.TOM && orig.rhythmModel != null) ||
                        (is808 && orig.voice == DrumVoice.PERC && orig.percMode == PercMode.CONGA)
                    val p = if (is606) {
                        orig.copy(
                            pitchHz = if (lockPitch) orig.pitchHz else orig.pitchHz * drift(0.92, 1.08),
                            decayMs = orig.decayMs * drift(0.84, 1.18),
                            toneHz = orig.toneHz * drift(0.84, 1.18),
                            drive = orig.drive + delta(0.10),
                            noise = (orig.noise + delta(0.12)).coerceIn(0f, 1f),
                            attackMs = (orig.attackMs * drift(0.86, 1.16)).coerceIn(0.1f, 30f),
                            transientPunch = orig.transientPunch + delta(0.12),
                            bellDamping = (orig.bellDamping + delta(0.12)).coerceIn(0f, 1f)
                        ).validated()
                    } else {
                        val nextSnappy = if (orig.voice == DrumVoice.SNARE) {
                            val raw = orig.snareSnappy + delta(0.12)
                            if (is909 && orig.snareSnappy <= 0.43f) raw.coerceIn(0.15f, 0.43f) else raw
                        } else orig.snareSnappy
                        val nextFEnv = if ((is808 || is909) && orig.filterEnvSemi == 0f) 0f
                            else orig.filterEnvSemi + rng.nextDouble(-5.0, 5.0).toFloat() * strength
                        orig.copy(
                            pitchHz = if (lockPitch) orig.pitchHz else orig.pitchHz * drift(0.92, 1.08),
                            decayMs = orig.decayMs * drift(0.84, 1.18),
                            noiseDecayMs = if (orig.noiseDecayMs > 0f) orig.noiseDecayMs * drift(0.84, 1.18) else 0f,
                            sweep = orig.sweep + delta(0.11),
                            toneHz = orig.toneHz * drift(0.84, 1.18),
                            resonance = orig.resonance * drift(0.86, 1.16),
                            filterEnvSemi = nextFEnv,
                            bridgeMix = if (isSds || is909) orig.bridgeMix.let { if (isSds) 0f else it } else orig.bridgeMix + delta(0.12),
                            noiseColorQ = (orig.noiseColorQ + delta(0.45)).coerceIn(0f, 6f),
                            drive = orig.drive + delta(0.10),
                            clickLevel = if (orig.clickType != Sub808Click.NONE) (orig.clickLevel + delta(0.16)).coerceIn(0f, 1f) else orig.clickLevel,
                            transientPunch = orig.transientPunch + delta(0.12),
                            snareSnappy = nextSnappy,
                            clapSpreadMs = orig.clapSpreadMs * drift(0.88, 1.14),
                            bellRatio = if (orig.voice == DrumVoice.COWBELL) orig.bellRatio * drift(0.95, 1.06) else orig.bellRatio,
                            articulation = nextArt,
                            seed = newSeed
                        ).validated()
                    }
                    kp.copy(drumPatch = p, pcm = ShortArray(0), stereoPcm = kp.stereoPcm?.let { ShortArray(0) })
                }
                sub808Patch != null -> {
                    val p = sub808Patch.copy(
                        tuneCents = sub808Patch.tuneCents + rng.nextDouble(-12.0, 12.0).toFloat(),
                        decayMs = sub808Patch.decayMs * drift(0.86, 1.16),
                        releaseMs = sub808Patch.releaseMs * drift(0.88, 1.14),
                        toneHz = sub808Patch.toneHz * drift(0.86, 1.16),
                        resonance = sub808Patch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = sub808Patch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        secondHarmonic = sub808Patch.secondHarmonic + delta(0.08),
                        thirdHarmonic = sub808Patch.thirdHarmonic + delta(0.06),
                        subOsc = sub808Patch.subOsc + delta(0.08),
                        subHarmonicShape = sub808Patch.subHarmonicShape + delta(0.08),
                        waveShapeMix = sub808Patch.waveShapeMix + delta(0.10),
                        detuneCents = if (sub808Patch.detuneCents > 0f) sub808Patch.detuneCents * drift(0.85, 1.18) else 0f,
                        accent = if (sub808Patch.accent > 0f || sub808Patch.ladderFilter) sub808Patch.accent + delta(0.10) else 0f,
                        drive = sub808Patch.drive + delta(0.08),
                        punchSemi = sub808Patch.punchSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        transientPunch = sub808Patch.transientPunch + delta(0.10)
                    ).validated()
                    kp.copy(sub808Patch = p, pcm = ShortArray(0))
                }
                fmPatch != null -> {
                    val orig = fmPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.carrierHz / 440.0)).roundToInt()
                    val namedNote = listOf("FM Kick ", "FMKick ", "FM Log ", "FMLog ").any { kp.name == it + Sub808Synth.noteName(nominalMidi) }
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(8) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextAlg = orig.algorithm
                    val nextMod1Ratio = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) {
                        orig.mod1Ratio * drift(0.82, 1.24)
                    } else orig.mod1Ratio
                    val nextMod2Ratio = if (orig.voice != DrumVoice.KICK && rng.nextInt(4) == 0) {
                        orig.mod2Ratio * drift(0.84, 1.22)
                    } else orig.mod2Ratio
                    val p = orig.copy(
                        carrierHz = if (namedNote) orig.carrierHz else orig.carrierHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        algorithm = nextAlg,
                        operatorWaveform = if (orig.refined) orig.operatorWaveform else orig.operatorShape(2).waveform,
                        operator2 = orig.operator2,
                        mod1Ratio = nextMod1Ratio,
                        mod1Index = orig.mod1Index * drift(0.80, 1.24),
                        mod1DecayMs = orig.mod1DecayMs * drift(0.84, 1.18),
                        mod2Ratio = nextMod2Ratio,
                        mod2Index = orig.mod2Index * drift(0.80, 1.24),
                        mod2DecayMs = orig.mod2DecayMs * drift(0.84, 1.18),
                        op4Index = if (orig.op4Index > 0f) orig.op4Index * drift(0.82, 1.22) else 0f,
                        feedback = orig.feedback + delta(0.12),
                        pitchSweepSemi = if (orig.pitchSweepSemi != 0f ||
                            orig.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.SNARE, DrumVoice.PERC)
                        ) {
                            val drifted = orig.pitchSweepSemi + rng.nextDouble(-4.0, 4.0).toFloat() * strength
                            if (orig.pitchSweepSemi >= 0f) drifted.coerceAtLeast(0f) else drifted
                        } else {
                            0f
                        },
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        resonance = orig.resonance * drift(0.90, 1.16),
                        filterEnvSemi = orig.filterEnvSemi + rng.nextDouble(-4.5, 4.5).toFloat() * strength,
                        drive = orig.drive + delta(0.10),
                        driveCharacter = orig.driveCharacter,
                        opDetuneCents = (orig.opDetuneCents + rng.nextDouble(-3.0, 5.0).toFloat() * strength).coerceIn(0f, 35f),
                        transientIndexBoost = (orig.transientIndexBoost + delta(0.18)).coerceIn(0f, 1f),
                        modPitchSweepSemi = if (orig.modPitchSweepSemi != 0f) {
                            (orig.modPitchSweepSemi + rng.nextDouble(-4.0, 4.0).toFloat() * strength).coerceIn(-36f, 48f)
                        } else 0f,
                        formantMix = if (orig.formantMix > 0f) (orig.formantMix + delta(0.12)).coerceIn(0f, 1f) else 0f,
                        vactrolLpg = if (orig.vactrolLpg > 0f) (orig.vactrolLpg + delta(0.14)).coerceIn(0f, 1f) else 0f,
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(fmPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.hybridPatch != null -> {
                    val h = kp.hybridPatch ?: return kp
                    val tuned = h.voice == DrumVoice.TOM || h.voice == DrumVoice.KICK ||
                        h.voice == DrumVoice.CLOSED_HAT || h.voice == DrumVoice.OPEN_HAT || h.voice == DrumVoice.SNARE
                    // LOG is a tuned bass voice, outside the ordinary tom gestures.
                    val choices = if (h.voice != DrumVoice.TOM) h.strokes.size
                        else if (h.stroke == 3) 1 else 3
                    val change = choices > 1 && canChangeArticulation && (strength >= 1f || rng.nextInt(3) == 0)
                    val p = h.copy(
                        stroke = if (change) (h.stroke + rng.nextInt(1, choices)) % choices else h.stroke,
                        baseHz = if (tuned) h.baseHz else h.baseHz * drift(.92, 1.08),
                        decayMs = h.decayMs * drift(.78, if (h.voice == DrumVoice.KICK || h.voice == DrumVoice.SNARE) 1.05 else 1.22),
                        toneHz = h.toneHz * drift(.72, 1.34),
                        bodyMix = (h.bodyMix + delta(0.125)).coerceIn(0f, 1f),
                        attackMix = (h.attackMix + delta(0.14)).coerceIn(0f, 1f),
                        noiseMix = (h.noiseMix + delta(0.14)).coerceIn(0f, 1f),
                        combMix = (h.combMix + delta(0.11)).coerceIn(0f, 1f),
                        filterQ = (h.filterQ + delta(0.4)).coerceIn(0.5f, 6.5f),
                        grit = (h.grit + delta(0.12)).coerceIn(0f, 1f),
                        fmRatio = (h.fmRatio + delta(0.325)).coerceIn(0.5f, 9.5f),
                        fmIndex = (h.fmIndex + delta(0.7)).coerceIn(0f, 10f),
                        microDelayMs = (h.microDelayMs + delta(2.0)).coerceIn(0f, 18f),
                        seed = newSeed
                    ).validated()
                    kp.copy(hybridPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                modalPatch != null -> {
                    val orig = modalPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = listOf("MdlKick ", "Taiko ", "Bodhran ", "JazzBd ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(8) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextGeo = orig.geometry
                    val nextExciter = orig.exciter
                    val p = orig.copy(
                        fundamentalHz = if (namedNote) orig.fundamentalHz else orig.fundamentalHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        geometry = nextGeo,
                        exciter = nextExciter,
                        resonanceQ = orig.resonanceQ * drift(0.84, 1.18),
                        malletHardness = orig.malletHardness + delta(0.14),
                        damping = orig.damping + delta(0.12),
                        strikePosition = orig.strikePosition + delta(0.09),
                        stiffness = (orig.stiffness + delta(0.015)).coerceIn(0f, 0.15f),
                        pitchBendSemi = orig.pitchBendSemi + rng.nextDouble(-3.0, 3.0).toFloat(),
                        waveguideMix = when {
                            orig.waveguideMix > 0f -> orig.waveguideMix + delta(0.12)
                            nextExciter == ModalExciter.PLUCK_WAVEGUIDE -> rng.nextDouble(0.24, 0.44).toFloat()
                            else -> 0f
                        },
                        shellRoomMix = orig.shellRoomMix + delta(0.08),
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = orig.driveCharacter,
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(modalPatch = p, pcm = ShortArray(0))
                }
                chipPatch?.usesRegisterChip == true -> {
                    val orig = checkNotNull(chipPatch)
                    val noiseOnly = orig.waveform.isNoiseOnly
                    val hasNoise = noiseOnly || orig.waveform == ChipWaveform.HYBRID_TRI_LFSR
                    val p = orig.copy(
                        baseHz = if (noiseOnly) orig.baseHz else orig.baseHz * drift(0.96, 1.04),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        pitchSweepSemi = orig.pitchSweepSemi * drift(0.88, 1.12),
                        pitchDecayMs = if (orig.pitchSweepSemi == 0f) orig.pitchDecayMs else orig.pitchDecayMs * drift(0.88, 1.12),
                        lfsrRateHz = if (hasNoise && !orig.pokeyXor && strength >= .5f) {
                            val direction = if (rng.nextBoolean()) 1 else -1
                            when {
                                orig.megaDrivePsg -> MegaDrivePsgKit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.saa1099 -> Saa1099Kit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.amigaPaula -> AmigaPaulaKit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.pokeyProgramVersion != 0 -> AtariPokeyKit.stepNoiseClock(orig, direction)
                                orig.sid6581 || orig.sid8580 -> orig.lfsrRateHz * if (direction > 0) 1.059463f else 0.943874f
                                orig.nesProgramVersion != 0 || orig.nesExpansionProfile != NesExpansionProfile.NONE ->
                                    NesChipKit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.ay38910 -> Ay38910Kit.stepNoiseClock(orig.lfsrRateHz, direction)
                                orig.huc6280 -> Huc6280Kit.stepNoiseClock(orig.lfsrRateHz, direction)
                                else -> DmgChipKit.stepNoiseClock(orig.lfsrRateHz, direction)
                            }
                        } else orig.lfsrRateHz,
                        noiseMix = if (orig.hasRegisterNoiseBlend) orig.noiseMix + delta(0.06) else orig.noiseMix,
                        toneHz = if (orig.sid6581 || orig.sid8580 || orig.amigaPaula || orig.saa1099) orig.toneHz * drift(0.88, 1.12) else orig.toneHz,
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                chipPatch != null -> {
                    val orig = chipPatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.baseHz / 440.0)).roundToInt()
                    val namedNote = listOf("Shatta DPCM ", "Shatta TriKick ", "Shatta PulseKick ", "DPCM ", "TriKick ", "PulseKick ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val nextSweep = if (kotlin.math.abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM) {
                        val sw = orig.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat()
                        when {
                            orig.pitchSweepSemi > 0f -> sw.coerceAtLeast(0f)
                            orig.pitchSweepSemi < 0f -> sw.coerceAtMost(0f)
                            else -> sw.coerceAtLeast(0f)
                        }
                    } else orig.pitchSweepSemi
                    val nextNoise = if (orig.noiseMix > 0.01f || orig.waveform == ChipWaveform.HYBRID_TRI_LFSR) {
                        (orig.noiseMix + delta(0.10)).coerceIn(0.05f, 0.95f)
                    } else orig.noiseMix
                    val nextDutyEnd = if (orig.dutyCycleEnd > 0f) {
                        (orig.dutyCycleEnd + delta(0.12)).coerceIn(0.10f, 0.85f)
                    } else orig.dutyCycleEnd
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(8) == 0) {
                        validArts[rng.nextInt(validArts.size)]
                    } else orig.articulation
                    val p = orig.copy(
                        baseHz = if (namedNote || orig.waveform.isNoiseOnly) orig.baseHz else orig.baseHz * drift(0.94, 1.06),
                        decayMs = orig.decayMs * drift(0.86, 1.16),
                        pitchSweepSemi = nextSweep,
                        dutyCycleEnd = nextDutyEnd,
                        noiseMix = nextNoise,
                        lfsrRateHz = orig.lfsrRateHz * drift(0.86, 1.16),
                        ringModRatio = orig.ringModRatio * drift(0.92, 1.08),
                        filterEnvSemi = orig.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        toneHz = orig.toneHz * drift(0.86, 1.16),
                        resonance = orig.resonance + delta(0.45),
                        drive = orig.drive + delta(0.08),
                        transientPunch = orig.transientPunch + delta(0.14),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                additivePatch != null -> {
                    val orig = additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val isTunedVoice = orig.voice == DrumVoice.COWBELL ||
                        orig.voice == DrumVoice.TOM ||
                        orig.voice == DrumVoice.PERC ||
                        (orig.voice == DrumVoice.CYMBAL && orig.fundamentalHz < 320f)
                    val nextHz = when {
                        namedNote -> orig.fundamentalHz
                        isTunedVoice -> orig.fundamentalHz * drift(0.985, 1.015)
                        else -> orig.fundamentalHz * drift(0.94, 1.06)
                    }
                    val nextMode = orig.spectralMode
                    val validArts = orig.voice.articulations()
                    val nextArt = if (canChangeArticulation && validArts.size > 1 && rng.nextInt(8) == 0) validArts[rng.nextInt(validArts.size)] else orig.articulation
                    val nextStretch = when {
                        orig.voice == DrumVoice.KICK && kotlin.math.abs(orig.harmonicStretch) < 0.01f -> 0f
                        kotlin.math.abs(orig.harmonicStretch) < 0.08f -> (orig.harmonicStretch + delta(0.03)).coerceAtLeast(0f)
                        else -> orig.harmonicStretch + delta(0.11)
                    }
                    val formantActive = orig.formantDepth > 0.02f || nextMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val combActive = orig.combDepth > 0.02f || nextMode == AdditiveSpectralMode.COMB_PHASER
                    val p = orig.copy(
                        fundamentalHz = nextHz,
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        spectralMode = nextMode,
                        partialCount = (orig.partialCount + rng.nextInt(-3, 4)).coerceIn(4, 24),
                        harmonicStretch = nextStretch,
                        oddEvenBalance = orig.oddEvenBalance + delta(0.22),
                        spectralTilt = orig.spectralTilt + delta(0.12),
                        highPartialDecayExp = orig.highPartialDecayExp * drift(0.82, 1.20),
                        formantCenter = if (formantActive) orig.formantCenter + rng.nextDouble(-1.4, 1.4).toFloat() else orig.formantCenter,
                        formantDepth = if (formantActive) orig.formantDepth + delta(0.18) else orig.formantDepth,
                        formantSweep = if (kotlin.math.abs(orig.formantSweep) > 0.05f || nextMode == AdditiveSpectralMode.FORMANT_RESONANT) {
                            orig.formantSweep + rng.nextDouble(-1.8, 1.8).toFloat()
                        } else 0f,
                        combRate = if (combActive) (orig.combRate + rng.nextDouble(-0.8, 0.9).toFloat()).coerceIn(0f, 8f) else orig.combRate,
                        combDepth = if (combActive) orig.combDepth + delta(0.14) else orig.combDepth,
                        spectralShiftHz = if (kotlin.math.abs(orig.spectralShiftHz) > 1f) orig.spectralShiftHz + rng.nextDouble(-22.0, 22.0).toFloat() else 0f,
                        toneHz = orig.toneHz * drift(0.84, 1.18),
                        resonance = orig.resonance * drift(0.88, 1.16),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = orig.driveCharacter,
                        partialBloomMs = if (orig.partialBloomMs > 1f || orig.voice == DrumVoice.CYMBAL) {
                            (orig.partialBloomMs + rng.nextDouble(-12.0, 16.0).toFloat()).coerceIn(0f, 180f)
                        } else 0f,
                        phaseCoupling = if (orig.phaseCoupling > 0.01f || nextMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                            (orig.phaseCoupling + delta(0.16)).coerceIn(0f, 1f)
                        } else 0f,
                        malletHardness = (orig.malletHardness + delta(0.18)).coerceIn(0f, 1f),
                        articulation = nextArt,
                        seed = newSeed
                    ).validated()
                    kp.copy(additivePatch = p, pcm = ShortArray(0))
                }
                percPatch != null -> {
                    val isRigidTuned = percPatch.body in setOf(
                        HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO, HandPercBody.SURDO_TAMBORA
                    )
                    val isSkinBend = percPatch.body in setOf(
                        HandPercBody.CONGA, HandPercBody.BONGO, HandPercBody.SURDO_TAMBORA,
                        HandPercBody.CUICA, HandPercBody.PANDEIRO_FRAME, HandPercBody.TIMBALE, HandPercBody.CAJON
                    )
                    val pitchDrift = if (isRigidTuned) drift(0.97, 1.03) else drift(0.93, 1.07)
                    val nextArt = if (canChangeArticulation && rng.nextFloat() < .35f) {
                        val artPool = when (percPatch.body) {
                            HandPercBody.CUICA -> listOf(HandPercArticulation.SQUEEZE_BEND, HandPercArticulation.OPEN)
                            HandPercBody.SHAKER_GUIRO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.MUFFLED, HandPercArticulation.SCRAPE)
                            HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED)
                            else -> listOf(HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED, HandPercArticulation.HEEL_TOE)
                        }
                        artPool.filterNot { it == percPatch.articulation }.random(rng)
                    } else percPatch.articulation
                    val nextDriveChar = percPatch.driveCharacter
                    val p = percPatch.copy(
                        articulation = nextArt,
                        carrierHz = percPatch.carrierHz * pitchDrift,
                        decayMs = percPatch.decayMs * drift(0.84, 1.18),
                        cavityHz = percPatch.cavityHz * pitchDrift,
                        cavityMix = percPatch.cavityMix + delta(0.14),
                        squeezeSemi = if (percPatch.squeezeSemi != 0f && isSkinBend) {
                            val drifted = percPatch.squeezeSemi + rng.nextDouble(-2.0, 2.0).toFloat()
                            if (percPatch.squeezeSemi > 0f) drifted.coerceAtLeast(0.2f) else drifted
                        } else percPatch.squeezeSemi,
                        slapSnap = percPatch.slapSnap + delta(0.18),
                        beadDensity = percPatch.beadDensity + delta(0.16),
                        toneHz = percPatch.toneHz * drift(0.84, 1.20),
                        resonanceQ = percPatch.resonanceQ + delta(0.45),
                        drive = percPatch.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        seed = newSeed
                    ).validated()
                    kp.copy(percPatch = p, pcm = ShortArray(0))
                }
                vintageDrumPatch != null -> kp
                membranePatch != null -> {
                    val orig = membranePatch
                    val nextBloomDir = orig.bloomDirection
                    val nextDriveChar = orig.driveCharacter
                    val wireFloor = if (tab == DrumHitBank.SNARE_DRUM.tab) DrumHitBank.MIN_SNARE_WIRE else 0f
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * drift(0.92, 1.09),
                        strikeRadius = orig.strikeRadius + delta(0.16),
                        tensionBloom = orig.tensionBloom + delta(0.16),
                        bloomDirection = nextBloomDir,
                        syahiHarmonic = orig.syahiHarmonic + delta(0.15),
                        shellResonance = orig.shellResonance + delta(0.14),
                        wireBuzz = if (orig.wireBuzz > 0.02f) {
                            (orig.wireBuzz + delta(0.14)).coerceAtLeast(wireFloor)
                        } else orig.wireBuzz,
                        decayMs = orig.decayMs * drift(0.84, 1.20),
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        resonanceQ = orig.resonanceQ + delta(0.45),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        malletHardness = orig.malletHardness + delta(0.14),
                        seed = newSeed
                    ).validated()
                    kp.copy(membranePatch = p, pcm = ShortArray(0))
                }
                africanPercPatch != null -> {
                    val orig = africanPercPatch
                    val isPitchedAfr = orig.voiceType in setOf(
                        AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.MBIRA_TINE,
                        AfricanPercVoice.GANKOGUI_BELL, AfricanPercVoice.LOG_DRUM
                    )
                    val pitchDrift = if (isPitchedAfr) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val nextBendUp = orig.pitchBendUp
                    val nextDriveChar = orig.driveCharacter
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchDrift,
                        cavityHz = orig.cavityHz * pitchDrift,
                        cavityMix = orig.cavityMix + delta(0.14),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        pitchBendSemi = if (orig.pitchBendSemi != 0f) {
                            val d = orig.pitchBendSemi * drift(0.82, 1.18)
                            if (orig.pitchBendSemi > 0f) d.coerceAtLeast(0.2f) else d
                        } else 0f,
                        pitchBendMs = orig.pitchBendMs * drift(0.82, 1.20),
                        pitchBendUp = nextBendUp,
                        rattleDensity = if (orig.voiceType in setOf(AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.DJEMBE_FLAM)) {
                            orig.rattleDensity + delta(0.16)
                        } else orig.rattleDensity,
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        buzzAmount = orig.buzzAmount + delta(0.16),
                        resonanceQ = orig.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(africanPercPatch = p, pcm = ShortArray(0))
                }
                asianPercPatch != null -> {
                    val orig = asianPercPatch
                    val isTunedRigid = orig.voiceType in setOf(
                        AsianPercVoice.GAMELAN_BRONZE,
                        AsianPercVoice.MOKUGYO_WOOD,
                        AsianPercVoice.TAIKO_RIM,
                        AsianPercVoice.HYOSHIGI_CLACK
                    )
                    val pitchDrift = if (isTunedRigid) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val nextGlide = if (kotlin.math.abs(orig.pitchGlideSemi) > 0.05f) {
                        val d = orig.pitchGlideSemi + delta(1.6)
                        if (orig.pitchGlideSemi > 0f) d.coerceAtLeast(0.2f) else d.coerceAtMost(-0.2f)
                    } else 0f
                    val nextDriveChar = orig.driveCharacter
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchDrift,
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        drive = orig.drive + delta(0.10),
                        driveCharacter = nextDriveChar,
                        ombakBeatHz = if (orig.supportsOmbak) (orig.ombakBeatHz + delta(1.8)).coerceIn(0f, 16f) else orig.ombakBeatHz,
                        brightness = orig.brightness + delta(0.14),
                        barrelResonance = if (orig.barrelResonance > 0.02f) orig.barrelResonance + delta(0.14) else orig.barrelResonance,
                        pitchGlideSemi = nextGlide,
                        pitchGlideMs = orig.pitchGlideMs * drift(0.82, 1.22),
                        resonanceQ = orig.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(asianPercPatch = p, pcm = ShortArray(0))
                }
                malletPatch != null -> {
                    val orig = malletPatch
                    val hasBuzz = orig.buzzAmount > 0.02f
                    val nextBuzz = if (hasBuzz) (orig.buzzAmount + delta(0.18)).coerceIn(0.14f, 0.96f) else 0f
                    val nextDriveChar = orig.driveCharacter
                    val p = orig.copy(
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        malletHardness = orig.malletHardness + delta(0.14),
                        strikePosition = orig.strikePosition + delta(0.08),
                        resonatorMix = orig.resonatorMix + delta(0.14),
                        resonatorQ = orig.resonatorQ * drift(0.88, 1.14),
                        resonatorDetune = orig.resonatorDetune + delta(0.012),
                        vibMotorHz = orig.vibMotorHz?.let { if (it == 0f) it else (it + delta(0.9)).coerceAtLeast(1f) },
                        vibMotorDepth = if (orig.instrument == MalletInstrument.VIBRAPHONE && (orig.vibMotorHz ?: 0f) > 0f) {
                            (orig.motorSettingDepth + delta(0.14)).coerceIn(0f, 0.85f)
                        } else orig.vibMotorDepth,
                        woodDamping = orig.woodDamping + delta(0.08),
                        buzzAmount = nextBuzz,
                        buzzThreshold = if (hasBuzz) orig.buzzThreshold + delta(0.025) else orig.buzzThreshold,
                        toneHz = orig.toneHz * drift(0.86, 1.16),
                        drive = orig.drive + delta(0.08),
                        driveCharacter = nextDriveChar,
                        seed = newSeed,
                        bodySeed = orig.cabinetSeed
                    ).validated()
                    kp.copy(malletPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.skankPatch != null -> {
                    val orig = kp.skankPatch ?: return kp
                    val nextArt = if (canChangeArticulation && rng.nextFloat() < 0.35f) {
                        ReggaeSkankArticulation.entries.filterNot { it == orig.articulation }.random(rng)
                    } else orig.articulation
                    val p = orig.copy(
                        articulation = nextArt,
                        inversion = rng.nextInt(0, 3),
                        strumMs = orig.strumMs * drift(0.75, 1.25),
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        toneHz = orig.toneHz * drift(0.85, 1.18),
                        drive = orig.drive + delta(0.08),
                        detuneCents = orig.detuneCents + delta(2.2),
                        brightness = orig.brightness + delta(0.12),
                        upstroke = if (nextArt == ReggaeSkankArticulation.DOWN) false
                            else if (rng.nextFloat() < 0.25f) !orig.upstroke else orig.upstroke,
                        seed = newSeed
                    ).validated()
                    val name = if (nextArt != orig.articulation) p.formattedName() else kp.name
                    kp.copy(name = name, skankPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.sfxPatch != null -> {
                    val orig = kp.sfxPatch ?: return kp
                    val p = orig.copy(
                        freqHz = orig.freqHz * drift(0.76, 1.32),
                        endFreqHz = orig.endFreqHz * drift(0.75, 1.35),
                        decayMs = orig.decayMs * drift(0.80, 1.24),
                        lfoRateHz = orig.lfoRateHz * drift(0.72, 1.35),
                        lfoDepth = orig.lfoDepth + delta(0.18),
                        toneHz = orig.toneHz * drift(0.82, 1.22),
                        resonance = orig.resonance + delta(0.14),
                        drive = orig.drive + delta(0.12),
                        seed = newSeed
                    ).validated()
                    kp.copy(name = p.formattedName(), sfxPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.arcadePatch != null -> {
                    val orig = kp.arcadePatch ?: return kp
                    val dutyChoices = floatArrayOf(0.125f, 0.25f, 0.50f, 0.75f)
                    val p = orig.copy(
                        freqHz = orig.freqHz * drift(0.78, 1.28),
                        decayMs = orig.decayMs * drift(0.80, 1.24),
                        arpRateHz = orig.arpRateHz * drift(0.76, 1.32),
                        duty = if (rng.nextFloat() < 0.35f) dutyChoices[rng.nextInt(dutyChoices.size)] else orig.duty,
                        bits = (orig.bits + rng.nextInt(-1, 2)).coerceIn(3, 12),
                        toneHz = orig.toneHz * drift(0.82, 1.22),
                        noiseMix = orig.noiseMix + delta(0.14),
                        drive = orig.drive + delta(0.12),
                        seed = newSeed
                    ).validated()
                    kp.copy(name = p.formattedName(), arcadePatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                kp.glitchPatch != null -> {
                    val orig = kp.glitchPatch ?: return kp
                    val p = orig.copy(
                        freqHz = orig.freqHz * drift(0.76, 1.32),
                        decayMs = orig.decayMs * drift(0.78, 1.26),
                        rateHz = orig.rateHz * drift(0.74, 1.34),
                        crush = orig.crush + delta(0.18),
                        bits = (orig.bits + rng.nextInt(-1, 2)).coerceIn(3, 12),
                        toneHz = orig.toneHz * drift(0.80, 1.24),
                        noiseMix = orig.noiseMix + delta(0.16),
                        drive = orig.drive + delta(0.14),
                        seed = newSeed
                    ).validated()
                    kp.copy(name = p.formattedName(), glitchPatch = p, pcm = ShortArray(0), stereoPcm = null)
                }
                else -> {
                    val pitch = drift(0.95, 1.05)
                    val decay = drift(0.90, 1.10)
                    val tone = drift(0.90, 1.10)
                    val drive = delta(0.06)
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitch, decay, tone, drive, checkCancel) }
                }
            }
        return mutatedPad
    }

    fun replaceChordNoteToken(name: String, oldMidi: Int, newMidi: Int): String {
        val oldFull = Sub808Synth.noteName(oldMidi)
        val newFull = Sub808Synth.noteName(newMidi)
        val oldStem = oldFull.takeWhile { !it.isDigit() && it != '-' }
        val newStem = newFull.takeWhile { !it.isDigit() && it != '-' }
        val tail = name.substringAfterLast(' ')
        val replacement = when (tail) {
            oldFull -> newFull
            oldStem -> newStem
            else -> return name
        }
        return name.dropLast(tail.length) + replacement
    }


    fun tweakPadChannels(pad: KitPad, process: (ShortArray) -> ShortArray): KitPad {
        val stereo = pad.stereoPcm ?: return pad.copy(pcm = process(pad.pcm))
        val frames = stereo.size / 2
        val lIn = ShortArray(frames) { stereo[it * 2] }
        val rIn = ShortArray(frames) { stereo[it * 2 + 1] }
        val lOut = process(lIn)
        val rOut = process(rIn)
        val outFrames = minOf(lOut.size, rOut.size)
        // Preserve stereo balance by matching joint stereo RMS rather than normalizing L/R independently.
        val interleaved = ShortArray(outFrames * 2) { if (it % 2 == 0) lOut[it / 2] else rOut[it / 2] }
        val mono = ShortArray(outFrames) { ((lOut[it].toInt() + rOut[it].toInt()) / 2).toShort() }
        return pad.copy(pcm = mono, stereoPcm = interleaved)
    }

    fun tweakRawPcm(
        pcm: ShortArray,
        pitchRatio: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        checkCancelled: () -> Unit,
        resDelta: Float = 0f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        var buf = if (pitchRatio != 1f) {
            val srcRate = (DrumSynth.SAMPLE_RATE * pitchRatio).roundToInt().coerceIn(8000, 192000)
            PcmResampler.resample(pcm, channels = 1, srcRate = srcRate, dstRate = DrumSynth.SAMPLE_RATE, checkCancelled = checkCancelled)
        } else {
            pcm.copyOf()
        }
        if (buf.isEmpty()) return pcm

        if (decayMult < 0.99f) {
            val newLen = (buf.size * decayMult).roundToInt().coerceIn(minOf(1200, buf.size), buf.size)
            buf = buf.copyOf(newLen)
            val fadeLen = (newLen * 0.28).roundToInt().coerceAtLeast(16).coerceAtMost(newLen)
            val start = newLen - fadeLen
            for (i in 0 until fadeLen) {
                val env = 0.5 * (1.0 + cos(PI * i.toDouble() / fadeLen))
                buf[start + i] = (buf[start + i] * env).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        } else if (decayMult > 1.01f) {
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val tNorm = i.toDouble() / buf.size
                val boost = 1.0 + (decayMult - 1.0) * 1.4 * tNorm
                val s = (buf[i] / 32768.0) * boost
                buf[i] = (SynthAudioCommon.softLimit(s) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (toneMult < 0.99f || toneMult > 1.01f) {
            val amount = kotlin.math.abs(toneMult - 1.0).coerceIn(0.02, 0.85)
            val cutoff = if (toneMult < 1f) {
                (14000.0 * toneMult.toDouble()).coerceIn(1200.0, 12000.0)
            } else {
                (220.0 + amount * 420.0).coerceIn(200.0, 900.0)
            }
            val filter = BiquadFilter(cutoff, DrumSynth.SAMPLE_RATE, highPass = toneMult >= 1f)
            val wet = (0.35 + amount * 0.65).coerceIn(0.25, 1.0)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val f = filter.process(x)
                val y = if (toneMult < 1f) x + (f - x) * wet else x + f * (wet * 0.65)
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (driveDelta != 0f) {
            val drv = (driveDelta * 2.5).coerceIn(-0.4, 0.8)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (drv > 0.0) {
                    SynthAudioCommon.saturate(x, drv, DriveCharacter.TAPE_WARMTH)
                } else {
                    x * (1.0 + drv * 0.5)
                }
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (abs(resDelta) > 0.01f) {
            if (resDelta > 0f) {
                val resFilter = ResonantSvf(1200.0, (1.1 + resDelta * 3.2).coerceIn(1.0, 5.0), DrumSynth.SAMPLE_RATE)
                val wet = (resDelta * 0.75).coerceIn(0.12, 0.55)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * (1.0 - wet * 0.4) + resFilter.process(x) * wet
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else {
                val dampCut = (14000.0 + resDelta * 12000.0).coerceIn(2500.0, 13000.0)
                val dampFilter = BiquadFilter(dampCut, DrumSynth.SAMPLE_RATE, highPass = false)
                val wet = (-resDelta * 0.9).coerceIn(0.15, 0.85)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x + (dampFilter.process(x) - x) * wet
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }

        buf[0] = 0
        buf[buf.lastIndex] = 0
        return KitHeadroom.matchHeadroom(buf, targetRmsDbfs = -15f, checkCancelled = checkCancelled)
    }


    // === CUSTOM USER KIT VAULT & COMPACT PATCH SHARE CODES ===

}
