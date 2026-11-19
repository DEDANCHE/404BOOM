package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class CircuitBentPhysicsTest {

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

    @Test fun allSixCircuitModesAndSixGenresRenderClickFreeWithSilenceAndCancellation() {
        for (mode in BentCircuitMode.entries) {
            val pcm = CircuitBentSynth.render(
                CircuitBentPatch(
                    mode = mode,
                    carrierHz = 240f,
                    clockStarve = 0.58f,
                    bendIntensity = 0.62f,
                    formantHz = 1180f,
                    decayMs = 240f,
                    seed = 8008
                ).validated()
            )
            assertTrue("$mode empty", pcm.size >= 2400)
            assertEquals("$mode start click", 0, pcm.first().toInt())
            assertTrue("$mode end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            assertTrue("$mode too quiet", rms(pcm) > 0.015)
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$mode DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
        }

        val rng = Random(5100)
        for (genre in CircuitBentGenre.entries.filter { it != CircuitBentGenre.ANY }) {
            val kit = CircuitBentSynth.generateRandomBentKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = rng,
                activePadIndices = setOf(0, 4, 8, 10, 11, 15)
            )
            assertEquals(16, kit.size)
            if (genre == CircuitBentGenre.GLITCH_TOY_PERC) {
                assertEquals(ChokeGroups.HATS, kit[10].muteGroup)
                assertEquals(ChokeGroups.HATS, kit[11].muteGroup)
            }
            for (idx in setOf(0, 4, 8, 10, 11, 15)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1800)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.01)
            }
        }

        val silent = CircuitBentSynth.render(CircuitBentPatch(level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            CircuitBentSynth.render(CircuitBentPatch(decayMs = 800f)) {
                if (++checkpoints == 2) throw CancellationException("bnt cancel")
            }
            fail("CircuitBentSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun lpcFormantSpeech556ApcSubharmonicsClockDroopAndBitArpRespondAccurately() {
        // 1. TI TMS5100 LPC-10 FORMANT_TOY_SPEECH responds to vocal-tract formantHz & bendIntensity
        val speechBase = CircuitBentPatch(
            mode = BentCircuitMode.FORMANT_TOY_SPEECH,
            carrierHz = 155f,
            clockStarve = 0.45f,
            bendIntensity = 0.65f,
            formantHz = 850f,
            decayMs = 300f,
            seed = 5100
        ).validated()
        val speechLowF = CircuitBentSynth.render(speechBase)
        val speechHighF = CircuitBentSynth.render(speechBase.copy(formantHz = 1850f))
        assertFalse("LPC vocal tract scaling should change vowel formant spectrum", speechLowF.contentEquals(speechHighF))

        // 2. Forrest Mims 556 Atari Punk Console CAPACITOR_SQUEAL responds to monostable dutyCycle & bendIntensity
        val apcBase = CircuitBentPatch(
            mode = BentCircuitMode.CAPACITOR_SQUEAL,
            carrierHz = 540f,
            clockStarve = 0.35f,
            bendIntensity = 0.85f,
            dutyCycle = 0.25f,
            decayMs = 240f,
            seed = 556
        ).validated()
        val apcNarrow = CircuitBentSynth.render(apcBase)
        val apcWide = CircuitBentSynth.render(apcBase.copy(dutyCycle = 0.78f))
        assertFalse("556 APC monostable dutyCycle should shift subharmonic division steps", apcNarrow.contentEquals(apcWide))

        // 3. CLOCK_DROOP responds to clockStarve andBIT_CRUSH_ARP steps through pitchSteps + Float32 export
        val droopClean = CircuitBentSynth.render(
            CircuitBentPatch(mode = BentCircuitMode.CLOCK_DROOP, carrierHz = 72f, clockStarve = 0.05f, decayMs = 200f, seed = 40106)
        )
        val droopStarved = CircuitBentSynth.render(
            CircuitBentPatch(mode = BentCircuitMode.CLOCK_DROOP, carrierHz = 72f, clockStarve = 0.92f, decayMs = 200f, seed = 40106)
        )
        assertFalse("clockStarve should sag Vdd rail and sample clock", droopClean.contentEquals(droopStarved))

        val arpPatch = CircuitBentPatch(
            mode = BentCircuitMode.BIT_CRUSH_ARP,
            carrierHz = 261.6f,
            clockStarve = 0.48f,
            bendIntensity = 0.72f,
            decayMs = 320f,
            pitchSteps = listOf(0, 3, 7, 12, 15),
            seed = 8088
        ).validated()
        val arpA = CircuitBentSynth.render(arpPatch)
        val arpB = CircuitBentSynth.render(arpPatch.copy(pitchSteps = listOf(0, 7, 14, 19)).validated())
        assertFalse("BIT_CRUSH_ARP should step through patch pitchSteps", arpA.contentEquals(arpB))

        val pad = KitPad(padIndex = 0, name = "BitArp C4", pcm = arpA, bentPatch = arpPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 8088,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })

        // 4. HybridKitGenerator integrates [CRD] in BOOMBAP_90S_HYBRID and [LAT] in DANCEHALL_90S_HYBRID
        val boomBapHyb = HybridKitGenerator.generateRandomHybridKit(
            genre = HybridKitGenre.BOOMBAP_90S_HYBRID,
            rootNote = 38,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(1993),
            activePadIndices = setOf(13)
        )
        assertNotNull("BOOMBAP_90S_HYBRID Pad 13 should route to [CRD] chordPatch", boomBapHyb[13].chordPatch)
        assertEquals(ChokeGroups.CHORDS, boomBapHyb[13].muteGroup)
        assertTrue(rms(boomBapHyb[13].pcm) > 0.01)

        val dancehallHyb = HybridKitGenerator.generateRandomHybridKit(
            genre = HybridKitGenre.DANCEHALL_90S_HYBRID,
            rootNote = 38,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(1994),
            activePadIndices = setOf(13)
        )
        assertNotNull("DANCEHALL_90S_HYBRID Pad 13 should route to [LAT] percPatch", dancehallHyb[13].percPatch)
        assertTrue(rms(dancehallHyb[13].pcm) > 0.01)
    }
}
