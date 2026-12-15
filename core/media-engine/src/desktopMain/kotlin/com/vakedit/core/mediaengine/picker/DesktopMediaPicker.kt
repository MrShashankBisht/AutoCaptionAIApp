package com.vakedit.core.mediaengine.picker

import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.bytedeco.javacv.FFmpegFrameGrabber
import java.io.File
import javax.imageio.ImageIO

/**
 * Shared thread-safe registry for files imported via Desktop Drag-and-Drop or native OS file dialogs.
 */
object DesktopMediaRegistry {
    private val _importedFiles = MutableStateFlow<List<File>>(emptyList())
    val importedFiles: MutableStateFlow<List<File>> = _importedFiles

    fun registerFiles(files: List<File>) {
        val valid = files.filter { it.isFile }
        if (valid.isEmpty()) return
        val existingPaths = _importedFiles.value.mapTo(HashSet()) { it.absolutePath }
        val additions = valid.filter { it.absolutePath !in existingPaths }
        if (additions.isNotEmpty()) {
            _importedFiles.value = additions + _importedFiles.value
        }
    }
}

/**
 * 100% offline Desktop [MediaPickerPort] scanning local user media folders (`Movies`, `Videos`,
 * `Pictures`, `Music`, `Downloads`) and files imported via Drag-and-Drop / `AWT FileDialog`.
 */
class DesktopMediaPicker : MediaPickerPort {

    override suspend fun hasMediaPermission(): Boolean = true

    override fun observeAlbums(): Flow<List<LocalMediaAlbum>> =
        observeMedia(albumId = null).mapToAlbums()

    override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> =
        combine(
            scanDiskMediaFlow(),
            DesktopMediaRegistry.importedFiles
        ) { diskItems, imported ->
            val importedItems = imported.mapNotNull(::probeMediaFile)
            val merged = (importedItems + diskItems).distinctBy { it.uri }
            if (albumId == null) merged else merged.filter { it.albumId == albumId }
        }.flowOn(Dispatchers.IO)

    override fun observeAudioFiles(): Flow<List<LocalAudioItem>> =
        combine(
            scanDiskAudioFlow(),
            DesktopMediaRegistry.importedFiles
        ) { diskAudio, imported ->
            val importedAudio = imported.mapNotNull(::probeAudioFile)
            (importedAudio + diskAudio).distinctBy { it.uri }
        }.flowOn(Dispatchers.IO)

    private fun Flow<List<LocalMediaItem>>.mapToAlbums(): Flow<List<LocalMediaAlbum>> =
        combine(this, MutableStateFlow(Unit)) { items, _ ->
            items.groupBy { it.albumId to it.albumName }
                .map { (key, group) ->
                    LocalMediaAlbum(
                        id = key.first,
                        name = key.second,
                        itemCount = group.size,
                        coverUri = group.firstOrNull()?.uri
                    )
                }
                .sortedByDescending { it.itemCount }
        }

    private fun scanDiskMediaFlow(): Flow<List<LocalMediaItem>> = flow {
        val dirs = defaultMediaDirectories()
        val found = ArrayList<LocalMediaItem>()
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            collectFilesBounded(dir, maxDepth = 2, maxFiles = 60).forEach { file ->
                if (file.extension.lowercase() in VIDEO_EXTS || file.extension.lowercase() in IMAGE_EXTS) {
                    probeMediaFile(file)?.let { found.add(it) }
                }
                if (found.size >= 120) return@forEach
            }
            if (found.size >= 120) break
        }
        emit(found.sortedByDescending { it.dateAddedEpochSec })
    }

    private fun scanDiskAudioFlow(): Flow<List<LocalAudioItem>> = flow {
        val dirs = defaultAudioDirectories()
        val found = ArrayList<LocalAudioItem>()
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            collectFilesBounded(dir, maxDepth = 2, maxFiles = 60).forEach { file ->
                if (file.extension.lowercase() in AUDIO_EXTS) {
                    probeAudioFile(file)?.let { found.add(it) }
                }
                if (found.size >= 80) return@forEach
            }
            if (found.size >= 80) break
        }
        emit(found)
    }

    private fun probeMediaFile(file: File): LocalMediaItem? {
        val ext = file.extension.lowercase()
        val parent = file.parentFile
        val albumId = parent?.absolutePath ?: "local"
        val albumName = parent?.name ?: "Local"
        return when {
            ext in VIDEO_EXTS -> runCatching {
                val grabber = FFmpegFrameGrabber(file)
                grabber.start()
                try {
                    val durationMs = (grabber.lengthInTime / 1_000L).coerceAtLeast(1_000L)
                    val w = grabber.imageWidth.takeIf { it > 0 } ?: 1280
                    val h = grabber.imageHeight.takeIf { it > 0 } ?: 720
                    LocalMediaItem(
                        id = file.absolutePath,
                        uri = file.toURI().toString(),
                        type = MediaType.VIDEO,
                        durationMs = durationMs,
                        width = w,
                        height = h,
                        dateAddedEpochSec = file.lastModified() / 1_000L,
                        albumId = albumId,
                        albumName = albumName
                    )
                } finally {
                    runCatching { grabber.stop() }
                    runCatching { grabber.release() }
                }
            }.getOrNull()
            ext in IMAGE_EXTS -> runCatching {
                val img = ImageIO.read(file)
                LocalMediaItem(
                    id = file.absolutePath,
                    uri = file.toURI().toString(),
                    type = MediaType.IMAGE,
                    durationMs = 5_000L,
                    width = img?.width ?: 1080,
                    height = img?.height ?: 1080,
                    dateAddedEpochSec = file.lastModified() / 1_000L,
                    albumId = albumId,
                    albumName = albumName
                )
            }.getOrNull()
            else -> null
        }
    }

    private fun probeAudioFile(file: File): LocalAudioItem? {
        val ext = file.extension.lowercase()
        if (ext !in AUDIO_EXTS) return null
        val durationMs = runCatching {
            val grabber = FFmpegFrameGrabber(file)
            grabber.start()
            try {
                (grabber.lengthInTime / 1_000L).coerceAtLeast(1_000L)
            } finally {
                runCatching { grabber.stop() }
                runCatching { grabber.release() }
            }
        }.getOrDefault(15_000L)
        return LocalAudioItem(
            id = file.absolutePath,
            uri = file.toURI().toString(),
            title = file.nameWithoutExtension.ifBlank { "Audio Track" },
            artist = "Local File",
            durationMs = durationMs,
            mimeType = "audio/$ext"
        )
    }

    private fun collectFilesBounded(dir: File, maxDepth: Int, maxFiles: Int): List<File> {
        val out = ArrayList<File>()
        fun walk(current: File, depth: Int) {
            if (depth > maxDepth || out.size >= maxFiles) return
            val children = current.listFiles() ?: return
            for (child in children) {
                if (child.name.startsWith('.')) continue
                if (child.isFile) {
                    out.add(child)
                    if (out.size >= maxFiles) return
                } else if (child.isDirectory) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(dir, 0)
        return out
    }

    private fun defaultMediaDirectories(): List<File> {
        val home = System.getProperty("user.home").orEmpty()
        if (home.isBlank()) return emptyList()
        return listOf(
            File(home, "Movies"),
            File(home, "Videos"),
            File(home, "Pictures"),
            File(home, "Downloads"),
            File(home, "Desktop")
        )
    }

    private fun defaultAudioDirectories(): List<File> {
        val home = System.getProperty("user.home").orEmpty()
        if (home.isBlank()) return emptyList()
        return listOf(
            File(home, "Music"),
            File(home, "Downloads"),
            File(home, "Movies")
        )
    }

    companion object {
        val VIDEO_EXTS = setOf("mp4", "mov", "m4v", "mkv", "webm", "avi")
        val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp")
        val AUDIO_EXTS = setOf("mp3", "wav", "m4a", "aac", "flac", "ogg")
    }
}
