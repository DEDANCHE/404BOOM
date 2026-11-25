package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class ModalDrumPhysicsTest {
    private val sr = 48_000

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

    private fun highBandRatio(pcm: ShortArray, cutoffHz: Double, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        val hp1 = BiquadFilter(cutoffHz, sr, highPass = true)
        val hp2 = BiquadFilter(cutoffHz, sr, highPass = true)
        var high = 0.0
        var total = 0.0
        for (i in 0 until hi) {
            val x = pcm[i] / 32768.0
            val y = hp2.process(hp1.process(x))
            if (i >= lo) {
                high += y * y
                total += x * x
            }
        }
        return if (total > 1e-12) sqrt(high / total) else 0.0
    }

    @Test fun allElevenGenresRenderClickFreeWithZeroLevelSilenceAndCancellation() {
        val rng = Random(6060)
        for (genre in ModalDrumGenre.entries.filter { it != ModalDrumGenre.ANY }) {
            val kit = ModalDrumSynth.generateRandomModalKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 4, 8, 10, 15))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 2, 4, 8, 10, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.004)
                val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
                assertTrue("$genre pad $idx DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
            }
        }

        val silent = ModalDrumSynth.render(ModalDrumPatch(DrumVoice.KICK, 55f, 240f, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            ModalDrumSynth.render(ModalDrumPatch(DrumVoice.TOM, 110f, 500f)) {
                if (++checkpoints == 2) throw CancellationException("mdl cancel")
            }
            fail("ModalDrumSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun cubicHermiteWaveguideLocksExactPitchWithStiffnessDispersion() {
        for (hz in doubleArrayOf(110.0, 220.0, 329.63)) {
            val pcm = ModalDrumSynth.render(
                ModalDrumPatch(
                    voice = DrumVoice.PERC,
                    fundamentalHz = hz.toFloat(),
                    decayMs = 380f,
                    geometry = ModalGeometry.TUBE_HOLLOW,
                    exciter = ModalExciter.PLUCK_WAVEGUIDE,
                    waveguideMix = 1.0f,
                    waveguideFeedback = 0.992f,
                    waveguideDamp = 0.18f,
                    stiffness = 0.04f,
                    shellRoomMix = 0f,
                    drive = 0f,
                    seed = 777
                ).validated()
            )
            val start = (0.03 * sr).toInt()
            val end = (0.20 * sr).toInt()
            val mag0 = dftMagnitude(pcm, hz, start, end)
            val magUp = dftMagnitude(pcm, hz * 2.0.pow(1.0 / 12.0), start, end)
            val magDn = dftMagnitude(pcm, hz * 2.0.pow(-1.0 / 12.0), start, end)
            assertTrue(
                "Waveguide at $hz Hz failed exact pitch lock: f0=$mag0 up=$magUp dn=$magDn",
                mag0 > maxOf(magUp, magDn) * 2.2 && mag0 > 0.008
            )
        }
    }

    @Test fun hertzianMalletHardnessStrikePositionBowFrictionAndFloat32ExportWorkCleanly() {
        val baseBar = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = 260f,
            decayMs = 260f,
            geometry = ModalGeometry.BAR_MARIMBA,
            exciter = ModalExciter.MALLET_IMPULSE,
            shellRoomMix = 0f,
            drive = 0f,
            seed = 808
        )
        val softBar = ModalDrumSynth.render(baseBar.copy(malletHardness = 0.10f))
        val hardBar = ModalDrumSynth.render(baseBar.copy(malletHardness = 0.92f))
        val softHi = highBandRatio(softBar, 1400.0, 0, (0.04 * sr).toInt())
        val hardHi = highBandRatio(hardBar, 1400.0, 0, (0.04 * sr).toInt())
        assertTrue("Hard Hertzian mallet should brighten bar strike: soft=$softHi hard=$hardHi", hardHi > softHi * 1.20)

        val edgeStrike = ModalDrumSynth.render(baseBar.copy(strikePosition = 0.08f))
        val centerStrike = ModalDrumSynth.render(baseBar.copy(strikePosition = 0.48f))
        assertFalse("strikePosition should spatially reshape modal weights", edgeStrike.contentEquals(centerStrike))

        val bowedPatch = ModalDrumPatch(
            voice = DrumVoice.PERC,
            fundamentalHz = 220f,
            decayMs = 460f,
            geometry = ModalGeometry.BELL_BRONZE,
            exciter = ModalExciter.BOW_FRICTION,
            malletHardness = 0.65f,
            shellRoomMix = 0.22f,
            seed = 909
        ).validated()
        val bowedPcm = ModalDrumSynth.render(bowedPatch)
        assertTrue("Helmholtz stick-slip bowed bell RMS too quiet", rms(bowedPcm) > 0.025)

        val pad = KitPad(padIndex = 10, name = "Bowed Bronze", pcm = bowedPcm, modalPatch = bowedPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 909,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 4800)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }
}
