package com.vakedit.feature.projects.util

import androidx.compose.runtime.Composable

/**
 * Platform launcher that requests offline local gallery read access
 * (`READ_MEDIA_VIDEO`/`READ_MEDIA_IMAGES` on Android, `PHPhotoLibrary` on iOS).
 */
@Composable
expect fun rememberMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit
