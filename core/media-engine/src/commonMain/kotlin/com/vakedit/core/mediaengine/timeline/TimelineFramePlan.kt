package com.vakedit.core.mediaengine.timeline

import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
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
    val cropMode: CropMode = CropMode.CROP,
    val transitionIncomingVideo: ActiveVideoClip? = null,
    val activeTransition: ClipTransition? = null,
    val transitionProgress: Float = 0f,
    val easedTransitionProgress: Float = 0f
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
 * Resolves a project timeline position into active media layers, source timestamps, and
 * outgoing-to-incoming transition pairs.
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
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(clips, evaluateSpeedCurve)
        val activeWindow = TransitionTimelineMath.findActiveWindow(transitionWindows, position)

        val primary: ActiveVideoClip?
        val incoming: ActiveVideoClip?
        val activeTransition: ClipTransition?
        val rawTransitionProgress: Float
        val easedTransitionProgress: Float

        if (activeWindow != null) {
            rawTransitionProgress = activeWindow.rawProgressAt(position)
            easedTransitionProgress = activeWindow.transition.easedProgress(rawTransitionProgress)
            activeTransition = activeWindow.transition

            val left = activeWindow.leftClip
            val leftEffOffset = if (position >= activeWindow.cutPositionMs) {
                (activeWindow.leftDurationMs - 1L).coerceAtLeast(0L)
            } else {
                (position - left.timelineStartMs).coerceIn(0L, (activeWindow.leftDurationMs - 1L).coerceAtLeast(0L))
            }
            primary = ActiveVideoClip(
                clip = left,
                sourcePositionMs = left.trimStartMs +
                    evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(left, leftEffOffset),
                timelineOffsetMs = leftEffOffset,
                transitionProgress = rawTransitionProgress
            )

            val right = activeWindow.rightClip
            val rightEffOffset = if (position < activeWindow.cutPositionMs) {
                0L
            } else {
                (position - right.timelineStartMs).coerceIn(0L, (activeWindow.rightDurationMs - 1L).coerceAtLeast(0L))
            }
            incoming = ActiveVideoClip(
                clip = right,
                sourcePositionMs = right.trimStartMs +
                    evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(right, rightEffOffset),
                timelineOffsetMs = rightEffOffset,
                transitionProgress = rawTransitionProgress
            )
        } else {
            incoming = null
            val lastVisibleIdx = clips.indexOfLast { !it.isHidden }
            var foundPrimary: ActiveVideoClip? = null
            var foundTransition: ClipTransition? = null
            var foundRawProgress = 0f
            var foundEasedProgress = 0f

            for (index in clips.indices) {
                val clip = clips[index]
                val duration = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val offset = position - clip.timelineStartMs
                if (!clip.isHidden && offset >= 0L && offset < duration) {
                    val isTrailingFadeOut = index == lastVisibleIdx && clip.transitionOut.type != TransitionType.NONE
                    val transitionDurationMs = if (isTrailingFadeOut) {
                        clip.transitionOut.durationMs.coerceIn(0L, duration)
                    } else {
                        0L
                    }
                    val progress = if (
                        transitionDurationMs > 0L && offset >= duration - transitionDurationMs
                    ) {
                        ((offset - (duration - transitionDurationMs)).toFloat() /
                            transitionDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    foundPrimary = ActiveVideoClip(
                        clip = clip,
                        sourcePositionMs = clip.trimStartMs +
                            evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(clip, offset),
                        timelineOffsetMs = offset,
                        transitionProgress = progress
                    )
                    if (progress > 0f) {
                        foundTransition = clip.transitionOut
                        foundRawProgress = progress
                        foundEasedProgress = clip.transitionOut.easedProgress(progress)
                    }
                    break
                }
            }

            primary = foundPrimary
            activeTransition = foundTransition
            rawTransitionProgress = foundRawProgress
            easedTransitionProgress = foundEasedProgress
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
            if (!layer.isHidden && offset >= 0L && position < layer.endMs) {
                ActiveStickerLayer(layer = layer, timeOffsetMs = offset)
            } else {
                null
            }
        }.sortedBy { it.layer.trackLane }

        return TimelineFramePlan(
            positionMs = position,
            primaryVideo = primary,
            videoOverlays = overlays,
            audioClips = audio,
            textLayers = textLayers,
            stickerLayers = stickerLayers,
            cropMode = project.cropMode,
            transitionIncomingVideo = incoming,
            activeTransition = activeTransition,
            transitionProgress = rawTransitionProgress,
            easedTransitionProgress = easedTransitionProgress
        )
    }
}
