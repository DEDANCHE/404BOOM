package com.dedanche.sp404companion.core.audio

/**
 * NTSC 2A03 audio channels for isolated register programs. The DMC reads sample memory
 * directly, so CPU stalls, IRQs and bus arbitration are outside this renderer.
 */
internal class Nes2A03(private val sampleMemory: ByteArray = ByteArray(0)) {
    companion object {
        const val CLOCK_HZ = 1_789_773
        private val LENGTHS = intArrayOf(
            10, 254, 20, 2, 40, 4, 80, 6, 160, 8, 60, 10, 14, 12, 26, 14,
            12, 16, 24, 18, 48, 20, 96, 22, 192, 24, 72, 26, 16, 28, 32, 30
        )
        private val NOISE_PERIODS = intArrayOf(4, 8, 16, 32, 64, 96, 128, 160, 202, 254, 380, 508, 762, 1016, 2034, 4068)
        private val DMC_PERIODS = intArrayOf(428, 380, 340, 320, 286, 254, 226, 214, 190, 160, 142, 128, 106, 85, 72, 54)
        private val DUTIES = intArrayOf(0x02, 0x06, 0x1E, 0xF9)
        private val PULSE_MIX = DoubleArray(31) { if (it == 0) 0.0 else 95.88 / (8128.0 / it + 100.0) }
        private val TND_MIX = DoubleArray(16 * 16 * 128) { i ->
            val t = (i shr 11) / 8227.0
            val n = ((i shr 7) and 15) / 12241.0
            val d = (i and 127) / 22638.0
            val sum = t + n + d
            if (sum == 0.0) 0.0 else 159.79 / (1.0 / sum + 100.0)
        }

        internal fun shiftNoise(register: Int, short: Boolean): Int {
            val tap = if (short) 6 else 1
            return (register shr 1) or (((register xor (register shr tap)) and 1) shl 14)
        }

        internal fun stepDmc(level: Int, up: Boolean): Int = when {
            up && level <= 125 -> level + 2
            !up && level >= 2 -> level - 2
            else -> level
        }
    }

    private class Envelope {
        var control = 0
        var start = false
        private var divider = 0
        private var decay = 0
        val halt get() = control and 0x20 != 0
        val output get() = if (control and 0x10 != 0) control and 15 else decay

        fun clock() {
            if (start) {
                start = false
                decay = 15
                divider = control and 15
            } else if (divider == 0) {
                divider = control and 15
                if (decay > 0) decay-- else if (halt) decay = 15
            } else {
                divider--
            }
        }
    }

    private class Pulse(private val first: Boolean) {
        val envelope = Envelope()
        var enabled = false
        var length = 0
        private var period = 0
        private var timer = 0
        private var dutyStep = 0
        private var sweep = 0
        private var sweepReload = false
        private var sweepDivider = 0

        private val target: Int
            get() {
                val delta = period shr (sweep and 7)
                return if (sweep and 8 == 0) period + delta else period - delta - if (first) 1 else 0
            }
        private val muted get() = period < 8 || target > 0x7FF
        val output get() = if (length == 0 || muted || (DUTIES[envelope.control ushr 6] ushr dutyStep) and 1 == 0) 0
            else envelope.output

        fun write(register: Int, value: Int) {
            when (register) {
                0 -> envelope.control = value
                1 -> {
                    sweep = value
                    sweepReload = true
                }
                2 -> period = (period and 0x700) or value
                3 -> {
                    period = (period and 255) or ((value and 7) shl 8)
                    if (enabled) length = LENGTHS[value ushr 3]
                    dutyStep = 0
                    envelope.start = true
                }
            }
        }

        fun clockTimer() {
            if (timer == 0) {
                timer = period
                dutyStep = (dutyStep + 1) and 7
            } else timer--
        }

        fun halfFrame() {
            if (!envelope.halt && length > 0) length--
            if (sweepDivider == 0 && sweep and 0x80 != 0 && sweep and 7 != 0 && !muted) period = target
            if (sweepDivider == 0 || sweepReload) {
                sweepDivider = (sweep ushr 4) and 7
                sweepReload = false
            } else sweepDivider--
        }
    }

    private val pulse1 = Pulse(first = true)
    private val pulse2 = Pulse(first = false)
    private var cycle = 0
    private var frame = 0
    private var fiveSteps = false
    private var frameResetCycle = -1
    private var nextFiveSteps = false
    private var triangleControl = 0
    private var triangleEnabled = false
    private var triangleLength = 0
    private var triangleLinear = 0
    private var triangleReload = false
    private var trianglePeriod = 0
    private var triangleTimer = 0
    private var trianglePhase = 15
    private val noiseEnvelope = Envelope()
    private var noiseEnabled = false
    private var noiseLength = 0
    private var noiseControl = 0
    private var noiseTimer = 0
    private var noiseRegister = 1
    private var dmcControl = 0
    private var dmcAddress = 0xC000
    private var dmcLength = 1
    private var dmcReadAddress = 0
    private var dmcBytesLeft = 0
    private var dmcBuffer = -1
    private var dmcSilence = true
    private var dmcShift = 0
    private var dmcBitsLeft = 8
    private var dmcTimer = 0
    private var dmcLevel = 0

    internal data class Levels(val pulse1: Int, val pulse2: Int, val triangle: Int, val noise: Int, val dmc: Int)

    private val triangleOutput get() = if (trianglePhase < 16) 15 - trianglePhase else trianglePhase - 16
    private val noiseOutput get() = if (noiseLength != 0 && noiseRegister and 1 == 0) noiseEnvelope.output else 0
    internal fun levels() = Levels(pulse1.output, pulse2.output, triangleOutput, noiseOutput, dmcLevel)
    fun output(): Double =
        PULSE_MIX[pulse1.output + pulse2.output] + TND_MIX[(triangleOutput shl 11) or (noiseOutput shl 7) or dmcLevel]

    fun write(address: Int, value: Int) {
        require(value in 0..255)
        when (address) {
            in 0x4000..0x4003 -> pulse1.write(address and 3, value)
            in 0x4004..0x4007 -> pulse2.write(address and 3, value)
            0x4008 -> triangleControl = value
            0x400A -> trianglePeriod = (trianglePeriod and 0x700) or value
            0x400B -> {
                trianglePeriod = (trianglePeriod and 255) or ((value and 7) shl 8)
                if (triangleEnabled) triangleLength = LENGTHS[value ushr 3]
                triangleReload = true
            }
            0x400C -> noiseEnvelope.control = value
            0x400E -> noiseControl = value
            0x400F -> {
                if (noiseEnabled) noiseLength = LENGTHS[value ushr 3]
                noiseEnvelope.start = true
            }
            0x4010 -> dmcControl = value
            0x4011 -> dmcLevel = value and 127
            0x4012 -> dmcAddress = 0xC000 + value * 64
            0x4013 -> dmcLength = value * 16 + 1
            0x4015 -> {
                pulse1.enabled = value and 1 != 0
                pulse2.enabled = value and 2 != 0
                triangleEnabled = value and 4 != 0
                noiseEnabled = value and 8 != 0
                if (!pulse1.enabled) pulse1.length = 0
                if (!pulse2.enabled) pulse2.length = 0
                if (!triangleEnabled) triangleLength = 0
                if (!noiseEnabled) noiseLength = 0
                if (value and 16 == 0) dmcBytesLeft = 0 else if (dmcBytesLeft == 0) restartDmc()
            }
            0x4017 -> {
                nextFiveSteps = value and 0x80 != 0
                frameResetCycle = cycle + if (cycle and 1 == 0) 3 else 4
            }
        }
    }

    private fun restartDmc() {
        dmcReadAddress = dmcAddress
        dmcBytesLeft = dmcLength
    }

    private fun fillDmcBuffer() {
        if (dmcBuffer >= 0 || dmcBytesLeft == 0) return
        dmcBuffer = (sampleMemory.getOrNull(dmcReadAddress - 0xC000)?.toInt() ?: 0) and 255
        dmcReadAddress = if (dmcReadAddress == 0xFFFF) 0x8000 else dmcReadAddress + 1
        dmcBytesLeft--
        if (dmcBytesLeft == 0 && dmcControl and 0x40 != 0) restartDmc()
    }

    private fun quarterFrame() {
        pulse1.envelope.clock()
        pulse2.envelope.clock()
        noiseEnvelope.clock()
        if (triangleReload) triangleLinear = triangleControl and 127 else if (triangleLinear > 0) triangleLinear--
        if (triangleControl and 0x80 == 0) triangleReload = false
    }

    private fun halfFrame() {
        pulse1.halfFrame()
        pulse2.halfFrame()
        if (triangleControl and 0x80 == 0 && triangleLength > 0) triangleLength--
        if (!noiseEnvelope.halt && noiseLength > 0) noiseLength--
    }

    fun clock() {
        cycle++
        if (cycle == frameResetCycle) {
            frame = 0
            fiveSteps = nextFiveSteps
            if (fiveSteps) {
                quarterFrame()
                halfFrame()
            }
        } else {
            frame++
            when (frame) {
                7457, 22371 -> quarterFrame()
                14913 -> {
                    quarterFrame()
                    halfFrame()
                }
                29829, 37281 -> if (fiveSteps == (frame == 37281)) {
                    quarterFrame()
                    halfFrame()
                }
            }
            if (frame == if (fiveSteps) 37282 else 29830) frame = 0
        }

        if (cycle and 1 == 0) {
            pulse1.clockTimer()
            pulse2.clockTimer()
        }
        if (triangleTimer == 0) {
            triangleTimer = trianglePeriod
            if (triangleLength > 0 && triangleLinear > 0) trianglePhase = (trianglePhase + 1) and 31
        } else triangleTimer--

        if (noiseTimer == 0) {
            noiseTimer = NOISE_PERIODS[noiseControl and 15] - 1
            noiseRegister = shiftNoise(noiseRegister, short = noiseControl and 0x80 != 0)
        } else noiseTimer--

        fillDmcBuffer()
        if (dmcTimer == 0) {
            dmcTimer = DMC_PERIODS[dmcControl and 15] - 1
            if (!dmcSilence) dmcLevel = stepDmc(dmcLevel, up = dmcShift and 1 != 0)
            dmcShift = dmcShift shr 1
            dmcBitsLeft--
            if (dmcBitsLeft == 0) {
                dmcBitsLeft = 8
                dmcSilence = dmcBuffer < 0
                if (!dmcSilence) {
                    dmcShift = dmcBuffer
                    dmcBuffer = -1
                }
            }
        } else dmcTimer--
    }
}
