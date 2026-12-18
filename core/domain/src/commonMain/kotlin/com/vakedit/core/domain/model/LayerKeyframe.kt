package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Interpolation curve applied between a keyframe and its successor.
 */
@Serializable
enum class KeyframeEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In Out"),
    SPRING("Bounce")
}

/**
 * Target layer category that can hold [LayerKeyframe] animation tracks.
 */
@Serializable
enum class KeyframeTargetType(val label: String) {
    TEXT("Text"),
    VIDEO_OVERLAY("Overlay"),
    MAIN_CLIP("Clip")
}

/**
 * Snapshot keyframe storing animated transform and opacity properties at [timeOffsetMs]
 * relative to the owning layer/clip start time.
 */
@Serializable
data class LayerKeyframe(
    val id: String,
    val timeOffsetMs: Long,
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val opacity: Float = 1.0f,
    val easing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT
) {
    init {
        require(id.isNotBlank()) { "LayerKeyframe id must not be blank" }
        require(timeOffsetMs >= 0L) { "timeOffsetMs must be >= 0, was $timeOffsetMs" }
        require(scale > 0f) { "scale must be > 0, was $scale" }
        require(opacity in 0f..1f) { "opacity must be in 0..1, was $opacity" }
    }
}

/**
 * Evaluated transform state at a specific playback timestamp.
 */
@Serializable
data class EvaluatedTransform(
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val opacity: Float = 1.0f
)

/**
 * Built-in 1-tap keyframe animation presets applicable to text layers, video overlays, or clips.
 */
@Serializable
enum class KeyframeAnimationPreset(val displayName: String) {
    NONE("None"),
    FADE_IN("Fade In"),
    POP_IN("Pop In"),
    SLIDE_UP("Slide Up"),
    SLIDE_LEFT("Slide Left"),
    ZOOM_PULSE("Zoom Pulse"),
    SPIN_IN("Spin In")
}
