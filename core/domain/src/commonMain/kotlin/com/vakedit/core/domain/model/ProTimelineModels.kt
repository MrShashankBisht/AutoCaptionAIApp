package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class TrackType(val prefix: String) {
    TEXT("T"),
    STICKER("S"),
    VIDEO("V"),
    OVERLAY("O"),
    AUDIO("A")
}

/**
 * Per-track header controls for Lock, Visibility/Hide, Mute, and Rename (Screens 34, 47).
 */
@Serializable
data class TrackHeaderState(
    val trackId: String,
    val type: TrackType,
    val name: String,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val isMuted: Boolean = false
)

/**
 * Compound Clip group combining multi-track items into a reusable unit (Screen 33).
 */
@Serializable
data class CompoundClipGroup(
    val id: String,
    val name: String,
    val clipIds: List<String> = emptyList(),
    val overlayIds: List<String> = emptyList(),
    val textIds: List<String> = emptyList(),
    val audioIds: List<String> = emptyList()
)

@Serializable
enum class StickerKind(val displayName: String) {
    STICKER("Sticker"),
    GIF("GIF"),
    LOWER_THIRD("Lower-Third"),
    BLUR_MOSAIC("Blur / Mosaic"),
    CUSTOM("Custom")
}

/**
 * Sticker, animated GIF, Lower-Third, or tracked Blur/Mosaic overlay (Screen 42).
 */
@Serializable
data class StickerLayer(
    val id: String,
    val assetId: String,
    val label: String,
    val kind: StickerKind = StickerKind.STICKER,
    val startMs: Long,
    val endMs: Long,
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1.0f,
    val trackLane: Int = 0,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val keyframes: List<LayerKeyframe> = emptyList(),
    val trackingTargetClipId: String? = null
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(MIN_DURATION_MS)

    fun baseTransform(): EvaluatedTransform = EvaluatedTransform(
        offsetXNorm = offsetXNorm,
        offsetYNorm = offsetYNorm,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity
    )

    companion object {
        const val MIN_DURATION_MS = 200L
    }
}

@Serializable
enum class ProxyState {
    NONE,
    GENERATING,
    READY,
    FAILED
}

/**
 * Auto-save & named version snapshot metadata (Screen 46).
 */
@Serializable
data class ProjectSnapshot(
    val id: String,
    val projectId: String,
    val label: String,
    val createdAtEpochMs: Long,
    val isAutoSave: Boolean,
    val projectJson: String
)

/**
 * Reusable `.vak` project template structure (Screen 44).
 */
@Serializable
data class VakProjectTemplate(
    val id: String,
    val name: String,
    val description: String,
    val createdAtEpochMs: Long,
    val aspectRatio: AspectRatio = AspectRatio.RATIO_9_16,
    val clipSlots: Int = 1,
    val serializedProjectJson: String
)
