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
        for (tab in listOf(2, 3, 4, 5, 7, 8)) {
            val mapped = AsciiGrooveSequencer.forEngineLayout(stock, tab)
            assertEquals(setOf(0, 4), mapped.steps[0].toSet())
            assertTrue(mapped.steps[4].contains(2))
            assertEquals(mapped.steps[0].distinct(), mapped.steps[0])
        }
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 0))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 6))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 9))
        val bntMapped = AsciiGrooveSequencer.forEngineLayout(stock, 10)
        assertEquals(setOf(8, 10), bntMapped.steps[0].toSet())
        assertTrue(bntMapped.steps[4].contains(9))
        assertEquals(stock, AsciiGrooveSequencer.forEngineLayout(stock, 11))
        val chordGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 6,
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

    @Test fun additiveClusterStackRemainsClean() {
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

    @Test fun addAndChordUpgradesRenderCleanly() {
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
            ChordStabSynth.generateRandomChordKit(ChordStabGenre.DANCEHALL_90S, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 12, 13)),
            HybridKitGenerator.generateRandomHybridKit(HybridKitGenre.DANCEHALL_90S_HYBRID, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 11, 14))
        )
        kits.forEach { kit ->
            assertEquals(16, kit.size)
            assertTrue(kit.any { it.pcm.isNotEmpty() })
        }
    }

    @Test fun perBrkEnginesGenerateShapeAndGroove() {
        val rng = Random(4042026)
        val percKit = HandPercSynth.generateRandomPercKit(
            genre = HandPercGenre.SALSA_CUBANA,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = rng,
            activePadIndices = setOf(0, 1, 2, 14)
        )
        val brkKit = BreakbeatKitSynth.generateRandomBreakbeatKit(
            genre = BreakbeatGenre.SOUL_BREAK_70S,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = rng,
            activePadIndices = setOf(0, 2, 6, 14)
        )

        listOf(percKit, brkKit).forEach { rawKit ->
            assertEquals(16, rawKit.size)
            val activeIndices = rawKit.filter { it.pcm.isNotEmpty() }.map { it.padIndex }.toSet()
            val shaped = KitShaper.shapeKit(rawKit, KitDynamicsMode.HARD_127, TailLimitMode.FULL, seed = 4042026, activePadIndices = activeIndices)
            assertEquals(16, shaped.size)
            val active = shaped.filter { it.pcm.isNotEmpty() }
            assertEquals(4, active.size)
            active.forEach { pad ->
                assertTrue("Pad ${pad.name} silent", rms(pad.pcm) > 0.001)
                assertTrue("Pad ${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }

        assertTrue(HandPercGenre.SALSA_CUBANA.suggestedBpm() in 80..145)
        assertTrue(BreakbeatGenre.SOUL_BREAK_70S.suggestedBpm() in 80..180)

        val percGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 7,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            percGenre = HandPercGenre.SALSA_CUBANA,
            hybridGenre = HybridKitGenre.ANY
        )
        val brkGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 8,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            breakbeatGenre = BreakbeatGenre.SOUL_BREAK_70S,
            hybridGenre = HybridKitGenre.ANY
        )
        assertTrue(percGroove.steps.isNotEmpty())
        assertTrue(brkGroove.steps.isNotEmpty())
    }

    @Test fun sfxBentEnginesGenerateShapeAndGroove() {
        val sfxPads = DubSirenSynth.generateRandomSfxKit(DubSirenGenre.ROOTS_DUB_SIREN, random = Random(1101))
        val bentPads = CircuitBentSynth.generateRandomBentKit(CircuitBentGenre.SPEAK_BENT, random = Random(1202))

        for (kit in listOf(sfxPads, bentPads)) {
            assertEquals(16, kit.size)
            val shaped = KitShaper.shapeKit(kit, KitDynamicsMode.HARD_127, TailLimitMode.FULL, seed = 4042026)
            assertEquals(16, shaped.size)
            for (pad in shaped) {
                assertTrue("Pad ${pad.name} empty", pad.pcm.size >= 480)
                val padRms = rms(pad.pcm)
                assertTrue("Pad ${pad.name} RMS $padRms out of range", padRms in 0.002..0.95)
                assertTrue("Pad ${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }

        assertTrue(DubSirenGenre.ROOTS_DUB_SIREN.suggestedBpm() in 70..175)
        assertTrue(CircuitBentGenre.SPEAK_BENT.suggestedBpm() in 70..175)

        val sfxGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 9,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            sfxGenre = DubSirenGenre.ROOTS_DUB_SIREN,
            hybridGenre = HybridKitGenre.ANY
        )
        val bentGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = 10,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            bentGenre = CircuitBentGenre.SPEAK_BENT,
            hybridGenre = HybridKitGenre.ANY
        )
        assertTrue(sfxGroove.steps.isNotEmpty())
        assertTrue(bentGroove.steps.isNotEmpty())
    }

    @Test fun fiveNewEnginesRenderShapeAndGroove() {
        val rng = Random(40416)
        val kits = listOf(
            MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.TAIKO_CINEMA, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 12)),
            BrassHornSynth.generateRandomBrassKit(BrassHornGenre.ORCH_STAB, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 4, 12)),
            SuperPluckSynth.generateRandomPluckKit(SuperPluckGenre.PROG_HOUSE_PLK, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 4, 12)),
            ClubStabSynth.generateRandomClubStabKit(ClubStabGenre.HOUSE_90S_M1, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 4, 12)),
            AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.WEST_AFRICAN_MANDE, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 4, 12)),
            AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.AMAPIANO_LOG, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 5, 13)),
            AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 4, 12)),
            AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.BALINESE_KECAK, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 6, 14)),
            AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.CHINESE_OPERA_PERC, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 9, 10))
        )
        for (kit in kits) {
            assertEquals(16, kit.size)
            val shaped = KitShaper.shapeKit(
                pads = kit,
                dynamics = KitDynamicsMode.HARD_127,
                tailLimit = TailLimitMode.FULL,
                seed = 40416,
                masterColor = MasterColorMode.CLEAN
            )
            assertEquals(16, shaped.size)
            for (pad in shaped) {
                assertTrue("Pad ${pad.name} empty", pad.pcm.size >= 480)
                val padRms = rms(pad.pcm)
                assertTrue("Pad ${pad.name} RMS $padRms out of range", padRms in 0.002..0.95)
                assertTrue("Pad ${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }

        assertTrue(MembraneDrumGenre.TAIKO_CINEMA.suggestedBpm() in 70..175)
        assertTrue(BrassHornGenre.ORCH_STAB.suggestedBpm() in 70..175)
        assertTrue(SuperPluckGenre.PROG_HOUSE_PLK.suggestedBpm() in 70..175)
        assertTrue(ClubStabGenre.HOUSE_90S_M1.suggestedBpm() in 70..175)
        assertTrue(AfricanPercGenre.WEST_AFRICAN_MANDE.suggestedBpm() in 70..175)
        assertTrue(AsianPercGenre.TAIKO_MATSURI.suggestedBpm() in 70..175)

        for (tab in listOf(12, 13, 15, 16, 17, 18, 20)) {
            val g = AsciiGrooveSequencer.patternForTab(
                activeTab = tab,
                drumGenre = KitFlavor.BOOM_BAP,
                fmGenre = FmDrumGenre.ANY,
                modalGenre = ModalDrumGenre.ANY,
                chipGenre = ChipDrumGenre.ANY,
                additiveGenre = AdditiveDrumGenre.ANY,
                hybridGenre = HybridKitGenre.ANY
            )
            assertEquals(16, g.steps.size)
        }
    }

    @Test fun latLatinPercussionGenresAndHighFreqNyquistRolloff() {
        val rng = Random(40419)
        for (genre in HandPercGenre.entries) {
            val kit = HandPercSynth.generateRandomPercKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = rng,
                activePadIndices = setOf(0, 4, 8, 12)
            )
            assertEquals(16, kit.size)
            val active = kit.filter { it.pcm.isNotEmpty() }
            assertEquals(4, active.size)
            active.forEach { pad ->
                assertTrue("LAT $genre pad ${pad.name} silent", rms(pad.pcm) > 0.001)
                assertTrue("LAT $genre pad ${pad.name} end click", abs(pad.pcm.last().toInt()) < 32)
            }
        }
        val highClave = HandPercSynth.render(
            HandPercPatch(body = HandPercBody.CLAVE_WOOD, carrierHz = 3200f, squeezeSemi = 24f, decayMs = 80f).validated()
        )
        assertTrue(highClave.isNotEmpty())
        assertTrue(rms(highClave) in 0.001..0.98)
    }

    @Test fun padsCollectorTargetTracksEmptyAndOverflowBanks() {
        val base = GeneratorUiState(activeTab = 20)
        assertTrue(base.isPadsTab)
        assertEquals(1, base.collectorBanks.size)
        assertEquals(0, base.nextCollectorTarget().bankIndex)
        assertEquals(0, base.nextCollectorTarget().slotIndex)

        val bank0Partial = base.collectorBanks[0].mapIndexed { idx, slot ->
            if (idx < 3) slot.copy(kitPad = KitPad(idx, "HIT_$idx", shortArrayOf(0, 1200, 0))) else slot
        }
        val partialState = base.copy(collectorBanks = listOf(bank0Partial), activeCollectorBankIndex = 0)
        val t1 = partialState.nextCollectorTarget()
        assertEquals(0, t1.bankIndex)
        assertEquals(3, t1.slotIndex)
        assertEquals(3, t1.filledInBank)

        val bank0Full = base.collectorBanks[0].mapIndexed { idx, slot ->
            slot.copy(kitPad = KitPad(idx, "FULL_$idx", shortArrayOf(0, 1200, 0)))
        }
        val overflowState = base.copy(collectorBanks = listOf(bank0Full), activeCollectorBankIndex = 0)
        val t2 = overflowState.nextCollectorTarget()
        assertEquals(1, t2.bankIndex)
        assertEquals(0, t2.slotIndex)
        assertEquals(0, t2.filledInBank)
        assertEquals(1, t2.bankCount)
    }

    @Test fun modalEngineTailDecaysCleanlyWithoutNoiseFloor() {
        val rng = Random(40433)
        for (genre in listOf(ModalDrumGenre.DUB_ROOTS, ModalDrumGenre.BAILE_ATABAQUE, ModalDrumGenre.GAMELAN_BRONZE, ModalDrumGenre.DANCEHALL_90S)) {
            val kit = ModalDrumSynth.generateRandomModalKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = rng,
                activePadIndices = setOf(2, 3, 6, 9, 11, 13, 15)
            )
            kit.filter { it.pcm.isNotEmpty() }.forEach { pad ->
                val tailStart = (pad.pcm.size * 0.90).toInt().coerceAtMost(pad.pcm.size - 1)
                val tailRms = rms(pad.pcm, from = tailStart, until = pad.pcm.size)
                assertTrue("MDL $genre ${pad.name} noisy tail RMS=$tailRms", tailRms < 0.01)
                assertTrue("MDL $genre ${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 16)
            }
        }
    }

    @Test fun sub808LofiAndDancehallRenderCleanWithoutNoiseFloorOrCancelledRiser() {
        val rng = Random(40488)
        for (genre in listOf(Sub808Genre.LOFI_CHILL, Sub808Genre.DANCEHALL_90S, Sub808Genre.TRAP_DRILL)) {
            val kit = Sub808KitGenerator.generateRandom808Kit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = rng,
                activePadIndices = setOf(0, 4, 11, 14)
            )
            kit.filter { it.pcm.isNotEmpty() }.forEach { pad ->
                val pcm = pad.pcm
                val bodyStart = (48000 * 0.15).toInt()
                val bodyEnd = (pcm.size * 0.70).toInt().coerceAtLeast(bodyStart + 4800)
                var d2SumSq = 0.0
                var d2Count = 0
                for (i in (bodyStart + 2) until bodyEnd) {
                    val d2 = (pcm[i] - 2 * pcm[i - 1] + pcm[i - 2]) / 32768.0
                    d2SumSq += d2 * d2
                    d2Count++
                }
                val d2Rms = sqrt(d2SumSq / d2Count.coerceAtLeast(1))
                val maxD2Rms = if (genre == Sub808Genre.TRAP_DRILL) 0.025 else 0.0012
                assertTrue("808 $genre ${pad.name} excess HF quantization step d2Rms=$d2Rms", d2Rms < maxD2Rms)
                var atkD2Max = 0.0
                for (i in 2 until minOf(pcm.size, 960)) {
                    val d2 = abs((pcm[i] - 2 * pcm[i - 1] + pcm[i - 2]) / 32768.0)
                    if (d2 > atkD2Max) atkD2Max = d2
                }
                assertTrue("808 $genre ${pad.name} attack click spike atkD2Max=$atkD2Max", atkD2Max < 0.25)
                val tail5msStart = (pcm.size - 240).coerceAtLeast(0)
                val tail5msPeak = (tail5msStart until pcm.size).maxOf { abs(pcm[it].toInt()) } / 32768.0
                assertTrue("808 $genre ${pad.name} stuck DC tail plateau peak=$tail5msPeak", tail5msPeak < 0.002)
                assertTrue("808 $genre ${pad.name} end click ${pcm.last()}", abs(pcm.last().toInt()) < 8)
            }
            if (genre != Sub808Genre.TRAP_DRILL) {
                val riser = kit[14].pcm
                fun zcCount(from: Int, until: Int): Int {
                    var c = 0
                    for (i in (from + 1) until until.coerceAtMost(riser.size)) {
                        if (riser[i - 1] <= 0 && riser[i] > 0) c++
                    }
                    return c
                }
                val earlyZc = zcCount(0, (48000 * 0.045).toInt())
                val bodyZc = zcCount((48000 * 0.25).toInt(), (48000 * 0.295).toInt())
                assertTrue("808 $genre riser should sweep upward (earlyZc=$earlyZc bodyZc=$bodyZc)", earlyZc < bodyZc)
            }
        }
    }
}
