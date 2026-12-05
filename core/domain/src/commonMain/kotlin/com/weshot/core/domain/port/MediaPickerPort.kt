package com.weshot.core.domain.port

import kotlinx.coroutines.flow.Flow

enum class MediaType { VIDEO, IMAGE }

data class LocalMediaAlbum(
    val id: String,
    val name: String,
    val itemCount: Int,
    val coverUri: String?
)

data class LocalMediaItem(
    val id: String,
    val uri: String,
    val type: MediaType,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val dateAddedEpochSec: Long,
    val albumId: String,
    val albumName: String
)

interface MediaPickerPort {
    /** Queries local device albums offline via ContentResolver (Android) / PHAssetCollection (iOS). */
    fun observeAlbums(): Flow<List<LocalMediaAlbum>>

    /** Queries local device videos/photos offline, optionally filtered by [albumId] (null = Recents). */
    fun observeMedia(albumId: String? = null): Flow<List<LocalMediaItem>>

    /** Ensures read media permissions are granted before querying local gallery. */
    suspend fun hasMediaPermission(): Boolean
}
