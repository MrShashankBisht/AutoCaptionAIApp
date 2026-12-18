package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject

/**
 * Trims a clip's `trimStartMs` and/or `trimEndMs`, clamping to `[0, sourceDurationMs]`
 * and enforcing a minimum trimmed duration of `200ms` ([VideoClip.MIN_CLIP_DURATION_MS]).
 * Automatically recalculates downstream `timelineStartMs` offsets for all subsequent clips.
 */
class TrimVideoClipUseCase(
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) {
    operator fun invoke(
        project: VideoProject,
        clipId: String,
        newTrimStartMs: Long? = null,
        newTrimEndMs: Long? = null,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val clipIndex = project.clips.indexOfFirst { it.id == clipId }
        if (clipIndex == -1) {
            return Result.failure(IllegalArgumentException("Clip '$clipId' not found"))
        }

        val clip = project.clips[clipIndex]
        if (clip.isLocked) {
            return Result.failure(IllegalStateException("Clip '${clip.id}' is locked"))
        }
        val minDuration = VideoClip.MIN_CLIP_DURATION_MS

        val (clampedStart, clampedEnd) = when {
            newTrimStartMs != null && newTrimEndMs != null -> {
                val start = newTrimStartMs.coerceIn(0L, clip.sourceDurationMs - minDuration)
                val end = newTrimEndMs.coerceIn(start + minDuration, clip.sourceDurationMs)
                start to end
            }
            newTrimStartMs != null -> {
                val end = clip.trimEndMs
                val start = newTrimStartMs.coerceIn(0L, end - minDuration)
                start to end
            }
            newTrimEndMs != null -> {
                val start = clip.trimStartMs
                val end = newTrimEndMs.coerceIn(start + minDuration, clip.sourceDurationMs)
                start to end
            }
            else -> clip.trimStartMs to clip.trimEndMs
        }

        val updatedClips = project.clips
            .mapIndexed { index, item ->
                if (index == clipIndex) {
                    item.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
                } else {
                    item
                }
            }
            .let(evaluateSpeedCurve::recalculateTimelineOffsets)

        return Result.success(
            project.copy(
                clips = updatedClips,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }
}
