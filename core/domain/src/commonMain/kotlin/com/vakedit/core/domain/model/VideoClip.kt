package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Immutable video clip node inside [VideoProject.clips].
 */
@Serializable
data class VideoClip(
    val id: String,
    val sourceUri: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val timelineStartMs: Long = 0L,
    val lutFilter: LutFilter = LutFilter.NONE,
    val lutIntensity: Float = 1.0f,
    val speedCurve: List<SpeedPoint> = SpeedPoint.defaultCurve(),
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val opacity: Float = 1.0f,
    val keyframes: List<LayerKeyframe> = emptyList(),
    val isLocked: Boolean = false
) {
    init {
        require(id.isNotBlank()) { "VideoClip id must not be blank" }
        require(sourceUri.isNotBlank()) { "VideoClip sourceUri must not be blank" }
        require(sourceDurationMs >= MIN_CLIP_DURATION_MS) {
            "sourceDurationMs must be >= $MIN_CLIP_DURATION_MS ms, was $sourceDurationMs"
        }
        require(trimStartMs >= 0L) { "trimStartMs must be >= 0, was $trimStartMs" }
        require(trimEndMs <= sourceDurationMs) {
            "trimEndMs ($trimEndMs) must be <= sourceDurationMs ($sourceDurationMs)"
        }
        require((trimEndMs - trimStartMs) >= MIN_CLIP_DURATION_MS) {
            "Trimmed clip duration must be >= $MIN_CLIP_DURATION_MS ms, was ${trimEndMs - trimStartMs}"
        }
        require(timelineStartMs >= 0L) { "timelineStartMs must be >= 0, was $timelineStartMs" }
        require(lutIntensity in 0f..1f) { "lutIntensity must be in 0..1, was $lutIntensity" }
        require(volume in 0f..1f) { "volume must be in 0..1, was $volume" }
        require(speedCurve.isNotEmpty()) { "speedCurve must not be empty" }
        require(scale > 0f) { "scale must be > 0, was $scale" }
        require(opacity in 0f..1f) { "opacity must be in 0..1, was $opacity" }
    }

    /** Source-space trimmed duration in milliseconds before speed curve warping. */
    val sourceTrimmedDurationMs: Long
        get() = trimEndMs - trimStartMs

    fun baseTransform(): EvaluatedTransform = EvaluatedTransform(
        offsetXNorm = offsetXNorm,
        offsetYNorm = offsetYNorm,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity
    )

    companion object {
        const val MIN_CLIP_DURATION_MS = 200L
    }
}
