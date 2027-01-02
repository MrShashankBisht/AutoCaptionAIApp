package com.vakedit.core.mediaengine.timeline

import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionAlignment
import com.vakedit.core.domain.model.TransitionType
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

    @Test
    fun `resolves outgoing and incoming clips across CENTER_AT_CUT START and END transition windows`() {
        val clipA = VideoClip(
            id = "clip-a",
            sourceUri = "a.mp4",
            sourceDurationMs = 2_000L,
            transitionOut = ClipTransition(
                type = TransitionType.MATTE_CIRCLE,
                durationMs = 800L,
                alignment = TransitionAlignment.CENTER_AT_CUT
            )
        )
        val clipB = VideoClip(
            id = "clip-b",
            sourceUri = "b.mp4",
            sourceDurationMs = 2_000L
        )
        val centerProj = project(clips = listOf(clipA, clipB))

        // Before transition window (1600ms) -> only clipA
        val beforePlan = scheduler.evaluate(centerProj, positionMs = 1_500L)
        assertEquals("clip-a", beforePlan.primaryVideo?.clip?.id)
        assertNull(beforePlan.transitionIncomingVideo)
        assertEquals(0f, beforePlan.transitionProgress)

        // First half of CENTER_AT_CUT (1800ms -> progress 0.25): clipA advancing, clipB primed at start
        val earlyPlan = scheduler.evaluate(centerProj, positionMs = 1_800L)
        assertEquals("clip-a", earlyPlan.primaryVideo?.clip?.id)
        assertEquals("clip-b", earlyPlan.transitionIncomingVideo?.clip?.id)
        assertEquals(1_800L, earlyPlan.primaryVideo?.sourcePositionMs)
        assertEquals(0L, earlyPlan.transitionIncomingVideo?.sourcePositionMs)
        assertEquals(TransitionType.MATTE_CIRCLE, earlyPlan.activeTransition?.type)
        assertEquals(0.25f, earlyPlan.transitionProgress, 0.001f)

        // Second half of CENTER_AT_CUT (2200ms -> progress 0.75): clipA held at tail, clipB advancing
        val latePlan = scheduler.evaluate(centerProj, positionMs = 2_200L)
        assertEquals("clip-a", latePlan.primaryVideo?.clip?.id)
        assertEquals("clip-b", latePlan.transitionIncomingVideo?.clip?.id)
        assertEquals(1_999L, latePlan.primaryVideo?.sourcePositionMs)
        assertEquals(200L, latePlan.transitionIncomingVideo?.sourcePositionMs)
        assertEquals(0.75f, latePlan.transitionProgress, 0.001f)

        // After transition window (2500ms) -> only clipB
        val afterPlan = scheduler.evaluate(centerProj, positionMs = 2_500L)
        assertEquals("clip-b", afterPlan.primaryVideo?.clip?.id)
        assertNull(afterPlan.transitionIncomingVideo)

        // START alignment: window [2000ms, 2600ms)
        val startProj = project(
            clips = listOf(
                clipA.copy(
                    transitionOut = ClipTransition(
                        type = TransitionType.FX_RGB_SPLIT,
                        durationMs = 600L,
                        alignment = TransitionAlignment.START
                    )
                ),
                clipB
            )
        )
        assertNull(scheduler.evaluate(startProj, 1_900L).transitionIncomingVideo)
        val startMid = scheduler.evaluate(startProj, 2_300L)
        assertEquals("clip-a", startMid.primaryVideo?.clip?.id)
        assertEquals("clip-b", startMid.transitionIncomingVideo?.clip?.id)
        assertEquals(0.5f, startMid.transitionProgress, 0.001f)

        // END alignment: window [1400ms, 2000ms)
        val endProj = project(
            clips = listOf(
                clipA.copy(
                    transitionOut = ClipTransition(
                        type = TransitionType.SLIDE,
                        durationMs = 600L,
                        alignment = TransitionAlignment.END
                    )
                ),
                clipB
            )
        )
        val endMid = scheduler.evaluate(endProj, 1_700L)
        assertEquals("clip-a", endMid.primaryVideo?.clip?.id)
        assertEquals("clip-b", endMid.transitionIncomingVideo?.clip?.id)
        assertEquals(0.5f, endMid.transitionProgress, 0.001f)
        assertNull(scheduler.evaluate(endProj, 2_050L).transitionIncomingVideo)
    }

    @Test
    fun `filters hidden stickers and sorts visible stickers by track lane`() {
        val proj = project().copy(
            stickerLayers = listOf(
                StickerLayer(id = "s2", assetId = "a2", label = "Lane 2", startMs = 0L, endMs = 1_000L, trackLane = 2),
                StickerLayer(id = "s1", assetId = "a1", label = "Lane 0", startMs = 0L, endMs = 1_000L, trackLane = 0),
                StickerLayer(id = "s_hidden", assetId = "a3", label = "Hidden", startMs = 0L, endMs = 1_000L, isHidden = true)
            )
        )
        val plan = scheduler.evaluate(proj, 500L)
        assertEquals(listOf("s1", "s2"), plan.stickerLayers.map { it.layer.id })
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
