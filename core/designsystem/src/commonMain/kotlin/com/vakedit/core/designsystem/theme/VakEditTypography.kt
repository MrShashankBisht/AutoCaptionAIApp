package com.vakedit.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import vakedit.core.designsystem.generated.resources.Res
import vakedit.core.designsystem.generated.resources.bebas_neue_regular
import vakedit.core.designsystem.generated.resources.inter_bold
import vakedit.core.designsystem.generated.resources.inter_light
import vakedit.core.designsystem.generated.resources.inter_medium
import vakedit.core.designsystem.generated.resources.inter_regular
import vakedit.core.designsystem.generated.resources.lobster_regular
import vakedit.core.designsystem.generated.resources.medula_one_regular
import vakedit.core.designsystem.generated.resources.oswald_medium
import vakedit.core.designsystem.generated.resources.playfair_display_bold
import vakedit.core.designsystem.generated.resources.poppins_semibold
import vakedit.core.designsystem.generated.resources.raleway_regular

/**
 * Complete typography scale extracted from Figma (`xzoaHTpDzLT5dDw0DNHg9B`), wired exclusively
 * to bundled offline OFL fonts in `composeResources/font/`.
 */
@Immutable
data class VakEditTypographySet(
    val brandSplash: TextStyle,
    val brandHeader: TextStyle,
    val projectCardTitle: TextStyle,
    val heroTitle: TextStyle,
    val heroSubtitle: TextStyle,
    val dialogTitle: TextStyle,
    val ctaButton: TextStyle,
    val screenTitle: TextStyle,
    val bodyMedium: TextStyle,
    val bodyRegular: TextStyle,
    val labelMedium: TextStyle,
    val labelRegular: TextStyle,
    val microBadge: TextStyle
)

/**
 * Metadata for an offline bundled overlay font shown in the Frame 14 font wheel.
 */
@Immutable
data class OverlayFontOption(
    val id: String,
    val displayName: String,
    val samplePreview: String
)

object VakEditOverlayFonts {
    val All: List<OverlayFontOption> = listOf(
        OverlayFontOption(id = "bebas_neue", displayName = "BEBAS NEUE", samplePreview = "BEBAS NEUE"),
        OverlayFontOption(id = "oswald", displayName = "Oswald", samplePreview = "Oswald"),
        OverlayFontOption(id = "poppins", displayName = "Poppins", samplePreview = "Poppins"),
        OverlayFontOption(id = "inter", displayName = "Inter", samplePreview = "Inter"),
        OverlayFontOption(id = "lobster", displayName = "Lobster", samplePreview = "Lobster"),
        OverlayFontOption(id = "playfair_display", displayName = "Playfair", samplePreview = "Playfair"),
        OverlayFontOption(id = "raleway", displayName = "Raleway", samplePreview = "Raleway"),
        OverlayFontOption(id = "medula_one", displayName = "Medula One", samplePreview = "STUDIO")
    )
}

@Composable
fun rememberInterFontFamily(): FontFamily {
    val light = Font(Res.font.inter_light, weight = FontWeight.Light)
    val regular = Font(Res.font.inter_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.inter_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.inter_bold, weight = FontWeight.Bold)
    return remember(light, regular, medium, bold) {
        FontFamily(light, regular, medium, bold)
    }
}

@Composable
fun rememberMedulaOneFontFamily(): FontFamily {
    val regular = Font(Res.font.medula_one_regular, weight = FontWeight.Normal)
    return remember(regular) { FontFamily(regular) }
}

/**
 * Resolves a [com.vakedit.core.domain.model.TextLayer.fontId] to its bundled OFL [FontFamily].
 */
@Composable
fun rememberOverlayFontFamily(fontId: String): FontFamily {
    val inter = rememberInterFontFamily()
    val medulaOne = rememberMedulaOneFontFamily()
    val bebas = Font(Res.font.bebas_neue_regular, weight = FontWeight.Normal)
    val oswald = Font(Res.font.oswald_medium, weight = FontWeight.Medium)
    val poppins = Font(Res.font.poppins_semibold, weight = FontWeight.SemiBold)
    val playfair = Font(Res.font.playfair_display_bold, weight = FontWeight.Bold)
    val lobster = Font(Res.font.lobster_regular, weight = FontWeight.Normal)
    val raleway = Font(Res.font.raleway_regular, weight = FontWeight.Normal)

    return remember(fontId, inter, medulaOne, bebas, oswald, poppins, playfair, lobster, raleway) {
        when (fontId) {
            "bebas_neue" -> FontFamily(bebas)
            "oswald" -> FontFamily(oswald)
            "poppins" -> FontFamily(poppins)
            "playfair_display" -> FontFamily(playfair)
            "lobster" -> FontFamily(lobster)
            "raleway" -> FontFamily(raleway)
            "medula_one" -> medulaOne
            else -> inter
        }
    }
}

@Composable
fun rememberVakEditTypography(): VakEditTypographySet {
    val inter = rememberInterFontFamily()
    val medulaOne = rememberMedulaOneFontFamily()

    return remember(inter, medulaOne) {
        VakEditTypographySet(
            brandSplash = TextStyle(
                fontFamily = medulaOne,
                fontWeight = FontWeight.Normal,
                fontSize = 68.56.sp,
                lineHeight = 72.sp,
                letterSpacing = 2.sp
            ),
            brandHeader = TextStyle(
                fontFamily = medulaOne,
                fontWeight = FontWeight.Normal,
                fontSize = 33.91.sp,
                lineHeight = 36.sp,
                letterSpacing = 1.2.sp
            ),
            projectCardTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.3).sp
            ),
            heroTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.2).sp
            ),
            heroSubtitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 26.5.sp
            ),
            dialogTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 23.sp
            ),
            ctaButton = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                lineHeight = 23.sp
            ),
            screenTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 23.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 21.sp
            ),
            bodyRegular = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp
            ),
            labelMedium = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            labelRegular = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            microBadge = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.2.sp
            )
        )
    }
}

internal fun fallbackVakEditTypography(): VakEditTypographySet = VakEditTypographySet(
    brandSplash = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 68.56.sp, lineHeight = 72.sp, letterSpacing = 2.sp),
    brandHeader = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 33.91.sp, lineHeight = 36.sp, letterSpacing = 1.2.sp),
    projectCardTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    heroTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp),
    heroSubtitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.5.sp),
    dialogTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp),
    ctaButton = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 23.sp),
    screenTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp),
    bodyRegular = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelRegular = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    microBadge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.2.sp)
)
