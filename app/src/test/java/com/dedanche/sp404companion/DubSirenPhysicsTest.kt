package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class DubSirenPhysicsTest {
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

    private fun bandEnergyRatio(pcm: ShortArray, cutoffHz: Double, highPass: Boolean): Double {
        val f1 = BiquadFilter(cutoffHz, sr, highPass = highPass)
        val f2 = BiquadFilter(cutoffHz, sr, highPass = highPass)
        var band = 0.0
        var total = 0.0
        for (s in pcm) {
            val x = s / 32768.0
            val y = f2.process(f1.process(x))
            band += y * y
            total += x * x
        }
        return if (total > 1e-12) sqrt(band / total) else 0.0
    }

    @Test fun allSixGenresAndAllSixModesRenderCleanlyWithZeroDcAndCancellation() {
        val rng = Random(1979)
        for (genre in DubSirenGenre.entries.filter { it != DubSirenGenre.ANY }) {
            val kit = DubSirenSynth.generateRandomSfxKit(genre, 38, MusicalScale.NATURAL_MINOR, rng, setOf(0, 3, 6, 9, 13))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 3, 6, 9, 13)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 2400)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                val level = rms(pcm)
                assertTrue("$genre pad $idx RMS out of range: $level", level in 0.008..0.85)
                val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
                assertTrue("$genre pad $idx DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
            }
        }

        // Zero-level silence
        val silent = DubSirenSynth.render(DubSirenPatch(level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        // Cancellation inside render loop
        var checkpoints = 0
        try {
            DubSirenSynth.render(DubSirenPatch(durationMs = 500f)) {
                if (++checkpoints == 2) throw CancellationException("sfx cancel")
            }
            fail("DubSirenSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun dispersiveSpringTankAndMultiHeadSpaceEchoShapeTailsDistinctly() {
        val dry = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.SPACE_ECHO_CHIRP,
                carrierHz = 520f,
                durationMs = 260f,
                springMix = 0f,
                tapeEchoMix = 0f,
                seed = 404
            )
        )
        val springLowDrip = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.SPACE_ECHO_CHIRP,
                carrierHz = 520f,
                durationMs = 260f,
                springMix = 0.78f,
                springDrip = 0.08f,
                tapeEchoMix = 0f,
                seed = 404
            )
        )
        val springHighDrip = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.SPACE_ECHO_CHIRP,
                carrierHz = 520f,
                durationMs = 260f,
                springMix = 0.78f,
                springDrip = 0.94f,
                tapeEchoMix = 0f,
                seed = 404
            )
        )
        assertTrue("Spring tank should extend tail past dry stab: dry=${dry.size} spring=${springHighDrip.size}", springHighDrip.size > dry.size + (0.20 * sr).toInt())
        assertFalse("springDrip should distinctly alter dispersive spring tank response", springLowDrip.contentEquals(springHighDrip))

        val singleHead = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.SPACE_ECHO_CHIRP,
                carrierHz = 440f,
                durationMs = 240f,
                springMix = 0f,
                tapeEchoMix = 0.72f,
                echoTimeMs = 190f,
                echoFeedback = 0.74f,
                echoMode = SpaceEchoMode.SINGLE_HEAD,
                seed = 707
            )
        )
        val tripleHead = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.SPACE_ECHO_CHIRP,
                carrierHz = 440f,
                durationMs = 240f,
                springMix = 0f,
                tapeEchoMix = 0.72f,
                echoTimeMs = 190f,
                echoFeedback = 0.74f,
                echoMode = SpaceEchoMode.TRIPLE_HEAD_DUB,
                seed = 707
            )
        )
        assertTrue("RE-201 Space Echo should extend tail cleanly", tripleHead.size > dry.size + (0.45 * sr).toInt())
        assertFalse("TRIPLE_HEAD_DUB should differ from SINGLE_HEAD", singleHead.contentEquals(tripleHead))
        assertTrue("Echo tail should finish without end click", abs(tripleHead.last().toInt()) < 32)
    }

    @Test fun dualRegimeLaserZapSeparatesSubBombFromDancehallLaser() {
        val subBomb = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.LASER_ZAP,
                carrierHz = 62f,
                modDepthSemi = 18f,
                durationMs = 480f,
                springMix = 0f,
                tapeEchoMix = 0f,
                cutoffHz = 2400f,
                drive = 0.15f,
                seed = 808
            )
        )
        val highLaser = DubSirenSynth.render(
            DubSirenPatch(
                mode = SirenWaveMode.LASER_ZAP,
                carrierHz = 880f,
                modDepthSemi = 22f,
                durationMs = 220f,
                springMix = 0f,
                tapeEchoMix = 0f,
                cutoffHz = 9800f,
                drive = 0.25f,
                seed = 808
            )
        )
        val subLowRatio = bandEnergyRatio(subBomb, 260.0, highPass = false)
        val laserHighRatio = bandEnergyRatio(highLaser, 1200.0, highPass = true)
        assertTrue("Sub-Bomb should concentrate energy below 260 Hz: ratio=$subLowRatio", subLowRatio > 0.65)
        assertTrue("Dancehall Laser should project bright high-frequency chirp energy: ratio=$laserHighRatio", laserHighRatio > 0.45)
    }

    @Test fun lfoShapesHornClusterRewindAndFloat32ExportWorkCleanly() {
        val baseSiren = DubSirenPatch(
            mode = SirenWaveMode.CLASSIC_SIREN,
            carrierHz = 480f,
            modRateHz = 6.5f,
            modDepthSemi = 12f,
            durationMs = 420f,
            springMix = 0.35f,
            tapeEchoMix = 0.35f,
            seed = 303
        )
        val sineSiren = DubSirenSynth.render(baseSiren.copy(lfoShape = SirenLfoShape.SINE))
        val fallSiren = DubSirenSynth.render(baseSiren.copy(lfoShape = SirenLfoShape.EXP_RAMP_DOWN))
        val sqrSiren = DubSirenSynth.render(baseSiren.copy(lfoShape = SirenLfoShape.SQUARE_SLEW))
        assertFalse(sineSiren.contentEquals(fallSiren))
        assertFalse(fallSiren.contentEquals(sqrSiren))

        val hornPatch = DubSirenPatch(
            mode = SirenWaveMode.HORN_RISER,
            carrierHz = 392f,
            durationMs = 540f,
            springMix = 0.45f,
            tapeEchoMix = 0.45f,
            seed = 908 // even seed engages selector double-pump airhorn
        ).validated()
        val hornPcm = DubSirenSynth.render(hornPatch)
        assertTrue("Airhorn cluster RMS too quiet", rms(hornPcm) > 0.04)

        val foghornPcm = DubSirenSynth.render(hornPatch.copy(carrierHz = 146.8f, seed = 909))
        assertTrue("Foghorn shockwave cluster RMS too quiet", rms(foghornPcm) > 0.04)
        assertFalse("Airhorn and Foghorn should render distinct acoustic clusters", hornPcm.contentEquals(foghornPcm))

        val rewindPatch = DubSirenPatch(
            mode = SirenWaveMode.TAPE_REWIND,
            carrierHz = 330f,
            modDepthSemi = 20f,
            durationMs = 620f,
            scaleSteps = listOf(0, 3, 7, 10),
            springMix = 0.38f,
            tapeEchoMix = 0.42f,
            seed = 910
        ).validated()
        val rewindPcm = DubSirenSynth.render(rewindPatch)
        assertTrue("Tape rewind RMS too quiet", rms(rewindPcm) > 0.03)

        val pad = KitPad(padIndex = 0, name = "Airhorn Blast", pcm = hornPcm, sfxPatch = hornPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 908,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 4800)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }
}
