package com.vakedit.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Full-screen modal loader overlay that holds user interaction while resources
 * are busy (loading assets, applying filters, updating crop, reloading timeline, or saving).
 */
@Composable
fun BlockingLoaderOverlay(
    visible: Boolean,
    message: String = "Loading...",
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(140)),
        modifier = modifier.fillMaxSize()
    ) {
        val transition = rememberInfiniteTransition(label = "blocking_loader_spin")
        val rotationDeg by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "blocking_loader_angle"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(colors.backgroundPrimary.copy(alpha = 0.68f))
                .pointerInput(Unit) {
                    // Consume all pointer events so the user cannot interact while resources are busy.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.md),
                modifier = Modifier
                    .widthIn(min = 160.dp, max = 260.dp)
                    .clip(shapes.lg)
                    .background(colors.surfaceElevated.copy(alpha = 0.96f))
                    .border(1.dp, colors.borderSubtle, shapes.lg)
                    .padding(horizontal = spacing.xl, vertical = spacing.lg)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp)
                ) {
                    CircularProgressIndicator(
                        color = colors.accentPurple.copy(alpha = 0.3f),
                        trackColor = colors.surfaceCard,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(46.dp)
                    )
                    Icon(
                        imageVector = Lucide.LoaderCircle,
                        contentDescription = message,
                        tint = colors.accentPurple,
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer { rotationZ = rotationDeg }
                    )
                }

                Text(
                    text = message,
                    style = typography.labelMedium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
