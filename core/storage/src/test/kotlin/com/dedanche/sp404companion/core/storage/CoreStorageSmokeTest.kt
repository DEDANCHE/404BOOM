package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CoreStorageSmokeTest {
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
}
