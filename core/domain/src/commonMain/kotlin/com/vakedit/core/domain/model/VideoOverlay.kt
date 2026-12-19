package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Independent picture-in-picture / video overlay track layered above the primary video timeline.
 * Each overlay carries its own visual framing, LUT color grade, audio settings, and keyframe animation.
 */
@Serializable
data class VideoOverlay(
    val id: String,
    val sourceUri: String,
    val title: String = "Overlay",
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val timelineStartMs: Long = 0L,
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 0.45f,
    val rotationDeg: Float = 0.0f,
    val opacity: Float = 1.0f,
    val cornerRadiusNorm: Float = 0.06f,
    val lutFilter: LutFilter = LutFilter.NONE,
    val lutIntensity: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val zIndex: Int = 0,
    val trackLane: Int = 0,
    val speedCurve: List<SpeedPoint> = SpeedPoint.defaultCurve(),
    val keyframes: List<LayerKeyframe> = emptyList(),
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val blendMode: BlendMode = BlendMode.NORMAL,
    val mask: LayerMask = LayerMask(),
    val colorGrade: ProColorGrade = ProColorGrade(),
    val effects: List<VideoEffectInstance> = emptyList(),
    val chromaKey: ChromaKeyConfig = ChromaKeyConfig()
) {
    init {
        require(id.isNotBlank()) { "VideoOverlay id must not be blank" }
        require(sourceUri.isNotBlank()) { "VideoOverlay sourceUri must not be blank" }
        require(sourceDurationMs >= MIN_DURATION_MS) {
            "sourceDurationMs must be >= $MIN_DURATION_MS ms, was $sourceDurationMs"
        }
        require(trimStartMs >= 0L) { "trimStartMs must be >= 0, was $trimStartMs" }
        require(trimEndMs <= sourceDurationMs) {
            "trimEndMs ($trimEndMs) must be <= sourceDurationMs ($sourceDurationMs)"
        }
        require((trimEndMs - trimStartMs) >= MIN_DURATION_MS) {
            "Trimmed overlay duration must be >= $MIN_DURATION_MS ms, was ${trimEndMs - trimStartMs}"
        }
        require(timelineStartMs >= 0L) { "timelineStartMs must be >= 0, was $timelineStartMs" }
        require(scale in MIN_SCALE..MAX_SCALE) { "scale must be in $MIN_SCALE..$MAX_SCALE, was $scale" }
        require(opacity in 0f..1f) { "opacity must be in 0..1, was $opacity" }
        require(cornerRadiusNorm in 0f..0.5f) {
            "cornerRadiusNorm must be in 0..0.5, was $cornerRadiusNorm"
        }
        require(lutIntensity in 0f..1f) { "lutIntensity must be in 0..1, was $lutIntensity" }
        require(volume in 0f..1f) { "volume must be in 0..1, was $volume" }
        require(fadeInMs >= 0L) { "fadeInMs must be >= 0, was $fadeInMs" }
        require(fadeOutMs >= 0L) { "fadeOutMs must be >= 0, was $fadeOutMs" }
        require(speedCurve.isNotEmpty()) { "speedCurve must not be empty" }
    }

    val trimmedDurationMs: Long
        get() = trimEndMs - trimStartMs

    val timelineEndMs: Long
        get() = timelineStartMs + trimmedDurationMs

    fun baseTransform(): EvaluatedTransform = EvaluatedTransform(
        offsetXNorm = offsetXNorm,
        offsetYNorm = offsetYNorm,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity
    )

    companion object {
        const val MIN_DURATION_MS = 200L
        const val MIN_SCALE = 0.15f
        const val MAX_SCALE = 2.5f
    }
}
