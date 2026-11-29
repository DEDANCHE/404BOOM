package com.dedanche.sp404companion.core.audio

import kotlin.math.pow
import kotlin.math.roundToInt

/** Register-driven digital section of a PAL MOS 6581 and a model of its analog filter. */
internal class Sid6581(sampleRate: Int, private val refined: Boolean = false, private val cycleTimed: Boolean = false) {
    companion object {
        const val CLOCK_HZ = 985_248
        const val REFINED_PROGRAM = 1
        const val CYCLE_TIMED_PROGRAM = 2
        const val GATE = 0x01
        const val SYNC = 0x02
        const val RING = 0x04
        const val TEST = 0x08
        const val TRIANGLE = 0x10
        const val SAW = 0x20
        const val PULSE = 0x40
        const val NOISE = 0x80
        const val LOW_PASS = 0x10
        const val BAND_PASS = 0x20
        const val HIGH_PASS = 0x40
        const val MIN_CUTOFF_HZ = 220f
        const val MAX_CUTOFF_HZ = 11_420f

        private const val PHASE_MASK = 0xFFFFFF
        private const val PHASE_MSB = 0x800000
        private const val NOISE_CLOCK_BIT = 0x080000
        private const val NOISE_MASK = 0x7FFFFF
        private const val FREQ_UNIT = CLOCK_HZ / 16_777_216.0
        val MAX_NOISE_HZ = (65535 * FREQ_UNIT * 16).toFloat()
        private const val RELEASE_STEPS = 756
        private const val WAVEFORM_BIAS = 0x380
        private val noiseTaps = intArrayOf(20, 18, 14, 11, 9, 5, 2, 0)
        private val rates = intArrayOf(9, 32, 63, 95, 149, 220, 267, 313, 392, 977, 1954,
            3126, 3907, 11720, 19532, 31251)
        private val cutoffCurve = DoubleArray(2048) { index ->
            MIN_CUTOFF_HZ + (MAX_CUTOFF_HZ - MIN_CUTOFF_HZ) * (index / 2047.0).pow(2.2)
        }
        // Representative 6581 cutoff curve with the discontinuity at the high cutoff bit.
        private val measuredCutoff = interpolateCutoff(
            0 to 220, 256 to 250, 512 to 420, 640 to 780, 768 to 1600,
            896 to 3200, 992 to 5000, 1023 to 6000, 1024 to 4600, 1088 to 6000,
            1280 to 9500, 1536 to 14500, 1792 to 17100, 2047 to 18000
        )
        private val waveformDac = ladderDac(12)
        private val envelopeDac = ladderDac(8)

        private fun interpolateCutoff(vararg points: Pair<Int, Int>): DoubleArray {
            val curve = DoubleArray(2048)
            for (segment in 1 until points.size) {
                val (first, low) = points[segment - 1]
                val (last, high) = points[segment]
                for (word in first..last) {
                    curve[word] = low + (high - low) * (word - first).toDouble() / (last - first)
                }
            }
            return curve
        }

        // Solve the unterminated ladder for bit weights. Reciprocity lets us excite the
        // output node once instead of solving a separate network for each input bit.
        private fun ladderDac(bits: Int): DoubleArray {
            val conductance = 1.0 / 2.2
            val diagonal = DoubleArray(bits)
            diagonal[0] = 1.0 + conductance
            for (bit in 1 until bits) {
                val neighbors = if (bit == bits - 1) 1.0 else 2.0
                diagonal[bit] = neighbors + conductance - 1.0 / diagonal[bit - 1]
            }
            val weights = DoubleArray(bits)
            weights[bits - 1] = conductance / diagonal[bits - 1]
            for (bit in bits - 2 downTo 0) weights[bit] = weights[bit + 1] / diagonal[bit]
            val normalization = weights.sum()
            val levels = DoubleArray(1 shl bits)
            for (code in 1 until levels.size) {
                val bit = Integer.numberOfTrailingZeros(code)
                levels[code] = levels[code and (code - 1)] + weights[bit] / normalization
            }
            return levels
        }

        fun frequencyWord(hz: Double): Int = (hz / FREQ_UNIT).coerceIn(0.0, 65535.0).roundToInt()
        fun frequencyHz(word: Int): Double = word * FREQ_UNIT
        fun noiseWord(hz: Double): Int = frequencyWord(hz / 16.0)
        fun cutoffWord(hz: Double, refined: Boolean = false): Int {
            if (!refined) return (((hz - MIN_CUTOFF_HZ) / (MAX_CUTOFF_HZ - MIN_CUTOFF_HZ)).coerceIn(0.0, 1.0)
                .pow(1.0 / 2.2) * 2047).roundToInt()

            // Use the lower register bank for frequencies the two banks have in common.
            val start = if (hz <= measuredCutoff[1023]) 0 else 1024
            val end = start + 1024
            val result = measuredCutoff.binarySearch(hz, fromIndex = start, toIndex = end)
            if (result >= 0) return result
            val upper = (-result - 1).coerceIn(start, end - 1)
            val lower = (upper - 1).coerceAtLeast(start)
            return if (hz - measuredCutoff[lower] < measuredCutoff[upper] - hz) lower else upper
        }

        fun cutoffHz(word: Int, refined: Boolean = false): Float = cutoffAt(word, refined).toFloat()

        private fun cutoffAt(word: Int, refined: Boolean): Double =
            if (refined) measuredCutoff[word] else cutoffCurve[word]

        // An attack has 255 linear steps. A full exponential release takes about 756 rate periods.
        fun attackRate(ms: Double): Int = closestRate(ms, 255)
        fun releaseRate(ms: Double): Int = closestRate(ms, RELEASE_STEPS)
        fun releaseCycles(rate: Int, cycleTimed: Boolean): Int =
            (rates[rate] + (if (cycleTimed) 1 else 0)) * RELEASE_STEPS

        private fun closestRate(ms: Double, steps: Int): Int {
            val idealCycles = ms * CLOCK_HZ / (1000.0 * steps)
            return rates.indices.minBy { kotlin.math.abs(rates[it] - idealCycles) }
        }
    }

    private class Envelope(private val refined: Boolean, private val cycleTimed: Boolean) {
        private enum class Stage { ATTACK, DECAY, RELEASE }

        private var stage = Stage.RELEASE
        private var gate = false
        private var rateCounter = 0
        private var dividerCounter = 0
        private var divider = 1
        private var gateDelay = 0
        private var stepDelay = 0
        private var rateMatched = false
        private var zeroHeld = true
        var attackDecay = 0
        var sustainRelease = 0
        var level = 0
            private set
        var sampledLevel = 0
            private set

        fun gate(value: Boolean) {
            if (gate == value) return
            gate = value
            if (cycleTimed) gateDelay = 2 else stage = if (gate) Stage.ATTACK else Stage.RELEASE
        }

        private fun ratePeriod(): Int = rates[
            when (stage) {
                Stage.ATTACK -> attackDecay ushr 4
                Stage.DECAY -> attackDecay and 15
                Stage.RELEASE -> sustainRelease and 15
            }
        ]

        fun clock() {
            if (cycleTimed) {
                clockPipelined()
                return
            }
            rateCounter++
            if (rateCounter == 0x8000) rateCounter = if (refined) 1 else 0
            if (rateCounter != ratePeriod()) return
            rateCounter = 0
            if (stage == Stage.ATTACK) {
                dividerCounter = 0
                level = (level + 1) and 0xFF
                if (level == 255) {
                    stage = Stage.DECAY
                    divider = 1
                }
                if (refined) updateDivider()
                return
            }
            if (++dividerCounter < divider) return
            dividerCounter = 0
            val sustain = (sustainRelease ushr 4) * 17
            if (level == 0 || (stage == Stage.DECAY && level == sustain)) return
            level--
            updateDivider()
        }

        private fun clockPipelined() {
            sampledLevel = level
            if (gateDelay > 0 && --gateDelay == 0) {
                stage = if (gate) Stage.ATTACK else Stage.RELEASE
                if (gate) zeroHeld = false
            }
            if (stepDelay > 0 && --stepDelay == 0 && !zeroHeld) {
                val change = if (stage == Stage.ATTACK) 1 else -1
                level = (level + change) and 0xFF
                if (stage == Stage.ATTACK && level == 255) {
                    stage = Stage.DECAY
                    divider = 1
                }
                if (level == 0) zeroHeld = true
                updateDivider()
            }

            // Rate matching, exponential division and the envelope mutation occupy separate cycles.
            if (rateMatched) {
                rateMatched = false
                rateCounter = 0
                if (stage == Stage.ATTACK) {
                    dividerCounter = 0
                    stepDelay = 2
                } else if (!zeroHeld && ++dividerCounter >= divider) {
                    dividerCounter = 0
                    val sustain = (sustainRelease ushr 4) * 17
                    if (stage == Stage.RELEASE || level != sustain) stepDelay = if (divider == 1) 2 else 3
                }
            }
            if (rateCounter == ratePeriod()) {
                rateMatched = true
            } else if (++rateCounter == 0x8000) {
                rateCounter = 1
            }
        }

        private fun updateDivider() {
            divider = when (level) {
                93 -> 2
                54 -> 4
                26 -> 8
                14 -> 16
                6 -> 30
                else -> divider
            }
        }
    }

    private class Voice(refined: Boolean, cycleTimed: Boolean) {
        var frequency = 0
        var pulseWidth = 0
        var control = 0
        var phase = 0
        var msbRising = false
        var pulseHigh = true
        private var shiftRegister = NOISE_MASK
        private var shiftDelay = 0
        private var noiseOutput = 0xFF0
        val envelope = Envelope(refined, cycleTimed)

        fun shiftNoise() {
            val feedback = ((shiftRegister ushr 22) xor (shiftRegister ushr 17)) and 1
            shiftRegister = ((shiftRegister shl 1) or feedback) and NOISE_MASK
            var taps = 0
            for (bit in noiseTaps) taps = (taps shl 1) or ((shiftRegister ushr bit) and 1)
            noiseOutput = taps shl 4
        }

        fun writeControl(byte: Int) {
            if (byte and TEST != 0 && control and TEST == 0) {
                phase = 0
                shiftDelay = 0
                pulseHigh = true
            }
            control = byte
            envelope.gate(byte and GATE != 0)
        }

        fun clock() {
            envelope.clock()
            msbRising = false
            if (control and TEST != 0) return
            if (shiftDelay > 0 && --shiftDelay == 0) shiftNoise()
            pulseHigh = (phase ushr 12) >= pulseWidth
            val previous = phase
            phase = (phase + frequency) and PHASE_MASK
            val rising = phase and previous.inv()
            msbRising = rising and PHASE_MSB != 0
            if (rising and NOISE_CLOCK_BIT != 0) shiftDelay = 2
        }

        fun waveform(sourcePhase: Int): Int {
            val mask = control and 0xF0
            if (mask == 0) return 0
            var out = 0xFFF
            if (mask and TRIANGLE != 0) {
                val sign = if (control and RING != 0) phase xor sourcePhase.inv() else phase
                out = out and (((if (sign and PHASE_MSB == 0) phase else phase.inv()) ushr 11) and 0xFFE)
            }
            if (mask and SAW != 0) out = out and (phase ushr 12)
            if (mask and PULSE != 0) out = out and (if (pulseHigh) 0xFFF else 0)
            if (mask and NOISE != 0) out = out and noiseOutput
            return out
        }
    }

    private val voices = Array(3) { Voice(refined, cycleTimed) }
    private val filter = ResonantSvf(cutoffAt(0, refined), 0.7, sampleRate, sidNonlinear = true)
    private var cutoff = 0
    private var routing = 0
    private var modeVolume = 0

    fun write(address: Int, value: Int) {
        val byte = value and 0xFF
        when (address) {
            in 0..20 -> {
                val voice = voices[address / 7]
                when (address % 7) {
                    0 -> voice.frequency = (voice.frequency and 0xFF00) or byte
                    1 -> voice.frequency = (voice.frequency and 0xFF) or (byte shl 8)
                    2 -> voice.pulseWidth = (voice.pulseWidth and 0xF00) or byte
                    3 -> voice.pulseWidth = (voice.pulseWidth and 0xFF) or ((byte and 15) shl 8)
                    4 -> voice.writeControl(byte)
                    5 -> voice.envelope.attackDecay = byte
                    6 -> voice.envelope.sustainRelease = byte
                }
            }
            0x15 -> setCutoff((cutoff and 0x7F8) or (byte and 7))
            0x16 -> setCutoff((cutoff and 7) or (byte shl 3))
            0x17 -> {
                routing = byte and 7
                filter.setResonance(0.7 + (byte ushr 4) * 0.19)
            }
            0x18 -> modeVolume = byte
        }
    }

    private fun setCutoff(word: Int) {
        if (word == cutoff) return
        cutoff = word
        filter.setCutoff(cutoffAt(word, refined))
    }

    fun primeNoise(voice: Int, shifts: Int) {
        repeat(shifts) { voices[voice].shiftNoise() }
    }

    fun read(address: Int): Int = when (address) {
        0x1B -> voices[2].waveform(voices[1].phase) ushr 4
        0x1C -> if (cycleTimed) voices[2].envelope.sampledLevel else voices[2].envelope.level
        else -> 0
    }

    fun clock() {
        for (voice in voices) voice.clock()
        for (index in voices.indices) {
            val voice = voices[index]
            if (voice.control and SYNC == 0) continue
            val source = voices[(index + 2) % 3]
            val upstream = voices[(index + 1) % 3]
            if (source.msbRising && !(source.control and SYNC != 0 && upstream.msbRising)) {
                voice.phase = 0
            }
        }
    }

    fun voiceOutput(index: Int): Double {
        val voice = voices[index]
        val level = voice.envelope.level
        if (level == 0 || voice.control and 0xF0 == 0) return 0.0
        val code = voice.waveform(voices[(index + 2) % 3].phase)
        if (!refined) return (code - WAVEFORM_BIAS) * (level / (2048.0 * 255))
        return 2.0 * (waveformDac[code] - waveformDac[WAVEFORM_BIAS]) * envelopeDac[level]
    }

    fun mix(voice1: Double, voice2: Double, voice3: Double): Double {
        var direct = 0.0
        var routed = 0.0
        if (routing and 1 == 0) direct += voice1 else routed += voice1
        if (routing and 2 == 0) direct += voice2 else routed += voice2
        if (routing and 4 != 0) routed += voice3 else if (modeVolume and 0x80 == 0) direct += voice3
        val filtered = filter.processModes(routed, modeVolume ushr 4 and 7)
        return (direct + filtered) * ((modeVolume and 15) / 45.0)
    }
}
