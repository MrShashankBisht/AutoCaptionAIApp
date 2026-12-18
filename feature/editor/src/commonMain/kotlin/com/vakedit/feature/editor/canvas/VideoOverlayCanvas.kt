package com.vakedit.feature.editor.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.domain.usecase.UpdateTextLayerUseCase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class OverlayGestureMode {
    NONE,
    TAP_OR_TRANSFORM,
    CORNER_RESIZE,
    TAP_EMPTY
}

/**
 * Interactive video overlay PiP layer canvas supporting multiple concurrent [VideoOverlay]s,
 * keyframe evaluation, pinch-to-scale, rotate, drag with center snapping, and quick actions.
 */
@Composable
fun VideoOverlayCanvas(
    overlays: List<VideoOverlay>,
    currentPositionMs: Long,
    selectedOverlayId: String?,
    onSelectOverlay: (String?) -> Unit,
    onTransformPreview: (
        overlayId: String,
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float
    ) -> Unit,
    onTransformCommit: (overlayId: String) -> Unit,
    onOpenSettings: (String) -> Unit,
    onDuplicateOverlay: (String) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    overlaySurface: @Composable (overlayId: String, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    showSelection: Boolean = interactive,
    enableBuiltInGestures: Boolean = true,
    snapThresholdDp: Dp = VakEditTheme.spacing.magneticSnapThreshold,
    evaluateKeyframes: EvaluateKeyframesUseCase = remember { EvaluateKeyframesUseCase() },
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() },
    snapHelper: UpdateTextLayerUseCase = remember { UpdateTextLayerUseCase() }
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val visibleOverlays = remember(overlays, currentPositionMs, evaluateSpeedCurve) {
        overlays
            .filter {
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(it)
                currentPositionMs in it.timelineStartMs..(it.timelineStartMs + effDur)
            }
            .sortedBy { it.zIndex }
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var showSnapVerticalLine by remember { mutableStateOf(false) }
    var showSnapHorizontalLine by remember { mutableStateOf(false) }

    val currentVisibleOverlays by rememberUpdatedState(visibleOverlays)
    val currentSelectedId by rememberUpdatedState(selectedOverlayId)
    val currentCanvasSize by rememberUpdatedState(canvasSize)
    val currentPosition by rememberUpdatedState(currentPositionMs)
    val currentInteractive by rememberUpdatedState(interactive)
    val currentOnSelect by rememberUpdatedState(onSelectOverlay)
    val currentOnPreview by rememberUpdatedState(onTransformPreview)
    val currentOnCommit by rememberUpdatedState(onTransformCommit)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)

    val handleHitRadiusPx = with(density) { 26.dp.toPx() }
    val snapThresholdPx = with(density) { snapThresholdDp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .then(
                if (interactive && enableBuiltInGestures) {
                    Modifier.pointerInput(snapThresholdPx) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!currentInteractive) continue
                                val width = currentCanvasSize.width.toFloat().coerceAtLeast(1f)
                                val height = currentCanvasSize.height.toFloat().coerceAtLeast(1f)
                                val activeList = currentVisibleOverlays
                                if (activeList.isEmpty()) continue

                                val evaluatedList = activeList.map { ov ->
                                    val offsetMs = (currentPosition - ov.timelineStartMs)
                                        .coerceIn(0L, ov.trimmedDurationMs)
                                    ov to evaluateKeyframes.evaluate(ov.keyframes, offsetMs, ov.baseTransform())
                                }

                                val selEntry = evaluatedList.firstOrNull { it.first.id == currentSelectedId }
                                var mode = OverlayGestureMode.TAP_EMPTY
                                var targetEntry = selEntry

                                if (selEntry != null) {
                                    val (ov, eval) = selEntry
                                    val baseW = width * eval.scale
                                    val baseH = baseW * (16f / 9f)
                                    val corner = computeOverlayBottomRight(eval.offsetXNorm, eval.offsetYNorm, baseW, baseH, eval.rotationDeg, width, height)
                                    if (hypot(down.position.x - corner.x, down.position.y - corner.y) <= handleHitRadiusPx) {
                                        mode = OverlayGestureMode.CORNER_RESIZE
                                        targetEntry = ov to eval
                                        down.consume()
                                    }
                                }

                                if (mode == OverlayGestureMode.TAP_EMPTY) {
                                    val hit = evaluatedList.asReversed().firstOrNull { (_, eval) ->
                                        val baseW = width * eval.scale
                                        val baseH = baseW * (16f / 9f)
                                        hitTestOverlayBox(
                                            point = down.position,
                                            offsetXNorm = eval.offsetXNorm,
                                            offsetYNorm = eval.offsetYNorm,
                                            boxW = baseW,
                                            boxH = baseH,
                                            rotationDeg = eval.rotationDeg,
                                            canvasW = width,
                                            canvasH = height
                                        )
                                    }
                                    if (hit != null) {
                                        mode = OverlayGestureMode.TAP_OR_TRANSFORM
                                        targetEntry = hit
                                    }
                                }

                                if (mode == OverlayGestureMode.TAP_EMPTY) {
                                    // Allow underlying canvas (e.g. TextOverlayCanvas) to receive taps when not hitting an overlay.
                                    continue
                                }

                                var hasMoved = false
                                var totalPan = Offset.Zero
                                val initialOv = targetEntry?.first ?: continue
                                val initialEval = targetEntry.second
                                var rawXNorm = initialEval.offsetXNorm
                                var rawYNorm = initialEval.offsetYNorm
                                var workingScale = initialEval.scale
                                var workingRotation = initialEval.rotationDeg
                                var prevSnappedX = false
                                var prevSnappedY = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        showSnapVerticalLine = false
                                        showSnapHorizontalLine = false
                                        if (!hasMoved) {
                                            if (initialOv.id == currentSelectedId) {
                                                currentOnOpenSettings(initialOv.id)
                                            } else {
                                                currentOnSelect(initialOv.id)
                                            }
                                        } else {
                                            currentOnCommit(initialOv.id)
                                        }
                                        break
                                    }

                                    when (mode) {
                                        OverlayGestureMode.CORNER_RESIZE -> {
                                            val pointer = pressed.first()
                                            val cx = rawXNorm * width
                                            val cy = rawYNorm * height
                                            val dist = hypot(pointer.position.x - cx, pointer.position.y - cy)
                                            if (!hasMoved && hypot(pointer.position.x - down.position.x, pointer.position.y - down.position.y) > 2f) {
                                                hasMoved = true
                                            }
                                            val diagUnit = hypot(width / 2f, (width * 16f / 9f) / 2f).coerceAtLeast(16f)
                                            workingScale = (dist / diagUnit).coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)
                                            currentOnPreview(initialOv.id, rawXNorm, rawYNorm, workingScale, workingRotation)
                                            pressed.forEach { it.consume() }
                                        }
                                        OverlayGestureMode.TAP_OR_TRANSFORM -> {
                                            val pan = event.calculatePan()
                                            val zoom = event.calculateZoom()
                                            val rotation = event.calculateRotation()
                                            if (!hasMoved) {
                                                totalPan += pan
                                                val movedEnough = totalPan.getDistance() > viewConfiguration.touchSlop ||
                                                    pressed.size >= 2 ||
                                                    abs(zoom - 1f) > 0.01f ||
                                                    abs(rotation) > 0.5f
                                                if (movedEnough) {
                                                    hasMoved = true
                                                    if (initialOv.id != currentSelectedId) {
                                                        currentOnSelect(initialOv.id)
                                                    }
                                                }
                                            }

                                            if (hasMoved) {
                                                rawXNorm = (rawXNorm + pan.x / width).coerceIn(0.05f, 0.95f)
                                                rawYNorm = (rawYNorm + pan.y / height).coerceIn(0.05f, 0.95f)
                                                workingScale = (workingScale * zoom).coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)
                                                workingRotation = normalizeOverlayAngle(workingRotation + rotation)

                                                val threshX = (snapThresholdPx / width).coerceAtLeast(0.005f)
                                                val threshY = (snapThresholdPx / height).coerceAtLeast(0.005f)
                                                val snapX = snapHelper.snapToCenter(rawXNorm, 0.5f, threshX)
                                                val snapY = snapHelper.snapToCenter(0.5f, rawYNorm, threshY)

                                                val isSnappedX = snapX.snappedHorizontalCenter
                                                val isSnappedY = snapY.snappedVerticalCenter
                                                if ((isSnappedX && !prevSnappedX) || (isSnappedY && !prevSnappedY)) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                prevSnappedX = isSnappedX
                                                prevSnappedY = isSnappedY
                                                showSnapVerticalLine = isSnappedX
                                                showSnapHorizontalLine = isSnappedY

                                                currentOnPreview(
                                                    initialOv.id,
                                                    snapX.offsetXNorm,
                                                    snapY.offsetYNorm,
                                                    workingScale,
                                                    workingRotation
                                                )
                                                pressed.forEach { it.consume() }
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (showSnapVerticalLine || showSnapHorizontalLine) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = 1.5.dp.toPx()
                if (showSnapVerticalLine) {
                    drawLine(
                        color = colors.accentPurple,
                        start = Offset(size.width / 2f, 0f),
                        end = Offset(size.width / 2f, size.height),
                        strokeWidth = strokePx
                    )
                }
                if (showSnapHorizontalLine) {
                    drawLine(
                        color = colors.accentPurple,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = strokePx
                    )
                }
            }
        }

        visibleOverlays.forEach { overlay ->
            key(overlay.id) {
                val ovEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
                val timeOffsetMs = (currentPositionMs - overlay.timelineStartMs)
                    .coerceIn(0L, ovEffDur)
                val evaluated = evaluateKeyframes.evaluate(
                    keyframes = overlay.keyframes,
                    timeOffsetMs = timeOffsetMs,
                    fallback = overlay.baseTransform()
                )
                val isSelected = showSelection && overlay.id == selectedOverlayId
                val baseWidthDp = maxWidth * evaluated.scale
                val baseHeightDp = baseWidthDp * (16f / 9f)
                val baseWidthPx = with(density) { baseWidthDp.toPx() }
                val baseHeightPx = with(density) { baseHeightDp.toPx() }
                val centerX = evaluated.offsetXNorm * canvasSize.width
                val centerY = evaluated.offsetYNorm * canvasSize.height
                val cornerRadiusDp = minOf(baseWidthDp, baseHeightDp) * overlay.cornerRadiusNorm

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (centerX - baseWidthPx / 2f).roundToInt(),
                                y = (centerY - baseHeightPx / 2f).roundToInt()
                            )
                        }
                        .size(width = baseWidthDp, height = baseHeightDp)
                        .graphicsLayer {
                            rotationZ = evaluated.rotationDeg
                            alpha = evaluated.opacity
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(cornerRadiusDp))
                            .background(colors.backgroundScrimDark.copy(alpha = 0.25f))
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.5.dp, colors.accentPurple, RoundedCornerShape(cornerRadiusDp))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        overlaySurface(overlay.id, Modifier.fillMaxSize())
                    }

                    if (isSelected && !overlay.isLocked) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 8.dp, y = 8.dp)
                                .size(18.dp)
                                .clip(shapes.circle)
                                .background(colors.accentPurple)
                                .border(1.5.dp, colors.borderWhite, shapes.circle)
                        ) {
                            Icon(
                                imageVector = Lucide.Maximize2,
                                contentDescription = "Resize overlay",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }

        val selectedEntry = if (showSelection) {
            visibleOverlays.firstOrNull { it.id == selectedOverlayId }
        } else {
            null
        }
        if (selectedEntry != null && canvasSize != IntSize.Zero) {
            val selEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(selectedEntry)
            val timeOffsetMs = (currentPositionMs - selectedEntry.timelineStartMs)
                .coerceIn(0L, selEffDur)
            val evaluated = evaluateKeyframes.evaluate(
                keyframes = selectedEntry.keyframes,
                timeOffsetMs = timeOffsetMs,
                fallback = selectedEntry.baseTransform()
            )
            val boxW = canvasSize.width * evaluated.scale
            val boxH = boxW * (16f / 9f)
            val centerX = evaluated.offsetXNorm * canvasSize.width
            val centerY = evaluated.offsetYNorm * canvasSize.height
            val pillWidthPx = with(density) { 120.dp.toPx() }
            val pillHeightPx = with(density) { 34.dp.toPx() }
            val pillGapPx = with(density) { 12.dp.toPx() }
            val aboveY = centerY - boxH / 2f - pillGapPx - pillHeightPx
            val pillY = if (aboveY >= 8f) aboveY else (centerY + boxH / 2f + pillGapPx).coerceAtMost(canvasSize.height - pillHeightPx - 8f)
            val pillX = (centerX - pillWidthPx / 2f).coerceIn(8f, (canvasSize.width - pillWidthPx - 8f).coerceAtLeast(8f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                    .clip(shapes.pill)
                    .background(colors.surfaceLightModal)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Lucide.SlidersHorizontal,
                    contentDescription = "Overlay settings",
                    tint = colors.textOnLight,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onOpenSettings(selectedEntry.id) }
                )
                Icon(
                    imageVector = Lucide.Copy,
                    contentDescription = "Duplicate overlay",
                    tint = colors.textOnLight,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onDuplicateOverlay(selectedEntry.id) }
                )
                Icon(
                    imageVector = Lucide.Trash2,
                    contentDescription = "Delete overlay",
                    tint = colors.destructiveRed,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onDeleteOverlay(selectedEntry.id) }
                )
            }
        }
    }
}

internal fun computeOverlayBottomRight(
    offsetXNorm: Float,
    offsetYNorm: Float,
    boxW: Float,
    boxH: Float,
    rotationDeg: Float,
    canvasW: Float,
    canvasH: Float
): Offset {
    val cx = offsetXNorm * canvasW
    val cy = offsetYNorm * canvasH
    val hx = boxW / 2f
    val hy = boxH / 2f
    val rad = rotationDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    return Offset(cx + (hx * cosA - hy * sinA), cy + (hx * sinA + hy * cosA))
}

internal fun hitTestOverlayBox(
    point: Offset,
    offsetXNorm: Float,
    offsetYNorm: Float,
    boxW: Float,
    boxH: Float,
    rotationDeg: Float,
    canvasW: Float,
    canvasH: Float
): Boolean {
    val cx = offsetXNorm * canvasW
    val cy = offsetYNorm * canvasH
    val dx = point.x - cx
    val dy = point.y - cy
    val rad = -rotationDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val localX = dx * cosA - dy * sinA
    val localY = dx * sinA + dy * cosA
    return abs(localX) <= boxW / 2f + 16f && abs(localY) <= boxH / 2f + 16f
}

private fun normalizeOverlayAngle(deg: Float): Float {
    var result = deg % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
