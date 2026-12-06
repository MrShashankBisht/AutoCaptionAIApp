package com.weshot.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.weshot.core.domain.history.EditorSnapshot
import com.weshot.core.domain.history.ProjectHistoryStore
import com.weshot.core.domain.model.AspectRatio
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.CropMode
import com.weshot.core.domain.model.EditorTool
import com.weshot.core.domain.model.LutFilter
import com.weshot.core.domain.model.SpeedPoint
import com.weshot.core.domain.model.TextLayer
import com.weshot.core.domain.model.TextStylePreset
import com.weshot.core.domain.model.TextSubTab
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.ExportConfig
import com.weshot.core.domain.port.ExportFps
import com.weshot.core.domain.port.ExportProgress
import com.weshot.core.domain.port.ExportResolution
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.PlaybackState
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.domain.usecase.ReorderClipsUseCase
import com.weshot.core.domain.usecase.SplitVideoClipUseCase
import com.weshot.core.domain.usecase.TrimVideoClipUseCase
import com.weshot.core.domain.usecase.UpdateTextLayerUseCase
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
    val snapshot: EditorSnapshot? = null,
    val activeTool: EditorTool = EditorTool.None,
    val selectedClipId: String? = null,
    val selectedTextLayerId: String? = null,
    val selectedAudioClipId: String? = null,
    val timelinePixelsPerMs: Float = TimelineDefaults.DEFAULT_PIXELS_PER_MS,
    val showSafeArea: Boolean = false,
    val isFullscreenPreview: Boolean = false,
    val isMuted: Boolean = false,
    val hasUnconfirmedChanges: Boolean = false,
    val showExitConfirmDialog: Boolean = false,
    val showExportSheet: Boolean = false,
    val editingTextLayerId: String? = null,
    val exportResolution: ExportResolution = ExportResolution.FHD_1080P,
    val exportFps: ExportFps = ExportFps.FPS_30,
    val exportProgress: ExportProgress = ExportProgress.Idle,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val project: VideoProject?
        get() = snapshot?.project

    val selectedClip: VideoClip?
        get() {
            val proj = project ?: return null
            return proj.clips.firstOrNull { it.id == selectedClipId } ?: proj.clips.firstOrNull()
        }

    val selectedTextLayer: TextLayer?
        get() = project?.textLayers?.firstOrNull { it.id == selectedTextLayerId }

    val selectedAudioClip: AudioClip?
        get() = project?.audioClips?.firstOrNull { it.id == selectedAudioClipId }
}

/**
 * Root ViewModel for the WESHOT video editor.
 *
 * Bridges [ProjectHistoryStore] (`ArrayDeque(30)` undo/redo), [VideoPlayerPort],
 * [VideoExporterPort], [FrameExtractorPort], and debounced (`800ms`) Room KMP persistence.
 */
class EditorViewModel(
    private val projectId: String,
    private val projectRepository: ProjectRepository,
    val videoPlayer: VideoPlayerPort,
    private val videoExporter: VideoExporterPort,
    val frameExtractor: FrameExtractorPort,
    private val splitVideoClip: SplitVideoClipUseCase = SplitVideoClipUseCase(),
    private val trimVideoClip: TrimVideoClipUseCase = TrimVideoClipUseCase(),
    val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val updateTextLayer: UpdateTextLayerUseCase = UpdateTextLayerUseCase(),
    private val reorderClips: ReorderClipsUseCase = ReorderClipsUseCase(),
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = videoPlayer.playbackState

    private var historyStore: ProjectHistoryStore? = null
    private var entryBaselineProject: VideoProject? = null
    private var subPanelEntryProject: VideoProject? = null

    private var autoSaveJob: Job? = null
    private var exportJob: Job? = null
    private var idSequence = 0L

    init {
        loadInitialProject()
    }

    private fun loadInitialProject() {
        viewModelScope.launch {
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
                return@launch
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
                    selectedTextLayerId = normalized.textLayers.firstOrNull()?.id,
                    selectedAudioClipId = normalized.audioClips.firstOrNull()?.id
                )
            }

            videoPlayer.loadProject(normalized)
        }
    }

    private fun syncSnapshotFromStore() {
        val snapshot = historyStore?.state?.value ?: return
        _uiState.update { state ->
            val validClipId = snapshot.project.clips
                .firstOrNull { it.id == state.selectedClipId }?.id
                ?: snapshot.project.clips.firstOrNull()?.id
            val validTextId = snapshot.project.textLayers
                .firstOrNull { it.id == state.selectedTextLayerId }?.id
            val validAudioId = snapshot.project.audioClips
                .firstOrNull { it.id == state.selectedAudioClipId }?.id
            state.copy(
                snapshot = snapshot,
                selectedClipId = validClipId,
                selectedTextLayerId = validTextId,
                selectedAudioClipId = validAudioId
            )
        }
    }

    // region Playback & Navigation Controls

    fun togglePlayPause() {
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
        _uiState.update { it.copy(selectedClipId = clipId) }
    }

    fun selectTextLayer(layerId: String?) {
        _uiState.update { it.copy(selectedTextLayerId = layerId) }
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
        val resolvedTool = if (tool is EditorTool.Text && currentProject != null) {
            val activeLayerId = _uiState.value.selectedTextLayerId
                ?: currentProject.textLayers.firstOrNull()?.id
            if (activeLayerId == null) {
                addDefaultTextLayer()
            } else {
                _uiState.update { it.copy(selectedTextLayerId = activeLayerId) }
            }
            tool
        } else {
            tool
        }
        _uiState.update { it.copy(activeTool = resolvedTool) }
    }

    fun selectTextSubTab(subTab: TextSubTab) {
        _uiState.update { it.copy(activeTool = EditorTool.Text(subTab)) }
    }

    fun setAudioPanelMode(isSfxMode: Boolean) {
        _uiState.update { it.copy(activeTool = EditorTool.Audio(isSfxMode)) }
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
            syncPlayerAndScheduleSave(revertTarget, isLivePreview = false)
        } else {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, isLivePreview = false)
        }
        _uiState.update { it.copy(activeTool = EditorTool.None) }
    }

    fun undo() {
        val store = historyStore ?: return
        if (store.undo()) {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, isLivePreview = false)
        }
    }

    fun redo() {
        val store = historyStore ?: return
        if (store.redo()) {
            syncSnapshotFromStore()
            syncPlayerAndScheduleSave(store.currentProject, isLivePreview = false)
        }
    }

    fun saveAndConfirmChanges() {
        val current = historyStore?.currentProject ?: return
        entryBaselineProject = current
        flushSave(current, markConfirmed = true)
        _uiState.update { it.copy(statusMessage = "Project saved offline") }
    }

    fun requestExit(onExitConfirmed: () -> Unit) {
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
                runCatching { projectRepository.saveProject(baseline) }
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
            commitAndSync(updated)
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
            commitAndSync(updated)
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
            commitAndSync(updated)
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
        syncPlayerAndScheduleSave(previewed, isLivePreview = false)
    }

    // endregion

    // region Canvas & Filter Sub-Panels

    fun updateAspectRatio(aspectRatio: AspectRatio) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            aspectRatio = aspectRatio,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
    }

    fun updateCropMode(cropMode: CropMode) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            cropMode = cropMode,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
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
        commitAndSync(updated)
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
        syncPlayerAndScheduleSave(current, isLivePreview = true)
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
        commitAndSync(updated)
    }

    fun applyQuickSpeed(multiplier: Float) {
        commitSpeedCurve(SpeedPoint.defaultCurve(multiplier))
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
            text = "WESHOT",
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
                editingTextLayerId = newLayer.id
            )
        }
    }

    fun openTextContentEditor(layerId: String) {
        _uiState.update { it.copy(selectedTextLayerId = layerId, editingTextLayerId = layerId) }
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
        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ) { layer ->
            layer.copy(
                offsetXNorm = offsetXNorm.coerceIn(0.05f, 0.95f),
                offsetYNorm = offsetYNorm.coerceIn(0.05f, 0.95f),
                scale = scale.coerceIn(0.35f, 4.5f),
                rotationDeg = rotationDeg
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
        syncPlayerAndScheduleSave(current, isLivePreview = true)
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

    // region Audio & SFX Operations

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
            volume = 0.8f,
            fadeInMs = if (item.isSfx) 0L else 500L,
            fadeOutMs = if (item.isSfx) 0L else 800L,
            isSfx = item.isSfx
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + clip,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
        _uiState.update { it.copy(selectedAudioClipId = clip.id) }
    }

    fun previewAudioVolume(audioId: String, volume: Float) {
        val store = historyStore ?: return
        val clamped = volume.coerceIn(0f, 1f)
        val previewed = updateAudioInProject(store.currentProject, audioId) { it.copy(volume = clamped) }
        previewAndSync(previewed)
    }

    fun commitAudioClipChange() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, isLivePreview = true)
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

    fun deleteAudioClip(audioId: String) {
        val store = historyStore ?: return
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips.filterNot { it.id == audioId },
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
    }

    // endregion

    // region Export Pipeline

    fun openExportSheet() {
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
        val safeTitle = project.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "WESHOT" }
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
        exportJob?.cancel()
        videoExporter.cancelExport()
        videoPlayer.release()
        super.onCleared()
    }

    private fun previewAndSync(previewProject: VideoProject) {
        val store = historyStore ?: return
        store.preview(previewProject)
        syncSnapshotFromStore()
        viewModelScope.launch {
            videoPlayer.updateLiveParameters(previewProject)
        }
    }

    private fun commitAndSync(newProject: VideoProject) {
        val store = historyStore ?: return
        store.commit(newProject)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(newProject, isLivePreview = false)
    }

    private fun syncPlayerAndScheduleSave(project: VideoProject, isLivePreview: Boolean) {
        _uiState.update { it.copy(hasUnconfirmedChanges = true) }
        viewModelScope.launch {
            videoPlayer.updateLiveParameters(project)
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

    private fun flushSave(project: VideoProject, markConfirmed: Boolean) {
        autoSaveJob?.cancel()
        if (markConfirmed) {
            historyStore?.markSaved()
            _uiState.update { it.copy(hasUnconfirmedChanges = false) }
        }
        viewModelScope.launch {
            runCatching { projectRepository.saveProject(project) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Failed to save project") }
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

    private companion object {
        const val AUTO_SAVE_DEBOUNCE_MS = 800L
    }
}
