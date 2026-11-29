package com.dedanche.sp404companion.core.seq

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** Format 0, with the Roland app's sample-bank channels and pad notes. */
internal object SeqMidi {
    private data class Message(val tick: Int, val status: Int, val note: Int, val velocity: Int)

    fun encode(pattern: SeqPattern): ByteArray {
        val messages = ArrayList<Message>(pattern.events.size * 2)
        for ((event, start, end) in pattern.loopTimeline()) {
            if (event.velocity == 0) continue
            val channel = event.sound.bank
            val note = 36 + event.sound.pad
            messages += Message(start, 0x90 or channel, note, event.velocity)
            messages += Message(end, 0x80 or channel, note, 0)
        }
        messages.sortWith(compareBy(Message::tick, Message::status, Message::note))

        val track = ByteArrayOutputStream()
        val tempo = 60_000_000 / pattern.bpm
        track.write(byteArrayOf(0, 0xFF.toByte(), 0x51, 3))
        track.write(tempo shr 16)
        track.write(tempo shr 8)
        track.write(tempo)
        track.write(byteArrayOf(0, 0xFF.toByte(), 0x58, 4, pattern.beats.toByte(), 2, 24, 8))

        var previous = 0
        for (message in messages) {
            track.writeDelta(message.tick - previous)
            track.write(message.status)
            track.write(message.note)
            track.write(message.velocity)
            previous = message.tick
        }
        track.writeDelta(pattern.loopLengthTicks - previous)
        track.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))

        val midi = ByteArrayOutputStream()
        DataOutputStream(midi).use { output ->
            output.writeBytes("MThd")
            output.writeInt(6)
            output.writeShort(0)
            output.writeShort(1)
            output.writeShort(SEQ_TICKS_PER_BEAT)
            output.writeBytes("MTrk")
            output.writeInt(track.size())
            track.writeTo(output)
        }
        return midi.toByteArray()
    }

    private fun ByteArrayOutputStream.writeDelta(ticks: Int) {
        var shift = 0
        while (ticks ushr (shift + 7) != 0) shift += 7
        while (shift > 0) {
            write(((ticks ushr shift) and 0x7F) or 0x80)
            shift -= 7
        }
        write(ticks and 0x7F)
    }
}
