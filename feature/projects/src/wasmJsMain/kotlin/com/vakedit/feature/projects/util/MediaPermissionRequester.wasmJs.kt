package com.vakedit.feature.projects.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState

@Composable
actual fun rememberMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val currentOnResult = rememberUpdatedState(onResult)
    return { currentOnResult.value(true) }
}
