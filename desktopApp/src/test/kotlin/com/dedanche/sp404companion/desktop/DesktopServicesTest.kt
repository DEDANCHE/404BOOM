package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.storage.PlatformPaths
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class DesktopServicesTest {
    @Test
    fun damagedProjectIsNotReplacedByPartialUpdate() {
        val root = Files.createTempDirectory("404boom_damaged").toFile()
        try {
            val store = DesktopKeyValueStore(PlatformPaths(root, root), "project")
            assertTrue(store.commit(mapOf("pattern_1" to "previous")))
            val file = File(root, "prefs/project.json")
            file.writeText("{broken")
            assertTrue(store.all().isEmpty())
            assertFalse(store.commit(mapOf("mix_1" to 123)))
            assertEquals("{broken", file.readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun oversizedAudioFailsBeforeOpeningStream() = runBlocking {
        val source = object : com.dedanche.sp404companion.core.storage.PlatformDocumentSource {
            override val displayName = "large.wav"
            override val sizeBytes = 48L * 1024 * 1024 + 1
            override fun openInputStream(): java.io.InputStream = error("Unexpected read")
        }
        val failure = JvmAudioDecoder().decode(source).exceptionOrNull()
        assertEquals("Audio source exceeds 48 MiB", failure?.message)
    }

    @Test
    fun desktopKeyValueStoreHandlesPayloadsOver16KbAndTypes() {
        val root = Files.createTempDirectory("404boom_kv_test").toFile()
        try {
            val paths = PlatformPaths(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val largePayload = "A".repeat(20_000)
            val store1 = DesktopKeyValueStore(paths, "test_ns")
            assertTrue(
                store1.commit(
                    mapOf(
                        "large" to largePayload,
                        "intVal" to 42,
                        "longVal" to 9_000_000_000L,
                        "floatVal" to 1.5f,
                        "doubleVal" to 3.25,
                        "boolVal" to true,
                        "toDelete" to "gone"
                    )
                )
            )
            assertTrue(store1.commit(mapOf("toDelete" to null)))

            val store2 = DesktopKeyValueStore(paths, "test_ns")
            val loaded = store2.all()
            assertEquals(largePayload, loaded["large"])
            assertEquals(42, loaded["intVal"])
            assertEquals(9_000_000_000L, loaded["longVal"])
            assertEquals(1.5f, loaded["floatVal"])
            assertEquals(3.25, loaded["doubleVal"])
            assertEquals(true, loaded["boolVal"])
            assertFalse(loaded.containsKey("toDelete"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun jvmAudioDecoderDecodesSyntheticWavFile() = runBlocking {
        val root = Files.createTempDirectory("404boom_wav_test").toFile()
        try {
            val wavFile = File(root, "kick.wav")
            val frames = 128
            val buf = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray(Charsets.US_ASCII))
            buf.putInt(36 + frames * 2)
            buf.put("WAVE".toByteArray(Charsets.US_ASCII))
            buf.put("fmt ".toByteArray(Charsets.US_ASCII))
            buf.putInt(16)
            buf.putShort(1)
            buf.putShort(1)
            buf.putInt(48000)
            buf.putInt(96000)
            buf.putShort(2)
            buf.putShort(16)
            buf.put("data".toByteArray(Charsets.US_ASCII))
            buf.putInt(frames * 2)
            for (i in 0 until frames) buf.putShort(((i % 16) * 1000).toShort())
            wavFile.writeBytes(buf.array())

            val result = JvmAudioDecoder().decode(FileDocumentSource(wavFile))
            assertTrue(result.isSuccess)
            val decoded = result.getOrThrow()
            assertEquals(frames, decoded.pcmData.size)
            assertEquals(48000, decoded.sampleRate)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun desktopIoPrefsPersistMidiAndAudioSelections() {
        val root = Files.createTempDirectory("404boom_io_prefs").toFile()
        try {
            val paths = PlatformPaths(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val prefs1 = DesktopKeyValueStore(paths, "desktop_io")
            val audio1 = JvmTrXsAudioBackend()
            val bridge1 = DesktopAudioPlatformBridge(audio1, prefs1)
            val midi1 = JvmSp404MidiBackend(prefs = prefs1)

            bridge1.selectOutputDevice("Studio Interface")
            midi1.selectOutputPort("SP-404MKII MIDI")
            midi1.close()
            audio1.release()

            val prefs2 = DesktopKeyValueStore(paths, "desktop_io")
            val audio2 = JvmTrXsAudioBackend()
            val bridge2 = DesktopAudioPlatformBridge(audio2, prefs2)
            val midi2 = JvmSp404MidiBackend(prefs = prefs2)

            assertEquals("Studio Interface", bridge2.selectedOutputDeviceName())
            assertEquals("SP-404MKII MIDI", midi2.selectedOutputPortName())

            bridge2.selectOutputDevice(null)
            midi2.selectOutputPort(null)
            midi2.close()
            audio2.release()

            val prefs3 = DesktopKeyValueStore(paths, "desktop_io")
            val audio3 = JvmTrXsAudioBackend()
            val bridge3 = DesktopAudioPlatformBridge(audio3, prefs3)
            val midi3 = JvmSp404MidiBackend(prefs = prefs3)
            assertEquals(null, bridge3.selectedOutputDeviceName())
            assertEquals(null, midi3.selectedOutputPortName())
            midi3.close()
            audio3.release()
        } finally {
            root.deleteRecursively()
        }
    }
}
