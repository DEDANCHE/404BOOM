package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import kotlin.math.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class AudioEngineRegressionTest {
    private fun rms(pcm: ShortArray, from: Int = 0, until: Int = pcm.size): Double =
        sqrt((from until until).sumOf { pcm[it].toDouble().pow(2) } / (until - from)) / 32768

    @Test fun hybridBassAndHatFamiliesAreIndependent() {
        for (genre in HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }) {
            val kit = HybridKitGenerator.generateRandomHybridKit(genre, random = Random(404), activePadIndices = emptySet())
            assertEquals(ChokeGroups.BASS, kit[0].muteGroup)
            assertEquals(ChokeGroups.BASS, kit[1].muteGroup)
            for (hat in 4..6) assertEquals(ChokeGroups.HATS, kit[hat].muteGroup)
        }
    }

    @Test fun engineGroovesResolveKickAndSnareRoles() {
        val stock = AsciiGrooveSequencer.patternForPreset(GroovePreset.FOUR_FLOOR)!!
        for (tab in 2..5) {
            val mapped = AsciiGrooveSequencer.forEngineLayout(stock, tab)
            assertEquals(setOf(0, 4), mapped.steps[0].toSet())
            assertTrue(mapped.steps[4].contains(2))
            assertEquals(mapped.steps[0].distinct(), mapped.steps[0])
        }
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 0))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 6))
    }

    @Test fun dpcmTailFollowsAmplitudeEnvelope() {
        val patch = ChipDrumPatch(DrumVoice.KICK, 55f, 30f, waveform = ChipWaveform.DPCM_1BIT,
            drive = 0f, nonLinearDac = false, toneHz = 18000f, tickRateHz = 0f, transientPunch = 0f)
        val pcm = ChipDrumSynth.render(patch)
        val early = rms(pcm, 2400, 4800)
        val late = rms(pcm, 6240, 8640)
        assertTrue("DPCM residual $late vs $early", late < early * .35 && late < .01)
    }

    @Test fun noiseColorChangesAllThreeIntendedVaVoices() {
        for (voice in listOf(DrumVoice.SNARE, DrumVoice.CLAP, DrumVoice.SHAKER)) {
            val patch = DrumPatch.default(voice).copy(noiseColorQ = 0f)
            assertFalse("$voice ignores color", DrumSynth.render(patch).contentEquals(DrumSynth.render(patch.copy(noiseColorQ = 3f))))
        }
    }

    @Test fun padGainRemainsLinearAfterFinalNormalization() {
        val patch = DrumPatch.default(DrumVoice.KICK)
        fun shape(gain: Float): ShortArray {
            val p = patch.copy(level = gain)
            return KitShaper.shapeKit(listOf(KitPad(0, "gain", ShortArray(0), drumPatch = p)), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 1)[0].pcm
        }
        assertEquals(4.0, rms(shape(.8f)) / rms(shape(.2f)), .02)
        assertTrue(shape(0f).all { it == 0.toShort() })
    }

    @Test fun grainHatFiltersCloudAndParallelBypass() {
        val patch = PdGrainDrumPatch(DrumVoice.PERC, 200f, 80f, grainMix = 1f, grainJitterHz = 3000f,
            grainParallelBypass = 1f, grainCenterHz = 1000f, grainDensityHz = 400f, drive = 0f)
        fun lowEnergy(pcm: ShortArray): Double {
            val filter = BiquadFilter(1000.0, 48000)
            return pcm.sumOf { val x = filter.process(it / 32768.0); x * x } / pcm.size
        }
        val full = lowEnergy(PdGrainDrumSynth.render(patch))
        val hat = lowEnergy(PdGrainDrumSynth.render(patch.copy(voice = DrumVoice.CLOSED_HAT)))
        assertTrue("Hat low-frequency cloud leaks: $hat / $full", hat < full * .20)
    }

    @Test fun freezeTailAndArticulationsAreAudiblyDifferent() {
        val p = PdGrainDrumPatch(DrumVoice.PERC, 200f, 80f, grainMix = .8f, grainDecayMs = 200f)
        assertTrue(PdGrainDrumSynth.render(p.copy(grainFreeze = true)).size > PdGrainDrumSynth.render(p).size * 2)
        val hat = DrumPatch.default(DrumVoice.CLOSED_HAT)
        val standard = DrumSynth.render(hat)
        val pedal = DrumSynth.render(hat.copy(articulation = VoiceArticulation.PEDAL))
        assertFalse(standard.contentEquals(pedal))
        val noise = ChipDrumPatch(DrumVoice.CLOSED_HAT, 500f, 50f, waveform = ChipWaveform.LFSR_15BIT)
        assertFalse(ChipDrumSynth.render(noise).contentEquals(ChipDrumSynth.render(noise.copy(waveform = ChipWaveform.LFSR_7BIT))))
    }

    @Test fun finalSafetyAndDecimationRejectOutOfBandEnergy() {
        fun tone(frequency: Double, type: AntiAliasFilter): Double {
            val chain = PostChainProcessor(0.0, DriveCharacter.CLEAN, VintageMode.CLEAN_16BIT, type, 48000, 2)
            var energy = 0.0
            var count = 0
            for (i in 0 until 20000) {
                if (chain.step(i, .1 * sin(2 * PI * frequency * i / 96000))) {
                    if (i > 4000) { energy += chain.outputSample.pow(2); count++ }
                }
            }
            return sqrt(energy / count)
        }
        for (type in AntiAliasFilter.entries) {
            val rejection = 20 * log10(tone(38000.0, type) / tone(10000.0, type))
            assertTrue("$type alias rejection $rejection dB", rejection < -55)
        }
    }

    @Test fun livePatchEncodingAndAcidConfigurationRemainValid() {
        val p = Sub808Synth.randomPatch(Sub808Genre.ACID_303, 36, Random(44))
        assertTrue(p.ladderFilter)
        assertEquals(Sub808Genre.ACID_303, p.genre)
        assertEquals(40, p.liveValues().size)
        assertTrue(p.liveValues().all { it.isFinite() })
        assertEquals(200f, p.copy(tempoBpm = 900f).validated().tempoBpm, 0f)
    }

    @Test fun parallel808RenderingPreservesExactSeededOutput() {
        val indices = setOf(0, 1, 12, 15)
        val kit = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.FOOTWORK_JUKE, random = Random(44), activePadIndices = indices)
        for (pad in kit) {
            if (pad.padIndex in indices) assertArrayEquals(Sub808Synth.render(requireNotNull(pad.sub808Patch)), pad.pcm)
            else assertEquals(0, pad.pcm.size)
        }
    }

    @Test fun hardVelocityPreservesCachedAudioInsteadOfRenderingAgain() {
        val cached = ShortArray(4800) { if (it % 2 == 0) 1000 else -1000 }
        val pad = KitPad(0, "cached", cached, drumPatch = DrumPatch.default(DrumVoice.KICK))
        val output = KitShaper.shapeKit(listOf(pad), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 1)[0].pcm
        assertEquals(cached.size, output.size)
        for (i in 1 until output.size) assertTrue("Cached waveform was replaced", output[i].toInt() * output[i-1].toInt() < 0)
    }
    @Test fun cachedDriveConstantsPreserveReferenceTransferCurve() {
        for (character in DriveCharacter.entries) for (drive in listOf(0.0, .1, .5, 1.0)) {
            val processor = FixedDriveSaturator(drive, character)
            for (i in -200..200) {
                val input = i / 100.0
                assertEquals(SynthAudioCommon.saturate(input, drive, character), processor.process(input), 1e-15)
            }
        }
    }
}
