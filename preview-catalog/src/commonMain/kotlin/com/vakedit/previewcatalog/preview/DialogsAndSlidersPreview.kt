package com.vakedit.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ALargeSmall
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditTheme
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

@Preview
@Composable
fun LabeledSlidersPreview() {
    VakEditTheme {
        val colors = VakEditTheme.colors
        val spacing = VakEditTheme.spacing
        var textSize by remember { mutableFloatStateOf(28f) }
        var letterSpacing by remember { mutableFloatStateOf(15.7f) }
        var intensity by remember { mutableFloatStateOf(0.75f) }

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundPrimary)
                .padding(spacing.lg)
        ) {
            Text(
                text = "Double-tap any slider to reset",
                style = VakEditTheme.typography.labelRegular,
                color = colors.textSecondary
            )
            VakEditLabeledSlider(
                value = textSize,
                onValueChange = { textSize = it },
                valueRange = 12f..72f,
                defaultValue = 28f,
                leadingIcon = Lucide.ALargeSmall,
                valueFormatter = { "${it.roundToInt()}sp" }
            )
            VakEditLabeledSlider(
                value = letterSpacing,
                onValueChange = { letterSpacing = it },
                valueRange = -10f..40f,
                defaultValue = 0f,
                label = "Space"
            )
            VakEditLabeledSlider(
                value = intensity,
                onValueChange = { intensity = it },
                valueRange = 0f..1f,
                defaultValue = 1f,
                leadingIcon = Lucide.SlidersHorizontal,
                valueFormatter = { "${(it * 100f).roundToInt()}%" }
            )
            VakEditLabeledSlider(
                value = 0.5f,
                onValueChange = {},
                enabled = false,
                label = "Locked"
            )
        }
    }
}

@Preview
@Composable
fun ConfirmDialogPreview() {
    VakEditTheme {
        val colors = VakEditTheme.colors
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(colors.backgroundPrimary)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .vakeditModalBlurBackdrop(isModalVisible = true)
                    .padding(24.dp)
            ) {
                Text(
                    text = "Studio",
                    style = VakEditTheme.typography.brandHeader,
                    color = colors.textPrimary
                )
                Text(
                    text = "LIGHTHOUSE • 08:15",
                    style = VakEditTheme.typography.projectCardTitle,
                    color = colors.accentPurple
                )
            }
            VakEditConfirmDialog(
                visible = true,
                onConfirm = {},
                onDismiss = {}
            )
        }
    }
}
