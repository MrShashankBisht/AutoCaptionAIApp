package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * GPU shader / compositor transition types between adjacent timeline clips (Screen 30).
 */
@Serializable
enum class TransitionType(val displayName: String) {
    NONE("None"),
    DISSOLVE("Dissolve"),
    FADE("Fade"),
    WIPE("Wipe"),
    ZOOM("Zoom"),
    GLITCH("Glitch"),
    WHIP_PAN("Whip Pan"),
    SLIDE("Slide"),
    SPIN("Spin"),
    BLUR("Blur"),
    CROSSFADE("Crossfade")
}

@Serializable
enum class TransitionAlignment(val displayName: String) {
    CENTER_AT_CUT("Center"),
    START("Start"),
    END("End")
}

@Serializable
data class ClipTransition(
    val type: TransitionType = TransitionType.NONE,
    val durationMs: Long = 600L,
    val alignment: TransitionAlignment = TransitionAlignment.CENTER_AT_CUT
)

/**
 * GPU blend modes for video clips and overlays (Screen 32).
 */
@Serializable
enum class BlendMode(val displayName: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    SOFT_LIGHT("Soft Light"),
    HARD_LIGHT("Hard Light"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    DIFFERENCE("Difference")
}

/**
 * SDF Mask shapes for video clips and overlays (Screen 31).
 */
@Serializable
enum class MaskShape(val displayName: String, val shaderId: Int) {
    NONE("None", 0),
    CUSTOM("Custom", 6),
    LINEAR("Linear", 3),
    MIRROR("Mirror", 4),
    CIRCLE("Radial", 1),
    RECTANGLE("Rectangle", 2),
    HEART("Heart", 7),
    STAR("Star", 5),
    DIAMOND("Diamond", 8),
    TRIANGLE("Triangle", 9)
}

@Serializable
data class MaskPoint(
    val xNorm: Float,
    val yNorm: Float
)

@Serializable
data class MaskKeyframe(
    val timeOffsetMs: Long,
    val positionXNorm: Float = 0.5f,
    val positionYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val scaleX: Float = 1.0f,
    val scaleY: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val feather: Float = 0.08f,
    val cornerRadius: Float = 0.08f,
    val customPoints: List<MaskPoint> = emptyList()
)

@Serializable
data class LayerMask(
    val shape: MaskShape = MaskShape.NONE,
    val feather: Float = 0.08f,
    val scale: Float = 1.0f,
    val scaleX: Float = 1.0f,
    val scaleY: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val positionXNorm: Float = 0.5f,
    val positionYNorm: Float = 0.5f,
    val cornerRadius: Float = 0.08f,
    val invert: Boolean = false,
    val customPoints: List<MaskPoint> = defaultCustomPoints(),
    val keyframes: List<MaskKeyframe> = emptyList()
) {
    val isActive: Boolean
        get() = shape != MaskShape.NONE

    companion object {
        const val MAX_CUSTOM_POINTS = 16
        const val MIN_CUSTOM_POINTS = 3

        fun defaultCustomPoints(): List<MaskPoint> = listOf(
            MaskPoint(0.25f, 0.25f),
            MaskPoint(0.75f, 0.25f),
            MaskPoint(0.75f, 0.75f),
            MaskPoint(0.25f, 0.75f)
        )
    }
}

@Serializable
enum class ReverseAudioMode(val displayName: String) {
    MUTE("Mute Audio"),
    REVERSE_AUDIO("Reverse Audio"),
    KEEP_PITCH("Keep Pitch")
}

/**
 * Lift / Gamma / Gain color wheel offsets (Screen 29).
 */
@Serializable
data class ColorWheelGrade(
    val liftR: Float = 0f,
    val liftG: Float = 0f,
    val liftB: Float = 0f,
    val liftLuma: Float = 0f,
    val gammaR: Float = 0f,
    val gammaG: Float = 0f,
    val gammaB: Float = 0f,
    val gammaLuma: Float = 0f,
    val gainR: Float = 0f,
    val gainG: Float = 0f,
    val gainB: Float = 0f,
    val gainLuma: Float = 0f
) {
    fun isIdentity(): Boolean =
        liftR == 0f && liftG == 0f && liftB == 0f && liftLuma == 0f &&
            gammaR == 0f && gammaG == 0f && gammaB == 0f && gammaLuma == 0f &&
            gainR == 0f && gainG == 0f && gainB == 0f && gainLuma == 0f
}

@Serializable
enum class HslBand(val displayName: String, val centerHueDeg: Float) {
    RED("Red", 0f),
    ORANGE("Orange", 30f),
    YELLOW("Yellow", 60f),
    GREEN("Green", 120f),
    CYAN("Cyan", 180f),
    BLUE("Blue", 240f),
    PURPLE("Purple", 275f),
    MAGENTA("Magenta", 315f)
}

@Serializable
data class HslBandAdjustment(
    val hueShiftDeg: Float = 0f,
    val saturationScale: Float = 1f,
    val luminanceShift: Float = 0f
)

@Serializable
data class RgbCurvePoint(
    val x: Float,
    val y: Float
)

/**
 * Pro Color Grading model (Screens 28, 29, 37).
 */
@Serializable
data class ProColorGrade(
    val exposure: Float = 0f,      // -1..1
    val contrast: Float = 1f,      // 0.5..1.5
    val highlights: Float = 0f,    // -1..1
    val shadows: Float = 0f,       // -1..1
    val temperature: Float = 0f,   // -1..1
    val tint: Float = 0f,          // -1..1
    val saturation: Float = 1f,    // 0..2
    val vibrance: Float = 0f,      // -1..1
    val vignette: Float = 0f,      // 0..1
    val sharpen: Float = 0f,       // 0..1
    val colorWheels: ColorWheelGrade = ColorWheelGrade(),
    val hslAdjustments: Map<HslBand, HslBandAdjustment> = emptyMap(),
    val lumaCurve: List<RgbCurvePoint> = defaultCurvePoints(),
    val redCurve: List<RgbCurvePoint> = defaultCurvePoints(),
    val greenCurve: List<RgbCurvePoint> = defaultCurvePoints(),
    val blueCurve: List<RgbCurvePoint> = defaultCurvePoints()
) {
    fun isIdentity(): Boolean =
        exposure == 0f && contrast == 1f && highlights == 0f && shadows == 0f &&
            temperature == 0f && tint == 0f && saturation == 1f && vibrance == 0f &&
            vignette == 0f && sharpen == 0f && colorWheels.isIdentity() &&
            hslAdjustments.values.all { it.hueShiftDeg == 0f && it.saturationScale == 1f && it.luminanceShift == 0f }

    companion object {
        fun defaultCurvePoints(): List<RgbCurvePoint> = listOf(
            RgbCurvePoint(0f, 0f),
            RgbCurvePoint(0.5f, 0.5f),
            RgbCurvePoint(1f, 1f)
        )
    }
}

@Serializable
data class CustomColorPreset(
    val id: String,
    val name: String,
    val grade: ProColorGrade
)

@Serializable
enum class EffectCategory(val displayName: String) {
    CAMERA("Camera"),
    FILM("Film"),
    VISUAL("Visual")
}

/**
 * Categorized Video Effects Library (Screen 35).
 */
@Serializable
enum class VideoEffectType(val displayName: String, val category: EffectCategory) {
    CAMERA_SHAKE("Camera Shake", EffectCategory.CAMERA),
    ZOOM_SHAKE("Zoom Shake", EffectCategory.CAMERA),
    HANDHELD("Handheld", EffectCategory.CAMERA),
    FILM_GRAIN("Film Grain", EffectCategory.FILM),
    VHS_RETRO("VHS Retro", EffectCategory.FILM),
    LIGHT_LEAKS("Light Leaks", EffectCategory.FILM),
    CHROMATIC_ABERRATION("Chromatic Aberration", EffectCategory.VISUAL),
    BLUR("Blur", EffectCategory.VISUAL),
    BOKEH("Bokeh", EffectCategory.VISUAL),
    GLOW("Glow", EffectCategory.VISUAL),
    EDGE_FLASH("Edge Flash", EffectCategory.VISUAL),
    GLITCH("Glitch", EffectCategory.VISUAL)
}

@Serializable
data class VideoEffectInstance(
    val id: String,
    val type: VideoEffectType,
    val intensity: Float = 0.6f,
    val speed: Float = 1.0f,
    val isFavorite: Boolean = false
)

/**
 * Chroma Key & AI Background Removal configuration (Screen 36).
 */
@Serializable
data class ChromaKeyConfig(
    val enabled: Boolean = false,
    val keyColorArgb: Long = 0xFF00B140,
    val similarity: Float = 0.35f,
    val edgeRefinement: Float = 0.25f,
    val spillSuppression: Float = 0.4f,
    val aiBackgroundRemoval: Boolean = false
)

/**
 * Video Stabilization & Motion Blur configuration (Screen 37).
 */
@Serializable
data class StabilizationConfig(
    val enabled: Boolean = false,
    val strength: Float = 0.5f,
    val motionBlurStrength: Float = 0f
)
