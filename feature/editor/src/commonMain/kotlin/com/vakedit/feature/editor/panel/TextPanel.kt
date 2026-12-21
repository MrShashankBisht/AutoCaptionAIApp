package com.vakedit.feature.editor.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ALargeSmall
import com.composables.icons.lucide.AlignCenter
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.AlignRight
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MoveHorizontal
import com.composables.icons.lucide.MoveVertical
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditBottomToolBar
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditToolItem
import com.vakedit.core.designsystem.theme.VakEditColors
import com.vakedit.core.designsystem.theme.VakEditOverlayFonts
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.theme.rememberOverlayFontFamily
import com.vakedit.core.domain.model.AudioToTextDraft
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TextSubTab
import kotlin.math.roundToInt

/**
 * Multi-tab Text Overlay editor matching Figma Frames 9 (`Style`), 10 (`Align`),
 * 14 (`Text` font wheel), and 15 (`Color`).
 */
@Composable
fun TextPanel(
    selectedLayer: TextLayer?,
    activeSubTab: TextSubTab,
    totalDurationMs: Long,
    onSelectSubTab: (TextSubTab) -> Unit,
    onAddTextLayer: () -> Unit,
    onEditTextContent: (String) -> Unit,
    onPreviewLayer: ((TextLayer) -> TextLayer) -> Unit,
    onCommitLayer: ((TextLayer) -> TextLayer) -> Unit,
    onApplyStylePreset: (TextStylePreset) -> Unit,
    modifier: Modifier = Modifier,
    onToggleLock: ((String) -> Unit)? = null,
    savedStyles: List<SavedTextStyle> = emptyList(),
    isAutoCaptionRunning: Boolean = false,
    autoCaptionStatus: String? = null,
    onSaveCurrentStyle: ((String) -> Unit)? = null,
    onApplySavedStyle: ((SavedTextStyle) -> Unit)? = null,
    onDeleteSavedStyle: ((String) -> Unit)? = null,
    onGenerateAutoCaptions: ((CloudCaptionMode, TextStylePreset?, String?) -> Unit)? = null,
    onSetCaptionAnimation: ((String, CaptionAnimationStyle) -> Unit)? = null,
    onUpdateCaptionWord: ((String, String, String, Long, Long) -> Unit)? = null,
    onExportSrt: (() -> Unit)? = null,
    selectedLayerIds: Set<String> = emptySet(),
    onToggleVisibility: ((String) -> Unit)? = null,
    onSplitLayer: ((String) -> Unit)? = null,
    onDuplicateLayer: ((String) -> Unit)? = null,
    onDeleteLayer: ((String) -> Unit)? = null,
    onMergeSelectedLayers: (() -> Unit)? = null,
    audioToTextDraft: AudioToTextDraft? = null,
    onSelectAudioToTextLanguage: ((String) -> Unit)? = null,
    onStartAudioToText: (() -> Unit)? = null,
    onCancelAudioToText: (() -> Unit)? = null,
    onRetryAudioToText: (() -> Unit)? = null,
    onEditTranscriptionSegment: ((String, String) -> Unit)? = null,
    onToggleTranscriptionSegment: ((String) -> Unit)? = null,
    onSelectAllTranscriptionSegments: ((Boolean) -> Unit)? = null,
    onSelectTextApplicationMode: ((TextApplicationMode) -> Unit)? = null,
    onToggleApplySelectedOnly: ((Boolean) -> Unit)? = null,
    onSelectTargetTrackLane: ((Int) -> Unit)? = null,
    onSelectAudioToTextPreset: ((TextStylePreset?) -> Unit)? = null,
    onSelectAudioToTextAnimation: ((CaptionAnimationStyle) -> Unit)? = null,
    onApplyAudioToText: (() -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography
    var showAudioToTextPanel by remember { mutableStateOf(false) }

    val audioToTextVisible = showAudioToTextPanel ||
        (audioToTextDraft != null && (audioToTextDraft.isRunning || audioToTextDraft.segments.isNotEmpty()))

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(top = spacing.sm)
    ) {
        if (audioToTextVisible && audioToTextDraft != null && onStartAudioToText != null) {
            AudioToTextReviewPanel(
                draft = audioToTextDraft,
                onSelectLanguage = { onSelectAudioToTextLanguage?.invoke(it) },
                onStartTranscription = onStartAudioToText,
                onCancelTranscription = { onCancelAudioToText?.invoke() },
                onRetryTranscription = { onRetryAudioToText?.invoke() },
                onEditSegmentText = { id, txt -> onEditTranscriptionSegment?.invoke(id, txt) },
                onToggleSegmentSelected = { onToggleTranscriptionSegment?.invoke(it) },
                onSelectAllSegments = { onSelectAllTranscriptionSegments?.invoke(it) },
                onSelectApplicationMode = { onSelectTextApplicationMode?.invoke(it) },
                onToggleApplySelectedOnly = { onToggleApplySelectedOnly?.invoke(it) },
                onSelectTargetTrackLane = { onSelectTargetTrackLane?.invoke(it) },
                onSelectStylePreset = { onSelectAudioToTextPreset?.invoke(it) },
                onSelectCaptionAnimation = { onSelectAudioToTextAnimation?.invoke(it) },
                onApplyToTimeline = {
                    onApplyAudioToText?.invoke()
                    showAudioToTextPanel = false
                },
                onClose = { showAudioToTextPanel = false },
                modifier = Modifier.padding(horizontal = spacing.lg)
            )
        }

        if (isAutoCaptionRunning || autoCaptionStatus != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg)
                    .clip(VakEditTheme.shapes.sm)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.accentPurple, VakEditTheme.shapes.sm)
                    .padding(horizontal = spacing.md, vertical = spacing.sm)
            ) {
                if (isAutoCaptionRunning) {
                    CircularProgressIndicator(
                        color = colors.accentPurple,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = autoCaptionStatus ?: "Processing AI Auto Captions...",
                    style = typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (selectedLayer == null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.lg)
            ) {
                VakEditPillButton(
                    text = "Add Text Layer",
                    leadingIcon = Lucide.Plus,
                    onClick = onAddTextLayer
                )
                if (onStartAudioToText != null && audioToTextDraft != null) {
                    VakEditPillButton(
                        text = if (isAutoCaptionRunning) "Transcribing..." else "Audio to Text",
                        leadingIcon = Lucide.Sparkles,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        enabled = !isAutoCaptionRunning,
                        onClick = { showAudioToTextPanel = true }
                    )
                } else if (onGenerateAutoCaptions != null) {
                    VakEditPillButton(
                        text = if (isAutoCaptionRunning) "Transcribing..." else "Auto Caption (AI)",
                        leadingIcon = Lucide.Sparkles,
                        variant = VakEditPillVariant.Primary,
                        enabled = !isAutoCaptionRunning,
                        onClick = { onGenerateAutoCaptions(CloudCaptionMode.MULTI_LAYER, null, null) }
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg)
            ) {
                when (activeSubTab) {
                    TextSubTab.TEXT -> TextFontTabContent(
                        layer = selectedLayer,
                        selectedLayerIds = selectedLayerIds,
                        onEditText = { onEditTextContent(selectedLayer.id) },
                        onAddLayer = onAddTextLayer,
                        onOpenAudioToText = if (onStartAudioToText != null && audioToTextDraft != null) {
                            { showAudioToTextPanel = !showAudioToTextPanel }
                        } else null,
                        onToggleLock = onToggleLock?.let { fn -> { fn(selectedLayer.id) } },
                        onToggleVisibility = onToggleVisibility?.let { fn -> { fn(selectedLayer.id) } },
                        onSplitLayer = onSplitLayer?.let { fn -> { fn(selectedLayer.id) } },
                        onDuplicateLayer = onDuplicateLayer?.let { fn -> { fn(selectedLayer.id) } },
                        onDeleteLayer = onDeleteLayer?.let { fn -> { fn(selectedLayer.id) } },
                        onMergeSelectedLayers = onMergeSelectedLayers,
                        onSelectFont = { fontId -> onCommitLayer { it.copy(fontId = fontId) } }
                    )
                    TextSubTab.ALIGN -> TextAlignTabContent(
                        layer = selectedLayer,
                        onSelectAlignment = { align -> onCommitLayer { it.copy(alignment = align) } },
                        onPreviewLayer = onPreviewLayer,
                        onCommitLayer = { onCommitLayer { it } }
                    )
                    TextSubTab.COLOR -> TextColorTabContent(
                        layer = selectedLayer,
                        onSelectColor = { argb -> onCommitLayer { it.copy(textColorArgb = argb) } },
                        onSelectBackgroundColor = { bgArgb -> onCommitLayer { it.copy(backgroundColorArgb = bgArgb) } },
                        onToggleBorder = {
                            onCommitLayer { layer ->
                                val nextBorder = if (layer.borderColorArgb == null) 0xFF000000L else null
                                layer.copy(borderColorArgb = nextBorder)
                            }
                        },
                        onToggleShadow = {
                            onCommitLayer { layer -> layer.copy(hasShadow = !layer.hasShadow) }
                        },
                        onPreviewOpacity = { opacity -> onPreviewLayer { it.copy(opacity = opacity) } },
                        onCommitOpacity = { onCommitLayer { it } }
                    )
                    TextSubTab.EASING -> TextTimingTabContent(
                        layer = selectedLayer,
                        totalDurationMs = totalDurationMs,
                        onSetDuration = { durationMs ->
                            onCommitLayer { layer ->
                                val maxEnd = totalDurationMs.coerceAtLeast(layer.startMs + TextLayer.MIN_DURATION_MS)
                                val targetEnd = (layer.startMs + durationMs)
                                    .coerceIn(layer.startMs + TextLayer.MIN_DURATION_MS, maxEnd)
                                layer.copy(endMs = targetEnd)
                            }
                        },
                        onSpanFullVideo = {
                            onCommitLayer { layer ->
                                layer.copy(
                                    startMs = 0L,
                                    endMs = totalDurationMs.coerceAtLeast(TextLayer.MIN_DURATION_MS)
                                )
                            }
                        }
                    )
                    TextSubTab.STYLE -> TextStyleTabContent(
                        layer = selectedLayer,
                        savedStyles = savedStyles,
                        isAutoCaptionRunning = isAutoCaptionRunning,
                        onApplyPreset = onApplyStylePreset,
                        onSaveCurrentStyle = onSaveCurrentStyle,
                        onApplySavedStyle = onApplySavedStyle,
                        onDeleteSavedStyle = onDeleteSavedStyle,
                        onGenerateAutoCaptions = onGenerateAutoCaptions,
                        onSetCaptionAnimation = onSetCaptionAnimation,
                        onUpdateCaptionWord = onUpdateCaptionWord,
                        onExportSrt = onExportSrt
                    )
                }
            }
        }

        // 5-tab Text Sub-Toolbar (Text | Align | Color | Easing | Style)
        VakEditBottomToolBar {
            TextSubTab.entries.forEach { tab ->
                val icon = when (tab) {
                    TextSubTab.TEXT -> Lucide.Type
                    TextSubTab.ALIGN -> Lucide.AlignCenter
                    TextSubTab.COLOR -> Lucide.Palette
                    TextSubTab.EASING -> Lucide.Clock
                    TextSubTab.STYLE -> Lucide.Sparkles
                }
                VakEditToolItem(
                    icon = icon,
                    label = tab.label,
                    isSelected = activeSubTab == tab,
                    useRainbowRing = tab == TextSubTab.COLOR,
                    onClick = { onSelectSubTab(tab) }
                )
            }
        }
    }
}

@Composable
private fun TextFontTabContent(
    layer: TextLayer,
    selectedLayerIds: Set<String> = emptySet(),
    onEditText: () -> Unit,
    onAddLayer: () -> Unit,
    onOpenAudioToText: (() -> Unit)? = null,
    onToggleLock: (() -> Unit)? = null,
    onToggleVisibility: (() -> Unit)? = null,
    onSplitLayer: (() -> Unit)? = null,
    onDuplicateLayer: (() -> Unit)? = null,
    onDeleteLayer: (() -> Unit)? = null,
    onMergeSelectedLayers: (() -> Unit)? = null,
    onSelectFont: (String) -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .weight(1f)
                    .clip(shapes.sm)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.sm)
                    .clickable(onClick = onEditText)
                    .padding(horizontal = spacing.md, vertical = 10.dp)
            ) {
                Text(
                    text = layer.text,
                    style = typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Icon(
                    imageVector = Lucide.Pencil,
                    contentDescription = "Edit text",
                    tint = colors.accentPurple,
                    modifier = Modifier.size(16.dp)
                )
            }
            VakEditPillButton(
                text = "New",
                leadingIcon = Lucide.Plus,
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                onClick = onAddLayer
            )
            if (onOpenAudioToText != null) {
                VakEditPillButton(
                    text = "STT",
                    leadingIcon = Lucide.Sparkles,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onOpenAudioToText
                )
            }
        }

        // Multilayer quick-actions row: Split, Duplicate, Visibility, Lock, Merge, Delete
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            if (onSplitLayer != null) {
                VakEditPillButton(
                    text = "Split",
                    leadingIcon = Lucide.Scissors,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    enabled = !layer.isLocked,
                    onClick = onSplitLayer
                )
            }
            if (onDuplicateLayer != null) {
                VakEditPillButton(
                    text = "Duplicate",
                    leadingIcon = Lucide.Copy,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDuplicateLayer
                )
            }
            if (onToggleVisibility != null) {
                VakEditPillButton(
                    text = if (layer.isHidden) "Show" else "Hide",
                    leadingIcon = if (layer.isHidden) Lucide.EyeOff else Lucide.Eye,
                    variant = if (layer.isHidden) VakEditPillVariant.Primary else VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onToggleVisibility
                )
            }
            if (onToggleLock != null) {
                VakEditPillButton(
                    text = if (layer.isLocked) "Unlock" else "Lock",
                    leadingIcon = if (layer.isLocked) Lucide.Lock else Lucide.LockOpen,
                    variant = if (layer.isLocked) VakEditPillVariant.Primary else VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onToggleLock
                )
            }
            if (onMergeSelectedLayers != null && selectedLayerIds.size >= 2) {
                VakEditPillButton(
                    text = "Merge (${selectedLayerIds.size})",
                    leadingIcon = Lucide.Layers,
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    onClick = onMergeSelectedLayers
                )
            }
            if (onDeleteLayer != null) {
                VakEditPillButton(
                    text = "Delete",
                    leadingIcon = Lucide.Trash2,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    enabled = !layer.isLocked,
                    onClick = onDeleteLayer
                )
            }
        }

        // Bundled OFL font picker wheel strip (Figma Frame 14)
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            VakEditOverlayFonts.All.forEach { option ->
                val isSelected = layer.fontId == option.id
                val family = rememberOverlayFontFamily(option.id)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectFont(option.id) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = option.displayName,
                        style = typography.bodyMedium.copy(fontFamily = family),
                        color = if (isSelected) colors.accentPurple else colors.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TextAlignTabContent(
    layer: TextLayer,
    onSelectAlignment: (TextAlignment) -> Unit,
    onPreviewLayer: ((TextLayer) -> TextLayer) -> Unit,
    onCommitLayer: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                TextAlignment.START to Lucide.AlignLeft,
                TextAlignment.CENTER to Lucide.AlignCenter,
                TextAlignment.END to Lucide.AlignRight
            ).forEach { (alignment, icon) ->
                val isSelected = layer.alignment == alignment
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectAlignment(alignment) }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = alignment.name,
                        tint = if (isSelected) colors.accentPurple else colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        VakEditLabeledSlider(
            value = layer.fontSizeSp,
            onValueChange = { sizeSp -> onPreviewLayer { it.copy(fontSizeSp = sizeSp) } },
            onValueChangeFinished = onCommitLayer,
            valueRange = 14f..64f,
            defaultValue = TextLayer.DEFAULT_FONT_SIZE_SP,
            leadingIcon = Lucide.ALargeSmall,
            valueFormatter = { "${it.roundToInt()}sp" }
        )

        VakEditLabeledSlider(
            value = layer.letterSpacingEm,
            onValueChange = { ls -> onPreviewLayer { it.copy(letterSpacingEm = ls) } },
            onValueChangeFinished = onCommitLayer,
            valueRange = -0.05f..0.40f,
            defaultValue = 0f,
            leadingIcon = Lucide.MoveHorizontal,
            valueFormatter = { "${(it * 100f).roundToInt()}" }
        )

        VakEditLabeledSlider(
            value = layer.lineHeightMultiplier,
            onValueChange = { lh -> onPreviewLayer { it.copy(lineHeightMultiplier = lh) } },
            onValueChangeFinished = onCommitLayer,
            valueRange = 0.8f..2.2f,
            defaultValue = 1.2f,
            leadingIcon = Lucide.MoveVertical
        )
    }
}

@Composable
private fun TextColorTabContent(
    layer: TextLayer,
    onSelectColor: (Long) -> Unit,
    onSelectBackgroundColor: (Long?) -> Unit,
    onToggleBorder: () -> Unit,
    onToggleShadow: () -> Unit,
    onPreviewOpacity: (Float) -> Unit,
    onCommitOpacity: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        // Contiguous Frame 15 swatch strip (12dp radius)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.md)
                .background(colors.surfaceCard)
                .padding(spacing.sm)
        ) {
            VakEditColors.TextColorSwatches.forEach { swatch ->
                val swatchArgb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                val isSelected = (layer.textColorArgb and 0xFFFFFFFFL) == swatchArgb
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(shapes.xs)
                        .background(swatch)
                        .then(
                            if (isSelected) Modifier.border(2.dp, colors.accentPurple, shapes.xs)
                            else Modifier
                        )
                        .clickable { onSelectColor(swatchArgb) }
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            val hasBorder = layer.borderColorArgb != null
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(shapes.sm)
                    .background(if (hasBorder) colors.surfaceSegmentedActive else colors.surfaceCard)
                    .border(
                        width = 1.dp,
                        color = if (hasBorder) colors.accentPurple else colors.borderSubtle,
                        shape = shapes.sm
                    )
                    .clickable(onClick = onToggleBorder)
            ) {
                Text(
                    text = if (hasBorder) "Border: On" else "Border: Off",
                    style = typography.labelMedium,
                    color = if (hasBorder) colors.accentPurple else colors.textPrimary
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(shapes.sm)
                    .background(if (layer.hasShadow) colors.surfaceSegmentedActive else colors.surfaceCard)
                    .border(
                        width = 1.dp,
                        color = if (layer.hasShadow) colors.accentPurple else colors.borderSubtle,
                        shape = shapes.sm
                    )
                    .clickable(onClick = onToggleShadow)
            ) {
                Text(
                    text = if (layer.hasShadow) "Shadow: On" else "Shadow: Off",
                    style = typography.labelMedium,
                    color = if (layer.hasShadow) colors.accentPurple else colors.textPrimary
                )
            }
        }

        VakEditLabeledSlider(
            value = layer.opacity,
            onValueChange = onPreviewOpacity,
            onValueChangeFinished = onCommitOpacity,
            valueRange = 0.1f..1f,
            defaultValue = 1.0f,
            leadingIcon = Lucide.Eye,
            valueFormatter = { "${(it * 100f).roundToInt()}%" }
        )

        // Background color row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Text("Bg:", style = typography.labelMedium, color = colors.textSecondary)
            val bgOptions: List<Pair<String, Long?>> = listOf(
                "None" to null,
                "Black" to 0xCC000000L,
                "Purple" to 0xCC7A78FFL,
                "Yellow" to 0xCCFFDF36L,
                "White" to 0xCCFFFFFFL
            )
            bgOptions.forEach { (label, bgArgb) ->
                val isSelected = layer.backgroundColorArgb == bgArgb
                Box(
                    modifier = Modifier
                        .clip(shapes.pill)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(1.dp, if (isSelected) colors.accentPurple else colors.borderSubtle, shapes.pill)
                        .clickable { onSelectBackgroundColor(bgArgb) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(label, style = typography.labelMedium, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun TextTimingTabContent(
    layer: TextLayer,
    totalDurationMs: Long,
    onSetDuration: (Long) -> Unit,
    onSpanFullVideo: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val currentDurSec = ((layer.endMs - layer.startMs) / 100f).roundToInt() / 10f

    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Text(
            text = "Layer duration: ${currentDurSec}s • Drag purple handles on timeline for exact timing",
            style = typography.labelRegular,
            color = colors.textSecondary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                "1.5s" to 1_500L,
                "3.0s" to 3_000L,
                "5.0s" to 5_000L
            ).forEach { (label, durMs) ->
                val isSelected = kotlin.math.abs((layer.endMs - layer.startMs) - durMs) < 150L
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSetDuration(durMs) }
                ) {
                    Text(
                        text = label,
                        style = typography.labelMedium,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary
                    )
                }
            }
            val isFull = layer.startMs == 0L && layer.endMs >= totalDurationMs
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1.2f)
                    .height(36.dp)
                    .clip(shapes.sm)
                    .background(if (isFull) colors.surfaceSegmentedActive else colors.surfaceCard)
                    .border(
                        width = 1.dp,
                        color = if (isFull) colors.accentPurple else colors.borderSubtle,
                        shape = shapes.sm
                    )
                    .clickable(onClick = onSpanFullVideo)
            ) {
                Text(
                    text = "Full Clip",
                    style = typography.labelMedium,
                    color = if (isFull) colors.accentPurple else colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun TextStyleTabContent(
    layer: TextLayer,
    savedStyles: List<SavedTextStyle>,
    isAutoCaptionRunning: Boolean,
    onApplyPreset: (TextStylePreset) -> Unit,
    onSaveCurrentStyle: ((String) -> Unit)?,
    onApplySavedStyle: ((SavedTextStyle) -> Unit)?,
    onDeleteSavedStyle: ((String) -> Unit)?,
    onGenerateAutoCaptions: ((CloudCaptionMode, TextStylePreset?, String?) -> Unit)?,
    onSetCaptionAnimation: ((String, CaptionAnimationStyle) -> Unit)? = null,
    onUpdateCaptionWord: ((String, String, String, Long, Long) -> Unit)? = null,
    onExportSrt: (() -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var showSavePrompt by remember { mutableStateOf(false) }
    var draftStyleName by remember { mutableStateOf("") }
    var selectedPresetForAi by remember { mutableStateOf<TextStylePreset?>(null) }
    var selectedSavedStyleIdForAi by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        if (onSaveCurrentStyle != null || onGenerateAutoCaptions != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (onSaveCurrentStyle != null) {
                    VakEditPillButton(
                        text = "Save Style",
                        leadingIcon = Lucide.BookmarkPlus,
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = { showSavePrompt = !showSavePrompt }
                    )
                }
                if (onGenerateAutoCaptions != null) {
                    VakEditPillButton(
                        text = if (isAutoCaptionRunning) "Transcribing..." else "Auto Caption (AI)",
                        leadingIcon = Lucide.Sparkles,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        enabled = !isAutoCaptionRunning,
                        onClick = {
                            onGenerateAutoCaptions(
                                CloudCaptionMode.MULTI_LAYER,
                                selectedPresetForAi,
                                selectedSavedStyleIdForAi
                            )
                        }
                    )
                }
                if (onExportSrt != null) {
                    VakEditPillButton(
                        text = ".SRT",
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = onExportSrt
                    )
                }
            }
        }

        if (onSetCaptionAnimation != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                CaptionAnimationStyle.entries.forEach { anim ->
                    val selected = layer.captionAnimation == anim
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (selected) colors.accentPurple else colors.surfaceCard)
                            .border(1.dp, if (selected) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSetCaptionAnimation(layer.id, anim) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(anim.displayName, style = typography.labelMedium, color = colors.textPrimary)
                    }
                }
            }
        }

        if (layer.words.isNotEmpty() && onUpdateCaptionWord != null) {
            var editingWord by remember { mutableStateOf<CaptionWord?>(null) }
            var wordDraft by remember { mutableStateOf("") }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                layer.words.forEach { w ->
                    Box(
                        modifier = Modifier
                            .clip(shapes.sm)
                            .background(colors.surfaceCard)
                            .border(1.dp, colors.borderSubtle, shapes.sm)
                            .clickable {
                                editingWord = w
                                wordDraft = w.text
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("${w.text} (${w.startMs}ms)", style = typography.labelRegular, color = colors.textPrimary)
                    }
                }
            }
            val activeEdit = editingWord
            if (activeEdit != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = wordDraft,
                        onValueChange = { wordDraft = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    VakEditPillButton(
                        text = "Save Word",
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        onClick = {
                            onUpdateCaptionWord(layer.id, activeEdit.id, wordDraft, activeEdit.startMs, activeEdit.endMs)
                            editingWord = null
                        }
                    )
                }
            }
        }

        if (showSavePrompt && onSaveCurrentStyle != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = draftStyleName,
                    onValueChange = { draftStyleName = it },
                    singleLine = true,
                    placeholder = { Text("Style name", style = typography.labelRegular) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentPurple,
                        unfocusedBorderColor = colors.borderSubtle
                    ),
                    modifier = Modifier.weight(1f)
                )
                VakEditPillButton(
                    text = "Save",
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    enabled = draftStyleName.isNotBlank(),
                    onClick = {
                        onSaveCurrentStyle(draftStyleName.trim())
                        draftStyleName = ""
                        showSavePrompt = false
                    }
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            savedStyles.forEach { saved ->
                val family = rememberOverlayFontFamily(saved.fontId)
                val isSelected = layer.fontId == saved.fontId &&
                    (layer.textColorArgb and 0xFFFFFFFFL) == (saved.textColorArgb and 0xFFFFFFFFL)
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .height(62.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceSegmentedActive)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable {
                            selectedSavedStyleIdForAi = saved.id
                            selectedPresetForAi = null
                            onApplySavedStyle?.invoke(saved)
                        }
                        .padding(horizontal = spacing.sm)
                ) {
                    Text(
                        text = saved.name,
                        style = typography.bodyMedium.copy(fontFamily = family),
                        color = Color(saved.textColorArgb),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    if (onDeleteSavedStyle != null) {
                        Icon(
                            imageVector = Lucide.X,
                            contentDescription = "Delete style ${saved.name}",
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp)
                                .size(14.dp)
                                .clickable { onDeleteSavedStyle(saved.id) }
                        )
                    }
                }
            }

            TextStylePreset.entries.forEach { preset ->
                val family = rememberOverlayFontFamily(preset.fontId)
                val isSelected = layer.fontId == preset.fontId &&
                    (layer.textColorArgb and 0xFFFFFFFFL) == (preset.textColorArgb and 0xFFFFFFFFL)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(108.dp)
                        .height(62.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceCard)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable {
                            selectedPresetForAi = preset
                            selectedSavedStyleIdForAi = null
                            onApplyPreset(preset)
                        }
                        .padding(horizontal = spacing.sm)
                ) {
                    Text(
                        text = preset.displayName,
                        style = typography.bodyMedium.copy(fontFamily = family),
                        color = Color(preset.textColorArgb),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
