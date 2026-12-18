package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.VideoProject

/**
 * Reorders, duplicates, or deletes clips in [VideoProject.clips] and keeps downstream
 * `timelineStartMs` offsets synchronized.
 */
class ReorderClipsUseCase(
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val idGenerator: () -> String = DefaultIdGenerator
) {
    fun reorder(
        project: VideoProject,
        fromIndex: Int,
        toIndex: Int,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        if (fromIndex !in project.clips.indices || toIndex !in project.clips.indices) {
            return Result.failure(
                IndexOutOfBoundsException(
                    "Invalid clip indices fromIndex=$fromIndex, toIndex=$toIndex for size=${project.clips.size}"
                )
            )
        }
        if (fromIndex == toIndex) {
            val synced = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
            return Result.success(project.copy(clips = synced, updatedAtEpochMs = updatedAtEpochMs))
        }

        val mutable = project.clips.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)

        return Result.success(
            project.copy(
                clips = evaluateSpeedCurve.recalculateTimelineOffsets(mutable),
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun duplicateClip(
        project: VideoProject,
        clipId: String,
        newClipId: String = idGenerator(),
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val index = project.clips.indexOfFirst { it.id == clipId }
        if (index == -1) {
            return Result.failure(IllegalArgumentException("Clip '$clipId' not found"))
        }
        val original = project.clips[index]
        val duplicated = original.copy(id = newClipId)
        val updated = project.clips.toMutableList().apply { add(index + 1, duplicated) }

        return Result.success(
            project.copy(
                clips = evaluateSpeedCurve.recalculateTimelineOffsets(updated),
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun deleteClip(
        project: VideoProject,
        clipId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val target = project.clips.firstOrNull { it.id == clipId }
            ?: return Result.failure(IllegalArgumentException("Clip '$clipId' not found"))
        if (target.isLocked) {
            return Result.failure(IllegalStateException("Clip '$clipId' is locked"))
        }
        if (project.clips.size <= 1) {
            return Result.failure(IllegalStateException("Cannot delete the last remaining clip"))
        }
        val updated = project.clips
            .filterNot { it.id == clipId }
            .let(evaluateSpeedCurve::recalculateTimelineOffsets)

        return Result.success(
            project.copy(
                clips = updated,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    private object DefaultIdGenerator : () -> String {
        private var counter = 0L
        override fun invoke(): String {
            counter += 1L
            return "clip_copy_$counter"
        }
    }
}
