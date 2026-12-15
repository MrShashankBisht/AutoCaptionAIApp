package com.vakedit.feature.editor.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.LutFilter
import kotlin.math.roundToInt

/**
 * Offline `.cube` 3D LUT filter selector & intensity slider matching Figma Frame 7.
 */
@Composable
fun FilterPanel(
    selectedFilter: LutFilter,
    intensity: Float,
    onSelectFilter: (LutFilter) -> Unit,
    onIntensityPreview: (Float) -> Unit,
    onIntensityCommit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        VakEditLabeledSlider(
            value = if (selectedFilter == LutFilter.NONE) 0f else intensity,
            onValueChange = onIntensityPreview,
            onValueChangeFinished = onIntensityCommit,
            valueRange = 0f..1f,
            defaultValue = 1.0f,
            leadingIcon = Lucide.SlidersHorizontal,
            enabled = selectedFilter != LutFilter.NONE,
            valueFormatter = { "${(it * 100f).roundToInt()}%" }
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            LutFilter.entries.forEach { filter ->
                val isSelected = filter == selectedFilter
                val swatchGradient = lutPreviewGradient(filter)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clickable { onSelectFilter(filter) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 68.dp, height = 74.dp)
                            .clip(shapes.sm)
                            .background(swatchGradient)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) colors.borderWhite else colors.borderSubtle,
                                shape = shapes.sm
                            )
                    ) {
                        Icon(
                            imageVector = if (filter == LutFilter.NONE) Lucide.Ban else Lucide.Sparkles,
                            contentDescription = filter.displayName,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = filter.displayName,
                        style = if (isSelected) typography.labelMedium else typography.labelRegular,
                        color = if (isSelected) colors.accentPurple else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun lutPreviewGradient(filter: LutFilter): Brush = when (filter) {
    LutFilter.NONE -> Brush.verticalGradient(listOf(Color(0xFF272729), Color(0xFF141416)))
    LutFilter.CINEMATIC -> Brush.linearGradient(listOf(Color(0xFF134E5E), Color(0xFFD98A4E)))
    LutFilter.FILM -> Brush.linearGradient(listOf(Color(0xFF3E3A35), Color(0xFFB5946B)))
    LutFilter.SL_KODAK -> Brush.linearGradient(listOf(Color(0xFF5A3317), Color(0xFFE7B657)))
    LutFilter.SL_BLUE -> Brush.linearGradient(listOf(Color(0xFF122645), Color(0xFF4D88C4)))
    LutFilter.MOODY_BW -> Brush.linearGradient(listOf(Color(0xFF101012), Color(0xFF8C8C92)))
}
