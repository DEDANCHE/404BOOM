package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.storage.JvmAtomicFile
import com.dedanche.sp404companion.core.storage.KeyValueStore
import com.dedanche.sp404companion.ui.screens.formatShortFileSize
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderOptimizationRegressionTest {

    private fun testSignal(frames: Int = 2048): FloatArray = FloatArray(frames) { i ->
        (0.65 * sin(2.0 * PI * 180.0 * i / 48000.0) + 0.25 * sin(2.0 * PI * 3200.0 * i / 48000.0)).toFloat()
    }

    @Test
    fun masterColorInPlaceIsBitExactAcrossAllModes() {
        val src = testSignal()
        for (mode in MasterColorMode.entries) {
            val outOfPlace = MasterColorProcessor.processFloat(src, mode, 48000, inPlace = false)
            val inPlaceBuf = src.copyOf()
            val inPlace = MasterColorProcessor.processFloat(inPlaceBuf, mode, 48000, inPlace = true)
            assertArrayEquals("Mismatch for $mode", outOfPlace, inPlace, 0f)
        }
    }

    @Test
    fun kitHeadroomInPlaceIsBitExact() {
        val cases = listOf(
            testSignal() to 1.0,
            testSignal() to 0.65,
            testSignal() to 0.0,
            FloatArray(256) { 0f } to 0.5,
            FloatArray(128) { if (it == 10) Float.NaN else 0.25f } to 1.0
        )
        for ((src, gain) in cases) {
            val outOfPlace = KitHeadroom.matchHeadroomFloat(src, targetRmsDbfs = -14.5f, postGain = gain, inPlace = false)
            val inPlaceBuf = src.copyOf()
            val inPlace = KitHeadroom.matchHeadroomFloat(inPlaceBuf, targetRmsDbfs = -14.5f, postGain = gain, inPlace = true)
            assertArrayEquals(outOfPlace, inPlace, 0f)
        }
    }

    @Test
    fun spectralPolishInPlaceIsBitExact() {
        val snarePad = KitPad(1, "Snare", ShortArray(0), drumPatch = DrumPatch.default(DrumVoice.SNARE))
        val src = testSignal()
        val outOfPlace = KitShaper.applyVoiceSpectralPolishFloat(src, snarePad, 48000, inPlace = false)
        val inPlaceBuf = src.copyOf()
        val inPlace = KitShaper.applyVoiceSpectralPolishFloat(inPlaceBuf, snarePad, 48000, inPlace = true)
        assertArrayEquals(outOfPlace, inPlace, 0f)
    }

    @Test
    fun rawSynthCachePreservesExactReshapeAcrossColorAndTailChanges() {
        val basePads = listOf(
            KitPad(0, "Kick", ShortArray(0), drumPatch = DrumPatch.default(DrumVoice.KICK)),
            KitPad(1, "Snare", ShortArray(0), fmPatch = FmDrumPatch(voice = DrumVoice.SNARE, carrierHz = 190f, decayMs = 220f)),
            KitPad(2, "Sub", ShortArray(0), sub808Patch = Sub808Patch())
        )
        val first = KitShaper.shapeKit(
            basePads, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, MasterColorMode.CLEAN
        )
        val reshaped = KitShaper.shapeKit(
            first.map { it.copy(preserveRenderedAudio = false) },
            KitDynamicsMode.HARD_127, TailLimitMode.TIGHT_035S, 404, MasterColorMode.SP303_VINYL
        )
        for (pad in reshaped) {
            val recreated = KitShaper.recreatePad(pad) {}
            assertArrayEquals("Reshaped pad ${pad.name} drifted from cold recreate", recreated.pcm, pad.pcm)
        }
    }

    @Test
    fun offlineFloatAdmissionCopyHandlesAllTargetSizes() {
        val src = floatArrayOf(1f, 2f, 3f, 4f)
        assertArrayEquals(floatArrayOf(1f, 2f), OfflineFloatAdmission.copy(src, 2), 0f)
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f), OfflineFloatAdmission.copy(src, 4), 0f)
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f, 0f, 0f), OfflineFloatAdmission.copy(src, 6), 0f)
    }

    @Test
    fun floatRenderCaptureWriterMatchesStaticApi() {
        assertNull(FloatRenderCapture.currentWriter())
        val viaStatic = FloatRenderCapture.captureNative {
            FloatRenderCapture.record(0.25)
            FloatRenderCapture.record(-0.5)
            FloatRenderCapture.scaleLast(0.5)
            FloatRenderCapture.finishNative(2, exactLength = true, fadeEnd = false)
        }
        val viaWriter = FloatRenderCapture.captureNative {
            val writer = requireNotNull(FloatRenderCapture.currentWriter())
            writer.record(0.25)
            writer.record(-0.5)
            writer.scaleLast(0.5)
            FloatRenderCapture.finishNative(2, exactLength = true, fadeEnd = false)
        }
        assertArrayEquals(viaStatic, viaWriter, 0f)
        assertEquals(0f, viaWriter[0], 0f)
        assertEquals(0f, viaWriter[1], 0f)
    }

    @Test
    fun formatShortFileSizeFormatsUnitsAndClampsNegative() {
        assertEquals("0 B", formatShortFileSize(-5L))
        assertEquals("512 B", formatShortFileSize(512L))
        assertEquals("1.5 KB", formatShortFileSize(1536L))
        assertEquals("2.0 MB", formatShortFileSize(2L * 1024L * 1024L))
        assertEquals("1.0 GB", formatShortFileSize(1024L * 1024L * 1024L))
    }

    @Test
    fun jvmAtomicFilePreservesCommittedDataOnFailWriteAndRecoversBackup() {
        val dir = Files.createTempDirectory("jvm_atomic_test").toFile()
        try {
            val target = File(dir, "state.bin")
            val atomic = JvmAtomicFile(target)
            val s1 = atomic.startWrite()
            s1.write("first".toByteArray())
            atomic.finishWrite(s1)
            assertTrue(atomic.exists())
            assertEquals("first", atomic.openRead().use { it.readBytes().decodeToString() })

            val s2 = atomic.startWrite()
            s2.write("corrupt".toByteArray())
            atomic.failWrite(s2)
            assertEquals("first", atomic.openRead().use { it.readBytes().decodeToString() })

            val s3 = atomic.startWrite()
            s3.write("second".toByteArray())
            atomic.finishWrite(s3)
            assertEquals("second", atomic.openRead().use { it.readBytes().decodeToString() })

            atomic.delete()
            assertFalse(atomic.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun seqProjectStorageWorksWithPureJvmKeyValueStore() {
        val backing = mutableMapOf<String, Any?>()
        val store = object : KeyValueStore {
            override fun all(): Map<String, Any?> = backing.toMap()
            override fun commit(mutations: Map<String, Any?>): Boolean {
                for ((k, v) in mutations) {
                    if (v == null) backing.remove(k) else backing[k] = v
                }
                return true
            }
        }
        val storage = SeqProjectStorage(store)
        val addr = SeqAddress(0, 3)
        val pattern = SeqPattern(bpm = 128)
        val mix = SeqMix(96, true, -12)
        storage.savePattern(addr, pattern)
        storage.saveMix(addr, mix)

        val loaded = SeqProjectStorage(store).load()
        assertEquals(pattern, loaded.patterns[addr])
        assertEquals(mix, loaded.mix[addr])
    }
}
