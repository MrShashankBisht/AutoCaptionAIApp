package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeEasing
import com.vakedit.core.domain.model.LayerKeyframe
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KeyframesAndVideoOverlayTest {

    private val evaluateKeyframes = EvaluateKeyframesUseCase()
    private val updateVideoOverlay = UpdateVideoOverlayUseCase()

    @Test
    fun evaluateKeyframes_interpolatesPositionScaleRotationAndOpacity() {
        val keyframes = listOf(
            LayerKeyframe(
                id = "kf_1",
                timeOffsetMs = 0L,
                offsetXNorm = 0.2f,
                offsetYNorm = 0.3f,
                scale = 1.0f,
                rotationDeg = 350f,
                opacity = 0.0f,
                easing = KeyframeEasing.LINEAR
            ),
            LayerKeyframe(
                id = "kf_2",
                timeOffsetMs = 1_000L,
                offsetXNorm = 0.8f,
                offsetYNorm = 0.7f,
                scale = 2.0f,
                rotationDeg = 10f,
                opacity = 1.0f,
                easing = KeyframeEasing.LINEAR
            )
        )

        val mid = evaluateKeyframes.evaluate(keyframes, 500L, EvaluatedTransform())
        assertEquals(0.5f, mid.offsetXNorm, 0.01f)
        assertEquals(0.5f, mid.offsetYNorm, 0.01f)
        assertEquals(1.5f, mid.scale, 0.01f)
        assertEquals(0.5f, mid.opacity, 0.01f)
        // Shortest path between 350 deg and 10 deg passes through 360 / 0
        assertTrue(abs(mid.rotationDeg % 360f) < 1f || abs((mid.rotationDeg % 360f) - 360f) < 1f)
    }

    @Test
    fun evaluateKeyframes_upsertSnapsAndBuildsPresets() {
        val base = EvaluatedTransform(offsetXNorm = 0.5f, offsetYNorm = 0.5f, scale = 1.2f, opacity = 0.9f)
        val preset = evaluateKeyframes.buildPresetKeyframes(
            preset = KeyframeAnimationPreset.FADE_IN,
            durationMs = 2_000L,
            base = base,
            idPrefix = "kf"
        )
        assertEquals(2, preset.size)
        assertEquals(0f, preset.first().opacity)
        assertEquals(0.9f, preset.last().opacity)

        // Upsert near 0ms snaps to existing kf_1 instead of duplicating
        val upserted = evaluateKeyframes.upsertKeyframe(
            keyframes = preset,
            timeOffsetMs = 30L,
            transform = base.copy(opacity = 0.4f),
            id = "kf_new"
        )
        assertEquals(2, upserted.size)
        assertEquals(0.4f, upserted.first().opacity)
        assertNotNull(evaluateKeyframes.nextKeyframeTimeMs(upserted, 0L))
    }

    @Test
    fun updateVideoOverlay_addsUpdatesDuplicatesAndDeletesSeparately() {
        val baseProject = VideoProject(
            id = "p1",
            title = "Test",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            clips = listOf(VideoClip(id = "c1", sourceUri = "v1.mp4", sourceDurationMs = 10_000L))
        )

        val ov1 = VideoOverlay(
            id = "ov_1",
            sourceUri = "ov1.mp4",
            title = "Cam 1",
            sourceDurationMs = 5_000L,
            volume = 0.6f,
            isMuted = false
        )
        val ov2 = VideoOverlay(
            id = "ov_2",
            sourceUri = "ov2.mp4",
            title = "Cam 2",
            sourceDurationMs = 4_000L,
            volume = 0.9f,
            isMuted = true
        )

        val withTwo = updateVideoOverlay.addOverlay(
            updateVideoOverlay.addOverlay(baseProject, ov1),
            ov2
        )
        assertEquals(2, withTwo.videoOverlays.size)
        assertEquals(0, withTwo.videoOverlays[0].zIndex)
        assertEquals(1, withTwo.videoOverlays[1].zIndex)

        val updated = updateVideoOverlay.updateOverlay(withTwo, "ov_1") {
            it.copy(volume = 0.25f, scale = 0.7f)
        }.getOrThrow()
        assertEquals(0.25f, updated.videoOverlays[0].volume)
        assertEquals(0.9f, updated.videoOverlays[1].volume)

        val duplicated = updateVideoOverlay.duplicateOverlay(updated, "ov_1", "ov_3").getOrThrow()
        assertEquals(3, duplicated.videoOverlays.size)

        val deleted = updateVideoOverlay.deleteOverlay(duplicated, "ov_2").getOrThrow()
        assertEquals(2, deleted.videoOverlays.size)
        assertTrue(deleted.videoOverlays.none { it.id == "ov_2" })
    }
}
