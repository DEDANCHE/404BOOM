package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class Sub808PhysicsTest {
    private val sr = Sub808Synth.SAMPLE_RATE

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

    @Test fun allTwentyThreeGenresRenderClickFreeWithSilenceAndCancellation() {
        val rng = Random(8082026)
        for (genre in Sub808Genre.entries.filter { it != Sub808Genre.ANY }) {
            val patch = Sub808Synth.randomPatch(genre, 36, rng).validated()
            val pcm = Sub808Synth.render(patch)
            assertTrue("$genre empty", pcm.size >= 2400)
            assertEquals("$genre start click", 0, pcm.first().toInt())
            assertTrue("$genre end click: ${pcm.last()}", abs(pcm.last().toInt()) < 8)
            assertTrue("$genre too quiet", rms(pcm) > 0.02)
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$genre DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.02)
        }

        val silent = Sub808Synth.render(Sub808Patch(rootNote = 36, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            Sub808Synth.render(Sub808Patch(rootNote = 36, decayMs = 1200f)) {
                if (++checkpoints == 2) throw CancellationException("808 cancel")
            }
            fail("Sub808Synth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun trueSawReeseUnisonAcid303AccentLadderAndMaxxBassSubShapeWorkCleanly() {
        // 1. Saw Reese unison produces rich harmonic phasing above 120 Hz vs detuneCents=0
        val reeseBase = Sub808Patch(
            rootNote = 36,
            decayMs = 800f,
            sustainLevel = 0.85f,
            releaseMs = 120f,
            punchSemi = 0f,
            drive = 0.35f,
            toneHz = 3800f,
            waveShapeMix = 0.90f,
            subProtect = true
        )
        val monoSaw = Sub808Synth.render(reeseBase.copy(detuneCents = 0f))
        val reeseSaw = Sub808Synth.render(reeseBase.copy(detuneCents = 22f))
        val diffLen = minOf(monoSaw.size, reeseSaw.size)
        var diffSq = 0.0
        for (i in 0 until diffLen) {
            val d = (reeseSaw[i] - monoSaw[i]) / 32768.0
            diffSq += d * d
        }
        val diffRms = sqrt(diffSq / diffLen)
        assertTrue("True Saw Reese unison should create strong harmonic phasing (diffRms=$diffRms)", diffRms > 0.04)

        // 2. TB-303 Acid ladder filter: accent brightens transient squelch while preserving sub weight
        val acidBase = Sub808Patch(
            rootNote = 36,
            decayMs = 420f,
            sustainLevel = 0.30f,
            releaseMs = 90f,
            punchSemi = 4f,
            drive = 0.45f,
            toneHz = 480f,
            resonance = 4.6f,
            filterEnvSemi = 18f,
            filterDecayMs = 110f,
            waveShapeMix = 0.95f,
            ladderFilter = true,
            genre = Sub808Genre.ACID_303
        )
        val acidDry = Sub808Synth.render(acidBase.copy(accent = 0f))
        val acidAccented = Sub808Synth.render(acidBase.copy(accent = 0.80f))
        assertTrue(
            "TB-303 accent should brighten resonant attack sweep",
            highBandRatio(acidAccented, 900.0, 0, sr / 5) > highBandRatio(acidDry, 900.0, 0, sr / 5) * 1.12
        )
        assertTrue("Passband-compensated 303 ladder should preserve strong bass RMS", rms(acidAccented) > 0.08)

        // 3. subHarmonicShape adds MaxxBass harmonic presence even when subOsc == 0
        val cleanSub = Sub808Patch(
            rootNote = 36,
            decayMs = 600f,
            sustainLevel = 0.7f,
            punchSemi = 0f,
            drive = 0f,
            toneHz = 2400f,
            subOsc = 0f,
            secondHarmonic = 0f,
            thirdHarmonic = 0f
        )
        val pureSine = Sub808Synth.render(cleanSub.copy(subHarmonicShape = 0f))
        val maxxBass = Sub808Synth.render(cleanSub.copy(subHarmonicShape = 0.85f))
        assertTrue(
            "subHarmonicShape should project 2nd/3rd harmonics above fundamental even with subOsc=0",
            highBandRatio(maxxBass, 100.0, sr / 10, sr / 2) > highBandRatio(pureSine, 100.0, sr / 10, sr / 2) * 2.0
        )
    }

    @Test fun upgradedBassTexturesOrganDrawbarsAndFloat32ExportWorkCleanly() {
        val rng = Random(303808)
        for (genre in listOf(Sub808Genre.DONK_BOUNCE, Sub808Genre.AMAPIANO_LOG, Sub808Genre.TECHNO_RUMBLE, Sub808Genre.UK_GARAGE)) {
            val patch = Sub808Synth.randomPatch(genre, 36, rng).validated()
            val pcm = Sub808Synth.render(patch)
            assertTrue("$genre too quiet", rms(pcm) > 0.03)
            assertEquals("$genre start click", 0, pcm.first().toInt())
            assertTrue("$genre end click ${pcm.last()}", abs(pcm.last().toInt()) < 8)
            val tailStart = (pcm.size - 240).coerceAtLeast(0)
            val tailPeak = (tailStart until pcm.size).maxOf { abs(pcm[it].toInt()) } / 32768.0
            assertTrue("$genre stuck tail peak=$tailPeak", tailPeak < 0.002)
        }

        val acidPatch = Sub808Synth.randomPatch(Sub808Genre.ACID_303, 36, Random(303)).validated()
        assertTrue("ACID_303 randomPatch should enable accent", acidPatch.accent > 0.25f)
        val acidPcm = Sub808Synth.render(acidPatch)
        val pad = KitPad(padIndex = 0, name = "303 C2", pcm = acidPcm, sub808Patch = acidPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 303,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 4800)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun glideKeyTrackingVelocityScaledClicksChestBloomAndSlideKitPolishWorkCleanly() {
        // 1. Velocity-scaled beater click & chest bloom remain spike-free and expressive
        val punchy808 = Sub808Patch(
            rootNote = 36,
            decayMs = 700f,
            sustainLevel = 0.7f,
            punchSemi = 16f,
            punchDecayMs = 24f,
            drive = 0.55f,
            toneHz = 3600f,
            clickType = Sub808Click.TOP_KICK,
            clickLevel = 0.45f,
            velocitySens = 0.65f
        ).validated()
        val soft = Sub808Synth.render(punchy808, velocity = 36)
        val hard = Sub808Synth.render(punchy808, velocity = 127)
        assertTrue("Hard hit should exceed soft hit cleanly", rms(hard) > rms(soft) * 1.8)
        var maxAtkD2 = 0.0
        for (i in 2 until minOf(hard.size, 960)) {
            val d2 = abs((hard[i] - 2 * hard[i - 1] + hard[i - 2]) / 32768.0)
            if (d2 > maxAtkD2) maxAtkD2 = d2
        }
        assertTrue("Attack should remain spike-free (maxAtkD2=$maxAtkD2)", maxAtkD2 < 0.25)

        // 2. Glide key-tracking and Acid 303 / Trap Drill slide kit expressiveness
        val acidKit = Sub808KitGenerator.generateRandom808Kit(
            Sub808Genre.ACID_303, 36, MusicalScale.NATURAL_MINOR, Random(3031), activePadIndices = setOf(0, 12, 14)
        )
        assertTrue(
            "ACID_303 slide pad should carry elevated accent",
            acidKit[12].sub808Patch!!.accent >= acidKit[0].sub808Patch!!.accent
        )
        val riser = acidKit[14].pcm
        assertTrue("ACID_303 riser audible", rms(riser) > 0.04)
        assertEquals("ACID_303 riser start click", 0, riser.first().toInt())
        assertTrue("ACID_303 riser end click", abs(riser.last().toInt()) < 8)
    }

    @Test fun curatedPoolLowOctaveSubProtectRisersGroovesAndSmartKnobsWorkCleanly() {
        assertEquals(16, CuratedGenreSets.sub808.size)
        assertTrue(CuratedGenreSets.sub808.containsAll(listOf(
            Sub808Genre.ACID_303, Sub808Genre.DETROIT_REESE, Sub808Genre.ELECTRO_808,
            Sub808Genre.TECHNO_RUMBLE, Sub808Genre.UK_GARAGE
        )))

        // Low-octave C1 (MIDI 24) driven wavefold sub keeps clean fundamental while adding upper harmonics
        val c1Clean = Sub808Patch(
            rootNote = 24, decayMs = 900f, sustainLevel = 0.8f, drive = 0f,
            driveCharacter = DriveCharacter.WAVEFOLD, toneHz = 4500f,
            secondHarmonic = 0.35f, thirdHarmonic = 0.25f, subProtect = true
        ).validated()
        val c1Driven = c1Clean.copy(drive = 0.82f)
        val pcmClean = Sub808Synth.render(c1Clean)
        val pcmDriven = Sub808Synth.render(c1Driven)
        assertTrue(
            "Low-octave C1 subProtect should let 2nd/3rd harmonics saturate above 60 Hz",
            highBandRatio(pcmDriven, 120.0, sr / 10, sr / 2) > highBandRatio(pcmClean, 120.0, sr / 10, sr / 2) * 1.4
        )

        // Genre-specific 808 grooves and smart 808 knobs
        val drillGroove = AsciiGrooveSequencer.patternForTab(
            1, KitFlavor.RANDOM, FmDrumGenre.ANY, ModalDrumGenre.ANY, ChipDrumGenre.ANY,
            AdditiveDrumGenre.ANY, sub808Genre = Sub808Genre.TRAP_DRILL
        )
        assertEquals("808 DRILL", drillGroove.name)
        val acidGroove = AsciiGrooveSequencer.patternForTab(
            1, KitFlavor.RANDOM, FmDrumGenre.ANY, ModalDrumGenre.ANY, ChipDrumGenre.ANY,
            AdditiveDrumGenre.ANY, sub808Genre = Sub808Genre.ACID_303
        )
        assertEquals("808 ACID", acidGroove.name)

        val acidPad = KitPad(0, "303 C2", ShortArray(0), sub808Patch = Sub808Synth.randomPatch(Sub808Genre.ACID_303, 36, Random(303)))
        val acidKnobs = SynthKnobBank.knobsForPad(acidPad).map { it.id }
        assertTrue("Expected 808.res on ladderFilter pad: $acidKnobs", "808.res" in acidKnobs)

        val reesePad = KitPad(0, "REESE C2", ShortArray(0), sub808Patch = Sub808Synth.randomPatch(Sub808Genre.DETROIT_REESE, 36, Random(99)).copy(glideMs = 0f, glideFromNote = null))
        val reeseKnobs = SynthKnobBank.knobsForPad(reesePad).map { it.id }
        assertTrue("Expected 808.unison on detuned pad: $reeseKnobs", "808.unison" in reeseKnobs)
    }
}
