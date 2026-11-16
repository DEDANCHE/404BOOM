package com.dedanche.sp404companion
import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class PercussionBankFixesTest {
    private fun noteClass(hz: Float): Int {
        val midi = 69 + 12 * log2(hz.toDouble() / 440)
        assertEquals("Not a scale note: " + hz, midi.roundToInt().toDouble(), midi, 0.0001)
        return Math.floorMod(midi.roundToInt(), 12)
    }
    @Test fun melodicPercussionKeepsScaleAndRegisterAcrossRootsAndScales() {
        for (root in 28..39) for (scale in MusicalScale.entries) for (seed in 1..8) {
            val allowed = scale.intervals.map { Math.floorMod(root + it, 12) }
            val asi = AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, rootNote = root, scale = scale, random = Random(seed), activePadIndices = emptySet())
            val afr = AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE, rootNote = root, scale = scale, random = Random(seed), activePadIndices = emptySet())
            for (i in 12..15) assertTrue(noteClass(asi[i].asianPercPatch!!.fundamentalHz) in allowed)
            for (i in listOf(10,11,14,15)) assertTrue(noteClass(afr[i].africanPercPatch!!.fundamentalHz) in allowed)
            assertTrue(asi[13].asianPercPatch!!.fundamentalHz > asi[12].asianPercPatch!!.fundamentalHz)
            assertTrue(afr[11].africanPercPatch!!.fundamentalHz > afr[10].africanPercPatch!!.fundamentalHz)
            assertTrue((asi + afr).all { it.pcm.isEmpty() })
        }
    }
    @Test fun namedVoicesUseDedicatedModelsAndCleanKits() {
        val afr = AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE, random = Random(404), activePadIndices = emptySet())
        assertEquals(AfricanPercVoice.KEBERO_RIM, afr[2].africanPercPatch!!.voiceType)
        for (i in listOf(0,1,4,5)) assertEquals(AfricanPercVoice.KEBERO_SKIN, afr[i].africanPercPatch!!.voiceType)
        assertEquals(AfricanPercVoice.BALAFON_BAR, afr[14].africanPercPatch!!.voiceType)
        assertEquals(AfricanPercVoice.MBIRA_TINE, afr[15].africanPercPatch!!.voiceType)
        val lat = HandPercSynth.generateRandomPercKit(HandPercGenre.BOSSA_NOVA, random = Random(404), activePadIndices = emptySet())
        assertEquals(HandPercBody.PANDEIRO_FRAME, lat[9].percPatch!!.body)
        assertEquals("Agogo Bossa", lat[12].name)
        for (g in AfricanPercGenre.entries) assertTrue(AfricanPercSynth.generateRandomAfricanPercKit(g, random = Random(22), activePadIndices = emptySet()).all { it.africanPercPatch!!.vintageMode == VintageMode.CLEAN_16BIT })
        for (g in AsianPercGenre.entries) assertTrue(AsianPercSynth.generateRandomAsianPercKit(g, random = Random(22), activePadIndices = emptySet()).all { it.asianPercPatch!!.vintageMode == VintageMode.CLEAN_16BIT })
        for (g in HandPercGenre.entries) assertTrue(HandPercSynth.generateRandomPercKit(g, random = Random(22), activePadIndices = emptySet()).all { it.percPatch!!.vintageMode == VintageMode.CLEAN_16BIT })
    }
    private fun amplitude(pcm: ShortArray, hz: Double, from: Int = 1200, count: Int = 7200): Double {
        var re = 0.0; var im = 0.0
        val end = minOf(pcm.size, from + count)
        for (i in from until end) { re += pcm[i] * cos(2 * PI * hz * i / 48000); im += pcm[i] * sin(2 * PI * hz * i / 48000) }
        return hypot(re, im) * 2 / (end - from) / 32768
    }
    @Test fun allAfricanPercussionVoicesRenderCleanlyViaDedicatedEngines() {
        for (voice in AfricanPercVoice.entries) {
            val pcm = AfricanPercSynth.renderPad(
                AfricanPercPatch(voiceType = voice, fundamentalHz = 220f, decayMs = 260f, pitchBendSemi = 4f, buzzAmount = 0.25f, rattleDensity = 0.5f, cavityMix = 0.4f, drive = 0.2f, level = 0.9f)
            )
            assertTrue("Empty PCM for $voice", pcm.size >= 480)
            assertEquals("Non-zero start for $voice", 0, pcm.first().toInt())
            assertEquals("Non-zero end for $voice", 0, pcm.last().toInt())
        }
    }
    @Test fun rimAndFrameHaveDistinctExcitation() {
        val rim = AfricanPercSynth.renderPad(AfricanPercPatch(voiceType = AfricanPercVoice.KEBERO_RIM, fundamentalHz = 720f, decayMs = 85f, pitchBendSemi = 0f, rattleDensity = 0f, buzzAmount = 0f, drive = 0f))
        assertTrue(amplitude(rim, 720.0, 480, 4800) > 0.025)
        assertTrue(amplitude(rim, 720.0, 480, 4800) > amplitude(rim, 100.0, 480, 4800) * 5)
        val patch = HandPercPatch(body = HandPercBody.PANDEIRO_FRAME, articulation = HandPercArticulation.MUFFLED, carrierHz = 180f, decayMs = 200f, squeezeSemi = 0f, drive = 0f, level = 1f)
        val frame = HandPercSynth.render(patch)
        val surdo = HandPercSynth.render(patch.copy(body = HandPercBody.SURDO_TAMBORA))
        assertTrue("Missing jingle component", amplitude(frame, 1850.0, 480, 4800) > amplitude(surdo, 1850.0, 480, 4800) * 3)
    }
    @Test fun regeneratedBanksKeepHeadroomTailsAndBalancedStereo() {
        val raw = listOf(HandPercSynth.generateRandomPercKit(HandPercGenre.BOSSA_NOVA, random = Random(404)), AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, random = Random(404)), AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE, random = Random(404)))
        val ceiling = (32767 * 10.0.pow(-1.5 / 20)).roundToInt()
        for (kit in raw) for (pad in KitShaper.shapeKit(kit, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404)) {
            assertTrue(pad.pcm.isNotEmpty()); assertTrue(pad.pcm.maxOf { abs(it.toInt()) } <= ceiling)
            assertEquals(0, pad.pcm.first().toInt()); assertEquals(0, pad.pcm.last().toInt())
            val st = SynthAudioCommon.renderStereoFromMonoPad(pad)
            assertTrue(st.maxOf { abs(it.toInt()) } <= ceiling)
            var left = 0.0; var right = 0.0; var cross = 0.0
            for (i in st.indices step 2) { val l = st[i].toDouble(); val r = st[i+1].toDouble(); left += l*l; right += r*r; cross += l*r }
            assertTrue(pad.name + " excessive pan", abs(10 * log10(left/right)) < 3.0)
            assertTrue(pad.name + " phase loss", cross / sqrt(left*right) > 0.95)
        }
    }
    @Test fun newModelsAreDeterministicSilentAtZeroAndCancellable() {
        for (voice in listOf(AfricanPercVoice.KEBERO_RIM, AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.MBIRA_TINE, AfricanPercVoice.DUNUN_BASS, AfricanPercVoice.DJEMBE_SLAP)) {
            val p = AfricanPercPatch(voiceType = voice, decayMs = 100f)
            assertArrayEquals(AfricanPercSynth.renderPad(p), AfricanPercSynth.renderPad(p))
            assertTrue(AfricanPercSynth.renderPad(p.copy(level = 0f)).all { it.toInt() == 0 })
            var checks = 0
            try { AfricanPercSynth.renderPad(p, checkCancelled = { if (++checks == 2) throw java.util.concurrent.CancellationException() }); fail("ignored cancellation") }
            catch (_: java.util.concurrent.CancellationException) { assertEquals(2, checks) }
        }
        assertTrue(HandPercSynth.render(HandPercPatch(body = HandPercBody.PANDEIRO_FRAME, level = 0f)).all { it.toInt() == 0 })
    }
}
