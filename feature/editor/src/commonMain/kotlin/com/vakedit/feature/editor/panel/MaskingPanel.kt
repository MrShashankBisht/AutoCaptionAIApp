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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Lucide
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskPoint
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val MaskSelectionYellow = Color(0xFFF5C518)
private val MaskSelectionTint = Color(0x33F5C518)

private enum class MaskParameterTab(val label: String) {
    ADJUST("Adjust"),
    POSITION("Position")
}

/**
 * Full-featured Masking & Feathering panel matching pro mobile video editors:
 * visual mask-type cards (None, Custom, Linear, Mirror, Radial, Rectangle, Heart, Star,
 * Diamond, Triangle), mask keyframe controls, fine-tune sliders (Feather, Size, Width, Height,
 * Corner Radius, Rotation, X/Y), custom polygon point controls, invert toggle, and cancel/commit bar.
 */
@Composable
fun MaskingPanel(
    targetLabel: String,
    hasTarget: Boolean,
    mask: LayerMask,
    currentOffsetMs: Long,
    selectedCustomPointIndex: Int,
    onSelectCustomPoint: (Int) -> Unit,
    onPreviewMask: (LayerMask) -> Unit,
    onCommitDragMask: () -> Unit,
    onSetMask: (LayerMask) -> Unit,
    onToggleKeyframe: () -> Unit,
    onPreviousKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onCancel: () -> Unit,
    onCommit: () -> Unit,
    evaluateMask: EvaluateMaskUseCase,
    modifier: Modifier = Modifier,
    enableVerticalScroll: Boolean = true
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var showHelp by remember { mutableStateOf(false) }
    var activeParamTab by remember { mutableStateOf(MaskParameterTab.ADJUST) }

    val evaluatedMask = remember(mask, currentOffsetMs) {
        evaluateMask.evaluate(mask, currentOffsetMs)
    }
    val hasKeyframeHere = remember(mask.keyframes, currentOffsetMs) {
        evaluateMask.findNearestKeyframe(mask.keyframes, currentOffsetMs) != null
    }
    val hasPrevKf = remember(mask.keyframes, currentOffsetMs) {
        evaluateMask.previousKeyframeTimeMs(mask.keyframes, currentOffsetMs) != null
    }
    val hasNextKf = remember(mask.keyframes, currentOffsetMs) {
        evaluateMask.nextKeyframeTimeMs(mask.keyframes, currentOffsetMs) != null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceElevated)
    ) {
        // Top status & keyframe strip: Target label | Keyframe controls | Help (?)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = targetLabel,
                    style = typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasTarget && evaluatedMask.shape != MaskShape.NONE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(colors.surfaceCard)
                            .clickable { onSetMask(LayerMask()) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.RotateCcw,
                            contentDescription = "Reset mask",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Reset",
                            style = typography.microBadge,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (hasTarget && evaluatedMask.shape != MaskShape.NONE) {
                    IconButton(
                        onClick = onPreviousKeyframe,
                        enabled = hasPrevKf,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.ChevronLeft,
                            contentDescription = "Previous mask keyframe",
                            tint = if (hasPrevKf) colors.textPrimary else colors.textDisabled,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (hasKeyframeHere) MaskSelectionTint else colors.surfaceCard)
                            .border(
                                width = 1.dp,
                                color = if (hasKeyframeHere) MaskSelectionYellow else colors.borderSubtle,
                                shape = shapes.pill
                            )
                            .clickable(onClick = onToggleKeyframe)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Diamond,
                            contentDescription = "Toggle mask keyframe",
                            tint = if (hasKeyframeHere) MaskSelectionYellow else colors.textPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        if (mask.keyframes.isNotEmpty()) {
                            Text(
                                text = "${mask.keyframes.size}",
                                style = typography.microBadge,
                                color = if (hasKeyframeHere) MaskSelectionYellow else colors.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onNextKeyframe,
                        enabled = hasNextKf,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.ChevronRight,
                            contentDescription = "Next mask keyframe",
                            tint = if (hasNextKf) colors.textPrimary else colors.textDisabled,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showHelp = !showHelp },
                    modifier = Modifier.size(28.dp)
                ) {
                    val helpTint = if (showHelp) MaskSelectionYellow else colors.textSecondary
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(18.dp)
                            .border(1.5.dp, helpTint, shapes.circle)
                    ) {
                        Text(
                            text = "?",
                            style = typography.microBadge,
                            color = helpTint
                        )
                    }
                }
            }
        }

        if (showHelp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = 2.dp)
                    .clip(shapes.sm)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.sm)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Drag on video to move • Pinch or drag corners/edges to resize • " +
                        "Rotate with 2 fingers or rotate handle • Drag white dot to adjust feather" +
                        if (evaluatedMask.shape == MaskShape.CUSTOM) " • Tap edge + to add points" else "",
                    style = typography.microBadge,
                    color = colors.textPrimary
                )
            }
        }

        if (!hasTarget) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = enableVerticalScroll)
                    .padding(spacing.xl)
            ) {
                Text(
                    text = "Select a video clip or overlay to apply a mask",
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
            }
        } else {
            // Scrollable parameter body (shape selector always visible at top, fine-tune below)
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (enableVerticalScroll) {
                            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        }
                    )
                    .padding(bottom = spacing.xs)
            ) {
                // Visual Mask Types Card Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = spacing.md, vertical = 4.dp)
                ) {
                    MaskShape.entries.forEach { shape ->
                        MaskShapeCard(
                            shape = shape,
                            selected = evaluatedMask.shape == shape,
                            onClick = {
                                val nextMask = if (shape == MaskShape.NONE) {
                                    LayerMask()
                                } else if (evaluatedMask.shape == MaskShape.NONE) {
                                    LayerMask(
                                        shape = shape,
                                        feather = 0.06f,
                                        invert = evaluatedMask.invert
                                    )
                                } else {
                                    evaluatedMask.copy(shape = shape)
                                }
                                onSetMask(nextMask)
                            }
                        )
                    }
                }

                if (evaluatedMask.shape != MaskShape.NONE) {
                    if (evaluatedMask.shape == MaskShape.CUSTOM) {
                        CustomPolygonControls(
                            mask = evaluatedMask,
                            selectedPointIndex = selectedCustomPointIndex,
                            onSelectPoint = onSelectCustomPoint,
                            onPreviewMask = onPreviewMask,
                            onCommitDragMask = onCommitDragMask,
                            onSetMask = onSetMask
                        )
                    } else {
                        Box(modifier = Modifier.padding(horizontal = spacing.md)) {
                            VakEditSegmentedControl(
                                options = MaskParameterTab.entries,
                                selectedOption = activeParamTab,
                                onOptionSelected = { activeParamTab = it },
                                labelProvider = { it.label }
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.md)
                        ) {
                            when (activeParamTab) {
                                MaskParameterTab.ADJUST -> {
                                    VakEditLabeledSlider(
                                        label = "Feather",
                                        value = evaluatedMask.feather,
                                        valueRange = 0f..0.45f,
                                        valueFormatter = { "${((it / 0.45f) * 100f).roundToInt()}%" },
                                        onValueChange = { onPreviewMask(evaluatedMask.copy(feather = it)) },
                                        onValueChangeFinished = onCommitDragMask
                                    )
                                    if (evaluatedMask.shape != MaskShape.LINEAR) {
                                        VakEditLabeledSlider(
                                            label = if (evaluatedMask.shape == MaskShape.MIRROR) "Band Width" else "Size",
                                            value = evaluatedMask.scale,
                                            valueRange = 0.15f..2.5f,
                                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                                            onValueChange = { onPreviewMask(evaluatedMask.copy(scale = it)) },
                                            onValueChangeFinished = onCommitDragMask
                                        )
                                    }
                                    if (evaluatedMask.shape in listOf(
                                            MaskShape.CIRCLE,
                                            MaskShape.RECTANGLE,
                                            MaskShape.DIAMOND,
                                            MaskShape.STAR,
                                            MaskShape.HEART,
                                            MaskShape.TRIANGLE
                                        )
                                    ) {
                                        VakEditLabeledSlider(
                                            label = "Width",
                                            value = evaluatedMask.scaleX,
                                            valueRange = 0.2f..2.5f,
                                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                                            onValueChange = { onPreviewMask(evaluatedMask.copy(scaleX = it)) },
                                            onValueChangeFinished = onCommitDragMask
                                        )
                                        VakEditLabeledSlider(
                                            label = "Height",
                                            value = evaluatedMask.scaleY,
                                            valueRange = 0.2f..2.5f,
                                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                                            onValueChange = { onPreviewMask(evaluatedMask.copy(scaleY = it)) },
                                            onValueChangeFinished = onCommitDragMask
                                        )
                                    }
                                    if (evaluatedMask.shape == MaskShape.RECTANGLE) {
                                        VakEditLabeledSlider(
                                            label = "Corners",
                                            value = evaluatedMask.cornerRadius,
                                            valueRange = 0f..0.5f,
                                            valueFormatter = { "${((it / 0.5f) * 100f).roundToInt()}%" },
                                            onValueChange = { onPreviewMask(evaluatedMask.copy(cornerRadius = it)) },
                                            onValueChangeFinished = onCommitDragMask
                                        )
                                    }
                                    VakEditLabeledSlider(
                                        label = "Rotation",
                                        value = evaluatedMask.rotationDeg,
                                        valueRange = -180f..180f,
                                        valueFormatter = { "${it.roundToInt()}°" },
                                        onValueChange = { onPreviewMask(evaluatedMask.copy(rotationDeg = it)) },
                                        onValueChangeFinished = onCommitDragMask
                                    )
                                }

                                MaskParameterTab.POSITION -> {
                                    VakEditLabeledSlider(
                                        label = "X",
                                        value = evaluatedMask.positionXNorm,
                                        valueRange = 0f..1f,
                                        valueFormatter = { "${((it - 0.5f) * 1000f).roundToInt()}" },
                                        onValueChange = { onPreviewMask(evaluatedMask.copy(positionXNorm = it)) },
                                        onValueChangeFinished = onCommitDragMask
                                    )
                                    VakEditLabeledSlider(
                                        label = "Y",
                                        value = evaluatedMask.positionYNorm,
                                        valueRange = 0f..1f,
                                        valueFormatter = { "${((0.5f - it) * 1000f).roundToInt()}" },
                                        onValueChange = { onPreviewMask(evaluatedMask.copy(positionYNorm = it)) },
                                        onValueChangeFinished = onCommitDragMask
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        VakEditPillButton(
                                            text = "Center Position",
                                            variant = VakEditPillVariant.Secondary,
                                            size = VakEditPillSize.Compact,
                                            onClick = {
                                                onSetMask(
                                                    evaluatedMask.copy(
                                                        positionXNorm = 0.5f,
                                                        positionYNorm = 0.5f
                                                    )
                                                )
                                            }
                                        )
                                        VakEditPillButton(
                                            text = "Reset Angle",
                                            variant = VakEditPillVariant.Outline,
                                            size = VakEditPillSize.Compact,
                                            onClick = {
                                                onSetMask(evaluatedMask.copy(rotationDeg = 0f))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Bar: X (Cancel) | Invert Mask Icon | ✓ (Confirm)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceDarkest)
                .padding(horizontal = spacing.lg, vertical = 8.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Cancel mask changes",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (hasTarget && evaluatedMask.shape != MaskShape.NONE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(shapes.pill)
                        .background(if (evaluatedMask.invert) MaskSelectionTint else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (evaluatedMask.invert) MaskSelectionYellow else Color.Transparent,
                            shape = shapes.pill
                        )
                        .clickable {
                            onSetMask(evaluatedMask.copy(invert = !evaluatedMask.invert))
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    InvertMaskIcon(
                        inverted = evaluatedMask.invert,
                        tint = if (evaluatedMask.invert) MaskSelectionYellow else colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (evaluatedMask.invert) "Inverted" else "Invert",
                        style = typography.labelMedium,
                        color = if (evaluatedMask.invert) MaskSelectionYellow else colors.textPrimary
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(36.dp))
            }

            IconButton(
                onClick = onCommit,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = "Apply mask",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomPolygonControls(
    mask: LayerMask,
    selectedPointIndex: Int,
    onSelectPoint: (Int) -> Unit,
    onPreviewMask: (LayerMask) -> Unit,
    onCommitDragMask: () -> Unit,
    onSetMask: (LayerMask) -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography
    val pts = mask.customPoints
    val safeIdx = selectedPointIndex.coerceIn(0, (pts.size - 1).coerceAtLeast(0))

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Text(
                text = "${pts.size}/${LayerMask.MAX_CUSTOM_POINTS} pts",
                style = typography.microBadge,
                color = colors.textSecondary
            )
            VakEditPillButton(
                text = "Add Point",
                leadingIcon = Lucide.Plus,
                variant = VakEditPillVariant.Secondary,
                size = VakEditPillSize.Compact,
                enabled = pts.size < LayerMask.MAX_CUSTOM_POINTS,
                onClick = {
                    if (pts.size >= 2 && pts.size < LayerMask.MAX_CUSTOM_POINTS) {
                        val a = pts[safeIdx]
                        val b = pts[(safeIdx + 1) % pts.size]
                        val mid = MaskPoint((a.xNorm + b.xNorm) * 0.5f, (a.yNorm + b.yNorm) * 0.5f)
                        val next = pts.toMutableList().apply { add(safeIdx + 1, mid) }
                        onSelectPoint(safeIdx + 1)
                        onSetMask(mask.copy(customPoints = next))
                    }
                }
            )
            VakEditPillButton(
                text = "Delete Point",
                leadingIcon = Lucide.Trash2,
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                enabled = pts.size > LayerMask.MIN_CUSTOM_POINTS,
                onClick = {
                    if (pts.size > LayerMask.MIN_CUSTOM_POINTS && safeIdx in pts.indices) {
                        val next = pts.toMutableList().apply { removeAt(safeIdx) }
                        onSelectPoint((safeIdx - 1).coerceAtLeast(0))
                        onSetMask(mask.copy(customPoints = next))
                    }
                }
            )
            VakEditPillButton(
                text = "Reset Shape",
                leadingIcon = Lucide.RotateCcw,
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                onClick = {
                    onSelectPoint(0)
                    onSetMask(mask.copy(customPoints = LayerMask.defaultCustomPoints()))
                }
            )
        }
        VakEditLabeledSlider(
            label = "Feather",
            value = mask.feather,
            valueRange = 0f..0.45f,
            valueFormatter = { "${((it / 0.45f) * 100f).roundToInt()}%" },
            onValueChange = { onPreviewMask(mask.copy(feather = it)) },
            onValueChangeFinished = onCommitDragMask
        )
    }
}

@Composable
private fun MaskShapeCard(
    shape: MaskShape,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(66.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(58.dp)
                .clip(shapes.md)
                .background(if (selected) MaskSelectionTint else colors.surfaceCard)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaskSelectionYellow else colors.borderSubtle,
                    shape = shapes.md
                )
        ) {
            Canvas(modifier = Modifier.size(28.dp)) {
                drawMaskShapeGlyph(
                    shape = shape,
                    color = if (selected) MaskSelectionYellow else colors.textPrimary
                )
            }
        }
        Text(
            text = shape.displayName,
            style = typography.microBadge,
            color = if (selected) MaskSelectionYellow else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InvertMaskIcon(
    inverted: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        val halfW = w * 0.38f
        val top = h * 0.16f
        val bot = h * 0.84f
        val midGap = w * 0.08f
        val leftStart = w * 0.5f - midGap * 0.5f - halfW
        val rightStart = w * 0.5f + midGap * 0.5f

        // Left half pill
        drawRoundRect(
            color = tint,
            topLeft = Offset(leftStart, top),
            size = Size(halfW, bot - top),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = if (inverted) Fill else Stroke(stroke)
        )
        // Right half pill
        drawRoundRect(
            color = tint,
            topLeft = Offset(rightStart, top),
            size = Size(halfW, bot - top),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = if (inverted) Stroke(stroke) else Fill
        )
    }
}

private fun DrawScope.drawMaskShapeGlyph(shape: MaskShape, color: Color) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val strokePx = 1.8.dp.toPx()
    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (shape) {
        MaskShape.NONE -> {
            val r = w * 0.36f
            drawCircle(color, radius = r, center = Offset(cx, cy), style = stroke)
            val d = r * 0.707f
            drawLine(color, Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = strokePx, cap = StrokeCap.Round)
        }
        MaskShape.CUSTOM -> {
            val p0 = Offset(w * 0.20f, h * 0.22f)
            val p1 = Offset(w * 0.82f, h * 0.16f)
            val p2 = Offset(w * 0.76f, h * 0.78f)
            val p3 = Offset(w * 0.24f, h * 0.84f)
            val path = Path().apply {
                moveTo(p0.x, p0.y)
                lineTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
                lineTo(p3.x, p3.y)
                close()
            }
            drawPath(path, color, style = stroke)
            listOf(p0, p1, p2, p3).forEach { pt ->
                drawCircle(color, radius = 2.6.dp.toPx(), center = pt)
            }
        }
        MaskShape.LINEAR -> {
            drawLine(color, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.86f, h * 0.28f), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(w * 0.34f, h * 0.28f))
            drawLine(color, Offset(w * 0.14f, h * 0.52f), Offset(w * 0.86f, h * 0.52f), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(w * 0.66f, h * 0.52f))
            drawLine(color.copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.76f), Offset(w * 0.86f, h * 0.76f), strokeWidth = strokePx, cap = StrokeCap.Round)
        }
        MaskShape.MIRROR -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.16f, h * 0.18f),
                size = Size(w * 0.68f, h * 0.64f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = stroke
            )
            drawLine(color, Offset(w * 0.16f, h * 0.36f), Offset(w * 0.84f, h * 0.36f), strokeWidth = strokePx)
            drawLine(color, Offset(w * 0.16f, h * 0.64f), Offset(w * 0.84f, h * 0.64f), strokeWidth = strokePx)
        }
        MaskShape.CIRCLE -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.16f, h * 0.16f),
                size = Size(w * 0.68f, h * 0.68f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = stroke
            )
            drawCircle(color, radius = w * 0.22f, center = Offset(cx, cy), style = stroke)
        }
        MaskShape.RECTANGLE -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.14f, h * 0.24f),
                size = Size(w * 0.72f, h * 0.52f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = stroke
            )
        }
        MaskShape.HEART -> {
            val path = Path()
            val steps = 40
            for (i in 0..steps) {
                val t = (i.toDouble() / steps) * 2.0 * PI
                val x = 16.0 * sin(t) * sin(t) * sin(t)
                val y = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t))
                val px = cx + (x / 20.0).toFloat() * (w * 0.44f)
                val py = cy + (y / 20.0).toFloat() * (h * 0.44f)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color, style = stroke)
        }
        MaskShape.STAR -> {
            val outerR = w * 0.40f
            val innerR = w * 0.18f
            val path = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) outerR else innerR
                val ang = -PI / 2.0 + i * (PI / 5.0)
                val px = cx + (r * cos(ang)).toFloat()
                val py = cy + (r * sin(ang)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color, style = stroke)
        }
        MaskShape.DIAMOND -> {
            val path = Path().apply {
                moveTo(cx, h * 0.14f)
                lineTo(w * 0.86f, cy)
                lineTo(cx, h * 0.86f)
                lineTo(w * 0.14f, cy)
                close()
            }
            drawPath(path, color, style = stroke)
        }
        MaskShape.TRIANGLE -> {
            val path = Path().apply {
                moveTo(cx, h * 0.16f)
                lineTo(w * 0.86f, h * 0.82f)
                lineTo(w * 0.14f, h * 0.82f)
                close()
            }
            drawPath(path, color, style = stroke)
        }
    }
}
