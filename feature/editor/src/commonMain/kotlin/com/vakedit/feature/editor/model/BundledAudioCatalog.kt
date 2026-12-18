package com.vakedit.feature.editor.model

import com.vakedit.core.domain.model.AudioCategory

/**
 * Metadata for a bundled CC0 offline music track or SFX inside
 * `:core:designsystem/src/commonMain/composeResources/files/audio/`.
 */
data class BundledAudioItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val assetPath: String,
    val category: AudioCategory,
    val defaultDurationMs: Long,
    val isSfx: Boolean
)

object BundledAudioCatalog {
    val MusicTracks: List<BundledAudioItem> = listOf(
        BundledAudioItem(
            id = "track_liquid_honey",
            title = "Liquid Honey",
            subtitle = "Warm ambient synth • CC0",
            assetPath = "files/audio/music_mood_liquid_honey.mp3",
            category = AudioCategory.MOOD,
            defaultDurationMs = 16_000L,
            isSfx = false
        ),
        BundledAudioItem(
            id = "track_horizon",
            title = "Horizon Pad",
            subtitle = "Airy harmonic swell • CC0",
            assetPath = "files/audio/music_harmony_horizon.mp3",
            category = AudioCategory.HARMONY,
            defaultDurationMs = 16_000L,
            isSfx = false
        ),
        BundledAudioItem(
            id = "track_coastal_drift",
            title = "Coastal Drift",
            subtitle = "Upbeat travel pulse • CC0",
            assetPath = "files/audio/music_travel_drift.mp3",
            category = AudioCategory.TRAVEL,
            defaultDurationMs = 16_000L,
            isSfx = false
        )
    )

    val SfxClips: List<BundledAudioItem> = listOf(
        BundledAudioItem(
            id = "sfx_whoosh",
            title = "Transition Whoosh",
            subtitle = "0.6s air sweep • CC0",
            assetPath = "files/audio/sfx_whoosh.wav",
            category = AudioCategory.SFX,
            defaultDurationMs = 600L,
            isSfx = true
        ),
        BundledAudioItem(
            id = "sfx_shutter",
            title = "Shutter Click",
            subtitle = "0.2s mechanical snap • CC0",
            assetPath = "files/audio/sfx_shutter_click.wav",
            category = AudioCategory.SFX,
            defaultDurationMs = 200L,
            isSfx = true
        ),
        BundledAudioItem(
            id = "sfx_boom",
            title = "Cinematic Boom",
            subtitle = "1.2s sub-bass impact • CC0",
            assetPath = "files/audio/sfx_cinematic_boom.wav",
            category = AudioCategory.SFX,
            defaultDurationMs = 1_200L,
            isSfx = true
        )
    )
}
