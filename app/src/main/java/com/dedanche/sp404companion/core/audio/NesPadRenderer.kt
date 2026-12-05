package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.roundToInt

/** Timestamped writes for the NTSC 2A03 one-shot renderer. Cycle zero precedes the first clock. */
internal data class NesRegisterWrite(val cycle: Int, val address: Int, val value: Int)

internal class NesPadProgram(
    val lengthCycles: Int,
    val writes: List<NesRegisterWrite>,
    val dmcMemory: ByteArray = ByteArray(0),
    val expansionProfile: NesExpansionProfile = NesExpansionProfile.NONE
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

internal object NesPadRenderer {
    const val MASTER_RATE = 96_000
    private const val INTERNAL_RATE = MASTER_RATE * 2

    internal fun renderRaw(program: NesPadProgram, checkCancelled: () -> Unit = {}): FloatArray =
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
        val expansion = ExpansionMixer(program.expansionProfile)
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
                    val chipOutput = chip.output()
                    level = (outputCircuit?.process(chipOutput) ?: chipOutput) + expansion.output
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

    private class ExpansionMixer(private val profile: NesExpansionProfile) {
        private var pulsePhase = 0.0
        private var sawPhase = 0.0
        private var fmPhase = 0.0
        private var namcoPhase = 0.0
        private var sunsoftNoise = 1
        private var pulseVolume = 0.0
        private var sawVolume = 0.0
        private var fmVolume = 0.0
        private var mmcVolume = 0.0
        private val namcoVolumes = DoubleArray(8)
        private var sunsoftVolume = 0.0

        fun write(address: Int, value: Int) {
            val volume = (value and 15) / 15.0
            when (profile) {
                NesExpansionProfile.VRC6 -> when (address) {
                    0x9000 -> pulseVolume = volume
                    0x9002 -> sawVolume = (value and 15) / 15.0
                    0xA000 -> pulseVolume = maxOf(pulseVolume, volume)
                }
                NesExpansionProfile.VRC7 -> if (address == 0x9011) fmVolume = volume
                NesExpansionProfile.MMC5 -> if (address == 0x5000 || address == 0x5004) {
                    mmcVolume = maxOf(mmcVolume, volume)
                }
                NesExpansionProfile.NAMCO_163 -> if (address in 0x4800..0x49FF) {
                    val channel = ((address - 0x4800) / 0x40).coerceIn(0, 7)
                    namcoVolumes[channel] = ((value and 15) / 15.0)
                }
                NesExpansionProfile.SUNSOFT_5B -> when (address) {
                    0xC001 -> sunsoftVolume = volume
                    0xC002 -> sunsoftVolume = maxOf(sunsoftVolume, volume)
                }
                NesExpansionProfile.NONE -> Unit
            }
        }

        fun clock() {
            pulsePhase = (pulsePhase + 220.0 / Nes2A03.CLOCK_HZ) % 1.0
            sawPhase = (sawPhase + 196.0 / Nes2A03.CLOCK_HZ) % 1.0
            fmPhase = (fmPhase + 330.0 / Nes2A03.CLOCK_HZ) % 1.0
            namcoPhase = (namcoPhase + 262.0 / Nes2A03.CLOCK_HZ) % 1.0
            if ((pulsePhase * 16.0).toInt() == 0) sunsoftNoise = sunsoftNoise xor 1
        }

        val output: Double
            get() = when (profile) {
                NesExpansionProfile.VRC6 -> {
                    val pulse = if (pulsePhase < 0.5) pulseVolume else -pulseVolume
                    val saw = sawVolume * (1.0 - 2.0 * sawPhase)
                    (pulse * 0.12 + saw * 0.10)
                }
                NesExpansionProfile.VRC7 -> {
                    val carrier = kotlin.math.sin(2.0 * PI * fmPhase)
                    val modulator = kotlin.math.sin(2.0 * PI * fmPhase * 2.0)
                    (carrier + 0.35 * modulator) * fmVolume * 0.10
                }
                NesExpansionProfile.MMC5 -> {
                    val pulse = if (pulsePhase < 0.25) mmcVolume else -mmcVolume
                    pulse * 0.12
                }
                NesExpansionProfile.NAMCO_163 -> {
                    var sum = 0.0
                    for (channel in namcoVolumes.indices) {
                        val step = ((namcoPhase * 8.0).toInt() + channel * 3) and 7
                        val table = doubleArrayOf(-0.7, -0.55, -0.25, 0.15, 0.65, 0.25, -0.15, -0.55)
                        sum += table[step] * namcoVolumes[channel]
                    }
                    sum * 0.022
                }
                NesExpansionProfile.SUNSOFT_5B -> {
                    val tone = if (pulsePhase < 0.5) sunsoftVolume else -sunsoftVolume
                    val noise = if (sunsoftNoise == 0) 0.55 else -0.55
                    (tone * 0.10 + noise * sunsoftVolume * 0.06)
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

internal enum class NesReferencePad {
    TRIANGLE_KICK, NOISE_SNARE, DMC_HIT;

    fun program(): NesPadProgram {
        val clock = Nes2A03.CLOCK_HZ
        fun atMs(ms: Int) = (ms.toLong() * clock / 1_000).toInt()
        return when (this) {
            TRIANGLE_KICK -> {
                val writes = mutableListOf(
                    NesRegisterWrite(0, 0x4015, 4),
                    NesRegisterWrite(0, 0x4008, 0x80 or 16)
                )
                // Tracker writes retune the triangle. The period timer and phase continue running.
                val pitches = listOf(220.0, 135.0, 90.0, 67.0, 59.0, 55.0)
                for ((i, hz) in pitches.withIndex()) {
                    val period = (clock / (32.0 * hz)).roundToInt() - 1
                    val cycle = if (i == 0) 0 else atMs(5 + i * 4)
                    writes += NesRegisterWrite(cycle, 0x400A, period and 255)
                    writes += NesRegisterWrite(cycle, 0x400B, 0x08 or (period shr 8))
                }
                writes += NesRegisterWrite(atMs(125), 0x4015, 0)
                NesPadProgram(atMs(180), writes)
            }
            NOISE_SNARE -> NesPadProgram(atMs(190), listOf(
                NesRegisterWrite(0, 0x4015, 8),
                NesRegisterWrite(0, 0x400C, 1),
                NesRegisterWrite(0, 0x400E, 4),
                NesRegisterWrite(0, 0x400F, 0x28),
                NesRegisterWrite(atMs(14), 0x400E, 6),
                NesRegisterWrite(atMs(36), 0x400E, 8)
            ))
            DMC_HIT -> NesPadProgram(atMs(125), listOf(
                NesRegisterWrite(0, 0x4010, 15),
                NesRegisterWrite(0, 0x4011, 64),
                NesRegisterWrite(0, 0x4012, 0),
                NesRegisterWrite(0, 0x4013, 16),
                NesRegisterWrite(0, 0x4015, 16)
            ), encodeDmcTransient())
        }
    }

    private fun encodeDmcTransient(): ByteArray {
        val bytes = ByteArray(257) // 16 * length register + 1
        val bitRate = Nes2A03.CLOCK_HZ / 54.0
        var dac = 64
        for (i in 0 until bytes.size * 8) {
            val t = i / bitRate
            val phase = 2.0 * PI * (145.0 * t + 0.85 * (1.0 - StrictMath.exp(-t * 145.0)))
            val body = 30.0 * StrictMath.sin(phase) * StrictMath.exp(-t * 68.0)
            val strike = 10.0 * StrictMath.sin(2.0 * PI * 620.0 * t) * StrictMath.exp(-t * 270.0)
            val rising = 64.0 + body + strike > dac
            if (rising) bytes[i / 8] = (bytes[i / 8].toInt() or (1 shl (i and 7))).toByte()
            dac = Nes2A03.stepDmc(dac, rising)
        }
        return bytes
    }
}
