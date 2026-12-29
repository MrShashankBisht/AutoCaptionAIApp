package com.vakedit.feature.editor.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Rule-of-thirds crop frame & thick white corner L-brackets rendered over the video
 * preview viewport when [com.vakedit.core.domain.model.EditorTool.Canvas] is active (Figma Frame 8).
 */
@Composable
fun CanvasCropOverlay(
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val dash = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()), 0f)
        val gridColor = colors.borderWhite.copy(alpha = 0.45f)

        // Rule-of-thirds grid
        for (i in 1..2) {
            val x = w * (i / 3f)
            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            val y = h * (i / 3f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        }

        // Outer 1dp crisp border
        drawRect(
            color = colors.borderWhite.copy(alpha = 0.85f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
        )

        // Thick corner L-brackets
        val bracketLen = 18.dp.toPx().coerceAtMost(minOf(w, h) * 0.25f)
        val stroke = 3.dp.toPx()
        val corners = listOf(
            // Top-left
            Offset(0f, bracketLen) to Offset.Zero,
            Offset.Zero to Offset(bracketLen, 0f),
            // Top-right
            Offset(w - bracketLen, 0f) to Offset(w, 0f),
            Offset(w, 0f) to Offset(w, bracketLen),
            // Bottom-left
            Offset(0f, h - bracketLen) to Offset(0f, h),
            Offset(0f, h) to Offset(bracketLen, h),
            // Bottom-right
            Offset(w - bracketLen, h) to Offset(w, h),
            Offset(w, h - bracketLen) to Offset(w, h)
        )
        corners.forEach { (start, end) ->
            drawLine(
                color = colors.borderWhite,
                start = start,
                end = end,
                strokeWidth = stroke,
                cap = StrokeCap.Square
            )
        }
    }
}

/**
 * Canvas aspect-ratio and `Crop | Fit` framing panel matching Figma Frame 8.
 */
@Composable
fun CanvasPanel(
    aspectRatio: AspectRatio,
    cropMode: CropMode,
    onSelectAspectRatio: (AspectRatio) -> Unit,
    onSelectCropMode: (CropMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        VakEditSegmentedControl(
            options = CropMode.entries,
            selectedOption = cropMode,
            onOptionSelected = onSelectCropMode,
            labelProvider = { it.label }
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            AspectRatio.entries.forEach { ratio ->
                val isSelected = ratio == aspectRatio
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .width(68.dp)
                        .height(78.dp)
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectAspectRatio(ratio) }
                        .padding(spacing.sm)
                ) {
                    val previewAspect = (ratio.ratioValue ?: 1f).coerceIn(0.45f, 1.85f)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .then(
                                    if (previewAspect >= 1f) {
                                        Modifier.fillMaxWidth().aspectRatio(previewAspect)
                                    } else {
                                        Modifier.height(28.dp).aspectRatio(previewAspect)
                                    }
                                )
                                .clip(shapes.xs)
                                .border(
                                    width = 1.5.dp,
                                    color = if (isSelected) colors.accentPurple else colors.textSecondary,
                                    shape = shapes.xs
                                )
                                .background(
                                    if (isSelected) colors.accentPurple.copy(alpha = 0.18f)
                                    else Color.Transparent
                                )
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = ratio.label,
                        style = if (isSelected) typography.labelMedium else typography.labelRegular,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun CanvasCropOverlayPreview() {
    VakEditTheme {
        Box(
            modifier = Modifier
                .size(300.dp, 400.dp)
                .background(Color.Black)
        ) {
            CanvasCropOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

@Preview
@Composable
fun CanvasPanelPreview() {
    VakEditTheme {
        CanvasPanel(
            aspectRatio = AspectRatio.RATIO_9_16,
            cropMode = CropMode.CROP,
            onSelectAspectRatio = {},
            onSelectCropMode = {}
        )
    }
}
