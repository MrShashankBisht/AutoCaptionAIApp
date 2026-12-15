package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Horizontal paragraph alignment for [TextLayer].
 */
@Serializable
enum class TextAlignment {
    START,
    CENTER,
    END
}

/**
 * Curated text style presets matching Figma Frame 9 (`Style`).
 */
@Serializable
enum class TextStylePreset(
    val id: String,
    val displayName: String,
    val fontId: String,
    val textColorArgb: Long,
    val borderColorArgb: Long?,
    val hasShadow: Boolean
) {
    LAST_SHOT(
        id = "last_shot",
        displayName = "LAST SHOT",
        fontId = "playfair_display",
        textColorArgb = 0xFFFFFFFF,
        borderColorArgb = null,
        hasShadow = true
    ),
    ORIGIN(
        id = "origin",
        displayName = "Origin",
        fontId = "lobster",
        textColorArgb = 0xFFFFFFFF,
        borderColorArgb = 0xFF000000,
        hasShadow = true
    ),
    BOLD_HEADLINE(
        id = "bold_headline",
        displayName = "HEADLINE",
        fontId = "bebas_neue",
        textColorArgb = 0xFFFFDF36,
        borderColorArgb = 0xFF000000,
        hasShadow = false
    ),
    CLEAN_SANS(
        id = "clean_sans",
        displayName = "Clean Sans",
        fontId = "poppins",
        textColorArgb = 0xFFFFFFFF,
        borderColorArgb = null,
        hasShadow = false
    ),
    NEON_PURPLE(
        id = "neon_purple",
        displayName = "Neon",
        fontId = "oswald",
        textColorArgb = 0xFF7A78FF,
        borderColorArgb = 0xFFFFFFFF,
        hasShadow = true
    )
}

/**
 * Immutable text overlay layer positioned in normalized canvas coordinates (`0.0f..1.0f`).
 */
@Serializable
data class TextLayer(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val fontId: String = DEFAULT_FONT_ID,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val letterSpacingEm: Float = 0.0f,
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val textColorArgb: Long = 0xFFFFFFFF,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean = false,
    val opacity: Float = 1.0f,
    val offsetXNorm: Float = 0.5f,
    val offsetYNorm: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val trackLane: Int = 0,
    val keyframes: List<LayerKeyframe> = emptyList(),
    val isLocked: Boolean = false
) {
    init {
        require(id.isNotBlank()) { "TextLayer id must not be blank" }
        require(startMs >= 0L) { "startMs must be >= 0, was $startMs" }
        require(endMs > startMs) { "endMs ($endMs) must be > startMs ($startMs)" }
        require(fontId.isNotBlank()) { "fontId must not be blank" }
        require(fontSizeSp > 0f) { "fontSizeSp must be > 0, was $fontSizeSp" }
        require(lineHeightMultiplier > 0f) {
            "lineHeightMultiplier must be > 0, was $lineHeightMultiplier"
        }
        require(opacity in 0f..1f) { "opacity must be in 0..1, was $opacity" }
        require(scale > 0f) { "scale must be > 0, was $scale" }
    }

    val durationMs: Long
        get() = endMs - startMs

    fun baseTransform(): EvaluatedTransform = EvaluatedTransform(
        offsetXNorm = offsetXNorm,
        offsetYNorm = offsetYNorm,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity
    )

    companion object {
        const val DEFAULT_FONT_ID = "oswald"
        const val DEFAULT_FONT_SIZE_SP = 28f
        const val MIN_DURATION_MS = 200L
    }
}
