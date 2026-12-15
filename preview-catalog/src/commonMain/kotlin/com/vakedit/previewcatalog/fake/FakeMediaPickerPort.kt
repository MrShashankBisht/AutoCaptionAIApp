package com.vakedit.previewcatalog.fake

import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Offline [MediaPickerPort] emitting rich synthetic device albums & videos for `:preview-catalog`.
 */
class FakeMediaPickerPort(
    private val permissionGranted: Boolean = true
) : MediaPickerPort {

    private val albumsFlow = MutableStateFlow(
        listOf(
            LocalMediaAlbum(
                id = "album_camera",
                name = "Camera Roll",
                itemCount = 6,
                coverUri = "asset://demo/lighthouse_sample.mp4"
            ),
            LocalMediaAlbum(
                id = "album_travel",
                name = "Nordic Coast",
                itemCount = 4,
                coverUri = "asset://demo/cliffside_waves.mp4"
            ),
            LocalMediaAlbum(
                id = "album_broll",
                name = "Urban Night B-Roll",
                itemCount = 3,
                coverUri = "asset://demo/neon_rain.mp4"
            )
        )
    )

    private val itemsFlow = MutableStateFlow(
        listOf(
            LocalMediaItem(
                id = "media_01",
                uri = "asset://demo/lighthouse_sample.mp4",
                type = MediaType.VIDEO,
                durationMs = 50_000L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1_764_900_000L,
                albumId = "album_camera",
                albumName = "Camera Roll"
            ),
            LocalMediaItem(
                id = "media_02",
                uri = "asset://demo/cliffside_waves.mp4",
                type = MediaType.VIDEO,
                durationMs = 24_500L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1_764_890_000L,
                albumId = "album_travel",
                albumName = "Nordic Coast"
            ),
            LocalMediaItem(
                id = "media_03",
                uri = "asset://demo/golden_hour_walk.mp4",
                type = MediaType.VIDEO,
                durationMs = 15_200L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1_764_880_000L,
                albumId = "album_travel",
                albumName = "Nordic Coast"
            ),
            LocalMediaItem(
                id = "media_04",
                uri = "asset://demo/neon_rain.mp4",
                type = MediaType.VIDEO,
                durationMs = 18_400L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1_764_870_000L,
                albumId = "album_broll",
                albumName = "Urban Night B-Roll"
            ),
            LocalMediaItem(
                id = "media_05",
                uri = "asset://demo/harbor_fog_still.jpg",
                type = MediaType.IMAGE,
                durationMs = 4_000L,
                width = 1080,
                height = 1350,
                dateAddedEpochSec = 1_764_860_000L,
                albumId = "album_camera",
                albumName = "Camera Roll"
            ),
            LocalMediaItem(
                id = "media_06",
                uri = "asset://demo/subway_blur.mp4",
                type = MediaType.VIDEO,
                durationMs = 31_000L,
                width = 1920,
                height = 1080,
                dateAddedEpochSec = 1_764_850_000L,
                albumId = "album_broll",
                albumName = "Urban Night B-Roll"
            )
        )
    )

    private val audioItemsFlow = MutableStateFlow(
        listOf(
            LocalAudioItem(
                id = "audio_device_1",
                uri = "files/audio/music_mood_liquid_honey.mp3",
                title = "Ambient Pulse",
                artist = "Local Recording",
                durationMs = 16_000L
            ),
            LocalAudioItem(
                id = "audio_device_2",
                uri = "files/audio/music_travel_drift.mp3",
                title = "Roadtrip Beat",
                artist = "Local Library",
                durationMs = 16_000L
            )
        )
    )

    override fun observeAlbums(): Flow<List<LocalMediaAlbum>> = albumsFlow

    override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> =
        itemsFlow.map { items ->
            if (albumId == null) items else items.filter { it.albumId == albumId }
        }

    override fun observeAudioFiles(): Flow<List<LocalAudioItem>> = audioItemsFlow

    override suspend fun hasMediaPermission(): Boolean = permissionGranted
}
