package com.vakedit.feature.editor.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditPrimaryCta
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.port.ExportFps
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.ExportResolution
import kotlin.math.roundToInt

/**
 * Offline MP4 Export sheet configuring resolution (`720p`/`1080p`/`4K`) and FPS
 * (`24`/`30`/`60`), displaying live rendering progress from [ExportProgress].
 */
@Composable
fun ExportSheet(
    visible: Boolean,
    projectTitle: String,
    resolution: ExportResolution,
    fps: ExportFps,
    exportProgress: ExportProgress,
    onSelectResolution: (ExportResolution) -> Unit,
    onSelectFps: (ExportFps) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val isExporting = exportProgress is ExportProgress.Preparing || exportProgress is ExportProgress.Rendering

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!isExporting) onDismiss() }
            )
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceElevated)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .padding(horizontal = spacing.xl, vertical = spacing.xl)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Export Video",
                        style = typography.dialogTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "$projectTitle • 100% Offline Render",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Lucide.X,
                        contentDescription = "Close export sheet",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Resolution selector
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    text = "Resolution",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ExportResolution.entries.forEach { option ->
                        val selected = option == resolution
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(shapes.sm)
                                .background(if (selected) colors.surfaceSegmentedActive else colors.surfaceCard)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.accentPurple else colors.borderSubtle,
                                    shape = shapes.sm
                                )
                                .clickable(enabled = !isExporting) { onSelectResolution(option) }
                        ) {
                            Text(
                                text = option.label,
                                style = typography.labelMedium,
                                color = if (selected) colors.accentPurple else colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Frame Rate selector
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    text = "Frame Rate",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ExportFps.entries.forEach { option ->
                        val selected = option == fps
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(shapes.sm)
                                .background(if (selected) colors.surfaceSegmentedActive else colors.surfaceCard)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.accentPurple else colors.borderSubtle,
                                    shape = shapes.sm
                                )
                                .clickable(enabled = !isExporting) { onSelectFps(option) }
                        ) {
                            Text(
                                text = "${option.value} fps",
                                style = typography.labelMedium,
                                color = if (selected) colors.accentPurple else colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Progress / Result section
            when (exportProgress) {
                ExportProgress.Idle -> {
                    VakEditPrimaryCta(
                        text = "Export ${resolution.label} • ${fps.value}fps",
                        onClick = onStartExport
                    )
                }
                is ExportProgress.Preparing -> {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text(
                            text = exportProgress.step,
                            style = typography.labelMedium,
                            color = colors.textPrimary
                        )
                        LinearProgressIndicator(
                            color = colors.accentPurple,
                            trackColor = colors.sliderTrackInactive,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        VakEditPillButton(
                            text = "Cancel Export",
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = onCancelExport
                        )
                    }
                }
                is ExportProgress.Rendering -> {
                    val pct = (exportProgress.progress * 100f).roundToInt().coerceIn(0, 100)
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Rendering locally...",
                                style = typography.labelMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$pct%",
                                style = typography.labelMedium,
                                color = colors.accentPurple
                            )
                        }
                        LinearProgressIndicator(
                            progress = { exportProgress.progress.coerceIn(0f, 1f) },
                            color = colors.accentPurple,
                            trackColor = colors.sliderTrackInactive,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        VakEditPillButton(
                            text = "Cancel Export",
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = onCancelExport
                        )
                    }
                }
                is ExportProgress.Completed -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.md)
                                .background(colors.statusIndicatorGreen.copy(alpha = 0.14f))
                                .border(1.dp, colors.statusIndicatorGreen.copy(alpha = 0.5f), shapes.md)
                                .padding(spacing.md)
                        ) {
                            Icon(
                                imageVector = Lucide.CircleCheck,
                                contentDescription = null,
                                tint = colors.statusIndicatorGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved to Device Gallery",
                                    style = typography.labelMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = exportProgress.outputUri,
                                    style = typography.microBadge,
                                    color = colors.textSecondary,
                                    maxLines = 2
                                )
                            }
                        }
                        VakEditPrimaryCta(
                            text = "Done",
                            onClick = onDismiss
                        )
                    }
                }
                is ExportProgress.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text(
                            text = exportProgress.reason,
                            style = typography.labelMedium,
                            color = colors.destructiveRed
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        VakEditPrimaryCta(
                            text = "Retry Export",
                            onClick = onStartExport
                        )
                    }
                }
                ExportProgress.Cancelled -> {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text(
                            text = "Export cancelled",
                            style = typography.labelMedium,
                            color = colors.textSecondary
                        )
                        VakEditPrimaryCta(
                            text = "Export ${resolution.label} • ${fps.value}fps",
                            onClick = onStartExport
                        )
                    }
                }
            }
        }
    }
}
