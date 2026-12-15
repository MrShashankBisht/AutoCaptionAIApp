package com.vakedit.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditColors
import com.vakedit.core.designsystem.theme.VakEditTheme
import kotlin.math.roundToInt

/**
 * Sleek dark-theme parameter slider matching Figma Frame 10 (`Align` / Size, Spacing, Line Height)
 * and Frame 7 (`Filter` intensity).
 *
 * Supports tap-to-seek, continuous horizontal drag with [onValueChangeFinished] commit hook,
 * and **double-tap to reset** to [defaultValue] with haptic feedback.
 */
@Composable
fun VakEditLabeledSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    defaultValue: Float = valueRange.start,
    label: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueFormatter: (Float) -> String = ::formatDefaultSliderValue
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography
    val haptic = LocalHapticFeedback.current

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValue by rememberUpdatedState(value)

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    fun mapOffsetToValue(xPx: Float): Float {
        if (trackWidthPx <= 0f) return currentValue
        val fraction = (xPx / trackWidthPx).coerceIn(0f, 1f)
        return valueRange.start + fraction * span
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
    ) {
        if (leadingIcon != null || label != null) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.width(spacing.sliderLabelWidth)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = label,
                        tint = if (enabled) colors.textPrimary else colors.textDisabled,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (label != null) {
                    Text(
                        text = label,
                        style = typography.labelMedium,
                        color = if (enabled) colors.textPrimary else colors.textDisabled,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(spacing.sm))
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(enabled, valueRange, defaultValue) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnValueChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                            currentOnFinished?.invoke()
                        },
                        onTap = { offset ->
                            currentOnValueChange(mapOffsetToValue(offset.x))
                            currentOnFinished?.invoke()
                        }
                    )
                }
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            currentOnValueChange(mapOffsetToValue(offset.x))
                        },
                        onDragEnd = {
                            currentOnFinished?.invoke()
                        },
                        onDragCancel = {
                            currentOnFinished?.invoke()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            currentOnValueChange(mapOffsetToValue(change.position.x))
                        }
                    )
                }
        ) {
            val activeBrush = remember(enabled, colors) {
                if (enabled) {
                    Brush.horizontalGradient(VakEditColors.SliderGradientStops)
                } else {
                    Brush.horizontalGradient(listOf(colors.textDisabled, colors.textDisabled))
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val trackHeightPx = spacing.sliderTrackHeight.toPx()
                val thumbRadiusPx = spacing.sliderThumbSize.toPx() / 2f
                val centerY = size.height / 2f
                val usableWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                val thumbCenterX = thumbRadiusPx + usableWidth * normalized
                val cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

                // Inactive track
                drawRoundRect(
                    color = colors.sliderTrackInactive,
                    topLeft = Offset(0f, centerY - trackHeightPx / 2f),
                    size = Size(size.width, trackHeightPx),
                    cornerRadius = cornerRadius
                )

                // Active gradient fill
                if (thumbCenterX > 0f) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(0f, centerY - trackHeightPx / 2f),
                        size = Size(thumbCenterX.coerceAtMost(size.width), trackHeightPx),
                        cornerRadius = cornerRadius
                    )
                }

                // Subtle thumb halo + crisp magenta thumb
                val thumbColor = if (enabled) colors.accentMagenta else colors.textDisabled
                drawCircle(
                    color = thumbColor.copy(alpha = 0.22f),
                    radius = thumbRadiusPx * 1.45f,
                    center = Offset(thumbCenterX, centerY)
                )
                drawCircle(
                    color = thumbColor,
                    radius = thumbRadiusPx,
                    center = Offset(thumbCenterX, centerY)
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (enabled) 0.9f else 0.4f),
                    radius = thumbRadiusPx * 0.35f,
                    center = Offset(thumbCenterX, centerY)
                )
            }
        }

        Spacer(modifier = Modifier.width(spacing.sm))

        Text(
            text = valueFormatter(value),
            style = typography.labelMedium,
            color = if (enabled) colors.textPrimary else colors.textDisabled,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(42.dp)
        )
    }
}

private fun formatDefaultSliderValue(value: Float): String {
    val tenths = (value * 10f).roundToInt()
    val whole = tenths / 10
    val frac = kotlin.math.abs(tenths % 10)
    return "$whole.$frac"
}
