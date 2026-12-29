package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskKeyframe
import com.vakedit.core.domain.model.MaskPoint
import com.vakedit.core.domain.model.MaskShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin mask keyframe interpolation and signed-distance-field (SDF) evaluation
 * shared across preview UI overlays, CPU bitmap renderers, and unit tests.
 */
class EvaluateMaskUseCase {

    fun evaluate(mask: LayerMask, timeOffsetMs: Long): LayerMask {
        val sorted = mask.keyframes.sortedBy { it.timeOffsetMs }
        if (sorted.isEmpty()) return mask
        if (sorted.size == 1 || timeOffsetMs <= sorted.first().timeOffsetMs) {
            return applyKeyframe(mask, sorted.first())
        }
        if (timeOffsetMs >= sorted.last().timeOffsetMs) {
            return applyKeyframe(mask, sorted.last())
        }

        for (i in 0 until sorted.lastIndex) {
            val left = sorted[i]
            val right = sorted[i + 1]
            if (timeOffsetMs <= right.timeOffsetMs) {
                val span = (right.timeOffsetMs - left.timeOffsetMs).toFloat()
                if (span <= 0.5f) return applyKeyframe(mask, right)
                val t = ((timeOffsetMs - left.timeOffsetMs).toFloat() / span).coerceIn(0f, 1f)
                val smoothT = t * t * (3f - 2f * t)
                val points = interpolatePoints(
                    left.customPoints.ifEmpty { mask.customPoints },
                    right.customPoints.ifEmpty { mask.customPoints },
                    smoothT
                )
                return mask.copy(
                    positionXNorm = lerp(left.positionXNorm, right.positionXNorm, smoothT),
                    positionYNorm = lerp(left.positionYNorm, right.positionYNorm, smoothT),
                    scale = lerp(left.scale, right.scale, smoothT).coerceIn(0.1f, 3.0f),
                    scaleX = lerp(left.scaleX, right.scaleX, smoothT).coerceIn(0.1f, 3.0f),
                    scaleY = lerp(left.scaleY, right.scaleY, smoothT).coerceIn(0.1f, 3.0f),
                    rotationDeg = lerpAngleDeg(left.rotationDeg, right.rotationDeg, smoothT),
                    feather = lerp(left.feather, right.feather, smoothT).coerceIn(0f, 0.5f),
                    cornerRadius = lerp(left.cornerRadius, right.cornerRadius, smoothT).coerceIn(0f, 0.5f),
                    customPoints = points
                )
            }
        }
        return applyKeyframe(mask, sorted.last())
    }

    fun upsertKeyframe(
        mask: LayerMask,
        timeOffsetMs: Long,
        snapThresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): LayerMask {
        val safeOffset = timeOffsetMs.coerceAtLeast(0L)
        val existingIdx = mask.keyframes.indexOfFirst { abs(it.timeOffsetMs - safeOffset) <= snapThresholdMs }
        val point = MaskKeyframe(
            timeOffsetMs = if (existingIdx >= 0) mask.keyframes[existingIdx].timeOffsetMs else safeOffset,
            positionXNorm = mask.positionXNorm,
            positionYNorm = mask.positionYNorm,
            scale = mask.scale,
            scaleX = mask.scaleX,
            scaleY = mask.scaleY,
            rotationDeg = mask.rotationDeg,
            feather = mask.feather,
            cornerRadius = mask.cornerRadius,
            customPoints = if (mask.shape == MaskShape.CUSTOM) mask.customPoints else emptyList()
        )
        val next = if (existingIdx >= 0) {
            mask.keyframes.mapIndexed { idx, kf -> if (idx == existingIdx) point else kf }
        } else {
            mask.keyframes + point
        }.sortedBy { it.timeOffsetMs }
        return mask.copy(keyframes = next)
    }

    fun removeKeyframeAt(
        mask: LayerMask,
        timeOffsetMs: Long,
        snapThresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): LayerMask {
        val target = findNearestKeyframe(mask.keyframes, timeOffsetMs, snapThresholdMs) ?: return mask
        return mask.copy(keyframes = mask.keyframes.filterNot { it.timeOffsetMs == target.timeOffsetMs })
    }

    fun findNearestKeyframe(
        keyframes: List<MaskKeyframe>,
        timeOffsetMs: Long,
        snapThresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): MaskKeyframe? = keyframes
        .filter { abs(it.timeOffsetMs - timeOffsetMs) <= snapThresholdMs }
        .minByOrNull { abs(it.timeOffsetMs - timeOffsetMs) }

    fun previousKeyframeTimeMs(keyframes: List<MaskKeyframe>, currentOffsetMs: Long): Long? =
        keyframes
            .filter { it.timeOffsetMs < currentOffsetMs - DEFAULT_SNAP_THRESHOLD_MS }
            .maxByOrNull { it.timeOffsetMs }
            ?.timeOffsetMs

    fun nextKeyframeTimeMs(keyframes: List<MaskKeyframe>, currentOffsetMs: Long): Long? =
        keyframes
            .filter { it.timeOffsetMs > currentOffsetMs + DEFAULT_SNAP_THRESHOLD_MS }
            .minByOrNull { it.timeOffsetMs }
            ?.timeOffsetMs

    /**
     * Evaluates signed distance `d` (negative inside, positive outside) in short-edge normalized units
     * for top-left UV `(u, v)` in `0..1`, matching the GLSL shader math 1-for-1.
     */
    fun evaluateSignedDistance(
        mask: LayerMask,
        u: Float,
        v: Float,
        aspectRatio: Float
    ): Float {
        val safeAspect = aspectRatio.coerceIn(0.2f, 5.0f)
        val ax = if (safeAspect >= 1f) safeAspect else 1f
        val ay = if (safeAspect >= 1f) 1f else 1f / safeAspect

        if (mask.shape == MaskShape.CUSTOM) {
            return evaluatePolygonSdf(u, v, mask.customPoints, ax, ay)
        }

        val sx = (u - mask.positionXNorm) * ax
        val sy = (v - mask.positionYNorm) * ay
        val rad = mask.rotationDeg * (PI / 180.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        // Inverse rotate screen coords into mask local space (+x right, +y down)
        val lx = sx * cosA + sy * sinA
        val ly = -sx * sinA + sy * cosA

        val sc = mask.scale.coerceIn(0.1f, 3.0f)
        val scX = mask.scaleX.coerceIn(0.1f, 3.0f)
        val scY = mask.scaleY.coerceIn(0.1f, 3.0f)

        return when (mask.shape) {
            MaskShape.NONE -> -1f
            MaskShape.LINEAR -> ly
            MaskShape.MIRROR -> abs(ly) - (0.22f * sc * scY)
            MaskShape.CIRCLE -> {
                val rx = 0.35f * sc * scX
                val ry = 0.35f * sc * scY
                val k0 = hypot(lx / rx, ly / ry)
                val k1 = hypot(lx / (rx * rx), ly / (ry * ry))
                if (k1 > 1e-5f) k0 * (k0 - 1f) / k1 else -min(rx, ry)
            }
            MaskShape.RECTANGLE -> {
                val hx = 0.35f * sc * scX
                val hy = 0.25f * sc * scY
                val cr = mask.cornerRadius.coerceIn(0f, 0.5f) * min(hx, hy) * 2f
                val qx = abs(lx) - (hx - cr)
                val qy = abs(ly) - (hy - cr)
                hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - cr
            }
            MaskShape.DIAMOND -> {
                val hx = 0.35f * sc * scX
                val hy = 0.35f * sc * scY
                val gradLen = hypot(1f / hx, 1f / hy)
                (abs(lx) / hx + abs(ly) / hy - 1f) / gradLen
            }
            MaskShape.TRIANGLE -> {
                val px0 = (lx / scX) / sc
                val py0 = (-ly / scY) / sc
                val r = 0.35f
                val k = 1.7320508f
                var px = abs(px0) - r
                var py = py0 + r / k
                if (px + k * py > 0f) {
                    val nx = (px - k * py) * 0.5f
                    val ny = (-k * px - py) * 0.5f
                    px = nx
                    py = ny
                }
                px -= px.coerceIn(-2f * r, 0f)
                (-hypot(px, py) * sign(py)) * sc * min(scX, scY)
            }
            MaskShape.STAR -> {
                var px = abs((lx / scX) / sc)
                var py = (-ly / scY) / sc
                val r = 0.38f
                val rf = 0.45f
                val k1x = 0.80901699f
                val k1y = -0.58778525f
                val k2x = -k1x
                val k2y = k1y
                val dot1 = max(k1x * px + k1y * py, 0f)
                px -= 2f * dot1 * k1x
                py -= 2f * dot1 * k1y
                val dot2 = max(k2x * px + k2y * py, 0f)
                px -= 2f * dot2 * k2x
                py -= 2f * dot2 * k2y
                px = abs(px)
                py -= r
                val bax = rf * -k1y
                val bay = rf * k1x - 1f
                val baDot = bax * bax + bay * bay
                val h = ((px * bax + py * bay) / baDot).coerceIn(0f, r)
                val dx = px - bax * h
                val dy = py - bay * h
                val s = sign(py * bax - px * bay)
                (hypot(dx, dy) * s) * sc * min(scX, scY)
            }
            MaskShape.HEART -> {
                var px = abs((lx / scX) / sc) / 0.55f
                var py = ((-ly / scY) / sc) / 0.55f + 0.5f
                val d = if (py + px > 1f) {
                    hypot(px - 0.25f, py - 0.75f) - 0.35355339f
                } else {
                    val d1 = px * px + (py - 1f) * (py - 1f)
                    val m = 0.5f * max(px + py, 0f)
                    val d2 = (px - m) * (px - m) + (py - m) * (py - m)
                    sqrt(min(d1, d2)) * sign(px - py)
                }
                d * 0.55f * sc * min(scX, scY)
            }
            MaskShape.CUSTOM -> 0f
        }
    }

    /**
     * Evaluates mask alpha in `0..1` for top-left UV `(u, v)` in `0..1`.
     */
    fun evaluateMaskAlpha(
        mask: LayerMask,
        u: Float,
        v: Float,
        aspectRatio: Float = 1f
    ): Float {
        if (mask.shape == MaskShape.NONE) return 1f
        val d = evaluateSignedDistance(mask, u, v, aspectRatio)
        val f = mask.feather.coerceIn(0.002f, 0.5f)
        val t = ((d + f) / (2f * f)).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        val m = 1f - smooth
        return if (mask.invert) 1f - m else m
    }

    private fun evaluatePolygonSdf(
        u: Float,
        v: Float,
        points: List<MaskPoint>,
        ax: Float,
        ay: Float
    ): Float {
        if (points.size < 3) return -1f
        val px = u * ax
        val py = v * ay
        val p0x = points[0].xNorm * ax
        val p0y = points[0].yNorm * ay
        var d = (px - p0x) * (px - p0x) + (py - p0y) * (py - p0y)
        var s = 1f
        val count = points.size
        for (i in 0 until count) {
            val a = points[i]
            val b = points[(i + 1) % count]
            val axp = a.xNorm * ax
            val ayp = a.yNorm * ay
            val bxp = b.xNorm * ax
            val byp = b.yNorm * ay
            val ex = bxp - axp
            val ey = byp - ayp
            val wx = px - axp
            val wy = py - ayp
            val ee = max(ex * ex + ey * ey, 1e-6f)
            val proj = ((wx * ex + wy * ey) / ee).coerceIn(0f, 1f)
            val qx = wx - ex * proj
            val qy = wy - ey * proj
            d = min(d, qx * qx + qy * qy)

            val c1 = py >= ayp
            val c2 = py < byp
            val c3 = ex * wy > ey * wx
            if ((c1 && c2 && c3) || (!c1 && !c2 && !c3)) {
                s = -s
            }
        }
        return s * sqrt(d)
    }

    private fun applyKeyframe(mask: LayerMask, kf: MaskKeyframe): LayerMask = mask.copy(
        positionXNorm = kf.positionXNorm,
        positionYNorm = kf.positionYNorm,
        scale = kf.scale,
        scaleX = kf.scaleX,
        scaleY = kf.scaleY,
        rotationDeg = kf.rotationDeg,
        feather = kf.feather,
        cornerRadius = kf.cornerRadius,
        customPoints = if (kf.customPoints.isNotEmpty()) kf.customPoints else mask.customPoints
    )

    private fun interpolatePoints(
        left: List<MaskPoint>,
        right: List<MaskPoint>,
        t: Float
    ): List<MaskPoint> {
        if (left.isEmpty()) return right
        if (right.isEmpty() || left.size != right.size) return if (t < 0.5f) left else right
        return left.indices.map { idx ->
            MaskPoint(
                xNorm = lerp(left[idx].xNorm, right[idx].xNorm, t),
                yNorm = lerp(left[idx].yNorm, right[idx].yNorm, t)
            )
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpAngleDeg(fromDeg: Float, toDeg: Float, t: Float): Float {
        var delta = ((toDeg - fromDeg) % 360f)
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return fromDeg + delta * t
    }

    companion object {
        const val DEFAULT_SNAP_THRESHOLD_MS = 120L
    }
}
