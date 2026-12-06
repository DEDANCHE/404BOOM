package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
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
                articulation = if (i == 5) VoiceArticulation.PEDAL else VoiceArticulation.STANDARD,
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

    private const val MASTER_RATE = OfflineRenderRate.HIGH
    private const val INTERNAL_RATE = MASTER_RATE * 2

    private val HUC_TABLE_TRI = DoubleArray(32) { i ->
        val tri = if (i < 16) i / 15.0 else (31 - i) / 15.0
        val q = (tri * 31.0).roundToInt() / 31.0
        q * 2.0 - 1.0
    }
    private val HUC_TABLE_DPCM = DoubleArray(32) { i ->
        val v = if (i < 12) (i * 2.4).roundToInt().coerceAtMost(31) else ((31 - i) * 1.4).roundToInt().coerceIn(0, 31)
        (v / 31.0) * 2.0 - 1.0
    }

    private fun hucTableSample(waveform: ChipWaveform, index: Int): Double {
        val idx = index and 31
        return when (waveform) {
            ChipWaveform.PULSE_12_5 -> if (idx < 4) 0.80 else -0.80
            ChipWaveform.PULSE_25 -> if (idx < 8) 0.80 else -0.80
            ChipWaveform.PULSE_50 -> if (idx < 16) 0.80 else -0.80
            ChipWaveform.PULSE_75 -> if (idx < 24) 0.80 else -0.80
            ChipWaveform.TRIANGLE_4BIT -> HUC_TABLE_TRI[idx]
            ChipWaveform.DPCM_1BIT -> HUC_TABLE_DPCM[idx]
            else -> HUC_TABLE_TRI[idx]
        }
    }

    fun stepNoiseClock(currentHz: Float, delta: Int, minHz: Float, maxHz: Float): Float {
        if (delta == 0) return currentHz.coerceIn(minHz, maxHz)
        val table = floatArrayOf(1200f, 1800f, 2600f, 3800f, 5400f, 7600f, 10500f, 14000f, 18000f, 22000f, 26000f, 30000f, 34000f, 38000f, 42000f)
        val cur = currentHz.coerceIn(minHz, maxHz)
        var bestIdx = 0
        var bestDist = abs(table[0] - cur)
        for (i in 1 until table.size) {
            val d = abs(table[i] - cur)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        val next = (bestIdx + delta).coerceIn(0, table.lastIndex)
        return table[next].coerceIn(minHz, maxHz)
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        OfflineFloatAdmission.run {
            val checked = chipCancellation(checkCancelled)
            if (velocity <= 0 || patch.level <= 0f) {
                checked()
                return@run FloatRenderCapture.silence(OfflineRenderRate.current / 10)
            }
            val outRate = OfflineRenderRate.current
            val masterFrames = (patch.decayMs.coerceIn(20f, 1200f) / 1000f * MASTER_RATE).roundToInt()
                .coerceAtLeast(MASTER_RATE / 40) // >= 25 ms (>= 1200 frames @ 48 kHz)
            val internalFrames = masterFrames * 2
            val raw = OfflineFloatAdmission.floats(internalFrames)
            val baseHz = patch.baseHz.coerceIn(28f, 12000f).toDouble()
            val decay = patch.decayMs.coerceIn(20f, 1200f) / 1000.0
            val pitchDecay = patch.pitchDecayMs.coerceIn(2f, 300f) / 1000.0
            val attackSec = maxOf(0.0005, (patch.attackMs / 1000f).toDouble())
            val fadeOutSec = minOf(0.005, decay * 0.25)
            val fadeStartSec = (decay - fadeOutSec).coerceAtLeast(0.0)
            val noiseClockHz = patch.lfsrRateHz.coerceIn(800f, if (patch.ay38910) 32000f else 44000f).toDouble()
            val shortLfsr = patch.waveform == ChipWaveform.LFSR_7BIT
            val noiseMix = patch.noiseMix.toDouble().coerceIn(0.0, 1.0)
            val gain = patch.level.toDouble() * velocity.toDouble() / 127.0

            var pulsePhase = 0.0
            var noiseAccum = 0.0
            var lfsr = (patch.seed and 0x1FFFF).let { if (it == 0) 0x15A3B else it }
            var noiseOut = -0.75
            // One-pole 28 Hz DC blocker on internal oversampled rate
            val hpAlpha = exp(-2.0 * PI * 28.0 / INTERNAL_RATE)
            var hpPrevX = 0.0
            var hpPrevY = 0.0

            for (i in 0 until internalFrames) {
                if ((i and 1023) == 0) checked()
                val t = i / INTERNAL_RATE.toDouble()
                val rem = (1.0 - t / pitchDecay).coerceAtLeast(0.0)
                val hz = (baseHz * 2.0.pow(patch.pitchSweepSemi * rem * rem / 12.0))
                    .coerceIn(20.0, INTERNAL_RATE * 0.45)
                pulsePhase = (pulsePhase + hz / INTERNAL_RATE) % 1.0

                noiseAccum += noiseClockHz / INTERNAL_RATE
                while (noiseAccum >= 1.0) {
                    noiseAccum -= 1.0
                    if (shortLfsr) {
                        val bit = ((lfsr shr 6) xor (lfsr shr 5)) and 1
                        lfsr = ((lfsr shl 1) or bit) and 0x7F
                        if (lfsr == 0) lfsr = 0x55
                    } else if (patch.ay38910) {
                        // AY-3-8910 17-bit LFSR (taps 0 and 3)
                        val bit = (lfsr xor (lfsr shr 3)) and 1
                        lfsr = (lfsr ushr 1) or (bit shl 16)
                        if (lfsr == 0) lfsr = 0x1A555
                    } else {
                        // HuC6280 18-bit LFSR (taps 0 and 1)
                        val bit = (lfsr xor (lfsr shr 1)) and 1
                        lfsr = (lfsr ushr 1) or (bit shl 17)
                        if (lfsr == 0) lfsr = 0x2A555
                    }
                    noiseOut = if ((lfsr and 1) != 0) 0.78 else -0.78
                }

                val sample = if (patch.ay38910) {
                    val ayTone = when (patch.waveform) {
                        ChipWaveform.PULSE_12_5 -> if (pulsePhase < 0.125) 0.78 else -0.78
                        ChipWaveform.PULSE_25 -> if (pulsePhase < 0.25) 0.78 else -0.78
                        ChipWaveform.PULSE_75 -> if (pulsePhase < 0.75) 0.78 else -0.78
                        ChipWaveform.TRIANGLE_4BIT -> {
                            val q = ((4.0 * abs(pulsePhase - 0.5) - 1.0) * 7.5).roundToInt() / 7.5
                            q * 0.85
                        }
                        ChipWaveform.DPCM_1BIT -> if (pulsePhase < 0.35) 0.80 else if (pulsePhase < 0.70) -0.40 else -0.80
                        else -> if (pulsePhase < 0.5) 0.78 else -0.78
                    }
                    when (patch.waveform) {
                        ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseOut
                        ChipWaveform.HYBRID_TRI_LFSR -> ayTone * (1.0 - noiseMix) + noiseOut * noiseMix
                        else -> ayTone
                    }
                } else {
                    val waveTone = hucTableSample(patch.waveform, (pulsePhase * 32.0).toInt())
                    when (patch.waveform) {
                        ChipWaveform.LFSR_15BIT, ChipWaveform.LFSR_7BIT -> noiseOut
                        ChipWaveform.HYBRID_TRI_LFSR -> waveTone * (1.0 - noiseMix) + noiseOut * noiseMix
                        else -> waveTone
                    }
                }

                val attack = (t / attackSec).coerceAtMost(1.0)
                val fadeOut = if (t >= fadeStartSec && fadeOutSec > 0.0) {
                    ((decay - t) / fadeOutSec).coerceIn(0.0, 1.0)
                } else {
                    1.0
                }
                val envelope = exp(-t / decay * 4.5) * attack * fadeOut
                val rawSample = sample * envelope * gain
                val hpY = rawSample - hpPrevX + hpAlpha * hpPrevY
                hpPrevX = rawSample
                hpPrevY = hpY
                raw[i] = hpY.toFloat()
            }

            val master = ExportRateConverter.halfRate(raw, 1)
            checked()
            var peak = 0f
            for (i in master.indices) {
                if ((i and 1023) == 0) checked()
                val a = abs(master[i])
                if (a > peak) peak = a
            }
            if (peak > 0.86f) {
                val scale = 0.86f / peak
                for (i in master.indices) {
                    if ((i and 1023) == 0) checked()
                    master[i] *= scale
                }
            }
            val output = if (outRate == MASTER_RATE) master else ExportRateConverter.halfRate(master, 1)
            if (output.isNotEmpty()) {
                output[0] = 0f
                output[output.lastIndex] = 0f
            }
            if (FloatRenderCapture.nativeOnly()) {
                for (i in output.indices) {
                    if ((i and 1023) == 0) checked()
                    FloatRenderCapture.record(output[i].toDouble())
                }
                FloatRenderCapture.finishNative(output.size, exactLength = true, fadeEnd = false)
                checked()
                ShortArray(0)
            } else {
                OfflineFloatAdmission.shorts(output.size) { i ->
                    if ((i and 1023) == 0) checked()
                    (output[i] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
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

    fun stepNoiseClock(currentHz: Float, delta: Int): Float =
        StandaloneChipKit.stepNoiseClock(currentHz, delta, 800f, 32000f)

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

    fun stepNoiseClock(currentHz: Float, delta: Int): Float =
        StandaloneChipKit.stepNoiseClock(currentHz, delta, 1000f, 44000f)

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray =
        StandaloneChipKit.render(patch, velocity, checkCancelled)
}
