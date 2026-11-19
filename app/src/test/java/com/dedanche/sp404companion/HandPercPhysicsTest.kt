package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class HandPercPhysicsTest {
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

    @Test fun allTenBodiesSixArticulationsAndTenGenresRenderClickFreeWithSilenceAndCancellation() {
        for (body in HandPercBody.entries) {
            val art = when (body) {
                HandPercBody.CUICA -> HandPercArticulation.SQUEEZE_BEND
                HandPercBody.SHAKER_GUIRO -> HandPercArticulation.SCRAPE
                else -> HandPercArticulation.OPEN
            }
            val pcm = HandPercSynth.render(HandPercPatch(body = body, articulation = art).validated())
            assertTrue("$body empty", pcm.size >= 1200)
            assertEquals("$body start click", 0, pcm.first().toInt())
            assertTrue("$body end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
            assertTrue("$body too quiet", rms(pcm) > 0.008)
            val meanAbs = abs(pcm.sumOf { it.toLong() }.toDouble() / pcm.size)
            assertTrue("$body DC offset too high: $meanAbs", meanAbs < 32767.0 * 0.025)
        }

        for (art in HandPercArticulation.entries) {
            val pcm = HandPercSynth.render(HandPercPatch(body = HandPercBody.CONGA, articulation = art).validated())
            assertTrue("$art too quiet", rms(pcm) > 0.008)
            assertEquals("$art start click", 0, pcm.first().toInt())
            assertTrue("$art end click", abs(pcm.last().toInt()) < 32)
        }

        val rng = Random(40499)
        for (genre in HandPercGenre.entries.filter { it != HandPercGenre.ANY }) {
            val kit = HandPercSynth.generateRandomPercKit(genre, 36, MusicalScale.NATURAL_MINOR, rng, setOf(0, 2, 6, 9, 12))
            assertEquals(16, kit.size)
            for (idx in setOf(0, 2, 6, 9, 12)) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 1200)
                assertEquals("$genre pad $idx start click", 0, pcm.first().toInt())
                assertTrue("$genre pad $idx end click: ${pcm.last()}", abs(pcm.last().toInt()) < 32)
                assertTrue("$genre pad $idx too quiet", rms(pcm) > 0.006)
            }
        }

        val silent = HandPercSynth.render(HandPercPatch(body = HandPercBody.CONGA, level = 0f))
        assertTrue(silent.all { it.toInt() == 0 })

        var checkpoints = 0
        try {
            HandPercSynth.render(HandPercPatch(body = HandPercBody.SURDO_TAMBORA, decayMs = 600f)) {
                if (++checkpoints == 2) throw CancellationException("lat cancel")
            }
            fail("HandPercSynth ignored cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, checkpoints)
        }
    }

    @Test fun congaSlapCajonBordoneraCuicaFormantsTimbaleCascaraAndFloatExportWorkCleanly() {
        // 1. Conga SLAP projects brighter cupped-palm crack than OPEN tone
        val congaBase = HandPercPatch(body = HandPercBody.CONGA, carrierHz = 210f, decayMs = 240f, slapSnap = 0.85f, seed = 101)
        val congaOpen = HandPercSynth.render(congaBase.copy(articulation = HandPercArticulation.OPEN))
        val congaSlap = HandPercSynth.render(congaBase.copy(articulation = HandPercArticulation.SLAP))
        assertTrue(
            "Conga SLAP should project brighter cupped-palm crack than OPEN",
            highBandRatio(congaSlap, 1200.0) > highBandRatio(congaOpen, 1200.0) * 1.25
        )

        // 2. Cajon SLAP sustains sympathetic bordonera snare wires past 25 ms vs OPEN bass
        val cajonBase = HandPercPatch(body = HandPercBody.CAJON, carrierHz = 115f, cavityHz = 92f, decayMs = 240f, slapSnap = 0.90f, seed = 202)
        val cajonOpen = HandPercSynth.render(cajonBase.copy(articulation = HandPercArticulation.OPEN))
        val cajonSlap = HandPercSynth.render(cajonBase.copy(articulation = HandPercArticulation.SLAP))
        assertTrue(
            "Cajon SLAP should sustain bordonera wire brightness past 25 ms",
            highBandRatio(cajonSlap, 2200.0, (sr * 0.025).toInt(), (sr * 0.095).toInt()) >
                highBandRatio(cajonOpen, 2200.0, (sr * 0.025).toInt(), (sr * 0.095).toInt()) * 1.6
        )

        // 3. Cuica stick-slip vocal formant arch responds strongly to squeezeSemi
        val cuicaBase = HandPercPatch(body = HandPercBody.CUICA, articulation = HandPercArticulation.SQUEEZE_BEND, carrierHz = 240f, decayMs = 280f, slapSnap = 0.55f, seed = 303)
        val cuicaFlat = HandPercSynth.render(cuicaBase.copy(squeezeSemi = 0f))
        val cuicaWhoop = HandPercSynth.render(cuicaBase.copy(squeezeSemi = 11f))
        assertFalse("Cuica whoop should respond to squeezeSemi", cuicaFlat.contentEquals(cuicaWhoop))
        assertTrue("Cuica should project formant mid-high energy", highBandRatio(cuicaWhoop, 700.0) > 0.30)

        // 4. Timbale Cascara (MUFFLED) switches to hollow brass-shell modes distinct from OPEN head
        val timbaleBase = HandPercPatch(body = HandPercBody.TIMBALE, carrierHz = 360f, decayMs = 220f, slapSnap = 0.80f, seed = 404)
        val timbaleOpen = HandPercSynth.render(timbaleBase.copy(articulation = HandPercArticulation.OPEN))
        val timbaleCascara = HandPercSynth.render(timbaleBase.copy(articulation = HandPercArticulation.MUFFLED))
        assertFalse("Timbale Cascara should differ from OPEN head", timbaleOpen.contentEquals(timbaleCascara))

        // 5. Guiro SCRAPE vs Shaker OPEN + Float32 export
        val guiroPatch = HandPercPatch(body = HandPercBody.SHAKER_GUIRO, articulation = HandPercArticulation.SCRAPE, carrierHz = 1100f, decayMs = 240f, beadDensity = 0.65f, seed = 505).validated()
        val guiroScrape = HandPercSynth.render(guiroPatch)
        val shakerOpen = HandPercSynth.render(guiroPatch.copy(articulation = HandPercArticulation.OPEN))
        assertFalse("Guiro SCRAPE should differ from Shaker OPEN", guiroScrape.contentEquals(shakerOpen))

        val pad = KitPad(padIndex = 6, name = "Guiro Scrape", pcm = guiroScrape, percPatch = guiroPatch)
        val floats = KitShaper.resolvePadFloatForExport(
            pad = pad,
            dynamics = KitDynamicsMode.HARD_127,
            tailLimit = TailLimitMode.FULL,
            seed = 505,
            masterColor = MasterColorMode.CLEAN
        )
        assertTrue("Float32 export empty", floats.size >= 2400)
        assertTrue("Float32 export contains NaN/Inf", floats.all { it.isFinite() })
    }

    @Test fun velocityAcousticRadiationCampanaMouthVsNeckAndPandeiroChinksWorkCleanly() {
        val congaPatch = HandPercPatch(
            body = HandPercBody.CONGA,
            articulation = HandPercArticulation.SLAP,
            carrierHz = 215f,
            decayMs = 220f,
            squeezeSemi = 4f,
            slapSnap = 0.85f,
            toneHz = 8200f,
            seed = 606
        ).validated()
        val soft = HandPercSynth.render(congaPatch, velocity = 36)
        val hard = HandPercSynth.render(congaPatch, velocity = 127)
        assertTrue("Hard conga slap should be louder than soft hit", rms(hard) > rms(soft) * 1.8)
        assertTrue(
            "Hard conga slap should radiate brighter upper energy than soft hit",
            highBandRatio(hard, 1400.0) > highBandRatio(soft, 1400.0) * 1.08
        )

        val campanaMouth = HandPercSynth.render(
            HandPercPatch(body = HandPercBody.CAMPANA_AGOGO, articulation = HandPercArticulation.OPEN, carrierHz = 580f, decayMs = 250f, seed = 707)
        )
        val campanaNeck = HandPercSynth.render(
            HandPercPatch(body = HandPercBody.CAMPANA_AGOGO, articulation = HandPercArticulation.SLAP, carrierHz = 580f, decayMs = 250f, seed = 707)
        )
        assertFalse("Campana mouth OPEN and neck SLAP should differ", campanaMouth.contentEquals(campanaNeck))

        val pandeiro = HandPercSynth.render(
            HandPercPatch(body = HandPercBody.PANDEIRO_FRAME, articulation = HandPercArticulation.HEEL_TOE, carrierHz = 195f, decayMs = 210f, beadDensity = 0.8f, seed = 808)
        )
        assertTrue("Pandeiro HEEL_TOE should project metallic platinela shimmer", highBandRatio(pandeiro, 1600.0) > 0.25)
        assertEquals(0, pandeiro.first().toInt())
        assertTrue(abs(pandeiro.last().toInt()) < 32)
    }

    @Test fun cuicaCleanReleaseShakerSwellVsChickTimbalePitchTrackAndGenreDistinctionHold() {
        // 1. Cuica releases cleanly past decayMs without lingering stick-slip buzz
        val cuica = HandPercSynth.render(
            HandPercPatch(body = HandPercBody.CUICA, articulation = HandPercArticulation.SQUEEZE_BEND, carrierHz = 240f, decayMs = 220f, squeezeSemi = 10f, seed = 901).validated()
        )
        val peakRms = rms(cuica, (sr * 0.04).toInt(), (sr * 0.18).toInt())
        val releaseStart = (sr * 0.34).toInt()
        if (cuica.size > releaseStart + 480) {
            assertTrue("Cuica tail should release cleanly past stroke end", rms(cuica, releaseStart, cuica.size) < peakRms * 0.20)
        }

        // 2. Maraca Chick (MUFFLED) is snappier in early 12 ms vs OPEN Cabasa/Ganza swell
        val shakerBase = HandPercPatch(body = HandPercBody.SHAKER_GUIRO, carrierHz = 1200f, decayMs = 120f, beadDensity = 0.80f, seed = 902)
        val maracaChick = HandPercSynth.render(shakerBase.copy(articulation = HandPercArticulation.MUFFLED))
        val cabasaSwell = HandPercSynth.render(shakerBase.copy(articulation = HandPercArticulation.OPEN))
        val chickEarlyRatio = rms(maracaChick, 0, (sr * 0.012).toInt()) / rms(maracaChick).coerceAtLeast(1e-6)
        val swellEarlyRatio = rms(cabasaSwell, 0, (sr * 0.012).toInt()) / rms(cabasaSwell).coerceAtLeast(1e-6)
        assertTrue("Maraca Chick early attack ratio ($chickEarlyRatio) should exceed OPEN swell ($swellEarlyRatio)", chickEarlyRatio > swellEarlyRatio * 1.15)

        // 3. Timbale rimshot tracks hembra vs macho carrierHz cleanly
        val timbaleLo = HandPercSynth.render(HandPercPatch(body = HandPercBody.TIMBALE, articulation = HandPercArticulation.SLAP, carrierHz = 280f, decayMs = 180f, seed = 903))
        val timbaleHi = HandPercSynth.render(HandPercPatch(body = HandPercBody.TIMBALE, articulation = HandPercArticulation.SLAP, carrierHz = 520f, decayMs = 180f, seed = 903))
        assertFalse("Timbale rimshot should track carrierHz", timbaleLo.contentEquals(timbaleHi))

        // 4. Distinct genre ensembles for Baile Funk, Timba, Merengue & root-anchored Pad 0 bass
        val samba = HandPercSynth.generateRandomPercKit(HandPercGenre.SAMBA_BATUCADA, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        val baile = HandPercSynth.generateRandomPercKit(HandPercGenre.BAILE_FUNK_RIO, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        val salsa = HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        val timba = HandPercSynth.generateRandomPercKit(HandPercGenre.TIMBA_TIMBALES, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        val cumbia = HandPercSynth.generateRandomPercKit(HandPercGenre.CUMBIA_COLOMBIA, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        val merengue = HandPercSynth.generateRandomPercKit(HandPercGenre.MERENGUE_BACHATA, 36, MusicalScale.NATURAL_MINOR, Random(77), emptySet())
        assertNotEquals(samba.map { it.name }, baile.map { it.name })
        assertNotEquals(salsa.map { it.name }, timba.map { it.name })
        assertNotEquals(cumbia.map { it.name }, merengue.map { it.name })
        val expectedRootHz = Sub808Synth.midiToHz(MusicalScale.subKickMidiNote(36))
        val pad0Midi = (69.0 + 12.0 * log2(samba[0].percPatch!!.carrierHz / 440.0)).roundToInt()
        assertEquals("Pad 0 bass should anchor to root pitch class", Math.floorMod(36, 12), Math.floorMod(pad0Midi, 12))
        assertTrue("Pad 0 bass should be near root sub Hz", abs(1200.0 * log2(samba[0].percPatch!!.carrierHz / expectedRootHz)) < 1205.0)
    }
}
