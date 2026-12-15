package com.vakedit.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Reusable icon + label toolbar item shared across the main editor action bar
 * and all sub-panel tool switchers (Figma Frames 6, 7, 9, 10, 11, 14, 15).
 */
@Composable
fun VakEditToolItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    showActiveDot: Boolean = false,
    useRainbowRing: Boolean = false
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val tintColor = when {
        !enabled -> colors.textDisabled
        isSelected -> colors.accentPurple
        else -> colors.textPrimary
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
            .clip(shapes.sm)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = spacing.sm, vertical = spacing.xs)
    ) {
        if (useRainbowRing && isSelected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(shapes.circle)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                colors.accentPurple,
                                colors.accentMagenta,
                                colors.accentPink,
                                Color(0xFFFFDF36),
                                Color(0xFF34C759),
                                colors.accentPurple
                            )
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(shapes.circle)
                        .background(colors.backgroundPrimary)
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tintColor,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Text(
            text = label,
            style = if (isSelected) typography.labelMedium else typography.labelRegular,
            color = tintColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (showActiveDot) {
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(shapes.circle)
                    .background(if (isSelected) colors.accentPurple else Color.Transparent)
            )
        }
    }
}

/**
 * Horizontal bottom toolbar container matching Figma Frames 6, 7, and 11.
 */
@Composable
fun VakEditBottomToolBar(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceEvenly,
    content: @Composable RowScope.() -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        content = content
    )
}
