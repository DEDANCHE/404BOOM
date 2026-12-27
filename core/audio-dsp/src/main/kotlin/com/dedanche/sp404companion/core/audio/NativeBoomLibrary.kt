package com.dedanche.sp404companion.core.audio

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Shared loader for the native `boom_audio` library on Android and Desktop JVM.
 * Uses `System.loadLibrary("boom_audio")` first (Android APK / system paths), then
 * extracts the bundled desktop binary from JAR resources (`/native/<os>-<arch>/...`).
 */
object NativeBoomLibrary {
    val isAvailable: Boolean by lazy { loadNativeLibrary() }

    private fun loadNativeLibrary(): Boolean {
        return try {
            System.loadLibrary("boom_audio")
            true
        } catch (_: UnsatisfiedLinkError) {
            loadBundledDesktopLibrary()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun loadBundledDesktopLibrary(): Boolean {
        val osName = System.getProperty("os.name").orEmpty().lowercase(java.util.Locale.ROOT)
        val osArch = System.getProperty("os.arch").orEmpty().lowercase(java.util.Locale.ROOT)
        val archTag = when {
            osArch.contains("aarch64") || osArch.contains("arm64") -> "arm64"
            else -> "x64"
        }
        val (osTag, libFileName) = when {
            osName.contains("win") -> "windows" to "boom_audio.dll"
            osName.contains("mac") || osName.contains("darwin") -> "macos" to "libboom_audio.dylib"
            else -> "linux" to "libboom_audio.so"
        }
        val resourcePath = "/native/$osTag-$archTag/$libFileName"
        val stream = NativeBoomLibrary::class.java.getResourceAsStream(resourcePath) ?: return false
        return runCatching {
            val bytes = stream.use { it.readBytes() }
            val expectedSha = sha256Hex(bytes)
            val hash = expectedSha.take(16)
            val userHome = System.getProperty("user.home")?.let(::File)?.takeIf { it.isDirectory }
            val baseDir = userHome?.let { File(it, ".404boom/native") }
                ?: File(System.getProperty("java.io.tmpdir"), "404boom-native")
            val cacheDir = File(baseDir, hash)
            cacheDir.mkdirs()
            val outFile = File(cacheDir, libFileName)
            val matches = outFile.isFile &&
                outFile.length() == bytes.size.toLong() &&
                runCatching { sha256Hex(outFile.readBytes()) == expectedSha }.getOrDefault(false)
            if (!matches) {
                val tmp = Files.createTempFile(cacheDir.toPath(), "boom_", ".tmp").toFile()
                try {
                    tmp.writeBytes(bytes)
                    try {
                        Files.move(tmp.toPath(), outFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(tmp.toPath(), outFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
            }
            System.load(outFile.absolutePath)
            true
        }.getOrDefault(false)
    }
}
