package com.dedanche.sp404companion

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.NativeAudio
import com.dedanche.sp404companion.core.audio.StreamingPadPreview
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativePreviewInstrumentedTest {
    @Test
    fun jniAcceptsStereoLongerThanTheFormerPreviewLimit() {
        val engine = NativeAudio.create()
        assertNotEquals(0L, engine)
        try {
            val pcm = ShortArray(DrumSynth.SAMPLE_RATE * 31 * 2)
            pcm[pcm.lastIndex] = 16000
            val id = NativeAudio.load(engine, pcm, 0, true)
            assertNotEquals(0L, id)
            NativeAudio.retire(engine, id)
            assertEquals(0L, NativeAudio.load(engine, ShortArray(3), 0, true))
        } finally {
            NativeAudio.destroy(engine)
        }
    }

    @Test
    fun stereoStreamingDrainsTheEntireClip() {
        runBlocking {
            withTimeout(7_000L) {
                val sampleRate = DrumSynth.SAMPLE_RATE
                val pcm = ShortArray(sampleRate / 4 * 2)
                StreamingPadPreview.play(pcm, sampleRate, 2, 0f, null)
            }
        }
    }
}
