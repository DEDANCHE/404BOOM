package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternBin
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SeqPatternTest {
    private val sound = SeqAddress(1, 3)

    @Test
    fun loopRangeOffsetsNotesAndClipsGatesWithoutDeletingThem() {
        val outside = SeqEvent(0, sound, 90, 60)
        val inside = SeqEvent(4 * 480 + 15 * 120, sound, 90, 240, gate = true)
        val pattern = SeqPattern(bars = 4, events = listOf(outside, inside), loopStartBar = 1, loopBars = 1)

        val hit = pattern.loopTimeline().single()
        assertEquals(inside, hit.event)
        assertEquals(1800, hit.start)
        assertEquals(1920, hit.end)
        assertEquals(listOf(outside, inside), pattern.events)
    }

    @Test
    fun capturePreservesOffGridTimingAndQuantizesBeforeLoopWrap() {
        val pattern = SeqPattern(bars = 3, swing = 20, loopStartBar = 1, loopBars = 1)
        val input = pattern.loopStartTick + 99
        val free = SeqQuantize.OFF.capture(pattern, input, 100, sound, 87)
        val halfStrength = SeqQuantize.GRID_16.capture(pattern, input, 50, sound, 87)
        val shuffle = SeqQuantize.SHUFFLE_16.capture(pattern, input, 100, sound, 87)
        val loopEnd = SeqQuantize.GRID_16.capture(pattern, 3839, 100, sound, 87)

        assertEquals(input, pattern.startOf(free))
        assertEquals(2030, pattern.startOf(halfStrength))
        assertEquals(2064, pattern.startOf(shuffle))
        assertEquals(1920, pattern.startOf(loopEnd))
    }

    @Test
    fun microscopeReanchorsMovedNotesAcrossStepsAndBars() {
        val pattern = SeqPattern(swing = 35, bars = 2)
        val original = SeqEvent(1800, sound, 90, 60)
        val withinStep = pattern.moveEvent(original, pattern.startOf(original) + 1)
        assertEquals(original.tick, withinStep.tick)
        assertEquals(pattern.startOf(original) + 1, pattern.startOf(withinStep))

        val position = pattern.barTicks + 3
        val acrossBar = pattern.moveEvent(withinStep, position)
        assertEquals(position, acrossBar.tick)
        assertEquals(position, pattern.startOf(acrossBar))
        assertEquals(original.velocity, acrossBar.velocity)
    }

    @Test
    fun silentStepsDoNotHideAnAudibleHitOrShortenItsGate() {
        val hit = SeqEvent(0, sound, 90, 480, gate = true)
        val silentAtStart = hit.copy(velocity = 0)
        val silentAfter = silentAtStart.copy(tick = 120)
        val pattern = SeqPattern(events = listOf(hit, silentAtStart, silentAfter))

        val timed = pattern.loopTimeline().single()
        assertEquals(hit, timed.event)
        assertEquals(480, timed.end)
        assertEquals(3, pattern.events.size)
    }

    @Test
    fun sp404MidiLengthUsesTheExportedLoop() {
        val pattern = SeqPattern(bars = 3)
        assertFalse(SeqMidi.supportsSp404(pattern))
        assertTrue(SeqMidi.supportsSp404(pattern.copy(loopStartBar = 1, loopBars = 2)))
    }

    @Test
    fun sp404MidiUsesPlaybackChokePriorityAndSkipsMutedPads() {
        val open = SeqAddress(0, 8)
        val closed = SeqAddress(0, 3)
        val pedal = SeqAddress(0, 2)
        val kick = SeqAddress(1, 0)
        val pattern = SeqPattern(events = listOf(
            SeqEvent(0, open, 100, 60), SeqEvent(0, closed, 101, 60),
            SeqEvent(0, pedal, 102, 60), SeqEvent(0, kick, 103, 60),
            SeqEvent(120, open, 104, 60)
        ))
        val tracks = mapOf(open to SeqMidi.Track(1, 1), closed to SeqMidi.Track(1, 2), pedal to SeqMidi.Track(1, 3))
        fun ByteArray.hasNoteOn(address: SeqAddress, velocity: Int): Boolean =
            asList().windowed(3).any {
                it == listOf((0x90 or address.bank).toByte(), (36 + address.pad).toByte(), velocity.toByte())
            }

        val standard = SeqMidi.encode(pattern)
        val sp404 = SeqMidi.encode(pattern, tracks)
        assertTrue(standard.hasNoteOn(kick, 103))
        assertTrue(standard.hasNoteOn(open, 100))
        assertFalse(sp404.hasNoteOn(kick, 103))
        assertFalse(sp404.hasNoteOn(open, 100))
        assertFalse(sp404.hasNoteOn(closed, 101))
        assertTrue(sp404.hasNoteOn(pedal, 102))
        assertTrue(sp404.hasNoteOn(open, 104))

        val withoutPedal = SeqMidi.encode(pattern, tracks - pedal)
        assertTrue(withoutPedal.hasNoteOn(closed, 101))
    }

    @Test
    fun sp404MidiEndsAnOpenHatWhenTheNextChokeGroupHitStarts() {
        val open = SeqAddress(0, 8)
        val closed = SeqAddress(0, 3)
        val pattern = SeqPattern(events = listOf(
            SeqEvent(0, open, 100, 240), SeqEvent(120, closed, 110, 60)
        ))
        val tracks = mapOf(open to SeqMidi.Track(1, 1), closed to SeqMidi.Track(1, 2))
        val offThenOn = byteArrayOf(120, 0x80.toByte(), 44, 0, 0, 0x90.toByte(), 39, 110).toList()

        assertTrue(SeqMidi.encode(pattern, tracks).asList().windowed(offThenOn.size).contains(offThenOn))
        assertFalse(SeqMidi.encode(pattern).asList().windowed(offThenOn.size).contains(offThenOn))
    }

    @Test
    fun substepMasksRetainSparseTripletAndFourWayVariants() {
        assertEquals(listOf(40, 80), SeqSubstep.values.single { it.label == "3 g" }.offsets())
        assertEquals(listOf(0, 30, 90), SeqSubstep.values.single { it.label == "4 l" }.offsets())
    }

    @Test
    fun binRoundTripsFourFourAndThreeFourAndRejectsInvalidEncode() {
        val kick = SeqAddress(0, 0)
        val snare = SeqAddress(1, 4)
        for (beats in listOf(3, 4)) {
            val pattern = SeqPattern(
                bpm = 120,
                beats = beats,
                bars = 2,
                loopStartBar = 0,
                loopBars = 2,
                events = listOf(
                    SeqEvent(0, kick, 112, 120, pitch = 0),
                    SeqEvent(beats * SEQ_TICKS_PER_BEAT + 240, snare, 96, 60, pitch = -3)
                )
            )
            val encoded = SeqPatternBin.encode(pattern)
            val decoded = SeqPatternBin.decode(encoded, bpm = 120)
            assertEquals(beats, decoded.beats)
            assertEquals(2, decoded.bars)
            assertEquals(2, decoded.events.size)
            assertEquals(0, decoded.events[0].pitch)
            assertEquals(0, decoded.events[0].nativeNote?.pitchCode)
            assertEquals(-3, decoded.events[1].pitch)
        }
        val fullLoop = SeqPattern(bars = 2, loopBars = 0, events = listOf(SeqEvent(0, kick, 100, 60)))
        val fullDecoded = SeqPatternBin.decode(SeqPatternBin.encode(fullLoop), bpm = 120)
        assertEquals(0, fullDecoded.loopBars)
        assertEquals(1, fullDecoded.events.size)
        val duplicate = SeqPattern(events = listOf(SeqEvent(0, kick, 100, 60), SeqEvent(0, kick, 100, 60)))
        assertThrows(IllegalArgumentException::class.java) { SeqPatternBin.encode(duplicate) }
    }

    @Test
    fun sp404MidiProfileChecksLengthAndTrackMutedFlag() {
        val kick = SeqAddress(0, 0)
        val badLen = SeqPattern(bars = 3, loopBars = 3, events = listOf(SeqEvent(0, kick, 100, 60)))
        assertThrows(IllegalArgumentException::class.java) {
            SeqMidi.encode(badLen, profile = SeqMidi.Profile.SP404)
        }
        val mutedTracks = mapOf(kick to SeqMidi.Track(0, 0, muted = true))
        val goodLen = SeqPattern(bars = 2, loopBars = 2, events = listOf(SeqEvent(0, kick, 100, 60)))
        assertFalse(SeqMidi.encode(goodLen, mutedTracks, SeqMidi.Profile.SP404).isEmpty())
    }

    @Test
    fun patternCropWithoutBarsDuplicateAndQuantizeWorkCleanly() {
        val kick = SeqAddress(0, 0)
        val p = SeqPattern(
            bars = 2,
            loopStartBar = 1,
            loopBars = 1,
            events = listOf(SeqEvent(12, kick, 100, 60), SeqEvent(SEQ_TICKS_PER_BEAT * 4 + 10, kick, 110, 60))
        )
        val cropped = p.cropped()
        assertEquals(1, cropped.bars)
        assertEquals(1, cropped.events.size)
        assertEquals(10, cropped.events.single().tick)

        val duplicated = cropped.duplicated()
        assertNotNull(duplicated)
        assertEquals(2, duplicated!!.bars)
        assertEquals(2, duplicated.events.size)

        val quantized = cropped.quantized(setOf(kick), 0, cropped.lengthTicks, SeqQuantize.GRID_16, 100)
        assertEquals(0, quantized.events.single().tick)
    }

    @Test
    fun midiInputParserDecodesSp404ChannelsNotesRunningStatusAndSkipsSysEx() {
        val hits = mutableListOf<Triple<SeqAddress, Int, Long>>()
        val parser = com.dedanche.sp404companion.core.seq.SeqMidiInputParser(onNoteOn = { addr, vel, ts ->
            hits += Triple(addr, vel, ts)
        })
        val stream = byteArrayOf(
            // SysEx to skip:
            0xF0.toByte(), 0x41, 0x10, 0x00, 0xF7.toByte(),
            // Note On ch 0 (Bank A), note 36 (pad 0), vel 100:
            0x90.toByte(), 36, 100,
            // Real-time clock interleaved during running status:
            0xF8.toByte(),
            // Running status Note On ch 0, note 51 (pad 15), vel 80:
            51, 80,
            // Running status Note On velocity 0 (Note Off -> ignored):
            36, 0,
            // Out-of-range note 52 on ch 0 -> ignored:
            52, 90,
            // Note On ch 9 (Bank J), note 40 (pad 4), vel 127:
            0x99.toByte(), 40, 127,
            // Channel 10 (out of 0..9) -> ignored:
            0x9A.toByte(), 36, 100
        )
        parser.feed(stream, 0, stream.size, 12345L)
        assertEquals(
            listOf(
                Triple(SeqAddress(0, 0), 100, 12345L),
                Triple(SeqAddress(0, 15), 80, 12345L),
                Triple(SeqAddress(9, 4), 127, 12345L)
            ),
            hits
        )
    }
}
