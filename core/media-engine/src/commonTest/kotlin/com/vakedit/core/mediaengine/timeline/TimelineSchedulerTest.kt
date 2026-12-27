package com.vakedit.core.mediaengine.timeline

import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.SpeedPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimelineSchedulerTest {

    private val scheduler = TimelineScheduler()

    @Test
    fun `selects the primary clip and maps timeline time to source time`() {
        val project = project(
            clips = listOf(
                VideoClip(id = "first", sourceUri = "first.mp4", sourceDurationMs = 1_000L),
                VideoClip(
                    id = "second",
                    sourceUri = "second.mp4",
                    sourceDurationMs = 2_000L,
                    trimStartMs = 200L,
                    trimEndMs = 1_200L
                )
            )
        )

        val plan = scheduler.evaluate(project, positionMs = 1_250L)

        assertEquals("second", plan.primaryVideo?.clip?.id)
        assertEquals(450L, plan.primaryVideo?.sourcePositionMs)
        assertEquals(250L, plan.primaryVideo?.timelineOffsetMs)
    }

    @Test
    fun `maps source time through a constant double speed curve`() {
        val clip = VideoClip(
            id = "fast",
            sourceUri = "fast.mp4",
            sourceDurationMs = 1_000L,
            speedCurve = listOf(
                SpeedPoint(0f, 2f),
                SpeedPoint(1f, 2f)
            )
        )
        val plan = scheduler.evaluate(project(clips = listOf(clip)), positionMs = 250L)

        assertEquals(500L, plan.primaryVideo?.sourcePositionMs)
        assertEquals(250L, plan.primaryVideo?.timelineOffsetMs)
    }

    @Test
    fun `returns active overlays and audio in stable track order`() {
        val project = project(
            overlays = listOf(
                VideoOverlay(
                    id = "top",
                    sourceUri = "top.mp4",
                    sourceDurationMs = 1_000L,
                    timelineStartMs = 500L,
                    zIndex = 2
                ),
                VideoOverlay(
                    id = "bottom",
                    sourceUri = "bottom.mp4",
                    sourceDurationMs = 1_000L,
                    timelineStartMs = 500L,
                    zIndex = 0
                )
            ),
            audio = listOf(
                AudioClip(
                    id = "later-track",
                    assetPath = "later.wav",
                    title = "Later",
                    category = AudioCategory.MOOD,
                    startMs = 500L,
                    endMs = 2_000L,
                    sourceDurationMs = 2_000L,
                    sourceStartMs = 100L,
                    trackLane = 2
                ),
                AudioClip(
                    id = "first-track",
                    assetPath = "first.wav",
                    title = "First",
                    category = AudioCategory.MOOD,
                    startMs = 500L,
                    endMs = 2_000L,
                    sourceDurationMs = 2_000L,
                    trackLane = 0
                )
            )
        )

        val plan = scheduler.evaluate(project, positionMs = 1_000L)

        assertEquals(listOf("bottom", "top"), plan.videoOverlays.map { it.overlay.id })
        assertEquals(listOf("first-track", "later-track"), plan.audioClips.map { it.clip.id })
        assertEquals(600L, plan.audioClips[1].sourcePositionMs)
    }

    @Test
    fun `calculates fade transition progress near the end of a clip`() {
        val clip = VideoClip(
            id = "fade-clip",
            sourceUri = "fade.mp4",
            sourceDurationMs = 1_000L,
            transitionOut = ClipTransition(
                type = TransitionType.FADE,
                durationMs = 200L
            )
        )

        val plan = scheduler.evaluate(project(clips = listOf(clip)), positionMs = 900L)

        assertEquals(0.5f, plan.primaryVideo?.transitionProgress ?: 0f, 0.001f)
    }

    @Test
    fun `selects visible text layers and orders them by track lane`() {
        val project = project().copy(
            textLayers = listOf(
                TextLayer(
                    id = "top",
                    text = "Top",
                    startMs = 100L,
                    endMs = 900L,
                    trackLane = 2
                ),
                TextLayer(
                    id = "bottom",
                    text = "Bottom",
                    startMs = 100L,
                    endMs = 900L,
                    trackLane = 0
                ),
                TextLayer(
                    id = "hidden",
                    text = "Hidden",
                    startMs = 100L,
                    endMs = 900L,
                    isHidden = true
                )
            )
        )

        val plan = scheduler.evaluate(project, positionMs = 300L)

        assertEquals(listOf("bottom", "top"), plan.textLayers.map { it.layer.id })
        assertEquals(200L, plan.textLayers.first().timeOffsetMs)
    }

    @Test
    fun `does not select media at its exclusive end boundary`() {
        val project = project(
            clips = listOf(VideoClip(id = "only", sourceUri = "only.mp4", sourceDurationMs = 1_000L)),
            overlays = listOf(
                VideoOverlay(
                    id = "overlay",
                    sourceUri = "overlay.mp4",
                    sourceDurationMs = 1_000L,
                    timelineStartMs = 0L
                )
            ),
            audio = listOf(
                AudioClip(
                    id = "audio",
                    assetPath = "audio.wav",
                    title = "Audio",
                    category = AudioCategory.MOOD,
                    startMs = 0L,
                    endMs = 1_000L,
                    sourceDurationMs = 1_000L
                )
            )
        )

        val plan = scheduler.evaluate(project, positionMs = 1_000L)

        assertNull(plan.primaryVideo)
        assertEquals(emptyList(), plan.videoOverlays)
        assertEquals(emptyList(), plan.audioClips)
    }

    private fun project(
        clips: List<VideoClip> = emptyList(),
        overlays: List<VideoOverlay> = emptyList(),
        audio: List<AudioClip> = emptyList()
    ) = VideoProject(
        id = "test-project",
        title = "Timeline test",
        createdAtEpochMs = 0L,
        updatedAtEpochMs = 0L,
        clips = clips,
        videoOverlays = overlays,
        audioClips = audio
    )
}
