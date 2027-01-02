package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject

/**
 * Splits the video clip under [playheadTimelineMs] into two sequential clips while
 * preserving LUT filter settings, audio levels, and sliced speed curves.
 *
 * Enforces [VideoClip.MIN_CLIP_DURATION_MS] (`200ms`) on both resulting halves.
 */
class SplitVideoClipUseCase(
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val idGenerator: () -> String = DefaultIdGenerator
) {
    operator fun invoke(
        project: VideoProject,
        playheadTimelineMs: Long,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val normalizedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        if (normalizedClips.isEmpty()) {
            return Result.failure(IllegalStateException("Cannot split: project has no clips"))
        }

        val targetIndex = normalizedClips.indexOfFirst { clip ->
            val endMs = clip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            playheadTimelineMs >= clip.timelineStartMs && playheadTimelineMs < endMs
        }

        if (targetIndex == -1) {
            return Result.failure(
                IllegalArgumentException("Playhead $playheadTimelineMs ms is outside any clip bounds")
            )
        }

        val target = normalizedClips[targetIndex]
        if (target.isLocked) {
            return Result.failure(IllegalStateException("Clip '${target.id}' is locked"))
        }
        val effectiveOffsetMs = playheadTimelineMs - target.timelineStartMs
        val sourceOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(target, effectiveOffsetMs)
        val splitSourceMs = target.trimStartMs + sourceOffsetMs

        val leftDuration = splitSourceMs - target.trimStartMs
        val rightDuration = target.trimEndMs - splitSourceMs

        if (leftDuration < VideoClip.MIN_CLIP_DURATION_MS || rightDuration < VideoClip.MIN_CLIP_DURATION_MS) {
            return Result.failure(
                IllegalArgumentException(
                    "Split would produce a clip shorter than ${VideoClip.MIN_CLIP_DURATION_MS}ms " +
                        "(left=${leftDuration}ms, right=${rightDuration}ms)"
                )
            )
        }

        val splitRatio = sourceOffsetMs.toFloat() / target.sourceTrimmedDurationMs.toFloat()
        val (leftCurve, rightCurve) = evaluateSpeedCurve.sliceCurve(target.speedCurve, splitRatio)

        val leftClip = target.copy(
            trimEndMs = splitSourceMs,
            speedCurve = leftCurve,
            transitionOut = ClipTransition()
        )
        val rightClip = target.copy(
            id = idGenerator(),
            trimStartMs = splitSourceMs,
            speedCurve = rightCurve
        )

        val updatedClips = buildList(normalizedClips.size + 1) {
            normalizedClips.forEachIndexed { index, clip ->
                if (index == targetIndex) {
                    add(leftClip)
                    add(rightClip)
                } else {
                    add(clip)
                }
            }
        }.let(evaluateSpeedCurve::recalculateTimelineOffsets)

        return Result.success(
            project.copy(
                clips = updatedClips,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    private object DefaultIdGenerator : () -> String {
        private var counter = 0L
        override fun invoke(): String {
            counter += 1L
            return "clip_split_$counter"
        }
    }
}
