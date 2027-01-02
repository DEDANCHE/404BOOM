package com.dedanche.sp404companion.core.trxs

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FormatT8kT6kTest {
    @Test fun romOnlyAutosavesRetainEditsAndStillRejectHardwareExport() {
        for (machine in MachineType.entries) {
            val kit = KitData(machine = machine, name = "ROM EDIT")
            kit.slots[0].apply {
                level = 43
                pan = 17
                decay = 89
                tune = -32
                color = 4
            }
            val saved = FormatT8kT6k.serializeAutosave(kit)
            val restored = FormatT8kT6k.readKitBytes(saved, "active${kit.extension}")
            assertEquals(machine, restored.machine)
            assertEquals(kit.name, restored.name)
            assertEquals(0, restored.userSampleCount)
            assertEquals(kit.slots[0], restored.slots[0])
            assertThrows(IllegalArgumentException::class.java) { FormatT8kT6k.serializeKit(kit) }
        }
    }

    @Test fun generatedNamesRouteToTheIntendedPads() {
        val kit = KitData(machine = MachineType.TR_8S)
        val targets = mapOf(
            "CYM_FM_ride_P12" to "RC", "TOM_VA_high_tom_P11" to "HT",
            "TOM_OLD_mid_tom_P10" to "MT", "SHK_OLD_cabasa_P14" to "RS",
            "PRC_MDL_timbale_P10" to "RS", "BD_MDL_kick_P01" to "BD"
        )
        for ((name, expected) in targets) {
            val (index, category) = TrSampleClassifier.findDropTargetSlot(kit, name)
            assertEquals(name, expected, kit.slots[index].padId)
            if (expected == "RS") assertEquals(8, category)
        }
    }

    @Test fun folderSkipsFailedDecodesAndReservesExactMatches() {
        val files = listOf("bad", "kick_bad", "kick_ok", "ride1", "ride2", "crash", "good")
        val attempts = mutableSetOf<String>()
        val result = TrSampleClassifier.mapFolder(listOf("BD", "RC", "CC", "SD", "LT"), files, { it }) {
            assertTrue(attempts.add(it))
            it.takeUnless { name -> name.endsWith("bad") }
        }
        assertEquals("kick_ok", result[0])
        assertEquals("ride1", result[1])
        assertEquals("crash", result[2])
        assertEquals(5, result.size)
        assertEquals(files.toSet(), attempts)
    }

    @Test
    fun hardwareKitBodyRejectsMissingUserSamplePayload() {
        val kit = KitData(machine = MachineType.TR_8S, name = "USER SAMPLE")
        kit.slots[0].audio = ShortArray(512) { it.toShort() }
        val serialized = FormatT8kT6k.serializeKit(kit)
        val bodyStart = FormatT8kT6k.HEADER_SIZE + FormatT8kT6k.CHUNK_HEADER_SIZE +
            16 + FormatT8kT6k.CHUNK_HEADER_SIZE
        val body = serialized.copyOfRange(bodyStart, bodyStart + FormatT8kT6k.KIT_CHUNK_SIZE)

        assertThrows(IllegalStateException::class.java) {
            FormatT8kT6k.parseKitFromBody(body, MachineType.TR_8S)
        }
    }

    @Test
    fun readKitBytesRejectsAggregateWaveAudioAboveHardwareLimit() {
        val sampleCount = KitData.MAX_KIT_BYTES / KitData.MAX_SAMPLE_BYTES + 1
        val toneBody = ByteArray(sampleCount * 36)
        val pcmtBody = ByteArray(sampleCount * 64)
        val waveBody = ByteArrayOutputStream()
        val paddedSample = ByteArray(KitData.MAX_SAMPLE_BYTES)
        val sampleCrc = FormatT8kT6k.calculateCrc32(paddedSample).toInt()
        repeat(sampleCount) { index ->
            val pcmt = ByteBuffer.wrap(pcmtBody, index * 64, 64).order(ByteOrder.LITTLE_ENDIAN)
            pcmt.putInt(0x10, KitData.MAX_SAMPLE_BYTES / 2 - 1)
            pcmt.putInt(0x18, 44100)
            pcmtBody[index * 64 + 0x1C] = 1

            val smplHeader = ByteArray(16)
            System.arraycopy("SMPL".toByteArray(Charsets.US_ASCII), 0, smplHeader, 0, 4)
            val smpl = ByteBuffer.wrap(smplHeader).order(ByteOrder.LITTLE_ENDIAN)
            smpl.putInt(0x04, paddedSample.size)
            smpl.putInt(0x08, sampleCrc)
            smpl.putInt(0x0C, FormatT8kT6k.calculateCrc32(smplHeader, 0, 12).toInt())
            waveBody.write(smplHeader)
            waveBody.write(paddedSample)
        }

        val kit = KitData(machine = MachineType.TR_8S)
        val romToneIds = kit.slots.map { it.romToneId ?: 0 }
        val bytes = buildTestKitFile(
            kitBody = FormatT8kT6k.buildKitBody(kit, romToneIds),
            toneBody = toneBody,
            pcmtBody = pcmtBody,
            waveBody = waveBody.toByteArray(),
            sampleCount = sampleCount
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            FormatT8kT6k.readKitBytes(bytes)
        }
        assertTrue(error.message.orEmpty().contains("SMPL audio total exceeds 12 MB kit limit"))
    }

    @Test
    fun testKitSerializationAndRoundTrip() {
        val kit = KitData(machine = MachineType.TR_8S, name = "KOTLIN 909")
        assertEquals(11, kit.padCount)

        // Pad 0 (BD): 44.1 kHz, 1000 frames mono
        val bdAudio = ShortArray(1000) { (it * 30).toShort() }
        kit.slots[0].audio = bdAudio
        kit.slots[0].name = "KICK 909"
        kit.slots[0].sampleRate = 44100
        kit.slots[0].channels = 1
        kit.slots[0].level = 110
        kit.slots[0].pan = 50
        kit.slots[0].tune = -12
        kit.slots[0].decay = 80

        // Pad 1 (SD): 44.1 kHz, 2000 frames stereo (4000 shorts interleaved)
        val sdAudio = ShortArray(4000) { if (it % 2 == 0) (it * 5).toShort() else (-it * 5).toShort() }
        kit.slots[1].audio = sdAudio
        kit.slots[1].name = "SNARE 909 ST"
        kit.slots[1].sampleRate = 44100
        kit.slots[1].channels = 2
        kit.slots[1].level = 95
        kit.slots[1].pan = 85
        kit.slots[1].tune = 7
        kit.slots[1].decay = 55

        assertEquals(2, kit.userSampleCount)
        assertEquals(2, kit.totalAllocatedBlocks)

        val serialized = FormatT8kT6k.serializeKit(kit)
        assertEquals("T8K ", String(serialized, 0, 4, Charsets.US_ASCII))
        assertTrue(serialized.size >= FormatT8kT6k.HEADER_SIZE + (2 * FormatT8kT6k.BLOCK_SIZE))

        val reloaded = FormatT8kT6k.readKitBytes(serialized)
        assertEquals(MachineType.TR_8S, reloaded.machine)
        assertEquals("KOTLIN 909", reloaded.name)
        assertEquals(2, reloaded.userSampleCount)
        assertEquals(2, reloaded.totalAllocatedBlocks)

        assertTrue(reloaded.slots[0].isUserSample)
        assertEquals("KICK 909", reloaded.slots[0].name)
        assertEquals(44100, reloaded.slots[0].sampleRate)
        assertEquals(1, reloaded.slots[0].channels)
        assertEquals(1000, reloaded.slots[0].frameCount)
        assertArrayEquals(bdAudio, reloaded.slots[0].audio)
        assertEquals(110, reloaded.slots[0].level)
        assertEquals(50, reloaded.slots[0].pan)
        assertEquals(-12, reloaded.slots[0].tune)
        assertEquals(80, reloaded.slots[0].decay)

        assertTrue(reloaded.slots[1].isUserSample)
        assertEquals("SNARE 909 ST", reloaded.slots[1].name)
        assertEquals(2, reloaded.slots[1].channels)
        assertEquals(2000, reloaded.slots[1].frameCount)
        assertArrayEquals(sdAudio, reloaded.slots[1].audio)
        assertFalse(reloaded.slots[2].isUserSample)
    }

    @Test
    fun testPack7Unpack7AndWavParser() {
        val raw = ByteArray(100) { (it * 3 - 50).toByte() }
        val packed = RolandUsbMidi.pack7(raw)
        val unpacked = RolandUsbMidi.unpack7(packed)
        assertArrayEquals(raw, unpacked)

        val numFrames = 250
        val channels = 2
        val dataBytes = numFrames * channels * 2
        val wavBuf = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        wavBuf.put("RIFF".toByteArray(Charsets.US_ASCII))
        wavBuf.putInt(36 + dataBytes)
        wavBuf.put("WAVE".toByteArray(Charsets.US_ASCII))
        wavBuf.put("fmt ".toByteArray(Charsets.US_ASCII))
        wavBuf.putInt(16)
        wavBuf.putShort(1)
        wavBuf.putShort(channels.toShort())
        wavBuf.putInt(44100)
        wavBuf.putInt(44100 * channels * 2)
        wavBuf.putShort((channels * 2).toShort())
        wavBuf.putShort(16)
        wavBuf.put("data".toByteArray(Charsets.US_ASCII))
        wavBuf.putInt(dataBytes)
        for (i in 0 until numFrames * channels) {
            wavBuf.putShort((i * 10).toShort())
        }
        val wavInfo = TrDspProcessor.parseWavInfo(wavBuf.array())
        assertNotNull(wavInfo)
        assertEquals(44100, wavInfo!!.sampleRate)
        assertEquals(2, wavInfo.channels)
        assertEquals(numFrames * channels, wavInfo.audio.size)
    }

    @Test
    fun testKitConversionTR8StoTR6S() {
        val kit8 = KitData(machine = MachineType.TR_8S, name = "CROSS CONV")
        val sample = ShortArray(500) { 1000.toShort() }

        kit8.slots[0].audio = sample.clone() // BD
        kit8.slots[6].audio = sample.clone() // HC
        kit8.slots[7].audio = sample.clone() // CH

        val kit6 = FormatT8kT6k.convertKitMachine(kit8, MachineType.TR_6S)
        assertEquals(MachineType.TR_6S, kit6.machine)
        assertEquals(6, kit6.padCount)
        assertEquals("CROSS CONV", kit6.name)
        assertTrue(kit6.slots[0].isUserSample)
        assertTrue(kit6.slots[3].isUserSample)
        assertTrue(kit6.slots[4].isUserSample)

        val kit8Restored = FormatT8kT6k.convertKitMachine(kit6, MachineType.TR_8S)
        assertEquals(MachineType.TR_8S, kit8Restored.machine)
        assertEquals(11, kit8Restored.padCount)
        assertTrue(kit8Restored.slots[0].isUserSample)
        assertTrue(kit8Restored.slots[6].isUserSample)
        assertTrue(kit8Restored.slots[7].isUserSample)
    }

    @Test
    fun testDspProcessorSampleOpsAndResample48kTo44k1() {
        val bd = ShortArray(4410) { (it * 5).toShort() }
        val (downsampled, rate) = TrDspProcessor.downsample22k(bd, 44100, 1)
        assertEquals(22050, rate)
        assertEquals(bd.size / 2, downsampled.size)

        val mono = TrDspProcessor.convertToMono(ShortArray(2000) { 100.toShort() }, 2)
        assertEquals(1000, mono.size)

        val norm = TrDspProcessor.normalize(ShortArray(100) { 1000.toShort() })
        assertEquals(32700, norm.maxOf { kotlin.math.abs(it.toInt()) })

        val trimmed = TrDspProcessor.trim(ShortArray(1000) { it.toShort() }, 1, 0.2f, 0.8f)
        assertEquals(600, trimmed.size)

        val fitted = TrDspProcessor.fitToOneBlock(ShortArray(80000) { 500.toShort() }, 44100, 1)
        assertEquals(65536, fitted.size)

        // 48000 Hz -> 44100 Hz resampling
        val sr48 = ShortArray(4800) { (kotlin.math.sin(it * 0.1) * 16000).toInt().toShort() }
        val sr44 = TrDspProcessor.resample(sr48, 48000, 44100, 1)
        assertEquals(4410, sr44.size)
    }

    @Test
    fun testSampleClassifierAndDropTarget() {
        val dummyPcm = ShortArray(500)
        val kit6 = KitData(machine = MachineType.TR_6S)
        val (slot1, _) = TrSampleClassifier.findDropTargetSlot(kit6, "909_KICK_PUNCH")
        assertEquals(0, slot1) // BD
        kit6.slots[0].audio = dummyPcm.clone()
        val (slot2, _) = TrSampleClassifier.findDropTargetSlot(kit6, "ANOTHER_KICK")
        assertEquals(1, slot2) // First free slot (SD) since BD is occupied
    }

    @Test
    fun testSoundDesignPadSwapAndSdZip() {
        val audio = ShortArray(200) { (it * 10).toShort() }
        assertEquals(100, TrDspProcessor.pitchShift(audio, 1, 12f).size)
        assertEquals(400, TrDspProcessor.pitchShift(audio, 1, -12f).size)

        val reversed = TrDspProcessor.reverseAudio(audio, 1)
        assertEquals(audio.last(), reversed.first())

        val kit = KitData(machine = MachineType.TR_8S, name = "SWAP TEST")
        kit.slots[0].audio = audio.clone()
        kit.slots[0].name = "ORIG BD"
        kit.slots[1].audio = null
        kit.slots[1].name = "ROM SD"
        kit.swapPads(0, 1)
        assertFalse(kit.slots[0].isUserSample)
        assertTrue(kit.slots[1].isUserSample)
        kit.copyPad(1, 2)
        assertTrue(kit.slots[2].isUserSample)

        val baos = java.io.ByteArrayOutputStream()
        FormatT8kT6k.exportSdCardZip(kit, baos, includeWavs = true)
        val zis = java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(baos.toByteArray()))
        val entries = mutableListOf<String>()
        var e = zis.nextEntry
        while (e != null) {
            entries.add(e.name)
            e = zis.nextEntry
        }
        assertTrue(entries.any { it.contains("ROLAND/TR-8S/KIT/SWAP_TEST.t8k") })
        assertTrue(entries.any { it.contains("ROLAND/TR-8S/KIT/SWAP_TEST.txt") })
        assertTrue(entries.any { it.contains("ROLAND/TR-8S/SAMPLE/") })
    }

    @Test
    fun testDefaultKitTemplatesAndTr6sRoundTrip() {
        assertEquals(FormatT8kT6k.KIT_CHUNK_SIZE, FormatT8kT6k.TR8S_DEFAULT_KIT_BODY.size)
        assertEquals(FormatT8kT6k.KIT_CHUNK_SIZE, FormatT8kT6k.TR6S_DEFAULT_KIT_BODY.size)

        val kit6 = KitData(machine = MachineType.TR_6S, name = "TR6S ACID")
        assertEquals(6, kit6.padCount)
        val kick = ShortArray(1200) { (it * 15).toShort() }
        kit6.slots[0].audio = kick
        kit6.slots[0].name = "ACID BD"
        kit6.slots[0].sampleRate = 44100
        kit6.slots[0].channels = 1
        kit6.slots[0].category = 1
        kit6.slots[0].color = 2

        val bytes = FormatT8kT6k.serializeKit(kit6)
        val reloaded = FormatT8kT6k.readKitBytes(bytes, pathHint = "TR6S_ACID.t6k")
        assertEquals(MachineType.TR_6S, reloaded.machine)
        assertEquals(6, reloaded.padCount)
        assertEquals("TR6S ACID", reloaded.name)
        assertEquals(1, reloaded.userSampleCount)
        assertArrayEquals(kick, reloaded.slots[0].audio)

        // Ensure short abbreviations don't hijack compound words like techno_kick / punch_kick
        assertEquals("Kick", TrSampleClassifier.classifyFileName("techno_kick_01").first)
        assertEquals("Kick", TrSampleClassifier.classifyFileName("punch_kick_909").first)
        assertEquals("Kick", TrSampleClassifier.classifyFileName("shatta_kick").first)

        // Ensure swapPads preserves category & color
        kit6.swapPads(0, 1)
        assertEquals(1, kit6.slots[1].category)
        assertEquals(2, kit6.slots[1].color)
    }

    @Test
    fun testCorruptKitRejectedCleanly() {
        val kit = KitData(machine = MachineType.TR_8S, name = "CRC TEST")
        kit.slots[0].audio = ShortArray(400) { (it * 7).toShort() }
        val valid = FormatT8kT6k.serializeKit(kit)

        // Corrupt a byte inside the KIT payload to trigger CRC-32 mismatch
        val badCrc = valid.clone()
        badCrc[FormatT8kT6k.HEADER_SIZE + 8] = (badCrc[FormatT8kT6k.HEADER_SIZE + 8].toInt() xor 0xFF).toByte()
        try {
            FormatT8kT6k.readKitBytes(badCrc)
            fail("Expected IllegalArgumentException on CRC mismatch")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // Corrupt the SMPL header chunk length to 0 (< 2 * sCh) with recomputed header CRC
        val smplIdx = (0 until valid.size - 16).first { i ->
            valid[i] == 'S'.code.toByte() &&
                valid[i + 1] == 'M'.code.toByte() &&
                valid[i + 2] == 'P'.code.toByte() &&
                valid[i + 3] == 'L'.code.toByte()
        }
        val tinySmpl = valid.copyOf(smplIdx + 16)
        val bb = ByteBuffer.wrap(tinySmpl).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(smplIdx + 4, 0) // smplSize = 0
        bb.putInt(smplIdx + 8, FormatT8kT6k.calculateCrc32(ByteArray(0)).toInt())
        bb.putInt(smplIdx + 12, FormatT8kT6k.calculateCrc32(tinySmpl, smplIdx, 12).toInt())
        try {
            FormatT8kT6k.readKitBytes(tinySmpl)
            fail("Expected IllegalArgumentException on tiny SMPL chunk")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun testWavParserZeroByteChunk24BitAndFloat32WithNaN() {
        // 1) 24-bit mono PCM preceded by a 0-byte JUNK chunk
        val frames24 = 4
        val dataBytes24 = frames24 * 3
        val wav24 = ByteBuffer.allocate(12 + 8 + 24 + 8 + dataBytes24).order(ByteOrder.LITTLE_ENDIAN)
        wav24.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav24.putInt(wav24.capacity() - 8)
        wav24.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav24.put("JUNK".toByteArray(Charsets.US_ASCII))
        wav24.putInt(0) // 0-byte chunk must not stall parser
        wav24.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav24.putInt(16)
        wav24.putShort(1) // PCM
        wav24.putShort(1) // mono
        wav24.putInt(44100)
        wav24.putInt(44100 * 3)
        wav24.putShort(3)
        wav24.putShort(24)
        wav24.put("data".toByteArray(Charsets.US_ASCII))
        wav24.putInt(dataBytes24)
        // Write +0.5 full-scale in 24-bit signed little-endian: 0x400000 -> bytes 0x00, 0x00, 0x40
        repeat(frames24) {
            wav24.put(0x00)
            wav24.put(0x00)
            wav24.put(0x40)
        }
        val parsed24 = TrDspProcessor.parseWavInfo(wav24.array())
        assertNotNull(parsed24)
        assertEquals(44100, parsed24!!.sampleRate)
        assertEquals(1, parsed24.channels)
        assertEquals(frames24, parsed24.audio.size)
        assertEquals(16384, parsed24.audio[0].toInt())

        // 2) 32-bit IEEE float with NaN and out-of-range sample
        val floatSamples = floatArrayOf(0.5f, -1.5f, Float.NaN, 1.5f)
        val dataBytesF32 = floatSamples.size * 4
        val wavF32 = ByteBuffer.allocate(44 + dataBytesF32).order(ByteOrder.LITTLE_ENDIAN)
        wavF32.put("RIFF".toByteArray(Charsets.US_ASCII))
        wavF32.putInt(36 + dataBytesF32)
        wavF32.put("WAVE".toByteArray(Charsets.US_ASCII))
        wavF32.put("fmt ".toByteArray(Charsets.US_ASCII))
        wavF32.putInt(16)
        wavF32.putShort(3) // IEEE float
        wavF32.putShort(1)
        wavF32.putInt(48000)
        wavF32.putInt(48000 * 4)
        wavF32.putShort(4)
        wavF32.putShort(32)
        wavF32.put("data".toByteArray(Charsets.US_ASCII))
        wavF32.putInt(dataBytesF32)
        for (f in floatSamples) wavF32.putFloat(f)
        val parsedF32 = TrDspProcessor.parseWavInfo(wavF32.array())
        assertNotNull(parsedF32)
        assertEquals(48000, parsedF32!!.sampleRate)
        assertEquals(0, parsedF32.audio[2].toInt()) // NaN sanitized to 0
        assertEquals(-32767, parsedF32.audio[1].toInt())
        assertEquals(32767, parsedF32.audio[3].toInt())
    }

    @Test
    fun testBuildKitBodyExistingBodyUpdatesExtAndStereoFlags() {
        val kit = KitData(machine = MachineType.TR_8S, name = "BODY PATCH")
        kit.slots[0].audio = ShortArray(400) { 1000.toShort() }
        kit.slots[0].channels = 1
        // First serialize & reload so kit.kitBody is populated (hasExistingBody == true)
        val reloaded = FormatT8kT6k.readKitBytes(FormatT8kT6k.serializeKit(kit))
        assertNotNull(reloaded.kitBody)

        // Mutate: clear pad 0 back to ROM, assign stereo user sample to pad 1
        reloaded.slots[0].audio = null
        reloaded.slots[1].audio = ShortArray(800) { 1500.toShort() }
        reloaded.slots[1].channels = 2

        val toneIds = List(11) { idx ->
            if (idx == 1) KitData.USER_TONE_BASE else (KitData.DEFAULT_ROM_TONE_IDS[KitData.TR8S_PADS[idx]] ?: 27)
        }
        val body = FormatT8kT6k.buildKitBody(reloaded, toneIds)
        // Pad 1 (new user sample) must have EXT_PAD_OFFSET byte set to 0x0C
        assertEquals(0x0C.toByte(), body[FormatT8kT6k.EXT_PAD_OFFSET + 1 * FormatT8kT6k.EXT_PAD_STRIDE])
        // Pad 0 (reverted to ROM) must match default template EXT_PAD_OFFSET
        assertEquals(
            FormatT8kT6k.TR8S_DEFAULT_KIT_BODY[FormatT8kT6k.EXT_PAD_OFFSET],
            body[FormatT8kT6k.EXT_PAD_OFFSET]
        )
        // Stereo flags on TR-8S must be applied when pad 1 is stereo (applyTr8sStereoFlags)
        assertEquals(2.toByte(), body[68])
        assertEquals(150.toByte(), body[69])
        assertEquals(5.toByte(), body[285])
    }

    @Test
    fun testHardwareLimitsAndRolandMidiHelpers() {
        // 0-sample kit rejected
        val emptyKit = KitData(machine = MachineType.TR_6S, name = "EMPTY")
        try {
            FormatT8kT6k.serializeKit(emptyKit)
            fail("Expected IllegalArgumentException for 0-sample kit")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // >4 MB single sample rejected
        val oversizedSample = ShortArray((KitData.MAX_SAMPLE_BYTES / 2) + 16)
        try {
            FormatT8kT6k.encodeSampleRecord("TOO_BIG", oversizedSample, 1, 44100, 0)
            fail("Expected IllegalArgumentException for >4MB sample")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // >12 MB total kit rejected (4 pads x 3.5 MB = 14 MB)
        val hugeKit = KitData(machine = MachineType.TR_8S, name = "HUGE")
        val chunk3_5Mb = ShortArray((3_500_000) / 2)
        for (i in 0..3) {
            hugeKit.slots[i].audio = chunk3_5Mb
            hugeKit.slots[i].channels = 1
            hugeKit.slots[i].sampleRate = 44100
        }
        try {
            FormatT8kT6k.serializeKit(hugeKit)
            fail("Expected IllegalArgumentException for >12MB kit")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // Roland checksum, enc7/dec7, addrOffset
        val payload = byteArrayOf(0x50, 0x00, 0x00, 0x00, 0x10)
        val cs = RolandUsbMidi.rolandChecksum(payload)
        assertEquals(0, (payload.sumOf { it.toInt() and 0xFF } + (cs.toInt() and 0x7F)) % 128)
        val encoded = RolandUsbMidi.enc7(0x12345, 4)
        assertEquals(0x12345, RolandUsbMidi.dec7(encoded))
        val stepped = RolandUsbMidi.addrOffset(intArrayOf(0x00, 0x00, 0x00, 0x00), intArrayOf(0x00, 0x01, 0x00), 3)
        assertEquals(3 * (1 shl 7), RolandUsbMidi.dec7(stepped))
        assertEquals(0x10.toByte(), RolandUsbMidi.deviceIdToByte(17))
        assertEquals(0x11.toByte(), RolandUsbMidi.deviceIdToByte(18))
        assertEquals(0x1F.toByte(), RolandUsbMidi.deviceIdToByte(32))
        assertEquals(0x10.toByte(), RolandUsbMidi.deviceIdToByte(0))
        assertEquals(0x1F.toByte(), RolandUsbMidi.deviceIdToByte(99))
    }

    private fun buildTestKitFile(
        kitBody: ByteArray,
        toneBody: ByteArray,
        pcmtBody: ByteArray,
        waveBody: ByteArray,
        sampleCount: Int
    ): ByteArray {
        val nameBody = FormatT8kT6k.formatAsciiName("AGGREGATE TEST", 16)
        val chunks = listOf(
            buildTestChunk("NAME", 1, 16, nameBody),
            buildTestChunk("KIT ", 1, kitBody.size, kitBody),
            buildTestChunk("TONE", sampleCount, 36, toneBody),
            buildTestChunk("PCMT", sampleCount, 64, pcmtBody),
            buildTestChunk("WAVE", sampleCount, 0, waveBody, computeBodyCrc = false)
        )
        val chunkHeaders = ByteArray(chunks.size * FormatT8kT6k.CHUNK_HEADER_SIZE)
        chunks.forEachIndexed { index, (header, _) ->
            System.arraycopy(header, 0, chunkHeaders, index * FormatT8kT6k.CHUNK_HEADER_SIZE, header.size)
        }

        val fileHeader = ByteArray(FormatT8kT6k.HEADER_SIZE)
        System.arraycopy("T8K ".toByteArray(Charsets.US_ASCII), 0, fileHeader, 0, 4)
        val header = ByteBuffer.wrap(fileHeader).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x08, chunks.size)
        for (index in 0x10 until 0x20) fileHeader[index] = 0x20
        System.arraycopy(KitData.DEFAULT_DEVID, 0, fileHeader, 0x20, KitData.DEFAULT_DEVID.size)
        header.putInt(0x38, FormatT8kT6k.calculateCrc32(chunkHeaders).toInt())
        header.putInt(0x3C, FormatT8kT6k.calculateCrc32(fileHeader, 0, 0x3C).toInt())

        return ByteArrayOutputStream().use { output ->
            output.write(fileHeader)
            chunks.forEach { (chunkHeader, body) ->
                output.write(chunkHeader)
                output.write(body)
            }
            output.toByteArray()
        }
    }

    private fun buildTestChunk(
        tag: String,
        count: Int,
        itemSize: Int,
        body: ByteArray,
        computeBodyCrc: Boolean = true
    ): Pair<ByteArray, ByteArray> {
        val chunkHeader = ByteArray(FormatT8kT6k.CHUNK_HEADER_SIZE)
        System.arraycopy(tag.toByteArray(Charsets.US_ASCII), 0, chunkHeader, 0, 4)
        val header = ByteBuffer.wrap(chunkHeader).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x08, body.size)
        header.putInt(0x10, count)
        header.putInt(0x14, itemSize)
        header.putInt(0x18, if (computeBodyCrc) FormatT8kT6k.calculateCrc32(body).toInt() else 0)
        header.putInt(0x1C, FormatT8kT6k.calculateCrc32(chunkHeader, 0, 28).toInt())
        return chunkHeader to body
    }
}
