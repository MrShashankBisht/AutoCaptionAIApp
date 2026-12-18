package com.vakedit.app.web

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.vakedit.core.designsystem.theme.rememberInterFontFamily
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily

@Composable
private fun PageHeroHeader(
    eyebrow: String,
    title: String,
    subtitle: String,
    isMobile: Boolean,
    typo: WebTypographySet
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 1440.dp)
            .padding(
                horizontal = if (isMobile) 24.dp else 120.dp,
                vertical = if (isMobile) 44.dp else 64.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        WebEyebrowTag(label = eyebrow, typo = typo)
        Text(
            text = title,
            style = typo.displayHero,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 900.dp)
        )
        Text(
            text = subtitle,
            style = typo.bodyLead,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 760.dp)
        )
    }
}

// ============================================================================
// 02 · Features & Studio Engines
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebFeaturesScreen(
    isMobile: Boolean,
    typo: WebTypographySet,
    onOpenDownload: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().background(WebColors.BgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PageHeroHeader(
            eyebrow = "DEEP-DIVE STUDIO ARCHITECTURE",
            title = "Every pro editing desk tool.\nZero laptop required.",
            subtitle = "Inspect the 6 offline-first engines powering VakEdit — from cross-layer style clipboard to Bezier speed curves and 5-stage vocal DSP.",
            isMobile = isMobile,
            typo = typo
        )

        val paddingH = if (isMobile) 24.dp else 80.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .padding(horizontal = paddingH)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            // 02 • /copy-style
            FeatureDeepDiveRow(
                indexLabel = "02 • /copy-style",
                title = "Copy & Paste Edit Style Across Every Layer",
                description = "Duplicate a look in one tap. Selectively copy Color Grade & 3D LUT, Speed Ramp Curve, Transform/Crop, Text Style, or Audio DSP and paste onto Video, Overlay, Audio, or Text layers — or Apply to All Clips of Same Type.",
                bullets = listOf(
                    "Selective attribute toggles for Video, Overlay, Audio & Text",
                    "Apply to All Clips of Same Type in a single tap",
                    "Zero re-render wait — live GPU preview updates instantaneously"
                ),
                isMobile = isMobile,
                typo = typo
            ) {
                var selectedToggles by remember {
                    mutableStateOf(setOf("Color Grade & 3D LUT", "Speed Ramp Curve", "Text Style & OFL Font"))
                }
                val options = listOf(
                    "Color Grade & 3D LUT",
                    "Speed Ramp Curve",
                    "Transform & Crop",
                    "Text Style & OFL Font",
                    "5-Stage Audio DSP"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WebColors.SurfaceElevated)
                        .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("STYLE CLIPBOARD", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                    options.forEach { option ->
                        val checked = option in selectedToggles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (checked) WebColors.AccentTint else WebColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (checked) WebColors.AccentPurple else WebColors.BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    selectedToggles = if (checked) selectedToggles - option else selectedToggles + option
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option, style = typo.bodySmall.copy(color = WebColors.TextPrimary))
                            if (checked) {
                                Icon(Lucide.Check, contentDescription = null, tint = WebColors.AccentMagenta, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 05 • /speed-ramps
            FeatureDeepDiveRow(
                indexLabel = "05 • /speed-ramps",
                title = "Bezier Speed Ramps from 1/8x to 8x",
                description = "Smooth Montage, Hero, Bullet & Jump Cut presets with interactive Bezier curve keyframes and optical sub-frame interpolation.",
                bullets = listOf(
                    "1/8x ultra-slow to 8x hyperlapse with smooth Bezier handles",
                    "4 instant creator presets: Montage, Hero, Bullet, Jump Cut",
                    "Copy & paste speed curves across timeline clips"
                ),
                isMobile = isMobile,
                typo = typo
            ) {
                var activePreset by remember { mutableStateOf("Hero") }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WebColors.SurfaceElevated)
                        .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("BEZIER CURVE PRESETS", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Montage", "Hero", "Bullet", "Jump Cut").forEach { preset ->
                            WebCommandPill(
                                command = preset,
                                active = activePreset == preset,
                                onClick = { activePreset = preset },
                                typo = typo
                            )
                        }
                    }
                    Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        val path = Path().apply {
                            when (activePreset) {
                                "Hero" -> {
                                    moveTo(0f, size.height * 0.75f)
                                    cubicTo(size.width * 0.25f, size.height * 0.75f, size.width * 0.35f, size.height * 0.15f, size.width * 0.55f, size.height * 0.25f)
                                    cubicTo(size.width * 0.75f, size.height * 0.35f, size.width * 0.85f, size.height * 0.85f, size.width, size.height * 0.6f)
                                }
                                "Bullet" -> {
                                    moveTo(0f, size.height * 0.2f)
                                    cubicTo(size.width * 0.3f, size.height * 0.2f, size.width * 0.35f, size.height * 0.85f, size.width * 0.65f, size.height * 0.85f)
                                    cubicTo(size.width * 0.8f, size.height * 0.85f, size.width * 0.88f, size.height * 0.25f, size.width, size.height * 0.25f)
                                }
                                "Jump Cut" -> {
                                    moveTo(0f, size.height * 0.8f)
                                    lineTo(size.width * 0.35f, size.height * 0.8f)
                                    lineTo(size.width * 0.4f, size.height * 0.2f)
                                    lineTo(size.width * 0.7f, size.height * 0.2f)
                                    lineTo(size.width * 0.75f, size.height * 0.75f)
                                    lineTo(size.width, size.height * 0.75f)
                                }
                                else -> {
                                    moveTo(0f, size.height * 0.6f)
                                    cubicTo(size.width * 0.3f, size.height * 0.15f, size.width * 0.7f, size.height * 0.9f, size.width, size.height * 0.3f)
                                }
                            }
                        }
                        drawPath(
                            path = path,
                            brush = Brush.horizontalGradient(listOf(WebColors.AccentPurple, WebColors.AccentMagenta, WebColors.AccentPink)),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 04 • /voice-dsp
            FeatureDeepDiveRow(
                indexLabel = "04 • /voice-dsp",
                title = "Voiceover Studio & 5-Stage Pro Audio DSP",
                description = "Record voiceover directly over your cut alongside Music and Video Sound tracks, then run our 5-stage broadcast DSP chain with -12dB automatic music ducking.",
                bullets = listOf(
                    "Multi-track Voiceover + Music + Original Video Sound",
                    "Noise Cancel, Clean Vocal Isolate, Smooth De-Ess & Clarity EQ",
                    "Automatic -12 dB Music Ducking under speech segments"
                ),
                isMobile = isMobile,
                typo = typo
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WebColors.SurfaceElevated)
                        .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("5-STAGE AUDIO DSP RACK", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                    listOf(
                        "Stage 1 • Noise Cancel" to "-24 dB Floor",
                        "Stage 2 • Clean Vocal Isolate" to "Voice Focus",
                        "Stage 3 • Smooth De-Ess" to "6.5 kHz",
                        "Stage 4 • Broadcast Clarity EQ" to "+3.5 dB Presence",
                        "Stage 5 • Smart Auto-Duck" to "-12 dB Music"
                    ).forEach { (stage, status) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(WebColors.SurfaceCard)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stage, style = typo.bodySmall.copy(color = WebColors.TextPrimary))
                            Text(status, style = typo.monoCommand.copy(fontSize = 12.sp, color = WebColors.AccentMagenta))
                        }
                    }
                }
            }

            // 06 • /offline-4k
            FeatureDeepDiveRow(
                indexLabel = "06 • /offline-4k",
                title = "100% Offline 4K 60fps Local Export + Cloud Sync",
                description = "Hardware-accelerated Media3 (Android) & AVFoundation (iOS) rendering right on your device. Optional VakEdit Cloud Sync keeps your projects and Saved Caption Styles backed up across devices.",
                bullets = listOf(
                    "720p, 1080p & 4K UHD export at 24 / 30 / 60 fps",
                    "Zero cloud render queue, zero watermarks, zero subscriptions",
                    "Optional Google / LinkedIn OAuth2 Cloud Sync"
                ),
                isMobile = isMobile,
                typo = typo
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WebColors.SurfaceElevated)
                        .border(1.5.dp, WebColors.AccentPurple, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("LOCAL GPU EXPORT READY", style = typo.eyebrow.copy(color = WebColors.StatusGreen))
                    Text("4K UHD (2160 × 3840) • 60 FPS • HEVC", style = typo.cardTitle)
                    Text("100% free via short Google Ads — no watermark on any resolution.", style = typo.bodyDefault)
                    WebButton(
                        label = "Get VakEdit Free",
                        variant = WebButtonVariant.Gradient,
                        typo = typo,
                        onClick = onOpenDownload
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureDeepDiveRow(
    indexLabel: String,
    title: String,
    description: String,
    bullets: List<String>,
    isMobile: Boolean,
    typo: WebTypographySet,
    visual: @Composable () -> Unit
) {
    val copyBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(indexLabel, style = typo.monoCommand.copy(color = WebColors.AccentMagenta))
            Text(title, style = typo.displaySection.copy(fontSize = if (isMobile) 26.sp else 36.sp, lineHeight = if (isMobile) 32.sp else 42.sp))
            Text(description, style = typo.bodyLead)
            bullets.forEach { bullet ->
                Text("• $bullet", style = typo.bodyDefault.copy(color = WebColors.TextSubtle))
            }
        }
    }
    if (isMobile) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            copyBlock(Modifier.fillMaxWidth())
            visual()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            copyBlock(Modifier.weight(1.1f))
            Box(modifier = Modifier.weight(0.9f)) {
                visual()
            }
        }
    }
}

// ============================================================================
// 03 · Fonts & Style
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebFontsStyleScreen(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val bebas = rememberOverlayFontFamily("bebas_neue")
    val oswald = rememberOverlayFontFamily("oswald")
    val poppins = rememberOverlayFontFamily("poppins")
    val playfair = rememberOverlayFontFamily("playfair_display")
    val lobster = rememberOverlayFontFamily("lobster")
    val raleway = rememberOverlayFontFamily("raleway")
    val medula = rememberOverlayFontFamily("medula_one")
    val inter = rememberInterFontFamily()

    val featuredFonts = listOf(
        Triple("BOLD DISPLAY • CAPS", "Bebas Neue", "EVERY FRAME TELLS A STORY" to bebas),
        Triple("CONDENSED • SHORTS", "Oswald", "CUT FASTER. CAPTION BETTER." to oswald),
        Triple("GEOMETRIC • CLEAN", "Poppins", "Studio captions that pop." to poppins),
        Triple("EDITORIAL • SERIF", "Playfair Display", "Cinematic Title Cards" to playfair),
        Triple("SCRIPT • ORIGIN", "Lobster", "Origin & Travel Vlogs" to lobster),
        Triple("ELEGANT • LIGHT", "Raleway", "Minimalist Lower Thirds" to raleway)
    )

    val additionalOflFonts = listOf(
        "Inter", "Medula One", "Space Grotesk", "JetBrains Mono", "Syne", "Anton",
        "Cinzel", "Montserrat", "Bangers", "Plus Jakarta Sans", "DM Sans", "Outfit",
        "Rubik", "Manrope", "Archivo Black", "Cormorant Garamond", "Fira Code",
        "Work Sans", "Barlow Condensed", "Sora", "Kanit", "Teko"
    )

    Column(
        modifier = Modifier.fillMaxWidth().background(WebColors.BgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PageHeroHeader(
            eyebrow = "28+ COMMERCIAL-FREE OFL FONTS",
            title = "Typography & Caption Styles\nbuilt for creators.",
            subtitle = "Every VakEdit font is licensed under SIL Open Font License (100% commercial-free). Pair with preset animations, HSV color wheels, and one-tap Copy & Paste Style.",
            isMobile = isMobile,
            typo = typo
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .padding(horizontal = if (isMobile) 24.dp else 80.dp)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (isMobile) {
                featuredFonts.forEach { (cat, name, sampleAndFont) ->
                    FontLibraryCard(cat, name, sampleAndFont.first, sampleAndFont.second, typo, Modifier.fillMaxWidth())
                }
            } else {
                featuredFonts.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        rowItems.forEach { (cat, name, sampleAndFont) ->
                            FontLibraryCard(cat, name, sampleAndFont.first, sampleAndFont.second, typo, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Copy & Paste Edit Style Card
            val shape = RoundedCornerShape(20.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(WebColors.SurfaceElevated)
                    .border(1.dp, WebColors.BorderSubtle, shape)
                    .padding(if (isMobile) 24.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("COPY & PASTE EDIT STYLE", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                Text("Style one caption, apply to your entire timeline in one tap.", style = typo.cardTitle)
                Text(
                    "Save your favorite font, border, shadow, opacity, and easing into Saved Caption Styles — 100% free on iOS & Android.",
                    style = typo.bodyDefault
                )
                Spacer(Modifier.height(4.dp))
                Text("ALL 28+ BUNDLED SIL OFL TYPEFACES", style = typo.eyebrow.copy(color = WebColors.StatusGreen))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    additionalOflFonts.forEach { fontLabel ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(WebColors.SurfaceCard)
                                .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = fontLabel,
                                style = typo.bodySmall.copy(
                                    fontFamily = if (fontLabel == "Medula One") medula else inter,
                                    color = WebColors.TextPrimary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontLibraryCard(
    category: String,
    name: String,
    sample: String,
    fontFamily: FontFamily,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(category, style = typo.eyebrow.copy(color = WebColors.AccentPurple))
        Text(name, style = typo.cardTitle)
        Text(
            text = sample,
            style = typo.bodyLead.copy(
                fontFamily = fontFamily,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                color = WebColors.TextSubtle
            )
        )
    }
}

// ============================================================================
// 04 · Vision & About
// ============================================================================

@Composable
fun WebVisionAboutScreen(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val pillars = listOf(
        Triple(
            "01 · FREE FOREVER WITH GOOGLE ADS",
            "Zero paywalls. Zero watermarks.",
            "Every editing engine, 4K 60fps export, and Whisper AI captioning is unlocked for everyone — supported cleanly by short Google Ads."
        ),
        Triple(
            "02 · LOCAL-FIRST PRIVACY",
            "Your footage stays on your device.",
            "Timeline rendering, color wheels, Audio DSP, and 4K exports run on your phone's GPU. No forced cloud uploads."
        ),
        Triple(
            "03 · BUILT FOR STARTUP SPEED",
            "Independent & creator-driven.",
            "We ship weekly improvements based directly on creator feedback, keeping the app fast, lightweight, and reliable."
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth().background(WebColors.BgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PageHeroHeader(
            eyebrow = "OUR VISION & MISSION",
            title = "Pro video editing should belong\nto every creator, free.",
            subtitle = "We started VakEdit with a simple belief: creators shouldn't have to pay \$20/month or suffer watermarks just to caption and color-grade a 4K video on their phone.",
            isMobile = isMobile,
            typo = typo
        )

        val paddingH = if (isMobile) 24.dp else 80.dp
        if (isMobile) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = paddingH).padding(bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                pillars.forEach { (eyebrow, title, body) ->
                    VisionPillarCard(eyebrow, title, body, typo, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .padding(horizontal = paddingH)
                    .padding(bottom = 80.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                pillars.forEach { (eyebrow, title, body) ->
                    VisionPillarCard(eyebrow, title, body, typo, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun VisionPillarCard(
    eyebrow: String,
    title: String,
    body: String,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(eyebrow, style = typo.eyebrow.copy(color = WebColors.AccentPurple))
        Text(title, style = typo.cardTitle)
        Text(body, style = typo.bodyDefault)
    }
}

// ============================================================================
// 05 · Careers
// ============================================================================

@Composable
fun WebCareersScreen(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val roles = listOf(
        Triple(
            "ENGINEERING • REMOTE",
            "Kotlin Multiplatform & Compose Engineer",
            "Own editor UI, multi-track timeline interactions, and cross-platform Compose architecture across Android, iOS, and Web."
        ),
        Triple(
            "MEDIA ENGINE • REMOTE",
            "Mobile Video Engine Engineer (Media3 / AVFoundation)",
            "Optimize 4K 60fps hardware decoding, 3D LUT shaders, speed curves, and zero-drop frame export."
        ),
        Triple(
            "AI & AUDIO • REMOTE",
            "Whisper AI & Audio DSP Engineer",
            "Build ultra-accurate word-level auto-captions, voiceover noise suppression, and multi-band audio processing."
        ),
        Triple(
            "GROWTH • REMOTE",
            "Creator Community & Growth Lead",
            "Partner with short-form creators, run creator challenges, and turn user feedback into product priorities."
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth().background(WebColors.BgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PageHeroHeader(
            eyebrow = "JOIN VAKEDIT",
            title = "Build the future of mobile\nvideo creation.",
            subtitle = "We are a lean, product-obsessed startup building a pro-grade Kotlin Multiplatform video & AI caption studio. Remote-first, high ownership, zero bureaucracy.",
            isMobile = isMobile,
            typo = typo
        )

        val paddingH = if (isMobile) 24.dp else 80.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .padding(horizontal = paddingH)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (isMobile) {
                roles.forEach { (tag, title, desc) ->
                    CareerRoleCard(tag, title, desc, typo, Modifier.fillMaxWidth())
                }
            } else {
                roles.chunked(2).forEach { rowRoles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        rowRoles.forEach { (tag, title, desc) ->
                            CareerRoleCard(tag, title, desc, typo, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CareerRoleCard(
    tag: String,
    title: String,
    description: String,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(tag, style = typo.eyebrow.copy(color = WebColors.AccentPurple))
        Text(title, style = typo.cardTitle)
        Text(description, style = typo.bodyDefault)
        WebButton(
            label = "Apply Now →",
            variant = WebButtonVariant.Secondary,
            typo = typo,
            onClick = {
                openExternalUrl("mailto:hello@vakedit.app?subject=Application%3A%20${title.replace(" ", "%20")}")
            }
        )
    }
}

// ============================================================================
// 06 · Feedback & Connect
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebFeedbackConnectScreen(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val categories = listOf("Feature Request", "Bug Report", "Font Request", "Partnership")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().background(WebColors.BgPrimary),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PageHeroHeader(
            eyebrow = "FEEDBACK & CONNECT",
            title = "Help shape VakEdit.\nTalk directly to the builders.",
            subtitle = "Have a feature idea, font request, bug report, or partnership pitch? Every message goes straight to the founding team.",
            isMobile = isMobile,
            typo = typo
        )

        val formCard: @Composable (Modifier) -> Unit = { mod ->
            val shape = RoundedCornerShape(20.dp)
            Column(
                modifier = mod
                    .clip(shape)
                    .background(WebColors.SurfaceElevated)
                    .border(1.dp, WebColors.BorderSubtle, shape)
                    .padding(if (isMobile) 24.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("SEND FEEDBACK OR FEATURE REQUEST", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                Text("Tell us what editing tool you want next", style = typo.cardTitle)

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    categories.forEach { cat ->
                        WebCommandPill(
                            command = cat,
                            active = selectedCategory == cat,
                            onClick = { selectedCategory = cat; submitted = false },
                            typo = typo
                        )
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = WebColors.SurfaceCard,
                    unfocusedContainerColor = WebColors.SurfaceCard,
                    focusedBorderColor = WebColors.AccentPurple,
                    unfocusedBorderColor = WebColors.BorderSubtle,
                    focusedTextColor = WebColors.TextPrimary,
                    unfocusedTextColor = WebColors.TextPrimary,
                    focusedPlaceholderColor = WebColors.TextBody,
                    unfocusedPlaceholderColor = WebColors.TextBody
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; submitted = false },
                    placeholder = { Text("Your Name or Creator Handle", style = typo.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; submitted = false },
                    placeholder = { Text("Email Address", style = typo.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it; submitted = false },
                    placeholder = { Text("What should we build or fix?", style = typo.bodySmall) },
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (submitted) {
                    Text(
                        text = "Thanks! Your $selectedCategory has been queued for hello@vakedit.app.",
                        style = typo.bodySmall.copy(color = WebColors.StatusGreen)
                    )
                }

                WebButton(
                    label = "Submit Feedback",
                    variant = WebButtonVariant.Primary,
                    typo = typo,
                    onClick = {
                        submitted = true
                        if (message.isNotBlank()) {
                            openExternalUrl(
                                "mailto:hello@vakedit.app?subject=${selectedCategory.replace(" ", "%20")}&body=${message.replace(" ", "%20")}"
                            )
                        }
                    }
                )
            }
        }

        val connectColumn: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                ConnectChannelCard(
                    eyebrow = "COMMUNITY • DISCORD",
                    title = "Join VakEdit Creators Discord",
                    description = "Share edits, vote on weekly features, and get fast help from the team.",
                    typo = typo,
                    onClick = { openExternalUrl("https://discord.com") }
                )
                ConnectChannelCard(
                    eyebrow = "SOCIAL • YOUTUBE & X",
                    title = "Follow @vakeditapp",
                    description = "Weekly editing tutorials, LUT drops, and behind-the-scenes startup updates.",
                    typo = typo,
                    onClick = { openExternalUrl("https://x.com/vakeditapp") }
                )
                ConnectChannelCard(
                    eyebrow = "DIRECT • EMAIL",
                    title = "hello@vakedit.app",
                    description = "Partnerships, press, creator sponsorships, and direct founder outreach.",
                    typo = typo,
                    onClick = { openExternalUrl("mailto:hello@vakedit.app") }
                )
            }
        }

        val paddingH = if (isMobile) 24.dp else 80.dp
        if (isMobile) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = paddingH).padding(bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                formCard(Modifier.fillMaxWidth())
                connectColumn(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .padding(horizontal = paddingH)
                    .padding(bottom = 80.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.Top
            ) {
                formCard(Modifier.weight(1f))
                connectColumn(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ConnectChannelCard(
    eyebrow: String,
    title: String,
    description: String,
    typo: WebTypographySet,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WebColors.SurfaceElevated)
            .border(1.dp, WebColors.BorderSubtle, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(eyebrow, style = typo.eyebrow.copy(color = WebColors.AccentPurple))
        Text(title, style = typo.cardTitle)
        Text(description, style = typo.bodyDefault)
    }
}
