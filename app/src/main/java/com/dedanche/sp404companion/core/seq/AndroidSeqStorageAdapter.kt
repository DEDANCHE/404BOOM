package com.dedanche.sp404companion.core.seq

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.dedanche.sp404companion.core.storage.AndroidKeyValueStore

internal fun SeqProjectStorage(
    prefs: SharedPreferences,
    warn: (String, Throwable?) -> Unit = { message, error -> Log.w("SeqProjectStorage", message, error) }
): SeqProjectStorage = SeqProjectStorage(AndroidKeyValueStore(prefs), warn)

internal fun SeqProjectStorage(context: Context): SeqProjectStorage =
    SeqProjectStorage(context.getSharedPreferences("seq_project_v1", Context.MODE_PRIVATE))
