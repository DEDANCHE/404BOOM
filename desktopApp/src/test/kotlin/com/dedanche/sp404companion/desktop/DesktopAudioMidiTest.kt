package com.dedanche.sp404companion.desktop

import java.io.ByteArrayOutputStream
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Sequencer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopAudioMidiTest {
    @Test
    fun internalSequencersAreNotOutputPorts() {
        JvmMidiService().listOutputPorts().forEach { port ->
            org.junit.Assert.assertFalse(MidiSystem.getMidiDevice(port.info) is Sequencer)
        }
    }

    private class Packet(vararg bytes: Int) : MidiMessage(ByteArray(bytes.size) { bytes[it].toByte() }) {
        override fun clone(): Any = Packet(*message.map { it.toInt() }.toIntArray())
    }

    @Test
    fun partialWritesPreserveStereoFramesAcrossBlocks() {
        val samples = ShortArray(4101) { it.toShort() }
        val output = ByteArrayOutputStream()
        streamPreviewPcm(samples, 2, 2, 1f, { true }) { bytes, offset, length ->
            minOf(length, 28).also { output.write(bytes, offset, it) }
        }
        val expected = ByteArray(8200) { (samples[it / 2].toInt() shr (8 * (it % 2))).toByte() }
        assertArrayEquals(expected, output.toByteArray())
    }

    @Test
    fun monoDuplicatesBothChannelsWithSaturation() {
        val output = ByteArrayOutputStream()
        streamPreviewPcm(shortArrayOf(30000, -30000), 1, 2, 1.5f, { true }) { bytes, offset, length ->
            output.write(bytes, offset, length)
            length
        }
        assertArrayEquals(byteArrayOf(-1, 127, -1, 127, 0, -128, 0, -128), output.toByteArray())
    }

    @Test(timeout = 2000)
    fun stopOrZeroProgressEndsPlaybackImmediately() {
        for (written in listOf(0, 2)) {
            var writes = 0
            streamPreviewPcm(ShortArray(8000), 1, 1, 1f, { written == 0 || writes == 0 }) { _, _, _ ->
                writes++
                written
            }
            assertEquals(1, writes)
        }
    }
}
