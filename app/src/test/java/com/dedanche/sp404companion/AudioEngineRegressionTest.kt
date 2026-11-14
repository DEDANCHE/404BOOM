package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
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
        for (tab in 2..6) {
            val mapped = AsciiGrooveSequencer.forEngineLayout(stock, tab)
            assertEquals(setOf(0, 4), mapped.steps[0].toSet())
            assertTrue(mapped.steps[4].contains(2))
            assertEquals(mapped.steps[0].distinct(), mapped.steps[0])
        }
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 0))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 7))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 8))
        val chordGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 7,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            chordGenre = ChordStabGenre.DUB_TECHNO,
            hybridGenre = HybridKitGenre.ANY
        )
        assertEquals("DUB CRD", chordGroove.name)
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

    @Test fun articulationsAndChipNoiseAreAudiblyDifferent() {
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
        val logPatch = Sub808Synth.randomPatch(Sub808Genre.AMAPIANO_LOG, 36, Random(7)).liveValues()
        assertEquals(LiveBassTexture.AMAPIANO_LOG.code, logPatch[35], 0f)
        assertTrue(logPatch[39] in 0.18f..1.15f)
        val kit = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.TRAP_DRILL, random = Random(9), activePadIndices = emptySet())
        assertTrue(kit.all { it.muteGroup == ChokeGroups.BASS })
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

    @Test fun additiveEngineRespectsStretchSpectralModesAndLowDc() {
        val base = AdditiveDrumPatch(
            voice = DrumVoice.COWBELL,
            fundamentalHz = 440f,
            decayMs = 240f,
            spectralMode = AdditiveSpectralMode.HARMONIC_ORGAN,
            partialCount = 16,
            harmonicStretch = 0f,
            spectralTilt = 0.7f,
            seed = 77
        ).validated()
        val harmonicPcm = AdditiveDrumSynth.render(base)
        val stretchedPcm = AdditiveDrumSynth.render(base.copy(spectralMode = AdditiveSpectralMode.METALLIC_INHARMONIC, harmonicStretch = 0.55f).validated())
        val combPcm = AdditiveDrumSynth.render(base.copy(spectralMode = AdditiveSpectralMode.COMB_PHASER, combRate = 4f, combDepth = 0.7f).validated())

        assertEquals(0, harmonicPcm.first().toInt())
        assertEquals(0, harmonicPcm.last().toInt())
        assertFalse(harmonicPcm.contentEquals(stretchedPcm))
        assertFalse(harmonicPcm.contentEquals(combPcm))

        val meanAbs = abs(harmonicPcm.sum().toDouble() / harmonicPcm.size)
        assertTrue("Expected near-zero DC offset, got $meanAbs", meanAbs < 32.0)
    }

    @Test fun westCoastVactrolLpgAndWavefolderTopologiesWork() {
        val base = com.dedanche.sp404companion.core.audio.WestCoastDrumPatch(
            voice = DrumVoice.TOM,
            carrierHz = 110f,
            decayMs = 240f,
            topology = com.dedanche.sp404companion.core.audio.WavefolderTopology.BUCHLA_259,
            lpgMode = com.dedanche.sp404companion.core.audio.LpgMode.COMBO,
            foldDrive = 3.2f,
            vactrolRingMs = 150f,
            seed = 99
        ).validated()
        val buchlaPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(base)
        val sergePcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(
            base.copy(topology = com.dedanche.sp404companion.core.audio.WavefolderTopology.SERGE_WAVEFOLD).validated()
        )
        val vcaPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(
            base.copy(lpgMode = com.dedanche.sp404companion.core.audio.LpgMode.VCA_ONLY).validated()
        )

        assertEquals(0, buchlaPcm.first().toInt())
        assertEquals(0, buchlaPcm.last().toInt())
        assertFalse(buchlaPcm.contentEquals(sergePcm))
        assertFalse(buchlaPcm.contentEquals(vcaPcm))

        val meanAbs = abs(buchlaPcm.sum().toDouble() / buchlaPcm.size)
        assertTrue("Expected near-zero DC offset, got $meanAbs", meanAbs < 32.0)
    }

    @Test fun westCoastAdaaChebyshevDcAndLpgModesRemainClean() {
        val wood = com.dedanche.sp404companion.core.audio.WestCoastDrumPatch(
            voice = DrumVoice.PERC,
            carrierHz = 320f,
            decayMs = 140f,
            topology = com.dedanche.sp404companion.core.audio.WavefolderTopology.CHEBYSHEV_WOOD,
            lpgMode = com.dedanche.sp404companion.core.audio.LpgMode.COMBO,
            foldDrive = 4.2f,
            foldSymmetry = 0.42f,
            symmetryModDepth = 0f,
            modRatio = 1.618f,
            modIndex = 2.4f,
            lpgResonance = 2.8f,
            seed = 314
        ).validated()
        val woodPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(wood)
        val woodDc = abs(woodPcm.sum().toDouble() / woodPcm.size)
        assertTrue("Expected zero-DC balanced Chebyshev wood folder, got $woodDc", woodDc < 40.0)

        val symModPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(
            wood.copy(symmetryModDepth = 0.75f).validated()
        )
        assertFalse(woodPcm.contentEquals(symModPcm))
        val symModDc = abs(symModPcm.sum().toDouble() / symModPcm.size)
        assertTrue("Expected low DC with dynamic symmetry modulation, got $symModDc", symModDc < 40.0)

        val filterOnlyPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(
            wood.copy(lpgMode = com.dedanche.sp404companion.core.audio.LpgMode.FILTER_ONLY).validated()
        )
        val vcaOnlyPcm = com.dedanche.sp404companion.core.audio.WestCoastDrumSynth.render(
            wood.copy(lpgMode = com.dedanche.sp404companion.core.audio.LpgMode.VCA_ONLY).validated()
        )
        assertFalse(woodPcm.contentEquals(filterOnlyPcm))
        assertFalse(filterOnlyPcm.contentEquals(vcaOnlyPcm))

        val clusterPcm = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 280f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.CLUSTER_STACK,
                combDepth = 0.55f,
                seed = 88
            ).validated()
        )
        val clusterDc = abs(clusterPcm.sum().toDouble() / clusterPcm.size)
        assertTrue(clusterPcm.isNotEmpty() && clusterDc < 32.0)
    }

    @Test fun chordStabTimbresEchoWowFlutterAndLowDc() {
        for (timbre in PolyStackTimbre.entries) {
            val pcm = ChordStabSynth.render(
                ChordStabPatch(
                    rootMidi = 60,
                    quality = ChordQuality.MIN9,
                    timbre = timbre,
                    decayMs = 240f,
                    chorusMix = 0.4f,
                    tapeEchoMix = 0.25f,
                    tapeEchoMs = 150f,
                    wowFlutter = 0.22f,
                    cutoffHz = 3600f,
                    seed = 77
                ).validated()
            )
            assertTrue("Chord timbre $timbre produced empty PCM", pcm.isNotEmpty())
            assertEquals(0, pcm.first().toInt())
            assertEquals(0, pcm.last().toInt())
            val dc = abs(pcm.sum().toDouble() / pcm.size)
            assertTrue("Chord timbre $timbre DC offset too high: $dc", dc < 64.0)
        }
        val dry = ChordStabSynth.render(
            ChordStabPatch(
                rootMidi = 57,
                quality = ChordQuality.MAJ7,
                timbre = PolyStackTimbre.JUNO_CHORUS_SAW,
                decayMs = 180f,
                chorusMix = 0f,
                tapeEchoMix = 0f,
                wowFlutter = 0f,
                seed = 101
            ).validated()
        )
        val wet = ChordStabSynth.render(
            ChordStabPatch(
                rootMidi = 57,
                quality = ChordQuality.MAJ7,
                timbre = PolyStackTimbre.JUNO_CHORUS_SAW,
                decayMs = 180f,
                chorusMix = 0.45f,
                tapeEchoMix = 0.45f,
                tapeEchoMs = 120f,
                wowFlutter = 0.45f,
                seed = 101
            ).validated()
        )
        assertFalse(dry.contentEquals(wet))
        assertTrue(wet.size > dry.size)
    }

    @Test fun addWstAndChordUpgradesRenderCleanly() {
        val addFormant0 = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 420f,
                decayMs = 180f,
                spectralMode = AdditiveSpectralMode.HARMONIC_ORGAN,
                formantCenter = 6f,
                formantDepth = 0f,
                pitchSweepSemi = 32f,
                seed = 19
            ).validated()
        )
        val addFormantHi = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 420f,
                decayMs = 180f,
                spectralMode = AdditiveSpectralMode.HARMONIC_ORGAN,
                formantCenter = 6f,
                formantDepth = 0.85f,
                pitchSweepSemi = 32f,
                seed = 19
            ).validated()
        )
        assertTrue(addFormant0.isNotEmpty() && addFormantHi.isNotEmpty())
        assertFalse(addFormant0.contentEquals(addFormantHi))

        val wstBase = WestCoastDrumPatch(
            voice = DrumVoice.KICK,
            carrierHz = 48f,
            decayMs = 240f,
            foldDrive = 3.2f,
            modIndex = 1.8f,
            seed = 29
        ).validated()
        val wstPcm = WestCoastDrumSynth.render(wstBase)
        val wstSubFb = WestCoastDrumSynth.render(wstBase.copy(subMix = 0.45f, modFeedback = 0.4f).validated())
        assertFalse(wstPcm.contentEquals(wstSubFb))
        assertTrue(rms(wstPcm) > 0.01 && rms(wstSubFb) > 0.01)

        val crdBase = ChordStabPatch(
            rootMidi = 50,
            quality = ChordQuality.MIN9,
            timbre = PolyStackTimbre.BRASS_ORCH_HIT,
            decayMs = 260f,
            tapeEchoMix = 0.55f,
            tapeEchoMs = 150f,
            strumMs = 14f,
            seed = 51
        ).validated()
        val crdStrum = ChordStabSynth.render(crdBase)
        val crdRev = ChordStabSynth.render(crdBase.copy(articulation = VoiceArticulation.BACKWARD, strumMs = 0f).validated())
        assertFalse(crdStrum.contentEquals(crdRev))
        assertTrue(crdStrum.isNotEmpty() && crdRev.isNotEmpty())

        val majorChops = ChordStabSynth.generateRandomChordKit(
            genre = ChordStabGenre.NEO_SOUL_CHORD,
            rootNote = 36,
            scale = MusicalScale.MAJOR,
            random = Random(123),
            activePadIndices = emptySet()
        )
        assertFalse("Major key Pad 13 should use diatonic root label, not hardcoded m", majorChops[12].name.endsWith("m"))

        val addSweptFormant = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 280f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.FORMANT_RESONANT,
                formantCenter = 3.5f,
                formantDepth = 0.75f,
                formantSweep = 3.5f,
                seed = 67
            ).validated()
        )
        val addStaticFormant = AdditiveDrumSynth.render(
            AdditiveDrumPatch(
                voice = DrumVoice.PERC,
                fundamentalHz = 280f,
                decayMs = 220f,
                spectralMode = AdditiveSpectralMode.FORMANT_RESONANT,
                formantCenter = 3.5f,
                formantDepth = 0.75f,
                formantSweep = 0f,
                seed = 67
            ).validated()
        )
        assertFalse(addSweptFormant.contentEquals(addStaticFormant))

        val wstStepped = WestCoastDrumSynth.render(
            wstBase.copy(steppedModRateHz = 36f).validated()
        )
        val wstHat = WestCoastDrumSynth.render(
            WestCoastDrumPatch(
                voice = DrumVoice.CLOSED_HAT,
                carrierHz = 540f,
                decayMs = 45f,
                lpgMode = LpgMode.COMBO,
                foldDrive = 4.2f,
                seed = 83
            ).validated()
        )
        assertFalse(wstPcm.contentEquals(wstStepped))
        assertTrue(wstHat.isNotEmpty() && rms(wstHat) > 0.005)

        val crdSpread = ChordStabSynth.render(
            crdBase.copy(timbre = PolyStackTimbre.JAZZ_TAPE_RHODES, spreadVoicing = true, chorusMix = 0.55f).validated()
        )
        assertFalse(crdStrum.contentEquals(crdSpread))
        assertTrue(abs(crdSpread.sum().toDouble() / crdSpread.size) < 64.0)
    }

    @Test fun prismDefaultAndDancehall90sAllEnginesWork() {
        assertEquals(AsciiTheme.PRISM, GeneratorUiState().asciiTheme)
        assertEquals(96, KitFlavor.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, Sub808Genre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, FmDrumGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, ModalDrumGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, ChipDrumGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, AdditiveDrumGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, WestCoastGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, ChordStabGenre.DANCEHALL_90S.suggestedBpm())
        assertEquals(96, HybridKitGenre.DANCEHALL_90S_HYBRID.suggestedBpm())

        val rng = Random(1994)
        val dhGroove = AsciiGrooveSequencer.patternForPreset(GroovePreset.DANCEHALL_90S)
        assertNotNull(dhGroove)
        assertEquals("90s DANCEHALL", dhGroove!!.name)

        val tabPattern = AsciiGrooveSequencer.patternForTab(
            activeTab = 0,
            drumGenre = KitFlavor.DANCEHALL_90S,
            fmGenre = FmDrumGenre.DANCEHALL_90S,
            modalGenre = ModalDrumGenre.DANCEHALL_90S,
            chipGenre = ChipDrumGenre.DANCEHALL_90S,
            additiveGenre = AdditiveDrumGenre.DANCEHALL_90S,
            westCoastGenre = WestCoastGenre.DANCEHALL_90S,
            chordGenre = ChordStabGenre.DANCEHALL_90S,
            hybridGenre = HybridKitGenre.DANCEHALL_90S_HYBRID
        )
        assertEquals("90s DANCEHALL", tabPattern.name)

        val kits = listOf(
            KitGenerator.generateRandomKit(KitFlavor.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 3, 14)),
            Sub808KitGenerator.generateRandom808Kit(Sub808Genre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 12)),
            FmDrumSynth.generateRandomFmKit(FmDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 14)),
            ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 7, 14)),
            ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 14)),
            AdditiveDrumSynth.generateRandomAdditiveKit(AdditiveDrumGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 14)),
            WestCoastDrumSynth.generateRandomWestCoastKit(WestCoastGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 10, 14)),
            ChordStabSynth.generateRandomChordKit(ChordStabGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 12, 13)),
            HybridKitGenerator.generateRandomHybridKit(HybridKitGenre.DANCEHALL_90S_HYBRID, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 11, 14))
        )
        kits.forEach { kit ->
            assertEquals(16, kit.size)
            assertTrue(kit.any { it.pcm.isNotEmpty() })
        }
    }
}
