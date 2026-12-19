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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.UpdateTextLayerUseCase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ActiveGestureMode {
    NONE,
    TAP_OR_TRANSFORM_LAYER,
    CORNER_RESIZE,
    TAP_EMPTY
}

/**
 * Interactive video preview text overlay canvas matching Figma Frames 10, 14, and 15.
 *
 * Supports:
 * - Pinch-to-scale, two-finger rotation, and drag positioning on active [TextLayer]s.
 * - Magnetic center snapping guides (`8.dp` purple horizontal/vertical center guidelines).
 * - Selection bounding box with corner resize handle and floating white Edit/Duplicate/Delete pill.
 */
@Composable
fun TextOverlayCanvas(
    textLayers: List<TextLayer>,
    currentPositionMs: Long,
    selectedLayerId: String?,
    onSelectLayer: (String?) -> Unit,
    onTransformPreview: (
        layerId: String,
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float
    ) -> Unit,
    onTransformCommit: (layerId: String) -> Unit,
    onEditLayer: (String) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    modifier: Modifier = Modifier,
    showAllLayers: Boolean = false,
    showSelection: Boolean = true,
    enableBuiltInGestures: Boolean = true,
    layerSizes: MutableMap<String, IntSize> = remember { mutableStateMapOf() },
    snapThresholdDp: Dp = VakEditTheme.spacing.magneticSnapThreshold,
    updateTextLayerUseCase: UpdateTextLayerUseCase = remember { UpdateTextLayerUseCase() },
    evaluateKeyframes: EvaluateKeyframesUseCase = remember { EvaluateKeyframesUseCase() },
    onSnapStateChange: ((snappedHorizontalCenter: Boolean, snappedVerticalCenter: Boolean) -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val visibleLayers = remember(textLayers, currentPositionMs, showAllLayers) {
        if (showAllLayers) {
            textLayers.filter { !it.isHidden }
        } else {
            textLayers.filter { !it.isHidden && currentPositionMs in it.startMs..it.endMs }
        }
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    var showSnapVerticalLine by remember { mutableStateOf(false) }
    var showSnapHorizontalLine by remember { mutableStateOf(false) }

    val currentVisibleLayers by rememberUpdatedState(visibleLayers)
    val currentSelectedId by rememberUpdatedState(selectedLayerId)
    val currentCanvasSize by rememberUpdatedState(canvasSize)
    val currentPosition by rememberUpdatedState(currentPositionMs)
    val currentOnSelectLayer by rememberUpdatedState(onSelectLayer)
    val currentOnTransformPreview by rememberUpdatedState(onTransformPreview)
    val currentOnTransformCommit by rememberUpdatedState(onTransformCommit)
    val currentOnEditLayer by rememberUpdatedState(onEditLayer)
    val currentOnSnapStateChange by rememberUpdatedState(onSnapStateChange)

    val handleHitRadiusPx = with(density) { 26.dp.toPx() }
    val layerHitPaddingPx = with(density) { 12.dp.toPx() }
    val snapThresholdPx = with(density) { snapThresholdDp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .then(
                if (enableBuiltInGestures) {
                    Modifier.pointerInput(snapThresholdPx) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = currentCanvasSize.width.toFloat().coerceAtLeast(1f)
                        val height = currentCanvasSize.height.toFloat().coerceAtLeast(1f)
                        val layers = currentVisibleLayers
                        val selLayer = layers.firstOrNull { it.id == currentSelectedId }

                        var mode = ActiveGestureMode.TAP_EMPTY
                        var targetLayer: TextLayer? = null

                        // 1. Check bottom-right corner resize handle on currently selected layer
                        if (selLayer != null) {
                            val boxSize = layerSizes[selLayer.id] ?: IntSize(120, 48)
                            val eval = evaluateKeyframes.evaluate(
                                selLayer.keyframes,
                                (currentPosition - selLayer.startMs).coerceIn(0L, selLayer.durationMs),
                                selLayer.baseTransform()
                            )
                            val cornerPos = computeBottomRightHandleCanvasPos(
                                transform = eval,
                                boxSize = boxSize,
                                canvasWidth = width,
                                canvasHeight = height
                            )
                            if (hypot(down.position.x - cornerPos.x, down.position.y - cornerPos.y) <= handleHitRadiusPx) {
                                mode = ActiveGestureMode.CORNER_RESIZE
                                targetLayer = selLayer
                                down.consume()
                            }
                        }

                        // 2. Hit-test visible layers top-to-bottom
                        if (mode == ActiveGestureMode.TAP_EMPTY) {
                            val hit = layers.asReversed().firstOrNull { layer ->
                                val boxSize = layerSizes[layer.id] ?: IntSize(120, 48)
                                val eval = evaluateKeyframes.evaluate(
                                    layer.keyframes,
                                    (currentPosition - layer.startMs).coerceIn(0L, layer.durationMs),
                                    layer.baseTransform()
                                )
                                hitTestLayer(
                                    point = down.position,
                                    transform = eval,
                                    boxSize = boxSize,
                                    canvasWidth = width,
                                    canvasHeight = height,
                                    paddingPx = layerHitPaddingPx
                                )
                            }
                            if (hit != null) {
                                mode = ActiveGestureMode.TAP_OR_TRANSFORM_LAYER
                                targetLayer = hit
                            }
                        }

                        var hasMoved = false
                        var totalPan = Offset.Zero
                        val initialLayer = targetLayer
                        val initialEval = initialLayer?.let { l ->
                            evaluateKeyframes.evaluate(
                                l.keyframes,
                                (currentPosition - l.startMs).coerceIn(0L, l.durationMs),
                                l.baseTransform()
                            )
                        }
                        var rawXNorm = initialEval?.offsetXNorm ?: 0.5f
                        var rawYNorm = initialEval?.offsetYNorm ?: 0.5f
                        var workingScale = initialEval?.scale ?: 1f
                        var workingRotation = initialEval?.rotationDeg ?: 0f
                        var prevSnappedX = false
                        var prevSnappedY = false

                        val initialBoxSize = initialLayer?.let { layerSizes[it.id] } ?: IntSize(120, 48)
                        val baseCornerRadiusPx = hypot(
                            initialBoxSize.width / 2f,
                            initialBoxSize.height / 2f
                        ).coerceAtLeast(16f)

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                showSnapVerticalLine = false
                                showSnapHorizontalLine = false
                                currentOnSnapStateChange?.invoke(false, false)

                                if (!hasMoved) {
                                    when (mode) {
                                        ActiveGestureMode.TAP_OR_TRANSFORM_LAYER -> {
                                            val tapped = initialLayer
                                            if (tapped != null) {
                                                if (tapped.id == currentSelectedId) {
                                                    currentOnEditLayer(tapped.id)
                                                } else {
                                                    currentOnSelectLayer(tapped.id)
                                                }
                                            }
                                        }
                                        ActiveGestureMode.TAP_EMPTY -> {
                                            currentOnSelectLayer(null)
                                        }
                                        else -> Unit
                                    }
                                } else if (initialLayer != null &&
                                    (mode == ActiveGestureMode.TAP_OR_TRANSFORM_LAYER ||
                                        mode == ActiveGestureMode.CORNER_RESIZE)
                                ) {
                                    currentOnTransformCommit(initialLayer.id)
                                }
                                break
                            }

                            when (mode) {
                                ActiveGestureMode.CORNER_RESIZE -> {
                                    val active = initialLayer ?: continue
                                    val pointer = pressed.first()
                                    val centerX = rawXNorm * width
                                    val centerY = rawYNorm * height
                                    val dist = hypot(pointer.position.x - centerX, pointer.position.y - centerY)
                                    if (!hasMoved && hypot(pointer.position.x - down.position.x, pointer.position.y - down.position.y) > 2f) {
                                        hasMoved = true
                                    }
                                    val nextScale = (dist / baseCornerRadiusPx).coerceIn(0.35f, 4.5f)
                                    workingScale = nextScale
                                    currentOnTransformPreview(
                                        active.id,
                                        rawXNorm,
                                        rawYNorm,
                                        workingScale,
                                        workingRotation
                                    )
                                    pressed.forEach { it.consume() }
                                }
                                ActiveGestureMode.TAP_OR_TRANSFORM_LAYER -> {
                                    val active = initialLayer ?: continue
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
                                            if (active.id != currentSelectedId) {
                                                currentOnSelectLayer(active.id)
                                            }
                                        }
                                    }

                                    if (hasMoved) {
                                        rawXNorm = (rawXNorm + pan.x / width).coerceIn(0.05f, 0.95f)
                                        rawYNorm = (rawYNorm + pan.y / height).coerceIn(0.05f, 0.95f)
                                        workingScale = (workingScale * zoom).coerceIn(0.35f, 4.5f)
                                        workingRotation = normalizeAngleDeg(workingRotation + rotation)

                                        val threshXNorm = (snapThresholdPx / width).coerceAtLeast(0.005f)
                                        val threshYNorm = (snapThresholdPx / height).coerceAtLeast(0.005f)
                                        val snapX = updateTextLayerUseCase.snapToCenter(
                                            offsetXNorm = rawXNorm,
                                            offsetYNorm = 0.5f,
                                            thresholdNorm = threshXNorm
                                        )
                                        val snapY = updateTextLayerUseCase.snapToCenter(
                                            offsetXNorm = 0.5f,
                                            offsetYNorm = rawYNorm,
                                            thresholdNorm = threshYNorm
                                        )

                                        val isSnappedX = snapX.snappedHorizontalCenter
                                        val isSnappedY = snapY.snappedVerticalCenter
                                        if ((isSnappedX && !prevSnappedX) || (isSnappedY && !prevSnappedY)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        prevSnappedX = isSnappedX
                                        prevSnappedY = isSnappedY

                                        showSnapVerticalLine = isSnappedX
                                        showSnapHorizontalLine = isSnappedY
                                        currentOnSnapStateChange?.invoke(isSnappedX, isSnappedY)

                                        currentOnTransformPreview(
                                            active.id,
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
        // 1. Magnetic center snapping purple guidelines (8.dp threshold)
        if (showSnapVerticalLine || showSnapHorizontalLine) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = 1.5.dp.toPx()
                if (showSnapVerticalLine) {
                    val cx = size.width / 2f
                    drawLine(
                        color = colors.accentPurple,
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = strokePx
                    )
                }
                if (showSnapHorizontalLine) {
                    val cy = size.height / 2f
                    drawLine(
                        color = colors.accentPurple,
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = strokePx
                    )
                }
            }
        }

        // 2. Render each visible text layer at evaluated keyframe coordinates with transform + selection frame
        visibleLayers.forEach { layer ->
            key(layer.id) {
                val isSelected = showSelection && layer.id == selectedLayerId
                val timeOffsetMs = (currentPositionMs - layer.startMs).coerceIn(0L, layer.durationMs)
                val evaluated = evaluateKeyframes.evaluate(layer.keyframes, timeOffsetMs, layer.baseTransform())
                val boxSize = layerSizes[layer.id] ?: IntSize.Zero
                val centerX = evaluated.offsetXNorm * canvasSize.width
                val centerY = evaluated.offsetYNorm * canvasSize.height

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (centerX - boxSize.width / 2f).roundToInt(),
                                y = (centerY - boxSize.height / 2f).roundToInt()
                            )
                        }
                        .onSizeChanged { measured ->
                            layerSizes[layer.id] = measured
                        }
                        .graphicsLayer {
                            scaleX = evaluated.scale
                            scaleY = evaluated.scale
                            rotationZ = evaluated.rotationDeg
                        }
                ) {
                    StyledTextLayerContent(
                        layer = layer.copy(opacity = evaluated.opacity),
                        isSelected = isSelected,
                        currentPositionMs = currentPositionMs
                    )
                }
            }
        }

        // 3. Floating white quick-action pill (Edit / Duplicate / Delete) for selected layer
        val selectedLayer = if (showSelection) visibleLayers.firstOrNull { it.id == selectedLayerId } else null
        if (selectedLayer != null && canvasSize != IntSize.Zero) {
            val selOffsetMs = (currentPositionMs - selectedLayer.startMs).coerceIn(0L, selectedLayer.durationMs)
            val selEval = evaluateKeyframes.evaluate(selectedLayer.keyframes, selOffsetMs, selectedLayer.baseTransform())
            val boxSize = layerSizes[selectedLayer.id] ?: IntSize(120, 48)
            val centerX = selEval.offsetXNorm * canvasSize.width
            val centerY = selEval.offsetYNorm * canvasSize.height
            val halfScaledH = (boxSize.height * selEval.scale) / 2f
            val pillWidthPx = with(density) { 120.dp.toPx() }
            val pillHeightPx = with(density) { 34.dp.toPx() }
            val pillGapPx = with(density) { 14.dp.toPx() }

            val aboveY = centerY - halfScaledH - pillGapPx - pillHeightPx
            val pillY = if (aboveY >= 8f) {
                aboveY
            } else {
                (centerY + halfScaledH + pillGapPx).coerceAtMost(canvasSize.height - pillHeightPx - 8f)
            }
            val pillX = (centerX - pillWidthPx / 2f).coerceIn(
                8f,
                (canvasSize.width - pillWidthPx - 8f).coerceAtLeast(8f)
            )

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
                    imageVector = Lucide.Pencil,
                    contentDescription = "Edit text",
                    tint = colors.textOnLight,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onEditLayer(selectedLayer.id) }
                )
                Icon(
                    imageVector = Lucide.Copy,
                    contentDescription = "Duplicate text",
                    tint = colors.textOnLight,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onDuplicateLayer(selectedLayer.id) }
                )
                Icon(
                    imageVector = Lucide.Trash2,
                    contentDescription = "Delete text",
                    tint = colors.destructiveRed,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onDeleteLayer(selectedLayer.id) }
                )
            }
        }
    }
}

@Composable
private fun StyledTextLayerContent(
    layer: TextLayer,
    isSelected: Boolean,
    currentPositionMs: Long
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val fontFamily = rememberOverlayFontFamily(layer.fontId)

    val textAlign = when (layer.alignment) {
        TextAlignment.START -> TextAlign.Start
        TextAlignment.CENTER -> TextAlign.Center
        TextAlignment.END -> TextAlign.End
    }

    val fillColor = Color(layer.textColorArgb).copy(alpha = layer.opacity)
    val shadow = if (layer.hasShadow) {
        Shadow(
            color = Color.Black.copy(alpha = 0.68f * layer.opacity),
            offset = Offset(2f, 4f),
            blurRadius = 8f
        )
    } else {
        null
    }

    val baseStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = layer.fontSizeSp.sp,
        letterSpacing = layer.letterSpacingEm.em,
        lineHeight = (layer.fontSizeSp * layer.lineHeightMultiplier).sp,
        textAlign = textAlign,
        shadow = shadow
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .then(
                if (isSelected) {
                    Modifier.border(1.dp, colors.borderWhite, shapes.xs)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.then(
                if (layer.backgroundColorArgb != null) {
                    Modifier
                        .clip(shapes.sm)
                        .background(Color(layer.backgroundColorArgb!!).copy(alpha = layer.opacity))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                } else {
                    Modifier
                }
            )
        ) {
            val isAnimated = layer.captionAnimation != CaptionAnimationStyle.NONE && layer.words.isNotEmpty()
            val annotatedText: AnnotatedString? = if (isAnimated) {
                val activeIdx = layer.words.indexOfFirst { currentPositionMs in it.startMs..it.endMs }
                val wordsToDraw = if (layer.captionAnimation == CaptionAnimationStyle.TYPEWRITER && activeIdx >= 0) {
                    layer.words.take(activeIdx + 1)
                } else {
                    layer.words
                }
                buildAnnotatedString {
                    wordsToDraw.forEachIndexed { idx, word ->
                        if (idx == activeIdx) {
                            val popScale = if (layer.captionAnimation == CaptionAnimationStyle.KARAOKE_POP ||
                                layer.captionAnimation == CaptionAnimationStyle.BOUNCE
                            ) 1.16f else 1.0f
                            withStyle(
                                SpanStyle(
                                    color = Color(layer.highlightColorArgb).copy(alpha = layer.opacity),
                                    fontSize = (layer.fontSizeSp * popScale).sp
                                )
                            ) {
                                append(word.text)
                            }
                        } else {
                            append(word.text)
                        }
                        if (idx < wordsToDraw.lastIndex) append(" ")
                    }
                }
            } else null

            if (layer.borderColorArgb != null) {
                if (annotatedText != null) {
                    Text(
                        text = annotatedText,
                        style = baseStyle.copy(
                            color = Color(layer.borderColorArgb!!).copy(alpha = layer.opacity),
                            drawStyle = Stroke(width = 5f, join = StrokeJoin.Round),
                            shadow = null
                        )
                    )
                } else {
                    Text(
                        text = layer.text,
                        style = baseStyle.copy(
                            color = Color(layer.borderColorArgb!!).copy(alpha = layer.opacity),
                            drawStyle = Stroke(width = 5f, join = StrokeJoin.Round),
                            shadow = null
                        )
                    )
                }
            }
            if (annotatedText != null) {
                Text(
                    text = annotatedText,
                    style = baseStyle.copy(color = fillColor)
                )
            } else {
                Text(
                    text = layer.text,
                    style = baseStyle.copy(color = fillColor)
                )
            }
        }

        if (isSelected && !layer.isLocked) {
            // Top-left, Top-right, Bottom-left neutral handles + Bottom-right interactive resize handle
            val handleSize = 10.dp
            SelectionCornerDot(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-12).dp, y = (-8).dp)
                    .offset(x = -handleSize / 2, y = -handleSize / 2)
            )
            SelectionCornerDot(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-8).dp)
                    .offset(x = handleSize / 2, y = -handleSize / 2)
            )
            SelectionCornerDot(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-12).dp, y = 8.dp)
                    .offset(x = -handleSize / 2, y = handleSize / 2)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 8.dp)
                    .offset(x = handleSize / 2, y = handleSize / 2)
                    .size(18.dp)
                    .clip(shapes.circle)
                    .background(colors.accentPurple)
                    .border(1.5.dp, colors.borderWhite, shapes.circle)
            ) {
                Icon(
                    imageVector = Lucide.Maximize2,
                    contentDescription = "Resize",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectionCornerDot(modifier: Modifier = Modifier) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    Box(
        modifier = modifier
            .size(9.dp)
            .clip(shapes.circle)
            .background(colors.surfaceLightModal)
            .border(1.dp, colors.backgroundPrimary, shapes.circle)
    )
}

internal fun computeBottomRightHandleCanvasPos(
    transform: EvaluatedTransform,
    boxSize: IntSize,
    canvasWidth: Float,
    canvasHeight: Float
): Offset {
    val cx = transform.offsetXNorm * canvasWidth
    val cy = transform.offsetYNorm * canvasHeight
    val hx = (boxSize.width * transform.scale) / 2f
    val hy = (boxSize.height * transform.scale) / 2f
    val rad = transform.rotationDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val rx = hx * cosA - hy * sinA
    val ry = hx * sinA + hy * cosA
    return Offset(cx + rx, cy + ry)
}

internal fun hitTestLayer(
    point: Offset,
    transform: EvaluatedTransform,
    boxSize: IntSize,
    canvasWidth: Float,
    canvasHeight: Float,
    paddingPx: Float
): Boolean {
    val cx = transform.offsetXNorm * canvasWidth
    val cy = transform.offsetYNorm * canvasHeight
    val dx = point.x - cx
    val dy = point.y - cy
    val rad = -transform.rotationDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val localX = dx * cosA - dy * sinA
    val localY = dx * sinA + dy * cosA
    val hx = (boxSize.width * transform.scale) / 2f + paddingPx
    val hy = (boxSize.height * transform.scale) / 2f + paddingPx
    return abs(localX) <= hx && abs(localY) <= hy
}

private fun normalizeAngleDeg(deg: Float): Float {
    var result = deg % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
