package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Target export & preview canvas aspect ratio presets (Figma Frame 8).
 */
@Serializable
enum class AspectRatio(
    val label: String,
    val widthRatio: Float?,
    val heightRatio: Float?
) {
    FREE("Free", null, null),
    RATIO_1_1("1:1", 1f, 1f),
    RATIO_4_5("4:5", 4f, 5f),
    RATIO_16_9("16:9", 16f, 9f),
    RATIO_3_4("3:4", 3f, 4f),
    RATIO_9_16("9:16", 9f, 16f);

    val ratioValue: Float?
        get() = if (widthRatio != null && heightRatio != null) widthRatio / heightRatio else null
}

/**
 * Framing behavior inside the active aspect ratio bounds (Figma Frame 8).
 */
@Serializable
enum class CropMode(val label: String) {
    CROP("Crop"),
    FIT("Fit")
}
