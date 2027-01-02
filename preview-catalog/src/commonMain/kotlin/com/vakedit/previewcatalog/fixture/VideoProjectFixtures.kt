package com.vakedit.previewcatalog.fixture

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPreset
import com.vakedit.core.domain.model.StickerKind
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject

/**
 * Rich deterministic [VideoProject] fixtures matching Figma Frames 4..15
 * for isolated previews and catalog browsing.
 */
object VideoProjectFixtures {

    val lighthouseDemoProject = VideoProject(
        id = "proj_lighthouse",
        title = "LIGHTHOUSE",
        createdAtEpochMs = 1_670_716_800_000L, // 11 Dec 2022
        updatedAtEpochMs = 1_670_716_800_000L,
        aspectRatio = AspectRatio.RATIO_9_16,
        cropMode = CropMode.CROP,
        clips = listOf(
            VideoClip(
                id = "clip_lighthouse_1",
                sourceUri = "files/demo/lighthouse_sample.mp4",
                sourceDurationMs = 12_000L,
                trimStartMs = 0L,
                trimEndMs = 8_200L,
                timelineStartMs = 0L,
                lutFilter = LutFilter.CINEMATIC,
                lutIntensity = 0.78f,
                speedCurve = SpeedPreset.NORMAL.points,
                transitionOut = ClipTransition(type = TransitionType.MATTE_CIRCLE, durationMs = 800L),
                volume = 0.9f
            ),
            VideoClip(
                id = "clip_lighthouse_2",
                sourceUri = "files/demo/lighthouse_waves.mp4",
                sourceDurationMs = 9_500L,
                trimStartMs = 1_000L,
                trimEndMs = 7_000L,
                timelineStartMs = 8_200L,
                lutFilter = LutFilter.SL_KODAK,
                lutIntensity = 0.65f,
                speedCurve = SpeedPreset.MONTAGE.points,
                volume = 0.7f
            )
        ),
        textLayers = listOf(
            TextLayer(
                id = "text_lighthouse_title",
                text = "LAST SHOT",
                startMs = 600L,
                endMs = 5_400L,
                fontId = "playfair_display",
                fontSizeSp = 36f,
                letterSpacingEm = 0.12f,
                lineHeightMultiplier = 1.15f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFF,
                hasShadow = true,
                opacity = 1.0f,
                offsetXNorm = 0.5f,
                offsetYNorm = 0.42f
            ),
            TextLayer(
                id = "text_lighthouse_sub",
                text = "Nordic Coast • 05:42 AM",
                startMs = 2_000L,
                endMs = 8_000L,
                fontId = "oswald",
                fontSizeSp = 18f,
                letterSpacingEm = 0.06f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFF7A78FF,
                opacity = 0.95f,
                offsetXNorm = 0.5f,
                offsetYNorm = 0.53f
            )
        ),
        stickerLayers = listOf(
            StickerLayer(
                id = "stk_preview_1",
                assetId = "stk_sparkle",
                label = "Sparkle GIF",
                kind = StickerKind.GIF,
                startMs = 1_200L,
                endMs = 4_800L
            )
        ),
        audioClips = listOf(
            AudioClip(
                id = "audio_liquid_honey",
                assetPath = "files/audio/music_mood_liquid_honey.mp3",
                title = "Liquid Honey",
                category = AudioCategory.MOOD,
                startMs = 0L,
                endMs = 14_200L,
                volume = 0.75f,
                fadeInMs = 500L,
                fadeOutMs = 1_200L,
                isSfx = false
            ),
            AudioClip(
                id = "sfx_whoosh_1",
                assetPath = "files/audio/sfx_whoosh.wav",
                title = "Whoosh",
                category = AudioCategory.SFX,
                startMs = 8_000L,
                endMs = 8_900L,
                volume = 0.9f,
                isSfx = true
            )
        )
    )

    val speedRampShowcaseProject = VideoProject(
        id = "proj_speed_ramp",
        title = "URBAN DRIFT",
        createdAtEpochMs = 1_764_800_000_000L,
        updatedAtEpochMs = 1_764_850_000_000L,
        aspectRatio = AspectRatio.RATIO_4_5,
        cropMode = CropMode.FIT,
        clips = listOf(
            VideoClip(
                id = "clip_urban_1",
                sourceUri = "asset://demo/neon_rain.mp4",
                sourceDurationMs = 18_400L,
                trimStartMs = 2_000L,
                trimEndMs = 14_000L,
                timelineStartMs = 0L,
                lutFilter = LutFilter.SL_BLUE,
                lutIntensity = 0.85f,
                speedCurve = SpeedPreset.BULLET.points,
                volume = 0.8f
            )
        ),
        textLayers = listOf(
            TextLayer(
                id = "text_urban_1",
                text = "Origin",
                startMs = 500L,
                endMs = 4_500L,
                fontId = "lobster",
                fontSizeSp = 40f,
                textColorArgb = 0xFFFFDF36,
                borderColorArgb = 0xFF000000,
                hasShadow = true,
                offsetXNorm = 0.5f,
                offsetYNorm = 0.48f
            )
        ),
        stickerLayers = listOf(
            StickerLayer(
                id = "stk_preview_1",
                assetId = "stk_sparkle",
                label = "Sparkle GIF",
                kind = StickerKind.GIF,
                startMs = 1_200L,
                endMs = 4_800L
            )
        ),
        audioClips = listOf(
            AudioClip(
                id = "audio_travel_drift",
                assetPath = "files/audio/music_travel_drift.mp3",
                title = "Night Drift",
                category = AudioCategory.TRAVEL,
                startMs = 0L,
                endMs = 12_000L,
                volume = 0.85f
            )
        )
    )

    val allProjects: List<VideoProject> = listOf(
        lighthouseDemoProject,
        speedRampShowcaseProject
    )
}
