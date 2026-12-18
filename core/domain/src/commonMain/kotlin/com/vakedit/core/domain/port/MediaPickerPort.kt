package com.vakedit.core.domain.port

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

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

data class LocalAudioItem(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val mimeType: String = "audio/mpeg"
)

interface MediaPickerPort {
    /** Queries local device albums offline via ContentResolver (Android) / PHAssetCollection (iOS). */
    fun observeAlbums(): Flow<List<LocalMediaAlbum>>

    /** Queries local device videos/photos offline, optionally filtered by [albumId] (null = Recents). */
    fun observeMedia(albumId: String? = null): Flow<List<LocalMediaItem>>

    /** Queries local device audio files offline for multi-track audio editing. */
    fun observeAudioFiles(): Flow<List<LocalAudioItem>> = emptyFlow()

    /** Ensures read media permissions are granted before querying local gallery. */
    suspend fun hasMediaPermission(): Boolean
}
