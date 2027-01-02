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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskPoint
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val MaskGuideYellow = Color(0xFFF5C518)

private enum class MaskHandleKind {
    NONE,
    BODY_MOVE_OR_PINCH,
    CENTER_MOVE,
    FEATHER,
    ROTATE,
    SCALE_UNIFORM,
    SCALE_X,
    SCALE_Y,
    CORNER_RADIUS,
    MIRROR_WIDTH,
    CUSTOM_VERTEX,
    CUSTOM_MIDPOINT
}

private data class MaskLayerFrame(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float
) {
    val aspectRatio: Float
        get() = (width / height.coerceAtLeast(1f)).coerceIn(0.2f, 5.0f)

    val ax: Float
        get() = if (aspectRatio >= 1f) aspectRatio else 1f

    val ay: Float
        get() = if (aspectRatio >= 1f) 1f else 1f / aspectRatio

    fun uvToCanvas(u: Float, v: Float): Offset {
        val lx = (u - 0.5f) * width
        val ly = (v - 0.5f) * height
        val rad = rotationDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Offset(
            x = centerX + lx * c - ly * s,
            y = centerY + lx * s + ly * c
        )
    }

    fun canvasToUv(pt: Offset): Offset {
        val dx = pt.x - centerX
        val dy = pt.y - centerY
        val rad = -rotationDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val lx = dx * c - dy * s
        val ly = dx * s + dy * c
        return Offset(
            x = 0.5f + lx / width.coerceAtLeast(1f),
            y = 0.5f + ly / height.coerceAtLeast(1f)
        )
    }

    fun localToUv(mask: LayerMask, lx: Float, ly: Float): Offset {
        val rad = mask.rotationDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val sx = lx * c - ly * s
        val sy = lx * s + ly * c
        return Offset(
            x = mask.positionXNorm + sx / ax,
            y = mask.positionYNorm + sy / ay
        )
    }

    fun localToCanvas(mask: LayerMask, lx: Float, ly: Float): Offset {
        val uv = localToUv(mask, lx, ly)
        return uvToCanvas(uv.x, uv.y)
    }

    fun uvToLocal(mask: LayerMask, u: Float, v: Float): Offset {
        val sx = (u - mask.positionXNorm) * ax
        val sy = (v - mask.positionYNorm) * ay
        val rad = -mask.rotationDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Offset(
            x = sx * c - sy * s,
            y = sx * s + sy * c
        )
    }
}

/**
 * Interactive on-canvas mask editor drawn directly over the preview viewport when [EditorTool.Mask]
 * is active. Supports direct touch dragging, pinch-to-resize, two-finger rotation, dedicated
 * feather/width/height/corner-radius/rotation handles, and custom polygon vertex editing.
 */
@Composable
fun MaskCanvasOverlay(
    mask: LayerMask,
    timeOffsetMs: Long,
    isOverlayTarget: Boolean,
    targetTransform: EvaluatedTransform,
    selectedCustomPointIndex: Int,
    onSelectCustomPoint: (Int) -> Unit,
    onPreviewMask: (LayerMask) -> Unit,
    onCommitMask: () -> Unit,
    evaluateMask: EvaluateMaskUseCase,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val evaluatedMask = remember(mask, timeOffsetMs) {
        evaluateMask.evaluate(mask, timeOffsetMs)
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var snapCenterX by remember { mutableStateOf(false) }
    var snapCenterY by remember { mutableStateOf(false) }

    val frame = remember(viewportSize, isOverlayTarget, targetTransform) {
        computeMaskLayerFrame(viewportSize, isOverlayTarget, targetTransform)
    }

    val curMask by rememberUpdatedState(evaluatedMask)
    val curFrame by rememberUpdatedState(frame)
    val curSelectedCustomIdx by rememberUpdatedState(selectedCustomPointIndex)
    val curOnSelectCustom by rememberUpdatedState(onSelectCustomPoint)
    val curOnPreview by rememberUpdatedState(onPreviewMask)
    val curOnCommit by rememberUpdatedState(onCommitMask)

    val hitRadiusPx = with(density) { 24.dp.toPx() }
    val snapThresholdUv = 0.025f

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .then(
                if (evaluatedMask.shape == MaskShape.NONE) {
                    Modifier
                } else {
                    Modifier.pointerInput(evaluatedMask.shape) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                val activeFrame = curFrame ?: continue
                                var working = curMask

                                val hit = hitTestMaskHandles(
                                    downPos = down.position,
                                    mask = working,
                                    frame = activeFrame,
                                    hitRadiusPx = hitRadiusPx
                                )
                                var handle = hit.first
                                var activeVertexIdx = hit.second

                                if (handle == MaskHandleKind.CUSTOM_MIDPOINT &&
                                    working.customPoints.size < LayerMask.MAX_CUSTOM_POINTS
                                ) {
                                    val insertAfter = activeVertexIdx
                                    val pts = working.customPoints
                                    val a = pts[insertAfter]
                                    val b = pts[(insertAfter + 1) % pts.size]
                                    val newPt = MaskPoint(
                                        xNorm = (a.xNorm + b.xNorm) * 0.5f,
                                        yNorm = (a.yNorm + b.yNorm) * 0.5f
                                    )
                                    val updatedPts = pts.toMutableList().apply {
                                        add(insertAfter + 1, newPt)
                                    }
                                    activeVertexIdx = insertAfter + 1
                                    curOnSelectCustom(activeVertexIdx)
                                    working = working.copy(customPoints = updatedPts)
                                    curOnPreview(working)
                                    handle = MaskHandleKind.CUSTOM_VERTEX
                                } else if (handle == MaskHandleKind.CUSTOM_VERTEX) {
                                    curOnSelectCustom(activeVertexIdx)
                                }

                                down.consume()
                                var didModify = handle == MaskHandleKind.CUSTOM_VERTEX &&
                                    working.customPoints.size != curMask.customPoints.size
                                var prevSnappedX = false
                                var prevSnappedY = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        snapCenterX = false
                                        snapCenterY = false
                                        if (didModify) {
                                            curOnCommit()
                                        }
                                        break
                                    }

                                    if (pressed.size >= 2) {
                                        // Multi-touch pinch + rotate + pan works seamlessly on any shape
                                        val pan = event.calculatePan()
                                        val zoom = event.calculateZoom()
                                        val rot = event.calculateRotation()
                                        if (pan != Offset.Zero || abs(zoom - 1f) > 0.002f || abs(rot) > 0.1f) {
                                            didModify = true
                                            working = applyMultiTouchToMask(
                                                mask = working,
                                                frame = activeFrame,
                                                panCanvas = pan,
                                                zoom = zoom,
                                                rotDeltaDeg = rot
                                            )
                                            curOnPreview(working)
                                        }
                                        pressed.forEach { it.consume() }
                                        continue
                                    }

                                    val ptr = pressed.first()
                                    val delta = ptr.position - ptr.previousPosition
                                    if (delta == Offset.Zero) continue
                                    didModify = true

                                    val ptrUv = activeFrame.canvasToUv(ptr.position)
                                    val ptrLocal = activeFrame.uvToLocal(working, ptrUv.x, ptrUv.y)

                                    when (handle) {
                                        MaskHandleKind.BODY_MOVE_OR_PINCH,
                                        MaskHandleKind.CENTER_MOVE -> {
                                            val prevUv = activeFrame.canvasToUv(ptr.previousPosition)
                                            val du = ptrUv.x - prevUv.x
                                            val dv = ptrUv.y - prevUv.y
                                            if (working.shape == MaskShape.CUSTOM) {
                                                val moved = working.customPoints.map { pt ->
                                                    MaskPoint(
                                                        xNorm = (pt.xNorm + du).coerceIn(0.02f, 0.98f),
                                                        yNorm = (pt.yNorm + dv).coerceIn(0.02f, 0.98f)
                                                    )
                                                }
                                                working = working.copy(customPoints = moved)
                                            } else {
                                                var nx = (working.positionXNorm + du).coerceIn(0.02f, 0.98f)
                                                var ny = (working.positionYNorm + dv).coerceIn(0.02f, 0.98f)
                                                val sx = abs(nx - 0.5f) < snapThresholdUv
                                                val sy = abs(ny - 0.5f) < snapThresholdUv
                                                if (sx) nx = 0.5f
                                                if (sy) ny = 0.5f
                                                if ((sx && !prevSnappedX) || (sy && !prevSnappedY)) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                prevSnappedX = sx
                                                prevSnappedY = sy
                                                snapCenterX = sx
                                                snapCenterY = sy
                                                working = working.copy(positionXNorm = nx, positionYNorm = ny)
                                            }
                                        }
                                        MaskHandleKind.FEATHER -> {
                                            val featherVal = computeFeatherFromDrag(working, activeFrame, ptrUv, ptrLocal)
                                            working = working.copy(feather = featherVal.coerceIn(0f, 0.45f))
                                        }
                                        MaskHandleKind.ROTATE -> {
                                            val centerCanvas = activeFrame.uvToCanvas(
                                                working.positionXNorm,
                                                working.positionYNorm
                                            )
                                            val prevAng = atan2(
                                                ptr.previousPosition.y - centerCanvas.y,
                                                ptr.previousPosition.x - centerCanvas.x
                                            )
                                            val curAng = atan2(
                                                ptr.position.y - centerCanvas.y,
                                                ptr.position.x - centerCanvas.x
                                            )
                                            val deltaDeg = ((curAng - prevAng) * (180.0 / PI)).toFloat()
                                            working = working.copy(
                                                rotationDeg = normalizeMaskAngle(working.rotationDeg + deltaDeg)
                                            )
                                        }
                                        MaskHandleKind.SCALE_UNIFORM -> {
                                            val dist = hypot(ptrLocal.x, ptrLocal.y)
                                            val baseDist = when (working.shape) {
                                                MaskShape.RECTANGLE -> hypot(0.35f * working.scaleX, 0.25f * working.scaleY)
                                                else -> 0.35f
                                            }.coerceAtLeast(0.1f)
                                            working = working.copy(
                                                scale = (dist / baseDist).coerceIn(0.15f, 2.5f)
                                            )
                                        }
                                        MaskHandleKind.SCALE_X -> {
                                            val baseX = 0.35f * working.scale.coerceAtLeast(0.1f)
                                            working = working.copy(
                                                scaleX = (abs(ptrLocal.x) / baseX).coerceIn(0.2f, 2.5f)
                                            )
                                        }
                                        MaskHandleKind.SCALE_Y -> {
                                            val baseY = when (working.shape) {
                                                MaskShape.RECTANGLE -> 0.25f
                                                else -> 0.35f
                                            } * working.scale.coerceAtLeast(0.1f)
                                            working = working.copy(
                                                scaleY = (abs(ptrLocal.y) / baseY).coerceIn(0.2f, 2.5f)
                                            )
                                        }
                                        MaskHandleKind.MIRROR_WIDTH -> {
                                            val baseGap = 0.22f * working.scaleY.coerceAtLeast(0.1f)
                                            working = working.copy(
                                                scale = (abs(ptrLocal.y) / baseGap).coerceIn(0.15f, 2.5f)
                                            )
                                        }
                                        MaskHandleKind.CORNER_RADIUS -> {
                                            val hx = 0.35f * working.scale * working.scaleX
                                            val hy = 0.25f * working.scale * working.scaleY
                                            val inset = maxOf(hx - abs(ptrLocal.x), hy - abs(ptrLocal.y))
                                            val maxInset = min(hx, hy).coerceAtLeast(0.05f)
                                            working = working.copy(
                                                cornerRadius = (inset / maxInset * 0.5f).coerceIn(0f, 0.5f)
                                            )
                                        }
                                        MaskHandleKind.CUSTOM_VERTEX -> {
                                            if (activeVertexIdx in working.customPoints.indices) {
                                                val updated = working.customPoints.mapIndexed { idx, pt ->
                                                    if (idx == activeVertexIdx) {
                                                        MaskPoint(
                                                            xNorm = ptrUv.x.coerceIn(0.02f, 0.98f),
                                                            yNorm = ptrUv.y.coerceIn(0.02f, 0.98f)
                                                        )
                                                    } else {
                                                        pt
                                                    }
                                                }
                                                working = working.copy(customPoints = updated)
                                            }
                                        }
                                        MaskHandleKind.CUSTOM_MIDPOINT,
                                        MaskHandleKind.NONE -> Unit
                                    }

                                    curOnPreview(working)
                                    pressed.forEach { it.consume() }
                                }
                            }
                        }
                    }
                }
            )
    ) {
        if (evaluatedMask.shape != MaskShape.NONE && frame != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawMaskGuideOverlay(
                    mask = evaluatedMask,
                    frame = frame,
                    selectedCustomPointIndex = selectedCustomPointIndex,
                    snapCenterX = snapCenterX,
                    snapCenterY = snapCenterY,
                    snapColor = colors.accentPurple
                )
            }
        }
    }
}

private fun computeMaskLayerFrame(
    viewportSize: IntSize,
    isOverlayTarget: Boolean,
    transform: EvaluatedTransform
): MaskLayerFrame? {
    if (viewportSize.width <= 0 || viewportSize.height <= 0) return null
    val vw = viewportSize.width.toFloat()
    val vh = viewportSize.height.toFloat()
    return if (isOverlayTarget) {
        val boxW = vw * transform.scale
        val boxH = boxW * (16f / 9f)
        MaskLayerFrame(
            centerX = transform.offsetXNorm * vw,
            centerY = transform.offsetYNorm * vh,
            width = boxW,
            height = boxH,
            rotationDeg = transform.rotationDeg
        )
    } else {
        MaskLayerFrame(
            centerX = transform.offsetXNorm * vw,
            centerY = transform.offsetYNorm * vh,
            width = vw * transform.scale,
            height = vh * transform.scale,
            rotationDeg = transform.rotationDeg
        )
    }
}

private fun featherHandleLocalPos(mask: LayerMask, frame: MaskLayerFrame): Offset {
    val featherDist = mask.feather.coerceIn(0f, 0.45f)
    val sc = mask.scale.coerceIn(0.1f, 3.0f)
    val sy = mask.scaleY.coerceIn(0.1f, 3.0f)
    return when (mask.shape) {
        MaskShape.LINEAR -> Offset(0f, maxOf(featherDist, 0.08f))
        MaskShape.MIRROR -> Offset(0f, 0.22f * sc * sy + maxOf(featherDist, 0.06f))
        MaskShape.RECTANGLE -> Offset(0f, -0.25f * sc * sy - maxOf(featherDist, 0.06f))
        MaskShape.CUSTOM -> Offset(0f, 0f)
        else -> Offset(0f, -0.35f * sc * sy - maxOf(featherDist, 0.06f))
    }
}

private fun featherHandleCanvasPos(mask: LayerMask, frame: MaskLayerFrame): Offset {
    if (mask.shape == MaskShape.CUSTOM) {
        val pts = mask.customPoints
        if (pts.isEmpty()) return frame.uvToCanvas(0.5f, 0.15f)
        val cx = pts.map { it.xNorm }.average().toFloat()
        val minY = pts.minOf { it.yNorm }
        return frame.uvToCanvas(cx, (minY - maxOf(mask.feather * 0.5f, 0.05f)).coerceAtLeast(0.04f))
    }
    val local = featherHandleLocalPos(mask, frame)
    return frame.localToCanvas(mask, local.x, local.y)
}

private fun computeFeatherFromDrag(
    mask: LayerMask,
    frame: MaskLayerFrame,
    ptrUv: Offset,
    ptrLocal: Offset
): Float {
    val sc = mask.scale.coerceIn(0.1f, 3.0f)
    val sy = mask.scaleY.coerceIn(0.1f, 3.0f)
    return when (mask.shape) {
        MaskShape.LINEAR -> ptrLocal.y.coerceIn(0f, 0.45f)
        MaskShape.MIRROR -> (ptrLocal.y - 0.22f * sc * sy).coerceIn(0f, 0.45f)
        MaskShape.RECTANGLE -> (-ptrLocal.y - 0.25f * sc * sy).coerceIn(0f, 0.45f)
        MaskShape.CUSTOM -> {
            val minY = mask.customPoints.minOfOrNull { it.yNorm } ?: 0.25f
            ((minY - ptrUv.y) * 2f).coerceIn(0f, 0.45f)
        }
        else -> (-ptrLocal.y - 0.35f * sc * sy).coerceIn(0f, 0.45f)
    }
}

private fun hitTestMaskHandles(
    downPos: Offset,
    mask: LayerMask,
    frame: MaskLayerFrame,
    hitRadiusPx: Float
): Pair<MaskHandleKind, Int> {
    fun near(target: Offset): Boolean = hypot(downPos.x - target.x, downPos.y - target.y) <= hitRadiusPx

    if (mask.shape == MaskShape.CUSTOM) {
        mask.customPoints.forEachIndexed { idx, pt ->
            if (near(frame.uvToCanvas(pt.xNorm, pt.yNorm))) {
                return MaskHandleKind.CUSTOM_VERTEX to idx
            }
        }
        if (mask.customPoints.size < LayerMask.MAX_CUSTOM_POINTS) {
            mask.customPoints.forEachIndexed { idx, pt ->
                val next = mask.customPoints[(idx + 1) % mask.customPoints.size]
                val mid = frame.uvToCanvas((pt.xNorm + next.xNorm) * 0.5f, (pt.yNorm + next.yNorm) * 0.5f)
                if (near(mid)) {
                    return MaskHandleKind.CUSTOM_MIDPOINT to idx
                }
            }
        }
        if (near(featherHandleCanvasPos(mask, frame))) {
            return MaskHandleKind.FEATHER to -1
        }
        return MaskHandleKind.BODY_MOVE_OR_PINCH to -1
    }

    val sc = mask.scale.coerceIn(0.1f, 3.0f)
    val sx = mask.scaleX.coerceIn(0.1f, 3.0f)
    val sy = mask.scaleY.coerceIn(0.1f, 3.0f)

    if (near(featherHandleCanvasPos(mask, frame))) {
        return MaskHandleKind.FEATHER to -1
    }

    val rotHandle = when (mask.shape) {
        MaskShape.LINEAR, MaskShape.MIRROR -> frame.localToCanvas(mask, 0.30f, 0f)
        else -> frame.localToCanvas(mask, 0f, 0.35f * sc * sy + 0.12f)
    }
    if (near(rotHandle)) {
        return MaskHandleKind.ROTATE to -1
    }

    if (near(frame.localToCanvas(mask, 0f, 0f))) {
        return MaskHandleKind.CENTER_MOVE to -1
    }

    when (mask.shape) {
        MaskShape.MIRROR -> {
            val gap = 0.22f * sc * sy
            if (near(frame.localToCanvas(mask, 0f, -gap))) {
                return MaskHandleKind.MIRROR_WIDTH to -1
            }
        }
        MaskShape.RECTANGLE -> {
            val hx = 0.35f * sc * sx
            val hy = 0.25f * sc * sy
            val crOffset = mask.cornerRadius.coerceIn(0f, 0.5f) * min(hx, hy) * 1.4f + 0.04f
            if (near(frame.localToCanvas(mask, -hx + crOffset, -hy + crOffset))) {
                return MaskHandleKind.CORNER_RADIUS to -1
            }
            val corners = listOf(
                frame.localToCanvas(mask, hx, hy),
                frame.localToCanvas(mask, -hx, hy),
                frame.localToCanvas(mask, hx, -hy),
                frame.localToCanvas(mask, -hx, -hy)
            )
            if (corners.any(::near)) return MaskHandleKind.SCALE_UNIFORM to -1
            if (near(frame.localToCanvas(mask, hx, 0f)) || near(frame.localToCanvas(mask, -hx, 0f))) {
                return MaskHandleKind.SCALE_X to -1
            }
            if (near(frame.localToCanvas(mask, 0f, hy)) || near(frame.localToCanvas(mask, 0f, -hy))) {
                return MaskHandleKind.SCALE_Y to -1
            }
        }
        MaskShape.CIRCLE, MaskShape.DIAMOND, MaskShape.STAR, MaskShape.HEART, MaskShape.TRIANGLE -> {
            val hx = 0.35f * sc * sx
            val hy = 0.35f * sc * sy
            if (near(frame.localToCanvas(mask, hx, 0f)) || near(frame.localToCanvas(mask, -hx, 0f))) {
                return MaskHandleKind.SCALE_X to -1
            }
            if (near(frame.localToCanvas(mask, 0f, hy)) || near(frame.localToCanvas(mask, 0f, -hy))) {
                return MaskHandleKind.SCALE_Y to -1
            }
            val diag = frame.localToCanvas(mask, hx * 0.707f, -hy * 0.707f)
            if (near(diag)) return MaskHandleKind.SCALE_UNIFORM to -1
        }
        else -> Unit
    }

    return MaskHandleKind.BODY_MOVE_OR_PINCH to -1
}

private fun applyMultiTouchToMask(
    mask: LayerMask,
    frame: MaskLayerFrame,
    panCanvas: Offset,
    zoom: Float,
    rotDeltaDeg: Float
): LayerMask {
    val du = panCanvas.x / frame.width.coerceAtLeast(1f)
    val dv = panCanvas.y / frame.height.coerceAtLeast(1f)
    if (mask.shape == MaskShape.CUSTOM && mask.customPoints.size >= 3) {
        val oldCx = mask.customPoints.map { it.xNorm }.average().toFloat()
        val oldCy = mask.customPoints.map { it.yNorm }.average().toFloat()
        val cx = oldCx + du
        val cy = oldCy + dv
        val rad = rotDeltaDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val nextPts = mask.customPoints.map { pt ->
            val sx = (pt.xNorm - oldCx) * frame.ax * zoom
            val sy = (pt.yNorm - oldCy) * frame.ay * zoom
            val rx = sx * c - sy * s
            val ry = sx * s + sy * c
            MaskPoint(
                xNorm = (cx + rx / frame.ax).coerceIn(0.02f, 0.98f),
                yNorm = (cy + ry / frame.ay).coerceIn(0.02f, 0.98f)
            )
        }
        return mask.copy(customPoints = nextPts)
    }
    return mask.copy(
        positionXNorm = (mask.positionXNorm + du).coerceIn(0.02f, 0.98f),
        positionYNorm = (mask.positionYNorm + dv).coerceIn(0.02f, 0.98f),
        scale = (mask.scale * zoom).coerceIn(0.15f, 2.5f),
        rotationDeg = normalizeMaskAngle(mask.rotationDeg + rotDeltaDeg)
    )
}

private fun DrawScope.drawMaskGuideOverlay(
    mask: LayerMask,
    frame: MaskLayerFrame,
    selectedCustomPointIndex: Int,
    snapCenterX: Boolean,
    snapCenterY: Boolean,
    snapColor: Color
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
    // Layer frame dashed border (matches reference screenshots)
    val tl = frame.uvToCanvas(0f, 0f)
    val tr = frame.uvToCanvas(1f, 0f)
    val br = frame.uvToCanvas(1f, 1f)
    val bl = frame.uvToCanvas(0f, 1f)
    val framePath = Path().apply {
        moveTo(tl.x, tl.y)
        lineTo(tr.x, tr.y)
        lineTo(br.x, br.y)
        lineTo(bl.x, bl.y)
        close()
    }
    drawPath(framePath, color = Color.White.copy(alpha = 0.8f), style = Stroke(1.2.dp.toPx(), pathEffect = dash))

    // Magnetic center snap guidelines
    if (snapCenterX) {
        val top = frame.uvToCanvas(0.5f, 0f)
        val bot = frame.uvToCanvas(0.5f, 1f)
        drawLine(snapColor, top, bot, strokeWidth = 1.5.dp.toPx())
    }
    if (snapCenterY) {
        val left = frame.uvToCanvas(0f, 0.5f)
        val right = frame.uvToCanvas(1f, 0.5f)
        drawLine(snapColor, left, right, strokeWidth = 1.5.dp.toPx())
    }

    val strokePx = 2.dp.toPx()
    val sc = mask.scale.coerceIn(0.1f, 3.0f)
    val sx = mask.scaleX.coerceIn(0.1f, 3.0f)
    val sy = mask.scaleY.coerceIn(0.1f, 3.0f)

    when (mask.shape) {
        MaskShape.NONE -> Unit
        MaskShape.LINEAR -> {
            val a = frame.localToCanvas(mask, -2.0f, 0f)
            val b = frame.localToCanvas(mask, 2.0f, 0f)
            drawLine(MaskGuideYellow, a, b, strokeWidth = strokePx, cap = StrokeCap.Round)
            drawCenterHandle(frame.localToCanvas(mask, 0f, 0f))
            drawRotateHandle(frame.localToCanvas(mask, 0.30f, 0f))
            drawFeatherHandle(featherHandleCanvasPos(mask, frame))
        }
        MaskShape.MIRROR -> {
            val gap = 0.22f * sc * sy
            val t1 = frame.localToCanvas(mask, -2.0f, -gap)
            val t2 = frame.localToCanvas(mask, 2.0f, -gap)
            val b1 = frame.localToCanvas(mask, -2.0f, gap)
            val b2 = frame.localToCanvas(mask, 2.0f, gap)
            drawLine(MaskGuideYellow, t1, t2, strokeWidth = strokePx)
            drawLine(MaskGuideYellow, b1, b2, strokeWidth = strokePx)
            drawCenterHandle(frame.localToCanvas(mask, 0f, 0f))
            drawSmallHandle(frame.localToCanvas(mask, 0f, -gap))
            drawRotateHandle(frame.localToCanvas(mask, 0.30f, 0f))
            drawFeatherHandle(featherHandleCanvasPos(mask, frame))
        }
        MaskShape.CIRCLE -> {
            val rx = 0.35f * sc * sx
            val ry = 0.35f * sc * sy
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val ang = (i.toDouble() / steps) * 2.0 * PI
                val pt = frame.localToCanvas(mask, rx * cos(ang).toFloat(), ry * sin(ang).toFloat())
                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            path.close()
            drawPath(path, MaskGuideYellow, style = Stroke(strokePx))
            drawCenterHandle(frame.localToCanvas(mask, 0f, 0f))
            drawSmallHandle(frame.localToCanvas(mask, rx, 0f))
            drawSmallHandle(frame.localToCanvas(mask, 0f, ry))
            drawSmallHandle(frame.localToCanvas(mask, rx * 0.707f, -ry * 0.707f))
            drawRotateHandle(frame.localToCanvas(mask, 0f, ry + 0.12f))
            drawFeatherHandle(featherHandleCanvasPos(mask, frame))
        }
        MaskShape.RECTANGLE -> {
            val hx = 0.35f * sc * sx
            val hy = 0.25f * sc * sy
            val cr = mask.cornerRadius.coerceIn(0f, 0.5f) * min(hx, hy) * 2f
            val path = buildRoundedRectPath(mask, frame, hx, hy, cr)
            drawPath(path, MaskGuideYellow, style = Stroke(strokePx, join = StrokeJoin.Round))
            drawCenterHandle(frame.localToCanvas(mask, 0f, 0f))
            drawSmallHandle(frame.localToCanvas(mask, -hx, -hy))
            drawSmallHandle(frame.localToCanvas(mask, hx, -hy))
            drawSmallHandle(frame.localToCanvas(mask, hx, hy))
            drawSmallHandle(frame.localToCanvas(mask, -hx, hy))
            drawSmallHandle(frame.localToCanvas(mask, hx, 0f))
            drawSmallHandle(frame.localToCanvas(mask, 0f, hy))
            // Corner radius handle inside top-left
            val crOffset = mask.cornerRadius.coerceIn(0f, 0.5f) * min(hx, hy) * 1.4f + 0.04f
            drawCornerRadiusHandle(frame.localToCanvas(mask, -hx + crOffset, -hy + crOffset))
            drawRotateHandle(frame.localToCanvas(mask, 0f, hy + 0.12f))
            drawFeatherHandle(featherHandleCanvasPos(mask, frame))
        }
        MaskShape.DIAMOND -> {
            val hx = 0.35f * sc * sx
            val hy = 0.35f * sc * sy
            val pts = listOf(
                frame.localToCanvas(mask, 0f, -hy),
                frame.localToCanvas(mask, hx, 0f),
                frame.localToCanvas(mask, 0f, hy),
                frame.localToCanvas(mask, -hx, 0f)
            )
            drawPolygonPath(pts, strokePx)
            drawShapeCommonHandles(mask, frame, hx, hy)
        }
        MaskShape.TRIANGLE -> {
            val r = 0.35f * sc
            val k = 1.7320508f
            val pts = listOf(
                frame.localToCanvas(mask, 0f, (-2f * r / k) * sy),
                frame.localToCanvas(mask, r * sx, (r / k) * sy),
                frame.localToCanvas(mask, -r * sx, (r / k) * sy)
            )
            drawPolygonPath(pts, strokePx)
            drawShapeCommonHandles(mask, frame, 0.35f * sc * sx, 0.35f * sc * sy)
        }
        MaskShape.STAR -> {
            val outerR = 0.38f * sc
            val innerR = 0.38f * 0.45f * sc
            val pts = (0 until 10).map { i ->
                val rad = if (i % 2 == 0) outerR else innerR
                val ang = -PI / 2.0 + i * (PI / 5.0)
                frame.localToCanvas(
                    mask,
                    (rad * cos(ang)).toFloat() * sx,
                    (rad * sin(ang)).toFloat() * sy
                )
            }
            drawPolygonPath(pts, strokePx)
            drawShapeCommonHandles(mask, frame, 0.35f * sc * sx, 0.35f * sc * sy)
        }
        MaskShape.HEART -> {
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val t = (i.toDouble() / steps) * 2.0 * PI
                val x = 16.0 * sin(t) * sin(t) * sin(t)
                val y = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t))
                val lx = (x / 46.0).toFloat() * sc * sx
                val ly = (y / 46.0).toFloat() * sc * sy
                val pt = frame.localToCanvas(mask, lx, ly)
                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            path.close()
            drawPath(path, MaskGuideYellow, style = Stroke(strokePx, join = StrokeJoin.Round))
            drawShapeCommonHandles(mask, frame, 0.35f * sc * sx, 0.35f * sc * sy)
        }
        MaskShape.CUSTOM -> {
            val pts = mask.customPoints.map { frame.uvToCanvas(it.xNorm, it.yNorm) }
            if (pts.size >= 3) {
                drawPolygonPath(pts, strokePx)
                if (mask.customPoints.size < LayerMask.MAX_CUSTOM_POINTS) {
                    pts.forEachIndexed { idx, a ->
                        val b = pts[(idx + 1) % pts.size]
                        val mid = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
                        drawCircle(Color(0xFF1C1C1E), radius = 6.dp.toPx(), center = mid)
                        drawCircle(MaskGuideYellow.copy(alpha = 0.85f), radius = 6.dp.toPx(), center = mid, style = Stroke(1.3.dp.toPx()))
                        val arm = 2.8.dp.toPx()
                        drawLine(Color.White, mid - Offset(arm, 0f), mid + Offset(arm, 0f), strokeWidth = 1.4.dp.toPx())
                        drawLine(Color.White, mid - Offset(0f, arm), mid + Offset(0f, arm), strokeWidth = 1.4.dp.toPx())
                    }
                }
                pts.forEachIndexed { idx, pt ->
                    val isSel = idx == selectedCustomPointIndex
                    drawCircle(
                        color = if (isSel) MaskGuideYellow else Color.White,
                        radius = if (isSel) 8.dp.toPx() else 6.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = Color(0xFF111111),
                        radius = if (isSel) 8.dp.toPx() else 6.5.dp.toPx(),
                        center = pt,
                        style = Stroke(1.5.dp.toPx())
                    )
                }
                drawFeatherHandle(featherHandleCanvasPos(mask, frame))
            }
        }
    }
}

private fun DrawScope.drawPolygonPath(pts: List<Offset>, strokePx: Float) {
    if (pts.isEmpty()) return
    val path = Path().apply {
        moveTo(pts.first().x, pts.first().y)
        for (i in 1 until pts.size) {
            lineTo(pts[i].x, pts[i].y)
        }
        close()
    }
    drawPath(path, MaskGuideYellow, style = Stroke(strokePx, join = StrokeJoin.Round))
}

private fun DrawScope.drawShapeCommonHandles(
    mask: LayerMask,
    frame: MaskLayerFrame,
    hx: Float,
    hy: Float
) {
    drawCenterHandle(frame.localToCanvas(mask, 0f, 0f))
    drawSmallHandle(frame.localToCanvas(mask, hx, 0f))
    drawSmallHandle(frame.localToCanvas(mask, 0f, hy))
    drawSmallHandle(frame.localToCanvas(mask, hx * 0.707f, -hy * 0.707f))
    drawRotateHandle(frame.localToCanvas(mask, 0f, hy + 0.12f))
    drawFeatherHandle(featherHandleCanvasPos(mask, frame))
}

private fun buildRoundedRectPath(
    mask: LayerMask,
    frame: MaskLayerFrame,
    hx: Float,
    hy: Float,
    cr: Float
): Path {
    val path = Path()
    val r = cr.coerceIn(0f, min(hx, hy))
    if (r <= 0.002f) {
        val corners = listOf(
            frame.localToCanvas(mask, -hx, -hy),
            frame.localToCanvas(mask, hx, -hy),
            frame.localToCanvas(mask, hx, hy),
            frame.localToCanvas(mask, -hx, hy)
        )
        path.moveTo(corners[0].x, corners[0].y)
        corners.drop(1).forEach { path.lineTo(it.x, it.y) }
        path.close()
        return path
    }
    val centers = listOf(
        Offset(hx - r, -hy + r) to (-PI / 2.0 to 0.0),
        Offset(hx - r, hy - r) to (0.0 to PI / 2.0),
        Offset(-hx + r, hy - r) to (PI / 2.0 to PI),
        Offset(-hx + r, -hy + r) to (PI to 3.0 * PI / 2.0)
    )
    var started = false
    centers.forEach { (c, angles) ->
        val (a0, a1) = angles
        val steps = 8
        for (i in 0..steps) {
            val a = a0 + (a1 - a0) * (i.toDouble() / steps)
            val pt = frame.localToCanvas(mask, c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
            if (!started) {
                path.moveTo(pt.x, pt.y)
                started = true
            } else {
                path.lineTo(pt.x, pt.y)
            }
        }
    }
    path.close()
    return path
}

private fun DrawScope.drawCenterHandle(center: Offset) {
    val r = 9.dp.toPx()
    drawCircle(Color(0xFF141414), radius = r, center = center)
    drawCircle(MaskGuideYellow, radius = r, center = center, style = Stroke(2.4.dp.toPx()))
}

private fun DrawScope.drawSmallHandle(center: Offset) {
    val r = 6.dp.toPx()
    drawCircle(Color.White, radius = r, center = center)
    drawCircle(MaskGuideYellow, radius = r, center = center, style = Stroke(1.6.dp.toPx()))
}

private fun DrawScope.drawCornerRadiusHandle(center: Offset) {
    val r = 5.5.dp.toPx()
    drawCircle(MaskGuideYellow, radius = r, center = center)
    drawCircle(Color(0xFF111111), radius = 2.dp.toPx(), center = center)
}

private fun DrawScope.drawRotateHandle(center: Offset) {
    val r = 8.dp.toPx()
    drawCircle(Color(0xFF1C1C1E), radius = r, center = center)
    drawCircle(MaskGuideYellow, radius = r, center = center, style = Stroke(1.6.dp.toPx()))
    drawArc(
        color = Color.White,
        startAngle = -45f,
        sweepAngle = 250f,
        useCenter = false,
        topLeft = center - Offset(4.dp.toPx(), 4.dp.toPx()),
        size = androidx.compose.ui.geometry.Size(8.dp.toPx(), 8.dp.toPx()),
        style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawFeatherHandle(center: Offset) {
    val r = 10.dp.toPx()
    drawCircle(Color.White, radius = r, center = center)
    drawCircle(Color(0xFF222222), radius = r, center = center, style = Stroke(1.2.dp.toPx()))
    // Up-down feather indicator inside white circle (matches screenshot 2)
    val half = 4.dp.toPx()
    val arrow = 2.5.dp.toPx()
    val dark = Color(0xFF181818)
    drawLine(dark, center - Offset(0f, half), center + Offset(0f, half), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    drawLine(dark, center - Offset(0f, half), center + Offset(-arrow, -half + arrow), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(dark, center - Offset(0f, half), center + Offset(arrow, -half + arrow), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(dark, center + Offset(0f, half), center + Offset(-arrow, half - arrow), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(dark, center + Offset(0f, half), center + Offset(arrow, half - arrow), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
}

private fun normalizeMaskAngle(deg: Float): Float {
    var result = deg % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
