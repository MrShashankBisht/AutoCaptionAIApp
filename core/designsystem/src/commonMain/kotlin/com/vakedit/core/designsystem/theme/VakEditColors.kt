package com.vakedit.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Pixel-exact color palette extracted from the official VakEdit Figma design
 * (`xzoaHTpDzLT5dDw0DNHg9B`, `VakEdit — App Design - End-to-End Flow`).
 */
@Immutable
data class VakEditColorScheme(
    val backgroundPrimary: Color = VakEditColors.BackgroundPrimary,
    val backgroundScrimDark: Color = VakEditColors.BackgroundScrimDark,
    val backgroundFadeEdge: Color = VakEditColors.BackgroundFadeEdge,
    val surfaceDarkest: Color = VakEditColors.SurfaceDarkest,
    val surfaceElevated: Color = VakEditColors.SurfaceElevated,
    val surfaceCard: Color = VakEditColors.SurfaceCard,
    val surfaceTimelineTrack: Color = VakEditColors.SurfaceTimelineTrack,
    val surfaceSegmentedActive: Color = VakEditColors.SurfaceSegmentedActive,
    val surfaceControlPill: Color = VakEditColors.SurfaceControlPill,
    val surfaceFloatingDock: Color = VakEditColors.SurfaceFloatingDock,
    val surfaceLightModal: Color = VakEditColors.SurfaceLightModal,
    val borderSubtle: Color = VakEditColors.BorderSubtle,
    val borderMuted: Color = VakEditColors.BorderMuted,
    val borderLightMuted: Color = VakEditColors.BorderLightMuted,
    val borderWhite: Color = VakEditColors.BorderWhite,
    val gridLineSubtle: Color = VakEditColors.GridLineSubtle,
    val accentPurple: Color = VakEditColors.AccentPurple,
    val accentPurpleGlow: Color = VakEditColors.AccentPurpleGlow,
    val accentMagenta: Color = VakEditColors.AccentMagenta,
    val accentPink: Color = VakEditColors.AccentPink,
    val sliderTrackInactive: Color = VakEditColors.SliderTrackInactive,
    val textPrimary: Color = VakEditColors.TextPrimary,
    val textOnLight: Color = VakEditColors.TextOnLight,
    val textSecondary: Color = VakEditColors.TextSecondary,
    val textMuted: Color = VakEditColors.TextMuted,
    val textDisabled: Color = VakEditColors.TextDisabled,
    val destructiveRed: Color = VakEditColors.DestructiveRed,
    val destructiveTint: Color = VakEditColors.DestructiveTint,
    val badgeScrim: Color = VakEditColors.BadgeScrim,
    val statusIndicatorGreen: Color = VakEditColors.StatusIndicatorGreen,
    val statusIndicatorAmber: Color = VakEditColors.StatusIndicatorAmber
)

object VakEditColors {
    // Backgrounds
    val BackgroundPrimary = Color(0xFF000000)
    val BackgroundScrimDark = Color(0xFF0B0B0B)
    val BackgroundFadeEdge = Color(0xFF121317)

    // Surfaces
    val SurfaceDarkest = Color(0xFF030303)
    val SurfaceElevated = Color(0xFF1C1C1E)
    val SurfaceCard = Color(0xFF272729)
    val SurfaceTimelineTrack = Color(0xFF25242C)
    val SurfaceSegmentedActive = Color(0xFF303033)
    val SurfaceControlPill = Color(0xFF433F4D)
    val SurfaceFloatingDock = Color(0x4D000000) // #000000 at 30%
    val SurfaceLightModal = Color(0xFFFFFFFF)

    // Borders & Grids
    val BorderSubtle = Color(0xFF343437)
    val BorderMuted = Color(0xFF6A6A6A)
    val BorderLightMuted = Color(0x807A7A7A) // #7A7A7A at 50%
    val BorderWhite = Color(0xFFFFFFFF)
    val GridLineSubtle = Color(0x24FFFFFF) // #FFFFFF at 14%

    // Brand Accents & Gradients
    val AccentPurple = Color(0xFF7A78FF)
    val AccentPurpleGlow = Color(0x997A78FF) // #7A78FF at 60%
    val AccentMagenta = Color(0xFFE478FF)
    val AccentPink = Color(0xFFDC4CBD)
    val SpeedCurveGradientStops: List<Color> = listOf(
        Color(0xFF7A78FF),
        Color(0xFF956CEE),
        Color(0xFFAC62DF),
        Color(0xFFC158CF),
        Color(0xFFDC4CBD)
    )
    val SliderGradientStops: List<Color> = listOf(
        AccentPurple,
        AccentMagenta
    )
    val SliderTrackInactive = Color(0xFF191919)

    // Text
    val TextPrimary = Color(0xFFFFFFFF)
    val TextOnLight = Color(0xFF000000)
    val TextSecondary = Color(0xFF7A7A7A)
    val TextMuted = Color(0xFF6A6A6A)
    val TextDisabled = Color(0xFF666666)

    // Semantic & Badges
    val DestructiveRed = Color(0xFFFF0000)
    val DestructiveTint = Color(0xFFFFE5E5)
    val BadgeScrim = Color(0x80000000) // #000000 at 50%
    val StatusIndicatorGreen = Color(0xFF34C759)
    val StatusIndicatorAmber = Color(0xFFFFB020)

    // Frame 15 Text Color Swatches
    val TextColorSwatches: List<Color> = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFC8C8C8),
        Color(0xFF777777),
        Color(0xFF404040),
        Color(0xFF1E1E1E),
        Color(0xFFFFDF36),
        Color(0xFFFBD301),
        Color(0xFFFB9600),
        Color(0xFFFB4B00),
        Color(0xFFFE0000),
        Color(0xFFF5C6E8)
    )
}
