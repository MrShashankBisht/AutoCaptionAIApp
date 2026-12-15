package com.vakedit.feature.editor.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.vakedit.core.database.web.OpfsMediaStore
import com.vakedit.core.domain.port.LocalAudioItem
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import kotlin.js.JsAny
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toDouble
import kotlin.math.roundToLong

@Composable
actual fun rememberAudioFilePickerLauncher(
    onAudioPicked: (LocalAudioItem?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnPicked = rememberUpdatedState(onAudioPicked)
    return {
        scope.launch {
            val file = pickAudioFileJs().await<JsAny?>()
            if (file == null) {
                currentOnPicked.value(null)
                return@launch
            }
            val name = getFileNameJs(file).toString()
            val mime = getFileMimeJs(file).toString().ifBlank { "audio/mpeg" }
            val key = "audio_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
            val opfsUri = OpfsMediaStore.storeBlob(key, file)
            val objUrl = OpfsMediaStore.resolveObjectUrl(opfsUri) ?: opfsUri
            val durationMs = probeAudioDurationJs(objUrl).await<JsNumber>().toDouble()
                .roundToLong()
                .coerceAtLeast(1_000L)
            currentOnPicked.value(
                LocalAudioItem(
                    id = opfsUri,
                    uri = opfsUri,
                    title = name.substringBeforeLast('.').ifBlank { "Imported Audio" },
                    artist = "Local File",
                    durationMs = durationMs,
                    mimeType = mime
                )
            )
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

private fun pickAudioFileJs(): Promise<JsAny?> = js(
    """
    new Promise((resolve) => {
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = 'audio/*,.mp3,.wav,.m4a,.aac,.ogg';
        input.onchange = () => {
            const file = input.files && input.files.length > 0 ? input.files[0] : null;
            resolve(file);
        };
        input.oncancel = () => resolve(null);
        input.click();
    })
    """
)

private fun getFileNameJs(file: JsAny): JsString = js("file.name || 'audio.mp3'")

private fun getFileMimeJs(file: JsAny): JsString = js("file.type || 'audio/mpeg'")

private fun probeAudioDurationJs(url: String): Promise<JsNumber> = js(
    """
    new Promise((resolve) => {
        const audio = document.createElement('audio');
        audio.preload = 'metadata';
        audio.onloadedmetadata = () => {
            const ms = Number.isFinite(audio.duration) ? Math.round(audio.duration * 1000) : 15000;
            resolve(ms);
        };
        audio.onerror = () => resolve(15000);
        audio.src = url;
    })
    """
)
