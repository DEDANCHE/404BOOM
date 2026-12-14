package com.dedanche.sp404companion.core.storage

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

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

class AndroidUriZipDestination(
    context: Context,
    val uri: Uri
) : PlatformZipDestination {
    private val resolver = context.applicationContext.contentResolver
    override val destinationKey: String get() = uri.toString()
    override fun openOutputStream(): OutputStream? =
        runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri)
}

class AndroidUriFolderDestination(
    context: Context,
    val treeUri: Uri
) : PlatformFolderDestination {
    private val resolver = context.applicationContext.contentResolver
    override val displayName: String by lazy {
        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            resolver.query(rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "FOLDER"
    }
}

class AndroidUriFolderSource(
    context: Context,
    val treeUri: Uri
) : PlatformFolderSource {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    override val displayName: String by lazy {
        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            resolver.query(rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "FOLDER"
    }

    override suspend fun listAudioFiles(
        supportedExtensions: Set<String>,
        maxBytes: Long
    ): Pair<List<PlatformDocumentSource>, Int> {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val candidates = mutableListOf<PlatformDocumentSource>()
        var rejected = 0
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol)
                val name = cursor.getString(nameCol).orEmpty()
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                require(name.isNotBlank()) { "UNREADABLE FILE NAME - KIT UNCHANGED" }
                val lower = name.lowercase(Locale.ROOT)
                if (supportedExtensions.none { lower.endsWith(it) }) continue
                if (docId.isNullOrBlank() || size > maxBytes) {
                    rejected++
                    continue
                }
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                candidates.add(docUri.asDocumentSource(appContext, name))
            }
        }
        return candidates to rejected
    }
}

fun Uri.asZipDestination(context: Context): PlatformZipDestination = AndroidUriZipDestination(context, this)
fun Uri.asFolderDestination(context: Context): PlatformFolderDestination = AndroidUriFolderDestination(context, this)
fun Uri.asFolderSource(context: Context): PlatformFolderSource = AndroidUriFolderSource(context, this)
