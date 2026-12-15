package com.vakedit.app.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Menu
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditAppIcon
import com.vakedit.core.designsystem.component.VakEditMark

enum class WebButtonVariant {
    Primary,
    Gradient,
    Secondary,
    Ghost
}

enum class StorePlatform {
    APP_STORE,
    GOOGLE_PLAY
}

@Composable
fun WebButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: WebButtonVariant = WebButtonVariant.Gradient,
    typo: WebTypographySet = rememberWebTypography(isMobile = false),
    leadingIcon: ImageVector? = null
) {
    val shape = RoundedCornerShape(999.dp)
    val baseModifier = modifier
        .clip(shape)
        .pointerHoverIcon(PointerIcon.Hand)
        .clickable(onClick = onClick)

    val styledModifier = when (variant) {
        WebButtonVariant.Gradient -> baseModifier
            .background(WebColors.BrandGradient, shape)
            .padding(horizontal = 22.dp, vertical = 13.dp)
        WebButtonVariant.Primary -> baseModifier
            .background(WebColors.AccentPurple, shape)
            .padding(horizontal = 22.dp, vertical = 13.dp)
        WebButtonVariant.Secondary -> baseModifier
            .background(WebColors.SurfaceElevated, shape)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .padding(horizontal = 22.dp, vertical = 13.dp)
        WebButtonVariant.Ghost -> baseModifier
            .background(Color.Transparent, shape)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    }

    Row(
        modifier = styledModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = WebColors.TextPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = typo.bodyDefault.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,
                color = WebColors.TextPrimary
            )
        )
    }
}

@Composable
fun WebEyebrowTag(
    label: String,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(WebColors.AccentTint)
            .border(1.dp, WebColors.BorderGlow, shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(WebColors.AccentMagenta)
        )
        Text(
            text = label,
            style = typo.eyebrow
        )
    }
}

@Composable
fun WebCommandPill(
    command: String,
    active: Boolean,
    onClick: () -> Unit,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (active) WebColors.AccentTint else WebColors.SurfaceElevated)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) WebColors.AccentPurple else WebColors.BorderSubtle,
                shape = shape
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = command,
            style = typo.monoCommand.copy(
                color = if (active) WebColors.TextPrimary else WebColors.TextBody
            )
        )
    }
}

@Composable
fun WebStoreBadge(
    store: StorePlatform,
    onClick: () -> Unit,
    typo: WebTypographySet,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val iconSize = if (compact) 18.dp else 22.dp
    Row(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(
                start = if (compact) 14.dp else 18.dp,
                end = if (compact) 16.dp else 20.dp,
                top = if (compact) 8.dp else 11.dp,
                bottom = if (compact) 8.dp else 11.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        Icon(
            imageVector = if (store == StorePlatform.APP_STORE) Lucide.Smartphone else Lucide.Play,
            contentDescription = null,
            tint = if (store == StorePlatform.APP_STORE) WebColors.TextPrimary else WebColors.AccentPurple,
            modifier = Modifier.size(iconSize)
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = if (store == StorePlatform.APP_STORE) "Download on the" else "GET IT ON",
                style = typo.bodySmall.copy(
                    fontSize = if (compact) 9.sp else 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = WebColors.TextBody
                )
            )
            Text(
                text = if (store == StorePlatform.APP_STORE) "App Store" else "Google Play",
                style = typo.cardTitle.copy(
                    fontSize = if (compact) 14.sp else 17.sp,
                    lineHeight = if (compact) 17.sp else 20.sp,
                    color = WebColors.TextPrimary
                )
            )
        }
    }
}

@Composable
fun WebQRCodeCard(
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, cardShape)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            QrMatrixCanvas(modifier = Modifier.fillMaxSize())
            VakEditAppIcon(size = 36.dp, cornerRadius = 10.dp)
        }
        Text(
            text = "Scan to Download VakEdit",
            style = typo.subTitle,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Opens App Store (iOS) or Google Play (Android)",
            style = typo.bodySmall,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QrMatrixCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val modules = 21
        val cell = size.width / modules
        fun isFinder(r: Int, c: Int): Boolean {
            val topLeft = r < 7 && c < 7
            val topRight = r < 7 && c >= modules - 7
            val bottomLeft = r >= modules - 7 && c < 7
            if (!topLeft && !topRight && !bottomLeft) return false
            val lr = if (r >= modules - 7) r - (modules - 7) else r
            val lc = if (c >= modules - 7) c - (modules - 7) else c
            return lr == 0 || lr == 6 || lc == 0 || lc == 6 || (lr in 2..4 && lc in 2..4)
        }

        for (r in 0 until modules) {
            for (c in 0 until modules) {
                if (r in 8..12 && c in 8..12) continue // Reserve center for VakEdit icon
                val filled = isFinder(r, c) || (((r * 31 + c * 17 + r * c) % 5) in listOf(0, 2))
                if (filled) {
                    drawRect(
                        color = Color(0xFF0B0B0F),
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell * 0.92f, cell * 0.92f)
                    )
                }
            }
        }
    }
}

@Composable
fun WebNavbar(
    currentRoute: WebRoute,
    isMobile: Boolean,
    typo: WebTypographySet,
    onNavigate: (WebRoute) -> Unit,
    onOpenDownload: () -> Unit,
    onOpenMobileMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.SurfaceGlass)
            .border(1.dp, WebColors.GridLineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .height(if (isMobile) 64.dp else 76.dp)
                .padding(horizontal = if (isMobile) 20.dp else 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onNavigate(WebRoute.HOME) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VakEditMark(modifier = Modifier.size(width = 28.dp, height = 24.dp))
                Text(
                    text = "VakEdit",
                    style = typo.cardTitle.copy(fontSize = 21.sp, lineHeight = 24.sp)
                )
            }

            if (isMobile) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(WebColors.SurfaceElevated)
                        .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onOpenMobileMenu),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Lucide.Menu,
                        contentDescription = "Open menu",
                        tint = WebColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    listOf(
                        WebRoute.FEATURES,
                        WebRoute.FONTS,
                        WebRoute.ABOUT,
                        WebRoute.CAREERS,
                        WebRoute.FEEDBACK
                    ).forEach { route ->
                        val isActive = currentRoute == route
                        Text(
                            text = route.navLabel,
                            style = typo.bodyDefault.copy(
                                color = if (isActive) WebColors.TextPrimary else WebColors.TextBody,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onNavigate(route) }
                        )
                    }
                }

                WebButton(
                    label = "Download App",
                    variant = WebButtonVariant.Gradient,
                    typo = typo,
                    onClick = onOpenDownload
                )
            }
        }
    }
}

@Composable
fun WebFooter(
    isMobile: Boolean,
    typo: WebTypographySet,
    onNavigate: (WebRoute) -> Unit,
    onOpenDownload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgScrimDark)
            .border(1.dp, WebColors.GridLineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 44.dp else 64.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isMobile) 32.dp else 48.dp)
        ) {
            if (isMobile) {
                FooterBrandBlock(typo = typo, onOpenDownload = onOpenDownload)
                FooterLinkColumn(
                    title = "Studio Engines",
                    links = listOf(
                        "Whisper Auto-Captions" to WebRoute.FEATURES,
                        "28+ OFL Font Library" to WebRoute.FONTS,
                        "Copy & Paste Style" to WebRoute.FEATURES,
                        "DaVinci Color Wheels" to WebRoute.FEATURES,
                        "Voiceover & Audio DSP" to WebRoute.FEATURES,
                        "Bezier Speed Ramps" to WebRoute.FEATURES
                    ),
                    typo = typo,
                    onNavigate = onNavigate
                )
                FooterLinkColumn(
                    title = "Product",
                    links = listOf(
                        "Features" to WebRoute.FEATURES,
                        "Free with Google Ads" to WebRoute.HOME,
                        "Offline 4K Architecture" to WebRoute.FEATURES
                    ),
                    typo = typo,
                    onNavigate = onNavigate
                )
                FooterLinkColumn(
                    title = "Company",
                    links = listOf(
                        "Vision & About" to WebRoute.ABOUT,
                        "OFL Font Licenses" to WebRoute.FONTS,
                        "Careers" to WebRoute.CAREERS,
                        "Privacy (Local-First)" to WebRoute.ABOUT,
                        "Feedback & Connect" to WebRoute.FEEDBACK
                    ),
                    typo = typo,
                    onNavigate = onNavigate
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    FooterBrandBlock(
                        typo = typo,
                        onOpenDownload = onOpenDownload,
                        modifier = Modifier.width(330.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                        FooterLinkColumn(
                            title = "Studio Engines",
                            links = listOf(
                                "Whisper Auto-Captions" to WebRoute.FEATURES,
                                "28+ OFL Font Library" to WebRoute.FONTS,
                                "Copy & Paste Style" to WebRoute.FEATURES,
                                "DaVinci Color Wheels" to WebRoute.FEATURES,
                                "Voiceover & Audio DSP" to WebRoute.FEATURES,
                                "Bezier Speed Ramps" to WebRoute.FEATURES
                            ),
                            typo = typo,
                            onNavigate = onNavigate
                        )
                        FooterLinkColumn(
                            title = "Product",
                            links = listOf(
                                "Features" to WebRoute.FEATURES,
                                "Free with Google Ads" to WebRoute.HOME,
                                "Offline 4K Architecture" to WebRoute.FEATURES
                            ),
                            typo = typo,
                            onNavigate = onNavigate
                        )
                        FooterLinkColumn(
                            title = "Company",
                            links = listOf(
                                "Vision & About" to WebRoute.ABOUT,
                                "OFL Font Licenses" to WebRoute.FONTS,
                                "Careers" to WebRoute.CAREERS,
                                "Privacy (Local-First)" to WebRoute.ABOUT,
                                "Feedback & Connect" to WebRoute.FEEDBACK
                            ),
                            typo = typo,
                            onNavigate = onNavigate
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(WebColors.GridLineSubtle)
            )

            if (isMobile) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "© 2026 VakEdit Studio. All 28+ built-in fonts licensed under SIL Open Font License (100% Commercial-Free).",
                        style = typo.bodySmall.copy(color = WebColors.TextSecondary)
                    )
                    Text(
                        text = "Available on Apple App Store & Google Play",
                        style = typo.monoCommand.copy(color = WebColors.AccentPurple)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "© 2026 VakEdit Studio. All 28+ built-in fonts licensed under SIL Open Font License (100% Commercial-Free).",
                        style = typo.bodySmall.copy(color = WebColors.TextSecondary)
                    )
                    Text(
                        text = "Available on Apple App Store & Google Play",
                        style = typo.monoCommand.copy(color = WebColors.AccentPurple)
                    )
                }
            }
        }
    }
}

@Composable
private fun FooterBrandBlock(
    typo: WebTypographySet,
    onOpenDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VakEditMark(modifier = Modifier.size(width = 26.dp, height = 22.dp))
            Text(text = "VakEdit", style = typo.cardTitle)
        }
        Text(
            text = "Studio-grade AI auto-captions, DaVinci color wheels, pro audio DSP, and 100% offline 4K 60fps export on iOS & Android.",
            style = typo.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WebStoreBadge(
                store = StorePlatform.APP_STORE,
                compact = true,
                typo = typo,
                onClick = onOpenDownload
            )
            WebStoreBadge(
                store = StorePlatform.GOOGLE_PLAY,
                compact = true,
                typo = typo,
                onClick = onOpenDownload
            )
        }
    }
}

@Composable
private fun FooterLinkColumn(
    title: String,
    links: List<Pair<String, WebRoute>>,
    typo: WebTypographySet,
    onNavigate: (WebRoute) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text = title, style = typo.subTitle)
        links.forEach { (label, targetRoute) ->
            Text(
                text = label,
                style = typo.bodySmall,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onNavigate(targetRoute) }
            )
        }
    }
}

@Composable
fun WebPhoneBezel(
    width: Dp = 267.dp,
    height: Dp = 560.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val outerShape = RoundedCornerShape(34.dp)
    val innerShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .shadow(24.dp, outerShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(outerShape)
            .background(WebColors.SurfaceDarkest)
            .border(1.5.dp, WebColors.BorderSubtle, outerShape)
            .padding(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(WebColors.BgPrimary)
                .border(0.75.dp, WebColors.BorderSubtle, innerShape),
            content = content
        )
    }
}

@Composable
fun WebFeatureBentoCard(
    icon: ImageVector,
    badge: String,
    title: String,
    description: String,
    footerTag: String,
    typo: WebTypographySet,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(WebColors.AccentTint)
                    .border(1.dp, WebColors.BorderGlow, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = WebColors.AccentPurple,
                    modifier = Modifier.size(22.dp)
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(WebColors.SurfaceCard)
                    .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badge,
                    style = typo.eyebrow.copy(color = WebColors.AccentMagenta)
                )
            }
        }
        Text(text = title, style = typo.cardTitle)
        Text(text = description, style = typo.bodyDefault)
        Text(
            text = footerTag,
            style = typo.monoCommand.copy(color = WebColors.AccentPurple)
        )
    }
}

@Composable
fun WebFontSpecimenCard(
    fontName: String,
    sample: String,
    fontFamily: FontFamily,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fontName,
                style = typo.monoCommand.copy(color = WebColors.TextBody)
            )
            Text(
                text = "OFL FREE",
                style = typo.eyebrow.copy(color = WebColors.StatusGreen)
            )
        }
        Text(
            text = sample,
            style = typo.cardTitle.copy(
                fontFamily = fontFamily,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                color = WebColors.TextPrimary
            )
        )
    }
}

@Composable
fun WebFaqItem(
    question: String,
    answer: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (expanded) WebColors.AccentPurple else WebColors.BorderSubtle,
                shape = shape
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onToggle)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = question,
                style = typo.subTitle,
                modifier = Modifier.weight(1f).padding(end = 16.dp)
            )
            Text(
                text = if (expanded) "−" else "+",
                style = typo.cardTitle.copy(color = WebColors.AccentPurple)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(text = answer, style = typo.bodyDefault)
        }
    }
}

@Composable
fun DownloadQrModal(
    typo: WebTypographySet,
    onDismiss: () -> Unit
) {
    val modalShape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .shadow(32.dp, modalShape)
                .clip(modalShape)
                .background(WebColors.SurfaceElevated)
                .border(1.5.dp, WebColors.AccentPurple, modalShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VakEditAppIcon(size = 40.dp, cornerRadius = 11.dp)
                    Text(text = "Install VakEdit", style = typo.cardTitle)
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(WebColors.SurfaceCard)
                        .border(1.dp, WebColors.BorderSubtle, CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Lucide.X,
                        contentDescription = "Close",
                        tint = WebColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "Scan with your phone camera to install VakEdit on iOS or Android — 100% offline 4K 60fps free forever.",
                style = typo.bodyDefault,
                textAlign = TextAlign.Center
            )

            WebQRCodeCard(typo = typo)

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WebStoreBadge(
                    store = StorePlatform.APP_STORE,
                    typo = typo,
                    onClick = { openExternalUrl("https://apps.apple.com") }
                )
                WebStoreBadge(
                    store = StorePlatform.GOOGLE_PLAY,
                    typo = typo,
                    onClick = { openExternalUrl("https://play.google.com") }
                )
            }

            Text(
                text = "iOS 16.0+ (iPhone & iPad)  •  Android 11+ (ARM64 Vulkan)",
                style = typo.monoCommand.copy(color = WebColors.AccentPurple),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun MobileNavSheet(
    currentRoute: WebRoute,
    typo: WebTypographySet,
    onNavigate: (WebRoute) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.SurfaceDarkest)
            .border(1.dp, WebColors.BorderSubtle)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VakEditMark(modifier = Modifier.size(width = 26.dp, height = 22.dp))
                Text(text = "VakEdit", style = typo.cardTitle)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(WebColors.SurfaceElevated)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Close menu",
                    tint = WebColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val sheetRoutes = listOf(
                WebRoute.HOME to "Home",
                WebRoute.FEATURES to "Features & Studio",
                WebRoute.FONTS to "Fonts & Style",
                WebRoute.ABOUT to "Vision & About",
                WebRoute.CAREERS to "Careers",
                WebRoute.FEEDBACK to "Feedback & Connect"
            )
            sheetRoutes.forEach { (route, title) ->
                val active = currentRoute == route
                val shape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(shape)
                        .background(if (active) WebColors.AccentTint else WebColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (active) WebColors.AccentPurple else WebColors.BorderSubtle,
                            shape
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            onNavigate(route)
                            onDismiss()
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(text = title, style = typo.subTitle)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            WebQRCodeCard(typo = typo)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WebStoreBadge(
                    store = StorePlatform.APP_STORE,
                    compact = true,
                    typo = typo,
                    onClick = { openExternalUrl("https://apps.apple.com") }
                )
                WebStoreBadge(
                    store = StorePlatform.GOOGLE_PLAY,
                    compact = true,
                    typo = typo,
                    onClick = { openExternalUrl("https://play.google.com") }
                )
            }
        }
    }
}
