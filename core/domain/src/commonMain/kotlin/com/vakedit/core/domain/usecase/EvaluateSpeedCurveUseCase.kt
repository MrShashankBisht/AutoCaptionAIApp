package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * Pure Kotlin math engine for interpolating speed curves (`0.125x..8.0x`) across normalized
 * source clip time `0.0f..1.0f`, computing warped effective durations, and updating clip offsets.
 */
class EvaluateSpeedCurveUseCase {

    /**
     * Interpolates the speed multiplier at [normalizedTime] (`0.0f..1.0f`) along [speedCurve].
     */
    fun interpolateSpeed(
        speedCurve: List<SpeedPoint>,
        normalizedTime: Float
    ): Float {
        if (speedCurve.isEmpty()) return SpeedPoint.DEFAULT_SPEED
        val sorted = speedCurve.sortedBy { it.normalizedTime }
        val t = normalizedTime.coerceIn(0f, 1f)

        if (t <= sorted.first().normalizedTime) return sorted.first().speedMultiplier
        if (t >= sorted.last().normalizedTime) return sorted.last().speedMultiplier

        for (i in 0 until sorted.lastIndex) {
            val left = sorted[i]
            val right = sorted[i + 1]
            if (t <= right.normalizedTime) {
                val span = right.normalizedTime - left.normalizedTime
                if (span <= EPSILON) return right.speedMultiplier
                val fraction = (t - left.normalizedTime) / span
                val interpolated = left.speedMultiplier + fraction * (right.speedMultiplier - left.speedMultiplier)
                return interpolated.coerceIn(SpeedPoint.MIN_SPEED, SpeedPoint.MAX_SPEED)
            }
        }
        return sorted.last().speedMultiplier
    }

    /**
     * Computes effective playback duration in milliseconds for [clip] after applying its speed curve.
     */
    fun calculateEffectiveDurationMs(clip: VideoClip): Long =
        calculateEffectiveDurationMs(clip.sourceTrimmedDurationMs, clip.speedCurve)

    /**
     * Computes effective playback duration in milliseconds for [overlay] after applying its speed curve.
     */
    fun calculateEffectiveDurationMs(overlay: VideoOverlay): Long =
        calculateEffectiveDurationMs(overlay.trimmedDurationMs, overlay.speedCurve)

    /**
     * Closed-form integral of `sourceDurationMs * ∫(1 / speed(u)) du` over `u in [0, 1]`.
     */
    fun calculateEffectiveDurationMs(
        sourceDurationMs: Long,
        speedCurve: List<SpeedPoint>
    ): Long {
        if (sourceDurationMs <= 0L) return 0L
        val segments = buildNormalizedSegments(speedCurve)
        var totalNormalizedEffort = 0.0
        for (seg in segments) {
            totalNormalizedEffort += segmentIntegral(seg.t0, seg.t1, seg.s0, seg.s1)
        }
        return (sourceDurationMs * totalNormalizedEffort).roundToLong().coerceAtLeast(1L)
    }

    /**
     * Maps a clip-relative effective playback offset (`0..effectiveDurationMs`) back to
     * source trimmed offset (`0..clip.sourceTrimmedDurationMs`).
     */
    fun mapEffectiveOffsetToSourceOffsetMs(
        clip: VideoClip,
        effectiveOffsetMs: Long
    ): Long = mapEffectiveOffsetToSourceOffsetMs(
        sourceDurationMs = clip.sourceTrimmedDurationMs,
        speedCurve = clip.speedCurve,
        effectiveOffsetMs = effectiveOffsetMs
    )

    /**
     * Maps an overlay-relative effective playback offset (`0..effectiveDurationMs`) back to
     * source trimmed offset (`0..overlay.trimmedDurationMs`).
     */
    fun mapEffectiveOffsetToSourceOffsetMs(
        overlay: VideoOverlay,
        effectiveOffsetMs: Long
    ): Long = mapEffectiveOffsetToSourceOffsetMs(
        sourceDurationMs = overlay.trimmedDurationMs,
        speedCurve = overlay.speedCurve,
        effectiveOffsetMs = effectiveOffsetMs
    )

    fun mapEffectiveOffsetToSourceOffsetMs(
        sourceDurationMs: Long,
        speedCurve: List<SpeedPoint>,
        effectiveOffsetMs: Long
    ): Long {
        if (sourceDurationMs <= 0L) return 0L
        val effectiveDuration = calculateEffectiveDurationMs(sourceDurationMs, speedCurve)
        if (effectiveOffsetMs <= 0L) return 0L
        if (effectiveOffsetMs >= effectiveDuration) return sourceDurationMs

        val segments = buildNormalizedSegments(speedCurve)
        val totalIntegral = segments.sumOf { segmentIntegral(it.t0, it.t1, it.s0, it.s1) }
        var remainingIntegral = (effectiveOffsetMs.toDouble() / effectiveDuration.toDouble()) * totalIntegral

        for (seg in segments) {
            val segIntegral = segmentIntegral(seg.t0, seg.t1, seg.s0, seg.s1)
            if (remainingIntegral <= segIntegral + 1e-9 || seg === segments.last()) {
                val u = invertSegmentIntegral(seg, remainingIntegral.coerceIn(0.0, segIntegral))
                return (u * sourceDurationMs).roundToLong().coerceIn(0L, sourceDurationMs)
            }
            remainingIntegral -= segIntegral
        }
        return sourceDurationMs
    }

    /**
     * Maps a clip-relative source trimmed offset (`0..clip.sourceTrimmedDurationMs`) to
     * its effective playback offset (`0..effectiveDurationMs`).
     */
    fun mapSourceOffsetToEffectiveOffsetMs(
        clip: VideoClip,
        sourceOffsetMs: Long
    ): Long = mapSourceOffsetToEffectiveOffsetMs(
        sourceDurationMs = clip.sourceTrimmedDurationMs,
        speedCurve = clip.speedCurve,
        sourceOffsetMs = sourceOffsetMs
    )

    /**
     * Maps an overlay-relative source trimmed offset (`0..overlay.trimmedDurationMs`) to
     * its effective playback offset (`0..effectiveDurationMs`).
     */
    fun mapSourceOffsetToEffectiveOffsetMs(
        overlay: VideoOverlay,
        sourceOffsetMs: Long
    ): Long = mapSourceOffsetToEffectiveOffsetMs(
        sourceDurationMs = overlay.trimmedDurationMs,
        speedCurve = overlay.speedCurve,
        sourceOffsetMs = sourceOffsetMs
    )

    fun mapSourceOffsetToEffectiveOffsetMs(
        sourceDurationMs: Long,
        speedCurve: List<SpeedPoint>,
        sourceOffsetMs: Long
    ): Long {
        if (sourceDurationMs <= 0L) return 0L
        val effectiveDuration = calculateEffectiveDurationMs(sourceDurationMs, speedCurve)
        if (sourceOffsetMs <= 0L) return 0L
        if (sourceOffsetMs >= sourceDurationMs) return effectiveDuration

        val targetU = (sourceOffsetMs.toDouble() / sourceDurationMs.toDouble()).coerceIn(0.0, 1.0)
        val segments = buildNormalizedSegments(speedCurve)
        val totalIntegral = segments.sumOf { segmentIntegral(it.t0, it.t1, it.s0, it.s1) }
        var accumulatedIntegral = 0.0

        for (seg in segments) {
            if (targetU >= seg.t1) {
                accumulatedIntegral += segmentIntegral(seg.t0, seg.t1, seg.s0, seg.s1)
            } else if (targetU > seg.t0) {
                val dt = seg.t1 - seg.t0
                val fraction = if (dt > 0.0) (targetU - seg.t0) / dt else 0.0
                val speedAtU = seg.s0 + fraction * (seg.s1 - seg.s0)
                accumulatedIntegral += segmentIntegral(seg.t0, targetU, seg.s0, speedAtU)
                break
            } else {
                break
            }
        }

        val normalizedProgress = if (totalIntegral > 0.0) accumulatedIntegral / totalIntegral else 0.0
        return (normalizedProgress * effectiveDuration).roundToLong().coerceIn(0L, effectiveDuration)
    }

    /**
     * Splits [speedCurve] at [splitNormalizedTime] into left and right normalized `0..1` curves
     * preserving continuous speed at the cut boundary.
     */
    fun sliceCurve(
        speedCurve: List<SpeedPoint>,
        splitNormalizedTime: Float
    ): Pair<List<SpeedPoint>, List<SpeedPoint>> {
        val splitT = splitNormalizedTime.coerceIn(0.001f, 0.999f)
        val boundarySpeed = interpolateSpeed(speedCurve, splitT)
        val sorted = buildNormalizedSegments(speedCurve).let { segs ->
            buildList {
                add(SpeedPoint(segs.first().t0.toFloat(), segs.first().s0.toFloat()))
                segs.forEach { add(SpeedPoint(it.t1.toFloat(), it.s1.toFloat())) }
            }
        }

        val leftPoints = buildList {
            sorted.filter { it.normalizedTime < splitT - EPSILON }.forEach { pt ->
                add(SpeedPoint((pt.normalizedTime / splitT).coerceIn(0f, 1f), pt.speedMultiplier))
            }
            add(SpeedPoint(1.0f, boundarySpeed))
        }.distinctBy { it.normalizedTime }

        val rightSpan = 1f - splitT
        val rightPoints = buildList {
            add(SpeedPoint(0.0f, boundarySpeed))
            sorted.filter { it.normalizedTime > splitT + EPSILON }.forEach { pt ->
                add(SpeedPoint(((pt.normalizedTime - splitT) / rightSpan).coerceIn(0f, 1f), pt.speedMultiplier))
            }
        }.distinctBy { it.normalizedTime }

        return leftPoints to rightPoints
    }

    /**
     * Inserts or replaces a control point on [speedCurve] (clamped to valid bounds).
     */
    fun addControlPoint(
        speedCurve: List<SpeedPoint>,
        normalizedTime: Float,
        speedMultiplier: Float
    ): List<SpeedPoint> {
        val t = normalizedTime.coerceIn(0f, 1f)
        val s = speedMultiplier.coerceIn(SpeedPoint.MIN_SPEED, SpeedPoint.MAX_SPEED)
        val filtered = speedCurve.filterNot { abs(it.normalizedTime - t) < 0.01f }
        return (filtered + SpeedPoint(t, s)).sortedBy { it.normalizedTime }
    }

    /**
     * Removes the control point at [index], preserving at least one valid point.
     */
    fun removeControlPoint(
        speedCurve: List<SpeedPoint>,
        index: Int
    ): List<SpeedPoint> {
        if (speedCurve.size <= 2 || index !in speedCurve.indices) return speedCurve
        val sorted = speedCurve.sortedBy { it.normalizedTime }
        if (index == 0 || index == sorted.lastIndex) return sorted
        return sorted.filterIndexed { i, _ -> i != index }
    }

    /**
     * Recomputes sequential `timelineStartMs` offsets across [clips] using effective durations.
     */
    fun recalculateTimelineOffsets(clips: List<VideoClip>): List<VideoClip> {
        var cursorMs = 0L
        return clips.map { clip ->
            val updated = if (clip.timelineStartMs == cursorMs) clip else clip.copy(timelineStartMs = cursorMs)
            cursorMs += calculateEffectiveDurationMs(updated)
            updated
        }
    }

    /**
     * Computes total effective project timeline duration across all clips.
     */
    fun totalProjectDurationMs(project: VideoProject): Long =
        project.clips.sumOf { calculateEffectiveDurationMs(it) }

    private data class Segment(val t0: Double, val t1: Double, val s0: Double, val s1: Double)

    private fun buildNormalizedSegments(curve: List<SpeedPoint>): List<Segment> {
        val sorted = (if (curve.isEmpty()) SpeedPoint.defaultCurve() else curve)
            .sortedBy { it.normalizedTime }

        val anchored = buildList {
            val first = sorted.first()
            if (first.normalizedTime > 0f) {
                add(SpeedPoint(0f, first.speedMultiplier))
            }
            for (pt in sorted) {
                if (isEmpty() || abs(last().normalizedTime - pt.normalizedTime) > EPSILON) {
                    add(pt)
                } else {
                    set(lastIndex, pt)
                }
            }
            val last = last()
            if (last.normalizedTime < 1f) {
                add(SpeedPoint(1f, last.speedMultiplier))
            }
        }

        if (anchored.size == 1) {
            val s = anchored.first().speedMultiplier.toDouble()
            return listOf(Segment(0.0, 1.0, s, s))
        }

        return anchored.zipWithNext { a, b ->
            Segment(
                t0 = a.normalizedTime.toDouble(),
                t1 = b.normalizedTime.toDouble(),
                s0 = a.speedMultiplier.toDouble(),
                s1 = b.speedMultiplier.toDouble()
            )
        }
    }

    private fun segmentIntegral(t0: Double, t1: Double, s0: Double, s1: Double): Double {
        val dt = t1 - t0
        if (dt <= 0.0) return 0.0
        return if (abs(s1 - s0) < 1e-6) {
            dt / s0
        } else {
            (dt / (s1 - s0)) * ln(s1 / s0)
        }
    }

    private fun invertSegmentIntegral(seg: Segment, targetIntegral: Double): Double {
        val dt = seg.t1 - seg.t0
        if (dt <= 0.0) return seg.t0
        if (abs(seg.s1 - seg.s0) < 1e-6) {
            return (seg.t0 + targetIntegral * seg.s0).coerceIn(seg.t0, seg.t1)
        }
        val slope = (seg.s1 - seg.s0) / dt
        val speedAtU = seg.s0 * exp(targetIntegral * slope)
        val u = seg.t0 + (speedAtU - seg.s0) / slope
        return u.coerceIn(seg.t0, seg.t1)
    }

    private companion object {
        const val EPSILON = 1e-4f
    }
}
