package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimelineEngineAndOverlaySpeedTest {

    private val speedEval = EvaluateSpeedCurveUseCase()
    private val applyEngine = ApplyEngineTimelineUseCase(evaluateSpeedCurve = speedEval)
    private val trimClip = TrimVideoClipUseCase(speedEval)
    private val splitClip = SplitVideoClipUseCase(speedEval)
    private val reorderClips = ReorderClipsUseCase(speedEval)
    private val updateOverlay = UpdateVideoOverlayUseCase()

    private fun sampleProject(): VideoProject = VideoProject(
        id = "proj_1",
        title = "Base",
        createdAtEpochMs = 1_000L,
        updatedAtEpochMs = 1_000L,
        clips = listOf(
            VideoClip(
                id = "c1",
                sourceUri = "file:///main.mp4",
                sourceDurationMs = 10_000L
            )
        )
    )

    @Test
    fun overlaySpeedCurve_computesEffectiveDurationAndSourceMapping() {
        val overlay = VideoOverlay(
            id = "ov1",
            sourceUri = "file:///ov.mp4",
            sourceDurationMs = 8_000L,
            trimStartMs = 1_000L,
            trimEndMs = 5_000L,
            timelineStartMs = 500L,
            speedCurve = SpeedPoint.defaultCurve(2.0f)
        )

        assertEquals(2_000L, speedEval.calculateEffectiveDurationMs(overlay))
        assertEquals(2_000L, speedEval.mapEffectiveOffsetToSourceOffsetMs(overlay, 1_000L))
        assertEquals(1_000L, speedEval.mapSourceOffsetToEffectiveOffsetMs(overlay, 2_000L))
    }

    @Test
    fun trimOverlay_leadingEdgeShiftsTimelineStartAndPreservesTimelineEnd() {
        val overlay = VideoOverlay(
            id = "ov1",
            sourceUri = "file:///ov.mp4",
            sourceDurationMs = 6_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            timelineStartMs = 2_000L
        )
        val project = sampleProject().copy(videoOverlays = listOf(overlay))

        val trimmed = updateOverlay.trimOverlay(
            project = project,
            overlayId = "ov1",
            newTrimStartMs = 1_200L,
            newTrimEndMs = null
        ).getOrThrow()

        val result = trimmed.videoOverlays.first()
        assertEquals(1_200L, result.trimStartMs)
        assertEquals(4_000L, result.trimEndMs)
        assertEquals(3_200L, result.timelineStartMs)
        assertEquals(6_000L, result.timelineEndMs)
    }

    @Test
    fun lockedClipAndOverlay_rejectMutations() {
        val lockedClip = VideoClip(
            id = "c1",
            sourceUri = "file:///main.mp4",
            sourceDurationMs = 10_000L,
            isLocked = true
        )
        val c2 = VideoClip(
            id = "c2",
            sourceUri = "file:///main2.mp4",
            sourceDurationMs = 5_000L,
            timelineStartMs = 10_000L
        )
        val lockedOverlay = VideoOverlay(
            id = "ov1",
            sourceUri = "file:///ov.mp4",
            sourceDurationMs = 5_000L,
            isLocked = true
        )
        val project = sampleProject().copy(
            clips = listOf(lockedClip, c2),
            videoOverlays = listOf(lockedOverlay)
        )

        assertTrue(trimClip(project, "c1", newTrimEndMs = 4_000L).isFailure)
        assertTrue(splitClip(project, playheadTimelineMs = 3_000L).isFailure)
        assertTrue(reorderClips.deleteClip(project, "c1").isFailure)

        val trimmedOverlay = updateOverlay.trimOverlay(
            project = project,
            overlayId = "ov1",
            newTrimStartMs = null,
            newTrimEndMs = 2_000L
        ).getOrThrow()
        assertEquals(5_000L, trimmedOverlay.videoOverlays.first().trimEndMs)
    }

    @Test
    fun engineTimelineJson_parsesCaptionsStylesAndPreservesLockedTextOnReplace() {
        val lockedLayer = TextLayer(
            id = "locked_1",
            text = "Pinned Title",
            startMs = 0L,
            endMs = 2_000L,
            isLocked = true
        )
        val unlockedLayer = TextLayer(
            id = "old_1",
            text = "Old Caption",
            startMs = 0L,
            endMs = 1_500L
        )
        val base = sampleProject().copy(textLayers = listOf(lockedLayer, unlockedLayer))

        val serverJson = """
            {
              "schemaVersion": 1,
              "projectTitle": "AI Captioned Reel",
              "captions": [
                {
                  "id": "cap_1",
                  "text": "Hello World",
                  "startMs": 500,
                  "endMs": 2500,
                  "stylePreset": "BOLD_HEADLINE",
                  "animationPreset": "POP_IN",
                  "style": {
                    "textColorHex": "#FFDF36",
                    "borderColorHex": "#000000",
                    "offsetYNorm": 0.8
                  }
                }
              ],
              "clipDirectives": [
                {
                  "clipIndex": 0,
                  "lutFilter": "CINEMATIC",
                  "volume": 0.4
                }
              ]
            }
        """.trimIndent()

        val updated = applyEngine.applyJsonToProject(
            project = base,
            rawJson = serverJson,
            mode = EngineApplyMode.REPLACE_TEXT,
            updatedAtEpochMs = 9_999L
        ).getOrThrow()

        assertEquals("AI Captioned Reel", updated.title)
        assertEquals(LutFilter.CINEMATIC, updated.clips.first().lutFilter)
        assertEquals(0.4f, updated.clips.first().volume)
        assertEquals(2, updated.textLayers.size)
        assertTrue(updated.textLayers.any { it.id == "locked_1" })
        assertFalse(updated.textLayers.any { it.id == "old_1" })

        val cap = updated.textLayers.first { it.id == "cap_1" }
        assertEquals("Hello World", cap.text)
        assertEquals(TextStylePreset.BOLD_HEADLINE.fontId, cap.fontId)
        assertEquals(0xFFFFDF36L, cap.textColorArgb)
        assertEquals(0xFF000000L, cap.borderColorArgb)
        assertEquals(KeyframeAnimationPreset.POP_IN.let { 2 }, cap.keyframes.size)

        val exported = applyEngine.exportToResponseJson(updated)
        assertTrue(exported.contains("Hello World"))
    }
}
