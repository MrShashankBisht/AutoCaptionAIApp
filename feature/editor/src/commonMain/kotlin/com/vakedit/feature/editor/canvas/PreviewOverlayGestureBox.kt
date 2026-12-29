package com.vakedit.feature.editor.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.domain.usecase.UpdateTextLayerUseCase
import kotlin.math.abs
import kotlin.math.hypot

private enum class PreviewTargetKind {
    NONE,
    TEXT_LAYER,
    VIDEO_OVERLAY
}

private enum class PreviewGestureAction {
    NONE,
    CORNER_RESIZE,
    TAP_OR_TRANSFORM
}

/**
 * Coordinates touch hit-testing, drag, pinch-scale, two-finger rotation, corner resize,
 * magnetic center snapping, and quick-action selection across both [VideoOverlayCanvas]
 * and [TextOverlayCanvas] inside the video preview viewport.
 */
@Composable
fun PreviewOverlayGestureBox(
    overlays: List<VideoOverlay>,
    textLayers: List<TextLayer>,
    currentPositionMs: Long,
    activeTool: EditorTool,
    focusedTargetType: KeyframeTargetType,
    selectedOverlayId: String?,
    selectedTextLayerId: String?,
    videoPlayer: VideoPlayerPort,
    onSelectOverlay: (String?) -> Unit,
    onPreviewOverlayTransform: (String, Float, Float, Float, Float) -> Unit,
    onCommitOverlayTransform: () -> Unit,
    onOpenOverlaySettings: (String) -> Unit,
    onDuplicateOverlay: (String) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    overlaySurface: @Composable (VideoPlayerPort, String, Modifier) -> Unit,
    onSelectTextLayer: (String?) -> Unit,
    onPreviewTextTransform: (String, Float, Float, Float, Float) -> Unit,
    onCommitTextTransform: () -> Unit,
    onEditTextLayer: (String) -> Unit,
    onDuplicateTextLayer: (String) -> Unit,
    onDeleteTextLayer: (String) -> Unit,
    evaluateKeyframes: EvaluateKeyframesUseCase,
    modifier: Modifier = Modifier,
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() },
    snapThresholdDp: Dp = VakEditTheme.spacing.magneticSnapThreshold,
    snapHelper: UpdateTextLayerUseCase = remember { UpdateTextLayerUseCase() }
) {
    val colors = VakEditTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val showAllText = activeTool is EditorTool.Text
    val allowOverlayGestures = activeTool !is EditorTool.Text && activeTool != EditorTool.Mask
    val allowTextGestures = activeTool !is EditorTool.Overlay && activeTool != EditorTool.Mask

    val showOverlaySelection = when {
        activeTool == EditorTool.Mask -> false
        activeTool is EditorTool.Text -> false
        activeTool is EditorTool.Overlay -> true
        selectedOverlayId != null && (focusedTargetType == KeyframeTargetType.VIDEO_OVERLAY || selectedTextLayerId == null) -> true
        else -> false
    }
    val showTextSelection = when {
        activeTool == EditorTool.Mask -> false
        activeTool is EditorTool.Overlay -> false
        activeTool is EditorTool.Text -> true
        selectedTextLayerId != null && !showOverlaySelection -> true
        else -> false
    }

    val visibleOverlays = remember(overlays, currentPositionMs, evaluateSpeedCurve) {
        overlays
            .filter {
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(it)
                currentPositionMs in it.timelineStartMs..(it.timelineStartMs + effDur)
            }
            .sortedBy { it.zIndex }
    }
    val visibleTextLayers = remember(textLayers, currentPositionMs, showAllText) {
        if (showAllText) textLayers
        else textLayers.filter { currentPositionMs in it.startMs..it.endMs }
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val textLayerSizes = remember { mutableStateMapOf<String, IntSize>() }
    var showSnapVerticalLine by remember { mutableStateOf(false) }
    var showSnapHorizontalLine by remember { mutableStateOf(false) }

    val curOverlays by rememberUpdatedState(visibleOverlays)
    val curTextLayers by rememberUpdatedState(visibleTextLayers)
    val curPosMs by rememberUpdatedState(currentPositionMs)
    val curCanvasSize by rememberUpdatedState(canvasSize)
    val curSelectedOverlayId by rememberUpdatedState(selectedOverlayId)
    val curSelectedTextId by rememberUpdatedState(selectedTextLayerId)
    val curAllowOverlay by rememberUpdatedState(allowOverlayGestures)
    val curAllowText by rememberUpdatedState(allowTextGestures)
    val curShowOverlaySel by rememberUpdatedState(showOverlaySelection)
    val curShowTextSel by rememberUpdatedState(showTextSelection)

    val curOnSelectOverlay by rememberUpdatedState(onSelectOverlay)
    val curOnPreviewOverlay by rememberUpdatedState(onPreviewOverlayTransform)
    val curOnCommitOverlay by rememberUpdatedState(onCommitOverlayTransform)
    val curOnOpenOverlaySettings by rememberUpdatedState(onOpenOverlaySettings)
    val curOnSelectText by rememberUpdatedState(onSelectTextLayer)
    val curOnPreviewText by rememberUpdatedState(onPreviewTextTransform)
    val curOnCommitText by rememberUpdatedState(onCommitTextTransform)
    val curOnEditText by rememberUpdatedState(onEditTextLayer)

    val handleHitRadiusPx = with(density) { 26.dp.toPx() }
    val textHitPaddingPx = with(density) { 12.dp.toPx() }
    val snapThresholdPx = with(density) { snapThresholdDp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
            .pointerInput(snapThresholdPx) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val width = curCanvasSize.width.toFloat().coerceAtLeast(1f)
                        val height = curCanvasSize.height.toFloat().coerceAtLeast(1f)
                        val posMs = curPosMs

                        var targetKind = PreviewTargetKind.NONE
                        var action = PreviewGestureAction.NONE
                        var targetOverlay: VideoOverlay? = null
                        var targetText: TextLayer? = null

                        // 1. Check currently visible corner resize handle first
                        if (curAllowText && curShowTextSel && curSelectedTextId != null) {
                            val selText = curTextLayers.firstOrNull { it.id == curSelectedTextId }
                            if (selText != null && !selText.isLocked) {
                                val boxSize = textLayerSizes[selText.id] ?: IntSize(120, 48)
                                val eval = evaluateKeyframes.evaluate(
                                    selText.keyframes,
                                    (posMs - selText.startMs).coerceIn(0L, selText.durationMs),
                                    selText.baseTransform()
                                )
                                val corner = computeBottomRightHandleCanvasPos(eval, boxSize, width, height)
                                if (hypot(down.position.x - corner.x, down.position.y - corner.y) <= handleHitRadiusPx) {
                                    targetKind = PreviewTargetKind.TEXT_LAYER
                                    action = PreviewGestureAction.CORNER_RESIZE
                                    targetText = selText
                                    down.consume()
                                }
                            }
                        }
                        if (targetKind == PreviewTargetKind.NONE && curAllowOverlay && curShowOverlaySel && curSelectedOverlayId != null) {
                            val selOv = curOverlays.firstOrNull { it.id == curSelectedOverlayId }
                            if (selOv != null && !selOv.isLocked) {
                                val ovEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(selOv)
                                val eval = evaluateKeyframes.evaluate(
                                    selOv.keyframes,
                                    (posMs - selOv.timelineStartMs).coerceIn(0L, ovEffDur),
                                    selOv.baseTransform()
                                )
                                val baseW = width * eval.scale
                                val baseH = baseW * (16f / 9f)
                                val corner = computeOverlayBottomRight(
                                    eval.offsetXNorm,
                                    eval.offsetYNorm,
                                    baseW,
                                    baseH,
                                    eval.rotationDeg,
                                    width,
                                    height
                                )
                                if (hypot(down.position.x - corner.x, down.position.y - corner.y) <= handleHitRadiusPx) {
                                    targetKind = PreviewTargetKind.VIDEO_OVERLAY
                                    action = PreviewGestureAction.CORNER_RESIZE
                                    targetOverlay = selOv
                                    down.consume()
                                }
                            }
                        }

                        // 2. Hit-test text layers top-to-bottom (visually above video overlays)
                        if (targetKind == PreviewTargetKind.NONE && curAllowText) {
                            val hitText = curTextLayers.asReversed().firstOrNull { layer ->
                                val boxSize = textLayerSizes[layer.id] ?: IntSize(120, 48)
                                val eval = evaluateKeyframes.evaluate(
                                    layer.keyframes,
                                    (posMs - layer.startMs).coerceIn(0L, layer.durationMs),
                                    layer.baseTransform()
                                )
                                hitTestLayer(down.position, eval, boxSize, width, height, textHitPaddingPx)
                            }
                            if (hitText != null) {
                                targetKind = PreviewTargetKind.TEXT_LAYER
                                action = PreviewGestureAction.TAP_OR_TRANSFORM
                                targetText = hitText
                            }
                        }

                        // 3. Hit-test video overlays top-to-bottom
                        if (targetKind == PreviewTargetKind.NONE && curAllowOverlay) {
                            val hitOverlay = curOverlays.asReversed().firstOrNull { ov ->
                                val eval = evaluateKeyframes.evaluate(
                                    ov.keyframes,
                                    (posMs - ov.timelineStartMs).coerceIn(0L, ov.trimmedDurationMs),
                                    ov.baseTransform()
                                )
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
                            if (hitOverlay != null) {
                                targetKind = PreviewTargetKind.VIDEO_OVERLAY
                                action = PreviewGestureAction.TAP_OR_TRANSFORM
                                targetOverlay = hitOverlay
                            }
                        }

                        val initialEval = when (targetKind) {
                            PreviewTargetKind.TEXT_LAYER -> targetText?.let { l ->
                                evaluateKeyframes.evaluate(
                                    l.keyframes,
                                    (posMs - l.startMs).coerceIn(0L, l.durationMs),
                                    l.baseTransform()
                                )
                            }
                            PreviewTargetKind.VIDEO_OVERLAY -> targetOverlay?.let { ov ->
                                evaluateKeyframes.evaluate(
                                    ov.keyframes,
                                    (posMs - ov.timelineStartMs).coerceIn(0L, ov.trimmedDurationMs),
                                    ov.baseTransform()
                                )
                            }
                            PreviewTargetKind.NONE -> null
                        }

                        var rawXNorm = initialEval?.offsetXNorm ?: 0.5f
                        var rawYNorm = initialEval?.offsetYNorm ?: 0.5f
                        var workingScale = initialEval?.scale ?: 1f
                        var workingRotation = initialEval?.rotationDeg ?: 0f
                        var hasMoved = false
                        var totalPan = Offset.Zero
                        var prevSnappedX = false
                        var prevSnappedY = false

                        val textBaseRadius = targetText?.let { l ->
                            val sz = textLayerSizes[l.id] ?: IntSize(120, 48)
                            hypot(sz.width / 2f, sz.height / 2f).coerceAtLeast(16f)
                        } ?: 48f

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                showSnapVerticalLine = false
                                showSnapHorizontalLine = false
                                val consumedByChild = event.changes.any { it.isConsumed }
                                if (!consumedByChild) {
                                    if (!hasMoved) {
                                        when (targetKind) {
                                            PreviewTargetKind.TEXT_LAYER -> {
                                                val t = targetText
                                                if (t != null) {
                                                    if (t.id == curSelectedTextId && curShowTextSel) {
                                                        curOnEditText(t.id)
                                                    } else {
                                                        curOnSelectText(t.id)
                                                    }
                                                }
                                            }
                                            PreviewTargetKind.VIDEO_OVERLAY -> {
                                                val ov = targetOverlay
                                                if (ov != null) {
                                                    if (ov.id == curSelectedOverlayId && curShowOverlaySel) {
                                                        curOnOpenOverlaySettings(ov.id)
                                                    } else {
                                                        curOnSelectOverlay(ov.id)
                                                    }
                                                }
                                            }
                                            PreviewTargetKind.NONE -> {
                                                if (curAllowText && curShowTextSel) curOnSelectText(null)
                                                if (curAllowOverlay && curShowOverlaySel) curOnSelectOverlay(null)
                                            }
                                        }
                                    } else {
                                        when (targetKind) {
                                            PreviewTargetKind.TEXT_LAYER -> curOnCommitText()
                                            PreviewTargetKind.VIDEO_OVERLAY -> curOnCommitOverlay()
                                            PreviewTargetKind.NONE -> Unit
                                        }
                                    }
                                }
                                break
                            }

                            if (targetKind == PreviewTargetKind.NONE) {
                                continue
                            }

                            when (action) {
                                PreviewGestureAction.CORNER_RESIZE -> {
                                    val pointer = pressed.first()
                                    val cx = rawXNorm * width
                                    val cy = rawYNorm * height
                                    val dist = hypot(pointer.position.x - cx, pointer.position.y - cy)
                                    if (!hasMoved && hypot(pointer.position.x - down.position.x, pointer.position.y - down.position.y) > 2f) {
                                        hasMoved = true
                                    }
                                    if (targetKind == PreviewTargetKind.TEXT_LAYER) {
                                        val active = targetText ?: continue
                                        workingScale = (dist / textBaseRadius).coerceIn(0.35f, 4.5f)
                                        curOnPreviewText(active.id, rawXNorm, rawYNorm, workingScale, workingRotation)
                                    } else if (targetKind == PreviewTargetKind.VIDEO_OVERLAY) {
                                        val active = targetOverlay ?: continue
                                        val diagUnit = hypot(width / 2f, (width * 16f / 9f) / 2f).coerceAtLeast(16f)
                                        workingScale = (dist / diagUnit).coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)
                                        curOnPreviewOverlay(active.id, rawXNorm, rawYNorm, workingScale, workingRotation)
                                    }
                                    pressed.forEach { it.consume() }
                                }
                                PreviewGestureAction.TAP_OR_TRANSFORM -> {
                                    val isLockedTarget = (targetKind == PreviewTargetKind.TEXT_LAYER && targetText?.isLocked == true) ||
                                        (targetKind == PreviewTargetKind.VIDEO_OVERLAY && targetOverlay?.isLocked == true)
                                    if (isLockedTarget) {
                                        // Allow tap-to-select/open-settings on locked items, but block drag/pinch/rotate.
                                        continue
                                    }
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
                                            if (targetKind == PreviewTargetKind.TEXT_LAYER) {
                                                val id = targetText?.id
                                                if (id != null && (id != curSelectedTextId || !curShowTextSel)) {
                                                    curOnSelectText(id)
                                                }
                                            } else if (targetKind == PreviewTargetKind.VIDEO_OVERLAY) {
                                                val id = targetOverlay?.id
                                                if (id != null && (id != curSelectedOverlayId || !curShowOverlaySel)) {
                                                    curOnSelectOverlay(id)
                                                }
                                            }
                                        }
                                    }

                                    if (hasMoved) {
                                        rawXNorm = (rawXNorm + pan.x / width).coerceIn(0.05f, 0.95f)
                                        rawYNorm = (rawYNorm + pan.y / height).coerceIn(0.05f, 0.95f)
                                        workingRotation = normalizePreviewAngle(workingRotation + rotation)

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

                                        if (targetKind == PreviewTargetKind.TEXT_LAYER) {
                                            val active = targetText ?: continue
                                            workingScale = (workingScale * zoom).coerceIn(0.35f, 4.5f)
                                            curOnPreviewText(
                                                active.id,
                                                snapX.offsetXNorm,
                                                snapY.offsetYNorm,
                                                workingScale,
                                                workingRotation
                                            )
                                        } else if (targetKind == PreviewTargetKind.VIDEO_OVERLAY) {
                                            val active = targetOverlay ?: continue
                                            workingScale = (workingScale * zoom).coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)
                                            curOnPreviewOverlay(
                                                active.id,
                                                snapX.offsetXNorm,
                                                snapY.offsetYNorm,
                                                workingScale,
                                                workingRotation
                                            )
                                        }
                                        pressed.forEach { it.consume() }
                                    }
                                }
                                PreviewGestureAction.NONE -> Unit
                            }
                        }
                    }
                }
            }
    ) {
        VideoOverlayCanvas(
            overlays = overlays,
            currentPositionMs = currentPositionMs,
            selectedOverlayId = selectedOverlayId,
            onSelectOverlay = onSelectOverlay,
            onTransformPreview = onPreviewOverlayTransform,
            onTransformCommit = { onCommitOverlayTransform() },
            onOpenSettings = onOpenOverlaySettings,
            onDuplicateOverlay = onDuplicateOverlay,
            onDeleteOverlay = onDeleteOverlay,
            overlaySurface = { overlayId, surfaceModifier ->
                overlaySurface(videoPlayer, overlayId, surfaceModifier)
            },
            interactive = allowOverlayGestures,
            showSelection = showOverlaySelection,
            enableBuiltInGestures = false,
            evaluateKeyframes = evaluateKeyframes,
            evaluateSpeedCurve = evaluateSpeedCurve,
            modifier = Modifier.fillMaxSize()
        )

        TextOverlayCanvas(
            textLayers = textLayers,
            currentPositionMs = currentPositionMs,
            selectedLayerId = selectedTextLayerId,
            onSelectLayer = onSelectTextLayer,
            onTransformPreview = onPreviewTextTransform,
            onTransformCommit = { onCommitTextTransform() },
            onEditLayer = onEditTextLayer,
            onDuplicateLayer = onDuplicateTextLayer,
            onDeleteLayer = onDeleteTextLayer,
            showAllLayers = showAllText,
            showSelection = showTextSelection,
            enableBuiltInGestures = false,
            layerSizes = textLayerSizes,
            evaluateKeyframes = evaluateKeyframes,
            modifier = Modifier.fillMaxSize()
        )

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
    }
}

private fun normalizePreviewAngle(deg: Float): Float {
    var result = deg % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
