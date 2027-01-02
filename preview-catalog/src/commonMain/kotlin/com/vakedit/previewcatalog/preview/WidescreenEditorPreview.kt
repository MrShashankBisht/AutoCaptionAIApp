package com.vakedit.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Type
import com.vakedit.core.designsystem.adaptive.LocalVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.ProvideVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSafeAreaOverlay
import com.vakedit.core.designsystem.component.VakEditSplitDivider
import com.vakedit.core.designsystem.component.vakeditInteractiveHover
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.feature.editor.canvas.TimelineCanvas
import com.vakedit.feature.editor.canvas.TimelineDefaults
import com.vakedit.feature.editor.model.BundledAudioCatalog
import com.vakedit.feature.editor.panel.CanvasPanel
import com.vakedit.feature.editor.panel.FilterPanel
import com.vakedit.previewcatalog.fake.FakeFrameExtractorPort
import com.vakedit.previewcatalog.fake.FakeVideoPlayerPort
import com.vakedit.previewcatalog.fixture.VideoProjectFixtures
import org.jetbrains.compose.ui.tooling.preview.Preview

private enum class WidescreenBinTab(val label: String) {
    MEDIA("Media"),
    AUDIO("Audio"),
    LUTS("LUTs"),
    TEXT("Text")
}

private enum class WidescreenInspectorTab(val label: String) {
    FILTER("Filter"),
    CANVAS("Canvas")
}

/**
 * Isolated 3-pane Desktop/Web Widescreen NLE Editor fixture backed by [FakeVideoPlayerPort]
 * and [FakeFrameExtractorPort] so layout, split dividers, and timeline interactions can be
 * verified without loading real video files.
 */
@Composable
fun InteractiveWidescreenEditorShowcase(
    modifier: Modifier = Modifier
) {
    ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Expanded) {
        val colors = VakEditTheme.colors
        val spacing = VakEditTheme.spacing
        val shapes = VakEditTheme.shapes
        val typography = VakEditTheme.typography
        val sizeClass = LocalVakEditWindowSizeClass.current
        val density = LocalDensity.current

        val scope = rememberCoroutineScope()
        val fakePlayer = remember { FakeVideoPlayerPort(scope = scope) }
        val fakeExtractor = remember { FakeFrameExtractorPort() }
        var project by remember { mutableStateOf(VideoProjectFixtures.lighthouseDemoProject) }
        val playback by fakePlayer.playbackState.collectAsState()

        var leftPaneWidthDp by remember { mutableFloatStateOf(240f) }
        var rightPaneWidthDp by remember { mutableFloatStateOf(280f) }
        var timelineHeightDp by remember { mutableFloatStateOf(230f) }
        var binTab by remember { mutableStateOf(WidescreenBinTab.MEDIA) }
        var inspectorTab by remember { mutableStateOf(WidescreenInspectorTab.FILTER) }
        var showSafeArea by remember { mutableStateOf(true) }
        var pixelsPerMs by remember { mutableFloatStateOf(TimelineDefaults.DEFAULT_PIXELS_PER_MS) }

        LaunchedEffect(project) {
            if (playback.totalDurationMs == 0L) fakePlayer.loadProject(project)
            else fakePlayer.updateLiveParameters(project)
        }

        Column(
            modifier = modifier
                .fillMaxWidth()
                .height(680.dp)
                .clip(shapes.lg)
                .background(colors.backgroundPrimary)
                .border(1.dp, colors.borderSubtle, shapes.lg)
        ) {
            // Top Studio Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = spacing.lg)
            ) {
                Text(
                    text = "VakEdit Studio • ${project.title} (${sizeClass.name})",
                    style = typography.labelMedium,
                    color = colors.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    VakEditPillButton(
                        text = if (showSafeArea) "Safe Area On" else "Safe Area Off",
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = { showSafeArea = !showSafeArea }
                    )
                    VakEditPillButton(
                        text = if (playback.isPlaying) "Pause" else "Play",
                        leadingIcon = if (playback.isPlaying) Lucide.Pause else Lucide.Play,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        onClick = {
                            if (playback.isPlaying) fakePlayer.pause() else fakePlayer.play()
                        }
                    )
                }
            }

            // 3-Pane Center Workspace (Left Bin | Center Canvas | Right Inspector)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Left Pane: Media Bin, Bundled Audio/SFX, LUT/Text Presets
                Column(
                    modifier = Modifier
                        .width(leftPaneWidthDp.dp)
                        .fillMaxHeight()
                        .background(colors.surfaceDarkest)
                        .padding(spacing.sm)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        WidescreenBinTab.entries.forEach { tab ->
                            val selected = binTab == tab
                            Box(
                                modifier = Modifier
                                    .clip(shapes.sm)
                                    .background(if (selected) colors.accentPurple else colors.surfaceCard)
                                    .vakeditInteractiveHover(shapes.sm)
                                    .clickable { binTab = tab }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    style = typography.microBadge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        when (binTab) {
                            WidescreenBinTab.MEDIA -> project.clips.forEachIndexed { idx, clip ->
                                BinRowCard(
                                    title = "Clip ${idx + 1}",
                                    subtitle = clip.sourceUri.substringAfterLast('/'),
                                    icon = Lucide.Film
                                )
                            }
                            WidescreenBinTab.AUDIO -> (BundledAudioCatalog.MusicTracks + BundledAudioCatalog.SfxClips).forEach { track ->
                                BinRowCard(
                                    title = track.title,
                                    subtitle = track.category.label,
                                    icon = Lucide.Music
                                )
                            }
                            WidescreenBinTab.LUTS -> LutFilter.entries.forEach { lut ->
                                BinRowCard(
                                    title = lut.displayName,
                                    subtitle = lut.cubeAssetPath ?: "Original",
                                    icon = Lucide.Sparkles
                                )
                            }
                            WidescreenBinTab.TEXT -> TextStylePreset.entries.forEach { preset ->
                                BinRowCard(
                                    title = preset.displayName,
                                    subtitle = preset.fontId,
                                    icon = Lucide.Type
                                )
                            }
                        }
                    }
                }

                VakEditSplitDivider(
                    isVerticalBar = true,
                    onDragDeltaPx = { deltaPx ->
                        val deltaDp = with(density) { deltaPx.toDp().value }
                        leftPaneWidthDp = (leftPaneWidthDp + deltaDp).coerceIn(180f, 360f)
                    }
                )

                // Center Pane: Scalable Preview Canvas
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(colors.backgroundPrimary)
                        .padding(spacing.md)
                ) {
                    val aspect = project.aspectRatio.ratioValue ?: (9f / 16f)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                            .clip(shapes.md)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1A1E3A), Color(0xFF0A0A0F))
                                )
                            )
                            .border(1.dp, colors.borderSubtle, shapes.md)
                    ) {
                        Text(
                            text = project.textLayers.firstOrNull()?.text ?: project.title,
                            style = typography.heroTitle,
                            color = colors.textPrimary
                        )
                        VakEditSafeAreaOverlay(visible = showSafeArea)
                    }
                }

                VakEditSplitDivider(
                    isVerticalBar = true,
                    onDragDeltaPx = { deltaPx ->
                        val deltaDp = with(density) { deltaPx.toDp().value }
                        rightPaneWidthDp = (rightPaneWidthDp - deltaDp).coerceIn(220f, 380f)
                    }
                )

                // Right Pane: Context-Sensitive Inspector
                Column(
                    modifier = Modifier
                        .width(rightPaneWidthDp.dp)
                        .fillMaxHeight()
                        .background(colors.surfaceDarkest)
                        .padding(spacing.sm)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        WidescreenInspectorTab.entries.forEach { tab ->
                            val selected = inspectorTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(shapes.sm)
                                    .background(if (selected) colors.surfaceSegmentedActive else colors.surfaceCard)
                                    .clickable { inspectorTab = tab }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    val firstClip = project.clips.first()
                    if (inspectorTab == WidescreenInspectorTab.FILTER) {
                        FilterPanel(
                            selectedFilter = firstClip.lutFilter,
                            intensity = firstClip.lutIntensity,
                            onSelectFilter = { lut ->
                                project = project.copy(
                                    clips = project.clips.mapIndexed { idx, c ->
                                        if (idx == 0) c.copy(lutFilter = lut) else c
                                    }
                                )
                            },
                            onIntensityPreview = { intensity ->
                                project = project.copy(
                                    clips = project.clips.mapIndexed { idx, c ->
                                        if (idx == 0) c.copy(lutIntensity = intensity) else c
                                    }
                                )
                            },
                            onIntensityCommit = {}
                        )
                    } else {
                        CanvasPanel(
                            aspectRatio = project.aspectRatio,
                            cropMode = project.cropMode,
                            onSelectAspectRatio = { ratio -> project = project.copy(aspectRatio = ratio) },
                            onSelectCropMode = { mode -> project = project.copy(cropMode = mode) }
                        )
                    }
                }
            }

            VakEditSplitDivider(
                isVerticalBar = false,
                onDragDeltaPx = { deltaPx ->
                    val deltaDp = with(density) { deltaPx.toDp().value }
                    timelineHeightDp = (timelineHeightDp - deltaDp).coerceIn(150f, 320f)
                }
            )

            // Bottom Full-Width Pane: Multi-Track Timeline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(timelineHeightDp.dp)
            ) {
                TimelineCanvas(
                    project = project,
                    positionMs = playback.positionMs,
                    pixelsPerMs = pixelsPerMs,
                    onPixelsPerMsChange = { pixelsPerMs = it },
                    onSeek = { fakePlayer.seekTo(it) },
                    selectedClipId = project.clips.firstOrNull()?.id,
                    onAddClipClick = {},
                    onAddOverlayClick = {},
                    onAddTextClick = {},
                    onAddStickerClick = {},
                    onAddAudioClick = {},
                    onTransitionClick = { _, _ -> },
                    frameExtractor = fakeExtractor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun BinRowCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .vakeditInteractiveHover(shapes.sm)
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentPurple,
            modifier = Modifier.size(15.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = typography.labelMedium, color = colors.textPrimary, maxLines = 1)
            Text(text = subtitle, style = typography.microBadge, color = colors.textSecondary, maxLines = 1)
        }
    }
}

@Preview
@Composable
fun WidescreenEditorPreview() {
    VakEditTheme {
        Box(modifier = Modifier.width(1200.dp).height(720.dp).background(VakEditTheme.colors.backgroundPrimary)) {
            InteractiveWidescreenEditorShowcase(modifier = Modifier.padding(16.dp))
        }
    }
}
