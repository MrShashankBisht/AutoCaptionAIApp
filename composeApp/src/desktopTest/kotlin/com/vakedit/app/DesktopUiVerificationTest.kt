package com.vakedit.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.adaptive.ProvideVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CloudSyncSummary
import com.vakedit.core.domain.model.CloudUserProfile
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.CloudSyncState
import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.feature.editor.canvas.TimelineCanvas
import com.vakedit.feature.editor.canvas.TimelineDefaults
import com.vakedit.feature.projects.AppSettingsScreen
import com.vakedit.feature.projects.DashboardTab
import com.vakedit.feature.projects.OnboardingScreen
import com.vakedit.feature.projects.ProjectsDashboardScreen
import com.vakedit.feature.projects.ProjectsViewModel
import com.vakedit.feature.projects.SplashScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class DesktopUiVerificationTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun compactDashboard_rendersWithoutScrollConstraintCrash_andShowsGoogleOnlySignIn() = runComposeUiTest {
        val repo = InMemoryRepo(
            listOf(
                VideoProject(
                    id = "p1",
                    title = "DEMO 32S",
                    createdAtEpochMs = 1_000L,
                    updatedAtEpochMs = 1_000L,
                    clips = listOf(VideoClip(id = "c1", sourceUri = "demo.mp4", sourceDurationMs = 32_000L))
                )
            )
        )
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig()
        )

        setContent {
            VakEditTheme {
                ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = { _, _ -> },
                            viewModel = vm
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("DEMO 32S").assertIsDisplayed()

        // Open Account dialog -> only "Continue with Google" is shown; LinkedIn & token/code inputs are gone
        onNodeWithContentDescription("Cloud Sign In").performClick()
        waitForIdle()
        onNodeWithText("Continue with Google").assertIsDisplayed()
        assertTrue(onAllNodesWithText("LinkedIn").fetchSemanticsNodes().isEmpty())
        assertTrue(onAllNodesWithText("Exchange OAuth2 authorization code").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun signedInAccountDialog_showsDeleteAccountAndConfirmation() = runComposeUiTest {
        val repo = InMemoryRepo(emptyList())
        val auth = StubAuthPort().apply {
            sessionState.value = AuthSession(
                accessToken = "acc",
                refreshToken = "ref",
                expiresInSeconds = 3600L,
                user = CloudUserProfile("u1", "creator@vakedit.app", "Creator", linkedProviders = listOf("GOOGLE"))
            )
        }
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = auth,
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig()
        )

        setContent {
            VakEditTheme {
                ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = { _, _ -> },
                            initialTab = DashboardTab.PROFILE,
                            viewModel = vm
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithContentDescription("Cloud Account").performClick()
        waitForIdle()
        onNodeWithText("Delete Account").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithText("Delete cloud account?").assertIsDisplayed()
        onNodeWithText("Delete account").assertIsDisplayed().performClick()
        waitForIdle()
        assertTrue(auth.deleteCalls == 1)
    }

    @Test
    fun compactDashboardTopBar_iconsDoNotOverlapBrandTitle() = runComposeUiTest {
        val repo = InMemoryRepo(emptyList())
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig()
        )

        setContent {
            VakEditTheme {
                ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = { _, _ -> },
                            onOpenPreviewCatalog = {},
                            viewModel = vm
                        )
                    }
                }
            }
        }

        waitForIdle()
        val titleBounds = onNodeWithText("Projects").fetchSemanticsNode().boundsInRoot
        val syncBounds = onNodeWithContentDescription("Cloud Sign In").fetchSemanticsNode().boundsInRoot
        val folderBounds = onNodeWithContentDescription("New Folder").fetchSemanticsNode().boundsInRoot

        assertTrue(titleBounds.right <= syncBounds.left, "Title ($titleBounds) overlapped sync icon ($syncBounds)")
        assertTrue(syncBounds.right <= folderBounds.left, "Sync icon ($syncBounds) overlapped new folder icon ($folderBounds)")
    }

    @Test
    fun splashAndOnboardingScreens_renderExpectedFigmaCopyAndActions() = runComposeUiTest {
        var finishedSplash = false
        setContent {
            VakEditTheme {
                SplashScreen(
                    onFinished = { finishedSplash = true },
                    autoAdvanceDelayMs = 60_000L
                )
            }
        }
        waitForIdle()
        onNodeWithText("VAKEDIT").assertIsDisplayed()
        onNodeWithText("AI Video & Stylized Caption Studio").assertIsDisplayed()
        onNodeWithText("100% Offline Engine Ready").assertIsDisplayed()
    }

    @Test
    fun onboardingScreen_rendersFeaturesAndTriggersCallbacks() = runComposeUiTest {
        var started = false
        var signInClicked = false
        setContent {
            VakEditTheme {
                OnboardingScreen(
                    onStartCreating = { started = true },
                    onSignInToCloud = { signInClicked = true }
                )
            }
        }
        waitForIdle()
        onNodeWithText("Cut, grade & auto-caption reels 100% offline.").assertIsDisplayed()
        onNodeWithText("Whisper AI Auto-Captioning").assertIsDisplayed()
        assertTrue(onAllNodesWithText("Privacy Policy").fetchSemanticsNodes().isEmpty())
        assertTrue(onAllNodesWithText("Delete Account").fetchSemanticsNodes().isEmpty())
        onNodeWithText("Start Creating").performClick()
        assertTrue(started)
        onNodeWithText("Sign in to VakEdit Cloud").performClick()
        assertTrue(signInClicked)
    }

    @Test
    fun dashboard_bottomNavigationSwitchesAcrossAllFourTabs() = runComposeUiTest {
        val repo = InMemoryRepo(
            listOf(
                VideoProject(
                    id = "p_tab_1",
                    title = "Travel Edit",
                    createdAtEpochMs = 1_000L,
                    updatedAtEpochMs = 1_000L,
                    clips = listOf(VideoClip(id = "c1", sourceUri = "demo.mp4", sourceDurationMs = 12_000L))
                )
            )
        )
        val vm = ProjectsViewModel(
            projectRepository = repo,
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig()
        )

        setContent {
            VakEditTheme {
                ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 390.dp, height = 800.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = { _, _ -> },
                            viewModel = vm
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("Folders").assertIsDisplayed()
        onNodeWithContentDescription("Default").assertIsDisplayed()
        onNodeWithText("Imported").assertIsDisplayed()

        onNodeWithText("Search").performClick()
        waitForIdle()
        onNodeWithText("Discover").assertIsDisplayed()

        onNodeWithText("Tutorials").performClick()
        waitForIdle()
        assertTrue(onAllNodesWithText("Tutorials").fetchSemanticsNodes().isNotEmpty())

        onNodeWithText("Profile").performClick()
        waitForIdle()
        onNodeWithText("Please login / register").assertIsDisplayed()
        onNodeWithText("Project Trash").assertIsDisplayed()
    }

    @Test
    fun appSettingsScreen_showsOnboardingReplayPrivacyPolicyAndDeleteAccount() = runComposeUiTest {
        val vm = ProjectsViewModel(
            projectRepository = InMemoryRepo(emptyList()),
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig()
        )
        var openedOnboarding = false

        setContent {
            VakEditTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 800.dp)) {
                    AppSettingsScreen(
                        onBack = {},
                        onOpenOnboarding = { openedOnboarding = true },
                        onOpenTrash = {},
                        onOpenTutorials = {},
                        viewModel = vm
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("Settings").assertIsDisplayed()
        onNodeWithText("Show Welcome Onboarding").assertIsDisplayed().performClick()
        waitForIdle()
        assertTrue(openedOnboarding)
        onNode(hasScrollAction()).performScrollToNode(hasText("Delete Account"))
        waitForIdle()
        onNodeWithText("Privacy Policy").assertIsDisplayed()
        onNodeWithText("Delete Account Info").assertIsDisplayed()
        onNodeWithText("Delete Account").assertIsDisplayed()
    }

    @Test
    fun appSettingsScreen_displaysCheckForUpdatesAndUpdateModalFlow() = runComposeUiTest {
        val updatePort = StubUpdatePort()
        val vm = ProjectsViewModel(
            projectRepository = InMemoryRepo(emptyList()),
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig(),
            appUpdatePort = updatePort
        )

        setContent {
            VakEditTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 800.dp)) {
                    AppSettingsScreen(
                        onBack = {},
                        onOpenOnboarding = {},
                        onOpenTrash = {},
                        onOpenTutorials = {},
                        viewModel = vm
                    )
                }
            }
        }

        waitForIdle()
        onNode(hasScrollAction()).performScrollToNode(hasText("Check for Updates"))
        waitForIdle()
        onNodeWithText("Auto-Check Updates").assertIsDisplayed()
        onNodeWithText("Check for Updates").assertIsDisplayed().performClick()
        waitForIdle()

        onNodeWithText("Update Available").assertIsDisplayed()
        onNodeWithText("Download & Install").assertIsDisplayed()
        onNodeWithText("Skip Version").performClick()
        waitForIdle()
        assertTrue(onAllNodesWithText("Update Available").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun dashboard_showsFlexibleUpdateBannerWhenReadyToInstall() = runComposeUiTest {
        val updatePort = StubUpdatePort().apply {
            updateState.value = AppUpdateState(
                status = AppUpdateStatus.ReadyToInstall(
                    release = AppUpdateReleaseInfo(
                        latestVersionName = "2.1.0",
                        latestVersionCode = 21L,
                        channel = UpdateDeliveryChannel.GOOGLE_PLAY
                    ),
                    requiresAppRestart = true
                ),
                isModalVisible = false
            )
        }
        val vm = ProjectsViewModel(
            projectRepository = InMemoryRepo(emptyList()),
            frameExtractor = NoopFrameExtractor,
            cloudAuthPort = StubAuthPort(),
            cloudSyncPort = StubSyncPort(),
            environmentConfig = AppEnvironmentConfig(),
            appUpdatePort = updatePort
        )

        setContent {
            VakEditTheme {
                ProvideVakEditWindowSizeClass(overrideSizeClass = VakEditWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 390.dp, height = 800.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = { _, _ -> },
                            viewModel = vm
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("VakEdit v2.1.0 ready").assertIsDisplayed()
        onNodeWithText("Restart").assertIsDisplayed().performClick()
        waitForIdle()
        assertTrue(updatePort.completeCalls == 1)
    }

    @Test
    fun audioPanel_selectedTrackShowsAudioToTextButton() = runComposeUiTest {
        val sampleAudio = AudioClip(
            id = "aud_tap_1",
            assetPath = "voice.mp3",
            title = "Voiceover",
            category = AudioCategory.DEVICE,
            startMs = 0L,
            endMs = 8_000L,
            sourceDurationMs = 8_000L
        )
        var clickedAudioId: String? = null
        setContent {
            VakEditTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 420.dp)) {
                    com.vakedit.feature.editor.panel.AudioPanel(
                        audioClips = listOf(sampleAudio),
                        selectedAudioClip = sampleAudio,
                        activeTab = com.vakedit.core.domain.model.AudioPanelTab.MUSIC,
                        currentPositionMs = 0L,
                        totalDurationMs = 15_000L,
                        hasMediaPermission = false,
                        deviceAudioItems = emptyList(),
                        onTabChange = {},
                        onSelectAudioClip = {},
                        onAddAudio = {},
                        onAddDeviceAudio = {},
                        onBrowseAudioFile = {},
                        onRequestMediaPermission = {},
                        onPreviewVolume = { _, _ -> },
                        onPreviewAudioProperties = { _, _ -> },
                        onCommitAudioProperties = { _, _ -> },
                        onCommitAudioChange = {},
                        onToggleMute = {},
                        onDuplicateAudio = {},
                        onDeleteAudio = {},
                        onTranscribeAudioToText = { clickedAudioId = it }
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("Audio to Text (Auto Captions)").assertIsDisplayed().performClick()
        assertTrue(clickedAudioId == "aud_tap_1")
    }

    @Test
    fun timelineCanvas_32sVideoAndAudio_areNotClampedToViewportWidth() = runComposeUiTest {
        val project = VideoProject(
            id = "p32",
            title = "LONG CLIP",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            clips = listOf(
                VideoClip(
                    id = "clip_32",
                    sourceUri = "long.mp4",
                    sourceDurationMs = 32_000L,
                    trimStartMs = 0L,
                    trimEndMs = 32_000L
                )
            ),
            audioClips = listOf(
                AudioClip(
                    id = "aud_32",
                    assetPath = "long.mp3",
                    title = "Full 32s Audio",
                    category = AudioCategory.DEVICE,
                    startMs = 0L,
                    endMs = 32_000L,
                    sourceDurationMs = 32_000L
                )
            )
        )

        var timelineWidthPx = 0f
        var densityScale = 1f
        setContent {
            densityScale = LocalDensity.current.density
            VakEditTheme {
                Box(
                    modifier = Modifier
                        .size(width = 360.dp, height = 300.dp)
                        .onGloballyPositioned { timelineWidthPx = it.boundsInRoot().width }
                ) {
                    TimelineCanvas(
                        project = project,
                        positionMs = 0L,
                        pixelsPerMs = TimelineDefaults.DEFAULT_PIXELS_PER_MS,
                        onPixelsPerMsChange = {},
                        onSeek = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        waitForIdle()
        // At 0.09 px/ms, 32s = 2880px. Even if the parent viewport is 360dp (360px at 1x or 1080px at 3x),
        // the video and audio clip nodes must measure larger than the viewport width, not clamp to 12s!
        val expectedMinPx = (32_000L * TimelineDefaults.DEFAULT_PIXELS_PER_MS).roundToInt()
        val videoNodeWidth = onNodeWithContentDescription("Video clip").fetchSemanticsNode().let { node ->
            var cur: androidx.compose.ui.semantics.SemanticsNode? = node
            var maxW = 0f
            while (cur != null) {
                maxW = maxOf(maxW, cur.size.width.toFloat())
                if (cur.size.width >= expectedMinPx - 10) break
                cur = cur.parent
            }
            maxW
        }
        val audioNodeWidth = onNodeWithText("Full 32s Audio").fetchSemanticsNode().let { node ->
            var cur: androidx.compose.ui.semantics.SemanticsNode? = node
            var maxW = 0f
            while (cur != null) {
                maxW = maxOf(maxW, cur.size.width.toFloat())
                if (cur.size.width >= expectedMinPx - 10) break
                cur = cur.parent
            }
            maxW
        }
        assertTrue(
            videoNodeWidth >= expectedMinPx - 10f && videoNodeWidth > timelineWidthPx,
            "Expected 32s video clip width >= $expectedMinPx (and > viewport $timelineWidthPx), got $videoNodeWidth (density=$densityScale)"
        )
        assertTrue(
            audioNodeWidth >= expectedMinPx - 10f && audioNodeWidth > timelineWidthPx,
            "Expected 32s audio clip width >= $expectedMinPx (and > viewport $timelineWidthPx), got $audioNodeWidth"
        )
    }

    private class InMemoryRepo(initial: List<VideoProject>) : ProjectRepository {
        private val items = MutableStateFlow(initial)
        override fun observeAllProjects(): Flow<List<VideoProject>> = items
        override suspend fun getProjectById(id: String): VideoProject? = items.value.firstOrNull { it.id == id }
        override suspend fun saveProject(project: VideoProject) = Unit
        override suspend fun duplicateProject(id: String): VideoProject? = null
        override suspend fun renameProject(id: String, newTitle: String) = Unit
        override suspend fun deleteProject(id: String) = Unit
        override suspend fun seedDemoProjectIfEmpty() = Unit
    }

    private object NoopFrameExtractor : FrameExtractorPort {
        override suspend fun extractFrame(
            sourceUri: String,
            timestampMs: Long,
            targetWidthPx: Int,
            targetHeightPx: Int
        ): Result<ExtractedFrame> = Result.failure(IllegalStateException("noop"))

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

    private class StubAuthPort : CloudAuthPort {
        override val sessionState = MutableStateFlow<AuthSession?>(null)
        var deleteCalls = 0
        override suspend fun restoreSession(): AuthSession? = sessionState.value
        override suspend fun loginWithOAuth(
            provider: OAuthProvider,
            token: String,
            isAuthorizationCode: Boolean,
            redirectUri: String?
        ): Result<AuthSession> = Result.failure(UnsupportedOperationException())

        override suspend fun refreshProfile(): Result<CloudUserProfile> = Result.failure(UnsupportedOperationException())
        override suspend fun updateProfile(displayName: String?, avatarUrl: String?, bio: String?): Result<CloudUserProfile> =
            Result.failure(UnsupportedOperationException())

        override suspend fun logout(): Result<Unit> = Result.success(Unit)

        override suspend fun deleteAccount(): Result<Unit> {
            deleteCalls++
            sessionState.value = null
            return Result.success(Unit)
        }
    }

    private class StubSyncPort : CloudSyncPort {
        override val syncState = MutableStateFlow(CloudSyncState())
        override suspend fun syncAll(): Result<CloudSyncSummary> = Result.success(CloudSyncSummary(0, 0, 0, 0))
        override suspend fun syncTextStyles(): Result<Int> = Result.success(0)
    }

    private class StubUpdatePort : AppUpdatePort {
        override val updateState = MutableStateFlow(AppUpdateState())
        var completeCalls = 0
        private val release = AppUpdateReleaseInfo(
            latestVersionName = "2.1.0",
            latestVersionCode = 21L,
            releaseNotes = listOf("Faster 4K export", "Auto-update support"),
            downloadUrl = "https://vakedit.com/vakedit-21.apk",
            channel = UpdateDeliveryChannel.DIRECT_APK
        )

        override suspend fun checkForUpdates(manual: Boolean): Result<AppUpdateStatus> {
            val next = AppUpdateStatus.UpdateAvailable(release = release, isMandatory = false)
            updateState.value = updateState.value.copy(status = next, isModalVisible = true)
            return Result.success(next)
        }

        override suspend fun startOrContinueUpdate(): Result<Unit> = Result.success(Unit)

        override suspend fun completeUpdate(): Result<Unit> {
            completeCalls++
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
}
