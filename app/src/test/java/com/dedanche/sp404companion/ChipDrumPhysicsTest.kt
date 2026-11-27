package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class ChipDrumPhysicsTest {
    private val sr = ChipDrumSynth.SAMPLE_RATE

    private fun rms(pcm: ShortArray, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var sum = 0.0
        for (i in lo until hi) {
            val v = pcm[i] / 32768.0
            sum += v * v
        }
        return sqrt(sum / (hi - lo))
    }

    @Test fun allTenWaveformsAndTenGenresRenderClickFreeWithSilenceAndCancellation() {
        for (wf in ChipWaveform.entries) {
            val voice = if (wf.isNoiseOnly) DrumVoice.CLOSED_HAT else DrumVoice.PERC
            val pcm = ChipDrumSynth.render(
                ChipDrumPatch(
                    voice = voice,
                    baseHz = 220f,
                    decayMs = 180f,
                    waveform = wf,
                    noiseMix = if (wf == ChipWaveform.HYBRID_TRI_LFSR) 0.55f else 0.15f,
                    seed = 2603
                ).validated()
            )
            assertTrue("$wf empty", pcm.size >= 1200)
            assertEquals("$wf start click", 0, pcm.first().toInt())
            assertTrue("$wf end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            assertTrue("$wf too quiet", rms(pcm) > 0.008)
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$wf DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
        }

        val rng = Random(6581)
        for (genre in ChipDrumGenre.entries.filter { it != ChipDrumGenre.ANY }) {
            val kit = ChipDrumSynth.generateRandomChipKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 4, 10, 11, 15))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 2, 4, 10, 11, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.008)
            }
        }

        val silent = ChipDrumSynth.render(ChipDrumPatch(DrumVoice.KICK, 55f, 180f, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            ChipDrumSynth.render(ChipDrumPatch(DrumVoice.PERC, 220f, 500f)) {
                if (++checkpoints == 2) throw CancellationException("chp cancel")
            }
            fail("ChipDrumSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun nesTriangleSweepPopDpcmEnvelopeSidRingModAndFloatExportWorkCleanly() {
        // 1. NES 2A03 4-bit triangle kick with pitch sweep + Frame-0 tracker pop
        val triKickBase = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = 55f,
            decayMs = 200f,
            waveform = ChipWaveform.TRIANGLE_4BIT,
            pitchDecayMs = 24f,
            seed = 203
        )
        val triFlat = ChipDrumSynth.render(triKickBase.copy(pitchSweepSemi = 0f))
        val triSwept = ChipDrumSynth.render(triKickBase.copy(pitchSweepSemi = 24f))
        assertFalse("Swept 2A03 triangle kick should differ from flat triangle", triFlat.contentEquals(triSwept))

        // 2. 1-bit DPCM tail strictly follows amplitude envelope and responds to bitDepth
        val dpcmPatch = ChipDrumPatch(
            voice = DrumVoice.KICK,
            baseHz = 55f,
            decayMs = 30f,
            waveform = ChipWaveform.DPCM_1BIT,
            drive = 0f,
            nonLinearDac = false,
            toneHz = 18000f,
            tickRateHz = 0f,
            transientPunch = 0f
        )
        val dpcmPcm = ChipDrumSynth.render(dpcmPatch)
        val early = rms(dpcmPcm, 2400, 4800)
        val late = rms(dpcmPcm, 6240, 8640)
        assertTrue("DPCM tail should follow amplitude envelope ($late vs $early)", late < early * 0.35 && late < 0.01)
        val dpcm3Bit = ChipDrumSynth.render(dpcmPatch.copy(decayMs = 150f, bitDepth = 3))
        val dpcm7Bit = ChipDrumSynth.render(dpcmPatch.copy(decayMs = 150f, bitDepth = 7))
        assertFalse("DPCM bitDepth should change delta step resolution", dpcm3Bit.contentEquals(dpcm7Bit))

        // 3. C64 SID Ring-Mod responds to ringModRatio & sidNonlinearFilter + Float32 export
        val sidBase = ChipDrumPatch(
            voice = DrumVoice.COWBELL,
            baseHz = 540f,
            decayMs = 180f,
            waveform = ChipWaveform.SID_RING_MOD,
            resonance = 2.8f,
            filterEnvSemi = 18f,
            seed = 6581
        ).validated()
        val sidR1 = ChipDrumSynth.render(sidBase.copy(ringModRatio = 1.4142f, sidNonlinearFilter = false))
        val sidR2 = ChipDrumSynth.render(sidBase.copy(ringModRatio = 2.756f, sidNonlinearFilter = false))
        val sidNl = ChipDrumSynth.render(sidBase.copy(ringModRatio = 1.4142f, sidNonlinearFilter = true))
        assertFalse("SID ringModRatio should change bell sidebands", sidR1.contentEquals(sidR2))
        assertFalse("SID 6581 nonlinear filter should shape tone", sidR1.contentEquals(sidNl))

        val pad = KitPad(padIndex = 11, name = "SID Cowbell", pcm = sidNl, chipPatch = sidBase.copy(sidNonlinearFilter = true))
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 6581,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun clockCoupledSnareLfsrRimBlockFormantVelocityDacAndSidKitCoherenceWorkCleanly() {
        // 1. Velocity-coupled N-bit tracker DAC step ceiling and DPCM target drive
        val snarePatch = ChipDrumPatch(
            voice = DrumVoice.SNARE,
            baseHz = 195f,
            decayMs = 170f,
            waveform = ChipWaveform.HYBRID_TRI_LFSR,
            pitchSweepSemi = 12f,
            pitchDecayMs = 24f,
            noiseMix = 0.65f,
            bitDepth = 4,
            seed = 2603
        ).validated()
        val snareGhost = ChipDrumSynth.render(snarePatch, velocity = 36)
        val snareFull = ChipDrumSynth.render(snarePatch, velocity = 127)
        assertTrue("Full velocity chip snare should have higher RMS than ghost hit", rms(snareFull) > rms(snareGhost) * 1.35)

        // 2. RIMSHOT & PERC hollow chip-block / rim formant filter renders click-free
        val rimPcm = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.RIMSHOT,
                baseHz = 720f,
                decayMs = 45f,
                waveform = ChipWaveform.PULSE_12_5,
                pitchSweepSemi = 8f,
                pitchDecayMs = 8f,
                noiseMix = 0.22f,
                seed = 720
            ).validated()
        )
        assertEquals("Rimshot start click", 0, rimPcm.first().toInt())
        assertTrue("Rimshot end click: ${rimPcm.last()}", abs(rimPcm.last().toInt()) < 32)
        assertTrue("Rimshot RMS too low", rms(rimPcm) > 0.015)

        // 3. SID_C64 kit enables sidNonlinearFilter on core drums & matches Open Hat LFSR divider to Closed Hat
        val sidKit = ChipDrumSynth.generateRandomChipKit(
            genre = ChipDrumGenre.SID_C64,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(6581),
            activePadIndices = emptySet()
        )
        assertTrue("SID_C64 kick1 should enable 6581 sidNonlinearFilter", sidKit[0].chipPatch!!.sidNonlinearFilter)
        assertTrue("SID_C64 snare should enable 6581 sidNonlinearFilter", sidKit[2].chipPatch!!.sidNonlinearFilter)
        assertTrue("SID_C64 clap should enable 6581 sidNonlinearFilter", sidKit[3].chipPatch!!.sidNonlinearFilter)
        val closedHatRate = sidKit[4].chipPatch!!.lfsrRateHz
        val openHatRate = sidKit[6].chipPatch!!.lfsrRateHz
        assertEquals("Open Hat LFSR clock divider should track Closed Hat * 0.96", closedHatRate * 0.96f, openHatRate, 1.0f)
    }

    @Test fun cymbalShimmerPitchPatchStorageRoundTripAndChipTweakGuardsWork() {
        // 1. CYMBAL metallic shimmer responds audibly to baseHz and genres differentiate Pad 16
        val cymLow = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.CYMBAL,
                baseHz = 520f,
                decayMs = 260f,
                waveform = ChipWaveform.LFSR_15BIT,
                lfsrRateHz = 28000f,
                seed = 808
            ).validated()
        )
        val cymHigh = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.CYMBAL,
                baseHz = 980f,
                decayMs = 260f,
                waveform = ChipWaveform.LFSR_15BIT,
                lfsrRateHz = 28000f,
                seed = 808
            ).validated()
        )
        assertFalse("CYMBAL baseHz should audibly tune metallic shimmer", cymLow.contentEquals(cymHigh))

        val dmgKit = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.GAMEBOY_DMG, 36, MusicalScale.NATURAL_MINOR, Random(1989), emptySet())
        val jukeKit = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.FOOTWORK_8BIT, 36, MusicalScale.NATURAL_MINOR, Random(1989), emptySet())
        assertEquals(ChipWaveform.LFSR_7BIT, dmgKit[15].chipPatch!!.waveform)
        assertEquals(VoiceArticulation.RIDE, jukeKit[15].chipPatch!!.articulation)

        // 2. PadPatchStorage JSON round-trip preserves all ChipDrumPatch fields including arpSemitones
        val complexPatch = ChipDrumPatch(
            voice = DrumVoice.PERC,
            baseHz = 329.63f,
            decayMs = 145f,
            waveform = ChipWaveform.SID_RING_MOD,
            pitchSweepSemi = 18f,
            pitchDecayMs = 28f,
            tickRateHz = 120f,
            arpSemitones = intArrayOf(0, 3, 7, 12),
            arpTickDiv = 2,
            arpMode = 1,
            nonLinearDac = false,
            dutyCycleEnd = 0.75f,
            noiseMix = 0.35f,
            lfsrRateHz = 19200f,
            lfsr7Bit = true,
            bitDepth = 3,
            toneHz = 5400f,
            resonance = 3.2f,
            filterEnvSemi = 22f,
            drive = 0.44f,
            driveCharacter = DriveCharacter.WAVEFOLD,
            attackMs = 1.2f,
            transientPunch = 0.35f,
            level = 0.88f,
            seed = 6581,
            ringModRatio = 1.618f,
            articulation = VoiceArticulation.SLAP,
            sidNonlinearFilter = true
        ).validated()
        val pad = KitPad(10, "SID Arp", ShortArray(0), chipPatch = complexPatch)
        val encoded = PadPatchStorage.encode(pad)
        assertNotNull("Chip patch should encode to JSON", encoded)
        val restored = PadPatchStorage.restore(pad.copy(chipPatch = null), encoded)
        assertEquals("ChipDrumPatch round-trip mismatch", complexPatch, restored.chipPatch)

        // 3. PadTweakEngine guards: Shatta kick note sync, no sign-flip on PNC-, no spurious sweep on hats
        val shattaKit = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.SHATTA, 36, MusicalScale.NATURAL_MINOR, Random(404), emptySet())
        val shattaKick = shattaKit[0]
        assertTrue("Expected Shatta kick label to start with Shatta ", shattaKick.name.startsWith("Shatta "))
        val pitchedKick = PadTweakEngine.applyPadTweak(shattaKick, 2f, 1f, 1f, 0f, 0f, 0f, null, null) {}
        assertNotEquals("Pitch-tweaking a Shatta chip kick should update its note suffix", shattaKick.name, pitchedKick.name)
        assertTrue("Updated Shatta kick should keep Shatta prefix", pitchedKick.name.startsWith("Shatta "))

        val kickLowSweep = shattaKick.copy(chipPatch = shattaKick.chipPatch!!.copy(pitchSweepSemi = 4f))
        val pulledDown = PadTweakEngine.applyPadTweak(kickLowSweep, 0f, 1f, 1f, 0f, -0.8f, 0f, null, null) {}
        assertTrue("PNC- must not sign-flip positive kick sweep: ${pulledDown.chipPatch!!.pitchSweepSemi}", pulledDown.chipPatch!!.pitchSweepSemi >= 0f)

        val hatPad = shattaKit[4].copy(chipPatch = shattaKit[4].chipPatch!!.copy(pitchSweepSemi = 0f))
        val tweakedHat = PadTweakEngine.applyPadTweak(hatPad, 0f, 1f, 1f, 0f, 0.5f, 0f, null, null) {}
        assertEquals("PNC+ must not inject pitchSweepSemi into zero-sweep hats", 0f, tweakedHat.chipPatch!!.pitchSweepSemi, 1e-4f)
        val mutatedHat = PadTweakEngine.mutatePad(hatPad, tab = 4, canChangeArticulation = false, rng = Random(77), newSeed = 777) {}
        assertEquals("mutatePad must not inject pitchSweepSemi into zero-sweep hats", 0f, mutatedHat.chipPatch!!.pitchSweepSemi, 1e-4f)

        // 4. Second-pass checks: pitch-tracking cymbal shimmer, passive 6581 high-Q stability, noiseOnly baseHz pitch sync
        val cymDrop = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.CYMBAL,
                baseHz = 620f,
                decayMs = 260f,
                waveform = ChipWaveform.LFSR_15BIT,
                pitchSweepSemi = -12f,
                pitchDecayMs = 110f,
                lfsrRateHz = 28000f,
                seed = 808
            ).validated()
        )
        assertFalse("CYMBAL pitchSweepSemi should audibly sweep metallic shimmer", cymLow.contentEquals(cymDrop))

        val sidHighQ = ChipDrumSynth.render(
            ChipDrumPatch(
                voice = DrumVoice.KICK,
                baseHz = 55f,
                decayMs = 200f,
                waveform = ChipWaveform.TRIANGLE_4BIT,
                toneHz = 2200f,
                resonance = 4.2f,
                filterEnvSemi = 24f,
                sidNonlinearFilter = true,
                seed = 6581
            ).validated()
        )
        val sidDc = abs(sidHighQ.sumOf { it.toLong() }.toDouble() / sidHighQ.size)
        assertTrue("Passive 6581 SVF should keep DC offset low (< 1.5%): $sidDc", sidDc < 32767.0 * 0.015)
        assertTrue("Passive 6581 SVF should end cleanly: ${sidHighQ.last()}", abs(sidHighQ.last().toInt()) < 32)

        val cymPad = dmgKit[15]
        val pitchedCym = PadTweakEngine.applyPadTweak(cymPad, 3f, 1f, 1f, 0f, 0f, 0f, null, null) {}
        assertTrue("PIT+ on noiseOnly cymbal should move both baseHz and lfsrRateHz", pitchedCym.chipPatch!!.baseHz > cymPad.chipPatch!!.baseHz * 1.15f)
        assertTrue("PIT+ on noiseOnly cymbal should also raise lfsrRateHz", pitchedCym.chipPatch!!.lfsrRateHz > cymPad.chipPatch!!.lfsrRateHz * 1.15f)

        // 5. Third-pass checks: logarithmic YM2149/SN76489 PSG envelope vs linear 2A03 DAC + square-only PSG toms
        val psgBase = ChipDrumPatch(
            voice = DrumVoice.TOM,
            baseHz = 130f,
            decayMs = 210f,
            waveform = ChipWaveform.PULSE_50,
            tickRateHz = 60f,
            bitDepth = 4,
            seed = 2149
        ).validated()
        val linearDacPcm = ChipDrumSynth.render(psgBase.copy(nonLinearDac = true))
        val logPsgPcm = ChipDrumSynth.render(psgBase.copy(nonLinearDac = false))
        assertFalse("Logarithmic PSG envelope should differ from linear 2A03 envelope", linearDacPcm.contentEquals(logPsgPcm))
        assertEquals("Log PSG start click", 0, logPsgPcm.first().toInt())
        assertTrue("Log PSG end click: ${logPsgPcm.last()}", abs(logPsgPcm.last().toInt()) < 32)
        val ymKit = ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.YM2149_ATARI, 36, MusicalScale.NATURAL_MINOR, Random(2149), emptySet())
        assertEquals(ChipWaveform.PULSE_50, ymKit[9].chipPatch!!.waveform)
        assertTrue("YM2149 square-only tom should disable fake PWM duty sweep", ymKit[9].chipPatch!!.dutyCycleEnd < 0f)
    }
}
