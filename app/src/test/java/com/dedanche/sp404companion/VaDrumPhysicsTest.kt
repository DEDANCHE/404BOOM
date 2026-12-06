package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class VaDrumPhysicsTest {
    private val sr = DrumSynth.SAMPLE_RATE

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

    @Test fun vaCaribbeanKitsAndRandomVoicesPreserveTheSixteenPadLayout() {
        for (flavor in listOf(KitFlavor.BELE, KitFlavor.GWO_KA)) {
            val kit = KitGenerator.generateRandomKit(
                flavor,
                36,
                MusicalScale.NATURAL_MINOR,
                Random(414),
                activePadIndices = emptySet()
            )
            assertEquals("$flavor pad count", 16, kit.size)
            assertEquals((0..15).toList(), kit.map { it.padIndex })
            assertTrue("$flavor missing drum patches", kit.all { it.drumPatch != null })

            for (voice in DrumVoice.entries) {
                val patch = DrumSynth.randomPatch(
                    voice,
                    flavor,
                    Random(4040 + voice.ordinal)
                )
                assertEquals("$flavor random $voice", voice, patch.voice)
                assertTrue("$flavor $voice pitch", patch.pitchHz in patch.voice.pitchRange)
            }
        }
    }

    @Test fun allElevenVoicesPercModesAndCoreFlavorsRenderClickFreeWithSilenceAndCancellation() {
        for (voice in DrumVoice.entries) {
            val pcm = DrumSynth.render(DrumPatch.default(voice).validated())
            assertTrue("$voice empty", pcm.size >= 1200)
            assertEquals("$voice start click", 0, pcm.first().toInt())
            assertTrue("$voice end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            assertTrue("$voice too quiet", rms(pcm) > 0.008)
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$voice DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
        }

        for (mode in PercMode.entries) {
            val pcm = DrumSynth.render(DrumPatch.default(DrumVoice.PERC).copy(percMode = mode).validated())
            assertTrue("$mode too quiet", rms(pcm) > 0.01)
            assertEquals("$mode start click", 0, pcm.first().toInt())
            assertTrue("$mode end click", abs(pcm.last().toInt()) < 32)
        }

        val rng = Random(808909)
        for (flavor in listOf(
            KitFlavor.ELECTRO_808, KitFlavor.HOUSE_909, KitFlavor.BOOM_BAP, KitFlavor.LOFI_CHILL,
            KitFlavor.ACID_RAVE, KitFlavor.TRAP_DRILL, KitFlavor.PHONK_DRIFT, KitFlavor.DANCEHALL_90S
        )) {
            val kit = KitGenerator.generateRandomKit(flavor, 36, MusicalScale.NATURAL_MINOR, rng, setOf(2, 3, 4, 6, 8, 11, 15))
            assertEquals(16, kit.size)
            for (idx in setOf(2, 3, 4, 6, 8, 11, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$flavor pad $idx empty", pcm.size >= 1200)
                assertEquals("$flavor pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$flavor pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$flavor pad $idx too quiet", rms(pcm) > 0.0065)
            }
        }

        val silent = DrumSynth.render(DrumPatch.default(DrumVoice.KICK).copy(level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            DrumSynth.render(DrumPatch.default(DrumVoice.CYMBAL).copy(decayMs = 500f)) {
                if (++checkpoints == 2) throw CancellationException("va cancel")
            }
            fail("DrumSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun bridgedTResonatorSustainsFullKickTailAndShapesKickSnareTomDistinctly() {
        val baseKick = DrumPatch(
            voice = DrumVoice.KICK,
            pitchHz = 52f,
            decayMs = 360f,
            sweep = 0.75f,
            pitchDecayMs = 28f,
            toneHz = 3200f,
            drive = 0.15f,
            seed = 808
        )
        val vco909 = DrumSynth.render(baseKick.copy(bridgeMix = 0f))
        val bridged808 = DrumSynth.render(baseKick.copy(bridgeMix = 1f))
        assertFalse("Bridged-T should differ from pure 909 diode VCO", vco909.contentEquals(bridged808))

        // Real 808 Bridged-T pole tracks decayMs=360ms instead of dying in ~50ms like a fixed-Q SVF
        val tailStart = (sr * 0.18).toInt()
        val tailEnd = (sr * 0.34).toInt()
        assertTrue(
            "Bridged-T 808 kick tail should sustain strong sub energy past 180 ms",
            rms(bridged808, tailStart, tailEnd) > 0.06
        )

        val snare0 = DrumSynth.render(DrumPatch.default(DrumVoice.SNARE).copy(bridgeMix = 0f, noise = 0.25f))
        val snare1 = DrumSynth.render(DrumPatch.default(DrumVoice.SNARE).copy(bridgeMix = 0.9f, noise = 0.25f))
        assertFalse("Dual Bridged-T snare shells should differ from VCO snare", snare0.contentEquals(snare1))

        val tom0 = DrumSynth.render(DrumPatch.default(DrumVoice.TOM).copy(bridgeMix = 0f))
        val tom1 = DrumSynth.render(DrumPatch.default(DrumVoice.TOM).copy(bridgeMix = 0.9f))
        assertFalse("Bridged-T tom should differ from Bessel VCO tom", tom0.contentEquals(tom1))
    }

    @Test fun schmittMetalBankDualVcaCymbalFilterSweepVintageModeAndFloatExportWorkCleanly() {
        val hatPatch = DrumPatch.default(DrumVoice.OPEN_HAT).copy(decayMs = 280f, toneHz = 15500f).validated()
        val hatPcm = DrumSynth.render(hatPatch)
        assertTrue("TR-808 Open Hat should project bright metallic energy", highBandRatio(hatPcm, 3800.0) > 0.50)

        val cymPatch = DrumPatch.default(DrumVoice.CYMBAL).copy(pitchHz = 4200f, decayMs = 420f).validated()
        val cymPcm = DrumSynth.render(cymPatch)
        assertTrue("TR-808 Dual-VCA Cymbal should project dense bronze energy", highBandRatio(cymPcm, 2800.0) > 0.45)

        val clapDry = DrumSynth.render(DrumPatch.default(DrumVoice.CLAP).copy(resonance = 0.8f, filterEnvSemi = 0f))
        val clap24Db = DrumSynth.render(DrumPatch.default(DrumVoice.CLAP).copy(resonance = 2.6f, filterEnvSemi = 18f))
        assertFalse("24 dB/oct OTA filter sweep should shape clap distinctly", clapDry.contentEquals(clap24Db))

        // Verify randomPatch preserves genre vintageMode (regression guard against CLEAN_16BIT clobber bug)
        val boomSnare = DrumSynth.randomPatch(DrumVoice.SNARE, KitFlavor.BOOM_BAP, Random(101))
        assertEquals("BOOM_BAP snare should preserve VINTAGE_12BIT", VintageMode.VINTAGE_12BIT, boomSnare.vintageMode)
        val lofiSnare = DrumSynth.randomPatch(DrumVoice.SNARE, KitFlavor.LOFI_CHILL, Random(102))
        assertEquals("LOFI_CHILL snare should preserve VINTAGE_12BIT", VintageMode.VINTAGE_12BIT, lofiSnare.vintageMode)

        // Gain linearity check for default VA kick
        val kickHi = DrumSynth.render(DrumPatch.default(DrumVoice.KICK).copy(level = 0.8f))
        val kickLo = DrumSynth.render(DrumPatch.default(DrumVoice.KICK).copy(level = 0.2f))
        assertEquals(4.0, rms(kickHi) / rms(kickLo), 0.03)

        val pad = KitPad(padIndex = 15, name = "909 Crash", pcm = cymPcm, drumPatch = cymPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 909,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun dualBridgedRimshotVelocitySnareDynamicsCowbellPulsesAndKitCoherenceWorkCleanly() {
        val rim0 = DrumSynth.render(DrumPatch.default(DrumVoice.RIMSHOT).copy(bridgeMix = 0f))
        val rim1 = DrumSynth.render(DrumPatch.default(DrumVoice.RIMSHOT).copy(bridgeMix = 0.85f))
        assertFalse("Dual Bridged-T rimshot should differ from pure modal rimshot", rim0.contentEquals(rim1))
        assertEquals(0, rim1.first().toInt())
        assertTrue(abs(rim1.last().toInt()) < 32)

        val snarePatch = DrumPatch.default(DrumVoice.SNARE).copy(velocityTone = 0.45f).validated()
        val softSnare = DrumSynth.render(snarePatch, velocity = 36)
        val hardSnare = DrumSynth.render(snarePatch, velocity = 127)
        assertTrue("Hard snare should be much louder than soft ghost hit", rms(hardSnare) > rms(softSnare) * 2.0)
        assertTrue(
            "Hard snare hit should open wire air brighter than soft ghost hit",
            highBandRatio(hardSnare, 3200.0) > highBandRatio(softSnare, 3200.0) * 1.05
        )

        val rawBell = DrumSynth.render(DrumPatch.default(DrumVoice.COWBELL).copy(bellDamping = 0f))
        val dampedBell = DrumSynth.render(DrumPatch.default(DrumVoice.COWBELL).copy(bellDamping = 0.9f))
        assertTrue(
            "Undamped 808 Schmitt-pulse cowbell should be brighter than heavily damped bell",
            highBandRatio(rawBell, 1800.0) > highBandRatio(dampedBell, 1800.0) * 1.08
        )

        val kit = KitGenerator.generateRandomKit(
            KitFlavor.BOOM_BAP, 36, MusicalScale.NATURAL_MINOR, Random(1200), activePadIndices = setOf(3, 4, 6, 12)
        )
        val ch = kit[4].drumPatch!!
        val oh = kit[6].drumPatch!!
        val pitchRatio = oh.pitchHz / ch.pitchHz
        assertTrue("Open Hat pitch should stay matched to Closed Hat register ($pitchRatio)", pitchRatio in 0.94f..1.06f)
        assertEquals("Open Hat should match Closed Hat vintageMode", ch.vintageMode, oh.vintageMode)
        assertEquals("Ghost Snare should match Main Snare vintageMode", kit[3].drumPatch!!.vintageMode, kit[12].drumPatch!!.vintageMode)
    }
}
