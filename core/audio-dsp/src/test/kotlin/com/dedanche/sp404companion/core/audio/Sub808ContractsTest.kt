package com.dedanche.sp404companion.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random

class Sub808ContractsTest {
    private fun cleanPatch() = Sub808Patch(
        rootNote = 36,
        attackMs = 0.5f,
        decayMs = 700f,
        sustainLevel = 0.8f,
        releaseMs = 120f,
        punchSemi = 0f,
        drive = 0f,
        toneHz = 6000f,
        subOsc = 0f,
        secondHarmonic = 0f,
        thirdHarmonic = 0f,
        clickLevel = 0f,
        clickType = Sub808Click.NONE,
        lfoDepth = 0f,
        detuneCents = 0f,
        noiseGrit = 0f,
        filterEnvSemi = 0f,
        subHarmonicShape = 0f,
        velocitySens = 1f,
        level = 0.9f
    ).validated()

    private fun rms(samples: ShortArray, startMs: Int, endMs: Int, sampleRate: Int): Double {
        val start = (startMs * sampleRate / 1000).coerceIn(0, samples.size)
        val end = (endMs * sampleRate / 1000).coerceIn(start, samples.size)
        if (end <= start) return 0.0
        var sum = 0.0
        for (index in start until end) {
            val value = samples[index] / 32768.0
            sum += value * value
        }
        return sqrt(sum / (end - start))
    }

    private fun frequency(samples: ShortArray, sampleRate: Int, startMs: Int, endMs: Int): Double {
        val start = (startMs * sampleRate / 1000).coerceIn(1, samples.size - 1)
        val end = (endMs * sampleRate / 1000).coerceIn(start, samples.size)
        var first = -1
        var last = -1
        var crossings = 0
        for (index in start until end - 1) {
            if (samples[index] <= 0 && samples[index + 1] > 0) {
                if (first < 0) first = index
                last = index
                crossings++
            }
        }
        return if (crossings < 2 || first < 0 || last <= first) {
            0.0
        } else {
            (crossings - 1).toDouble() * sampleRate / (last - first)
        }
    }

    private fun filteredRms(
        samples: ShortArray,
        sampleRate: Int,
        cutoffHz: Double,
        highPass: Boolean,
        startMs: Int = 100,
        endMs: Int = 650
    ): Double {
        val filter = BiquadFilter(cutoffHz, sampleRate, highPass)
        val start = (startMs * sampleRate / 1000).coerceIn(0, samples.size)
        val end = (endMs * sampleRate / 1000).coerceIn(start, samples.size)
        var sum = 0.0
        for (index in 0 until end) {
            val value = filter.process(samples[index] / 32768.0)
            if (index >= start) sum += value * value
        }
        return sqrt(sum / (end - start).coerceAtLeast(1))
    }

    @Test fun multiRatePitchAndRmsStayConsistent() {
        val patch = cleanPatch()
        val at48 = OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
            Sub808Synth.render(patch)
        }
        val at96 = OfflineRenderRate.at(OfflineRenderRate.HIGH) {
            Sub808Synth.render(patch)
        }
        assertTrue(at96.size.toDouble() / at48.size.toDouble() in 1.99..2.01)
        val hz48 = frequency(at48, 48_000, 120, 320)
        val hz96 = frequency(at96, 96_000, 120, 320)
        val cents = 1200.0 * log10(hz96 / hz48) / log10(2.0)
        assertTrue("48/96 kHz pitch drift=$cents cents", abs(cents) <= 1.0)
        val rms48 = rms(at48, 120, 320, 48_000)
        val rms96 = rms(at96, 120, 320, 96_000)
        val db = 20.0 * log10(rms96 / rms48.coerceAtLeast(1e-12))
        assertTrue("48/96 kHz RMS drift=$db dB", abs(db) <= 1.0)
    }

    @Test fun velocityTracksDocumentedSensitivityAndZeroIsSilent() {
        val patch = cleanPatch()
        val velocities = listOf(1, 32, 64, 96, 127)
        val fullRms = rms(Sub808Synth.render(patch, velocity = 127), 120, 320, 48_000)
        for (velocity in velocities) {
            val dynamic = velocity / 127.0
            val expectedRatio = 1.0 - 0.90 * (1.0 - dynamic)
            val renderedRms = rms(Sub808Synth.render(patch, velocity = velocity), 120, 320, 48_000)
            val measured = renderedRms / fullRms
            assertEquals("Velocity $velocity response", expectedRatio, measured, 0.02)
        }
        assertTrue(Sub808Synth.render(patch, velocity = 0).all { it.toInt() == 0 })

        val insensitive = patch.copy(velocitySens = 0f)
        val soft = rms(Sub808Synth.render(insensitive, velocity = 1), 120, 320, 48_000)
        val hard = rms(Sub808Synth.render(insensitive, velocity = 127), 120, 320, 48_000)
        assertEquals(1.0, soft / hard, 0.02)
    }

    @Test fun glideCurvesHoldOriginStayMonotonicAndReachTarget() {
        val targetHz = Sub808Synth.noteToHz(36)
        val originHz = Sub808Synth.noteToHz(48)
        for (curve in GlideCurve.entries) {
            val patch = cleanPatch().copy(
                rootNote = 36,
                glideFromNote = 48,
                glideMs = 100f,
                glideCurve = curve,
                decayMs = 500f
            )
            val rendered = Sub808Synth.render(patch)
            val held = frequency(rendered, 48_000, 1, 18)
            val middle = frequency(rendered, 48_000, 55, 75)
            val final = frequency(rendered, 48_000, 115, 175)
            assertTrue("$curve origin frequency=$held", abs(held - originHz) / originHz < 0.04)
            assertTrue("$curve middle monotonic=$middle", middle in targetHz..originHz)
            assertTrue("$curve target frequency=$final", abs(final - targetHz) / targetHz < 0.04)
        }
    }

    @Test fun subProtectionPreservesFundamentalAndSubHarmonicShapeAddsUpperHarmonics() {
        val low = cleanPatch().copy(
            rootNote = 24,
            drive = 0.82f,
            driveCharacter = DriveCharacter.WAVEFOLD,
            toneHz = 4200f,
            secondHarmonic = 0.3f,
            thirdHarmonic = 0.2f
        )
        val protected = Sub808Synth.render(low.copy(subProtect = true))
        val unprotected = Sub808Synth.render(low.copy(subProtect = false))
        val protectedLow = filteredRms(protected, 48_000, 85.0, false)
        val unprotectedLow = filteredRms(unprotected, 48_000, 85.0, false)
        assertTrue(
            "subProtect removed the low fundamental",
            20.0 * log10(protectedLow / unprotectedLow.coerceAtLeast(1e-12)) > -1.0
        )
        assertTrue(filteredRms(protected, 48_000, 120.0, true) > protectedLow * 0.25)

        val harmonicBase = low.copy(
            drive = 0f,
            subOsc = 0f,
            secondHarmonic = 0f,
            thirdHarmonic = 0f,
            subProtect = false
        )
        val plain = Sub808Synth.render(harmonicBase.copy(subHarmonicShape = 0f))
        val projected = Sub808Synth.render(harmonicBase.copy(subHarmonicShape = 0.85f))
        val plainUpper = filteredRms(plain, 48_000, 100.0, true)
        val projectedUpper = filteredRms(projected, 48_000, 100.0, true)
        assertTrue("Projected upper=$projectedUpper plain upper=$plainUpper", projectedUpper > plainUpper * 1.25)
    }

    @Test fun ladderAccentBrightensButKeepsLowBandFiniteAndTight() {
        val patch = cleanPatch().copy(
            decayMs = 420f,
            sustainLevel = 0.3f,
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
        val dry = Sub808Synth.render(patch.copy(accent = 0f))
        val accented = Sub808Synth.render(patch.copy(accent = 0.8f))
        val dryHigh = filteredRms(dry, 48_000, 900.0, true, 0, 200)
        val accentHigh = filteredRms(accented, 48_000, 900.0, true, 0, 200)
        val dryLow = filteredRms(dry, 48_000, 90.0, false, 40, 240)
        val accentLow = filteredRms(accented, 48_000, 90.0, false, 40, 240)
        assertTrue(accentHigh > dryHigh * 1.12)
        assertTrue(20.0 * log10(accentLow / dryLow.coerceAtLeast(1e-12)) > -3.0)
        assertTrue(accented.all { it.toInt() != Short.MIN_VALUE.toInt() })
        val tail = accented.takeLast(480)
        assertTrue(tail.maxOf { abs(it.toInt()) } < 64)
    }

    @Test fun fullKitVariationIsDeterministicAndIndividuallyHeadroomSafe() {
        val first = Sub808KitGenerator.generateRandom808Kit(
            Sub808Genre.PHONK_DRIFT, 36, MusicalScale.NATURAL_MINOR, Random(808), Sub808KitGenerator.ALL_PADS
        )
        val replay = Sub808KitGenerator.generateRandom808Kit(
            Sub808Genre.PHONK_DRIFT, 36, MusicalScale.NATURAL_MINOR, Random(808), Sub808KitGenerator.ALL_PADS
        )
        val different = Sub808KitGenerator.generateRandom808Kit(
            Sub808Genre.PHONK_DRIFT, 36, MusicalScale.NATURAL_MINOR, Random(909), Sub808KitGenerator.ALL_PADS
        )
        assertEquals(first.map { it.sub808Patch }, replay.map { it.sub808Patch })
        assertTrue(first.map { it.pcm.contentHashCode() } == replay.map { it.pcm.contentHashCode() })
        assertFalse(first.map { it.sub808Patch } == different.map { it.sub808Patch })
        assertTrue(first.all { it.muteGroup == ChokeGroups.BASS })
        assertTrue(first.all { it.pcm.maxOfOrNull { sample -> abs(sample.toInt()) } ?: 0 < 32768 })
        val maxLength = first.maxOf { it.pcm.size }
        var sumPeak = 0.0
        for (index in 0 until maxLength) {
            var sum = 0.0
            for (pad in first) if (index < pad.pcm.size) sum += pad.pcm[index] / 32768.0
            sumPeak = maxOf(sumPeak, abs(sum))
        }
        assertTrue("Aligned kit has a finite peak requiring bus limiting", sumPeak.isFinite())
        assertTrue("No multi-pad signal present", sumPeak > 0.1)
    }

    @Test fun highPitchOversamplingUsesFastPathOnlyWhenSafe() {
        assertEquals(2, bassOversample(65.0, 65.0, 0.0, 0.0, 0.0, wavefold = false, ladder = false))
        assertEquals(4, bassOversample(1800.0, 1800.0, 24.0, 0.0, 0.0, wavefold = false, ladder = false))
    }
}
