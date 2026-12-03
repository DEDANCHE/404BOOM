package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class AtariPokeyTest {
    @Test fun stimerReloadsAfterThreeCycles() {
        val chip = AtariPokey()
        chip.write(AtariPokey.AUDCTL, AtariPokey.FAST_1)
        chip.write(1, AtariPokey.SQUARE or 15)
        chip.write(AtariPokey.STIMER, 0)
        chip.integrateTo(13)
        assertEquals(0.0, chip.mono, 0.0)
        chip.integrateTo(14)
        assertTrue(chip.mono < 0)
        chip.write(AtariPokey.STIMER, 0)
        chip.integrateTo(19)
        assertTrue(chip.mono < 0)
        chip.integrateTo(20)
        assertEquals(0.0, chip.mono, 0.0)
    }

    @Test fun linkedSlowTimerDelaysTheHighChannel() {
        fun channel(register: Int) = AtariPokey().apply {
            write(AtariPokey.AUDCTL, AtariPokey.LINK_34)
            write(register, AtariPokey.SQUARE or 15)
            write(AtariPokey.STIMER, 0)
        }
        val low = channel(5)
        val high = channel(7)
        val edge = AtariPokey.AUDIO_DIVIDER * 2
        low.integrateTo(edge - 1)
        high.integrateTo(edge - 1)
        assertTrue(low.mono < 0 && high.mono < 0)
        low.integrateTo(edge)
        high.integrateTo(edge + 5)
        assertEquals(0.0, low.mono, 0.0)
        assertTrue(high.mono < 0)
        high.integrateTo(edge + 6)
        assertEquals(0.0, high.mono, 0.0)
    }

    @Test fun poly5GateChangesThePoly4Sequence() {
        fun trace(mode: Int): List<Double> {
            val chip = AtariPokey()
            chip.write(AtariPokey.AUDCTL, AtariPokey.FAST_3)
            chip.write(4, 33)
            chip.write(5, mode or 15)
            chip.write(AtariPokey.STIMER, 0)
            return List(512) { index -> chip.integrateTo((index + 1) * 74) }
        }
        val direct = trace(AtariPokey.SHORT_NOISE)
        val gated = trace(AtariPokey.SHORT_NOISE and 0x7f)
        assertNotEquals(direct, gated)
        assertTrue(direct.distinct().size > 1)
        assertTrue(gated.distinct().size > 1)
    }

    @Test fun xorProducesTheDocumentedBeat() {
        val chip = AtariPokey()
        chip.write(AtariPokey.AUDCTL, AtariPokey.FAST_1 or AtariPokey.FAST_3 or AtariPokey.FILTER_13)
        chip.write(0, 59)
        chip.write(1, AtariPokey.SQUARE or 15)
        chip.write(4, 60)
        chip.write(AtariPokey.STIMER, 0)
        val samples = DoubleArray(8192) { chip.integrateTo((it + 1) * 72) }
        val beat = AtariPokey.CLOCK_HZ * (1.0 / 63 - 1.0 / 64)
        fun strength(hz: Double): Double {
            val phaseStep = 2 * PI * hz * 36 / AtariPokey.CLOCK_HZ
            var re = 0.0
            var im = 0.0
            for (i in samples.indices) {
                re += samples[i] * cos(i * phaseStep)
                im += samples[i] * sin(i * phaseStep)
            }
            return re * re + im * im
        }
        assertTrue(strength(beat) > strength(beat - 23) * 10)
        assertTrue(strength(beat) > strength(beat + 23) * 10)
    }

    @Test fun allOriginalPadsShareTheSame48And96kHzMaster() {
        val pads = AtariPokeyKit.patches(36, MusicalScale.NATURAL_MINOR, Random(404))
        assertEquals(16, pads.size)
        for (pad in pads) {
            val patch = requireNotNull(pad.chipPatch)
            fun render(rate: Int) = OfflineRenderRate.at(rate) {
                FloatRenderCapture.direct { ChipDrumSynth.render(patch) }
            }
            val standard = render(OfflineRenderRate.STANDARD)
            val high = render(OfflineRenderRate.HIGH)
            val expected = ExportRateConverter.halfRate(high, 1)
            assertEquals(pad.name, expected.size, standard.size)
            assertEquals(pad.name, 0f, standard.first(), 0f)
            assertEquals(pad.name, 0f, standard.last(), 0f)
            assertTrue(pad.name, standard.maxOf { abs(it) } > 0.02f)
            assertTrue(pad.name, (1 until standard.lastIndex).maxOf { abs(standard[it] - expected[it]) } < 2e-6f)
            assertTrue(pad.name, abs(standard.size / 48000.0 - (patch.decayMs + 24) / 1000.0) < .001)
        }
    }
}
