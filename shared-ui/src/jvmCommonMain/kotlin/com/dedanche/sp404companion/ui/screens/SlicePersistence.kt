package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.*
import com.dedanche.sp404companion.core.audio.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.zip.CRC32

private fun File.readGrid(): String? {
    if (!exists()) return null
    require(length() in 1L..8192L)
    return readText()
}

private class GridConflict : Exception()
private val gridIo = Mutex()

// Serialize compare-and-replace across windows and processes. Never overwrite a newer grid.
private fun File.installGrid(temp: File, previous: String?) {
    val directory = requireNotNull(parentFile)
    java.io.RandomAccessFile(File(directory, ".cuts.lock"), "rw").use { guard ->
        guard.channel.lock().use {
            if (readGrid() != previous) throw GridConflict()
            try {
                java.nio.file.Files.move(temp.toPath(), toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                val backup = File(directory, "$name.bak")
                if (exists()) java.nio.file.Files.copy(toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                java.nio.file.Files.move(temp.toPath(), toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                backup.delete()
            }
        }
    }
}

// Store edit decisions only. Reopening the same decoded PCM restores the arrangement.
@Composable
internal fun RememberSliceEdits(s: SlicerSession, audio: DecodedAudio?) {
    if (audio == null || s.frames < 64) return
    val root = sliceStorageDirectory()
    LaunchedEffect(s, root, audio) {
        val initial = s.snapshot()
        val file = withContext(Dispatchers.Default) {
            val checksum = CRC32()
            // Feed little-endian PCM in blocks, preserving existing session keys.
            val bytes = ByteArray(16384)
            for (start in audio.pcmData.indices step (bytes.size / 2)) {
                ensureActive()
                val count = minOf(bytes.size / 2, audio.pcmData.size - start)
                for (i in 0 until count) {
                    val value = audio.pcmData[start + i].toInt()
                    bytes[2 * i] = value.toByte()
                    bytes[2 * i + 1] = (value ushr 8).toByte()
                }
                checksum.update(bytes, 0, count * 2)
            }
            File(File(root, "slicer"), "${audio.sampleRate}-${audio.channels}-${audio.totalFrames}-${checksum.value}.csv")
        }
        val csv = withContext(Dispatchers.IO) {
            runCatching {
                gridIo.withLock {
                    val backup = File(file.parentFile, "${file.name}.bak")
                    if (!file.exists() && backup.isFile) {
                        java.nio.file.Files.move(backup.toPath(), file.toPath())
                    }
                    val legacy = File(file.parentFile, file.name.substringAfter('-'))
                    if (!file.exists() && legacy.isFile) {
                        val old = legacy.readGrid()
                        val rate = old?.lineSequence()?.firstOrNull { it.firstOrNull()?.isDigit() == true }
                            ?.split(',')?.getOrNull(4)?.toIntOrNull()
                        if (rate == audio.sampleRate) {
                            val temp = File.createTempFile("legacy", ".tmp", requireNotNull(file.parentFile))
                            try {
                                temp.writeText(requireNotNull(old))
                                ensureActive()
                                try {
                                    file.installGrid(temp, null)
                                } catch (_: GridConflict) {
                                    // Another window already created the migrated file.
                                }
                            } finally {
                                temp.delete()
                            }
                        }
                    }
                    file.readGrid()
                }
            }
        }.getOrElse {
            if (it is CancellationException) throw it
            s.saveFailed = true
            return@LaunchedEffect
        }
        if (csv != null) {
            snapshotFlow { !s.draggingMarker && !s.analysing }.first { it }
            val unchanged = s.snapshot() == initial.copy(selected = s.selected)
            runCatching {
                if (csv.startsWith("#grid,")) {
                    val fields = csv.substringBefore('\n').trimEnd('\r').split(',')
                    require(fields.size == 4)
                    val swing = fields[1].toInt().also { require(it in 50..75) }
                    val snap = fields[2].toInt().also { require(it in listOf(-1, 0, 8, 16, 32)) }
                    val triplet = fields[3].toBooleanStrict()
                    s.importCuts(csv.substringAfter('\n'), audio.sampleRate, applyCuts = unchanged)
                    if (unchanged) {
                        s.swing = swing
                        s.snapUnit = snap
                        s.triplet = triplet
                    }
                } else s.importCuts(csv, audio.sampleRate, applyCuts = unchanged)
            }.onFailure {
                // Never replace an unreadable session with the default grid.
                s.saveFailed = true
                return@LaunchedEffect
            }
        }
        var lastSaved = csv
        snapshotFlow {
            if (s.draggingMarker || s.count == 0 || s.marks.zipWithNext().any { (a,b) -> b-a < 64 } ||
                s.assigned.distinct().sorted() != (0 until s.count).toList()) null else
                s.retryWrite to ("#grid,${s.swing},${s.snapUnit},${s.triplet}\n" +
                SampleSlicer.Plan(audio, "EDIT", s.marks, s.reversedPads, s.assigned,
                    MasterColorMode.CLEAN, 1, 0f, s.normalizeSlices).markersCsv(s.bpm))
        }.filterNotNull().conflate().collect { (_, value) ->
            if (value == lastSaved) {
                s.writeFailed = false
                return@collect
            }
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = requireNotNull(file.parentFile)
                    check(dir.isDirectory || dir.mkdirs())
                    val temp = File.createTempFile("cuts", ".tmp", dir)
                    try {
                        temp.outputStream().use { out ->
                            out.write(value.toByteArray(Charsets.UTF_8))
                            out.fd.sync()
                        }
                        gridIo.withLock {
                            ensureActive()
                            file.installGrid(temp, lastSaved)
                        }
                    } finally {
                        temp.delete()
                    }
                }.exceptionOrNull()
            }
            if (failure is CancellationException) throw failure
            if (failure == null) lastSaved = value
            s.saveConflict = failure is GridConflict
            s.writeFailed = failure != null && !s.saveConflict
        }
    }
}
