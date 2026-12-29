package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.*
import com.dedanche.sp404companion.core.audio.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.zip.CRC32

// Store edit decisions only. Reopening the same decoded PCM restores the arrangement.
@Composable
internal fun RememberSliceEdits(s: SlicerSession, audio: DecodedAudio?) {
    if (audio == null || s.frames < 64) return
    val root = sliceStorageDirectory()
    LaunchedEffect(s, root, audio) {
        val initial = s.snapshot()
        val initialTempo = s.bpm
        val file = withContext(Dispatchers.Default) {
            val checksum = CRC32()
            for (i in audio.pcmData.indices) {
                if (i % 8192 == 0) ensureActive()
                val value = audio.pcmData[i].toInt()
                checksum.update(value)
                checksum.update(value ushr 8)
            }
            File(File(root, "slicer"), "${audio.channels}-${audio.totalFrames}-${checksum.value}.csv")
        }
        val csv = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) null else {
                    require(file.length() in 1L..8192L)
                    file.readText()
                }
            }
        }.getOrElse {
            s.saveFailed = true
            return@LaunchedEffect
        }
        if (csv != null && s.snapshot() == initial && s.bpm == initialTempo && !s.draggingMarker && !s.analysing) {
            runCatching { s.importCuts(csv, audio.sampleRate) }.onFailure {
                s.saveFailed = true
                return@LaunchedEffect
            }
        }
        snapshotFlow {
            if (s.draggingMarker || s.count == 0 || s.marks.zipWithNext().any { (a,b) -> b-a < 64 } ||
                s.order.take(s.count).sorted() != (0 until s.count).toList()) null else
                SampleSlicer.Plan(audio, "EDIT", s.marks, s.reversedPads, s.order.take(s.count),
                    MasterColorMode.CLEAN, 1, 0f, s.normalizeSlices).markersCsv(s.bpm)
        }.filterNotNull().conflate().collect { value ->
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = requireNotNull(file.parentFile)
                    check(dir.isDirectory || dir.mkdirs())
                    val temp = File.createTempFile("cuts", ".tmp", dir)
                    try {
                        temp.writeText(value)
                        java.nio.file.Files.move(temp.toPath(), file.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    } finally {
                        temp.delete()
                    }
                }.isSuccess
            }
            s.saveFailed = !saved
        }
    }
}
