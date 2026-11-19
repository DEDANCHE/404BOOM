package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.ChordQuality
import com.dedanche.sp404companion.core.audio.ClubStabGenre
import com.dedanche.sp404companion.core.audio.ClubStabPatch
import com.dedanche.sp404companion.core.audio.ClubStabStyle
import com.dedanche.sp404companion.core.audio.ClubStabSynth
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageMode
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

class ClubStabPhysicsTest {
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

    @Test fun allEightClubStabGenresRenderCleanSixteenPadBanks() {
        val genres = ClubStabGenre.entries.filter { it != ClubStabGenre.ANY }
        for ((idx, genre) in genres.withIndex()) {
            val kit = ClubStabSynth.generateRandomClubStabKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(8100 + idx)
            )
            assertEquals(16, kit.size)
            for (pad in kit) {
                assertTrue("$genre/${pad.name} too short", pad.pcm.size >= 2400)
                val r = rms(pad.pcm)
                assertTrue("$genre/${pad.name} RMS $r out of range", r in 0.015..0.95)
                assertTrue("$genre/${pad.name} DC too high", meanAbsDc(pad.pcm) < 0.015)
                assertTrue("$genre/${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }
    }

    @Test fun allFiveClubStabStylesProduceDistinctHardwareCharacters() {
        val styles = listOf(
            ClubStabStyle.M1_ORGAN_2,
            ClubStabStyle.M1_HOUSE_PIANO,
            ClubStabStyle.JUNO_RAVE_STAB,
            ClubStabStyle.DEEP_RHODES_ORGAN,
            ClubStabStyle.FRENCH_DISCO_CHORD
        )
        val base = ClubStabPatch(
            rootMidi = 57,
            quality = ChordQuality.MIN7,
            cutoffHz = 4200f,
            decayMs = 280f,
            detuneCents = 14f,
            slapEchoMix = 0.18f,
            seed = 515
        )
        val outputs = styles.associateWith { st ->
            val pcm = ClubStabSynth.renderPad(base.copy(stabStyle = st, isFrenchPhased = st == ClubStabStyle.FRENCH_DISCO_CHORD))
            assertTrue("$st empty", pcm.size >= 2400)
            assertTrue("$st end click", abs(pcm.last().toInt()) < 32)
            pcm
        }
        for (i in styles.indices) {
            for (j in i + 1 until styles.size) {
                assertFalse(
                    "${styles[i]} and ${styles[j]} rendered identically",
                    outputs[styles[i]]!!.contentEquals(outputs[styles[j]]!!)
                )
            }
        }
    }

    @Test fun m1HousePianoBrightensWithVelocityAndFrenchPhaserModulates() {
        val piano = ClubStabPatch(
            rootMidi = 60,
            quality = ChordQuality.MIN7,
            stabStyle = ClubStabStyle.M1_HOUSE_PIANO,
            pianoHammer = 0.72f,
            cutoffHz = 6400f,
            decayMs = 300f,
            slapEchoMix = 0f,
            chorusMix = 0f,
            drive = 0f,
            seed = 202
        )
        val soft = ClubStabSynth.renderPad(piano, velocity = 45)
        val hard = ClubStabSynth.renderPad(piano, velocity = 127)
        val softHi = bandEnergyRatio(soft, 1400.0)
        val hardHi = bandEnergyRatio(hard, 1400.0)
        assertTrue(
            "Expected M1 House Piano to brighten strongly with velocity: soft=$softHi hard=$hardHi",
            hardHi > softHi * 1.20
        )

        val discoDry = ClubStabPatch(
            rootMidi = 57,
            quality = ChordQuality.MIN9,
            stabStyle = ClubStabStyle.FRENCH_DISCO_CHORD,
            isFrenchPhased = false,
            slapEchoMix = 0f,
            seed = 303
        )
        val unphased = ClubStabSynth.renderPad(discoDry)
        val phased = ClubStabSynth.renderPad(discoDry.copy(isFrenchPhased = true, phaserFeedback = 0.55f))
        assertFalse("6-stage feedback phaser should shape French Disco chord", unphased.contentEquals(phased))
    }

    @Test fun m1OrganSubDrawbarAndFloat32ExportWorkCleanly() {
        val orgPatch = ClubStabPatch(
            rootMidi = 57, // A3 = 220 Hz, 16' sub = 110 Hz
            quality = ChordQuality.MIN7,
            stabStyle = ClubStabStyle.M1_ORGAN_2,
            organMix = 1f,
            pianoHammer = 0f,
            detuneCents = 0f,
            cutoffHz = 12000f,
            resonanceQ = 0.707f,
            decayMs = 320f,
            slapEchoMix = 0f,
            drive = 0f,
            seed = 77
        ).validated()
        val pcm = ClubStabSynth.renderPad(orgPatch)
        val sub110 = dftMagnitude(pcm, 110.0, 960, 7680)
        val root220 = dftMagnitude(pcm, 220.0, 960, 7680)
        assertTrue("Expected real 16' sub drawbar: sub=$sub110 root=$root220", sub110 > root220 * 0.35 && sub110 > 0.015)

        val pad = KitPad(padIndex = 0, name = "M1Org A3m7", pcm = pcm, clubStabPatch = orgPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 77,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun s950VintageClockAndLeslieOrganAddAuthenticHardwareCharacter() {
        val raveClean = ClubStabPatch(
            rootMidi = 55,
            quality = ChordQuality.POWER_OCT,
            stabStyle = ClubStabStyle.JUNO_RAVE_STAB,
            vintageMode = VintageMode.CLEAN_16BIT,
            slapEchoMix = 0.25f,
            seed = 919
        )
        val cleanPcm = ClubStabSynth.renderPad(raveClean)
        val s950Pcm = ClubStabSynth.renderPad(raveClean.copy(vintageMode = VintageMode.VINTAGE_12BIT))
        assertFalse("Akai S950 12-bit variable-clock mode should differ from clean 16-bit", cleanPcm.contentEquals(s950Pcm))
        assertTrue("S950 tail click", abs(s950Pcm.last().toInt()) < 32)

        val orgDry = ClubStabPatch(
            rootMidi = 57,
            quality = ChordQuality.MIN7,
            stabStyle = ClubStabStyle.M1_ORGAN_2,
            chorusMix = 0f,
            slapEchoMix = 0f,
            seed = 44
        )
        val dryOut = ClubStabSynth.renderPad(orgDry)
        val leslieOut = ClubStabSynth.renderPad(orgDry.copy(chorusMix = 0.42f))
        assertFalse("Dual-rotor Leslie should modulate M1_ORGAN_2", dryOut.contentEquals(leslieOut))
        assertTrue("Leslie M1 tail click", abs(leslieOut.last().toInt()) < 32)
    }
}
