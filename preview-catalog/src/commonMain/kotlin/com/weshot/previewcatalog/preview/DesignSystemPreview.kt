package com.weshot.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Type
import com.weshot.core.designsystem.component.WeshotBottomToolBar
import com.weshot.core.designsystem.component.WeshotPillButton
import com.weshot.core.designsystem.component.WeshotPillSize
import com.weshot.core.designsystem.component.WeshotPillVariant
import com.weshot.core.designsystem.component.WeshotPrimaryCta
import com.weshot.core.designsystem.component.WeshotSafeAreaOverlay
import com.weshot.core.designsystem.component.WeshotSegmentedControl
import com.weshot.core.designsystem.component.WeshotSubPanelHeader
import com.weshot.core.designsystem.component.WeshotToolItem
import com.weshot.core.designsystem.theme.WeshotOverlayFonts
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.designsystem.theme.rememberOverlayFontFamily
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
fun DesignSystemColorsAndTypographyPreview() {
    WeshotTheme {
        val colors = WeshotTheme.colors
        val typography = WeshotTheme.typography
        val shapes = WeshotTheme.shapes
        val spacing = WeshotTheme.spacing

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundPrimary)
                .padding(spacing.lg)
        ) {
            Text(
                text = "WESHOT",
                style = typography.brandHeader,
                color = colors.textPrimary
            )
            Text(
                text = "LIGHTHOUSE",
                style = typography.projectCardTitle,
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                listOf(
                    colors.accentPurple,
                    colors.accentMagenta,
                    colors.accentPink,
                    colors.surfaceCard,
                    colors.surfaceElevated,
                    colors.destructiveRed
                ).forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(shapes.sm)
                            .background(swatch)
                            .border(1.dp, colors.borderSubtle, shapes.sm)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                WeshotOverlayFonts.All.forEach { fontOption ->
                    val family = rememberOverlayFontFamily(fontOption.id)
                    Text(
                        text = fontOption.samplePreview,
                        style = typography.heroSubtitle.copy(fontFamily = family),
                        color = if (fontOption.id == "oswald") colors.accentPurple else colors.textPrimary
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun DesignSystemButtonsAndControlsPreview() {
    WeshotTheme {
        val colors = WeshotTheme.colors
        val spacing = WeshotTheme.spacing
        var segment by remember { mutableStateOf("Recents") }
        var selectedTool by remember { mutableStateOf("Filters") }

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundPrimary)
                .padding(spacing.lg)
        ) {
            WeshotSubPanelHeader(
                title = "Canvas",
                onCancel = {},
                onCommit = {}
            )

            WeshotPrimaryCta(
                text = "Create",
                onClick = {}
            )

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                WeshotPillButton(
                    text = "I'm sure",
                    onClick = {},
                    variant = WeshotPillVariant.Dark,
                    size = WeshotPillSize.Compact
                )
                WeshotPillButton(
                    text = "Cancel",
                    onClick = {},
                    variant = WeshotPillVariant.Outline,
                    size = WeshotPillSize.Compact
                )
                WeshotPillButton(
                    text = "2x",
                    onClick = {},
                    variant = WeshotPillVariant.Secondary,
                    size = WeshotPillSize.Compact
                )
            }

            WeshotSegmentedControl(
                options = listOf("Recents", "Albums"),
                selectedOption = segment,
                onOptionSelected = { segment = it },
                labelProvider = { it }
            )

            WeshotBottomToolBar {
                WeshotToolItem(
                    icon = Lucide.Scissors,
                    label = "Split",
                    isSelected = selectedTool == "Split",
                    showActiveDot = true,
                    onClick = { selectedTool = "Split" }
                )
                WeshotToolItem(
                    icon = Lucide.Sparkles,
                    label = "Filters",
                    isSelected = selectedTool == "Filters",
                    showActiveDot = true,
                    onClick = { selectedTool = "Filters" }
                )
                WeshotToolItem(
                    icon = Lucide.Music,
                    label = "Audio",
                    isSelected = selectedTool == "Audio",
                    showActiveDot = true,
                    onClick = { selectedTool = "Audio" }
                )
                WeshotToolItem(
                    icon = Lucide.Crop,
                    label = "Canvas",
                    isSelected = selectedTool == "Canvas",
                    showActiveDot = true,
                    onClick = { selectedTool = "Canvas" }
                )
                WeshotToolItem(
                    icon = Lucide.Gauge,
                    label = "Speed",
                    isSelected = selectedTool == "Speed",
                    showActiveDot = true,
                    onClick = { selectedTool = "Speed" }
                )
                WeshotToolItem(
                    icon = Lucide.Type,
                    label = "Text",
                    isSelected = selectedTool == "Text",
                    showActiveDot = true,
                    onClick = { selectedTool = "Text" }
                )
            }
        }
    }
}

@Preview
@Composable
fun DesignSystemSafeAreaOverlayPreview() {
    WeshotTheme {
        val colors = WeshotTheme.colors
        val shapes = WeshotTheme.shapes
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundPrimary)
                .padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .aspectRatio(9f / 16f)
                    .clip(shapes.lg)
                    .background(Color(0xFF161A2B))
            ) {
                Text(
                    text = "9:16 Video Frame",
                    style = WeshotTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
                WeshotSafeAreaOverlay(visible = true)
            }
        }
    }
}
