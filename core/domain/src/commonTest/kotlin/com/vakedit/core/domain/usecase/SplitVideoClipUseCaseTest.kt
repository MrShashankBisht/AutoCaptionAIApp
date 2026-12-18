package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.SpeedPreset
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
}
