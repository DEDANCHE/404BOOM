package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MembraneDrumPatch
import com.dedanche.sp404companion.core.audio.ReggaeSkankArticulation
import com.dedanche.sp404companion.core.audio.ReggaeSkankPatch
import com.dedanche.sp404companion.core.audio.ReggaeSkankStyle
import com.dedanche.sp404companion.core.audio.ArcadePatch
import com.dedanche.sp404companion.core.audio.ArcadeStyle
import com.dedanche.sp404companion.core.audio.GlitchPatch
import com.dedanche.sp404companion.core.audio.GlitchStyle
import com.dedanche.sp404companion.core.audio.SfxPatch
import com.dedanche.sp404companion.core.audio.SfxStyle
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CoreStorageSmokeTest {
    @Test
    fun missingStagedFileCannotErasePreviousCommit() {
        val dir = Files.createTempDirectory("atomic_failure").toFile()
        try {
            val file = File(dir, "state")
            file.writeText("previous")
            val atomic = JvmAtomicFile(file)
            val stream = atomic.startWrite()
            stream.write(42)
            // Simulate losing the staged file just before replacement.
            stream.close()
            assertTrue(File(dir, "state.new").delete())
            val replacement = File(dir, "other").outputStream()
            val failure = runCatching { atomic.finishWrite(replacement) }.exceptionOrNull()
            atomic.failWrite(stream)
            assertTrue(failure is java.io.IOException)
            assertArrayEquals("previous".toByteArray(), atomic.openRead().use { it.readBytes() })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun jvmAtomicFileWritesAndReadsBack() {
        val dir = Files.createTempDirectory("404boom_atomic_test").toFile()
        try {
            val file = File(dir, "state.json")
            val atomic = JvmAtomicFile(file)
            val payload = """{"ok":true}""".toByteArray(Charsets.UTF_8)
            val stream = atomic.startWrite()
            stream.write(payload)
            atomic.finishWrite(stream)

            assertTrue(atomic.exists())
            val readBack = atomic.openRead().use { it.readBytes() }
            assertArrayEquals(payload, readBack)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun floatPcmToWavProducesRiffHeaderAndInvalidSmpIsRejected() {
        val wav = Sp404UsbProtocol.floatPcmToWav(
            floatArrayOf(0f, 0.25f, -0.25f, 0f),
            WavBitFormat.PCM_16BIT,
            44100,
            1,
            0
        )
        assertTrue(wav.size > 44)
        assertNull(Sp404UsbProtocol.parseRfwvSmp(byteArrayOf(1, 2, 3, 4)))
    }

    @Test
    fun localKitStorageSortsOutOfOrderPadManifestByIndex() {
        val dir = Files.createTempDirectory("404boom_sort_test").toFile()
        try {
            val kitDir = File(dir, "current_kit").apply { mkdirs() }
            val pcmBytes = ByteArray(4) { 0 }
            val pads = JSONArray()
            for (idx in 15 downTo 0) {
                val fileName = "drum_pad_%02d.pcm".format(java.util.Locale.ROOT, idx)
                File(kitDir, fileName).writeBytes(pcmBytes)
                pads.put(
                    JSONObject()
                        .put("index", idx)
                        .put("name", "PAD_$idx")
                        .put("muteGroup", 0)
                        .put("isLocked", false)
                )
            }
            val manifest = JSONObject().put("drumPads", pads)
            val storage = LocalKitStorage(dir)
            val restored = storage.loadEnginePads(manifest, 0)
            assertEquals((0..15).toList(), restored.map { it.index })
            assertEquals((0..15).map { "PAD_$it" }, restored.map { it.kitPad.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun skankPatchRoundTripsAndLegacyFxMixIsRemoved() {
        val original = ReggaeSkankPatch(
            style = ReggaeSkankStyle.PIANO_BANG,
            articulation = ReggaeSkankArticulation.MUTED,
            rootMidi = 60,
            voicing = 2,
            inversion = 1
        ).validated()
        val pad = KitPad(0, original.formattedName(), ShortArray(0), skankPatch = original)
        val encoded = PadPatchStorage.encode(pad)!!
        val json = JSONObject(encoded)
        val sk = json.getJSONObject("data").getJSONObject("skankPatch")
        sk.put("fxMix", 0.42)
        sk.remove("articulation")

        val restored = PadPatchStorage.restore(KitPad(0, "EMPTY", ShortArray(0)), json.toString())
        assertEquals(ReggaeSkankStyle.PIANO_BANG, restored.skankPatch?.style)
        assertEquals(ReggaeSkankArticulation.CHOP, restored.skankPatch?.articulation)
        assertEquals(original.voicing, restored.skankPatch?.voicing)
    }

    @Test
    fun membranePatchRollStrengthBackfillRoundTripsCleanly() {
        val pad = KitPad(0, "MEM", ShortArray(0), membranePatch = MembraneDrumPatch(rollStrength = 0.55f))
        val encoded = PadPatchStorage.encode(pad)!!
        val json = JSONObject(encoded)
        json.getJSONObject("data").getJSONObject("membranePatch").remove("rollStrength")
        val restored = PadPatchStorage.restore(KitPad(0, "EMPTY", ShortArray(0)), json.toString())
        assertEquals(0.55f, restored.membranePatch?.rollStrength ?: 0f, 1e-6f)
    }

    @Test
    fun sfxPatchRoundTripsCleanly() {
        val original = SfxPatch(
            style = SfxStyle.DUB_SIREN,
            freqHz = 560f,
            endFreqHz = 1120f,
            decayMs = 940f,
            lfoRateHz = 4.2f,
            lfoDepth = 0.75f
        ).validated()
        val pad = KitPad(0, original.formattedName(), ShortArray(0), sfxPatch = original)
        val encoded = PadPatchStorage.encode(pad)!!
        val restored = PadPatchStorage.restore(KitPad(0, "EMPTY", ShortArray(0)), encoded)
        assertEquals(SfxStyle.DUB_SIREN, restored.sfxPatch?.style)
        assertEquals(560f, restored.sfxPatch?.freqHz ?: 0f, 1e-3f)
        assertEquals(4.2f, restored.sfxPatch?.lfoRateHz ?: 0f, 1e-3f)
    }

    @Test
    fun arcadePatchRoundTripsCleanly() {
        val original = ArcadePatch(
            style = ArcadeStyle.EXPLOSION_8BIT,
            freqHz = 150f,
            decayMs = 560f,
            arpRateHz = 28f,
            duty = 0.50f,
            bits = 4,
            noiseMix = 0.92f
        ).validated()
        val pad = KitPad(0, original.formattedName(), ShortArray(0), arcadePatch = original)
        val encoded = PadPatchStorage.encode(pad)!!
        val restored = PadPatchStorage.restore(KitPad(0, "EMPTY", ShortArray(0)), encoded)
        assertEquals(ArcadeStyle.EXPLOSION_8BIT, restored.arcadePatch?.style)
        assertEquals(4, restored.arcadePatch?.bits)
        assertEquals(0.92f, restored.arcadePatch?.noiseMix ?: 0f, 1e-3f)
    }

    @Test
    fun glitchPatchRoundTripsCleanly() {
        val original = GlitchPatch(
            style = GlitchStyle.MODEM_FSK,
            freqHz = 1270f,
            decayMs = 620f,
            rateHz = 48f,
            crush = 0.14f,
            bits = 8,
            noiseMix = 0.08f
        ).validated()
        val pad = KitPad(0, original.formattedName(), ShortArray(0), glitchPatch = original)
        val encoded = PadPatchStorage.encode(pad)!!
        val restored = PadPatchStorage.restore(KitPad(0, "EMPTY", ShortArray(0)), encoded)
        assertEquals(GlitchStyle.MODEM_FSK, restored.glitchPatch?.style)
        assertEquals(8, restored.glitchPatch?.bits)
        assertEquals(48f, restored.glitchPatch?.rateHz ?: 0f, 1e-3f)
    }
}
