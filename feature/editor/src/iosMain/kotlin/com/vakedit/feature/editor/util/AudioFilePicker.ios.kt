package com.vakedit.feature.editor.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.vakedit.core.domain.port.LocalAudioItem
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVURLAsset
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUUID
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.math.roundToLong

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberAudioFilePickerLauncher(
    onAudioPicked: (LocalAudioItem?) -> Unit
): () -> Unit {
    val currentOnPicked = rememberUpdatedState(onAudioPicked)
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>
            ) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                if (url == null) {
                    currentOnPicked.value(null)
                    return
                }
                val accessed = url.startAccessingSecurityScopedResource()
                val imported = copyAudioToAppDocuments(url)
                if (accessed) {
                    url.stopAccessingSecurityScopedResource()
                }
                currentOnPicked.value(imported)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                currentOnPicked.value(null)
            }
        }
    }

    return {
        val picker = UIDocumentPickerViewController(
            forOpeningContentTypes = listOf(UTTypeAudio),
            asCopy = true
        )
        picker.delegate = delegate
        picker.allowsMultipleSelection = false
        val rootController = UIApplication.sharedApplication.keyWindow?.rootViewController
        rootController?.presentViewController(picker, animated = true, completion = null)
    }
}

@Composable
actual fun rememberEditorMediaPermissionRequester(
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

@OptIn(ExperimentalForeignApi::class)
private fun copyAudioToAppDocuments(sourceUrl: NSURL): LocalAudioItem? {
    val docs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
        .firstOrNull() as? String ?: return null
    val audioDir = "$docs/imported_audio"
    val fm = NSFileManager.defaultManager
    fm.createDirectoryAtPath(audioDir, withIntermediateDirectories = true, attributes = null, error = null)

    val originalName = sourceUrl.lastPathComponent ?: "audio_${NSUUID().UUIDString}.m4a"
    val baseName = originalName.substringBeforeLast('.')
    val ext = originalName.substringAfterLast('.', "m4a")
    val destPath = "$audioDir/${baseName}_${NSUUID().UUIDString.take(6)}.$ext"
    val destUrl = NSURL.fileURLWithPath(destPath)

    fm.removeItemAtURL(destUrl, error = null)
    val copied = fm.copyItemAtURL(sourceUrl, toURL = destUrl, error = null)
    val targetUrl = if (copied) destUrl else sourceUrl

    val asset = AVURLAsset.URLAssetWithURL(targetUrl, options = null)
    val durationMs = (CMTimeGetSeconds(asset.duration) * 1000.0).roundToLong().coerceAtLeast(1_000L)
    return LocalAudioItem(
        id = destPath,
        uri = targetUrl.absoluteString ?: destPath,
        title = baseName.ifBlank { "Imported Audio" },
        artist = "Device File",
        durationMs = durationMs,
        mimeType = "audio/$ext"
    )
}
