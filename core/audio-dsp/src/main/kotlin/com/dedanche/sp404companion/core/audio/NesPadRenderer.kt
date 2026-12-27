package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.roundToInt

/** Timestamped writes for the NTSC 2A03 one-shot renderer. Cycle zero precedes the first clock. */
data class NesRegisterWrite(val cycle: Int, val address: Int, val value: Int)

class NesPadProgram(
    val lengthCycles: Int,
    val writes: List<NesRegisterWrite>,
    val dmcMemory: ByteArray = ByteArray(0),
    val expansionProfile: NesExpansionProfile = NesExpansionProfile.NONE,
    val expansionBaseHz: Double = 220.0,
    val expansionIsNoiseOnly: Boolean = false,
    val expansionPitchSweepSemi: Double = 0.0,
    val expansionPitchDecayMs: Double = 24.0,
    val expansionVoice: DrumVoice = DrumVoice.KICK,
    val arpSemitones: IntArray = intArrayOf(0),
    val tickRateHz: Float = 60f,
    val arpTickDiv: Int = 1,
    val arpMode: Int = 0,
    val arpSeed: Int = 0
) {
    init {
        require(lengthCycles in 1..(Nes2A03.CLOCK_HZ * 4))
        require(writes.all { it.cycle in 0 until lengthCycles &&
            ((it.address in 0x4000..0x4017) ||
                (it.address in 0x4800..0x5000) ||
                (it.address in 0x5000..0x5017) ||
                (it.address in 0x9000..0x9020) ||
                (it.address in 0xA000..0xA020) ||
                (it.address in 0xC000..0xC003)) && it.value in 0..255 })
        require(writes.zipWithNext().all { (a, b) -> a.cycle <= b.cycle })
        require(dmcMemory.size <= 0x4000)
    }
}

object NesPadRenderer {
    const val MASTER_RATE = 96_000
    private const val INTERNAL_RATE = MASTER_RATE * 2

    fun renderRaw(program: NesPadProgram, checkCancelled: () -> Unit = {}): FloatArray =
        OfflineFloatAdmission.run { sample(program, null, checkCancelled) }

    /** Approximate NES line-out. Older kit patches retain their additional 440 Hz high-pass stage. */
    fun renderMaster(
        program: NesPadProgram,
        includeLegacy440HzHighPass: Boolean = true,
        checkCancelled: () -> Unit = {}
    ): FloatArray = OfflineFloatAdmission.run {
        val checked = chipCancellation(checkCancelled)
        val oversampled = sample(program, OutputCircuit(includeLegacy440HzHighPass), checked)
        ExportRateConverter.halfRate(oversampled, 1).also { checked() }
    }

    /** Duration-weighted sample aperture, integrated on an integer grid shared with the CPU clock. */
    private fun sample(
        program: NesPadProgram,
        outputCircuit: OutputCircuit?,
        checkCancelled: () -> Unit
    ): FloatArray {
        val checked = chipCancellation(checkCancelled)
        checked()
        val chip = Nes2A03(program.dmcMemory)
        val frameCount = ((program.lengthCycles.toLong() * INTERNAL_RATE + Nes2A03.CLOCK_HZ - 1) /
            Nes2A03.CLOCK_HZ).toInt()
        val pcm = OfflineFloatAdmission.floats(frameCount)
        var cycle = 0
        var cursor = 0
        var remaining = 0
        var level = 0.0
        val expansion = ExpansionMixer(
            profile = program.expansionProfile,
            baseHz = program.expansionBaseHz.coerceIn(28.0, 12000.0),
            isNoiseOnly = program.expansionIsNoiseOnly,
            pitchSweepSemi = program.expansionPitchSweepSemi,
            pitchDecayMs = program.expansionPitchDecayMs,
            voice = program.expansionVoice,
            arpSemitones = program.arpSemitones,
            tickRateHz = program.tickRateHz,
            arpTickDiv = program.arpTickDiv,
            arpMode = program.arpMode,
            arpSeed = program.arpSeed
        )
        for (frame in pcm.indices) {
            if ((frame and 1023) == 0) checked()
            var aperture = Nes2A03.CLOCK_HZ
            var sum = 0.0
            while (aperture > 0 && cycle < program.lengthCycles) {
                if (remaining == 0) {
                    while (cursor < program.writes.size && program.writes[cursor].cycle == cycle) {
                        val write = program.writes[cursor++]
                        expansion.write(write.address, write.value)
                        chip.write(write.address, write.value)
                    }
                    val combined = chip.output() + expansion.output
                    level = outputCircuit?.process(combined) ?: combined
                    remaining = INTERNAL_RATE
                }
                val span = minOf(remaining, aperture)
                sum += level * span
                remaining -= span
                aperture -= span
                if (remaining == 0) {
                    chip.clock()
                    expansion.clock()
                    cycle++
                }
            }
            pcm[frame] = (sum / Nes2A03.CLOCK_HZ).toFloat()
        }
        checked()
        return pcm
    }

    private val NAMCO_TABLE = doubleArrayOf(-0.55625, -0.40625, -0.10625, 0.29375, 0.79375, 0.39375, -0.00625, -0.40625)
    private val YM_LOG_DAC = DoubleArray(16) { step ->
        if (step == 0) 0.0 else StrictMath.pow(10.0, (-3.0 * (15 - step)) / 20.0)
    }

    private class ExpansionMixer(
        private val profile: NesExpansionProfile,
        private val baseHz: Double,
        private val isNoiseOnly: Boolean,
        private val pitchSweepSemi: Double = 0.0,
        private val pitchDecayMs: Double = 24.0,
        private val voice: DrumVoice = DrumVoice.KICK,
        private val arpSemitones: IntArray = intArrayOf(0),
        private val tickRateHz: Float = 60f,
        private val arpTickDiv: Int = 1,
        private val arpMode: Int = 0,
        private val arpSeed: Int = 0
    ) {
        private var pulsePhase = 0.0
        private var pulse2Phase = 0.0
        private var sawPhase = 0.0
        private var fmPhase = 0.0
        private var fmModPhase = 0.0
        private val namcoPhases = DoubleArray(8)
        private var cycleCount = 0L
        private val pitchDecayCycles = (pitchDecayMs.coerceAtLeast(2.0) * Nes2A03.CLOCK_HZ / 1000.0)
        private val isBellLike = voice == DrumVoice.COWBELL || voice == DrumVoice.RIMSHOT
        private var sunsoftLfsr = 0x15A3B
        private var sunsoftNoiseDiv = 0
        private var pulseVolume = 0.0
        private var pulse2Volume = 0.0
        private var sawVolume = 0.0
        private var fmVolume = 0.0
        private var mmcPulse1Vol = 0.0
        private var mmcPulse2Vol = 0.0
        private var mmcPcmReadMode = false
        private var mmcPcmOutput = 0.0
        private val namcoVolumes = DoubleArray(8)
        private var sunsoftToneVol = 0.0
        private var sunsoftNoiseVol = 0.0

        fun write(address: Int, value: Int) {
            val step = value and 15
            val volume = step / 15.0
            when (profile) {
                NesExpansionProfile.VRC6 -> when (address) {
                    0x9000 -> pulseVolume = volume
                    0x9002 -> sawVolume = volume
                    0xA000 -> pulse2Volume = volume
                }
                NesExpansionProfile.VRC7 -> if (address == 0x9011) fmVolume = volume
                NesExpansionProfile.MMC5 -> when (address) {
                    0x5000 -> mmcPulse1Vol = volume
                    0x5004 -> mmcPulse2Vol = volume
                    0x5010 -> mmcPcmReadMode = value and 1 != 0
                    // Direct DAC writes hold their last nonzero value.
                    0x5011 -> if (!mmcPcmReadMode && value != 0) mmcPcmOutput = (value - 128) / 128.0
                }
                NesExpansionProfile.NAMCO_163 -> if (address in 0x4800..0x49FF) {
                    val channel = ((address - 0x4800) / 0x40).coerceIn(0, 7)
                    namcoVolumes[channel] = volume
                }
                NesExpansionProfile.SUNSOFT_5B -> when (address) {
                    0xC001 -> sunsoftToneVol = YM_LOG_DAC[step]
                    0xC002, 0xC003 -> sunsoftNoiseVol = YM_LOG_DAC[step]
                }
                NesExpansionProfile.NONE -> Unit
            }
        }

        private var lastSweptHz = baseHz
        private val invClock = 1.0 / Nes2A03.CLOCK_HZ
        private val ratio2 = if (isBellLike) 1.48 else 1.005
        private val fmModRatio = if (isBellLike) 3.14 else 2.0
        private val namcoDetunes = DoubleArray(8) { 1.0 + (it - 3.5) * 0.0045 }
        private var vrc7ModIndex = 3.2
        private val vrc7DecayStep = kotlin.math.exp(-1.0 / (Nes2A03.CLOCK_HZ * 0.032))
        private var vrc7Sample = 0.0

        private val hasArp = arpSemitones.size > 1
        private val arpStepHz = (if (tickRateHz > 0f) tickRateHz.coerceIn(15f, 240f).toDouble() else 60.0) / arpTickDiv.coerceIn(1, 4)

        private fun arpOffsetSemis(timeSec: Double): Double {
            if (!hasArp) return 0.0
            val rawIdx = (timeSec * arpStepHz + 1e-9).toInt()
            val idx = when (arpMode) {
                1 -> (arpSemitones.size - 1) - (rawIdx % arpSemitones.size)
                2 -> Math.floorMod(arpSeed xor (rawIdx * 0x45D9F3B), arpSemitones.size)
                else -> rawIdx % arpSemitones.size
            }
            return arpSemitones[idx].coerceIn(-24, 36).toDouble()
        }

        fun clock() {
            if (profile == NesExpansionProfile.NONE) return
            if ((pitchSweepSemi != 0.0 && cycleCount < pitchDecayCycles) || hasArp) {
                if ((cycleCount and 31L) == 0L) {
                    val sweepSemi = if (pitchSweepSemi != 0.0 && cycleCount < pitchDecayCycles) {
                        val rem = (1.0 - cycleCount / pitchDecayCycles).coerceAtLeast(0.0)
                        pitchSweepSemi * rem * rem
                    } else 0.0
                    val arpSemi = if (hasArp) arpOffsetSemis(cycleCount * invClock) else 0.0
                    lastSweptHz = (baseHz * StrictMath.pow(2.0, (sweepSemi + arpSemi) / 12.0)).coerceIn(24.0, 14000.0)
                }
            } else if (lastSweptHz != baseHz) {
                lastSweptHz = baseHz
            }
            val f1 = lastSweptHz * invClock
            cycleCount++
            when (profile) {
                NesExpansionProfile.VRC6 -> if (!isNoiseOnly) {
                    pulsePhase += f1; if (pulsePhase >= 1.0) pulsePhase -= 1.0
                    pulse2Phase += f1 * ratio2; if (pulse2Phase >= 1.0) pulse2Phase -= 1.0
                    sawPhase += f1; if (sawPhase >= 1.0) sawPhase -= 1.0
                }
                NesExpansionProfile.VRC7 -> if (!isNoiseOnly) {
                    fmPhase += f1; if (fmPhase >= 1.0) fmPhase -= 1.0
                    fmModPhase += f1 * fmModRatio; if (fmModPhase >= 1.0) fmModPhase -= 1.0
                    vrc7ModIndex *= vrc7DecayStep
                    if ((cycleCount % 36L) == 0L) {
                        val mod = maxOf(0.0, SynthAudioCommon.fastSinRad(2.0 * PI * fmModPhase))
                        vrc7Sample = SynthAudioCommon.fastSinRad(2.0 * PI * fmPhase + vrc7ModIndex * mod) * fmVolume * 0.24
                    }
                }
                NesExpansionProfile.MMC5 -> if (!isNoiseOnly) {
                    pulsePhase += f1; if (pulsePhase >= 1.0) pulsePhase -= 1.0
                    pulse2Phase += f1 * ratio2; if (pulse2Phase >= 1.0) pulse2Phase -= 1.0
                }
                NesExpansionProfile.NAMCO_163 -> if (!isNoiseOnly) {
                    for (ch in namcoPhases.indices) {
                        var p = namcoPhases[ch] + f1 * namcoDetunes[ch]
                        if (p >= 1.0) p -= 1.0
                        namcoPhases[ch] = p
                    }
                }
                NesExpansionProfile.SUNSOFT_5B -> {
                    if (!isNoiseOnly) {
                        pulsePhase += f1; if (pulsePhase >= 1.0) pulsePhase -= 1.0
                        if (isBellLike) {
                            pulse2Phase += f1 * ratio2; if (pulse2Phase >= 1.0) pulse2Phase -= 1.0
                        }
                    }
                    if (++sunsoftNoiseDiv >= 64) {
                        sunsoftNoiseDiv = 0
                        val bit = (sunsoftLfsr xor (sunsoftLfsr shr 3)) and 1
                        sunsoftLfsr = (sunsoftLfsr ushr 1) or (bit shl 16)
                        if (sunsoftLfsr == 0) sunsoftLfsr = 0x1A555
                    }
                }
                NesExpansionProfile.NONE -> Unit
            }
        }

        val output: Double
            get() = when (profile) {
                NesExpansionProfile.VRC6 -> {
                    if (isNoiseOnly) 0.0 else {
                        val p1 = if (pulsePhase < 0.5) pulseVolume else -pulseVolume
                        val p2 = if (pulse2Phase < 0.125) pulse2Volume else -pulse2Volume
                        // Authentic 14-step quantized VRC6 accumulator sawtooth
                        val saw = sawVolume * (kotlin.math.floor(sawPhase * 14.0) / 7.0 - 1.0)
                        p1 * 0.10 + p2 * 0.08 + saw * 0.12
                    }
                }
                NesExpansionProfile.VRC7 -> if (isNoiseOnly) 0.0 else vrc7Sample
                NesExpansionProfile.MMC5 -> {
                    val pulses = if (isNoiseOnly) 0.0 else {
                        val p1 = if (pulsePhase < 0.5) mmcPulse1Vol else -mmcPulse1Vol
                        val p2 = if (pulse2Phase < 0.25) mmcPulse2Vol else -mmcPulse2Vol
                        (p1 + p2) * 0.09
                    }
                    pulses + mmcPcmOutput * 0.24
                }
                NesExpansionProfile.NAMCO_163 -> {
                    if (isNoiseOnly) 0.0 else {
                        var sum = 0.0
                        for (channel in namcoVolumes.indices) {
                            val step = ((namcoPhases[channel] * 8.0).toInt() + channel * 3) and 7
                            sum += NAMCO_TABLE[step] * namcoVolumes[channel]
                        }
                        sum * 0.055
                    }
                }
                NesExpansionProfile.SUNSOFT_5B -> {
                    val tone = if (isNoiseOnly) 0.0 else {
                        val t1 = if (pulsePhase < 0.5) sunsoftToneVol else -sunsoftToneVol
                        if (isBellLike) {
                            val t2 = if (pulse2Phase < 0.5) sunsoftToneVol else -sunsoftToneVol
                            t1 * 0.62 + t2 * 0.38
                        } else t1
                    }
                    val noise = if ((sunsoftLfsr and 1) == 0) 0.55 else -0.55
                    tone * 0.18 + noise * sunsoftNoiseVol * 0.14
                }
                NesExpansionProfile.NONE -> 0.0
            }
    }

    // Filter on the chip clock before sampling, so high-rate noise does not fold into the audio band.
    private class OutputCircuit(private val includeLegacy440HzHighPass: Boolean) {
        private val hpf90 = OnePole(90.0)
        private val hpf440 = if (includeLegacy440HzHighPass) OnePole(440.0) else null
        private val lpf14k = OnePole(14_000.0)
        private var initialized = false

        fun process(input: Double): Double {
            if (!initialized) {
                initialized = true
                if (!includeLegacy440HzHighPass) hpf90.prime(input)
            }
            val first = input - hpf90.lowPass(input)
            val second = hpf440?.let { first - it.lowPass(first) } ?: first
            return lpf14k.lowPass(second)
        }
    }

    private class OnePole(frequency: Double) {
        private val step = 1.0 - StrictMath.exp(-2.0 * PI * frequency / Nes2A03.CLOCK_HZ)
        private var state = 0.0

        fun prime(input: Double) {
            state = input
        }

        fun lowPass(input: Double): Double {
            state += (input - state) * step
            return state
        }
    }
}
