package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskKeyframe
import com.vakedit.core.domain.model.MaskPoint
import com.vakedit.core.domain.model.MaskShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EvaluateMaskUseCaseTest {

    private val evaluator = EvaluateMaskUseCase()

    @Test
    fun allMaskShapes_evaluateInsideAndOutsideCorrectly() {
        val shapes = listOf(
            MaskShape.CIRCLE,
            MaskShape.RECTANGLE,
            MaskShape.MIRROR,
            MaskShape.HEART,
            MaskShape.STAR,
            MaskShape.DIAMOND,
            MaskShape.TRIANGLE,
            MaskShape.CUSTOM
        )
        for (shape in shapes) {
            val mask = LayerMask(shape = shape, feather = 0.01f, scale = 1.0f)
            val centerAlpha = evaluator.evaluateMaskAlpha(mask, 0.5f, 0.5f, aspectRatio = 1f)
            val cornerAlpha = evaluator.evaluateMaskAlpha(mask, 0.02f, 0.02f, aspectRatio = 1f)
            assertTrue(centerAlpha > 0.9f, "Expected center inside for $shape, got $centerAlpha")
            assertTrue(cornerAlpha < 0.1f, "Expected corner outside for $shape, got $cornerAlpha")
        }

        // Linear: top half visible, bottom half masked out at rotation 0
        val linear = LayerMask(shape = MaskShape.LINEAR, feather = 0.02f, positionYNorm = 0.5f)
        assertTrue(evaluator.evaluateMaskAlpha(linear, 0.5f, 0.25f) > 0.95f)
        assertTrue(evaluator.evaluateMaskAlpha(linear, 0.5f, 0.75f) < 0.05f)
        assertEquals(0.5f, evaluator.evaluateMaskAlpha(linear, 0.5f, 0.5f), 0.02f)

        // None: always opaque
        val none = LayerMask(shape = MaskShape.NONE)
        assertEquals(1.0f, evaluator.evaluateMaskAlpha(none, 0.02f, 0.02f))
    }

    @Test
    fun invertFlag_flipsAlphaAcrossMask() {
        val normal = LayerMask(shape = MaskShape.CIRCLE, feather = 0.01f, invert = false)
        val inverted = normal.copy(invert = true)
        assertTrue(evaluator.evaluateMaskAlpha(normal, 0.5f, 0.5f) > 0.95f)
        assertTrue(evaluator.evaluateMaskAlpha(inverted, 0.5f, 0.5f) < 0.05f)
        assertTrue(evaluator.evaluateMaskAlpha(inverted, 0.02f, 0.02f) > 0.95f)
    }

    @Test
    fun customPolygon_supportsArbitraryPolygonAndAspectRatio() {
        val trianglePts = listOf(
            MaskPoint(0.5f, 0.2f),
            MaskPoint(0.8f, 0.8f),
            MaskPoint(0.2f, 0.8f)
        )
        val mask = LayerMask(shape = MaskShape.CUSTOM, feather = 0.01f, customPoints = trianglePts)
        assertTrue(evaluator.evaluateMaskAlpha(mask, 0.5f, 0.6f, aspectRatio = 9f / 16f) > 0.95f)
        assertTrue(evaluator.evaluateMaskAlpha(mask, 0.1f, 0.1f, aspectRatio = 9f / 16f) < 0.05f)
    }

    @Test
    fun maskKeyframes_interpolateAllPropertiesAndShortestAngle() {
        val kf0 = MaskKeyframe(
            timeOffsetMs = 0L,
            positionXNorm = 0.2f,
            positionYNorm = 0.4f,
            scale = 0.6f,
            scaleX = 0.8f,
            scaleY = 1.2f,
            rotationDeg = 170f,
            feather = 0.02f,
            cornerRadius = 0.0f
        )
        val kf1 = MaskKeyframe(
            timeOffsetMs = 1_000L,
            positionXNorm = 0.8f,
            positionYNorm = 0.6f,
            scale = 1.4f,
            scaleX = 1.2f,
            scaleY = 0.8f,
            rotationDeg = -170f,
            feather = 0.22f,
            cornerRadius = 0.4f
        )
        val mask = LayerMask(
            shape = MaskShape.RECTANGLE,
            keyframes = listOf(kf1, kf0)
        )

        val mid = evaluator.evaluate(mask, 500L)
        assertEquals(0.5f, mid.positionXNorm, 0.001f)
        assertEquals(0.5f, mid.positionYNorm, 0.001f)
        assertEquals(1.0f, mid.scale, 0.001f)
        assertEquals(1.0f, mid.scaleX, 0.001f)
        assertEquals(1.0f, mid.scaleY, 0.001f)
        // Shortest path from 170 to -170 passes through 180 / -180
        assertEquals(180f, kotlin.math.abs(mid.rotationDeg), 0.05f)
        assertEquals(0.12f, mid.feather, 0.001f)
        assertEquals(0.2f, mid.cornerRadius, 0.001f)
    }

    @Test
    fun keyframeUpsertRemoveAndNavigation_workWithinSnapThreshold() {
        var mask = LayerMask(shape = MaskShape.LINEAR, positionYNorm = 0.3f)
        mask = evaluator.upsertKeyframe(mask, 0L)
        mask = evaluator.upsertKeyframe(mask.copy(positionYNorm = 0.7f), 1_000L)
        assertEquals(2, mask.keyframes.size)
        assertNotNull(evaluator.findNearestKeyframe(mask.keyframes, 50L))
        assertEquals(1_000L, evaluator.nextKeyframeTimeMs(mask.keyframes, 0L))
        assertEquals(0L, evaluator.previousKeyframeTimeMs(mask.keyframes, 1_000L))

        mask = evaluator.removeKeyframeAt(mask, 20L)
        assertEquals(1, mask.keyframes.size)
        assertNull(evaluator.findNearestKeyframe(mask.keyframes, 20L))
    }
}
