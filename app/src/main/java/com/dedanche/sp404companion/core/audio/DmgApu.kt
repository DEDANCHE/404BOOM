package com.dedanche.sp404companion.core.audio

/** Monochrome Game Boy audio registers and timers used by offline one-shot programs. */
internal class DmgApu {
    companion object {
        const val CLOCK_HZ = 4_194_304
        private val DUTIES = intArrayOf(0x80, 0x81, 0xE1, 0x7E)

        private fun noiseDividerPeriod(register: Int): Int {
            val divider = register and 7
            return if (divider == 0) 4 else divider shl 3
        }

        internal fun noisePeriod(register: Int): Int =
            noiseDividerPeriod(register) shl ((register ushr 4) + 1)
    }

    private abstract class Channel(private val maximumLength: Int, initialLength: Int = 0) {
        var active = false
        var dacEnabled = false
            set(value) {
                field = value
                if (!value) active = false
            }
        var length = initialLength
            private set
        private var lengthEnabled = false

        fun writeLength(value: Int) {
            length = maximumLength - (value and (maximumLength - 1))
        }

        fun clockLength() {
            if (lengthEnabled) decrementLength()
        }

        private fun decrementLength() {
            if (length > 0 && --length == 0) active = false
        }

        fun writeControl(value: Int, clocksLengthNext: Boolean, clocksEnvelopeNext: Boolean) {
            val enabled = value and 0x40 != 0
            if (enabled && !lengthEnabled && !clocksLengthNext) decrementLength()
            lengthEnabled = enabled
            if (value and 0x80 != 0) {
                if (length == 0) length = maximumLength - (if (enabled && !clocksLengthNext) 1 else 0)
                active = dacEnabled
                trigger(clocksEnvelopeNext)
            }
        }

        protected fun powerOffControl() {
            dacEnabled = false
            lengthEnabled = false
        }

        protected abstract fun trigger(clocksEnvelopeNext: Boolean)
        protected abstract fun digitalOutput(): Int

        fun output(): Double = if (dacEnabled) 1.0 - (if (active) digitalOutput() else 0) * (2.0 / 15.0) else 0.0
    }

    private class Envelope {
        var setting = 0
        var volume = 0
            private set
        private var countdown = 0

        fun trigger(clocksEnvelopeNext: Boolean) {
            volume = setting ushr 4
            val pace = setting and 7
            countdown = (if (pace == 0) 8 else pace) + (if (clocksEnvelopeNext) 1 else 0)
        }

        fun clock() {
            val pace = setting and 7
            if (pace == 0) return
            if (--countdown <= 0) {
                countdown = pace
                val change = if (setting and 8 == 0) -1 else 1
                volume = (volume + change).coerceIn(0, 15)
            }
        }
    }

    private class Pulse(length: Int = 0) : Channel(64, length) {
        var period = 0
        var duty = 0
        val envelope = Envelope()
        private var timer = 0
        private var phase = 0
        private var hasOutput = false
        private var sweep = 0
        private var sweepShadow = 0
        private var sweepTimer = 0
        private var sweepEnabled = false
        private var sweepNegated = false

        fun writeSweep(value: Int) {
            if (sweepNegated && sweep and 8 != 0 && value and 8 == 0) active = false
            sweep = value
        }

        override fun trigger(clocksEnvelopeNext: Boolean) {
            timer = ((2048 - period) shl 2) or (timer and 3)
            envelope.trigger(clocksEnvelopeNext)
            sweepShadow = period
            sweepTimer = sweepPace()
            sweepEnabled = sweep and 0x77 != 0
            sweepNegated = false
            if (sweep and 7 != 0) sweepTarget()
        }

        private fun sweepPace(): Int = (sweep ushr 4 and 7).takeIf { it != 0 } ?: 8

        private fun sweepTarget(): Int {
            val delta = sweepShadow ushr (sweep and 7)
            val subtract = sweep and 8 != 0
            if (subtract) sweepNegated = true
            val target = if (subtract) sweepShadow - delta else sweepShadow + delta
            if (target > 2047) active = false
            return target
        }

        fun clockSweep() {
            if (!sweepEnabled || --sweepTimer > 0) return
            sweepTimer = sweepPace()
            if (sweep and 0x70 == 0 || sweep and 7 == 0) return
            val target = sweepTarget()
            if (target <= 2047) {
                period = target
                sweepShadow = target
                sweepTarget()
            }
        }

        fun clock() {
            if (timer > 0 && --timer == 0) {
                timer = (2048 - period) shl 2
                phase = (phase + 1) and 7
                hasOutput = true
            }
        }

        override fun digitalOutput(): Int =
            if (hasOutput && (DUTIES[duty] ushr phase) and 1 != 0) envelope.volume else 0
    }

    private class Wave : Channel(256) {
        val ram = ByteArray(16)
        var level = 0
        var period = 0
        private var timer = 0
        private var position = 0
        private var sampleByte = 0

        private fun nibble(byte: Int, index: Int): Int =
            if (index and 1 == 0) (byte ushr 4) and 15 else byte and 15

        override fun trigger(clocksEnvelopeNext: Boolean) {
            // CH3's first wave RAM fetch is delayed by three additional wave timer ticks.
            timer = ((2048 - period) shl 1) + 6
            position = 0
        }

        fun clock() {
            if (timer > 0 && --timer == 0) {
                timer = (2048 - period) shl 1
                position = (position + 1) and 31
                sampleByte = ram[position ushr 1].toInt() and 255
            }
        }

        fun cyclesToQuietestSample(maxDelay: Int): Int {
            if (!active || timer == 0) return 0
            var quietest = nibble(sampleByte, position)
            var bestDelay = 0
            val periodCycles = (2048 - period) shl 1
            var nextSample = timer
            for (offset in 1..32) {
                if (nextSample > maxDelay || quietest == 0) break
                val index = (position + offset) and 31
                val sample = nibble(ram[index ushr 1].toInt(), index)
                if (sample < quietest) {
                    quietest = sample
                    // Separate the level change from the wave RAM fetch when the deadline allows it.
                    bestDelay = nextSample + minOf(periodCycles / 2, maxDelay - nextSample)
                }
                nextSample += periodCycles
            }
            return bestDelay
        }

        fun powerOff() {
            powerOffControl()
            timer = 0
            position = 0
            sampleByte = 0
            period = 0
            level = 0
        }

        override fun digitalOutput(): Int {
            if (level == 0) return 0
            return nibble(sampleByte, position) ushr (level - 1)
        }
    }

    private class Noise(length: Int = 0) : Channel(64, length) {
        val envelope = Envelope()
        var polynomial = 0
        private var timer = 0
        private var counter = 0
        private var register = 0
        private var feedback = 0

        fun isPulseHigh(): Boolean = active && register and 1 != 0

        override fun trigger(clocksEnvelopeNext: Boolean) {
            register = 0
            feedback = 0
            if (timer == 0) timer = noiseDividerPeriod(polynomial)
            envelope.trigger(clocksEnvelopeNext)
        }

        fun clock() {
            if (timer == 0 || --timer != 0) return
            timer = noiseDividerPeriod(polynomial)
            val tap = 1 shl (polynomial ushr 4)
            val oldBit = counter and tap
            counter = (counter + 1) and 0x3FFF
            val newBit = counter and tap
            if (!active || oldBit == newBit) return
            // The DMG latches feedback on the falling edge and shifts on the rising edge.
            if (newBit == 0) {
                feedback = 1 xor ((register xor (register ushr 1)) and 1)
            } else {
                register = (register ushr 1) or (feedback shl 14)
                if (polynomial and 8 != 0) register = (register and 0x7FBF) or (feedback shl 6)
            }
        }

        override fun digitalOutput(): Int = if (register and 1 != 0) envelope.volume else 0
    }

    private var pulse1 = Pulse()
    private var pulse2 = Pulse()
    private val wave = Wave()
    private var noise = Noise()
    private var routing = 0
    private var leftGain = 1.0 / 64
    private var rightGain = 1.0 / 64
    private var powered = false
    private var divider = 0
    private var frameStep = 0

    fun cyclesToQuietestWaveSample(maxDelay: Int): Int = wave.cyclesToQuietestSample(maxDelay)
    fun isNoisePulseHigh(): Boolean = noise.isPulseHigh()

    fun write(address: Int, value: Int) {
        if (address in 0xFF30..0xFF3F) {
            // One-shot programs load wave RAM before enabling CH3.
            if (!wave.active) wave.ram[address - 0xFF30] = value.toByte()
            return
        }
        if (address == 0xFF26) {
            val on = value and 0x80 != 0
            if (on && !powered) frameStep = 0
            if (!on && powered) {
                pulse1 = Pulse(pulse1.length)
                pulse2 = Pulse(pulse2.length)
                wave.powerOff()
                noise = Noise(noise.length)
                setVolume(0)
                routing = 0
            }
            powered = on
            return
        }
        if (!powered) {
            when (address) {
                0xFF11 -> pulse1.writeLength(value)
                0xFF16 -> pulse2.writeLength(value)
                0xFF1B -> wave.writeLength(value)
                0xFF20 -> noise.writeLength(value)
            }
            return
        }
        val clocksLengthNext = frameStep and 1 == 0
        val clocksEnvelopeNext = frameStep == 7
        when (address) {
            0xFF10 -> pulse1.writeSweep(value)
            in 0xFF11..0xFF14 -> writePulse(pulse1, address - 0xFF11, value)
            in 0xFF16..0xFF19 -> writePulse(pulse2, address - 0xFF16, value)
            0xFF1A -> wave.dacEnabled = value and 0x80 != 0
            0xFF1B -> wave.writeLength(value)
            0xFF1C -> wave.level = value ushr 5 and 3
            0xFF1D -> wave.period = (wave.period and 0x700) or value
            0xFF1E -> {
                wave.period = (wave.period and 255) or ((value and 7) shl 8)
                wave.writeControl(value, clocksLengthNext, clocksEnvelopeNext)
            }
            0xFF20 -> noise.writeLength(value)
            0xFF21 -> {
                noise.envelope.setting = value
                noise.dacEnabled = value and 0xF8 != 0
            }
            0xFF22 -> noise.polynomial = value
            0xFF23 -> noise.writeControl(value, clocksLengthNext, clocksEnvelopeNext)
            0xFF24 -> setVolume(value)
            0xFF25 -> routing = value
        }
    }

    private fun setVolume(value: Int) {
        leftGain = ((value ushr 4 and 7) + 1) / 64.0
        rightGain = ((value and 7) + 1) / 64.0
    }

    private fun writePulse(pulse: Pulse, register: Int, value: Int) {
        when (register) {
            0 -> {
                pulse.duty = value ushr 6
                pulse.writeLength(value)
            }
            1 -> {
                pulse.envelope.setting = value
                pulse.dacEnabled = value and 0xF8 != 0
            }
            2 -> pulse.period = (pulse.period and 0x700) or value
            3 -> {
                pulse.period = (pulse.period and 255) or ((value and 7) shl 8)
                pulse.writeControl(value, frameStep and 1 == 0, frameStep == 7)
            }
        }
    }

    fun clock() {
        divider = (divider + 1) and 8191
        if (!powered) return
        if (divider == 0) {
            if (frameStep and 1 == 0) {
                pulse1.clockLength()
                pulse2.clockLength()
                wave.clockLength()
                noise.clockLength()
            }
            if (frameStep == 2 || frameStep == 6) pulse1.clockSweep()
            if (frameStep == 7) {
                pulse1.envelope.clock()
                pulse2.envelope.clock()
                noise.envelope.clock()
            }
            frameStep = (frameStep + 1) and 7
        }
        pulse1.clock()
        pulse2.clock()
        wave.clock()
        noise.clock()
    }

    fun monoOutput(): Double {
        val first = pulse1.output()
        val second = pulse2.output()
        val third = wave.output()
        val fourth = noise.output()
        val right = (if (routing and 1 != 0) first else 0.0) +
            (if (routing and 2 != 0) second else 0.0) +
            (if (routing and 4 != 0) third else 0.0) +
            (if (routing and 8 != 0) fourth else 0.0)
        val left = (if (routing and 0x10 != 0) first else 0.0) +
            (if (routing and 0x20 != 0) second else 0.0) +
            (if (routing and 0x40 != 0) third else 0.0) +
            (if (routing and 0x80 != 0) fourth else 0.0)
        return left * leftGain + right * rightGain
    }
}
