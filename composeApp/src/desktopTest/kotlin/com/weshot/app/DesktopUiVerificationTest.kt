package com.weshot.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.weshot.core.designsystem.adaptive.ProvideWeshotWindowSizeClass
import com.weshot.core.designsystem.adaptive.WeshotWindowSizeClass
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.model.AppEnvironmentConfig
import com.weshot.core.domain.model.AudioCategory
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.AuthSession
import com.weshot.core.domain.model.CloudSyncSummary
import com.weshot.core.domain.model.CloudUserProfile
import com.weshot.core.domain.model.OAuthProvider
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.CloudAuthPort
import com.weshot.core.domain.port.CloudSyncPort
import com.weshot.core.domain.port.CloudSyncState
import com.weshot.core.domain.port.ExtractedFrame
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.feature.editor.canvas.TimelineCanvas
import com.weshot.feature.editor.canvas.TimelineDefaults
import com.weshot.feature.projects.ProjectsDashboardScreen
import com.weshot.feature.projects.ProjectsViewModel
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
            WeshotTheme {
                ProvideWeshotWindowSizeClass(overrideSizeClass = WeshotWindowSizeClass.Compact) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        ProjectsDashboardScreen(
                            onOpenProject = {},
                            onCreateNewProject = {},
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
            WeshotTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 420.dp)) {
                    com.weshot.feature.editor.panel.AudioPanel(
                        audioClips = listOf(sampleAudio),
                        selectedAudioClip = sampleAudio,
                        activeTab = com.weshot.core.domain.model.AudioPanelTab.MUSIC,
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
            WeshotTheme {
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
        override suspend fun restoreSession(): AuthSession? = null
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
    }

    private class StubSyncPort : CloudSyncPort {
        override val syncState = MutableStateFlow(CloudSyncState())
        override suspend fun syncAll(): Result<CloudSyncSummary> = Result.success(CloudSyncSummary(0, 0, 0, 0))
        override suspend fun syncTextStyles(): Result<Int> = Result.success(0)
    }
}
