package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.seq.SeqAddress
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
    fun interleavedInputsKeepIndependentStatusAndIgnoreClosedPorts() {
        val notes = mutableListOf<Pair<SeqAddress, Int>>()
        val changes = mutableListOf<Triple<Int, Int, Int>>()
        fun input() = DesktopMidiInputReceiver(
            { address, velocity, _ -> notes.add(address to velocity) },
            { channel, cc, value -> changes.add(Triple(channel, cc, value)) }
        )
        val a = input()
        val b = input()
        a.send(Packet(0x91, 36), -1)
        b.send(Packet(0xb4, 7, 100, 16), -1)
        a.send(Packet(0xf8, 80, 37, 0, 38, 90), -1)
        b.send(Packet(0xf8, 63), -1)
        a.close()
        a.send(Packet(0x91, 36, 110), -1)
        assertEquals(listOf(SeqAddress(1, 0) to 80, SeqAddress(1, 2) to 90), notes)
        assertEquals(listOf(Triple(4, 7, 100), Triple(4, 16, 63)), changes)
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
