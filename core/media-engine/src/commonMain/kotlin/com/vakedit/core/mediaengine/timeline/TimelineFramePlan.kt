package com.vakedit.core.mediaengine.timeline

import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase

/**
 * Immutable description of the media that should be visible or audible at one timeline position.
 *
 * This class contains no Android, Media3, Compose, or codec types. Platform engines can translate
 * the plan into decoder and renderer commands without making the editor depend on those details.
 */
data class TimelineFramePlan(
    val positionMs: Long,
    val primaryVideo: ActiveVideoClip?,
    val videoOverlays: List<ActiveVideoOverlay>,
    val audioClips: List<ActiveAudioClip>,
    val textLayers: List<ActiveTextLayer> = emptyList(),
    val stickerLayers: List<ActiveStickerLayer> = emptyList(),
    val cropMode: CropMode = CropMode.CROP
)

data class ActiveVideoClip(
    val clip: VideoClip,
    val sourcePositionMs: Long,
    val timelineOffsetMs: Long,
    val transitionProgress: Float = 0f
)

data class ActiveVideoOverlay(
    val overlay: VideoOverlay,
    val sourcePositionMs: Long,
    val timelineOffsetMs: Long,
    val effectiveDurationMs: Long
)

data class ActiveAudioClip(
    val clip: AudioClip,
    val sourcePositionMs: Long,
    val timelineOffsetMs: Long
)

data class ActiveTextLayer(
    val layer: TextLayer,
    val timeOffsetMs: Long
)

data class ActiveStickerLayer(
    val layer: StickerLayer,
    val timeOffsetMs: Long
)

/**
 * Resolves a project timeline position into active media layers and source timestamps.
 *
 * The scheduler is deliberately pure: it does not open files, create decoders, or control playback.
 * Video speed curves are evaluated using the same domain use case as the existing player.
 */
class TimelineScheduler(
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) {
    fun evaluate(project: VideoProject, positionMs: Long): TimelineFramePlan {
        val position = positionMs.coerceAtLeast(0L)
        val clips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)

        val primary = clips.firstNotNullOfOrNull { clip ->
            val duration = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            val offset = position - clip.timelineStartMs
            if (!clip.isHidden && offset >= 0L && offset < duration) {
                val transitionDurationMs = if (clip.transitionOut.type == TransitionType.NONE) {
                    0L
                } else {
                    clip.transitionOut.durationMs.coerceIn(0L, duration)
                }
                val transitionProgress = if (
                    transitionDurationMs > 0L && offset >= duration - transitionDurationMs
                ) {
                    ((offset - (duration - transitionDurationMs)).toFloat() /
                        transitionDurationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                ActiveVideoClip(
                    clip = clip,
                    sourcePositionMs = clip.trimStartMs +
                        evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(clip, offset),
                    timelineOffsetMs = offset,
                    transitionProgress = transitionProgress
                )
            } else {
                null
            }
        }

        val overlays = project.videoOverlays.mapNotNull { overlay ->
            val duration = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
            val offset = position - overlay.timelineStartMs
            if (!overlay.isHidden && offset >= 0L && offset < duration) {
                ActiveVideoOverlay(
                    overlay = overlay,
                    sourcePositionMs = overlay.trimStartMs +
                        evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(overlay, offset),
                    timelineOffsetMs = offset,
                    effectiveDurationMs = duration
                )
            } else {
                null
            }
        }.sortedBy { it.overlay.zIndex }

        val audio = project.audioClips.mapNotNull { clip ->
            val offset = position - clip.startMs
            if (!clip.isHidden && offset >= 0L && position < clip.endMs) {
                ActiveAudioClip(
                    clip = clip,
                    sourcePositionMs = (clip.sourceStartMs + offset)
                        .coerceAtMost(clip.sourceDurationMs),
                    timelineOffsetMs = offset
                )
            } else {
                null
            }
        }.sortedBy { it.clip.trackLane }

        val textLayers = project.textLayers.mapNotNull { layer ->
            val offset = position - layer.startMs
            if (!layer.isHidden && offset >= 0L && position < layer.endMs) {
                ActiveTextLayer(layer = layer, timeOffsetMs = offset)
            } else {
                null
            }
        }.sortedBy { it.layer.trackLane }

        val stickerLayers = project.stickerLayers.mapNotNull { layer ->
            val offset = position - layer.startMs
            if (offset >= 0L && position < layer.endMs) {
                ActiveStickerLayer(layer = layer, timeOffsetMs = offset)
            } else {
                null
            }
        }

        return TimelineFramePlan(
            positionMs = position,
            primaryVideo = primary,
            videoOverlays = overlays,
            audioClips = audio,
            textLayers = textLayers,
            stickerLayers = stickerLayers,
            cropMode = project.cropMode
        )
    }
}
