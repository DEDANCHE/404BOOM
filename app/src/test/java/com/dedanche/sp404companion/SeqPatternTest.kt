package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqEvent
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqQuantize
import com.dedanche.sp404companion.core.seq.SeqSubstep
import org.junit.Assert.assertEquals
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
    fun substepMasksRetainSparseTripletAndFourWayVariants() {
        assertEquals(listOf(40, 80), SeqSubstep.values.single { it.label == "3 g" }.offsets())
        assertEquals(listOf(0, 30, 90), SeqSubstep.values.single { it.label == "4 l" }.offsets())
    }
}
