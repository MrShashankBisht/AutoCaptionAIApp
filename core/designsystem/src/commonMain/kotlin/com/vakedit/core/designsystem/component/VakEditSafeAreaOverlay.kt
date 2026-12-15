package com.vakedit.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.theme.VakEditTheme

enum class SafeAreaPlatform(val label: String) {
    SHORTS_AND_REELS("Shorts / Reels Safe Area")
}

@Composable
fun previewVakEditSafeAreaOverlay() {

}

/**
 * Toggleable 9:16 social safe-zone overlay (YouTube Shorts & Instagram Reels)
 * rendered over the video preview canvas (Figma Frame 6 Settings toggle).
 */
@Composable
fun VakEditSafeAreaOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    platform: SafeAreaPlatform = SafeAreaPlatform.SHORTS_AND_REELS
) {
    if (!visible) return

    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography

    val dangerTint = colors.destructiveRed.copy(alpha = 0.14f)
    val safeBorderColor = colors.accentPurple.copy(alpha = 0.85f)
    val guideLineColor = colors.borderWhite.copy(alpha = 0.45f)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val topMargin = h * 0.12f
            val bottomMargin = h * 0.22f
            val rightMargin = w * 0.17f
            val leftMargin = w * 0.04f

            // Top header / status bar danger band
            drawRect(
                color = dangerTint,
                topLeft = Offset.Zero,
                size = Size(w, topMargin)
            )

            // Bottom captions / audio bar danger band
            drawRect(
                color = dangerTint,
                topLeft = Offset(0f, h - bottomMargin),
                size = Size(w, bottomMargin)
            )

            // Right engagement action stack (Like / Comment / Share)
            drawRect(
                color = dangerTint,
                topLeft = Offset(w - rightMargin, h * 0.42f),
                size = Size(rightMargin, h - bottomMargin - h * 0.42f)
            )

            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            // Safe area bounding box
            drawRect(
                color = safeBorderColor,
                topLeft = Offset(leftMargin, topMargin),
                size = Size(w - leftMargin - rightMargin, h - topMargin - bottomMargin),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = dashEffect)
            )

            // Subtle vertical & horizontal center crosshairs
            drawLine(
                color = guideLineColor,
                start = Offset(w / 2f, topMargin),
                end = Offset(w / 2f, h - bottomMargin),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = guideLineColor,
                start = Offset(leftMargin, h / 2f),
                end = Offset(w - rightMargin, h / 2f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
        }

        Text(
            text = platform.label,
            style = typography.microBadge,
            color = colors.textPrimary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = spacing.sm, top = spacing.sm)
                .clip(shapes.lg)
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = spacing.sm, vertical = spacing.xs)
        )
    }
}
