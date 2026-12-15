package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrimVideoClipUseCaseTest {

    private val speedEval = EvaluateSpeedCurveUseCase()
    private val trimUseCase = TrimVideoClipUseCase(speedEval)

    private fun twoClipProject(): VideoProject {
        val c1 = VideoClip(
            id = "clip_1",
            sourceUri = "file:///c1.mp4",
            sourceDurationMs = 5_000L,
            speedCurve = SpeedPoint.defaultCurve(2.0f) // effective 2500ms
        )
        val c2 = VideoClip(
            id = "clip_2",
            sourceUri = "file:///c2.mp4",
            sourceDurationMs = 4_000L,
            timelineStartMs = 2_500L
        )
        return VideoProject(
            id = "proj_1",
            title = "Trim Test",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            clips = listOf(c1, c2)
        )
    }

    @Test
    fun `trimming clip clamps minimum 200ms duration and updates downstream offsets`() {
        val project = twoClipProject()

        // Trim clip_1 end from 5000ms down to 2000ms -> effective duration becomes 1000ms (at 2x speed)
        val trimmed = trimUseCase(
            project = project,
            clipId = "clip_1",
            newTrimEndMs = 2_000L,
            updatedAtEpochMs = 2_000L
        ).getOrThrow()

        assertEquals(2_000L, trimmed.clips[0].trimEndMs)
        assertEquals(1_000L, trimmed.clips[1].timelineStartMs)
        assertEquals(2_000L, trimmed.updatedAtEpochMs)

        // Attempting to trim below 200ms clamps cleanly to 200ms
        val clampedStart = trimUseCase(
            project = trimmed,
            clipId = "clip_1",
            newTrimStartMs = 1_950L
        ).getOrThrow()

        assertEquals(1_800L, clampedStart.clips[0].trimStartMs)
        assertEquals(2_000L, clampedStart.clips[0].trimEndMs)
        assertEquals(200L, clampedStart.clips[0].sourceTrimmedDurationMs)
    }

    @Test
    fun `trimming clamps to source duration bounds and fails on unknown clip`() {
        val project = twoClipProject()

        val clamped = trimUseCase(
            project = project,
            clipId = "clip_1",
            newTrimStartMs = -500L,
            newTrimEndMs = 99_000L
        ).getOrThrow()

        assertEquals(0L, clamped.clips[0].trimStartMs)
        assertEquals(5_000L, clamped.clips[0].trimEndMs)

        assertTrue(trimUseCase(project, clipId = "missing", newTrimStartMs = 100L).isFailure)
    }
}
