package com.vakedit.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.engine.ProjectCodec
import com.vakedit.core.domain.history.EditorSnapshot
import com.vakedit.core.domain.history.ProjectHistoryStore
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AudioDuckingConfig
import com.vakedit.core.domain.model.AudioFxConfig
import com.vakedit.core.domain.model.AudioPanelTab
import com.vakedit.core.domain.model.AudioToTextDraft
import com.vakedit.core.domain.model.AudioVolumeKeyframe
import com.vakedit.core.domain.model.BeatMarker
import com.vakedit.core.domain.model.BlendMode
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.ChromaKeyConfig
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.CompoundClipGroup
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.CustomColorPreset
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeEasing
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.ProxyState
import com.vakedit.core.domain.model.ReverseAudioMode
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.StabilizationConfig
import com.vakedit.core.domain.model.StickerKind
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TextSubTab
import com.vakedit.core.domain.model.TrackHeaderState
import com.vakedit.core.domain.model.TrackType
import com.vakedit.core.domain.model.TranscriptionJobStatus
import com.vakedit.core.domain.model.TranscriptionSegmentItem
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoEffectInstance
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoOverlaySubTab
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.BatchExportItem
import com.vakedit.core.domain.port.BeatDetectorPort
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportFps
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.ExportResolution
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.FreezeFramePort
import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.LocalMediaReaderPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import com.vakedit.core.domain.port.OfflineCaptionPort
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.ProxyGeneratorPort
import com.vakedit.core.domain.port.ProxyProgress
import com.vakedit.core.domain.port.ReverseVideoPort
import com.vakedit.core.domain.port.SilenceCutCandidate
import com.vakedit.core.domain.port.SilenceDetectorPort
import com.vakedit.core.domain.port.TextToSpeechPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.port.VoiceoverRecorderPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.core.domain.usecase.BuildTextLayersFromTranscriptionUseCase
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.domain.usecase.ReorderClipsUseCase
import com.vakedit.core.domain.usecase.SplitVideoClipUseCase
import com.vakedit.core.domain.usecase.SrtExporter
import com.vakedit.core.domain.usecase.TrimVideoClipUseCase
import com.vakedit.core.domain.usecase.UpdateTextLayerUseCase
import com.vakedit.core.domain.usecase.UpdateVideoOverlayUseCase
import com.vakedit.feature.editor.canvas.TimelineDefaults
import com.vakedit.feature.editor.model.BundledAudioItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

data class TransitionCutContext(
    val leftClipId: String,
    val rightClipId: String,
    val cutPositionMs: Long,
    val leftClipLabel: String = "Clip A",
    val rightClipLabel: String = "Clip B"
)

data class EditorUiState(
    val isLoading: Boolean = true,
    val busyMessage: String? = null,
    val snapshot: EditorSnapshot? = null,
    val activeTool: EditorTool = EditorTool.None,
    val selectedClipId: String? = null,
    val selectedOverlayId: String? = null,
    val selectedTextLayerId: String? = null,
    val selectedTextLayerIds: Set<String> = emptySet(),
    val selectedStickerLayerId: String? = null,
    val selectedAudioClipId: String? = null,
    val activeTransitionCut: TransitionCutContext? = null,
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
    val savedTextStyles: List<SavedTextStyle> = emptyList(),
    val isCloudSignedIn: Boolean = false,
    val isAutoCaptionRunning: Boolean = false,
    val autoCaptionStatus: String? = null,
    val audioToTextDraft: AudioToTextDraft = AudioToTextDraft(),
    val snapshots: List<ProjectSnapshot> = emptyList(),
    val templates: List<VakProjectTemplate> = emptyList(),
    val silenceCandidates: List<SilenceCutCandidate> = emptyList(),
    val isRecordingVoiceover: Boolean = false,
    val voiceoverAmplitude: Float = 0f,
    val proxyProgressByClipId: Map<String, Float> = emptyMap(),
    val beforeAfterSplitX: Float = 1.0f,
    val lastSrtContent: String? = null,
    val batchExportStatus: String? = null,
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

    val selectedStickerLayer: StickerLayer?
        get() = project?.stickerLayers?.firstOrNull { it.id == selectedStickerLayerId }

    val isSelectedItemLocked: Boolean
        get() = when {
            selectedOverlayId != null -> selectedOverlay?.isLocked == true
            selectedTextLayerId != null -> selectedTextLayer?.isLocked == true
            selectedStickerLayerId != null -> selectedStickerLayer?.isLocked == true
            selectedAudioClipId != null -> selectedAudioClip?.isLocked == true
            selectedClipId != null -> project?.clips?.firstOrNull { it.id == selectedClipId }?.isLocked == true
            else -> false
        }

    val hasSelectedTimelineItem: Boolean
        get() = selectedOverlayId != null ||
            selectedTextLayerId != null ||
            selectedStickerLayerId != null ||
            selectedAudioClipId != null ||
            selectedClipId != null

    val canDeleteSelectedItem: Boolean
        get() = when {
            isSelectedItemLocked -> false
            selectedOverlayId != null -> true
            selectedTextLayerId != null -> true
            selectedStickerLayerId != null -> true
            selectedAudioClipId != null -> true
            selectedClipId != null -> (project?.clips?.size ?: 0) > 1
            else -> false
        }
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
    private val audioExtractor: AudioExtractorPort? = null,
    private val localMediaImporter: LocalMediaImporterPort? = null,
    private val splitVideoClip: SplitVideoClipUseCase = SplitVideoClipUseCase(),
    private val trimVideoClip: TrimVideoClipUseCase = TrimVideoClipUseCase(),
    val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val updateTextLayer: UpdateTextLayerUseCase = UpdateTextLayerUseCase(),
    private val reorderClips: ReorderClipsUseCase = ReorderClipsUseCase(),
    val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase(),
    val evaluateMask: EvaluateMaskUseCase = EvaluateMaskUseCase(),
    private val updateVideoOverlay: UpdateVideoOverlayUseCase = UpdateVideoOverlayUseCase(),
    private val applyEngineTimeline: ApplyEngineTimelineUseCase = ApplyEngineTimelineUseCase(),
    private val textStyleRepository: TextStyleRepository? = null,
    private val autoCaptionPort: AutoCaptionPort? = null,
    private val localMediaReader: LocalMediaReaderPort? = null,
    private val cloudAuthPort: CloudAuthPort? = null,
    private val cloudSyncPort: CloudSyncPort? = null,
    private val offlineCaptionPort: OfflineCaptionPort? = null,
    private val beatDetectorPort: BeatDetectorPort? = null,
    private val silenceDetectorPort: SilenceDetectorPort? = null,
    private val voiceoverRecorderPort: VoiceoverRecorderPort? = null,
    private val textToSpeechPort: TextToSpeechPort? = null,
    private val proxyGeneratorPort: ProxyGeneratorPort? = null,
    private val freezeFramePort: FreezeFramePort? = null,
    private val reverseVideoPort: ReverseVideoPort? = null,
    private val snapshotRepository: ProjectSnapshotRepository? = null,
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
    private var transitionPreviewJob: Job? = null
    private var exportJob: Job? = null
    private var deviceMediaJob: Job? = null
    private var deviceAudioJob: Job? = null
    private var transcriptionJob: Job? = null
    private var lastAudioClipIdForRetry: String? = null
    private val buildTextLayersFromTranscription = BuildTextLayersFromTranscriptionUseCase { nextId("txt_stt") }
    private val requestedOverlayThumbIds = mutableSetOf<String>()
    private val busyEntries = ArrayDeque<Pair<Long, String>>()
    private var busyTokenSeq = 0L
    private var idSequence = 0L

    init {
        loadInitialProject()
        refreshDeviceLibraryAccess()
        observeSavedTextStyles()
        observeCloudSession()
        observeSnapshotsAndTemplates()
        startPeriodicSnapshotAutoSave()
    }

    private fun observeSnapshotsAndTemplates() {
        val repo = snapshotRepository ?: return
        viewModelScope.launch {
            repo.observeSnapshots(projectId).catch { }.collect { list ->
                _uiState.update { it.copy(snapshots = list) }
            }
        }
        viewModelScope.launch {
            repo.observeTemplates().catch { }.collect { list ->
                _uiState.update { it.copy(templates = list) }
            }
        }
    }

    private fun startPeriodicSnapshotAutoSave() {
        val repo = snapshotRepository ?: return
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val proj = historyStore?.currentProject ?: continue
                runCatching {
                    val now = nowEpochMs()
                    repo.saveSnapshot(
                        ProjectSnapshot(
                            id = "auto_${proj.id}_$now",
                            projectId = proj.id,
                            label = "Auto-Save",
                            createdAtEpochMs = now,
                            isAutoSave = true,
                            projectJson = ProjectCodec.encode(proj)
                        )
                    )
                }
            }
        }
    }

    private fun observeSavedTextStyles() {
        val repo = textStyleRepository ?: return
        viewModelScope.launch {
            repo.observeAllStyles()
                .catch { /* keep existing */ }
                .collect { styles ->
                    _uiState.update { it.copy(savedTextStyles = styles) }
                }
        }
    }

    private fun observeCloudSession() {
        val auth = cloudAuthPort ?: return
        viewModelScope.launch {
            auth.sessionState.collect { session ->
                _uiState.update { it.copy(isCloudSignedIn = session != null) }
            }
        }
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
                        selectedOverlayId = null,
                        selectedTextLayerId = null,
                        selectedAudioClipId = null
                    )
                }

                videoPlayer.loadProject(normalized)
            }
        }
    }

    fun reloadProjectFromRepository() {
        val store = historyStore ?: run {
            loadInitialProject()
            return
        }
        viewModelScope.launch {
            runBusyTask("Updating timeline...") {
                val loaded = projectRepository.getProjectById(projectId) ?: return@runBusyTask
                val normalized = loaded.copy(
                    clips = evaluateSpeedCurve.recalculateTimelineOffsets(loaded.clips)
                )
                val current = store.currentProject
                if (normalized.clips != current.clips || normalized.updatedAtEpochMs > current.updatedAtEpochMs) {
                    val merged = current.copy(
                        clips = normalized.clips,
                        updatedAtEpochMs = normalized.updatedAtEpochMs
                    )
                    store.commit(merged)
                    syncSnapshotFromStore()
                    videoPlayer.loadProject(merged)
                    _uiState.update { it.copy(hasUnconfirmedChanges = true) }
                }
            }
        }
    }

    private fun syncSnapshotFromStore() {
        val snapshot = historyStore?.state?.value ?: return
        _uiState.update { state ->
            val validOverlayId = snapshot.project.videoOverlays
                .firstOrNull { it.id == state.selectedOverlayId }?.id
            val validTextId = snapshot.project.textLayers
                .firstOrNull { it.id == state.selectedTextLayerId }?.id
            val validAudioId = snapshot.project.audioClips
                .firstOrNull { it.id == state.selectedAudioClipId }?.id
            val hasNonClipSelection = validOverlayId != null || validTextId != null || validAudioId != null
            val validClipId = if (hasNonClipSelection) {
                null
            } else {
                snapshot.project.clips.firstOrNull { it.id == state.selectedClipId }?.id
                    ?: snapshot.project.clips.firstOrNull()?.id
            }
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
            if (clipId != null) {
                state.copy(
                    selectedClipId = clipId,
                    selectedOverlayId = null,
                    selectedTextLayerId = null,
                    selectedStickerLayerId = null,
                    selectedAudioClipId = null,
                    keyframeTargetType = KeyframeTargetType.MAIN_CLIP
                )
            } else {
                state.copy(selectedClipId = null)
            }
        }
    }

    fun selectOverlay(overlayId: String?) {
        _uiState.update { state ->
            if (overlayId != null) {
                state.copy(
                    selectedClipId = null,
                    selectedOverlayId = overlayId,
                    selectedTextLayerId = null,
                    selectedStickerLayerId = null,
                    selectedAudioClipId = null,
                    keyframeTargetType = KeyframeTargetType.VIDEO_OVERLAY
                )
            } else {
                state.copy(selectedOverlayId = null)
            }
        }
    }

    fun selectTextLayer(layerId: String?) {
        val layer = if (layerId != null) {
            historyStore?.currentProject?.textLayers?.firstOrNull { it.id == layerId }
        } else {
            null
        }
        _uiState.update { state ->
            if (layerId != null) {
                state.copy(
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedTextLayerId = layerId,
                    selectedTextLayerIds = setOf(layerId),
                    selectedStickerLayerId = null,
                    selectedAudioClipId = null,
                    keyframeTargetType = KeyframeTargetType.TEXT
                )
            } else {
                state.copy(
                    selectedTextLayerId = null,
                    selectedTextLayerIds = emptySet()
                )
            }
        }
        if (layer != null) {
            val pos = playbackState.value.positionMs
            if (pos !in layer.startMs..layer.endMs) {
                seekTo(layer.startMs)
            }
        }
    }

    fun selectStickerLayer(stickerId: String?) {
        val sticker = if (stickerId != null) {
            historyStore?.currentProject?.stickerLayers?.firstOrNull { it.id == stickerId }
        } else {
            null
        }
        _uiState.update { state ->
            if (stickerId != null) {
                state.copy(
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedTextLayerId = null,
                    selectedTextLayerIds = emptySet(),
                    selectedStickerLayerId = stickerId,
                    selectedAudioClipId = null
                )
            } else {
                state.copy(selectedStickerLayerId = null)
            }
        }
        if (sticker != null) {
            val pos = playbackState.value.positionMs
            if (pos !in sticker.startMs..sticker.endMs) {
                seekTo(sticker.startMs)
            }
        }
    }

    fun toggleTextLayerMultiSelect(layerId: String) {
        _uiState.update { state ->
            val current = state.selectedTextLayerIds.toMutableSet()
            if (layerId in current) {
                current.remove(layerId)
            } else {
                current.add(layerId)
            }
            val primary = if (state.selectedTextLayerId in current) {
                state.selectedTextLayerId
            } else {
                current.lastOrNull()
            }
            state.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedAudioClipId = null,
                selectedTextLayerId = primary,
                selectedTextLayerIds = current,
                keyframeTargetType = KeyframeTargetType.TEXT
            )
        }
    }

    fun splitTextLayerAtPlayhead(layerId: String) {
        val store = historyStore ?: return
        val splitAtMs = playbackState.value.positionMs
        val newId = nextId("text")
        updateTextLayer.splitTextLayer(
            project = store.currentProject,
            layerId = layerId,
            splitAtMs = splitAtMs,
            newLayerId = newId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            _uiState.update {
                it.copy(
                    selectedTextLayerId = newId,
                    selectedTextLayerIds = setOf(newId),
                    statusMessage = "Split text layer at ${splitAtMs}ms"
                )
            }
            commitAndSync(updated)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "Cannot split text layer") }
        }
    }

    fun mergeSelectedTextLayers() {
        val store = historyStore ?: return
        val ids = _uiState.value.selectedTextLayerIds
        val mergedId = nextId("text")
        updateTextLayer.mergeTextLayers(
            project = store.currentProject,
            layerIds = ids,
            mergedLayerId = mergedId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            _uiState.update {
                it.copy(
                    selectedTextLayerId = mergedId,
                    selectedTextLayerIds = setOf(mergedId),
                    statusMessage = "Merged ${ids.size} text layers"
                )
            }
            commitAndSync(updated)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "Cannot merge text layers") }
        }
    }

    fun toggleTextVisibility(layerId: String) {
        val store = historyStore ?: return
        updateTextLayer.updateTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ) { layer ->
            layer.copy(isHidden = !layer.isHidden)
        }.onSuccess { updated ->
            commitAndSync(updated)
        }
    }

    fun selectAudioClip(audioId: String?) {
        _uiState.update { state ->
            if (audioId != null) {
                state.copy(
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedTextLayerId = null,
                    selectedStickerLayerId = null,
                    selectedAudioClipId = audioId
                )
            } else {
                state.copy(selectedAudioClipId = null)
            }
        }
    }

    // endregion

    // region Tool Lifecycle & Undo/Redo

    fun openTool(tool: EditorTool) {
        if (tool != EditorTool.Transition) {
            transitionPreviewJob?.cancel()
        }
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
                                selectedClipId = null,
                                selectedOverlayId = null,
                                selectedTextLayerId = activeLayerId,
                                selectedStickerLayerId = null,
                                selectedAudioClipId = null,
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
                                selectedClipId = null,
                                selectedOverlayId = activeOverlayId,
                                selectedTextLayerId = null,
                                selectedStickerLayerId = null,
                                selectedAudioClipId = null,
                                keyframeTargetType = KeyframeTargetType.VIDEO_OVERLAY
                            )
                        }
                    }
                }
                tool
            }
            is EditorTool.Audio -> {
                if (currentProject != null && _uiState.value.selectedAudioClipId == null) {
                    val firstAudioId = currentProject.audioClips.firstOrNull()?.id
                    if (firstAudioId != null) {
                        _uiState.update {
                            it.copy(
                                selectedClipId = null,
                                selectedOverlayId = null,
                                selectedTextLayerId = null,
                                selectedStickerLayerId = null,
                                selectedAudioClipId = firstAudioId
                            )
                        }
                    }
                }
                tool
            }
            EditorTool.Stickers -> {
                if (currentProject != null && _uiState.value.selectedStickerLayerId == null) {
                    val firstStickerId = currentProject.stickerLayers.firstOrNull()?.id
                    if (firstStickerId != null) {
                        _uiState.update {
                            it.copy(
                                selectedClipId = null,
                                selectedOverlayId = null,
                                selectedTextLayerId = null,
                                selectedStickerLayerId = firstStickerId,
                                selectedAudioClipId = null
                            )
                        }
                    }
                }
                tool
            }
            EditorTool.Transition -> {
                val syncedClips = currentProject?.let { evaluateSpeedCurve.recalculateTimelineOffsets(it.clips) }.orEmpty()
                if (syncedClips.size < 2) {
                    subPanelEntryProject = null
                    _uiState.update {
                        it.copy(
                            activeTransitionCut = null,
                            statusMessage = "Add or split a clip to add a transition"
                        )
                    }
                    EditorTool.None
                } else {
                    val existingCut = _uiState.value.activeTransitionCut
                    val hasValidExisting = existingCut != null &&
                        syncedClips.any { it.id == existingCut.leftClipId } &&
                        syncedClips.any { it.id == existingCut.rightClipId }
                    if (!hasValidExisting) {
                        val selectedIdx = syncedClips.indexOfFirst { it.id == _uiState.value.selectedClipId }
                        val leftIdx = when {
                            selectedIdx in 0 until syncedClips.lastIndex -> selectedIdx
                            else -> (syncedClips.lastIndex - 1).coerceAtLeast(0)
                        }
                        val rightIdx = (leftIdx + 1).coerceAtMost(syncedClips.lastIndex)
                        val leftClip = syncedClips[leftIdx]
                        val rightClip = syncedClips[rightIdx]
                        val cutPos = leftClip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(leftClip)
                        _uiState.update {
                            it.copy(
                                selectedClipId = leftClip.id,
                                selectedOverlayId = null,
                                selectedTextLayerId = null,
                                selectedStickerLayerId = null,
                                selectedAudioClipId = null,
                                activeTransitionCut = TransitionCutContext(
                                    leftClipId = leftClip.id,
                                    rightClipId = rightClip.id,
                                    cutPositionMs = cutPos,
                                    leftClipLabel = "Clip ${leftIdx + 1}",
                                    rightClipLabel = "Clip ${rightIdx + 1}"
                                )
                            )
                        }
                        seekTo((cutPos - 100L).coerceAtLeast(0L))
                    }
                    tool
                }
            }
            EditorTool.Keyframe -> {
                val target = resolveBestKeyframeTarget(currentProject)
                _uiState.update { it.copy(keyframeTargetType = target) }
                tool
            }
            else -> tool
        }
        _uiState.update {
            it.copy(
                activeTool = resolvedTool,
                activeTransitionCut = if (resolvedTool == EditorTool.Transition) it.activeTransitionCut else null
            )
        }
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
        transitionPreviewJob?.cancel()
        val store = historyStore ?: return
        val current = store.currentProject
        val entrySnapshot = subPanelEntryProject
        subPanelEntryProject = null
        if (entrySnapshot != null && current != entrySnapshot) {
            store.commit(current)
            syncSnapshotFromStore()
        } else {
            store.discardPreview()
        }
        _uiState.update { it.copy(activeTool = EditorTool.None, activeTransitionCut = null) }
        flushSave(current, markConfirmed = false)
    }

    fun cancelSubPanel() {
        transitionPreviewJob?.cancel()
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
        _uiState.update { it.copy(activeTool = EditorTool.None, activeTransitionCut = null) }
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

    fun duplicateSelectedItem() {
        val state = _uiState.value
        when {
            state.selectedOverlayId != null -> duplicateVideoOverlay(state.selectedOverlayId)
            state.selectedTextLayerId != null -> duplicateTextLayer(state.selectedTextLayerId)
            state.selectedStickerLayerId != null -> duplicateStickerLayer(state.selectedStickerLayerId)
            state.selectedAudioClipId != null -> duplicateAudioClip(state.selectedAudioClipId)
            else -> duplicateSelectedClip()
        }
    }

    fun deleteSelectedItem() {
        val state = _uiState.value
        if (state.isSelectedItemLocked) {
            _uiState.update { it.copy(errorMessage = "Item is locked. Unlock it to delete.") }
            return
        }
        when {
            state.selectedOverlayId != null -> deleteVideoOverlay(state.selectedOverlayId)
            state.selectedTextLayerId != null -> deleteTextLayer(state.selectedTextLayerId)
            state.selectedStickerLayerId != null -> deleteStickerLayer(state.selectedStickerLayerId)
            state.selectedAudioClipId != null -> deleteAudioClip(state.selectedAudioClipId)
            else -> deleteSelectedClip()
        }
    }

    fun toggleLockSelectedItem() {
        val state = _uiState.value
        when {
            state.selectedOverlayId != null -> toggleOverlayLock(state.selectedOverlayId)
            state.selectedTextLayerId != null -> toggleTextLock(state.selectedTextLayerId)
            state.selectedStickerLayerId != null -> toggleStickerLock(state.selectedStickerLayerId)
            state.selectedAudioClipId != null -> toggleAudioLock(state.selectedAudioClipId)
            else -> {
                val clipId = state.selectedClip?.id ?: return
                toggleClipLock(clipId)
            }
        }
    }

    fun toggleClipLock(clipId: String) {
        val store = historyStore ?: return
        val updated = updateClipInProject(store.currentProject, clipId) { clip ->
            clip.copy(isLocked = !clip.isLocked)
        }
        val nowLocked = updated.clips.firstOrNull { it.id == clipId }?.isLocked == true
        commitAndSync(updated)
        _uiState.update { it.copy(statusMessage = if (nowLocked) "Video clip locked" else "Video clip unlocked") }
    }

    fun toggleOverlayLock(overlayId: String) {
        val store = historyStore ?: return
        updateVideoOverlay.updateOverlay(store.currentProject, overlayId, nowEpochMs()) { ov ->
            ov.copy(isLocked = !ov.isLocked)
        }.onSuccess { updated ->
            val nowLocked = updated.videoOverlays.firstOrNull { it.id == overlayId }?.isLocked == true
            commitAndSync(updated)
            _uiState.update { it.copy(statusMessage = if (nowLocked) "Overlay locked" else "Overlay unlocked") }
        }
    }

    fun toggleTextLock(layerId: String) {
        val store = historyStore ?: return
        updateTextLayer.updateTextLayer(store.currentProject, layerId, nowEpochMs()) { layer ->
            layer.copy(isLocked = !layer.isLocked)
        }.onSuccess { updated ->
            val nowLocked = updated.textLayers.firstOrNull { it.id == layerId }?.isLocked == true
            commitAndSync(updated)
            _uiState.update { it.copy(statusMessage = if (nowLocked) "Text locked" else "Text unlocked") }
        }
    }

    fun toggleAudioLock(audioId: String) {
        val store = historyStore ?: return
        val updated = updateAudioInProject(store.currentProject, audioId) { audio ->
            audio.copy(isLocked = !audio.isLocked)
        }
        val nowLocked = updated.audioClips.firstOrNull { it.id == audioId }?.isLocked == true
        commitAndSync(updated)
        _uiState.update { it.copy(statusMessage = if (nowLocked) "Audio locked" else "Audio unlocked") }
    }

    fun previewClipVolume(clipId: String, volume: Float) {
        val store = historyStore ?: return
        val clip = store.currentProject.clips.firstOrNull { it.id == clipId } ?: return
        if (clip.isLocked) return
        val clamped = volume.coerceIn(0f, 1f)
        val previewed = updateClipInProject(store.currentProject, clipId) {
            it.copy(volume = clamped, isMuted = clamped <= 0.001f)
        }
        previewAndSync(previewed)
    }

    fun commitClipVolume() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun toggleClipMute(clipId: String) {
        val store = historyStore ?: return
        val clip = store.currentProject.clips.firstOrNull { it.id == clipId } ?: return
        if (clip.isLocked) {
            _uiState.update { it.copy(errorMessage = "Video clip is locked. Unlock it to change audio.") }
            return
        }
        val updated = updateClipInProject(store.currentProject, clipId) {
            val nextMuted = !it.isMuted
            it.copy(
                isMuted = nextMuted,
                volume = if (!nextMuted && it.volume <= 0.01f) 1.0f else it.volume
            )
        }
        commitAndSync(updated)
    }

    fun extractAudioFromSelectedVideo() {
        val store = historyStore ?: return
        val state = _uiState.value
        val targetOverlay = state.selectedOverlay
        if (targetOverlay != null) {
            if (targetOverlay.isLocked) {
                _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to extract audio.") }
                return
            }
            extractAudioFromOverlay(targetOverlay)
            return
        }
        val targetClip = state.selectedClip ?: return
        if (targetClip.isLocked) {
            _uiState.update { it.copy(errorMessage = "Video clip is locked. Unlock it to extract audio.") }
            return
        }
        extractAudioFromClip(targetClip)
    }

    private fun extractAudioFromClip(clip: VideoClip) {
        val store = historyStore ?: return
        viewModelScope.launch {
            runBusyTask("Extracting audio track...") {
                val clipIndex = store.currentProject.clips.indexOfFirst { it.id == clip.id }
                val label = if (clipIndex >= 0) "Video ${clipIndex + 1} Audio" else "Extracted Audio"
                val extractedResult = if (audioExtractor != null) {
                    audioExtractor.extractAudioFromVideo(
                        sourceUri = clip.sourceUri,
                        outputId = nextId("ext"),
                        title = label
                    )
                } else {
                    Result.success(
                        com.vakedit.core.domain.port.ExtractedAudioResult(
                            audioUri = clip.sourceUri,
                            durationMs = clip.sourceDurationMs,
                            title = label
                        )
                    )
                }
                extractedResult.onSuccess { extracted ->
                    val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                        .coerceAtLeast(AudioClip.MIN_DURATION_MS)
                    val startMs = clip.timelineStartMs.coerceAtLeast(0L)
                    val endMs = (startMs + effDur).coerceAtLeast(startMs + AudioClip.MIN_DURATION_MS)
                    val audioClip = AudioClip(
                        id = nextId("audio"),
                        assetPath = extracted.audioUri,
                        title = extracted.title,
                        category = AudioCategory.EXTRACTED,
                        startMs = startMs,
                        endMs = endMs,
                        sourceDurationMs = extracted.durationMs.coerceAtLeast(clip.sourceDurationMs),
                        sourceStartMs = clip.trimStartMs.coerceIn(0L, (extracted.durationMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L)),
                        volume = clip.volume.coerceIn(0.1f, 1.0f),
                        isMuted = false,
                        fadeInMs = 0L,
                        fadeOutMs = 0L,
                        isSfx = false
                    )
                    val latest = store.currentProject
                    val mutedProject = updateClipInProject(latest, clip.id) { it.copy(isMuted = true) }
                    val lane = nextAvailableLane(
                        items = mutedProject.audioClips,
                        startMs = startMs,
                        endMs = endMs,
                        laneOf = { it.trackLane },
                        rangeOf = { it.startMs to it.endMs }
                    )
                    val placedAudio = audioClip.copy(trackLane = lane)
                    val updated = mutedProject.copy(
                        audioClips = mutedProject.audioClips + placedAudio,
                        updatedAtEpochMs = nowEpochMs()
                    )
                    _uiState.update {
                        it.copy(
                            selectedClipId = null,
                            selectedOverlayId = null,
                            selectedTextLayerId = null,
                            selectedAudioClipId = placedAudio.id,
                            statusMessage = "Audio extracted to parallel track"
                        )
                    }
                    commitAndSync(updated, busyLabel = null)
                }.onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to extract audio from video") }
                }
            }
        }
    }

    private fun extractAudioFromOverlay(overlay: VideoOverlay) {
        val store = historyStore ?: return
        viewModelScope.launch {
            runBusyTask("Extracting overlay audio...") {
                val label = "${overlay.title} Audio"
                val extractedResult = if (audioExtractor != null) {
                    audioExtractor.extractAudioFromVideo(
                        sourceUri = overlay.sourceUri,
                        outputId = nextId("ext"),
                        title = label
                    )
                } else {
                    Result.success(
                        com.vakedit.core.domain.port.ExtractedAudioResult(
                            audioUri = overlay.sourceUri,
                            durationMs = overlay.sourceDurationMs,
                            title = label
                        )
                    )
                }
                extractedResult.onSuccess { extracted ->
                    val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
                        .coerceAtLeast(AudioClip.MIN_DURATION_MS)
                    val startMs = overlay.timelineStartMs.coerceAtLeast(0L)
                    val endMs = (startMs + effDur).coerceAtLeast(startMs + AudioClip.MIN_DURATION_MS)
                    val audioClip = AudioClip(
                        id = nextId("audio"),
                        assetPath = extracted.audioUri,
                        title = extracted.title,
                        category = AudioCategory.EXTRACTED,
                        startMs = startMs,
                        endMs = endMs,
                        sourceDurationMs = extracted.durationMs.coerceAtLeast(overlay.sourceDurationMs),
                        sourceStartMs = overlay.trimStartMs.coerceIn(0L, (extracted.durationMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L)),
                        volume = overlay.volume.coerceIn(0.1f, 1.0f),
                        isMuted = false,
                        fadeInMs = overlay.fadeInMs,
                        fadeOutMs = overlay.fadeOutMs,
                        isSfx = false
                    )
                    val latest = store.currentProject
                    val mutedProject = updateVideoOverlay.updateOverlay(latest, overlay.id, nowEpochMs()) {
                        it.copy(isMuted = true)
                    }.getOrElse { latest }
                    val lane = nextAvailableLane(
                        items = mutedProject.audioClips,
                        startMs = startMs,
                        endMs = endMs,
                        laneOf = { it.trackLane },
                        rangeOf = { it.startMs to it.endMs }
                    )
                    val placedAudio = audioClip.copy(trackLane = lane)
                    val updated = mutedProject.copy(
                        audioClips = mutedProject.audioClips + placedAudio,
                        updatedAtEpochMs = nowEpochMs()
                    )
                    _uiState.update {
                        it.copy(
                            selectedClipId = null,
                            selectedOverlayId = null,
                            selectedTextLayerId = null,
                            selectedAudioClipId = placedAudio.id,
                            statusMessage = "Overlay audio extracted to parallel track"
                        )
                    }
                    commitAndSync(updated, busyLabel = null)
                }.onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to extract audio from overlay") }
                }
            }
        }
    }

    fun applyEngineTimelineJson(
        rawJson: String,
        mode: EngineApplyMode = EngineApplyMode.MERGE
    ): Result<VideoProject> {
        val store = historyStore ?: return Result.failure(IllegalStateException("Project not loaded"))
        return applyEngineTimeline.applyJsonToProject(
            project = store.currentProject,
            rawJson = rawJson,
            mode = mode,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated)
            flushSave(updated, markConfirmed = false)
            _uiState.update { it.copy(statusMessage = "Timeline updated from JSON engine") }
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "Invalid engine JSON payload") }
        }
    }

    fun exportEngineTimelineJson(): String? {
        val project = historyStore?.currentProject ?: return null
        return applyEngineTimeline.exportToResponseJson(project)
    }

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
        syncPlayerAndScheduleSave(previewed, busyLabel = null)
    }

    fun moveMainClip(fromIndex: Int, toIndex: Int) {
        val store = historyStore ?: return
        val movingClip = store.currentProject.clips.getOrNull(fromIndex) ?: return
        if (movingClip.isLocked) return
        reorderClips.reorder(
            project = store.currentProject,
            fromIndex = fromIndex,
            toIndex = toIndex,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            commitAndSync(updated)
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
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            if (overlay.isLocked) {
                _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to apply a filter.") }
                return
            }
            selectOverlayLutFilter(overlay.id, filter)
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) {
            _uiState.update { it.copy(errorMessage = "Video clip is locked. Unlock it to apply a filter.") }
            return
        }
        val updated = updateClipInProject(store.currentProject, clip.id) { item ->
            item.copy(
                lutFilter = filter,
                lutIntensity = if (filter == LutFilter.NONE) 0f else item.lutIntensity.coerceAtLeast(0.75f)
            )
        }
        commitAndSync(updated)
    }

    fun previewLutIntensity(intensity: Float) {
        val store = historyStore ?: return
        val clamped = intensity.coerceIn(0f, 1f)
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            if (overlay.isLocked) return
            previewSelectedOverlayProperties { it.copy(lutIntensity = clamped) }
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) return
        val previewed = updateClipInProject(store.currentProject, clip.id) { item ->
            item.copy(lutIntensity = clamped)
        }
        previewAndSync(previewed)
    }

    fun commitLutIntensity() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    // endregion

    // region Speed Curve & Quick Presets (Main Video Clip OR Selected Video Overlay)

    fun previewSpeedCurve(curve: List<SpeedPoint>) {
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            previewOverlaySpeedCurve(overlay.id, curve)
            return
        }
        val store = historyStore ?: return
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) return
        val previewed = updateClipInProject(store.currentProject, clip.id) { item ->
            item.copy(speedCurve = curve)
        }.let { proj ->
            proj.copy(clips = evaluateSpeedCurve.recalculateTimelineOffsets(proj.clips))
        }
        previewAndSync(previewed)
    }

    fun commitSpeedCurve(curve: List<SpeedPoint>) {
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            commitOverlaySpeedCurve(overlay.id, curve)
            return
        }
        val store = historyStore ?: return
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) {
            _uiState.update { it.copy(errorMessage = "Video clip is locked. Unlock it to change speed.") }
            return
        }
        val updated = updateClipInProject(store.currentProject, clip.id) { item ->
            item.copy(speedCurve = curve)
        }.let { proj ->
            proj.copy(clips = evaluateSpeedCurve.recalculateTimelineOffsets(proj.clips))
        }
        commitAndSync(updated)
    }

    val canImportLocalFiles: Boolean
        get() = localMediaImporter != null

    fun importLocalFilesToBin() {
        val importer = localMediaImporter ?: return
        viewModelScope.launch {
            runCatching { importer.importLocalMedia() }
                .onSuccess { refreshDeviceLibraryAccess() }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to import local files") }
                }
        }
    }

    fun applyQuickSpeed(multiplier: Float) {
        commitSpeedCurve(SpeedPoint.defaultCurve(multiplier))
    }

    fun resetSelectedSpeed() {
        val ov = _uiState.value.selectedOverlay
        if (ov != null) {
            applyOverlayQuickSpeed(ov.id, 1.0f)
        } else {
            applyQuickSpeed(1.0f)
        }
    }

    fun previewOverlaySpeedCurve(overlayId: String, curve: List<SpeedPoint>) {
        val store = historyStore ?: return
        val overlay = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (overlay.isLocked) return
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ) { it.copy(speedCurve = curve) }
            .onSuccess(::previewAndSync)
    }

    fun commitOverlaySpeedCurve(overlayId: String, curve: List<SpeedPoint>) {
        val store = historyStore ?: return
        val overlay = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (overlay.isLocked) {
            _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to change speed.") }
            return
        }
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ) { it.copy(speedCurve = curve) }
            .onSuccess { commitAndSync(it) }
    }

    fun applyOverlayQuickSpeed(overlayId: String, multiplier: Float) {
        commitOverlaySpeedCurve(overlayId, SpeedPoint.defaultCurve(multiplier))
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
        val existingOverlays = store.currentProject.videoOverlays
        val count = existingOverlays.size + 1
        val offsetShift = ((count - 1) % 4) * 0.06f
        val lane = nextAvailableLane(
            items = existingOverlays,
            startMs = startMs,
            endMs = startMs + sourceDur,
            laneOf = { it.trackLane },
            rangeOf = {
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(it)
                it.timelineStartMs to (it.timelineStartMs + effDur)
            }
        )
        val nextZ = (existingOverlays.maxOfOrNull { it.zIndex } ?: -1) + 1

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
            volume = 0.85f,
            zIndex = nextZ,
            trackLane = lane
        )

        val updated = updateVideoOverlay.addOverlay(
            project = store.currentProject,
            overlay = overlay,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                showOverlayPickerModal = false,
                selectedClipId = null,
                selectedOverlayId = overlay.id,
                selectedTextLayerId = null,
                selectedAudioClipId = null,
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
        if (overlay.isLocked) return
        val clampedX = offsetXNorm.coerceIn(0.05f, 0.95f)
        val clampedY = offsetYNorm.coerceIn(0.05f, 0.95f)
        val clampedScale = scale.coerceIn(VideoOverlay.MIN_SCALE, VideoOverlay.MAX_SCALE)

        val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
        val timeOffsetMs = (playbackState.value.positionMs - overlay.timelineStartMs)
            .coerceIn(0L, effDur)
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
        val currentOv = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (currentOv.isLocked) return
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
        val currentOv = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (currentOv.isLocked) {
            _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to edit.") }
            return
        }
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
        val ov = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (ov.isLocked) {
            _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to apply filter.") }
            return
        }
        updateVideoOverlay.updateOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ) { target ->
            target.copy(
                lutFilter = filter,
                lutIntensity = if (filter == LutFilter.NONE) 0f else target.lutIntensity.coerceAtLeast(0.75f)
            )
        }.onSuccess { updated ->
            commitAndSync(updated)
        }
    }

    fun previewOverlayTrim(overlayId: String, newTrimStartMs: Long?, newTrimEndMs: Long?) {
        val store = historyStore ?: return
        val ov = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (ov.isLocked) return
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
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun previewMoveVideoOverlay(overlayId: String, newTimelineStartMs: Long, laneDirection: Int = 0) {
        val store = historyStore ?: return
        val project = store.currentProject
        val targetOv = project.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (targetOv.isLocked) return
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
                rangeOf = {
                    val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(it)
                    it.timelineStartMs to (it.timelineStartMs + effDur)
                },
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
            _uiState.update {
                it.copy(
                    selectedClipId = null,
                    selectedOverlayId = copyId,
                    selectedTextLayerId = null,
                    selectedAudioClipId = null
                )
            }
            commitAndSync(updated)
        }
    }

    fun deleteVideoOverlay(overlayId: String) {
        val store = historyStore ?: return
        val ov = store.currentProject.videoOverlays.firstOrNull { it.id == overlayId } ?: return
        if (ov.isLocked) {
            _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to delete.") }
            return
        }
        updateVideoOverlay.deleteOverlay(
            project = store.currentProject,
            overlayId = overlayId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            if (_uiState.value.selectedOverlayId == overlayId) {
                _uiState.update { it.copy(selectedOverlayId = null) }
            }
            commitAndSync(updated)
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
        val currentProject = store.currentProject
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(currentProject).coerceAtLeast(2_000L)
        val startMs = playbackState.value.positionMs.coerceIn(0L, (totalMs - TextLayer.MIN_DURATION_MS).coerceAtLeast(0L))
        val endMs = (startMs + 4_000L).coerceAtMost(totalMs).coerceAtLeast(startMs + TextLayer.MIN_DURATION_MS)
        val overlappingCount = currentProject.textLayers.count { it.startMs < endMs && startMs < it.endMs }
        val lane = nextAvailableLane(
            items = currentProject.textLayers,
            startMs = startMs,
            endMs = endMs,
            laneOf = { it.trackLane },
            rangeOf = { it.startMs to it.endMs }
        )
        val ySlots = floatArrayOf(0.50f, 0.36f, 0.64f, 0.24f, 0.76f)
        val offsetY = ySlots[overlappingCount % ySlots.size]
        val newLayer = TextLayer(
            id = nextId("text"),
            text = "Title",
            startMs = startMs,
            endMs = endMs,
            offsetYNorm = offsetY,
            trackLane = lane
        )
        val updated = updateTextLayer.addTextLayer(
            project = currentProject,
            layer = newLayer,
            updatedAtEpochMs = nowEpochMs()
        )
        commitAndSync(updated)
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = newLayer.id,
                selectedAudioClipId = null,
                editingTextLayerId = newLayer.id,
                keyframeTargetType = KeyframeTargetType.TEXT
            )
        }
    }

    fun openTextContentEditor(layerId: String) {
        val layer = historyStore?.currentProject?.textLayers?.firstOrNull { it.id == layerId }
        if (layer?.isLocked == true) {
            _uiState.update {
                it.copy(
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedTextLayerId = layerId,
                    selectedAudioClipId = null,
                    errorMessage = "Text is locked. Unlock it to edit."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = layerId,
                selectedAudioClipId = null,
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
        if (layer.isLocked) return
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
        val current = store.currentProject.textLayers.firstOrNull { it.id == layerId } ?: return
        if (current.isLocked) return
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
        val target = project.textLayers.firstOrNull { it.id == layerId } ?: return
        if (target.isLocked) return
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
        val current = store.currentProject.textLayers.firstOrNull { it.id == layerId } ?: return
        if (current.isLocked) return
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
        val current = historyStore?.currentProject?.textLayers?.firstOrNull { it.id == layerId } ?: return
        if (current.isLocked) {
            _uiState.update { it.copy(errorMessage = "Text is locked. Unlock it to edit.") }
            return
        }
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

    fun saveCurrentLayerAsStyle(name: String) {
        val repo = textStyleRepository ?: return
        val layer = _uiState.value.selectedTextLayer ?: return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val now = nowEpochMs()
        val style = SavedTextStyle(
            id = generateUuidV4(),
            name = trimmed.take(120),
            fontId = layer.fontId,
            fontSizeSp = layer.fontSizeSp,
            letterSpacingEm = layer.letterSpacingEm,
            lineHeightMultiplier = layer.lineHeightMultiplier,
            alignment = layer.alignment,
            textColorArgb = layer.textColorArgb,
            borderColorArgb = layer.borderColorArgb,
            hasShadow = layer.hasShadow,
            opacity = layer.opacity,
            scale = layer.scale,
            defaultTrackLane = layer.trackLane,
            updatedAtEpochMs = now,
            isSynced = false
        )
        viewModelScope.launch {
            runCatching { repo.saveStyle(style) }
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Saved text style \"${style.name}\"") }
                    cloudSyncPort?.requestAutoSync()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to save text style") }
                }
        }
    }

    fun applySavedTextStyle(style: SavedTextStyle) {
        commitSelectedTextProperties { layer ->
            layer.copy(
                fontId = style.fontId,
                fontSizeSp = style.fontSizeSp,
                letterSpacingEm = style.letterSpacingEm,
                lineHeightMultiplier = style.lineHeightMultiplier,
                alignment = style.alignment,
                textColorArgb = style.textColorArgb,
                borderColorArgb = style.borderColorArgb,
                hasShadow = style.hasShadow,
                opacity = style.opacity,
                scale = style.scale
            )
        }
    }

    fun deleteSavedTextStyle(styleId: String) {
        val repo = textStyleRepository ?: return
        viewModelScope.launch {
            runCatching { repo.deleteStyle(styleId) }
                .onSuccess {
                    cloudSyncPort?.requestAutoSync()
                }
        }
    }

    fun transcribeAudioClipToText(
        audioId: String,
        captionMode: CloudCaptionMode = CloudCaptionMode.MULTI_LAYER,
        stylePreset: TextStylePreset? = null,
        savedStyleId: String? = null,
        languageMode: String = "auto"
    ) {
        startAudioToTextInternal(
            audioId = audioId,
            captionMode = captionMode,
            stylePreset = stylePreset,
            savedStyleId = savedStyleId,
            languageMode = languageMode,
            applyImmediately = true
        )
    }

    fun generateAutoCaptions(
        captionMode: CloudCaptionMode = CloudCaptionMode.MULTI_LAYER,
        stylePreset: TextStylePreset? = null,
        savedStyleId: String? = null,
        languageMode: String = "auto"
    ) {
        startAudioToTextInternal(
            audioId = null,
            captionMode = captionMode,
            stylePreset = stylePreset,
            savedStyleId = savedStyleId,
            languageMode = languageMode,
            applyImmediately = true
        )
    }

    fun startAudioToTextTranscription(audioId: String? = null) {
        val draft = _uiState.value.audioToTextDraft
        startAudioToTextInternal(
            audioId = audioId,
            captionMode = CloudCaptionMode.MULTI_LAYER,
            stylePreset = draft.defaultStylePreset,
            savedStyleId = draft.defaultSavedStyleId,
            languageMode = draft.languageMode,
            applyImmediately = false
        )
    }

    fun cancelAudioToTextTranscription() {
        transcriptionJob?.cancel()
        transcriptionJob = null
        _uiState.update { state ->
            state.copy(
                isAutoCaptionRunning = false,
                autoCaptionStatus = null,
                audioToTextDraft = state.audioToTextDraft.copy(
                    status = TranscriptionJobStatus.CANCELLED,
                    progressMessage = null,
                    errorMessage = "Transcription cancelled"
                )
            )
        }
    }

    fun retryAudioToTextTranscription() {
        if (_uiState.value.isAutoCaptionRunning) return
        startAudioToTextTranscription(audioId = lastAudioClipIdForRetry)
    }

    fun setAudioToTextLanguage(languageCode: String) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    languageMode = languageCode.ifBlank { "auto" }
                )
            )
        }
    }

    fun setAudioToTextApplicationMode(mode: TextApplicationMode) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    applicationMode = mode,
                    errorMessage = null
                )
            )
        }
    }

    fun setAudioToTextApplySelectedOnly(selectedOnly: Boolean) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    applySelectedOnly = selectedOnly
                )
            )
        }
    }

    fun setAudioToTextTargetTrackLane(lane: Int) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    targetTrackLane = lane.coerceIn(0, 5)
                )
            )
        }
    }

    fun setAudioToTextStylePreset(preset: TextStylePreset?) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    defaultStylePreset = preset,
                    defaultSavedStyleId = if (preset != null) null else state.audioToTextDraft.defaultSavedStyleId
                )
            )
        }
    }

    fun setAudioToTextSavedStyleId(styleId: String?) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(
                    defaultSavedStyleId = styleId,
                    defaultStylePreset = if (styleId != null) null else state.audioToTextDraft.defaultStylePreset
                )
            )
        }
    }

    fun setAudioToTextCaptionAnimation(anim: CaptionAnimationStyle) {
        _uiState.update { state ->
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(captionAnimation = anim)
            )
        }
    }

    fun updateTranscriptionSegmentText(segmentId: String, newText: String) {
        _uiState.update { state ->
            val updatedSegments = state.audioToTextDraft.segments.map { seg ->
                if (seg.id == segmentId) seg.copy(text = newText) else seg
            }
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(segments = updatedSegments)
            )
        }
    }

    fun toggleTranscriptionSegmentSelected(segmentId: String) {
        _uiState.update { state ->
            val updatedSegments = state.audioToTextDraft.segments.map { seg ->
                if (seg.id == segmentId) seg.copy(isSelected = !seg.isSelected) else seg
            }
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(segments = updatedSegments)
            )
        }
    }

    fun selectAllTranscriptionSegments(selectAll: Boolean) {
        _uiState.update { state ->
            val updatedSegments = state.audioToTextDraft.segments.map { it.copy(isSelected = selectAll) }
            state.copy(
                audioToTextDraft = state.audioToTextDraft.copy(segments = updatedSegments)
            )
        }
    }

    fun applyAudioToTextDraft() {
        val store = historyStore ?: return
        val draft = _uiState.value.audioToTextDraft
        val savedStyle = draft.defaultSavedStyleId?.let { id ->
            _uiState.value.savedTextStyles.firstOrNull { it.id == id }
        }
        val builtResult = buildTextLayersFromTranscription.buildLayers(
            segments = draft.segments,
            mode = draft.applicationMode,
            applySelectedOnly = draft.applySelectedOnly,
            targetTrackLane = draft.targetTrackLane,
            stylePreset = draft.defaultStylePreset,
            savedStyle = savedStyle,
            captionAnimation = draft.captionAnimation
        )
        builtResult.onSuccess { newLayers ->
            val updatedProject = store.currentProject.copy(
                textLayers = store.currentProject.textLayers + newLayers,
                updatedAtEpochMs = nowEpochMs()
            )
            val firstLayer = newLayers.firstOrNull()
            commitAndSync(updatedProject)
            flushSave(updatedProject, markConfirmed = false)
            _uiState.update { state ->
                state.copy(
                    activeTool = EditorTool.Text(TextSubTab.STYLE),
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedAudioClipId = null,
                    selectedTextLayerId = firstLayer?.id,
                    selectedTextLayerIds = firstLayer?.let { setOf(it.id) } ?: emptySet(),
                    keyframeTargetType = KeyframeTargetType.TEXT,
                    audioToTextDraft = state.audioToTextDraft.copy(errorMessage = null),
                    statusMessage = "Applied ${newLayers.size} text layer(s) (${draft.applicationMode.displayName})"
                )
            }
            if (firstLayer != null) {
                val pos = playbackState.value.positionMs
                if (pos !in firstLayer.startMs..firstLayer.endMs) {
                    seekTo(firstLayer.startMs)
                }
            }
        }.onFailure { err ->
            val msg = err.message ?: "Unable to apply transcription layers"
            _uiState.update { state ->
                state.copy(
                    errorMessage = msg,
                    audioToTextDraft = state.audioToTextDraft.copy(errorMessage = msg)
                )
            }
        }
    }

    private fun startAudioToTextInternal(
        audioId: String?,
        captionMode: CloudCaptionMode,
        stylePreset: TextStylePreset?,
        savedStyleId: String?,
        languageMode: String,
        applyImmediately: Boolean
    ) {
        if (_uiState.value.isAutoCaptionRunning || transcriptionJob?.isActive == true) return
        val store = historyStore ?: return

        val explicitAudio = audioId?.let { id ->
            store.currentProject.audioClips.firstOrNull { it.id == id } ?: run {
                _uiState.update { it.copy(errorMessage = "Selected audio track was not found") }
                return
            }
        }
        val activeAudio = explicitAudio ?: _uiState.value.selectedAudioClip
        if (activeAudio != null) {
            lastAudioClipIdForRetry = activeAudio.id
            launchAudioToTextPipeline(
                sourceLabel = activeAudio.title,
                sourceId = activeAudio.id,
                captionMode = captionMode,
                stylePreset = stylePreset,
                savedStyleId = savedStyleId,
                languageMode = languageMode,
                applyImmediately = applyImmediately,
                prepareAudio = {
                    AudioTranscriptionSource(
                        audioUri = activeAudio.assetPath,
                        timelineOffsetMs = activeAudio.startMs,
                        sourceWindowStartMs = activeAudio.sourceStartMs,
                        sourceWindowDurationMs = activeAudio.durationMs
                    )
                }
            )
            return
        }

        val extractor = audioExtractor ?: run {
            _uiState.update { it.copy(errorMessage = "Audio extractor unavailable on this device") }
            return
        }
        val selectedOverlay = _uiState.value.selectedOverlay
        if (selectedOverlay != null) {
            lastAudioClipIdForRetry = null
            val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(selectedOverlay)
            launchAudioToTextPipeline(
                sourceLabel = selectedOverlay.title,
                sourceId = selectedOverlay.id,
                captionMode = captionMode,
                stylePreset = stylePreset,
                savedStyleId = savedStyleId,
                languageMode = languageMode,
                applyImmediately = applyImmediately,
                initialStatus = "Extracting audio from overlay...",
                prepareAudio = {
                    val extracted = extractor.extractAudioFromVideo(
                        sourceUri = selectedOverlay.sourceUri,
                        outputId = "ai_ov_${nowEpochMs()}",
                        title = "${selectedOverlay.title} Audio"
                    ).getOrThrow()
                    AudioTranscriptionSource(
                        audioUri = extracted.audioUri,
                        timelineOffsetMs = selectedOverlay.timelineStartMs,
                        sourceWindowStartMs = selectedOverlay.trimStartMs,
                        sourceWindowDurationMs = selectedOverlay.trimmedDurationMs,
                        effectiveWindowDurationMs = effDur
                    )
                }
            )
            return
        }
        val targetClip = _uiState.value.selectedClip ?: store.currentProject.clips.firstOrNull()
        if (targetClip == null) {
            _uiState.update { it.copy(errorMessage = "Add a video or audio clip before generating captions") }
            return
        }

        lastAudioClipIdForRetry = null
        val effClipDur = evaluateSpeedCurve.calculateEffectiveDurationMs(targetClip)
        launchAudioToTextPipeline(
            sourceLabel = "Video Clip ${targetClip.id}",
            sourceId = targetClip.id,
            captionMode = captionMode,
            stylePreset = stylePreset,
            savedStyleId = savedStyleId,
            languageMode = languageMode,
            applyImmediately = applyImmediately,
            initialStatus = "Extracting audio from video...",
            prepareAudio = {
                val extracted = extractor.extractAudioFromVideo(
                    sourceUri = targetClip.sourceUri,
                    outputId = "ai_cap_${nowEpochMs()}",
                    title = "Auto Caption Audio"
                )
                if (extracted.isSuccess) {
                    AudioTranscriptionSource(
                        audioUri = extracted.getOrThrow().audioUri,
                        timelineOffsetMs = targetClip.timelineStartMs,
                        sourceWindowStartMs = targetClip.trimStartMs,
                        sourceWindowDurationMs = targetClip.sourceTrimmedDurationMs,
                        effectiveWindowDurationMs = effClipDur
                    )
                } else {
                    val fallbackAudio = store.currentProject.audioClips.firstOrNull()
                        ?: throw extracted.exceptionOrNull()!!
                    AudioTranscriptionSource(
                        audioUri = fallbackAudio.assetPath,
                        timelineOffsetMs = fallbackAudio.startMs,
                        sourceWindowStartMs = fallbackAudio.sourceStartMs,
                        sourceWindowDurationMs = fallbackAudio.durationMs
                    )
                }
            }
        )
    }

    private data class AudioTranscriptionSource(
        val audioUri: String,
        val timelineOffsetMs: Long,
        val sourceWindowStartMs: Long,
        val sourceWindowDurationMs: Long?,
        val effectiveWindowDurationMs: Long? = sourceWindowDurationMs
    )

    private fun launchAudioToTextPipeline(
        sourceLabel: String = "",
        sourceId: String? = null,
        captionMode: CloudCaptionMode,
        stylePreset: TextStylePreset?,
        savedStyleId: String?,
        languageMode: String,
        applyImmediately: Boolean = true,
        initialStatus: String = "Preparing audio for transcription...",
        prepareAudio: suspend () -> AudioTranscriptionSource
    ) {
        val store = historyStore ?: return
        val canUseCloud = autoCaptionPort != null &&
            localMediaReader != null &&
            (cloudAuthPort == null || cloudAuthPort.sessionState.value != null)

        val offlineEngine = offlineCaptionPort
        if (!canUseCloud && offlineEngine == null) {
            val msg = when {
                autoCaptionPort != null && cloudAuthPort?.sessionState?.value == null ->
                    "Sign in via Google on the Projects screen to run Cloud AI Auto Captions"
                localMediaReader == null -> "Local media reader unavailable"
                else -> "Auto Caption service unavailable"
            }
            _uiState.update { state ->
                state.copy(
                    errorMessage = msg,
                    audioToTextDraft = state.audioToTextDraft.copy(
                        status = TranscriptionJobStatus.FAILED,
                        errorMessage = msg
                    )
                )
            }
            return
        }

        transcriptionJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isAutoCaptionRunning = true,
                    autoCaptionStatus = initialStatus,
                    errorMessage = null,
                    audioToTextDraft = state.audioToTextDraft.copy(
                        sourceLabel = sourceLabel,
                        sourceId = sourceId,
                        languageMode = languageMode,
                        status = TranscriptionJobStatus.PREPARING_AUDIO,
                        progressMessage = initialStatus,
                        errorMessage = null
                    )
                )
            }

            if (canUseCloud) {
                val reader = localMediaReader!!
                val captionService = autoCaptionPort!!
                val result = runCatching {
                    val source = prepareAudio()
                    _uiState.update { state ->
                        state.copy(
                            autoCaptionStatus = "Reading audio track...",
                            audioToTextDraft = state.audioToTextDraft.copy(
                                status = TranscriptionJobStatus.PROCESSING,
                                progressMessage = "Reading audio track..."
                            )
                        )
                    }
                    val bytes = reader.readBytes(source.audioUri).getOrThrow()
                    val (fileName, contentType) = inferAudioUploadMeta(source.audioUri)

                    val job = captionService.generateCaptionsFromAudio(
                        audioBytes = bytes,
                        fileName = fileName,
                        contentType = contentType,
                        projectId = store.currentProject.id,
                        languageMode = languageMode,
                        captionMode = captionMode,
                        stylePreset = stylePreset?.id,
                        textStyleId = savedStyleId,
                        onStatusUpdate = { status ->
                            _uiState.update { state ->
                                state.copy(
                                    autoCaptionStatus = status,
                                    audioToTextDraft = state.audioToTextDraft.copy(
                                        status = TranscriptionJobStatus.PROCESSING,
                                        progressMessage = status
                                    )
                                )
                            }
                        }
                    ).getOrThrow()

                    val timelineJson = job.engineTimelineJson
                        ?: error("Transcription finished without caption timeline JSON")

                    val parsed = applyEngineTimeline.parseResponse(timelineJson)
                    val alignedSegments = if (parsed.isSuccess) {
                        val response = parsed.getOrThrow()
                        val rawSegments = if (response.segments.isNotEmpty()) {
                            response.segments
                        } else {
                            deriveSegmentsFromResponseLayers(response.textLayers)
                        }
                        alignSegmentsToSource(
                            segments = rawSegments,
                            timelineOffsetMs = source.timelineOffsetMs,
                            sourceWindowStartMs = source.sourceWindowStartMs,
                            sourceWindowDurationMs = source.sourceWindowDurationMs,
                            effectiveWindowDurationMs = source.effectiveWindowDurationMs
                        )
                    } else {
                        emptyList()
                    }

                    if (!applyImmediately) {
                        return@runCatching Triple(
                            store.currentProject,
                            0 to null as String?,
                            Triple(job.detectedLanguage, alignedSegments, "whisper-cloud")
                        )
                    }

                    val beforeIds = store.currentProject.textLayers.mapTo(mutableSetOf()) { it.id }
                    val updated = if (parsed.isSuccess) {
                        val response = parsed.getOrThrow()
                        val alignedLayers = alignGeneratedTextLayers(
                            layers = response.textLayers,
                            timelineOffsetMs = source.timelineOffsetMs,
                            sourceWindowStartMs = source.sourceWindowStartMs,
                            sourceWindowDurationMs = source.sourceWindowDurationMs,
                            effectiveWindowDurationMs = source.effectiveWindowDurationMs
                        )
                        applyEngineTimeline.applyToProject(
                            project = store.currentProject,
                            response = response.copy(textLayers = alignedLayers),
                            mode = EngineApplyMode.MERGE,
                            updatedAtEpochMs = nowEpochMs()
                        ).getOrThrow()
                    } else {
                        applyEngineTimeline.applyJsonToProject(
                            project = store.currentProject,
                            rawJson = timelineJson,
                            mode = EngineApplyMode.MERGE,
                            updatedAtEpochMs = nowEpochMs()
                        ).getOrThrow()
                    }
                    val firstNewId = updated.textLayers.firstOrNull { it.id !in beforeIds }?.id
                        ?: updated.textLayers.lastOrNull()?.id
                    val addedCount = (updated.textLayers.size - beforeIds.size).coerceAtLeast(0)
                    Triple(
                        updated,
                        addedCount to firstNewId,
                        Triple(job.detectedLanguage, alignedSegments, "whisper-cloud")
                    )
                }

                result.onSuccess { (updated, countAndId, meta) ->
                    val (addedCount, firstNewId) = countAndId
                    val (lang, segments, engine) = meta
                    val hasWords = segments.any { it.hasWordTimestamps && it.words.isNotEmpty() }
                    if (applyImmediately) {
                        _uiState.update { state ->
                            state.copy(
                                isAutoCaptionRunning = false,
                                autoCaptionStatus = null,
                                activeTool = EditorTool.Text(TextSubTab.STYLE),
                                selectedClipId = null,
                                selectedOverlayId = null,
                                selectedAudioClipId = null,
                                selectedTextLayerId = firstNewId ?: state.selectedTextLayerId,
                                selectedTextLayerIds = firstNewId?.let { setOf(it) } ?: state.selectedTextLayerIds,
                                audioToTextDraft = state.audioToTextDraft.copy(
                                    status = TranscriptionJobStatus.COMPLETED,
                                    progressMessage = null,
                                    errorMessage = null,
                                    detectedLanguage = lang,
                                    engineUsed = engine,
                                    segments = segments,
                                    hasWordLevelTimestamps = hasWords
                                ),
                                statusMessage = "Applied $addedCount AI caption layer(s) to text timeline${lang?.let { l -> " ($l)" } ?: ""}"
                            )
                        }
                        commitAndSync(updated)
                        flushSave(updated, markConfirmed = false)
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isAutoCaptionRunning = false,
                                autoCaptionStatus = null,
                                audioToTextDraft = state.audioToTextDraft.copy(
                                    status = TranscriptionJobStatus.COMPLETED,
                                    progressMessage = null,
                                    errorMessage = null,
                                    detectedLanguage = lang,
                                    engineUsed = engine,
                                    segments = segments,
                                    hasWordLevelTimestamps = hasWords
                                ),
                                statusMessage = if (segments.isNotEmpty()) {
                                    "Transcribed ${segments.size} segment(s)${lang?.let { l -> " ($l)" } ?: ""}. Review and apply to timeline."
                                } else {
                                    "No speech detected in audio"
                                }
                            )
                        }
                    }
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    val msg = err.message ?: "AI Auto Caption failed"
                    _uiState.update { state ->
                        state.copy(
                            isAutoCaptionRunning = false,
                            autoCaptionStatus = null,
                            errorMessage = msg,
                            audioToTextDraft = state.audioToTextDraft.copy(
                                status = TranscriptionJobStatus.FAILED,
                                progressMessage = null,
                                errorMessage = msg
                            )
                        )
                    }
                }
            } else if (offlineEngine != null) {
                val result = runCatching {
                    val source = prepareAudio()
                    _uiState.update { state ->
                        state.copy(
                            audioToTextDraft = state.audioToTextDraft.copy(
                                status = TranscriptionJobStatus.PROCESSING
                            )
                        )
                    }
                    val transcription = offlineEngine.transcribeOffline(
                        sourceUri = source.audioUri,
                        sourceStartMs = source.sourceWindowStartMs,
                        sourceDurationMs = source.sourceWindowDurationMs,
                        languageMode = languageMode,
                        onStatusUpdate = { status ->
                            _uiState.update { state ->
                                state.copy(
                                    autoCaptionStatus = status,
                                    audioToTextDraft = state.audioToTextDraft.copy(
                                        status = TranscriptionJobStatus.PROCESSING,
                                        progressMessage = status
                                    )
                                )
                            }
                        }
                    ).getOrThrow()

                    val now = nowEpochMs()
                    val segments = transcription.segments.mapIndexed { idx, seg ->
                        val absStart = source.timelineOffsetMs + seg.startMs
                        val absEnd = (source.timelineOffsetMs + seg.endMs).coerceAtLeast(absStart + TextLayer.MIN_DURATION_MS)
                        val shiftedWords = seg.words.mapIndexed { wIdx, w ->
                            CaptionWord(
                                id = "cap_${now}_${idx}_w_$wIdx",
                                text = w.text,
                                startMs = source.timelineOffsetMs + w.startMs,
                                endMs = (source.timelineOffsetMs + w.endMs).coerceAtLeast(source.timelineOffsetMs + w.startMs + 40L)
                            )
                        }
                        TranscriptionSegmentItem(
                            id = "seg_${now}_$idx",
                            text = seg.text,
                            startMs = absStart,
                            endMs = absEnd,
                            words = shiftedWords,
                            hasWordTimestamps = shiftedWords.isNotEmpty()
                        )
                    }

                    if (!applyImmediately) {
                        return@runCatching Triple(
                            store.currentProject,
                            0 to null as String?,
                            Triple(transcription.languageCode, segments, transcription.engineUsed)
                        )
                    }

                    val style = stylePreset ?: TextStylePreset.BOLD_HEADLINE
                    val generatedLayers = segments.mapIndexed { idx, seg ->
                        TextLayer(
                            id = "cap_${now}_$idx",
                            text = seg.text,
                            startMs = seg.startMs,
                            endMs = seg.endMs,
                            fontId = style.fontId,
                            fontSizeSp = 26f,
                            textColorArgb = style.textColorArgb,
                            borderColorArgb = style.borderColorArgb,
                            hasShadow = style.hasShadow,
                            offsetXNorm = 0.5f,
                            offsetYNorm = 0.78f,
                            words = seg.words,
                            captionAnimation = CaptionAnimationStyle.KARAOKE_POP,
                            highlightColorArgb = 0xFFFFDF36
                        )
                    }
                    val updated = store.currentProject.copy(
                        textLayers = store.currentProject.textLayers + generatedLayers,
                        updatedAtEpochMs = now
                    )
                    Triple(
                        updated,
                        generatedLayers.size to generatedLayers.firstOrNull()?.id,
                        Triple(transcription.languageCode, segments, transcription.engineUsed)
                    )
                }

                result.onSuccess { (updated, countAndId, meta) ->
                    val (addedCount, firstNewId) = countAndId
                    val (lang, segments, engine) = meta
                    val hasWords = segments.any { it.hasWordTimestamps && it.words.isNotEmpty() }
                    if (applyImmediately) {
                        val finalProject = commitProjectMutation(updated, persistImmediately = true)
                        val firstLayer = finalProject.textLayers.firstOrNull { it.id == firstNewId }
                        _uiState.update { state ->
                            state.copy(
                                isAutoCaptionRunning = false,
                                autoCaptionStatus = null,
                                activeTool = EditorTool.Text(TextSubTab.STYLE),
                                selectedClipId = null,
                                selectedOverlayId = null,
                                selectedAudioClipId = null,
                                selectedTextLayerId = firstLayer?.id,
                                selectedTextLayerIds = firstLayer?.let { setOf(it.id) } ?: emptySet(),
                                audioToTextDraft = state.audioToTextDraft.copy(
                                    status = TranscriptionJobStatus.COMPLETED,
                                    progressMessage = null,
                                    errorMessage = null,
                                    detectedLanguage = lang,
                                    engineUsed = engine,
                                    segments = segments,
                                    hasWordLevelTimestamps = hasWords
                                ),
                                statusMessage = if (addedCount > 0) {
                                    "Generated $addedCount offline word-level captions ($lang)"
                                } else {
                                    "No speech detected in audio"
                                }
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isAutoCaptionRunning = false,
                                autoCaptionStatus = null,
                                audioToTextDraft = state.audioToTextDraft.copy(
                                    status = TranscriptionJobStatus.COMPLETED,
                                    progressMessage = null,
                                    errorMessage = null,
                                    detectedLanguage = lang,
                                    engineUsed = engine,
                                    segments = segments,
                                    hasWordLevelTimestamps = hasWords
                                ),
                                statusMessage = if (segments.isNotEmpty()) {
                                    "Transcribed ${segments.size} segment(s) ($lang). Review and apply to timeline."
                                } else {
                                    "No speech detected in audio"
                                }
                            )
                        }
                    }
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    val msg = err.message ?: "Offline transcription failed"
                    _uiState.update { state ->
                        state.copy(
                            isAutoCaptionRunning = false,
                            autoCaptionStatus = null,
                            errorMessage = msg,
                            audioToTextDraft = state.audioToTextDraft.copy(
                                status = TranscriptionJobStatus.FAILED,
                                progressMessage = null,
                                errorMessage = msg
                            )
                        )
                    }
                }
            }
        }
    }

    private fun deriveSegmentsFromResponseLayers(layers: List<TextLayer>): List<TranscriptionSegmentItem> {
        if (layers.isEmpty()) return emptyList()
        val sentenceLayers = layers.filter { it.id.startsWith("whisper_s_") || it.trackLane == 0 }
            .ifEmpty { layers }
            .sortedBy { it.startMs }
        val wordLayers = layers.filter { it.id.startsWith("whisper_w_") }
        return sentenceLayers.mapIndexed { idx, layer ->
            val matchingWords = if (layer.words.isNotEmpty()) {
                layer.words
            } else {
                wordLayers
                    .filter { it.startMs >= layer.startMs - 50L && it.endMs <= layer.endMs + 50L }
                    .mapIndexed { wIdx, wl ->
                        CaptionWord(
                            id = wl.id.ifBlank { "w_${idx}_$wIdx" },
                            text = wl.text,
                            startMs = wl.startMs,
                            endMs = wl.endMs
                        )
                    }
            }
            TranscriptionSegmentItem(
                id = layer.id.ifBlank { "seg_$idx" },
                text = layer.text,
                startMs = layer.startMs,
                endMs = layer.endMs,
                words = matchingWords,
                hasWordTimestamps = matchingWords.isNotEmpty()
            )
        }
    }

    private fun alignSegmentsToSource(
        segments: List<TranscriptionSegmentItem>,
        timelineOffsetMs: Long,
        sourceWindowStartMs: Long,
        sourceWindowDurationMs: Long?,
        effectiveWindowDurationMs: Long?
    ): List<TranscriptionSegmentItem> {
        if (segments.isEmpty()) return emptyList()
        val hasSpeedScale = sourceWindowDurationMs != null &&
            effectiveWindowDurationMs != null &&
            sourceWindowDurationMs > 0L &&
            effectiveWindowDurationMs != sourceWindowDurationMs
        if (timelineOffsetMs == 0L && sourceWindowStartMs == 0L && sourceWindowDurationMs == null && !hasSpeedScale) {
            return segments
        }
        val windowEndMs = sourceWindowDurationMs?.let { sourceWindowStartMs + it }
        val inWindow = if (windowEndMs != null) {
            segments.filter { it.endMs > sourceWindowStartMs && it.startMs < windowEndMs }
        } else {
            segments
        }
        val selected = inWindow.ifEmpty { segments }
        val timeScale = if (hasSpeedScale) {
            effectiveWindowDurationMs!!.toDouble() / sourceWindowDurationMs!!.toDouble()
        } else {
            1.0
        }
        return selected.map { seg ->
            val relStart = ((seg.startMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
            val relEndRaw = ((seg.endMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
                .coerceAtLeast(relStart + 80L)
            val clampLimit = effectiveWindowDurationMs ?: sourceWindowDurationMs
            val relEnd = if (clampLimit != null && inWindow.isNotEmpty()) {
                relEndRaw.coerceAtMost(clampLimit).coerceAtLeast(relStart + 80L)
            } else {
                relEndRaw
            }
            val alignedWords = seg.words.map { w ->
                val wStart = ((w.startMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
                val wEnd = ((w.endMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
                    .coerceAtLeast(wStart + 40L)
                w.copy(
                    startMs = timelineOffsetMs + wStart,
                    endMs = timelineOffsetMs + wEnd
                )
            }
            seg.copy(
                startMs = timelineOffsetMs + relStart,
                endMs = timelineOffsetMs + relEnd,
                words = alignedWords
            )
        }
    }

    private fun alignGeneratedTextLayers(
        layers: List<TextLayer>,
        timelineOffsetMs: Long,
        sourceWindowStartMs: Long,
        sourceWindowDurationMs: Long?,
        effectiveWindowDurationMs: Long? = sourceWindowDurationMs
    ): List<TextLayer> {
        if (layers.isEmpty()) return emptyList()
        val hasSpeedScale = sourceWindowDurationMs != null &&
            effectiveWindowDurationMs != null &&
            sourceWindowDurationMs > 0L &&
            effectiveWindowDurationMs != sourceWindowDurationMs
        if (timelineOffsetMs == 0L && sourceWindowStartMs == 0L && sourceWindowDurationMs == null && !hasSpeedScale) {
            return layers
        }
        val windowEndMs = sourceWindowDurationMs?.let { sourceWindowStartMs + it }
        val inWindow = if (windowEndMs != null) {
            layers.filter { it.endMs > sourceWindowStartMs && it.startMs < windowEndMs }
        } else {
            layers
        }
        val selected = inWindow.ifEmpty { layers }
        val timeScale = if (hasSpeedScale) {
            effectiveWindowDurationMs!!.toDouble() / sourceWindowDurationMs!!.toDouble()
        } else {
            1.0
        }
        return selected.map { layer ->
            val relStartRaw = ((layer.startMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
            val relEndScaled = ((layer.endMs - sourceWindowStartMs).coerceAtLeast(0L) * timeScale).toLong()
            val relEndRaw = relEndScaled.coerceAtLeast(relStartRaw + 80L)
            val clampLimit = effectiveWindowDurationMs ?: sourceWindowDurationMs
            val relEnd = if (clampLimit != null && inWindow.isNotEmpty()) {
                relEndRaw.coerceAtMost(clampLimit).coerceAtLeast(relStartRaw + 80L)
            } else {
                relEndRaw
            }
            layer.copy(
                startMs = timelineOffsetMs + relStartRaw,
                endMs = timelineOffsetMs + relEnd
            )
        }
    }

    private fun inferAudioUploadMeta(uri: String): Pair<String, String> = when {
        uri.endsWith(".wav", ignoreCase = true) -> "audio.wav" to "audio/wav"
        uri.endsWith(".mp3", ignoreCase = true) -> "audio.mp3" to "audio/mpeg"
        uri.endsWith(".ogg", ignoreCase = true) -> "audio.ogg" to "audio/ogg"
        uri.endsWith(".aac", ignoreCase = true) -> "audio.aac" to "audio/aac"
        else -> "audio.m4a" to "audio/mp4"
    }

    private fun generateUuidV4(): String {
        val hex = "0123456789abcdef"
        val bytes = ByteArray(16) { kotlin.random.Random.nextInt(256).toByte() }
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val sb = StringBuilder(36)
        bytes.forEachIndexed { idx, b ->
            if (idx == 4 || idx == 6 || idx == 8 || idx == 10) sb.append('-')
            val v = b.toInt() and 0xFF
            sb.append(hex[v ushr 4])
            sb.append(hex[v and 0x0F])
        }
        return sb.toString()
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
            _uiState.update {
                it.copy(
                    selectedClipId = null,
                    selectedOverlayId = null,
                    selectedTextLayerId = copyId,
                    selectedAudioClipId = null
                )
            }
            commitAndSync(updated)
        }
    }

    fun deleteTextLayer(layerId: String) {
        val store = historyStore ?: return
        val layer = store.currentProject.textLayers.firstOrNull { it.id == layerId } ?: return
        if (layer.isLocked) {
            _uiState.update { it.copy(errorMessage = "Text is locked. Unlock it to delete.") }
            return
        }
        updateTextLayer.deleteTextLayer(
            project = store.currentProject,
            layerId = layerId,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            if (_uiState.value.selectedTextLayerId == layerId) {
                _uiState.update { it.copy(selectedTextLayerId = null) }
            }
            commitAndSync(updated)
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

        val lane = nextAvailableLane(
            items = store.currentProject.audioClips,
            startMs = startMs,
            endMs = endMs,
            laneOf = { it.trackLane },
            rangeOf = { it.startMs to it.endMs }
        )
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
            isSfx = item.isSfx,
            trackLane = lane
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + clip,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedAudioClipId = clip.id
            )
        }
        commitAndSync(updated, busyLabel = "Loading audio asset...")
    }

    fun addDeviceAudioItem(item: LocalAudioItem) {
        val store = historyStore ?: return
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(store.currentProject).coerceAtLeast(1_000L)
        val startMs = playbackState.value.positionMs.coerceIn(0L, (totalMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L))
        val sourceDur = item.durationMs.coerceAtLeast(AudioClip.MIN_DURATION_MS)
        val defaultSpan = minOf(sourceDur, (totalMs - startMs).coerceAtLeast(AudioClip.MIN_DURATION_MS))
        val endMs = (startMs + defaultSpan).coerceAtLeast(startMs + AudioClip.MIN_DURATION_MS)

        val lane = nextAvailableLane(
            items = store.currentProject.audioClips,
            startMs = startMs,
            endMs = endMs,
            laneOf = { it.trackLane },
            rangeOf = { it.startMs to it.endMs }
        )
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
            isSfx = false,
            trackLane = lane
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + clip,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedAudioClipId = clip.id
            )
        }
        commitAndSync(updated, busyLabel = "Importing audio file...")
    }

    fun previewAudioVolume(audioId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        previewAudioProperties(audioId) { it.copy(volume = clamped, isMuted = clamped <= 0.001f) }
    }

    fun previewAudioProperties(audioId: String, transform: (AudioClip) -> AudioClip) {
        val store = historyStore ?: return
        val target = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (target.isLocked) return
        val previewed = updateAudioInProject(store.currentProject, audioId, transform)
        previewAndSync(previewed)
    }

    fun commitAudioProperties(audioId: String, transform: (AudioClip) -> AudioClip) {
        val store = historyStore ?: return
        val target = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (target.isLocked) {
            _uiState.update { it.copy(errorMessage = "Audio is locked. Unlock it to edit.") }
            return
        }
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
        val target = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (target.isLocked) {
            _uiState.update { it.copy(errorMessage = "Audio is locked. Unlock it to edit.") }
            return
        }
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
        val target = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (target.isLocked) {
            _uiState.update { it.copy(errorMessage = "Audio is locked. Unlock it to mute/unmute.") }
            return
        }
        val updated = updateAudioInProject(store.currentProject, audioId) { clip ->
            val nextMuted = !clip.isMuted
            clip.copy(
                isMuted = nextMuted,
                volume = if (!nextMuted && clip.volume <= 0.01f) 0.8f else clip.volume
            )
        }
        commitAndSync(updated)
    }

    fun duplicateAudioClip(audioId: String) {
        val store = historyStore ?: return
        val original = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        val copy = original.copy(
            id = nextId("audio"),
            title = "${original.title} Copy",
            isLocked = false
        )
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips + copy,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedAudioClipId = copy.id
            )
        }
        commitAndSync(updated)
    }

    fun previewAudioTrim(audioId: String, newStartMs: Long?, newEndMs: Long?) {
        val store = historyStore ?: return
        val current = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (current.isLocked) return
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
        val current = project.audioClips.firstOrNull { it.id == audioId } ?: return
        if (current.isLocked) return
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
        val current = store.currentProject.audioClips.firstOrNull { it.id == audioId } ?: return
        if (current.isLocked) {
            _uiState.update { it.copy(errorMessage = "Audio is locked. Unlock it to delete.") }
            return
        }
        val updated = store.currentProject.copy(
            audioClips = store.currentProject.audioClips.filterNot { it.id == audioId },
            updatedAtEpochMs = nowEpochMs()
        )
        if (_uiState.value.selectedAudioClipId == audioId) {
            _uiState.update { it.copy(selectedAudioClipId = null) }
        }
        commitAndSync(updated)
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
        transitionPreviewJob?.cancel()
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

    private fun commitProjectMutation(
        newProject: VideoProject,
        persistImmediately: Boolean = false
    ): VideoProject {
        commitAndSync(newProject)
        return newProject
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
                .onSuccess { cloudSyncPort?.requestAutoSync() }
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
                    .onSuccess { cloudSyncPort?.requestAutoSync() }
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
            .entries
            .sortedBy { it.key }
            .map { it.value }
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

    private fun <T> nextAvailableLane(
        items: List<T>,
        startMs: Long,
        endMs: Long,
        laneOf: (T) -> Int,
        rangeOf: (T) -> Pair<Long, Long>
    ): Int {
        if (items.isEmpty()) return 0
        var candidate = 0
        while (true) {
            val conflict = items.any { item ->
                if (laneOf(item).coerceAtLeast(0) != candidate) return@any false
                val (s, e) = rangeOf(item)
                s < endMs && startMs < e
            }
            if (!conflict) return candidate
            candidate++
        }
    }

    // ==================== PRO TIMELINE, COLOR, FX, AUDIO, AI & WORKFLOW ACTIONS ====================

    fun updateCaptionWord(layerId: String, wordId: String, newText: String, newStartMs: Long, newEndMs: Long) {
        val proj = historyStore?.currentProject ?: return
        val updatedLayers = proj.textLayers.map { layer ->
            if (layer.id != layerId) layer
            else {
                val updatedWords = layer.words.map { w ->
                    if (w.id != wordId) w
                    else w.copy(
                        text = newText.ifBlank { w.text },
                        startMs = newStartMs.coerceAtLeast(layer.startMs),
                        endMs = newEndMs.coerceAtLeast(newStartMs + 40L)
                    )
                }
                layer.copy(
                    words = updatedWords,
                    text = updatedWords.joinToString(" ") { it.text }.ifBlank { layer.text }
                )
            }
        }
        commitProjectMutation(proj.copy(textLayers = updatedLayers, updatedAtEpochMs = nowEpochMs()))
    }

    fun setCaptionAnimation(layerId: String, style: CaptionAnimationStyle, highlightColorArgb: Long? = null) {
        val proj = historyStore?.currentProject ?: return
        val updatedLayers = proj.textLayers.map { layer ->
            if (layer.id != layerId) layer
            else layer.copy(
                captionAnimation = style,
                highlightColorArgb = highlightColorArgb ?: layer.highlightColorArgb
            )
        }
        commitProjectMutation(proj.copy(textLayers = updatedLayers, updatedAtEpochMs = nowEpochMs()))
    }

    fun exportSrt(): String {
        val proj = historyStore?.currentProject ?: return ""
        val srt = SrtExporter.toSrt(proj.textLayers)
        _uiState.update {
            it.copy(
                lastSrtContent = srt,
                statusMessage = if (srt.isNotBlank()) "Exported .SRT (${proj.textLayers.size} cues)" else "No captions to export"
            )
        }
        return srt
    }

    fun openTransitionForCut(leftClipId: String, rightClipId: String) {
        val store = historyStore ?: return
        val proj = store.currentProject
        if (_uiState.value.activeTool == EditorTool.None) {
            subPanelEntryProject = proj
        }
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(proj.clips)
        val leftIdx = syncedClips.indexOfFirst { it.id == leftClipId }
        val rightIdx = syncedClips.indexOfFirst { it.id == rightClipId }
        if (leftIdx < 0 || rightIdx < 0) return

        val leftClip = syncedClips[leftIdx]
        val cutPositionMs = leftClip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(leftClip)
        _uiState.update {
            it.copy(
                selectedClipId = leftClipId,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedTextLayerIds = emptySet(),
                selectedStickerLayerId = null,
                selectedAudioClipId = null,
                activeTransitionCut = TransitionCutContext(
                    leftClipId = leftClipId,
                    rightClipId = rightClipId,
                    cutPositionMs = cutPositionMs,
                    leftClipLabel = "Clip ${leftIdx + 1}",
                    rightClipLabel = "Clip ${rightIdx + 1}"
                ),
                activeTool = EditorTool.Transition
            )
        }
        seekTo((cutPositionMs - 100L).coerceAtLeast(0L))
    }

    fun previewClipTransition(
        clipId: String,
        transition: ClipTransition,
        playCutPreview: Boolean = true
    ) {
        val proj = historyStore?.currentProject ?: return
        val updatedClips = proj.clips.map { clip ->
            if (clip.id == clipId) clip.copy(transitionOut = transition) else clip
        }
        val previewProj = proj.copy(clips = updatedClips, updatedAtEpochMs = nowEpochMs())
        previewAndSync(previewProj)

        transitionPreviewJob?.cancel()
        if (playCutPreview && transition.type != com.vakedit.core.domain.model.TransitionType.NONE) {
            val synced = evaluateSpeedCurve.recalculateTimelineOffsets(updatedClips)
            val idx = synced.indexOfFirst { it.id == clipId }
            if (idx in 0 until synced.lastIndex) {
                val cutPos = synced[idx].timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(synced[idx])
                val halfSpan = (transition.durationMs / 2L).coerceAtLeast(150L)
                val scrubStart = (cutPos - halfSpan).coerceAtLeast(0L)
                val scrubEnd = (cutPos + halfSpan).coerceAtMost(evaluateSpeedCurve.totalProjectDurationMs(previewProj))
                transitionPreviewJob = viewModelScope.launch {
                    val steps = 5
                    for (i in 0..steps) {
                        val t = if (steps == 0) 0.5f else i.toFloat() / steps.toFloat()
                        val pos = (scrubStart + ((scrubEnd - scrubStart) * t).toLong())
                        videoPlayer.seekTo(pos)
                        delay(75L)
                    }
                    videoPlayer.seekTo(cutPos)
                }
            }
        }
    }

    fun applyTransitionToAllCuts(transition: ClipTransition) {
        transitionPreviewJob?.cancel()
        val store = historyStore ?: return
        val proj = store.currentProject
        subPanelEntryProject = null
        val updatedClips = proj.clips.mapIndexed { idx, clip ->
            if (idx == proj.clips.lastIndex) clip else clip.copy(transitionOut = transition)
        }
        commitAndSync(proj.copy(clips = updatedClips, updatedAtEpochMs = nowEpochMs()))
        _uiState.update {
            it.copy(
                activeTool = EditorTool.None,
                activeTransitionCut = null,
                statusMessage = if (transition.type == com.vakedit.core.domain.model.TransitionType.NONE) {
                    "Removed transitions from all cuts"
                } else {
                    "Applied ${transition.type.displayName} to all cuts"
                }
            )
        }
    }

    fun setClipTransition(clipId: String, transition: ClipTransition, applyToAll: Boolean = false) {
        val proj = historyStore?.currentProject ?: return
        val updatedClips = proj.clips.mapIndexed { idx, clip ->
            val isLast = idx == proj.clips.lastIndex
            if (applyToAll) {
                if (isLast) clip else clip.copy(transitionOut = transition)
            } else if (clip.id == clipId) {
                clip.copy(transitionOut = transition)
            } else {
                clip
            }
        }
        commitProjectMutation(proj.copy(clips = updatedClips, updatedAtEpochMs = nowEpochMs()))
    }

    fun setClipBlendAndOpacity(clipId: String, blendMode: BlendMode, opacity: Float) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map {
            if (it.id == clipId) it.copy(blendMode = blendMode, opacity = opacity.coerceIn(0f, 1f)) else it
        }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun setOverlayBlendAndOpacity(overlayId: String, blendMode: BlendMode, opacity: Float) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.videoOverlays.map {
            if (it.id == overlayId) it.copy(blendMode = blendMode, opacity = opacity.coerceIn(0f, 1f)) else it
        }
        commitProjectMutation(proj.copy(videoOverlays = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun setClipMask(clipId: String, mask: LayerMask) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { if (it.id == clipId) it.copy(mask = mask) else it }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun setOverlayMask(overlayId: String, mask: LayerMask) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.videoOverlays.map { if (it.id == overlayId) it.copy(mask = mask) else it }
        commitProjectMutation(proj.copy(videoOverlays = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun previewActiveMask(mask: LayerMask) {
        val store = historyStore ?: return
        val proj = store.currentProject
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            if (overlay.isLocked) return
            val synced = syncMaskKeyframeIfActive(
                previous = overlay.mask,
                next = mask,
                offsetMs = activeMaskOffsetMsForOverlay(overlay)
            )
            val updated = proj.videoOverlays.map { if (it.id == overlay.id) it.copy(mask = synced) else it }
            previewAndSync(proj.copy(videoOverlays = updated, updatedAtEpochMs = nowEpochMs()))
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) return
        val synced = syncMaskKeyframeIfActive(
            previous = clip.mask,
            next = mask,
            offsetMs = activeMaskOffsetMsForClip(clip)
        )
        val updated = proj.clips.map { if (it.id == clip.id) it.copy(mask = synced) else it }
        previewAndSync(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun commitActiveMask() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun setActiveMask(mask: LayerMask) {
        val proj = historyStore?.currentProject ?: return
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            if (overlay.isLocked) {
                _uiState.update { it.copy(errorMessage = "Overlay is locked. Unlock it to edit.") }
                return
            }
            val synced = syncMaskKeyframeIfActive(
                previous = overlay.mask,
                next = mask,
                offsetMs = activeMaskOffsetMsForOverlay(overlay)
            )
            setOverlayMask(overlay.id, synced)
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) {
            _uiState.update { it.copy(errorMessage = "Clip is locked. Unlock it to edit.") }
            return
        }
        val synced = syncMaskKeyframeIfActive(
            previous = clip.mask,
            next = mask,
            offsetMs = activeMaskOffsetMsForClip(clip)
        )
        setClipMask(clip.id, synced)
    }

    fun toggleMaskKeyframeAtPlayhead() {
        val proj = historyStore?.currentProject ?: return
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            if (overlay.isLocked) return
            val offsetMs = activeMaskOffsetMsForOverlay(overlay)
            val evaluated = evaluateMask.evaluate(overlay.mask, offsetMs)
            val hasAtPlayhead = evaluateMask.findNearestKeyframe(overlay.mask.keyframes, offsetMs) != null
            val nextMask = if (hasAtPlayhead) {
                evaluateMask.removeKeyframeAt(overlay.mask, offsetMs)
            } else {
                evaluateMask.upsertKeyframe(evaluated, offsetMs)
            }
            val updated = proj.videoOverlays.map { if (it.id == overlay.id) it.copy(mask = nextMask) else it }
            commitProjectMutation(proj.copy(videoOverlays = updated, updatedAtEpochMs = nowEpochMs()))
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        if (clip.isLocked) return
        val offsetMs = activeMaskOffsetMsForClip(clip)
        val evaluated = evaluateMask.evaluate(clip.mask, offsetMs)
        val hasAtPlayhead = evaluateMask.findNearestKeyframe(clip.mask.keyframes, offsetMs) != null
        val nextMask = if (hasAtPlayhead) {
            evaluateMask.removeKeyframeAt(clip.mask, offsetMs)
        } else {
            evaluateMask.upsertKeyframe(evaluated, offsetMs)
        }
        val updated = proj.clips.map { if (it.id == clip.id) it.copy(mask = nextMask) else it }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun jumpToPreviousMaskKeyframe() {
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            val offsetMs = activeMaskOffsetMsForOverlay(overlay)
            val prev = evaluateMask.previousKeyframeTimeMs(overlay.mask.keyframes, offsetMs) ?: return
            seekTo(overlay.timelineStartMs + prev)
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        val offsetMs = activeMaskOffsetMsForClip(clip)
        val prev = evaluateMask.previousKeyframeTimeMs(clip.mask.keyframes, offsetMs) ?: return
        seekTo(clip.timelineStartMs + prev)
    }

    fun jumpToNextMaskKeyframe() {
        val overlay = _uiState.value.selectedOverlay
        if (overlay != null) {
            val offsetMs = activeMaskOffsetMsForOverlay(overlay)
            val next = evaluateMask.nextKeyframeTimeMs(overlay.mask.keyframes, offsetMs) ?: return
            seekTo(overlay.timelineStartMs + next)
            return
        }
        val clip = _uiState.value.selectedClip ?: return
        val offsetMs = activeMaskOffsetMsForClip(clip)
        val next = evaluateMask.nextKeyframeTimeMs(clip.mask.keyframes, offsetMs) ?: return
        seekTo(clip.timelineStartMs + next)
    }

    private fun activeMaskOffsetMsForClip(clip: VideoClip): Long {
        val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
        return (playbackState.value.positionMs - clip.timelineStartMs).coerceIn(0L, effDur)
    }

    private fun activeMaskOffsetMsForOverlay(overlay: VideoOverlay): Long {
        val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
        return (playbackState.value.positionMs - overlay.timelineStartMs).coerceIn(0L, effDur)
    }

    private fun syncMaskKeyframeIfActive(
        previous: LayerMask,
        next: LayerMask,
        offsetMs: Long
    ): LayerMask {
        if (next.shape == MaskShape.NONE) return next.copy(keyframes = emptyList())
        if (previous.keyframes.isEmpty() || next.keyframes != previous.keyframes) return next
        return evaluateMask.upsertKeyframe(next, offsetMs)
    }

    fun insertFreezeFrame(durationMs: Long = 2_000L) {
        val port = freezeFramePort ?: return
        val proj = historyStore?.currentProject ?: return
        val targetClip = _uiState.value.selectedClip ?: proj.clips.firstOrNull() ?: return
        val posMs = (playbackState.value.positionMs - targetClip.timelineStartMs)
            .coerceIn(0L, targetClip.sourceTrimmedDurationMs) + targetClip.trimStartMs

        viewModelScope.launch {
            runBusyTask("Extracting freeze frame...") {
                val now = nowEpochMs()
                val uri = port.extractFreezeFrame(targetClip.sourceUri, posMs, "ff_$now").getOrThrow()
                val freezeClip = VideoClip(
                    id = "freeze_$now",
                    sourceUri = targetClip.sourceUri,
                    sourceDurationMs = durationMs.coerceIn(500L, 10_000L),
                    trimStartMs = 0L,
                    trimEndMs = durationMs.coerceIn(500L, 10_000L),
                    isFreezeFrame = true,
                    freezeFrameUri = uri
                )
                val insertIdx = proj.clips.indexOfFirst { it.id == targetClip.id }.let { if (it >= 0) it + 1 else proj.clips.size }
                val nextClips = proj.clips.toMutableList().apply { add(insertIdx, freezeClip) }
                val synced = evaluateSpeedCurve.recalculateTimelineOffsets(nextClips)
                commitProjectMutation(proj.copy(clips = synced, updatedAtEpochMs = now), persistImmediately = true)
                _uiState.update { it.copy(selectedClipId = freezeClip.id, statusMessage = "Inserted ${durationMs / 1000.0}s Freeze Frame") }
            }
        }
    }

    fun toggleReverseClip(clipId: String, audioMode: ReverseAudioMode = ReverseAudioMode.MUTE) {
        val port = reverseVideoPort ?: return
        val proj = historyStore?.currentProject ?: return
        val clip = proj.clips.firstOrNull { it.id == clipId } ?: return
        if (clip.isReversed) {
            val restored = proj.clips.map {
                if (it.id == clipId) it.copy(isReversed = false) else it
            }
            commitProjectMutation(proj.copy(clips = restored, updatedAtEpochMs = nowEpochMs()), persistImmediately = true)
            return
        }
        viewModelScope.launch {
            runBusyTask("Reversing clip...") {
                val revUri = port.reverseClip(
                    sourceUri = clip.sourceUri,
                    clipId = clip.id,
                    trimStartMs = clip.trimStartMs,
                    trimEndMs = clip.trimEndMs,
                    audioMode = audioMode
                ).getOrThrow()
                val updated = proj.clips.map {
                    if (it.id == clipId) {
                        it.copy(
                            isReversed = true,
                            reverseAudioMode = audioMode,
                            reversedCacheUri = revUri,
                            isMuted = audioMode == ReverseAudioMode.MUTE
                        )
                    } else it
                }
                commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()), persistImmediately = true)
                _uiState.update { it.copy(statusMessage = "Clip reversed (${audioMode.displayName})") }
            }
        }
    }

    fun groupSelectedIntoCompound(name: String = "Compound Clip") {
        val proj = historyStore?.currentProject ?: return
        val group = CompoundClipGroup(
            id = "cmp_${nowEpochMs()}",
            name = name.ifBlank { "Compound Clip" },
            clipIds = listOfNotNull(_uiState.value.selectedClipId),
            overlayIds = listOfNotNull(_uiState.value.selectedOverlayId),
            textIds = listOfNotNull(_uiState.value.selectedTextLayerId),
            audioIds = listOfNotNull(_uiState.value.selectedAudioClipId)
        )
        commitProjectMutation(proj.copy(compoundGroups = proj.compoundGroups + group, updatedAtEpochMs = nowEpochMs()))
        _uiState.update { it.copy(statusMessage = "Grouped into '${group.name}'") }
    }

    fun ungroupCompound(groupId: String) {
        val proj = historyStore?.currentProject ?: return
        commitProjectMutation(
            proj.copy(
                compoundGroups = proj.compoundGroups.filterNot { it.id == groupId },
                updatedAtEpochMs = nowEpochMs()
            )
        )
    }

    fun toggleTrackHeader(type: TrackType, toggleLock: Boolean = false, toggleHide: Boolean = false, toggleMute: Boolean = false, newName: String? = null) {
        val proj = historyStore?.currentProject ?: return
        val existing = proj.trackHeaders.firstOrNull { it.type == type }
            ?: TrackHeaderState(trackId = "track_${type.name}", type = type, name = "${type.prefix}1")
        val next = existing.copy(
            isLocked = if (toggleLock) !existing.isLocked else existing.isLocked,
            isHidden = if (toggleHide) !existing.isHidden else existing.isHidden,
            isMuted = if (toggleMute) !existing.isMuted else existing.isMuted,
            name = newName?.ifBlank { existing.name } ?: existing.name
        )
        val nextHeaders = proj.trackHeaders.filterNot { it.type == type } + next
        commitProjectMutation(proj.copy(trackHeaders = nextHeaders, updatedAtEpochMs = nowEpochMs()))
    }

    fun toggleMagneticSnap() {
        val proj = historyStore?.currentProject ?: return
        commitProjectMutation(proj.copy(magneticSnapEnabled = !proj.magneticSnapEnabled, updatedAtEpochMs = nowEpochMs()))
    }

    fun toggleRippleDelete() {
        val proj = historyStore?.currentProject ?: return
        commitProjectMutation(proj.copy(rippleDeleteEnabled = !proj.rippleDeleteEnabled, updatedAtEpochMs = nowEpochMs()))
    }

    fun toggleProxyMode() {
        val proj = historyStore?.currentProject ?: return
        commitProjectMutation(proj.copy(proxyModeEnabled = !proj.proxyModeEnabled, updatedAtEpochMs = nowEpochMs()))
    }

    fun generateProxyForClip(clipId: String, targetHeightPx: Int = 720) {
        val port = proxyGeneratorPort ?: return
        val proj = historyStore?.currentProject ?: return
        val clip = proj.clips.firstOrNull { it.id == clipId } ?: return

        viewModelScope.launch {
            val generating = proj.clips.map { if (it.id == clipId) it.copy(proxyState = ProxyState.GENERATING) else it }
            commitProjectMutation(proj.copy(clips = generating, updatedAtEpochMs = nowEpochMs()))
            port.generateProxy(clip.sourceUri, clip.id, targetHeightPx).collect { prog ->
                val latest = historyStore?.currentProject ?: return@collect
                when (prog) {
                    is ProxyProgress.Running -> {
                        _uiState.update { it.copy(proxyProgressByClipId = it.proxyProgressByClipId + (clipId to prog.progress)) }
                    }
                    is ProxyProgress.Completed -> {
                        val ready = latest.clips.map {
                            if (it.id == clipId) it.copy(proxyUri = prog.proxyUri, proxyState = ProxyState.READY) else it
                        }
                        commitProjectMutation(latest.copy(clips = ready, proxyModeEnabled = true, updatedAtEpochMs = nowEpochMs()))
                        _uiState.update {
                            it.copy(
                                proxyProgressByClipId = it.proxyProgressByClipId - clipId,
                                statusMessage = "${targetHeightPx}p Proxy ready (original used on export)"
                            )
                        }
                    }
                    is ProxyProgress.Failed -> {
                        val failed = latest.clips.map { if (it.id == clipId) it.copy(proxyState = ProxyState.FAILED) else it }
                        commitProjectMutation(latest.copy(clips = failed, updatedAtEpochMs = nowEpochMs()))
                        _uiState.update {
                            it.copy(
                                proxyProgressByClipId = it.proxyProgressByClipId - clipId,
                                errorMessage = prog.reason
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateProColorGrade(clipId: String, grade: ProColorGrade) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { if (it.id == clipId) it.copy(colorGrade = grade) else it }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun setBeforeAfterSplit(splitX: Float) {
        _uiState.update { it.copy(beforeAfterSplitX = splitX.coerceIn(0f, 1f)) }
    }

    fun saveCustomColorPreset(name: String, grade: ProColorGrade) {
        val proj = historyStore?.currentProject ?: return
        val preset = CustomColorPreset(id = "cpreset_${nowEpochMs()}", name = name.ifBlank { "Custom Grade" }, grade = grade)
        commitProjectMutation(proj.copy(customColorPresets = proj.customColorPresets + preset, updatedAtEpochMs = nowEpochMs()))
    }

    fun addVideoEffect(clipId: String, type: VideoEffectType) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { clip ->
            if (clip.id != clipId) clip
            else {
                val nextFx = clip.effects + VideoEffectInstance(id = "fx_${nowEpochMs()}", type = type)
                clip.copy(effects = nextFx)
            }
        }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun updateVideoEffect(clipId: String, effectId: String, intensity: Float) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { clip ->
            if (clip.id != clipId) clip
            else clip.copy(effects = clip.effects.map { if (it.id == effectId) it.copy(intensity = intensity.coerceIn(0f, 1f)) else it })
        }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun removeVideoEffect(clipId: String, effectId: String) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { clip ->
            if (clip.id != clipId) clip
            else clip.copy(effects = clip.effects.filterNot { it.id == effectId })
        }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun updateChromaKey(clipId: String, config: ChromaKeyConfig) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { if (it.id == clipId) it.copy(chromaKey = config) else it }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun updateStabilization(clipId: String, config: StabilizationConfig) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.clips.map { if (it.id == clipId) it.copy(stabilization = config) else it }
        commitProjectMutation(proj.copy(clips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun applySmartReframe(targetRatio: AspectRatio) {
        val proj = historyStore?.currentProject ?: return
        val updatedClips = proj.clips.map { clip ->
            clip.copy(offsetXNorm = 0.5f, offsetYNorm = 0.45f, scale = 1.08f)
        }
        commitProjectMutation(proj.copy(aspectRatio = targetRatio, clips = updatedClips, updatedAtEpochMs = nowEpochMs()))
        _uiState.update { it.copy(statusMessage = "Smart Reframe applied for ${targetRatio.label}") }
    }

    fun startVoiceoverRecording() {
        val recorder = voiceoverRecorderPort ?: return
        viewModelScope.launch {
            recorder.startRecording("vo_${nowEpochMs()}").onSuccess {
                _uiState.update { it.copy(isRecordingVoiceover = true, errorMessage = null) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Could not start voiceover") }
            }
        }
    }

    fun stopVoiceoverRecording() {
        val recorder = voiceoverRecorderPort ?: return
        val proj = historyStore?.currentProject ?: return
        viewModelScope.launch {
            recorder.stopRecording().onSuccess { res ->
                val startMs = playbackState.value.positionMs.coerceAtLeast(0L)
                val now = nowEpochMs()
                val clip = AudioClip(
                    id = "vo_$now",
                    assetPath = res.audioUri,
                    title = "Voiceover",
                    category = AudioCategory.EXTRACTED,
                    startMs = startMs,
                    endMs = startMs + res.durationMs,
                    sourceDurationMs = res.durationMs,
                    isVoiceover = true,
                    duckingTarget = false
                )
                commitProjectMutation(proj.copy(audioClips = proj.audioClips + clip, updatedAtEpochMs = now), persistImmediately = true)
                _uiState.update { it.copy(isRecordingVoiceover = false, selectedAudioClipId = clip.id, statusMessage = "Voiceover added (${res.durationMs}ms)") }
            }.onFailure { err ->
                _uiState.update { it.copy(isRecordingVoiceover = false, errorMessage = err.message ?: "Failed to save voiceover") }
            }
        }
    }

    fun detectBeatsOnAudio(audioId: String) {
        val detector = beatDetectorPort ?: return
        val proj = historyStore?.currentProject ?: return
        val audio = proj.audioClips.firstOrNull { it.id == audioId } ?: return
        viewModelScope.launch {
            runBusyTask("Detecting beats...") {
                val beats = detector.detectBeats(audio.assetPath, audio.startMs, audio.sourceStartMs, audio.durationMs).getOrThrow()
                commitProjectMutation(proj.copy(beatMarkers = beats, updatedAtEpochMs = nowEpochMs()))
                _uiState.update { it.copy(statusMessage = "Detected ${beats.size} beat markers") }
            }
        }
    }

    fun updateAudioDucking(config: AudioDuckingConfig) {
        val proj = historyStore?.currentProject ?: return
        commitProjectMutation(proj.copy(audioDucking = config, updatedAtEpochMs = nowEpochMs()))
    }

    fun updateAudioFx(audioId: String, fx: AudioFxConfig) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.audioClips.map { if (it.id == audioId) it.copy(fxConfig = fx) else it }
        commitProjectMutation(proj.copy(audioClips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun addAudioVolumeKeyframe(audioId: String, timeOffsetMs: Long, volume: Float) {
        val proj = historyStore?.currentProject ?: return
        val updated = proj.audioClips.map { clip ->
            if (clip.id != audioId) clip
            else {
                val kf = AudioVolumeKeyframe(timeOffsetMs.coerceAtLeast(0L), volume.coerceIn(0f, 1f))
                val next = (clip.volumeKeyframes.filterNot { kotlin.math.abs(it.timeOffsetMs - kf.timeOffsetMs) < 100L } + kf)
                    .sortedBy { it.timeOffsetMs }
                clip.copy(volumeKeyframes = next)
            }
        }
        commitProjectMutation(proj.copy(audioClips = updated, updatedAtEpochMs = nowEpochMs()))
    }

    fun addStickerLayer(assetId: String, label: String, kind: StickerKind) {
        val proj = historyStore?.currentProject ?: return
        val now = nowEpochMs()
        val startMs = playbackState.value.positionMs.coerceAtLeast(0L)
        val endMs = startMs + 3_000L
        val lane = nextAvailableLane(
            items = proj.stickerLayers,
            startMs = startMs,
            endMs = endMs,
            laneOf = { it.trackLane },
            rangeOf = { it.startMs to it.endMs }
        )
        val stickerId = nextId("stk")
        val sticker = StickerLayer(
            id = stickerId,
            assetId = assetId,
            label = label,
            kind = kind,
            startMs = startMs,
            endMs = endMs,
            trackLane = lane
        )
        commitProjectMutation(proj.copy(stickerLayers = proj.stickerLayers + sticker, updatedAtEpochMs = now))
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedTextLayerIds = emptySet(),
                selectedStickerLayerId = stickerId,
                selectedAudioClipId = null,
                statusMessage = "Added $label"
            )
        }
    }

    fun previewStickerTiming(stickerId: String, newStartMs: Long?, newEndMs: Long?) {
        val store = historyStore ?: return
        val current = store.currentProject.stickerLayers.firstOrNull { it.id == stickerId } ?: return
        if (current.isLocked) return
        val updated = store.currentProject.stickerLayers.map { sticker ->
            if (sticker.id != stickerId) sticker else {
                val start = (newStartMs ?: sticker.startMs)
                    .coerceIn(0L, (newEndMs ?: sticker.endMs) - StickerLayer.MIN_DURATION_MS)
                val end = (newEndMs ?: sticker.endMs)
                    .coerceAtLeast(start + StickerLayer.MIN_DURATION_MS)
                sticker.copy(startMs = start, endMs = end)
            }
        }
        store.preview(store.currentProject.copy(stickerLayers = updated, updatedAtEpochMs = nowEpochMs()))
        syncSnapshotFromStore()
    }

    fun commitStickerTransform() {
        val store = historyStore ?: return
        val current = store.currentProject
        store.commit(current)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(current, busyLabel = null)
    }

    fun previewMoveStickerLayer(stickerId: String, newStartMs: Long, laneDirection: Int = 0) {
        val store = historyStore ?: return
        val project = store.currentProject
        val target = project.stickerLayers.firstOrNull { it.id == stickerId } ?: return
        if (target.isLocked) return
        val clampedStart = newStartMs.coerceAtLeast(0L)
        val withHorizontalMove = project.stickerLayers.map { sticker ->
            if (sticker.id == stickerId) {
                val dur = sticker.durationMs
                sticker.copy(startMs = clampedStart, endMs = clampedStart + dur)
            } else {
                sticker
            }
        }
        val movedList = if (laneDirection != 0) {
            shiftItemLane(
                items = withHorizontalMove,
                targetId = stickerId,
                direction = laneDirection,
                idOf = { it.id },
                laneOf = { it.trackLane },
                rangeOf = { it.startMs to it.endMs },
                withLane = { sticker, lane, _, _ -> sticker.copy(trackLane = lane) }
            )
        } else {
            withHorizontalMove
        }
        store.preview(project.copy(stickerLayers = movedList, updatedAtEpochMs = nowEpochMs()))
        syncSnapshotFromStore()
    }

    fun commitMoveStickerLayer() {
        val store = historyStore ?: return
        val current = store.currentProject
        val compacted = current.copy(
            stickerLayers = compactTrackLanes(
                items = current.stickerLayers,
                laneOf = { it.trackLane },
                withLane = { sticker, lane -> sticker.copy(trackLane = lane) }
            )
        )
        store.commit(compacted)
        syncSnapshotFromStore()
        syncPlayerAndScheduleSave(compacted, busyLabel = null)
    }

    fun duplicateStickerLayer(stickerId: String) {
        val store = historyStore ?: return
        val project = store.currentProject
        val source = project.stickerLayers.firstOrNull { it.id == stickerId } ?: return
        val copyId = nextId("stk")
        val newStart = source.endMs
        val newEnd = newStart + source.durationMs
        val lane = nextAvailableLane(
            items = project.stickerLayers,
            startMs = newStart,
            endMs = newEnd,
            laneOf = { it.trackLane },
            rangeOf = { it.startMs to it.endMs }
        )
        val duplicated = source.copy(
            id = copyId,
            startMs = newStart,
            endMs = newEnd,
            trackLane = lane,
            isLocked = false
        )
        val updated = project.copy(
            stickerLayers = project.stickerLayers + duplicated,
            updatedAtEpochMs = nowEpochMs()
        )
        _uiState.update {
            it.copy(
                selectedClipId = null,
                selectedOverlayId = null,
                selectedTextLayerId = null,
                selectedStickerLayerId = copyId,
                selectedAudioClipId = null
            )
        }
        commitAndSync(updated)
    }

    fun deleteStickerLayer(stickerId: String) {
        val store = historyStore ?: return
        val sticker = store.currentProject.stickerLayers.firstOrNull { it.id == stickerId } ?: return
        if (sticker.isLocked) {
            _uiState.update { it.copy(errorMessage = "Sticker is locked. Unlock it to delete.") }
            return
        }
        val remaining = store.currentProject.stickerLayers.filterNot { it.id == stickerId }
        val updated = store.currentProject.copy(
            stickerLayers = remaining,
            updatedAtEpochMs = nowEpochMs()
        )
        if (_uiState.value.selectedStickerLayerId == stickerId) {
            _uiState.update { it.copy(selectedStickerLayerId = null) }
        }
        commitAndSync(updated)
    }

    fun toggleStickerLock(stickerId: String) {
        val store = historyStore ?: return
        val updatedStickers = store.currentProject.stickerLayers.map {
            if (it.id == stickerId) it.copy(isLocked = !it.isLocked) else it
        }
        val nowLocked = updatedStickers.firstOrNull { it.id == stickerId }?.isLocked == true
        commitAndSync(store.currentProject.copy(stickerLayers = updatedStickers, updatedAtEpochMs = nowEpochMs()))
        _uiState.update { it.copy(statusMessage = if (nowLocked) "Sticker locked" else "Sticker unlocked") }
    }

    fun generateTtsAudio(text: String, pitch: Float = 1.0f, rate: Float = 1.0f) {
        val tts = textToSpeechPort ?: return
        val proj = historyStore?.currentProject ?: return
        viewModelScope.launch {
            runBusyTask("Synthesizing TTS...") {
                val now = nowEpochMs()
                val res = tts.synthesizeToAudioFile(text, "tts_$now", pitch, rate).getOrThrow()
                val startMs = playbackState.value.positionMs.coerceAtLeast(0L)
                val clip = AudioClip(
                    id = "tts_$now",
                    assetPath = res.audioUri,
                    title = res.title,
                    category = AudioCategory.EXTRACTED,
                    startMs = startMs,
                    endMs = startMs + res.durationMs,
                    sourceDurationMs = res.durationMs,
                    isVoiceover = true,
                    duckingTarget = false
                )
                commitProjectMutation(proj.copy(audioClips = proj.audioClips + clip, updatedAtEpochMs = now), persistImmediately = true)
                _uiState.update { it.copy(statusMessage = "TTS audio added to timeline") }
            }
        }
    }

    fun scanSilenceAndFillers(thresholdDb: Float = -35f, minSilenceMs: Long = 700L) {
        val detector = silenceDetectorPort ?: return
        val proj = historyStore?.currentProject ?: return
        viewModelScope.launch {
            runBusyTask("Scanning silence & filler words...") {
                val candidates = detector.detectSilenceAndFillers(proj, thresholdDb, minSilenceMs).getOrThrow()
                _uiState.update {
                    it.copy(
                        silenceCandidates = candidates,
                        statusMessage = if (candidates.isEmpty()) "No silence or fillers detected" else "Found ${candidates.size} cut candidates"
                    )
                }
            }
        }
    }

    fun applySilenceCuts(selectedIds: Set<String>) {
        val proj = historyStore?.currentProject ?: return
        val candidates = _uiState.value.silenceCandidates.filter { it.id in selectedIds }.sortedByDescending { it.startMs }
        if (candidates.isEmpty()) return
        var currentClips = proj.clips
        for (cand in candidates) {
            // Trim/split out candidate window from overlapping clip
            currentClips = currentClips.flatMap { clip ->
                val clipEnd = clip.timelineStartMs + clip.sourceTrimmedDurationMs
                if (cand.endMs <= clip.timelineStartMs || cand.startMs >= clipEnd) {
                    listOf(clip)
                } else {
                    val relStart = (cand.startMs - clip.timelineStartMs).coerceAtLeast(0L)
                    val relEnd = (cand.endMs - clip.timelineStartMs).coerceAtMost(clip.sourceTrimmedDurationMs)
                    val parts = mutableListOf<VideoClip>()
                    if (relStart >= VideoClip.MIN_CLIP_DURATION_MS) {
                        parts += clip.copy(id = "${clip.id}_a_${cand.id}", trimEndMs = clip.trimStartMs + relStart)
                    }
                    if (clip.sourceTrimmedDurationMs - relEnd >= VideoClip.MIN_CLIP_DURATION_MS) {
                        parts += clip.copy(id = "${clip.id}_b_${cand.id}", trimStartMs = clip.trimStartMs + relEnd)
                    }
                    parts
                }
            }
        }
        val synced = evaluateSpeedCurve.recalculateTimelineOffsets(currentClips)
        commitProjectMutation(proj.copy(clips = synced, updatedAtEpochMs = nowEpochMs()), persistImmediately = true)
        _uiState.update { it.copy(silenceCandidates = emptyList(), statusMessage = "Applied ${candidates.size} AI smart cuts") }
    }

    fun saveNamedSnapshot(label: String) {
        val repo = snapshotRepository ?: return
        val proj = historyStore?.currentProject ?: return
        viewModelScope.launch {
            val now = nowEpochMs()
            repo.saveSnapshot(
                ProjectSnapshot(
                    id = "snap_${proj.id}_$now",
                    projectId = proj.id,
                    label = label.ifBlank { "Manual Snapshot" },
                    createdAtEpochMs = now,
                    isAutoSave = false,
                    projectJson = ProjectCodec.encode(proj)
                )
            )
            _uiState.update { it.copy(statusMessage = "Saved snapshot '$label'") }
        }
    }

    fun restoreSnapshot(snapshot: ProjectSnapshot) {
        val proj = runCatching { ProjectCodec.decode(snapshot.projectJson) }.getOrNull() ?: return
        commitProjectMutation(proj.copy(updatedAtEpochMs = nowEpochMs()), persistImmediately = true)
        _uiState.update { it.copy(statusMessage = "Restored snapshot '${snapshot.label}'") }
    }

    fun saveAsTemplate(name: String, description: String = "Reusable VakEdit template") {
        val repo = snapshotRepository ?: return
        val proj = historyStore?.currentProject ?: return
        viewModelScope.launch {
            val now = nowEpochMs()
            repo.saveTemplate(
                VakProjectTemplate(
                    id = "tpl_$now",
                    name = name.ifBlank { "${proj.title} Template" },
                    description = description,
                    createdAtEpochMs = now,
                    aspectRatio = proj.aspectRatio,
                    clipSlots = proj.clips.size.coerceAtLeast(1),
                    serializedProjectJson = ProjectCodec.encode(proj)
                )
            )
            _uiState.update { it.copy(statusMessage = "Saved template '$name'") }
        }
    }

    fun startBatchExport(items: List<BatchExportItem>) {
        val proj = historyStore?.currentProject ?: return
        if (items.isEmpty()) return
        viewModelScope.launch {
            for ((idx, item) in items.withIndex()) {
                _uiState.update { it.copy(batchExportStatus = "Rendering ${idx + 1}/${items.size}: ${item.aspectRatio.label} (${item.format.displayName})") }
                val targetProj = proj.copy(aspectRatio = item.aspectRatio)
                val cfg = ExportConfig(
                    resolution = item.resolution,
                    fps = item.fps,
                    outputFileName = "${proj.title}_${item.aspectRatio.name}_${idx + 1}"
                )
                videoExporter.exportProject(targetProj, cfg).collect { prog ->
                    _uiState.update { it.copy(exportProgress = prog) }
                }
            }
            _uiState.update { it.copy(batchExportStatus = "Completed ${items.size} batch exports") }
        }
    }

    private companion object {
        const val AUTO_SAVE_DEBOUNCE_MS = 800L
    }
}
