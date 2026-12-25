package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

object NesVrc6Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.VRC6)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

object NesVrc7Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.VRC7)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

object NesMmc5Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.MMC5)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

object Namco163Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.NAMCO_163)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

object Sunsoft5bKit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.SUNSOFT_5B)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

internal const val STANDALONE_MASTER_RATE = OfflineRenderRate.HIGH
internal const val STANDALONE_INTERNAL_RATE = STANDALONE_MASTER_RATE * 2

internal fun standalonePitchHz(rootNote: Int, semitones: Int, scale: MusicalScale): Float {
    val noteInOctave = semitones % 12
    val scaleNote = scale.intervals.minByOrNull { abs(it - noteInOctave) } ?: noteInOctave
    val midi = (rootNote + semitones - noteInOctave + scaleNote).coerceIn(21, 108)
    return (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}

internal fun finishStandaloneChipRender(
    internalPcm: FloatArray,
    outputRate: Int,
    checkCancelled: () -> Unit
): ShortArray {
    val master = ExportRateConverter.halfRate(internalPcm, 1)
    checkCancelled()
    // Remove asymmetric pulse DC bias (e.g. 12.5%/25% duty cycles) across all standalone register chips.
    if (master.isNotEmpty()) {
        val dcAlpha = kotlin.math.exp(-2.0 * kotlin.math.PI * 22.0 / STANDALONE_MASTER_RATE)
        var dcPrevX = 0.0
        var dcPrevY = 0.0
        for (i in master.indices) {
            if ((i and 1023) == 0) checkCancelled()
            val x = master[i].toDouble()
            val y = x - dcPrevX + dcAlpha * dcPrevY
            dcPrevX = x
            dcPrevY = y
            master[i] = y.toFloat()
        }
    }
    var peak = 0f
    for (i in master.indices) {
        if ((i and 1023) == 0) checkCancelled()
        peak = maxOf(peak, abs(master[i]))
    }
    if (peak > 0.86f) {
        val scale = 0.86f / peak
        for (i in master.indices) {
            if ((i and 1023) == 0) checkCancelled()
            master[i] *= scale
        }
    } else if (peak in 0.08f..0.55f) {
        // Gentle upward RMS/peak balance for quieter log-DAC chips without flattening ghost notes.
        val boost = minOf(1.45f, 0.80f / peak)
        for (i in master.indices) {
            if ((i and 1023) == 0) checkCancelled()
            master[i] *= boost
        }
    }
    val output = if (outputRate == STANDALONE_MASTER_RATE) {
        master
    } else {
        ExportRateConverter.halfRate(master, 1)
    }
    if (output.isNotEmpty()) {
        val fadeFrames = minOf(output.size / 2, outputRate / 200)
        for (i in 0 until fadeFrames) {
            val idx = output.size - 1 - i
            val w = 0.5f * (1f - kotlin.math.cos(kotlin.math.PI * i / fadeFrames.coerceAtLeast(1)).toFloat())
            output[idx] *= w
        }
        output[0] = 0f
        output[output.lastIndex] = 0f
    }
    return if (FloatRenderCapture.nativeOnly()) {
        for (i in output.indices) {
            if ((i and 1023) == 0) checkCancelled()
            FloatRenderCapture.record(output[i].toDouble())
        }
        FloatRenderCapture.finishNative(output.size, exactLength = true, fadeEnd = false)
        checkCancelled()
        ShortArray(0)
    } else {
        OfflineFloatAdmission.shorts(output.size) { i ->
            if ((i and 1023) == 0) checkCancelled()
            (output[i] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }
}

object Ay38910Kit {
    const val VERSION = 1
    private const val CHIP_CLOCK = 1_789_773.0
    private const val INTERNAL_RATE = STANDALONE_INTERNAL_RATE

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
        Voice("Channel A Bass", DrumVoice.KICK, ChipWaveform.PULSE_50, 0, 148f, 31f, 14500f),
        Voice("Channel B Drop", DrumVoice.KICK, ChipWaveform.PULSE_25, 5, 96f, 22f, 11800f),
        Voice("Tone Noise Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 14, 126f, 8f, 21800f, 0.68f),
        Voice("Noise Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 92f, 0f, 26500f),
        Voice("Metallic Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 32f, 0f, 30200f),
        Voice("Pedal Noise", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 58f, 0f, 17800f),
        Voice("Open Noise Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 185f, 0f, 24300f),
        Voice("Channel C Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 37, 46f, 8f, 9800f),
        Voice("Low Tone Tom", DrumVoice.TOM, ChipWaveform.PULSE_50, 12, 124f, 14f, 9200f),
        Voice("High Tone Tom", DrumVoice.TOM, ChipWaveform.PULSE_25, 21, 82f, 11f, 11200f),
        Voice("Narrow Pulse Block", DrumVoice.PERC, ChipWaveform.PULSE_12_5, 35, 54f, 5f, 8200f),
        Voice("Envelope Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_50, 40, 142f, 2f, 7600f),
        Voice("Ghost Noise Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 9, 48f, 6f, 13200f, 0.54f),
        Voice("Clocked Noise Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 104f, 0f, 15600f),
        Voice("Short Tone Clave", DrumVoice.PERC, ChipWaveform.PULSE_50, 44, 36f, 4f, 7200f),
        Voice("Long Noise Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_7BIT, 0, 250f, 0f, 28400f)
    )

    private val volumeDac = DoubleArray(16) { step ->
        if (step == 0) 0.0 else 10.0.pow((-42.0 * (15 - step) / 15.0) / 20.0)
    }

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        voices.mapIndexed { index, spec ->
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                baseHz = standalonePitchHz(rootNote, spec.semitones, scale),
                decayMs = spec.decayMs * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep,
                pitchDecayMs = (spec.decayMs * 0.34f).coerceIn(12f, 90f),
                attackMs = if (spec.voice == DrumVoice.CYMBAL) 1.2f else 0.35f,
                lfsrRateHz = spec.noiseHz,
                toneHz = 14000f,
                noiseMix = spec.noiseMix,
                level = 0.82f,
                seed = random.nextInt(),
                ay38910 = true,
                ay38910ProgramVersion = VERSION
            ).validated()
            KitPad(
                index,
                "AY-3-8910 ${spec.name}",
                ShortArray(0),
                muteGroup = if (index in 4..6) 1 else 0,
                chipPatch = patch
            )
        }

    fun supports(waveform: ChipWaveform): Boolean = waveform != ChipWaveform.SID_RING_MOD

    fun stepNoiseClock(currentHz: Float, delta: Int): Float {
        val values = floatArrayOf(3600f, 4100f, 4800f, 5600f, 6800f, 8200f, 9800f, 11800f, 14200f, 17000f, 20400f, 24400f, 29200f, 32000f)
        return stepChipNoiseClock(currentHz, delta, values, 800f, 32000f)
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
            val masterFrames = (decay * STANDALONE_MASTER_RATE).roundToInt()
                .coerceAtLeast(STANDALONE_MASTER_RATE / 40)
            val internalFrames = masterFrames * 2
            val pcm = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = p.baseHz.coerceIn(28f, 12000f).toDouble()
            val pitchDecay = p.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0005, p.attackMs.coerceIn(0.1f, 30f) / 1000.0)
            val noisePeriod = (CHIP_CLOCK / (16.0 * p.lfsrRateHz.coerceIn(800f, 32000f)))
                .roundToInt().coerceIn(1, 31)
            val noiseHz = CHIP_CLOCK / (16.0 * noisePeriod)
            val gain = p.level.toDouble() * velocity.coerceIn(0, 127) / 127.0
            val noiseMix = p.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val isClap = p.voice == DrumVoice.CLAP
            val isCowbell = p.voice == DrumVoice.COWBELL
            val isKick = p.voice == DrumVoice.KICK
            val isTom = p.voice == DrumVoice.TOM
            val isRim = p.voice == DrumVoice.RIMSHOT
            val clapSpacing = minOf(0.0095, decay / 6.0)
            val toneAlpha = if (p.toneHz < 13500f) {
                1.0 - exp(-2.0 * PI * p.toneHz.coerceIn(400f, 16000f) / INTERNAL_RATE)
            } else 1.0
            var tonePhase = 0.0
            var overtonePhase = 0.0
            var envOscPhase = 0.0
            var noiseAccumulator = 0.0
            var noiseRegister = if (p.waveform == ChipWaveform.LFSR_7BIT) {
                (p.seed and 0x7F).let { if (it == 0) 0x55 else it }
            } else {
                (p.seed and 0x1FFFF).let { if (it == 0) 0x1A555 else it }
            }
            var noiseSample = -1.0
            var toneLp = 0.0
            var previousInput = 0.0
            var previousOutput = 0.0
            val dcAlpha = exp(-2.0 * PI * 24.0 / INTERNAL_RATE)

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val time = i / INTERNAL_RATE.toDouble()
                val sweep = (1.0 - time / pitchDecay).coerceAtLeast(0.0)
                val arp = chipArpOffsetSemis(p, time)
                val targetHz = (baseHz * 2.0.pow((p.pitchSweepSemi * sweep * sweep + arp) / 12.0))
                    .coerceIn(20.0, INTERNAL_RATE * 0.45)
                val tonePeriod = (CHIP_CLOCK / (16.0 * targetHz)).roundToInt().coerceIn(1, 0x0FFF)
                val toneHz = CHIP_CLOCK / (16.0 * tonePeriod)
                tonePhase = (tonePhase + toneHz / INTERNAL_RATE) % 1.0
                if (isCowbell || isTom || isRim) {
                    val overtoneRatio = when {
                        isCowbell -> 1.49
                        isRim -> 1.52
                        else -> 1.34
                    }
                    overtonePhase = (overtonePhase + (toneHz * overtoneRatio) / INTERNAL_RATE) % 1.0
                }
                if (isCowbell || isKick) {
                    envOscPhase = (envOscPhase + (toneHz * 0.5) / INTERNAL_RATE) % 1.0
                }

                noiseAccumulator += noiseHz / INTERNAL_RATE
                while (noiseAccumulator >= 1.0) {
                    noiseAccumulator -= 1.0
                    if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        val feedback = ((noiseRegister shr 6) xor (noiseRegister shr 5)) and 1
                        noiseRegister = ((noiseRegister shl 1) or feedback) and 0x7F
                        if (noiseRegister == 0) noiseRegister = 0x55
                    } else {
                        val feedback = (noiseRegister xor (noiseRegister shr 3)) and 1
                        noiseRegister = (noiseRegister ushr 1) or (feedback shl 16)
                        if (noiseRegister == 0) noiseRegister = 0x1A555
                    }
                    noiseSample = if ((noiseRegister and 1) == 0) -1.0 else 1.0
                }

                val pulse = toneSample(p.waveform, tonePhase)
                val layeredTone = when {
                    isCowbell -> {
                        val chB = if (overtonePhase < 0.5) 1.0 else -1.0
                        val hwTriEnv = 1.0 - 2.0 * abs(2.0 * envOscPhase - 1.0)
                        (pulse * 0.58 + chB * 0.42) * (0.68 + 0.32 * hwTriEnv)
                    }
                    isKick && time < 0.018 -> {
                        val buzzEnv = 1.0 - (time / 0.018)
                        val hwBuzz = if (envOscPhase < 0.5) 1.0 else -1.0
                        pulse * (1.0 - 0.24 * buzzEnv) + hwBuzz * 0.24 * buzzEnv
                    }
                    isTom -> {
                        val overEnv = exp(-time / 0.022)
                        val chB = if (overtonePhase < 0.5) 1.0 else -1.0
                        pulse * (1.0 - 0.30 * overEnv) + chB * 0.30 * overEnv
                    }
                    isRim -> {
                        val overEnv = exp(-time / 0.011)
                        val chB = if (overtonePhase < 0.25) 1.0 else -1.0
                        pulse * (1.0 - 0.42 * overEnv) + chB * 0.42 * overEnv
                    }
                    else -> pulse
                }
                val oscillator = when (p.waveform) {
                    ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseSample
                    ChipWaveform.HYBRID_TRI_LFSR -> layeredTone * (1.0 - noiseMix) + noiseSample * noiseMix
                    else -> layeredTone
                }
                val attack = (time / attackSec).coerceIn(0.0, 1.0)
                val baseEnv = if (isClap && time < clapSpacing * 3.0) {
                    val burstIdx = (time / clapSpacing).toInt().coerceIn(0, 2)
                    val localT = time - burstIdx * clapSpacing
                    if (localT < 0.0038) (1.0 - localT / 0.0038).coerceIn(0.0, 1.0) * (0.76 + 0.10 * burstIdx) else 0.0
                } else {
                    val envT = if (isClap) (time - clapSpacing * 3.0).coerceAtLeast(0.0) else time
                    val progress = (envT / decay).coerceIn(0.0, 1.0)
                    (1.0 - progress).pow(0.88)
                }
                val envelope = (baseEnv * attack).coerceIn(0.0, 1.0)
                val volumeRegister = (envelope * 15.0).roundToInt().coerceIn(0, 15)
                val punch = SynthAudioCommon.transientMultiplier(time, p.transientPunch, 0.014, 0f)
                val rawInput = oscillator * volumeDac[volumeRegister] * gain * punch
                val input = if (toneAlpha < 1.0) {
                    toneLp += toneAlpha * (rawInput - toneLp)
                    toneLp
                } else rawInput
                val output = input - previousInput + dcAlpha * previousOutput
                previousInput = input
                previousOutput = output
                pcm[i] = output.toFloat()
            }
            finishStandaloneChipRender(pcm, outputRate, checked)
        }

    private fun toneSample(waveform: ChipWaveform, phase: Double): Double {
        val position = phase - floor(phase)
        return when (waveform) {
            ChipWaveform.PULSE_12_5 -> if (position < 0.125) 1.0 else -1.0
            ChipWaveform.PULSE_25 -> if (position < 0.25) 1.0 else -1.0
            ChipWaveform.PULSE_75 -> if (position < 0.75) 1.0 else -1.0
            ChipWaveform.TRIANGLE_4BIT -> (1.0 - 4.0 * abs(position - 0.5)).let {
                (it * 7.5).roundToInt() / 7.5
            }
            ChipWaveform.DPCM_1BIT -> when {
                position < 0.35 -> 1.0
                position < 0.70 -> -0.45
                else -> -1.0
            }
            else -> if (position < 0.5) 1.0 else -1.0
        }
    }
}

object Huc6280Kit {
    const val VERSION = 1
    private const val CHIP_CLOCK = 7_159_090.0
    private const val PSG_CLOCK = 3_579_545.0
    private const val INTERNAL_RATE = STANDALONE_INTERNAL_RATE
    private val volumeDac = DoubleArray(32) { step ->
        if (step == 0) 0.0 else 10.0.pow((-1.5 * (31 - step)) / 20.0)
    }
    private val ddaWave = intArrayOf(
        31, 30, 29, 27, 23, 19, 14, 10, 6, 3, 1, 0, 1, 4, 8, 13,
        18, 23, 27, 29, 28, 25, 20, 15, 11, 7, 5, 4, 6, 11, 18, 26
    )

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
        Voice("DDA Bass Strike", DrumVoice.KICK, ChipWaveform.DPCM_1BIT, 0, 132f, 28f, 12400f),
        Voice("Wavetable Sub Drop", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 4, 104f, 21f, 14600f),
        Voice("Wave Noise Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 15, 142f, 7f, 23600f, 0.62f),
        Voice("DDA Noise Burst", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 116f, 0f, 31800f),
        Voice("Five-Bit Closed Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 28f, 0f, 40200f),
        Voice("DDA Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.DPCM_1BIT, 0, 62f, 0f, 18200f),
        Voice("Long Wave Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 224f, 0f, 35200f),
        Voice("Wavetable Rim Pop", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 39, 38f, 9f, 9400f),
        Voice("Thirty-Two Step Floor Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 11, 158f, 12f, 8700f),
        Voice("DDA Rack Tom", DrumVoice.TOM, ChipWaveform.DPCM_1BIT, 23, 96f, 10f, 10500f),
        Voice("Wave RAM Wood Click", DrumVoice.PERC, ChipWaveform.PULSE_25, 34, 48f, 4f, 7900f),
        Voice("Five-Bit Bell", DrumVoice.COWBELL, ChipWaveform.TRIANGLE_4BIT, 41, 154f, 1f, 7100f),
        Voice("DDA Ghost Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 8, 53f, 5f, 12800f, 0.48f),
        Voice("Clocked Noise Scrape", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 112f, 0f, 17200f),
        Voice("DDA Clave", DrumVoice.PERC, ChipWaveform.DPCM_1BIT, 46, 34f, 3f, 7600f),
        Voice("Wave Noise Cymbal", DrumVoice.CYMBAL, ChipWaveform.LFSR_7BIT, 0, 286f, 0f, 38600f)
    )

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        voices.mapIndexed { index, spec ->
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                articulation = if (index == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
                baseHz = standalonePitchHz(rootNote, spec.semitones, scale),
                decayMs = spec.decayMs * (0.90f + random.nextFloat() * 0.18f),
                pitchSweepSemi = spec.sweep,
                pitchDecayMs = (spec.decayMs * 0.28f).coerceIn(10f, 110f),
                attackMs = if (spec.voice == DrumVoice.CYMBAL) 0.8f else 0.18f,
                lfsrRateHz = spec.noiseHz,
                toneHz = 14000f,
                noiseMix = spec.noiseMix,
                level = 0.88f,
                seed = random.nextInt(),
                huc6280 = true,
                huc6280ProgramVersion = VERSION
            ).validated()
            KitPad(
                index,
                "HuC6280 ${spec.name}",
                ShortArray(0),
                muteGroup = if (index in 4..6) 1 else 0,
                chipPatch = patch
            )
        }

    fun supports(waveform: ChipWaveform): Boolean = waveform != ChipWaveform.SID_RING_MOD

    fun stepNoiseClock(currentHz: Float, delta: Int): Float {
        val values = floatArrayOf(1000f, 1400f, 1900f, 2600f, 3600f, 5000f, 6900f, 9500f, 13000f, 17800f, 24400f, 33400f, 44000f)
        return stepChipNoiseClock(currentHz, delta, values, 1000f, 44000f)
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
            val masterFrames = (decay * STANDALONE_MASTER_RATE).roundToInt()
                .coerceAtLeast(STANDALONE_MASTER_RATE / 40)
            val internalFrames = masterFrames * 2
            val pcm = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = p.baseHz.coerceIn(28f, 12000f).toDouble()
            val pitchDecay = p.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0005, p.attackMs.coerceIn(0.1f, 30f) / 1000.0)
            val noiseReg = (32 - (PSG_CLOCK / (64.0 * p.lfsrRateHz.coerceIn(1747f, 44000f))).roundToInt()).coerceIn(0, 31)
            val noiseHz = (PSG_CLOCK / (64.0 * (32 - noiseReg).coerceAtLeast(1))).coerceAtMost(INTERNAL_RATE * 0.45)
            val gain = p.level.toDouble() * velocity.coerceIn(0, 127) / 127.0
            val noiseMix = p.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val waveTable = buildWaveTable(p.waveform)
            val isClap = p.voice == DrumVoice.CLAP
            val useFmMod = p.voice == DrumVoice.COWBELL || p.voice == DrumVoice.RIMSHOT || p.voice == DrumVoice.PERC
            val fmRatio = when (p.voice) {
                DrumVoice.COWBELL -> 1.50
                DrumVoice.RIMSHOT -> 2.14
                else -> 1.72
            }
            val clapSpacing = minOf(0.0095, decay / 6.0)
            val toneAlpha = if (p.toneHz < 13500f) {
                1.0 - exp(-2.0 * PI * p.toneHz.coerceIn(400f, 16000f) / INTERNAL_RATE)
            } else 1.0
            var wavePhase = 0.0
            var modPhase = 0.0
            var noiseAccumulator = 0.0
            var noiseRegister = if (p.waveform == ChipWaveform.LFSR_7BIT) {
                (p.seed and 0x7F).let { if (it == 0) 0x55 else it }
            } else {
                (p.seed and 0x3FFFF).let { if (it == 0) 0x2A555 else it }
            }
            var noiseSample = -1.0
            var toneLp = 0.0
            var previousInput = 0.0
            var previousOutput = 0.0
            val dcAlpha = exp(-2.0 * PI * 9.0 / INTERNAL_RATE)

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val time = i / INTERNAL_RATE.toDouble()
                val sweep = (1.0 - time / pitchDecay).coerceAtLeast(0.0)
                val arp = chipArpOffsetSemis(p, time)
                val targetHz = (baseHz * 2.0.pow((p.pitchSweepSemi * sweep * sweep + arp) / 12.0))
                    .coerceIn(20.0, INTERNAL_RATE * 0.45)
                val frequencyPeriod = (CHIP_CLOCK / (32.0 * targetHz)).roundToInt().coerceIn(1, 0x0FFF)
                val toneHz = CHIP_CLOCK / (32.0 * frequencyPeriod)
                wavePhase = (wavePhase + toneHz / INTERNAL_RATE) % 1.0
                val modOffset = if (useFmMod) {
                    modPhase = (modPhase + (toneHz * fmRatio) / INTERNAL_RATE) % 1.0
                    val modEnv = exp(-time / (decay * 0.35).coerceAtLeast(0.012))
                    waveTable[(modPhase * 32.0).toInt() and 31] * modEnv * 0.24
                } else 0.0

                noiseAccumulator += noiseHz / INTERNAL_RATE
                while (noiseAccumulator >= 1.0) {
                    noiseAccumulator -= 1.0
                    if (p.waveform == ChipWaveform.LFSR_7BIT) {
                        val feedback = ((noiseRegister shr 6) xor (noiseRegister shr 5)) and 1
                        noiseRegister = ((noiseRegister shl 1) or feedback) and 0x7F
                        if (noiseRegister == 0) noiseRegister = 0x55
                    } else {
                        val feedback = (noiseRegister xor (noiseRegister shr 1)) and 1
                        noiseRegister = (noiseRegister ushr 1) or (feedback shl 17)
                        if (noiseRegister == 0) noiseRegister = 0x2A555
                    }
                    noiseSample = if ((noiseRegister and 1) == 0) -1.0 else 1.0
                }

                val lookupPhase = (wavePhase + modOffset).let { it - floor(it) }
                val wavetableSample = waveTable[(lookupPhase * 32.0).toInt() and 31]
                val oscillator = when (p.waveform) {
                    ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseSample
                    ChipWaveform.HYBRID_TRI_LFSR ->
                        wavetableSample * (1.0 - noiseMix) + noiseSample * noiseMix
                    else -> wavetableSample
                }
                val attack = (time / attackSec).coerceIn(0.0, 1.0)
                val baseEnv = if (isClap && time < clapSpacing * 3.0) {
                    val burstIdx = (time / clapSpacing).toInt().coerceIn(0, 2)
                    val localT = time - burstIdx * clapSpacing
                    if (localT < 0.0038) (1.0 - localT / 0.0038).coerceIn(0.0, 1.0) * (0.76 + 0.10 * burstIdx) else 0.0
                } else {
                    val envT = if (isClap) (time - clapSpacing * 3.0).coerceAtLeast(0.0) else time
                    val progress = (envT / decay).coerceIn(0.0, 1.0)
                    (1.0 - progress).pow(0.82)
                }
                val envelope = (baseEnv * attack).coerceIn(0.0, 1.0)
                val volumeRegister = (envelope * 31.0).roundToInt().coerceIn(0, 31)
                val punch = SynthAudioCommon.transientMultiplier(time, p.transientPunch, 0.014, 0f)
                val rawInput = oscillator * volumeDac[volumeRegister] * gain * punch
                val input = if (toneAlpha < 1.0) {
                    toneLp += toneAlpha * (rawInput - toneLp)
                    toneLp
                } else rawInput
                val output = input - previousInput + dcAlpha * previousOutput
                previousInput = input
                previousOutput = output
                pcm[i] = output.toFloat()
            }
            finishStandaloneChipRender(pcm, outputRate, checked)
        }

    private fun buildWaveTable(waveform: ChipWaveform): DoubleArray = DoubleArray(32) { index ->
        val value = when (waveform) {
            ChipWaveform.PULSE_12_5 -> if (index < 4) 31 else 0
            ChipWaveform.PULSE_25 -> if (index < 8) 31 else 0
            ChipWaveform.PULSE_50 -> if (index < 16) 31 else 0
            ChipWaveform.PULSE_75 -> if (index < 24) 31 else 0
            ChipWaveform.TRIANGLE_4BIT -> if (index < 16) index * 2 else (31 - index) * 2
            ChipWaveform.DPCM_1BIT -> ddaWave[index]
            else -> if (index < 16) index * 2 else (31 - index) * 2
        }.coerceIn(0, 31)
        (value - 15.5) / 15.5
    }
}

internal fun stepChipNoiseClock(
    currentHz: Float,
    delta: Int,
    values: FloatArray,
    minHz: Float,
    maxHz: Float
): Float {
    if (delta == 0) return currentHz.coerceIn(minHz, maxHz)
    val current = currentHz.coerceIn(minHz, maxHz)
    val nearest = values.indices.minByOrNull { abs(values[it] - current) } ?: 0
    return values[(nearest + delta).coerceIn(0, values.lastIndex)].coerceIn(minHz, maxHz)
}
