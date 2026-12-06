package com.weshot.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Minimize2
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Redo2
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Share
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.weshot.core.designsystem.component.WeshotBottomToolBar
import com.weshot.core.designsystem.component.WeshotConfirmDialog
import com.weshot.core.designsystem.component.WeshotPillButton
import com.weshot.core.designsystem.component.WeshotPillSize
import com.weshot.core.designsystem.component.WeshotPillVariant
import com.weshot.core.designsystem.component.WeshotSafeAreaOverlay
import com.weshot.core.designsystem.component.WeshotSubPanelHeader
import com.weshot.core.designsystem.component.WeshotToolItem
import com.weshot.core.designsystem.component.weshotModalBlurBackdrop
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.model.EditorTool
import com.weshot.core.domain.model.TextLayer
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.feature.editor.canvas.TextOverlayCanvas
import com.weshot.feature.editor.canvas.TimelineCanvas
import com.weshot.feature.editor.panel.AudioPanel
import com.weshot.feature.editor.panel.CanvasCropOverlay
import com.weshot.feature.editor.panel.CanvasPanel
import com.weshot.feature.editor.panel.ExportSheet
import com.weshot.feature.editor.panel.FilterPanel
import com.weshot.feature.editor.panel.SpeedPanel
import com.weshot.feature.editor.panel.TextPanel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Full WESHOT Editor Workspace matching Figma Frames 5–15.
 *
 * Accepts a [playerSurface] composable slot injected from `:composeApp` so `:feature:editor`
 * remains decoupled from `:core:media-engine` hardware implementation classes.
 */
@Composable
fun EditorScreen(
    projectId: String,
    onExit: () -> Unit,
    playerSurface: @Composable (VideoPlayerPort, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onAddClipFromPicker: (() -> Unit)? = null,
    viewModel: EditorViewModel = koinViewModel(key = projectId) { parametersOf(projectId) }
) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.pausePlayback()
        }
    }

    val hasModalOpen = state.showExitConfirmDialog || state.showExportSheet || state.editingTextLayerId != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
    ) {
        when {
            state.isLoading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    CircularProgressIndicator(color = colors.accentPurple)
                }
            }
            state.project == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl)
                ) {
                    Text(
                        text = state.errorMessage ?: "Unable to open project",
                        style = typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(spacing.lg))
                    WeshotPillButton(
                        text = "Back to Projects",
                        onClick = onExit
                    )
                }
            }
            else -> {
                val project = state.project!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .weshotModalBlurBackdrop(isModalVisible = hasModalOpen)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // 1. Top Navigation / Sub-Panel Header
                    if (state.activeTool == EditorTool.None) {
                        MainEditorTopBar(
                            canUndo = state.snapshot?.canUndo == true,
                            canRedo = state.snapshot?.canRedo == true,
                            hasUnconfirmedChanges = state.hasUnconfirmedChanges,
                            onBackClick = { viewModel.requestExit(onExit) },
                            onUndoClick = viewModel::undo,
                            onRedoClick = viewModel::redo,
                            onExportClick = viewModel::openExportSheet,
                            onSaveClick = viewModel::saveAndConfirmChanges
                        )
                    } else {
                        WeshotSubPanelHeader(
                            title = toolTitle(state.activeTool),
                            onCancel = viewModel::cancelSubPanel,
                            onCommit = viewModel::commitSubPanel
                        )
                    }

                    // 2. Video Viewport + Text Overlay Canvas + Crop / Safe Area Guides
                    val viewportAspect = project.aspectRatio.ratioValue ?: (9f / 16f)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (state.isFullscreenPreview) 1f else 0.44f)
                            .padding(horizontal = spacing.lg, vertical = spacing.xs)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(viewportAspect.coerceIn(0.45f, 1.85f), matchHeightConstraintsFirst = true)
                                .clip(shapes.md)
                                .background(colors.backgroundScrimDark)
                        ) {
                            playerSurface(viewModel.videoPlayer, Modifier.fillMaxSize())

                            TextOverlayCanvas(
                                textLayers = project.textLayers,
                                currentPositionMs = playback.positionMs,
                                selectedLayerId = state.selectedTextLayerId,
                                onSelectLayer = { layerId ->
                                    viewModel.selectTextLayer(layerId)
                                },
                                onTransformPreview = viewModel::previewTextTransform,
                                onTransformCommit = { viewModel.commitTextTransform() },
                                onEditLayer = viewModel::openTextContentEditor,
                                onDuplicateLayer = viewModel::duplicateTextLayer,
                                onDeleteLayer = viewModel::deleteTextLayer,
                                showAllLayers = state.activeTool is EditorTool.Text,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (state.activeTool == EditorTool.Canvas) {
                                CanvasCropOverlay(modifier = Modifier.fillMaxSize())
                            }

                            WeshotSafeAreaOverlay(
                                visible = state.showSafeArea,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // 3. Inline Playback Transport & Timestamp Strip (00:15 / 01:24)
                    PlaybackTransportBar(
                        isPlaying = playback.isPlaying,
                        isMuted = state.isMuted,
                        showSafeArea = state.showSafeArea,
                        isFullscreen = state.isFullscreenPreview,
                        positionMs = playback.positionMs,
                        totalDurationMs = playback.totalDurationMs,
                        onTogglePlay = viewModel::togglePlayPause,
                        onToggleMute = viewModel::toggleMute,
                        onToggleSafeArea = viewModel::toggleSafeArea,
                        onToggleFullscreen = viewModel::toggleFullscreenPreview
                    )

                    if (!state.isFullscreenPreview) {
                        // 4. Multi-track Timeline OR Active Sub-Panel
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.56f)
                        ) {
                            when (val tool = state.activeTool) {
                                EditorTool.None -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        TimelineCanvas(
                                            project = project,
                                            positionMs = playback.positionMs,
                                            pixelsPerMs = state.timelinePixelsPerMs,
                                            onPixelsPerMsChange = viewModel::updateTimelineZoom,
                                            onSeek = viewModel::seekTo,
                                            selectedClipId = state.selectedClipId,
                                            selectedTextLayerId = state.selectedTextLayerId,
                                            selectedAudioClipId = state.selectedAudioClipId,
                                            onSelectClip = viewModel::selectClip,
                                            onSelectTextLayer = { id ->
                                                viewModel.selectTextLayer(id)
                                                if (id != null) viewModel.openTool(EditorTool.Text())
                                            },
                                            onSelectAudioClip = { id ->
                                                viewModel.selectAudioClip(id)
                                                if (id != null) viewModel.openTool(EditorTool.Audio())
                                            },
                                            onTrimClipPreview = viewModel::previewTrimClip,
                                            onTrimClipCommit = { viewModel.commitTrimClip() },
                                            onTrimTextLayerPreview = viewModel::previewTextTiming,
                                            onTrimTextLayerCommit = { viewModel.commitTextTransform() },
                                            onAddClipClick = onAddClipFromPicker,
                                            frameExtractor = viewModel.frameExtractor,
                                            speedCurveEvaluator = viewModel.evaluateSpeedCurve,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                        )

                                        MainEditorToolBar(
                                            hasMultipleClips = project.clips.size > 1,
                                            onSplitClick = viewModel::splitSelectedOrPlayheadClip,
                                            onFiltersClick = { viewModel.openTool(EditorTool.Filter) },
                                            onAudioClick = { viewModel.openTool(EditorTool.Audio()) },
                                            onCanvasClick = { viewModel.openTool(EditorTool.Canvas) },
                                            onSpeedClick = { viewModel.openTool(EditorTool.Speed) },
                                            onTextClick = { viewModel.openTool(EditorTool.Text()) },
                                            onDuplicateClick = viewModel::duplicateSelectedClip,
                                            onDeleteClick = viewModel::deleteSelectedClip
                                        )
                                    }
                                }
                                EditorTool.Canvas -> {
                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        CanvasPanel(
                                            aspectRatio = project.aspectRatio,
                                            cropMode = project.cropMode,
                                            onSelectAspectRatio = viewModel::updateAspectRatio,
                                            onSelectCropMode = viewModel::updateCropMode
                                        )
                                        SubPanelModeSwitcherDock(
                                            activeTool = tool,
                                            onSelectTool = viewModel::openTool
                                        )
                                    }
                                }
                                EditorTool.Filter -> {
                                    val activeClip = state.selectedClip
                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        if (activeClip != null) {
                                            FilterPanel(
                                                selectedFilter = activeClip.lutFilter,
                                                intensity = activeClip.lutIntensity,
                                                onSelectFilter = viewModel::selectLutFilter,
                                                onIntensityPreview = viewModel::previewLutIntensity,
                                                onIntensityCommit = viewModel::commitLutIntensity
                                            )
                                        }
                                        SubPanelModeSwitcherDock(
                                            activeTool = tool,
                                            onSelectTool = viewModel::openTool
                                        )
                                    }
                                }
                                EditorTool.Speed -> {
                                    val activeClip = state.selectedClip
                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        if (activeClip != null) {
                                            SpeedPanel(
                                                clip = activeClip,
                                                timelinePositionMs = playback.positionMs,
                                                onCurvePreview = viewModel::previewSpeedCurve,
                                                onCurveCommit = viewModel::commitSpeedCurve,
                                                onApplyQuickSpeed = viewModel::applyQuickSpeed,
                                                onPlayheadScrub = viewModel::seekTo,
                                                evaluateSpeedCurve = viewModel.evaluateSpeedCurve,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }
                                        SubPanelModeSwitcherDock(
                                            activeTool = tool,
                                            onSelectTool = viewModel::openTool
                                        )
                                    }
                                }
                                is EditorTool.Text -> {
                                    TextPanel(
                                        selectedLayer = state.selectedTextLayer,
                                        activeSubTab = tool.activeSubTab,
                                        totalDurationMs = playback.totalDurationMs,
                                        onSelectSubTab = viewModel::selectTextSubTab,
                                        onAddTextLayer = viewModel::addDefaultTextLayer,
                                        onEditTextContent = viewModel::openTextContentEditor,
                                        onPreviewLayer = viewModel::previewSelectedTextProperties,
                                        onCommitLayer = viewModel::commitSelectedTextProperties,
                                        onApplyStylePreset = viewModel::applyTextStylePreset,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                is EditorTool.Audio -> {
                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        AudioPanel(
                                            selectedAudioClip = state.selectedAudioClip,
                                            isSfxMode = tool.isSfxMode,
                                            onModeChange = viewModel::setAudioPanelMode,
                                            onAddAudio = viewModel::addBundledAudio,
                                            onPreviewVolume = viewModel::previewAudioVolume,
                                            onCommitAudioChange = viewModel::commitAudioClipChange,
                                            onToggleFade = viewModel::toggleAudioFade,
                                            onDeleteAudio = viewModel::deleteAudioClip,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        SubPanelModeSwitcherDock(
                                            activeTool = tool,
                                            onSelectTool = viewModel::openTool
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline Text Content Modal
                val editingLayer = state.editingTextLayerId?.let { id ->
                    project.textLayers.firstOrNull { it.id == id }
                }
                if (editingLayer != null) {
                    TextEditModal(
                        layer = editingLayer,
                        onConfirm = { newText -> viewModel.commitTextContent(editingLayer.id, newText) },
                        onDismiss = viewModel::dismissTextContentEditor
                    )
                }

                // Offline Export Sheet
                ExportSheet(
                    visible = state.showExportSheet,
                    projectTitle = project.title,
                    resolution = state.exportResolution,
                    fps = state.exportFps,
                    exportProgress = state.exportProgress,
                    onSelectResolution = viewModel::selectExportResolution,
                    onSelectFps = viewModel::selectExportFps,
                    onStartExport = viewModel::startExport,
                    onCancelExport = viewModel::cancelExport,
                    onDismiss = viewModel::dismissExportSheet
                )

                // Exit Confirmation Dialog (Figma Frame 5)
                WeshotConfirmDialog(
                    visible = state.showExitConfirmDialog,
                    title = "Are you sure?",
                    message = "Your recent changes won't be saved if you exit now.",
                    confirmLabel = "I'm sure",
                    cancelLabel = "Cancel",
                    onConfirm = { viewModel.confirmDiscardAndExit(onExit) },
                    onDismiss = viewModel::dismissExitConfirmDialog
                )
            }
        }

        // Transient status / error banner
        val banner = state.errorMessage ?: state.statusMessage
        if (banner != null) {
            val isError = state.errorMessage != null
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp, start = spacing.lg, end = spacing.lg)
                    .clip(shapes.md)
                    .background(if (isError) colors.destructiveTint else colors.surfaceCard)
                    .border(
                        1.dp,
                        if (isError) colors.destructiveRed else colors.accentPurple,
                        shapes.md
                    )
                    .clickable { viewModel.clearMessages() }
                    .padding(horizontal = spacing.md, vertical = spacing.sm)
            ) {
                Text(
                    text = banner,
                    style = typography.labelMedium,
                    color = if (isError) colors.destructiveRed else colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun MainEditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    hasUnconfirmedChanges: Boolean,
    onBackClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onExportClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .height(spacing.topBarHeight)
            .padding(horizontal = spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Lucide.ChevronLeft,
                    contentDescription = "Exit editor",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onUndoClick,
                enabled = canUndo,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Lucide.Undo2,
                    contentDescription = "Undo",
                    tint = if (canUndo) colors.textPrimary else colors.textDisabled,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRedoClick,
                enabled = canRedo,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Lucide.Redo2,
                    contentDescription = "Redo",
                    tint = if (canRedo) colors.textPrimary else colors.textDisabled,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Text(
            text = "Edit",
            style = typography.screenTitle,
            color = colors.textPrimary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(shapes.pill)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.pill)
                    .clickable(onClick = onExportClick)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Lucide.Share,
                    contentDescription = "Export",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Export",
                    style = typography.labelMedium,
                    color = colors.textPrimary
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(spacing.commitButtonSize)
                    .clip(shapes.circle)
                    .background(if (hasUnconfirmedChanges) colors.accentPurple else colors.surfaceControlPill)
                    .clickable(onClick = onSaveClick)
            ) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = "Save Project",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaybackTransportBar(
    isPlaying: Boolean,
    isMuted: Boolean,
    showSafeArea: Boolean,
    isFullscreen: Boolean,
    positionMs: Long,
    totalDurationMs: Long,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSafeArea: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.lg, vertical = spacing.xs)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Text(
                text = "${formatTimecode(positionMs)} / ${formatTimecode(totalDurationMs)}",
                style = typography.microBadge,
                color = colors.textSecondary
            )
            IconButton(
                onClick = onToggleSafeArea,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Lucide.Eye,
                    contentDescription = "Toggle Safe Area",
                    tint = if (showSafeArea) colors.accentPurple else colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(shapes.circle)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.circle)
                .clickable(onClick = onTogglePlay)
        ) {
            Icon(
                imageVector = if (isPlaying) Lucide.Pause else Lucide.Play,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = if (isMuted) Lucide.VolumeX else Lucide.Volume2,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = if (isMuted) colors.destructiveRed else colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = if (isFullscreen) Lucide.Minimize2 else Lucide.Maximize2,
                    contentDescription = "Toggle Fullscreen",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MainEditorToolBar(
    hasMultipleClips: Boolean,
    onSplitClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onAudioClick: () -> Unit,
    onCanvasClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onTextClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(WeshotTheme.colors.backgroundPrimary)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = WeshotTheme.spacing.sm, vertical = WeshotTheme.spacing.xs)
    ) {
        WeshotToolItem(icon = Lucide.Scissors, label = "Split", onClick = onSplitClick)
        WeshotToolItem(icon = Lucide.Sparkles, label = "Filters", onClick = onFiltersClick)
        WeshotToolItem(icon = Lucide.Music, label = "Audio", onClick = onAudioClick)
        WeshotToolItem(icon = Lucide.Crop, label = "Canvas", onClick = onCanvasClick)
        WeshotToolItem(icon = Lucide.Gauge, label = "Speed", onClick = onSpeedClick)
        WeshotToolItem(icon = Lucide.Type, label = "Text", onClick = onTextClick)
        WeshotToolItem(icon = Lucide.Copy, label = "Duplicate", onClick = onDuplicateClick)
        WeshotToolItem(
            icon = Lucide.Trash2,
            label = "Delete",
            enabled = hasMultipleClips,
            onClick = onDeleteClick
        )
    }
}

@Composable
private fun SubPanelModeSwitcherDock(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    WeshotBottomToolBar {
        WeshotToolItem(
            icon = Lucide.Sparkles,
            label = "Filter",
            isSelected = activeTool == EditorTool.Filter,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Filter) }
        )
        WeshotToolItem(
            icon = Lucide.Crop,
            label = "Canvas",
            isSelected = activeTool == EditorTool.Canvas,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Canvas) }
        )
        WeshotToolItem(
            icon = Lucide.Gauge,
            label = "Speed",
            isSelected = activeTool == EditorTool.Speed,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Speed) }
        )
        WeshotToolItem(
            icon = Lucide.Type,
            label = "Text",
            isSelected = activeTool is EditorTool.Text,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Text()) }
        )
        WeshotToolItem(
            icon = Lucide.Music,
            label = "Audio",
            isSelected = activeTool is EditorTool.Audio,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Audio()) }
        )
    }
}

@Composable
private fun TextEditModal(
    layer: TextLayer,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    var draftText by remember(layer.id) { mutableStateOf(layer.text) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = spacing.modalHorizontal)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = spacing.modalCardWidth)
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceLightModal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(spacing.xl)
        ) {
            Text(
                text = "Edit Text Overlay",
                style = typography.dialogTitle,
                color = colors.textOnLight
            )
            Spacer(modifier = Modifier.height(spacing.md))
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                maxLines = 3,
                placeholder = { Text("Enter caption or title") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textOnLight,
                    unfocusedTextColor = colors.textOnLight,
                    focusedBorderColor = colors.accentPurple,
                    unfocusedBorderColor = colors.borderMuted,
                    cursorColor = colors.accentPurple
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(spacing.xl))
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.md, Alignment.End),
                modifier = Modifier.fillMaxWidth()
            ) {
                WeshotPillButton(
                    text = "Cancel",
                    variant = WeshotPillVariant.Outline,
                    size = WeshotPillSize.Compact,
                    onClick = onDismiss
                )
                WeshotPillButton(
                    text = "Apply",
                    variant = WeshotPillVariant.Dark,
                    size = WeshotPillSize.Compact,
                    onClick = { onConfirm(draftText) }
                )
            }
        }
    }
}

private fun toolTitle(tool: EditorTool): String = when (tool) {
    EditorTool.None -> "Edit"
    EditorTool.Canvas -> "Canvas"
    EditorTool.Filter -> "Filter"
    EditorTool.Speed -> "Speed"
    is EditorTool.Text -> tool.activeSubTab.label
    is EditorTool.Audio -> if (tool.isSfxMode) "Effect" else "Music"
}

private fun formatTimecode(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
