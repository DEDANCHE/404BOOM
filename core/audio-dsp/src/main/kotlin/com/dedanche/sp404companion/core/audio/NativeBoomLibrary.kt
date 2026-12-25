package com.dedanche.sp404companion.core.audio

import java.io.File
import java.nio.file.Files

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

    private fun loadBundledDesktopLibrary(): Boolean {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        val osArch = System.getProperty("os.arch").orEmpty().lowercase()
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
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            val hash = digest.take(8).joinToString("") { "%02x".format(it) }
            val cacheDir = File(System.getProperty("java.io.tmpdir"), "404boom-native/$hash")
            cacheDir.mkdirs()
            val outFile = File(cacheDir, libFileName)
            if (!outFile.isFile || outFile.length() != bytes.size.toLong()) {
                val tmp = File(cacheDir, "$libFileName.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(outFile) && !outFile.isFile) {
                    outFile.writeBytes(bytes)
                }
            }
            System.load(outFile.absolutePath)
            true
        }.getOrDefault(false)
    }
}
