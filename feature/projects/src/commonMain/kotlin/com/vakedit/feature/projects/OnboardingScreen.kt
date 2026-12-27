package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.vakedit.core.designsystem.component.VakEditAppIcon
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily

/**
 * VakEdit Onboarding Welcome Screen matching Figma `02 · Onboarding Welcome` (`9:64`).
 */
@Composable
fun OnboardingScreen(
    onStartCreating: () -> Unit,
    onSignInToCloud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val uriHandler = LocalUriHandler.current
    val bebasFont = rememberOverlayFontFamily("bebas_neue")

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            // BrandTop
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VakEditAppIcon(size = 34.dp, cornerRadius = 8.dp)
                Text(
                    text = "VAKEDIT",
                    style = typography.brandHeader,
                    color = colors.textPrimary
                )
            }

            // HeroShowcaseCard
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(shapes.dialog)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF1D1836),
                                Color(0xFF12121A),
                                Color(0xFF0B0B0B)
                            )
                        )
                    )
                    .border(1.dp, colors.borderSubtle, shapes.dialog)
                    .padding(14.dp)
            ) {
                // Subtle studio spotlight glow
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(210.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    colors.accentPurple.copy(alpha = 0.28f),
                                    colors.accentMagenta.copy(alpha = 0.12f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // WhisperAiTag pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(shapes.pill)
                        .background(colors.badgeScrim)
                        .border(1.dp, colors.accentPurple, shapes.pill)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Lucide.Sparkles,
                        contentDescription = null,
                        tint = colors.accentPurple,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Whisper AI Auto-Captions",
                        style = typography.microBadge,
                        color = colors.textPrimary
                    )
                }

                // HeroCaptionPreview
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "EVERY FRAME",
                        fontFamily = bebasFont,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "SPEAKS LOUDER",
                        fontFamily = bebasFont,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFFFFDF36)
                    )
                }
            }

            // Headline
            Text(
                text = "Cut, grade & auto-caption reels 100% offline.",
                style = typography.heroTitle,
                color = colors.textPrimary
            )

            // FeatureBullets
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OnboardingFeatureTile(
                    icon = Lucide.Sparkles,
                    title = "Whisper AI Auto-Captioning",
                    subtitle = "Transcribe speech to timed stylized layers & save presets."
                )
                OnboardingFeatureTile(
                    icon = Lucide.Gauge,
                    title = "Bezier Speed Ramps & 3D LUTs",
                    subtitle = "Pro .cube color grades & 1/8x–8x speed curve keyframes."
                )
                OnboardingFeatureTile(
                    icon = Lucide.Lock,
                    title = "Local-First & Cloud Sync",
                    subtitle = "Edit and export 4K 60fps offline; sync drafts when online."
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Primary CTA
            VakEditPillButton(
                text = "Start Creating",
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Large,
                onClick = onStartCreating,
                modifier = Modifier.fillMaxWidth()
            )

            // CloudSignInLink
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.pill)
                    .clickable(onClick = onSignInToCloud)
                    .padding(vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Lucide.Cloud,
                    contentDescription = null,
                    tint = colors.accentPurple,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Sign in to VakEdit Cloud",
                    style = typography.bodyMedium,
                    color = colors.accentPurple
                )
            }

            // PrivacyPolicyAndDeletionLinks
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Privacy Policy",
                    style = typography.microBadge.copy(textDecoration = TextDecoration.Underline),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(shapes.pill)
                        .clickable {
                            runCatching { uriHandler.openUri("https://vakedit.com/privacy-policy") }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    text = "•",
                    style = typography.microBadge,
                    color = colors.textMuted
                )
                Text(
                    text = "Delete Account",
                    style = typography.microBadge.copy(textDecoration = TextDecoration.Underline),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(shapes.pill)
                        .clickable {
                            runCatching { uriHandler.openUri("https://vakedit.com/delete-account.html") }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun OnboardingFeatureTile(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.md)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.md)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(shapes.sm)
                .background(colors.surfaceControlPill)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPurple,
                modifier = Modifier.size(16.dp)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = typography.labelMedium,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = typography.microBadge,
                color = colors.textSecondary
            )
        }
    }
}
