package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

class SampleKeyBpmAnalyzerTest {

    private fun toDecodedAudio(samples: FloatArray, sampleRate: Int = 48000): DecodedAudio {
        val pcm = ShortArray(samples.size) { i ->
            (samples[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
        return DecodedAudio(
            pcmData = pcm,
            sampleRate = sampleRate,
            channels = 1,
            durationMs = samples.size * 1000L / sampleRate,
            totalFrames = samples.size,
            peaks = FloatArray(0)
        )
    }

    private fun renderPulseLoop(bpm: Int, bars: Int = 2, sampleRate: Int = 48000): FloatArray {
        val framesPerBeat = (sampleRate * 60.0 / bpm).roundToInt()
        val totalBeats = bars * 4
        val buf = FloatArray(framesPerBeat * totalBeats)
        for (beat in 0 until totalBeats) {
            val start = beat * framesPerBeat
            val hitLen = minOf(framesPerBeat, sampleRate / 6)
            for (i in 0 until hitLen) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 28.0)
                val freq = 55.0 + 110.0 * exp(-t * 45.0)
                buf[start + i] = (env * sin(2.0 * PI * freq * t) * 0.85).toFloat()
            }
        }
        return buf
    }

    private fun renderChord(freqsHz: DoubleArray, durationSec: Double = 2.0, sampleRate: Int = 48000): FloatArray {
        val total = (sampleRate * durationSec).roundToInt()
        val scale = 0.7 / freqsHz.size
        return FloatArray(total) { i ->
            val t = i.toDouble() / sampleRate
            var sum = 0.0
            for (f in freqsHz) {
                sum += sin(2.0 * PI * f * t)
            }
            (sum * scale).toFloat()
        }
    }

    @Test
    fun detects120BpmFourOnTheFloor() {
        val audio = toDecodedAudio(renderPulseLoop(bpm = 120, bars = 2))
        val est = SampleKeyBpmAnalyzer.analyze(audio)
        assertTrue("Expected BPM in 119..121, got ${est.bpm}", est.bpm in 119..121)
        assertTrue("Expected bpmConfidence >= 50, got ${est.bpmConfidence}", est.bpmConfidence >= 50)
    }

    @Test
    fun detects92BpmBreakbeat() {
        val sr = 48000
        val framesPerBeat = (sr * 60.0 / 92.0).roundToInt()
        val buf = FloatArray(framesPerBeat * 8)
        for (beat in 0 until 8) {
            val start = beat * framesPerBeat
            val isSnare = (beat % 2 == 1)
            val hitLen = minOf(framesPerBeat, sr / 7)
            for (i in 0 until hitLen) {
                val t = i.toDouble() / sr
                val env = exp(-t * (if (isSnare) 32.0 else 24.0))
                val freq = if (isSnare) 190.0 else 58.0 + 95.0 * exp(-t * 42.0)
                buf[start + i] = (env * sin(2.0 * PI * freq * t) * 0.8).toFloat()
            }
        }
        val est = SampleKeyBpmAnalyzer.analyze(toDecodedAudio(buf, sr))
        assertTrue("Expected BPM in 90..94, got ${est.bpm}", est.bpm in 90..94)
    }

    @Test
    fun detectsAMinorPolyphonicChord() {
        // A2, C3, E3, A3
        val chord = renderChord(doubleArrayOf(110.0, 130.81, 164.81, 220.0))
        val est = SampleKeyBpmAnalyzer.analyze(toDecodedAudio(chord))
        assertEquals("A MIN", est.keyLabel)
        assertEquals(MusicalScale.NATURAL_MINOR, est.keyScale)
        assertEquals(45, est.keyRootMidi)
        assertTrue("Expected keyConfidence >= 40, got ${est.keyConfidence}", est.keyConfidence >= 40)
    }

    @Test
    fun detectsCMajorPolyphonicChord() {
        // C3, E3, G3, C4
        val chord = renderChord(doubleArrayOf(130.81, 164.81, 196.0, 261.63))
        val est = SampleKeyBpmAnalyzer.analyze(toDecodedAudio(chord))
        assertEquals("C MAJ", est.keyLabel)
        assertEquals(MusicalScale.MAJOR, est.keyScale)
        assertEquals(36, est.keyRootMidi)
    }

    @Test
    fun detects110HzSineF0() {
        val sine = renderChord(doubleArrayOf(110.0), durationSec = 0.6)
        val est = SampleKeyBpmAnalyzer.analyze(toDecodedAudio(sine))
        assertEquals("A2", est.f0Note)
        assertTrue("Expected f0Hz in 108..112, got ${est.f0Hz}", est.f0Hz in 108..112)
    }

    @Test
    fun handlesSilenceSafely() {
        val est = SampleKeyBpmAnalyzer.analyze(toDecodedAudio(FloatArray(48000)))
        assertNull(est.bpm)
        assertNull(est.keyLabel)
        assertEquals(0, est.bpmConfidence)
        assertEquals(0, est.keyConfidence)
    }
}
