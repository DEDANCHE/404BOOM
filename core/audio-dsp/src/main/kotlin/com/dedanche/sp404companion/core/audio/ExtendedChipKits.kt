package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** Shared 60 Hz tracker arpeggio offset helper for standalone register-chip renderers. */
internal fun chipArpOffsetSemis(p: ChipDrumPatch, timeSec: Double): Double {
    val steps = p.arpSemitones
    if (steps.size <= 1) return 0.0
    val tickHz = if (p.tickRateHz > 0f) p.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0
    val stepHz = tickHz / p.arpTickDiv.coerceIn(1, 4)
    val rawIdx = (timeSec * stepHz + 1e-9).toInt()
    val idx = when (p.arpMode) {
        1 -> (steps.size - 1) - (rawIdx % steps.size)
        2 -> Math.floorMod(p.seed xor (rawIdx * 0x45D9F3B), steps.size)
        else -> rawIdx % steps.size
    }
    return steps[idx].coerceIn(-24, 36).toDouble()
}

/**
 * MOS 8580 (C64C) percussion synthesizer:
 * - Clean 12 dB/oct state-variable filter (no 6581 DC bias or harsh integrator distortion)
 * - Combined waveforms (`PULSE+SAW`, `TRI+SAW`)
 * - 23-bit SID LFSR noise + ring-mod metallic bells + 4-burst clap
 * - 60 Hz tracker arpeggio support
 */
object Sid8580Kit {
    const val VERSION = 1
    private const val CHIP_CLOCK = 985_248.0
    private const val INTERNAL_RATE = STANDALONE_INTERNAL_RATE

    private data class Voice(
        val name: String,
        val voice: DrumVoice,
        val waveform: ChipWaveform,
        val semitones: Int,
        val decayMs: Float,
        val sweep: Float,
        val toneHz: Float,
        val q: Float = 1.2f,
        val noiseHz: Float = 24000f,
        val noiseMix: Float = 0f,
        val ringRatio: Float = 1.4142f
    )

    private val voices = listOf(
        Voice("8580 Punch Kick", DrumVoice.KICK, ChipWaveform.PULSE_25, 0, 152f, 30f, 540f, 1.4f),
        Voice("8580 Clean Sub Kick", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 0, 215f, 20f, 780f, 1.1f),
        Voice("8580 Hybrid Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 17, 134f, 8f, 2400f, 1.5f, 26000f, 0.64f),
        Voice("8580 Gate Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 118f, 0f, 1800f, 1.6f, 34000f),
        Voice("8580 Tight Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 32f, 0f, 6200f, 1.1f, 46000f),
        Voice("8580 Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 54f, 0f, 3800f, 1.8f, 31000f),
        Voice("8580 Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 192f, 0f, 4800f, 1.2f, 42000f),
        Voice("8580 Sync Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 41, 44f, 7f, 2200f, 2.2f, ringRatio = 0.75f),
        Voice("8580 Low Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 14, 168f, 14f, 820f, 1.3f),
        Voice("8580 High Tom", DrumVoice.TOM, ChipWaveform.PULSE_50, 24, 118f, 10f, 1520f, 1.3f),
        Voice("8580 Combined Block", DrumVoice.PERC, ChipWaveform.PULSE_25, 38, 56f, 4f, 2400f, 2.0f),
        Voice("8580 Clean Ring Bell", DrumVoice.COWBELL, ChipWaveform.SID_RING_MOD, 40, 176f, 2f, 2600f, 1.7f, ringRatio = 1.48f),
        Voice("8580 Ghost Snare", DrumVoice.SNARE, ChipWaveform.LFSR_15BIT, 0, 50f, 0f, 2600f, 1.2f, 14000f),
        Voice("8580 Crisp Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 96f, 0f, 5200f, 1.6f, 38000f),
        Voice("8580 Ring Clave", DrumVoice.PERC, ChipWaveform.SID_RING_MOD, 46, 39f, 3f, 3100f, 2.2f, ringRatio = 2.18f),
        Voice("8580 Air Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_15BIT, 0, 320f, 0f, 3600f, 1.1f, 46500f)
    )

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        voices.mapIndexed { index, spec ->
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                baseHz = standalonePitchHz(rootNote, spec.semitones, scale),
                decayMs = spec.decayMs * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep,
                pitchDecayMs = (spec.decayMs * 0.30f).coerceIn(10f, 95f),
                attackMs = if (spec.voice == DrumVoice.SHAKER) 6f else 0.45f,
                lfsrRateHz = spec.noiseHz,
                toneHz = spec.toneHz,
                resonance = spec.q,
                filterEnvSemi = if (spec.voice == DrumVoice.KICK) 22f else 10f,
                noiseMix = spec.noiseMix,
                ringModRatio = spec.ringRatio,
                level = 0.88f,
                seed = random.nextInt(),
                sid8580 = true,
                sid8580ProgramVersion = VERSION
            ).validated()
            KitPad(index, spec.name, ShortArray(0), muteGroup = if (index in 4..6) 1 else 0, chipPatch = patch)
        }

    fun supports(waveform: ChipWaveform): Boolean = waveform != ChipWaveform.DPCM_1BIT

    fun stepNoiseClock(currentHz: Float, delta: Int): Float {
        val values = floatArrayOf(1200f, 1800f, 2700f, 4000f, 6000f, 8800f, 12800f, 18000f, 25000f, 33000f, 42000f, 48000f)
        return stepChipNoiseClock(currentHz, delta, values, 1200f, 48000f)
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        OfflineFloatAdmission.run {
            val checked = chipCancellation(checkCancelled)
            checked()
            val p = patch.validated()
            if (velocity <= 0 || p.level <= 0f) {
                return@run FloatRenderCapture.silence(OfflineRenderRate.current / 10)
            }
            val outputRate = OfflineRenderRate.current
            val decay = p.decayMs.coerceIn(20f, 1200f) / 1000.0
            val masterFrames = (decay * STANDALONE_MASTER_RATE).roundToInt().coerceAtLeast(STANDALONE_MASTER_RATE / 40)
            val internalFrames = masterFrames * 2
            val pcm = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = p.baseHz.coerceIn(28f, 12000f).toDouble()
            val pitchDecay = p.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0004, p.attackMs.coerceIn(0.1f, 30f) / 1000.0)
            val noiseMix = p.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val gain = p.level.toDouble() * velocity.coerceIn(0, 127) / 127.0
            val isClap = p.voice == DrumVoice.CLAP
            val clapSpacing = minOf(0.0095, decay / 6.0)
            val svf = ResonantSvf(p.toneHz.toDouble(), p.resonance.toDouble().coerceIn(0.7, 3.6), INTERNAL_RATE)
            val isHp = p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT || p.voice == DrumVoice.CYMBAL
            val isBp = p.voice == DrumVoice.CLAP || p.voice == DrumVoice.SHAKER || p.voice == DrumVoice.RIMSHOT
            var phase = 0.0
            var ringPhase = 0.0
            var lfsr = (p.seed and 0x7FFFFF).let { if (it == 0) 0x5A35A3 else it }
            var noiseAccum = 0.0
            var noiseSample = -1.0
            val noiseHz = p.lfsrRateHz.coerceIn(800f, 48000f).toDouble()
            val sidStepHz = CHIP_CLOCK / 16777216.0

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val t = i / INTERNAL_RATE.toDouble()
                val sweep = (1.0 - t / pitchDecay).coerceAtLeast(0.0)
                val arp = chipArpOffsetSemis(p, t)
                val rawHz = (baseHz * 2.0.pow((p.pitchSweepSemi * sweep * sweep + arp) / 12.0)).coerceIn(20.0, INTERNAL_RATE * 0.45)
                val freqWord = (rawHz / sidStepHz).roundToInt().coerceIn(1, 0xFFFF)
                val hz = freqWord * sidStepHz
                val prevRingPhase = ringPhase
                phase = (phase + hz / INTERNAL_RATE) % 1.0
                ringPhase = (ringPhase + (hz * p.ringModRatio.toDouble()) / INTERNAL_RATE) % 1.0
                if (p.voice == DrumVoice.RIMSHOT && p.waveform == ChipWaveform.PULSE_12_5 && ringPhase < prevRingPhase) {
                    phase = 0.0
                }

                noiseAccum += noiseHz / INTERNAL_RATE
                while (noiseAccum >= 1.0) {
                    noiseAccum -= 1.0
                    if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        val fb = ((lfsr shr 6) xor (lfsr shr 5)) and 1
                        lfsr = ((lfsr shl 1) or fb) and 0x7F
                        if (lfsr == 0) lfsr = 0x55
                        noiseSample = if ((lfsr and 1) == 0) -1.0 else 1.0
                    } else {
                        val fb = ((lfsr shr 22) xor (lfsr shr 17)) and 1
                        lfsr = ((lfsr shl 1) or fb) and 0x7FFFFF
                        if (lfsr == 0) lfsr = 0x5A35A3
                        noiseSample = if ((lfsr and 0x400000) == 0) -1.0 else 1.0
                    }
                }

                val saw = 2.0 * phase - 1.0
                val tri = 1.0 - 4.0 * abs(phase - 0.5)
                val baseDuty = when (p.waveform) {
                    ChipWaveform.PULSE_12_5 -> 0.125
                    ChipWaveform.PULSE_25 -> 0.25
                    ChipWaveform.PULSE_75 -> 0.75
                    else -> 0.5
                }
                val duty = if (p.dutyCycleEnd >= 0f) {
                    val dutyProgress = (t / (p.decayMs / 1000.0).coerceAtLeast(0.02)).coerceIn(0.0, 1.0)
                    (baseDuty + (p.dutyCycleEnd.toDouble() - baseDuty) * dutyProgress).coerceIn(0.05, 0.95)
                } else baseDuty
                // Authentic MOS 8580 clean combined waveforms (AND-like crisp blend for all duties),
                // analytically zero-centered so narrow duties do not excite a DC filter thump in ResonantSvf.
                val pulseSawRaw = if (phase < duty) {
                    val localRamp = 2.0 * (phase / duty) - 1.0
                    localRamp * 0.80 + 0.20
                } else -0.55
                val pulseSawMean = duty * 0.20 - (1.0 - duty) * 0.55
                val combinedPulseSaw = pulseSawRaw - pulseSawMean
                val combinedTriSaw = tri * 0.65 + saw * 0.35
                val ring = tri * (if (ringPhase < 0.5) 1.0 else -1.0)
                val osc = when (p.waveform) {
                    ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseSample
                    ChipWaveform.HYBRID_TRI_LFSR -> combinedTriSaw * (1.0 - noiseMix) + noiseSample * noiseMix
                    ChipWaveform.SID_RING_MOD -> ring
                    ChipWaveform.TRIANGLE_4BIT -> combinedTriSaw
                    else -> combinedPulseSaw
                }
                val attack = (t / attackSec).coerceIn(0.0, 1.0)
                val env = if (isClap && t < clapSpacing * 3.0) {
                    val b = (t / clapSpacing).toInt().coerceIn(0, 2)
                    val lt = t - b * clapSpacing
                    val burstTail = exp(-0.0038 / 0.0020)
                    if (lt < 0.0038) ((exp(-lt / 0.0020) - burstTail) / (1.0 - burstTail)) * (0.76 + 0.10 * b) else 0.0
                } else {
                    val et = if (isClap) (t - clapSpacing * 3.0).coerceAtLeast(0.0) else t
                    exp(-et / decay * 3.8)
                }
                val cutoffNow = (p.toneHz * 2.0.pow((p.filterEnvSemi * sweep * sweep) / 12.0)).coerceIn(180.0, INTERNAL_RATE * 0.42)
                if ((i and 15) == 0) svf.setCutoff(cutoffNow)
                val filtered = when {
                    isHp -> svf.processHighPass(osc)
                    isBp -> svf.processBandPass(osc) * 1.15
                    else -> svf.process(osc)
                }
                val punch = SynthAudioCommon.transientMultiplier(t, p.transientPunch, 0.014, 0f)
                pcm[i] = (filtered * env * attack * gain * punch).toFloat()
            }
            finishStandaloneChipRender(pcm, outputRate, checked)
        }
}

/**
 * Philips SAA1099 (Sound Blaster 1.0 / SAM Coupé) percussion synthesizer:
 * - Dual slightly detuned square oscillators (chorus richness)
 * - 4-bit hardware envelope generator modulation
 * - Distinct 18-bit white and 7-bit metallic noise modes + 4-burst clap
 * - 60 Hz tracker arpeggio support
 */
object Saa1099Kit {
    const val VERSION = 1
    private const val INTERNAL_RATE = STANDALONE_INTERNAL_RATE
    private val volumeDac = DoubleArray(16) { step ->
        if (step == 0) 0.0 else 10.0.pow((-38.0 * (15 - step) / 15.0) / 20.0)
    }

    private data class Voice(
        val name: String,
        val voice: DrumVoice,
        val waveform: ChipWaveform,
        val semitones: Int,
        val decayMs: Float,
        val sweep: Float,
        val noiseHz: Float,
        val noiseMix: Float = 0f
    )

    private val voices = listOf(
        Voice("SAA Dual-Sq Kick", DrumVoice.KICK, ChipWaveform.PULSE_50, 0, 154f, 30f, 16000f),
        Voice("SAA Sub Env Kick", DrumVoice.KICK, ChipWaveform.PULSE_25, 3, 108f, 24f, 12800f),
        Voice("SAA Stereo Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 15, 132f, 9f, 24000f, 0.66f),
        Voice("SAA Noise Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 106f, 0f, 28500f),
        Voice("SAA Metallic Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 30f, 0f, 34000f),
        Voice("SAA Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 56f, 0f, 20000f),
        Voice("SAA Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 196f, 0f, 30000f),
        Voice("SAA Detune Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 38, 44f, 7f, 11000f),
        Voice("SAA Low Tom", DrumVoice.TOM, ChipWaveform.PULSE_50, 12, 138f, 15f, 10200f),
        Voice("SAA High Tom", DrumVoice.TOM, ChipWaveform.PULSE_25, 22, 92f, 12f, 12400f),
        Voice("SAA Chorus Block", DrumVoice.PERC, ChipWaveform.PULSE_50, 36, 52f, 4f, 9200f),
        Voice("SAA Env Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_50, 41, 158f, 2f, 8400f),
        Voice("SAA Ghost Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 10, 48f, 6f, 14500f, 0.56f),
        Voice("SAA Noise Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 100f, 0f, 18500f),
        Voice("SAA Twin Clave", DrumVoice.PERC, ChipWaveform.PULSE_12_5, 45, 36f, 3f, 7800f),
        Voice("SAA Wide Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_7BIT, 0, 275f, 0f, 32000f)
    )

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        voices.mapIndexed { index, spec ->
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                baseHz = standalonePitchHz(rootNote, spec.semitones, scale),
                decayMs = spec.decayMs * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep,
                pitchDecayMs = (spec.decayMs * 0.32f).coerceIn(10f, 95f),
                attackMs = if (spec.voice == DrumVoice.CYMBAL) 1.0f else 0.3f,
                lfsrRateHz = spec.noiseHz,
                toneHz = 14000f,
                noiseMix = spec.noiseMix,
                level = 0.86f,
                seed = random.nextInt(),
                saa1099 = true,
                saa1099ProgramVersion = VERSION
            ).validated()
            KitPad(index, spec.name, ShortArray(0), muteGroup = if (index in 4..6) 1 else 0, chipPatch = patch)
        }

    fun supports(waveform: ChipWaveform): Boolean =
        waveform != ChipWaveform.SID_RING_MOD && waveform != ChipWaveform.DPCM_1BIT

    fun stepNoiseClock(currentHz: Float, delta: Int): Float {
        val values = floatArrayOf(3500f, 5000f, 7100f, 10000f, 14000f, 19500f, 26000f, 34000f, 44000f)
        return stepChipNoiseClock(currentHz, delta, values, 3500f, 44000f)
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        OfflineFloatAdmission.run {
            val checked = chipCancellation(checkCancelled)
            checked()
            val p = patch.validated()
            if (velocity <= 0 || p.level <= 0f) {
                return@run FloatRenderCapture.silence(OfflineRenderRate.current / 10)
            }
            val outputRate = OfflineRenderRate.current
            val decay = p.decayMs.coerceIn(20f, 1200f) / 1000.0
            val masterFrames = (decay * STANDALONE_MASTER_RATE).roundToInt().coerceAtLeast(STANDALONE_MASTER_RATE / 40)
            val internalFrames = masterFrames * 2
            val pcm = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = p.baseHz.coerceIn(28f, 12000f).toDouble()
            val pitchDecay = p.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0004, p.attackMs.coerceIn(0.1f, 30f) / 1000.0)
            val noiseMix = p.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val gain = p.level.toDouble() * velocity.coerceIn(0, 127) / 127.0
            val isClap = p.voice == DrumVoice.CLAP
            val isBell = p.voice == DrumVoice.COWBELL
            val clapSpacing = minOf(0.0095, decay / 6.0)
            val toneAlpha = if (p.toneHz < 13500f) {
                1.0 - exp(-2.0 * PI * p.toneHz.coerceIn(400f, 16000f) / INTERNAL_RATE)
            } else 1.0
            var phaseA = 0.0
            var phaseB = 0.0
            var envPhase = 0.0
            var noiseAccum = 0.0
            var lfsr = if (p.waveform == ChipWaveform.LFSR_7BIT) {
                (p.seed and 0x7F).let { if (it == 0) 0x55 else it }
            } else {
                (p.seed and 0x3FFFF).let { if (it == 0) 0x2A555 else it }
            }
            var noiseSample = -1.0
            var toneLp = 0.0
            val noiseHz = p.lfsrRateHz.coerceIn(1000f, 44000f).toDouble()

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val t = i / INTERNAL_RATE.toDouble()
                val sweep = (1.0 - t / pitchDecay).coerceAtLeast(0.0)
                val arp = chipArpOffsetSemis(p, t)
                val hz = (baseHz * 2.0.pow((p.pitchSweepSemi * sweep * sweep + arp) / 12.0)).coerceIn(20.0, INTERNAL_RATE * 0.45)
                val ratioB = if (isBell) 1.49 else 1.006
                phaseA = (phaseA + hz / INTERNAL_RATE) % 1.0
                phaseB = (phaseB + (hz * ratioB) / INTERNAL_RATE) % 1.0
                envPhase = (envPhase + (if (isBell) hz * 0.5 else hz * 0.25) / INTERNAL_RATE) % 1.0

                noiseAccum += noiseHz / INTERNAL_RATE
                while (noiseAccum >= 1.0) {
                    noiseAccum -= 1.0
                    if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        val fb = ((lfsr shr 6) xor (lfsr shr 5)) and 1
                        lfsr = ((lfsr shl 1) or fb) and 0x7F
                        if (lfsr == 0) lfsr = 0x55
                    } else {
                        val fb = ((lfsr shr 17) xor (lfsr shr 10)) and 1
                        lfsr = ((lfsr shl 1) or fb) and 0x3FFFF
                        if (lfsr == 0) lfsr = 0x2A555
                    }
                    noiseSample = if ((lfsr and 1) == 0) -1.0 else 1.0
                }

                val baseDuty = when (p.waveform) {
                    ChipWaveform.PULSE_12_5 -> 0.125
                    ChipWaveform.PULSE_25 -> 0.25
                    ChipWaveform.PULSE_75 -> 0.75
                    else -> 0.5
                }
                val duty = if (p.dutyCycleEnd >= 0f) {
                    val dutyProgress = (t / (p.decayMs / 1000.0).coerceAtLeast(0.02)).coerceIn(0.0, 1.0)
                    (baseDuty + (p.dutyCycleEnd.toDouble() - baseDuty) * dutyProgress).coerceIn(0.05, 0.95)
                } else baseDuty
                val sqA = if (phaseA < duty) 1.0 else -1.0
                val sqB = if (phaseB < 0.5) 1.0 else -1.0
                val hwEnv = if (isBell) 0.55 + 0.45 * (1.0 - envPhase) else 1.0
                val dualSq = (sqA * 0.58 + sqB * 0.42) * hwEnv
                val osc = when (p.waveform) {
                    ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseSample
                    ChipWaveform.HYBRID_TRI_LFSR -> dualSq * (1.0 - noiseMix) + noiseSample * noiseMix
                    else -> dualSq
                }
                val attack = (t / attackSec).coerceIn(0.0, 1.0)
                val baseEnv = if (isClap && t < clapSpacing * 3.0) {
                    val b = (t / clapSpacing).toInt().coerceIn(0, 2)
                    val lt = t - b * clapSpacing
                    if (lt < 0.0038) (1.0 - lt / 0.0038).coerceIn(0.0, 1.0) * (0.76 + 0.10 * b) else 0.0
                } else {
                    val et = if (isClap) (t - clapSpacing * 3.0).coerceAtLeast(0.0) else t
                    (1.0 - (et / decay).coerceIn(0.0, 1.0)).pow(0.86)
                }
                val env = (baseEnv * attack).coerceIn(0.0, 1.0)
                val volReg = (env * 15.0).roundToInt().coerceIn(0, 15)
                val punch = SynthAudioCommon.transientMultiplier(t, p.transientPunch, 0.014, 0f)
                val raw = osc * volumeDac[volReg] * gain * punch
                val out = if (toneAlpha < 1.0) {
                    toneLp += toneAlpha * (raw - toneLp)
                    toneLp
                } else raw
                pcm[i] = out.toFloat()
            }
            finishStandaloneChipRender(pcm, outputRate, checked)
        }
}

/**
 * Commodore Amiga Paula 8-bit DMA percussion synthesizer:
 * - True 8-bit signed PCM quantization (-128..127) with PAL DMA clock hold
 * - Authentic 3.3 kHz analog LED low-pass filter controlled via `toneHz`
 * - Punchy Jungle/Breakbeat/Demoscene transients + 60 Hz tracker arpeggio support
 */
object AmigaPaulaKit {
    const val VERSION = 1
    private const val INTERNAL_RATE = STANDALONE_INTERNAL_RATE

    private data class Voice(
        val name: String,
        val voice: DrumVoice,
        val waveform: ChipWaveform,
        val semitones: Int,
        val decayMs: Float,
        val sweep: Float,
        val noiseHz: Float,
        val noiseMix: Float = 0f,
        val toneHz: Float = 7200f
    )

    private val voices = listOf(
        Voice("Paula 8-Bit Kick", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 0, 158f, 28f, 14000f, toneHz = 4800f),
        Voice("Paula Punch Kick", DrumVoice.KICK, ChipWaveform.HYBRID_TRI_LFSR, 2, 126f, 22f, 16000f, 0.20f, toneHz = 5600f),
        Voice("Paula Break Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 14, 142f, 8f, 22000f, 0.72f, toneHz = 7600f),
        Voice("Paula DMA Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 114f, 0f, 25000f, toneHz = 6800f),
        Voice("Paula Crisp Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 30f, 0f, 34000f, toneHz = 9500f),
        Voice("Paula Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 52f, 0f, 21000f, toneHz = 6400f),
        Voice("Paula Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 188f, 0f, 31000f, toneHz = 9200f),
        Voice("Paula Rim Snap", DrumVoice.RIMSHOT, ChipWaveform.PULSE_25, 36, 44f, 7f, 14000f, toneHz = 6600f),
        Voice("Paula Floor Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 11, 162f, 14f, 11000f, toneHz = 4400f),
        Voice("Paula Rack Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 21, 112f, 11f, 13000f, toneHz = 5200f),
        Voice("Paula Stab Block", DrumVoice.PERC, ChipWaveform.PULSE_50, 35, 58f, 4f, 12000f, toneHz = 6200f),
        Voice("Paula Rave Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_25, 39, 174f, 2f, 14000f, toneHz = 6800f),
        Voice("Paula Ghost Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 12, 48f, 5f, 14500f, 0.58f, toneHz = 5800f),
        Voice("Paula Brush Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 98f, 0f, 19500f, toneHz = 8200f),
        Voice("Paula Amiga Clave", DrumVoice.PERC, ChipWaveform.PULSE_12_5, 44, 38f, 3f, 11000f, toneHz = 6500f),
        Voice("Paula Break Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_15BIT, 0, 295f, 0f, 29000f, toneHz = 8600f)
    )

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        voices.mapIndexed { index, spec ->
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                baseHz = standalonePitchHz(rootNote, spec.semitones, scale),
                decayMs = spec.decayMs * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep,
                pitchDecayMs = (spec.decayMs * 0.30f).coerceIn(10f, 100f),
                attackMs = if (spec.voice == DrumVoice.SHAKER) 5f else 0.25f,
                lfsrRateHz = spec.noiseHz,
                toneHz = spec.toneHz,
                noiseMix = spec.noiseMix,
                level = 0.88f,
                seed = random.nextInt(),
                amigaPaula = true,
                amigaPaulaProgramVersion = VERSION
            ).validated()
            KitPad(index, spec.name, ShortArray(0), muteGroup = if (index in 4..6) 1 else 0, chipPatch = patch)
        }

    fun supports(waveform: ChipWaveform): Boolean = waveform != ChipWaveform.SID_RING_MOD

    fun stepNoiseClock(currentHz: Float, delta: Int): Float {
        val values = floatArrayOf(4000f, 6000f, 8363f, 11025f, 14000f, 16726f, 22050f, 28000f, 36000f)
        return stepChipNoiseClock(currentHz, delta, values, 4000f, 36000f)
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        OfflineFloatAdmission.run {
            val checked = chipCancellation(checkCancelled)
            checked()
            val p = patch.validated()
            if (velocity <= 0 || p.level <= 0f) {
                return@run FloatRenderCapture.silence(OfflineRenderRate.current / 10)
            }
            val outputRate = OfflineRenderRate.current
            val decay = p.decayMs.coerceIn(20f, 1200f) / 1000.0
            val masterFrames = (decay * STANDALONE_MASTER_RATE).roundToInt().coerceAtLeast(STANDALONE_MASTER_RATE / 40)
            val internalFrames = masterFrames * 2
            val pcm = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = p.baseHz.coerceIn(28f, 12000f).toDouble()
            val pitchDecay = p.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0003, p.attackMs.coerceIn(0.1f, 30f) / 1000.0)
            val noiseMix = p.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val gain = p.level.toDouble() * velocity.coerceIn(0, 127) / 127.0
            val isClap = p.voice == DrumVoice.CLAP
            val isBell = p.voice == DrumVoice.COWBELL
            val clapSpacing = minOf(0.0095, decay / 6.0)
            // Classic Amiga Paula DMA rate hold (~22 kHz–34 kHz depending on lfsrRateHz)
            val dmaRate = p.lfsrRateHz.coerceIn(6000f, 36000f).toDouble()
            val dmaHoldStep = dmaRate / INTERNAL_RATE
            // Authentic Amiga LED filter (3.3 kHz when toneHz < 12000, gentle 7.2 kHz anti-imaging otherwise)
            val ledCutoff = p.toneHz.coerceIn(800f, 12000f).toDouble()
            val ledFilter = ResonantSvf(ledCutoff, 0.85, INTERNAL_RATE)
            var phase = 0.0
            var phase2 = 0.0
            var dmaAccum = 1.0
            var heldByte = 0.0
            var lfsr = (p.seed and 0x7FFF).let { if (it == 0) 0x4ACE else it }

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val t = i / INTERNAL_RATE.toDouble()
                val sweep = (1.0 - t / pitchDecay).coerceAtLeast(0.0)
                val arp = chipArpOffsetSemis(p, t)
                val hz = (baseHz * 2.0.pow((p.pitchSweepSemi * sweep * sweep + arp) / 12.0)).coerceIn(20.0, INTERNAL_RATE * 0.45)
                phase = (phase + hz / INTERNAL_RATE) % 1.0
                phase2 = (phase2 + (hz * (if (isBell) 1.498 else 2.0)) / INTERNAL_RATE) % 1.0

                dmaAccum += dmaHoldStep
                if (dmaAccum >= 1.0) {
                    dmaAccum -= floor(dmaAccum)
                    val fb = if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        ((lfsr shr 6) xor (lfsr shr 5)) and 1
                    } else {
                        ((lfsr shr 14) xor (lfsr shr 13)) and 1
                    }
                    lfsr = if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        ((lfsr shl 1) or fb) and 0x7F
                    } else {
                        ((lfsr shl 1) or fb) and 0x7FFF
                    }
                    if (lfsr == 0) lfsr = 0x55
                    val noise = if ((lfsr and 1) == 0) -1.0 else 1.0
                    val body = when (p.waveform) {
                        ChipWaveform.TRIANGLE_4BIT, ChipWaveform.DPCM_1BIT ->
                            0.78 * kotlin.math.sin(2.0 * PI * phase) + 0.22 * kotlin.math.sin(2.0 * PI * phase2)
                        ChipWaveform.PULSE_12_5 -> if (phase < 0.125) 1.0 else -1.0
                        ChipWaveform.PULSE_25 -> if (isBell) {
                            0.56 * (if (phase < 0.25) 1.0 else -1.0) + 0.44 * (if (phase2 < 0.5) 1.0 else -1.0)
                        } else if (phase < 0.25) 1.0 else -1.0
                        ChipWaveform.PULSE_50 -> if (phase < 0.5) 1.0 else -1.0
                        ChipWaveform.PULSE_75 -> if (phase < 0.75) 1.0 else -1.0
                        else -> 0.80 * kotlin.math.sin(2.0 * PI * phase) + 0.20 * (2.0 * phase - 1.0)
                    }
                    val osc = when (p.waveform) {
                        ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noise
                        ChipWaveform.HYBRID_TRI_LFSR -> body * (1.0 - noiseMix) + noise * noiseMix
                        else -> body
                    }
                    val attack = (t / attackSec).coerceIn(0.0, 1.0)
                    val env = if (isClap && t < clapSpacing * 3.0) {
                        val b = (t / clapSpacing).toInt().coerceIn(0, 2)
                        val lt = t - b * clapSpacing
                        val burstTail = exp(-0.0038 / 0.0020)
                        if (lt < 0.0038) ((exp(-lt / 0.0020) - burstTail) / (1.0 - burstTail)) * (0.76 + 0.10 * b) else 0.0
                    } else {
                        val et = if (isClap) (t - clapSpacing * 3.0).coerceAtLeast(0.0) else t
                        exp(-et / decay * 3.9)
                    }
                    // True 8-bit signed Paula DMA quantization (-128..127)
                    val raw = osc * env * attack
                    heldByte = (raw * 127.0).roundToInt().coerceIn(-128, 127) / 127.0
                }
                val punch = SynthAudioCommon.transientMultiplier(t, p.transientPunch, 0.014, 0f)
                pcm[i] = (ledFilter.process(heldByte) * gain * punch).toFloat()
            }
            finishStandaloneChipRender(pcm, outputRate, checked)
        }
}
