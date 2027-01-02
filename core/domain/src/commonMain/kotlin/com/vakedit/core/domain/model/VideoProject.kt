package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Single immutable root state tree driving the editor, Room KMP persistence,
 * and the bounded 30-step Undo/Redo command stack.
 */
@Serializable
data class VideoProject(
    val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val aspectRatio: AspectRatio = AspectRatio.RATIO_9_16,
    val cropMode: CropMode = CropMode.CROP,
    val clips: List<VideoClip> = emptyList(),
    val videoOverlays: List<VideoOverlay> = emptyList(),
    val textLayers: List<TextLayer> = emptyList(),
    val audioClips: List<AudioClip> = emptyList(),
    val stickerLayers: List<StickerLayer> = emptyList(),
    val trackHeaders: List<TrackHeaderState> = emptyList(),
    val compoundGroups: List<CompoundClipGroup> = emptyList(),
    val beatMarkers: List<BeatMarker> = emptyList(),
    val audioDucking: AudioDuckingConfig = AudioDuckingConfig(),
    val customColorPresets: List<CustomColorPreset> = emptyList(),
    val magneticSnapEnabled: Boolean = true,
    val rippleDeleteEnabled: Boolean = true,
    val proxyModeEnabled: Boolean = false,
    val folderId: String = DEFAULT_FOLDER_ID,
    val deletedAtEpochMs: Long? = null
) {
    init {
        require(id.isNotBlank()) { "VideoProject id must not be blank" }
        require(title.isNotBlank()) { "VideoProject title must not be blank" }
    }

    companion object {
        const val DEFAULT_FOLDER_ID = "default"
        const val IMPORTED_FOLDER_ID = "imported"
    }
}
