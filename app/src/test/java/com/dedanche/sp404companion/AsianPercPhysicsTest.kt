package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class AsianPercPhysicsTest {

    private fun rms(pcm: ShortArray, start: Int = 0, end: Int = pcm.size): Double {
        val lo = start.coerceIn(0, pcm.size)
        val hi = end.coerceIn(lo, pcm.size)
        if (hi <= lo) return 0.0
        var sumSq = 0.0
        for (i in lo until hi) {
            val s = pcm[i] / 32768.0
            sumSq += s * s
        }
        return sqrt(sumSq / (hi - lo))
    }

    private fun hannDftAmp(pcm: ShortArray, hz: Double, start: Int, count: Int): Double {
        val end = minOf(pcm.size, start + count)
        val len = end - start
        if (len <= 1) return 0.0
        var re = 0.0
        var im = 0.0
        var wSum = 0.0
        for (k in 0 until len) {
            val w = 0.5 * (1.0 - cos(2.0 * PI * k / (len - 1)))
            val s = (pcm[start + k] / 32768.0) * w
            val ph = 2.0 * PI * hz * (start + k) / DrumSynth.SAMPLE_RATE
            re += s * cos(ph)
            im += s * sin(ph)
            wSum += w
        }
        return hypot(re, im) * 2.0 / wSum
    }

    @Test
    fun allAsianVoicesRenderDeterministicallyClickFreeAndSilentAtZeroVelocityOrLevel() {
        for (voice in AsianPercVoice.entries) {
            val patch = AsianPercPatch(
                voiceType = voice,
                fundamentalHz = if (voice == AsianPercVoice.CHAPPA_CYMBAL || voice == AsianPercVoice.HYOSHIGI_CLACK) 1100f else 180f,
                decayMs = 260f,
                ombakBeatHz = if (voice == AsianPercVoice.GAMELAN_BRONZE || voice == AsianPercVoice.OPERA_GONG || voice == AsianPercVoice.CHAPPA_CYMBAL) 4.2f else 0f,
                pitchGlideSemi = if (voice == AsianPercVoice.OPERA_GONG) 4.0f else 2.5f,
                barrelResonance = 0.45f,
                brightness = 0.72f,
                drive = 0.22f,
                level = 0.9f,
                seed = 101 + voice.ordinal
            )
            val a = AsianPercSynth.renderPad(patch, velocity = 127)
            val b = AsianPercSynth.renderPad(patch, velocity = 127)
            assertArrayEquals("Non-deterministic output for $voice", a, b)
            assertTrue("Buffer too short for $voice", a.size >= 480)
            assertEquals("Non-zero start for $voice", 0, a.first().toInt())
            assertEquals("Non-zero end for $voice", 0, a.last().toInt())
            assertTrue("RMS out of range for $voice: ${rms(a)}", rms(a) in 0.005..0.95)

            val zeroLevel = AsianPercSynth.renderPad(patch.copy(level = 0f), velocity = 127)
            assertTrue("Zero level not silent for $voice", zeroLevel.all { it.toInt() == 0 })

            val zeroVel = AsianPercSynth.renderPad(patch, velocity = 0)
            assertTrue("Zero velocity not silent for $voice", zeroVel.all { it.toInt() == 0 })

            var checks = 0
            try {
                AsianPercSynth.renderPad(patch) {
                    if (++checks == 2) throw CancellationException("asi cancel")
                }
                fail("Cancellation ignored for $voice")
            } catch (_: CancellationException) {
                assertEquals("Unexpected checkpoint count for $voice", 2, checks)
            }
        }
    }

    @Test
    fun chappaCymbalPreservesSingingBellFundamentalAndUpperPartials() {
        val tingsha = AsianPercPatch(
            voiceType = AsianPercVoice.CHAPPA_CYMBAL,
            fundamentalHz = 1200f,
            decayMs = 600f,
            ombakBeatHz = 0f,
            pitchGlideSemi = 0f,
            barrelResonance = 0.15f,
            brightness = 0.78f,
            cutoffHz = 14000f,
            drive = 0f,
            level = 0.9f,
            seed = 77
        )
        val pcm = AsianPercSynth.renderPad(tingsha)
        val fundAmp = hannDftAmp(pcm, 1200.0, start = 1200, count = 6000)
        val partial2Amp = hannDftAmp(pcm, 1200.0 * 1.342, start = 1200, count = 6000)
        val lowRumbleAmp = hannDftAmp(pcm, 250.0, start = 1200, count = 6000)

        assertTrue("Tingsha fundamental attenuated too hard: $fundAmp", fundAmp > 0.04)
        assertTrue("Tingsha 2nd bronze partial too weak: $partial2Amp", partial2Amp > 0.015)
        assertTrue(
            "Tingsha sub-fundamental mud not cleanly rolled off ($fundAmp vs $lowRumbleAmp)",
            fundAmp > lowRumbleAmp * 8.0
        )
    }

    @Test
    fun operaGongGlidesBidirectionallyAndOmbakModulatesGamelanEnvelope() {
        val xiaoluo = AsianPercSynth.renderPad(
            AsianPercPatch(
                voiceType = AsianPercVoice.OPERA_GONG,
                fundamentalHz = 500f,
                decayMs = 650f,
                ombakBeatHz = 0f,
                pitchGlideSemi = 5.0f,
                pitchGlideMs = 150f,
                barrelResonance = 0.1f,
                brightness = 0.75f,
                cutoffHz = 12000f,
                drive = 0f,
                level = 0.9f,
                seed = 31
            )
        )
        val targetUpHz = 500.0 * 2.0.pow(5.0 / 12.0)
        val upLateTarget = hannDftAmp(xiaoluo, targetUpHz, start = 8000, count = 7200)
        val upLateStart = hannDftAmp(xiaoluo, 500.0, start = 8000, count = 7200)
        assertTrue(
            "Xiaoluo failed to glide upward ($upLateTarget vs $upLateStart)",
            upLateTarget > upLateStart * 3.0
        )

        val daluo = AsianPercSynth.renderPad(
            AsianPercPatch(
                voiceType = AsianPercVoice.OPERA_GONG,
                fundamentalHz = 260f,
                decayMs = 800f,
                ombakBeatHz = 0f,
                pitchGlideSemi = -5.0f,
                pitchGlideMs = 180f,
                barrelResonance = 0.1f,
                brightness = 0.72f,
                cutoffHz = 10000f,
                drive = 0f,
                level = 0.9f,
                seed = 32
            )
        )
        val targetDownHz = 260.0 * 2.0.pow(-5.0 / 12.0)
        val downLateTarget = hannDftAmp(daluo, targetDownHz, start = 10500, count = 9000)
        val downLateStart = hannDftAmp(daluo, 260.0, start = 10500, count = 9000)
        assertTrue(
            "Daluo failed to glide downward ($downLateTarget vs $downLateStart)",
            downLateTarget > downLateStart * 3.0
        )

        val baseGamelan = AsianPercPatch(
            voiceType = AsianPercVoice.GAMELAN_BRONZE,
            fundamentalHz = 440f,
            decayMs = 900f,
            pitchGlideSemi = 0f,
            barrelResonance = 0f,
            brightness = 0.65f,
            cutoffHz = 10000f,
            drive = 0f,
            level = 0.9f,
            seed = 44
        )
        val ombakPcm = AsianPercSynth.renderPad(baseGamelan.copy(ombakBeatHz = 6.0f))
        val steadyPcm = AsianPercSynth.renderPad(baseGamelan.copy(ombakBeatHz = 0f))

        // At 6 Hz ombak, 83 ms (~4000) is the destructive trough and 167 ms (~8000) is the constructive crest.
        val ombakRatio = rms(ombakPcm, 7520, 8480) / rms(ombakPcm, 3520, 4480).coerceAtLeast(1e-6)
        val steadyRatio = rms(steadyPcm, 7520, 8480) / rms(steadyPcm, 3520, 4480).coerceAtLeast(1e-6)
        assertTrue("Steady bronze should decay monotonically: $steadyRatio", steadyRatio < 0.95)
        assertTrue("Ombak pair should swell back into phase at 167 ms: $ombakRatio", ombakRatio > 1.15)
        assertTrue(
            "Ombak beat contrast too weak ($ombakRatio vs $steadyRatio)",
            ombakRatio > steadyRatio * 1.5
        )
    }

    @Test
    fun lowGamelanGongBloomsUpperPartialsAfterMalletStrike() {
        val gongAgeng = AsianPercSynth.renderPad(
            AsianPercPatch(
                voiceType = AsianPercVoice.GAMELAN_BRONZE,
                fundamentalHz = 95f,
                decayMs = 1500f,
                ombakBeatHz = 0f,
                pitchGlideSemi = 0f,
                barrelResonance = 0f,
                brightness = 0.65f,
                cutoffHz = 8000f,
                drive = 0f,
                level = 0.9f,
                seed = 55
            )
        )
        val mode0Early = hannDftAmp(gongAgeng, 95.0, start = 480, count = 1152)
        val mode0Late = hannDftAmp(gongAgeng, 95.0, start = 4560, count = 2400)
        val mode3Early = hannDftAmp(gongAgeng, 95.0 * 2.675, start = 480, count = 1152)
        val mode3Late = hannDftAmp(gongAgeng, 95.0 * 2.675, start = 4560, count = 2400)

        val mode0Ratio = mode0Late / mode0Early.coerceAtLeast(1e-6)
        val mode3Ratio = mode3Late / mode3Early.coerceAtLeast(1e-6)
        assertTrue("Gong Ageng upper partial should swell after mallet strike ($mode3Early -> $mode3Late)", mode3Late > mode3Early * 1.05)
        assertTrue(
            "Upper partial bloom ratio ($mode3Ratio) should exceed fundamental decay ratio ($mode0Ratio)",
            mode3Ratio > mode0Ratio * 1.15
        )
    }

    @Test
    fun hyoshigiDoubleClackBounceAndWavefoldOversamplingStayClean() {
        val hyoshigi = AsianPercSynth.renderPad(
            AsianPercPatch(
                voiceType = AsianPercVoice.HYOSHIGI_CLACK,
                fundamentalHz = 1100f,
                decayMs = 95f,
                pitchGlideSemi = 0f,
                barrelResonance = 0.2f,
                brightness = 0.5f,
                cutoffHz = 12000f,
                drive = 0f,
                level = 0.9f,
                seed = 66
            )
        )
        val preBounceRms = rms(hyoshigi, 384, 624)   // 8..13 ms
        val bounceRms = rms(hyoshigi, 672, 1008)     // 14..21 ms (bounce at 14 ms)
        assertTrue(
            "Hyoshigi double-clack bounce missing ($bounceRms vs $preBounceRms)",
            bounceRms > preBounceRms * 1.25
        )

        val wavefoldGong = AsianPercSynth.renderPad(
            AsianPercPatch(
                voiceType = AsianPercVoice.OPERA_GONG,
                fundamentalHz = 780f,
                decayMs = 450f,
                ombakBeatHz = 4.5f,
                pitchGlideSemi = 4.8f,
                pitchGlideMs = 130f,
                brightness = 0.9f,
                cutoffHz = 11000f,
                drive = 0.75f,
                driveCharacter = DriveCharacter.WAVEFOLD,
                level = 0.9f,
                seed = 88
            )
        )
        assertEquals(0, wavefoldGong.first().toInt())
        assertEquals(0, wavefoldGong.last().toInt())
        assertTrue("Wavefold gong RMS out of range: ${rms(wavefoldGong)}", rms(wavefoldGong) in 0.02..0.95)
    }

    @Test
    fun allTenGenresHaveAuthenticVoiceRoutingScaleLockAndCleanFloat32() {
        val active = setOf(0, 1, 6, 10, 11, 14, 15)
        for (genre in AsianPercGenre.entries.filter { it != AsianPercGenre.ANY }) {
            val kit = AsianPercSynth.generateRandomAsianPercKit(
                genre = genre,
                rootNote = 36,
                scale = MusicalScale.NATURAL_MINOR,
                random = Random(4040 + genre.ordinal),
                activePadIndices = active
            )
            assertEquals("Wrong pad count for $genre", 16, kit.size)
            assertTrue("Non-CLEAN_16BIT vintage in $genre", kit.all { it.asianPercPatch!!.vintageMode == VintageMode.CLEAN_16BIT })
            for (idx in active) {
                val pcm = kit[idx].pcm
                assertTrue("$genre pad $idx empty", pcm.size >= 480)
                assertEquals("$genre pad $idx non-zero start", 0, pcm.first().toInt())
                assertEquals("$genre pad $idx non-zero end", 0, pcm.last().toInt())
                assertTrue("$genre pad $idx RMS out of range", rms(pcm) in 0.002..0.95)
            }

            when (genre) {
                AsianPercGenre.KOREAN_SAMULNORI -> {
                    assertEquals(AsianPercVoice.TAIKO_RIM, kit[1].asianPercPatch!!.voiceType)
                }
                AsianPercGenre.VIETNAMESE_DAN_DA -> {
                    assertEquals(AsianPercVoice.JANGGU_HEAD, kit[1].asianPercPatch!!.voiceType)
                    assertEquals(AsianPercVoice.MOKUGYO_WOOD, kit[14].asianPercPatch!!.voiceType)
                }
                AsianPercGenre.INDIAN_MRIDANGAM -> {
                    assertTrue("Ghatam pot cavity too low", kit[1].asianPercPatch!!.barrelResonance >= 0.75f)
                    assertEquals(AsianPercVoice.JANGGU_HEAD, kit[10].asianPercPatch!!.voiceType)
                    assertTrue("Kanjira Up should bend upward", kit[10].asianPercPatch!!.pitchGlideSemi < -2f)
                    assertEquals(AsianPercVoice.JANGGU_HEAD, kit[11].asianPercPatch!!.voiceType)
                    assertTrue("Kanjira Down should bend downward", kit[11].asianPercPatch!!.pitchGlideSemi > 2f)
                }
                AsianPercGenre.TIBETAN_SINGING -> {
                    assertTrue("Rolmo cymbal should not opera-dive", abs(kit[11].asianPercPatch!!.pitchGlideSemi) < 1.0f)
                }
                AsianPercGenre.CHINESE_OPERA_PERC -> {
                    val xiaoluo = requireNotNull(kit[10].asianPercPatch)
                    val daluo = requireNotNull(kit[11].asianPercPatch)
                    assertEquals(AsianPercVoice.OPERA_GONG, xiaoluo.voiceType)
                    assertEquals(AsianReferenceVoice.XIAOLUO, xiaoluo.referenceVoice)
                    assertTrue("Xiaoluo should rise by 1–2 semitones", xiaoluo.pitchGlideSemi in 1f..2f)
                    assertEquals(AsianPercVoice.OPERA_GONG, daluo.voiceType)
                    assertEquals(AsianReferenceVoice.DALUO, daluo.referenceVoice)
                    assertTrue("Daluo should fall by 2–3.1 semitones", daluo.pitchGlideSemi in -3.1f..-2f)
                }
                else -> Unit
            }
        }

        // Verify Float32 export path preserves clean finite headroom for [ASI]
        val sampleKit = AsianPercSynth.generateRandomAsianPercKit(
            genre = AsianPercGenre.JAVANESE_GAMELAN,
            rootNote = 36,
            scale = MusicalScale.NATURAL_MINOR,
            random = Random(909),
            activePadIndices = setOf(15)
        )
        val f32 = KitShaper.resolvePadFloatForExport(sampleKit[15])
        assertTrue("Float32 buffer too short", f32.size >= 480)
        assertTrue("Non-finite Float32 sample", f32.all { it.isFinite() })
        val peak = f32.maxOf { abs(it) }
        assertTrue("Float32 peak out of range: $peak", peak in 0.05f..0.85f)
    }
}
