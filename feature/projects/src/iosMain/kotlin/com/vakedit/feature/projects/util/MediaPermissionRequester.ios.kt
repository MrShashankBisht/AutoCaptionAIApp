package com.vakedit.feature.projects.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun rememberMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val currentOnResult = rememberUpdatedState(onResult)
    return {
        PHPhotoLibrary.requestAuthorization { status ->
            val granted = status == PHAuthorizationStatusAuthorized ||
                status == PHAuthorizationStatusLimited
            dispatch_async(dispatch_get_main_queue()) {
                currentOnResult.value(granted)
            }
        }
    }
}
