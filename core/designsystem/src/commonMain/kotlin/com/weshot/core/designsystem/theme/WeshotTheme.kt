package com.weshot.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalWeshotColors = staticCompositionLocalOf { WeshotColorScheme() }
val LocalWeshotTypography = staticCompositionLocalOf { fallbackWeshotTypography() }
val LocalWeshotShapes = staticCompositionLocalOf { WeshotShapes() }
val LocalWeshotSpacing = staticCompositionLocalOf { WeshotSpacing.Default }

object WeshotTheme {
    val colors: WeshotColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalWeshotColors.current

    val typography: WeshotTypographySet
        @Composable
        @ReadOnlyComposable
        get() = LocalWeshotTypography.current

    val shapes: WeshotShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalWeshotShapes.current

    val spacing: WeshotSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalWeshotSpacing.current
}

/**
 * Root Compose theme providing Figma-exact WESHOT tokens and dark Material3 defaults.
 */
@Composable
fun WeshotTheme(
    colors: WeshotColorScheme = WeshotColorScheme(),
    shapes: WeshotShapes = WeshotShapes(),
    spacing: WeshotSpacing = WeshotSpacing.Default,
    content: @Composable () -> Unit
) {
    val typography = rememberWeshotTypography()

    val materialColorScheme = darkColorScheme(
        primary = colors.accentPurple,
        onPrimary = colors.textPrimary,
        secondary = colors.accentMagenta,
        onSecondary = colors.textPrimary,
        tertiary = colors.accentPink,
        background = colors.backgroundPrimary,
        onBackground = colors.textPrimary,
        surface = colors.surfaceElevated,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceCard,
        onSurfaceVariant = colors.textSecondary,
        outline = colors.borderSubtle,
        error = colors.destructiveRed,
        onError = colors.textPrimary
    )

    val materialTypography = Typography(
        displayLarge = typography.brandSplash,
        displayMedium = typography.brandHeader,
        headlineLarge = typography.projectCardTitle,
        headlineMedium = typography.heroTitle,
        headlineSmall = typography.heroSubtitle,
        titleLarge = typography.dialogTitle,
        titleMedium = typography.screenTitle,
        bodyLarge = typography.bodyMedium,
        bodyMedium = typography.bodyRegular,
        labelLarge = typography.ctaButton,
        labelMedium = typography.labelMedium,
        labelSmall = typography.microBadge
    )

    val materialShapes = Shapes(
        extraSmall = shapes.xs,
        small = shapes.sm,
        medium = shapes.md,
        large = shapes.lg,
        extraLarge = shapes.dialog
    )

    CompositionLocalProvider(
        LocalWeshotColors provides colors,
        LocalWeshotTypography provides typography,
        LocalWeshotShapes provides shapes,
        LocalWeshotSpacing provides spacing
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = materialTypography,
            shapes = materialShapes,
            content = content
        )
    }
}
