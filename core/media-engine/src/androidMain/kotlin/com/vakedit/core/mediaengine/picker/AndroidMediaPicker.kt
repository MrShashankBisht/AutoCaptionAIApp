package com.vakedit.core.mediaengine.picker

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 100% offline device gallery query backed by Android [MediaStore] and [ContentResolver].
 */
class AndroidMediaPicker(
    private val context: Context
) : MediaPickerPort {

    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun hasMediaPermission(): Boolean {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return permissions.any { permission ->
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun observeAlbums(): Flow<List<LocalMediaAlbum>> = callbackFlow {
        fun emitSnapshot() {
            launch(Dispatchers.IO) {
                trySend(queryAlbums())
            }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                emitSnapshot()
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        emitSnapshot()

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }.flowOn(Dispatchers.IO)

    override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> = callbackFlow {
        fun emitSnapshot() {
            launch(Dispatchers.IO) {
                trySend(queryMedia(albumId))
            }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                emitSnapshot()
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        emitSnapshot()

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }.flowOn(Dispatchers.IO)

    override fun observeAudioFiles(): Flow<List<LocalAudioItem>> = callbackFlow {
        fun emitSnapshot() {
            launch(Dispatchers.IO) {
                trySend(queryAudioFiles())
            }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                emitSnapshot()
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        emitSnapshot()

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }.flowOn(Dispatchers.IO)

    private fun queryAudioFiles(): List<LocalAudioItem> {
        val items = ArrayList<LocalAudioItem>()
        val audioUri: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 200"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            contentResolver.query(audioUri, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(audioUri, id)
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    if (durationMs < 200L) continue
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val title = rawTitle?.takeIf { it.isNotBlank() }
                        ?: displayName?.substringBeforeLast('.')
                        ?: "Audio Track"
                    val artist = (if (artistCol >= 0) cursor.getString(artistCol) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Local Device"
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "audio/mpeg"

                    items.add(
                        LocalAudioItem(
                            id = id.toString(),
                            uri = contentUri.toString(),
                            title = title,
                            artist = artist,
                            durationMs = durationMs,
                            mimeType = mime
                        )
                    )
                }
            }
        }
        return items
    }

    private fun queryAlbums(): List<LocalMediaAlbum> {
        val allItems = queryMedia(albumId = null)
        if (allItems.isEmpty()) return emptyList()

        val grouped = allItems.groupBy { it.albumId to it.albumName }
        return grouped.map { (key, items) ->
            LocalMediaAlbum(
                id = key.first,
                name = key.second,
                itemCount = items.size,
                coverUri = items.firstOrNull()?.uri
            )
        }.sortedByDescending { it.itemCount }
    }

    private fun queryMedia(albumId: String?): List<LocalMediaItem> {
        val items = ArrayList<LocalMediaItem>()
        val filesUri: Uri = MediaStore.Files.getContentUri("external")

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        )

        val selectionBuilder = StringBuilder(
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?)"
        )
        val args = ArrayList<String>().apply {
            add(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
            add(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
        }

        if (albumId != null) {
            selectionBuilder.append(" AND ${MediaStore.MediaColumns.BUCKET_ID} = ?")
            args.add(albumId)
        }

        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        runCatching {
            contentResolver.query(
                filesUri,
                projection,
                selectionBuilder.toString(),
                args.toTypedArray(),
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val durationCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val mediaTypeInt = cursor.getInt(typeCol)
                    val type = if (mediaTypeInt == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                        MediaType.VIDEO
                    } else {
                        MediaType.IMAGE
                    }
                    val contentUri = ContentUris.withAppendedId(
                        if (type == MediaType.VIDEO) {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        },
                        id
                    )
                    val rawDurationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val durationMs = if (type == MediaType.VIDEO && rawDurationMs <= 0L) {
                        probeVideoDurationMs(contentUri)
                    } else {
                        rawDurationMs
                    }
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "recents" else "recents"
                    val bucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "Camera" else "Camera"

                    items.add(
                        LocalMediaItem(
                            id = id.toString(),
                            uri = contentUri.toString(),
                            type = type,
                            durationMs = if (type == MediaType.IMAGE && durationMs <= 0L) 3_000L else durationMs,
                            width = width,
                            height = height,
                            dateAddedEpochSec = dateAdded,
                            albumId = bucketId,
                            albumName = bucketName
                        )
                    )
                }
            }
        }
        return items
    }

    private fun probeVideoDurationMs(uri: Uri): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }.getOrDefault(0L)
}
