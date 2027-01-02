package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class FmRefinementTest {
    private val tone = FmDrumPatch(
        voice = DrumVoice.PERC, carrierHz = 220f, decayMs = 65f,
        mod1Index = 0f, mod2Index = 0f, op4Index = 0f, noiseMix = 0f,
        drive = 0f, transientPunch = 0f, resonance = .71f,
        renderVersion = FmDrumSynth.REFINED_VERSION, filterStages = 1
    )

    private fun render(patch: FmDrumPatch, rate: Int = 48000, velocity: Int = 127): FloatArray =
        OfflineRenderRate.at(rate) { FmVoiceRenderer.renderFloat(patch, velocity, checkCancelled = {}) }

    private fun amplitude(pcm: FloatArray, hz: Double, rate: Int): Double {
        val start = rate / 100
        val length = rate / 20
        var real = 0.0
        var imaginary = 0.0
        for (i in 0 until length) {
            val window = .5 - .5 * cos(2 * PI * i / (length - 1))
            val phase = 2 * PI * hz * i / rate
            real += window * pcm[start + i] * cos(phase)
            imaginary += window * pcm[start + i] * sin(phase)
        }
        return hypot(real, imaginary) * 4 / length
    }

    @Test
    fun directFmRenderRejectsNonFinitePatches() {
        val invalid = tone.copy(carrierHz = Float.NaN)
        assertThrows(IllegalArgumentException::class.java) {
            FmDrumSynth.render(invalid)
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
                FmVoiceRenderer.renderFloat(invalid, 127) {}
            }
        }
    }

    @Test
    fun randomPatchNeverRelabelsAnotherVoice() {
        for (genre in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY }) {
            for (voice in DrumVoice.entries) {
                val patch = FmDrumSynth.randomPatch(
                    voice, genre, 36, MusicalScale.NATURAL_MINOR,
                    Random(genre.ordinal * 97 + voice.ordinal)
                )
                assertEquals("$genre $voice", voice, patch.voice)
            }
        }
    }

    @Test
    fun secondCarrierSurvivesAndFilterResonanceHasNoTopologyCliff() {
        for (rate in listOf(48000, 96000)) {
            for (algorithm in listOf(FmAlgorithm.DUAL_CARRIER_1_2, FmAlgorithm.Y_BRANCH_3_TO_12)) {
                val isolated = tone.copy(
                    algorithm = algorithm, carrierHz = 12000f, chordSemitones = listOf(24),
                    mod1FixedHz = 1000f, mod1Index = 2f, mod1DecayMs = 110f, mod2DecayMs = 90f
                )
                assertTrue("$algorithm second carrier missing at $rate", amplitude(render(isolated, rate), 1000.0, rate) > .01)
            }
            val lowQ = tone.copy(carrierHz = 8000f, toneHz = 4500f, resonance = 1.65f)
            val before = amplitude(render(lowQ, rate), 8000.0, rate)
            val after = amplitude(render(lowQ.copy(resonance = 1.651f), rate), 8000.0, rate)
            assertTrue(before > .02)
            assertEquals(1.0, after / before, .006)
        }
    }

    @Test
    fun modernOperatorsKeepTheTunedBodyAndUseOneMasterClock() {
        val independent = tone.copy(
            operator1 = FmOperatorShape(FmOperatorWaveform.SINE),
            operator2 = FmOperatorShape(FmOperatorWaveform.ABS_SINE)
        )
        val base = render(independent)
        assertTrue(amplitude(base, 220.0, 48000) > 12 * amplitude(base, 440.0, 48000))
        val altered = render(independent.copy(operator1 = FmOperatorShape(FmOperatorWaveform.ABS_SINE)))
        assertTrue(amplitude(altered, 440.0, 48000) > 12 * amplitude(altered, 220.0, 48000))
        val bright = independent.copy(
            carrierHz = 1800f, mod1Ratio = 7.1f, mod1Index = 7f, mod2Index = 9f, mod2Ratio = 8.95f,
            feedback = .82f, drive = .72f, noiseMix = .2f, operator2 = FmOperatorShape(FmOperatorWaveform.ABS_SINE, .8f, .19f)
        )
        val standard = render(bright)
        val downsampled = ExportRateConverter.halfRate(render(bright, 96000), 1)
        downsampled[0] = 0f
        downsampled[downsampled.lastIndex] = 0f
        assertArrayEquals(downsampled, standard, 0f)
        val shorter = FmVoiceRenderer.renderPreviewAttack(bright, 127, 3072) {}
        assertEquals(3072, shorter.size)
        assertArrayEquals(standard.copyOf(3072), shorter, 0f)
        assertFalse(render(bright).contentEquals(render(bright.copy(operator2 = bright.operator2!!.copy(endLevel = 0f)))))
    }

    @Test
    fun feedbackHistoryIsClockInvariantAndRemainsStableAtExtremeIndex() {
        val patch = tone.copy(
            algorithm = FmAlgorithm.SERIAL_3_2_1,
            carrierHz = 780f,
            decayMs = 220f,
            mod1Ratio = 2.35f,
            mod1Index = 5.5f,
            mod1DecayMs = 90f,
            mod2Ratio = 4.75f,
            mod2Index = 3.5f,
            mod2DecayMs = 70f,
            feedback = 0.95f,
            drive = 0.58f,
            driveCharacter = DriveCharacter.WAVEFOLD,
            seed = 404
        )

        val standard = render(patch, 48000)
        val high = render(patch, 96000)
        assertTrue(standard.all { it.isFinite() })
        assertTrue(high.all { it.isFinite() })
        assertTrue(standard.maxOf { abs(it) } < 1.0)
        assertTrue(high.maxOf { abs(it) } < 1.0)
        assertFalse(standard.contentEquals(render(patch.copy(feedback = 0f), 48000)))
        assertFalse(high.contentEquals(render(patch.copy(feedback = 0f), 96000)))
    }

    @Test
    fun fmKitSharesTheHatMetalAndReservesPolyphonicHeadroom() {
        val seed = 404
        val raw = FmDrumSynth.generateRandomFmKit(FmDrumGenre.GABBER_DIST_FM, random = Random(seed), activePadIndices = emptySet())
        val hats = raw.subList(4, 7).map { requireNotNull(it.fmPatch) }
        assertEquals(1, hats.map { it.metalSeed }.distinct().size)
        assertEquals(1, hats.map { it.metalBaseHz }.distinct().size)
        assertEquals(3, hats.map { it.seed }.distinct().size)
        assertTrue(requireNotNull(raw[12].fmPatch).ghost)
        assertEquals(FmOperatorWaveform.SINE, raw[0].fmPatch?.operator1?.waveform)
        val active = setOf(0, 2, 4, 12)
        val kit = KitShaper.shapeKit(raw, KitDynamicsMode.HARD_127, TailLimitMode.FULL, seed, activePadIndices = active)
        for (i in active) {
            val pad = kit[i]
            val cap = requireNotNull(pad.fmPatch).previewHeadroom.peak
            assertTrue(pad.pcm.maxOf { abs(it.toInt()) } / 32768f <= cap + .025f)
        }
        val peak = (0 until 4800).maxOf { frame ->
            abs(active.sumOf { kit[it].pcm.getOrElse(frame) { 0 }.toInt() } / 32768f)
        }
        assertTrue("Pre-limiter peak $peak", peak < .85f)
        val strikes = requireNotNull(FmPreviewSample.build(kit[4]))
        assertEquals(6 * strikes.frames, strikes.attacks.size)
        assertTrue(strikes.frames <= 3072)
        assertEquals(2, FmPreviewSample.choke(requireNotNull(kit[4].fmPatch)))
        val first = strikes.attacks.copyOfRange(0, strikes.frames)
        val second = strikes.attacks.copyOfRange(strikes.frames, 2 * strikes.frames)
        val loud = strikes.attacks.copyOfRange(4 * strikes.frames, 5 * strikes.frames)
        assertFalse(first.contentEquals(second))
        assertFalse(first.contentEquals(loud))
        assertNotEquals(0, first.maxOf { abs(it.toInt()) })
    }

    @Test
    fun exactFmShareRebuildsEditsLocksAndLegacyPrograms() {
        val seed = 0xA721
        val config = KitShapingConfig(seed = seed)
        val patches = List(16) { i ->
            KitPad(i, if (i == 7) "FM tuned edit" else "FM pulse ${i + 1}", ShortArray(0),
                muteGroup = if (i == 7) 3 else 0,
                fmPatch = tone.copy(decayMs = 24f, seed = seed + i, carrierHz = 220f + i * 12,
                    operator2 = FmOperatorShape(FmOperatorWaveform.HALF_SINE, 1.2f, .23f), op4FixedHz = 881f))
        }
        val shaped = KitShaper.shapeKit(patches, config.dynamics, config.tailLimit, seed, config.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 7) }
        val code = KitShareCodec.encodeSnapshot("FM", FmDrumGenre.DIGITONE_CLUB.name, 36, MusicalScale.DORIAN, 118, "A721", slots, config)
        assertTrue(code.startsWith("SP404K3|FM|"))
        val snapshot = requireNotNull(KitShareCodec.decode(code)?.padSnapshot)
        assertTrue(snapshot[7].slot.isLocked)
        assertEquals(3, snapshot[7].slot.kitPad.muteGroup)
        for ((slot, checksum) in snapshot) {
            val original = shaped[slot.index]
            assertEquals(original.fmPatch, slot.kitPad.fmPatch)
            assertEquals(original.renderRecipe, slot.kitPad.renderRecipe)
            assertEquals(original.name, slot.kitPad.name)
            val rebuilt = KitShaper.recreatePad(slot.kitPad) {}
            assertEquals(checksum, rebuilt.pcm.contentHashCode())
            assertArrayEquals(original.pcm, rebuilt.pcm)
        }
        val legacyCode = KitShareCodec.encode("FM", FmDrumGenre.DIGITONE_CLUB.name, 36, MusicalScale.DORIAN, 118, "A721", slots, config)
        assertTrue(KitShareCodec.isPortableCode("FM", legacyCode))
        assertTrue(KitShareCodec.isPortableCode("FM", "SP404K1|FM|DIGITONE_CLUB|C2|DORIAN|118|A721"))
        assertNull(KitShareCodec.decode(legacyCode)?.padSnapshot)
        val legacy = FmDrumSynth.generateLegacyFmKit(FmDrumGenre.DIGITONE_CLUB, 36, MusicalScale.DORIAN, Random(seed)) {}
        assertTrue(legacy.all { it.pcm.isEmpty() && it.fmPatch?.renderVersion == 0 })
    }

    @Test
    fun feedbackHistoryUsesConstantPhysicalTapsAcrossOversampleRates() {
        for (stride in listOf(2, 4, 8)) {
            val h = FmFeedbackHistory(1, stride)
            for (n in 0 until 3 * stride) {
                h.push(0, n.toDouble())
            }
            val expected = 0.5 * ((2 * stride).toDouble() + stride.toDouble())
            assertEquals("stride=$stride", expected, h.average(0), 1e-9)
        }
        val cross = tone.copy(
            algorithm = FmAlgorithm.CROSS_FB_METAL,
            carrierHz = 620f,
            mod1Ratio = 3.7f,
            mod1Index = 5.0f,
            mod2Ratio = 5.9f,
            mod2Index = 4.0f,
            feedback = 0.92f
        )
        for (rate in listOf(48000, 96000)) {
            val out = render(cross, rate)
            assertTrue(out.all { it.isFinite() })
            assertTrue(out.maxOf { abs(it) } < 1.0f)
        }
    }

    @Test
    fun fmCeilingRespectsLevelVelocityAndStereoExportParity() {
        val raw = FmDrumSynth.generateRandomFmKit(FmDrumGenre.DIGITONE_CLUB, random = Random(404), activePadIndices = emptySet())
        val snare = raw[2]
        val full = KitShaper.resolvePadFloatForExport(snare, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, MasterColorMode.CLEAN, exportStereo = true)
        val quietPad = snare.copy(fmPatch = snare.fmPatch!!.copy(level = 0.35f))
        val quiet = KitShaper.resolvePadFloatForExport(quietPad, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, MasterColorMode.CLEAN, exportStereo = true)
        val cap = snare.fmPatch!!.previewHeadroom.peak
        val fullPeak = full.maxOf { abs(it) }
        val quietPeak = quiet.maxOf { abs(it) }
        assertTrue("Stereo FM export exceeded headroom cap: $fullPeak > $cap", fullPeak <= cap + 0.002f)
        assertTrue("Lowering FM pad level should lower output peak: quiet=$quietPeak vs full=$fullPeak", quietPeak < fullPeak * 0.65f)
    }
}
