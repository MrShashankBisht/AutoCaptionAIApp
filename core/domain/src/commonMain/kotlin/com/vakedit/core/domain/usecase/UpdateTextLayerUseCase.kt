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
     * Splits a [TextLayer] at [splitAtMs] into two independent [TextLayer]s.
     */
    fun splitTextLayer(
        project: VideoProject,
        layerId: String,
        splitAtMs: Long,
        newLayerId: String = idGenerator(),
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val index = project.textLayers.indexOfFirst { it.id == layerId }
        if (index == -1) {
            return Result.failure(IllegalArgumentException("TextLayer '$layerId' not found"))
        }
        val layer = project.textLayers[index]
        if (layer.isLocked) {
            return Result.failure(IllegalStateException("Text layer is locked"))
        }
        val minPartMs = 100L
        if (splitAtMs < layer.startMs + minPartMs || splitAtMs > layer.endMs - minPartMs) {
            return Result.failure(
                IllegalArgumentException("Move playhead inside the text layer to split")
            )
        }

        val leftWords = layer.words.filter { it.startMs < splitAtMs }
        val rightWords = layer.words.filter { it.startMs >= splitAtMs }

        val (leftText, rightText) = if (leftWords.isNotEmpty() && rightWords.isNotEmpty()) {
            leftWords.joinToString(" ") { it.text } to rightWords.joinToString(" ") { it.text }
        } else {
            val tokens = layer.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.size >= 2) {
                val ratio = ((splitAtMs - layer.startMs).toFloat() / layer.durationMs.coerceAtLeast(1L))
                    .coerceIn(0.1f, 0.9f)
                val splitIdx = (tokens.size * ratio).toInt().coerceIn(1, tokens.lastIndex)
                tokens.take(splitIdx).joinToString(" ") to tokens.drop(splitIdx).joinToString(" ")
            } else {
                layer.text to layer.text
            }
        }

        val firstHalf = layer.copy(
            text = leftText.ifBlank { layer.text },
            endMs = splitAtMs,
            words = leftWords.map { w -> w.copy(endMs = w.endMs.coerceAtMost(splitAtMs).coerceAtLeast(w.startMs + 40L)) }
        )
        val secondHalf = layer.copy(
            id = newLayerId,
            text = rightText.ifBlank { layer.text },
            startMs = splitAtMs,
            words = rightWords
        )

        val nextLayers = project.textLayers.toMutableList()
        nextLayers[index] = firstHalf
        nextLayers.add(index + 1, secondHalf)
        return Result.success(
            project.copy(
                textLayers = nextLayers,
                updatedAtEpochMs = updatedAtEpochMs
            )
        )
    }

    /**
     * Merges multiple selected [TextLayer]s into a single independent [TextLayer].
     */
    fun mergeTextLayers(
        project: VideoProject,
        layerIds: Set<String>,
        mergedLayerId: String = idGenerator(),
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val targets = project.textLayers.filter { it.id in layerIds }.sortedBy { it.startMs }
        if (targets.size < 2) {
            return Result.failure(IllegalArgumentException("Select at least 2 text layers to merge"))
        }
        if (targets.any { it.isLocked }) {
            return Result.failure(IllegalStateException("Cannot merge locked text layers"))
        }

        val first = targets.first()
        val mergedStart = targets.minOf { it.startMs }
        val mergedEnd = targets.maxOf { it.endMs }.coerceAtLeast(mergedStart + TextLayer.MIN_DURATION_MS)
        val mergedText = targets.joinToString(" ") { it.text.trim() }.ifBlank { " " }
        val mergedWords = targets.flatMap { it.words }.sortedBy { it.startMs }
        val merged = first.copy(
            id = mergedLayerId,
            text = mergedText,
            startMs = mergedStart,
            endMs = mergedEnd,
            words = mergedWords
        )

        val firstIndex = project.textLayers.indexOfFirst { it.id in layerIds }.coerceAtLeast(0)
        val remaining = project.textLayers.filterNot { it.id in layerIds }.toMutableList()
        remaining.add(firstIndex.coerceAtMost(remaining.size), merged)

        return Result.success(
            project.copy(
                textLayers = remaining,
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
