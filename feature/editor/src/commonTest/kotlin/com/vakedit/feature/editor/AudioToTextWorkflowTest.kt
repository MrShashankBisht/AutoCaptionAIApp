package com.vakedit.feature.editor

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.CloudTranscriptionJob
import com.vakedit.core.domain.model.CloudUserProfile
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TextSubTab
import com.vakedit.core.domain.model.TranscriptionJobStatus
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.domain.port.LocalMediaReaderPort
import com.vakedit.core.domain.port.OfflineCaptionPort
import com.vakedit.core.domain.port.OfflineTranscriptionResult
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.repository.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AudioToTextWorkflowTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `full audio to text review edit sentence multilayer apply and independent edit with undo redo`() = runTest(testDispatcher) {
        val repo = InMemoryProjectRepo(
            VideoProject(
                id = "proj_stt",
                title = "STT Demo",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 1_000L,
                aspectRatio = AspectRatio.RATIO_9_16,
                clips = listOf(
                    VideoClip(
                        id = "clip_1",
                        sourceUri = "file:///speech.mp4",
                        sourceDurationMs = 8_000L,
                        trimStartMs = 0L,
                        trimEndMs = 8_000L
                    )
                )
            )
        )

        var cloudCalls = 0
        var offlineCalls = 0
        val vm = createViewModel(
            repo = repo,
            autoCaptionPort = object : AutoCaptionPort {
                override suspend fun generateCaptionsFromAudio(
                    audioBytes: ByteArray,
                    fileName: String,
                    contentType: String,
                    projectId: String?,
                    languageMode: String,
                    captionMode: CloudCaptionMode,
                    stylePreset: String?,
                    textStyleId: String?,
                    onStatusUpdate: (String) -> Unit
                ): Result<CloudTranscriptionJob> {
                    cloudCalls++
                    return Result.success(
                        CloudTranscriptionJob(
                            id = "job_1",
                            status = "COMPLETED",
                            detectedLanguage = "en",
                            engineTimelineJson = """
                                {
                                  "schemaVersion": 1,
                                  "segments": [
                                    {
                                      "id": "s1",
                                      "text": "Welcome to my channel.",
                                      "startMs": 0,
                                      "endMs": 2000,
                                      "hasWordTimestamps": true,
                                      "words": [
                                        {"id": "w1", "text": "Welcome", "startMs": 0, "endMs": 700},
                                        {"id": "w2", "text": "to", "startMs": 750, "endMs": 1000},
                                        {"id": "w3", "text": "my", "startMs": 1050, "endMs": 1400},
                                        {"id": "w4", "text": "channel.", "startMs": 1450, "endMs": 2000}
                                      ]
                                    },
                                    {
                                      "id": "s2",
                                      "text": "Today we learn editing.",
                                      "startMs": 2200,
                                      "endMs": 4500,
                                      "hasWordTimestamps": true,
                                      "words": [
                                        {"id": "w5", "text": "Today", "startMs": 2200, "endMs": 2800},
                                        {"id": "w6", "text": "we", "startMs": 2850, "endMs": 3200},
                                        {"id": "w7", "text": "learn", "startMs": 3250, "endMs": 3800},
                                        {"id": "w8", "text": "editing.", "startMs": 3850, "endMs": 4500}
                                      ]
                                    }
                                  ]
                                }
                            """.trimIndent()
                        )
                    )
                }
            },
            offlineCaptionPort = object : OfflineCaptionPort {
                override suspend fun transcribeOffline(
                    sourceUri: String,
                    sourceStartMs: Long,
                    sourceDurationMs: Long?,
                    languageMode: String,
                    onStatusUpdate: (String) -> Unit
                ): Result<OfflineTranscriptionResult> {
                    offlineCalls++
                    return Result.failure(IllegalStateException("Should not run when cloud is signed in"))
                }
            }
        )
        advanceUntilIdle()

        // 1. Select language & run Audio-to-Text
        vm.setAudioToTextLanguage("en")
        vm.startAudioToTextTranscription()
        advanceUntilIdle()

        assertEquals(1, cloudCalls)
        assertEquals(0, offlineCalls)
        assertEquals(TranscriptionJobStatus.COMPLETED, vm.uiState.value.audioToTextDraft.status)
        assertEquals(2, vm.uiState.value.audioToTextDraft.segments.size)
        assertTrue(vm.uiState.value.audioToTextDraft.hasWordLevelTimestamps)

        // 2. Edit first segment text & switch panels to verify draft is preserved
        vm.updateTranscriptionSegmentText("s1", "Welcome to VakEdit!")
        vm.openTool(EditorTool.Audio())
        vm.openTool(EditorTool.Text(TextSubTab.TEXT))
        assertEquals("Welcome to VakEdit!", vm.uiState.value.audioToTextDraft.segments[0].text)

        // 3. Apply in Sentence-Based Multilayer mode
        vm.setAudioToTextApplicationMode(TextApplicationMode.SENTENCE_MULTILAYER)
        vm.setAudioToTextTargetTrackLane(1)
        vm.setAudioToTextStylePreset(TextStylePreset.NEON_PURPLE)
        vm.applyAudioToTextDraft()
        advanceUntilIdle()

        val layersAfterApply = vm.uiState.value.project!!.textLayers.filter { it.id.startsWith("txt_stt") }
        assertEquals(2, layersAfterApply.size)
        assertEquals("Welcome to VakEdit!", layersAfterApply[0].text)
        assertEquals("Today we learn editing.", layersAfterApply[1].text)
        assertEquals(1, layersAfterApply[0].trackLane)
        assertNotEquals(layersAfterApply[0].id, layersAfterApply[1].id)

        // 4. Modify layer 1 independently and verify layer 2 is unaffected
        val firstId = layersAfterApply[0].id
        val secondBefore = layersAfterApply[1]
        vm.selectTextLayer(firstId)
        vm.commitSelectedTextProperties {
            it.copy(
                text = "Edited Layer 1",
                fontId = "lobster",
                captionAnimation = CaptionAnimationStyle.BOUNCE
            )
        }
        advanceUntilIdle()

        val updatedLayers = vm.uiState.value.project!!.textLayers.filter { it.id.startsWith("txt_stt") }
        assertEquals("Edited Layer 1", updatedLayers[0].text)
        assertEquals("lobster", updatedLayers[0].fontId)
        assertEquals(CaptionAnimationStyle.BOUNCE, updatedLayers[0].captionAnimation)
        assertEquals(secondBefore, updatedLayers[1])

        // 5. Undo & Redo
        vm.undo()
        advanceUntilIdle()
        assertEquals("Welcome to VakEdit!", vm.uiState.value.project!!.textLayers.first { it.id == firstId }.text)

        vm.redo()
        advanceUntilIdle()
        assertEquals("Edited Layer 1", vm.uiState.value.project!!.textLayers.first { it.id == firstId }.text)

        // 6. Verify persisted in repository
        val saved = repo.getProjectById("proj_stt")!!
        assertEquals("Edited Layer 1", saved.textLayers.first { it.id == firstId }.text)
    }

    @Test
    fun `word multilayer mode creates independent word layers and handles failure retry`() = runTest(testDispatcher) {
        val repo = InMemoryProjectRepo(
            VideoProject(
                id = "proj_words",
                title = "Word Test",
                createdAtEpochMs = 1_000L,
                updatedAtEpochMs = 1_000L,
                aspectRatio = AspectRatio.RATIO_9_16,
                clips = listOf(
                    VideoClip(
                        id = "clip_1",
                        sourceUri = "file:///speech.mp4",
                        sourceDurationMs = 5_000L,
                        trimStartMs = 0L,
                        trimEndMs = 5_000L
                    )
                )
            )
        )

        var attempt = 0
        val vm = createViewModel(
            repo = repo,
            autoCaptionPort = object : AutoCaptionPort {
                override suspend fun generateCaptionsFromAudio(
                    audioBytes: ByteArray,
                    fileName: String,
                    contentType: String,
                    projectId: String?,
                    languageMode: String,
                    captionMode: CloudCaptionMode,
                    stylePreset: String?,
                    textStyleId: String?,
                    onStatusUpdate: (String) -> Unit
                ): Result<CloudTranscriptionJob> {
                    attempt++
                    if (attempt == 1) {
                        return Result.failure(IllegalStateException("Network timeout"))
                    }
                    return Result.success(
                        CloudTranscriptionJob(
                            id = "job_retry",
                            status = "COMPLETED",
                            detectedLanguage = "en",
                            engineTimelineJson = """
                                {
                                  "schemaVersion": 1,
                                  "segments": [
                                    {
                                      "id": "s1",
                                      "text": "Hello world",
                                      "startMs": 100,
                                      "endMs": 1200,
                                      "hasWordTimestamps": true,
                                      "words": [
                                        {"id": "w1", "text": "Hello", "startMs": 100, "endMs": 600},
                                        {"id": "w2", "text": "world", "startMs": 650, "endMs": 1200}
                                      ]
                                    }
                                  ]
                                }
                            """.trimIndent()
                        )
                    )
                }
            }
        )
        advanceUntilIdle()

        // First attempt fails
        vm.startAudioToTextTranscription()
        advanceUntilIdle()
        assertEquals(TranscriptionJobStatus.FAILED, vm.uiState.value.audioToTextDraft.status)
        assertTrue(vm.uiState.value.audioToTextDraft.errorMessage!!.contains("Network timeout"))

        // Retry succeeds
        vm.retryAudioToTextTranscription()
        advanceUntilIdle()
        assertEquals(TranscriptionJobStatus.COMPLETED, vm.uiState.value.audioToTextDraft.status)

        // Apply Word-Based Multilayer
        vm.setAudioToTextApplicationMode(TextApplicationMode.WORD_MULTILAYER)
        vm.applyAudioToTextDraft()
        advanceUntilIdle()

        val layers = vm.uiState.value.project!!.textLayers
        assertEquals(2, layers.size)
        assertEquals("Hello", layers[0].text)
        assertEquals(100L, layers[0].startMs)
        assertEquals(600L, layers[0].endMs)
        assertEquals("world", layers[1].text)
        assertEquals(650L, layers[1].startMs)
        assertEquals(1200L, layers[1].endMs)

        // Toggle visibility & merge
        vm.toggleTextVisibility(layers[0].id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.project!!.textLayers[0].isHidden)

        vm.selectTextLayer(layers[0].id)
        vm.toggleTextLayerMultiSelect(layers[1].id)
        vm.mergeSelectedTextLayers()
        advanceUntilIdle()

        val merged = vm.uiState.value.project!!.textLayers
        assertEquals(1, merged.size)
        assertEquals("Hello world", merged[0].text)
        assertFalse(merged[0].id in setOf(layers[0].id, layers[1].id))
    }

    private fun createViewModel(
        repo: InMemoryProjectRepo,
        autoCaptionPort: AutoCaptionPort,
        offlineCaptionPort: OfflineCaptionPort? = null
    ): EditorViewModel = EditorViewModel(
        projectId = repo.currentProject.id,
        projectRepository = repo,
        videoPlayer = FakePlayer(),
        videoExporter = FakeExporter(),
        frameExtractor = FakeFrameExtractor(),
        audioExtractor = object : AudioExtractorPort {
            override suspend fun extractAudioFromVideo(
                sourceUri: String,
                outputId: String,
                title: String
            ): Result<ExtractedAudioResult> = Result.success(
                ExtractedAudioResult(audioUri = "file:///extracted.m4a", durationMs = 5_000L, title = title)
            )
        },
        autoCaptionPort = autoCaptionPort,
        localMediaReader = object : LocalMediaReaderPort {
            override suspend fun readBytes(uri: String): Result<ByteArray> = Result.success(byteArrayOf(1, 2, 3))
        },
        cloudAuthPort = FakeSignedInAuthPort(),
        offlineCaptionPort = offlineCaptionPort
    )

    private class InMemoryProjectRepo(var currentProject: VideoProject) : ProjectRepository {
        override fun observeAllProjects(): Flow<List<VideoProject>> = flowOf(listOf(currentProject))
        override suspend fun getProjectById(id: String): VideoProject? = if (id == currentProject.id) currentProject else null
        override suspend fun saveProject(project: VideoProject) { currentProject = project }
        override suspend fun duplicateProject(id: String): VideoProject? = null
        override suspend fun renameProject(id: String, newTitle: String) = Unit
        override suspend fun deleteProject(id: String) = Unit
        override suspend fun seedDemoProjectIfEmpty() = Unit
    }

    private class FakeSignedInAuthPort : CloudAuthPort {
        override val sessionState: StateFlow<AuthSession?> = MutableStateFlow(
            AuthSession(
                accessToken = "tok",
                refreshToken = "ref",
                expiresInSeconds = 3600L,
                user = CloudUserProfile("u1", "u@test.com", "Tester")
            )
        )
        override suspend fun restoreSession(): AuthSession? = sessionState.value
        override suspend fun loginWithOAuth(provider: OAuthProvider, token: String, isAuthorizationCode: Boolean, redirectUri: String?) =
            Result.success(sessionState.value!!)
        override suspend fun refreshProfile() = Result.success(sessionState.value!!.user)
        override suspend fun updateProfile(displayName: String?, avatarUrl: String?, bio: String?) =
            Result.success(sessionState.value!!.user)
        override suspend fun logout() = Result.success(Unit)
    }

    private class FakePlayer : VideoPlayerPort {
        override val playbackState = MutableStateFlow(PlaybackState(totalDurationMs = 8_000L))
        override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
        override suspend fun loadProject(project: VideoProject) = Unit
        override suspend fun updateLiveParameters(project: VideoProject) = Unit
        override fun play() {}
        override fun pause() {}
        override fun seekTo(positionMs: Long) {
            playbackState.value = playbackState.value.copy(positionMs = positionMs)
        }
        override fun setMuted(muted: Boolean) {}
        override fun release() {}
    }

    private class FakeExporter : VideoExporterPort {
        override fun exportProject(
            project: VideoProject,
            config: com.vakedit.core.domain.port.ExportConfig
        ): Flow<com.vakedit.core.domain.port.ExportProgress> = flowOf()
        override fun cancelExport() = Unit
    }

    private class FakeFrameExtractor : com.vakedit.core.domain.port.FrameExtractorPort {
        override suspend fun extractFrame(sourceUri: String, timestampMs: Long, targetWidthPx: Int, targetHeightPx: Int) =
            Result.failure<com.vakedit.core.domain.port.ExtractedFrame>(IllegalStateException("unused"))
        override suspend fun extractFilmstrip(sourceUri: String, startMs: Long, endMs: Long, frameCount: Int, targetWidthPx: Int, targetHeightPx: Int) =
            emptyList<com.vakedit.core.domain.port.ExtractedFrame>()
        override fun clearCache() = Unit
    }
}
