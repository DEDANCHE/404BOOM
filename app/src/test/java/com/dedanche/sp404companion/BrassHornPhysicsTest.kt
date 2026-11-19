package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.BrassArticulation
import com.dedanche.sp404companion.core.audio.BrassHornGenre
import com.dedanche.sp404companion.core.audio.BrassHornPatch
import com.dedanche.sp404companion.core.audio.BrassHornSynth
import com.dedanche.sp404companion.core.audio.BrassInstrument
import com.dedanche.sp404companion.core.audio.BrassMuteType
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class BrassHornPhysicsTest {
    private val sr = DrumSynth.SAMPLE_RATE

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

    private fun peakEnvelopeTimeSec(pcm: ShortArray, windowSamples: Int = 960): Double {
        if (pcm.size <= windowSamples) return 0.0
        var bestIdx = 0
        var bestRms = -1.0
        var i = 0
        while (i + windowSamples <= pcm.size) {
            val r = rms(pcm, i, i + windowSamples)
            if (r > bestRms) {
                bestRms = r
                bestIdx = i + windowSamples / 2
            }
            i += windowSamples / 4
        }
        return bestIdx.toDouble() / sr
    }

    @Test fun allEightBrassGenresRenderCleanNonSilentPads() {
        val genres = BrassHornGenre.entries.filter { it != BrassHornGenre.ANY }
        for ((gIdx, genre) in genres.withIndex()) {
            val kit = BrassHornSynth.generateRandomBrassKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(4040 + gIdx)
            )
            assertEquals("Genre $genre should produce 16 pads", 16, kit.size)
            for (pad in kit) {
                assertTrue("$genre/${pad.name} too short: ${pad.pcm.size}", pad.pcm.size >= 2400)
                val padRms = rms(pad.pcm)
                assertTrue("$genre/${pad.name} RMS $padRms out of range", padRms in 0.01..0.95)
                val dc = meanAbsDc(pad.pcm)
                assertTrue("$genre/${pad.name} DC offset too high: $dc", dc < 0.015)
                assertTrue(
                    "$genre/${pad.name} end click ${pad.pcm.last()}",
                    abs(pad.pcm.last().toInt()) < 32
                )
            }
        }
    }

    @Test fun burgersShockwaveBrightensWithVelocityAndBrassiness() {
        val basePatch = BrassHornPatch(
            rootMidi = 57, // A3
            instrument = BrassInstrument.TROMBONE,
            articulation = BrassArticulation.STAB,
            sectionDetuneCents = 0f,
            scoopSemis = 0f,
            flareCutoffHz = 6500f,
            brassiness = 0.85f,
            drive = 0f,
            roomMix = 0f,
            decayMs = 320f,
            level = 0.8f,
            seed = 101
        )
        val pianoPcm = BrassHornSynth.renderPad(basePatch, velocity = 42)
        val fortePcm = BrassHornSynth.renderPad(basePatch, velocity = 127)
        val hiPiano = bandEnergyRatio(pianoPcm, 1200.0)
        val hiForte = bandEnergyRatio(fortePcm, 1200.0)
        assertTrue(
            "Expected forte velocity to have brighter brass shockwave harmonics: pp=$hiPiano ff=$hiForte",
            hiForte > hiPiano * 1.25
        )

        val mellow = BrassHornSynth.renderPad(basePatch.copy(brassiness = 0.12f), velocity = 120)
        val blaring = BrassHornSynth.renderPad(basePatch.copy(brassiness = 0.96f), velocity = 120)
        val hiMellow = bandEnergyRatio(mellow, 1400.0)
        val hiBlaring = bandEnergyRatio(blaring, 1400.0)
        assertTrue(
            "Expected high brassiness to increase upper harmonics: mellow=$hiMellow blaring=$hiBlaring",
            hiBlaring > hiMellow * 1.20
        )
    }

    @Test fun instrumentsHaveDistinctAcousticSpectralProfiles() {
        fun renderInst(inst: BrassInstrument) = BrassHornSynth.renderPad(
            BrassHornPatch(
                rootMidi = 55, // G3
                instrument = inst,
                articulation = BrassArticulation.STAB,
                sectionDetuneCents = 0f,
                scoopSemis = 0f,
                flareCutoffHz = 6200f,
                brassiness = 0.72f,
                drive = 0f,
                roomMix = 0f,
                decayMs = 300f,
                level = 0.8f,
                seed = 77
            )
        )
        val trpt = renderInst(BrassInstrument.TRUMPET)
        val fhrn = renderInst(BrassInstrument.FRENCH_HORN)
        val tuba = renderInst(BrassInstrument.TUBA)

        val trptBright = bandEnergyRatio(trpt, 1200.0)
        val fhrnBright = bandEnergyRatio(fhrn, 1200.0)
        val tubaBright = bandEnergyRatio(tuba, 1200.0)

        assertTrue(
            "Expected Trumpet > French Horn > Tuba brightness: trpt=$trptBright fhrn=$fhrnBright tuba=$tubaBright",
            trptBright > fhrnBright && fhrnBright > tubaBright
        )
    }

    @Test fun harmonAndCupMutesShapeSpectrumPhysically() {
        val openPatch = BrassHornPatch(
            rootMidi = 60, // C4
            instrument = BrassInstrument.TRUMPET,
            muteType = BrassMuteType.OPEN,
            isMuted = false,
            sectionDetuneCents = 0f,
            scoopSemis = 0f,
            flareCutoffHz = 5600f,
            brassiness = 0.70f,
            drive = 0f,
            roomMix = 0f,
            decayMs = 320f,
            level = 0.8f,
            seed = 202
        )
        val openPcm = BrassHornSynth.renderPad(openPatch)
        // Legacy isMuted = true must automatically map to Harmon Stem-Out
        val harmonPcm = BrassHornSynth.renderPad(openPatch.copy(isMuted = true))
        val cupPcm = BrassHornSynth.renderPad(openPatch.copy(muteType = BrassMuteType.CUP_MUTE))

        val openLow = lowPassEnergyRatio(openPcm, 550.0)
        val harmonLow = lowPassEnergyRatio(harmonPcm, 550.0)
        val harmonNasal = bandEnergyRatio(harmonPcm, 1500.0, 4200.0)
        val openNasal = bandEnergyRatio(openPcm, 1500.0, 4200.0)

        assertTrue(
            "Harmon mute should strip low fundamental body (<550 Hz): open=$openLow harmon=$harmonLow",
            harmonLow < openLow * 0.60
        )
        assertTrue(
            "Harmon mute should concentrate energy in 1.5-4.2 kHz nasal cavity band: open=$openNasal harmon=$harmonNasal",
            harmonNasal > openNasal * 1.15
        )

        val openHi = bandEnergyRatio(openPcm, 2600.0)
        val cupHi = bandEnergyRatio(cupPcm, 2600.0)
        assertTrue(
            "Cup mute should roll off brilliance >2.6 kHz vs open bell: open=$openHi cup=$cupHi",
            cupHi < openHi * 0.75
        )
    }

    @Test fun swellPeaksLateAndFallDropsPitch() {
        val base = BrassHornPatch(
            rootMidi = 60, // C4 (~261.6 Hz)
            instrument = BrassInstrument.TROMBONE,
            sectionDetuneCents = 0f,
            scoopSemis = 0f,
            decayMs = 600f,
            attackMs = 12f,
            flareCutoffHz = 4800f,
            drive = 0f,
            roomMix = 0f,
            level = 0.8f,
            seed = 303
        )
        val staccato = BrassHornSynth.renderPad(base.copy(articulation = BrassArticulation.STACCATO_POP, decayMs = 220f))
        val swell = BrassHornSynth.renderPad(base.copy(articulation = BrassArticulation.SWELL_FP, decayMs = 680f))
        val tPop = peakEnvelopeTimeSec(staccato)
        val tSwell = peakEnvelopeTimeSec(swell)
        assertTrue(
            "Expected SWELL_FP to peak much later than STACCATO_POP: pop=${tPop}s swell=${tSwell}s",
            tSwell > tPop + 0.18
        )

        val stab = BrassHornSynth.renderPad(base.copy(articulation = BrassArticulation.STAB, decayMs = 460f))
        val fall = BrassHornSynth.renderPad(base.copy(articulation = BrassArticulation.FALL, fallSemis = -7f, decayMs = 460f))
        val c4Hz = Sub808Synth.midiToHz(60).toDouble()
        // Measure tail (220..360 ms): STAB stays on C4 while FALL has dropped well below C4
        val startTail = (0.22 * sr).toInt()
        val endTail = (0.36 * sr).toInt()
        val stabAtRoot = dftMagnitude(stab, c4Hz, startTail, endTail)
        val fallAtRoot = dftMagnitude(fall, c4Hz, startTail, endTail)
        assertTrue(
            "Expected FALL tail to leave root C4 pitch: stab=$stabAtRoot fall=$fallAtRoot",
            fallAtRoot < stabAtRoot * 0.55
        )
    }

    @Test fun boreWaveguideLocksExactMidiPitchAcrossAllAcousticInstruments() {
        val cases = listOf(
            BrassInstrument.TUBA to 36,       // C2 (65.4 Hz)
            BrassInstrument.BARI_SAX_HORN to 43, // G2 (98.0 Hz)
            BrassInstrument.FRENCH_HORN to 50,   // D3 (146.8 Hz)
            BrassInstrument.TROMBONE to 55,      // G3 (196.0 Hz)
            BrassInstrument.TRUMPET to 65        // F4 (349.2 Hz)
        )
        for ((inst, midi) in cases) {
            val pcm = BrassHornSynth.renderPad(
                BrassHornPatch(
                    rootMidi = midi,
                    instrument = inst,
                    articulation = BrassArticulation.STAB,
                    sectionDetuneCents = 0f,
                    scoopSemis = 0f,
                    decayMs = if (midi < 48) 520f else 360f,
                    attackMs = 10f,
                    drive = 0f,
                    roomMix = 0f,
                    level = 0.8f,
                    seed = 505
                )
            )
            val f0 = Sub808Synth.midiToHz(midi).toDouble()
            val fSharp = Sub808Synth.midiToHz(midi + 1).toDouble()
            val fFlat = Sub808Synth.midiToHz(midi - 1).toDouble()
            val start = (0.04 * sr).toInt()
            val end = ((if (midi < 48) 0.44 else 0.22) * sr).toInt().coerceAtMost(pcm.size)
            val mag0 = dftMagnitude(pcm, f0, start, end)
            val magNeighbor = maxOf(dftMagnitude(pcm, fSharp, start, end), dftMagnitude(pcm, fFlat, start, end))
            assertTrue(
                "$inst MIDI $midi failed pitch lock: f0=$mag0 neighbor=$magNeighbor",
                mag0 > magNeighbor * 3.0 && mag0 > 0.01
            )
        }
    }

    @Test fun float32ExportResolutionWorksForNewBrassEngine() {
        val patch = BrassHornPatch(
            rootMidi = 52,
            instrument = BrassInstrument.FRENCH_HORN,
            articulation = BrassArticulation.SWELL_FP,
            roomMix = 0.25f,
            decayMs = 380f,
            seed = 808
        ).validated()
        val pcm = BrassHornSynth.renderPad(patch)
        val pad = KitPad(padIndex = 0, name = "FHrn Swl E3", pcm = pcm, brassPatch = patch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 808,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export buffer empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
        val peak = floats.maxOf { abs(it) }
        assertTrue("Float32 export peak out of range: $peak", peak in 0.05f..1.05f)
    }

    @Test fun greyMoorerHarmonicBloomLagsFundamentalAndHallTailBloomsCleanly() {
        val patch = BrassHornPatch(
            rootMidi = 53, // F3
            instrument = BrassInstrument.FRENCH_HORN,
            articulation = BrassArticulation.STAB,
            sectionDetuneCents = 0f,
            scoopSemis = 0f,
            attackMs = 18f,
            decayMs = 340f,
            flareCutoffHz = 5200f,
            brassiness = 0.85f,
            drive = 0f,
            roomMix = 0f,
            level = 0.8f,
            seed = 909
        )
        val dry = BrassHornSynth.renderPad(patch)
        val earlyStart = (0.005 * sr).toInt()
        val earlyEnd = (0.025 * sr).toInt().coerceAtMost(dry.size)
        val bloomStart = (0.065 * sr).toInt()
        val bloomEnd = (0.145 * sr).toInt().coerceAtMost(dry.size)
        val earlyHi = bandEnergyRatio(dry.copyOfRange(earlyStart, earlyEnd), 1000.0)
        val bloomHi = bandEnergyRatio(dry.copyOfRange(bloomStart, bloomEnd), 1000.0)
        assertTrue(
            "Expected upper brass harmonics to bloom after fundamental attack: early=$earlyHi bloom=$bloomHi",
            bloomHi > earlyHi * 1.10
        )

        val hall = BrassHornSynth.renderPad(patch.copy(roomMix = 0.36f, decayMs = 220f))
        val dryShort = BrassHornSynth.renderPad(patch.copy(roomMix = 0f, decayMs = 220f))
        assertTrue(
            "Expected scoring hall tail to extend audible ambience cleanly: dry=${dryShort.size} hall=${hall.size}",
            hall.size >= dryShort.size && abs(hall.last().toInt()) < 32
        )
    }
}
