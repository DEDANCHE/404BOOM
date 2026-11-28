package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.roundToInt

/** Timestamped writes for the NTSC 2A03 one-shot renderer. Cycle zero precedes the first clock. */
internal data class NesRegisterWrite(val cycle: Int, val address: Int, val value: Int)

internal class NesPadProgram(
    val lengthCycles: Int,
    val writes: List<NesRegisterWrite>,
    val dmcMemory: ByteArray = ByteArray(0)
) {
    init {
        require(lengthCycles in 1..(Nes2A03.CLOCK_HZ * 4))
        require(writes.all { it.cycle in 0 until lengthCycles && it.address in 0x4000..0x4017 && it.value in 0..255 })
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
        for (frame in pcm.indices) {
            if ((frame and 1023) == 0) checked()
            var aperture = Nes2A03.CLOCK_HZ
            var sum = 0.0
            while (aperture > 0 && cycle < program.lengthCycles) {
                if (remaining == 0) {
                    while (cursor < program.writes.size && program.writes[cursor].cycle == cycle) {
                        val write = program.writes[cursor++]
                        chip.write(write.address, write.value)
                    }
                    val chipOutput = chip.output()
                    level = outputCircuit?.process(chipOutput) ?: chipOutput
                    remaining = INTERNAL_RATE
                }
                val span = minOf(remaining, aperture)
                sum += level * span
                remaining -= span
                aperture -= span
                if (remaining == 0) {
                    chip.clock()
                    cycle++
                }
            }
            pcm[frame] = (sum / Nes2A03.CLOCK_HZ).toFloat()
        }
        checked()
        return pcm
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
