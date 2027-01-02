package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.engine.ProjectCodec
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.SpeedPreset
import com.vakedit.core.domain.model.TransitionCategory
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SplitVideoClipUseCaseTest {

    private val speedEval = EvaluateSpeedCurveUseCase()
    private val splitUseCase = SplitVideoClipUseCase(speedEval) { "clip_right" }

    private fun baseProject(clips: List<VideoClip>): VideoProject = VideoProject(
        id = "proj_1",
        title = "LIGHTHOUSE",
        createdAtEpochMs = 1_000L,
        updatedAtEpochMs = 1_000L,
        clips = clips
    )

    @Test
    fun `splitting clip preserves LUT audio settings and continuous speed curve`() {
        val original = VideoClip(
            id = "clip_1",
            sourceUri = "file:///lighthouse.mp4",
            sourceDurationMs = 10_000L,
            trimStartMs = 1_000L,
            trimEndMs = 9_000L,
            lutFilter = LutFilter.CINEMATIC,
            lutIntensity = 0.75f,
            speedCurve = SpeedPreset.MONTAGE.points,
            volume = 0.6f,
            isMuted = true
        )
        val project = baseProject(listOf(original))
        val originalEffective = speedEval.calculateEffectiveDurationMs(original)
        val splitPlayhead = originalEffective / 2L

        val result = splitUseCase(project, splitPlayhead, updatedAtEpochMs = 2_000L)
        assertTrue(result.isSuccess)

        val updated = result.getOrThrow()
        assertEquals(2, updated.clips.size)
        assertEquals(2_000L, updated.updatedAtEpochMs)

        val left = updated.clips[0]
        val right = updated.clips[1]

        assertEquals("clip_1", left.id)
        assertEquals("clip_right", right.id)
        assertEquals(1_000L, left.trimStartMs)
        assertEquals(left.trimEndMs, right.trimStartMs)
        assertEquals(9_000L, right.trimEndMs)

        // Preserves LUT & audio settings
        assertEquals(LutFilter.CINEMATIC, right.lutFilter)
        assertEquals(0.75f, right.lutIntensity, 0.001f)
        assertEquals(0.6f, right.volume, 0.001f)
        assertTrue(right.isMuted)

        // Speed curve boundary matches
        assertEquals(
            left.speedCurve.last().speedMultiplier,
            right.speedCurve.first().speedMultiplier,
            0.001f
        )

        // Timeline offset of right clip equals effective duration of left clip
        assertEquals(0L, left.timelineStartMs)
        assertEquals(speedEval.calculateEffectiveDurationMs(left), right.timelineStartMs)
    }

    @Test
    fun `splitting within 200ms of clip edge is rejected`() {
        val clip = VideoClip(
            id = "clip_1",
            sourceUri = "file:///short.mp4",
            sourceDurationMs = 2_000L,
            speedCurve = SpeedPoint.defaultCurve(1.0f)
        )
        val project = baseProject(listOf(clip))

        assertTrue(splitUseCase(project, 150L).isFailure)
        assertTrue(splitUseCase(project, 1_850L).isFailure)
        assertTrue(splitUseCase(project, 2_500L).isFailure)
    }

    @Test
    fun `splitting clip resets left transition to NONE while right retains downstream transition`() {
        val downstreamTransition = ClipTransition(
            type = TransitionType.MATTE_CIRCLE,
            durationMs = 800L
        )
        val original = VideoClip(
            id = "clip_1",
            sourceUri = "file:///lighthouse.mp4",
            sourceDurationMs = 6_000L,
            transitionOut = downstreamTransition
        )
        val result = splitUseCase(baseProject(listOf(original)), 3_000L)
        assertTrue(result.isSuccess)

        val updated = result.getOrThrow()
        assertEquals(2, updated.clips.size)
        assertEquals(TransitionType.NONE, updated.clips[0].transitionOut.type)
        assertEquals(downstreamTransition, updated.clips[1].transitionOut)
    }

    @Test
    fun `transition catalog has 12+ per category and preserves backward JSON compatibility`() {
        assertTrue(TransitionType.byCategory(TransitionCategory.BASE).size >= 12)
        assertTrue(TransitionType.byCategory(TransitionCategory.MATTE).size >= 12)
        assertTrue(TransitionType.byCategory(TransitionCategory.EFFECT).size >= 12)
        assertTrue(TransitionType.entries.count { it != TransitionType.NONE } >= 36)

        val legacyJson = """
            {
              "id": "legacy_1",
              "title": "Legacy",
              "createdAtEpochMs": 1000,
              "updatedAtEpochMs": 1000,
              "clips": [
                {
                  "id": "c1",
                  "sourceUri": "file:///a.mp4",
                  "sourceDurationMs": 3000,
                  "transitionOut": {
                    "type": "WHIP_PAN",
                    "durationMs": 600,
                    "alignment": "CENTER_AT_CUT"
                  }
                }
              ],
              "stickerLayers": [
                {
                  "id": "s1",
                  "assetId": "stk_fire",
                  "label": "Fire",
                  "startMs": 0,
                  "endMs": 2000
                }
              ]
            }
        """.trimIndent()
        val decoded = ProjectCodec.decode(legacyJson)
        assertEquals(TransitionType.WHIP_PAN, decoded.clips.first().transitionOut.type)
        assertEquals(0, decoded.stickerLayers.first().trackLane)
        assertEquals(false, decoded.stickerLayers.first().isLocked)
    }
}
