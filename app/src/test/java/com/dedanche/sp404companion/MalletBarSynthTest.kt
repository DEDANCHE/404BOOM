package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class MalletBarSynthTest {
    private val sr = MalletBarSynth.SAMPLE_RATE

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
    fun allEightGenresRenderClickFreeWithSilenceAndCancellation() {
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
        for (genre in listOf(MalletGenre.ORCHESTRAL_XYLOPHONE, MalletGenre.MANDE_BALAFON, MalletGenre.CONCERT_MARIMBA)) {
            val kit = MalletBarSynth.generateRandomMalletKit(
                genre = genre,
                rootNote = 43, // G2 -> G4 for Xylo (wide pentatonic span previously clamped top pads!)
                scale = MusicalScale.MINOR_PENTATONIC,
                random = Random(777),
                activePadIndices = emptySet()
            )
            val freqs = kit.map { it.malletPatch!!.fundamentalHz }
            for (i in 1 until freqs.size) {
                assertTrue("$genre pad $i should strictly ascend: ${freqs[i - 1]} -> ${freqs[i]}", freqs[i] > freqs[i - 1] * 1.04f)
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
            storage.save(GeneratorUiState(exportWavFormats = emptySet()))
            val restored = requireNotNull(storage.load())
            assertEquals(setOf(WavBitFormat.PCM_16BIT), restored.exportWavFormats)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
