package com.weshot.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.weshot.core.domain.history.EditorSnapshot
import com.weshot.core.domain.history.ProjectHistoryStore
import com.weshot.core.domain.model.AspectRatio
import com.weshot.core.domain.model.AudioCategory
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.AudioPanelTab
import com.weshot.core.domain.model.CropMode
import com.weshot.core.domain.model.EditorTool
import com.weshot.core.domain.model.EvaluatedTransform
import com.weshot.core.domain.model.KeyframeAnimationPreset
import com.weshot.core.domain.model.KeyframeEasing
import com.weshot.core.domain.model.KeyframeTargetType
import com.weshot.core.domain.model.LutFilter
import com.weshot.core.domain.model.SpeedPoint
import com.weshot.core.domain.model.TextLayer
import com.weshot.core.domain.model.TextStylePreset
import com.weshot.core.domain.model.TextSubTab
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoOverlay
import com.weshot.core.domain.model.VideoOverlaySubTab
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.ExportConfig
import com.weshot.core.domain.port.ExportFps
import com.weshot.core.domain.port.ExportProgress
import com.weshot.core.domain.port.ExportResolution
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.LocalAudioItem
import com.weshot.core.domain.port.LocalMediaItem
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.MediaType
import com.weshot.core.domain.port.PlaybackState
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.usecase.EvaluateKeyframesUseCase
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.domain.usecase.ReorderClipsUseCase
import com.weshot.core.domain.usecase.SplitVideoClipUseCase
import com.weshot.core.domain.usecase.TrimVideoClipUseCase
import com.weshot.core.domain.usecase.UpdateTextLayerUseCase
import com.weshot.core.domain.usecase.UpdateVideoOverlayUseCase
import com.weshot.feature.editor.canvas.TimelineDefaults
import com.weshot.feature.editor.model.BundledAudioItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

data class EditorUiState(
    val isLoading: Boolean = true,
    val busyMessage: String? = null,
    val snapshot: EditorSnapshot? = null,
    val activeTool: EditorTool = EditorTool.None,
    val selectedClipId: String? = null,
    val selectedOverlayId: String? = null,
    val selectedTextLayerId: String? = null,
    val selectedAudioClipId: String? = null,
    val keyframeTargetType: KeyframeTargetType = KeyframeTargetType.TEXT,
    val selectedKeyframeEasing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT,
    val timelinePixelsPerMs: Float = TimelineDefaults.DEFAULT_PIXELS_PER_MS,
    val showSafeArea: Boolean = false,
    val isFullscreenPreview: Boolean = false,
    val isMuted: Boolean = false,
    val hasUnconfirmedChanges: Boolean = false,
    val showExitConfirmDialog: Boolean = false,
    val showExportSheet: Boolean = false,
    val showOverlayPickerModal: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val deviceVideoItems: List<LocalMediaItem> = emptyList(),
    val deviceAudioItems: List<LocalAudioItem> = emptyList(),
    val overlayPickerThumbnails: Map<String, ByteArray> = emptyMap(),
    val editingTextLayerId: String? = null,
    val exportResolution: ExportResolution = ExportResolution.FHD_1080P,
    val exportFps: ExportFps = ExportFps.FPS_30,
    val exportProgress: ExportProgress = ExportProgress.Idle,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val isBlockingBusy: Boolean
        get() = isLoading || busyMessage != null

    val project: VideoProject?
        get() = snapshot?.project

    val selectedClip: VideoClip?
        get() {
            val proj = project ?: return null
            return proj.clips.firstOrNull { it.id == selectedClipId } ?: proj.clips.firstOrNull()
        }

    val selectedOverlay: VideoOverlay?
        get() = project?.videoOverlays?.firstOrNull { it.id == selectedOverlayId }

    val selectedTextLayer: TextLayer?
        get() = project?.textLayers?.firstOrNull { it.id == selectedTextLayerId }

    val selectedAudioClip: AudioClip?
        get() = project?.audioClips?.firstOrNull { it.id == selectedAudioClipId }
}

/**
 * Root ViewModel for the offline video editor.
 *
 * Bridges [ProjectHistoryStore] (`ArrayDeque(30)` undo/redo), [VideoPlayerPort],
 * [VideoExporterPort], [FrameExtractorPort], [MediaPickerPort], and debounced (`800ms`) persistence.
 */
class EditorViewModel(
    private val projectId: String,
    private val projectRepository: ProjectRepository,
    val videoPlayer: VideoPlayerPort,
    private val videoExporter: VideoExporterPort,
    val frameExtractor: FrameExtractorPort,
    private val mediaPicker: MediaPickerPort? = null,
    private val splitVideoClip: SplitVideoClipUseCase = SplitVideoClipUseCase(),
    private val trimVideoClip: TrimVideoClipUseCase = TrimVideoClipUseCase(),
    val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val updateTextLayer: UpdateTextLayerUseCase = UpdateTextLayerUseCase(),
    private val reorderClips: ReorderClipsUseCase = ReorderClipsUseCase(),
    val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase(),
    private val updateVideoOverlay: UpdateVideoOverlayUseCase = UpdateVideoOverlayUseCase(),
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = videoPlayer.playbackState

    private var historyStore: ProjectHistoryStore? = null
    private var entryBaselineProject: VideoProject? = null
    private var subPanelEntryProject: VideoProject? = null

    private var autoSaveJob: Job? = null
    private var playerSyncJob: Job? = null
    private var exportJob: Job? = null
    private var deviceMediaJob: Job? = null
    private var deviceAudioJob: Job? = null
    private val requestedOverlayThumbIds = mutableSetOf<String>()
    private val busyEntries = ArrayDeque<Pair<Long, String>>()
    private var busyTokenSeq = 0L
    private var idSequence = 0L

    init {
        loadInitialProject()
        refreshDeviceLibraryAccess()
    }

    private fun loadInitialProject() {
        viewModelScope.launch {
            runBusyTask("Loading project & assets...") {
                val loaded = projectRepository.getProjectById(projectId) ?: run {
                    projectRepository.seedDemoProjectIfEmpty()
                    projectRepository.getProjectById(projectId)
                }

                if (loaded == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Project '$projectId' could not be found."
                        )
                    }
                    return@runBusyTask
                }

                val normalized = loaded.copy(
                    clips = evaluateSpeedCurve.recalculateTimelineOffsets(loaded.clips)
                )
                entryBaselineProject = normalized
                val store = ProjectHistoryStore(initialProject = normalized)
                historyStore = store

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        snapshot = store.state.value,
                        selectedClipId = normalized.clips.firstOrNull()?.id,
                        selectedOverlayId = normalized.videoOverlays.firstOrNull()?.id,
                        selectedTextLayerId = normalized.textLayers.firstOrNull()?.id,
                        selectedAudioClipId = normalized.audioClips.firstOrNull()?.id
                    )
                }

                videoPlayer.loadProject(normalized)
            }
        }
    }

    private fun syncSnapshotFromStore() {
        val snapshot = historyStore?.state?.value ?: return
        _uiState.update { state ->
            val validClipId = snapshot.project.clips
                .firstOrNull { it.id == state.selectedClipId }?.id
                ?: snapshot.project.clips.firstOrNull()?.id
            val validOverlayId = snapshot.project.videoOverlays
                .firstOrNull { it.id == state.selectedOverlayId }?.id
            val validTextId = snapshot.project.textLayers
                .firstOrNull { it.id == state.selectedTextLayerId }?.id
            val validAudioId = snapshot.project.audioClips
                .firstOrNull { it.id == state.selectedAudioClipId }?.id
            state.copy(
                snapshot = snapshot,
                selectedClipId = validClipId,
                selectedOverlayId = validOverlayId,
                selectedTextLayerId = validTextId,
                selectedAudioClipId = validAudioId
            )
        }
    }

    // region Device Media & Audio Library

    fun refreshDeviceLibraryAccess() {
        val picker = mediaPicker ?: return
        viewModelScope.launch {
            val granted = runCatching { picker.hasMediaPermission() }.getOrDefault(false)
            _uiState.update { it.copy(hasMediaPermission = granted) }
            if (granted) {
                if (deviceMediaJob?.isActive != true) {
                    observeDeviceVideos(picker)
                }
                if (deviceAudioJob?.isActive != true) {
                    observeDeviceAudio(picker)
                }
            }
        }
    }

    fun onMediaPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasMediaPermission = granted) }
        val picker = mediaPicker ?: return
        if (granted) {
            observeDeviceVideos(picker)
            observeDeviceAudio(picker)
        }
    }

    private fun observeDeviceVideos(picker: MediaPickerPort) {
        deviceMediaJob?.cancel()
        deviceMediaJob = viewModelScope.launch {
            picker.observeMedia(albumId = null)
                .catch { /* keep existing */ }
                .collect { items ->
                    val videos = items.filter { it.type == MediaType.VIDEO }
                    _uiState.update { it.copy(deviceVideoItems = videos) }
                    extractOverlayPickerThumbnails(videos)
                }
        }
    }

    private fun observeDeviceAudio(picker: MediaPickerPort) {
        deviceAudioJob?.cancel()
        deviceAudioJob = viewModelScope.launch {
            picker.observeAudioFiles()
                .catch { /* keep existing */ }
                .collect { audioItems ->
                    _uiState.update { it.copy(deviceAudioItems = audioItems) }
                }
        }
    }

    private fun extractOverlayPickerThumbnails(items: List<LocalMediaItem>) {
        items.take(40).forEach { item ->
            if (!requestedOverlayThumbIds.add(item.id)) return@forEach
            viewModelScope.launch {
                val ts = (item.durationMs / 4L).coerceIn(0L, 1_000L)
                frameExtractor.extractFrame(
                    sourceUri = item.uri,
                    timestampMs = ts,
                    targetWidthPx = 200,
                    targetHeightPx = 200
                ).onSuccess { frame ->
                    if (frame.imageBytes.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(overlayPickerThumbnails = state.overlayPickerThumbnails + (item.id to frame.imageBytes))
                        }
                    }
                }
            }
        }
    }

    // endregion

    // region Playback & Navigation Controls

    fun togglePlayPause() {
        if (_uiState.value.isBlockingBusy) return
        if (playbackState.value.isPlaying) {
            videoPlayer.pause()
        } else {
            videoPlayer.play()
        }
    }

    fun pausePlayback() {
        if (playbackState.value.isPlaying) {
            videoPlayer.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        if (_uiState.value.isBlockingBusy) return
        videoPlayer.seekTo(positionMs)
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = next) }
        videoPlayer.setMuted(next)
    }

    fun toggleSafeArea() {
        _uiState.update { it.copy(showSafeArea = !it.showSafeArea) }
    }

    fun toggleFullscreenPreview() {
        _uiState.update { it.copy(isFullscreenPreview = !it.isFullscreenPreview) }
    }

    fun updateTimelineZoom(pixelsPerMs: Float) {
        _uiState.update {
            it.copy(
                timelinePixelsPerMs = pixelsPerMs.coerceIn(
                    TimelineDefaults.MIN_PIXELS_PER_MS,
                    TimelineDefaults.MAX_PIXELS_PER_MS
                )
            )
        }
    }

    fun selectClip(clipId: String?) {
        _uiState.update { state ->
            state.copy(
                selectedClipId = clipId,
                keyframeTargetType = if (clipId != null) KeyframeTargetType.MAIN_CLIP else state.keyframeTargetType
            )
        }
    }

    fun selectOverlay(overlayId: String?) {
        _uiState.update { state ->
            state.copy(
                selectedOverlayId = overlayId,
                keyframeTargetType = if (overlayId != null) KeyframeTargetType.VIDEO_OVERLAY else state.keyframeTargetType
            )
        }
    }

    fun selectTextLayer(layerId: String?) {
        _uiState.update { state ->
            state.copy(
                selectedTextLayerId = layerId,
                keyframeTargetType = if (layerId != null) KeyframeTargetType.TEXT else state.keyframeTargetType
            )
        }
    }

    fun selectAudioClip(audioId: String?) {
        _uiState.update { it.copy(selectedAudioClipId = audioId) }
    }

    // endregion

    // region Tool Lifecycle & Undo/Redo

    fun openTool(tool: EditorTool) {
        val currentProject = historyStore?.currentProject
        if (_uiState.value.activeTool == EditorTool.None && currentProject != null) {
            subPanelEntryProject = currentProject
        }
        val resolvedTool = when (tool) {
            is EditorTool.Text -> {
                if (currentProject != null) {
                    val activeLayerId = _uiState.value.selectedTextLayerId
                        ?: currentProject.textLayers.firstOrNull()?.id
                    if (activeLayerId == null) {
                        addDefaultTextLayer()
                    } else {
                        _uiState.update {
                            it.copy(
                                selectedTextLayerId = activeLayerId,
                                keyframeTargetType = KeyframeTargetType.TEXT
                            )
                        }
                    }
                }
                tool
            }
            is EditorTool.Overlay -> {
                if (currentProject != null) {
                    val activeOverlayId = _uiState.value.selectedOverlayId
                        ?: currentProject.videoOverlays.firstOrNull()?.id
                    if (activeOverlayId != null) {
                        _uiState.update {
                            it.copy(
                                selectedOverlayId = activeOverlayId,
                                keyframeTargetType = KeyframeTargetType.VIDEO_OVERLAY
                            )
                        }
                    }
                }
                tool
            }
            EditorTool.Keyframe -> {
                val target = resolveBestKeyframeTarget(currentProject)
                _uiState.update { it.copy(keyframeTargetType = target) }
                tool
            }
            else -> tool
        }
        _uiState.update { it.copy(activeTool = resolvedTool) }
    }

    private fun resolveBestKeyframeTarget(project: VideoProject?): KeyframeTargetType {
        val state = _uiState.value
        if (state.selectedOverlayId != null && project?.videoOverlays?.any { it.id == state.selectedOverlayId } == true) {
            return KeyframeTargetType.VIDEO_OVERLAY
        }
        if (state.selectedTextLayerId != null && project?.textLayers?.any { it.id == state.selectedTextLayerId } == true) {
            return KeyframeTargetType.TEXT
        }
        if (project?.videoOverlays?.isNotEmpty() == true) return KeyframeTargetType.VIDEO_OVERLAY
        if (project?.textLayers?.isNotEmpty() == true) return KeyframeTargetType.TEXT
        return KeyframeTargetType.MAIN_CLIP
    }

    fun selectTextSubTab(subTab: TextSubTab) {
        _uiState.update { it.copy(activeTool = EditorTool.Text(subTab)) }
    }

    fun selectOverlaySubTab(subTab: VideoOverlaySubTab) {
        _uiState.update { it.copy(activeTool = EditorTool.Overlay(subTab)) }
    }

    fun setAudioPanelMode(isSfxMode: Boolean) {
        val tab = if (isSfxMode) AudioPanelTab.EFFECT else AudioPanelTab.MUSIC
        _uiState.update { it.copy(activeTool = EditorTool.Audio(isSfxMode = isSfxMode, activeTab = tab)) }
    }

    fun setAudioPanelTab(tab: AudioPanelTab) {
        _uiState.update {
            it.copy(
                activeTool = EditorTool.Audio(
                    isSfxMode = tab == AudioPanelTab.EFFECT,
                    activeTab = tab
                )
            )
        }
    }

    fun commitSubPanel() {
        val current = historyStore?.currentProject ?: return
        subPanelEntryProject = null
        _uiState.update { it.copy(activeTool = EditorTool.None) }
        flushSave(current, markConfirmed = false)
    }

    fun cancelSubPanel() {
        val store = historyStore ?: return
        val revertTarget = subPanelEntryProject
        subPanelEntryProject = null
        store.discardPreview()
        if (revertTarget != null && revertTarget != store.currentProject) {
            store.commit(revertTarget)
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(revertTarget, busyLabel = "Reloading timeline...")
        } else {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, busyLabel = null)
        }
        _uiState.update { it.copy(activeTool = EditorTool.None) }
    }

    fun undo() {
        val store = historyStore ?: return
        if (store.undo()) {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, busyLabel = "Reloading timeline...")
        }
    }

    fun redo() {
        val store = historyStore ?: return
        if (store.redo()) {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, busyLabel = "Reloading timeline...")
        }
    }

    fun saveAndConfirmChanges() {
        val current = historyStore?.currentProject ?: return
        entryBaselineProject = current
        flushSave(current, markConfirmed = true, showBusy = true)
        _uiState.update { it.copy(statusMessage = "Project saved offline") }
    }

    fun requestExit(onExitConfirmed: () -> Unit) {
        if (_uiState.value.isBlockingBusy) return
        if (_uiState.value.hasUnconfirmedChanges) {
            _uiState.update { it.copy(showExitConfirmDialog = true) }
        } else {
            pausePlayback()
            onExitConfirmed()
        }
    }

    fun dismissExitConfirmDialog() {
        _uiState.update { it.copy(showExitConfirmDialog = false) }
    }

    fun confirmDiscardAndExit(onExitConfirmed: () -> Unit) {
        _uiState.update { it.copy(showExitConfirmDialog = false) }
        autoSaveJob?.cancel()
        pausePlayback()
        val baseline = entryBaselineProject
        if (baseline != null) {
            viewModelScope.launch {
                runBusyTask("Restoring saved project...") {
                    runCatching { projectRepository.saveProject(baseline) }
                }
                onExitConfirmed()
            }
        } else {
            onExitConfirmed()
        }
    }

    // endregion

    // region Timeline Clip Operations

    fun splitSelectedOrPlayheadClip() {
        val store = historyStore ?: return
        val posMs = playbackState.value.positionMs
        splitVideoClip(
            project = store.currentProject,
            playheadTimelineMs = posMs,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated, busyLabel = "Splitting clip...")
        }.onFailure { error ->
            _uiState.update { it.copy(errorMessage = error.message ?: "Unable to split clip at playhead") }
        }
    }

    fun duplicateSelectedClip() {
        val store = historyStore ?: return
        val clipId = _uiState.value.selectedClipId ?: store.currentProject.clips.firstOrNull()?.id ?: return
        reorderClips.duplicateClip(
            project = store.currentProject,
            clipId = clipId,
            newClipId = nextId("clip"),
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated, busyLabel = "Duplicating clip...")
        }.onFailure { error ->
            _uiState.update { it.copy(errorMessage = error.message ?: "Unable to duplicate clip") }
        }
    }

    fun deleteSelectedClip() {
        val store = historyStore ?: return
        val clipId = _uiState.value.selectedClipId ?: return
        reorderClips.deleteClip(
            project = store.currentProject,
            clipId = clipId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated, busyLabel = "Updating timeline...")
        }.onFailure { error ->
            _uiState.update { it.copy(errorMessage = error.message ?: "Cannot delete last remaining clip") }
        }
    }

    fun previewTrimClip(clipId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) {
        val store = historyStore ?: return
        trimVideoClip(
            project = store.currentProject,
            clipId = clipId,
            newTrimStartMs = newTrimStartMs,
            newTrimEndMs = newTrimEndMs,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun commitTrimClip() {
        val store = historyStore ?: return
        val previewed = store.currentProject
        store.commit(previewed)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(previewed, busyLabel = "Updating clip trim...")
    }

    fun moveMainClip(fromIndex: Int, toIndex: Int) {
        val store = historyStore ?: return
        reorderClips.reorder(
            project = store.currentProject,
            fromIndex = fromIndex,
            toIndex = toIndex,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated, busyLabel = "Reordering clip...")
        }
    }

    // endregion

    // region Canvas & Filter Sub-Panels

    fun updateAspectRatio(aspectRatio: AspectRatio) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            aspectRatio = aspectRatio,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated, busyLabel = "Applying canvas crop...")
    }

    fun updateCropMode(cropMode: CropMode) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            cropMode = cropMode,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated, busyLabel = "Updating crop framing...")
    }

    fun selectLutFilter(filter: LutFilter) {
        val store = historyStore ?: return
        val targetId = _uiState.value.selectedClip?.id ?: return
        val updated = updateClipInProject(store.currentProject, targetId) { clip ->
            clip.copy(
                lutFilter = filter,
                lutIntensity = if (filter == LutFilter.NONE) 0f else clip.lutIntensity.coerceAtLeast(0.75f)
            )
        }
        commitAndSync(updated, busyLabel = "Applying filter...")
    }

    fun previewLutIntensity(intensity: Float) {
        val store = historyStore ?: return
        val targetId = _uiState.value.selectedClip?.id ?: return
        val clamped = intensity.coerceIn(0f, 1f)
        val previewed = updateClipInProject(store.currentProject, targetId) { clip ->
            clip.copy(lutIntensity = clamped)
        }
        previewAndSync(previewed)
    }

    fun commitLutIntensity() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = "Applying filter...")
    }

    // endregion

    // region Speed Curve & Quick Presets

    fun previewSpeedCurve(curve: List<SpeedPoint>) {
        val store = historyStore ?: return
        val targetId = _uiState.value.selectedClip?.id ?: return
        val previewed = updateClipInProject(store.currentProject, targetId) { clip ->
            clip.copy(speedCurve = curve)
        }.let { proj ->
            proj.copy(clips = evaluateSpeedCurve.recalculateTimelineOffsets(proj.clips))
        }
        previewAndSync(previewed)
    }

    fun commitSpeedCurve(curve: List<SpeedPoint>) {
        val store = historyStore ?: return
        val targetId = _uiState.value.selectedClip?.id ?: return
        val updated = updateClipInProject(store.currentProject, targetId) { clip ->
            clip.copy(speedCurve = curve)
        }.let { proj ->
            proj.copy(clips = evaluateSpeedCurve.recalculateTimelineOffsets(proj.clips))
        }
        commitAndSync(updated, busyLabel = "Updating speed curve...")
    }

    fun applyQuickSpeed(multiplier: Float) {
        commitSpeedCurve(SpeedPoint.defaultCurve(multiplier))
    }

    // endregion

    // region Multiple Video Overlays (Separate Audio, Settings & Filters)

    fun openOverlayPickerModal() {
        refreshDeviceLibraryAccess()
        _uiState.update { it.copy(showOverlayPickerModal = true) }
    }

    fun dismissOverlayPickerModal() {
        _uiState.update { it.copy(showOverlayPickerModal = false) }
    }

    fun addVideoOverlayFromMedia(item: LocalMediaItem) {
        val store = historyStore ?: return
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(store.currentProject).coerceAtLeast(2_000L)
        val startMs = playbackState.value.positionMs.coerceIn(0L, (totalMs - VideoOverlay.MIN_DURATION_MS).coerceAtLeast(0L))
        val sourceDur = item.durationMs.coerceAtLeast(VideoOverlay.MIN_DURATION_MS)
        val count = store.currentProject.videoOverlays.size + 1
        val offsetShift = ((count - 1) % 4) * 0.06f

        val overlay = VideoOverlay(
            id = nextId("overlay"),
            sourceUri = item.uri,
            title = "Overlay $count",
            sourceDurationMs = sourceDur,
            trimStartMs = 0L,
            trimEndMs = sourceDur,
            timelineStartMs = startMs,
            offsetXNorm = (0.5f + offsetShift - 0.08f).coerceIn(0.2f, 0.8f),
            offsetYNorm = (0.5f + offsetShift - 0.08f).coerceIn(0.2f, 0.8f),
            scale = 0.45f,
            volume = 0.85f
        )

        val updated = updateVideoOverlay.addOverlay(
            project = store.currentProject,
            overlay = overlay,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                showOverlayPickerModal = false,
                selectedOverlayId = overlay.id,
                keyframeTargetType = KeyframeTargetType.VIDEO_OVERLAY,
                activeTool = EditorTool.Overlay()
            )
        }
        commitAndSync(updated, busyLabel = "Loading video overlay...")
    }

    fun addBundledDemoVideoOverlay() {
        val demoItem = LocalMediaItem(
            id = "bundled_demo_overlay",
            uri = "files/demo/lighthouse_sample.mp4",
            type = MediaType.VIDEO,
            durationMs = 15_000L,
            width = 1080,
            height = 1920,
            dateAddedEpochSec = 0L,
            albumId = "bundled",
            albumName = "Bundled"
        )
        addVideoOverlayFromMedia(demoItem)
    }

    fun previewOverlayTransform(
        overlayId: String,
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float
    ) {
        val store = historyStore ?: return
        val overlay = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        val clampedX = offsetXNorm.coerceIn(0.05f, 0.95f)
        val clampedY = offsetYNorm.coerceIn(0.05f, 0.95f)
        val clampedScale = scale.coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)

        val timeOffsetMs = (playbackState.value.positionMs - overlay.timelineStartMs)
            .coerceIn(0L, overlay.trimmedDurationMs)
        val shouldSyncKeyframe = _uiState.value.activeTool is EditorTool.Keyframe ||
            evaluateKeyframes.findNearestKeyframe(overlay.keyframes, timeOffsetMs) != null

        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ) { target ->
            val updatedKeyframes = if (shouldSyncKeyframe) {
                val base = target.baseTransform()
                val eval = evaluateKeyframes.evaluate(target.keyframes, timeOffsetMs, base)
                evaluateKeyframes.upsertKeyframe(
                    keyframes = target.keyframes,
                    timeOffsetMs = timeOffsetMs,
                    transform = eval.copy(
                        offsetXNorm = clampedX,
                        offsetYNorm = clampedY,
                        scale = clampedScale,
                        rotationDeg = rotationDeg
                    ),
                    easing = _uiState.value.selectedKeyframeEasing,
                    id = nextId("kf")
                )
            } else {
                target.keyframes
            }
            target.copy(
                offsetXNorm = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.offsetXNorm else clampedX,
                offsetYNorm = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.offsetYNorm else clampedY,
                scale = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.scale else clampedScale,
                rotationDeg = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.rotationDeg else rotationDeg,
                keyframes = updatedKeyframes
            )
        }.onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun commitOverlayTransform() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun previewSelectedOverlayProperties(transform: (VideoOverlay) -> VideoOverlay) {
        val store = historyStore ?: return
        val overlayId = _uiState.value.selectedOverlayId ?: return
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs(),
            transform = transform
        ).onSuccess { previewed ->
            previewAndSync(previewed)
        }
    }

    fun commitSelectedOverlayProperties(
        busyLabel: String? = null,
        transform: (VideoOverlay) -> VideoOverlay
    ) {
        val store = historyStore ?: return
        val overlayId = _uiState.value.selectedOverlayId ?: return
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs(),
            transform = transform
        ).onSuccess { updated ->
            commitAndSync(updated, busyLabel = busyLabel)
        }
    }

    fun commitOverlaySliderChange(busyLabel: String? = null) {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = busyLabel)
    }

    fun selectOverlayLutFilter(overlayId: String, filter: LutFilter) {
        val store = historyStore ?: return
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ) { ov ->
            ov.copy(
                lutFilter = filter,
                lutIntensity = if (filter == LutFilter.NONE) 0f else ov.lutIntensity.coerceAtLeast(0.75f)
            )
        }.onSuccess { updated ->
            commitAndSync(updated, busyLabel = "Applying overlay filter...")
        }
    }

    fun previewOverlayTrim(overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) {
        val store = historyStore ?: return
        updateVideoOverlay.trimOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            newTrimStartMs = newTrimStartMs,
            newTrimEndMs = newTrimEndMs,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun commitOverlayTrim() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = "Reloading video overlays...")
    }

    fun previewMoveVideoOverlay(overlayId: String, newTimelineStartMs: Long, laneDirection: Int = 0) {
        val store = historyStore ?: return
        val project = store.currentProject
        val clampedStart = newTimelineStartMs.coerceAtLeast(0L)
        val withHorizontalMove = project.videoOverlays.map { ov ->
            if (ov.id == overlayId) ov.copy(timelineStartMs = clampedStart) else ov
        }
        val movedList = if (laneDirection != 0) {
            shiftItemLane(
                items = withHorizontalMove,
                targetId = overlayId,
                direction = laneDirection,
                idOf = { it.id },
                laneOf = { it.trackLane },
                rangeOf = { it.timelineStartMs to it.timelineEndMs },
                withLane = { ov, lane, visualIndex, totalLanes ->
                    ov.copy(
                        trackLane = lane,
                        zIndex = (totalLanes - visualIndex).coerceAtLeast(0)
                    )
                }
            )
        } else {
            withHorizontalMove
        }
        val previewed = project.copy(videoOverlays = movedList, updatedAtEpochMs = nowEpochMs())
        store.preview(previewed)
        syncSnapshotFromStore()
    }

    fun commitMoveVideoOverlay() {
        val store = historyStore ?: return
        val current = store.currentProject
        val compacted = current.copy(
            videoOverlays = compactTrackLanes(
                items = current.videoOverlays,
                laneOf = { it.trackLane },
                withLane = { ov, lane -> ov.copy(trackLane = lane) }
            )
        )
        store.commit(compacted)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(compacted, busyLabel = null)
    }

    fun duplicateVideoOverlay(overlayId: String) {
        val store = historyStore ?: return
        val copyId = nextId("overlay")
        updateVideoOverlay.duplicateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            newOverlayId = copyId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            _uiState.update { it.copy(selectedOverlayId = copyId) }
            commitAndSync(updated, busyLabel = "Duplicating video overlay...")
        }
    }

    fun deleteVideoOverlay(overlayId: String) {
        val store = historyStore ?: return
        updateVideoOverlay.deleteOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            if (_uiState.value.selectedOverlayId == overlayId) {
                _uiState.update { it.copy(selectedOverlayId = updated.videoOverlays.firstOrNull()?.id) }
            }
            commitAndSync(updated, busyLabel = "Removing video overlay...")
        }
    }

    fun bringOverlayToFront(overlayId: String) {
        val store = historyStore ?: return
        updateVideoOverlay.bringToFront(store.currentProject, overlayId, nowEpochMs())
            .onSuccess { commitAndSync(it) }
    }

    fun sendOverlayToBack(overlayId: String) {
        val store = historyStore ?: return
        updateVideoOverlay.sendToBack(store.currentProject, overlayId, nowEpochMs())
            .onSuccess { commitAndSync(it) }
    }

    // endregion

    // region Text Overlay Layer Operations

    fun addDefaultTextLayer() {
        val store = historyStore ?: return
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(store.currentProject).coerceAtLeast(2_000L)
        val startMs = playbackState.value.positionMs.coerceIn(0L, (totalMs - TextLayer.MIN_DURATION_MS).coerceAtLeast(0L))
        val endMs = (startMs + 4_000L).coerceAtMost(totalMs).coerceAtLeast(startMs + TextLayer.MIN_DURATION_MS)
        val newLayer = TextLayer(
            id = nextId("text"),
            text = "Title",
            startMs = startMs,
            endMs = endMs
        )
        val updated = updateTextLayer.addTextLayer(
            project = store.currentProject,
            layer = newLayer,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
        _uiState.update {
            it.copy(
                selectedTextLayerId = newLayer.id,
                editingTextLayerId = newLayer.id,
                keyframeTargetType = KeyframeTargetType.TEXT
            )
        }
    }

    fun openTextContentEditor(layerId: String) {
        _uiState.update {
            it.copy(
                selectedTextLayerId = layerId,
                editingTextLayerId = layerId,
                keyframeTargetType = KeyframeTargetType.TEXT
            )
        }
    }

    fun dismissTextContentEditor() {
        _uiState.update { it.copy(editingTextLayerId = null) }
    }

    fun commitTextContent(layerId: String, newText: String) {
        val trimmed = newText.ifBlank { "Text" }
        _uiState.update { it.copy(editingTextLayerId = null) }
        commitSelectedTextTransform(layerId) { it.copy(text = trimmed) }
    }

    fun previewTextTransform(
        layerId: String,
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float
    ) {
        val store = historyStore ?: return
        val layer = store.currentProject.textLayers.firstOrNull { it.id == layerId } ?: return
        val clampedX = offsetXNorm.coerceIn(0.05f, 0.95f)
        val clampedY = offsetYNorm.coerceIn(0.05f, 0.95f)
        val clampedScale = scale.coerceIn(0.35f, 4.5f)
        val timeOffsetMs = (playbackState.value.positionMs - layer.startMs).coerceIn(0L, layer.durationMs)
        val shouldSyncKeyframe = _uiState.value.activeTool is EditorTool.Keyframe ||
            evaluateKeyframes.findNearestKeyframe(layer.keyframes, timeOffsetMs) != null

        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ) { target ->
            val updatedKeyframes = if (shouldSyncKeyframe) {
                val eval = evaluateKeyframes.evaluate(target.keyframes, timeOffsetMs, target.baseTransform())
                evaluateKeyframes.upsertKeyframe(
                    keyframes = target.keyframes,
                    timeOffsetMs = timeOffsetMs,
                    transform = eval.copy(
                        offsetXNorm = clampedX,
                        offsetYNorm = clampedY,
                        scale = clampedScale,
                        rotationDeg = rotationDeg
                    ),
                    easing = _uiState.value.selectedKeyframeEasing,
                    id = nextId("kf")
                )
            } else {
                target.keyframes
            }
            target.copy(
                offsetXNorm = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.offsetXNorm else clampedX,
                offsetYNorm = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.offsetYNorm else clampedY,
                scale = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.scale else clampedScale,
                rotationDeg = if (shouldSyncKeyframe && target.keyframes.isNotEmpty()) target.rotationDeg else rotationDeg,
                keyframes = updatedKeyframes
            )
        }.onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun commitTextTransform() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun previewTextTiming(layerId: String, newStartMs: Long?, newEndMs: Long?) {
        val store = historyStore ?: return
        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ) { layer ->
            val start = (newStartMs ?: layer.startMs).coerceIn(0L, (newEndMs ?: layer.endMs) - TextLayer.MIN_DURATION_MS)
            val end = (newEndMs ?: layer.endMs).coerceAtLeast(start + TextLayer.MIN_DURATION_MS)
            layer.copy(startMs = start, endMs = end)
        }.onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun previewMoveTextLayer(layerId: String, newStartMs: Long, laneDirection: Int = 0) {
        val store = historyStore ?: return
        val project = store.currentProject
        val clampedStart = newStartMs.coerceAtLeast(0L)
        val withHorizontalMove = project.textLayers.map { layer ->
            if (layer.id == layerId) {
                val dur = layer.durationMs
                layer.copy(startMs = clampedStart, endMs = clampedStart + dur)
            } else {
                layer
            }
        }
        val movedList = if (laneDirection != 0) {
            shiftItemLane(
                items = withHorizontalMove,
                targetId = layerId,
                direction = laneDirection,
                idOf = { it.id },
                laneOf = { it.trackLane },
                rangeOf = { it.startMs to it.endMs },
                withLane = { layer, lane, _, _ ->
                    layer.copy(trackLane = lane)
                }
            )
        } else {
            withHorizontalMove
        }
        val previewed = project.copy(textLayers = movedList, updatedAtEpochMs = nowEpochMs())
        store.preview(previewed)
        syncSnapshotFromStore()
    }

    fun commitMoveTextLayer() {
        val store = historyStore ?: return
        val current = store.currentProject
        val compacted = current.copy(
            textLayers = compactTrackLanes(
                items = current.textLayers,
                laneOf = { it.trackLane },
                withLane = { layer, lane -> layer.copy(trackLane = lane) }
            )
        )
        store.commit(compacted)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(compacted, busyLabel = null)
    }

    fun previewSelectedTextProperties(transform: (TextLayer) -> TextLayer) {
        val store = historyStore ?: return
        val layerId = _uiState.value.selectedTextLayerId ?: return
        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs(),
            transform = transform
        ).onSuccess { previewed ->
            store.preview(previewed)
            syncSnapshotFromStore()
        }
    }

    fun commitSelectedTextProperties(transform: (TextLayer) -> TextLayer) {
        val layerId = _uiState.value.selectedTextLayerId ?: return
        commitSelectedTextTransform(layerId, transform)
    }

    fun applyTextStylePreset(preset: TextStylePreset) {
        commitSelectedTextProperties { layer ->
            layer.copy(
                fontId = preset.fontId,
                textColorArgb = preset.textColorArgb,
                borderColorArgb = preset.borderColorArgb,
                hasShadow = preset.hasShadow
            )
        }
    }

    fun duplicateTextLayer(layerId: String) {
        val store = historyStore ?: return
        val copyId = nextId("text")
        updateTextLayer.duplicateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            newLayerId = copyId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated)
            _uiState.update { it.copy(selectedTextLayerId = copyId) }
        }
    }

    fun deleteTextLayer(layerId: String) {
        val store = historyStore ?: return
        updateTextLayer.deleteTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated)
            if (_uiState.value.selectedTextLayerId == layerId) {
                _uiState.update { it.copy(selectedTextLayerId = updated.textLayers.firstOrNull()?.id) }
            }
        }
    }

    private fun commitSelectedTextTransform(layerId: String, transform: (TextLayer) -> TextLayer) {
        val store = historyStore ?: return
        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs(),
            transform = transform
        ).onSuccess { updated ->
            commitAndSync(updated)
        }
    }

    // endregion

    // region Multiple Audio Files & Per-Track Editing

    fun addBundledAudio(item: BundledAudioItem) {
        val store = historyStore ?: return
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(store.currentProject).coerceAtLeast(1_000L)
        val startMs = if (item.isSfx) {
            playbackState.value.positionMs.coerceIn(0L, totalMs)
        } else {
            0L
        }
        val endMs = if (item.isSfx) {
            startMs + item.defaultDurationMs
        } else {
            totalMs.coerceAtMost(item.defaultDurationMs).coerceAtLeast(500L)
        }

        val clip = AudioClip(
            id = nextId("audio"),
            assetPath = item.assetPath,
            title = item.title,
            category = item.category,
            startMs = startMs,
            endMs = endMs,
            sourceDurationMs = item.defaultDurationMs,
            sourceStartMs = 0L,
            volume = 0.8f,
            isMuted = false,
            fadeInMs = if (item.isSfx) 0L else 500L,
            fadeOutMs = if (item.isSfx) 0L else 800L,
            isSfx = item.isSfx
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + clip,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update { it.copy(selectedAudioClipId = clip.id) }
        commitAndSync(updated, busyLabel = "Loading audio asset...")
    }

    fun addDeviceAudioItem(item: LocalAudioItem) {
        val store = historyStore ?: return
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(store.currentProject).coerceAtLeast(1_000L)
        val startMs = playbackState.value.positionMs.coerceIn(0L, (totalMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L))
        val sourceDur = item.durationMs.coerceAtLeast(AudioClip.MIN_DURATION_MS)
        val defaultSpan = minOf(sourceDur, (totalMs - startMs).coerceAtLeast(AudioClip.MIN_DURATION_MS))
        val endMs = (startMs + defaultSpan).coerceAtLeast(startMs + AudioClip.MIN_DURATION_MS)

        val clip = AudioClip(
            id = nextId("audio"),
            assetPath = item.uri,
            title = item.title,
            category = AudioCategory.DEVICE,
            startMs = startMs,
            endMs = endMs,
            sourceDurationMs = sourceDur,
            sourceStartMs = 0L,
            volume = 0.85f,
            isMuted = false,
            fadeInMs = 300L,
            fadeOutMs = 500L,
            isSfx = false
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + clip,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update { it.copy(selectedAudioClipId = clip.id) }
        commitAndSync(updated, busyLabel = "Importing audio file...")
    }

    fun previewAudioVolume(audioId: String, volume: Float) {
        previewAudioProperties(audioId) { it.copy(volume = volume.coerceIn(0f, 1f)) }
    }

    fun previewAudioProperties(audioId: String, transform: (AudioClip) -> AudioClip) {
        val store = historyStore ?: return
        val previewed = updateAudioInProject(store.currentProject, audioId, transform)
        previewAndSync(previewed)
    }

    fun commitAudioProperties(audioId: String, transform: (AudioClip) -> AudioClip) {
        val store = historyStore ?: return
        val updated = updateAudioInProject(store.currentProject, audioId, transform)
        commitAndSync(updated)
    }

    fun commitAudioClipChange() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun toggleAudioFade(audioId: String) {
        val store = historyStore ?: return
        val updated = updateAudioInProject(store.currentProject, audioId) { clip ->
            val enableFade = clip.fadeInMs == 0L && clip.fadeOutMs == 0L
            clip.copy(
                fadeInMs = if (enableFade) 500L else 0L,
                fadeOutMs = if (enableFade) 800L else 0L
            )
        }
        commitAndSync(updated)
    }

    fun toggleAudioMute(audioId: String) {
        val store = historyStore ?: return
        val updated = updateAudioInProject(store.currentProject, audioId) { clip ->
            clip.copy(isMuted = !clip.isMuted)
        }
        commitAndSync(updated)
    }

    fun duplicateAudioClip(audioId: String) {
        val store = historyStore ?: return
        val original = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        val copy = original.copy(
            id = nextId("audio"),
            title = "${original.title} Copy"
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + copy,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update { it.copy(selectedAudioClipId = copy.id) }
        commitAndSync(updated, busyLabel = "Duplicating audio track...")
    }

    fun previewAudioTrim(audioId: String, newStartMs: Long?, newEndMs: Long?) {
        val store = historyStore ?: return
        val previewed = updateAudioInProject(store.currentProject, audioId) { clip ->
            val targetStart = (newStartMs ?: clip.startMs).coerceIn(0L, (newEndMs ?: clip.endMs) - AudioClip.MIN_DURATION_MS)
            val deltaStart = targetStart - clip.startMs
            val nextSourceStart = (clip.sourceStartMs + deltaStart).coerceIn(0L, (clip.sourceDurationMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L))
            val maxEnd = targetStart + (clip.sourceDurationMs - nextSourceStart).coerceAtLeast(AudioClip.MIN_DURATION_MS)
            val targetEnd = (newEndMs ?: clip.endMs).coerceIn(targetStart + AudioClip.MIN_DURATION_MS, maxEnd)
            clip.copy(
                startMs = targetStart,
                endMs = targetEnd,
                sourceStartMs = if (newStartMs != null) nextSourceStart else clip.sourceStartMs
            )
        }
        store.preview(previewed)
        syncSnapshotFromStore()
    }

    fun previewMoveAudioClip(audioId: String, newStartMs: Long, laneDirection: Int = 0) {
        val store = historyStore ?: return
        val project = store.currentProject
        val clampedStart = newStartMs.coerceAtLeast(0L)
        val withHorizontalMove = project.audioClips.map { audio ->
            if (audio.id == audioId) {
                val dur = audio.durationMs
                audio.copy(startMs = clampedStart, endMs = clampedStart + dur)
            } else {
                audio
            }
        }
        val movedList = if (laneDirection != 0) {
            shiftItemLane(
                items = withHorizontalMove,
                targetId = audioId,
                direction = laneDirection,
                idOf = { it.id },
                laneOf = { it.trackLane },
                rangeOf = { it.startMs to it.endMs },
                withLane = { audio, lane, _, _ ->
                    audio.copy(trackLane = lane)
                }
            )
        } else {
            withHorizontalMove
        }
        val previewed = project.copy(audioClips = movedList, updatedAtEpochMs = nowEpochMs())
        store.preview(previewed)
        syncSnapshotFromStore()
    }

    fun commitMoveAudioClip() {
        val store = historyStore ?: return
        val current = store.currentProject
        val compacted = current.copy(
            audioClips = compactTrackLanes(
                items = current.audioClips,
                laneOf = { it.trackLane },
                withLane = { audio, lane -> audio.copy(trackLane = lane) }
            )
        )
        store.commit(compacted)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(compacted, busyLabel = null)
    }

    fun deleteAudioClip(audioId: String) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips.filterNot { it.id == audioId },
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated, busyLabel = "Updating audio tracks...")
    }

    // endregion

    // region Keyframe Animation System

    fun selectKeyframeTarget(targetType: KeyframeTargetType) {
        _uiState.update { it.copy(keyframeTargetType = targetType) }
    }

    fun setKeyframeEasing(easing: KeyframeEasing) {
        _uiState.update { it.copy(selectedKeyframeEasing = easing) }
    }

    fun toggleOrUpsertKeyframeAtPlayhead() {
        val store = historyStore ?: return
        val state = _uiState.value
        val playheadMs = playbackState.value.positionMs

        when (state.keyframeTargetType) {
            KeyframeTargetType.TEXT -> {
                val layer = state.selectedTextLayer ?: return
                val offsetMs = (playheadMs - layer.startMs).coerceIn(0L, layer.durationMs)
                val existing = evaluateKeyframes.findNearestKeyframe(layer.keyframes, offsetMs)
                val nextKeyframes = if (existing != null) {
                    evaluateKeyframes.removeKeyframeAt(layer.keyframes, offsetMs)
                } else {
                    val eval = evaluateKeyframes.evaluate(layer.keyframes, offsetMs, layer.baseTransform())
                    evaluateKeyframes.upsertKeyframe(
                        keyframes = layer.keyframes,
                        timeOffsetMs = offsetMs,
                        transform = eval,
                        easing = state.selectedKeyframeEasing,
                        id = nextId("kf")
                    )
                }
                commitSelectedTextTransform(layer.id) { it.copy(keyframes = nextKeyframes) }
            }
            KeyframeTargetType.VIDEO_OVERLAY -> {
                val overlay = state.selectedOverlay ?: return
                val offsetMs = (playheadMs - overlay.timelineStartMs).coerceIn(0L, overlay.trimmedDurationMs)
                val existing = evaluateKeyframes.findNearestKeyframe(overlay.keyframes, offsetMs)
                val nextKeyframes = if (existing != null) {
                    evaluateKeyframes.removeKeyframeAt(overlay.keyframes, offsetMs)
                } else {
                    val eval = evaluateKeyframes.evaluate(overlay.keyframes, offsetMs, overlay.baseTransform())
                    evaluateKeyframes.upsertKeyframe(
                        keyframes = overlay.keyframes,
                        timeOffsetMs = offsetMs,
                        transform = eval,
                        easing = state.selectedKeyframeEasing,
                        id = nextId("kf")
                    )
                }
                commitSelectedOverlayProperties { it.copy(keyframes = nextKeyframes) }
            }
            KeyframeTargetType.MAIN_CLIP -> {
                val clip = state.selectedClip ?: return
                val clipEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val offsetMs = (playheadMs - clip.timelineStartMs).coerceIn(0L, clipEffDur)
                val existing = evaluateKeyframes.findNearestKeyframe(clip.keyframes, offsetMs)
                val nextKeyframes = if (existing != null) {
                    evaluateKeyframes.removeKeyframeAt(clip.keyframes, offsetMs)
                } else {
                    val eval = evaluateKeyframes.evaluate(clip.keyframes, offsetMs, clip.baseTransform())
                    evaluateKeyframes.upsertKeyframe(
                        keyframes = clip.keyframes,
                        timeOffsetMs = offsetMs,
                        transform = eval,
                        easing = state.selectedKeyframeEasing,
                        id = nextId("kf")
                    )
                }
                val updated = updateClipInProject(store.currentProject, clip.id) {
                    it.copy(keyframes = nextKeyframes)
                }
                commitAndSync(updated)
            }
        }
    }

    fun updateKeyframePropertyAtPlayhead(transform: (EvaluatedTransform) -> EvaluatedTransform) {
        val store = historyStore ?: return
        val state = _uiState.value
        val playheadMs = playbackState.value.positionMs

        when (state.keyframeTargetType) {
            KeyframeTargetType.TEXT -> {
                val layer = state.selectedTextLayer ?: return
                val offsetMs = (playheadMs - layer.startMs).coerceIn(0L, layer.durationMs)
                val currentEval = evaluateKeyframes.evaluate(layer.keyframes, offsetMs, layer.baseTransform())
                val nextEval = transform(currentEval)
                val nextKfs = evaluateKeyframes.upsertKeyframe(
                    keyframes = layer.keyframes,
                    timeOffsetMs = offsetMs,
                    transform = nextEval,
                    easing = state.selectedKeyframeEasing,
                    id = nextId("kf")
                )
                commitSelectedTextTransform(layer.id) { it.copy(keyframes = nextKfs) }
            }
            KeyframeTargetType.VIDEO_OVERLAY -> {
                val overlay = state.selectedOverlay ?: return
                val offsetMs = (playheadMs - overlay.timelineStartMs).coerceIn(0L, overlay.trimmedDurationMs)
                val currentEval = evaluateKeyframes.evaluate(overlay.keyframes, offsetMs, overlay.baseTransform())
                val nextEval = transform(currentEval)
                val nextKfs = evaluateKeyframes.upsertKeyframe(
                    keyframes = overlay.keyframes,
                    timeOffsetMs = offsetMs,
                    transform = nextEval,
                    easing = state.selectedKeyframeEasing,
                    id = nextId("kf")
                )
                commitSelectedOverlayProperties { it.copy(keyframes = nextKfs) }
            }
            KeyframeTargetType.MAIN_CLIP -> {
                val clip = state.selectedClip ?: return
                val clipEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val offsetMs = (playheadMs - clip.timelineStartMs).coerceIn(0L, clipEffDur)
                val currentEval = evaluateKeyframes.evaluate(clip.keyframes, offsetMs, clip.baseTransform())
                val nextEval = transform(currentEval)
                val nextKfs = evaluateKeyframes.upsertKeyframe(
                    keyframes = clip.keyframes,
                    timeOffsetMs = offsetMs,
                    transform = nextEval,
                    easing = state.selectedKeyframeEasing,
                    id = nextId("kf")
                )
                val updated = updateClipInProject(store.currentProject, clip.id) {
                    it.copy(keyframes = nextKfs)
                }
                commitAndSync(updated)
            }
        }
    }

    fun jumpToPreviousKeyframe() {
        val state = _uiState.value
        val playheadMs = playbackState.value.positionMs
        val targetTimelineMs = when (state.keyframeTargetType) {
            KeyframeTargetType.TEXT -> {
                val layer = state.selectedTextLayer ?: return
                val rel = (playheadMs - layer.startMs).coerceIn(0L, layer.durationMs)
                evaluateKeyframes.previousKeyframeTimeMs(layer.keyframes, rel)?.let { layer.startMs + it }
            }
            KeyframeTargetType.VIDEO_OVERLAY -> {
                val ov = state.selectedOverlay ?: return
                val rel = (playheadMs - ov.timelineStartMs).coerceIn(0L, ov.trimmedDurationMs)
                evaluateKeyframes.previousKeyframeTimeMs(ov.keyframes, rel)?.let { ov.timelineStartMs + it }
            }
            KeyframeTargetType.MAIN_CLIP -> {
                val clip = state.selectedClip ?: return
                val dur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val rel = (playheadMs - clip.timelineStartMs).coerceIn(0L, dur)
                evaluateKeyframes.previousKeyframeTimeMs(clip.keyframes, rel)?.let { clip.timelineStartMs + it }
            }
        }
        if (targetTimelineMs != null) {
            seekTo(targetTimelineMs)
        }
    }

    fun jumpToNextKeyframe() {
        val state = _uiState.value
        val playheadMs = playbackState.value.positionMs
        val targetTimelineMs = when (state.keyframeTargetType) {
            KeyframeTargetType.TEXT -> {
                val layer = state.selectedTextLayer ?: return
                val rel = (playheadMs - layer.startMs).coerceIn(0L, layer.durationMs)
                evaluateKeyframes.nextKeyframeTimeMs(layer.keyframes, rel)?.let { layer.startMs + it }
            }
            KeyframeTargetType.VIDEO_OVERLAY -> {
                val ov = state.selectedOverlay ?: return
                val rel = (playheadMs - ov.timelineStartMs).coerceIn(0L, ov.trimmedDurationMs)
                evaluateKeyframes.nextKeyframeTimeMs(ov.keyframes, rel)?.let { ov.timelineStartMs + it }
            }
            KeyframeTargetType.MAIN_CLIP -> {
                val clip = state.selectedClip ?: return
                val dur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val rel = (playheadMs - clip.timelineStartMs).coerceIn(0L, dur)
                evaluateKeyframes.nextKeyframeTimeMs(clip.keyframes, rel)?.let { clip.timelineStartMs + it }
            }
        }
        if (targetTimelineMs != null) {
            seekTo(targetTimelineMs)
        }
    }

    fun applyKeyframePreset(preset: KeyframeAnimationPreset) {
        val store = historyStore ?: return
        val state = _uiState.value
        when (state.keyframeTargetType) {
            KeyframeTargetType.TEXT -> {
                val layer = state.selectedTextLayer ?: return
                val kfs = evaluateKeyframes.buildPresetKeyframes(
                    preset = preset,
                    durationMs = layer.durationMs,
                    base = layer.baseTransform(),
                    idPrefix = nextId("kf")
                )
                commitSelectedTextTransform(layer.id) { it.copy(keyframes = kfs) }
            }
            KeyframeTargetType.VIDEO_OVERLAY -> {
                val ov = state.selectedOverlay ?: return
                val kfs = evaluateKeyframes.buildPresetKeyframes(
                    preset = preset,
                    durationMs = ov.trimmedDurationMs,
                    base = ov.baseTransform(),
                    idPrefix = nextId("kf")
                )
                commitSelectedOverlayProperties { it.copy(keyframes = kfs) }
            }
            KeyframeTargetType.MAIN_CLIP -> {
                val clip = state.selectedClip ?: return
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val kfs = evaluateKeyframes.buildPresetKeyframes(
                    preset = preset,
                    durationMs = effDur,
                    base = clip.baseTransform(),
                    idPrefix = nextId("kf")
                )
                val updated = updateClipInProject(store.currentProject, clip.id) {
                    it.copy(keyframes = kfs)
                }
                commitAndSync(updated)
            }
        }
    }

    // endregion

    // region Export Pipeline

    fun openExportSheet() {
        if (_uiState.value.isBlockingBusy) return
        pausePlayback()
        _uiState.update {
            it.copy(
                showExportSheet = true,
                exportProgress = ExportProgress.Idle
            )
        }
    }

    fun dismissExportSheet() {
        if (_uiState.value.exportProgress is ExportProgress.Rendering ||
            _uiState.value.exportProgress is ExportProgress.Preparing
        ) {
            cancelExport()
        }
        _uiState.update {
            it.copy(
                showExportSheet = false,
                exportProgress = ExportProgress.Idle
            )
        }
    }

    fun selectExportResolution(resolution: ExportResolution) {
        _uiState.update { it.copy(exportResolution = resolution) }
    }

    fun selectExportFps(fps: ExportFps) {
        _uiState.update { it.copy(exportFps = fps) }
    }

    fun startExport() {
        val project = historyStore?.currentProject ?: return
        flushSave(project, markConfirmed = true)
        exportJob?.cancel()

        val state = _uiState.value
        val safeTitle = project.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "VideoExport" }
        val config = ExportConfig(
            resolution = state.exportResolution,
            fps = state.exportFps,
            outputFileName = "${safeTitle}_${nowEpochMs()}"
        )

        exportJob = viewModelScope.launch {
            videoExporter.exportProject(project, config)
                .catch { error ->
                    _uiState.update {
                        it.copy(exportProgress = ExportProgress.Failed(error.message ?: "Export failed", error))
                    }
                }
                .collect { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        videoExporter.cancelExport()
        _uiState.update { it.copy(exportProgress = ExportProgress.Cancelled) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    // endregion

    override fun onCleared() {
        autoSaveJob?.cancel()
        playerSyncJob?.cancel()
        exportJob?.cancel()
        deviceMediaJob?.cancel()
        deviceAudioJob?.cancel()
        videoExporter.cancelExport()
        videoPlayer.release()
        super.onCleared()
    }

    private suspend fun runBusyTask(message: String, block: suspend () -> Unit) {
        val entry = (++busyTokenSeq) to message
        busyEntries.addLast(entry)
        _uiState.update { it.copy(busyMessage = message) }
        try {
            block()
        } finally {
            busyEntries.remove(entry)
            _uiState.update { it.copy(busyMessage = busyEntries.lastOrNull()?.second) }
        }
    }

    private fun previewAndSync(previewProject: VideoProject) {
        val store = historyStore ?: return
        store.preview(previewProject)
        syncSnapshotFromStore()
        playerSyncJob?.cancel()
        playerSyncJob = viewModelScope.launch {
            videoPlayer.updateLiveParameters(previewProject)
        }
    }

    private fun commitAndSync(newProject: VideoProject, busyLabel: String? = null) {
        val store = historyStore ?: return
        store.commit(newProject)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(newProject, busyLabel = busyLabel)
    }

    private fun syncPlayerAndScheduleSave(project: VideoProject, busyLabel: String?) {
        _uiState.update { it.copy(hasUnconfirmedChanges = true) }
        playerSyncJob?.cancel()
        playerSyncJob = viewModelScope.launch {
            if (busyLabel != null) {
                runBusyTask(busyLabel) {
                    videoPlayer.updateLiveParameters(project)
                }
            } else {
                videoPlayer.updateLiveParameters(project)
            }
        }
        scheduleDebouncedSave(project)
    }

    private fun scheduleDebouncedSave(project: VideoProject) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MS)
            runCatching { projectRepository.saveProject(project) }
        }
    }

    private fun flushSave(project: VideoProject, markConfirmed: Boolean, showBusy: Boolean = false) {
        autoSaveJob?.cancel()
        if (markConfirmed) {
            historyStore?.markSaved()
            _uiState.update { it.copy(hasUnconfirmedChanges = false) }
        }
        viewModelScope.launch {
            val saveAction: suspend () -> Unit = {
                runCatching { projectRepository.saveProject(project) }
                    .onFailure { error ->
                        _uiState.update { it.copy(errorMessage = error.message ?: "Failed to save project") }
                    }
            }
            if (showBusy) {
                runBusyTask("Saving project...") { saveAction() }
            } else {
                saveAction()
            }
        }
    }

    private fun updateClipInProject(
        project: VideoProject,
        clipId: String,
        transform: (VideoClip) -> VideoClip
    ): VideoProject = project.copy(
        clips = project.clips.map { clip -> if (clip.id == clipId) transform(clip) else clip },
        updatedAtEpochMs = nowEpochMs()
    )

    private fun updateAudioInProject(
        project: VideoProject,
        audioId: String,
        transform: (AudioClip) -> AudioClip
    ): VideoProject = project.copy(
        audioClips = project.audioClips.map { audio -> if (audio.id == audioId) transform(audio) else audio },
        updatedAtEpochMs = nowEpochMs()
    )

    private fun nextId(prefix: String): String {
        idSequence += 1L
        return "${prefix}_${nowEpochMs()}_$idSequence"
    }

    private fun <T> shiftItemLane(
        items: List<T>,
        targetId: String,
        direction: Int,
        idOf: (T) -> String,
        laneOf: (T) -> Int,
        rangeOf: (T) -> Pair<Long, Long>,
        withLane: (T, lane: Int, visualLaneIndex: Int, totalLanes: Int) -> T
    ): List<T> {
        if (items.isEmpty() || direction == 0) return items
        val visualLanes = items
            .groupBy { laneOf(it).coerceAtLeast(0) }
            .toSortedMap()
            .values
            .flatMap { group ->
                val sorted = group.sortedBy { rangeOf(it).first }
                val subLanes = ArrayList<MutableList<T>>()
                val ends = ArrayList<Long>()
                for (item in sorted) {
                    val (start, end) = rangeOf(item)
                    var placed = false
                    for (i in subLanes.indices) {
                        if (start >= ends[i]) {
                            subLanes[i].add(item)
                            ends[i] = end
                            placed = true
                            break
                        }
                    }
                    if (!placed) {
                        subLanes.add(mutableListOf(item))
                        ends.add(end)
                    }
                }
                subLanes
            }

        val currentLaneIdx = visualLanes.indexOfFirst { lane -> lane.any { idOf(it) == targetId } }
        if (currentLaneIdx == -1) return items
        val targetItem = items.firstOrNull { idOf(it) == targetId } ?: return items
        val (targetStart, targetEnd) = rangeOf(targetItem)
        val laneSize = visualLanes[currentLaneIdx].size
        val assignedLane = HashMap<String, Int>(items.size)

        if (direction < 0) {
            when {
                currentLaneIdx == 0 && laneSize <= 1 -> {
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item -> assignedLane[idOf(item)] = idx }
                    }
                }
                currentLaneIdx == 0 -> {
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item ->
                            val id = idOf(item)
                            assignedLane[id] = if (id == targetId) 0 else idx + 1
                        }
                    }
                }
                else -> {
                    val targetLane = currentLaneIdx - 1
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item ->
                            val id = idOf(item)
                            val (s, e) = rangeOf(item)
                            val overlapsTarget = s < targetEnd && targetStart < e
                            assignedLane[id] = when {
                                id == targetId -> targetLane
                                idx == targetLane && overlapsTarget -> currentLaneIdx
                                else -> idx
                            }
                        }
                    }
                }
            }
        } else {
            when {
                currentLaneIdx == visualLanes.lastIndex && laneSize <= 1 -> {
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item -> assignedLane[idOf(item)] = idx }
                    }
                }
                currentLaneIdx == visualLanes.lastIndex -> {
                    val targetLane = currentLaneIdx + 1
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item ->
                            val id = idOf(item)
                            assignedLane[id] = if (id == targetId) targetLane else idx
                        }
                    }
                }
                else -> {
                    val targetLane = currentLaneIdx + 1
                    visualLanes.forEachIndexed { idx, lane ->
                        lane.forEach { item ->
                            val id = idOf(item)
                            val (s, e) = rangeOf(item)
                            val overlapsTarget = s < targetEnd && targetStart < e
                            assignedLane[id] = when {
                                id == targetId -> targetLane
                                idx == targetLane && overlapsTarget -> currentLaneIdx
                                else -> idx
                            }
                        }
                    }
                }
            }
        }

        val maxLane = (assignedLane.values.maxOrNull() ?: 0) + 1
        return items.map { item ->
            val lane = assignedLane[idOf(item)] ?: laneOf(item)
            withLane(item, lane, lane, maxLane)
        }
    }

    private fun <T> compactTrackLanes(
        items: List<T>,
        laneOf: (T) -> Int,
        withLane: (T, Int) -> T
    ): List<T> {
        if (items.isEmpty()) return items
        val distinct = items.map { laneOf(it).coerceAtLeast(0) }.distinct().sorted()
        val remap = distinct.withIndex().associate { (idx, lane) -> lane to idx }
        return items.map { item ->
            withLane(item, remap[laneOf(item).coerceAtLeast(0)] ?: 0)
        }
    }

    private companion object {
        const val AUTO_SAVE_DEBOUNCE_MS = 800L
    }
}
