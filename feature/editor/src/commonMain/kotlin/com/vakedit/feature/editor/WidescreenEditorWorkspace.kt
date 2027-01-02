package com.vakedit.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.ZoomIn
import com.composables.icons.lucide.ZoomOut
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSplitDivider
import com.vakedit.core.designsystem.component.vakeditInteractiveHover
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.TextSubTab
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.feature.editor.canvas.TimelineCanvas
import com.vakedit.feature.editor.canvas.TimelineDefaults
import com.vakedit.feature.editor.model.BundledAudioCatalog
import com.vakedit.feature.editor.panel.AudioPanel
import com.vakedit.feature.editor.panel.CanvasPanel
import com.vakedit.feature.editor.panel.FilterPanel
import com.vakedit.feature.editor.panel.KeyframePanel
import com.vakedit.feature.editor.panel.MaskingPanel
import com.vakedit.feature.editor.panel.SpeedPanel
import com.vakedit.feature.editor.panel.StickersAndTtsPanel
import com.vakedit.feature.editor.panel.TextPanel
import com.vakedit.feature.editor.panel.TransitionsPanel
import com.vakedit.feature.editor.panel.VideoOverlayPanel

private enum class WidescreenBinSection(val label: String) {
    MEDIA("Media"),
    AUDIO("Audio"),
    LUTS("LUTs"),
    TEXT("Text")
}

/**
 * Pro NLE 3-Pane Widescreen Workspace rendered when `VakEditWindowSizeClass.Expanded` is active:
 * - **Left Pane:** Media Bin, Bundled Audio/SFX Library, and LUT/Text Preset Browser.
 * - **Center Pane:** Scalable Video Preview Canvas + Transport Controls.
 * - **Right Pane:** Context-sensitive Inspector Panel (Canvas, Filter, Speed, Text, Overlay, Audio, Animate).
 * - **Bottom Pane (Full Width):** Multi-Track Timeline with horizontal scrollbar, zoom slider, and right-click menu.
 */
@Composable
internal fun WidescreenEditorWorkspace(
    project: VideoProject,
    state: EditorUiState,
    playback: PlaybackState,
    viewModel: EditorViewModel,
    launchAudioPicker: () -> Unit,
    launchMediaPermission: () -> Unit,
    onAddClipFromPicker: (() -> Unit)?,
    previewViewport: @Composable (Modifier) -> Unit,
    transportBar: @Composable () -> Unit,
    selectedCustomMaskPointIndex: Int = 0,
    onSelectCustomMaskPoint: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val density = LocalDensity.current

    var leftPaneWidthDp by remember { mutableFloatStateOf(260f) }
    var rightPaneWidthDp by remember { mutableFloatStateOf(320f) }
    var timelineHeightDp by remember { mutableFloatStateOf(255f) }
    var activeBinSection by remember { mutableStateOf(WidescreenBinSection.MEDIA) }

    Column(modifier = modifier.fillMaxSize()) {
        // Upper 3-Pane Row (Left Bin | Center Preview | Right Inspector)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // 1. Left Pane: Media Bin, Bundled Audio/SFX, LUTs, Text Presets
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
                    WidescreenBinSection.entries.forEach { section ->
                        val selected = activeBinSection == section
                        Box(
                            modifier = Modifier
                                .clip(shapes.sm)
                                .background(if (selected) colors.accentPurple else colors.surfaceCard)
                                .vakeditInteractiveHover(shapes.sm)
                                .clickable { activeBinSection = section }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = section.label,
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
                    when (activeBinSection) {
                        WidescreenBinSection.MEDIA -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (onAddClipFromPicker != null) {
                                    VakEditPillButton(
                                        text = "Add Clip",
                                        leadingIcon = Lucide.Plus,
                                        variant = VakEditPillVariant.Primary,
                                        size = VakEditPillSize.Compact,
                                        onClick = onAddClipFromPicker,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                VakEditPillButton(
                                    text = "Overlay",
                                    leadingIcon = Lucide.Layers,
                                    variant = VakEditPillVariant.Outline,
                                    size = VakEditPillSize.Compact,
                                    onClick = viewModel::openOverlayPickerModal,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (viewModel.canImportLocalFiles) {
                                VakEditPillButton(
                                    text = "Import Local Media...",
                                    leadingIcon = Lucide.FolderOpen,
                                    variant = VakEditPillVariant.Secondary,
                                    size = VakEditPillSize.Compact,
                                    onClick = viewModel::importLocalFilesToBin,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "TIMELINE CLIPS (${project.clips.size})",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            project.clips.forEachIndexed { idx, clip ->
                                WidescreenBinItemCard(
                                    title = "Clip ${idx + 1}",
                                    subtitle = clip.sourceUri.substringAfterLast('/'),
                                    icon = Lucide.Film,
                                    isSelected = state.selectedClipId == clip.id,
                                    onClick = { viewModel.selectClip(clip.id) }
                                )
                            }
                            if (project.videoOverlays.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "VIDEO OVERLAYS (${project.videoOverlays.size})",
                                    style = typography.microBadge,
                                    color = colors.textSecondary
                                )
                                project.videoOverlays.forEach { ov ->
                                    WidescreenBinItemCard(
                                        title = ov.title,
                                        subtitle = ov.sourceUri.substringAfterLast('/'),
                                        icon = Lucide.Layers,
                                        isSelected = state.selectedOverlayId == ov.id,
                                        onClick = {
                                            viewModel.selectOverlay(ov.id)
                                            viewModel.openTool(EditorTool.Overlay())
                                        }
                                    )
                                }
                            }
                        }

                        WidescreenBinSection.AUDIO -> {
                            VakEditPillButton(
                                text = "Browse Local Audio...",
                                leadingIcon = Lucide.FolderOpen,
                                variant = VakEditPillVariant.Outline,
                                size = VakEditPillSize.Compact,
                                onClick = launchAudioPicker,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "BUNDLED MUSIC",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            BundledAudioCatalog.MusicTracks.forEach { item ->
                                WidescreenBinItemCard(
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    icon = Lucide.Music,
                                    onClick = { viewModel.addBundledAudio(item) }
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "SOUND EFFECTS",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            BundledAudioCatalog.SfxClips.forEach { item ->
                                WidescreenBinItemCard(
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    icon = Lucide.AudioLines,
                                    onClick = { viewModel.addBundledAudio(item) }
                                )
                            }
                            if (state.deviceAudioItems.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "LOCAL AUDIO FILES",
                                    style = typography.microBadge,
                                    color = colors.textSecondary
                                )
                                state.deviceAudioItems.forEach { item ->
                                    WidescreenBinItemCard(
                                        title = item.title,
                                        subtitle = item.artist,
                                        icon = Lucide.Music,
                                        onClick = { viewModel.addDeviceAudioItem(item) }
                                    )
                                }
                            }
                        }

                        WidescreenBinSection.LUTS -> {
                            val activeFilter = state.selectedOverlay?.lutFilter ?: state.selectedClip?.lutFilter
                            Text(
                                text = "COLOR GRADING (.CUBE 3D LUT)",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            LutFilter.entries.forEach { lut ->
                                WidescreenBinItemCard(
                                    title = lut.displayName,
                                    subtitle = lut.cubeAssetPath ?: "Identity / Original",
                                    icon = Lucide.Sparkles,
                                    isSelected = activeFilter == lut,
                                    onClick = {
                                        viewModel.selectLutFilter(lut)
                                        viewModel.openTool(EditorTool.Filter)
                                    }
                                )
                            }
                        }

                        WidescreenBinSection.TEXT -> {
                            VakEditPillButton(
                                text = "Add Text Layer",
                                leadingIcon = Lucide.Plus,
                                variant = VakEditPillVariant.Primary,
                                size = VakEditPillSize.Compact,
                                onClick = {
                                    viewModel.addDefaultTextLayer()
                                    viewModel.openTool(EditorTool.Text())
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "TYPOGRAPHY PRESETS",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            TextStylePreset.entries.forEach { preset ->
                                WidescreenBinItemCard(
                                    title = preset.displayName,
                                    subtitle = preset.fontId.replace('_', ' '),
                                    icon = Lucide.Type,
                                    onClick = {
                                        if (state.selectedTextLayer == null) {
                                            viewModel.addDefaultTextLayer()
                                        }
                                        viewModel.applyTextStylePreset(preset)
                                        viewModel.openTool(EditorTool.Text())
                                    }
                                )
                            }
                        }
                    }
                }
            }

            VakEditSplitDivider(
                isVerticalBar = true,
                onDragDeltaPx = { deltaPx ->
                    val deltaDp = with(density) { deltaPx.toDp().value }
                    leftPaneWidthDp = (leftPaneWidthDp + deltaDp).coerceIn(210f, 380f)
                }
            )

            // 2. Center Pane: Scalable Video Preview Canvas + Transport Bar
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.backgroundPrimary)
                    .padding(horizontal = spacing.md, vertical = spacing.xs)
            ) {
                previewViewport(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                transportBar()
            }

            VakEditSplitDivider(
                isVerticalBar = true,
                onDragDeltaPx = { deltaPx ->
                    val deltaDp = with(density) { deltaPx.toDp().value }
                    rightPaneWidthDp = (rightPaneWidthDp - deltaDp).coerceIn(260f, 440f)
                }
            )

            // 3. Right Pane: Context-Sensitive Inspector Panel
            Column(
                modifier = Modifier
                    .width(rightPaneWidthDp.dp)
                    .fillMaxHeight()
                    .background(colors.surfaceDarkest)
                    .padding(spacing.sm)
            ) {
                InspectorToolTabs(
                    activeTool = state.activeTool,
                    onSelectTool = viewModel::openTool
                )
                Spacer(modifier = Modifier.height(spacing.sm))

                val inspectorTool = if (state.activeTool == EditorTool.None) {
                    when {
                        state.selectedOverlay != null -> EditorTool.Overlay()
                        state.selectedTextLayer != null -> EditorTool.Text()
                        state.selectedStickerLayer != null -> EditorTool.Stickers
                        state.selectedAudioClip != null -> EditorTool.Audio()
                        else -> EditorTool.Filter
                    }
                } else {
                    state.activeTool
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    when (inspectorTool) {
                        EditorTool.None, EditorTool.Filter -> {
                            val activeOverlay = state.selectedOverlay
                            val activeClip = state.selectedClip
                            when {
                                activeOverlay != null -> FilterPanel(
                                    selectedFilter = activeOverlay.lutFilter,
                                    intensity = activeOverlay.lutIntensity,
                                    onSelectFilter = viewModel::selectLutFilter,
                                    onIntensityPreview = viewModel::previewLutIntensity,
                                    onIntensityCommit = viewModel::commitLutIntensity
                                )
                                activeClip != null -> FilterPanel(
                                    selectedFilter = activeClip.lutFilter,
                                    intensity = activeClip.lutIntensity,
                                    onSelectFilter = viewModel::selectLutFilter,
                                    onIntensityPreview = viewModel::previewLutIntensity,
                                    onIntensityCommit = viewModel::commitLutIntensity
                                )
                            }
                        }

                        EditorTool.Canvas -> CanvasPanel(
                            aspectRatio = project.aspectRatio,
                            cropMode = project.cropMode,
                            onSelectAspectRatio = viewModel::updateAspectRatio,
                            onSelectCropMode = viewModel::updateCropMode
                        )

                        EditorTool.Speed -> {
                            val activeOverlay = state.selectedOverlay
                            val activeClip = state.selectedClip
                            when {
                                activeOverlay != null -> SpeedPanel(
                                    overlay = activeOverlay,
                                    timelinePositionMs = playback.positionMs,
                                    onCurvePreview = { curve -> viewModel.previewOverlaySpeedCurve(activeOverlay.id, curve) },
                                    onCurveCommit = { curve -> viewModel.commitOverlaySpeedCurve(activeOverlay.id, curve) },
                                    onApplyQuickSpeed = { factor -> viewModel.applyOverlayQuickSpeed(activeOverlay.id, factor) },
                                    onPlayheadScrub = viewModel::seekTo,
                                    evaluateSpeedCurve = viewModel.evaluateSpeedCurve
                                )
                                activeClip != null -> SpeedPanel(
                                    clip = activeClip,
                                    timelinePositionMs = playback.positionMs,
                                    onCurvePreview = viewModel::previewSpeedCurve,
                                    onCurveCommit = viewModel::commitSpeedCurve,
                                    onApplyQuickSpeed = viewModel::applyQuickSpeed,
                                    onPlayheadScrub = viewModel::seekTo,
                                    evaluateSpeedCurve = viewModel.evaluateSpeedCurve
                                )
                            }
                        }

                        is EditorTool.Text -> TextPanel(
                            selectedLayer = state.selectedTextLayer,
                            activeSubTab = inspectorTool.activeSubTab,
                            totalDurationMs = playback.totalDurationMs,
                            onSelectSubTab = viewModel::selectTextSubTab,
                            onAddTextLayer = viewModel::addDefaultTextLayer,
                            onEditTextContent = viewModel::openTextContentEditor,
                            onPreviewLayer = viewModel::previewSelectedTextProperties,
                            onCommitLayer = viewModel::commitSelectedTextProperties,
                            onApplyStylePreset = viewModel::applyTextStylePreset,
                            onToggleLock = viewModel::toggleTextLock,
                            savedStyles = state.savedTextStyles,
                            isAutoCaptionRunning = state.isAutoCaptionRunning,
                            autoCaptionStatus = state.autoCaptionStatus,
                            onSaveCurrentStyle = viewModel::saveCurrentLayerAsStyle,
                            onApplySavedStyle = viewModel::applySavedTextStyle,
                            onDeleteSavedStyle = viewModel::deleteSavedTextStyle,
                            onGenerateAutoCaptions = { mode, preset, styleId ->
                                viewModel.generateAutoCaptions(mode, preset, styleId)
                            },
                            onSetCaptionAnimation = viewModel::setCaptionAnimation,
                            onUpdateCaptionWord = viewModel::updateCaptionWord,
                            onExportSrt = viewModel::exportSrt,
                            selectedLayerIds = state.selectedTextLayerIds,
                            onToggleVisibility = viewModel::toggleTextVisibility,
                            onSplitLayer = viewModel::splitTextLayerAtPlayhead,
                            onDuplicateLayer = viewModel::duplicateTextLayer,
                            onDeleteLayer = viewModel::deleteTextLayer,
                            onMergeSelectedLayers = viewModel::mergeSelectedTextLayers,
                            audioToTextDraft = state.audioToTextDraft,
                            onSelectAudioToTextLanguage = viewModel::setAudioToTextLanguage,
                            onStartAudioToText = { viewModel.startAudioToTextTranscription() },
                            onCancelAudioToText = viewModel::cancelAudioToTextTranscription,
                            onRetryAudioToText = viewModel::retryAudioToTextTranscription,
                            onEditTranscriptionSegment = viewModel::updateTranscriptionSegmentText,
                            onToggleTranscriptionSegment = viewModel::toggleTranscriptionSegmentSelected,
                            onSelectAllTranscriptionSegments = viewModel::selectAllTranscriptionSegments,
                            onSelectTextApplicationMode = viewModel::setAudioToTextApplicationMode,
                            onToggleApplySelectedOnly = viewModel::setAudioToTextApplySelectedOnly,
                            onSelectTargetTrackLane = viewModel::setAudioToTextTargetTrackLane,
                            onSelectAudioToTextPreset = viewModel::setAudioToTextStylePreset,
                            onSelectAudioToTextAnimation = viewModel::setAudioToTextCaptionAnimation,
                            onApplyAudioToText = viewModel::applyAudioToTextDraft,
                            modifier = Modifier.height(460.dp)
                        )

                        is EditorTool.Audio -> AudioPanel(
                            audioClips = project.audioClips,
                            selectedAudioClip = state.selectedAudioClip,
                            activeTab = inspectorTool.activeTab,
                            currentPositionMs = playback.positionMs,
                            totalDurationMs = playback.totalDurationMs,
                            hasMediaPermission = state.hasMediaPermission,
                            deviceAudioItems = state.deviceAudioItems,
                            onTabChange = viewModel::setAudioPanelTab,
                            onSelectAudioClip = viewModel::selectAudioClip,
                            onAddAudio = viewModel::addBundledAudio,
                            onAddDeviceAudio = viewModel::addDeviceAudioItem,
                            onBrowseAudioFile = launchAudioPicker,
                            onRequestMediaPermission = launchMediaPermission,
                            onPreviewVolume = viewModel::previewAudioVolume,
                            onPreviewAudioProperties = viewModel::previewAudioProperties,
                            onCommitAudioProperties = viewModel::commitAudioProperties,
                            onCommitAudioChange = viewModel::commitAudioClipChange,
                            onToggleMute = viewModel::toggleAudioMute,
                            onDuplicateAudio = viewModel::duplicateAudioClip,
                            onDeleteAudio = viewModel::deleteAudioClip,
                            selectedVideoClip = state.selectedClip,
                            onPreviewVideoVolume = viewModel::previewClipVolume,
                            onCommitVideoVolume = viewModel::commitClipVolume,
                            onToggleVideoMute = viewModel::toggleClipMute,
                            onExtractVideoAudio = viewModel::extractAudioFromSelectedVideo,
                            onToggleAudioLock = viewModel::toggleAudioLock,
                            isAutoCaptionRunning = state.isAutoCaptionRunning,
                            autoCaptionStatus = state.autoCaptionStatus,
                            onTranscribeAudioToText = { audioId ->
                                viewModel.startAudioToTextTranscription(audioId)
                                viewModel.openTool(EditorTool.Text(TextSubTab.TEXT))
                            },
                            enableVerticalScroll = false
                        )

                        is EditorTool.Overlay -> VideoOverlayPanel(
                            overlays = project.videoOverlays,
                            selectedOverlay = state.selectedOverlay,
                            activeSubTab = inspectorTool.activeSubTab,
                            currentPositionMs = playback.positionMs,
                            totalDurationMs = playback.totalDurationMs,
                            selectedEasing = state.selectedKeyframeEasing,
                            evaluateKeyframes = viewModel.evaluateKeyframes,
                            onSelectSubTab = viewModel::selectOverlaySubTab,
                            onSelectOverlay = viewModel::selectOverlay,
                            onAddOverlayClick = viewModel::openOverlayPickerModal,
                            onPreviewOverlay = viewModel::previewSelectedOverlayProperties,
                            onCommitOverlay = viewModel::commitSelectedOverlayProperties,
                            onCommitSliderChange = viewModel::commitOverlaySliderChange,
                            onSelectOverlayFilter = viewModel::selectOverlayLutFilter,
                            onDuplicateOverlay = viewModel::duplicateVideoOverlay,
                            onDeleteOverlay = viewModel::deleteVideoOverlay,
                            onBringToFront = viewModel::bringOverlayToFront,
                            onSendToBack = viewModel::sendOverlayToBack,
                            onSelectEasing = viewModel::setKeyframeEasing,
                            onToggleKeyframe = viewModel::toggleOrUpsertKeyframeAtPlayhead,
                            onPreviousKeyframe = viewModel::jumpToPreviousKeyframe,
                            onNextKeyframe = viewModel::jumpToNextKeyframe,
                            onUpdateKeyframeTransform = viewModel::updateKeyframePropertyAtPlayhead,
                            onApplyKeyframePreset = viewModel::applyKeyframePreset,
                            onToggleLock = viewModel::toggleOverlayLock,
                            onOpenMask = { viewModel.openTool(EditorTool.Mask) },
                            onExtractOverlayAudio = viewModel::extractAudioFromSelectedVideo,
                            onPreviewSpeedCurve = viewModel::previewOverlaySpeedCurve,
                            onCommitSpeedCurve = viewModel::commitOverlaySpeedCurve,
                            onApplyQuickSpeed = viewModel::applyOverlayQuickSpeed,
                            onPlayheadScrub = viewModel::seekTo,
                            evaluateSpeedCurve = viewModel.evaluateSpeedCurve,
                            enableVerticalScroll = false
                        )

                        EditorTool.Keyframe -> {
                            val targetType = state.keyframeTargetType
                            val (hasTarget, label, kfs, relOffset, evalTf) = resolveKeyframeUiState(
                                state = state,
                                playback = playback,
                                viewModel = viewModel
                            )
                            KeyframePanel(
                                targetType = targetType,
                                hasTarget = hasTarget,
                                targetLabel = label,
                                keyframes = kfs,
                                currentOffsetMs = relOffset,
                                evaluatedTransform = evalTf,
                                selectedEasing = state.selectedKeyframeEasing,
                                evaluateKeyframes = viewModel.evaluateKeyframes,
                                onSelectTargetType = viewModel::selectKeyframeTarget,
                                onSelectEasing = viewModel::setKeyframeEasing,
                                onToggleKeyframe = viewModel::toggleOrUpsertKeyframeAtPlayhead,
                                onPreviousKeyframe = viewModel::jumpToPreviousKeyframe,
                                onNextKeyframe = viewModel::jumpToNextKeyframe,
                                onUpdateTransformAtPlayhead = viewModel::updateKeyframePropertyAtPlayhead,
                                onApplyPreset = viewModel::applyKeyframePreset,
                                enableVerticalScroll = false
                            )
                        }
                        EditorTool.Mask -> {
                            val maskOv = state.selectedOverlay
                            val maskClip = if (maskOv == null) state.selectedClip else null
                            val hasTarget = maskOv != null || maskClip != null
                            val mask = maskOv?.mask ?: maskClip?.mask ?: LayerMask()
                            val offsetMs = when {
                                maskOv != null -> (playback.positionMs - maskOv.timelineStartMs)
                                    .coerceIn(0L, viewModel.evaluateSpeedCurve.calculateEffectiveDurationMs(maskOv))
                                maskClip != null -> (playback.positionMs - maskClip.timelineStartMs)
                                    .coerceIn(0L, viewModel.evaluateSpeedCurve.calculateEffectiveDurationMs(maskClip))
                                else -> 0L
                            }
                            val label = when {
                                maskOv != null -> "Overlay • ${maskOv.title}"
                                maskClip != null -> "Main Clip"
                                else -> "Mask"
                            }
                            MaskingPanel(
                                targetLabel = label,
                                hasTarget = hasTarget,
                                mask = mask,
                                currentOffsetMs = offsetMs,
                                selectedCustomPointIndex = selectedCustomMaskPointIndex,
                                onSelectCustomPoint = onSelectCustomMaskPoint,
                                onPreviewMask = viewModel::previewActiveMask,
                                onCommitDragMask = viewModel::commitActiveMask,
                                onSetMask = viewModel::setActiveMask,
                                onToggleKeyframe = viewModel::toggleMaskKeyframeAtPlayhead,
                                onPreviousKeyframe = viewModel::jumpToPreviousMaskKeyframe,
                                onNextKeyframe = viewModel::jumpToNextMaskKeyframe,
                                onCancel = viewModel::cancelSubPanel,
                                onCommit = viewModel::commitSubPanel,
                                evaluateMask = viewModel.evaluateMask,
                                enableVerticalScroll = false
                            )
                        }
                        EditorTool.Transition -> TransitionsPanel(
                            clip = state.selectedClip,
                            cutContext = state.activeTransitionCut,
                            onPreviewTransition = { clipId, trans, playCut ->
                                viewModel.previewClipTransition(clipId, trans, playCut)
                            },
                            onApplyToAllCuts = { trans ->
                                viewModel.applyTransitionToAllCuts(trans)
                            },
                            onCancel = viewModel::cancelSubPanel,
                            onCommit = viewModel::commitSubPanel,
                            enableVerticalScroll = false
                        )
                        EditorTool.Stickers -> StickersAndTtsPanel(
                            onAddSticker = viewModel::addStickerLayer,
                            onGenerateTts = { text -> viewModel.generateTtsAudio(text) },
                            onDone = { viewModel.openTool(EditorTool.None) },
                            selectedSticker = state.selectedStickerLayer,
                            onToggleStickerLock = viewModel::toggleStickerLock,
                            onDuplicateSticker = viewModel::duplicateStickerLayer,
                            onDeleteSticker = viewModel::deleteStickerLayer
                        )
                        else -> Unit
                    }
                }
            }
        }

        VakEditSplitDivider(
            isVerticalBar = false,
            onDragDeltaPx = { deltaPx ->
                val deltaDp = with(density) { deltaPx.toDp().value }
                timelineHeightDp = (timelineHeightDp - deltaDp).coerceIn(170f, 380f)
            }
        )

        // 4. Bottom Full-Width Pane: Timeline Action Strip + Zoom Slider + Multi-Track Timeline
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(timelineHeightDp.dp)
                .background(colors.backgroundPrimary)
        ) {
            WidescreenTimelineActionBar(
                pixelsPerMs = state.timelinePixelsPerMs,
                onPixelsPerMsChange = viewModel::updateTimelineZoom,
                canExtractAudio = state.selectedOverlay != null || state.selectedClip != null,
                canAutoCaption = state.selectedAudioClip != null ||
                    state.selectedOverlay != null ||
                    state.selectedClip != null,
                isAutoCaptionRunning = state.isAutoCaptionRunning,
                isSelectedLocked = state.isSelectedItemLocked,
                hasSelectedItem = state.hasSelectedTimelineItem,
                canDeleteSelected = state.canDeleteSelectedItem,
                onSplitClick = viewModel::splitSelectedOrPlayheadClip,
                onExtractAudioClick = viewModel::extractAudioFromSelectedVideo,
                onAutoCaptionClick = { viewModel.generateAutoCaptions() },
                onToggleLockClick = viewModel::toggleLockSelectedItem,
                onDuplicateClick = viewModel::duplicateSelectedItem,
                onDeleteClick = viewModel::deleteSelectedItem
            )

            TimelineCanvas(
                project = project,
                positionMs = playback.positionMs,
                pixelsPerMs = state.timelinePixelsPerMs,
                onPixelsPerMsChange = viewModel::updateTimelineZoom,
                onSeek = viewModel::seekTo,
                selectedClipId = state.selectedClipId,
                selectedOverlayId = state.selectedOverlayId,
                selectedTextLayerId = state.selectedTextLayerId,
                selectedStickerLayerId = state.selectedStickerLayerId,
                selectedAudioClipId = state.selectedAudioClipId,
                onSelectClip = viewModel::selectClip,
                onSelectOverlay = { id ->
                    viewModel.selectOverlay(id)
                    if (id != null) viewModel.openTool(EditorTool.Overlay())
                },
                onSelectTextLayer = { id ->
                    viewModel.selectTextLayer(id)
                    if (id != null) viewModel.openTool(EditorTool.Text())
                },
                onSelectStickerLayer = { id ->
                    viewModel.selectStickerLayer(id)
                    if (id != null) viewModel.openTool(EditorTool.Stickers)
                },
                onSelectAudioClip = { id ->
                    viewModel.selectAudioClip(id)
                    if (id != null) viewModel.openTool(EditorTool.Audio())
                },
                onTrimClipPreview = viewModel::previewTrimClip,
                onTrimClipCommit = { viewModel.commitTrimClip() },
                onTrimOverlayPreview = viewModel::previewOverlayTrim,
                onTrimOverlayCommit = { viewModel.commitOverlayTrim() },
                onTrimTextLayerPreview = viewModel::previewTextTiming,
                onTrimTextLayerCommit = { viewModel.commitTextTransform() },
                onTrimStickerLayerPreview = viewModel::previewStickerTiming,
                onTrimStickerLayerCommit = { viewModel.commitStickerTransform() },
                onTrimAudioPreview = viewModel::previewAudioTrim,
                onTrimAudioCommit = { viewModel.commitAudioClipChange() },
                onMoveClip = viewModel::moveMainClip,
                onMoveOverlayPreview = viewModel::previewMoveVideoOverlay,
                onMoveOverlayCommit = { viewModel.commitMoveVideoOverlay() },
                onMoveTextLayerPreview = viewModel::previewMoveTextLayer,
                onMoveTextLayerCommit = { viewModel.commitMoveTextLayer() },
                onMoveStickerLayerPreview = viewModel::previewMoveStickerLayer,
                onMoveStickerLayerCommit = { viewModel.commitMoveStickerLayer() },
                onMoveAudioPreview = viewModel::previewMoveAudioClip,
                onMoveAudioCommit = { viewModel.commitMoveAudioClip() },
                onAddClipClick = onAddClipFromPicker,
                onAddOverlayClick = viewModel::openOverlayPickerModal,
                onAddTextClick = {
                    viewModel.addDefaultTextLayer()
                    viewModel.openTool(EditorTool.Text(TextSubTab.TEXT))
                },
                onAddStickerClick = { viewModel.openTool(EditorTool.Stickers) },
                onAddAudioClick = { viewModel.openTool(EditorTool.Audio()) },
                onTransitionClick = viewModel::openTransitionForCut,
                onContextSplit = viewModel::splitSelectedOrPlayheadClip,
                onContextDuplicate = viewModel::duplicateSelectedItem,
                onContextResetSpeed = viewModel::resetSelectedSpeed,
                onContextToggleLock = viewModel::toggleLockSelectedItem,
                onContextDelete = viewModel::deleteSelectedItem,
                isSelectedLocked = state.isSelectedItemLocked,
                canDeleteSelected = state.canDeleteSelectedItem,
                showHorizontalScrollbar = true,
                frameExtractor = viewModel.frameExtractor,
                speedCurveEvaluator = viewModel.evaluateSpeedCurve,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun InspectorToolTabs(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val items: List<Pair<String, EditorTool>> = listOf(
        "Filter" to EditorTool.Filter,
        "Canvas" to EditorTool.Canvas,
        "Mask" to EditorTool.Mask,
        "Speed" to EditorTool.Speed,
        "Transition" to EditorTool.Transition,
        "Text" to EditorTool.Text(),
        "Stickers" to EditorTool.Stickers,
        "Overlay" to EditorTool.Overlay(),
        "Audio" to EditorTool.Audio(),
        "Animate" to EditorTool.Keyframe
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        items.forEach { (label, tool) ->
            val selected = when (tool) {
                is EditorTool.Text -> activeTool is EditorTool.Text
                is EditorTool.Overlay -> activeTool is EditorTool.Overlay
                is EditorTool.Audio -> activeTool is EditorTool.Audio
                else -> activeTool == tool
            }
            Box(
                modifier = Modifier
                    .clip(shapes.sm)
                    .background(if (selected) colors.surfaceSegmentedActive else colors.surfaceCard)
                    .border(
                        width = 1.dp,
                        color = if (selected) colors.accentPurple else colors.borderSubtle,
                        shape = shapes.sm
                    )
                    .vakeditInteractiveHover(shapes.sm)
                    .clickable { onSelectTool(tool) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label,
                    style = typography.microBadge,
                    color = if (selected) colors.textPrimary else colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun WidescreenTimelineActionBar(
    pixelsPerMs: Float,
    onPixelsPerMsChange: (Float) -> Unit,
    canExtractAudio: Boolean,
    canAutoCaption: Boolean,
    isAutoCaptionRunning: Boolean,
    isSelectedLocked: Boolean,
    hasSelectedItem: Boolean,
    canDeleteSelected: Boolean,
    onSplitClick: () -> Unit,
    onExtractAudioClick: () -> Unit,
    onAutoCaptionClick: () -> Unit,
    onToggleLockClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(colors.surfaceElevated)
            .padding(horizontal = spacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            TimelineActionChip(icon = Lucide.Scissors, label = "Split (S)", onClick = onSplitClick)
            TimelineActionChip(
                icon = Lucide.AudioLines,
                label = "Extract Audio",
                enabled = canExtractAudio && !isSelectedLocked,
                onClick = onExtractAudioClick
            )
            TimelineActionChip(
                icon = Lucide.Sparkles,
                label = if (isAutoCaptionRunning) "Transcribing..." else "Audio→Text",
                enabled = canAutoCaption && !isAutoCaptionRunning,
                onClick = onAutoCaptionClick
            )
            TimelineActionChip(
                icon = if (isSelectedLocked) Lucide.Lock else Lucide.LockOpen,
                label = if (isSelectedLocked) "Unlock" else "Lock",
                enabled = hasSelectedItem,
                onClick = onToggleLockClick
            )
            TimelineActionChip(icon = Lucide.Copy, label = "Duplicate", onClick = onDuplicateClick)
            TimelineActionChip(
                icon = Lucide.Trash2,
                label = "Delete",
                enabled = canDeleteSelected,
                onClick = onDeleteClick
            )
        }

        // Timeline Zoom Slider
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.width(210.dp)
        ) {
            IconButton(
                onClick = {
                    onPixelsPerMsChange(
                        (pixelsPerMs * 0.8f).coerceIn(
                            TimelineDefaults.MIN_PIXELS_PER_MS,
                            TimelineDefaults.MAX_PIXELS_PER_MS
                        )
                    )
                },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Lucide.ZoomOut,
                    contentDescription = "Zoom out",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Slider(
                value = pixelsPerMs,
                onValueChange = onPixelsPerMsChange,
                valueRange = TimelineDefaults.MIN_PIXELS_PER_MS..TimelineDefaults.MAX_PIXELS_PER_MS,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accentPurple,
                    activeTrackColor = colors.accentPurple,
                    inactiveTrackColor = colors.surfaceCard
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    onPixelsPerMsChange(
                        (pixelsPerMs * 1.25f).coerceIn(
                            TimelineDefaults.MIN_PIXELS_PER_MS,
                            TimelineDefaults.MAX_PIXELS_PER_MS
                        )
                    )
                },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Lucide.ZoomIn,
                    contentDescription = "Zoom in",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun TimelineActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .vakeditInteractiveHover(shapes.sm, enabled = enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) colors.textPrimary else colors.textDisabled,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = typography.microBadge,
            color = if (enabled) colors.textPrimary else colors.textDisabled
        )
    }
}

@Composable
private fun WidescreenBinItemCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean = false,
    onClick: () -> Unit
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
            .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
            .border(
                width = 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle.copy(alpha = 0.6f),
                shape = shapes.sm
            )
            .vakeditInteractiveHover(shapes.sm)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentPurple,
            modifier = Modifier.size(15.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = typography.microBadge,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class WidescreenKeyframeBundle(
    val hasTarget: Boolean,
    val label: String,
    val keyframes: List<com.vakedit.core.domain.model.LayerKeyframe>,
    val offsetMs: Long,
    val evaluated: EvaluatedTransform
)

private fun resolveKeyframeUiState(
    state: EditorUiState,
    playback: PlaybackState,
    viewModel: EditorViewModel
): WidescreenKeyframeBundle = when (state.keyframeTargetType) {
    KeyframeTargetType.TEXT -> {
        val layer = state.selectedTextLayer
        if (layer == null) WidescreenKeyframeBundle(false, "", emptyList(), 0L, EvaluatedTransform())
        else {
            val rel = (playback.positionMs - layer.startMs).coerceIn(0L, layer.durationMs)
            val ev = viewModel.evaluateKeyframes.evaluate(layer.keyframes, rel, layer.baseTransform())
            WidescreenKeyframeBundle(true, layer.text, layer.keyframes, rel, ev)
        }
    }
    KeyframeTargetType.VIDEO_OVERLAY -> {
        val ov = state.selectedOverlay
        if (ov == null) WidescreenKeyframeBundle(false, "", emptyList(), 0L, EvaluatedTransform())
        else {
            val effDur = viewModel.evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
            val rel = (playback.positionMs - ov.timelineStartMs).coerceIn(0L, effDur)
            val ev = viewModel.evaluateKeyframes.evaluate(ov.keyframes, rel, ov.baseTransform())
            WidescreenKeyframeBundle(true, ov.title, ov.keyframes, rel, ev)
        }
    }
    KeyframeTargetType.MAIN_CLIP -> {
        val clip = state.selectedClip
        if (clip == null) WidescreenKeyframeBundle(false, "", emptyList(), 0L, EvaluatedTransform())
        else {
            val dur = viewModel.evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            val rel = (playback.positionMs - clip.timelineStartMs).coerceIn(0L, dur)
            val ev = viewModel.evaluateKeyframes.evaluate(clip.keyframes, rel, clip.baseTransform())
            WidescreenKeyframeBundle(true, "Main Clip", clip.keyframes, rel, ev)
        }
    }
}
