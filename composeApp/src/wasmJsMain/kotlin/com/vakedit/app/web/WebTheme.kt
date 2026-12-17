package com.vakedit.app.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vakedit.core.designsystem.theme.VakEditColors
import com.vakedit.core.designsystem.theme.rememberInterFontFamily
import kotlinx.browser.window

enum class WebRoute(val hash: String, val navLabel: String) {
    HOME("#/", "Home"),
    FEATURES("#/features", "Features"),
    FONTS("#/fonts", "Fonts & Style"),
    ABOUT("#/about", "Vision & About"),
    CAREERS("#/careers", "Careers"),
    FEEDBACK("#/feedback", "Feedback & Connect");

    companion object {
        fun fromHash(rawHash: String): WebRoute {
            val normalized = rawHash.trim().lowercase()
            return when {
                normalized.startsWith("#/features") -> FEATURES
                normalized.startsWith("#/fonts") -> FONTS
                normalized.startsWith("#/about") || normalized.startsWith("#/vision") -> ABOUT
                normalized.startsWith("#/careers") -> CAREERS
                normalized.startsWith("#/feedback") || normalized.startsWith("#/connect") -> FEEDBACK
                else -> HOME
            }
        }
    }
}

object WebColors {
    val BgPrimary = VakEditColors.BackgroundPrimary
    val BgScrimDark = VakEditColors.BackgroundScrimDark
    val SurfaceDarkest = VakEditColors.SurfaceDarkest
    val SurfaceElevated = VakEditColors.SurfaceElevated
    val SurfaceCard = VakEditColors.SurfaceCard
    val SurfaceTimelineTrack = VakEditColors.SurfaceTimelineTrack
    val SurfaceGlass = Color(0xDB0F0F14)

    val BorderSubtle = VakEditColors.BorderSubtle
    val BorderGlow = VakEditColors.AccentPurpleGlow
    val GridLineSubtle = VakEditColors.GridLineSubtle

    val AccentPurple = VakEditColors.AccentPurple
    val AccentMagenta = VakEditColors.AccentMagenta
    val AccentPink = VakEditColors.AccentPink
    val AccentTint = Color(0x267A78FF)
    val StatusGreen = VakEditColors.StatusIndicatorGreen

    val TextPrimary = VakEditColors.TextPrimary
    val TextBody = Color(0xFFB0B0BD)
    val TextSubtle = Color(0xFFD4D4DE)
    val TextSecondary = VakEditColors.TextSecondary
    val TextDisabled = VakEditColors.TextDisabled

    val BrandGradient: Brush = Brush.linearGradient(
        colors = listOf(AccentPurple, AccentMagenta, AccentPink),
        start = Offset.Zero,
        end = Offset(320f, 120f)
    )
}

@Immutable
data class WebTypographySet(
    val displayHero: TextStyle,
    val displaySection: TextStyle,
    val cardTitle: TextStyle,
    val subTitle: TextStyle,
    val bodyLead: TextStyle,
    val bodyDefault: TextStyle,
    val bodySmall: TextStyle,
    val eyebrow: TextStyle,
    val monoCommand: TextStyle
)

@Composable
fun rememberWebTypography(isMobile: Boolean): WebTypographySet {
    val inter = rememberInterFontFamily()
    val mono = FontFamily.Monospace

    return remember(inter, mono, isMobile) {
        WebTypographySet(
            displayHero = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = if (isMobile) 38.sp else 64.sp,
                lineHeight = if (isMobile) 42.sp else 68.sp,
                letterSpacing = if (isMobile) (-1.0).sp else (-1.6).sp,
                color = WebColors.TextPrimary
            ),
            displaySection = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = if (isMobile) 30.sp else 44.sp,
                lineHeight = if (isMobile) 36.sp else 50.sp,
                letterSpacing = (-1.0).sp,
                color = WebColors.TextPrimary
            ),
            cardTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.3).sp,
                color = WebColors.TextPrimary
            ),
            subTitle = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                letterSpacing = (-0.2).sp,
                color = WebColors.TextPrimary
            ),
            bodyLead = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = if (isMobile) 16.sp else 18.sp,
                lineHeight = if (isMobile) 25.sp else 28.sp,
                color = WebColors.TextBody
            ),
            bodyDefault = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                color = WebColors.TextBody
            ),
            bodySmall = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = WebColors.TextBody
            ),
            eyebrow = TextStyle(
                fontFamily = mono,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                letterSpacing = 1.2.sp,
                color = WebColors.TextSubtle
            ),
            monoCommand = TextStyle(
                fontFamily = mono,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = WebColors.TextPrimary
            )
        )
    }
}

fun openExternalUrl(url: String) {
    window.open(url, "_blank")
}
