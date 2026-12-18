package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Bundled CC0 3D LUT color grading presets (Figma Frame 7).
 */
@Serializable
enum class LutFilter(
    val id: String,
    val displayName: String,
    val cubeAssetPath: String?
) {
    NONE("none", "None", null),
    CINEMATIC("cinematic", "Cinematic", "files/luts/cinematic.cube"),
    FILM("film", "Film", "files/luts/film.cube"),
    SL_KODAK("sl_kodak", "SL Kodak", "files/luts/sl_kodak.cube"),
    SL_BLUE("sl_blue", "SL Blue", "files/luts/sl_blue.cube"),
    MOODY_BW("moody_bw", "Moody B&W", "files/luts/moody_bw.cube")
}
