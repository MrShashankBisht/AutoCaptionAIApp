package com.vakedit.previewcatalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ALargeSmall
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.vakedit.core.designsystem.component.VakEditBottomToolBar
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditPrimaryCta
import com.vakedit.core.designsystem.component.VakEditSafeAreaOverlay
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.component.VakEditSubPanelHeader
import com.vakedit.core.designsystem.component.VakEditToolItem
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditColors
import com.vakedit.core.designsystem.theme.VakEditOverlayFonts
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.TextSubTab
import com.vakedit.previewcatalog.fake.FakeMediaPickerPort
import com.vakedit.previewcatalog.fake.FakeVideoPlayerPort
import com.vakedit.previewcatalog.fixture.VideoProjectFixtures
import com.vakedit.previewcatalog.preview.DesktopShortcutsShowcase
import com.vakedit.previewcatalog.preview.InteractiveSpeedCurveShowcase
import com.vakedit.previewcatalog.preview.InteractiveTextOverlayShowcase
import com.vakedit.previewcatalog.preview.InteractiveTimelineShowcase
import com.vakedit.previewcatalog.preview.InteractiveWidescreenEditorShowcase
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

/**
 * Interactive component catalog allowing every `:core:designsystem` token, widget,
 * and modal to be exercised on device/emulator without loading real videos.
 */
@Composable
fun PreviewCatalogScreen(
    modifier: Modifier = Modifier
) {
    VakEditTheme {
        val colors = VakEditTheme.colors
        val spacing = VakEditTheme.spacing
        val shapes = VakEditTheme.shapes
        val typography = VakEditTheme.typography

        val fakePlayer = remember { FakeVideoPlayerPort() }
        val fakePicker = remember { FakeMediaPickerPort() }
        val playback by fakePlayer.playbackState.collectAsState()
        val mediaItems by fakePicker.observeMedia().collectAsState(initial = emptyList())

        val project = remember { VideoProjectFixtures.lighthouseDemoProject }
        LaunchedEffect(project) {
            fakePlayer.loadProject(project)
        }

        var showExitConfirm by remember { mutableStateOf(false) }
        var showSafeArea by remember { mutableStateOf(true) }
        var selectedSegment by remember { mutableStateOf("Recents") }
        var cropMode by remember { mutableStateOf(CropMode.CROP) }
        var activeTool by remember { mutableStateOf("Filters") }
        var activeTextTab by remember { mutableStateOf(TextSubTab.COLOR) }
        var selectedFontId by remember { mutableStateOf("oswald") }
        var selectedSwatch by remember { mutableStateOf(VakEditColors.TextColorSwatches.first()) }
        var commitHighlighted by remember { mutableStateOf(true) }

        var sizeSlider by remember { mutableFloatStateOf(32f) }
        var spacingSlider by remember { mutableFloatStateOf(15.7f) }
        var intensitySlider by remember { mutableFloatStateOf(0.78f) }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.backgroundPrimary)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.xl),
                modifier = Modifier
                    .fillMaxSize()
                    .vakeditModalBlurBackdrop(isModalVisible = showExitConfirm)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.lg, vertical = spacing.xl)
            ) {
                // Header & Brand
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = "Studio",
                            style = typography.brandHeader,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Design System Catalog • ${mediaItems.size} Offline Fixtures",
                            style = typography.labelRegular,
                            color = colors.textSecondary
                        )
                    }
                    VakEditPillButton(
                        text = "Exit Modal",
                        leadingIcon = Lucide.Trash2,
                        variant = VakEditPillVariant.Destructive,
                        size = VakEditPillSize.Compact,
                        onClick = { showExitConfirm = true }
                    )
                }

                // Sub-Panel Header
                CatalogSection("Sub-Panel Header & Segmented Controls") {
                    VakEditSubPanelHeader(
                        title = "Filter",
                        commitHighlighted = commitHighlighted,
                        onCancel = { commitHighlighted = false },
                        onCommit = { commitHighlighted = true }
                    )
                    Spacer(modifier = Modifier.height(spacing.md))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VakEditSegmentedControl(
                            options = listOf("Recents", "Albums"),
                            selectedOption = selectedSegment,
                            onOptionSelected = { selectedSegment = it },
                            labelProvider = { it },
                            modifier = Modifier.weight(1f)
                        )
                        VakEditSegmentedControl(
                            options = CropMode.entries,
                            selectedOption = cropMode,
                            onOptionSelected = { cropMode = it },
                            labelProvider = { it.label },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Pill Buttons
                CatalogSection("Pill Buttons & Primary CTA") {
                    VakEditPrimaryCta(
                        text = "Create (${project.title})",
                        onClick = {
                            if (playback.isPlaying) fakePlayer.pause() else fakePlayer.play()
                        },
                        leadingIcon = if (playback.isPlaying) Lucide.Pause else Lucide.Play
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Text(
                        text = "FakePlayer: ${playback.positionMs}ms / ${playback.totalDurationMs}ms • Clip: ${playback.activeClipId ?: "-"}",
                        style = typography.microBadge,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(spacing.md))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        VakEditPillButton(
                            text = "Primary",
                            variant = VakEditPillVariant.Primary,
                            size = VakEditPillSize.Compact,
                            onClick = {}
                        )
                        VakEditPillButton(
                            text = "Light",
                            variant = VakEditPillVariant.Secondary,
                            size = VakEditPillSize.Compact,
                            onClick = {}
                        )
                        VakEditPillButton(
                            text = "Outline",
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = {}
                        )
                    }
                }

                // Labeled Sliders (double-tap to reset)
                CatalogSection("Labeled Sliders (Double-Tap to Reset)") {
                    VakEditLabeledSlider(
                        value = sizeSlider,
                        onValueChange = { sizeSlider = it },
                        valueRange = 12f..64f,
                        defaultValue = 28f,
                        leadingIcon = Lucide.ALargeSmall,
                        valueFormatter = { "${it.roundToInt()}sp" }
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    VakEditLabeledSlider(
                        value = spacingSlider,
                        onValueChange = { spacingSlider = it },
                        valueRange = -10f..40f,
                        defaultValue = 0f,
                        label = "Space"
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))
                    VakEditLabeledSlider(
                        value = intensitySlider,
                        onValueChange = { intensitySlider = it },
                        valueRange = 0f..1f,
                        defaultValue = 1f,
                        leadingIcon = Lucide.SlidersHorizontal,
                        valueFormatter = { "${(it * 100f).roundToInt()}%" }
                    )
                }

                // Tool Items & Color Swatches
                CatalogSection("Toolbar Items & Text Color Swatches") {
                    VakEditBottomToolBar {
                        listOf(
                            "Split" to Lucide.Scissors,
                            "Filters" to Lucide.Sparkles,
                            "Audio" to Lucide.Music,
                            "Canvas" to Lucide.Crop,
                            "Speed" to Lucide.Gauge,
                            "Text" to Lucide.Type
                        ).forEach { (label, icon) ->
                            VakEditToolItem(
                                icon = icon,
                                label = label,
                                isSelected = activeTool == label,
                                showActiveDot = true,
                                onClick = { activeTool = label }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.sm))
                    VakEditBottomToolBar {
                        TextSubTab.entries.forEach { tab ->
                            VakEditToolItem(
                                icon = Lucide.Type,
                                label = tab.label,
                                isSelected = activeTextTab == tab,
                                useRainbowRing = tab == TextSubTab.COLOR,
                                onClick = { activeTextTab = tab }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.md))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.md)
                            .background(colors.surfaceCard)
                            .padding(spacing.sm)
                    ) {
                        VakEditColors.TextColorSwatches.forEach { swatch ->
                            val selected = swatch == selectedSwatch
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .clip(shapes.xs)
                                    .background(swatch)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, colors.borderWhite, shapes.xs)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedSwatch = swatch }
                            )
                        }
                    }
                }

                // Bundled OFL Fonts & Safe Area Preview
                CatalogSection("Bundled OFL Fonts & 9:16 Safe Area Overlay") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            modifier = Modifier.weight(1f)
                        ) {
                            VakEditOverlayFonts.All.forEach { fontOption ->
                                val fontFamily = rememberOverlayFontFamily(fontOption.id)
                                val isSelected = selectedFontId == fontOption.id
                                Text(
                                    text = fontOption.displayName,
                                    style = typography.heroSubtitle.copy(fontFamily = fontFamily),
                                    color = if (isSelected) colors.accentPurple else selectedSwatch,
                                    modifier = Modifier
                                        .clip(shapes.sm)
                                        .clickable { selectedFontId = fontOption.id }
                                        .padding(vertical = 2.dp, horizontal = 4.dp)
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(150.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 16f)
                                    .clip(shapes.lg)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF1A1D35), Color(0xFF0A0A0F))
                                        )
                                    )
                            ) {
                                val activeFamily = rememberOverlayFontFamily(selectedFontId)
                                Text(
                                    text = "LAST SHOT",
                                    style = typography.heroTitle.copy(fontFamily = activeFamily),
                                    color = selectedSwatch,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                                VakEditSafeAreaOverlay(visible = showSafeArea)
                            }
                            Spacer(modifier = Modifier.height(spacing.sm))
                            VakEditPillButton(
                                text = if (showSafeArea) "Hide Guides" else "Show Guides",
                                leadingIcon = Lucide.Eye,
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = { showSafeArea = !showSafeArea }
                            )
                        }
                    }
                }

                // Phase 4 Interactive Canvases
                CatalogSection("Multi-Track Timeline Canvas") {
                    InteractiveTimelineShowcase()
                }

                CatalogSection("Bezier Speed Curve Canvas") {
                    InteractiveSpeedCurveShowcase()
                }

                CatalogSection("Text Gesture & Snapping Overlay") {
                    InteractiveTextOverlayShowcase()
                }

                CatalogSection("Widescreen 3-Pane NLE Workspace (Expanded)") {
                    InteractiveWidescreenEditorShowcase()
                }

                DesktopShortcutsShowcase()

                Spacer(modifier = Modifier.height(spacing.xxl))
            }

            VakEditConfirmDialog(
                visible = showExitConfirm,
                onConfirm = { showExitConfirm = false },
                onDismiss = { showExitConfirm = false }
            )
        }
    }
}

@Composable
private fun CatalogSection(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.lg)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.lg)
            .padding(spacing.lg)
    ) {
        Text(
            text = title,
            style = typography.screenTitle,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(spacing.md))
        content()
    }
}

@Preview
@Composable
private fun PreviewCatalogScreenPreview() {
    PreviewCatalogScreen()
}
