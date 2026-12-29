package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable

@Composable
internal actual fun sliceStorageDirectory(): String =
    androidx.compose.ui.platform.LocalContext.current.filesDir.absolutePath
