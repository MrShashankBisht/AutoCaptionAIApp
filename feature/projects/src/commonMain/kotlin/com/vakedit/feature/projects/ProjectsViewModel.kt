package com.vakedit.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppPreferences
import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.AutoSyncStatus
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.projects.util.formatDurationMmSs
import com.vakedit.feature.projects.util.formatEpochDate
import com.vakedit.feature.projects.util.formatRelativeDayGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

enum class DashboardTab(val routeKey: String, val label: String) {
    HOME("HOME", "Home"),
    SEARCH("SEARCH", "Search"),
    TUTORIALS("TUTORIALS", "Tutorials"),
    PROFILE("PROFILE", "Profile");

    companion object {
        fun fromKey(key: String?): DashboardTab =
            entries.firstOrNull { it.routeKey.equals(key, ignoreCase = true) } ?: HOME
    }
}

enum class HomeProjectFilter(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    CAPTIONS("Captions"),
    SYNCED("Synced"),
    TEMPLATES("Templates")
}

data class ProjectCardUiModel(
    val id: String,
    val title: String,
    val formattedDate: String,
    val dateGroupLabel: String,
    val formattedDuration: String,
    val coverUri: String?,
    val clipCount: Int,
    val folderId: String = ProjectFolder.DEFAULT_ID,
    val folderName: String = "Default",
    val aspectRatioLabel: String = "9:16",
    val hasCaptions: Boolean = false,
    val isSyncedToCloud: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
    val deletedAtFormatted: String? = null
)

data class FolderUiModel(
    val id: String,
    val name: String,
    val isSystem: Boolean,
    val colorHex: Long,
    val projectCount: Int
)

data class ProjectsUiState(
    val activeTab: DashboardTab = DashboardTab.HOME,
    val isLoading: Boolean = true,
    val projects: List<ProjectCardUiModel> = emptyList(),
    val trashedProjects: List<ProjectCardUiModel> = emptyList(),
    val folders: List<FolderUiModel> = emptyList(),
    val selectedFolderId: String? = null,
    val searchQuery: String = "",
    val homeFilter: HomeProjectFilter = HomeProjectFilter.ALL,
    val isMultiSelectMode: Boolean = false,
    val selectedProjectIds: Set<String> = emptySet(),
    val isGridMode: Boolean = false,
    val isBannerDismissed: Boolean = false,
    val thumbnails: Map<String, ByteArray> = emptyMap(),
    val discoverSearchQuery: String = "",
    val selectedDiscoverCategory: String = "All",
    val savedTemplates: List<VakProjectTemplate> = emptyList(),
    val savedStylesCount: Int = 0,
    val selectedTutorialCategory: TutorialCategory = TutorialCategory.ALL,
    val activeTutorial: TutorialGuideItem? = null,
    val preferences: AppPreferences = AppPreferences(),
    val pendingDeleteProject: ProjectCardUiModel? = null,
    val pendingPermanentDeleteProject: ProjectCardUiModel? = null,
    val showEmptyTrashConfirm: Boolean = false,
    val pendingRenameProject: ProjectCardUiModel? = null,
    val pendingMoveProjectIds: List<String>? = null,
    val showNewFolderDialog: Boolean = false,
    val pendingRenameFolder: FolderUiModel? = null,
    val pendingDeleteFolder: FolderUiModel? = null,
    val errorMessage: String? = null,
    val session: AuthSession? = null,
    val environmentName: String = "production",
    val apiBaseUrl: String = "https://vakedit.com",
    val appVersionName: String = "1.0.0",
    val appVersionCode: Long = 1L,
    val updateState: AppUpdateState = AppUpdateState(),
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val autoSyncStatus: AutoSyncStatus = AutoSyncStatus.IDLE,
    val pendingSyncCount: Int = 0,
    val isAuthBusy: Boolean = false,
    val showAccountDialog: Boolean = false,
    val showDeleteAccountConfirm: Boolean = false,
    val showHelpCenterDialog: Boolean = false,
    val showPrivacyPolicyDialog: Boolean = false,
    val syncStatusMessage: String? = null
) {
    val activeFolder: FolderUiModel?
        get() = selectedFolderId?.let { id -> folders.firstOrNull { it.id == id } }

    val filteredProjects: List<ProjectCardUiModel>
        get() {
            val q = searchQuery.trim()
            return projects.filter { project ->
                val matchesFolder = selectedFolderId == null || project.folderId == selectedFolderId
                val matchesFilter = when (homeFilter) {
                    HomeProjectFilter.ALL, HomeProjectFilter.RECENT, HomeProjectFilter.TEMPLATES -> true
                    HomeProjectFilter.CAPTIONS -> project.hasCaptions
                    HomeProjectFilter.SYNCED -> project.isSyncedToCloud
                }
                val matchesQuery = q.isEmpty() ||
                    project.title.contains(q, ignoreCase = true) ||
                    project.folderName.contains(q, ignoreCase = true)
                matchesFolder && matchesFilter && matchesQuery
            }.let { list ->
                if (homeFilter == HomeProjectFilter.RECENT) list.take(10) else list
            }
        }
}

/**
 * Unified state holder for the 4-tab Dashboard Shell (Home, Search/Discover, Tutorials, Profile),
 * Folder Management, Project Trash, App Settings, Cloud Auth/Sync, and cover extraction.
 */
class ProjectsViewModel(
    private val projectRepository: ProjectRepository,
    private val frameExtractor: FrameExtractorPort,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val cloudAuthPort: CloudAuthPort? = null,
    private val cloudSyncPort: CloudSyncPort? = null,
    private val googleSignInPort: GoogleSignInPort? = null,
    environmentConfig: AppEnvironmentConfig = AppEnvironmentConfig(),
    private val projectFolderRepository: ProjectFolderRepository? = null,
    private val appPreferencesPort: AppPreferencesPort? = null,
    private val appUpdatePort: AppUpdatePort? = null,
    private val snapshotRepository: ProjectSnapshotRepository? = null,
    private val textStyleRepository: TextStyleRepository? = null,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProjectsUiState(
            environmentName = environmentConfig.envName,
            apiBaseUrl = environmentConfig.apiBaseUrl,
            appVersionName = environmentConfig.appVersionName,
            appVersionCode = environmentConfig.appVersionCode,
            updateState = appUpdatePort?.updateState?.value ?: AppUpdateState(
                currentVersionName = environmentConfig.appVersionName,
                currentVersionCode = environmentConfig.appVersionCode,
                platformTarget = environmentConfig.platformTarget
            ),
            session = cloudAuthPort?.sessionState?.value,
            preferences = appPreferencesPort?.preferences?.value ?: AppPreferences(),
            isBannerDismissed = appPreferencesPort?.preferences?.value?.isHomeBannerDismissed ?: false,
            isGridMode = appPreferencesPort?.preferences?.value?.isProjectGridMode ?: false
        )
    )
    val uiState: StateFlow<ProjectsUiState> = _uiState.asStateFlow()

    private val requestedCoverKeys = mutableSetOf<String>()
    private var latestRawProjects: List<VideoProject> = emptyList()
    private var latestRawFolders: List<ProjectFolder> = emptyList()
    private var syncedIds: Set<String> = emptySet()

    init {
        seedAndObserveProjects()
        observeFolders()
        observeTrash()
        observePreferences()
        observeAppUpdates()
        observeTemplatesAndStyles()
        observeCloudSession()
        observeGoogleSignInCallbacks()
        observeCloudSyncState()
    }

    private fun observeAppUpdates() {
        val port = appUpdatePort ?: return
        viewModelScope.launch {
            port.updateState.collect { upd ->
                _uiState.update { it.copy(updateState = upd) }
            }
        }
    }

    private fun observePreferences() {
        val prefsPort = appPreferencesPort ?: return
        viewModelScope.launch {
            prefsPort.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        isBannerDismissed = prefs.isHomeBannerDismissed,
                        isGridMode = prefs.isProjectGridMode
                    )
                }
            }
        }
    }

    private fun observeTemplatesAndStyles() {
        snapshotRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeTemplates()
                    .catch { }
                    .collect { templates ->
                        _uiState.update { it.copy(savedTemplates = templates) }
                    }
            }
        }
        textStyleRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeAllStyles()
                    .catch { }
                    .collect { styles ->
                        _uiState.update { it.copy(savedStylesCount = styles.size) }
                    }
            }
        }
    }

    private fun observeFolders() {
        val folderRepo = projectFolderRepository ?: run {
            latestRawFolders = listOf(
                ProjectFolder(ProjectFolder.DEFAULT_ID, "Default", 0L, isSystem = true, 0xFF7A78FFL),
                ProjectFolder(ProjectFolder.IMPORTED_ID, "Imported", 1L, isSystem = true, 0xFF5EB5F7L)
            )
            recomputeFolderAndProjectCards()
            return
        }
        viewModelScope.launch {
            runCatching { folderRepo.ensureSystemFolders() }
            folderRepo.observeFolders()
                .catch { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Failed to load folders") }
                }
                .collect { folders ->
                    latestRawFolders = folders.ifEmpty {
                        listOf(
                            ProjectFolder(ProjectFolder.DEFAULT_ID, "Default", 0L, isSystem = true, 0xFF7A78FFL),
                            ProjectFolder(ProjectFolder.IMPORTED_ID, "Imported", 1L, isSystem = true, 0xFF5EB5F7L)
                        )
                    }
                    recomputeFolderAndProjectCards()
                }
        }
    }

    private fun observeTrash() {
        viewModelScope.launch {
            projectRepository.observeTrashedProjects()
                .catch { }
                .collect { trashed ->
                    val folderNames = latestRawFolders.associate { it.id to it.name }
                    val models = trashed.map { toCardModel(it, folderNames) }
                    _uiState.update { it.copy(trashedProjects = models) }
                    extractMissingCovers(trashed)
                }
        }
    }

    private fun observeCloudSyncState() {
        val sync = cloudSyncPort ?: return
        viewModelScope.launch {
            sync.syncState.collect { syncState ->
                refreshSyncedIds()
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
                    latestRawProjects = projects
                    refreshSyncedIds()
                    recomputeFolderAndProjectCards()
                    extractMissingCovers(projects)
                }
        }
    }

    private suspend fun refreshSyncedIds() {
        val metas = runCatching { projectRepository.getAllSyncMetadata() }.getOrDefault(emptyList())
        syncedIds = metas.filter { !it.isDirty && it.remoteId != null }.map { it.projectId }.toSet()
        if (latestRawProjects.isNotEmpty()) {
            recomputeFolderAndProjectCards()
        }
    }

    private fun recomputeFolderAndProjectCards() {
        val folderList = latestRawFolders.ifEmpty {
            listOf(
                ProjectFolder(ProjectFolder.DEFAULT_ID, "Default", 0L, isSystem = true, 0xFF7A78FFL),
                ProjectFolder(ProjectFolder.IMPORTED_ID, "Imported", 1L, isSystem = true, 0xFF5EB5F7L)
            )
        }
        val folderNames = folderList.associate { it.id to it.name }
        val countsByFolder = latestRawProjects.groupingBy {
            if (it.folderId in folderNames) it.folderId else ProjectFolder.DEFAULT_ID
        }.eachCount()

        val folderModels = folderList.map { folder ->
            FolderUiModel(
                id = folder.id,
                name = folder.name,
                isSystem = folder.isSystem,
                colorHex = folder.colorHex,
                projectCount = countsByFolder[folder.id] ?: 0
            )
        }
        val projectModels = latestRawProjects.map { toCardModel(it, folderNames) }
        _uiState.update { state ->
            val validSelectedFolder = state.selectedFolderId?.takeIf { id ->
                folderModels.any { it.id == id }
            }
            state.copy(
                isLoading = false,
                folders = folderModels,
                selectedFolderId = validSelectedFolder,
                projects = projectModels
            )
        }
    }

    fun selectTab(tab: DashboardTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                isMultiSelectMode = false,
                selectedProjectIds = emptySet()
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectHomeFilter(filter: HomeProjectFilter) {
        if (filter == HomeProjectFilter.TEMPLATES) {
            _uiState.update { it.copy(activeTab = DashboardTab.SEARCH) }
        } else {
            _uiState.update { it.copy(homeFilter = filter) }
        }
    }

    fun dismissHomeBanner() {
        _uiState.update { it.copy(isBannerDismissed = true) }
        viewModelScope.launch { appPreferencesPort?.setHomeBannerDismissed(true) }
    }

    fun toggleGridMode() {
        val next = !_uiState.value.isGridMode
        _uiState.update { it.copy(isGridMode = next) }
        viewModelScope.launch { appPreferencesPort?.setProjectGridMode(next) }
    }

    fun selectFolder(folderId: String?) {
        _uiState.update {
            it.copy(
                selectedFolderId = folderId,
                isMultiSelectMode = false,
                selectedProjectIds = emptySet()
            )
        }
    }

    fun openNewFolderDialog() {
        _uiState.update { it.copy(showNewFolderDialog = true) }
    }

    fun dismissNewFolderDialog() {
        _uiState.update { it.copy(showNewFolderDialog = false) }
    }

    fun createFolder(name: String) {
        val repo = projectFolderRepository ?: return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _uiState.update { it.copy(showNewFolderDialog = false) }
        viewModelScope.launch {
            repo.createFolder(trimmed)
                .onSuccess { folder ->
                    _uiState.update { it.copy(syncStatusMessage = "Created folder '${folder.name}'") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to create folder") }
                }
        }
    }

    fun requestRenameFolder(folder: FolderUiModel) {
        if (folder.isSystem) return
        _uiState.update { it.copy(pendingRenameFolder = folder) }
    }

    fun dismissRenameFolder() {
        _uiState.update { it.copy(pendingRenameFolder = null) }
    }

    fun confirmRenameFolder(newName: String) {
        val target = _uiState.value.pendingRenameFolder ?: return
        val repo = projectFolderRepository ?: return
        _uiState.update { it.copy(pendingRenameFolder = null) }
        viewModelScope.launch {
            repo.renameFolder(target.id, newName)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to rename folder") }
                }
        }
    }

    fun requestDeleteFolder(folder: FolderUiModel) {
        if (folder.isSystem) return
        _uiState.update { it.copy(pendingDeleteFolder = folder) }
    }

    fun dismissDeleteFolder() {
        _uiState.update { it.copy(pendingDeleteFolder = null) }
    }

    fun confirmDeleteFolder() {
        val target = _uiState.value.pendingDeleteFolder ?: return
        val repo = projectFolderRepository ?: return
        _uiState.update { it.copy(pendingDeleteFolder = null) }
        viewModelScope.launch {
            repo.deleteFolder(target.id)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            selectedFolderId = if (it.selectedFolderId == target.id) null else it.selectedFolderId,
                            syncStatusMessage = "Deleted folder '${target.name}'; projects moved to Default"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to delete folder") }
                }
        }
    }

    fun toggleMultiSelectMode() {
        _uiState.update { state ->
            val next = !state.isMultiSelectMode
            state.copy(
                isMultiSelectMode = next,
                selectedProjectIds = if (next) state.selectedProjectIds else emptySet()
            )
        }
    }

    fun toggleProjectSelection(projectId: String) {
        _uiState.update { state ->
            val next = if (projectId in state.selectedProjectIds) {
                state.selectedProjectIds - projectId
            } else {
                state.selectedProjectIds + projectId
            }
            state.copy(selectedProjectIds = next)
        }
    }

    fun requestMoveProjectsToFolder(projectIds: List<String>) {
        if (projectIds.isEmpty()) return
        _uiState.update { it.copy(pendingMoveProjectIds = projectIds) }
    }

    fun dismissMoveProjectsDialog() {
        _uiState.update { it.copy(pendingMoveProjectIds = null) }
    }

    fun confirmMoveProjectsToFolder(folderId: String) {
        val ids = _uiState.value.pendingMoveProjectIds ?: return
        _uiState.update {
            it.copy(
                pendingMoveProjectIds = null,
                isMultiSelectMode = false,
                selectedProjectIds = emptySet()
            )
        }
        viewModelScope.launch {
            runCatching { projectRepository.moveProjectsToFolder(ids, folderId) }
                .onSuccess {
                    val fName = _uiState.value.folders.firstOrNull { it.id == folderId }?.name ?: "folder"
                    _uiState.update { it.copy(syncStatusMessage = "Moved ${ids.size} project(s) to $fName") }
                    cloudSyncPort?.requestAutoSync()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to move project(s)") }
                }
        }
    }

    fun trashSelectedProjects() {
        val ids = _uiState.value.selectedProjectIds.toList()
        if (ids.isEmpty()) return
        _uiState.update { it.copy(isMultiSelectMode = false, selectedProjectIds = emptySet()) }
        viewModelScope.launch {
            runCatching { projectRepository.moveProjectsToTrash(ids) }
                .onSuccess {
                    _uiState.update { it.copy(syncStatusMessage = "Moved ${ids.size} project(s) to Trash") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to move to Trash") }
                }
        }
    }

    fun updateDiscoverSearchQuery(query: String) {
        _uiState.update { it.copy(discoverSearchQuery = query) }
    }

    fun selectDiscoverCategory(category: String) {
        _uiState.update { it.copy(selectedDiscoverCategory = category) }
    }

    fun selectTutorialCategory(category: TutorialCategory) {
        _uiState.update { it.copy(selectedTutorialCategory = category) }
    }

    fun openTutorial(tutorial: TutorialGuideItem) {
        _uiState.update { it.copy(activeTutorial = tutorial) }
    }

    fun dismissTutorial() {
        _uiState.update { it.copy(activeTutorial = null) }
    }

    fun openHelpCenter() {
        _uiState.update { it.copy(showHelpCenterDialog = true) }
    }

    fun dismissHelpCenter() {
        _uiState.update { it.copy(showHelpCenterDialog = false) }
    }

    fun openPrivacyPolicyDialog() {
        _uiState.update { it.copy(showPrivacyPolicyDialog = true) }
    }

    fun dismissPrivacyPolicyDialog() {
        _uiState.update { it.copy(showPrivacyPolicyDialog = false) }
    }

    fun cycleDefaultAspectRatio() {
        val current = _uiState.value.preferences.defaultAspectRatio
        val cycle = listOf(
            AspectRatio.RATIO_9_16,
            AspectRatio.RATIO_16_9,
            AspectRatio.RATIO_1_1,
            AspectRatio.RATIO_4_5
        )
        val idx = cycle.indexOf(current)
        val next = if (idx < 0) cycle.first() else cycle[(idx + 1) % cycle.size]
        viewModelScope.launch { appPreferencesPort?.setDefaultAspectRatio(next) }
    }

    fun setDefaultAspectRatio(aspectRatio: AspectRatio) {
        viewModelScope.launch { appPreferencesPort?.setDefaultAspectRatio(aspectRatio) }
    }

    fun setAutoSaveEnabled(enabled: Boolean) {
        viewModelScope.launch { appPreferencesPort?.setAutoSaveEnabled(enabled) }
    }

    fun setMagneticSnapDefault(enabled: Boolean) {
        viewModelScope.launch { appPreferencesPort?.setMagneticSnapDefault(enabled) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { appPreferencesPort?.setAutoCheckUpdates(enabled) }
    }

    fun checkForUpdates(manual: Boolean = true) {
        val port = appUpdatePort ?: return
        viewModelScope.launch {
            port.checkForUpdates(manual = manual)
        }
    }

    fun startOrContinueUpdate() {
        val port = appUpdatePort ?: return
        viewModelScope.launch {
            port.startOrContinueUpdate()
        }
    }

    fun completeAppUpdate() {
        val port = appUpdatePort ?: return
        viewModelScope.launch {
            port.completeUpdate()
        }
    }

    fun openUpdatePermissionSettings() {
        val port = appUpdatePort ?: return
        viewModelScope.launch {
            port.openUnknownSourcesPermissionSettings()
        }
    }

    fun dismissUpdateDialog(skipThisVersion: Boolean = false) {
        appUpdatePort?.dismissUpdatePrompt(skipThisVersion = skipThisVersion)
    }

    fun openUpdateDialog() {
        appUpdatePort?.openUpdatePrompt()
    }

    fun clearUpdateError() {
        appUpdatePort?.clearError()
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
            runCatching { projectRepository.moveToTrash(target.id) }
                .onSuccess {
                    _uiState.update { it.copy(syncStatusMessage = "Moved '${target.title}' to Project Trash") }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to move project to trash") }
                }
        }
    }

    fun restoreFromTrash(projectId: String) {
        viewModelScope.launch {
            runCatching { projectRepository.restoreFromTrash(projectId) }
                .onSuccess {
                    _uiState.update { it.copy(syncStatusMessage = "Restored project from Trash") }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to restore project") }
                }
        }
    }

    fun requestPermanentDelete(project: ProjectCardUiModel) {
        _uiState.update { it.copy(pendingPermanentDeleteProject = project) }
    }

    fun dismissPermanentDelete() {
        _uiState.update { it.copy(pendingPermanentDeleteProject = null) }
    }

    fun confirmPermanentDelete() {
        val target = _uiState.value.pendingPermanentDeleteProject ?: return
        _uiState.update { it.copy(pendingPermanentDeleteProject = null) }
        viewModelScope.launch {
            runCatching { projectRepository.deleteProject(target.id) }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to permanently delete project") }
                }
        }
    }

    fun requestEmptyTrash() {
        if (_uiState.value.trashedProjects.isEmpty()) return
        _uiState.update { it.copy(showEmptyTrashConfirm = true) }
    }

    fun dismissEmptyTrash() {
        _uiState.update { it.copy(showEmptyTrashConfirm = false) }
    }

    fun confirmEmptyTrash() {
        _uiState.update { it.copy(showEmptyTrashConfirm = false) }
        viewModelScope.launch {
            runCatching { projectRepository.emptyTrash() }
                .onSuccess { _uiState.update { it.copy(syncStatusMessage = "Emptied Project Trash") } }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "Unable to empty Trash") }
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

    private fun toCardModel(
        project: VideoProject,
        folderNames: Map<String, String>
    ): ProjectCardUiModel {
        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val resolvedFolderId = if (project.folderId in folderNames) project.folderId else ProjectFolder.DEFAULT_ID
        val now = nowEpochMs()
        return ProjectCardUiModel(
            id = project.id,
            title = project.title,
            formattedDate = formatEpochDate(project.updatedAtEpochMs),
            dateGroupLabel = formatRelativeDayGroup(project.updatedAtEpochMs, now),
            formattedDuration = formatDurationMmSs(totalMs),
            coverUri = project.clips.firstOrNull()?.sourceUri,
            clipCount = project.clips.size,
            folderId = resolvedFolderId,
            folderName = folderNames[resolvedFolderId] ?: "Default",
            aspectRatioLabel = project.aspectRatio.label,
            hasCaptions = project.textLayers.isNotEmpty(),
            isSyncedToCloud = project.id in syncedIds,
            updatedAtEpochMs = project.updatedAtEpochMs,
            deletedAtFormatted = project.deletedAtEpochMs?.let(::formatEpochDate)
        )
    }
}
