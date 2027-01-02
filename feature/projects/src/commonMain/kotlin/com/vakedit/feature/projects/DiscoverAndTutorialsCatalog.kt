package com.vakedit.feature.projects

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.SpeedPreset

/**
 * Curated Discover template preset & tutorial catalog grounded in VakEdit's actual editor features.
 */
data class DiscoverTemplateItem(
    val id: String,
    val title: String,
    val category: String,
    val subtitle: String,
    val aspectRatio: AspectRatio,
    val clipSlots: Int,
    val durationHint: String,
    val lutFilter: LutFilter,
    val lutIntensity: Float,
    val speedPresetPoints: List<SpeedPoint> = SpeedPoint.defaultCurve(),
    val captionHeadline: String,
    val captionFontId: String,
    val captionColorArgb: Long,
    val isFeatured: Boolean = false
)

enum class TutorialCategory(val label: String) {
    ALL("All"),
    CAPTIONS("AI Captions"),
    SPEED("Speed"),
    COLOR("Color & LUTs"),
    AUDIO("Audio & FX"),
    WORKFLOW("Workflow")
}

data class TutorialGuideItem(
    val id: String,
    val number: String,
    val title: String,
    val category: TutorialCategory,
    val durationLabel: String,
    val level: String,
    val summary: String,
    val steps: List<String>,
    val isFeatured: Boolean = false
)

object DiscoverAndTutorialsCatalog {
    val Categories: List<String> = listOf(
        "All",
        "Auto-Captions",
        "Travel",
        "Podcast",
        "Cinematic",
        "Product"
    )

    val Templates: List<DiscoverTemplateItem> = listOf(
        DiscoverTemplateItem(
            id = "tpl_travel_vlog",
            title = "Travel & Vlog Story Pack",
            category = "Travel",
            subtitle = "Beat-synced cuts, warm sunset grade & stylized travel title",
            aspectRatio = AspectRatio.RATIO_9_16,
            clipSlots = 3,
            durationHint = "20s",
            lutFilter = LutFilter.SL_KODAK,
            lutIntensity = 0.85f,
            captionHeadline = "WANDER MORE",
            captionFontId = "bebas_neue",
            captionColorArgb = 0xFFFFDF36L,
            isFeatured = true
        ),
        DiscoverTemplateItem(
            id = "tpl_podcast_hook",
            title = "Podcast Hook + Karaoke Reels",
            category = "Auto-Captions",
            subtitle = "Crisp contrast LUT + bold word-highlighted creator captions",
            aspectRatio = AspectRatio.RATIO_9_16,
            clipSlots = 2,
            durationHint = "15s",
            lutFilter = LutFilter.CINEMATIC,
            lutIntensity = 0.7f,
            captionHeadline = "LISTEN CLOSELY",
            captionFontId = "oswald",
            captionColorArgb = 0xFFFFFFFFL
        ),
        DiscoverTemplateItem(
            id = "tpl_night_luts",
            title = "Neon Night Drive",
            category = "Cinematic",
            subtitle = "Cool cyberpunk 3D LUT + dynamic speed ramp entry",
            aspectRatio = AspectRatio.RATIO_9_16,
            clipSlots = 2,
            durationHint = "24s",
            lutFilter = LutFilter.SL_BLUE,
            lutIntensity = 0.9f,
            speedPresetPoints = SpeedPreset.MONTAGE.points,
            captionHeadline = "MIDNIGHT RUN",
            captionFontId = "poppins",
            captionColorArgb = 0xFF7A78FFL
        ),
        DiscoverTemplateItem(
            id = "tpl_recap_2026",
            title = "Recap Highlights Reel",
            category = "Podcast",
            subtitle = "Fast-cut montage curve + editorial serif headline",
            aspectRatio = AspectRatio.RATIO_9_16,
            clipSlots = 4,
            durationHint = "30s",
            lutFilter = LutFilter.FILM,
            lutIntensity = 0.75f,
            speedPresetPoints = SpeedPreset.HERO.points,
            captionHeadline = "BEST MOMENTS",
            captionFontId = "playfair_display",
            captionColorArgb = 0xFFFFFFFFL
        ),
        DiscoverTemplateItem(
            id = "tpl_product_split",
            title = "Product Showcase",
            category = "Product",
            subtitle = "Clean 1:1 square product showcase with crisp B&W or Film look",
            aspectRatio = AspectRatio.RATIO_1_1,
            clipSlots = 2,
            durationHint = "12s",
            lutFilter = LutFilter.NONE,
            lutIntensity = 0.0f,
            captionHeadline = "NEW DROP",
            captionFontId = "raleway",
            captionColorArgb = 0xFFFFFFFFL
        ),
        DiscoverTemplateItem(
            id = "tpl_widescreen_film",
            title = "16:9 Cinema Essay",
            category = "Cinematic",
            subtitle = "Widescreen cinema frame with subtle film grade & bottom subtitles",
            aspectRatio = AspectRatio.RATIO_16_9,
            clipSlots = 3,
            durationHint = "45s",
            lutFilter = LutFilter.CINEMATIC,
            lutIntensity = 0.8f,
            captionHeadline = "CHAPTER ONE",
            captionFontId = "playfair_display",
            captionColorArgb = 0xFFF5C6E8L
        )
    )

    val Tutorials: List<TutorialGuideItem> = listOf(
        TutorialGuideItem(
            id = "tut_whisper_captions",
            number = "00",
            title = "Master Whisper AI Auto-Captions",
            category = TutorialCategory.CAPTIONS,
            durationLabel = "2 min",
            level = "Beginner",
            summary = "Transcribe dialogue offline or in cloud, customize bundled OFL font presets, and export .SRT or burned-in karaoke captions.",
            steps = listOf(
                "Open any project in the Editor and tap Text in the bottom tool bar.",
                "Select Auto Caption (AI) — runs offline on-device VAD/Whisper or cloud Whisper Studio when signed in.",
                "Choose Sentence, Word-by-Word Karaoke, or Multi-Layer caption tracks.",
                "Customize font (Bebas Neue, Oswald, Poppins, Playfair, etc.), color swatches, border, and shadow, then tap Save Style."
            ),
            isFeatured = true
        ),
        TutorialGuideItem(
            id = "tut_speed_ramps",
            number = "01",
            title = "Bezier Speed Ramps (1/8x–8x)",
            category = TutorialCategory.SPEED,
            durationLabel = "3 min",
            level = "Intermediate",
            summary = "Shape smooth slow-motion dips and hyper-fast transitions using Bezier speed curve keyframes and presets.",
            steps = listOf(
                "Select a video clip on the timeline and open Speed.",
                "Switch to Curve mode and pick Montage, Hero, or Bullet, or tap + Add to insert custom control points.",
                "Drag curve handles vertically between 1/8x and 8x and scrub to verify smooth audio/video timing.",
                "Tap the check button to commit your speed ramp to the undo stack."
            )
        ),
        TutorialGuideItem(
            id = "tut_luts_color",
            number = "02",
            title = "3D .cube LUTs & Color Wheels",
            category = TutorialCategory.COLOR,
            durationLabel = "3 min",
            level = "Intermediate",
            summary = "Apply film-grade .cube 3D LUTs and fine-tune Lift, Gamma, Gain, Exposure, and 8-band HSL sliders.",
            steps = listOf(
                "Open Filters to apply bundled CC0 .cube 3D LUTs (Cine, Warm, Cool, Film, Mono) and dial Intensity.",
                "Open Pro Color for Exposure, Contrast, Highlights, Shadows, and DaVinci-style Color Wheels.",
                "Toggle Before / After preview to compare your grade against the original clip.",
                "Use Copy Edit Style to paste the exact color grade onto other clips."
            )
        ),
        TutorialGuideItem(
            id = "tut_audio_dsp",
            number = "03",
            title = "Voiceover, Ducking & 5-Band EQ",
            category = TutorialCategory.AUDIO,
            durationLabel = "4 min",
            level = "Pro Audio",
            summary = "Record voiceovers directly onto the timeline, auto-duck background music under speech, and polish vocals with 5-band EQ.",
            steps = listOf(
                "Tap Audio in the editor toolbar and switch between Music, Sound FX, or Device Audio.",
                "Use Voiceover to record directly into an isolated audio track.",
                "Enable Audio Ducking so background music automatically lowers when speech is detected.",
                "Apply Voice Isolation / Denoise and 5-band EQ presets for broadcast-ready loudness."
            )
        ),
        TutorialGuideItem(
            id = "tut_masks_chroma",
            number = "04",
            title = "Masks, Chroma Key & Transitions",
            category = TutorialCategory.AUDIO,
            durationLabel = "4 min",
            level = "Compositing",
            summary = "Combine video overlays, SDF feathered masks, green-screen chroma removal, and GPU shader transitions.",
            steps = listOf(
                "Add a second clip using Overlay to stack picture-in-picture layers.",
                "Open Mask to apply Circle, Rectangle, Linear, Mirror, or Star masks with Feather and Invert controls.",
                "Use Chroma Key to remove green/blue backgrounds with edge spill suppression.",
                "Tap the transition handle between clips to add Dissolve, Whip Pan, Glitch, or Zoom transitions."
            )
        ),
        TutorialGuideItem(
            id = "tut_folders_templates",
            number = "05",
            title = "Folders, .vak Templates & 4K Export",
            category = TutorialCategory.WORKFLOW,
            durationLabel = "2 min",
            level = "Workflow",
            summary = "Organize projects into folders, reuse .vak templates from Search, recover from Trash, and export up to 4K 60fps.",
            steps = listOf(
                "Tap + New Folder on the Home screen to organize reels by client, topic, or campaign.",
                "Use multi-select or the ... menu on any project to Move to Folder or Move to Trash.",
                "Save any project look as a reusable .vak template inside Version History & Templates.",
                "Tap Export to render offline at 720p, 1080p, or 4K (24/30/60 FPS) or batch-export multiple aspect ratios."
            )
        )
    )

    fun findTemplateById(id: String?): DiscoverTemplateItem? =
        if (id.isNullOrBlank()) null else Templates.firstOrNull { it.id == id }
}
