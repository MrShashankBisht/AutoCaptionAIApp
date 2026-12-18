package com.vakedit.feature.editor.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.editor.canvas.SpeedCurveEditorPanel
import kotlin.math.abs

private enum class SpeedEditorTab(val label: String) {
    CURVE("Curve"),
    STANDARD("Standard")
}

/**
 * Speed editing panel combining the Bezier [SpeedCurveEditorPanel] (Figma Frame 12)
 * and uniform speed factor pills (`1/8x..8x`, Figma Frame 13).
 */
@Composable
fun SpeedPanel(
    clip: VideoClip,
    timelinePositionMs: Long,
    onCurvePreview: (List<SpeedPoint>) -> Unit,
    onCurveCommit: (List<SpeedPoint>) -> Unit,
    onApplyQuickSpeed: (Float) -> Unit,
    onPlayheadScrub: (Long) -> Unit,
    modifier: Modifier = Modifier,
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    SpeedPanel(
        speedCurve = clip.speedCurve,
        sourceTrimmedDurationMs = clip.sourceTrimmedDurationMs,
        timelineStartMs = clip.timelineStartMs,
        targetLabel = "Base Video",
        timelinePositionMs = timelinePositionMs,
        onCurvePreview = onCurvePreview,
        onCurveCommit = onCurveCommit,
        onApplyQuickSpeed = onApplyQuickSpeed,
        onPlayheadScrub = onPlayheadScrub,
        modifier = modifier,
        evaluateSpeedCurve = evaluateSpeedCurve
    )
}

@Composable
fun SpeedPanel(
    overlay: VideoOverlay,
    timelinePositionMs: Long,
    onCurvePreview: (List<SpeedPoint>) -> Unit,
    onCurveCommit: (List<SpeedPoint>) -> Unit,
    onApplyQuickSpeed: (Float) -> Unit,
    onPlayheadScrub: (Long) -> Unit,
    modifier: Modifier = Modifier,
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    SpeedPanel(
        speedCurve = overlay.speedCurve,
        sourceTrimmedDurationMs = overlay.trimmedDurationMs,
        timelineStartMs = overlay.timelineStartMs,
        targetLabel = overlay.title,
        timelinePositionMs = timelinePositionMs,
        onCurvePreview = onCurvePreview,
        onCurveCommit = onCurveCommit,
        onApplyQuickSpeed = onApplyQuickSpeed,
        onPlayheadScrub = onPlayheadScrub,
        modifier = modifier,
        evaluateSpeedCurve = evaluateSpeedCurve
    )
}

@Composable
fun SpeedPanel(
    speedCurve: List<SpeedPoint>,
    sourceTrimmedDurationMs: Long,
    timelineStartMs: Long,
    targetLabel: String,
    timelinePositionMs: Long,
    onCurvePreview: (List<SpeedPoint>) -> Unit,
    onCurveCommit: (List<SpeedPoint>) -> Unit,
    onApplyQuickSpeed: (Float) -> Unit,
    onPlayheadScrub: (Long) -> Unit,
    modifier: Modifier = Modifier,
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var activeTab by remember { mutableStateOf(SpeedEditorTab.CURVE) }

    val clipEffectiveDuration = remember(sourceTrimmedDurationMs, speedCurve, evaluateSpeedCurve) {
        evaluateSpeedCurve.calculateEffectiveDurationMs(sourceTrimmedDurationMs, speedCurve).coerceAtLeast(1L)
    }
    val playheadNormalized = remember(timelinePositionMs, timelineStartMs, sourceTrimmedDurationMs, speedCurve, evaluateSpeedCurve) {
        val effectiveOffset = (timelinePositionMs - timelineStartMs).coerceIn(0L, clipEffectiveDuration)
        val sourceOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(
            sourceDurationMs = sourceTrimmedDurationMs,
            speedCurve = speedCurve,
            effectiveOffsetMs = effectiveOffset
        )
        (sourceOffset.toFloat() / sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    }

    val uniformSpeed = remember(speedCurve) {
        val distinct = speedCurve.map { it.speedMultiplier }.distinct()
        if (distinct.size == 1) distinct.first() else null
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        VakEditSegmentedControl(
            options = SpeedEditorTab.entries,
            selectedOption = activeTab,
            onOptionSelected = { activeTab = it },
            labelProvider = { it.label }
        )

        when (activeTab) {
            SpeedEditorTab.CURVE -> {
                SpeedCurveEditorPanel(
                    speedCurve = speedCurve,
                    playheadNormalizedTime = playheadNormalized,
                    onCurvePreview = onCurvePreview,
                    onCurveCommit = onCurveCommit,
                    onPlayheadScrub = { normT ->
                        val srcOffset = (normT * sourceTrimmedDurationMs).toLong()
                        val effOffset = evaluateSpeedCurve.mapSourceOffsetToEffectiveOffsetMs(
                            sourceDurationMs = sourceTrimmedDurationMs,
                            speedCurve = speedCurve,
                            sourceOffsetMs = srcOffset
                        )
                        onPlayheadScrub(timelineStartMs + effOffset)
                    },
                    speedCurveEvaluator = evaluateSpeedCurve
                )
            }
            SpeedEditorTab.STANDARD -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$targetLabel speed (${formatSpeedChip(uniformSpeed ?: 1f)})",
                        style = typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = spacing.sm)
                    ) {
                        SpeedPoint.QUICK_PRESET_FACTORS.forEach { factor ->
                            val isSelected = uniformSpeed != null && abs(uniformSpeed - factor) < 0.01f
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(shapes.pill)
                                    .background(if (isSelected) colors.surfaceLightModal else colors.surfaceCard)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.borderWhite else colors.borderSubtle,
                                        shape = shapes.pill
                                    )
                                    .clickable { onApplyQuickSpeed(factor) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = formatSpeedChip(factor),
                                    style = typography.labelMedium,
                                    color = if (isSelected) colors.textOnLight else colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSpeedChip(factor: Float): String = when {
    abs(factor - 0.125f) < 0.005f -> "1/8x"
    abs(factor - 0.25f) < 0.005f -> "1/4x"
    abs(factor - 0.5f) < 0.005f -> "1/2x"
    else -> "${factor.toInt()}x"
}
