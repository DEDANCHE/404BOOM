package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.PadPatchStorage
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.ui.viewmodel.shapeBank
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SynthesisPipelineTest {
    @Test fun directPreviewMatchesFloatDecimationAndTruncation() {
        for (profile in SynthesisRenderProfile.entries) SynthesisRenderProfile.at(profile) {
            for (channels in 1..2) for (frames in listOf(0, 1, 16, 511, 1024)) {
                val input = FloatArray(frames * channels) { i -> (1.3 * sin(i * 0.19)).toFloat() }
                if (frames == 511) input[8] = Float.NaN
                val reference = ExportRateConverter.halfRate(input, channels)
                val expected = ShortArray(reference.size) { i ->
                    (reference[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                assertArrayEquals(expected, ExportRateConverter.halfRatePreview(input, channels) {})
            }
        }
    }

    private fun toneRms(
        profile: SynthesisRenderProfile, frequency: Double, oversample: Int, rate: Int = 96000,
        filter: AntiAliasFilter = AntiAliasFilter.BUTTERWORTH_IIR
    ): Double =
        SynthesisRenderProfile.at(profile) {
            val chain = PostChainProcessor(0.0, DriveCharacter.CLEAN, VintageMode.CLEAN_16BIT,
                filter, rate, oversample)
            val ticks = rate * oversample
            var energy = 0.0
            var frames = 0
            for (i in 0 until ticks / 4) {
                if (chain.step(i, 0.1 * sin(2 * PI * frequency * i / ticks)) && i >= ticks / 20) {
                    energy += chain.outputSample * chain.outputSample
                    frames++
                }
            }
            sqrt(energy / frames)
        }

    @Test fun steepSynthesisFiltersRejectEnergyNearTheDecimationBoundary() {
        for (rate in listOf(48000, 96000)) for (factor in listOf(2, 4)) {
            for (filter in AntiAliasFilter.entries) {
                val fir = filter == AntiAliasFilter.LINEAR_PHASE_FIR
                val pass = if (fir) rate * (20.0 / 48) else if (rate == 48000) 20_000.0 else 28_000.0
                val stop = if (fir) rate * (24.5 / 48) else if (rate == 48000) 28_000.0 else 50_000.0
                val profile = SynthesisRenderProfile.MULTISTAGE_IIR
                val reference = toneRms(profile, 2000.0, factor, rate, filter)
                val passDb = 20 * log10(toneRms(profile, pass, factor, rate, filter) / reference)
                val stopDb = 20 * log10(toneRms(profile, stop, factor, rate, filter) / reference)
                assertTrue("$filter $rate/${factor}x passband: $passDb dB", passDb > (if (fir) -.1 else -1.5))
                val stopLimit = if (fir) -75.0 else if (rate == 48000) -80.0 else -58.0
                assertTrue("$filter $rate/${factor}x stopband: $stopDb dB", stopDb < stopLimit)
            }
        }
    }

    @Test fun firstIirStageRejectsFrequenciesThatWouldFoldIntoTheSecondPassband() {
        val profile = SynthesisRenderProfile.MULTISTAGE_IIR
        val reference = toneRms(profile, 2000.0, 4, 48000)
        val aliased = toneRms(profile, 76000.0, 4, 48000)
        assertTrue("76 kHz foldback: ${20 * log10(aliased / reference)} dB", aliased < reference * 0.00001)
    }

    @Test fun highRateIirWidensThePassbandWithoutMovingAliasingIntoAudibleFrequencies() {
        for (oversample in listOf(2, 4)) {
            val wide = SynthesisRenderProfile.WIDEBAND
            val reference = toneRms(wide, 10_000.0, oversample)
            fun db(frequency: Double) = 20 * log10(toneRms(wide, frequency, oversample) / reference)
            val passband = db(28_000.0)
            val stopband = db(50_000.0)
            val foldback = db(76_000.0)
            assertTrue("28 kHz passband at ${oversample}x: $passband dB", passband > -1.0)
            assertTrue("50 kHz rejection at ${oversample}x: $stopband dB", stopband < -55.0)
            assertTrue("20 kHz foldback at ${oversample}x: $foldback dB", foldback < -90.0)
            assertTrue(toneRms(SynthesisRenderProfile.ORIGINAL, 28_000.0, oversample) < reference * 0.1)
        }
    }

    private fun amplitude(rate: Int, hz: Double, samples: Int, at: (Int) -> Double): Double {
        val start = rate / 10
        var sine = 0.0
        var cosine = 0.0
        for (i in start until samples) {
            val angle = 2 * PI * hz * i / rate
            val x = at(i)
            sine += x * sin(angle)
            cosine += x * cos(angle)
        }
        return 2 * hypot(sine, cosine) / (samples - start)
    }

    @Test fun sp1200AdcRejectsFoldbackForMonoAndStereoWithoutDullingItsPassband() {
        val mode = MasterColorMode.SP1200_26KHZ
        for (rate in listOf(48000, 96000)) {
            val high = FloatArray(rate / 2) { (.4 * sin(2 * PI * 20_000 * it / rate)).toFloat() }
            val low = FloatArray(high.size) { (.4 * sin(2 * PI * 4_000 * it / rate)).toFloat() }
            fun measured(x: FloatArray, hz: Double) = amplitude(rate, hz, x.size) { x[it].toDouble() }
            val (oldLeft, oldRight) = SynthesisRenderProfile.at(SynthesisRenderProfile.ORIGINAL) {
                MasterColorProcessor.processStereoFloat(high, low, mode, rate)
            }
            val mono = MasterColorProcessor.processFloat(high, mode, rate)
            val (left, right) = MasterColorProcessor.processStereoFloat(high, low, mode, rate)
            val alias = 6040.0
            val folded = measured(oldLeft, alias)
            assertTrue(folded > 0.1)
            assertTrue("Mono foldback at $rate", measured(mono, alias) < folded * .015)
            assertTrue("Stereo foldback at $rate", measured(left, alias) < folded * .015)
            assertEquals(1.0, measured(right, 4000.0) / measured(oldRight, 4000.0), .02)

            val interleaved = ShortArray(high.size * 2) {
                ((if (it % 2 == 0) high[it / 2] else low[it / 2]) * 32768).roundToInt().toShort()
            }
            val pcm = MasterColorProcessor.processInterleaved(interleaved, 2, mode, rate)
            assertTrue(amplitude(rate, alias, high.size) { pcm[it * 2] / 32768.0 } < folded * .015)
        }
    }

    @Test fun recipeRoundTripKeepsTheOriginalAndWidebandRendersDistinct() {
        val pads = listOf(
            KitPad(0, "Open hat", ShortArray(0), drumPatch = DrumPatch.default(DrumVoice.OPEN_HAT)),
            KitPad(1, "Marimba", ShortArray(0), malletPatch = MalletBarPatch())
        )
        fun shape(profile: SynthesisRenderProfile) = KitShaper.shapeKit(
            pads, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, MasterColorMode.SP1200_26KHZ, profile = profile
        )
        val original = shape(SynthesisRenderProfile.ORIGINAL)
        val wideband = shape(SynthesisRenderProfile.WIDEBAND)
        val steep = shape(SynthesisRenderProfile.STEEP_FILTERS)
        val multistage = shape(SynthesisRenderProfile.MULTISTAGE_IIR)
        val dynamic = shape(SynthesisRenderProfile.DYNAMIC_EXCITATION)
        val expressive = KitShaper.shapeKit(
            pads, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, MasterColorMode.SP1200_26KHZ
        )
        // ORIGINAL renders remain strictly deterministic and non-silent after DSP upgrades.
        assertTrue(original.all { it.pcm.any { s -> s.toInt() != 0 } })
        assertEquals(shape(SynthesisRenderProfile.ORIGINAL).map { it.pcm.contentHashCode() }, original.map { it.pcm.contentHashCode() })
        assertTrue(original.zip(wideband).none { (old, new) -> old.pcm.contentEquals(new.pcm) })
        for ((old, current) in steep.zip(multistage)) {
            assertEquals(SynthesisRenderProfile.MULTISTAGE_IIR, current.renderRecipe?.profile)
            assertArrayEquals(old.pcm, current.pcm)
        }
        assertTrue(dynamic.all { it.renderRecipe?.profile == SynthesisRenderProfile.DYNAMIC_EXCITATION })
        assertFalse(dynamic.first().pcm.contentEquals(multistage.first().pcm))
        assertTrue(expressive.all { it.renderRecipe?.profile == SynthesisRenderProfile.EXPRESSIVE })
        for (shaped in original + wideband + steep + multistage + dynamic + expressive) {
            val json = checkNotNull(PadPatchStorage.encode(shaped))
            val restored = checkNotNull(PadPatchStorage.restoreSnapshot(KitPad(shaped.padIndex, shaped.name, ShortArray(0)), json))
            assertEquals(shaped.renderRecipe, restored.renderRecipe)
            assertArrayEquals(shaped.pcm, KitShaper.recreatePad(restored) {}.pcm)
        }
        val marimba = wideband[1]
        val preview = SynthesisRenderProfile.at(SynthesisRenderProfile.WIDEBAND) {
            ExportRateConverter.halfRate(KitShaper.resolvePadFloatForExport(marimba), 1)
        }
        val expected = ShortArray(preview.size) { (preview[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
        PreviewEdgeFade.apply(expected, 1, 48000)
        assertArrayEquals(expected, marimba.pcm)

        val futureRecipe = JSONObject(checkNotNull(PadPatchStorage.encode(wideband[0])))
        futureRecipe.getJSONObject("render").put("profile", "FUTURE")
        val fallback = PadPatchStorage.restore(wideband[0], futureRecipe.toString())
        assertTrue(KitShaper.usesStoredAudio(fallback))
        assertNull(PadPatchStorage.restoreSnapshot(pads[0], futureRecipe.toString()))
    }

    @Test fun pcmUpsamplerRejectsInterpolationImagesAndPreservesStereoLayout() {
        val frequency = 8500.0
        for (rate in listOf(24000, 32000)) {
            val frames = rate / 2
            val input = ShortArray(frames * 2) {
                if (it % 2 == 0) (12_000 * sin(2 * PI * frequency * (it / 2) / rate)).roundToInt().toShort() else 0
            }

            val output = PcmResampler.resample(input, 2, rate, 48000)
            assertEquals(48000, output.size)
            assertTrue((1 until output.size step 2).all { output[it] == 0.toShort() })
            assertEquals(12000.0, amplitude(48000, frequency, output.size / 2) { output[it * 2].toDouble() }, 65.0)
            assertTrue(amplitude(48000, rate - frequency, output.size / 2) { output[it * 2].toDouble() } < 15)
        }
    }

    @Test fun arbitraryRateDownsamplingRejectsFoldbackForBothInputPrecisions() {
        val rate = 88200
        val input = FloatArray(rate) {
            val hz = if (it % 2 == 0) 20_000.0 else 24_500.0
            (.5 * sin(2 * PI * hz * (it / 2) / rate)).toFloat()
        }
        val float = WavFileDecoder.resampleFloat(input, 2, rate, 48000)
        val pcm = PcmResampler.resample(ShortArray(input.size) { (input[it] * 32768).roundToInt().toShort() }, 2, rate, 48000)
        assertEquals(48000, float.size)
        assertEquals(float.size, pcm.size)
        for (samples in listOf(float, FloatArray(pcm.size) { pcm[it] / 32768f })) {
            assertEquals(.5, amplitude(48000, 20000.0, samples.size / 2) { samples[it * 2].toDouble() }, .002)
            assertTrue(amplitude(48000, 23500.0, samples.size / 2) { samples[it * 2 + 1].toDouble() } < .00015)
        }
    }

    @Test fun butterworthCascadeMatchesIndividuallyGuardedSections() {
        val sampleRate = 192_000
        val cutoff = 20_500.0
        for (order in listOf(8, 10, 12, 16, 20)) {
            val qs = if (order == 8) doubleArrayOf(.509795579, .601344887, .899976223, 2.562915448)
                else DoubleArray(order / 2) { 0.5 / cos(PI * (2 * it + 1) / (2 * order)) }
            val reference = qs.map { BiquadFilter(cutoff, sampleRate, q = it) }
            val cascade = ButterworthLowPass(cutoff, sampleRate, order)
            for (i in 0 until 4096) {
                val input = when (i) {
                    100 -> Double.NaN
                    500 -> Double.NEGATIVE_INFINITY
                    900 -> Double.MAX_VALUE
                    901 -> -Double.MAX_VALUE
                    1300 -> Double.POSITIVE_INFINITY
                    else -> if (i < 2400) sin(i * 0.25) else 0.0
                }
                val expected = reference.fold(input) { sample, section -> section.process(sample) }
                assertEquals(expected.toRawBits(), cascade.process(input).toRawBits())
            }
        }
    }

    @Test fun firDecimationMatchesTheReferenceAtEdgesAndInTheInterior() {
        for (profile in SynthesisRenderProfile.entries) SynthesisRenderProfile.at(profile) {
            val steep = profile.usesSteepFilters
            val kernel = if (steep) DecimationKernel.steep else DecimationKernel.legacy
            val radius = kernel.radius

            for (channels in 1..2) for (frames in listOf(0, 1, 2, 2 * radius, 2 * radius + 1, 2 * radius + 2, 513)) {
                val pcm = ShortArray(frames * channels) { i -> (i * 19379 - 32768).toShort() }
                val floats = FloatArray(pcm.size) { i -> pcm[i] / 32768f }
                val mixed = floats.copyOf().apply {
                    if (isNotEmpty()) this[0] = Float.NaN
                    if (size > 1) this[1] = Float.NEGATIVE_INFINITY
                    if (size > 2) this[size / 2] = Float.MAX_VALUE
                    if (size > 3) this[lastIndex] = Float.POSITIVE_INFINITY
                }
                fun reference(index: Int, read: (Int) -> Double): Double {
                    val center = (index / channels) * 2
                    val channel = index % channels
                    fun sample(frame: Int) = read(frame.coerceIn(0, frames - 1) * channels + channel)
                    if (steep) {
                        var sum = sample(center) * kernel.taps[radius]
                        for (i in 0 until radius) {
                            val distance = radius - i
                            sum += (sample(center - distance) + sample(center + distance)) * kernel.taps[i]
                        }
                        return sum
                    }
                    var sum = 0.0
                    for (i in kernel.taps.indices) sum += sample(center - radius + i) * kernel.taps[i]
                    return sum
                }
                val size = ((frames + 1) / 2) * channels
                for (input in listOf(floats, mixed)) {
                    val actual = ExportRateConverter.halfRate(input, channels)
                    val expected = IntArray(size) { index ->
                        val sum = reference(index) { input[it].takeIf(Float::isFinite)?.toDouble() ?: 0.0 }
                        sum.coerceIn(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble()).toFloat().toRawBits()
                    }
                    assertArrayEquals(expected, IntArray(actual.size) { actual[it].toRawBits() })
                }
                val expectedPcm = ShortArray(size) { index ->
                    reference(index) { pcm[it].toDouble() }.roundToInt().coerceIn(-32768, 32767).toShort()
                }
                assertArrayEquals(expectedPcm, ExportRateConverter.halfRatePcm16(pcm, channels))
            }
        }
    }

    @Test fun identicalPreviewRecipesReuseAudioWithIndependentMutableBuffers() {
        val source = KitPad(2, "Cache test", ShortArray(0), drumPatch = DrumPatch(DrumVoice.KICK, 55f, 600f, seed = 9246))
        fun render(pad: KitPad, tail: TailLimitMode = TailLimitMode.FULL): KitPad =
            KitShaper.shapeKit(listOf(pad), KitDynamicsMode.HARD_127, tail, seed = 9246).single()

        val first = render(source)
        val expected = first.pcm.copyOf()
        assertArrayEquals(expected, KitShaper.recreatePad(first) {}.pcm)
        first.pcm.fill(0)
        val reused = render(source.copy(pcm = shortArrayOf(123)))
        assertArrayEquals(expected, reused.pcm)
        assertNotSame(first.pcm, reused.pcm)
        reused.pcm.fill(0)
        assertArrayEquals(expected, render(source).pcm)

        val stereo = render(source.copy(stereoPcm = ShortArray(0)))
        val stereoPcm = checkNotNull(stereo.stereoPcm)
        val expectedStereo = stereoPcm.copyOf()
        stereoPcm.fill(0)
        assertArrayEquals(expectedStereo, render(source.copy(stereoPcm = ShortArray(0))).stereoPcm)
        val short = render(source, TailLimitMode.TIGHT_035S)
        assertEquals(TailLimitMode.TIGHT_035S, short.renderRecipe?.tailLimit)
        assertArrayEquals(KitShaper.recreatePad(short) {}.pcm, short.pcm)
    }

    @Test fun cancelledBankLeavesTheAdmissionQueueWhileTheOlderBankStillHoldsIt() = runBlocking {
        val admitted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val owner = thread(isDaemon = true) {
            // Both batches must enter admission. Smaller jobs intentionally bypass it.
            AudioRenderWorkers.mapIndexed((0..3).toList()) { _, _ ->
                admitted.countDown()
                release.await()
            }
        }
        try {
            assertTrue(admitted.await(5, TimeUnit.SECONDS))
            val caller = CompletableDeferred<Thread>()
            val obsolete = launch(Dispatchers.IO) {
                caller.complete(Thread.currentThread())
                shapeBank(List(4) { KitPad(it, "Cancelled", shortArrayOf(123)) }, KitDynamicsMode.HARD_127,
                    TailLimitMode.FULL, 1, MasterColorMode.CLEAN,
                    onPadReady = { fail("Queued bank rendered before admission") })
            }
            withTimeout(5_000) {
                val waiting = caller.await()
                while (waiting.state != Thread.State.WAITING) {
                    assertTrue("Bank exited before cancellation", obsolete.isActive)
                    delay(1)
                }
                obsolete.cancelAndJoin()
                assertTrue(obsolete.isCancelled)
                assertTrue(owner.isAlive)
            }
        } finally {
            release.countDown()
            owner.join(5_000)
        }
        assertFalse(owner.isAlive)
    }

    @Test fun aFailedRenderWorkerInterruptsAndJoinsTheOtherStripes() {
        assumeTrue(Runtime.getRuntime().availableProcessors() >= 4)
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val releaseFailure = CountDownLatch(1)
        val expected = IllegalStateException("render failure")
        val actual = assertThrows(IllegalStateException::class.java) {
            AudioRenderWorkers.mapIndexed((0..5).toList(), maxParallelism = 3) { i, _ ->
                when (i) {
                    1 -> try {
                        started.countDown()
                        check(CountDownLatch(1).await(5, TimeUnit.SECONDS)) { "Slow stripe was not interrupted" }
                    } finally {
                        stopped.countDown()
                    }
                    2 -> {
                        check(started.await(5, TimeUnit.SECONDS) && releaseFailure.await(5, TimeUnit.SECONDS))
                        throw expected
                    }
                    3 -> releaseFailure.countDown()
                }
            }
        }
        assertSame(expected, actual)
        assertEquals(0L, stopped.count)
        assertEquals((0..5).toList(), AudioRenderWorkers.mapIndexed((0..5).toList()) { i, _ -> i })
    }
}
