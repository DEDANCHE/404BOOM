package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.AntiAliasFilter
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.PostChainProcessor
import com.dedanche.sp404companion.core.audio.VintageMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageNoiseRegressionTest {
    @Test fun vintage12BitSuppressesFoldbackAt48And96k() {
        for (rate in listOf(48_000, 96_000)) {
            val modern = render(rate, VintageMode.CLEAN_16BIT, 18_000.0)
            val vintage = render(rate, VintageMode.VINTAGE_12BIT, 18_000.0)
            // 18 kHz folds to 8.04 kHz when sampled at the 26.04 kHz hardware clock.
            val alias = toneAmplitude(vintage, rate, 8040.0)
            assertTrue("Unexpected 12-bit foldback at $rate Hz: $alias", alias < 0.008)
            assertTrue(toneAmplitude(vintage, rate, 18_000.0) < toneAmplitude(modern, rate, 18_000.0) * 0.5)
        }
    }

    @Test fun bothVintageModesKeepTheirCharacterAndRenderSilenceExactly() {
        val rate = 48_000
        val modern = render(rate, VintageMode.CLEAN_16BIT, 1200.0)
        for (mode in listOf(VintageMode.LOFI_8BIT, VintageMode.VINTAGE_12BIT)) {
            val colored = render(rate, mode, 1200.0)
            val level = toneAmplitude(colored, rate, 1200.0)
            assertTrue("$mode filtered out the body: $level", level > 0.25)
            assertTrue("$mode bypassed its DAC", !colored.contentEquals(modern))
            assertTrue("$mode generated noise from silence", render(rate, mode, 0.0).all { it == 0.0 })
        }
    }

    @Test fun tonalFilterRemovesDacImagesWhileKeepingTheDryHighBand() {
        val rate = 96_000
        val mode = VintageMode.VINTAGE_12BIT
        val raw = render(rate, mode, 18_000.0)
        val tonal = render(rate, mode, 18_000.0, tonalBand = true)
        assertTrue(toneAmplitude(tonal, rate, 8040.0) < toneAmplitude(raw, rate, 8040.0) * 0.25)
        assertTrue(toneAmplitude(tonal, rate, 18_000.0) > 0.40)
    }

    private fun render(rate: Int, mode: VintageMode, hz: Double, tonalBand: Boolean = false): DoubleArray {
        val oversample = 2
        val chain = PostChainProcessor(
            0.0, DriveCharacter.CLEAN, mode, AntiAliasFilter.BUTTERWORTH_IIR, rate, oversample
        )
        if (tonalBand) chain.limitVintageColorToTonalBand()
        val pcm = DoubleArray(rate / 5)
        for (tick in 0 until pcm.size * oversample) {
            val sample = 0.5 * sin(2 * PI * hz * tick / (rate * oversample))
            if (chain.step(tick, sample)) pcm[tick / oversample] = chain.outputSample
        }
        return pcm
    }

    private fun toneAmplitude(pcm: DoubleArray, rate: Int, hz: Double): Double {
        var real = 0.0
        var imaginary = 0.0
        val start = pcm.size / 2
        for (frame in start until pcm.size) {
            val phase = 2 * PI * hz * frame / rate
            real += pcm[frame] * cos(phase)
            imaginary += pcm[frame] * sin(phase)
        }
        return 2 * hypot(real, imaginary) / (pcm.size - start)
    }
}
