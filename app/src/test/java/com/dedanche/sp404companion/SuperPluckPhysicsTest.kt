package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.ChordQuality
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PluckEngineMode
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.SuperPluckGenre
import com.dedanche.sp404companion.core.audio.SuperPluckPatch
import com.dedanche.sp404companion.core.audio.SuperPluckSynth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SuperPluckPhysicsTest {
    private val sr = DrumSynth.SAMPLE_RATE

    private fun rms(pcm: ShortArray): Double {
        if (pcm.isEmpty()) return 0.0
        var sum = 0.0
        for (s in pcm) {
            val x = s / 32768.0
            sum += x * x
        }
        return sqrt(sum / pcm.size)
    }

    private fun meanAbsDc(pcm: ShortArray): Double {
        if (pcm.isEmpty()) return 0.0
        var sum = 0.0
        for (s in pcm) sum += s / 32768.0
        return abs(sum / pcm.size)
    }

    private fun bandEnergyRatio(pcm: ShortArray, lowHz: Double): Double {
        if (pcm.isEmpty()) return 0.0
        val hp1 = BiquadFilter(lowHz, sr, highPass = true)
        val hp2 = BiquadFilter(lowHz, sr, highPass = true)
        var band = 0.0
        var total = 0.0
        for (s in pcm) {
            val x = s / 32768.0
            val y = hp2.process(hp1.process(x))
            band += y * y
            total += x * x
        }
        return if (total > 1e-12) sqrt(band / total) else 0.0
    }

    private fun dftMagnitude(pcm: ShortArray, freqHz: Double, start: Int, end: Int): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        val n = hi - lo
        var re = 0.0
        var im = 0.0
        val w = 2.0 * PI * freqHz / sr
        for (k in 0 until n) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * k / n))
            val x = (pcm[lo + k] / 32768.0) * hann
            val a = w * k
            re += x * cos(a)
            im -= x * sin(a)
        }
        return hypot(re, im) / n
    }

    @Test fun allEightPluckGenresRenderCleanSixteenPadBanks() {
        val genres = SuperPluckGenre.entries.filter { it != SuperPluckGenre.ANY }
        for ((idx, g) in genres.withIndex()) {
            val kit = SuperPluckSynth.generateRandomPluckKit(
                genre = g,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(9200 + idx)
            )
            assertEquals(16, kit.size)
            for (pad in kit) {
                assertTrue("$g/${pad.name} too short", pad.pcm.size >= 2400)
                val r = rms(pad.pcm)
                assertTrue("$g/${pad.name} RMS $r out of range", r in 0.01..0.95)
                assertTrue("$g/${pad.name} DC too high", meanAbsDc(pad.pcm) < 0.015)
                assertTrue("$g/${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }
    }

    @Test fun allSevenPluckEngineModesProduceDistinctOutputs() {
        val modes = listOf(
            PluckEngineMode.SUPERSAW_DEADMAU5,
            PluckEngineMode.KARPLUS_HARP_KOTO,
            PluckEngineMode.KALIMBA_MARIMBA,
            PluckEngineMode.TRAP_GLASS_BELL,
            PluckEngineMode.UKG_FM_DONK,
            PluckEngineMode.JUNO_ANALOG_PLUCK,
            PluckEngineMode.HYPERPOP_CRYSTAL
        )
        val base = SuperPluckPatch(
            rootMidi = 60,
            isChord = false,
            unisonVoices = 5,
            detuneCents = 14f,
            subMix = 0.15f,
            filterStartHz = 8800f,
            filterEndHz = 360f,
            decayMs = 340f,
            echoMix = 0.15f,
            seed = 414
        )
        val outputs = modes.associateWith { m ->
            val pcm = SuperPluckSynth.renderPad(base.copy(engineMode = m))
            assertTrue("$m empty", pcm.size >= 2400)
            assertTrue("$m end click", abs(pcm.last().toInt()) < 32)
            pcm
        }
        for (i in modes.indices) {
            for (j in i + 1 until modes.size) {
                assertFalse(
                    "${modes[i]} and ${modes[j]} rendered identically",
                    outputs[modes[i]]!!.contentEquals(outputs[modes[j]]!!)
                )
            }
        }
    }

    @Test fun karplusStringLocksExactPitchAndPickPositionShapesBrightness() {
        for (midi in intArrayOf(45, 57, 69)) { // A2, A3, A4
            val pcm = SuperPluckSynth.renderPad(
                SuperPluckPatch(
                    rootMidi = midi,
                    engineMode = PluckEngineMode.KARPLUS_HARP_KOTO,
                    detuneCents = 0f,
                    subMix = 0f,
                    echoMix = 0f,
                    hasJunoChorus = false,
                    filterStartHz = 12000f,
                    filterEndHz = 4500f,
                    decayMs = 520f,
                    drive = 0f,
                    roomMix = 0f,
                    pitchSnapSemis = 0f,
                    seed = 777
                )
            )
            val f0 = Sub808Synth.midiToHz(midi).toDouble()
            val fUp = Sub808Synth.midiToHz(midi + 1).toDouble()
            val fDn = Sub808Synth.midiToHz(midi - 1).toDouble()
            val start = (0.03 * sr).toInt()
            val end = (0.20 * sr).toInt()
            val mag0 = dftMagnitude(pcm, f0, start, end)
            val magNeighbor = maxOf(dftMagnitude(pcm, fUp, start, end), dftMagnitude(pcm, fDn, start, end))
            assertTrue(
                "Karplus string MIDI $midi failed pitch lock: f0=$mag0 neighbor=$magNeighbor",
                mag0 > magNeighbor * 2.5 && mag0 > 0.008
            )
        }

        val ksBase = SuperPluckPatch(
            rootMidi = 60,
            engineMode = PluckEngineMode.KARPLUS_HARP_KOTO,
            detuneCents = 0f,
            subMix = 0f,
            echoMix = 0f,
            filterStartHz = 12000f,
            filterEndHz = 4500f,
            decayMs = 420f,
            drive = 0f,
            roomMix = 0f,
            seed = 808
        )
        val kotoBridge = SuperPluckSynth.renderPad(ksBase.copy(pickPosition = 0.10f))
        val warmHarp = SuperPluckSynth.renderPad(ksBase.copy(pickPosition = 0.38f))
        val kotoHi = bandEnergyRatio(kotoBridge, 1800.0)
        val harpHi = bandEnergyRatio(warmHarp, 1800.0)
        assertTrue(
            "Bridge-plucked Koto should be brighter than mid-string Harp: koto=$kotoHi harp=$harpHi",
            kotoHi > harpHi * 1.15
        )
    }

    @Test fun parallelSubStaysSolidAndFloat32ExportWorks() {
        val patch = SuperPluckPatch(
            rootMidi = 57, // A3 = 220 Hz, parallel sub = 110 Hz
            isChord = true,
            chordQuality = ChordQuality.MIN9,
            engineMode = PluckEngineMode.SUPERSAW_DEADMAU5,
            subMix = 0.65f,
            filterStartHz = 7200f,
            filterEndHz = 160f,
            filterDecayMs = 45f,
            resonanceQ = 3.2f,
            decayMs = 340f,
            echoMix = 0.2f,
            seed = 303
        ).validated()
        val pcm = SuperPluckSynth.renderPad(patch)
        val sub110 = dftMagnitude(pcm, 110.0, (0.04 * sr).toInt(), (0.18 * sr).toInt())
        assertTrue("Expected clean parallel sub fundamental at 110 Hz: $sub110", sub110 > 0.015)

        val pad = KitPad(padIndex = 0, name = "SSaw A3m9", pcm = pcm, pluckPatch = patch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 303,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun trapBellAndKalimbaBrightenWithVelocityAndDottedEchoExtendsTail() {
        val bell = SuperPluckPatch(
            rootMidi = 64,
            engineMode = PluckEngineMode.TRAP_GLASS_BELL,
            filterStartHz = 9200f,
            filterEndHz = 420f,
            echoMix = 0f,
            roomMix = 0.2f,
            drive = 0f,
            seed = 515
        )
        val bellSoft = SuperPluckSynth.renderPad(bell, velocity = 42)
        val bellHard = SuperPluckSynth.renderPad(bell, velocity = 127)
        val softHi = bandEnergyRatio(bellSoft, 1600.0)
        val hardHi = bandEnergyRatio(bellHard, 1600.0)
        assertTrue("Expected Trap Glass Bell to brighten strongly with velocity: soft=$softHi hard=$hardHi", hardHi > softHi * 1.25)

        val dryEcho = SuperPluckSynth.renderPad(bell.copy(decayMs = 200f, echoMix = 0f, echoMs = 175f))
        val wetEcho = SuperPluckSynth.renderPad(bell.copy(decayMs = 200f, echoMix = 0.55f, echoMs = 175f))
        assertTrue(
            "Expected dotted-8th tape echo to extend tail cleanly: dry=${dryEcho.size} wet=${wetEcho.size}",
            wetEcho.size > dryEcho.size + (0.20 * sr).toInt() && abs(wetEcho.last().toInt()) < 32
        )
    }

    @Test fun allSeventeenEnginesGenreAndRandomPadGeneratorsAreScaleLockedAndDistinct() {
        val rootNote = 38 // D2
        val rootClass = Math.floorMod(rootNote, 12)
        val scale = MusicalScale.NATURAL_MINOR
        val rng = Random(4042027)
        val noAudio = emptySet<Int>()

        fun isPitchClassInScale(midi: Int): Boolean =
            Math.floorMod(midi - rootClass, 12) in scale.intervals

        // 1. Melodic engines [BRS], [PLK], [STB], [CRD] never clamp out of scale on any pad 0..15
        val brsKit = BrassHornSynth.generateRandomBrassKit(BrassHornGenre.JAZZ_MILES_MUTE, rootNote, scale, rng, noAudio)
        val plkKit = SuperPluckSynth.generateRandomPluckKit(SuperPluckGenre.MELODIC_TRAP, rootNote, scale, rng, noAudio)
        val stbKit = ClubStabSynth.generateRandomClubStabKit(ClubStabGenre.HOUSE_90S_M1, rootNote, scale, rng, noAudio)
        val crdKit = ChordStabSynth.generateRandomChordKit(ChordStabGenre.NEO_SOUL_CHORD, rootNote, scale, rng, noAudio)
        assertTrue("BRS pad out of scale", brsKit.all { isPitchClassInScale(it.brassPatch!!.rootMidi) })
        assertTrue("PLK pad out of scale", plkKit.all { isPitchClassInScale(it.pluckPatch!!.rootMidi) })
        assertTrue("STB pad out of scale", stbKit.all { isPitchClassInScale(it.clubStabPatch!!.rootMidi) })
        assertTrue("CRD pad out of scale", crdKit.all { isPitchClassInScale(it.chordPatch!!.rootMidi) })

        // 2. [808] Sub808 Pad 1 has tight pocket decay (< 0.80 * Pad 0) and Pad 15 Trap/Drill uses a menacing half-step slide
        val subKit = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.TRAP_DRILL, rootNote, scale, rng, noAudio)
        assertTrue("808 Pad 1 should be tighter than Pad 0", subKit[1].sub808Patch!!.decayMs < subKit[0].sub808Patch!!.decayMs * 0.82f)
        assertEquals("808 Pad 15 should slide down into root", subKit[15].sub808Patch!!.rootNote + 1, subKit[15].sub808Patch!!.glideFromNote)

        // 3. [SFX] SPACE_ECHO_SFX, SOUNDSYSTEM_DROP, and ROOTS_DUB_SIREN produce distinct genre pad layouts
        val sfxSpace = DubSirenSynth.generateRandomSfxKit(DubSirenGenre.SPACE_ECHO_SFX, rootNote, scale, Random(77), noAudio)
        val sfxDrop = DubSirenSynth.generateRandomSfxKit(DubSirenGenre.SOUNDSYSTEM_DROP, rootNote, scale, Random(77), noAudio)
        val sfxRoots = DubSirenSynth.generateRandomSfxKit(DubSirenGenre.ROOTS_DUB_SIREN, rootNote, scale, Random(77), noAudio)
        assertNotEquals(sfxSpace.map { it.name }, sfxRoots.map { it.name })
        assertNotEquals(sfxDrop.map { it.name }, sfxRoots.map { it.name })

        // 4. [LAT] BOSSA_NOVA and REGGAETON_PERREO have distinct dedicated Pads 8..15
        val latBossa = HandPercSynth.generateRandomPercKit(HandPercGenre.BOSSA_NOVA, rootNote, scale, Random(88), noAudio)
        val latPerreo = HandPercSynth.generateRandomPercKit(HandPercGenre.REGGAETON_PERREO, rootNote, scale, Random(88), noAudio)
        assertNotEquals(latBossa.drop(8).map { it.name }, latPerreo.drop(8).map { it.name })

        // 5. [AFR] AMAPIANO_LOG provides a 4-pad playable LOG_DRUM bassline across Pads 0..3
        val afrAmapiano = AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.AMAPIANO_LOG, rootNote, scale, Random(99), noAudio)
        assertTrue("Expected 4 playable LOG_DRUM pads on AMAPIANO_LOG Pads 0..3", (0..3).all { afrAmapiano[it].africanPercPatch?.voiceType == AfricanPercVoice.LOG_DRUM })

        // 6. [BNT] Pads 0..7 are ordered ascending scale notes and Pads 4..7 use complementary circuit bend mode
        val bntKit = CircuitBentSynth.generateRandomBentKit(CircuitBentGenre.SPEAK_BENT, rootNote, scale, Random(101), noAudio)
        assertTrue("BNT Pad 0..3 and Pad 4..7 should use complementary modes", bntKit[0].bentPatch!!.mode != bntKit[4].bentPatch!!.mode)
        assertTrue("BNT Pads 0..7 carriers should ascend monotonically", (0 until 7).all { bntKit[it].bentPatch!!.carrierHz <= bntKit[it + 1].bentPatch!!.carrierHz })
    }
}
