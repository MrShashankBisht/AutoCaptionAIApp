package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeEasing
import com.vakedit.core.domain.model.LayerKeyframe
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Kotlin keyframe interpolation, mutation, and animation preset generator
 * shared across preview canvases and hardware video exporters.
 */
class EvaluateKeyframesUseCase {

    /**
     * Evaluates the animated transform at [timeOffsetMs] (relative to layer start)
     * across [keyframes], falling back to [fallback] when no keyframes exist.
     */
    fun evaluate(
        keyframes: List<LayerKeyframe>,
        timeOffsetMs: Long,
        fallback: EvaluatedTransform
    ): EvaluatedTransform {
        if (keyframes.isEmpty()) return fallback
        val sorted = keyframes.sortedBy { it.timeOffsetMs }
        if (sorted.size == 1 || timeOffsetMs <= sorted.first().timeOffsetMs) {
            return sorted.first().toEvaluatedTransform()
        }
        if (timeOffsetMs >= sorted.last().timeOffsetMs) {
            return sorted.last().toEvaluatedTransform()
        }

        for (i in 0 until sorted.lastIndex) {
            val left = sorted[i]
            val right = sorted[i + 1]
            if (timeOffsetMs <= right.timeOffsetMs) {
                val span = (right.timeOffsetMs - left.timeOffsetMs).toFloat()
                if (span <= 0.5f) return right.toEvaluatedTransform()
                val rawT = ((timeOffsetMs - left.timeOffsetMs).toFloat() / span).coerceIn(0f, 1f)
                val eased = applyEasing(rawT, left.easing)

                val x = lerp(left.offsetXNorm, right.offsetXNorm, eased)
                val y = lerp(left.offsetYNorm, right.offsetYNorm, eased)
                val scale = lerp(left.scale, right.scale, eased).coerceAtLeast(0.05f)
                val rotation = lerpAngleDeg(left.rotationDeg, right.rotationDeg, eased)
                val opacity = lerp(left.opacity, right.opacity, eased).coerceIn(0f, 1f)

                return EvaluatedTransform(
                    offsetXNorm = x,
                    offsetYNorm = y,
                    scale = scale,
                    rotationDeg = rotation,
                    opacity = opacity
                )
            }
        }
        return sorted.last().toEvaluatedTransform()
    }

    /**
     * Inserts a new keyframe or updates an existing keyframe within [snapThresholdMs] of [timeOffsetMs].
     */
    fun upsertKeyframe(
        keyframes: List<LayerKeyframe>,
        timeOffsetMs: Long,
        transform: EvaluatedTransform,
        easing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT,
        id: String,
        snapThresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): List<LayerKeyframe> {
        val safeOffset = timeOffsetMs.coerceAtLeast(0L)
        val existingIdx = keyframes.indexOfFirst { abs(it.timeOffsetMs - safeOffset) <= snapThresholdMs }
        val updatedPoint = LayerKeyframe(
            id = if (existingIdx >= 0) keyframes[existingIdx].id else id,
            timeOffsetMs = if (existingIdx >= 0) keyframes[existingIdx].timeOffsetMs else safeOffset,
            offsetXNorm = transform.offsetXNorm,
            offsetYNorm = transform.offsetYNorm,
            scale = transform.scale.coerceAtLeast(0.05f),
            rotationDeg = transform.rotationDeg,
            opacity = transform.opacity.coerceIn(0f, 1f),
            easing = easing
        )
        val next = if (existingIdx >= 0) {
            keyframes.mapIndexed { i, kf -> if (i == existingIdx) updatedPoint else kf }
        } else {
            keyframes + updatedPoint
        }
        return next.sortedBy { it.timeOffsetMs }
    }

    fun removeKeyframeAt(
        keyframes: List<LayerKeyframe>,
        timeOffsetMs: Long,
        thresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): List<LayerKeyframe> {
        val target = findNearestKeyframe(keyframes, timeOffsetMs, thresholdMs) ?: return keyframes
        return keyframes.filterNot { it.id == target.id }
    }

    fun findNearestKeyframe(
        keyframes: List<LayerKeyframe>,
        timeOffsetMs: Long,
        thresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): LayerKeyframe? = keyframes
        .filter { abs(it.timeOffsetMs - timeOffsetMs) <= thresholdMs }
        .minByOrNull { abs(it.timeOffsetMs - timeOffsetMs) }

    fun previousKeyframeTimeMs(keyframes: List<LayerKeyframe>, currentOffsetMs: Long): Long? =
        keyframes
            .filter { it.timeOffsetMs < currentOffsetMs - DEFAULT_SNAP_THRESHOLD_MS }
            .maxByOrNull { it.timeOffsetMs }
            ?.timeOffsetMs

    fun nextKeyframeTimeMs(keyframes: List<LayerKeyframe>, currentOffsetMs: Long): Long? =
        keyframes
            .filter { it.timeOffsetMs > currentOffsetMs + DEFAULT_SNAP_THRESHOLD_MS }
            .minByOrNull { it.timeOffsetMs }
            ?.timeOffsetMs

    /**
     * Generates a clean keyframe list for the chosen [preset] around the layer's [base] transform.
     */
    fun buildPresetKeyframes(
        preset: KeyframeAnimationPreset,
        durationMs: Long,
        base: EvaluatedTransform,
        idPrefix: String
    ): List<LayerKeyframe> {
        val safeDur = durationMs.coerceAtLeast(400L)
        val introMs = (safeDur * 0.35f).toLong().coerceIn(250L, 900L)
        val midMs = (safeDur / 2L).coerceAtLeast(200L)

        return when (preset) {
            KeyframeAnimationPreset.NONE -> emptyList()
            KeyframeAnimationPreset.FADE_IN -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = 0f,
                    easing = KeyframeEasing.EASE_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = introMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
            KeyframeAnimationPreset.POP_IN -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = (base.scale * 0.3f).coerceAtLeast(0.1f),
                    rotationDeg = base.rotationDeg,
                    opacity = 0f,
                    easing = KeyframeEasing.SPRING
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = introMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
            KeyframeAnimationPreset.SLIDE_UP -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = (base.offsetYNorm + 0.25f).coerceAtMost(0.95f),
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = 0f,
                    easing = KeyframeEasing.EASE_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = introMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
            KeyframeAnimationPreset.SLIDE_LEFT -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = (base.offsetXNorm + 0.30f).coerceAtMost(0.95f),
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = 0f,
                    easing = KeyframeEasing.EASE_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = introMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
            KeyframeAnimationPreset.ZOOM_PULSE -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.EASE_IN_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = midMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = (base.scale * 1.18f).coerceAtMost(4.0f),
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.EASE_IN_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_3",
                    timeOffsetMs = safeDur,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
            KeyframeAnimationPreset.SPIN_IN -> listOf(
                LayerKeyframe(
                    id = "${idPrefix}_1",
                    timeOffsetMs = 0L,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = (base.scale * 0.4f).coerceAtLeast(0.1f),
                    rotationDeg = base.rotationDeg - 180f,
                    opacity = 0f,
                    easing = KeyframeEasing.EASE_OUT
                ),
                LayerKeyframe(
                    id = "${idPrefix}_2",
                    timeOffsetMs = introMs,
                    offsetXNorm = base.offsetXNorm,
                    offsetYNorm = base.offsetYNorm,
                    scale = base.scale,
                    rotationDeg = base.rotationDeg,
                    opacity = base.opacity,
                    easing = KeyframeEasing.LINEAR
                )
            )
        }
    }

    fun applyEasing(t: Float, easing: KeyframeEasing): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            KeyframeEasing.LINEAR -> x
            KeyframeEasing.EASE_IN -> x * x
            KeyframeEasing.EASE_OUT -> 1f - (1f - x) * (1f - x)
            KeyframeEasing.EASE_IN_OUT -> x * x * (3f - 2f * x)
            KeyframeEasing.SPRING -> {
                if (x <= 0f) 0f
                else if (x >= 1f) 1f
                else {
                    val c4 = (2.0 * PI) / 3.0
                    val decay = 2.0.pow(-8.0 * x)
                    (decay * sin((x * 10.0 - 0.75) * c4) + 1.0).toFloat().coerceIn(0f, 1.15f)
                }
            }
        }
    }

    private fun LayerKeyframe.toEvaluatedTransform(): EvaluatedTransform = EvaluatedTransform(
        offsetXNorm = offsetXNorm,
        offsetYNorm = offsetYNorm,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity
    )

    private fun lerp(start: Float, end: Float, t: Float): Float = start + (end - start) * t

    private fun lerpAngleDeg(startDeg: Float, endDeg: Float, t: Float): Float {
        var diff = (endDeg - startDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return startDeg + diff * t
    }

    companion object {
        const val DEFAULT_SNAP_THRESHOLD_MS = 60L
    }
}
