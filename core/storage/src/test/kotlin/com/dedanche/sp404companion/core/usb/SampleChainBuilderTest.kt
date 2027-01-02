package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

class SampleChainBuilderTest {

    private fun testPad(index: Int, name: String, frames: Int, stereo: Boolean = false): KitPad {
        val mono = ShortArray(frames) { i -> ((i * 197 + index * 31) % 16000).toShort() }
        val st = if (stereo) ShortArray(frames * 2) { i -> mono[i / 2] } else null
        return KitPad(padIndex = index, name = name, pcm = mono, stereoPcm = st)
    }

    @Test
    fun buildChainCreatesValidCueWavAndOctatrackOtMonoAndStereo() {
        for (stereo in listOf(false, true)) {
            val pads = listOf(
                testPad(0, "Kick", 200, stereo),
                testPad(1, "Snare", 512, stereo),
                testPad(2, "Hat", 128, stereo)
            )
            val bundle = SampleChainBuilder.buildChain(
                bankChar = 'A',
                genreTag = "BOOMBAP",
                suggestedBpm = 92,
                pads = pads,
                exportStereo = stereo,
                sampleRate = 48000,
                inputSampleRate = 48000
            )
            assertEquals(512, bundle.sliceFrames)
            assertEquals(512 * 16, bundle.totalFrames)
            assertEquals(if (stereo) 2 else 1, bundle.channels)

            // Verify WAV header, RIFF size, cue chunk, and LIST/adtl/labl chunk
            val wav = ByteBuffer.wrap(bundle.wavBytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF", bundle.wavBytes.copyOfRange(0, 4).toString(Charsets.US_ASCII))
            assertEquals(bundle.wavBytes.size - 8, wav.getInt(4))
            assertEquals("WAVE", bundle.wavBytes.copyOfRange(8, 12).toString(Charsets.US_ASCII))
            assertEquals("fmt ", bundle.wavBytes.copyOfRange(12, 16).toString(Charsets.US_ASCII))
            assertEquals(16, wav.getInt(16))
            assertEquals(1, wav.getShort(20).toInt())
            assertEquals(if (stereo) 2 else 1, wav.getShort(22).toInt())
            assertEquals(48000, wav.getInt(24))
            assertEquals("data", bundle.wavBytes.copyOfRange(36, 40).toString(Charsets.US_ASCII))
            val dataSize = wav.getInt(40)
            assertEquals(bundle.totalFrames * bundle.channels * 2, dataSize)

            val cueOffset = 44 + dataSize
            assertEquals("cue ", bundle.wavBytes.copyOfRange(cueOffset, cueOffset + 4).toString(Charsets.US_ASCII))
            assertEquals(4 + 24 * 16, wav.getInt(cueOffset + 4))
            assertEquals(16, wav.getInt(cueOffset + 8))
            for (i in 0 until 16) {
                val entry = cueOffset + 12 + i * 24
                assertEquals(i + 1, wav.getInt(entry))
                assertEquals(i * 512, wav.getInt(entry + 4))
                assertEquals("data", bundle.wavBytes.copyOfRange(entry + 8, entry + 12).toString(Charsets.US_ASCII))
                assertEquals(i * 512, wav.getInt(entry + 20))
            }

            val listOffset = cueOffset + 12 + 24 * 16
            assertEquals("LIST", bundle.wavBytes.copyOfRange(listOffset, listOffset + 4).toString(Charsets.US_ASCII))
            val listSize = wav.getInt(listOffset + 4)
            assertEquals("adtl", bundle.wavBytes.copyOfRange(listOffset + 8, listOffset + 12).toString(Charsets.US_ASCII))
            assertEquals(bundle.wavBytes.size, listOffset + 8 + listSize)

            // Verify Octatrack .ot binary
            assertEquals(832, bundle.otBytes.size)
            val ot = ByteBuffer.wrap(bundle.otBytes).order(ByteOrder.BIG_ENDIAN)
            assertEquals("FORM", bundle.otBytes.copyOfRange(0, 4).toString(Charsets.US_ASCII))
            assertEquals(0, ot.getInt(4))
            assertEquals("DPS1SMPA", bundle.otBytes.copyOfRange(8, 16).toString(Charsets.US_ASCII))
            assertEquals(92 * 24, ot.getInt(23))
            assertEquals(0, ot.getInt(46)) // trimStart
            assertEquals(bundle.totalFrames, ot.getInt(50)) // trimEnd
            for (i in 0 until 16) {
                val slicePos = 58 + i * 12
                assertEquals(i * 512, ot.getInt(slicePos))
                assertEquals((i + 1) * 512, ot.getInt(slicePos + 4))
                assertEquals(-1, ot.getInt(slicePos + 8))
            }
            assertEquals(16, ot.getInt(826))
            var expectedChecksum = 0
            for (i in 16..829) {
                expectedChecksum += bundle.otBytes[i].toInt() and 0xFF
            }
            assertEquals(expectedChecksum and 0xFFFF, ot.getShort(830).toInt() and 0xFFFF)
        }
    }

    @Test
    fun exportSampleChainZipContainsWavOtAndReadme() {
        val out = ByteArrayOutputStream()
        SampleChainBuilder.exportSampleChainZip(
            outputStream = out,
            bankChar = 'C',
            genreTag = "DUB",
            suggestedBpm = 138,
            pads = listOf(testPad(0, "Sub Kick", 300), testPad(1, "Skank", 450)),
            exportStereo = false
        )
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        assertNotNull(entries.keys.firstOrNull { it.endsWith(".wav") })
        assertNotNull(entries.keys.firstOrNull { it.endsWith(".ot") })
        val readme = entries["README_CHAIN.txt"]?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(readme.contains("Octatrack"))
        assertTrue(readme.contains("SLICE 01"))
        assertTrue(readme.contains("SLICE 16"))
    }

    @Test
    fun exportSampleChainZipCanIncludeIndividualWavsAtSelectedRate() {
        val out = ByteArrayOutputStream()
        SampleChainBuilder.exportSampleChainZip(
            outputStream = out,
            bankChar = 'D',
            genreTag = "DUB",
            suggestedBpm = 136,
            pads = listOf(testPad(0, "Kick", 480), testPad(1, "Snare", 600)),
            exportStereo = false,
            sampleRate = SampleChainBuilder.SAMPLE_RATE,
            includeIndividualWavs = true
        )
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        assertTrue(entries.keys.any { it.startsWith("SLICES/01_") && it.endsWith(".wav") })
        assertTrue(entries.keys.any { it.startsWith("SLICES/02_") && it.endsWith(".wav") })
        val readme = entries["README_CHAIN.txt"]?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(readme.contains("SLICES/"))
        assertTrue(readme.contains("48000 Hz"))
    }
}
