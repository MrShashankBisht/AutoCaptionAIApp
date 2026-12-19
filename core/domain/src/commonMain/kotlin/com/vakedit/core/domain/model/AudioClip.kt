package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Bundled offline audio / SFX categories (Figma Frame 11).
 */
@Serializable
enum class AudioCategory(val label: String) {
    MOOD("Mood"),
    HARMONY("Harmony"),
    TRAVEL("Travel"),
    SFX("Effect"),
    DEVICE("Device"),
    EXTRACTED("Extracted")
}

/**
 * Immutable audio or sound-effect clip placed on the timeline audio track.
 */
@Serializable
data class AudioClip(
    val id: String,
    val assetPath: String,
    val title: String,
    val category: AudioCategory = AudioCategory.MOOD,
    val startMs: Long,
    val endMs: Long,
    val sourceDurationMs: Long = (endMs - startMs).coerceAtLeast(MIN_DURATION_MS),
    val sourceStartMs: Long = 0L,
    val volume: Float = 0.8f,
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val isSfx: Boolean = false,
    val trackLane: Int = 0,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val fxConfig: AudioFxConfig = AudioFxConfig(),
    val volumeKeyframes: List<AudioVolumeKeyframe> = emptyList(),
    val isVoiceover: Boolean = false,
    val duckingTarget: Boolean = true
) {
    init {
        require(id.isNotBlank()) { "AudioClip id must not be blank" }
        require(assetPath.isNotBlank()) { "assetPath must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(startMs >= 0L) { "startMs must be >= 0, was $startMs" }
        require(endMs > startMs) { "endMs ($endMs) must be > startMs ($startMs)" }
        require(sourceDurationMs >= MIN_DURATION_MS) {
            "sourceDurationMs must be >= $MIN_DURATION_MS, was $sourceDurationMs"
        }
        require(sourceStartMs >= 0L) { "sourceStartMs must be >= 0, was $sourceStartMs" }
        require(volume in 0f..1f) { "volume must be in 0..1, was $volume" }
        require(fadeInMs >= 0L) { "fadeInMs must be >= 0, was $fadeInMs" }
        require(fadeOutMs >= 0L) { "fadeOutMs must be >= 0, was $fadeOutMs" }
    }

    val durationMs: Long
        get() = endMs - startMs

    companion object {
        const val MIN_DURATION_MS = 200L
    }
}
