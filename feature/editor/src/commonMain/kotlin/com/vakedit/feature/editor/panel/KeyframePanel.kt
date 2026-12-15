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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.RotateCw
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeEasing
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.LayerKeyframe
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import kotlin.math.roundToInt

/**
 * Full Keyframe Animation sub-panel allowing users to animate Text Layers,
 * Video Overlays, or Main Video Clips with manual keyframes, easing curves,
 * and 1-tap animation presets.
 */
@Composable
fun KeyframePanel(
    targetType: KeyframeTargetType,
    hasTarget: Boolean,
    targetLabel: String,
    keyframes: List<LayerKeyframe>,
    currentOffsetMs: Long,
    evaluatedTransform: EvaluatedTransform,
    selectedEasing: KeyframeEasing,
    evaluateKeyframes: EvaluateKeyframesUseCase,
    onSelectTargetType: (KeyframeTargetType) -> Unit,
    onSelectEasing: (KeyframeEasing) -> Unit,
    onToggleKeyframe: () -> Unit,
    onPreviousKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onUpdateTransformAtPlayhead: ((EvaluatedTransform) -> EvaluatedTransform) -> Unit,
    onApplyPreset: (KeyframeAnimationPreset) -> Unit,
    modifier: Modifier = Modifier,
    enableVerticalScroll: Boolean = true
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
            .then(if (enableVerticalScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        // Target type selector (Text | Overlay | Clip)
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            KeyframeTargetType.entries.forEach { option ->
                val isSelected = option == targetType
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectTargetType(option) }
                ) {
                    Text(
                        text = option.label,
                        style = typography.labelMedium,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary
                    )
                }
            }
        }

        if (!hasTarget) {
            Text(
                text = "Select or add a ${targetType.label.lowercase()} on the timeline to animate it with keyframes.",
                style = typography.labelRegular,
                color = colors.textSecondary
            )
        } else {
            Text(
                text = "Animating: $targetLabel",
                style = typography.labelMedium,
                color = colors.textSecondary
            )
            KeyframeControlsSection(
                keyframes = keyframes,
                currentOffsetMs = currentOffsetMs,
                evaluatedTransform = evaluatedTransform,
                selectedEasing = selectedEasing,
                evaluateKeyframes = evaluateKeyframes,
                onSelectEasing = onSelectEasing,
                onToggleKeyframe = onToggleKeyframe,
                onPreviousKeyframe = onPreviousKeyframe,
                onNextKeyframe = onNextKeyframe,
                onUpdateTransformAtPlayhead = onUpdateTransformAtPlayhead,
                onApplyPreset = onApplyPreset
            )
        }
    }
}

/**
 * Reusable keyframe toolbar + easing + property sliders + presets embedded inside
 * [KeyframePanel] and [VideoOverlayPanel].
 */
@Composable
fun KeyframeControlsSection(
    keyframes: List<LayerKeyframe>,
    currentOffsetMs: Long,
    evaluatedTransform: EvaluatedTransform,
    selectedEasing: KeyframeEasing,
    evaluateKeyframes: EvaluateKeyframesUseCase,
    onSelectEasing: (KeyframeEasing) -> Unit,
    onToggleKeyframe: () -> Unit,
    onPreviousKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onUpdateTransformAtPlayhead: ((EvaluatedTransform) -> EvaluatedTransform) -> Unit,
    onApplyPreset: (KeyframeAnimationPreset) -> Unit,
    modifier: Modifier = Modifier,
    enableVerticalScroll: Boolean = true
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val activeKeyframe = evaluateKeyframes.findNearestKeyframe(keyframes, currentOffsetMs)
    val hasPrev = evaluateKeyframes.previousKeyframeTimeMs(keyframes, currentOffsetMs) != null
    val hasNext = evaluateKeyframes.nextKeyframeTimeMs(keyframes, currentOffsetMs) != null

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier.fillMaxWidth()
    ) {
        // Keyframe transport bar (<◆ | Add/Remove Keyframe | ◆>)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.md)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.md)
                .padding(horizontal = spacing.md, vertical = spacing.sm)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(shapes.sm)
                    .background(colors.surfaceElevated)
                    .clickable(enabled = hasPrev, onClick = onPreviousKeyframe)
            ) {
                Icon(
                    imageVector = Lucide.ChevronLeft,
                    contentDescription = "Previous Keyframe",
                    tint = if (hasPrev) colors.textPrimary else colors.textDisabled,
                    modifier = Modifier.size(18.dp)
                )
            }

            VakEditPillButton(
                text = if (activeKeyframe != null) "Remove Keyframe" else "Add Keyframe (${keyframes.size})",
                leadingIcon = Lucide.Diamond,
                variant = if (activeKeyframe != null) VakEditPillVariant.Destructive else VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                onClick = onToggleKeyframe,
                modifier = Modifier.weight(1f)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(shapes.sm)
                    .background(colors.surfaceElevated)
                    .clickable(enabled = hasNext, onClick = onNextKeyframe)
            ) {
                Icon(
                    imageVector = Lucide.ChevronRight,
                    contentDescription = "Next Keyframe",
                    tint = if (hasNext) colors.textPrimary else colors.textDisabled,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Easing selector row
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            KeyframeEasing.entries.forEach { easing ->
                val isSelected = easing == selectedEasing
                Box(
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectEasing(easing) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = easing.label,
                        style = typography.microBadge,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary
                    )
                }
            }
        }

        // Animated property sliders (automatically upsert keyframe at playhead)
        VakEditLabeledSlider(
            value = evaluatedTransform.opacity,
            onValueChange = { op -> onUpdateTransformAtPlayhead { it.copy(opacity = op) } },
            valueRange = 0f..1f,
            defaultValue = 1f,
            leadingIcon = Lucide.Eye,
            valueFormatter = { "${(it * 100f).roundToInt()}%" }
        )

        VakEditLabeledSlider(
            value = evaluatedTransform.scale.coerceIn(0.2f, 2.5f),
            onValueChange = { sc -> onUpdateTransformAtPlayhead { it.copy(scale = sc) } },
            valueRange = 0.2f..2.5f,
            defaultValue = 1f,
            leadingIcon = Lucide.Maximize2,
            valueFormatter = { "${(it * 100f).roundToInt()}%" }
        )

        VakEditLabeledSlider(
            value = evaluatedTransform.rotationDeg.coerceIn(-180f, 180f),
            onValueChange = { rot -> onUpdateTransformAtPlayhead { it.copy(rotationDeg = rot) } },
            valueRange = -180f..180f,
            defaultValue = 0f,
            leadingIcon = Lucide.RotateCw,
            valueFormatter = { "${it.roundToInt()}°" }
        )

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Quick Animation Presets",
            style = typography.labelMedium,
            color = colors.textSecondary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            KeyframeAnimationPreset.entries.forEach { preset ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .clickable { onApplyPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        style = typography.labelRegular,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
