package com.vakedit.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Blend
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Crop
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Minimize2
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Pipette
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Redo2
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Share
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Snowflake
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Sticker
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.WandSparkles
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.adaptive.LocalVakEditCommandBus
import com.vakedit.core.designsystem.adaptive.LocalVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditMenuCommand
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.component.BlockingLoaderOverlay
import com.vakedit.core.designsystem.component.VakEditBottomToolBar
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSafeAreaOverlay
import com.vakedit.core.designsystem.component.VakEditSubPanelHeader
import com.vakedit.core.designsystem.component.VakEditToolItem
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextSubTab
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.editor.canvas.MaskCanvasOverlay
import com.vakedit.feature.editor.canvas.PreviewOverlayGestureBox
import com.vakedit.feature.editor.canvas.TimelineCanvas
import com.vakedit.feature.editor.panel.AiSmartToolsPanel
import com.vakedit.feature.editor.panel.AudioPanel
import com.vakedit.feature.editor.panel.BatchExportPanel
import com.vakedit.feature.editor.panel.BlendOpacityPanel
import com.vakedit.feature.editor.panel.CanvasCropOverlay
import com.vakedit.feature.editor.panel.CanvasPanel
import com.vakedit.feature.editor.panel.ChromaKeyPanel
import com.vakedit.feature.editor.panel.ExportSheet
import com.vakedit.feature.editor.panel.FilterPanel
import com.vakedit.feature.editor.panel.KeyframePanel
import com.vakedit.feature.editor.panel.MaskingPanel
import com.vakedit.feature.editor.panel.ProAudioPanel
import com.vakedit.feature.editor.panel.ProColorPanel
import com.vakedit.feature.editor.panel.ProTimelineQuickBar
import com.vakedit.feature.editor.panel.SmartReframePanel
import com.vakedit.feature.editor.panel.SpeedPanel
import com.vakedit.feature.editor.panel.StickersAndTtsPanel
import com.vakedit.feature.editor.panel.TextPanel
import com.vakedit.feature.editor.panel.TransitionsPanel
import com.vakedit.feature.editor.panel.VersionHistoryAndTemplatesPanel
import com.vakedit.feature.editor.panel.VideoEffectsPanel
import com.vakedit.feature.editor.panel.VideoOverlayPanel
import com.vakedit.feature.editor.util.rememberAudioFilePickerLauncher
import com.vakedit.feature.editor.util.rememberEditorMediaPermissionRequester
import com.vakedit.feature.editor.util.toImageBitmapOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.foundation.Image as ComposeImage

/**
 * Full Video Editor Workspace.
 *
 * Accepts [playerSurface] and [overlaySurface] composable slots injected from `:composeApp`
 * so `:feature:editor` remains decoupled from `:core:media-engine` hardware implementation classes.
 */
@Composable
fun EditorScreen(
    projectId: String,
    onExit: () -> Unit,
    playerSurface: @Composable (VideoPlayerPort, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    overlaySurface: @Composable (VideoPlayerPort, String, Modifier) -> Unit = { _, _, _ -> },
    onAddClipFromPicker: (() -> Unit)? = null,
    reloadTrigger: Boolean = false,
    onReloadHandled: () -> Unit = {},
    viewModel: EditorViewModel = koinViewModel(key = projectId) { parametersOf(projectId) }
) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    EditorScreenContent(
        projectId = projectId,
        onExit = onExit,
        playerSurface = playerSurface,
        modifier = modifier,
        overlaySurface = overlaySurface,
        onAddClipFromPicker = onAddClipFromPicker,
        reloadTrigger = reloadTrigger,
        onReloadHandled = onReloadHandled,
        state = state,
        playback = playback,
        viewModel = viewModel
    )
}

@Composable
fun EditorScreenContent(
    projectId: String,
    onExit: () -> Unit,
    playerSurface: @Composable (VideoPlayerPort, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    overlaySurface: @Composable (VideoPlayerPort, String, Modifier) -> Unit = { _, _, _ -> },
    onAddClipFromPicker: (() -> Unit)? = null,
    reloadTrigger: Boolean = false,
    onReloadHandled: () -> Unit = {},
    state: EditorUiState = EditorUiState(),
    playback: PlaybackState = PlaybackState(),
    viewModel: EditorViewModel? = null
) {
    LaunchedEffect(reloadTrigger) {
        if (reloadTrigger) {
            viewModel?.reloadProjectFromRepository()
            onReloadHandled()
        }
    }

    val launchAudioPicker = rememberAudioFilePickerLauncher { picked ->
        if (picked != null) {
            viewModel?.addDeviceAudioItem(picked)
        }
    }
    val launchMediaPermission = rememberEditorMediaPermissionRequester { granted ->
        viewModel?.onMediaPermissionResult(granted)
    }

    val isApplyingVideoEffects by (viewModel?.videoPlayer?.isApplyingVideoEffects
        ?: remember { MutableStateFlow(false) }).collectAsState()

    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel?.pausePlayback()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel?.pausePlayback()
        }
    }

    val hasModalOpen = state.showExitConfirmDialog ||
        state.showExportSheet ||
        state.editingTextLayerId != null ||
        state.showOverlayPickerModal

    val windowSizeClass = LocalVakEditWindowSizeClass.current
    val commandBus = LocalVakEditCommandBus.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(commandBus, viewModel) {
        commandBus?.commands?.collect { cmd ->
            when (cmd) {
                VakEditMenuCommand.EXPORT -> viewModel?.openExportSheet()
                VakEditMenuCommand.UNDO -> viewModel?.undo()
                VakEditMenuCommand.REDO -> viewModel?.redo()
                VakEditMenuCommand.SPLIT_AT_PLAYHEAD -> viewModel?.splitSelectedOrPlayheadClip()
                VakEditMenuCommand.DELETE_SELECTED -> viewModel?.deleteSelectedItem()
                VakEditMenuCommand.TOGGLE_PLAY_PAUSE -> viewModel?.togglePlayPause()
                VakEditMenuCommand.TOGGLE_SAFE_AREA -> viewModel?.toggleSafeArea()
                VakEditMenuCommand.TOGGLE_FULLSCREEN -> viewModel?.toggleFullscreenPreview()
                else -> Unit
            }
        }
    }

    val evaluateKeyframes = viewModel?.evaluateKeyframes ?: remember { EvaluateKeyframesUseCase() }
    val evaluateMask = viewModel?.evaluateMask ?: remember { EvaluateMaskUseCase() }
    val evaluateSpeedCurve = viewModel?.evaluateSpeedCurve ?: remember { EvaluateSpeedCurveUseCase() }
    var selectedCustomMaskPointIndex by remember { mutableStateOf(0) }
    val videoPlayer = viewModel?.videoPlayer ?: remember { DummyVideoPlayerPort }
    val frameExtractor = viewModel?.frameExtractor

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (state.editingTextLayerId != null || state.showExportSheet || state.showExitConfirmDialog) {
                    return@onPreviewKeyEvent false
                }
                val hasCmdOrCtrl = keyEvent.isMetaPressed || keyEvent.isCtrlPressed
                when {
                    keyEvent.key == Key.Spacebar -> {
                        viewModel?.togglePlayPause()
                        true
                    }
                    hasCmdOrCtrl && keyEvent.key == Key.Z && keyEvent.isShiftPressed -> {
                        viewModel?.redo()
                        true
                    }
                    hasCmdOrCtrl && keyEvent.key == Key.Z -> {
                        viewModel?.undo()
                        true
                    }
                    hasCmdOrCtrl && keyEvent.key == Key.Y -> {
                        viewModel?.redo()
                        true
                    }
                    hasCmdOrCtrl && keyEvent.key == Key.E -> {
                        viewModel?.openExportSheet()
                        true
                    }
                    !hasCmdOrCtrl && keyEvent.key == Key.S -> {
                        viewModel?.splitSelectedOrPlayheadClip()
                        true
                    }
                    keyEvent.key == Key.Delete || keyEvent.key == Key.Backspace -> {
                        if (state.canDeleteSelectedItem) {
                            viewModel?.deleteSelectedItem()
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionLeft -> {
                        viewModel?.seekTo((playback.positionMs - 33L).coerceAtLeast(0L))
                        true
                    }
                    keyEvent.key == Key.DirectionRight -> {
                        viewModel?.seekTo(
                            (playback.positionMs + 33L).coerceAtMost(playback.totalDurationMs)
                        )
                        true
                    }
                    else -> false
                }
            }
    ) {
        when {
            state.isLoading && state.project == null -> {
                Box(modifier = Modifier.fillMaxSize())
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
                    VakEditPillButton(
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
                        .vakeditModalBlurBackdrop(isModalVisible = hasModalOpen)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // 1. Top Navigation / Sub-Panel Header
                    if (state.activeTool == EditorTool.None) {
                        MainEditorTopBar(
                            canUndo = state.snapshot?.canUndo == true,
                            canRedo = state.snapshot?.canRedo == true,
                            hasUnconfirmedChanges = state.hasUnconfirmedChanges,
                            onBackClick = {
                                if (viewModel != null) viewModel.requestExit(onExit) else onExit()
                            },
                            onUndoClick = { viewModel?.undo() },
                            onRedoClick = { viewModel?.redo() },
                            onExportClick = { viewModel?.openExportSheet() },
                            onSaveClick = { viewModel?.saveAndConfirmChanges() }
                        )
                    } else {
                        VakEditSubPanelHeader(
                            title = toolTitle(state.activeTool),
                            onCancel = { viewModel?.cancelSubPanel() },
                            onCommit = { viewModel?.commitSubPanel() }
                        )
                    }

                    // 2. Video Viewport + Video Overlays + Text Overlay Canvas + Crop / Safe Area Guides
                    val viewportAspect = project.aspectRatio.ratioValue ?: (9f / 16f)
                    val activeMainClip = project.clips.firstOrNull { it.id == playback.activeClipId }
                        ?: state.selectedClip
                    val mainClipOffsetMs = activeMainClip?.let {
                        (playback.positionMs - it.timelineStartMs).coerceAtLeast(0L)
                    } ?: 0L
                    val mainClipTransform = activeMainClip?.let { clip ->
                        if (clip.keyframes.isEmpty()) clip.baseTransform()
                        else evaluateKeyframes.evaluate(clip.keyframes, mainClipOffsetMs, clip.baseTransform())
                    } ?: EvaluatedTransform()

                    val maskTargetOverlay = state.selectedOverlay
                    val maskTargetClip = if (maskTargetOverlay == null) (activeMainClip ?: state.selectedClip) else null
                    val hasMaskTarget = maskTargetOverlay != null || maskTargetClip != null
                    val activeMask = maskTargetOverlay?.mask ?: maskTargetClip?.mask ?: LayerMask()
                    val activeMaskOffsetMs = when {
                        maskTargetOverlay != null -> (playback.positionMs - maskTargetOverlay.timelineStartMs)
                            .coerceIn(0L, evaluateSpeedCurve.calculateEffectiveDurationMs(maskTargetOverlay))
                        maskTargetClip != null -> (playback.positionMs - maskTargetClip.timelineStartMs)
                            .coerceIn(0L, evaluateSpeedCurve.calculateEffectiveDurationMs(maskTargetClip))
                        else -> 0L
                    }
                    val activeMaskTransform = when {
                        maskTargetOverlay != null -> evaluateKeyframes.evaluate(
                            maskTargetOverlay.keyframes,
                            activeMaskOffsetMs,
                            maskTargetOverlay.baseTransform()
                        )
                        else -> mainClipTransform
                    }
                    val activeMaskLabel = when {
                        maskTargetOverlay != null -> "Overlay • ${maskTargetOverlay.title}"
                        maskTargetClip != null -> "Main Clip"
                        else -> "Mask"
                    }

                    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

                    val previewViewport: @Composable (Modifier) -> Unit = { viewportContainerModifier ->
                        BoxWithConstraints(
                            contentAlignment = Alignment.Center,
                            modifier = viewportContainerModifier
                                .padding(horizontal = spacing.lg, vertical = spacing.xs)
                                .clipToBounds()
                        ) {
                            val targetAspect = viewportAspect.coerceIn(0.45f, 1.85f)
                            val fittedWidth = minOf(maxWidth, maxHeight * targetAspect)
                            val fittedHeight = fittedWidth / targetAspect
                            val hasCustomMainTransform =
                                mainClipTransform.offsetXNorm != 0.5f ||
                                    mainClipTransform.offsetYNorm != 0.5f ||
                                    mainClipTransform.scale != 1f ||
                                    mainClipTransform.rotationDeg != 0f ||
                                    mainClipTransform.opacity != 1f
                            Box(
                                modifier = Modifier
                                    .size(width = fittedWidth, height = fittedHeight)
                                    .then(
                                        if (project.clips.isEmpty()) {
                                            Modifier
                                                .clip(shapes.md)
                                                .background(colors.backgroundScrimDark)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .onSizeChanged { viewportSize = it }
                            ) {
                                playerSurface(
                                    videoPlayer,
                                    Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (hasCustomMainTransform && !videoPlayer.handlesMainClipTransformInRenderer) {
                                                Modifier.graphicsLayer {
                                                    translationX = (mainClipTransform.offsetXNorm - 0.5f) * viewportSize.width
                                                    translationY = (mainClipTransform.offsetYNorm - 0.5f) * viewportSize.height
                                                    scaleX = mainClipTransform.scale
                                                    scaleY = mainClipTransform.scale
                                                    rotationZ = mainClipTransform.rotationDeg
                                                    alpha = mainClipTransform.opacity
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                )

                                PreviewOverlayGestureBox(
                                    overlays = project.videoOverlays,
                                    textLayers = project.textLayers,
                                    currentPositionMs = playback.positionMs,
                                    activeTool = state.activeTool,
                                    focusedTargetType = state.keyframeTargetType,
                                    selectedOverlayId = state.selectedOverlayId,
                                    selectedTextLayerId = state.selectedTextLayerId,
                                    videoPlayer = videoPlayer,
                                    onSelectOverlay = { id -> viewModel?.selectOverlay(id) },
                                    onPreviewOverlayTransform = { id, x, y, s, r ->
                                        viewModel?.previewOverlayTransform(id, x, y, s, r)
                                    },
                                    onCommitOverlayTransform = { viewModel?.commitOverlayTransform() },
                                    onOpenOverlaySettings = { overlayId ->
                                        viewModel?.selectOverlay(overlayId)
                                        viewModel?.openTool(EditorTool.Overlay())
                                    },
                                    onDuplicateOverlay = { id -> viewModel?.duplicateVideoOverlay(id) },
                                    onDeleteOverlay = { id -> viewModel?.deleteVideoOverlay(id) },
                                    overlaySurface = overlaySurface,
                                    onSelectTextLayer = { id -> viewModel?.selectTextLayer(id) },
                                    onPreviewTextTransform = { id, x, y, s, r ->
                                        viewModel?.previewTextTransform(id, x, y, s, r)
                                    },
                                    onCommitTextTransform = { viewModel?.commitTextTransform() },
                                    onEditTextLayer = { id -> viewModel?.openTextContentEditor(id) },
                                    onDuplicateTextLayer = { id -> viewModel?.duplicateTextLayer(id) },
                                    onDeleteTextLayer = { id -> viewModel?.deleteTextLayer(id) },
                                    evaluateKeyframes = evaluateKeyframes,
                                    evaluateSpeedCurve = evaluateSpeedCurve,
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (isApplyingVideoEffects) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(colors.badgeScrim.copy(alpha = 0.48f))
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                                        ) {
                                            CircularProgressIndicator(
                                                color = colors.accentPurple,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Text(
                                                text = "Applying filter…",
                                                style = typography.labelMedium,
                                                color = colors.textPrimary
                                            )
                                        }
                                    }
                                }

                                if (state.activeTool == EditorTool.Mask && hasMaskTarget && viewModel != null) {
                                    MaskCanvasOverlay(
                                        mask = activeMask,
                                        timeOffsetMs = activeMaskOffsetMs,
                                        isOverlayTarget = maskTargetOverlay != null,
                                        targetTransform = activeMaskTransform,
                                        selectedCustomPointIndex = selectedCustomMaskPointIndex,
                                        onSelectCustomPoint = { selectedCustomMaskPointIndex = it },
                                        onPreviewMask = { updated -> viewModel.previewActiveMask(updated) },
                                        onCommitMask = { viewModel.commitActiveMask() },
                                        evaluateMask = evaluateMask,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                if (state.activeTool == EditorTool.Canvas) {
                                    CanvasCropOverlay(modifier = Modifier.fillMaxSize())
                                }

                                VakEditSafeAreaOverlay(
                                    visible = state.showSafeArea,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    val transportBar: @Composable () -> Unit = {
                        PlaybackTransportBar(
                            isPlaying = playback.isPlaying,
                            isMuted = state.isMuted,
                            showSafeArea = state.showSafeArea,
                            isFullscreen = state.isFullscreenPreview,
                            positionMs = playback.positionMs,
                            totalDurationMs = playback.totalDurationMs,
                            onTogglePlay = { viewModel?.togglePlayPause() },
                            onToggleMute = { viewModel?.toggleMute() },
                            onToggleSafeArea = { viewModel?.toggleSafeArea() },
                            onToggleFullscreen = { viewModel?.toggleFullscreenPreview() }
                        )
                    }

                    if (windowSizeClass == VakEditWindowSizeClass.Expanded && !state.isFullscreenPreview && viewModel != null) {
                        WidescreenEditorWorkspace(
                            project = project,
                            state = state,
                            playback = playback,
                            viewModel = viewModel,
                            launchAudioPicker = launchAudioPicker,
                            launchMediaPermission = launchMediaPermission,
                            onAddClipFromPicker = onAddClipFromPicker,
                            previewViewport = previewViewport,
                            transportBar = transportBar,
                            selectedCustomMaskPointIndex = selectedCustomMaskPointIndex,
                            onSelectCustomMaskPoint = { selectedCustomMaskPointIndex = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        previewViewport(
                            Modifier
                                .fillMaxWidth()
                                .weight(if (state.isFullscreenPreview) 1f else 0.44f)
                        )

                        // 3. Inline Playback Transport & Timestamp Strip (00:15 / 01:24)
                        transportBar()

                    if (!state.isFullscreenPreview) {
                        val timelineSection: @Composable (Modifier) -> Unit = { timelineModifier ->
                            TimelineCanvas(
                                project = project,
                                positionMs = playback.positionMs,
                                pixelsPerMs = state.timelinePixelsPerMs,
                                onPixelsPerMsChange = { zoom -> viewModel?.updateTimelineZoom(zoom) },
                                onSeek = { pos -> viewModel?.seekTo(pos) },
                                selectedClipId = state.selectedClipId,
                                selectedOverlayId = state.selectedOverlayId,
                                selectedTextLayerId = state.selectedTextLayerId,
                                selectedStickerLayerId = state.selectedStickerLayerId,
                                selectedAudioClipId = state.selectedAudioClipId,
                                onSelectClip = { id -> viewModel?.selectClip(id) },
                                onSelectOverlay = { id ->
                                    viewModel?.selectOverlay(id)
                                    if (id != null) viewModel?.openTool(EditorTool.Overlay())
                                },
                                onSelectTextLayer = { id ->
                                    viewModel?.selectTextLayer(id)
                                    if (id != null) viewModel?.openTool(EditorTool.Text())
                                },
                                onSelectStickerLayer = { id ->
                                    viewModel?.selectStickerLayer(id)
                                    if (id != null) viewModel?.openTool(EditorTool.Stickers)
                                },
                                onSelectAudioClip = { id ->
                                    viewModel?.selectAudioClip(id)
                                    if (id != null) viewModel?.openTool(EditorTool.Audio())
                                },
                                onTrimClipPreview = { id, trimStart, trimEnd ->
                                    viewModel?.previewTrimClip(id, trimStart, trimEnd)
                                },
                                onTrimClipCommit = { viewModel?.commitTrimClip() },
                                onTrimOverlayPreview = { id, start, dur ->
                                    viewModel?.previewOverlayTrim(id, start, dur)
                                },
                                onTrimOverlayCommit = { viewModel?.commitOverlayTrim() },
                                onTrimTextLayerPreview = { id, start, dur ->
                                    viewModel?.previewTextTiming(id, start, dur)
                                },
                                onTrimTextLayerCommit = { viewModel?.commitTextTransform() },
                                onTrimStickerLayerPreview = { id, start, end ->
                                    viewModel?.previewStickerTiming(id, start, end)
                                },
                                onTrimStickerLayerCommit = { viewModel?.commitStickerTransform() },
                                onTrimAudioPreview = { id, start, dur ->
                                    viewModel?.previewAudioTrim(id, start, dur)
                                },
                                onTrimAudioCommit = { viewModel?.commitAudioClipChange() },
                                onMoveClip = { from, to -> viewModel?.moveMainClip(from, to) },
                                onMoveOverlayPreview = { id, start, dir ->
                                    viewModel?.previewMoveVideoOverlay(id, start, dir)
                                },
                                onMoveOverlayCommit = { viewModel?.commitMoveVideoOverlay() },
                                onMoveTextLayerPreview = { id, start, dir ->
                                    viewModel?.previewMoveTextLayer(id, start, dir)
                                },
                                onMoveTextLayerCommit = { viewModel?.commitMoveTextLayer() },
                                onMoveStickerLayerPreview = { id, start, dir ->
                                    viewModel?.previewMoveStickerLayer(id, start, dir)
                                },
                                onMoveStickerLayerCommit = { viewModel?.commitMoveStickerLayer() },
                                onMoveAudioPreview = { id, start, dir ->
                                    viewModel?.previewMoveAudioClip(id, start, dir)
                                },
                                onMoveAudioCommit = { viewModel?.commitMoveAudioClip() },
                                onAddClipClick = onAddClipFromPicker,
                                onAddOverlayClick = { viewModel?.openOverlayPickerModal() },
                                onAddTextClick = {
                                    viewModel?.addDefaultTextLayer()
                                    viewModel?.openTool(EditorTool.Text(TextSubTab.TEXT))
                                },
                                onAddStickerClick = { viewModel?.openTool(EditorTool.Stickers) },
                                onAddAudioClick = { viewModel?.openTool(EditorTool.Audio()) },
                                onTransitionClick = { leftId, rightId ->
                                    viewModel?.openTransitionForCut(leftId, rightId)
                                },
                                frameExtractor = frameExtractor,
                                speedCurveEvaluator = evaluateSpeedCurve,
                                modifier = timelineModifier
                            )
                        }

                        // 4. Multi-track Timeline (always in background) + Wrap-Content Overlay Sub-Panel
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.56f)
                        ) {
                            val overlayMaxHeight = maxHeight

                            // Background: Multi-track Timeline + Main Toolbar always stay visible behind menus
                            Column(modifier = Modifier.fillMaxSize()) {
                                ProTimelineQuickBar(
                                    project = project,
                                    onToggleSnap = { viewModel?.toggleMagneticSnap() },
                                    onToggleRipple = { viewModel?.toggleRippleDelete() },
                                    onToggleProxy = { viewModel?.toggleProxyMode() },
                                    onGroupCompound = { viewModel?.groupSelectedIntoCompound() },
                                    onToggleTrackLock = { t ->
                                        viewModel?.toggleTrackHeader(t, toggleLock = true)
                                    },
                                    onToggleTrackMute = { t ->
                                        viewModel?.toggleTrackHeader(t, toggleMute = true)
                                    }
                                )
                                timelineSection(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                )

                                MainEditorToolBar(
                                    canExtractAudio = state.selectedOverlay != null || state.selectedClip != null,
                                    canAutoCaption = state.selectedAudioClip != null ||
                                        state.selectedOverlay != null ||
                                        state.selectedClip != null,
                                    isAutoCaptionRunning = state.isAutoCaptionRunning,
                                    isSelectedLocked = state.isSelectedItemLocked,
                                    hasSelectedItem = state.hasSelectedTimelineItem,
                                    canDeleteSelected = state.canDeleteSelectedItem,
                                    onSplitClick = { viewModel?.splitSelectedOrPlayheadClip() },
                                    onFiltersClick = { viewModel?.openTool(EditorTool.Filter) },
                                    onAudioClick = { viewModel?.openTool(EditorTool.Audio()) },
                                    onExtractAudioClick = { viewModel?.extractAudioFromSelectedVideo() },
                                    onAutoCaptionClick = { viewModel?.generateAutoCaptions() },
                                    onOverlayClick = { viewModel?.openTool(EditorTool.Overlay()) },
                                    onCanvasClick = { viewModel?.openTool(EditorTool.Canvas) },
                                    onSpeedClick = { viewModel?.openTool(EditorTool.Speed) },
                                    onTextClick = { viewModel?.openTool(EditorTool.Text()) },
                                    onKeyframeClick = { viewModel?.openTool(EditorTool.Keyframe) },
                                    onToggleLockClick = { viewModel?.toggleLockSelectedItem() },
                                    onDuplicateClick = { viewModel?.duplicateSelectedItem() },
                                    onDeleteClick = { viewModel?.deleteSelectedItem() },
                                    onTransitionClick = { viewModel?.openTool(EditorTool.Transition) },
                                    onMaskClick = { viewModel?.openTool(EditorTool.Mask) },
                                    onBlendClick = { viewModel?.openTool(EditorTool.Blend) },
                                    onProColorClick = { viewModel?.openTool(EditorTool.ProColor) },
                                    onEffectsClick = { viewModel?.openTool(EditorTool.Effects) },
                                    onChromaKeyClick = { viewModel?.openTool(EditorTool.ChromaKey) },
                                    onReframeClick = { viewModel?.openTool(EditorTool.Reframe) },
                                    onProAudioClick = { viewModel?.openTool(EditorTool.ProAudio) },
                                    onStickersClick = { viewModel?.openTool(EditorTool.Stickers) },
                                    onAiCutClick = { viewModel?.openTool(EditorTool.AiTools) },
                                    onFreezeClick = { viewModel?.insertFreezeFrame() },
                                    onReverseClick = { state.selectedClip?.let { viewModel?.toggleReverseClip(it.id) } },
                                    onProxyClick = { state.selectedClip?.let { viewModel?.generateProxyForClip(it.id) } },
                                    onHistoryClick = { viewModel?.openTool(EditorTool.VersionHistory) },
                                    onBatchExportClick = { viewModel?.openTool(EditorTool.BatchExport) }
                                )
                            }

                            // Foreground Overlay Menu: wraps content height, capped at overlayMaxHeight so it never crosses previewViewport
                            if (state.activeTool != EditorTool.None) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .wrapContentHeight()
                                        .heightIn(max = overlayMaxHeight)
                                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                        .background(colors.backgroundPrimary)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {}
                                        )
                                ) {
                                    when (val tool = state.activeTool) {
                                        EditorTool.None -> Unit
                                        EditorTool.Canvas -> {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                CanvasPanel(
                                                    aspectRatio = project.aspectRatio,
                                                    cropMode = project.cropMode,
                                                    onSelectAspectRatio = { viewModel?.updateAspectRatio(it) },
                                                    onSelectCropMode = { viewModel?.updateCropMode(it) }
                                                )
                                                SubPanelModeSwitcherDock(
                                                    activeTool = tool,
                                                    onSelectTool = { viewModel?.openTool(it) }
                                                )
                                            }
                                        }
                                        EditorTool.Filter -> {
                                            val activeOverlay = state.selectedOverlay
                                            val activeClip = state.selectedClip
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                when {
                                                    activeOverlay != null -> {
                                                        FilterPanel(
                                                            selectedFilter = activeOverlay.lutFilter,
                                                            intensity = activeOverlay.lutIntensity,
                                                            onSelectFilter = { viewModel?.selectLutFilter(it) },
                                                            onIntensityPreview = { viewModel?.previewLutIntensity(it) },
                                                            onIntensityCommit = { viewModel?.commitLutIntensity() }
                                                        )
                                                    }
                                                    activeClip != null -> {
                                                        FilterPanel(
                                                            selectedFilter = activeClip.lutFilter,
                                                            intensity = activeClip.lutIntensity,
                                                            onSelectFilter = { viewModel?.selectLutFilter(it) },
                                                            onIntensityPreview = { viewModel?.previewLutIntensity(it) },
                                                            onIntensityCommit = { viewModel?.commitLutIntensity() }
                                                        )
                                                    }
                                                }
                                                SubPanelModeSwitcherDock(
                                                    activeTool = tool,
                                                    onSelectTool = { viewModel?.openTool(it) }
                                                )
                                            }
                                        }
                                        EditorTool.Speed -> {
                                            val activeOverlay = state.selectedOverlay
                                            val activeClip = state.selectedClip
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                when {
                                                    activeOverlay != null -> {
                                                        SpeedPanel(
                                                            overlay = activeOverlay,
                                                            timelinePositionMs = playback.positionMs,
                                                            onCurvePreview = { curve -> viewModel?.previewOverlaySpeedCurve(activeOverlay.id, curve) },
                                                            onCurveCommit = { curve -> viewModel?.commitOverlaySpeedCurve(activeOverlay.id, curve) },
                                                            onApplyQuickSpeed = { factor -> viewModel?.applyOverlayQuickSpeed(activeOverlay.id, factor) },
                                                            onPlayheadScrub = { pos -> viewModel?.seekTo(pos) },
                                                            evaluateSpeedCurve = evaluateSpeedCurve,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                    }
                                                    activeClip != null -> {
                                                        SpeedPanel(
                                                            clip = activeClip,
                                                            timelinePositionMs = playback.positionMs,
                                                            onCurvePreview = { curve -> viewModel?.previewSpeedCurve(curve) },
                                                            onCurveCommit = { curve -> viewModel?.commitSpeedCurve(curve) },
                                                            onApplyQuickSpeed = { factor -> viewModel?.applyQuickSpeed(factor) },
                                                            onPlayheadScrub = { pos -> viewModel?.seekTo(pos) },
                                                            evaluateSpeedCurve = evaluateSpeedCurve,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                    }
                                                }
                                                SubPanelModeSwitcherDock(
                                                    activeTool = tool,
                                                    onSelectTool = { viewModel?.openTool(it) }
                                                )
                                            }
                                        }
                                        is EditorTool.Text -> {
                                            TextPanel(
                                                selectedLayer = state.selectedTextLayer,
                                                activeSubTab = tool.activeSubTab,
                                                totalDurationMs = playback.totalDurationMs,
                                                onSelectSubTab = { viewModel?.selectTextSubTab(it) },
                                                onAddTextLayer = { viewModel?.addDefaultTextLayer() },
                                                onEditTextContent = { id -> viewModel?.openTextContentEditor(id) },
                                                onPreviewLayer = { layer -> viewModel?.previewSelectedTextProperties(layer) },
                                                onCommitLayer = { layer -> viewModel?.commitSelectedTextProperties(layer) },
                                                onApplyStylePreset = { preset -> viewModel?.applyTextStylePreset(preset) },
                                                onToggleLock = { id -> viewModel?.toggleTextLock(id) },
                                                savedStyles = state.savedTextStyles,
                                                isAutoCaptionRunning = state.isAutoCaptionRunning,
                                                autoCaptionStatus = state.autoCaptionStatus,
                                                onSaveCurrentStyle = { name -> viewModel?.saveCurrentLayerAsStyle(name) },
                                                onApplySavedStyle = { styleId -> viewModel?.applySavedTextStyle(styleId) },
                                                onDeleteSavedStyle = { styleId -> viewModel?.deleteSavedTextStyle(styleId) },
                                                onGenerateAutoCaptions = { mode, preset, styleId ->
                                                    viewModel?.generateAutoCaptions(mode, preset, styleId)
                                                },
                                                onSetCaptionAnimation = { layerId, anim ->
                                                    viewModel?.setCaptionAnimation(layerId, anim)
                                                },
                                                onUpdateCaptionWord = { layerId, wordId, newText, startMs, endMs ->
                                                    viewModel?.updateCaptionWord(layerId, wordId, newText, startMs, endMs)
                                                },
                                                onExportSrt = { viewModel?.exportSrt() },
                                                selectedLayerIds = state.selectedTextLayerIds,
                                                onToggleVisibility = { id -> viewModel?.toggleTextVisibility(id) },
                                                onSplitLayer = { id -> viewModel?.splitTextLayerAtPlayhead(id) },
                                                onDuplicateLayer = { id -> viewModel?.duplicateTextLayer(id) },
                                                onDeleteLayer = { id -> viewModel?.deleteTextLayer(id) },
                                                onMergeSelectedLayers = { viewModel?.mergeSelectedTextLayers() },
                                                audioToTextDraft = state.audioToTextDraft,
                                                onSelectAudioToTextLanguage = { lang -> viewModel?.setAudioToTextLanguage(lang) },
                                                onStartAudioToText = { viewModel?.startAudioToTextTranscription() },
                                                onCancelAudioToText = { viewModel?.cancelAudioToTextTranscription() },
                                                onRetryAudioToText = { viewModel?.retryAudioToTextTranscription() },
                                                onEditTranscriptionSegment = { id, txt -> viewModel?.updateTranscriptionSegmentText(id, txt) },
                                                onToggleTranscriptionSegment = { id -> viewModel?.toggleTranscriptionSegmentSelected(id) },
                                                onSelectAllTranscriptionSegments = { all -> viewModel?.selectAllTranscriptionSegments(all) },
                                                onSelectTextApplicationMode = { mode -> viewModel?.setAudioToTextApplicationMode(mode) },
                                                onToggleApplySelectedOnly = { sel -> viewModel?.setAudioToTextApplySelectedOnly(sel) },
                                                onSelectTargetTrackLane = { lane -> viewModel?.setAudioToTextTargetTrackLane(lane) },
                                                onSelectAudioToTextPreset = { preset -> viewModel?.setAudioToTextStylePreset(preset) },
                                                onSelectAudioToTextAnimation = { anim -> viewModel?.setAudioToTextCaptionAnimation(anim) },
                                                onApplyAudioToText = { viewModel?.applyAudioToTextDraft() },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        is EditorTool.Audio -> {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                AudioPanel(
                                                    audioClips = project.audioClips,
                                                    selectedAudioClip = state.selectedAudioClip,
                                                    activeTab = tool.activeTab,
                                                    currentPositionMs = playback.positionMs,
                                                    totalDurationMs = playback.totalDurationMs,
                                                    hasMediaPermission = state.hasMediaPermission,
                                                    deviceAudioItems = state.deviceAudioItems,
                                                    onTabChange = { viewModel?.setAudioPanelTab(it) },
                                                    onSelectAudioClip = { id -> viewModel?.selectAudioClip(id) },
                                                    onAddAudio = { audio -> viewModel?.addBundledAudio(audio) },
                                                    onAddDeviceAudio = { audio -> viewModel?.addDeviceAudioItem(audio) },
                                                    onBrowseAudioFile = launchAudioPicker,
                                                    onRequestMediaPermission = launchMediaPermission,
                                                    onPreviewVolume = { id, vol -> viewModel?.previewAudioVolume(id, vol) },
                                                    onPreviewAudioProperties = { id, xform -> viewModel?.previewAudioProperties(id, xform) },
                                                    onCommitAudioProperties = { id, xform -> viewModel?.commitAudioProperties(id, xform) },
                                                    onCommitAudioChange = { viewModel?.commitAudioClipChange() },
                                                    onToggleMute = { id -> viewModel?.toggleAudioMute(id) },
                                                    onDuplicateAudio = { id -> viewModel?.duplicateAudioClip(id) },
                                                    onDeleteAudio = { id -> viewModel?.deleteAudioClip(id) },
                                                    selectedVideoClip = state.selectedClip,
                                                    onPreviewVideoVolume = { clipId, vol -> viewModel?.previewClipVolume(clipId, vol) },
                                                    onCommitVideoVolume = { viewModel?.commitClipVolume() },
                                                    onToggleVideoMute = { clipId -> viewModel?.toggleClipMute(clipId) },
                                                    onExtractVideoAudio = { viewModel?.extractAudioFromSelectedVideo() },
                                                    onToggleAudioLock = { id -> viewModel?.toggleAudioLock(id) },
                                                    isAutoCaptionRunning = state.isAutoCaptionRunning,
                                                    autoCaptionStatus = state.autoCaptionStatus,
                                                    onTranscribeAudioToText = { audioId ->
                                                        viewModel?.startAudioToTextTranscription(audioId)
                                                        viewModel?.openTool(EditorTool.Text(TextSubTab.TEXT))
                                                    },
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                SubPanelModeSwitcherDock(
                                                    activeTool = tool,
                                                    onSelectTool = { viewModel?.openTool(it) }
                                                )
                                            }
                                        }
                                        is EditorTool.Overlay -> {
                                            VideoOverlayPanel(
                                                overlays = project.videoOverlays,
                                                selectedOverlay = state.selectedOverlay,
                                                activeSubTab = tool.activeSubTab,
                                                currentPositionMs = playback.positionMs,
                                                totalDurationMs = playback.totalDurationMs,
                                                selectedEasing = state.selectedKeyframeEasing,
                                                evaluateKeyframes = evaluateKeyframes,
                                                onSelectSubTab = { viewModel?.selectOverlaySubTab(it) },
                                                onSelectOverlay = { id -> viewModel?.selectOverlay(id) },
                                                onAddOverlayClick = { viewModel?.openOverlayPickerModal() },
                                                onPreviewOverlay = { transform -> viewModel?.previewSelectedOverlayProperties(transform) },
                                                onCommitOverlay = { label, xform -> viewModel?.commitSelectedOverlayProperties(label, xform) },
                                                onCommitSliderChange = { viewModel?.commitOverlaySliderChange() },
                                                onSelectOverlayFilter = { id, filter -> viewModel?.selectOverlayLutFilter(id, filter) },
                                                onDuplicateOverlay = { id -> viewModel?.duplicateVideoOverlay(id) },
                                                onDeleteOverlay = { id -> viewModel?.deleteVideoOverlay(id) },
                                                onBringToFront = { id -> viewModel?.bringOverlayToFront(id) },
                                                onSendToBack = { id -> viewModel?.sendOverlayToBack(id) },
                                                onSelectEasing = { easing -> viewModel?.setKeyframeEasing(easing) },
                                                onToggleKeyframe = { viewModel?.toggleOrUpsertKeyframeAtPlayhead() },
                                                onPreviousKeyframe = { viewModel?.jumpToPreviousKeyframe() },
                                                onNextKeyframe = { viewModel?.jumpToNextKeyframe() },
                                                onUpdateKeyframeTransform = { transform ->
                                                    viewModel?.updateKeyframePropertyAtPlayhead(transform)
                                                },
                                                onApplyKeyframePreset = { preset -> viewModel?.applyKeyframePreset(preset) },
                                                onToggleLock = { id -> viewModel?.toggleOverlayLock(id) },
                                                onOpenMask = { viewModel?.openTool(EditorTool.Mask) },
                                                onExtractOverlayAudio = { viewModel?.extractAudioFromSelectedVideo() },
                                                onPreviewSpeedCurve = { id, curve -> viewModel?.previewOverlaySpeedCurve(id, curve) },
                                                onCommitSpeedCurve = { id, curve -> viewModel?.commitOverlaySpeedCurve(id, curve) },
                                                onApplyQuickSpeed = { id, factor -> viewModel?.applyOverlayQuickSpeed(id, factor) },
                                                onPlayheadScrub = { pos -> viewModel?.seekTo(pos) },
                                                evaluateSpeedCurve = evaluateSpeedCurve,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        EditorTool.Keyframe -> {
                                            val targetType = state.keyframeTargetType
                                            val (hasTarget, targetLabel, kfs, offsetMs, evalTransform) = when (targetType) {
                                                KeyframeTargetType.TEXT -> {
                                                    val layer = state.selectedTextLayer
                                                    if (layer == null) {
                                                        KeyframeUiBundle(false, "", emptyList(), 0L, EvaluatedTransform())
                                                    } else {
                                                        val rel = (playback.positionMs - layer.startMs).coerceIn(0L, layer.durationMs)
                                                        val ev = evaluateKeyframes.evaluate(layer.keyframes, rel, layer.baseTransform())
                                                        KeyframeUiBundle(true, layer.text, layer.keyframes, rel, ev)
                                                    }
                                                }
                                                KeyframeTargetType.VIDEO_OVERLAY -> {
                                                    val ov = state.selectedOverlay
                                                    if (ov == null) {
                                                        KeyframeUiBundle(false, "", emptyList(), 0L, EvaluatedTransform())
                                                    } else {
                                                        val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
                                                        val rel = (playback.positionMs - ov.timelineStartMs).coerceIn(0L, effDur)
                                                        val ev = evaluateKeyframes.evaluate(ov.keyframes, rel, ov.baseTransform())
                                                        KeyframeUiBundle(true, ov.title, ov.keyframes, rel, ev)
                                                    }
                                                }
                                                KeyframeTargetType.MAIN_CLIP -> {
                                                    val clip = state.selectedClip
                                                    if (clip == null) {
                                                        KeyframeUiBundle(false, "", emptyList(), 0L, EvaluatedTransform())
                                                    } else {
                                                        val dur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                                                        val rel = (playback.positionMs - clip.timelineStartMs).coerceIn(0L, dur)
                                                        val ev = evaluateKeyframes.evaluate(clip.keyframes, rel, clip.baseTransform())
                                                        KeyframeUiBundle(true, "Main Clip", clip.keyframes, rel, ev)
                                                    }
                                                }
                                            }

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                KeyframePanel(
                                                    targetType = targetType,
                                                    hasTarget = hasTarget,
                                                    targetLabel = targetLabel,
                                                    keyframes = kfs,
                                                    currentOffsetMs = offsetMs,
                                                    evaluatedTransform = evalTransform,
                                                    selectedEasing = state.selectedKeyframeEasing,
                                                    evaluateKeyframes = evaluateKeyframes,
                                                    onSelectTargetType = { target -> viewModel?.selectKeyframeTarget(target) },
                                                    onSelectEasing = { easing -> viewModel?.setKeyframeEasing(easing) },
                                                    onToggleKeyframe = { viewModel?.toggleOrUpsertKeyframeAtPlayhead() },
                                                    onPreviousKeyframe = { viewModel?.jumpToPreviousKeyframe() },
                                                    onNextKeyframe = { viewModel?.jumpToNextKeyframe() },
                                                    onUpdateTransformAtPlayhead = { transform ->
                                                        viewModel?.updateKeyframePropertyAtPlayhead(transform)
                                                    },
                                                    onApplyPreset = { preset -> viewModel?.applyKeyframePreset(preset) },
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                SubPanelModeSwitcherDock(
                                                    activeTool = tool,
                                                    onSelectTool = { viewModel?.openTool(it) }
                                                )
                                            }
                                        }
                                        EditorTool.Transition -> TransitionsPanel(
                                            clip = state.selectedClip,
                                            cutContext = state.activeTransitionCut,
                                            onPreviewTransition = { clipId, trans, playCut ->
                                                viewModel?.previewClipTransition(clipId, trans, playCut)
                                            },
                                            onApplyToAllCuts = { trans ->
                                                viewModel?.applyTransitionToAllCuts(trans)
                                            },
                                            onCancel = { viewModel?.cancelSubPanel() },
                                            onCommit = { viewModel?.commitSubPanel() }
                                        )
                                        EditorTool.Mask -> MaskingPanel(
                                            targetLabel = activeMaskLabel,
                                            hasTarget = hasMaskTarget,
                                            mask = activeMask,
                                            currentOffsetMs = activeMaskOffsetMs,
                                            selectedCustomPointIndex = selectedCustomMaskPointIndex,
                                            onSelectCustomPoint = { selectedCustomMaskPointIndex = it },
                                            onPreviewMask = { updated -> viewModel?.previewActiveMask(updated) },
                                            onCommitDragMask = { viewModel?.commitActiveMask() },
                                            onSetMask = { updated -> viewModel?.setActiveMask(updated) },
                                            onToggleKeyframe = { viewModel?.toggleMaskKeyframeAtPlayhead() },
                                            onPreviousKeyframe = { viewModel?.jumpToPreviousMaskKeyframe() },
                                            onNextKeyframe = { viewModel?.jumpToNextMaskKeyframe() },
                                            onCancel = { viewModel?.cancelSubPanel() },
                                            onCommit = { viewModel?.commitSubPanel() },
                                            evaluateMask = evaluateMask,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        EditorTool.Blend -> BlendOpacityPanel(
                                            clip = state.selectedClip,
                                            onUpdateBlend = { clipId, mode, opac -> viewModel?.setClipBlendAndOpacity(clipId, mode, opac) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.ProColor -> ProColorPanel(
                                            clip = state.selectedClip,
                                            beforeAfterSplitX = state.beforeAfterSplitX,
                                            onUpdateColor = { clipId, grade -> viewModel?.updateProColorGrade(clipId, grade) },
                                            onUpdateStabilization = { clipId, stab -> viewModel?.updateStabilization(clipId, stab) },
                                            onSplitChange = { split -> viewModel?.setBeforeAfterSplit(split) },
                                            onSavePreset = { name, grade -> viewModel?.saveCustomColorPreset(name, grade) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.Effects -> VideoEffectsPanel(
                                            clip = state.selectedClip,
                                            onAddEffect = { clipId, eff -> viewModel?.addVideoEffect(clipId, eff) },
                                            onUpdateEffect = { clipId, effId, intensity -> viewModel?.updateVideoEffect(clipId, effId, intensity) },
                                            onRemoveEffect = { clipId, effId -> viewModel?.removeVideoEffect(clipId, effId) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.ChromaKey -> ChromaKeyPanel(
                                            clip = state.selectedClip,
                                            onUpdateChromaKey = { clipId, ck -> viewModel?.updateChromaKey(clipId, ck) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.Reframe -> SmartReframePanel(
                                            currentRatio = project.aspectRatio,
                                            onApplyReframe = { ratio -> viewModel?.applySmartReframe(ratio) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.ProAudio -> ProAudioPanel(
                                            selectedAudio = state.selectedAudioClip,
                                            audioDucking = project.audioDucking,
                                            isRecordingVoiceover = state.isRecordingVoiceover,
                                            currentPositionMs = playback.positionMs,
                                            onStartVoiceover = { viewModel?.startVoiceoverRecording() },
                                            onStopVoiceover = { viewModel?.stopVoiceoverRecording() },
                                            onDetectBeats = { id -> viewModel?.detectBeatsOnAudio(id) },
                                            onUpdateDucking = { duck -> viewModel?.updateAudioDucking(duck) },
                                            onUpdateFx = { id, fx -> viewModel?.updateAudioFx(id, fx) },
                                            onAddVolumeKeyframe = { id, pos, vol -> viewModel?.addAudioVolumeKeyframe(id, pos, vol) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.Stickers -> StickersAndTtsPanel(
                                            onAddSticker = { assetPath, label, kind -> viewModel?.addStickerLayer(assetPath, label, kind) },
                                            onGenerateTts = { text -> viewModel?.generateTtsAudio(text) },
                                            onDone = { viewModel?.openTool(EditorTool.None) },
                                            selectedSticker = state.selectedStickerLayer,
                                            onToggleStickerLock = { id -> viewModel?.toggleStickerLock(id) },
                                            onDuplicateSticker = { id -> viewModel?.duplicateStickerLayer(id) },
                                            onDeleteSticker = { id -> viewModel?.deleteStickerLayer(id) }
                                        )
                                        EditorTool.AiTools -> AiSmartToolsPanel(
                                            candidates = state.silenceCandidates,
                                            onScanSilence = { viewModel?.scanSilenceAndFillers() },
                                            onApplyCuts = { candidateIds -> viewModel?.applySilenceCuts(candidateIds) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.VersionHistory -> VersionHistoryAndTemplatesPanel(
                                            snapshots = state.snapshots,
                                            templates = state.templates,
                                            onSaveSnapshot = { name -> viewModel?.saveNamedSnapshot(name) },
                                            onRestoreSnapshot = { snap -> viewModel?.restoreSnapshot(snap) },
                                            onSaveTemplate = { name -> viewModel?.saveAsTemplate(name) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                        EditorTool.BatchExport -> BatchExportPanel(
                                            batchStatus = state.batchExportStatus,
                                            onStartBatchExport = { items -> viewModel?.startBatchExport(items) },
                                            onDone = { viewModel?.openTool(EditorTool.None) }
                                        )
                                    }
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
                        onConfirm = { newText -> viewModel?.commitTextContent(editingLayer.id, newText) },
                        onDismiss = { viewModel?.dismissTextContentEditor() }
                    )
                }

                // Offline Export Sheet
                ExportSheet(
                    visible = state.showExportSheet,
                    projectTitle = project.title,
                    resolution = state.exportResolution,
                    fps = state.exportFps,
                    exportProgress = state.exportProgress,
                    onSelectResolution = { viewModel?.selectExportResolution(it) },
                    onSelectFps = { viewModel?.selectExportFps(it) },
                    onStartExport = { viewModel?.startExport() },
                    onCancelExport = { viewModel?.cancelExport() },
                    onDismiss = { viewModel?.dismissExportSheet() }
                )

                // Video Overlay Picker Modal
                if (state.showOverlayPickerModal) {
                    OverlayVideoPickerModal(
                        hasPermission = state.hasMediaPermission,
                        videos = state.deviceVideoItems,
                        thumbnails = state.overlayPickerThumbnails,
                        onRequestPermission = launchMediaPermission,
                        onSelectVideo = { viewModel?.addVideoOverlayFromMedia(it) },
                        onAddDemoOverlay = { viewModel?.addBundledDemoVideoOverlay() },
                        onDismiss = { viewModel?.dismissOverlayPickerModal() }
                    )
                }

                // Exit Confirmation Dialog
                VakEditConfirmDialog(
                    visible = state.showExitConfirmDialog,
                    title = "Are you sure?",
                    message = "Your recent changes won't be saved if you exit now.",
                    confirmLabel = "I'm sure",
                    cancelLabel = "Cancel",
                    onConfirm = {
                        if (viewModel != null) viewModel.confirmDiscardAndExit(onExit) else onExit()
                    },
                    onDismiss = { viewModel?.dismissExitConfirmDialog() }
                )
            }
        }

        // Transient status / transcription progress / error banner
        val banner = state.errorMessage ?: state.autoCaptionStatus ?: state.statusMessage
        if (banner != null) {
            val isError = state.errorMessage != null
            val showSpinner = !isError && state.isAutoCaptionRunning
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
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
                    .clickable { viewModel?.clearMessages() }
                    .padding(horizontal = spacing.md, vertical = spacing.sm)
            ) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        color = colors.accentPurple,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = banner,
                    style = typography.labelMedium,
                    color = if (isError) colors.destructiveRed else colors.textPrimary
                )
            }
        }

        BlockingLoaderOverlay(
            visible = state.isBlockingBusy,
            message = state.busyMessage ?: "Loading..."
        )
    }
}

private object DummyVideoPlayerPort : VideoPlayerPort {
    override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState())
    override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false)
    override suspend fun loadProject(project: VideoProject) {}
    override suspend fun updateLiveParameters(project: VideoProject) {}
    override fun play() {}
    override fun pause() {}
    override fun seekTo(positionMs: Long) {}
    override fun setMuted(muted: Boolean) {}
    override fun release() {}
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
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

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
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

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
                .size(44.dp)
                .clip(shapes.circle)
                .clickable(onClick = onTogglePlay)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(shapes.circle)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.circle)
            ) {
                Icon(
                    imageVector = if (isPlaying) Lucide.Pause else Lucide.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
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
    canExtractAudio: Boolean,
    canAutoCaption: Boolean,
    isAutoCaptionRunning: Boolean,
    isSelectedLocked: Boolean,
    hasSelectedItem: Boolean,
    canDeleteSelected: Boolean,
    onSplitClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onAudioClick: () -> Unit,
    onExtractAudioClick: () -> Unit,
    onAutoCaptionClick: () -> Unit,
    onOverlayClick: () -> Unit,
    onCanvasClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onTextClick: () -> Unit,
    onKeyframeClick: () -> Unit,
    onToggleLockClick: () -> Unit,
    onDuplicateClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onTransitionClick: () -> Unit = {},
    onMaskClick: () -> Unit = {},
    onBlendClick: () -> Unit = {},
    onProColorClick: () -> Unit = {},
    onEffectsClick: () -> Unit = {},
    onChromaKeyClick: () -> Unit = {},
    onReframeClick: () -> Unit = {},
    onProAudioClick: () -> Unit = {},
    onStickersClick: () -> Unit = {},
    onAiCutClick: () -> Unit = {},
    onFreezeClick: () -> Unit = {},
    onReverseClick: () -> Unit = {},
    onProxyClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onBatchExportClick: () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(VakEditTheme.colors.backgroundPrimary)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = VakEditTheme.spacing.sm, vertical = VakEditTheme.spacing.xs)
    ) {
        VakEditToolItem(icon = Lucide.Scissors, label = "Split", onClick = onSplitClick)
        VakEditToolItem(icon = Lucide.Sparkles, label = "Filters", onClick = onFiltersClick)
        VakEditToolItem(icon = Lucide.Music, label = "Audio", onClick = onAudioClick)
        VakEditToolItem(
            icon = Lucide.AudioLines,
            label = "Extract",
            enabled = canExtractAudio && !isSelectedLocked,
            onClick = onExtractAudioClick
        )
        VakEditToolItem(
            icon = Lucide.Sparkles,
            label = if (isAutoCaptionRunning) "Transcribing" else "Audio→Text",
            enabled = canAutoCaption && !isAutoCaptionRunning,
            onClick = onAutoCaptionClick
        )
        VakEditToolItem(icon = Lucide.Layers, label = "Overlay", onClick = onOverlayClick)
        VakEditToolItem(icon = Lucide.Crop, label = "Canvas", onClick = onCanvasClick)
        VakEditToolItem(icon = Lucide.Gauge, label = "Speed", onClick = onSpeedClick)
        VakEditToolItem(icon = Lucide.Type, label = "Text", onClick = onTextClick)
        VakEditToolItem(icon = Lucide.Diamond, label = "Animate", onClick = onKeyframeClick)
        VakEditToolItem(
            icon = if (isSelectedLocked) Lucide.Lock else Lucide.LockOpen,
            label = if (isSelectedLocked) "Unlock" else "Lock",
            isSelected = isSelectedLocked,
            enabled = hasSelectedItem,
            onClick = onToggleLockClick
        )
        VakEditToolItem(icon = Lucide.Copy, label = "Duplicate", onClick = onDuplicateClick)
        VakEditToolItem(
            icon = Lucide.Trash2,
            label = "Delete",
            enabled = canDeleteSelected,
            onClick = onDeleteClick
        )
        VakEditToolItem(icon = Lucide.ArrowLeftRight, label = "Transitions", onClick = onTransitionClick)
        VakEditToolItem(icon = Lucide.CircleDot, label = "Mask", onClick = onMaskClick)
        VakEditToolItem(icon = Lucide.Blend, label = "Blend", onClick = onBlendClick)
        VakEditToolItem(icon = Lucide.Palette, label = "Color+", onClick = onProColorClick)
        VakEditToolItem(icon = Lucide.WandSparkles, label = "Effects", onClick = onEffectsClick)
        VakEditToolItem(icon = Lucide.Pipette, label = "Chroma", onClick = onChromaKeyClick)
        VakEditToolItem(icon = Lucide.SlidersHorizontal, label = "Reframe", onClick = onReframeClick)
        VakEditToolItem(icon = Lucide.Mic, label = "Audio+", onClick = onProAudioClick)
        VakEditToolItem(icon = Lucide.Sticker, label = "Stickers", onClick = onStickersClick)
        VakEditToolItem(icon = Lucide.Scissors, label = "AI Cut", onClick = onAiCutClick)
        VakEditToolItem(icon = Lucide.Snowflake, label = "Freeze", onClick = onFreezeClick)
        VakEditToolItem(icon = Lucide.RotateCcw, label = "Reverse", onClick = onReverseClick)
        VakEditToolItem(icon = Lucide.Film, label = "Proxy", onClick = onProxyClick)
        VakEditToolItem(icon = Lucide.History, label = "History", onClick = onHistoryClick)
        VakEditToolItem(icon = Lucide.Upload, label = "Batch", onClick = onBatchExportClick)
    }
}

@Composable
private fun SubPanelModeSwitcherDock(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    VakEditBottomToolBar {
        VakEditToolItem(
            icon = Lucide.Sparkles,
            label = "Filter",
            isSelected = activeTool == EditorTool.Filter,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Filter) }
        )
        VakEditToolItem(
            icon = Lucide.Crop,
            label = "Crop",
            isSelected = activeTool == EditorTool.Canvas,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Canvas) }
        )
        VakEditToolItem(
            icon = Lucide.Gauge,
            label = "Speed",
            isSelected = activeTool == EditorTool.Speed,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Speed) }
        )
        VakEditToolItem(
            icon = Lucide.Type,
            label = "Text",
            isSelected = activeTool is EditorTool.Text,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Text()) }
        )
        VakEditToolItem(
            icon = Lucide.Layers,
            label = "Overlay",
            isSelected = activeTool is EditorTool.Overlay,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Overlay()) }
        )
        VakEditToolItem(
            icon = Lucide.Music,
            label = "Audio",
            isSelected = activeTool is EditorTool.Audio,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Audio()) }
        )
        VakEditToolItem(
            icon = Lucide.Diamond,
            label = "Animate",
            isSelected = activeTool == EditorTool.Keyframe,
            showActiveDot = true,
            onClick = { onSelectTool(EditorTool.Keyframe) }
        )
    }
}

@Composable
private fun TextEditModal(
    layer: TextLayer,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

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
                VakEditPillButton(
                    text = "Cancel",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
                VakEditPillButton(
                    text = "Apply",
                    variant = VakEditPillVariant.Dark,
                    size = VakEditPillSize.Compact,
                    onClick = { onConfirm(draftText) }
                )
            }
        }
    }
}

private data class KeyframeUiBundle(
    val hasTarget: Boolean,
    val label: String,
    val keyframes: List<com.vakedit.core.domain.model.LayerKeyframe>,
    val offsetMs: Long,
    val evaluated: EvaluatedTransform
)

@Composable
private fun OverlayVideoPickerModal(
    hasPermission: Boolean,
    videos: List<LocalMediaItem>,
    thumbnails: Map<String, ByteArray>,
    onRequestPermission: () -> Unit,
    onSelectVideo: (LocalMediaItem) -> Unit,
    onAddDemoOverlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .clip(shapes.dialog)
                .background(colors.surfaceElevated)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .padding(spacing.lg)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Add Video Overlay",
                        style = typography.dialogTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Select a local video to layer on top of your timeline",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Lucide.X,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                VakEditPillButton(
                    text = "Add Demo Overlay",
                    leadingIcon = Lucide.Sparkles,
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    onClick = onAddDemoOverlay
                )
                if (!hasPermission) {
                    VakEditPillButton(
                        text = "Allow Gallery Access",
                        leadingIcon = Lucide.FolderOpen,
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = onRequestPermission
                    )
                }
            }

            if (videos.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Text(
                        text = if (hasPermission) "No device videos found. Use Demo Overlay above." else "Grant gallery access or use Demo Overlay.",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(vertical = spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(items = videos, key = { it.id }) { item ->
                        val thumbBytes = thumbnails[item.id]
                        val bitmap = remember(thumbBytes) { thumbBytes?.toImageBitmapOrNull() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(shapes.sm)
                                .background(colors.surfaceCard)
                                .border(1.dp, colors.borderSubtle, shapes.sm)
                                .clickable { onSelectVideo(item) }
                        ) {
                            if (bitmap != null) {
                                ComposeImage(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Lucide.Film,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(shapes.xs)
                                    .background(colors.badgeScrim)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = formatTimecode(item.durationMs),
                                    style = typography.microBadge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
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
    is EditorTool.Audio -> tool.activeTab.label
    is EditorTool.Overlay -> "Overlay • ${tool.activeSubTab.label}"
    EditorTool.Keyframe -> "Animate"
    EditorTool.Transition -> "Transitions"
    EditorTool.Mask -> "Mask"
    EditorTool.Blend -> "Blend"
    EditorTool.ProColor -> "Color+"
    EditorTool.Effects -> "Effects"
    EditorTool.ChromaKey -> "Chroma Key"
    EditorTool.Reframe -> "Smart Reframe"
    EditorTool.ProAudio -> "Audio+"
    EditorTool.Stickers -> "Stickers & TTS"
    EditorTool.AiTools -> "AI Smart Cut"
    EditorTool.VersionHistory -> "Version History"
    EditorTool.BatchExport -> "Batch Export"
}

private fun formatTimecode(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}

@Preview
@Composable
fun EditorScreenPreview() {
    val sampleProject = VideoProject(
        id = "sample_proj_1",
        title = "Sample Video Project",
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
        aspectRatio = AspectRatio.RATIO_9_16,
        cropMode = CropMode.CROP,
        clips = listOf(
            VideoClip(
                id = "clip_1",
                sourceUri = "files/demo/lighthouse_sample.mp4",
                sourceDurationMs = 10_000L,
                trimStartMs = 0L,
                trimEndMs = 10_000L,
                timelineStartMs = 0L,
                lutFilter = LutFilter.CINEMATIC,
                lutIntensity = 0.8f,
                volume = 1.0f
            )
        ),
        textLayers = listOf(
            TextLayer(
                id = "text_1",
                text = "AutoCaption AI",
                startMs = 500L,
                endMs = 4_500L,
                alignment = TextAlignment.CENTER
            )
        )
    )

    val sampleSnapshot = com.vakedit.core.domain.history.EditorSnapshot(
        project = sampleProject,
        canUndo = false,
        canRedo = false,
        undoCount = 0,
        redoCount = 0,
        isDirty = false
    )

    VakEditTheme {
        EditorScreenContent(
            projectId = "sample_proj_1",
            onExit = {},
            playerSurface = { _, _ -> },
            state = EditorUiState(
                isLoading = false,
                snapshot = sampleSnapshot
            ),
            playback = PlaybackState(
                isPlaying = false,
                positionMs = 2_500L,
                totalDurationMs = 10_000L
            )
        )
    }
}
