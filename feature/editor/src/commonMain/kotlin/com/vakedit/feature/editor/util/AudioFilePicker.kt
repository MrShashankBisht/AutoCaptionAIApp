package com.vakedit.feature.editor.util

import androidx.compose.runtime.Composable
import com.vakedit.core.domain.port.LocalAudioItem

/**
 * Platform launcher that picks an offline local audio file (`.mp3`, `.wav`, `.m4a`, `.aac`)
 * from device storage/files and returns its resolved [LocalAudioItem].
 */
@Composable
expect fun rememberAudioFilePickerLauncher(
    onAudioPicked: (LocalAudioItem?) -> Unit
): () -> Unit

/**
 * Platform launcher that requests offline media read permissions inside the editor.
 */
@Composable
expect fun rememberEditorMediaPermissionRequester(
    onResult: (Boolean) -> Unit
): () -> Unit
