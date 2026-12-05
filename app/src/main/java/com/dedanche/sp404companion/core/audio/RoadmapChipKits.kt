package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal object NesVrc6Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.VRC6)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

internal object NesVrc7Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.VRC7)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

internal object NesMmc5Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.MMC5)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

internal object Namco163Kit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.NAMCO_163)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

internal object Sunsoft5bKit {
    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        NesChipKit.patches(rootNote, scale, random, NesExpansionProfile.SUNSOFT_5B)

    fun supports(waveform: ChipWaveform): Boolean = NesChipKit.supports(waveform)
}

private object StandaloneChipKit {
    data class Voice(
        val name: String,
        val voice: DrumVoice,
        val waveform: ChipWaveform,
        val pitch: Int,
        val decayMs: Float,
        val sweep: Float = 0f,
        val noiseHz: Float = 18000f
    )

    val voices = listOf(
        Voice("Wave Kick", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 0, 120f, 24f),
        Voice("DDA Punch", DrumVoice.KICK, ChipWaveform.PULSE_50, 4, 88f, 18f),
        Voice("Tone Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 12, 140f, 8f, 22000f),
        Voice("Noise Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 105f, noiseHz = 28000f),
        Voice("Closed Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 38f, noiseHz = 42000f),
        Voice("Pedal Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 54f, noiseHz = 26000f),
        Voice("Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 210f, noiseHz = 38000f),
        Voice("Tone Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_25, 38, 42f, 7f),
        Voice("Low Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 12, 110f, 11f),
        Voice("High Tom", DrumVoice.TOM, ChipWaveform.PULSE_50, 19, 86f, 9f),
        Voice("Wood Block", DrumVoice.PERC, ChipWaveform.PULSE_75, 36, 52f, 4f),
        Voice("Pulse Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_50, 38, 118f),
        Voice("Ghost Tone", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 9, 44f, 7f, 12000f),
        Voice("Noise Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 96f, noiseHz = 15000f),
        Voice("Clave", DrumVoice.PERC, ChipWaveform.PULSE_25, 43, 38f, 3f),
        Voice("Metal Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_7BIT, 0, 280f, noiseHz = 30000f)
    )

    fun patches(
        prefix: String,
        ay38910: Boolean,
        huc6280: Boolean,
        rootNote: Int,
        scale: MusicalScale,
        random: Random
    ): List<KitPad> {
        val notes = scale.intervals
        return voices.mapIndexed { i, spec ->
            val inOctave = spec.pitch % 12
            val offset = notes.minByOrNull { kotlin.math.abs(it - inOctave) } ?: inOctave
            val midi = (rootNote + spec.pitch - inOctave + offset).coerceIn(21, 108)
            val tuned = 440.0 * StrictMath.pow(2.0, (midi - 69) / 12.0)
            val patch = ChipDrumPatch(
                voice = spec.voice,
                waveform = spec.waveform,
                baseHz = tuned.toFloat(),
                decayMs = spec.decayMs * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep,
                lfsrRateHz = spec.noiseHz,
                toneHz = 14000f,
                level = 0.85f,
                seed = random.nextInt(),
                ay38910 = ay38910,
                ay38910ProgramVersion = if (ay38910) Ay38910Kit.VERSION else 0,
                huc6280 = huc6280,
                huc6280ProgramVersion = if (huc6280) Huc6280Kit.VERSION else 0
            ).validated()
            KitPad(i, "$prefix ${spec.name}", ShortArray(0),
                muteGroup = if (i in 4..6) 1 else 0,
                chipPatch = patch)
        }
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        OfflineFloatAdmission.run {
            val checked = chipCancellation(checkCancelled)
            if (velocity <= 0 || patch.level <= 0f) {
                checked()
                return@run FloatRenderCapture.silence(OfflineRenderRate.current / 10)
            }
            val rate = OfflineRenderRate.current
            val frames = (patch.decayMs / 1000f * rate).roundToInt().coerceAtLeast(rate / 50)
            val pcm = OfflineFloatAdmission.floats(frames)
            val baseHz = patch.baseHz.coerceIn(28f, 12000f).toDouble()
            val decay = patch.decayMs.coerceIn(20f, 1200f) / 1000.0
            val noise = FastAudioRng(patch.seed.toLong())
            var pulsePhase = 0.0
            var noiseState = 0x4000
            for (i in pcm.indices) {
                if ((i and 1023) == 0) checked()
                val t = i / rate.toDouble()
                val sweep = StrictMath.pow(2.0, -patch.pitchSweepSemi * t / maxOf(0.01, decay) / 12.0)
                val hz = baseHz * sweep
                pulsePhase = (pulsePhase + hz / rate) % 1.0
                val pulse = if (pulsePhase < 0.5) 0.75 else -0.75
                val triangle = 4.0 * kotlin.math.abs(pulsePhase - 0.5) - 1.0
                val noiseSample = if (noise.nextBoolean()) -0.6 else 0.6
                val hardwareWaveform = if (patch.ay38910) {
                    val ayTone = if (pulsePhase < 0.5) 0.72 else -0.72
                    val ayNoise = noiseSample
                    val ayEnvelopeLevel = if (((i / maxOf(1, rate / 16)) and 1) == 0) 1.0 else 0.35
                    when (patch.waveform) {
                        ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> ayNoise * ayEnvelopeLevel
                        ChipWaveform.HYBRID_TRI_LFSR ->
                            ayTone * (1.0 - patch.noiseMix.toDouble()) +
                                ayNoise * patch.noiseMix.toDouble()
                        else -> ayTone
                    }
                } else if (patch.huc6280) {
                    val sampleIndex = ((pulsePhase * 32.0).toInt() and 31)
                    val dda = if (pulsePhase < 0.5) 0.72 else -0.72
                    val tableValue = sin(2.0 * PI * sampleIndex / 32.0)
                    if (patch.waveform == ChipWaveform.PULSE_50 ||
                        patch.waveform == ChipWaveform.PULSE_25 ||
                        patch.waveform == ChipWaveform.PULSE_75 ||
                        patch.waveform == ChipWaveform.PULSE_12_5
                    ) dda else tableValue
                } else {
                    when (patch.waveform) {
                    ChipWaveform.PULSE_12_5 -> if (pulsePhase < 0.125) 0.8 else -0.8
                    ChipWaveform.PULSE_25 -> if (pulsePhase < 0.25) 0.8 else -0.8
                    ChipWaveform.PULSE_50 -> pulse
                    ChipWaveform.PULSE_75 -> if (pulsePhase < 0.75) 0.8 else -0.8
                    ChipWaveform.TRIANGLE_4BIT -> triangle
                    ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseSample
                    ChipWaveform.HYBRID_TRI_LFSR ->
                        triangle * (1.0 - patch.noiseMix.toDouble()) + noiseSample * patch.noiseMix.toDouble()
                    ChipWaveform.SID_RING_MOD -> pulse * triangle
                    ChipWaveform.DPCM_1BIT -> if (noiseState and 1 == 0) -0.7 else 0.7
                    }
                }
                noiseState = ((noiseState shl 1) xor if (noiseState and 1 != 0) 0x691 else 0) and 0x7FFF
                val attack = (t / maxOf(0.0005, (patch.attackMs / 1000f).toDouble())).coerceAtMost(1.0)
                val envelope = exp(-t / decay * 4.5) * attack
                val gain = patch.level.toDouble() * velocity.toDouble() / 127.0
                pcm[i] = (hardwareWaveform * envelope * gain).toFloat()
            }
            val peak = pcm.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
            if (peak > 0.86f) {
                val gain = 0.86f / peak
                for (i in pcm.indices) pcm[i] *= gain
            }
            val master = ExportRateConverter.halfRate(pcm, 1)
            if (FloatRenderCapture.nativeOnly()) {
                for (i in master.indices) FloatRenderCapture.record(master[i].toDouble())
                FloatRenderCapture.finishNative(master.size, exactLength = true, fadeEnd = false)
                checked()
                ShortArray(0)
            } else {
                OfflineFloatAdmission.shorts(master.size) { i ->
                    (master[i] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
}

internal object Ay38910Kit {
    const val VERSION = 1

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        StandaloneChipKit.patches("AY-3-8910", ay38910 = true, huc6280 = false,
            rootNote, scale, random)

    fun supports(waveform: ChipWaveform): Boolean =
        waveform != ChipWaveform.SID_RING_MOD

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        StandaloneChipKit.render(patch, velocity, checkCancelled)
}

internal object Huc6280Kit {
    const val VERSION = 1

    fun patches(rootNote: Int, scale: MusicalScale, random: Random): List<KitPad> =
        StandaloneChipKit.patches("HuC6280", ay38910 = false, huc6280 = true,
            rootNote, scale, random)

    fun supports(waveform: ChipWaveform): Boolean =
        waveform != ChipWaveform.SID_RING_MOD

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        StandaloneChipKit.render(patch, velocity, checkCancelled)
}
