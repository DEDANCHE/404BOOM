package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.midi.MidiSystem
import javax.sound.midi.ShortMessage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class ImportExportRegressionTest {
    @Test fun midiRetainsFullBarAndMatchesNativeSwing() {
        val steps = List(16) { if (it == 1) listOf(0) else emptyList() }
        val pattern = GroovePattern("Swing", 60, steps)
        fun parse(p: GroovePattern) =
            MidiSystem.getSequence(ByteArrayInputStream(AsciiGrooveSequencer.exportPatternToMidi(p, 120)))
        val midi = parse(pattern)
        val track = midi.tracks.single()
        val note = (0 until track.size()).map { track[it] }
            .first { (it.message as? ShortMessage)?.command == ShortMessage.NOTE_ON }
        assertEquals(132L, note.tick)
        assertEquals(1920L, midi.tickLength)
        assertEquals(1920L, parse(pattern.copy(steps = List(16) { emptyList() })).tickLength)
    }

    @Test fun wavePaddingAndFloatOutputPeak() {
        val ceiling = 10.0.pow(-1.0 / 20)
        val scratch = floatArrayOf(-0.9f, 0.9f, 1f, -1f, 0.4f, 1f)
        val floatWav = Sp404UsbProtocol.floatPcmToWav(scratch, WavBitFormat.FLOAT_32BIT)
        val payload = ByteBuffer.wrap(floatWav).order(ByteOrder.LITTLE_ENDIAN)
        val rendered = FloatArray(scratch.size) { payload.getFloat(58 + 4 * it) }
        for (i in rendered.indices) {
            fun at(frame: Int) = rendered.getOrElse(frame) { 0f }.toDouble()
            val peak = ExportDspMastering.estimateSegmentTruePeak4x(at(i - 1), at(i), at(i + 1), at(i + 2))
            assertTrue("Peak $peak exceeds $ceiling", peak <= ceiling + 1e-7)
        }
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
        assertTrue(PadSlotUi(0, KitPad(0, "EMPTY", shortArrayOf())).isEmptyCollectorSlot())
    }

    @Test fun downsamplingRejectsFrequenciesAboveDestinationNyquist() {
        fun amplitudeAfterConversion(hz: Int, probe: Int): Double {
            val input = ShortArray(9600) { (10000 * sin(2 * PI * hz * it / 96000)).roundToInt().toShort() }
            val output = AudioDecoder.resampleLinear(input, 1, 96000, 48000)
            val interior = 100 until output.size - 100
            return 2 * abs(interior.sumOf { output[it] * sin(2 * PI * probe * it / 48000) }) / interior.count()
        }
        assertTrue(amplitudeAfterConversion(30000, 18000) < 30)
        assertTrue(amplitudeAfterConversion(1000, 1000) > 9900)
    }
}
