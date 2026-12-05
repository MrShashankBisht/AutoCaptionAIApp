package com.weshot.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.weshot.core.designsystem.theme.WeshotTheme

enum class WeshotPillVariant {
    Primary,
    Secondary,
    Outline,
    Dark,
    Destructive
}

enum class WeshotPillSize {
    Large,
    Compact
}

/**
 * Reusable pill-shaped button matching Figma Frames 1, 2, 3 (`Create` CTA)
 * and Frame 5 (`I'm sure` / `Cancel` modal pills).
 */
@Composable
fun WeshotPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: WeshotPillVariant = WeshotPillVariant.Primary,
    size: WeshotPillSize = WeshotPillSize.Large,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    val containerColor: Color
    val contentColor: Color
    val borderStroke: BorderStroke?

    when (variant) {
        WeshotPillVariant.Primary -> {
            containerColor = colors.accentPurple
            contentColor = colors.textPrimary
            borderStroke = null
        }
        WeshotPillVariant.Secondary -> {
            containerColor = colors.surfaceLightModal
            contentColor = colors.textOnLight
            borderStroke = null
        }
        WeshotPillVariant.Outline -> {
            containerColor = Color.Transparent
            contentColor = colors.textSecondary
            borderStroke = BorderStroke(1.dp, colors.borderLightMuted)
        }
        WeshotPillVariant.Dark -> {
            containerColor = colors.backgroundPrimary
            contentColor = colors.textPrimary
            borderStroke = BorderStroke(1.dp, colors.borderSubtle)
        }
        WeshotPillVariant.Destructive -> {
            containerColor = colors.destructiveRed
            contentColor = colors.textPrimary
            borderStroke = null
        }
    }

    val targetHeight = when (size) {
        WeshotPillSize.Large -> spacing.primaryCtaHeight
        WeshotPillSize.Compact -> spacing.compactPillHeight
    }

    val minWidth = when (size) {
        WeshotPillSize.Large -> 140.dp
        WeshotPillSize.Compact -> spacing.compactPillWidth
    }

    val textStyle = when (size) {
        WeshotPillSize.Large -> typography.ctaButton
        WeshotPillSize.Compact -> typography.bodyMedium
    }

    val horizontalPadding = when (size) {
        WeshotPillSize.Large -> spacing.xl
        WeshotPillSize.Compact -> spacing.md
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shapes.pill,
        border = borderStroke,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = colors.surfaceElevated,
            disabledContentColor = colors.textDisabled
        ),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 0.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = targetHeight)
            .height(targetHeight)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(if (size == WeshotPillSize.Large) 20.dp else 16.dp)
                )
                Spacer(modifier = Modifier.width(spacing.sm))
            }
            Text(
                text = text,
                style = textStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Convenience full-width primary CTA pill matching Figma Frame 3 (`Create`).
 */
@Composable
fun WeshotPrimaryCta(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    WeshotPillButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        variant = WeshotPillVariant.Primary,
        size = WeshotPillSize.Large,
        leadingIcon = leadingIcon,
        enabled = enabled
    )
}
