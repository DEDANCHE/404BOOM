package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqMidi
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
