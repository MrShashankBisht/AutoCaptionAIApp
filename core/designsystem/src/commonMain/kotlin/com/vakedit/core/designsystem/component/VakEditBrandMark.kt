package com.vakedit.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * VakEdit Option 4 Refined brand mark (cinema blade + 3 stacked caption/waveform bars forming a geometric V)
 * drawn from the Figma Brand & Token Foundation (`Brand/VakEditMark`, viewBox 140x120).
 */
@Composable
fun VakEditMark(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 140f
        val sy = size.height / 120f

        val bladePath = Path().apply {
            moveTo(9f * sx, 11f * sy)
            cubicTo(8f * sx, 8.5f * sy, 9.5f * sx, 7f * sy, 12f * sx, 7f * sy)
            lineTo(38f * sx, 7f * sy)
            cubicTo(40f * sx, 7f * sy, 41.5f * sx, 8f * sy, 42.5f * sx, 10f * sy)
            lineTo(72f * sx, 109f * sy)
            cubicTo(73f * sx, 111.5f * sy, 71.5f * sx, 113f * sy, 69f * sx, 113f * sy)
            lineTo(48f * sx, 113f * sy)
            cubicTo(46f * sx, 113f * sy, 44.5f * sx, 112f * sy, 43.5f * sx, 110f * sy)
            close()
        }
        drawPath(
            path = bladePath,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White,
                    0.54f to Color.White,
                    0.55f to Color(0xFFDFE3F5),
                    1.0f to Color(0xFFDFE3F5)
                ),
                start = Offset(10f * sx, 8f * sy),
                end = Offset(64f * sx, 112f * sy)
            )
        )

        val topBarPath = Path().apply {
            moveTo(102f * sx, 9f * sy)
            cubicTo(103.5f * sx, 7.5f * sy, 105.5f * sx, 7f * sy, 107.5f * sx, 7f * sy)
            lineTo(127f * sx, 7f * sy)
            cubicTo(130f * sx, 7f * sy, 132f * sx, 10f * sy, 130.5f * sx, 13f * sy)
            lineTo(121.5f * sx, 31f * sy)
            cubicTo(120.5f * sx, 33f * sy, 118.5f * sx, 34f * sy, 116f * sx, 34f * sy)
            lineTo(95.5f * sx, 34f * sy)
            cubicTo(92.5f * sx, 34f * sy, 90.5f * sx, 31f * sy, 92f * sx, 28f * sy)
            close()
        }
        drawPath(
            path = topBarPath,
            brush = Brush.linearGradient(
                colors = listOf(Color.White, Color(0xFFD5D8FF)),
                start = Offset(98f * sx, 8f * sy),
                end = Offset(132f * sx, 35f * sy)
            )
        )

        val midBarPath = Path().apply {
            moveTo(86f * sx, 43f * sy)
            cubicTo(87f * sx, 41f * sy, 89f * sx, 40f * sy, 91.5f * sx, 40f * sy)
            lineTo(111.5f * sx, 40f * sy)
            cubicTo(114.5f * sx, 40f * sy, 116.5f * sx, 43f * sy, 115f * sx, 46f * sy)
            lineTo(106f * sx, 64f * sy)
            cubicTo(105f * sx, 66f * sy, 103f * sx, 67f * sy, 100.5f * sx, 67f * sy)
            lineTo(80f * sx, 67f * sy)
            cubicTo(77f * sx, 67f * sy, 75f * sx, 64f * sy, 76.5f * sx, 61f * sy)
            close()
        }
        drawPath(
            path = midBarPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF7A78FF), Color(0xFFAC62DF)),
                start = Offset(82f * sx, 42f * sy),
                end = Offset(116f * sx, 68f * sy)
            )
        )

        val bottomBarPath = Path().apply {
            moveTo(72f * sx, 77f * sy)
            cubicTo(73f * sx, 75f * sy, 75f * sx, 74f * sy, 77.5f * sx, 74f * sy)
            lineTo(96f * sx, 74f * sy)
            cubicTo(99f * sx, 74f * sy, 101f * sx, 77f * sy, 99.5f * sx, 80f * sy)
            lineTo(87.5f * sx, 107f * sy)
            cubicTo(86f * sx, 110f * sy, 81.5f * sx, 110f * sy, 80f * sx, 107f * sy)
            lineTo(70.5f * sx, 82f * sy)
            cubicTo(70f * sx, 80f * sy, 70.5f * sx, 78.5f * sy, 72f * sx, 77f * sy)
            close()
        }
        drawPath(
            path = bottomBarPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFE478FF), Color(0xFFDC4CBD)),
                start = Offset(71f * sx, 75f * sy),
                end = Offset(101f * sx, 111f * sy)
            )
        )
    }
}

/**
 * VakEdit Dark Studio App Icon container matching Figma `Brand/VakEditAppIcon` (Theme=Dark).
 */
@Composable
fun VakEditAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    cornerRadius: Dp = 6.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1C1C24), Color(0xFF0A0A0F))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xD97A78FF),
                        Color(0x8CE478FF),
                        Color(0xD97A78FF)
                    )
                ),
                shape = shape
            )
            .padding(size * 0.16f)
    ) {
        VakEditMark(modifier = Modifier.fillMaxSize())
    }
}
