package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoProject
import kotlin.math.abs

/**
 * Result of magnetic center-snapping evaluation for [TextLayer] drag gestures.
 */
data class CenterSnapResult(
    val offsetXNorm: Float,
    val offsetYNorm: Float,
    val snappedHorizontalCenter: Boolean,
    val snappedVerticalCenter: Boolean
)

/**
 * Pure domain mutations and magnetic snapping math for [VideoProject.textLayers].
 */
class UpdateTextLayerUseCase(
    private val idGenerator: () -> String = DefaultIdGenerator
) {
    fun addTextLayer(
        project: VideoProject,
        layer: TextLayer,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): VideoProject = project.copy(
        textLayers = project.textLayers + layer,
        updatedAtEpochMs = updatedAtEpochMs
    )

    fun updateTextLayer(
        project: VideoProject,
        layerId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs,
        transform: (TextLayer) -> TextLayer
    ): Result<VideoProject> {
        val index = project.textLayers.indexOfFirst { it.id == layerId }
        if (index == -1) {
            return Result.failure(IllegalArgumentException("TextLayer '$layerId' not found"))
        }
        val updatedLayers = project.textLayers.mapIndexed { i, layer ->
            if (i == index) transform(layer) else layer
        }
        return Result.success(
            project.copy(
                textLayers = updatedLayers,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun duplicateTextLayer(
        project: VideoProject,
        layerId: String,
        newLayerId: String = idGenerator(),
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val original = project.textLayers.firstOrNull { it.id == layerId }
            ?: return Result.failure(IllegalArgumentException("TextLayer '$layerId' not found"))
        val copy = original.copy(
            id = newLayerId,
            offsetXNorm = (original.offsetXNorm + DUPLICATE_OFFSET_NORM).coerceIn(0.05f, 0.95f),
            offsetYNorm = (original.offsetYNorm + DUPLICATE_OFFSET_NORM).coerceIn(0.05f, 0.95f)
        )
        return Result.success(
            project.copy(
                textLayers = project.textLayers + copy,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    fun deleteTextLayer(
        project: VideoProject,
        layerId: String,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        if (project.textLayers.none { it.id == layerId }) {
            return Result.failure(IllegalArgumentException("TextLayer '$layerId' not found"))
        }
        return Result.success(
            project.copy(
                textLayers = project.textLayers.filterNot { it.id == layerId },
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    /**
     * Evaluates magnetic center snapping (`0.5f`) when normalized drag offsets fall within [thresholdNorm].
     */
    fun snapToCenter(
        offsetXNorm: Float,
        offsetYNorm: Float,
        thresholdNorm: Float = DEFAULT_SNAP_THRESHOLD_NORM
    ): CenterSnapResult {
        val snapX = abs(offsetXNorm - 0.5f) <= thresholdNorm
        val snapY = abs(offsetYNorm - 0.5f) <= thresholdNorm
        return CenterSnapResult(
            offsetXNorm = if (snapX) 0.5f else offsetXNorm,
            offsetYNorm = if (snapY) 0.5f else offsetYNorm,
            snappedHorizontalCenter = snapX,
            snappedVerticalCenter = snapY
        )
    }

    private object DefaultIdGenerator : () -> String {
        private var counter = 0L
        override fun invoke(): String {
            counter += 1L
            return "text_copy_$counter"
        }
    }

    companion object {
        const val DEFAULT_SNAP_THRESHOLD_NORM = 0.025f
        private const val DUPLICATE_OFFSET_NORM = 0.04f
    }
}
