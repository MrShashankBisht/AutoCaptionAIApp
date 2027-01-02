package com.vakedit.feature.editor.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Sticker
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.VolumeX
import com.vakedit.core.designsystem.adaptive.vakeditHorizontalResizePointerIcon
import com.vakedit.core.designsystem.component.VakEditContextMenu
import com.vakedit.core.designsystem.component.VakEditContextMenuAction
import com.vakedit.core.designsystem.component.vakeditSecondaryClick
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.LayerKeyframe
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.editor.util.toImageBitmapOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object TimelineDefaults {
    const val MIN_PIXELS_PER_MS = 0.015f
    const val MAX_PIXELS_PER_MS = 0.80f
    const val DEFAULT_PIXELS_PER_MS = 0.09f
}

/**
 * Interactive multi-track video timeline matching Figma Frame 6.
 *
 * Features:
 * - Center-fixed `2.dp` white playhead line with frame-accurate horizontal scrubbing.
 * - Two-finger pinch-to-zoom scaling [pixelsPerMs] anchored around [positionMs].
 * - Synchronized `T` text overlay pills above the video filmstrip track.
 * - Async filmstrip thumbnail slots per [VideoClip], `⇄` clip boundary badges, `+` add slot,
 *   and draggable left/right trim handles with haptic tick hooks.
 * - Audio & SFX waveform bar track beneath the video track.
 */
@Composable
fun TimelineCanvas(
    project: VideoProject,
    positionMs: Long,
    pixelsPerMs: Float,
    onPixelsPerMsChange: (Float) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrubFinished: () -> Unit = {},
    selectedClipId: String? = null,
    selectedOverlayId: String? = null,
    selectedTextLayerId: String? = null,
    selectedStickerLayerId: String? = null,
    selectedAudioClipId: String? = null,
    onSelectClip: (String?) -> Unit = {},
    onSelectOverlay: (String?) -> Unit = {},
    onSelectTextLayer: (String?) -> Unit = {},
    onSelectStickerLayer: (String?) -> Unit = {},
    onSelectAudioClip: (String?) -> Unit = {},
    onTrimClipPreview: (clipId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit = { _, _, _ -> },
    onTrimClipCommit: (clipId: String) -> Unit = {},
    onTrimOverlayPreview: ((overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit)? = null,
    onTrimOverlayCommit: ((overlayId: String) -> Unit)? = null,
    onTrimTextLayerPreview: ((layerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimTextLayerCommit: ((layerId: String) -> Unit)? = null,
    onTrimStickerLayerPreview: ((stickerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimStickerLayerCommit: ((stickerId: String) -> Unit)? = null,
    onTrimAudioPreview: ((audioId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimAudioCommit: ((audioId: String) -> Unit)? = null,
    onMoveClip: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    onMoveOverlayPreview: ((overlayId: String, newTimelineStartMs: Long, laneDirection: Int) -> Unit)? = null,
    onMoveOverlayCommit: ((overlayId: String) -> Unit)? = null,
    onMoveTextLayerPreview: ((layerId: String, newStartMs: Long, laneDirection: Int) -> Unit)? = null,
    onMoveTextLayerCommit: ((layerId: String) -> Unit)? = null,
    onMoveStickerLayerPreview: ((stickerId: String, newStartMs: Long, laneDirection: Int) -> Unit)? = null,
    onMoveStickerLayerCommit: ((stickerId: String) -> Unit)? = null,
    onMoveAudioPreview: ((audioId: String, newStartMs: Long, laneDirection: Int) -> Unit)? = null,
    onMoveAudioCommit: ((audioId: String) -> Unit)? = null,
    onAddClipClick: (() -> Unit)? = null,
    onAddOverlayClick: (() -> Unit)? = null,
    onAddTextClick: (() -> Unit)? = null,
    onAddStickerClick: (() -> Unit)? = null,
    onAddAudioClick: (() -> Unit)? = null,
    onTransitionClick: ((leftClipId: String, rightClipId: String) -> Unit)? = null,
    onHapticTick: (() -> Unit)? = null,
    onContextSplit: (() -> Unit)? = null,
    onContextDuplicate: (() -> Unit)? = null,
    onContextResetSpeed: (() -> Unit)? = null,
    onContextToggleLock: (() -> Unit)? = null,
    onContextDelete: (() -> Unit)? = null,
    isSelectedLocked: Boolean = false,
    canDeleteSelected: Boolean = true,
    showHorizontalScrollbar: Boolean = false,
    frameExtractor: FrameExtractorPort? = null,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val density = LocalDensity.current

    val clipLayouts = remember(project.clips, speedCurveEvaluator) {
        var cursorMs = 0L
        project.clips.map { clip ->
            val effectiveDuration = speedCurveEvaluator.calculateEffectiveDurationMs(clip)
            val layout = TimelineClipLayout(
                clip = clip,
                startMs = cursorMs,
                effectiveDurationMs = effectiveDuration
            )
            cursorMs += effectiveDuration
            layout
        }
    }
    val totalDurationMs = remember(clipLayouts) {
        clipLayouts.lastOrNull()?.let { it.startMs + it.effectiveDurationMs } ?: 0L
    }
    val maxTrackContentEndMs = remember(
        totalDurationMs,
        project.textLayers,
        project.stickerLayers,
        project.videoOverlays,
        project.audioClips,
        speedCurveEvaluator
    ) {
        maxOf(
            totalDurationMs,
            project.textLayers.maxOfOrNull { it.endMs } ?: 0L,
            project.stickerLayers.maxOfOrNull { it.endMs } ?: 0L,
            project.videoOverlays.maxOfOrNull {
                it.timelineStartMs + speedCurveEvaluator.calculateEffectiveDurationMs(it)
            } ?: 0L,
            project.audioClips.maxOfOrNull { it.endMs } ?: 0L
        )
    }
    val snapTargetsMs = remember(clipLayouts, positionMs) {
        buildList {
            add(0L)
            add(positionMs)
            clipLayouts.forEach { layout ->
                add(layout.startMs)
                add(layout.startMs + layout.effectiveDurationMs)
            }
        }
    }
    val snapThresholdMs = remember(pixelsPerMs, density) {
        (with(density) { 8.dp.toPx() } / pixelsPerMs.coerceAtLeast(0.005f)).roundToLong()
    }

    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentTotalDurationMs by rememberUpdatedState(totalDurationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnPixelsPerMsChange by rememberUpdatedState(onPixelsPerMsChange)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)

    val centerOffsetPx = (viewportWidthPx / 2f) - (positionMs * pixelsPerMs)
    val minTrackWidthPx = ((maxTrackContentEndMs * pixelsPerMs) + with(density) { 180.dp.toPx() })
        .roundToInt()
        .coerceAtLeast(viewportWidthPx.roundToInt())
    var contextMenuExpanded by remember { mutableStateOf(false) }
    val hasContextMenu = onContextSplit != null || onContextDuplicate != null ||
        onContextResetSpeed != null || onContextToggleLock != null || onContextDelete != null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .clipToBounds()
            .onSizeChanged { viewportWidthPx = it.width.toFloat() }
            .then(
                if (hasContextMenu) {
                    Modifier.vakeditSecondaryClick { contextMenuExpanded = true }
                } else {
                    Modifier
                }
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitFirstDown(requireUnconsumed = false)
                        var isScrubbing = false
                        var isPinching = false
                        var accumulatedPanX = 0f
                        var workingPositionMs = currentPositionMs.toFloat()

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                if (isScrubbing) {
                                    currentOnScrubFinished()
                                }
                                break
                            }

                            if (pressed.any { it.isConsumed }) {
                                continue
                            }

                            if (pressed.size >= 2) {
                                isPinching = true
                                val zoom = event.calculateZoom()
                                if (abs(zoom - 1f) > 0.001f) {
                                    val nextScale = (currentPixelsPerMs * zoom).coerceIn(
                                        TimelineDefaults.MIN_PIXELS_PER_MS,
                                        TimelineDefaults.MAX_PIXELS_PER_MS
                                    )
                                    currentOnPixelsPerMsChange(nextScale)
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (!isPinching) {
                                val panX = event.calculatePan().x
                                if (!isScrubbing) {
                                    accumulatedPanX += panX
                                    if (abs(accumulatedPanX) > viewConfiguration.touchSlop) {
                                        isScrubbing = true
                                        val deltaMs = -accumulatedPanX / currentPixelsPerMs
                                        workingPositionMs = (workingPositionMs + deltaMs)
                                            .coerceIn(0f, currentTotalDurationMs.toFloat())
                                        currentOnSeek(workingPositionMs.roundToLong())
                                        pressed.forEach { it.consume() }
                                    }
                                } else if (abs(panX) > 0.01f) {
                                    val deltaMs = -panX / currentPixelsPerMs
                                    workingPositionMs = (workingPositionMs + deltaMs)
                                        .coerceIn(0f, currentTotalDurationMs.toFloat())
                                    currentOnSeek(workingPositionMs.roundToLong())
                                    pressed.forEach { it.consume() }
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = spacing.sm)
        ) {
            // 1. Dynamic time ruler aligned to playhead
            TimelineTimeRuler(
                viewportWidthPx = viewportWidthPx,
                positionMs = positionMs,
                totalDurationMs = totalDurationMs,
                pixelsPerMs = pixelsPerMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )

            // 2. Synchronized Text overlay track (T pills, multi-lane)
            val textLanes = remember(project.textLayers) {
                if (project.textLayers.isEmpty()) listOf(emptyList())
                else packIntoLanes(
                    items = project.textLayers,
                    laneProvider = { it.trackLane },
                    rangeProvider = { it.startMs to it.endMs }
                )
            }
            val laneGapDp = 4.dp
            val textLaneStridePx = with(density) { (spacing.timelineTextTrackHeight + laneGapDp).toPx().roundToInt() }
            val textTotalHeightDp = spacing.timelineTextTrackHeight * textLanes.size +
                laneGapDp * (textLanes.size - 1).coerceAtLeast(0)
            val minPillPx = with(density) { 44.dp.toPx() }
            val headerSafeOffsetPx = with(density) { 36.dp.toPx().roundToInt() }
            val trailingGapPx = with(density) { 10.dp.toPx().roundToInt() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(textTotalHeightDp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceTimelineTrack.copy(alpha = 0.25f))
                )
                Box(
                    modifier = Modifier.unboundedTimelineTrack(
                        centerOffsetPx = centerOffsetPx,
                        minTrackWidthPx = minTrackWidthPx
                    )
                ) {
                    var rightmostTextPx = 0
                    textLanes.forEachIndexed { laneIdx, lane ->
                        val yPx = laneIdx * textLaneStridePx
                        lane.forEach { layer ->
                            key(layer.id) {
                                val xPx = (layer.startMs * pixelsPerMs).roundToInt()
                                val widthPx = ((layer.endMs - layer.startMs) * pixelsPerMs).coerceAtLeast(minPillPx)
                                rightmostTextPx = maxOf(rightmostTextPx, xPx + widthPx.roundToInt())
                                val isSelected = layer.id == selectedTextLayerId

                                TimelineTextPill(
                                    layer = layer,
                                    xPx = xPx,
                                    yPx = yPx,
                                    widthDp = with(density) { widthPx.toDp() },
                                    heightDp = spacing.timelineTextTrackHeight,
                                    isSelected = isSelected,
                                    pixelsPerMs = pixelsPerMs,
                                    maxTimelineMs = totalDurationMs.coerceAtLeast(layer.endMs),
                                    snapTargetsMs = snapTargetsMs,
                                    snapThresholdMs = snapThresholdMs,
                                    onClick = { onSelectTextLayer(if (isSelected) null else layer.id) },
                                    onTrimPreview = onTrimTextLayerPreview,
                                    onTrimCommit = onTrimTextLayerCommit,
                                    onMovePreview = onMoveTextLayerPreview,
                                    onMoveCommit = onMoveTextLayerCommit,
                                    onHapticTick = onHapticTick
                                )
                            }
                        }
                    }
                    if (onAddTextClick != null) {
                        val addTextX = if (project.textLayers.isEmpty()) {
                            headerSafeOffsetPx
                        } else {
                            (rightmostTextPx + trailingGapPx).coerceAtLeast(headerSafeOffsetPx)
                        }
                        TimelineTrailingAddTile(
                            xPx = addTextX,
                            sizeDp = spacing.timelineTextTrackHeight,
                            contentDescription = "Add text layer",
                            onClick = onAddTextClick,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                }
                TimelineTrackHeaderIcon(
                    icon = Lucide.Type,
                    contentDescription = "Text track",
                    onClick = onAddTextClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .zIndex(4f)
                )
            }

            // 3. Sticker / GIF / Lower-Third track (multi-lane, always visible)
            val stickerLanes = remember(project.stickerLayers) {
                if (project.stickerLayers.isEmpty()) listOf(emptyList())
                else packIntoLanes(
                    items = project.stickerLayers,
                    laneProvider = { it.trackLane },
                    rangeProvider = { it.startMs to it.endMs }
                )
            }
            val stickerLaneHeight = 30.dp
            val stickerLaneStridePx = with(density) { (stickerLaneHeight + laneGapDp).toPx().roundToInt() }
            val stickerTotalHeightDp = stickerLaneHeight * stickerLanes.size +
                laneGapDp * (stickerLanes.size - 1).coerceAtLeast(0)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(stickerTotalHeightDp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(laneGapDp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    repeat(stickerLanes.size) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(stickerLaneHeight)
                                .background(colors.surfaceTimelineTrack.copy(alpha = 0.25f))
                        )
                    }
                }
                Box(
                    modifier = Modifier.unboundedTimelineTrack(
                        centerOffsetPx = centerOffsetPx,
                        minTrackWidthPx = minTrackWidthPx
                    )
                ) {
                    var rightmostStickerPx = 0
                    stickerLanes.forEachIndexed { laneIdx, lane ->
                        val yPx = laneIdx * stickerLaneStridePx
                        lane.forEach { sticker ->
                            key(sticker.id) {
                                val xPx = (sticker.startMs * pixelsPerMs).roundToInt()
                                val widthPx = ((sticker.endMs - sticker.startMs) * pixelsPerMs).coerceAtLeast(minPillPx)
                                rightmostStickerPx = maxOf(rightmostStickerPx, xPx + widthPx.roundToInt())
                                val isSelected = sticker.id == selectedStickerLayerId

                                TimelineStickerPill(
                                    sticker = sticker,
                                    xPx = xPx,
                                    yPx = yPx,
                                    widthDp = with(density) { widthPx.toDp() },
                                    heightDp = stickerLaneHeight,
                                    isSelected = isSelected,
                                    pixelsPerMs = pixelsPerMs,
                                    maxTimelineMs = totalDurationMs.coerceAtLeast(sticker.endMs),
                                    snapTargetsMs = snapTargetsMs,
                                    snapThresholdMs = snapThresholdMs,
                                    onClick = { onSelectStickerLayer(if (isSelected) null else sticker.id) },
                                    onTrimPreview = onTrimStickerLayerPreview,
                                    onTrimCommit = onTrimStickerLayerCommit,
                                    onMovePreview = onMoveStickerLayerPreview,
                                    onMoveCommit = onMoveStickerLayerCommit,
                                    onHapticTick = onHapticTick
                                )
                            }
                        }
                    }
                    if (onAddStickerClick != null) {
                        val addStickerX = if (project.stickerLayers.isEmpty()) {
                            headerSafeOffsetPx
                        } else {
                            (rightmostStickerPx + trailingGapPx).coerceAtLeast(headerSafeOffsetPx)
                        }
                        TimelineTrailingAddTile(
                            xPx = addStickerX,
                            sizeDp = stickerLaneHeight,
                            contentDescription = "Add sticker",
                            onClick = onAddStickerClick,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                }
                TimelineTrackHeaderIcon(
                    icon = Lucide.Sticker,
                    contentDescription = "Sticker track",
                    onClick = onAddStickerClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .zIndex(4f)
                )
            }

            // 4. Video Overlays track (multi-lane, always visible for VN-style multi-layer adding)
            val overlayLanes = remember(project.videoOverlays, speedCurveEvaluator) {
                if (project.videoOverlays.isEmpty()) listOf(emptyList())
                else packIntoLanes(
                    items = project.videoOverlays,
                    laneProvider = { it.trackLane },
                    rangeProvider = {
                        val effDur = speedCurveEvaluator.calculateEffectiveDurationMs(it)
                        it.timelineStartMs to (it.timelineStartMs + effDur)
                    }
                )
            }
            val overlayLaneHeight = 36.dp
            val overlayLaneStridePx = with(density) { (overlayLaneHeight + laneGapDp).toPx().roundToInt() }
            val overlayTotalHeightDp = overlayLaneHeight * overlayLanes.size +
                laneGapDp * (overlayLanes.size - 1).coerceAtLeast(0)
            val minOverlayWidthPx = with(density) { 48.dp.toPx() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(overlayTotalHeightDp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(laneGapDp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    repeat(overlayLanes.size) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(overlayLaneHeight)
                                .background(colors.surfaceTimelineTrack.copy(alpha = 0.25f))
                        )
                    }
                }
                Box(
                    modifier = Modifier.unboundedTimelineTrack(
                        centerOffsetPx = centerOffsetPx,
                        minTrackWidthPx = minTrackWidthPx
                    )
                ) {
                    var rightmostOverlayPx = 0
                    overlayLanes.forEachIndexed { laneIdx, lane ->
                        val yPx = laneIdx * overlayLaneStridePx
                        lane.forEach { overlay ->
                            key(overlay.id) {
                                val effectiveDurationMs = speedCurveEvaluator.calculateEffectiveDurationMs(overlay)
                                val xPx = (overlay.timelineStartMs * pixelsPerMs).roundToInt()
                                val widthPx = (effectiveDurationMs * pixelsPerMs).coerceAtLeast(minOverlayWidthPx)
                                rightmostOverlayPx = maxOf(rightmostOverlayPx, xPx + widthPx.roundToInt())
                                val isSelected = overlay.id == selectedOverlayId
                                TimelineVideoOverlayPill(
                                    overlay = overlay,
                                    effectiveDurationMs = effectiveDurationMs,
                                    xPx = xPx,
                                    yPx = yPx,
                                    widthDp = with(density) { widthPx.toDp() },
                                    heightDp = overlayLaneHeight,
                                    pixelsPerMs = pixelsPerMs,
                                    isSelected = isSelected,
                                    snapTargetsMs = snapTargetsMs,
                                    snapThresholdMs = snapThresholdMs,
                                    speedCurveEvaluator = speedCurveEvaluator,
                                    onClick = { onSelectOverlay(if (isSelected) null else overlay.id) },
                                    onTrimPreview = onTrimOverlayPreview,
                                    onTrimCommit = onTrimOverlayCommit,
                                    onMovePreview = onMoveOverlayPreview,
                                    onMoveCommit = onMoveOverlayCommit,
                                    onHapticTick = onHapticTick
                                )
                            }
                        }
                    }
                    if (onAddOverlayClick != null) {
                        val addOverlayX = if (project.videoOverlays.isEmpty()) {
                            headerSafeOffsetPx
                        } else {
                            (rightmostOverlayPx + trailingGapPx).coerceAtLeast(headerSafeOffsetPx)
                        }
                        TimelineTrailingAddTile(
                            xPx = addOverlayX,
                            sizeDp = overlayLaneHeight,
                            contentDescription = "Add video overlay",
                            onClick = onAddOverlayClick,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                }
                TimelineTrackHeaderIcon(
                    icon = Lucide.Layers,
                    contentDescription = "Overlay track",
                    onClick = onAddOverlayClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .zIndex(4f)
                )
            }

            // 5. Video clip filmstrip track + transition buttons + trailing + asset tile
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.timelineVideoTrackHeight)
            ) {
                Box(
                    modifier = Modifier.unboundedTimelineTrack(
                        centerOffsetPx = centerOffsetPx,
                        minTrackWidthPx = minTrackWidthPx
                    )
                ) {
                    val minClipWidthPx = with(density) { 36.dp.toPx() }
                    val clipWidthsPx = remember(clipLayouts, pixelsPerMs, minClipWidthPx) {
                        clipLayouts.map { (it.effectiveDurationMs * pixelsPerMs).coerceAtLeast(minClipWidthPx) }
                    }
                    clipLayouts.forEachIndexed { index, layout ->
                        val xPx = (layout.startMs * pixelsPerMs).roundToInt()
                        val widthPx = clipWidthsPx[index]
                        val isSelected = layout.clip.id == selectedClipId

                        key(layout.clip.id) {
                            TimelineVideoClipItem(
                                clip = layout.clip,
                                clipIndex = index,
                                clipWidthsPx = clipWidthsPx,
                                xPx = xPx,
                                effectiveDurationMs = layout.effectiveDurationMs,
                                widthPx = widthPx,
                                pixelsPerMs = pixelsPerMs,
                                isSelected = isSelected,
                                frameExtractor = frameExtractor,
                                speedCurveEvaluator = speedCurveEvaluator,
                                onClick = { onSelectClip(if (isSelected) null else layout.clip.id) },
                                onTrimPreview = { newStart, newEnd ->
                                    onTrimClipPreview(layout.clip.id, newStart, newEnd)
                                },
                                onTrimCommit = { onTrimClipCommit(layout.clip.id) },
                                onMoveClip = onMoveClip,
                                onHapticTick = onHapticTick
                            )
                        }
                    }

                    // Render between-clip transition buttons in a dedicated elevated pass so
                    // adjacent clip trim handles or selection borders never cover the [+] button.
                    if (onTransitionClick != null) {
                        clipLayouts.forEachIndexed { index, layout ->
                            if (index < clipLayouts.lastIndex) {
                                val boundaryX = ((layout.startMs + layout.effectiveDurationMs) * pixelsPerMs).roundToInt()
                                val hasTransition = layout.clip.transitionOut.type != TransitionType.NONE
                                val btnSizeDp = if (hasTransition) 24.dp else 22.dp
                                val badgeHalfPx = with(density) { (btnSizeDp / 2).toPx().roundToInt() }
                                val nextClip = clipLayouts[index + 1].clip
                                key("tr_${layout.clip.id}") {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .offset { IntOffset(boundaryX - badgeHalfPx, 0) }
                                            .align(Alignment.CenterStart)
                                            .zIndex(8f)
                                            .size(btnSizeDp)
                                            .clip(VakEditTheme.shapes.xs)
                                            .background(if (hasTransition) colors.accentPurple else colors.surfaceLightModal)
                                            .border(1.5.dp, colors.backgroundPrimary, VakEditTheme.shapes.xs)
                                            .clickable { onTransitionClick(layout.clip.id, nextClip.id) }
                                    ) {
                                        Icon(
                                            imageVector = if (hasTransition) Lucide.ArrowLeftRight else Lucide.Plus,
                                            contentDescription = if (hasTransition) "Edit transition" else "Add transition",
                                            tint = if (hasTransition) colors.textPrimary else colors.textOnLight,
                                            modifier = Modifier.size(if (hasTransition) 12.dp else 13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (onAddClipClick != null) {
                        val lastVisualRightPx = clipLayouts.lastOrNull()?.let {
                            (it.startMs * pixelsPerMs).roundToInt() + clipWidthsPx.last().roundToInt()
                        } ?: 0
                        val endX = if (clipLayouts.isEmpty()) {
                            headerSafeOffsetPx
                        } else {
                            maxOf((totalDurationMs * pixelsPerMs).roundToInt(), lastVisualRightPx) + trailingGapPx
                        }
                        TimelineTrailingAddTile(
                            xPx = endX,
                            sizeDp = 44.dp,
                            contentDescription = "Add clip",
                            onClick = onAddClipClick,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                }
                TimelineTrackHeaderIcon(
                    icon = Lucide.Film,
                    contentDescription = "Video track",
                    onClick = onAddClipClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .zIndex(4f)
                )
            }

            // 6. Multi-lane Audio waveform tracks beneath video track
            val audioLanes = remember(project.audioClips) {
                if (project.audioClips.isEmpty()) listOf(emptyList())
                else packIntoLanes(
                    items = project.audioClips,
                    laneProvider = { it.trackLane },
                    rangeProvider = { it.startMs to it.endMs }
                )
            }
            val audioLaneStridePx = with(density) { (spacing.timelineAudioTrackHeight + laneGapDp).toPx().roundToInt() }
            val audioTotalHeightDp = spacing.timelineAudioTrackHeight * audioLanes.size +
                laneGapDp * (audioLanes.size - 1).coerceAtLeast(0)
            val minAudioWidthPx = with(density) { 48.dp.toPx() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(audioTotalHeightDp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(laneGapDp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    repeat(audioLanes.size) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spacing.timelineAudioTrackHeight)
                                .background(colors.surfaceTimelineTrack.copy(alpha = 0.45f))
                        )
                    }
                }
                Box(
                    modifier = Modifier.unboundedTimelineTrack(
                        centerOffsetPx = centerOffsetPx,
                        minTrackWidthPx = minTrackWidthPx
                    )
                ) {
                    var rightmostAudioPx = 0
                    audioLanes.forEachIndexed { laneIdx, lane ->
                        val yPx = laneIdx * audioLaneStridePx
                        lane.forEach { audio ->
                            key(audio.id) {
                                val xPx = (audio.startMs * pixelsPerMs).roundToInt()
                                val widthPx = (audio.durationMs * pixelsPerMs).coerceAtLeast(minAudioWidthPx)
                                rightmostAudioPx = maxOf(rightmostAudioPx, xPx + widthPx.roundToInt())
                                val isSelected = audio.id == selectedAudioClipId

                                TimelineAudioClipItem(
                                    audioClip = audio,
                                    xPx = xPx,
                                    yPx = yPx,
                                    widthDp = with(density) { widthPx.toDp() },
                                    heightDp = spacing.timelineAudioTrackHeight,
                                    pixelsPerMs = pixelsPerMs,
                                    isSelected = isSelected,
                                    snapTargetsMs = snapTargetsMs,
                                    snapThresholdMs = snapThresholdMs,
                                    onClick = { onSelectAudioClip(if (isSelected) null else audio.id) },
                                    onTrimPreview = onTrimAudioPreview,
                                    onTrimCommit = onTrimAudioCommit,
                                    onMovePreview = onMoveAudioPreview,
                                    onMoveCommit = onMoveAudioCommit,
                                    onHapticTick = onHapticTick
                                )
                            }
                        }
                    }
                    if (onAddAudioClick != null) {
                        val addAudioX = if (project.audioClips.isEmpty()) {
                            headerSafeOffsetPx
                        } else {
                            (rightmostAudioPx + trailingGapPx).coerceAtLeast(headerSafeOffsetPx)
                        }
                        TimelineTrailingAddTile(
                            xPx = addAudioX,
                            sizeDp = 34.dp,
                            contentDescription = "Add audio track",
                            onClick = onAddAudioClick,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                }
                TimelineTrackHeaderIcon(
                    icon = Lucide.Music,
                    contentDescription = "Audio track",
                    onClick = onAddAudioClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .zIndex(4f)
                )
            }
        }

        // 5. Center-fixed vertical white playhead line across all tracks
        CenterPlayheadOverlay(
            playheadWidthDp = spacing.timelinePlayheadWidth,
            playheadColor = colors.borderWhite,
            modifier = Modifier.matchParentSize()
        )

        // 6. Optional horizontal scrollbar for Desktop & Web widescreen mouse scrubbing
        if (showHorizontalScrollbar && totalDurationMs > 0L) {
            TimelineHorizontalScrollbar(
                positionMs = positionMs,
                totalDurationMs = totalDurationMs,
                onSeek = onSeek,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            )
        }

        // 7. Right-click context menu
        if (hasContextMenu) {
            VakEditContextMenu(
                expanded = contextMenuExpanded,
                onDismissRequest = { contextMenuExpanded = false },
                actions = buildList {
                    onContextSplit?.let {
                        add(VakEditContextMenuAction("Split", icon = Lucide.Scissors, onClick = it))
                    }
                    onContextDuplicate?.let {
                        add(VakEditContextMenuAction("Duplicate", icon = Lucide.Copy, onClick = it))
                    }
                    onContextResetSpeed?.let {
                        add(VakEditContextMenuAction("Reset Speed (1x)", icon = Lucide.Gauge, onClick = it))
                    }
                    onContextToggleLock?.let {
                        add(
                            VakEditContextMenuAction(
                                label = if (isSelectedLocked) "Unlock" else "Lock",
                                icon = if (isSelectedLocked) Lucide.LockOpen else Lucide.Lock,
                                onClick = it
                            )
                        )
                    }
                    onContextDelete?.let {
                        add(
                            VakEditContextMenuAction(
                                label = "Delete",
                                icon = Lucide.Trash2,
                                isDestructive = true,
                                enabled = canDeleteSelected,
                                onClick = it
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun TimelineHorizontalScrollbar(
    positionMs: Long,
    totalDurationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val safeTotal = totalDurationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val currentOnSeek by rememberUpdatedState(onSeek)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .height(14.dp)
            .background(colors.surfaceDarkest.copy(alpha = 0.92f))
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(safeTotal) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        down.consume()
                        val startFrac = (down.position.x / trackWidthPx).coerceIn(0f, 1f)
                        currentOnSeek((startFrac * safeTotal).roundToLong())
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            change.consume()
                            val frac = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                            currentOnSeek((frac * safeTotal).roundToLong())
                        }
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(shapes.pill)
                .background(colors.surfaceCard)
        )
        val thumbFraction = 0.14f
        val usableWidthPx = (trackWidthPx * (1f - thumbFraction)).coerceAtLeast(0f)
        val thumbOffsetPx = (fraction * usableWidthPx).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetPx, 0) }
                .fillMaxWidth(thumbFraction)
                .height(6.dp)
                .clip(shapes.pill)
                .background(colors.accentPurple.copy(alpha = 0.85f))
        )
    }
}

private data class TimelineClipLayout(
    val clip: VideoClip,
    val startMs: Long,
    val effectiveDurationMs: Long
)

@Composable
private fun TimelineTimeRuler(
    viewportWidthPx: Float,
    positionMs: Long,
    totalDurationMs: Long,
    pixelsPerMs: Float,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val typography = VakEditTheme.typography
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier) {
        if (viewportWidthPx <= 0f || pixelsPerMs <= 0f) return@Canvas

        val halfViewport = viewportWidthPx / 2f
        val minSpacingPx = 56.dp.toPx()
        val majorStepMs = pickRulerStepMs(pixelsPerMs, minSpacingPx)
        val minorStepMs = (majorStepMs / 4L).coerceAtLeast(50L)

        val visibleStartMs = (((positionMs * pixelsPerMs - halfViewport) / pixelsPerMs).floorToMultiple(minorStepMs))
            .coerceAtLeast(0L)
        val visibleEndMs = ((((positionMs * pixelsPerMs + halfViewport) / pixelsPerMs).ceilToMultiple(minorStepMs)))
            .coerceAtMost(totalDurationMs + majorStepMs)

        val baseLineY = size.height - 1.dp.toPx()
        drawLine(
            color = colors.borderSubtle,
            start = Offset(0f, baseLineY),
            end = Offset(size.width, baseLineY),
            strokeWidth = 1.dp.toPx()
        )

        var t = visibleStartMs
        while (t <= visibleEndMs) {
            val x = halfViewport + (t - positionMs) * pixelsPerMs
            if (x in -40f..(size.width + 40f)) {
                val isMajor = t % majorStepMs == 0L
                val tickHeight = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                drawLine(
                    color = if (isMajor) colors.textSecondary else colors.borderSubtle,
                    start = Offset(x, baseLineY - tickHeight),
                    end = Offset(x, baseLineY),
                    strokeWidth = 1.dp.toPx()
                )
                if (isMajor) {
                    val label = formatRulerTime(t)
                    val measured = textMeasurer.measure(
                        text = label,
                        style = typography.microBadge.copy(color = colors.textSecondary)
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = x - measured.size.width / 2f,
                            y = (baseLineY - tickHeight - measured.size.height - 2.dp.toPx()).coerceAtLeast(0f)
                        )
                    )
                }
            }
            t += minorStepMs
        }
    }
}

@Composable
private fun TimelineTextPill(
    layer: TextLayer,
    xPx: Int,
    yPx: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    heightDp: androidx.compose.ui.unit.Dp,
    isSelected: Boolean,
    pixelsPerMs: Float,
    maxTimelineMs: Long,
    snapTargetsMs: List<Long>,
    snapThresholdMs: Long,
    onClick: () -> Unit,
    onTrimPreview: ((layerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)?,
    onTrimCommit: ((layerId: String) -> Unit)?,
    onMovePreview: ((layerId: String, newStartMs: Long, laneDirection: Int) -> Unit)?,
    onMoveCommit: ((layerId: String) -> Unit)?,
    onHapticTick: (() -> Unit)?
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val currentLayer by rememberUpdatedState(layer)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentMaxTimelineMs by rememberUpdatedState(maxTimelineMs)
    val currentSnapTargets by rememberUpdatedState(snapTargetsMs)
    val currentSnapThreshold by rememberUpdatedState(snapThresholdMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnMovePreview by rememberUpdatedState(onMovePreview)
    val currentOnMoveCommit by rememberUpdatedState(onMoveCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    var dragAnchorStartMs by remember(layer.id) { mutableStateOf(layer.startMs) }
    var trimAnchorStartMs by remember(layer.id) { mutableStateOf(layer.startMs) }
    var trimAnchorEndMs by remember(layer.id) { mutableStateOf(layer.endMs) }
    var lastSnapEdgeMs by remember(layer.id) { mutableStateOf<Long?>(null) }

    val canEdit = !layer.isLocked
    val handleExcludePx = if (isSelected && canEdit && onTrimPreview != null) with(density) { 16.dp.toPx() } else 0f
    val laneStepPx = with(density) { 28.dp.toPx() }

    DraggableTrackPillHost(
        itemKey = layer.id,
        xPx = xPx,
        yPx = yPx,
        widthDp = widthDp,
        heightDp = heightDp,
        excludeEdgePx = handleExcludePx,
        laneStepPx = laneStepPx,
        enabled = canEdit && onMovePreview != null,
        shape = shapes.sm,
        backgroundColor = if (isSelected) colors.accentPurple.copy(alpha = 0.22f) else colors.surfaceTimelineTrack,
        dragBackgroundColor = colors.accentPurple.copy(alpha = 0.34f),
        borderWidth = if (isSelected) 2.dp else 1.dp,
        borderColor = if (isSelected) colors.accentPurple else colors.borderSubtle,
        dragBorderColor = colors.accentPurple,
        onClick = onClick,
        onDragStartAnchor = {
            dragAnchorStartMs = currentLayer.startMs
            lastSnapEdgeMs = null
            currentOnHapticTick?.invoke()
        },
        onDragStep = { totalDeltaXPx, laneDir ->
            val rawStart = (dragAnchorStartMs + (totalDeltaXPx / currentPixelsPerMs.coerceAtLeast(0.005f)).roundToLong())
                .coerceAtLeast(0L)
            val snapped = snapTimelinePosition(
                candidateStartMs = rawStart,
                durationMs = currentLayer.durationMs,
                snapTargetsMs = currentSnapTargets,
                thresholdMs = currentSnapThreshold
            )
            if (snapped.snappedEdgeMs != null && snapped.snappedEdgeMs != lastSnapEdgeMs) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnHapticTick?.invoke()
            }
            lastSnapEdgeMs = snapped.snappedEdgeMs
            currentOnMovePreview?.invoke(currentLayer.id, snapped.startMs, laneDir)
        },
        onDragEnd = { currentOnMoveCommit?.invoke(currentLayer.id) }
    ) { isMovingTrack ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && canEdit && onTrimPreview != null) 16.dp else 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(18.dp)
                    .clip(shapes.xs)
                    .background(if (isSelected) colors.accentPurple else colors.surfaceControlPill)
            ) {
                Icon(
                    imageVector = Lucide.Type,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(11.dp)
                )
            }
            if (layer.isLocked) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = "Locked",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(11.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = layer.text,
                style = typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (layer.keyframes.isNotEmpty()) {
            KeyframeDiamondsOverlay(
                keyframes = layer.keyframes,
                pixelsPerMs = pixelsPerMs,
                diamondColor = colors.accentMagenta,
                modifier = Modifier.matchParentSize()
            )
        }

        if (isSelected && canEdit && !isMovingTrack && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    trimAnchorStartMs = currentLayer.startMs
                    trimAnchorEndMs = currentLayer.endMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateStart = (trimAnchorStartMs + deltaMs)
                        .coerceIn(0L, trimAnchorEndMs - TextLayer.MIN_DURATION_MS)
                    currentOnTrimPreview?.invoke(currentLayer.id, candidateStart, null)
                    candidateStart
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentLayer.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TimelineTrimHandle(
                isLeading = false,
                onDragStart = {
                    trimAnchorStartMs = currentLayer.startMs
                    trimAnchorEndMs = currentLayer.endMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val upperBound = maxOf(currentMaxTimelineMs, trimAnchorEndMs + 2_000L)
                    val candidateEnd = (trimAnchorEndMs + deltaMs)
                        .coerceIn(trimAnchorStartMs + TextLayer.MIN_DURATION_MS, upperBound)
                    currentOnTrimPreview?.invoke(currentLayer.id, null, candidateEnd)
                    candidateEnd
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentLayer.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun TimelineVideoClipItem(
    clip: VideoClip,
    clipIndex: Int,
    clipWidthsPx: List<Float>,
    xPx: Int,
    effectiveDurationMs: Long,
    widthPx: Float,
    pixelsPerMs: Float,
    isSelected: Boolean,
    frameExtractor: FrameExtractorPort?,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase,
    onClick: () -> Unit,
    onTrimPreview: (newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit,
    onTrimCommit: () -> Unit,
    onMoveClip: ((fromIndex: Int, toIndex: Int) -> Unit)?,
    onHapticTick: (() -> Unit)?
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val widthDp = with(density) { widthPx.toDp() }
    val slotWidthPx = with(density) { 42.dp.toPx() }
    val slotCount = ceil((widthPx / slotWidthPx).toDouble()).toInt().coerceIn(1, 64)
    val fetchBucketCount = ((slotCount + 1) / 2 * 2).coerceIn(2, 24)

    var thumbnails by remember(clip.id, clip.sourceUri) { mutableStateOf<List<ImageBitmap>>(emptyList()) }

    LaunchedEffect(
        frameExtractor,
        clip.id,
        clip.sourceUri,
        clip.trimStartMs,
        clip.trimEndMs,
        fetchBucketCount
    ) {
        if (frameExtractor == null) {
            thumbnails = emptyList()
            return@LaunchedEffect
        }
        if (thumbnails.isNotEmpty()) {
            delay(100L)
        }
        val frames = frameExtractor.extractFilmstrip(
            sourceUri = clip.sourceUri,
            startMs = clip.trimStartMs,
            endMs = clip.trimEndMs,
            frameCount = fetchBucketCount,
            targetWidthPx = 96,
            targetHeightPx = 128
        )
        val decoded = withContext(Dispatchers.Default) {
            frames.mapNotNull { it.imageBytes.toImageBitmapOrNull() }
        }
        thumbnails = decoded
    }

    val currentClip by rememberUpdatedState(clip)
    val currentClipIndex by rememberUpdatedState(clipIndex)
    val currentClipWidths by rememberUpdatedState(clipWidthsPx)
    val currentEffectiveDurationMs by rememberUpdatedState(effectiveDurationMs)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnMoveClip by rememberUpdatedState(onMoveClip)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    val effectiveToSourceRatio = remember(clip.sourceTrimmedDurationMs, effectiveDurationMs) {
        clip.sourceTrimmedDurationMs.toDouble() / effectiveDurationMs.coerceAtLeast(1L).toDouble()
    }
    val currentRatio by rememberUpdatedState(effectiveToSourceRatio)

    val currentXPx by rememberUpdatedState(xPx)
    var isReordering by remember(clip.id) { mutableStateOf(false) }
    var dragAnchorXPx by remember(clip.id) { mutableIntStateOf(xPx) }
    var dragShiftXPx by remember(clip.id) { mutableFloatStateOf(0f) }
    var swapOffsetAccumPx by remember(clip.id) { mutableFloatStateOf(0f) }
    var trimAnchorStartMs by remember(clip.id) { mutableStateOf(clip.trimStartMs) }
    var trimAnchorEndMs by remember(clip.id) { mutableStateOf(clip.trimEndMs) }
    var trimAnchorRatio by remember(clip.id) { mutableStateOf(effectiveToSourceRatio) }
    val canEdit = !clip.isLocked
    val handleExcludePx = if (isSelected && canEdit) with(density) { 16.dp.toPx() } else 0f

    Box(
        modifier = Modifier
            .offset { IntOffset(if (isReordering) dragAnchorXPx else xPx, 0) }
            .zIndex(if (isReordering) 10f else 0f)
            .width(widthDp)
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .longPressTrackMove(
                key = clip.id,
                enabled = canEdit && onMoveClip != null && clipWidthsPx.size > 1,
                excludeEdgePx = handleExcludePx,
                laneStepPx = Float.MAX_VALUE,
                onDragStart = {
                    isReordering = true
                    dragAnchorXPx = currentXPx
                    dragShiftXPx = 0f
                    swapOffsetAccumPx = 0f
                    currentOnHapticTick?.invoke()
                },
                onVisualOffsetY = {},
                onDragStep = { totalDeltaXPx, _ ->
                    dragShiftXPx = totalDeltaXPx
                    val localX = totalDeltaXPx - swapOffsetAccumPx
                    val idx = currentClipIndex
                    val widths = currentClipWidths
                    if (idx < widths.lastIndex && localX > widths[idx + 1] * 0.5f) {
                        val w = widths[idx + 1]
                        swapOffsetAccumPx += w
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnHapticTick?.invoke()
                        currentOnMoveClip?.invoke(idx, idx + 1)
                    } else if (idx > 0 && localX < -widths[idx - 1] * 0.5f) {
                        val w = widths[idx - 1]
                        swapOffsetAccumPx -= w
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnHapticTick?.invoke()
                        currentOnMoveClip?.invoke(idx, idx - 1)
                    }
                },
                onDragEnd = {
                    isReordering = false
                    dragShiftXPx = 0f
                    swapOffsetAccumPx = 0f
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isReordering) {
                        translationX = dragShiftXPx
                        scaleX = 1.03f
                        scaleY = 1.03f
                    }
                }
                .clip(shapes.sm)
                .background(colors.surfaceCard)
                .then(
                    if (isReordering) Modifier.border(2.dp, colors.accentPurple, shapes.sm)
                    else Modifier
                )
        ) {
            // Filmstrip slots
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isSelected) 2.dp else 0.dp)
                .clip(shapes.sm)
        ) {
            for (slot in 0 until slotCount) {
                val bitmap = if (thumbnails.isNotEmpty()) {
                    val idx = ((slot.toFloat() / slotCount.coerceAtLeast(1)) * thumbnails.size)
                        .toInt()
                        .coerceIn(0, thumbnails.lastIndex)
                    thumbnails[idx]
                } else {
                    null
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            if (slot % 2 == 0) colors.surfaceCard else colors.surfaceElevated
                        )
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (slot < slotCount - 1) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(colors.backgroundPrimary.copy(alpha = 0.25f))
                        )
                    }
                }
            }
        }

        // Top-left video icon + mute/lock status badge inside clip
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected && canEdit) 16.dp else 5.dp, top = 4.dp)
                .clip(shapes.xs)
                .background(colors.badgeScrim)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Lucide.Film,
                contentDescription = "Video clip",
                tint = if (isSelected) colors.accentPurple else colors.textPrimary,
                modifier = Modifier.size(10.dp)
            )
            if (clip.isMuted || clip.volume <= 0.001f) {
                Icon(
                    imageVector = Lucide.VolumeX,
                    contentDescription = "Muted",
                    tint = colors.destructiveRed,
                    modifier = Modifier.size(10.dp)
                )
            }
            if (clip.isLocked) {
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = "Locked",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(10.dp)
                )
            }
        }

        // Speed badge indicator when clip uses non-1x speed curve
        val hasSpeedWarp = remember(clip.speedCurve, speedCurveEvaluator) {
            abs(speedCurveEvaluator.calculateEffectiveDurationMs(clip) - clip.sourceTrimmedDurationMs) > 40L
        }
        if (hasSpeedWarp && widthDp > 56.dp) {
            val midSpeed = speedCurveEvaluator.interpolateSpeed(clip.speedCurve, 0.5f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = if (isSelected && canEdit) 16.dp else 6.dp, bottom = 4.dp)
                    .clip(shapes.xs)
                    .background(colors.badgeScrim)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = formatClipSpeedBadge(midSpeed),
                    style = VakEditTheme.typography.microBadge,
                    color = colors.accentPurple
                )
            }
        }

        // Active selection border + left/right haptic trim handles
        if (clip.keyframes.isNotEmpty()) {
            val clipScale = effectiveDurationMs.toFloat() / clip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()
            KeyframeDiamondsOverlay(
                keyframes = clip.keyframes,
                pixelsPerMs = pixelsPerMs * clipScale,
                diamondColor = colors.accentMagenta,
                modifier = Modifier.matchParentSize()
            )
        }

        if (isSelected && !isReordering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, colors.accentPurple, shapes.sm)
            )

            if (canEdit) {
                TimelineTrimHandle(
                    isLeading = true,
                    onDragStart = {
                        trimAnchorStartMs = currentClip.trimStartMs
                        trimAnchorEndMs = currentClip.trimEndMs
                        trimAnchorRatio = currentRatio
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnHapticTick?.invoke()
                    },
                    onDeltaPx = { totalDeltaPx ->
                        val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * trimAnchorRatio).roundToLong()
                        val candidateStart = (trimAnchorStartMs + deltaSourceMs)
                            .coerceIn(0L, trimAnchorEndMs - VideoClip.MIN_CLIP_DURATION_MS)
                        currentOnTrimPreview(candidateStart, null)
                        candidateStart
                    },
                    onDragEnd = { currentOnTrimCommit() },
                    onHapticStep = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnHapticTick?.invoke()
                    },
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                TimelineTrimHandle(
                    isLeading = false,
                    onDragStart = {
                        trimAnchorStartMs = currentClip.trimStartMs
                        trimAnchorEndMs = currentClip.trimEndMs
                        trimAnchorRatio = currentRatio
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnHapticTick?.invoke()
                    },
                    onDeltaPx = { totalDeltaPx ->
                        val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * trimAnchorRatio).roundToLong()
                        val candidateEnd = (trimAnchorEndMs + deltaSourceMs)
                            .coerceIn(
                                trimAnchorStartMs + VideoClip.MIN_CLIP_DURATION_MS,
                                currentClip.sourceDurationMs
                            )
                        currentOnTrimPreview(null, candidateEnd)
                        candidateEnd
                    },
                    onDragEnd = { currentOnTrimCommit() },
                    onHapticStep = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnHapticTick?.invoke()
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
        }
    }
}

@Composable
private fun TimelineTrackHeaderIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(shapes.xs)
            .background(colors.backgroundPrimary.copy(alpha = 0.84f))
            .border(1.dp, colors.borderSubtle.copy(alpha = 0.85f), shapes.xs)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textSecondary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(12.dp)
        )
        if (onClick != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(1.dp)
                    .size(10.dp)
                    .clip(shapes.xs)
                    .background(colors.surfaceCard)
                    .border(0.5.dp, colors.borderSubtle, shapes.xs)
            ) {
                Icon(
                    imageVector = Lucide.Plus,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(7.dp)
                )
            }
        }
    }
}

@Composable
private fun TimelineTrailingAddTile(
    xPx: Int,
    sizeDp: androidx.compose.ui.unit.Dp,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset { IntOffset(xPx, 0) }
            .size(sizeDp)
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle, shapes.sm)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = Lucide.Plus,
            contentDescription = contentDescription,
            tint = colors.textPrimary,
            modifier = Modifier.size((sizeDp.value * 0.44f).coerceIn(14f, 20f).dp)
        )
    }
}

@Composable
private fun TimelineStickerPill(
    sticker: StickerLayer,
    xPx: Int,
    yPx: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    heightDp: androidx.compose.ui.unit.Dp,
    isSelected: Boolean,
    pixelsPerMs: Float,
    maxTimelineMs: Long,
    snapTargetsMs: List<Long>,
    snapThresholdMs: Long,
    onClick: () -> Unit,
    onTrimPreview: ((stickerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)?,
    onTrimCommit: ((stickerId: String) -> Unit)?,
    onMovePreview: ((stickerId: String, newStartMs: Long, laneDirection: Int) -> Unit)?,
    onMoveCommit: ((stickerId: String) -> Unit)?,
    onHapticTick: (() -> Unit)?
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val currentSticker by rememberUpdatedState(sticker)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentMaxMs by rememberUpdatedState(maxTimelineMs)
    val currentSnapTargets by rememberUpdatedState(snapTargetsMs)
    val currentSnapThreshold by rememberUpdatedState(snapThresholdMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnMovePreview by rememberUpdatedState(onMovePreview)
    val currentOnMoveCommit by rememberUpdatedState(onMoveCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    var dragAnchorStartMs by remember(sticker.id) { mutableStateOf(sticker.startMs) }
    var trimAnchorStartMs by remember(sticker.id) { mutableStateOf(sticker.startMs) }
    var trimAnchorEndMs by remember(sticker.id) { mutableStateOf(sticker.endMs) }
    var lastSnapEdgeMs by remember(sticker.id) { mutableStateOf<Long?>(null) }

    val canEdit = !sticker.isLocked
    val handleExcludePx = if (isSelected && canEdit && onTrimPreview != null) with(density) { 16.dp.toPx() } else 0f
    val laneStepPx = with(density) { 28.dp.toPx() }

    DraggableTrackPillHost(
        itemKey = sticker.id,
        xPx = xPx,
        yPx = yPx,
        widthDp = widthDp,
        heightDp = heightDp,
        excludeEdgePx = handleExcludePx,
        laneStepPx = laneStepPx,
        enabled = canEdit && onMovePreview != null,
        shape = shapes.xs,
        backgroundColor = if (isSelected) colors.accentMagenta.copy(alpha = 0.25f) else colors.surfaceCard,
        dragBackgroundColor = colors.accentMagenta.copy(alpha = 0.36f),
        borderWidth = if (isSelected) 2.dp else 1.dp,
        borderColor = if (isSelected) colors.accentMagenta else colors.borderSubtle,
        dragBorderColor = colors.accentMagenta,
        onClick = onClick,
        onDragStartAnchor = {
            dragAnchorStartMs = currentSticker.startMs
            lastSnapEdgeMs = null
            currentOnHapticTick?.invoke()
        },
        onDragStep = { totalDeltaXPx, laneDir ->
            val rawStart = (dragAnchorStartMs + (totalDeltaXPx / currentPixelsPerMs.coerceAtLeast(0.005f)).roundToLong())
                .coerceAtLeast(0L)
            val snapped = snapTimelinePosition(
                candidateStartMs = rawStart,
                durationMs = currentSticker.durationMs,
                snapTargetsMs = currentSnapTargets,
                thresholdMs = currentSnapThreshold
            )
            if (snapped.snappedEdgeMs != null && snapped.snappedEdgeMs != lastSnapEdgeMs) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnHapticTick?.invoke()
            }
            lastSnapEdgeMs = snapped.snappedEdgeMs
            currentOnMovePreview?.invoke(currentSticker.id, snapped.startMs, laneDir)
        },
        onDragEnd = { currentOnMoveCommit?.invoke(currentSticker.id) }
    ) { isMovingTrack ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && canEdit) 16.dp else 8.dp)
        ) {
            Icon(
                imageVector = Lucide.Sticker,
                contentDescription = null,
                tint = colors.accentMagenta,
                modifier = Modifier.size(11.dp)
            )
            if (sticker.isLocked) {
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = "Locked",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(10.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = sticker.label,
                style = typography.microBadge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (sticker.keyframes.isNotEmpty()) {
            KeyframeDiamondsOverlay(
                keyframes = sticker.keyframes,
                pixelsPerMs = pixelsPerMs,
                diamondColor = colors.accentMagenta,
                modifier = Modifier.matchParentSize()
            )
        }

        if (isSelected && canEdit && !isMovingTrack && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    trimAnchorStartMs = currentSticker.startMs
                    trimAnchorEndMs = currentSticker.endMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateStart = (trimAnchorStartMs + deltaMs)
                        .coerceIn(0L, trimAnchorEndMs - StickerLayer.MIN_DURATION_MS)
                    currentOnTrimPreview?.invoke(currentSticker.id, candidateStart, null)
                    candidateStart
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentSticker.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TimelineTrimHandle(
                isLeading = false,
                onDragStart = {
                    trimAnchorStartMs = currentSticker.startMs
                    trimAnchorEndMs = currentSticker.endMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val maxAllowed = maxOf(currentMaxMs, trimAnchorEndMs + 10_000L)
                    val candidateEnd = (trimAnchorEndMs + deltaMs)
                        .coerceIn(trimAnchorStartMs + StickerLayer.MIN_DURATION_MS, maxAllowed)
                    currentOnTrimPreview?.invoke(currentSticker.id, null, candidateEnd)
                    candidateEnd
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentSticker.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun TimelineTrimHandle(
    isLeading: Boolean,
    onDragStart: () -> Unit,
    onDeltaPx: (totalDeltaPx: Float) -> Long,
    onDragEnd: () -> Unit,
    onHapticStep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val handleShape = if (isLeading) {
        RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
    } else {
        RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
    }
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
            .clip(handleShape)
            .background(colors.accentPurple)
            .pointerHoverIcon(vakeditHorizontalResizePointerIcon)
            .onGloballyPositioned { handleCoords = it }
            .pointerInput(isLeading) {
                var accumulatedDeltaPx = 0f
                var dragStartWindowX = 0f
                var hasWindowAnchor = false
                var lastTickBucket = Long.MIN_VALUE
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        accumulatedDeltaPx = 0f
                        val coords = handleCoords
                        if (coords != null && coords.isAttached) {
                            dragStartWindowX = coords.localToWindow(startOffset).x
                            hasWindowAnchor = true
                        } else {
                            hasWindowAnchor = false
                        }
                        lastTickBucket = Long.MIN_VALUE
                        onDragStart()
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDeltaPx += dragAmount
                        val coords = handleCoords
                        val totalDeltaPx = if (hasWindowAnchor && coords != null && coords.isAttached) {
                            coords.localToWindow(change.position).x - dragStartWindowX
                        } else {
                            accumulatedDeltaPx
                        }
                        val snappedMs = onDeltaPx(totalDeltaPx)
                        val tickBucket = snappedMs / 100L
                        if (lastTickBucket != Long.MIN_VALUE && tickBucket != lastTickBucket) {
                            onHapticStep()
                        }
                        lastTickBucket = tickBucket
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(18.dp)
                .clip(VakEditTheme.shapes.pill)
                .background(colors.borderWhite)
        )
    }
}

@Composable
private fun TimelineVideoOverlayPill(
    overlay: VideoOverlay,
    effectiveDurationMs: Long,
    xPx: Int,
    yPx: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    heightDp: androidx.compose.ui.unit.Dp,
    pixelsPerMs: Float,
    isSelected: Boolean,
    snapTargetsMs: List<Long>,
    snapThresholdMs: Long,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase,
    onClick: () -> Unit,
    onTrimPreview: ((overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit)?,
    onTrimCommit: ((overlayId: String) -> Unit)?,
    onMovePreview: ((overlayId: String, newTimelineStartMs: Long, laneDirection: Int) -> Unit)?,
    onMoveCommit: ((overlayId: String) -> Unit)?,
    onHapticTick: (() -> Unit)?
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val currentOverlay by rememberUpdatedState(overlay)
    val currentEffectiveDurationMs by rememberUpdatedState(effectiveDurationMs)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentSnapTargets by rememberUpdatedState(snapTargetsMs)
    val currentSnapThreshold by rememberUpdatedState(snapThresholdMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnMovePreview by rememberUpdatedState(onMovePreview)
    val currentOnMoveCommit by rememberUpdatedState(onMoveCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    val effectiveToSourceRatio = remember(overlay.trimmedDurationMs, effectiveDurationMs) {
        overlay.trimmedDurationMs.toDouble() / effectiveDurationMs.coerceAtLeast(1L).toDouble()
    }
    val currentRatio by rememberUpdatedState(effectiveToSourceRatio)

    var dragAnchorStartMs by remember(overlay.id) { mutableStateOf(overlay.timelineStartMs) }
    var trimAnchorStartMs by remember(overlay.id) { mutableStateOf(overlay.trimStartMs) }
    var trimAnchorEndMs by remember(overlay.id) { mutableStateOf(overlay.trimEndMs) }
    var trimAnchorTimelineStartMs by remember(overlay.id) { mutableStateOf(overlay.timelineStartMs) }
    var trimAnchorRatio by remember(overlay.id) { mutableStateOf(effectiveToSourceRatio) }
    var lastSnapEdgeMs by remember(overlay.id) { mutableStateOf<Long?>(null) }

    val canEdit = !overlay.isLocked
    val handleExcludePx = if (isSelected && canEdit && onTrimPreview != null) with(density) { 16.dp.toPx() } else 0f
    val laneStepPx = with(density) { 30.dp.toPx() }

    DraggableTrackPillHost(
        itemKey = overlay.id,
        xPx = xPx,
        yPx = yPx,
        widthDp = widthDp,
        heightDp = heightDp,
        excludeEdgePx = handleExcludePx,
        laneStepPx = laneStepPx,
        enabled = canEdit && onMovePreview != null,
        shape = shapes.sm,
        backgroundColor = if (isSelected) colors.accentPurple.copy(alpha = 0.28f) else colors.surfaceCard,
        dragBackgroundColor = colors.accentPurple.copy(alpha = 0.36f),
        borderWidth = if (isSelected) 2.dp else 1.dp,
        borderColor = if (isSelected) colors.accentPurple else colors.borderSubtle,
        dragBorderColor = colors.accentPurple,
        onClick = onClick,
        onDragStartAnchor = {
            dragAnchorStartMs = currentOverlay.timelineStartMs
            lastSnapEdgeMs = null
            currentOnHapticTick?.invoke()
        },
        onDragStep = { totalDeltaXPx, laneDir ->
            val rawStart = (dragAnchorStartMs + (totalDeltaXPx / currentPixelsPerMs.coerceAtLeast(0.005f)).roundToLong())
                .coerceAtLeast(0L)
            val snapped = snapTimelinePosition(
                candidateStartMs = rawStart,
                durationMs = currentEffectiveDurationMs,
                snapTargetsMs = currentSnapTargets,
                thresholdMs = currentSnapThreshold
            )
            if (snapped.snappedEdgeMs != null && snapped.snappedEdgeMs != lastSnapEdgeMs) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnHapticTick?.invoke()
            }
            lastSnapEdgeMs = snapped.snappedEdgeMs
            currentOnMovePreview?.invoke(currentOverlay.id, snapped.startMs, laneDir)
        },
        onDragEnd = { currentOnMoveCommit?.invoke(currentOverlay.id) }
    ) { isMovingTrack ->
        val hasSpeedWarp = remember(overlay.speedCurve, effectiveDurationMs, overlay.trimmedDurationMs) {
            abs(effectiveDurationMs - overlay.trimmedDurationMs) > 40L
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && canEdit && onTrimPreview != null) 16.dp else 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(18.dp)
                    .clip(shapes.xs)
                    .background(if (isSelected) colors.accentPurple else colors.surfaceControlPill)
            ) {
                Icon(
                    imageVector = Lucide.Layers,
                    contentDescription = "Overlay",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(11.dp)
                )
            }
            if (overlay.isMuted) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Lucide.VolumeX,
                    contentDescription = "Muted",
                    tint = colors.destructiveRed,
                    modifier = Modifier.size(11.dp)
                )
            }
            if (overlay.isLocked) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = "Locked",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(11.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = overlay.title,
                style = typography.microBadge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (hasSpeedWarp && widthDp > 76.dp) {
                val midSpeed = speedCurveEvaluator.interpolateSpeed(overlay.speedCurve, 0.5f)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = formatClipSpeedBadge(midSpeed),
                    style = typography.microBadge,
                    color = colors.accentPurple
                )
            }
        }

        if (overlay.keyframes.isNotEmpty()) {
            val ovScale = effectiveDurationMs.toFloat() / overlay.trimmedDurationMs.coerceAtLeast(1L).toFloat()
            KeyframeDiamondsOverlay(
                keyframes = overlay.keyframes,
                pixelsPerMs = pixelsPerMs * ovScale,
                diamondColor = colors.accentMagenta,
                modifier = Modifier.matchParentSize()
            )
        }

        if (isSelected && canEdit && !isMovingTrack && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    trimAnchorStartMs = currentOverlay.trimStartMs
                    trimAnchorEndMs = currentOverlay.trimEndMs
                    trimAnchorTimelineStartMs = currentOverlay.timelineStartMs
                    trimAnchorRatio = currentRatio
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * trimAnchorRatio).roundToLong()
                    val minAllowedStart = (trimAnchorStartMs - trimAnchorTimelineStartMs).coerceAtLeast(0L)
                    val candidateStart = (trimAnchorStartMs + deltaSourceMs)
                        .coerceIn(minAllowedStart, trimAnchorEndMs - VideoOverlay.MIN_DURATION_MS)
                    currentOnTrimPreview?.invoke(currentOverlay.id, candidateStart, null)
                    candidateStart
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentOverlay.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TimelineTrimHandle(
                isLeading = false,
                onDragStart = {
                    trimAnchorStartMs = currentOverlay.trimStartMs
                    trimAnchorEndMs = currentOverlay.trimEndMs
                    trimAnchorTimelineStartMs = currentOverlay.timelineStartMs
                    trimAnchorRatio = currentRatio
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * trimAnchorRatio).roundToLong()
                    val candidateEnd = (trimAnchorEndMs + deltaSourceMs)
                        .coerceIn(trimAnchorStartMs + VideoOverlay.MIN_DURATION_MS, currentOverlay.sourceDurationMs)
                    currentOnTrimPreview?.invoke(currentOverlay.id, null, candidateEnd)
                    candidateEnd
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentOverlay.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun KeyframeDiamondsOverlay(
    keyframes: List<LayerKeyframe>,
    pixelsPerMs: Float,
    diamondColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = 3.5.dp.toPx()
        val cy = size.height - 5.dp.toPx()
        keyframes.forEach { kf ->
            val cx = (kf.timeOffsetMs * pixelsPerMs).coerceIn(radius, (size.width - radius).coerceAtLeast(radius))
            val path = Path().apply {
                moveTo(cx, cy - radius)
                lineTo(cx + radius, cy)
                lineTo(cx, cy + radius)
                lineTo(cx - radius, cy)
                close()
            }
            drawPath(path = path, color = diamondColor)
        }
    }
}

@Composable
private fun TimelineAudioClipItem(
    audioClip: AudioClip,
    xPx: Int,
    yPx: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    heightDp: androidx.compose.ui.unit.Dp,
    pixelsPerMs: Float,
    isSelected: Boolean,
    snapTargetsMs: List<Long>,
    snapThresholdMs: Long,
    onClick: () -> Unit,
    onTrimPreview: ((audioId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimCommit: ((audioId: String) -> Unit)? = null,
    onMovePreview: ((audioId: String, newStartMs: Long, laneDirection: Int) -> Unit)? = null,
    onMoveCommit: ((audioId: String) -> Unit)? = null,
    onHapticTick: (() -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val currentAudio by rememberUpdatedState(audioClip)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentSnapTargets by rememberUpdatedState(snapTargetsMs)
    val currentSnapThreshold by rememberUpdatedState(snapThresholdMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnMovePreview by rememberUpdatedState(onMovePreview)
    val currentOnMoveCommit by rememberUpdatedState(onMoveCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    val barAccent = when {
        audioClip.isMuted -> colors.textDisabled
        audioClip.isSfx -> colors.accentMagenta
        else -> colors.accentPurple
    }

    var dragAnchorStartMs by remember(audioClip.id) { mutableStateOf(audioClip.startMs) }
    var trimAnchorStartMs by remember(audioClip.id) { mutableStateOf(audioClip.startMs) }
    var trimAnchorEndMs by remember(audioClip.id) { mutableStateOf(audioClip.endMs) }
    var trimAnchorSourceStartMs by remember(audioClip.id) { mutableStateOf(audioClip.sourceStartMs) }
    var lastSnapEdgeMs by remember(audioClip.id) { mutableStateOf<Long?>(null) }

    val canEdit = !audioClip.isLocked
    val handleExcludePx = if (isSelected && canEdit && onTrimPreview != null) with(density) { 16.dp.toPx() } else 0f
    val laneStepPx = with(density) { 32.dp.toPx() }

    DraggableTrackPillHost(
        itemKey = audioClip.id,
        xPx = xPx,
        yPx = yPx,
        widthDp = widthDp,
        heightDp = heightDp,
        excludeEdgePx = handleExcludePx,
        laneStepPx = laneStepPx,
        enabled = canEdit && onMovePreview != null,
        shape = shapes.sm,
        backgroundColor = colors.surfaceTimelineTrack,
        dragBackgroundColor = barAccent.copy(alpha = 0.22f),
        borderWidth = if (isSelected) 2.dp else 1.dp,
        borderColor = if (isSelected) barAccent else colors.borderSubtle,
        dragBorderColor = barAccent,
        onClick = onClick,
        onDragStartAnchor = {
            dragAnchorStartMs = currentAudio.startMs
            lastSnapEdgeMs = null
            currentOnHapticTick?.invoke()
        },
        onDragStep = { totalDeltaXPx, laneDir ->
            val rawStart = (dragAnchorStartMs + (totalDeltaXPx / currentPixelsPerMs.coerceAtLeast(0.005f)).roundToLong())
                .coerceAtLeast(0L)
            val snapped = snapTimelinePosition(
                candidateStartMs = rawStart,
                durationMs = currentAudio.durationMs,
                snapTargetsMs = currentSnapTargets,
                thresholdMs = currentSnapThreshold
            )
            if (snapped.snappedEdgeMs != null && snapped.snappedEdgeMs != lastSnapEdgeMs) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnHapticTick?.invoke()
            }
            lastSnapEdgeMs = snapped.snappedEdgeMs
            currentOnMovePreview?.invoke(currentAudio.id, snapped.startMs, laneDir)
        },
        onDragEnd = { currentOnMoveCommit?.invoke(currentAudio.id) }
    ) { isMovingTrack ->
        // Deterministic waveform bar pattern driven by audioClip.id and volume
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && onTrimPreview != null) 16.dp else 6.dp, vertical = 6.dp)
        ) {
            val barWidth = 2.dp.toPx()
            val barGap = 2.dp.toPx()
            val stride = barWidth + barGap
            val barCount = (size.width / stride).toInt().coerceAtLeast(1)
            val seedBase = audioClip.id.hashCode()
            val volScale = if (audioClip.isMuted) 0.12f else audioClip.volume.coerceIn(0.15f, 1.0f)

            for (i in 0 until barCount) {
                val hash = abs((seedBase * 31 + i * 17) xor (i * 13))
                val amp = (0.2f + (hash % 80) / 100f) * volScale
                val barHeight = (size.height * amp).coerceAtLeast(3.dp.toPx())
                val x = i * stride
                val y = (size.height - barHeight) / 2f
                drawRoundRect(
                    color = barAccent.copy(alpha = if (isSelected) 0.9f else 0.65f),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }

        // Audio clip title pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected && canEdit && onTrimPreview != null) 16.dp else 6.dp, top = 4.dp, end = 6.dp)
                .clip(shapes.xs)
                .background(colors.badgeScrim)
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = when {
                    audioClip.isMuted -> Lucide.VolumeX
                    audioClip.category == AudioCategory.EXTRACTED -> Lucide.AudioLines
                    audioClip.isSfx -> Lucide.Sparkles
                    else -> Lucide.Music
                },
                contentDescription = "Audio",
                tint = barAccent,
                modifier = Modifier.size(11.dp)
            )
            if (audioClip.isLocked) {
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = "Locked",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(10.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = audioClip.title,
                style = typography.microBadge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected && canEdit && !isMovingTrack && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    trimAnchorStartMs = currentAudio.startMs
                    trimAnchorEndMs = currentAudio.endMs
                    trimAnchorSourceStartMs = currentAudio.sourceStartMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val minStartBySource = (trimAnchorStartMs - trimAnchorSourceStartMs).coerceAtLeast(0L)
                    val candidateStart = (trimAnchorStartMs + deltaMs)
                        .coerceIn(minStartBySource, trimAnchorEndMs - AudioClip.MIN_DURATION_MS)
                    currentOnTrimPreview?.invoke(currentAudio.id, candidateStart, null)
                    candidateStart
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentAudio.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TimelineTrimHandle(
                isLeading = false,
                onDragStart = {
                    trimAnchorStartMs = currentAudio.startMs
                    trimAnchorEndMs = currentAudio.endMs
                    trimAnchorSourceStartMs = currentAudio.sourceStartMs
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val maxEnd = trimAnchorStartMs +
                        (currentAudio.sourceDurationMs - trimAnchorSourceStartMs)
                            .coerceAtLeast((trimAnchorEndMs - trimAnchorStartMs) + 2_000L)
                    val candidateEnd = (trimAnchorEndMs + deltaMs)
                        .coerceIn(trimAnchorStartMs + AudioClip.MIN_DURATION_MS, maxEnd)
                    currentOnTrimPreview?.invoke(currentAudio.id, null, candidateEnd)
                    candidateEnd
                },
                onDragEnd = { currentOnTrimCommit?.invoke(currentAudio.id) },
                onHapticStep = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnHapticTick?.invoke()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun DraggableTrackPillHost(
    itemKey: Any,
    xPx: Int,
    yPx: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    heightDp: androidx.compose.ui.unit.Dp,
    excludeEdgePx: Float,
    laneStepPx: Float,
    enabled: Boolean,
    shape: Shape,
    backgroundColor: Color,
    dragBackgroundColor: Color,
    borderWidth: androidx.compose.ui.unit.Dp,
    borderColor: Color,
    dragBorderColor: Color,
    onClick: () -> Unit,
    onDragStartAnchor: () -> Unit,
    onDragStep: (totalDeltaXPx: Float, laneDirection: Int) -> Unit,
    onDragEnd: () -> Unit,
    content: @Composable BoxScope.(isMovingTrack: Boolean) -> Unit
) {
    val currentXPx by rememberUpdatedState(xPx)
    val currentYPx by rememberUpdatedState(yPx)
    var isMovingTrack by remember(itemKey) { mutableStateOf(false) }
    var dragAnchorXPx by remember(itemKey) { mutableIntStateOf(xPx) }
    var dragAnchorYPx by remember(itemKey) { mutableIntStateOf(yPx) }
    var dragOffsetYPx by remember(itemKey) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    if (isMovingTrack) dragAnchorXPx else xPx,
                    if (isMovingTrack) dragAnchorYPx else yPx
                )
            }
            .zIndex(if (isMovingTrack) 10f else 0f)
            .width(widthDp)
            .height(heightDp)
            .clickable(onClick = onClick)
            .longPressTrackMove(
                key = itemKey,
                enabled = enabled,
                excludeEdgePx = excludeEdgePx,
                laneStepPx = laneStepPx,
                onDragStart = {
                    isMovingTrack = true
                    dragAnchorXPx = currentXPx
                    dragAnchorYPx = currentYPx
                    dragOffsetYPx = 0f
                    onDragStartAnchor()
                },
                onVisualOffsetY = { dragOffsetYPx = it },
                onDragStep = onDragStep,
                onDragEnd = {
                    isMovingTrack = false
                    dragOffsetYPx = 0f
                    onDragEnd()
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isMovingTrack) {
                        translationX = (xPx - dragAnchorXPx).toFloat()
                        translationY = (yPx - dragAnchorYPx).toFloat() + dragOffsetYPx
                        scaleX = 1.03f
                        scaleY = 1.03f
                    }
                }
                .clip(shape)
                .background(if (isMovingTrack) dragBackgroundColor else backgroundColor)
                .border(
                    width = if (isMovingTrack) 2.dp else borderWidth,
                    color = if (isMovingTrack) dragBorderColor else borderColor,
                    shape = shape
                )
        ) {
            content(isMovingTrack)
        }
    }
}

@Composable
private fun Modifier.longPressTrackMove(
    key: Any,
    enabled: Boolean,
    excludeEdgePx: Float,
    laneStepPx: Float,
    onDragStart: () -> Unit,
    onVisualOffsetY: (Float) -> Unit,
    onDragStep: (totalDeltaXPx: Float, laneDirection: Int) -> Unit,
    onDragEnd: () -> Unit
): Modifier {
    val haptic = LocalHapticFeedback.current
    val curEnabled by rememberUpdatedState(enabled)
    val curExcludePx by rememberUpdatedState(excludeEdgePx)
    val curLaneStepPx by rememberUpdatedState(laneStepPx)
    val curOnDragStart by rememberUpdatedState(onDragStart)
    val curOnVisualOffsetY by rememberUpdatedState(onVisualOffsetY)
    val curOnDragStep by rememberUpdatedState(onDragStep)
    val curOnDragEnd by rememberUpdatedState(onDragEnd)

    return this.pointerInput(key) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(requireUnconsumed = true)
                if (!curEnabled) continue
                if (curExcludePx > 0f &&
                    (down.position.x <= curExcludePx || down.position.x >= size.width - curExcludePx)
                ) {
                    continue
                }

                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                val longPressed = withTimeoutOrNull(longPressTimeout) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty() || pressed.size >= 2) {
                            return@withTimeoutOrNull false
                        }
                        val change = pressed.first()
                        if (change.isConsumed ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) {
                            return@withTimeoutOrNull false
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    true
                } ?: true

                if (!longPressed) continue

                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                curOnDragStart()

                var prevPos = down.position
                var totalDeltaX = 0f
                var stepDeltaY = 0f
                var finished = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            event.changes.forEach { it.consume() }
                            curOnVisualOffsetY(0f)
                            curOnDragEnd()
                            finished = true
                            break
                        }
                        val change = pressed.first()
                        val delta = change.position - prevPos
                        prevPos = change.position
                        change.consume()

                        totalDeltaX += delta.x
                        stepDeltaY += delta.y

                        val thresholdY = curLaneStepPx
                        val laneDir = when {
                            stepDeltaY <= -thresholdY -> -1
                            stepDeltaY >= thresholdY -> 1
                            else -> 0
                        }
                        if (laneDir != 0) {
                            stepDeltaY = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        curOnVisualOffsetY(if (thresholdY >= Float.MAX_VALUE / 2f) 0f else stepDeltaY)
                        curOnDragStep(totalDeltaX, laneDir)
                    }
                } finally {
                    if (!finished) {
                        curOnVisualOffsetY(0f)
                        curOnDragEnd()
                    }
                }
            }
        }
    }
}

private data class TimelineSnapResult(
    val startMs: Long,
    val snappedEdgeMs: Long?
)

private fun snapTimelinePosition(
    candidateStartMs: Long,
    durationMs: Long,
    snapTargetsMs: List<Long>,
    thresholdMs: Long
): TimelineSnapResult {
    if (thresholdMs <= 0L || snapTargetsMs.isEmpty()) {
        return TimelineSnapResult(candidateStartMs, null)
    }
    var bestStart = candidateStartMs
    var bestDist = thresholdMs + 1L
    var snappedEdge: Long? = null

    val candidateEndMs = candidateStartMs + durationMs
    for (target in snapTargetsMs) {
        val distStart = abs(candidateStartMs - target)
        if (distStart <= thresholdMs && distStart < bestDist) {
            bestDist = distStart
            bestStart = target
            snappedEdge = target
        }
        val distEnd = abs(candidateEndMs - target)
        if (distEnd <= thresholdMs && distEnd < bestDist && target >= durationMs) {
            bestDist = distEnd
            bestStart = target - durationMs
            snappedEdge = target
        }
    }
    return TimelineSnapResult(bestStart.coerceAtLeast(0L), snappedEdge)
}

private fun <T> packIntoLanes(
    items: List<T>,
    laneProvider: (T) -> Int = { 0 },
    rangeProvider: (T) -> Pair<Long, Long>
): List<List<T>> {
    if (items.isEmpty()) return emptyList()
    return items
        .groupBy { laneProvider(it).coerceAtLeast(0) }
        .entries
        .sortedBy { it.key }
        .map { it.value }
        .flatMap { group ->
            val sorted = group.sortedBy { rangeProvider(it).first }
            val lanes = ArrayList<MutableList<T>>()
            val laneEnds = ArrayList<Long>()
            for (item in sorted) {
                val (start, end) = rangeProvider(item)
                var placed = false
                for (i in lanes.indices) {
                    if (start >= laneEnds[i]) {
                        lanes[i].add(item)
                        laneEnds[i] = end
                        placed = true
                        break
                    }
                }
                if (!placed) {
                    lanes.add(mutableListOf(item))
                    laneEnds.add(end)
                }
            }
            lanes
        }
}

@Composable
private fun CenterPlayheadOverlay(
    playheadWidthDp: androidx.compose.ui.unit.Dp,
    playheadColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val centerX = size.width / 2f
        val lineWidthPx = playheadWidthDp.toPx()
        val capHalfWidth = 4.dp.toPx()
        val capHeight = 6.dp.toPx()

        val capPath = Path().apply {
            moveTo(centerX - capHalfWidth, 0f)
            lineTo(centerX + capHalfWidth, 0f)
            lineTo(centerX, capHeight)
            close()
        }
        drawPath(path = capPath, color = playheadColor)
        drawLine(
            color = playheadColor,
            start = Offset(centerX, 0f),
            end = Offset(centerX, size.height),
            strokeWidth = lineWidthPx
        )
    }
}

private fun pickRulerStepMs(pixelsPerMs: Float, minSpacingPx: Float): Long {
    val candidates = longArrayOf(200L, 500L, 1_000L, 2_000L, 5_000L, 10_000L, 15_000L, 30_000L, 60_000L)
    for (step in candidates) {
        if (step * pixelsPerMs >= minSpacingPx) {
            return step
        }
    }
    return candidates.last()
}

private fun Float.floorToMultiple(step: Long): Long {
    val raw = toLong()
    val rem = raw % step
    return if (rem == 0L) raw else raw - rem
}

private fun Float.ceilToMultiple(step: Long): Long {
    val raw = toLong()
    val rem = raw % step
    return if (rem == 0L) raw else raw + (step - rem)
}

private fun formatRulerTime(ms: Long): String {
    if (ms <= 0L) return "0s"
    if (ms < 1_000L) {
        val tenths = ms / 100L
        return "0.${tenths}s"
    }
    val totalSeconds = ms / 1_000L
    val remTenths = (ms % 1_000L) / 100L
    return when {
        totalSeconds < 60L && remTenths == 0L -> "${totalSeconds}s"
        totalSeconds < 60L -> "${totalSeconds}.${remTenths}s"
        else -> {
            val mins = totalSeconds / 60L
            val secs = (totalSeconds % 60L).toString().padStart(2, '0')
            "$mins:$secs"
        }
    }
}

private fun Modifier.unboundedTimelineTrack(
    centerOffsetPx: Float,
    minTrackWidthPx: Int
): Modifier = this
    .fillMaxSize()
    .layout { measurable, constraints ->
        val targetMinWidth = minTrackWidthPx.coerceAtLeast(constraints.maxWidth)
        val unconstrained = constraints.copy(
            minWidth = targetMinWidth,
            maxWidth = Constraints.Infinity
        )
        val placeable = measurable.measure(unconstrained)
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(0, 0)
        }
    }
    .graphicsLayer { translationX = centerOffsetPx }

private fun formatClipSpeedBadge(speed: Float): String {
    val tenths = (speed * 10f).roundToInt()
    val whole = tenths / 10
    val frac = abs(tenths % 10)
    return if (frac == 0) "${whole}x" else "${whole}.${frac}x"
}
