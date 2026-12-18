package com.vakedit.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalVakEditColors = staticCompositionLocalOf { VakEditColorScheme() }
val LocalVakEditTypography = staticCompositionLocalOf { fallbackVakEditTypography() }
val LocalVakEditShapes = staticCompositionLocalOf { VakEditShapes() }
val LocalVakEditSpacing = staticCompositionLocalOf { VakEditSpacing.Default }

object VakEditTheme {
    val colors: VakEditColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalVakEditColors.current

    val typography: VakEditTypographySet
        @Composable
        @ReadOnlyComposable
        get() = LocalVakEditTypography.current

    val shapes: VakEditShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalVakEditShapes.current

    val spacing: VakEditSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalVakEditSpacing.current
}

/**
 * Root Compose theme providing Figma-exact VakEdit tokens and dark Material3 defaults.
 */
@Composable
fun VakEditTheme(
    colors: VakEditColorScheme = VakEditColorScheme(),
    shapes: VakEditShapes = VakEditShapes(),
    spacing: VakEditSpacing = VakEditSpacing.Default,
    content: @Composable () -> Unit
) {
    val typography = rememberVakEditTypography()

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
        LocalVakEditColors provides colors,
        LocalVakEditTypography provides typography,
        LocalVakEditShapes provides shapes,
        LocalVakEditSpacing provides spacing
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = materialTypography,
            shapes = materialShapes,
            content = content
        )
    }
}
