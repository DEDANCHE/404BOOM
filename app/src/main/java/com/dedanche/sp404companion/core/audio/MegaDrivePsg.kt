package com.dedanche.sp404companion.core.audio

/** The NTSC Mega Drive VDP's PSG. [clock] advances one internal /16 tick. */
internal class MegaDrivePsg {
    companion object {
        const val CLOCK_HZ = 3_579_545
        const val DIVIDER = 16
        const val TONE_CLOCK_HZ = CLOCK_HZ / (2.0 * DIVIDER)
        private val amplitudes = FloatArray(16) {
            if (it == 15) 0f else (0.25 * StrictMath.pow(10.0, -it / 10.0)).toFloat()
        }
    }

    private val tones = IntArray(3)
    private val counters = IntArray(3) { 1 }
    private val highs = BooleanArray(3)
    private val gain = FloatArray(4)
    private var latch = 3
    private var noiseMode = 0
    private var noiseCounter = 1
    private var noiseHigh = false
    private var shiftRegister = 0x8000

    fun write(byte: Int) {
        val isLatch = byte and 0x80 != 0
        if (isLatch) latch = byte ushr 4 and 7
        val channel = latch ushr 1
        when {
            latch and 1 != 0 -> gain[channel] = amplitudes[byte and 15]
            channel == 3 -> {
                noiseMode = byte and 7
                shiftRegister = 0x8000
            }
            isLatch -> tones[channel] = (tones[channel] and 0x3F0) or (byte and 15)
            else -> tones[channel] = (tones[channel] and 15) or ((byte and 0x3F) shl 4)
        }
    }

    fun clock() {
        var tone3Rising = false
        for (channel in tones.indices) {
            if (--counters[channel] == 0) {
                counters[channel] = tones[channel].coerceAtLeast(1)
                highs[channel] = !highs[channel]
                tone3Rising = channel == 2 && highs[channel]
            }
        }
        val source = noiseMode and 3
        if (source == 3) {
            if (tone3Rising) shiftNoise()
        } else if (--noiseCounter == 0) {
            noiseCounter = 16 shl source
            noiseHigh = !noiseHigh
            if (noiseHigh) shiftNoise()
        }
    }

    private fun shiftNoise() {
        val feedback = if (noiseMode and 4 == 0) shiftRegister and 1
            else (shiftRegister xor (shiftRegister ushr 3)) and 1
        shiftRegister = (shiftRegister ushr 1) or (feedback shl 15)
    }

    fun isHigh(channel: Int): Boolean = if (channel == 3) shiftRegister and 1 != 0 else highs[channel]

    fun monoOutput(): Float {
        var out = if (isHigh(3)) gain[3] else 0f
        for (channel in highs.indices) {
            if (highs[channel]) out += gain[channel]
        }
        return -out
    }
}
