package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Volume envelope keyframe inside an [AudioClip] (Screen 39).
 */
@Serializable
data class AudioVolumeKeyframe(
    val timeOffsetMs: Long,
    val volume: Float
)

/**
 * Voice changer / mastering presets (Screen 40).
 */
@Serializable
enum class VoiceEffectPreset(val displayName: String) {
    NONE("Original"),
    PODCAST("Podcast"),
    STUDIO("Studio"),
    RADIO("Radio"),
    DEEP("Deep"),
    CHIPMUNK("Chipmunk")
}

/**
 * Per-clip Audio DSP & FX chain (Screens 26, 40).
 */
@Serializable
data class AudioFxConfig(
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f), // 100Hz, 300Hz, 1kHz, 3kHz, 8kHz (-12..+12 dB)
    val reverbMix: Float = 0f,        // 0..1
    val echoMix: Float = 0f,          // 0..1
    val echoDelayMs: Long = 180L,
    val pitchSemitones: Float = 0f,   // -12..+12
    val voicePreset: VoiceEffectPreset = VoiceEffectPreset.NONE,
    val denoiseStrength: Float = 0f,  // 0..1
    val normalizeLufs: Boolean = false
) {
    fun isIdentity(): Boolean =
        eqBandsDb.all { it == 0f } &&
            reverbMix == 0f &&
            echoMix == 0f &&
            pitchSemitones == 0f &&
            voicePreset == VoiceEffectPreset.NONE &&
            denoiseStrength == 0f &&
            !normalizeLufs
}

/**
 * VAD-driven Audio Ducking config (Screen 39).
 */
@Serializable
data class AudioDuckingConfig(
    val enabled: Boolean = false,
    val strengthDb: Float = -12f,
    val attackMs: Long = 120L,
    val releaseMs: Long = 350L
)

/**
 * Detected or manually adjusted beat marker on the timeline (Screen 39).
 */
@Serializable
data class BeatMarker(
    val id: String,
    val timelineMs: Long,
    val isDownbeat: Boolean = false
)
