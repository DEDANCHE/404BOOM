package com.dedanche.sp404companion.ui.screens

import androidx.compose.runtime.Composable

@Composable
internal actual fun sliceStorageDirectory(): String =
    java.io.File(System.getProperty("user.home"), ".404boom").absolutePath
