package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.SpeedPreset
import com.vakedit.core.domain.model.VideoClip
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EvaluateSpeedCurveUseCaseTest {

    private val useCase = EvaluateSpeedCurveUseCase()

    @Test
    fun `constant speed curves compute exact effective duration`() {
        val halfSpeed = SpeedPoint.defaultCurve(0.5f)
        val doubleSpeed = SpeedPoint.defaultCurve(2.0f)
        val ultraSlow = SpeedPoint.defaultCurve(0.125f)
        val ultraFast = SpeedPoint.defaultCurve(8.0f)

        assertEquals(8_000L, useCase.calculateEffectiveDurationMs(4_000L, halfSpeed))
        assertEquals(2_000L, useCase.calculateEffectiveDurationMs(4_000L, doubleSpeed))
        assertEquals(32_000L, useCase.calculateEffectiveDurationMs(4_000L, ultraSlow))
        assertEquals(500L, useCase.calculateEffectiveDurationMs(4_000L, ultraFast))
    }

    @Test
    fun `interpolateSpeed interpolates linearly between control points and clamps bounds`() {
        val curve = listOf(
            SpeedPoint(0.0f, 1.0f),
            SpeedPoint(0.5f, 3.0f),
            SpeedPoint(1.0f, 1.0f)
        )

        assertEquals(1.0f, useCase.interpolateSpeed(curve, -0.2f), 0.001f)
        assertEquals(2.0f, useCase.interpolateSpeed(curve, 0.25f), 0.001f)
        assertEquals(3.0f, useCase.interpolateSpeed(curve, 0.5f), 0.001f)
        assertEquals(2.0f, useCase.interpolateSpeed(curve, 0.75f), 0.001f)
        assertEquals(1.0f, useCase.interpolateSpeed(curve, 1.5f), 0.001f)
    }

    @Test
    fun `effective and source offset mappings round trip accurately on ramped curves`() {
        val clip = VideoClip(
            id = "c1",
            sourceUri = "file:///clip.mp4",
            sourceDurationMs = 10_000L,
            speedCurve = SpeedPreset.MONTAGE.points
        )

        val effectiveTotal = useCase.calculateEffectiveDurationMs(clip)
        assertTrue(effectiveTotal > 0L)

        for (fraction in listOf(0.0, 0.2, 0.5, 0.75, 1.0)) {
            val sourceMs = (clip.sourceTrimmedDurationMs * fraction).toLong()
            val mappedEff = useCase.mapSourceOffsetToEffectiveOffsetMs(clip, sourceMs)
            val roundTripSource = useCase.mapEffectiveOffsetToSourceOffsetMs(clip, mappedEff)
            assertTrue(
                abs(roundTripSource - sourceMs) <= 3L,
                "Expected roundTripSource ($roundTripSource) ~= sourceMs ($sourceMs)"
            )
        }
    }

    @Test
    fun `sliceCurve preserves continuous boundary speed across split`() {
        val curve = SpeedPreset.HERO.points
        val splitT = 0.4f
        val expectedSpeed = useCase.interpolateSpeed(curve, splitT)

        val (left, right) = useCase.sliceCurve(curve, splitT)

        assertEquals(0.0f, left.first().normalizedTime, 0.001f)
        assertEquals(1.0f, left.last().normalizedTime, 0.001f)
        assertEquals(0.0f, right.first().normalizedTime, 0.001f)
        assertEquals(1.0f, right.last().normalizedTime, 0.001f)
        assertEquals(expectedSpeed, left.last().speedMultiplier, 0.001f)
        assertEquals(expectedSpeed, right.first().speedMultiplier, 0.001f)
    }

    @Test
    fun `addControlPoint and removeControlPoint keep endpoints intact`() {
        val base = SpeedPoint.defaultCurve(1.0f)
        val withMid = useCase.addControlPoint(base, 0.5f, 2.5f)
        assertEquals(3, withMid.size)
        assertEquals(2.5f, withMid[1].speedMultiplier, 0.001f)

        // Cannot remove boundary points
        assertEquals(3, useCase.removeControlPoint(withMid, 0).size)
        assertEquals(3, useCase.removeControlPoint(withMid, 2).size)

        // Can remove middle point
        val removed = useCase.removeControlPoint(withMid, 1)
        assertEquals(2, removed.size)
    }
}
