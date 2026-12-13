package com.dedanche.sp404companion.core.storage

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class PlatformPaths(
    val filesDir: File,
    val cacheDir: File
)

interface KeyValueStore {
    val identityKey: Any get() = this
    fun all(): Map<String, Any?>
    fun commit(mutations: Map<String, Any?>): Boolean
}

interface PlatformDocumentSource {
    val displayName: String
    val sizeBytes: Long?
    fun openInputStream(): InputStream?
}

interface PlatformDocumentSink {
    fun openOutputStream(): OutputStream?
}

/**
 * Pure-JVM crash-safe atomic file writer/reader replacing `android.util.AtomicFile`.
 */
class JvmAtomicFile(val baseFile: File) {
    private val newFile = File("${baseFile.path}.new")
    private val legacyBackup = File("${baseFile.path}.bak")

    fun startWrite(): FileOutputStream {
        if (baseFile.exists() && !legacyBackup.exists()) {
            if (!baseFile.renameTo(legacyBackup)) {
                baseFile.copyTo(legacyBackup, overwrite = true)
            }
        }
        val parent = baseFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Couldn't create directory $parent")
        }
        if (newFile.exists()) {
            newFile.delete()
        }
        return FileOutputStream(newFile)
    }

    fun finishWrite(stream: FileOutputStream?) {
        if (stream == null) return
        try {
            stream.flush()
            runCatching { stream.fd.sync() }
            stream.close()
            if (legacyBackup.exists()) {
                legacyBackup.delete()
            }
            if (!newFile.renameTo(baseFile)) {
                try {
                    Files.move(newFile.toPath(), baseFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {
                    if (baseFile.exists()) baseFile.delete()
                    if (!newFile.renameTo(baseFile)) {
                        throw IOException("Couldn't rename $newFile to $baseFile")
                    }
                }
            }
            baseFile.parentFile?.let { PcmStorageIo.syncDirectory(it) }
        } catch (e: Exception) {
            runCatching { stream.close() }
            throw e
        }
    }

    fun failWrite(stream: FileOutputStream?) {
        if (stream != null) {
            runCatching { stream.close() }
        }
        if (newFile.exists()) {
            newFile.delete()
        }
        if (legacyBackup.exists() && !baseFile.exists()) {
            legacyBackup.renameTo(baseFile)
        }
    }

    fun openRead(): FileInputStream {
        if (legacyBackup.exists()) {
            if (baseFile.exists()) {
                legacyBackup.delete()
            } else {
                legacyBackup.renameTo(baseFile)
            }
        }
        return FileInputStream(baseFile)
    }

    fun delete() {
        baseFile.delete()
        newFile.delete()
        legacyBackup.delete()
    }

    fun exists(): Boolean = baseFile.exists() || legacyBackup.exists()
}
