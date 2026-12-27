package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.roundToInt

/** Register programs and rendering for persisted NES NTSC kit patches. */
object NesChipKit {
    const val VERSION_1 = 1
    const val VERSION_2 = 2
    const val CURRENT_VERSION = 3
    const val MMC5_PCM_VERSION = 4
    private const val CLOCK = Nes2A03.CLOCK_HZ
    private val noisePeriods = intArrayOf(4, 8, 16, 32, 64, 96, 128, 160, 202, 254, 380, 508, 762, 1016, 2034, 4068)

    private data class Voice(
        val name: String,
        val voice: DrumVoice,
        val waveform: ChipWaveform,
        val pitch: Int,
        val decayMs: Float,
        val sweep: Float = 0f,
        val noiseHz: Float = 16000f,
        val muteGroup: Int = 0
    )

    private val voices = listOf(
        Voice("NES Triangle Kick", DrumVoice.KICK, ChipWaveform.TRIANGLE_4BIT, 0, 120f, 24f),
        Voice("NES DMC Kick", DrumVoice.KICK, ChipWaveform.DPCM_1BIT, 0, 66f),
        Voice("NES Noise Snare", DrumVoice.SNARE, ChipWaveform.HYBRID_TRI_LFSR, 7, 135f, noiseHz = 18000f),
        Voice("NES Noise Clap", DrumVoice.CLAP, ChipWaveform.LFSR_15BIT, 0, 118f, noiseHz = 23500f),
        Voice("NES Closed Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_15BIT, 0, 36f, noiseHz = 46500f, muteGroup = 1),
        Voice("NES Short Hat", DrumVoice.CLOSED_HAT, ChipWaveform.LFSR_7BIT, 0, 52f, noiseHz = 38000f, muteGroup = 1),
        Voice("NES Open Hat", DrumVoice.OPEN_HAT, ChipWaveform.LFSR_15BIT, 0, 220f, noiseHz = 42000f, muteGroup = 1),
        Voice("NES Pulse Rim", DrumVoice.RIMSHOT, ChipWaveform.PULSE_12_5, 38, 36f, 7f),
        Voice("NES Low Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 12, 105f, 11f),
        Voice("NES High Tom", DrumVoice.TOM, ChipWaveform.TRIANGLE_4BIT, 19, 82f, 8f),
        Voice("NES Pulse Block", DrumVoice.PERC, ChipWaveform.PULSE_25, 36, 52f, 4f),
        Voice("NES Twin Pulse Bell", DrumVoice.COWBELL, ChipWaveform.PULSE_50, 38, 118f),
        Voice("NES DMC Ghost", DrumVoice.SNARE, ChipWaveform.DPCM_1BIT, 9, 38f),
        Voice("NES Noise Shaker", DrumVoice.SHAKER, ChipWaveform.LFSR_15BIT, 0, 94f, noiseHz = 11200f),
        Voice("NES Pulse Clave", DrumVoice.PERC, ChipWaveform.PULSE_75, 43, 43f),
        Voice("NES Short Noise Crash", DrumVoice.CYMBAL, ChipWaveform.LFSR_7BIT, 0, 285f, noiseHz = 27400f)
    )

    fun patches(
        rootNote: Int,
        scale: MusicalScale,
        random: kotlin.random.Random,
        expansion: NesExpansionProfile = NesExpansionProfile.NONE
    ): List<KitPad> {
        val notes = scale.intervals
        return voices.mapIndexed { i, spec ->
            val inOctave = spec.pitch % 12
            val offset = notes.minByOrNull { kotlin.math.abs(it - inOctave) } ?: inOctave
            val midi = (rootNote + spec.pitch - inOctave + offset).coerceIn(21, 108)
            val tuned = 440.0 * StrictMath.pow(2.0, (midi - 69) / 12.0)
            val prefix = if (expansion == NesExpansionProfile.NONE) "" else "${expansion.label} "
            val decayScale = when (expansion) {
                NesExpansionProfile.VRC6 -> if (spec.voice == DrumVoice.KICK || spec.voice == DrumVoice.TOM) 1.12f else 1f
                NesExpansionProfile.VRC7 -> when (spec.voice) {
                    DrumVoice.COWBELL -> 1.15f
                    DrumVoice.SNARE, DrumVoice.RIMSHOT -> 0.92f
                    else -> 1f
                }
                NesExpansionProfile.MMC5 -> if (spec.voice == DrumVoice.KICK || i == 12) 0.90f else 1f
                NesExpansionProfile.NAMCO_163 -> if (spec.voice == DrumVoice.TOM || spec.voice == DrumVoice.COWBELL || spec.voice == DrumVoice.KICK) 1.16f else 1f
                NesExpansionProfile.SUNSOFT_5B -> when (spec.voice) {
                    DrumVoice.CLOSED_HAT -> 0.86f
                    DrumVoice.COWBELL -> 1.14f
                    else -> 1f
                }
                NesExpansionProfile.NONE -> 1f
            }
            val sweepBoost = when (expansion) {
                NesExpansionProfile.VRC6 -> if (spec.voice == DrumVoice.KICK) 4f else 0f
                NesExpansionProfile.SUNSOFT_5B -> if (spec.voice == DrumVoice.KICK) 3f else 0f
                else -> 0f
            }
            val wf = if (expansion == NesExpansionProfile.VRC6 && i == 10) ChipWaveform.PULSE_12_5 else spec.waveform
            val patch = ChipDrumPatch(
                voice = spec.voice, waveform = wf, baseHz = tuned.toFloat(),
                decayMs = spec.decayMs * decayScale * (0.94f + random.nextFloat() * 0.12f),
                pitchSweepSemi = spec.sweep + sweepBoost, lfsrRateHz = spec.noiseHz,
                toneHz = 14000f, drive = 0f, transientPunch = 0f,
                level = 0.85f, seed = random.nextInt(),
                nesProgramVersion = if (expansion == NesExpansionProfile.MMC5) MMC5_PCM_VERSION else CURRENT_VERSION,
                nesExpansionProfile = expansion
            ).validated()
            KitPad(i, "$prefix${spec.name.removePrefix("NES ")}", ShortArray(0),
                muteGroup = spec.muteGroup, chipPatch = patch)
        }
    }

    fun supports(waveform: ChipWaveform): Boolean = waveform != ChipWaveform.SID_RING_MOD

    private fun noisePeriodIndex(rateHz: Float): Int =
        noisePeriods.indices.minBy { kotlin.math.abs(CLOCK.toDouble() / noisePeriods[it] - rateHz) }

    fun noiseClockHz(rateHz: Float): Float = CLOCK.toFloat() / noisePeriods[noisePeriodIndex(rateHz)]

    fun stepNoiseClock(rateHz: Float, steps: Int): Float {
        val current = noisePeriodIndex(rateHz)
        val next = (current - steps).coerceIn(noisePeriodIndex(48000f), noisePeriods.lastIndex)
        return if (next == current) rateHz else CLOCK.toFloat() / noisePeriods[next]
    }

    fun render(patch: ChipDrumPatch, velocity: Int, checkCancelled: () -> Unit): ShortArray = OfflineFloatAdmission.run {
        val validated = patch.validated()
        val checked = chipCancellation(checkCancelled)
        val rate = OfflineRenderRate.current
        if (velocity <= 0 || validated.level <= 0f) return@run FloatRenderCapture.silence(rate / 10)
        val master = NesPadRenderer.renderMaster(
            program(validated, velocity),
            includeLegacy440HzHighPass = validated.nesProgramVersion <= VERSION_2,
            checkCancelled = checked
        )
        val samples = if (rate == NesPadRenderer.MASTER_RATE) master else ExportRateConverter.halfRate(master, 1)
        val gain = validated.level * (0.26f + 0.74f * velocity.coerceIn(1, 127) / 127f)
        val attackFrames = (rate * validated.attackMs / 1000f).roundToInt().coerceAtLeast(1)
        val fadeFrames = rate / 200
        val ceiling = if (validated.nesProgramVersion >= CURRENT_VERSION) 0.86f else 0.98f
        var peak = ceiling
        for (i in samples.indices) {
            if ((i and 1023) == 0) checked()
            val attack = (i.toFloat() / attackFrames).coerceAtMost(1f)
            val ending = ((samples.lastIndex - i).toFloat() / fadeFrames).coerceAtMost(1f)
            samples[i] *= gain * attack * ending
            peak = maxOf(peak, kotlin.math.abs(samples[i]))
        }
        val headroom = ceiling / peak
        if (FloatRenderCapture.nativeOnly()) {
            for (i in samples.indices) {
                if ((i and 1023) == 0) checked()
                FloatRenderCapture.record((samples[i] * headroom).toDouble())
            }
            FloatRenderCapture.finishNative(samples.size, exactLength = true, fadeEnd = false)
            checked()
            ShortArray(0)
        } else {
            OfflineFloatAdmission.shorts(samples.size) { i ->
                if ((i and 1023) == 0) checked()
                (samples[i] * headroom * 32767f).roundToInt().toShort()
            }
        }
    }

    fun program(patch: ChipDrumPatch, velocity: Int): NesPadProgram {
        val writes = mutableListOf<NesRegisterWrite>()
        val duration = patch.decayMs.toDouble()
        val hasArp = patch.arpSemitones.size > 1
        val arpStepMs = 1000.0 / ((if (patch.tickRateHz > 0f) patch.tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0) / patch.arpTickDiv.coerceIn(1, 4))
        fun at(ms: Double) = (ms * CLOCK / 1000.0).roundToInt()
        fun write(cycle: Int, address: Int, value: Int) {
            writes += NesRegisterWrite(cycle, address, value)
        }

        val triangle = patch.waveform == ChipWaveform.TRIANGLE_4BIT || patch.waveform == ChipWaveform.HYBRID_TRI_LFSR
        val noise = patch.waveform.isNoiseOnly || patch.waveform == ChipWaveform.HYBRID_TRI_LFSR
        val dmc = patch.waveform == ChipWaveform.DPCM_1BIT
        val pulse = !triangle && !noise && !dmc
        val twin = pulse && patch.voice == DrumVoice.COWBELL
        val mask = (if (triangle) 4 else 0) or (if (noise) 8 else 0) or
            (if (dmc) 16 else 0) or (if (pulse) 1 else 0) or (if (twin) 2 else 0)
        val volume = (8.0 + 7.0 * velocity / 127.0).roundToInt().coerceIn(1, 15)
        write(0, 0x4015, mask)

        if (triangle) write(0, 0x4008, 0xFF)
        val duty = when (patch.waveform) {
            ChipWaveform.PULSE_12_5 -> 0
            ChipWaveform.PULSE_25 -> 1
            ChipWaveform.PULSE_50 -> 2
            else -> 3
        }
        if (pulse || triangle) {
            val retunes = if (patch.pitchSweepSemi == 0f) 1 else 6
            val stepMs = minOf(duration / 8, patch.pitchDecayMs / 4.0).coerceAtLeast(0.5)
            val previousPulseHigh = IntArray(2) { -1 }
            fun writeToneAt(cycle: Int, hz: Double) {
                if (triangle) {
                    val period = (CLOCK / (32.0 * hz)).roundToInt().minus(1).coerceIn(2, 2047)
                    write(cycle, 0x400A, period and 255)
                    write(cycle, 0x400B, 0x08 or (period ushr 8))
                } else {
                    for (channel in 0 until if (twin) 2 else 1) {
                        val address = 0x4000 + channel * 4
                        val ratio = if (channel == 0) 1.0 else 1.48
                        val period = (CLOCK / (16.0 * hz * ratio)).roundToInt().minus(1).coerceIn(8, 2047)
                        // Disable sweep and use the negate target so low registers remain audible.
                        write(cycle, address + 1, 0x08)
                        write(cycle, address + 2, period and 255)
                        val high = 0x08 or (period ushr 8)
                        // The high register restarts the duty phase even when its value is unchanged.
                        if (patch.nesProgramVersion == VERSION_1 || previousPulseHigh[channel] != high) {
                            write(cycle, address + 3, high)
                            previousPulseHigh[channel] = high
                        }
                    }
                }
            }
            if (!hasArp) {
                for (i in 0 until retunes) {
                    val tMs = i * stepMs
                    val semitones = patch.pitchSweepSemi * (retunes - 1 - i) / maxOf(1, retunes - 1)
                    val hz = patch.baseHz * StrictMath.pow(2.0, semitones / 12.0)
                    writeToneAt(at(tMs), hz)
                }
            } else {
                val sweepEndMs = (retunes - 1) * stepMs
                val times = sortedSetOf<Double>()
                for (i in 0 until retunes) times += i * stepMs
                var tick = 1
                while (true) {
                    val tMs = tick * arpStepMs
                    if (tMs >= duration) break
                    times += tMs
                    tick++
                }
                for (tMs in times) {
                    val semitones = if (retunes > 1 && sweepEndMs > 0.0 && tMs < sweepEndMs) {
                        patch.pitchSweepSemi * (1.0 - tMs / sweepEndMs)
                    } else 0.0
                    val arpSemi = chipArpOffsetSemis(patch, tMs / 1000.0)
                    val hz = patch.baseHz * StrictMath.pow(2.0, (semitones + arpSemi) / 12.0)
                    writeToneAt(at(tMs), hz)
                }
            }
        }
        if (pulse) {
            val pulseSteps = if (patch.nesExpansionProfile != NesExpansionProfile.NONE) 16 else 8
            for (step in 0 until pulseSteps) {
                val gain = ((pulseSteps - step) * volume / pulseSteps).coerceAtLeast(1)
                val cycle = at(step * duration / pulseSteps)
                write(cycle, 0x4000, (duty shl 6) or 0x30 or gain)
                if (twin) write(cycle, 0x4004, 0xB0 or maxOf(1, gain * 2 / 3))
            }
        }
        if (noise) {
            val shortMode = if (patch.waveform == ChipWaveform.LFSR_7BIT) 0x80 else 0
            val period = noisePeriodIndex(patch.lfsrRateHz)
            write(0, 0x400E, shortMode or period)
            val bursts = if (patch.voice == DrumVoice.CLAP) 4 else 1
            for (burst in 0 until bursts) {
                val cycle = at(burst * minOf(10.0, duration / 5))
                write(cycle, 0x400C, 0x30 or volume)
                write(cycle, 0x400F, 0x08)
                if (burst + 1 < bursts) write(cycle + at(minOf(5.0, duration / 9)), 0x400C, 0x30)
            }
            val finalBurstMs = (bursts - 1) * minOf(10.0, duration / 5)
            val noiseSteps = if (patch.nesProgramVersion >= CURRENT_VERSION) 16 else 8
            // End the hybrid kick's noise strike independently of its triangle body.
            val noiseEndMs = if (triangle && patch.voice == DrumVoice.KICK) minOf(duration, 44.0) else duration
            for (step in 1 until noiseSteps) {
                val gain = ((noiseSteps - step) * volume / noiseSteps).coerceAtLeast(
                    if (patch.nesProgramVersion >= CURRENT_VERSION && step >= noiseSteps - 1) 0 else 1
                )
                write(at(finalBurstMs + step * (noiseEndMs - finalBurstMs) / noiseSteps), 0x400C, 0x30 or gain)
            }
            if (noiseEndMs < duration) write(at(noiseEndMs), 0x400C, 0x30)
        }
        val memory = if (dmc) {
            val count = ((duration * CLOCK / 54 / 8000 - 1) / 16).roundToInt().coerceIn(0, 255)
            // DMC enable follows the address and length writes at the same cycle.
            writes.clear()
            write(0, 0x4010, 15)
            write(0, 0x4011, 64)
            write(0, 0x4012, 0)
            write(0, 0x4013, count)
            write(0, 0x4015, mask)
            encodeDmc(
                patch.baseHz.toDouble(),
                duration / 1000.0,
                count * 16 + 1,
                patch.voice == DrumVoice.SNARE,
                noiseShaping = patch.nesProgramVersion >= CURRENT_VERSION
            )
        } else ByteArray(0)
        if (dmc && patch.nesProgramVersion <= VERSION_2) write(at(duration), 0x4011, 64)
        write(at(duration), 0x4015, 0)
        val profileWrites = expansionWrites(patch.nesExpansionProfile, patch.nesProgramVersion, ::at, duration, velocity)
        writes += profileWrites
        return NesPadProgram(
            at(duration + 40),
            writes.sortedBy { it.cycle },
            memory,
            patch.nesExpansionProfile,
            expansionBaseHz = patch.baseHz.toDouble(),
            expansionIsNoiseOnly = patch.waveform.isNoiseOnly,
            expansionPitchSweepSemi = patch.pitchSweepSemi.toDouble(),
            expansionPitchDecayMs = patch.pitchDecayMs.toDouble(),
            expansionVoice = patch.voice,
            arpSemitones = patch.arpSemitones,
            tickRateHz = patch.tickRateHz,
            arpTickDiv = patch.arpTickDiv,
            arpMode = patch.arpMode,
            arpSeed = patch.seed
        )
    }

    private fun encodeDmc(
        hz: Double,
        duration: Double,
        size: Int,
        ghost: Boolean,
        noiseShaping: Boolean = false
    ): ByteArray {
        val bytes = ByteArray(size)
        val clock = CLOCK / 54.0
        var dac = 64
        var err = 0.0
        for (i in 0 until size * 8) {
            val t = i / clock
            val env = StrictMath.exp(-5.0 * t / duration)
            val phase = hz * t + (if (ghost) 1.1 else 1.6) * (1 - StrictMath.exp(-110 * t))
            val body = StrictMath.sin(2 * PI * phase)
            val click = StrictMath.sin(2 * PI * hz * 7 * t) * StrictMath.exp(-150 * t)
            val target = 64.0 + (28.0 * body + 11.0 * click) * env
            val up = if (noiseShaping) (target + 0.55 * err > dac) else (target > dac)
            if (up) bytes[i shr 3] = (bytes[i shr 3].toInt() or (1 shl (i and 7))).toByte()
            dac = Nes2A03.stepDmc(dac, up)
            if (noiseShaping) err = (target - dac).coerceIn(-8.0, 8.0)
        }
        return bytes
    }

    private fun expansionWrites(
        expansion: NesExpansionProfile,
        programVersion: Int,
        at: (Double) -> Int,
        duration: Double,
        velocity: Int
    ): List<NesRegisterWrite> {
        if (expansion == NesExpansionProfile.NONE) return emptyList()
        val end = at(duration)
        val volume = (8.0 + 7.0 * velocity / 127.0).roundToInt().coerceIn(1, 15)
        val steps = 8
        fun envStep(step: Int, baseVol: Int): Int {
            val frac = step.toDouble() / steps
            return ((1.0 - frac) * (1.0 - frac) * baseVol).roundToInt().coerceIn(0, 15)
        }
        return when (expansion) {
            NesExpansionProfile.VRC6 -> buildList {
                for (step in 0 until steps) {
                    val t = at(duration * step / steps)
                    add(NesRegisterWrite(t, 0x9000, 0x80 or envStep(step, volume)))
                    add(NesRegisterWrite(t, 0x9002, 0x70 or envStep(step, maxOf(1, volume * 2 / 3))))
                    add(NesRegisterWrite(t, 0xA000, 0x20 or envStep(step, maxOf(1, volume * 3 / 4))))
                }
                add(NesRegisterWrite(end, 0x9000, 0))
                add(NesRegisterWrite(end, 0x9002, 0))
                add(NesRegisterWrite(end, 0xA000, 0))
            }
            NesExpansionProfile.VRC7 -> buildList {
                add(NesRegisterWrite(0, 0x9010, 0x18))
                for (step in 0 until steps) {
                    val t = at(duration * step / steps)
                    add(NesRegisterWrite(t, 0x9011, 0x60 or envStep(step, volume)))
                }
                add(NesRegisterWrite(at(duration * 0.5), 0x9020, 0x28))
                add(NesRegisterWrite(end, 0x9010, 0))
                add(NesRegisterWrite(end, 0x9011, 0))
                add(NesRegisterWrite(end, 0x9020, 0))
            }
            NesExpansionProfile.MMC5 -> buildList {
                for (step in 0 until steps) {
                    val t = at(duration * step / steps)
                    val v = envStep(step, volume)
                    add(NesRegisterWrite(t, 0x5000, 0x40 or v))
                    add(NesRegisterWrite(t, 0x5004, 0x40 or v))
                }
                add(NesRegisterWrite(at(duration * 0.75), 0x5010, 0x40))
                add(NesRegisterWrite(end, 0x5000, 0))
                add(NesRegisterWrite(end, 0x5004, 0))
                if (programVersion >= MMC5_PCM_VERSION) {
                    val pcmDuration = minOf(40.0, duration * 0.28)
                    for (step in 0 until 25) {
                        val progress = step / 24.0
                        val envelope = (1.0 - progress) * (1.0 - progress)
                        val sample = 128 + (volume * 5 * envelope *
                            kotlin.math.sin(5.0 * kotlin.math.PI * progress)).roundToInt()
                        add(NesRegisterWrite(at(pcmDuration * progress), 0x5011, sample))
                    }
                }
            }
            NesExpansionProfile.NAMCO_163 -> buildList {
                val count = profileChannelCount(expansion)
                for (channel in 0 until count) {
                    val addr = 0x4800 + channel * 0x40
                    val startMs = if (channel == 0) 0.0 else duration * channel / 16.0
                    val baseVol = (volume - channel / 2).coerceIn(1, 15)
                    add(NesRegisterWrite(at(startMs), addr, 0x20 or baseVol))
                    add(NesRegisterWrite(at(startMs + (duration - startMs) * 0.55), addr, 0x20 or maxOf(1, baseVol / 2)))
                    add(NesRegisterWrite(end, addr, 0))
                }
            }
            NesExpansionProfile.SUNSOFT_5B -> buildList {
                add(NesRegisterWrite(0, 0xC000, 0x08))
                for (step in 0 until steps) {
                    val t = at(duration * step / steps)
                    add(NesRegisterWrite(t, 0xC001, envStep(step, volume)))
                    add(NesRegisterWrite(t, 0xC002, envStep(step, maxOf(1, volume / 2))))
                }
                add(NesRegisterWrite(at(duration * 0.5), 0xC003, 0x10 or maxOf(1, volume / 2)))
                add(NesRegisterWrite(end, 0xC000, 0))
                add(NesRegisterWrite(end, 0xC001, 0))
                add(NesRegisterWrite(end, 0xC002, 0))
                add(NesRegisterWrite(end, 0xC003, 0))
            }
            NesExpansionProfile.NONE -> emptyList()
        }
    }

    private fun profileChannelCount(expansion: NesExpansionProfile): Int =
        if (expansion == NesExpansionProfile.NAMCO_163) 8 else expansion.channelCount
}
