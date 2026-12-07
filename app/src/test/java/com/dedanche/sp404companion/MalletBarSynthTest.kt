package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.PadTweakEngine
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class MalletBarSynthTest {
    private val sr = MalletBarSynth.SAMPLE_RATE

    @Test
    fun exactMalletSnapshotRestoresEditedPadsAndTheirRenderVersion() {
        val seed = 0x0B47
        val kit = MalletBarSynth.generateRandomMalletKit(
            MalletGenre.VIB_JAZZ, random = Random(seed), activePadIndices = emptySet()
        ).map { pad ->
            val patch = requireNotNull(pad.malletPatch)
            pad.copy(malletPatch = patch.copy(decayMs = 220f))
        }.toMutableList()
        val edited = requireNotNull(kit[3].malletPatch).copy(strikePosition = .19f, vibMotorHz = 5.2f, vibMotorDepth = .34f)
        kit[3] = kit[3].copy(name = "VIB Editing", muteGroup = 2, malletPatch = edited)
        val cfg = KitShapingConfig(seed = seed)
        val shaped = KitShaper.shapeKit(kit, cfg.dynamics, cfg.tailLimit, seed, cfg.masterColor)
        val slots = shaped.map { PadSlotUi(it.padIndex, it, isLocked = it.padIndex == 3) }
        val code = KitShareCodec.encodeSnapshot("MLT", MalletGenre.VIB_JAZZ.name, 53, MusicalScale.DORIAN, 118, "0B47", slots, cfg)
        assertTrue(code.startsWith("SP404K3|MLT|"))
        val snapshot = requireNotNull(KitShareCodec.decode(code)?.padSnapshot)
        assertEquals(16, snapshot.size)
        for (entry in snapshot) {
            val source = shaped[entry.slot.index]
            assertEquals(source.malletPatch, entry.slot.kitPad.malletPatch)
            assertEquals(source.renderRecipe, entry.slot.kitPad.renderRecipe)
            assertEquals(source.name, entry.slot.kitPad.name)
            assertEquals(source.muteGroup, entry.slot.kitPad.muteGroup)
            val rebuilt = KitShaper.recreatePad(entry.slot.kitPad) {}
            assertArrayEquals(source.pcm, rebuilt.pcm)
            assertEquals(entry.pcmChecksum, rebuilt.pcm.contentHashCode())
        }
        assertTrue(snapshot[3].slot.isLocked)
        assertEquals(edited, snapshot[3].slot.kitPad.malletPatch)
        val live = requireNotNull(MalletPreviewSample.build(shaped[3].copy(preserveRenderedAudio = true)))
        assertEquals(5.2f, live.motorHz, 0f)
        assertEquals(.34f, live.motorDepth, 0f)
        assertEquals(shaped[3].malletPatch!!.resonatorQ, live.tubeQ, 0f)
        assertEquals(6 * live.attackFrames, live.attacks.size)
        assertTrue(live.attackFrames <= 3072)
        assertFalse(live.attacks.sliceArray(0 until live.attackFrames).contentEquals(
            live.attacks.sliceArray(live.attackFrames until 2 * live.attackFrames)
        ))
        val k2 = KitShareCodec.encode("MLT", MalletGenre.VIB_JAZZ.name, 53, MusicalScale.DORIAN, 118, "0B47", slots)
        assertTrue(KitShareCodec.isPortableCode("MLT", k2))
        assertNull(KitShareCodec.decode(k2)?.padSnapshot)
        val legacy = MalletBarSynth.generateLegacyMalletKit(MalletGenre.VIB_JAZZ, 53, MusicalScale.DORIAN, Random(seed), {})
        assertTrue(legacy.all { it.malletPatch?.renderVersion == 0 && it.malletPatch.vibMotorHz == null })
    }

    @Test
    fun coupledResonancesTransferEnergyAndKeepIndependentDamping() {
        val coupled = CoupledMalletModes(192000, 240.0, .48, 243.0, .061, 3.4)
        val dry = CoupledMalletModes(192000, 240.0, .48, 243.0, .061, 0.0)
        var transfer = 0.0
        for (tick in 0 until 96000) {
            val kick = if (tick == 0 || tick == 9600) 1.0 else 0.0
            coupled.step(kick)
            dry.step(kick)
            assertTrue(coupled.bar.isFinite() && coupled.tube.isFinite())
            transfer = max(transfer, abs(coupled.tube))
        }
        assertEquals(0.0, dry.tube, 0.0)
        assertTrue(transfer in 0.03..1.0)
        assertTrue(abs(coupled.bar) < .01 && abs(coupled.tube) < .01)
    }

    @Test
    fun modernMalletsShareCabinetButKeepPositionAndMotorIndependent() {
        val kit = MalletBarSynth.generateRandomMalletKit(
            MalletGenre.KAL_CLASSIC, random = Random(181), activePadIndices = emptySet()
        ).map { requireNotNull(it.malletPatch) }
        assertEquals(1, kit.map { it.cabinetSeed }.distinct().size)
        assertEquals(16, kit.map { it.seed }.distinct().size)
        assertEquals(KalimbaRenderer.bodyModes(kit.first()).drop(1).map { it.hz },
            KalimbaRenderer.bodyModes(kit.last()).drop(1).map { it.hz })
        for (instrument in listOf(MalletInstrument.KALIMBA, MalletInstrument.MUSIC_BOX)) {
            val patch = kit[4].copy(instrument = instrument, strikePosition = .12f)
            val soft = MalletBarSynth.renderPreviewAttack(patch, 46, 3072)
            val hard = MalletBarSynth.renderPreviewAttack(patch, 120, 3072)
            val shifted = MalletBarSynth.renderPreviewAttack(patch.copy(strikePosition = .43f), 120, 3072)
            assertEquals(3072, hard.size)
            assertFalse(hard.contentEquals(soft))
            assertFalse(hard.contentEquals(shifted))
            assertTrue(rms(hard, 0, hard.size) > rms(soft, 0, soft.size))
        }
        val vibe = kit[0].copy(instrument = MalletInstrument.VIBRAPHONE, vibMotorHz = 4.2f, vibMotorDepth = .32f)
        assertEquals(4.2f, vibe.copy(resonatorDetune = .96f).motorHz, 0f)
        assertEquals(.32f, vibe.motorDepth, 0f)
        assertEquals(0f, vibe.copy(vibMotorHz = 0f).motorHz, 0f)
        assertEquals(0f, vibe.copy(articulation = MalletArticulation.DEAD_STROKE).motorHz, 0f)
        assertTrue(VibraphoneRenderer.tubeModes(vibe.copy(resonatorDetune = .96f)).first().hz <
            VibraphoneRenderer.tubeModes(vibe).first().hz)
    }

    @Test
    fun extremeKalimbaHasPeakMarginAndPcmMatchesTheSharedFloatMaster() {
        val patch = MalletBarPatch(
            instrument = MalletInstrument.KALIMBA, fundamentalHz = 3520f, decayMs = 4000f,
            malletHardness = 1f, strikePosition = .08f, drive = 1f, buzzAmount = 1f,
            resonatorQ = 12f, resonatorMix = 1f, toneHz = 18000f, resonance = 6f,
            level = 1f, seed = 17, articulation = MalletArticulation.ROLL
        )
        val high = OfflineRenderRate.at(96000) { FloatRenderCapture.direct { MalletBarSynth.render(patch) } }
        val low = FloatRenderCapture.direct { MalletBarSynth.render(patch) }
        val expected = com.dedanche.sp404companion.core.usb.ExportRateConverter.halfRate(high, 1)
        expected[0] = 0f
        expected[expected.lastIndex] = 0f
        assertTrue(high.all { it.isFinite() && abs(it) <= .999f })
        val expectedGain = .999f / maxOf(.999f, expected.maxOf { abs(it) })
        assertTrue(low.contentEquals(FloatArray(expected.size) { expected[it] * expectedGain }))
        assertArrayEquals(ShortArray(low.size) { (low[it] * 32767f).roundToInt().toShort() }, MalletBarSynth.render(patch))
    }

    @Test
    fun musicBoxProfileSurvivesDecayAndDriveEditsAndLegacyRestore() {
        val legacy = MalletBarPatch(instrument = MalletInstrument.MUSIC_BOX, decayMs = 1750f, drive = .09f)
        val pad = KitPad(0, "Antique", ShortArray(0), malletPatch = legacy)
        val json = org.json.JSONObject(PadPatchStorage.encode(pad)!!)
        json.getJSONObject("data").getJSONObject("malletPatch").remove("musicBoxProfile")
        val restored = PadPatchStorage.restore(pad.copy(malletPatch = null), json.toString()).malletPatch!!
        assertEquals(MusicBoxProfile.ANTIQUE, restored.musicBoxProfile)
        val edited = restored.copy(decayMs = 900f, drive = .4f).validated()
        assertEquals(MusicBoxRenderer.boxModes(restored), MusicBoxRenderer.boxModes(edited))

        val antique = MalletBarSynth.generateRandomMalletKit(
            MalletGenre.MUB_ANTIQUE, random = Random(17), activePadIndices = emptySet()
        )
        assertTrue(antique.all { it.malletPatch?.musicBoxProfile == MusicBoxProfile.ANTIQUE })
    }

    @Test
    fun decayReportsT60AndVibraphoneTubeQStillControlsHighNotes() {
        val wood = MalletBarPatch(decayMs = 300f).validated()
        assertEquals(300f * ln(1000f), wood.decayT60Ms, .001f)
        assertEquals(5500f, wood.copy(decayMs = 1800f).validated().decayT60Ms, .01f)
        val vibe = wood.copy(instrument = MalletInstrument.VIBRAPHONE, fundamentalHz = 3520f)
        assertEquals(300f, vibe.decayT60Ms, .001f)
        val lowQ = VibraphoneRenderer.tubeModes(vibe.copy(resonatorQ = 1.5f)).first().t60
        val highQ = VibraphoneRenderer.tubeModes(vibe.copy(resonatorQ = 12f)).first().t60
        assertEquals(8.0, highQ / lowQ, 1e-6)
    }

    @Test
    fun liveMalletVelocityLayersKeepMusicalDynamicRange() {
        val soft = MalletPreviewSample.liveVelocityGain(46)
        val medium = MalletPreviewSample.liveVelocityGain(82)
        val hard = MalletPreviewSample.liveVelocityGain(120)
        assertTrue(soft > 0.0 && medium > soft && hard > medium)
        assertTrue(soft / hard < 0.75)
        assertTrue(hard / medium < 1.35)

        assertTrue(MalletBarPatch(instrument = MalletInstrument.BALAFON).buzzControlAvailable)
        assertTrue(MalletBarPatch(instrument = MalletInstrument.KALIMBA).buzzControlAvailable)
        assertTrue(MalletBarPatch(instrument = MalletInstrument.MARIMBA, buzzAmount = .72f).buzzControlAvailable)
        assertFalse(MalletBarPatch(instrument = MalletInstrument.XYLOPHONE).buzzControlAvailable)
        assertFalse(MalletBarPatch(instrument = MalletInstrument.CELESTA).buzzControlAvailable)
        assertFalse(MalletBarPatch(instrument = MalletInstrument.MUSIC_BOX).buzzControlAvailable)
        assertFalse(MalletBarPatch(instrument = MalletInstrument.VIBRAPHONE).buzzControlAvailable)
    }

    @Test
    fun malletCalibrationRatiosAndHighLowRateParityRemainDistinct() {
        val celesta = MalletBarPatch(
            instrument = MalletInstrument.CELESTA,
            fundamentalHz = 523.25f,
            decayMs = 1450f,
            malletHardness = .52f,
            strikePosition = .38f,
            seed = 523
        ).validated()
        val celRatios = CelestaRenderer.barModes(celesta).map { it.hz / celesta.fundamentalHz }
        assertTrue(celRatios[1] > 2.70 && celRatios[1] < 2.82)
        assertTrue(celRatios[2] > 5.30 && celRatios[2] < 5.50)

        val kalimba = MalletBarPatch(
            instrument = MalletInstrument.KALIMBA,
            fundamentalHz = 293.66f,
            decayMs = 1250f,
            malletHardness = .52f,
            seed = 293
        ).validated()
        val kalRatios = KalimbaRenderer.tineModes(kalimba).map { it.hz / kalimba.fundamentalHz }
        assertTrue(kalRatios[1] > 5.8 && kalRatios[1] < 6.35)
        assertTrue(kalRatios[2] > 16.0 && kalRatios[2] < 17.7)

        val musicBox = MalletBarPatch(
            instrument = MalletInstrument.MUSIC_BOX,
            fundamentalHz = 880f,
            decayMs = 1450f,
            malletHardness = .68f,
            seed = 880
        ).validated()
        val boxRatios = MusicBoxRenderer.combModes(musicBox).map { it.hz / musicBox.fundamentalHz }
        assertTrue(boxRatios[1] > 6.0 && boxRatios[1] < 6.35)
        assertTrue(boxRatios[2] > 16.8 && boxRatios[2] < 17.6)

        val vibraphone = MalletBarPatch(
            instrument = MalletInstrument.VIBRAPHONE,
            fundamentalHz = 440f,
            decayMs = 2600f,
            malletHardness = .36f,
            resonatorMix = .62f,
            resonatorQ = 6f,
            vibMotorHz = 4.2f,
            vibMotorDepth = .34f,
            seed = 440
        ).validated()
        val vibeRatios = VibraphoneRenderer.barModes(vibraphone).map { it.hz / vibraphone.fundamentalHz }
        assertTrue(vibeRatios[1] > 3.9 && vibeRatios[1] < 4.1)
        assertTrue(vibeRatios[2] > 9.7 && vibeRatios[2] < 10.0)

        for (instrument in MalletInstrument.entries) {
            val patch = when (instrument) {
                MalletInstrument.MARIMBA -> MalletBarPatch(instrument = instrument, fundamentalHz = 261.63f, decayMs = 420f, seed = 1)
                MalletInstrument.XYLOPHONE -> MalletBarPatch(instrument = instrument, fundamentalHz = 523.25f, decayMs = 90f, malletHardness = .88f, seed = 2)
                MalletInstrument.BALAFON -> MalletBarPatch(instrument = instrument, fundamentalHz = 293.66f, decayMs = 300f, buzzAmount = .72f, seed = 3)
                MalletInstrument.CELESTA -> celesta
                MalletInstrument.KALIMBA -> kalimba
                MalletInstrument.MUSIC_BOX -> musicBox
                MalletInstrument.VIBRAPHONE -> vibraphone
            }.validated()
            val low = FloatRenderCapture.direct { MalletBarSynth.render(patch) }
            val high = OfflineRenderRate.at(96000) { FloatRenderCapture.direct { MalletBarSynth.render(patch) } }
            assertTrue("$instrument 48 kHz render must be finite", low.all { it.isFinite() })
            assertTrue("$instrument 96 kHz render must be finite", high.all { it.isFinite() })
            assertTrue("$instrument 48 kHz preview must contain signal", rmsFloat(low) > 0.005)
            assertTrue("$instrument 96 kHz render must contain signal", rmsFloat(high, end = minOf(high.size, sr * 2)) > 0.005)
        }
    }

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

    private fun rmsFloat(pcm: FloatArray, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var sum = 0.0
        for (i in lo until hi) {
            val v = pcm[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / (hi - lo))
    }

    private fun dftMagnitude(pcm: ShortArray, hz: Double, start: Int, end: Int): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var re = 0.0
        var im = 0.0
        for (i in lo until hi) {
            val x = pcm[i] / 32768.0
            val ph = 2.0 * PI * hz * i / sr
            re += x * cos(ph)
            im += x * sin(ph)
        }
        return 2.0 * hypot(re, im) / (hi - lo)
    }

    private fun bandEnergy(pcm: ShortArray, lowHz: Double, highHz: Double, start: Int, end: Int): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        val hp = BiquadFilter(lowHz, sr, highPass = true)
        val lp = BiquadFilter(highHz, sr, highPass = false)
        var sum = 0.0
        for (i in 0 until hi) {
            val y = lp.process(hp.process(pcm[i] / 32768.0))
            if (i >= lo) sum += y * y
        }
        return sqrt(sum / (hi - lo))
    }

    @Test
    fun allSixteenGenresRenderClickFreeWithSilenceAndCancellation() {
        val rng = Random(4040)
        for (genre in MalletGenre.entries.filter { it != MalletGenre.ANY }) {
            val kit = MalletBarSynth.generateRandomMalletKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = rng,
                activePadIndices = setOf(0, 5, 10, 15)
            )
            assertEquals(16, kit.size)
            for (idx in setOf(0, 5, 10, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx too short: ${pcm.size}", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.01)
                val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
                assertTrue("$genre pad $idx DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.02)
            }
        }

        val silent = MalletBarSynth.render(MalletBarPatch(level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            MalletBarSynth.render(MalletBarPatch(decayMs = 600f)) {
                if (++checkpoints == 2) throw CancellationException("mlt cancel")
            }
            fail("MalletBarSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test
    fun marimbaFourToOneXylophoneThreeToOneAndBalafonMirlitonBuzzAreDistinct() {
        val f0 = 330.0
        val winStart = (0.005 * sr).toInt()
        val winEnd = (0.045 * sr).toInt()

        val marimba = MalletBarSynth.render(
            MalletBarPatch(
                instrument = MalletInstrument.MARIMBA,
                fundamentalHz = f0.toFloat(),
                decayMs = 450f,
                malletHardness = 0.50f,
                strikePosition = 0.31f,
                drive = 0f,
                seed = 101
            )
        )
        val m3 = dftMagnitude(marimba, f0 * 3.0, winStart, winEnd)
        val m4 = dftMagnitude(marimba, f0 * 4.0, winStart, winEnd)
        assertTrue("Marimba should emphasize 4x mode over 3x: m4=$m4 m3=$m3", m4 > m3 * 1.5)

        val xylo = MalletBarSynth.render(
            MalletBarPatch(
                instrument = MalletInstrument.XYLOPHONE,
                fundamentalHz = f0.toFloat(),
                decayMs = 200f,
                malletHardness = 0.88f,
                strikePosition = 0.28f,
                drive = 0f,
                seed = 102
            )
        )
        val x3 = dftMagnitude(xylo, f0 * 3.0, winStart, winEnd)
        val x4 = dftMagnitude(xylo, f0 * 4.0, winStart, winEnd)
        assertTrue("Xylophone should emphasize 3x mode over 4x: x3=$x3 x4=$x4", x3 > x4 * 1.5)

        val dryBalafon = MalletBarSynth.render(
            MalletBarPatch(
                instrument = MalletInstrument.BALAFON,
                fundamentalHz = f0.toFloat(),
                decayMs = 360f,
                malletHardness = 0.55f,
                buzzAmount = 0f,
                drive = 0f,
                seed = 103
            )
        )
        val buzzBalafon = MalletBarSynth.render(
            MalletBarPatch(
                instrument = MalletInstrument.BALAFON,
                fundamentalHz = f0.toFloat(),
                decayMs = 360f,
                malletHardness = 0.55f,
                buzzAmount = 0.78f,
                buzzThreshold = 0.08f,
                drive = 0f,
                seed = 103
            )
        )
        val dryBand = bandEnergy(dryBalafon, 1800.0, 4800.0, (0.015 * sr).toInt(), (0.12 * sr).toInt())
        val buzzBand = bandEnergy(buzzBalafon, 1800.0, 4800.0, (0.015 * sr).toInt(), (0.12 * sr).toInt())
        assertTrue("Balafon mirliton should boost 1.8-4.8 kHz buzz: buzz=$buzzBand dry=$dryBand", buzzBand > dryBand * 1.45)
    }

    @Test
    fun articulationsAndFloat32ExportWorkCleanly() {
        val single = MalletBarSynth.render(MalletBarPatch(instrument = MalletInstrument.MARIMBA, decayMs = 420f, articulation = MalletArticulation.SINGLE, seed = 202))
        val dead = MalletBarSynth.render(MalletBarPatch(instrument = MalletInstrument.MARIMBA, decayMs = 420f, articulation = MalletArticulation.DEAD_STROKE, seed = 202))
        val roll = MalletBarSynth.render(MalletBarPatch(instrument = MalletInstrument.MARIMBA, decayMs = 320f, articulation = MalletArticulation.ROLL, seed = 202))

        assertTrue("Dead stroke should decay faster than single hit", rms(dead, (0.12 * sr).toInt(), (0.28 * sr).toInt()) < rms(single, (0.12 * sr).toInt(), (0.28 * sr).toInt()) * 0.5)
        assertTrue("Roll should maintain energy around 90-140 ms", rms(roll, (0.09 * sr).toInt(), (0.14 * sr).toInt()) > 0.03)

        val patch = MalletBarPatch(instrument = MalletInstrument.BALAFON, fundamentalHz = 293.66f, buzzAmount = 0.6f, seed = 303).validated()
        val pad = KitPad(padIndex = 0, name = "BLF D4", pcm = MalletBarSynth.render(patch), malletPatch = patch)
        val floats = KitShaper.resolvePadFloatForExport(pad = pad, seed = 303)
        assertTrue("Float32 export empty", floats.size >= 4800)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test
    fun malletScaleRangeKeepsAll16NotesStrictlyAscendingAcrossPentatonicAndHighRoots() {
        for (genre in MalletGenre.entries.filter { it != MalletGenre.ANY }) {
            for (root in 36..47) {
                val kit = MalletBarSynth.generateRandomMalletKit(
                    genre = genre,
                    rootNote = root,
                    scale = MusicalScale.MINOR_PENTATONIC,
                    random = Random(777 + root),
                    activePadIndices = emptySet()
                )
                val freqs = kit.map { it.malletPatch!!.fundamentalHz }
                val notes = freqs.map { (69 + 12 * log2(it / 440.0)).roundToInt() }
                assertTrue("$genre root=$root must use the selected scale", notes.all {
                    Math.floorMod(it - root, 12) in MusicalScale.MINOR_PENTATONIC.intervals
                })
                if (genre.name.startsWith("MUB_")) assertTrue(notes.all { it in 55..96 })
                if (genre == MalletGenre.MUB_CLASSIC && root == 42) assertEquals(59, notes.first())
                for (i in 1 until freqs.size) {
                    assertTrue("$genre root=$root pad $i should strictly ascend: ${freqs[i - 1]} -> ${freqs[i]}", freqs[i] > freqs[i - 1] * 1.04f)
                }
            }
        }
    }

    @Test
    fun malletShareCodeRoundTripsAndAdditiveCowbellAndEmptyWavFormatsFallBackSafely() {
        val kit = MalletBarSynth.generateRandomMalletKit(
            genre = MalletGenre.MANDE_BALAFON,
            rootNote = 38,
            scale = MusicalScale.DORIAN,
            random = Random(404),
            activePadIndices = emptySet()
        )
        val slots = kit.mapIndexed { idx, pad -> PadSlotUi(idx, pad, isLocked = idx % 4 == 0) }
        val code = KitShareCodec.encode("MLT", MalletGenre.MANDE_BALAFON.name, 38, MusicalScale.DORIAN, 118, "0B47", slots)
        val decoded = KitShareCodec.decode(code)
        assertNotNull("MLT share code must decode cleanly", decoded)
        assertEquals("MLT", decoded!!.engineTag)
        assertEquals(MalletGenre.MANDE_BALAFON.name, decoded.genreName)
        assertEquals("0B47", decoded.seedHex)

        val cowbellPatch = AdditiveDrumSynth.randomPatch(DrumVoice.COWBELL, AdditiveDrumGenre.METALLIC_GONG, random = Random(99))
        assertEquals("Additive randomPatch(COWBELL) must not return KICK", DrumVoice.COWBELL, cowbellPatch.voice)

        val tempDir = Files.createTempDirectory("404boom_empty_fmt_test").toFile()
        try {
            val storage = LocalKitStorage(tempDir)
            storage.save(GeneratorUiState(exportWavFormats = emptySet()).toKitSaveRequest())
            val restored = requireNotNull(storage.load())
            assertEquals(setOf(WavBitFormat.PCM_16BIT), restored.exportWavFormats)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun malletTweakMutatePatchStorageAndGroovePatternsWorkCleanly() {
        // 1. PadPatchStorage JSON round-trip preserves all MalletBarPatch fields
        val balafonPatch = MalletBarPatch(
            instrument = MalletInstrument.BALAFON,
            fundamentalHz = 293.66f,
            decayMs = 148f,
            malletHardness = 0.64f,
            strikePosition = 0.29f,
            resonatorMix = 0.44f,
            resonatorQ = 3.6f,
            resonatorDetune = 1.008f,
            buzzAmount = 0.72f,
            buzzThreshold = 0.09f,
            woodDamping = 0.27f,
            toneHz = 9800f,
            resonance = 1.05f,
            drive = 0.18f,
            driveCharacter = DriveCharacter.TUBE_ASYMMETRIC,
            vintageMode = VintageMode.VINTAGE_12BIT,
            articulation = MalletArticulation.ROLL,
            level = 0.90f,
            seed = 777
        ).validated()
        val pad = KitPad(5, "BLF D4 R", ShortArray(0), malletPatch = balafonPatch)
        val encoded = PadPatchStorage.encode(pad)
        assertNotNull("MalletBarPatch should encode to JSON", encoded)
        val restored = PadPatchStorage.restore(pad.copy(malletPatch = null), encoded)
        assertEquals("MalletBarPatch round-trip mismatch", balafonPatch, restored.malletPatch)

        // 2. PadTweakEngine preserves " R" / " D" suffix on pitch tweak and couples TON->woodDamping, RES->resonatorQ
        val pitched = PadTweakEngine.applyPadTweak(pad, 2f, 1f, 1.15f, 0f, 0f, 0.5f, null, null) {}
        assertEquals("BLF E4 R", pitched.name)
        assertTrue("TON+ should reduce woodDamping", pitched.malletPatch!!.woodDamping < balafonPatch.woodDamping)
        assertTrue("RES+ should raise resonatorQ", pitched.malletPatch!!.resonatorQ > balafonPatch.resonatorQ)

        // 3. PadTweakEngine.mutatePad preserves buzz floor on buzzing pads and never resurrects buzz when set to 0%
        var lowBuzzPad = pad.copy(malletPatch = balafonPatch.copy(buzzAmount = 0.16f))
        val rng = Random(42)
        repeat(12) {
            lowBuzzPad = PadTweakEngine.mutatePad(lowBuzzPad, tab = MalletBarSynth.TAB, canChangeArticulation = false, rng = rng, newSeed = 100 + it) {}
            assertTrue("Mutating buzzing mallet must preserve >= 0.14f buzz floor", lowBuzzPad.malletPatch!!.buzzAmount >= 0.14f)
        }
        val mutedBuzzBalafon = pad.copy(malletPatch = balafonPatch.copy(buzzAmount = 0f))
        val mutatedMuted = PadTweakEngine.mutatePad(mutedBuzzBalafon, tab = MalletBarSynth.TAB, canChangeArticulation = false, rng = Random(99), newSeed = 500) {}
        assertEquals("Mutating a 0%-buzz Balafon must not resurrect buzz", 0f, mutatedMuted.malletPatch!!.buzzAmount, 1e-5f)

        // 4. Dedicated Mallet groove patterns keep ROLL steps properly spaced (no adjacent-step roll collisions)
        val rollGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = MalletBarSynth.TAB,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            malletGenre = MalletGenre.MARIMBA_ROLLS
        )
        assertEquals("MALLET ROLLS", rollGroove.name)
        for (i in 0 until rollGroove.steps.size - 1) {
            assertFalse(
                "MALLET_ROLL_GROOVE must not fire consecutive 16th rolls at step $i",
                rollGroove.steps[i].isNotEmpty() && rollGroove.steps[i + 1].isNotEmpty()
            )
        }
    }

    @Test
    fun celestaProfilesVelocityRollArticulationStorageAndTweakWorkCleanly() {
        // 1. Validate decay ceiling (4000 ms for CELESTA vs 1800 ms for wooden bars)
        val longCel = MalletBarPatch(
            instrument = MalletInstrument.CELESTA,
            fundamentalHz = 523.25f,
            decayMs = 3600f
        ).validated()
        assertEquals(3600f, longCel.decayMs, 1e-3f)

        // 2. Monotonic velocity response across 1, 32, 64, 96, 127 without clipping
        val base = longCel.copy(decayMs = 1100f, seed = 101)
        val vels = listOf(1, 32, 64, 96, 127)
        val peakRms = vels.map { v ->
            val pcm = MalletBarSynth.render(base, velocity = v)
            assertEquals("CEL vel=$v start click", 0, pcm.first().toInt())
            assertTrue("CEL vel=$v end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            assertTrue("CEL vel=$v should not rail", pcm.maxOf { abs(it.toInt()) } < 32000)
            rms(pcm, 0, minOf(pcm.size, (0.35 * sr).toInt()))
        }
        for (i in 1 until peakRms.size) {
            assertTrue("Celesta velocity must increase RMS monotonically: ${peakRms[i - 1]} -> ${peakRms[i]}", peakRms[i] > peakRms[i - 1])
        }

        // 3. ROLL crescendo avoids clipping even on long CEL_DREAMY decay; DEAD_STROKE damps faster than SINGLE
        val dreamyKit = MalletBarSynth.generateRandomMalletKit(
            genre = MalletGenre.CEL_DREAMY,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(303),
            activePadIndices = emptySet()
        )
        val singlePatch = dreamyKit[4].malletPatch!!
        val rollPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.ROLL), velocity = 127)
        assertTrue("CEL_DREAMY ROLL should stay below full scale: ${rollPcm.maxOf { abs(it.toInt()) }}", rollPcm.maxOf { abs(it.toInt()) } < 32500)
        assertTrue("CEL_DREAMY ROLL should sustain past 120 ms", rms(rollPcm, (0.12 * sr).toInt(), (0.24 * sr).toInt()) > 0.025)

        val singlePcm = MalletBarSynth.render(singlePatch, velocity = 127)
        val deadPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.DEAD_STROKE), velocity = 127)
        assertTrue("CEL DEAD_STROKE should decay faster than SINGLE", rms(deadPcm, (0.20 * sr).toInt(), (0.45 * sr).toInt()) < rms(singlePcm, (0.20 * sr).toInt(), (0.45 * sr).toInt()) * 0.45)

        // 4. PadPatchStorage JSON round-trip & PadTweakEngine keep buzz at 0% on Celesta
        val pad = dreamyKit[4]
        val encoded = PadPatchStorage.encode(pad)
        assertNotNull("CELESTA patch should encode cleanly", encoded)
        assertEquals(singlePatch, PadPatchStorage.restore(pad.copy(malletPatch = null), encoded).malletPatch)

        val tweaked = PadTweakEngine.applyPadTweak(pad, 2f, 1.1f, 1.05f, 0.1f, 0.2f, 0.3f, null, null) {}
        assertTrue("PIT+ should update CELESTA fundamentalHz", tweaked.malletPatch!!.fundamentalHz > singlePatch.fundamentalHz * 1.1f)
        val mutated = PadTweakEngine.mutatePad(pad, tab = MalletBarSynth.TAB, canChangeArticulation = false, rng = Random(55), newSeed = 999) {}
        assertEquals("Mutating CELESTA must keep buzzAmount at 0f", 0f, mutated.malletPatch!!.buzzAmount, 1e-5f)

        // 5. Resonator coupling strengthens fundamental (mode 0 phase-aligned with bodyModes) & arpeggio groove spacing
        val dryCel = MalletBarSynth.render(base.copy(resonatorMix = 0f), velocity = 127)
        val resCel = MalletBarSynth.render(base.copy(resonatorMix = 0.65f, resonatorQ = 5f), velocity = 127)
        assertTrue("Resonator box should reinforce CELESTA sustain without cancellation", rms(resCel, (0.08 * sr).toInt(), (0.35 * sr).toInt()) > rms(dryCel, (0.08 * sr).toInt(), (0.35 * sr).toInt()))

        val celGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = MalletBarSynth.TAB,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            malletGenre = MalletGenre.CEL_CONCERT
        )
        assertEquals("CELESTA ARP", celGroove.name)
    }

    @Test
    fun kalimbaProfilesMbiraBuzzArticulationAndTweakWorkCleanly() {
        // 1. Validate decay ceiling & cantilever brightness across Warm vs Bright
        val base = MalletBarPatch(
            instrument = MalletInstrument.KALIMBA,
            fundamentalHz = 293.66f,
            decayMs = 2400f,
            malletHardness = 0.55f,
            resonatorMix = 0.48f,
            seed = 777
        ).validated()
        assertEquals(2400f, base.decayMs, 1e-4f)

        val warm = MalletBarSynth.render(base.copy(malletHardness = 0.22f, toneHz = 6800f), velocity = 90)
        val bright = MalletBarSynth.render(base.copy(malletHardness = 0.85f, toneHz = 15200f), velocity = 127)
        val warmHi = bandEnergy(warm, 1400.0, 4800.0, 0, (0.045 * sr).toInt())
        val brightHi = bandEnergy(bright, 1400.0, 4800.0, 0, (0.045 * sr).toInt())
        assertTrue("Bright thumbnail pluck should have stronger 6x cantilever sparkle: bright=$brightHi warm=$warmHi", brightHi > warmHi * 1.4)

        // 2. Mbira bottle-cap/shell buzz boosts 1.8-4.8 kHz over clean Kalimba
        val dryMbira = MalletBarSynth.render(base.copy(buzzAmount = 0f), velocity = 127)
        val buzzMbira = MalletBarSynth.render(base.copy(buzzAmount = 0.72f, buzzThreshold = 0.09f), velocity = 127)
        val dryBand = bandEnergy(dryMbira, 1800.0, 4800.0, (0.015 * sr).toInt(), (0.14 * sr).toInt())
        val buzzBand = bandEnergy(buzzMbira, 1800.0, 4800.0, (0.015 * sr).toInt(), (0.14 * sr).toInt())
        assertTrue("KAL_MBIRA buzz should boost 1.8-4.8 kHz: buzz=$buzzBand dry=$dryBand", buzzBand > dryBand * 1.35)

        // 3. Kit generation, ROLL, DEAD_STROKE, round-trip & groove
        val kit = MalletBarSynth.generateRandomMalletKit(
            genre = MalletGenre.KAL_CLASSIC,
            rootNote = 60,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(88)
        )
        assertEquals(16, kit.size)
        val singlePatch = kit[4].malletPatch!!
        val singlePcm = MalletBarSynth.render(singlePatch, velocity = 127)
        val deadPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.DEAD_STROKE), velocity = 127)
        val rollPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.ROLL), velocity = 127)
        assertTrue("KAL DEAD_STROKE should decay faster than SINGLE", rms(deadPcm, (0.18 * sr).toInt(), (0.42 * sr).toInt()) < rms(singlePcm, (0.18 * sr).toInt(), (0.42 * sr).toInt()) * 0.45)
        assertTrue("KAL ROLL should sustain past 140 ms", rms(rollPcm, (0.14 * sr).toInt(), (0.26 * sr).toInt()) > 0.020)

        val encoded = PadPatchStorage.encode(kit[4])
        assertNotNull("KALIMBA patch should encode cleanly", encoded)
        assertEquals(singlePatch, PadPatchStorage.restore(kit[4].copy(malletPatch = null), encoded).malletPatch)

        val kalGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = MalletBarSynth.TAB,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            malletGenre = MalletGenre.KAL_CLASSIC
        )
        assertEquals("KALIMBA PLUCK", kalGroove.name)
    }

    @Test
    fun musicBoxProfilesBrokenDetuneArticulationAndTweakWorkCleanly() {
        // 1. Validate decay ceiling & crystal vs dark steel comb brightness
        val base = MalletBarPatch(
            instrument = MalletInstrument.MUSIC_BOX,
            fundamentalHz = 880.0f,
            decayMs = 2200f,
            malletHardness = 0.68f,
            resonatorMix = 0.42f,
            seed = 909
        ).validated()
        assertEquals(2200f, base.decayMs, 1e-4f)

        val dark = MalletBarSynth.render(base.copy(malletHardness = 0.34f, toneHz = 4400f), velocity = 90)
        val crystal = MalletBarSynth.render(base.copy(malletHardness = 0.86f, toneHz = 16500f), velocity = 127)
        val darkHi = bandEnergy(dark, 3000.0, 9000.0, 0, (0.045 * sr).toInt())
        val crystalHi = bandEnergy(crystal, 3000.0, 9000.0, 0, (0.045 * sr).toInt())
        assertTrue("Crystal music box should have brighter 6x steel sparkle: crystal=$crystalHi dark=$darkHi", crystalHi > darkHi * 1.5)

        // 2. Kit generation across MUB_BROKEN & MUB_CLASSIC, ROLL, DEAD_STROKE, round-trip & groove
        val kit = MalletBarSynth.generateRandomMalletKit(
            genre = MalletGenre.MUB_CLASSIC,
            rootNote = 67,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(91)
        )
        assertEquals(16, kit.size)
        val singlePatch = kit[4].malletPatch!!
        val singlePcm = MalletBarSynth.render(singlePatch, velocity = 127)
        val deadPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.DEAD_STROKE), velocity = 127)
        val rollPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.ROLL), velocity = 127)
        assertTrue("MUB DEAD_STROKE should decay faster than SINGLE", rms(deadPcm, (0.16 * sr).toInt(), (0.40 * sr).toInt()) < rms(singlePcm, (0.16 * sr).toInt(), (0.40 * sr).toInt()) * 0.45)
        assertTrue("MUB ROLL should sustain past 140 ms", rms(rollPcm, (0.14 * sr).toInt(), (0.26 * sr).toInt()) > 0.018)

        val encoded = PadPatchStorage.encode(kit[4])
        assertNotNull("MUSIC_BOX patch should encode cleanly", encoded)
        assertEquals(singlePatch, PadPatchStorage.restore(kit[4].copy(malletPatch = null), encoded).malletPatch)

        val mutated = PadTweakEngine.mutatePad(kit[4], tab = MalletBarSynth.TAB, canChangeArticulation = false, rng = Random(77), newSeed = 1234) {}
        assertEquals("Mutating MUSIC_BOX must keep buzzAmount at 0f", 0f, mutated.malletPatch!!.buzzAmount, 1e-5f)

        val mubGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = MalletBarSynth.TAB,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            malletGenre = MalletGenre.MUB_CLASSIC
        )
        assertEquals("MUSIC BOX", mubGroove.name)
    }

    @Test
    fun vibraphoneProfilesMotorTremoloArticulationAndTweakWorkCleanly() {
        val base = MalletBarPatch(
            instrument = MalletInstrument.VIBRAPHONE,
            fundamentalHz = 440.0f,
            decayMs = 2600f,
            malletHardness = 0.36f,
            resonatorMix = 0.62f,
            resonatorQ = 6.0f,
            resonatorDetune = 1.024f,
            seed = 612
        ).validated()
        assertEquals(2600f, base.decayMs, 1e-4f)

        val dark = MalletBarSynth.render(base.copy(malletHardness = 0.18f, toneHz = 3900f), velocity = 88)
        val bright = MalletBarSynth.render(base.copy(malletHardness = 0.78f, toneHz = 14200f), velocity = 127)
        val darkHi = bandEnergy(dark, 1400.0, 5200.0, 0, (0.045 * sr).toInt())
        val brightHi = bandEnergy(bright, 1400.0, 5200.0, 0, (0.045 * sr).toInt())
        assertTrue("Bright rattan vibes should have stronger 4x shimmer: bright=$brightHi dark=$darkHi", brightHi > darkHi * 1.5)

        val kit = MalletBarSynth.generateRandomMalletKit(
            genre = MalletGenre.VIB_JAZZ,
            rootNote = 53,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(61)
        )
        assertEquals(16, kit.size)
        val singlePatch = kit[4].malletPatch!!
        val singlePcm = MalletBarSynth.render(singlePatch, velocity = 127)
        val deadPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.DEAD_STROKE), velocity = 127)
        val rollPcm = MalletBarSynth.render(singlePatch.copy(articulation = MalletArticulation.ROLL), velocity = 127)
        assertTrue("VIB DEAD_STROKE should decay faster than SINGLE", rms(deadPcm, (0.20 * sr).toInt(), (0.45 * sr).toInt()) < rms(singlePcm, (0.20 * sr).toInt(), (0.45 * sr).toInt()) * 0.45)
        assertTrue("VIB ROLL should sustain past 150 ms", rms(rollPcm, (0.15 * sr).toInt(), (0.28 * sr).toInt()) > 0.020)

        val encoded = PadPatchStorage.encode(kit[4])
        assertNotNull("VIBRAPHONE patch should encode cleanly", encoded)
        assertEquals(singlePatch, PadPatchStorage.restore(kit[4].copy(malletPatch = null), encoded).malletPatch)

        val mutated = PadTweakEngine.mutatePad(kit[4], tab = MalletBarSynth.TAB, canChangeArticulation = false, rng = Random(33), newSeed = 5678) {}
        assertEquals("Mutating VIBRAPHONE must keep buzzAmount at 0f", 0f, mutated.malletPatch!!.buzzAmount, 1e-5f)

        val motorOff = kit[4].copy(malletPatch = singlePatch.copy(vibMotorHz = 0f))
        val mutatedMotorOff = PadTweakEngine.mutatePad(
            motorOff, MalletBarSynth.TAB, canChangeArticulation = false, rng = Random(1), newSeed = 1
        ) {}
        assertEquals(0f, mutatedMotorOff.malletPatch!!.motorHz, 0f)

        val midiNotes = kit.map { (69 + 12 * log2(it.malletPatch!!.fundamentalHz / 440.0)).roundToInt() }
        val vibGroove = AsciiGrooveSequencer.patternForTab(
            activeTab = MalletBarSynth.TAB,
            drumGenre = KitFlavor.BOOM_BAP,
            fmGenre = FmDrumGenre.ANY,
            modalGenre = ModalDrumGenre.ANY,
            chipGenre = ChipDrumGenre.ANY,
            additiveGenre = AdditiveDrumGenre.ANY,
            malletGenre = MalletGenre.VIB_JAZZ,
            malletNotes = midiNotes,
            malletRootNote = 53
        )
        assertEquals("VIBES CHORD", vibGroove.name)
        fun pitchClasses(step: Int) = vibGroove.steps[step].map { midiNotes[it] % 12 }.toSet()
        assertEquals(setOf(5, 8, 0), pitchClasses(0))
        assertEquals(setOf(10, 1, 5, 8), pitchClasses(6))
        assertEquals(setOf(0, 3, 7), pitchClasses(12))
    }

    @Test
    fun modalCoreRestartsAfterSilenceAndMalletPreviewDoesNotDoubleCountSharedPcm() {
        val core = ModalIdiophoneCore(48000, listOf(ModalIdiophoneCore.Mode(440.0, 0.015, 0.8)))
        var firstPeak = 0.0
        for (i in 0 until 24000) {
            val y = core.step(if (i == 0) 1.0 else 0.0)
            firstPeak = max(firstPeak, abs(y))
        }
        assertTrue(firstPeak > 0.01)
        assertEquals(0.0, core.step(0.0), 0.0)
        val rewake = core.step(1.0)
        assertTrue("ModalIdiophoneCore must wake cleanly after silent sleep", abs(rewake) > 0.005)

        val marimbaKit = KitShaper.shapeKit(
            MalletBarSynth.generateRandomMalletKit(
                MalletGenre.CONCERT_MARIMBA, random = Random(123), activePadIndices = emptySet()
            ),
            KitDynamicsMode.HARD_127, TailLimitMode.FULL, 123
        )
        val marimbaPad = marimbaKit[0]
        val marimbaPreview = requireNotNull(MalletPreviewSample.build(marimbaPad))
        assertSame(marimbaPad.pcm, marimbaPreview.pcm)
        assertEquals(marimbaPreview.attacks.size * 2L, marimbaPreview.bytes)

        val vibeKit = KitShaper.shapeKit(
            MalletBarSynth.generateRandomMalletKit(
                MalletGenre.VIB_JAZZ, random = Random(456), activePadIndices = emptySet()
            ),
            KitDynamicsMode.HARD_127, TailLimitMode.FULL, 456
        )
        val vibePad = vibeKit[0]
        val vibePreview = requireNotNull(MalletPreviewSample.build(vibePad))
        assertNotSame(vibePad.pcm, vibePreview.pcm)
        assertEquals(
            vibePreview.attacks.size * 2L + vibePreview.pcm.size * 2L,
            vibePreview.bytes
        )
        val rebuilt = KitShaper.recreatePad(vibePad) {}
        assertArrayEquals(vibePad.pcm, rebuilt.pcm)
    }

    @Test
    fun malletPreviewBuildsValidNativeParametersAcrossAllInstruments() {
        val genres = listOf(
            MalletGenre.CONCERT_MARIMBA,
            MalletGenre.ORCHESTRAL_XYLOPHONE,
            MalletGenre.MANDE_BALAFON,
            MalletGenre.CEL_CONCERT,
            MalletGenre.KAL_CLASSIC,
            MalletGenre.MUB_CLASSIC,
            MalletGenre.VIB_JAZZ
        )
        for (genre in genres) {
            val kit = KitShaper.shapeKit(
                MalletBarSynth.generateRandomMalletKit(
                    genre, random = Random(77), activePadIndices = emptySet()
                ),
                KitDynamicsMode.HARD_127, TailLimitMode.FULL, 77
            )
            val pad = kit[0]
            val preview = requireNotNull(MalletPreviewSample.build(pad)) {
                "Expected preview for $genre"
            }
            assertTrue(preview.attackFrames in 32..3072)
            assertEquals(6 * preview.attackFrames, preview.attacks.size)
            if (genre.instrument == MalletInstrument.VIBRAPHONE) {
                assertTrue(preview.tubeHz > 0f)
                assertTrue(preview.tubeQ in 1f..12f)
            } else {
                assertEquals(0f, preview.tubeHz, 0f)
                assertEquals(0f, preview.tubeQ, 0f)
            }
        }

        val vibeBase = KitShaper.shapeKit(
            MalletBarSynth.generateRandomMalletKit(
                MalletGenre.VIB_JAZZ, random = Random(88), activePadIndices = emptySet()
            ),
            KitDynamicsMode.HARD_127, TailLimitMode.FULL, 88
        )[0]
        for (rawQ in listOf(0.2f, 20f)) {
            val tweaked = vibeBase.copy(malletPatch = vibeBase.malletPatch!!.copy(resonatorQ = rawQ))
            val preview = requireNotNull(MalletPreviewSample.build(tweaked))
            assertTrue(preview.tubeHz > 0f)
            assertTrue("Clamped tubeQ $rawQ -> ${preview.tubeQ}", preview.tubeQ in 1f..12f)
        }
    }
}
