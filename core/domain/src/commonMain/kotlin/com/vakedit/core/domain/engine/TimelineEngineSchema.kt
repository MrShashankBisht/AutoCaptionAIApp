package com.vakedit.core.domain.engine

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.LayerKeyframe
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TranscriptionSegmentItem
import com.vakedit.core.domain.model.VideoOverlay
import kotlinx.serialization.Serializable

/**
 * How an incoming [EngineTimelineResponse] merges with an existing [com.vakedit.core.domain.model.VideoProject].
 */
@Serializable
enum class EngineApplyMode {
    /** Appends/updates engine items while preserving existing timeline items. */
    MERGE,
    /** Replaces existing text layers with the engine response's captions/textLayers. */
    REPLACE_TEXT,
    /** Replaces text layers, overlays, and audio tracks with the engine response. */
    REPLACE_ALL_OVERLAYS
}

/**
 * Canonical JSON contract for driving the video editor timeline from an external
 * or server-side engine (e.g., audio-to-captions AI, template engine, or automation pipeline).
 *
 * A server can return either:
 * - Compact [captions] with [EngineTextStyle] / [TextStylePreset] / [KeyframeAnimationPreset], or
 * - Full [TextLayer], [VideoOverlay], and [AudioClip] definitions.
 */
@Serializable
data class EngineTimelineResponse(
    val schemaVersion: Int = 1,
    val projectTitle: String? = null,
    val aspectRatio: AspectRatio? = null,
    val cropMode: CropMode? = null,
    val captions: List<EngineTextCaption> = emptyList(),
    val textLayers: List<TextLayer> = emptyList(),
    val videoOverlays: List<VideoOverlay> = emptyList(),
    val audioClips: List<AudioClip> = emptyList(),
    val clipDirectives: List<EngineClipDirective> = emptyList(),
    val segments: List<TranscriptionSegmentItem> = emptyList()
)

@Serializable
data class EngineTextCaption(
    val id: String? = null,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val stylePreset: TextStylePreset? = null,
    val style: EngineTextStyle? = null,
    val animationPreset: KeyframeAnimationPreset? = null,
    val keyframes: List<LayerKeyframe> = emptyList(),
    val isLocked: Boolean = false
)

@Serializable
data class EngineTextStyle(
    val fontId: String? = null,
    val fontSizeSp: Float? = null,
    val letterSpacingEm: Float? = null,
    val lineHeightMultiplier: Float? = null,
    val alignment: TextAlignment? = null,
    val textColorHex: String? = null,
    val textColorArgb: Long? = null,
    val borderColorHex: String? = null,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean? = null,
    val opacity: Float? = null,
    val offsetXNorm: Float? = null,
    val offsetYNorm: Float? = null,
    val scale: Float? = null,
    val rotationDeg: Float? = null,
    val trackLane: Int? = null
)

@Serializable
data class EngineClipDirective(
    val clipId: String? = null,
    val clipIndex: Int? = null,
    val lutFilter: LutFilter? = null,
    val lutIntensity: Float? = null,
    val volume: Float? = null,
    val isMuted: Boolean? = null,
    val speedCurve: List<SpeedPoint>? = null,
    val isLocked: Boolean? = null
)
