package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class MultiSamplerPresetBuilderTest {

    private fun testPad(index: Int, name: String, muteGroup: Int = 0, sampleCount: Int = 256): KitPad {
        val pcm = ShortArray(sampleCount) { i -> ((i * 137) % 16000).toShort() }
        return KitPad(
            padIndex = index,
            name = name,
            pcm = pcm,
            muteGroup = muteGroup
        )
    }

    @Test
    fun buildSfzMapsNotesAndMuteGroups() {
        val pads = listOf(
            MultiSamplerPresetBuilder.MappedPadWav(0, "Kick 1", "KICK_P01_00000001.wav", 0),
            MultiSamplerPresetBuilder.MappedPadWav(2, "Closed Hat", "CH_P03_00000002.wav", 1),
            MultiSamplerPresetBuilder.MappedPadWav(3, "Open Hat", "OH_P04_00000003.wav", 1)
        )
        val sfz = MultiSamplerPresetBuilder.buildSfz("Bank A Boom Bap", 92, pads)
        assertTrue(sfz.contains("<global>"))
        assertTrue(sfz.contains("loop_mode=one_shot"))
        assertTrue(sfz.contains("sample=KICK_P01_00000001.wav"))
        assertTrue(sfz.contains("key=36"))
        assertTrue(sfz.contains("key=38"))
        assertTrue(sfz.contains("group=1"))
        assertTrue(sfz.contains("off_by=1"))
        assertTrue(sfz.contains("off_mode=fast"))
        // Kick has muteGroup 0 so no choke opcode immediately after key=36
        val kickBlock = sfz.substringAfter("key=36").substringBefore("<region>")
        assertTrue(!kickBlock.contains("group="))
    }

    @Test
    fun buildMpcXpmProducesValidXmlAndEscapesSpecialChars() {
        val pads = listOf(
            MultiSamplerPresetBuilder.MappedPadWav(0, "Kick & <Sub>", "KICK_&_SUB_P01.wav", 0),
            MultiSamplerPresetBuilder.MappedPadWav(5, "Hat \"Closed\"", "CH_P06.wav", 2)
        )
        val xml = MultiSamplerPresetBuilder.buildMpcXpm("Bank A <Test> & Kit", pads)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(xml)))
        assertEquals("MPCVObject", doc.documentElement.nodeName)
        assertEquals(16, doc.getElementsByTagName("Instrument").length)
        assertEquals(16, doc.getElementsByTagName("PadNote").length)
        assertEquals(16, doc.getElementsByTagName("PadGroup").length)
        assertEquals("KICK_&_SUB_P01", doc.getElementsByTagName("SampleName").item(0).textContent)
        assertEquals("KICK_&_SUB_P01.wav", doc.getElementsByTagName("SampleFile").item(0).textContent)
        assertEquals("2", doc.getElementsByTagName("MuteGroup").item(5).textContent)
        assertEquals("CH_P06", doc.getElementsByTagName("SampleName").item(5).textContent)
        assertEquals("False", doc.getElementsByTagName("Active").item(1).textContent)
    }

    @Test
    fun exportLocalZipSingleAndMultiFormatIncludePresets() {
        val pads = listOf(
            testPad(0, "Kick", muteGroup = 0),
            testPad(1, "Closed Hat", muteGroup = 1),
            testPad(2, "Open Hat", muteGroup = 1)
        )

        // Single format (16-bit 48 kHz)
        val singleOut = ByteArrayOutputStream()
        Sp404LocalZipBuilder.exportLocalZip(
            outputStream = singleOut,
            bankChar = 'A',
            genreTag = "BOOM_BAP",
            suggestedBpm = 90,
            pads = pads,
            formats = setOf(WavBitFormat.PCM_16BIT),
            reserveExportSequenceStart = { 1L }
        )
        val singleEntries = readZipEntries(singleOut.toByteArray())
        assertTrue(singleEntries.keys.any { it.endsWith(".sfz") && !it.contains('/') })
        assertTrue(singleEntries.keys.any { it.endsWith(".xpm") && !it.contains('/') })
        assertTrue(singleEntries.keys.any { it.endsWith(".adg") && !it.contains('/') })
        assertTrue(singleEntries.keys.any { it.endsWith(".RTrackTemplate") && !it.contains('/') })
        val readme = singleEntries["README.txt"]?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(readme.contains(".xpm"))
        assertTrue(readme.contains(".sfz"))
        assertTrue(readme.contains(".adg"))
        assertTrue(readme.contains(".RTrackTemplate"))

        // Multi format (16-bit + 24-bit): presets live inside primary (16-bit) folder
        val multiOut = ByteArrayOutputStream()
        Sp404LocalZipBuilder.exportLocalZip(
            outputStream = multiOut,
            bankChar = 'B',
            genreTag = "JUNGLE",
            suggestedBpm = 165,
            pads = pads,
            formats = setOf(WavBitFormat.PCM_16BIT, WavBitFormat.PCM_24BIT),
            reserveExportSequenceStart = { 1L }
        )
        val multiEntries = readZipEntries(multiOut.toByteArray())
        val primaryFolder = WavBitFormat.PCM_16BIT.folderName
        val sfzName = multiEntries.keys.firstOrNull { it.startsWith("$primaryFolder/") && it.endsWith(".sfz") }
        val xpmName = multiEntries.keys.firstOrNull { it.startsWith("$primaryFolder/") && it.endsWith(".xpm") }
        val adgName = multiEntries.keys.firstOrNull { it.startsWith("$primaryFolder/") && it.endsWith(".adg") }
        val reaperName = multiEntries.keys.firstOrNull { it.startsWith("$primaryFolder/") && it.endsWith(".RTrackTemplate") }
        assertNotNull(sfzName)
        assertNotNull(xpmName)
        assertNotNull(adgName)
        assertNotNull(reaperName)
    }

    @Test
    fun exportLocalZipRespectsSelectiveSamplerFormats() {
        val pads = listOf(testPad(0, "Kick"), testPad(1, "Hat", muteGroup = 1))

        // MPC-only
        val mpcOut = ByteArrayOutputStream()
        Sp404LocalZipBuilder.exportLocalZip(
            outputStream = mpcOut,
            bankChar = 'A',
            genreTag = "MPC_KIT",
            suggestedBpm = 94,
            pads = pads,
            formats = setOf(WavBitFormat.PCM_16BIT),
            reserveExportSequenceStart = { 1L },
            samplerFormats = setOf(MultiSamplerFormat.MPC_XPM)
        )
        val mpcEntries = readZipEntries(mpcOut.toByteArray())
        assertTrue(mpcEntries.keys.any { it.endsWith(".xpm") })
        assertTrue(mpcEntries.keys.none { it.endsWith(".sfz") || it.endsWith(".adg") || it.endsWith(".RTrackTemplate") })
        val mpcReadme = mpcEntries["README.txt"]?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(mpcReadme.contains(".xpm"))
        assertTrue(!mpcReadme.contains(".adg"))

        // WAV-only (no preset)
        val wavOnlyOut = ByteArrayOutputStream()
        Sp404LocalZipBuilder.exportLocalZip(
            outputStream = wavOnlyOut,
            bankChar = 'B',
            genreTag = "RAW_WAV",
            suggestedBpm = 120,
            pads = pads,
            formats = setOf(WavBitFormat.PCM_16BIT),
            reserveExportSequenceStart = { 1L },
            samplerFormats = emptySet()
        )
        val wavOnlyEntries = readZipEntries(wavOnlyOut.toByteArray())
        assertTrue(wavOnlyEntries.keys.none {
            it.endsWith(".xpm") || it.endsWith(".sfz") || it.endsWith(".adg") || it.endsWith(".RTrackTemplate")
        })
        val wavOnlyReadme = wavOnlyEntries["README.txt"]?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(!wavOnlyReadme.contains("Multi-sampler presets included"))
    }

    @Test
    fun buildAbletonDrumRackAdgAndReaperTemplateAreValid() {
        val pads = listOf(
            MultiSamplerPresetBuilder.MappedPadWav(0, "Kick & Sub", "KICK_&_SUB_P01.wav", 0),
            MultiSamplerPresetBuilder.MappedPadWav(2, "Hat <Closed>", "CH_P03.wav", 1)
        )
        val adgBytes = MultiSamplerPresetBuilder.buildAbletonDrumRackAdg("404BOOM <Rack>", pads)
        val xml = GZIPInputStream(ByteArrayInputStream(adgBytes)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(xml)))
        assertEquals("Ableton", doc.documentElement.nodeName)
        assertEquals(1, doc.getElementsByTagName("DrumGroupDevice").length)
        assertEquals(2, doc.getElementsByTagName("DrumBranch").length)
        assertEquals(2, doc.getElementsByTagName("BranchInfo").length)
        val recv0 = doc.getElementsByTagName("ReceivingNote").item(0).attributes.getNamedItem("Value").nodeValue
        val recv2 = doc.getElementsByTagName("ReceivingNote").item(1).attributes.getNamedItem("Value").nodeValue
        assertEquals((128 - 36).toString(), recv0)
        assertEquals((128 - 38).toString(), recv2)
        val choke2 = doc.getElementsByTagName("ChokeGroup").item(1).attributes.getNamedItem("Value").nodeValue
        assertEquals("1", choke2)
        val relPathType0 = doc.getElementsByTagName("RelativePathType").item(0).attributes.getNamedItem("Value").nodeValue
        assertEquals("3", relPathType0)
        val relPath0 = doc.getElementsByTagName("RelativePath").item(0).attributes.getNamedItem("Value").nodeValue
        assertEquals("KICK_&_SUB_P01.wav", relPath0)

        val rtt = MultiSamplerPresetBuilder.buildReaperTrackTemplate("Bank A Kit", pads)
        assertTrue(rtt.contains("<TRACK"))
        assertTrue(rtt.contains("ISBUS 1 1"))
        assertTrue(rtt.contains("ISBUS 2 -1"))
        assertTrue(rtt.contains("<SOURCE WAVE"))
        assertTrue(rtt.contains("KICK_&_SUB_P01.wav"))
        assertTrue(rtt.contains("CH_P03.wav"))
    }

    @Test
    fun outboundWavStagerStagesFullKitWavFilesAndZipsWithPruning() {
        val tempRoot = Files.createTempDirectory("404boom_kit_stager_test").toFile()
        try {
            val pads = listOf(testPad(0, "Kick"), testPad(1, "Snare"))
            val wavPaths = OutboundWavStager.stageKitWavFiles(tempRoot, "KIT_TEST", pads, exportStereo = false)
            assertEquals(2, wavPaths.size)
            wavPaths.forEach { assertTrue(File(it).isFile) }

            // Same name & sample count but modified PCM produces a distinct cache folder (no stale WAV)
            val editedPads = listOf(
                KitPad(0, "Kick", ShortArray(256) { i -> ((i * 53) % 12000).toShort() }),
                testPad(1, "Snare")
            )
            val editedPaths = OutboundWavStager.stageKitWavFiles(tempRoot, "KIT_TEST", editedPads, exportStereo = false)
            assertTrue("Expected distinct cache path after PCM edit", editedPaths[0] != wavPaths[0])

            var lastZip: String? = null
            for (i in 0 until 15) {
                lastZip = OutboundWavStager.stageKitZip(tempRoot, "kit_$i.zip") { out ->
                    out.write(byteArrayOf(0x50, 0x4B, 0x05, 0x06))
                }
            }
            assertNotNull(lastZip)
            assertTrue(File(lastZip!!).isFile)
            val kitRoot = File(tempRoot, "drag_kits")
            val entryCount = kitRoot.listFiles()?.size ?: 0
            assertTrue("Expected <= 12 entries in drag_kits, got $entryCount", entryCount <= 12)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun outboundWavStagerCreatesValidWavCachesAndPrunesTo24Buckets() {
        val tempRoot = Files.createTempDirectory("404boom_stager_test").toFile()
        try {
            val pad = testPad(0, "Kick/Sub! 1", sampleCount = 128)
            val firstPath = OutboundWavStager.stagePadWav(tempRoot, pad, padIndex = 0, exportStereo = false)
            assertNotNull(firstPath)
            val firstFile = File(firstPath!!)
            assertTrue(firstFile.isFile)
            assertEquals(44L + 128L * 2L, firstFile.length())
            val wavHeader = firstFile.readBytes().copyOfRange(0, 4).toString(Charsets.US_ASCII)
            assertEquals("RIFF", wavHeader)

            // Cache hit returns identical path
            val secondPath = OutboundWavStager.stagePadWav(tempRoot, pad, padIndex = 0, exportStereo = false)
            assertEquals(firstPath, secondPath)

            // Empty pad returns null
            val emptyPad = KitPad(padIndex = 1, name = "Empty", pcm = ShortArray(0))
            assertNull(OutboundWavStager.stagePadWav(tempRoot, emptyPad, padIndex = 1, exportStereo = false))

            // Create 30 distinct buckets and confirm pruning caps at 24
            var lastPath: String? = null
            for (i in 0 until 30) {
                val p = testPad(i % 16, "Hit_$i", sampleCount = 64 + i)
                lastPath = OutboundWavStager.stagePadWav(tempRoot, p, padIndex = i % 16, exportStereo = false)
            }
            assertNotNull(lastPath)
            assertTrue(File(lastPath!!).isFile)
            val dragRoot = File(tempRoot, "drag_wav")
            val bucketCount = dragRoot.listFiles { f -> f.isDirectory }?.size ?: 0
            assertTrue("Expected <= 24 buckets, got $bucketCount", bucketCount <= 24)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                result[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        return result
    }
}
