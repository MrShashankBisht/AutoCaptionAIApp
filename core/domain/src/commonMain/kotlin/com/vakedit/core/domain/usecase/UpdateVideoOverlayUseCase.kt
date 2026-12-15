package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject

/**
 * Pure domain mutations for managing multiple [VideoOverlay] layers on [VideoProject.videoOverlays].
 */
class UpdateVideoOverlayUseCase(
    private val idGenerator: () -> String = DefaultIdGenerator
) {
    fun addOverlay(
        project: VideoProject,
        overlay: VideoOverlay,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): VideoProject {
        val nextZ = (project.videoOverlays.maxOfOrNull { it.zIndex } ?: -1) + 1
        val normalized = overlay.copy(zIndex = maxOf(overlay.zIndex, nextZ))
        return project.copy(
            videoOverlays = project.videoOverlays + normalized,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }

    fun updateOverlay(
        project: VideoProject,
        overlayId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs,
        transform: (VideoOverlay) -> VideoOverlay
    ): Result<VideoProject> {
        val index = project.videoOverlays.indexOfFirst { it.id == overlayId }
        if (index == -1) {
            return Result.failure(IllegalArgumentException("VideoOverlay '$overlayId' not found"))
        }
        val updated = project.videoOverlays.mapIndexed { i, overlay ->
            if (i == index) transform(overlay) else overlay
        }
        return Result.success(
            project.copy(
                videoOverlays = updated,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun duplicateOverlay(
        project: VideoProject,
        overlayId: String,
        newOverlayId: String = idGenerator(),
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val original = project.videoOverlays.firstOrNull { it.id == overlayId }
            ?: return Result.failure(IllegalArgumentException("VideoOverlay '$overlayId' not found"))
        val nextZ = (project.videoOverlays.maxOfOrNull { it.zIndex } ?: 0) + 1
        val copy = original.copy(
            id = newOverlayId,
            title = "${original.title} Copy",
            offsetXNorm = (original.offsetXNorm + 0.05f).coerceIn(0.05f, 0.95f),
            offsetYNorm = (original.offsetYNorm + 0.05f).coerceIn(0.05f, 0.95f),
            zIndex = nextZ
        )
        return Result.success(
            project.copy(
                videoOverlays = project.videoOverlays + copy,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun deleteOverlay(
        project: VideoProject,
        overlayId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        if (project.videoOverlays.none { it.id == overlayId }) {
            return Result.failure(IllegalArgumentException("VideoOverlay '$overlayId' not found"))
        }
        return Result.success(
            project.copy(
                videoOverlays = project.videoOverlays.filterNot { it.id == overlayId },
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun trimOverlay(
        project: VideoProject,
        overlayId: String,
        newTrimStartMs: Long?,
        newTrimEndMs: Long?,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> = updateOverlay(project, overlayId, updatedAtEpochMs) { overlay ->
        if (overlay.isLocked) return@updateOverlay overlay
        val rawStart = (newTrimStartMs ?: overlay.trimStartMs)
            .coerceIn(0L, (newTrimEndMs ?: overlay.trimEndMs) - VideoOverlay.MIN_DURATION_MS)
        // Prevent leading-edge trim from pushing timelineStartMs below 0ms
        val minAllowedStart = (overlay.trimStartMs - overlay.timelineStartMs).coerceAtLeast(0L)
        val start = rawStart.coerceAtLeast(minAllowedStart)
        val end = (newTrimEndMs ?: overlay.trimEndMs)
            .coerceIn(start + VideoOverlay.MIN_DURATION_MS, overlay.sourceDurationMs)
        val deltaStart = start - overlay.trimStartMs
        val nextTimelineStart = if (newTrimStartMs != null) {
            (overlay.timelineStartMs + deltaStart).coerceAtLeast(0L)
        } else {
            overlay.timelineStartMs
        }
        overlay.copy(
            trimStartMs = start,
            trimEndMs = end,
            timelineStartMs = nextTimelineStart
        )
    }

    fun bringToFront(
        project: VideoProject,
        overlayId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val maxZ = project.videoOverlays.maxOfOrNull { it.zIndex } ?: 0
        return updateOverlay(project, overlayId, updatedAtEpochMs) { it.copy(zIndex = maxZ + 1) }
    }

    fun sendToBack(
        project: VideoProject,
        overlayId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val minZ = project.videoOverlays.minOfOrNull { it.zIndex } ?: 0
        return updateOverlay(project, overlayId, updatedAtEpochMs) { it.copy(zIndex = minZ - 1) }
    }

    private object DefaultIdGenerator : () -> String {
        private var counter = 0L
        override fun invoke(): String {
            counter += 1L
            return "overlay_copy_$counter"
        }
    }
}
