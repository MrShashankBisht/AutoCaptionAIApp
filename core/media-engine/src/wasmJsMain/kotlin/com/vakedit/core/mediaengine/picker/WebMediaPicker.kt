package com.vakedit.core.mediaengine.picker

import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.js.JsAny
import kotlin.js.JsArray
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.get
import kotlin.js.toDouble
import kotlin.js.toInt
import kotlin.math.roundToLong

/**
 * In-memory + OPFS-persisted local media registry for the browser (`wasmJsMain`).
 * Populated from OPFS (`vakedit_media`), `<input type="file">`, File System Access API,
 * and browser Drag-and-Drop events without any network upload.
 */
object WebMediaRegistry {
    private val _mediaItems = MutableStateFlow<List<LocalMediaItem>>(emptyList())
    private val _audioItems = MutableStateFlow<List<LocalAudioItem>>(emptyList())

    val mediaItems: MutableStateFlow<List<LocalMediaItem>> = _mediaItems
    val audioItems: MutableStateFlow<List<LocalAudioItem>> = _audioItems

    fun registerMedia(item: LocalMediaItem) {
        val current = _mediaItems.value.filterNot { it.id == item.id }
        _mediaItems.value = listOf(item) + current
    }

    fun registerAudio(item: LocalAudioItem) {
        val current = _audioItems.value.filterNot { it.id == item.id }
        _audioItems.value = listOf(item) + current
    }

    /**
     * Hydrates any previously stored `opfs://` media items from browser OPFS/IndexedDB
     * so imported clips remain available across offline reloads.
     */
    suspend fun hydrateFromOpfs() {
        val keys = listOpfsKeysJs().await<JsArray<JsString>>()
        for (i in 0 until keys.length) {
            val key = keys[i]?.toString().orEmpty()
            if (key.isBlank() || key.startsWith("extracted_")) continue
            val opfsUri = "opfs://$key"
            if (_mediaItems.value.any { it.uri == opfsUri } || _audioItems.value.any { it.uri == opfsUri }) {
                continue
            }
            val lower = key.lowercase()
            val url = resolveOpfsUrlJs(key).await<JsString?>()?.toString() ?: continue
            when {
                lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a") || lower.endsWith(".aac") -> {
                    val dur = probeAudioDurationJs(url).await<JsNumber>().toDouble().roundToLong().coerceAtLeast(1_000L)
                    registerAudio(
                        LocalAudioItem(
                            id = opfsUri,
                            uri = opfsUri,
                            title = key.substringBeforeLast('.'),
                            artist = "Local File",
                            durationMs = dur
                        )
                    )
                }
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") -> {
                    val dims = probeImageDimensionsJs(url).await<JsAny>()
                    registerMedia(
                        LocalMediaItem(
                            id = opfsUri,
                            uri = opfsUri,
                            type = MediaType.IMAGE,
                            durationMs = 5_000L,
                            width = getDimWJs(dims).toInt().coerceAtLeast(320),
                            height = getDimHJs(dims).toInt().coerceAtLeast(320),
                            dateAddedEpochSec = 0L,
                            albumId = "opfs_local",
                            albumName = "Local Files"
                        )
                    )
                }
                else -> {
                    val meta = probeVideoMetaJs(url).await<JsAny>()
                    registerMedia(
                        LocalMediaItem(
                            id = opfsUri,
                            uri = opfsUri,
                            type = MediaType.VIDEO,
                            durationMs = getMetaDurJs(meta).toDouble().roundToLong().coerceAtLeast(1_000L),
                            width = getDimWJs(meta).toInt().coerceAtLeast(320),
                            height = getDimHJs(meta).toInt().coerceAtLeast(320),
                            dateAddedEpochSec = 0L,
                            albumId = "opfs_local",
                            albumName = "Local Files"
                        )
                    )
                }
            }
        }
    }

    /**
     * Opens the browser File System Access API / `<input type="file" multiple>` picker,
     * persists selected files into OPFS (`vakedit_media`), and registers them offline.
     */
    suspend fun pickAndRegisterLocalFiles(): List<LocalMediaItem> {
        val files = pickFilesJs().await<JsArray<JsAny>>()
        return ingestJsFiles(files)
    }

    /**
     * Ingests JS `File` objects (e.g. from browser Drag-and-Drop `dataTransfer.files`) into OPFS.
     */
    suspend fun ingestJsFiles(files: JsArray<JsAny>): List<LocalMediaItem> {
        val added = mutableListOf<LocalMediaItem>()
        for (i in 0 until files.length) {
            val file = files[i] ?: continue
            val name = getFileNameJs(file).toString()
            val mime = getFileMimeJs(file).toString().lowercase()
            val safeKey = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "media_$i" }
            storeOpfsBlobJs(safeKey, file).await<JsAny?>()
            val opfsUri = "opfs://$safeKey"
            val objUrl = createBlobUrlJs(file).toString()

            when {
                mime.startsWith("audio/") -> {
                    val dur = probeAudioDurationJs(objUrl).await<JsNumber>().toDouble().roundToLong().coerceAtLeast(1_000L)
                    registerAudio(
                        LocalAudioItem(
                            id = opfsUri,
                            uri = opfsUri,
                            title = name.substringBeforeLast('.').ifBlank { "Audio" },
                            artist = "Local File",
                            durationMs = dur,
                            mimeType = mime
                        )
                    )
                }
                mime.startsWith("image/") -> {
                    val dims = probeImageDimensionsJs(objUrl).await<JsAny>()
                    val item = LocalMediaItem(
                        id = opfsUri,
                        uri = opfsUri,
                        type = MediaType.IMAGE,
                        durationMs = 5_000L,
                        width = getDimWJs(dims).toInt().coerceAtLeast(320),
                        height = getDimHJs(dims).toInt().coerceAtLeast(320),
                        dateAddedEpochSec = 0L,
                        albumId = "browser_local",
                        albumName = "Imported"
                    )
                    registerMedia(item)
                    added.add(item)
                }
                else -> {
                    val meta = probeVideoMetaJs(objUrl).await<JsAny>()
                    val item = LocalMediaItem(
                        id = opfsUri,
                        uri = opfsUri,
                        type = MediaType.VIDEO,
                        durationMs = getMetaDurJs(meta).toDouble().roundToLong().coerceAtLeast(1_000L),
                        width = getDimWJs(meta).toInt().coerceAtLeast(320),
                        height = getDimHJs(meta).toInt().coerceAtLeast(320),
                        dateAddedEpochSec = 0L,
                        albumId = "browser_local",
                        albumName = "Imported"
                    )
                    registerMedia(item)
                    added.add(item)
                }
            }
        }
        return added
    }
}

/**
 * 100% offline Web (`wasmJsMain`) [MediaPickerPort] backed by OPFS + browser file selection.
 */
class WebMediaPicker : MediaPickerPort {

    override suspend fun hasMediaPermission(): Boolean = true

    override fun observeAlbums(): Flow<List<LocalMediaAlbum>> =
        WebMediaRegistry.mediaItems.map { items ->
            items.groupBy { it.albumId to it.albumName }
                .map { (key, group) ->
                    LocalMediaAlbum(
                        id = key.first,
                        name = key.second,
                        itemCount = group.size,
                        coverUri = group.firstOrNull()?.uri
                    )
                }
        }

    override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> =
        WebMediaRegistry.mediaItems.map { items ->
            if (albumId == null) items else items.filter { it.albumId == albumId }
        }

    override fun observeAudioFiles(): Flow<List<LocalAudioItem>> =
        WebMediaRegistry.audioItems
}

private fun pickFilesJs(): Promise<JsArray<JsAny>> = js(
    """
    (async () => {
        if (window.showOpenFilePicker) {
            try {
                const handles = await window.showOpenFilePicker({
                    multiple: true,
                    types: [{
                        description: 'Offline Video, Image & Audio',
                        accept: {
                            'video/*': ['.mp4', '.mov', '.webm', '.m4v'],
                            'image/*': ['.png', '.jpg', '.jpeg', '.webp'],
                            'audio/*': ['.mp3', '.wav', '.m4a', '.aac']
                        }
                    }]
                });
                const files = [];
                for (const h of handles) files.push(await h.getFile());
                return files;
            } catch (_e) {}
        }
        return new Promise((resolve) => {
            const input = document.createElement('input');
            input.type = 'file';
            input.multiple = true;
            input.accept = 'video/*,image/*,audio/*';
            input.onchange = () => resolve(Array.from(input.files || []));
            input.oncancel = () => resolve([]);
            input.click();
        });
    })()
    """
)

private fun listOpfsKeysJs(): Promise<JsArray<JsString>> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                const keys = [];
                for await (const [name, handle] of dir.entries()) {
                    if (handle.kind === 'file') keys.push(name);
                }
                return keys;
            }
        } catch (_e) {}
        return [];
    })()
    """
)

private fun resolveOpfsUrlJs(key: String): Promise<JsString?> = js(
    """
    (async () => {
        try {
            const root = await navigator.storage.getDirectory();
            const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
            const fh = await dir.getFileHandle(key, { create: false });
            const file = await fh.getFile();
            return URL.createObjectURL(file);
        } catch (_e) {
            return null;
        }
    })()
    """
)

private fun storeOpfsBlobJs(key: String, blob: JsAny): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: true });
                const fh = await dir.getFileHandle(key, { create: true });
                const w = await fh.createWritable();
                await w.write(blob);
                await w.close();
                return null;
            }
        } catch (_e) {}
        return null;
    })()
    """
)

private fun getFileNameJs(file: JsAny): JsString = js("file.name || 'media.mp4'")
private fun getFileMimeJs(file: JsAny): JsString = js("file.type || 'video/mp4'")
private fun createBlobUrlJs(blob: JsAny): JsString = js("URL.createObjectURL(blob)")
private fun getDimWJs(obj: JsAny): JsNumber = js("obj.width || 1280")
private fun getDimHJs(obj: JsAny): JsNumber = js("obj.height || 720")
private fun getMetaDurJs(obj: JsAny): JsNumber = js("obj.durationMs || 5000")

private fun probeVideoMetaJs(url: String): Promise<JsAny> = js(
    """
    new Promise((resolve) => {
        const v = document.createElement('video');
        v.preload = 'metadata';
        v.onloadedmetadata = () => resolve({
            width: v.videoWidth || 1280,
            height: v.videoHeight || 720,
            durationMs: Number.isFinite(v.duration) ? Math.round(v.duration * 1000) : 5000
        });
        v.onerror = () => resolve({ width: 1280, height: 720, durationMs: 5000 });
        v.src = url;
    })
    """
)

private fun probeImageDimensionsJs(url: String): Promise<JsAny> = js(
    """
    new Promise((resolve) => {
        const img = new Image();
        img.onload = () => resolve({ width: img.naturalWidth || 1080, height: img.naturalHeight || 1080 });
        img.onerror = () => resolve({ width: 1080, height: 1080 });
        img.src = url;
    })
    """
)

private fun probeAudioDurationJs(url: String): Promise<JsNumber> = js(
    """
    new Promise((resolve) => {
        const a = document.createElement('audio');
        a.preload = 'metadata';
        a.onloadedmetadata = () => resolve(Number.isFinite(a.duration) ? Math.round(a.duration * 1000) : 15000);
        a.onerror = () => resolve(15000);
        a.src = url;
    })
    """
)
