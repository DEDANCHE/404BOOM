package com.dedanche.sp404companion.core.audio

import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Audio registers of one NTSC POKEY. Half-cycle time preserves the XOR filter delay.
 * AUDF writes take effect on reload. STIMER leaves both prescalers and the noise phase running.
 * See Altirra Hardware Reference Manual, chapter 5 and appendix E.
 */
internal class AtariPokey(private val noisePhase: Int = 0) {
    companion object {
        const val CLOCK_HZ = 1_789_773
        const val AUDIO_DIVIDER = 28
        const val SLOW_DIVIDER = 114
        const val AUDCTL = 8
        const val STIMER = 9
        const val POLY9 = 0x80
        const val FAST_1 = 0x40
        const val FAST_3 = 0x20
        const val LINK_12 = 0x10
        const val LINK_34 = 0x08
        const val FILTER_13 = 0x04
        const val FILTER_24 = 0x02
        const val SLOW_CLOCK = 0x01
        const val SQUARE = 0xA0
        const val LONG_NOISE = 0x80
        const val SHORT_NOISE = 0xC0
        const val GATED_NOISE = 0x00

        private val poly4 = polynomial(4, 1)
        private val poly5 = polynomial(5, 2)
        private val poly9 = polynomial(9, 5)
        private val poly17 = polynomial(17, 5)

        private fun polynomial(bits: Int, tap: Int): ByteArray {
            var state = 0
            return ByteArray((1 shl bits) - 1) {
                val bit = state and 1
                val feedback = (bit xor (state ushr tap and 1)) xor 1
                state = (state ushr 1) or (feedback shl (bits - 1))
                bit.toByte()
            }
        }

        // Per-bit DAC voltage drops, followed by saturation of the common output.
        private val dac = IntArray(16) { volume ->
            (if (volume and 1 != 0) 12 else 0) +
                (if (volume and 2 != 0) 26 else 0) +
                (if (volume and 4 != 0) 56 else 0) +
                (if (volume and 8 != 0) 112 else 0)
        }

        private val mixer = DoubleArray(825) { voltage ->
            val x = voltage / 824.0
            val compressed = if (x <= 0.14) x else 0.14 + (1.0 - exp(-2.85 * (x - 0.14))) / 2.85
            -2.171 * compressed
        }

        fun fastDivisor(tickHz: Double, linked: Boolean): Int {
            val offset = if (linked) 7 else 4
            val max = if (linked) 65535 else 255
            return (CLOCK_HZ / tickHz - offset).coerceIn(0.0, max.toDouble()).roundToInt()
        }

        fun toneHz(hz: Float): Float = CLOCK_HZ / (2f * (fastDivisor(hz * 2.0, linked = true) + 7))
    }

    private val frequency = IntArray(4)
    private val control = IntArray(4)
    private val output = BooleanArray(4) { true }
    private val scheduled = IntArray(4) { Int.MAX_VALUE }
    private val filterCaptured = BooleanArray(2) { true }
    private val filterLatch = IntArray(2) { Int.MAX_VALUE }
    private var audioControl = 0
    private var halfCycle = 0
    private var timerReset = Int.MAX_VALUE
    var mono = 0.0
        private set

    fun write(register: Int, value: Int) {
        val byte = value and 255
        when (register) {
            AUDCTL -> {
                audioControl = byte
                for (channel in 0..1) {
                    if (!filterEnabled(channel)) {
                        filterLatch[channel] = Int.MAX_VALUE
                        filterCaptured[channel] = true
                    }
                }
            }
            STIMER -> timerReset = halfCycle + 6
            in 0..7 -> if (register and 1 == 0) frequency[register / 2] = byte
                else control[register / 2] = byte
        }
        updateOutput()
    }

    private fun linked(low: Int): Boolean = audioControl and (if (low == 0) LINK_12 else LINK_34) != 0
    private fun filterEnabled(low: Int): Boolean = audioControl and (if (low == 0) FILTER_13 else FILTER_24) != 0
    private fun fast(low: Int): Boolean = audioControl and (if (low == 0) FAST_1 else FAST_3) != 0
    private fun divider(): Int = if (audioControl and SLOW_CLOCK != 0) SLOW_DIVIDER else AUDIO_DIVIDER

    private fun reloadPair(low: Int) {
        val high = low + 1
        val fastClock = fast(low)
        val joined = linked(low)
        scheduled[low] = if (fastClock) halfCycle + 2 * (frequency[low] + 4) else slowDeadline(frequency[low] + 1)
        val word = if (joined) frequency[low] or (frequency[high] shl 8) else frequency[high]
        scheduled[high] = when {
            joined && fastClock -> halfCycle + 2 * (word + 7)
            // The high half fires three machine cycles after the low half even on a prescaled clock.
            joined -> slowDeadline(word + 1) + 6
            else -> slowDeadline(word + 1)
        }
    }

    private fun slowDeadline(ticks: Int): Int {
        val period = 2 * divider()
        return (halfCycle / period + ticks) * period
    }

    private fun clockChannel(channel: Int) {
        val mode = control[channel]
        // The same noise bit reaches each successive channel one machine cycle later.
        val phase = halfCycle / 2 + noisePhase - channel
        if (mode and 0x80 != 0 || poly5[Math.floorMod(phase, poly5.size)] != 0.toByte()) {
            output[channel] = if (mode and 0x20 != 0) {
                !output[channel]
            } else {
                val noise = when {
                    mode and 0x40 != 0 -> poly4
                    audioControl and POLY9 != 0 -> poly9
                    else -> poly17
                }
                noise[Math.floorMod(phase, noise.size)] != 0.toByte()
            }
        }
        if (channel >= 2 && filterEnabled(channel - 2)) {
            filterLatch[channel - 2] = halfCycle + 3
        }
    }

    private fun tickPair(low: Int) {
        val high = low + 1
        if (scheduled[low] == halfCycle) {
            clockChannel(low)
            scheduled[low] = when {
                linked(low) -> if (fast(low)) halfCycle + 512 else slowDeadline(256)
                fast(low) -> halfCycle + 2 * (frequency[low] + 4)
                else -> slowDeadline(frequency[low] + 1)
            }
        }
        if (scheduled[high] == halfCycle) {
            clockChannel(high)
            if (linked(low)) reloadPair(low)
            else scheduled[high] = slowDeadline(frequency[high] + 1)
        }
    }

    private fun updateOutput() {
        var voltage = 0
        for (channel in 0..3) {
            var high = output[channel]
            if (channel < 2) high = high xor (!filterEnabled(channel) || filterCaptured[channel])
            if (high || control[channel] and 0x10 != 0) voltage += dac[control[channel] and 15]
        }
        mono = mixer[voltage]
    }

    /** Accumulate the held analog output in half-cycle units. */
    fun integrateTo(end: Int): Double {
        var integral = 0.0
        while (halfCycle < end) {
            val nextTimer = minOf(minOf(scheduled[0], scheduled[1]), minOf(scheduled[2], scheduled[3]))
            val nextEvent = minOf(minOf(nextTimer, timerReset), minOf(filterLatch[0], filterLatch[1]))
            val until = minOf(end, nextEvent)
            integral += mono * (until - halfCycle)
            halfCycle = until
            if (halfCycle == nextEvent) {
                for (channel in 0..1) {
                    if (filterLatch[channel] == halfCycle) {
                        filterCaptured[channel] = output[channel]
                        filterLatch[channel] = Int.MAX_VALUE
                    }
                }
                if (timerReset == halfCycle) {
                    timerReset = Int.MAX_VALUE
                    output.fill(true)
                    reloadPair(0)
                    reloadPair(2)
                } else {
                    tickPair(0)
                    tickPair(2)
                }
                updateOutput()
            }
        }
        return integral
    }
}
