package com.weshot.feature.editor.canvas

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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.VolumeX
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.LayerKeyframe
import com.weshot.core.domain.model.TextLayer
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoOverlay
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.feature.editor.util.toImageBitmapOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    selectedAudioClipId: String? = null,
    onSelectClip: (String?) -> Unit = {},
    onSelectOverlay: (String?) -> Unit = {},
    onSelectTextLayer: (String?) -> Unit = {},
    onSelectAudioClip: (String?) -> Unit = {},
    onTrimClipPreview: (clipId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit = { _, _, _ -> },
    onTrimClipCommit: (clipId: String) -> Unit = {},
    onTrimOverlayPreview: ((overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit)? = null,
    onTrimOverlayCommit: ((overlayId: String) -> Unit)? = null,
    onTrimTextLayerPreview: ((layerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimTextLayerCommit: ((layerId: String) -> Unit)? = null,
    onTrimAudioPreview: ((audioId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimAudioCommit: ((audioId: String) -> Unit)? = null,
    onAddClipClick: (() -> Unit)? = null,
    onTransitionClick: ((leftClipId: String, rightClipId: String) -> Unit)? = null,
    onHapticTick: (() -> Unit)? = null,
    frameExtractor: FrameExtractorPort? = null,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase = remember { EvaluateSpeedCurveUseCase() }
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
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

    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentTotalDurationMs by rememberUpdatedState(totalDurationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnPixelsPerMsChange by rememberUpdatedState(onPixelsPerMsChange)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)

    val centerOffsetPx = (viewportWidthPx / 2f) - (positionMs * pixelsPerMs)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .clipToBounds()
            .onSizeChanged { viewportWidthPx = it.width.toFloat() }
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

            // 2. Synchronized Text overlay track (T pills)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.timelineTextTrackHeight)
                    .graphicsLayer { translationX = centerOffsetPx }
            ) {
                project.textLayers.forEach { layer ->
                    val xPx = (layer.startMs * pixelsPerMs).roundToInt()
                    val minPillPx = with(density) { 44.dp.toPx() }
                    val widthPx = ((layer.endMs - layer.startMs) * pixelsPerMs).coerceAtLeast(minPillPx)
                    val isSelected = layer.id == selectedTextLayerId

                    TimelineTextPill(
                        layer = layer,
                        widthDp = with(density) { widthPx.toDp() },
                        isSelected = isSelected,
                        pixelsPerMs = pixelsPerMs,
                        maxTimelineMs = totalDurationMs.coerceAtLeast(layer.endMs),
                        onClick = { onSelectTextLayer(if (isSelected) null else layer.id) },
                        onTrimPreview = onTrimTextLayerPreview,
                        onTrimCommit = onTrimTextLayerCommit,
                        onHapticTick = onHapticTick,
                        modifier = Modifier.offset { IntOffset(xPx, 0) }
                    )
                }
            }

            // 3. Video Overlays track (multi-lane if overlapping)
            if (project.videoOverlays.isNotEmpty()) {
                val overlayLanes = remember(project.videoOverlays) {
                    packIntoLanes(project.videoOverlays) { it.timelineStartMs to it.timelineEndMs }
                }
                val minOverlayWidthPx = with(density) { 48.dp.toPx() }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    overlayLanes.forEach { lane ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .graphicsLayer { translationX = centerOffsetPx }
                        ) {
                            lane.forEach { overlay ->
                                val xPx = (overlay.timelineStartMs * pixelsPerMs).roundToInt()
                                val widthPx = (overlay.trimmedDurationMs * pixelsPerMs).coerceAtLeast(minOverlayWidthPx)
                                val isSelected = overlay.id == selectedOverlayId
                                TimelineVideoOverlayPill(
                                    overlay = overlay,
                                    widthDp = with(density) { widthPx.toDp() },
                                    pixelsPerMs = pixelsPerMs,
                                    isSelected = isSelected,
                                    onClick = { onSelectOverlay(if (isSelected) null else overlay.id) },
                                    onTrimPreview = onTrimOverlayPreview,
                                    onTrimCommit = onTrimOverlayCommit,
                                    onHapticTick = onHapticTick,
                                    modifier = Modifier.offset { IntOffset(xPx, 0) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Video clip filmstrip track + transition badges + add slot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.timelineVideoTrackHeight)
                    .graphicsLayer { translationX = centerOffsetPx }
            ) {
                val minClipWidthPx = with(density) { 36.dp.toPx() }
                clipLayouts.forEachIndexed { index, layout ->
                    val xPx = (layout.startMs * pixelsPerMs).roundToInt()
                    val widthPx = (layout.effectiveDurationMs * pixelsPerMs).coerceAtLeast(minClipWidthPx)
                    val isSelected = layout.clip.id == selectedClipId

                    TimelineVideoClipItem(
                        clip = layout.clip,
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
                        onHapticTick = onHapticTick,
                        modifier = Modifier.offset { IntOffset(xPx, 0) }
                    )

                    if (index < clipLayouts.lastIndex && onTransitionClick != null) {
                        val boundaryX = ((layout.startMs + layout.effectiveDurationMs) * pixelsPerMs).roundToInt()
                        val badgeHalfPx = with(density) { 11.dp.toPx().roundToInt() }
                        val nextClip = clipLayouts[index + 1].clip
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset { IntOffset(boundaryX - badgeHalfPx, 0) }
                                .align(Alignment.CenterStart)
                                .size(22.dp)
                                .clip(WeshotTheme.shapes.xs)
                                .background(colors.surfaceLightModal)
                                .border(1.dp, colors.backgroundPrimary, WeshotTheme.shapes.xs)
                                .clickable { onTransitionClick(layout.clip.id, nextClip.id) }
                        ) {
                            Icon(
                                imageVector = Lucide.ArrowLeftRight,
                                contentDescription = "Transition",
                                tint = colors.textOnLight,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                if (onAddClipClick != null) {
                    val endX = (totalDurationMs * pixelsPerMs).roundToInt() +
                        with(density) { 12.dp.toPx().roundToInt() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(endX, 0) }
                            .align(Alignment.CenterStart)
                            .size(32.dp)
                            .clip(WeshotTheme.shapes.circle)
                            .background(colors.surfaceCard)
                            .border(1.dp, colors.borderSubtle, WeshotTheme.shapes.circle)
                            .clickable(onClick = onAddClipClick)
                    ) {
                        Icon(
                            imageVector = Lucide.Plus,
                            contentDescription = "Add clip",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 5. Multi-lane Audio waveform tracks beneath video track
            val audioLanes = remember(project.audioClips) {
                if (project.audioClips.isEmpty()) listOf(emptyList())
                else packIntoLanes(project.audioClips) { it.startMs to it.endMs }
            }
            val minAudioWidthPx = with(density) { 48.dp.toPx() }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                audioLanes.forEach { lane ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(spacing.timelineAudioTrackHeight)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.surfaceTimelineTrack.copy(alpha = 0.45f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationX = centerOffsetPx }
                        ) {
                            lane.forEach { audio ->
                                val xPx = (audio.startMs * pixelsPerMs).roundToInt()
                                val widthPx = (audio.durationMs * pixelsPerMs).coerceAtLeast(minAudioWidthPx)
                                val isSelected = audio.id == selectedAudioClipId

                                TimelineAudioClipItem(
                                    audioClip = audio,
                                    widthDp = with(density) { widthPx.toDp() },
                                    pixelsPerMs = pixelsPerMs,
                                    isSelected = isSelected,
                                    onClick = { onSelectAudioClip(if (isSelected) null else audio.id) },
                                    onTrimPreview = onTrimAudioPreview,
                                    onTrimCommit = onTrimAudioCommit,
                                    onHapticTick = onHapticTick,
                                    modifier = Modifier.offset { IntOffset(xPx, 0) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Center-fixed vertical white playhead line across all tracks
        CenterPlayheadOverlay(
            playheadWidthDp = spacing.timelinePlayheadWidth,
            playheadColor = colors.borderWhite,
            modifier = Modifier.matchParentSize()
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
    val colors = WeshotTheme.colors
    val typography = WeshotTheme.typography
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
    widthDp: androidx.compose.ui.unit.Dp,
    isSelected: Boolean,
    pixelsPerMs: Float,
    maxTimelineMs: Long,
    onClick: () -> Unit,
    onTrimPreview: ((layerId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)?,
    onTrimCommit: ((layerId: String) -> Unit)?,
    onHapticTick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography
    val haptic = LocalHapticFeedback.current

    val currentLayer by rememberUpdatedState(layer)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentMaxTimelineMs by rememberUpdatedState(maxTimelineMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(shapes.sm)
            .background(
                if (isSelected) colors.accentPurple.copy(alpha = 0.22f)
                else colors.surfaceTimelineTrack
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.sm
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && onTrimPreview != null) 14.dp else 8.dp)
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

        if (isSelected && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateStart = (currentLayer.startMs + deltaMs)
                        .coerceIn(0L, currentLayer.endMs - TextLayer.MIN_DURATION_MS)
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val upperBound = maxOf(currentMaxTimelineMs, currentLayer.endMs + 2_000L)
                    val candidateEnd = (currentLayer.endMs + deltaMs)
                        .coerceIn(currentLayer.startMs + TextLayer.MIN_DURATION_MS, upperBound)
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
    effectiveDurationMs: Long,
    widthPx: Float,
    pixelsPerMs: Float,
    isSelected: Boolean,
    frameExtractor: FrameExtractorPort?,
    speedCurveEvaluator: EvaluateSpeedCurveUseCase,
    onClick: () -> Unit,
    onTrimPreview: (newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit,
    onTrimCommit: () -> Unit,
    onHapticTick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val shapes = WeshotTheme.shapes
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val widthDp = with(density) { widthPx.toDp() }
    val slotWidthPx = with(density) { 42.dp.toPx() }
    val slotCount = ceil((widthPx / slotWidthPx).toDouble()).toInt().coerceIn(1, 24)
    val fetchBucketCount = ((slotCount + 1) / 2 * 2).coerceIn(2, 16)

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
    val currentEffectiveDurationMs by rememberUpdatedState(effectiveDurationMs)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    val effectiveToSourceRatio = remember(clip.sourceTrimmedDurationMs, effectiveDurationMs) {
        clip.sourceTrimmedDurationMs.toDouble() / effectiveDurationMs.coerceAtLeast(1L).toDouble()
    }
    val currentRatio by rememberUpdatedState(effectiveToSourceRatio)

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .clickable(onClick = onClick)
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

        // Speed badge indicator when clip uses non-1x speed curve
        val hasSpeedWarp = remember(clip.speedCurve, speedCurveEvaluator) {
            abs(speedCurveEvaluator.calculateEffectiveDurationMs(clip) - clip.sourceTrimmedDurationMs) > 40L
        }
        if (hasSpeedWarp && widthDp > 56.dp) {
            val midSpeed = speedCurveEvaluator.interpolateSpeed(clip.speedCurve, 0.5f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = if (isSelected) 16.dp else 6.dp, bottom = 4.dp)
                    .clip(shapes.xs)
                    .background(colors.badgeScrim)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = formatClipSpeedBadge(midSpeed),
                    style = WeshotTheme.typography.microBadge,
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

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, colors.accentPurple, shapes.sm)
            )

            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * currentRatio).roundToLong()
                    val candidateStart = (currentClip.trimStartMs + deltaSourceMs)
                        .coerceIn(0L, currentClip.trimEndMs - VideoClip.MIN_CLIP_DURATION_MS)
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaSourceMs = ((totalDeltaPx / currentPixelsPerMs) * currentRatio).roundToLong()
                    val candidateEnd = (currentClip.trimEndMs + deltaSourceMs)
                        .coerceIn(
                            currentClip.trimStartMs + VideoClip.MIN_CLIP_DURATION_MS,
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

@Composable
private fun TimelineTrimHandle(
    isLeading: Boolean,
    onDragStart: () -> Unit,
    onDeltaPx: (totalDeltaPx: Float) -> Long,
    onDragEnd: () -> Unit,
    onHapticStep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val handleShape = if (isLeading) {
        RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
    } else {
        RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
            .clip(handleShape)
            .background(colors.accentPurple)
            .pointerInput(isLeading) {
                var accumulatedDeltaPx = 0f
                var lastTickBucket = Long.MIN_VALUE
                detectHorizontalDragGestures(
                    onDragStart = {
                        accumulatedDeltaPx = 0f
                        lastTickBucket = Long.MIN_VALUE
                        onDragStart()
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDeltaPx += dragAmount
                        val snappedMs = onDeltaPx(accumulatedDeltaPx)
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
                .clip(WeshotTheme.shapes.pill)
                .background(colors.borderWhite)
        )
    }
}

@Composable
private fun TimelineVideoOverlayPill(
    overlay: VideoOverlay,
    widthDp: androidx.compose.ui.unit.Dp,
    pixelsPerMs: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTrimPreview: ((overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) -> Unit)?,
    onTrimCommit: ((overlayId: String) -> Unit)?,
    onHapticTick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography
    val haptic = LocalHapticFeedback.current

    val currentOverlay by rememberUpdatedState(overlay)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(shapes.sm)
            .background(
                if (isSelected) colors.accentPurple.copy(alpha = 0.28f)
                else colors.surfaceCard
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.sm
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && onTrimPreview != null) 14.dp else 8.dp)
        ) {
            Icon(
                imageVector = if (overlay.isMuted) Lucide.VolumeX else Lucide.Film,
                contentDescription = null,
                tint = if (isSelected) colors.accentPurple else colors.textSecondary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = overlay.title,
                style = typography.microBadge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (overlay.keyframes.isNotEmpty()) {
            KeyframeDiamondsOverlay(
                keyframes = overlay.keyframes,
                pixelsPerMs = pixelsPerMs,
                diamondColor = colors.accentMagenta,
                modifier = Modifier.matchParentSize()
            )
        }

        if (isSelected && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateStart = (currentOverlay.trimStartMs + deltaMs)
                        .coerceIn(0L, currentOverlay.trimEndMs - VideoOverlay.MIN_DURATION_MS)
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateEnd = (currentOverlay.trimEndMs + deltaMs)
                        .coerceIn(currentOverlay.trimStartMs + VideoOverlay.MIN_DURATION_MS, currentOverlay.sourceDurationMs)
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
    widthDp: androidx.compose.ui.unit.Dp,
    pixelsPerMs: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTrimPreview: ((audioId: String, newStartMs: Long?, newEndMs: Long?) -> Unit)? = null,
    onTrimCommit: ((audioId: String) -> Unit)? = null,
    onHapticTick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography
    val haptic = LocalHapticFeedback.current

    val currentAudio by rememberUpdatedState(audioClip)
    val currentPixelsPerMs by rememberUpdatedState(pixelsPerMs)
    val currentOnTrimPreview by rememberUpdatedState(onTrimPreview)
    val currentOnTrimCommit by rememberUpdatedState(onTrimCommit)
    val currentOnHapticTick by rememberUpdatedState(onHapticTick)

    val barAccent = when {
        audioClip.isMuted -> colors.textDisabled
        audioClip.isSfx -> colors.accentMagenta
        else -> colors.accentPurple
    }

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(shapes.sm)
            .background(colors.surfaceTimelineTrack)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) barAccent else colors.borderSubtle,
                shape = shapes.sm
            )
            .clickable(onClick = onClick)
    ) {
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
                .padding(start = if (isSelected && onTrimPreview != null) 16.dp else 6.dp, top = 4.dp, end = 6.dp)
                .clip(shapes.xs)
                .background(colors.badgeScrim)
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = when {
                    audioClip.isMuted -> Lucide.VolumeX
                    audioClip.isSfx -> Lucide.Sparkles
                    else -> Lucide.Music
                },
                contentDescription = null,
                tint = barAccent,
                modifier = Modifier.size(10.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = audioClip.title,
                style = typography.microBadge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected && onTrimPreview != null) {
            TimelineTrimHandle(
                isLeading = true,
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val candidateStart = (currentAudio.startMs + deltaMs)
                        .coerceIn(0L, currentAudio.endMs - AudioClip.MIN_DURATION_MS)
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnHapticTick?.invoke()
                },
                onDeltaPx = { totalDeltaPx ->
                    val deltaMs = (totalDeltaPx / currentPixelsPerMs).roundToLong()
                    val maxEnd = currentAudio.startMs +
                        (currentAudio.sourceDurationMs - currentAudio.sourceStartMs).coerceAtLeast(currentAudio.durationMs + 2_000L)
                    val candidateEnd = (currentAudio.endMs + deltaMs)
                        .coerceIn(currentAudio.startMs + AudioClip.MIN_DURATION_MS, maxEnd)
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

private fun <T> packIntoLanes(
    items: List<T>,
    rangeProvider: (T) -> Pair<Long, Long>
): List<List<T>> {
    if (items.isEmpty()) return emptyList()
    val sorted = items.sortedBy { rangeProvider(it).first }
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
    return lanes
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

private fun formatClipSpeedBadge(speed: Float): String {
    val tenths = (speed * 10f).roundToInt()
    val whole = tenths / 10
    val frac = abs(tenths % 10)
    return if (frac == 0) "${whole}x" else "${whole}.${frac}x"
}
