package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class SynthesisReviewFixesTest {
    @Test fun membraneReferenceRadialCouplingPreservesModePolarityAcrossANode() {
        val mode = 3
        val node = 1.0 / 2.295
        val inside = MembraneVoiceRenderer.radialModeCoupling(mode, node - 0.04, rim = false)
        val outside = MembraneVoiceRenderer.radialModeCoupling(mode, node + 0.04, rim = false)
        assertTrue("Expected positive coupling inside the radial node, got $inside", inside > 0.0)
        assertTrue("Expected negative coupling outside the radial node, got $outside", outside < 0.0)
    }

    @Test fun oversamplingPreservesExistingEchoTimeAndPhaserFrequency() {
        for (factor in listOf(1, 2, 4)) {
            val pole = poleAtRenderRate(.45, factor)
            assertEquals("Echo response after one reference-rate step", .45, pole.pow(factor), 1e-12)
            for (reference in listOf(.35, .61, .87)) {
                val coefficient = allPassAtRenderRate(reference, factor)
                val hz = atan((1 - reference) / (1 + reference)) * 48000 / PI
                val w = 2 * PI * hz / (48000 * factor)
                val numeratorPhase = atan2(-sin(w), cos(w) - coefficient)
                val denominatorPhase = atan2(coefficient * sin(w), 1 - coefficient * cos(w))
                assertEquals("Phaser corner shifted", -PI / 2, numeratorPhase - denominatorPhase, 1e-10)
            }
        }
    }

    @Test fun additiveValidatedFormantAndNoiseBoundariesRender() {
        for (noiseHz in listOf(200f, 12000f, 14000f)) {
            for (formant in listOf(0f, .2f, 1f)) {
                val patch = AdditiveDrumPatch(DrumVoice.PERC, 200f, 40f,
                    formantDepth = formant, noiseHpHz = noiseHz).validated()
                val pcm = AdditiveDrumSynth.render(patch)
                assertTrue(pcm.isNotEmpty())
                assertEquals(0, pcm.last().toInt())
            }
        }
    }

    @Test fun chipRandomArpeggioHonorsDividerAndSeed() {
        val patch = ChipDrumPatch(DrumVoice.PERC, 440f, 150f,
            arpMode = 2, arpSemitones = intArrayOf(0, 4, 7, 12), tickRateHz = 60f)
        val fast = ChipDrumSynth.render(patch.copy(arpTickDiv = 1))
        val slow = ChipDrumSynth.render(patch.copy(arpTickDiv = 4))
        assertFalse(fast.contentEquals(slow))
        assertArrayEquals(slow, ChipDrumSynth.render(patch.copy(arpTickDiv = 4)))
    }

    @Test fun newerRenderersCancelInsideTheirSampleLoops() {
        val renderers: List<(() -> Unit) -> ShortArray> = listOf(
            { cancel -> MembraneDrumSynth.renderPad(MembraneDrumPatch(), checkCancelled = cancel) },
            { cancel -> AfricanPercSynth.renderPad(AfricanPercPatch(), checkCancelled = cancel) },
            { cancel -> AsianPercSynth.renderPad(AsianPercPatch(), checkCancelled = cancel) }
        )
        for (render in renderers) {
            var checkpoints = 0
            try {
                render { if (++checkpoints == 2) throw CancellationException("test cancellation") }
                fail("Renderer ignored cancellation")
            } catch (_: CancellationException) { assertEquals(2, checkpoints) }
        }
    }

    @Test fun kitGenerationDoesNotNormalizeBeforeFinalShaping() {
        val active = setOf(0)
        val pads = listOf(
            AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.CRYSTAL_GLASS, random = Random(404), activePadIndices = active)[0],
            HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, random = Random(404), activePadIndices = active)[0],
        )
        for (pad in pads) {
            val add = pad.additivePatch
            val perc = pad.percPatch
            val reference = when {
                add != null -> AdditiveDrumSynth.render(add)
                perc != null -> HandPercSynth.render(perc)
                else -> error("Unexpected patch type")
            }
            assertArrayEquals("Premature normalization: ${pad.name}", reference, pad.pcm)
        }
    }

    @Test fun zeroLevelIsSilentInEveryNewerRenderer() {
        val outputs = listOf(
            MembraneDrumSynth.renderPad(MembraneDrumPatch(level = 0f)),
            AfricanPercSynth.renderPad(AfricanPercPatch(level = 0f)),
            AsianPercSynth.renderPad(AsianPercPatch(level = 0f)),
            HandPercSynth.render(HandPercPatch(level = 0f)),
        )
        for (pcm in outputs) assertTrue("Zero level produced audio", pcm.all { it.toInt() == 0 })
    }
}
