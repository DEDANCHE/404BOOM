package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class ImportExportRegressionTest {
    @Test fun lowRateAudioAvoidsTruncatingFloatResampler() {
        // Five minutes of 8 kHz mono expands to 14.4 million samples at 48 kHz.
        val samples = 300 * 8000
        assertFalse(AudioDecoder.canUseFloatResampler(samples, samples * 6L))
        assertTrue(AudioDecoder.canUseFloatResampler(samples, 12_582_912L))
        assertFalse(AudioDecoder.canUseFloatResampler(samples, 12_582_913L))
        assertFalse(AudioDecoder.canUseFloatResampler(6_000_001, 3_000_000L))
    }

    @Test fun riffImportUsesDeclaredSizeAndRejectsIncompleteContainers() {
        val wav = Sp404UsbProtocol.pcmToWav(shortArrayOf(2000, -2000), WavBitFormat.PCM_16BIT)
        val trailing = ByteArrayInputStream(wav + byteArrayOf(42))
        assertArrayEquals(wav, WavFileDecoder.readRiff(trailing, wav.size) {})
        assertEquals(42, trailing.read())
        assertThrows(IllegalArgumentException::class.java) {
            WavFileDecoder.readRiff(ByteArrayInputStream(wav.copyOf(wav.size - 1)), wav.size) {}
        }
        assertThrows(IllegalArgumentException::class.java) {
            WavFileDecoder.readRiff(ByteArrayInputStream(wav), wav.size - 1) {}
        }
    }

    @Test fun wavePaddingAndFloatOutputPeak() {
        val ceiling = 10.0.pow(-1.0 / 20)
        val scratch = floatArrayOf(-0.9f, 0.9f, 1f, -1f, 0.4f, 1f)
        val floatWav = Sp404UsbProtocol.floatPcmToWav(scratch, WavBitFormat.FLOAT_32BIT)
        val payload = ByteBuffer.wrap(floatWav).order(ByteOrder.LITTLE_ENDIAN)
        val rendered = FloatArray(scratch.size) { payload.getFloat(58 + 4 * it) }
        val peak = referenceTruePeak(rendered.size) { rendered[it].toDouble() }
        assertTrue("Peak $peak exceeds $ceiling", peak <= ceiling + 1e-7)
        val shortWav = Sp404UsbProtocol.pcmToWav(shortArrayOf(1000), WavBitFormat.PCM_24BIT)
        val pcmWav = Sp404UsbProtocol.floatPcmToWav(floatArrayOf(.1f), WavBitFormat.PCM_24BIT)
        for (wav in listOf(shortWav, pcmWav)) {
            val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(48, wav.size)
            assertEquals(40, header.getInt(4))
            assertEquals(3, header.getInt(40))
            assertEquals(0, wav.last().toInt())
        }
    }

    @Test fun chopKeepsFirstTransientAndIgnoresStereoPolarityForTrim() {
        val frames = 48000
        fun decoded(pcm: ShortArray, ch: Int) = DecodedAudio(pcm, ch, 48000, frames, 1000L, floatArrayOf())
        val mono = ShortArray(frames) { if (it in 0..239 || it in 24000..24239) 16000 else 0 }
        val pads = SampleSlicer.sliceIntoPads(decoded(mono, 1), "hit")
        assertEquals(2, pads.size)
        val same = ShortArray(frames * 2) { if (it / 2 in 24000..24239) 16000 else 0 }
        val reversed = ShortArray(same.size) { if (it % 2 == 1) (-same[it]).toShort() else same[it] }
        fun slice(pcm: ShortArray) = SampleSlicer.sliceIntoPads(decoded(pcm, 2), "hit", ChopMode.SINGLE_PAD).single()
        val opposite = slice(reversed)
        assertEquals(slice(same).pcm.size, opposite.pcm.size)
        assertTrue(opposite.stereoPcm!!.any { it != 0.toShort() })
    }

    @Test fun rejectsTruncatedSmpAndRecognizesImportedEmptySlots() {
        val header = Sp404UsbProtocol.buildRfwvHeader(8, channels = 2)
        assertNull(Sp404UsbProtocol.parseRfwvSmp(header + ByteArray(6)))
        assertNull(Sp404UsbProtocol.parseRfwvSmp(header + ByteArray(4)))
        assertNotNull(Sp404UsbProtocol.parseRfwvSmp(header + ByteArray(8)))
        val badDigest = header.copyOf().apply { this[32] = (this[32].toInt() xor 1).toByte() }
        assertNull(Sp404UsbProtocol.parseRfwvSmp(badDigest + ByteArray(8)))
        assertTrue(PadSlotUi(0, KitPad(0, "EMPTY", shortArrayOf())).isEmptyCollectorSlot())
    }

    @Test fun downsamplingRejectsFrequenciesAboveDestinationNyquist() {
        fun amplitudeAfterConversion(hz: Int, probe: Int): Double {
            val input = ShortArray(9600) { (10000 * sin(2 * PI * hz * it / 96000)).roundToInt().toShort() }
            val output = AudioDecoder.resamplePcm(input, 1, 96000, 48000)
            val interior = 100 until output.size - 100
            return 2 * abs(interior.sumOf { output[it] * sin(2 * PI * probe * it / 48000) }) / interior.count()
        }
        assertTrue(amplitudeAfterConversion(30000, 18000) < 30)
        assertTrue(amplitudeAfterConversion(1000, 1000) > 9900)
    }
}
