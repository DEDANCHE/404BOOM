package com.dedanche.sp404companion.core.seq

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** Format 0 with sample-bank channels and pad notes. */
internal object SeqMidi {
    enum class Profile { STANDARD, SP404 }
    data class Track(val chokeGroup: Int, val hatPriority: Int, val muted: Boolean = false)

    private data class Message(val tick: Int, val status: Int, val note: Int, val velocity: Int)
    fun supportsSp404(pattern: SeqPattern): Boolean = pattern.playbackBars in SEQ_PLAYBACK_LENGTHS

    fun encode(
        pattern: SeqPattern,
        tracks: Map<SeqAddress, Track>? = null,
        profile: Profile = Profile.STANDARD
    ): ByteArray {
        require(pattern.bpm > 0) { "MIDI BPM MUST BE POSITIVE" }
        require(profile != Profile.SP404 || supportsSp404(pattern)) { "SP404 MIDI REQUIRES SUPPORTED LOOP LENGTH" }
        val timeline = pattern.loopTimeline()
        val hits = if (tracks == null) timeline else applyChokes(timeline, tracks)
        val messages = ArrayList<Message>(hits.size * 2)
        for ((event, start, end) in hits) {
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

    private fun applyChokes(timeline: List<SeqTimedEvent>, tracks: Map<SeqAddress, Track>): List<SeqTimedEvent> {
        // Match the mixer at a shared onset: pedal/closed hats first, then the higher pad address.
        val output = ArrayList<SeqTimedEvent>(timeline.size)
        val winners = mutableMapOf<Int, SeqTimedEvent>()
        var tick = -1
        for (hit in timeline) {
            if (tick != hit.start) {
                output.addAll(winners.values)
                winners.clear()
                tick = hit.start
            }
            val address = hit.event.sound
            val track = tracks[address] ?: continue
            if (track.muted) continue
            val group = track.chokeGroup
            if (group == 0) {
                output += hit
            } else {
                val previous = winners[group]?.event?.sound
                if (previous == null) {
                    winners[group] = hit
                } else {
                    val priority = tracks.getValue(previous).hatPriority
                    if (track.hatPriority > priority || (track.hatPriority == priority && address.index > previous.index)) {
                        winners[group] = hit
                    }
                }
            }
        }
        output.addAll(winners.values)
        val previousByGroup = mutableMapOf<Int, Int>()
        for (index in output.indices) {
            val hit = output[index]
            val group = tracks.getValue(hit.event.sound).chokeGroup
            if (group == 0) continue
            val previousIndex = previousByGroup.put(group, index) ?: continue
            val previous = output[previousIndex]
            if (previous.end > hit.start) output[previousIndex] = previous.copy(end = hit.start)
        }
        return output
    }

    private fun ByteArrayOutputStream.writeDelta(ticks: Int) {
        require(ticks >= 0) { "Negative MIDI delta: $ticks" }
        var shift = 0
        while (ticks ushr (shift + 7) != 0) shift += 7
        while (shift > 0) {
            write(((ticks ushr shift) and 0x7F) or 0x80)
            shift -= 7
        }
        write(ticks and 0x7F)
    }
}
