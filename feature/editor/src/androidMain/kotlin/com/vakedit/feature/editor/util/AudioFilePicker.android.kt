package com.vakedit.feature.editor.util

import android.Manifest
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.vakedit.core.domain.port.LocalAudioItem

@Composable
actual fun rememberAudioFilePickerLauncher(
    onAudioPicked: (LocalAudioItem?) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked = rememberUpdatedState(onAudioPicked)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            currentOnPicked.value(null)
            return@rememberLauncherForActivityResult
        }
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val title = queryDisplayName(context, uri)?.substringBeforeLast('.') ?: "Audio Track"
        val durationMs = queryAudioDurationMs(context, uri).coerceAtLeast(1_000L)
        val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
        currentOnPicked.value(
            LocalAudioItem(
                id = "picked_${uri.toString().hashCode()}_${System.currentTimeMillis()}",
                uri = uri.toString(),
                title = title,
                artist = "Device File",
                durationMs = durationMs,
                mimeType = mime
            )
        )
    }

    return { launcher.launch(arrayOf("audio/*")) }
}

@Composable
actual fun rememberEditorMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val currentOnResult = rememberUpdatedState(onResult)
    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        currentOnResult.value(grants.values.any { it })
    }

    return { launcher.launch(permissions) }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
}.getOrNull()

private fun queryAudioDurationMs(context: android.content.Context, uri: Uri): Long = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
    } finally {
        retriever.release()
    }
}.getOrDefault(10_000L)
