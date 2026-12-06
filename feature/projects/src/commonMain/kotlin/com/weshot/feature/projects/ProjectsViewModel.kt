package com.weshot.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.feature.projects.util.formatDurationMmSs
import com.weshot.feature.projects.util.formatEpochDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProjectCardUiModel(
    val id: String,
    val title: String,
    val formattedDate: String,
    val formattedDuration: String,
    val coverUri: String?,
    val clipCount: Int
)

data class ProjectsUiState(
    val isLoading: Boolean = true,
    val projects: List<ProjectCardUiModel> = emptyList(),
    val thumbnails: Map<String, ByteArray> = emptyMap(),
    val pendingDeleteProject: ProjectCardUiModel? = null,
    val pendingRenameProject: ProjectCardUiModel? = null,
    val errorMessage: String? = null
)

/**
 * State holder for [ProjectsDashboardScreen], orchestrating offline Room KMP
 * draft seeding, observation, cover thumbnail extraction, and CRUD actions.
 */
class ProjectsViewModel(
    private val projectRepository: ProjectRepository,
    private val frameExtractor: FrameExtractorPort,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectsUiState())
    val uiState: StateFlow<ProjectsUiState> = _uiState.asStateFlow()

    private val requestedCoverKeys = mutableSetOf<String>()

    init {
        seedAndObserveProjects()
    }

    private fun seedAndObserveProjects() {
        viewModelScope.launch {
            runCatching { projectRepository.seedDemoProjectIfEmpty() }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Failed to initialize projects") }
                }

            projectRepository.observeAllProjects()
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Failed to load saved projects"
                        )
                    }
                }
                .collect { projects ->
                    val cards = projects.map(::toCardModel)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            projects = cards
                        )
                    }
                    extractMissingCovers(projects)
                }
        }
    }

    fun requestRename(project: ProjectCardUiModel) {
        _uiState.update { it.copy(pendingRenameProject = project) }
    }

    fun dismissRename() {
        _uiState.update { it.copy(pendingRenameProject = null) }
    }

    fun confirmRename(newTitle: String) {
        val target = _uiState.value.pendingRenameProject ?: return
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return
        _uiState.update { it.copy(pendingRenameProject = null) }
        viewModelScope.launch {
            runCatching { projectRepository.renameProject(target.id, trimmed) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to rename project") }
                }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            runCatching { projectRepository.duplicateProject(projectId) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to duplicate project") }
                }
        }
    }

    fun requestDelete(project: ProjectCardUiModel) {
        _uiState.update { it.copy(pendingDeleteProject = project) }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(pendingDeleteProject = null) }
    }

    fun confirmDelete() {
        val target = _uiState.value.pendingDeleteProject ?: return
        _uiState.update { it.copy(pendingDeleteProject = null) }
        viewModelScope.launch {
            runCatching { projectRepository.deleteProject(target.id) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to delete project") }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun extractMissingCovers(projects: List<VideoProject>) {
        projects.forEach { project ->
            val firstClip = project.clips.firstOrNull() ?: return@forEach
            val key = "${project.id}:${firstClip.sourceUri}:${firstClip.trimStartMs}"
            if (!requestedCoverKeys.add(key)) return@forEach

            viewModelScope.launch {
                val sampleTs = (firstClip.trimStartMs + 400L).coerceAtMost(firstClip.trimEndMs)
                frameExtractor.extractFrame(
                    sourceUri = firstClip.sourceUri,
                    timestampMs = sampleTs,
                    targetWidthPx = 480,
                    targetHeightPx = 320
                ).onSuccess { frame ->
                    if (frame.imageBytes.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(thumbnails = state.thumbnails + (project.id to frame.imageBytes))
                        }
                    }
                }
            }
        }
    }

    private fun toCardModel(project: VideoProject): ProjectCardUiModel {
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        return ProjectCardUiModel(
            id = project.id,
            title = project.title,
            formattedDate = formatEpochDate(project.updatedAtEpochMs),
            formattedDuration = formatDurationMmSs(totalMs),
            coverUri = project.clips.firstOrNull()?.sourceUri,
            clipCount = project.clips.size
        )
    }
}
