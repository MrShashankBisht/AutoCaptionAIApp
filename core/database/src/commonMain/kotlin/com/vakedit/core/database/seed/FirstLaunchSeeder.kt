package com.vakedit.core.database.seed

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlinx.datetime.Clock

/**
 * Generates the offline first-launch demo project (*LIGHTHOUSE*) using bundled CC0 assets
 * so users can immediately explore the timeline, filters, speed curve, text, and audio tools.
 */
class FirstLaunchSeeder(
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) {
    fun createDemoProject(): VideoProject {
        val now = nowEpochMs()
        return VideoProject(
            id = DEMO_PROJECT_ID,
            title = DEMO_PROJECT_TITLE,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            aspectRatio = AspectRatio.RATIO_9_16,
            cropMode = CropMode.CROP,
            clips = listOf(
                VideoClip(
                    id = "lighthouse_clip_1",
                    sourceUri = DEMO_VIDEO_ASSET_PATH,
                    sourceDurationMs = 15_000L,
                    trimStartMs = 0L,
                    trimEndMs = 15_000L,
                    timelineStartMs = 0L,
                    lutFilter = LutFilter.CINEMATIC,
                    lutIntensity = 0.85f,
                    speedCurve = SpeedPoint.defaultCurve(),
                    volume = 0.8f,
                    isMuted = false
                )
            ),
            textLayers = listOf(
                TextLayer(
                    id = "lighthouse_title_1",
                    text = "LIGHTHOUSE",
                    startMs = 500L,
                    endMs = 4_500L,
                    fontId = "playfair_display",
                    fontSizeSp = 34f,
                    letterSpacingEm = 0.12f,
                    lineHeightMultiplier = 1.15f,
                    alignment = TextAlignment.CENTER,
                    textColorArgb = 0xFFFFFFFF,
                    borderColorArgb = null,
                    hasShadow = true,
                    opacity = 1.0f,
                    offsetXNorm = 0.5f,
                    offsetYNorm = 0.45f,
                    scale = 1.0f,
                    rotationDeg = 0f
                )
            ),
            audioClips = listOf(
                AudioClip(
                    id = "lighthouse_audio_1",
                    assetPath = DEMO_AUDIO_ASSET_PATH,
                    title = "Liquid Honey",
                    category = AudioCategory.MOOD,
                    startMs = 0L,
                    endMs = 15_000L,
                    volume = 0.7f,
                    fadeInMs = 500L,
                    fadeOutMs = 1_000L,
                    isSfx = false
                )
            )
        )
    }

    companion object {
        const val DEMO_PROJECT_ID = "demo_lighthouse"
        const val DEMO_PROJECT_TITLE = "LIGHTHOUSE"
        const val DEMO_VIDEO_ASSET_PATH = "files/demo/lighthouse_sample.mp4"
        const val DEMO_AUDIO_ASSET_PATH = "files/audio/music_mood_liquid_honey.mp3"
    }
}
