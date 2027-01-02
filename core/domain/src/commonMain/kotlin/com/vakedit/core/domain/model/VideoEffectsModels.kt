package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Categorized transition groups matching VN Video Editor (`Base`, `Matte`, `Effect`).
 */
@Serializable
enum class TransitionCategory(val displayName: String) {
    BASE("Base"),
    MATTE("Matte"),
    EFFECT("Effect")
}

/**
 * Progress easing curves applied to clip transitions.
 */
@Serializable
enum class TransitionEasing(val displayName: String) {
    LINEAR("Linear"),
    EASE_IN_OUT_CUBIC("Smooth"),
    EASE_OUT_QUINT("Snappy");

    fun apply(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> x
            EASE_IN_OUT_CUBIC -> if (x < 0.5f) {
                4f * x * x * x
            } else {
                val f = -2f * x + 2f
                1f - (f * f * f) / 2f
            }
            EASE_OUT_QUINT -> {
                val inv = 1f - x
                1f - inv * inv * inv * inv * inv
            }
        }
    }
}

/**
 * GPU shader / compositor transition types between adjacent timeline clips (Screen 30).
 *
 * Preserves all legacy enum names (`NONE`, `DISSOLVE`, `FADE`, `WIPE`, `ZOOM`, `GLITCH`,
 * `WHIP_PAN`, `SLIDE`, `SPIN`, `BLUR`, `CROSSFADE`) for backward-compatible JSON deserialization.
 */
@Serializable
enum class TransitionType(
    val category: TransitionCategory?,
    val displayName: String,
    val shaderId: Int,
    val defaultDurationMs: Long = 800L,
    val effectKey: String,
    val defaultEasing: TransitionEasing = TransitionEasing.EASE_IN_OUT_CUBIC
) {
    NONE(null, "None", 0, 0L, "none", TransitionEasing.LINEAR),

    // Base (12 transitions)
    FADE(TransitionCategory.BASE, "Black", 1, 800L, "base_black"),
    WHITE_FLASH(TransitionCategory.BASE, "White", 2, 600L, "base_white"),
    ZOOM(TransitionCategory.BASE, "Zoom 1", 3, 700L, "base_zoom_1", TransitionEasing.EASE_OUT_QUINT),
    ZOOM_OUT_TUNNEL(TransitionCategory.BASE, "Zoom 2", 4, 700L, "base_zoom_2", TransitionEasing.EASE_OUT_QUINT),
    DISSOLVE(TransitionCategory.BASE, "Dissolve 1", 5, 800L, "base_dissolve_1"),
    CROSSFADE(TransitionCategory.BASE, "Dissolve 2", 6, 800L, "base_dissolve_2"),
    SLIDE(TransitionCategory.BASE, "Slide Left", 7, 700L, "base_slide_left", TransitionEasing.EASE_OUT_QUINT),
    PUSH_RIGHT(TransitionCategory.BASE, "Push", 8, 700L, "base_push_right", TransitionEasing.EASE_OUT_QUINT),
    WIPE(TransitionCategory.BASE, "Wipe", 9, 800L, "base_wipe"),
    BLUR(TransitionCategory.BASE, "Blur", 10, 700L, "base_blur"),
    SPIN(TransitionCategory.BASE, "Rotate 1", 11, 700L, "base_rotate_1", TransitionEasing.EASE_OUT_QUINT),
    BLINK(TransitionCategory.BASE, "Blink", 12, 500L, "base_blink"),

    // Matte (12 transitions — procedural SDF / alpha-mask / geometric matte reveals)
    MATTE_CIRCLE(TransitionCategory.MATTE, "Circle Iris", 13, 800L, "matte_circle"),
    MATTE_DIAMOND(TransitionCategory.MATTE, "Diamond", 14, 800L, "matte_diamond"),
    MATTE_RECTANGLE(TransitionCategory.MATTE, "Box Split", 15, 800L, "matte_rectangle"),
    MATTE_BLINDS_H(TransitionCategory.MATTE, "Blinds H", 16, 800L, "matte_blinds_h"),
    MATTE_BLINDS_V(TransitionCategory.MATTE, "Blinds V", 17, 800L, "matte_blinds_v"),
    MATTE_DIAGONAL(TransitionCategory.MATTE, "Diagonal", 18, 800L, "matte_diagonal"),
    MATTE_BARN_DOOR(TransitionCategory.MATTE, "Barn Door", 19, 800L, "matte_barn_door"),
    MATTE_RADIAL_CLOCK(TransitionCategory.MATTE, "Clock Sweep", 20, 800L, "matte_radial_clock"),
    MATTE_GRID(TransitionCategory.MATTE, "Grid Mosaic", 21, 800L, "matte_grid"),
    MATTE_INK(TransitionCategory.MATTE, "Ink Splash", 22, 900L, "matte_ink"),
    MATTE_BRUSH(TransitionCategory.MATTE, "Paint Brush", 23, 850L, "matte_brush"),
    MATTE_STAR(TransitionCategory.MATTE, "Starburst", 24, 800L, "matte_star"),

    // Effect (12 transitions — camera shake, glitch, light leak, optical & warp FX)
    GLITCH(TransitionCategory.EFFECT, "Glitch", 25, 600L, "fx_glitch"),
    FX_RGB_SPLIT(TransitionCategory.EFFECT, "RGB Split", 26, 600L, "fx_rgb_split"),
    WHIP_PAN(TransitionCategory.EFFECT, "Whip Pan", 27, 500L, "fx_whip_pan", TransitionEasing.EASE_OUT_QUINT),
    FX_SHAKE_1(TransitionCategory.EFFECT, "Shake 1", 28, 500L, "fx_shake_1", TransitionEasing.EASE_OUT_QUINT),
    FX_SHAKE_2(TransitionCategory.EFFECT, "Shake 2", 29, 500L, "fx_shake_2", TransitionEasing.EASE_OUT_QUINT),
    FX_LIGHT_LEAK(TransitionCategory.EFFECT, "Light Leak", 30, 800L, "fx_light_leak"),
    FX_FILM_BURN(TransitionCategory.EFFECT, "Film Burn", 31, 800L, "fx_film_burn"),
    FX_PIXELATE(TransitionCategory.EFFECT, "Pixelate", 32, 700L, "fx_pixelate"),
    FX_RIPPLE(TransitionCategory.EFFECT, "Ripple", 33, 800L, "fx_ripple"),
    FX_SWIRL(TransitionCategory.EFFECT, "Swirl", 34, 750L, "fx_swirl"),
    FX_ZOOM_BLUR(TransitionCategory.EFFECT, "Zoom Blur", 35, 600L, "fx_zoom_blur", TransitionEasing.EASE_OUT_QUINT),
    FX_KALEIDOSCOPE(TransitionCategory.EFFECT, "Prism", 36, 750L, "fx_kaleidoscope");

    companion object {
        fun byCategory(category: TransitionCategory): List<TransitionType> =
            entries.filter { it.category == category }

        fun fromShaderId(shaderId: Int): TransitionType =
            entries.firstOrNull { it.shaderId == shaderId } ?: NONE
    }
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
    val alignment: TransitionAlignment = TransitionAlignment.CENTER_AT_CUT,
    val easing: TransitionEasing = TransitionEasing.EASE_IN_OUT_CUBIC
) {
    fun easedProgress(rawProgress: Float): Float = easing.apply(rawProgress)
}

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
