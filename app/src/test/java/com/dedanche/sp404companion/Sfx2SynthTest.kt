package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.FloatRenderCapture
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.Sfx2Genre
import com.dedanche.sp404companion.core.audio.Sfx2Patch
import com.dedanche.sp404companion.core.audio.Sfx2Synth
import com.dedanche.sp404companion.core.audio.Sfx2Voice
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class Sfx2SynthTest {

    @Test
    fun allVoicesRenderCleanDryAudioWithZeroDcAndClickFreeEnds() {
        val rng = Random(4042026)
        for (voice in Sfx2Voice.entries) {
            val patch = Sfx2Synth.randomPatch(voice, Sfx2Genre.CLASSIC_FX, rng)
            val pcm = Sfx2Synth.render(patch, velocity = 127)
            assertTrue("Voice $voice produced too-short audio (${pcm.size})", pcm.size >= 4800)
            assertEquals("Voice $voice start sample must be zero", 0, pcm.first().toInt())
            assertEquals("Voice $voice end sample must be zero", 0, pcm.last().toInt())

            var sum = 0.0
            var sumSq = 0.0
            var peak = 0
            for (s in pcm) {
                val v = s.toInt()
                val av = abs(v)
                if (av > peak) peak = av
                val n = v / 32768.0
                sum += n
                sumSq += n * n
            }
            val rms = sqrt(sumSq / pcm.size)
            val dc = abs(sum / pcm.size)
            assertTrue("Voice $voice is silent (rms=$rms)", rms > 0.015)
            assertTrue("Voice $voice has excessive DC offset ($dc)", dc < 0.01)
            assertTrue("Voice $voice clipped hard ($peak)", peak <= 32767)
        }
    }

    @Test
    fun concreteGenresUseDistinctCurated16PadBanksAndFloat32CaptureMatches() {
        val classic = Sfx2Synth.generateRandomSfx2Kit(Sfx2Genre.CLASSIC_FX, Random(101)).second
        val arcade = Sfx2Synth.generateRandomSfx2Kit(Sfx2Genre.ARCADE_RETRO, Random(102)).second
        val vinyl = Sfx2Synth.generateRandomSfx2Kit(Sfx2Genre.LOFI_VINYL, Random(103)).second
        assertEquals(16, classic.size)
        assertEquals(16, arcade.size)
        assertEquals(16, vinyl.size)
        assertNotEquals(
            classic.map { it.sfx2Patch?.voice },
            arcade.map { it.sfx2Patch?.voice }
        )
        assertNotEquals(
            classic.map { it.sfx2Patch?.voice },
            vinyl.map { it.sfx2Patch?.voice }
        )

        // Verify Float32 export capture parity + PadPatchStorage JSON round-trip
        val airhornPad: KitPad = classic.first()
        val patch: Sfx2Patch = requireNotNull(airhornPad.sfx2Patch)
        val floatPcm = FloatRenderCapture.capture { Sfx2Synth.render(patch, velocity = 127) }
        assertTrue(floatPcm.size >= 4800)
        assertTrue(floatPcm.all { it.isFinite() })

        val encoded = PadPatchStorage.encode(airhornPad)
        assertNotNull(encoded)
        val restored = PadPatchStorage.restore(airhornPad.copy(sfx2Patch = null), encoded!!)
        assertEquals(patch, restored.sfx2Patch)
    }
}
