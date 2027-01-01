package com.vakedit.feature.projects

import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppPreferences
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CloudSyncSummary
import com.vakedit.core.domain.model.CloudUserProfile
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.AutoSyncStatus
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.CloudSyncState
import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.GoogleOAuthStatus
import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectsAndMediaPickerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun projectsViewModel_seedsDemoAndSupportsRenameDuplicateDelete() = runTest {
        val repo = InMemoryProjectRepository()
        val vm = ProjectsViewModel(repo, FakeFrameExtractor())
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.projects.size)
        val demo = vm.uiState.value.projects.first()
        assertEquals("LIGHTHOUSE", demo.title)

        vm.requestRename(demo)
        vm.confirmRename("NORDIC LIGHTHOUSE")
        advanceUntilIdle()
        assertEquals("NORDIC LIGHTHOUSE", vm.uiState.value.projects.first().title)

        vm.duplicateProject(demo.id)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.projects.size)

        val copy = vm.uiState.value.projects.first { it.id != demo.id }
        vm.requestDelete(copy)
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.projects.size)
    }

    @Test
    fun mediaPickerViewModel_ordersSelectionAndCreatesProject() = runTest {
        val repo = InMemoryProjectRepository()
        val picker = FakeMediaPicker()
        val vm = MediaPickerViewModel(
            mediaPicker = picker,
            frameExtractor = FakeFrameExtractor(),
            projectRepository = repo,
            nowEpochMs = { 1_700_000_000_000L }
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasPermission)
        assertEquals(2, vm.uiState.value.mediaItems.size)

        vm.toggleSelection("m2")
        vm.toggleSelection("m1")
        assertEquals(1, vm.uiState.value.selectionOrderOf("m2"))
        assertEquals(2, vm.uiState.value.selectionOrderOf("m1"))

        var createdId: String? = null
        vm.createProjectFromSelection { createdId = it }
        advanceUntilIdle()

        assertNotNull(createdId)
        val saved = repo.getProjectById(createdId!!)
        assertNotNull(saved)
        assertEquals(2, saved.clips.size)
        assertEquals("file:///b.mp4", saved.clips[0].sourceUri)
        assertEquals("file:///a.mp4", saved.clips[1].sourceUri)
        assertEquals(3_000L, saved.clips[1].timelineStartMs)
        assertNull(vm.uiState.value.selectionOrderOf("m2"))
    }

    @Test
    fun mediaPickerViewModel_addClipsToExistingProjectAppendsClipsAndRecalculatesOffsets() = runTest {
        val repo = InMemoryProjectRepository()
        val mediaPicker = FakeMediaPicker()
        val vm = MediaPickerViewModel(
            mediaPicker = mediaPicker,
            frameExtractor = FakeFrameExtractor(),
            projectRepository = repo,
            nowEpochMs = { 9_000L }
        )
        advanceUntilIdle()

        var createdId: String? = null
        vm.toggleSelection("m1")
        vm.createProjectFromSelection { createdId = it }
        advanceUntilIdle()
        val projectId = createdId!!

        var addedCallbackCount = 0
        vm.toggleSelection("m2")
        vm.addClipsToProject(projectId) { addedCallbackCount++ }
        advanceUntilIdle()

        assertEquals(1, addedCallbackCount)
        val updated = repo.getProjectById(projectId)!!
        assertEquals(2, updated.clips.size)
        assertEquals("file:///a.mp4", updated.clips[0].sourceUri)
        assertEquals(0L, updated.clips[0].timelineStartMs)
        assertEquals("file:///b.mp4", updated.clips[1].sourceUri)
        assertEquals(5_000L, updated.clips[1].timelineStartMs)
        assertNull(vm.uiState.value.selectionOrderOf("m2"))
    }

    @Test
    fun projectsViewModel_oauthLoginProfileUpdateAndCloudSyncWork() = runTest {
        val repo = InMemoryProjectRepository()
        val auth = FakeCloudAuthPort()
        val sync = FakeCloudSyncPort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = auth,
            cloudSyncPort = sync,
            environmentConfig = AppEnvironmentConfig("https://dev.vakedit.com", "development")
        )
        advanceUntilIdle()

        assertEquals("development", vm.uiState.value.environmentName)
        assertNull(vm.uiState.value.session)

        vm.loginWithOAuth(OAuthProvider.GOOGLE, "token-123")
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.session)
        assertEquals("Editor", vm.uiState.value.session?.user?.displayName)
        assertTrue(sync.syncCalls >= 1)

        vm.updateProfile("Pro Editor", "Filmmaker")
        advanceUntilIdle()
        assertEquals("Pro Editor", vm.uiState.value.session?.user?.displayName)

        vm.logout()
        advanceUntilIdle()
        assertNull(vm.uiState.value.session)
    }

    @Test
    fun projectsViewModel_deleteAccountConfirmationAndExecutionWork() = runTest {
        val repo = InMemoryProjectRepository()
        val auth = FakeCloudAuthPort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = auth,
            cloudSyncPort = FakeCloudSyncPort()
        )
        advanceUntilIdle()

        vm.loginWithOAuth(OAuthProvider.GOOGLE, "token-123")
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.session)

        vm.openAccountDialog()
        vm.requestDeleteAccount()
        assertTrue(vm.uiState.value.showDeleteAccountConfirm)

        vm.dismissDeleteAccount()
        assertFalse(vm.uiState.value.showDeleteAccountConfirm)
        assertNotNull(vm.uiState.value.session)

        vm.requestDeleteAccount()
        vm.confirmDeleteAccount()
        advanceUntilIdle()

        assertEquals(1, auth.deleteAccountCalls)
        assertNull(vm.uiState.value.session)
        assertFalse(vm.uiState.value.showAccountDialog)
        assertFalse(vm.uiState.value.showDeleteAccountConfirm)
        assertEquals("VakEdit Cloud account permanently deleted", vm.uiState.value.syncStatusMessage)
    }

    @Test
    fun projectsViewModel_oneClickGoogleSignInLaunchesAndCompletesTicket() = runTest {
        val repo = InMemoryProjectRepository()
        val auth = FakeCloudAuthPort()
        val sync = FakeCloudSyncPort()
        val googleLauncher = FakeGoogleSignInPort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = auth,
            cloudSyncPort = sync,
            googleSignInPort = googleLauncher,
            environmentConfig = AppEnvironmentConfig("https://dev.vakedit.com", "development")
        )
        advanceUntilIdle()

        vm.openAccountDialog()
        vm.signInWithGoogle()
        advanceUntilIdle()
        assertEquals(1, googleLauncher.launchCount)

        googleLauncher.emitTicket("ticket-google-1")
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.session)
        assertEquals("Google Editor", vm.uiState.value.session?.user?.displayName)
        assertEquals(false, vm.uiState.value.showAccountDialog)
        assertTrue(sync.syncCalls >= 1)
    }

    @Test
    fun projectsViewModel_handlesColdStartTicketCancellationDisabledAndFailures() = runTest {
        // 1. Cold-start buffered callback: ticket emitted BEFORE ProjectsViewModel is created
        val coldLauncher = FakeGoogleSignInPort().apply {
            emitTicket("cold-start-ticket")
        }
        val coldAuth = FakeCloudAuthPort()
        val coldVm = ProjectsViewModel(
            projectRepository = InMemoryProjectRepository(),
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = coldAuth,
            cloudSyncPort = FakeCloudSyncPort(),
            googleSignInPort = coldLauncher
        )
        advanceUntilIdle()
        assertEquals("google-acc-cold-start-ticket", coldVm.uiState.value.session?.accessToken)

        // 2. access_denied cancellation maps to friendly message
        coldLauncher.emitError("access_denied")
        advanceUntilIdle()
        assertEquals("Google sign-in was cancelled", coldVm.uiState.value.errorMessage)
        assertFalse(coldVm.uiState.value.isAuthBusy)

        // 3. Disabled server OAuth surfaces config message without launching browser
        val disabledAuth = FakeCloudAuthPort().apply {
            googleStatusResult = Result.success(GoogleOAuthStatus(enabled = false, message = "Google Sign-In disabled"))
        }
        val disabledLauncher = FakeGoogleSignInPort()
        val disabledVm = ProjectsViewModel(
            projectRepository = InMemoryProjectRepository(),
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = disabledAuth,
            cloudSyncPort = FakeCloudSyncPort(),
            googleSignInPort = disabledLauncher
        )
        advanceUntilIdle()
        disabledVm.signInWithGoogle()
        advanceUntilIdle()
        assertEquals(0, disabledLauncher.launchCount)
        assertEquals("Google Sign-In disabled", disabledVm.uiState.value.errorMessage)
        assertFalse(disabledVm.uiState.value.isAuthBusy)

        // 4. Ticket exchange failure resets busy flag and exposes error
        val failAuth = FakeCloudAuthPort().apply {
            completeTicketError = IllegalStateException("Invalid or expired Google login ticket")
        }
        val failLauncher = FakeGoogleSignInPort()
        val failVm = ProjectsViewModel(
            projectRepository = InMemoryProjectRepository(),
            frameExtractor = FakeFrameExtractor(),
            cloudAuthPort = failAuth,
            cloudSyncPort = FakeCloudSyncPort(),
            googleSignInPort = failLauncher
        )
        advanceUntilIdle()
        failVm.openAccountDialog()
        failLauncher.emitTicket("expired-ticket")
        advanceUntilIdle()
        assertNull(failVm.uiState.value.session)
        assertFalse(failVm.uiState.value.isAuthBusy)
        assertEquals("Invalid or expired Google login ticket", failVm.uiState.value.errorMessage)
        assertTrue(failVm.uiState.value.showAccountDialog)
    }

    @Test
    fun projectsViewModel_supportsFoldersMoveMultiSelectAndTrashRestore() = runTest {
        val repo = InMemoryProjectRepository()
        val folderRepo = FakeProjectFolderRepository()
        val prefs = FakeAppPreferencesPort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            projectFolderRepository = folderRepo,
            appPreferencesPort = prefs
        )
        advanceUntilIdle()

        assertEquals(listOf("Default", "Imported"), vm.uiState.value.folders.map { it.name })
        assertEquals(1, vm.uiState.value.projects.size)
        val demo = vm.uiState.value.projects.first()

        // Create custom folder & move project via multi-select
        vm.createFolder("Client Reels")
        advanceUntilIdle()
        val customFolder = vm.uiState.value.folders.first { it.name == "Client Reels" }
        vm.toggleMultiSelectMode()
        vm.toggleProjectSelection(demo.id)
        vm.requestMoveProjectsToFolder(vm.uiState.value.selectedProjectIds.toList())
        vm.confirmMoveProjectsToFolder(customFolder.id)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isMultiSelectMode)
        assertEquals(customFolder.id, vm.uiState.value.projects.first().folderId)
        vm.selectFolder(customFolder.id)
        assertEquals(1, vm.uiState.value.filteredProjects.size)

        // Rename & delete custom folder -> projects return to Default (if repo reassigns) or UI deselects folder
        vm.requestRenameFolder(customFolder)
        vm.confirmRenameFolder("Reels Archive")
        advanceUntilIdle()
        val renamed = vm.uiState.value.folders.first { it.id == customFolder.id }
        assertEquals("Reels Archive", renamed.name)

        vm.requestDeleteFolder(renamed)
        vm.confirmDeleteFolder()
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedFolderId)
        assertFalse(vm.uiState.value.folders.any { it.id == customFolder.id })

        // Move to Trash -> appears in trashedProjects -> Restore -> returns to active projects
        val activeDemo = vm.uiState.value.projects.first()
        vm.requestDelete(activeDemo)
        vm.confirmDelete()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.projects.isEmpty())
        assertEquals(1, vm.uiState.value.trashedProjects.size)

        vm.restoreFromTrash(activeDemo.id)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.projects.size)
        assertTrue(vm.uiState.value.trashedProjects.isEmpty())

        // Empty Trash permanently deletes trashed projects
        vm.requestDelete(vm.uiState.value.projects.first())
        vm.confirmDelete()
        advanceUntilIdle()
        vm.requestEmptyTrash()
        vm.confirmEmptyTrash()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.trashedProjects.isEmpty())
    }

    @Test
    fun appPreferences_persistsOnboardingSeenAndDashboardSettings() = runTest {
        val repo = InMemoryProjectRepository()
        val prefs = FakeAppPreferencesPort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            appPreferencesPort = prefs
        )
        advanceUntilIdle()

        assertFalse(prefs.preferences.value.hasSeenOnboarding)
        prefs.markOnboardingSeen()
        assertTrue(prefs.preferences.value.hasSeenOnboarding)

        vm.dismissHomeBanner()
        vm.toggleGridMode()
        vm.cycleDefaultAspectRatio()
        vm.setAutoSaveEnabled(false)
        vm.setMagneticSnapDefault(false)
        advanceUntilIdle()

        val updated = prefs.preferences.value
        assertTrue(updated.isHomeBannerDismissed)
        assertTrue(updated.isProjectGridMode)
        assertEquals(AspectRatio.RATIO_16_9, updated.defaultAspectRatio)
        assertFalse(updated.autoSaveEnabled)
        assertFalse(updated.magneticSnapDefault)
    }

    @Test
    fun mediaPickerViewModel_respectsTargetFolderAndTemplatePreset() = runTest {
        val repo = InMemoryProjectRepository()
        val picker = FakeMediaPicker()
        val tpl = DiscoverAndTutorialsCatalog.Templates.first()
        val vm = MediaPickerViewModel(
            mediaPicker = picker,
            frameExtractor = FakeFrameExtractor(),
            projectRepository = repo,
            nowEpochMs = { 1_700_000_000_000L }
        )
        advanceUntilIdle()

        var createdId: String? = null
        vm.createProjectWithBundledDemoClip(
            targetFolderId = ProjectFolder.IMPORTED_ID,
            templateId = tpl.id,
            onProjectCreated = { createdId = it }
        )
        advanceUntilIdle()

        assertNotNull(createdId)
        val saved = repo.getProjectById(createdId!!)
        assertNotNull(saved)
        assertEquals(ProjectFolder.IMPORTED_ID, saved.folderId)
        assertEquals(tpl.title, saved.title)
        assertEquals(tpl.lutFilter, saved.clips.first().lutFilter)
        assertEquals(1, saved.textLayers.size)
        assertTrue(saved.clips.first().lutFilter != LutFilter.NONE || tpl.lutFilter == LutFilter.NONE)
    }

    @Test
    fun projectsViewModel_checksForUpdatesTriggersInstallAndPersistsAutoCheck() = runTest {
        val repo = InMemoryProjectRepository()
        val prefs = FakeAppPreferencesPort()
        val updatePort = FakeAppUpdatePort()
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = FakeFrameExtractor(),
            appPreferencesPort = prefs,
            appUpdatePort = updatePort
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.preferences.autoCheckUpdates)
        vm.setAutoCheckUpdates(false)
        advanceUntilIdle()
        assertFalse(prefs.preferences.value.autoCheckUpdates)

        vm.checkForUpdates(manual = true)
        advanceUntilIdle()
        val available = vm.uiState.value.updateState.status as? AppUpdateStatus.UpdateAvailable
        assertNotNull(available)
        assertEquals("2.1.0", available.release.latestVersionName)
        assertTrue(vm.uiState.value.updateState.isModalVisible)

        vm.startOrContinueUpdate()
        advanceUntilIdle()
        assertEquals(1, updatePort.startCalls)
        assertTrue(vm.uiState.value.updateState.status is AppUpdateStatus.ReadyToInstall)

        vm.completeAppUpdate()
        advanceUntilIdle()
        assertEquals(1, updatePort.completeCalls)
    }

    private class FakeGoogleSignInPort : GoogleSignInPort {
        private val _tickets = Channel<Result<String>>(Channel.BUFFERED)
        override val authCallbackTickets: Flow<Result<String>> = _tickets.receiveAsFlow()
        var launchCount = 0

        override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> {
            launchCount++
            return Result.success(Unit)
        }

        fun emitTicket(ticket: String) {
            _tickets.trySend(Result.success(ticket))
        }

        fun emitError(message: String) {
            _tickets.trySend(Result.failure(IllegalStateException(message)))
        }
    }

    private class FakeCloudAuthPort : CloudAuthPort {
        override val sessionState = MutableStateFlow<AuthSession?>(null)
        var googleStatusResult: Result<GoogleOAuthStatus> =
            Result.success(GoogleOAuthStatus(enabled = true, message = "Ready"))
        var completeTicketError: Throwable? = null
        var deleteAccountCalls = 0

        override suspend fun restoreSession(): AuthSession? = sessionState.value
        override suspend fun checkGoogleOAuthStatus(): Result<GoogleOAuthStatus> = googleStatusResult

        override suspend fun completeGoogleTicket(ticket: String): Result<AuthSession> {
            completeTicketError?.let { return Result.failure(it) }
            val session = AuthSession(
                accessToken = "google-acc-$ticket",
                refreshToken = "google-ref",
                expiresInSeconds = 3600L,
                user = CloudUserProfile("u1", "google@vakedit.app", "Google Editor", linkedProviders = listOf("GOOGLE"))
            )
            sessionState.value = session
            return Result.success(session)
        }

        override suspend fun loginWithOAuth(
            provider: OAuthProvider,
            token: String,
            isAuthorizationCode: Boolean,
            redirectUri: String?
        ): Result<AuthSession> {
            val session = AuthSession(
                accessToken = "acc",
                refreshToken = "ref",
                expiresInSeconds = 3600L,
                user = CloudUserProfile("u1", "editor@vakedit.app", "Editor", linkedProviders = listOf(provider.name))
            )
            sessionState.value = session
            return Result.success(session)
        }

        override suspend fun refreshProfile(): Result<CloudUserProfile> =
            Result.success(sessionState.value!!.user)

        override suspend fun updateProfile(displayName: String?, avatarUrl: String?, bio: String?): Result<CloudUserProfile> {
            val current = sessionState.value!!
            val updated = current.user.copy(displayName = displayName ?: current.user.displayName, bio = bio)
            sessionState.value = current.copy(user = updated)
            return Result.success(updated)
        }

        override suspend fun logout(): Result<Unit> {
            sessionState.value = null
            return Result.success(Unit)
        }

        override suspend fun deleteAccount(): Result<Unit> {
            deleteAccountCalls++
            sessionState.value = null
            return Result.success(Unit)
        }
    }

    private class FakeCloudSyncPort : CloudSyncPort {
        override val syncState = MutableStateFlow(CloudSyncState())
        var syncCalls = 0
        var autoSyncRequests = 0
        override suspend fun syncAll(): Result<CloudSyncSummary> {
            syncCalls++
            val summary = CloudSyncSummary(pushedCount = 1, pulledCount = 0, conflictsResolved = 0, stylesSyncedCount = 2)
            syncState.value = CloudSyncState(
                isOnline = true,
                status = AutoSyncStatus.SYNCED,
                pendingChangesCount = 0,
                lastMessage = "Synced 1 pushed, 0 pulled, 2 styles"
            )
            return Result.success(summary)
        }

        override suspend fun syncTextStyles(): Result<Int> = Result.success(2)

        override fun requestAutoSync() {
            autoSyncRequests++
        }
    }

    private class FakeAppUpdatePort : AppUpdatePort {
        override val updateState = MutableStateFlow(AppUpdateState())
        var startCalls = 0
        var completeCalls = 0

        private val sampleRelease = AppUpdateReleaseInfo(
            latestVersionName = "2.1.0",
            latestVersionCode = 21L,
            releaseNotes = listOf("Improved timeline scrub", "Auto-update pipeline"),
            downloadUrl = "https://vakedit.com/app-update.apk",
            channel = UpdateDeliveryChannel.DIRECT_APK
        )

        override suspend fun checkForUpdates(manual: Boolean): Result<AppUpdateStatus> {
            val status = AppUpdateStatus.UpdateAvailable(release = sampleRelease, isMandatory = false)
            updateState.value = updateState.value.copy(status = status, isModalVisible = true)
            return Result.success(status)
        }

        override suspend fun startOrContinueUpdate(): Result<Unit> {
            startCalls++
            updateState.value = updateState.value.copy(
                status = AppUpdateStatus.ReadyToInstall(release = sampleRelease, localPackagePath = "/tmp/up.apk")
            )
            return Result.success(Unit)
        }

        override suspend fun completeUpdate(): Result<Unit> {
            completeCalls++
            updateState.value = updateState.value.copy(status = AppUpdateStatus.Installing(sampleRelease))
            return Result.success(Unit)
        }

        override fun dismissUpdatePrompt(skipThisVersion: Boolean) {
            updateState.value = updateState.value.copy(isModalVisible = false, isBannerDismissed = skipThisVersion)
        }

        override fun openUpdatePrompt() {
            updateState.value = updateState.value.copy(isModalVisible = true)
        }

        override fun clearError() {
            updateState.value = updateState.value.copy(status = AppUpdateStatus.Idle, isModalVisible = false)
        }
    }

    private class FakeAppPreferencesPort : AppPreferencesPort {
        override val preferences = MutableStateFlow(AppPreferences())
        override suspend fun markOnboardingSeen() {
            preferences.value = preferences.value.copy(hasSeenOnboarding = true)
        }

        override suspend fun setDefaultAspectRatio(aspectRatio: AspectRatio) {
            preferences.value = preferences.value.copy(defaultAspectRatio = aspectRatio)
        }

        override suspend fun setAutoSaveEnabled(enabled: Boolean) {
            preferences.value = preferences.value.copy(autoSaveEnabled = enabled)
        }

        override suspend fun setMagneticSnapDefault(enabled: Boolean) {
            preferences.value = preferences.value.copy(magneticSnapDefault = enabled)
        }

        override suspend fun setHomeBannerDismissed(dismissed: Boolean) {
            preferences.value = preferences.value.copy(isHomeBannerDismissed = dismissed)
        }

        override suspend fun setProjectGridMode(isGrid: Boolean) {
            preferences.value = preferences.value.copy(isProjectGridMode = isGrid)
        }

        override suspend fun setAutoCheckUpdates(enabled: Boolean) {
            preferences.value = preferences.value.copy(autoCheckUpdates = enabled)
        }

        override suspend fun setSkippedUpdateVersionCode(versionCode: Long) {
            preferences.value = preferences.value.copy(skippedUpdateVersionCode = versionCode)
        }

        override suspend fun setLastUpdateCheckEpochMs(epochMs: Long) {
            preferences.value = preferences.value.copy(lastUpdateCheckEpochMs = epochMs)
        }
    }

    private class FakeProjectFolderRepository : ProjectFolderRepository {
        private val folders = MutableStateFlow(
            listOf(
                ProjectFolder(ProjectFolder.DEFAULT_ID, "Default", 0L, isSystem = true),
                ProjectFolder(ProjectFolder.IMPORTED_ID, "Imported", 1L, isSystem = true)
            )
        )

        override fun observeFolders(): Flow<List<ProjectFolder>> = folders
        override suspend fun ensureSystemFolders() = Unit
        override suspend fun createFolder(name: String, colorHex: Long): Result<ProjectFolder> {
            val folder = ProjectFolder("folder_${folders.value.size}", name, 2L, isSystem = false, colorHex)
            folders.value = folders.value + folder
            return Result.success(folder)
        }

        override suspend fun renameFolder(folderId: String, newName: String): Result<Unit> {
            folders.value = folders.value.map { if (it.id == folderId) it.copy(name = newName) else it }
            return Result.success(Unit)
        }

        override suspend fun deleteFolder(folderId: String): Result<Unit> {
            folders.value = folders.value.filterNot { it.id == folderId }
            return Result.success(Unit)
        }
    }

    private class InMemoryProjectRepository : ProjectRepository {
        private val items = MutableStateFlow<List<VideoProject>>(emptyList())
        private val trashed = MutableStateFlow<List<VideoProject>>(emptyList())

        override fun observeAllProjects(): Flow<List<VideoProject>> = items
        override fun observeTrashedProjects(): Flow<List<VideoProject>> = trashed

        override suspend fun getProjectById(id: String): VideoProject? =
            items.value.firstOrNull { it.id == id }

        override suspend fun saveProject(project: VideoProject) {
            val mutable = items.value.filterNot { it.id == project.id }.toMutableList()
            mutable.add(0, project)
            items.value = mutable
        }

        override suspend fun duplicateProject(id: String): VideoProject? {
            val orig = getProjectById(id) ?: return null
            val copy = orig.copy(id = "${orig.id}_copy", title = "${orig.title} (Copy)")
            saveProject(copy)
            return copy
        }

        override suspend fun renameProject(id: String, newTitle: String) {
            val orig = getProjectById(id) ?: return
            saveProject(orig.copy(title = newTitle))
        }

        override suspend fun deleteProject(id: String) {
            items.value = items.value.filterNot { it.id == id }
            trashed.value = trashed.value.filterNot { it.id == id }
        }

        override suspend fun moveToTrash(id: String) {
            val orig = getProjectById(id) ?: return
            items.value = items.value.filterNot { it.id == id }
            trashed.value = listOf(orig.copy(deletedAtEpochMs = 1_500L)) + trashed.value.filterNot { it.id == id }
        }

        override suspend fun restoreFromTrash(id: String) {
            val orig = trashed.value.firstOrNull { it.id == id } ?: return
            trashed.value = trashed.value.filterNot { it.id == id }
            saveProject(orig.copy(deletedAtEpochMs = null))
        }

        override suspend fun emptyTrash() {
            trashed.value = emptyList()
        }

        override suspend fun moveProjectToFolder(id: String, folderId: String) {
            val orig = getProjectById(id) ?: return
            saveProject(orig.copy(folderId = folderId))
        }

        override suspend fun seedDemoProjectIfEmpty() {
            if (items.value.isEmpty()) {
                saveProject(
                    VideoProject(
                        id = "demo_lighthouse",
                        title = "LIGHTHOUSE",
                        createdAtEpochMs = 1_000L,
                        updatedAtEpochMs = 1_000L,
                        clips = listOf(
                            VideoClip(
                                id = "c1",
                                sourceUri = "files/demo/lighthouse_sample.mp4",
                                sourceDurationMs = 15_000L
                            )
                        )
                    )
                )
            }
        }
    }

    private class FakeMediaPicker : MediaPickerPort {
        private val albums = MutableStateFlow(
            listOf(LocalMediaAlbum("alb1", "Camera", 2, "file:///a.mp4"))
        )
        private val media = MutableStateFlow(
            listOf(
                LocalMediaItem("m1", "file:///a.mp4", MediaType.VIDEO, 5_000L, 1080, 1920, 100L, "alb1", "Camera"),
                LocalMediaItem("m2", "file:///b.mp4", MediaType.VIDEO, 3_000L, 1080, 1920, 200L, "alb1", "Camera")
            )
        )

        override fun observeAlbums(): Flow<List<LocalMediaAlbum>> = albums
        override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> =
            media.map { list -> if (albumId == null) list else list.filter { it.albumId == albumId } }

        override suspend fun hasMediaPermission(): Boolean = true
    }

    private class FakeFrameExtractor : FrameExtractorPort {
        override suspend fun extractFrame(
            sourceUri: String,
            timestampMs: Long,
            targetWidthPx: Int,
            targetHeightPx: Int
        ): Result<ExtractedFrame> = Result.success(
            ExtractedFrame(sourceUri, timestampMs, targetWidthPx, targetHeightPx, ByteArray(0))
        )

        override suspend fun extractFilmstrip(
            sourceUri: String,
            startMs: Long,
            endMs: Long,
            frameCount: Int,
            targetWidthPx: Int,
            targetHeightPx: Int
        ): List<ExtractedFrame> = emptyList()

        override fun clearCache() = Unit
    }
}
