package com.vakedit.feature.projects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.component.VakEditAppIcon
import com.vakedit.core.designsystem.theme.VakEditTheme
import kotlinx.coroutines.delay

/**
 * VakEdit Splash Screen matching Figma `01 · Splash Screen` (`9:35`).
 *
 * Displays the ambient purple glow, 124dp VakEdit studio icon, `VAKEDIT` Medula One
 * wordmark, subtitle, and `100% Offline Engine Ready` status pill before transitioning
 * to Onboarding or Projects Dashboard.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    autoAdvanceDelayMs: Long = 1_400L,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val heroAlpha = remember { Animatable(0f) }
    val heroScale = remember { Animatable(0.92f) }

    LaunchedEffect(autoAdvanceDelayMs) {
        heroAlpha.animateTo(1f, animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(autoAdvanceDelayMs) {
        heroScale.animateTo(1f, animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(autoAdvanceDelayMs) {
        delay(autoAdvanceDelayMs)
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Ambient radial purple glow behind SplashHero
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(320.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.accentPurple.copy(alpha = 0.28f),
                            colors.accentMagenta.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Centered SplashHero
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(heroAlpha.value)
                .scale(heroScale.value)
                .padding(horizontal = 24.dp)
        ) {
            VakEditAppIcon(
                size = 124.dp,
                cornerRadius = 28.dp,
                modifier = Modifier.shadow(
                    elevation = 20.dp,
                    shape = shapes.lg,
                    ambientColor = colors.accentPurple,
                    spotColor = colors.accentPurple
                )
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "VAKEDIT",
                style = typography.brandSplash,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "AI Video & Stylized Caption Studio",
                style = typography.bodyMedium,
                color = colors.textSecondary
            )
        }

        // Bottom OfflineBadge pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .clip(shapes.pill)
                .background(colors.surfaceElevated)
                .border(1.dp, colors.borderSubtle, shapes.pill)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.statusIndicatorGreen)
            )
            Text(
                text = "100% Offline Engine Ready",
                style = typography.labelMedium,
                color = colors.textSecondary
            )
        }
    }
}
