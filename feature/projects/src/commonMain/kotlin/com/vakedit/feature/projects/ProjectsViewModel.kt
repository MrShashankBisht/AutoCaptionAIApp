package com.vakedit.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AutoSyncStatus
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.projects.util.formatDurationMmSs
import com.vakedit.feature.projects.util.formatEpochDate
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
    val errorMessage: String? = null,
    val session: AuthSession? = null,
    val environmentName: String = "production",
    val apiBaseUrl: String = "https://vakedit.com",
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val autoSyncStatus: AutoSyncStatus = AutoSyncStatus.IDLE,
    val pendingSyncCount: Int = 0,
    val isAuthBusy: Boolean = false,
    val showAccountDialog: Boolean = false,
    val showDeleteAccountConfirm: Boolean = false,
    val syncStatusMessage: String? = null
)

/**
 * State holder for [ProjectsDashboardScreen], orchestrating Room KMP draft seeding,
 * observation, cover thumbnail extraction, CRUD actions, OAuth2 login, and Cloud Sync.
 */
class ProjectsViewModel(
    private val projectRepository: ProjectRepository,
    private val frameExtractor: FrameExtractorPort,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val cloudAuthPort: CloudAuthPort? = null,
    private val cloudSyncPort: CloudSyncPort? = null,
    private val googleSignInPort: GoogleSignInPort? = null,
    environmentConfig: AppEnvironmentConfig = AppEnvironmentConfig()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProjectsUiState(
            environmentName = environmentConfig.envName,
            apiBaseUrl = environmentConfig.apiBaseUrl,
            session = cloudAuthPort?.sessionState?.value
        )
    )
    val uiState: StateFlow<ProjectsUiState> = _uiState.asStateFlow()

    private val requestedCoverKeys = mutableSetOf<String>()

    init {
        seedAndObserveProjects()
        observeCloudSession()
        observeGoogleSignInCallbacks()
        observeCloudSyncState()
    }

    private fun observeCloudSyncState() {
        val sync = cloudSyncPort ?: return
        viewModelScope.launch {
            sync.syncState.collect { syncState ->
                _uiState.update { state ->
                    val statusBanner = when {
                        syncState.status == AutoSyncStatus.SYNCED &&
                            state.session != null &&
                            syncState.lastMessage != null -> syncState.lastMessage
                        syncState.status == AutoSyncStatus.OFFLINE_QUEUED &&
                            syncState.pendingChangesCount > 0 -> syncState.lastMessage
                        else -> state.syncStatusMessage
                    }
                    state.copy(
                        isOnline = syncState.isOnline,
                        autoSyncStatus = syncState.status,
                        pendingSyncCount = syncState.pendingChangesCount,
                        isSyncing = syncState.status == AutoSyncStatus.SYNCING,
                        syncStatusMessage = statusBanner
                    )
                }
            }
        }
    }

    private fun observeGoogleSignInCallbacks() {
        val launcher = googleSignInPort ?: return
        val auth = cloudAuthPort ?: return
        viewModelScope.launch {
            launcher.authCallbackTickets.collect { ticketResult ->
                ticketResult.onSuccess { ticket ->
                    _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
                    auth.completeGoogleTicket(ticket)
                        .onSuccess { session ->
                            _uiState.update {
                                it.copy(
                                    isAuthBusy = false,
                                    session = session,
                                    showAccountDialog = false,
                                    syncStatusMessage = "Signed in as ${session.user.displayName}"
                                )
                            }
                            syncNow()
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    isAuthBusy = false,
                                    errorMessage = err.message ?: "Google sign-in failed"
                                )
                            }
                        }
                }.onFailure { err ->
                    val friendlyError = when (err.message?.trim()) {
                        "access_denied" -> "Google sign-in was cancelled"
                        else -> err.message ?: "Google sign-in cancelled"
                    }
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            errorMessage = friendlyError
                        )
                    }
                }
            }
        }
    }

    private fun observeCloudSession() {
        val auth = cloudAuthPort ?: return
        viewModelScope.launch {
            auth.restoreSession()
            auth.sessionState.collect { session ->
                _uiState.update { it.copy(session = session) }
            }
        }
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

    fun openAccountDialog() {
        _uiState.update { it.copy(showAccountDialog = true) }
    }

    fun dismissAccountDialog() {
        _uiState.update { it.copy(showAccountDialog = false) }
    }

    fun signInWithGoogle() {
        val auth = cloudAuthPort ?: return
        val launcher = googleSignInPort ?: run {
            _uiState.update { it.copy(errorMessage = "Google sign-in launcher is unavailable on this device") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
            val statusResult = auth.checkGoogleOAuthStatus()
            val status = statusResult.getOrNull()
            if (statusResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        errorMessage = statusResult.exceptionOrNull()?.message
                            ?: "Unable to reach server for Google Sign-In"
                    )
                }
                return@launch
            }
            if (status?.enabled != true) {
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        errorMessage = status?.message
                            ?: "Google Sign-In is not configured on this server yet."
                    )
                }
                return@launch
            }
            launcher.launchGoogleSignIn(_uiState.value.apiBaseUrl)
                .onSuccess {
                    _uiState.update { it.copy(isAuthBusy = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            errorMessage = err.message ?: "Unable to launch Google Sign-In"
                        )
                    }
                }
        }
    }

    fun loginWithOAuth(
        provider: OAuthProvider,
        token: String,
        isAuthorizationCode: Boolean = false,
        redirectUri: String? = null
    ) {
        val auth = cloudAuthPort ?: return
        val trimmed = token.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a ${provider.displayName} OAuth2 token or code") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
            auth.loginWithOAuth(
                provider = provider,
                token = trimmed,
                isAuthorizationCode = isAuthorizationCode,
                redirectUri = redirectUri?.trim()?.takeIf { it.isNotEmpty() }
            ).onSuccess { session ->
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        session = session,
                        syncStatusMessage = "Signed in as ${session.user.displayName}"
                    )
                }
                syncNow()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        errorMessage = err.message ?: "${provider.displayName} sign-in failed"
                    )
                }
            }
        }
    }

    fun updateProfile(displayName: String, bio: String) {
        val auth = cloudAuthPort ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
            auth.updateProfile(
                displayName = displayName.trim().takeIf { it.isNotEmpty() },
                bio = bio.trim()
            ).onSuccess { profile ->
                _uiState.update { state ->
                    state.copy(
                        isAuthBusy = false,
                        session = state.session?.copy(user = profile),
                        syncStatusMessage = "Profile updated"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        errorMessage = err.message ?: "Unable to update profile"
                    )
                }
            }
        }
    }

    fun logout() {
        val auth = cloudAuthPort ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
            auth.logout()
            _uiState.update {
                it.copy(
                    isAuthBusy = false,
                    session = null,
                    showAccountDialog = false,
                    showDeleteAccountConfirm = false,
                    errorMessage = null,
                    syncStatusMessage = "Signed out (offline editing remains active)"
                )
            }
        }
    }

    fun requestDeleteAccount() {
        if (_uiState.value.session == null) return
        _uiState.update { it.copy(showDeleteAccountConfirm = true, errorMessage = null) }
    }

    fun dismissDeleteAccount() {
        _uiState.update { it.copy(showDeleteAccountConfirm = false) }
    }

    fun confirmDeleteAccount() {
        val auth = cloudAuthPort ?: return
        if (_uiState.value.session == null) {
            _uiState.update { it.copy(showDeleteAccountConfirm = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthBusy = true,
                    showDeleteAccountConfirm = false,
                    errorMessage = null
                )
            }
            auth.deleteAccount()
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            session = null,
                            showAccountDialog = false,
                            showDeleteAccountConfirm = false,
                            errorMessage = null,
                            syncStatusMessage = "VakEdit Cloud account permanently deleted"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            showDeleteAccountConfirm = false,
                            errorMessage = err.message ?: "Unable to delete account"
                        )
                    }
                }
        }
    }

    fun syncNow() {
        val sync = cloudSyncPort ?: return
        if (_uiState.value.session == null) {
            _uiState.update { it.copy(showAccountDialog = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            sync.syncAll()
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncStatusMessage = "Synced ${summary.pushedCount} pushed, ${summary.pulledCount} pulled, ${summary.stylesSyncedCount} styles"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            errorMessage = err.message ?: "Cloud sync failed"
                        )
                    }
                }
        }
    }

    fun clearSyncStatus() {
        _uiState.update { it.copy(syncStatusMessage = null) }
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
                .onSuccess { cloudSyncPort?.requestAutoSync() }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to rename project") }
                }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            runCatching { projectRepository.duplicateProject(projectId) }
                .onSuccess { cloudSyncPort?.requestAutoSync() }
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
                .onSuccess { cloudSyncPort?.requestAutoSync() }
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
