package com.weshot.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Pixel-exact color palette extracted from the official WESHOT Figma design
 * (`yl2nm92sudT1xJxSOIo9Gx`, Frames 1..15) per ADR-002.
 */
@Immutable
data class WeshotColorScheme(
    val backgroundPrimary: Color = WeshotColors.BackgroundPrimary,
    val backgroundScrimDark: Color = WeshotColors.BackgroundScrimDark,
    val backgroundFadeEdge: Color = WeshotColors.BackgroundFadeEdge,
    val surfaceDarkest: Color = WeshotColors.SurfaceDarkest,
    val surfaceElevated: Color = WeshotColors.SurfaceElevated,
    val surfaceCard: Color = WeshotColors.SurfaceCard,
    val surfaceTimelineTrack: Color = WeshotColors.SurfaceTimelineTrack,
    val surfaceSegmentedActive: Color = WeshotColors.SurfaceSegmentedActive,
    val surfaceControlPill: Color = WeshotColors.SurfaceControlPill,
    val surfaceFloatingDock: Color = WeshotColors.SurfaceFloatingDock,
    val surfaceLightModal: Color = WeshotColors.SurfaceLightModal,
    val borderSubtle: Color = WeshotColors.BorderSubtle,
    val borderMuted: Color = WeshotColors.BorderMuted,
    val borderLightMuted: Color = WeshotColors.BorderLightMuted,
    val borderWhite: Color = WeshotColors.BorderWhite,
    val gridLineSubtle: Color = WeshotColors.GridLineSubtle,
    val accentPurple: Color = WeshotColors.AccentPurple,
    val accentPurpleGlow: Color = WeshotColors.AccentPurpleGlow,
    val accentMagenta: Color = WeshotColors.AccentMagenta,
    val accentPink: Color = WeshotColors.AccentPink,
    val sliderTrackInactive: Color = WeshotColors.SliderTrackInactive,
    val textPrimary: Color = WeshotColors.TextPrimary,
    val textOnLight: Color = WeshotColors.TextOnLight,
    val textSecondary: Color = WeshotColors.TextSecondary,
    val textMuted: Color = WeshotColors.TextMuted,
    val textDisabled: Color = WeshotColors.TextDisabled,
    val destructiveRed: Color = WeshotColors.DestructiveRed,
    val destructiveTint: Color = WeshotColors.DestructiveTint,
    val badgeScrim: Color = WeshotColors.BadgeScrim,
    val statusIndicatorGreen: Color = WeshotColors.StatusIndicatorGreen
)

object WeshotColors {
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
