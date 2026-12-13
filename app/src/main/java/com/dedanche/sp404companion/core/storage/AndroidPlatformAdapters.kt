package com.dedanche.sp404companion.core.storage

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class AndroidKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override val identityKey: Any get() = prefs

    override fun all(): Map<String, Any?> = prefs.all

    override fun commit(mutations: Map<String, Any?>): Boolean {
        val editor = prefs.edit()
        for ((key, value) in mutations) {
            when (value) {
                null -> editor.remove(key)
                is Int -> editor.putInt(key, value)
                is String -> editor.putString(key, value)
                else -> error("Unsupported preference value for $key")
            }
        }
        return editor.commit()
    }
}

fun LocalKitStorage(context: Context): LocalKitStorage =
    LocalKitStorage(context.applicationContext.filesDir)

fun PresetVaultStorage(context: Context): PresetVaultStorage =
    PresetVaultStorage(File(context.applicationContext.filesDir, "user_vault"))

fun Context.platformPaths(): PlatformPaths =
    PlatformPaths(applicationContext.filesDir, applicationContext.cacheDir)

interface AndroidUriDocumentSource : PlatformDocumentSource {
    val uri: Uri
}

fun Uri.asDocumentSource(context: Context, fallbackName: String = "FILE"): PlatformDocumentSource {
    val resolver = context.applicationContext.contentResolver
    val targetUri = this
    return object : AndroidUriDocumentSource {
        override val uri: Uri get() = targetUri
        override val displayName: String by lazy {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx)?.trim()?.takeIf { it.isNotEmpty() } else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallbackName
        }

        override val sizeBytes: Long? by lazy {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else null
                }
            }.getOrNull()
        }

        override fun openInputStream(): InputStream? = resolver.openInputStream(uri)
    }
}

fun Uri.asDocumentSink(context: Context): PlatformDocumentSink {
    val resolver = context.applicationContext.contentResolver
    val uri = this
    return object : PlatformDocumentSink {
        override fun openOutputStream(): OutputStream? =
            runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: resolver.openOutputStream(uri)
    }
}
