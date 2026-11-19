package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.ChordQuality
import com.dedanche.sp404companion.core.audio.ChordStabGenre
import com.dedanche.sp404companion.core.audio.ChordStabPatch
import com.dedanche.sp404companion.core.audio.ChordStabSynth
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PolyStackTimbre
import com.dedanche.sp404companion.core.audio.Sub808Synth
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

class ChordStabPhysicsTest {
    private val sr = ChordStabSynth.SAMPLE_RATE

    private fun rms(pcm: ShortArray, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var sum = 0.0
        for (i in lo until hi) {
            val s = pcm[i] / 32768.0
            sum += s * s
        }
        return sqrt(sum / (hi - lo))
    }

    private fun meanAbsDc(pcm: ShortArray): Double {
        if (pcm.isEmpty()) return 0.0
        var sum = 0.0
        for (s in pcm) sum += s / 32768.0
        return abs(sum / pcm.size)
    }

    private fun bandEnergyRatio(pcm: ShortArray, lowHz: Double, highHz: Double? = null): Double {
        if (pcm.isEmpty()) return 0.0
        val hp1 = BiquadFilter(lowHz, sr, highPass = true)
        val hp2 = BiquadFilter(lowHz, sr, highPass = true)
        val lp1 = highHz?.let { BiquadFilter(it, sr, highPass = false) }
        val lp2 = highHz?.let { BiquadFilter(it, sr, highPass = false) }
        var band = 0.0
        var total = 0.0
        for (s in pcm) {
            val x = s / 32768.0
            var y = hp2.process(hp1.process(x))
            if (lp1 != null && lp2 != null) y = lp2.process(lp1.process(y))
            band += y * y
            total += x * x
        }
        return if (total > 1e-12) sqrt(band / total) else 0.0
    }

    private fun lowPassEnergyRatio(pcm: ShortArray, cutoffHz: Double): Double {
        if (pcm.isEmpty()) return 0.0
        val lp1 = BiquadFilter(cutoffHz, sr, highPass = false)
        val lp2 = BiquadFilter(cutoffHz, sr, highPass = false)
        var low = 0.0
        var total = 0.0
        for (s in pcm) {
            val x = s / 32768.0
            val y = lp2.process(lp1.process(x))
            low += y * y
            total += x * x
        }
        return if (total > 1e-12) sqrt(low / total) else 0.0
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

    @Test fun allEightTimbresRenderDistinctCleanNonSilentStabs() {
        val base = ChordStabPatch(
            rootMidi = 57, // A3
            quality = ChordQuality.MIN9,
            decayMs = 360f,
            cutoffHz = 3600f,
            chorusMix = 0.30f,
            tapeEchoMix = 0.15f,
            noiseMix = 0.05f,
            drive = 0.18f,
            level = 0.85f,
            seed = 777
        )
        val rendered = PolyStackTimbre.entries.associateWith { timbre ->
            val pcm = ChordStabSynth.render(base.copy(timbre = timbre))
            assertTrue("$timbre too short: ${pcm.size}", pcm.size >= 4800)
            val r = rms(pcm)
            assertTrue("$timbre RMS $r out of range", r in 0.02..0.95)
            val dc = meanAbsDc(pcm)
            assertTrue("$timbre DC offset $dc too high", dc < 0.015)
            assertTrue("$timbre end click ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            pcm
        }
        // Verify distinct pairwise outputs across all 8 architectures
        val keys = rendered.keys.toList()
        for (i in keys.indices) {
            for (j in i + 1 until keys.size) {
                assertFalse(
                    "${keys[i]} and ${keys[j]} rendered identically",
                    rendered[keys[i]]!!.contentEquals(rendered[keys[j]]!!)
                )
            }
        }
    }

    @Test fun rhodesVelocityBarkAndInharmonicTinePhysics() {
        val ep = ChordStabPatch(
            rootMidi = 57, // A3 (220 Hz)
            quality = ChordQuality.MIN7,
            timbre = PolyStackTimbre.JAZZ_TAPE_RHODES,
            decayMs = 450f,
            unisonDetuneCents = 0f,
            chorusMix = 0f,
            tapeEchoMix = 0f,
            wowFlutter = 0f,
            cutoffHz = 7200f,
            filterEnvSemi = 6f,
            noiseMix = 0f,
            drive = 0f,
            transientPunch = 0f,
            level = 0.8f,
            seed = 404
        )
        val soft = ChordStabSynth.render(ep, velocity = 42)
        val hard = ChordStabSynth.render(ep, velocity = 127)
        val softHi = bandEnergyRatio(soft, 900.0)
        val hardHi = bandEnergyRatio(hard, 900.0)
        assertTrue(
            "Expected Rhodes high velocity to produce brighter magnetic bark & tine chime: soft=$softHi hard=$hardHi",
            hardHi > softHi * 1.25
        )
        // Verify inharmonic clamped-rod tine partial near 6.272 * 220 Hz = 1379.8 Hz during attack
        val tineHz = 220.0 * 6.272
        val tineMag = dftMagnitude(hard, tineHz, 240, 3600)
        val offMag = dftMagnitude(hard, 220.0 * 5.5, 240, 3600)
        assertTrue(
            "Expected Rhodes 6.272x inharmonic tine partial: tine=$tineMag off=$offMag",
            tineMag > offMag * 1.8
        )
    }

    @Test fun m1HouseOrganProducesReal16FootSubDrawbar() {
        val patch = ChordStabPatch(
            rootMidi = 57, // A3 (220 Hz) -> 16' sub = 110 Hz
            quality = ChordQuality.MIN7,
            timbre = PolyStackTimbre.M1_HOUSE_ORGAN,
            decayMs = 360f,
            unisonDetuneCents = 0f,
            chorusMix = 0f,
            tapeEchoMix = 0f,
            wowFlutter = 0f,
            cutoffHz = 12000f,
            filterEnvSemi = 0f,
            noiseMix = 0f,
            drive = 0f,
            transientPunch = 0f,
            level = 0.8f,
            seed = 123
        )
        val pcm = ChordStabSynth.render(patch)
        val sub110 = dftMagnitude(pcm, 110.0, 960, 7680)
        val fund220 = dftMagnitude(pcm, 220.0, 960, 7680)
        assertTrue(
            "Expected authentic M1 16' sub-octave drawbar at 110 Hz: sub=$sub110 fund=$fund220",
            sub110 > fund220 * 0.25 && sub110 > 0.015
        )
    }

    @Test fun orchHitIncludesTimpaniImpactAndMultiHeadTapeEchoExtendsTail() {
        val orch = ChordStabPatch(
            rootMidi = 60,
            quality = ChordQuality.POWER_OCT,
            timbre = PolyStackTimbre.BRASS_ORCH_HIT,
            decayMs = 320f,
            cutoffHz = 5600f,
            chorusMix = 0.2f,
            tapeEchoMix = 0f,
            noiseMix = 0.06f,
            drive = 0.15f,
            level = 0.85f,
            seed = 909
        )
        val hitPcm = ChordStabSynth.render(orch)
        val impactSlice = hitPcm.copyOfRange(0, minOf(hitPcm.size, (0.14 * sr).toInt()))
        val lowImpact = lowPassEnergyRatio(impactSlice, 140.0)
        assertTrue("Expected orchestral Timpani/sub punch (<140 Hz) on BRASS_ORCH_HIT: $lowImpact", lowImpact > 0.12)

        val dubDry = ChordStabPatch(
            rootMidi = 55,
            quality = ChordQuality.MIN9,
            timbre = PolyStackTimbre.DUB_TECHNO_CHORD,
            decayMs = 220f,
            tapeEchoMix = 0f,
            tapeEchoMs = 180f,
            seed = 303
        )
        val dubWet = dubDry.copy(tapeEchoMix = 0.62f)
        val dryPcm = ChordStabSynth.render(dubDry)
        val wetPcm = ChordStabSynth.render(dubWet)
        assertTrue(
            "Expected multi-head RE-201 tape echo to extend tail: dry=${dryPcm.size} wet=${wetPcm.size}",
            wetPcm.size > dryPcm.size + (0.25 * sr).toInt()
        )
    }

    @Test fun strummedRhodesPreservesFullTopNoteEnergyAndFloat32Export() {
        val strumPatch = ChordStabPatch(
            rootMidi = 52, // E3, MIN9 top note = F#4 (MIDI 66, ~370 Hz)
            quality = ChordQuality.MIN9,
            timbre = PolyStackTimbre.JAZZ_TAPE_RHODES,
            strumMs = 18f,
            decayMs = 380f,
            cutoffHz = 4800f,
            chorusMix = 0.25f,
            tapeEchoMix = 0.15f,
            seed = 616
        ).validated()
        val pcm = ChordStabSynth.render(strumPatch)
        val topNoteHz = Sub808Synth.noteToHz(66)
        // Top note enters around 4 * 18 ms = 72 ms; verify clear energy between 80..220 ms
        val topMag = dftMagnitude(pcm, topNoteHz, (0.08 * sr).toInt(), (0.22 * sr).toInt())
        assertTrue("Expected strummed top 9th voice to remain clearly audible: $topMag", topMag > 0.01)

        val pad = KitPad(padIndex = 0, name = "I Em9", pcm = pcm, chordPatch = strumPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 616,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 4800)
        assertTrue("Float32 export has non-finite values", floats.all { it.isFinite() })
    }

    @Test fun allElevenChordGenresGenerateClean16PadBanks() {
        val genres = ChordStabGenre.entries.filter { it != ChordStabGenre.ANY }
        for ((idx, g) in genres.withIndex()) {
            val kit = ChordStabSynth.generateRandomChordKit(g, 36, MusicalScale.NATURAL_MINOR, Random(5500 + idx))
            assertEquals(16, kit.size)
            for (pad in kit) {
                assertTrue("$g/${pad.name} empty", pad.pcm.size >= 2400)
                assertTrue("$g/${pad.name} RMS too low", rms(pad.pcm) > 0.01)
                assertTrue("$g/${pad.name} end click ${pad.pcm.last()}", abs(pad.pcm.last().toInt()) < 32)
            }
        }
    }

    @Test fun polyphonicPerVoiceVcfKeepsStrummedTopNotesBrightAndSpringLeslieWorkCleanly() {
        val junoBase = ChordStabPatch(
            rootMidi = 52,
            quality = ChordQuality.MIN9,
            timbre = PolyStackTimbre.JUNO_CHORUS_SAW,
            cutoffHz = 650f,
            filterEnvSemi = 32f,
            filterDecayMs = 40f,
            decayMs = 360f,
            chorusMix = 0f,
            tapeEchoMix = 0f,
            noiseMix = 0f,
            drive = 0f,
            seed = 707
        )
        val block = ChordStabSynth.render(junoBase.copy(strumMs = 0f))
        val strum = ChordStabSynth.render(junoBase.copy(strumMs = 20f))
        // At 80..130 ms, block chord's filter env has already decayed (2-3x tau), whereas strummed 5th note triggers a fresh bright VCF sweep!
        val lo = (0.080 * sr).toInt()
        val hi = (0.130 * sr).toInt()
        val blockHi = bandEnergyRatio(block.copyOfRange(lo, minOf(hi, block.size)), 1600.0)
        val strumHi = bandEnergyRatio(strum.copyOfRange(lo, minOf(hi, strum.size)), 1600.0)
        assertTrue(
            "Expected per-voice VCF on strummed chord to stay brighter at 80-130 ms: block=$blockHi strum=$strumHi",
            strumHi > blockHi * 1.25
        )

        val organDry = ChordStabSynth.render(
            ChordStabPatch(rootMidi = 57, timbre = PolyStackTimbre.M1_HOUSE_ORGAN, chorusMix = 0f, tapeEchoMix = 0f, seed = 88)
        )
        val organLeslie = ChordStabSynth.render(
            ChordStabPatch(rootMidi = 57, timbre = PolyStackTimbre.M1_HOUSE_ORGAN, chorusMix = 0.45f, tapeEchoMix = 0f, seed = 88)
        )
        assertFalse("Dual-rotor Leslie should modulate M1 organ", organDry.contentEquals(organLeslie))
        assertTrue("Leslie organ tail click", abs(organLeslie.last().toInt()) < 32)
    }
}
