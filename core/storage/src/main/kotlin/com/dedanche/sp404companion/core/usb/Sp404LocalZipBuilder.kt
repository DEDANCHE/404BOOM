package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.PadWavNames
import com.dedanche.sp404companion.core.audio.RenderCancellation
import com.dedanche.sp404companion.core.audio.SynthesisRenderProfile
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-JVM SP-404MKII WAV/ZIP kit packer and manifest builder shared between Android and Desktop.
 */
object Sp404LocalZipBuilder {
    private fun ZipOutputStream.writeAudio(bytes: ByteArray, check: () -> Unit = {}) {
        var offset = 0
        while (offset < bytes.size) {
            RenderCancellation.checkpoint(0)
            check()
            val length = minOf(65536, bytes.size - offset)
            write(bytes, offset, length)
            offset += length
        }
        RenderCancellation.checkpoint(0)
        check()
    }

    private fun validateSequence(start: Long, count: Int): Long {
        require(count > 0 && start > 0L && start <= Long.MAX_VALUE - (count - 1L)) {
            "Invalid WAV sequence range"
        }
        return start
    }

    private fun validateWav(bytes: ByteArray, rate: Int, bits: Int) {
        // Canonical PCM and IEEE float produced by Sp404UsbProtocol, before ZIP publication.
        val header = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val floating = bits == 32
        val start = if (floating) 58 else 44
        val fmtSize = if (floating) 18 else 16
        val code = if (floating) 3 else 1
        check(bytes.size >= start && header.getInt(0) == 0x46464952 && // RIFF
            header.getInt(8) == 0x45564157 && header.getInt(12) == 0x20746D66 && // WAVE, fmt
            header.getInt(16) == fmtSize && header.getInt(start - 8) == 0x61746164 && // data
            header.getInt(4) == bytes.size - 8 &&
            header.getShort(20).toInt() == code && header.getInt(24) == rate &&
            header.getShort(34).toInt() == bits) { "Invalid export WAV header" }
        val channels = header.getShort(22).toInt()
        val data = header.getInt(start - 4)
        val stride = channels * (bits / 8)
        check(channels in 1..2 && stride > 0 && header.getInt(28).toLong() == rate.toLong() * stride &&
            header.getShort(32).toInt() == stride &&
            data > 0 && data % stride == 0 && data.toLong() + start + (data and 1) == bytes.size.toLong()) {
            "Incomplete export WAV frames"
        }
        if (floating) check(header.getShort(36).toInt() == 0 && header.getInt(38) == 0x74636166 &&
            header.getInt(42) == 4 && header.getInt(46) == data / stride) { "Invalid WAV fact chunk" }
    }

    fun validateBank(bank: Char, pads: List<KitPad>) {
        require(bank in 'A'..'J' && pads.size in 1..16) { "Invalid SP-404 bank or pad count" }
        require(pads.any { it.pcm.isNotEmpty() }) { "No audio to export" }
        pads.forEachIndexed { index, pad ->
            val stereo = pad.stereoPcm
            require(stereo == null || stereo.size.toLong() == 2L * pad.pcm.size) {
                "Invalid stereo frames on pad ${index + 1}"
            }
        }
    }
    private val SAFE_GENRE_REGEX = Regex("[^A-Za-z0-9_-]")

    fun formatExportWavName(
        engineTag: String,
        pad: KitPad,
        padIndex: Int,
        sequenceNumber: Long
    ): String {
        require(padIndex in 0..15)
        val padTag = PadWavNames.padNumber(padIndex)
        val seqTag = "%08d".format(Locale.ROOT, sequenceNumber.coerceAtLeast(1L))
        return PadWavNames.fileName(pad, engineTag, "${padTag}_${seqTag}")
    }

    fun padDitherSeed(
        name: String,
        padIndex: Int,
        format: WavBitFormat,
        bankKey: String,
        kitSeed: Int?
    ): Int {
        val bankBytes = bankKey.toByteArray(Charsets.UTF_8)
        val fields = ByteBuffer.allocate(16)
            .putInt(padIndex).putInt(format.bitsPerSample).putInt(kitSeed ?: 0).putInt(bankBytes.size)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(fields.array())
        digest.update(bankBytes)
        return ByteBuffer.wrap(digest.digest(name.toByteArray(Charsets.UTF_8))).int
    }

    /** A procedural pad shares one 96 kHz float render across the PCM formats. */
    fun encodePadWavs(
        pad: KitPad,
        padsInKit: List<KitPad>,
        activeFormats: List<WavBitFormat>,
        exportStereo: Boolean,
        shapingConfig: KitShapingConfig?,
        bankKey: String = "",
        padIndex: Int = pad.padIndex
    ): Map<WavBitFormat, ByteArray> = OfflineFloatAdmission.run {
        for (fmt in activeFormats) require(fmt in WavBitFormat.exportFormats) { "Unsupported export format" }
        if (activeFormats.isEmpty()) return@run emptyMap()
        val stored = KitShaper.usesStoredAudio(pad)
        val storedFloat = if (stored) {
            KitShaper.resolveStoredPadFloat(pad, exportStereo, allowPcmFallback = false)
        } else null
        val rendered96 = if (!stored) {
            KitShaper.resolvePadFloatForExport(pad, padsInKit, shapingConfig, exportStereo)
        } else if (WavBitFormat.PCM_24BIT in activeFormats) {
            if (storedFloat == null) {
                KitShaper.resolvePadFloatForExport(pad, padsInKit, shapingConfig, exportStereo)
            } else {
                val (pcm, channels) = storedFloat
                ExportRateConverter.doubleRate(pcm, channels) to channels
            }
        } else null
        buildMap(activeFormats.size) {
            for (fmt in activeFormats) {
                fun encodeFloat(frames: FloatArray, channels: Int): ByteArray =
                    Sp404UsbProtocol.floatPcmToWav(
                        frames, fmt, fmt.exportSampleRate, channels,
                        ditherSeed = padDitherSeed(pad.name, padIndex, fmt, bankKey, shapingConfig?.seed)
                    )

                val wav = when {
                    fmt == WavBitFormat.PCM_24BIT -> {
                        val (frames, channels) = checkNotNull(rendered96)
                        encodeFloat(frames, channels)
                    }
                    !stored -> {
                        val (frames, channels) = checkNotNull(rendered96)
                        val reduced = SynthesisRenderProfile.at(pad.renderRecipe?.profile ?: SynthesisRenderProfile.default) {
                            ExportRateConverter.halfRate(frames, channels)
                        }
                        encodeFloat(reduced, channels)
                    }
                    storedFloat != null -> {
                        val (frames, channels) = storedFloat
                        encodeFloat(frames, channels)
                    }
                    else -> {
                        val (frames, channels) = pad.resolvedPcm(exportStereo)
                        Sp404UsbProtocol.pcmToWav(frames, fmt, fmt.exportSampleRate, channels)
                    }
                }
                validateWav(wav, fmt.exportSampleRate, fmt.bitsPerSample)
                put(fmt, wav)
            }
        }
    }

    fun buildKitReadme(
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        activeFormats: List<WavBitFormat>,
        exportStereo: Boolean
    ): String = kitReadme(bankChar, genreTag, suggestedBpm, pads.map(::describePad), activeFormats, exportStereo)

    private fun describePad(pad: KitPad): String {
        if (pad.pcm.isEmpty()) return "[EMPTY]"
        return pad.name + if (pad.muteGroup > 0) " [MUTE GRP ${pad.muteGroup}]" else ""
    }

    private fun kitReadme(
        bankChar: Char, genreTag: String, suggestedBpm: Int, labels: List<String>,
        activeFormats: List<WavBitFormat>, exportStereo: Boolean
    ): String = buildString {
        appendLine("SP-404MKII COMPANION 16-PAD KIT [BANK $bankChar | $genreTag | $suggestedBpm BPM]")
        appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
        appendLine("=================================================================")
        labels.forEachIndexed { idx, label ->
            appendLine("PAD %02d : %s".format(Locale.ROOT, idx + 1, label))
        }
        appendLine()
        if (WavBitFormat.PCM_16BIT in activeFormats) {
            appendLine("Copy the 16-bit 48 kHz WAVs to SD card /IMPORT/.")
        } else {
            appendLine("For 16-bit 48 kHz WAVs, export the kit again with that format selected.")
        }
        appendLine("For Bank $bankChar, match the P01–P16 field in each filename to its pad.")
        appendLine("Multi-sampler presets included: .xpm (Akai MPC Drum Program), .sfz (Koala / SFZ), .adg (Ableton Live Drum Rack), and .RTrackTemplate (REAPER) with pad names and choke groups mapped.")
    }

    fun sha256Stream(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) {
                val byte = input.read()
                if (byte < 0) break
                digest.update(byte.toByte())
            } else {
                digest.update(buffer, 0, count)
            }
        }
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    fun exportBatchLocalZip(
        outputStream: OutputStream,
        projectNum1Based: Int,
        entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        exportStereo: Boolean = false,
        reserveExportSequenceStart: (Int) -> Long
    ) {
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        require(entries.isNotEmpty()) { "Empty batch" }
        entries.forEach { validateBank(it.bankChar, it.pads) }
        val totalFiles = entries.sumOf { entry -> entry.pads.count { it.pcm.isNotEmpty() } } * activeFormats.size
        var seq = validateSequence(reserveExportSequenceStart(totalFiles), totalFiles)
        ZipOutputStream(outputStream).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            val masterManifest = StringBuilder()
            masterManifest.appendLine("SP-404MKII COMPANION — MULTI-BANK BATCH SESSION (PROJECT %02d)".format(Locale.ROOT, projectNum1Based))
            masterManifest.appendLine("FORMATS: ${activeFormats.joinToString(", ") { it.label }} | CHANNELS: ${if (exportStereo) "STEREO (2CH)" else "MONO (1CH)"}")
            masterManifest.appendLine("========================================================================")

            val folders = mutableSetOf<String>()
            entries.forEach { entry ->
                val cleanGenre = PresetVaultFilter.stripDiacritics(entry.genreLabel)
                    .replace(SAFE_GENRE_REGEX, "").take(12).ifEmpty { "KIT" }
                val cleanEngine = PresetVaultFilter.stripDiacritics(entry.engineTag)
                    .replace(SAFE_GENRE_REGEX, "").take(8).ifEmpty { "KIT" }
                val cleanSeed = entry.seedHex.replace(SAFE_GENRE_REGEX, "").take(12).ifEmpty { "0000" }
                val base = "BANK_${entry.bankChar}_${cleanEngine}_${cleanGenre}_${cleanSeed}"
                var baseFolder = base
                var suffix = 2
                while (!folders.add(baseFolder.uppercase(Locale.ROOT))) baseFolder = "${base}_${suffix++}"
                val bankKey = "${entry.bankChar}/${entry.engineTag}_${entry.genreLabel}"
                masterManifest.appendLine("BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel} | #${entry.seedHex} | ${entry.suggestedBpm} BPM -> /$baseFolder/")

                val primaryFormat = if (WavBitFormat.PCM_16BIT in activeFormats) WavBitFormat.PCM_16BIT else activeFormats.first()
                val mappedPads = mutableListOf<MultiSamplerPresetBuilder.MappedPadWav>()
                entry.pads.forEachIndexed { idx, pad ->
                    RenderCancellation.checkpoint(0)
                    if (pad.pcm.isEmpty()) return@forEachIndexed
                    val wavsByFmt = encodePadWavs(pad, entry.pads, activeFormats, exportStereo, entry.shapingConfig, bankKey, idx)
                    for (fmt in activeFormats) {
                        val folder = if (multiFmt) "$baseFolder/${fmt.folderName}" else baseFolder
                        val fileName = formatExportWavName(entry.engineTag, pad, idx, seq++)
                        zip.putNextEntry(ZipEntry("$folder/$fileName"))
                        zip.writeAudio(checkNotNull(wavsByFmt[fmt]))
                        zip.closeEntry()
                        if (fmt == primaryFormat) {
                            mappedPads += MultiSamplerPresetBuilder.MappedPadWav(idx, pad.name, fileName, pad.muteGroup)
                        }
                    }
                }
                if (mappedPads.isNotEmpty()) {
                    val presetDir = if (multiFmt) "$baseFolder/${primaryFormat.folderName}/" else "$baseFolder/"
                    val presetBase = MultiSamplerPresetBuilder.safePresetBaseName(entry.bankChar, entry.genreLabel)
                    val kitTitle = "Bank ${entry.bankChar} [${entry.engineTag}] ${entry.genreLabel}"
                    zip.putNextEntry(ZipEntry("$presetDir$presetBase.sfz"))
                    zip.write(MultiSamplerPresetBuilder.buildSfz(kitTitle, entry.suggestedBpm, mappedPads).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("$presetDir$presetBase.xpm"))
                    zip.write(MultiSamplerPresetBuilder.buildMpcXpm(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("$presetDir$presetBase.adg"))
                    zip.write(MultiSamplerPresetBuilder.buildAbletonDrumRackAdg(kitTitle, mappedPads))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("$presetDir$presetBase.RTrackTemplate"))
                    zip.write(MultiSamplerPresetBuilder.buildReaperTrackTemplate(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }

            masterManifest.appendLine()
            masterManifest.appendLine("Copy 16-bit 48kHz BANK_X_* folders to SD card /IMPORT/ and batch-import per bank (SHIFT + PAD 14).")
            zip.putNextEntry(ZipEntry("BATCH_MANIFEST.txt"))
            zip.write(masterManifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    /** Render and release one slice at a time. Only labels survive until the manifest. */
    fun exportSlicerZip(
        output: OutputStream, bank: Char, bpm: Int, stereo: Boolean, firstSequence: Long,
        plan: com.dedanche.sp404companion.core.audio.SampleSlicer.Plan, checkCancelled: () -> Unit
    ) {
        require(bank in 'A'..'J' && firstSequence > 0 && firstSequence <= Long.MAX_VALUE - (plan.count - 1))
        val formats = listOf(WavBitFormat.PCM_16BIT)
        val labels = MutableList(16) { "[EMPTY]" }
        val mappedPads = mutableListOf<MultiSamplerPresetBuilder.MappedPadWav>()
        ZipOutputStream(output).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            repeat(plan.count) { i ->
                checkCancelled()
                val pad = plan.render(i, checkCancelled)
                labels[i] = describePad(pad)
                val wav = if (plan.zipRate == 48000) {
                    encodePadWavs(pad, listOf(pad), formats, stereo, null, "$bank/SLICER", i)
                        .getValue(WavBitFormat.PCM_16BIT)
                } else {
                    OfflineFloatAdmission.run {
                        val (pcm, channels) = requireNotNull(KitShaper.resolveStoredPadFloat(
                            pad, stereo, allowPcmFallback = true, checkCancelled = checkCancelled))
                        val converted = com.dedanche.sp404companion.core.audio.WavFileDecoder.resampleFloat(
                            pcm, channels, 48000, plan.zipRate, checkCancelled)
                        // Resampling can reintroduce a small discontinuity at a silent boundary.
                        if (converted.size >= channels * 2) {
                            for (c in 0 until channels) {
                                converted[c] = 0f
                                converted[converted.size - channels + c] = 0f
                            }
                        }
                        val format = WavBitFormat.PCM_16BIT
                        Sp404UsbProtocol.floatPcmToWav(converted, format, plan.zipRate, channels,
                            padDitherSeed(pad.name, i, format, "$bank/SLICER", null))
                    }
                }
                checkCancelled()
                if (plan.zipRate != 48000) validateWav(wav, plan.zipRate, 16)
                val fileName = formatExportWavName("SLICER", pad, i, firstSequence + i)
                zip.putNextEntry(ZipEntry(fileName))
                zip.writeAudio(wav, checkCancelled)
                zip.closeEntry()
                mappedPads += MultiSamplerPresetBuilder.MappedPadWav(i, pad.name, fileName, pad.muteGroup)
            }
            if (mappedPads.isNotEmpty()) {
                val presetBase = MultiSamplerPresetBuilder.safePresetBaseName(bank, "SLICER")
                val kitTitle = "Bank $bank SLICER"
                zip.putNextEntry(ZipEntry("$presetBase.sfz"))
                zip.write(MultiSamplerPresetBuilder.buildSfz(kitTitle, bpm, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$presetBase.xpm"))
                zip.write(MultiSamplerPresetBuilder.buildMpcXpm(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$presetBase.adg"))
                zip.write(MultiSamplerPresetBuilder.buildAbletonDrumRackAdg(kitTitle, mappedPads))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$presetBase.RTrackTemplate"))
                zip.write(MultiSamplerPresetBuilder.buildReaperTrackTemplate(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("README.txt"))
            checkCancelled()
            val notes = kitReadme(bank, "SLICER", bpm, labels, formats, stereo)
            val manifest = if (plan.zipRate == 48000) notes else notes
                .replace(WavBitFormat.PCM_16BIT.label, "16-BIT 44.1KHZ")
                .replace("Copy the 16-bit 48 kHz WAVs to SD card /IMPORT/.", "SLICES.csv uses original 48 kHz source frames.")
            zip.write(manifest.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("SLICES.csv"))
            zip.write(plan.markersCsv(bpm).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            checkCancelled()
        }
    }

    fun exportLocalZip(
        outputStream: OutputStream,
        bankChar: Char,
        genreTag: String,
        suggestedBpm: Int,
        pads: List<KitPad>,
        formats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
        engineTag: String = genreTag.substringBefore('_').ifBlank { "KIT" },
        exportStereo: Boolean = false,
        shapingConfig: KitShapingConfig? = null,
        reserveExportSequenceStart: (Int) -> Long
    ) {
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        validateBank(bankChar, pads)
        val totalFiles = pads.count { it.pcm.isNotEmpty() } * activeFormats.size
        val bankKey = "$bankChar/$genreTag"
        var seq = validateSequence(reserveExportSequenceStart(totalFiles), totalFiles)

        ZipOutputStream(outputStream).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            val primaryFormat = if (WavBitFormat.PCM_16BIT in activeFormats) WavBitFormat.PCM_16BIT else activeFormats.first()
            val mappedPads = mutableListOf<MultiSamplerPresetBuilder.MappedPadWav>()
            pads.forEachIndexed { idx, pad ->
                RenderCancellation.checkpoint(0)
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val wavsByFmt = encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, bankKey, idx)
                for (fmt in activeFormats) {
                    val prefixDir = if (multiFmt) "${fmt.folderName}/" else ""
                    val fileName = formatExportWavName(engineTag, pad, idx, seq++)
                    zip.putNextEntry(ZipEntry("$prefixDir$fileName"))
                    zip.writeAudio(checkNotNull(wavsByFmt[fmt]))
                    zip.closeEntry()
                    if (fmt == primaryFormat) {
                        mappedPads += MultiSamplerPresetBuilder.MappedPadWav(idx, pad.name, fileName, pad.muteGroup)
                    }
                }
            }
            if (mappedPads.isNotEmpty()) {
                val prefixDir = if (multiFmt) "${primaryFormat.folderName}/" else ""
                val presetBase = MultiSamplerPresetBuilder.safePresetBaseName(bankChar, genreTag)
                val kitTitle = "Bank $bankChar $genreTag"
                zip.putNextEntry(ZipEntry("$prefixDir$presetBase.sfz"))
                zip.write(MultiSamplerPresetBuilder.buildSfz(kitTitle, suggestedBpm, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$prefixDir$presetBase.xpm"))
                zip.write(MultiSamplerPresetBuilder.buildMpcXpm(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$prefixDir$presetBase.adg"))
                zip.write(MultiSamplerPresetBuilder.buildAbletonDrumRackAdg(kitTitle, mappedPads))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("$prefixDir$presetBase.RTrackTemplate"))
                zip.write(MultiSamplerPresetBuilder.buildReaperTrackTemplate(kitTitle, mappedPads).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val readme = buildKitReadme(
                bankChar = bankChar,
                genreTag = genreTag,
                suggestedBpm = suggestedBpm,
                pads = pads,
                activeFormats = activeFormats,
                exportStereo = exportStereo
            )
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
}
