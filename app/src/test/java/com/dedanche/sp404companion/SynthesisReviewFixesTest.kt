package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class SynthesisReviewFixesTest {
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

    private fun amplitude(pcm: ShortArray, hz: Double, start: Int, end: Int): Double {
        var real = 0.0
        var imaginary = 0.0
        for (i in start until minOf(end, pcm.size)) {
            val phase = 2 * PI * hz * i / 48000
            real += pcm[i] * cos(phase)
            imaginary += pcm[i] * sin(phase)
        }
        return 2 * hypot(real, imaginary) / (minOf(end, pcm.size) - start)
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

    @Test fun hybridMetadataOnlyNeverRendersAudioAndKeepsPatchOrder() {
        for (genre in HybridKitGenre.entries.filter { it != HybridKitGenre.ANY }) {
            val kit = HybridKitGenerator.generateRandomHybridKit(genre, random = Random(404), activePadIndices = emptySet())
            assertEquals(16, kit.size)
            assertTrue("$genre rendered unrequested PCM", kit.all { it.pcm.isEmpty() })
            assertEquals((0..15).toList(), kit.map { it.padIndex })
        }
        val genre = HybridKitGenre.AFRO_WORLD_HYBRID
        val metadata = HybridKitGenerator.generateRandomHybridKit(genre, random = Random(404), activePadIndices = emptySet())
        val partial = HybridKitGenerator.generateRandomHybridKit(genre, random = Random(404), activePadIndices = setOf(14))
        assertTrue(partial[14].pcm.isNotEmpty())
        assertTrue(partial.filterIndexed { i, _ -> i != 14 }.all { it.pcm.isEmpty() })
        for (i in partial.indices) assertEquals(metadata[i], partial[i].copy(pcm = ShortArray(0)))
    }

    @Test fun chipRandomArpeggioHonorsDividerAndSeed() {
        val patch = ChipDrumPatch(DrumVoice.PERC, 440f, 150f,
            arpMode = 2, arpSemitones = intArrayOf(0, 4, 7, 12), tickRateHz = 60f)
        val fast = ChipDrumSynth.render(patch.copy(arpTickDiv = 1))
        val slow = ChipDrumSynth.render(patch.copy(arpTickDiv = 4))
        assertFalse(fast.contentEquals(slow))
        assertArrayEquals(slow, ChipDrumSynth.render(patch.copy(arpTickDiv = 4)))
    }

    @Test fun brassAndPluckPreserveNinthChordTone() {
        val ninthHz = Sub808Synth.midiToHz(62)
        val brass = BrassHornPatch(rootMidi = 48, isChordStab = true, chordQuality = ChordQuality.MIN7,
            sectionDetuneCents = 0f, decayMs = 250f, scoopSemis = 0f, drive = 0f, level = .1f)
        val pluck = SuperPluckPatch(rootMidi = 48, isChord = true, chordQuality = ChordQuality.MIN7,
            unisonVoices = 1, detuneCents = 0f, decayMs = 250f, subMix = 0f, echoMix = 0f,
            filterStartHz = 14000f, filterEndHz = 4500f, drive = 0f, level = .1f)
        for ((seventh, ninth) in listOf(
            BrassHornSynth.renderPad(brass) to BrassHornSynth.renderPad(brass.copy(chordQuality = ChordQuality.MIN9)),
            SuperPluckSynth.renderPad(pluck) to SuperPluckSynth.renderPad(pluck.copy(chordQuality = ChordQuality.MIN9))
        )) {
            assertFalse(seventh.contentEquals(ninth))
            val before = amplitude(seventh, ninthHz, 1440, 8640)
            val after = amplitude(ninth, ninthHz, 1440, 8640)
            assertTrue("Ninth tone missing: $before -> $after", after > before * 1.5)
        }
    }

    @Test fun clubOrganProducesActualSubOctave() {
        val patch = ClubStabPatch(rootMidi = 57, quality = ChordQuality.MIN7, organMix = 1f,
            pianoHammer = 0f, detuneCents = 0f, cutoffHz = 14000f, resonanceQ = .707f,
            decayMs = 350f, slapEchoMix = 0f, drive = 0f, level = .1f)
        val pcm = ClubStabSynth.renderPad(patch)
        val sub = amplitude(pcm, 110.0, 960, 7680)
        val root = amplitude(pcm, 220.0, 960, 7680)
        assertTrue("Expected a real 110 Hz drawbar: sub=$sub root=$root", sub > root * .25 && sub > 32)
    }

    @Test fun chordPitchSweepDoesNotCreateHighFrequencyCacheSwitching() {
        val patch = ChordStabPatch(rootMidi = 48, quality = ChordQuality.MIN7,
            timbre = PolyStackTimbre.M1_HOUSE_ORGAN, decayMs = 1000f,
            pitchSweepSemi = 24f, pitchDecayMs = 300f, unisonDetuneCents = 0f,
            noiseMix = 0f, drive = 0f, chorusMix = 0f, tapeEchoMix = 0f,
            wowFlutter = 0f, filterEnvSemi = 0f, cutoffHz = 14000f,
            transientPunch = 0f, level = .3f)
        val pcm = ChordStabSynth.render(patch)
        val highPass = Array(4) { BiquadFilter(8000.0, 48000, highPass = true) }
        var high = 0.0
        var total = 0.0
        for (i in pcm.indices) {
            val x = pcm[i] / 32768.0
            var y = x
            for (filter in highPass) y = filter.process(y)
            if (i in 16800 until 31200) { high += y*y; total += x*x }
        }
        val ratio = sqrt(high / total)
        assertTrue("Pitch-cache switching energy: $ratio", ratio < .002)
    }

    @Test fun breakbeatDcCorrectionPreservesKickFundamental() {
        val patch = BreakbeatPatch(voice = DrumVoice.KICK, carrierHz = 55f, decayMs = 200f,
            roomMix = 0f, busMode = BreakbeatBusMode.RAW_ROOM, drive = 0f,
            cutoffHz = 14000f, vintageMode = VintageMode.CLEAN_16BIT,
            filter = AntiAliasFilter.BUTTERWORTH_IIR, level = 1f)
        val pcm = BreakbeatKitSynth.render(patch)
        val fundamental = amplitude(pcm, 55.0, 4800, 14400) / 32768
        assertTrue("DC correction removed kick weight: $fundamental", fundamental > .22)
    }

    @Test fun newerRenderersCancelInsideTheirSampleLoops() {
        val renderers: List<(() -> Unit) -> ShortArray> = listOf(
            { cancel -> MembraneDrumSynth.renderPad(MembraneDrumPatch(), checkCancelled = cancel) },
            { cancel -> BrassHornSynth.renderPad(BrassHornPatch(), checkCancelled = cancel) },
            { cancel -> SuperPluckSynth.renderPad(SuperPluckPatch(), checkCancelled = cancel) },
            { cancel -> ClubStabSynth.renderPad(ClubStabPatch(), checkCancelled = cancel) },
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
            ChordStabSynth.generateRandomChordKit(ChordStabGenre.DUB_TECHNO, random = Random(404), activePadIndices = active)[0],
            HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, random = Random(404), activePadIndices = active)[0],
            BreakbeatKitSynth.generateRandomBreakbeatKit(BreakbeatGenre.SOUL_BREAK_70S, random = Random(404), activePadIndices = active)[0],
            DubSirenSynth.generateRandomSfxKit(DubSirenGenre.ROOTS_DUB_SIREN, random = Random(404), activePadIndices = active)[0],
            CircuitBentSynth.generateRandomBentKit(CircuitBentGenre.DATA_CORRUPTION, random = Random(404), activePadIndices = active)[0]
        )
        for (pad in pads) {
            val reference = when {
                pad.additivePatch != null -> AdditiveDrumSynth.render(pad.additivePatch)
                pad.chordPatch != null -> ChordStabSynth.render(pad.chordPatch)
                pad.percPatch != null -> HandPercSynth.render(pad.percPatch)
                pad.breakbeatPatch != null -> BreakbeatKitSynth.render(pad.breakbeatPatch)
                pad.sfxPatch != null -> DubSirenSynth.render(pad.sfxPatch)
                else -> CircuitBentSynth.render(requireNotNull(pad.bentPatch))
            }
            assertArrayEquals("Premature normalization: ${pad.name}", reference, pad.pcm)
        }
    }

    @Test fun zeroLevelIsSilentInEveryNewerRenderer() {
        val outputs = listOf(
            MembraneDrumSynth.renderPad(MembraneDrumPatch(level = 0f)),
            BrassHornSynth.renderPad(BrassHornPatch(level = 0f)),
            SuperPluckSynth.renderPad(SuperPluckPatch(level = 0f)),
            ClubStabSynth.renderPad(ClubStabPatch(level = 0f)),
            AfricanPercSynth.renderPad(AfricanPercPatch(level = 0f)),
            AsianPercSynth.renderPad(AsianPercPatch(level = 0f)),
            HandPercSynth.render(HandPercPatch(level = 0f)),
            BreakbeatKitSynth.render(BreakbeatPatch(level = 0f)),
            DubSirenSynth.render(DubSirenPatch(level = 0f)),
            CircuitBentSynth.render(CircuitBentPatch(level = 0f))
        )
        for (pcm in outputs) assertTrue("Zero level produced audio", pcm.all { it.toInt() == 0 })
    }
}
