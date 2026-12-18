package com.vakedit.feature.editor.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditColors
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.SpeedPreset
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Interactive dark-grid Bezier speed ramp editor matching Figma Frame 12 & ADR-004.
 *
 * Renders a logarithmic Y-axis (`1/8x..8x` by default, highlighting `0.25x..4.0x`) over
 * `0%..100%` clip duration, a smooth cubic spline (`#7A78FF -> #DC4CBD`), draggable control
 * nodes with `1.0x` magnetic snap, and a playhead scrubber line.
 */
@Composable
fun SpeedCurveCanvas(
    speedCurve: List<SpeedPoint>,
    playheadNormalizedTime: Float,
    selectedPointIndex: Int?,
    onSelectPoint: (Int?) -> Unit,
    onCurvePreview: (List<SpeedPoint>) -> Unit,
    onCurveCommit: (List<SpeedPoint>) -> Unit,
    modifier: Modifier = Modifier,
    onPlayheadScrub: ((Float) -> Unit)? = null,
    speedRange: ClosedFloatingPointRange<Float> = SpeedPoint.MIN_SPEED..SpeedPoint.MAX_SPEED
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val sortedCurve = remember(speedCurve) {
        (if (speedCurve.isEmpty()) SpeedPoint.defaultCurve() else speedCurve)
            .sortedBy { it.normalizedTime }
    }

    val currentCurve by rememberUpdatedState(sortedCurve)
    val currentSelectedIndex by rememberUpdatedState(selectedPointIndex)
    val currentOnSelectPoint by rememberUpdatedState(onSelectPoint)
    val currentOnCurvePreview by rememberUpdatedState(onCurvePreview)
    val currentOnCurveCommit by rememberUpdatedState(onCurveCommit)
    val currentOnPlayheadScrub by rememberUpdatedState(onPlayheadScrub)

    val minSpeed = speedRange.start.coerceAtLeast(SpeedPoint.MIN_SPEED)
    val maxSpeed = speedRange.endInclusive.coerceAtMost(SpeedPoint.MAX_SPEED)
    val logMin = remember(minSpeed) { log2(minSpeed) }
    val logMax = remember(maxSpeed) { log2(maxSpeed) }

    val yTicks = remember(minSpeed, maxSpeed) {
        listOf(8f, 4f, 2f, 1f, 0.5f, 0.25f, 0.125f)
            .filter { it in minSpeed..maxSpeed }
    }
    val xTicks = remember { listOf(0f, 0.25f, 0.5f, 0.75f, 1.0f) }

    val leftMarginPx = with(density) { 40.dp.toPx() }
    val rightMarginPx = with(density) { 14.dp.toPx() }
    val topMarginPx = with(density) { 18.dp.toPx() }
    val bottomMarginPx = with(density) { 24.dp.toPx() }
    val hitRadiusPx = with(density) { 24.dp.toPx() }
    val snapBaselinePx = with(density) { 6.dp.toPx() }

    var draggingIndex by remember { mutableIntStateOf(-1) }
    var workingCurve by remember { mutableStateOf<List<SpeedPoint>?>(null) }

    fun plotRectFor(size: androidx.compose.ui.geometry.Size): Rect = Rect(
        left = leftMarginPx,
        top = topMarginPx,
        right = (size.width - rightMarginPx).coerceAtLeast(leftMarginPx + 1f),
        bottom = (size.height - bottomMarginPx).coerceAtLeast(topMarginPx + 1f)
    )

    fun pointToOffset(point: SpeedPoint, plot: Rect): Offset {
        val x = plot.left + point.normalizedTime.coerceIn(0f, 1f) * plot.width
        val logSpan = (logMax - logMin).coerceAtLeast(0.001f)
        val normY = ((log2(point.speedMultiplier.coerceIn(minSpeed, maxSpeed)) - logMin) / logSpan)
            .coerceIn(0f, 1f)
        val y = plot.bottom - normY * plot.height
        return Offset(x, y)
    }

    fun offsetToSpeed(yPx: Float, plot: Rect): Float {
        val baselineY = pointToOffset(SpeedPoint(0f, 1.0f), plot).y
        if (abs(yPx - baselineY) <= snapBaselinePx && 1.0f in minSpeed..maxSpeed) {
            return 1.0f
        }
        val normY = (1f - ((yPx - plot.top) / plot.height)).coerceIn(0f, 1f)
        val logVal = logMin + normY * (logMax - logMin)
        return 2f.pow(logVal).coerceIn(minSpeed, maxSpeed)
    }

    val displayCurve = workingCurve ?: sortedCurve

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp)
            .clip(shapes.md)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle, shapes.md)
            .pointerInput(minSpeed, maxSpeed) {
                detectTapGestures { tapOffset ->
                    val plot = plotRectFor(
                        androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat())
                    )
                    val nearestIndex = currentCurve.indexOfNearestNode(
                        target = tapOffset,
                        maxDistPx = hitRadiusPx
                    ) { pt -> pointToOffset(pt, plot) }

                    if (nearestIndex >= 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnSelectPoint(nearestIndex)
                    } else {
                        currentOnSelectPoint(null)
                        val t = ((tapOffset.x - plot.left) / plot.width).coerceIn(0f, 1f)
                        currentOnPlayheadScrub?.invoke(t)
                    }
                }
            }
            .pointerInput(minSpeed, maxSpeed) {
                var wasSnappedAtOne = false
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val plot = plotRectFor(
                            androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat())
                        )
                        val nearestIndex = currentCurve.indexOfNearestNode(
                            target = startOffset,
                            maxDistPx = hitRadiusPx
                        ) { pt -> pointToOffset(pt, plot) }

                        if (nearestIndex >= 0) {
                            draggingIndex = nearestIndex
                            workingCurve = currentCurve
                            wasSnappedAtOne = abs(currentCurve[nearestIndex].speedMultiplier - 1.0f) < 0.001f
                            currentOnSelectPoint(nearestIndex)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            draggingIndex = -1
                        }
                    },
                    onDragEnd = {
                        if (draggingIndex >= 0) {
                            val finalCurve = workingCurve ?: currentCurve
                            draggingIndex = -1
                            workingCurve = null
                            currentOnCurveCommit(finalCurve)
                        }
                    },
                    onDragCancel = {
                        if (draggingIndex >= 0) {
                            val finalCurve = workingCurve ?: currentCurve
                            draggingIndex = -1
                            workingCurve = null
                            currentOnCurveCommit(finalCurve)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val plot = plotRectFor(
                            androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat())
                        )
                        val activeIdx = draggingIndex
                        val activeCurve = workingCurve ?: currentCurve
                        if (activeIdx in activeCurve.indices) {
                            val isFirst = activeIdx == 0
                            val isLast = activeIdx == activeCurve.lastIndex
                            val minT = if (isFirst) 0f else (activeCurve[activeIdx - 1].normalizedTime + 0.03f)
                            val maxT = if (isLast) 1f else (activeCurve[activeIdx + 1].normalizedTime - 0.03f)

                            val newT = when {
                                isFirst -> 0f
                                isLast -> 1f
                                else -> ((change.position.x - plot.left) / plot.width)
                                    .coerceIn(minT, maxT.coerceAtLeast(minT))
                            }
                            val newSpeed = offsetToSpeed(change.position.y, plot)
                            val isNowSnapped = abs(newSpeed - 1.0f) < 0.001f
                            if (isNowSnapped && !wasSnappedAtOne) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            wasSnappedAtOne = isNowSnapped

                            val updated = activeCurve.mapIndexed { idx, pt ->
                                if (idx == activeIdx) SpeedPoint(newT, newSpeed) else pt
                            }
                            workingCurve = updated
                            currentOnCurvePreview(updated)
                        } else {
                            val t = ((change.position.x - plot.left) / plot.width).coerceIn(0f, 1f)
                            currentOnPlayheadScrub?.invoke(t)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val plot = plotRectFor(size)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f)

            // 1. Horizontal speed gridlines & labels
            yTicks.forEach { speed ->
                val pt = pointToOffset(SpeedPoint(0f, speed), plot)
                val isBaseline = abs(speed - 1.0f) < 0.001f
                drawLine(
                    color = if (isBaseline) colors.borderWhite.copy(alpha = 0.28f) else colors.gridLineSubtle,
                    start = Offset(plot.left, pt.y),
                    end = Offset(plot.right, pt.y),
                    strokeWidth = if (isBaseline) 1.2.dp.toPx() else 1.dp.toPx(),
                    pathEffect = if (isBaseline) null else dashEffect
                )

                val label = formatSpeedAxisLabel(speed)
                val measured = textMeasurer.measure(
                    text = label,
                    style = typography.microBadge.copy(
                        color = if (isBaseline) colors.textPrimary else colors.textSecondary
                    )
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (plot.left - measured.size.width - 8.dp.toPx()).coerceAtLeast(4.dp.toPx()),
                        y = pt.y - measured.size.height / 2f
                    )
                )
            }

            // 2. Vertical percentage gridlines & labels
            xTicks.forEach { frac ->
                val x = plot.left + frac * plot.width
                drawLine(
                    color = colors.gridLineSubtle.copy(alpha = 0.65f),
                    start = Offset(x, plot.top),
                    end = Offset(x, plot.bottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                val label = "${(frac * 100f).roundToInt()}%"
                val measured = textMeasurer.measure(
                    text = label,
                    style = typography.microBadge.copy(color = colors.textSecondary)
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (x - measured.size.width / 2f).coerceIn(
                            plot.left - 4.dp.toPx(),
                            size.width - measured.size.width - 4.dp.toPx()
                        ),
                        y = plot.bottom + 6.dp.toPx()
                    )
                )
            }

            // 3. Playhead vertical reference line
            val playheadX = plot.left + playheadNormalizedTime.coerceIn(0f, 1f) * plot.width
            drawLine(
                color = colors.borderWhite.copy(alpha = 0.65f),
                start = Offset(playheadX, plot.top - 4.dp.toPx()),
                end = Offset(playheadX, plot.bottom),
                strokeWidth = 1.5.dp.toPx()
            )
            drawCircle(
                color = colors.borderWhite,
                radius = 3.dp.toPx(),
                center = Offset(playheadX, plot.top - 4.dp.toPx())
            )

            // 4. Smooth cubic spline + gradient underfill
            val nodeOffsets = displayCurve.map { pointToOffset(it, plot) }
            if (nodeOffsets.size >= 2) {
                val curvePath = buildSmoothSplinePath(nodeOffsets, plot.top, plot.bottom)
                val baselineY = pointToOffset(SpeedPoint(0f, 1.0f), plot).y
                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(nodeOffsets.last().x, baselineY)
                    lineTo(nodeOffsets.first().x, baselineY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.horizontalGradient(
                        colors = VakEditColors.SpeedCurveGradientStops.map { it.copy(alpha = 0.16f) },
                        startX = plot.left,
                        endX = plot.right
                    )
                )
                drawPath(
                    path = curvePath,
                    brush = Brush.horizontalGradient(
                        colors = VakEditColors.SpeedCurveGradientStops,
                        startX = plot.left,
                        endX = plot.right
                    ),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 5. Draggable control nodes + active speed badge
            val activeIdx = if (draggingIndex >= 0) draggingIndex else currentSelectedIndex
            nodeOffsets.forEachIndexed { index, center ->
                val point = displayCurve[index]
                val nodeColor = sampleGradientColor(
                    VakEditColors.SpeedCurveGradientStops,
                    point.normalizedTime
                )
                val isSelected = index == activeIdx

                if (isSelected) {
                    drawCircle(
                        color = colors.accentPurple.copy(alpha = 0.30f),
                        radius = 14.dp.toPx(),
                        center = center
                    )
                }
                drawCircle(
                    color = colors.borderWhite,
                    radius = if (isSelected) 8.5.dp.toPx() else 6.5.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = nodeColor,
                    radius = if (isSelected) 6.dp.toPx() else 4.5.dp.toPx(),
                    center = center
                )

                if (isSelected) {
                    val badgeText = formatLiveSpeedBadge(point.speedMultiplier)
                    val measured = textMeasurer.measure(
                        text = badgeText,
                        style = typography.microBadge.copy(color = colors.textOnLight)
                    )
                    val padH = 6.dp.toPx()
                    val padV = 3.dp.toPx()
                    val boxW = measured.size.width + padH * 2
                    val boxH = measured.size.height + padV * 2
                    val boxX = (center.x - boxW / 2f).coerceIn(plot.left, plot.right - boxW)
                    val boxY = (center.y - 14.dp.toPx() - boxH).let { candidate ->
                        if (candidate < 2.dp.toPx()) center.y + 14.dp.toPx() else candidate
                    }
                    drawRoundRect(
                        color = colors.surfaceLightModal,
                        topLeft = Offset(boxX, boxY),
                        size = androidx.compose.ui.geometry.Size(boxW, boxH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(boxH / 2f, boxH / 2f)
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(boxX + padH, boxY + padV)
                    )
                }
            }
        }
    }
}

/**
 * Complete Figma Frame 12 Bezier Speed Curve Editor combining [SpeedCurveCanvas] with
 * `+ Add Point`, `Delete Point`, `Reset`, and horizontal [SpeedPreset] chips (*Montage*,
 * *Hero*, *Bullet*, etc.).
 */
@Composable
fun SpeedCurveEditorPanel(
    speedCurve: List<SpeedPoint>,
    playheadNormalizedTime: Float,
    onCurvePreview: (List<SpeedPoint>) -> Unit,
    onCurveCommit: (List<SpeedPoint>) -> Unit,
    modifier: Modifier = Modifier,
    onPlayheadScrub: ((Float) -> Unit)? = null,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val haptic = LocalHapticFeedback.current

    var selectedPointIndex by remember { mutableStateOf<Int?>(null) }

    val sortedCurve = remember(speedCurve) {
        (if (speedCurve.isEmpty()) SpeedPoint.defaultCurve() else speedCurve)
            .sortedBy { it.normalizedTime }
    }

    val removableIndex = remember(sortedCurve, selectedPointIndex, playheadNormalizedTime) {
        val sel = selectedPointIndex
        when {
            sortedCurve.size <= 2 -> null
            sel != null && sel in 1 until sortedCurve.lastIndex -> sel
            else -> {
                val nearPlayhead = sortedCurve.indices
                    .filter { it in 1 until sortedCurve.lastIndex }
                    .minByOrNull { abs(sortedCurve[it].normalizedTime - playheadNormalizedTime) }
                if (nearPlayhead != null &&
                    abs(sortedCurve[nearPlayhead].normalizedTime - playheadNormalizedTime) <= 0.06f
                ) {
                    nearPlayhead
                } else {
                    null
                }
            }
        }
    }

    val activePreset = remember(sortedCurve) {
        SpeedPreset.entries.firstOrNull { preset ->
            curvesMatch(sortedCurve, preset.points)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier.fillMaxWidth()
    ) {
        // Preset curve chips (Normal, Montage, Hero, Bullet, Jump Cut, Flash In, Flash Out)
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            SpeedPreset.entries.forEach { preset ->
                val isSelected = activePreset == preset
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(72.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedPointIndex = null
                            onCurveCommit(preset.points)
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    SpeedPresetMiniSparkline(
                        points = preset.points,
                        accent = if (isSelected) colors.accentPurple else colors.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                    )
                    Text(
                        text = preset.displayName,
                        style = typography.microBadge,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        // Interactive coordinate grid + spline
        SpeedCurveCanvas(
            speedCurve = sortedCurve,
            playheadNormalizedTime = playheadNormalizedTime,
            selectedPointIndex = selectedPointIndex,
            onSelectPoint = { selectedPointIndex = it },
            onCurvePreview = onCurvePreview,
            onCurveCommit = onCurveCommit,
            onPlayheadScrub = onPlayheadScrub
        )

        // Action row: Delete Point | + Add Point | Reset
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            VakEditPillButton(
                text = "Delete",
                leadingIcon = Lucide.Trash2,
                variant = VakEditPillVariant.Dark,
                size = VakEditPillSize.Compact,
                enabled = removableIndex != null,
                onClick = {
                    val idx = removableIndex ?: return@VakEditPillButton
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val updated = speedCurveEvaluator.removeControlPoint(sortedCurve, idx)
                    selectedPointIndex = null
                    onCurveCommit(updated)
                }
            )

            // Figma Frame 12 48.dp #7A78FF + Add point button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(spacing.speedAddFabSize)
                    .clip(shapes.circle)
                    .background(colors.accentPurple)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val t = playheadNormalizedTime.coerceIn(0f, 1f)
                        val speedAtPlayhead = speedCurveEvaluator.interpolateSpeed(sortedCurve, t)
                        val updated = speedCurveEvaluator.addControlPoint(sortedCurve, t, speedAtPlayhead)
                        selectedPointIndex = updated.indexOfFirst { abs(it.normalizedTime - t) < 0.015f }
                            .takeIf { it >= 0 }
                        onCurveCommit(updated)
                    }
            ) {
                Icon(
                    imageVector = Lucide.Plus,
                    contentDescription = "Add Point",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            VakEditPillButton(
                text = "Reset",
                leadingIcon = Lucide.RotateCcw,
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                enabled = !curvesMatch(sortedCurve, SpeedPreset.NORMAL.points),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    selectedPointIndex = null
                    onCurveCommit(SpeedPreset.NORMAL.points)
                }
            )
        }
    }
}

@Composable
private fun SpeedPresetMiniSparkline(
    points: List<SpeedPoint>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sorted = points.sortedBy { it.normalizedTime }
        if (sorted.size < 2) return@Canvas
        val logMin = log2(SpeedPoint.MIN_SPEED)
        val logMax = log2(SpeedPoint.MAX_SPEED)
        val offsets = sorted.map { pt ->
            val x = pt.normalizedTime.coerceIn(0f, 1f) * size.width
            val normY = ((log2(pt.speedMultiplier) - logMin) / (logMax - logMin)).coerceIn(0f, 1f)
            val y = size.height - normY * size.height
            Offset(x, y)
        }
        val path = buildSmoothSplinePath(offsets, 0f, size.height)
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Converts sorted control nodes into a smooth Catmull-Rom cubic Bezier [Path] clamped
 * vertically within `[minY, maxY]` to avoid spline overshoot outside axis bounds.
 */
private fun buildSmoothSplinePath(
    points: List<Offset>,
    minY: Float,
    maxY: Float
): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    for (i in 0 until points.lastIndex) {
        val p0 = if (i > 0) points[i - 1] else points[i]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = if (i + 2 < points.size) points[i + 2] else points[i + 1]

        val cp1x = (p1.x + (p2.x - p0.x) / 6f).coerceIn(p1.x, p2.x)
        val cp1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(minY, maxY)
        val cp2x = (p2.x - (p3.x - p1.x) / 6f).coerceIn(p1.x, p2.x)
        val cp2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(minY, maxY)

        path.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
    }
    return path
}

private inline fun List<SpeedPoint>.indexOfNearestNode(
    target: Offset,
    maxDistPx: Float,
    crossinline mapper: (SpeedPoint) -> Offset
): Int {
    var bestIndex = -1
    var bestDist = maxDistPx
    for (i in indices) {
        val pt = mapper(this[i])
        val d = hypot(target.x - pt.x, target.y - pt.y)
        if (d <= bestDist) {
            bestDist = d
            bestIndex = i
        }
    }
    return bestIndex
}

private fun sampleGradientColor(stops: List<Color>, fraction: Float): Color {
    if (stops.isEmpty()) return Color.White
    if (stops.size == 1) return stops.first()
    val t = fraction.coerceIn(0f, 1f) * (stops.lastIndex)
    val idx = t.toInt().coerceIn(0, stops.lastIndex - 1)
    val localT = (t - idx).coerceIn(0f, 1f)
    return lerp(stops[idx], stops[idx + 1], localT)
}

private fun formatSpeedAxisLabel(speed: Float): String = when {
    abs(speed - 0.125f) < 0.005f -> "1/8x"
    abs(speed - 0.25f) < 0.005f -> "1/4x"
    abs(speed - 0.5f) < 0.005f -> "1/2x"
    else -> "${speed.roundToInt()}x"
}

private fun formatLiveSpeedBadge(speed: Float): String {
    val tenths = (speed * 10f).roundToInt()
    val whole = tenths / 10
    val frac = abs(tenths % 10)
    return if (frac == 0) "${whole}x" else "${whole}.${frac}x"
}

private fun curvesMatch(a: List<SpeedPoint>, b: List<SpeedPoint>): Boolean {
    if (a.size != b.size) return false
    return a.zip(b).all { (p1, p2) ->
        abs(p1.normalizedTime - p2.normalizedTime) < 0.01f &&
            abs(p1.speedMultiplier - p2.speedMultiplier) < 0.02f
    }
}
