package com.vakedit.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlin.random.Random

enum class MediaPickerTab(val label: String) {
    RECENTS("Recents"),
    ALBUMS("Albums")
}

data class MediaPickerUiState(
    val hasPermission: Boolean = false,
    val isLoading: Boolean = true,
    val activeTab: MediaPickerTab = MediaPickerTab.RECENTS,
    val albums: List<LocalMediaAlbum> = emptyList(),
    val selectedAlbumId: String? = null,
    val mediaItems: List<LocalMediaItem> = emptyList(),
    val selectedItemIds: List<String> = emptyList(),
    val thumbnails: Map<String, ByteArray> = emptyMap(),
    val canImportLocalFiles: Boolean = false,
    val isCreatingProject: Boolean = false,
    val errorMessage: String? = null
) {
    fun selectionOrderOf(itemId: String): Int? {
        val index = selectedItemIds.indexOf(itemId)
        return if (index >= 0) index + 1 else null
    }
}

/**
 * State holder for [MediaPickerScreen] (Figma Frame 3): manages local gallery permission,
 * `Recents | Albums` queries via [MediaPickerPort], ordered multi-selection, and creating a
 * new [VideoProject] in Room KMP.
 */
class MediaPickerViewModel(
    private val mediaPicker: MediaPickerPort,
    private val frameExtractor: FrameExtractorPort,
    private val projectRepository: ProjectRepository,
    private val localMediaImporter: LocalMediaImporterPort? = null,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val cloudSyncPort: CloudSyncPort? = null,
    private val appPreferencesPort: AppPreferencesPort? = null,
    private val snapshotRepository: ProjectSnapshotRepository? = null,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MediaPickerUiState(canImportLocalFiles = localMediaImporter != null)
    )
    val uiState: StateFlow<MediaPickerUiState> = _uiState.asStateFlow()

    private var albumsJob: Job? = null
    private var mediaJob: Job? = null
    private val requestedThumbIds = mutableSetOf<String>()

    init {
        refreshPermissionAndLoad()
    }

    fun refreshPermissionAndLoad() {
        viewModelScope.launch {
            val granted = runCatching { mediaPicker.hasMediaPermission() }.getOrDefault(false)
            _uiState.update { it.copy(hasPermission = granted, isLoading = granted) }
            if (granted) {
                observeAlbums()
                observeMedia(_uiState.value.selectedAlbumId)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasPermission = granted, isLoading = granted) }
        if (granted) {
            observeAlbums()
            observeMedia(_uiState.value.selectedAlbumId)
        }
    }

    fun importLocalFiles() {
        val importer = localMediaImporter ?: return
        viewModelScope.launch {
            runCatching { importer.importLocalMedia() }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to import local files") }
                }
        }
    }

    fun selectTab(tab: MediaPickerTab) {
        _uiState.update { state ->
            val nextAlbumId = if (tab == MediaPickerTab.RECENTS) null else state.selectedAlbumId
            state.copy(activeTab = tab, selectedAlbumId = nextAlbumId)
        }
        if (_uiState.value.hasPermission) {
            observeMedia(_uiState.value.selectedAlbumId)
        }
    }

    fun selectAlbum(albumId: String?) {
        _uiState.update { it.copy(selectedAlbumId = albumId) }
        if (_uiState.value.hasPermission) {
            observeMedia(albumId)
        }
    }

    fun toggleSelection(itemId: String) {
        _uiState.update { state ->
            val updated = if (itemId in state.selectedItemIds) {
                state.selectedItemIds - itemId
            } else {
                state.selectedItemIds + itemId
            }
            state.copy(selectedItemIds = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedItemIds = emptyList()) }
    }

    fun createProjectFromSelection(
        targetFolderId: String = ProjectFolder.DEFAULT_ID,
        templateId: String? = null,
        onProjectCreated: (String) -> Unit
    ) {
        val state = _uiState.value
        if (state.selectedItemIds.isEmpty() || state.isCreatingProject) return

        val byId = state.mediaItems.associateBy { it.id }
        val chosen = state.selectedItemIds.mapNotNull { byId[it] }
        if (chosen.isEmpty()) return

        _uiState.update { it.copy(isCreatingProject = true) }
        viewModelScope.launch {
            runCatching {
                val now = nowEpochMs()
                val tpl = DiscoverAndTutorialsCatalog.findTemplateById(templateId)
                val prefs = appPreferencesPort?.preferences?.value
                val rawClips = chosen.mapIndexed { index, item ->
                    val rawDuration = if (item.type == MediaType.IMAGE && item.durationMs <= 0L) {
                        3_000L
                    } else {
                        item.durationMs
                    }
                    val safeDuration = rawDuration.coerceAtLeast(VideoClip.MIN_CLIP_DURATION_MS)
                    VideoClip(
                        id = "clip_${now}_${index + 1}",
                        sourceUri = item.uri,
                        sourceDurationMs = safeDuration,
                        trimStartMs = 0L,
                        trimEndMs = safeDuration,
                        lutFilter = tpl?.lutFilter ?: com.vakedit.core.domain.model.LutFilter.NONE,
                        lutIntensity = tpl?.lutIntensity ?: 1.0f,
                        speedCurve = tpl?.speedPresetPoints ?: com.vakedit.core.domain.model.SpeedPoint.defaultCurve()
                    )
                }
                val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(rawClips)
                val first = chosen.first()
                val aspectRatio = tpl?.aspectRatio
                    ?: if (first.width > 0 && first.height > 0) inferAspectRatio(first.width, first.height)
                    else prefs?.defaultAspectRatio ?: AspectRatio.RATIO_9_16
                val textLayers = if (tpl != null) {
                    listOf(
                        TextLayer(
                            id = "tpl_txt_$now",
                            text = tpl.captionHeadline,
                            startMs = 250L,
                            endMs = 3_500L.coerceAtMost(syncedClips.firstOrNull()?.trimEndMs ?: 3_500L),
                            fontId = tpl.captionFontId,
                            fontSizeSp = 30f,
                            alignment = TextAlignment.CENTER,
                            textColorArgb = tpl.captionColorArgb,
                            hasShadow = true
                        )
                    )
                } else {
                    emptyList()
                }
                val safeFolderId = targetFolderId.trim().ifBlank { ProjectFolder.DEFAULT_ID }
                val project = VideoProject(
                    id = "proj_${now}_${Random.nextInt(1000, 9999)}",
                    title = tpl?.title ?: "PROJECT ${chosen.size} CLIPS",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    aspectRatio = aspectRatio,
                    cropMode = CropMode.CROP,
                    clips = syncedClips,
                    textLayers = textLayers,
                    magneticSnapEnabled = prefs?.magneticSnapDefault ?: true,
                    folderId = safeFolderId
                )
                projectRepository.saveProject(project)
                cloudSyncPort?.requestAutoSync()
                project.id
            }.onSuccess { projectId ->
                _uiState.update { it.copy(isCreatingProject = false, selectedItemIds = emptyList()) }
                onProjectCreated(projectId)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCreatingProject = false,
                        errorMessage = error.message ?: "Failed to create project"
                    )
                }
            }
        }
    }

    fun createProjectFromSelection(onProjectCreated: (String) -> Unit) =
        createProjectFromSelection(
            targetFolderId = ProjectFolder.DEFAULT_ID,
            templateId = null,
            onProjectCreated = onProjectCreated
        )

    fun createProjectWithBundledDemoClip(
        targetFolderId: String = ProjectFolder.DEFAULT_ID,
        templateId: String? = null,
        onProjectCreated: (String) -> Unit
    ) {
        if (_uiState.value.isCreatingProject) return
        _uiState.update { it.copy(isCreatingProject = true) }
        viewModelScope.launch {
            runCatching {
                val now = nowEpochMs()
                val tpl = DiscoverAndTutorialsCatalog.findTemplateById(templateId)
                val prefs = appPreferencesPort?.preferences?.value
                val clip = VideoClip(
                    id = "clip_${now}_1",
                    sourceUri = FirstLaunchSeeder.DEMO_VIDEO_ASSET_PATH,
                    sourceDurationMs = 15_000L,
                    trimStartMs = 0L,
                    trimEndMs = 15_000L,
                    timelineStartMs = 0L,
                    lutFilter = tpl?.lutFilter ?: com.vakedit.core.domain.model.LutFilter.NONE,
                    lutIntensity = tpl?.lutIntensity ?: 1.0f,
                    speedCurve = tpl?.speedPresetPoints ?: com.vakedit.core.domain.model.SpeedPoint.defaultCurve()
                )
                val textLayers = if (tpl != null) {
                    listOf(
                        TextLayer(
                            id = "tpl_txt_$now",
                            text = tpl.captionHeadline,
                            startMs = 250L,
                            endMs = 4_000L,
                            fontId = tpl.captionFontId,
                            fontSizeSp = 30f,
                            alignment = TextAlignment.CENTER,
                            textColorArgb = tpl.captionColorArgb,
                            hasShadow = true
                        )
                    )
                } else {
                    emptyList()
                }
                val safeFolderId = targetFolderId.trim().ifBlank { ProjectFolder.DEFAULT_ID }
                val project = VideoProject(
                    id = "proj_${now}_${Random.nextInt(1000, 9999)}",
                    title = tpl?.title ?: "UNTITLED CLIP",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    aspectRatio = tpl?.aspectRatio ?: prefs?.defaultAspectRatio ?: AspectRatio.RATIO_9_16,
                    cropMode = CropMode.CROP,
                    clips = listOf(clip),
                    textLayers = textLayers,
                    magneticSnapEnabled = prefs?.magneticSnapDefault ?: true,
                    folderId = safeFolderId
                )
                projectRepository.saveProject(project)
                cloudSyncPort?.requestAutoSync()
                project.id
            }.onSuccess { projectId ->
                _uiState.update { it.copy(isCreatingProject = false) }
                onProjectCreated(projectId)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCreatingProject = false,
                        errorMessage = error.message ?: "Failed to create demo project"
                    )
                }
            }
        }
    }

    fun createProjectWithBundledDemoClip(onProjectCreated: (String) -> Unit) =
        createProjectWithBundledDemoClip(
            targetFolderId = ProjectFolder.DEFAULT_ID,
            templateId = null,
            onProjectCreated = onProjectCreated
        )

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun addClipsToProject(projectId: String, onClipsAdded: () -> Unit) {
        val state = _uiState.value
        if (state.selectedItemIds.isEmpty() || state.isCreatingProject) return

        val byId = state.mediaItems.associateBy { it.id }
        val chosen = state.selectedItemIds.mapNotNull { byId[it] }
        if (chosen.isEmpty()) return

        _uiState.update { it.copy(isCreatingProject = true) }
        viewModelScope.launch {
            runCatching {
                val existing = projectRepository.getProjectById(projectId)
                    ?: error("Project '$projectId' not found")
                val now = nowEpochMs()
                val newClips = chosen.mapIndexed { index, item ->
                    val rawDuration = if (item.type == MediaType.IMAGE && item.durationMs <= 0L) {
                        3_000L
                    } else {
                        item.durationMs
                    }
                    val safeDuration = rawDuration.coerceAtLeast(VideoClip.MIN_CLIP_DURATION_MS)
                    VideoClip(
                        id = "clip_${now}_${existing.clips.size + index + 1}",
                        sourceUri = item.uri,
                        sourceDurationMs = safeDuration,
                        trimStartMs = 0L,
                        trimEndMs = safeDuration
                    )
                }
                val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(existing.clips + newClips)
                val updated = existing.copy(
                    updatedAtEpochMs = now,
                    clips = syncedClips
                )
                projectRepository.saveProject(updated)
                cloudSyncPort?.requestAutoSync()
            }.onSuccess {
                _uiState.update { it.copy(isCreatingProject = false, selectedItemIds = emptyList()) }
                onClipsAdded()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCreatingProject = false,
                        errorMessage = error.message ?: "Failed to add clips to project"
                    )
                }
            }
        }
    }

    fun addBundledDemoClipToProject(projectId: String, onClipsAdded: () -> Unit) {
        if (_uiState.value.isCreatingProject) return
        _uiState.update { it.copy(isCreatingProject = true) }
        viewModelScope.launch {
            runCatching {
                val existing = projectRepository.getProjectById(projectId)
                    ?: error("Project '$projectId' not found")
                val now = nowEpochMs()
                val demoClip = VideoClip(
                    id = "clip_${now}_${existing.clips.size + 1}",
                    sourceUri = FirstLaunchSeeder.DEMO_VIDEO_ASSET_PATH,
                    sourceDurationMs = 15_000L,
                    trimStartMs = 0L,
                    trimEndMs = 15_000L
                )
                val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(existing.clips + demoClip)
                val updated = existing.copy(
                    updatedAtEpochMs = now,
                    clips = syncedClips
                )
                projectRepository.saveProject(updated)
                cloudSyncPort?.requestAutoSync()
            }.onSuccess {
                _uiState.update { it.copy(isCreatingProject = false) }
                onClipsAdded()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isCreatingProject = false,
                        errorMessage = error.message ?: "Failed to add demo clip to project"
                    )
                }
            }
        }
    }

    private fun observeAlbums() {
        albumsJob?.cancel()
        albumsJob = viewModelScope.launch {
            mediaPicker.observeAlbums()
                .catch { /* Ignore album query glitches, keep Recents usable */ }
                .collect { albums ->
                    _uiState.update { it.copy(albums = albums) }
                }
        }
    }

    private fun observeMedia(albumId: String?) {
        mediaJob?.cancel()
        mediaJob = viewModelScope.launch {
            mediaPicker.observeMedia(albumId)
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Failed to query device media"
                        )
                    }
                }
                .collect { items ->
                    _uiState.update { it.copy(isLoading = false, mediaItems = items) }
                    extractGridThumbnails(items)
                }
        }
    }

    private fun extractGridThumbnails(items: List<LocalMediaItem>) {
        items.take(60).forEach { item ->
            if (!requestedThumbIds.add(item.id)) return@forEach
            viewModelScope.launch {
                val ts = (item.durationMs / 4L).coerceIn(0L, 1_000L)
                frameExtractor.extractFrame(
                    sourceUri = item.uri,
                    timestampMs = ts,
                    targetWidthPx = 240,
                    targetHeightPx = 240
                ).onSuccess { frame ->
                    if (frame.imageBytes.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(thumbnails = state.thumbnails + (item.id to frame.imageBytes))
                        }
                    }
                }
            }
        }
    }

    private fun inferAspectRatio(width: Int, height: Int): AspectRatio {
        if (width <= 0 || height <= 0) return AspectRatio.RATIO_9_16
        val ratio = width.toFloat() / height.toFloat()
        return when {
            ratio > 1.35f -> AspectRatio.RATIO_16_9
            ratio > 0.92f -> AspectRatio.RATIO_1_1
            ratio > 0.72f -> AspectRatio.RATIO_4_5
            else -> AspectRatio.RATIO_9_16
        }
    }
}
