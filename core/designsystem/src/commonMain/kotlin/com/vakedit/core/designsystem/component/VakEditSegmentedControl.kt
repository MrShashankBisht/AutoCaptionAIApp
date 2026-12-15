package com.vakedit.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Compact dark segmented control matching Figma Frames 3 (`Recents | Albums`),
 * 8 (`Crop | Fit`), and 11 (`Music | Effect`).
 */
@Composable
fun <T> VakEditSegmentedControl(
    options: List<T>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .widthIn(min = spacing.segmentedControlWidth)
            .height(spacing.compactPillHeight)
            .clip(shapes.sm)
            .background(colors.backgroundPrimary)
            .border(1.dp, colors.borderSubtle, shapes.sm)
            .padding(2.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selectedOption
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shapes.sm)
                    .background(if (isSelected) colors.surfaceSegmentedActive else Color.Transparent)
                    .clickable(role = Role.Tab) { onOptionSelected(option) }
                    .padding(horizontal = spacing.md)
            ) {
                Text(
                    text = labelProvider(option),
                    style = if (isSelected) typography.labelMedium else typography.labelRegular,
                    color = if (isSelected) colors.textPrimary else colors.textDisabled,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
