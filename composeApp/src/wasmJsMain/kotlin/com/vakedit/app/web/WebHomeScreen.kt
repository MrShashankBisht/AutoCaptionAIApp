package com.vakedit.app.web

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.QrCode
import com.composables.icons.lucide.Sparkles
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily

private data class StudioEngineSpec(
    val command: String,
    val indexLabel: String,
    val title: String,
    val summary: String,
    val bullets: List<String>
)

private val StudioEngines = listOf(
    StudioEngineSpec(
        command = "/whisper-captions",
        indexLabel = "01 • /whisper-captions",
        title = "Whisper AI Auto-Captioning + 28+ OFL Fonts",
        summary = "Transcribe speech into frame-synced caption layers automatically. Pick from 28+ commercial-free OFL fonts, dial any hue with the full HSV Spectrum Picker, and tap Apply Style to All Text Layers.",
        bullets = listOf(
            "Word-level Whisper AI timing across multi-track timelines",
            "Full HSV Spectrum Color Picker + Opacity, Stroke & Shadow",
            "Save Caption Styles to cloud or local presets for 1-tap reuse"
        )
    ),
    StudioEngineSpec(
        command = "/copy-style",
        indexLabel = "02 • /copy-style",
        title = "Copy & Paste Edit Style Across Every Layer",
        summary = "Duplicate a look in one tap. Selectively copy Color Grade & 3D LUT, Speed Ramp Curve, Transform/Crop, Text Style, or Audio DSP and paste onto Video, Overlay, Audio, or Text layers.",
        bullets = listOf(
            "Selective attribute checkboxes for Video, Overlay, Audio & Text",
            "Apply to All Clips of Same Type in a single tap",
            "Works 100% offline with instant Undo/Redo timeline snapshots"
        )
    ),
    StudioEngineSpec(
        command = "/color-wheels",
        indexLabel = "03 • /color-wheels",
        title = "Premiere & DaVinci Color Wheels + 3D LUTs",
        summary = "Dial shadows, midtones, and highlights on Lift/Gamma/Gain wheels, load bundled .cube 3D LUTs, inspect live RGB Histograms, and isolate 8 HSL channels.",
        bullets = listOf(
            "Lift / Gamma / Gain primary wheels with luminance sliders",
            "Built-in film & Kodak .cube 3D LUTs with intensity blend",
            "8-channel HSL secondary isolation & live RGB Histogram scope"
        )
    ),
    StudioEngineSpec(
        command = "/voice-dsp",
        indexLabel = "04 • /voice-dsp",
        title = "Voiceover Studio & 5-Stage Pro Audio DSP",
        summary = "Record voiceover directly over your cut alongside Music and Video Sound tracks, then run our 5-stage broadcast DSP chain with -12 dB automatic music ducking.",
        bullets = listOf(
            "Dedicated Voiceover track with real-time waveform meter",
            "Noise Cancel, Clean Vocal Isolate, Smooth De-Ess & Clarity EQ",
            "Automatic -12 dB Music Ducking under speech segments"
        )
    ),
    StudioEngineSpec(
        command = "/speed-ramps",
        indexLabel = "05 • /speed-ramps",
        title = "Bezier Speed Ramps from 1/8x to 8x",
        summary = "Craft buttery slow-motion drops and punchy speed-ups using Montage, Hero, Bullet, and Jump Cut presets with interactive Bezier curve keyframes.",
        bullets = listOf(
            "1/8x ultra-slow to 8x hyperlapse with smooth Bezier easing",
            "Pitch-preserved audio or dramatic speed-ramp swooshes",
            "Copy & paste speed curves across any clip in your timeline"
        )
    ),
    StudioEngineSpec(
        command = "/offline-4k",
        indexLabel = "06 • /offline-4k",
        title = "100% Offline 4K 60fps Local Export",
        summary = "Render multi-track timelines, 3D LUTs, captions, and mixed DSP audio straight on your iPhone or Android GPU — zero cloud queue, zero watermark.",
        bullets = listOf(
            "Hardware-accelerated Media3 (Android) & AVFoundation (iOS)",
            "720p, 1080p, and 4K UHD at 24 / 30 / 60 fps",
            "Optional VakEdit Cloud Sync for projects & Saved Caption Styles"
        )
    )
)

@Composable
fun WebHomeScreen(
    isMobile: Boolean,
    typo: WebTypographySet,
    onNavigate: (WebRoute) -> Unit,
    onOpenDownload: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HeroSection(isMobile = isMobile, typo = typo, onOpenDownload = onOpenDownload)
        MetricsRibbon(isMobile = isMobile, typo = typo)
        StudioCommandSection(
            isMobile = isMobile,
            typo = typo,
            onExploreFeatures = { onNavigate(WebRoute.FEATURES) }
        )
        SixPillarsBento(
            isMobile = isMobile,
            typo = typo,
            onNavigateFeatures = { onNavigate(WebRoute.FEATURES) }
        )
        TypographyWallSection(isMobile = isMobile, typo = typo)
        ColorAndAudioShowcase(isMobile = isMobile, typo = typo)
        FreeWithAdsSection(isMobile = isMobile, typo = typo, onOpenDownload = onOpenDownload)
        FaqSection(isMobile = isMobile, typo = typo)
        FinalDownloadCTA(isMobile = isMobile, typo = typo, onOpenDownload = onOpenDownload)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroSection(
    isMobile: Boolean,
    typo: WebTypographySet,
    onOpenDownload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
    ) {
        // Violet radial glow behind hero
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = if (isMobile) Offset(size.width * 0.5f, size.height * 0.72f)
            else Offset(size.width * 0.72f, size.height * 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x3D7A78FF), Color(0x14E478FF), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = center
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 44.dp else 72.dp
                )
        ) {
            if (isMobile) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HeroCopyColumn(
                        isMobile = true,
                        typo = typo,
                        onOpenDownload = onOpenDownload
                    )
                    HeroPhonesCluster(isMobile = true, typo = typo)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroCopyColumn(
                        isMobile = false,
                        typo = typo,
                        onOpenDownload = onOpenDownload,
                        modifier = Modifier.weight(1f)
                    )
                    HeroPhonesCluster(isMobile = false, typo = typo)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCopyColumn(
    isMobile: Boolean,
    typo: WebTypographySet,
    onOpenDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        WebEyebrowTag(
            label = "WHISPER AI + DAVINCI PRO COLOR • IOS & ANDROID",
            typo = typo
        )
        Text(
            text = "Cut faster.\nCaption with soul.\nExport 4K offline.",
            style = typo.displayHero
        )
        Text(
            text = "VakEdit brings Whisper AI auto-captioning, 28+ commercial-free OFL fonts, Premiere-style color wheels & 3D LUTs, 5-stage Pro Audio DSP, and local 4K 60fps rendering straight to iPhone and Android.",
            style = typo.bodyLead,
            modifier = Modifier.widthIn(max = 580.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WebStoreBadge(
                store = StorePlatform.APP_STORE,
                typo = typo,
                onClick = onOpenDownload
            )
            WebStoreBadge(
                store = StorePlatform.GOOGLE_PLAY,
                typo = typo,
                onClick = onOpenDownload
            )
            if (!isMobile) {
                WebButton(
                    label = "Scan QR",
                    variant = WebButtonVariant.Secondary,
                    leadingIcon = Lucide.QrCode,
                    typo = typo,
                    onClick = onOpenDownload
                )
            }
        }
        Text(
            text = "4.9 ★ App Store & Google Play • Free Forever Offline 4K 60fps • Zero Watermark",
            style = typo.bodySmall.copy(color = WebColors.TextSubtle)
        )
    }
}

@Composable
private fun HeroPhonesCluster(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val scale = if (isMobile) 0.85f else 1f
    Box(
        modifier = Modifier
            .size(width = (560 * scale).dp, height = (610 * scale).dp),
        contentAlignment = Alignment.Center
    ) {
        // Back phone: Editor Workspace (Main Timeline)
        WebPhoneBezel(
            width = (264 * scale).dp,
            height = (552 * scale).dp,
            modifier = Modifier.offset(x = (115 * scale).dp, y = (18 * scale).dp)
        ) {
            MockEditorTimelineScreen(typo = typo)
        }
        // Front phone: Whisper AI Auto-Captions
        WebPhoneBezel(
            width = (284 * scale).dp,
            height = (594 * scale).dp,
            modifier = Modifier.offset(x = (-95 * scale).dp, y = (-10 * scale).dp)
        ) {
            MockWhisperCaptionScreen(typo = typo)
        }
    }
}

@Composable
private fun MockEditorTimelineScreen(typo: WebTypographySet) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.BgPrimary)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Edit", style = typo.bodySmall.copy(fontWeight = FontWeight.Bold, color = WebColors.TextPrimary))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(WebColors.AccentPurple)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text("Export", style = typo.eyebrow.copy(fontSize = 9.sp, color = WebColors.TextPrimary))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1D2038), Color(0xFF0E101E))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    "LIGHTHOUSE",
                    style = typo.cardTitle.copy(fontSize = 15.sp, color = Color(0xFFFFD84D))
                )
            }
        }
        Text("00:04 / 00:15", style = typo.monoCommand.copy(fontSize = 10.sp, color = WebColors.TextBody))
        // Text track pill
        Box(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x33E478FF))
                .border(1.dp, WebColors.AccentMagenta, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("T LIGHTHOUSE", style = typo.monoCommand.copy(fontSize = 9.sp))
        }
        // Video filmstrip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(WebColors.SurfaceCard)
                .border(1.dp, WebColors.AccentPurple, RoundedCornerShape(6.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            repeat(4) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF31344A))
                )
            }
        }
        // Music track
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1D243B))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text("♪ Liquid Honey • Mood", style = typo.bodySmall.copy(fontSize = 10.sp, color = WebColors.TextPrimary))
        }
        // Voiceover track
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF281D36))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text("● VO_Take_01 • Clean", style = typo.bodySmall.copy(fontSize = 10.sp, color = WebColors.AccentMagenta))
        }
    }
}

@Composable
private fun MockWhisperCaptionScreen(typo: WebTypographySet) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.BgPrimary)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Whisper AI Captions", style = typo.bodySmall.copy(fontWeight = FontWeight.Bold, color = WebColors.TextPrimary))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(WebColors.AccentPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(Lucide.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF272145), Color(0xFF0E0F18))
                    )
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC000000))
                        .border(1.dp, WebColors.AccentPurple, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "EVERY FRAME TELLS A STORY",
                        style = typo.bodySmall.copy(fontWeight = FontWeight.Bold, color = Color.White),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(WebColors.SurfaceElevated)
                .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("00:01.2  Every frame", style = typo.monoCommand.copy(fontSize = 11.sp, color = WebColors.AccentMagenta))
                Text("00:02.8  tells a story", style = typo.monoCommand.copy(fontSize = 11.sp, color = WebColors.TextPrimary))
                Text("00:04.1  in 4K 60fps offline", style = typo.monoCommand.copy(fontSize = 11.sp, color = WebColors.TextBody))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(WebColors.BrandGradient)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Apply Style to All Text",
                style = typo.bodySmall.copy(fontWeight = FontWeight.SemiBold, color = Color.White)
            )
        }
    }
}

@Composable
private fun MetricsRibbon(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val items = listOf(
        "28+ OFL" to "Commercial-Free Fonts & HSV Picker",
        "100% Offline" to "Local 4K 60fps Export • Zero Queue",
        "5-Stage DSP" to "Voiceover Track + Clean + Auto-Duck",
        "1/8x – 8x" to "Bezier Speed Ramps & Style Copy"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgScrimDark)
            .border(1.dp, WebColors.GridLineSubtle)
    ) {
        if (isMobile) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items.forEach { (metric, desc) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(metric, style = typo.cardTitle.copy(fontSize = 24.sp))
                        Text(desc, style = typo.bodySmall)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 80.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                items.forEach { (metric, desc) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(metric, style = typo.cardTitle.copy(fontSize = 26.sp, lineHeight = 30.sp))
                        Text(desc, style = typo.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioCommandSection(
    isMobile: Boolean,
    typo: WebTypographySet,
    onExploreFeatures: () -> Unit
) {
    var selectedIndex by remember { mutableStateOf(0) }
    val activeEngine = StudioEngines[selectedIndex]

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 56.dp else 88.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                WebEyebrowTag(label = "ONE STUDIO, SIX PRO ENGINES", typo = typo)
                Text(
                    text = "Edit like a pro studio, right on your phone.",
                    style = typo.displaySection,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 820.dp)
                )
                Text(
                    text = "Tap any studio engine below — every pipeline runs locally at 60fps with instant cross-layer style copy.",
                    style = typo.bodyLead,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioEngines.forEachIndexed { idx, engine ->
                    WebCommandPill(
                        command = engine.command,
                        active = idx == selectedIndex,
                        onClick = { selectedIndex = idx },
                        typo = typo
                    )
                }
            }

            val cardShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(20.dp, cardShape, ambientColor = WebColors.AccentPurple, spotColor = WebColors.AccentPurple)
                    .clip(cardShape)
                    .background(WebColors.SurfaceElevated)
                    .border(1.5.dp, WebColors.AccentPurple, cardShape)
                    .padding(horizontal = if (isMobile) 24.dp else 48.dp, vertical = if (isMobile) 28.dp else 44.dp)
            ) {
                if (isMobile) {
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        EngineSpotlightCopy(engine = activeEngine, typo = typo, onExploreFeatures = onExploreFeatures)
                        EngineSpotlightVisual(index = selectedIndex, typo = typo)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EngineSpotlightCopy(
                            engine = activeEngine,
                            typo = typo,
                            onExploreFeatures = onExploreFeatures,
                            modifier = Modifier.weight(1.2f)
                        )
                        EngineSpotlightVisual(
                            index = selectedIndex,
                            typo = typo,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineSpotlightCopy(
    engine: StudioEngineSpec,
    typo: WebTypographySet,
    onExploreFeatures: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = engine.indexLabel,
            style = typo.monoCommand.copy(color = WebColors.AccentMagenta)
        )
        Text(text = engine.title, style = typo.displaySection.copy(fontSize = 34.sp, lineHeight = 40.sp))
        Text(text = engine.summary, style = typo.bodyLead)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            engine.bullets.forEach { bullet ->
                Text(
                    text = "• $bullet",
                    style = typo.bodyDefault.copy(color = WebColors.TextSubtle)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        WebButton(
            label = "Explore All 6 Engines →",
            variant = WebButtonVariant.Gradient,
            typo = typo,
            onClick = onExploreFeatures
        )
    }
}

@Composable
private fun EngineSpotlightVisual(
    index: Int,
    typo: WebTypographySet,
    modifier: Modifier = Modifier
) {
    val boxShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(boxShape)
            .background(WebColors.SurfaceDarkest)
            .border(1.dp, WebColors.BorderSubtle, boxShape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "LIVE ENGINE PIPELINE",
            style = typo.eyebrow.copy(color = WebColors.AccentPurple)
        )
        when (index) {
            0 -> {
                Text("Whisper-Large-v3 • Word Timestamps", style = typo.monoCommand)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.SurfaceCard)
                        .padding(14.dp)
                ) {
                    Text(
                        "[00:01.20] Cut faster.\n[00:02.45] Caption with soul.",
                        style = typo.monoCommand.copy(color = WebColors.AccentMagenta)
                    )
                }
            }
            1 -> {
                Text("Style Clipboard • 5 Attributes Armed", style = typo.monoCommand)
                listOf("Color Grade & 3D LUT", "Speed Ramp Curve", "Text Style & OFL Font", "5-Stage Audio DSP").forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item, style = typo.bodySmall)
                        Text("READY", style = typo.eyebrow.copy(color = WebColors.StatusGreen))
                    }
                }
            }
            2 -> {
                Text("Lift / Gamma / Gain + 3D LUT", style = typo.monoCommand)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("LIFT", "GAMMA", "GAIN").forEach { wheel ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ColorWheelCircle(modifier = Modifier.size(64.dp))
                            Text(wheel, style = typo.eyebrow)
                        }
                    }
                }
            }
            3 -> {
                Text("5-Stage Vocal Broadcast Chain", style = typo.monoCommand)
                listOf("Noise Cancel", "Clean Vocal Isolate", "Smooth De-Ess", "-12 dB Auto-Duck").forEach { stage ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stage, style = typo.bodySmall)
                        Text("ACTIVE", style = typo.eyebrow.copy(color = WebColors.AccentPurple))
                    }
                }
            }
            4 -> {
                Text("Bezier Time Remapping (1/8x – 8x)", style = typo.monoCommand)
                SpeedCurveCanvas(modifier = Modifier.fillMaxWidth().height(90.dp))
            }
            else -> {
                Text("Local GPU Hardware Encoder", style = typo.monoCommand)
                Text("3840 × 2160 • 60 fps • H.265 / HEVC", style = typo.bodySmall)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(WebColors.SurfaceCard)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(WebColors.BrandGradient)
                    )
                }
                Text("0.0s Cloud Queue • 100% On-Device", style = typo.eyebrow.copy(color = WebColors.StatusGreen))
            }
        }
    }
}

@Composable
private fun SixPillarsBento(
    isMobile: Boolean,
    typo: WebTypographySet,
    onNavigateFeatures: () -> Unit
) {
    val cards = listOf(
        Triple(Lucide.Sparkles, "CAPTIONS & FONTS", "Whisper AI + 28+ OFL Fonts") to
            ("Timed auto-captions, full HSV spectrum picker, and one-tap Apply Style to All Text Layers." to "100% Commercial-Free OFL"),
        Triple(Lucide.Copy, "WORKFLOW", "Copy & Paste Edit Style") to
            ("Copy color grades, 3D LUTs, speed curves, transforms, text & audio DSP across Video, Overlay, Audio & Text." to "Cross-Layer Style Clipboard"),
        Triple(Lucide.Palette, "COLOR SUITE", "Premiere / DaVinci Grading") to
            ("3D LUTs, Exposure/Temp/Vignette sliders, live RGB Histogram, Lift/Gamma/Gain Color Wheels & HSL." to "10-bit Precision Pipeline"),
        Triple(Lucide.Mic, "AUDIO STUDIO", "Voiceover + Pro Audio DSP") to
            ("Record Voiceover alongside Music & Video Sound with Noise Cancel, Clean Isolate, Smooth De-Ess & Auto-Duck." to "-12 dB Smart Auto-Ducking"),
        Triple(Lucide.Gauge, "TIME REMAPPING", "Bezier Speed Ramps (1/8x–8x)") to
            ("Smooth Montage, Hero, Bullet & Jump Cut presets with interactive Bezier curve keyframes." to "Sub-Frame Optical Smooth"),
        Triple(Lucide.HardDrive, "LOCAL ENGINE", "100% Offline 4K 60fps Export") to
            ("Zero watermarks, zero cloud queues, and zero upload wait — hardware rendered on your phone." to "Media3 & AVFoundation")
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 56.dp else 80.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(36.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WebEyebrowTag(label = "BUILT FOR MOBILE CREATORS", typo = typo)
                Text(
                    text = "Six flagship engines. Zero compromises.",
                    style = typo.displaySection,
                    textAlign = TextAlign.Center
                )
            }

            if (isMobile) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    cards.forEach { (meta, copy) ->
                        WebFeatureBentoCard(
                            icon = meta.first,
                            badge = meta.second,
                            title = meta.third,
                            description = copy.first,
                            footerTag = copy.second,
                            typo = typo,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onNavigateFeatures
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    cards.chunked(3).forEach { rowCards ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            rowCards.forEach { (meta, copy) ->
                                WebFeatureBentoCard(
                                    icon = meta.first,
                                    badge = meta.second,
                                    title = meta.third,
                                    description = copy.first,
                                    footerTag = copy.second,
                                    typo = typo,
                                    modifier = Modifier.weight(1f),
                                    onClick = onNavigateFeatures
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypographyWallSection(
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
    val mono = FontFamily.Monospace

    val specimens = listOf(
        Triple("Bebas Neue", "CREATOR POP", bebas),
        Triple("Oswald Medium", "VIRAL HOOK", oswald),
        Triple("Playfair Display", "CINEMATIC", playfair),
        Triple("Poppins SemiBold", "STUDIO LAB", poppins),
        Triple("Lobster Regular", "Origin Vlog", lobster),
        Triple("Raleway Regular", "MINIMAL LOWER", raleway),
        Triple("JetBrains Mono", "00:04:15:24", mono),
        Triple("Medula One", "TIMELINE PRO", medula)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 56.dp else 80.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WebEyebrowTag(label = "28+ COMMERCIAL-FREE OFL FONTS", typo = typo)
                Text(
                    text = "Typography that stops the scroll.",
                    style = typo.displaySection,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Every built-in typeface is licensed under the SIL Open Font License — clear for monetized YouTube, TikTok, Reels & client campaigns.",
                    style = typo.bodyLead,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }

            if (isMobile) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    specimens.forEach { (name, sample, font) ->
                        WebFontSpecimenCard(
                            fontName = name,
                            sample = sample,
                            fontFamily = font,
                            typo = typo,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    specimens.chunked(4).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            rowItems.forEach { (name, sample, font) ->
                                WebFontSpecimenCard(
                                    fontName = name,
                                    sample = sample,
                                    fontFamily = font,
                                    typo = typo,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorAndAudioShowcase(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgScrimDark)
            .border(1.dp, WebColors.GridLineSubtle)
    ) {
        val paddingH = if (isMobile) 24.dp else 80.dp
        val paddingV = if (isMobile) 56.dp else 80.dp
        if (isMobile) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = paddingH, vertical = paddingV),
                verticalArrangement = Arrangement.spacedBy(48.dp)
            ) {
                ShowcaseColorBlock(typo = typo)
                ShowcaseAudioBlock(typo = typo)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = paddingH, vertical = paddingV),
                horizontalArrangement = Arrangement.spacedBy(48.dp)
            ) {
                ShowcaseColorBlock(typo = typo, modifier = Modifier.weight(1f))
                ShowcaseAudioBlock(typo = typo, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ShowcaseColorBlock(typo: WebTypographySet, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        WebEyebrowTag(label = "DAVINCI COLOR WHEELS & HSL", typo = typo)
        Text(
            text = "Cinema color grading in your pocket.",
            style = typo.cardTitle.copy(fontSize = 28.sp, lineHeight = 34.sp),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Dial shadows, midtones, and highlights on Lift/Gamma/Gain wheels, load 3D LUTs, and isolate 8 HSL channels.",
            style = typo.bodyDefault,
            textAlign = TextAlign.Center
        )
        WebPhoneBezel(width = 267.dp, height = 460.dp) {
            Column(
                modifier = Modifier.fillMaxSize().background(WebColors.BgPrimary).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Color Wheels", style = typo.bodySmall.copy(fontWeight = FontWeight.Bold, color = Color.White))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF3E294D), Color(0xFF1A2238)))),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xB8000000))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("RGB Scope", style = typo.eyebrow.copy(fontSize = 9.sp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("Lift", "Gamma", "Gain").forEach { label ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ColorWheelCircle(modifier = Modifier.size(58.dp))
                            Text(label, style = typo.bodySmall.copy(fontSize = 11.sp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowcaseAudioBlock(typo: WebTypographySet, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        WebEyebrowTag(label = "VOICEOVER & 5-STAGE AUDIO DSP", typo = typo)
        Text(
            text = "Broadcast-clean vocals on the go.",
            style = typo.cardTitle.copy(fontSize = 28.sp, lineHeight = 34.sp),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Record Voiceover alongside Music & Video Sound with Noise Cancel, Clean Isolate, Smooth De-Ess & -12 dB Auto-Duck.",
            style = typo.bodyDefault,
            textAlign = TextAlign.Center
        )
        WebPhoneBezel(width = 267.dp, height = 460.dp) {
            Column(
                modifier = Modifier.fillMaxSize().background(WebColors.BgPrimary).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Audio DSP Studio", style = typo.bodySmall.copy(fontWeight = FontWeight.Bold, color = Color.White))
                listOf(
                    "Noise Cancel" to "ON • -24 dB",
                    "Clean Isolate" to "ON • Vocal",
                    "Smooth De-Ess" to "ON • 6.5 kHz",
                    "Clarity EQ" to "+3.5 dB",
                    "Music Auto-Duck" to "-12 dB"
                ).forEach { (stage, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(WebColors.SurfaceElevated)
                            .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stage, style = typo.bodySmall.copy(color = Color.White))
                        Text(value, style = typo.monoCommand.copy(fontSize = 11.sp, color = WebColors.AccentPurple))
                    }
                }
            }
        }
    }
}

@Composable
private fun FreeWithAdsSection(
    isMobile: Boolean,
    typo: WebTypographySet,
    onOpenDownload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 56.dp else 88.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(40.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WebEyebrowTag(label = "100% FREE · SUPPORTED BY GOOGLE ADS", typo = typo)
                Text(
                    text = "Every pro feature is free.\nJust watch a quick Google Ad.",
                    style = typo.displaySection,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "No subscriptions, no paywalls, and no watermarks. Unlock Whisper AI auto-captions, DaVinci color wheels, 28+ OFL fonts, and 4K 60fps export by watching short Google Ads.",
                    style = typo.bodyLead,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }

            val cardShape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(WebColors.SurfaceElevated)
                    .border(1.dp, WebColors.BorderSubtle, cardShape)
                    .padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "VakEdit Full Studio", style = typo.cardTitle)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(WebColors.SurfaceCard)
                            .border(1.dp, WebColors.BorderSubtle, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(text = "100% FREE", style = typo.eyebrow.copy(color = WebColors.TextBody))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "FREE",
                        style = typo.displaySection.copy(fontSize = 48.sp, lineHeight = 52.sp)
                    )
                    Text(
                        text = "Watch Google Ads • Zero Subscriptions",
                        style = typo.bodySmall
                    )
                }

                Text(
                    text = "Every pro editing engine unlocked on iOS & Android. Watch a short Google Ad to unlock exports or AI captions — pay $0.",
                    style = typo.bodyDefault
                )

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(WebColors.GridLineSubtle))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        "4K 60fps export with zero watermark",
                        "Whisper AI Auto-Captions + 28+ OFL fonts",
                        "Premiere / DaVinci LUTs, Wheels & HSL",
                        "Voiceover Studio & 5-stage Audio DSP",
                        "Bezier Speed Ramps (1/8x–8x) & Copy Style"
                    ).forEach { feature ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = null,
                                tint = WebColors.StatusGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = feature,
                                style = typo.bodySmall.copy(color = WebColors.TextSubtle)
                            )
                        }
                    }
                }

                WebButton(
                    label = "Download Free",
                    variant = WebButtonVariant.Secondary,
                    typo = typo,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenDownload
                )
            }
        }
    }
}

@Composable
private fun FaqSection(
    isMobile: Boolean,
    typo: WebTypographySet
) {
    val faqs = listOf(
        "Does VakEdit really export 4K 60fps offline for free?" to
            "Yes. All local timeline rendering, color wheels, LUTs, speed ramps, Audio DSP, and 4K 60fps exports run on-device with zero watermark.",
        "Are all 28+ built-in fonts cleared for commercial YouTube & client videos?" to
            "Yes. Every built-in typeface is licensed under the SIL Open Font License (OFL), meaning 100% commercial-free usage for monetized content and client work.",
        "How does Copy & Paste Edit Style work across layers?" to
            "Tap Copy Style on any clip or caption, choose which attributes to keep (LUT/Grade, Speed Curve, Transform, Text Style, Audio DSP), and paste onto another clip or Apply to All.",
        "Can I sync my projects and Saved Caption Styles between iOS and Android?" to
            "Yes. Sign in with Google or LinkedIn for optional VakEdit Cloud Sync while keeping all video rendering 100% local."
    )
    var openIndex by remember { mutableStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgScrimDark)
            .border(1.dp, WebColors.GridLineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1000.dp)
                .align(Alignment.Center)
                .padding(
                    horizontal = if (isMobile) 24.dp else 80.dp,
                    vertical = if (isMobile) 56.dp else 72.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Text(
                text = "Frequently Asked Questions",
                style = typo.displaySection,
                textAlign = TextAlign.Center
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                faqs.forEachIndexed { idx, (q, a) ->
                    WebFaqItem(
                        question = q,
                        answer = a,
                        expanded = openIndex == idx,
                        onToggle = { openIndex = if (openIndex == idx) -1 else idx },
                        typo = typo
                    )
                }
            }
        }
    }
}

@Composable
private fun FinalDownloadCTA(
    isMobile: Boolean,
    typo: WebTypographySet,
    onOpenDownload: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WebColors.BgPrimary)
            .padding(
                horizontal = if (isMobile) 20.dp else 80.dp,
                vertical = if (isMobile) 48.dp else 80.dp
            )
    ) {
        val shape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1280.dp)
                .align(Alignment.Center)
                .shadow(20.dp, shape, ambientColor = WebColors.AccentPurple, spotColor = WebColors.AccentPurple)
                .clip(shape)
                .background(WebColors.SurfaceTimelineTrack)
                .border(1.5.dp, WebColors.AccentPurple, shape)
                .padding(horizontal = if (isMobile) 24.dp else 56.dp, vertical = if (isMobile) 32.dp else 48.dp)
        ) {
            if (isMobile) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Text(
                        text = "DOWNLOAD ON IOS & ANDROID",
                        style = typo.eyebrow.copy(color = WebColors.AccentMagenta)
                    )
                    Text(
                        text = "Your studio fits in your pocket.",
                        style = typo.displaySection,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Install VakEdit on Apple App Store or Google Play — start cutting, auto-captioning, and exporting 4K offline in seconds.",
                        style = typo.bodyLead,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WebStoreBadge(store = StorePlatform.APP_STORE, compact = true, typo = typo, onClick = onOpenDownload)
                        WebStoreBadge(store = StorePlatform.GOOGLE_PLAY, compact = true, typo = typo, onClick = onOpenDownload)
                    }
                    WebQRCodeCard(typo = typo)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text(
                            text = "DOWNLOAD ON IOS & ANDROID",
                            style = typo.eyebrow.copy(color = WebColors.AccentMagenta)
                        )
                        Text(
                            text = "Your studio fits in your pocket.",
                            style = typo.displaySection
                        )
                        Text(
                            text = "Install VakEdit on Apple App Store or Google Play — start cutting, auto-captioning, and exporting 4K offline in seconds.",
                            style = typo.bodyLead,
                            modifier = Modifier.widthIn(max = 620.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            WebStoreBadge(store = StorePlatform.APP_STORE, typo = typo, onClick = onOpenDownload)
                            WebStoreBadge(store = StorePlatform.GOOGLE_PLAY, typo = typo, onClick = onOpenDownload)
                        }
                    }
                    WebQRCodeCard(typo = typo)
                }
            }
        }
    }
}

@Composable
private fun ColorWheelCircle(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFFFF5F6D),
                    Color(0xFFFFC371),
                    Color(0xFF4ADE80),
                    Color(0xFF38BDF8),
                    Color(0xFF7A78FF),
                    Color(0xFFE478FF),
                    Color(0xFFFF5F6D)
                )
            ),
            style = Stroke(width = 6.dp.toPx())
        )
        drawCircle(color = Color(0xFF1E1E24), radius = size.minDimension * 0.34f)
        drawCircle(color = Color.White, radius = 3.dp.toPx(), center = Offset(size.width * 0.56f, size.height * 0.44f))
    }
}

@Composable
private fun SpeedCurveCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, size.height * 0.8f)
            cubicTo(
                size.width * 0.28f, size.height * 0.8f,
                size.width * 0.32f, size.height * 0.15f,
                size.width * 0.55f, size.height * 0.25f
            )
            cubicTo(
                size.width * 0.72f, size.height * 0.35f,
                size.width * 0.82f, size.height * 0.85f,
                size.width, size.height * 0.65f
            )
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(WebColors.AccentPurple, WebColors.AccentMagenta, WebColors.AccentPink)),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
