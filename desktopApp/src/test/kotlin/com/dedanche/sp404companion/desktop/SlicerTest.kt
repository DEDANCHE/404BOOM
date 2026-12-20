package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test

class SlicerTest {
    private val source = DecodedAudio(ShortArray(9600) { ((it % 77 - 38) * 500).toShort() },
        2, 48000, 4800, 100, floatArrayOf())

    @Test fun customTrimAndCueRenderIdenticallyWithoutChangingSource() {
        val original = source.pcmData.clone()
        val bank = SampleSlicer.sliceIntoPads(source, "kit", markers = listOf(128, 2000, 4700), chokeGroup = 4)
        val cue = SampleSlicer.sliceIntoPads(source, "cue", markers = listOf(2000, 4700)).single()
        assertEquals(listOf(1872, 2700), bank.map { it.pcm.size })
        assertEquals(4, bank[1].muteGroup)
        assertEquals(5400, cue.stereoPcm!!.size)
        assertTrue(cue.stereoPcm!!.any { it.toInt() != 0 })
        assertArrayEquals(cue.stereoPcm, bank[1].stereoPcm)
        assertArrayEquals(original, source.pcmData)
    }

    @Test fun rejectUnorderedOutOfBoundsAndOverfullBanks() {
        for (marks in listOf(listOf(0, 63), listOf(600, 300), listOf(-1, 200), listOf(0, 4801),
                (0..17).map { it * 100 }, emptyList())) {
            assertThrows(IllegalArgumentException::class.java) {
                SampleSlicer.sliceIntoPads(source, "kit", markers = marks)
            }
        }
    }

    @Test fun gridMatchesLegacyRendererForSixteenPads() {
        val spans = SampleSlicer.detectBoundaries(source, ChopMode.EQUAL_16)
        val manual = SampleSlicer.sliceIntoPads(source, "kit", markers = spans.map { it.first } + spans.last().second)
        val legacy = SampleSlicer.sliceIntoPads(source, "kit", ChopMode.EQUAL_16)
        assertEquals(16, manual.size)
        manual.forEachIndexed { index, pad -> assertArrayEquals(legacy[index].pcm, pad.pcm) }
    }
}
