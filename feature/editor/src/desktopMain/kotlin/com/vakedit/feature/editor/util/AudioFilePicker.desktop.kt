package com.vakedit.feature.editor.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.vakedit.core.domain.port.LocalAudioItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import javax.sound.sampled.AudioSystem
import kotlin.math.roundToLong

@Composable
actual fun rememberAudioFilePickerLauncher(
    onAudioPicked: (LocalAudioItem?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked = rememberUpdatedState(onAudioPicked)
    return {
        scope.launch {
            val picked = withContext(Dispatchers.IO) { openDesktopAudioDialog() }
            currentOnPicked.value(picked)
        }
    }
}

@Composable
actual fun rememberEditorMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit {
    val currentOnResult = rememberUpdatedState(onResult)
    return { currentOnResult.value(true) }
}

private fun openDesktopAudioDialog(): LocalAudioItem? {
    val supported = setOf("mp3", "wav", "m4a", "aac", "flac", "ogg")
    val dialog = FileDialog(null as Frame?, "Select Offline Audio Track", FileDialog.LOAD).apply {
        filenameFilter = FilenameFilter { _, name ->
            val ext = name.substringAfterLast('.', "").lowercase()
            ext in supported
        }
        isVisible = true
    }
    val dir = dialog.directory ?: return null
    val fileName = dialog.file ?: return null
    val file = File(dir, fileName)
    if (!file.isFile) return null
    val ext = file.extension.lowercase()
    val durationMs = probeAudioDurationMs(file)
    val mime = when (ext) {
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> "audio/mpeg"
    }
    return LocalAudioItem(
        id = file.absolutePath,
        uri = file.toURI().toString(),
        title = file.nameWithoutExtension.ifBlank { "Audio Track" },
        artist = "Local File",
        durationMs = durationMs,
        mimeType = mime
    )
}

private fun probeAudioDurationMs(file: File): Long {
    val wavDuration = runCatching {
        AudioSystem.getAudioInputStream(file).use { stream ->
            val format = stream.format
            val frameLen = stream.frameLength
            if (frameLen > 0 && format.frameRate > 0f) {
                ((frameLen / format.frameRate) * 1000.0).roundToLong()
            } else {
                0L
            }
        }
    }.getOrDefault(0L)
    if (wavDuration >= 500L) return wavDuration
    // Heuristic fallback (~192 kbps) for compressed formats outside AudioSystem SPI
    val estimated = ((file.length() * 8L) / 192L).coerceIn(5_000L, 300_000L)
    return estimated
}
