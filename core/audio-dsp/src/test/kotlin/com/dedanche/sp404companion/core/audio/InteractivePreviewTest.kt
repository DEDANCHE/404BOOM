package com.dedanche.sp404companion.core.audio

import org.junit.Assert.*
import org.junit.Test

class InteractivePreviewTest {
    @Test fun previewCacheKeepsRatePathsAndBufferOwnershipSeparate() {
        val key = KitPad(1, "TOM", ShortArray(0), hybridPatch = HybridDrumPatch(voice = DrumVoice.TOM))
        val interactive = key.copy(pcm = shortArrayOf(123,456))
        val hd = key.copy(pcm = shortArrayOf(111,222))
        val cache = KitPreviewCache()
        cache.put(key, interactive, interactive = true)
        assertNull(cache.get(key))
        cache.put(key, hd)
        interactive.pcm.fill(0)
        hd.pcm.fill(0)
        assertArrayEquals(shortArrayOf(123,456),cache.get(key, interactive = true)!!.mono)
        assertArrayEquals(shortArrayOf(111,222),cache.get(key)!!.mono)
    }

    @Test fun repeatedInteractiveKitEditsCannotOverwriteCachedStrike() {
        val input = KitPad(1, "SNARE", ShortArray(0), hybridPatch = HybridDrumPatch(voice = DrumVoice.SNARE))
        fun preview() = KitShaper.shapeKit(listOf(input), KitDynamicsMode.HARD_127,
            TailLimitMode.FULL, 404, previewStandardRate = true).single().pcm
        val first = preview()
        val saved = first.copyOf()
        assertTrue(first.any { it.toInt() != 0 })
        first.fill(0)
        assertArrayEquals(saved, preview())
    }
}
